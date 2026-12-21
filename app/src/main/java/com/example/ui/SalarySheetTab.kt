package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.EntityLookup
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryPaymentStatus
import com.example.domain.SalaryRuleConfig
import com.example.domain.SalarySlipPageSize
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonthlySalarySheetTab(
    isHindi: Boolean,
    canEdit: Boolean,
    isOwner: Boolean,
    selectedYearMonth: String,
    onChangeYearMonth: (String) -> Unit,
    isMonthLocked: Boolean,
    ruleConfig: SalaryRuleConfig,
    records: List<SalaryMonthlyRecord>,
    profilesCount: Int,
    entityLookup: EntityLookup,
    onPullAndCompute: () -> Unit,
    onToggleLockClick: () -> Unit,
    onEditRulesClick: () -> Unit,
    onGoToSetupClick: () -> Unit,
    onAdjustRecord: (SalaryMonthlyRecord) -> Unit,
    onMarkPaidRecord: (SalaryMonthlyRecord) -> Unit,
    onPrintSlip: (SalaryMonthlyRecord, SalarySlipPageSize) -> Unit,
    onPrintMonthSummary: () -> Unit,
    onExportCsv: () -> Unit,
    canExportBankPayout: Boolean = false,
    onExportBankPayoutCsv: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val totalNet = records.sumOf { it.netPayableRs }
    val totalPaid = records.filter { it.status == SalaryPaymentStatus.PAID }.sumOf { it.netPayableRs }
    val totalPending = (totalNet - totalPaid).coerceAtLeast(0)

    Column(modifier = Modifier.fillMaxSize()) {
        val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // Month Selector + Owner Lock Control
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onChangeYearMonth(stepYearMonth(selectedYearMonth, -1)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous month",
                                tint = colors.primaryAccent
                            )
                        }
                        Text(
                            text = com.example.ui.design.formatIstMonthYear(selectedYearMonth, isHindi),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { onChangeYearMonth(stepYearMonth(selectedYearMonth, 1)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next month",
                                tint = colors.primaryAccent
                            )
                        }
                    }

                    if (isOwner) {
                        GlassButton(
                            text = if (isMonthLocked) p10Label(isHindi, "माह लॉक है", "Locked")
                            else p10Label(isHindi, "माह लॉक करें", "Lock Month"),
                            onClick = onToggleLockClick,
                            leadingIcon = if (isMonthLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            variant = GlassButtonVariant.Secondary,
                            isDestructive = isMonthLocked,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("salary_lock_month_button")
                        )
                    } else if (isMonthLocked) {
                        GlassSurface(
                            tintOverride = colors.negativeAmountContainer,
                            shape = RoundedCornerShape(radii.sm),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = colors.negativeAmount,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = p10Label(isHindi, "माह लॉक है", "Month Locked"),
                                    color = colors.negativeAmount,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Monthly Key Number Summary Card + Active Rule Banner
            item {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "मासिक वेतन सारांश", "Monthly Payroll Summary"),
                    subtitle = "${com.example.ui.design.formatIstMonthYear(selectedYearMonth, isHindi)} • ${records.size} ${p10Label(isHindi, "स्टाफ", "staff")}",
                    keyLabel = p10Label(isHindi, "कुल शुद्ध वेतन", "Total Net Salary"),
                    keyValue = com.example.ui.design.formatIndianRupees(totalNet),
                    keyValueTestTag = "salary_total_net_value",
                    leadingIcon = AppIcons.Salary,
                    isWarning = totalPending > 0,
                    badgeText = if (totalPending > 0) p10Label(isHindi, "बकाया", "Due")
                    else p10Label(isHindi, "पूर्ण", "Settled"),
                    details = listOf(
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "भुगतान पूर्ण", "Paid (in Cash Book)"),
                            value = com.example.ui.design.formatIndianRupees(totalPaid),
                            accentColor = colors.positiveAmount,
                            testTag = "salary_total_paid_metric"
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "बकाया वेतन", "Pending"),
                            value = com.example.ui.design.formatIndianRupees(totalPending),
                            accentColor = if (totalPending > 0) colors.warningMoneyDue else colors.positiveAmount,
                            testTag = "salary_total_pending_metric"
                        )
                    ),
                    extraContent = {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.sm)
                            ) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        Text(
                                            text = p10Label(
                                                isHindi,
                                                "सक्रिय उपस्थिति नियम:",
                                                "Active Attendance Deduction Rule:"
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent
                                        )
                                        Text(
                                            text = ruleConfig.ruleSummaryText(isHindi),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        GlassButton(
                                            text = p10Label(isHindi, "नियम बदलें", "Edit Rule"),
                                            onClick = onEditRulesClick,
                                            leadingIcon = Icons.Filled.Tune,
                                            variant = GlassButtonVariant.Text,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = p10Label(
                                                    isHindi,
                                                    "सक्रिय उपस्थिति व कटौती नियम:",
                                                    "Active Attendance Deduction Rule:"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primaryAccent
                                            )
                                            Text(
                                                text = ruleConfig.ruleSummaryText(isHindi),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        GlassButton(
                                            text = p10Label(isHindi, "नियम", "Rule"),
                                            onClick = onEditRulesClick,
                                            leadingIcon = Icons.Filled.Tune,
                                            variant = GlassButtonVariant.Text
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            }

            if (records.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Salary,
                        title = p10Label(isHindi, "वेतन पत्रक तैयार नहीं", "No Monthly Sheet Yet"),
                        message = if (profilesCount == 0) {
                            p10Label(
                                isHindi,
                                "अभी किसी स्टाफ का वेतन सेटअप नहीं है। पहले 'स्टाफ सेटअप' टैब में शिक्षकों को इम्पोर्ट या जोड़ें।",
                                "No staff salary profiles found yet. Import teachers or add staff in the Staff Setup tab first."
                            )
                        } else {
                            p10Label(
                                isHindi,
                                "$selectedYearMonth के लिए वेतन पत्रक तैयार करने हेतु नीचे 'उपस्थिति से वेतन गणना करें' दबाएँ।",
                                "Tap 'Pull Attendance & Compute' below to generate the salary sheet for $selectedYearMonth."
                            )
                        },
                        actionLabel = if (profilesCount == 0) p10Label(isHindi, "स्टाफ सेटअप खोलें", "Open Staff Setup") else null,
                        onAction = if (profilesCount == 0) onGoToSetupClick else null
                    )
                }
            } else {
                items(records, key = { it.id }) { rec ->
                    StaffMonthlySalaryCard(
                        record = rec,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        entityLookup = entityLookup,
                        onAdjust = { onAdjustRecord(rec) },
                        onMarkPaid = { onMarkPaidRecord(rec) },
                        onPrintA4 = { onPrintSlip(rec, SalarySlipPageSize.A4) },
                        onPrintA5 = { onPrintSlip(rec, SalarySlipPageSize.A5) }
                    )
                }
            }
        }

        if (canEdit || records.isNotEmpty()) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (canEdit) {
                                GlassButton(
                                    text = p10Label(
                                        isHindi,
                                        "उपस्थिति से वेतन गणना करें",
                                        "Pull Attendance & Compute"
                                    ),
                                    onClick = onPullAndCompute,
                                    leadingIcon = Icons.Filled.Sync,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("salary_compute_sheet_button")
                                )
                            }
                            if (records.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    GlassButton(
                                        text = p10Label(isHindi, "माह सारांश PDF", "Month PDF"),
                                        onClick = onPrintMonthSummary,
                                        leadingIcon = Icons.Filled.PictureAsPdf,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("salary_month_pdf_button")
                                    )
                                    GlassButton(
                                        text = "CSV",
                                        onClick = onExportCsv,
                                        leadingIcon = Icons.Filled.Share,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("salary_export_csv_button")
                                    )
                                }
                                if (canExportBankPayout) {
                                    GlassButton(
                                        text = p10Label(isHindi, "बैंक NEFT CSV (A/C नहीं)", "NEFT CSV (No A/C)"),
                                        onClick = onExportBankPayoutCsv,
                                        leadingIcon = Icons.Filled.Share,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("salary_bank_payout_csv_button")
                                    )
                                }
                            }
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (canEdit) {
                                GlassButton(
                                    text = p10Label(
                                        isHindi,
                                        "उपस्थिति से वेतन गणना करें",
                                        "Pull Attendance & Compute"
                                    ),
                                    onClick = onPullAndCompute,
                                    leadingIcon = Icons.Filled.Sync,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier.testTag("salary_compute_sheet_button")
                                )
                            }
                            if (records.isNotEmpty()) {
                                GlassButton(
                                    text = p10Label(isHindi, "माह सारांश PDF", "Month PDF"),
                                    onClick = onPrintMonthSummary,
                                    leadingIcon = Icons.Filled.PictureAsPdf,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.testTag("salary_month_pdf_button")
                                )
                                GlassButton(
                                    text = "CSV",
                                    onClick = onExportCsv,
                                    leadingIcon = Icons.Filled.Share,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.testTag("salary_export_csv_button")
                                )
                                if (canExportBankPayout) {
                                    GlassButton(
                                        text = p10Label(isHindi, "बैंक NEFT CSV (A/C नहीं)", "NEFT CSV (No A/C)"),
                                        onClick = onExportBankPayoutCsv,
                                        leadingIcon = Icons.Filled.Share,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier.testTag("salary_bank_payout_csv_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffMonthlySalaryCard(
    record: SalaryMonthlyRecord,
    isHindi: Boolean,
    canEdit: Boolean,
    entityLookup: EntityLookup,
    onAdjust: () -> Unit,
    onMarkPaid: () -> Unit,
    onPrintA4: () -> Unit,
    onPrintA5: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val isPaid = record.status == SalaryPaymentStatus.PAID
    val resolvedStaff = entityLookup.resolveStaff(
        staffId = record.staffId,
        staffUid = record.staffUid,
        storedName = record.staffName
    )

    GlassCard(
        intensity = GlassIntensity.Regular,
        borderOverride = if (isPaid) BorderStroke(1.dp, colors.positiveAmount.copy(alpha = 0.55f)) else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AdaptiveTitleText(
                    text = resolvedStaff.displayNameWithStatus,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "${record.designation} • मूल ${com.example.ui.design.formatIndianRupees(record.basicSalaryRs)} + भत्ते ${com.example.ui.design.formatIndianRupees(record.totalAllowancesRs)}",
                        "${record.designation} • Basic ${com.example.ui.design.formatIndianRupees(record.basicSalaryRs)} + Allowances ${com.example.ui.design.formatIndianRupees(record.totalAllowancesRs)}"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Surface(
                color = if (isPaid) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                shape = RoundedCornerShape(radii.sm)
            ) {
                Text(
                    text = if (isPaid) p10Label(isHindi, "भुगतान पूर्ण", "PAID")
                    else p10Label(isHindi, "बकाया", "PENDING"),
                    color = if (isPaid) colors.positiveAmount else colors.warningMoneyDue,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 5.dp)
                )
            }
        }

        GlassSurface(
            intensity = GlassIntensity.Subtle,
            shape = RoundedCornerShape(radii.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "उपस्थिति: उपस्थित ${record.presentDays} • अनुपस्थित ${record.absentDays} • छुट्टी ${record.onLeaveDays} (मुफ्त ${record.freeLeavesApplied}) • हाफ-डे ${record.halfDays} • देरी ${record.lateDays} • कटौती योग्य दिन: ${record.unpaidAbsenceDays}",
                    "Attendance: P ${record.presentDays} • A ${record.absentDays} • Leave ${record.onLeaveDays} (Free ${record.freeLeavesApplied}) • Half ${record.halfDays} • Late ${record.lateDays} • Unpaid Days: ${record.unpaidAbsenceDays}"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(spacing.sm)
            )
        }

        Text(
            text = p10Label(
                isHindi,
                "कुल: ${com.example.ui.design.formatIndianRupees(record.grossEarningsRs)}  |  उपस्थिति कटौती: -${com.example.ui.design.formatIndianRupees(record.attendanceDeductionRs)}  |  निश्चित कटौती: -${com.example.ui.design.formatIndianRupees(record.totalFixedDeductionsRs)}  |  अग्रिम: -${com.example.ui.design.formatIndianRupees(record.advanceDeductionRs)}",
                "Gross: ${com.example.ui.design.formatIndianRupees(record.grossEarningsRs)}  |  Att. Ded: -${com.example.ui.design.formatIndianRupees(record.attendanceDeductionRs)}  |  Fixed Ded: -${com.example.ui.design.formatIndianRupees(record.totalFixedDeductionsRs)}  |  Advance Ded: -${com.example.ui.design.formatIndianRupees(record.advanceDeductionRs)}"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )

        if (record.manualAdjustmentRs != 0) {
            val signedAmt = com.example.ui.design.formatIndianRupees(record.manualAdjustmentRs, showPlusSign = true)
            Text(
                text = p10Label(
                    isHindi,
                    "हस्त समायोजन: $signedAmt • कारण: ${record.adjustmentRemark}",
                    "Manual Adjustment: $signedAmt • Remark: ${record.adjustmentRemark}"
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryAccent
            )
        }

        if (record.lastLockOverrideReason.isNotBlank()) {
            Text(
                text = p10Label(
                    isHindi,
                    "लॉक के बाद संशोधन कारण: ${record.lastLockOverrideReason}",
                    "Post-lock change reason: ${record.lastLockOverrideReason}"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "शुद्ध देय वेतन: ${com.example.ui.design.formatIndianRupees(record.netPayableRs)}",
                            "Net Salary: ${com.example.ui.design.formatIndianRupees(record.netPayableRs)}"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent,
                        modifier = Modifier.testTag("salary_net_value_${record.staffId}")
                    )
                    if (isPaid) {
                        Text(
                            text = "${com.example.ui.design.formatIstDateLocalized(record.paidDateIso, isHindi)} • ${record.paymentMode.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.positiveAmount
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "शुद्ध देय वेतन: ${com.example.ui.design.formatIndianRupees(record.netPayableRs)}",
                            "Net Salary: ${com.example.ui.design.formatIndianRupees(record.netPayableRs)}"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent,
                        modifier = Modifier.testTag("salary_net_value_${record.staffId}")
                    )
                    if (isPaid) {
                        Text(
                            text = "${com.example.ui.design.formatIstDateLocalized(record.paidDateIso, isHindi)} • ${record.paymentMode.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.positiveAmount
                        )
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (canEdit) {
                GlassButton(
                    text = p10Label(isHindi, "संशोधन", "Adjust"),
                    onClick = onAdjust,
                    leadingIcon = Icons.Filled.Edit,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("salary_adjust_${record.staffId}")
                )
                GlassButton(
                    text = if (isPaid) p10Label(isHindi, "भुगतान बदलें", "Update Pay")
                    else p10Label(isHindi, "भुगतान करें", "Mark Paid"),
                    onClick = onMarkPaid,
                    leadingIcon = AppIcons.Salary,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("salary_pay_${record.staffId}")
                )
            }
            GlassButton(
                text = "A4 Slip",
                onClick = onPrintA4,
                leadingIcon = Icons.Filled.PictureAsPdf,
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier.testTag("salary_slip_a4_${record.staffId}")
            )
            GlassButton(
                text = "A5 Slip",
                onClick = onPrintA5,
                leadingIcon = Icons.Filled.PictureAsPdf,
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier.testTag("salary_slip_a5_${record.staffId}")
            )
        }
    }
}

private fun stepYearMonth(yearMonth: String, deltaMonths: Int): String {
    val parts = yearMonth.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val totalMonths = y * 12 + (m - 1) + deltaMonths
    val newY = totalMonths / 12
    val newM = (totalMonths % 12) + 1
    return String.format(Locale.US, "%04d-%02d", newY, newM)
}
