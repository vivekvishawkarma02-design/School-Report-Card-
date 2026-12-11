package com.example.domain

import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * STUDENT REGISTER AND FEE MANAGEMENT
 * Core collection engine, register helpers, and access evaluator.
 * Models live in FeeModels.kt and reporting/queue helpers in FeeReportsAndDuesEngine.kt.
 */

// ============================================================================
// ACCESS EVALUATOR FOR STUDENT REGISTER & FEES
// ============================================================================

object FeeAccessEvaluator {
    fun canViewFees(member: MemberAccessProfile?, schoolDocId: String? = null): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!schoolDocId.isNullOrBlank() && !OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) return false
        return OrgAccessEvaluator.canViewModule(member, AppModule.FEES)
    }

    fun canEditFees(member: MemberAccessProfile?, schoolDocId: String? = null): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!schoolDocId.isNullOrBlank() && !OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) return false
        return OrgAccessEvaluator.canEditModule(member, AppModule.FEES)
    }

    fun canViewStudentRegister(member: MemberAccessProfile?, schoolDocId: String? = null): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!schoolDocId.isNullOrBlank() && !OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) return false
        return OrgAccessEvaluator.canViewModule(member, AppModule.STUDENT_REGISTER)
    }

    fun canEditStudentRegister(member: MemberAccessProfile?, schoolDocId: String? = null): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!schoolDocId.isNullOrBlank() && !OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) return false
        return OrgAccessEvaluator.canEditModule(member, AppModule.STUDENT_REGISTER)
    }

    fun isConcessionWithinMemberLimit(
        member: MemberAccessProfile?,
        effectiveConcessionPercent: Double,
        maxPercentWithoutAdmin: Int,
        hasExplicitAdminApproval: Boolean = false
    ): Boolean {
        if (effectiveConcessionPercent <= 0.0) return true
        if (OrgAccessEvaluator.isOwner(member)) return true
        if (hasExplicitAdminApproval) return true
        return effectiveConcessionPercent <= maxPercentWithoutAdmin.toDouble() + 0.0001
    }
}

// ============================================================================
// CORE FEE & STUDENT REGISTER ENGINES
// ============================================================================

object StudentRegisterEngine {

    fun filterStudents(
        students: List<StudentEntity>,
        searchQuery: String = "",
        classNameFilter: String? = null,
        sectionFilter: String? = null,
        statusFilter: StudentRegisterStatusFilter = StudentRegisterStatusFilter.ACTIVE_ONLY,
        transportFilter: StudentTransportFilter = StudentTransportFilter.ALL,
        siblingGroupIdFilter: String? = null,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): List<StudentEntity> {
        val q = searchQuery.trim().lowercase(Locale.US)
        return students.filter { st ->
            val matchesClass = classNameFilter.isNullOrBlank() ||
                st.className.equals(classNameFilter, ignoreCase = true) ||
                aliasSet.classesMatch(st.className, classNameFilter)
            val matchesSection = sectionFilter.isNullOrBlank() ||
                st.section.equals(sectionFilter, ignoreCase = true) ||
                aliasSet.sectionsMatch(st.section, sectionFilter, st.className)
            val matchesStatus = when (statusFilter) {
                StudentRegisterStatusFilter.ACTIVE_ONLY -> StudentLifecycle.isActive(st)
                StudentRegisterStatusFilter.LEFT_ONLY -> StudentLifecycle.isLeft(st)
                StudentRegisterStatusFilter.ARCHIVED_ONLY -> StudentLifecycle.isArchived(st)
                StudentRegisterStatusFilter.ALL -> true
            }
            val matchesTransport = when (transportFilter) {
                StudentTransportFilter.ALL -> true
                StudentTransportFilter.TRANSPORT_USERS -> st.usesTransport
                StudentTransportFilter.NON_TRANSPORT -> !st.usesTransport
            }
            val matchesSibling = siblingGroupIdFilter.isNullOrBlank() ||
                (st.siblingGroupId.isNotBlank() && st.siblingGroupId.equals(siblingGroupIdFilter, ignoreCase = true))

            val matchesSearch = q.isEmpty() ||
                st.name.lowercase(Locale.US).contains(q) ||
                st.admNo.lowercase(Locale.US).contains(q) ||
                st.fatherName.lowercase(Locale.US).contains(q) ||
                st.motherName.lowercase(Locale.US).contains(q) ||
                st.mobile.lowercase(Locale.US).contains(q) ||
                st.secondMobile.lowercase(Locale.US).contains(q) ||
                st.transportRouteName.lowercase(Locale.US).contains(q) ||
                st.rollNo.toString() == q

            matchesClass && matchesSection && matchesStatus && matchesTransport && matchesSibling && matchesSearch
        }.sortedWith(
            compareBy<StudentEntity> { !StudentLifecycle.isActive(it) }
                .thenBy { it.className.lowercase(Locale.US) }
                .thenBy { it.section.uppercase(Locale.US) }
                .thenBy { it.rollNo }
        )
    }

    fun findSiblingsForStudent(student: StudentEntity, allSchoolStudents: List<StudentEntity>): List<StudentEntity> {
        if (student.siblingGroupId.isNotBlank()) {
            return allSchoolStudents.filter {
                it.id != student.id && it.siblingGroupId.equals(student.siblingGroupId, ignoreCase = true)
            }
        }
        return emptyList()
    }

    fun resolveOrGenerateSiblingGroupId(
        student: StudentEntity,
        targetSibling: StudentEntity,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (targetSibling.siblingGroupId.isNotBlank()) return targetSibling.siblingGroupId
        if (student.siblingGroupId.isNotBlank()) return student.siblingGroupId
        val cleanAdm = StableDocId.sanitizeSegment(targetSibling.admNo.ifBlank { targetSibling.name })
        return "FAM_${cleanAdm}_${(nowMs % 100000)}"
    }
}

object FeeCollectionEngine {

