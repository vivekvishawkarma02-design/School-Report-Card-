package com.example.domain

// ============================================================================
// D4-A PART 4: READ-ONLY CASH BOOK RECONCILIATION CHECK ("हिसाब की जाँच")
// Pure Kotlin (zero Android/Firebase imports). Uses Long paise arithmetic only.
// Zero Firestore writes — warnings only (never blocks existing workflows).
// ============================================================================

data class ClosedDayLateChangeItem(
    val sourceType: String, // "RECEIPT" or "CASHBOOK_ENTRY"
    val refId: String,
    val label: String,
    val changeKind: String, // "CREATED_AFTER_CLOSE", "EDITED_AFTER_CLOSE", "CANCELLED_AFTER_CLOSE"
    val amountPaise: Long,
    val changedAtMs: Long,
    val closedAtMs: Long
)

data class CashBookReconciliationReport(
    val schoolId: String,
    val dateIso: String,
    val yearMonth: String,
    // (a) Opening + In - Out = Closing check (in paise)
    val openingCashPaise: Long,
    val cashInPaise: Long,
    val cashOutPaise: Long,
    val expectedClosingCashPaise: Long,
    val summaryClosingCashPaise: Long,
    val equationMatches: Boolean,
    val equationDiffPaise: Long,
    // (b) Issued receipts cash total vs Cash Book cash-in from fees (in paise)
    val activeDayReceiptsCashPaise: Long,
    val cashBookFeeCashInPaise: Long,
    val receiptsCashMatches: Boolean,
    val receiptsCashDiffPaise: Long,
    // (c) RC-1: Paid salary gap notice (role-dependent visibility)
    val canViewSalaryData: Boolean,
    val salaryPaidRecordsTotalPaise: Long,
    val cashBookSalaryOutflowPaise: Long,
    val salaryGapPaise: Long,
    val hasSalaryGapWarning: Boolean,
    // (d) RC-7: Closed-day late creation/edit/cancellation warnings
    val isDayClosed: Boolean,
    val dayClosedAtMs: Long,
    val dayClosedByName: String,
    val closedDayLateChanges: List<ClosedDayLateChangeItem>,
    val hasAnyWarning: Boolean
)

object CashBookReconciliationEngine {

    private fun isSalaryCategory(category: String): Boolean {
        val norm = category.trim().lowercase()
        return norm.contains("salary") || norm.contains("payroll") || norm.contains("वेतन")
    }

