package com.example.domain

import com.example.data.ClassGroupEntity
import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.cloud.StableDocId
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// ============================================================================
// BACKUP & EXPORT ZIP ENGINE + 30-DAY REMINDER
// ============================================================================

enum class BackupExportScope(val wireValue: String, val labelEn: String, val labelHi: String) {
    SCHOOL("SCHOOL", "Active School Only", "केवल वर्तमान विद्यालय"),
    ORGANISATION("ORGANISATION", "Whole Organisation (All Schools)", "पूरी संस्था (सभी विद्यालय)")
}

data class BackupExportDataset(
    val orgName: String,
    val scope: BackupExportScope,
    val schools: List<SchoolEntity>,
    val schoolDocIdByStableId: Map<Long, String>,
    val classGroups: List<ClassGroupEntity>,
    val schoolClasses: List<SchoolClassEntity>,
    val subjects: List<SubjectEntity>,
    val students: List<Pair<String, StudentEntity>>, // (docId, entity)
    val marks: List<MarkEntity>,
    val feeStructures: List<FeeStructureConfig>,
    val feeOverrides: List<StudentFeeOverride>,
    val feeReceipts: List<FeeReceiptRecord>,
    val attendanceSheets: List<StudentAttendanceSheet>,
    val teachers: List<TeacherProfile>,
    val cashBookEntries: List<CashBookEntryRecord>,
    val certificates: List<SchoolCertificateRecord>,
    val salaryMonthlyRecords: List<SalaryMonthlyRecord> = emptyList(),
    val marksheetRegisters: List<MarksheetRegisterRecord> = emptyList(),
    val curriculumPlans: List<CurriculumPlanRecord> = emptyList(),
    val libraryBooks: List<LibraryBookRecord> = emptyList(),
    val libraryLoans: List<LibraryLoanRecord> = emptyList(),
    val driverLinks: List<DriverLinkBackupRecord> = emptyList(),
    val activeSession: String
)

data class BackupExportZipResult(
    val fileName: String,
    val zipBytes: ByteArray,
    val includedFiles: List<String>,
    val includedSalaryCsv: Boolean,
    val studentCount: Int,
    val receiptCount: Int
)