    /**
     * Computes the full fee grid and account summary for one student from:
     * - [structure]: school + session fee structure
     * - [student]: student record (class, usesTransport, transportMonthlyAmount)
     * - [studentDocId]: Firestore student document ID
     * - [override]: optional per-student fee override
     * - [receiptsForStudent]: all receipts for this student in this school + session.
     *   Only `ISSUED` receipts count toward paid/concession on grid cells; `CANCELLED` receipts
     *   remain in `receipts` history as cancelled while their cells immediately become due again!
     */
    fun computeStudentFeeAccount(
        structure: FeeStructureConfig,
        student: StudentEntity,
        studentDocId: String,
        override: StudentFeeOverride?,
        receiptsForStudent: List<FeeReceiptRecord>,
        routes: List<TransportRouteRecord> = emptyList(),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): StudentFeeAccountSummary {
        val activeReceipts = receiptsForStudent.filter {
            it.schoolId == structure.schoolId &&
                it.session.equals(structure.session, ignoreCase = true) &&
                it.studentId == studentDocId &&
                it.status == FeeReceiptStatus.ISSUED
        }

        // Sum paidAllocated and concessionAllocated per grid cell key ("MONTH|HEAD")
        val paidByCellKey = mutableMapOf<String, Int>()
        val concByCellKey = mutableMapOf<String, Int>()
        for (rcp in activeReceipts) {
            for (line in rcp.lineItems) {
                val cellKey = line.gridCellKey ?: continue
                paidByCellKey[cellKey] = (paidByCellKey[cellKey] ?: 0) + line.paidAllocated
                concByCellKey[cellKey] = (concByCellKey[cellKey] ?: 0) + line.concessionAllocated
            }
        }

        val orderedMonths = structure.monthOrder.ifEmpty { SessionMonthCode.defaultAprilToMarchOrder }
        val hasExistingTransportSettlements = paidByCellKey.entries.any {
            it.key.endsWith("|${FeeHeadType.TRANSPORT.key}") && it.value > 0
        } || concByCellKey.entries.any {
            it.key.endsWith("|${FeeHeadType.TRANSPORT.key}") && it.value > 0
        }
        val hasTransportOverrides = override?.cellOverrides?.keys?.any {
            it.endsWith("|${FeeHeadType.TRANSPORT.key}")
        } == true

        // Never silently hide Transport column when student.usesTransport is true (even if route is missing or fee == 0).
        // For Left students removed from active routes, preserve historical transport window up to transportEndMonth.
        val hasLeftHistoricalTransport = StudentLifecycle.isLeft(student) &&
            !student.usesTransport &&
            student.transportEndMonth.isNotBlank() &&
            (student.transportMonthlyAmount > 0 || student.transportPriorMonthlyAmount > 0)
        val showTransportColumn = student.usesTransport || hasLeftHistoricalTransport || hasExistingTransportSettlements || hasTransportOverrides

        val firstChargedTransport = TransportEngine.firstChargedTransportMonth(structure)
        val startIdx = if (student.transportStartMonth.isNotBlank()) {
            orderedMonths.indexOfFirst { it.equals(student.transportStartMonth.trim(), ignoreCase = true) }
                .takeIf { it >= 0 }
                ?: orderedMonths.indexOfFirst { it.equals(firstChargedTransport, ignoreCase = true) }.coerceAtLeast(0)
        } else {
            orderedMonths.indexOfFirst { it.equals(firstChargedTransport, ignoreCase = true) }.coerceAtLeast(0)
        }
        val endIdx = if (student.transportEndMonth.isNotBlank()) {
            orderedMonths.indexOfFirst { it.equals(student.transportEndMonth.trim(), ignoreCase = true) }
                .takeIf { it >= startIdx }
                ?: (orderedMonths.size - 1)
        } else {
            orderedMonths.size - 1
        }
        val effectiveFromIdx = if (student.transportFeeEffectiveFromMonth.isNotBlank()) {
            orderedMonths.indexOfFirst { it.equals(student.transportFeeEffectiveFromMonth.trim(), ignoreCase = true) }
        } else -1

        val resolvedRoute = if (student.usesTransport) TransportEngine.resolveRoute(student, routes) else null
        val stopMissing = if (student.usesTransport && resolvedRoute != null) {
            TransportEngine.isStopMissing(student, resolvedRoute)
        } else false
        val transportWarnings = if (student.usesTransport) {
            buildList {
                val hasNoRoute = if (routes.isNotEmpty()) {
                    resolvedRoute == null && student.transportRouteName.isBlank()
                } else {
                    student.transportRouteId.isBlank() && student.transportRouteName.isBlank()
                }
                val hasUnlinkedMissingRoute = routes.isNotEmpty() && resolvedRoute == null && student.transportRouteId.isNotBlank()
                if (hasNoRoute || hasUnlinkedMissingRoute || (routes.isNotEmpty() && resolvedRoute == null)) {
                    add(TransportStudentAttentionFlag.NO_ROUTE)
                }
                if (student.transportStartMonth.isBlank()) {
                    add(TransportStudentAttentionFlag.NO_START_MONTH)
                }
                if (student.transportMonthlyAmount <= 0 && !hasTransportOverrides) {
                    add(TransportStudentAttentionFlag.ZERO_AMOUNT)
                }
                if (stopMissing) {
                    add(TransportStudentAttentionFlag.STOP_NEEDS_UPDATE)
                }
            }.distinct()
        } else emptyList()

        val monthRows = orderedMonths.mapIndexed { mIdx, mCode ->
            val monthUpper = mCode.uppercase(Locale.US)
            val tuitionCell = buildGridCell(
                structure = structure,
                student = student,
                override = override,
                monthCode = monthUpper,
                headType = FeeHeadType.TUITION,
                paidByCellKey = paidByCellKey,
                concByCellKey = concByCellKey,
                aliasSet = aliasSet
            )
            val inTransportWindow = (student.usesTransport || hasLeftHistoricalTransport) && (mIdx in startIdx..endIdx)
            val scheduledTransportAmountForMonth = when {
                !inTransportWindow -> 0
                effectiveFromIdx >= 0 && mIdx < effectiveFromIdx -> student.transportPriorMonthlyAmount.coerceAtLeast(0)
                else -> student.transportMonthlyAmount.coerceAtLeast(0)
            }
            val transportCell = if (showTransportColumn) {
                buildGridCell(
                    structure = structure,
                    student = student,
                    override = override,
                    monthCode = monthUpper,
                    headType = FeeHeadType.TRANSPORT,
                    paidByCellKey = paidByCellKey,
                    concByCellKey = concByCellKey,
                    inTransportChargeWindow = inTransportWindow,
                    resolvedTransportRateForMonth = scheduledTransportAmountForMonth,
                    aliasSet = aliasSet
                )
            } else null

            val examCells = FeeHeadType.examHeads.mapNotNull { examHead ->
                val cell = buildGridCell(
                    structure = structure,
                    student = student,
                    override = override,
                    monthCode = monthUpper,
                    headType = examHead,
                    paidByCellKey = paidByCellKey,
                    concByCellKey = concByCellKey,
                    aliasSet = aliasSet
                )
                if (cell.state != FeeCellState.NOT_APPLICABLE) cell else null
            }

            StudentFeeMonthRow(
                monthCode = monthUpper,
                monthLabel = SessionMonthCode.shortLabelFor(monthUpper),
                tuitionCell = tuitionCell,
                transportCell = transportCell,
                examCells = examCells
            )
        }

        // Optional carried-forward "Previous session dues" cell (only present when > 0; past sessions untouched)
        val prevDueKey = "PREV|${FeeHeadType.PREVIOUS_SESSION_DUE.key}"
        val prevPaid = (paidByCellKey[prevDueKey] ?: 0).coerceAtLeast(0)
        val prevConc = (concByCellKey[prevDueKey] ?: 0).coerceAtLeast(0)
        val prevScheduled = maxOf(
            override?.previousSessionDueAmount?.coerceAtLeast(0) ?: 0,
            prevPaid + prevConc
        )
        val previousDueCell: StudentFeeGridCell? = if (prevScheduled > 0) {
            val prevRemaining = (prevScheduled - (prevPaid + prevConc)).coerceAtLeast(0)
            val prevState = when {
                prevRemaining == 0 -> FeeCellState.PAID
                (prevPaid + prevConc) > 0 -> FeeCellState.PARTLY_PAID
                else -> FeeCellState.DUE
            }
            StudentFeeGridCell(
                monthCode = "PREV",
                headType = FeeHeadType.PREVIOUS_SESSION_DUE,
                label = override?.previousSessionDueLabel?.takeIf { it.isNotBlank() } ?: "Previous session dues",
                scheduledAmount = prevScheduled,
                paidAmount = prevPaid,
                concessionAllocated = prevConc,
                remainingDue = prevRemaining,
                state = prevState,
                isOverriddenForStudent = true,
                overrideRemark = override?.remark.orEmpty()
            )
        } else null

        val stockDueCells: List<StudentFeeGridCell> = override?.stockDueCharges.orEmpty().mapNotNull { charge ->
            val stockMonthCode = "STK_${charge.chargeId.trim().uppercase(Locale.US).take(12)}"
            val cellKey = "$stockMonthCode|${FeeHeadType.STOCK_DUE.key}"
            val paid = (paidByCellKey[cellKey] ?: 0).coerceAtLeast(0)
            val conc = (concByCellKey[cellKey] ?: 0).coerceAtLeast(0)
            val scheduled = maxOf(charge.amountRs.coerceAtLeast(0), paid + conc)
            if (scheduled <= 0) return@mapNotNull null
            val remaining = (scheduled - (paid + conc)).coerceAtLeast(0)
            val state = when {
                remaining == 0 -> FeeCellState.PAID
                (paid + conc) > 0 -> FeeCellState.PARTLY_PAID
                else -> FeeCellState.DUE
            }
            StudentFeeGridCell(
                monthCode = stockMonthCode,
                headType = FeeHeadType.STOCK_DUE,
                label = charge.displayTitle,
                scheduledAmount = scheduled,
                paidAmount = paid,
                concessionAllocated = conc,
                remainingDue = remaining,
                state = state,
                isOverriddenForStudent = true,
                overrideRemark = if (charge.dateIso.isNotBlank()) "Stock issued on ${charge.dateIso}" else "Stock due"
            )
        }

        val allApplicableCells = buildList {
            if (previousDueCell != null) add(previousDueCell)
            addAll(stockDueCells)
            addAll(monthRows.flatMap { it.allApplicableCells() })
        }
        val totalScheduled = allApplicableCells.sumOf { it.scheduledAmount }
        val totalPaid = allApplicableCells.sumOf { it.paidAmount }
        val totalConcession = allApplicableCells.sumOf { it.concessionAllocated }
        val totalRemainingDue = allApplicableCells.sumOf { it.remainingDue }
        val dueMonths = buildList {
            if (previousDueCell != null && previousDueCell.remainingDue > 0) {
                add("Prev. Dues")
            }
            if (stockDueCells.any { it.remainingDue > 0 }) {
                add("Stock")
            }
            monthRows
                .filter { row -> row.allApplicableCells().any { it.remainingDue > 0 } }
                .forEach { add(SessionMonthCode.shortLabelFor(it.monthCode)) }
        }

        val sortedReceipts = receiptsForStudent
            .filter {
                it.schoolId == structure.schoolId &&
                    it.session.equals(structure.session, ignoreCase = true) &&
                    it.studentId == studentDocId
            }
            .sortedWith(compareByDescending<FeeReceiptRecord> { it.issuedAtMs }.thenByDescending { it.sequenceNo })

        return StudentFeeAccountSummary(
            studentDocId = studentDocId,
            student = student,
            usesTransport = showTransportColumn,
            monthRows = monthRows,
            allCells = allApplicableCells,
            totalScheduledFee = totalScheduled,
            totalPaidOnGrid = totalPaid,
            totalConcessionOnGrid = totalConcession,
            totalRemainingDue = totalRemainingDue,
            dueMonthsList = dueMonths,
            receipts = sortedReceipts,
            activeOverride = override,
            previousSessionDueCell = previousDueCell,
            stockDueCells = stockDueCells,
            transportWarnings = transportWarnings
        )
    }

