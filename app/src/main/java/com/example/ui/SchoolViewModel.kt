package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppDatabase
import com.example.data.ClassGroupEntity
import com.example.data.CoScholasticEntity
import com.example.data.FullBackupData
import com.example.data.LegacyBackupPayload
import com.example.data.LegacyImportTarget
import com.example.data.MarkEntity
import com.example.data.MarkUndoSnapshot
import com.example.data.ReportCardRepository
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.SchoolTemplateSource
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.TermInfoEntity
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudClassGroupItem
import com.example.data.cloud.CloudInviteCode
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CloudMarkRecord
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudTeachersSetupSnapshot
import com.example.data.cloud.CloudSchoolAcademicSnapshot
import com.example.data.cloud.CloudSchoolClassItem
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.CloudSchoolsSnapshot
import com.example.data.cloud.CloudTimetableSnapshot
import com.example.data.cloud.FirestoreProvider
import com.example.data.cloud.MigrationProgress
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.CloudLeavesSubsSnapshot
import com.example.data.cloud.CloudTeacherAttendanceSnapshot
import com.example.data.cloud.CloudStudentAttendanceSnapshot
import com.example.data.cloud.CloudFeesSnapshot
import com.example.data.cloud.CloudCertificatesCashBookEnquirySnapshot
import com.example.data.cloud.CloudExamsStockTransportSnapshot
import com.example.data.cloud.CloudSalarySnapshot
import com.example.data.cloud.CloudSessionBackupSnapshot
import com.example.data.cloud.CloudDiaryBirthdaysSnapshot
import com.example.data.cloud.CloudRemarksPtmGateSnapshot
import com.example.data.cloud.CloudSavedRole
import com.example.data.cloud.CloudSignaturesSnapshot
import com.example.data.cloud.CloudMarksheetRegisterSnapshot
import com.example.data.cloud.MarksheetRegisterRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.FeesRepository
import com.example.data.cloud.CertificatesCashBookEnquiryRepository
import com.example.data.cloud.ExamsStockTransportRepository
import com.example.data.cloud.SalaryRepository
import com.example.data.cloud.SessionPromotionAndBackupRepository
import com.example.data.cloud.DiaryAndBirthdaysRepository
import com.example.data.cloud.RemarksPtmGateRepository
import com.example.data.cloud.SignatureRepository
import com.example.data.cloud.StableDocId
import com.example.data.cloud.TermAttendanceRecalcItem
import com.example.data.cloud.TimetableRepository
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.AppModule
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookSettingsConfig
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EntityLookup
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatingRecord
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.SalaryAccessEvaluator
import com.example.domain.TodayHomeEngine
import com.example.domain.SessionBackupAccessEvaluator
import com.example.domain.BackupExportLogRecord
import com.example.domain.BackupReminderEngine
import com.example.domain.BackupReminderStatus
import com.example.domain.BulkImportLogRecord
import com.example.domain.PromotionRecord
import com.example.domain.SchoolClassOrderConfig
import com.example.domain.SessionTransitionRecord
import com.example.domain.TodayHomePermissions
import com.example.domain.TodayHomeSnapshot
import com.example.domain.SalaryAuditLogRecord
import com.example.domain.SalaryMonthLockRecord
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryRuleConfig
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryEngine
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.StockEngine
import com.example.domain.StockItemSummary
import com.example.domain.StockTransactionRecord
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportSettingsConfig
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.BirthdaySummaryBundle
import com.example.domain.BirthdayWishRecord
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.ClassDiaryHistoryRecord
import com.example.domain.DiaryMissingClassSection
import com.example.domain.DiaryBirthdayAccessEvaluator
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.SchoolBirthdayConfig
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.GatePassRecord
import com.example.domain.ParentMeetingRecord
import com.example.domain.RemarksGateAccessEvaluator
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.TodayGateSummary
import com.example.domain.SchoolRemarkCategoryConfig
import com.example.domain.StudentRemarkRecord
import com.example.domain.VisitorEntryRecord
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SchoolSignaturePrintConfig
import com.example.domain.SchoolSignatureVersion
import com.example.domain.SignatureDocumentType
import com.example.domain.SignatureEngine
import com.example.domain.SignatureSlot
import com.example.domain.AssignmentWarning
import com.example.domain.AttendanceConflictNotice
import com.example.domain.AttendanceSummary
import com.example.domain.AuthorDisplayHelper
import com.example.domain.AutoGenerateConfig
import com.example.domain.AutoGenerateEngine
import com.example.domain.AutoGenerateProgress
import com.example.domain.AutoGenerateResult
import com.example.domain.ClassReportReadinessResult
import com.example.domain.ClassSectionAssignment
import com.example.domain.DayOfWeekCode
import com.example.domain.DefaultSchoolTemplate
import com.example.domain.DefaultSubjects
import com.example.domain.EntityDeletionAnalyzer
import com.example.domain.ExamType
import com.example.domain.LeaveReason
import com.example.domain.LeaveStatus
import com.example.domain.LocalPendingMarkEdit
import com.example.domain.LocalPendingLeaveSubEdit
import com.example.domain.LocalPendingTimetableEdit
import com.example.domain.MarkComponent
import com.example.domain.MarkConflictNotice
import com.example.domain.MarkValidationResult
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.NameAliasResolver
import com.example.domain.NameAliasSet
import com.example.domain.OfflineSyncEngine
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgRole
import com.example.domain.PendingMarksEngine
import com.example.domain.PendingMarksExamSummary
import com.example.domain.PendingMarksItem
import com.example.domain.TeacherSetupValidator
import com.example.domain.LeaveSubConflictNotice
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.RenameTargetType
import com.example.domain.ReportCalculations
import com.example.domain.ReportReadinessEngine
import com.example.domain.ReportType
import com.example.domain.ResultAnalysisAccessEvaluator
import com.example.domain.ResultStatus
import com.example.domain.SchoolAcademicBundleForPending
import com.example.domain.SchoolPeriodStructure
import com.example.domain.ServerMarkObservation
import com.example.domain.SlipLayoutMode
import com.example.domain.StudentPerformanceReport
import com.example.domain.SubjectRule
import com.example.domain.SubstituteCandidate
import com.example.domain.SubstitutionEngine
import com.example.domain.SubstitutionNeedItem
import com.example.domain.SubstitutionRecord
import com.example.domain.SyncStatus
import com.example.domain.SyncUiState
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherAttendanceEngine
import com.example.domain.TeacherAttendanceRecord
import com.example.domain.TeacherAttendanceStatus
import com.example.domain.TeacherDailyAttendanceRow
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherMonthlyAttendanceSummaryRow
import com.example.domain.TeacherMyDayEngine
import com.example.domain.TeacherMyDaySummary
import com.example.domain.TeacherProfile
import com.example.domain.TeacherWorkloadReportRow
import com.example.domain.TeacherWorkloadSummary
import com.example.domain.TimetableCell
import com.example.domain.TimetableConflictNotice
import com.example.domain.TimetableEngine
import com.example.domain.TimetableHardConflict
import com.example.domain.TimetableUndoSnapshot
import com.example.domain.WorkloadReportEngine
import com.example.domain.WorkloadReportPeriodMode
import com.example.domain.DayCalendarStatus
import com.example.domain.EffectiveTermAttendance
import com.example.domain.LowAttendanceStudentRow
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.domain.SchoolTodayAttendanceSummary
import com.example.domain.SectionDailyAttendanceStatus
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentRangeAttendanceSummaryRow
import com.example.domain.StudentTermAttendanceComputation
import com.example.domain.WorkingDayExceptionEntry
import com.example.domain.FeeAuditLogRecord
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeMessageSentLog
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.HomeDailyPermissions
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.HomeDailyWorkSnapshot
import com.example.domain.FeeAccessEvaluator
import com.example.domain.SchoolNoticeRecord
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentFeeOverride
import com.example.util.BackupAndCsvManager
import com.example.util.ClassTimetablePrintBundle
import com.example.util.DailyAttendancePdfBundle
import com.example.util.LowAttendancePdfBundle
import com.example.util.MarksCsvIssue
import com.example.util.MasterClassSectionRow
import com.example.util.MasterTimetablePrintBundle
import com.example.util.MonthlyRegisterPdfBundle
import com.example.util.OperationType
import com.example.util.ParsedBackupResult
import com.example.util.PdfExportHelper
import com.example.util.PdfReportGenerator
import com.example.util.StudentAttendancePdfGenerator
import com.example.util.StudentReportBundle
import com.example.util.StudentSummaryRangePdfBundle
import com.example.util.SubstitutionPdfGenerator
import com.example.util.SubstitutionSlipPrintBundle
import com.example.util.TeacherAttendanceMonthlyPrintBundle
import com.example.util.TeacherAttendancePdfGenerator
import com.example.util.TeacherTimetablePrintBundle
import com.example.util.TimetablePdfGenerator
import com.example.util.TimetablePrintOrientation
import com.example.util.WorkloadReportPdfGenerator
import com.example.util.WorkloadReportPrintBundle
import com.example.util.MembersActionErrorDialogState
import com.example.util.buildMembersActionErrorDialogState
import com.example.util.buildSyncErrorDetails
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import java.io.File
import java.util.UUID

// State models and SchoolUiState moved to SchoolUiState.kt & SchoolUiStateExtensions.kt (pure restructure, zero API change).


