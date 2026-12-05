package com.example.ui

import android.app.Activity
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.data.cloud.LocalMigrationSummary
import com.example.domain.AppModule
import com.example.domain.FeeRegisterDatePreset
import com.example.domain.PlayBillingUiSnapshot
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.calmScreenEnterTransition
import com.example.ui.theme.calmScreenExitTransition
import com.example.ui.theme.calmScreenPopEnterTransition
import com.example.ui.theme.calmScreenPopExitTransition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun WorkspaceNavHost(
    viewModel: SchoolViewModel,
    navState: WorkspaceNavState,
    uiStateState: State<SchoolUiState>,
    homePdfStateState: State<TimetablePdfPreviewState>,
    workspaceAdsUiStateState: State<AdsUiState>,
    workspaceBillingStateState: State<PlayBillingUiSnapshot>,
    dismissedLapsedNoticeMarkerState: State<Long>,
    workspaceActivity: Activity?,
    snackbarHostState: SnackbarHostState,
    appScope: CoroutineScope,
    localMigrationSummary: LocalMigrationSummary,
    onSwitchOrganisation: (String?) -> Unit,
    onSignOut: () -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    onDeleteAccountClick: () -> Unit
) {
    val navController = navState.navController
    val motion = LocalMotionConfig.current

    NavHost(
        navController = navController,
        startDestination = AppRoutes.ROUTE_DASHBOARD,
        enterTransition = { calmScreenEnterTransition(motion) },
        exitTransition = { calmScreenExitTransition(motion) },
        popEnterTransition = { calmScreenPopEnterTransition(motion) },
        popExitTransition = { calmScreenPopExitTransition(motion) }
    ) {
        composable(AppRoutes.ROUTE_DASHBOARD) {
            val uiState = uiStateState.value
            val homePdfState = homePdfStateState.value
            val workspaceAdsUiState = workspaceAdsUiStateState.value
            val dismissedLapsedNoticeMarker = dismissedLapsedNoticeMarkerState.value
            val canOpenStudentRegister = uiState.canViewStudentRegister || uiState.canView(AppModule.STUDENTS)

            DashboardScreen(
                uiState = uiState,
                onSessionSelected = viewModel::selectSession,
                onClassSelected = viewModel::selectClass,
                onSectionSelected = viewModel::selectSection,
                onStudentSelected = viewModel::selectStudent,
                onDeleteLegacyMarks = viewModel::deleteLegacyMarksData,
                onNavigateToSchools = { navState.openSchoolsScreen(uiState) },
                onNavigateToStudents = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REGISTER, uiState)
                },
                onNavigateToMarks = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_MARKS, uiState)
                },
                onNavigateToCoScholastic = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_COSCHOLASTIC, uiState)
                },
                onNavigateToReports = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_REPORTS, uiState)
                },
                onNavigateToMembers = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_MEMBERS, uiState)
                },
                onNavigateToTeachers = {
                    if (uiState.canView(AppModule.TEACHERS)) {
                        navController.navigate(AppRoutes.ROUTE_TEACHERS) { launchSingleTop = true }
                    }
                },
                onNavigateToTimetable = {
                    if (uiState.canView(AppModule.TIMETABLE)) {
                        navState.timetableJumpTab = null
                        navState.timetableJumpSubsDate = null
                        navController.navigate(AppRoutes.ROUTE_TIMETABLE) { launchSingleTop = true }
                    }
                },
                onNavigateToPendingMarks = {
                    if (uiState.canView(AppModule.MARKS)) {
                        navController.navigate(AppRoutes.ROUTE_PENDING_MARKS) { launchSingleTop = true }
                    }
                },
                onNavigateToWorkloadReport = {
                    if (uiState.canView(AppModule.TIMETABLE) || uiState.canView(AppModule.TEACHERS)) {
                        navController.navigate(AppRoutes.ROUTE_WORKLOAD_REPORT) { launchSingleTop = true }
                    }
                },
                onNavigateToTeacherAttendance = {
                    if (uiState.canView(AppModule.TIMETABLE)) {
                        navController.navigate(AppRoutes.ROUTE_TEACHER_ATTENDANCE) { launchSingleTop = true }
                    }
                },
                onNavigateToStudentAttendance = { schDocId, dateIso ->
                    if (uiState.canAccessStudentAttendance) {
                        navState.attendanceJumpSchoolDocId = schDocId
                        navState.attendanceJumpClassName = null
                        navState.attendanceJumpSection = null
                        navState.attendanceJumpDateIso = dateIso
                        navState.attendanceJumpTab = 0
                        navController.navigate(AppRoutes.ROUTE_STUDENT_ATTENDANCE) { launchSingleTop = true }
                    }
                },
                onTakeStudentAttendanceSection = { schDocId, cls, sec, dateIso ->
                    if (uiState.canAccessStudentAttendance) {
                        navState.attendanceJumpSchoolDocId = schDocId
                        navState.attendanceJumpClassName = cls
                        navState.attendanceJumpSection = sec
                        navState.attendanceJumpDateIso = dateIso
                        navState.attendanceJumpTab = 0
                        navController.navigate(AppRoutes.ROUTE_STUDENT_ATTENDANCE) { launchSingleTop = true }
                    }
                },
                onNavigateToStudentRegister = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REGISTER, uiState)
                },
                onNavigateToFeeManagement = {
                    if (uiState.canViewFees) {
                        navState.feeJumpInitialTab = 0
                        navState.feeJumpPreselectedStudent = null
                        navController.navigate(AppRoutes.ROUTE_FEE_MANAGEMENT) { launchSingleTop = true }
                    }
                },
                onNavigateToCertificates = {
                    if (uiState.canViewCertificates) {
                        navState.certificateJumpStudentId = null
                        navController.navigate(AppRoutes.ROUTE_CERTIFICATES) { launchSingleTop = true }
                    }
                },
                onNavigateToCashBook = {
                    if (uiState.canViewCashBook) {
                        navController.navigate(AppRoutes.ROUTE_CASH_BOOK) { launchSingleTop = true }
                    }
                },
                onNavigateToEnquiry = {
                    if (uiState.canViewEnquiry) {
                        navController.navigate(AppRoutes.ROUTE_ENQUIRY) { launchSingleTop = true }
                    }
                },
                onNavigateToExams = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_EXAMS, uiState)
                },
                onOpenExamDuties = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_MY_EXAM_DUTIES, uiState)
                },
                onNavigateToStock = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_STOCK, uiState)
                },
                onNavigateToTransport = {
                    if (uiState.canViewTransport) {
                        navState.transportJumpTab = 0
                        navState.navigateSectionChild(AppRoutes.ROUTE_TRANSPORT, uiState)
                    }
                },
                onNavigateToTransportVehiclesDocs = {
                    if (uiState.canViewTransport) {
                        navState.transportJumpTab = 3
                        navState.navigateSectionChild(AppRoutes.ROUTE_TRANSPORT, uiState)
                    }
                },
                onNavigateToSalary = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_SALARY, uiState)
                },
                onNavigateToSessionPromotion = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_SESSION_PROMOTION, uiState)
                },
                onNavigateToBulkImport = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_BULK_IMPORT, uiState)
                },
                onNavigateToBackupExport = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_BACKUP_EXPORT, uiState)
                },
                onNavigateToResultAnalysis = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_RESULT_ANALYSIS, uiState)
                },
                onNavigateToClassDiary = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_CLASS_DIARY, uiState)
                },
                onNavigateToBirthdays = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_BIRTHDAYS, uiState)
                },
                onNavigateToStudentRemarks = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REMARKS, uiState)
                },
                onNavigateToGatePass = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_GATE_PASS, uiState)
                },
                onPrintOwnSalarySlip = { slip, pageSize ->
                    viewModel.generateSalarySlipPdfAndPreview(slip, pageSize)
                },
                onOpenPendingMarksItem = { item ->
                    if (uiState.canView(AppModule.MARKS)) {
                        viewModel.focusSchoolClassSection(item.schoolDocId, item.className, item.section)
                        navState.pendingMarksJumpTarget = item.exam to item.subjectName
                        navState.navigateSectionChild(AppRoutes.ROUTE_MARKS, uiState)
                    }
                },
                onOpenCoScholasticSection = { schId, cls, sec ->
                    if (uiState.canView(AppModule.CO_SCHOLASTIC)) {
                        viewModel.focusSchoolClassSection(schId, cls, sec)
                        navState.navigateSectionChild(AppRoutes.ROUTE_COSCHOLASTIC, uiState)
                    }
                },
                onEditOwnTeacherProfile = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_TEACHER_PROFILE, uiState)
                },
                onNavigateToSettings = {
                    navState.focusBackupSection = false
                    navState.navigateSectionChild(AppRoutes.ROUTE_SETTINGS, uiState)
                },
                onNavigateToBackup = {
                    if (uiState.canUseBackupExport) {
                        navState.navigateSectionChild(AppRoutes.ROUTE_BACKUP_EXPORT, uiState)
                    } else {
                        navState.focusBackupSection = true
                        navState.navigateSectionChild(AppRoutes.ROUTE_SETTINGS, uiState)
                    }
                },
                onOpenStudentMarks = { student ->
                    if (uiState.canView(AppModule.MARKS)) {
                        viewModel.focusStudent(student)
                        navState.navigateSectionChild(AppRoutes.ROUTE_MARKS, uiState)
                    }
                },
                onOpenStudentCoScholastic = { student ->
                    if (uiState.canView(AppModule.CO_SCHOLASTIC)) {
                        viewModel.focusStudent(student)
                        navState.navigateSectionChild(AppRoutes.ROUTE_COSCHOLASTIC, uiState)
                    }
                },
                onOpenStudentReport = { student ->
                    if (uiState.canView(AppModule.REPORTS)) {
                        viewModel.focusStudent(student)
                        navState.navigateSectionChild(AppRoutes.ROUTE_REPORTS, uiState)
                    }
                },
                onOpenStudentProfile = { student ->
                    navState.openStudentProfile(student, uiState, viewModel)
                },
                onOpenFeeManagementTab = { tabIdx, preselected ->
                    if (uiState.canViewFees) {
                        navState.feeJumpInitialTab = tabIdx
                        navState.feeJumpPreselectedStudent = preselected
                        navController.navigate(AppRoutes.ROUTE_FEE_MANAGEMENT) { launchSingleTop = true }
                    }
                },
                onOpenTimetableSubstitutions = { dateIso ->
                    if (uiState.canView(AppModule.TIMETABLE)) {
                        navState.timetableJumpTab = 4 // TimetableTab.LEAVE_SUBS
                        navState.timetableJumpSubsDate = dateIso
                        navController.navigate(AppRoutes.ROUTE_TIMETABLE) { launchSingleTop = true }
                    }
                },
                onToggleHindiLabels = viewModel::toggleHindiLabels,
                onSyncStatusClick = { navState.showSyncDetailDialog = true },
                onSkipFirstTimeGuide = {
                    viewModel.setFirstTimeGuideSkipped(true)
                    val isHi = uiState.phase10HindiLabels
                    appScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result = snackbarHostState.showSnackbar(
                            message = p10Label(
                                isHi,
                                "सेटअप गाइड छुपा दी गई। ऊपर से कभी भी फिर खोलें।",
                                "Setup guide hidden. Reopen anytime from the header."
                            ),
                            actionLabel = p10Label(isHi, "वापस लाएँ", "Undo"),
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.setFirstTimeGuideSkipped(false)
                        }
                    }
                },
                onReopenFirstTimeGuide = {
                    viewModel.setFirstTimeGuideSkipped(false)
                },
                adsUiState = workspaceAdsUiState,
                onWatchRewardedAd = {
                    viewModel.watchRewardedAdForAdFreeTime(workspaceActivity)
                },
                showOwnerLapsedSubscriptionNotice = workspaceAdsUiState.shouldShowLapsedNoticeToOwner(
                    isOwner = uiState.isOwner,
                    dismissedMarkerMs = dismissedLapsedNoticeMarker
                ),
                onOpenSubscriptionScreen = {
                    navController.navigate(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION) {
                        launchSingleTop = true
                    }
                },
                onDismissLapsedSubscriptionNotice = viewModel::dismissLapsedSubscriptionNotice,
                onSelectSchool = viewModel::selectSchool,
                onRefresh = viewModel::retrySync,
                onOpenFeeReportsSubView = { subViewIdx ->
                    if (uiState.canViewFees) {
                        navState.feeJumpInitialTab = 2
                        navState.feeJumpPreselectedStudent = null
                        navState.feeJumpReportsSubView = subViewIdx
                        navController.navigate(AppRoutes.ROUTE_FEE_MANAGEMENT) { launchSingleTop = true }
                    }
                },
                onOpenAddStudent = {
                    if (canOpenStudentRegister) {
                        navState.studentRegisterOpenAddJump = true
                        navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REGISTER, uiState)
                    }
                },
                onOpenAddEnquiry = {
                    if (uiState.canViewEnquiry) {
                        navState.enquiryOpenAddJump = true
                        navController.navigate(AppRoutes.ROUTE_ENQUIRY) { launchSingleTop = true }
                    }
                },
                onOpenCashBookDate = { dateIso ->
                    if (uiState.canViewCashBook) {
                        navState.cashBookJumpTab = 0
                        navState.cashBookJumpDateIso = dateIso
                        navController.navigate(AppRoutes.ROUTE_CASH_BOOK) { launchSingleTop = true }
                    }
                },
                onOpenPtmTab = {
                    if (uiState.canOpenStudentRemarksModule) {
                        navState.remarksJumpTab = 2
                        navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REMARKS, uiState)
                    }
                },
                onOpenFeeReceipt = { receipt ->
                    viewModel.generateFeeReceiptPdfPreview(receipt)
                },
                onOpenFeeRegisterToday = {
                    if (uiState.canViewFees) {
                        navState.feeRegisterJumpDatePreset = FeeRegisterDatePreset.TODAY
                        navState.feeRegisterJumpStudentId = null
                        navState.feeRegisterJumpStudentLabel = null
                        navState.feeRegisterJumpSearchQuery = null
                        navController.navigate(AppRoutes.ROUTE_FEE_REGISTER) { launchSingleTop = true }
                    }
                },
                onOpenFeeRegister = {
                    if (uiState.canViewFees) {
                        navState.feeRegisterJumpDatePreset = FeeRegisterDatePreset.ALL_DATES
                        navState.feeRegisterJumpStudentId = null
                        navState.feeRegisterJumpStudentLabel = null
                        navState.feeRegisterJumpSearchQuery = null
                        navController.navigate(AppRoutes.ROUTE_FEE_REGISTER) { launchSingleTop = true }
                    }
                }
            )
            if (homePdfState.isGenerating || homePdfState.generatedFile != null || homePdfState.error != null) {
                TimetablePdfPreviewDialog(
                    pdfState = homePdfState,
                    onSavePdfToUri = viewModel::saveTimetablePdfToUri,
                    onSaveZipToUri = viewModel::saveTimetableZipToUri,
                    onDismiss = viewModel::clearTimetablePdfPreview
                )
            }
        }

        composable(AppRoutes.ROUTE_SECTION_STUDENTS) {
            val uiState = uiStateState.value
            if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SECTION_STUDENTS, uiState)) {
                RequireModuleDemand(viewModel, ModuleKey.GATE_VISITOR)
                SectionHomePage(
                    section = NavSection.STUDENTS,
                    uiState = uiState,
                    onNavigateToRoute = { route ->
                        navState.resetJumpArgsBeforeOpening(route)
                        navState.navigateSectionChild(route, uiState)
                    },
                    onOpenLegalDoc = onOpenLegalDoc
                )
            } else {
                LaunchedEffect(Unit) {
                    navState.navigateTopLevel(AppRoutes.ROUTE_DASHBOARD, uiState)
                }
            }
        }

        composable(AppRoutes.ROUTE_SECTION_ACADEMICS) {
            val uiState = uiStateState.value
            if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SECTION_ACADEMICS, uiState)) {
                SectionHomePage(
                    section = NavSection.ACADEMICS,
                    uiState = uiState,
                    onNavigateToRoute = { route ->
                        navState.resetJumpArgsBeforeOpening(route)
                        navState.navigateSectionChild(route, uiState)
                    },
                    onOpenLegalDoc = onOpenLegalDoc
                )
            } else {
                LaunchedEffect(Unit) {
                    navState.navigateTopLevel(AppRoutes.ROUTE_DASHBOARD, uiState)
                }
            }
        }

        composable(AppRoutes.ROUTE_SECTION_FINANCE) {
            val uiState = uiStateState.value
            if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SECTION_FINANCE, uiState)) {
                SectionHomePage(
                    section = NavSection.FINANCE_OPS,
                    uiState = uiState,
                    onNavigateToRoute = { route ->
                        navState.resetJumpArgsBeforeOpening(route)
                        navState.navigateSectionChild(route, uiState)
                    },
                    onOpenLegalDoc = onOpenLegalDoc
                )
            } else {
                LaunchedEffect(Unit) {
                    navState.navigateTopLevel(AppRoutes.ROUTE_DASHBOARD, uiState)
                }
            }
        }

        composable(AppRoutes.ROUTE_SECTION_MANAGE) {
            val uiState = uiStateState.value
            SectionHomePage(
                section = NavSection.MANAGE,
                uiState = uiState,
                onNavigateToRoute = { route ->
                    navState.resetJumpArgsBeforeOpening(route)
                    navState.navigateSectionChild(route, uiState)
                },
                onOpenLegalDoc = onOpenLegalDoc
            )
        }

        addWorkspaceAcademicAndStudentRoutes(
            viewModel = viewModel,
            navState = navState,
            uiStateState = uiStateState,
            workspaceActivity = workspaceActivity
        )

        addWorkspaceFinanceAndSettingsRoutes(
            viewModel = viewModel,
            navState = navState,
            uiStateState = uiStateState,
            workspaceAdsUiStateState = workspaceAdsUiStateState,
            workspaceBillingStateState = workspaceBillingStateState,
            workspaceActivity = workspaceActivity,
            localMigrationSummary = localMigrationSummary,
            onSwitchOrganisation = onSwitchOrganisation,
            onSignOut = onSignOut,
            onOpenLegalDoc = onOpenLegalDoc,
            onDeleteAccountClick = onDeleteAccountClick
        )
    }
}
