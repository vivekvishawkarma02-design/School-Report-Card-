package com.example.ui

import android.graphics.Bitmap
import com.example.data.AppDatabase
import com.example.data.ClassGroupEntity
import com.example.data.CoScholasticEntity
import com.example.data.MarkEntity
import com.example.data.MarkUndoSnapshot
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.TermInfoEntity
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudInviteCode
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSavedRole
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.StableDocId
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.AppModule
import com.example.domain.StudentLifecycle
import com.example.domain.AttendanceConflictNotice
import com.example.domain.AttendanceSummary
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.BackupExportLogRecord
import com.example.domain.BirthdayWishRecord
import com.example.domain.BulkImportLogRecord
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.ClassDiaryHistoryRecord
import com.example.domain.ClassSectionAssignment
import com.example.domain.DefaultSchoolTemplate
import com.example.domain.DefaultSubjects
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EntityLookup
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatingRecord
import com.example.domain.FeeAuditLogRecord
import com.example.domain.FeeMessageSentLog
import com.example.domain.FeePolicyConfig
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.GatePassRecord
import com.example.domain.HomeDailyPermissions
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.HomeDailyWorkSnapshot
import com.example.domain.MarkComponent
import com.example.domain.MarkConflictNotice
import com.example.domain.MarksheetRegisterAccessEvaluator
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgRole
import com.example.domain.ParentMeetingRecord
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.SalaryAccessEvaluator
import com.example.domain.TodayHomeEngine
import com.example.domain.SessionBackupAccessEvaluator
import com.example.domain.DiaryBirthdayAccessEvaluator
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.RemarksGateAccessEvaluator
import com.example.domain.LeaveSubConflictNotice
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.FeeAccessEvaluator
import com.example.domain.PromotionRecord
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.ResultAnalysisAccessEvaluator
import com.example.domain.ResultStatus
import com.example.domain.SalaryAuditLogRecord
import com.example.domain.SalaryMonthLockRecord
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryRuleConfig
import com.example.domain.SchoolAcademicBundleForPending
import com.example.domain.SchoolBirthdayConfig
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolClassOrderConfig
import com.example.domain.SchoolNoticeRecord
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SchoolRemarkCategoryConfig
import com.example.domain.SchoolSignaturePrintConfig
import com.example.domain.SchoolSignatureVersion
import com.example.domain.SchoolTodayAttendanceSummary
import com.example.domain.SectionDailyAttendanceStatus
import com.example.domain.SessionTransitionRecord
import com.example.domain.SignatureDocumentType
import com.example.domain.SignatureEngine
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.StockTransactionRecord
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentPerformanceReport
import com.example.domain.StudentRemarkRecord
import com.example.domain.SubjectRule
import com.example.domain.SubstitutionRecord
import com.example.domain.SyncStatus
import com.example.domain.SyncUiState
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherAttendanceRecord
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TimetableConflictNotice
import com.example.domain.TimetableUndoSnapshot
import com.example.domain.TodayHomePermissions
import com.example.domain.TodayHomeSnapshot
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportSettingsConfig
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VisitorEntryRecord
import com.example.util.MarksCsvIssue
import com.example.util.MembersActionErrorDialogState
import java.io.File

data class FilterSelection(
    val schoolId: Long = 0L,
    val session: String = "2026-2027",
    val className: String = "",
    val section: String = "A",
    val selectedStudentId: Long? = null
)

data class PdfPreviewState(
    val isGenerating: Boolean = false,
    val statusLabel: String = "",
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val generatedFile: File? = null,
    val generatedZipFile: File? = null,
    val totalPages: Int = 0,
    val previewPages: List<Bitmap> = emptyList(),
    val reportType: ReportType = ReportType.ANNUAL,
    val batchScope: Boolean = false,
    val error: String? = null
)

data class TimetablePdfPreviewState(
    val isGenerating: Boolean = false,
    val title: String = "",
    val statusLabel: String = "",
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val generatedFile: File? = null,
    val generatedZipFile: File? = null,
    val totalPages: Int = 0,
    val previewPages: List<Bitmap> = emptyList(),
    val isLandscape: Boolean = true,
    val error: String? = null,
    val supportsSignatureToggle: Boolean = false,
    val printSignaturesEnabled: Boolean = true,
    val signatureSummaryLine: String = "",
    val onTogglePrintSignatures: ((Boolean) -> Unit)? = null
)

data class MarksCsvImportPreview(
    val validMarks: List<MarkEntity>,
    val matchedStudentCount: Int,
    val processedRowCount: Int,
    val skippedEmptyCells: Int,
    val issues: List<MarksCsvIssue>
)

enum class StudentAcademicStatus(val label: String) {
    PASS("Pass"),
    NEEDS_ATTENTION("Needs Attention"),
    PENDING("Pending")
}

data class StudentDashboardSummary(
    val student: StudentEntity,
    val schoolName: String,
    val classGroupLabel: String,
    val overallPercent: Double,
    val overallGrade: String,
    val status: StudentAcademicStatus,
    val hasMarks: Boolean,
    val classRank: Int?
)

