package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.FeeReceiptRecord
import com.example.domain.FirstTimeGuideStepId
import com.example.domain.HomeAttentionItem
import com.example.domain.HomeAttentionType
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.HomeRoleMode
import com.example.domain.HomeScheduleItem
import com.example.domain.HomeScheduleType
import com.example.domain.HomeShortcutId
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PendingMarksItem
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalarySlipPageSize
import com.example.domain.SyncStatus
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.design.OfflineBanner
import com.example.ui.design.staggerEnterOnce
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassBackdropCanvas
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: SchoolUiState,
    onSessionSelected: (String) -> Unit,
    onClassSelected: (String) -> Unit,
    onSectionSelected: (String) -> Unit,
    onStudentSelected: (Long?) -> Unit,
    onDeleteLegacyMarks: () -> Unit,
    onNavigateToSchools: () -> Unit,
    onNavigateToStudents: () -> Unit,
    onNavigateToMarks: () -> Unit,
    onNavigateToCoScholastic: () -> Unit,
    onNavigateToReports: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onOpenStudentMarks: (StudentEntity) -> Unit,
    onOpenStudentCoScholastic: (StudentEntity) -> Unit,
    onOpenStudentReport: (StudentEntity) -> Unit,
    onNavigateToMembers: () -> Unit = {},
    onNavigateToTeachers: () -> Unit = {},
    onNavigateToTimetable: () -> Unit = {},
    onNavigateToPendingMarks: () -> Unit = {},
    onNavigateToWorkloadReport: () -> Unit = {},
    onNavigateToTeacherAttendance: () -> Unit = {},
    onNavigateToStudentAttendance: (String?, String?) -> Unit = { _, _ -> },
    onTakeStudentAttendanceSection: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onNavigateToStudentRegister: () -> Unit = {},
    onNavigateToFeeManagement: () -> Unit = {},
    onNavigateToCertificates: () -> Unit = {},
    onNavigateToCashBook: () -> Unit = {},
    onNavigateToEnquiry: () -> Unit = {},
    onNavigateToExams: () -> Unit = {},
    onNavigateToStock: () -> Unit = {},
    onNavigateToTransport: () -> Unit = {},
    onNavigateToTransportVehiclesDocs: () -> Unit = onNavigateToTransport,
    onNavigateToSalary: () -> Unit = {},
    onNavigateToSessionPromotion: () -> Unit = {},
    onNavigateToBulkImport: () -> Unit = {},
    onNavigateToBackupExport: () -> Unit = {},
    onNavigateToResultAnalysis: () -> Unit = {},
    onNavigateToClassDiary: () -> Unit = {},
    onNavigateToBirthdays: () -> Unit = {},
    onNavigateToStudentRemarks: () -> Unit = {},
    onNavigateToGatePass: () -> Unit = {},
    onPrintOwnSalarySlip: (SalaryMonthlyRecord, SalarySlipPageSize) -> Unit = { _, _ -> },
    onOpenPendingMarksItem: (PendingMarksItem) -> Unit = {},
    onOpenCoScholasticSection: (String, String, String) -> Unit = { _, _, _ -> },
    onEditOwnTeacherProfile: () -> Unit = {},
    onOpenFeeManagementTab: (Int, StudentEntity?) -> Unit = { _, _ -> },
    onOpenTimetableSubstitutions: (String) -> Unit = {},
    onToggleHindiLabels: () -> Unit = {},
    onSyncStatusClick: () -> Unit = {},
    onSkipFirstTimeGuide: () -> Unit = {},
    onReopenFirstTimeGuide: () -> Unit = {},
    todayIsoOverride: String? = null,
    adsUiState: AdsUiState = AdsUiState(),
    showOwnerLapsedSubscriptionNotice: Boolean = false,
    onOpenSubscriptionScreen: () -> Unit = {},
    onDismissLapsedSubscriptionNotice: () -> Unit = {},
    onOpenExamDuties: () -> Unit = {},
    onOpenStudentProfile: ((StudentEntity) -> Unit)? = null,
    // Task N6H: Connected filtered jumps, school switcher, pull-to-refresh & direct receipt open
    onSelectSchool: (Long) -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenFeeReportsSubView: (Int) -> Unit = { onOpenFeeManagementTab(2, null) },
    onOpenAddStudent: () -> Unit = onNavigateToStudentRegister,
    onOpenAddEnquiry: () -> Unit = onNavigateToEnquiry,
    onOpenCashBookDate: (String) -> Unit = { onNavigateToCashBook() },
    onOpenPtmTab: () -> Unit = onNavigateToStudentRemarks,
    onOpenFeeReceipt: (FeeReceiptRecord) -> Unit = {},
    onOpenFeeRegisterToday: (() -> Unit)? = null,
    onOpenFeeRegister: (() -> Unit)? = null,
    onNavigateToCurriculum: () -> Unit = {},
    onLoadCurriculumForHome: () -> Unit = {},
    isLoadingOverride: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val injectedPrefs = LocalHomePrefsStore.current
    val prefsStore = remember(injectedPrefs, context) {
        injectedPrefs ?: SharedPrefsHomePrefsStore(context)
    }

    val isHindi = uiState.phase10HindiLabels
    val todayIso = remember(todayIsoOverride) { todayIsoOverride ?: LeaveSubDateUtils.todayIso() }

    val snapshot = remember(uiState, todayIso) {
        uiState.buildHomeDailyWorkSnapshot(todayIso)
    }
    val legacyGuideSnapshot = remember(uiState, todayIso) {
        uiState.buildTodayHomeSnapshot(todayIso)
    }
    val teacherMyDay = remember(uiState, todayIso, snapshot.roleMode) {
        if (snapshot.roleMode == HomeRoleMode.TEACHER) uiState.buildTeacherMyDay(todayIso) else null
    }
    val classTeacherCards = remember(uiState, todayIso, snapshot.roleMode) {
        if (snapshot.roleMode == HomeRoleMode.TEACHER) uiState.computeClassTeacherTodayCards(todayIso) else emptyList()
    }
    LaunchedEffect(snapshot.roleMode, uiState.activeSchoolDocId, uiState.filter.session, uiState.canAccessCurriculum) {
        if (snapshot.roleMode == HomeRoleMode.TEACHER && uiState.canAccessCurriculum) {
            onLoadCurriculumForHome()
        }
    }
    val teacherCurriculumReminders = remember(
        snapshot.roleMode,
        uiState.curriculumPlansBySchool,
        uiState.activeSchoolDocId,
        uiState.filter.session,
        todayIso
    ) {
        if (snapshot.roleMode == HomeRoleMode.TEACHER && uiState.canAccessCurriculum) {
            uiState.teacherCurriculumReminders(todayIso)
        } else {
            com.example.domain.TeacherCurriculumReminders()
        }
    }

    val userIdKey = uiState.currentMember?.uid?.ifBlank { "local" } ?: "local"
    val roleKey = snapshot.roleMode.prefsKey
    val schoolDocIdKey = uiState.activeSchoolDocId.ifBlank { uiState.activeSchool.id.toString() }

    // Customizable per-(user, role) pinned shortcuts stored locally
    var savedShortcuts by remember(userIdKey, roleKey, prefsStore) {
        mutableStateOf(prefsStore.loadPinnedShortcuts(userIdKey, roleKey))
    }
    LaunchedEffect(userIdKey, roleKey, prefsStore) {
        savedShortcuts = prefsStore.loadPinnedShortcuts(userIdKey, roleKey)
    }
    val displayedShortcuts = remember(savedShortcuts, snapshot.roleMode, snapshot.availableShortcuts, snapshot.defaultShortcuts) {
        val allowedSet = snapshot.availableShortcuts.toSet()
        val saved = savedShortcuts
        if (saved == null) {
            snapshot.defaultShortcuts
        } else {
            saved.filter { it in allowedSet }.distinct().take(HomeShortcutId.MAX_PINNED_SHORTCUTS)
        }
    }
    var showEditShortcutsDialog by remember { mutableStateOf(false) }

    // Recent student searches stored locally per (user, school)
    var recentStudentIds by remember(userIdKey, schoolDocIdKey, prefsStore) {
        mutableStateOf(prefsStore.loadRecentStudentIds(userIdKey, schoolDocIdKey))
    }
    LaunchedEffect(userIdKey, schoolDocIdKey, prefsStore) {
        recentStudentIds = prefsStore.loadRecentStudentIds(userIdKey, schoolDocIdKey)
    }

    // First-run school setup checklist derived purely from SchoolUiState; dismiss stored locally only
    val orgIdKey = uiState.activeOrg?.id?.ifBlank { "local" } ?: "local"
    val onboardingChecklist = remember(
        uiState.activeSchool,
        uiState.activeSchoolClasses,
        uiState.allStudents,
        uiState.feeStructures,
        uiState.activeSchoolDocId,
        uiState.filter.session,
        uiState.orgMembers,
        uiState.teachers
    ) {
        computeOnboardingChecklist(uiState)
    }
    var isOnboardingChecklistDismissed by remember(orgIdKey, schoolDocIdKey, prefsStore) {
        mutableStateOf(prefsStore.isOnboardingChecklistDismissed(orgIdKey, schoolDocIdKey))
    }
    LaunchedEffect(orgIdKey, schoolDocIdKey, prefsStore) {
        isOnboardingChecklistDismissed = prefsStore.isOnboardingChecklistDismissed(orgIdKey, schoolDocIdKey)
    }
    val handleOnboardingChecklistStepClick: (HomeOnboardingStepId) -> Unit = { stepId ->
        when (stepId) {
            HomeOnboardingStepId.ADD_LOGO -> onNavigateToSchools()
            HomeOnboardingStepId.ADD_CLASSES -> onNavigateToSchools()
            HomeOnboardingStepId.ADD_STUDENTS -> onOpenAddStudent()
            HomeOnboardingStepId.SET_FEE_STRUCTURE -> onOpenFeeManagementTab(1, null)
            HomeOnboardingStepId.INVITE_STAFF -> onNavigateToMembers()
        }
    }
    val showOnboardingChecklist = snapshot.roleMode == HomeRoleMode.OWNER_ADMIN &&
        !isOnboardingChecklistDismissed &&
        !onboardingChecklist.isAllDone

    // Pull-to-refresh state with brief "Updated just now" / "अभी अपडेट हुआ" confirmation
    var isRefreshing by remember { mutableStateOf(false) }
    var showUpdatedJustNow by remember { mutableStateOf(false) }
    var showQuickDeskDialog by remember { mutableStateOf(false) }
    var showTeacherQuizDialog by remember { mutableStateOf(false) }
    var quickDeskInitialStudent by remember { mutableStateOf<StudentEntity?>(null) }
    val offlinePrefs = remember(context) { com.example.data.cloud.OfflinePrefsStore(context.applicationContext) }
    val coroutineScope = rememberCoroutineScope()
    val triggerRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            showUpdatedJustNow = false
            onRefresh()
            coroutineScope.launch {
                delay(450L)
                isRefreshing = false
                showUpdatedJustNow = true
                delay(2500L)
                showUpdatedJustNow = false
            }
        }
    }

    val isKpiLoading = isLoadingOverride ?: (
        !uiState.isInitialized &&
            uiState.schools.isEmpty() &&
            uiState.allStudents.isEmpty() &&
            uiState.feeReceipts.isEmpty()
        )

    val switchableSchools = remember(uiState.schools, uiState.currentMember, uiState.schoolDocIdByLongId) {
        val member = uiState.currentMember
        if (member == null || member.allSchools) {
            uiState.schools
        } else {
            val allowed = member.schools.toSet()
            uiState.schools.filter { sch ->
                val docId = uiState.schoolDocIdByLongId[sch.id]
                docId == null || docId in allowed
            }
        }
    }

    val handleOpenStudent: (StudentEntity, String) -> Unit = { student, docId ->
        prefsStore.recordRecentStudentId(userIdKey, schoolDocIdKey, docId)
        recentStudentIds = prefsStore.loadRecentStudentIds(userIdKey, schoolDocIdKey)
        if (onOpenStudentProfile != null) {
            onOpenStudentProfile(student)
        } else {
            onStudentSelected(student.id)
            onNavigateToStudentRegister()
        }
    }

    val handleShortcutClick: (HomeShortcutId) -> Unit = { shortcut ->
        when (shortcut) {
            HomeShortcutId.TAKE_ATTENDANCE -> {
                val ctCard = classTeacherCards.firstOrNull { !it.taken } ?: classTeacherCards.firstOrNull()
                if (snapshot.roleMode == HomeRoleMode.TEACHER && ctCard != null) {
                    onTakeStudentAttendanceSection(ctCard.schoolDocId, ctCard.className, ctCard.section, todayIso)
                } else {
                    onNavigateToStudentAttendance(uiState.activeSchoolDocId.ifBlank { null }, todayIso)
                }
            }
            HomeShortcutId.COLLECT_FEE -> onOpenFeeManagementTab(0, null)
            HomeShortcutId.ADD_STUDENT -> onOpenAddStudent()
            HomeShortcutId.ENTER_MARKS -> onNavigateToMarks()
            HomeShortcutId.ADD_ENQUIRY -> onOpenAddEnquiry()
            HomeShortcutId.SEND_DUES_REMINDERS -> onOpenFeeManagementTab(3, null)
            HomeShortcutId.CASH_BOOK -> onOpenCashBookDate(todayIso)
            HomeShortcutId.CLASS_DIARY -> onNavigateToClassDiary()
            HomeShortcutId.TIMETABLE -> onNavigateToTimetable()
            HomeShortcutId.PENDING_MARKS -> onNavigateToPendingMarks()
            HomeShortcutId.EXAMS -> onNavigateToExams()
            HomeShortcutId.MY_EXAM_DUTIES -> onOpenExamDuties()
            HomeShortcutId.STUDENT_REGISTER -> onNavigateToStudentRegister()
            HomeShortcutId.CERTIFICATES -> onNavigateToCertificates()
            HomeShortcutId.REPORTS -> onNavigateToReports()
            HomeShortcutId.TRANSPORT -> onNavigateToTransport()
            HomeShortcutId.GATE_PASS -> onNavigateToGatePass()
            HomeShortcutId.BIRTHDAYS -> onNavigateToBirthdays()
            HomeShortcutId.REMARKS_PTM -> onNavigateToStudentRemarks()
        }
    }

    val handleAttentionClick: (HomeAttentionItem) -> Unit = { item ->
        when (item.type) {
            HomeAttentionType.MISSING_ATTENDANCE -> {
                val single = item.singleMissingSection
                if (single != null) {
                    onTakeStudentAttendanceSection(single.schoolDocId, single.className, single.section, todayIso)
                } else {
                    onNavigateToStudentAttendance(uiState.activeSchoolDocId.ifBlank { null }, todayIso)
                }
            }
            HomeAttentionType.PENDING_MARKS -> onNavigateToPendingMarks()
            HomeAttentionType.PENDING_JOIN_REQUESTS -> onNavigateToMembers()
            HomeAttentionType.TRANSPORT_DOCS_EXPIRING -> onNavigateToTransportVehiclesDocs()
            HomeAttentionType.TODAY_BIRTHDAYS -> onNavigateToBirthdays()
            HomeAttentionType.FEE_FOLLOWUPS_DUE -> onOpenFeeManagementTab(3, null)
            HomeAttentionType.ENQUIRY_FOLLOWUPS_DUE -> onNavigateToEnquiry()
            HomeAttentionType.LOW_STOCK_ITEMS -> onNavigateToStock()
        }
    }

    val handleScheduleClick: (HomeScheduleItem) -> Unit = { item ->
        when (item.type) {
            HomeScheduleType.EXAM -> onNavigateToExams()
            HomeScheduleType.PTM -> onOpenPtmTab()
            HomeScheduleType.EXAM_DUTY -> onOpenExamDuties()
            HomeScheduleType.SUBSTITUTION -> onOpenTimetableSubstitutions(todayIso)
        }
    }

    val handleGuideStepClick: (FirstTimeGuideStepId) -> Unit = { stepId ->
        when (stepId) {
            FirstTimeGuideStepId.CREATE_SCHOOL,
            FirstTimeGuideStepId.ADD_LOGO,
            FirstTimeGuideStepId.CREATE_CLASSES_SECTIONS -> onNavigateToSchools()
            FirstTimeGuideStepId.ADD_STUDENTS -> onOpenAddStudent()
            FirstTimeGuideStepId.SET_FEE_STRUCTURE -> onOpenFeeManagementTab(1, null)
            FirstTimeGuideStepId.ADD_TEACHERS -> onNavigateToTeachers()
            FirstTimeGuideStepId.SET_TIMETABLE -> onNavigateToTimetable()
            FirstTimeGuideStepId.ADD_FIRST_FEE_RECEIPT -> onOpenFeeManagementTab(0, null)
        }
    }

    val canSearchStudents = snapshot.roleMode != HomeRoleMode.NO_ACCESS && (
        uiState.canView(AppModule.STUDENTS) ||
            uiState.canViewStudentRegister ||
            uiState.canViewFees
        )

    val showCompactGuide = snapshot.roleMode == HomeRoleMode.OWNER_ADMIN &&
        !snapshot.isEmptySchool &&
        !uiState.isFirstTimeGuideSkipped &&
        !legacyGuideSnapshot.firstTimeGuide.isAllDone

    val showReopenGuide = snapshot.roleMode == HomeRoleMode.OWNER_ADMIN &&
        uiState.isFirstTimeGuideSkipped &&
        !legacyGuideSnapshot.firstTimeGuide.isAllDone

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val topConsumed = com.example.ui.designsystem.LocalStatusBarTopInsetConsumed.current
    val topSafeInset = if (topConsumed) {
        0.dp
    } else {
        with(density) {
            WindowInsets.statusBars
                .union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Top)
                .getTop(this)
                .toDp()
        }
    }
    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    val cutoutPadding = WindowInsets.displayCutout
        .only(WindowInsetsSides.Horizontal)
        .asPaddingValues()
    val pullRefreshState = rememberPullToRefreshState()

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        com.example.ui.designsystem.StatusBarScrimHost(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = triggerRefresh,
            state = pullRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topSafeInset)
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_pull_to_refresh")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = com.example.ui.designsystem.AdaptiveContainerWidths.DashboardMaxWidth)
                        .testTag("home_daily_work_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp + cutoutPadding.calculateStartPadding(layoutDirection),
                        top = 12.dp + topSafeInset,
                        end = 16.dp + cutoutPadding.calculateEndPadding(layoutDirection),
                        bottom = scrollBottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. UNIVERSAL HEADER: School logo + school name (+ switcher ONLY if > 1 school), date & plan badge
                    item(key = "home_top_bar") {
                        HomeTopBarCard(
                            activeSchoolName = uiState.activeSchool.name,
                            activeSchoolId = uiState.activeSchool.id,
                            activeSchoolLogoBase64 = uiState.activeSchool.logoBase64,
                            switchableSchools = switchableSchools,
                            dateIso = todayIso,
                            session = uiState.filter.session,
                            syncStatus = uiState.syncUiState.status,
                            pendingWritesCount = uiState.syncUiState.pendingCount,
                            isHindi = isHindi,
                            showReopenGuideButton = showReopenGuide,
                            onSelectSchool = onSelectSchool,
                            onSyncStatusClick = onSyncStatusClick,
                            onToggleHindiLabels = onToggleHindiLabels,
                            onReopenSetupGuide = onReopenFirstTimeGuide,
                            planStatus = if (uiState.isInitialized) uiState.orgPlanStatus else null,
                            isOwner = uiState.isOwner,
                            onOpenSubscriptionScreen = onOpenSubscriptionScreen,
                            modifier = Modifier.staggerEnterOnce(0)
                        )
                    }

                    if (showUpdatedJustNow) {
                        item(key = "home_updated_just_now") {
                            AnimatedVisibility(visible = showUpdatedJustNow) {
                                Text(
                                    text = if (isHindi) "अभी अपडेट हुआ" else "Updated just now",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { liveRegion = LiveRegionMode.Polite }
                                        .testTag("home_updated_just_now_caption")
                                )
                            }
                        }
                    }

                    if (!uiState.isOnline) {
                        item(key = "home_offline_banner") {
                            OfflineBanner(
                                isOffline = !uiState.isOnline,
                                isHindi = isHindi
                            )
                        }
                        item(key = "home_offline_teacher_quiz_card") {
                            OfflineTeacherQuizPauseCard(
                                isOffline = true,
                                isHindi = isHindi,
                                onPlayQuizClick = { showTeacherQuizDialog = true }
                            )
                        }
                    }

                    // 2. TOP SEARCH BOX (Debounced local-first search using N4 EntityLookup + recent searches)
                    if (canSearchStudents && !(snapshot.roleMode == HomeRoleMode.OWNER_ADMIN && snapshot.isEmptySchool)) {
                        item(key = "home_student_search") {
                            HomeStudentSearchCard(
                                uiState = uiState,
                                recentStudentIds = recentStudentIds,
                                isFeeClerk = snapshot.roleMode == HomeRoleMode.FEE_CLERK,
                                isHindi = isHindi,
                                onOpenStudentProfile = handleOpenStudent,
                                onQuickCollectFee = if (snapshot.roleMode == HomeRoleMode.FEE_CLERK || uiState.canEditFees) {
                                    { student, docId ->
                                        prefsStore.recordRecentStudentId(userIdKey, schoolDocIdKey, docId)
                                        recentStudentIds = prefsStore.loadRecentStudentIds(userIdKey, schoolDocIdKey)
                                        onOpenFeeManagementTab(0, student)
                                    }
                                } else null,
                                onClearRecentSearches = {
                                    prefsStore.clearRecentStudentIds(userIdKey, schoolDocIdKey)
                                    recentStudentIds = emptyList()
                                },
                                onOpenQuickDesk = { stu ->
                                    quickDeskInitialStudent = stu
                                    showQuickDeskDialog = true
                                }
                            )
                        }
                    }

                    // 2B. SCHOOL vs COACHING MODE & BATCH GROUPING HUB
                    item(key = "home_institution_mode_hub") {
                        InstitutionModeAndBatchCard(
                            uiState = uiState,
                            isHindi = isHindi,
                            onOpenStructureSetup = onNavigateToSchools,
                            onOpenMarksOrTests = onNavigateToMarks,
                            onOpenFees = { onOpenFeeManagementTab(0, null) },
                            onOpenStudents = onNavigateToStudents
                        )
                    }

                    // 2C. COMMUNITY CHAT, AI HELPER, VIDEO ROOM, PAY QR & OWNER ACCESS HUB
                    item(key = "home_suite_community_ai_hub") {
                        SuiteCommunityAndUtilitiesCard(
                            uiState = uiState,
                            isHindi = isHindi,
                            onOpenTeacherQuiz = { showTeacherQuizDialog = true }
                        )
                    }

                    // Optional Owner lapsed subscription reminder banner
                    if (showOwnerLapsedSubscriptionNotice && snapshot.roleMode == HomeRoleMode.OWNER_ADMIN) {
                        item(key = "owner_lapsed_sub_notice") {
                            OwnerLapsedSubscriptionNoticeBanner(
                                subscription = adsUiState.effectiveSubscription,
                                isHindi = isHindi,
                                onOpenSubscriptionScreen = onOpenSubscriptionScreen,
                                onDismiss = onDismissLapsedSubscriptionNotice
                            )
                        }
                    }

                    // N7: Owner-only student limit approaching (90%+) or over-limit alert banner
                    if (snapshot.roleMode == HomeRoleMode.OWNER_ADMIN &&
                        uiState.isOwner &&
                        (uiState.orgPlanStatus.shouldShowHomeApproachingBanner || uiState.orgPlanStatus.shouldShowHomeOverLimitBanner)
                    ) {
                        item(key = "home_plan_limit_banner") {
                            HomePlanLimitBanner(
                                planStatus = uiState.orgPlanStatus,
                                isHindi = isHindi,
                                onUpgradeClick = onOpenSubscriptionScreen
                            )
                        }
                    }

                    // 3+. ROLE-BASED DAILY WORK BODY
                    when (snapshot.roleMode) {
                        HomeRoleMode.NO_ACCESS -> {
                            item(key = "home_no_access") {
                                HomeNoAccessCard(isHindi = isHindi)
                            }
                        }

                        HomeRoleMode.OWNER_ADMIN -> {
                            if (snapshot.isEmptySchool && !uiState.isFirstTimeGuideSkipped) {
                                // Friendly onboarding guide instead of empty KPI/activity cards
                                item(key = "home_empty_school_guide") {
                                    HomeEmptySchoolSetupCard(
                                        hasClasses = snapshot.hasClassesInSchool,
                                        hasFeeStructure = snapshot.hasFeeStructureInSchool,
                                        isHindi = isHindi,
                                        showSkipButton = true,
                                        onAddClasses = onNavigateToSchools,
                                        onAddStudents = onOpenAddStudent,
                                        onSetFees = { onOpenFeeManagementTab(1, null) },
                                        onSkipGuide = onSkipFirstTimeGuide
                                    )
                                }
                                item(key = "home_shortcuts") {
                                    HomeShortcutsGridCard(
                                        shortcuts = displayedShortcuts,
                                        canEditShortcuts = snapshot.availableShortcuts.isNotEmpty(),
                                        isHindi = isHindi,
                                        onShortcutClick = handleShortcutClick,
                                        onEditClick = { showEditShortcutsDialog = true }
                                    )
                                }
                                if (showOnboardingChecklist) {
                                    item(key = "home_onboarding_checklist") {
                                        HomeOnboardingChecklistCard(
                                            state = onboardingChecklist,
                                            isHindi = isHindi,
                                            onStepClick = handleOnboardingChecklistStepClick,
                                            onDismiss = {
                                                isOnboardingChecklistDismissed = true
                                                prefsStore.setOnboardingChecklistDismissed(orgIdKey, schoolDocIdKey, true)
                                            }
                                        )
                                    }
                                }
                            } else {
                                if (showCompactGuide) {
                                    item(key = "home_compact_setup_guide") {
                                        HomeCompactSetupProgressCard(
                                            guide = legacyGuideSnapshot.firstTimeGuide,
                                            isHindi = isHindi,
                                            onStepClick = handleGuideStepClick,
                                            onSkipGuide = onSkipFirstTimeGuide
                                        )
                                    }
                                }
                                // Today 4 KPI cards
                                item(key = "home_owner_today_kpis") {
                                    OwnerTodayKpiGrid(
                                        kpi = snapshot.kpi,
                                        isLoading = isKpiLoading,
                                        isHindi = isHindi,
                                        onOpenAttendanceToday = {
                                            onNavigateToStudentAttendance(uiState.activeSchoolDocId.ifBlank { null }, todayIso)
                                        },
                                        onOpenTodayCollection = {
                                            if (onOpenFeeRegisterToday != null) {
                                                onOpenFeeRegisterToday()
                                            } else {
                                                onOpenFeeReportsSubView(0)
                                            }
                                        },
                                        onOpenDuesList = { onOpenFeeReportsSubView(1) },
                                        onOpenCashBookToday = { onOpenCashBookDate(todayIso) }
                                    )
                                }

                                // Customizable Shortcuts Grid (up to 8)
                                item(key = "home_shortcuts") {
                                    HomeShortcutsGridCard(
                                        shortcuts = displayedShortcuts,
                                        canEditShortcuts = snapshot.availableShortcuts.isNotEmpty(),
                                        isHindi = isHindi,
                                        onShortcutClick = handleShortcutClick,
                                        onEditClick = { showEditShortcutsDialog = true }
                                    )
                                }

                                if (showOnboardingChecklist) {
                                    item(key = "home_onboarding_checklist") {
                                        HomeOnboardingChecklistCard(
                                            state = onboardingChecklist,
                                            isHindi = isHindi,
                                            onStepClick = handleOnboardingChecklistStepClick,
                                            onDismiss = {
                                                isOnboardingChecklistDismissed = true
                                                prefsStore.setOnboardingChecklistDismissed(orgIdKey, schoolDocIdKey, true)
                                            }
                                        )
                                    }
                                }

                                // Needs Attention (hides section and shows calm "All caught up" when empty)
                                item(key = "home_needs_attention") {
                                    HomeNeedsAttentionSection(
                                        items = snapshot.attentionItems,
                                        isHindi = isHindi,
                                        onAttentionClick = handleAttentionClick
                                    )
                                }

                                // Today's Schedule + Recent Activity (side-by-side 2 columns on Expanded/Medium tablets)
                                adaptiveScheduleAndActivityItems(
                                    todayScheduleItems = snapshot.todayScheduleItems,
                                    recentReceipts = snapshot.recentReceipts,
                                    recentStudents = snapshot.recentStudents,
                                    isHindi = isHindi,
                                    onScheduleItemClick = handleScheduleClick,
                                    onOpenReceipt = onOpenFeeReceipt,
                                    onOpenStudentProfile = handleOpenStudent,
                                    onOpenFeeRegister = onOpenFeeRegister ?: onOpenFeeRegisterToday
                                )
                            }
                        }

                        HomeRoleMode.TEACHER -> {
                            item(key = "home_teacher_daily_work") {
                                TeacherDailyWorkSection(
                                    snapshot = snapshot,
                                    myDay = teacherMyDay,
                                    classTeacherCards = classTeacherCards,
                                    ownExamDuties = uiState.ownExamDuties,
                                    ownSalarySlips = uiState.ownTeacherSalarySlips,
                                    canViewClassDiary = uiState.canViewClassDiary,
                                    canViewMarks = uiState.canView(AppModule.MARKS),
                                    isHindi = isHindi,
                                    onTakeAttendanceSection = onTakeStudentAttendanceSection,
                                    onOpenAttendanceOverview = {
                                        onNavigateToStudentAttendance(uiState.activeSchoolDocId.ifBlank { null }, todayIso)
                                    },
                                    onOpenPendingMarks = onNavigateToPendingMarks,
                                    onOpenTimetable = onNavigateToTimetable,
                                    onOpenSubstitutionsToday = { onOpenTimetableSubstitutions(todayIso) },
                                    onOpenExamDuties = onOpenExamDuties,
                                    onOpenClassDiary = onNavigateToClassDiary,
                                    onEditOwnProfile = onEditOwnTeacherProfile,
                                    onPrintSalarySlip = onPrintOwnSalarySlip
                                )
                            }

                            if (teacherCurriculumReminders.hasAny) {
                                item(key = "home_teacher_curriculum_reminders") {
                                    TeacherCurriculumReminderHomeCard(
                                        reminders = teacherCurriculumReminders,
                                        isHindi = isHindi,
                                        onOpenCurriculum = onNavigateToCurriculum
                                    )
                                }
                            }

                            if (displayedShortcuts.isNotEmpty() || snapshot.availableShortcuts.isNotEmpty()) {
                                item(key = "home_shortcuts") {
                                    HomeShortcutsGridCard(
                                        shortcuts = displayedShortcuts,
                                        canEditShortcuts = snapshot.availableShortcuts.isNotEmpty(),
                                        isHindi = isHindi,
                                        onShortcutClick = handleShortcutClick,
                                        onEditClick = { showEditShortcutsDialog = true }
                                    )
                                }
                            }

                            item(key = "home_needs_attention") {
                                HomeNeedsAttentionSection(
                                    items = snapshot.attentionItems,
                                    isHindi = isHindi,
                                    onAttentionClick = handleAttentionClick
                                )
                            }

                            if (snapshot.todayScheduleItems.isNotEmpty()) {
                                item(key = "home_today_schedule") {
                                    HomeTodayScheduleCard(
                                        items = snapshot.todayScheduleItems,
                                        isHindi = isHindi,
                                        onScheduleItemClick = handleScheduleClick
                                    )
                                }
                            }
                        }

                        HomeRoleMode.FEE_CLERK -> {
                            item(key = "home_fee_clerk_daily_work") {
                                FeeClerkDailyWorkSection(
                                    snapshot = snapshot,
                                    isLoading = isKpiLoading,
                                    isHindi = isHindi,
                                    onCollectFee = { onOpenFeeManagementTab(0, null) },
                                    onOpenTodayCollection = {
                                        if (onOpenFeeRegisterToday != null) {
                                            onOpenFeeRegisterToday()
                                        } else {
                                            onOpenFeeReportsSubView(0)
                                        }
                                    },
                                    onOpenDuesList = { onOpenFeeReportsSubView(1) },
                                    onOpenSendQueue = { onOpenFeeManagementTab(3, null) }
                                )
                            }

                            if (displayedShortcuts.isNotEmpty() || snapshot.availableShortcuts.isNotEmpty()) {
                                item(key = "home_shortcuts") {
                                    HomeShortcutsGridCard(
                                        shortcuts = displayedShortcuts,
                                        canEditShortcuts = snapshot.availableShortcuts.isNotEmpty(),
                                        isHindi = isHindi,
                                        onShortcutClick = handleShortcutClick,
                                        onEditClick = { showEditShortcutsDialog = true }
                                    )
                                }
                            }

                            item(key = "home_needs_attention") {
                                HomeNeedsAttentionSection(
                                    items = snapshot.attentionItems,
                                    isHindi = isHindi,
                                    onAttentionClick = handleAttentionClick
                                )
                            }

                            if (snapshot.recentReceipts.isNotEmpty()) {
                                item(key = "home_recent_activity") {
                                    HomeRecentActivityCard(
                                        recentReceipts = snapshot.recentReceipts,
                                        recentStudents = emptyList(),
                                        isHindi = isHindi,
                                        onOpenReceipt = onOpenFeeReceipt,
                                        onOpenStudentProfile = handleOpenStudent,
                                        onOpenFeeRegister = onOpenFeeRegister ?: onOpenFeeRegisterToday
                                    )
                                }
                            }
                        }

                        HomeRoleMode.VIEW_ONLY -> {
                            item(key = "home_view_only_kpis") {
                                OwnerTodayKpiGrid(
                                    kpi = snapshot.kpi,
                                    isLoading = isKpiLoading,
                                    isHindi = isHindi,
                                    onOpenAttendanceToday = {
                                        onNavigateToStudentAttendance(uiState.activeSchoolDocId.ifBlank { null }, todayIso)
                                    },
                                    onOpenTodayCollection = {
                                        if (onOpenFeeRegisterToday != null) {
                                            onOpenFeeRegisterToday()
                                        } else {
                                            onOpenFeeReportsSubView(0)
                                        }
                                    },
                                    onOpenDuesList = { onOpenFeeReportsSubView(1) },
                                    onOpenCashBookToday = { onOpenCashBookDate(todayIso) }
                                )
                            }

                            if (displayedShortcuts.isNotEmpty() || snapshot.availableShortcuts.isNotEmpty()) {
                                item(key = "home_shortcuts") {
                                    HomeShortcutsGridCard(
                                        shortcuts = displayedShortcuts,
                                        canEditShortcuts = snapshot.availableShortcuts.isNotEmpty(),
                                        isHindi = isHindi,
                                        onShortcutClick = handleShortcutClick,
                                        onEditClick = { showEditShortcutsDialog = true }
                                    )
                                }
                            }

                            item(key = "home_needs_attention") {
                                HomeNeedsAttentionSection(
                                    items = snapshot.attentionItems,
                                    isHindi = isHindi,
                                    onAttentionClick = handleAttentionClick
                                )
                            }

                            adaptiveScheduleAndActivityItems(
                                todayScheduleItems = snapshot.todayScheduleItems,
                                recentReceipts = snapshot.recentReceipts,
                                recentStudents = snapshot.recentStudents,
                                isHindi = isHindi,
                                onScheduleItemClick = handleScheduleClick,
                                onOpenReceipt = onOpenFeeReceipt,
                                onOpenStudentProfile = handleOpenStudent,
                                onOpenFeeRegister = onOpenFeeRegister ?: onOpenFeeRegisterToday
                            )
                        }
                    }

                    if (snapshot.roleMode != HomeRoleMode.NO_ACCESS) {
                        item(key = "home_grouped_modules") {
                            HomeModuleLauncherCard(
                                uiState = uiState,
                                isHindi = isHindi,
                                onNavigateToAttendance = {
                                    onNavigateToStudentAttendance(uiState.activeSchoolDocId.ifBlank { null }, todayIso)
                                },
                                onNavigateToMarks = onNavigateToMarks,
                                onNavigateToExams = onNavigateToExams,
                                onNavigateToTimetable = onNavigateToTimetable,
                                onNavigateToReports = onNavigateToReports,
                                onNavigateToResultAnalysis = onNavigateToResultAnalysis,
                                onNavigateToFees = onNavigateToFeeManagement,
                                onNavigateToCashBook = onNavigateToCashBook,
                                onNavigateToSalary = onNavigateToSalary,
                                onNavigateToStock = onNavigateToStock,
                                onNavigateToStudentRegister = onNavigateToStudentRegister,
                                onNavigateToEnquiry = onNavigateToEnquiry,
                                onNavigateToTeachers = onNavigateToTeachers,
                                onNavigateToMembers = onNavigateToMembers,
                                onNavigateToGatePass = onNavigateToGatePass,
                                onNavigateToClassDiary = onNavigateToClassDiary,
                                onNavigateToRemarks = onNavigateToStudentRemarks,
                                onNavigateToBirthdays = onNavigateToBirthdays,
                                onNavigateToCertificates = onNavigateToCertificates,
                                onNavigateToTransport = onNavigateToTransport,
                                onNavigateToSettings = onNavigateToSettings,
                                onNavigateToBackupExport = onNavigateToBackupExport,
                                onOpenSubscriptionScreen = onOpenSubscriptionScreen,
                                modifier = Modifier.staggerEnterOnce(5)
                            )
                        }
                    }
                }
            }
        }

        if (showEditShortcutsDialog) {
            EditHomeShortcutsDialog(
                availableShortcuts = snapshot.availableShortcuts,
                currentPinned = displayedShortcuts,
                isHindi = isHindi,
                onDismiss = { showEditShortcutsDialog = false },
                onSave = { updated ->
                    prefsStore.savePinnedShortcuts(userIdKey, roleKey, updated)
                    savedShortcuts = updated
                    showEditShortcutsDialog = false
                },
                onResetToDefaults = {
                    prefsStore.resetPinnedShortcuts(userIdKey, roleKey)
                    savedShortcuts = null
                }
            )
        }

        if (showQuickDeskDialog) {
            StudentQuickDeskDialog(
                uiState = uiState,
                offlinePrefs = offlinePrefs,
                initialStudent = quickDeskInitialStudent,
                isHindi = isHindi,
                onCollectFee = { stu -> onOpenFeeManagementTab(0, stu) },
                onOpenStudentProfile = { stu ->
                    handleOpenStudent(stu, uiState.studentDocIdFor(stu.id))
                },
                onOpenTransport = onNavigateToTransport,
                onOpenGatePass = onNavigateToGatePass,
                onDismiss = { showQuickDeskDialog = false }
            )
        }

        if (showTeacherQuizDialog) {
            TeacherOfflineQuizDialog(
                isHindi = isHindi,
                onDismiss = { showTeacherQuizDialog = false }
            )
        }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.adaptiveScheduleAndActivityItems(
    todayScheduleItems: List<HomeScheduleItem>,
    recentReceipts: List<com.example.domain.HomeRecentReceiptItem>,
    recentStudents: List<com.example.domain.HomeRecentStudentItem>,
    isHindi: Boolean,
    onScheduleItemClick: (HomeScheduleItem) -> Unit,
    onOpenReceipt: (FeeReceiptRecord) -> Unit,
    onOpenStudentProfile: (StudentEntity, String) -> Unit,
    onOpenFeeRegister: (() -> Unit)?
) {
    val hasSchedule = todayScheduleItems.isNotEmpty()
    val hasRecent = recentReceipts.isNotEmpty() || recentStudents.isNotEmpty()
    when {
        hasSchedule && hasRecent -> {
            item(key = "home_schedule_recent_adaptive") {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useTwoColumns = AdaptiveLayoutRules.shouldUseTwoColumns(
                        maxWidth = maxWidth,
                        fontScale = LocalDensity.current.fontScale
                    )
                    if (useTwoColumns) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeTodayScheduleCard(
                                items = todayScheduleItems,
                                isHindi = isHindi,
                                onScheduleItemClick = onScheduleItemClick,
                                modifier = Modifier.weight(1f)
                            )
                            HomeRecentActivityCard(
                                recentReceipts = recentReceipts,
                                recentStudents = recentStudents,
                                isHindi = isHindi,
                                onOpenReceipt = onOpenReceipt,
                                onOpenStudentProfile = onOpenStudentProfile,
                                onOpenFeeRegister = onOpenFeeRegister,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeTodayScheduleCard(
                                items = todayScheduleItems,
                                isHindi = isHindi,
                                onScheduleItemClick = onScheduleItemClick
                            )
                            HomeRecentActivityCard(
                                recentReceipts = recentReceipts,
                                recentStudents = recentStudents,
                                isHindi = isHindi,
                                onOpenReceipt = onOpenReceipt,
                                onOpenStudentProfile = onOpenStudentProfile,
                                onOpenFeeRegister = onOpenFeeRegister
                            )
                        }
                    }
                }
            }
        }
        hasSchedule -> {
            item(key = "home_today_schedule") {
                HomeTodayScheduleCard(
                    items = todayScheduleItems,
                    isHindi = isHindi,
                    onScheduleItemClick = onScheduleItemClick
                )
            }
        }
        hasRecent -> {
            item(key = "home_recent_activity") {
                HomeRecentActivityCard(
                    recentReceipts = recentReceipts,
                    recentStudents = recentStudents,
                    isHindi = isHindi,
                    onOpenReceipt = onOpenReceipt,
                    onOpenStudentProfile = onOpenStudentProfile,
                    onOpenFeeRegister = onOpenFeeRegister
                )
            }
        }
    }
}
