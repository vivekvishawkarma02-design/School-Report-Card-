package com.example.data.cloud

import com.example.domain.ExistingChildSummarySnapshot
import com.example.domain.PromotionContinuityInputRow
import com.example.domain.PromotionContinuityPlanner
import com.example.domain.PromotionDecision
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Result summary of a D6-1 carry-forward or undo pass.
 */
data class PromotionContinuityExecutionResult(
    val skippedFlagOff: Boolean = false,
    val carriedCount: Int = 0,
    val detachedCount: Int = 0,
    val restoredCount: Int = 0,
    val clearedNewCount: Int = 0,
    val skippedNoGuardiansCount: Int = 0,
    val skippedNonCarryCount: Int = 0,
    val skippedAlreadyCarriedCount: Int = 0
)

/**
 * TASK D6-1 — Firestore execution layer for Option D (Phase 1) Session Promotion Continuity.
 *
 * Key guarantees:
 * 1. Strictly gated behind [PromotionContinuityFlags.isCarryParentLinksActive] (`false` by default).
 *    When OFF, makes ZERO Firestore reads or writes.
 * 2. Paginated `whereEqualTo("schoolId", schoolId)` queries (page size [PAGE_SIZE] = 300) so
 *    schools with 1,500–3,000 students never hit unbounded reads or memory spikes.
 * 3. Chunked `WriteBatch` commits strictly <= 400 ops (under Firestore's 500-op hard limit).
 * 4. Strict two-phase commit order:
 *      - Carry: Phase 1 writes ALL new `childSummaries/{newDocId}` FIRST (`P0`),
 *               Phase 2 detaches ALL old `childSummaries/{oldDocId}` SECOND (`P1`).
 *      - Undo:  Phase 1 restores ALL old `childSummaries/{oldDocId}` FIRST (`P1`),
 *               Phase 2 clears ALL new `childSummaries/{newDocId}` SECOND (`P1`).
 */
