package com.example.data.cloud

import com.example.domain.ConsentEntry
import com.example.domain.ConsentRegisterEngine
import com.example.domain.ConsentStatus
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DataRequestEngine
import com.example.domain.IncidentLogRecord
import com.example.domain.IncidentLogValidator
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.StudentConsentRecord
import com.example.domain.StudentErasureInventory
import com.example.domain.StudentErasureStore
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class ConsentRecordsPage(
    val records: List<StudentConsentRecord>,
    val lastSnapshot: DocumentSnapshot?,
    val hasMore: Boolean
)

/**
 * On-demand cloud repository for TASK M6 — Privacy & DPDP Readiness:
 * - `organisations/{orgId}/privacyProfile/{schoolId}`
 * - `organisations/{orgId}/retentionSettings/{schoolId}`
 * - `organisations/{orgId}/consentRecords/{studentId}`
 * - `organisations/{orgId}/dataRequests/{id}`
 * - `organisations/{orgId}/incidentLog/{id}`
 *
 * Strictly ZERO persistent listeners (`snapshots()` is NEVER used here; Home launch cost = 0 reads).
 * Never writes M6 data into `childSummaries`. Never logs personal data.
 */
class PrivacyDpdpRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in before accessing privacy settings.")

    // =========================================================================
    // PART 1 — SCHOOL PRIVACY PROFILE
    // =========================================================================

    suspend fun getPrivacyProfile(
        orgId: String,
        schoolId: String
    ): Result<SchoolPrivacyProfile> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(SchoolPrivacyProfile(schoolId = schoolId))
        val colPath = "organisations/$orgId/privacyProfile"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("privacyProfile").document(schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(
                if (snap.exists()) SchoolPrivacyProfile.fromMap(snap.id, snap.data)
                else SchoolPrivacyProfile(schoolId = schoolId)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$schoolId")
            Result.failure(e)
        }
    }

    suspend fun savePrivacyProfile(
        orgId: String,
        profile: SchoolPrivacyProfile
    ): Result<SchoolPrivacyProfile> {
        val schoolId = profile.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank()) {
            return Result.failure(IllegalArgumentException("Organisation and school are required."))
        }
        val path = "organisations/$orgId/privacyProfile/$schoolId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val saved = profile.copy(
                schoolId = schoolId,
                updatedByUid = uid,
                updatedByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("privacyProfile").document(schoolId)
            val payload = saved.toFirestoreMap(uid, editorName, nowMs) + mapOf(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            WriteMeter.recordWrite("privacyProfile", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "PRIVACY_PROFILE_UPDATED",
                targetType = "privacyProfile",
                targetId = schoolId,
                summary = "Privacy profile updated (notice v${saved.noticeVersion}, purposes=${saved.consentPurposes.size})",
                schoolId = schoolId
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("privacyProfile", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // PART 4 — RETENTION SETTINGS (OFF BY DEFAULT)
    // =========================================================================

    suspend fun getRetentionSettings(
        orgId: String,
        schoolId: String
    ): Result<SchoolRetentionSettings> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(SchoolRetentionSettings(schoolId = schoolId))
        val colPath = "organisations/$orgId/retentionSettings"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("retentionSettings").document(schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(
                if (snap.exists()) SchoolRetentionSettings.fromMap(snap.id, snap.data)
                else SchoolRetentionSettings(schoolId = schoolId)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$schoolId")
            Result.failure(e)
        }
    }

    suspend fun saveRetentionSettings(
        orgId: String,
        settings: SchoolRetentionSettings
    ): Result<SchoolRetentionSettings> {
        val schoolId = settings.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank()) {
            return Result.failure(IllegalArgumentException("Organisation and school are required."))
        }
        val path = "organisations/$orgId/retentionSettings/$schoolId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val saved = settings.copy(
                schoolId = schoolId,
                updatedByUid = uid,
                updatedByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("retentionSettings").document(schoolId)
            val payload = saved.toFirestoreMap(uid, editorName, nowMs) + mapOf(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            WriteMeter.recordWrite("retentionSettings", 1)
            val activeCount = saved.rulesByCategoryId.values.count { it.isActiveFlagRule }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "RETENTION_SETTINGS_UPDATED",
                targetType = "retentionSettings",
                targetId = schoolId,
                summary = "Retention settings updated (activeFlagCategories=$activeCount)",
                schoolId = schoolId
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("retentionSettings", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // PART 2 — CONSENT REGISTER
    // =========================================================================

    suspend fun getStudentConsentRecord(
        orgId: String,
        studentId: String
    ): Result<StudentConsentRecord?> {
        if (orgId.isBlank() || studentId.isBlank()) return Result.success(null)
        val colPath = "organisations/$orgId/consentRecords"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("consentRecords").document(studentId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(if (snap.exists()) StudentConsentRecord.fromMap(snap.id, snap.data) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$studentId")
            Result.failure(e)
        }
    }

    suspend fun fetchConsentRecordsPage(
        orgId: String,
        schoolDocId: String,
        cursor: DocumentSnapshot? = null,
        limit: Int = CollectionQueryLimits.DEFAULT_PAGE_SIZE
    ): Result<ConsentRecordsPage> {
        if (orgId.isBlank() || schoolDocId.isBlank()) {
            return Result.success(ConsentRecordsPage(emptyList(), null, hasMore = false))
        }
        val colPath = "organisations/$orgId/consentRecords"
        val boundedLimit = limit.coerceIn(1, CollectionQueryLimits.DEFAULT_PAGE_SIZE)
        return try {
            requireUid()
            var query = db.collection("organisations").document(orgId)
                .collection("consentRecords")
                .whereEqualTo("schoolId", schoolDocId)
                .limit(boundedLimit.toLong())
            if (cursor != null) {
                query = query.startAfter(cursor)
            }
            val snap = query.get().await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val docs = snap.documents
            val parsed = docs.mapNotNull { StudentConsentRecord.fromMap(it.id, it.data) }
            Result.success(
                ConsentRecordsPage(
                    records = parsed,
                    lastSnapshot = docs.lastOrNull(),
                    hasMore = docs.size >= boundedLimit
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveConsentEntry(
        orgId: String,
        schoolDocId: String,
        studentId: String,
        existingRecord: StudentConsentRecord?,
        entry: ConsentEntry
    ): Result<StudentConsentRecord> {
        val check = ConsentRegisterEngine.validateConsentEntry(entry)
        if (!check.isValid) {
            return Result.failure(IllegalArgumentException(check.errorEn))
        }
        val path = "organisations/$orgId/consentRecords/$studentId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val cleanEntry = entry.copy(
                recordedByUid = uid,
                updatedAtMs = nowMs
            )
            val merged = (existingRecord?.entries.orEmpty()) + (cleanEntry.purposeKey to cleanEntry)
            val updated = StudentConsentRecord(
                studentId = studentId,
                schoolId = schoolDocId,
                entries = merged,
                updatedByUid = uid,
                updatedByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("consentRecords").document(studentId)
            val existsInCloud = existingRecord != null
            val payload = updated.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (existsInCloud) ref.update(payload).await() else ref.set(payload).await()
            WriteMeter.recordWrite("consentRecords", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (cleanEntry.status == ConsentStatus.WITHDRAWN) "CONSENT_WITHDRAWN" else "CONSENT_RECORD_UPDATED",
                targetType = "consentRecord",
                targetId = studentId,
                summary = "Consent ${cleanEntry.status.wireValue} for purpose=${cleanEntry.purposeKey}",
                schoolId = schoolDocId
            )
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("consentRecords", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudentConsentRecordFull(
        orgId: String,
        record: StudentConsentRecord,
        existsInCloud: Boolean
    ): Result<StudentConsentRecord> {
        val path = "organisations/$orgId/consentRecords/${record.studentId}"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val finalized = record.copy(
                updatedByUid = uid,
                updatedByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("consentRecords").document(record.studentId)
            val payload = finalized.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (existsInCloud) ref.update(payload).await() else ref.set(payload).await()
            WriteMeter.recordWrite("consentRecords", 1)
            Result.success(finalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("consentRecords", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkSaveConsentEntries(
        orgId: String,
        schoolDocId: String,
        updatesByStudentId: Map<String, Pair<StudentConsentRecord?, ConsentEntry>>
    ): Result<Map<String, StudentConsentRecord>> {
        if (updatesByStudentId.isEmpty()) return Result.success(emptyMap())
        val colPath = "organisations/$orgId/consentRecords"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val colRef = db.collection("organisations").document(orgId).collection("consentRecords")
            val result = LinkedHashMap<String, StudentConsentRecord>()

            updatesByStudentId.entries.toList().chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (stuId, pair) ->
                    val (existing, entry) = pair
                    val check = ConsentRegisterEngine.validateConsentEntry(entry)
                    if (!check.isValid) throw IllegalArgumentException(check.errorEn)
                    val cleanEntry = entry.copy(recordedByUid = uid, updatedAtMs = nowMs)
                    val updated = StudentConsentRecord(
                        studentId = stuId,
                        schoolId = schoolDocId,
                        entries = (existing?.entries.orEmpty()) + (cleanEntry.purposeKey to cleanEntry),
                        updatedByUid = uid,
                        updatedByName = editorName,
                        updatedAtMs = nowMs
                    )
                    result[stuId] = updated
                    val payload = updated.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                        if (existing == null) put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    if (existing != null) batch.update(colRef.document(stuId), payload)
                    else batch.set(colRef.document(stuId), payload)
                }
                batch.commit().await()
                WriteMeter.recordWrite("consentRecords", chunk.size)
            }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CONSENT_BULK_UPDATED",
                targetType = "consentRecord",
                targetId = schoolDocId,
                summary = "Bulk consent update applied to ${result.size} student(s)",
                schoolId = schoolDocId
            )
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("consentRecords", 1)
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun restoreConsentRecordsBatch(
        orgId: String,
        schoolDocId: String,
        previousRecords: Map<String, StudentConsentRecord?>
    ): Result<Map<String, StudentConsentRecord>> {
        if (previousRecords.isEmpty()) return Result.success(emptyMap())
        val colPath = "organisations/$orgId/consentRecords"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val colRef = db.collection("organisations").document(orgId).collection("consentRecords")
            val restored = LinkedHashMap<String, StudentConsentRecord>()

            previousRecords.entries.toList().chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (stuId, prev) ->
                    val target = (prev ?: StudentConsentRecord(studentId = stuId, schoolId = schoolDocId, entries = emptyMap()))
                        .copy(updatedByUid = uid, updatedByName = editorName, updatedAtMs = nowMs)
                    restored[stuId] = target
                    val payload = target.toFirestoreMap(uid, editorName, nowMs) + mapOf(
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.update(colRef.document(stuId), payload)
                }
                batch.commit().await()
                WriteMeter.recordWrite("consentRecords", chunk.size)
            }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CONSENT_BULK_UNDONE",
                targetType = "consentRecord",
                targetId = schoolDocId,
                summary = "Undid bulk consent update for ${restored.size} student(s)",
                schoolId = schoolDocId
            )
            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("consentRecords", 1)
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    // =========================================================================
    // PART 3 — DATA-PRINCIPAL REQUESTS
    // =========================================================================

    suspend fun fetchDataRequests(
        orgId: String,
        schoolDocId: String,
        limit: Int = 200
    ): Result<List<DataPrincipalRequestRecord>> {
        if (orgId.isBlank() || schoolDocId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/dataRequests"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("dataRequests")
                .whereEqualTo("schoolId", schoolDocId)
                .limit(limit.coerceIn(1, 200).toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val list = snap.documents
                .mapNotNull { DataPrincipalRequestRecord.fromMap(it.id, it.data) }
                .sortedWith(compareByDescending<DataPrincipalRequestRecord> { it.receivedDateIso }.thenByDescending { it.updatedAtMs })
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveDataRequest(
        orgId: String,
        record: DataPrincipalRequestRecord,
        existsInCloud: Boolean
    ): Result<DataPrincipalRequestRecord> {
        val check = DataRequestEngine.validate(record)
        if (!check.isValid) return Result.failure(IllegalArgumentException(check.errorEn))
        val docId = record.id.ifBlank { "dreq_${UUID.randomUUID().toString().replace("-", "").take(14)}" }
        val path = "organisations/$orgId/dataRequests/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val saved = record.copy(
                id = docId,
                handledByUid = uid,
                handledByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("dataRequests").document(docId)
            val payload = saved.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (existsInCloud) ref.update(payload).await() else ref.set(payload).await()
            WriteMeter.recordWrite("dataRequests", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existsInCloud) "DATA_REQUEST_UPDATED" else "DATA_REQUEST_CREATED",
                targetType = "dataRequest",
                targetId = docId,
                summary = "Data request ${saved.type.wireValue} status=${saved.status.wireValue}",
                schoolId = saved.schoolId
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("dataRequests", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // PART 5 — INCIDENT / BREACH LOG
    // =========================================================================

    suspend fun fetchIncidentLogs(
        orgId: String,
        schoolDocId: String,
        limit: Int = 100
    ): Result<List<IncidentLogRecord>> {
        if (orgId.isBlank() || schoolDocId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/incidentLog"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("incidentLog")
                .whereEqualTo("schoolId", schoolDocId)
                .limit(limit.coerceIn(1, 100).toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val list = snap.documents
                .mapNotNull { IncidentLogRecord.fromMap(it.id, it.data) }
                .sortedWith(compareByDescending<IncidentLogRecord> { it.discoveredDateIso }.thenByDescending { it.updatedAtMs })
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveIncidentLog(
        orgId: String,
        record: IncidentLogRecord,
        existsInCloud: Boolean
    ): Result<IncidentLogRecord> {
        val check = IncidentLogValidator.validate(record)
        if (!check.isValid) return Result.failure(IllegalArgumentException(check.errorEn))
        val docId = record.id.ifBlank { "inc_${UUID.randomUUID().toString().replace("-", "").take(14)}" }
        val path = "organisations/$orgId/incidentLog/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val saved = record.copy(
                id = docId,
                updatedByUid = uid,
                updatedByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("incidentLog").document(docId)
            val payload = saved.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (existsInCloud) ref.update(payload).await() else ref.set(payload).await()
            WriteMeter.recordWrite("incidentLog", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existsInCloud) "INCIDENT_LOG_UPDATED" else "INCIDENT_LOG_CREATED",
                targetType = "incidentLog",
                targetId = docId,
                summary = "Incident log status=${saved.status.wireValue}, approxCount=${saved.approxStudentCount}",
                schoolId = saved.schoolId
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("incidentLog", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // PART 4.2 — ERASURE INVENTORY INSPECTOR & FIRESTORE STORE
    // =========================================================================

    suspend fun inspectStudentErasureInventory(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        hasPhotoInMemory: Boolean
    ): Result<StudentErasureInventory> {
        if (orgId.isBlank() || schoolDocId.isBlank() || studentDocId.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing student target."))
        }
        return try {
            requireUid()
            val orgRef = db.collection("organisations").document(orgId)
            val infoSnap = orgRef.collection("studentInfo").document(studentDocId).get().await()
            val docsSnap = orgRef.collection("studentDocuments").document(studentDocId).get().await()
            val consentSnap = orgRef.collection("consentRecords").document(studentDocId).get().await()
            val summarySnap = orgRef.collection("childSummaries").document(studentDocId).get().await()
            val codesSnap = orgRef.collection("parentLinkCodes")
                .whereEqualTo("childKey", studentDocId).get().await()
            val receiptsSnap = orgRef.collection("feeReceipts")
                .whereEqualTo("studentId", studentDocId).get().await()
            val overridesSnap = orgRef.collection("studentFeeOverrides")
                .whereEqualTo("studentId", studentDocId).get().await()
            val marksSnap = orgRef.collection("schools").document(schoolDocId)
                .collection("marks")
                .whereEqualTo("studentId", studentDocId).get().await()
            val libLoansSnap = runCatching {
                orgRef.collection("libraryLoans")
                    .whereEqualTo("borrowerId", studentDocId).get().await()
            }.getOrNull()
            val childBusStatusSnap = runCatching {
                orgRef.collection("childBusStatus")
                    .whereEqualTo("childKey", studentDocId).get().await()
            }.getOrNull()

            ReadMeter.recordOneShotGet(
                "erasureInspect",
                4 + codesSnap.size() + receiptsSnap.size() + overridesSnap.size() + marksSnap.size() +
                    (libLoansSnap?.size() ?: 0) + (childBusStatusSnap?.size() ?: 0)
            )

            val activeCodes = codesSnap.documents.filter { doc ->
                val revoked = doc.getBoolean("revoked") ?: false
                val usesLeft = (doc.getLong("usesLeft") ?: 0L)
                !revoked && usesLeft > 0L
            }.map { it.id }

            val moneyLinkedLibraryLoanIds = mutableListOf<String>()
            val nonMoneyLibraryLoanIds = mutableListOf<String>()
            libLoansSnap?.documents.orEmpty().forEach { doc ->
                val borrowerType = doc.getString("borrowerType").orEmpty()
                val docSchoolId = doc.getString("schoolId").orEmpty()
                if (!borrowerType.equals("STUDENT", ignoreCase = true) || (docSchoolId.isNotBlank() && docSchoolId != schoolDocId)) {
                    return@forEach
                }
                val status = doc.getString("status").orEmpty()
                val fineDue = doc.getLong("fineDuePaise") ?: 0L
                val finePaid = doc.getLong("finePaidPaise") ?: 0L
                val fineReceiptId = doc.getString("fineReceiptId").orEmpty()
                val isMoneyLinked = (fineDue + finePaid) > 0L || fineReceiptId.isNotBlank()
                when {
                    isMoneyLinked -> moneyLinkedLibraryLoanIds += doc.id
                    !status.equals("ISSUED", ignoreCase = true) -> nonMoneyLibraryLoanIds += doc.id
                }
            }

            Result.success(
                StudentErasureInventory(
                    studentDocId = studentDocId,
                    schoolDocId = schoolDocId,
                    hasStudentDoc = true,
                    hasPhoto = hasPhotoInMemory,
                    hasStudentInfoDoc = infoSnap.exists(),
                    hasStudentDocumentsDoc = docsSnap.exists(),
                    hasConsentRecordDoc = consentSnap.exists(),
                    hasChildSummaryDoc = summarySnap.exists(),
                    activeParentLinkCodes = activeCodes,
                    feeReceiptDocIds = receiptsSnap.documents.map { it.id },
                    feeOverrideDocIds = overridesSnap.documents.map { it.id },
                    markDocIds = marksSnap.documents.map { it.id },
                    moneyLinkedLibraryLoanDocIds = moneyLinkedLibraryLoanIds,
                    nonMoneyLibraryLoanDocIds = nonMoneyLibraryLoanIds,
                    childBusStatusDocIds = childBusStatusSnap?.documents?.map { it.id }.orEmpty()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "organisations/$orgId/erasureInspect/$studentDocId")
            Result.failure(e)
        }
    }

    fun createErasureStore(): StudentErasureStore = FirestoreStudentErasureStore(orgRepo, auth)
}

class FirestoreStudentErasureStore(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) : StudentErasureStore {
    private val db: FirebaseFirestore get() = orgRepo.db

    override suspend fun anonymiseStudentProfile(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        anonymisedName: String,
        clearPhoto: Boolean
    ) {
        val updates = linkedMapOf<String, Any>(
            "name" to anonymisedName,
            "fatherName" to "",
            "motherName" to "",
            "dob" to "",
            "mobile" to "",
            "secondMobile" to "",
            "address" to "",
            "previousSchool" to "",
            "siblingGroupId" to "",
            "usesTransport" to false,
            "transportRouteId" to "",
            "transportStopId" to "",
            "transportRouteName" to "",
            "transportStopName" to "",
            "transportMonthlyAmount" to 0,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clearPhoto) {
            updates["photoBase64"] = ""
        }
        db.collection("organisations").document(orgId)
            .collection("schools").document(schoolDocId)
            .collection("students").document(studentDocId)
            .update(updates)
            .await()
        WriteMeter.recordWrite("studentErasure", 1)
    }

    override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
        db.collection("organisations").document(orgId)
            .collection(collection).document(docId)
            .delete()
            .await()
        WriteMeter.recordWrite("studentErasure", 1)
    }

    override suspend fun scrubConsentRecord(orgId: String, schoolDocId: String, studentDocId: String) {
        val uid = auth.currentUser?.uid.orEmpty()
        val editorName = orgRepo.currentEditorName().take(120)
        val nowMs = System.currentTimeMillis()
        val ref = db.collection("organisations").document(orgId)
            .collection("consentRecords").document(studentDocId)
        val snap = ref.get().await()
        if (!snap.exists()) return
        val existing = StudentConsentRecord.fromMap(snap.id, snap.data) ?: return
        val scrubbedEntries = existing.entries.mapValues { (_, entry) ->
            entry.copy(
                givenByName = "",
                withdrawalReason = "",
                updatedAtMs = nowMs
            )
        }
        val scrubbed = existing.copy(
            schoolId = schoolDocId,
            entries = scrubbedEntries,
            updatedByUid = uid,
            updatedByName = editorName,
            updatedAtMs = nowMs
        )
        ref.update(
            scrubbed.toFirestoreMap(uid, editorName, nowMs) + mapOf("updatedAt" to FieldValue.serverTimestamp())
        ).await()
        WriteMeter.recordWrite("studentErasure", 1)
    }

    override suspend fun revokeParentLinkCodesBatch(orgId: String, codesChunk: List<String>) {
        if (codesChunk.isEmpty()) return
        val col = db.collection("organisations").document(orgId).collection("parentLinkCodes")
        val batch = db.batch()
        codesChunk.forEach { code ->
            batch.update(col.document(code), mapOf("revoked" to true, "usesLeft" to 0))
        }
        batch.commit().await()
        WriteMeter.recordWrite("studentErasure", codesChunk.size)
    }

    override suspend fun anonymiseFeeReceiptsBatch(
        orgId: String,
        receiptDocIdsChunk: List<String>,
        anonymisedName: String
    ) {
        if (receiptDocIdsChunk.isEmpty()) return
        val col = db.collection("organisations").document(orgId).collection("feeReceipts")
        val batch = db.batch()
        receiptDocIdsChunk.forEach { id ->
            batch.update(
                col.document(id),
                mapOf(
                    "studentName" to anonymisedName,
                    "fatherName" to ""
                )
            )
        }
        batch.commit().await()
        WriteMeter.recordWrite("studentErasure", receiptDocIdsChunk.size)
    }

    override suspend fun anonymiseLibraryLoansBatch(
        orgId: String,
        loanDocIdsChunk: List<String>,
        anonymisedName: String
    ) {
        if (loanDocIdsChunk.isEmpty()) return
        val uid = auth.currentUser?.uid.orEmpty()
        val editorName = orgRepo.currentEditorName().take(120)
        val nowMs = System.currentTimeMillis()
        val col = db.collection("organisations").document(orgId).collection("libraryLoans")
        for (id in loanDocIdsChunk) {
            val ref = col.document(id)
            val snap = ref.get().await()
            if (!snap.exists()) continue
            val existingMeta = (snap.get("meta") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> if (k is String && v != null) k to v else null }
                ?.toMap()
                .orEmpty()
            val scrubbedMeta = LinkedHashMap<String, Any>(existingMeta).apply {
                put("borrowerPhone", "")
                put("borrowerRollOrCode", "")
                put("fineNote", "Anonymised per DPDP request")
            }
            ref.update(
                mapOf(
                    "borrowerName" to anonymisedName,
                    "meta" to scrubbedMeta,
                    "updatedByUid" to uid,
                    "updatedByName" to editorName,
                    "clientEditedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            WriteMeter.recordWrite("studentErasure", 1)
        }
    }

    override suspend fun deleteSchoolSubcollectionDocsBatch(
        orgId: String,
        schoolDocId: String,
        subcollection: String,
        docIdsChunk: List<String>
    ) {
        if (docIdsChunk.isEmpty()) return
        val col = db.collection("organisations").document(orgId)
            .collection("schools").document(schoolDocId)
            .collection(subcollection)
        val batch = db.batch()
        docIdsChunk.forEach { id -> batch.delete(col.document(id)) }
        batch.commit().await()
        WriteMeter.recordWrite("studentErasure", docIdsChunk.size)
    }

    override suspend fun deleteOrgSubcollectionDocsBatch(
        orgId: String,
        collection: String,
        docIdsChunk: List<String>
    ) {
        if (docIdsChunk.isEmpty()) return
        val col = db.collection("organisations").document(orgId).collection(collection)
        val batch = db.batch()
        docIdsChunk.forEach { id -> batch.delete(col.document(id)) }
        batch.commit().await()
        WriteMeter.recordWrite("studentErasure", docIdsChunk.size)
    }

    override suspend fun deleteChildBusStatusBestEffortBatch(orgId: String, docIdsChunk: List<String>) {
        if (docIdsChunk.isEmpty()) return
        // Standalone delete on childBusStatus is intentionally denied by firestore.rules while the org is active
        // (docs contain zero PII — opaque childKey + timestamps — and auto-expire in ~8 days via Firestore TTL).
        // Best-effort attempt ensures student erasure never fails while remaining compatible if rules/admin cleanup allows it.
        runCatching {
            val col = db.collection("organisations").document(orgId).collection("childBusStatus")
            val batch = db.batch()
            docIdsChunk.forEach { id -> batch.delete(col.document(id)) }
            batch.commit().await()
            WriteMeter.recordWrite("studentErasure", docIdsChunk.size)
        }
    }

    override suspend fun writeCountsOnlyAuditLog(
        orgId: String,
        schoolDocId: String,
        summaryCountsOnly: String
    ) {
        orgRepo.logAuditNonBlocking(
            orgId = orgId,
            action = "STUDENT_ERASURE_EXECUTED",
            targetType = "studentErasure",
            targetId = schoolDocId,
            summary = summaryCountsOnly.take(300),
            schoolId = schoolDocId
        )
    }
}
