package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

// ============================================================================
// STUDENT DOCUMENT TRACKER (M10) PURE ENGINE
// Zero hard-coded school writes; strict privacy guards (no files/Base64/IDs).
// ============================================================================

object StudentDocumentEngine {

    const val MAX_NOTE_LENGTH = 80

    private val LONG_DIGITS_REGEX = Regex("""(?<!\d)(?:\d[\s\-]?){10,16}(?!\d)""")
    private val PAN_REGEX = Regex("""(?i)\b[A-Z]{5}\d{4}[A-Z]\b""")
    private val BASE64_OR_URI_REGEX = Regex(
        """(?i)(data:image/|data:application/|base64,|https?://|content://|file://|\.(?:jpg|jpeg|png|webp|pdf)\b)"""
    )
    private val SENSITIVE_LABEL_REGEX = Regex(
        """(?i)\b(?:aadhaar|aadhar|uidai|pan\s*(?:no|number|card)?|bank\s*a/c|account\s*no|ifsc|passport\s*no|आधार|पैन)\b"""
    )

    /**
     * Optional Quick Start document type templates — ONLY created when the user
     * explicitly taps "Quick Start" and selects desired items.
     */
    val quickStartOptions: List<DocumentQuickStartOption> = listOf(
        DocumentQuickStartOption("birth_cert", "Birth Certificate", "जन्म प्रमाण पत्र", defaultRequired = true),
        DocumentQuickStartOption("tc", "Transfer Certificate (TC)", "स्थानांतरण प्रमाण पत्र (TC)", defaultRequired = true),
        DocumentQuickStartOption("prev_report", "Previous Report Card", "पिछला अंकपत्र", defaultRequired = true),
        DocumentQuickStartOption("photo", "Passport Photos", "पासपोर्ट फोटो", defaultRequired = true),
        DocumentQuickStartOption("address_proof", "Address Proof", "पता प्रमाण", defaultRequired = false),
        DocumentQuickStartOption("caste_cert", "Caste / Category Certificate", "जाति प्रमाण पत्र", defaultRequired = false),
        DocumentQuickStartOption("medical_fit", "Medical Fitness Certificate", "चिकित्सा प्रमाण पत्र", defaultRequired = false, defaultHasExpiry = true)
    )

    /**
     * Strictly validates `noteShort`:
     * - Max 80 chars
     * - No photos, PDFs, URIs, Base64 data
     * - No Aadhaar/PAN numbers, 10–12+ digit numbers, or ID-number labels
     */
    fun validateNoteShort(rawNote: String): DocumentNoteValidationResult {
        val trimmed = rawNote.trim().replace(Regex("""\s+"""), " ")
        if (trimmed.isEmpty()) {
            return DocumentNoteValidationResult(isValid = true, sanitizedNote = "")
        }
        if (trimmed.length > MAX_NOTE_LENGTH) {
            return DocumentNoteValidationResult(
                isValid = false,
                errorEn = "Note must be $MAX_NOTE_LENGTH characters or less.",
                errorHi = "नोट $MAX_NOTE_LENGTH अक्षरों से कम होना चाहिए।"
            )
        }
        if (BASE64_OR_URI_REGEX.containsMatchIn(trimmed)) {
            return DocumentNoteValidationResult(
                isValid = false,
                errorEn = "Files, links, and photos cannot be stored in document notes.",
                errorHi = "दस्तावेज़ नोट में फ़ाइल, लिंक या फोटो सहेजना अनुमत नहीं है।"
            )
        }
        if (WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(trimmed) ||
            LONG_DIGITS_REGEX.containsMatchIn(trimmed) ||
            PAN_REGEX.containsMatchIn(trimmed) ||
            SENSITIVE_LABEL_REGEX.containsMatchIn(trimmed)
        ) {
            return DocumentNoteValidationResult(
                isValid = false,
                errorEn = "Do not enter Aadhaar, PAN, phone, or ID numbers in document notes.",
                errorHi = "दस्तावेज़ नोट में आधार, पैन, फ़ोन या पहचान संख्या न लिखें।"
            )
        }
        return DocumentNoteValidationResult(isValid = true, sanitizedNote = trimmed)
    }

