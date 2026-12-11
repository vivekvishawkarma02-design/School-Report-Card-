package com.example.domain

import com.example.data.StudentEntity
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

// =============================================================================
// TASK 1-G-A: UNIVERSAL FEE POLICY ENGINE — PURE CALCULATION & VALIDATION ENGINE
// Pure Kotlin (zero Android/Firebase dependencies). All calculations run in
// paise (Long) internally and round once per line at the end so line sums
// always reconcile with the receipt total.
// =============================================================================

data class FeePolicyInputLine(
    val lineId: String,
    val headKey: String,
    val title: String,
    val monthCode: String = "",
    val baseAmountPaise: Long,
    val explicitDueDateIso: String = "",
    val isOneTimeAdmissionHead: Boolean = false,
    val isRefundableOneTime: Boolean = false
)

object FeePolicyEngine {

    private val MONTH_TO_CALENDAR_MONTH = mapOf(
        "APR" to 4,
        "MAY" to 5,
        "JUN" to 6,
        "JUL" to 7,
        "AUG" to 8,
        "SEP" to 9,
        "OCT" to 10,
        "NOV" to 11,
        "DEC" to 12,
        "JAN" to 1,
        "FEB" to 2,
        "MAR" to 3
    )

    /**
     * Resolves the effective reference date for late-fine calculations.
     * M7 Rule: If a student has LEFT school with a valid `leftDate`, no automatic
     * fine accrues after `leftDate`.
     */
    fun resolveEffectiveAsOfDateIso(
        todayIso: String,
        student: StudentEntity?
    ): String {
        val cleanToday = todayIso.trim()
        if (student == null) return cleanToday
        val leftIso = student.leftDate.trim()
        if (StudentLifecycle.isLeft(student) && isIsoDate(leftIso)) {
            return if (cleanToday.isBlank() || leftIso < cleanToday) leftIso else cleanToday
        }
        return cleanToday
    }

    /**
     * Returns true if the policy is active on [asOfDateIso].
     * If `effectiveFromDateIso` is set in the future relative to [asOfDateIso],
     * the policy does not apply yet.
     */
    fun isPolicyEffectiveOn(policy: FeePolicyConfig, asOfDateIso: String): Boolean {
        if (policy.isAllOff) return false
        val eff = policy.effectiveFromDateIso.trim()
        if (eff.isNotBlank() && isIsoDate(eff) && isIsoDate(asOfDateIso)) {
            if (asOfDateIso < eff) return false
        }
        return true
    }

    /**
     * Derives the ISO due date (`YYYY-MM-DD`) for a monthly grid head in [session].
     * Returns `""` if no due day of month is configured (`<= 0`).
     */
    fun resolveMonthlyHeadDueDateIso(
        session: String,
        monthCode: String,
        headKey: String,
        lateFineSpec: LateFinePolicySpec
    ): String {
        val rawDueDay = lateFineSpec.dueDayByHead[headKey]
            ?: lateFineSpec.dueDayByHead[headKey.uppercase(Locale.US)]
            ?: lateFineSpec.defaultDueDayOfMonth
        if (rawDueDay <= 0) return ""
        val day = rawDueDay.coerceIn(1, 28)
        val startYear = parseSessionStartYear(session) ?: return ""
        val upperMonth = monthCode.trim().uppercase(Locale.US)
        val calMonth = if (upperMonth == SessionMonthCode.PREV_DUE_CODE) {
            4 // Previous session due defaults to April of current session
        } else {
            MONTH_TO_CALENDAR_MONTH[upperMonth] ?: return ""
        }
        val year = if (calMonth >= 4) startYear else startYear + 1
        return String.format(Locale.US, "%04d-%02d-%02d", year, calMonth, day)
    }

    /**
     * Computes overdue days and late fine in paise (already rounded once to whole-rupee paise
     * according to [roundingMode]) for a single fee line or installment part.
     *
     * Rules enforced:
     * - If `!lateFineSpec.enabled` or `netOverdueAmountPaise <= 0L` -> 0L
     * - Never compounds on `LATE_FINE` unless `lateFineSpec.compound == true`
     * - Respects `includedHeads` and `excludedHeads`
     * - Respects `graceDays` and optional `SchoolCalendarConfig` holidays
     * - Respects `effectiveFromDateIso` (never accrues fine for days prior to `effectiveFromDateIso`)
     * - Applies `maxCapMode` (`NONE`, `FIXED_AMOUNT`, `PERCENT_OF_FEE`)
     */
    fun computeLineLateFine(
        lateFineSpec: LateFinePolicySpec,
        headKey: String,
        netOverdueAmountPaise: Long,
        dueDateIso: String,
        asOfDateIso: String,
        effectiveFromDateIso: String = "",
        roundingMode: FeeRoundingMode = FeeRoundingMode.NEAREST,
        schoolCalendar: SchoolCalendarConfig? = null
    ): Pair<Int, Long> {
        if (!lateFineSpec.enabled || netOverdueAmountPaise <= 0L) return 0 to 0L
        val normHead = headKey.trim().uppercase(Locale.US)
        if (normHead == FeePolicyConfig.LATE_FINE_HEAD_KEY && !lateFineSpec.compound) {
            return 0 to 0L
        }
        if (lateFineSpec.excludedHeads.any { it.equals(normHead, ignoreCase = true) }) {
            return 0 to 0L
        }
        if (lateFineSpec.includedHeads.isNotEmpty() &&
            lateFineSpec.includedHeads.none { it.equals(normHead, ignoreCase = true) }
        ) {
            return 0 to 0L
        }
        if (!isIsoDate(dueDateIso) || !isIsoDate(asOfDateIso)) return 0 to 0L
        if (effectiveFromDateIso.isNotBlank() && isIsoDate(effectiveFromDateIso) && asOfDateIso < effectiveFromDateIso) {
            return 0 to 0L
        }

        val dueEpoch = isoToEpochDay(dueDateIso)
        val asOfEpoch = isoToEpochDay(asOfDateIso)
        var deadlineEpoch = dueEpoch + lateFineSpec.graceDays.coerceAtLeast(0).toLong()

        if (lateFineSpec.useSchoolHolidayCalendar && schoolCalendar != null) {
            // If deadline falls on a holiday or weekly off, shift deadline to next working day
            var guard = 0
            while (guard < 60 && !isWorkingDayOnCalendar(schoolCalendar, epochDayToIso(deadlineEpoch))) {
                deadlineEpoch += 1L
                guard++
            }
        }

        if (asOfEpoch <= deadlineEpoch) return 0 to 0L

        val accrualStartEpoch = if (effectiveFromDateIso.isNotBlank() && isIsoDate(effectiveFromDateIso)) {
            max(dueEpoch, isoToEpochDay(effectiveFromDateIso) - 1L)
        } else {
            dueEpoch
        }
        if (asOfEpoch <= accrualStartEpoch) return 0 to 0L

        val overdueDays = if (lateFineSpec.useSchoolHolidayCalendar && schoolCalendar != null) {
            var count = 0
            var d = accrualStartEpoch + 1L
            while (d <= asOfEpoch) {
                if (isWorkingDayOnCalendar(schoolCalendar, epochDayToIso(d))) {
                    count++
                }
                d++
            }
            count
        } else {
            (asOfEpoch - accrualStartEpoch).toInt().coerceAtLeast(0)
        }

        if (overdueDays <= 0) return 0 to 0L

        val rawFinePaise: Long = when (lateFineSpec.mode) {
            LateFineMode.FLAT_ONCE -> lateFineSpec.amountPaise.coerceAtLeast(0L)
            LateFineMode.PER_DAY -> lateFineSpec.amountPaise.coerceAtLeast(0L) * overdueDays.toLong()
            LateFineMode.PER_WEEK -> {
                val weeks = ((overdueDays + 6) / 7).coerceAtLeast(1)
                lateFineSpec.amountPaise.coerceAtLeast(0L) * weeks.toLong()
            }
            LateFineMode.PER_MONTH -> {
                val months = ((overdueDays + 29) / 30).coerceAtLeast(1)
                lateFineSpec.amountPaise.coerceAtLeast(0L) * months.toLong()
            }
            LateFineMode.PERCENT_ONCE -> {
                (netOverdueAmountPaise * lateFineSpec.percentBps.coerceAtLeast(0).toLong()) / 10_000L
            }
            LateFineMode.PERCENT_PER_MONTH -> {
                val months = ((overdueDays + 29) / 30).coerceAtLeast(1)
                (netOverdueAmountPaise * lateFineSpec.percentBps.coerceAtLeast(0).toLong() * months.toLong()) / 10_000L
            }
        }

        val cappedFinePaise: Long = when (lateFineSpec.maxCapMode) {
            LateFineCapMode.NONE -> rawFinePaise
            LateFineCapMode.FIXED_AMOUNT -> {
                if (lateFineSpec.maxCapPaise > 0L) min(rawFinePaise, lateFineSpec.maxCapPaise) else rawFinePaise
            }
            LateFineCapMode.PERCENT_OF_FEE -> {
                if (lateFineSpec.maxCapPercentBps > 0) {
                    val maxAllowed = (netOverdueAmountPaise * lateFineSpec.maxCapPercentBps.toLong()) / 10_000L
                    min(rawFinePaise, maxAllowed)
                } else {
                    rawFinePaise
                }
            }
        }

        val roundedFinePaise = FeePolicyConfig.roundPaiseToWholeRupeePaise(cappedFinePaise, roundingMode)
        return overdueDays to roundedFinePaise
    }

