package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.ui.design.formatIndianRupees
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryStatus
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.EntityLookup
import com.example.domain.ExamFeeHeadConfig
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeStructureConfig
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.PulledStaffAttendanceCounts
import com.example.domain.SalaryComponentItem
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryPaymentStatus
import com.example.domain.SalaryPerDayBasis
import com.example.domain.SalaryRuleConfig
import com.example.domain.SessionMonthCode
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryEngine
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.StudentFeeOverride
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.ui.design.formatIndianRupees
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TASK N6B Money Safety Golden Tests:
 * Compares exact monetary figures displayed in the UI against deterministic
 * Phase 9 (Fees), Phase 10 (Cash Book), Phase 11 (Transport Dues), and Phase 12 (Staff Salary)
 * domain engine calculations using fixed sample datasets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h846dp-xhdpi")
class VisualPolishN6BMoneyGoldenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val scrollToIndexMatcher = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)

    @Test
    fun feesCollectScreen_displaysExactEngineTotalsAndPaymentDraft() {
        val schoolId = 1L
        val schoolDocId = "sch_north"
        val studentDocId = "stu_aarav"
        val session = "2026-2027"

        val route = TransportRouteRecord(
            id = "rt_1",
            schoolId = schoolDocId,
            routeName = "North Loop",
            monthlyFeeRs = 700,
            pickupOnlyFeeRs = 450,
            stops = listOf(TransportStop(stopId = "st_1", stopName = "Clock Tower", monthlyFeeRs = 700, pickupOnlyFeeRs = 450))
        )
        val student = StudentEntity(
            id = 101L,
            schoolId = schoolId,
            session = session,
            admNo = "ADM-101",
            name = "Aarav Mehta",
            fatherName = "Rajesh Mehta",
            motherName = "Kavita Mehta",
            dob = "2015-04-10",
            mobile = "9876543210",
            address = "Sector 4",
            className = "5",
            section = "A",
            rollNo = 1,
            usesTransport = true,
            transportRouteId = "rt_1",
            transportRouteName = "North Loop - Clock Tower",
            transportStopId = "st_1",
            transportStopName = "Clock Tower",
            transportTripType = TransportTripType.PICKUP_ONLY.wireValue,
            transportMonthlyAmount = 450,
            transportStartMonth = "APR"
        )
        val structure = FeeStructureConfig(
            id = FeeStructureConfig.makeDocId(schoolDocId, session),
            schoolId = schoolDocId,
            session = session,
            monthOrder = SessionMonthCode.defaultAprilToMarchOrder,
            chargedTuitionMonths = SessionMonthCode.defaultAprilToMarchOrder,
            chargedTransportMonths = listOf("APR", "MAY", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC", "JAN", "FEB", "MAR"),
            tuitionByClassAndMonth = mapOf("5" to SessionMonthCode.defaultAprilToMarchOrder.associateWith { 1200 }),
            examFees = listOf(
                ExamFeeHeadConfig(FeeHeadType.EXAM_UT1.key, "JUL", mapOf("5" to 350)),
                ExamFeeHeadConfig(FeeHeadType.EXAM_HY.key, "OCT", mapOf("5" to 500)),
                ExamFeeHeadConfig(FeeHeadType.EXAM_UT2.key, "DEC", mapOf("5" to 350)),
                ExamFeeHeadConfig(FeeHeadType.EXAM_YEARLY.key, "FEB", mapOf("5" to 600))
            ),
            maxConcessionPercentWithoutAdminApproval = 20
        )
        val override = StudentFeeOverride(
            id = StudentFeeOverride.makeDocId(schoolDocId, session, studentDocId),
            schoolId = schoolDocId,
            session = session,
            studentId = studentDocId,
            studentName = student.name,
            cellOverrides = mapOf("MAY|TUITION" to 1000),
            remark = "Summer concession",
            previousSessionDueAmount = 800,
            previousSessionDueLabel = "2025-26 Arrears"
        )
        val issuedReceipt = FeeReceiptRecord(
            id = "rcp_1",
            schoolId = schoolDocId,
            session = session,
            receiptNumber = "NV-A1-0001",
            deviceNodeCode = "A1",
            sequenceNo = 1,
            receiptDateIso = "2026-04-12",
            studentId = studentDocId,
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TUITION",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition Fee (Apr)",
                    unitPrice = 1200,
                    lineGrossAmount = 1200,
                    concessionAllocated = 100,
                    netPayableOnLine = 1100,
                    paidAllocated = 1100,
                    balanceDueAfterLine = 0
                ),
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TRANSPORT",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TRANSPORT.key,
                    title = "Transport Fee (Apr)",
                    unitPrice = 450,
                    lineGrossAmount = 450,
                    concessionAllocated = 0,
                    netPayableOnLine = 450,
                    paidAllocated = 450,
                    balanceDueAfterLine = 0
                )
            ),
            totalBeforeConcession = 1650,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 100,
            concessionRemark = "Sibling waiver",
            concessionGivenByName = "Accountant",
            netPayableAmount = 1550,
            amountPaid = 1550,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            receivedByUid = "u1",
            receivedByName = "Admin",
            issuedAtMs = 1_712_900_000_000L
        )

        val uiState = SchoolUiState(
            isInitialized = true,
            phase10HindiLabels = false,
            schools = listOf(SchoolEntity(id = schoolId, name = "North Valley School")),
            schoolDocIdByLongId = mapOf(schoolId to schoolDocId),
            schoolRecordsByDocId = mapOf(
                schoolDocId to CloudSchoolRecord(
                    docId = schoolDocId,
                    stableId = schoolId,
                    name = "North Valley School",
                    address = "",
                    mobile = "",
                    email = "",
                    logoBase64 = "",
                    active = true,
                    classGroups = emptyList(),
                    classes = emptyList()
                )
            ),
            activeOrg = CloudOrganisation(id = "org1", name = "North Valley Trust", code = "NVT1"),
            currentMember = CloudMember(
                id = "m1",
                uid = "u1",
                name = "Admin",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            allStudents = listOf(student),
            studentDocIdByLongId = mapOf(student.id to studentDocId),
            transportRoutes = listOf(route),
            feeStructures = listOf(structure),
            studentFeeOverrides = listOf(override),
            feeReceipts = listOf(issuedReceipt)
        )

        val expectedAccount = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = student,
            studentDocId = studentDocId,
            override = override,
            receiptsForStudent = listOf(issuedReceipt),
            routes = listOf(route)
        )
        // Expected math check:
        // Prev = 800
        // Tuition = 1200 * 11 + 1000 (MAY override) = 14200
        // Transport = 450 * 11 = 4950
        // Exams = 350 + 500 + 350 + 600 = 1800
        // Total scheduled = 21750; Paid = 1550; Concession = 100; Remaining = 20100
        assertEquals(21750, expectedAccount.totalScheduledFee)
        assertEquals(1550, expectedAccount.totalPaidOnGrid)
        assertEquals(20100, expectedAccount.totalRemainingDue)

        val mayTuitionCell = expectedAccount.allCells.first { it.cellKey == "MAY|TUITION" }
        val expectedDraft = FeeCollectionEngine.computePaymentDraft(
            selectedGridCells = listOf(mayTuitionCell),
            selectedOptionalItems = emptyList(),
            customCharges = emptyList(),
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT
        )
        assertEquals(1000, expectedDraft.netPayableAmount)

        composeRule.setContent {
            SchoolAppTheme(liquidGlass = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    FeeCollectAndAccountContent(
                        uiState = uiState,
                        currentUserId = "u1",
                        preselectedStudent = student
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Key numbers on summary card match engine output
        composeRule.onNodeWithText(formatIndianRupees(expectedAccount.totalRemainingDue)).assertIsDisplayed()
        composeRule.onNodeWithText(formatIndianRupees(expectedAccount.totalPaidOnGrid)).assertIsDisplayed()
        composeRule.onNodeWithText(formatIndianRupees(expectedAccount.totalScheduledFee)).assertIsDisplayed()

        // 2. Tick MAY|TUITION cell -> sticky action bar reflects exact draft calculation
        composeRule.onNode(scrollToIndexMatcher)
            .performScrollToNode(hasTestTag("fee_grid_cell_MAY|TUITION"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_grid_cell_MAY|TUITION").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fee_issue_receipt_button")
            .assertIsDisplayed()
            .assert(hasText("Save & Issue Receipt (${formatIndianRupees(expectedDraft.amountPaid)})", substring = true))
        composeRule.onNodeWithTag("sticky_glass_action_bar")
            .assert(hasAnyDescendant(hasText(formatIndianRupees(expectedDraft.netPayableAmount))))

        // 3. Scroll to receipt history -> issued receipt amount matches engine record
        composeRule.onNode(scrollToIndexMatcher)
            .performScrollToNode(hasTestTag("fee_receipt_card_${issuedReceipt.receiptNumber}"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_receipt_card_${issuedReceipt.receiptNumber}")
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("${formatIndianRupees(issuedReceipt.amountPaid)} (${issuedReceipt.paymentMode.label})")))
    }

    @Test
    fun cashBookTodayAndMonthAndClosing_displayExactEngineBalances() {
        val schoolDocId = "sch_north"
        val dateIso = "2026-11-18"
        val settings = CashBookSettingsConfig(
            id = CashBookSettingsConfig.makeDocId(schoolDocId),
            schoolId = schoolDocId,
            defaultOpeningBalanceRs = 2500
        )
        val priorClosing = CashBookDayClosingRecord(
            id = CashBookDayClosingRecord.makeDocId(schoolDocId, "2026-11-17"),
            schoolId = schoolDocId,
            dateIso = "2026-11-17",
            openingCashBalance = 2000,
            cashInTotal = 1500,
            cashOutTotal = 300,
            expectedClosingCash = 3200,
            countedCash = 3250,
            cashDifference = 50
        )
        val receipts = listOf(
            FeeReceiptRecord(
                id = "r1", schoolId = schoolDocId, session = "2026-2027", receiptNumber = "NV-1",
                deviceNodeCode = "A1", sequenceNo = 1, receiptDateIso = dateIso, studentId = "s1",
                studentName = "Ananya", studentAdmNo = "A1", fatherName = "Father", className = "3",
                section = "A", rollNo = 1, lineItems = emptyList(), totalBeforeConcession = 1800,
                concessionMode = ConcessionMode.NONE, concessionScope = ConcessionScope.WHOLE_RECEIPT,
                netPayableAmount = 1800, amountPaid = 1800, balanceDueOnReceipt = 0,
                paymentMode = PaymentMode.CASH, receivedByUid = "u1", receivedByName = "Admin", issuedAtMs = 100L
            ),
            FeeReceiptRecord(
                id = "r2", schoolId = schoolDocId, session = "2026-2027", receiptNumber = "NV-2",
                deviceNodeCode = "A1", sequenceNo = 2, receiptDateIso = dateIso, studentId = "s2",
                studentName = "Rohan", studentAdmNo = "A2", fatherName = "Father", className = "4",
                section = "A", rollNo = 2, lineItems = emptyList(), totalBeforeConcession = 2400,
                concessionMode = ConcessionMode.NONE, concessionScope = ConcessionScope.WHOLE_RECEIPT,
                netPayableAmount = 2400, amountPaid = 2400, balanceDueOnReceipt = 0,
                paymentMode = PaymentMode.UPI, receivedByUid = "u1", receivedByName = "Admin", issuedAtMs = 200L
            ),
            // Cancelled receipt must not be counted
            FeeReceiptRecord(
                id = "r3", schoolId = schoolDocId, session = "2026-2027", receiptNumber = "NV-3",
                deviceNodeCode = "A1", sequenceNo = 3, receiptDateIso = dateIso, studentId = "s3",
                studentName = "Vikram", studentAdmNo = "A3", fatherName = "Father", className = "4",
                section = "A", rollNo = 3, lineItems = emptyList(), totalBeforeConcession = 999,
                concessionMode = ConcessionMode.NONE, concessionScope = ConcessionScope.WHOLE_RECEIPT,
                netPayableAmount = 999, amountPaid = 999, balanceDueOnReceipt = 0,
                paymentMode = PaymentMode.CASH, status = FeeReceiptStatus.CANCELLED,
                receivedByUid = "u1", receivedByName = "Admin", issuedAtMs = 300L
            )
        )
        val entries = listOf(
            CashBookEntryRecord(
                id = "e1", schoolId = schoolDocId, dateIso = dateIso,
                entryType = CashBookEntryType.OTHER_INCOME, category = "Admission Form Sale",
                amount = 500, paymentMode = PaymentMode.CASH, createdAtMs = 400L
            ),
            CashBookEntryRecord(
                id = "e2", schoolId = schoolDocId, dateIso = dateIso,
                entryType = CashBookEntryType.EXPENSE, category = "Electricity",
                amount = 1150, paymentMode = PaymentMode.CASH, createdAtMs = 500L
            ),
            CashBookEntryRecord(
                id = "e3", schoolId = schoolDocId, dateIso = dateIso,
                entryType = CashBookEntryType.EXPENSE, category = "Repairs",
                amount = 600, paymentMode = PaymentMode.CASH, status = CashBookEntryStatus.CANCELLED,
                cancelReason = "Duplicate", createdAtMs = 600L
            )
        )

        val expectedDay = CashBookEngine.computeDaySummary(
            schoolId = schoolDocId,
            dateIso = dateIso,
            feeReceipts = receipts,
            entries = entries,
            dayClosings = listOf(priorClosing),
            settings = settings
        )
        val expectedMonth = CashBookEngine.computeMonthSummary(
            schoolId = schoolDocId,
            yearMonth = "2026-11",
            feeReceipts = receipts,
            entries = entries
        )

        // Expected day figures:
        // Opening = 3250, Fee In = 4200 (1800+2400), Other In = 500 -> Money In = 4700
        // Money Out = 1150 -> Closing Balance = 3250 + 4700 - 1150 = 6800
        // Cash In = 1800 + 500 = 2300, Cash Out = 1150 -> Expected Cash = 3250 + 2300 - 1150 = 4400
        assertEquals(6800, expectedDay.closingBalance)
        assertEquals(4700, expectedDay.totalMoneyIn)
        assertEquals(1150, expectedDay.totalMoneyOut)
        assertEquals(4400, expectedDay.expectedClosingCash)
        assertEquals(3550, expectedMonth.netMonthBalance)

        var tabIdx by mutableStateOf(0)
        composeRule.setContent {
            SchoolAppTheme(liquidGlass = true) {
                when (tabIdx) {
                    0 -> CashBookTodayTab(
                        selectedDateIso = dateIso,
                        onShiftDate = {},
                        onResetToday = {},
                        daySummary = expectedDay,
                        deletedUserUids = emptySet(),
                        isHindi = false,
                        canEdit = true,
                        onAddExpense = {},
                        onAddOtherIncome = {},
                        onEditEntry = {},
                        onCancelEntry = {},
                        onViewPhoto = {}
                    )
                    1 -> CashBookMonthTab(
                        selectedYearMonth = "2026-11",
                        onShiftMonth = {},
                        monthSummary = expectedMonth,
                        isHindi = false
                    )
                    else -> DayClosingTabContent(
                        selectedDateIso = dateIso,
                        onShiftDate = {},
                        daySummary = expectedDay,
                        isHindi = false,
                        canEdit = true,
                        onSaveClosing = { _, _, _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Today Tab
        composeRule.onNodeWithTag("cashbook_closing_balance_value").assertTextEquals(formatIndianRupees(expectedDay.closingBalance))
        composeRule.onNodeWithTag("cashbook_money_in_value").assert(hasAnyDescendant(hasText(formatIndianRupees(expectedDay.totalMoneyIn))))
        composeRule.onNodeWithTag("cashbook_money_out_value").assert(hasAnyDescendant(hasText(formatIndianRupees(expectedDay.totalMoneyOut))))
        composeRule.onNodeWithText(
            "Opening: ${formatIndianRupees(expectedDay.openingBalance)} • Expected Cash: ${formatIndianRupees(expectedDay.expectedClosingCash)}"
        ).assertIsDisplayed()

        // 2. Month Tab
        tabIdx = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cashbook_month_net_balance_value").assertTextEquals(formatIndianRupees(expectedMonth.netMonthBalance))

        // 3. Day Closing Tab
        tabIdx = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cashbook_expected_closing_value").assertTextEquals(formatIndianRupees(expectedDay.expectedClosingCash))
    }

    @Test
    fun staffSalaryMonthlySheet_displaysExactEngineNetPaidPendingAndBreakdowns() {
        val schoolDocId = "sch_north"
        val ym = "2026-11"
        val rules = SalaryRuleConfig(
            id = SalaryRuleConfig.defaultdocId(schoolDocId),
            schoolId = schoolDocId,
            perDayBasis = SalaryPerDayBasis.FIXED_30_DAYS,
            freeLeavesPerMonth = 1,
            halfDayAbsenceWeight = 0.5,
            halfDayConsumesFreeLeave = true,
            lateDaysPerHalfDayPenalty = 3
        )
        val profile1 = StaffSalaryProfileRecord(
            id = StaffSalaryProfileRecord.docIdForStaff("st_1"),
            staffId = "st_1",
            staffName = "Meera Nair",
            designation = "Senior Teacher",
            basicMonthlySalaryRs = 30000,
            allowances = listOf(SalaryComponentItem("hra", "HRA", 3000)),
            fixedDeductions = listOf(SalaryComponentItem("pf", "PF", 1800))
        )
        val profile2 = StaffSalaryProfileRecord(
            id = StaffSalaryProfileRecord.docIdForStaff("st_2"),
            staffId = "st_2",
            staffName = "Arjun Verma",
            designation = "Office Staff",
            basicMonthlySalaryRs = 18000,
            allowances = listOf(SalaryComponentItem("conv", "Conveyance", 1500)),
            fixedDeductions = listOf(SalaryComponentItem("pt", "PT", 200))
        )
        val advances = listOf(
            StaffSalaryAdvanceRecord(
                id = "adv_1",
                schoolId = schoolDocId,
                staffId = "st_1",
                staffName = "Meera Nair",
                advanceDateIso = "2026-10-05",
                principalAmountRs = 10000,
                monthlyInstalmentRs = 2000,
                repaidAmountRs = 2000
            )
        )
        val res1 = StaffSalaryEngine.computeMonthlySalary(
            schoolId = schoolDocId,
            yearMonth = ym,
            profile = profile1,
            ruleConfig = rules,
            attendanceCounts = PulledStaffAttendanceCounts(26, presentDays = 23, absentDays = 1, onLeaveDays = 1, halfDays = 1, lateDays = 3),
            activeAdvances = advances,
            nowMs = 1000L
        )
        val res2 = StaffSalaryEngine.computeMonthlySalary(
            schoolId = schoolDocId,
            yearMonth = ym,
            profile = profile2,
            ruleConfig = rules,
            attendanceCounts = PulledStaffAttendanceCounts(26, presentDays = 25, absentDays = 0, onLeaveDays = 1, halfDays = 0, lateDays = 0),
            activeAdvances = advances,
            existingRecord = SalaryMonthlyRecord(
                id = SalaryMonthlyRecord.docIdFor(schoolDocId, ym, "st_2"),
                schoolId = schoolDocId,
                yearMonth = ym,
                staffId = "st_2",
                staffName = "Arjun Verma",
                status = SalaryPaymentStatus.PAID,
                paidDateIso = "2026-11-30",
                paymentMode = PaymentMode.UPI
            ),
            nowMs = 1000L
        )
        val records = listOf(res1.record, res2.record)
        val expectedTotalNet = records.sumOf { it.netPayableRs }
        val expectedTotalPaid = records.filter { it.status == SalaryPaymentStatus.PAID }.sumOf { it.netPayableRs }
        val expectedTotalPending = (expectedTotalNet - expectedTotalPaid).coerceAtLeast(0)

        composeRule.setContent {
            SchoolAppTheme(liquidGlass = true) {
                MonthlySalarySheetTab(
                    isHindi = false,
                    canEdit = true,
                    isOwner = true,
                    selectedYearMonth = ym,
                    onChangeYearMonth = {},
                    isMonthLocked = false,
                    ruleConfig = rules,
                    records = records,
                    profilesCount = 2,
                    entityLookup = EntityLookup.EMPTY,
                    onPullAndCompute = {},
                    onToggleLockClick = {},
                    onEditRulesClick = {},
                    onGoToSetupClick = {},
                    onAdjustRecord = {},
                    onMarkPaidRecord = {},
                    onPrintSlip = { _, _ -> },
                    onPrintMonthSummary = {},
                    onExportCsv = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("salary_total_net_value").assertTextEquals(formatIndianRupees(expectedTotalNet))
        composeRule.onNodeWithTag("salary_total_paid_metric").assert(hasAnyDescendant(hasText(formatIndianRupees(expectedTotalPaid))))
        composeRule.onNodeWithTag("salary_total_pending_metric").assert(hasAnyDescendant(hasText(formatIndianRupees(expectedTotalPending))))

        // Check staff card #1
        composeRule.onNode(scrollToIndexMatcher).performScrollToNode(hasTestTag("salary_net_value_st_1"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("salary_net_value_st_1").assertTextEquals("Net Salary: ${formatIndianRupees(res1.record.netPayableRs)}")

        // Check staff card #2
        composeRule.onNode(scrollToIndexMatcher).performScrollToNode(hasTestTag("salary_net_value_st_2"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("salary_net_value_st_2").assertTextEquals("Net Salary: ${formatIndianRupees(res2.record.netPayableRs)}")
    }

    @Test
    fun transportDuesTab_displaysExactEngineDuesExpectedAndCollected() {
        val schoolId = 1L
        val schoolDocId = "sch_north"
        val session = "2026-2027"
        val activeMonth = currentSessionMonthCode()

        val route = TransportRouteRecord(
            id = "rt_east",
            schoolId = schoolDocId,
            routeName = "East Express",
            monthlyFeeRs = 900,
            pickupOnlyFeeRs = 600,
            stops = listOf(TransportStop("sp_gate", "Market Gate", monthlyFeeRs = 900, pickupOnlyFeeRs = 600))
        )
        val stu1 = StudentEntity(
            id = 1L, schoolId = schoolId, session = session, admNo = "T-01",
            name = "Riya Sen", fatherName = "Kamal", motherName = "Neha", dob = "2014-01-01",
            mobile = "9876543201", address = "A", className = "6", section = "A", rollNo = 1,
            usesTransport = true, transportRouteId = "rt_east", transportRouteName = "East Express - Market Gate",
            transportStopId = "sp_gate", transportStopName = "Market Gate",
            transportTripType = TransportTripType.BOTH_WAYS.wireValue,
            transportMonthlyAmount = 900, transportStartMonth = "APR"
        )
        val stu2 = StudentEntity(
            id = 2L, schoolId = schoolId, session = session, admNo = "T-02",
            name = "Kabir Das", fatherName = "Suresh", motherName = "Anita", dob = "2014-03-11",
            mobile = "9876543202", address = "B", className = "6", section = "A", rollNo = 2,
            usesTransport = true, transportRouteId = "rt_east", transportRouteName = "East Express - Market Gate",
            transportStopId = "sp_gate", transportStopName = "Market Gate",
            transportTripType = TransportTripType.PICKUP_ONLY.wireValue,
            transportMonthlyAmount = 600, transportStartMonth = "APR"
        )
        val structure = FeeStructureConfig(
            id = FeeStructureConfig.makeDocId(schoolDocId, session),
            schoolId = schoolDocId,
            session = session
        )
        val receipts = listOf(
            FeeReceiptRecord(
                id = "tr_rcp_1", schoolId = schoolDocId, session = session, receiptNumber = "NV-T1",
                deviceNodeCode = "A1", sequenceNo = 1, receiptDateIso = "2026-04-10",
                studentId = "doc_stu_2", studentName = stu2.name, studentAdmNo = stu2.admNo,
                fatherName = stu2.fatherName, className = stu2.className, section = stu2.section, rollNo = stu2.rollNo,
                lineItems = listOf(
                    FeeReceiptLineItem(
                        lineId = "CELL_${activeMonth}_TRANSPORT",
                        lineType = FeeLineItemType.GRID_CELL,
                        monthCode = activeMonth,
                        headKey = FeeHeadType.TRANSPORT.key,
                        title = "Transport ($activeMonth)",
                        unitPrice = 600,
                        lineGrossAmount = 600,
                        netPayableOnLine = 250,
                        paidAllocated = 250,
                        balanceDueAfterLine = 350
                    )
                ),
                totalBeforeConcession = 250,
                concessionMode = ConcessionMode.NONE,
                concessionScope = ConcessionScope.WHOLE_RECEIPT,
                netPayableAmount = 250,
                amountPaid = 250,
                balanceDueOnReceipt = 0,
                paymentMode = PaymentMode.CASH,
                receivedByUid = "u1",
                receivedByName = "Admin",
                issuedAtMs = 500L
            )
        )
        val studentsWithDocIds = listOf("doc_stu_1" to stu1, "doc_stu_2" to stu2)
        val expectedSummary = TransportEngine.computeTransportDuesForMonth(
            monthCode = activeMonth,
            studentsWithDocIds = studentsWithDocIds,
            routes = listOf(route),
            structure = structure,
            overridesByStudentDocId = emptyMap(),
            receipts = receipts
        )
        val expectedSchoolSummary = TransportEngine.computeSchoolTransportSummary(
            routes = listOf(route),
            students = listOf(stu1, stu2)
        )

        assertEquals(1500, expectedSummary.totalExpectedRs)
        assertEquals(250, expectedSummary.totalCollectedRs)
        assertEquals(1250, expectedSummary.totalDueRs)

        composeRule.setContent {
            SchoolAppTheme(liquidGlass = true) {
                TransportDuesTab(
                    isHindi = false,
                    canViewFees = true,
                    allRoutesForSchool = listOf(route),
                    studentsWithDocIds = studentsWithDocIds,
                    schoolSummary = expectedSchoolSummary,
                    classNames = listOf("6"),
                    structure = structure,
                    overridesByStudentDocId = emptyMap(),
                    receipts = receipts,
                    onJumpToNeedsAttentionStudents = {},
                    onOpenSendQueueForTransportDues = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("transport_dues_total_value").assertTextEquals(formatIndianRupees(expectedSummary.totalDueRs))
        composeRule.onNodeWithTag("transport_dues_expected_value").assert(hasAnyDescendant(hasText(formatIndianRupees(expectedSummary.totalExpectedRs))))
        composeRule.onNodeWithTag("transport_dues_collected_value").assert(hasAnyDescendant(hasText(formatIndianRupees(expectedSummary.totalCollectedRs))))

        // Verify individual row amounts match engine rows
        expectedSummary.rows.forEach { row ->
            val formattedDue = formatIndianRupees(row.dueRs)
            composeRule.onNode(scrollToIndexMatcher).performScrollToNode(hasText(formattedDue))
            composeRule.waitForIdle()
            composeRule.onNodeWithText(formattedDue).assertIsDisplayed()
        }
    }
}
