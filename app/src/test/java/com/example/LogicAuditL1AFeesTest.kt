package com.example

import com.example.data.StudentEntity
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionPolicySpec
import com.example.domain.ConcessionScope
import com.example.domain.ConcessionTypeSpec
import com.example.domain.DiscountStackingMode
import com.example.domain.ExamFeeHeadConfig
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeePolicyConfig
import com.example.domain.FeePolicyEngine
import com.example.domain.FeePolicyInputLine
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.FeeRoundingMode
import com.example.domain.FeeSiblingGroupEngine
import com.example.domain.FeeStructureConfig
import com.example.domain.InstallmentPartSpec
import com.example.domain.InstallmentPlanSpec
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFineCapMode
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OneTimeFeeHeadSpec
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.PolicyDiscountValueMode
import com.example.domain.ReceiptPolicySnapshot
import com.example.domain.ReceiptSequenceAllocator
import com.example.domain.SessionTransitionEngine
import com.example.domain.SiblingDetectionMode
import com.example.domain.SiblingDiscountPolicySpec
import com.example.domain.SiblingDiscountTier
import com.example.domain.StockCatalogEngine
import com.example.domain.StockEngine
import com.example.domain.StockItem
import com.example.domain.StockMoneyFormat
import com.example.domain.StockTransactionRecord
import com.example.domain.StockTransactionType
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentLifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * TASK L1-A — Area A regression & property tests covering:
 * Fees calculation order, paise/integer arithmetic, rounding, installments, late fines,
 * partial payments, cancellations, receipt sequence concurrency, sibling group symmetry,
 * CashBook totals, Dues reconciliation, rollover, LEFT/re-admitted handling, and Stock valuation.
 */
class LogicAuditL1AFeesTest {

    private val schoolId = "sch_l1a"
    private val session = "2026-2027"

    private fun makeOwner(): MemberAccessProfile = MemberAccessProfile(
        uid = "owner_l1a",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    private fun makeStructure(): FeeStructureConfig = FeeStructureConfig(
        id = FeeStructureConfig.makeDocId(schoolId, session),
        schoolId = schoolId,
        session = session,
        monthOrder = listOf("APR", "MAY", "JUN", "JUL"),
        chargedTuitionMonths = listOf("APR", "MAY", "JUN", "JUL"),
        chargedTransportMonths = listOf("APR", "MAY", "JUN", "JUL"),
        tuitionByClassAndMonth = mapOf(
            "3rd" to mapOf("APR" to 1000, "MAY" to 1000, "JUN" to 1000, "JUL" to 1000),
            "5th" to mapOf("APR" to 1200, "MAY" to 1200, "JUN" to 1200, "JUL" to 1200)
        ),
        examFees = listOf(
            ExamFeeHeadConfig(FeeHeadType.EXAM_UT1.key, "JUL", mapOf("3rd" to 250, "5th" to 300))
        ),
        optionalCatalogue = listOf(OptionalFeeCatalogueItem("cat_tie", "School Tie", 150, openingStock = 10)),
        maxConcessionPercentWithoutAdminApproval = 20,
        messageTemplates = FeeMessageTemplates()
    )

    private fun makeStudent(
        id: Long = 1L,
        admNo: String = "ADM-101",
        name: String = "Aarav Sharma",
        className: String = "3rd",
        siblingGroupId: String = "",
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = ""
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = admNo,
        name = name,
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "12-04-2017",
        mobile = "9876543210",
        address = "12 Station Road",
        className = className,
        section = "A",
        rollNo = id.toInt(),
        siblingGroupId = siblingGroupId,
        status = status,
        leftDate = leftDate
    )

    private fun makeReceipt(
        id: String,
        seq: Int,
        dateIso: String,
        studentId: String,
        student: StudentEntity,
        lineItems: List<FeeReceiptLineItem>,
        totalBeforeConcession: Int,
        concessionAmount: Int = 0,
        netPayable: Int,
        amountPaid: Int,
        balanceDue: Int,
        status: FeeReceiptStatus = FeeReceiptStatus.ISSUED,
        policySnapshot: ReceiptPolicySnapshot? = null
    ): FeeReceiptRecord = FeeReceiptRecord(
        id = id,
        schoolId = schoolId,
        session = session,
        receiptNumber = FeeCollectionEngine.formatReceiptNumber(session, "A1", seq),
        deviceNodeCode = "A1",
        sequenceNo = seq,
        receiptDateIso = dateIso,
        studentId = studentId,
        studentName = student.name,
        studentAdmNo = student.admNo,
        fatherName = student.fatherName,
        className = student.className,
        section = student.section,
        rollNo = student.rollNo,
        lineItems = lineItems,
        totalBeforeConcession = totalBeforeConcession,
        concessionMode = if (concessionAmount > 0) ConcessionMode.RUPEES else ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionAmount = concessionAmount,
        netPayableAmount = netPayable,
        amountPaid = amountPaid,
        balanceDueOnReceipt = balanceDue,
        paymentMode = PaymentMode.CASH,
        status = status,
        receivedByUid = "u1",
        receivedByName = "Fee Clerk",
        issuedAtMs = 1_776_000_000_000L + seq,
        policySnapshot = policySnapshot
    )

    @Test
    fun a1_previousSessionDueLateFineIsNeverDoubleCounted() {
        val student = makeStudent(id = 10L)
        val prevOverride = StudentFeeOverride(
            id = "ovr_10",
            schoolId = schoolId,
            session = session,
            studentId = "stu_10",
            previousSessionDueAmount = 1000
        )
        val structure = makeStructure().copy(
            chargedTuitionMonths = emptyList(),
            tuitionByClassAndMonth = emptyMap(),
            examFees = emptyList()
        )
        val account = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = student,
            studentDocId = "stu_10",
            override = prevOverride,
            receiptsForStudent = emptyList()
        )
        assertEquals(1000, account.totalRemainingDue)
        assertNotNull(account.previousSessionDueCell)
        assertTrue(account.allCells.any { it.cellKey == account.previousSessionDueCell!!.cellKey })

        val policy = FeePolicyConfig.allOff(schoolId).copy(
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                defaultDueDayOfMonth = 10,
                graceDays = 0,
                mode = LateFineMode.FLAT_ONCE,
                amountPaise = 10_000L // ₹100 flat fine per overdue cell
            )
        )

