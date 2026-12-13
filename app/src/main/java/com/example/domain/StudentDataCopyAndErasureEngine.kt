package com.example.domain

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import kotlinx.coroutines.yield
import java.util.Locale

/**
 * TASK M6 — Parts 3.3 & 4:
 * - Per-Student "Data Copy / डेटा-प्रति" pure chunked builder (UTF-8 JSON + PDF sections)
 * - Retention Settings per category (all KEEP / OFF by default, zero hard-coded years)
 * - Owner-gated Student Erasure / Anonymisation planner & batch-safe resumable executor
 *
 * Guarantees:
 * - Zero Android / Firebase dependencies (100% unit-testable with fake stores).
 * - Data copy strictly excludes internal staff remarks, other students' private data, full Aadhaar,
 *   and system secrets; siblings are referenced by name only if linked.
 * - Retention rules NEVER auto-delete; flagging creates a review list only.
 * - Erasure never touches other students or other schools, preserves fee ledger & receipt numbering
 *   when `keepFeeLedgerAndReceipts = true` (default ON), supports dry-run without mutating anything,
 *   runs in `<= 400`-operation batches, is cancellable & resumable, and emits counts-only audit summaries (zero PII).
 */

// =============================================================================
// PART 3.3 — PER-STUDENT "DATA COPY / डेटा-प्रति" BUILDER
// =============================================================================

data class StudentDataCopyOptions(
    val includePhoto: Boolean = false
)

data class StudentDataCopyInput(
    val school: SchoolEntity?,
    val schoolDocId: String,
    val student: StudentEntity,
    val studentDocId: String,
    val generatedDateIso: String,
    val siblingNamesOnly: List<String> = emptyList(),
    val promotionHistory: List<PromotionRecord> = emptyList(),
    val attendanceSheets: List<StudentAttendanceSheet> = emptyList(),
    val marks: List<MarkEntity> = emptyList(),
    val subjectNameById: Map<Long, String> = emptyMap(),
    val feeAccountSummary: StudentFeeAccountSummary? = null,
    val feeReceipts: List<FeeReceiptRecord> = emptyList(),
    val documentTypes: List<DocumentTypeConfig> = emptyList(),
    val documentsRecord: StudentDocumentsRecord? = null,
    val consentPurposes: List<ConsentPurposeDefinition> = emptyList(),
    val consentRecord: StudentConsentRecord? = null,
    val studentInfo: StudentInfoRecord? = null,
    val privacyProfile: SchoolPrivacyProfile? = null,
    val libraryLoans: List<LibraryLoanRecord> = emptyList(),
    val options: StudentDataCopyOptions = StudentDataCopyOptions()
)

data class DataCopySection(
    val titleEn: String,
    val titleHi: String,
    val rows: List<Pair<String, String>>
)

data class StudentDataCopyDocument(
    val studentDocId: String,
    val studentName: String,
    val schoolName: String,
    val generatedDateIso: String,
    val jsonText: String,
    val sections: List<DataCopySection>,
    val includedPhoto: Boolean
)