data class SchoolUiState(
    val isInitialized: Boolean = false,
    val schools: List<SchoolEntity> = emptyList(),
    val classGroups: List<ClassGroupEntity> = emptyList(),
    val schoolClasses: List<SchoolClassEntity> = emptyList(),
    val settings: SchoolSettingsEntity = SchoolSettingsEntity(),
    val filter: FilterSelection = FilterSelection(),
    val subjects: List<SubjectEntity> = emptyList(),
    val allStudents: List<StudentEntity> = emptyList(),
    val allMarks: List<MarkEntity> = emptyList(),
    val allCoScholastic: List<CoScholasticEntity> = emptyList(),
    val allTermInfos: List<TermInfoEntity> = emptyList(),
    val sampleStudentCount: Int = 0,
    val legacyMarksCount: Int = 0,
    val lastMarkUndo: MarkUndoSnapshot? = null,
    // Phase 2 Multi-Tenant & Cloud State (defaults keep Phase 1 unit tests 100% compatible)
    val activeOrg: CloudOrganisation? = null,
    val currentMember: CloudMember? = null,
    val orgMembers: List<CloudMember> = emptyList(),
    val joinRequests: List<CloudJoinRequest> = emptyList(),
    val inviteCodes: List<CloudInviteCode> = emptyList(),
    val savedRoles: List<CloudSavedRole> = emptyList(),
    val auditLogs: List<CloudAuditLog> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.ONLINE,
    val syncUiState: SyncUiState = SyncUiState(),
    val isOnline: Boolean = true,
    val markEditLogs: List<CloudMarkEditLog> = emptyList(),
    val markConflicts: List<MarkConflictNotice> = emptyList(),
    val membershipRevoked: Boolean = false,
    val schoolDocIdByLongId: Map<Long, String> = emptyMap(),
    // Phase 4: Teachers, Period Structure, Class-Subject-Teacher Assignments, Subject Rules
    val teachers: List<TeacherProfile> = emptyList(),
    val periodStructuresBySchool: Map<String, SchoolPeriodStructure> = emptyMap(),
    val classAssignments: List<ClassSectionAssignment> = emptyList(),
    val subjectRules: List<SubjectRule> = emptyList(),
    // Phase 5: Timetable cells, mirrored layouts, and latest-edit-wins cell conflicts
    val timetableCells: List<TimetableCell> = emptyList(),
    val timetableLayoutsBySchool: Map<String, SchoolPeriodStructure> = emptyMap(),
    val timetableConflicts: List<TimetableConflictNotice> = emptyList(),
    // Phase 6: Auto-generate undo snapshots, teacher leaves, substitutions, and leave/sub conflicts
    val teacherLeaves: List<TeacherLeaveRecord> = emptyList(),
    val substitutions: List<SubstitutionRecord> = emptyList(),
    val undoSnapshots: List<TimetableUndoSnapshot> = emptyList(),
    val ownLinkedTeacher: TeacherProfile? = null,
    val leaveSubConflicts: List<LeaveSubConflictNotice> = emptyList(),
    // Phase 7: Teacher access scopes, multi-school pending marks, teacher attendance & school report links
    val ownTeacherScope: TeacherAccessScope? = null,
    val allTeacherScopes: Map<String, TeacherAccessScope> = emptyMap(),
    val teacherAttendanceRecords: List<TeacherAttendanceRecord> = emptyList(),
    val multiSchoolPendingBundles: List<SchoolAcademicBundleForPending> = emptyList(),
    val schoolRecordsByDocId: Map<String, CloudSchoolRecord> = emptyMap(),
    // Phase 8: School Calendar & Student Attendance (strictly separate from Teacher Attendance)
    val schoolCalendars: List<SchoolCalendarConfig> = emptyList(),
    val studentAttendanceSheets: List<StudentAttendanceSheet> = emptyList(),
    val studentAttendanceEditLogs: List<StudentAttendanceEditLog> = emptyList(),
    val attendanceConflictNotices: List<AttendanceConflictNotice> = emptyList(),
    val termInfoManualOverrideByStudentTerm: Map<Pair<Long, Int>, Boolean?> = emptyMap(),
    val studentDocIdByLongId: Map<Long, String> = emptyMap(),
    // Phase 9: Student Register & Fee Management
    val feeStructures: List<FeeStructureConfig> = emptyList(),
    val feePolicies: List<FeePolicyConfig> = emptyList(),
    val studentFeeOverrides: List<StudentFeeOverride> = emptyList(),
    val feeReceipts: List<FeeReceiptRecord> = emptyList(),
    val feeMessageSentLogs: List<FeeMessageSentLog> = emptyList(),
    val schoolNotices: List<SchoolNoticeRecord> = emptyList(),
    val feeAuditLogs: List<FeeAuditLogRecord> = emptyList(),
    val deviceNodeCode: String = "A1",
    // Phase 10: Certificates, Cash Book & Admission Enquiry
    val schoolCertificates: List<SchoolCertificateRecord> = emptyList(),
    val cashBookSettingsList: List<CashBookSettingsConfig> = emptyList(),
    val cashBookEntries: List<CashBookEntryRecord> = emptyList(),
    val cashBookDayClosings: List<CashBookDayClosingRecord> = emptyList(),
    val cashBookAuditLogs: List<CashBookAuditLogRecord> = emptyList(),
    val cashBookFeeReceipts: List<FeeReceiptRecord> = emptyList(),
    val admissionEnquiries: List<AdmissionEnquiryRecord> = emptyList(),
    val enquirySettingsList: List<EnquirySettingsConfig> = emptyList(),
    val phase10HindiLabels: Boolean = true,
    // Phase 11: Exam Schedule & Admit Cards, Stock, Transport Routes
    val examSchedules: List<ExamScheduleRecord> = emptyList(),
    val examRooms: List<ExamRoomRecord> = emptyList(),
    val examSeatings: List<ExamSeatingRecord> = emptyList(),
    val examDuties: List<ExamInvigilatorDutyRecord> = emptyList(),
    val stockTransactions: List<StockTransactionRecord> = emptyList(),
    val transportRoutes: List<TransportRouteRecord> = emptyList(),
    val transportVehicleDocuments: List<TransportVehicleDocumentRecord> = emptyList(),
    val transportSettingsList: List<TransportSettingsConfig> = emptyList(),
    val transportCashBookEntries: List<CashBookEntryRecord> = emptyList(),
    val transportCashBookAuditLogs: List<CashBookAuditLogRecord> = emptyList(),
    val phase11FeeStructures: List<FeeStructureConfig> = emptyList(),
    val phase11FeeReceipts: List<FeeReceiptRecord> = emptyList(),
    val phase11FeeOverrides: List<StudentFeeOverride> = emptyList(),
    val phase11Teachers: List<TeacherProfile> = emptyList(),
    val phase11TeacherLeaves: List<TeacherLeaveRecord> = emptyList(),
    // Phase 12: Staff Salary (Owner-only by default; explicit Owner grant for Admin; optional self-slip view for Teachers)
    val salaryRuleConfigs: List<SalaryRuleConfig> = emptyList(),
    val staffSalaryProfiles: List<StaffSalaryProfileRecord> = emptyList(),
    val salaryMonthlyRecords: List<SalaryMonthlyRecord> = emptyList(),
    val staffSalaryAdvances: List<StaffSalaryAdvanceRecord> = emptyList(),
    val salaryMonthLocks: List<SalaryMonthLockRecord> = emptyList(),
    val salaryAuditLogs: List<SalaryAuditLogRecord> = emptyList(),
    val ownTeacherSalarySlips: List<SalaryMonthlyRecord> = emptyList(),
    val phase12Teachers: List<TeacherProfile> = emptyList(),
    val phase12TeacherAttendance: List<TeacherAttendanceRecord> = emptyList(),
    val phase12TeacherLeaves: List<TeacherLeaveRecord> = emptyList(),
    // Phase 13: "Today" Home Screen & First-Time Setup Guide
    val isFirstTimeGuideSkipped: Boolean = false,
    // Phase 14: New Session & Promotion, Bulk Student Import, Backup Export
    val schoolClassOrders: List<SchoolClassOrderConfig> = emptyList(),
    val sessionTransitions: List<SessionTransitionRecord> = emptyList(),
    val promotionRecords: List<PromotionRecord> = emptyList(),
    val bulkImportLogs: List<BulkImportLogRecord> = emptyList(),
    val backupExportLogs: List<BackupExportLogRecord> = emptyList(),
    val phase14FeeStructures: List<FeeStructureConfig> = emptyList(),
    val phase14FeeOverrides: List<StudentFeeOverride> = emptyList(),
    val phase14FeeReceipts: List<FeeReceiptRecord> = emptyList(),
    val phase14SchoolCalendars: List<SchoolCalendarConfig> = emptyList(),
    // Phase 15: Track UIDs of deleted users so preserved historical records show "deleted user"
    val deletedUserUids: Set<String> = emptySet(),
    // Phase 18: Class Diary and Birthdays
    val classDiaryEntries: List<ClassDiaryEntryRecord> = emptyList(),
    val classDiaryHistory: List<ClassDiaryHistoryRecord> = emptyList(),
    val schoolBirthdayConfigs: List<SchoolBirthdayConfig> = emptyList(),
    val birthdayWishes: List<BirthdayWishRecord> = emptyList(),
    // Phase 19: Student Remarks, Parent Meetings (PTM), Authorised Pickups, Gate Passes & Visitor Register
    val studentRemarks: List<StudentRemarkRecord> = emptyList(),
    val remarkCategoryConfigs: List<SchoolRemarkCategoryConfig> = emptyList(),
    val parentMeetings: List<ParentMeetingRecord> = emptyList(),
    val authorizedPickups: List<AuthorizedPickupPerson> = emptyList(),
    val gatePasses: List<GatePassRecord> = emptyList(),
    val visitorEntries: List<VisitorEntryRecord> = emptyList(),
    // Phase S1: Signatures and School Seal
    val schoolSignatures: List<SchoolSignatureVersion> = emptyList(),
    val schoolSignaturePrintConfigs: List<SchoolSignaturePrintConfig> = emptyList(),
    // FIX-P3: Centered step-aware error dialog state for Members & Access screen
    val membersActionErrorDialog: MembersActionErrorDialogState? = null,
    // Task N9-b2: Cursor pagination (`startAfter`) flags for bounded heavy log collections
    val hasMoreAuditLogs: Boolean = false,
    val isLoadingMoreAuditLogs: Boolean = false,
    val hasMoreFeeAuditLogs: Boolean = false,
    val isLoadingMoreFeeAuditLogs: Boolean = false,
    val hasMoreFeeMessageSentLogs: Boolean = false,
    val isLoadingMoreFeeMessageSentLogs: Boolean = false,
    val hasMoreMarkEditLogs: Boolean = false,
    val isLoadingMoreMarkEditLogs: Boolean = false,
    val hasMoreStudentAttendanceEditLogs: Boolean = false,
    val isLoadingMoreStudentAttendanceEditLogs: Boolean = false,
    // Task R2: Owner-only Marksheet Register (lazy + bounded page size 50)
    val marksheetRegisters: List<MarksheetRegisterRecord> = emptyList(),
    val hasMoreMarksheetRegisters: Boolean = false,
    val isLoadingMoreMarksheetRegisters: Boolean = false,
    // Task D3-A: Bounded history log pagination flags (max 5 pages/session)
    val hasMoreCashBookAuditLogs: Boolean = false,
    val isLoadingMoreCashBookAuditLogs: Boolean = false,
    val cashBookAuditLogsPagesLoaded: Int = 0,
    val cashBookAuditLogsExhausted: Boolean = false,
    val hasMoreStockTransfers: Boolean = false,
    val isLoadingMoreStockTransfers: Boolean = false,
    val stockTransfersPagesLoaded: Int = 0,
    val stockTransfersExhausted: Boolean = false,
    val hasMoreBulkImportLogs: Boolean = false,
    val isLoadingMoreBulkImportLogs: Boolean = false,
    val bulkImportLogsPagesLoaded: Int = 0,
    val bulkImportLogsExhausted: Boolean = false,
    val hasMoreBackupExportLogs: Boolean = false,
    val isLoadingMoreBackupExportLogs: Boolean = false,
    val backupExportLogsPagesLoaded: Int = 0,
    val backupExportLogsExhausted: Boolean = false,
    val hasMoreClassDiaryHistory: Boolean = false,
    val isLoadingMoreClassDiaryHistory: Boolean = false,
    val classDiaryHistoryPagesLoaded: Int = 0,
    val classDiaryHistoryExhausted: Boolean = false,
    // Task N7: Set C School Plan status & active-child count refresh indicator
    val orgPlanStatus: OrgPlanStatusSnapshot = OrgPlanStatusSnapshot(),
    val isRefreshingPlanCount: Boolean = false,
    // Task 1-KH: Extended Student Info (on-demand cache; zero persistent listeners)
    val studentInfoByDocId: Map<String, com.example.domain.StudentInfoRecord> = emptyMap(),
    val studentInfoLoadingDocIds: Set<String> = emptySet(),
    val studentInfoLoadedSchools: Set<String> = emptySet(),
    val isBulkLoadingStudentInfo: Boolean = false,
    // Universal Stock Catalog (lazy listener gated on ModuleKey.STOCK)
    val stockCategories: List<com.example.domain.StockCategory> = emptyList(),
    val stockItems: List<com.example.domain.StockItem> = emptyList(),
    val stockSuppliers: List<com.example.domain.StockSupplier> = emptyList(),
    val stockSettingsList: List<com.example.domain.StockSettings> = emptyList(),
    val stockTransfers: List<com.example.domain.StockTransferRecord> = emptyList(),
    // Student Document Tracker (M10 — on-demand cache; zero persistent listeners)
    val documentTypesBySchool: Map<String, List<com.example.domain.DocumentTypeConfig>> = emptyMap(),
    val studentDocumentsByDocId: Map<String, com.example.domain.StudentDocumentsRecord> = emptyMap(),
    val studentDocumentsLoadedSchools: Set<String> = emptySet(),
    val isLoadingStudentDocuments: Boolean = false,
    // Privacy & DPDP Readiness (M6 — on-demand cache; zero persistent listeners)
    val privacyProfileBySchool: Map<String, com.example.domain.SchoolPrivacyProfile> = emptyMap(),
    val retentionSettingsBySchool: Map<String, com.example.domain.SchoolRetentionSettings> = emptyMap(),
    val consentRecordsByStudentId: Map<String, com.example.domain.StudentConsentRecord> = emptyMap(),
    val consentRecordsLoadedSchools: Set<String> = emptySet(),
    val dataRequestsBySchool: Map<String, List<com.example.domain.DataPrincipalRequestRecord>> = emptyMap(),
    val incidentLogsBySchool: Map<String, List<com.example.domain.IncidentLogRecord>> = emptyMap(),
    val isLoadingPrivacyHub: Boolean = false,
    val lastBulkConsentUndo: com.example.domain.BulkConsentUndoSnapshot? = null,
    // Curriculum / Syllabus Tracker (M4 — on-demand cache; zero persistent listeners; zero student PII)
    val curriculumPlansBySchool: Map<String, List<com.example.domain.CurriculumPlanRecord>> = emptyMap(),
    val curriculumTemplatesBySchool: Map<String, List<com.example.domain.CurriculumTemplateRecord>> = emptyMap(),
    val curriculumSettingsBySchool: Map<String, com.example.domain.CurriculumThresholdSettings> = emptyMap(),
    val curriculumLoadedSchools: Set<String> = emptySet(),
    val isLoadingCurriculum: Boolean = false,
    val lastCurriculumUndo: CurriculumChapterUndoSnapshot? = null,
    // Universal Library Module (M5 — on-demand cache; zero persistent listeners)
    val libraryBooksBySchool: Map<String, List<com.example.domain.LibraryBookRecord>> = emptyMap(),
    val libraryLoansBySchool: Map<String, List<com.example.domain.LibraryLoanRecord>> = emptyMap(),
    val librarySettingsBySchool: Map<String, com.example.domain.LibrarySettingsRecord> = emptyMap(),
    val libraryLoadedSchools: Set<String> = emptySet(),
    val isLoadingLibrary: Boolean = false
) {
    val activeOrgId: String
        get() = activeOrg?.id.orEmpty()

    val activeSchoolAliasSet: com.example.domain.NameAliasSet
        get() = aliasSetForSchool(activeSchoolDocId)

    fun libraryBooksForSchool(schoolDocId: String = activeSchoolDocId): List<com.example.domain.LibraryBookRecord> =
        libraryBooksBySchool[schoolDocId].orEmpty()

    fun libraryLoansForSchool(schoolDocId: String = activeSchoolDocId): List<com.example.domain.LibraryLoanRecord> =
        libraryLoansBySchool[schoolDocId].orEmpty()

    fun librarySettingsForSchool(schoolDocId: String = activeSchoolDocId): com.example.domain.LibrarySettingsRecord =
        librarySettingsBySchool[schoolDocId] ?: com.example.domain.LibrarySettingsRecord(schoolId = schoolDocId)

    val canManageLibrary: Boolean
        get() = activeOrg == null || com.example.domain.LibraryAccessEvaluator.canManageLibrary(
            accessProfile,
            activeSchoolDocId
        )

    val canViewLibrary: Boolean
        get() = activeOrg == null || com.example.domain.LibraryAccessEvaluator.canViewLibrary(
            accessProfile,
            activeSchoolDocId
        )

    val canCollectLibraryFineToCashBook: Boolean
        get() = activeOrg == null || com.example.domain.LibraryAccessEvaluator.canCollectFineToCashBook(
            accessProfile,
            activeSchoolDocId
        )

    fun libraryHubSummary(
        schoolDocId: String = activeSchoolDocId,
        todayIso: String = com.example.domain.LibraryDateEngine.todayIsoIst()
    ): com.example.domain.LibraryHubSummary =
        com.example.domain.LibraryPolicyEngine.computeHubSummary(
            books = libraryBooksForSchool(schoolDocId),
            loans = libraryLoansForSchool(schoolDocId),
            todayIso = todayIso
        )

    fun libraryClearanceForStudent(
        studentDocId: String,
        schoolDocId: String = activeSchoolDocId
    ): com.example.domain.StudentLibraryClearanceSummary {
        val loans = libraryLoansForSchool(schoolDocId)
        if (com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()) {
            val lineage = com.example.domain.StudentLineageHelper.resolveLineageIds(
                schoolId = schoolDocId,
                studentDocId = studentDocId,
                promotionRecords = promotionRecords
            )
            return com.example.domain.LibraryPolicyEngine.computeStudentClearanceForLineage(
                studentDocIds = lineage,
                loans = loans,
                primaryStudentDocId = studentDocId
            )
        }
        return com.example.domain.LibraryPolicyEngine.computeStudentClearance(
            studentDocId = studentDocId,
            loans = loans
        )
    }

    fun curriculumPlansForSchool(schoolDocId: String = activeSchoolDocId): List<com.example.domain.CurriculumPlanRecord> =
        curriculumPlansBySchool[schoolDocId].orEmpty()

    fun curriculumPlansForActiveSession(schoolDocId: String = activeSchoolDocId): List<com.example.domain.CurriculumPlanRecord> =
        curriculumPlansForSchool(schoolDocId).filter { it.session.equals(filter.session, ignoreCase = true) }

    fun curriculumTemplatesForSchool(schoolDocId: String = activeSchoolDocId): List<com.example.domain.CurriculumTemplateRecord> =
        curriculumTemplatesBySchool[schoolDocId].orEmpty()

    fun curriculumSettingsForSchool(schoolDocId: String = activeSchoolDocId): com.example.domain.CurriculumThresholdSettings =
        curriculumSettingsBySchool[schoolDocId] ?: com.example.domain.CurriculumThresholdSettings(schoolId = schoolDocId)

    val canManageCurriculum: Boolean
        get() = activeOrg == null || com.example.domain.CurriculumAccessEvaluator.canManageCurriculum(
            accessProfile,
            activeSchoolDocId
        )

    val canAccessCurriculum: Boolean
        get() = activeOrg == null || com.example.domain.CurriculumAccessEvaluator.canAccessCurriculumScreen(
            member = accessProfile,
            schoolId = activeSchoolDocId,
            hasLinkedTeacher = resolveOwnLinkedTeacher() != null
        )

    fun visibleCurriculumPlansForActiveSession(schoolDocId: String = activeSchoolDocId): List<com.example.domain.CurriculumPlanRecord> {
        val sessionPlans = curriculumPlansForActiveSession(schoolDocId)
        if (activeOrg == null) return sessionPlans
        return com.example.domain.CurriculumAccessEvaluator.visiblePlansForMember(
            plans = sessionPlans,
            member = accessProfile,
            teacherScope = effectiveOwnTeacherScope,
            schoolId = schoolDocId,
            aliasSet = activeSchoolAliasSet
        )
    }

    fun teacherCurriculumReminders(todayIso: String = com.example.domain.CurriculumDateMath.todayIstIso()): com.example.domain.TeacherCurriculumReminders {
        val visible = visibleCurriculumPlansForActiveSession(activeSchoolDocId)
        return com.example.domain.CurriculumProgressEngine.computeTeacherReminders(visible, todayIso)
    }

    fun incompleteChaptersForExam(className: String, subjectName: String): Int? =
        com.example.domain.CurriculumProgressEngine.incompleteChapterCountForExam(
            plans = curriculumPlansForSchool(activeSchoolDocId),
            schoolId = activeSchoolDocId,
            session = filter.session,
            className = className,
            subjectName = subjectName,
            aliasSet = activeSchoolAliasSet
        )

    fun privacyProfileForSchool(schoolDocId: String = activeSchoolDocId): com.example.domain.SchoolPrivacyProfile =
        privacyProfileBySchool[schoolDocId] ?: com.example.domain.SchoolPrivacyProfile(schoolId = schoolDocId)

    fun retentionSettingsForSchool(schoolDocId: String = activeSchoolDocId): com.example.domain.SchoolRetentionSettings =
        retentionSettingsBySchool[schoolDocId] ?: com.example.domain.SchoolRetentionSettings(schoolId = schoolDocId)

    fun dataRequestsForSchool(schoolDocId: String = activeSchoolDocId): List<com.example.domain.DataPrincipalRequestRecord> =
        dataRequestsBySchool[schoolDocId].orEmpty()

    fun incidentLogsForSchool(schoolDocId: String = activeSchoolDocId): List<com.example.domain.IncidentLogRecord> =
        incidentLogsBySchool[schoolDocId].orEmpty()

    fun isStudentPhotoConsentWithdrawn(studentDocId: String, schoolDocId: String = activeSchoolDocId): Boolean =
        com.example.domain.ConsentRegisterEngine.isPhotoConsentWithdrawn(
            purposes = privacyProfileForSchool(schoolDocId).consentPurposes,
            record = consentRecordsByStudentId[studentDocId]
        )

    fun isStudentWhatsAppConsentWithdrawn(studentDocId: String, schoolDocId: String = activeSchoolDocId): Boolean =
        com.example.domain.ConsentRegisterEngine.isWhatsAppConsentWithdrawn(
            purposes = privacyProfileForSchool(schoolDocId).consentPurposes,
            record = consentRecordsByStudentId[studentDocId]
        )

    fun isStudentParentAppConsentWithdrawn(studentDocId: String, schoolDocId: String = activeSchoolDocId): Boolean =
        com.example.domain.ConsentRegisterEngine.isParentAppConsentWithdrawn(
            purposes = privacyProfileForSchool(schoolDocId).consentPurposes,
            record = consentRecordsByStudentId[studentDocId]
        )

    val canManagePrivacyHub: Boolean
        get() = activeOrg == null || isOwner || canEdit(AppModule.SETTINGS)

    val canViewFees: Boolean
        get() = activeOrg == null || FeeAccessEvaluator.canViewFees(accessProfile)

    val canEditFees: Boolean
        get() = activeOrg == null || FeeAccessEvaluator.canEditFees(accessProfile)

    val canViewStudentRegister: Boolean
        get() = activeOrg == null || FeeAccessEvaluator.canViewStudentRegister(accessProfile)

    val canEditStudentRegister: Boolean
        get() = activeOrg == null || FeeAccessEvaluator.canEditStudentRegister(accessProfile)

    val canViewCertificates: Boolean
        get() = activeOrg == null || OfficeOpsAccessEvaluator.canViewCertificates(accessProfile)

    val canEditCertificates: Boolean
        get() = activeOrg == null || OfficeOpsAccessEvaluator.canEditCertificates(accessProfile)

    val canViewCashBook: Boolean
        get() = activeOrg == null || OfficeOpsAccessEvaluator.canViewCashBook(accessProfile)

    val canEditCashBook: Boolean
        get() = activeOrg == null || OfficeOpsAccessEvaluator.canEditCashBook(accessProfile)

    val canViewEnquiry: Boolean
        get() = activeOrg == null || OfficeOpsAccessEvaluator.canViewEnquiry(accessProfile)

    val canEditEnquiry: Boolean
        get() = activeOrg == null || OfficeOpsAccessEvaluator.canEditEnquiry(accessProfile)

    val canViewExams: Boolean
        get() = activeOrg == null || CampusOpsAccessEvaluator.canViewExams(accessProfile)

    val canEditExams: Boolean
        get() = activeOrg == null || CampusOpsAccessEvaluator.canEditExams(accessProfile)

    val canViewStock: Boolean
        get() = activeOrg == null || CampusOpsAccessEvaluator.canViewStock(accessProfile)

    val canEditStock: Boolean
        get() = activeOrg == null || CampusOpsAccessEvaluator.canEditStock(accessProfile)

    val canViewTransport: Boolean
        get() = activeOrg == null || CampusOpsAccessEvaluator.canViewTransport(accessProfile)

    val canEditTransport: Boolean
        get() = activeOrg == null || CampusOpsAccessEvaluator.canEditTransport(accessProfile)

    val canViewSalary: Boolean
        get() = activeOrg == null || SalaryAccessEvaluator.canViewSalary(accessProfile)

    val canEditSalary: Boolean
        get() = activeOrg == null || SalaryAccessEvaluator.canEditSalary(accessProfile)

    val isSalaryOwner: Boolean
        get() = activeOrg == null || OrgAccessEvaluator.isOwner(accessProfile)

    val canViewSessionPromotion: Boolean
        get() = activeOrg == null || SessionBackupAccessEvaluator.canViewSessionPromotion(accessProfile)

    val canEditSessionPromotion: Boolean
        get() = activeOrg == null || SessionBackupAccessEvaluator.canEditSessionPromotion(accessProfile)

    val canUseBulkStudentImport: Boolean
        get() = activeOrg == null || SessionBackupAccessEvaluator.canUseBulkStudentImport(accessProfile)

    val canUseBackupExport: Boolean
        get() = activeOrg == null || SessionBackupAccessEvaluator.canUseBackupExport(accessProfile)

    val canIncludeSalaryInBackup: Boolean
        get() = activeOrg == null || SessionBackupAccessEvaluator.canIncludeSalaryInBackup(accessProfile)

    val canUndoSessionStart: Boolean
        get() = activeOrg == null || SessionBackupAccessEvaluator.canUndoSessionStart(accessProfile)

    val canViewResultAnalysis: Boolean
        get() = activeOrg == null || ResultAnalysisAccessEvaluator.canViewResultAnalysis(accessProfile, activeSchoolDocId)

    val canExportResultAnalysisCsv: Boolean
        get() = activeOrg == null || ResultAnalysisAccessEvaluator.canExportCsv(accessProfile)

    val canViewClassDiary: Boolean
        get() = activeOrg == null || DiaryBirthdayAccessEvaluator.canViewClassDiary(
            member = accessProfile,
            teacherScope = effectiveOwnTeacherScope,
            schoolId = activeSchoolDocId
        )

    val canViewDiaryNotWrittenToday: Boolean
        get() = activeOrg == null || DiaryBirthdayAccessEvaluator.canViewDiaryNotWrittenTodayList(accessProfile)

    val canViewBirthdays: Boolean
        get() = activeOrg == null || DiaryBirthdayAccessEvaluator.canViewBirthdays(
            member = accessProfile,
            teacherScope = effectiveOwnTeacherScope,
            schoolId = activeSchoolDocId
        )

    val canManageBirthdaySettings: Boolean
        get() = activeOrg == null || DiaryBirthdayAccessEvaluator.canManageBirthdaySettings(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    fun birthdayConfigForSchool(schoolDocId: String = activeSchoolDocId): SchoolBirthdayConfig =
        schoolBirthdayConfigs.firstOrNull { it.schoolId == schoolDocId }
            ?: SchoolBirthdayConfig.defaultForSchool(schoolDocId)

    val activeSchoolBirthdayConfig: SchoolBirthdayConfig
        get() = birthdayConfigForSchool(activeSchoolDocId)

    val canOpenStudentRemarksModule: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canOpenStudentRemarksModule(
            member = accessProfile,
            teacherScope = effectiveOwnTeacherScope,
            schoolId = activeSchoolDocId
        )

    val canPrintStudentRemarkSummaryPdf: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canPrintStudentRemarkSummaryPdf(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    val canViewGateModule: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canViewGateModule(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    val canEditGateModule: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canEditGateModule(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    val canExportGateRegisterCsv: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canExportGateRegisterCsv(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    val canViewAuthorizedPickups: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canViewAuthorizedPickups(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    val canEditAuthorizedPickups: Boolean
        get() = activeOrg == null || RemarksGateAccessEvaluator.canEditAuthorizedPickups(
            member = accessProfile,
            schoolId = activeSchoolDocId
        )

    fun remarkCategoryConfigForSchool(schoolDocId: String = activeSchoolDocId): SchoolRemarkCategoryConfig =
        remarkCategoryConfigs.firstOrNull { it.schoolId == schoolDocId }
            ?: SchoolRemarkCategoryConfig(schoolId = schoolDocId)

    fun entityLookup(
        schoolDocId: String = activeSchoolDocId,
        session: String = filter.session
    ): EntityLookup = EntityLookup(
        students = allStudents,
        studentDocIdByLongId = studentDocIdByLongId,
        schoolDocIdByLongId = schoolDocIdByLongId,
        teachers = effectivePhase12Teachers,
        staffSalaryProfiles = staffSalaryProfiles,
        transportRoutes = transportRoutes,
        schoolClasses = schoolClasses,
        authorizedPickups = authorizedPickups,
        defaultSchoolDocId = schoolDocId,
        defaultSession = session,
        aliasSet = aliasSetForSchool(schoolDocId)
    )

    /**
     * Phase 13: Builds the role-aware Today Home snapshot purely from cached in-memory state.
     * Reuses Phases 6–12 engines directly without modifying any calculation or issuing network calls.
     */
    fun buildTodayHomeSnapshot(todayIso: String = LeaveSubDateUtils.todayIso()): TodayHomeSnapshot {
        val activeSchDocId = activeSchoolDocId
        val activeSch = activeSchool
        val activeCls = classesForSchool(activeSch.id)
        val activeStu = sessionStudents
        val activeStuWithDocIds = activeStu.map { st -> studentDocIdFor(st.id) to st }

        val permissions = TodayHomePermissions(
            isOwnerOrAdmin = activeOrg == null || isAdmin,
            isTeacher = currentMember?.orgRole == OrgRole.TEACHER,
            canAccessStudentAttendance = canAccessStudentAttendance,
            canViewAttendanceOverview = activeOrg == null || isAdmin || canView(AppModule.ATTENDANCE),
            canViewFees = canViewFees,
            canEditFees = canEditFees,
            canViewCashBook = canViewCashBook,
            canViewTimetable = canView(AppModule.TIMETABLE),
            canViewTeachers = canView(AppModule.TEACHERS),
            canViewEnquiry = canViewEnquiry,
            canViewStock = canViewStock,
            canViewExams = canViewExams,
            canViewMarks = canView(AppModule.MARKS),
            canEditMarks = canEdit(AppModule.MARKS),
            canViewStudents = canView(AppModule.STUDENTS),
            canEditStudents = canEdit(AppModule.STUDENTS),
            canViewStudentRegister = canViewStudentRegister,
            canViewCertificates = canViewCertificates,
            canViewTransport = canViewTransport,
            canEditSettings = canEdit(AppModule.SETTINGS)
        )

        val attendanceSummaries = if (permissions.canAccessStudentAttendance) {
            computeTodayAttendanceSummaries(todayIso)
        } else {
            emptyList()
        }

        val ownTeacher = resolveOwnLinkedTeacher()
        val ownScope = effectiveOwnTeacherScope
        val ownPendingCount = if (permissions.canViewMarks && (permissions.isTeacher || ownTeacher != null)) {
            computePendingMarksItems().size
        } else {
            0
        }

        val lookup = entityLookup(activeSchDocId, filter.session)
        val resolvedSubstitutions = substitutions.map { sub ->
            sub.copy(
                absentTeacherName = lookup.resolveTeacher(sub.absentTeacherId, sub.absentTeacherName).displayNameWithStatus,
                substituteTeacherName = lookup.resolveTeacher(sub.substituteTeacherId, sub.substituteTeacherName).displayNameWithStatus
            )
        }
        val resolvedExamDuties = examDuties.map { duty ->
            duty.copy(
                teacherName = lookup.resolveTeacher(duty.teacherId, duty.teacherName, duty.teacherUid).displayNameWithStatus
            )
        }
        val resolvedOwnExamDuties = ownExamDuties.map { duty ->
            duty.copy(
                teacherName = lookup.resolveTeacher(duty.teacherId, duty.teacherName, duty.teacherUid).displayNameWithStatus
            )
        }

        return TodayHomeEngine.buildSnapshot(
            todayIso = todayIso,
            member = accessProfile,
            permissions = permissions,
            schools = schools,
            activeSchool = if (schools.isNotEmpty()) activeSch else null,
            activeSchoolDocId = activeSchDocId,
            schoolNamesByDocId = schoolNamesByDocId,
            session = filter.session,
            schoolClassesForActiveSchool = activeCls,
            sessionStudentsForActiveSchool = activeStu,
            studentsWithDocIdsForActiveSchool = activeStuWithDocIds,
            todayAttendanceSummaries = attendanceSummaries,
            feeStructures = effectivePhase11FeeStructures,
            activeFeeStructure = feeStructureForCampusOps(activeSchDocId, filter.session),
            studentFeeOverrides = effectivePhase11FeeOverrides,
            feeReceipts = effectivePhase11FeeReceipts,
            feeMessageSentLogs = feeMessageSentLogs,
            cashBookEntries = cashBookEntries,
            cashBookDayClosings = cashBookDayClosings,
            cashBookSettings = cashBookSettingsForSchool(activeSchDocId),
            salaryMonthlyRecords = salaryMonthlyRecords,
            admissionEnquiries = admissionEnquiries,
            enquirySettings = enquirySettingsForSchool(activeSchDocId),
            teachers = effectivePhase12Teachers,
            teacherLeaves = effectivePhase12TeacherLeaves,
            teacherAttendanceRecords = effectivePhase12TeacherAttendance,
            timetableCells = timetableCells,
            substitutions = resolvedSubstitutions,
            periodStructuresBySchool = effectivePeriodStructuresBySchool,
            classAssignments = classAssignments,
            ownLinkedTeacher = ownTeacher,
            ownTeacherScope = ownScope,
            ownPendingMarksCount = ownPendingCount,
            ownExamDuties = resolvedOwnExamDuties,
            ownSalarySlipsCount = ownTeacherSalarySlips.size,
            examSchedules = examSchedules,
            examDuties = resolvedExamDuties,
            stockTransactions = stockTransactions,
            transportVehicleDocs = transportVehicleDocuments,
            transportRoutes = transportRoutes,
            isFirstTimeGuideSkipped = isFirstTimeGuideSkipped,
            aliasSet = aliasSetForSchool(activeSchDocId),
            feePolicy = feePolicyForSchool(activeSchDocId),
            schoolCalendar = schoolCalendars.firstOrNull {
                it.schoolId == activeSchDocId && it.session.equals(filter.session, ignoreCase = true)
            }
        )
    }

    /**
     * Task N6H: Builds the role-based Daily Work Home snapshot strictly from existing
     * in-memory listeners and existing domain engines — ZERO new Firestore reads.
     */
    fun buildHomeDailyWorkSnapshot(todayIso: String = LeaveSubDateUtils.todayIso()): HomeDailyWorkSnapshot {
        val activeSchDocId = activeSchoolDocId
        val activeSch = activeSchool
        val activeCls = classesForSchool(activeSch.id)
        val activeStu = sessionStudents
        val activeStuWithDocIds = activeStu.map { st -> studentDocIdFor(st.id) to st }

        val hasAnyEdit = canEditFees ||
            canEdit(AppModule.ATTENDANCE) ||
            canEdit(AppModule.MARKS) ||
            canEdit(AppModule.STUDENTS) ||
            canEditStudentRegister ||
            canEditEnquiry ||
            canEditCashBook ||
            canEdit(AppModule.SETTINGS)

        val permissions = HomeDailyPermissions(
            isOwnerOrAdmin = activeOrg == null || isAdmin,
            isTeacher = currentMember?.orgRole == OrgRole.TEACHER,
            isViewOnlyRole = currentMember != null && !isAdmin && currentMember.orgRole != OrgRole.TEACHER && !hasAnyEdit,
            canAccessStudentAttendance = canAccessStudentAttendance,
            canViewAttendanceOverview = activeOrg == null || isAdmin || canView(AppModule.ATTENDANCE),
            canTakeAttendance = activeOrg == null || isAdmin || canEdit(AppModule.ATTENDANCE) ||
                (effectiveOwnTeacherScope?.classTeacherSections?.isNotEmpty() == true),
            canViewFees = canViewFees,
            canEditFees = canEditFees,
            canViewCashBook = canViewCashBook,
            canViewMarks = canView(AppModule.MARKS),
            canEditMarks = canEdit(AppModule.MARKS),
            canViewReports = canView(AppModule.REPORTS),
            canViewStudents = canView(AppModule.STUDENTS),
            canEditStudents = canEdit(AppModule.STUDENTS),
            canViewStudentRegister = canViewStudentRegister,
            canEditStudentRegister = canEditStudentRegister,
            canViewEnquiry = canViewEnquiry,
            canEditEnquiry = canEditEnquiry,
            canViewTimetable = canView(AppModule.TIMETABLE),
            canViewExams = canViewExams,
            canViewCertificates = canViewCertificates,
            canViewTransport = canViewTransport,
            canViewClassDiary = canViewClassDiary,
            canViewBirthdays = canViewBirthdays,
            canOpenRemarksPtm = canOpenStudentRemarksModule,
            canViewGate = canViewGateModule,
            canManageMembers = canManageMembers(),
            canEditSettings = canEdit(AppModule.SETTINGS),
            hasLinkedTeacher = resolveOwnLinkedTeacher() != null,
            hasOwnExamDuties = ownExamDuties.isNotEmpty()
        )

        val attendanceSummaries = if (permissions.canAccessStudentAttendance) {
            computeTodayAttendanceSummaries(todayIso)
        } else {
            emptyList()
        }
        val pendingMarks = if (permissions.canViewMarks) {
            computePendingMarksItems()
        } else {
            emptyList()
        }
        val aliasSet = aliasSetForSchool(activeSchDocId)
        val birthdayBundle = if (permissions.canViewBirthdays && activeSchDocId.isNotBlank()) {
            DiaryAndBirthdayEngine.computeBirthdaySummary(
                schoolId = activeSchDocId,
                session = filter.session,
                todayIso = todayIso,
                students = activeStu,
                teachers = effectivePhase12Teachers,
                config = birthdayConfigForSchool(activeSchDocId),
                wishes = birthdayWishes,
                member = accessProfile,
                teacherScope = effectiveOwnTeacherScope,
                schoolName = activeSch.name,
                useHindiTemplate = phase10HindiLabels,
                aliasSet = aliasSet
            )
        } else {
            null
        }

        val lookup = entityLookup(activeSchDocId, filter.session)
        return HomeDailyWorkEngine.buildSnapshot(
            todayIso = todayIso,
            member = accessProfile,
            permissions = permissions,
            activeSchool = if (schools.isNotEmpty()) activeSch else null,
            activeSchoolDocId = activeSchDocId,
            schoolNamesByDocId = schoolNamesByDocId,
            session = filter.session,
            schoolClassesForActiveSchool = activeCls,
            sessionStudentsForActiveSchool = activeStu,
            studentsWithDocIdsForActiveSchool = activeStuWithDocIds,
            studentDocIdByLongId = studentDocIdByLongId,
            entityLookup = lookup,
            todayAttendanceSummaries = attendanceSummaries,
            feeStructures = effectivePhase11FeeStructures,
            activeFeeStructure = feeStructureForCampusOps(activeSchDocId, filter.session),
            studentFeeOverrides = effectivePhase11FeeOverrides,
            feeReceipts = effectivePhase11FeeReceipts,
            feeMessageSentLogs = feeMessageSentLogs,
            cashBookEntries = cashBookEntries,
            cashBookDayClosings = cashBookDayClosings,
            cashBookSettings = cashBookSettingsForSchool(activeSchDocId),
            salaryMonthlyRecords = salaryMonthlyRecords,
            admissionEnquiries = admissionEnquiries,
            enquirySettings = enquirySettingsForSchool(activeSchDocId),
            pendingMarksItems = pendingMarks,
            pendingJoinRequestCount = pendingJoinRequestCount,
            transportVehicleDocs = transportVehicleDocuments,
            transportRoutes = transportRoutes,
            todayBirthdayItems = birthdayBundle?.todayItems.orEmpty(),
            examSchedules = examSchedules,
            examDuties = examDuties,
            ownExamDuties = ownExamDuties,
            parentMeetings = parentMeetings,
            teachers = effectivePhase12Teachers,
            teacherLeaves = effectivePhase12TeacherLeaves,
            timetableCells = timetableCells,
            substitutions = substitutions,
            periodStructuresBySchool = effectivePeriodStructuresBySchool,
            classAssignments = classAssignments,
            classDiaryEntries = classDiaryEntries,
            ownTeacherScope = effectiveOwnTeacherScope,
            aliasSet = aliasSet,
            feePolicy = feePolicyForSchool(activeSchDocId),
            schoolCalendar = schoolCalendars.firstOrNull {
                it.schoolId == activeSchDocId && it.session.equals(filter.session, ignoreCase = true)
            },
            lowStockCount = lowStockCountForSchool(activeSchDocId, filter.session)
        )
    }

    fun cashBookSettingsForSchool(schoolDocId: String = activeSchoolDocId): CashBookSettingsConfig =
        cashBookSettingsList.firstOrNull { it.schoolId == schoolDocId }
            ?: CashBookSettingsConfig.buildDefault(schoolDocId)

    fun computeTodayAttendanceSummaries(todayIso: String = LeaveSubDateUtils.todayIso()): List<SchoolTodayAttendanceSummary> {
        val visibleSchools = schools.filter { sch ->
            val docId = schoolDocIdByLongId[sch.id].orEmpty()
            docId.isNotBlank() && OrgAccessEvaluator.canAccessSchool(accessProfile, docId)
        }
        return visibleSchools.map { sch ->
            val schDocId = schoolDocIdByLongId[sch.id].orEmpty()
            val aliases = aliasSetForSchool(schDocId)
            val cal = calendarForSchool(schDocId, filter.session)
            val dayStatus = SchoolCalendarEngine.dayStatus(cal, todayIso)
            val schStudents = allStudents.filter {
                it.schoolId == sch.id && it.session == filter.session && !StudentLifecycle.isArchived(it)
            }
            val sectionsFromStudents = schStudents
                .map {
                    val c = aliases.canonicalClassName(it.className)
                    val s = aliases.canonicalSectionName(it.section.ifBlank { "A" }, c)
                    c to s.uppercase()
                }
                .distinct()
            val sectionsFromAssignments = classAssignments
                .filter { it.schoolId == schDocId }
                .map {
                    val c = aliases.canonicalClassName(it.className)
                    val s = aliases.canonicalSectionName(it.section.ifBlank { "A" }, c)
                    c to s.uppercase()
                }
                .distinct()
            val allSections = (sectionsFromStudents + sectionsFromAssignments).distinct()
                .sortedWith(compareBy({ it.first.lowercase() }, { it.second }))

            val sectionStatuses = allSections.map { (cls, sec) ->
                val secStudentsCount = schStudents.count {
                    aliases.classesMatch(it.className, cls) && aliases.sectionsMatch(it.section, sec, cls)
                }
                val sheet = studentAttendanceSheets.firstOrNull {
                    it.schoolId == schDocId &&
                        it.session.equals(filter.session, ignoreCase = true) &&
                        aliases.classesMatch(it.className, cls) &&
                        aliases.sectionsMatch(it.section, sec, cls) &&
                        it.date == todayIso
                }
                SectionDailyAttendanceStatus(
                    schoolDocId = schDocId,
                    schoolName = sch.name,
                    className = cls,
                    section = sec,
                    date = todayIso,
                    taken = sheet != null,
                    totalStudents = sheet?.totalStudents?.takeIf { it > 0 } ?: secStudentsCount,
                    presentEquivalent = (sheet?.presentCount ?: 0) + (sheet?.lateCount ?: 0),
                    halfDayCount = sheet?.halfDayCount ?: 0,
                    absentCount = sheet?.absentCount ?: 0,
                    leaveCount = sheet?.leaveCount ?: 0,
                    updatedByName = sheet?.updatedByName.orEmpty()
                )
            }
            val takenList = sectionStatuses.filter { it.taken }
            val totalMarked = takenList.sumOf { it.totalStudents }
            val weightedPresent = takenList.sumOf { it.presentEquivalent.toDouble() + it.halfDayCount * 0.5 }
            SchoolTodayAttendanceSummary(
                schoolDocId = schDocId,
                schoolName = sch.name,
                date = todayIso,
                dayStatus = dayStatus,
                totalSections = sectionStatuses.size,
                sectionsTaken = takenList.size,
                totalMarkedStudents = totalMarked,
                weightedPresentStudents = weightedPresent,
                sectionStatuses = sectionStatuses
            )
        }
    }

    val canManageSignatures: Boolean
        get() = activeOrg == null || isAdmin

    fun signaturePrintConfigForSchool(schoolDocId: String = activeSchoolDocId): SchoolSignaturePrintConfig =
        schoolSignaturePrintConfigs.firstOrNull { it.schoolId == schoolDocId }
            ?: SchoolSignaturePrintConfig(schoolId = schoolDocId)

    fun resolveDocumentSignaturesForPrint(
        documentType: SignatureDocumentType,
        documentDateIso: String = LeaveSubDateUtils.todayIso(),
        schoolDocId: String = activeSchoolDocId,
        className: String = "",
        section: String = "",
        printEnabledOverride: Boolean? = null,
        decodeBitmaps: Boolean = true
    ): ResolvedDocumentSignatures {
        val ctId = if (className.isNotBlank()) classTeacherIdForSection(schoolDocId, className, section) else ""
        val ctName = if (className.isNotBlank()) classTeacherNameForSection(schoolDocId, className, section) else ""
        return SignatureEngine.resolveDocumentSignatures(
            allVersions = schoolSignatures,
            config = signaturePrintConfigForSchool(schoolDocId),
            schoolId = schoolDocId,
            documentType = documentType,
            documentDateIso = documentDateIso,
            classTeacherId = ctId,
            classTeacherName = ctName,
            printEnabledOverride = printEnabledOverride,
            isHindi = phase10HindiLabels,
            decodeBitmaps = decodeBitmaps
        )
    }

    val accessProfile: MemberAccessProfile?
        get() = currentMember?.toAccessProfile()

    val isOwner: Boolean
        get() = if (activeOrg == null) true else OrgAccessEvaluator.isOwner(accessProfile)

    val isAdmin: Boolean
        get() = isOwner

    val canAccessMarksheetRegister: Boolean
        get() = if (activeOrg == null && currentMember == null) {
            true
        } else {
            MarksheetRegisterAccessEvaluator.canViewRegister(accessProfile)
        }

    val needsTeacherProfile: Boolean
        get() = OrgAccessEvaluator.needsTeacherProfileOnboarding(accessProfile)

    val pendingJoinRequestCount: Int
        get() = joinRequests.count { it.status == "pending" }

    fun canView(module: AppModule): Boolean =
        if (activeOrg == null) true else OrgAccessEvaluator.canViewModule(accessProfile, module)

    fun canEdit(module: AppModule): Boolean =
        if (activeOrg == null) true else OrgAccessEvaluator.canEditModule(accessProfile, module)

    fun canManageMembers(): Boolean =
        if (activeOrg == null) true else OrgAccessEvaluator.canManageMembers(accessProfile)

    fun canEditMarkFor(student: StudentEntity, subjectName: String, componentKey: String? = null): Boolean {
        if (activeOrg == null) return true
        val schDocId = schoolDocIdByLongId[student.schoolId].orEmpty()
        val openExams = schoolRecordsByDocId[schDocId]?.openExamsForTeachers ?: TeacherWorkloadAccessEvaluator.ALL_EXAM_KEYS
        return TeacherWorkloadAccessEvaluator.canEditMarks(
            member = accessProfile,
            teacherScope = effectiveOwnTeacherScope,
            schoolDocId = schDocId,
            className = student.className,
            section = student.section,
            subjectName = subjectName,
            openExamKeys = openExams,
            componentKey = componentKey,
            aliasSet = aliasSetForSchool(schDocId)
        )
    }

    val activeSchools: List<SchoolEntity>
        get() = schools.filter { it.active }

    val activeSchool: SchoolEntity
        get() = schools.firstOrNull { it.id == filter.schoolId }
            ?: activeSchools.firstOrNull()
            ?: schools.firstOrNull()
            ?: SchoolEntity(id = 0L, name = AppDatabase.SAMPLE_SCHOOL_NAME)

    fun schoolById(schoolId: Long): SchoolEntity? = schools.firstOrNull { it.id == schoolId }

    val activeSchoolGroups: List<ClassGroupEntity>
        get() = classGroups.filter { it.schoolId == activeSchool.id }.sortedBy { it.sortOrder }

    fun classGroupsForSchool(schoolId: Long): List<ClassGroupEntity> =
        classGroups.filter { it.schoolId == schoolId }.sortedBy { it.sortOrder }

    val activeSchoolClasses: List<SchoolClassEntity>
        get() = schoolClasses.filter { it.schoolId == activeSchool.id }.sortedBy { it.sortOrder }

    fun classesForSchool(schoolId: Long): List<SchoolClassEntity> =
        schoolClasses.filter { it.schoolId == schoolId }.sortedBy { it.sortOrder }

    val activeSchoolClassNames: List<String>
        get() = activeSchoolClasses.map { it.name }

    val effectiveClassName: String
        get() {
            val aliases = aliasSetForSchool(activeSchoolDocId)
            return activeSchoolClasses.firstOrNull { aliases.classesMatch(it.name, filter.className) }?.name
                ?: activeSchoolClasses.firstOrNull()?.name
                ?: aliases.canonicalClassName(filter.className)
        }

    fun classEntityForName(className: String, schoolId: Long = activeSchool.id): SchoolClassEntity? {
        val schDocId = schoolDocIdByLongId[schoolId].orEmpty()
        val aliases = aliasSetForSchool(schDocId)
        return schoolClasses.firstOrNull { it.schoolId == schoolId && aliases.classesMatch(it.name, className) }
    }

    fun subjectsForGroupId(classGroupId: Long): List<SubjectEntity> =
        subjects.filter { it.classGroupId == classGroupId }.sortedBy { it.sortOrder }

    fun subjectsForClass(className: String, schoolId: Long = activeSchool.id): List<String> {
        val schoolClass = classEntityForName(className, schoolId)
        if (schoolClass != null) {
            val configured = subjectsForGroupId(schoolClass.classGroupId).map { it.name }
            if (configured.isNotEmpty()) return configured
            val group = classGroups.firstOrNull { it.id == schoolClass.classGroupId }
            if (group != null && group.templateKey.isNotEmpty()) {
                return DefaultSubjects.forTemplateKey(group.templateKey)
            }
        }
        val canon = aliasSetForSchool(schoolDocIdByLongId[schoolId].orEmpty()).canonicalClassName(className)
        return DefaultSubjects.forTemplateKey(DefaultSchoolTemplate.inferDefaultGroupKeyForClass(canon))
    }

    fun studentCountForSchool(schoolId: Long): Int =
        allStudents.count { it.schoolId == schoolId && !StudentLifecycle.isArchived(it) }

    fun classCountForSchool(schoolId: Long): Int =
        schoolClasses.count { it.schoolId == schoolId }

    fun studentCountForClass(schoolClass: SchoolClassEntity): Int {
        val aliases = aliasSetForSchool(schoolDocIdByLongId[schoolClass.schoolId].orEmpty())
        return allStudents.count {
            it.schoolId == schoolClass.schoolId &&
                !StudentLifecycle.isArchived(it) &&
                (it.classId == schoolClass.id || aliases.classesMatch(it.className, schoolClass.name))
        }
    }

    val sessionStudents: List<StudentEntity>
        get() = allStudents.filter {
            it.schoolId == activeSchool.id && it.session == filter.session && !StudentLifecycle.isArchived(it)
        }

    val filteredStudents: List<StudentEntity>
        get() {
            val aliases = aliasSetForSchool(activeSchoolDocId)
            return sessionStudents
                .filter {
                    aliases.classesMatch(it.className, effectiveClassName) &&
                        aliases.sectionsMatch(it.section, filter.section, effectiveClassName)
                }
                .sortedBy { it.rollNo }
        }

    val selectedStudent: StudentEntity?
        get() = filteredStudents.firstOrNull { it.id == filter.selectedStudentId }
            ?: filteredStudents.firstOrNull()

    val availableSections: List<String>
        get() {
            val aliases = aliasSetForSchool(activeSchoolDocId)
            val fromDb = sessionStudents
                .filter { aliases.classesMatch(it.className, effectiveClassName) }
                .map { aliases.canonicalSectionName(it.section, effectiveClassName).uppercase() }
            return (DefaultSchoolTemplate.defaultSections + fromDb).filter { it.isNotBlank() }.distinct().sorted()
        }

    fun marksMapForStudent(studentId: Long): Map<Pair<String, String>, String> {
        val raw = allMarks
            .asSequence()
            .filter { it.studentId == studentId && it.componentKey in MarkComponent.validKeys }
            .associate { (it.subjectName to it.componentKey) to it.rawValue }
        if (raw.isEmpty()) return raw
        val student = allStudents.firstOrNull { it.id == studentId } ?: return raw
        val schDocId = schoolDocIdByLongId[student.schoolId].orEmpty()
        val aliases = aliasSetForSchool(schDocId)
        if (aliases.aliases.isEmpty()) return raw
        val subs = subjectsForClass(student.className, student.schoolId)
        return aliases.resolveMarksMapWithAliases(raw, subs)
    }

    fun coScholasticMapForStudent(studentId: Long, termNo: Int): Map<String, String> =
        allCoScholastic
            .asSequence()
            .filter { it.studentId == studentId && it.termNo == termNo }
            .associate { it.areaCode to it.grade }

    fun termInfoForStudent(studentId: Long, termNo: Int): TermInfoEntity? =
        allTermInfos.firstOrNull { it.studentId == studentId && it.termNo == termNo }

    fun attendanceForStudent(studentId: Long): AttendanceSummary {
        val student = allStudents.firstOrNull { it.id == studentId }
        val schDocId = student?.let { schoolDocIdByLongId[it.schoolId] } ?: activeSchoolDocId
        val autoFillOn = schoolRecordsByDocId[schDocId]?.autoFillReportAttendance ?: false
        val t1 = termInfoForStudent(studentId, 1)
        val t2 = termInfoForStudent(studentId, 2)
        if (!autoFillOn) {
            return AttendanceSummary(
                t1Present = t1?.daysPresent ?: 0,
                t1Working = t1?.workingDays ?: 0,
                t2Present = t2?.daysPresent ?: 0,
                t2Working = t2?.workingDays ?: 0
            )
        }
        return StudentAttendanceEngine.buildEffectiveAttendanceSummary(
            autoFillSwitchOn = true,
            term1Stored = t1,
            term1ManualFlag = termInfoManualOverrideByStudentTerm[studentId to 1],
            term2Stored = t2,
            term2ManualFlag = termInfoManualOverrideByStudentTerm[studentId to 2],
            term1Daily = computeStudentTermAttendance(studentId, 1),
            term2Daily = computeStudentTermAttendance(studentId, 2)
        )
    }

    fun classGroupKeyForClass(className: String, schoolId: Long = activeSchool.id): String {
        val cls = classEntityForName(className, schoolId) ?: return ""
        val grp = classGroups.firstOrNull { it.id == cls.classGroupId } ?: return ""
        return grp.templateKey.ifBlank { grp.name }
    }

    fun performanceWithRanksForClass(
        schoolId: Long,
        session: String,
        className: String,
        section: String,
        gradingConfig: com.example.domain.AcademicGradingStructureConfig? = null
    ): Map<Long, StudentPerformanceReport> {
        val aliases = aliasSetForSchool(schoolDocIdByLongId[schoolId].orEmpty())
        val subs = subjectsForClass(className, schoolId)
        val groupKey = classGroupKeyForClass(className, schoolId)
        val classStudents = allStudents.filter {
            it.schoolId == schoolId &&
                it.session == session &&
                !StudentLifecycle.isArchived(it) &&
                aliases.classesMatch(it.className, className) &&
                aliases.sectionsMatch(it.section, section, className)
        }
        val rawReports = classStudents.map { st ->
            ReportCalculations.calculateStudentPerformance(
                studentId = st.id,
                subjects = subs,
                marksBySubjectAndKey = marksMapForStudent(st.id),
                passPercent = settings.passPercent,
                gradingConfig = gradingConfig,
                classGroupKey = groupKey
            )
        }
        val ranks = ReportCalculations.calculateClassRanks(rawReports)
        return rawReports.associate { rep ->
            rep.studentId to rep.copy(classRank = ranks[rep.studentId])
        }
    }

    fun allSessionStudentSummaries(): List<StudentDashboardSummary> {
        val students = sessionStudents
        if (students.isEmpty()) return emptyList()

        val school = activeSchool
        val aliases = aliasSetForSchool(activeSchoolDocId)
        val classesOrder = activeSchoolClasses.withIndex().associate { (idx, c) -> c.name.lowercase() to idx }
        val groupById = activeSchoolGroups.associateBy { it.id }

        val grouped = students.groupBy {
            val c = aliases.canonicalClassName(it.className)
            val s = aliases.canonicalSectionName(it.section, c)
            c.lowercase() to s.uppercase()
        }
        val perfByStudentId = mutableMapOf<Long, StudentPerformanceReport>()
        grouped.forEach { (_, groupStudents) ->
            val repClassName = aliases.canonicalClassName(groupStudents.first().className)
            val subs = subjectsForClass(repClassName, school.id)
            val rawReports = groupStudents.map { st ->
                ReportCalculations.calculateStudentPerformance(
                    studentId = st.id,
                    subjects = subs,
                    marksBySubjectAndKey = marksMapForStudent(st.id),
                    passPercent = settings.passPercent
                )
            }
            val ranks = ReportCalculations.calculateClassRanks(rawReports)
            rawReports.forEach { rep ->
                perfByStudentId[rep.studentId] = rep.copy(classRank = ranks[rep.studentId])
            }
        }

        return students
            .sortedWith(
                compareBy<StudentEntity>(
                    { classesOrder[aliases.canonicalClassName(it.className).lowercase()] ?: Int.MAX_VALUE },
                    { aliases.canonicalClassName(it.className).lowercase() },
                    { aliases.canonicalSectionName(it.section, it.className).uppercase() },
                    { it.rollNo },
                    { it.name.lowercase() }
                )
            )
            .map { st ->
                val perf = perfByStudentId[st.id]
                val hasMarks = perf?.hasAnyAnnualMarks == true
                val status = when {
                    !hasMarks -> StudentAcademicStatus.PENDING
                    perf?.overallResult == ResultStatus.PASS -> StudentAcademicStatus.PASS
                    else -> StudentAcademicStatus.NEEDS_ATTENTION
                }
                val clsEntity = classEntityForName(st.className, school.id)
                val grpLabel = clsEntity?.let { groupById[it.classGroupId]?.shortLabel }.orEmpty()
                StudentDashboardSummary(
                    student = st,
                    schoolName = school.name,
                    classGroupLabel = grpLabel,
                    overallPercent = if (hasMarks) perf?.overallPercentage ?: 0.0 else 0.0,
                    overallGrade = if (hasMarks) perf?.overallGrade ?: "-" else "-",
                    status = status,
                    hasMarks = hasMarks,
                    classRank = if (hasMarks) perf?.classRank else null
                )
            }
    }

    val marksCompletionPercent: Int
        get() {
            val students = sessionStudents
            if (students.isEmpty()) return 0
            val aliases = aliasSetForSchool(activeSchoolDocId)
            val activeKeys = MarkComponent.validKeys
            val compCount = activeKeys.size
            var expectedCells = 0
            var filledCells = 0
            val marksByStudent = allMarks.groupBy { it.studentId }

            students.forEach { st ->
                val subs = subjectsForClass(st.className, st.schoolId)
                expectedCells += subs.size * compCount
                val stMarks = marksByStudent[st.id].orEmpty()
                filledCells += stMarks.count { m ->
                    m.componentKey in activeKeys &&
                        m.rawValue.isNotBlank() &&
                        subs.any { sub -> aliases.subjectsMatch(sub, m.subjectName) }
                }
            }
            if (expectedCells == 0) return 0
            return ((filledCells.toDouble() / expectedCells.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }

    val isBackupOverdue: Boolean
        get() {
            if (settings.lastBackupEpochMs <= 0L) return true
            val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
            return (System.currentTimeMillis() - settings.lastBackupEpochMs) > thirtyDaysMs
        }
}
