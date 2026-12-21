package com.example.domain

import java.util.Locale

// ============================================================================
// D4-A PART 1: FEE HEAD-WISE & CASHIER HANDOVER REPORT ENGINE (READ-ONLY)
// Pure Kotlin (zero Android/Firebase imports). Uses Long paise arithmetic only.
// ============================================================================

data class FeeHeadBreakdownRow(
    val headKey: String,
    val headLabel: String,
    val lineCount: Int,
    val totalPaise: Long
)

data class FeeModeBreakdownRow(
    val paymentMode: PaymentMode,
    val modeLabel: String,
    val receiptCount: Int,
    val totalPaise: Long
)

data class FeeCashierBreakdownRow(
    val cashierUid: String,
    val cashierName: String,
    val receiptCount: Int,
    val cashPaise: Long,
    val nonCashPaise: Long,
    val totalPaise: Long
)

data class FeeReceiptAllocationMismatch(
    val receiptId: String,
    val receiptNumber: String,
    val receiptAmountPaidPaise: Long,
    val sumLineAllocatedPaise: Long,
    val diffPaise: Long
)

data class FeeHandoverReport(
    val schoolId: String,
    val session: String,
    val startDateIso: String,
    val endDateIso: String,
    val cashierUidFilter: String?,
    val activeReceipts: List<FeeReceiptRecord>,
    val cancelledReceipts: List<FeeReceiptRecord>,
    val headRows: List<FeeHeadBreakdownRow>,
    val modeRows: List<FeeModeBreakdownRow>,
    val cashierRows: List<FeeCashierBreakdownRow>,
    val headTotalPaise: Long,
    val modeTotalPaise: Long,
    val cashierTotalPaise: Long,
    val cancelledTotalPaise: Long,
    val totalConcessionPaise: Long,
    val allocationMismatches: List<FeeReceiptAllocationMismatch>,
    val isReconciled: Boolean,
    val mismatchCount: Int
)

object FeeHandoverReportEngine {

    /**
     * Resolves a human-readable ledger label strictly from existing [FeeHeadType] definitions
     * or the receipt line item's `headKey` / `title` (zero invented ledger names).
     */
    fun resolveHeadLabel(headKey: String, fallbackTitle: String = ""): String {
        val normalized = headKey.trim().uppercase(Locale.US)
        val matched = FeeHeadType.entries.firstOrNull { it.wireKey.equals(normalized, ignoreCase = true) }
        return when {
            matched != null -> matched.label
            normalized.isNotBlank() -> normalized.replace('_', ' ')
            fallbackTitle.isNotBlank() -> fallbackTitle.trim()
            else -> "UNSPECIFIED"
        }
    }