object StudentDataCopyBuilder {
    /**
     * Pure chunked builder for a student's DPDP Data Copy (JSON + structured sections for PDF).
     * Emits determinate progress `(step, totalSteps)` and cooperates with coroutine cancellation.
     *
     * STRICT EXCLUSIONS:
     * - Never includes internal staff remarks (`studentRemarks`), teacher/staff internal notes,
     *   other students' personal data, audit logs, or full 12-digit Aadhaar.
     * - Siblings are referenced by name only (no mobile/marks/fees/address of siblings).
     * - Photos are excluded by default unless `options.includePhoto == true` AND photo consent is not withdrawn.
     */
    suspend fun build(
        input: StudentDataCopyInput,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): StudentDataCopyDocument {
        val totalSteps = 8
        val st = input.student
        val schoolName = input.school?.name?.ifBlank { "School" } ?: "School"
        val photoConsentWithdrawn = ConsentRegisterEngine.isPhotoConsentWithdrawn(
            input.consentPurposes,
            input.consentRecord
        )
        val allowPhoto = input.options.includePhoto && !photoConsentWithdrawn && st.photoBase64.isNotBlank()

        // Step 1: Identity & Contact
        onProgress(1, totalSteps)
        yield()
        val identityRows = mutableListOf(
            "Student Name" to st.name,
            "Admission No" to st.admNo,
            "Session" to st.session,
            "Class & Section" to "${st.className} - ${st.section}",
            "Roll No" to st.rollNo.toString(),
            "Date of Birth" to st.dob.ifBlank { "—" },
            "Admission Date" to st.admissionDate.ifBlank { "—" },
            "Status" to st.status.ifBlank { "ACTIVE" },
            "Father Name" to st.fatherName.ifBlank { "—" },
            "Mother Name" to st.motherName.ifBlank { "—" },
            "Guardian Mobile" to st.mobile.ifBlank { "—" },
            "Second Mobile" to st.secondMobile.ifBlank { "—" },
            "Address" to st.address.ifBlank { "—" },
            "Previous School" to st.previousSchool.ifBlank { "—" }
        )
        if (input.siblingNamesOnly.isNotEmpty()) {
            identityRows += "Linked Siblings (names only)" to input.siblingNamesOnly.distinct().joinToString(", ")
        }
        identityRows += "Bus Assignment" to if (st.usesTransport) {
            val routeAndStop = listOf(st.transportRouteName, st.transportStopName)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
                .ifBlank { "Assigned" }
            "$routeAndStop (bus assignment only — no live location history is stored)"
        } else {
            "Not enrolled (no live location history is stored)"
        }
        identityRows += "Student Photo" to when {
            allowPhoto -> "Included (by school opt-in)"
            photoConsentWithdrawn -> "Excluded (photo consent withdrawn)"
            else -> "Excluded by default"
        }

        // Step 2: Class History
        onProgress(2, totalSteps)
        yield()
        val ownPromotions = input.promotionHistory.filter {
            (it.oldStudentDocId == input.studentDocId || it.newStudentDocId == input.studentDocId) &&
                (input.schoolDocId.isBlank() || it.schoolId.isBlank() || it.schoolId == input.schoolDocId)
        }
        val historyRows = mutableListOf(
            "Current Class (${st.session})" to "${st.className}-${st.section} (Roll ${st.rollNo})"
        )
        ownPromotions.forEach { p ->
            historyRows += "${p.fromSession} -> ${p.toSession}" to
                "${p.fromClassName}-${p.fromSection} -> ${p.toClassName}-${p.toSection} (${p.decision.name})"
        }

        // Step 3: Attendance Summary (strictly this student only)
        onProgress(3, totalSteps)
        yield()
        var presentDays = 0
        var absentDays = 0
        var leaveDays = 0
        input.attendanceSheets
            .filter { it.schoolId == input.schoolDocId || input.schoolDocId.isBlank() }
            .forEach { sheet ->
                when (sheet.entries[input.studentDocId]?.status) {
                    StudentAttendanceStatus.PRESENT,
                    StudentAttendanceStatus.LATE,
                    StudentAttendanceStatus.HALF_DAY -> presentDays++
                    StudentAttendanceStatus.ABSENT -> absentDays++
                    StudentAttendanceStatus.LEAVE -> leaveDays++
                    null -> Unit
                }
            }
        val totalMarked = presentDays + absentDays + leaveDays
        val attendanceRows = listOf(
            "Present Days" to presentDays.toString(),
            "Absent Days" to absentDays.toString(),
            "Leave Days" to leaveDays.toString(),
            "Total Marked Days" to totalMarked.toString()
        )

        // Step 4: Marks (strictly this student only)
        onProgress(4, totalSteps)
        yield()
        val ownMarks = input.marks.filter { it.studentId == st.id }
        val marksRows = if (ownMarks.isEmpty()) {
            listOf("Marks" to "No marks recorded for this session")
        } else {
            ownMarks.groupBy { it.subjectName.ifBlank { "Subject" } }
                .entries
                .sortedBy { it.key.lowercase(Locale.US) }
                .map { (subj, entries) ->
                    val summary = entries.joinToString(", ") { "${it.componentKey}=${it.rawValue}" }
                    subj to summary
                }
        }

        // Step 5: Fee Ledger & Receipts (strictly this student only)
        onProgress(5, totalSteps)
        yield()
        val ownReceipts = input.feeReceipts
            .filter { it.studentId == input.studentDocId }
            .sortedByDescending { it.receiptDateIso }
        val feeRows = mutableListOf<Pair<String, String>>()
        input.feeAccountSummary?.let { acc ->
            feeRows += "Total Scheduled Fee" to "Rs ${acc.totalScheduledFee}"
            feeRows += "Total Paid" to "Rs ${acc.totalPaidOnGrid}"
            feeRows += "Total Concession" to "Rs ${acc.totalConcessionOnGrid}"
            feeRows += "Total Balance Due" to "Rs ${acc.totalRemainingDue}"
        }
        if (ownReceipts.isEmpty()) {
            feeRows += "Receipts" to "No receipts recorded"
        } else {
            ownReceipts.forEach { rec ->
                val statusLabel = if (rec.isCancelled) "CANCELLED" else "ACTIVE"
                feeRows += "Receipt ${rec.receiptNumber} (${rec.receiptDateIso})" to
                    "Rs ${rec.amountPaid} via ${rec.paymentMode.name} [$statusLabel]"
            }
        }

        // Step 6: Documents Checklist
        onProgress(6, totalSteps)
        yield()
        val docRows = if (input.documentTypes.isEmpty()) {
            listOf("Documents Checklist" to "No document types configured")
        } else {
            input.documentTypes.filter { it.active }.map { dt ->
                val entry = input.documentsRecord?.entries?.get(dt.id)
                val statusText = entry?.status?.labelEn ?: "Pending"
                val datePart = entry?.receivedDateIso?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                dt.name to "$statusText$datePart"
            }
        }

        // Step 7: Consent Register + UDISE+ Info (Aadhaar last-4 ONLY)
        onProgress(7, totalSteps)
        yield()
        val consentRows = if (input.consentPurposes.isEmpty()) {
            listOf("Consent Register" to "No consent purposes configured")
        } else {
            input.consentPurposes.filter { it.active }.map { p ->
                val entry = input.consentRecord?.entries?.get(p.key)
                val status = entry?.status?.labelEn ?: "Pending"
                val by = entry?.givenByName?.takeIf { it.isNotBlank() }?.let { " by $it (${entry.givenByRelation})" }.orEmpty()
                val date = entry?.consentDateIso?.takeIf { it.isNotBlank() }?.let { " on $it" }.orEmpty()
                val withdrawn = if (entry?.status == ConsentStatus.WITHDRAWN) {
                    " [Withdrawn ${entry.withdrawalDateIso}]"
                } else ""
                p.displayName(isHindi = false) to "$status$by$date$withdrawn"
            }
        }

        val info = input.studentInfo
        val udiseRows = if (info == null) {
            listOf("UDISE+ Extended Info" to "No extended UDISE+ info recorded")
        } else {
            val safeLast4 = info.aadhaarLast4.filter { it.isDigit() }.takeLast(4)
            listOf(
                "PEN" to info.pen.ifBlank { "—" },
                "APAAR ID" to info.apaarId.ifBlank { "—" },
                "Aadhaar (Last 4 Digits Only)" to if (safeLast4.length == 4) "XXXX-XXXX-$safeLast4" else "—",
                "Gender" to info.gender.ifBlank { "—" },
                "Blood Group" to info.bloodGroup.ifBlank { "—" },
                "Social Category" to info.socialCategory.ifBlank { "—" },
                "Religion" to info.religion.ifBlank { "—" },
                "Mother Tongue" to info.motherTongue.ifBlank { "—" },
                "Village/Ward, District, State" to listOf(info.villageOrWard, info.district, info.stateName)
                    .filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" },
                "TC Number / Date" to listOf(info.tcNumber, info.tcDate)
                    .filter { it.isNotBlank() }.joinToString(" / ").ifBlank { "—" }
            )
        }

        val ownLibraryLoans = input.libraryLoans
            .filter {
                it.borrowerType == LibraryBorrowerType.STUDENT &&
                    it.borrowerId == input.studentDocId &&
                    (input.schoolDocId.isBlank() || it.schoolId == input.schoolDocId)
            }
            .sortedByDescending { it.issueDateIso }
        val libraryRows = if (ownLibraryLoans.isEmpty()) {
            listOf("Library Borrowing History" to "No library books issued")
        } else {
            ownLibraryLoans.map { loan ->
                val returnedPart = if (loan.returnDateIso.isNotBlank()) "Returned ${loan.returnDateIso} (${loan.status.labelEn})" else "Due ${loan.dueDateIso} (Issued)"
                val finePart = if (loan.fineDuePaise > 0L) " • Fine ${LibraryMoneyFormat.formatPaise(loan.fineDuePaise)} [${loan.fineStatus.wireValue}]" else ""
                "${loan.bookTitle} [${loan.accessionNumber}]" to "Issued ${loan.issueDateIso} • $returnedPart$finePart"
            }
        }

        // Step 8: Assemble JSON & Sections
        onProgress(8, totalSteps)
        yield()
        val sections = listOf(
            DataCopySection("1. Student Identity & Contact", "1. छात्र पहचान व संपर्क", identityRows),
            DataCopySection("2. Class & Session History", "2. कक्षा व सत्र इतिहास", historyRows),
            DataCopySection("3. Attendance Summary", "3. उपस्थिति सारांश", attendanceRows),
            DataCopySection("4. Academic Marks", "4. परीक्षा अंक", marksRows),
            DataCopySection("5. Fee Ledger & Receipts", "5. शुल्क खाता व रसीदें", feeRows),
            DataCopySection("6. Documents Checklist", "6. दस्तावेज़ चेकलिस्ट", docRows),
            DataCopySection("7. Consent Records", "7. सहमति रिकॉर्ड", consentRows),
            DataCopySection("8. UDISE+ / Statutory Info (Last-4 Aadhaar Only)", "8. UDISE+ जानकारी (केवल आधार के अंतिम 4 अंक)", udiseRows),
            DataCopySection("9. Library Borrowing History", "9. पुस्तकालय पुस्तक निर्गम इतिहास", libraryRows)
        )

        val jsonText = buildUtf8Json(
            schoolName = schoolName,
            generatedDateIso = input.generatedDateIso,
            studentDocId = input.studentDocId,
            student = st,
            siblingNamesOnly = input.siblingNamesOnly,
            sections = sections,
            allowPhoto = allowPhoto,
            grievanceOfficerName = input.privacyProfile?.grievanceOfficerName.orEmpty(),
            grievanceOfficerEmail = input.privacyProfile?.grievanceOfficerEmail.orEmpty()
        )

        return StudentDataCopyDocument(
            studentDocId = input.studentDocId,
            studentName = st.name,
            schoolName = schoolName,
            generatedDateIso = input.generatedDateIso,
            jsonText = jsonText,
            sections = sections,
            includedPhoto = allowPhoto
        )
    }

