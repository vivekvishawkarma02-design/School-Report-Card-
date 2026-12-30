package com.example.data.cloud

import android.util.Log
import com.example.domain.ExistingChildSummarySnapshot
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.PromotionParentRepairPlanner
import com.example.domain.PromotionRecord
import com.example.domain.RepairApplyRowResult
import com.example.domain.RepairPlan
import com.example.domain.RepairStudentMeta
import com.example.domain.RepairUndoEntry
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class RepairApplyExecutionResult(
    val skippedFlagOff: Boolean = false,
    val rowResults: List<RepairApplyRowResult> = emptyList(),
    val undoEntries: List<RepairUndoEntry> = emptyList()
) {
    val succeededCount: Int get() = rowResults.count { it.success }
    val failedCount: Int get() = rowResults.count { !it.success }
}

data class RepairUndoExecutionResult(
    val skippedFlagOff: Boolean = false,
    val restoredCount: Int = 0,
    val failedCount: Int = 0
)

/**
 * TASK D6-2 (Part 2) — Owner-only Firestore execution layer for post-promotion parent-link repair.
 *
 * Security & reliability invariants:
 * 1. Throws [SecurityException] immediately if [member] is NOT an active Owner (`OrgAccessEvaluator.isOwner`).
 * 2. Gated behind [PromotionContinuityFlags.isCarryParentLinksActive] (`v2 && carryParentLinks`).
 *    When OFF, makes ZERO Firestore reads or writes.
 * 3. Dry-run reads paginated (`PAGE_SIZE = 300`, zero unbounded listeners).
 * 4. Apply commits **1 pair = 1 atomic `WriteBatch`** (op 1: new doc `P0`, op 2: old doc detach `P1`),
 *    capped strictly at [PromotionParentRepairPlanner.MAX_REPAIR_PAIRS_PER_RUN] = 200 pairs per run.
 * 5. Logs contain counts/error codes ONLY — NEVER student names, guardian names, mobiles, or UIDs.
 */