    /**
     * Computes head-wise, mode-wise, and cashier-wise totals strictly in `Long` paise from
     * existing in-memory [receipts]. Cancelled receipts are excluded from all totals and listed
     * separately. Verifies `headTotalPaise == modeTotalPaise == cashierTotalPaise`.
     */
    fun buildReport(
        receipts: List<FeeReceiptRecord>,
        schoolId: String,
        session: String,
        startDateIso: String,
        endDateIso: String,
        cashierUidFilter: String? = null
    ): FeeHandoverReport {
        val inScope = receipts.filter { r ->
            r.schoolId == schoolId &&
                r.session.equals(session, ignoreCase = true) &&
                LeaveSubDateUtils.isDateWithinRange(r.receiptDateIso, startDateIso, endDateIso) &&
                (cashierUidFilter.isNullOrBlank() || r.receivedByUid == cashierUidFilter)
        }.sortedWith(compareBy<FeeReceiptRecord> { it.receiptDateIso }.thenBy { it.sequenceNo }.thenBy { it.receiptNumber })

        val active = inScope.filter { !it.isCancelled }
        val cancelled = inScope.filter { it.isCancelled }

        // Head-wise aggregation using exact Long paise from lineItems[].paidAllocated
        val headTotals = linkedMapOf<String, Pair<String, MutableList<Long>>>()
        val mismatches = mutableListOf<FeeReceiptAllocationMismatch>()

        for (rcp in active) {
            val receiptPaidPaise = rcp.amountPaid.toLong() * 100L
            var lineSumPaise = 0L
            for (line in rcp.lineItems) {
                val key = line.headKey.trim().uppercase(Locale.US).ifBlank { "UNSPECIFIED" }
                val label = resolveHeadLabel(key, line.title)
                val linePaise = line.paidAllocated.toLong() * 100L
                lineSumPaise += linePaise
                val bucket = headTotals.getOrPut(key) { label to mutableListOf() }
                bucket.second.add(linePaise)
            }
            if (lineSumPaise != receiptPaidPaise) {
                mismatches.add(
                    FeeReceiptAllocationMismatch(
                        receiptId = rcp.id,
                        receiptNumber = rcp.receiptNumber,
                        receiptAmountPaidPaise = receiptPaidPaise,
                        sumLineAllocatedPaise = lineSumPaise,
                        diffPaise = receiptPaidPaise - lineSumPaise
                    )
                )
            }
        }

        val headRows = headTotals.entries
            .map { (key, value) ->
                val (label, amounts) = value
                var sum = 0L
                for (a in amounts) sum += a
                FeeHeadBreakdownRow(
                    headKey = key,
                    headLabel = label,
                    lineCount = amounts.size,
                    totalPaise = sum
                )
            }
            .sortedWith(compareByDescending<FeeHeadBreakdownRow> { it.totalPaise }.thenBy { it.headKey })

        // Mode-wise aggregation
        val modeRows = PaymentMode.entries.map { mode ->
            val modeReceipts = active.filter { it.paymentMode == mode }
            var sum = 0L
            for (r in modeReceipts) sum += r.amountPaid.toLong() * 100L
            FeeModeBreakdownRow(
                paymentMode = mode,
                modeLabel = mode.label,
                receiptCount = modeReceipts.size,
                totalPaise = sum
            )
        }

        // Cashier-wise aggregation (handover)
        val cashierBuckets = linkedMapOf<String, MutableList<FeeReceiptRecord>>()
        for (r in active) {
            val uid = r.receivedByUid.trim().ifBlank { "unknown" }
            cashierBuckets.getOrPut(uid) { mutableListOf() }.add(r)
        }
        val cashierRows = cashierBuckets.entries
            .map { (uid, list) ->
                val displayName = list.firstNotNullOfOrNull { it.receivedByName.trim().takeIf(String::isNotEmpty) }
                    ?: uid
                var cashPaise = 0L
                var nonCashPaise = 0L
                for (r in list) {
                    val p = r.amountPaid.toLong() * 100L
                    if (r.paymentMode == PaymentMode.CASH) cashPaise += p else nonCashPaise += p
                }
                FeeCashierBreakdownRow(
                    cashierUid = uid,
                    cashierName = displayName,
                    receiptCount = list.size,
                    cashPaise = cashPaise,
                    nonCashPaise = nonCashPaise,
                    totalPaise = cashPaise + nonCashPaise
                )
            }
            .sortedWith(compareByDescending<FeeCashierBreakdownRow> { it.totalPaise }.thenBy { it.cashierName.lowercase(Locale.US) })

        var headTotalPaise = 0L
        for (h in headRows) headTotalPaise += h.totalPaise

        var modeTotalPaise = 0L
        for (m in modeRows) modeTotalPaise += m.totalPaise

        var cashierTotalPaise = 0L
        for (c in cashierRows) cashierTotalPaise += c.totalPaise

        var cancelledTotalPaise = 0L
        for (r in cancelled) cancelledTotalPaise += r.amountPaid.toLong() * 100L

        var concessionTotalPaise = 0L
        for (r in active) concessionTotalPaise += r.concessionAmount.toLong() * 100L

        val totalsEqual = (headTotalPaise == modeTotalPaise) && (modeTotalPaise == cashierTotalPaise)
        val mismatchCount = mismatches.size + (if (!totalsEqual) 1 else 0)

        return FeeHandoverReport(
            schoolId = schoolId,
            session = session,
            startDateIso = startDateIso,
            endDateIso = endDateIso,
            cashierUidFilter = cashierUidFilter?.takeIf { it.isNotBlank() },
            activeReceipts = active,
            cancelledReceipts = cancelled,
            headRows = headRows,
            modeRows = modeRows,
            cashierRows = cashierRows,
            headTotalPaise = headTotalPaise,
            modeTotalPaise = modeTotalPaise,
            cashierTotalPaise = cashierTotalPaise,
            cancelledTotalPaise = cancelledTotalPaise,
            totalConcessionPaise = concessionTotalPaise,
            allocationMismatches = mismatches,
            isReconciled = totalsEqual && mismatches.isEmpty(),
            mismatchCount = mismatchCount
        )
    }