    private fun buildUtf8Json(
        schoolName: String,
        generatedDateIso: String,
        studentDocId: String,
        student: StudentEntity,
        siblingNamesOnly: List<String>,
        sections: List<DataCopySection>,
        allowPhoto: Boolean,
        grievanceOfficerName: String,
        grievanceOfficerEmail: String
    ): String = buildString {
        appendLine("{")
        appendLine("  \"schema\": \"student_data_copy_v1\",")
        appendLine("  \"generatedDateIso\": \"${escJson(generatedDateIso)}\",")
        appendLine("  \"schoolName\": \"${escJson(schoolName)}\",")
        appendLine("  \"studentDocId\": \"${escJson(studentDocId)}\",")
        appendLine("  \"studentName\": \"${escJson(student.name)}\",")
        appendLine("  \"exclusionsNote\": \"Excludes internal staff remarks, other students' personal data, full 12-digit Aadhaar numbers, and live bus location history (no history is stored).\",")
        appendLine("  \"includedPhoto\": $allowPhoto,")
        appendLine("  \"grievanceOfficer\": { \"name\": \"${escJson(grievanceOfficerName)}\", \"email\": \"${escJson(grievanceOfficerEmail)}\" },")
        appendLine("  \"linkedSiblingNamesOnly\": [${siblingNamesOnly.distinct().joinToString(", ") { "\"${escJson(it)}\"" }}],")
        appendLine("  \"sections\": [")
        sections.forEachIndexed { idx, sec ->
            appendLine("    {")
            appendLine("      \"title\": \"${escJson(sec.titleEn)}\",")
            appendLine("      \"entries\": [")
            sec.rows.forEachIndexed { rIdx, (k, v) ->
                val comma = if (rIdx < sec.rows.lastIndex) "," else ""
                appendLine("        { \"field\": \"${escJson(k)}\", \"value\": \"${escJson(v)}\" }$comma")
            }
            appendLine("      ]")
            val secComma = if (idx < sections.lastIndex) "," else ""
            appendLine("    }$secComma")
        }
        appendLine("  ]")
        append("}")
    }

    private fun escJson(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(' ') else append(ch)
            }
        }
    }
}

// =============================================================================
// PART 4 — RETENTION SETTINGS (ALL OFF BY DEFAULT, ZERO HARD-CODED LEGAL YEARS)
// =============================================================================