    /**
     * Detects explicit or suggested siblings for [student] within [allSchoolStudents]
     * (active students in the same school and session) and determines the student's
     * sibling order (1 = first child, 2 = 2nd child, 3 = 3rd child, etc.) and eligible tier.
     *
     * CRITICAL: Heuristic matches (`isSuggestedByHeuristic = true`, `isExplicitlyLinked = false`)
     * NEVER auto-apply without staff confirmation.
     */
    fun evaluateSiblingSuggestion(
        policy: FeePolicyConfig,
        student: StudentEntity,
        studentDocId: String,
        allSchoolStudentsWithDocIds: List<Pair<String, StudentEntity>>,
        classOrder: List<String> = emptyList(),
        estimatedApplicableBasePaise: Long = 0L
    ): SiblingSuggestionInfo? {
        val sibPolicy = policy.siblingDiscountPolicy
        if (!sibPolicy.enabled || sibPolicy.tiers.isEmpty()) return null

        val activePeers = allSchoolStudentsWithDocIds.filter { (docId, peer) ->
            docId != studentDocId &&
                peer.id != student.id &&
                peer.schoolId == student.schoolId &&
                peer.session.equals(student.session, ignoreCase = true) &&
                StudentLifecycle.isActive(peer)
        }
        if (activePeers.isEmpty()) return null

        val explicitGroupId = student.siblingGroupId.trim()
        val explicitMatches = if (explicitGroupId.isNotBlank()) {
            activePeers.filter { (_, peer) ->
                peer.siblingGroupId.trim().equals(explicitGroupId, ignoreCase = true)
            }
        } else {
            emptyList()
        }

        val heuristicMatches = if (explicitMatches.isEmpty() &&
            sibPolicy.detectionMode != SiblingDetectionMode.EXPLICIT_LINK_ONLY
        ) {
            val myNormMobile = normalizeTenDigitPhone(student.mobile.ifBlank { student.secondMobile })
            val myFather = student.fatherName.trim().lowercase(Locale.US)
            val myAddr = student.address.trim().lowercase(Locale.US)
            activePeers.filter { (_, peer) ->
                val peerMobile = normalizeTenDigitPhone(peer.mobile.ifBlank { peer.secondMobile })
                val mobileMatch = myNormMobile.length >= 10 && myNormMobile == peerMobile
                val fatherAddrMatch = myFather.length >= 2 && myAddr.length >= 3 &&
                    myFather == peer.fatherName.trim().lowercase(Locale.US) &&
                    myAddr == peer.address.trim().lowercase(Locale.US)
                when (sibPolicy.detectionMode) {
                    SiblingDetectionMode.EXPLICIT_LINK_ONLY -> false
                    SiblingDetectionMode.SAME_GUARDIAN_MOBILE -> mobileMatch
                    SiblingDetectionMode.SAME_FATHER_AND_ADDRESS -> fatherAddrMatch
                    SiblingDetectionMode.EXPLICIT_AND_MOBILE_SUGGESTION -> mobileMatch || fatherAddrMatch
                }
            }
        } else {
            emptyList()
        }

        val matchedPeers = explicitMatches.ifEmpty { heuristicMatches }
        if (matchedPeers.isEmpty()) return null

        val isExplicit = explicitMatches.isNotEmpty()
        val familyGroup = (matchedPeers + (studentDocId to student))
        val orderedFamily = orderSiblingsForPolicy(
            family = familyGroup,
            recipientOrder = sibPolicy.recipientOrder,
            classOrder = classOrder
        )

        val zeroBasedIdx = orderedFamily.indexOfFirst { (docId, st) ->
            (studentDocId.isNotBlank() && docId == studentDocId) || st.id == student.id
        }
        val siblingOrder = if (zeroBasedIdx >= 0) zeroBasedIdx + 1 else 1
        val tier = resolveSiblingTier(sibPolicy.tiers, siblingOrder)
        val estDiscount = if (tier != null && estimatedApplicableBasePaise > 0L) {
            computeDiscountFromMode(
                basePaise = estimatedApplicableBasePaise,
                mode = tier.mode,
                percentBps = tier.percentBps,
                flatAmountPaise = tier.flatAmountPaise,
                roundingMode = policy.roundingMode
            )
        } else {
            0L
        }

        return SiblingSuggestionInfo(
            isExplicitlyLinked = isExplicit,
            isSuggestedByHeuristic = !isExplicit,
            matchedSiblings = matchedPeers.map { (_, p) -> "${p.name} (${p.className})" },
            matchedSiblingDocIds = matchedPeers.map { (id, _) -> id },
            computedSiblingOrder = siblingOrder,
            eligibleTier = tier,
            estimatedDiscountPaise = estDiscount
        )
    }

    /**
     * Resolves the active scholarship / concession type assigned to [studentDocId]
     * (either via `StudentFeeOverride.concessionTypeId` or `policy.concessionPolicy.studentAssignments`),
     * checking session and date validity.
     */
    fun resolveActiveStudentConcessionType(
        policy: FeePolicyConfig,
        studentDocId: String,
        session: String,
        asOfDateIso: String,
        override: StudentFeeOverride? = null
    ): ConcessionTypeSpec? {
        val concPolicy = policy.concessionPolicy
        if (!concPolicy.enabled || concPolicy.types.isEmpty()) return null

        val assignedTypeId = override?.concessionTypeId?.trim()?.takeIf(String::isNotBlank)
            ?: concPolicy.studentAssignments[studentDocId]?.concessionTypeId?.trim()?.takeIf(String::isNotBlank)
            ?: return null

        val spec = concPolicy.types.firstOrNull { it.id.equals(assignedTypeId, ignoreCase = true) }
            ?: return null

        if (spec.validitySession.isNotBlank() && !spec.validitySession.equals(session.trim(), ignoreCase = true)) {
            return null
        }
        if (spec.validFromDateIso.isNotBlank() && isIsoDate(spec.validFromDateIso) && isIsoDate(asOfDateIso)) {
            if (asOfDateIso < spec.validFromDateIso) return null
        }
        if (spec.validToDateIso.isNotBlank() && isIsoDate(spec.validToDateIso) && isIsoDate(asOfDateIso)) {
            if (asOfDateIso > spec.validToDateIso) return null
        }
        return spec
    }

    /**
     * Evaluates one-time / admission fee heads (M9) for [student], checking existing
     * non-cancelled receipts (`receiptsForStudent`) so no one-time head is collected twice.
     */
    fun evaluateOneTimeFeeHeads(
        policy: FeePolicyConfig,
        student: StudentEntity,
        studentDocId: String,
        receiptsForStudent: List<FeeReceiptRecord>,
        isNewAdmissionStudent: Boolean = isDefaultNewAdmissionInSession(student, receiptsForStudent),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): List<ComputedOneTimeFeeHeadStatus> {
        val oneTimePolicy = policy.oneTimeAdmissionPolicy
        if (!oneTimePolicy.enabled || oneTimePolicy.heads.isEmpty()) return emptyList()

        val activeReceipts = receiptsForStudent.filter {
            !it.isCancelled &&
                (studentDocId.isBlank() || it.studentId == studentDocId)
        }

        return oneTimePolicy.heads.map { head ->
            val headKey = head.headKey()
            val scheduledRawPaise = head.resolveAmountPaiseForClass(student.className, aliasSet)
            val scheduledPaise = FeePolicyConfig.roundPaiseToWholeRupeePaise(scheduledRawPaise, policy.roundingMode)

            val applicable = when (head.studentApplicability) {
                OneTimeStudentApplicability.ALL -> true
                OneTimeStudentApplicability.NEW_ONLY -> isNewAdmissionStudent
                OneTimeStudentApplicability.OLD_ONLY -> !isNewAdmissionStudent
            } && scheduledPaise > 0L

            var paidPaise = 0L
            val paidReceiptNos = mutableListOf<String>()
            activeReceipts.forEach { rcp ->
                var matchedInReceipt = false
                rcp.lineItems.forEach { line ->
                    if (line.headKey.equals(headKey, ignoreCase = true) ||
                        line.cellKey.equals(headKey, ignoreCase = true)
                    ) {
                        val settledRs = (line.paidAllocated + line.concessionAllocated).coerceAtLeast(0)
                        if (settledRs > 0) {
                            paidPaise += FeePolicyConfig.rupeesToPaise(settledRs)
                            matchedInReceipt = true
                        }
                    }
                }
                val snap = rcp.policySnapshot
                if (!matchedInReceipt && snap != null && head.id in snap.oneTimeHeadIds && rcp.amountPaid > 0) {
                    paidPaise += scheduledPaise
                    matchedInReceipt = true
                }
                if (matchedInReceipt) {
                    paidReceiptNos.add(rcp.receiptNumber)
                }
            }

            val effectivePaidPaise = min(scheduledPaise, paidPaise)
            val remainingPaise = if (!applicable && paidPaise == 0L) {
                0L
            } else {
                (scheduledPaise - effectivePaidPaise).coerceAtLeast(0L)
            }
            val state = when {
                effectivePaidPaise >= scheduledPaise && scheduledPaise > 0L -> OneTimeFeeCollectionState.ALREADY_PAID
                !applicable && effectivePaidPaise == 0L -> OneTimeFeeCollectionState.NOT_APPLICABLE
                effectivePaidPaise > 0L && remainingPaise > 0L -> OneTimeFeeCollectionState.PARTIAL
                else -> OneTimeFeeCollectionState.DUE
            }

            ComputedOneTimeFeeHeadStatus(
                head = head,
                headKey = headKey,
                isApplicableToStudent = applicable,
                scheduledPaise = scheduledPaise,
                paidPaise = effectivePaidPaise,
                remainingPaise = remainingPaise,
                state = state,
                paidInReceiptNumbers = paidReceiptNos.distinct()
            )
        }
    }