    /**
     * Standard Handover CSV (UTF-8 BOM, RFC-4180, OWASP formula-injection guard, 2-decimal amounts, IST dates).
     * Returns empty string when [canExport] is false (defense-in-depth permission check).
     */
    fun buildStandardCsv(
        schoolName: String,
        report: FeeHandoverReport,
        canExport: Boolean
    ): String {
        if (!canExport) return ""
        val header = listOf(
            "Section",
            "School",
            "Date (IST)",
            "Receipt No",
            "Status",
            "Student Name",
            "Class-Section",
            "Cashier",
            "Payment Mode",
            "Fee Head",
            "Amount (Rs)",
            "Cash (Rs)",
            "Non-Cash (Rs)",
            "Count",
            "Notes"
        )
        val rows = mutableListOf<List<Pair<String, Boolean>>>()

        // Head-wise summary rows
        for (h in report.headRows) {
            rows.add(
                listOf(
                    "HEAD_SUMMARY" to false,
                    schoolName to false,
                    "${MoneyCsvFormatter.formatIstDateFromIso(report.startDateIso)} to ${MoneyCsvFormatter.formatIstDateFromIso(report.endDateIso)}" to false,
                    "" to false,
                    "ACTIVE" to false,
                    "" to false,
                    "" to false,
                    "" to false,
                    "" to false,
                    h.headLabel to false,
                    MoneyCsvFormatter.formatPaiseDecimal(h.totalPaise) to true,
                    "" to false,
                    "" to false,
                    h.lineCount.toString() to true,
                    "" to false
                )
            )
        }

        // Mode-wise summary rows
        for (m in report.modeRows) {
            rows.add(
                listOf(
                    "MODE_SUMMARY" to false,
                    schoolName to false,
                    "" to false,
                    "" to false,
                    "ACTIVE" to false,
                    "" to false,
                    "" to false,
                    "" to false,
                    m.modeLabel to false,
                    "" to false,
                    MoneyCsvFormatter.formatPaiseDecimal(m.totalPaise) to true,
                    "" to false,
                    "" to false,
                    m.receiptCount.toString() to true,
                    "" to false
                )
            )
        }

        // Cashier handover rows
        for (c in report.cashierRows) {
            rows.add(
                listOf(
                    "CASHIER_HANDOVER" to false,
                    schoolName to false,
                    "" to false,
                    "" to false,
                    "ACTIVE" to false,
                    "" to false,
                    "" to false,
                    c.cashierName to false,
                    "" to false,
                    "" to false,
                    MoneyCsvFormatter.formatPaiseDecimal(c.totalPaise) to true,
                    MoneyCsvFormatter.formatPaiseDecimal(c.cashPaise) to true,
                    MoneyCsvFormatter.formatPaiseDecimal(c.nonCashPaise) to true,
                    c.receiptCount.toString() to true,
                    "" to false
                )
            )
        }

        // Mandatory reconciliation check row
        val reconStatus = if (report.isReconciled) "RECONCILED_OK" else "MISMATCH_${report.mismatchCount}"
        rows.add(
            listOf(
                "RECONCILIATION_CHECK" to false,
                schoolName to false,
                "" to false,
                "" to false,
                reconStatus to false,
                "" to false,
                "" to false,
                "" to false,
                "ModeTotal=${MoneyCsvFormatter.formatPaiseDecimal(report.modeTotalPaise)}" to false,
                "HeadTotal=${MoneyCsvFormatter.formatPaiseDecimal(report.headTotalPaise)}" to false,
                MoneyCsvFormatter.formatPaiseDecimal(report.cashierTotalPaise) to true,
                "" to false,
                "" to false,
                report.mismatchCount.toString() to true,
                "Head==Mode==Cashier:${report.isReconciled}" to false
            )
        )

        // Cancelled receipts listed separately
        for (r in report.cancelledReceipts) {
            rows.add(
                listOf(
                    "CANCELLED_RECEIPT" to false,
                    schoolName to false,
                    MoneyCsvFormatter.formatIstDateFromIso(r.receiptDateIso) to false,
                    r.receiptNumber to false,
                    "CANCELLED" to false,
                    r.studentName to false,
                    "${r.className}-${r.section}" to false,
                    r.receivedByName to false,
                    r.paymentMode.label to false,
                    "" to false,
                    MoneyCsvFormatter.formatPaiseDecimal(r.amountPaid.toLong() * 100L) to true,
                    "" to false,
                    "" to false,
                    "1" to true,
                    r.cancelReason to false
                )
            )
        }

        return MoneyCsvFormatter.buildTypedDocument(header, rows)
    }

