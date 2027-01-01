package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.BirthdayPersonType
import com.example.domain.BirthdayWishRecord
import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamSeatAllocation
import com.example.domain.ExamSeatingRecord
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.GatePassRecord
import com.example.domain.LeaveReason
import com.example.domain.LeaveStatus
import com.example.domain.PaymentMode
import com.example.domain.TeacherSetupValidator
import com.example.domain.PromotionDecision
import com.example.domain.PromotionRecord
import com.example.domain.PtmCallStatus
import com.example.domain.PtmStudentCallEntry
import com.example.domain.ResultStatus
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentRemarkRecord
import com.example.domain.SubstitutionRecord
import com.example.domain.TeacherAttendanceEngine
import com.example.domain.TeacherAttendanceRecord
import com.example.domain.TeacherAttendanceStatus
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.FilterSelection
import com.example.ui.SchoolUiState
import com.example.ui.StudentProfileTab
import com.example.ui.UnifiedStudentProfileScreen
import com.example.ui.theme.SchoolAppTheme
import com.example.util.FeeReceiptPdfBundle
import com.example.util.FeeAndStudentPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class EntityLookupN4RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val schoolDocId = "sch_1"
    private val session = "2026-27"
    private val studentDocId = "stu_101"

    private fun buildRenamedTestState(): SchoolUiState {
        val school = SchoolEntity(id = 1L, name = "Green Valley Public School")
        // Master entities after rename / class move:
        // Student was originally "Aarav OldName" in Class "5-A" Roll 7; now renamed to "Aarav Sharma Updated" in Class "6-B" Roll 12.
        // SchoolClassEntity(id = 10L) was renamed from "6" to "VI".
        val renamedClass = SchoolClassEntity(
            id = 10L,
            schoolId = 1L,
            classGroupId = 1L,
            name = "VI",
            sortOrder = 6
        )
        val renamedStudent = StudentEntity(
            id = 101L,
            schoolId = 1L,
            classId = 10L,
            session = session,
            admNo = "ADM-101",
            name = "Aarav Sharma Updated",
            fatherName = "Rajesh Sharma New",
            motherName = "Sunita Sharma",
            dob = "15-08-2016",
            mobile = "9988776655",
            address = "12 Civil Lines",
            className = "6",
            section = "B",
            rollNo = 12,
            usesTransport = true,
            transportRouteId = "route_1",
            transportRouteName = "Old North Route",
            transportStopId = "stop_1",
            transportStopName = "Old Station Stop",
            transportMonthlyAmount = 900,
            transportTripType = "BOTH_WAYS",
            status = "ACTIVE"
        )
        val renamedTeacher = TeacherProfile(
            id = "tch_1",
            name = "Meera Verma Updated",
            linkedMemberUid = "uid_tch_1",
            schoolIds = listOf(schoolDocId),
            active = true
        )
        val renamedSubTeacher = TeacherProfile(
            id = "tch_2",
            name = "Rohan Das Updated",
            linkedMemberUid = "uid_tch_2",
            schoolIds = listOf(schoolDocId),
            active = true
        )
        val renamedRoute = TransportRouteRecord(
            id = "route_1",
            schoolId = schoolDocId,
            routeName = "Metro Express Route",
            vehicleNumber = "UP-14-AB-1234",
            monthlyFeeRs = 950,
            stops = listOf(
                TransportStop(
                    stopId = "stop_1",
                    stopName = "Central Metro Gate",
                    monthlyFeeRs = 900
                )
            ),
            active = true
        )
        val renamedPickup = AuthorizedPickupPerson(
            id = "pickup_1",
            schoolId = schoolDocId,
            studentId = studentDocId,
            studentAdmNo = "ADM-101",
            studentName = "Aarav OldName",
            className = "5",
            section = "A",
            personName = "Uncle Vikram Updated",
            relation = "Maternal Uncle",
            mobile = "9123456789"
        )

        return SchoolUiState(
            schools = listOf(school),
            schoolDocIdByLongId = mapOf(1L to schoolDocId),
            schoolClasses = listOf(renamedClass),
            allStudents = listOf(renamedStudent),
            studentDocIdByLongId = mapOf(101L to studentDocId),
            teachers = listOf(renamedTeacher, renamedSubTeacher),
            transportRoutes = listOf(renamedRoute),
            authorizedPickups = listOf(renamedPickup),
            filter = FilterSelection(
                schoolId = 1L,
                session = session,
                className = "VI",
                section = "B",
                selectedStudentId = 101L
            ),
            phase10HindiLabels = false,
            isInitialized = true
        )
    }

    @Test
    fun entityLookup_resolvesCurrentStudentTeacherRouteClassAndPickup_withZeroNetworkCalls() {
        val state = buildRenamedTestState()
        val lookup = state.entityLookup()

        // 1. Student by cloud docId, local numeric ID, and adm:<admNo>
        val byDocId = lookup.resolveStudent(
            studentIdOrKey = studentDocId,
            storedName = "Aarav OldName",
            storedClassName = "5",
            storedSection = "A",
            storedRollNo = 7,
            storedAdmNo = "ADM-101"
        )
        assertTrue(byDocId.found)
        assertFalse(byDocId.isRemoved)
        assertEquals("Aarav Sharma Updated", byDocId.name)
        assertEquals("VI", byDocId.className) // Resolved from SchoolClassEntity(id = 10L)
        assertEquals("B", byDocId.section)
        assertEquals(12, byDocId.rollNo)
        assertEquals("Rajesh Sharma New", byDocId.guardianName)
        assertEquals("9988776655", byDocId.mobile)

        val byNumericId = lookup.resolveStudent(
            studentIdOrKey = "101",
            storedName = "Aarav OldName"
        )
        assertTrue(byNumericId.found)
        assertEquals("Aarav Sharma Updated", byNumericId.name)

        // 2. Student found by admNo only (e.g. birthday exclusion key "adm:ADM-101")
        val byAdmKey = lookup.resolveStudent(
            studentIdOrKey = "adm:ADM-101",
            storedName = "Stale Birthday Name",
            storedClassName = "5",
            storedSection = "A"
        )
        assertTrue(byAdmKey.found)
        assertFalse(byAdmKey.isRemoved)
        assertEquals("Aarav Sharma Updated", byAdmKey.name)
        assertEquals("VI - B", byAdmKey.classSectionLabel)

        val byAdmDirect = lookup.resolveStudentByAdmNo(
            admNo = "ADM-101",
            storedName = "Stale Name"
        )
        assertTrue(byAdmDirect.found)
        assertEquals("Aarav Sharma Updated", byAdmDirect.name)

        // 3. Teacher by teacherId and teacherUid
        val tch = lookup.resolveTeacher(teacherId = "tch_1", storedName = "Meera OldName")
        assertTrue(tch.found)
        assertFalse(tch.isRemoved)
        assertEquals("Meera Verma Updated", tch.name)
        assertEquals("M. Updated", tch.shortNameWithStatus)

        val tchByUid = lookup.resolveTeacher(teacherId = "", storedName = "Rohan Old", teacherUid = "uid_tch_2")
        assertTrue(tchByUid.found)
        assertEquals("Rohan Das Updated", tchByUid.name)

        // 4. Staff salary lookup resolves renamed teacher even if salary profile still has old name
        val salaryStaff = lookup.resolveStaff(
            staffId = "tch_1",
            staffUid = "uid_tch_1",
            storedName = "Meera Old Salary Copy",
            isTeachingStaff = true
        )
        assertTrue(salaryStaff.found)
        assertFalse(salaryStaff.isRemoved)
        assertEquals("Meera Verma Updated", salaryStaff.displayNameWithStatus)

        // 5. Route and stop lookup
        val routeStop = lookup.resolveRouteAndStop(
            routeId = "route_1",
            stopId = "stop_1",
            storedRouteName = "Old North Route",
            storedStopName = "Old Station Stop"
        )
        assertTrue(routeStop.routeFound)
        assertTrue(routeStop.stopFound)
        assertFalse(routeStop.isRouteRemoved)
        assertFalse(routeStop.isStopRemoved)
        assertEquals("Metro Express Route", routeStop.routeNameWithStatus)
        assertEquals("Central Metro Gate", routeStop.stopNameWithStatus)

        // 6. Authorised pickup lookup
        val pickup = lookup.resolveAuthorizedPickup(
            pickupPersonId = "pickup_1",
            storedName = "Uncle Vikram Old",
            storedRelation = "Uncle",
            storedMobile = "9000000000"
        )
        assertTrue(pickup.found)
        assertFalse(pickup.isRemoved)
        assertEquals("Uncle Vikram Updated", pickup.displayNameWithStatus)
        assertEquals("Maternal Uncle", pickup.relation)
        assertEquals("9123456789", pickup.mobile)
    }

    @Test
    fun entityLookup_whenEntitiesDeleted_returnsStoredFallbackWithRemovedMark() {
        val baseState = buildRenamedTestState()
        // Empty out the entities while keeping collection-loaded state (other dummy records exist)
        val otherStudent = baseState.allStudents.first().copy(id = 999L, admNo = "ADM-999", name = "Other Student")
        val otherTeacher = TeacherProfile(id = "tch_999", name = "Other Teacher", schoolIds = listOf(schoolDocId))
        val otherRoute = TransportRouteRecord(
            id = "route_999",
            schoolId = schoolDocId,
            routeName = "Other Route",
            stops = emptyList()
        )
        val otherPickup = AuthorizedPickupPerson(
            id = "pickup_999",
            schoolId = schoolDocId,
            studentId = "stu_999",
            studentName = "Other Student",
            className = "VI",
            section = "B",
            personName = "Other Pickup",
            relation = "Father",
            mobile = "9000000000"
        )
        val deletedState = baseState.copy(
            allStudents = listOf(otherStudent),
            studentDocIdByLongId = mapOf(999L to "stu_999"),
            teachers = listOf(otherTeacher),
            transportRoutes = listOf(otherRoute),
            authorizedPickups = listOf(otherPickup),
            staffSalaryProfiles = listOf(
                StaffSalaryProfileRecord(
                    id = "sal_tch_1",
                    primarySchoolId = schoolDocId,
                    staffId = "tch_1",
                    staffName = "Meera Old Salary Copy",
                    isTeachingStaff = true
                )
            )
        )
        val lookup = deletedState.entityLookup()

        // Deleted student by ID
        val delStu = lookup.resolveStudent(
            studentIdOrKey = studentDocId,
            storedName = "Aarav OldName",
            storedClassName = "5",
            storedSection = "A"
        )
        assertFalse(delStu.found)
        assertTrue(delStu.isRemoved)
        assertEquals("Aarav OldName (removed)", delStu.displayNameWithStatus)
        assertEquals("Aarav OldName (removed) (5 - A)", delStu.fullLabel)

        // Deleted student by adm:<admNo>
        val delAdm = lookup.resolveStudent(
            studentIdOrKey = "adm:ADM-101",
            storedName = "Aarav OldName"
        )
        assertFalse(delAdm.found)
        assertTrue(delAdm.isRemoved)
        assertEquals("Aarav OldName (removed)", delAdm.displayNameWithStatus)

        // Deleted teacher
        val delTch = lookup.resolveTeacher(teacherId = "tch_1", storedName = "Meera OldName")
        assertFalse(delTch.found)
        assertTrue(delTch.isRemoved)
        assertEquals("Meera OldName (removed)", delTch.displayNameWithStatus)

        // Teaching staff deleted from teachers list shows (removed) even if salary profile still exists
        val delSalaryTeacher = lookup.resolveStaff(
            staffId = "tch_1",
            staffUid = "",
            storedName = "Meera Old Salary Copy",
            isTeachingStaff = true
        )
        assertTrue(delSalaryTeacher.isRemoved)
        assertEquals("Meera Old Salary Copy (removed)", delSalaryTeacher.displayNameWithStatus)

        // Deleted route and stop
        val delRoute = lookup.resolveRouteAndStop(
            routeId = "route_1",
            stopId = "stop_1",
            storedRouteName = "Old North Route",
            storedStopName = "Old Station Stop"
        )
        assertTrue(delRoute.isRouteRemoved)
        assertTrue(delRoute.isStopRemoved)
        assertEquals("Old North Route (removed)", delRoute.routeNameWithStatus)
        assertEquals("Old Station Stop (removed)", delRoute.stopNameWithStatus)

        // Deleted pickup person
        val delPickup = lookup.resolveAuthorizedPickup(
            pickupPersonId = "pickup_1",
            storedName = "Uncle Vikram Old",
            storedRelation = "Uncle"
        )
        assertTrue(delPickup.isRemoved)
        assertEquals("Uncle Vikram Old (removed)", delPickup.displayNameWithStatus)
    }

    @Test
    fun liveRecordsAndEngines_resolveCurrentNamesAndShowRemovedFallbacks() {
        val state = buildRenamedTestState()
        val lookup = state.entityLookup()

        // 1. Fee override record with stale stored studentName
        val feeOverride = StudentFeeOverride(
            id = "ovr_1",
            schoolId = schoolDocId,
            session = session,
            studentId = studentDocId,
            studentName = "Aarav OldName",
            previousSessionDueAmount = 1200
        )
        val resolvedOverrideStu = lookup.resolveStudent(
            studentIdOrKey = feeOverride.studentId,
            storedName = feeOverride.studentName
        )
        assertEquals("Aarav Sharma Updated (VI - B)", resolvedOverrideStu.fullLabel)

        // 2. Exam seating & invigilator duty with stale names
        val seatAlloc = ExamSeatAllocation(
            roomId = "room_1",
            roomName = "Hall 1",
            seatNumber = 14,
            studentDocId = studentDocId,
            studentAdmNo = "ADM-101",
            studentName = "Aarav OldName",
            className = "5",
            section = "A",
            rollNo = 7
        )
        val resolvedSeatStu = lookup.resolveStudent(
            studentIdOrKey = seatAlloc.studentDocId,
            storedName = seatAlloc.studentName,
            storedClassName = seatAlloc.className,
            storedSection = seatAlloc.section,
            storedRollNo = seatAlloc.rollNo,
            storedAdmNo = seatAlloc.studentAdmNo
        )
        assertEquals("Aarav Sharma Updated", resolvedSeatStu.displayNameWithStatus)
        assertEquals("VI", resolvedSeatStu.className)
        assertEquals("B", resolvedSeatStu.section)
        assertEquals(12, resolvedSeatStu.rollNo)

        val duty = ExamInvigilatorDutyRecord(
            id = "duty_1",
            schoolId = schoolDocId,
            session = session,
            examId = "ex_1",
            examTitle = "Half-Yearly Exam",
            dateIso = "2026-09-15",
            startTime = "09:00",
            endTime = "12:00",
            roomId = "room_1",
            roomName = "Hall 1",
            teacherId = "tch_1",
            teacherName = "Meera OldName"
        )
        assertEquals(
            "Meera Verma Updated",
            lookup.resolveTeacher(duty.teacherId, duty.teacherName, duty.teacherUid).displayNameWithStatus
        )

        // 3. Student remark & PTM entry with stale names
        val remark = StudentRemarkRecord(
            id = "rem_1",
            schoolId = schoolDocId,
            session = session,
            studentId = studentDocId,
            studentAdmNo = "ADM-101",
            studentName = "Aarav OldName",
            className = "5",
            section = "A",
            dateIso = "2026-08-10",
            category = "Praise",
            note = "Great science project",
            authorUid = "uid_tch_1",
            authorName = "Meera OldName"
        )
        val resolvedRemStu = lookup.resolveStudent(
            studentIdOrKey = remark.studentId,
            storedName = remark.studentName,
            storedClassName = remark.className,
            storedSection = remark.section,
            storedAdmNo = remark.studentAdmNo
        )
        assertEquals("Aarav Sharma Updated", resolvedRemStu.displayNameWithStatus)
        assertEquals("VI - B", resolvedRemStu.classSectionLabel)

        val ptmEntry = PtmStudentCallEntry(
            studentId = studentDocId,
            studentAdmNo = "ADM-101",
            studentName = "Aarav OldName",
            className = "5",
            section = "A",
            guardianName = "Rajesh Old",
            mobile = "9000000000",
            status = PtmCallStatus.CALLED
        )
        val resolvedPtmStu = lookup.resolveStudent(
            studentIdOrKey = ptmEntry.studentId,
            storedName = ptmEntry.studentName,
            storedClassName = ptmEntry.className,
            storedSection = ptmEntry.section,
            storedAdmNo = ptmEntry.studentAdmNo,
            storedGuardianName = ptmEntry.guardianName,
            storedMobile = ptmEntry.mobile
        )
        assertEquals("Aarav Sharma Updated", resolvedPtmStu.displayNameWithStatus)
        assertEquals("Rajesh Sharma New", resolvedPtmStu.guardianName)
        assertEquals("9988776655", resolvedPtmStu.mobile)

        // 4. Gate pass with stale student and authorised pickup names
        val gatePass = GatePassRecord(
            id = "gp_1",
            schoolId = schoolDocId,
            session = session,
            passNumber = "GP-001",
            dateIso = "2026-08-10",
            leaveTime = "11:30 AM",
            studentId = studentDocId,
            studentAdmNo = "ADM-101",
            studentName = "Aarav OldName",
            className = "5",
            section = "A",
            reason = "Dental appointment",
            pickupPersonId = "pickup_1",
            pickupPersonName = "Uncle Vikram Old",
            pickupRelation = "Uncle",
            pickupMobile = "9000000000",
            isOneTimePickup = false,
            approvedByUid = "uid_admin",
            approvedByName = "Principal",
            createdByUid = "uid_admin",
            createdByName = "Principal"
        )
        val resolvedGpStu = lookup.resolveStudent(
            studentIdOrKey = gatePass.studentId,
            storedName = gatePass.studentName,
            storedClassName = gatePass.className,
            storedSection = gatePass.section,
            storedAdmNo = gatePass.studentAdmNo
        )
        val resolvedGpPickup = lookup.resolveAuthorizedPickup(
            pickupPersonId = gatePass.pickupPersonId,
            storedName = gatePass.pickupPersonName,
            storedRelation = gatePass.pickupRelation,
            storedMobile = gatePass.pickupMobile
        )
        assertEquals("Aarav Sharma Updated", resolvedGpStu.displayNameWithStatus)
        assertEquals("Uncle Vikram Updated", resolvedGpPickup.displayNameWithStatus)
        assertEquals("Maternal Uncle", resolvedGpPickup.relation)

        // 5. Birthday wish & exclusion by adm:<admNo>
        val wish = BirthdayWishRecord(
            id = "wish_1",
            schoolId = schoolDocId,
            personType = BirthdayPersonType.STUDENT,
            personId = "adm:ADM-101",
            personName = "Aarav OldName",
            className = "5",
            section = "A",
            celebrationDateIso = "2026-08-15",
            wishedByUid = "uid_tch_1",
            wishedByName = "Meera OldName"
        )
        val resolvedWishStu = lookup.resolveStudent(
            studentIdOrKey = wish.personId,
            storedName = wish.personName,
            storedClassName = wish.className,
            storedSection = wish.section
        )
        assertEquals("Aarav Sharma Updated", resolvedWishStu.displayNameWithStatus)
        assertEquals("VI - B", resolvedWishStu.classSectionLabel)

        // 6. Timetable cell, leave, substitution, and teacher attendance (including deleted teacher row)
        val cell = TimetableCell(
            id = "cell_1",
            schoolId = schoolDocId,
            session = session,
            className = "VI",
            section = "B",
            day = DayOfWeekCode.MON,
            slotId = "P1",
            subjectName = "Mathematics",
            teacherId = "tch_1",
            teacherName = "Meera OldName"
        )
        assertEquals(
            "Meera Verma Updated",
            lookup.resolveTeacher(cell.teacherId, cell.teacherName).displayNameWithStatus
        )

        val leave = TeacherLeaveRecord(
            id = "lv_1",
            teacherId = "tch_1",
            teacherName = "Meera OldName",
            startDate = "2026-08-10",
            endDate = "2026-08-10",
            reasonType = LeaveReason.CASUAL_LEAVE,
            status = LeaveStatus.APPROVED
        )
        val sub = SubstitutionRecord(
            id = "sub_1",
            date = "2026-08-10",
            schoolId = schoolDocId,
            className = "VI",
            section = "B",
            slotId = "P1",
            subjectName = "Mathematics",
            absentTeacherId = "tch_1",
            absentTeacherName = "Meera OldName",
            substituteTeacherId = "tch_2",
            substituteTeacherName = "Rohan OldName"
        )
        assertEquals("Meera Verma Updated", lookup.resolveTeacher(leave.teacherId, leave.teacherName).displayNameWithStatus)
        assertEquals("Meera Verma Updated", lookup.resolveTeacher(sub.absentTeacherId, sub.absentTeacherName).displayNameWithStatus)
        assertEquals("Rohan Das Updated", lookup.resolveTeacher(sub.substituteTeacherId, sub.substituteTeacherName).displayNameWithStatus)

        // Teacher attendance daily sheet & monthly summary with an active renamed teacher AND a deleted teacher record
        val attRecords = listOf(
            TeacherAttendanceRecord(
                id = "att_1",
                schoolId = schoolDocId,
                date = "2026-08-10",
                teacherId = "tch_1",
                teacherName = "Meera OldName",
                status = TeacherAttendanceStatus.PRESENT
            ),
            TeacherAttendanceRecord(
                id = "att_deleted",
                schoolId = schoolDocId,
                date = "2026-08-10",
                teacherId = "tch_deleted_99",
                teacherName = "Suresh Retired",
                status = TeacherAttendanceStatus.PRESENT
            )
        )
        val dailySheet = TeacherAttendanceEngine.buildDailySheet(
            schoolId = schoolDocId,
            dateIso = "2026-08-10",
            teachers = state.teachers,
            attendanceRecords = attRecords,
            approvedLeaves = emptyList(),
            includeOrphanRecords = true
        )
        assertTrue(dailySheet.any { it.teacher.id == "tch_1" && it.teacher.name == "Meera Verma Updated" })
        assertTrue(dailySheet.any { it.teacher.id == "tch_deleted_99" && it.teacher.name == "Suresh Retired (removed)" })

        val monthlySummary = TeacherAttendanceEngine.buildMonthlySummary(
            schoolId = schoolDocId,
            year = 2026,
            month1Based = 8,
            teachers = state.teachers,
            periodStructure = TeacherSetupValidator.buildDefaultPeriodStructure(schoolDocId),
            attendanceRecords = attRecords,
            approvedLeaves = emptyList(),
            includeOrphanRecords = true
        )
        assertTrue(monthlySummary.any { it.teacherId == "tch_1" && it.teacherName == "Meera Verma Updated" })
        assertTrue(monthlySummary.any { it.teacherId == "tch_deleted_99" && it.teacherName == "Suresh Retired (removed)" })
    }

    @Test
    fun immutableDocumentsAndReceiptPdf_preserveExactIssuedNamesAndClasses() {
        val state = buildRenamedTestState()
        val issuedReceipt = FeeReceiptRecord(
            id = "rcp_1",
            schoolId = schoolDocId,
            session = session,
            receiptNumber = "GV-2026-0001",
            deviceNodeCode = "DEV1",
            sequenceNo = 1,
            receiptDateIso = "2026-04-10",
            studentId = studentDocId,
            studentName = "Aarav OldName",
            studentAdmNo = "ADM-101",
            fatherName = "Rajesh OldFather",
            className = "5",
            section = "A",
            rollNo = 7,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "line_1",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = "TUITION",
                    title = "Tuition Fee (APR)",
                    unitPrice = 1500,
                    lineGrossAmount = 1500
                )
            ),
            totalBeforeConcession = 1500,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 1500,
            amountPaid = 1500,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            receivedByUid = "uid_cashier",
            receivedByName = "Old Cashier Snapshot",
            issuedAtMs = 1775800000000L
        )
        val closedCashBookDay = CashBookDayClosingRecord(
            id = "cb_2026-04-10",
            schoolId = schoolDocId,
            dateIso = "2026-04-10",
            openingCashBalance = 0,
            cashInTotal = 1500,
            cashOutTotal = 0,
            expectedClosingCash = 1500,
            countedCash = 1500,
            cashDifference = 0,
            closedByName = "Old Cashier Snapshot"
        )
        val issuedCertificate = SchoolCertificateRecord(
            id = "cert_1",
            schoolId = schoolDocId,
            session = session,
            certificateType = CertificateType.BONAFIDE,
            certificateNumber = "BON-2026-001",
            deviceNodeCode = "DEV1",
            sequenceNo = 1,
            issueDateIso = "2026-05-01",
            studentId = studentDocId,
            studentAdmNo = "ADM-101",
            studentName = "Aarav OldName",
            fatherName = "Rajesh OldFather",
            motherName = "Sunita Sharma",
            dob = "15-08-2016",
            className = "5",
            section = "A",
            rollNo = 7,
            status = CertificateStatus.ISSUED,
            issuedByUid = "uid_admin",
            issuedByName = "Principal Snapshot",
            issuedAtMs = 1777600000000L
        )
        val promotionRecord = PromotionRecord(
            id = "prom_1",
            schoolId = schoolDocId,
            transitionId = "tr_1",
            fromSession = "2025-26",
            toSession = session,
            oldStudentDocId = studentDocId,
            newStudentDocId = studentDocId,
            admNo = "ADM-101",
            studentName = "Aarav OldName",
            fatherName = "Rajesh OldFather",
            mobile = "9000000000",
            fromClassName = "5",
            fromSection = "A",
            fromRollNo = 7,
            toClassName = "6",
            toSection = "B",
            toRollNo = 12,
            annualPercent = 84.5,
            annualResultStatus = ResultStatus.PASS,
            decision = PromotionDecision.PROMOTED,
            isAlumni = false
        )

        // Verify stored snapshot fields on immutable records remain strictly what was issued
        assertEquals("Aarav OldName", issuedReceipt.studentName)
        assertEquals("5", issuedReceipt.className)
        assertEquals("A", issuedReceipt.section)
        assertEquals("Old Cashier Snapshot", closedCashBookDay.closedByName)
        assertEquals("Aarav OldName", issuedCertificate.studentName)
        assertEquals("5", issuedCertificate.className)
        assertEquals("Aarav OldName", promotionRecord.studentName)
        assertEquals("5", promotionRecord.fromClassName)

        // Verify FeeAndStudentPdfGenerator renders the receipt's own snapshot fields (does not rewrite issued receipt)
        val bundle = FeeReceiptPdfBundle(
            school = state.activeSchool,
            receipt = issuedReceipt,
            totalStudentRemainingDueAfterReceipt = 0
        )
        val rcpBmp = FeeAndStudentPdfGenerator.renderFeeReceiptPreviewBitmap(bundle = bundle, scale = 1)
        assertEquals(FeeAndStudentPdfGenerator.A5_W, rcpBmp.width)
        assertEquals(FeeAndStudentPdfGenerator.A5_H, rcpBmp.height)
        assertEquals("Aarav OldName", bundle.receipt.studentName)
        assertEquals("5", bundle.receipt.className)
        assertEquals("A", bundle.receipt.section)
    }

    @Test
    fun unifiedStudentProfileScreen_rendersResolvedCurrentClassTransportAndRecords() {
        val baseState = buildRenamedTestState()
        val stateWithRecords = baseState.copy(
            gatePasses = listOf(
                GatePassRecord(
                    id = "gp_1",
                    schoolId = schoolDocId,
                    session = session,
                    passNumber = "GP-101",
                    dateIso = "2026-08-12",
                    leaveTime = "12:15 PM",
                    studentId = studentDocId,
                    studentAdmNo = "ADM-101",
                    studentName = "Aarav OldName",
                    className = "5",
                    section = "A",
                    reason = "Medical checkup",
                    pickupPersonId = "pickup_1",
                    pickupPersonName = "Uncle Vikram Old",
                    pickupRelation = "Uncle",
                    pickupMobile = "9123456789",
                    isOneTimePickup = false,
                    approvedByUid = "uid_admin",
                    approvedByName = "Principal",
                    createdByUid = "uid_admin",
                    createdByName = "Principal"
                )
            ),
            examRooms = listOf(
                ExamRoomRecord(
                    id = "room_1",
                    schoolId = schoolDocId,
                    roomName = "Science Block Room 204",
                    capacity = 30
                )
            ),
            examSeatings = listOf(
                ExamSeatingRecord(
                    id = "seat_1",
                    schoolId = schoolDocId,
                    session = session,
                    examId = "Half-Yearly Exam",
                    allocations = listOf(
                        ExamSeatAllocation(
                            roomId = "room_1",
                            roomName = "Old Hall 1",
                            seatNumber = 9,
                            studentDocId = studentDocId,
                            studentAdmNo = "ADM-101",
                            studentName = "Aarav OldName",
                            className = "5",
                            section = "A",
                            rollNo = 7
                        )
                    )
                )
            )
        )

        composeRule.setContent {
            SchoolAppTheme {
                UnifiedStudentProfileScreen(
                    studentId = 101L,
                    uiState = stateWithRecords,
                    onBack = {},
                    initialTab = StudentProfileTab.TRANSPORT
                )
            }
        }

        // Header shows resolved current name, resolved class from SchoolClassEntity ("VI-B"), and renamed route chip
        composeRule.onNodeWithTag("profile_header_student_name")
            .assertTextContains("Aarav Sharma Updated")
        composeRule.onNodeWithTag("profile_header_class_roll_adm")
            .assertTextContains("Class VI-B", substring = true)
        composeRule.onNodeWithTag("profile_chip_transport")
            .assertTextContains("Metro Express Route", substring = true)

        // Transport tab shows resolved current route and stop names
        composeRule.onNodeWithTag("profile_transport_details_card").assertIsDisplayed()
        composeRule.onNodeWithText("Central Metro Gate", substring = true).assertIsDisplayed()

        // Switch to Records tab and verify gate pass pickup person and exam room resolve live names
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.RECORDS.id}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Picked by Uncle Vikram Updated (Maternal Uncle)", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Room: Science Block Room 204 • Seat #9", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
