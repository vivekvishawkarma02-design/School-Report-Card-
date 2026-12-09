package com.example.domain

import com.example.data.cloud.StableDocId
import java.util.Locale

// ============================================================================
// STUDENT DOCUMENT TRACKER (M10) MODELS
// Metadata-only checklist (NO photos, NO PDFs, NO Base64, NO Aadhaar/PAN numbers).
// Strictly excluded from Parent childSummaries.
// ============================================================================

enum class DocumentApplicableScope(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ALL("ALL", "All Students", "सभी छात्र"),
    NEW_ADMISSIONS_ONLY("NEW_ADMISSIONS_ONLY", "New Admissions Only", "केवल नए प्रवेश"),
    SELECTED_CLASSES("SELECTED_CLASSES", "Selected Classes", "चुनी गई कक्षाएँ"),
    TRANSPORT_ONLY("TRANSPORT_ONLY", "Transport Students Only", "केवल वाहन छात्र");

    companion object {
        fun fromRaw(raw: String?): DocumentApplicableScope =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ALL
    }
}

enum class StudentDocumentStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    PENDING("PENDING", "Pending", "लंबित"),
    RECEIVED("RECEIVED", "Received", "प्राप्त"),
    NOT_REQUIRED("NOT_REQUIRED", "Not Required", "आवश्यक नहीं"),
    EXPIRED("EXPIRED", "Expired", "समाप्त");

    companion object {
        fun fromRaw(raw: String?): StudentDocumentStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

data class DocumentTypeConfig(
    val id: String = "",
    val schoolId: String,
    val name: String,
    val required: Boolean = true,
    val applicableTo: DocumentApplicableScope = DocumentApplicableScope.ALL,
    val applicableClasses: List<String> = emptyList(),
    val hasExpiry: Boolean = false,
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L
) {
    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "name" to name.trim().take(80),
        "required" to required,
        "applicableTo" to applicableTo.wireValue,
        "applicableClasses" to applicableClasses.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct().take(40),
        "hasExpiry" to hasExpiry,
        "sortOrder" to sortOrder.coerceIn(0, 1000).toLong(),
        "active" to active,
        "updatedByUid" to uid,
        "updatedByName" to editorName.trim().take(120),
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(schoolId: String, suffix: String): String =
            "dtype_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(suffix)}"

        fun fromMap(docId: String, data: Map<String, Any>?): DocumentTypeConfig? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val name = (data["name"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || name.isEmpty()) return null
            val classes = (data["applicableClasses"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
                .orEmpty()
            return DocumentTypeConfig(
                id = docId,
                schoolId = schoolId,
                name = name,
                required = (data["required"] as? Boolean) ?: true,
                applicableTo = DocumentApplicableScope.fromRaw(data["applicableTo"] as? String),
                applicableClasses = classes,
                hasExpiry = (data["hasExpiry"] as? Boolean) ?: false,
                sortOrder = (data["sortOrder"] as? Number)?.toInt()?.coerceIn(0, 1000) ?: 0,
                active = (data["active"] as? Boolean) ?: true,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

data class StudentDocumentEntry(
    val status: StudentDocumentStatus = StudentDocumentStatus.PENDING,
    val receivedDateIso: String = "",
    val expiryDateIso: String = "",
    val originalHeld: Boolean = false,
    val noteShort: String = "",
    val updatedAtMs: Long = 0L,
    val updatedByUid: String = ""
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("status", status.wireValue)
        if (receivedDateIso.isNotBlank()) put("receivedDateIso", receivedDateIso.trim().take(10))
        if (expiryDateIso.isNotBlank()) put("expiryDateIso", expiryDateIso.trim().take(10))
        put("originalHeld", originalHeld)
        if (noteShort.isNotBlank()) put("noteShort", noteShort.trim().take(80))
        put("updatedAtMs", updatedAtMs.coerceAtLeast(0L))
        if (updatedByUid.isNotBlank()) put("updatedByUid", updatedByUid.trim().take(128))
    }

    companion object {
        fun fromMap(raw: Any?): StudentDocumentEntry? {
            val map = raw as? Map<*, *> ?: return null
            return StudentDocumentEntry(
                status = StudentDocumentStatus.fromRaw(map["status"] as? String),
                receivedDateIso = (map["receivedDateIso"] as? String)?.trim().orEmpty(),
                expiryDateIso = (map["expiryDateIso"] as? String)?.trim().orEmpty(),
                originalHeld = (map["originalHeld"] as? Boolean) ?: false,
                noteShort = (map["noteShort"] as? String)?.trim().orEmpty().take(80),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L,
                updatedByUid = (map["updatedByUid"] as? String)?.trim().orEmpty()
            )
        }
    }
}

data class StudentDocumentsRecord(
    val studentId: String,
    val schoolId: String,
    val entries: Map<String, StudentDocumentEntry> = emptyMap(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedAtMs: Long = 0L
) {
    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "studentId" to studentId,
        "entries" to entries.entries.take(60).associate { (k, v) -> k.take(128) to v.toMap() },
        "updatedByUid" to uid,
        "updatedByName" to editorName.trim().take(120),
        "updatedAtMs" to nowMs
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?): StudentDocumentsRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val studentId = (data["studentId"] as? String)?.trim().orEmpty().ifBlank { docId }
            if (schoolId.isEmpty() || studentId.isEmpty()) return null
            val rawEntries = data["entries"] as? Map<*, *>
            val parsedEntries = rawEntries?.entries?.mapNotNull { (k, v) ->
                val key = (k as? String)?.trim().orEmpty()
                val entry = StudentDocumentEntry.fromMap(v)
                if (key.isNotEmpty() && entry != null) key to entry else null
            }?.toMap().orEmpty()
            return StudentDocumentsRecord(
                studentId = studentId,
                schoolId = schoolId,
                entries = parsedEntries,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

data class DocumentQuickStartOption(
    val key: String,
    val nameEn: String,
    val nameHi: String,
    val defaultRequired: Boolean = true,
    val defaultHasExpiry: Boolean = false
)

data class ResolvedStudentDocumentItem(
    val docType: DocumentTypeConfig,
    val entry: StudentDocumentEntry,
    val effectiveStatus: StudentDocumentStatus
)

data class StudentDocumentSummary(
    val studentDocId: String,
    val applicableItems: List<ResolvedStudentDocumentItem>,
    val requiredTotal: Int,
    val requiredReceivedCount: Int,
    val pendingRequiredNames: List<String>,
    val expiredNames: List<String>,
    val originalHeldNames: List<String>
) {
    val hasPendingRequired: Boolean get() = pendingRequiredNames.isNotEmpty() || expiredNames.isNotEmpty()
    val pendingTotalCount: Int get() = (pendingRequiredNames + expiredNames).distinct().size
    val isComplete: Boolean get() = requiredTotal == 0 || !hasPendingRequired
}

data class ClassDocumentPendingRow(
    val studentDocId: String,
    val studentLongId: Long,
    val studentName: String,
    val className: String,
    val section: String,
    val rollNo: String,
    val guardianPhone: String,
    val pendingNames: List<String>,
    val expiredNames: List<String>,
    val originalHeldNames: List<String>,
    val receivedCount: Int,
    val requiredTotal: Int
) {
    val allAttentionNames: List<String> get() = (pendingNames + expiredNames).distinct()
}

data class DocumentNoteValidationResult(
    val isValid: Boolean,
    val sanitizedNote: String = "",
    val errorEn: String = "",
    val errorHi: String = ""
)
