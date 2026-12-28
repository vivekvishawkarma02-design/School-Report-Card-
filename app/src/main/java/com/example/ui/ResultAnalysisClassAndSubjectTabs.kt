package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ClassComparisonMode
import com.example.domain.ReportCalculations
import com.example.domain.ResultAnalysisBundle
import com.example.domain.ResultStatus
import com.example.domain.TieBreakRule
import com.example.domain.TopperScope
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.ProgressRing
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverviewTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean,
    onExportPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val ov = bundle.overview
    val fontScale = LocalDensity.current.fontScale
    val bottomPadding = rememberScrollBottomPadding()
    val passTone = when {
        ov.passPercent >= 75.0 -> StatusTone.SUCCESS
        ov.passPercent >= 40.0 -> StatusTone.WARNING
        else -> StatusTone.ERROR
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = p10Label(hi, "कक्षा परिणाम सारांश", "Class Overview"),
                    subtitle = bundle.scopeLabel,
                    isHindi = hi,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = p10Label(hi, "सारांश PDF", "Summary PDF"),
                    onClick = onExportPdf,
                    leadingIcon = Icons.Default.PictureAsPdf,
                    isHindi = hi
                )
            }
        }

        if (ov.totalStudents == 0) {
            item {
                EmptyAnalysisCard(
                    message = p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters."),
                    isHindi = hi
                )
            }
            return@LazyColumn
        }

        item {
            InfoCard {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    val summaryContent: @Composable (Modifier) -> Unit = { mod ->
                        Column(
                            modifier = mod,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = p10Label(hi, "पास प्रतिशत", "Pass Rate"),
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    isHindi = hi
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusChip(
                                    label = p10Label(hi, "पास ${ov.passCount}", "Pass ${ov.passCount}"),
                                    tone = StatusTone.SUCCESS,
                                    isHindi = hi
                                )
                                StatusChip(
                                    label = p10Label(hi, "फेल ${ov.failCount}", "Fail ${ov.failCount}"),
                                    tone = if (ov.failCount > 0) StatusTone.ERROR else StatusTone.NEUTRAL,
                                    isHindi = hi
                                )
                            }
                            Text(
                                text = p10Label(
                                    hi,
                                    "उपस्थित: ${ov.appearedCount}/${ov.totalStudents} • बाकी: ${ov.pendingCount}",
                                    "Appeared: ${ov.appearedCount}/${ov.totalStudents} • Pending: ${ov.pendingCount}"
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                color = colors.textSecondary
                            )
                        }
                    }
                    if (tight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ProgressRing(
                                progress = (ov.passPercent.toFloat() / 100f).coerceIn(0f, 1f),
                                label = "${ReportCalculations.formatPercent(ov.passPercent)}%",
                                subLabel = p10Label(hi, "पास", "Pass"),
                                tone = passTone,
                                size = 84.dp,
                                strokeWidth = 8.dp,
                                isHindi = hi
                            )
                            summaryContent(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg)
                        ) {
                            ProgressRing(
                                progress = (ov.passPercent.toFloat() / 100f).coerceIn(0f, 1f),
                                label = "${ReportCalculations.formatPercent(ov.passPercent)}%",
                                subLabel = p10Label(hi, "पास", "Pass"),
                                tone = passTone,
                                size = 84.dp,
                                strokeWidth = 8.dp,
                                isHindi = hi
                            )
                            summaryContent(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackCards = maxWidth < 340.dp || fontScale > 1.35f
                if (stackCards) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard(
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.averagePercent)}%" else "—",
                            label = p10Label(hi, "कक्षा औसत %", "Class Average %"),
                            trendText = p10Label(hi, "${ov.appearedCount} छात्र", "${ov.appearedCount} appeared"),
                            trendTone = StatusTone.INFO,
                            isHindi = hi,
                            modifier = Modifier.fillMaxWidth()
                        )
                        StatCard(
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.highestPercent)}%" else "—",
                            label = p10Label(hi, "सर्वोच्च अंक", "Highest Marks"),
                            trendText = if (ov.highestStudentName.isNotBlank()) {
                                "${ov.highestStudentName} (${ReportCalculations.formatNumber(ov.highestObtained)}/${ov.highestMax})"
                            } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                            trendTone = StatusTone.SUCCESS,
                            isHindi = hi,
                            modifier = Modifier.fillMaxWidth()
                        )
                        StatCard(
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.lowestPercent)}%" else "—",
                            label = p10Label(hi, "न्यूनतम अंक", "Lowest Marks"),
                            trendText = if (ov.lowestStudentName.isNotBlank()) {
                                "${ov.lowestStudentName} (${ReportCalculations.formatNumber(ov.lowestObtained)}/${ov.lowestMax})"
                            } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                            trendTone = if (ov.lowestPercent < 33.0 && ov.appearedCount > 0) StatusTone.ERROR else StatusTone.NEUTRAL,
                            isHindi = hi,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard(
                                value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.averagePercent)}%" else "—",
                                label = p10Label(hi, "कक्षा औसत %", "Class Avg %"),
                                trendText = p10Label(hi, "उपस्थित ${ov.appearedCount}/${ov.totalStudents}", "Appeared ${ov.appearedCount}/${ov.totalStudents}"),
                                trendTone = StatusTone.INFO,
                                isHindi = hi,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                value = "${ov.pendingCount}",
                                label = p10Label(hi, "अंक बाकी", "Pending"),
                                trendText = if (ov.pendingCount > 0) p10Label(hi, "एंट्री बाकी", "Incomplete") else p10Label(hi, "पूर्ण", "Complete"),
                                trendTone = if (ov.pendingCount > 0) StatusTone.WARNING else StatusTone.SUCCESS,
                                isHindi = hi,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard(
                                value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.highestPercent)}%" else "—",
                                label = p10Label(hi, "सर्वोच्च अंक", "Highest Marks"),
                                trendText = if (ov.highestStudentName.isNotBlank()) {
                                    "${ov.highestStudentName} (${ReportCalculations.formatNumber(ov.highestObtained)}/${ov.highestMax})"
                                } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                                trendTone = StatusTone.SUCCESS,
                                isHindi = hi,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.lowestPercent)}%" else "—",
                                label = p10Label(hi, "न्यूनतम अंक", "Lowest Marks"),
                                trendText = if (ov.lowestStudentName.isNotBlank()) {
                                    "${ov.lowestStudentName} (${ReportCalculations.formatNumber(ov.lowestObtained)}/${ov.lowestMax})"
                                } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                                trendTone = if (ov.lowestPercent < 33.0 && ov.appearedCount > 0) StatusTone.ERROR else StatusTone.NEUTRAL,
                                isHindi = hi,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            InfoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = p10Label(hi, "ग्रेड वितरण (A1 से E)", "Grade Distribution (A1 to E)"),
                        isHindi = hi
                    )
                    ov.gradeDistribution.forEach { bucket ->
                        val fraction = (bucket.percentOfAppeared.toFloat() / 100f).coerceIn(0f, 1f)
                        val barColor = when (bucket.grade) {
                            "A1", "A2" -> semanticColorsFor(StatusTone.SUCCESS).solid
                            "B1", "B2" -> semanticColorsFor(StatusTone.INFO).solid
                            "C1", "C2" -> colors.secondaryAccent
                            "D" -> semanticColorsFor(StatusTone.WARNING).solid
                            else -> semanticColorsFor(StatusTone.ERROR).solid
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = bucket.grade,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.width(28.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(DesignTokens.Radius.chip))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                if (fraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(DesignTokens.Radius.chip))
                                            .background(barColor)
                                    )
                                }
                            }
                            Text(
                                text = "${bucket.count} (${ReportCalculations.formatPercent(bucket.percentOfAppeared)}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.widthIn(min = 56.dp, max = 76.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToppersTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean,
    topperScope: TopperScope,
    onScopeChange: (TopperScope) -> Unit,
    topNInput: String,
    onTopNInputChange: (String) -> Unit,
    tieRule: TieBreakRule,
    onTieRuleChange: (TieBreakRule) -> Unit,
    isTeacherRestricted: Boolean,
    onExportPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    val goldPalette = semanticColorsFor(StatusTone.WARNING)
    val silverPalette = semanticColorsFor(StatusTone.INFO)
    val neutralPalette = semanticColorsFor(StatusTone.NEUTRAL)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            InfoCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = p10Label(hi, "टॉपर्स सेटिंग्स", "Toppers Settings"),
                            isHindi = hi,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = p10Label(hi, "टॉपर्स PDF", "Toppers PDF"),
                            onClick = onExportPdf,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            isHindi = hi
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TopperScope.entries.forEach { sc ->
                            GlassChip(
                                label = if (hi) sc.labelHi else sc.labelEn,
                                selected = topperScope == sc,
                                onClick = { onScopeChange(sc) },
                                modifier = Modifier.testTag("phase17_topper_scope_${sc.name.lowercase(Locale.US)}")
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("3", "5", "10", "20").forEach { n ->
                            GlassChip(
                                label = "Top $n",
                                selected = topNInput == n,
                                onClick = { onTopNInputChange(n) }
                            )
                        }
                        Box(modifier = Modifier.width(120.dp)) {
                            GlassTextField(
                                value = topNInput,
                                onValueChange = { raw -> onTopNInputChange(raw.filter { it.isDigit() }.take(3)) },
                                label = "Top N",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.testTag("phase17_top_n_input")
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TieBreakRule.entries.forEach { rule ->
                            GlassChip(
                                label = if (hi) rule.labelHi else rule.labelEn,
                                selected = tieRule == rule,
                                onClick = { onTieRuleChange(rule) },
                                modifier = Modifier.testTag("phase17_tie_rule_${rule.name.lowercase(Locale.US)}")
                            )
                        }
                    }
                    Text(
                        text = if (hi) tieRule.descriptionHi else tieRule.descriptionEn,
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                        color = colors.textSecondary
                    )
                    if (isTeacherRestricted) {
                        Text(
                            text = p10Label(
                                hi,
                                "नोट: टीचर के लिए रैंक केवल उनकी असाइन कक्षा/विषय पर आधारित है।",
                                "Note: For teachers, rankings include only your assigned classes and subjects."
                            ),
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = hi),
                            color = colors.primaryAccent
                        )
                    }
                }
            }
        }

        if (bundle.toppers.isEmpty()) {
            item {
                EmptyAnalysisCard(
                    message = p10Label(hi, "अभी कोई टॉपर डेटा उपलब्ध नहीं है।", "No topper marks found for this filter."),
                    isHindi = hi
                )
            }
        } else {
            items(bundle.toppers, key = { "${it.rank}_${it.student.id}" }) { entry ->
                val rankBg = when (entry.rank) {
                    1 -> goldPalette.container
                    2 -> silverPalette.container
                    3 -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> neutralPalette.container
                }
                val rankFg = when (entry.rank) {
                    1 -> goldPalette.content
                    2 -> silverPalette.content
                    3 -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> neutralPalette.content
                }
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(DesignTokens.Radius.button),
                            color = rankBg,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "#${entry.rank}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = rankFg
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = entry.student.name,
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        isHindi = hi
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                if (entry.isTied) {
                                    StatusChip(
                                        label = p10Label(hi, "बराबर", "TIED"),
                                        tone = StatusTone.INFO,
                                        isHindi = hi
                                    )
                                }
                            }
                            Text(
                                text = p10Label(
                                    hi,
                                    "कक्षा ${entry.student.className}-${entry.student.section} • रोल ${entry.student.rollNo}",
                                    "Class ${entry.student.className}-${entry.student.section} • Roll ${entry.student.rollNo}"
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                color = colors.textSecondary
                            )
                            Text(
                                text = "${ReportCalculations.formatNumber(entry.obtained)} / ${entry.maxMarks} • Grade ${entry.grade} • ${entry.resultStatus.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (entry.resultStatus == ResultStatus.PASS) {
                                    semanticColorsFor(StatusTone.SUCCESS).content
                                } else {
                                    semanticColorsFor(StatusTone.ERROR).content
                                }
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${ReportCalculations.formatPercent(entry.percentage)}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = if (entry.rank <= 3) goldPalette.content else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectsTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean,
    onExportPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = p10Label(hi, "विषयवार विश्लेषण", "Subject-Wise Analysis"),
                    subtitle = p10Label(hi, "कमज़ोर विषय सबसे ऊपर दिखेंगे", "Sorted weakest subject first"),
                    isHindi = hi,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = p10Label(hi, "विषय PDF", "Subject PDF"),
                    onClick = onExportPdf,
                    leadingIcon = Icons.Default.PictureAsPdf,
                    isHindi = hi
                )
            }
        }

        if (bundle.subjectRows.isEmpty()) {
            item {
                EmptyAnalysisCard(
                    message = p10Label(hi, "कोई विषय डेटा नहीं मिला।", "No subjects found for this filter."),
                    isHindi = hi
                )
            }
        } else {
            items(bundle.subjectRows, key = { it.subjectName }) { row ->
                val isWeak = row.appearedCount > 0 && (row.failCount > 0 || row.passPercent < 75.0)
                InfoCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.subjectName,
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        isHindi = hi
                                    ),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (row.teacherLabel.isNotBlank()) {
                                        "${p10Label(hi, "शिक्षक", "Teacher")}: ${row.teacherLabel}"
                                    } else {
                                        p10Label(hi, "शिक्षक असाइन नहीं", "Teacher not assigned")
                                    },
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                    color = colors.textSecondary
                                )
                            }
                            if (isWeak) {
                                StatusChip(
                                    label = p10Label(hi, "ध्यान दें", "Needs Focus"),
                                    tone = if (row.failCount > 0) StatusTone.ERROR else StatusTone.WARNING,
                                    isHindi = hi
                                )
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = maxWidth < 330.dp || fontScale > 1.3f
                            val passColor = if (row.failCount > 0) {
                                semanticColorsFor(StatusTone.WARNING).content
                            } else {
                                semanticColorsFor(StatusTone.SUCCESS).content
                            }
                            val failColor = if (row.failCount > 0) {
                                semanticColorsFor(StatusTone.ERROR).content
                            } else {
                                semanticColorsFor(StatusTone.SUCCESS).content
                            }
                            if (tight) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MiniStatPill(
                                        label = p10Label(hi, "पास %", "Pass %"),
                                        value = "${ReportCalculations.formatPercent(row.passPercent)}%",
                                        color = passColor
                                    )
                                    MiniStatPill(
                                        label = p10Label(hi, "औसत", "Average"),
                                        value = "${ReportCalculations.formatPercent(row.averagePercent)}%",
                                        color = colors.primaryAccent
                                    )
                                    MiniStatPill(
                                        label = p10Label(hi, "फेल", "Failing"),
                                        value = "${row.failCount} / ${row.appearedCount}",
                                        color = failColor
                                    )
                                }
                            } else {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MiniStatPill(
                                        label = p10Label(hi, "पास %", "Pass %"),
                                        value = "${ReportCalculations.formatPercent(row.passPercent)}%",
                                        color = passColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MiniStatPill(
                                        label = p10Label(hi, "औसत", "Average"),
                                        value = "${ReportCalculations.formatPercent(row.averagePercent)}%",
                                        color = colors.primaryAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MiniStatPill(
                                        label = p10Label(hi, "फेल", "Failing"),
                                        value = "${row.failCount} / ${row.appearedCount}",
                                        color = failColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "${p10Label(hi, "औसत अंक", "Avg")}: ${ReportCalculations.formatNumber(row.averageMarks)}/${row.maxMarksPerStudent} • " +
                                "${p10Label(hi, "अधिकतम", "High")}: ${ReportCalculations.formatNumber(row.highestMarks)} • " +
                                "${p10Label(hi, "न्यूनतम", "Low")}: ${ReportCalculations.formatNumber(row.lowestMarks)} • " +
                                "${p10Label(hi, "बाकी", "Pending")}: ${row.pendingCount}",
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val appColors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.button),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = appColors.textSecondary,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComparisonTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean,
    mode: ClassComparisonMode,
    onModeChange: (ClassComparisonMode) -> Unit,
    onExportPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ClassComparisonMode.entries.forEach { m ->
                        GlassChip(
                            label = if (hi) m.labelHi else m.labelEn,
                            selected = mode == m,
                            onClick = { onModeChange(m) }
                        )
                    }
                }
                SecondaryButton(
                    text = "PDF",
                    onClick = onExportPdf,
                    leadingIcon = Icons.Default.PictureAsPdf,
                    isHindi = hi
                )
            }
        }

        if (bundle.comparisonRows.isEmpty()) {
            item {
                EmptyAnalysisCard(
                    message = p10Label(hi, "तुलना के लिए कोई डेटा नहीं है।", "No groups available to compare."),
                    isHindi = hi
                )
            }
        } else {
            items(bundle.comparisonRows, key = { it.groupKey }) { row ->
                InfoCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = row.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "${row.appearedCount}/${row.totalStudents} • पास ${row.passCount}, फेल ${row.failCount}",
                                    "${row.appearedCount}/${row.totalStudents} • Pass ${row.passCount}, Fail ${row.failCount}"
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                color = colors.textSecondary
                            )
                        }

                        ComparisonBarRow(
                            label = p10Label(hi, "पास %", "Pass %"),
                            percent = row.passPercent,
                            barColor = semanticColorsFor(StatusTone.SUCCESS).solid
                        )
                        ComparisonBarRow(
                            label = p10Label(hi, "औसत %", "Avg %"),
                            percent = row.averagePercent,
                            barColor = semanticColorsFor(StatusTone.INFO).solid
                        )

                        Text(
                            text = "${p10Label(hi, "सर्वोच्च", "High")}: ${ReportCalculations.formatPercent(row.highestPercent)}% • " +
                                "${p10Label(hi, "न्यूनतम", "Low")}: ${ReportCalculations.formatPercent(row.lowestPercent)}%",
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonBarRow(label: String, percent: Double, barColor: Color) {
    val colors = AppTheme.colors
    val fraction = (percent.toFloat() / 100f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.width(52.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(RoundedCornerShape(DesignTokens.Radius.chip))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(12.dp)
                        .clip(RoundedCornerShape(DesignTokens.Radius.chip))
                        .background(barColor)
                )
            }
        }
        Text(
            text = "${ReportCalculations.formatPercent(percent)}%",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.width(52.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MissingMarksTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean
) {
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    val errorPalette = semanticColorsFor(StatusTone.ERROR)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            StatusMessageBox(
                tone = if (bundle.hasIncompleteMarks) StatusMessageTone.WARNING else StatusMessageTone.SUCCESS,
                icon = if (bundle.hasIncompleteMarks) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                title = if (bundle.hasIncompleteMarks) {
                    p10Label(
                        hi,
                        "${bundle.missingEntries} अंक प्रविष्टियाँ अधूरी हैं (${bundle.enteredEntries}/${bundle.totalExpectedEntries} दर्ज)",
                        "${bundle.missingEntries} mark entries missing (${bundle.enteredEntries}/${bundle.totalExpectedEntries} entered)"
                    )
                } else {
                    p10Label(hi, "इस फ़िल्टर के सभी अंक पूरे हैं!", "All marks for this filter are complete!")
                },
                message = p10Label(
                    hi,
                    "${bundle.missingRows.size} विषय-प्रविष्टि पंक्तियाँ बाकी हैं",
                    "${bundle.missingRows.size} student-subject item(s) have missing components"
                )
            )
        }

        items(
            bundle.missingRows.take(200),
            key = { "${it.student.id}_${it.subjectName}" }
        ) { row ->
            InfoCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${row.student.name} (${row.student.className}-${row.student.section} #${row.student.rollNo})",
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    isHindi = hi
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = row.subjectName,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = p10Label(hi, "${row.missingCount}/${row.expectedCount} बाकी", "${row.missingCount}/${row.expectedCount} missing"),
                            style = MaterialTheme.typography.labelSmall,
                            color = errorPalette.content,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        row.missingComponentLabels.forEach { label ->
                            StatusChip(
                                label = label,
                                tone = StatusTone.ERROR,
                                isHindi = hi
                            )
                        }
                    }
                }
            }
        }
    }
}