    private fun buildGridCell(
        structure: FeeStructureConfig,
        student: StudentEntity,
        override: StudentFeeOverride?,
        monthCode: String,
        headType: FeeHeadType,
        paidByCellKey: Map<String, Int>,
        concByCellKey: Map<String, Int>,
        inTransportChargeWindow: Boolean = student.usesTransport,
        resolvedTransportRateForMonth: Int = student.transportMonthlyAmount.coerceAtLeast(0),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): StudentFeeGridCell {
        val cellKey = "$monthCode|${headType.key}"
        val paid = (paidByCellKey[cellKey] ?: 0).coerceAtLeast(0)
        val conc = (concByCellKey[cellKey] ?: 0).coerceAtLeast(0)
        val settledSoFar = paid + conc

        val isChargedMonth = when (headType) {
            FeeHeadType.TUITION -> structure.chargedTuitionMonths.any { it.equals(monthCode, ignoreCase = true) }
            FeeHeadType.TRANSPORT -> inTransportChargeWindow &&
                structure.chargedTransportMonths.any { it.equals(monthCode, ignoreCase = true) }
            FeeHeadType.EXAM_UT1, FeeHeadType.EXAM_UT2, FeeHeadType.EXAM_HY, FeeHeadType.EXAM_YEARLY -> {
                val cfg = structure.examFees.firstOrNull { it.examHeadKey.equals(headType.key, ignoreCase = true) }
                cfg != null && cfg.monthCode.equals(monthCode, ignoreCase = true) && cfg.amountForClass(student.className, aliasSet) > 0
            }
            FeeHeadType.PREVIOUS_SESSION_DUE, FeeHeadType.STOCK_DUE -> false
        }

        val overriddenAmount = override?.overrideFor(monthCode, headType)
        val isOverridden = (overriddenAmount != null && isChargedMonth) ||
            (headType == FeeHeadType.TRANSPORT && isChargedMonth && student.transportFeeOverridden)

        val baseScheduled = when {
            !isChargedMonth -> 0
            overriddenAmount != null -> overriddenAmount.coerceAtLeast(0)
            headType == FeeHeadType.TRANSPORT -> resolvedTransportRateForMonth.coerceAtLeast(0)
            else -> structure.scheduledClassAmountForCell(student.className, monthCode, headType, aliasSet)
        }

        // Months already paid or partly paid are NEVER removed from the grid
        val effectiveScheduled = if (settledSoFar > 0 && baseScheduled < settledSoFar) {
            settledSoFar
        } else {
            baseScheduled
        }

        if (effectiveScheduled <= 0 && settledSoFar <= 0) {
            return StudentFeeGridCell(
                monthCode = monthCode,
                headType = headType,
                label = "${SessionMonthCode.shortLabelFor(monthCode)} ${headType.shortLabel}",
                scheduledAmount = 0,
                paidAmount = 0,
                concessionAllocated = 0,
                remainingDue = 0,
                state = FeeCellState.NOT_APPLICABLE
            )
        }

        val remaining = (effectiveScheduled - settledSoFar).coerceAtLeast(0)
        val state = when {
            remaining == 0 -> FeeCellState.PAID
            settledSoFar > 0 -> FeeCellState.PARTLY_PAID
            else -> FeeCellState.DUE
        }

        return StudentFeeGridCell(
            monthCode = monthCode,
            headType = headType,
            label = "${SessionMonthCode.shortLabelFor(monthCode)} ${headType.shortLabel}",
            scheduledAmount = effectiveScheduled,
            paidAmount = paid,
            concessionAllocated = conc,
            remainingDue = remaining,
            state = state,
            isOverriddenForStudent = isOverridden,
            overrideRemark = when {
                overriddenAmount != null -> override?.remark.orEmpty()
                headType == FeeHeadType.TRANSPORT && student.transportFeeOverridden -> student.transportOverrideRemark
                else -> ""
            }
        )
    }