    /**
     * Tally / CA voucher-style CSV with exact columns:
     * `Date, Voucher No, Voucher Type, Ledger, Amount, Mode, Narration`.
     * Ledger names come strictly from existing fee heads ([resolveHeadLabel]).
     * Cancelled receipts are excluded from vouchers.
     * Returns empty string when [canExport] is false.
     */
    fun buildTallyVoucherCsv(
        report: FeeHandoverReport,
        canExport: Boolean
    ): String {
        if (!canExport) return ""
        val header = listOf(
            "Date",
            "Voucher No",
            "Voucher Type",
            "Ledger",
            "Amount",
            "Mode",
            "Narration"
        )
        val rows = mutableListOf<List<Pair<String, Boolean>>>()
        for (rcp in report.activeReceipts) {
            val istDate = MoneyCsvFormatter.formatIstDateFromIso(rcp.receiptDateIso)
            val studentDesc = "${rcp.studentName} (${rcp.className}-${rcp.section})"
            for (line in rcp.lineItems) {
                val linePaise = line.paidAllocated.toLong() * 100L
                if (linePaise == 0L) continue
                val ledger = resolveHeadLabel(line.headKey, line.title)
                val narration = buildString {
                    append(studentDesc)
                    if (rcp.studentAdmNo.isNotBlank()) append(" | Adm: ${rcp.studentAdmNo}")
                    if (line.title.isNotBlank()) append(" | ${line.title}")
                    if (rcp.receivedByName.isNotBlank()) append(" | Cashier: ${rcp.receivedByName}")
                    if (rcp.paymentNote.isNotBlank()) append(" | ${rcp.paymentNote}")
                }
                rows.add(
                    listOf(
                        istDate to false,
                        rcp.receiptNumber to false,
                        "Receipt" to false,
                        ledger to false,
                        MoneyCsvFormatter.formatPaiseDecimal(linePaise) to true,
                        rcp.paymentMode.label to false,
                        narration to false
                    )
                )
            }
        }
        return MoneyCsvFormatter.buildTypedDocument(header, rows)
    }
}
