package com.example.data.cloud

import android.util.Log
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.AuxCarryCollection
import com.example.domain.AuxCarryInputRow
import com.example.domain.AuxCarryPermissionSet
import com.example.domain.AuxCarryPreviewSummary
import com.example.domain.AuxCarrySourceSnapshot
import com.example.domain.AuxCarryWriteOp
import com.example.domain.AuxUndoOp
import com.example.domain.LibraryLoanRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.PromotionAuxCarryPlanner
import com.example.domain.PromotionRecord
import com.example.domain.StudentConsentRecord
import com.example.domain.StudentDocumentsRecord
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentInfoRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class AuxCarryExecutionResult(
    val skippedFlagOff: Boolean = false,
    val writtenOpsCount: Int = 0,
    val preview: AuxCarryPreviewSummary? = null,
    val errorCount: Int = 0
)

data class AuxUndoExecutionResult(
    val skippedFlagOff: Boolean = false,
    val executedOpsCount: Int = 0,
    val skippedNoPermissionCount: Int = 0,
    val skippedManualPickupCount: Int = 0
)

/**
 * TASK D6-2 (Part 1) — Permission-gated, idempotent, batched Firestore execution layer
 * for auxiliary student data carry-forward during session promotion.
 *
 * Guarantees:
 * 1. Strictly gated behind [PromotionContinuityFlags.isCarryAuxActive] (`false` by default).
 *    When OFF, makes ZERO Firestore reads or writes.
 * 2. Zero unbounded listeners (`snapshots()` is NEVER used here).
 * 3. Paginated `whereEqualTo("schoolId", schoolId).orderBy(FieldPath.documentId()).limit(300)`.
 * 4. Strictly <= 400 ops per `WriteBatch`.
 * 5. Never logs student names, guardian names, mobiles, or IDs.
 * 6. Checks existing `firestore.rules` permissions per collection before reading or writing.
 */
