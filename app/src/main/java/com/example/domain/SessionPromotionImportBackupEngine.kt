package com.example.domain

import com.example.data.ClassGroupEntity
import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.cloud.StableDocId
import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * NEW SESSION & PROMOTION, BULK STUDENT IMPORT (CSV & XLSX), BACKUP ZIP EXPORT
 * Pure Kotlin domain models and engines (zero Firebase/Android UI coupling so all rules,
 * calculations, promotion batches, XLSX/CSV parsing, and ZIP backups are fast-tested with JUnit).
 *
 * CRITICAL INVARIANTS:
 * - Reuses [ReportCalculations.calculateStudentPerformance] directly for promotion decisions
 *   (exact 33% per-subject rule; never duplicates or alters grading logic).
 * - Reuses [FeeCollectionEngine.computeStudentFeeAccount] directly for unpaid dues carry-forward.
 * - Reuses [PhoneNormalizer.normalizeIndianMobile] for +91 mobile normalisation.
 * - Never modifies past-session student, mark, attendance, or receipt records.
 * - Bulk Import and Backup Export are Owner ONLY; Salary CSV inside backup is Owner ONLY;
 *   7-day Undo of session start is Owner ONLY.
 */

// ============================================================================
// PART A: ACCESS EVALUATOR (Session, Import & Backup RBAC)
// ============================================================================

object SessionBackupAccessEvaluator {

