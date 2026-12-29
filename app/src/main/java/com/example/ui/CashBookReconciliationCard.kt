package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CashBookReconciliationReport
import com.example.ui.design.InfoCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateTime
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

/**
 * Read-only Cash Book Reconciliation Check card ("हिसाब की जाँच", D4-A Part 4).
 * Shows (a) Opening + In - Out = Closing, (b) day issued receipts cash vs Cash Book fee cash-in,
 * (c) RC-1 paid-salary gap notice (role-dependent), and (d) RC-7 closed-day late-change warning.
 * ZERO Firestore writes — informational warning only.
 */
@Composable
internal fun CashBookReconciliationCard(
    report: CashBookReconciliationReport,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val okColor = semanticColorsFor(StatusTone.SUCCESS).content
    val warnColor = semanticColorsFor(StatusTone.WARNING).content
    val errColor = semanticColorsFor(StatusTone.ERROR).content

    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cashbook_reconciliation_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (report.hasAnyWarning) Icons.Default.Warning else Icons.Default.CheckCircle,
                    contentDescription = p10Label(isHindi, "हिसाब की जाँच", "Reconciliation Check"),
                    tint = if (report.hasAnyWarning) warnColor else okColor,
                    modifier = Modifier.size(18.dp)
                )
                AdaptiveTitleText(
                    text = p10Label(isHindi, "हिसाब की जाँच", "Reconciliation Check"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            StatusChip(
                label = if (report.hasAnyWarning) {
                    p10Label(isHindi, "चेतावनी", "Check")
                } else {
                    p10Label(isHindi, "सही", "Matched")
                },
                tone = if (report.hasAnyWarning) StatusTone.WARNING else StatusTone.SUCCESS,
                isHindi = isHindi
            )
        }

        // (a) Opening + In - Out = Closing
        CheckRow(
            label = p10Label(isHindi, "शुरुआती + आवक - खर्च = अंतिम नकद", "Opening + In - Out = Closing"),
            value = if (report.equationMatches) {
                formatIndianRupees(report.expectedClosingCashPaise / 100L)
            } else {
                suiteUiFmt(isHindi, "अंतर: {0}", "Diff: {0}", formatIndianRupees(report.equationDiffPaise / 100L))
            },
            isOk = report.equationMatches
        )

        // (b) Issued receipts cash total vs Cash Book cash-in from fees
        CheckRow(
            label = p10Label(isHindi, "जारी नकद रसीद बनाम रोकड़ बही आवक", "Day Cash Receipts vs Cash Book Fee In"),
            value = if (report.receiptsCashMatches) {
                formatIndianRupees(report.cashBookFeeCashInPaise / 100L)
            } else {
                suiteUiFmt(isHindi, "अंतर: {0}", "Diff: {0}", formatIndianRupees(report.receiptsCashDiffPaise / 100L))
            },
            isOk = report.receiptsCashMatches
        )

        // (c) RC-1: Paid salary gap notice (role-dependent)
        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
        if (report.canViewSalaryData) {
            if (report.hasSalaryGapWarning) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = suiteUiFmt(isHindi, "वेतन भुगतान अंतर (RC-1 • {0}): {1}", "Paid Salary Gap (RC-1 • {0}): {1}", report.yearMonth, formatIndianRupees(report.salaryGapPaise / 100L)),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = warnColor,
                        modifier = Modifier.testTag("cashbook_rc1_salary_gap_warning")
                    )
                    Text(
                        text = suiteUiFmt(isHindi, "वेतन रिकॉर्ड: {0} • रोकड़ बही वेतन खर्च: {1}", "Salary Paid Records: {0} • Cash Book Salary Out: {1}", formatIndianRupees(report.salaryPaidRecordsTotalPaise / 100L), formatIndianRupees(report.cashBookSalaryOutflowPaise / 100L)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            } else {
                CheckRow(
                    label = suiteUiFmt(isHindi, "मासिक वेतन मिलान ({0})", "Monthly Salary Match ({0})", report.yearMonth),
                    value = formatIndianRupees(report.cashBookSalaryOutflowPaise / 100L),
                    isOk = true
                )
            }
        } else {
            Text(
                text = suiteUiFmt(isHindi, "वेतन अंतर जाँच: केवल वेतन अनुमति वाले स्वामी या स्टाफ को दिखती है। रोकड़ बही वेतन खर्च: {0}", "Salary gap check (RC-1): Visible only to roles with salary permission. Cash Book salary entries: {0}", formatIndianRupees(report.cashBookSalaryOutflowPaise / 100L)),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        // (d) RC-7: Closed-day late changes warning (warning only, never blocks writes)
        if (report.isDayClosed && report.closedDayLateChanges.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.testTag("cashbook_rc7_closed_day_warning")
            ) {
                Text(
                    text = suiteUiFmt(isHindi, "बंद दिन के बाद परिवर्तन चेतावनी ({0}) • बंद: {1}", "Closed-day late change warning ({0}) • Closed: {1}", report.closedDayLateChanges.size, formatIstDateTime(report.dayClosedAtMs)),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = errColor
                )
                report.closedDayLateChanges.take(5).forEach { item ->
                    val kindLabel = when (item.changeKind) {
                        "CREATED_AFTER_CLOSE" -> p10Label(isHindi, "नई प्रविष्टि", "Created")
                        "EDITED_AFTER_CLOSE" -> p10Label(isHindi, "संपादित", "Edited")
                        "CANCELLED_AFTER_CLOSE" -> p10Label(isHindi, "रद्द", "Cancelled")
                        else -> item.changeKind
                    }
                    Text(
                        text = "• $kindLabel: ${item.label} (${formatIndianRupees(item.amountPaise / 100L)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = errColor
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckRow(
    label: String,
    value: String,
    isOk: Boolean
) {
    val okColor = semanticColorsFor(StatusTone.SUCCESS).content
    val errColor = semanticColorsFor(StatusTone.ERROR).content
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = if (isOk) okColor else errColor
        )
    }
}