class PromotionAuxCarryRepository(
    private val dbProvider: () -> FirebaseFirestore = { FirestoreProvider.getConfiguredDatabaseOrDefault() },
    private val authProvider: () -> FirebaseAuth = { Firebase.auth }
) {
    companion object {
        private const val TAG = "PromotionAuxCarry"
        const val PAGE_SIZE: Long = 300L
    }

    suspend fun fetchAuxPreview(
        orgId: String,
        schoolId: String,
        fromSession: String,
        toSession: String,
        rows: List<AuxCarryInputRow>,
        member: MemberAccessProfile?,
        copyConcessionsAndInstallments: Boolean,
        cachedLoans: List<LibraryLoanRecord> = emptyList(),
        cachedPromotions: List<PromotionRecord> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): Result<AuxCarryPreviewSummary> {
        if (!PromotionContinuityFlags.isCarryAuxActive()) {
            return Result.success(
                AuxCarryPreviewSummary(
                    fromSession = fromSession,
                    toSession = toSession,
                    collections = emptyList(),
                    copyConcessionsAndInstallments = copyConcessionsAndInstallments
                )
            )
        }
        if (orgId.isBlank() || schoolId.isBlank() || rows.isEmpty()) {
            return Result.success(
                AuxCarryPreviewSummary(
                    fromSession = fromSession,
                    toSession = toSession,
                    collections = emptyList(),
                    copyConcessionsAndInstallments = copyConcessionsAndInstallments
                )
            )
        }
        return try {
            val permissions = AuxCarryPermissionSet.fromAccessProfile(member, schoolId)
            val sources = loadSources(
                orgId = orgId,
                schoolId = schoolId,
                rows = rows,
                permissions = permissions,
                copyConcessionsAndInstallments = copyConcessionsAndInstallments,
                fromSession = fromSession,
                toSession = toSession,
                cachedLoans = cachedLoans,
                cachedPromotions = cachedPromotions
            )
            val plan = PromotionAuxCarryPlanner.buildAuxCarryPlan(
                schoolId = schoolId,
                fromSession = fromSession,
                toSession = toSession,
                rows = rows,
                sources = sources,
                permissions = permissions,
                copyConcessionsAndInstallments = copyConcessionsAndInstallments,
                nowMs = nowMs
            )
            Result.success(plan.preview)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun carryAuxForPromotion(
        orgId: String,
        schoolId: String,
        fromSession: String,
        toSession: String,
        rows: List<AuxCarryInputRow>,
        member: MemberAccessProfile?,
        actorName: String,
        copyConcessionsAndInstallments: Boolean,
        cachedLoans: List<LibraryLoanRecord> = emptyList(),
        cachedPromotions: List<PromotionRecord> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): Result<AuxCarryExecutionResult> {
        if (!PromotionContinuityFlags.isCarryAuxActive()) {
            return Result.success(AuxCarryExecutionResult(skippedFlagOff = true))
        }
        if (orgId.isBlank() || schoolId.isBlank() || rows.isEmpty()) {
            return Result.success(AuxCarryExecutionResult())
        }

        return try {
            val uid = authProvider().currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: return Result.failure(SecurityException("Authentication required for auxiliary carry-forward."))
            val safeActorName = actorName.trim().ifBlank { "Staff" }.take(120)
            val permissions = AuxCarryPermissionSet.fromAccessProfile(member, schoolId)

            val sources = loadSources(
                orgId = orgId,
                schoolId = schoolId,
                rows = rows,
                permissions = permissions,
                copyConcessionsAndInstallments = copyConcessionsAndInstallments,
                fromSession = fromSession,
                toSession = toSession,
                cachedLoans = cachedLoans,
                cachedPromotions = cachedPromotions
            )

            val plan = PromotionAuxCarryPlanner.buildAuxCarryPlan(
                schoolId = schoolId,
                fromSession = fromSession,
                toSession = toSession,
                rows = rows,
                sources = sources,
                permissions = permissions,
                copyConcessionsAndInstallments = copyConcessionsAndInstallments,
                nowMs = nowMs
            )

            val db = dbProvider()
            val orgRef = db.collection("organisations").document(orgId)
            var written = 0

            for (chunk in plan.chunkedOps()) {
                val batch = db.batch()
                for (op in chunk) {
                    applyWriteOp(
                        batch = batch,
                        orgRef = orgRef,
                        op = op,
                        uid = uid,
                        actorName = safeActorName,
                        nowMs = nowMs
                    )
                }
                batch.commit().await()
                written += chunk.size
            }

            runCatching { Log.i(TAG, "Aux carry completed: ops=$written batches=${plan.chunkedOps().size}") }
            Result.success(
                AuxCarryExecutionResult(
                    skippedFlagOff = false,
                    writtenOpsCount = written,
                    preview = plan.preview
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "Aux carry failed: ${t::class.java.simpleName}") }
            Result.failure(t)
        }
    }

    suspend fun undoAuxCarryForTransition(
        orgId: String,
        schoolId: String,
        toSession: String,
        createdStudentDocIds: List<String>,
        member: MemberAccessProfile?,
        actorName: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<AuxUndoExecutionResult> {
        if (!PromotionContinuityFlags.isCarryAuxActive()) {
            return Result.success(AuxUndoExecutionResult(skippedFlagOff = true))
        }
        if (orgId.isBlank() || schoolId.isBlank() || createdStudentDocIds.isEmpty()) {
            return Result.success(AuxUndoExecutionResult())
        }
        return try {
            val uid = authProvider().currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: return Result.failure(SecurityException("Authentication required for auxiliary undo."))
            val safeActorName = actorName.trim().ifBlank { "Staff" }.take(120)
            val permissions = AuxCarryPermissionSet.fromAccessProfile(member, schoolId)
            val db = dbProvider()
            val orgRef = db.collection("organisations").document(orgId)
            val createdSet = createdStudentDocIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

            val pickupsByStudent = if (permissions.canDeletePickups) {
                fetchPickupIdsByStudentPaginated(
                    col = orgRef.collection("studentAuthorizedPickups"),
                    schoolId = schoolId,
                    targetStudentIds = createdSet
                )
            } else emptyMap()

            val overridesByStudent = if (permissions.canDeleteFeeOverrides || permissions.canEditFeeOverrides) {
                fetchFeeOverridesByStudentPaginated(
                    col = orgRef.collection("studentFeeOverrides"),
                    schoolId = schoolId,
                    session = toSession,
                    targetStudentIds = createdSet
                )
            } else emptyMap()

            val undoPlan = PromotionAuxCarryPlanner.buildAuxUndoPlan(
                createdStudentDocIds = createdSet,
                existingPickupDocIdsByStudentId = pickupsByStudent,
                existingFeeOverridesByDocId = overridesByStudent,
                permissions = permissions,
                nowMs = nowMs
            )

            var executed = 0
            for (chunk in undoPlan.chunkedOps()) {
                val batch = db.batch()
                for (op in chunk) {
                    when (op) {
                        is AuxUndoOp.DeleteDoc -> {
                            batch.delete(collectionFor(orgRef, op.collection).document(op.docId))
                        }
                        is AuxUndoOp.ClearConcessionAndInstallmentFields -> {
                            val ref = orgRef.collection("studentFeeOverrides").document(op.docId)
                            val payload = op.updatedOverride.toFirestoreMap(uid, safeActorName, nowMs) +
                                mapOf("updatedAt" to FieldValue.serverTimestamp())
                            batch.update(ref, payload)
                        }
                    }
                }
                batch.commit().await()
                executed += chunk.size
            }

            runCatching { Log.i(TAG, "Aux undo completed: ops=$executed skippedPerm=${undoPlan.skippedNoPermissionCount}") }
            Result.success(
                AuxUndoExecutionResult(
                    skippedFlagOff = false,
                    executedOpsCount = executed,
                    skippedNoPermissionCount = undoPlan.skippedNoPermissionCount,
                    skippedManualPickupCount = undoPlan.skippedManualPickupCount
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { Log.w(TAG, "Aux undo failed: ${t::class.java.simpleName}") }
            Result.failure(t)
        }
    }

    private fun applyWriteOp(
        batch: com.google.firebase.firestore.WriteBatch,
        orgRef: DocumentReference,
        op: AuxCarryWriteOp,
        uid: String,
        actorName: String,
        nowMs: Long
    ) {
        when (op) {
            is AuxCarryWriteOp.WriteStudentInfo -> {
                val ref = orgRef.collection("studentInfo").document(op.record.studentId)
                val payload = StudentInfoCloudRepository.buildFullCreatePayload(
                    record = op.record,
                    uid = uid,
                    nowMs = nowMs,
                    createdAtValue = FieldValue.serverTimestamp(),
                    updatedAtValue = FieldValue.serverTimestamp()
                )
                batch.set(ref, payload)
            }
            is AuxCarryWriteOp.WriteStudentDocuments -> {
                val ref = orgRef.collection("studentDocuments").document(op.record.studentId)
                val payload = op.record.toFirestoreMap(uid, actorName, nowMs) + mapOf(
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(ref, payload)
            }
            is AuxCarryWriteOp.WriteConsentRecord -> {
                val ref = orgRef.collection("consentRecords").document(op.record.studentId)
                val baseMap = op.record.toFirestoreMap(uid, actorName, nowMs)
                if (op.isMerge) {
                    batch.update(ref, baseMap + mapOf("updatedAt" to FieldValue.serverTimestamp()))
                } else {
                    batch.set(
                        ref,
                        baseMap + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            is AuxCarryWriteOp.WriteAuthorizedPickup -> {
                val ref = orgRef.collection("studentAuthorizedPickups").document(op.person.id)
                val payload = op.person.copy(
                    updatedByUid = uid,
                    updatedByName = actorName,
                    updatedAtMs = nowMs
                ).toFirestoreMap(
                    createdAtTimestamp = FieldValue.serverTimestamp(),
                    updatedAtTimestamp = FieldValue.serverTimestamp()
                )
                batch.set(ref, payload)
            }
            is AuxCarryWriteOp.WriteFeeOverrideConcession -> {
                val ref = orgRef.collection("studentFeeOverrides").document(op.overrideRecord.id)
                val baseMap = op.overrideRecord.toFirestoreMap(uid, actorName, nowMs)
                if (op.isNewDoc) {
                    batch.set(
                        ref,
                        baseMap + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.update(ref, baseMap + mapOf("updatedAt" to FieldValue.serverTimestamp()))
                }
            }
        }
    }

    private fun collectionFor(orgRef: DocumentReference, col: AuxCarryCollection): CollectionReference =
        when (col) {
            AuxCarryCollection.STUDENT_INFO -> orgRef.collection("studentInfo")
            AuxCarryCollection.STUDENT_DOCUMENTS -> orgRef.collection("studentDocuments")
            AuxCarryCollection.CONSENT_RECORDS -> orgRef.collection("consentRecords")
            AuxCarryCollection.AUTHORIZED_PICKUPS -> orgRef.collection("studentAuthorizedPickups")
            AuxCarryCollection.FEE_CONCESSION_INSTALLMENT -> orgRef.collection("studentFeeOverrides")
            AuxCarryCollection.LIBRARY_LOANS -> orgRef.collection("libraryLoans")
        }

    private suspend fun loadSources(
        orgId: String,
        schoolId: String,
        rows: List<AuxCarryInputRow>,
        permissions: AuxCarryPermissionSet,
        copyConcessionsAndInstallments: Boolean,
        fromSession: String,
        toSession: String,
        cachedLoans: List<LibraryLoanRecord>,
        cachedPromotions: List<PromotionRecord>
    ): AuxCarrySourceSnapshot {
        val db = dbProvider()
        val orgRef = db.collection("organisations").document(orgId)
        val neededIds = rows.flatMap { listOf(it.oldStudentDocId.trim(), it.newStudentDocId.trim()) }
            .filter { it.isNotEmpty() }
            .toSet()

        val infoMap = if (permissions.canEditStudentInfo) {
            fetchSchoolDocsPaginated(orgRef.collection("studentInfo"), schoolId, neededIds) {
                StudentInfoCloudRepository.fromMap(it.id, it.data)
            }
        } else emptyMap<String, StudentInfoRecord>()

        val docsMap = if (permissions.canEditStudentDocuments) {
            fetchSchoolDocsPaginated(orgRef.collection("studentDocuments"), schoolId, neededIds) {
                StudentDocumentsRecord.fromMap(it.id, it.data)
            }
        } else emptyMap<String, StudentDocumentsRecord>()

        val consentMap = if (permissions.canEditConsentRecords) {
            fetchSchoolDocsPaginated(orgRef.collection("consentRecords"), schoolId, neededIds) {
                StudentConsentRecord.fromMap(it.id, it.data)
            }
        } else emptyMap<String, StudentConsentRecord>()

        val pickupsMap = if (permissions.canEditAuthorizedPickups) {
            fetchPickupsPaginated(orgRef.collection("studentAuthorizedPickups"), schoolId, neededIds)
        } else emptyMap()

        val oldOvMap: Map<String, StudentFeeOverride>
        val newOvMap: Map<String, StudentFeeOverride>
        if (copyConcessionsAndInstallments && permissions.canEditFeeOverrides) {
            oldOvMap = fetchFeeOverridesByStudentPaginated(
                orgRef.collection("studentFeeOverrides"),
                schoolId,
                fromSession,
                neededIds
            )
            newOvMap = fetchFeeOverridesByStudentPaginated(
                orgRef.collection("studentFeeOverrides"),
                schoolId,
                toSession,
                neededIds
            )
        } else {
            oldOvMap = emptyMap()
            newOvMap = emptyMap()
        }

        return AuxCarrySourceSnapshot(
            studentInfoByDocId = infoMap,
            studentDocumentsByDocId = docsMap,
            consentRecordsByDocId = consentMap,
            authorizedPickupsByStudentId = pickupsMap,
            oldFeeOverridesByDocId = oldOvMap,
            existingNewFeeOverridesByDocId = newOvMap,
            libraryLoans = cachedLoans,
            promotionRecordsForLineage = cachedPromotions
        )
    }

    private suspend fun <T> fetchSchoolDocsPaginated(
        col: CollectionReference,
        schoolId: String,
        neededIds: Set<String>,
        mapper: (DocumentSnapshot) -> T?
    ): Map<String, T> {
        val result = LinkedHashMap<String, T>()
        if (neededIds.isEmpty()) return result
        if (neededIds.size <= 30) {
            for (id in neededIds) {
                val snap = col.document(id).get().await()
                if (snap.exists() && snap.getString("schoolId") == schoolId) {
                    mapper(snap)?.let { result[snap.id] = it }
                }
            }
            return result
        }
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
                if (doc.id in neededIds) {
                    mapper(doc)?.let { result[doc.id] = it }
                }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }

    private suspend fun fetchPickupsPaginated(
        col: CollectionReference,
        schoolId: String,
        neededStudentIds: Set<String>
    ): Map<String, List<AuthorizedPickupPerson>> {
        val result = LinkedHashMap<String, MutableList<AuthorizedPickupPerson>>()
        if (neededStudentIds.isEmpty()) return result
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
                val parsed = AuthorizedPickupPerson.fromMap(doc.id, doc.data) ?: continue
                if (parsed.studentId in neededStudentIds) {
                    result.getOrPut(parsed.studentId) { mutableListOf() }.add(parsed)
                }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }

    private suspend fun fetchPickupIdsByStudentPaginated(
        col: CollectionReference,
        schoolId: String,
        targetStudentIds: Set<String>
    ): Map<String, List<String>> {
        val result = LinkedHashMap<String, MutableList<String>>()
        if (targetStudentIds.isEmpty()) return result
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
                val stuId = doc.getString("studentId")?.trim().orEmpty()
                if (stuId in targetStudentIds) {
                    result.getOrPut(stuId) { mutableListOf() }.add(doc.id)
                }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }

    private suspend fun fetchFeeOverridesByStudentPaginated(
        col: CollectionReference,
        schoolId: String,
        session: String,
        targetStudentIds: Set<String>
    ): Map<String, StudentFeeOverride> {
        val result = LinkedHashMap<String, StudentFeeOverride>()
        if (targetStudentIds.isEmpty()) return result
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
                val ov = StudentFeeOverride.fromMap(doc.id, data) ?: continue
                if (ov.session.equals(session, ignoreCase = true) && ov.studentId in targetStudentIds) {
                    result[ov.studentId] = ov
                }
            }
            if (snap.size() < PAGE_SIZE.toInt()) break
            lastDoc = snap.documents.lastOrNull() ?: break
        }
        return result
    }
}
