package com.example.domain

import java.util.Locale

// ============================================================================
// D4-A PART 3B: BANK NEFT/IMPS SALARY PAYOUT CSV ENGINE (READ-ONLY)
// Pure Kotlin (zero Android/Firebase imports).
//
// VERIFIED DATA GAP: StaffSalaryProfileRecord and SalaryMonthlyRecord do NOT
// contain Bank Account Number or IFSC Code fields. Columns are kept blank and
// missingBankFieldsNotice is explicitly true ("डेटा नहीं मिला").
// SECURITY: Never log Bank Account No., IFSC, or employee payout details.
// ============================================================================

data class SalaryPayoutCsvRow(
    val staffId: String,
    val staffName: String,
    val designation: String,
    val yearMonth: String,
    val bankAccountNo: String = "",
    val ifscCode: String = "",
    val netPayablePaise: Long,
    val narration: String
)

data class SalaryPayoutCsvResult(
    val yearMonth: String,
    val rows: List<SalaryPayoutCsvRow>,
    val totalPaise: Long,
    val csvContent: String,
    val missingBankFieldsNotice: Boolean,
    val excludedPaidCount: Int,
    val excludedZeroCount: Int
)

object SalaryPayoutCsvEngine {

    const val MISSING_BANK_DATA_HI = "डेटा नहीं मिला: स्टाफ प्रोफ़ाइल में बैंक खाता संख्या व IFSC उपलब्ध नहीं हैं (कॉलम खाली रखे गए हैं)।"
    const val MISSING_BANK_DATA_EN = "Data not found: Bank Account No. and IFSC are not stored on staff salary profiles (columns left blank)."

    /**
     * Builds NEFT/IMPS payout rows for ready-to-pay (`PENDING` with `netPayableRs > 0`) staff
     * records of [yearMonth]. Returns empty result when [canExportSalary] is false.
     */
    fun buildPayoutCsv(
        records: List<SalaryMonthlyRecord>,
        schoolId: String,
        yearMonth: String,
        schoolName: String,
        canExportSalary: Boolean
    ): SalaryPayoutCsvResult {
        if (!canExportSalary) {
            return SalaryPayoutCsvResult(
                yearMonth = yearMonth,
                rows = emptyList(),
                totalPaise = 0L,
                csvContent = "",
                missingBankFieldsNotice = true,
                excludedPaidCount = 0,
                excludedZeroCount = 0
            )
        }

        val monthRecords = records
            .filter { it.schoolId == schoolId && it.yearMonth == yearMonth }
            .sortedBy { it.staffName.lowercase(Locale.US) }

        var excludedPaid = 0
        var excludedZero = 0
        var totalPaise = 0L
        val rows = mutableListOf<SalaryPayoutCsvRow>()

        for (rec in monthRecords) {
            if (rec.status == SalaryPaymentStatus.PAID) {
                excludedPaid++
                continue
            }
            if (rec.netPayableRs <= 0) {
                excludedZero++
                continue
            }
            val netPaise = rec.netPayableRs.toLong() * 100L
            totalPaise += netPaise
            val cleanSchool = schoolName.trim().ifBlank { "School" }
            val narration = "Salary $yearMonth - $cleanSchool"
            rows.add(
                SalaryPayoutCsvRow(
                    staffId = rec.staffId,
                    staffName = rec.staffName,
                    designation = rec.designation,
                    yearMonth = rec.yearMonth,
                    bankAccountNo = "",
                    ifscCode = "",
                    netPayablePaise = netPaise,
                    narration = narration
                )
            )
        }

        val header = listOf(
            "Staff Name",
            "Designation",
            "Bank Account No.",
            "IFSC Code",
            "Amount (Rs)",
            "Mode",
            "Narration",
            "Data Note"
        )
        val csvRows = rows.map { r ->
            listOf(
                r.staffName to false,
                r.designation to false,
                r.bankAccountNo to false,
                r.ifscCode to false,
                MoneyCsvFormatter.formatPaiseDecimal(r.netPayablePaise) to true,
                "NEFT/IMPS" to false,
                r.narration to false,
                "Bank A/C & IFSC: डेटा नहीं मिला" to false
            )
        }
        val csv = MoneyCsvFormatter.buildTypedDocument(header, csvRows)

        return SalaryPayoutCsvResult(
            yearMonth = yearMonth,
            rows = rows,
            totalPaise = totalPaise,
            csvContent = csv,
            missingBankFieldsNotice = true,
            excludedPaidCount = excludedPaid,
            excludedZeroCount = excludedZero
        )
    }

    /**
     * Returns a non-sensitive diagnostic summary safe for analytics/crash-reporting (zero PII/bank data).
     */
    fun safeSummaryForLog(result: SalaryPayoutCsvResult): String =
        "salaryPayout(month=${result.yearMonth}, count=${result.rows.size}, totalPaise=${result.totalPaise}, missingBankFields=${result.missingBankFieldsNotice})"
}
