package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookEngine
import com.example.domain.CashBookMonthSummary
import com.example.domain.CashBookSettingsConfig
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import java.util.Locale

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
    val feedbackHost = LocalAppFeedbackHost.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current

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

    val animExpected = rememberAnimatedCountUp(expectedClosing, key = selectedDateIso to expectedClosing)
    val formattedDate = formatIstDateDdMmmYyyy(selectedDateIso)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { onShiftDate(-1) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = p10Label(isHindi, "पिछला दिन", "Previous day"),
                            tint = colors.primaryAccent
                        )
                    }
                    Text(
                        text = "${p10Label(isHindi, "दिन बंद", "Day Closing")} • $formattedDate",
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
                            contentDescription = p10Label(isHindi, "अगला दिन", "Next day"),
                            tint = colors.primaryAccent
                        )
                    }
                }
            }

            KeyNumberSummaryCard(
                title = p10Label(isHindi, "अनुमानित अंतिम नकद", "Expected Closing Cash"),
                keyValue = formatIndianRupees(animExpected),
                leadingIcon = AppIcons.CashBook,
                isWarning = expectedClosing < 0,
                keyValueTestTag = "cashbook_expected_closing_value",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "+ नकद आय", "+ Cash Money In"),
                        value = formatIndianRupees(daySummary.totalCashIn),
                        accentColor = colors.positiveAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "- नकद खर्च", "- Cash Money Out"),
                        value = formatIndianRupees(daySummary.totalCashOut),
                        accentColor = colors.negativeAmount
                    )
                )
            )

            InfoCard {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "नकद हिसाब", "Cash Drawer Calculation"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FormField(
                    value = openingText,
                    onValueChange = { openingText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = p10Label(isHindi, "शुरुआती नकद बैलेंस (₹)", "Opening Cash Balance (₹)"),
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    fieldTestTag = "cashbook_opening_balance_input",
                    isHindi = isHindi
                )

                ClosingLineRow(
                    p10Label(isHindi, "+ आज नकद आय (फीस + अन्य)", "+ Cash Money In (Fees + Other)"),
                    formatIndianRupees(daySummary.totalCashIn),
                    colors.positiveAmount
                )
                ClosingLineRow(
                    p10Label(isHindi, "- आज नकद खर्च", "- Cash Money Out (Expenses)"),
                    formatIndianRupees(daySummary.totalCashOut),
                    colors.negativeAmount
                )
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                ClosingLineRow(
                    p10Label(isHindi, "= अनुमानित अंतिम नकद", "= Expected Closing Cash"),
                    formatIndianRupees(expectedClosing),
                    colors.primaryAccent,
                    bold = true
                )

                if (daySummary.nonCashInTotal > 0 || daySummary.nonCashOutTotal > 0) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "गैर-नकद (UPI/बैंक/चेक): आवक ${formatIndianRupees(daySummary.nonCashInTotal)} • खर्च ${formatIndianRupees(daySummary.nonCashOutTotal)}",
                            "Non-cash (UPI/Bank/Cheque): In ${formatIndianRupees(daySummary.nonCashInTotal)} • Out ${formatIndianRupees(daySummary.nonCashOutTotal)}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                FormField(
                    value = countedText,
                    onValueChange = { countedText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = p10Label(isHindi, "गिने हुए नकद रुपये (₹)", "Actual Cash Counted (₹)"),
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    fieldTestTag = "cashbook_counted_cash_input",
                    isHindi = isHindi
                )

                val diffTone = when {
                    difference == 0 -> StatusTone.SUCCESS
                    difference > 0 -> StatusTone.WARNING
                    else -> StatusTone.ERROR
                }
                val diffPalette = semanticColorsFor(diffTone)
                Surface(
                    color = diffPalette.container,
                    shape = RoundedCornerShape(DesignTokens.Radius.card),
                    border = BorderStroke(1.dp, diffPalette.border),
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
                            text = p10Label(isHindi, "अंतर (गिने गए - अनुमानित)", "Difference (Counted - Expected)"),
                            fontWeight = FontWeight.Bold,
                            color = diffPalette.content,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = when {
                                difference == 0 -> p10Label(isHindi, "${formatIndianRupees(0)} (मिलान सही)", "${formatIndianRupees(0)} (Matched)")
                                difference > 0 -> "${formatIndianRupees(difference, showPlusSign = true)} (${p10Label(isHindi, "अधिक", "Excess")})"
                                else -> "${formatIndianRupees(difference)} (${p10Label(isHindi, "कम", "Short")})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = diffPalette.content
                        )
                    }
                }

                FormField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = p10Label(isHindi, "टिप्पणी (यदि कोई अंतर है तो लिखें)", "Closing Note (explain any difference)"),
                    enabled = canEdit,
                    singleLine = false,
                    maxLines = 3,
                    isHindi = isHindi
                )

                if (daySummary.savedClosing != null) {
                    Text(
                        text = "${p10Label(isHindi, "अंतिम सेव", "Last closed by")}: ${daySummary.savedClosing.closedByName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                saveErr?.let { err ->
                    Text(
                        text = err,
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
                summaryValue = formatIndianRupees(expectedClosing),
                applyNavigationBarInsets = false
            ) {
                GlassButton(
                    text = p10Label(isHindi, "दिन बंद सेव करें", "Save Day Closing"),
                    onClick = {
                        onSaveClosing(openingVal, countedVal, noteText) { ok, err ->
                            saveErr = if (ok) null else err
                            if (ok) {
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                feedbackHost?.showSuccess(
                                    p10Label(isHindi, "दिन बंद सेव हो गया।", "Day closing saved.")
                                )
                            } else if (!err.isNullOrBlank()) {
                                feedbackHost?.showError(err)
                            }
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
            softWrap = false,
            overflow = TextOverflow.Ellipsis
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
    val feedbackHost = LocalAppFeedbackHost.current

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
        InfoCard {
            AdaptiveTitleText(
                text = p10Label(isHindi, "A4 PDF रिपोर्ट (प्रिंट / सेव / शेयर)", "A4 PDF Reports (Print / Save / Share)"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            val formattedDayBookDate = formatIstDateDdMmmYyyy(daySummary.dateIso)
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
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_month_button")
            )
            GlassButton(
                text = p10Label(isHindi, "श्रेणी-वार खर्च PDF (${monthSummary.yearMonth})", "Category-Wise Expense A4 PDF (${monthSummary.yearMonth})"),
                onClick = onPrintCategoryPdf,
                variant = GlassButtonVariant.Secondary,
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
            FormField(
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
                fieldTestTag = "cashbook_approval_limit_input",
                isHindi = isHindi
            )

            FormField(
                value = defaultOpeningText,
                onValueChange = { defaultOpeningText = it.filter { c -> c.isDigit() || c == '-' } },
                label = p10Label(isHindi, "डिफ़ॉल्ट शुरुआती बैलेंस (₹)", "Default Opening Balance (₹)"),
                enabled = canEdit,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isHindi = isHindi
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
                        FormField(
                            value = newCategoryText,
                            onValueChange = { newCategoryText = it },
                            label = p10Label(isHindi, "नई श्रेणी जोड़ें", "Add new category"),
                            singleLine = true,
                            isHindi = isHindi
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
                        feedbackHost?.showSuccess(
                            p10Label(isHindi, "रोकड़ बही सेटिंग सेव हो गई।", "Cash Book settings saved.")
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
