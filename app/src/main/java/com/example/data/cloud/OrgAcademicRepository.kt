package com.example.data.cloud

import com.example.data.FullBackupData
import com.example.data.MarkEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.SchoolTemplateSource
import com.example.data.StudentEntity
import com.example.data.TermInfoEntity
import com.example.domain.ClassSectionAssignment
import com.example.domain.CurrentSessionPropagationPlan
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.MemberAccessProfile
import com.example.domain.NameAliasSet
import com.example.domain.RenameAliasRecord
import com.example.domain.SchoolAcademicBundleForPending
import com.example.domain.StudentAttendanceSheet
import com.example.domain.SubjectRule
import com.example.domain.SubstitutionRecord
import com.example.domain.TeacherAccessScope
import com.example.domain.TimetableCell
import com.example.util.OperationType
import com.example.util.formatTaggedSyncError
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CloudSchoolsSnapshot(
    val schools: List<CloudSchoolRecord> = emptyList(),
    val hasPendingWrites: Boolean = false,
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

data class CloudSchoolAcademicSnapshot(
    val students: List<CloudStudentRecord> = emptyList(),
    val marks: List<CloudMarkRecord> = emptyList(),
    val coScholastic: List<CloudCoScholasticRecord> = emptyList(),
    val termInfos: List<CloudTermInfoRecord> = emptyList(),
    val markEditLogs: List<CloudMarkEditLog> = emptyList(),
    val hasMoreMarkEditLogs: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

internal class AcademicSyncContext(
    val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth,
    private val lastSyncedAtState: MutableStateFlow<Long>,
    private val syncErrorState: MutableStateFlow<String?>,
    private val onSetLastRetry: ((() -> Unit)?) -> Unit
) {
    val db: FirebaseFirestore get() = orgRepo.db

    fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun currentUidOrNull(): String? = auth.currentUser?.uid

    fun markSyncedNow() {
        lastSyncedAtState.value = System.currentTimeMillis()
    }

    fun attachSyncListeners(
        task: Task<Void>,
        opType: OperationType,
        path: String,
        retryAction: (() -> Unit)? = null
    ) {
        task.addOnSuccessListener {
            lastSyncedAtState.value = System.currentTimeMillis()
            if (syncErrorState.value != null) {
                syncErrorState.value = null
                onSetLastRetry(null)
            }
        }.addOnFailureListener { e ->
            handleFirestoreError(e, opType, path)
            syncErrorState.value = formatTaggedSyncError(e, "Failed to sync changes to cloud.", opType, path)
            if (retryAction != null) {
                onSetLastRetry(retryAction)
            }
        }
    }
}

/**
 * Phase 3 Offline-First Academic Repository (delegates by collection group while
 * keeping the public API identical).
 */
class OrgAcademicRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow(0L)
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs.asStateFlow()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

    private val syncContext = AcademicSyncContext(
        orgRepo = orgRepo,
        auth = auth,
        lastSyncedAtState = _lastSyncedAtMs,
        syncErrorState = _syncError,
        onSetLastRetry = { lastRetryAction = it }
    )

    private val studentsAndMarksDelegate = StudentsAndMarksCloudRepository(syncContext)
    private val schoolsDelegate = SchoolsCloudRepository(syncContext, studentsAndMarksDelegate)
    private val propagationDelegate = SafeRenamePropagationRepository(syncContext)

    fun clearSyncError() {
        _syncError.value = null
        lastRetryAction = null
    }

    fun retrySync(onFeedback: (String) -> Unit = {}) {
        val retry = lastRetryAction
        _syncError.value = null
        lastRetryAction = null
        if (retry != null) {
            try {
                retry()
                onFeedback("Retrying pending sync…")
            } catch (e: Exception) {
                _syncError.value = friendlyFirestoreErrorMessage(e, "Retry failed.")
            }
        } else {
            db.waitForPendingWrites()
                .addOnSuccessListener {
                    _lastSyncedAtMs.value = System.currentTimeMillis()
                    onFeedback("All changes are synced.")
                }
                .addOnFailureListener { e ->
                    _syncError.value = friendlyFirestoreErrorMessage(e, "Sync retry failed.")
                }
        }
    }

    fun observeAllowedSchools(orgId: String, member: MemberAccessProfile): Flow<CloudSchoolsSnapshot> =
        schoolsDelegate.observeAllowedSchools(orgId, member)

    fun observeSchoolAcademicData(
        orgId: String,
        schoolDocId: String,
        member: MemberAccessProfile,
        isClassTeacher: Boolean = false,
        includeCoScholasticAndTermInfo: Boolean = true,
        includeMarkEditLogs: Boolean = true,
        activeSession: String = ""
    ): Flow<CloudSchoolAcademicSnapshot> =
        studentsAndMarksDelegate.observeSchoolAcademicData(
            orgId = orgId,
            schoolDocId = schoolDocId,
            member = member,
            isClassTeacher = isClassTeacher,
            includeCoScholasticAndTermInfo = includeCoScholasticAndTermInfo,
            includeMarkEditLogs = includeMarkEditLogs,
            activeSession = activeSession
        )

    suspend fun fetchStudentsForSession(
        orgId: String,
        schoolDocId: String,
        session: String
    ): Result<List<CloudStudentRecord>> =
        studentsAndMarksDelegate.fetchStudentsForSession(orgId, schoolDocId, session)

    suspend fun fetchNextMarkEditLogsPage(
        orgId: String,
        schoolDocId: String,
        limit: Int = CollectionQueryLimits.MARK_EDIT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<CloudMarkEditLog>> =
        studentsAndMarksDelegate.fetchNextMarkEditLogsPage(orgId, schoolDocId, limit)

    fun resetMarkEditLogsPagination(orgId: String? = null, schoolDocId: String? = null) =
        studentsAndMarksDelegate.resetMarkEditLogsPagination(orgId, schoolDocId)

    fun observeMultiSchoolPendingBundles(
        orgId: String,
        schools: List<CloudSchoolRecord>,
        member: MemberAccessProfile,
        activeSession: String = ""
    ): Flow<List<SchoolAcademicBundleForPending>> =
        schoolsDelegate.observeMultiSchoolPendingBundles(orgId, schools, member, activeSession)

    fun createSchool(
        orgId: String,
        name: String,
        address: String,
        mobile: String,
        email: String,
        logoBase64: String,
        active: Boolean,
        templateSource: SchoolTemplateSource,
        existingSchools: List<CloudSchoolRecord>
    ): Result<String> = schoolsDelegate.createSchool(
        orgId = orgId,
        name = name,
        address = address,
        mobile = mobile,
        email = email,
        logoBase64 = logoBase64,
        active = active,
        templateSource = templateSource,
        existingSchools = existingSchools
    )

    fun updateSchoolRecord(orgId: String, record: CloudSchoolRecord): Result<Unit> =
        schoolsDelegate.updateSchoolRecord(orgId, record)

    fun saveSchoolRenameWithAlias(
        orgId: String,
        schoolDocId: String,
        schoolName: String,
        updatedGroups: List<CloudClassGroupItem>,
        updatedClasses: List<CloudSchoolClassItem>,
        updatedAliases: List<RenameAliasRecord>,
        auditAction: String,
        auditSummary: String
    ): Result<Unit> = schoolsDelegate.saveSchoolRenameWithAlias(
        orgId = orgId,
        schoolDocId = schoolDocId,
        schoolName = schoolName,
        updatedGroups = updatedGroups,
        updatedClasses = updatedClasses,
        updatedAliases = updatedAliases,
        auditAction = auditAction,
        auditSummary = auditSummary
    )

    fun updateSchoolReportCardLinks(
        orgId: String,
        schoolDocId: String,
        schoolName: String,
        printClassTeacherNameOnReports: Boolean,
        checkReportCardsReadyBeforeBatch: Boolean,
        openExamsForTeachers: List<String>
    ): Result<Unit> = schoolsDelegate.updateSchoolReportCardLinks(
        orgId = orgId,
        schoolDocId = schoolDocId,
        schoolName = schoolName,
        printClassTeacherNameOnReports = printClassTeacherNameOnReports,
        checkReportCardsReadyBeforeBatch = checkReportCardsReadyBeforeBatch,
        openExamsForTeachers = openExamsForTeachers
    )

    fun updateSchoolClassTeacherNames(
        orgId: String,
        schoolDocId: String,
        namesBySection: Map<String, String>
    ): Result<Unit> = schoolsDelegate.updateSchoolClassTeacherNames(orgId, schoolDocId, namesBySection)

    fun updateSchoolAttendanceSettings(
        orgId: String,
        schoolDocId: String,
        schoolName: String,
        autoFillReportAttendance: Boolean,
        classTeacherAttendanceEditDaysBack: Int
    ): Result<Unit> = schoolsDelegate.updateSchoolAttendanceSettings(
        orgId = orgId,
        schoolDocId = schoolDocId,
        schoolName = schoolName,
        autoFillReportAttendance = autoFillReportAttendance,
        classTeacherAttendanceEditDaysBack = classTeacherAttendanceEditDaysBack
    )

    fun deleteSchool(orgId: String, record: CloudSchoolRecord, studentCount: Int): Result<Unit> =
        schoolsDelegate.deleteSchool(orgId, record, studentCount)

    fun updateOrgSettings(orgId: String, settings: SchoolSettingsEntity): Result<Unit> =
        schoolsDelegate.updateOrgSettings(orgId, settings)

    fun saveStudent(
        orgId: String,
        schoolDocId: String,
        existingDocId: String?,
        student: StudentEntity,
        classDocId: String
    ): Result<String> = studentsAndMarksDelegate.saveStudent(
        orgId = orgId,
        schoolDocId = schoolDocId,
        existingDocId = existingDocId,
        student = student,
        classDocId = classDocId
    )

    fun markStudentLeftFromCertificate(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        leftDateIso: String,
        leftReason: String
    ): Result<Unit> = studentsAndMarksDelegate.markStudentLeftFromCertificate(
        orgId = orgId,
        schoolDocId = schoolDocId,
        studentDocId = studentDocId,
        studentName = studentName,
        leftDateIso = leftDateIso,
        leftReason = leftReason
    )

    data class StudentTransportPatch(
        val studentDocId: String,
        val studentName: String,
        val usesTransport: Boolean,
        val transportRouteId: String,
        val transportRouteName: String,
        val transportStopId: String = "",
        val transportStopName: String = "",
        val transportTripType: String = "BOTH_WAYS",
        val transportMonthlyAmount: Int = 0,
        val transportStartMonth: String = "",
        val transportEndMonth: String = "",
        val transportFeeOverridden: Boolean = false,
        val transportOverrideRemark: String = "",
        val transportPriorMonthlyAmount: Int = 0,
        val transportFeeEffectiveFromMonth: String = ""
    )

    fun updateStudentTransportAssignment(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        usesTransport: Boolean,
        transportRouteId: String,
        transportRouteName: String,
        transportStopName: String,
        transportMonthlyAmount: Int,
        transportStopId: String = "",
        transportTripType: String = "BOTH_WAYS",
        transportStartMonth: String = "",
        transportEndMonth: String = "",
        transportFeeOverridden: Boolean = false,
        transportOverrideRemark: String = "",
        transportPriorMonthlyAmount: Int = 0,
        transportFeeEffectiveFromMonth: String = "",
        customAuditAction: String? = null,
        customAuditSummary: String? = null
    ): Result<Unit> = studentsAndMarksDelegate.updateStudentTransportAssignment(
        orgId = orgId,
        schoolDocId = schoolDocId,
        studentDocId = studentDocId,
        studentName = studentName,
        usesTransport = usesTransport,
        transportRouteId = transportRouteId,
        transportRouteName = transportRouteName,
        transportStopName = transportStopName,
        transportMonthlyAmount = transportMonthlyAmount,
        transportStopId = transportStopId,
        transportTripType = transportTripType,
        transportStartMonth = transportStartMonth,
        transportEndMonth = transportEndMonth,
        transportFeeOverridden = transportFeeOverridden,
        transportOverrideRemark = transportOverrideRemark,
        transportPriorMonthlyAmount = transportPriorMonthlyAmount,
        transportFeeEffectiveFromMonth = transportFeeEffectiveFromMonth,
        customAuditAction = customAuditAction,
        customAuditSummary = customAuditSummary
    )

    fun batchUpdateStudentTransportFields(
        orgId: String,
        schoolDocId: String,
        patches: List<StudentTransportPatch>,
        auditAction: String,
        auditSummary: String
    ): Result<Int> = studentsAndMarksDelegate.batchUpdateStudentTransportFields(
        orgId = orgId,
        schoolDocId = schoolDocId,
        patches = patches,
        auditAction = auditAction,
        auditSummary = auditSummary
    )

    fun deleteStudent(orgId: String, schoolDocId: String, studentDocId: String, studentName: String): Result<Unit> =
        studentsAndMarksDelegate.deleteStudent(orgId, schoolDocId, studentDocId, studentName)

    fun archiveOrRestoreStudent(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        archive: Boolean,
        reason: String = "",
        archivedDateIso: String = ""
    ): Result<Unit> = studentsAndMarksDelegate.archiveOrRestoreStudent(
        orgId = orgId,
        schoolDocId = schoolDocId,
        studentDocId = studentDocId,
        studentName = studentName,
        archive = archive,
        reason = reason,
        archivedDateIso = archivedDateIso
    )

    suspend fun executeCurrentSessionPropagationChunked(
        orgId: String,
        plan: CurrentSessionPropagationPlan,
        aliasSet: NameAliasSet,
        schoolRecord: CloudSchoolRecord?,
        marksByDocId: Map<String, CloudMarkRecord>,
        feeStructuresById: Map<String, FeeStructureConfig>,
        classAssignmentsById: Map<String, ClassSectionAssignment>,
        subjectRulesById: Map<String, SubjectRule>,
        timetableCellsById: Map<String, TimetableCell>,
        substitutionsById: Map<String, SubstitutionRecord>,
        attendanceSheetsById: Map<String, StudentAttendanceSheet>,
        examSchedulesById: Map<String, ExamScheduleRecord>,
        teacherScopesByUid: Map<String, TeacherAccessScope>,
        onProgress: (doneOps: Int, totalOps: Int, stepLabel: String) -> Unit
    ): Result<Int> = propagationDelegate.executeCurrentSessionPropagationChunked(
        orgId = orgId,
        plan = plan,
        aliasSet = aliasSet,
        schoolRecord = schoolRecord,
        marksByDocId = marksByDocId,
        feeStructuresById = feeStructuresById,
        classAssignmentsById = classAssignmentsById,
        subjectRulesById = subjectRulesById,
        timetableCellsById = timetableCellsById,
        substitutionsById = substitutionsById,
        attendanceSheetsById = attendanceSheetsById,
        examSchedulesById = examSchedulesById,
        teacherScopesByUid = teacherScopesByUid,
        onProgress = onProgress
    )

    fun saveMark(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        className: String,
        subjectName: String,
        componentKey: String,
        oldValue: String,
        normalizedValue: String,
        existingMarkExists: Boolean,
        clientEditedAtMs: Long = System.currentTimeMillis()
    ): Result<String> = studentsAndMarksDelegate.saveMark(
        orgId = orgId,
        schoolDocId = schoolDocId,
        studentDocId = studentDocId,
        studentName = studentName,
        className = className,
        subjectName = subjectName,
        componentKey = componentKey,
        oldValue = oldValue,
        normalizedValue = normalizedValue,
        existingMarkExists = existingMarkExists,
        clientEditedAtMs = clientEditedAtMs
    )

    fun saveMarksBatch(
        orgId: String,
        schoolDocId: String,
        entries: List<MarkEntity>,
        studentInfoByLongId: Map<Long, Triple<String, String, String>>,
        existingMarksByDocId: Map<String, String>,
        onBatchItemEnqueued: (markDocId: String, studentDocId: String, studentName: String, className: String, subjectName: String, componentKey: String, newValue: String, editedAtMs: Long) -> Unit = { _, _, _, _, _, _, _, _ -> }
    ): Result<Int> = studentsAndMarksDelegate.saveMarksBatch(
        orgId = orgId,
        schoolDocId = schoolDocId,
        entries = entries,
        studentInfoByLongId = studentInfoByLongId,
        existingMarksByDocId = existingMarksByDocId,
        onBatchItemEnqueued = onBatchItemEnqueued
    )

    fun saveCoScholastic(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        termNo: Int,
        areaCode: String,
        grade: String,
        exists: Boolean
    ): Result<Unit> = studentsAndMarksDelegate.saveCoScholastic(
        orgId = orgId,
        schoolDocId = schoolDocId,
        studentDocId = studentDocId,
        termNo = termNo,
        areaCode = areaCode,
        grade = grade,
        exists = exists
    )

    fun saveTermInfo(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        info: TermInfoEntity,
        exists: Boolean,
        attendanceManualOverride: Boolean? = null
    ): Result<Unit> = studentsAndMarksDelegate.saveTermInfo(
        orgId = orgId,
        schoolDocId = schoolDocId,
        studentDocId = studentDocId,
        info = info,
        exists = exists,
        attendanceManualOverride = attendanceManualOverride
    )

    fun recalculateTermAttendanceBatch(
        orgId: String,
        schoolDocId: String,
        updates: List<TermAttendanceRecalcItem>
    ): Result<Int> = studentsAndMarksDelegate.recalculateTermAttendanceBatch(orgId, schoolDocId, updates)

    fun uploadLocalBackupToOrganisation(
        orgId: String,
        snapshot: FullBackupData,
        existingSchoolDocIds: Set<String> = emptySet(),
        existingStudentDocIds: Set<String> = emptySet(),
        existingMarkDocIds: Set<String> = emptySet(),
        existingCoDocIds: Set<String> = emptySet(),
        existingTermInfoDocIds: Set<String> = emptySet(),
        onProgress: (completed: Int, total: Int, statusText: String) -> Unit
    ): Result<String> = propagationDelegate.uploadLocalBackupToOrganisation(
        orgId = orgId,
        snapshot = snapshot,
        existingSchoolDocIds = existingSchoolDocIds,
        existingStudentDocIds = existingStudentDocIds,
        existingMarkDocIds = existingMarkDocIds,
        existingCoDocIds = existingCoDocIds,
        existingTermInfoDocIds = existingTermInfoDocIds,
        onProgress = onProgress
    )

    companion object {
        fun makeMarkDocId(studentDocId: String, subjectName: String, componentKey: String): String =
            "${StableDocId.sanitizeSegment(studentDocId)}_${StableDocId.sanitizeSegment(subjectName)}_${StableDocId.sanitizeSegment(componentKey)}"

        fun makeCoDocId(studentDocId: String, termNo: Int, areaCode: String): String =
            "${StableDocId.sanitizeSegment(studentDocId)}_T${termNo}_${StableDocId.sanitizeSegment(areaCode)}"

        fun makeTermInfoDocId(studentDocId: String, termNo: Int): String =
            "${StableDocId.sanitizeSegment(studentDocId)}_T$termNo"
    }
}

data class TermAttendanceRecalcItem(
    val studentDocId: String,
    val termNo: Int,
    val daysPresent: Int,
    val workingDays: Int,
    val existsInCloud: Boolean,
    val existingRemarks: String = "",
    val existingPromotedTo: String = "",
    val existingReportDate: String = ""
)