@OptIn(ExperimentalCoroutinesApi::class)
class SchoolViewModel(
    internal val appContext: Application,
    val orgId: String,
    internal val currentUserId: String,
    internal val orgRepo: OrgCloudRepository,
    internal val academicRepo: OrgAcademicRepository,
    internal val teachersSetupRepo: TeachersAndSetupRepository,
    internal val timetableRepo: TimetableRepository,
    internal val leavesSubsRepo: LeavesAndSubstitutionsRepository,
    internal val teacherAttendanceRepo: TeacherAttendanceAndScopeRepository,
    internal val studentAttendanceRepo: StudentAttendanceRepository,
    internal val localRepo: ReportCardRepository,
    internal val connectivityMonitor: NetworkConnectivityMonitor,
    internal val offlinePrefs: OfflinePrefsStore,
    internal val phase9Repo: FeesRepository = FeesRepository(orgRepo),
    internal val phase10Repo: CertificatesCashBookEnquiryRepository = CertificatesCashBookEnquiryRepository(orgRepo),
    internal val phase11Repo: ExamsStockTransportRepository = ExamsStockTransportRepository(orgRepo),
    internal val phase12Repo: SalaryRepository = SalaryRepository(orgRepo),
    internal val phase14Repo: SessionPromotionAndBackupRepository = SessionPromotionAndBackupRepository(orgRepo),
    internal val phase18Repo: DiaryAndBirthdaysRepository = DiaryAndBirthdaysRepository(orgRepo),
    internal val phase19Repo: RemarksPtmGateRepository = RemarksPtmGateRepository(orgRepo),
    internal val signatureRepo: SignatureRepository = SignatureRepository(orgRepo),
    internal val marksheetRepo: MarksheetRegisterRepository = MarksheetRegisterRepository(orgRepo),
    internal val studentInfoRepo: com.example.data.cloud.StudentInfoCloudRepository =
        com.example.data.cloud.StudentInfoCloudRepository(orgRepo),
    internal val stockCatalogRepo: com.example.data.cloud.StockCatalogRepository =
        com.example.data.cloud.StockCatalogRepository(orgRepo),
    internal val studentDocRepo: com.example.data.cloud.StudentDocumentRepository =
        com.example.data.cloud.StudentDocumentRepository(orgRepo),
    internal val privacyDpdpRepo: com.example.data.cloud.PrivacyDpdpRepository =
        com.example.data.cloud.PrivacyDpdpRepository(orgRepo),
    internal val curriculumRepo: com.example.data.cloud.CurriculumRepository =
        com.example.data.cloud.CurriculumRepository(orgRepo),
    internal val libraryRepo: com.example.data.cloud.LibraryRepository =
        com.example.data.cloud.LibraryRepository(orgRepo),
    private val startCloudObservers: Boolean = true,
    initialUiStateForTest: SchoolUiState? = null
) : ViewModel() {

    internal val feesRepo: FeesRepository get() = phase9Repo
    internal val officeOpsRepo: CertificatesCashBookEnquiryRepository get() = phase10Repo
    internal val campusOpsRepo: ExamsStockTransportRepository get() = phase11Repo
    internal val salaryRepo: SalaryRepository get() = phase12Repo
    internal val sessionBackupRepo: SessionPromotionAndBackupRepository get() = phase14Repo
    internal val diaryBirthdaysRepo: DiaryAndBirthdaysRepository get() = phase18Repo
    internal val remarksPtmGateRepo: RemarksPtmGateRepository get() = phase19Repo
    internal val parentLinkRepo: com.example.data.cloud.ParentLinkRepository =
        com.example.data.cloud.ParentLinkRepository(orgRepo)
    internal val childSummaryPublisher: com.example.data.cloud.ChildSummaryPublisher =
        com.example.data.cloud.ChildSummaryPublisher(
            writer = com.example.data.cloud.FirestoreChildSummaryBatchWriter { orgRepo.db },
            scope = viewModelScope,
            onQuietFailure = { msg -> feedbackController.showInfo(msg) }
        )
    val parentSyncProgress: StateFlow<com.example.data.cloud.ParentSyncProgress>
        get() = childSummaryPublisher.syncProgress
    val childSummaryDiagnostics: StateFlow<Map<String, com.example.data.cloud.ChildSummaryChildDiagnostics>>
        get() = childSummaryPublisher.childDiagnostics
    internal val _childLinkStates = MutableStateFlow<Map<String, com.example.domain.ChildParentLinkState>>(emptyMap())
    val childLinkStates: StateFlow<Map<String, com.example.domain.ChildParentLinkState>> = _childLinkStates.asStateFlow()
    internal val _childLinkLoadingKeys = MutableStateFlow<Set<String>>(emptySet())
    val childLinkLoadingKeys: StateFlow<Set<String>> = _childLinkLoadingKeys.asStateFlow()

    internal val driverLinkRepo: com.example.data.cloud.DriverLinkRepository =
        com.example.data.cloud.DriverLinkRepository(orgRepo)
    internal val busSummaryPublisher: com.example.data.cloud.BusSummaryPublisher =
        com.example.data.cloud.BusSummaryPublisher(
            writer = com.example.data.cloud.FirestoreBusSummaryBatchWriter { orgRepo.db },
            scope = viewModelScope,
            onQuietFailure = { msg -> feedbackController.showInfo(msg) }
        )
    val busSummaryDiagnostics: StateFlow<Map<String, com.example.data.cloud.BusSummaryBusDiagnostics>>
        get() = busSummaryPublisher.busDiagnostics
    internal val busViewerPublisher: com.example.data.cloud.BusViewerPublisher =
        com.example.data.cloud.BusViewerPublisher(
            writer = com.example.data.cloud.FirestoreBusViewerBatchWriter { orgRepo.db },
            scope = viewModelScope,
            onQuietFailure = { msg -> feedbackController.showInfo(msg) }
        )
    val busViewerDiagnostics: StateFlow<Map<String, com.example.data.cloud.BusViewerPublishDiagnostics>>
        get() = busViewerPublisher.viewerDiagnostics
    internal val busRoutePublisher: com.example.data.cloud.BusRoutePublisher =
        com.example.data.cloud.BusRoutePublisher(
            writer = com.example.data.cloud.FirestoreBusRouteBatchWriter { orgRepo.db },
            scope = viewModelScope,
            onQuietFailure = { msg -> feedbackController.showInfo(msg) }
        )
    val busRouteDiagnostics: StateFlow<Map<String, com.example.data.cloud.BusRoutePublishDiagnostics>>
        get() = busRoutePublisher.routeDiagnostics
    internal val _busLinkStates = MutableStateFlow<Map<String, com.example.domain.BusDriverLinkState>>(emptyMap())
    val busLinkStates: StateFlow<Map<String, com.example.domain.BusDriverLinkState>> = _busLinkStates.asStateFlow()
    internal val _busLinkLoadingKeys = MutableStateFlow<Set<String>>(emptySet())
    val busLinkLoadingKeys: StateFlow<Set<String>> = _busLinkLoadingKeys.asStateFlow()
    internal val _busLiveSnapshots = MutableStateFlow<Map<String, com.example.domain.BusLiveSnapshot?>>(emptyMap())
    val busLiveSnapshots: StateFlow<Map<String, com.example.domain.BusLiveSnapshot?>> = _busLiveSnapshots.asStateFlow()
    internal val _busLiveCheckedAtMs = MutableStateFlow<Map<String, Long>>(emptyMap())
    val busLiveCheckedAtMs: StateFlow<Map<String, Long>> = _busLiveCheckedAtMs.asStateFlow()
    internal val _busLiveLoadingKeys = MutableStateFlow<Set<String>>(emptySet())
    val busLiveLoadingKeys: StateFlow<Set<String>> = _busLiveLoadingKeys.asStateFlow()

    // M14: Transport Plan (per-vehicle entitlements) — isolated StateFlows, zero disruption to SchoolPlanTier
    internal val transportPlanRepo: com.example.data.cloud.TransportPlanRepository =
        com.example.data.cloud.TransportPlanRepository(orgRepo)
    internal val _transportPlan = MutableStateFlow<com.example.domain.TransportPlanDocument?>(null)
    val transportPlan: StateFlow<com.example.domain.TransportPlanDocument?> = _transportPlan.asStateFlow()
    internal val _transportPlanRequest = MutableStateFlow<com.example.domain.TransportPlanRequestDocument?>(null)
    val transportPlanRequest: StateFlow<com.example.domain.TransportPlanRequestDocument?> = _transportPlanRequest.asStateFlow()
    internal val _isSubmittingTransportPlanRequest = MutableStateFlow(false)
    val isSubmittingTransportPlanRequest: StateFlow<Boolean> = _isSubmittingTransportPlanRequest.asStateFlow()
    val transportPlanPricing: StateFlow<com.example.domain.TransportPlanPricingConfig> by lazy {
        _remoteAdsConfig
            .map { com.example.domain.TransportPlanPricingConfig.fromRemoteAdsConfig(it) }
            .stateIn(
                scope = viewModelScope,
                started = kotlinx.coroutines.flow.SharingStarted.Eagerly,
                initialValue = com.example.domain.TransportPlanPricingConfig()
            )
    }

    internal val studentLeavingRepo: com.example.data.cloud.StudentLeavingRepository =
        com.example.data.cloud.StudentLeavingRepository(
            orgRepo = orgRepo,
            sideEffects = com.example.domain.LeavingSideEffects(
                listOf(
                    com.example.domain.NoOpTransportQrTokenRevoker,
                    com.example.data.cloud.FirestoreParentLinkAccessUpdater(parentLinkRepo),
                    com.example.data.cloud.FirestoreChildSummaryDeactivator(parentLinkRepo) { ctx ->
                        val st = uiState.value.allStudents.firstOrNull {
                            uiState.value.studentDocIdFor(it.id) == ctx.studentDocId
                        } ?: return@FirestoreChildSummaryDeactivator null
                        val leftStudent = st.copy(
                            status = com.example.domain.StudentLifecycle.STATUS_LEFT,
                            leftDate = ctx.leftDateIso
                        )
                        val patchedState = uiState.value.copy(
                            allStudents = uiState.value.allStudents.map { if (it.id == st.id) leftStudent else it }
                        )
                        if (st.usesTransport) {
                            busViewerPublisher.clearChildGuardianCache(ctx.studentDocId)
                            publishBusSummaryImmediateForStudentChange(
                                schoolDocId = ctx.schoolDocId,
                                affectedStudents = listOf(st),
                                trigger = com.example.domain.BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE,
                                stateOverride = patchedState
                            )
                            publishBusViewersImmediateForStudentChange(
                                schoolDocId = ctx.schoolDocId,
                                affectedStudents = listOf(st),
                                trigger = com.example.domain.BusViewerTrigger.STUDENT_LEFT_OR_ARCHIVE,
                                stateOverride = patchedState
                            )
                        }
                        val leftSummary = buildChildSummarySnapshot(
                            student = leftStudent,
                            studentDocId = ctx.studentDocId,
                            schoolDocId = ctx.schoolDocId,
                            state = patchedState,
                            nowMs = ctx.triggeredAtMs
                        )
                        childSummaryPublisher.recordExternalTrigger(
                            childKey = ctx.studentDocId,
                            trigger = com.example.domain.ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN,
                            outcome = "LEFT",
                            publishedAtMs = ctx.triggeredAtMs,
                            documentBytes = leftSummary.estimatedBytes,
                            truncated = leftSummary.truncated,
                            timestampMs = ctx.triggeredAtMs
                        )
                        leftSummary
                    }
                )
            )
        )

    internal val moduleDemandRegistry: ModuleDemandRegistry = ModuleDemandRegistry(scope = viewModelScope)
    internal val _loadedModules = MutableStateFlow<Set<ModuleKey>>(emptySet())

    fun acquireModules(vararg modules: ModuleKey) {
        moduleDemandRegistry.acquire(*modules)
    }

    fun releaseModules(vararg modules: ModuleKey) {
        moduleDemandRegistry.release(*modules)
    }

    internal fun markModulesLoaded(vararg modules: ModuleKey) {
        if (modules.isEmpty()) return
        val current = _loadedModules.value
        val next = current + modules
        if (next.size != current.size) {
            _loadedModules.value = next
        }
    }

    internal suspend fun <T> withModuleDemandAndReady(
        vararg modules: ModuleKey,
        timeoutMs: Long = 1_500L,
        block: suspend () -> T
    ): T {
        if (modules.isEmpty()) return block()
        return moduleDemandRegistry.withDemand(*modules) {
            if (startCloudObservers && _testUiStateOverride.value == null) {
                val required = modules.toSet()
                if (!required.all { it in _loadedModules.value }) {
                    withTimeoutOrNull(timeoutMs) {
                        _loadedModules.first { loaded -> required.all { it in loaded } }
                    }
                    // Give uiState combine one dispatch turn to reflect the newly collected snapshot
                    yield()
                }
            }
            block()
        }
    }

    private val _testUiStateOverride = MutableStateFlow(initialUiStateForTest)

    internal fun setUiStateForTest(state: SchoolUiState?) {
        _testUiStateOverride.value = state
    }

    internal val _filter = MutableStateFlow(FilterSelection())
    internal val _lastUndo = MutableStateFlow<MarkUndoSnapshot?>(null)
    internal val _isInitialized = MutableStateFlow(false)
    internal val _membershipRevoked = MutableStateFlow(false)
    internal val _markConflicts = MutableStateFlow<List<MarkConflictNotice>>(emptyList())
    internal val _timetableConflicts = MutableStateFlow<List<TimetableConflictNotice>>(emptyList())
    internal val _leaveSubConflicts = MutableStateFlow<List<LeaveSubConflictNotice>>(emptyList())
    internal val _observerRestartTick = MutableStateFlow(0)

    internal val _propagationState = MutableStateFlow(PropagationProgressState())
    val propagationState: StateFlow<PropagationProgressState> = _propagationState.asStateFlow()

    internal fun currentMarksByDocId(): Map<String, CloudMarkRecord> =
        _academicSnapshot.value.marks.associateBy { it.docId }

    internal val _pdfState = MutableStateFlow(PdfPreviewState())
    val pdfState: StateFlow<PdfPreviewState> = _pdfState.asStateFlow()

    internal val _timetablePdfState = MutableStateFlow(TimetablePdfPreviewState())
    val timetablePdfState: StateFlow<TimetablePdfPreviewState> = _timetablePdfState.asStateFlow()

    internal val _autoGenerateProgress = MutableStateFlow(AutoGenerateProgress())
    val autoGenerateProgress: StateFlow<AutoGenerateProgress> = _autoGenerateProgress.asStateFlow()

    internal val _autoGenerateResult = MutableStateFlow<AutoGenerateResult?>(null)
    val autoGenerateResult: StateFlow<AutoGenerateResult?> = _autoGenerateResult.asStateFlow()

    internal var autoGenerateJob: Job? = null
    internal val autoGenerateCancelFlag = AtomicBoolean(false)

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    val feedbackController: com.example.ui.feedback.FeedbackController =
        com.example.ui.feedback.FeedbackController(scope = viewModelScope)

    internal val _pendingImportBackup = MutableStateFlow<FullBackupData?>(null)
    val pendingImportBackup: StateFlow<FullBackupData?> = _pendingImportBackup.asStateFlow()

    internal val _pendingLegacyBackup = MutableStateFlow<LegacyBackupPayload?>(null)
    val pendingLegacyBackup: StateFlow<LegacyBackupPayload?> = _pendingLegacyBackup.asStateFlow()

    internal val _pendingMarksCsvImport = MutableStateFlow<MarksCsvImportPreview?>(null)
    val pendingMarksCsvImport: StateFlow<MarksCsvImportPreview?> = _pendingMarksCsvImport.asStateFlow()

    internal val _migrationProgress = MutableStateFlow(MigrationProgress())
    val migrationProgress: StateFlow<MigrationProgress> = _migrationProgress.asStateFlow()

    internal val _deleteOrgBackupExported = MutableStateFlow(false)
    val deleteOrgBackupExported: StateFlow<Boolean> = _deleteOrgBackupExported.asStateFlow()

    internal val _deleteOrgState = MutableStateFlow(DeleteOrgUiState())
    val deleteOrgState: StateFlow<DeleteOrgUiState> = _deleteOrgState.asStateFlow()

    internal val _membersActionErrorDialog = MutableStateFlow<MembersActionErrorDialogState?>(null)
    val membersActionErrorDialog: StateFlow<MembersActionErrorDialogState?> = _membersActionErrorDialog.asStateFlow()

    fun showMembersActionErrorDialog(dialog: MembersActionErrorDialogState) {
        _membersActionErrorDialog.value = dialog
    }

    fun dismissMembersActionErrorDialog() {
        _membersActionErrorDialog.value = null
        _testUiStateOverride.value = _testUiStateOverride.value?.copy(membersActionErrorDialog = null)
    }

    internal val _orgState = MutableStateFlow<CloudOrganisation?>(null)
    internal val _ownMember = MutableStateFlow<CloudMember?>(null)
    internal val _schoolsSnapshot = MutableStateFlow(CloudSchoolsSnapshot())
    internal val _academicSnapshot = MutableStateFlow(CloudSchoolAcademicSnapshot())
    internal val _teachersSetupSnapshot = MutableStateFlow(CloudTeachersSetupSnapshot())
    internal val _timetableSnapshot = MutableStateFlow(CloudTimetableSnapshot())
    internal val _leavesSubsSnapshot = MutableStateFlow(CloudLeavesSubsSnapshot())
    internal val _teacherAttendanceSnapshot = MutableStateFlow(CloudTeacherAttendanceSnapshot())
    internal val _studentAttendanceSnapshot = MutableStateFlow(CloudStudentAttendanceSnapshot())
    internal val _phase9Snapshot = MutableStateFlow(CloudFeesSnapshot())
    internal val _phase10Snapshot = MutableStateFlow(CloudCertificatesCashBookEnquirySnapshot())
    internal val _phase11Snapshot = MutableStateFlow(CloudExamsStockTransportSnapshot())
    internal val _phase12Snapshot = MutableStateFlow(CloudSalarySnapshot())
    internal val _phase14Snapshot = MutableStateFlow(CloudSessionBackupSnapshot())
    internal val _phase18Snapshot = MutableStateFlow(CloudDiaryBirthdaysSnapshot())
    internal val _phase19Snapshot = MutableStateFlow(CloudRemarksPtmGateSnapshot())
    internal val _signaturesSnapshot = MutableStateFlow(CloudSignaturesSnapshot())
    internal val _marksheetRegisterSnapshot = MutableStateFlow(CloudMarksheetRegisterSnapshot())
    internal val _reportPrintSignaturesOverride = MutableStateFlow<Boolean?>(null)
    val reportPrintSignaturesOverride: StateFlow<Boolean?> = _reportPrintSignaturesOverride.asStateFlow()

    fun setReportPrintSignaturesOverride(enabled: Boolean?) {
        _reportPrintSignaturesOverride.value = enabled
    }

    internal val _phase10HindiLabels = MutableStateFlow(offlinePrefs.getHindiLabelsEnabled())
    internal val _firstTimeGuideSkipped = MutableStateFlow(offlinePrefs.isFirstTimeGuideSkipped(currentUserId, orgId))
    internal val _attendanceConflicts = MutableStateFlow<List<AttendanceConflictNotice>>(emptyList())
    internal val _multiSchoolPendingBundles = MutableStateFlow<List<SchoolAcademicBundleForPending>>(emptyList())
    internal val _orgMembers = MutableStateFlow<List<CloudMember>>(emptyList())
    internal val _joinRequests = MutableStateFlow<List<CloudJoinRequest>>(emptyList())
    internal val _inviteCodes = MutableStateFlow<List<CloudInviteCode>>(emptyList())
    internal val _savedRoles = MutableStateFlow<List<CloudSavedRole>>(emptyList())
    internal val _auditLogs = MutableStateFlow<List<CloudAuditLog>>(emptyList())
    internal val _deletedUserUids = MutableStateFlow<Set<String>>(emptySet())
    internal val _paginationAndHistory = MutableStateFlow(PaginationAndHistoryState())
    internal val inFlightStudentAttendanceMonths: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val inFlightStudentAttendanceSessions: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val inFlightTeacherAttendanceMonths: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val _isOnline = MutableStateFlow(connectivityMonitor.isCurrentlyOnline())

    // Phase 16A/16B: Ads with Ad-Free Time & School Subscription (isolated StateFlows; zero disruption to SchoolUiState)
    internal val _remoteAdsConfig = MutableStateFlow(com.example.domain.RemoteAdsConfig())
    internal val _serverClockOffsetMs = MutableStateFlow(offlinePrefs.getLastKnownServerOffsetMs())
    internal val _adsClockTickMs = MutableStateFlow(System.currentTimeMillis())
    internal val _localRewardedState = MutableStateFlow(offlinePrefs.loadCachedRewardedAdFreeState(currentUserId, orgId))
    internal val _interstitialFreqState = MutableStateFlow(offlinePrefs.loadInterstitialFrequencyState())
    internal val _debugSubSimulation = MutableStateFlow(
        if (com.example.BuildConfig.DEBUG) offlinePrefs.getDebugSubscriptionSimulation()
        else com.example.domain.DebugSubscriptionSimulation.FOLLOW_SERVER
    )
    internal val _debugBypassInstallGrace = MutableStateFlow(
        if (com.example.BuildConfig.DEBUG) offlinePrefs.getDebugBypassInstallGrace() else false
    )
    internal val _dismissedLapsedNoticeMarkerMs = MutableStateFlow(
        offlinePrefs.getDismissedLapsedNoticeMarker(orgId)
    )
    val dismissedLapsedNoticeMarkerMs: StateFlow<Long> = _dismissedLapsedNoticeMarkerMs.asStateFlow()

    internal val _billingUiState = MutableStateFlow(
        com.example.domain.PlayBillingUiSnapshot(
            hasQueuedOfflineVerification = offlinePrefs.loadPendingPurchaseVerifications(orgId).isNotEmpty()
        )
    )
    val billingUiState: StateFlow<com.example.domain.PlayBillingUiSnapshot> = _billingUiState.asStateFlow()
    internal var playBillingManager: com.example.billing.PlayBillingManager? = null
    internal var lastSelectedBasePlanId: String = ""

    // Task N7: Set C School Plans & active-child count state (0 new listeners)
    internal val _orgPlanDoc = MutableStateFlow(offlinePrefs.getCachedOrgPlanDocument(orgId))
    internal val _otherSchoolsActiveCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    internal val _isRefreshingPlanCount = MutableStateFlow(false)
    val isRefreshingPlanCount: StateFlow<Boolean> = _isRefreshingPlanCount.asStateFlow()
    internal var initialOwnerPlanFetched = false

    // Task 1-KH: On-demand studentInfo state (no persistent Firestore listener)
    internal val _studentInfoByDocId = MutableStateFlow<Map<String, com.example.domain.StudentInfoRecord>>(emptyMap())
    internal val _studentInfoLoadingDocIds = MutableStateFlow<Set<String>>(emptySet())
    internal val _studentInfoLoadedSchools = MutableStateFlow<Set<String>>(emptySet())
    internal val _isBulkLoadingStudentInfo = MutableStateFlow(false)
    internal val _studentInfoSliceFlow = combine(
        _studentInfoByDocId,
        _studentInfoLoadingDocIds,
        _studentInfoLoadedSchools,
        _isBulkLoadingStudentInfo
    ) { byDoc, loadingIds, loadedSchools, isBulk ->
        StudentInfoUiSlice(byDoc, loadingIds, loadedSchools, isBulk)
    }

    // Universal Stock Catalog (lazy listener gated on ModuleKey.STOCK)
    internal val _stockCatalogSnapshot = MutableStateFlow(com.example.data.cloud.CloudStockCatalogSnapshot())

    // Student Document Tracker (M10 — on-demand cache; zero persistent listeners)
    internal val _documentTypesBySchool = MutableStateFlow<Map<String, List<com.example.domain.DocumentTypeConfig>>>(emptyMap())
    internal val _studentDocumentsByDocId = MutableStateFlow<Map<String, com.example.domain.StudentDocumentsRecord>>(emptyMap())
    internal val _studentDocumentsLoadedSchools = MutableStateFlow<Set<String>>(emptySet())
    internal val _isLoadingStudentDocuments = MutableStateFlow(false)

    // Privacy & DPDP Readiness (M6 — on-demand cache; zero persistent listeners)
    internal val _privacyProfileBySchool = MutableStateFlow<Map<String, com.example.domain.SchoolPrivacyProfile>>(emptyMap())
    internal val _retentionSettingsBySchool = MutableStateFlow<Map<String, com.example.domain.SchoolRetentionSettings>>(emptyMap())
    internal val _consentRecordsByStudentId = MutableStateFlow<Map<String, com.example.domain.StudentConsentRecord>>(emptyMap())
    internal val _consentRecordsLoadedSchools = MutableStateFlow<Set<String>>(emptySet())
    internal val _dataRequestsBySchool = MutableStateFlow<Map<String, List<com.example.domain.DataPrincipalRequestRecord>>>(emptyMap())
    internal val _incidentLogsBySchool = MutableStateFlow<Map<String, List<com.example.domain.IncidentLogRecord>>>(emptyMap())
    internal val _isLoadingPrivacyHub = MutableStateFlow(false)
    internal val _lastBulkConsentUndo = MutableStateFlow<com.example.domain.BulkConsentUndoSnapshot?>(null)

    private val _privacyDpdpSliceFlow = combine(
        combine(_privacyProfileBySchool, _retentionSettingsBySchool) { p, r -> p to r },
        combine(_consentRecordsByStudentId, _consentRecordsLoadedSchools) { c, loaded -> c to loaded },
        _dataRequestsBySchool,
        _incidentLogsBySchool,
        combine(_isLoadingPrivacyHub, _lastBulkConsentUndo) { loading, undo -> loading to undo }
    ) { (profiles, retentions), (consents, consentLoaded), reqs, incidents, (loading, undo) ->
        PrivacyDpdpUiSlice(
            privacyProfileBySchool = profiles,
            retentionSettingsBySchool = retentions,
            consentRecordsByStudentId = consents,
            consentRecordsLoadedSchools = consentLoaded,
            dataRequestsBySchool = reqs,
            incidentLogsBySchool = incidents,
            isLoadingPrivacyHub = loading,
            lastBulkConsentUndo = undo
        )
    }

    // Curriculum / Syllabus Tracker (M4 — on-demand cache; zero persistent listeners)
    internal val _curriculumPlansBySchool = MutableStateFlow<Map<String, List<com.example.domain.CurriculumPlanRecord>>>(emptyMap())
    internal val _curriculumTemplatesBySchool = MutableStateFlow<Map<String, List<com.example.domain.CurriculumTemplateRecord>>>(emptyMap())
    internal val _curriculumSettingsBySchool = MutableStateFlow<Map<String, com.example.domain.CurriculumThresholdSettings>>(emptyMap())
    internal val _curriculumLoadedSchools = MutableStateFlow<Set<String>>(emptySet())
    internal val _isLoadingCurriculum = MutableStateFlow(false)
    internal val _lastCurriculumUndo = MutableStateFlow<CurriculumChapterUndoSnapshot?>(null)

    private val _curriculumSliceFlow = combine(
        combine(_curriculumPlansBySchool, _curriculumTemplatesBySchool) { p, t -> p to t },
        combine(_curriculumSettingsBySchool, _curriculumLoadedSchools) { s, loaded -> s to loaded },
        combine(_isLoadingCurriculum, _lastCurriculumUndo) { loading, undo -> loading to undo }
    ) { (plans, templates), (settings, loaded), (loading, undo) ->
        CurriculumUiSlice(
            plansBySchool = plans,
            templatesBySchool = templates,
            settingsBySchool = settings,
            loadedSchools = loaded,
            isLoading = loading,
            lastUndo = undo
        )
    }

    // Universal Library Module (M5 — on-demand cache; zero persistent listeners)
    internal val _libraryBooksBySchool = MutableStateFlow<Map<String, List<com.example.domain.LibraryBookRecord>>>(emptyMap())
    internal val _libraryLoansBySchool = MutableStateFlow<Map<String, List<com.example.domain.LibraryLoanRecord>>>(emptyMap())
    internal val _librarySettingsBySchool = MutableStateFlow<Map<String, com.example.domain.LibrarySettingsRecord>>(emptyMap())
    internal val _libraryLoadedSchools = MutableStateFlow<Set<String>>(emptySet())
    internal val _isLoadingLibrary = MutableStateFlow(false)

    private val _librarySliceFlow = combine(
        combine(_libraryBooksBySchool, _libraryLoansBySchool) { b, l -> b to l },
        combine(_librarySettingsBySchool, _libraryLoadedSchools) { s, loaded -> s to loaded },
        _isLoadingLibrary
    ) { (books, loans), (settings, loaded), loading ->
        LibraryUiSlice(
            booksBySchool = books,
            loansBySchool = loans,
            settingsBySchool = settings,
            loadedSchools = loaded,
            isLoading = loading
        )
    }

    internal val _stockAndDocsSliceFlow = combine(
        _studentInfoSliceFlow,
        _stockCatalogSnapshot,
        combine(_documentTypesBySchool, _studentDocumentsByDocId) { t, d -> t to d },
        combine(_studentDocumentsLoadedSchools, _isLoadingStudentDocuments) { loaded, loading -> loaded to loading },
        combine(_privacyDpdpSliceFlow, combine(_curriculumSliceFlow, _librarySliceFlow) { c, lib -> c to lib }) { p, cLib -> p to cLib }
    ) { stuInfo, stockSnap, (docTypes, stuDocs), (docLoadedSchools, docLoading), (privacySlice, curriculumLibPair) ->
        StudentInfoStockDocsSlice(
            studentInfo = stuInfo,
            stockCatalog = stockSnap,
            documentTypesBySchool = docTypes,
            studentDocumentsByDocId = stuDocs,
            studentDocumentsLoadedSchools = docLoadedSchools,
            isLoadingStudentDocuments = docLoading,
            privacyDpdp = privacySlice,
            curriculum = curriculumLibPair.first,
            library = curriculumLibPair.second
        )
    }

    private val _adsControlFlow = combine(
        _remoteAdsConfig,
        _serverClockOffsetMs,
        _adsClockTickMs,
        _debugSubSimulation,
        _debugBypassInstallGrace
    ) { remoteCfg, offsetMs, tickMs, debugSim, debugBypass ->
        AdsControlSnapshot(remoteCfg, offsetMs, tickMs, debugSim, debugBypass)
    }

    private val _planCountFlow = combine(
        _academicSnapshot,
        _schoolsSnapshot,
        _filter,
        _phase10Snapshot,
        _otherSchoolsActiveCounts
    ) { academicSnap, schoolsSnap, filter, phase10, otherCounts ->
        val schools = schoolsSnap.schools
        val resolvedSchool = schools.firstOrNull { it.stableId == filter.schoolId }
            ?: schools.firstOrNull { it.active }
            ?: schools.firstOrNull()
        val activeSchoolDocId = resolvedSchool?.docId.orEmpty()
        val session = filter.session.ifBlank { _orgState.value?.settings?.currentSession.orEmpty() }
        val studentDocMap = academicSnap.students.associate { it.entity.id to it.docId }
        val activeSchoolCount = com.example.domain.SchoolPlanEngine.countActiveStudentsInSession(
            students = academicSnap.students.map { it.entity },
            currentSession = session,
            studentDocIdByLongId = studentDocMap,
            certificates = phase10.certificates,
            schoolDocId = activeSchoolDocId.takeIf { it.isNotBlank() }
        )
        val extraCount = otherCounts
            .filterKeys { it != activeSchoolDocId }
            .values
            .sum()
        activeSchoolCount + extraCount
    }

    val orgPlanStatus: StateFlow<com.example.domain.OrgPlanStatusSnapshot> = combine(
        _orgPlanDoc,
        _orgState,
        _planCountFlow,
        _adsControlFlow,
        _testUiStateOverride
    ) { planDoc, org, liveCount, ctrl, testOverride ->
        val serverNow = offlinePrefs.resolveTrustedServerNowMs(ctrl.tickMs, ctrl.offsetMs)
        val baseSub = org?.subscription?.toDomain() ?: offlinePrefs.getCachedOrgSubscription(orgId)
        val orgCreatedMs = org?.createdAt?.toDate()?.time
        val isCachedFallback = planDoc != null && !_isOnline.value
        val effectiveCount = if (testOverride != null) {
            val overrideSession = testOverride.filter.session
            val overrideSchoolDocId = testOverride.activeSchoolDocId
            com.example.domain.SchoolPlanEngine.countActiveStudentsInSession(
                students = testOverride.allStudents.filter { it.schoolId == testOverride.activeSchool.id },
                currentSession = overrideSession,
                studentDocIdByLongId = testOverride.studentDocIdByLongId,
                certificates = testOverride.schoolCertificates,
                schoolDocId = overrideSchoolDocId.takeIf { it.isNotBlank() }
            )
        } else {
            liveCount
        }
        val countedAtMs = planDoc?.countedAtMs?.takeIf { it > 0L } ?: serverNow
        val evaluated = com.example.domain.SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = planDoc,
            orgSubscription = baseSub,
            orgCreatedAtMs = orgCreatedMs,
            activeChildCount = effectiveCount,
            countedAtMs = countedAtMs,
            isCachedFallback = isCachedFallback,
            remoteConfig = ctrl.remoteCfg,
            nowMs = serverNow
        )
        if (com.example.BuildConfig.DEBUG && ctrl.debugSim == com.example.domain.DebugSubscriptionSimulation.FORCE_FREE) {
            evaluated.copy(
                state = com.example.domain.SchoolPlanState.FREE,
                suppressesAllAds = false
            )
        } else {
            evaluated
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = com.example.domain.SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = offlinePrefs.getCachedOrgPlanDocument(orgId),
            orgSubscription = offlinePrefs.getCachedOrgSubscription(orgId),
            orgCreatedAtMs = null,
            activeChildCount = offlinePrefs.getCachedOrgPlanDocument(orgId)?.activeChildCount ?: 0,
            countedAtMs = offlinePrefs.getCachedOrgPlanDocument(orgId)?.countedAtMs ?: 0L,
            isCachedFallback = offlinePrefs.getCachedOrgPlanDocument(orgId) != null,
            remoteConfig = _remoteAdsConfig.value,
            nowMs = offlinePrefs.resolveTrustedServerNowMs()
        )
    )

    private val _adsSdkFlow = combine(
        com.example.ads.AdMobController.canRequestAds,
        com.example.ads.AdMobController.isPrivacyOptionsRequired,
        com.example.ads.AdMobController.isRewardedLoading,
        _localRewardedState,
        _interstitialFreqState
    ) { canReq, privacyReq, rewardedLoading, localRewarded, interstitialFreq ->
        AdsSdkSnapshot(canReq, privacyReq, rewardedLoading, localRewarded, interstitialFreq)
    }

    val adsUiState: StateFlow<AdsUiState> = combine(
        _orgState,
        _ownMember,
        combine(_isOnline, orgPlanStatus) { online, plan -> online to plan },
        _adsControlFlow,
        _adsSdkFlow
    ) { org, member, (online, planStatus), ctrl, sdk ->
        val unitIds = com.example.ads.AdMobRequestFactory.currentBuildUnitIds()
        val serverNow = offlinePrefs.resolveTrustedServerNowMs(ctrl.tickMs, ctrl.offsetMs)
        val firstInstallMs = offlinePrefs.getOrInitFirstInstallMs(serverNow)
        val baseSub = org?.subscription?.toDomain() ?: offlinePrefs.getCachedOrgSubscription(orgId)
        val mergedSub = com.example.domain.SchoolPlanEngine.mergePlanWithOrgSubscriptionForAds(
            orgSubscription = baseSub,
            planStatus = planStatus,
            isDebugBuild = com.example.BuildConfig.DEBUG,
            debugSimulation = ctrl.debugSim
        )
        val effectiveSub = com.example.domain.AdsPolicyEngine.resolveEffectiveSubscription(
            orgSubscription = mergedSub,
            isDebugBuild = com.example.BuildConfig.DEBUG,
            debugSimulation = ctrl.debugSim
        )
        val cloudRewarded = member?.toRewardedAdFreeState() ?: com.example.domain.RewardedAdFreeState.EMPTY
        val mergedRewarded = com.example.domain.RewardedLadderEngine.mergeMonotonic(sdk.localRewarded, cloudRewarded)
        AdsUiState(
            orgSubscription = baseSub,
            effectiveSubscription = effectiveSub,
            rewardedState = mergedRewarded,
            remoteConfig = ctrl.remoteCfg,
            unitIds = unitIds,
            interstitialFrequency = sdk.interstitialFreq,
            isOnline = online,
            firstInstallServerMs = firstInstallMs,
            serverNowMs = serverNow,
            canRequestAdsFromConsent = sdk.canReq,
            isPrivacyOptionsRequired = sdk.privacyReq,
            isRewardedLoading = sdk.rewardedLoading,
            debugSimulation = if (com.example.BuildConfig.DEBUG) ctrl.debugSim else com.example.domain.DebugSubscriptionSimulation.FOLLOW_SERVER,
            debugBypassInstallGrace = com.example.BuildConfig.DEBUG && ctrl.debugBypass
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AdsUiState(isOnline = connectivityMonitor.isCurrentlyOnline())
    )

    // In-memory lookups from stable Long IDs back to Firestore doc IDs
    internal var schoolRecordsByLongId: Map<Long, CloudSchoolRecord> = emptyMap()
    internal var studentDocIdByLongId: Map<Long, Pair<String, StudentEntity>> = emptyMap()
    internal var existingMarkValuesByDocId: Map<String, String> = emptyMap()
    internal var existingMarkDocIds: Set<String> = emptySet()
    internal var existingCoDocIds: Set<String> = emptySet()
    internal var existingTermInfoDocIds: Set<String> = emptySet()
    internal var sessionInitializedFromOrg = false
    internal var seenActiveMemberOnce = false
    internal var previousConfirmedProfile: MemberAccessProfile? = null
    internal var isResettingCache = false
    internal var lastSyncedScopeSignature: String = ""
    internal var didSaveMarksInCurrentVisit = false
    internal var didSaveDailyAttendanceInCurrentVisit = false

    private val coreCloudFlow = combine(
        _orgState,
        _ownMember,
        _schoolsSnapshot,
        _academicSnapshot,
        _isOnline
    ) { org, member, schoolsSnap, academicSnap, online ->
        CloudCoreBundle(org, member, schoolsSnap, academicSnap, online)
    }

    private val combinedSyncErrorFlow = combine(
        combine(academicRepo.syncError, teachersSetupRepo.syncError, timetableRepo.syncError) { a, b, c -> a ?: b ?: c },
        combine(leavesSubsRepo.syncError, teacherAttendanceRepo.syncError, studentAttendanceRepo.syncError, phase18Repo.syncError, phase19Repo.syncError) { d, e, f, p18, p19 -> d ?: e ?: f ?: p18 ?: p19 },
        combine(phase9Repo.syncError, phase10Repo.syncError, phase11Repo.syncError, phase12Repo.syncError, phase14Repo.syncError) { p9, p10, p11, p12, p14 -> p9 ?: p10 ?: p11 ?: p12 ?: p14 },
        combine(signatureRepo.syncError, marksheetRepo.syncError) { sigErr, msErr -> sigErr ?: msErr }
    ) { left, right, p914Err, sigErr -> left ?: right ?: p914Err ?: sigErr }

    private val teachersAndTimetableFlow = combine(
        _teachersSetupSnapshot,
        _timetableSnapshot,
        _timetableConflicts,
        _leavesSubsSnapshot,
        _leaveSubConflicts
    ) { p4, tt, ttConflicts, p6, p6Conflicts ->
        TeachersAndTimetableBundle(p4, tt, ttConflicts, p6, p6Conflicts)
    }

    private val phase12And14Flow = combine(
        _phase12Snapshot,
        _phase14Snapshot,
        _phase18Snapshot,
        _phase19Snapshot,
        _signaturesSnapshot
    ) { p12, p14, p18, p19, sigs -> SalarySessionDiaryGateBundle(p12, p14, p18, p19, sigs) }

    private val phase10And11Flow = combine(
        _phase10Snapshot,
        _phase11Snapshot,
        phase12And14Flow,
        _phase10HindiLabels,
        _firstTimeGuideSkipped
    ) { p10, p11, p1219, hindiLabels, guideSkipped ->
        OfficeAndCampusSlice(p10, p11, p1219.phase12, p1219.phase14, p1219.phase18, p1219.phase19, p1219.signatures, hindiLabels, guideSkipped)
    }

    private val phase8To10Flow = combine(
        _studentAttendanceSnapshot,
        _attendanceConflicts,
        _phase9Snapshot,
        phase10And11Flow
    ) { p8, attConflicts, p9, p1012 ->
        AttendanceAndFeesBundle(p8, attConflicts, p9, p1012.phase10, p1012.phase11, p1012.phase12, p1012.phase14, p1012.phase18, p1012.phase19, p1012.signatures, p1012.phase10HindiLabels, p1012.firstTimeGuideSkipped)
    }

    private val phase4To8Flow = combine(
        teachersAndTimetableFlow,
        _teacherAttendanceSnapshot,
        _multiSchoolPendingBundles,
        phase8To10Flow
    ) { p46, p7, pendingBundles, p810 ->
        TeacherAndAttendanceBundle(
            p46 = p46,
            teacherAttendance = p7,
            multiSchoolPendingBundles = pendingBundles,
            studentAttendance = p810.studentAttendance,
            attendanceConflicts = p810.attendanceConflicts,
            phase9 = p810.phase9,
            phase10 = p810.phase10,
            phase11 = p810.phase11,
            phase12 = p810.phase12,
            phase14 = p810.phase14,
            phase18 = p810.phase18,
            phase19 = p810.phase19,
            signatures = p810.signatures,
            phase10HindiLabels = p810.phase10HindiLabels,
            firstTimeGuideSkipped = p810.firstTimeGuideSkipped
        )
    }

    private val syncExtrasFlow = combine(
        combine(combinedSyncErrorFlow, academicRepo.lastSyncedAtMs) { err, ts -> err to ts },
        _markConflicts,
        _isInitialized,
        _membershipRevoked,
        combine(_deletedUserUids, _paginationAndHistory, _marksheetRegisterSnapshot) { deleted, paged, ms -> Triple(deleted, paged, ms) }
    ) { errTs, conflicts, init, rev, deletedAndPaged ->
        SyncExtrasBundle(
            syncError = errTs.first,
            lastSyncedAtMs = errTs.second,
            conflicts = conflicts,
            isInitialized = init,
            membershipRevoked = rev,
            deletedUserUids = deletedAndPaged.first,
            paginationAndHistory = deletedAndPaged.second,
            marksheetRegister = deletedAndPaged.third
        )
    }

    private val adminCollectionsFlow = combine(
        _orgMembers,
        _joinRequests,
        combine(_inviteCodes, _savedRoles) { invites, roles -> invites to roles },
        _auditLogs,
        phase4To8Flow
    ) { members, reqs, invitesAndRoles, logs, p78 ->
        AdminAndOperationsBundle(
            members = members,
            joinRequests = reqs,
            inviteCodes = invitesAndRoles.first,
            savedRoles = invitesAndRoles.second,
            auditLogs = logs,
            teachersSetup = p78.p46.teachersSetup,
            timetable = p78.p46.timetable,
            timetableConflicts = p78.p46.timetableConflicts,
            leavesSubs = p78.p46.leavesSubs,
            leaveSubConflicts = p78.p46.leaveSubConflicts,
            teacherAttendance = p78.teacherAttendance,
            multiSchoolPendingBundles = p78.multiSchoolPendingBundles,
            studentAttendance = p78.studentAttendance,
            attendanceConflicts = p78.attendanceConflicts,
            phase9 = p78.phase9,
            phase10 = p78.phase10,
            phase11 = p78.phase11,
            phase12 = p78.phase12,
            phase14 = p78.phase14,
            phase18 = p78.phase18,
            phase19 = p78.phase19,
            signatures = p78.signatures,
            phase10HindiLabels = p78.phase10HindiLabels,
            firstTimeGuideSkipped = p78.firstTimeGuideSkipped
        )
    }

    private val computedUiStateFlow = combine(
        coreCloudFlow,
        adminCollectionsFlow,
        _filter,
        _lastUndo,
        syncExtrasFlow
    ) { core, admin, filter, undo, extras ->
        val schoolsRecords = core.schoolsSnap.schools
        val schools = schoolsRecords.map { it.toSchoolEntity() }
        val groups = schoolsRecords.flatMap { it.toClassGroupEntities() }
        val classes = schoolsRecords.flatMap { it.toSchoolClassEntities() }
        val subjects = schoolsRecords.flatMap { it.toSubjectEntities() }
        val settings = core.org?.settings?.toEntity() ?: SchoolSettingsEntity()

        val resolvedSchool = schools.firstOrNull { it.id == filter.schoolId }
            ?: schools.firstOrNull { it.active }
            ?: schools.firstOrNull()
        val resolvedSchoolId = resolvedSchool?.id ?: filter.schoolId

        val classesForResolved = classes
            .filter { it.schoolId == resolvedSchoolId }
            .sortedBy { it.sortOrder }
        val resolvedClassName = classesForResolved
            .firstOrNull { it.name.equals(filter.className, ignoreCase = true) }?.name
            ?: classesForResolved.firstOrNull()?.name
            ?: filter.className

        val students = core.academicSnap.students.map { it.entity }
        val marks = core.academicSnap.marks.map { it.entity }
        val coScholastic = core.academicSnap.coScholastic.map { it.entity }
        val termInfos = core.academicSnap.termInfos.map { it.entity }
        val totalPendingCount = core.schoolsSnap.pendingWriteCount +
            core.academicSnap.pendingWriteCount +
            admin.teachersSetup.pendingWriteCount +
            admin.timetable.pendingWriteCount +
            admin.leavesSubs.pendingWriteCount +
            admin.teacherAttendance.pendingWriteCount +
            admin.studentAttendance.pendingWriteCount +
            admin.phase9.pendingWriteCount +
            admin.phase10.pendingWriteCount +
            admin.phase11.pendingWriteCount +
            admin.phase12.pendingWriteCount +
            admin.phase14.pendingWriteCount +
            admin.phase18.pendingWriteCount +
            admin.phase19.pendingWriteCount +
            admin.signatures.pendingWriteCount +
            extras.marksheetRegister.pendingWriteCount

        val syncUi = OfflineSyncEngine.computeSyncUiState(
            isOnline = core.isOnline,
            pendingCount = totalPendingCount,
            syncErrorMessage = extras.syncError,
            lastSyncedAtMs = extras.lastSyncedAtMs
        )

        val paged = extras.paginationAndHistory
        val schoolDocIdByLongIdMap = schoolsRecords.associate { it.stableId to it.docId }
        val activeSchoolDocIdForLogs = schoolDocIdByLongIdMap[resolvedSchoolId].orEmpty()

        val mergedAuditLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.auditLogs,
            pagedItems = paged.pagedAuditLogs,
            idSelector = { it.id },
            sortKeySelector = { it.createdAt?.toDate()?.time ?: 0L }
        )
        val mergedMarkEditLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = core.academicSnap.markEditLogs,
            pagedItems = paged.pagedMarkEditLogsBySchool[activeSchoolDocIdForLogs].orEmpty(),
            idSelector = { it.id },
            sortKeySelector = { it.clientEditedAtMs.takeIf { ms -> ms > 0L } ?: (it.createdAt?.toDate()?.time ?: 0L) }
        )
        val mergedTeacherAttendance = com.example.data.cloud.CollectionQueryLimits.mergeLiveWithHistoricalById(
            liveItems = admin.teacherAttendance.teacherAttendanceRecords,
            historicalItems = paged.historicalTeacherAttendanceRecords,
            idSelector = { it.id }
        )
        val mergedStudentAttendanceSheets = com.example.data.cloud.CollectionQueryLimits.mergeLiveWithHistoricalById(
            liveItems = admin.studentAttendance.studentAttendanceSheets,
            historicalItems = paged.historicalStudentAttendanceSheets,
            idSelector = { it.id }
        )
        val mergedStudentAttendanceEditLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.studentAttendance.attendanceEditLogs,
            pagedItems = paged.pagedStudentAttendanceEditLogs,
            idSelector = { it.id },
            sortKeySelector = { it.clientEditedAtMs }
        )
        val mergedFeeMessageSentLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.phase9.messageSentLogs,
            pagedItems = paged.pagedFeeMessageSentLogs,
            idSelector = { it.id },
            sortKeySelector = { it.sentAtMs }
        )
        val mergedFeeAuditLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.phase9.feeAuditLogs,
            pagedItems = paged.pagedFeeAuditLogs,
            idSelector = { it.id },
            sortKeySelector = { it.clientCreatedAtMs }
        )
        val mergedMarksheetRegisters = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = extras.marksheetRegister.records,
            pagedItems = paged.pagedMarksheetRegisters,
            idSelector = { it.id },
            sortKeySelector = { it.issuedAtMs }
        )
        val mergedCashBookAuditLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = (admin.phase10.cashBookAuditLogs + admin.phase11.transportCashBookAuditLogs).distinctBy { it.id },
            pagedItems = paged.pagedCashBookAuditLogs,
            idSelector = { it.id },
            sortKeySelector = { it.clientCreatedAtMs }
        )
        val mergedBulkImportLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.phase14.bulkImportLogs,
            pagedItems = paged.pagedBulkImportLogs,
            idSelector = { it.id },
            sortKeySelector = { it.importedAtMs }
        )
        val mergedBackupExportLogs = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.phase14.backupExportLogs,
            pagedItems = paged.pagedBackupExportLogs,
            idSelector = { it.id },
            sortKeySelector = { it.exportedAtMs }
        )
        val mergedClassDiaryHistory = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
            liveItems = admin.phase18.classDiaryHistory,
            pagedItems = paged.pagedClassDiaryHistory,
            idSelector = { it.id },
            sortKeySelector = { it.timestampMs }
        )

        SchoolUiState(
            isInitialized = extras.isInitialized,
            schools = schools,
            classGroups = groups,
            schoolClasses = classes,
            settings = settings,
            filter = filter.copy(
                schoolId = resolvedSchoolId,
                className = resolvedClassName
            ),
            subjects = subjects,
            allStudents = students,
            allMarks = marks,
            allCoScholastic = coScholastic,
            allTermInfos = termInfos,
            sampleStudentCount = students.count { it.isSample },
            legacyMarksCount = marks.count { it.componentKey !in MarkComponent.validKeys },
            lastMarkUndo = undo,
            activeOrg = core.org,
            currentMember = core.member,
            orgMembers = admin.members,
            joinRequests = admin.joinRequests,
            inviteCodes = admin.inviteCodes,
            savedRoles = admin.savedRoles,
            auditLogs = mergedAuditLogs,
            syncStatus = syncUi.status,
            syncUiState = syncUi,
            isOnline = core.isOnline,
            markEditLogs = mergedMarkEditLogs,
            markConflicts = extras.conflicts,
            membershipRevoked = extras.membershipRevoked,
            schoolDocIdByLongId = schoolDocIdByLongIdMap,
            teachers = admin.teachersSetup.teachers,
            periodStructuresBySchool = admin.teachersSetup.periodStructuresBySchool,
            classAssignments = admin.teachersSetup.classAssignments,
            subjectRules = admin.teachersSetup.subjectRules,
            timetableCells = admin.timetable.cells,
            timetableLayoutsBySchool = admin.timetable.layoutsBySchool,
            timetableConflicts = admin.timetableConflicts,
            teacherLeaves = admin.leavesSubs.leaves,
            substitutions = admin.leavesSubs.substitutions,
            undoSnapshots = admin.leavesSubs.undoSnapshots,
            ownLinkedTeacher = admin.leavesSubs.ownLinkedTeacher ?: admin.teacherAttendance.ownLinkedTeacherProfile,
            leaveSubConflicts = admin.leaveSubConflicts,
            ownTeacherScope = admin.teacherAttendance.ownTeacherScope,
            allTeacherScopes = admin.teacherAttendance.allTeacherScopes,
            teacherAttendanceRecords = mergedTeacherAttendance,
            multiSchoolPendingBundles = admin.multiSchoolPendingBundles,
            schoolRecordsByDocId = schoolsRecords.associateBy { it.docId },
            schoolCalendars = admin.studentAttendance.schoolCalendars,
            studentAttendanceSheets = mergedStudentAttendanceSheets,
            studentAttendanceEditLogs = mergedStudentAttendanceEditLogs,
            attendanceConflictNotices = admin.attendanceConflicts,
            termInfoManualOverrideByStudentTerm = core.academicSnap.termInfos.associate {
                (it.entity.studentId to it.entity.termNo) to it.attendanceManualOverride
            },
            studentDocIdByLongId = core.academicSnap.students.associate { it.entity.id to it.docId },
            feeStructures = admin.phase9.feeStructures,
            feePolicies = admin.phase9.feePolicies,
            studentFeeOverrides = admin.phase9.studentFeeOverrides,
            feeReceipts = admin.phase9.feeReceipts,
            feeMessageSentLogs = mergedFeeMessageSentLogs,
            schoolNotices = admin.phase9.schoolNotices,
            feeAuditLogs = mergedFeeAuditLogs,
            deviceNodeCode = offlinePrefs.getOrCreateDeviceNodeCode(currentUserId),
            schoolCertificates = admin.phase10.certificates,
            cashBookSettingsList = admin.phase10.cashBookSettings,
            cashBookEntries = StaffSalaryEngine.mergeCashBookEntriesWithPaidSalaries(
                schoolId = "",
                cashBookEntries = (admin.phase10.cashBookEntries + admin.phase11.transportCashBookEntries).distinctBy { it.id },
                salaryRecords = admin.phase12.salaryMonthlyRecords
            ),
            cashBookDayClosings = admin.phase10.cashBookDayClosings,
            cashBookAuditLogs = mergedCashBookAuditLogs,
            cashBookFeeReceipts = admin.phase10.cashBookFeeReceipts,
            admissionEnquiries = admin.phase10.enquiries,
            enquirySettingsList = admin.phase10.enquirySettings,
            phase10HindiLabels = admin.phase10HindiLabels,
            examSchedules = admin.phase11.examSchedules,
            examRooms = admin.phase11.examRooms,
            examSeatings = admin.phase11.examSeatings,
            examDuties = admin.phase11.examDuties,
            stockTransactions = admin.phase11.stockTransactions,
            transportRoutes = admin.phase11.transportRoutes,
            transportVehicleDocuments = admin.phase11.transportVehicleDocuments,
            transportSettingsList = admin.phase11.transportSettings,
            transportCashBookEntries = admin.phase11.transportCashBookEntries,
            transportCashBookAuditLogs = admin.phase11.transportCashBookAuditLogs,
            phase11FeeStructures = admin.phase11.sharedFeeStructures,
            phase11FeeReceipts = admin.phase11.sharedFeeReceipts,
            phase11FeeOverrides = admin.phase11.sharedFeeOverrides,
            phase11Teachers = admin.phase11.sharedTeachers,
            phase11TeacherLeaves = admin.phase11.sharedTeacherLeaves,
            salaryRuleConfigs = admin.phase12.salaryRuleConfigs,
            staffSalaryProfiles = admin.phase12.staffSalaryProfiles,
            salaryMonthlyRecords = admin.phase12.salaryMonthlyRecords,
            staffSalaryAdvances = admin.phase12.staffSalaryAdvances,
            salaryMonthLocks = admin.phase12.salaryMonthLocks,
            salaryAuditLogs = admin.phase12.salaryAuditLogs,
            ownTeacherSalarySlips = admin.phase12.ownTeacherSalarySlips,
            phase12Teachers = admin.phase12.sharedTeachers,
            phase12TeacherAttendance = admin.phase12.sharedTeacherAttendance,
            phase12TeacherLeaves = admin.phase12.sharedTeacherLeaves,
            isFirstTimeGuideSkipped = admin.firstTimeGuideSkipped,
            schoolClassOrders = admin.phase14.schoolClassOrders,
            sessionTransitions = admin.phase14.sessionTransitions,
            promotionRecords = admin.phase14.promotionRecords,
            bulkImportLogs = mergedBulkImportLogs,
            backupExportLogs = mergedBackupExportLogs,
            phase14FeeStructures = admin.phase14.sharedFeeStructures,
            phase14FeeOverrides = admin.phase14.sharedFeeOverrides,
            phase14FeeReceipts = admin.phase14.sharedFeeReceipts,
            phase14SchoolCalendars = admin.phase14.sharedSchoolCalendars,
            deletedUserUids = extras.deletedUserUids,
            classDiaryEntries = admin.phase18.classDiaryEntries,
            classDiaryHistory = mergedClassDiaryHistory,
            schoolBirthdayConfigs = admin.phase18.schoolBirthdayConfigs,
            birthdayWishes = admin.phase18.birthdayWishes,
            studentRemarks = admin.phase19.studentRemarks,
            remarkCategoryConfigs = admin.phase19.remarkCategoryConfigs,
            parentMeetings = admin.phase19.parentMeetings,
            authorizedPickups = admin.phase19.authorizedPickups,
            gatePasses = admin.phase19.gatePasses,
            visitorEntries = admin.phase19.visitorEntries,
            schoolSignatures = admin.signatures.signatures,
            schoolSignaturePrintConfigs = admin.signatures.printConfigs,
            hasMoreAuditLogs = !paged.auditLogsExhausted &&
                admin.auditLogs.size >= com.example.data.cloud.CollectionQueryLimits.AUDIT_LOG_PAGE_SIZE,
            isLoadingMoreAuditLogs = paged.isLoadingMoreAuditLogs,
            hasMoreFeeAuditLogs = !paged.feeAuditLogsExhausted && admin.phase9.hasMoreFeeAuditLogs,
            isLoadingMoreFeeAuditLogs = paged.isLoadingMoreFeeAuditLogs,
            hasMoreFeeMessageSentLogs = !paged.feeMessageSentLogsExhausted && admin.phase9.hasMoreMessageSentLogs,
            isLoadingMoreFeeMessageSentLogs = paged.isLoadingMoreFeeMessageSentLogs,
            hasMoreMarkEditLogs = activeSchoolDocIdForLogs.isNotBlank() &&
                activeSchoolDocIdForLogs !in paged.markEditLogsExhaustedSchools &&
                core.academicSnap.hasMoreMarkEditLogs,
            isLoadingMoreMarkEditLogs = paged.isLoadingMoreMarkEditLogs,
            hasMoreStudentAttendanceEditLogs = !paged.studentAttendanceEditLogsExhausted &&
                admin.studentAttendance.hasMoreEditLogs,
            isLoadingMoreStudentAttendanceEditLogs = paged.isLoadingMoreStudentAttendanceEditLogs,
            marksheetRegisters = mergedMarksheetRegisters,
            hasMoreMarksheetRegisters = !paged.marksheetRegistersExhausted &&
                extras.marksheetRegister.hasMoreRecords,
            isLoadingMoreMarksheetRegisters = paged.isLoadingMoreMarksheetRegisters,
            hasMoreCashBookAuditLogs = admin.phase10.hasMoreCashBookAuditLogs,
            isLoadingMoreCashBookAuditLogs = paged.isLoadingMoreCashBookAuditLogs,
            cashBookAuditLogsPagesLoaded = paged.cashBookAuditLogsPagesLoaded,
            cashBookAuditLogsExhausted = paged.cashBookAuditLogsExhausted,
            stockTransfers = paged.pagedStockTransfers,
            isLoadingMoreStockTransfers = paged.isLoadingMoreStockTransfers,
            stockTransfersPagesLoaded = paged.stockTransfersPagesLoaded,
            stockTransfersExhausted = paged.stockTransfersExhausted,
            hasMoreBulkImportLogs = admin.phase14.hasMoreBulkImportLogs,
            isLoadingMoreBulkImportLogs = paged.isLoadingMoreBulkImportLogs,
            bulkImportLogsPagesLoaded = paged.bulkImportLogsPagesLoaded,
            bulkImportLogsExhausted = paged.bulkImportLogsExhausted,
            hasMoreBackupExportLogs = admin.phase14.hasMoreBackupExportLogs,
            isLoadingMoreBackupExportLogs = paged.isLoadingMoreBackupExportLogs,
            backupExportLogsPagesLoaded = paged.backupExportLogsPagesLoaded,
            backupExportLogsExhausted = paged.backupExportLogsExhausted,
            hasMoreClassDiaryHistory = admin.phase18.hasMoreDiaryHistory,
            isLoadingMoreClassDiaryHistory = paged.isLoadingMoreClassDiaryHistory,
            classDiaryHistoryPagesLoaded = paged.classDiaryHistoryPagesLoaded,
            classDiaryHistoryExhausted = paged.classDiaryHistoryExhausted
        )
    }

    val uiState: StateFlow<SchoolUiState> = combine(
        computedUiStateFlow,
        combine(orgPlanStatus, _isRefreshingPlanCount) { p, r -> p to r },
        _stockAndDocsSliceFlow,
        _testUiStateOverride,
        _membersActionErrorDialog
    ) { computed, (planSnap, refreshingPlan), extraSlice, override, errDialog ->
        val stuInfoSlice = extraSlice.studentInfo
        val stockSnap = extraSlice.stockCatalog
        val base = override ?: computed.copy(
            orgPlanStatus = planSnap,
            isRefreshingPlanCount = refreshingPlan,
            studentInfoByDocId = stuInfoSlice.byDocId,
            studentInfoLoadingDocIds = stuInfoSlice.loadingDocIds,
            studentInfoLoadedSchools = stuInfoSlice.loadedSchools,
            isBulkLoadingStudentInfo = stuInfoSlice.isBulkLoading,
            stockCategories = stockSnap.categories,
            stockItems = stockSnap.items,
            stockSuppliers = stockSnap.suppliers,
            stockSettingsList = stockSnap.settings,
            stockTransfers = com.example.data.cloud.CollectionQueryLimits.mergePagedById(
                liveItems = stockSnap.transfers,
                pagedItems = computed.stockTransfers,
                idSelector = { it.id },
                sortKeySelector = { it.createdAtMs }
            ),
            hasMoreStockTransfers = stockSnap.hasMoreTransfers,
            documentTypesBySchool = extraSlice.documentTypesBySchool,
            studentDocumentsByDocId = extraSlice.studentDocumentsByDocId,
            studentDocumentsLoadedSchools = extraSlice.studentDocumentsLoadedSchools,
            isLoadingStudentDocuments = extraSlice.isLoadingStudentDocuments,
            privacyProfileBySchool = extraSlice.privacyDpdp.privacyProfileBySchool,
            retentionSettingsBySchool = extraSlice.privacyDpdp.retentionSettingsBySchool,
            consentRecordsByStudentId = extraSlice.privacyDpdp.consentRecordsByStudentId,
            consentRecordsLoadedSchools = extraSlice.privacyDpdp.consentRecordsLoadedSchools,
            dataRequestsBySchool = extraSlice.privacyDpdp.dataRequestsBySchool,
            incidentLogsBySchool = extraSlice.privacyDpdp.incidentLogsBySchool,
            isLoadingPrivacyHub = extraSlice.privacyDpdp.isLoadingPrivacyHub,
            lastBulkConsentUndo = extraSlice.privacyDpdp.lastBulkConsentUndo,
            curriculumPlansBySchool = extraSlice.curriculum.plansBySchool,
            curriculumTemplatesBySchool = extraSlice.curriculum.templatesBySchool,
            curriculumSettingsBySchool = extraSlice.curriculum.settingsBySchool,
            curriculumLoadedSchools = extraSlice.curriculum.loadedSchools,
            isLoadingCurriculum = extraSlice.curriculum.isLoading,
            lastCurriculumUndo = extraSlice.curriculum.lastUndo,
            libraryBooksBySchool = extraSlice.library.booksBySchool,
            libraryLoansBySchool = extraSlice.library.loansBySchool,
            librarySettingsBySchool = extraSlice.library.settingsBySchool,
            libraryLoadedSchools = extraSlice.library.loadedSchools,
            isLoadingLibrary = extraSlice.library.isLoading
        )
        if (errDialog != null) base.copy(membersActionErrorDialog = errDialog) else base
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialUiStateForTest ?: SchoolUiState()
    )

    init {
        if (startCloudObservers) {
            startObservers()
        }
    }

    // Observers, conflict evaluators, cache-reset handlers, and sync controls moved to SchoolViewModelObservers.kt.


    internal fun emitMessage(message: String) {
        _snackbar.tryEmit(message)
        feedbackController.showSmartMessage(message)
    }

    internal fun activeSchoolRecord(schoolId: Long = uiState.value.activeSchool.id): CloudSchoolRecord? =
        schoolRecordsByLongId[schoolId]

    // Schools/Classes, Students/Marks, and Members/Org actions moved to
    // SchoolViewModelSchoolsAndClasses.kt, SchoolViewModelStudentsAndMarks.kt, and SchoolViewModelMembersAndOrg.kt.

    // Reports/Backup, Timetable/Leaves, and Attendance/Workload actions moved to
    // SchoolViewModelReportsAndBackup.kt, SchoolViewModelTimetableAndLeaves.kt, and SchoolViewModelAttendanceAndWorkload.kt.


    // Phase 16A/16B ads and Google Play subscription billing actions moved to SchoolViewModelAdsAndBilling.kt.


    override fun onCleared() {
        moduleDemandRegistry.clear()
        resetPaginationAndHistoryCache()
        com.example.data.cloud.SharedCollectionListeners.clearOrg(orgId)
        com.example.data.cloud.ChildSummaryPublisher.clearSessionCaches()
        busSummaryPublisher.clearCache()
        busViewerPublisher.clearCache()
        busRoutePublisher.clearSessionCaches()
        _busLinkStates.value = emptyMap()
        _busLinkLoadingKeys.value = emptySet()
        _busLiveSnapshots.value = emptyMap()
        _busLiveCheckedAtMs.value = emptyMap()
        _busLiveLoadingKeys.value = emptySet()
        playBillingManager?.destroy()
        playBillingManager = null
        super.onCleared()
    }

    companion object {
        fun provideFactory(
            appContext: Application,
            orgId: String,
            currentUserId: String,
            orgRepo: OrgCloudRepository,
            academicRepo: OrgAcademicRepository,
            teachersSetupRepo: TeachersAndSetupRepository,
            timetableRepo: TimetableRepository,
            leavesSubsRepo: LeavesAndSubstitutionsRepository,
            teacherAttendanceRepo: TeacherAttendanceAndScopeRepository,
            studentAttendanceRepo: StudentAttendanceRepository,
            localRepo: ReportCardRepository,
            connectivityMonitor: NetworkConnectivityMonitor,
            offlinePrefs: OfflinePrefsStore
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SchoolViewModel(
                    appContext = appContext,
                    orgId = orgId,
                    currentUserId = currentUserId,
                    orgRepo = orgRepo,
                    academicRepo = academicRepo,
                    teachersSetupRepo = teachersSetupRepo,
                    timetableRepo = timetableRepo,
                    leavesSubsRepo = leavesSubsRepo,
                    teacherAttendanceRepo = teacherAttendanceRepo,
                    studentAttendanceRepo = studentAttendanceRepo,
                    localRepo = localRepo,
                    connectivityMonitor = connectivityMonitor,
                    offlinePrefs = offlinePrefs
                )
            }
        }
    }
}