class PromotionContinuityRepository(
    private val dbProvider: () -> FirebaseFirestore = { FirestoreProvider.getConfiguredDatabaseOrDefault() }
) {
    companion object {
        const val PAGE_SIZE: Long = 300L
    }

    suspend fun carryParentLinksForPromotion(
        orgId: String,
        schoolId: String,
        rows: List<PromotionContinuityInputRow>,
        nowMs: Long = System.currentTimeMillis()
    ): Result<PromotionContinuityExecutionResult> {
        if (!PromotionContinuityFlags.isCarryParentLinksActive()) {
            return Result.success(PromotionContinuityExecutionResult(skippedFlagOff = true))
        }
        if (orgId.isBlank() || schoolId.isBlank() || rows.isEmpty()) {
            return Result.success(PromotionContinuityExecutionResult())
        }

        return try {
            val db = dbProvider()
            val col = db.collection("organisations").document(orgId).collection("childSummaries")

            val neededKeys = rows.flatMap { listOf(it.oldChildKey.trim(), it.newChildKey.trim()) }
                .filter { it.isNotEmpty() }
                .toSet()

            // For small late-promotion batches (<= 30 docs), fetch only targeted docs; otherwise paginate by schoolId.
            val existingByChildKey = if (neededKeys.size <= 30) {
                fetchSummariesByKeys(col, orgId, schoolId, neededKeys)
            } else {
                fetchAllSchoolSummariesPaginated(col, orgId, schoolId)
            }

            val plan = PromotionContinuityPlanner.buildCarryPlan(
                orgId = orgId,
                schoolId = schoolId,
                rows = rows,
                existingByChildKey = existingByChildKey,
                nowMs = nowMs
            )

            // Phase 1: WRITE ALL NEW DOCS FIRST (parents never lose access if Phase 2 fails mid-way)
            var carriedCount = 0
            for (batchItems in plan.chunkedNewWrites()) {
                val batch = db.batch()
                for (item in batchItems) {
                    batch.set(col.document(item.newChildKey), item.newSummaryPayload)
                }
                batch.commit().await()
                carriedCount += batchItems.size
            }

            // Phase 2: DETACH OLD DOCS SECOND (verified by rules guard P1 against new doc)
            var detachedCount = 0
            for (batchItems in plan.chunkedOldDetaches()) {
                val batch = db.batch()
                for (item in batchItems) {
                    batch.update(col.document(item.oldChildKey), item.oldDetachUpdate)
                }
                batch.commit().await()
                detachedCount += batchItems.size
            }

            Result.success(
                PromotionContinuityExecutionResult(
                    skippedFlagOff = false,
                    carriedCount = carriedCount,
                    detachedCount = detachedCount,
                    skippedNoGuardiansCount = plan.skippedNoGuardiansCount,
                    skippedNonCarryCount = plan.skippedNonCarryCount,
                    skippedAlreadyCarriedCount = plan.skippedAlreadyCarriedCount
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun undoCarriedLinksForTransition(
        orgId: String,
        schoolId: String,
        transitionId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<PromotionContinuityExecutionResult> {
        if (!PromotionContinuityFlags.isCarryParentLinksActive()) {
            return Result.success(PromotionContinuityExecutionResult(skippedFlagOff = true))
        }
        if (orgId.isBlank() || schoolId.isBlank() || transitionId.isBlank()) {
            return Result.success(PromotionContinuityExecutionResult())
        }

        return try {
            val db = dbProvider()
            val orgRef = db.collection("organisations").document(orgId)
            val promCol = orgRef.collection("promotionRecords")
            val summaryCol = orgRef.collection("childSummaries")

            // Paginated fetch by schoolId (single-field filter, no new composite index needed)
            val pairs = fetchPromotionPairsForTransitionPaginated(promCol, schoolId, transitionId)
            if (pairs.isEmpty()) {
                return Result.success(PromotionContinuityExecutionResult())
            }

            val neededKeys = pairs.flatMap { listOf(it.first, it.second) }.toSet()
            val existingByChildKey = if (neededKeys.size <= 30) {
                fetchSummariesByKeys(summaryCol, orgId, schoolId, neededKeys)
            } else {
                fetchAllSchoolSummariesPaginated(summaryCol, orgId, schoolId)
            }

            val undoPlan = PromotionContinuityPlanner.buildUndoPlan(
                orgId = orgId,
                schoolId = schoolId,
                pairs = pairs,
                existingByChildKey = existingByChildKey,
                nowMs = nowMs
            )

            // Phase 1: RESTORE OLD DOCS FIRST (verified by rules guard P1 against existing new doc)
            var restoredCount = 0
            for (batchItems in undoPlan.chunkedOldRestores()) {
                val batch = db.batch()
                for (item in batchItems) {
                    batch.update(summaryCol.document(item.oldChildKey), item.restoreOldUpdate)
                }
                batch.commit().await()
                restoredCount += batchItems.size
            }

            // Phase 2: CLEAR NEW DOCS SECOND
            var clearedNewCount = 0
            for (batchItems in undoPlan.chunkedNewClears()) {
                val batch = db.batch()
                for (item in batchItems) {
                    batch.update(summaryCol.document(item.newChildKey), item.clearNewUpdate)
                }
                batch.commit().await()
                clearedNewCount += batchItems.size
            }

            Result.success(
                PromotionContinuityExecutionResult(
                    skippedFlagOff = false,
                    restoredCount = restoredCount,
                    clearedNewCount = clearedNewCount
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun fetchSummariesByKeys(
        col: com.google.firebase.firestore.CollectionReference,
        orgId: String,
        schoolId: String,
        keys: Set<String>
    ): Map<String, ExistingChildSummarySnapshot> {
        val result = LinkedHashMap<String, ExistingChildSummarySnapshot>()
        for (key in keys) {
            val snap = col.document(key).get().await()
            val mapped = mapSummarySnapshot(snap, orgId, schoolId)
            if (mapped != null) {
                result[mapped.childKey] = mapped
            }
        }
        return result
    }

    private suspend fun fetchAllSchoolSummariesPaginated(
        col: com.google.firebase.firestore.CollectionReference,
        orgId: String,
        schoolId: String
    ): Map<String, ExistingChildSummarySnapshot> {
        val result = LinkedHashMap<String, ExistingChildSummarySnapshot>()
        var lastDoc: DocumentSnapshot? = null
        while (true) {
            var query = col
                .whereEqualTo("schoolId", schoolId)
                .orderBy(FieldPath.documentId())
                .limit(PAGE_SIZE)
            val prev = lastDoc
            if (prev != null) {
                query = query.startAfter(prev)
            }
            val snap = query.get().await()
            if (snap.isEmpty) break
            for (doc in snap.documents) {
                val mapped = mapSummarySnapshot(doc, orgId, schoolId)
                if (mapped != null) {
                    result[mapped.childKey] = mapped
                }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }

    private suspend fun fetchPromotionPairsForTransitionPaginated(
        promCol: com.google.firebase.firestore.CollectionReference,
        schoolId: String,
        transitionId: String
    ): List<Pair<String, String>> {
        val pairs = mutableListOf<Pair<String, String>>()
        var lastDoc: DocumentSnapshot? = null
        while (true) {
            var query = promCol
                .whereEqualTo("schoolId", schoolId)
                .orderBy(FieldPath.documentId())
                .limit(PAGE_SIZE)
            val prev = lastDoc
            if (prev != null) {
                query = query.startAfter(prev)
            }
            val snap = query.get().await()
            if (snap.isEmpty) break
            for (doc in snap.documents) {
                val rowTransition = doc.getString("transitionId").orEmpty()
                if (rowTransition != transitionId) continue
                val decisionRaw = doc.getString("decision").orEmpty()
                val decision = runCatching { PromotionDecision.valueOf(decisionRaw) }.getOrNull()
                    ?: continue
                if (!PromotionContinuityPlanner.shouldCarryDecision(decision)) continue
                val oldKey = doc.getString("oldStudentDocId").orEmpty().trim()
                val newKey = doc.getString("newStudentDocId").orEmpty().trim()
                if (oldKey.isNotEmpty() && newKey.isNotEmpty() && oldKey != newKey) {
                    pairs.add(oldKey to newKey)
                }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return pairs
    }

    private fun mapSummarySnapshot(
        doc: DocumentSnapshot,
        expectedOrgId: String,
        expectedSchoolId: String
    ): ExistingChildSummarySnapshot? {
        if (!doc.exists()) return null
        val data = doc.data ?: return null
        val orgId = (data["orgId"] as? String).orEmpty().ifBlank { expectedOrgId }
        val schoolId = (data["schoolId"] as? String).orEmpty()
        if (schoolId != expectedSchoolId || orgId != expectedOrgId) return null
        val uids = (data["guardianUids"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
        return ExistingChildSummarySnapshot(
            childKey = doc.id,
            orgId = orgId,
            schoolId = schoolId,
            studentRootId = (data["studentRootId"] as? String).orEmpty().trim(),
            promotedFromChildKey = (data["promotedFromChildKey"] as? String).orEmpty().trim(),
            promotedToChildKey = (data["promotedToChildKey"] as? String).orEmpty().trim(),
            guardianUids = uids,
            rawPayload = data
        )
    }
}
