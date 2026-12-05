package com.example

import com.example.data.StudentEntity
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryStatus
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DayOfWeekCode
import com.example.domain.EnquirySettingsConfig
import com.example.domain.ExamCategoryType
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEngine
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeCellState
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeStructureConfig
import com.example.domain.LeaveStatus
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.SeatingAllocationMode
import com.example.domain.StockEngine
import com.example.domain.StockLedgerKind
import com.example.domain.StockTransactionRecord
import com.example.domain.StockTransactionType
import com.example.domain.StudentRegisterStatus
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TodayHomeEngine
import com.example.domain.TodayHomePermissions
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportStudentAttentionFlag
import com.example.domain.TransportTripType
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocExpiryStatus
import com.example.domain.VehicleDocumentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM Unit Tests for Exams, Stock, and Transport:
 * 1. Three access modules (exams, stock, transport) & missing key = NONE.
 * 2. Exam schedule clash validation, duplicate subject check, and session date bounds.
 * 3. Rooms & seating allocation (By Roll Number vs Mixed by Class, overflow, manual move).
 * 4. Invigilator duty assignment avoiding approved leaves & off-days, balancing load,
 *    and preserving manually pinned duties.
 * 5. Admit card optional fee-dues withholding threshold + Admin override.
 * 6. Unified Stock: opening stock, purchase stock-in, automatic stock-out on fee receipt,
 *    automatic stock return on cancelled receipt, manual adjustment validation, low-stock, below-zero warning.
 * 7. Transport routes: student assignment preserving existing transport amounts,
 *    route/stop fee fallback, seats used & over-capacity, expected monthly income.
 */
class ExamsStockTransportDomainAndAccessTest {

    private fun makeMember(
        uid: String = "u1",
        role: OrgRole = OrgRole.OFFICE_OPERATOR,
        allSchools: Boolean = false,
        schoolIds: List<String> = listOf("sch_1"),
        permissions: MemberPermissions = MemberPermissions()
    ): MemberAccessProfile = MemberAccessProfile(
        uid = uid,
        role = role,
        status = MemberStatus.ACTIVE,
        allSchools = allSchools,
        allowedSchoolIds = schoolIds,
        permissions = permissions
    )

    private fun makeStudent(
        id: Long,
        name: String,
        className: String = "5th",
        section: String = "A",
        rollNo: Int = id.toInt(),
        status: String = StudentRegisterStatus.ACTIVE.code,
        usesTransport: Boolean = false,
        transportRouteId: String = "",
        transportStopName: String = "",
        transportRouteName: String = "",
        transportMonthlyAmount: Int = 0,
        transportStartMonth: String = ""
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        classId = 5L,
        session = "2026-2027",
        admNo = "ADM-%03d".format(id),
        name = name,
        fatherName = "Father $name",
        motherName = "Mother $name",
        dob = "2016-05-10",
        className = className,
        section = section,
        rollNo = rollNo,
        mobile = "98765432%02d".format(id.toInt() % 100),
        address = "123 Station Road, Demo Nagar",
        status = status,
        usesTransport = usesTransport,
        transportRouteId = transportRouteId,
        transportStopName = transportStopName,
        transportRouteName = transportRouteName,
        transportMonthlyAmount = transportMonthlyAmount,
        transportStartMonth = transportStartMonth
    )