enum class RetentionCategory(
    val id: String,
    val labelEn: String,
    val labelHi: String,
    val isFeeOrAccountsRelated: Boolean = false
) {
    LEFT_STUDENT_IDENTITY_CONTACT(
        id = "left_student_identity_contact",
        labelEn = "LEFT student identity & contact",
        labelHi = "स्कूल छोड़ चुके छात्र की पहचान व संपर्क"
    ),
    ATTENDANCE(
        id = "attendance",
        labelEn = "Attendance records",
        labelHi = "उपस्थिति रिकॉर्ड"
    ),
    MARKS(
        id = "marks",
        labelEn = "Marks & academic records",
        labelHi = "अंक व शैक्षणिक रिकॉर्ड"
    ),
    FEE_RECORDS(
        id = "fee_records",
        labelEn = "Fee records & receipts",
        labelHi = "शुल्क रिकॉर्ड व रसीदें",
        isFeeOrAccountsRelated = true
    ),
    DOCUMENTS_CHECKLIST(
        id = "documents_checklist",
        labelEn = "Documents checklist",
        labelHi = "दस्तावेज़ चेकलिस्ट"
    ),
    PHOTOS(
        id = "photos",
        labelEn = "Student photos",
        labelHi = "छात्र फ़ोटो"
    ),
    UDISE_EXTRA_INFO(
        id = "udise_extra_info",
        labelEn = "UDISE+ extra info",
        labelHi = "UDISE+ अतिरिक्त जानकारी"
    ),
    CONSENT_RECORDS(
        id = "consent_records",
        labelEn = "Consent records",
        labelHi = "सहमति रिकॉर्ड"
    ),
    PARENT_APP_LINK_DATA(
        id = "parent_app_link_data",
        labelEn = "Parent-app link data",
        labelHi = "अभिभावक ऐप लिंक डेटा"
    ),
    STOCK_ISSUES(
        id = "stock_issues",
        labelEn = "Stock-issue records",
        labelHi = "स्टॉक निर्गम रिकॉर्ड",
        isFeeOrAccountsRelated = true
    ),
    REQUEST_LOG(
        id = "request_log",
        labelEn = "Data-principal request log",
        labelHi = "डेटा अनुरोध लॉग"
    ),
    CURRICULUM_PLANS(
        id = "curriculum_plans",
        labelEn = "Curriculum & syllabus plans (no student data)",
        labelHi = "पाठ्यक्रम व सिलेबस योजना (कोई छात्र डेटा नहीं)"
    ),
    LIBRARY_RECORDS(
        id = "library_records",
        labelEn = "Library borrowing history (money-linked kept anonymised)",
        labelHi = "पुस्तकालय रिकॉर्ड (जुर्माने से जुड़े रिकॉर्ड अनामीकृत रखे जाते हैं)",
        isFeeOrAccountsRelated = true
    ),
    DRIVER_APP_LINK_DATA(
        id = "driver_app_link_data",
        labelEn = "Driver-app link, busViewers, live bus, boarding marks & trip summaries (~8-day TTL; no GPS history)",
        labelHi = "ड्राइवर ऐप लिंक, busViewers, लाइव बस, बोर्डिंग मार्क व ट्रिप सारांश (~8-दिन TTL; कोई GPS इतिहास नहीं)"
    );

    companion object {
        fun fromId(id: String?): RetentionCategory? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

enum class RetentionRuleMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    KEEP("KEEP", "Keep (OFF — no flagging)", "सुरक्षित रखें (बंद)"),
    FLAG_AFTER_YEARS("FLAG_AFTER_YEARS", "Flag for review after N years", "N वर्ष बाद समीक्षा हेतु चिह्नित");

    companion object {
        fun fromRaw(raw: String?): RetentionRuleMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: KEEP
    }
}

data class RetentionRuleEntry(
    val categoryId: String,
    val mode: RetentionRuleMode = RetentionRuleMode.KEEP,
    /** School-set years (0 = not set). ZERO hard-coded legal default. */
    val years: Int = 0
) {
    val isActiveFlagRule: Boolean
        get() = mode == RetentionRuleMode.FLAG_AFTER_YEARS && years > 0

    fun toMap(): Map<String, Any> = linkedMapOf(
        "categoryId" to categoryId,
        "mode" to mode.wireValue,
        "years" to if (mode == RetentionRuleMode.FLAG_AFTER_YEARS) years.coerceIn(0, 50) else 0
    )

    companion object {
        fun fromMap(categoryId: String, map: Map<*, *>?): RetentionRuleEntry {
            if (map == null) return RetentionRuleEntry(categoryId = categoryId)
            return RetentionRuleEntry(
                categoryId = categoryId,
                mode = RetentionRuleMode.fromRaw(map["mode"] as? String),
                years = (map["years"] as? Number)?.toInt()?.coerceIn(0, 50) ?: 0
            )
        }
    }
}

/**
 * Firestore document: `organisations/{orgId}/retentionSettings/{schoolId}`
 * Every category defaults to `KEEP` (all OFF by default). Nothing ever auto-deletes.
 */
data class SchoolRetentionSettings(
    val schoolId: String = "",
    val rulesByCategoryId: Map<String, RetentionRuleEntry> = emptyMap(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedAtMs: Long = 0L
) {
    fun ruleFor(category: RetentionCategory): RetentionRuleEntry =
        rulesByCategoryId[category.id] ?: RetentionRuleEntry(categoryId = category.id, mode = RetentionRuleMode.KEEP, years = 0)

    fun hasAnyActiveFlagRule(): Boolean =
        RetentionCategory.entries.any { ruleFor(it).isActiveFlagRule }

    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long): Map<String, Any> = linkedMapOf(
        "schoolId" to schoolId.trim(),
        "rules" to RetentionCategory.entries.associate { cat ->
            cat.id to ruleFor(cat).toMap()
        },
        "updatedByUid" to actorUid,
        "updatedByName" to actorName.trim().take(120),
        "updatedAtMs" to nowMs
    )

    companion object {
        fun fromMap(docId: String, map: Map<String, Any?>?): SchoolRetentionSettings {
            if (map == null) return SchoolRetentionSettings(schoolId = docId)
            val rawRules = (map["rules"] as? Map<*, *>).orEmpty()
            val parsed = LinkedHashMap<String, RetentionRuleEntry>()
            RetentionCategory.entries.forEach { cat ->
                parsed[cat.id] = RetentionRuleEntry.fromMap(cat.id, rawRules[cat.id] as? Map<*, *>)
            }
            return SchoolRetentionSettings(
                schoolId = (map["schoolId"] as? String)?.trim()?.ifBlank { docId } ?: docId,
                rulesByCategoryId = parsed,
                updatedByUid = (map["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (map["updatedByName"] as? String)?.trim().orEmpty(),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

data class FlaggedRetentionStudent(
    val student: StudentEntity,
    val studentDocId: String,
    val leftDateIso: String,
    val flaggedCategories: List<RetentionCategory>
)

object RetentionEvaluator {
    /**
     * Evaluates LEFT students against school-configured retention flag rules.
     * - Returns EMPTY when all rules are KEEP (default) or `years <= 0`.
     * - NEVER flags ACTIVE students.
     * - NEVER deletes anything; produces a review list only.
     */
    fun findFlaggedLeftStudents(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        certificates: List<SchoolCertificateRecord>,
        schoolDocId: String,
        retentionSettings: SchoolRetentionSettings,
        todayIso: String
    ): List<FlaggedRetentionStudent> {
        val activeRules = RetentionCategory.entries
            .map { it to retentionSettings.ruleFor(it) }
            .filter { (_, rule) -> rule.isActiveFlagRule }
        if (activeRules.isEmpty()) return emptyList()

        val todayDay = DataRequestEngine.parseIsoToEpochDay(todayIso) ?: return emptyList()
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(certificates)

        return students.mapNotNull { st ->
            val docId = studentDocIdByLongId[st.id] ?: st.id.toString()
            if (StudentLifecycle.isActive(st, studentDocId = docId, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
                return@mapNotNull null
            }
            val leftDateIso = resolveLeftDateIso(st, docId, certificates, schoolDocId)
            val leftDay = DataRequestEngine.parseIsoToEpochDay(leftDateIso) ?: return@mapNotNull null
            val matchedCats = activeRules.mapNotNull { (cat, rule) ->
                val thresholdDays = rule.years.toLong() * 365L
                if (todayDay - leftDay >= thresholdDays) cat else null
            }
            if (matchedCats.isEmpty()) null else FlaggedRetentionStudent(st, docId, leftDateIso, matchedCats)
        }
    }

    private fun resolveLeftDateIso(
        student: StudentEntity,
        studentDocId: String,
        certificates: List<SchoolCertificateRecord>,
        schoolDocId: String
    ): String {
        val fromStudent = student.leftDate.trim()
        if (DataRequestEngine.parseIsoToEpochDay(fromStudent) != null) return fromStudent.take(10)
        val certDate = certificates.firstOrNull {
            it.studentId == studentDocId &&
                (schoolDocId.isBlank() || it.schoolId == schoolDocId) &&
                it.certificateType == CertificateType.TC &&
                !it.isCancelled
        }?.issueDateIso.orEmpty()
        return certDate.take(10)
    }
}

// =============================================================================
// PART 4.2 & 4.3 — STUDENT ERASURE / ANONYMISATION PLANNER & EXECUTOR
// =============================================================================

data class StudentErasureOptions(
    val keepFeeLedgerAndReceipts: Boolean = true,
    val dryRun: Boolean = false,
    val backupConfirmed: Boolean = false,
    val includeMarksDeletion: Boolean = false,
    val includeAttendanceScrub: Boolean = false
)

enum class ErasureOperationKind {
    ANONYMISE_STUDENT_PROFILE,
    CLEAR_STUDENT_PHOTO,
    DELETE_UDISE_STUDENT_INFO,
    DELETE_DOCUMENTS_CHECKLIST,
    SCRUB_CONSENT_NOTES,
    DELETE_CHILD_SUMMARY,
    REVOKE_PARENT_LINK_CODES,
    ANONYMISE_FEE_RECEIPT_NAMES,
    DELETE_FEE_RECEIPTS_AND_OVERRIDES,
    DELETE_STUDENT_MARKS,
    ANONYMISE_MONEY_LINKED_LIBRARY_LOANS,
    DELETE_NON_MONEY_LIBRARY_LOANS,
    DELETE_CHILD_BUS_STATUS
}

data class ErasurePlannedAction(
    val stepIndex: Int,
    val kind: ErasureOperationKind,
    val category: RetentionCategory,
    val targetCollection: String,
    val targetDocIds: List<String>,
    val descriptionEn: String,
    val descriptionHi: String
)

data class StudentErasurePlan(
    val orgId: String,
    val schoolDocId: String,
    val studentDocId: String,
    val anonymisedDisplayLabel: String,
    val options: StudentErasureOptions,
    val actions: List<ErasurePlannedAction>,
    val totalPlannedDocOps: Int,
    val preservedFeeReceiptCount: Int
)

data class StudentErasureInventory(
    val studentDocId: String,
    val schoolDocId: String,
    val hasStudentDoc: Boolean = true,
    val hasPhoto: Boolean = false,
    val hasStudentInfoDoc: Boolean = false,
    val hasStudentDocumentsDoc: Boolean = false,
    val hasConsentRecordDoc: Boolean = false,
    val hasChildSummaryDoc: Boolean = false,
    val activeParentLinkCodes: List<String> = emptyList(),
    val feeReceiptDocIds: List<String> = emptyList(),
    val feeOverrideDocIds: List<String> = emptyList(),
    val markDocIds: List<String> = emptyList(),
    val moneyLinkedLibraryLoanDocIds: List<String> = emptyList(),
    val nonMoneyLibraryLoanDocIds: List<String> = emptyList(),
    val childBusStatusDocIds: List<String> = emptyList()
)

/**
 * Pure domain planner for Owner-gated student erasure / anonymisation.
 * Produces an exact, inspectable preview plan scoped strictly to one `(orgId, schoolDocId, studentDocId)`.
 */
object StudentErasurePlanner {
    fun makeAnonymisedLabel(studentDocId: String, admNo: String = ""): String {
        val raw = admNo.filter { it.isLetterOrDigit() }.ifBlank { studentDocId.filter { it.isLetterOrDigit() } }
        val suffix = raw.takeLast(4).ifBlank { "0000" }.uppercase(Locale.US)
        return "Former student #$suffix"
    }

    fun buildPlan(
        orgId: String,
        inventory: StudentErasureInventory,
        admNo: String = "",
        options: StudentErasureOptions = StudentErasureOptions()
    ): StudentErasurePlan {
        val label = makeAnonymisedLabel(inventory.studentDocId, admNo)
        val actions = mutableListOf<ErasurePlannedAction>()
        var idx = 0

        if (inventory.hasStudentDoc) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.ANONYMISE_STUDENT_PROFILE,
                category = RetentionCategory.LEFT_STUDENT_IDENTITY_CONTACT,
                targetCollection = "schools/${inventory.schoolDocId}/students",
                targetDocIds = listOf(inventory.studentDocId),
                descriptionEn = "Anonymise student profile to '$label' and clear guardian contact, address, DOB & previous school.",
                descriptionHi = "छात्र प्रोफ़ाइल को '$label' में बदलें और संपर्क, पता, जन्मतिथि व पिछला स्कूल हटाएँ।"
            )
        }
        if (inventory.hasPhoto) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.CLEAR_STUDENT_PHOTO,
                category = RetentionCategory.PHOTOS,
                targetCollection = "schools/${inventory.schoolDocId}/students",
                targetDocIds = listOf(inventory.studentDocId),
                descriptionEn = "Clear student photograph from profile.",
                descriptionHi = "प्रोफ़ाइल से छात्र की फ़ोटो हटाएँ।"
            )
        }
        if (inventory.hasStudentInfoDoc) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_UDISE_STUDENT_INFO,
                category = RetentionCategory.UDISE_EXTRA_INFO,
                targetCollection = "studentInfo",
                targetDocIds = listOf(inventory.studentDocId),
                descriptionEn = "Delete UDISE+ extended info document.",
                descriptionHi = "UDISE+ अतिरिक्त जानकारी दस्तावेज़ हटाएँ।"
            )
        }
        if (inventory.hasStudentDocumentsDoc) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_DOCUMENTS_CHECKLIST,
                category = RetentionCategory.DOCUMENTS_CHECKLIST,
                targetCollection = "studentDocuments",
                targetDocIds = listOf(inventory.studentDocId),
                descriptionEn = "Delete student documents checklist record.",
                descriptionHi = "छात्र दस्तावेज़ चेकलिस्ट रिकॉर्ड हटाएँ।"
            )
        }
        if (inventory.hasConsentRecordDoc) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.SCRUB_CONSENT_NOTES,
                category = RetentionCategory.CONSENT_RECORDS,
                targetCollection = "consentRecords",
                targetDocIds = listOf(inventory.studentDocId),
                descriptionEn = "Scrub guardian names and free-text notes from consent record (keeping anonymised audit proof).",
                descriptionHi = "सहमति रिकॉर्ड से अभिभावक नाम और टिप्पणियाँ हटाएँ (केवल अनामीकृत प्रमाण रखें)।"
            )
        }
        if (inventory.hasChildSummaryDoc) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_CHILD_SUMMARY,
                category = RetentionCategory.PARENT_APP_LINK_DATA,
                targetCollection = "childSummaries",
                targetDocIds = listOf(inventory.studentDocId),
                descriptionEn = "Delete Parent app child summary document and immediately remove guardian UIDs from live bus visibility (busViewers).",
                descriptionHi = "अभिभावक ऐप छात्र सारांश दस्तावेज़ हटाएँ और अभिभावक UID को लाइव बस दृश्यता (busViewers) से तुरंत हटाएँ।"
            )
        }
        if (inventory.activeParentLinkCodes.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.REVOKE_PARENT_LINK_CODES,
                category = RetentionCategory.PARENT_APP_LINK_DATA,
                targetCollection = "parentLinkCodes",
                targetDocIds = inventory.activeParentLinkCodes,
                descriptionEn = "Revoke ${inventory.activeParentLinkCodes.size} Parent app link code(s).",
                descriptionHi = "${inventory.activeParentLinkCodes.size} अभिभावक लिंक कोड रद्द करें।"
            )
        }

        // Fee receipts are an immutable accounting ledger in Firestore rules (single-doc delete is
        // blocked to preserve receipt numbering and audit integrity); Owner anonymises snapshot names
        // in place instead of deleting receipts, and deletes studentFeeOverrides when ledger retention is off.
        if (inventory.feeReceiptDocIds.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.ANONYMISE_FEE_RECEIPT_NAMES,
                category = RetentionCategory.FEE_RECORDS,
                targetCollection = "feeReceipts",
                targetDocIds = inventory.feeReceiptDocIds,
                descriptionEn = "Keep ${inventory.feeReceiptDocIds.size} fee receipt(s) & numbering intact while replacing snapshot name with '$label'.",
                descriptionHi = "${inventory.feeReceiptDocIds.size} शुल्क रसीदें व रसीद संख्या सुरक्षित रखते हुए नाम को '$label' से बदलें।"
            )
        }
        if (!options.keepFeeLedgerAndReceipts && inventory.feeOverrideDocIds.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_FEE_RECEIPTS_AND_OVERRIDES,
                category = RetentionCategory.FEE_RECORDS,
                targetCollection = "studentFeeOverrides",
                targetDocIds = inventory.feeOverrideDocIds,
                descriptionEn = "Delete ${inventory.feeOverrideDocIds.size} student fee override(s).",
                descriptionHi = "${inventory.feeOverrideDocIds.size} छात्र शुल्क छूट रिकॉर्ड हटाएँ।"
            )
        }

        if (options.includeMarksDeletion && inventory.markDocIds.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_STUDENT_MARKS,
                category = RetentionCategory.MARKS,
                targetCollection = "schools/${inventory.schoolDocId}/marks",
                targetDocIds = inventory.markDocIds,
                descriptionEn = "Delete ${inventory.markDocIds.size} exam mark record(s).",
                descriptionHi = "${inventory.markDocIds.size} परीक्षा अंक रिकॉर्ड हटाएँ।"
            )
        }
        if (inventory.moneyLinkedLibraryLoanDocIds.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.ANONYMISE_MONEY_LINKED_LIBRARY_LOANS,
                category = RetentionCategory.LIBRARY_RECORDS,
                targetCollection = "libraryLoans",
                targetDocIds = inventory.moneyLinkedLibraryLoanDocIds,
                descriptionEn = "Keep ${inventory.moneyLinkedLibraryLoanDocIds.size} fine/receipt-linked library loan(s) for accounts while replacing borrower name with '$label' and clearing phone.",
                descriptionHi = "${inventory.moneyLinkedLibraryLoanDocIds.size} जुर्माने/रसीद से जुड़े पुस्तकालय रिकॉर्ड सुरक्षित रखते हुए नाम को '$label' में बदलें।"
            )
        }
        if (inventory.nonMoneyLibraryLoanDocIds.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_NON_MONEY_LIBRARY_LOANS,
                category = RetentionCategory.LIBRARY_RECORDS,
                targetCollection = "libraryLoans",
                targetDocIds = inventory.nonMoneyLibraryLoanDocIds,
                descriptionEn = "Delete ${inventory.nonMoneyLibraryLoanDocIds.size} closed non-money-linked library loan record(s).",
                descriptionHi = "${inventory.nonMoneyLibraryLoanDocIds.size} बिना जुर्माने वाले बंद पुस्तकालय रिकॉर्ड हटाएँ।"
            )
        }
        if (inventory.childBusStatusDocIds.isNotEmpty()) {
            actions += ErasurePlannedAction(
                stepIndex = idx++,
                kind = ErasureOperationKind.DELETE_CHILD_BUS_STATUS,
                category = RetentionCategory.DRIVER_APP_LINK_DATA,
                targetCollection = "childBusStatus",
                targetDocIds = inventory.childBusStatusDocIds,
                descriptionEn = "Clean up ${inventory.childBusStatusDocIds.size} recent daily bus boarding mark(s) (best-effort; remaining entries auto-expire within ~8 days via TTL) and revoke busSummaries.childKeys.",
                descriptionHi = "${inventory.childBusStatusDocIds.size} हालिया बस बोर्डिंग मार्क साफ़ करें (सर्वोत्तम प्रयास; शेष ~8 दिन में TTL से स्वतः हटते हैं) और busSummaries.childKeys हटाएँ।"
            )
        }

        val totalOps = actions.sumOf { it.targetDocIds.size.coerceAtLeast(1) }
        return StudentErasurePlan(
            orgId = orgId,
            schoolDocId = inventory.schoolDocId,
            studentDocId = inventory.studentDocId,
            anonymisedDisplayLabel = label,
            options = options,
            actions = actions,
            totalPlannedDocOps = totalOps,
            preservedFeeReceiptCount = inventory.feeReceiptDocIds.size
        )
    }
}