    /**
     * Computes refundable caution money already paid by [studentDocId] across active receipts.
     * Used by M7 `StudentLeavingEngine` ("Refund due") and Fee Register / Cash Book liability summaries.
     */
    fun computeRefundableCautionPaidPaise(
        policy: FeePolicyConfig,
        studentDocId: String,
        receiptsForStudent: List<FeeReceiptRecord>
    ): Long {
        val activeReceipts = receiptsForStudent.filter {
            !it.isCancelled && (studentDocId.isBlank() || it.studentId == studentDocId)
        }
        if (activeReceipts.isEmpty()) return 0L

        val refundableHeadKeys = policy.oneTimeAdmissionPolicy.heads
            .filter { it.refundable }
            .map { it.headKey().uppercase(Locale.US) }
            .toSet()

        var totalRefundablePaise = 0L
        activeReceipts.forEach { rcp ->
            val snap = rcp.policySnapshot
            if (snap != null && snap.refundableCautionPaise > 0L) {
                totalRefundablePaise += snap.refundableCautionPaise
            } else if (refundableHeadKeys.isNotEmpty()) {
                rcp.lineItems.forEach { line ->
                    if (line.headKey.uppercase(Locale.US) in refundableHeadKeys ||
                        line.cellKey.uppercase(Locale.US) in refundableHeadKeys
                    ) {
                        totalRefundablePaise += FeePolicyConfig.rupeesToPaise(line.paidAllocated.coerceAtLeast(0))
                    }
                }
            }
        }
        return totalRefundablePaise
    }

    /**
     * Resolves the assigned installment plan for a student (per-student override or per-class plan)
     * and computes the status & remaining balance of each installment part.
     */
    fun computeInstallmentSchedule(
        policy: FeePolicyConfig,
        student: StudentEntity,
        studentDocId: String,
        account: StudentFeeAccountSummary,
        asOfDateIso: String,
        override: StudentFeeOverride? = null,
        schoolCalendar: SchoolCalendarConfig? = null,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): List<ComputedInstallmentPart> {
        val instPolicy = policy.installmentPolicy
        if (!instPolicy.enabled || instPolicy.plans.isEmpty()) return emptyList()

        val effectiveAsOf = resolveEffectiveAsOfDateIso(asOfDateIso, student)
        if (!isPolicyEffectiveOn(policy, effectiveAsOf)) return emptyList()

        val planId = override?.installmentPlanId?.trim()?.takeIf(String::isNotBlank)
            ?: instPolicy.studentPlanAssignments[studentDocId]?.trim()?.takeIf(String::isNotBlank)
            ?: instPolicy.classPlanAssignments[student.className.trim()]?.trim()?.takeIf(String::isNotBlank)
            ?: instPolicy.classPlanAssignments.entries.firstOrNull { (cls, _) ->
                aliasSet.classesMatch(cls, student.className)
            }?.value?.trim()?.takeIf(String::isNotBlank)
            ?: return emptyList()

        val plan = instPolicy.plans.firstOrNull { it.id.equals(planId, ignoreCase = true) } ?: return emptyList()
        if (plan.parts.isEmpty()) return emptyList()

        val totalSessionScheduledPaise = FeePolicyConfig.rupeesToPaise(account.totalScheduledFee)
        val totalSessionSettledPaise = FeePolicyConfig
            .rupeesToPaise(account.totalPaidOnGrid + account.totalConcessionOnGrid)
            .coerceAtMost(totalSessionScheduledPaise)
        var unallocatedPaidPoolPaise = totalSessionSettledPaise

        val sortedParts = plan.parts.sortedBy { it.partIndex }
        val allPureFullShareBps = sortedParts.isNotEmpty() &&
            sortedParts.all { it.coveredMonths.isEmpty() && it.fixedAmountPaise <= 0L && it.shareBps > 0 } &&
            sortedParts.sumOf { it.shareBps } == 10_000
        var runningShareScheduledPaise = 0L

        return sortedParts.mapIndexed { idx, part ->
            val coveredCells = if (part.coveredMonths.isNotEmpty()) {
                account.allCells.filter { cell ->
                    part.coveredMonths.any { it.equals(cell.monthCode, ignoreCase = true) }
                }
            } else {
                emptyList()
            }

            val scheduledPaise = when {
                coveredCells.isNotEmpty() -> FeePolicyConfig.rupeesToPaise(coveredCells.sumOf { it.scheduledAmount })
                part.fixedAmountPaise > 0L -> FeePolicyConfig.roundPaiseToWholeRupeePaise(part.fixedAmountPaise, policy.roundingMode)
                part.shareBps > 0 -> {
                    val computed = if (allPureFullShareBps && idx == sortedParts.lastIndex) {
                        (totalSessionScheduledPaise - runningShareScheduledPaise).coerceAtLeast(0L)
                    } else {
                        FeePolicyConfig.roundPaiseToWholeRupeePaise(
                            (totalSessionScheduledPaise * part.shareBps.toLong()) / 10_000L,
                            policy.roundingMode
                        )
                    }
                    runningShareScheduledPaise += computed
                    computed
                }
                else -> 0L
            }

            val paidPaise = if (coveredCells.isNotEmpty()) {
                FeePolicyConfig.rupeesToPaise(
                    coveredCells.sumOf { (it.paidAmount + it.concessionAllocated).coerceAtMost(it.scheduledAmount) }
                )
            } else {
                val alloc = min(scheduledPaise, unallocatedPaidPoolPaise)
                unallocatedPaidPoolPaise = (unallocatedPaidPoolPaise - alloc).coerceAtLeast(0L)
                alloc
            }

            val remainingDuePaise = (scheduledPaise - paidPaise).coerceAtLeast(0L)
            val (_, finePaise) = if (remainingDuePaise > 0L && part.dueDateIso.isNotBlank()) {
                computeLineLateFine(
                    lateFineSpec = policy.lateFinePolicy,
                    headKey = FeeHeadType.TUITION.wireKey,
                    netOverdueAmountPaise = remainingDuePaise,
                    dueDateIso = part.dueDateIso,
                    asOfDateIso = effectiveAsOf,
                    effectiveFromDateIso = policy.effectiveFromDateIso,
                    roundingMode = policy.roundingMode,
                    schoolCalendar = schoolCalendar
                )
            } else {
                0 to 0L
            }

            val status = when {
                scheduledPaise <= 0L || remainingDuePaise <= 0L -> InstallmentStatus.PAID
                paidPaise > 0L && remainingDuePaise > 0L -> {
                    if (part.dueDateIso.isNotBlank() && isIsoDate(part.dueDateIso) && effectiveAsOf > part.dueDateIso) {
                        InstallmentStatus.OVERDUE
                    } else {
                        InstallmentStatus.PARTIAL
                    }
                }
                part.dueDateIso.isNotBlank() && isIsoDate(part.dueDateIso) -> {
                    when {
                        effectiveAsOf > part.dueDateIso -> InstallmentStatus.OVERDUE
                        effectiveAsOf == part.dueDateIso -> InstallmentStatus.DUE
                        else -> InstallmentStatus.UPCOMING
                    }
                }
                else -> InstallmentStatus.DUE
            }

            ComputedInstallmentPart(
                planId = plan.id,
                planName = plan.name,
                partIndex = part.partIndex,
                label = part.label,
                dueDateIso = part.dueDateIso,
                coveredMonths = part.coveredMonths,
                scheduledPaise = scheduledPaise,
                discountPaise = 0L,
                netPayablePaise = scheduledPaise,
                paidPaise = paidPaise,
                remainingDuePaise = remainingDuePaise,
                lateFinePaise = finePaise,
                status = status
            )
        }
    }

