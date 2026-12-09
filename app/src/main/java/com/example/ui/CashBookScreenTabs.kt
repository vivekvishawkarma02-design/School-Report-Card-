package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookMonthSummary
import com.example.domain.CashBookSettingsConfig
import com.example.domain.LeaveSubDateUtils
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CashBookTodayTab(
    selectedDateIso: String,
    onShiftDate: (Int) -> Unit,
    onResetToday: () -> Unit,
    daySummary: CashBookDaySummary,
    deletedUserUids: Set<String>,
    isHindi: Boolean,
    canEdit: Boolean,
    onAddExpense: () -> Unit,
    onAddOtherIncome: () -> Unit,
    onEditEntry: (CashBookEntryRecord) -> Unit,
    onCancelEntry: (CashBookEntryRecord) -> Unit,
    onViewPhoto: (String) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            contentPadding = PaddingValues(
                start = spacing.md,
                end = spacing.md,
                top = spacing.sm,
                bottom = spacing.xl
            )
        ) {
            // Date Switcher
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onShiftDate(-1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cashbook_prev_day_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous day",
                                tint = colors.primaryAccent
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = LeaveSubDateUtils.formatDisplayDate(selectedDateIso),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selectedDateIso != LeaveSubDateUtils.todayIso()) {
                                Text(
                                    text = p10Label(isHindi, "आज पर जाएँ", "Tap for Today"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable(onClick = onResetToday)
                                        .padding(vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { onShiftDate(1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cashbook_next_day_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next day",
                                tint = colors.primaryAccent
                            )
                        }
                    }
                }
            }

            // Key Number Summary Card (preserves exact CashBookEngine values)
            item {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "दिन का बैलेंस (Closing Balance)", "Closing Balance (Opening + In - Out)"),
                    keyValue = "₹${daySummary.closingBalance}",
                    keyLabel = p10Label(
                        isHindi,
                        "शुरुआती: ₹${daySummary.openingBalance} • नकद शेष: ₹${daySummary.expectedClosingCash}",
                        "Opening: ₹${daySummary.openingBalance} • Expected Cash: ₹${daySummary.expectedClosingCash}"
                    ),
                    leadingIcon = AppIcons.CashBook,
                    isWarning = daySummary.closingBalance < 0,
                    keyValueTestTag = "cashbook_closing_balance_value",
                    details = buildList {
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल आवक (In)", "Money In"),
                                value = "₹${daySummary.totalMoneyIn}",
                                accentColor = colors.positiveAmount,
                                testTag = "cashbook_money_in_value"
                            )
                        )
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल खर्च (Out)", "Money Out"),
                                value = "₹${daySummary.totalMoneyOut}",
                                accentColor = colors.negativeAmount,
                                testTag = "cashbook_money_out_value"
                            )
                        )
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "फीस + अन्य", "Fees + Other"),
                                value = p10Label(
                                    isHindi,
                                    "फीस ₹${daySummary.feeIncomeTotal} + अन्य ₹${daySummary.otherIncomeTotal}",
                                    "Fees ₹${daySummary.feeIncomeTotal} + Other ₹${daySummary.otherIncomeTotal}"
                                )
                            )
                        )
                        if (daySummary.lateFineInFeeIncome > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "विलंब शुल्क (फीस में)", "Late Fine (in Fees)"),
                                    value = "₹${daySummary.lateFineInFeeIncome}"
                                )
                            )
                        }
                        if (daySummary.oneTimeInFeeIncome > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "एकमुश्त शुल्क", "One-Time Fees"),
                                    value = "₹${daySummary.oneTimeInFeeIncome}"
                                )
                            )
                        }
                        if (daySummary.refundableCautionLiability > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "वापसी धरोहर दायित्व", "Caution Liability"),
                                    value = "₹${daySummary.refundableCautionLiability}"
                                )
                            )
                        }
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "खर्च एंट्री", "Expenses"),
                                value = "${daySummary.activeExpenses.size} ${p10Label(isHindi, "एंट्री", "entries")}"
                            )
                        )
                    }
                )
            }

            // Section 1: Auto Fee Receipts
            item {
                AdaptiveTitleText(
                    text = p10Label(
                        isHindi,
                        "फीस रसीदों से आय (ऑटो) — ${daySummary.feeIncomeReceipts.size}",
                        "Fee Receipts Income (Auto from Phase 9) — ${daySummary.feeIncomeReceipts.size}"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.positiveAmount
                )
            }

            if (daySummary.feeIncomeReceipts.isEmpty()) {
                item {
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        Text(
                            text = p10Label(isHindi, "इस तिथि को कोई फीस रसीद नहीं।", "No active fee receipts on this date."),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            } else {
                items(daySummary.feeIncomeReceipts, key = { "fee_${it.id}" }) { rcp ->
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    Icon(
                                        Icons.Default.ReceiptLong,
                                        contentDescription = null,
                                        tint = colors.positiveAmount,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${rcp.studentName} (${rcp.className}-${rcp.section})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${rcp.receiptNumber} • ${rcp.paymentMode.label} • ${p10Label(isHindi, "फीस से ऑटो", "Auto from Fees")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.sm))
                            Text(
                                text = "+₹${rcp.amountPaid}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.positiveAmount,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Section 2: Manual Other Income
            if (daySummary.activeOtherIncomes.isNotEmpty()) {
                item {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "अन्य आय (Manual) — ${daySummary.activeOtherIncomes.size}", "Other Income — ${daySummary.activeOtherIncomes.size}"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.positiveAmount
                    )
                }
                items(daySummary.activeOtherIncomes, key = { it.id }) { entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        onEdit = { onEditEntry(entry) },
                        onCancel = { onCancelEntry(entry) },
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }

            // Section 3: Daily Expenses
            item {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "दैनिक खर्च (Expenses) — ${daySummary.activeExpenses.size}", "Daily Expenses — ${daySummary.activeExpenses.size}"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.negativeAmount
                )
            }
            if (daySummary.activeExpenses.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई खर्च नहीं", "No Expenses"),
                        message = p10Label(isHindi, "इस तिथि को कोई खर्च दर्ज नहीं है।", "No expenses recorded on this date."),
                        icon = AppIcons.CashBook
                    )
                }
            } else {
                items(daySummary.activeExpenses, key = { it.id }) { entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        onEdit = { onEditEntry(entry) },
                        onCancel = { onCancelEntry(entry) },
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }

            // Section 4: Cancelled Entries
            if (daySummary.cancelledEntries.isNotEmpty()) {
                item {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "रद्द की गई एंट्री (${daySummary.cancelledEntries.size})", "Cancelled Entries (${daySummary.cancelledEntries.size})"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary
                    )
                }
                items(daySummary.cancelledEntries, key = { it.id }) { entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = false,
                        onEdit = {},
                        onCancel = {},
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }
        }

        if (canEdit) {
            StickyGlassActionBar(
                summaryText = p10Label(isHindi, "दिन का बैलेंस", "Closing Balance"),
                summaryValue = "₹${daySummary.closingBalance}",
                applyNavigationBarInsets = false
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (isTight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "खर्च जोड़ें", "Add Expense"),
                                onClick = onAddExpense,
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cashbook_add_expense_button")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "अन्य आय", "Other Income"),
                                onClick = onAddOtherIncome,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.AttachMoney,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cashbook_add_income_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "खर्च जोड़ें", "Add Expense"),
                                onClick = onAddExpense,
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cashbook_add_expense_button")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "अन्य आय", "Other Income"),
                                onClick = onAddOtherIncome,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.AttachMoney,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cashbook_add_income_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CashBookMonthTab(
    selectedYearMonth: String,
    onShiftMonth: (Int) -> Unit,
    monthSummary: CashBookMonthSummary,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.sm, bottom = spacing.xl)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onShiftMonth(-1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                            tint = colors.primaryAccent
                        )
                    }
                    Text(
                        text = selectedYearMonth,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    IconButton(
                        onClick = { onShiftMonth(1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next month",
                            tint = colors.primaryAccent
                        )
                    }
                }
            }
        }

        item {
            KeyNumberSummaryCard(
                title = p10Label(isHindi, "शुद्ध मासिक शेष (Net)", "Net Month Balance"),
                keyValue = "₹${monthSummary.netMonthBalance}",
                keyLabel = "${monthSummary.activeReceiptsCount} ${p10Label(isHindi, "फीस रसीदें", "fee receipts")}",
                leadingIcon = AppIcons.CashBook,
                isWarning = monthSummary.netMonthBalance < 0,
                keyValueTestTag = "cashbook_month_net_balance_value",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "मासिक आय", "Month In"),
                        value = "₹${monthSummary.totalMoneyIn}",
                        accentColor = colors.positiveAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "मासिक खर्च", "Month Out"),
                        value = "₹${monthSummary.totalMoneyOut}",
                        accentColor = colors.negativeAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "फीस + अन्य", "Fees + Other"),
                        value = "Fees ₹${monthSummary.totalFeeIncome} + Other ₹${monthSummary.totalOtherIncome}"
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "खर्च संख्या", "Expenses"),
                        value = "${monthSummary.categoryTotals.sumOf { it.entryCount }} ${p10Label(isHindi, "खर्च", "expenses")}"
                    )
                )
            )
        }

        item {
            AdaptiveTitleText(
                text = p10Label(isHindi, "श्रेणी के अनुसार खर्च (Category Totals)", "Category-Wise Expenses"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (monthSummary.categoryTotals.isEmpty()) {
            item {
                EmptyState(
                    title = p10Label(isHindi, "कोई खर्च नहीं", "No Monthly Expenses"),
                    message = p10Label(isHindi, "इस महीने कोई खर्च नहीं है।", "No expenses recorded in this month."),
                    icon = AppIcons.CashBook
                )
            }
        } else {
            items(monthSummary.categoryTotals, key = { it.category }) { cat ->
                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cat.category,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = "₹${cat.totalAmount} (${cat.sharePercent}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.negativeAmount,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (cat.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = colors.negativeAmount,
                        trackColor = colors.glassTintSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(radii.pill))
                    )
                    Text(
                        text = "${cat.entryCount} ${p10Label(isHindi, "एंट्री", "entries")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CashBookEntryCard(
    entry: CashBookEntryRecord,
    deletedUserUids: Set<String> = emptySet(),
    isHindi: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onViewPhoto: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val accent = if (entry.isExpense) colors.negativeAmount else colors.positiveAmount
    val creatorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = entry.createdByUid,
        storedName = entry.createdByName,
        deletedUserUids = deletedUserUids
    )
    val editorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = entry.updatedByUid,
        storedName = entry.updatedByName,
        deletedUserUids = deletedUserUids
    )
    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("cashbook_entry_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.category,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (entry.isCancelled) colors.textSecondary else colors.textPrimary,
                    textDecoration = if (entry.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${entry.paymentMode.label} • $creatorLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = "${if (entry.isExpense) "-" else "+"}₹${entry.amount}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (entry.isCancelled) colors.textSecondary else accent,
                textDecoration = if (entry.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                softWrap = false
            )
        }

        if (entry.note.isNotBlank()) {
            Text(
                text = entry.note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )
        }

        if (entry.approvedByAdminName.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${p10Label(isHindi, "स्वामी स्वीकृति", "Approved by Owner")}: ${entry.approvedByAdminName}" +
                        if (entry.approvalNote.isNotBlank()) " (${entry.approvalNote})" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryAccent
                )
            }
        }

        if (entry.lastEditReason.isNotBlank() && !entry.isCancelled) {
            Text(
                text = "${p10Label(isHindi, "संपादन कारण", "Edited")}: ${entry.lastEditReason} ($editorLabel)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        if (entry.isCancelled) {
            Text(
                text = "${p10Label(isHindi, "रद्द कारण", "Cancelled")}: ${entry.cancelReason} (${entry.cancelledByName})",
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount
            )
        }

        if (entry.billPhotoBase64.isNotBlank() || (canEdit && !entry.isCancelled)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                if (entry.billPhotoBase64.isNotBlank()) {
                    GlassButton(
                        text = p10Label(isHindi, "बिल फोटो", "Bill Photo"),
                        onClick = onViewPhoto,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Image
                    )
                }
                if (canEdit && !entry.isCancelled) {
                    GlassButton(
                        text = p10Label(isHindi, "बदलें", "Edit"),
                        onClick = onEdit,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Edit
                    )
                    GlassButton(
                        text = p10Label(isHindi, "रद्द करें", "Cancel"),
                        onClick = onCancel,
                        variant = GlassButtonVariant.Secondary,
                        isDestructive = true,
                        leadingIcon = Icons.Default.Cancel
                    )
                }
            }
        }
    }
}

