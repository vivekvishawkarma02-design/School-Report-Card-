package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.ExamSnapshotSummary
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ProgressTrend
import com.example.domain.ReportCalculations
import com.example.domain.ResultAnalysisBundle
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultStatus
import com.example.domain.StudentProgressReport
import com.example.domain.WeakFilterMode
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeakStudentsTabContent(
    bundle: ResultAnalysisBundle,
    hi: Boolean,
    thresholdInput: String,
    onThresholdChange: (String) -> Unit,
    filterMode: WeakFilterMode,
    onFilterModeChange: (WeakFilterMode) -> Unit,
    onOpenStudentProgress: (Long) -> Unit,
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
            GlassCard(intensity = GlassIntensity.Regular) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(hi, "कमज़ोर छात्र फ़िल्टर (${bundle.weakStudents.size})", "Weak Students (${bundle.weakStudents.size})"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = p10Label(hi, "सूची PDF", "List PDF"),
                            onClick = onExportPdf,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.PictureAsPdf
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val cur = thresholdInput.toIntOrNull()?.coerceIn(1, 100) ?: 40
                        GlassButton(
                            text = "-5%",
                            onClick = { onThresholdChange((cur - 5).coerceAtLeast(10).toString()) },
                            variant = GlassButtonVariant.Secondary
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = thresholdInput,
                                onValueChange = { raw -> onThresholdChange(raw.filter { it.isDigit() }.take(3)) },
                                label = p10Label(hi, "न्यूनतम %", "Threshold %"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.testTag("phase17_weak_threshold_input")
                            )
                        }
                        GlassButton(
                            text = "+5%",
                            onClick = { onThresholdChange((cur + 5).coerceAtMost(100).toString()) },
                            variant = GlassButtonVariant.Secondary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WeakFilterMode.entries.forEach { mode ->
                            GlassChip(
                                label = if (hi) mode.labelHi else mode.labelEn,
                                selected = filterMode == mode,
                                onClick = { onFilterModeChange(mode) }
                            )
                        }
                    }
                }
            }
        }

        if (bundle.weakStudents.isEmpty()) {
            item {
                EmptyAnalysisCard(
                    p10Label(hi, "इस मानदंड के अंतर्गत कोई कमज़ोर छात्र नहीं है।", "No students match this weak-student criteria.")
                )
            }
        } else {
            items(bundle.weakStudents, key = { it.student.id }) { row ->
                GlassCard(
                    intensity = GlassIntensity.Regular,
                    borderOverride = BorderStroke(
                        1.dp,
                        if (row.failedSubjects.isNotEmpty()) colors.negativeAmount.copy(alpha = 0.45f)
                        else colors.warningMoneyDue.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenStudentProgress(row.student.id) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.student.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Class ${row.student.className}-${row.student.section} • Roll ${row.student.rollNo}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${ReportCalculations.formatPercent(row.percentage)}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (row.resultStatus == ResultStatus.FAIL) colors.negativeAmount else colors.warningMoneyDue
                                )
                                Text(
                                    text = "${ReportCalculations.formatNumber(row.obtained)}/${row.maxMarks} • ${row.grade}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        if (row.failedSubjects.isNotEmpty()) {
                            Text(
                                text = "${p10Label(hi, "फेल विषय", "Failed subjects")}: ${row.failedSubjects.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.negativeAmount
                            )
                        }
                        if (row.lowScoreSubjects.isNotEmpty()) {
                            Text(
                                text = "${p10Label(hi, "कम अंक विषय", "Low score subjects")}: ${row.lowScoreSubjects.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warningMoneyDue
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudentProgressTabContent(
    hi: Boolean,
    schoolName: String,
    session: String,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    candidateStudents: List<StudentEntity>,
    progress: StudentProgressReport?,
    onSelectStudent: (Long) -> Unit,
    onCopyMessage: (String) -> Unit,
    onShareMessage: (String) -> Unit,
    onExportPdf: (StudentProgressReport) -> Unit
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
            GlassCard(intensity = GlassIntensity.Regular) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        label = p10Label(hi, "छात्र खोजें (नाम, रोल, प्रवेश सं.)", "Search student (name, roll, adm no.)"),
                        leadingIcon = Icons.Default.Search,
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSearchChange("") }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (candidateStudents.isNotEmpty()) {
                        val options = candidateStudents.map { "${it.name} (${it.className}-${it.section} #${it.rollNo})" }
                        val currentIdx = candidateStudents.indexOfFirst { it.id == progress?.student?.id }.coerceAtLeast(0)
                        SimpleDropdownField(
                            label = p10Label(hi, "छात्र चुनें", "Select Student"),
                            selectedValue = options.getOrElse(currentIdx) { "" },
                            options = options,
                            onSelected = { picked ->
                                val idx = options.indexOf(picked)
                                if (idx in candidateStudents.indices) {
                                    onSelectStudent(candidateStudents[idx].id)
                                }
                            },
                            testTag = "phase17_student_progress_picker"
                        )
                    }
                }
            }
        }

        if (progress == null) {
            item { EmptyAnalysisCard(p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No student available for the current filter.")) }
            return@LazyColumn
        }

        item {
            val st = progress.student
            GlassCard(
                intensity = GlassIntensity.Regular,
                borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = st.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Class ${st.className}-${st.section} • Roll ${st.rollNo} • Adm ${st.admNo.ifBlank { "—" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        TrendBadge(trend = progress.overallTrend, hi = hi)
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val exams = listOf(
                            ResultAnalysisExamFilter.UT1,
                            ResultAnalysisExamFilter.HALF_YEARLY,
                            ResultAnalysisExamFilter.UT2,
                            ResultAnalysisExamFilter.YEARLY
                        )
                        val twoByTwo = maxWidth < 340.dp || fontScale > 1.25f
                        if (twoByTwo) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                exams.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        pair.forEach { exam ->
                                            val sum = progress.examSummaries[exam]
                                            ExamSummaryTile(exam = exam, sum = sum, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                exams.forEach { exam ->
                                    val sum = progress.examSummaries[exam]
                                    ExamSummaryTile(exam = exam, sum = sum, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    GlassButton(
                        text = p10Label(hi, "छात्र प्रगति शीट PDF", "Student Progress PDF"),
                        onClick = { onExportPdf(progress) },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.PictureAsPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phase17_student_progress_pdf_btn")
                    )
                }
            }
        }

        items(progress.subjectRows, key = { it.subjectName }) { row ->
            GlassCard(intensity = GlassIntensity.Regular) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = row.subjectName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TrendBadge(trend = row.trend, hi = hi)
                    }
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val twoByTwo = maxWidth < 340.dp || fontScale > 1.25f
                        if (twoByTwo) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ExamScoreMiniBox("UT-I", row.ut1Obtained, row.ut1Max, row.ut1Percent, Modifier.weight(1f))
                                    ExamScoreMiniBox("H.Y.", row.halfYearlyObtained, row.halfYearlyMax, row.halfYearlyPercent, Modifier.weight(1f))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ExamScoreMiniBox("UT-II", row.ut2Obtained, row.ut2Max, row.ut2Percent, Modifier.weight(1f))
                                    ExamScoreMiniBox("Year", row.yearlyObtained, row.yearlyMax, row.yearlyPercent, Modifier.weight(1f))
                                }
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ExamScoreMiniBox("UT-I", row.ut1Obtained, row.ut1Max, row.ut1Percent, Modifier.weight(1f))
                                ExamScoreMiniBox("H.Y.", row.halfYearlyObtained, row.halfYearlyMax, row.halfYearlyPercent, Modifier.weight(1f))
                                ExamScoreMiniBox("UT-II", row.ut2Obtained, row.ut2Max, row.ut2Percent, Modifier.weight(1f))
                                ExamScoreMiniBox("Year", row.yearlyObtained, row.yearlyMax, row.yearlyPercent, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item {
            val guardianMessage = remember(schoolName, session, progress, hi) {
                ResultAnalysisEngine.buildGuardianProgressMessage(
                    schoolName = schoolName,
                    session = session,
                    progress = progress,
                    isHindi = hi
                )
            }
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = p10Label(hi, "अभिभावक को प्रगति संदेश (केवल आपके टैप पर)", "Guardian Progress Message (Manual Share Only)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = guardianMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(radii.sm))
                            .background(colors.solidSurface)
                            .padding(10.dp)
                    )
                    AdaptiveActionRow(
                        actions = listOf(
                            AdaptiveActionItem(
                                id = "copy",
                                label = p10Label(hi, "कॉपी करें", "Copy"),
                                icon = Icons.Default.ContentCopy,
                                variant = GlassButtonVariant.Secondary,
                                onClick = { onCopyMessage(guardianMessage) },
                                testTag = "phase17_copy_guardian_msg_btn"
                            ),
                            AdaptiveActionItem(
                                id = "share",
                                label = p10Label(hi, "शेयर / WhatsApp", "Share / WhatsApp"),
                                icon = Icons.Default.Share,
                                variant = GlassButtonVariant.Primary,
                                onClick = { onShareMessage(guardianMessage) },
                                testTag = "phase17_share_guardian_msg_btn"
                            )
                        ),
                        collapseToOverflowWhenTight = false,
                        testTagPrefix = "phase17_guardian"
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamSummaryTile(
    exam: ResultAnalysisExamFilter,
    sum: ExamSnapshotSummary?,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = when (exam) {
                    ResultAnalysisExamFilter.HALF_YEARLY -> "H.Y."
                    else -> exam.labelEn
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1
            )
            Text(
                text = if (sum != null && sum.hasAnyMarks) "${ReportCalculations.formatPercent(sum.percentage)}%" else "—",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (sum?.resultStatus == ResultStatus.FAIL) colors.negativeAmount else colors.primaryAccent
            )
            Text(
                text = if (sum != null && sum.hasAnyMarks) sum.grade else "—",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun ExamScoreMiniBox(
    label: String,
    obtained: Double?,
    max: Int,
    percent: Double?,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            Text(
                text = if (obtained != null) "${ReportCalculations.formatNumber(obtained)}/$max" else "—",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = if (percent != null) "${ReportCalculations.formatPercent(percent)}%" else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (percent != null && percent < 33.0) colors.negativeAmount else colors.textSecondary
            )
        }
    }
}

@Composable
private fun TrendBadge(trend: ProgressTrend, hi: Boolean) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val (bg, fg, icon) = when (trend) {
        ProgressTrend.UP -> Triple(colors.positiveAmountContainer, colors.positiveAmount, Icons.Default.TrendingUp)
        ProgressTrend.DOWN -> Triple(colors.negativeAmountContainer, colors.negativeAmount, Icons.Default.TrendingDown)
        ProgressTrend.STEADY -> Triple(colors.secondaryContainer, colors.secondaryAccent, Icons.Default.TrendingFlat)
        ProgressTrend.SINGLE -> Triple(colors.solidSubtleSurface, colors.textSecondary, Icons.Default.Assessment)
    }
    Surface(shape = RoundedCornerShape(radii.sm), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Text(
                text = if (hi) trend.labelHi else trend.labelEn,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}