    fun isApplicableToStudent(
        docType: DocumentTypeConfig,
        student: StudentEntity,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Boolean {
        if (!docType.active) return false
        return when (docType.applicableTo) {
            DocumentApplicableScope.ALL -> true
            DocumentApplicableScope.NEW_ADMISSIONS_ONLY -> isNewAdmissionInCurrentSession(student)
            DocumentApplicableScope.TRANSPORT_ONLY -> student.usesTransport
            DocumentApplicableScope.SELECTED_CLASSES -> {
                if (docType.applicableClasses.isEmpty()) true
                else docType.applicableClasses.any { target ->
                    target.equals(student.className, ignoreCase = true) ||
                        aliasSet.classesMatch(target, student.className)
                }
            }
        }
    }

    fun isNewAdmissionInCurrentSession(student: StudentEntity): Boolean {
        val admDate = student.admissionDate.trim()
        val session = student.session.trim()
        if (admDate.length < 4 || session.length < 4) return true
        val startYear = session.take(4).toIntOrNull() ?: return true
        val admYear = admDate.take(4).toIntOrNull() ?: return true
        return admYear >= startYear
    }

    fun resolveEffectiveStatus(
        docType: DocumentTypeConfig,
        entry: StudentDocumentEntry,
        todayIso: String
    ): StudentDocumentStatus {
        if (entry.status == StudentDocumentStatus.RECEIVED &&
            docType.hasExpiry &&
            entry.expiryDateIso.length == 10 &&
            todayIso.length == 10 &&
            entry.expiryDateIso < todayIso
        ) {
            return StudentDocumentStatus.EXPIRED
        }
        return entry.status
    }

    fun summarizeStudentDocuments(
        student: StudentEntity,
        studentDocId: String,
        docTypes: List<DocumentTypeConfig>,
        record: StudentDocumentsRecord?,
        todayIso: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): StudentDocumentSummary {
        val applicableTypes = docTypes
            .filter { isApplicableToStudent(it, student, aliasSet) }
            .sortedWith(compareBy<DocumentTypeConfig> { it.sortOrder }.thenBy { it.name.lowercase(Locale.US) })

        val resolvedItems = applicableTypes.map { dt ->
            val rawEntry = record?.entries?.get(dt.id) ?: StudentDocumentEntry(status = StudentDocumentStatus.PENDING)
            val effStatus = resolveEffectiveStatus(dt, rawEntry, todayIso)
            ResolvedStudentDocumentItem(
                docType = dt,
                entry = rawEntry,
                effectiveStatus = effStatus
            )
        }

        val requiredItems = resolvedItems.filter {
            it.docType.required && it.effectiveStatus != StudentDocumentStatus.NOT_REQUIRED
        }
        val requiredReceived = requiredItems.count { it.effectiveStatus == StudentDocumentStatus.RECEIVED }
        val pendingReqNames = requiredItems
            .filter { it.effectiveStatus == StudentDocumentStatus.PENDING }
            .map { it.docType.name }
        val expiredNames = resolvedItems
            .filter { it.effectiveStatus == StudentDocumentStatus.EXPIRED }
            .map { it.docType.name }
        val originalHeldNames = resolvedItems
            .filter { it.entry.originalHeld && it.entry.status == StudentDocumentStatus.RECEIVED }
            .map { it.docType.name }

        return StudentDocumentSummary(
            studentDocId = studentDocId,
            applicableItems = resolvedItems,
            requiredTotal = requiredItems.size,
            requiredReceivedCount = requiredReceived,
            pendingRequiredNames = pendingReqNames,
            expiredNames = expiredNames,
            originalHeldNames = originalHeldNames
        )
    }

    fun originalDocumentsToReturnOnLeaving(
        docTypes: List<DocumentTypeConfig>,
        record: StudentDocumentsRecord?
    ): List<String> {
        if (record == null) return emptyList()
        val typeNamesById = docTypes.associate { it.id to it.name }
        return record.entries.entries
            .filter { (_, entry) -> entry.originalHeld && entry.status == StudentDocumentStatus.RECEIVED }
            .mapNotNull { (typeId, _) -> typeNamesById[typeId]?.takeIf(String::isNotBlank) }
            .sortedBy { it.lowercase(Locale.US) }
    }

    fun buildClassPendingRows(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        docTypes: List<DocumentTypeConfig>,
        recordsByStudentId: Map<String, StudentDocumentsRecord>,
        todayIso: String,
        classFilter: String = "",
        pendingOnly: Boolean = true,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): List<ClassDocumentPendingRow> {
        val activeStudents = students.filter {
            StudentLifecycle.isActive(it) &&
                (classFilter.isBlank() || it.className.equals(classFilter, ignoreCase = true) ||
                    aliasSet.classesMatch(classFilter, it.className))
        }
        return activeStudents.mapNotNull { stu ->
            val docId = studentDocIdByLongId[stu.id].orEmpty()
            if (docId.isBlank()) return@mapNotNull null
            val summary = summarizeStudentDocuments(
                student = stu,
                studentDocId = docId,
                docTypes = docTypes,
                record = recordsByStudentId[docId],
                todayIso = todayIso,
                aliasSet = aliasSet
            )
            if (pendingOnly && !summary.hasPendingRequired) return@mapNotNull null
            ClassDocumentPendingRow(
                studentDocId = docId,
                studentLongId = stu.id,
                studentName = stu.name,
                className = stu.className,
                section = stu.section,
                rollNo = stu.rollNo.toString(),
                guardianPhone = stu.mobile,
                pendingNames = summary.pendingRequiredNames,
                expiredNames = summary.expiredNames,
                originalHeldNames = summary.originalHeldNames,
                receivedCount = summary.requiredReceivedCount,
                requiredTotal = summary.requiredTotal
            )
        }.sortedWith(
            compareBy<ClassDocumentPendingRow> { it.className.lowercase(Locale.US) }
                .thenBy { it.section.lowercase(Locale.US) }
                .thenBy { it.studentName.lowercase(Locale.US) }
        )
    }

    /**
     * Builds a WhatsApp reminder containing ONLY the student's name, class, school name,
     * and the names of pending/expired documents. Strictly sanitized through [WhatsAppPrivacySanitizer].
     */
    fun buildPendingDocumentsWhatsAppMessage(
        studentName: String,
        className: String,
        schoolName: String,
        pendingDocumentNames: List<String>,
        hindi: Boolean
    ): String {
        val cleanNames = pendingDocumentNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val bullets = cleanNames.joinToString("\n") { "• $it" }
        val raw = if (hindi) {
            buildString {
                append("नमस्ते, $schoolName की ओर से सूचना।\n")
                append("छात्र: $studentName ($className)\n")
                append("कृपया निम्नलिखित लंबित दस्तावेज़ विद्यालय कार्यालय में जमा करें:\n")
                append(bullets)
                append("\nधन्यवाद।")
            }
        } else {
            buildString {
                append("Hello from $schoolName.\n")
                append("Student: $studentName ($className)\n")
                append("Please submit the following pending documents to the school office:\n")
                append(bullets)
                append("\nThank you.")
            }
        }
        return WhatsAppPrivacySanitizer.sanitizeOutgoingText(raw)
    }

    fun buildPendingDocumentsCsv(rows: List<ClassDocumentPendingRow>): String {
        val header = listOf(
            "Student Name", "Class", "Section", "Roll No",
            "Received", "Required", "Pending Documents", "Expired Documents", "Originals Held"
        ).joinToString(",") { StockCatalogEngine.csvCell(it) }
        val lines = rows.map { row ->
            listOf(
                row.studentName,
                row.className,
                row.section,
                row.rollNo,
                row.receivedCount.toString(),
                row.requiredTotal.toString(),
                row.pendingNames.joinToString("; "),
                row.expiredNames.joinToString("; "),
                row.originalHeldNames.joinToString("; ")
            ).joinToString(",") { StockCatalogEngine.csvCell(it) }
        }
        return (listOf(header) + lines).joinToString("\n")
    }
}
