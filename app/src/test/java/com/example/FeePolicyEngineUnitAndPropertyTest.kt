package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.AccessLevel
import com.example.domain.CalendarHoliday
import com.example.domain.CashBookEngine
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryEngine
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionPolicySpec
import com.example.domain.ConcessionScope
import com.example.domain.ConcessionTypeSpec
import com.example.domain.DiscountStackingMode
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EntityLookup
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
import com.example.domain.FeeRegisterTypeFilter
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.FeeRoundingMode
import com.example.domain.FeeStructureConfig
import com.example.domain.HomeDailyPermissions
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.InstallmentPartSpec
import com.example.domain.InstallmentPlanSpec
import com.example.domain.InstallmentPolicySpec
import com.example.domain.InstallmentStatus
import com.example.domain.LateFineCapMode
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OneTimeAdmissionFeePolicySpec
import com.example.domain.OneTimeFeeCollectionState
import com.example.domain.OneTimeFeeHeadSpec
import com.example.domain.OneTimeStudentApplicability
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.PolicyDiscountValueMode
import com.example.domain.ReceiptPolicySnapshot
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SiblingDetectionMode
import com.example.domain.SiblingDiscountPolicySpec
import com.example.domain.SiblingDiscountTier
import com.example.domain.SiblingRecipientOrder
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentRegisterStatus
import com.example.domain.TodayHomeEngine
import com.example.domain.TodayHomePermissions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FeePolicyEngineUnitAndPropertyTest {

    private val session = "2026-2027"
    private val schoolDocId = "sch_1"

    private fun makeOwner(): MemberAccessProfile = MemberAccessProfile(
        uid = "owner_1",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    private fun makeSchool(): SchoolEntity = SchoolEntity(
        id = 1L,
        name = "Demo Public School",
        address = "Main Road",
        mobile = "9000000000"
    )

    private fun makeStructure(): FeeStructureConfig = FeeStructureConfig(
        id = FeeStructureConfig.makeDocId(schoolDocId, session),
        schoolId = schoolDocId,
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
        optionalCatalogue = emptyList(),
        maxConcessionPercentWithoutAdminApproval = 20,
        messageTemplates = FeeMessageTemplates()
    )

    private fun makeStudent(
        id: Long = 1L,
        admNo: String = "ADM-101",
        name: String = "Aarav Sharma",
        className: String = "3rd",
        dob: String = "10-05-2017",
        mobile: String = "9876543210",
        fatherName: String = "Rajesh Sharma",
        address: String = "123 Station Road",
        siblingGroupId: String = "",
        status: String = StudentRegisterStatus.ACTIVE.code,
        leftDate: String = "",
        admissionDate: String = "2026-04-01"
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = admNo,
        name = name,
        fatherName = fatherName,
        motherName = "Sunita Sharma",
        dob = dob,
        mobile = mobile,
        secondMobile = "",
        address = address,
        className = className,
        section = "A",
        rollNo = id.toInt(),
        status = status,
        leftDate = leftDate,
        admissionDate = admissionDate,
        siblingGroupId = siblingGroupId
    )

    @Test
    fun allOffPolicyMatchesLegacyDraftExactly() {
        val struct = makeStructure()
        val stu = makeStudent()
        val account = FeeCollectionEngine.computeStudentFeeAccount(struct, stu, "stu_1", null, emptyList())
        val selectedCells = account.allCells.take(2)
        val policy = FeePolicyConfig.allOff(schoolDocId)
        assertTrue(policy.isAllOff)

        val legacyDraft = FeeCollectionEngine.computePaymentDraft(
            selectedGridCells = selectedCells,
            selectedOptionalItems = emptyList(),
            customCharges = emptyList(),
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionInputValue = 100.0,
            concessionRemark = "Approved grant",
            amountPaidInput = 1500,
            maxConcessionPercentWithoutAdmin = 20,
            actorMember = makeOwner()
        )
        val policyAware = FeeCollectionEngine.computePolicyAwarePaymentDraft(
            selectedGridCells = selectedCells,
            selectedOptionalItems = emptyList(),
            customCharges = emptyList(),
            selectedOneTimeHeads = emptyList(),
            policy = policy,
            student = stu,
            studentDocId = "stu_1",
            session = session,
            asOfDateIso = "2026-08-15",
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionInputValue = 100.0,
            concessionRemark = "Approved grant",
            amountPaidInput = 1500,
            maxConcessionPercentWithoutAdmin = 20,
            actorMember = makeOwner()
        )
        assertEquals(legacyDraft.totalBeforeConcession, policyAware.draft.totalBeforeConcession)
        assertEquals(legacyDraft.concessionAmount, policyAware.draft.concessionAmount)
        assertEquals(legacyDraft.netPayableAmount, policyAware.draft.netPayableAmount)
        assertEquals(legacyDraft.amountPaid, policyAware.draft.amountPaid)
        assertEquals(legacyDraft.balanceDueAfterPayment, policyAware.draft.balanceDueAfterPayment)
        assertNull(policyAware.policySnapshot)
    }

    @Test
    fun lateFineAllSixModesGraceCalendarCapsAndEffectiveDateWorkCorrectly() {
        val baseSpec = LateFinePolicySpec(
            enabled = true,
            defaultDueDayOfMonth = 10,
            graceDays = 5
        )
        // Due 2026-04-10, grace 5 -> deadline 2026-04-15. Not overdue on 2026-04-15.
        assertEquals(
            0 to 0L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.FLAT_ONCE, amountPaise = 5000L), "TUITION", 100_000L, "2026-04-10", "2026-04-15")
        )
        // Overdue on 2026-04-20 (10 days after due date 2026-04-10)
        assertEquals(
            10 to 5000L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.FLAT_ONCE, amountPaise = 5000L), "TUITION", 100_000L, "2026-04-10", "2026-04-20")
        )
        // PER_DAY: Rs. 10/day * 10 days = Rs. 100 = 10000 paise
        assertEquals(
            10 to 10_000L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.PER_DAY, amountPaise = 1000L), "TUITION", 100_000L, "2026-04-10", "2026-04-20")
        )
        // PER_WEEK: 10 days -> ceil(10/7) = 2 weeks * Rs. 25 = Rs. 50
        assertEquals(
            10 to 5000L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.PER_WEEK, amountPaise = 2500L), "TUITION", 100_000L, "2026-04-10", "2026-04-20")
        )
        // PER_MONTH: 35 days (2026-04-10 to 2026-05-15) -> 2 months * Rs. 100 = Rs. 200
        assertEquals(
            35 to 20_000L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.PER_MONTH, amountPaise = 10_000L), "TUITION", 100_000L, "2026-04-10", "2026-05-15")
        )
        // PERCENT_ONCE: 5% (500 bps) of Rs. 1000 (100_000p) = Rs. 50 (5000p)
        assertEquals(
            10 to 5000L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.PERCENT_ONCE, percentBps = 500), "TUITION", 100_000L, "2026-04-10", "2026-04-20")
        )
        // PERCENT_PER_MONTH: 2% (200 bps) * 2 months of Rs. 1000 = Rs. 40 (4000p)
        assertEquals(
            35 to 4000L,
            FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.PERCENT_PER_MONTH, percentBps = 200), "TUITION", 100_000L, "2026-04-10", "2026-05-15")
        )
        // Fixed cap & Percent cap
        val cappedFixed = baseSpec.copy(mode = LateFineMode.PER_DAY, amountPaise = 2000L, maxCapMode = LateFineCapMode.FIXED_AMOUNT, maxCapPaise = 12_000L)
        assertEquals(12_000L, FeePolicyEngine.computeLineLateFine(cappedFixed, "TUITION", 100_000L, "2026-04-10", "2026-04-25").second)
        val cappedPct = baseSpec.copy(mode = LateFineMode.PER_DAY, amountPaise = 2000L, maxCapMode = LateFineCapMode.PERCENT_OF_FEE, maxCapPercentBps = 1000)
        assertEquals(10_000L, FeePolicyEngine.computeLineLateFine(cappedPct, "TUITION", 100_000L, "2026-04-10", "2026-04-25").second)

        // Never compound on LATE_FINE unless compound=true
        assertEquals(0L, FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.FLAT_ONCE, amountPaise = 5000L), FeePolicyConfig.LATE_FINE_HEAD_KEY, 100_000L, "2026-04-10", "2026-04-20").second)

        // effectiveFromDateIso guard
        assertEquals(0L, FeePolicyEngine.computeLineLateFine(baseSpec.copy(mode = LateFineMode.FLAT_ONCE, amountPaise = 5000L), "TUITION", 100_000L, "2026-04-10", "2026-04-20", effectiveFromDateIso = "2026-05-01").second)

        // Holiday calendar: Sunday + declared holiday skipped for working days count
        val cal = SchoolCalendarConfig(
            id = "cal_1",
            schoolId = schoolDocId,
            session = session,
            holidays = listOf(CalendarHoliday(id = "h1", name = "Festival Holiday", startDate = "2026-04-16"))
        )
        val calSpec = baseSpec.copy(mode = LateFineMode.PER_DAY, amountPaise = 1000L, graceDays = 0, useSchoolHolidayCalendar = true)
        val (_, fineWithHolidays) = FeePolicyEngine.computeLineLateFine(calSpec, "TUITION", 100_000L, "2026-04-14", "2026-04-19", schoolCalendar = cal)
        // Apr 15 (Wed, ok), Apr 16 (holiday skipped), Apr 17 (Fri, ok), Apr 18 (Sat, ok), Apr 19 (Sun skipped) -> 3 working days * Rs.10 = Rs.30 (3000p)
        assertEquals(3000L, fineWithHolidays)
    }

    @Test
    fun installmentScheduleSupportsCoveredMonthsAndPercentageShares() {
        val struct = makeStructure()
        val stu = makeStudent()
        val account = FeeCollectionEngine.computeStudentFeeAccount(struct, stu, "stu_1", null, emptyList())
        val planMonths = InstallmentPlanSpec(
            id = "plan_term",
            name = "2 Terms",
            parts = listOf(
                InstallmentPartSpec(1, "Term 1", dueDateIso = "2026-04-15", coveredMonths = listOf("APR", "MAY")),
                InstallmentPartSpec(2, "Term 2", dueDateIso = "2026-06-15", coveredMonths = listOf("JUN", "JUL"))
            )
        )
        val policy = FeePolicyConfig.allOff(schoolDocId).copy(
            installmentPolicy = InstallmentPolicySpec(
                enabled = true,
                plans = listOf(planMonths),
                classPlanAssignments = mapOf("3rd" to "plan_term")
            )
        )
        val parts = FeePolicyEngine.computeInstallmentSchedule(policy, stu, "stu_1", account, "2026-05-01")
        assertEquals(2, parts.size)
        assertEquals(200_000L, parts[0].scheduledPaise)
        assertEquals(InstallmentStatus.OVERDUE, parts[0].status)
        assertEquals(225_000L, parts[1].scheduledPaise) // JUN 1000 + JUL 1000 + UT1 250
        assertEquals(InstallmentStatus.UPCOMING, parts[1].status)
    }

    @Test
    fun siblingDetectionHeuristicNeverAutoAppliesWhileExplicitLinkAutoApplies() {
        val older = makeStudent(id = 1L, admNo = "ADM-101", name = "Elder Bhai", className = "5th", dob = "10-05-2015", mobile = "9876543210")
        val youngerHeuristic = makeStudent(id = 2L, admNo = "ADM-102", name = "Younger Bhai", className = "3rd", dob = "10-05-2017", mobile = "9876543210")
        val youngerExplicit = youngerHeuristic.copy(id = 3L, admNo = "ADM-103", siblingGroupId = "FAM_SHARMA")
        val olderExplicit = older.copy(siblingGroupId = "FAM_SHARMA")

        val policy = FeePolicyConfig.allOff(schoolDocId).copy(
            siblingDiscountPolicy = SiblingDiscountPolicySpec(
                enabled = true,
                detectionMode = SiblingDetectionMode.EXPLICIT_AND_MOBILE_SUGGESTION,
                tiers = listOf(SiblingDiscountTier(siblingOrder = 2, mode = PolicyDiscountValueMode.PERCENT, percentBps = 2500)),
                recipientOrder = SiblingRecipientOrder.YOUNGER
            )
        )
        val line = FeePolicyInputLine("l1", FeeHeadType.TUITION.wireKey, "Tuition", "APR", 100_000L)

        // Heuristic match alone -> discount MUST remain 0 unless confirmed
        val unconfirmed = FeePolicyEngine.evaluateFeeCalculation(
            policy = policy,
            student = youngerHeuristic,
            studentDocId = "stu_2",
            session = session,
            asOfDateIso = "2026-04-05",
            inputLines = listOf(line),
            allSchoolStudentsWithDocIds = listOf("stu_1" to older, "stu_2" to youngerHeuristic),
            confirmHeuristicSiblingDiscount = false
        )
        assertNotNull(unconfirmed.siblingSuggestion)
        assertTrue(unconfirmed.siblingSuggestion!!.isSuggestedByHeuristic)
        assertEquals(0L, unconfirmed.siblingDiscountTotalPaise)

        // Staff confirms heuristic -> 25% discount applies
        val confirmed = FeePolicyEngine.evaluateFeeCalculation(
            policy = policy,
            student = youngerHeuristic,
            studentDocId = "stu_2",
            session = session,
            asOfDateIso = "2026-04-05",
            inputLines = listOf(line),
            allSchoolStudentsWithDocIds = listOf("stu_1" to older, "stu_2" to youngerHeuristic),
            confirmHeuristicSiblingDiscount = true
        )
        assertEquals(25_000L, confirmed.siblingDiscountTotalPaise)

        // Explicit siblingGroupId -> auto-applies
        val explicit = FeePolicyEngine.evaluateFeeCalculation(
            policy = policy,
            student = youngerExplicit,
            studentDocId = "stu_3",
            session = session,
            asOfDateIso = "2026-04-05",
            inputLines = listOf(line),
            allSchoolStudentsWithDocIds = listOf("stu_1" to olderExplicit, "stu_3" to youngerExplicit)
        )
        assertTrue(explicit.siblingSuggestion!!.isExplicitlyLinked)
        assertEquals(25_000L, explicit.siblingDiscountTotalPaise)

        // Elder recipient order gives 1st-eligible discount to elder child
        val elderPolicy = policy.copy(siblingDiscountPolicy = policy.siblingDiscountPolicy.copy(recipientOrder = SiblingRecipientOrder.ELDER))
        val elderCalc = FeePolicyEngine.evaluateFeeCalculation(
            policy = elderPolicy,
            student = olderExplicit,
            studentDocId = "stu_1",
            session = session,
            asOfDateIso = "2026-04-05",
            inputLines = listOf(line),
            allSchoolStudentsWithDocIds = listOf("stu_1" to olderExplicit, "stu_3" to youngerExplicit)
        )
        assertEquals(25_000L, elderCalc.siblingDiscountTotalPaise)
    }

    @Test
    fun scholarshipStackingBestOfCapAndLateFineOrderRespected() {
        val older = makeStudent(id = 1L, dob = "10-05-2015", siblingGroupId = "G1")
        val younger = makeStudent(id = 2L, dob = "10-05-2018", siblingGroupId = "G1")
        val scholarship = ConcessionTypeSpec(id = "merit", name = "Merit Aid", mode = PolicyDiscountValueMode.PERCENT, percentBps = 2000)
        val policy = FeePolicyConfig.allOff(schoolDocId).copy(
            lateFinePolicy = LateFinePolicySpec(enabled = true, mode = LateFineMode.PERCENT_ONCE, percentBps = 1000, defaultDueDayOfMonth = 5),
            siblingDiscountPolicy = SiblingDiscountPolicySpec(
                enabled = true,
                tiers = listOf(SiblingDiscountTier(2, PolicyDiscountValueMode.PERCENT, percentBps = 1500)),
                stackingMode = DiscountStackingMode.STACK
            ),
            concessionPolicy = ConcessionPolicySpec(enabled = true, types = listOf(scholarship), maxDiscountCapPercent = 30)
        )
        val override = StudentFeeOverride(
            id = "ovr_2", schoolId = schoolDocId, session = session, studentId = "stu_2",
            studentName = younger.name, remark = "Merit", concessionTypeId = "merit"
        )
        val line = FeePolicyInputLine("l1", FeeHeadType.TUITION.wireKey, "Tuition", "APR", 100_000L)
        val res = FeePolicyEngine.evaluateFeeCalculation(
            policy = policy,
            student = younger,
            studentDocId = "stu_2",
            session = session,
            asOfDateIso = "2026-04-20",
            inputLines = listOf(line),
            allSchoolStudentsWithDocIds = listOf("stu_1" to older, "stu_2" to younger),
            override = override
        )
        // Sibling 15% = 15_000p; Merit 20% = 20_000p -> capped at 30% total = 15_000 + 15_000 = 30_000p
        assertEquals(15_000L, res.siblingDiscountTotalPaise)
        assertEquals(15_000L, res.scholarshipConcessionTotalPaise)
        assertEquals(70_000L, res.netFeeBeforeFinePaise)
        // Late fine 10% computed on REMAINING net overdue (Rs. 700 -> Rs. 70 = 7000p)
        assertEquals(7_000L, res.lateFineChargedPaise)
        assertEquals(77_000L, res.netPayableTotalPaise)
    }

    @Test
    fun oneTimeAdmissionDoubleCollectionPreventedAndCancelledReceiptUnlocks() {
        val admHead = OneTimeFeeHeadSpec(
            id = "adm_fee", name = "Admission Fee", defaultAmountPaise = 200_000L,
            studentApplicability = OneTimeStudentApplicability.NEW_ONLY, refundable = false
        )
        val cautionHead = OneTimeFeeHeadSpec(
            id = "caution", name = "Caution Deposit", defaultAmountPaise = 100_000L,
            studentApplicability = OneTimeStudentApplicability.ALL, refundable = true
        )
        val policy = FeePolicyConfig.allOff(schoolDocId).copy(
            oneTimeAdmissionPolicy = OneTimeAdmissionFeePolicySpec(enabled = true, heads = listOf(admHead, cautionHead))
        )
        val stu = makeStudent(id = 10L)
        val activeRcp = FeeReceiptRecord(
            id = "r1", schoolId = schoolDocId, session = session, receiptNumber = "RCP-1",
            deviceNodeCode = "A1", sequenceNo = 1, receiptDateIso = "2026-04-02",
            studentId = "stu_10", studentName = stu.name, studentAdmNo = stu.admNo,
            fatherName = stu.fatherName, className = stu.className, section = stu.section, rollNo = 1,
            lineItems = listOf(
                FeeReceiptLineItem("ot1", FeeLineItemType.ONE_TIME_ADMISSION, "ADM", admHead.headKey(), "Admission Fee", 1, 2000, 2000, 0, 2000, 2000, 0),
                FeeReceiptLineItem("ot2", FeeLineItemType.ONE_TIME_ADMISSION, "ADM", cautionHead.headKey(), "Caution Deposit", 1, 1000, 1000, 0, 1000, 1000, 0)
            ),
            totalBeforeConcession = 3000, concessionMode = ConcessionMode.NONE, concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionTargetLineId = "", concessionInputValue = 0.0, concessionAmount = 0, concessionRemark = "",
            concessionGivenByUid = "", concessionGivenByName = "", concessionApprovedByAdminUid = "", concessionApprovedByAdminName = "",
            netPayableAmount = 3000, amountPaid = 3000, balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH, paymentNote = "", status = FeeReceiptStatus.ISSUED,
            receivedByUid = "owner_1", receivedByName = "Owner", issuedAtMs = 1000L,
            policySnapshot = ReceiptPolicySnapshot(oneTimeHeadIds = listOf("adm_fee", "caution"), oneTimeTotalPaise = 300_000L, refundableCautionPaise = 100_000L)
        )
        val paidStatuses = FeePolicyEngine.evaluateOneTimeFeeHeads(policy, stu, "stu_10", listOf(activeRcp), isNewAdmissionStudent = true)
        assertTrue(paidStatuses.all { it.state == OneTimeFeeCollectionState.ALREADY_PAID })
        assertEquals(100_000L, FeePolicyEngine.computeRefundableCautionPaidPaise(policy, "stu_10", listOf(activeRcp)))

        // Cancelled receipt unlocks head back to DUE and drops refundable balance to 0
        val cancelledRcp = activeRcp.copy(status = FeeReceiptStatus.CANCELLED)
        val unlocked = FeePolicyEngine.evaluateOneTimeFeeHeads(policy, stu, "stu_10", listOf(cancelledRcp), isNewAdmissionStudent = true)
        assertTrue(unlocked.all { it.state == OneTimeFeeCollectionState.DUE })
        assertEquals(0L, FeePolicyEngine.computeRefundableCautionPaidPaise(policy, "stu_10", listOf(cancelledRcp)))
    }

    @Test
    fun randomizedPropertyTest240CasesMaintainInvariants() {
        val rng = Random(20261208)
        repeat(240) { seed ->
            val basePaise = FeePolicyConfig.rupeesToPaise(rng.nextInt(100, 10_000))
            val rounding = FeeRoundingMode.entries[rng.nextInt(FeeRoundingMode.entries.size)]
            val mode = LateFineMode.entries[rng.nextInt(LateFineMode.entries.size)]
            val policy = FeePolicyConfig.allOff(schoolDocId).copy(
                roundingMode = rounding,
                lateFinePolicy = LateFinePolicySpec(
                    enabled = rng.nextBoolean(),
                    mode = mode,
                    amountPaise = FeePolicyConfig.rupeesToPaise(rng.nextInt(5, 100)),
                    percentBps = rng.nextInt(50, 1500),
                    graceDays = rng.nextInt(0, 10),
                    defaultDueDayOfMonth = rng.nextInt(1, 25),
                    maxCapMode = LateFineCapMode.PERCENT_OF_FEE,
                    maxCapPercentBps = rng.nextInt(500, 5000)
                ),
                concessionPolicy = ConcessionPolicySpec(
                    enabled = rng.nextBoolean(),
                    types = listOf(
                        ConcessionTypeSpec("c1", "Grant", PolicyDiscountValueMode.PERCENT, percentBps = rng.nextInt(100, 6000))
                    ),
                    maxDiscountCapPercent = rng.nextInt(10, 100)
                )
            )
            val override = StudentFeeOverride("o1", schoolDocId, session, "stu_p", "Stu", remark = "r", concessionTypeId = "c1")
            val line = FeePolicyInputLine("l_$seed", FeeHeadType.TUITION.wireKey, "Tuition", "APR", basePaise)
            val manualConc = FeePolicyConfig.rupeesToPaise(rng.nextInt(0, 500))
            val calc = FeePolicyEngine.evaluateFeeCalculation(
                policy = policy,
                student = makeStudent(),
                studentDocId = "stu_p",
                session = session,
                asOfDateIso = "2026-06-15",
                inputLines = listOf(line),
                override = override,
                waiveLateFine = rng.nextBoolean(),
                manualReceiptConcessionPaise = manualConc,
                amountPaidEnteredPaise = null
            )
            assertTrue("base >= 0", calc.baseTotalPaise >= 0L)
            assertTrue("discounts <= base", calc.totalDiscountPaise <= calc.baseTotalPaise)
            assertTrue("netFee >= 0", calc.netFeeBeforeFinePaise >= 0L)
            assertTrue("fine charged <= computed", calc.lateFineChargedPaise <= calc.lateFineComputedPaise)
            assertEquals(calc.baseTotalPaise - calc.totalDiscountPaise + calc.lateFineChargedPaise, calc.netPayableTotalPaise)
            assertEquals(calc.netPayableTotalPaise, calc.amountPaidAllocatedPaise + calc.balanceRemainingPaise)
        }
    }

    @Test
    fun integrationsHomeDuesReportsCashBookLeavingAndChildSummaryPreserveInvariantsAndPrivacy() {
        val policy = FeePolicyConfig.allOff(schoolDocId).copy(
            lateFinePolicy = LateFinePolicySpec(enabled = true, mode = LateFineMode.FLAT_ONCE, amountPaise = 10_000L, defaultDueDayOfMonth = 5),
            concessionPolicy = ConcessionPolicySpec(
                enabled = true,
                types = listOf(ConcessionTypeSpec("staff_ward", "Secret Staff Concession", PolicyDiscountValueMode.PERCENT, percentBps = 5000))
            ),
            oneTimeAdmissionPolicy = OneTimeAdmissionFeePolicySpec(
                enabled = true,
                heads = listOf(
                    OneTimeFeeHeadSpec(
                        id = "sec_dep",
                        name = "Caution Money",
                        defaultAmountPaise = 50_000L,
                        studentApplicability = OneTimeStudentApplicability.ALL,
                        refundable = true
                    )
                )
            )
        )
        val struct = makeStructure()
        val stu = makeStudent(id = 1L, leftDate = "2026-05-06")
        val rcpWithPolicy = FeeReceiptRecord(
            id = "r_p1", schoolId = schoolDocId, session = session, receiptNumber = "RCP-2627-A1-0001",
            deviceNodeCode = "A1", sequenceNo = 1, receiptDateIso = "2026-04-06",
            studentId = "stu_1", studentName = stu.name, studentAdmNo = stu.admNo,
            fatherName = stu.fatherName, className = stu.className, section = stu.section, rollNo = 1,
            lineItems = listOf(
                FeeReceiptLineItem("apr_t", FeeLineItemType.GRID_CELL, "APR", "TUITION", "Tuition", 1, 1000, 1000, 500, 500, 500, 0),
                FeeReceiptLineItem("ot_sec", FeeLineItemType.ONE_TIME_ADMISSION, "ADM", "ONETIME_sec_dep", "Caution Money", 1, 500, 500, 0, 500, 500, 0),
                FeeReceiptLineItem("lf_1", FeeLineItemType.LATE_FINE, "APR", FeePolicyConfig.LATE_FINE_HEAD_KEY, "Late Fine", 1, 100, 100, 0, 100, 100, 0)
            ),
            totalBeforeConcession = 1600, concessionMode = ConcessionMode.RUPEES, concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionTargetLineId = "", concessionInputValue = 500.0, concessionAmount = 500, concessionRemark = "Private internal staff reason",
            concessionGivenByUid = "owner_1", concessionGivenByName = "Owner", concessionApprovedByAdminUid = "owner_1", concessionApprovedByAdminName = "Owner",
            netPayableAmount = 1100, amountPaid = 1100, balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH, paymentNote = "", status = FeeReceiptStatus.ISSUED,
            receivedByUid = "owner_1", receivedByName = "Owner", issuedAtMs = 2000L,
            policySnapshot = ReceiptPolicySnapshot(
                concessionPaise = 50_000L, concessionTypeId = "staff_ward", concessionTypeName = "Secret Staff Concession",
                lateFineChargedPaise = 10_000L, oneTimeHeadIds = listOf("sec_dep"), oneTimeTotalPaise = 50_000L, refundableCautionPaise = 50_000L
            )
        )

        // 1. Dues list includes late fine & CSV exports cleanly without leaking scholarship reason
        val duesRows = FeeReportsAndQueueEngine.buildDuesList(
            studentsWithDocIds = listOf("stu_1" to stu),
            schoolDocId = schoolDocId,
            schoolName = "Demo",
            structure = struct,
            overridesByStudentDocId = emptyMap(),
            receipts = listOf(rcpWithPolicy),
            policy = policy,
            todayIso = "2026-08-20"
        )
        assertEquals(1, duesRows.size)
        assertTrue(duesRows.first().lateFineAmount > 0)
        assertEquals(duesRows.first().totalDueAmount + duesRows.first().lateFineAmount, duesRows.first().totalWithLateFineAmount)
        val csv = FeeReportsAndQueueEngine.buildDuesListCsv(duesRows, session)
        assertFalse(csv.contains("Secret Staff Concession"))

        // 2. Register classifies ONE_TIME_ADMISSION and LATE_FINE
        val regAll = FeeReportsAndQueueEngine.buildFeeRegister(listOf(rcpWithPolicy), schoolDocId, session)
        assertEquals(100, regAll.totalLateFineCollected)
        assertEquals(500, regAll.totalOneTimeCollected)
        assertEquals(500, regAll.totalRefundableCautionCollected)
        assertEquals(1, FeeReportsAndQueueEngine.buildFeeRegister(listOf(rcpWithPolicy), schoolDocId, session, feeTypeFilter = FeeRegisterTypeFilter.LATE_FINE).activeCount)
        assertEquals(1, FeeReportsAndQueueEngine.buildFeeRegister(listOf(rcpWithPolicy), schoolDocId, session, feeTypeFilter = FeeRegisterTypeFilter.ONE_TIME).activeCount)

        // 3. CashBook surfaces breakdown without altering feeIncomeTotal
        val cb = CashBookEngine.computeDaySummary(schoolDocId, "2026-04-06", listOf(rcpWithPolicy), emptyList(), emptyList(), CashBookSettingsConfig.buildDefault(schoolDocId))
        assertEquals(1100, cb.feeIncomeTotal)
        assertEquals(100, cb.lateFineInFeeIncome)
        assertEquals(500, cb.oneTimeInFeeIncome)
        assertEquals(500, cb.refundableCautionLiability)

        // 4. StudentLeavingEngine computes Refund due and caps fine at leftDate
        val leavingDues = StudentLeavingEngine.computeDuesSummaryForLeaving(
            structure = struct, student = stu, studentDocId = "stu_1", override = null,
            receiptsForStudent = listOf(rcpWithPolicy), policy = policy, asOfDateIso = "2026-08-20"
        )
        assertEquals(500, leavingDues.refundableCautionDueRs)
        assertTrue(leavingDues.itemisedLines.any { it.labelEn.contains("Late Fine") })

        // 5. ChildSummaryEngine NEVER leaks scholarship names, sibling info, or approval notes
        val summary = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1", schoolDocId = schoolDocId, school = makeSchool(), studentDocId = "stu_1",
                student = stu, session = session, todayIso = "2026-08-20", nowMs = 5000L,
                feeAccountSummary = FeeCollectionEngine.computeStudentFeeAccount(struct, stu, "stu_1", null, listOf(rcpWithPolicy)),
                feeStructure = struct, feePolicy = policy
            )
        )
        val serialized = summary.payload.toString()
        assertEquals(1, summary.payload["schemaVersion"])
        assertFalse(serialized.contains("Secret Staff Concession"))
        assertFalse(serialized.contains("Private internal staff reason"))
        assertFalse(serialized.contains("sibling"))
        @Suppress("UNCHECKED_CAST")
        val feesBlock = summary.payload["fees"] as Map<String, Any>
        assertTrue((feesBlock["lateFinePaise"] as Number).toLong() > 0L)

        // 6. Home & TodayHome preserve clean builds with active policy
        val homePerms = HomeDailyPermissions(
            isOwnerOrAdmin = true, isTeacher = false, isViewOnlyRole = false,
            canAccessStudentAttendance = true, canViewAttendanceOverview = true, canTakeAttendance = true,
            canViewFees = true, canEditFees = true, canViewCashBook = true, canViewMarks = true,
            canEditMarks = true, canViewReports = true, canViewStudents = true, canEditStudents = true,
            canViewStudentRegister = true, canEditStudentRegister = true, canViewEnquiry = true,
            canEditEnquiry = true, canViewTimetable = true, canViewExams = true, canViewCertificates = true,
            canViewTransport = true, canViewClassDiary = true, canViewBirthdays = true,
            canOpenRemarksPtm = true, canViewGate = true, canManageMembers = true,
            canEditSettings = true, hasLinkedTeacher = false, hasOwnExamDuties = false
        )
        val activeStu = stu.copy(leftDate = "")
        val homeSummary = HomeDailyWorkEngine.buildSnapshot(
            todayIso = "2026-08-20",
            member = makeOwner(),
            permissions = homePerms,
            activeSchool = makeSchool(),
            activeSchoolDocId = schoolDocId,
            schoolNamesByDocId = mapOf(schoolDocId to "Demo Public School"),
            session = session,
            schoolClassesForActiveSchool = emptyList(),
            sessionStudentsForActiveSchool = listOf(activeStu),
            studentsWithDocIdsForActiveSchool = listOf("stu_1" to activeStu),
            studentDocIdByLongId = mapOf(1L to "stu_1"),
            entityLookup = EntityLookup.EMPTY,
            todayAttendanceSummaries = emptyList(),
            feeStructures = listOf(struct),
            activeFeeStructure = struct,
            studentFeeOverrides = emptyList(),
            feeReceipts = listOf(rcpWithPolicy),
            feeMessageSentLogs = emptyList(),
            cashBookEntries = emptyList(),
            cashBookDayClosings = emptyList(),
            cashBookSettings = CashBookSettingsConfig.buildDefault(schoolDocId),
            salaryMonthlyRecords = emptyList(),
            admissionEnquiries = emptyList(),
            enquirySettings = EnquirySettingsConfig.buildDefault(schoolDocId),
            pendingMarksItems = emptyList(),
            pendingJoinRequestCount = 0,
            transportVehicleDocs = emptyList(),
            transportRoutes = emptyList(),
            todayBirthdayItems = emptyList(),
            examSchedules = emptyList(),
            examDuties = emptyList(),
            ownExamDuties = emptyList(),
            parentMeetings = emptyList(),
            teachers = emptyList(),
            teacherLeaves = emptyList(),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            periodStructuresBySchool = emptyMap(),
            classAssignments = emptyList(),
            classDiaryEntries = emptyList(),
            ownTeacherScope = null,
            feePolicy = policy
        )
        assertTrue(homeSummary.kpi.totalDuesRs > 0)

        val todayPerms = TodayHomePermissions(
            isOwnerOrAdmin = true, isTeacher = false, canAccessStudentAttendance = true,
            canViewAttendanceOverview = true, canViewFees = true, canEditFees = true,
            canViewCashBook = true, canViewTimetable = true, canViewTeachers = true,
            canViewEnquiry = true, canViewStock = true, canViewExams = true,
            canViewMarks = true, canEditMarks = true, canViewStudents = true,
            canEditStudents = true, canViewStudentRegister = true, canViewCertificates = true,
            canEditSettings = true
        )
        val todaySummary = TodayHomeEngine.buildSnapshot(
            todayIso = "2026-08-20",
            member = makeOwner(),
            permissions = todayPerms,
            schools = listOf(makeSchool()),
            activeSchool = makeSchool(),
            activeSchoolDocId = schoolDocId,
            schoolNamesByDocId = mapOf(schoolDocId to "Demo Public School"),
            session = session,
            schoolClassesForActiveSchool = emptyList(),
            sessionStudentsForActiveSchool = listOf(activeStu),
            studentsWithDocIdsForActiveSchool = listOf("stu_1" to activeStu),
            todayAttendanceSummaries = emptyList(),
            feeStructures = listOf(struct),
            activeFeeStructure = struct,
            studentFeeOverrides = emptyList(),
            feeReceipts = listOf(rcpWithPolicy),
            feeMessageSentLogs = emptyList(),
            cashBookEntries = emptyList(),
            cashBookDayClosings = emptyList(),
            cashBookSettings = CashBookSettingsConfig.buildDefault(schoolDocId),
            salaryMonthlyRecords = emptyList(),
            admissionEnquiries = emptyList(),
            enquirySettings = EnquirySettingsConfig.buildDefault(schoolDocId),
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
            isFirstTimeGuideSkipped = false,
            feePolicy = policy
        )
        assertNotNull(todaySummary)
        assertTrue(todaySummary.ownerAdminTiles.totalDuesAmountRs > 0)
    }
}