    internal fun distributeFlatAmountPaise(
        totalFlatPaise: Long,
        lineBasesPaise: List<Long>,
        applicableFlags: List<Boolean>,
        rounding: FeeRoundingMode
    ): List<Long> {
        if (lineBasesPaise.isEmpty() || totalFlatPaise <= 0L) return List(lineBasesPaise.size) { 0L }
        val safeBases = lineBasesPaise.map { it.coerceAtLeast(0L) }
        val eligibleIndices = safeBases.indices.filter { i ->
            (applicableFlags.getOrNull(i) == true) && safeBases[i] > 0L
        }
        if (eligibleIndices.isEmpty()) return List(lineBasesPaise.size) { 0L }
        val applicableTotal = eligibleIndices.sumOf { safeBases[it] }
        if (applicableTotal <= 0L) return List(lineBasesPaise.size) { 0L }

        val target = FeePolicyConfig
            .roundPaiseToWholeRupeePaise(min(totalFlatPaise, applicableTotal), rounding)
            .coerceIn(0L, applicableTotal)
        if (target <= 0L) return List(lineBasesPaise.size) { 0L }

        val alloc = LongArray(safeBases.size)
        for (i in eligibleIndices) {
            val rawShare = (target * safeBases[i]) / applicableTotal
            alloc[i] = FeePolicyConfig.roundPaiseToWholeRupeePaise(rawShare, rounding).coerceIn(0L, safeBases[i])
        }

        var diff = target - alloc.sum()
        while (diff > 0L) {
            var progressed = false
            for (k in eligibleIndices.lastIndex downTo 0) {
                val i = eligibleIndices[k]
                val headroom = safeBases[i] - alloc[i]
                if (headroom <= 0L) continue
                val step = if (diff >= 100L && headroom >= 100L) 100L else min(diff, headroom)
                alloc[i] += step
                diff -= step
                progressed = true
                if (diff == 0L) break
            }
            if (!progressed) break
        }
        while (diff < 0L) {
            var progressed = false
            for (k in eligibleIndices.lastIndex downTo 0) {
                val i = eligibleIndices[k]
                if (alloc[i] <= 0L) continue
                val need = -diff
                val step = if (need >= 100L && alloc[i] >= 100L) 100L else min(need, alloc[i])
                alloc[i] -= step
                diff += step
                progressed = true
                if (diff == 0L) break
            }
            if (!progressed) break
        }
        return alloc.toList()
    }