class PromotionParentRepairRepository(
    private val dbProvider: () -> FirebaseFirestore = { FirestoreProvider.getConfiguredDatabaseOrDefault() }
) {
    companion object {
        private const val TAG = "PromotionParentRepair"
        const val PAGE_SIZE: Long = 300L
    }

    private fun requireOwner(member: MemberAccessProfile?) {
        if (!OrgAccessEvaluator.isOwner(member)) {
            throw SecurityException("Owner access required for post-promotion parent-link repair.")
        }
    }

    suspend fun dryRun(
        orgId: String,
        schoolId: String,
        schoolDisplayName: String,
        member: MemberAccessProfile?,
        studentMetaByDocId: Map<String, RepairStudentMeta> = emptyMap(),
        knownTransitionCreatedIds: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
        maxPairsPerRun: Int = PromotionParentRepairPlanner.MAX_REPAIR_PAIRS_PER_RUN
    ): Result<RepairPlan> {
        return try {
            requireOwner(member)
            if (!PromotionContinuityFlags.isCarryParentLinksActive()) {
                return Result.success(
                    RepairPlan(
                        items = emptyList(),
                        totalEvidencePairs = 0,
                        stuckParentsCount = 0,
                        ambiguousCount = 0,
                        noEvidenceCount = 0,
                        alreadyRepairedCount = 0,
                        truncatedGuardianPairsCount = 0,
                        capExceededCount = 0
                    )
                )
            }
            if (orgId.isBlank() || schoolId.isBlank()) {
                return Result.failure(IllegalArgumentException("Organisation and school are required."))
            }

            val db = dbProvider()
            val orgRef = db.collection("organisations").document(orgId)
            val promotions = fetchSchoolPromotionsPaginated(orgRef.collection("promotionRecords"), schoolId)
            val summaries = fetchSchoolSummariesPaginated(
                col = orgRef.collection("childSummaries"),
                orgId = orgId,
                schoolId = schoolId
            )
            val transitionCreatedIds = if (knownTransitionCreatedIds.isNotEmpty()) {
                knownTransitionCreatedIds
            } else {
                fetchTransitionCreatedIdsPaginated(orgRef.collection("sessionTransitions"), schoolId)
            }

            val plan = PromotionParentRepairPlanner.buildRepairPlan(
                orgId = orgId,
                schoolId = schoolId,
                schoolDisplayName = schoolDisplayName,
                promotionRecords = promotions,
                existingSummariesByChildKey = summaries,
                newStudentMetaByDocId = studentMetaByDocId,
                knownTransitionCreatedIds = transitionCreatedIds,
                nowMs = nowMs,
                maxPairsPerRun = maxPairsPerRun
            )
            runCatching { Log.i(TAG, "dryRun: ${plan.toSafeLogSummary()}") }
            Result.success(plan)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "dryRun failed: ${t::class.java.simpleName}") }
            Result.failure(t)
        }
    }

    suspend fun applyRepair(
        orgId: String,
        schoolId: String,
        member: MemberAccessProfile?,
        plan: RepairPlan
    ): Result<RepairApplyExecutionResult> {
        return try {
            requireOwner(member)
            if (!PromotionContinuityFlags.isCarryParentLinksActive()) {
                return Result.success(RepairApplyExecutionResult(skippedFlagOff = true))
            }
            if (orgId.isBlank() || schoolId.isBlank()) {
                return Result.failure(IllegalArgumentException("Organisation and school are required."))
            }

            val targets = plan.readyToRepairItems
                .take(PromotionParentRepairPlanner.MAX_REPAIR_PAIRS_PER_RUN)
            if (targets.isEmpty()) {
                return Result.success(RepairApplyExecutionResult())
            }

            val db = dbProvider()
            val summaryCol = db.collection("organisations").document(orgId).collection("childSummaries")
            val rowResults = mutableListOf<RepairApplyRowResult>()
            val undoEntries = mutableListOf<RepairUndoEntry>()

            for (item in targets) {
                try {
                    // 1 pair = 1 atomic WriteBatch (new doc P0 + old detach P1)
                    val batch = db.batch()
                    batch.set(summaryCol.document(item.newChildKey), item.newSummaryPayload)
                    batch.update(summaryCol.document(item.oldChildKey), item.oldDetachUpdate)
                    batch.commit().await()

                    rowResults.add(
                        RepairApplyRowResult(
                            oldChildKey = item.oldChildKey,
                            newChildKey = item.newChildKey,
                            screenDisplayName = item.screenDisplayName,
                            success = true,
                            guardianUidsTruncated = item.guardianUidsTruncated
                        )
                    )
                    item.undoEntry?.let { undoEntries.add(it) }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    rowResults.add(
                        RepairApplyRowResult(
                            oldChildKey = item.oldChildKey,
                            newChildKey = item.newChildKey,
                            screenDisplayName = item.screenDisplayName,
                            success = false,
                            errorCode = t::class.java.simpleName,
                            guardianUidsTruncated = item.guardianUidsTruncated
                        )
                    )
                }
            }

            runCatching { Log.i(TAG, PromotionParentRepairPlanner.buildSafeRunLogSummary(rowResults)) }
            Result.success(
                RepairApplyExecutionResult(
                    skippedFlagOff = false,
                    rowResults = rowResults,
                    undoEntries = undoEntries
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "applyRepair failed: ${t::class.java.simpleName}") }
            Result.failure(t)
        }
    }

    suspend fun undoLastRepair(
        orgId: String,
        schoolId: String,
        member: MemberAccessProfile?,
        undoEntries: List<RepairUndoEntry>
    ): Result<RepairUndoExecutionResult> {
        return try {
            requireOwner(member)
            if (!PromotionContinuityFlags.isCarryParentLinksActive()) {
                return Result.success(RepairUndoExecutionResult(skippedFlagOff = true))
            }
            if (orgId.isBlank() || schoolId.isBlank() || undoEntries.isEmpty()) {
                return Result.success(RepairUndoExecutionResult())
            }

            val db = dbProvider()
            val summaryCol = db.collection("organisations").document(orgId).collection("childSummaries")
            var restored = 0
            var failed = 0

            // Reverse order, 1 atomic WriteBatch per pair: restore old first, then restore/clear new
            for (entry in undoEntries.asReversed()) {
                try {
                    val batch = db.batch()
                    batch.update(summaryCol.document(entry.oldChildKey), entry.restoreOldUpdate)
                    batch.update(summaryCol.document(entry.newChildKey), entry.restoreNewUpdate)
                    batch.commit().await()
                    restored++
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    failed++
                }
            }

            runCatching { Log.i(TAG, "undoLastRepair restored=$restored failed=$failed") }
            Result.success(
                RepairUndoExecutionResult(
                    skippedFlagOff = false,
                    restoredCount = restored,
                    failedCount = failed
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "undoLastRepair failed: ${t::class.java.simpleName}") }
            Result.failure(t)
        }
    }

    private suspend fun fetchSchoolPromotionsPaginated(
        col: CollectionReference,
        schoolId: String
    ): List<PromotionRecord> {
        val result = mutableListOf<PromotionRecord>()
        var lastDoc: DocumentSnapshot? = null
        while (true) {
            var q = col.whereEqualTo("schoolId", schoolId)
                .orderBy(FieldPath.documentId())
                .limit(PAGE_SIZE)
            val prev = lastDoc
            if (prev != null) q = q.startAfter(prev)
            val snap = q.get().await()
            if (snap.isEmpty) break
            for (doc in snap.documents) {
                PromotionRecord.fromMap(doc.id, doc.data)?.let { result.add(it) }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }

    private suspend fun fetchTransitionCreatedIdsPaginated(
        col: CollectionReference,
        schoolId: String
    ): Set<String> {
        val ids = LinkedHashSet<String>()
        var lastDoc: DocumentSnapshot? = null
        while (true) {
            var q = col.whereEqualTo("schoolId", schoolId)
                .orderBy(FieldPath.documentId())
                .limit(PAGE_SIZE)
            val prev = lastDoc
            if (prev != null) q = q.startAfter(prev)
            val snap = q.get().await()
            if (snap.isEmpty) break
            for (doc in snap.documents) {
                val created = (doc.get("createdStudentDocIds") as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .orEmpty()
                ids.addAll(created)
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return ids
    }

    private suspend fun fetchSchoolSummariesPaginated(
        col: CollectionReference,
        orgId: String,
        schoolId: String
    ): Map<String, ExistingChildSummarySnapshot> {
        val result = LinkedHashMap<String, ExistingChildSummarySnapshot>()
        var lastDoc: DocumentSnapshot? = null
        while (true) {
            var q = col.whereEqualTo("schoolId", schoolId)
                .orderBy(FieldPath.documentId())
                .limit(PAGE_SIZE)
            val prev = lastDoc
            if (prev != null) q = q.startAfter(prev)
            val snap = q.get().await()
            if (snap.isEmpty) break
            for (doc in snap.documents) {
                val data = doc.data ?: continue
                val dOrg = (data["orgId"] as? String).orEmpty().ifBlank { orgId }
                val dSchool = (data["schoolId"] as? String).orEmpty()
                if (dOrg != orgId || dSchool != schoolId) continue
                val uids = (data["guardianUids"] as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .orEmpty()
                result[doc.id] = ExistingChildSummarySnapshot(
                    childKey = doc.id,
                    orgId = dOrg,
                    schoolId = dSchool,
                    studentRootId = (data["studentRootId"] as? String).orEmpty().trim(),
                    promotedFromChildKey = (data["promotedFromChildKey"] as? String).orEmpty().trim(),
                    promotedToChildKey = (data["promotedToChildKey"] as? String).orEmpty().trim(),
                    guardianUids = uids,
                    rawPayload = data
                )
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }
}
