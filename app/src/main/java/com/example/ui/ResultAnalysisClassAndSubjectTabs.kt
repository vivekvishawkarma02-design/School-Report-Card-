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
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import java.util.Locale

@Composable
internal fun OverviewTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean,
    onExportPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val ov = bundle.overview
    val fontScale = LocalDensity.current.fontScale

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = p10Label(hi, "कक्षा परिणाम सारांश", "Class Overview"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = p10Label(hi, "सारांश PDF", "Summary PDF"),
                    onClick = onExportPdf,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.PictureAsPdf
                )
            }
        }

        if (ov.totalStudents == 0) {
            item { EmptyAnalysisCard(p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")) }
            return@LazyColumn
        }

        item {
            KeyNumberSummaryCard(
                title = p10Label(hi, "पास प्रतिशत", "Pass Rate"),
                keyValue = "${ReportCalculations.formatPercent(ov.passPercent)}%",
                keyLabel = p10Label(hi, "पास ${ov.passCount} • फेल ${ov.failCount}", "Pass ${ov.passCount} • Fail ${ov.failCount}"),
                subtitle = bundle.scopeLabel,
                leadingIcon = Icons.Default.Analytics,
                keyColor = colors.positiveAmount,
                details = listOf(
                    SummaryDetailMetric(p10Label(hi, "उपस्थित / कुल", "Appeared"), "${ov.appearedCount} / ${ov.totalStudents}"),
                    SummaryDetailMetric(p10Label(hi, "बाकी", "Pending"), "${ov.pendingCount}"),
                    SummaryDetailMetric(p10Label(hi, "कक्षा औसत", "Avg %"), "${ReportCalculations.formatPercent(ov.averagePercent)}%")
                )
            )
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackCards = maxWidth < 340.dp || fontScale > 1.35f
                if (stackCards) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OverviewKpiCard(
                            title = p10Label(hi, "सर्वोच्च अंक", "Highest Marks"),
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.highestPercent)}%" else "—",
                            subtitle = if (ov.highestStudentName.isNotBlank()) {
                                "${ov.highestStudentName} (${ReportCalculations.formatNumber(ov.highestObtained)}/${ov.highestMax})"
                            } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                            accent = colors.positiveAmount,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OverviewKpiCard(
                            title = p10Label(hi, "न्यूनतम अंक", "Lowest Marks"),
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.lowestPercent)}%" else "—",
                            subtitle = if (ov.lowestStudentName.isNotBlank()) {
                                "${ov.lowestStudentName} (${ReportCalculations.formatNumber(ov.lowestObtained)}/${ov.lowestMax})"
                            } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                            accent = if (ov.lowestPercent < 33.0 && ov.appearedCount > 0) colors.negativeAmount else colors.secondaryAccent,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OverviewKpiCard(
                            title = p10Label(hi, "सर्वोच्च अंक", "Highest Marks"),
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.highestPercent)}%" else "—",
                            subtitle = if (ov.highestStudentName.isNotBlank()) {
                                "${ov.highestStudentName} (${ReportCalculations.formatNumber(ov.highestObtained)}/${ov.highestMax})"
                            } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                            accent = colors.positiveAmount,
                            modifier = Modifier.weight(1f)
                        )
                        OverviewKpiCard(
                            title = p10Label(hi, "न्यूनतम अंक", "Lowest Marks"),
                            value = if (ov.appearedCount > 0) "${ReportCalculations.formatPercent(ov.lowestPercent)}%" else "—",
                            subtitle = if (ov.lowestStudentName.isNotBlank()) {
                                "${ov.lowestStudentName} (${ReportCalculations.formatNumber(ov.lowestObtained)}/${ov.lowestMax})"
                            } else p10Label(hi, "कोई अंक नहीं", "No marks yet"),
                            accent = if (ov.lowestPercent < 33.0 && ov.appearedCount > 0) colors.negativeAmount else colors.secondaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = p10Label(hi, "ग्रेड वितरण (A1 से E)", "Grade Distribution (A1 to E)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    ov.gradeDistribution.forEach { bucket ->
                        val fraction = (bucket.percentOfAppeared.toFloat() / 100f).coerceIn(0f, 1f)
                        val barColor = when (bucket.grade) {
                            "A1", "A2" -> colors.positiveAmount
                            "B1", "B2" -> colors.primaryAccent
                            "C1", "C2" -> colors.secondaryAccent
                            "D" -> colors.warningMoneyDue
                            else -> colors.negativeAmount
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
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(colors.solidSubtleSurface)
                            ) {
                                if (fraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(barColor)
                                    )
                                }
                            }
                            Text(
                                text = "${bucket.count} (${ReportCalculations.formatPercent(bucket.percentOfAppeared)}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.width(84.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewKpiCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(intensity = GlassIntensity.Regular, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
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
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(hi, "टॉपर्स सेटिंग्स", "Toppers Settings"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = p10Label(hi, "टॉपर्स PDF", "Toppers PDF"),
                            onClick = onExportPdf,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.PictureAsPdf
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
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    if (isTeacherRestricted) {
                        Text(
                            text = p10Label(
                                hi,
                                "नोट: टीचर के लिए रैंक केवल उनकी असाइन कक्षा/विषय पर आधारित है।",
                                "Note: For teachers, rankings include only your assigned classes and subjects."
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primaryAccent
                        )
                    }
                }
            }
        }

        if (bundle.toppers.isEmpty()) {
            item { EmptyAnalysisCard(p10Label(hi, "अभी कोई टॉपर डेटा उपलब्ध नहीं है।", "No topper marks found for this filter.")) }
        } else {
            items(bundle.toppers, key = { "${it.rank}_${it.student.id}" }) { entry ->
                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(radii.md),
                            color = when (entry.rank) {
                                1 -> Color(0xFFFEF3C7)
                                2 -> Color(0xFFE2E8F0)
                                3 -> Color(0xFFFED7AA)
                                else -> colors.primaryAccent.copy(alpha = 0.14f)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "#${entry.rank}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.rank <= 3) Color(0xFF1F2937) else colors.primaryAccent
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entry.student.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (entry.isTied) {
                                    Surface(
                                        shape = RoundedCornerShape(radii.sm),
                                        color = colors.secondaryContainer
                                    ) {
                                        Text(
                                            text = p10Label(hi, "बराबर", "TIED"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Class ${entry.student.className}-${entry.student.section} • Roll ${entry.student.rollNo}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "${ReportCalculations.formatNumber(entry.obtained)} / ${entry.maxMarks} • Grade ${entry.grade} • ${entry.resultStatus.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (entry.resultStatus == ResultStatus.PASS) colors.positiveAmount else colors.negativeAmount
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
                                tint = if (entry.rank <= 3) colors.warningMoneyDue else colors.textSecondary,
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
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(hi, "विषयवार विश्लेषण", "Subject-Wise Analysis"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Label(hi, "कमज़ोर विषय सबसे ऊपर दिखेंगे", "Sorted weakest subject first"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                GlassButton(
                    text = p10Label(hi, "विषय PDF", "Subject PDF"),
                    onClick = onExportPdf,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.PictureAsPdf
                )
            }
        }

        if (bundle.subjectRows.isEmpty()) {
            item { EmptyAnalysisCard(p10Label(hi, "कोई विषय डेटा नहीं मिला।", "No subjects found for this filter.")) }
        } else {
            items(bundle.subjectRows, key = { it.subjectName }) { row ->
                val isWeak = row.appearedCount > 0 && (row.failCount > 0 || row.passPercent < 75.0)
                GlassCard(
                    intensity = GlassIntensity.Regular,
                    borderOverride = if (row.failCount > 0) BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f)) else null
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.subjectName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (row.teacherLabel.isNotBlank()) {
                                        "${p10Label(hi, "शिक्षक", "Teacher")}: ${row.teacherLabel}"
                                    } else {
                                        p10Label(hi, "शिक्षक असाइन नहीं", "Teacher not assigned")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (isWeak) {
                                Surface(
                                    shape = RoundedCornerShape(radii.sm),
                                    color = colors.negativeAmountContainer
                                ) {
                                    Text(
                                        text = p10Label(hi, "ध्यान दें", "Needs Focus"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.negativeAmount,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = maxWidth < 330.dp || fontScale > 1.3f
                            if (tight) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MiniStatPill(
                                        label = p10Label(hi, "पास %", "Pass %"),
                                        value = "${ReportCalculations.formatPercent(row.passPercent)}%",
                                        color = if (row.failCount > 0) colors.warningMoneyDue else colors.positiveAmount
                                    )
                                    MiniStatPill(
                                        label = p10Label(hi, "औसत", "Average"),
                                        value = "${ReportCalculations.formatPercent(row.averagePercent)}%",
                                        color = colors.primaryAccent
                                    )
                                    MiniStatPill(
                                        label = p10Label(hi, "फेल", "Failing"),
                                        value = "${row.failCount} / ${row.appearedCount}",
                                        color = if (row.failCount > 0) colors.negativeAmount else colors.positiveAmount
                                    )
                                }
                            } else {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MiniStatPill(
                                        label = p10Label(hi, "पास %", "Pass %"),
                                        value = "${ReportCalculations.formatPercent(row.passPercent)}%",
                                        color = if (row.failCount > 0) colors.warningMoneyDue else colors.positiveAmount,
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
                                        color = if (row.failCount > 0) colors.negativeAmount else colors.positiveAmount,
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
                            style = MaterialTheme.typography.bodySmall,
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
    val radii = AppTheme.radii
    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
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
    val spacing = AppTheme.spacing

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                GlassButton(
                    text = "PDF",
                    onClick = onExportPdf,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.PictureAsPdf
                )
            }
        }

        if (bundle.comparisonRows.isEmpty()) {
            item { EmptyAnalysisCard(p10Label(hi, "तुलना के लिए कोई डेटा नहीं है।", "No groups available to compare.")) }
        } else {
            items(bundle.comparisonRows, key = { it.groupKey }) { row ->
                GlassCard(intensity = GlassIntensity.Regular) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${row.appearedCount}/${row.totalStudents} • Pass ${row.passCount}, Fail ${row.failCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }

                        ComparisonBarRow(
                            label = p10Label(hi, "पास %", "Pass %"),
                            percent = row.passPercent,
                            barColor = colors.positiveAmount
                        )
                        ComparisonBarRow(
                            label = p10Label(hi, "औसत %", "Avg %"),
                            percent = row.averagePercent,
                            barColor = colors.primaryAccent
                        )

                        Text(
                            text = "${p10Label(hi, "सर्वोच्च", "High")}: ${ReportCalculations.formatPercent(row.highestPercent)}% • " +
                                "${p10Label(hi, "न्यूनतम", "Low")}: ${ReportCalculations.formatPercent(row.lowestPercent)}%",
                            style = MaterialTheme.typography.bodySmall,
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
                .clip(RoundedCornerShape(6.dp))
                .background(colors.solidSubtleSurface)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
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
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(
                intensity = GlassIntensity.Regular,
                tintOverride = if (bundle.hasIncompleteMarks) colors.warningMoneyDueContainer else colors.positiveAmountContainer,
                borderOverride = BorderStroke(
                    1.dp,
                    if (bundle.hasIncompleteMarks) colors.warningMoneyDue.copy(alpha = 0.45f)
                    else colors.positiveAmount.copy(alpha = 0.4f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (bundle.hasIncompleteMarks) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (bundle.hasIncompleteMarks) colors.warningMoneyDue else colors.positiveAmount
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (bundle.hasIncompleteMarks) {
                                p10Label(
                                    hi,
                                    "${bundle.missingEntries} अंक प्रविष्टियाँ अधूरी हैं (${bundle.enteredEntries}/${bundle.totalExpectedEntries} दर्ज)",
                                    "${bundle.missingEntries} mark entries missing (${bundle.enteredEntries}/${bundle.totalExpectedEntries} entered)"
                                )
                            } else {
                                p10Label(hi, "इस फ़िल्टर के सभी अंक पूरे हैं!", "All marks for this filter are complete!")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (bundle.hasIncompleteMarks) colors.onWarningMoneyDue else colors.positiveAmount
                        )
                        Text(
                            text = p10Label(
                                hi,
                                "${bundle.missingRows.size} विषय-प्रविष्टि पंक्तियाँ बाकी हैं",
                                "${bundle.missingRows.size} student-subject item(s) have missing components"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        items(
            bundle.missingRows.take(200),
            key = { "${it.student.id}_${it.subjectName}" }
        ) { row ->
            GlassCard(intensity = GlassIntensity.Regular) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${row.student.name} (${row.student.className}-${row.student.section} #${row.student.rollNo})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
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
                            text = "${row.missingCount}/${row.expectedCount} missing",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.negativeAmount,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        row.missingComponentLabels.forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(radii.sm),
                                color = colors.negativeAmountContainer
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.negativeAmount,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
