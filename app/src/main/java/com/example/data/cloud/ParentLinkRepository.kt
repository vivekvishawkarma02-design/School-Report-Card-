package com.example.data.cloud

import com.example.domain.BuiltChildSummary
import com.example.domain.ChildParentLinkState
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryDeactivator
import com.example.domain.ChildSummaryEngine
import com.example.domain.LeavingHookContext
import com.example.domain.ParentLinkAccessUpdater
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParentLinkCodeRecord
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Targeted single-child repository for Parent App guardian linking:
 * - `organisations/{orgId}/parentLinkCodes/{code}`
 * - `organisations/{orgId}/childSummaries/{childKey}` (`guardianUids` inspection & removal)
 *
 * Strictly zero full-collection listeners: every read is a single-document get or a
 * single-child `whereEqualTo("childKey", childKey)` query.
 */
class ParentLinkRepository(
    private val orgRepo: OrgCloudRepository? = null,
    private val dbProvider: () -> FirebaseFirestore = {
        requireNotNull(orgRepo) { "OrgCloudRepository is required for ParentLinkRepository." }.db
    }
) {
    /**
     * Fetches the current guardian UIDs and active link codes for a single child.
     */
    suspend fun fetchChildLinkState(
        orgId: String,
        childKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ChildParentLinkState> {
        if (orgId.isBlank() || childKey.isBlank()) {
            return Result.success(ChildParentLinkState(childKey = childKey))
        }
        return try {
            val db = dbProvider()
            val orgDoc = db.collection("organisations").document(orgId)

            val summarySnap = orgDoc.collection("childSummaries").document(childKey).get().await()
            ReadMeter.recordOneShotGet("organisations/$orgId/childSummaries", if (summarySnap.exists()) 1 else 0)

            val guardians = (summarySnap.get("guardianUids") as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                ?.distinct()
                .orEmpty()

            val codesSnap = orgDoc.collection("parentLinkCodes")
                .whereEqualTo("childKey", childKey)
                .get()
                .await()
            ReadMeter.recordOneShotGet("organisations/$orgId/parentLinkCodes", codesSnap.size())

            val activeCodes = codesSnap.documents
                .mapNotNull { doc -> ParentLinkCodeRecord.fromMap(doc.id, doc.data) }
                .filter { it.isUsable(nowMs) }
                .sortedByDescending { it.createdAtMs }

            Result.success(
                ChildParentLinkState(
                    childKey = childKey,
                    guardianUids = guardians,
                    activeCodes = activeCodes,
                    summaryExists = summarySnap.exists(),
                    summaryStatus = summarySnap.getString("status").orEmpty().ifBlank { ChildSummaryContract.STATUS_ACTIVE },
                    readOnlyUntilMs = summarySnap.getLong("readOnlyUntilMs") ?: 0L,
                    updatedAtMs = summarySnap.getLong("updatedAtMs") ?: 0L
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Creates a new one-time (or limited-use) link code for a child.
     * Ensures the child's `childSummaries/{childKey}` exists first so the Parent app can immediately
     * self-link with the generated code.
     */
    suspend fun createLinkCode(
        orgId: String,
        schoolId: String,
        childKey: String,
        childName: String,
        createdByUid: String,
        bootstrapSummary: BuiltChildSummary? = null,
        publisher: ChildSummaryPublisher? = null,
        maxUses: Int = 1,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ParentLinkCodeRecord> {
        if (orgId.isBlank() || schoolId.isBlank() || childKey.isBlank() || createdByUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing organisation, school, child, or user identifier."))
        }
        return try {
            // Ensure summary doc exists before issuing a code so Parent app self-link always finds the doc.
            if (bootstrapSummary != null && publisher != null) {
                publisher.publishImmediate(orgId, bootstrapSummary, forceWrite = false).getOrThrow()
            }
            val db = dbProvider()
            val record = ParentLinkCodeEngine.createLinkCode(
                orgId = orgId,
                schoolId = schoolId,
                childKey = childKey,
                childName = childName,
                createdByUid = createdByUid,
                nowMs = nowMs,
                maxUses = maxUses
            )
            db.collection("organisations")
                .document(orgId)
                .collection("parentLinkCodes")
                .document(record.code)
                .set(record.toFirestoreMap())
                .await()
            WriteMeter.recordWrite(LINK_CODES_LABEL, 1)
            Result.success(record)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(LINK_CODES_LABEL, 1)
            Result.failure(t)
        }
    }

    /**
     * Revokes an existing link code immediately (`revoked = true`, `usesLeft = 0`).
     */
    suspend fun revokeLinkCode(
        orgId: String,
        code: String
    ): Result<Unit> {
        val cleanCode = code.trim().uppercase()
        if (orgId.isBlank() || cleanCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid link code."))
        }
        return try {
            val db = dbProvider()
            db.collection("organisations")
                .document(orgId)
                .collection("parentLinkCodes")
                .document(cleanCode)
                .update(mapOf("revoked" to true, "usesLeft" to 0))
                .await()
            WriteMeter.recordWrite(LINK_CODES_LABEL, 1)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(LINK_CODES_LABEL, 1)
            Result.failure(t)
        }
    }

    /**
     * Revokes all active link codes for a single child (called when a student leaves school).
     */
    suspend fun revokeAllCodesForChild(
        orgId: String,
        childKey: String
    ): Result<Int> {
        if (orgId.isBlank() || childKey.isBlank()) return Result.success(0)
        return try {
            val db = dbProvider()
            val orgDoc = db.collection("organisations").document(orgId)
            val snap = orgDoc.collection("parentLinkCodes")
                .whereEqualTo("childKey", childKey)
                .get()
                .await()
            ReadMeter.recordOneShotGet("organisations/$orgId/parentLinkCodes", snap.size())

            val activeDocs = snap.documents.filter { doc ->
                val revoked = doc.getBoolean("revoked") ?: false
                val usesLeft = (doc.getLong("usesLeft") ?: 0L).toInt()
                !revoked && usesLeft > 0
            }
            if (activeDocs.isEmpty()) return Result.success(0)

            var revokedCount = 0
            for (chunk in activeDocs.chunked(ChildSummaryPublisher.MAX_BATCH_OPS)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.update(doc.reference, mapOf("revoked" to true, "usesLeft" to 0))
                }
                batch.commit().await()
                revokedCount += chunk.size
                WriteMeter.recordWrite(LINK_CODES_LABEL, chunk.size)
            }
            Result.success(revokedCount)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(LINK_CODES_LABEL, 1)
            Result.failure(t)
        }
    }

    /**
     * Owner/Admin-only removal of a linked guardian UID from `childSummaries/{childKey}`.
     */
    suspend fun removeGuardian(
        orgId: String,
        childKey: String,
        guardianUid: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val cleanUid = guardianUid.trim()
        if (orgId.isBlank() || childKey.isBlank() || cleanUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing guardian identifier."))
        }
        return try {
            val db = dbProvider()
            db.collection("organisations")
                .document(orgId)
                .collection("childSummaries")
                .document(childKey)
                .update(
                    mapOf(
                        "guardianUids" to FieldValue.arrayRemove(cleanUid),
                        "updatedAtMs" to nowMs
                    )
                )
                .await()
            WriteMeter.recordWrite(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            Result.failure(t)
        }
    }

    /**
     * Marks an existing `childSummaries/{childKey}` document as LEFT with its 30-day read-only window,
     * clearing heavy blocks (attendance/results/notices/diary/nextEvent/transport) while keeping the
     * existing fees/receipts block and linked `guardianUids` intact.
     * Does nothing (0 writes) if no summary document exists for that child.
     */
    suspend fun markChildSummaryLeft(
        orgId: String,
        childKey: String,
        leftDateIso: String,
        fallbackNowMs: Long = System.currentTimeMillis(),
        updatedSummary: BuiltChildSummary? = null
    ): Result<Unit> {
        if (orgId.isBlank() || childKey.isBlank()) return Result.success(Unit)
        return try {
            val db = dbProvider()
            val docRef = db.collection("organisations")
                .document(orgId)
                .collection("childSummaries")
                .document(childKey)
            val snap = docRef.get().await()
            ReadMeter.recordOneShotGet("organisations/$orgId/childSummaries", if (snap.exists()) 1 else 0)
            if (!snap.exists()) return Result.success(Unit)

            val readOnlyUntilMs = ChildSummaryEngine.computeReadOnlyUntilMs(leftDateIso, fallbackNowMs)
            if (updatedSummary != null) {
                val mergeMap = updatedSummary.payload.filterKeys { it != "guardianUids" }
                docRef.set(mergeMap, SetOptions.merge()).await()
            } else {
                val minimalLeftUpdate = linkedMapOf<String, Any>(
                    "status" to ChildSummaryContract.STATUS_LEFT,
                    "readOnlyUntilMs" to readOnlyUntilMs,
                    "updatedAtMs" to fallbackNowMs,
                    "attendance" to linkedMapOf(
                        "monthIso" to "",
                        "present" to 0,
                        "absent" to 0,
                        "leave" to 0,
                        "recentDays" to emptyList<Map<String, Any>>()
                    ),
                    "results" to emptyList<Map<String, Any>>(),
                    "notices" to emptyList<Map<String, Any>>(),
                    "diary" to emptyList<Map<String, Any>>(),
                    "nextEvent" to FieldValue.delete(),
                    "transport" to FieldValue.delete()
                )
                docRef.update(minimalLeftUpdate).await()
            }
            WriteMeter.recordWrite(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            Result.failure(t)
        }
    }

    companion object {
        const val LINK_CODES_LABEL = "parentLinkCodes"
    }
}

/**
 * Concrete M7 leaving hook 2: revokes unused link codes for a student when they leave school.
 * Existing guardians retain read-only access to the LEFT summary until `readOnlyUntilMs` (enforced by rules).
 */
class FirestoreParentLinkAccessUpdater(
    private val parentLinkRepo: ParentLinkRepository
) : ParentLinkAccessUpdater {
    override suspend fun updateParentLinkAccess(
        context: LeavingHookContext,
        targetAccessState: String,
        readOnlyUntilMs: Long
    ): Result<Unit> {
        return parentLinkRepo.revokeAllCodesForChild(
            orgId = context.orgId,
            childKey = context.studentDocId
        ).map { Unit }
    }
}

/**
 * Concrete M7 leaving hook 3: flips `childSummaries/{childKey}` to `status = LEFT` with
 * `readOnlyUntilMs = leavingDate + 30 days`, clearing heavy blocks while preserving fees/receipts.
 */
class FirestoreChildSummaryDeactivator(
    private val parentLinkRepo: ParentLinkRepository,
    private val summaryBuilder: ((LeavingHookContext) -> BuiltChildSummary?)? = null
) : ChildSummaryDeactivator {
    override suspend fun deactivateChildSummary(
        context: LeavingHookContext,
        readOnlyUntilMs: Long
    ): Result<Unit> {
        val built = summaryBuilder?.invoke(context)
        return parentLinkRepo.markChildSummaryLeft(
            orgId = context.orgId,
            childKey = context.studentDocId,
            leftDateIso = context.leftDateIso,
            fallbackNowMs = context.triggeredAtMs,
            updatedSummary = built
        )
    }
}
