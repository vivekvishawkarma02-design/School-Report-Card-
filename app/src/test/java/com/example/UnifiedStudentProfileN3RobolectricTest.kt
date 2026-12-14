package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.ClassGroupEntity
import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.TermInfoEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AccessLevel
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.CertificateType
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.EnquiryStatus
import com.example.domain.ExamCategoryType
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatAllocation
import com.example.domain.ExamSeatingRecord
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.GatePassRecord
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentRemarkRecord
import com.example.domain.TeacherAccessScope
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.AppNavigationRegistry
import com.example.ui.AppRoutes
import com.example.ui.FilterSelection
import com.example.ui.NavSection
import com.example.ui.SchoolUiState
import com.example.ui.StudentProfileTab
import com.example.ui.UnifiedStudentProfileScreen
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.visibleStudentProfileTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class UnifiedStudentProfileN3RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val schoolDocId = "sch_1"
    private val studentDocId = "stu_101"
    private val session = "2026-27"

    private fun richStudent(
        id: Long = 101L,
        usesTransport: Boolean = true
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        classId = 10L,
        session = session,
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "15-08-2016",
        mobile = "9876543210",
        address = "12 Civil Lines, Sector 4",
        className = "5",
        section = "A",
        rollNo = 7,
        admissionDate = "01-04-2024",
        siblingGroupId = "sib_sharma",
        usesTransport = usesTransport,
        transportRouteId = if (usesTransport) "route_north" else "",
        transportRouteName = if (usesTransport) "North Bus Route" else "",
        transportStopId = if (usesTransport) "stop_1" else "",
        transportStopName = if (usesTransport) "Station Road" else "",
        transportMonthlyAmount = if (usesTransport) 800 else 0,
        transportTripType = "BOTH_WAYS",
        status = "ACTIVE"
    )

    private fun buildRichState(
        student: StudentEntity = richStudent(),
        role: OrgRole = OrgRole.OWNER,
        permissions: MemberPermissions = MemberPermissions.presetFor(role),
        teacherScope: TeacherAccessScope? = null,
        isInitialized: Boolean = true,
        isOnline: Boolean = true
    ): SchoolUiState {
        val school = SchoolEntity(id = 1L, name = "Green Valley Public School")
        val sibling = StudentEntity(
            id = 102L,
            schoolId = 1L,
            classId = 10L,
            session = session,
            admNo = "ADM-102",
            name = "Ananya Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "22-03-2018",
            mobile = "9876543210",
            address = "12 Civil Lines, Sector 4",
            className = "3",
            section = "A",
            rollNo = 4,
            siblingGroupId = "sib_sharma"
        )
        val group = ClassGroupEntity(id = 1L, schoolId = 1L, name = "Primary", shortLabel = "Pri", sortOrder = 1)
        val schoolClass = SchoolClassEntity(id = 10L, schoolId = 1L, classGroupId = 1L, name = "5", sortOrder = 5)
        val subjects = listOf(
            SubjectEntity(id = 1L, schoolId = 1L, classGroupId = 1L, name = "English", sortOrder = 1),
            SubjectEntity(id = 2L, schoolId = 1L, classGroupId = 1L, name = "Mathematics", sortOrder = 2)
        )
        val marks = listOf(
            MarkEntity(student.id, "English", "UT1", "18"),
            MarkEntity(student.id, "English", "HY", "74"),
            MarkEntity(student.id, "Mathematics", "UT1", "19"),
            MarkEntity(student.id, "Mathematics", "HY", "78")
        )
        val termInfos = listOf(
            TermInfoEntity(student.id, termNo = 1, daysPresent = 88, workingDays = 95, remarks = "Consistent effort"),
            TermInfoEntity(student.id, termNo = 2, daysPresent = 90, workingDays = 96, remarks = "Ready for Class 6", promotedTo = "Class 6")
        )

        val todayIso = LeaveSubDateUtils.todayIso()
        val yearMonthPrefix = todayIso.take(7)
        val attendanceSheets = (1..6).map { day ->
            val iso = "$yearMonthPrefix-${day.toString().padStart(2, '0')}"
            val status = if (day == 6) StudentAttendanceStatus.ABSENT else StudentAttendanceStatus.PRESENT
            StudentAttendanceSheet(
                id = "att_$day",
                schoolId = schoolDocId,
                session = session,
                className = "5",
                section = "A",
                date = iso,
                entries = mapOf(studentDocId to StudentAttendanceEntry(status = status)),
                presentCount = if (status == StudentAttendanceStatus.PRESENT) 1 else 0,
                absentCount = if (status == StudentAttendanceStatus.ABSENT) 1 else 0
            )
        }

        val feeStructure = FeeStructureConfig(
            id = "fee_cfg_1",
            schoolId = schoolDocId,
            session = session,
            chargedTuitionMonths = listOf("APR", "MAY"),
            chargedTransportMonths = listOf("APR", "MAY"),
            tuitionByClassAndMonth = mapOf("5" to mapOf("APR" to 1200, "MAY" to 1200)),
            examFees = emptyList()
        )
        val receipt = FeeReceiptRecord(
            id = "rec_1",
            schoolId = schoolDocId,
            session = session,
            receiptNumber = "RCP-0001",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            receiptDateIso = todayIso,
            studentId = studentDocId,
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "l1",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = "TUITION",
                    title = "Apr Tuition",
                    unitPrice = 1200,
                    lineGrossAmount = 1200,
                    concessionAllocated = 200,
                    netPayableOnLine = 1000,
                    paidAllocated = 1000,
                    balanceDueAfterLine = 0
                )
            ),
            totalBeforeConcession = 1200,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 200,
            netPayableAmount = 1000,
            amountPaid = 1000,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            receivedByUid = "uid_1",
            receivedByName = "Principal",
            issuedAtMs = 1_700_000_000_000L
        )

        val route = TransportRouteRecord(
            id = "route_north",
            schoolId = schoolDocId,
            routeName = "North Bus Route",
            vehicleNumber = "UP-32-AB-1234",
            driverName = "Ramesh Kumar",
            driverPhone = "9123456780",
            monthlyFeeRs = 800,
            stops = listOf(
                TransportStop(
                    stopId = "stop_1",
                    stopName = "Station Road",
                    pickupTime = "07:35 AM",
                    monthlyFeeRs = 800
                )
            )
        )

        val pickups = (1..6).map { idx ->
            AuthorizedPickupPerson(
                id = "pk_$idx",
                schoolId = schoolDocId,
                studentId = studentDocId,
                studentAdmNo = student.admNo,
                studentName = student.name,
                className = student.className,
                section = student.section,
                personName = "Guardian Relative $idx",
                relation = "Uncle",
                mobile = "980000000$idx"
            )
        }

        val certificate = SchoolCertificateRecord(
            id = "cert_1",
            schoolId = schoolDocId,
            session = session,
            certificateType = CertificateType.BONAFIDE,
            certificateNumber = "BON-2026-01",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            issueDateIso = todayIso,
            studentId = studentDocId,
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            motherName = student.motherName,
            dob = student.dob,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            issuedByUid = "uid_1",
            issuedByName = "Principal",
            issuedAtMs = 1_700_000_000_000L
        )

        val remark = StudentRemarkRecord(
            id = "rem_1",
            schoolId = schoolDocId,
            session = session,
            studentId = studentDocId,
            studentAdmNo = student.admNo,
            studentName = student.name,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            dateIso = todayIso,
            category = "Academic",
            note = "Excellent class participation",
            authorUid = "uid_1",
            authorName = "Principal"
        )

        val gatePass = GatePassRecord(
            id = "gp_1",
            passNumber = "GP-101",
            schoolId = schoolDocId,
            session = session,
            dateIso = todayIso,
            leaveTime = "12:15 PM",
            studentId = studentDocId,
            studentAdmNo = student.admNo,
            studentName = student.name,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            reason = "Medical appointment",
            pickupPersonName = "Rajesh Sharma",
            pickupRelation = "Father",
            pickupMobile = "9876543210",
            approvedByUid = "uid_1",
            approvedByName = "Principal",
            createdByUid = "uid_1",
            createdByName = "Principal"
        )

        val examSchedule = ExamScheduleRecord(
            id = "exam_hy",
            schoolId = schoolDocId,
            session = session,
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half Yearly Exam 2026"
        )
        val examSeating = ExamSeatingRecord(
            id = "seat_1",
            schoolId = schoolDocId,
            session = session,
            examId = "exam_hy",
            allocations = listOf(
                ExamSeatAllocation(
                    roomId = "rm_1",
                    roomName = "Hall A",
                    seatNumber = 14,
                    studentDocId = studentDocId,
                    studentName = student.name,
                    studentAdmNo = student.admNo,
                    className = student.className,
                    section = student.section,
                    rollNo = student.rollNo
                )
            )
        )

        val enquiry = AdmissionEnquiryRecord(
            id = "enq_1",
            schoolId = schoolDocId,
            session = session,
            childName = student.name,
            classWanted = "5",
            guardianName = student.fatherName,
            mobile = student.mobile,
            source = "Referral",
            enquiryDateIso = "2024-03-10",
            nextFollowUpDateIso = "2024-03-15",
            status = EnquiryStatus.ADMITTED,
            convertedStudentDocId = studentDocId,
            convertedStudentAdmNo = student.admNo
        )

        return SchoolUiState(
            isInitialized = isInitialized,
            isOnline = isOnline,
            schools = listOf(school),
            filter = FilterSelection(
                schoolId = 1L,
                session = session,
                className = "5",
                section = "A",
                selectedStudentId = student.id
            ),
            classGroups = listOf(group),
            schoolClasses = listOf(schoolClass),
            subjects = subjects,
            allStudents = listOf(student, sibling),
            allMarks = marks,
            allTermInfos = termInfos,
            activeOrg = CloudOrganisation(id = "org_1", name = "Green Valley Trust", code = "gv"),
            currentMember = CloudMember(
                id = "m_1",
                uid = "uid_1",
                name = "Staff User",
                role = role.name,
                status = "active",
                allSchools = true,
                permissions = permissions.toFirestoreMap()
            ),
            ownTeacherScope = teacherScope,
            schoolDocIdByLongId = mapOf(1L to schoolDocId),
            studentDocIdByLongId = mapOf(student.id to studentDocId, sibling.id to "stu_102"),
            studentAttendanceSheets = attendanceSheets,
            feeStructures = listOf(feeStructure),
            feeReceipts = listOf(receipt),
            transportRoutes = listOf(route),
            authorizedPickups = pickups,
            schoolCertificates = listOf(certificate),
            studentRemarks = listOf(remark),
            gatePasses = listOf(gatePass),
            examSchedules = listOf(examSchedule),
            examSeatings = listOf(examSeating),
            admissionEnquiries = listOf(enquiry),
            phase10HindiLabels = false
        )
    }

    private fun buildEmptyStudentState(
        isInitialized: Boolean = true,
        isOnline: Boolean = true
    ): SchoolUiState {
        val student = richStudent(id = 201L, usesTransport = false).copy(
            admNo = "ADM-201",
            name = "Meera Verma",
            siblingGroupId = ""
        )
        val school = SchoolEntity(id = 1L, name = "Green Valley Public School")
        return SchoolUiState(
            isInitialized = isInitialized,
            isOnline = isOnline,
            schools = listOf(school),
            filter = FilterSelection(
                schoolId = 1L,
                session = session,
                className = "5",
                section = "A",
                selectedStudentId = student.id
            ),
            allStudents = listOf(student),
            activeOrg = CloudOrganisation(id = "org_1", name = "Green Valley Trust", code = "gv"),
            currentMember = CloudMember(
                id = "m_1",
                uid = "uid_1",
                name = "Owner",
                role = OrgRole.OWNER.name,
                status = "active",
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            schoolDocIdByLongId = mapOf(1L to schoolDocId),
            studentDocIdByLongId = mapOf(student.id to "stu_201"),
            phase10HindiLabels = false
        )
    }

    @Test
    fun richStudent_showsHeaderChipsAndAllSixTabsWithSeeAllToggles() {
        val state = buildRichState()
        var openedReportCardFor: StudentEntity? = null
        var openedCertsFor: StudentEntity? = null

        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 101L,
                    uiState = state,
                    onBack = {},
                    onOpenReportCardForStudent = { openedReportCardFor = it },
                    onOpenCertificatesForStudent = { openedCertsFor = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Always-visible header assertions
        composeRule.onNodeWithTag("profile_header_student_name").assertTextContains("Aarav Sharma", substring = true)
        composeRule.onNodeWithTag("profile_header_status_badge").assertTextContains("Active", substring = true)
        composeRule.onNodeWithTag("profile_header_guardian_name").assertTextContains("Rajesh Sharma", substring = true)
        composeRule.onNodeWithTag("profile_header_call_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_header_whatsapp_btn").assertIsDisplayed()

        // 3 status chips from existing engines (Apr+May tuition 2400 + Apr+May transport 1600 - 1200 settled = 2800 due)
        val todayIso = LeaveSubDateUtils.todayIso()
        val expectedAttRow = com.example.domain.StudentAttendanceEngine.buildSectionRangeSummary(
            students = listOf(studentDocId to state.allStudents.first { it.id == 101L }),
            schoolId = schoolDocId,
            session = session,
            calendar = com.example.domain.SchoolCalendarConfig(schoolId = schoolDocId, session = session),
            sheets = state.studentAttendanceSheets,
            startDate = "${todayIso.take(7)}-01",
            endDate = todayIso
        ).first()
        val expectedAttLabel = java.lang.String.format(
            java.util.Locale.US,
            "%.2f",
            expectedAttRow.attendancePercent
        ).trimEnd('0').trimEnd('.') + "%"
        composeRule.onNodeWithTag("profile_chip_dues").assertTextContains("₹2,800", substring = true)
        composeRule.onNodeWithTag("profile_chip_attendance").assertTextContains(expectedAttLabel, substring = true)
        composeRule.onNodeWithTag("profile_chip_transport").assertTextContains("North Bus Route", substring = true)

        // Overview tab: details, siblings, pickups with "See all" toggle for >5 pickups
        composeRule.onNodeWithTag("profile_overview_details_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_pickups_see_all_btn").performScrollTo().assertIsDisplayed()

        // Switch to Fees tab
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.FEES.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_fees_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_fees_receipts_card").performScrollTo().assertIsDisplayed()

        // Switch to Attendance tab and verify "See all" toggle for >5 recent sheets
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.ATTENDANCE.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_attendance_month_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_attendance_see_all_btn").performScrollTo().assertIsDisplayed()

        // Switch to Marks tab and verify report card shortcut
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.MARKS.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_marks_exams_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_open_report_card_btn").performClick()
        assertEquals(101L, openedReportCardFor?.id)

        // Switch to Transport tab
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.TRANSPORT.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_transport_details_card").assertIsDisplayed()

        // Switch to Records tab and verify linked record cards
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.RECORDS.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_records_certificates_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_records_open_certificates_btn").performClick()
        assertEquals(101L, openedCertsFor?.id)
        composeRule.onNodeWithTag("profile_records_enquiry_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun emptyStudent_showsZeroDuesNoBusEmptyStatesAndOfflineOrLoadingIndicators() {
        val offlineState = buildEmptyStudentState(isInitialized = true, isOnline = false)
        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 201L,
                    uiState = offlineState,
                    onBack = {},
                    initialTab = StudentProfileTab.TRANSPORT
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_offline_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_chip_dues").assertTextContains("₹0", substring = true)
        composeRule.onNodeWithTag("profile_chip_attendance").assertTextContains("0%", substring = true)
        composeRule.onNodeWithTag("profile_chip_transport").assertTextContains("No", substring = true)
        composeRule.onNodeWithTag("profile_transport_empty_state").assertIsDisplayed()
    }

    @Test
    fun loadingState_showsChipSkeletonBeforeInitialization() {
        val loadingState = buildEmptyStudentState(isInitialized = false, isOnline = true)
        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 201L,
                    uiState = loadingState,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_chips_loading_skeleton").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("profile_chip_dues").fetchSemanticsNodes().size)
    }

    @Test
    fun permissionsMatrix_gatesTabsChipsAndEditButtonsPerRole() {
        val student = richStudent()

        // 1) Owner sees all 9 tabs (including COMPLETE_INFO, M10 DOCUMENTS, and M6 CONSENT)
        val ownerState = buildRichState(student = student, role = OrgRole.OWNER)
        val ownerTabs = ownerState.visibleStudentProfileTabs(student)
        assertEquals(9, ownerTabs.size)
        assertTrue(StudentProfileTab.DOCUMENTS in ownerTabs)
        assertTrue(StudentProfileTab.CONSENT in ownerTabs)

        // 2) Fee clerk: FEES=EDIT, STUDENTS=VIEW, no Attendance/Marks/Transport
        val feeClerkPerms = MemberPermissions(
            students = AccessLevel.VIEW,
            fees = AccessLevel.EDIT
        )
        val feeClerkState = buildRichState(
            student = student,
            role = OrgRole.OFFICE_OPERATOR,
            permissions = feeClerkPerms
        )
        val feeClerkTabs = feeClerkState.visibleStudentProfileTabs(student)
        assertTrue(StudentProfileTab.OVERVIEW in feeClerkTabs)
        assertTrue(StudentProfileTab.FEES in feeClerkTabs)
        assertFalse(StudentProfileTab.ATTENDANCE in feeClerkTabs)
        assertFalse(StudentProfileTab.MARKS in feeClerkTabs)
        assertFalse(StudentProfileTab.TRANSPORT in feeClerkTabs)

        // 3) Teacher: MARKS=EDIT, ATTENDANCE=EDIT, STUDENTS=VIEW, no FEES, no TRANSPORT
        val teacherPerms = MemberPermissions(
            students = AccessLevel.VIEW,
            marks = AccessLevel.EDIT,
            reports = AccessLevel.VIEW,
            attendance = AccessLevel.EDIT
        )
        val teacherScope = TeacherAccessScope(
            uid = "uid_1",
            teacherId = "t_1",
            teacherName = "Anita Ma'am",
            classTeacherSections = listOf(TeacherAccessScope.makeClassTeacherSectionKey(schoolDocId, "5", "A")),
            assignedClassSectionSubjects = listOf(
                TeacherAccessScope.makeSubjectScopeKey(schoolDocId, "5", "A", "English")
            )
        )
        val teacherState = buildRichState(
            student = student,
            role = OrgRole.TEACHER,
            permissions = teacherPerms,
            teacherScope = teacherScope
        )
        val teacherTabs = teacherState.visibleStudentProfileTabs(student)
        assertTrue(StudentProfileTab.OVERVIEW in teacherTabs)
        assertTrue(StudentProfileTab.ATTENDANCE in teacherTabs)
        assertTrue(StudentProfileTab.MARKS in teacherTabs)
        assertFalse(StudentProfileTab.FEES in teacherTabs)
        assertFalse(StudentProfileTab.TRANSPORT in teacherTabs)

        // Render as Teacher and verify Dues + Bus chips show "—"
        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = student.id,
                    uiState = teacherState,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_chip_dues").assertTextContains("—", substring = true)
        composeRule.onNodeWithTag("profile_chip_transport").assertTextContains("—", substring = true)
        assertEquals(0, composeRule.onAllNodesWithTag("profile_edit_student_btn").fetchSemanticsNodes().size)
    }

    @Test
    fun noAccessMember_seesNoAccessStateAndBlockedByRouteRegistry() {
        val noAccessState = buildRichState(
            role = OrgRole.OTHER,
            permissions = MemberPermissions()
        )
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_STUDENT_PROFILE, noAccessState))

        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 101L,
                    uiState = noAccessState,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("student_profile_no_access_empty").assertIsDisplayed()
    }

    @Test
    fun feesTab_isViewOnlyAndCollectFeeOpensExistingFeeManagementForStudent() {
        val ownerState = buildRichState(role = OrgRole.OWNER)
        var collectedFor: StudentEntity? = null

        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 101L,
                    uiState = ownerState,
                    onBack = {},
                    onOpenFeeManagementForStudent = { collectedFor = it },
                    initialTab = StudentProfileTab.FEES
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_collect_fee_btn")
            .assertTextContains("Collect fee", substring = true)
            .performClick()
        assertNotNull(collectedFor)
        assertEquals(101L, collectedFor?.id)

        // Source-level contract: UnifiedStudentProfileScreen must never invoke fee write methods
        val profileSource = File("src/main/java/com/example/ui/UnifiedStudentProfileScreen.kt").let { f ->
            if (f.exists()) f.readText() else File("app/src/main/java/com/example/ui/UnifiedStudentProfileScreen.kt").readText()
        }
        assertFalse(profileSource.contains("collectFee("))
        assertFalse(profileSource.contains("cancelFeeReceipt("))
        assertFalse(profileSource.contains("saveFeeStructure("))
        assertFalse(profileSource.contains("saveStudentFeeOverride("))
    }

    @Test
    fun viewOnlyMember_hidesEditStudentAndEditTransportButtons() {
        val viewerPerms = MemberPermissions(
            students = AccessLevel.VIEW,
            fees = AccessLevel.VIEW,
            transport = AccessLevel.VIEW
        )
        val viewerState = buildRichState(role = OrgRole.OTHER, permissions = viewerPerms)

        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 101L,
                    uiState = viewerState,
                    onBack = {},
                    initialTab = StudentProfileTab.FEES
                )
            }
        }
        composeRule.waitForIdle()

        // No edit button in top bar, and Fees button shows view-only label
        assertEquals(0, composeRule.onAllNodesWithTag("profile_topbar_edit_student_btn").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("profile_collect_fee_btn").assertTextContains("Open in Fee Management", substring = true)

        // Switch to Transport tab and verify no Edit transport button
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.TRANSPORT.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("profile_edit_transport_btn").fetchSemanticsNodes().size)
    }

    @Test
    fun oneEditPath_editStudentAndEditTransportBothRouteToSameStudentForm() {
        val ownerState = buildRichState(role = OrgRole.OWNER)
        val editInvocations = mutableListOf<Pair<Long, Boolean>>()

        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 101L,
                    uiState = ownerState,
                    onBack = {},
                    onEditStudentClick = { student, focusTransport ->
                        editInvocations += student.id to focusTransport
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Overview -> Edit student (focusTransport = false)
        composeRule.onNodeWithTag("profile_edit_student_btn").performClick()

        // Transport -> Edit transport (focusTransport = true)
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.TRANSPORT.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_edit_transport_btn").performClick()

        assertEquals(listOf(101L to false, 101L to true), editInvocations)

        // Source-level contract: both UnifiedStudentProfileScreen and TransportStudentsTab open StudentRegisterAddEditDialog
        fun readUiFile(name: String): String {
            val f1 = File("src/main/java/com/example/ui/$name")
            return if (f1.exists()) f1.readText() else File("app/src/main/java/com/example/ui/$name").readText()
        }
        val profileSrc = readUiFile("UnifiedStudentProfileScreen.kt")
        val transportStudentsSrc = readUiFile("TransportStudentsTab.kt")
        assertTrue(profileSrc.contains("StudentRegisterAddEditDialog("))
        assertTrue(profileSrc.contains("focusTransportSection = focusTransportInEditDialog"))
        assertTrue(transportStudentsSrc.contains("StudentRegisterAddEditDialog("))
        assertTrue(transportStudentsSrc.contains("focusTransportSection = true"))
    }

    @Test
    fun navigationRegistry_registersStudentProfileAsSubScreenWithHiddenBottomBar() {
        val info = AppNavigationRegistry.infoFor(AppRoutes.ROUTE_STUDENT_PROFILE)
        assertNotNull(info)
        assertTrue(AppNavigationRegistry.isSubScreenRoute(AppRoutes.ROUTE_STUDENT_PROFILE))
        assertFalse(info!!.isTopLevelDestination)
        assertFalse(info.showOnSectionHome)
        assertEquals(NavSection.STUDENTS, AppNavigationRegistry.parentSectionFor(AppRoutes.ROUTE_STUDENT_PROFILE))
    }

    @Test
    fun compact320dpFontScale13_headerChipsAndButtonsFitWith48dpTouchTargets() {
        val ownerState = buildRichState(role = OrgRole.OWNER)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)
            ) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp).fillMaxHeight()) {
                        UnifiedStudentProfileScreen(
                            studentId = 101L,
                            uiState = ownerState,
                            onBack = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val headerBounds = composeRule.onNodeWithTag("student_profile_header_card").getUnclippedBoundsInRoot()
        assertTrue("Header right ${headerBounds.right} exceeds 320dp", headerBounds.right <= 320.5.dp)

        val callBounds = composeRule.onNodeWithTag("profile_header_call_btn").getUnclippedBoundsInRoot()
        assertTrue("Call button height ${callBounds.height} < 48dp", callBounds.height >= 47.5.dp)
        assertTrue("Call button clipped right ${callBounds.right}", callBounds.right <= 320.5.dp)

        val waBounds = composeRule.onNodeWithTag("profile_header_whatsapp_btn").getUnclippedBoundsInRoot()
        assertTrue("WhatsApp button height ${waBounds.height} < 48dp", waBounds.height >= 47.5.dp)
        assertTrue("WhatsApp button clipped right ${waBounds.right}", waBounds.right <= 320.5.dp)

        listOf("profile_chip_dues", "profile_chip_attendance", "profile_chip_transport").forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("Chip $tag height ${bounds.height} < 48dp", bounds.height >= 47.5.dp)
            assertTrue("Chip $tag clipped right ${bounds.right}", bounds.right <= 320.5.dp)
        }

        val editBounds = composeRule.onNodeWithTag("profile_edit_student_btn").getUnclippedBoundsInRoot()
        assertTrue("Edit student button height ${editBounds.height} < 48dp", editBounds.height >= 47.5.dp)
        assertTrue("Edit student button clipped right ${editBounds.right}", editBounds.right <= 320.5.dp)
    }
}