@Composable
internal fun DayClosingTabContent(
    selectedDateIso: String,
    onShiftDate: (Int) -> Unit,
    daySummary: CashBookDaySummary,
    isHindi: Boolean,
    canEdit: Boolean,
    onSaveClosing: (Int, Int, String, (Boolean, String?) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var openingText by remember(selectedDateIso, daySummary.openingBalance) {
        mutableStateOf(daySummary.openingBalance.toString())
    }
    var countedText by remember(selectedDateIso, daySummary.savedClosing, daySummary.expectedClosingCash) {
        mutableStateOf((daySummary.savedClosing?.countedCash ?: daySummary.expectedClosingCash).toString())
    }
    var noteText by remember(selectedDateIso, daySummary.savedClosing) {
        mutableStateOf(daySummary.savedClosing?.note.orEmpty())
    }
    var saveErr by remember { mutableStateOf<String?>(null) }

    val openingVal = openingText.toIntOrNull() ?: daySummary.openingBalance
    val expectedClosing = openingVal + daySummary.totalCashIn - daySummary.totalCashOut
    val countedVal = countedText.toIntOrNull() ?: 0
    val difference = CashBookEngine.computeDayClosingDifference(expectedClosing, countedVal)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            GlassCard(intensity = GlassIntensity.Regular) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { onShiftDate(-1) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous day",
                            tint = colors.primaryAccent
                        )
                    }
                    Text(
                        text = "${p10Label(isHindi, "दिन बंद", "Day Closing")} • ${LeaveSubDateUtils.formatDisplayDate(selectedDateIso)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onShiftDate(1) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next day",
                            tint = colors.primaryAccent
                        )
                    }
                }
            }

            KeyNumberSummaryCard(
                title = p10Label(isHindi, "अनुमानित अंतिम नकद", "Expected Closing Cash"),
                keyValue = "₹$expectedClosing",
                leadingIcon = AppIcons.CashBook,
                isWarning = expectedClosing < 0,
                keyValueTestTag = "cashbook_expected_closing_value",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "+ नकद आय", "+ Cash Money In"),
                        value = "₹${daySummary.totalCashIn}",
                        accentColor = colors.positiveAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "- नकद खर्च", "- Cash Money Out"),
                        value = "₹${daySummary.totalCashOut}",
                        accentColor = colors.negativeAmount
                    )
                )
            )

            GlassCard(intensity = GlassIntensity.Regular) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "नकद हिसाब (Cash Drawer)", "Cash Drawer Calculation"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                GlassTextField(
                    value = openingText,
                    onValueChange = { openingText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = p10Label(isHindi, "शुरुआती नकद बैलेंस (Opening Cash ₹)", "Opening Cash Balance (₹)"),
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("cashbook_opening_balance_input")
                )

                ClosingLineRow(
                    p10Label(isHindi, "+ आज नकद आय (फीस + अन्य)", "+ Cash Money In (Fees + Other)"),
                    "₹${daySummary.totalCashIn}",
                    colors.positiveAmount
                )
                ClosingLineRow(
                    p10Label(isHindi, "- आज नकद खर्च", "- Cash Money Out (Expenses)"),
                    "₹${daySummary.totalCashOut}",
                    colors.negativeAmount
                )
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                ClosingLineRow(
                    p10Label(isHindi, "= अनुमानित अंतिम नकद (Expected Closing)", "= Expected Closing Cash"),
                    "₹$expectedClosing",
                    colors.primaryAccent,
                    bold = true
                )

                if (daySummary.nonCashInTotal > 0 || daySummary.nonCashOutTotal > 0) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "नॉन-कैश (UPI/बैंक/चेक): आवक ₹${daySummary.nonCashInTotal} • खर्च ₹${daySummary.nonCashOutTotal}",
                            "Non-cash (UPI/Bank/Cheque): In ₹${daySummary.nonCashInTotal} • Out ₹${daySummary.nonCashOutTotal}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                GlassTextField(
                    value = countedText,
                    onValueChange = { countedText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = p10Label(isHindi, "गिने हुए नकद रुपये (Actual Cash Counted ₹)", "Actual Cash Counted (₹)"),
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("cashbook_counted_cash_input")
                )

                val diffBg = when {
                    difference == 0 -> colors.positiveAmountContainer
                    difference > 0 -> colors.warningMoneyDueContainer
                    else -> colors.negativeAmountContainer
                }
                val diffFg = when {
                    difference == 0 -> colors.positiveAmount
                    difference > 0 -> colors.warningMoneyDue
                    else -> colors.negativeAmount
                }
                Surface(
                    color = diffBg,
                    shape = RoundedCornerShape(radii.md),
                    border = BorderStroke(1.dp, diffFg.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(isHindi, "अंतर (Counted - Expected)", "Difference (Counted - Expected)"),
                            fontWeight = FontWeight.Bold,
                            color = diffFg,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = when {
                                difference == 0 -> p10Label(isHindi, "₹0 (मिलान सही)", "₹0 (Matched)")
                                difference > 0 -> "+₹$difference (${p10Label(isHindi, "अधिक", "Excess")})"
                                else -> "-₹${-difference} (${p10Label(isHindi, "कम", "Short")})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = diffFg
                        )
                    }
                }

                GlassTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = p10Label(isHindi, "टिप्पणी (यदि कोई अंतर है तो लिखें)", "Closing Note (explain any difference)"),
                    enabled = canEdit,
                    singleLine = false,
                    maxLines = 3
                )

                if (daySummary.savedClosing != null) {
                    Text(
                        text = "${p10Label(isHindi, "अंतिम सेव", "Last closed by")}: ${daySummary.savedClosing.closedByName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                if (saveErr != null) {
                    Text(
                        text = saveErr!!,
                        color = colors.negativeAmount,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.lg))
        }

        if (canEdit) {
            StickyGlassActionBar(
                summaryText = p10Label(isHindi, "अनुमानित अंतिम नकद", "Expected Cash"),
                summaryValue = "₹$expectedClosing",
                applyNavigationBarInsets = false
            ) {
                GlassButton(
                    text = p10Label(isHindi, "दिन बंद सेव करें", "Save Day Closing"),
                    onClick = {
                        onSaveClosing(openingVal, countedVal, noteText) { ok, err ->
                            saveErr = if (ok) null else err
                        }
                    },
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashbook_save_day_closing_button")
                )
            }
        }
    }
}