    /**
     * When a fee structure is edited mid-session and the user chooses
     * [keepPastUnpaidDuesUnchanged] == true for [monthsToPreserveOldRates],
     * snapshots the old structure's class rates for those months into `frozenPastCellAmountsByClass`
     * so unpaid dues in those months retain their previous amount.
     * When [keepPastUnpaidDuesUnchanged] == false, clears frozen snapshots for those months so
     * unpaid dues update to the new structure amounts.
     * Note: Already-issued receipts store their own immutable line items and are NEVER altered.
     */
    fun applyStructureChangeWithPastDueChoice(
        previousStructure: FeeStructureConfig,
        updatedStructure: FeeStructureConfig,
        classNames: List<String>,
        keepPastUnpaidDuesUnchanged: Boolean,
        monthsToPreserveOldRates: List<String> = previousStructure.monthOrder
    ): FeeStructureConfig {
        if (!keepPastUnpaidDuesUnchanged) {
            return updatedStructure.copy(frozenPastCellAmountsByClass = emptyMap())
        }
        val newFrozen = updatedStructure.frozenPastCellAmountsByClass.toMutableMap()
        val allClasses = (classNames + previousStructure.tuitionByClassAndMonth.keys + updatedStructure.tuitionByClassAndMonth.keys).distinct()
        val targetMonths = monthsToPreserveOldRates.map { it.uppercase(Locale.US) }.toSet()

        for (cls in allClasses) {
            for (mCode in targetMonths) {
                for (head in listOf(FeeHeadType.TUITION, FeeHeadType.EXAM_UT1, FeeHeadType.EXAM_UT2, FeeHeadType.EXAM_HY, FeeHeadType.EXAM_YEARLY)) {
                    val oldAmt = previousStructure.scheduledClassAmountForCell(cls, mCode, head)
                    val newAmt = updatedStructure.copy(frozenPastCellAmountsByClass = emptyMap())
                        .scheduledClassAmountForCell(cls, mCode, head)
                    if (oldAmt != newAmt) {
                        val key = updatedStructure.frozenKey(cls, mCode, head)
                        newFrozen[key] = oldAmt
                    }
                }
            }
        }
        return updatedStructure.copy(frozenPastCellAmountsByClass = newFrozen)
    }

    /**
     * Builds the draft payment lines, calculates concession (in Rupees or Percent, whole-receipt or single-line),
     * checks the admin-approval threshold, and allocates partial payment across lines so any unpaid balance
     * stays due on the remaining cells.
     */
    fun computePaymentDraft(
        selectedGridCells: List<StudentFeeGridCell>,
        selectedOptionalItems: List<SelectedOptionalSaleDraft>,
        customCharges: List<CustomFeeChargeDraft>,
        concessionMode: ConcessionMode,
        concessionScope: ConcessionScope,
        concessionTargetLineId: String = "",
        concessionInputValue: Double = 0.0,
        concessionRemark: String = "",
        amountPaidInput: Int? = null, // null = pay full netPayableAmount
        maxConcessionPercentWithoutAdmin: Int = 20,
        actorMember: MemberAccessProfile? = null,
        hasExplicitAdminApproval: Boolean = false
    ): FeePaymentDraftComputation {
        val rawLines = mutableListOf<FeeReceiptLineItem>()

        for (cell in selectedGridCells) {
            if (!cell.isTickable) continue
            val lineId = "CELL_${cell.monthCode}_${cell.headType.key}"
            rawLines += FeeReceiptLineItem(
                lineId = lineId,
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = cell.monthCode,
                headKey = cell.headType.key,
                title = "${cell.headType.label} (${SessionMonthCode.shortLabelFor(cell.monthCode)})",
                quantity = 1,
                unitPrice = cell.remainingDue,
                lineGrossAmount = cell.remainingDue
            )
        }

        for (opt in selectedOptionalItems) {
            val qty = opt.quantity.coerceAtLeast(1)
            val price = opt.unitPrice.coerceAtLeast(0)
            val gross = qty * price
            if (gross <= 0) continue
            val lineId = "OPT_${opt.catalogueItem.id}_${opt.monthCode.uppercase(Locale.US)}"
            rawLines += FeeReceiptLineItem(
                lineId = lineId,
                lineType = FeeLineItemType.OPTIONAL_ITEM,
                monthCode = opt.monthCode.uppercase(Locale.US),
                headKey = "OPTIONAL_${opt.catalogueItem.id}",
                title = "${opt.catalogueItem.name} (${SessionMonthCode.shortLabelFor(opt.monthCode)})",
                quantity = qty,
                unitPrice = price,
                lineGrossAmount = gross,
                catalogueItemId = opt.catalogueItem.id
            )
        }

        for (cust in customCharges) {
            val cleanName = cust.name.trim()
            val amt = cust.amount.coerceAtLeast(0)
            if (cleanName.isEmpty() || amt <= 0) continue
            val lineId = "CUST_${cust.id}_${cust.monthCode.uppercase(Locale.US)}"
            rawLines += FeeReceiptLineItem(
                lineId = lineId,
                lineType = FeeLineItemType.CUSTOM_CHARGE,
                monthCode = cust.monthCode.uppercase(Locale.US),
                headKey = "CUSTOM_${StableDocId.sanitizeSegment(cleanName)}",
                title = "$cleanName (${SessionMonthCode.shortLabelFor(cust.monthCode)})",
                quantity = 1,
                unitPrice = amt,
                lineGrossAmount = amt,
                saveToCatalogue = cust.addToCatalogue
            )
        }

        val totalBeforeConcession = rawLines.sumOf { it.lineGrossAmount }
        if (rawLines.isEmpty() || totalBeforeConcession <= 0) {
            return FeePaymentDraftComputation(
                draftLines = emptyList(),
                totalBeforeConcession = 0,
                concessionAmount = 0,
                effectiveConcessionPercent = 0.0,
                requiresAdminApprovalForConcession = false,
                netPayableAmount = 0,
                amountPaid = 0,
                balanceDueAfterPayment = 0,
                allocatedLines = emptyList(),
                validationError = "Tick at least one due fee cell, optional item, or custom charge."
            )
        }

        val targetLine = if (concessionScope == ConcessionScope.SINGLE_LINE) {
            rawLines.firstOrNull { it.lineId == concessionTargetLineId } ?: rawLines.first()
        } else null

        val concessionBase = if (concessionScope == ConcessionScope.SINGLE_LINE && targetLine != null) {
            targetLine.lineGrossAmount
        } else {
            totalBeforeConcession
        }

        val safeInput = if (concessionInputValue.isFinite()) concessionInputValue.coerceAtLeast(0.0) else 0.0
        val rawConcession = when (concessionMode) {
            ConcessionMode.NONE -> 0
            ConcessionMode.RUPEES -> floor(safeInput + 0.5).toInt().coerceIn(0, concessionBase)
            ConcessionMode.PERCENTAGE -> computePercentRupeesHalfUp(concessionBase, safeInput)
        }

        val effectiveConcessionPercent = if (totalBeforeConcession <= 0) 0.0
        else (rawConcession.toDouble() * 100.0 / totalBeforeConcession.toDouble())

        val requiresAdminApproval = rawConcession > 0 &&
            effectiveConcessionPercent > maxConcessionPercentWithoutAdmin.toDouble() + 0.0001

        // Allocate concession across lines with guaranteed sum(concessionAllocated) == rawConcession
        val linesWithConcession = if (rawConcession <= 0) {
            rawLines
        } else if (concessionScope == ConcessionScope.SINGLE_LINE && targetLine != null) {
            rawLines.map { line ->
                if (line.lineId == targetLine.lineId) {
                    val c = rawConcession.coerceAtMost(line.lineGrossAmount)
                    val net = (line.lineGrossAmount - c).coerceAtLeast(0)
                    line.copy(concessionAllocated = c, netPayableOnLine = net)
                } else line
            }
        } else {
            val shares = allocateProportionalRupees(rawConcession, rawLines.map { it.lineGrossAmount })
            rawLines.mapIndexed { idx, line ->
                val c = shares[idx]
                val net = (line.lineGrossAmount - c).coerceAtLeast(0)
                line.copy(concessionAllocated = c, netPayableOnLine = net)
            }
        }

        val netPayable = (totalBeforeConcession - rawConcession).coerceAtLeast(0)
        val resolvedAmountPaid = (amountPaidInput ?: netPayable).coerceIn(0, netPayable)
        val balanceAfterPayment = (netPayable - resolvedAmountPaid).coerceAtLeast(0)

        // Allocate resolvedAmountPaid across lines in order so partial payment leaves the remaining amount due on trailing cells
        var remainingCashToAllocate = resolvedAmountPaid
        val allocatedLines = linesWithConcession.map { line ->
            val paidOnThisLine = minOf(remainingCashToAllocate, line.netPayableOnLine)
            remainingCashToAllocate -= paidOnThisLine
            val balOnLine = (line.netPayableOnLine - paidOnThisLine).coerceAtLeast(0)
            line.copy(
                paidAllocated = paidOnThisLine,
                balanceDueAfterLine = balOnLine
            )
        }

        val validationError = when {
            amountPaidInput != null && amountPaidInput < 0 ->
                "Amount paid cannot be negative."
            rawConcession > 0 && concessionRemark.trim().isEmpty() ->
                "Please enter a mandatory remark for the concession (for example: Sibling or Teacher's child)."
            requiresAdminApproval && !FeeAccessEvaluator.isConcessionWithinMemberLimit(
                member = actorMember,
                effectiveConcessionPercent = effectiveConcessionPercent,
                maxPercentWithoutAdmin = maxConcessionPercentWithoutAdmin,
                hasExplicitAdminApproval = hasExplicitAdminApproval
            ) ->
                "Concession of ${String.format(Locale.US, "%.1f", effectiveConcessionPercent)}% exceeds the ${maxConcessionPercentWithoutAdmin}% limit and requires Owner approval."
            netPayable > 0 && resolvedAmountPaid <= 0 ->
                "Amount paid must be greater than Rs. 0."
            amountPaidInput != null && amountPaidInput > netPayable ->
                "Amount paid (Rs. $amountPaidInput) cannot exceed payable amount (Rs. $netPayable)."
            else -> null
        }

        return FeePaymentDraftComputation(
            draftLines = rawLines,
            totalBeforeConcession = totalBeforeConcession,
            concessionAmount = rawConcession,
            effectiveConcessionPercent = effectiveConcessionPercent,
            requiresAdminApprovalForConcession = requiresAdminApproval,
            netPayableAmount = netPayable,
            amountPaid = resolvedAmountPaid,
            balanceDueAfterPayment = balanceAfterPayment,
            allocatedLines = allocatedLines,
            validationError = validationError
        )
    }