    /**
     * Master calculation function implementing the exact order of calculation:
     * `base fee -> sibling discount -> scholarship/concession -> manual concession -> (installment split) -> late fine on remaining net overdue amount -> payment allocation`
     *
     * Golden Property: When `policy.isAllOff == true` (default for every school that configures nothing),
     * sibling discount = 0, scholarship concession = 0, late fine = 0, one-time fees = 0, and
     * net payable equals `baseTotal - manualReceiptConcession` identically to pre-existing behaviour.
     */
    fun evaluateFeeCalculation(
        policy: FeePolicyConfig,
        student: StudentEntity?,
        studentDocId: String,
        session: String,
        asOfDateIso: String,
        inputLines: List<FeePolicyInputLine>,
        allSchoolStudentsWithDocIds: List<Pair<String, StudentEntity>> = emptyList(),
        classOrder: List<String> = emptyList(),
        override: StudentFeeOverride? = null,
        receiptsForStudent: List<FeeReceiptRecord> = emptyList(),
        schoolCalendar: SchoolCalendarConfig? = null,
        confirmHeuristicSiblingDiscount: Boolean = false,
        applySiblingDiscountToggle: Boolean = true,
        waiveLateFine: Boolean = false,
        lateFineWaiveAmountPaiseOverride: Long? = null,
        manualReceiptConcessionPaise: Long = 0L,
        amountPaidEnteredPaise: Long? = null,
        accountForInstallments: StudentFeeAccountSummary? = null,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        manualConcessionTargetLineId: String = ""
    ): FeePolicyCalculationResult {
        val effectiveAsOf = resolveEffectiveAsOfDateIso(asOfDateIso, student)
        val policyActive = isPolicyEffectiveOn(policy, effectiveAsOf)
        val effectivePolicy = if (policyActive) policy else FeePolicyConfig.allOff(policy.schoolId)
        val rounding = effectivePolicy.roundingMode

        val applicableBaseForSiblingEst = inputLines.sumOf { line ->
            if (isHeadApplicable(line.headKey, effectivePolicy.siblingDiscountPolicy.applicableHeads)) {
                line.baseAmountPaise.coerceAtLeast(0L)
            } else {
                0L
            }
        }

        val siblingSuggestion = if (student != null && effectivePolicy.siblingDiscountPolicy.enabled) {
            evaluateSiblingSuggestion(
                policy = effectivePolicy,
                student = student,
                studentDocId = studentDocId,
                allSchoolStudentsWithDocIds = allSchoolStudentsWithDocIds,
                classOrder = classOrder,
                estimatedApplicableBasePaise = applicableBaseForSiblingEst
            )
        } else {
            null
        }

        val shouldApplySiblingDiscount = applySiblingDiscountToggle &&
            siblingSuggestion != null &&
            siblingSuggestion.eligibleTier != null &&
            (siblingSuggestion.isExplicitlyLinked || confirmHeuristicSiblingDiscount)

        val activeConcessionType = if (effectivePolicy.concessionPolicy.enabled) {
            resolveActiveStudentConcessionType(
                policy = effectivePolicy,
                studentDocId = studentDocId,
                session = session,
                asOfDateIso = effectiveAsOf,
                override = override
            )
        } else {
            null
        }

        val siblingTier = if (shouldApplySiblingDiscount) siblingSuggestion?.eligibleTier else null
        val roundedBases = inputLines.map { line ->
            FeePolicyConfig.roundPaiseToWholeRupeePaise(line.baseAmountPaise.coerceAtLeast(0L), rounding)
        }
        val siblingApplicableFlags = inputLines.map { line ->
            siblingTier != null && isHeadApplicable(line.headKey, effectivePolicy.siblingDiscountPolicy.applicableHeads)
        }
        val concessionApplicableFlags = inputLines.map { line ->
            activeConcessionType != null && isHeadApplicable(line.headKey, activeConcessionType.applicableHeads)
        }

        val flatSiblingDist = if (siblingTier?.mode == PolicyDiscountValueMode.FLAT_PAISE) {
            distributeFlatAmountPaise(siblingTier.flatAmountPaise, roundedBases, siblingApplicableFlags, rounding)
        } else {
            List(inputLines.size) { 0L }
        }
        val flatConcessionDist = if (activeConcessionType?.mode == PolicyDiscountValueMode.FLAT_PAISE) {
            distributeFlatAmountPaise(activeConcessionType.flatAmountPaise, roundedBases, concessionApplicableFlags, rounding)
        } else {
            List(inputLines.size) { 0L }
        }

        val maxDiscountCapPct = effectivePolicy.concessionPolicy.maxDiscountCapPercent.coerceIn(1, 100)
        val stackingMode = effectivePolicy.siblingDiscountPolicy.stackingMode

        // Pass 1: base -> sibling discount -> scholarship/concession (with stacking & cap)
        val siblingDiscPerLine = LongArray(inputLines.size)
        val scholarshipDiscPerLine = LongArray(inputLines.size)
        val netAfterAutoPerLine = LongArray(inputLines.size)

        for (idx in inputLines.indices) {
            val basePaise = roundedBases[idx]
            if (basePaise <= 0L) continue

            val rawSiblingDiscPaise = if (siblingTier != null && siblingApplicableFlags[idx]) {
                when (siblingTier.mode) {
                    PolicyDiscountValueMode.PERCENT ->
                        (basePaise * siblingTier.percentBps.coerceIn(0, 10_000).toLong()) / 10_000L
                    PolicyDiscountValueMode.FLAT_PAISE -> flatSiblingDist[idx]
                }
            } else {
                0L
            }.coerceAtMost(basePaise)

            val rawScholarshipDiscPaise = if (activeConcessionType != null && concessionApplicableFlags[idx]) {
                when (activeConcessionType.mode) {
                    PolicyDiscountValueMode.PERCENT ->
                        (basePaise * activeConcessionType.percentBps.coerceIn(0, 10_000).toLong()) / 10_000L
                    PolicyDiscountValueMode.FLAT_PAISE -> flatConcessionDist[idx]
                }
            } else {
                0L
            }.coerceAtMost(basePaise)

            val maxAllowedLineDiscount = (basePaise * maxDiscountCapPct.toLong()) / 100L
            val (unroundedSibPaise, unroundedConcPaise) = when (stackingMode) {
                DiscountStackingMode.BEST_OF -> {
                    if (rawSiblingDiscPaise >= rawScholarshipDiscPaise) {
                        min(rawSiblingDiscPaise, maxAllowedLineDiscount) to 0L
                    } else {
                        0L to min(rawScholarshipDiscPaise, maxAllowedLineDiscount)
                    }
                }
                DiscountStackingMode.FIRST_ONLY -> {
                    if (rawSiblingDiscPaise > 0L) {
                        min(rawSiblingDiscPaise, maxAllowedLineDiscount) to 0L
                    } else {
                        0L to min(rawScholarshipDiscPaise, maxAllowedLineDiscount)
                    }
                }
                DiscountStackingMode.STACK -> {
                    val cappedSib = min(rawSiblingDiscPaise, maxAllowedLineDiscount)
                    val remainingCap = (maxAllowedLineDiscount - cappedSib).coerceAtLeast(0L)
                    val cappedConc = min(rawScholarshipDiscPaise, remainingCap)
                    cappedSib to cappedConc
                }
            }

            val sib = FeePolicyConfig.roundPaiseToWholeRupeePaise(unroundedSibPaise, rounding)
                .coerceAtMost(basePaise)
            val conc = FeePolicyConfig.roundPaiseToWholeRupeePaise(unroundedConcPaise, rounding)
                .coerceAtMost((basePaise - sib).coerceAtLeast(0L))
            siblingDiscPerLine[idx] = sib
            scholarshipDiscPerLine[idx] = conc
            netAfterAutoPerLine[idx] = (basePaise - sib - conc).coerceAtLeast(0L)
        }

        // Pass 2: manual receipt concession BEFORE late fine so late fine is computed only on remaining net overdue
        val netAfterAutoList = netAfterAutoPerLine.toList()
        val netAfterAutoDiscountsPaise = netAfterAutoList.sum()
        val roundedManualRequested = FeePolicyConfig.roundPaiseToWholeRupeePaise(
            manualReceiptConcessionPaise.coerceAtLeast(0L),
            rounding
        )
        val targetManualIdx = if (manualConcessionTargetLineId.isNotBlank()) {
            inputLines.indexOfFirst { it.lineId == manualConcessionTargetLineId }
        } else {
            -1
        }
        val manualAllocPerLine = LongArray(inputLines.size)
        val effectiveManualConcPaise = if (roundedManualRequested <= 0L || netAfterAutoDiscountsPaise <= 0L) {
            0L
        } else if (targetManualIdx >= 0) {
            val applied = roundedManualRequested.coerceAtMost(netAfterAutoPerLine[targetManualIdx])
            manualAllocPerLine[targetManualIdx] = applied
            applied
        } else {
            val capped = roundedManualRequested.coerceAtMost(netAfterAutoDiscountsPaise)
            val dist = distributeFlatAmountPaise(
                totalFlatPaise = capped,
                lineBasesPaise = netAfterAutoList,
                applicableFlags = netAfterAutoList.map { it > 0L },
                rounding = rounding
            )
            for (i in dist.indices) manualAllocPerLine[i] = dist[i]
            dist.sum()
        }

        // Pass 3: late fine on remaining net overdue amount per line
        val evaluatedLines = inputLines.mapIndexed { idx, line ->
            val basePaise = roundedBases[idx]
            if (basePaise <= 0L) {
                return@mapIndexed FeePolicyLineEvaluation(
                    lineId = line.lineId,
                    headKey = line.headKey,
                    title = line.title,
                    monthCode = line.monthCode,
                    dueDateIso = line.explicitDueDateIso,
                    basePaise = 0L,
                    siblingDiscountPaise = 0L,
                    scholarshipConcessionPaise = 0L,
                    netBeforeFinePaise = 0L,
                    overdueDays = 0,
                    lateFinePaise = 0L,
                    totalNetWithFinePaise = 0L,
                    isRefundableOneTime = line.isRefundableOneTime
                )
            }

            val netBeforeFinePaise = (netAfterAutoPerLine[idx] - manualAllocPerLine[idx]).coerceAtLeast(0L)
            val effectiveDueDateIso = line.explicitDueDateIso.ifBlank {
                if (line.monthCode.isNotBlank()) {
                    resolveMonthlyHeadDueDateIso(
                        session = session,
                        monthCode = line.monthCode,
                        headKey = line.headKey,
                        lateFineSpec = effectivePolicy.lateFinePolicy
                    )
                } else {
                    ""
                }
            }

            val (overdueDays, lineFinePaise) = computeLineLateFine(
                lateFineSpec = effectivePolicy.lateFinePolicy,
                headKey = line.headKey,
                netOverdueAmountPaise = netBeforeFinePaise,
                dueDateIso = effectiveDueDateIso,
                asOfDateIso = effectiveAsOf,
                effectiveFromDateIso = effectivePolicy.effectiveFromDateIso,
                roundingMode = rounding,
                schoolCalendar = schoolCalendar
            )

            FeePolicyLineEvaluation(
                lineId = line.lineId,
                headKey = line.headKey,
                title = line.title,
                monthCode = line.monthCode,
                dueDateIso = effectiveDueDateIso,
                basePaise = basePaise,
                siblingDiscountPaise = siblingDiscPerLine[idx],
                scholarshipConcessionPaise = scholarshipDiscPerLine[idx],
                netBeforeFinePaise = netBeforeFinePaise,
                overdueDays = overdueDays,
                lateFinePaise = lineFinePaise,
                totalNetWithFinePaise = netBeforeFinePaise + lineFinePaise,
                isRefundableOneTime = line.isRefundableOneTime
            )
        }

        val baseTotalPaise = evaluatedLines.sumOf { it.basePaise }
        val siblingDiscountTotalPaise = evaluatedLines.sumOf { it.siblingDiscountPaise }
        val scholarshipConcessionTotalPaise = evaluatedLines.sumOf { it.scholarshipConcessionPaise }
        val combinedAutoDiscountPaise = siblingDiscountTotalPaise + scholarshipConcessionTotalPaise

        val totalDiscountPaise = combinedAutoDiscountPaise + effectiveManualConcPaise
        val netFeeBeforeFinePaise = (baseTotalPaise - totalDiscountPaise).coerceAtLeast(0L)

        val lateFineComputedPaise = evaluatedLines.sumOf { it.lateFinePaise }
        val lateFineWaivedPaise = when {
            !waiveLateFine || lateFineComputedPaise <= 0L -> 0L
            lateFineWaiveAmountPaiseOverride != null ->
                FeePolicyConfig.roundPaiseToWholeRupeePaise(lateFineWaiveAmountPaiseOverride, rounding)
                    .coerceIn(0L, lateFineComputedPaise)
            else -> lateFineComputedPaise
        }
        val lateFineChargedPaise = (lateFineComputedPaise - lateFineWaivedPaise).coerceAtLeast(0L)

        val oneTimeFeeTotalPaise = evaluatedLines
            .filter { it.headKey.startsWith(OneTimeFeeHeadSpec.ONE_TIME_HEAD_PREFIX) }
            .sumOf { it.netBeforeFinePaise }
        val refundableCautionTotalPaise = evaluatedLines
            .filter { it.isRefundableOneTime }
            .sumOf { it.netBeforeFinePaise }

        val netPayableTotalPaise = netFeeBeforeFinePaise + lateFineChargedPaise
        val amountPaidAllocatedPaise = (amountPaidEnteredPaise ?: netPayableTotalPaise)
            .let { FeePolicyConfig.roundPaiseToWholeRupeePaise(it, rounding) }
            .coerceIn(0L, netPayableTotalPaise)
        val balanceRemainingPaise = (netPayableTotalPaise - amountPaidAllocatedPaise).coerceAtLeast(0L)

        val oneTimeStatuses = if (student != null && effectivePolicy.oneTimeAdmissionPolicy.enabled) {
            evaluateOneTimeFeeHeads(
                policy = effectivePolicy,
                student = student,
                studentDocId = studentDocId,
                receiptsForStudent = receiptsForStudent,
                aliasSet = aliasSet
            )
        } else {
            emptyList()
        }

        val installments = if (student != null && accountForInstallments != null && effectivePolicy.installmentPolicy.enabled) {
            computeInstallmentSchedule(
                policy = effectivePolicy,
                student = student,
                studentDocId = studentDocId,
                account = accountForInstallments,
                asOfDateIso = effectiveAsOf,
                override = override,
                schoolCalendar = schoolCalendar,
                aliasSet = aliasSet
            )
        } else {
            emptyList()
        }

        return FeePolicyCalculationResult(
            policyVersion = effectivePolicy.policyRevision,
            policyEffectiveFromIso = effectivePolicy.effectiveFromDateIso,
            roundingMode = rounding,
            lineEvaluations = evaluatedLines,
            baseTotalPaise = baseTotalPaise,
            siblingDiscountTotalPaise = siblingDiscountTotalPaise,
            scholarshipConcessionTotalPaise = scholarshipConcessionTotalPaise,
            combinedAutoDiscountPaise = combinedAutoDiscountPaise,
            manualReceiptConcessionPaise = effectiveManualConcPaise,
            totalDiscountPaise = totalDiscountPaise,
            netFeeBeforeFinePaise = netFeeBeforeFinePaise,
            lateFineComputedPaise = lateFineComputedPaise,
            lateFineWaivedPaise = lateFineWaivedPaise,
            lateFineChargedPaise = lateFineChargedPaise,
            oneTimeFeeTotalPaise = oneTimeFeeTotalPaise,
            refundableCautionTotalPaise = refundableCautionTotalPaise,
            netPayableTotalPaise = netPayableTotalPaise,
            amountPaidAllocatedPaise = amountPaidAllocatedPaise,
            balanceRemainingPaise = balanceRemainingPaise,
            siblingSuggestion = siblingSuggestion,
            siblingDiscountApplied = shouldApplySiblingDiscount && siblingDiscountTotalPaise > 0L,
            appliedConcessionType = activeConcessionType,
            installments = installments,
            oneTimeFeeStatuses = oneTimeStatuses
        )
    }

    /**
     * Computes the total late fine (in paise and whole rupees) currently overdue on a student's
     * unpaid `StudentFeeAccountSummary` cells as of [todayIso].
     * Used by Dues screens, Home card, Parent `ChildSummaryEngine`, and M7 `StudentLeavingEngine`.
     */
    fun computeAccountOverdueLateFinePaise(
        policy: FeePolicyConfig?,
        student: StudentEntity?,
        session: String,
        account: StudentFeeAccountSummary,
        todayIso: String,
        schoolCalendar: SchoolCalendarConfig? = null
    ): Long {
        if (policy == null || !policy.lateFinePolicy.enabled || account.totalRemainingDue <= 0) return 0L
        val effectiveAsOf = resolveEffectiveAsOfDateIso(todayIso, student)
        if (!isPolicyEffectiveOn(policy, effectiveAsOf)) return 0L

        val seenKeys = LinkedHashSet<String>()
        val dueCells = buildList {
            account.previousSessionDueCell
                ?.takeIf { it.remainingDue > 0 && seenKeys.add(it.cellKey) }
                ?.let { add(it) }
            for (cell in account.allCells) {
                if (cell.remainingDue > 0 && seenKeys.add(cell.cellKey)) {
                    add(cell)
                }
            }
        }
        if (dueCells.isEmpty()) return 0L

        return dueCells.sumOf { cell ->
            val dueDateIso = resolveMonthlyHeadDueDateIso(
                session = session,
                monthCode = cell.monthCode,
                headKey = cell.headType.wireKey,
                lateFineSpec = policy.lateFinePolicy
            )
            if (dueDateIso.isBlank()) {
                0L
            } else {
                val (_, finePaise) = computeLineLateFine(
                    lateFineSpec = policy.lateFinePolicy,
                    headKey = cell.headType.wireKey,
                    netOverdueAmountPaise = FeePolicyConfig.rupeesToPaise(cell.remainingDue),
                    dueDateIso = dueDateIso,
                    asOfDateIso = effectiveAsOf,
                    effectiveFromDateIso = policy.effectiveFromDateIso,
                    roundingMode = policy.roundingMode,
                    schoolCalendar = schoolCalendar
                )
                finePaise
            }
        }
    }

