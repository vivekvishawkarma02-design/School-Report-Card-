package com.example.ui

import android.app.Activity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.domain.AppModule
import com.example.domain.FeeRegisterDatePreset

internal fun NavGraphBuilder.addWorkspaceAcademicAndStudentRoutes(
    viewModel: SchoolViewModel,
    navState: WorkspaceNavState,
    uiStateState: State<SchoolUiState>,
    workspaceActivity: Activity?
) {
    val navController = navState.navController

    composable(AppRoutes.ROUTE_MY_EXAM_DUTIES) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_MY_EXAM_DUTIES, uiState)) {
            MyExamDutiesScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_MARKS) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_MARKS, uiState)) {
            RequireModuleDemand(viewModel, ModuleKey.MARK_EDIT_LOGS, ModuleKey.DELETED_USERS)
            MarksEntryScreen(
                uiState = uiState,
                viewModel = viewModel,
                onNavigateToStudents = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REGISTER, uiState)
                },
                onNavigateToPendingMarks = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_PENDING_MARKS, uiState)
                },
                initialJumpExam = navState.pendingMarksJumpTarget?.first,
                initialJumpSubject = navState.pendingMarksJumpTarget?.second,
                onJumpConsumed = { navState.pendingMarksJumpTarget = null },
                onOpenStudentProfile = { student ->
                    navState.openStudentProfile(student, uiState, viewModel)
                },
                onBack = {
                    navController.popBackStack()
                    viewModel.onMarksScreenLeft(workspaceActivity)
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_REPORTS) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_REPORTS, uiState)) {
            RequireModuleDemand(viewModel, ModuleKey.SIGNATURE, ModuleKey.CO_SCHOLASTIC_TERM)
            if (uiState.canAccessMarksheetRegister) {
                RequireModuleDemand(viewModel, ModuleKey.MARKSHEET_REGISTER)
            }
            ReportsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onOpenMarksheetRegister = if (uiState.canAccessMarksheetRegister) { stuDocId, stuLabel ->
                    navState.marksheetRegisterJumpStudentId = stuDocId
                    navState.marksheetRegisterJumpStudentLabel = stuLabel
                    navController.navigate(AppRoutes.ROUTE_MARKSHEET_REGISTER) { launchSingleTop = true }
                } else null,
                onOpenUdiseExport = if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_UDISE_EXPORT, uiState)) {
                    { navState.navigateSectionChild(AppRoutes.ROUTE_UDISE_EXPORT, uiState) }
                } else null,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_UDISE_EXPORT) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_UDISE_EXPORT, uiState)) {
            UdiseExportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onFixStudent = { student ->
                    navState.openStudentProfile(
                        student = student,
                        uiState = uiState,
                        viewModel = viewModel,
                        initialTab = StudentProfileTab.COMPLETE_INFO
                    )
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_MARKSHEET_REGISTER) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_MARKSHEET_REGISTER, uiState)) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.MARKSHEET_REGISTER,
                ModuleKey.SIGNATURE,
                ModuleKey.DELETED_USERS
            )
            MarksheetRegisterScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialStudentIdFilter = navState.marksheetRegisterJumpStudentId,
                initialStudentLabel = navState.marksheetRegisterJumpStudentLabel,
                onInitialFilterConsumed = {
                    navState.marksheetRegisterJumpStudentId = null
                    navState.marksheetRegisterJumpStudentLabel = null
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_COSCHOLASTIC) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_COSCHOLASTIC, uiState)) {
            RequireModuleDemand(viewModel, ModuleKey.CO_SCHOLASTIC_TERM)
            CoScholasticScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_TEACHERS) {
        val uiState = uiStateState.value
        if (uiState.canView(AppModule.TEACHERS)) {
            RequireModuleDemand(viewModel, ModuleKey.SALARY, ModuleKey.TIMETABLE_ADMIN)
            TeachersAndAssignmentsScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialTabIndex = navState.teachersJumpTab,
                onInitialJumpConsumed = { navState.teachersJumpTab = null },
                onBack = {
                    navController.popBackStack()
                    viewModel.onTaskFinishedReturnFromList(workspaceActivity)
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_TIMETABLE) {
        val uiState = uiStateState.value
        if (uiState.canView(AppModule.TIMETABLE)) {
            RequireModuleDemand(viewModel, ModuleKey.TIMETABLE_ADMIN)
            TimetableScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {
                    navController.popBackStack()
                    viewModel.onTaskFinishedReturnFromList(workspaceActivity)
                },
                initialTabIndex = navState.timetableJumpTab,
                initialSubsDate = navState.timetableJumpSubsDate,
                onInitialJumpConsumed = {
                    navState.timetableJumpTab = null
                    navState.timetableJumpSubsDate = null
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_PENDING_MARKS) {
        val uiState = uiStateState.value
        if (uiState.canView(AppModule.MARKS)) {
            PendingMarksScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() },
                onOpenMarksForItem = { item ->
                    viewModel.focusSchoolClassSection(item.schoolDocId, item.className, item.section)
                    navState.pendingMarksJumpTarget = item.exam to item.subjectName
                    navState.navigateSectionChild(AppRoutes.ROUTE_MARKS, uiState)
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_WORKLOAD_REPORT) {
        val uiState = uiStateState.value
        if (uiState.canView(AppModule.TIMETABLE) || uiState.canView(AppModule.TEACHERS)) {
            WorkloadReportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_TEACHER_ATTENDANCE) {
        val uiState = uiStateState.value
        if (uiState.canView(AppModule.TIMETABLE)) {
            RequireModuleDemand(viewModel, ModuleKey.TEACHER_ATTENDANCE)
            TeacherAttendanceScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onJumpToSubstitutionsForDate = { dateIso ->
                    navState.timetableJumpTab = 4 // TimetableTab.LEAVE_SUBS
                    navState.timetableJumpSubsDate = dateIso
                    navController.navigate(AppRoutes.ROUTE_TIMETABLE) { launchSingleTop = true }
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_STUDENT_ATTENDANCE) {
        val uiState = uiStateState.value
        if (uiState.canAccessStudentAttendance) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.CO_SCHOLASTIC_TERM,
                ModuleKey.STUDENT_ATTENDANCE_LOGS,
                ModuleKey.DELETED_USERS
            )
            StudentAttendanceScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {
                    navController.popBackStack()
                    viewModel.onDailyAttendanceScreenLeft(workspaceActivity)
                },
                initialSchoolDocId = navState.attendanceJumpSchoolDocId,
                initialClassName = navState.attendanceJumpClassName,
                initialSection = navState.attendanceJumpSection,
                initialDateIso = navState.attendanceJumpDateIso,
                initialTabIndex = navState.attendanceJumpTab,
                onInitialJumpConsumed = {
                    navState.attendanceJumpSchoolDocId = null
                    navState.attendanceJumpClassName = null
                    navState.attendanceJumpSection = null
                    navState.attendanceJumpDateIso = null
                    navState.attendanceJumpTab = null
                },
                onOpenStudentProfile = { student ->
                    navState.openStudentProfile(student, uiState, viewModel)
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_STUDENT_REGISTER) {
        val uiState = uiStateState.value
        val canOpenStudentRegister = uiState.canViewStudentRegister || uiState.canView(AppModule.STUDENTS)
        if (canOpenStudentRegister) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.SESSION_BACKUP,
                ModuleKey.CERTIFICATES,
                ModuleKey.REMARKS_PTM,
                ModuleKey.GATE_VISITOR,
                ModuleKey.SIGNATURE,
                ModuleKey.CO_SCHOLASTIC_TERM
            )
            StudentRegisterScreen(
                viewModel = viewModel,
                onBack = {
                    if (!navController.popBackStack()) {
                        navState.navigateTopLevel(AppRoutes.ROUTE_DASHBOARD, uiState)
                    }
                },
                onOpenFeeCollectionForStudent = { student ->
                    if (uiState.canViewFees) {
                        navState.feeJumpInitialTab = 0
                        navState.feeJumpPreselectedStudent = student
                        navController.navigate(AppRoutes.ROUTE_FEE_MANAGEMENT) { launchSingleTop = true }
                    }
                },
                onOpenCertificatesForStudent = { student ->
                    if (uiState.canViewCertificates) {
                        navState.certificateJumpStudentId = student.id
                        navController.navigate(AppRoutes.ROUTE_CERTIFICATES) { launchSingleTop = true }
                    }
                },
                onOpenCoScholasticForStudent = { student ->
                    if (uiState.canView(AppModule.CO_SCHOLASTIC)) {
                        viewModel.focusStudent(student)
                        navController.navigate(AppRoutes.ROUTE_COSCHOLASTIC) { launchSingleTop = true }
                    }
                },
                onNavigateToTransport = {
                    if (uiState.canViewTransport) {
                        navState.transportJumpTab = 0
                        navController.navigate(AppRoutes.ROUTE_TRANSPORT) { launchSingleTop = true }
                    }
                },
                onOpenStudentProfile = { student ->
                    navState.openStudentProfile(student, uiState, viewModel)
                },
                initialOpenAddStudentDialog = navState.studentRegisterOpenAddJump,
                onInitialJumpConsumed = { navState.studentRegisterOpenAddJump = false },
                onOpenSubscriptionScreen = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_EXAMS) {
        val uiState = uiStateState.value
        if (uiState.canViewExams) {
            RequireModuleDemand(viewModel, ModuleKey.EXAMS_DETAIL, ModuleKey.SIGNATURE)
            ExamsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_RESULT_ANALYSIS) {
        val uiState = uiStateState.value
        if (uiState.canViewResultAnalysis) {
            RequireModuleDemand(viewModel, ModuleKey.SESSION_BACKUP)
            ResultAnalysisScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {
                    navController.popBackStack()
                    viewModel.onResultAnalysisBack(workspaceActivity)
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_CLASS_DIARY) {
        val uiState = uiStateState.value
        if (uiState.canViewClassDiary) {
            RequireModuleDemand(viewModel, ModuleKey.DIARY, ModuleKey.DELETED_USERS)
            ClassDiaryScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_CURRICULUM) {
        val uiState = uiStateState.value
        if (uiState.canAccessCurriculum) {
            CurriculumTrackerScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_LIBRARY) {
        val uiState = uiStateState.value
        if (uiState.canViewLibrary) {
            LibraryModuleScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_BIRTHDAYS) {
        val uiState = uiStateState.value
        if (uiState.canViewBirthdays) {
            BirthdaysScreen(
                viewModel = viewModel,
                initialTabIndex = navState.birthdaysJumpTab,
                onInitialJumpConsumed = { navState.birthdaysJumpTab = null },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_STUDENT_REMARKS) {
        val uiState = uiStateState.value
        if (uiState.canOpenStudentRemarksModule) {
            RequireModuleDemand(viewModel, ModuleKey.REMARKS_PTM, ModuleKey.DELETED_USERS)
            RemarksAndPtmScreen(
                viewModel = viewModel,
                initialOpenCategoryDialog = navState.remarksOpenCategoriesJump,
                initialTabIndex = navState.remarksJumpTab,
                onInitialJumpConsumed = {
                    navState.remarksOpenCategoriesJump = false
                    navState.remarksJumpTab = null
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_STUDENT_PROFILE) {
        val uiState = uiStateState.value
        val effectiveStudentId = navState.profileStudentId ?: uiState.selectedStudent?.id
        val targetStudent = uiState.allStudents.firstOrNull { it.id == effectiveStudentId }
            ?: uiState.selectedStudent
        if (uiState.canViewStudentProfile(targetStudent)) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.SESSION_BACKUP,
                ModuleKey.CERTIFICATES,
                ModuleKey.REMARKS_PTM,
                ModuleKey.GATE_VISITOR,
                ModuleKey.SIGNATURE,
                ModuleKey.CO_SCHOLASTIC_TERM,
                ModuleKey.DELETED_USERS
            )
            if (uiState.canAccessMarksheetRegister) {
                RequireModuleDemand(viewModel, ModuleKey.MARKSHEET_REGISTER)
            }
            UnifiedStudentProfileScreen(
                studentId = effectiveStudentId,
                uiState = uiState,
                viewModel = viewModel,
                initialTab = navState.profileInitialTab,
                onBack = {
                    navState.profileInitialTab = null
                    if (!navController.popBackStack()) {
                        navState.navigateTopLevel(AppRoutes.ROUTE_DASHBOARD, uiState)
                    }
                },
                onOpenFeeManagementForStudent = { student ->
                    if (uiState.canViewFees) {
                        navState.feeJumpInitialTab = 0
                        navState.feeJumpPreselectedStudent = student
                        navController.navigate(AppRoutes.ROUTE_FEE_MANAGEMENT) { launchSingleTop = true }
                    }
                },
                onOpenAttendanceForStudent = { student ->
                    if (uiState.canViewAttendanceForStudent(student)) {
                        navState.attendanceJumpSchoolDocId = uiState.activeSchoolDocId
                        navState.attendanceJumpClassName = student.className
                        navState.attendanceJumpSection = student.section.ifBlank { "A" }
                        navState.attendanceJumpDateIso = null
                        navState.attendanceJumpTab = 0
                        navController.navigate(AppRoutes.ROUTE_STUDENT_ATTENDANCE) { launchSingleTop = true }
                    }
                },
                onOpenMarksForStudent = { student ->
                    if (uiState.canView(AppModule.MARKS)) {
                        viewModel.focusStudent(student)
                        navController.navigate(AppRoutes.ROUTE_MARKS) { launchSingleTop = true }
                    }
                },
                onOpenReportCardForStudent = { student ->
                    if (uiState.canView(AppModule.REPORTS)) {
                        viewModel.focusStudent(student)
                        navController.navigate(AppRoutes.ROUTE_REPORTS) { launchSingleTop = true }
                    }
                },
                onOpenCertificatesForStudent = { student ->
                    if (uiState.canViewCertificates) {
                        navState.certificateJumpStudentId = student.id
                        navController.navigate(AppRoutes.ROUTE_CERTIFICATES) { launchSingleTop = true }
                    }
                },
                onOpenRemarksForStudent = { student ->
                    if (uiState.canViewRemarksForStudent(student)) {
                        viewModel.focusStudent(student)
                        navController.navigate(AppRoutes.ROUTE_STUDENT_REMARKS) { launchSingleTop = true }
                    }
                },
                onOpenGatePassForStudent = { student ->
                    if (uiState.canViewGateModule) {
                        viewModel.focusStudent(student)
                        navController.navigate(AppRoutes.ROUTE_GATE_PASS) { launchSingleTop = true }
                    }
                },
                onOpenExamsForStudent = { _ ->
                    if (uiState.canViewExams) {
                        navController.navigate(AppRoutes.ROUTE_EXAMS) { launchSingleTop = true }
                    }
                },
                onOpenBirthdaysForStudent = { _ ->
                    if (uiState.canViewBirthdays) {
                        navController.navigate(AppRoutes.ROUTE_BIRTHDAYS) { launchSingleTop = true }
                    }
                },
                onOpenEnquiryForStudent = { _ ->
                    if (uiState.canViewEnquiry) {
                        navController.navigate(AppRoutes.ROUTE_ENQUIRY) { launchSingleTop = true }
                    }
                },
                onOpenSessionPromotionForStudent = { _ ->
                    if (uiState.canViewSessionPromotion) {
                        navController.navigate(AppRoutes.ROUTE_SESSION_PROMOTION) { launchSingleTop = true }
                    }
                },
                onOpenFeeRegisterForStudent = { student ->
                    if (uiState.canViewFees) {
                        val docKey = uiState.studentDocIdFor(student.id).ifBlank { student.id.toString() }
                        navState.feeRegisterJumpDatePreset = FeeRegisterDatePreset.ALL_DATES
                        navState.feeRegisterJumpStudentId = docKey
                        navState.feeRegisterJumpStudentLabel = "${student.name} (${student.className})"
                        navState.feeRegisterJumpSearchQuery = null
                        navController.navigate(AppRoutes.ROUTE_FEE_REGISTER) { launchSingleTop = true }
                    }
                },
                onOpenMarksheetRegisterForStudent = { student ->
                    if (uiState.canAccessMarksheetRegister) {
                        val docKey = uiState.studentDocIdFor(student.id).ifBlank { student.id.toString() }
                        navState.marksheetRegisterJumpStudentId = docKey
                        navState.marksheetRegisterJumpStudentLabel = "${student.name} (${student.className})"
                        navController.navigate(AppRoutes.ROUTE_MARKSHEET_REGISTER) { launchSingleTop = true }
                    }
                }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }
}