private data class TeachersAndTimetableBundle(
    val teachersSetup: CloudTeachersSetupSnapshot,
    val timetable: CloudTimetableSnapshot,
    val timetableConflicts: List<TimetableConflictNotice>,
    val leavesSubs: CloudLeavesSubsSnapshot,
    val leaveSubConflicts: List<LeaveSubConflictNotice>
)

private data class SalarySessionDiaryGateBundle(
    val phase12: CloudSalarySnapshot,
    val phase14: CloudSessionBackupSnapshot,
    val phase18: CloudDiaryBirthdaysSnapshot,
    val phase19: CloudRemarksPtmGateSnapshot,
    val signatures: CloudSignaturesSnapshot
)

private data class OfficeAndCampusSlice(
    val phase10: CloudCertificatesCashBookEnquirySnapshot,
    val phase11: CloudExamsStockTransportSnapshot,
    val phase12: CloudSalarySnapshot,
    val phase14: CloudSessionBackupSnapshot,
    val phase18: CloudDiaryBirthdaysSnapshot,
    val phase19: CloudRemarksPtmGateSnapshot,
    val signatures: CloudSignaturesSnapshot,
    val phase10HindiLabels: Boolean,
    val firstTimeGuideSkipped: Boolean
)

private data class AttendanceAndFeesBundle(
    val studentAttendance: CloudStudentAttendanceSnapshot,
    val attendanceConflicts: List<AttendanceConflictNotice>,
    val phase9: CloudFeesSnapshot,
    val phase10: CloudCertificatesCashBookEnquirySnapshot,
    val phase11: CloudExamsStockTransportSnapshot,
    val phase12: CloudSalarySnapshot,
    val phase14: CloudSessionBackupSnapshot,
    val phase18: CloudDiaryBirthdaysSnapshot,
    val phase19: CloudRemarksPtmGateSnapshot,
    val signatures: CloudSignaturesSnapshot,
    val phase10HindiLabels: Boolean,
    val firstTimeGuideSkipped: Boolean
)

