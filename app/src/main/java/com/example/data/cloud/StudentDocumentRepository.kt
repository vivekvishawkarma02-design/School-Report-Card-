package com.example.data.cloud

import com.example.domain.DocumentTypeConfig
import com.example.domain.StudentDocumentEngine
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentStatus
import com.example.domain.StudentDocumentsRecord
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

data class StudentDocumentsPage(
    val records: List<StudentDocumentsRecord>,
    val lastSnapshot: DocumentSnapshot?,
    val hasMore: Boolean
)

/**
 * On-demand cloud repository for Student Document Tracker (M10):
 * - `organisations/{orgId}/documentTypes/{typeId}`
 * - `organisations/{orgId}/studentDocuments/{studentId}`
 *
 * Strictly ZERO persistent listeners (`snapshots()` is NEVER used here; Home launch cost = 0 reads).
 * Uses bounded `.whereEqualTo("schoolId", schoolDocId).limit(50)` + cursor pagination with zero composite indexes.
 */
class StudentDocumentRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in before accessing student documents.")

    suspend fun fetchDocumentTypes(
        orgId: String,
        schoolDocId: String
    ): Result<List<DocumentTypeConfig>> {
        if (orgId.isBlank() || schoolDocId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/documentTypes"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("documentTypes")
                .whereEqualTo("schoolId", schoolDocId)
                .limit(60L)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val parsed = snap.documents
                .mapNotNull { doc -> DocumentTypeConfig.fromMap(doc.id, doc.data) }
                .sortedWith(compareBy<DocumentTypeConfig> { it.sortOrder }.thenBy { it.name.lowercase() })
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveDocumentType(
        orgId: String,
        config: DocumentTypeConfig,
        existsInCloud: Boolean
    ): Result<DocumentTypeConfig> {
        val docId = config.id.ifBlank {
            DocumentTypeConfig.makeDocId(config.schoolId, "${config.name.take(24)}_${UUID.randomUUID().toString().take(6)}")
        }
        val path = "organisations/$orgId/documentTypes/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val saved = config.copy(
                id = docId,
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("documentTypes").document(docId)
            val payload = saved.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (existsInCloud) ref.update(payload).await() else ref.set(payload).await()
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existsInCloud) "DOCUMENT_TYPE_UPDATED" else "DOCUMENT_TYPE_CREATED",
                targetType = "student",
                targetId = docId,
                summary = "Document type: ${saved.name}".take(300),
                schoolId = saved.schoolId
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createDocumentTypesBatch(
        orgId: String,
        schoolId: String,
        configs: List<DocumentTypeConfig>
    ): Result<List<DocumentTypeConfig>> {
        if (configs.isEmpty()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/documentTypes"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val colRef = db.collection("organisations").document(orgId).collection("documentTypes")
            val finalized = configs.take(30).mapIndexed { idx, cfg ->
                val docId = cfg.id.ifBlank {
                    DocumentTypeConfig.makeDocId(schoolId, "${cfg.name.take(24)}_${UUID.randomUUID().toString().take(6)}")
                }
                cfg.copy(
                    id = docId,
                    schoolId = schoolId,
                    sortOrder = if (cfg.sortOrder > 0) cfg.sortOrder else idx,
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )
            }
            val batch = db.batch()
            finalized.forEach { cfg ->
                val payload = cfg.toFirestoreMap(uid, editorName, nowMs) + mapOf(
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(colRef.document(cfg.id), payload)
            }
            batch.commit().await()
            Result.success(finalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun getStudentDocuments(
        orgId: String,
        studentId: String
    ): Result<StudentDocumentsRecord?> {
        if (orgId.isBlank() || studentId.isBlank()) return Result.success(null)
        val colPath = "organisations/$orgId/studentDocuments"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("studentDocuments").document(studentId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(if (snap.exists()) StudentDocumentsRecord.fromMap(snap.id, snap.data) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$studentId")
            Result.failure(e)
        }
    }

    suspend fun fetchStudentDocumentsPage(
        orgId: String,
        schoolDocId: String,
        cursor: DocumentSnapshot? = null,
        limit: Int = CollectionQueryLimits.DEFAULT_PAGE_SIZE
    ): Result<StudentDocumentsPage> {
        if (orgId.isBlank() || schoolDocId.isBlank()) {
            return Result.success(StudentDocumentsPage(emptyList(), null, hasMore = false))
        }
        val colPath = "organisations/$orgId/studentDocuments"
        val boundedLimit = limit.coerceIn(1, CollectionQueryLimits.DEFAULT_PAGE_SIZE)
        return try {
            requireUid()
            var query = db.collection("organisations").document(orgId)
                .collection("studentDocuments")
                .whereEqualTo("schoolId", schoolDocId)
                .limit(boundedLimit.toLong())
            if (cursor != null) {
                query = query.startAfter(cursor)
            }
            val snap = query.get().await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val docs = snap.documents
            val parsed = docs.mapNotNull { StudentDocumentsRecord.fromMap(it.id, it.data) }
            Result.success(
                StudentDocumentsPage(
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

    suspend fun saveStudentDocumentEntry(
        orgId: String,
        schoolDocId: String,
        studentId: String,
        existingRecord: StudentDocumentsRecord?,
        docTypeId: String,
        entry: StudentDocumentEntry
    ): Result<StudentDocumentsRecord> {
        val noteCheck = StudentDocumentEngine.validateNoteShort(entry.noteShort)
        if (!noteCheck.isValid) {
            return Result.failure(IllegalArgumentException(noteCheck.errorEn))
        }
        val path = "organisations/$orgId/studentDocuments/$studentId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val cleanEntry = entry.copy(
                noteShort = noteCheck.sanitizedNote,
                updatedAtMs = nowMs,
                updatedByUid = uid
            )
            val mergedEntries = (existingRecord?.entries.orEmpty()) + (docTypeId to cleanEntry)
            val updated = StudentDocumentsRecord(
                studentId = studentId,
                schoolId = schoolDocId,
                entries = mergedEntries,
                updatedByUid = uid,
                updatedByName = editorName,
                updatedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("studentDocuments").document(studentId)
            val existsInCloud = existingRecord != null
            val payload = updated.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (existsInCloud) ref.update(payload).await() else ref.set(payload).await()
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkUpdateStudentDocuments(
        orgId: String,
        schoolDocId: String,
        studentIds: List<String>,
        existingRecordsByStudentId: Map<String, StudentDocumentsRecord>,
        docTypeId: String,
        status: StudentDocumentStatus,
        receivedDateIso: String,
        originalHeld: Boolean,
        noteShort: String
    ): Result<Map<String, StudentDocumentsRecord>> {
        val noteCheck = StudentDocumentEngine.validateNoteShort(noteShort)
        if (!noteCheck.isValid) {
            return Result.failure(IllegalArgumentException(noteCheck.errorEn))
        }
        if (studentIds.isEmpty()) return Result.success(emptyMap())
        val colPath = "organisations/$orgId/studentDocuments"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val colRef = db.collection("organisations").document(orgId).collection("studentDocuments")
            val updatedMap = LinkedHashMap<String, StudentDocumentsRecord>()

            studentIds.distinct().chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { stuId ->
                    val existing = existingRecordsByStudentId[stuId]
                    val prevEntry = existing?.entries?.get(docTypeId)
                    val newEntry = StudentDocumentEntry(
                        status = status,
                        receivedDateIso = if (status == StudentDocumentStatus.RECEIVED) {
                            receivedDateIso.ifBlank { prevEntry?.receivedDateIso.orEmpty() }
                        } else "",
                        expiryDateIso = prevEntry?.expiryDateIso.orEmpty(),
                        originalHeld = if (status == StudentDocumentStatus.RECEIVED) originalHeld else false,
                        noteShort = noteCheck.sanitizedNote.ifBlank { prevEntry?.noteShort.orEmpty() },
                        updatedAtMs = nowMs,
                        updatedByUid = uid
                    )
                    val updated = StudentDocumentsRecord(
                        studentId = stuId,
                        schoolId = schoolDocId,
                        entries = (existing?.entries.orEmpty()) + (docTypeId to newEntry),
                        updatedByUid = uid,
                        updatedByName = editorName,
                        updatedAtMs = nowMs
                    )
                    updatedMap[stuId] = updated
                    val payload = updated.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                        if (existing == null) put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    if (existing != null) {
                        batch.update(colRef.document(stuId), payload)
                    } else {
                        batch.set(colRef.document(stuId), payload)
                    }
                }
                batch.commit().await()
            }
            Result.success(updatedMap)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }
}
