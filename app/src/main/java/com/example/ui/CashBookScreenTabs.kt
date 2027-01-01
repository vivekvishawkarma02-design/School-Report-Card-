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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookMonthSummary
import com.example.domain.CashBookReconciliationReport
import com.example.domain.LeaveSubDateUtils
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.design.staggerEnterOnce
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
import com.example.domain.i18n.suiteUiFmt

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
    onViewPhoto: (String) -> Unit,
    reconciliationReport: CashBookReconciliationReport? = null,
    canPrintVoucher: Boolean = false,
    onPrintVoucher: (CashBookEntryRecord) -> Unit = {}
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding(
        extraOverlayHeight = if (canEdit) 80.dp else 0.dp
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            contentPadding = PaddingValues(
                start = spacing.md,
                end = spacing.md,
                top = spacing.sm,
                bottom = scrollBottomPadding
            )
        ) {
            // Date Switcher
            item {
                InfoCard {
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
                                contentDescription = p10Label(isHindi, "पिछला दिन", "Previous day"),
                                tint = colors.primaryAccent
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = formatIstDateDdMmmYyyy(selectedDateIso),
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
                                contentDescription = p10Label(isHindi, "अगला दिन", "Next day"),
                                tint = colors.primaryAccent
                            )
                        }
                    }
                }
            }

            // Key Number Summary Card (preserves exact CashBookEngine values)
            item {
                val animClosing = rememberAnimatedCountUp(daySummary.closingBalance, key = selectedDateIso to daySummary.closingBalance)
                val animMoneyIn = rememberAnimatedCountUp(daySummary.totalMoneyIn, key = selectedDateIso to daySummary.totalMoneyIn)
                val animMoneyOut = rememberAnimatedCountUp(daySummary.totalMoneyOut, key = selectedDateIso to daySummary.totalMoneyOut)
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "दिन का बैलेंस", "Closing Balance"),
                    keyValue = formatIndianRupees(animClosing),
                    keyLabel = suiteUiFmt(isHindi, "शुरुआती: {0} • नकद शेष: {1}", "Opening: {0} • Expected Cash: {1}", formatIndianRupees(daySummary.openingBalance), formatIndianRupees(daySummary.expectedClosingCash)),
                    leadingIcon = AppIcons.CashBook,
                    isWarning = daySummary.closingBalance < 0,
                    keyValueTestTag = "cashbook_closing_balance_value",
                    details = buildList {
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल आवक", "Money In"),
                                value = formatIndianRupees(animMoneyIn),
                                accentColor = colors.positiveAmount,
                                testTag = "cashbook_money_in_value"
                            )
                        )
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल खर्च", "Money Out"),
                                value = formatIndianRupees(animMoneyOut),
                                accentColor = colors.negativeAmount,
                                testTag = "cashbook_money_out_value"
                            )
                        )
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "फीस + अन्य", "Fees + Other"),
                                value = suiteUiFmt(isHindi, "फीस {0} + अन्य {1}", "Fees {0} + Other {1}", formatIndianRupees(daySummary.feeIncomeTotal), formatIndianRupees(daySummary.otherIncomeTotal))
                            )
                        )
                        if (daySummary.lateFineInFeeIncome > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "विलंब शुल्क (फीस में)", "Late Fine (in Fees)"),
                                    value = formatIndianRupees(daySummary.lateFineInFeeIncome)
                                )
                            )
                        }
                        if (daySummary.oneTimeInFeeIncome > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "एकमुश्त शुल्क", "One-Time Fees"),
                                    value = formatIndianRupees(daySummary.oneTimeInFeeIncome)
                                )
                            )
                        }
                        if (daySummary.refundableCautionLiability > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "वापसी धरोहर दायित्व", "Caution Liability"),
                                    value = formatIndianRupees(daySummary.refundableCautionLiability)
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

            // D4-A Read-only Reconciliation Check Card ("हिसाब की जाँच")
            if (reconciliationReport != null) {
                item {
                    CashBookReconciliationCard(
                        report = reconciliationReport,
                        isHindi = isHindi
                    )
                }
            }

            // Section 1: Auto Fee Receipts
            item {
                AdaptiveTitleText(
                    text = suiteUiFmt(isHindi, "फीस रसीदों से आय (ऑटो) — {0}", "Fee Receipts Income (Auto) — {0}", daySummary.feeIncomeReceipts.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.positiveAmount
                )
            }

            if (daySummary.feeIncomeReceipts.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई फीस रसीद नहीं", "No Fee Receipts"),
                        message = p10Label(isHindi, "इस तिथि को कोई सक्रिय फीस रसीद दर्ज नहीं है।", "No active fee receipts on this date."),
                        icon = AppIcons.CashBook
                    )
                }
            } else {
                itemsIndexed(daySummary.feeIncomeReceipts, key = { _, it -> "fee_${it.id}" }) { idx, rcp ->
                    InfoCard(modifier = Modifier.staggerEnterOnce(index = idx)) {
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
                                        Icons.Default.ArrowDownward,
                                        contentDescription = p10Label(isHindi, "आवक", "Money In"),
                                        tint = colors.positiveAmount,
                                        modifier = Modifier.size(16.dp)
                                    )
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
                                    text = "${rcp.receiptNumber} • ${localizePaymentMode(rcp.paymentMode, isHindi)} • ${p10Label(isHindi, "फीस से ऑटो", "Auto from Fees")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.sm))
                            Text(
                                text = formatIndianRupees(rcp.amountPaid, showPlusSign = true),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.positiveAmount,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Section 2: Manual Other Income
            if (daySummary.activeOtherIncomes.isNotEmpty()) {
                item {
                    AdaptiveTitleText(
                        text = suiteUiFmt(isHindi, "अन्य आय — {0}", "Other Income — {0}", daySummary.activeOtherIncomes.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.positiveAmount
                    )
                }
                itemsIndexed(daySummary.activeOtherIncomes, key = { _, it -> it.id }) { idx, entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        modifier = Modifier.staggerEnterOnce(index = idx),
                        onEdit = { onEditEntry(entry) },
                        onCancel = { onCancelEntry(entry) },
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }

            // Section 3: Daily Expenses
            item {
                AdaptiveTitleText(
                    text = suiteUiFmt(isHindi, "दैनिक खर्च — {0}", "Daily Expenses — {0}", daySummary.activeExpenses.size),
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
                itemsIndexed(daySummary.activeExpenses, key = { _, it -> it.id }) { idx, entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        modifier = Modifier.staggerEnterOnce(index = idx),
                        onEdit = { onEditEntry(entry) },
                        onCancel = { onCancelEntry(entry) },
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) },
                        canPrintVoucher = canPrintVoucher,
                        onPrintVoucher = { onPrintVoucher(entry) }
                    )
                }
            }

            // Section 4: Cancelled Entries
            if (daySummary.cancelledEntries.isNotEmpty()) {
                item {
                    AdaptiveTitleText(
                        text = suiteUiFmt(isHindi, "रद्द की गई एंट्री ({0})", "Cancelled Entries ({0})", daySummary.cancelledEntries.size),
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
            val floatingClearance = com.example.ui.designsystem.LocalFloatingBottomBarClearance.current
            val inEdgeToEdge = com.example.ui.designsystem.LocalInEdgeToEdgeShell.current
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (floatingClearance == 0.dp && inEdgeToEdge) {
                                    Modifier.navigationBarsPadding()
                                } else {
                                    Modifier
                                }
                            )
                            .imePadding()
                            .padding(
                                start = spacing.md,
                                end = spacing.md,
                                top = spacing.xs,
                                bottom = if (floatingClearance > 0.dp) floatingClearance + spacing.xs else spacing.sm
                            )
                            .heightIn(max = 72.dp)
                            .testTag("cashbook_compact_bottom_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassSurface(
                            shape = RoundedCornerShape(DesignTokens.Radius.chip),
                            intensity = GlassIntensity.Regular,
                            modifier = Modifier.testTag("cashbook_bottom_balance_chip")
                        ) {
                            Text(
                                text = formatIndianRupees(daySummary.closingBalance),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (daySummary.closingBalance < 0) {
                                    colors.negativeAmount
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                            )
                        }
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
                            leadingIcon = Icons.Default.CurrencyRupee,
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
            InfoCard {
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
                            contentDescription = p10Label(isHindi, "पिछला माह", "Previous month"),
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
                            contentDescription = p10Label(isHindi, "अगला माह", "Next month"),
                            tint = colors.primaryAccent
                        )
                    }
                }
            }
        }

        item {
            val animMonthNet = rememberAnimatedCountUp(monthSummary.netMonthBalance, key = selectedYearMonth to monthSummary.netMonthBalance)
            KeyNumberSummaryCard(
                title = p10Label(isHindi, "शुद्ध मासिक शेष", "Net Month Balance"),
                keyValue = formatIndianRupees(animMonthNet),
                keyLabel = "${monthSummary.activeReceiptsCount} ${p10Label(isHindi, "फीस रसीदें", "fee receipts")}",
                leadingIcon = AppIcons.CashBook,
                isWarning = monthSummary.netMonthBalance < 0,
                keyValueTestTag = "cashbook_month_net_balance_value",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "मासिक आय", "Month In"),
                        value = formatIndianRupees(monthSummary.totalMoneyIn),
                        accentColor = colors.positiveAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "मासिक खर्च", "Month Out"),
                        value = formatIndianRupees(monthSummary.totalMoneyOut),
                        accentColor = colors.negativeAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "फीस + अन्य", "Fees + Other"),
                        value = suiteUiFmt(isHindi, "फीस {0} + अन्य {1}", "Fees {0} + Other {1}", formatIndianRupees(monthSummary.totalFeeIncome), formatIndianRupees(monthSummary.totalOtherIncome))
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
                text = p10Label(isHindi, "श्रेणी के अनुसार खर्च", "Category-Wise Expenses"),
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
                InfoCard {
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
                            text = "${formatIndianRupees(cat.totalAmount)} (${cat.sharePercent}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.negativeAmount,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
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
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onViewPhoto: () -> Unit,
    canPrintVoucher: Boolean = false,
    onPrintVoucher: () -> Unit = {}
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
    InfoCard(
        modifier = modifier.testTag("cashbook_entry_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Icon(
                        imageVector = if (entry.isExpense) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        contentDescription = if (entry.isExpense) {
                            p10Label(isHindi, "खर्च", "Expense")
                        } else {
                            p10Label(isHindi, "आवक", "Income")
                        },
                        tint = if (entry.isCancelled) colors.textSecondary else accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = localizeCashBookCategory(entry.category, isHindi),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (entry.isCancelled) colors.textSecondary else colors.textPrimary,
                        textDecoration = if (entry.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusChip(
                        label = localizePaymentMode(entry.paymentMode, isHindi),
                        tone = if (entry.isCancelled) StatusTone.ERROR else StatusTone.NEUTRAL,
                        isHindi = isHindi
                    )
                    Text(
                        text = creatorLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = formatIndianRupees(
                    amount = if (entry.isExpense) -entry.amount else entry.amount,
                    showPlusSign = !entry.isExpense
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (entry.isCancelled) colors.textSecondary else accent,
                textDecoration = if (entry.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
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

        if (entry.billPhotoBase64.isNotBlank() || (canEdit && !entry.isCancelled) || (canPrintVoucher && entry.isExpense && !entry.isCancelled)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                if (canPrintVoucher && entry.isExpense && !entry.isCancelled) {
                    GlassButton(
                        text = p10Label(isHindi, "वाउचर PDF", "Voucher PDF"),
                        onClick = onPrintVoucher,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.PictureAsPdf,
                        modifier = Modifier.testTag("cashbook_voucher_pdf_${entry.id}")
                    )
                }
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