private data class TeacherAndAttendanceBundle(
    val p46: TeachersAndTimetableBundle,
    val teacherAttendance: CloudTeacherAttendanceSnapshot,
    val multiSchoolPendingBundles: List<SchoolAcademicBundleForPending>,
    val studentAttendance: CloudStudentAttendanceSnapshot,
    val attendanceConflicts: List<AttendanceConflictNotice>,
    val phase9: CloudFeesSnapshot,
    val phase10: CloudCertificatesCashBookEnquirySnapshot,
    val phase11: CloudExamsStockTransportSnapshot,
    val phase12: CloudSalarySnapshot,
    val phase14: CloudSessionBackupSnapshot,
    val phase18: CloudDiaryBirthdaysSnapshot,
    val phase19: CloudRemarksPtmGateSnapshot,
    val signatures: CloudSignaturesSnapshot,
    val phase10HindiLabels: Boolean,
    val firstTimeGuideSkipped: Boolean
)

private data class AdminAndOperationsBundle(
    val members: List<CloudMember>,
    val joinRequests: List<CloudJoinRequest>,
    val inviteCodes: List<CloudInviteCode>,
    val savedRoles: List<CloudSavedRole>,
    val auditLogs: List<CloudAuditLog>,
    val teachersSetup: CloudTeachersSetupSnapshot,
    val timetable: CloudTimetableSnapshot,
    val timetableConflicts: List<TimetableConflictNotice>,
    val leavesSubs: CloudLeavesSubsSnapshot,
    val leaveSubConflicts: List<LeaveSubConflictNotice>,
    val teacherAttendance: CloudTeacherAttendanceSnapshot,
    val multiSchoolPendingBundles: List<SchoolAcademicBundleForPending>,
    val studentAttendance: CloudStudentAttendanceSnapshot,
    val attendanceConflicts: List<AttendanceConflictNotice>,
    val phase9: CloudFeesSnapshot,
    val phase10: CloudCertificatesCashBookEnquirySnapshot,
    val phase11: CloudExamsStockTransportSnapshot,
    val phase12: CloudSalarySnapshot,
    val phase14: CloudSessionBackupSnapshot,
    val phase18: CloudDiaryBirthdaysSnapshot,
    val phase19: CloudRemarksPtmGateSnapshot,
    val signatures: CloudSignaturesSnapshot,
    val phase10HindiLabels: Boolean,
    val firstTimeGuideSkipped: Boolean
)