    data class PolicyAwarePaymentDraftResult(
        val draft: FeePaymentDraftComputation,
        val calculation: FeePolicyCalculationResult? = null,
        val policySnapshot: ReceiptPolicySnapshot? = null
    )

    fun computePolicyAwarePaymentDraft(
        selectedGridCells: List<StudentFeeGridCell>,
        selectedOptionalItems: List<SelectedOptionalSaleDraft>,
        customCharges: List<CustomFeeChargeDraft>,
        selectedOneTimeHeads: List<ComputedOneTimeFeeHeadStatus> = emptyList(),
        policy: FeePolicyConfig? = null,
        student: StudentEntity? = null,
        studentDocId: String = "",
        session: String = "",
        asOfDateIso: String = LeaveSubDateUtils.todayIso(),
        allSchoolStudentsWithDocIds: List<Pair<String, StudentEntity>> = emptyList(),
        classOrder: List<String> = emptyList(),
        override: StudentFeeOverride? = null,
        receiptsForStudent: List<FeeReceiptRecord> = emptyList(),
        schoolCalendar: SchoolCalendarConfig? = null,
        accountForInstallments: StudentFeeAccountSummary? = null,
        confirmHeuristicSiblingDiscount: Boolean = false,
        applySiblingDiscountToggle: Boolean = true,
        waiveLateFine: Boolean = false,
        lateFineWaiveReason: String = "",
        lateFineWaivedByUid: String = "",
        lateFineWaivedByName: String = "",
        concessionMode: ConcessionMode = ConcessionMode.NONE,
        concessionScope: ConcessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionTargetLineId: String = "",
        concessionInputValue: Double = 0.0,
        concessionRemark: String = "",
        amountPaidInput: Int? = null,
        maxConcessionPercentWithoutAdmin: Int = 20,
        actorMember: MemberAccessProfile? = null,
        hasExplicitAdminApproval: Boolean = false,
        policyApprovedByOwner: Boolean = false,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): PolicyAwarePaymentDraftResult {
        val activeOneTimeSelected = selectedOneTimeHeads.filter {
            it.isApplicableToStudent &&
                it.state != OneTimeFeeCollectionState.ALREADY_PAID &&
                it.state != OneTimeFeeCollectionState.NOT_APPLICABLE &&
                it.remainingPaise >= 100L
        }
        val effectiveAsOf = FeePolicyEngine.resolveEffectiveAsOfDateIso(asOfDateIso, student)
        val policyEffective = policy != null && !policy.isAllOff && FeePolicyEngine.isPolicyEffectiveOn(policy, effectiveAsOf)

        if (!policyEffective && activeOneTimeSelected.isEmpty()) {
            val legacyDraft = computePaymentDraft(
                selectedGridCells = selectedGridCells,
                selectedOptionalItems = selectedOptionalItems,
                customCharges = customCharges,
                concessionMode = concessionMode,
                concessionScope = concessionScope,
                concessionTargetLineId = concessionTargetLineId,
                concessionInputValue = concessionInputValue,
                concessionRemark = concessionRemark,
                amountPaidInput = amountPaidInput,
                maxConcessionPercentWithoutAdmin = maxConcessionPercentWithoutAdmin,
                actorMember = actorMember,
                hasExplicitAdminApproval = hasExplicitAdminApproval
            )
            return PolicyAwarePaymentDraftResult(
                draft = legacyDraft,
                calculation = null,
                policySnapshot = null
            )
        }

        val rawBaseLines = mutableListOf<FeeReceiptLineItem>()
        for (cell in selectedGridCells) {
            if (!cell.isTickable) continue
            val lineId = "CELL_${cell.monthCode}_${cell.headType.key}"
            rawBaseLines += FeeReceiptLineItem(
                lineId = lineId,
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = cell.monthCode,
                headKey = cell.headType.key,
                title = "${cell.headType.label} (${SessionMonthCode.shortLabelFor(cell.monthCode)})",
                quantity = 1,
                unitPrice = cell.remainingDue,
                lineGrossAmount = cell.remainingDue
            )
        }
        for (status in activeOneTimeSelected) {
            val head = status.head
            val amtRupees = FeePolicyConfig.paiseToWholeRupees(status.remainingPaise, policy?.roundingMode ?: FeeRoundingMode.NEAREST)
            if (amtRupees <= 0) continue
            rawBaseLines += FeeReceiptLineItem(
                lineId = "ONETIME_${head.id}",
                lineType = FeeLineItemType.ONE_TIME_ADMISSION,
                monthCode = "ADM",
                headKey = head.headKey(),
                title = head.name,
                quantity = 1,
                unitPrice = amtRupees,
                lineGrossAmount = amtRupees
            )
        }
        for (opt in selectedOptionalItems) {
            val qty = opt.quantity.coerceAtLeast(1)
            val price = opt.unitPrice.coerceAtLeast(0)
            val gross = qty * price
            if (gross <= 0) continue
            rawBaseLines += FeeReceiptLineItem(
                lineId = "OPT_${opt.catalogueItem.id}_${opt.monthCode.uppercase(Locale.US)}",
                lineType = FeeLineItemType.OPTIONAL_ITEM,
                monthCode = opt.monthCode.uppercase(Locale.US),
                headKey = "OPTIONAL_${opt.catalogueItem.id}",
                title = "${opt.catalogueItem.name} (${SessionMonthCode.shortLabelFor(opt.monthCode)})",
                quantity = qty,
                unitPrice = price,
                lineGrossAmount = gross,
                catalogueItemId = opt.catalogueItem.id
            )
        }
        for (cust in customCharges) {
            val cleanName = cust.name.trim()
            val amt = cust.amount.coerceAtLeast(0)
            if (cleanName.isEmpty() || amt <= 0) continue
            rawBaseLines += FeeReceiptLineItem(
                lineId = "CUST_${cust.id}_${cust.monthCode.uppercase(Locale.US)}",
                lineType = FeeLineItemType.CUSTOM_CHARGE,
                monthCode = cust.monthCode.uppercase(Locale.US),
                headKey = "CUSTOM_${StableDocId.sanitizeSegment(cleanName)}",
                title = "$cleanName (${SessionMonthCode.shortLabelFor(cust.monthCode)})",
                quantity = 1,
                unitPrice = amt,
                lineGrossAmount = amt,
                saveToCatalogue = cust.addToCatalogue
            )
        }

        val inputLines = rawBaseLines.map { item ->
            FeePolicyInputLine(
                lineId = item.lineId,
                headKey = item.headKey,
                title = item.title,
                monthCode = item.monthCode,
                baseAmountPaise = FeePolicyConfig.rupeesToPaise(item.lineGrossAmount),
                isRefundableOneTime = item.lineType == FeeLineItemType.ONE_TIME_ADMISSION &&
                    activeOneTimeSelected.any { it.head.headKey() == item.headKey && it.head.refundable }
            )
        }

        val effectivePolicy = policy ?: FeePolicyConfig.allOff(studentDocId)
        val rawBaseTotal = rawBaseLines.sumOf { it.lineGrossAmount }
        val targetManualLine = if (concessionScope == ConcessionScope.SINGLE_LINE) {
            rawBaseLines.firstOrNull { it.lineId == concessionTargetLineId } ?: rawBaseLines.firstOrNull()
        } else null
        val manualBase = if (concessionScope == ConcessionScope.SINGLE_LINE && targetManualLine != null) {
            targetManualLine.lineGrossAmount
        } else {
            rawBaseTotal
        }
        val safeManualVal = if (concessionInputValue.isFinite()) concessionInputValue.coerceAtLeast(0.0) else 0.0
        val requestedManualConc = when (concessionMode) {
            ConcessionMode.NONE -> 0
            ConcessionMode.RUPEES -> floor(safeManualVal + 0.5).toInt().coerceIn(0, manualBase)
            ConcessionMode.PERCENTAGE -> computePercentRupeesHalfUp(manualBase, safeManualVal)
        }
        val manualTargetLineIdForPolicy = if (concessionScope == ConcessionScope.SINGLE_LINE) {
            targetManualLine?.lineId.orEmpty()
        } else {
            ""
        }

        val calc = FeePolicyEngine.evaluateFeeCalculation(
            policy = effectivePolicy,
            student = student,
            studentDocId = studentDocId,
            session = session.ifBlank { student?.session.orEmpty() },
            asOfDateIso = effectiveAsOf,
            inputLines = inputLines,
            allSchoolStudentsWithDocIds = allSchoolStudentsWithDocIds,
            classOrder = classOrder,
            override = override,
            receiptsForStudent = receiptsForStudent,
            schoolCalendar = schoolCalendar,
            confirmHeuristicSiblingDiscount = confirmHeuristicSiblingDiscount,
            applySiblingDiscountToggle = applySiblingDiscountToggle,
            waiveLateFine = waiveLateFine,
            manualReceiptConcessionPaise = FeePolicyConfig.rupeesToPaise(requestedManualConc),
            amountPaidEnteredPaise = amountPaidInput?.let { FeePolicyConfig.rupeesToPaise(it.coerceAtLeast(0)) },
            accountForInstallments = accountForInstallments,
            aliasSet = aliasSet,
            manualConcessionTargetLineId = manualTargetLineIdForPolicy
        )

        if (rawBaseLines.isEmpty() || rawBaseTotal <= 0) {
            val emptyDraft = FeePaymentDraftComputation(
                draftLines = emptyList(),
                totalBeforeConcession = 0,
                concessionAmount = 0,
                effectiveConcessionPercent = 0.0,
                requiresAdminApprovalForConcession = false,
                netPayableAmount = 0,
                amountPaid = 0,
                balanceDueAfterPayment = 0,
                allocatedLines = emptyList(),
                validationError = "Tick at least one due fee cell, one-time fee, optional item, or custom charge."
            )
            return PolicyAwarePaymentDraftResult(
                draft = emptyDraft,
                calculation = calc,
                policySnapshot = null
            )
        }

        val autoEvalByLineId = calc.lineEvaluations.associateBy { it.lineId }
        val linesAfterAuto = rawBaseLines.map { line ->
            val ev = autoEvalByLineId[line.lineId]
            val autoDisc = ((ev?.siblingDiscountRupees ?: 0) + (ev?.scholarshipConcessionRupees ?: 0))
                .coerceIn(0, line.lineGrossAmount)
            val netAfterAuto = (line.lineGrossAmount - autoDisc).coerceAtLeast(0)
            line.copy(concessionAllocated = autoDisc, netPayableOnLine = netAfterAuto)
        }

        val manualConcBudget = calc.manualReceiptConcessionPaise.let { FeePolicyConfig.paiseToWholeRupees(it, calc.roundingMode) }
        val linesWithAllConcessions = if (manualConcBudget <= 0) {
            linesAfterAuto
        } else if (concessionScope == ConcessionScope.SINGLE_LINE && targetManualLine != null) {
            linesAfterAuto.map { line ->
                if (line.lineId == targetManualLine.lineId) {
                    val extra = manualConcBudget.coerceIn(0, line.netPayableOnLine)
                    val totalC = line.concessionAllocated + extra
                    line.copy(concessionAllocated = totalC, netPayableOnLine = (line.lineGrossAmount - totalC).coerceAtLeast(0))
                } else line
            }
        } else {
            val shares = allocateProportionalRupees(manualConcBudget, linesAfterAuto.map { it.netPayableOnLine })
            linesAfterAuto.mapIndexed { idx, line ->
                val extra = shares[idx]
                val totalC = line.concessionAllocated + extra
                line.copy(concessionAllocated = totalC, netPayableOnLine = (line.lineGrossAmount - totalC).coerceAtLeast(0))
            }
        }

        val lateFineRs = calc.lateFineChargedRupees
        val finalDraftLines = if (lateFineRs > 0) {
            val fineMonth = rawBaseLines.firstOrNull()?.monthCode?.ifBlank { "ADM" } ?: "APR"
            linesWithAllConcessions + FeeReceiptLineItem(
                lineId = "LATE_FINE_POLICY",
                lineType = FeeLineItemType.LATE_FINE,
                monthCode = fineMonth,
                headKey = FeePolicyConfig.LATE_FINE_HEAD_KEY,
                title = "Late Fine",
                quantity = 1,
                unitPrice = lateFineRs,
                lineGrossAmount = lateFineRs,
                concessionAllocated = 0,
                netPayableOnLine = lateFineRs
            )
        } else {
            linesWithAllConcessions
        }

        val totalBeforeConcession = finalDraftLines.sumOf { it.lineGrossAmount }
        val totalConcessionAmount = finalDraftLines.sumOf { it.concessionAllocated }
        val netPayable = (totalBeforeConcession - totalConcessionAmount).coerceAtLeast(0)
        val resolvedAmountPaid = (amountPaidInput ?: netPayable).coerceIn(0, netPayable)
        val balanceAfterPayment = (netPayable - resolvedAmountPaid).coerceAtLeast(0)

        var remainingCashToAllocate = resolvedAmountPaid
        val allocatedLines = finalDraftLines.map { line ->
            val paidOnLine = minOf(remainingCashToAllocate, line.netPayableOnLine)
            remainingCashToAllocate -= paidOnLine
            val balOnLine = (line.netPayableOnLine - paidOnLine).coerceAtLeast(0)
            line.copy(paidAllocated = paidOnLine, balanceDueAfterLine = balOnLine)
        }

        val effectiveConcessionPercent = if (totalBeforeConcession <= 0) 0.0
        else (totalConcessionAmount.toDouble() * 100.0 / totalBeforeConcession.toDouble())
        val manualOnlyPct = if (totalBeforeConcession <= 0) 0.0
        else (manualConcBudget.toDouble() * 100.0 / totalBeforeConcession.toDouble())

        val policyAutoCoversLimit = calc.combinedAutoDiscountPaise > 0L && policyApprovedByOwner && manualConcBudget == 0
        val requiresAdminApproval = totalConcessionAmount > 0 &&
            !policyAutoCoversLimit &&
            effectiveConcessionPercent > maxConcessionPercentWithoutAdmin.toDouble() + 0.0001
        val requiresManualAdminCheck = manualConcBudget > 0 &&
            manualOnlyPct > maxConcessionPercentWithoutAdmin.toDouble() + 0.0001

        val validationError = when {
            amountPaidInput != null && amountPaidInput < 0 ->
                "Amount paid cannot be negative."
            requestedManualConc > 0 && concessionRemark.trim().isEmpty() ->
                "Please enter a mandatory remark for the concession (for example: Sibling or Teacher's child)."
            waiveLateFine && calc.lateFineWaivedPaise > 0L && lateFineWaiveReason.trim().length < 3 ->
                "Please enter a late fine waiver reason (at least 3 characters)."
            (requiresAdminApproval || requiresManualAdminCheck) && !FeeAccessEvaluator.isConcessionWithinMemberLimit(
                member = actorMember,
                effectiveConcessionPercent = effectiveConcessionPercent,
                maxPercentWithoutAdmin = maxConcessionPercentWithoutAdmin,
                hasExplicitAdminApproval = hasExplicitAdminApproval || policyAutoCoversLimit
            ) ->
                "Concession of ${String.format(Locale.US, "%.1f", effectiveConcessionPercent)}% exceeds the ${maxConcessionPercentWithoutAdmin}% limit and requires Owner approval."
            netPayable > 0 && resolvedAmountPaid <= 0 ->
                "Amount paid must be greater than Rs. 0."
            amountPaidInput != null && amountPaidInput > netPayable ->
                "Amount paid (Rs. $amountPaidInput) cannot exceed payable amount (Rs. $netPayable)."
            else -> null
        }

        val snapshot = ReceiptPolicySnapshot(
            policyVersion = calc.policyVersion,
            policyEffectiveFromIso = calc.policyEffectiveFromIso,
            basePaise = calc.baseTotalPaise,
            siblingDiscountPaise = calc.siblingDiscountTotalPaise,
            concessionPaise = calc.scholarshipConcessionTotalPaise,
            concessionTypeId = calc.appliedConcessionType?.id.orEmpty(),
            concessionTypeName = calc.appliedConcessionType?.name.orEmpty(),
            lateFineComputedPaise = calc.lateFineComputedPaise,
            lateFineChargedPaise = FeePolicyConfig.rupeesToPaise(lateFineRs),
            lateFineWaivedPaise = calc.lateFineWaivedPaise,
            lateFineWaiveReason = if (calc.lateFineWaivedPaise > 0L) lateFineWaiveReason.trim() else "",
            lateFineWaivedByUid = if (calc.lateFineWaivedPaise > 0L) lateFineWaivedByUid.trim() else "",
            lateFineWaivedByName = if (calc.lateFineWaivedPaise > 0L) lateFineWaivedByName.trim() else "",
            oneTimeHeadIds = activeOneTimeSelected.map { it.head.id },
            oneTimeTotalPaise = calc.oneTimeFeeTotalPaise,
            refundableCautionPaise = calc.refundableCautionTotalPaise,
            installmentPlanId = calc.installments.firstOrNull()?.planId ?: override?.installmentPlanId.orEmpty()
        )

        val draft = FeePaymentDraftComputation(
            draftLines = finalDraftLines,
            totalBeforeConcession = totalBeforeConcession,
            concessionAmount = totalConcessionAmount,
            effectiveConcessionPercent = effectiveConcessionPercent,
            requiresAdminApprovalForConcession = requiresAdminApproval || requiresManualAdminCheck,
            netPayableAmount = netPayable,
            amountPaid = resolvedAmountPaid,
            balanceDueAfterPayment = balanceAfterPayment,
            allocatedLines = allocatedLines,
            validationError = validationError
        )
        return PolicyAwarePaymentDraftResult(
            draft = draft,
            calculation = calc,
            policySnapshot = snapshot.takeIf { it.hasAnyPolicyEffect || effectivePolicy.policyRevision > 1 }
        )
    }