data class BackupExportLogRecord(
    val id: String,
    val scope: BackupExportScope,
    val schoolId: String,
    val fileName: String,
    val includedSalaryCsv: Boolean,
    val studentCount: Int,
    val receiptCount: Int,
    val actorUid: String,
    val actorName: String,
    val actorRole: String,
    val exportedAtMs: Long,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(createdAtValue: Any): Map<String, Any> = mapOf(
        "scope" to scope.wireValue,
        "schoolId" to schoolId.trim().take(128),
        "fileName" to fileName.trim().take(160),
        "includedSalaryCsv" to includedSalaryCsv,
        "studentCount" to studentCount.coerceAtLeast(0).toLong(),
        "receiptCount" to receiptCount.coerceAtLeast(0).toLong(),
        "actorUid" to actorUid,
        "actorName" to actorName.trim().ifBlank { "Owner" }.take(120),
        "actorRole" to "OWNER",
        "exportedAtMs" to exportedAtMs.coerceAtLeast(0L),
        "createdAt" to createdAtValue
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): BackupExportLogRecord? {
            if (data == null) return null
            val fileName = (data["fileName"] as? String)?.trim().orEmpty()
            if (fileName.isEmpty()) return null
            val scopeRaw = (data["scope"] as? String).orEmpty()
            val scope = BackupExportScope.entries.firstOrNull { it.wireValue.equals(scopeRaw, ignoreCase = true) }
                ?: BackupExportScope.SCHOOL
            return BackupExportLogRecord(
                id = docId,
                scope = scope,
                schoolId = (data["schoolId"] as? String).orEmpty(),
                fileName = fileName,
                includedSalaryCsv = (data["includedSalaryCsv"] as? Boolean) ?: false,
                studentCount = (data["studentCount"] as? Number)?.toInt() ?: 0,
                receiptCount = (data["receiptCount"] as? Number)?.toInt() ?: 0,
                actorUid = (data["actorUid"] as? String).orEmpty(),
                actorName = (data["actorName"] as? String).orEmpty(),
                actorRole = (data["actorRole"] as? String).orEmpty().ifBlank { "OWNER" },
                exportedAtMs = (data["exportedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class BackupReminderStatus(
    val lastBackupEpochMs: Long,
    val lastBackupDateDisplay: String,
    val daysSinceBackup: Int?,
    val isOverdue30Days: Boolean,
    val headlineEn: String,
    val headlineHi: String,
    val subtextEn: String,
    val subtextHi: String
)

object BackupReminderEngine {
    const val REMINDER_THRESHOLD_DAYS = 30
    private const val DAY_MS = 86_400_000L

    fun computeStatus(lastBackupEpochMs: Long, nowMs: Long = System.currentTimeMillis()): BackupReminderStatus {
        if (lastBackupEpochMs <= 0L) {
            return BackupReminderStatus(
                lastBackupEpochMs = 0L,
                lastBackupDateDisplay = "Never",
                daysSinceBackup = null,
                isOverdue30Days = true,
                headlineEn = "No manual backup taken yet",
                headlineHi = "अभी तक मैनुअल बैकअप नहीं लिया गया है",
                subtextEn = "Firebase keeps your cloud copy automatically. Take a monthly ZIP copy for your own records.",
                subtextHi = "Firebase आपकी क्लाउड कॉपी सुरक्षित रखता है। अपने रिकॉर्ड के लिए महीने में एक बार ZIP बैकअप लें।"
            )
        }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        }
        val dateText = fmt.format(Date(lastBackupEpochMs))
        val diffDays = ((nowMs - lastBackupEpochMs).coerceAtLeast(0L) / DAY_MS).toInt()
        val overdue = diffDays >= REMINDER_THRESHOLD_DAYS
        return BackupReminderStatus(
            lastBackupEpochMs = lastBackupEpochMs,
            lastBackupDateDisplay = dateText,
            daysSinceBackup = diffDays,
            isOverdue30Days = overdue,
            headlineEn = if (overdue) "Last backup: $dateText ($diffDays days ago — backup due)" else "Last backup: $dateText ($diffDays day(s) ago)",
            headlineHi = if (overdue) "अंतिम बैकअप: $dateText ($diffDays दिन पहले — बैकअप लें)" else "अंतिम बैकअप: $dateText ($diffDays दिन पहले)",
            subtextEn = "Manual export only — Firebase automatically keeps your cloud copy.",
            subtextHi = "यह मैनुअल एक्सपोर्ट है — Firebase आपकी क्लाउड कॉपी सुरक्षित रखता है।"
        )
    }
}

object BackupExportZipEngine {

    /**
     * Generates a clean, Excel-ready `.zip` backup containing `README.txt` + CSV tables.
     * SECURITY RULE: `staff_salary.csv` is included ONLY when `actorMember` is `OrgRole.OWNER`.
     * Admins receive all other tables but NEVER `staff_salary.csv`.
     */
    fun buildBackupZip(
        dataset: BackupExportDataset,
        actorMember: MemberAccessProfile?,
        exportedAtMs: Long = System.currentTimeMillis()
    ): Result<BackupExportZipResult> {
        if (!SessionBackupAccessEvaluator.canUseBackupExport(actorMember)) {
            return Result.failure(SecurityException("Only the Owner can export a backup."))
        }
        val includeSalary = SessionBackupAccessEvaluator.canIncludeSalaryInBackup(actorMember)
        val dateStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date(exportedAtMs))
        val scopeSlug = if (dataset.scope == BackupExportScope.ORGANISATION) {
            StableDocId.sanitizeSegment(dataset.orgName.ifBlank { "Org" })
        } else {
            StableDocId.sanitizeSegment(dataset.schools.firstOrNull()?.name ?: "School")
        }
        val zipFileName = "Backup_${scopeSlug}_$dateStamp.zip"

        val schoolNameByStableId = dataset.schools.associate { it.id to it.name }
        val schoolNameByDocId = dataset.schools.associate { (dataset.schoolDocIdByStableId[it.id] ?: it.id.toString()) to it.name }
        val studentById = dataset.students.associate { it.second.id to it.second }

        val files = linkedMapOf<String, String>()
        files["students.csv"] = buildStudentsCsv(dataset.students, schoolNameByStableId)
        files["guardians.csv"] = buildGuardiansCsv(dataset.students, schoolNameByStableId)
        files["class_structure.csv"] = buildClassStructureCsv(dataset.schools, dataset.classGroups, dataset.schoolClasses, dataset.subjects)
        files["fee_receipts.csv"] = buildFeeReceiptsCsv(dataset.feeReceipts, schoolNameByDocId)
        files["fee_dues.csv"] = buildFeeDuesCsv(dataset, schoolNameByDocId)
        files["attendance_summary.csv"] = buildAttendanceSummaryCsv(dataset.attendanceSheets, schoolNameByDocId)
        files["marks.csv"] = buildMarksCsv(dataset.marks, studentById, schoolNameByStableId)
        files["teachers.csv"] = buildTeachersCsv(dataset.teachers, schoolNameByDocId)
        files["cash_book.csv"] = buildCashBookCsv(dataset.cashBookEntries, schoolNameByDocId)
        files["certificates_register.csv"] = buildCertificatesCsv(dataset.certificates, schoolNameByDocId)
        files["marksheet_register.csv"] = MarksheetRegisterEngine.buildRegisterCsv(
            records = dataset.marksheetRegisters,
            schoolNameById = schoolNameByDocId
        )
        files["curriculum_plans.csv"] = CurriculumCsvImportEngine.exportPlansToCsv(
            plans = dataset.curriculumPlans,
            includeProgressColumns = true
        )
        files["library_books.csv"] = LibraryCsvEngine.exportBooksCsv(dataset.libraryBooks)
        files["library_loans.csv"] = LibraryCsvEngine.exportLoansCsv(dataset.libraryLoans)
        files["driver_links.csv"] = DriverLinkBackupCsvEngine.exportCsv(dataset.driverLinks)
        if (includeSalary) {
            files["staff_salary.csv"] = buildSalaryCsv(dataset.salaryMonthlyRecords, schoolNameByDocId)
        }

        val readme = buildReadmeTxt(
            dataset = dataset,
            exportedAtMs = exportedAtMs,
            includedFileNames = files.keys.toList(),
            includedSalaryCsv = includeSalary
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("README.txt", readme)
            for ((name, csv) in files) {
                addEntry(name, "\uFEFF$csv")
            }
        }

        return Result.success(
            BackupExportZipResult(
                fileName = zipFileName,
                zipBytes = baos.toByteArray(),
                includedFiles = listOf("README.txt") + files.keys.toList(),
                includedSalaryCsv = includeSalary,
                studentCount = dataset.students.size,
                receiptCount = dataset.feeReceipts.size
            )
        )
    }

    private fun buildReadmeTxt(
        dataset: BackupExportDataset,
        exportedAtMs: Long,
        includedFileNames: List<String>,
        includedSalaryCsv: Boolean
    ): String = buildString {
        val dateText = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date(exportedAtMs))
        appendLine("SCHOOL DATA BACKUP (MANUAL EXPORT)")
        appendLine("==================================")
        appendLine("Organisation : ${dataset.orgName.ifBlank { "School Organisation" }}")
        appendLine("Scope        : ${dataset.scope.labelEn}")
        appendLine("Schools      : ${dataset.schools.joinToString(", ") { it.name }}")
        appendLine("Exported On  : $dateText")
        appendLine("Note         : This is a manual backup copy for your own records. Cloud data remains safely stored in Firebase.")
        appendLine()
        appendLine("FILES INCLUDED:")
        includedFileNames.forEach { appendLine(" - $it") }
        if (!includedSalaryCsv) {
            appendLine()
            appendLine("Note: staff_salary.csv is included only in Owner exports.")
        }
        appendLine()
        appendLine("All CSV files are UTF-8 (with BOM) and open directly in Microsoft Excel or Google Sheets.")
    }

    private fun buildStudentsCsv(
        students: List<Pair<String, StudentEntity>>,
        schoolNameByStableId: Map<Long, String>
    ): String = buildString {
        appendLine("School,Session,Class,Section,Roll No,Admission No,Student Name,Father Name,Mother Name,DOB,Mobile,Second Mobile,Address,Uses Transport,Transport Route,Transport Monthly Rs,Status,Left Date,Left Reason,Left TC Number,Left By,Transport History")
        for ((_, st) in students.sortedWith(compareBy<Pair<String, StudentEntity>> { it.second.session }.thenBy { it.second.className }.thenBy { it.second.section }.thenBy { it.second.rollNo })) {
            appendLine(
                listOf(
                    schoolNameByStableId[st.schoolId].orEmpty(),
                    st.session, st.className, st.section, st.rollNo.toString(), st.admNo,
                    st.name, st.fatherName, st.motherName, st.dob, st.mobile, st.secondMobile,
                    st.address, if (st.usesTransport) "Yes" else "No", st.transportRouteName,
                    st.transportMonthlyAmount.toString(), st.status, st.leftDate, st.leftReason,
                    st.leftTcNumber, st.leftBy, st.transportHistorySnapshot
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildGuardiansCsv(
        students: List<Pair<String, StudentEntity>>,
        schoolNameByStableId: Map<Long, String>
    ): String = buildString {
        appendLine("School,Session,Father Name,Mother Name,Primary Mobile,Second Mobile,Address,Sibling Group,Student Name,Class,Admission No")
        for ((_, st) in students) {
            appendLine(
                listOf(
                    schoolNameByStableId[st.schoolId].orEmpty(),
                    st.session, st.fatherName, st.motherName, st.mobile, st.secondMobile,
                    st.address, st.siblingGroupId, st.name, "${st.className}-${st.section}", st.admNo
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildClassStructureCsv(
        schools: List<SchoolEntity>,
        classGroups: List<ClassGroupEntity>,
        schoolClasses: List<SchoolClassEntity>,
        subjects: List<SubjectEntity>
    ): String = buildString {
        appendLine("School,Class Group,Class Name,Sort Order,Subjects")
        val schoolMap = schools.associateBy { it.id }
        val groupMap = classGroups.associateBy { it.id }
        val subjectsByGroup = subjects.groupBy { it.classGroupId }
        for (cls in schoolClasses.sortedWith(compareBy<SchoolClassEntity> { it.schoolId }.thenBy { it.sortOrder })) {
            val schName = schoolMap[cls.schoolId]?.name.orEmpty()
            val grp = groupMap[cls.classGroupId]
            val subs = subjectsByGroup[cls.classGroupId].orEmpty().sortedBy { it.sortOrder }.joinToString("; ") { it.name }
            appendLine(listOf(schName, grp?.name.orEmpty(), cls.name, cls.sortOrder.toString(), subs).joinToString(",") { csvEscape(it) })
        }
    }

    private fun buildFeeReceiptsCsv(
        receipts: List<FeeReceiptRecord>,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("School,Session,Receipt No,Date,Student Name,Admission No,Class,Section,Before Concession,Concession,Net Payable,Amount Paid,Payment Mode,Status,Received By")
        for (r in receipts.sortedByDescending { it.receiptDateIso }) {
            appendLine(
                listOf(
                    schoolNameByDocId[r.schoolId] ?: r.schoolId,
                    r.session, r.receiptNumber, r.receiptDateIso, r.studentName, r.studentAdmNo,
                    r.className, r.section, r.totalBeforeConcession.toString(), r.concessionAmount.toString(),
                    r.netPayableAmount.toString(), r.amountPaid.toString(), r.paymentMode.label,
                    r.status.wireValue, r.receivedByName
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildFeeDuesCsv(
        dataset: BackupExportDataset,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("School,Session,Student Name,Admission No,Class,Section,Mobile,Previous Session Due,Total Scheduled,Total Paid,Total Concession,Remaining Due,Due Months")
        val structureByKey = dataset.feeStructures.associateBy { "${it.schoolId}|${it.session.lowercase(Locale.US)}" }
        val overrideByKey = dataset.feeOverrides.associateBy { "${it.schoolId}|${it.session.lowercase(Locale.US)}|${it.studentId}" }
        val receiptsByKey = dataset.feeReceipts.groupBy { "${it.schoolId}|${it.session.lowercase(Locale.US)}|${it.studentId}" }

        for ((stuDocId, st) in dataset.students) {
            if (!StudentLifecycle.isActive(st)) continue
            val schDocId = dataset.schoolDocIdByStableId[st.schoolId] ?: continue
            val struct = structureByKey["$schDocId|${st.session.lowercase(Locale.US)}"] ?: continue
            val ov = overrideByKey["$schDocId|${st.session.lowercase(Locale.US)}|$stuDocId"]
            val rcps = receiptsByKey["$schDocId|${st.session.lowercase(Locale.US)}|$stuDocId"].orEmpty()
            val acct = FeeCollectionEngine.computeStudentFeeAccount(struct, st, stuDocId, ov, rcps)
            if (acct.totalRemainingDue > 0) {
                appendLine(
                    listOf(
                        schoolNameByDocId[schDocId] ?: schDocId,
                        st.session, st.name, st.admNo, st.className, st.section, st.mobile,
                        (acct.previousSessionDueCell?.remainingDue ?: 0).toString(),
                        acct.totalScheduledFee.toString(),
                        acct.totalPaidOnGrid.toString(),
                        acct.totalConcessionOnGrid.toString(),
                        acct.totalRemainingDue.toString(),
                        acct.dueMonthsList.joinToString(" ")
                    ).joinToString(",") { csvEscape(it) }
                )
            }
        }
    }

    private fun buildAttendanceSummaryCsv(
        sheets: List<StudentAttendanceSheet>,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("School,Session,Date,Class,Section,Total Marked,Present,Absent,Leave,Late,Half Day,Taken By")
        for (sh in sheets.sortedByDescending { it.date }) {
            val entries = sh.entries.values
            appendLine(
                listOf(
                    schoolNameByDocId[sh.schoolId] ?: sh.schoolId,
                    sh.session, sh.date, sh.className, sh.section,
                    entries.size.toString(),
                    entries.count { it.status == StudentAttendanceStatus.PRESENT }.toString(),
                    entries.count { it.status == StudentAttendanceStatus.ABSENT }.toString(),
                    entries.count { it.status == StudentAttendanceStatus.LEAVE }.toString(),
                    entries.count { it.status == StudentAttendanceStatus.LATE }.toString(),
                    entries.count { it.status == StudentAttendanceStatus.HALF_DAY }.toString(),
                    sh.updatedByName
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildMarksCsv(
        marks: List<MarkEntity>,
        studentById: Map<Long, StudentEntity>,
        schoolNameByStableId: Map<Long, String>
    ): String = buildString {
        appendLine("School,Session,Class,Section,Roll No,Admission No,Student Name,Subject,Component,Marks")
        for (m in marks) {
            val st = studentById[m.studentId] ?: continue
            appendLine(
                listOf(
                    schoolNameByStableId[st.schoolId].orEmpty(),
                    st.session, st.className, st.section, st.rollNo.toString(), st.admNo,
                    st.name, m.subjectName, m.componentKey, m.rawValue
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildTeachersCsv(
        teachers: List<TeacherProfile>,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("Schools,Name,Mobile,Email,Subjects,Max Periods/Day,Has Login,Active")
        for (t in teachers.sortedBy { it.name.lowercase(Locale.US) }) {
            val schoolLabels = t.schoolIds.joinToString("; ") { schoolNameByDocId[it] ?: it }
            appendLine(
                listOf(
                    schoolLabels,
                    t.name, t.mobile, t.email,
                    t.subjects.joinToString("; "),
                    t.maxPeriodsPerDay.toString(),
                    if (t.hasLogin) "Yes" else "No",
                    if (t.active) "Yes" else "No"
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildCashBookCsv(
        entries: List<CashBookEntryRecord>,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("School,Date,Type,Category,Amount Rs,Payment Mode,Note,Status,Entered By")
        for (e in entries.sortedByDescending { it.dateIso }) {
            appendLine(
                listOf(
                    schoolNameByDocId[e.schoolId] ?: e.schoolId,
                    e.dateIso, e.entryType.wireValue, e.category,
                    e.amount.toString(), e.paymentMode.label, e.note,
                    e.status.wireValue, e.createdByName
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildCertificatesCsv(
        certs: List<SchoolCertificateRecord>,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("School,Certificate No,Type,Issue Date,Student Name,Admission No,Class,Status,Issued By")
        for (c in certs.sortedByDescending { it.issueDateIso }) {
            appendLine(
                listOf(
                    schoolNameByDocId[c.schoolId] ?: c.schoolId,
                    c.certificateNumber, c.certificateType.wireValue, c.issueDateIso,
                    c.studentName, c.studentAdmNo, "${c.className}-${c.section}",
                    c.status.wireValue, c.issuedByName
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }

    private fun buildSalaryCsv(
        records: List<SalaryMonthlyRecord>,
        schoolNameByDocId: Map<String, String>
    ): String = buildString {
        appendLine("School,Year-Month,Staff Name,Designation,Basic Monthly Rs,Present Days,Gross Earnings,Total Deductions,Advance Deducted,Net Salary Rs,Status,Paid Date")
        for (r in records.sortedWith(compareByDescending<SalaryMonthlyRecord> { it.yearMonth }.thenBy { it.staffName.lowercase(Locale.US) })) {
            appendLine(
                listOf(
                    schoolNameByDocId[r.schoolId] ?: r.schoolId,
                    r.yearMonth, r.staffName, r.designation,
                    r.basicSalaryRs.toString(),
                    r.presentDays.toString(),
                    r.grossEarningsRs.toString(),
                    r.totalDeductionsBeforeManualRs.toString(),
                    r.advanceDeductionRs.toString(),
                    r.netPayableRs.toString(),
                    r.status.wireValue,
                    r.paidDateIso
                ).joinToString(",") { csvEscape(it) }
            )
        }
    }
}

private fun csvEscape(raw: String): String {
    val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
    return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
}