private data class CloudCoreBundle(
    val org: CloudOrganisation?,
    val member: CloudMember?,
    val schoolsSnap: CloudSchoolsSnapshot,
    val academicSnap: CloudSchoolAcademicSnapshot,
    val isOnline: Boolean
)

private data class SyncExtrasBundle(
    val syncError: String?,
    val lastSyncedAtMs: Long,
    val conflicts: List<MarkConflictNotice>,
    val isInitialized: Boolean,
    val membershipRevoked: Boolean,
    val deletedUserUids: Set<String>,
    val paginationAndHistory: PaginationAndHistoryState,
    val marksheetRegister: CloudMarksheetRegisterSnapshot
)

private data class AdsControlSnapshot(
    val remoteCfg: com.example.domain.RemoteAdsConfig,
    val offsetMs: Long,
    val tickMs: Long,
    val debugSim: com.example.domain.DebugSubscriptionSimulation,
    val debugBypass: Boolean
)

private data class AdsSdkSnapshot(
    val canReq: Boolean,
    val privacyReq: Boolean,
    val rewardedLoading: Boolean,
    val localRewarded: com.example.domain.RewardedAdFreeState,
    val interstitialFreq: com.example.domain.InterstitialFrequencyState
)

internal data class StudentInfoUiSlice(
    val byDocId: Map<String, com.example.domain.StudentInfoRecord> = emptyMap(),
    val loadingDocIds: Set<String> = emptySet(),
    val loadedSchools: Set<String> = emptySet(),
    val isBulkLoading: Boolean = false
)