    /**
     * Runs a pure read-only reconciliation check on already loaded in-memory state.
     * Does NOT mutate any list or trigger any write.
     */
    fun evaluate(
        schoolId: String,
        dateIso: String,
        daySummary: CashBookDaySummary,
        feeReceipts: List<FeeReceiptRecord>,
        cashBookEntries: List<CashBookEntryRecord>,
        dayClosings: List<CashBookDayClosingRecord>,
        salaryMonthlyRecords: List<SalaryMonthlyRecord>,
        canViewSalaryData: Boolean
    ): CashBookReconciliationReport {
        val yearMonth = dateIso.take(7)

        // (a) Cash equation: Opening + Cash In - Cash Out == Expected Closing
        val openingPaise = daySummary.openingBalance.toLong() * 100L
        val cashInPaise = daySummary.totalCashIn.toLong() * 100L
        val cashOutPaise = daySummary.totalCashOut.toLong() * 100L
        val computedClosingPaise = openingPaise + cashInPaise - cashOutPaise
        val summaryClosingPaise = daySummary.expectedClosingCash.toLong() * 100L
        val eqDiffPaise = summaryClosingPaise - computedClosingPaise
        val eqMatches = eqDiffPaise == 0L

        // (b) Selected day's active issued receipts (CASH) vs Cash Book cash fee income
        val activeDayCashReceipts = feeReceipts.filter { r ->
            r.schoolId == schoolId &&
                r.receiptDateIso == dateIso &&
                !r.isCancelled &&
                r.paymentMode == PaymentMode.CASH
        }
        var receiptsCashPaise = 0L
        for (r in activeDayCashReceipts) receiptsCashPaise += r.amountPaid.toLong() * 100L
        val cbFeeCashInPaise = daySummary.cashFeeIncome.toLong() * 100L
        val rcpCashDiffPaise = receiptsCashPaise - cbFeeCashInPaise
        val rcpCashMatches = rcpCashDiffPaise == 0L

        // (c) RC-1: Salary paid records vs Cash Book salary outflows for selected month
        // Only computed when caller can view salary data; otherwise explicitly flagged as role-restricted.
        var cbSalaryOutflowPaise = 0L
        for (entry in cashBookEntries) {
            if (entry.schoolId == schoolId &&
                !entry.isCancelled &&
                entry.isExpense &&
                entry.dateIso.startsWith(yearMonth) &&
                isSalaryCategory(entry.category)
            ) {
                cbSalaryOutflowPaise += entry.amount.toLong() * 100L
            }
        }
        var salaryPaidPaise = 0L
        if (canViewSalaryData) {
            for (rec in salaryMonthlyRecords) {
                if (rec.schoolId == schoolId &&
                    rec.yearMonth == yearMonth &&
                    rec.status == SalaryPaymentStatus.PAID
                ) {
                    salaryPaidPaise += rec.netPayableRs.toLong() * 100L
                }
            }
        }
        val salaryGapPaise = if (canViewSalaryData) salaryPaidPaise - cbSalaryOutflowPaise else 0L
        val hasSalaryGapWarning = canViewSalaryData && salaryGapPaise != 0L

        // (d) RC-7: Closed-day late changes warning
        val closing = dayClosings.firstOrNull { it.schoolId == schoolId && it.dateIso == dateIso }
        val isDayClosed = closing != null && closing.closedAtMs > 0L
        val closedAtMs = closing?.closedAtMs ?: 0L
        val lateChanges = mutableListOf<ClosedDayLateChangeItem>()

        if (isDayClosed) {
            for (entry in cashBookEntries) {
                if (entry.schoolId != schoolId || entry.dateIso != dateIso) continue
                val amountPaise = entry.amount.toLong() * 100L
                if (entry.createdAtMs > closedAtMs) {
                    lateChanges.add(
                        ClosedDayLateChangeItem(
                            sourceType = "CASHBOOK_ENTRY",
                            refId = entry.id,
                            label = entry.category,
                            changeKind = "CREATED_AFTER_CLOSE",
                            amountPaise = amountPaise,
                            changedAtMs = entry.createdAtMs,
                            closedAtMs = closedAtMs
                        )
                    )
                } else if (entry.clientEditedAtMs > closedAtMs && !entry.isCancelled) {
                    lateChanges.add(
                        ClosedDayLateChangeItem(
                            sourceType = "CASHBOOK_ENTRY",
                            refId = entry.id,
                            label = entry.category,
                            changeKind = "EDITED_AFTER_CLOSE",
                            amountPaise = amountPaise,
                            changedAtMs = entry.clientEditedAtMs,
                            closedAtMs = closedAtMs
                        )
                    )
                }
                if (entry.isCancelled && entry.cancelledAtMs > closedAtMs) {
                    lateChanges.add(
                        ClosedDayLateChangeItem(
                            sourceType = "CASHBOOK_ENTRY",
                            refId = entry.id,
                            label = entry.category,
                            changeKind = "CANCELLED_AFTER_CLOSE",
                            amountPaise = amountPaise,
                            changedAtMs = entry.cancelledAtMs,
                            closedAtMs = closedAtMs
                        )
                    )
                }
            }
            for (rcp in feeReceipts) {
                if (rcp.schoolId != schoolId || rcp.receiptDateIso != dateIso) continue
                val amountPaise = rcp.amountPaid.toLong() * 100L
                if (rcp.issuedAtMs > closedAtMs) {
                    lateChanges.add(
                        ClosedDayLateChangeItem(
                            sourceType = "RECEIPT",
                            refId = rcp.id,
                            label = rcp.receiptNumber,
                            changeKind = "CREATED_AFTER_CLOSE",
                            amountPaise = amountPaise,
                            changedAtMs = rcp.issuedAtMs,
                            closedAtMs = closedAtMs
                        )
                    )
                }
                if (rcp.isCancelled && rcp.cancelledAtMs > closedAtMs) {
                    lateChanges.add(
                        ClosedDayLateChangeItem(
                            sourceType = "RECEIPT",
                            refId = rcp.id,
                            label = rcp.receiptNumber,
                            changeKind = "CANCELLED_AFTER_CLOSE",
                            amountPaise = amountPaise,
                            changedAtMs = rcp.cancelledAtMs,
                            closedAtMs = closedAtMs
                        )
                    )
                }
            }
        }

        val sortedLateChanges = lateChanges.sortedByDescending { it.changedAtMs }
        val hasAnyWarning = !eqMatches || !rcpCashMatches || hasSalaryGapWarning || sortedLateChanges.isNotEmpty()

        return CashBookReconciliationReport(
            schoolId = schoolId,
            dateIso = dateIso,
            yearMonth = yearMonth,
            openingCashPaise = openingPaise,
            cashInPaise = cashInPaise,
            cashOutPaise = cashOutPaise,
            expectedClosingCashPaise = computedClosingPaise,
            summaryClosingCashPaise = summaryClosingPaise,
            equationMatches = eqMatches,
            equationDiffPaise = eqDiffPaise,
            activeDayReceiptsCashPaise = receiptsCashPaise,
            cashBookFeeCashInPaise = cbFeeCashInPaise,
            receiptsCashMatches = rcpCashMatches,
            receiptsCashDiffPaise = rcpCashDiffPaise,
            canViewSalaryData = canViewSalaryData,
            salaryPaidRecordsTotalPaise = salaryPaidPaise,
            cashBookSalaryOutflowPaise = cbSalaryOutflowPaise,
            salaryGapPaise = salaryGapPaise,
            hasSalaryGapWarning = hasSalaryGapWarning,
            isDayClosed = isDayClosed,
            dayClosedAtMs = closedAtMs,
            dayClosedByName = closing?.closedByName.orEmpty(),
            closedDayLateChanges = sortedLateChanges,
            hasAnyWarning = hasAnyWarning
        )
    }
}
