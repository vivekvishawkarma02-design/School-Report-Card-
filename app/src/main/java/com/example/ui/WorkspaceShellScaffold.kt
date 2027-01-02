package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.feedback.AppFeedbackHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ads.AdMobController
import com.example.ads.findActivityOrNull
import com.example.data.StudentEntity
import com.example.data.cloud.LocalMigrationSummary
import com.example.domain.AppModule
import com.example.domain.ExamType
import com.example.domain.FeeMessageType
import com.example.domain.FeeRegisterDatePreset
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassBottomBarDefaults
import com.example.ui.designsystem.LoadingState
import com.example.ui.designsystem.LocalBottomAdClearance
import com.example.ui.designsystem.LocalEnforceStatusBarTopInsetsInGlassTopBar
import com.example.ui.designsystem.LocalInEdgeToEdgeShell
import com.example.ui.designsystem.LocalStatusBarTopInsetConsumed
import com.example.domain.i18n.suiteUiStr

internal class WorkspaceNavState(
    val navController: NavHostController,
    initialShowMigrationDialog: Boolean
) {
    var focusBackupSection by mutableStateOf(false)
    var showMigrationDialog by mutableStateOf(initialShowMigrationDialog)
    var showDeleteOrgDialog by mutableStateOf(false)
    var showSyncDetailDialog by mutableStateOf(false)
    var showConflictHistoryDialog by mutableStateOf(false)
    var pendingMarksJumpTarget by mutableStateOf<Pair<ExamType, String>?>(null)
    var timetableJumpTab by mutableStateOf<Int?>(null)
    var timetableJumpSubsDate by mutableStateOf<String?>(null)
    var attendanceJumpSchoolDocId by mutableStateOf<String?>(null)
    var attendanceJumpClassName by mutableStateOf<String?>(null)
    var attendanceJumpSection by mutableStateOf<String?>(null)
    var attendanceJumpDateIso by mutableStateOf<String?>(null)
    var attendanceJumpTab by mutableStateOf<Int?>(null)
    var feeJumpInitialTab by mutableStateOf(0)
    var feeJumpPreselectedStudent by mutableStateOf<StudentEntity?>(null)
    var feeJumpQueueMessageType by mutableStateOf<FeeMessageType?>(null)
    var feeJumpQueueMonthFilter by mutableStateOf<String?>(null)
    var feeJumpQueueRouteId by mutableStateOf<String?>(null)
    var feeOpenTemplatesJump by mutableStateOf(false)
    var transportJumpTab by mutableStateOf<Int?>(null)
    var transportOpenCategoriesJump by mutableStateOf(false)
    var certificateJumpStudentId by mutableStateOf<Long?>(null)
    var promotionJumpTab by mutableStateOf<Int?>(null)
    var teachersJumpTab by mutableStateOf<Int?>(null)
    var cashBookJumpTab by mutableStateOf<Int?>(null)
    var cashBookJumpDateIso by mutableStateOf<String?>(null)
    var feeJumpReportsSubView by mutableStateOf<Int?>(null)
    var studentRegisterOpenAddJump by mutableStateOf(false)
    var enquiryOpenAddJump by mutableStateOf(false)
    var remarksJumpTab by mutableStateOf<Int?>(null)
    var salaryJumpTab by mutableStateOf<Int?>(null)
    var birthdaysJumpTab by mutableStateOf<Int?>(null)
    var enquiryOpenSettingsJump by mutableStateOf(false)
    var remarksOpenCategoriesJump by mutableStateOf(false)
    var schoolProfileOpenSignaturesJump by mutableStateOf(false)
    var profileStudentId by mutableStateOf<Long?>(null)
    var profileInitialTab by mutableStateOf<StudentProfileTab?>(null)
    var feeRegisterJumpDatePreset by mutableStateOf<FeeRegisterDatePreset?>(null)
    var feeRegisterJumpStudentId by mutableStateOf<String?>(null)
    var feeRegisterJumpStudentLabel by mutableStateOf<String?>(null)
    var feeRegisterJumpSearchQuery by mutableStateOf<String?>(null)
    var marksheetRegisterJumpStudentId by mutableStateOf<String?>(null)
    var marksheetRegisterJumpStudentLabel by mutableStateOf<String?>(null)

    private val liveCurrentRoute: String
        get() = navController.currentBackStackEntry?.destination?.route ?: AppRoutes.ROUTE_DASHBOARD

    fun navigateTopLevel(route: String, uiState: SchoolUiState) {
        if (!AppNavigationRegistry.canAccessRoute(route, uiState)) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateSectionChild(route: String, uiState: SchoolUiState) {
        if (!AppNavigationRegistry.canAccessRoute(route, uiState)) return
        if (liveCurrentRoute != route) {
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    fun openStudentProfile(
        student: StudentEntity,
        uiState: SchoolUiState,
        viewModel: SchoolViewModel,
        initialTab: StudentProfileTab? = null
    ) {
        if (!uiState.canViewStudentProfile(student)) return
        profileStudentId = student.id
        profileInitialTab = initialTab
        viewModel.focusStudent(student)
        if (liveCurrentRoute != AppRoutes.ROUTE_STUDENT_PROFILE) {
            navController.navigate(AppRoutes.ROUTE_STUDENT_PROFILE) { launchSingleTop = true }
        }
    }

    fun openSchoolsScreen(uiState: SchoolUiState) {
        navigateSectionChild(AppRoutes.ROUTE_SCHOOLS, uiState)
    }

    fun resetJumpArgsBeforeOpening(route: String) {
        when (route) {
            AppRoutes.ROUTE_TIMETABLE -> {
                timetableJumpTab = null
                timetableJumpSubsDate = null
            }
            AppRoutes.ROUTE_STUDENT_ATTENDANCE -> {
                attendanceJumpSchoolDocId = null
                attendanceJumpClassName = null
                attendanceJumpSection = null
                attendanceJumpDateIso = null
                attendanceJumpTab = null
            }
            AppRoutes.ROUTE_FEE_MANAGEMENT -> {
                feeJumpInitialTab = 0
                feeJumpPreselectedStudent = null
                feeJumpQueueMessageType = null
                feeJumpQueueMonthFilter = null
                feeJumpQueueRouteId = null
                feeOpenTemplatesJump = false
            }
            AppRoutes.ROUTE_CERTIFICATES -> certificateJumpStudentId = null
            AppRoutes.ROUTE_TRANSPORT -> {
                transportJumpTab = null
                transportOpenCategoriesJump = false
            }
            AppRoutes.ROUTE_SESSION_PROMOTION -> promotionJumpTab = null
            AppRoutes.ROUTE_TEACHERS -> teachersJumpTab = null
            AppRoutes.ROUTE_CASH_BOOK -> cashBookJumpTab = null
            AppRoutes.ROUTE_SALARY -> salaryJumpTab = null
            AppRoutes.ROUTE_BIRTHDAYS -> birthdaysJumpTab = null
            AppRoutes.ROUTE_ENQUIRY -> enquiryOpenSettingsJump = false
            AppRoutes.ROUTE_STUDENT_REMARKS -> remarksOpenCategoriesJump = false
            AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE -> schoolProfileOpenSignaturesJump = false
            AppRoutes.ROUTE_SETTINGS -> focusBackupSection = false
            AppRoutes.ROUTE_FEE_REGISTER -> {
                feeRegisterJumpDatePreset = null
                feeRegisterJumpStudentId = null
                feeRegisterJumpStudentLabel = null
                feeRegisterJumpSearchQuery = null
            }
            AppRoutes.ROUTE_MARKSHEET_REGISTER -> {
                marksheetRegisterJumpStudentId = null
                marksheetRegisterJumpStudentLabel = null
            }
        }
    }

    fun executeSettingsJumpAction(action: SettingsJumpAction, uiState: SchoolUiState) {
        when (action) {
            SettingsJumpAction.OPEN_GROUP_PAGE -> {}
            SettingsJumpAction.OPEN_SCHOOLS -> openSchoolsScreen(uiState)
            SettingsJumpAction.OPEN_SCHOOL_CALENDAR -> {
                if (uiState.canAccessStudentAttendance) {
                    attendanceJumpSchoolDocId = uiState.activeSchoolDocId
                    attendanceJumpClassName = null
                    attendanceJumpSection = null
                    attendanceJumpDateIso = null
                    attendanceJumpTab = 1
                    navigateSectionChild(AppRoutes.ROUTE_STUDENT_ATTENDANCE, uiState)
                }
            }
            SettingsJumpAction.OPEN_TERM_INFO -> {
                navigateSectionChild(AppRoutes.ROUTE_COSCHOLASTIC, uiState)
            }
            SettingsJumpAction.OPEN_SESSION_PROMOTION_WIZARD -> {
                if (uiState.canViewSessionPromotion) {
                    promotionJumpTab = 0
                    navigateSectionChild(AppRoutes.ROUTE_SESSION_PROMOTION, uiState)
                }
            }
            SettingsJumpAction.OPEN_CLASS_ORDER -> {
                if (uiState.canViewSessionPromotion) {
                    promotionJumpTab = 2
                    navigateSectionChild(AppRoutes.ROUTE_SESSION_PROMOTION, uiState)
                }
            }
            SettingsJumpAction.OPEN_PERIOD_STRUCTURE -> {
                if (uiState.canView(AppModule.TEACHERS)) {
                    teachersJumpTab = 1
                    navigateSectionChild(AppRoutes.ROUTE_TEACHERS, uiState)
                }
            }
            SettingsJumpAction.OPEN_CLASS_ASSIGNMENTS -> {
                if (uiState.canView(AppModule.TEACHERS)) {
                    teachersJumpTab = 2
                    navigateSectionChild(AppRoutes.ROUTE_TEACHERS, uiState)
                }
            }
            SettingsJumpAction.OPEN_SUBJECT_RULES -> {
                if (uiState.canView(AppModule.TEACHERS)) {
                    teachersJumpTab = 4
                    navigateSectionChild(AppRoutes.ROUTE_TEACHERS, uiState)
                }
            }
            SettingsJumpAction.OPEN_MEMBERS -> {
                navigateSectionChild(AppRoutes.ROUTE_MEMBERS, uiState)
            }
            SettingsJumpAction.OPEN_FEE_STRUCTURE -> {
                if (uiState.canViewFees) {
                    feeJumpInitialTab = 1
                    feeJumpPreselectedStudent = null
                    feeOpenTemplatesJump = false
                    navigateSectionChild(AppRoutes.ROUTE_FEE_MANAGEMENT, uiState)
                }
            }
            SettingsJumpAction.OPEN_FEE_POLICY_RULES -> {
                if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_FEE_POLICY_RULES, uiState)) {
                    navigateSectionChild(AppRoutes.ROUTE_FEE_POLICY_RULES, uiState)
                }
            }
            SettingsJumpAction.OPEN_FEE_TEMPLATES -> {
                if (uiState.canViewFees) {
                    feeJumpInitialTab = 3
                    feeJumpPreselectedStudent = null
                    feeOpenTemplatesJump = true
                    navigateSectionChild(AppRoutes.ROUTE_FEE_MANAGEMENT, uiState)
                }
            }
            SettingsJumpAction.OPEN_CASH_BOOK_SETTINGS -> {
                if (uiState.canViewCashBook) {
                    cashBookJumpTab = 3
                    navigateSectionChild(AppRoutes.ROUTE_CASH_BOOK, uiState)
                }
            }
            SettingsJumpAction.OPEN_TRANSPORT_SETTINGS -> {
                if (uiState.canViewTransport) {
                    transportJumpTab = 3
                    transportOpenCategoriesJump = true
                    navigateSectionChild(AppRoutes.ROUTE_TRANSPORT, uiState)
                }
            }
            SettingsJumpAction.OPEN_SALARY_RULES -> {
                if (uiState.canViewSalary) {
                    salaryJumpTab = 3
                    navigateSectionChild(AppRoutes.ROUTE_SALARY, uiState)
                }
            }
            SettingsJumpAction.OPEN_ENQUIRY_SETTINGS -> {
                if (uiState.canViewEnquiry) {
                    enquiryOpenSettingsJump = true
                    navigateSectionChild(AppRoutes.ROUTE_ENQUIRY, uiState)
                }
            }
            SettingsJumpAction.OPEN_REMARK_CATEGORIES -> {
                if (uiState.canOpenStudentRemarksModule) {
                    remarksOpenCategoriesJump = true
                    navigateSectionChild(AppRoutes.ROUTE_STUDENT_REMARKS, uiState)
                }
            }
            SettingsJumpAction.OPEN_BIRTHDAY_SETTINGS -> {
                if (uiState.canViewBirthdays) {
                    birthdaysJumpTab = 1
                    navigateSectionChild(AppRoutes.ROUTE_BIRTHDAYS, uiState)
                }
            }
            SettingsJumpAction.OPEN_ZIP_BACKUP_EXPORT -> {
                if (uiState.canUseBackupExport) {
                    navigateSectionChild(AppRoutes.ROUTE_BACKUP_EXPORT, uiState)
                }
            }
            SettingsJumpAction.OPEN_SUBSCRIPTION -> {
                navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
            }
            SettingsJumpAction.OPEN_SIGNATURES_AND_SEAL -> {
                schoolProfileOpenSignaturesJump = true
                navigateSectionChild(AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE, uiState)
            }
            SettingsJumpAction.OPEN_PRIVACY_DATA_HUB -> {
                if (uiState.canManagePrivacyHub) {
                    navigateSectionChild(AppRoutes.ROUTE_PRIVACY_DATA_HUB, uiState)
                }
            }
        }
    }
}

@Composable
internal fun OrganisationWorkspace(
    viewModel: SchoolViewModel,
    localMigrationSummary: LocalMigrationSummary,
    shouldAutoPromptMigration: Boolean,
    jumpToMembersTrigger: Int = 0,
    onDismissAutoMigrationPrompt: () -> Unit,
    onSwitchOrganisation: (String?) -> Unit,
    onSignOut: () -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    onDeleteAccountClick: () -> Unit
) {
    val uiStateState = viewModel.uiState.collectAsStateWithLifecycle()
    val uiState by uiStateState
    val migrationProgress by viewModel.migrationProgress.collectAsStateWithLifecycle()
    val deleteOrgBackupExported by viewModel.deleteOrgBackupExported.collectAsStateWithLifecycle()
    val deleteOrgState by viewModel.deleteOrgState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navState = remember(navController) {
        WorkspaceNavState(
            navController = navController,
            initialShowMigrationDialog = shouldAutoPromptMigration
        )
    }
    LaunchedEffect(shouldAutoPromptMigration) {
        navState.showMigrationDialog = shouldAutoPromptMigration
    }

    val appScope = rememberCoroutineScope()
    val homePdfStateState = viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val reportPdfState by viewModel.pdfState.collectAsStateWithLifecycle()
    val anyPdfShowing = homePdfStateState.value.isGenerating ||
        homePdfStateState.value.generatedFile != null ||
        homePdfStateState.value.error != null ||
        reportPdfState.isGenerating ||
        reportPdfState.generatedFile != null ||
        reportPdfState.generatedZipFile != null
    LaunchedEffect(anyPdfShowing) {
        com.example.ads.AdTriggers.setPdfOrExportShowing(anyPdfShowing)
    }
    DisposableEffect(Unit) {
        onDispose { com.example.ads.AdTriggers.setPdfOrExportShowing(false) }
    }

    val workspaceAdsUiStateState = viewModel.adsUiState.collectAsStateWithLifecycle()
    val workspaceAdsUiState by workspaceAdsUiStateState
    val isConsentFormShowing by AdMobController.isConsentFormShowing.collectAsStateWithLifecycle()
    val interstitialClosedCount by com.example.ads.AdTriggers.interstitialClosedNormallyCount.collectAsStateWithLifecycle()
    var lastSeenInterstitialCount by remember { mutableIntStateOf(interstitialClosedCount) }
    var pendingQuickRewardForCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(interstitialClosedCount) {
        if (interstitialClosedCount > lastSeenInterstitialCount) {
            lastSeenInterstitialCount = interstitialClosedCount
            pendingQuickRewardForCount = interstitialClosedCount
        }
    }

    val workspaceBillingStateState = viewModel.billingUiState.collectAsStateWithLifecycle()
    val dismissedLapsedNoticeMarkerState = viewModel.dismissedLapsedNoticeMarkerMs.collectAsStateWithLifecycle()
    val workspaceContext = LocalContext.current
    val workspaceActivity = remember(workspaceContext) { workspaceContext.findActivityOrNull() }

    LaunchedEffect(
        uiState.isOnline,
        workspaceAdsUiState.effectiveSubscription.suppressesAllAds,
        workspaceAdsUiState.canRequestAdsFromConsent
    ) {
        if (uiState.isOnline && !workspaceAdsUiState.effectiveSubscription.suppressesAllAds) {
            AdMobController.gatherConsentAndInitializeIfAllowed(
                activity = workspaceActivity,
                isOnline = true,
                unitIds = workspaceAdsUiState.unitIds
            )
            if (workspaceAdsUiState.canRequestAdsFromConsent) {
                viewModel.preloadPdfCloseInterstitialIfEligible()
                viewModel.preloadAppOpenIfEligible()
            }
        }
    }

    // Immediate revocation safety: if admin removed this user, exit org workspace cleanly
    LaunchedEffect(uiState.membershipRevoked) {
        if (uiState.membershipRevoked) {
            onSwitchOrganisation("Your access to this organisation was revoked or changed.")
        }
    }

    // Loading state while org + own member profile initialize
    if (!uiState.isInitialized && uiState.currentMember == null) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            LoadingState(
                itemCount = 4,
                message = p10Label(uiState.phase10HindiLabels, "संगठन खुल रहा है…", "Opening organisation…"),
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
        return
    }

    // M13: Live safety guard for DRIVER / HELPER members opening the main school app
    val liveMember = uiState.currentMember
    if (liveMember != null && liveMember.isTransportOnly) {
        TransportOnlyAppGuardScreen(
            role = liveMember.orgRole,
            schoolName = uiState.activeOrg?.name.orEmpty(),
            isHindi = uiState.phase10HindiLabels,
            canSwitchOrganisation = true,
            onSwitchOrganisation = { onSwitchOrganisation(null) },
            onSignOut = onSignOut,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    // Teacher first-login profile onboarding gate
    val onboardingMember = uiState.currentMember
    if (uiState.needsTeacherProfile && onboardingMember != null) {
        AppFeedbackHost(
            controller = viewModel.feedbackController,
            isHindi = uiState.phase10HindiLabels
        ) {
            TeacherProfileOnboardingScreen(
                orgName = uiState.activeOrg?.name.orEmpty(),
                member = onboardingMember,
                availableClasses = uiState.schoolClasses.map { it.name }.distinct(),
                availableSubjects = uiState.subjects.map { it.name }.distinct(),
                onSaveProfile = { name, mobile, photo, subjects, classes ->
                    viewModel.completeTeacherProfile(name, mobile, photo, subjects, classes)
                },
                onSwitchOrg = { onSwitchOrganisation(null) },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val activeRegionalCode by com.example.domain.RegionalLanguageRegistry.activeLanguageCode.collectAsStateWithLifecycle()

    // Build 5-section navigation items from the single route registry
    val navItems = remember(
        uiState.currentMember,
        uiState.pendingJoinRequestCount,
        uiState.phase10HindiLabels,
        activeRegionalCode,
        uiState.ownExamDuties,
        uiState.teachers,
        uiState.activeSchool.id
    ) {
        AppNavigationRegistry.buildBottomNavItems(
            uiState = uiState,
            isHindi = uiState.phase10HindiLabels,
            regionalCode = activeRegionalCode
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppRoutes.ROUTE_DASHBOARD
    val isSubScreen = AppNavigationRegistry.isSubScreenRoute(currentRoute)
    val activeSection = AppNavigationRegistry.parentSectionFor(currentRoute)
    var restoredInitialTopRoute by remember(viewModel.orgId) { mutableStateOf(false) }

    LaunchedEffect(uiState.isInitialized, viewModel.orgId) {
        if (uiState.isInitialized && !restoredInitialTopRoute) {
            restoredInitialTopRoute = true
            val savedTopRoute = viewModel.offlinePrefs.getLastSelectedTopRoute(
                viewModel.currentUserId,
                viewModel.orgId
            )
            if (!savedTopRoute.isNullOrBlank() &&
                savedTopRoute != AppRoutes.ROUTE_DASHBOARD &&
                currentRoute == AppRoutes.ROUTE_DASHBOARD &&
                NavSection.entries.any { it.route == savedTopRoute } &&
                AppNavigationRegistry.canAccessRoute(savedTopRoute, uiState)
            ) {
                navState.navigateTopLevel(savedTopRoute, uiState)
            }
        }
    }

    LaunchedEffect(
        currentRoute,
        uiState.phase10HindiLabels,
        uiState.orgPlanStatus.currentPlan.id,
        uiState.isOwner,
        uiState.currentMember?.orgRole
    ) {
        if (restoredInitialTopRoute && NavSection.entries.any { it.route == currentRoute }) {
            viewModel.offlinePrefs.setLastSelectedTopRoute(
                viewModel.currentUserId,
                viewModel.orgId,
                currentRoute
            )
        }
        com.example.util.CrashReporter.updateContextKeys(
            screen = currentRoute,
            language = if (uiState.phase10HindiLabels) "hi" else "en",
            planId = uiState.orgPlanStatus.currentPlan.id,
            role = if (uiState.isOwner) "OWNER" else "OTHER"
        )
    }

    LaunchedEffect(jumpToMembersTrigger) {
        if (jumpToMembersTrigger > 0 && AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_MEMBERS, uiState)) {
            navState.navigateSectionChild(AppRoutes.ROUTE_MEMBERS, uiState)
        }
    }

    val incomingArchiveUri = com.example.LocalIncomingArchiveUri.current
    LaunchedEffect(incomingArchiveUri) {
        if (incomingArchiveUri != null && (uiState.isOwner || uiState.isAdmin)) {
            navState.navigateSectionChild(AppRoutes.ROUTE_LOCAL_ARCHIVE_3YR, uiState)
        }
    }

    BackHandler(enabled = !isSubScreen && activeSection != NavSection.HOME) {
        navState.navigateTopLevel(AppRoutes.ROUTE_DASHBOARD, uiState)
    }

    val appFeedbackHost = remember { com.example.ui.design.FeedbackHostController() }

    CompositionLocalProvider(
        com.example.ui.design.LocalAppFeedbackHost provides appFeedbackHost
    ) {
        com.example.ui.design.FeedbackHost(
            controller = appFeedbackHost,
            isHindi = uiState.phase10HindiLabels
        ) {
            AppFeedbackHost(
                controller = viewModel.feedbackController,
                isHindi = uiState.phase10HindiLabels
            ) {
                CompositionLocalProvider(
                    LocalOnFinishedPdfPreviewClosed provides { finishedOk ->
                        viewModel.onFinishedPdfPreviewClosed(workspaceActivity, finishedOk)
                    },
                    LocalEnforceStatusBarTopInsetsInGlassTopBar provides true,
                    LocalInEdgeToEdgeShell provides true
                ) {
            GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
                com.example.ui.designsystem.StatusBarScrimHost(modifier = Modifier.fillMaxSize()) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp
                        val showSchoolSwitcher = !isSubScreen && currentRoute != AppRoutes.ROUTE_DASHBOARD
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val imeVisible = com.example.ui.designsystem.LocalImeVisibleOverride.current
                            ?: (WindowInsets.ime.getBottom(density) > 0)
                        var bannerOccupyingSpace by remember(currentRoute) { mutableStateOf(false) }
                        var bannerCreativeHeightDp by remember(currentRoute) { mutableStateOf(0.dp) }

                        val quickRewardDecision = workspaceAdsUiState.quickRewardPanelDecision(
                            interstitialClosedNormally = pendingQuickRewardForCount > 0,
                            alreadyPromptedForThisInterstitial = pendingQuickRewardForCount == 0,
                            isImeOpen = imeVisible,
                            isDialogOrAppLockOpen = navState.showMigrationDialog ||
                                navState.showDeleteOrgDialog ||
                                navState.showSyncDetailDialog ||
                                navState.showConflictHistoryDialog ||
                                isConsentFormShowing,
                            isPdfOrExportOpen = anyPdfShowing
                        )
                        LaunchedEffect(quickRewardDecision.visible, quickRewardDecision.reason, pendingQuickRewardForCount) {
                            if (!quickRewardDecision.visible &&
                                pendingQuickRewardForCount > 0 &&
                                quickRewardDecision.reason != com.example.domain.QuickRewardPanelBlockReason.UI_BLOCKER_OPEN
                            ) {
                                pendingQuickRewardForCount = 0
                            }
                        }

                        Row(modifier = Modifier.fillMaxSize()) {
                            if (useRail && !isSubScreen) {
                                NavigationRail(
                                    containerColor = com.example.ui.theme.AppTheme.colors.solidSurface,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(
                                                WindowInsetsSides.Vertical + WindowInsetsSides.Start
                                            )
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .verticalScroll(rememberScrollState()),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        navItems.forEach { item ->
                                            val selected = activeSection.route == item.id
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { navState.navigateTopLevel(item.id, uiState) },
                                                icon = {
                                                    if (item.badgeCount > 0) {
                                                        BadgedBox(badge = { Badge { Text("${item.badgeCount}") } }) {
                                                            Icon(
                                                                imageVector = if (selected) item.selectedIcon else item.icon,
                                                                contentDescription = item.contentDescription
                                                            )
                                                        }
                                                    } else {
                                                        Icon(
                                                            imageVector = if (selected) item.selectedIcon else item.icon,
                                                            contentDescription = item.contentDescription
                                                        )
                                                    }
                                                },
                                                label = {
                                                    Text(
                                                        text = item.label,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                modifier = if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier
                                            )
                                        }
                                    }
                                }
                            }

                            FloatingBottomBarOverlayBox(
                                items = navItems,
                                selectedId = activeSection.route,
                                onSelect = { item -> navState.navigateTopLevel(item.id, uiState) },
                                showBottomBar = !useRail && !isSubScreen,
                                floating = com.example.ui.theme.AppTheme.architecture.floatingBottomBarPreferred,
                                applyNavigationBarInsets = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (showSchoolSwitcher) {
                                        SchoolSwitcherBar(
                                            uiState = uiState,
                                            onSelectSchool = viewModel::selectSchool,
                                            onManageSchools = { navState.openSchoolsScreen(uiState) },
                                            onSwitchOrganisation = { onSwitchOrganisation(null) },
                                            onSyncStatusClick = { navState.showSyncDetailDialog = true },
                                            onOpenConflictLog = { navState.showConflictHistoryDialog = true },
                                            onDismissConflicts = viewModel::dismissConflictBanner,
                                            onOpenSubscriptionScreen = {
                                                navState.navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
                                            },
                                            onOpenMessenger = {
                                                navState.navigateSectionChild(AppRoutes.ROUTE_MESSENGER, uiState)
                                            },
                                            onOpenAiHelper = {
                                                navState.navigateSectionChild(AppRoutes.ROUTE_AI_HELPER, uiState)
                                            },
                                            applyStatusBarInsets = true
                                        )
                                    }

                                    LaunchedEffect(currentRoute) {
                                        com.example.ads.AdTriggers.onRouteChanged(currentRoute)
                                    }

                                    val bannerSurface = com.example.domain.AdBannerAllowList.surfaceForRoute(currentRoute)
                                    val bannerEligibility = bannerSurface?.let { workspaceAdsUiState.bannerEligibility(it) }
                                    val bannerSlotAllowed = bannerSurface != null &&
                                        bannerEligibility != null &&
                                        isAdaptiveBannerSlotVisible(
                                            eligibility = bannerEligibility,
                                            bannerUnitId = workspaceAdsUiState.unitIds.bannerId,
                                            imeVisible = imeVisible
                                        )
                                    val activeAdClearance = if (bannerSlotAllowed && bannerOccupyingSpace && bannerCreativeHeightDp > 0.dp) {
                                        bannerCreativeHeightDp + ADAPTIVE_BANNER_BAR_GAP
                                    } else {
                                        0.dp
                                    }

                                    CompositionLocalProvider(
                                        LocalStatusBarTopInsetConsumed provides showSchoolSwitcher,
                                        com.example.ui.designsystem.LocalBottomOverlayConsumedByHost provides false,
                                        LocalBottomAdClearance provides activeAdClearance
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopCenter)
                                                    .fillMaxHeight()
                                                    .fillMaxWidth()
                                                    .widthIn(
                                                        max = com.example.ui.designsystem.AdaptiveContainerWidths.WorkspaceContentMaxWidth
                                                    )
                                            ) {
                                                WorkspaceNavHost(
                                                    viewModel = viewModel,
                                                    navState = navState,
                                                    uiStateState = uiStateState,
                                                    homePdfStateState = homePdfStateState,
                                                    workspaceAdsUiStateState = workspaceAdsUiStateState,
                                                    workspaceBillingStateState = workspaceBillingStateState,
                                                    dismissedLapsedNoticeMarkerState = dismissedLapsedNoticeMarkerState,
                                                    workspaceActivity = workspaceActivity,
                                                    appScope = appScope,
                                                    localMigrationSummary = localMigrationSummary,
                                                    onSwitchOrganisation = onSwitchOrganisation,
                                                    onSignOut = onSignOut,
                                                    onOpenLegalDoc = onOpenLegalDoc,
                                                    onDeleteAccountClick = onDeleteAccountClick
                                                )
                                            }

                                            if (bannerSurface != null && bannerEligibility != null) {
                                                AdaptiveAdBannerSlot(
                                                    eligibility = bannerEligibility,
                                                    canRequestAds = workspaceAdsUiState.canRequestAdsFromConsent,
                                                    bannerUnitId = workspaceAdsUiState.unitIds.bannerId,
                                                    isOnline = uiState.isOnline,
                                                    refreshIntervalSeconds = workspaceAdsUiState.remoteConfig.adsBannerRefreshSeconds,
                                                    routeLabel = currentRoute.orEmpty(),
                                                    testTagPrefix = "hub_${currentRoute.orEmpty()}",
                                                    onSlotVisibilityChanged = { visible ->
                                                        bannerOccupyingSpace = visible
                                                        if (!visible) bannerCreativeHeightDp = 0.dp
                                                    },
                                                    onVisibleCreativeHeightChanged = { heightDp ->
                                                        bannerCreativeHeightDp = heightDp
                                                    },
                                                    modifier = Modifier.align(Alignment.BottomCenter)
                                                )
                                            } else {
                                                bannerOccupyingSpace = false
                                                bannerCreativeHeightDp = 0.dp
                                            }

                                            val barTopClearance = com.example.ui.designsystem.LocalFloatingBottomBarTopFromBottom.current
                                            if (!isSubScreen && !imeVisible && currentRoute != AppRoutes.ROUTE_MESSENGER &&
                                                AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_MESSENGER, uiState)
                                            ) {
                                                SmallFloatingActionButton(
                                                    onClick = {
                                                        navState.navigateSectionChild(AppRoutes.ROUTE_MESSENGER, uiState)
                                                    },
                                                    containerColor = com.example.ui.theme.AppTheme.colors.primaryAccent,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(
                                                            end = 16.dp,
                                                            bottom = barTopClearance + activeAdClearance + 12.dp
                                                        )
                                                        .testTag("floating_messenger_quick_btn")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Forum,
                                                        contentDescription = com.example.domain.i18n.suiteUiStr(
                                                            uiState.phase10HindiLabels,
                                                            "कैंपस मैसेंजर",
                                                            "Campus Messenger"
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (quickRewardDecision.visible) {
                            val adHeightWithGap = if (bannerOccupyingSpace && bannerCreativeHeightDp > 0.dp) {
                                bannerCreativeHeightDp + ADAPTIVE_BANNER_BAR_GAP
                            } else {
                                0.dp
                            }
                            val barHeight = if (!useRail && !isSubScreen) {
                                GlassBottomBarDefaults.FloatingTotalReservedSpace
                            } else {
                                0.dp
                            }
                            val panelBottomClearance = (adHeightWithGap + barHeight + 16.dp).coerceAtLeast(20.dp)
                            QuickRewardOptInPanel(
                                quickMinutes = workspaceAdsUiState.quickRewardOfferMinutes,
                                isHindi = uiState.phase10HindiLabels,
                                isLoading = workspaceAdsUiState.isRewardedLoading,
                                bottomClearance = panelBottomClearance,
                                remainingAdFreeMs = workspaceAdsUiState.rewardedOfferStatus.remainingAdFreeMs,
                                onWatchVideo = {
                                    pendingQuickRewardForCount = 0
                                    viewModel.watchQuickRewardedAd(
                                        activity = workspaceActivity,
                                        quickMinutes = workspaceAdsUiState.quickRewardOfferMinutes
                                    )
                                },
                                onDismiss = {
                                    pendingQuickRewardForCount = 0
                                }
                            )
                        }

                        if (!uiState.isInitialized && uiState.schools.isEmpty()) {
                            com.example.ui.designsystem.LogoLoadingFullScreen(
                                message = suiteUiStr(uiState.phase10HindiLabels, "स्कूल डेटा लोड हो रहा है…", "Loading your school workspace…"),
                                isHindi = uiState.phase10HindiLabels
                            )
                        }
                    }
                }
            }
        }
    }
        }
    }

    WorkspaceDialogsHost(
        uiState = uiState,
        viewModel = viewModel,
        navState = navState,
        localMigrationSummary = localMigrationSummary,
        migrationProgress = migrationProgress,
        deleteOrgBackupExported = deleteOrgBackupExported,
        deleteOrgState = deleteOrgState,
        onDismissAutoMigrationPrompt = onDismissAutoMigrationPrompt,
        onSwitchOrganisation = onSwitchOrganisation
    )
}