internal data class PrivacyDpdpUiSlice(
    val privacyProfileBySchool: Map<String, com.example.domain.SchoolPrivacyProfile> = emptyMap(),
    val retentionSettingsBySchool: Map<String, com.example.domain.SchoolRetentionSettings> = emptyMap(),
    val consentRecordsByStudentId: Map<String, com.example.domain.StudentConsentRecord> = emptyMap(),
    val consentRecordsLoadedSchools: Set<String> = emptySet(),
    val dataRequestsBySchool: Map<String, List<com.example.domain.DataPrincipalRequestRecord>> = emptyMap(),
    val incidentLogsBySchool: Map<String, List<com.example.domain.IncidentLogRecord>> = emptyMap(),
    val isLoadingPrivacyHub: Boolean = false,
    val lastBulkConsentUndo: com.example.domain.BulkConsentUndoSnapshot? = null
)

internal data class CurriculumUiSlice(
    val plansBySchool: Map<String, List<com.example.domain.CurriculumPlanRecord>> = emptyMap(),
    val templatesBySchool: Map<String, List<com.example.domain.CurriculumTemplateRecord>> = emptyMap(),
    val settingsBySchool: Map<String, com.example.domain.CurriculumThresholdSettings> = emptyMap(),
    val loadedSchools: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val lastUndo: CurriculumChapterUndoSnapshot? = null
)

