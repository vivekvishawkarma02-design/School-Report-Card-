package com.example

import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryStatus
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookReconciliationEngine
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeHandoverReportEngine
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.MoneyCsvFormatter
import com.example.domain.PaymentMode
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryPaymentStatus
import com.example.domain.SalaryPayoutCsvEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for D4-A money engines:
 * - Hand-checked head-wise / mode-wise / cashier-wise totals & reconciliation equality
 * - Cancelled receipts excluded from totals and listed separately
 * - Line-allocation mismatch detection
 * - CSV UTF-8 BOM, RFC-4180 quoting, OWASP formula-injection guard, Hindi names, 2 decimals
 * - Tally/CA voucher CSV exact column schema
 * - Bank NEFT/IMPS Salary Payout CSV blank bank/IFSC columns, zero-leakage log, permission gating
 * - Cash Book reconciliation check (equation, cash receipts match, RC-1 salary gap, RC-7 closed-day warning)
 */
class MoneyReportsD4AEngineTest {

    private fun line(
        id: String,
        headKey: String,
        title: String,
        paidRs: Int
    ) = FeeReceiptLineItem(
        lineId = id,
        lineType = FeeLineItemType.GRID_CELL,
        monthCode = "APR",
        headKey = headKey,
        title = title,
        quantity = 1,
        unitPrice = paidRs,
        lineGrossAmount = paidRs,
        concessionAllocated = 0,
        netPayableOnLine = paidRs,
        paidAllocated = paidRs,
        balanceDueAfterLine = 0
    )

    private fun receipt(
        id: String,
        no: String,
        studentName: String,
        dateIso: String = "2026-04-10",
        amountPaid: Int,
        mode: PaymentMode,
        cashierUid: String,
        cashierName: String,
        lines: List<FeeReceiptLineItem>,
        status: FeeReceiptStatus = FeeReceiptStatus.ISSUED,
        issuedAtMs: Long = 1000L,
        cancelledAtMs: Long = 0L,
        note: String = ""
    ) = FeeReceiptRecord(
        id = id,
        schoolId = "sch_1",
        session = "2026-27",
        receiptNumber = no,
        deviceNodeCode = "D1",
        sequenceNo = 1,
        receiptDateIso = dateIso,
        studentId = "stu_$id",
        studentName = studentName,
        studentAdmNo = "A$id",
        fatherName = "पिता",
        className = "5",
        section = "A",
        rollNo = 1,
        lineItems = lines,
        totalBeforeConcession = amountPaid,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = amountPaid,
        amountPaid = amountPaid,
        balanceDueOnReceipt = 0,
        paymentMode = mode,
        paymentNote = note,
        status = status,
        receivedByUid = cashierUid,
        receivedByName = cashierName,
        issuedAtMs = issuedAtMs,
        cancelledAtMs = cancelledAtMs,
        cancelReason = if (status == FeeReceiptStatus.CANCELLED) "Wrong entry" else ""
    )

    @Test
    fun handoverTotalsEqualAndCancelledExcluded() {
        val r1 = receipt(
            id = "1",
            no = "R-001",
            studentName = "आरव शर्मा",
            amountPaid = 1500,
            mode = PaymentMode.CASH,
            cashierUid = "u1",
            cashierName = "Clerk A",
            lines = listOf(
                line("l1", "TUITION", "Tuition Apr", 1000),
                line("l2", "TRANSPORT", "Bus Apr", 500)
            )
        )
        val r2 = receipt(
            id = "2",
            no = "R-002",
            studentName = "=CMD|'/C calc'!A0, \"Test\"",
            amountPaid = 2000,
            mode = PaymentMode.UPI,
            cashierUid = "u2",
            cashierName = "=ClerkB",
            lines = listOf(line("l3", "TUITION", "Tuition Apr", 2000))
        )
        val rCancelled = receipt(
            id = "3",
            no = "R-003",
            studentName = "Cancelled Student",
            amountPaid = 9999,
            mode = PaymentMode.CASH,
            cashierUid = "u1",
            cashierName = "Clerk A",
            lines = listOf(line("l4", "TUITION", "Tuition Apr", 9999)),
            status = FeeReceiptStatus.CANCELLED
        )

        val report = FeeHandoverReportEngine.buildReport(
            receipts = listOf(r1, r2, rCancelled),
            schoolId = "sch_1",
            session = "2026-27",
            startDateIso = "2026-04-01",
            endDateIso = "2026-04-30"
        )

        // Exact paise math: 1500 + 2000 = 3500 Rs = 350000 paise (cancelled 9999 excluded)
        assertTrue(report.isReconciled)
        assertEquals(0, report.mismatchCount)
        assertEquals(350_000L, report.headTotalPaise)
        assertEquals(350_000L, report.modeTotalPaise)
        assertEquals(350_000L, report.cashierTotalPaise)
        assertEquals(999_900L, report.cancelledTotalPaise)
        assertEquals(2, report.activeReceipts.size)
        assertEquals(1, report.cancelledReceipts.size)

        // Check head breakdown: TUITION = 3000, TRANSPORT = 500
        assertEquals(300_000L, report.headRows.first { it.headKey == "TUITION" }.totalPaise)
        assertEquals(50_000L, report.headRows.first { it.headKey == "TRANSPORT" }.totalPaise)

        // Standard CSV checks: BOM, formula injection guard, quotes/commas, Hindi, 2 decimals, recon row
        val stdCsv = FeeHandoverReportEngine.buildStandardCsv("सरस्वती विद्यालय", report, canExport = true)
        assertTrue(stdCsv.startsWith(MoneyCsvFormatter.UTF8_BOM))
        assertTrue(stdCsv.contains("RECONCILIATION_CHECK"))
        assertTrue(stdCsv.contains("RECONCILED_OK"))
        assertTrue(stdCsv.contains("3500.00"))
        assertTrue(stdCsv.contains("सरस्वती विद्यालय"))
        assertTrue(stdCsv.contains("'=ClerkB")) // formula-injection guard applied in standard CSV

        // Tally/CA CSV checks: exact columns & cancelled excluded
        val tallyCsv = FeeHandoverReportEngine.buildTallyVoucherCsv(report, canExport = true)
        assertTrue(tallyCsv.startsWith(MoneyCsvFormatter.UTF8_BOM))
        assertTrue(tallyCsv.contains("Date,Voucher No,Voucher Type,Ledger,Amount,Mode,Narration"))
        assertTrue(tallyCsv.contains("10-04-2026")) // IST format
        assertTrue(tallyCsv.contains("1000.00"))
        assertTrue(tallyCsv.contains("आरव शर्मा"))
        assertFalse(tallyCsv.contains("R-003")) // cancelled excluded
        assertTrue(tallyCsv.contains("\"'=CMD")) // formula + quote escaping

        // Permission gating: direct export call returns empty when denied
        assertEquals("", FeeHandoverReportEngine.buildStandardCsv("School", report, canExport = false))
        assertEquals("", FeeHandoverReportEngine.buildTallyVoucherCsv(report, canExport = false))
    }

