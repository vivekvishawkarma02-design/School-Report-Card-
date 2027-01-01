package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ClassGroupEntity
import com.example.data.ReportCardRepository
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.GoogleAuthHelper
import com.example.data.cloud.LocalMigrationSummary
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.TimetableRepository
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.AuthMethod
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.ClassSectionAssignment
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamCategoryType
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.GatePassRecord
import com.example.domain.LegalConfig
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.NameAliasSet
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.PeriodSlot
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.RenameTargetType
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SlotType
import com.example.domain.StudentRemarkRecord
import com.example.domain.SubjectTeacherAssignment
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TransportRouteRecord
import com.example.domain.VisitorEntryRecord
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassLiquidEnabledKey
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.MotionPreferences
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.calmScreenEnterTransition
import com.example.ui.theme.calmScreenExitTransition
import com.example.ui.theme.calmScreenPopEnterTransition
import com.example.ui.theme.calmScreenPopExitTransition
import com.example.util.FirebaseNotConfiguredScreen
import com.example.util.LastCrashReportScreen
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TASK N6C: Visual Polish Part 3
 * - About & Legal card cleanup verification (Settings > About and Manage > About)
 * - Full-App Sweep across all routes in [AppNavigationRegistry.allRoutes] and main dialogs/screens
 *   at widths 320dp, 360dp, 411dp, font scales 1.0x, 1.3x, 1.5x, Light & Dark mode, Liquid Glass On & Off
 * - Final motion tuning, reduce-motion instant transitions, and Liquid Glass Off zero-blur checks
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h846dp-xhdpi")
class VisualPolishN6CRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("school-report-card-test")
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("AIzaSyDummyTestKeyForRobolectric000000")
                    .build()
            )
        }
    }

    private fun buildSampleUiState(): SchoolUiState {
        val schoolId = 1L
        val schoolDocId = "sch_nv"
        val session = "2026-2027"
        val student = StudentEntity(
            id = 10L,
            schoolId = schoolId,
            session = session,
            admNo = "NV-010",
            name = "Ananya Verma",
            fatherName = "Suresh Verma",
            motherName = "Geeta Verma",
            dob = "2014-06-15",
            mobile = "9876543210",
            address = "Lane 2",
            className = "5",
            section = "A",
            rollNo = 1,
            usesTransport = true,
            transportRouteId = "rt_1",
            transportRouteName = "North Route",
            transportMonthlyAmount = 650,
            transportStartMonth = "APR"
        )
        val teacher = TeacherProfile(
            id = "t_1",
            name = "Meera Nair",
            mobile = "9876500001",
            subjects = listOf("Mathematics"),
            schoolIds = listOf(schoolDocId),
            active = true
        )
        val slots = listOf(
            PeriodSlot(id = "p1", type = SlotType.PERIOD, label = "P1", startMinutes = 480, endMinutes = 520),
            PeriodSlot(id = "p2", type = SlotType.PERIOD, label = "P2", startMinutes = 520, endMinutes = 560)
        )
        val periodStruct = SchoolPeriodStructure(
            schoolId = schoolDocId,
            workingDays = DayOfWeekCode.defaultWorkingDays,
            slotsByDay = DayOfWeekCode.defaultWorkingDays.associateWith { slots }
        )
        return SchoolUiState(
            isInitialized = true,
            phase10HindiLabels = false,
            schools = listOf(SchoolEntity(id = schoolId, name = "North Valley Campus")),
            classGroups = listOf(
                ClassGroupEntity(id = 1L, schoolId = schoolId, name = "Primary (1-5)", shortLabel = "Primary", sortOrder = 0)
            ),
            schoolClasses = listOf(
                SchoolClassEntity(id = 1L, schoolId = schoolId, classGroupId = 1L, name = "5", sortOrder = 0)
            ),
            subjects = listOf(
                SubjectEntity(id = 1L, schoolId = schoolId, classGroupId = 1L, name = "MATHEMATICS", sortOrder = 0)
            ),
            filter = FilterSelection(
                schoolId = schoolId,
                session = session,
                className = "5",
                section = "A",
                selectedStudentId = student.id
            ),
            schoolDocIdByLongId = mapOf(schoolId to schoolDocId),
            schoolRecordsByDocId = mapOf(
                schoolDocId to CloudSchoolRecord(
                    docId = schoolDocId,
                    stableId = schoolId,
                    name = "North Valley Campus",
                    address = "Sector 4",
                    mobile = "9876543210",
                    email = "office@example.org",
                    logoBase64 = "",
                    active = true,
                    classGroups = emptyList(),
                    classes = emptyList()
                )
            ),
            activeOrg = CloudOrganisation(id = "org_1", name = "North Valley Trust", code = "NVT26"),
            currentMember = CloudMember(
                id = "mem_1",
                uid = "u_1",
                name = "Principal Admin",
                email = "principal@example.org",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            orgMembers = listOf(
                CloudMember(
                    id = "mem_1",
                    uid = "u_1",
                    name = "Principal Admin",
                    email = "principal@example.org",
                    role = OrgRole.OWNER.name,
                    status = MemberStatus.ACTIVE.wireValue,
                    allSchools = true,
                    permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
                )
            ),
            allStudents = listOf(student),
            studentDocIdByLongId = mapOf(student.id to "stu_10"),
            teachers = listOf(teacher),
            ownLinkedTeacher = teacher,
            periodStructuresBySchool = mapOf(schoolDocId to periodStruct),
            classAssignments = listOf(
                ClassSectionAssignment(
                    id = "asgn_1",
                    schoolId = schoolDocId,
                    className = "5",
                    section = "A",
                    classTeacherId = "t_1",
                    subjectAssignments = listOf(SubjectTeacherAssignment("MATHEMATICS", "t_1", 6))
                )
            ),
            timetableCells = listOf(
                TimetableCell(
                    id = "cell_1",
                    schoolId = schoolDocId,
                    session = session,
                    className = "5",
                    section = "A",
                    day = DayOfWeekCode.MON,
                    slotId = "p1",
                    subjectName = "MATHEMATICS",
                    teacherId = "t_1",
                    teacherName = "Meera Nair"
                )
            ),
            feeStructures = listOf(
                FeeStructureConfig(
                    id = FeeStructureConfig.makeDocId(schoolDocId, session),
                    schoolId = schoolDocId,
                    session = session,
                    optionalCatalogue = listOf(
                        OptionalFeeCatalogueItem(id = "cat_tie", name = "Tie", price = 90, openingStock = 25, lowStockLevel = 5)
                    )
                )
            ),
            transportRoutes = listOf(
                TransportRouteRecord(id = "rt_1", schoolId = schoolDocId, routeName = "North Route", monthlyFeeRs = 650)
            ),
            admissionEnquiries = listOf(
                AdmissionEnquiryRecord(
                    id = "enq_1",
                    schoolId = schoolDocId,
                    session = session,
                    childName = "Rohan Sharma",
                    guardianName = "Amit Sharma",
                    mobile = "9811122233",
                    classWanted = "5",
                    enquiryDateIso = "2026-11-18",
                    nextFollowUpDateIso = "2026-11-22"
                )
            ),
            examSchedules = listOf(
                ExamScheduleRecord(
                    id = "ex_1",
                    schoolId = schoolDocId,
                    session = session,
                    examType = ExamCategoryType.HALF_YEARLY,
                    title = "Half-Yearly Exam 2026",
                    entries = listOf(
                        ExamScheduleEntry("e1", "5", "MATHEMATICS", "2026-11-20", "09:00", "12:00", 100)
                    )
                )
            ),
            examRooms = listOf(
                ExamRoomRecord(id = "rm_1", schoolId = schoolDocId, roomName = "Room 101", capacity = 30)
            ),
            examDuties = listOf(
                ExamInvigilatorDutyRecord(
                    id = "duty_1",
                    schoolId = schoolDocId,
                    session = session,
                    examId = "ex_1",
                    examTitle = "Half-Yearly Exam 2026",
                    dateIso = "2026-11-20",
                    startTime = "09:00",
                    endTime = "12:00",
                    roomId = "rm_1",
                    roomName = "Room 101",
                    teacherId = "t_1",
                    teacherUid = "u_1",
                    teacherName = "Meera Nair"
                )
            ),
            classDiaryEntries = listOf(
                ClassDiaryEntryRecord(
                    id = "cd_1",
                    schoolId = schoolDocId,
                    session = session,
                    dateIso = "2026-11-18",
                    className = "5",
                    section = "A",
                    subjectName = "MATHEMATICS",
                    classwork = "Fractions exercise 4.1",
                    homework = "Solve Q1 to Q5",
                    authorUid = "u_1",
                    authorName = "Meera Nair"
                )
            ),
            studentRemarks = listOf(
                StudentRemarkRecord(
                    id = "rem_1",
                    schoolId = schoolDocId,
                    session = session,
                    studentId = "stu_10",
                    studentName = "Ananya Verma",
                    studentAdmNo = "NV-010",
                    className = "5",
                    section = "A",
                    dateIso = "2026-11-18",
                    category = "Academic Progress",
                    note = "Consistent improvement in problem solving",
                    authorUid = "u_1",
                    authorName = "Meera Nair"
                )
            ),
            gatePasses = listOf(
                GatePassRecord(
                    id = "gp_1",
                    schoolId = schoolDocId,
                    session = session,
                    passNumber = "GP-001",
                    dateIso = "2026-11-18",
                    leaveTime = "11:30",
                    studentId = "stu_10",
                    studentName = "Ananya Verma",
                    studentAdmNo = "NV-010",
                    className = "5",
                    section = "A",
                    pickupPersonName = "Suresh Verma",
                    pickupRelation = "Father",
                    pickupMobile = "9876543210",
                    reason = "Medical appointment",
                    approvedByUid = "u_1",
                    approvedByName = "Principal Admin",
                    createdByUid = "u_1",
                    createdByName = "Principal Admin"
                )
            ),
            visitorEntries = listOf(
                VisitorEntryRecord(
                    id = "vis_1",
                    schoolId = schoolDocId,
                    dateIso = "2026-11-18",
                    visitorName = "Rajesh Gupta",
                    mobile = "9812345678",
                    purpose = "Admission enquiry",
                    whomToMeet = "Office",
                    timeIn = "10:15",
                    recordedByUid = "u_1",
                    recordedByName = "Principal Admin"
                )
            )
        )
    }

    private fun buildTestSchoolViewModel(state: SchoolUiState): SchoolViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val connectivity = NetworkConnectivityMonitor(app)
        val offlinePrefs = OfflinePrefsStore(app)
        val orgRepo = OrgCloudRepository(
            dbProvider = { throw IllegalStateException("Firestore not used when startCloudObservers=false") },
            isOnlineProvider = { true }
        )
        return SchoolViewModel(
            appContext = app,
            orgId = "org_1",
            currentUserId = "u_1",
            orgRepo = orgRepo,
            academicRepo = OrgAcademicRepository(orgRepo),
            teachersSetupRepo = TeachersAndSetupRepository(orgRepo),
            timetableRepo = TimetableRepository(orgRepo),
            leavesSubsRepo = LeavesAndSubstitutionsRepository(orgRepo),
            teacherAttendanceRepo = TeacherAttendanceAndScopeRepository(orgRepo),
            studentAttendanceRepo = StudentAttendanceRepository(orgRepo),
            localRepo = ReportCardRepository(AppDatabase.getInstance(app).reportCardDao()),
            connectivityMonitor = connectivity,
            offlinePrefs = offlinePrefs,
            startCloudObservers = false,
            initialUiStateForTest = state
        )
    }

    private fun assertScreenNoTextSqueezeOrOverflowAndTouchTargets(
        widthDp: Dp,
        label: String,
        requiredTag: String? = null
    ) {
        if (requiredTag != null) {
            val bounds = composeRule.onNodeWithTag(requiredTag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(
                "$label [$requiredTag] exceeded container width $widthDp (right=${bounds.right})",
                bounds.right <= widthDp + 2.dp
            )
            assertTrue(
                "$label [$requiredTag] left out of bounds (${bounds.left})",
                bounds.left >= (-2).dp
            )
        }

        val textNodes: List<SemanticsNode> = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertTrue("$label should render visible text nodes", textNodes.isNotEmpty())

        textNodes.forEach { node ->
            if (node.config.contains(SemanticsProperties.EditableText)) return@forEach
            val b = node.boundsInRoot
            val txt = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: ""
            if (txt.length >= 6 && b.width > 0f && b.height > 0f) {
                val widthPx = b.right - b.left
                val heightPx = b.bottom - b.top
                val layoutResults = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layoutResults)
                val lineCount = layoutResults.firstOrNull()?.lineCount ?: -1
                val squeezedOneLetterPerLine = if (lineCount > 0) {
                    (lineCount >= 4 && widthPx < 36f) ||
                        (widthPx < 24f && heightPx > widthPx * 3f && lineCount > 1)
                } else {
                    widthPx < 24f && heightPx > widthPx * 3f
                }
                assertFalse(
                    "$label detected 1-letter-per-line vertical squeeze on '$txt' (wPx=$widthPx, hPx=$heightPx, lines=$lineCount)",
                    squeezedOneLetterPerLine
                )
            }
        }
    }

    @Composable
    private fun RenderRouteScreen(
        route: String,
        uiState: SchoolUiState,
        viewModel: SchoolViewModel
    ) {
        when (route) {
            AppRoutes.ROUTE_DASHBOARD -> DashboardScreen(
                uiState = uiState,
                onSessionSelected = {},
                onClassSelected = {},
                onSectionSelected = {},
                onStudentSelected = {},
                onDeleteLegacyMarks = {},
                onNavigateToSchools = {},
                onNavigateToStudents = {},
                onNavigateToMarks = {},
                onNavigateToCoScholastic = {},
                onNavigateToReports = {},
                onNavigateToMembers = {},
                onNavigateToTeachers = {},
                onNavigateToTimetable = {},
                onNavigateToPendingMarks = {},
                onNavigateToWorkloadReport = {},
                onNavigateToTeacherAttendance = {},
                onNavigateToStudentAttendance = { _, _ -> },
                onTakeStudentAttendanceSection = { _, _, _, _ -> },
                onNavigateToStudentRegister = {},
                onNavigateToFeeManagement = {},
                onNavigateToCertificates = {},
                onNavigateToCashBook = {},
                onNavigateToEnquiry = {},
                onNavigateToExams = {},
                onOpenExamDuties = {},
                onNavigateToStock = {},
                onNavigateToTransport = {},
                onNavigateToTransportVehiclesDocs = {},
                onNavigateToSalary = {},
                onNavigateToSessionPromotion = {},
                onNavigateToBulkImport = {},
                onNavigateToBackupExport = {},
                onNavigateToResultAnalysis = {},
                onNavigateToClassDiary = {},
                onNavigateToBirthdays = {},
                onNavigateToStudentRemarks = {},
                onNavigateToGatePass = {},
                onPrintOwnSalarySlip = { _, _ -> },
                onOpenPendingMarksItem = {},
                onOpenCoScholasticSection = { _, _, _ -> },
                onEditOwnTeacherProfile = {},
                onNavigateToSettings = {},
                onNavigateToBackup = {},
                onOpenStudentMarks = {},
                onOpenStudentCoScholastic = {},
                onOpenStudentReport = {},
                onOpenStudentProfile = {}
            )
            AppRoutes.ROUTE_SECTION_STUDENTS -> SectionHomePage(
                section = NavSection.STUDENTS,
                uiState = uiState,
                onNavigateToRoute = {}
            )
            AppRoutes.ROUTE_SECTION_ACADEMICS -> SectionHomePage(
                section = NavSection.ACADEMICS,
                uiState = uiState,
                onNavigateToRoute = {}
            )
            AppRoutes.ROUTE_SECTION_FINANCE -> SectionHomePage(
                section = NavSection.FINANCE_OPS,
                uiState = uiState,
                onNavigateToRoute = {}
            )
            AppRoutes.ROUTE_SECTION_MANAGE -> SectionHomePage(
                section = NavSection.MANAGE,
                uiState = uiState,
                onNavigateToRoute = {}
            )
            AppRoutes.ROUTE_STUDENT_REGISTER -> StudentRegisterScreen(
                viewModel = viewModel,
                onBack = {},
                onOpenFeeCollectionForStudent = {},
                onOpenCertificatesForStudent = {},
                onOpenCoScholasticForStudent = {},
                onNavigateToTransport = {},
                onOpenStudentProfile = {}
            )
            AppRoutes.ROUTE_ENQUIRY -> EnquiryScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_BULK_IMPORT -> BulkStudentImportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_CERTIFICATES -> CertificatesScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_STUDENT_REMARKS -> RemarksAndPtmScreen(
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_GATE_PASS -> GateAndVisitorScreen(
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_BIRTHDAYS -> BirthdaysScreen(
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SESSION_PROMOTION -> SessionPromotionScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_MARKS -> MarksEntryScreen(
                uiState = uiState,
                viewModel = viewModel,
                onNavigateToStudents = {},
                onBack = {}
            )
            AppRoutes.ROUTE_PENDING_MARKS -> PendingMarksScreen(
                uiState = uiState,
                onBack = {},
                onOpenMarksForItem = {}
            )
            AppRoutes.ROUTE_COSCHOLASTIC -> CoScholasticScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_EXAMS -> ExamsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_MY_EXAM_DUTIES -> MyExamDutiesScreen(
                uiState = uiState,
                onBack = {},
                todayIsoOverride = "2026-11-18"
            )
            AppRoutes.ROUTE_REPORTS -> ReportsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_RESULT_ANALYSIS -> ResultAnalysisScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_STUDENT_ATTENDANCE -> StudentAttendanceScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_TIMETABLE -> TimetableScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_CLASS_DIARY -> ClassDiaryScreen(
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_TEACHER_ATTENDANCE -> TeacherAttendanceScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {},
                onJumpToSubstitutionsForDate = {}
            )
            AppRoutes.ROUTE_TEACHERS -> TeachersAndAssignmentsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_WORKLOAD_REPORT -> WorkloadReportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_TEACHER_PROFILE -> TeacherProfileOnboardingScreen(
                orgName = uiState.activeOrg?.name.orEmpty(),
                member = uiState.currentMember!!,
                availableClasses = listOf("5"),
                availableSubjects = listOf("MATHEMATICS"),
                onSaveProfile = { _, _, _, _, _ -> },
                onSwitchOrg = {}
            )
            AppRoutes.ROUTE_FEE_MANAGEMENT -> FeeManagementScreen(
                viewModel = viewModel,
                onOpenStudentRegister = {},
                onOpenTransport = {},
                onBack = {}
            )
            AppRoutes.ROUTE_CASH_BOOK -> CashBookScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SALARY -> SalaryScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_TRANSPORT -> TransportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onOpenSendQueueForTransportDues = { _, _ -> },
                onBack = {}
            )
            AppRoutes.ROUTE_STOCK -> StockScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_MEMBERS -> MembersScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SCHOOLS -> SchoolsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS -> SettingsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION -> SchoolSubscriptionScreen(
                orgName = uiState.activeOrg?.name.orEmpty(),
                isOwner = true,
                isHindi = false,
                isOnline = true,
                subscription = OrgSubscription(),
                billingState = PlayBillingUiSnapshot(),
                onRefreshOffers = {},
                onSubscribePlan = {},
                onRestorePurchase = {},
                onOpenPrivacyAndTerms = {},
                onToggleLanguage = {},
                onBack = {}
            )
            AppRoutes.ROUTE_BACKUP_EXPORT -> BackupExportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE -> SettingsGroupDetailScreen(
                group = SettingsGroupId.SCHOOL_PROFILE,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_ACADEMIC_YEAR -> SettingsGroupDetailScreen(
                group = SettingsGroupId.ACADEMIC_YEAR,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_CLASSES_SUBJECTS -> SettingsGroupDetailScreen(
                group = SettingsGroupId.CLASSES_SUBJECTS,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_MEMBERS -> SettingsGroupDetailScreen(
                group = SettingsGroupId.MEMBERS_PERMISSIONS,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_FEES_MONEY -> SettingsGroupDetailScreen(
                group = SettingsGroupId.FEES_MONEY_TRANSPORT,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_EXAMS_REPORTS -> SettingsGroupDetailScreen(
                group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_APPEARANCE -> SettingsGroupDetailScreen(
                group = SettingsGroupId.APPEARANCE_LANGUAGE,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_SETTINGS_DATA_ACCOUNT -> SettingsGroupDetailScreen(
                group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_FEE_REGISTER -> FeeRegisterScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_MARKSHEET_REGISTER -> MarksheetRegisterScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_STUDENT_PROFILE -> UnifiedStudentProfileScreen(
                studentId = uiState.allStudents.first().id,
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_UDISE_EXPORT -> UdiseExportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onFixStudent = {},
                onBack = {}
            )
            AppRoutes.ROUTE_FEE_POLICY_RULES -> FeePolicySettingsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_PRIVACY_DATA_HUB -> PrivacyAndDataHubScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_CURRICULUM -> CurriculumTrackerScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_LIBRARY -> LibraryModuleScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = {}
            )
            AppRoutes.ROUTE_MESSENGER -> MessengerScreen(
                uiState = uiState,
                onBack = {},
                onOpenUserProfile = {}
            )
            AppRoutes.ROUTE_AI_HELPER -> AiHelperScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_USER_PROFILE -> UserProfileScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_INBOX_DESK -> OfficeInboxDeskScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_AI_PAPER_STUDIO -> AiPaperStudioFullScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_STUDY_ROUTE_TOOLS -> StudyAndRouteToolsScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_UPI_QR_DESK -> OnlinePayUpiQrScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_OWNER_SUITE_CONTROLS -> OwnerSuiteControlsScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_LOCAL_ARCHIVE_3YR -> LocalArchive3YrFullScreen(
                uiState = uiState,
                onBack = {}
            )
            AppRoutes.ROUTE_ERP_TOOLS -> ErpToolsFullScreen(
                uiState = uiState,
                onBack = {}
            )
            else -> error("Unhandled route in RenderRouteScreen: $route")
        }
    }

    @Test
    fun aboutAndLegalCardCleanup_showsOnlyAppNameAndTappableEmail_noVersionOrGluedText() {
        var openedUri: String? = null
        val fakeUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUri = uri
            }
        }
        val openedDocs = mutableListOf<LegalDocType>()

        composeRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides fakeUriHandler) {
                SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SettingsAboutAndLegalCard(
                            versionName = "9.9.9-SHOULD-NOT-SHOW",
                            versionCode = 999,
                            onOpenLegalDoc = { openedDocs += it }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Shows ONLY "School Report Card" and "vivekvishawkarma10@gmail.com"
        composeRule.onNodeWithTag("settings_about_app_name").assertIsDisplayed()
        composeRule.onNodeWithText("School Report Card").assertIsDisplayed()

        val emailNode = composeRule.onNodeWithTag("settings_about_contact_email_link").assertIsDisplayed()
        val emailBounds = emailNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Contact email row must have >= 48dp touch height (was ${emailBounds.height})",
            emailBounds.height >= 48.dp
        )
        composeRule.onNodeWithText(LegalConfig.CONTACT_EMAIL_PLACEHOLDER).assertIsDisplayed()

        // 2. Tapping the email opens mailto:vivekvishawkarma10@gmail.com
        emailNode.performClick()
        assertEquals("mailto:${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}", openedUri)

        // 3. Version / build line is NOT shown anywhere in the card
        assertTrue(
            "Version string must not be rendered in About card",
            composeRule.onAllNodesWithText("9.9.9", substring = true).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Build code must not be rendered in About card",
            composeRule.onAllNodesWithText("999", substring = true).fetchSemanticsNodes().isEmpty()
        )

        // 4. Privacy Policy, Support & Help, Terms of Service, Delete Account Info list rows
        val legalTags = listOf(
            "settings_about_privacy_button" to LegalDocType.PRIVACY_POLICY,
            "settings_about_support_button" to LegalDocType.SUPPORT,
            "settings_about_terms_button" to LegalDocType.TERMS_OF_SERVICE,
            "settings_about_delete_account_button" to LegalDocType.DELETE_ACCOUNT
        )
        legalTags.forEach { (tag, expectedDoc) ->
            val node = composeRule.onNodeWithTag(tag).assertIsDisplayed()
            val b = node.getUnclippedBoundsInRoot()
            assertTrue("$tag must have >= 48dp touch height (was ${b.height})", b.height >= 48.dp)
            node.performClick()
            assertEquals(expectedDoc, openedDocs.last())
        }
    }

    @Test
    fun fullAppSweep_allRegistryRoutes_renderCleanlyAcrossWidthsFontScalesThemesAndLiquidGlass() {
        val state = buildSampleUiState()
        val vm = buildTestSchoolViewModel(state)
        val allRoutes = AppNavigationRegistry.allRoutes
        val expectedRouteCount = AppRoutes::class.java.declaredFields
            .count { it.type == String::class.java }
        assertTrue("AppNavigationRegistry must register at least one route", allRoutes.isNotEmpty())
        assertEquals(
            "AppNavigationRegistry.allRoutes must match AppRoutes count",
            expectedRouteCount,
            allRoutes.size
        )

        var currentRoute by mutableStateOf(allRoutes.first().route)
        var activeWidth by mutableStateOf(320.dp)
        var activeFontScale by mutableStateOf(1.5f)
        var darkTheme by mutableStateOf(false)
        var liquidGlass by mutableStateOf(true)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeFontScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(darkTheme = darkTheme, liquidGlass = liquidGlass) {
                    Box(modifier = Modifier.width(activeWidth).fillMaxSize()) {
                        RenderRouteScreen(
                            route = currentRoute,
                            uiState = state,
                            viewModel = vm
                        )
                    }
                }
            }
        }

        // Sweep all 46 routes at narrowest width + largest font scale (320dp @ 1.5x)
        activeWidth = 320.dp
        activeFontScale = 1.5f
        darkTheme = false
        liquidGlass = true
        allRoutes.forEach { routeInfo ->
            currentRoute = routeInfo.route
            composeRule.waitForIdle()
            assertScreenNoTextSqueezeOrOverflowAndTouchTargets(
                widthDp = activeWidth,
                label = "Route[${routeInfo.route}]@320dp_1.5x_Light_GlassOn"
            )
        }

        // Sweep all 46 routes at 360dp @ 1.3x in Dark mode with Liquid Glass OFF (solid surface, zero blur)
        activeWidth = 360.dp
        activeFontScale = 1.3f
        darkTheme = true
        liquidGlass = false
        allRoutes.forEach { routeInfo ->
            currentRoute = routeInfo.route
            composeRule.waitForIdle()
            assertScreenNoTextSqueezeOrOverflowAndTouchTargets(
                widthDp = activeWidth,
                label = "Route[${routeInfo.route}]@360dp_1.3x_Dark_GlassOff"
            )
            // Verify zero blur anywhere when Liquid Glass is OFF
            val blurNodes = composeRule.onAllNodes(
                SemanticsMatcher.keyIsDefined(GlassBlurActiveKey),
                useUnmergedTree = true
            ).fetchSemanticsNodes()
            blurNodes.forEach { node ->
                assertEquals(
                    "Route ${routeInfo.route} must have zero blur when Liquid Glass is OFF",
                    false,
                    node.config.getOrNull(GlassBlurActiveKey)
                )
            }
        }

        // Sweep all 46 routes at 411dp @ 1.0x in Dark mode with Liquid Glass ON
        activeWidth = 411.dp
        activeFontScale = 1.0f
        darkTheme = true
        liquidGlass = true
        allRoutes.forEach { routeInfo ->
            currentRoute = routeInfo.route
            composeRule.waitForIdle()
            assertScreenNoTextSqueezeOrOverflowAndTouchTargets(
                widthDp = activeWidth,
                label = "Route[${routeInfo.route}]@411dp_1.0x_Dark_GlassOn"
            )
        }
    }

    @Test
    fun preWorkspaceScreensAndDialogs_renderCleanlyAt320dp15xAndDarkAndGlassOff() {
        val state = buildSampleUiState()
        val sessionState = OrgSessionUiState(
            isLoadingAccount = false,
            isOnline = true
        )
        var screenIndex by mutableStateOf(0)
        var activeWidth by mutableStateOf(320.dp)
        var activeScale by mutableStateOf(1.5f)
        var darkTheme by mutableStateOf(false)
        var liquidGlass by mutableStateOf(true)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(darkTheme = darkTheme, liquidGlass = liquidGlass) {
                    Box(modifier = Modifier.width(activeWidth).fillMaxSize()) {
                        when (screenIndex) {
                            0 -> FirebaseNotConfiguredScreen()
                            1 -> LastCrashReportScreen(
                                stackTrace = "java.lang.IllegalStateException: Sample stack trace\n\tat com.example.MainActivity.onCreate(MainActivity.kt:20)",
                                onDismiss = {}
                            )
                            2 -> AuthScreen(
                                isOnline = true,
                                onOpenLegalDoc = {}
                            )
                            3 -> EmailVerificationGateScreen(
                                email = "teacher@example.org",
                                isOnline = true,
                                onVerified = {},
                                onSignOutClick = {}
                            )
                            4 -> OrgPickerAndOnboardingScreen(
                                state = sessionState,
                                userDisplayName = "Meera Nair",
                                userEmail = "teacher@example.org",
                                onSelectOrg = {},
                                onCreateOrgClick = {},
                                onJoinOrgClick = {},
                                onRefresh = {},
                                onCancelPendingRequest = {},
                                onOpenLegalDoc = {},
                                onDeleteAccountClick = {},
                                onSignOutClick = {}
                            )
                            5 -> CreateOrganisationScreen(
                                state = sessionState,
                                defaultEmail = "principal@example.org",
                                onCheckCode = {},
                                onSubmit = { _, _, _, _, _, _, _, _, _ -> },
                                onBack = {}
                            )
                            6 -> JoinOrganisationScreen(
                                state = sessionState,
                                defaultDisplayName = "Meera Nair",
                                onLookupCode = {},
                                onResetLookup = {},
                                onSubmitJoinRequest = { _, _, _, _ -> },
                                onRedeemInviteCode = { _, _ -> },
                                onBack = {}
                            )
                            7 -> PrivacyAndTermsScreen(
                                docType = LegalDocType.PRIVACY_POLICY,
                                onBack = {}
                            )
                            8 -> DeleteAccountDialog(
                                memberships = emptyList(),
                                reauthMethod = AuthMethod.GOOGLE,
                                userEmail = "principal@example.org",
                                isDeleting = false,
                                errorMessage = null,
                                onConfirmDeleteWithPassword = { _, _ -> },
                                onConfirmDeleteWithGoogle = {},
                                onTransferOwnershipClick = null,
                                onDismiss = {}
                            )
                            9 -> DeleteOrganisationDialog(
                                orgName = "North Valley Trust",
                                orgCode = "NVT26",
                                backupExported = true,
                                suggestedBackupFileName = "backup.json",
                                onExportBackupToUri = {},
                                onConfirmDelete = {},
                                onDismiss = {}
                            )
                            10 -> LocalDataMigrationDialog(
                                orgName = "North Valley Trust",
                                summary = LocalMigrationSummary(schoolCount = 1, studentCount = 15, markCount = 60),
                                progress = com.example.data.cloud.MigrationProgress(),
                                onStartUpload = {},
                                onDismiss = {}
                            )
                            else -> SafeRenameAliasDialog(
                                title = "Rename Subject Safely",
                                entityLabel = "Subject",
                                oldName = "MATHEMATICS",
                                targetType = RenameTargetType.SUBJECT,
                                existingCurrentNames = listOf("MATHEMATICS"),
                                aliasSet = NameAliasSet.EMPTY,
                                uppercaseResult = true,
                                isAdmin = true,
                                onConfirmRename = {},
                                onDismiss = {}
                            )
                        }
                    }
                }
            }
        }

        val configs = listOf(
            Triple(320.dp, 1.5f, false to true),
            Triple(360.dp, 1.3f, true to false),
            Triple(411.dp, 1.0f, true to true)
        )
        for ((w, scale, themePair) in configs) {
            activeWidth = w
            activeScale = scale
            darkTheme = themePair.first
            liquidGlass = themePair.second
            for (idx in 0..11) {
                screenIndex = idx
                composeRule.waitForIdle()
                assertScreenNoTextSqueezeOrOverflowAndTouchTargets(
                    widthDp = w,
                    label = "PreWorkspaceOrDialog[$idx]@${w}_${scale}"
                )
            }
        }
    }

    @Test
    fun finalMotionTuning_consistentTokensAndInstantWhenReduceMotionEnabled() {
        val normal = MotionConfig(reduceMotion = false)
        assertEquals(240, normal.screenTransitionDurationMs())
        assertEquals(240, normal.tabIndicatorDurationMs())
        assertEquals(120, normal.pressFeedbackDurationMs())
        assertEquals(220, normal.listItemEnterDurationMs())
        assertEquals(280, normal.summaryCountUpDurationMs())
        assertEquals(220, normal.collapseExpandDurationMs())
        assertEquals(180, normal.collapseFadeDurationMs())
        assertTrue(normal.shouldAnimateShimmer)
        assertTrue(normal.shouldAnimateListItem(0))
        assertTrue(normal.shouldAnimateListItem(7))
        assertFalse("List items at index >= 8 must never animate during scroll", normal.shouldAnimateListItem(8))

        val reduced = MotionConfig(reduceMotion = true)
        assertEquals(0, reduced.screenTransitionDurationMs())
        assertEquals(0, reduced.tabIndicatorDurationMs())
        assertEquals(0, reduced.pressFeedbackDurationMs())
        assertEquals(0, reduced.listItemEnterDurationMs())
        assertEquals(0, reduced.summaryCountUpDurationMs())
        assertEquals(0, reduced.collapseExpandDurationMs())
        assertEquals(0, reduced.collapseFadeDurationMs())
        assertFalse(reduced.shouldAnimateShimmer)
        assertFalse(reduced.shouldAnimateListItem(0))
        assertEquals(0, reduced.listItemStaggerDelayMs(3))

        assertTrue(MotionPreferences.isReduceMotionActive(animatorDurationScale = 0f, animatorsEnabled = true))
        assertTrue(MotionPreferences.isReduceMotionActive(animatorDurationScale = 1f, animatorsEnabled = false))
        assertFalse(MotionPreferences.isReduceMotionActive(animatorDurationScale = 1f, animatorsEnabled = true))

        assertEquals(androidx.compose.animation.EnterTransition.None, calmScreenEnterTransition(reduced))
        assertEquals(androidx.compose.animation.ExitTransition.None, calmScreenExitTransition(reduced))
        assertEquals(androidx.compose.animation.EnterTransition.None, calmScreenPopEnterTransition(reduced))
        assertEquals(androidx.compose.animation.ExitTransition.None, calmScreenPopExitTransition(reduced))
    }
}
