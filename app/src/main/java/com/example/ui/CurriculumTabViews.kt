package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ChapterStatus
import com.example.domain.CurriculumAccessEvaluator
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumDashboardSummary
import com.example.domain.CurriculumDateMath
import com.example.domain.CurriculumLimits
import com.example.domain.CurriculumPaceStatus
import com.example.domain.CurriculumPlanProgress
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.OrgRole
import com.example.domain.TeacherCurriculumReminders
import com.example.domain.TeacherProfile
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LogoLoadingCard
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.CurriculumPdfExporter
import com.example.util.PdfExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.i18n.suiteUiFmt

// =============================================================================
// STATELESS TEACHER CONTENT (Testable in Robolectric / Compose UI tests)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumTeacherContent(
    planProgressList: List<CurriculumPlanProgress>,
    reminders: TeacherCurriculumReminders,
    isHindi: Boolean,
    onOpenPlan: (CurriculumPlanRecord) -> Unit,
    onQuickTapChapter: (CurriculumPlanRecord, CurriculumChapter) -> Unit,
    onSharePdf: (CurriculumPlanRecord) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("curriculum_teacher_list"),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (reminders.hasAny) {
            item(key = "teacher_reminders_card") {
                StatusMessageBox(
                    tone = if (reminders.overdueChapters.isNotEmpty()) StatusMessageTone.WARNING else StatusMessageTone.INFO,
                    title = suiteUiFmt(isHindi, "इस सप्ताह: {0} • शेष/विलंबित: {1}", "This week: {0} • Overdue: {1}", reminders.thisWeekChapters.size, reminders.overdueChapters.size),
                    message = p10Label(
                        isHindi,
                        "अध्याय पर टैप करके स्थिति (जारी / पूर्ण) अपडेट करें।",
                        "Tap any chapter below to update status (In Progress / Completed)."
                    ),
                    modifier = Modifier.testTag("curriculum_teacher_reminders_box")
                )
            }
        }

        if (planProgressList.isEmpty()) {
            item(key = "teacher_empty") {
                EmptyState(
                    title = p10Label(
                        isHindi,
                        "आपके विषयों की कोई सिलेबस योजना नहीं है",
                        "No Syllabus Plans Assigned Yet"
                    ),
                    message = p10Label(
                        isHindi,
                        "आपके निर्धारित कक्षा व विषयों के लिए अभी पाठ्यक्रम योजना नहीं बनाई गई है। प्रधानाचार्य या स्कूल स्वामी से सिलेबस जोड़ने के लिए कहें।",
                        "No curriculum plan has been created yet for your assigned classes & subjects. Ask your Principal or Owner to set up the syllabus."
                    ),
                    icon = Icons.Default.MenuBook,
                    modifier = Modifier.testTag("curriculum_teacher_empty_state")
                )
            }
        } else {
            items(planProgressList, key = { it.plan.id }) { row ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("curriculum_teacher_plan_${row.plan.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = suiteUiFmt(isHindi, "कक्षा {0} • {1}", "Class {0} • {1}", row.plan.className, row.plan.subjectName),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = suiteUiFmt(isHindi, "पूर्ण: {0}/{1} ({2}%) • अपेक्षित: {3}%", "Done: {0}/{1} ({2}%) • Expected: {3}%", row.completedChapters, row.totalChapters, row.completedPercent, row.expectedPercent),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            CurriculumPacePill(status = row.paceStatus, isHindi = isHindi)
                        }

                        LinearProgressIndicator(
                            progress = { (row.completedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(DesignTokens.Spacing.xs)),
                            color = paceColorFor(row.paceStatus, colors),
                            trackColor = colors.solidBorder.copy(alpha = 0.35f)
                        )

                        // Quick preview of up to 3 upcoming/incomplete chapters
                        val previewChapters = row.plan.chapters
                            .filter { it.status != ChapterStatus.COMPLETED }
                            .take(3)
                        if (previewChapters.isNotEmpty()) {
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
                            previewChapters.forEach { ch ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppTheme.radii.xs))
                                        .clickable { onQuickTapChapter(row.plan, ch) }
                                        .padding(horizontal = spacing.xs, vertical = spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    ChapterStatusIcon(ch.status)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ch.order}. ${ch.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (ch.plannedEndDate.isNotBlank()) {
                                            Text(
                                                text = suiteUiFmt(isHindi, "लक्ष्य तिथि: {0}", "Planned end: {0}", ch.plannedEndDate),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "सभी अध्याय खोलें", "Open All Chapters"),
                                onClick = { onOpenPlan(row.plan) },
                                variant = GlassButtonVariant.Primary
                            )
                            GlassButton(
                                text = p10Label(isHindi, "PDF शेयर", "Share PDF"),
                                onClick = { onSharePdf(row.plan) },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Share
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// STATELESS PRINCIPAL / OWNER DASHBOARD (Testable in Robolectric / Compose UI)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumDashboardContent(
    summary: CurriculumDashboardSummary,
    thresholds: CurriculumThresholdSettings,
    classFilterOptions: List<String>,
    teachers: List<TeacherProfile>,
    selectedClassFilter: String?,
    selectedTeacherFilterId: String?,
    canManage: Boolean,
    isHindi: Boolean,
    onSelectClassFilter: (String?) -> Unit,
    onSelectTeacherFilter: (String?) -> Unit,
    onOpenPlan: (CurriculumPlanRecord) -> Unit,
    onOpenThresholds: () -> Unit,
    onOpenCreatePlan: () -> Unit,
    onOpenCsvImport: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("curriculum_dashboard_list"),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // KPI Summary Card
            item(key = "kpi_summary") {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("curriculum_kpi_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = p10Label(isHindi, "सिलेबस प्रगति सारांश", "Syllabus Pace Overview"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = suiteUiFmt(isHindi, "औसत पूर्ण: {0}% • अपेक्षित: {1}%", "Avg Completed: {0}% • Expected: {1}%", summary.averageCompletedPercent, summary.averageExpectedPercent),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (canManage) {
                                IconButton(
                                    onClick = onOpenThresholds,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("curriculum_thresholds_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = p10Label(isHindi, "सीमाएँ बदलें", "Edit Thresholds"),
                                        tint = colors.primaryAccent
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            PaceMetricBadge(
                                label = p10Label(isHindi, "समय पर", "On track"),
                                count = summary.onTrackCount,
                                color = colors.positiveAmount,
                                modifier = if (isTight) Modifier.fillMaxWidth() else Modifier
                            )
                            PaceMetricBadge(
                                label = p10Label(isHindi, "थोड़ा पीछे", "Slightly behind"),
                                count = summary.slightlyBehindCount,
                                color = colors.warningMoneyDue,
                                modifier = if (isTight) Modifier.fillMaxWidth() else Modifier
                            )
                            PaceMetricBadge(
                                label = p10Label(isHindi, "पीछे", "Behind"),
                                count = summary.behindCount,
                                color = colors.negativeAmount,
                                modifier = if (isTight) Modifier.fillMaxWidth() else Modifier
                            )
                        }

                        Text(
                            text = suiteUiFmt(isHindi, "थ्रेशोल्ड: ≥{0}% थोड़ा पीछे • ≥{1}% पीछे", "Thresholds: ≥{0}% slightly behind • ≥{1}% behind", thresholds.slightlyBehindPct, thresholds.behindPct),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Class & Teacher Filters
            if (classFilterOptions.isNotEmpty() || teachers.isNotEmpty()) {
                item(key = "filters") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            if (classFilterOptions.isNotEmpty()) {
                                Text(
                                    text = p10Label(isHindi, "कक्षा फ़िल्टर", "Filter by Class"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    GlassChip(
                                        label = p10Label(isHindi, "सभी", "All"),
                                        selected = selectedClassFilter == null,
                                        onClick = { onSelectClassFilter(null) }
                                    )
                                    classFilterOptions.forEach { cls ->
                                        GlassChip(
                                            label = cls,
                                            selected = selectedClassFilter == cls,
                                            onClick = {
                                                onSelectClassFilter(if (selectedClassFilter == cls) null else cls)
                                            }
                                        )
                                    }
                                }
                            }
                            if (teachers.isNotEmpty()) {
                                Text(
                                    text = p10Label(isHindi, "शिक्षक फ़िल्टर", "Filter by Teacher"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    GlassChip(
                                        label = p10Label(isHindi, "सभी शिक्षक", "All Teachers"),
                                        selected = selectedTeacherFilterId == null,
                                        onClick = { onSelectTeacherFilter(null) }
                                    )
                                    teachers.take(12).forEach { t ->
                                        GlassChip(
                                            label = t.name.ifBlank { t.id },
                                            selected = selectedTeacherFilterId == t.id,
                                            onClick = {
                                                onSelectTeacherFilter(if (selectedTeacherFilterId == t.id) null else t.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (summary.allItems.isEmpty()) {
                item(key = "dashboard_empty") {
                    EmptyState(
                        title = p10Label(isHindi, "कोई पाठ्यक्रम योजना नहीं मिली", "No Curriculum Plans Yet"),
                        message = p10Label(
                            isHindi,
                            "किसी भी बोर्ड या माध्यम के लिए कक्षा व विषय की अध्याय सूची बनाएँ या CSV से आयात करें।",
                            "Create a class & subject syllabus plan or import via CSV — works for any board, medium or class."
                        ),
                        icon = Icons.Default.MenuBook,
                        actionLabel = if (canManage) p10Label(isHindi, "नई योजना बनाएँ", "Create Plan") else null,
                        onAction = if (canManage) onOpenCreatePlan else null,
                        modifier = Modifier.testTag("curriculum_dashboard_empty_state")
                    )
                    if (canManage) {
                        Spacer(modifier = Modifier.height(spacing.sm))
                        GlassButton(
                            text = p10Label(isHindi, "CSV से सिलेबस इम्पोर्ट करें", "Import Syllabus from CSV"),
                            onClick = onOpenCsvImport,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.UploadFile,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                // Top 10 Most-Behind List
                if (summary.mostBehindTop10.isNotEmpty()) {
                    item(key = "most_behind_header") {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("curriculum_most_behind_card")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                AdaptiveTitleText(
                                    text = suiteUiFmt(isHindi, "सबसे पीछे चल रहे शीर्ष {0} विषय", "Most Behind Subjects (Top {0})", summary.mostBehindTop10.size),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.negativeAmount
                                )
                                summary.mostBehindTop10.forEach { row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(AppTheme.radii.xs))
                                            .clickable { onOpenPlan(row.plan) }
                                            .padding(vertical = spacing.xs, horizontal = spacing.xs),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = suiteUiFmt(isHindi, "कक्षा {0} • {1}", "Class {0} • {1}", row.plan.className, row.plan.subjectName),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            )
                                            val teacherInfo = if (row.assignedTeacherNames.isNotEmpty()) {
                                                " • ${row.assignedTeacherNames.joinToString(", ")}"
                                            } else ""
                                            Text(
                                                text = suiteUiFmt(isHindi, "{0}% पूर्ण (अपेक्षित {1}%, -{2}%){3}", "{0}% done (expected {1}%, -{2}%){3}", row.completedPercent, row.expectedPercent, row.lagPercentPoints, teacherInfo),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        CurriculumPacePill(status = row.paceStatus, isHindi = isHindi)
                                    }
                                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.35f))
                                }
                            }
                        }
                    }
                }

                // All Class x Subject Progress List
                item(key = "all_plans_title") {
                    Text(
                        text = suiteUiFmt(isHindi, "सभी कक्षा व विषय ({0})", "All Class × Subject Plans ({0})", summary.allItems.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                items(summary.allItems, key = { it.plan.id }) { row ->
                    CurriculumProgressRowCard(
                        row = row,
                        isHindi = isHindi,
                        onClick = { onOpenPlan(row.plan) }
                    )
                }
            }
        }
    }
}

