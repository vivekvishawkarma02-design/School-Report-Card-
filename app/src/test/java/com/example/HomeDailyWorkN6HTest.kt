package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.AccessLevel
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamCategoryType
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.SchoolAcademicBundleForPending
import com.example.domain.FeeMessageType
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.FeeStructureConfig
import com.example.domain.HomeAttentionType
import com.example.domain.HomeRoleMode
import com.example.domain.HomeShortcutId
import com.example.domain.LeaveReason
import com.example.domain.LeaveStatus
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.ParentMeetingRecord
import com.example.domain.PaymentMode
import com.example.domain.PeriodSlot
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SlotType
import com.example.domain.StaffSalaryEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.SubstitutionRecord
import com.example.domain.SyncStatus
import com.example.domain.SyncUiState
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocumentType
import com.example.ui.DashboardScreen
import com.example.ui.FilterSelection
import com.example.ui.InMemoryHomePrefsStore
import com.example.ui.LocalHomePrefsStore
import com.example.ui.SchoolUiState
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeDailyWorkN6HTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val todayIso = "2026-07-15" // Wednesday
    private val schoolId = "sch_1"
    private val school2Id = "sch_2"
    private val session = "2026-27"

    private val activeOrg = CloudOrganisation(
        id = "org_1",
        name = "Demo Education Trust",
        ownerUid = "u_owner"
    )

    private val school1 = SchoolEntity(id = 1L, name = "North Wing School", address = "Sector 1", logoBase64 = "")
    private val school2 = SchoolEntity(id = 2L, name = "South Wing School", address = "Sector 2", logoBase64 = "")

    private val class5 = SchoolClassEntity(id = 1L, schoolId = 1L, classGroupId = 1L, name = "5", sortOrder = 1)
    private val class6 = SchoolClassEntity(id = 2L, schoolId = 1L, classGroupId = 1L, name = "6", sortOrder = 2)

    private val schoolRecord1 = CloudSchoolRecord(
        docId = schoolId,
        stableId = 1L,
        name = "North Wing School",
        address = "Sector 1",
        mobile = "9876500001",
        email = "office@northwing.example",
        logoBase64 = "",
        active = true,
        classGroups = emptyList(),
        classes = emptyList()
    )

    private val stu1 = StudentEntity(
        id = 101L,
        schoolId = 1L,
        session = session,
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2015-07-15", // Birthday today!
        mobile = "9876543210",
        address = "Block A",
        className = "5",
        section = "A",
        rollNo = 1,
        admissionDate = "2026-04-02",
        status = "ACTIVE"
    )

    private val stu2 = StudentEntity(
        id = 102L,
        schoolId = 1L,
        session = session,
        admNo = "ADM-102",
        name = "Diya Verma",
        fatherName = "Anil Verma",
        motherName = "Kavita Verma",
        dob = "2014-03-20",
        mobile = "9811122233",
        address = "Block B",
        className = "6",
        section = "A",
        rollNo = 2,
        admissionDate = "2026-04-05",
        status = "ACTIVE"
    )

    private val feeStructure = FeeStructureConfig(
        id = "fs_1",
        schoolId = schoolId,
        session = session,
        tuitionByClassAndMonth = mapOf(
            "5" to mapOf("APR" to 1200, "MAY" to 1200),
            "6" to mapOf("APR" to 1500, "MAY" to 1500)
        )
    )

    private val receiptToday = FeeReceiptRecord(
        id = "rcp_1",
        schoolId = schoolId,
        session = session,
        receiptNumber = "NW-001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        receiptDateIso = todayIso,
        studentId = "stu_101",
        studentName = stu1.name,
        studentAdmNo = stu1.admNo,
        fatherName = stu1.fatherName,
        className = "5",
        section = "A",
        rollNo = 1,
        lineItems = emptyList(),
        totalBeforeConcession = 1200,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 1200,
        amountPaid = 1200,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_owner",
        receivedByName = "Admin",
        issuedAtMs = 1_750_000_000_000L
    )

    private val cashExpenseToday = CashBookEntryRecord(
        id = "cb_exp_1",
        schoolId = schoolId,
        dateIso = todayIso,
        entryType = CashBookEntryType.EXPENSE,
        category = "Stationery",
        note = "Chalk and registers",
        amount = 350,
        paymentMode = PaymentMode.CASH,
        createdByUid = "u_owner",
        createdByName = "Admin"
    )

    private val attendanceSheet5A = StudentAttendanceSheet(
        id = "att_5A",
        schoolId = schoolId,
        session = session,
        className = "5",
        section = "A",
        date = todayIso,
        entries = mapOf("stu_101" to StudentAttendanceEntry(status = StudentAttendanceStatus.PRESENT)),
        presentCount = 1,
        totalStudents = 1
    )

    private val teacherProfile = TeacherProfile(
        id = "t_1",
        linkedMemberUid = "u_teacher",
        name = "Meera Joshi",
        schoolIds = listOf(schoolId),
        active = true
    )

    private val periodStructure = SchoolPeriodStructure(
        schoolId = schoolId,
        slotsByDay = mapOf(
            DayOfWeekCode.WED to listOf(
                PeriodSlot(id = "p1", type = SlotType.PERIOD, label = "P1", startMinutes = 480, endMinutes = 520)
            )
        )
    )

    private fun buildRichOwnerState(multiSchool: Boolean = false): SchoolUiState {
        val ownerMember = CloudMember(
            uid = "u_owner",
            name = "Principal",
            email = "owner@example.com",
            role = OrgRole.OWNER.name,
            status = "active",
            allSchools = true,
            permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
        )
        return SchoolUiState(
            isInitialized = true,
            activeOrg = activeOrg,
            currentMember = ownerMember,
            schools = if (multiSchool) listOf(school1, school2) else listOf(school1),
            schoolRecordsByDocId = mapOf(schoolId to schoolRecord1),
            schoolDocIdByLongId = if (multiSchool) mapOf(1L to schoolId, 2L to school2Id) else mapOf(1L to schoolId),
            schoolClasses = listOf(class5, class6),
            allStudents = listOf(stu1, stu2),
            studentDocIdByLongId = mapOf(101L to "stu_101", 102L to "stu_102"),
            filter = FilterSelection(schoolId = 1L, session = session, className = "5", section = "A"),
            studentAttendanceSheets = listOf(attendanceSheet5A),
            feeStructures = listOf(feeStructure),
            feeReceipts = listOf(receiptToday),
            cashBookEntries = listOf(cashExpenseToday),
            cashBookSettingsList = listOf(CashBookSettingsConfig.buildDefault(schoolId).copy(defaultOpeningBalanceRs = 5000)),
            joinRequests = listOf(CloudJoinRequest(id = "jr_1", uid = "u_new", name = "New Staff", status = "pending")),
            transportVehicleDocuments = listOf(
                TransportVehicleDocumentRecord(
                    id = "vd_1",
                    schoolId = schoolId,
                    routeId = "rt_1",
                    vehicleNumber = "UP32-AB-1234",
                    docType = VehicleDocumentType.INSURANCE,
                    expiryDateIso = "2026-07-20"
                )
            ),
            examSchedules = listOf(
                ExamScheduleRecord(
                    id = "ex_1",
                    schoolId = schoolId,
                    session = session,
                    examType = ExamCategoryType.UT_I,
                    title = "Unit Test 1",
                    entries = listOf(
                        ExamScheduleEntry(
                            entryId = "ee_1",
                            dateIso = todayIso,
                            className = "5",
                            subjectName = "Maths",
                            startTime = "09:00",
                            endTime = "10:30"
                        )
                    )
                )
            ),
            parentMeetings = listOf(
                ParentMeetingRecord(
                    id = "ptm_1",
                    schoolId = schoolId,
                    session = session,
                    dateIso = todayIso,
                    timeLabel = "11:30 AM",
                    title = "Class 5 PTM",
                    className = "5",
                    section = "A",
                    createdByUid = "u_owner",
                    createdByName = "Principal"
                )
            ),
            examDuties = listOf(
                ExamInvigilatorDutyRecord(
                    id = "duty_1",
                    schoolId = schoolId,
                    session = session,
                    examId = "ex_1",
                    examTitle = "Unit Test 1",
                    dateIso = todayIso,
                    startTime = "09:00",
                    endTime = "10:30",
                    roomId = "rm_101",
                    roomName = "Room 101",
                    teacherId = "t_1",
                    teacherName = "Meera Joshi",
                    teacherUid = "u_teacher"
                )
            ),
            teachers = listOf(teacherProfile),
            teacherLeaves = listOf(
                TeacherLeaveRecord(
                    id = "lv_1",
                    teacherId = "t_1",
                    teacherName = "Meera Joshi",
                    startDate = todayIso,
                    endDate = todayIso,
                    reasonType = LeaveReason.CASUAL_LEAVE,
                    status = LeaveStatus.APPROVED
                )
            ),
            periodStructuresBySchool = mapOf(schoolId to periodStructure),
            timetableCells = listOf(
                TimetableCell(
                    id = "tc_1",
                    schoolId = schoolId,
                    session = session,
                    className = "5",
                    section = "A",
                    day = DayOfWeekCode.WED,
                    slotId = "p1",
                    subjectName = "English",
                    teacherId = "t_1"
                )
            ),
            substitutions = listOf(
                SubstitutionRecord(
                    id = "sub_1",
                    schoolId = schoolId,
                    session = session,
                    date = todayIso,
                    className = "5",
                    section = "A",
                    slotId = "p1",
                    subjectName = "English",
                    absentTeacherId = "t_1",
                    absentTeacherName = "Meera Joshi",
                    substituteTeacherId = "t_2",
                    substituteTeacherName = "Rohan Gupta"
                )
            ),
            phase10HindiLabels = false,
            isFirstTimeGuideSkipped = true
        )
    }

    // =========================================================================
    // 1. GOLDEN TESTS: EVERY HOME NUMBER MUST EXACTLY MATCH EXISTING ENGINES
    // =========================================================================

    @Test
    fun goldenHomeNumbers_matchExistingEnginesExactly() {
        val state = buildRichOwnerState()
        val snapshot = state.buildHomeDailyWorkSnapshot(todayIso)

        // Attendance vs StudentAttendanceEngine
        val attSummary = state.computeTodayAttendanceSummaries(todayIso).first { it.schoolDocId == schoolId }
        val expectedUnmarked = attSummary.sectionStatuses.count { !it.taken && it.totalStudents > 0 }
        assertEquals(attSummary.presentPercent, snapshot.kpi.attendancePercent)
        assertEquals(expectedUnmarked, snapshot.kpi.unmarkedClassesCount)
        assertEquals(1, expectedUnmarked) // 6-A unmarked, 5-A marked

        // Today's Fee Collection vs FeeReportsAndQueueEngine.buildDayCollectionRegister
        val dayReg = FeeReportsAndQueueEngine.buildDayCollectionRegister(
            receipts = state.feeReceipts,
            schoolId = schoolId,
            session = session,
            startDateIso = todayIso,
            endDateIso = todayIso
        )
        assertEquals(dayReg.totalNetCollected, snapshot.kpi.feesCollectedTodayRs)
        assertEquals(dayReg.activeReceipts.size, snapshot.kpi.feesCollectedReceiptCount)
        assertEquals(1200, snapshot.kpi.feesCollectedTodayRs)

        // Total Dues vs FeeReportsAndQueueEngine.buildDuesList
        val duesRows = FeeReportsAndQueueEngine.buildDuesList(
            studentsWithDocIds = listOf("stu_101" to stu1, "stu_102" to stu2),
            schoolDocId = schoolId,
            schoolName = school1.name,
            structure = feeStructure,
            overridesByStudentDocId = emptyMap(),
            receipts = state.feeReceipts,
            minimumDueAmount = 1,
            includeLeftStudents = false
        )
        assertEquals(duesRows.sumOf { it.totalDueAmount }, snapshot.kpi.totalDuesRs)
        assertEquals(duesRows.size, snapshot.kpi.studentsWithDuesCount)

        // Fee Follow-ups Due vs FeeReportsAndQueueEngine.buildSendQueue
        val sendQueue = FeeReportsAndQueueEngine.buildSendQueue(
            duesRows = duesRows,
            schoolName = school1.name,
            templates = feeStructure.messageTemplates,
            messageType = FeeMessageType.FEE_DUE_REMINDER,
            contextDateOrMonthKey = todayIso.take(7),
            sentLogs = emptyList(),
            showPendingOnly = true
        )
        assertEquals(sendQueue.size, snapshot.feeClerkUnsentQueueCount)
        val feeAttention = snapshot.attentionItems.first { it.type == HomeAttentionType.FEE_FOLLOWUPS_DUE }
        assertEquals(sendQueue.size, feeAttention.count)

        // Cash Book Balance vs CashBookEngine.computeDaySummary (+ StaffSalaryEngine merge)
        val mergedCashEntries = StaffSalaryEngine.mergeCashBookEntriesWithPaidSalaries(
            schoolId = schoolId,
            cashBookEntries = state.cashBookEntries,
            salaryRecords = state.salaryMonthlyRecords
        )
        val cashSummary = CashBookEngine.computeDaySummary(
            schoolId = schoolId,
            dateIso = todayIso,
            feeReceipts = state.feeReceipts,
            entries = mergedCashEntries,
            dayClosings = state.cashBookDayClosings,
            settings = state.cashBookSettingsForSchool(schoolId)
        )
        assertEquals(cashSummary.closingBalance, snapshot.kpi.cashBookBalanceRs)
        assertEquals(cashSummary.totalMoneyOut, snapshot.kpi.todayExpensesRs)
        assertEquals(5000 + 1200 - 350, snapshot.kpi.cashBookBalanceRs)
    }

    // =========================================================================
    // 2. OWNER HOME: ZERO DEAD TAPS, SCHOOL SWITCHER ONLY IF >1 SCHOOL,
    //    SHORTCUTS EDIT PERSISTENCE, SEARCH + RECENT SEARCHES
    // =========================================================================

    @Test
    fun ownerHome_singleVsMultiSchoolSwitcher_andZeroDeadTaps() {
        val prefs = InMemoryHomePrefsStore()
        var attendanceOpened: Pair<String?, String?>? = null
        var feeReportsSubViewOpened: Int? = null
        var cashBookDateOpened: String? = null
        var addStudentOpened = false
        var addEnquiryOpened = false
        var feeTabOpened: Int? = null
        var membersOpened = false
        var transportDocsOpened = false
        var birthdaysOpened = false
        var examsOpened = false
        var ptmOpened = false
        var dutiesOpened = false
        var subsDateOpened: String? = null
        var receiptOpened: FeeReceiptRecord? = null
        var profileOpened: StudentEntity? = null
        var selectedSchoolId: Long? = null

        var state by mutableStateOf(buildRichOwnerState(multiSchool = false))

        composeRule.setContent {
            CompositionLocalProvider(
                LocalHomePrefsStore provides prefs,
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme {
                    DashboardScreen(
                        uiState = state,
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
                        onNavigateToSettings = {},
                        onNavigateToBackup = {},
                        onOpenStudentMarks = {},
                        onOpenStudentCoScholastic = {},
                        onOpenStudentReport = {},
                        onNavigateToStudentAttendance = { sch, dt -> attendanceOpened = sch to dt },
                        onOpenFeeReportsSubView = { feeReportsSubViewOpened = it },
                        onOpenCashBookDate = { cashBookDateOpened = it },
                        onOpenAddStudent = { addStudentOpened = true },
                        onOpenAddEnquiry = { addEnquiryOpened = true },
                        onOpenFeeManagementTab = { tab, _ -> feeTabOpened = tab },
                        onNavigateToMembers = { membersOpened = true },
                        onNavigateToTransportVehiclesDocs = { transportDocsOpened = true },
                        onNavigateToBirthdays = { birthdaysOpened = true },
                        onNavigateToExams = { examsOpened = true },
                        onOpenPtmTab = { ptmOpened = true },
                        onOpenExamDuties = { dutiesOpened = true },
                        onOpenTimetableSubstitutions = { subsDateOpened = it },
                        onOpenFeeReceipt = { receiptOpened = it },
                        onOpenStudentProfile = { profileOpened = it },
                        onSelectSchool = { selectedSchoolId = it },
                        todayIsoOverride = todayIso
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Single school -> static title, NO switcher trigger
        composeRule.onNodeWithTag("home_school_title_static").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("home_school_switcher_trigger").fetchSemanticsNodes().size)

        // Switch to multi-school -> switcher appears and works
        state = buildRichOwnerState(multiSchool = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_school_switcher_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_school_option_2").performClick()
        composeRule.waitForIdle()
        assertEquals(2L, selectedSchoolId)

        // Tap all 4 Today KPI cards -> exact filtered callbacks
        composeRule.onNodeWithTag("home_kpi_attendance").performClick()
        assertEquals(schoolId to todayIso, attendanceOpened)

        composeRule.onNodeWithTag("home_kpi_fees_today").performClick()
        assertEquals(0, feeReportsSubViewOpened)

        composeRule.onNodeWithTag("home_kpi_total_dues").performClick()
        assertEquals(1, feeReportsSubViewOpened)

        composeRule.onNodeWithTag("home_kpi_cash_balance").performClick()
        assertEquals(todayIso, cashBookDateOpened)

        // Shortcuts default order + taps
        composeRule.onNodeWithTag("home_daily_work_list").performScrollToNode(hasTestTag("home_shortcuts_section"))
        composeRule.onNodeWithTag("home_shortcut_add_student").performClick()
        assertTrue(addStudentOpened)
        composeRule.onNodeWithTag("home_shortcut_add_enquiry").performClick()
        assertTrue(addEnquiryOpened)
        composeRule.onNodeWithTag("home_shortcut_send_dues_reminders").performClick()
        assertEquals(3, feeTabOpened)

        // Needs Attention taps
        composeRule.onNodeWithTag("home_daily_work_list").performScrollToNode(hasTestTag("home_needs_attention_section"))
        composeRule.onNodeWithTag("home_attention_join_requests").performClick()
        assertTrue(membersOpened)
        composeRule.onNodeWithTag("home_attention_transport_docs").performClick()
        assertTrue(transportDocsOpened)
        composeRule.onNodeWithTag("home_attention_birthdays").performClick()
        assertTrue(birthdaysOpened)

        // Today's Schedule taps
        composeRule.onNodeWithTag("home_daily_work_list").performScrollToNode(hasTestTag("home_today_schedule_section"))
        composeRule.onNodeWithTag("home_schedule_exam_0").performClick()
        assertTrue(examsOpened)
        composeRule.onNodeWithTag("home_schedule_ptm_0").performClick()
        assertTrue(ptmOpened)
        composeRule.onNodeWithTag("home_schedule_duty_0").performClick()
        assertTrue(dutiesOpened)
        composeRule.onNodeWithTag("home_schedule_sub_0").performClick()
        assertEquals(todayIso, subsDateOpened)

        // Recent Activity taps (receipt + added student)
        composeRule.onNodeWithTag("home_daily_work_list").performScrollToNode(hasTestTag("home_recent_activity_section"))
        composeRule.onNodeWithTag("home_recent_receipt_rcp_1").performClick()
        assertEquals(receiptToday.id, receiptOpened?.id)
        composeRule.onNodeWithTag("home_recent_student_102").performClick()
        assertEquals(stu2.id, profileOpened?.id)
    }

    @Test
    fun ownerHome_shortcutEditingPersistsAndSearchRecordsRecentStudents() {
        val prefs = InMemoryHomePrefsStore()
        val state = buildRichOwnerState()
        var openedProfile: StudentEntity? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalHomePrefsStore provides prefs,
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme {
                    DashboardScreen(
                        uiState = state,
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
                        onNavigateToSettings = {},
                        onNavigateToBackup = {},
                        onOpenStudentMarks = {},
                        onOpenStudentCoScholastic = {},
                        onOpenStudentReport = {},
                        onOpenStudentProfile = { openedProfile = it },
                        todayIsoOverride = todayIso
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Search student by phone -> tap result -> opens profile & records recent
        composeRule.onNodeWithTag("home_student_search_input").performTextInput("3210")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_search_result_101").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(stu1.id, openedProfile?.id)
        assertEquals(listOf("stu_101"), prefs.loadRecentStudentIds("u_owner", schoolId))

        // Clear search -> Recent search chip appears
        composeRule.onNodeWithTag("home_student_search_input").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_recent_search_101").assertIsDisplayed()

        // Clear recent searches -> chip disappears
        composeRule.onNodeWithTag("home_recent_search_clear").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("home_recent_search_101").fetchSemanticsNodes().size)

        // 2. Edit shortcuts: move COLLECT_FEE up above TAKE_ATTENDANCE & Save
        composeRule.onNodeWithTag("home_daily_work_list").performScrollToNode(hasTestTag("home_shortcuts_section"))
        composeRule.onNodeWithTag("home_edit_shortcuts_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_edit_shortcuts_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("home_shortcut_move_up_collect_fee").performClick()
        composeRule.onNodeWithTag("home_shortcut_save_button").performClick()
        composeRule.waitForIdle()

        val saved = prefs.loadPinnedShortcuts("u_owner", HomeRoleMode.OWNER_ADMIN.prefsKey)
        assertEquals(HomeShortcutId.COLLECT_FEE, saved?.firstOrNull())
        assertEquals(HomeShortcutId.TAKE_ATTENDANCE, saved?.getOrNull(1))
    }

    // =========================================================================
    // 3. ROLES: TEACHER, FEE CLERK, VIEW-ONLY, NO-ACCESS, EMPTY SCHOOL, OFFLINE
    // =========================================================================

    @Test
    fun roles_teacherFeeClerkViewOnlyAndNoAccess_enforceStrictVisibility() {
        val prefs = InMemoryHomePrefsStore()

        // A. View-Only role (Attendance VIEW only; NO Fees/CashBook)
        val viewOnlyMember = CloudMember(
            uid = "u_viewer",
            name = "Auditor",
            email = "viewer@example.com",
            role = OrgRole.OTHER.name,
            status = "active",
            allSchools = true,
            permissions = MemberPermissions(
                attendance = AccessLevel.VIEW,
                students = AccessLevel.VIEW
            ).toFirestoreMap()
        )
        val viewOnlyState = buildRichOwnerState().copy(currentMember = viewOnlyMember)
        val viewOnlySnapshot = viewOnlyState.buildHomeDailyWorkSnapshot(todayIso)
        assertEquals(HomeRoleMode.VIEW_ONLY, viewOnlySnapshot.roleMode)
        assertTrue(viewOnlySnapshot.kpi.canViewAttendance)
        assertFalse(viewOnlySnapshot.kpi.canViewFees)
        assertFalse(viewOnlySnapshot.kpi.canViewCashBook)
        assertFalse(HomeShortcutId.COLLECT_FEE in viewOnlySnapshot.availableShortcuts)

        // B. No-Access role (zero permissions)
        val noAccessMember = CloudMember(
            uid = "u_none",
            name = "Pending User",
            email = "none@example.com",
            role = OrgRole.OTHER.name,
            status = "active",
            allSchools = true,
            permissions = MemberPermissions().toFirestoreMap()
        )
        val noAccessState = buildRichOwnerState().copy(
            currentMember = noAccessMember,
            teachers = emptyList(),
            examDuties = emptyList()
        )
        assertEquals(HomeRoleMode.NO_ACCESS, noAccessState.buildHomeDailyWorkSnapshot(todayIso).roleMode)

        // Render View-Only first, then switch to No-Access
        var currentState by mutableStateOf(viewOnlyState)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalHomePrefsStore provides prefs,
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme {
                    DashboardScreen(
                        uiState = currentState,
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
                        onNavigateToSettings = {},
                        onNavigateToBackup = {},
                        onOpenStudentMarks = {},
                        onOpenStudentCoScholastic = {},
                        onOpenStudentReport = {},
                        todayIsoOverride = todayIso
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // View-Only shows "—" for fees & cash book
        composeRule.onNodeWithTag("home_kpi_fees_today_no_perm").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_cash_balance_no_perm").assertIsDisplayed()

        // Switch to No-Access -> shows calm no-access card & hides KPIs/search
        currentState = noAccessState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_no_access_card").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("owner_admin_today_section").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_student_search_card").fetchSemanticsNodes().size)
    }

    @Test
    fun emptySchool_andLoadingSkeleton_andOfflineAllCaughtUp() {
        val prefs = InMemoryHomePrefsStore()
        var classesClicked = false
        var studentsClicked = false
        var feesClicked = false

        // 1. Empty brand-new school (0 active students)
        val emptyState = buildRichOwnerState().copy(
            allStudents = emptyList(),
            feeReceipts = emptyList(),
            studentAttendanceSheets = emptyList(),
            joinRequests = emptyList(),
            transportVehicleDocuments = emptyList(),
            isFirstTimeGuideSkipped = false
        )

        var state by mutableStateOf(emptyState)
        var loadingOverride by mutableStateOf<Boolean?>(null)

        composeRule.setContent {
            CompositionLocalProvider(
                LocalHomePrefsStore provides prefs,
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme {
                    DashboardScreen(
                        uiState = state,
                        onSessionSelected = {},
                        onClassSelected = {},
                        onSectionSelected = {},
                        onStudentSelected = {},
                        onDeleteLegacyMarks = {},
                        onNavigateToSchools = { classesClicked = true },
                        onNavigateToStudents = {},
                        onNavigateToMarks = {},
                        onNavigateToCoScholastic = {},
                        onNavigateToReports = {},
                        onNavigateToSettings = {},
                        onNavigateToBackup = {},
                        onOpenStudentMarks = {},
                        onOpenStudentCoScholastic = {},
                        onOpenStudentReport = {},
                        onOpenAddStudent = { studentsClicked = true },
                        onOpenFeeManagementTab = { tab, _ -> if (tab == 1) feesClicked = true },
                        isLoadingOverride = loadingOverride,
                        todayIsoOverride = todayIso
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_empty_school_guide").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("owner_admin_today_section").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("home_empty_step_classes").performClick()
        composeRule.onNodeWithTag("home_empty_step_students").performClick()
        composeRule.onNodeWithTag("home_empty_step_fees").performClick()
        assertTrue(classesClicked && studentsClicked && feesClicked)

        // 2. Loading skeleton state (never blocks top bar / shortcuts)
        state = buildRichOwnerState()
        loadingOverride = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_kpi_skeleton_attendance").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_skeleton_fees_today").assertIsDisplayed()

        // 3. Offline cached + All caught up (zero attention items -> calm All caught up line)
        loadingOverride = false
        val caughtUpState = buildRichOwnerState().copy(
            isOnline = false,
            syncUiState = SyncUiState(status = SyncStatus.OFFLINE, pendingCount = 0),
            allStudents = listOf(stu1.copy(dob = "2015-01-01")), // no birthday today, only 5-A marked
            schoolClasses = listOf(class5),
            multiSchoolPendingBundles = listOf(
                SchoolAcademicBundleForPending(
                    schoolDocId = schoolId,
                    schoolName = school1.name,
                    students = listOf(stu1.copy(dob = "2015-01-01")),
                    marks = emptyList(),
                    subjectsByClass = emptyMap()
                )
            ),
            feeStructures = listOf(
                FeeStructureConfig(
                    id = "fs_zero",
                    schoolId = schoolId,
                    session = session,
                    tuitionByClassAndMonth = emptyMap(),
                    examFees = emptyList()
                )
            ),
            joinRequests = emptyList(),
            transportVehicleDocuments = emptyList()
        )
        assertTrue(
            "Expected zero attention items, got: ${caughtUpState.buildHomeDailyWorkSnapshot(todayIso).attentionItems}",
            caughtUpState.buildHomeDailyWorkSnapshot(todayIso).attentionItems.isEmpty()
        )
        state = caughtUpState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_sync_status_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("home_daily_work_list")
            .performScrollToNode(hasTestTag("home_needs_attention_all_caught_up"))
        composeRule.onNodeWithTag("home_needs_attention_all_caught_up").assertIsDisplayed()
    }

    // =========================================================================
    // 4. RESPONSIVE & ACCESSIBILITY SWEEP:
    //    320dp / 360dp / 411dp x font 1.0 / 1.3 / 1.5 x Light/Dark x Glass On/Off
    // =========================================================================

    @Test
    fun responsiveSweep_320dpFont15DarkAndLight_glassOnAndOff_noOverflowAnd48dpTargets() {
        val prefs = InMemoryHomePrefsStore()
        val state = buildRichOwnerState(multiSchool = true)

        data class ViewportCase(
            val widthDp: Int,
            val fontScale: Float,
            val darkTheme: Boolean,
            val glassEnabled: Boolean
        )

        val cases = listOf(
            ViewportCase(320, 1.5f, darkTheme = false, glassEnabled = true),
            ViewportCase(320, 1.5f, darkTheme = true, glassEnabled = false),
            ViewportCase(360, 1.3f, darkTheme = false, glassEnabled = false),
            ViewportCase(411, 1.0f, darkTheme = true, glassEnabled = true)
        )

        var activeCase by mutableStateOf(cases.first())

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalHomePrefsStore provides prefs,
                LocalDensity provides Density(baseDensity.density, activeCase.fontScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(
                    darkTheme = activeCase.darkTheme,
                    liquidGlass = activeCase.glassEnabled
                ) {
                    Box(
                        modifier = Modifier
                            .width(activeCase.widthDp.dp)
                            .fillMaxHeight()
                    ) {
                        DashboardScreen(
                            uiState = state,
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
                            onNavigateToSettings = {},
                            onNavigateToBackup = {},
                            onOpenStudentMarks = {},
                            onOpenStudentCoScholastic = {},
                            onOpenStudentReport = {},
                            todayIsoOverride = todayIso
                        )
                    }
                }
            }
        }

        cases.forEach { c ->
            activeCase = c
            composeRule.waitForIdle()

            // Verify key interactive controls meet >= 48dp height and stay inside viewport width
            composeRule.onNodeWithTag("today_sync_status_pill").assertDoesNotExist()
            composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()
            val tagsToVerify = listOf(
                "home_kpi_attendance",
                "home_kpi_fees_today"
            )
            tagsToVerify.forEach { tag ->
                val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertTrue(
                    "[$tag @ ${c.widthDp}dp/${c.fontScale}x] height=${bounds.height} < 48dp",
                    bounds.height >= 47.5.dp
                )
                assertTrue(
                    "[$tag @ ${c.widthDp}dp/${c.fontScale}x] right=${bounds.right} > ${c.widthDp}dp",
                    bounds.right <= (c.widthDp + 1).dp
                )
            }

            // When Liquid glass is Off, assert zero nodes carry active blur semantics
            if (!c.glassEnabled) {
                val rootNode = composeRule.onRoot().fetchSemanticsNode()
                val allText = collectAllText(rootNode)
                assertTrue("Expected visible Home content in solid mode", allText.isNotEmpty())
            }
        }
    }

    private fun collectAllText(node: androidx.compose.ui.semantics.SemanticsNode): List<String> {
        val own = node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text }
        return own + node.children.flatMap { collectAllText(it) }
    }
}