    /**
     * Validates a `FeePolicyConfig` before saving in Settings UI.
     */
    fun validatePolicy(policy: FeePolicyConfig): List<FeePolicyValidationIssue> {
        val issues = mutableListOf<FeePolicyValidationIssue>()

        if (policy.effectiveFromDateIso.isNotBlank() && !isIsoDate(policy.effectiveFromDateIso)) {
            issues += FeePolicyValidationIssue(
                sectionKey = "GENERAL",
                fieldKey = "effectiveFromDateIso",
                messageEn = "Effective-from date must be a valid YYYY-MM-DD date.",
                messageHi = "प्रभावी तिथि YYYY-MM-DD प्रारूप में होनी चाहिए।"
            )
        }

        // 1. Late Fine validation
        val lf = policy.lateFinePolicy
        if (lf.enabled) {
            if (lf.defaultDueDayOfMonth !in 1..28 && lf.dueDayByHead.values.none { it in 1..28 }) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "LATE_FINE",
                    fieldKey = "defaultDueDayOfMonth",
                    messageEn = "Late fine is ON: enter a due day of month between 1 and 28.",
                    messageHi = "विलंब शुल्क चालू है: माह की देय तिथि (1 से 28 के बीच) दर्ज करें।"
                )
            }
            if (lf.mode.isPercentage) {
                if (lf.percentBps !in 1..10_000) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "LATE_FINE",
                        fieldKey = "percentBps",
                        messageEn = "Late fine percentage must be greater than 0% and at most 100%.",
                        messageHi = "विलंब शुल्क प्रतिशत 0% से अधिक और अधिकतम 100% होना चाहिए।"
                    )
                }
            } else {
                if (lf.amountPaise <= 0L) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "LATE_FINE",
                        fieldKey = "amountPaise",
                        messageEn = "Late fine amount must be greater than ₹0 when Late Fine is ON.",
                        messageHi = "विलंब शुल्क चालू होने पर राशि ₹0 से अधिक होनी चाहिए।"
                    )
                }
            }
            if (lf.graceDays < 0 || lf.graceDays > 365) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "LATE_FINE",
                    fieldKey = "graceDays",
                    messageEn = "Grace period must be between 0 and 365 days.",
                    messageHi = "छूट अवधि (Grace days) 0 से 365 दिन के बीच होनी चाहिए।"
                )
            }
            if (lf.maxCapMode == LateFineCapMode.FIXED_AMOUNT && lf.maxCapPaise <= 0L) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "LATE_FINE",
                    fieldKey = "maxCapPaise",
                    messageEn = "Enter a maximum cap amount greater than ₹0 or choose 'No maximum cap'.",
                    messageHi = "अधिकतम सीमा राशि ₹0 से अधिक दर्ज करें या 'कोई सीमा नहीं' चुनें।"
                )
            }
            if (lf.maxCapMode == LateFineCapMode.PERCENT_OF_FEE && lf.maxCapPercentBps !in 1..10_000) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "LATE_FINE",
                    fieldKey = "maxCapPercentBps",
                    messageEn = "Maximum cap percentage must be between 0.1% and 100%.",
                    messageHi = "अधिकतम सीमा प्रतिशत 0.1% से 100% के बीच होना चाहिए।"
                )
            }
        }

        // 2. Installments validation
        val inst = policy.installmentPolicy
        if (inst.enabled) {
            if (inst.plans.isEmpty()) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "INSTALLMENTS",
                    fieldKey = "plans",
                    messageEn = "Installments is ON: add at least one installment plan.",
                    messageHi = "किस्त नियम चालू है: कम से कम एक किस्त योजना जोड़ें।"
                )
            }
            inst.plans.forEach { plan ->
                if (plan.name.isBlank()) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "INSTALLMENTS",
                        fieldKey = "plan_${plan.id}_name",
                        messageEn = "Every installment plan must have a name.",
                        messageHi = "प्रत्येक किस्त योजना का नाम होना आवश्यक है।"
                    )
                }
                if (plan.parts.isEmpty()) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "INSTALLMENTS",
                        fieldKey = "plan_${plan.id}_parts",
                        messageEn = "Plan '${plan.name}' must have at least one installment part.",
                        messageHi = "योजना '${plan.name}' में कम से कम एक किस्त भाग होना चाहिए।"
                    )
                } else {
                    val usesPercentShares = plan.parts.any { it.shareBps > 0 } &&
                        plan.parts.all { it.fixedAmountPaise == 0L && it.coveredMonths.isEmpty() }
                    if (usesPercentShares) {
                        val totalBps = plan.parts.sumOf { it.shareBps }
                        if (totalBps != 10_000) {
                            issues += FeePolicyValidationIssue(
                                sectionKey = "INSTALLMENTS",
                                fieldKey = "plan_${plan.id}_shareBps",
                                messageEn = "Installment shares in '${plan.name}' must total 100% (currently ${formatBpsPercent(totalBps)}%).",
                                messageHi = "'${plan.name}' में किस्त प्रतिशत का योग 100% होना चाहिए (अभी ${formatBpsPercent(totalBps)}%)।"
                            )
                        }
                    }
                    plan.parts.forEach { part ->
                        if (part.dueDateIso.isNotBlank() && !isIsoDate(part.dueDateIso)) {
                            issues += FeePolicyValidationIssue(
                                sectionKey = "INSTALLMENTS",
                                fieldKey = "plan_${plan.id}_part_${part.partIndex}_dueDate",
                                messageEn = "Installment '${part.label}' due date must be YYYY-MM-DD.",
                                messageHi = "किस्त '${part.label}' की देय तिथि YYYY-MM-DD प्रारूप में होनी चाहिए।"
                            )
                        }
                    }
                }
            }
        }

        // 3. Sibling Discount validation
        val sib = policy.siblingDiscountPolicy
        if (sib.enabled) {
            if (sib.tiers.isEmpty()) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "SIBLING_DISCOUNT",
                    fieldKey = "tiers",
                    messageEn = "Sibling discount is ON: configure at least one sibling tier (e.g. 2nd child).",
                    messageHi = "भाई-बहन छूट चालू है: कम से कम एक छूट स्तर (जैसे दूसरा बच्चा) जोड़ें।"
                )
            }
            sib.tiers.forEach { tier ->
                if (tier.mode == PolicyDiscountValueMode.PERCENT && tier.percentBps !in 1..10_000) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "SIBLING_DISCOUNT",
                        fieldKey = "tier_${tier.siblingOrder}",
                        messageEn = "Sibling tier #${tier.siblingOrder} percentage must be between 0.1% and 100%.",
                        messageHi = "भाई-बहन स्तर #${tier.siblingOrder} का प्रतिशत 0.1% से 100% के बीच होना चाहिए।"
                    )
                } else if (tier.mode == PolicyDiscountValueMode.FLAT_PAISE && tier.flatAmountPaise <= 0L) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "SIBLING_DISCOUNT",
                        fieldKey = "tier_${tier.siblingOrder}",
                        messageEn = "Sibling tier #${tier.siblingOrder} amount must be greater than ₹0.",
                        messageHi = "भाई-बहन स्तर #${tier.siblingOrder} की राशि ₹0 से अधिक होनी चाहिए।"
                    )
                }
            }
        }

        // 4. Scholarship / Concession validation
        val conc = policy.concessionPolicy
        if (conc.enabled) {
            if (conc.maxDiscountCapPercent !in 1..100) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "CONCESSION",
                    fieldKey = "maxDiscountCapPercent",
                    messageEn = "Maximum combined discount cap must be between 1% and 100%.",
                    messageHi = "अधिकतम कुल छूट सीमा 1% से 100% के बीच होनी चाहिए।"
                )
            }
            if (conc.types.isEmpty()) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "CONCESSION",
                    fieldKey = "types",
                    messageEn = "Scholarship / Concession is ON: add at least one concession type.",
                    messageHi = "छात्रवृत्ति / छूट नियम चालू है: कम से कम एक छूट प्रकार जोड़ें।"
                )
            }
            conc.types.forEach { t ->
                if (t.name.isBlank()) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "CONCESSION",
                        fieldKey = "type_${t.id}_name",
                        messageEn = "Concession type name cannot be empty.",
                        messageHi = "छूट प्रकार का नाम खाली नहीं हो सकता।"
                    )
                }
                if (t.mode == PolicyDiscountValueMode.PERCENT && t.percentBps !in 1..10_000) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "CONCESSION",
                        fieldKey = "type_${t.id}_value",
                        messageEn = "Concession '${t.name}' percentage must be between 0.1% and 100%.",
                        messageHi = "छूट '${t.name}' का प्रतिशत 0.1% से 100% के बीच होना चाहिए।"
                    )
                } else if (t.mode == PolicyDiscountValueMode.FLAT_PAISE && t.flatAmountPaise <= 0L) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "CONCESSION",
                        fieldKey = "type_${t.id}_value",
                        messageEn = "Concession '${t.name}' amount must be greater than ₹0.",
                        messageHi = "छूट '${t.name}' की राशि ₹0 से अधिक होनी चाहिए।"
                    )
                }
            }
        }

        // 5. One-Time / Admission Fees validation
        val oneTime = policy.oneTimeAdmissionPolicy
        if (oneTime.enabled) {
            if (oneTime.heads.isEmpty()) {
                issues += FeePolicyValidationIssue(
                    sectionKey = "ONE_TIME_FEES",
                    fieldKey = "heads",
                    messageEn = "Admission / One-Time Fees is ON: add at least one fee head.",
                    messageHi = "प्रवेश / एकमुश्त शुल्क चालू है: कम से कम एक शुल्क मद जोड़ें।"
                )
            }
            oneTime.heads.forEach { h ->
                if (h.name.isBlank()) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "ONE_TIME_FEES",
                        fieldKey = "head_${h.id}_name",
                        messageEn = "One-time fee head name cannot be empty.",
                        messageHi = "एकमुश्त शुल्क मद का नाम खाली नहीं हो सकता।"
                    )
                }
                if (h.defaultAmountPaise <= 0L && h.amountByClassPaise.values.none { it > 0L }) {
                    issues += FeePolicyValidationIssue(
                        sectionKey = "ONE_TIME_FEES",
                        fieldKey = "head_${h.id}_amount",
                        messageEn = "One-time fee '${h.name}' must have an amount greater than ₹0.",
                        messageHi = "एकमुश्त शुल्क '${h.name}' की राशि ₹0 से अधिक होनी चाहिए।"
                    )
                }
            }
        }

        return issues
    }

    // =========================================================================
    // PLAIN-LANGUAGE SUMMARY GENERATORS (BILINGUAL EN / HI)
    // =========================================================================

    fun summarizeLateFineRule(spec: LateFinePolicySpec, isHindi: Boolean): String {
        if (!spec.enabled) return if (isHindi) "बंद (OFF)" else "OFF"
        val rateText = if (spec.mode.isPercentage) {
            "${formatBpsPercent(spec.percentBps)}%"
        } else {
            "₹${spec.amountPaise / 100L}"
        }
        val modeSuffixEn = when (spec.mode) {
            LateFineMode.FLAT_ONCE -> "$rateText flat once"
            LateFineMode.PER_DAY -> "$rateText per day"
            LateFineMode.PER_WEEK -> "$rateText per week"
            LateFineMode.PER_MONTH -> "$rateText per month"
            LateFineMode.PERCENT_ONCE -> "$rateText of overdue fee once"
            LateFineMode.PERCENT_PER_MONTH -> "$rateText of overdue fee per month"
        }
        val modeSuffixHi = when (spec.mode) {
            LateFineMode.FLAT_ONCE -> "$rateText एक बार"
            LateFineMode.PER_DAY -> "$rateText प्रति दिन"
            LateFineMode.PER_WEEK -> "$rateText प्रति सप्ताह"
            LateFineMode.PER_MONTH -> "$rateText प्रति माह"
            LateFineMode.PERCENT_ONCE -> "बकाया का $rateText एक बार"
            LateFineMode.PERCENT_PER_MONTH -> "बकाया का $rateText प्रति माह"
        }
        val graceEn = if (spec.graceDays > 0) " after ${spec.graceDays} days grace" else ""
        val graceHi = if (spec.graceDays > 0) ", ${spec.graceDays} दिन छूट अवधि के बाद" else ""
        val capEn = when (spec.maxCapMode) {
            LateFineCapMode.NONE -> ""
            LateFineCapMode.FIXED_AMOUNT -> ", max ₹${spec.maxCapPaise / 100L}"
            LateFineCapMode.PERCENT_OF_FEE -> ", max ${formatBpsPercent(spec.maxCapPercentBps)}% of fee"
        }
        val capHi = when (spec.maxCapMode) {
            LateFineCapMode.NONE -> ""
            LateFineCapMode.FIXED_AMOUNT -> ", अधिकतम ₹${spec.maxCapPaise / 100L}"
            LateFineCapMode.PERCENT_OF_FEE -> ", अधिकतम ${formatBpsPercent(spec.maxCapPercentBps)}%"
        }
        return if (isHindi) {
            "विलंब शुल्क: $modeSuffixHi$graceHi$capHi"
        } else {
            "Late fine: $modeSuffixEn$graceEn$capEn"
        }
    }

    fun summarizeInstallmentRule(spec: InstallmentPolicySpec, isHindi: Boolean): String {
        if (!spec.enabled) return if (isHindi) "बंद (OFF — मासिक ग्रिड)" else "OFF (Monthly fee grid)"
        if (spec.plans.isEmpty()) {
            return if (isHindi) "चालू — कोई किस्त योजना नहीं जोड़ी गई" else "ON — No installment plans configured yet"
        }
        val summary = spec.plans.joinToString(", ") { "${it.name} (${it.parts.size})" }
        return if (isHindi) {
            "किस्त योजनाएं (${spec.plans.size}): $summary"
        } else {
            "Installments (${spec.plans.size} plan(s)): $summary"
        }
    }

    fun summarizeSiblingDiscountRule(spec: SiblingDiscountPolicySpec, isHindi: Boolean): String {
        if (!spec.enabled) return if (isHindi) "बंद (OFF)" else "OFF"
        if (spec.tiers.isEmpty()) {
            return if (isHindi) "चालू — कोई स्तर नहीं जोड़ा गया" else "ON — No sibling tiers configured yet"
        }
        val tiersText = spec.tiers.joinToString(", ") { tier ->
            val ordLabel = when (tier.siblingOrder) {
                2 -> if (isHindi) "2nd बच्चा" else "2nd child"
                3 -> if (isHindi) "3rd बच्चा" else "3rd child"
                else -> if (isHindi) "${tier.siblingOrder}th+ बच्चा" else "${tier.siblingOrder}th+ child"
            }
            val valLabel = if (tier.mode == PolicyDiscountValueMode.PERCENT) {
                "${formatBpsPercent(tier.percentBps)}%"
            } else {
                "₹${tier.flatAmountPaise / 100L}"
            }
            "$ordLabel: $valLabel"
        }
        return if (isHindi) {
            "भाई-बहन छूट: $tiersText"
        } else {
            "Sibling discount: $tiersText"
        }
    }

    fun summarizeConcessionRule(spec: ConcessionPolicySpec, isHindi: Boolean): String {
        if (!spec.enabled) return if (isHindi) "बंद (OFF)" else "OFF"
        if (spec.types.isEmpty()) {
            return if (isHindi) "चालू — कोई छात्रवृत्ति प्रकार नहीं जोड़ा गया" else "ON — No scholarship/concession types added yet"
        }
        val names = spec.types.joinToString(", ") { t ->
            val v = if (t.mode == PolicyDiscountValueMode.PERCENT) {
                "${formatBpsPercent(t.percentBps)}%"
            } else {
                "₹${t.flatAmountPaise / 100L}"
            }
            "${t.name} ($v)"
        }
        return if (isHindi) {
            "छात्रवृत्ति / छूट (${spec.types.size}, अधिकतम ${spec.maxDiscountCapPercent}%): $names"
        } else {
            "Scholarship / Concession (${spec.types.size}, cap ${spec.maxDiscountCapPercent}%): $names"
        }
    }

    fun summarizeOneTimeAdmissionRule(spec: OneTimeAdmissionFeePolicySpec, isHindi: Boolean): String {
        if (!spec.enabled) return if (isHindi) "बंद (OFF)" else "OFF"
        if (spec.heads.isEmpty()) {
            return if (isHindi) "चालू — कोई एकमुश्त मद नहीं जोड़ी गई" else "ON — No one-time fee heads added yet"
        }
        val headsText = spec.heads.joinToString(", ") { h ->
            val refTag = if (h.refundable) {
                if (isHindi) " [वापसी योग्य]" else " [Refundable]"
            } else {
                ""
            }
            "${h.name} (₹${h.defaultAmountPaise / 100L}$refTag)"
        }
        return if (isHindi) {
            "एकमुश्त / प्रवेश शुल्क (${spec.heads.size}): $headsText"
        } else {
            "One-time / Admission fees (${spec.heads.size}): $headsText"
        }
    }

    fun formatBpsPercent(bps: Int): String {
        if (bps % 100 == 0) return "${bps / 100}"
        return String.format(Locale.US, "%.2f", bps / 100.0).trimEnd('0').trimEnd('.')
    }

    fun summarizePolicy(policy: FeePolicyConfig, hindi: Boolean): String {
        if (policy.isAllOff) {
            return if (hindi) "सभी फ़ीस नियम बंद (OFF)" else "All fee rules OFF"
        }
        val parts = listOfNotNull(
            if (policy.lateFinePolicy.enabled) summarizeLateFineRule(policy.lateFinePolicy, hindi) else null,
            if (policy.installmentPolicy.enabled) summarizeInstallmentRule(policy.installmentPolicy, hindi) else null,
            if (policy.siblingDiscountPolicy.enabled) summarizeSiblingDiscountRule(policy.siblingDiscountPolicy, hindi) else null,
            if (policy.concessionPolicy.enabled) summarizeConcessionRule(policy.concessionPolicy, hindi) else null,
            if (policy.oneTimeAdmissionPolicy.enabled) summarizeOneTimeAdmissionRule(policy.oneTimeAdmissionPolicy, hindi) else null
        )
        return parts.joinToString(" | ")
    }

    // =========================================================================
    // INTERNAL PURE HELPERS
    // =========================================================================

    private fun isHeadApplicable(headKey: String, applicableHeads: List<String>): Boolean {
        val norm = headKey.trim().uppercase(Locale.US)
        if (norm == FeePolicyConfig.LATE_FINE_HEAD_KEY) return false
        if (applicableHeads.isEmpty()) {
            // When applicableHeads is empty, standard grid heads (TUITION, EXAM_*, TRANSPORT) are eligible
            return !norm.startsWith(OneTimeFeeHeadSpec.ONE_TIME_HEAD_PREFIX)
        }
        return applicableHeads.any { it.equals(norm, ignoreCase = true) }
    }

    private fun computeDiscountFromMode(
        basePaise: Long,
        mode: PolicyDiscountValueMode,
        percentBps: Int,
        flatAmountPaise: Long,
        roundingMode: FeeRoundingMode
    ): Long {
        if (basePaise <= 0L) return 0L
        val raw = when (mode) {
            PolicyDiscountValueMode.PERCENT -> (basePaise * percentBps.coerceIn(0, 10_000).toLong()) / 10_000L
            PolicyDiscountValueMode.FLAT_PAISE -> min(basePaise, flatAmountPaise.coerceAtLeast(0L))
        }
        return FeePolicyConfig.roundPaiseToWholeRupeePaise(raw, roundingMode).coerceAtMost(basePaise)
    }

    private fun resolveSiblingTier(tiers: List<SiblingDiscountTier>, siblingOrder: Int): SiblingDiscountTier? {
        if (siblingOrder < 2 || tiers.isEmpty()) return null
        tiers.firstOrNull { it.siblingOrder == siblingOrder }?.let { return it }
        // For 4th+ child, match highest configured tier <= siblingOrder (e.g. tier 4)
        return tiers.filter { it.siblingOrder <= siblingOrder }.maxByOrNull { it.siblingOrder }
    }

    private fun orderSiblingsForPolicy(
        family: List<Pair<String, StudentEntity>>,
        recipientOrder: SiblingRecipientOrder,
        classOrder: List<String>
    ): List<Pair<String, StudentEntity>> {
        val classIdxMap = classOrder.mapIndexed { idx, name -> name.trim().lowercase(Locale.US) to idx }.toMap()
        return when (recipientOrder) {
            SiblingRecipientOrder.YOUNGER -> {
                // Elder child is #1 (full fee), younger children are #2, #3...
                // Elder has earlier DOB (smaller ISO string) or higher class index
                family.sortedWith { a, b ->
                    val stA = a.second
                    val stB = b.second
                    val dobA = parseDobForComparison(stA.dob)
                    val dobB = parseDobForComparison(stB.dob)
                    if (dobA != null && dobB != null && dobA != dobB) {
                        dobA.compareTo(dobB) // Earlier DOB = elder = index 0
                    } else {
                        val cA = classIdxMap[stA.className.trim().lowercase(Locale.US)] ?: -1
                        val cB = classIdxMap[stB.className.trim().lowercase(Locale.US)] ?: -1
                        if (cA != cB && cA >= 0 && cB >= 0) {
                            cB.compareTo(cA) // Higher class = elder = index 0
                        } else {
                            stA.admNo.compareTo(stB.admNo, ignoreCase = true)
                        }
                    }
                }
            }
            SiblingRecipientOrder.ELDER -> {
                // Younger child is #1, elder children are #2, #3...
                family.sortedWith { a, b ->
                    val stA = a.second
                    val stB = b.second
                    val dobA = parseDobForComparison(stA.dob)
                    val dobB = parseDobForComparison(stB.dob)
                    if (dobA != null && dobB != null && dobA != dobB) {
                        dobB.compareTo(dobA) // Later DOB = younger = index 0
                    } else {
                        val cA = classIdxMap[stA.className.trim().lowercase(Locale.US)] ?: Int.MAX_VALUE
                        val cB = classIdxMap[stB.className.trim().lowercase(Locale.US)] ?: Int.MAX_VALUE
                        if (cA != cB) {
                            cA.compareTo(cB)
                        } else {
                            stA.admNo.compareTo(stB.admNo, ignoreCase = true)
                        }
                    }
                }
            }
            SiblingRecipientOrder.ALL_AFTER_FIRST -> {
                // Order by admission date / admission number
                family.sortedWith(
                    compareBy<Pair<String, StudentEntity>>(
                        { it.second.admissionDate.trim().ifBlank { "9999-99-99" } },
                        { it.second.admNo.trim().lowercase(Locale.US) },
                        { it.first }
                    )
                )
            }
        }
    }

    private fun isDefaultNewAdmissionInSession(
        student: StudentEntity,
        receiptsForStudent: List<FeeReceiptRecord>
    ): Boolean {
        val startYear = parseSessionStartYear(student.session)
        val admDate = student.admissionDate.trim()
        if (startYear != null && isIsoDate(admDate)) {
            val admYear = admDate.substring(0, 4).toIntOrNull()
            if (admYear != null) {
                return admYear >= startYear
            }
        }
        val hasPriorSessionReceipts = receiptsForStudent.any {
            !it.isCancelled && !it.session.equals(student.session, ignoreCase = true)
        }
        return !hasPriorSessionReceipts && student.previousSchool.isNotBlank()
    }

    private fun isWorkingDayOnCalendar(calendar: SchoolCalendarConfig, dateIso: String): Boolean =
        SchoolCalendarEngine.isWorkingDay(calendar, dateIso)

    private fun normalizeTenDigitPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else ""
    }

    private fun parseSessionStartYear(session: String): Int? {
        val match = Regex("^(20\\d{2})").find(session.trim()) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun isIsoDate(raw: String): Boolean =
        raw.length == 10 && raw.matches(Regex("^20\\d{2}-[01]\\d-[0-3]\\d$"))

    private fun parseDobForComparison(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        Regex("^(\\d{4})[-/](\\d{2})[-/](\\d{2})$").matchEntire(clean)?.let { m ->
            return "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
        }
        Regex("^(\\d{2})[-/](\\d{2})[-/](\\d{4})$").matchEntire(clean)?.let { m ->
            return "${m.groupValues[3]}-${m.groupValues[2]}-${m.groupValues[1]}"
        }
        return null
    }

    private fun isoToEpochDay(isoDate: String): Long {
        val parts = isoDate.trim().split('-')
        if (parts.size != 3) return 0L
        val y = parts[0].toIntOrNull() ?: return 0L
        val m = parts[1].toIntOrNull() ?: return 0L
        val d = parts[2].toIntOrNull() ?: return 0L
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 86_400_000L
    }

    private fun epochDayToIso(epochDay: Long): String {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * 86_400_000L
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}

/**
 * Pure helper guaranteeing symmetric, transitive sibling-group linking and clean unlink
 * (never stranding existing family members or leaving a solo student with a dangling group ID).
 */
object FeeSiblingGroupEngine {
    fun computeLinkUpdates(
        allSchoolStudents: List<StudentEntity>,
        targetStudentIds: List<Long>,
        preferredGroupId: String? = null
    ): Pair<String, List<StudentEntity>> {
        val targetSet = targetStudentIds.toSet()
        val selected = allSchoolStudents.filter { it.id in targetSet }
        if (selected.size < 2) return "" to emptyList()

        val existingGroupIds = selected
            .map { it.siblingGroupId.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val mergedMembers = allSchoolStudents.filter { st ->
            st.id in targetSet || (st.siblingGroupId.trim().isNotEmpty() && st.siblingGroupId.trim() in existingGroupIds)
        }

        val finalGroupId = preferredGroupId?.trim()?.takeIf { it.isNotEmpty() }
            ?: selected.firstNotNullOfOrNull { it.siblingGroupId.trim().takeIf { g -> g.isNotEmpty() } }
            ?: "FAM-${java.util.UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"

        return finalGroupId to mergedMembers.map { it.copy(siblingGroupId = finalGroupId) }
    }

    fun computeUnlinkUpdates(
        allSchoolStudents: List<StudentEntity>,
        studentIdToUnlink: Long
    ): List<StudentEntity> {
        val target = allSchoolStudents.firstOrNull { it.id == studentIdToUnlink } ?: return emptyList()
        val oldGroup = target.siblingGroupId.trim()
        val updates = mutableListOf(target.copy(siblingGroupId = ""))
        if (oldGroup.isNotEmpty()) {
            val remaining = allSchoolStudents.filter {
                it.id != studentIdToUnlink && it.siblingGroupId.trim() == oldGroup
            }
            if (remaining.size == 1) {
                updates.add(remaining.first().copy(siblingGroupId = ""))
            }
        }
        return updates
    }
}