    fun canViewSessionPromotion(member: MemberAccessProfile?, schoolDocId: String? = null): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!schoolDocId.isNullOrBlank() && !OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) return false
        return OrgAccessEvaluator.canViewModule(member, AppModule.SESSION_PROMOTION)
    }

    fun canEditSessionPromotion(member: MemberAccessProfile?, schoolDocId: String? = null): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!schoolDocId.isNullOrBlank() && !OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) return false
        return OrgAccessEvaluator.canEditModule(member, AppModule.SESSION_PROMOTION)
    }

    /** Bulk Student Import is restricted strictly to the Organisation Owner. */
    fun canUseBulkStudentImport(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isOwner(member)

    /** Backup & Export ZIP is restricted strictly to the Organisation Owner. */
    fun canUseBackupExport(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isOwner(member)

    /** Staff Salary CSV in backup ZIP is restricted strictly to the Organisation Owner. */
    fun canIncludeSalaryInBackup(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isOwner(member)

    /** 7-day Undo of a session start is restricted strictly to the Organisation Owner. */
    fun canUndoSessionStart(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isOwner(member)
}

// ============================================================================
// PART B: SESSION, CLASS ORDER & PROMOTION MODELS
// ============================================================================

data class SessionDateRange(
    val sessionName: String,
    val startDateIso: String,
    val endDateIso: String
)

data class SessionCopyOptions(
    val copyClassAndSections: Boolean = true,
    val copySubjectsPerClass: Boolean = true,
    val copyFeeStructure: Boolean = true,
    val copyPeriodAndTimetableSettings: Boolean = true,
    val copySchoolCalendar: Boolean = true,
    val copyTransportRoutes: Boolean = true,
    val copyStaffList: Boolean = true,
    val copyConcessionsAndInstallments: Boolean = true
) {
    fun toMap(): Map<String, Any> = mapOf(
        "copyClassAndSections" to copyClassAndSections,
        "copySubjectsPerClass" to copySubjectsPerClass,
        "copyFeeStructure" to copyFeeStructure,
        "copyPeriodAndTimetableSettings" to copyPeriodAndTimetableSettings,
        "copySchoolCalendar" to copySchoolCalendar,
        "copyTransportRoutes" to copyTransportRoutes,
        "copyStaffList" to copyStaffList,
        "copyConcessionsAndInstallments" to copyConcessionsAndInstallments
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): SessionCopyOptions {
            if (raw == null) return SessionCopyOptions()
            return SessionCopyOptions(
                copyClassAndSections = (raw["copyClassAndSections"] as? Boolean) ?: true,
                copySubjectsPerClass = (raw["copySubjectsPerClass"] as? Boolean) ?: true,
                copyFeeStructure = (raw["copyFeeStructure"] as? Boolean) ?: true,
                copyPeriodAndTimetableSettings = (raw["copyPeriodAndTimetableSettings"] as? Boolean) ?: true,
                copySchoolCalendar = (raw["copySchoolCalendar"] as? Boolean) ?: true,
                copyTransportRoutes = (raw["copyTransportRoutes"] as? Boolean) ?: true,
                copyStaffList = (raw["copyStaffList"] as? Boolean) ?: true,
                copyConcessionsAndInstallments = (raw["copyConcessionsAndInstallments"] as? Boolean) ?: true
            )
        }
    }
}

data class SchoolClassOrderConfig(
    val schoolId: String,
    val orderedClassNames: List<String>,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long, updatedAtValue: Any): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "orderedClassNames" to orderedClassNames.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct().take(40),
        "updatedByUid" to actorUid,
        "updatedByName" to actorName.trim().take(120),
        "clientEditedAtMs" to nowMs.coerceAtLeast(0L),
        "updatedAt" to updatedAtValue
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): SchoolClassOrderConfig? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty().ifBlank { docId }
            val names = (data["orderedClassNames"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                .orEmpty()
            if (schoolId.isEmpty() || names.isEmpty()) return null
            return SchoolClassOrderConfig(
                schoolId = schoolId,
                orderedClassNames = names,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

enum class SessionTransitionStatus(val wireValue: String, val labelEn: String, val labelHi: String) {
    IN_PROGRESS("IN_PROGRESS", "In Progress (Resumable)", "प्रगति में (फिर से शुरू करें)"),
    COMPLETED("COMPLETED", "Completed", "पूर्ण"),
    ROLLED_BACK("ROLLED_BACK", "Rolled Back", "रोलबैक किया गया"),
    UNDONE("UNDONE", "Undone", "वापस लिया गया");

    companion object {
        fun fromRaw(raw: String?): SessionTransitionStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: COMPLETED
    }
}

data class SessionTransitionRecord(
    val id: String,
    val schoolId: String,
    val fromSession: String,
    val toSession: String,
    val startDateIso: String,
    val endDateIso: String,
    val status: SessionTransitionStatus,
    val copyOptions: SessionCopyOptions,
    val totalStudentsEvaluated: Int = 0,
    val promotedCount: Int = 0,
    val gracePromotedCount: Int = 0,
    val detainedCount: Int = 0,
    val leftCount: Int = 0,
    val passedOutCount: Int = 0,
    val totalDuesCarriedForwardRs: Int = 0,
    val totalBatches: Int = 0,
    val completedBatches: Int = 0,
    val createdStudentDocIds: List<String> = emptyList(),
    val createdFeeOverrideDocIds: List<String> = emptyList(),
    val createdPromotionRecordIds: List<String> = emptyList(),
    val createdFeeStructureDocId: String = "",
    val createdCalendarDocId: String = "",
    val previousCurrentSession: String = "",
    val previousSessionsCsv: String = "",
    val appliedByUid: String = "",
    val appliedByName: String = "",
    val appliedAtMs: Long = 0L,
    val undoExpiresAtMs: Long = 0L,
    val undoneByUid: String = "",
    val undoneByName: String = "",
    val undoneAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(updatedAtValue: Any): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "fromSession" to fromSession.trim().take(30),
        "toSession" to toSession.trim().take(30),
        "startDateIso" to startDateIso.trim().take(16),
        "endDateIso" to endDateIso.trim().take(16),
        "status" to status.wireValue,
        "copyOptions" to copyOptions.toMap(),
        "totalStudentsEvaluated" to totalStudentsEvaluated.coerceAtLeast(0).toLong(),
        "promotedCount" to promotedCount.coerceAtLeast(0).toLong(),
        "gracePromotedCount" to gracePromotedCount.coerceAtLeast(0).toLong(),
        "detainedCount" to detainedCount.coerceAtLeast(0).toLong(),
        "leftCount" to leftCount.coerceAtLeast(0).toLong(),
        "passedOutCount" to passedOutCount.coerceAtLeast(0).toLong(),
        "totalDuesCarriedForwardRs" to totalDuesCarriedForwardRs.coerceAtLeast(0).toLong(),
        "totalBatches" to totalBatches.coerceAtLeast(0).toLong(),
        "completedBatches" to completedBatches.coerceAtLeast(0).toLong(),
        "createdStudentDocIds" to createdStudentDocIds.distinct().take(3000),
        "createdFeeOverrideDocIds" to createdFeeOverrideDocIds.distinct().take(3000),
        "createdPromotionRecordIds" to createdPromotionRecordIds.distinct().take(3000),
        "createdFeeStructureDocId" to createdFeeStructureDocId.trim().take(128),
        "createdCalendarDocId" to createdCalendarDocId.trim().take(128),
        "previousCurrentSession" to previousCurrentSession.trim().take(30),
        "previousSessionsCsv" to previousSessionsCsv.trim().take(500),
        "appliedByUid" to appliedByUid.trim().take(128),
        "appliedByName" to appliedByName.trim().take(120),
        "appliedAtMs" to appliedAtMs.coerceAtLeast(0L),
        "undoExpiresAtMs" to undoExpiresAtMs.coerceAtLeast(0L),
        "undoneByUid" to undoneByUid.trim().take(128),
        "undoneByName" to undoneByName.trim().take(120),
        "undoneAtMs" to undoneAtMs.coerceAtLeast(0L),
        "updatedAt" to updatedAtValue
    )

    companion object {
        fun makeDocId(schoolId: String, fromSession: String, toSession: String): String =
            "strans_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(fromSession)}_${StableDocId.sanitizeSegment(toSession)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): SessionTransitionRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val fromSession = (data["fromSession"] as? String)?.trim().orEmpty()
            val toSession = (data["toSession"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || fromSession.isEmpty() || toSession.isEmpty()) return null
            return SessionTransitionRecord(
                id = docId,
                schoolId = schoolId,
                fromSession = fromSession,
                toSession = toSession,
                startDateIso = (data["startDateIso"] as? String).orEmpty(),
                endDateIso = (data["endDateIso"] as? String).orEmpty(),
                status = SessionTransitionStatus.fromRaw(data["status"] as? String),
                copyOptions = SessionCopyOptions.fromMap(data["copyOptions"] as? Map<*, *>),
                totalStudentsEvaluated = (data["totalStudentsEvaluated"] as? Number)?.toInt() ?: 0,
                promotedCount = (data["promotedCount"] as? Number)?.toInt() ?: 0,
                gracePromotedCount = (data["gracePromotedCount"] as? Number)?.toInt() ?: 0,
                detainedCount = (data["detainedCount"] as? Number)?.toInt() ?: 0,
                leftCount = (data["leftCount"] as? Number)?.toInt() ?: 0,
                passedOutCount = (data["passedOutCount"] as? Number)?.toInt() ?: 0,
                totalDuesCarriedForwardRs = (data["totalDuesCarriedForwardRs"] as? Number)?.toInt() ?: 0,
                totalBatches = (data["totalBatches"] as? Number)?.toInt() ?: 0,
                completedBatches = (data["completedBatches"] as? Number)?.toInt() ?: 0,
                createdStudentDocIds = (data["createdStudentDocIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                createdFeeOverrideDocIds = (data["createdFeeOverrideDocIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                createdPromotionRecordIds = (data["createdPromotionRecordIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                createdFeeStructureDocId = (data["createdFeeStructureDocId"] as? String).orEmpty(),
                createdCalendarDocId = (data["createdCalendarDocId"] as? String).orEmpty(),
                previousCurrentSession = (data["previousCurrentSession"] as? String).orEmpty(),
                previousSessionsCsv = (data["previousSessionsCsv"] as? String).orEmpty(),
                appliedByUid = (data["appliedByUid"] as? String).orEmpty(),
                appliedByName = (data["appliedByName"] as? String).orEmpty(),
                appliedAtMs = (data["appliedAtMs"] as? Number)?.toLong() ?: 0L,
                undoExpiresAtMs = (data["undoExpiresAtMs"] as? Number)?.toLong() ?: 0L,
                undoneByUid = (data["undoneByUid"] as? String).orEmpty(),
                undoneByName = (data["undoneByName"] as? String).orEmpty(),
                undoneAtMs = (data["undoneAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

enum class PromotionDecision(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val createsNewSessionStudent: Boolean
) {
    PROMOTED("PROMOTED", "Promoted", "प्रमोटेड (अगली कक्षा)", true),
    PROMOTED_BY_GRACE("PROMOTED_BY_GRACE", "Promoted by Grace", "ग्रेस से प्रमोट", true),
    DETAINED("DETAINED", "Detained (Same Class)", "उसी कक्षा में रोका", true),
    LEFT("LEFT", "Left School", "विद्यालय छोड़ा", false),
    PASSED_OUT("PASSED_OUT", "Passed Out / Alumni", "उत्तीर्ण / पूर्व छात्र", false),
    NEEDS_REVIEW("NEEDS_REVIEW", "Needs Review", "जाँच आवश्यक", false);

    val isFinalDecision: Boolean
        get() = this != NEEDS_REVIEW

    companion object {
        fun fromRaw(raw: String?): PromotionDecision =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NEEDS_REVIEW
    }
}

enum class RollAssignmentMode(val labelEn: String, val labelHi: String) {
    KEEP_PREVIOUS_ROLL("By Previous Roll No.", "पिछले रोल नं. के अनुसार"),
    ALPHABETICAL_BY_NAME("Alphabetical (A–Z)", "नाम के अनुसार (A–Z)")
}

data class StudentPromotionDraft(
    val schoolDocId: String,
    val oldStudentDocId: String,
    val student: StudentEntity,
    val annualPercent: Double,
    val annualResultStatus: ResultStatus,
    val hasAnyAnnualMarks: Boolean,
    val proposedDecision: PromotionDecision,
    val decision: PromotionDecision,
    val toClassName: String,
    val toSection: String,
    val toRollNo: Int,
    val manualRollOverride: Boolean = false,
    val graceRemark: String = "",
    val graceApprovedByUid: String = "",
    val graceApprovedByName: String = "",
    val carriedForwardDueRs: Int = 0
)

data class PromotionRecord(
    val id: String,
    val schoolId: String,
    val transitionId: String,
    val fromSession: String,
    val toSession: String,
    val oldStudentDocId: String,
    val newStudentDocId: String,
    val admNo: String,
    val studentName: String,
    val fatherName: String,
    val mobile: String,
    val fromClassName: String,
    val fromSection: String,
    val fromRollNo: Int,
    val toClassName: String,
    val toSection: String,
    val toRollNo: Int,
    val annualPercent: Double,
    val annualResultStatus: ResultStatus,
    val decision: PromotionDecision,
    val isAlumni: Boolean,
    val graceRemark: String = "",
    val graceApprovedByUid: String = "",
    val graceApprovedByName: String = "",
    val carriedForwardDueRs: Int = 0,
    val confirmedByUid: String = "",
    val confirmedByName: String = "",
    val confirmedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(updatedAtValue: Any): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "transitionId" to transitionId,
        "fromSession" to fromSession.trim().take(30),
        "toSession" to toSession.trim().take(30),
        "oldStudentDocId" to oldStudentDocId,
        "newStudentDocId" to newStudentDocId.trim().take(128),
        "admNo" to admNo.trim().take(60),
        "studentName" to studentName.trim().take(120),
        "fatherName" to fatherName.trim().take(120),
        "mobile" to mobile.trim().take(40),
        "fromClassName" to fromClassName.trim().take(40),
        "fromSection" to fromSection.trim().ifBlank { "A" }.take(10),
        "fromRollNo" to fromRollNo.coerceIn(1, 9999).toLong(),
        "toClassName" to toClassName.trim().take(40),
        "toSection" to toSection.trim().take(10),
        "toRollNo" to toRollNo.coerceIn(0, 9999).toLong(),
        "annualPercent" to annualPercent.coerceIn(0.0, 100.0),
        "annualResultStatus" to annualResultStatus.name,
        "decision" to decision.wireValue,
        "isAlumni" to isAlumni,
        "graceRemark" to graceRemark.trim().take(300),
        "graceApprovedByUid" to graceApprovedByUid.trim().take(128),
        "graceApprovedByName" to graceApprovedByName.trim().take(120),
        "carriedForwardDueRs" to carriedForwardDueRs.coerceAtLeast(0).toLong(),
        "confirmedByUid" to confirmedByUid,
        "confirmedByName" to confirmedByName.trim().ifBlank { "Staff" }.take(120),
        "confirmedAtMs" to confirmedAtMs.coerceAtLeast(0L),
        "updatedAt" to updatedAtValue
    )

    companion object {
        fun makeDocId(schoolId: String, fromSession: String, toSession: String, oldStudentDocId: String): String =
            "prom_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(fromSession)}_${StableDocId.sanitizeSegment(toSession)}_${StableDocId.sanitizeSegment(oldStudentDocId)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): PromotionRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val studentName = (data["studentName"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || studentName.isEmpty()) return null
            val rawResult = (data["annualResultStatus"] as? String).orEmpty()
            val resultStatus = ResultStatus.entries.firstOrNull { it.name.equals(rawResult, ignoreCase = true) }
                ?: ResultStatus.PENDING
            return PromotionRecord(
                id = docId,
                schoolId = schoolId,
                transitionId = (data["transitionId"] as? String).orEmpty(),
                fromSession = (data["fromSession"] as? String).orEmpty(),
                toSession = (data["toSession"] as? String).orEmpty(),
                oldStudentDocId = (data["oldStudentDocId"] as? String).orEmpty(),
                newStudentDocId = (data["newStudentDocId"] as? String).orEmpty(),
                admNo = (data["admNo"] as? String).orEmpty(),
                studentName = studentName,
                fatherName = (data["fatherName"] as? String).orEmpty(),
                mobile = (data["mobile"] as? String).orEmpty(),
                fromClassName = (data["fromClassName"] as? String).orEmpty(),
                fromSection = (data["fromSection"] as? String).orEmpty().ifBlank { "A" },
                fromRollNo = (data["fromRollNo"] as? Number)?.toInt() ?: 1,
                toClassName = (data["toClassName"] as? String).orEmpty(),
                toSection = (data["toSection"] as? String).orEmpty(),
                toRollNo = (data["toRollNo"] as? Number)?.toInt() ?: 0,
                annualPercent = (data["annualPercent"] as? Number)?.toDouble() ?: 0.0,
                annualResultStatus = resultStatus,
                decision = PromotionDecision.fromRaw(data["decision"] as? String),
                isAlumni = (data["isAlumni"] as? Boolean) ?: false,
                graceRemark = (data["graceRemark"] as? String).orEmpty(),
                graceApprovedByUid = (data["graceApprovedByUid"] as? String).orEmpty(),
                graceApprovedByName = (data["graceApprovedByName"] as? String).orEmpty(),
                carriedForwardDueRs = (data["carriedForwardDueRs"] as? Number)?.toInt() ?: 0,
                confirmedByUid = (data["confirmedByUid"] as? String).orEmpty(),
                confirmedByName = (data["confirmedByName"] as? String).orEmpty(),
                confirmedAtMs = (data["confirmedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class StudentSessionHistoryEntry(
    val session: String,
    val className: String,
    val section: String,
    val rollNo: Int,
    val statusLabel: String,
    val decision: PromotionDecision? = null,
    val graceRemark: String = "",
    val carriedForwardDueRs: Int = 0
)

data class NewSessionDataGuardSummary(
    val marksEnteredCount: Int = 0,
    val attendanceSheetsCount: Int = 0,
    val feeReceiptsCount: Int = 0,
    val manuallyAddedStudentsCount: Int = 0,
    val certificatesCount: Int = 0
) {
    val hasAnyNewData: Boolean
        get() = marksEnteredCount > 0 || attendanceSheetsCount > 0 || feeReceiptsCount > 0 ||
            manuallyAddedStudentsCount > 0 || certificatesCount > 0

    fun warningItemsEn(): List<String> = buildList {
        if (marksEnteredCount > 0) add("$marksEnteredCount mark entries")
        if (attendanceSheetsCount > 0) add("$attendanceSheetsCount attendance sheets")
        if (feeReceiptsCount > 0) add("$feeReceiptsCount fee receipts")
        if (manuallyAddedStudentsCount > 0) add("$manuallyAddedStudentsCount newly added students")
        if (certificatesCount > 0) add("$certificatesCount certificates")
    }
}

data class UndoEligibilityResult(
    val allowed: Boolean,
    val reasonEn: String,
    val reasonHi: String,
    val daysRemaining: Int = 0,
    val requiresNewDataWarning: Boolean = false,
    val guardSummary: NewSessionDataGuardSummary = NewSessionDataGuardSummary()
)

data class NewSessionStudentPlan(
    val newStudentDocId: String,
    val oldStudentDocId: String,
    val student: StudentEntity,
    val carriedForwardOverride: StudentFeeOverride?,
    val promotionRecord: PromotionRecord
)

data class PromotionBatchChunk(
    val batchIndex: Int,
    val items: List<NewSessionStudentPlan>,
    val nonMovedPromotionRecords: List<PromotionRecord>
)

data class PromotionBatchPlan(
    val transitionId: String,
    val schoolId: String,
    val fromSession: String,
    val toSession: String,
    val chunks: List<PromotionBatchChunk>,
    val totalStudentsEvaluated: Int,
    val promotedCount: Int,
    val gracePromotedCount: Int,
    val detainedCount: Int,
    val leftCount: Int,
    val passedOutCount: Int,
    val totalDuesCarriedForwardRs: Int,
    val createdStudentDocIds: List<String>,
    val createdFeeOverrideDocIds: List<String>,
    val createdPromotionRecordIds: List<String>
)

data class BulkPromotePassedResult(
    val updatedDrafts: List<StudentPromotionDraft>,
    val promotedCount: Int,
    val passedOutCount: Int,
    val exceptions: List<StudentPromotionDraft>
)

// ============================================================================
// PART C: SESSION TRANSITION & PROMOTION ENGINES
// ============================================================================

object SessionTransitionEngine {

    const val UNDO_WINDOW_MS: Long = 7L * 24L * 60L * 60L * 1000L

    val DEFAULT_CLASS_ORDER: List<String> = listOf(
        "Nursery", "LKG", "UKG",
        "1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th"
    )

    private val SESSION_REGEX = Regex("^(\\d{4})-(\\d{4})$")

    fun suggestNextSession(fromSession: String): SessionDateRange {
        val m = SESSION_REGEX.matchEntire(fromSession.trim())
        val nextStartYear = if (m != null) {
            (m.groupValues[2].toIntOrNull() ?: 2027)
        } else {
            val cal = Calendar.getInstance(LeaveSubDateUtils.IST_TIME_ZONE)
            val y = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            if (month >= 4) y + 1 else y
        }
        val nextEndYear = nextStartYear + 1
        return SessionDateRange(
            sessionName = "$nextStartYear-$nextEndYear",
            startDateIso = "$nextStartYear-04-01",
            endDateIso = "$nextEndYear-03-31"
        )
    }

    fun validateSessionNameAndDates(
        fromSession: String,
        toSession: String,
        startDateIso: String,
        endDateIso: String
    ): String? {
        val cleanFrom = fromSession.trim()
        val cleanTo = toSession.trim()
        if (cleanTo.isEmpty()) return "Please enter the new session name (for example 2027-2028)."
        val match = SESSION_REGEX.matchEntire(cleanTo)
            ?: return "Session name must be in YYYY-YYYY format (for example 2027-2028)."
        val y1 = match.groupValues[1].toIntOrNull() ?: 0
        val y2 = match.groupValues[2].toIntOrNull() ?: 0
        if (y2 != y1 + 1) return "Academic session must span consecutive years (e.g. $y1-${y1 + 1})."
        if (cleanTo.equals(cleanFrom, ignoreCase = true)) {
            return "New session must be different from the current session ($cleanFrom)."
        }
        if (!LeaveSubDateUtils.isValidIsoDate(startDateIso)) {
            return "Start date must be a valid YYYY-MM-DD date (e.g. $y1-04-01)."
        }
        if (!LeaveSubDateUtils.isValidIsoDate(endDateIso)) {
            return "End date must be a valid YYYY-MM-DD date (e.g. $y2-03-31)."
        }
        if (endDateIso < startDateIso) {
            return "End date cannot be earlier than start date."
        }
        return null
    }

    fun effectiveClassOrder(
        schoolClasses: List<SchoolClassEntity>,
        savedOrder: SchoolClassOrderConfig?
    ): List<String> {
        val base = savedOrder?.orderedClassNames?.filter { it.isNotBlank() }.orEmpty()
        val schoolNames = schoolClasses.sortedBy { it.sortOrder }.map { it.name.trim() }.filter { it.isNotEmpty() }
        val seed = when {
            base.isNotEmpty() -> base
            schoolNames.isNotEmpty() -> {
                // Sort school's existing classes using DEFAULT_CLASS_ORDER rank first, then original sortOrder
                val defaultRank = DEFAULT_CLASS_ORDER.mapIndexed { idx, name ->
                    name.lowercase(Locale.US) to idx
                }.toMap()
                schoolNames.sortedWith(
                    compareBy<String> { defaultRank[it.lowercase(Locale.US)] ?: Int.MAX_VALUE }
                        .thenBy { schoolNames.indexOf(it) }
                )
            }
            else -> DEFAULT_CLASS_ORDER
        }
        val result = seed.toMutableList()
        val seen = result.map { it.lowercase(Locale.US) }.toMutableSet()
        for (name in schoolNames) {
            if (seen.add(name.lowercase(Locale.US))) {
                result.add(name)
            }
        }
        return result
    }

    /** Returns the next class in order, or `null` if [currentClass] is the final class (Passed Out / Alumni). */
    fun nextClassInOrder(currentClass: String, classOrder: List<String>): String? {
        val idx = classOrder.indexOfFirst { it.equals(currentClass.trim(), ignoreCase = true) }
        if (idx < 0) return null
        return if (idx + 1 < classOrder.size) classOrder[idx + 1] else null
    }

    fun isFinalClass(currentClass: String, classOrder: List<String>): Boolean {
        val idx = classOrder.indexOfFirst { it.equals(currentClass.trim(), ignoreCase = true) }
        return idx >= 0 && idx == classOrder.lastIndex
    }

    fun copyFeeStructureForNewSession(
        oldStructure: FeeStructureConfig?,
        schoolId: String,
        toSession: String,
        classNames: List<String>
    ): FeeStructureConfig {
        val source = oldStructure ?: FeeStructureConfig.buildDefault(schoolId, toSession, classNames)
        return source.copy(
            id = FeeStructureConfig.makeDocId(schoolId, toSession),
            schoolId = schoolId,
            session = toSession,
            frozenPastCellAmountsByClass = emptyMap(),
            hasPendingWrites = false
        )
    }

    fun shiftIsoDateByYears(iso: String, yearsDelta: Int): String {
        if (!LeaveSubDateUtils.isValidIsoDate(iso)) return iso
        val parts = iso.split("-")
        val y = (parts[0].toIntOrNull() ?: return iso) + yearsDelta
        val m = parts[1].toIntOrNull() ?: return iso
        val d = parts[2].toIntOrNull() ?: return iso
        val cal = GregorianCalendar(LeaveSubDateUtils.IST_TIME_ZONE).apply {
            clear()
            set(y, (m - 1).coerceIn(0, 11), 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val safeDay = d.coerceIn(1, maxDay)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, safeDay)
    }

    fun copySchoolCalendarForNewSession(
        oldCalendar: SchoolCalendarConfig?,
        schoolId: String,
        toSession: String,
        startDateIso: String,
        endDateIso: String,
        editedHolidays: List<CalendarHoliday>? = null
    ): SchoolCalendarConfig {
        val defaults = SchoolCalendarEngine.defaultTermDatesForSession(toSession)
        val baseHolidays = editedHolidays ?: oldCalendar?.holidays?.map { h ->
            val newStart = shiftIsoDateByYears(h.startDate, 1)
            val newEnd = shiftIsoDateByYears(h.endDate, 1)
            h.copy(
                id = "hol_${newStart.replace("-", "_")}_${StableDocId.sanitizeSegment(h.name).take(16)}",
                startDate = newStart,
                endDate = if (newEnd >= newStart) newEnd else newStart
            )
        }.orEmpty()

        return SchoolCalendarConfig(
            id = SchoolCalendarConfig.makeDocId(schoolId, toSession),
            schoolId = schoolId,
            session = toSession,
            workingDays = oldCalendar?.workingDays ?: TeacherSetupValidator.DEFAULT_WORKING_DAYS,
            holidays = baseHolidays,
            halfWorkingDays = emptyList(),
            workingDayExceptions = emptyList(),
            term1StartDate = startDateIso.ifBlank { defaults.first.first },
            term1EndDate = defaults.first.second,
            term2StartDate = defaults.second.first,
            term2EndDate = endDateIso.ifBlank { defaults.second.second }
        )
    }

    fun evaluateUndoEligibility(
        transition: SessionTransitionRecord,
        nowMs: Long,
        isOwner: Boolean,
        guardSummary: NewSessionDataGuardSummary
    ): UndoEligibilityResult {
        if (!isOwner) {
            return UndoEligibilityResult(
                allowed = false,
                reasonEn = "Only the Organisation Owner can undo a session start.",
                reasonHi = "केवल संस्था के स्वामी (Owner) ही सत्र की शुरुआत वापस ले सकते हैं।",
                guardSummary = guardSummary
            )
        }
        if (transition.status != SessionTransitionStatus.COMPLETED) {
            return UndoEligibilityResult(
                allowed = false,
                reasonEn = "This session start cannot be undone (status: ${transition.status.labelEn}).",
                reasonHi = "यह सत्र प्रारंभ वापस नहीं लिया जा सकता (स्थिति: ${transition.status.labelHi})।",
                guardSummary = guardSummary
            )
        }
        val expiresAt = if (transition.undoExpiresAtMs > 0L) transition.undoExpiresAtMs else transition.appliedAtMs + UNDO_WINDOW_MS
        if (nowMs > expiresAt) {
            return UndoEligibilityResult(
                allowed = false,
                reasonEn = "The 7-day undo window has expired. Past sessions remain viewable anytime.",
                reasonHi = "7 दिन की वापस लेने की समय-सीमा समाप्त हो गई है। पुराने सत्र हमेशा देखे जा सकते हैं।",
                guardSummary = guardSummary
            )
        }
        val remainingMs = (expiresAt - nowMs).coerceAtLeast(0L)
        val daysLeft = ((remainingMs + 86_399_999L) / 86_400_000L).toInt().coerceIn(1, 7)
        val warn = guardSummary.hasAnyNewData
        return UndoEligibilityResult(
            allowed = true,
            reasonEn = if (warn) {
                "New data exists in ${transition.toSession} (${guardSummary.warningItemsEn().joinToString(", ")}). Undo will NOT delete that data unless you confirm."
            } else {
                "Safe to undo ($daysLeft day(s) remaining). Previous session ${transition.fromSession} will be restored."
            },
            reasonHi = if (warn) {
                "नए सत्र ${transition.toSession} में नया डेटा दर्ज है। आपकी पुष्टि के बिना इसे नहीं हटाया जाएगा।"
            } else {
                "वापस लेने के लिए सुरक्षित ($daysLeft दिन शेष)। पिछला सत्र ${transition.fromSession} बहाल होगा।"
            },
            daysRemaining = daysLeft,
            requiresNewDataWarning = warn,
            guardSummary = guardSummary
        )
    }

    fun appendSessionToCsv(existingCsv: String, newSession: String): String {
        val list = existingCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (list.none { it.equals(newSession.trim(), ignoreCase = true) }) {
            list.add(newSession.trim())
        }
        return list.joinToString(",")
    }
}

object PromotionEngine {

    /**
     * Builds proposed promotion drafts for all students in [fromSession] for one school.
     * Reuses [ReportCalculations.calculateStudentPerformance] (exact 33% per-subject rule)
     * and [FeeCollectionEngine.computeStudentFeeAccount] (exact unpaid fee balance).
     */
    fun buildPromotionDraftsForSchool(
        schoolDocId: String,
        fromSession: String,
        studentsInFromSession: List<Pair<String, StudentEntity>>, // (studentDocId, entity)
        subjectsByClassName: Map<String, List<String>>,
        marksByStudentId: Map<Long, List<MarkEntity>>,
        passPercent: Int = 33,
        classOrder: List<String>,
        oldFeeStructure: FeeStructureConfig?,
        oldFeeOverridesByStudentDocId: Map<String, StudentFeeOverride>,
        oldReceiptsByStudentDocId: Map<String, List<FeeReceiptRecord>>
    ): List<StudentPromotionDraft> {
        val classRank = classOrder.mapIndexed { i, c -> c.lowercase(Locale.US) to i }.toMap()

        val rawDrafts = studentsInFromSession
            .filter { (_, st) -> st.session.equals(fromSession, ignoreCase = true) && !StudentLifecycle.isArchived(st) }
            .sortedWith(
                compareBy<Pair<String, StudentEntity>> { classRank[it.second.className.lowercase(Locale.US)] ?: Int.MAX_VALUE }
                    .thenBy { it.second.className.lowercase(Locale.US) }
                    .thenBy { it.second.section.uppercase(Locale.US) }
                    .thenBy { it.second.rollNo }
                    .thenBy { it.second.name.lowercase(Locale.US) }
            )
            .map { (docId, st) ->
                val subjects = subjectsByClassName[st.className]
                    ?: subjectsByClassName.entries.firstOrNull { it.key.equals(st.className, ignoreCase = true) }?.value
                    ?: defaultSubjectsForClassFallback(st.className)

                val studentMarks = marksByStudentId[st.id].orEmpty()
                val marksMap = studentMarks.associate { (it.subjectName to it.componentKey) to it.rawValue }

                // Reuse the exact report card pass calculation (zero duplication!)
                val perf = ReportCalculations.calculateStudentPerformance(
                    studentId = st.id,
                    subjects = subjects,
                    marksBySubjectAndKey = marksMap,
                    passPercent = passPercent
                )

                val nextClass = SessionTransitionEngine.nextClassInOrder(st.className, classOrder)
                val proposed = when {
                    !StudentLifecycle.isActive(st) -> PromotionDecision.LEFT
                    !perf.hasAnyAnnualMarks -> PromotionDecision.NEEDS_REVIEW
                    perf.overallResult == ResultStatus.PASS -> {
                        if (nextClass == null) PromotionDecision.PASSED_OUT else PromotionDecision.PROMOTED
                    }
                    perf.overallResult == ResultStatus.FAIL -> PromotionDecision.DETAINED
                    else -> PromotionDecision.NEEDS_REVIEW
                }

                val targetClass = when (proposed) {
                    PromotionDecision.PROMOTED, PromotionDecision.PROMOTED_BY_GRACE -> nextClass ?: ""
                    PromotionDecision.DETAINED -> st.className
                    PromotionDecision.LEFT, PromotionDecision.PASSED_OUT, PromotionDecision.NEEDS_REVIEW -> ""
                }

                val unpaidDue = if (oldFeeStructure != null) {
                    FeeCollectionEngine.computeStudentFeeAccount(
                        structure = oldFeeStructure,
                        student = st,
                        studentDocId = docId,
                        override = oldFeeOverridesByStudentDocId[docId],
                        receiptsForStudent = oldReceiptsByStudentDocId[docId].orEmpty()
                    ).totalRemainingDue.coerceAtLeast(0)
                } else 0

                StudentPromotionDraft(
                    schoolDocId = schoolDocId,
                    oldStudentDocId = docId,
                    student = st,
                    annualPercent = perf.overallPercentage,
                    annualResultStatus = perf.overallResult,
                    hasAnyAnnualMarks = perf.hasAnyAnnualMarks,
                    proposedDecision = proposed,
                    decision = proposed,
                    toClassName = targetClass,
                    toSection = if (proposed.createsNewSessionStudent) st.section.ifBlank { "A" } else "",
                    toRollNo = if (proposed.createsNewSessionStudent) st.rollNo.coerceAtLeast(1) else 0,
                    carriedForwardDueRs = unpaidDue
                )
            }

        return assignSectionsAndRollNumbers(rawDrafts, RollAssignmentMode.KEEP_PREVIOUS_ROLL)
    }

    fun validateGracePromotion(remark: String, approverUid: String, approverName: String): String? {
        if (remark.trim().isEmpty()) {
            return "A remark is required for Promoted by Grace (for example: Approved by Principal)."
        }
        if (approverUid.isBlank() || approverName.trim().isEmpty()) {
            return "Approver details are required for Promoted by Grace."
        }
        return null
    }

    fun updateSingleDraftDecision(
        draft: StudentPromotionDraft,
        newDecision: PromotionDecision,
        classOrder: List<String>,
        graceRemark: String = "",
        approverUid: String = "",
        approverName: String = ""
    ): StudentPromotionDraft {
        val nextClass = SessionTransitionEngine.nextClassInOrder(draft.student.className, classOrder)
        val effectiveDecision = if (
            (newDecision == PromotionDecision.PROMOTED || newDecision == PromotionDecision.PROMOTED_BY_GRACE) &&
            nextClass == null
        ) {
            // Final class (e.g. 8th) promotes to Passed Out / Alumni
            PromotionDecision.PASSED_OUT
        } else {
            newDecision
        }
        val toClass = when (effectiveDecision) {
            PromotionDecision.PROMOTED, PromotionDecision.PROMOTED_BY_GRACE -> nextClass.orEmpty()
            PromotionDecision.DETAINED -> draft.student.className
            PromotionDecision.LEFT, PromotionDecision.PASSED_OUT, PromotionDecision.NEEDS_REVIEW -> ""
        }
        val toSec = if (effectiveDecision.createsNewSessionStudent) {
            draft.toSection.ifBlank { draft.student.section.ifBlank { "A" } }
        } else ""
        return draft.copy(
            decision = effectiveDecision,
            toClassName = toClass,
            toSection = toSec,
            toRollNo = if (effectiveDecision.createsNewSessionStudent) draft.toRollNo.coerceAtLeast(1) else 0,
            graceRemark = if (effectiveDecision == PromotionDecision.PROMOTED_BY_GRACE) graceRemark.trim() else "",
            graceApprovedByUid = if (effectiveDecision == PromotionDecision.PROMOTED_BY_GRACE) approverUid else "",
            graceApprovedByName = if (effectiveDecision == PromotionDecision.PROMOTED_BY_GRACE) approverName.trim() else ""
        )
    }

    /**
     * Bulk action "Promote all passed": confirms every student whose annual result is PASS
     * to PROMOTED (or PASSED_OUT for final class) and returns all exceptions (Needs Review,
     * Detained, Left) first so the operator reviews them before confirming.
     */
    fun applyBulkPromoteAllPassed(
        drafts: List<StudentPromotionDraft>,
        classOrder: List<String>
    ): BulkPromotePassedResult {
        var promotedCount = 0
        var passedOutCount = 0
        val updated = drafts.map { d ->
            if (StudentLifecycle.isActive(d.student) && d.hasAnyAnnualMarks && d.annualResultStatus == ResultStatus.PASS) {
                val nextClass = SessionTransitionEngine.nextClassInOrder(d.student.className, classOrder)
                if (nextClass == null) {
                    passedOutCount++
                    updateSingleDraftDecision(d, PromotionDecision.PASSED_OUT, classOrder)
                } else {
                    promotedCount++
                    updateSingleDraftDecision(d, PromotionDecision.PROMOTED, classOrder)
                }
            } else d
        }
        val exceptions = updated.filter {
            it.decision == PromotionDecision.NEEDS_REVIEW ||
                it.decision == PromotionDecision.DETAINED ||
                it.decision == PromotionDecision.LEFT
        }.sortedWith(
            compareBy<StudentPromotionDraft> {
                when (it.decision) {
                    PromotionDecision.NEEDS_REVIEW -> 0
                    PromotionDecision.DETAINED -> 1
                    else -> 2
                }
            }.thenBy { it.student.rollNo }
        )
        return BulkPromotePassedResult(
            updatedDrafts = updated,
            promotedCount = promotedCount,
            passedOutCount = passedOutCount,
            exceptions = exceptions
        )
    }

    /**
     * Assigns roll numbers per `(toClassName, toSection)` using either previous roll order
     * or alphabetical by student name, while preserving explicit manual roll overrides.
     */
    fun assignSectionsAndRollNumbers(
        drafts: List<StudentPromotionDraft>,
        mode: RollAssignmentMode,
        sectionOverrideByStudentDocId: Map<String, String> = emptyMap(),
        manualRollByStudentDocId: Map<String, Int> = emptyMap()
    ): List<StudentPromotionDraft> {
        val withSections = drafts.map { d ->
            if (!d.decision.createsNewSessionStudent) {
                d.copy(toSection = "", toRollNo = 0)
            } else {
                val sec = sectionOverrideByStudentDocId[d.oldStudentDocId]?.trim()?.uppercase(Locale.US)
                    ?.takeIf { it.isNotEmpty() }
                    ?: d.toSection.ifBlank { d.student.section.ifBlank { "A" } }.uppercase(Locale.US)
                val manualRoll = manualRollByStudentDocId[d.oldStudentDocId]
                d.copy(
                    toSection = sec,
                    toRollNo = manualRoll ?: d.toRollNo,
                    manualRollOverride = manualRoll != null || d.manualRollOverride
                )
            }
        }

        val groupedMoving = withSections
            .filter { it.decision.createsNewSessionStudent && it.toClassName.isNotBlank() }
            .groupBy { it.toClassName.lowercase(Locale.US) to it.toSection.uppercase(Locale.US) }

        val assignedRollByDocId = mutableMapOf<String, Int>()
        for ((_, group) in groupedMoving) {
            val sorted = when (mode) {
                RollAssignmentMode.ALPHABETICAL_BY_NAME -> group.sortedWith(
                    compareBy<StudentPromotionDraft> { it.student.name.lowercase(Locale.US) }
                        .thenBy { it.student.admNo.lowercase(Locale.US) }
                )
                RollAssignmentMode.KEEP_PREVIOUS_ROLL -> group.sortedWith(
                    compareBy<StudentPromotionDraft> { it.student.rollNo }
                        .thenBy { it.student.name.lowercase(Locale.US) }
                )
            }
            val takenRolls = sorted.filter { it.manualRollOverride && it.toRollNo > 0 }.map { it.toRollNo }.toMutableSet()
            var nextRoll = 1
            for (item in sorted) {
                if (item.manualRollOverride && item.toRollNo > 0) {
                    assignedRollByDocId[item.oldStudentDocId] = item.toRollNo
                } else {
                    while (nextRoll in takenRolls) nextRoll++
                    assignedRollByDocId[item.oldStudentDocId] = nextRoll
                    takenRolls.add(nextRoll)
                    nextRoll++
                }
            }
        }

        return withSections.map { d ->
            if (!d.decision.createsNewSessionStudent) d
            else d.copy(toRollNo = assignedRollByDocId[d.oldStudentDocId] ?: d.toRollNo.coerceAtLeast(1))
        }
    }

    fun makeNewSessionStudentDocId(schoolId: String, toSession: String, admNo: String, oldStudentDocId: String): String {
        val key = admNo.trim().ifBlank { oldStudentDocId }
        return "stu_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(toSession)}_${StableDocId.sanitizeSegment(key)}"
    }

    /**
     * Validates all drafts and compiles deterministic chunked batches so a failure halfway can
     * be resumed or rolled back safely, and two offline devices promoting the same class converge
     * onto identical document IDs without creating duplicate students or duplicate carry-forward dues.
     */
    fun buildPromotionBatches(
        drafts: List<StudentPromotionDraft>,
        schoolId: String,
        schoolStableId: Long,
        fromSession: String,
        toSession: String,
        classIdByClassName: Map<String, Long>,
        confirmedByUid: String,
        confirmedByName: String,
        confirmedAtMs: Long,
        batchSize: Int = 25
    ): Result<PromotionBatchPlan> {
        val unresolved = drafts.filter { it.decision == PromotionDecision.NEEDS_REVIEW }
        if (unresolved.isNotEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    "${unresolved.size} student(s) still marked 'Needs Review'. Please choose Promoted, Detained, Grace, or Left before confirming."
                )
            )
        }
        val badGrace = drafts.firstOrNull {
            it.decision == PromotionDecision.PROMOTED_BY_GRACE && it.graceRemark.trim().isEmpty()
        }
        if (badGrace != null) {
            return Result.failure(
                IllegalArgumentException(
                    "Please enter a grace remark for ${badGrace.student.name} before confirming."
                )
            )
        }

        val transitionId = SessionTransitionRecord.makeDocId(schoolId, fromSession, toSession)
        val safeBatchSize = batchSize.coerceIn(5, 80)

        val movingPlans = mutableListOf<NewSessionStudentPlan>()
        val nonMovingRecords = mutableListOf<PromotionRecord>()

        var promotedCount = 0
        var graceCount = 0
        var detainedCount = 0
        var leftCount = 0
        var passedOutCount = 0
        var totalDues = 0

        for (d in drafts) {
            when (d.decision) {
                PromotionDecision.PROMOTED -> promotedCount++
                PromotionDecision.PROMOTED_BY_GRACE -> graceCount++
                PromotionDecision.DETAINED -> detainedCount++
                PromotionDecision.LEFT -> leftCount++
                PromotionDecision.PASSED_OUT -> passedOutCount++
                PromotionDecision.NEEDS_REVIEW -> Unit
            }

            val promDocId = PromotionRecord.makeDocId(schoolId, fromSession, toSession, d.oldStudentDocId)
            val isAlumni = d.decision == PromotionDecision.PASSED_OUT

            if (d.decision.createsNewSessionStudent && d.toClassName.isNotBlank()) {
                val newStuDocId = makeNewSessionStudentDocId(schoolId, toSession, d.student.admNo, d.oldStudentDocId)
                val targetClassId = classIdByClassName[d.toClassName]
                    ?: classIdByClassName.entries.firstOrNull { it.key.equals(d.toClassName, ignoreCase = true) }?.value
                    ?: 0L

                // Carry over admission number, photo, guardian details, sibling group, and transport assignment!
                val newStudent = d.student.copy(
                    id = StableDocId.toLong(newStuDocId),
                    schoolId = schoolStableId,
                    classId = targetClassId,
                    session = toSession,
                    className = d.toClassName,
                    section = d.toSection.ifBlank { "A" },
                    rollNo = d.toRollNo.coerceAtLeast(1),
                    status = "ACTIVE",
                    leftDate = "",
                    leftReason = ""
                )

                val carryDue = d.carriedForwardDueRs.coerceAtLeast(0)
                totalDues += carryDue

                val override = if (carryDue > 0) {
                    StudentFeeOverride(
                        id = StudentFeeOverride.makeDocId(schoolId, toSession, newStuDocId),
                        schoolId = schoolId,
                        session = toSession,
                        studentId = newStuDocId,
                        studentName = newStudent.name,
                        cellOverrides = emptyMap(),
                        remark = "Carried forward from session $fromSession",
                        previousSessionDueAmount = carryDue,
                        previousSessionDueLabel = "Previous session dues ($fromSession)",
                        updatedByUid = confirmedByUid,
                        updatedByName = confirmedByName,
                        clientEditedAtMs = confirmedAtMs
                    )
                } else null

                val promRec = PromotionRecord(
                    id = promDocId,
                    schoolId = schoolId,
                    transitionId = transitionId,
                    fromSession = fromSession,
                    toSession = toSession,
                    oldStudentDocId = d.oldStudentDocId,
                    newStudentDocId = newStuDocId,
                    admNo = d.student.admNo,
                    studentName = d.student.name,
                    fatherName = d.student.fatherName,
                    mobile = d.student.mobile,
                    fromClassName = d.student.className,
                    fromSection = d.student.section.ifBlank { "A" },
                    fromRollNo = d.student.rollNo.coerceAtLeast(1),
                    toClassName = d.toClassName,
                    toSection = d.toSection.ifBlank { "A" },
                    toRollNo = d.toRollNo.coerceAtLeast(1),
                    annualPercent = d.annualPercent,
                    annualResultStatus = d.annualResultStatus,
                    decision = d.decision,
                    isAlumni = false,
                    graceRemark = d.graceRemark,
                    graceApprovedByUid = d.graceApprovedByUid,
                    graceApprovedByName = d.graceApprovedByName,
                    carriedForwardDueRs = carryDue,
                    confirmedByUid = confirmedByUid,
                    confirmedByName = confirmedByName,
                    confirmedAtMs = confirmedAtMs
                )

                movingPlans += NewSessionStudentPlan(
                    newStudentDocId = newStuDocId,
                    oldStudentDocId = d.oldStudentDocId,
                    student = newStudent,
                    carriedForwardOverride = override,
                    promotionRecord = promRec
                )
            } else {
                val promRec = PromotionRecord(
                    id = promDocId,
                    schoolId = schoolId,
                    transitionId = transitionId,
                    fromSession = fromSession,
                    toSession = toSession,
                    oldStudentDocId = d.oldStudentDocId,
                    newStudentDocId = "",
                    admNo = d.student.admNo,
                    studentName = d.student.name,
                    fatherName = d.student.fatherName,
                    mobile = d.student.mobile,
                    fromClassName = d.student.className,
                    fromSection = d.student.section.ifBlank { "A" },
                    fromRollNo = d.student.rollNo.coerceAtLeast(1),
                    toClassName = if (isAlumni) "Alumni" else "",
                    toSection = "",
                    toRollNo = 0,
                    annualPercent = d.annualPercent,
                    annualResultStatus = d.annualResultStatus,
                    decision = d.decision,
                    isAlumni = isAlumni,
                    graceRemark = d.graceRemark,
                    graceApprovedByUid = d.graceApprovedByUid,
                    graceApprovedByName = d.graceApprovedByName,
                    carriedForwardDueRs = d.carriedForwardDueRs.coerceAtLeast(0),
                    confirmedByUid = confirmedByUid,
                    confirmedByName = confirmedByName,
                    confirmedAtMs = confirmedAtMs
                )
                nonMovingRecords += promRec
            }
        }

        val chunks = mutableListOf<PromotionBatchChunk>()
        val movingChunked = movingPlans.chunked(safeBatchSize)
        val nonMovingChunked = nonMovingRecords.chunked(safeBatchSize * 2)
        val totalChunks = maxOf(movingChunked.size, nonMovingChunked.size)
        for (idx in 0 until totalChunks) {
            chunks += PromotionBatchChunk(
                batchIndex = idx,
                items = movingChunked.getOrNull(idx).orEmpty(),
                nonMovedPromotionRecords = nonMovingChunked.getOrNull(idx).orEmpty()
            )
        }

        return Result.success(
            PromotionBatchPlan(
                transitionId = transitionId,
                schoolId = schoolId,
                fromSession = fromSession,
                toSession = toSession,
                chunks = chunks,
                totalStudentsEvaluated = drafts.size,
                promotedCount = promotedCount,
                gracePromotedCount = graceCount,
                detainedCount = detainedCount,
                leftCount = leftCount,
                passedOutCount = passedOutCount,
                totalDuesCarriedForwardRs = totalDues,
                createdStudentDocIds = movingPlans.map { it.newStudentDocId },
                createdFeeOverrideDocIds = movingPlans.mapNotNull { it.carriedForwardOverride?.id },
                createdPromotionRecordIds = movingPlans.map { it.promotionRecord.id } + nonMovingRecords.map { it.id }
            )
        )
    }

    /** Builds chronological multi-session class history for a student (by admission number or name+father). */
    fun buildStudentSessionHistory(
        admNo: String,
        studentName: String,
        fatherName: String,
        allStudentsInSchool: List<StudentEntity>,
        promotionRecordsInSchool: List<PromotionRecord>
    ): List<StudentSessionHistoryEntry> {
        val cleanAdm = admNo.trim()
        val matchedStudents = allStudentsInSchool.filter { st ->
            if (cleanAdm.isNotEmpty() && st.admNo.isNotBlank()) {
                st.admNo.equals(cleanAdm, ignoreCase = true)
            } else {
                st.name.equals(studentName.trim(), ignoreCase = true) &&
                    (fatherName.isBlank() || st.fatherName.equals(fatherName.trim(), ignoreCase = true))
            }
        }
        val matchedProms = promotionRecordsInSchool.filter { pr ->
            if (cleanAdm.isNotEmpty() && pr.admNo.isNotBlank()) {
                pr.admNo.equals(cleanAdm, ignoreCase = true)
            } else {
                pr.studentName.equals(studentName.trim(), ignoreCase = true) &&
                    (fatherName.isBlank() || pr.fatherName.equals(fatherName.trim(), ignoreCase = true))
            }
        }

        val bySession = linkedMapOf<String, StudentSessionHistoryEntry>()
        for (st in matchedStudents.sortedBy { it.session }) {
            val outgoingProm = matchedProms.firstOrNull { it.fromSession.equals(st.session, ignoreCase = true) }
            val statusLabel = when {
                outgoingProm != null -> outgoingProm.decision.labelEn
                StudentLifecycle.isArchived(st) -> "Archived"
                !StudentLifecycle.isActive(st) -> "Left School"
                else -> "Active"
            }
            bySession[st.session] = StudentSessionHistoryEntry(
                session = st.session,
                className = st.className,
                section = st.section,
                rollNo = st.rollNo,
                statusLabel = statusLabel,
                decision = outgoingProm?.decision,
                graceRemark = outgoingProm?.graceRemark.orEmpty(),
                carriedForwardDueRs = outgoingProm?.carriedForwardDueRs ?: 0
            )
        }
        for (pr in matchedProms.sortedBy { it.fromSession }) {
            if (!bySession.containsKey(pr.fromSession)) {
                bySession[pr.fromSession] = StudentSessionHistoryEntry(
                    session = pr.fromSession,
                    className = pr.fromClassName,
                    section = pr.fromSection,
                    rollNo = pr.fromRollNo,
                    statusLabel = pr.decision.labelEn,
                    decision = pr.decision,
                    graceRemark = pr.graceRemark,
                    carriedForwardDueRs = pr.carriedForwardDueRs
                )
            }
            if (pr.isAlumni) {
                val alumniKey = "${pr.toSession} (Alumni)"
                bySession[alumniKey] = StudentSessionHistoryEntry(
                    session = pr.toSession,
                    className = "Passed Out / Alumni (from ${pr.fromClassName})",
                    section = "",
                    rollNo = 0,
                    statusLabel = PromotionDecision.PASSED_OUT.labelEn,
                    decision = PromotionDecision.PASSED_OUT
                )
            }
        }
        return bySession.values.sortedBy { it.session }
    }

    fun searchAlumni(
        promotionRecords: List<PromotionRecord>,
        query: String
    ): List<PromotionRecord> {
        val alumni = promotionRecords.filter { it.isAlumni || it.decision == PromotionDecision.PASSED_OUT }
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return alumni.sortedWith(compareByDescending<PromotionRecord> { it.fromSession }.thenBy { it.studentName.lowercase(Locale.US) })
        val digits = q.filter { it.isDigit() }
        return alumni.filter { rec ->
            rec.studentName.lowercase(Locale.US).contains(q) ||
                rec.admNo.lowercase(Locale.US).contains(q) ||
                rec.fatherName.lowercase(Locale.US).contains(q) ||
                rec.fromSession.lowercase(Locale.US).contains(q) ||
                (digits.length >= 3 && rec.mobile.filter { it.isDigit() }.contains(digits))
        }.sortedWith(compareByDescending<PromotionRecord> { it.fromSession }.thenBy { it.studentName.lowercase(Locale.US) })
    }
}

private fun defaultSubjectsForClassFallback(className: String): List<String> {
    val norm = className.trim().lowercase(Locale.US)
    return when {
        norm.contains("nurs") || norm.contains("lkg") || norm.contains("ukg") || norm.contains("kg") ->
            DefaultSubjects.group1PrePrimary
        norm.startsWith("6") || norm.startsWith("7") || norm.startsWith("8") || norm.startsWith("9") || norm.startsWith("10") ->
            DefaultSubjects.group3Middle
        else -> DefaultSubjects.group2Primary
    }
}