    /**
     * Generates a running receipt number per school and session that is 100% collision-free
     * even when two or more phones collect fees offline simultaneously.
     *
     * How clashes are avoided offline:
     * 1. Each device/clerk installation has a short deterministic 2-to-4 char [deviceNodeCode]
     *    (e.g. `A1`, `B2`, derived from device installation ID + user UID).
     * 2. For a given `(schoolId, session, deviceNodeCode)`, we take:
     *    `nextSeq = max(highestObservedSequenceForThisDeviceInCache, localDeviceCounter) + 1`.
     * 3. The formatted receipt number is `RCP-{SESSION_SHORT}-{DEVICE_CODE}-{SEQ_4_DIGIT}`
     *    (e.g. `RCP-2627-A1-0001` on Phone 1 and `RCP-2627-B2-0001` on Phone 2).
     *    Because each phone increments its own device-scoped sequence namespace, two phones used
     *    offline never generate the same receipt number or Firestore document ID.
     */
    internal fun percentToBpsHalfUp(percent: Double): Long {
        if (!percent.isFinite() || percent <= 0.0) return 0L
        return floor(percent.coerceIn(0.0, 100.0) * 100.0 + 0.5 + 1e-9).toLong().coerceIn(0L, 10_000L)
    }

    internal fun computePercentRupeesHalfUp(baseRupees: Int, percent: Double): Int {
        if (baseRupees <= 0) return 0
        val bps = percentToBpsHalfUp(percent)
        return ((baseRupees.toLong() * bps + 5_000L) / 10_000L).toInt().coerceIn(0, baseRupees)
    }

