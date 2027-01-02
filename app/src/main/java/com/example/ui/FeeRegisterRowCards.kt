package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.EntityLookup
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeRegisterDatePreset
import com.example.domain.FeeRegisterRow
import com.example.domain.FeeRegisterStatusFilter
import com.example.domain.FeeRegisterSummary
import com.example.domain.FeeRegisterTypeFilter
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SkeletonList
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.design.semanticColorsFor
import com.example.ui.design.staggerEnterOnce
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeeRegisterRowCard(
    row: FeeRegisterRow,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onOpenReceiptPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val rcp = row.receipt
    val isCancelled = rcp.isCancelled
    val fontScale = LocalDensity.current.fontScale
    val cancelledColors = semanticColorsFor(StatusTone.ERROR)

    InfoCard(
        onClick = onOpenReceiptPdf,
        modifier = modifier
            .fillMaxWidth()
            .testTag("fee_register_row_${rcp.receiptNumber}")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                // Header row: Receipt Number + Date + Mode & Status Badges
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = rcp.receiptNumber,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (isCancelled) cancelledColors.content else colors.primaryAccent
                        )
                        Text(
                            text = "• ${formatIstDateDdMmmYyyy(rcp.receiptDateIso)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusChip(
                            label = rcp.paymentMode.label,
                            tone = StatusTone.NEUTRAL,
                            isHindi = isHindi
                        )
                        row.feeTypes.forEach { ft ->
                            StatusChip(
                                label = suiteUiStr(isHindi, ft.labelHi, ft.labelEn),
                                tone = StatusTone.INFO,
                                isHindi = isHindi
                            )
                        }
                        if (isCancelled) {
                            StatusChip(
                                label = p10Label(isHindi, "रद्द", "CANCELLED"),
                                tone = StatusTone.ERROR,
                                leadingIcon = Icons.Default.Cancel,
                                isHindi = isHindi,
                                modifier = Modifier.testTag("fee_register_cancelled_badge_${rcp.receiptNumber}")
                            )
                        } else {
                            StatusChip(
                                label = p10Label(isHindi, "जारी", "Issued"),
                                tone = StatusTone.SUCCESS,
                                leadingIcon = Icons.Default.CheckCircle,
                                isHindi = isHindi
                            )
                        }
                    }
                }

                if (isTight) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FeeRegisterStudentDetailsBlock(row = row, isHindi = isHindi)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FeeRegisterAmountText(rcp = rcp, isHindi = isHindi)
                            FeeRegisterReprintButton(
                                receiptNumber = rcp.receiptNumber,
                                isHindi = isHindi,
                                onClick = onOpenReceiptPdf
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FeeRegisterStudentDetailsBlock(row = row, isHindi = isHindi)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            FeeRegisterAmountText(rcp = rcp, isHindi = isHindi)
                            Spacer(modifier = Modifier.height(4.dp))
                            FeeRegisterReprintButton(
                                receiptNumber = rcp.receiptNumber,
                                isHindi = isHindi,
                                onClick = onOpenReceiptPdf
                            )
                        }
                    }
                }

                if (isCancelled && rcp.cancelReason.isNotBlank()) {
                    Text(
                        text = suiteUiFmt(isHindi, "रद्द करने का कारण: {0}", "Cancel Reason: {0}", rcp.cancelReason),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeeRegisterStudentDetailsBlock(
    row: FeeRegisterRow,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val rcp = row.receipt

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "${row.resolvedStudentName.ifBlank { "Student" }} (${row.resolvedClassSection.ifBlank { rcp.className }})",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (rcp.studentAdmNo.isNotBlank()) {
                Text(
                    text = suiteUiFmt(isHindi, "प्रवेश #: {0}", "Adm: {0}", rcp.studentAdmNo),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (row.resolvedFatherName.isNotBlank()) {
                Text(
                    text = suiteUiFmt(isHindi, "पिता: {0}", "Father: {0}", row.resolvedFatherName),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (row.resolvedLivePhone.isNotBlank()) {
                Text(
                    text = "📞 ${row.resolvedLivePhone}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primaryAccent
                )
            }
        }
        if (rcp.lineItems.isNotEmpty()) {
            val lineSummary = rcp.lineItems.joinToString(", ") { "${it.title} (${formatIndianRupees(it.paidAllocated)})" }
            Text(
                text = lineSummary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun FeeRegisterAmountText(
    rcp: FeeReceiptRecord,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = formatIndianRupees(rcp.amountPaid),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textDecoration = if (rcp.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
            color = if (rcp.isCancelled) colors.negativeAmount else colors.primaryAccent
        )
        if (rcp.concessionAmount > 0) {
            Text(
                text = suiteUiFmt(isHindi, "छूट: {0}", "Conc: {0}", formatIndianRupees(rcp.concessionAmount)),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
internal fun FeeRegisterReprintButton(
    receiptNumber: String,
    isHindi: Boolean,
    onClick: () -> Unit
) {
    GlassButton(
        text = p10Label(isHindi, "रसीद पीडीएफ़", "Receipt PDF"),
        leadingIcon = Icons.Default.PictureAsPdf,
        variant = GlassButtonVariant.Secondary,
        onClick = onClick,
        modifier = Modifier.testTag("fee_register_pdf_btn_$receiptNumber")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeeRegisterFooterTotalsBar(
    summary: FeeRegisterSummary,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val density = LocalDensity.current
    val floatingClearance = if (com.example.ui.designsystem.LocalBottomOverlayConsumedByHost.current) {
        0.dp
    } else {
        com.example.ui.designsystem.LocalFloatingBottomBarClearance.current +
            com.example.ui.designsystem.LocalBottomAdClearance.current
    }
    val inEdgeToEdgeShell = com.example.ui.designsystem.LocalInEdgeToEdgeShell.current
    val navBottomInset = with(density) {
        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }
    val bottomNavPadding = if (floatingClearance == 0.dp && inEdgeToEdgeShell && !com.example.ui.designsystem.LocalBottomOverlayConsumedByHost.current) {
        navBottomInset
    } else {
        0.dp
    }
    Surface(
        tonalElevation = com.example.ui.design.DesignTokens.Elevation.floatingActionBar,
        shadowElevation = com.example.ui.design.DesignTokens.Elevation.floatingActionBar,
        color = colors.solidSurface,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (floatingClearance > 0.dp) Modifier.padding(bottom = floatingClearance)
                else Modifier
            )
            .testTag("fee_register_footer_totals")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = spacing.lg,
                    top = spacing.sm,
                    end = spacing.lg,
                    bottom = spacing.sm + bottomNavPadding
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = suiteUiFmt(isHindi, "सक्रिय रसीदें: {0}", "Active Receipts: {0}", summary.activeCount),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("fee_register_footer_active_count")
                )
                Text(
                    text = suiteUiFmt(isHindi, "कुल संग्रह: {0}", "Total Collected: {0}", formatIndianRupees(summary.totalNetCollected)),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent,
                    modifier = Modifier.testTag("fee_register_footer_total_collected")
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = suiteUiFmt(isHindi, "रद्द: {0} ({1}) • संग्रह से बाहर", "Cancelled: {0} ({1}) • Excluded", summary.cancelledCount, formatIndianRupees(summary.totalCancelledAmount)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (summary.cancelledCount > 0) colors.negativeAmount else colors.textSecondary,
                    modifier = Modifier.testTag("fee_register_footer_cancelled_summary")
                )

                val cashAmt = summary.totalByMode[PaymentMode.CASH] ?: 0
                val upiAmt = summary.totalByMode[PaymentMode.UPI] ?: 0
                val chequeAmt = summary.totalByMode[PaymentMode.CHEQUE] ?: 0
                val otherAmt = summary.totalByMode[PaymentMode.OTHER] ?: 0
                val fHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
                Text(
                    text = p10Fmt(fHi, "नकद {0} • UPI {1} • चेक {2}", "Cash {0} • UPI {1} • Chq {2}", formatIndianRupees(cashAmt), formatIndianRupees(upiAmt), formatIndianRupees(chequeAmt)) +
                        if (otherAmt > 0) p10Fmt(fHi, " • अन्य {0}", " • Oth {0}", formatIndianRupees(otherAmt)) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("fee_register_footer_mode_breakdown")
                )
            }
            if (summary.totalLateFineCollected > 0 || summary.totalOneTimeCollected > 0 || summary.totalRefundableCautionCollected > 0) {
                val policyFooter = buildList {
                    if (summary.totalLateFineCollected > 0) {
                        add(suiteUiFmt(isHindi, "विलंब शुल्क: {0}", "Late Fine: {0}", formatIndianRupees(summary.totalLateFineCollected)))
                    }
                    if (summary.totalOneTimeCollected > 0) {
                        add(suiteUiFmt(isHindi, "एकमुश्त: {0}", "One-Time: {0}", formatIndianRupees(summary.totalOneTimeCollected)))
                    }
                    if (summary.totalRefundableCautionCollected > 0) {
                        add(suiteUiFmt(isHindi, "वापसी धरोहर: {0}", "Refundable Caution: {0}", formatIndianRupees(summary.totalRefundableCautionCollected)))
                    }
                }.joinToString(" • ")
                Text(
                    text = policyFooter,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("fee_register_footer_policy_breakdown")
                )
            }
        }
    }
}
