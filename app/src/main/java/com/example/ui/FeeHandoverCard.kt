package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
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
import com.example.domain.FeeHandoverReport
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.theme.AppTheme

/**
 * Compact Fee Head-wise & Cashier Handover summary + reconciliation card (D4-A Part 1).
 * Strictly gated by caller behind `uiState.canViewFees`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeeHandoverCard(
    report: FeeHandoverReport,
    isHindi: Boolean,
    onExportPdf: () -> Unit,
    onExportStandardCsv: () -> Unit,
    onExportTallyCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val okColor = semanticColorsFor(StatusTone.SUCCESS).content
    val errColor = semanticColorsFor(StatusTone.ERROR).content

    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fee_handover_reconciliation_card")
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
                    imageVector = if (report.isReconciled) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = p10Label(isHindi, "हैंडओवर मिलान", "Handover Reconciliation"),
                    tint = if (report.isReconciled) okColor else errColor,
                    modifier = Modifier.size(18.dp)
                )
                AdaptiveTitleText(
                    text = p10Label(isHindi, "मद-वार व कैशियर हैंडओवर", "Head-wise & Cashier Handover"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            StatusChip(
                label = if (report.isReconciled) {
                    p10Label(isHindi, "मिलान सही", "Reconciled")
                } else {
                    p10Label(isHindi, "अंतर: ${report.mismatchCount}", "Mismatch: ${report.mismatchCount}")
                },
                tone = if (report.isReconciled) StatusTone.SUCCESS else StatusTone.ERROR,
                isHindi = isHindi
            )
        }

        if (!report.isReconciled) {
            Text(
                text = p10Label(
                    isHindi,
                    "चेतावनी: ${report.mismatchCount} मिलान अंतर मिला (मद=${formatIndianRupees(report.headTotalPaise / 100L)}, माध्यम=${formatIndianRupees(report.modeTotalPaise / 100L)}, कैशियर=${formatIndianRupees(report.cashierTotalPaise / 100L)})।",
                    "Warning: ${report.mismatchCount} mismatch(es) found (Head=${formatIndianRupees(report.headTotalPaise / 100L)}, Mode=${formatIndianRupees(report.modeTotalPaise / 100L)}, Cashier=${formatIndianRupees(report.cashierTotalPaise / 100L)})."
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = errColor,
                modifier = Modifier.testTag("fee_handover_mismatch_warning")
            )
        } else {
            Text(
                text = p10Label(
                    isHindi,
                    "मद = माध्यम = कैशियर: ${formatIndianRupees(report.cashierTotalPaise / 100L)} (${report.activeReceipts.size} सक्रिय, ${report.cancelledReceipts.size} रद्द)",
                    "Head = Mode = Cashier: ${formatIndianRupees(report.cashierTotalPaise / 100L)} (${report.activeReceipts.size} active, ${report.cancelledReceipts.size} cancelled)"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        if (report.cashierRows.isNotEmpty()) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                report.cashierRows.take(5).forEach { c ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${c.cashierName} (${c.receiptCount})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatIndianRupees(c.totalPaise / 100L),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            PrimaryButton(
                text = p10Label(isHindi, "हैंडओवर PDF", "Handover PDF"),
                leadingIcon = Icons.Default.PictureAsPdf,
                isHindi = isHindi,
                onClick = onExportPdf,
                modifier = Modifier.testTag("fee_handover_pdf_button")
            )
            SecondaryButton(
                text = p10Label(isHindi, "हैंडओवर CSV", "Handover CSV"),
                leadingIcon = Icons.Default.Download,
                isHindi = isHindi,
                onClick = onExportStandardCsv,
                modifier = Modifier.testTag("fee_handover_csv_button")
            )
            SecondaryButton(
                text = p10Label(isHindi, "Tally/CA CSV", "Tally/CA CSV"),
                leadingIcon = Icons.Default.Download,
                isHindi = isHindi,
                onClick = onExportTallyCsv,
                modifier = Modifier.testTag("fee_handover_tally_csv_button")
            )
        }
    }
}