        val overdueFinePaise = FeePolicyEngine.computeAccountOverdueLateFinePaise(
            policy = policy,
            student = student,
            session = session,
            account = account,
            todayIso = "2026-05-01"
        )
        // Must be ₹100 (10_000p) once — NOT ₹200 (20_000p) from double-counting previousSessionDueCell!
        assertEquals(10_000L, overdueFinePaise)
    }

    @Test
    fun a2_installmentScheduleSumEqualsTotalAndIncludesGridConcessions() {
        // Total scheduled = ₹1000 (1 month tuition) split 3333 / 3333 / 3334 with UNSORTED parts
        val structure = makeStructure().copy(
            monthOrder = listOf("APR"),
            chargedTuitionMonths = listOf("APR"),
            tuitionByClassAndMonth = mapOf("3rd" to mapOf("APR" to 1000)),
            examFees = emptyList()
        )
        val student = makeStudent(id = 20L)
        // Student got ₹200 concession and paid ₹300 cash on APR => ₹500 settled, ₹500 due
        val receipt = makeReceipt(
            id = "rcp_a2",
            seq = 1,
            dateIso = "2026-04-05",
            studentId = "stu_20",
            student = student,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TUITION",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition (Apr)",
                    quantity = 1,
                    unitPrice = 1000,
                    lineGrossAmount = 1000,
                    concessionAllocated = 200,
                    netPayableOnLine = 800,
                    paidAllocated = 300,
                    balanceDueAfterLine = 500
                )
            ),
            totalBeforeConcession = 1000,
            concessionAmount = 200,
            netPayable = 800,
            amountPaid = 300,
            balanceDue = 500
        )
        val account = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = student,
            studentDocId = "stu_20",
            override = null,
            receiptsForStudent = listOf(receipt)
        )

        val unsortedPlan = InstallmentPlanSpec(
            id = "plan_3",
            name = "3 Equal Parts",
            parts = listOf(
                InstallmentPartSpec(partIndex = 3, label = "Part 3", dueDateIso = "2026-10-10", shareBps = 3334),
                InstallmentPartSpec(partIndex = 1, label = "Part 1", dueDateIso = "2026-04-10", shareBps = 3333),
                InstallmentPartSpec(partIndex = 2, label = "Part 2", dueDateIso = "2026-07-10", shareBps = 3333)
            )
        )
        val policy = FeePolicyConfig.allOff(schoolId).copy(
            roundingMode = FeeRoundingMode.NEAREST,
            installmentPolicy = InstallmentPolicySpec(
                enabled = true,
                plans = listOf(unsortedPlan),
                classPlanAssignments = mapOf("3rd" to "plan_3")
            )
        )

        val parts = FeePolicyEngine.computeInstallmentSchedule(
            policy = policy,
            student = student,
            studentDocId = "stu_20",
            account = account,
            asOfDateIso = "2026-04-06"
        )
        assertEquals(3, parts.size)
        // Must be sorted by partIndex and sum EXACTLY to ₹1000 (100_000 paise), NOT ₹999!
        assertEquals(listOf(1, 2, 3), parts.map { it.partIndex })
        assertEquals(100_000L, parts.sumOf { it.scheduledPaise })
        assertEquals(listOf(33_300L, 33_300L, 33_400L), parts.map { it.scheduledPaise })
        // Settled pool must include BOTH paid (₹300) AND concession (₹200) = ₹500 (50_000p)
        assertEquals(50_000L, parts.sumOf { it.paidPaise })
        assertEquals(50_000L, parts.sumOf { it.remainingDuePaise })
    }

    @Test
    fun a3_manualConcessionAppliedBeforeLateFineAndFlatDiscountReconcilesRemainder() {
        val student = makeStudent(id = 30L)
        val flatPolicy = FeePolicyConfig.allOff(schoolId).copy(
            roundingMode = FeeRoundingMode.NEAREST,
            concessionPolicy = ConcessionPolicySpec(
                enabled = true,
                maxDiscountCapPercent = 100,
                types = listOf(
                    ConcessionTypeSpec(
                        id = "flat_100",
                        name = "Flat Relief",
                        mode = PolicyDiscountValueMode.FLAT_PAISE,
                        flatAmountPaise = 10_000L // ₹100 flat across 3 equal lines
                    )
                )
            ),
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                defaultDueDayOfMonth = 10,
                graceDays = 0,
                mode = LateFineMode.PERCENT_PER_MONTH,
                percentBps = 1_000 // 10%
            )
        )
        val override = StudentFeeOverride(
            id = "ovr_30",
            schoolId = schoolId,
            session = session,
            studentId = "stu_30",
            concessionTypeId = "flat_100"
        )
        val threeEqualLines = listOf(
            FeePolicyInputLine("L1", FeeHeadType.TUITION.key, "Apr", "APR", 100_000L, "2026-04-10"),
            FeePolicyInputLine("L2", FeeHeadType.TUITION.key, "May", "MAY", 100_000L, "2026-05-10"),
            FeePolicyInputLine("L3", FeeHeadType.TUITION.key, "Jun", "JUN", 100_000L, "2026-06-10")
        )

        // (1) Flat ₹100 across 3 equal lines must reconcile to EXACTLY ₹100 (10_000p), not ₹99 (9_900p)
        val flatRes = FeePolicyEngine.evaluateFeeCalculation(
            policy = flatPolicy,
            student = student,
            studentDocId = "stu_30",
            session = session,
            asOfDateIso = "2026-04-05",
            inputLines = threeEqualLines,
            override = override
        )
        assertEquals(10_000L, flatRes.scholarshipConcessionTotalPaise)
        assertEquals(290_000L, flatRes.netFeeBeforeFinePaise)

        // (2) Full manual concession on overdue line must result in ZERO late fine (concession before late fine)
        val singleOverdue = listOf(
            FeePolicyInputLine("L1", FeeHeadType.TUITION.key, "Apr", "APR", 100_000L, "2026-04-10")
        )
        val policyFineOnly = FeePolicyConfig.allOff(schoolId).copy(
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                defaultDueDayOfMonth = 10,
                graceDays = 0,
                mode = LateFineMode.PERCENT_PER_MONTH,
                percentBps = 1_000 // 10%
            )
        )
        val fullManualRes = FeePolicyEngine.evaluateFeeCalculation(
            policy = policyFineOnly,
            student = student,
            studentDocId = "stu_30",
            session = session,
            asOfDateIso = "2026-04-25",
            inputLines = singleOverdue,
            manualReceiptConcessionPaise = 100_000L
        )
        assertEquals(0L, fullManualRes.netFeeBeforeFinePaise)
        assertEquals(0L, fullManualRes.lateFineComputedPaise)
        assertEquals(0L, fullManualRes.netPayableTotalPaise)

        // (3) Half manual concession (₹500 off ₹1000) -> 10% fine applies to remaining ₹500 = ₹50 (5_000p), not ₹100!
        val halfManualRes = FeePolicyEngine.evaluateFeeCalculation(
            policy = policyFineOnly,
            student = student,
            studentDocId = "stu_30",
            session = session,
            asOfDateIso = "2026-04-25",
            inputLines = singleOverdue,
            manualReceiptConcessionPaise = 50_000L
        )
        assertEquals(50_000L, halfManualRes.netFeeBeforeFinePaise)
        assertEquals(5_000L, halfManualRes.lateFineComputedPaise)
        assertEquals(55_000L, halfManualRes.netPayableTotalPaise)
    }

    @Test
    fun a4_paymentDraftUsesPureIntegerMathAndPreservesExactLineSums() {
        val student = makeStudent(id = 40L)
        val structure = makeStructure().copy(
            monthOrder = listOf("APR", "MAY", "JUN"),
            chargedTuitionMonths = listOf("APR", "MAY", "JUN"),
            tuitionByClassAndMonth = mapOf("3rd" to mapOf("APR" to 100, "MAY" to 100, "JUN" to 1)),
            examFees = emptyList()
        )
        val account = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = student,
            studentDocId = "stu_40",
            override = null,
            receiptsForStudent = emptyList()
        )
        // Trailing cell is tiny (₹1), total gross = ₹201; proportional concession of ₹100 must still sum EXACTLY to ₹100
        val draft = FeeCollectionEngine.computePaymentDraft(
            selectedGridCells = account.allCells,
            selectedOptionalItems = emptyList(),
            customCharges = emptyList(),
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionInputValue = 100.0,
            concessionRemark = "Need based",
            actorMember = makeOwner()
        )
        assertNull(draft.validationError)
        assertEquals(100, draft.concessionAmount)
        assertEquals(100, draft.allocatedLines.sumOf { it.concessionAllocated })
        assertEquals(101, draft.netPayableAmount)
        assertEquals(101, draft.allocatedLines.sumOf { it.paidAllocated })
        assertTrue(draft.allocatedLines.all { it.concessionAllocated in 0..it.lineGrossAmount })

        // Negative amountPaidInput must ALWAYS be rejected even when netPayable == 0
        val negDraft = FeeCollectionEngine.computePaymentDraft(
            selectedGridCells = account.allCells,
            selectedOptionalItems = emptyList(),
            customCharges = emptyList(),
            concessionMode = ConcessionMode.PERCENTAGE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionInputValue = 100.0,
            concessionRemark = "Full waiver",
            amountPaidInput = -50,
            actorMember = makeOwner()
        )
        assertNotNull(negDraft.validationError)
        assertTrue(negDraft.validationError!!.contains("negative", ignoreCase = true))
    }

    @Test
    fun a5_concurrentReceiptSequenceReservationHasNoDuplicatesOrGaps() {
        val scope = "test_scope_l1a_concurrency"
        ReceiptSequenceAllocator.clearForTests(scope)
        val threadCount = 16
        val callsPerThread = 25
        val totalCalls = threadCount * callsPerThread
        val results = Collections.synchronizedList(mutableListOf<Int>())
        val startLatch = CountDownLatch(1)
        val doneLatch = CountDownLatch(threadCount)
        val pool = Executors.newFixedThreadPool(threadCount)
        try {
            repeat(threadCount) {
                pool.submit {
                    startLatch.await()
                    repeat(callsPerThread) {
                        val seq = ReceiptSequenceAllocator.reserveNextSequence(
                            scopeKey = scope,
                            persistedLastSeq = 5,
                            existingReceiptsMaxSeq = 10
                        )
                        results.add(seq)
                    }
                    doneLatch.countDown()
                }
            }
            startLatch.countDown()
            doneLatch.await()
        } finally {
            pool.shutdownNow()
            ReceiptSequenceAllocator.clearForTests(scope)
        }

        assertEquals(totalCalls, results.size)
        assertEquals(totalCalls, results.toSet().size) // Zero duplicates
        val sorted = results.sorted()
        assertEquals(11, sorted.first())
        assertEquals(10 + totalCalls, sorted.last()) // Zero gaps
    }

    @Test
    fun a6_stockOpeningBalanceNotDoubleCountedInWeightedAverageCost() {
        val item = StockItem(
            id = "item_book",
            schoolId = schoolId,
            categoryId = "cat_books",
            name = "Maths Textbook",
            sellingPricePaise = 25_000L, // ₹250
            defaultCostPaise = 10_000L // ₹100 default
        )
        val openTx = StockTransactionRecord(
            id = "tx_open",
            schoolId = schoolId,
            session = session,
            itemId = item.id,
            itemName = item.name,
            txType = StockTransactionType.OPENING_BALANCE,
            dateIso = "2026-04-01",
            quantityDelta = 10,
            unitCostPaise = 12_000L // ₹120 actual opening cost
        )
        val inTx = StockTransactionRecord(
            id = "tx_in",
            schoolId = schoolId,
            session = session,
            itemId = item.id,
            itemName = item.name,
            txType = StockTransactionType.STOCK_IN,
            dateIso = "2026-04-02",
            quantityDelta = 10,
            unitCostPaise = 18_000L // ₹180 purchase cost
        )

        val summaries = StockCatalogEngine.computeUnifiedSummaries(
            schoolId = schoolId,
            session = session,
            categories = emptyList(),
            stockItems = listOf(item),
            legacyCatalogue = emptyList(),
            transactions = listOf(openTx, inTx),
            feeReceipts = emptyList()
        )
        val summary = summaries.single()
        assertEquals(20, summary.currentStock)
        // Exact weighted average: (10 * 12_000 + 10 * 18_000) / 20 = 15_000p (₹150), NOT double-counted!
        assertEquals(15_000L, summary.weightedAvgCostPaise)
        assertEquals(300_000L, summary.valuationCostPaise)

        // Legacy StockEngine.computeStockSummary must also deduplicate duplicate clientRequestId retries
        val legacyCat = listOf(OptionalFeeCatalogueItem("leg_1", "Notebook", 50, openingStock = 10))
        val dupTx1 = StockTransactionRecord(
            id = "tx_a",
            schoolId = schoolId,
            session = session,
            itemId = "leg_1",
            itemName = "Notebook",
            txType = StockTransactionType.STOCK_IN,
            dateIso = "2026-04-03",
            quantityDelta = 5,
            clientRequestId = "req_same_1",
            createdAtMs = 100L
        )
        val dupTx2 = dupTx1.copy(id = "tx_b", createdAtMs = 200L)
        val legacySummary = StockEngine.computeStockSummary(
            schoolId = schoolId,
            session = session,
            catalogue = legacyCat,
            transactions = listOf(dupTx1, dupTx2),
            feeReceipts = emptyList()
        ).single()
        assertEquals(15, legacySummary.currentStock)
    }

    @Test
    fun a7_partialPaymentRegisterReportsOnlyActuallyCollectedFineAndCaution() {
        val student = makeStudent(id = 7L, admNo = "ADM-7", name = "Diya Verma")
        val partialReceipt = makeReceipt(
            id = "rcp_partial",
            seq = 9,
            dateIso = "2026-04-20",
            studentId = "stu_7",
            student = student,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TUITION",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition (Apr)",
                    quantity = 1,
                    unitPrice = 1000,
                    lineGrossAmount = 1000,
                    netPayableOnLine = 1000,
                    paidAllocated = 600,
                    balanceDueAfterLine = 400
                ),
                FeeReceiptLineItem(
                    lineId = "ONETIME_caution",
                    lineType = FeeLineItemType.ONE_TIME_ADMISSION,
                    monthCode = "ADM",
                    headKey = "${OneTimeFeeHeadSpec.ONE_TIME_HEAD_PREFIX}caution",
                    title = "Caution Money",
                    quantity = 1,
                    unitPrice = 1000,
                    lineGrossAmount = 1000,
                    netPayableOnLine = 1000,
                    paidAllocated = 0,
                    balanceDueAfterLine = 1000
                ),
                FeeReceiptLineItem(
                    lineId = "LATE_FINE_POLICY",
                    lineType = FeeLineItemType.LATE_FINE,
                    monthCode = "APR",
                    headKey = FeePolicyConfig.LATE_FINE_HEAD_KEY,
                    title = "Late Fine",
                    quantity = 1,
                    unitPrice = 100,
                    lineGrossAmount = 100,
                    netPayableOnLine = 100,
                    paidAllocated = 0,
                    balanceDueAfterLine = 100
                )
            ),
            totalBeforeConcession = 2100,
            netPayable = 2100,
            amountPaid = 600,
            balanceDue = 1500,
            policySnapshot = ReceiptPolicySnapshot(
                lateFineChargedPaise = 10_000L,
                refundableCautionPaise = 100_000L
            )
        )

        val reg = FeeReportsAndQueueEngine.buildDayCollectionRegister(
            receipts = listOf(partialReceipt),
            schoolId = schoolId,
            session = session,
            startDateIso = "2026-04-20",
            endDateIso = "2026-04-20"
        )
        assertEquals(600, reg.totalNetCollected)
        // Neither late fine nor caution money had any paidAllocated on this partial payment -> must be 0!
        assertEquals(0, reg.totalLateFineCollected)
        assertEquals(0, reg.totalRefundableCautionCollected)
    }

    @Test
    fun a8_siblingLinkingMergesGroupsSymmetricallyAndUnlinkCleansSoloGroup() {
        val s1 = makeStudent(id = 1L, name = "A1", siblingGroupId = "FAM-G1")
        val s2 = makeStudent(id = 2L, name = "A2", siblingGroupId = "FAM-G1")
        val s3 = makeStudent(id = 3L, name = "B1", siblingGroupId = "FAM-G2")
        val s4 = makeStudent(id = 4L, name = "B2", siblingGroupId = "FAM-G2")
        val all = listOf(s1, s2, s3, s4)

        // Linking s1 and s3 must transitively pull s2 and s4 into the same unified family group
        val (mergedGroupId, linkedUpdates) = FeeSiblingGroupEngine.computeLinkUpdates(
            allSchoolStudents = all,
            targetStudentIds = listOf(1L, 3L)
        )
        assertEquals("FAM-G1", mergedGroupId)
        assertEquals(setOf(1L, 2L, 3L, 4L), linkedUpdates.map { it.id }.toSet())
        assertTrue(linkedUpdates.all { it.siblingGroupId == mergedGroupId })

        // Unlinking from a 2-student family must clear BOTH students so no dangling solo group remains
        val twoFamily = listOf(s1, s2)
        val unlinkTwo = FeeSiblingGroupEngine.computeUnlinkUpdates(twoFamily, 1L)
        assertEquals(setOf(1L, 2L), unlinkTwo.map { it.id }.toSet())
        assertTrue(unlinkTwo.all { it.siblingGroupId.isEmpty() })

        // Unlinking from a 3-student family only clears the unlinked student, keeping the other 2 linked
        val threeFamily = listOf(
            s1.copy(siblingGroupId = "FAM-G1"),
            s2.copy(siblingGroupId = "FAM-G1"),
            s3.copy(siblingGroupId = "FAM-G1")
        )
        val unlinkThree = FeeSiblingGroupEngine.computeUnlinkUpdates(threeFamily, 3L)
        assertEquals(listOf(3L), unlinkThree.map { it.id })
        assertEquals("", unlinkThree.single().siblingGroupId)
    }

    @Test
    fun a9_stockMoneyParserHandlesExactDecimalsWithoutFloatDrift() {
        assertEquals(1_999L, StockMoneyFormat.parseRupeesToPaise("19.99"))
        assertEquals(1_999L, StockMoneyFormat.parseRupeesToPaise("₹ 19.99"))
        assertEquals(125_050L, StockMoneyFormat.parseRupeesToPaise("1,250.5"))
        assertEquals(1_100L, StockMoneyFormat.parseRupeesToPaise("10.995"))
        assertEquals(1_099L, StockMoneyFormat.parseRupeesToPaise("10.994"))
        assertEquals(0L, StockMoneyFormat.parseRupeesToPaise("-25.00"))
        assertEquals(0L, StockMoneyFormat.parseRupeesToPaise("abc"))
        assertEquals(0L, StockMoneyFormat.parseRupeesToPaise("12.3.4"))
        assertEquals(50L, StockMoneyFormat.parseRupeesToPaise(".5"))
    }

    @Test
    fun a10_duesTotalEqualsSumOfStudentDuesAndRolloverAndLeftHandlingConsistent() {
        val structure = makeStructure()
        val s1 = makeStudent(id = 1L, admNo = "ADM-1", name = "Active One", className = "3rd")
        val s2 = makeStudent(
            id = 2L,
            admNo = "ADM-2",
            name = "Left Student",
            className = "3rd",
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-04-12"
        )
        val issued = makeReceipt(
            id = "rcp_1",
            seq = 1,
            dateIso = "2026-04-10",
            studentId = "stu_1",
            student = s1,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TUITION",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition (Apr)",
                    quantity = 1,
                    unitPrice = 1000,
                    lineGrossAmount = 1000,
                    netPayableOnLine = 1000,
                    paidAllocated = 1000,
                    balanceDueAfterLine = 0
                )
            ),
            totalBeforeConcession = 1000,
            netPayable = 1000,
            amountPaid = 1000,
            balanceDue = 0
        )
        val cancelled = issued.copy(
            id = "rcp_2",
            receiptNumber = FeeCollectionEngine.formatReceiptNumber(session, "A1", 2),
            sequenceNo = 2,
            status = FeeReceiptStatus.CANCELLED
        )

        // (1) Cancellation restores dues identically to never having issued the cancelled receipt
        val accActiveOnly = FeeCollectionEngine.computeStudentFeeAccount(structure, s1, "stu_1", null, listOf(issued))
        val accWithCancelled = FeeCollectionEngine.computeStudentFeeAccount(structure, s1, "stu_1", null, listOf(issued, cancelled))
        assertEquals(accActiveOnly.totalRemainingDue, accWithCancelled.totalRemainingDue)
        assertEquals(accActiveOnly.totalPaidOnGrid, accWithCancelled.totalPaidOnGrid)
        assertEquals(3250, accActiveOnly.totalRemainingDue) // 4000 tuition + 250 exam - 1000 paid

        // (2) Dues list excludes LEFT student by default, and when includeLeftStudents=true equals sum of all accounts
        val duesRowsActiveOnly = FeeReportsAndQueueEngine.buildDuesList(
            studentsWithDocIds = listOf("stu_1" to s1, "stu_2" to s2),
            schoolDocId = schoolId,
            schoolName = "Demo School",
            structure = structure,
            overridesByStudentDocId = emptyMap(),
            receipts = listOf(issued, cancelled),
            includeLeftStudents = false
        )
        assertEquals(1, duesRowsActiveOnly.size)
        assertEquals(accActiveOnly.totalRemainingDue, duesRowsActiveOnly.sumOf { it.totalDueAmount })

        val duesRowsWithLeft = FeeReportsAndQueueEngine.buildDuesList(
            studentsWithDocIds = listOf("stu_1" to s1, "stu_2" to s2),
            schoolDocId = schoolId,
            schoolName = "Demo School",
            structure = structure,
            overridesByStudentDocId = emptyMap(),
            receipts = listOf(issued, cancelled),
            includeLeftStudents = true
        )
        val acc2 = FeeCollectionEngine.computeStudentFeeAccount(structure, s2, "stu_2", null, emptyList())
        assertEquals(accActiveOnly.totalRemainingDue + acc2.totalRemainingDue, duesRowsWithLeft.sumOf { it.totalDueAmount })

        // (3) CashBook day summary ignores cancelled receipts and equals receipts + extra income - expenses
        val cashDay = CashBookEngine.computeDaySummary(
            schoolId = schoolId,
            dateIso = "2026-04-10",
            feeReceipts = listOf(issued, cancelled),
            entries = listOf(
                CashBookEntryRecord(
                    id = "cb_inc",
                    schoolId = schoolId,
                    dateIso = "2026-04-10",
                    entryType = CashBookEntryType.OTHER_INCOME,
                    category = "Donation",
                    amount = 500,
                    paymentMode = PaymentMode.CASH
                ),
                CashBookEntryRecord(
                    id = "cb_exp",
                    schoolId = schoolId,
                    dateIso = "2026-04-10",
                    entryType = CashBookEntryType.EXPENSE,
                    category = "Chalk",
                    amount = 200,
                    paymentMode = PaymentMode.CASH
                )
            ),
            dayClosings = emptyList(),
            settings = CashBookSettingsConfig(schoolId = schoolId, defaultOpeningBalanceRs = 1000)
        )
        assertEquals(1000, cashDay.feeIncomeTotal)
        assertEquals(500, cashDay.otherIncomeTotal)
        assertEquals(200, cashDay.totalMoneyOut)
        assertEquals(1300, cashDay.netDayBalance)

        // (4) LEFT student late fine freezes at leftDate (2026-04-12), not inflated by todayIso (2026-06-01)
        val finePolicy = FeePolicyConfig.allOff(schoolId).copy(
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                defaultDueDayOfMonth = 10,
                graceDays = 0,
                mode = LateFineMode.PER_DAY,
                amountPaise = 1_000L, // ₹10/day
                maxCapMode = LateFineCapMode.NONE
            )
        )
        val leftFineOnJune = FeePolicyEngine.computeAccountOverdueLateFinePaise(
            policy = finePolicy,
            student = s2,
            session = session,
            account = acc2,
            todayIso = "2026-06-01"
        )
        // APR due 2026-04-10, leftDate 2026-04-12 => 2 overdue days * ₹10 = ₹20 (2_000p), MAY/JUN/JUL not overdue on 04-12!
        assertEquals(2_000L, leftFineOnJune)

        // (5) Leaving dues summary reflects frozen fine + unpaid dues consistently
        val leavingDues = StudentLeavingEngine.summarizeAccountForLeaving(
            account = acc2,
            policy = finePolicy,
            asOfDateIso = "2026-06-01"
        )
        assertEquals(acc2.totalRemainingDue + 20, leavingDues.totalRemainingDueRs)

        // (6) Session rollover suggests next consecutive session cleanly
        val nextSessionRange = SessionTransitionEngine.suggestNextSession(session)
        assertEquals("2027-2028", nextSessionRange.sessionName)
    }

    @Test
    fun a11_propertyTestMoneyAllocationAndRoundingFixedSeed() {
        val rng = Random(20260415L)
        val student = makeStudent(id = 99L, siblingGroupId = "FAM-PROP")
        val olderSibling = makeStudent(id = 98L, className = "5th", siblingGroupId = "FAM-PROP")
        val allStudents = listOf("stu_98" to olderSibling, "stu_99" to student)
        val classOrder = listOf("3rd", "5th")

        repeat(500) { iter ->
            val rounding = FeeRoundingMode.entries[iter % FeeRoundingMode.entries.size]
            val lineCount = rng.nextInt(1, 7)
            val lines = (0 until lineCount).map { idx ->
                val amtRs = rng.nextInt(1, 5000)
                FeePolicyInputLine(
                    lineId = "L_$idx",
                    headKey = if (idx % 2 == 0) FeeHeadType.TUITION.key else FeeHeadType.TRANSPORT.key,
                    title = "Line $idx",
                    monthCode = listOf("APR", "MAY", "JUN", "JUL")[idx % 4],
                    baseAmountPaise = FeePolicyConfig.rupeesToPaise(amtRs),
                    explicitDueDateIso = "2026-04-10"
                )
            }
            val policyOff = iter % 5 == 0
            val policy = if (policyOff) {
                FeePolicyConfig.allOff(schoolId).copy(roundingMode = rounding)
            } else {
                FeePolicyConfig.allOff(schoolId).copy(
                    roundingMode = rounding,
                    siblingDiscountPolicy = SiblingDiscountPolicySpec(
                        enabled = rng.nextBoolean(),
                        detectionMode = SiblingDetectionMode.EXPLICIT_LINK_ONLY,
                        stackingMode = DiscountStackingMode.entries[rng.nextInt(DiscountStackingMode.entries.size)],
                        tiers = listOf(
                            SiblingDiscountTier(
                                siblingOrder = 2,
                                mode = if (rng.nextBoolean()) PolicyDiscountValueMode.PERCENT else PolicyDiscountValueMode.FLAT_PAISE,
                                percentBps = rng.nextInt(0, 3500),
                                flatAmountPaise = FeePolicyConfig.rupeesToPaise(rng.nextInt(0, 2000))
                            )
                        )
                    ),
                    concessionPolicy = ConcessionPolicySpec(
                        enabled = rng.nextBoolean(),
                        maxDiscountCapPercent = rng.nextInt(10, 101),
                        types = listOf(
                            ConcessionTypeSpec(
                                id = "c1",
                                name = "Merit",
                                mode = if (rng.nextBoolean()) PolicyDiscountValueMode.PERCENT else PolicyDiscountValueMode.FLAT_PAISE,
                                percentBps = rng.nextInt(0, 4000),
                                flatAmountPaise = FeePolicyConfig.rupeesToPaise(rng.nextInt(0, 2000))
                            )
                        )
                    ),
                    lateFinePolicy = LateFinePolicySpec(
                        enabled = rng.nextBoolean(),
                        defaultDueDayOfMonth = 10,
                        graceDays = rng.nextInt(0, 5),
                        mode = LateFineMode.entries[rng.nextInt(LateFineMode.entries.size)],
                        amountPaise = FeePolicyConfig.rupeesToPaise(rng.nextInt(0, 200)),
                        percentBps = rng.nextInt(0, 1500)
                    )
                )
            }
            val override = StudentFeeOverride(
                id = "ovr_prop",
                schoolId = schoolId,
                session = session,
                studentId = "stu_99",
                concessionTypeId = "c1"
            )
            val manualConcRs = rng.nextInt(0, 6000)
            val paidInputRs = rng.nextInt(0, 15000)
            val res = FeePolicyEngine.evaluateFeeCalculation(
                policy = policy,
                student = student,
                studentDocId = "stu_99",
                session = session,
                asOfDateIso = "2026-04-25",
                inputLines = lines,
                allSchoolStudentsWithDocIds = allStudents,
                classOrder = classOrder,
                override = override,
                manualReceiptConcessionPaise = FeePolicyConfig.rupeesToPaise(manualConcRs),
                amountPaidEnteredPaise = FeePolicyConfig.rupeesToPaise(paidInputRs)
            )

            // Universal accounting invariants
            assertTrue("base >= 0", res.baseTotalPaise >= 0L)
            assertTrue("totalDiscount <= base", res.totalDiscountPaise in 0L..res.baseTotalPaise)
            assertEquals(res.baseTotalPaise - res.totalDiscountPaise, res.netFeeBeforeFinePaise)
            assertEquals(res.netFeeBeforeFinePaise, res.lineEvaluations.sumOf { it.netBeforeFinePaise })
            assertTrue("lateFine >= 0", res.lateFineComputedPaise >= 0L)
            assertTrue("lateFineCharged >= 0", res.lateFineChargedPaise >= 0L)
            if (policyOff) {
                assertEquals(0L, res.combinedAutoDiscountPaise)
                assertEquals(0L, res.lateFineComputedPaise)
            }
            if (res.netFeeBeforeFinePaise == 0L) {
                assertEquals(0L, res.lateFineComputedPaise)
            }
            assertEquals(res.netFeeBeforeFinePaise + res.lateFineChargedPaise, res.netPayableTotalPaise)
            assertTrue(res.amountPaidAllocatedPaise in 0L..res.netPayableTotalPaise)
            assertEquals(res.netPayableTotalPaise - res.amountPaidAllocatedPaise, res.balanceRemainingPaise)

            // Pure integer proportional allocation invariant
            val caps = List(lineCount) { rng.nextInt(0, 2000) }
            val capSum = caps.sum()
            val req = rng.nextInt(0, capSum + 500)
            val allocated = FeeCollectionEngine.allocateProportionalRupees(req, caps)
            assertEquals(minOf(req, capSum), allocated.sum())
            for (i in caps.indices) {
                assertTrue("alloc[$i] within 0..cap", allocated[i] in 0..caps[i])
            }
        }
    }
}