@Composable
private fun ClosingLineRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(AppTheme.spacing.sm))
        Text(
            text = value,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CashBookReportsAndSettingsTab(
    isHindi: Boolean,
    canEdit: Boolean,
    isAdmin: Boolean,
    settings: CashBookSettingsConfig,
    daySummary: CashBookDaySummary,
    monthSummary: CashBookMonthSummary,
    onPrintDayBookPdf: () -> Unit,
    onPrintMonthSummaryPdf: () -> Unit,
    onPrintCategoryPdf: () -> Unit,
    onExportDayCsv: () -> Unit,
    onExportMonthCsv: () -> Unit,
    onSaveSettings: (List<String>, List<String>, Int, Int) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    var expenseCats by remember(settings.expenseCategories) { mutableStateOf(settings.expenseCategories) }
    var newCategoryText by remember { mutableStateOf("") }
    var limitText by remember(settings.expenseApprovalLimitRs) { mutableStateOf(settings.expenseApprovalLimitRs.toString()) }
    var defaultOpeningText by remember(settings.defaultOpeningBalanceRs) { mutableStateOf(settings.defaultOpeningBalanceRs.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        GlassCard(intensity = GlassIntensity.Regular) {
            AdaptiveTitleText(
                text = p10Label(isHindi, "A4 PDF रिपोर्ट (प्रिंट / सेव / शेयर)", "A4 PDF Reports (Print / Save / Share)"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            val formattedDayBookDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(daySummary.dateIso, isHindi)
            GlassButton(
                text = p10Label(isHindi, "दैनिक रोकड़ बही PDF ($formattedDayBookDate)", "Day Book A4 PDF ($formattedDayBookDate)"),
                onClick = onPrintDayBookPdf,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_daybook_button")
            )
            GlassButton(
                text = p10Label(isHindi, "मासिक सारांश PDF (${monthSummary.yearMonth})", "Month Summary A4 PDF (${monthSummary.yearMonth})"),
                onClick = onPrintMonthSummaryPdf,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_month_button")
            )
            GlassButton(
                text = p10Label(isHindi, "श्रेणी-वार खर्च PDF (${monthSummary.yearMonth})", "Category-Wise Expense A4 PDF (${monthSummary.yearMonth})"),
                onClick = onPrintCategoryPdf,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_category_button")
            )
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                GlassButton(
                    text = p10Label(isHindi, "दिन CSV", "Day CSV"),
                    onClick = onExportDayCsv,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Share,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cashbook_csv_day_button")
                )
                GlassButton(
                    text = p10Label(isHindi, "माह CSV", "Month CSV"),
                    onClick = onExportMonthCsv,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Share,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cashbook_csv_month_button")
                )
            }
        }

        CollapsibleGlassSection(
            title = p10Label(isHindi, "खर्च श्रेणियाँ व स्वीकृति सीमा", "Expense Categories & Approval Limit"),
            subtitle = p10Label(isHindi, "सीमा, शुरुआती बैलेंस व श्रेणियाँ", "Approval limit, default opening & categories"),
            leadingIcon = AppIcons.Settings,
            initiallyExpanded = true
        ) {
            GlassTextField(
                value = limitText,
                onValueChange = { limitText = it.filter(Char::isDigit) },
                label = p10Label(
                    isHindi,
                    "बड़े खर्च की स्वामी स्वीकृति सीमा (₹) — केवल Owner बदल सकते हैं",
                    "Large Expense Owner Approval Limit (₹) — Owner only"
                ),
                enabled = isAdmin,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.testTag("cashbook_approval_limit_input")
            )

            GlassTextField(
                value = defaultOpeningText,
                onValueChange = { defaultOpeningText = it.filter { c -> c.isDigit() || c == '-' } },
                label = p10Label(isHindi, "डिफ़ॉल्ट शुरुआती बैलेंस (₹)", "Default Opening Balance (₹)"),
                enabled = canEdit,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )

            Text(
                text = p10Label(isHindi, "खर्च श्रेणियाँ (हटाने के लिए X दबाएँ)", "Expense Categories"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                expenseCats.forEach { cat ->
                    val removable = canEdit && expenseCats.size > 1
                    GlassChip(
                        label = if (removable) "$cat ×" else cat,
                        selected = true,
                        enabled = removable,
                        onClick = {
                            if (removable) {
                                expenseCats = expenseCats.filterNot { it == cat }
                            }
                        }
                    )
                }
            }

            if (canEdit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = newCategoryText,
                            onValueChange = { newCategoryText = it },
                            label = p10Label(isHindi, "नई श्रेणी जोड़ें", "Add new category"),
                            singleLine = true
                        )
                    }
                    GlassButton(
                        text = p10Label(isHindi, "जोड़ें", "Add"),
                        onClick = {
                            val clean = newCategoryText.trim()
                            if (clean.isNotEmpty() && expenseCats.none { it.equals(clean, ignoreCase = true) }) {
                                expenseCats = expenseCats + clean
                                newCategoryText = ""
                            }
                        },
                        variant = GlassButtonVariant.Secondary
                    )
                }

                GlassButton(
                    text = p10Label(isHindi, "सेटिंग सेव करें", "Save Cash Book Settings"),
                    onClick = {
                        onSaveSettings(
                            expenseCats,
                            settings.otherIncomeCategories,
                            limitText.toIntOrNull() ?: settings.expenseApprovalLimitRs,
                            defaultOpeningText.toIntOrNull() ?: settings.defaultOpeningBalanceRs
                        )
                    },
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashbook_save_settings_button")
                )
            }
        }
        Spacer(modifier = Modifier.height(spacing.xl))
    }
}

internal fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
    val parts = yearMonth.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val total = (y * 12 + (m - 1)) + deltaMonths
    val ny = total / 12
    val nm = (total % 12) + 1
    return String.format(Locale.US, "%04d-%02d", ny, nm)
}