    /**
     * Exact integer proportional allocation across [capacities] with remainder reconciliation so
     * `sum(result) == min(totalToAllocate, sum(capacities))` and `0 <= result[i] <= capacities[i]`
     * always hold without using floating-point arithmetic.
     */
    internal fun allocateProportionalRupees(totalToAllocate: Int, capacities: List<Int>): List<Int> {
        if (capacities.isEmpty()) return emptyList()
        val safeCaps = capacities.map { it.coerceAtLeast(0) }
        val totalCap = safeCaps.sumOf { it.toLong() }
        if (totalCap <= 0L || totalToAllocate <= 0) return List(safeCaps.size) { 0 }
        val target = totalToAllocate.toLong().coerceAtMost(totalCap).toInt()
        val alloc = IntArray(safeCaps.size) { i ->
            ((target.toLong() * safeCaps[i].toLong() + totalCap / 2L) / totalCap)
                .toInt()
                .coerceIn(0, safeCaps[i])
        }
        var diff = target - alloc.sum()
        while (diff > 0) {
            var progressed = false
            for (i in alloc.lastIndex downTo 0) {
                if (alloc[i] < safeCaps[i]) {
                    alloc[i]++
                    diff--
                    progressed = true
                    if (diff == 0) break
                }
            }
            if (!progressed) break
        }
        while (diff < 0) {
            var progressed = false
            for (i in alloc.lastIndex downTo 0) {
                if (alloc[i] > 0) {
                    alloc[i]--
                    diff++
                    progressed = true
                    if (diff == 0) break
                }
            }
            if (!progressed) break
        }
        return alloc.toList()
    }