internal data class LibraryUiSlice(
    val booksBySchool: Map<String, List<com.example.domain.LibraryBookRecord>> = emptyMap(),
    val loansBySchool: Map<String, List<com.example.domain.LibraryLoanRecord>> = emptyMap(),
    val settingsBySchool: Map<String, com.example.domain.LibrarySettingsRecord> = emptyMap(),
    val loadedSchools: Set<String> = emptySet(),
    val isLoading: Boolean = false
)

internal data class StudentInfoStockDocsSlice(
    val studentInfo: StudentInfoUiSlice = StudentInfoUiSlice(),
    val stockCatalog: com.example.data.cloud.CloudStockCatalogSnapshot = com.example.data.cloud.CloudStockCatalogSnapshot(),
    val documentTypesBySchool: Map<String, List<com.example.domain.DocumentTypeConfig>> = emptyMap(),
    val studentDocumentsByDocId: Map<String, com.example.domain.StudentDocumentsRecord> = emptyMap(),
    val studentDocumentsLoadedSchools: Set<String> = emptySet(),
    val isLoadingStudentDocuments: Boolean = false,
    val privacyDpdp: PrivacyDpdpUiSlice = PrivacyDpdpUiSlice(),
    val curriculum: CurriculumUiSlice = CurriculumUiSlice(),
    val library: LibraryUiSlice = LibraryUiSlice()
)
