package com.example.domain

import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class MarksheetRegisterStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ISSUED("ISSUED", "Issued", "जारी"),
    CANCELLED("CANCELLED", "Cancelled", "रद्द");

    companion object {
        fun fromRaw(raw: String?): MarksheetRegisterStatus =
            if (raw.equals("CANCELLED", ignoreCase = true)) CANCELLED else ISSUED
    }
}

enum class MarksheetRegisterStatusFilter(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ALL("ALL", "All", "सभी"),
    ISSUED_ONLY("ISSUED_ONLY", "Issued", "जारी"),
    CANCELLED_ONLY("CANCELLED_ONLY", "Cancelled", "रद्द")
}

data class MarksheetSubjectSnapshot(
    val subjectName: String,
    val t1Ia: String = "",
    val t1Ut: String = "",
    val t1Hy: String = "",
    val t1Total: Double = 0.0,
    val t1Max: Int = 100,
    val t1Grade: String = "-",
    val t2Ia: String = "",
    val t2Ut: String = "",
    val t2Yearly: String = "",
    val t2Total: Double = 0.0,
    val t2Max: Int = 100,
    val t2Grade: String = "-",
    val grandTotal: Double = 0.0,
    val grandMax: Int = 200,
    val overallGrade: String = "-"
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "subjectName" to subjectName.trim().take(80),
        "t1Ia" to t1Ia.trim().take(12),
        "t1Ut" to t1Ut.trim().take(12),
        "t1Hy" to t1Hy.trim().take(12),
        "t1Total" to t1Total,
        "t1Max" to t1Max.toLong(),
        "t1Grade" to t1Grade.trim().take(8),
        "t2Ia" to t2Ia.trim().take(12),
        "t2Ut" to t2Ut.trim().take(12),
        "t2Yearly" to t2Yearly.trim().take(12),
        "t2Total" to t2Total,
        "t2Max" to t2Max.toLong(),
        "t2Grade" to t2Grade.trim().take(8),
        "grandTotal" to grandTotal,
        "grandMax" to grandMax.toLong(),
        "overallGrade" to overallGrade.trim().take(8)
    )

    companion object {
        fun fromMap(raw: Any?): MarksheetSubjectSnapshot? {
            val map = raw as? Map<*, *> ?: return null
            val sub = (map["subjectName"] as? String)?.trim().orEmpty()
            if (sub.isEmpty()) return null
            return MarksheetSubjectSnapshot(
                subjectName = sub,
                t1Ia = (map["t1Ia"] as? String).orEmpty(),
                t1Ut = (map["t1Ut"] as? String).orEmpty(),
                t1Hy = (map["t1Hy"] as? String).orEmpty(),
                t1Total = (map["t1Total"] as? Number)?.toDouble() ?: 0.0,
                t1Max = (map["t1Max"] as? Number)?.toInt() ?: 0,
                t1Grade = (map["t1Grade"] as? String).orEmpty().ifBlank { "-" },
                t2Ia = (map["t2Ia"] as? String).orEmpty(),
                t2Ut = (map["t2Ut"] as? String).orEmpty(),
                t2Yearly = (map["t2Yearly"] as? String).orEmpty(),
                t2Total = (map["t2Total"] as? Number)?.toDouble() ?: 0.0,
                t2Max = (map["t2Max"] as? Number)?.toInt() ?: 0,
                t2Grade = (map["t2Grade"] as? String).orEmpty().ifBlank { "-" },
                grandTotal = (map["grandTotal"] as? Number)?.toDouble() ?: 0.0,
                grandMax = (map["grandMax"] as? Number)?.toInt() ?: 0,
                overallGrade = (map["overallGrade"] as? String).orEmpty().ifBlank { "-" }
            )
        }
    }
}