    fun formatReceiptNumber(session: String, deviceNodeCode: String, sequenceNo: Int): String {
        val cleanNode = deviceNodeCode.trim().uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(4)
            .ifEmpty { "A1" }
        val digits = session.filter { it.isDigit() }
        val sessionShort = when {
            digits.length >= 8 -> digits.substring(2, 4) + digits.substring(6, 8)
            digits.length >= 4 -> digits.takeLast(4)
            else -> "2627"
        }
        val padded = String.format(Locale.US, "%04d", sequenceNo.coerceAtLeast(1))
        return "RCP-$sessionShort-$cleanNode-$padded"
    }

    fun maxObservedSequenceForNode(
        deviceNodeCode: String,
        existingReceiptsForSchoolAndSession: List<FeeReceiptRecord>
    ): Int {
        val cleanNode = deviceNodeCode.trim().uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(4)
            .ifEmpty { "A1" }
        return existingReceiptsForSchoolAndSession
            .filter { it.deviceNodeCode.equals(cleanNode, ignoreCase = true) }
            .maxOfOrNull { it.sequenceNo } ?: 0
    }

    fun generateNextReceiptNumber(
        session: String,
        deviceNodeCode: String,
        existingReceiptsForSchoolAndSession: List<FeeReceiptRecord>,
        lastLocalSequenceForDevice: Int = 0
    ): Pair<String, Int> {
        val maxInReceiptsForNode = maxObservedSequenceForNode(deviceNodeCode, existingReceiptsForSchoolAndSession)
        val nextSeq = maxOf(maxInReceiptsForNode, lastLocalSequenceForDevice.coerceAtLeast(0)) + 1
        return formatReceiptNumber(session, deviceNodeCode, nextSeq) to nextSeq
    }

    fun deriveDeviceNodeCode(deviceUuid: String, userUid: String): String {
        val seed = "${deviceUuid.trim()}_${userUid.trim()}"
        val hash = StableDocId.toLong(seed)
        val letters = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val digits = "123456789"
        val c1 = letters[(hash % letters.length).toInt()]
        val c2 = digits[((hash / letters.length) % digits.length).toInt()]
        val c3 = letters[((hash / (letters.length * digits.length)) % letters.length).toInt()]
        return "$c1$c2$c3"
    }
}

/**
 * Thread-safe, atomic local sequence reservation so two rapid receipt saves (fee desk or
 * stock Collect Now) never generate duplicate receipt numbers or colliding doc IDs.
 */
object ReceiptSequenceAllocator {
    private val highWaterByScope = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val lock = Any()

    fun reserveNextSequence(
        scopeKey: String,
        persistedLastSeq: Int,
        existingReceiptsMaxSeq: Int,
        persist: (Int) -> Unit = {}
    ): Int = synchronized(lock) {
        val memLast = highWaterByScope[scopeKey] ?: 0
        val nextSeq = maxOf(
            persistedLastSeq.coerceAtLeast(0),
            existingReceiptsMaxSeq.coerceAtLeast(0),
            memLast
        ) + 1
        highWaterByScope[scopeKey] = nextSeq
        persist(nextSeq)
        nextSeq
    }

    internal fun clearForTests(scopeKey: String? = null) = synchronized(lock) {
        if (scopeKey == null) highWaterByScope.clear() else highWaterByScope.remove(scopeKey)
    }
}
