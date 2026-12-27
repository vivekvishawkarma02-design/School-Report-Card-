package com.example.data.cloud

import com.example.domain.BuiltChildSummary
import com.example.domain.ChildParentLinkState
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryDeactivator
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.LeavingHookContext
import com.example.domain.MemberAccessProfile
import com.example.domain.ParentLinkAccessUpdater
import com.example.domain.ParentLinkBootstrapStep
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParentLinkCodeRecord
import com.example.domain.ParentLinkErrorMapper
import com.example.domain.ParentLinkOperation
import com.example.domain.ParentLinkSelfTestBackend
import com.example.domain.ParentLinkSelfTestRunner
import com.example.util.OperationType
import com.example.util.wrapFirestoreOperationError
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
     *
     * Step 1 (`GET childSummaries/{childKey}`) is separated from Step 2 (`LIST parentLinkCodes`)
     * so roles without `students`/`studentRegister`/`settings` view permission (e.g. Teacher / Fee Clerk)
     * can still inspect the child summary status without triggering a `PERMISSION_DENIED` on `parentLinkCodes`.
     */
    suspend fun fetchChildLinkState(
        orgId: String,
        childKey: String,
        nowMs: Long = System.currentTimeMillis(),
        canListCodes: Boolean = true,
        accessProfile: MemberAccessProfile? = null,
        schoolDocId: String = ""
    ): Result<ChildParentLinkState> {
        if (orgId.isBlank() || childKey.isBlank()) {
            return Result.success(ChildParentLinkState(childKey = childKey))
        }
        val summaryColPath = "organisations/$orgId/childSummaries"
        val summaryDocPath = "$summaryColPath/$childKey"
        val codesColPath = "organisations/$orgId/parentLinkCodes"

        val db = try {
            dbProvider()
        } catch (t: Throwable) {
            return Result.failure(t)
        }
        val orgDoc = db.collection("organisations").document(orgId)

        // Step 1: GET /organisations/{orgId}/childSummaries/{childKey}
        val summarySnap = try {
            val snap = orgDoc.collection("childSummaries").document(childKey).get().await()
            ReadMeter.recordOneShotGet(summaryColPath, if (snap.exists()) 1 else 0)
            snap
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.GET_SUMMARY, summaryDocPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.GET,
                path = summaryDocPath,
                stepIndex = 1,
                totalSteps = if (canListCodes) 2 else 1
            )
            return Result.failure(wrapped)
        }

        val guardians = (summarySnap.get("guardianUids") as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            ?.distinct()
            .orEmpty()
        if (guardians.isNotEmpty()) {
            syncGuardianLinks(orgId = orgId, guardianUids = guardians, active = true)
        }
        val summaryExists = summarySnap.exists()
        val summaryStatus = summarySnap.getString("status").orEmpty().ifBlank { ChildSummaryContract.STATUS_ACTIVE }
        val readOnlyUntilMs = summarySnap.getLong("readOnlyUntilMs") ?: 0L
        val updatedAtMs = summarySnap.getLong("updatedAtMs") ?: 0L
        val publishedAtMs = summarySnap.getLong("publishedAtMs") ?: updatedAtMs
        val truncated = summarySnap.getBoolean("truncated") ?: false
        val hasCurriculumBlock = (summarySnap.get("curriculum") as? List<*>)?.isNotEmpty() == true
        val hasLibraryBlock = summarySnap.get("library") is Map<*, *>
        val estimatedBytes = summarySnap.data?.let { raw ->
            ChildSummaryEngine.estimateUtf8DocumentBytes(raw.filterValues { it != null }.mapValues { it.value!! })
        } ?: 0

        if (!canListCodes) {
            return Result.success(
                ChildParentLinkState(
                    childKey = childKey,
                    guardianUids = guardians,
                    activeCodes = emptyList(),
                    summaryExists = summaryExists,
                    summaryStatus = summaryStatus,
                    readOnlyUntilMs = readOnlyUntilMs,
                    updatedAtMs = updatedAtMs,
                    publishedAtMs = publishedAtMs,
                    estimatedBytes = estimatedBytes,
                    truncated = truncated,
                    hasCurriculumBlock = hasCurriculumBlock,
                    hasLibraryBlock = hasLibraryBlock
                )
            )
        }

        // Step 2: LIST /organisations/{orgId}/parentLinkCodes?childKey == childKey
        return try {
            val codesSnap = orgDoc.collection("parentLinkCodes")
                .whereEqualTo("childKey", childKey)
                .get()
                .await()
            ReadMeter.recordOneShotGet(codesColPath, codesSnap.size())

            val activeCodes = codesSnap.documents
                .mapNotNull { doc -> ParentLinkCodeRecord.fromMap(doc.id, doc.data) }
                .filter { it.isUsable(nowMs) }
                .sortedByDescending { it.createdAtMs }

            Result.success(
                ChildParentLinkState(
                    childKey = childKey,
                    guardianUids = guardians,
                    activeCodes = activeCodes,
                    summaryExists = summaryExists,
                    summaryStatus = summaryStatus,
                    readOnlyUntilMs = readOnlyUntilMs,
                    updatedAtMs = updatedAtMs,
                    publishedAtMs = publishedAtMs,
                    estimatedBytes = estimatedBytes,
                    truncated = truncated,
                    hasCurriculumBlock = hasCurriculumBlock,
                    hasLibraryBlock = hasLibraryBlock,
                    lastError = null
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.LIST_CODES, codesColPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.LIST,
                path = codesColPath,
                stepIndex = 2,
                totalSteps = 2
            )
            val mappedErr = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.LIST_CODES,
                throwable = wrapped,
                accessProfile = accessProfile,
                schoolDocId = schoolDocId,
                rawPathOverride = codesColPath
            )
            // Preserve the valid childSummaries result while attaching the exact LIST_CODES error
            Result.success(
                ChildParentLinkState(
                    childKey = childKey,
                    guardianUids = guardians,
                    activeCodes = emptyList(),
                    summaryExists = summaryExists,
                    summaryStatus = summaryStatus,
                    readOnlyUntilMs = readOnlyUntilMs,
                    updatedAtMs = updatedAtMs,
                    publishedAtMs = publishedAtMs,
                    estimatedBytes = estimatedBytes,
                    truncated = truncated,
                    hasCurriculumBlock = hasCurriculumBlock,
                    hasLibraryBlock = hasLibraryBlock,
                    lastError = mappedErr
                )
            )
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
        nowMs: Long = System.currentTimeMillis(),
        ttlMs: Long = ParentLinkCodeEngine.LINK_CODE_TTL_MS,
        onBootstrapStepChanged: (ParentLinkBootstrapStep) -> Unit = {}
    ): Result<ParentLinkCodeRecord> {
        if (orgId.isBlank() || schoolId.isBlank() || childKey.isBlank() || createdByUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing organisation, school, child, or user identifier."))
        }
        val summaryDocPath = "organisations/$orgId/childSummaries/$childKey"
        // Step 1: Ensure summary doc exists before issuing a code so Parent app self-link always finds the doc.
        if (bootstrapSummary != null && publisher != null) {
            onBootstrapStepChanged(ParentLinkBootstrapStep.PREPARING_PARENT_DATA)
            try {
                publisher.publishImmediate(orgId, bootstrapSummary, forceWrite = false).getOrThrow()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.BOOTSTRAP_SUMMARY, summaryDocPath, t)
                val wrapped = wrapFirestoreOperationError(
                    exception = t,
                    operationType = OperationType.WRITE,
                    path = summaryDocPath,
                    stepIndex = 1,
                    totalSteps = 2
                )
                return Result.failure(wrapped)
            }
        }

        // Step 2: Create parentLinkCodes/{code}
        onBootstrapStepChanged(ParentLinkBootstrapStep.CREATING_CODE)
        val record = ParentLinkCodeEngine.createLinkCode(
            orgId = orgId,
            schoolId = schoolId,
            childKey = childKey,
            childName = childName,
            createdByUid = createdByUid,
            nowMs = nowMs,
            maxUses = maxUses,
            ttlMs = ttlMs
        )
        val codeDocPath = "organisations/$orgId/parentLinkCodes/${record.code}"
        return try {
            val db = dbProvider()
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
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.CREATE_CODE, codeDocPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.CREATE,
                path = codeDocPath,
                stepIndex = if (bootstrapSummary != null) 2 else 1,
                totalSteps = if (bootstrapSummary != null) 2 else 1
            )
            Result.failure(wrapped)
        }
    }

    /**
     * Best-effort sync of `organisations/{orgId}/guardianLinks/{guardianUid}` so Firestore rules
     * allow verified guardians to participate in live community posts, PTM video rooms, and study resources.
     */
    suspend fun syncGuardianLinks(
        orgId: String,
        guardianUids: List<String>,
        active: Boolean = true
    ) {
        if (orgId.isBlank() || guardianUids.isEmpty()) return
        val db = runCatching { dbProvider() }.getOrNull() ?: return
        guardianUids.distinct().forEach { uid ->
            syncGuardianLink(orgId = orgId, guardianUid = uid, active = active, dbOverride = db)
        }
    }

    private suspend fun syncGuardianLink(
        orgId: String,
        guardianUid: String,
        active: Boolean,
        dbOverride: FirebaseFirestore? = null
    ) {
        val cleanUid = guardianUid.trim()
        if (orgId.isBlank() || cleanUid.isBlank()) return
        runCatching {
            val db = dbOverride ?: dbProvider()
            db.collection("organisations")
                .document(orgId)
                .collection("guardianLinks")
                .document(cleanUid)
                .set(
                    mapOf(
                        "uid" to cleanUid,
                        "orgId" to orgId,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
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
        val codeDocPath = "organisations/$orgId/parentLinkCodes/$cleanCode"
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
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.REVOKE_CODE, codeDocPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.UPDATE,
                path = codeDocPath
            )
            Result.failure(wrapped)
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
        val codesColPath = "organisations/$orgId/parentLinkCodes"
        return try {
            val db = dbProvider()
            val orgDoc = db.collection("organisations").document(orgId)
            val snap = orgDoc.collection("parentLinkCodes")
                .whereEqualTo("childKey", childKey)
                .get()
                .await()
            ReadMeter.recordOneShotGet(codesColPath, snap.size())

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
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.REVOKE_ALL_CODES, codesColPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.WRITE,
                path = codesColPath
            )
            Result.failure(wrapped)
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
        val summaryDocPath = "organisations/$orgId/childSummaries/$childKey"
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
            runCatching {
                val remaining = db.collection("organisations")
                    .document(orgId)
                    .collection("childSummaries")
                    .whereArrayContains("guardianUids", cleanUid)
                    .limit(1)
                    .get()
                    .await()
                if (remaining.isEmpty) {
                    syncGuardianLink(orgId = orgId, guardianUid = cleanUid, active = false, dbOverride = db)
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.REMOVE_GUARDIAN, summaryDocPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.UPDATE,
                path = summaryDocPath
            )
            Result.failure(wrapped)
        }
    }

    /**
     * Marks an existing `childSummaries/{childKey}` document as LEFT with its 30-day read-only window,
     * clearing heavy blocks (attendance/results/notices/diary/nextEvent/transport/photoUrl) while keeping
     * the existing fees/receipts block and linked `guardianUids` intact.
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
        val summaryColPath = "organisations/$orgId/childSummaries"
        val summaryDocPath = "$summaryColPath/$childKey"
        return try {
            val db = dbProvider()
            val docRef = db.collection("organisations")
                .document(orgId)
                .collection("childSummaries")
                .document(childKey)
            val snap = docRef.get().await()
            ReadMeter.recordOneShotGet(summaryColPath, if (snap.exists()) 1 else 0)
            if (!snap.exists()) return Result.success(Unit)

            val readOnlyUntilMs = ChildSummaryEngine.computeReadOnlyUntilMs(leftDateIso, fallbackNowMs)
            if (updatedSummary != null) {
                val mergeMap = FirestoreChildSummaryBatchWriter.buildPreservingGuardiansMergePayload(
                    updatedSummary.payload
                )
                docRef.set(
                    mergeMap,
                    SetOptions.mergeFields(FirestoreChildSummaryBatchWriter.MERGE_CONTENT_FIELD_NAMES)
                ).await()
            } else {
                val minimalLeftUpdate = linkedMapOf<String, Any>(
                    "status" to ChildSummaryContract.STATUS_LEFT,
                    "readOnlyUntilMs" to readOnlyUntilMs,
                    "updatedAtMs" to fallbackNowMs,
                    "publishedAtMs" to fallbackNowMs,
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
                    "photoUrl" to FieldValue.delete(),
                    "nextEvent" to FieldValue.delete(),
                    "transport" to FieldValue.delete(),
                    "curriculum" to FieldValue.delete(),
                    "library" to FieldValue.delete(),
                    "timetable" to FieldValue.delete(),
                    "calendar" to FieldValue.delete()
                )
                docRef.update(minimalLeftUpdate).await()
            }
            WriteMeter.recordWrite(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            runCatching {
                val remaining = db.collection("organisations")
                    .document(orgId)
                    .collection("childSummaries")
                    .whereArrayContains("guardianUids", cleanUid)
                    .limit(1)
                    .get()
                    .await()
                if (remaining.isEmpty) {
                    syncGuardianLink(orgId = orgId, guardianUid = cleanUid, active = false, dbOverride = db)
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(ChildSummaryPublisher.COLLECTION_LABEL, 1)
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.MARK_SUMMARY_LEFT, summaryDocPath, t)
            val wrapped = wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.UPDATE,
                path = summaryDocPath
            )
            Result.failure(wrapped)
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

/**
 * Live Firestore implementation of [ParentLinkSelfTestBackend] for the 7-step Self-Test screen.
 */
class FirestoreParentLinkSelfTestBackend(
    private val dbProvider: () -> FirebaseFirestore,
    private val parentLinkRepo: ParentLinkRepository,
    private val childSummaryPublisher: ChildSummaryPublisher,
    private val summaryBuilderForChildKey: (String, List<String>) -> BuiltChildSummary?
) : ParentLinkSelfTestBackend {

    override suspend fun runStepACheckMembership(
        orgId: String,
        schoolId: String,
        userUid: String
    ): ParentLinkSelfTestBackend.StepAMembershipOutcome {
        val db = dbProvider()
        val orgRef = db.collection("organisations").document(orgId)
        val memberRef = orgRef.collection("members").document(userUid)

        val memberSnap = memberRef.get().await()
        ReadMeter.recordOneShotGet("organisations/$orgId/members", if (memberSnap.exists()) 1 else 0)

        val orgSnap = orgRef.get().await()
        ReadMeter.recordOneShotGet("organisations", if (orgSnap.exists()) 1 else 0)

        val status = memberSnap.getString("status").orEmpty()
        val role = memberSnap.getString("role").orEmpty()
        val permsMap = memberSnap.get("permissions") as? Map<*, *>
        val moduleSummary = if (role == "OWNER") {
            "OWNER (all modules edit)"
        } else {
            val keys = listOf("settings", "students", "studentRegister", "fees", "attendance")
            keys.joinToString(", ") { k -> "$k=${(permsMap?.get(k) as? String) ?: "none"}" }
        }
        return ParentLinkSelfTestBackend.StepAMembershipOutcome(
            userUid = userUid,
            orgId = orgId,
            schoolId = schoolId,
            memberDocExists = memberSnap.exists(),
            memberStatus = status,
            roleLabel = role.ifBlank { "UNKNOWN" },
            moduleSummary = moduleSummary,
            orgDocExists = orgSnap.exists()
        )
    }

    override suspend fun runStepBReadSummary(
        orgId: String,
        childKey: String
    ): ParentLinkSelfTestBackend.StepBReadSummaryOutcome {
        val db = dbProvider()
        val snap = db.collection("organisations")
            .document(orgId)
            .collection("childSummaries")
            .document(childKey)
            .get()
            .await()
        ReadMeter.recordOneShotGet("organisations/$orgId/childSummaries", if (snap.exists()) 1 else 0)
        val guardians = (snap.get("guardianUids") as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()
        return ParentLinkSelfTestBackend.StepBReadSummaryOutcome(
            exists = snap.exists(),
            status = snap.getString("status").orEmpty().ifBlank { ChildSummaryContract.STATUS_ACTIVE },
            guardianUids = guardians,
            updatedAtMs = snap.getLong("updatedAtMs") ?: 0L
        )
    }

    override suspend fun runStepCBuildAndWriteSummary(
        orgId: String,
        schoolId: String,
        childKey: String,
        existingSummaryExists: Boolean,
        existingGuardians: List<String>
    ): ParentLinkSelfTestBackend.StepCWriteSummaryOutcome {
        val built = summaryBuilderForChildKey(childKey, existingGuardians)
            ?: throw IllegalStateException("Selected student not found in active memory state.")
        val validation = ChildSummaryLocalSchemaValidator.validate(
            orgId = orgId,
            childKey = childKey,
            payload = built.payload
        )
        if (!validation.valid) {
            throw IllegalStateException("Local schema check failed: ${validation.failureReasonEn}")
        }
        childSummaryPublisher.markLocalHash(
            orgId = orgId,
            childKey = childKey,
            hash = "",
            exists = existingSummaryExists
        )
        childSummaryPublisher.publishImmediate(
            orgId = orgId,
            summary = built,
            forceWrite = true
        ).getOrThrow()
        return ParentLinkSelfTestBackend.StepCWriteSummaryOutcome(
            payloadByteSize = built.estimatedBytes,
            mergedPreservingGuardians = existingSummaryExists
        )
    }

    override suspend fun runStepDQueryCodes(
        orgId: String,
        childKey: String
    ): ParentLinkSelfTestBackend.StepDQueryCodesOutcome {
        val db = dbProvider()
        val nowMs = System.currentTimeMillis()
        val snap = db.collection("organisations")
            .document(orgId)
            .collection("parentLinkCodes")
            .whereEqualTo("childKey", childKey)
            .get()
            .await()
        ReadMeter.recordOneShotGet("organisations/$orgId/parentLinkCodes", snap.size())
        val records = snap.documents.mapNotNull { ParentLinkCodeRecord.fromMap(it.id, it.data) }
        val activeCount = records.count { it.isUsable(nowMs) }
        return ParentLinkSelfTestBackend.StepDQueryCodesOutcome(
            totalMatchingCodes = snap.size(),
            activeCodesCount = activeCount
        )
    }

    override suspend fun runStepECreateTempCode(
        orgId: String,
        schoolId: String,
        childKey: String,
        userUid: String
    ): ParentLinkSelfTestBackend.StepECreateTempCodeOutcome {
        val record = parentLinkRepo.createLinkCode(
            orgId = orgId,
            schoolId = schoolId,
            childKey = childKey,
            childName = "",
            createdByUid = userUid,
            bootstrapSummary = null,
            publisher = null,
            maxUses = 1,
            ttlMs = ParentLinkSelfTestRunner.TEMP_TEST_CODE_TTL_MS
        ).getOrThrow()

        val db = dbProvider()
        val readBack = db.collection("organisations")
            .document(orgId)
            .collection("parentLinkCodes")
            .document(record.code)
            .get()
            .await()
        ReadMeter.recordOneShotGet("organisations/$orgId/parentLinkCodes", if (readBack.exists()) 1 else 0)
        return ParentLinkSelfTestBackend.StepECreateTempCodeOutcome(
            code = record.code,
            verifiedOnServer = readBack.exists() && readBack.getString("childKey") == childKey,
            expiresAtMs = record.expiresAtMs
        )
    }

    override suspend fun runStepFRevokeTempCode(orgId: String, code: String) {
        parentLinkRepo.revokeLinkCode(orgId = orgId, code = code).getOrThrow()
    }

    override suspend fun runStepGCollectionGroupCheck(userUid: String): Int {
        val db = dbProvider()
        val snap = db.collectionGroup("childSummaries")
            .whereArrayContains("guardianUids", userUid)
            .get()
            .await()
        ReadMeter.recordOneShotGet("collectionGroup/childSummaries", snap.size())
        return snap.size()
    }

    override fun currentTotalReads(): Int = ReadMeter.totalOneShotCalls()

    override fun currentTotalWrites(): Int = WriteMeter.totalWrites()
}
