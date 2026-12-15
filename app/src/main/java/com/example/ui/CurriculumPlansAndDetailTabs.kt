package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ChapterStatus
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumLimits
import com.example.domain.CurriculumPaceStatus
import com.example.domain.CurriculumPlanProgress
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.TeacherCurriculumReminders
import com.example.ui.design.DesignTokens
import com.example.ui.design.ProgressRing
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CurriculumManagePlansContent(
    plans: List<CurriculumPlanRecord>,
    todayIso: String,
    thresholds: CurriculumThresholdSettings,
    templateCount: Int,
    canManage: Boolean,
    isHindi: Boolean,
    onOpenPlan: (CurriculumPlanRecord) -> Unit,
    onCreatePlan: () -> Unit,
    onImportCsv: () -> Unit,
    onCopyPlan: () -> Unit,
    onOpenTemplates: () -> Unit,
    onSharePdf: (CurriculumPlanRecord) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("curriculum_manage_list"),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (canManage) {
            item(key = "setup_actions") {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "सिलेबस सेटअप टूल्स", "Syllabus Setup Tools"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "+ नई योजना", "+ New Plan"),
                                onClick = onCreatePlan,
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier.testTag("curriculum_new_plan_btn")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "CSV इम्पोर्ट", "Import CSV"),
                                onClick = onImportCsv,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.UploadFile,
                                modifier = Modifier.testTag("curriculum_import_csv_btn")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "पिछला वर्ष कॉपी", "Copy Plan"),
                                onClick = onCopyPlan,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.ContentCopy,
                                modifier = Modifier.testTag("curriculum_copy_plan_btn")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "स्कूल टेम्पलेट ($templateCount)", "Templates ($templateCount)"),
                                onClick = onOpenTemplates,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Bookmarks,
                                modifier = Modifier.testTag("curriculum_templates_btn")
                            )
                        }
                    }
                }
            }
        }

        if (plans.isEmpty()) {
            item(key = "manage_empty") {
                EmptyState(
                    title = p10Label(isHindi, "इस सत्र में कोई योजना नहीं", "No Plans In This Session"),
                    message = p10Label(
                        isHindi,
                        "नई योजना जोड़ें, पिछले सत्र से कॉपी करें, स्कूल टेम्पलेट लागू करें या CSV से अपलोड करें।",
                        "Create a new plan, copy from last year, apply a school template, or import via CSV."
                    ),
                    icon = Icons.Default.MenuBook
                )
            }
        } else {
            items(plans.sortedWith(compareBy({ it.className.lowercase() }, { it.subjectName.lowercase() })), key = { it.id }) { plan ->
                val progress = remember(plan, todayIso, thresholds) {
                    CurriculumProgressEngine.evaluatePlan(plan, todayIso, thresholds)
                }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPlan(plan) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProgressRing(
                                progress = (progress.completedPercent / 100f).coerceIn(0f, 1f),
                                label = "${progress.completedPercent}%",
                                size = 48.dp,
                                strokeWidth = 5.dp,
                                tone = paceStatusTone(progress.paceStatus),
                                isHindi = isHindi
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Class ${plan.className} • ${plan.subjectName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "${plan.chapters.size} अध्याय • ${progress.completedPercent}% पूर्ण",
                                        "${plan.chapters.size} chapters • ${progress.completedPercent}% completed"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            CurriculumPacePill(status = progress.paceStatus, isHindi = isHindi)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "अध्याय खोलें", "Open Chapters"),
                                onClick = { onOpenPlan(plan) },
                                variant = GlassButtonVariant.Secondary
                            )
                            GlassButton(
                                text = p10Label(isHindi, "PDF शेयर", "Share PDF"),
                                onClick = { onSharePdf(plan) },
                                variant = GlassButtonVariant.Text,
                                leadingIcon = Icons.Default.Share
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
internal fun CurriculumPlanDetailContent(
    plan: CurriculumPlanRecord,
    progress: CurriculumPlanProgress,
    canManage: Boolean,
    canUpdateProgress: Boolean,
    isHindi: Boolean,
    onTapChapterProgress: (CurriculumChapter) -> Unit,
    onAddChapter: () -> Unit,
    onEditChapter: (CurriculumChapter) -> Unit,
    onMoveChapter: (Int, Int) -> Unit,
    onDeleteChapter: (CurriculumChapter) -> Unit,
    onSaveAsTemplate: () -> Unit,
    onCopyPlan: () -> Unit,
    onDeletePlan: () -> Unit,
    onSharePdf: () -> Unit,
    onPrintPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("curriculum_plan_detail_list"),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item(key = "detail_header") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProgressRing(
                            progress = (progress.completedPercent / 100f).coerceIn(0f, 1f),
                            label = "${progress.completedPercent}%",
                            size = 56.dp,
                            strokeWidth = 6.dp,
                            tone = paceStatusTone(progress.paceStatus),
                            isHindi = isHindi
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "पूर्ण: ${progress.completedChapters}/${progress.totalChapters} (${progress.completedPercent}%)",
                                    "Completed: ${progress.completedChapters}/${progress.totalChapters} (${progress.completedPercent}%)"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "आज तक अपेक्षित: ${progress.expectedPercent}% • प्रगति में: ${progress.inProgressChapters} • विलंबित: ${progress.overdueChapterCount}",
                                    "Expected by today: ${progress.expectedPercent}% • In progress: ${progress.inProgressChapters} • Overdue: ${progress.overdueChapterCount}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        CurriculumPacePill(status = progress.paceStatus, isHindi = isHindi)
                    }

                    LinearProgressIndicator(
                        progress = { (progress.completedPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(DesignTokens.Spacing.xs)),
                        color = paceColorFor(progress.paceStatus, colors),
                        trackColor = colors.solidBorder.copy(alpha = 0.35f)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        if (canManage && plan.chapters.size < CurriculumLimits.MAX_CHAPTERS_PER_PLAN) {
                            GlassButton(
                                text = p10Label(isHindi, "+ अध्याय जोड़ें", "+ Add Chapter"),
                                onClick = onAddChapter,
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier.testTag("curriculum_add_chapter_btn")
                            )
                        }
                        GlassButton(
                            text = p10Label(isHindi, "PDF शेयर", "Share PDF"),
                            onClick = onSharePdf,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Share,
                            modifier = Modifier.testTag("curriculum_share_pdf_btn")
                        )
                        GlassButton(
                            text = p10Label(isHindi, "प्रिंट", "Print"),
                            onClick = onPrintPdf,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Print,
                            modifier = Modifier.testTag("curriculum_print_pdf_btn")
                        )
                        if (canManage) {
                            GlassButton(
                                text = p10Label(isHindi, "टेम्पलेट सहेजें", "Save Template"),
                                onClick = onSaveAsTemplate,
                                variant = GlassButtonVariant.Text,
                                leadingIcon = Icons.Default.BookmarkAdd
                            )
                            GlassButton(
                                text = p10Label(isHindi, "कॉपी करें", "Copy"),
                                onClick = onCopyPlan,
                                variant = GlassButtonVariant.Text,
                                leadingIcon = Icons.Default.ContentCopy
                            )
                            GlassButton(
                                text = p10Label(isHindi, "योजना हटाएँ", "Delete Plan"),
                                onClick = onDeletePlan,
                                variant = GlassButtonVariant.Text,
                                isDestructive = true,
                                leadingIcon = Icons.Default.Delete
                            )
                        }
                    }
                }
            }
        }

        if (plan.chapters.isEmpty()) {
            item(key = "detail_empty") {
                EmptyState(
                    title = p10Label(isHindi, "अभी कोई अध्याय नहीं है", "No Chapters Yet"),
                    message = p10Label(
                        isHindi,
                        "इस विषय की अध्याय सूची शुरू करने के लिए '+ अध्याय जोड़ें' पर टैप करें।",
                        "Tap '+ Add Chapter' above to start building the syllabus for this subject."
                    ),
                    icon = Icons.Default.MenuBook
                )
            }
        } else {
            items(plan.chapters.indices.toList(), key = { idx -> plan.chapters[idx].id }) { idx ->
                val ch = plan.chapters[idx]
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("curriculum_chapter_card_${ch.id}")
                        .then(
                            if (canUpdateProgress) {
                                Modifier.clickable { onTapChapterProgress(ch) }
                            } else Modifier
                        )
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            ChapterStatusIcon(ch.status, isHindi)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ch.order}. ${ch.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                val dateSpan = buildString {
                                    if (ch.plannedStartDate.isNotBlank() || ch.plannedEndDate.isNotBlank()) {
                                        append(ch.plannedStartDate.ifBlank { "—" })
                                        append(" → ")
                                        append(ch.plannedEndDate.ifBlank { "—" })
                                    }
                                    if (ch.plannedPeriods > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("${ch.plannedPeriods} ")
                                        append(p10Label(isHindi, "कालांश", "periods"))
                                    }
                                }
                                if (dateSpan.isNotBlank()) {
                                    Text(
                                        text = dateSpan,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            StatusChip(
                                label = p10Label(isHindi, ch.status.labelHi, ch.status.labelEn),
                                tone = chapterStatusTone(ch.status)
                            )
                        }

                        if (ch.topics.isNotEmpty()) {
                            Text(
                                text = ch.topics.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }

                        if (ch.actualCompletedDate.isNotBlank()) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "पूर्ण तिथि: ${ch.actualCompletedDate}",
                                    "Completed on: ${ch.actualCompletedDate}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.positiveAmount
                            )
                        }

                        if (ch.teacherNote.isNotBlank()) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "शिक्षक नोट: ${ch.teacherNote}",
                                    "Teacher note: ${ch.teacherNote}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }

                        if (canManage || canUpdateProgress) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canUpdateProgress) {
                                    GlassButton(
                                        text = p10Label(isHindi, "स्थिति अपडेट", "Update Progress"),
                                        onClick = { onTapChapterProgress(ch) },
                                        variant = GlassButtonVariant.Text
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }

                                if (canManage) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (idx > 0) {
                                            IconButton(
                                                onClick = { onMoveChapter(idx, -1) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    Icons.Default.ArrowUpward,
                                                    contentDescription = p10Label(isHindi, "ऊपर ले जाएँ", "Move Up"),
                                                    tint = colors.textSecondary
                                                )
                                            }
                                        }
                                        if (idx < plan.chapters.lastIndex) {
                                            IconButton(
                                                onClick = { onMoveChapter(idx, 1) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    Icons.Default.ArrowDownward,
                                                    contentDescription = p10Label(isHindi, "नीचे ले जाएँ", "Move Down"),
                                                    tint = colors.textSecondary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onEditChapter(ch) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = p10Label(isHindi, "संपादित करें", "Edit Chapter"),
                                                tint = colors.primaryAccent
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteChapter(ch) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = p10Label(isHindi, "हटाएँ", "Delete Chapter"),
                                                tint = colors.negativeAmount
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
    }
}

@Composable
internal fun CurriculumProgressRowCard(
    row: CurriculumPlanProgress,
    isHindi: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("curriculum_dashboard_row_${row.plan.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProgressRing(
                    progress = (row.completedPercent / 100f).coerceIn(0f, 1f),
                    label = "${row.completedPercent}%",
                    size = 46.dp,
                    strokeWidth = 5.dp,
                    tone = paceStatusTone(row.paceStatus),
                    isHindi = isHindi
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Class ${row.plan.className} • ${row.plan.subjectName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (row.assignedTeacherNames.isNotEmpty()) {
                        Text(
                            text = row.assignedTeacherNames.joinToString(", "),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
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
            Text(
                text = p10Label(
                    isHindi,
                    "पूर्ण: ${row.completedPercent}% (${row.completedChapters}/${row.totalChapters}) • अपेक्षित: ${row.expectedPercent}% • विलंबित: ${row.overdueChapterCount}",
                    "Completed: ${row.completedPercent}% (${row.completedChapters}/${row.totalChapters}) • Expected: ${row.expectedPercent}% • Overdue: ${row.overdueChapterCount}"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
internal fun CurriculumPacePill(
    status: CurriculumPaceStatus,
    isHindi: Boolean
) {
    StatusChip(
        label = p10Label(isHindi, status.labelHi, status.labelEn),
        tone = paceStatusTone(status)
    )
}

@Composable
internal fun PaceMetricBadge(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(AppTheme.radii.sm),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        }
    }
}

@Composable
internal fun ChapterStatusIcon(status: ChapterStatus, isHindi: Boolean = false) {
    val colors = AppTheme.colors
    val (icon, tint) = when (status) {
        ChapterStatus.COMPLETED -> Icons.Default.CheckCircle to colors.positiveAmount
        ChapterStatus.IN_PROGRESS -> Icons.Default.PendingActions to colors.warningMoneyDue
        ChapterStatus.NOT_STARTED -> Icons.Default.RadioButtonUnchecked to colors.textSecondary
    }
    Icon(
        imageVector = icon,
        contentDescription = p10Label(isHindi, status.labelHi, status.labelEn),
        tint = tint,
        modifier = Modifier.size(22.dp)
    )
}

internal fun paceStatusTone(status: CurriculumPaceStatus): StatusTone = when (status) {
    CurriculumPaceStatus.ON_TRACK -> StatusTone.SUCCESS
    CurriculumPaceStatus.SLIGHTLY_BEHIND -> StatusTone.WARNING
    CurriculumPaceStatus.BEHIND -> StatusTone.ERROR
    CurriculumPaceStatus.NO_PLAN -> StatusTone.NEUTRAL
}

internal fun chapterStatusTone(status: ChapterStatus): StatusTone = when (status) {
    ChapterStatus.COMPLETED -> StatusTone.SUCCESS
    ChapterStatus.IN_PROGRESS -> StatusTone.WARNING
    ChapterStatus.NOT_STARTED -> StatusTone.NEUTRAL
}

internal fun paceColorFor(
    status: CurriculumPaceStatus,
    colors: com.example.ui.theme.AppSemanticColors
): Color = when (status) {
    CurriculumPaceStatus.ON_TRACK -> colors.positiveAmount
    CurriculumPaceStatus.SLIGHTLY_BEHIND -> colors.warningMoneyDue
    CurriculumPaceStatus.BEHIND -> colors.negativeAmount
    CurriculumPaceStatus.NO_PLAN -> colors.textSecondary
}

@Composable
fun TeacherCurriculumReminderHomeCard(
    reminders: TeacherCurriculumReminders,
    isHindi: Boolean,
    onOpenCurriculum: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!reminders.hasAny) return
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val hasOverdue = reminders.overdueChapters.isNotEmpty()

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCurriculum)
            .testTag("home_teacher_curriculum_reminder_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = if (hasOverdue) colors.warningMoneyDue else colors.primaryAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "सिलेबस अनुस्मारक (Syllabus)", "Syllabus Reminders"),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
                GlassButton(
                    text = p10Label(isHindi, "खोलें", "Open"),
                    onClick = onOpenCurriculum,
                    variant = GlassButtonVariant.Text,
                    modifier = Modifier.testTag("home_teacher_curriculum_open_btn")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                PaceMetricBadge(
                    label = p10Label(isHindi, "इस सप्ताह", "This week"),
                    count = reminders.thisWeekChapters.size,
                    color = colors.primaryAccent
                )
                PaceMetricBadge(
                    label = p10Label(isHindi, "विलंबित", "Overdue"),
                    count = reminders.overdueChapters.size,
                    color = if (hasOverdue) colors.negativeAmount else colors.textSecondary
                )
            }

            val previewItems = (reminders.overdueChapters.take(2) + reminders.thisWeekChapters.take(2)).take(3)
            previewItems.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${item.className} ${item.subjectName}: ${item.chapter.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (item.isOverdue) {
                            p10Label(isHindi, "${item.daysOverdue} दिन शेष", "${item.daysOverdue}d overdue")
                        } else {
                            item.chapter.plannedEndDate.ifBlank { item.chapter.plannedStartDate }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isOverdue) colors.negativeAmount else colors.textSecondary,
                        modifier = Modifier.padding(start = spacing.sm)
                    )
                }
            }
        }
    }
}