/**
 * Storage abstraction implemented by Firestore in production and by an in-memory FakeStore in JVM unit tests.
 */
interface StudentErasureStore {
    suspend fun anonymiseStudentProfile(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        anonymisedName: String,
        clearPhoto: Boolean
    )

    suspend fun deleteDocument(orgId: String, collection: String, docId: String)

    suspend fun scrubConsentRecord(orgId: String, schoolDocId: String, studentDocId: String)

    suspend fun revokeParentLinkCodesBatch(orgId: String, codesChunk: List<String>)

    suspend fun anonymiseFeeReceiptsBatch(orgId: String, receiptDocIdsChunk: List<String>, anonymisedName: String)

    suspend fun anonymiseLibraryLoansBatch(orgId: String, loanDocIdsChunk: List<String>, anonymisedName: String) {}

    suspend fun deleteSchoolSubcollectionDocsBatch(orgId: String, schoolDocId: String, subcollection: String, docIdsChunk: List<String>)

    suspend fun deleteOrgSubcollectionDocsBatch(orgId: String, collection: String, docIdsChunk: List<String>)

    suspend fun deleteChildBusStatusBestEffortBatch(orgId: String, docIdsChunk: List<String>) {}

    suspend fun writeCountsOnlyAuditLog(
        orgId: String,
        schoolDocId: String,
        summaryCountsOnly: String
    )
}