    @Test
    fun handoverDetectsAllocationMismatch() {
        val badReceipt = receipt(
            id = "9",
            no = "R-BAD",
            studentName = "Mismatch Test",
            amountPaid = 1200,
            mode = PaymentMode.CASH,
            cashierUid = "u1",
            cashierName = "Clerk A",
            lines = listOf(line("l1", "TUITION", "Tuition", 1000)) // 200 missing from lineItems
        )
        val report = FeeHandoverReportEngine.buildReport(
            receipts = listOf(badReceipt),
            schoolId = "sch_1",
            session = "2026-27",
            startDateIso = "2026-04-01",
            endDateIso = "2026-04-30"
        )
        assertFalse(report.isReconciled)
        assertEquals(1, report.allocationMismatches.size)
        assertEquals(20_000L, report.allocationMismatches.first().diffPaise)
        assertTrue(report.mismatchCount >= 1)
    }

    @Test
    fun salaryPayoutCsvKeepsBankBlankAndEnforcesPermission() {
        val pending = SalaryMonthlyRecord(
            id = "s1",
            schoolId = "sch_1",
            yearMonth = "2026-04",
            staffId = "t1",
            staffName = "रमेश वर्मा",
            designation = "Teacher",
            netPayableRs = 25000,
            status = SalaryPaymentStatus.PENDING
        )
        val paid = SalaryMonthlyRecord(
            id = "s2",
            schoolId = "sch_1",
            yearMonth = "2026-04",
            staffId = "t2",
            staffName = "Paid Teacher",
            designation = "Teacher",
            netPayableRs = 30000,
            status = SalaryPaymentStatus.PAID
        )

        val denied = SalaryPayoutCsvEngine.buildPayoutCsv(
            records = listOf(pending, paid),
            schoolId = "sch_1",
            yearMonth = "2026-04",
            schoolName = "Demo",
            canExportSalary = false
        )
        assertEquals("", denied.csvContent)
        assertTrue(denied.rows.isEmpty())

        val allowed = SalaryPayoutCsvEngine.buildPayoutCsv(
            records = listOf(pending, paid),
            schoolId = "sch_1",
            yearMonth = "2026-04",
            schoolName = "Demo",
            canExportSalary = true
        )
        assertTrue(allowed.missingBankFieldsNotice)
        assertEquals(1, allowed.rows.size)
        assertEquals(1, allowed.excludedPaidCount)
        assertEquals("", allowed.rows.first().bankAccountNo)
        assertEquals("", allowed.rows.first().ifscCode)
        assertEquals(2_500_000L, allowed.totalPaise)
        assertTrue(allowed.csvContent.startsWith(MoneyCsvFormatter.UTF8_BOM))
        assertTrue(allowed.csvContent.contains("25000.00"))
        assertTrue(allowed.csvContent.contains("रमेश वर्मा"))
        assertTrue(allowed.csvContent.contains("डेटा नहीं मिला"))

        // Safe log must not contain staff name or bank details
        val safeLog = SalaryPayoutCsvEngine.safeSummaryForLog(allowed)
        assertFalse(safeLog.contains("रमेश"))
    }

