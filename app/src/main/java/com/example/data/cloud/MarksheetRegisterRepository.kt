package com.example.data.cloud

import com.example.domain.MarksheetRegisterAccessEvaluator
import com.example.domain.MarksheetRegisterEngine
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MarksheetRegisterStatus
import com.example.domain.MarksheetTransitionResult
import com.example.domain.MemberAccessProfile
import com.example.util.OperationType
import com.example.util.formatTaggedSyncError
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

data class CloudMarksheetRegisterSnapshot(
    val records: List<MarksheetRegisterRecord> = emptyList(),
    val hasMoreRecords: Boolean = false,
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

/**
 * Owner-only Cloud Repository for the Marksheet Register (`marksheetRegisters` + `marksheetCounters`).
 *
 * - Bounded real-time listener (page size 50 ordered by `issuedAtMs DESC`) only attached while
 *   `ModuleKey.MARKSHEET_REGISTER` is in demand AND current user is Owner.
 * - Cursor pagination via `startAfter` one-shot `.get()`.
 * - Atomic serial allocation (`MS-{session}-{running}`) inside Firestore `runTransaction`.
 */
class MarksheetRegisterRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

    private val liveTailByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val pagedCursorByOrg = ConcurrentHashMap<String, DocumentSnapshot>()

    fun clearSyncError() {
        _syncError.value = null
        lastRetryAction = null
    }

    fun retrySync(): Boolean {
        val retry = lastRetryAction ?: return false
        _syncError.value = null
        lastRetryAction = null
        return try {
            retry()
            true
        } catch (e: Exception) {
            _syncError.value = friendlyFirestoreErrorMessage(e, "Retry failed.")
            false
        }
    }

    fun resetPagination(orgId: String? = null) {
        if (orgId.isNullOrBlank()) {
            liveTailByOrg.clear()
            pagedCursorByOrg.clear()
        } else {
            liveTailByOrg.remove(orgId)
            pagedCursorByOrg.remove(orgId)
        }
    }

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Must be signed in to perform this action.")

    private fun handleFlowError(e: Throwable, path: String) {
        if (e is CancellationException) throw e
        val ffe = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
        if (ffe != null) {
            handleFirestoreError(ffe, OperationType.LIST, path)
        }
    }

    fun observeMarksheetRegister(
        orgId: String,
        member: MemberAccessProfile,
        currentUid: String,
        limit: Int = CollectionQueryLimits.MARKSHEET_REGISTER_PAGE_SIZE
    ): Flow<CloudMarksheetRegisterSnapshot> {
        if (orgId.isBlank() || currentUid.isBlank() || !MarksheetRegisterAccessEvaluator.canViewRegister(member)) {
            return flowOf(CloudMarksheetRegisterSnapshot())
        }
        val pageLimit = limit.coerceAtLeast(1)
        val collectionPath = "organisations/$orgId/marksheetRegisters"
        val orgRef = db.collection("organisations").document(orgId)

        return SharedCollectionListeners
            .observeQuery(
                orgId = orgId,
                collectionPath = collectionPath,
                queryKey = "latest_$pageLimit",
                includeMetadataChanges = true
            ) {
                orgRef.collection("marksheetRegisters")
                    .orderBy("issuedAtMs", Query.Direction.DESCENDING)
                    .limit(pageLimit.toLong())
            }
            .map { snap ->
                val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                val lastDoc = snap.documents.lastOrNull()
                if (lastDoc != null) {
                    liveTailByOrg[orgId] = lastDoc
                } else {
                    liveTailByOrg.remove(orgId)
                }
                val records = snap.documents.mapNotNull { doc ->
                    MarksheetRegisterRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                }.sortedByDescending { it.issuedAtMs }

                CloudMarksheetRegisterSnapshot(
                    records = records,
                    hasMoreRecords = snap.documents.size >= pageLimit,
                    pendingWriteCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                    isFromCache = snap.metadata.isFromCache()
                )
            }
            .catch { e ->
                handleFlowError(e, collectionPath)
                emit(CloudMarksheetRegisterSnapshot())
            }
    }

    suspend fun fetchNextMarksheetRegisterPage(
        orgId: String,
        member: MemberAccessProfile,
        limit: Int = CollectionQueryLimits.MARKSHEET_REGISTER_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<MarksheetRegisterRecord>> {
        if (!MarksheetRegisterAccessEvaluator.canViewRegister(member)) {
            return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        }
        val cursor = pagedCursorByOrg[orgId] ?: liveTailByOrg[orgId]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/marksheetRegisters"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("marksheetRegisters")
                .orderBy("issuedAtMs", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val docs = snap.documents
            docs.lastOrNull()?.let { pagedCursorByOrg[orgId] = it }
            val items = docs.mapNotNull { doc ->
                MarksheetRegisterRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
            }
            Result.success(
                CollectionQueryLimits.CursorPageResult(
                    items = items,
                    hasMore = docs.size >= limit
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun issueMarksheetTransaction(
        orgId: String,
        member: MemberAccessProfile,
        draftRecord: MarksheetRegisterRecord,
        actorName: String
    ): Result<MarksheetRegisterRecord> {
        if (!MarksheetRegisterAccessEvaluator.canIssueOrManage(member)) {
            return Result.failure(SecurityException("Only the Owner can issue official marksheets."))
        }
        val path = "organisations/$orgId/marksheetRegisters"
        return try {
            val uid = requireUid()
            val cleanActor = actorName.trim().ifBlank { orgRepo.currentEditorName() }.ifBlank { "Owner" }.take(120)
            val orgRef = db.collection("organisations").document(orgId)
            val counterId = MarksheetRegisterEngine.counterDocId(draftRecord.schoolId, draftRecord.session)
            val counterRef = orgRef.collection("marksheetCounters").document(counterId)

            val committed = db.runTransaction { txn ->
                val counterSnap = txn.get(counterRef)
                val currentSeq = (counterSnap.getLong("lastSequenceNo") ?: 0L).toInt().coerceAtLeast(0)
                val nextSeq = currentSeq + 1
                val serial = MarksheetRegisterEngine.formatSerial(draftRecord.session, nextSeq)
                val docId = MarksheetRegisterRecord.makeDocId(draftRecord.schoolId, draftRecord.session, serial)
                val recordRef = orgRef.collection("marksheetRegisters").document(docId)

                txn.set(
                    counterRef,
                    mapOf(
                        "schoolId" to draftRecord.schoolId.trim().take(128),
                        "session" to draftRecord.session.trim().take(30),
                        "lastSequenceNo" to nextSeq.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val finalRecord = draftRecord.copy(
                    id = docId,
                    serial = serial,
                    sequenceNo = nextSeq,
                    issuedByUid = uid,
                    issuedByName = cleanActor,
                    status = MarksheetRegisterStatus.ISSUED
                )
                val payload = finalRecord.toCreateFirestoreMap().toMutableMap().apply {
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                txn.set(recordRef, payload)
                finalRecord
            }.await()

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "MARKSHEET_ISSUED",
                targetType = "marksheetRegister",
                targetId = committed.id,
                summary = "Issued marksheet ${committed.serial} (${committed.examScopeKey}) for ${committed.studentName} (${committed.className}-${committed.section})",
                schoolId = committed.schoolId
            )
            Result.success(committed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            _syncError.value = formatTaggedSyncError(e, "Failed to issue marksheet.", OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelMarksheet(
        orgId: String,
        member: MemberAccessProfile,
        record: MarksheetRegisterRecord,
        reason: String,
        actorName: String
    ): Result<MarksheetRegisterRecord> {
        if (!MarksheetRegisterAccessEvaluator.canIssueOrManage(member)) {
            return Result.failure(SecurityException("Only the Owner can cancel an issued marksheet."))
        }
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanActor = actorName.trim().ifBlank { orgRepo.currentEditorName() }.ifBlank { "Owner" }.take(120)
        val transition = MarksheetRegisterEngine.applyCancel(
            record = record,
            reason = reason,
            cancelledByUid = uid,
            cancelledByName = cleanActor
        )
        if (transition is MarksheetTransitionResult.Error) {
            return Result.failure(IllegalArgumentException(transition.messageEn))
        }
        val updated = (transition as MarksheetTransitionResult.Success).record
        val path = "organisations/$orgId/marksheetRegisters/${record.id}"
        return try {
            db.collection("organisations").document(orgId)
                .collection("marksheetRegisters").document(record.id)
                .update(
                    mapOf(
                        "status" to MarksheetRegisterStatus.CANCELLED.wireValue,
                        "cancelReason" to updated.cancelReason.take(300),
                        "cancelledAtMs" to updated.cancelledAtMs,
                        "cancelledByUid" to uid,
                        "cancelledByName" to cleanActor,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "MARKSHEET_CANCELLED",
                targetType = "marksheetRegister",
                targetId = record.id,
                summary = "Cancelled marksheet ${record.serial} for ${record.studentName}: ${updated.cancelReason}",
                schoolId = record.schoolId
            )
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            _syncError.value = formatTaggedSyncError(e, "Failed to cancel marksheet.", OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reissueMarksheetTransaction(
        orgId: String,
        member: MemberAccessProfile,
        oldRecord: MarksheetRegisterRecord,
        freshDraftRecord: MarksheetRegisterRecord,
        cancelReasonIfActive: String,
        actorName: String
    ): Result<MarksheetRegisterRecord> {
        if (!MarksheetRegisterAccessEvaluator.canIssueOrManage(member)) {
            return Result.failure(SecurityException("Only the Owner can re-issue marksheets."))
        }
        MarksheetRegisterEngine.validateReissueTarget(oldRecord)?.let { (errEn, _) ->
            return Result.failure(IllegalStateException(errEn))
        }
        val path = "organisations/$orgId/marksheetRegisters"
        return try {
            val uid = requireUid()
            val cleanActor = actorName.trim().ifBlank { orgRepo.currentEditorName() }.ifBlank { "Owner" }.take(120)
            val orgRef = db.collection("organisations").document(orgId)
            val counterId = MarksheetRegisterEngine.counterDocId(freshDraftRecord.schoolId, freshDraftRecord.session)
            val counterRef = orgRef.collection("marksheetCounters").document(counterId)
            val oldRef = orgRef.collection("marksheetRegisters").document(oldRecord.id)

            val committed = db.runTransaction { txn ->
                val counterSnap = txn.get(counterRef)
                val oldSnap = txn.get(oldRef)
                if (!oldSnap.exists()) {
                    throw IllegalStateException("Original marksheet record not found.")
                }
                val existingReplaced = (oldSnap.getString("replacedBySerial") ?: "").trim()
                if (existingReplaced.isNotEmpty()) {
                    throw IllegalStateException("Already replaced by $existingReplaced.")
                }
                val currentSeq = (counterSnap.getLong("lastSequenceNo") ?: 0L).toInt().coerceAtLeast(0)
                val nextSeq = currentSeq + 1
                val newSerial = MarksheetRegisterEngine.formatSerial(freshDraftRecord.session, nextSeq)
                val newDocId = MarksheetRegisterRecord.makeDocId(
                    freshDraftRecord.schoolId,
                    freshDraftRecord.session,
                    newSerial
                )
                val newRef = orgRef.collection("marksheetRegisters").document(newDocId)

                txn.set(
                    counterRef,
                    mapOf(
                        "schoolId" to freshDraftRecord.schoolId.trim().take(128),
                        "session" to freshDraftRecord.session.trim().take(30),
                        "lastSequenceNo" to nextSeq.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val oldStatus = (oldSnap.getString("status") ?: "ISSUED").trim()
                if (oldStatus == MarksheetRegisterStatus.ISSUED.wireValue) {
                    val nowMs = System.currentTimeMillis()
                    val reason = cancelReasonIfActive.trim().ifBlank { "Re-issued as $newSerial" }.take(300)
                    txn.update(
                        oldRef,
                        mapOf(
                            "status" to MarksheetRegisterStatus.CANCELLED.wireValue,
                            "cancelReason" to reason,
                            "cancelledAtMs" to nowMs,
                            "cancelledByUid" to uid,
                            "cancelledByName" to cleanActor,
                            "replacedBySerial" to newSerial,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    txn.update(
                        oldRef,
                        mapOf(
                            "replacedBySerial" to newSerial,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val finalNew = freshDraftRecord.copy(
                    id = newDocId,
                    serial = newSerial,
                    sequenceNo = nextSeq,
                    issuedByUid = uid,
                    issuedByName = cleanActor,
                    replacesSerial = oldRecord.serial,
                    status = MarksheetRegisterStatus.ISSUED
                )
                val payload = finalNew.toCreateFirestoreMap().toMutableMap().apply {
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                txn.set(newRef, payload)
                finalNew
            }.await()

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "MARKSHEET_REISSUED",
                targetType = "marksheetRegister",
                targetId = committed.id,
                summary = "Re-issued marksheet ${committed.serial} replacing ${oldRecord.serial} for ${committed.studentName}",
                schoolId = committed.schoolId
            )
            Result.success(committed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            _syncError.value = formatTaggedSyncError(e, "Failed to re-issue marksheet.", OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordReprint(
        orgId: String,
        member: MemberAccessProfile,
        record: MarksheetRegisterRecord
    ): Result<MarksheetRegisterRecord> {
        if (!MarksheetRegisterAccessEvaluator.canIssueOrManage(member)) {
            return Result.failure(SecurityException("Only the Owner can reprint registered marksheets."))
        }
        val path = "organisations/$orgId/marksheetRegisters/${record.id}"
        val nowMs = System.currentTimeMillis()
        return try {
            requireUid()
            db.collection("organisations").document(orgId)
                .collection("marksheetRegisters").document(record.id)
                .update(
                    mapOf(
                        "reprintCount" to FieldValue.increment(1L),
                        "lastReprintedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            val updated = MarksheetRegisterEngine.applyReprint(record, reprintedAtMs = nowMs)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "MARKSHEET_REPRINTED",
                targetType = "marksheetRegister",
                targetId = record.id,
                summary = "Reprinted marksheet ${record.serial} (reprint #${updated.reprintCount}) for ${record.studentName}",
                schoolId = record.schoolId
            )
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