    private fun makeOptionalSaleReceipt(
        id: String,
        itemId: String,
        itemName: String,
        qty: Int,
        unitPrice: Int,
        status: FeeReceiptStatus = FeeReceiptStatus.ISSUED,
        dateIso: String = "2026-04-18",
        cancelReason: String = ""
    ): FeeReceiptRecord {
        val gross = qty * unitPrice
        return FeeReceiptRecord(
            id = id,
            schoolId = "sch_1",
            session = "2026-2027",
            receiptNumber = "RCP-2627-A1B-$id",
            deviceNodeCode = "A1B",
            sequenceNo = 1,
            receiptDateIso = dateIso,
            studentId = "stu_1",
            studentName = "Aarav Kumar",
            studentAdmNo = "ADM-001",
            fatherName = "Rajesh Kumar",
            className = "5th",
            section = "A",
            rollNo = 1,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "ln_$id",
                    lineType = FeeLineItemType.OPTIONAL_ITEM,
                    monthCode = "APR",
                    headKey = "OPTIONAL_$itemId",
                    title = itemName,
                    quantity = qty,
                    unitPrice = unitPrice,
                    lineGrossAmount = gross,
                    netPayableOnLine = gross,
                    paidAllocated = gross,
                    balanceDueAfterLine = 0,
                    catalogueItemId = itemId
                )
            ),
            totalBeforeConcession = gross,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 0,
            netPayableAmount = gross,
            amountPaid = gross,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            status = status,
            cancelReason = cancelReason,
            receivedByUid = "u_clerk",
            receivedByName = "Fee Clerk",
            issuedAtMs = 1713420000000L,
            cancelledAtMs = if (status == FeeReceiptStatus.CANCELLED) 1713425000000L else 0L
        )
    }

    // =========================================================================
    // 1. CAMPUS OPS ACCESS MODULES (EXAMS, STOCK, TRANSPORT) & MISSING KEY = NONE
    // =========================================================================

    @Test
    fun campusOpsAccessModulesDefaultToNoAccessWhenMissingAndEnforceRoleAndSchoolScope() {
        val legacyPermissionsMap = mapOf(
            "students" to "edit",
            "marks" to "edit",
            "coScholastic" to "edit",
            "reports" to "edit",
            "timetable" to "edit",
            "teachers" to "view",
            "settings" to "none",
            "members" to "none",
            "attendance" to "edit",
            "fees" to "edit",
            "studentRegister" to "edit",
            "certificates" to "edit",
            "cashBook" to "edit",
            "enquiry" to "edit"
        )
        val parsed = MemberPermissions.fromMap(legacyPermissionsMap)
        assertEquals(23, AppModule.entries.size)
        assertEquals(23, parsed.toFirestoreMap().size)
        assertEquals(AccessLevel.NONE, parsed.exams)
        assertEquals(AccessLevel.NONE, parsed.stock)
        assertEquals(AccessLevel.NONE, parsed.transport)

        val legacyStaff = makeMember(uid = "u_legacy", role = OrgRole.OFFICE_OPERATOR, permissions = parsed)
        assertFalse(CampusOpsAccessEvaluator.canViewExams(legacyStaff, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canEditExams(legacyStaff, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canViewStock(legacyStaff, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canEditStock(legacyStaff, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canViewTransport(legacyStaff, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canEditTransport(legacyStaff, "sch_1"))

        val officePreset = MemberPermissions.presetFor(OrgRole.OFFICE_OPERATOR)
        assertEquals(AccessLevel.EDIT, officePreset.exams)
        assertEquals(AccessLevel.EDIT, officePreset.stock)
        assertEquals(AccessLevel.EDIT, officePreset.transport)

        val teacherPreset = MemberPermissions.presetFor(OrgRole.TEACHER)
        assertEquals(AccessLevel.NONE, teacherPreset.exams)
        assertEquals(AccessLevel.NONE, teacherPreset.stock)
        assertEquals(AccessLevel.NONE, teacherPreset.transport)

        val owner = makeMember(uid = "u_owner", role = OrgRole.OWNER, allSchools = true)
        val legacyAdmin = makeMember(uid = "u_admin", role = OrgRole.fromRaw("ADMIN"), allSchools = true, permissions = MemberPermissions())
        assertTrue(CampusOpsAccessEvaluator.canEditExams(owner, "sch_42"))
        assertTrue(CampusOpsAccessEvaluator.canEditStock(owner, "sch_42"))
        assertTrue(CampusOpsAccessEvaluator.canEditTransport(owner, "sch_42"))
        assertFalse(CampusOpsAccessEvaluator.canEditExams(legacyAdmin, "sch_42"))
        assertFalse(CampusOpsAccessEvaluator.canEditStock(legacyAdmin, "sch_42"))
        assertFalse(CampusOpsAccessEvaluator.canEditTransport(legacyAdmin, "sch_42"))

        val scopedMember = makeMember(
            uid = "u_scoped",
            role = OrgRole.OTHER,
            schoolIds = listOf("sch_1"),
            permissions = MemberPermissions().copy(
                exams = AccessLevel.VIEW,
                stock = AccessLevel.EDIT,
                transport = AccessLevel.VIEW
            )
        )
        assertTrue(CampusOpsAccessEvaluator.canViewExams(scopedMember, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canEditExams(scopedMember, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canViewExams(scopedMember, "sch_2"))
        assertTrue(CampusOpsAccessEvaluator.canEditStock(scopedMember, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canEditStock(scopedMember, "sch_2"))
        assertTrue(CampusOpsAccessEvaluator.canViewTransport(scopedMember, "sch_1"))
        assertFalse(CampusOpsAccessEvaluator.canEditTransport(scopedMember, "sch_1"))
    }

    // =========================================================================
    // 2. EXAM SCHEDULE CLASH VALIDATION & SESSION DATE BOUNDS
    // =========================================================================

    @Test
    fun examScheduleValidatesSessionBoundsTimeClashesAndDuplicateSubjects() {
        val session = "2026-2027"
        assertEquals("2026-04-01" to "2027-03-31", ExamScheduleEngine.sessionDateBounds(session))
        assertTrue(ExamScheduleEngine.isDateWithinSession("2026-09-15", session))
        assertTrue(ExamScheduleEngine.isDateWithinSession("2027-03-20", session))
        assertFalse(ExamScheduleEngine.isDateWithinSession("2026-03-31", session))
        assertFalse(ExamScheduleEngine.isDateWithinSession("2027-04-01", session))

        val math = ExamScheduleEntry(
            entryId = "e1",
            className = "5th",
            subjectName = "Maths",
            dateIso = "2026-09-15",
            startTime = "09:00",
            endTime = "12:00"
        )
        assertNull(ExamScheduleEngine.validateEntry(math, session, emptyList()))

        val outsideSession = math.copy(entryId = "e_out", subjectName = "Hindi", dateIso = "2027-05-10")
        assertNotNull(ExamScheduleEngine.validateEntry(outsideSession, session, listOf(math)))

        val invalidTime = math.copy(entryId = "e_badtime", subjectName = "Hindi", startTime = "12:00", endTime = "11:00")
        assertNotNull(ExamScheduleEngine.validateEntry(invalidTime, session, listOf(math)))

        val overlappingPaper = ExamScheduleEntry(
            entryId = "e2",
            className = "5th",
            subjectName = "Science",
            dateIso = "2026-09-15",
            startTime = "11:00",
            endTime = "13:30"
        )
        val clashErr = ExamScheduleEngine.validateEntry(overlappingPaper, session, listOf(math))
        assertNotNull(clashErr)
        assertTrue(clashErr!!.contains("Time clash", ignoreCase = true))

        val afternoonPaper = ExamScheduleEntry(
            entryId = "e3",
            className = "5th",
            subjectName = "Drawing",
            dateIso = "2026-09-15",
            startTime = "12:00",
            endTime = "14:00"
        )
        assertNull(ExamScheduleEngine.validateEntry(afternoonPaper, session, listOf(math)))

        val otherClassPaper = ExamScheduleEntry(
            entryId = "e4",
            className = "6th",
            subjectName = "Maths",
            dateIso = "2026-09-15",
            startTime = "09:00",
            endTime = "12:00"
        )
        assertNull(ExamScheduleEngine.validateEntry(otherClassPaper, session, listOf(math)))

        val dupSubject = ExamScheduleEntry(
            entryId = "e5",
            className = "5th",
            subjectName = "Maths",
            dateIso = "2026-09-18",
            startTime = "09:00",
            endTime = "12:00"
        )
        assertNotNull(ExamScheduleEngine.validateEntry(dupSubject, session, listOf(math)))
    }

    // =========================================================================
    // 3. SEATING ALLOCATION (BY ROLL VS MIXED BY CLASS + MANUAL MOVE)
    // =========================================================================

    @Test
    fun seatingAllocationSupportsRollOrderMixedByClassOverflowAndManualMove() {
        val students = listOf(
            "s1" to makeStudent(1, "Aarav", className = "5th", rollNo = 1),
            "s2" to makeStudent(2, "Diya", className = "5th", rollNo = 2),
            "s3" to makeStudent(3, "Kabir", className = "5th", rollNo = 3),
            "s4" to makeStudent(4, "Meera", className = "6th", rollNo = 1),
            "s5" to makeStudent(5, "Rohan", className = "6th", rollNo = 2),
            "s6" to makeStudent(6, "LeftKid", className = "6th", rollNo = 3, status = StudentRegisterStatus.LEFT.code)
        )
        val rooms = listOf(
            ExamRoomRecord(id = "r1", schoolId = "sch_1", roomName = "Room 101", capacity = 2),
            ExamRoomRecord(id = "r2", schoolId = "sch_1", roomName = "Room 102", capacity = 2)
        )

        val byRoll = ExamScheduleEngine.allocateSeating(
            schoolId = "sch_1",
            session = "2026-2027",
            examId = "exam_1",
            studentsWithDocIds = students,
            rooms = rooms,
            mode = SeatingAllocationMode.BY_ROLL_NUMBER
        )
        assertEquals(4, byRoll.allocations.size)
        assertEquals(listOf("s5"), byRoll.unallocatedStudentIds)
        assertEquals(listOf("5th", "5th", "5th", "6th"), byRoll.allocations.map { it.className })

        val mixed = ExamScheduleEngine.allocateSeating(
            schoolId = "sch_1",
            session = "2026-2027",
            examId = "exam_1",
            studentsWithDocIds = students,
            rooms = rooms,
            mode = SeatingAllocationMode.MIXED_BY_CLASS
        )
        assertEquals(4, mixed.allocations.size)
        assertEquals(listOf("5th", "6th", "5th", "6th"), mixed.allocations.map { it.className })
        assertEquals(listOf("s3"), mixed.unallocatedStudentIds)

        val moved = ExamScheduleEngine.moveStudentToRoom(mixed, "s1", rooms[1])
        val s1Seat = moved.allocations.first { it.studentDocId == "s1" }
        assertEquals("r2", s1Seat.roomId)
        assertEquals("Room 102", s1Seat.roomName)
        assertEquals(3, s1Seat.seatNumber)
    }

    // =========================================================================
    // 4. INVIGILATOR DUTY ASSIGNMENT (AVOIDS LEAVE & OFF-DAYS, BALANCES LOAD)
    // =========================================================================

    @Test
    fun invigilatorAutoAssignAvoidsApprovedLeaveWeeklyOffBalancesLoadAndKeepsManualPins() {
        val exam = ExamScheduleRecord(
            id = "exam_hy",
            schoolId = "sch_1",
            session = "2026-2027",
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half-Yearly Exam",
            entries = listOf(
                ExamScheduleEntry("e1", "5th", "Maths", "2026-09-14", "09:00", "12:00"),
                ExamScheduleEntry("e2", "5th", "Science", "2026-09-15", "09:00", "12:00")
            )
        )
        val rooms = listOf(
            ExamRoomRecord("r1", "sch_1", "Room 101", 30),
            ExamRoomRecord("r2", "sch_1", "Room 102", 30)
        )
        val teachers = listOf(
            TeacherProfile(id = "t1", name = "Anjali Sharma", schoolIds = listOf("sch_1"), linkedMemberUid = "uid_t1"),
            TeacherProfile(id = "t2", name = "Bhavna Verma", schoolIds = listOf("sch_1"), linkedMemberUid = "uid_t2"),
            TeacherProfile(id = "t3", name = "Chetan Singh", schoolIds = listOf("sch_1"), weeklyOffDays = listOf(DayOfWeekCode.TUE), linkedMemberUid = "uid_t3"),
            TeacherProfile(id = "t4", name = "Deepak Gupta", schoolIds = listOf("sch_1"), linkedMemberUid = "uid_t4")
        )
        val leaves = listOf(
            TeacherLeaveRecord(
                id = "lv1",
                teacherId = "t1",
                teacherName = "Anjali Sharma",
                startDate = "2026-09-14",
                endDate = "2026-09-14",
                status = LeaveStatus.APPROVED
            ),
            TeacherLeaveRecord(
                id = "lv2",
                teacherId = "t2",
                teacherName = "Bhavna Verma",
                startDate = "2026-09-15",
                endDate = "2026-09-15",
                status = LeaveStatus.PENDING
            )
        )
        val manualPin = ExamInvigilatorDutyRecord(
            id = ExamInvigilatorDutyRecord.makeDocId("exam_hy", "2026-09-15", "09:00", "r2"),
            schoolId = "sch_1",
            session = "2026-2027",
            examId = "exam_hy",
            examTitle = "Half-Yearly Exam",
            dateIso = "2026-09-15",
            startTime = "09:00",
            endTime = "12:00",
            roomId = "r2",
            roomName = "Room 102",
            teacherId = "t4",
            teacherUid = "uid_t4",
            teacherName = "Deepak Gupta",
            assignedManually = true
        )

        val result = ExamScheduleEngine.autoAssignInvigilators(
            exam = exam,
            rooms = rooms,
            teachers = teachers,
            leaves = leaves,
            existingManualDuties = listOf(manualPin)
        )

        assertTrue("All 4 room-slots must be filled", result.unfilledSlots.isEmpty())
        assertEquals(4, result.duties.size)

        val monDuties = result.duties.filter { it.dateIso == "2026-09-14" }
        assertTrue(monDuties.none { it.teacherId == "t1" })
        assertEquals(2, monDuties.map { it.teacherId }.toSet().size)

        val tueDuties = result.duties.filter { it.dateIso == "2026-09-15" }
        assertTrue(tueDuties.none { it.teacherId == "t3" })
        val tueR2 = tueDuties.first { it.roomId == "r2" }
        assertEquals("t4", tueR2.teacherId)
        assertTrue(tueR2.assignedManually)

        val countsByTeacher = result.duties.groupingBy { it.teacherId }.eachCount()
        assertEquals(1, countsByTeacher["t1"])
        assertTrue(countsByTeacher.values.all { it <= 2 })
    }

    // =========================================================================
    // 5. ADMIT CARD OPTIONAL DUES WITHHOLDING & ADMIN OVERRIDE
    // =========================================================================

    @Test
    fun admitCardWithholdingThresholdAndAdminOverrideWorkCorrectly() {
        val exam = ExamScheduleRecord(
            id = "exam_1",
            schoolId = "sch_1",
            session = "2026-2027",
            examType = ExamCategoryType.YEARLY,
            title = "Yearly Exam",
            withholdAdmitCardAboveDuesRs = 2000,
            admitCardOverrideStudentIds = listOf("stu_3")
        )
        val students = listOf(
            "stu_1" to makeStudent(1, "Clear Kid"),
            "stu_2" to makeStudent(2, "High Dues Kid"),
            "stu_3" to makeStudent(3, "Overridden Kid")
        )
        val dues = mapOf("stu_1" to 1500, "stu_2" to 3500, "stu_3" to 4200)

        val elig = ExamScheduleEngine.evaluateAdmitCardEligibility(exam, students, dues, seating = null)
        val e1 = elig.first { it.studentDocId == "stu_1" }
        val e2 = elig.first { it.studentDocId == "stu_2" }
        val e3 = elig.first { it.studentDocId == "stu_3" }

        assertFalse(e1.isWithheldByDues)
        assertTrue(e1.canPrint)

        assertTrue(e2.isWithheldByDues)
        assertFalse(e2.isOverriddenByAdmin)
        assertFalse(e2.canPrint)

        assertTrue(e3.isWithheldByDues)
        assertTrue(e3.isOverriddenByAdmin)
        assertTrue(e3.canPrint)
    }

    // =========================================================================
    // 6. STOCK: STOCK IN, AUTO SALE OUT ON FEE RECEIPT, CANCEL RETURN, LOW STOCK
    // =========================================================================

    @Test
    fun stockCalculatesOpeningPurchaseReceiptSaleCancelReturnAdjustmentAndLowStock() {
        val catalogue = listOf(
            OptionalFeeCatalogueItem(
                id = "cat_tie",
                name = "School Tie",
                price = 80,
                unit = "pcs",
                openingStock = 10,
                lowStockLevel = 8
            ),
            OptionalFeeCatalogueItem(
                id = "cat_belt",
                name = "School Belt",
                price = 120,
                unit = "pcs",
                openingStock = 5,
                lowStockLevel = 5
            )
        )

        val transactions = listOf(
            StockTransactionRecord(
                id = "tx_in_1",
                schoolId = "sch_1",
                session = "2026-2027",
                itemId = "cat_tie",
                itemName = "School Tie",
                txType = StockTransactionType.STOCK_IN,
                dateIso = "2026-04-10",
                quantityDelta = 20,
                unitCostRs = 50,
                totalCostRs = 1000,
                supplier = "City Uniforms",
                createdAtMs = 1000L
            ),
            StockTransactionRecord(
                id = "tx_adj_1",
                schoolId = "sch_1",
                session = "2026-2027",
                itemId = "cat_tie",
                itemName = "School Tie",
                txType = StockTransactionType.ADJUSTMENT,
                dateIso = "2026-04-12",
                quantityDelta = -2,
                reason = "2 damaged in rain",
                createdAtMs = 2000L
            )
        )

        val activeReceipt = makeOptionalSaleReceipt(
            id = "r1",
            itemId = "cat_tie",
            itemName = "School Tie",
            qty = 22,
            unitPrice = 80,
            status = FeeReceiptStatus.ISSUED
        )
        val cancelledReceipt = makeOptionalSaleReceipt(
            id = "r2",
            itemId = "cat_tie",
            itemName = "School Tie",
            qty = 4,
            unitPrice = 80,
            status = FeeReceiptStatus.CANCELLED,
            cancelReason = "Wrong item selected"
        )

        val summariesBeforeCancel = StockEngine.computeStockSummary(
            schoolId = "sch_1",
            session = "2026-2027",
            catalogue = catalogue,
            transactions = transactions,
            feeReceipts = listOf(activeReceipt, cancelledReceipt.copy(status = FeeReceiptStatus.ISSUED))
        )
        val tieBeforeCancel = summariesBeforeCancel.first { it.item.id == "cat_tie" }
        assertEquals(26, tieBeforeCancel.soldOnReceipts)
        assertEquals(2, tieBeforeCancel.currentStock)

        val summariesAfterCancel = StockEngine.computeStockSummary(
            schoolId = "sch_1",
            session = "2026-2027",
            catalogue = catalogue,
            transactions = transactions,
            feeReceipts = listOf(activeReceipt, cancelledReceipt)
        )
        val tieAfterCancel = summariesAfterCancel.first { it.item.id == "cat_tie" }
        assertEquals(22, tieAfterCancel.soldOnReceipts)
        assertEquals(4, tieAfterCancel.cancelledReturnCount)
        assertEquals(6, tieAfterCancel.currentStock)
        assertTrue("6 <= 8 should trigger low-stock warning", tieAfterCancel.isLowStock)
        assertEquals(1000, tieAfterCancel.totalPurchaseSpendRs)
        assertEquals(480, tieAfterCancel.estimatedStockValueRs)

        val warnings = StockEngine.checkBelowZeroSaleWarnings(
            requestedQtyByItemId = mapOf("cat_tie" to 8, "cat_belt" to 3),
            summaries = summariesAfterCancel
        )
        assertEquals(1, warnings.size)
        assertEquals("cat_tie", warnings[0].itemId)
        assertEquals(6, warnings[0].availableStock)
        assertEquals(-2, warnings[0].projectedStock)

        val ledger = StockEngine.buildUnifiedLedger(
            schoolId = "sch_1",
            session = "2026-2027",
            catalogue = catalogue,
            transactions = transactions,
            feeReceipts = listOf(activeReceipt, cancelledReceipt)
        )
        assertTrue(ledger.any { it.kind == StockLedgerKind.PURCHASE_IN && it.quantityDelta == 20 })
        assertTrue(ledger.any { it.kind == StockLedgerKind.RECEIPT_SALE_OUT && it.quantityDelta == -22 })
        assertTrue(ledger.any { it.kind == StockLedgerKind.RECEIPT_CANCEL_RETURN && it.quantityDelta == 4 })
        assertTrue(ledger.any { it.kind == StockLedgerKind.MANUAL_ADJUSTMENT && it.quantityDelta == -2 })

        assertNotNull(StockEngine.validateStockTransaction(StockTransactionType.STOCK_IN, 0, ""))
        assertNotNull(StockEngine.validateStockTransaction(StockTransactionType.ADJUSTMENT, 0, "Audit"))
        assertNotNull(StockEngine.validateStockTransaction(StockTransactionType.ADJUSTMENT, -1, "   "))
        assertNull(StockEngine.validateStockTransaction(StockTransactionType.ADJUSTMENT, -1, "Damaged piece"))
    }

    // =========================================================================
    // 7. TRANSPORT ROUTES: PRESERVE EXISTING AMOUNTS, SEATS USED & INCOME
    // =========================================================================

    @Test
    fun transportRouteAssignmentPreservesExistingFeesAndComputesSummaryAccurately() {
        val route = TransportRouteRecord(
            id = "troute_sch_1_north_bus",
            schoolId = "sch_1",
            routeName = "North Bus",
            vehicleNumber = "UP-61-T-1234",
            vehicleType = "Bus",
            seatCapacity = 2,
            driverName = "Ramesh Yadav",
            driverPhone = "9876500001",
            monthlyFeeRs = 600,
            stops = listOf(
                TransportStop("s_bazar", "Main Bazar", "07:30 AM", monthlyFeeRs = 500),
                TransportStop("s_station", "Railway Station", "07:45 AM", monthlyFeeRs = 750),
                TransportStop("s_chowk", "Gandhi Chowk", "08:00 AM", monthlyFeeRs = 0)
            )
        )

        val existingCustomStudent = makeStudent(
            id = 1,
            name = "Aarav",
            usesTransport = true,
            transportRouteName = "Old Bus",
            transportMonthlyAmount = 450
        )
        val assignedExisting = TransportEngine.assignStudentToRoute(
            student = existingCustomStudent,
            route = route,
            stopName = "Railway Station",
            preserveExistingAmountIfPositive = true
        )
        assertTrue(assignedExisting.usesTransport)
        assertEquals(route.id, assignedExisting.transportRouteId)
        assertEquals("Railway Station", assignedExisting.transportStopName)
        assertEquals("North Bus - Railway Station", assignedExisting.transportRouteName)
        assertEquals(450, assignedExisting.transportMonthlyAmount)

        val newStudentStopFee = TransportEngine.assignStudentToRoute(
            student = makeStudent(2, "Diya"),
            route = route,
            stopName = "Railway Station",
            preserveExistingAmountIfPositive = true
        )
        assertEquals(750, newStudentStopFee.transportMonthlyAmount)

        val newStudentRouteFee = TransportEngine.assignStudentToRoute(
            student = makeStudent(3, "Kabir"),
            route = route,
            stopName = "Gandhi Chowk",
            preserveExistingAmountIfPositive = true
        )
        assertEquals(600, newStudentRouteFee.transportMonthlyAmount)

        val replacedFee = TransportEngine.assignStudentToRoute(
            student = existingCustomStudent,
            route = route,
            stopName = "Main Bazar",
            preserveExistingAmountIfPositive = false
        )
        assertEquals(500, replacedFee.transportMonthlyAmount)

        val legacyUnmatchedTransportStudent = makeStudent(
            id = 4,
            name = "Meera",
            usesTransport = true,
            transportRouteName = "East Van",
            transportMonthlyAmount = 550
        )
        val schoolSummary = TransportEngine.computeSchoolTransportSummary(
            routes = listOf(route),
            students = listOf(assignedExisting, newStudentStopFee, newStudentRouteFee, legacyUnmatchedTransportStudent)
        )
        assertEquals(1, schoolSummary.routeSummaries.size)
        val northSum = schoolSummary.routeSummaries[0]
        assertEquals(3, northSum.seatsUsed)
        assertEquals(0, northSum.seatsRemaining)
        assertTrue(northSum.isOverCapacity)
        assertEquals(1800, northSum.expectedMonthlyIncomeRs)
        assertEquals(1, schoolSummary.unassignedTransportStudents.size)
        assertEquals(4, schoolSummary.totalTransportStudents)
        assertEquals(2350, schoolSummary.totalExpectedMonthlyIncomeRs)

        val removed = TransportEngine.removeStudentFromRoute(assignedExisting)
        assertFalse(removed.usesTransport)
        assertEquals("", removed.transportRouteId)
        assertEquals(0, removed.transportMonthlyAmount)
    }

    // =========================================================================
    // 8. TRANSPORT REBUILD: TRIP TYPES, OVERRIDES, START/END MONTH, MIGRATION,
    //    APPLY PREVIEW, SAFE DELETE/RENAME, WARNINGS, DOCS, CASH BOOK P&L
    // =========================================================================

    private fun sampleStructure(schoolDocId: String = "sch_1", session: String = "2026-2027"): FeeStructureConfig =
        FeeStructureConfig(
            id = "fs_1",
            schoolId = schoolDocId,
            session = session,
            tuitionByClassAndMonth = mapOf("5th" to mapOf("DEFAULT" to 1000))
        )

    private fun makeTransportReceipt(
        id: String,
        studentDocId: String,
        studentName: String,
        admNo: String,
        monthCode: String,
        amountRs: Int,
        dateIso: String = "2026-04-12"
    ): FeeReceiptRecord = FeeReceiptRecord(
        id = id,
        schoolId = "sch_1",
        session = "2026-2027",
        receiptNumber = "RCP-$id",
        deviceNodeCode = "A1B",
        sequenceNo = 1,
        receiptDateIso = dateIso,
        studentId = studentDocId,
        studentName = studentName,
        studentAdmNo = admNo,
        fatherName = "Father $studentName",
        className = "5th",
        section = "A",
        rollNo = 1,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "$monthCode|${FeeHeadType.TRANSPORT.key}",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = monthCode,
                headKey = FeeHeadType.TRANSPORT.key,
                title = "Transport ($monthCode)",
                quantity = 1,
                unitPrice = amountRs,
                lineGrossAmount = amountRs,
                netPayableOnLine = amountRs,
                paidAllocated = amountRs,
                balanceDueAfterLine = 0
            )
        ),
        totalBeforeConcession = amountRs,
        concessionMode = ConcessionMode.RUPEES,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionAmount = 0,
        netPayableAmount = amountRs,
        amountPaid = amountRs,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_clerk",
        receivedByName = "Fee Clerk",
        issuedAtMs = 1713420000000L
    )

    private fun makeTodayPermissions(canViewTransport: Boolean): TodayHomePermissions = TodayHomePermissions(
        isOwnerOrAdmin = false,
        isTeacher = false,
        canAccessStudentAttendance = false,
        canViewAttendanceOverview = false,
        canViewFees = false,
        canEditFees = false,
        canViewCashBook = false,
        canViewTimetable = false,
        canViewTeachers = false,
        canViewEnquiry = false,
        canViewStock = false,
        canViewExams = false,
        canViewMarks = false,
        canEditMarks = false,
        canViewStudents = false,
        canEditStudents = false,
        canViewStudentRegister = false,
        canViewCertificates = false,
        canEditSettings = false,
        canViewTransport = canViewTransport
    )

    @Test
    fun tripTypeFeesOverrideAndResetAndStartEndMonthCharging() {
        val route = TransportRouteRecord(
            id = "rt_1",
            schoolId = "sch_1",
            routeName = "West Bus",
            seatCapacity = 20,
            monthlyFeeRs = 1000,
            pickupOnlyFeeRs = 650,
            dropOnlyFeeRs = 600,
            stops = listOf(
                TransportStop("st_a", "Station Road", "07:30 AM", monthlyFeeRs = 1200, pickupOnlyFeeRs = 750, dropOnlyFeeRs = 700),
                TransportStop("st_b", "Market", "07:45 AM", monthlyFeeRs = 0)
            )
        )

        assertEquals(1200, route.effectiveFeeFor("st_a", "Station Road", TransportTripType.BOTH_WAYS))
        assertEquals(750, route.effectiveFeeFor("st_a", "Station Road", TransportTripType.PICKUP_ONLY))
        assertEquals(700, route.effectiveFeeFor("st_a", "Station Road", TransportTripType.DROP_ONLY))
        assertEquals(650, route.effectiveFeeFor("st_b", "Market", TransportTripType.PICKUP_ONLY))

        val assigned = TransportEngine.assignStudentToRoute(
            student = makeStudent(10, "Rohan"),
            route = route,
            stopId = "st_a",
            stopName = "Station Road",
            preserveExistingAmountIfPositive = false,
            tripType = TransportTripType.PICKUP_ONLY,
            startMonth = "AUG",
            endMonth = "DEC"
        )
        assertEquals(750, assigned.transportMonthlyAmount)
        assertEquals("AUG", assigned.transportStartMonth)
        assertEquals("DEC", assigned.transportEndMonth)

        val struct = sampleStructure()
        val acct = FeeCollectionEngine.computeStudentFeeAccount(
            structure = struct,
            student = assigned,
            studentDocId = "stu_10",
            override = null,
            receiptsForStudent = emptyList(),
            routes = listOf(route)
        )
        val tCells = acct.monthRows.associate { it.monthCode to it.transportCell }
        assertEquals(FeeCellState.NOT_APPLICABLE, tCells["APR"]?.state)
        assertEquals(FeeCellState.NOT_APPLICABLE, tCells["JUL"]?.state)
        assertEquals(750, tCells["AUG"]?.scheduledAmount)
        assertEquals(750, tCells["DEC"]?.scheduledAmount)
        assertEquals(FeeCellState.NOT_APPLICABLE, tCells["JAN"]?.state)
        assertEquals(3750, acct.allCells.filter { it.headType == FeeHeadType.TRANSPORT }.sumOf { it.scheduledAmount })

        var threw = false
        try {
            TransportEngine.overrideStudentFee(assigned, 500, "   ")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Override without remark must be rejected", threw)

        val overridden = TransportEngine.overrideStudentFee(assigned, 500, "Staff child discount")
        assertTrue(overridden.transportFeeOverridden)
        assertEquals(500, overridden.transportMonthlyAmount)
        assertEquals("Staff child discount", overridden.transportOverrideRemark)

        val reset = TransportEngine.resetStudentFeeToRoute(overridden, listOf(route))
        assertFalse(reset.transportFeeOverridden)
        assertEquals("", reset.transportOverrideRemark)
        assertEquals(750, reset.transportMonthlyAmount)
    }

    @Test
    fun legacyMigrationAndFeeChangePreviewPreserveExistingPaidReceiptsAndCells() {
        val struct = sampleStructure()
        val route = TransportRouteRecord(
            id = "rt_east",
            schoolId = "sch_1",
            routeName = "East Van",
            seatCapacity = 25,
            monthlyFeeRs = 600
        )

        val legacyStudent = makeStudent(
            id = 21,
            name = "Neha",
            usesTransport = true,
            transportRouteId = route.id,
            transportRouteName = "East Van",
            transportMonthlyAmount = 600,
            transportStartMonth = ""
        )
        val paidAprReceipt = makeTransportReceipt(
            id = "rcp_legacy_1",
            studentDocId = "stu_21",
            studentName = "Neha",
            admNo = "ADM-021",
            monthCode = "APR",
            amountRs = 600,
            dateIso = "2026-04-12"
        )

        val beforeMig = FeeCollectionEngine.computeStudentFeeAccount(
            structure = struct,
            student = legacyStudent,
            studentDocId = "stu_21",
            override = null,
            receiptsForStudent = listOf(paidAprReceipt),
            routes = listOf(route)
        )
        val migrations = TransportEngine.findAndPrepareLegacyMigration(listOf(legacyStudent), listOf(route), struct)
        assertEquals(1, migrations.size)
        val migratedStudent = migrations.first().student
        assertEquals("APR", migratedStudent.transportStartMonth)

        val afterMig = FeeCollectionEngine.computeStudentFeeAccount(
            structure = struct,
            student = migratedStudent,
            studentDocId = "stu_21",
            override = null,
            receiptsForStudent = listOf(paidAprReceipt),
            routes = listOf(route)
        )
        assertEquals(beforeMig.totalScheduledFee, afterMig.totalScheduledFee)
        assertEquals(beforeMig.totalPaidOnGrid, afterMig.totalPaidOnGrid)
        assertEquals(beforeMig.totalRemainingDue, afterMig.totalRemainingDue)

        val overriddenPeer = TransportEngine.overrideStudentFee(
            migratedStudent.copy(id = 22L, admNo = "ADM-22", name = "Karan"),
            400,
            "Sibling half rate"
        )
        val updatedRoute = route.copy(monthlyFeeRs = 800)
        val (previewRows, excludedOverridden) = TransportEngine.buildApplyRouteFeePreview(
            students = listOf(migratedStudent, overriddenPeer),
            updatedRoute = updatedRoute
        )
        assertEquals(1, excludedOverridden)
        assertEquals(1, previewRows.size)
        assertEquals(600, previewRows[0].oldMonthlyAmountRs)
        assertEquals(800, previewRows[0].newMonthlyAmountRs)

        val updatedStudents = TransportEngine.buildUpdatedStudentsForFeeChange(
            previewRows = previewRows,
            updatedRoute = updatedRoute,
            effectiveFromMonth = "SEP",
            orderedSessionMonths = struct.monthOrder
        )
        assertEquals(1, updatedStudents.size)
        val nehaAfterFeeChange = updatedStudents[0]
        val acctAfterFeeChange = FeeCollectionEngine.computeStudentFeeAccount(
            structure = struct,
            student = nehaAfterFeeChange,
            studentDocId = "stu_21",
            override = null,
            receiptsForStudent = listOf(paidAprReceipt),
            routes = listOf(updatedRoute)
        )
        val cellsByMonth = acctAfterFeeChange.monthRows.associate { it.monthCode to it.transportCell }
        assertEquals(600, cellsByMonth["APR"]?.scheduledAmount)
        assertEquals(FeeCellState.PAID, cellsByMonth["APR"]?.state)
        assertEquals(600, cellsByMonth["AUG"]?.scheduledAmount)
        assertEquals(800, cellsByMonth["SEP"]?.scheduledAmount)
    }

    @Test
    fun safeOperationsBlockedDeleteLiveRenameWarningsAndBulk30Students() {
        val routeA = TransportRouteRecord(
            id = "rt_a",
            schoolId = "sch_1",
            routeName = "Old South Bus",
            seatCapacity = 25,
            monthlyFeeRs = 700,
            stops = listOf(
                TransportStop("s1", "Gate 1", "07:20 AM", 700),
                TransportStop("s2", "Temple", "07:30 AM", 750)
            )
        )
        val emptyRoute = TransportRouteRecord(id = "rt_empty", schoolId = "sch_1", routeName = "Spare Van", seatCapacity = 10, monthlyFeeRs = 500)

        val bulkPool = (1..30).map { i -> makeStudent(100L + i, "Student $i") }
        assertTrue(TransportEngine.willExceedCapacity(routeA, bulkPool, bulkPool.map { it.id }.toSet()))
        val assigned30 = bulkPool.map {
            TransportEngine.assignStudentToRoute(
                student = it,
                route = routeA,
                stopId = "s2",
                stopName = "Temple",
                preserveExistingAmountIfPositive = false,
                startMonth = "JUL"
            )
        }
        assertEquals(30, assigned30.size)

        val checkA = TransportEngine.checkRouteDeletion(routeA, assigned30)
        assertFalse(checkA.canDeleteDirectly)
        assertEquals(30, checkA.assignedCount)
        assertTrue(TransportEngine.checkRouteDeletion(emptyRoute, assigned30).canDeleteDirectly)

        val renamedRoute = routeA.copy(
            routeName = "South Express",
            stops = listOf(TransportStop("s1", "Gate 1", "07:20 AM", 700))
        )
        val resolved = TransportEngine.resolveDisplay(assigned30.first(), listOf(renamedRoute))
        assertEquals("South Express", resolved.routeName)
        assertTrue(resolved.stopNeedsUpdate)
        assertTrue(TransportStudentAttentionFlag.STOP_NEEDS_UPDATE in resolved.attentionFlags)

        val noRouteNoMonthZeroAmt = makeStudent(
            id = 500,
            name = "Broken Transport",
            usesTransport = true,
            transportRouteId = "",
            transportRouteName = "",
            transportStartMonth = "",
            transportMonthlyAmount = 0
        )
        val struct = sampleStructure()
        val brokenAcct = FeeCollectionEngine.computeStudentFeeAccount(
            structure = struct,
            student = noRouteNoMonthZeroAmt,
            studentDocId = "stu_500",
            override = null,
            receiptsForStudent = emptyList(),
            routes = listOf(renamedRoute)
        )
        assertTrue(TransportStudentAttentionFlag.NO_ROUTE in brokenAcct.transportWarnings)
        assertTrue(TransportStudentAttentionFlag.NO_START_MONTH in brokenAcct.transportWarnings)
        assertTrue(TransportStudentAttentionFlag.ZERO_AMOUNT in brokenAcct.transportWarnings)

        val nonTransportAcct = FeeCollectionEngine.computeStudentFeeAccount(
            structure = struct,
            student = makeStudent(501, "Walker", usesTransport = false),
            studentDocId = "stu_501",
            override = null,
            receiptsForStudent = emptyList(),
            routes = listOf(renamedRoute)
        )
        assertFalse(nonTransportAcct.usesTransport)
        assertTrue(nonTransportAcct.transportWarnings.isEmpty())
        assertTrue(nonTransportAcct.monthRows.all { it.transportCell == null })
    }

    @Test
    fun vehicleDocumentExpiryTodayTileAndCashBookMonthlyProfitLossWorkWithoutDuplicates() {
        val docs = listOf(
            TransportVehicleDocumentRecord(
                id = "d_exp_20",
                schoolId = "sch_1",
                routeId = "rt_1",
                vehicleNumber = "UP-61-B-1111",
                docType = VehicleDocumentType.INSURANCE,
                documentNumber = "INS-20",
                expiryDateIso = "2026-05-20"
            ),
            TransportVehicleDocumentRecord(
                id = "d_expired",
                schoolId = "sch_1",
                routeId = "rt_1",
                vehicleNumber = "UP-61-B-1111",
                docType = VehicleDocumentType.PUC,
                expiryDateIso = "2026-04-15"
            ),
            TransportVehicleDocumentRecord(
                id = "d_valid",
                schoolId = "sch_1",
                routeId = "rt_1",
                vehicleNumber = "UP-61-B-1111",
                docType = VehicleDocumentType.FITNESS,
                expiryDateIso = "2026-10-01"
            )
        )

        assertEquals(
            VehicleDocExpiryStatus.EXPIRING_SOON,
            TransportEngine.evaluateVehicleDocumentStatus("2026-05-20", "2026-04-30")
        )
        assertEquals(
            VehicleDocExpiryStatus.EXPIRED,
            TransportEngine.evaluateVehicleDocumentStatus("2026-04-15", "2026-04-30")
        )
        assertEquals(
            VehicleDocExpiryStatus.VALID,
            TransportEngine.evaluateVehicleDocumentStatus("2026-10-01", "2026-04-30")
        )

        val transportMember = makeMember(
            uid = "u_tr",
            role = OrgRole.OFFICE_OPERATOR,
            schoolIds = listOf("sch_1"),
            permissions = MemberPermissions().copy(transport = AccessLevel.EDIT)
        )
        val noTransportMember = makeMember(
            uid = "u_tc",
            role = OrgRole.TEACHER,
            schoolIds = listOf("sch_1"),
            permissions = MemberPermissions().copy(attendance = AccessLevel.EDIT)
        )

        val snapWithAccess = TodayHomeEngine.buildSnapshot(
            todayIso = "2026-04-30",
            member = transportMember,
            permissions = makeTodayPermissions(canViewTransport = true),
            schools = emptyList(),
            activeSchool = null,
            activeSchoolDocId = "sch_1",
            schoolNamesByDocId = mapOf("sch_1" to "Demo School"),
            session = "2026-2027",
            schoolClassesForActiveSchool = emptyList(),
            sessionStudentsForActiveSchool = emptyList(),
            studentsWithDocIdsForActiveSchool = emptyList(),
            todayAttendanceSummaries = emptyList(),
            feeStructures = emptyList(),
            activeFeeStructure = sampleStructure(),
            studentFeeOverrides = emptyList(),
            feeReceipts = emptyList(),
            feeMessageSentLogs = emptyList(),
            cashBookEntries = emptyList(),
            cashBookDayClosings = emptyList(),
            cashBookSettings = CashBookSettingsConfig(schoolId = "sch_1"),
            salaryMonthlyRecords = emptyList(),
            admissionEnquiries = emptyList(),
            enquirySettings = EnquirySettingsConfig(schoolId = "sch_1"),
            teachers = emptyList(),
            teacherLeaves = emptyList(),
            teacherAttendanceRecords = emptyList(),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            periodStructuresBySchool = emptyMap(),
            classAssignments = emptyList(),
            ownLinkedTeacher = null,
            ownTeacherScope = null,
            ownPendingMarksCount = 0,
            ownExamDuties = emptyList(),
            ownSalarySlipsCount = 0,
            examSchedules = emptyList(),
            examDuties = emptyList(),
            stockTransactions = emptyList(),
            isFirstTimeGuideSkipped = true,
            transportVehicleDocs = docs
        )
        assertNotNull(snapWithAccess.transportDocsTile)
        assertEquals(1, snapWithAccess.transportDocsTile?.expiringSoonCount)
        assertEquals(1, snapWithAccess.transportDocsTile?.expiredCount)
        assertEquals(2, snapWithAccess.transportDocsTile?.totalAlertCount)

        val snapWithoutAccess = TodayHomeEngine.buildSnapshot(
            todayIso = "2026-04-30",
            member = noTransportMember,
            permissions = makeTodayPermissions(canViewTransport = false),
            schools = emptyList(),
            activeSchool = null,
            activeSchoolDocId = "sch_1",
            schoolNamesByDocId = mapOf("sch_1" to "Demo School"),
            session = "2026-2027",
            schoolClassesForActiveSchool = emptyList(),
            sessionStudentsForActiveSchool = emptyList(),
            studentsWithDocIdsForActiveSchool = emptyList(),
            todayAttendanceSummaries = emptyList(),
            feeStructures = emptyList(),
            activeFeeStructure = sampleStructure(),
            studentFeeOverrides = emptyList(),
            feeReceipts = emptyList(),
            feeMessageSentLogs = emptyList(),
            cashBookEntries = emptyList(),
            cashBookDayClosings = emptyList(),
            cashBookSettings = CashBookSettingsConfig(schoolId = "sch_1"),
            salaryMonthlyRecords = emptyList(),
            admissionEnquiries = emptyList(),
            enquirySettings = EnquirySettingsConfig(schoolId = "sch_1"),
            teachers = emptyList(),
            teacherLeaves = emptyList(),
            teacherAttendanceRecords = emptyList(),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            periodStructuresBySchool = emptyMap(),
            classAssignments = emptyList(),
            ownLinkedTeacher = null,
            ownTeacherScope = null,
            ownPendingMarksCount = 0,
            ownExamDuties = emptyList(),
            ownSalarySlipsCount = 0,
            examSchedules = emptyList(),
            examDuties = emptyList(),
            stockTransactions = emptyList(),
            isFirstTimeGuideSkipped = true,
            transportVehicleDocs = docs
        )
        assertNull(snapWithoutAccess.transportDocsTile)

        val route = TransportRouteRecord(
            id = "rt_1",
            schoolId = "sch_1",
            routeName = "North Bus",
            vehicleNumber = "UP-61-B-1111",
            vehicleType = "Bus",
            seatCapacity = 20,
            monthlyFeeRs = 1000
        )
        val st1 = makeStudent(1, "Aarav", usesTransport = true, transportRouteId = "rt_1", transportStartMonth = "APR", transportMonthlyAmount = 1000)
        val st2 = makeStudent(2, "Diya", usesTransport = true, transportRouteId = "rt_1", transportStartMonth = "APR", transportMonthlyAmount = 1000)
        val rcp1 = makeTransportReceipt(
            id = "rcp_apr_1",
            studentDocId = "stu_1",
            studentName = "Aarav",
            admNo = "ADM-001",
            monthCode = "APR",
            amountRs = 1000,
            dateIso = "2026-04-10"
        )
        val dieselExpense = CashBookEntryRecord(
            id = "cb_tr_1",
            schoolId = "sch_1",
            dateIso = "2026-04-14",
            entryType = CashBookEntryType.EXPENSE,
            category = "Diesel",
            amount = 450,
            paymentMode = PaymentMode.CASH,
            note = "4.5L diesel",
            sourceModule = "TRANSPORT",
            transportRouteId = "rt_1",
            vehicleNumber = "UP-61-B-1111",
            transportCategory = "Diesel"
        )
        val cancelledExpense = dieselExpense.copy(
            id = "cb_tr_cancelled",
            amount = 999,
            status = CashBookEntryStatus.CANCELLED,
            cancelReason = "Duplicate"
        )
        assertTrue(dieselExpense.isTransportExpense)

        val plReport = TransportEngine.computeMonthlyProfitLossReport(
            schoolId = "sch_1",
            schoolName = "Demo School",
            session = "2026-2027",
            monthCode = "APR",
            yearMonthIso = "2026-04",
            routes = listOf(route),
            studentsWithDocIds = listOf("stu_1" to st1, "stu_2" to st2),
            structure = sampleStructure(),
            overridesByStudentDocId = emptyMap(),
            receipts = listOf(rcp1),
            cashBookEntries = listOf(dieselExpense, cancelledExpense)
        )
        assertEquals(2000, plReport.totalExpectedIncomeRs)
        assertEquals(1000, plReport.totalCollectedIncomeRs)
        assertEquals(1000, plReport.totalDuesRs)
        assertEquals(450, plReport.totalExpenseRs)
        assertEquals(550, plReport.netProfitOrLossRs)

        val csv = TransportEngine.buildMonthlySummaryCsv(plReport)
        assertTrue(csv.contains("North Bus"))
        assertTrue(csv.contains("UP-61-B-1111"))
        assertTrue(csv.contains("450"))
        assertTrue(csv.contains("550"))
    }
}