data class MarksheetRegisterRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val studentId: String,
    val studentName: String,
    val studentAdmNo: String,
    val fatherName: String = "",
    val motherName: String = "",
    val className: String,
    val section: String,
    val rollNo: Int,
    val examsCovered: List<String>,
    val examScopeKey: String,
    val templateLabel: String,
    val subjectsSnapshot: List<MarksheetSubjectSnapshot>,
    val marksHash: String,
    val totalObtained: Double,
    val totalMax: Int,
    val percentage: Double,
    val grade: String,
    val resultStatus: String,
    val serial: String,
    val sequenceNo: Int,
    val status: MarksheetRegisterStatus = MarksheetRegisterStatus.ISSUED,
    val issuedAtMs: Long,
    val issuedByUid: String,
    val issuedByName: String,
    val cancelReason: String = "",
    val cancelledAtMs: Long = 0L,
    val cancelledByUid: String = "",
    val cancelledByName: String = "",
    val replacedBySerial: String = "",
    val replacesSerial: String = "",
    val reprintCount: Int = 0,
    val lastReprintedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    val isCancelled: Boolean get() = status == MarksheetRegisterStatus.CANCELLED
    val isIssued: Boolean get() = status == MarksheetRegisterStatus.ISSUED
    val isReplaced: Boolean get() = replacedBySerial.isNotBlank()

    fun resolvedReportType(): ReportType = when (examScopeKey.trim().uppercase(Locale.US)) {
        "UT1" -> ReportType.UT1
        "UT2" -> ReportType.UT2
        "HALF_YEARLY" -> ReportType.HALF_YEARLY
        else -> ReportType.ANNUAL
    }

    fun toCreateFirestoreMap(): Map<String, Any> = mapOf(
        "schoolId" to schoolId.trim().take(128),
        "session" to session.trim().take(30),
        "studentId" to studentId.trim().take(128),
        "studentName" to studentName.trim().take(120),
        "studentAdmNo" to studentAdmNo.trim().take(60),
        "fatherName" to fatherName.trim().take(120),
        "motherName" to motherName.trim().take(120),
        "className" to className.trim().take(40),
        "section" to section.trim().uppercase(Locale.US).ifBlank { "A" }.take(10),
        "rollNo" to rollNo.coerceAtLeast(1).toLong(),
        "examsCovered" to examsCovered.map { it.trim().take(32) }.filter { it.isNotEmpty() }.take(8),
        "examScopeKey" to examScopeKey.trim().take(32),
        "templateLabel" to templateLabel.trim().take(100),
        "subjectsSnapshot" to subjectsSnapshot.take(40).map { it.toFirestoreMap() },
        "marksHash" to marksHash.trim().take(128),
        "totalObtained" to totalObtained,
        "totalMax" to totalMax.coerceAtLeast(0).toLong(),
        "percentage" to percentage,
        "grade" to grade.trim().take(16).ifBlank { "-" },
        "resultStatus" to resultStatus.trim().take(24).ifBlank { "Pending" },
        "serial" to serial.trim().take(60),
        "sequenceNo" to sequenceNo.coerceAtLeast(1).toLong(),
        "status" to MarksheetRegisterStatus.ISSUED.wireValue,
        "issuedAtMs" to issuedAtMs,
        "issuedByUid" to issuedByUid.trim().take(128),
        "issuedByName" to issuedByName.trim().take(120),
        "cancelReason" to "",
        "cancelledAtMs" to 0L,
        "cancelledByUid" to "",
        "cancelledByName" to "",
        "replacedBySerial" to "",
        "replacesSerial" to replacesSerial.trim().take(60),
        "reprintCount" to 0L,
        "lastReprintedAtMs" to 0L
    )

    companion object {
        fun makeDocId(schoolId: String, session: String, serial: String): String =
            "ms_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}_${StableDocId.sanitizeSegment(serial)}"

        fun fromMap(
            docId: String,
            data: Map<String, Any>?,
            hasPendingWrites: Boolean = false
        ): MarksheetRegisterRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val serial = (data["serial"] as? String)?.trim().orEmpty()
            val studentName = (data["studentName"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || serial.isEmpty() || studentName.isEmpty()) return null

            val rawExams = (data["examsCovered"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
            val rawSubjects = (data["subjectsSnapshot"] as? List<*>)
                ?.mapNotNull { MarksheetSubjectSnapshot.fromMap(it) }
                ?: emptyList()

            return MarksheetRegisterRecord(
                id = docId,
                schoolId = schoolId,
                session = (data["session"] as? String)?.trim().orEmpty(),
                studentId = (data["studentId"] as? String)?.trim().orEmpty(),
                studentName = studentName,
                studentAdmNo = (data["studentAdmNo"] as? String)?.trim().orEmpty(),
                fatherName = (data["fatherName"] as? String)?.trim().orEmpty(),
                motherName = (data["motherName"] as? String)?.trim().orEmpty(),
                className = (data["className"] as? String)?.trim().orEmpty(),
                section = (data["section"] as? String)?.trim().orEmpty().ifBlank { "A" },
                rollNo = (data["rollNo"] as? Number)?.toInt() ?: 1,
                examsCovered = rawExams,
                examScopeKey = (data["examScopeKey"] as? String)?.trim().orEmpty().ifBlank { "ANNUAL" },
                templateLabel = (data["templateLabel"] as? String)?.trim().orEmpty(),
                subjectsSnapshot = rawSubjects,
                marksHash = (data["marksHash"] as? String)?.trim().orEmpty(),
                totalObtained = (data["totalObtained"] as? Number)?.toDouble() ?: 0.0,
                totalMax = (data["totalMax"] as? Number)?.toInt() ?: 0,
                percentage = (data["percentage"] as? Number)?.toDouble() ?: 0.0,
                grade = (data["grade"] as? String)?.trim().orEmpty().ifBlank { "-" },
                resultStatus = (data["resultStatus"] as? String)?.trim().orEmpty().ifBlank { "Pending" },
                serial = serial,
                sequenceNo = (data["sequenceNo"] as? Number)?.toInt() ?: 1,
                status = MarksheetRegisterStatus.fromRaw(data["status"] as? String),
                issuedAtMs = (data["issuedAtMs"] as? Number)?.toLong() ?: 0L,
                issuedByUid = (data["issuedByUid"] as? String).orEmpty(),
                issuedByName = (data["issuedByName"] as? String).orEmpty(),
                cancelReason = (data["cancelReason"] as? String).orEmpty(),
                cancelledAtMs = (data["cancelledAtMs"] as? Number)?.toLong() ?: 0L,
                cancelledByUid = (data["cancelledByUid"] as? String).orEmpty(),
                cancelledByName = (data["cancelledByName"] as? String).orEmpty(),
                replacedBySerial = (data["replacedBySerial"] as? String).orEmpty(),
                replacesSerial = (data["replacesSerial"] as? String).orEmpty(),
                reprintCount = (data["reprintCount"] as? Number)?.toInt() ?: 0,
                lastReprintedAtMs = (data["lastReprintedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class MarksheetRegisterSummary(
    val totalCount: Int,
    val issuedCount: Int,
    val cancelledCount: Int,
    val reissuedCount: Int,
    val driftedCount: Int
)

/**
 * Thread-safe atomic serial allocator per (schoolId, session) for tests and local sequence guarantees.
 * Cloud writes allocate sequences atomically inside a Firestore `runTransaction` on `marksheetCounters`.
 */
class AtomicMarksheetSerialAllocator(
    initialMaxByScope: Map<Pair<String, String>, Int> = emptyMap()
) {
    private val counters = ConcurrentHashMap<String, AtomicInteger>().apply {
        initialMaxByScope.forEach { (scope, seq) ->
            put("${scope.first}::${scope.second}", AtomicInteger(seq.coerceAtLeast(0)))
        }
    }

    fun seedAtLeast(schoolId: String, session: String, maxSeq: Int) {
        val key = "${schoolId.trim()}::${session.trim()}"
        val atomic = counters.computeIfAbsent(key) { AtomicInteger(0) }
        atomic.updateAndGet { current -> maxOf(current, maxSeq.coerceAtLeast(0)) }
    }

    fun allocateNext(schoolId: String, session: String): Pair<Int, String> {
        val cleanSchool = schoolId.trim()
        val cleanSession = session.trim().ifBlank { "2026-2027" }
        val key = "$cleanSchool::$cleanSession"
        val atomic = counters.computeIfAbsent(key) { AtomicInteger(0) }
        val nextSeq = atomic.incrementAndGet()
        return nextSeq to MarksheetRegisterEngine.formatSerial(cleanSession, nextSeq)
    }
}

sealed class MarksheetTransitionResult {
    data class Success(val record: MarksheetRegisterRecord) : MarksheetTransitionResult()
    data class Error(val messageEn: String, val messageHi: String) : MarksheetTransitionResult()
}

object MarksheetRegisterAccessEvaluator {
    fun canViewRegister(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isActive(member) && OrgAccessEvaluator.isOwner(member)

    fun canIssueOrManage(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isActive(member) && OrgAccessEvaluator.isOwner(member)
}

object MarksheetRegisterEngine {

    const val REGISTER_PAGE_SIZE = 50

    fun counterDocId(schoolId: String, session: String): String =
        "msc_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}"

    fun formatSerial(session: String, sequenceNo: Int): String {
        val cleanSession = session.trim().ifBlank { "2026-2027" }
        val padded = sequenceNo.coerceAtLeast(1).toString().padStart(4, '0')
        return "MS-$cleanSession-$padded"
    }

    fun examsCoveredForReportType(reportType: ReportType): List<String> = when (reportType) {
        ReportType.UT1 -> listOf("UT1")
        ReportType.UT2 -> listOf("UT2")
        ReportType.HALF_YEARLY -> listOf("UT1", "HALF_YEARLY")
        ReportType.ANNUAL -> listOf("UT1", "HALF_YEARLY", "UT2", "ANNUAL")
    }

    fun relevantComponentKeysForScope(examScopeKey: String): List<MarkComponent> =
        when (examScopeKey.trim().uppercase(Locale.US)) {
            "UT1" -> listOf(MarkComponent.T1_UT)
            "UT2" -> listOf(MarkComponent.T2_UT)
            "HALF_YEARLY" -> MarkComponent.term1Components()
            else -> MarkComponent.entries.toList()
        }

    fun templateLabelForReportType(reportType: ReportType): String = when (reportType) {
        ReportType.UT1 -> "UT-1 Marksheet Slip"
        ReportType.UT2 -> "UT-2 Marksheet Slip"
        ReportType.HALF_YEARLY -> "Half-Yearly Marksheet (Term I)"
        ReportType.ANNUAL -> "Annual Report Card (Term I + II)"
    }

    /**
     * Deterministic SHA-256 hash over relevant subject mark cells so any subsequent mark edit
     * cleanly flags the issued marksheet with a drift warning badge without touching the snapshot.
     */
    fun computeMarksHash(
        subjects: List<String>,
        marksBySubjectAndKey: Map<Pair<String, String>, String>,
        reportType: ReportType
    ): String {
        val canonicalKeys = relevantComponentKeysForScope(reportType.name)
        val payload = buildString {
            append(reportType.name)
            append('|')
            subjects.map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { subject ->
                    append(subject.uppercase(Locale.US))
                    append(':')
                    canonicalKeys.forEach { comp ->
                        val rawVal = marksBySubjectAndKey[subject to comp.key]?.trim().orEmpty()
                        val normalized = ReportCalculations.displayMarkValue(rawVal)
                        append(comp.key)
                        append('=')
                        append(normalized)
                        append(';')
                    }
                    append('|')
                }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hasMarksChangedSinceIssue(
        record: MarksheetRegisterRecord,
        liveSubjects: List<String>,
        liveMarksBySubjectAndKey: Map<Pair<String, String>, String>
    ): Boolean {
        if (record.marksHash.isBlank()) return false
        val orderedSubjects = liveSubjects.ifEmpty { record.subjectsSnapshot.map { it.subjectName } }
        val currentHash = computeMarksHash(
            subjects = orderedSubjects,
            marksBySubjectAndKey = liveMarksBySubjectAndKey,
            reportType = record.resolvedReportType()
        )
        return currentHash != record.marksHash
    }

    fun buildSubjectSnapshots(
        subjects: List<String>,
        marksBySubjectAndKey: Map<Pair<String, String>, String>,
        reportType: ReportType,
        passPercent: Int = 33
    ): List<MarksheetSubjectSnapshot> {
        val perf = ReportCalculations.calculateStudentPerformance(
            studentId = 0L,
            subjects = subjects,
            marksBySubjectAndKey = marksBySubjectAndKey,
            passPercent = passPercent
        )
        return when (reportType) {
            ReportType.UT1 -> {
                val single = ReportCalculations.calculateSingleExamReport(
                    examType = ExamType.UT1,
                    subjects = subjects,
                    marksBySubjectAndKey = marksBySubjectAndKey,
                    passPercent = passPercent
                )
                single.rows.map { row ->
                    MarksheetSubjectSnapshot(
                        subjectName = row.subjectName,
                        t1Ut = row.rawValue,
                        t1Total = row.obtained,
                        t1Max = row.maxMarks,
                        t1Grade = row.grade,
                        t2Total = 0.0,
                        t2Max = 0,
                        t2Grade = "-",
                        grandTotal = row.obtained,
                        grandMax = row.maxMarks,
                        overallGrade = row.grade
                    )
                }
            }
            ReportType.UT2 -> {
                val single = ReportCalculations.calculateSingleExamReport(
                    examType = ExamType.UT2,
                    subjects = subjects,
                    marksBySubjectAndKey = marksBySubjectAndKey,
                    passPercent = passPercent
                )
                single.rows.map { row ->
                    MarksheetSubjectSnapshot(
                        subjectName = row.subjectName,
                        t2Ut = row.rawValue,
                        t1Total = 0.0,
                        t1Max = 0,
                        t1Grade = "-",
                        t2Total = row.obtained,
                        t2Max = row.maxMarks,
                        t2Grade = row.grade,
                        grandTotal = row.obtained,
                        grandMax = row.maxMarks,
                        overallGrade = row.grade
                    )
                }
            }
            ReportType.HALF_YEARLY -> {
                perf.subjects.map { sub ->
                    MarksheetSubjectSnapshot(
                        subjectName = sub.subjectName,
                        t1Ia = sub.t1Components[MarkComponent.T1_IA].orEmpty(),
                        t1Ut = sub.t1Components[MarkComponent.T1_UT].orEmpty(),
                        t1Hy = sub.t1Components[MarkComponent.T1_EXAM].orEmpty(),
                        t1Total = sub.t1Total,
                        t1Max = sub.t1Max,
                        t1Grade = sub.t1Grade,
                        t2Total = 0.0,
                        t2Max = 0,
                        t2Grade = "-",
                        grandTotal = sub.t1Total,
                        grandMax = sub.t1Max,
                        overallGrade = sub.t1Grade
                    )
                }
            }
            ReportType.ANNUAL -> {
                perf.subjects.map { sub ->
                    MarksheetSubjectSnapshot(
                        subjectName = sub.subjectName,
                        t1Ia = sub.t1Components[MarkComponent.T1_IA].orEmpty(),
                        t1Ut = sub.t1Components[MarkComponent.T1_UT].orEmpty(),
                        t1Hy = sub.t1Components[MarkComponent.T1_EXAM].orEmpty(),
                        t1Total = sub.t1Total,
                        t1Max = sub.t1Max,
                        t1Grade = sub.t1Grade,
                        t2Ia = sub.t2Components[MarkComponent.T2_IA].orEmpty(),
                        t2Ut = sub.t2Components[MarkComponent.T2_UT].orEmpty(),
                        t2Yearly = sub.t2Components[MarkComponent.T2_EXAM].orEmpty(),
                        t2Total = sub.t2Total,
                        t2Max = sub.t2Max,
                        t2Grade = sub.t2Grade,
                        grandTotal = sub.grandTotal,
                        grandMax = sub.grandMax,
                        overallGrade = sub.grandGrade
                    )
                }
            }
        }
    }

    fun createDraftRecord(
        schoolDocId: String,
        studentDocId: String,
        student: StudentEntity,
        subjects: List<String>,
        marksBySubjectAndKey: Map<Pair<String, String>, String>,
        reportType: ReportType,
        passPercent: Int,
        issuedByUid: String,
        issuedByName: String,
        issuedAtMs: Long = System.currentTimeMillis(),
        replacesSerial: String = "",
        serial: String = "",
        sequenceNo: Int = 1
    ): MarksheetRegisterRecord {
        val snapshots = buildSubjectSnapshots(subjects, marksBySubjectAndKey, reportType, passPercent)
        val totalObtained: Double
        val totalMax: Int
        val percentage: Double
        val grade: String
        val resultStatus: String

        when (reportType) {
            ReportType.UT1 -> {
                val r = ReportCalculations.calculateSingleExamReport(ExamType.UT1, subjects, marksBySubjectAndKey, passPercent)
                totalObtained = r.totalObtained
                totalMax = r.totalMax
                percentage = r.percentage
                grade = r.grade
                resultStatus = r.resultStatus.label
            }
            ReportType.UT2 -> {
                val r = ReportCalculations.calculateSingleExamReport(ExamType.UT2, subjects, marksBySubjectAndKey, passPercent)
                totalObtained = r.totalObtained
                totalMax = r.totalMax
                percentage = r.percentage
                grade = r.grade
                resultStatus = r.resultStatus.label
            }
            ReportType.HALF_YEARLY -> {
                val p = ReportCalculations.calculateStudentPerformance(student.id, subjects, marksBySubjectAndKey, passPercent)
                totalObtained = p.term1Total
                totalMax = p.term1Max
                percentage = p.term1Percentage
                grade = p.term1Grade
                resultStatus = p.term1Result.label
            }
            ReportType.ANNUAL -> {
                val p = ReportCalculations.calculateStudentPerformance(student.id, subjects, marksBySubjectAndKey, passPercent)
                totalObtained = p.overallTotal
                totalMax = p.overallMax
                percentage = p.overallPercentage
                grade = p.overallGrade
                resultStatus = p.overallResult.label
            }
        }

        val resolvedSerial = serial.ifBlank { formatSerial(student.session, sequenceNo) }
        val docId = if (serial.isBlank()) "" else MarksheetRegisterRecord.makeDocId(schoolDocId, student.session, resolvedSerial)
        return MarksheetRegisterRecord(
            id = docId,
            schoolId = schoolDocId,
            session = student.session,
            studentId = studentDocId,
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            motherName = student.motherName,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            examsCovered = examsCoveredForReportType(reportType),
            examScopeKey = reportType.name,
            templateLabel = templateLabelForReportType(reportType),
            subjectsSnapshot = snapshots,
            marksHash = computeMarksHash(subjects, marksBySubjectAndKey, reportType),
            totalObtained = totalObtained,
            totalMax = totalMax,
            percentage = percentage,
            grade = grade,
            resultStatus = resultStatus,
            serial = resolvedSerial,
            sequenceNo = sequenceNo.coerceAtLeast(1),
            status = MarksheetRegisterStatus.ISSUED,
            issuedAtMs = issuedAtMs,
            issuedByUid = issuedByUid,
            issuedByName = issuedByName,
            replacesSerial = replacesSerial
        )
    }

    fun applyCancel(
        record: MarksheetRegisterRecord,
        reason: String,
        cancelledByUid: String,
        cancelledByName: String,
        cancelledAtMs: Long = System.currentTimeMillis()
    ): MarksheetTransitionResult {
        val cleanReason = reason.trim()
        if (record.isCancelled) {
            return MarksheetTransitionResult.Error(
                messageEn = "This marksheet is already cancelled.",
                messageHi = "यह मार्कशीट पहले ही रद्द हो चुकी है।"
            )
        }
        if (cleanReason.isEmpty()) {
            return MarksheetTransitionResult.Error(
                messageEn = "Please enter a cancel reason.",
                messageHi = "कृपया रद्द करने का कारण लिखें।"
            )
        }
        return MarksheetTransitionResult.Success(
            record.copy(
                status = MarksheetRegisterStatus.CANCELLED,
                cancelReason = cleanReason,
                cancelledAtMs = cancelledAtMs,
                cancelledByUid = cancelledByUid,
                cancelledByName = cancelledByName
            )
        )
    }

    fun validateReissueTarget(record: MarksheetRegisterRecord): Pair<String, String>? {
        if (record.replacedBySerial.isNotBlank()) {
            return "Already replaced by ${record.replacedBySerial}." to "पहले ही ${record.replacedBySerial} से बदली जा चुकी है।"
        }
        return null
    }

    fun applyReprint(
        record: MarksheetRegisterRecord,
        reprintedAtMs: Long = System.currentTimeMillis()
    ): MarksheetRegisterRecord = record.copy(
        reprintCount = record.reprintCount + 1,
        lastReprintedAtMs = reprintedAtMs
    )

    fun filterRecords(
        records: List<MarksheetRegisterRecord>,
        schoolIdFilter: String = "",
        sessionFilter: String = "",
        classNameFilter: String = "",
        sectionFilter: String = "",
        examScopeFilter: String = "",
        statusFilter: MarksheetRegisterStatusFilter = MarksheetRegisterStatusFilter.ALL,
        driftedOnly: Boolean = false,
        driftedIds: Set<String> = emptySet(),
        query: String = "",
        studentIdFilter: String = ""
    ): List<MarksheetRegisterRecord> {
        val q = query.trim().lowercase(Locale.US)
        return records
            .asSequence()
            .filter { schoolIdFilter.isBlank() || it.schoolId == schoolIdFilter }
            .filter { sessionFilter.isBlank() || it.session.equals(sessionFilter, ignoreCase = true) }
            .filter { classNameFilter.isBlank() || it.className.equals(classNameFilter, ignoreCase = true) }
            .filter { sectionFilter.isBlank() || it.section.equals(sectionFilter, ignoreCase = true) }
            .filter { examScopeFilter.isBlank() || it.examScopeKey.equals(examScopeFilter, ignoreCase = true) }
            .filter { studentIdFilter.isBlank() || it.studentId == studentIdFilter }
            .filter {
                when (statusFilter) {
                    MarksheetRegisterStatusFilter.ALL -> true
                    MarksheetRegisterStatusFilter.ISSUED_ONLY -> it.isIssued
                    MarksheetRegisterStatusFilter.CANCELLED_ONLY -> it.isCancelled
                }
            }
            .filter { !driftedOnly || it.id in driftedIds }
            .filter { rec ->
                if (q.isEmpty()) true
                else {
                    rec.studentName.lowercase(Locale.US).contains(q) ||
                        rec.studentAdmNo.lowercase(Locale.US).contains(q) ||
                        rec.serial.lowercase(Locale.US).contains(q) ||
                        rec.className.lowercase(Locale.US).contains(q)
                }
            }
            .sortedByDescending { it.issuedAtMs }
            .toList()
    }

    fun computeSummary(
        records: List<MarksheetRegisterRecord>,
        driftedIds: Set<String> = emptySet()
    ): MarksheetRegisterSummary {
        return MarksheetRegisterSummary(
            totalCount = records.size,
            issuedCount = records.count { it.isIssued },
            cancelledCount = records.count { it.isCancelled },
            reissuedCount = records.count { it.replacesSerial.isNotBlank() },
            driftedCount = records.count { it.isIssued && it.id in driftedIds }
        )
    }

    fun buildRegisterCsv(
        records: List<MarksheetRegisterRecord>,
        schoolNameById: Map<String, String> = emptyMap(),
        driftedIds: Set<String> = emptySet()
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Serial,Session,School,Student Name,Adm No,Class,Section,Roll No,Exam Scope,Exams Covered,Total Obtained,Total Max,Percentage,Grade,Result,Status,Issued By,Issued At Ms,Cancel Reason,Cancelled At Ms,Replaces Serial,Replaced By Serial,Reprint Count,Marks Changed After Issue"
        )
        records.forEach { r ->
            val schoolName = schoolNameById[r.schoolId] ?: r.schoolId
            val cols = listOf(
                r.serial,
                r.session,
                schoolName,
                r.studentName,
                r.studentAdmNo,
                r.className,
                r.section,
                r.rollNo.toString(),
                r.examScopeKey,
                r.examsCovered.joinToString("+"),
                ReportCalculations.formatNumber(r.totalObtained),
                r.totalMax.toString(),
                ReportCalculations.formatPercent(r.percentage),
                r.grade,
                r.resultStatus,
                r.status.wireValue,
                r.issuedByName,
                r.issuedAtMs.toString(),
                r.cancelReason,
                r.cancelledAtMs.toString(),
                r.replacesSerial,
                r.replacedBySerial,
                r.reprintCount.toString(),
                if (r.id in driftedIds) "YES" else "NO"
            )
            sb.appendLine(cols.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    private fun escapeCsv(raw: String): String {
        val clean = raw.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains(" ")) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