    @Test
    fun cashBookReconciliationFlagsRc1AndRc7() {
        val closedAt = 5_000L
        val rcpOnTime = receipt(
            id = "r1", no = "R1", studentName = "A", dateIso = "2026-04-10",
            amountPaid = 1000, mode = PaymentMode.CASH, cashierUid = "u1", cashierName = "C",
            lines = listOf(line("l1", "TUITION", "T", 1000)),
            issuedAtMs = 2_000L
        )
        val rcpAfterClose = receipt(
            id = "r2", no = "R2", studentName = "B", dateIso = "2026-04-10",
            amountPaid = 500, mode = PaymentMode.CASH, cashierUid = "u1", cashierName = "C",
            lines = listOf(line("l2", "TUITION", "T", 500)),
            issuedAtMs = 8_000L
        )
        val cbEntryAfterClose = CashBookEntryRecord(
            id = "e1",
            schoolId = "sch_1",
            dateIso = "2026-04-10",
            entryType = CashBookEntryType.EXPENSE,
            category = "Salary Payment",
            amount = 10000,
            paymentMode = PaymentMode.CASH,
            status = CashBookEntryStatus.ACTIVE,
            createdAtMs = 9_000L
        )
        val closing = CashBookDayClosingRecord(
            id = "cls1",
            schoolId = "sch_1",
            dateIso = "2026-04-10",
            openingCashBalance = 500,
            cashInTotal = 1500,
            cashOutTotal = 10000,
            expectedClosingCash = -8000,
            countedCash = -8000,
            cashDifference = 0,
            closedByName = "Owner",
            closedAtMs = closedAt
        )
        val salaryPaid = SalaryMonthlyRecord(
            id = "sal1",
            schoolId = "sch_1",
            yearMonth = "2026-04",
            staffId = "t1",
            staffName = "Staff",
            netPayableRs = 15000,
            status = SalaryPaymentStatus.PAID
        )
        val daySummary = CashBookDaySummary(
            dateIso = "2026-04-10",
            openingBalance = 500,
            feeIncomeReceipts = listOf(rcpOnTime, rcpAfterClose),
            activeOtherIncomes = emptyList(),
            activeExpenses = listOf(cbEntryAfterClose),
            cancelledEntries = emptyList(),
            feeIncomeTotal = 1500,
            otherIncomeTotal = 0,
            totalMoneyIn = 1500,
            totalMoneyOut = 10000,
            netDayBalance = -8500,
            closingBalance = -8000,
            cashFeeIncome = 1500,
            cashOtherIncome = 0,
            totalCashIn = 1500,
            totalCashOut = 10000,
            expectedClosingCash = -8000,
            nonCashInTotal = 0,
            nonCashOutTotal = 0,
            savedClosing = closing
        )

        val ownerReport = CashBookReconciliationEngine.evaluate(
            schoolId = "sch_1",
            dateIso = "2026-04-10",
            daySummary = daySummary,
            feeReceipts = listOf(rcpOnTime, rcpAfterClose),
            cashBookEntries = listOf(cbEntryAfterClose),
            dayClosings = listOf(closing),
            salaryMonthlyRecords = listOf(salaryPaid),
            canViewSalaryData = true
        )
        assertTrue(ownerReport.equationMatches)
        assertTrue(ownerReport.receiptsCashMatches)
        assertTrue(ownerReport.hasSalaryGapWarning)
        assertEquals(500_000L, ownerReport.salaryGapPaise) // 15000 - 10000 = 5000 Rs
        assertEquals(2, ownerReport.closedDayLateChanges.size) // rcpAfterClose + cbEntryAfterClose
        assertTrue(ownerReport.hasAnyWarning)

        // Non-salary role must not see salary gap amount
        val clerkReport = CashBookReconciliationEngine.evaluate(
            schoolId = "sch_1",
            dateIso = "2026-04-10",
            daySummary = daySummary,
            feeReceipts = listOf(rcpOnTime, rcpAfterClose),
            cashBookEntries = listOf(cbEntryAfterClose),
            dayClosings = listOf(closing),
            salaryMonthlyRecords = listOf(salaryPaid),
            canViewSalaryData = false
        )
        assertFalse(clerkReport.hasSalaryGapWarning)
        assertEquals(0L, clerkReport.salaryGapPaise)
        assertEquals(0L, clerkReport.salaryPaidRecordsTotalPaise)
    }

    @Test
    fun csvFormulaInjectionCoversAllTriggers() {
        val triggers = listOf("=1+1", "+SUM(A1)", "@cmd", "\tfoo", "\rbar", "-cmd")
        for (t in triggers) {
            val escaped = MoneyCsvFormatter.cell(t)
            assertTrue("Expected formula guard for: $t -> $escaped", escaped.contains("'"))
        }
        assertEquals("1234.50", MoneyCsvFormatter.formatPaiseDecimal(123_450L))
        assertEquals("-12.05", MoneyCsvFormatter.formatPaiseDecimal(-1_205L))
        assertEquals("0.00", MoneyCsvFormatter.formatPaiseDecimal(0L))
    }
}