data class StudentErasureExecutionResult(
    val completed: Boolean,
    val dryRun: Boolean,
    val cancelled: Boolean = false,
    val completedStepCount: Int = 0,
    val totalStepCount: Int = 0,
    val totalDocOpsExecuted: Int = 0,
    val nextResumeStepIndex: Int = 0,
    val auditSummaryCountsOnly: String = ""
)

object StudentErasureExecutor {
    const val MAX_BATCH_OPS: Int = 400

    /**
     * Executes [plan] in chunks of at most [MAX_BATCH_OPS] (400) ops per batch.
     * - Dry-run returns immediately with zero mutations.
     * - Resumable from [resumeFromStepIndex].
     * - Writes a single counts-only audit entry (zero PII) when live execution completes.
     */
    suspend fun execute(
        plan: StudentErasurePlan,
        store: StudentErasureStore,
        resumeFromStepIndex: Int = 0,
        isCancelled: () -> Boolean = { false },
        onProgress: (completedSteps: Int, totalSteps: Int, label: String) -> Unit = { _, _, _ -> }
    ): StudentErasureExecutionResult {
        val total = plan.actions.size
        if (plan.options.dryRun) {
            val summary = "Dry-run erasure preview: ${plan.actions.size} categories, ${plan.totalPlannedDocOps} doc ops, keptReceipts=${plan.preservedFeeReceiptCount}"
            return StudentErasureExecutionResult(
                completed = true,
                dryRun = true,
                completedStepCount = total,
                totalStepCount = total,
                totalDocOpsExecuted = 0,
                nextResumeStepIndex = 0,
                auditSummaryCountsOnly = summary
            )
        }

        val start = resumeFromStepIndex.coerceIn(0, total)
        var doneSteps = start
        var executedOps = 0
        val countsByKind = LinkedHashMap<String, Int>()

        for (i in start until total) {
            if (isCancelled()) {
                return StudentErasureExecutionResult(
                    completed = false,
                    dryRun = false,
                    cancelled = true,
                    completedStepCount = doneSteps,
                    totalStepCount = total,
                    totalDocOpsExecuted = executedOps,
                    nextResumeStepIndex = i
                )
            }
            val action = plan.actions[i]
            onProgress(doneSteps, total, action.descriptionEn)
            yield()

            when (action.kind) {
                ErasureOperationKind.ANONYMISE_STUDENT_PROFILE -> {
                    val alsoClearPhoto = plan.actions.any { it.kind == ErasureOperationKind.CLEAR_STUDENT_PHOTO }
                    store.anonymiseStudentProfile(
                        orgId = plan.orgId,
                        schoolDocId = plan.schoolDocId,
                        studentDocId = plan.studentDocId,
                        anonymisedName = plan.anonymisedDisplayLabel,
                        clearPhoto = alsoClearPhoto
                    )
                    executedOps += 1
                    countsByKind["profileAnonymised"] = 1
                }
                ErasureOperationKind.CLEAR_STUDENT_PHOTO -> {
                    if (plan.actions.none { it.kind == ErasureOperationKind.ANONYMISE_STUDENT_PROFILE }) {
                        store.anonymiseStudentProfile(
                            orgId = plan.orgId,
                            schoolDocId = plan.schoolDocId,
                            studentDocId = plan.studentDocId,
                            anonymisedName = plan.anonymisedDisplayLabel,
                            clearPhoto = true
                        )
                        executedOps += 1
                    }
                    countsByKind["photoCleared"] = 1
                }
                ErasureOperationKind.DELETE_UDISE_STUDENT_INFO -> {
                    store.deleteDocument(plan.orgId, "studentInfo", plan.studentDocId)
                    executedOps += 1
                    countsByKind["udiseDeleted"] = 1
                }
                ErasureOperationKind.DELETE_DOCUMENTS_CHECKLIST -> {
                    store.deleteDocument(plan.orgId, "studentDocuments", plan.studentDocId)
                    executedOps += 1
                    countsByKind["documentsDeleted"] = 1
                }
                ErasureOperationKind.SCRUB_CONSENT_NOTES -> {
                    store.scrubConsentRecord(plan.orgId, plan.schoolDocId, plan.studentDocId)
                    executedOps += 1
                    countsByKind["consentScrubbed"] = 1
                }
                ErasureOperationKind.DELETE_CHILD_SUMMARY -> {
                    store.deleteDocument(plan.orgId, "childSummaries", plan.studentDocId)
                    executedOps += 1
                    countsByKind["childSummaryDeleted"] = 1
                }
                ErasureOperationKind.REVOKE_PARENT_LINK_CODES -> {
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.revokeParentLinkCodesBatch(plan.orgId, chunk)
                        executedOps += chunk.size
                    }
                    countsByKind["linkCodesRevoked"] = action.targetDocIds.size
                }
                ErasureOperationKind.ANONYMISE_FEE_RECEIPT_NAMES -> {
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.anonymiseFeeReceiptsBatch(plan.orgId, chunk, plan.anonymisedDisplayLabel)
                        executedOps += chunk.size
                    }
                    countsByKind["receiptsAnonymised"] = action.targetDocIds.size
                }
                ErasureOperationKind.DELETE_FEE_RECEIPTS_AND_OVERRIDES -> {
                    // Only studentFeeOverrides are deleted; feeReceipts are immutable in Firestore rules
                    // and handled via ANONYMISE_FEE_RECEIPT_NAMES so receipt numbering stays intact.
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.deleteOrgSubcollectionDocsBatch(plan.orgId, "studentFeeOverrides", chunk)
                        executedOps += chunk.size
                    }
                    countsByKind["feeOverridesDeleted"] = action.targetDocIds.size
                }
                ErasureOperationKind.DELETE_STUDENT_MARKS -> {
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.deleteSchoolSubcollectionDocsBatch(plan.orgId, plan.schoolDocId, "marks", chunk)
                        executedOps += chunk.size
                    }
                    countsByKind["marksDeleted"] = action.targetDocIds.size
                }
                ErasureOperationKind.ANONYMISE_MONEY_LINKED_LIBRARY_LOANS -> {
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.anonymiseLibraryLoansBatch(plan.orgId, chunk, plan.anonymisedDisplayLabel)
                        executedOps += chunk.size
                    }
                    countsByKind["libraryLoansAnonymised"] = action.targetDocIds.size
                }
                ErasureOperationKind.DELETE_NON_MONEY_LIBRARY_LOANS -> {
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.deleteOrgSubcollectionDocsBatch(plan.orgId, "libraryLoans", chunk)
                        executedOps += chunk.size
                    }
                    countsByKind["libraryLoansDeleted"] = action.targetDocIds.size
                }
                ErasureOperationKind.DELETE_CHILD_BUS_STATUS -> {
                    action.targetDocIds.chunked(MAX_BATCH_OPS).forEach { chunk ->
                        store.deleteChildBusStatusBestEffortBatch(plan.orgId, chunk)
                        executedOps += chunk.size
                    }
                    countsByKind["childBusStatusCleaned"] = action.targetDocIds.size
                }
            }
            doneSteps++
            onProgress(doneSteps, total, action.descriptionEn)
        }

        // Counts-only audit summary: ZERO student names, mobiles, addresses, or personal identifiers!
        val countsText = countsByKind.entries.joinToString(", ") { "${it.key}=${it.value}" }
        val auditSummary = "Student erasure completed: steps=$doneSteps, ops=$executedOps, keptReceipts=${plan.preservedFeeReceiptCount}" +
            (if (countsText.isNotBlank()) " ($countsText)" else "")
        store.writeCountsOnlyAuditLog(
            orgId = plan.orgId,
            schoolDocId = plan.schoolDocId,
            summaryCountsOnly = auditSummary.take(280)
        )

        return StudentErasureExecutionResult(
            completed = true,
            dryRun = false,
            cancelled = false,
            completedStepCount = doneSteps,
            totalStepCount = total,
            totalDocOpsExecuted = executedOps,
            nextResumeStepIndex = 0,
            auditSummaryCountsOnly = auditSummary
        )
    }
}
