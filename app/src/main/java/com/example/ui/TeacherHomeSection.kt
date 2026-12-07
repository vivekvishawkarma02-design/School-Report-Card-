package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AppModule
import com.example.domain.DayOfWeekCode
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MyDayPeriodItem
import com.example.domain.PendingMarksItem
import com.example.domain.TeacherMyDaySummary
import com.example.domain.TeacherSetupValidator
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AbsentAmberContainer
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.ui.theme.FailRedContainer
import com.example.ui.theme.PassGreen
import com.example.ui.theme.PassGreenContainer

/**
 * "My Day" home card for any member linked to a Teacher profile.
 * Shows:
 * - Today's timetable (times, class, subject, school)
 * - Today's substitutions assigned to this teacher
 * - Interactive Weekly Timetable switcher (Mon–Sat)
 * - Class Teacher section quick-jump (Co-Scholastic & Attendance)
 * - Own Pending Marks tasks with 1-tap jump to Marks Entry
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherMyDayHomeCard(
    uiState: SchoolUiState,
    onOpenTimetable: () -> Unit,
    onOpenPendingMarks: () -> Unit,
    onOpenMarksForItem: (PendingMarksItem) -> Unit,
    onOpenCoScholasticForSection: (schoolDocId: String, className: String, section: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayIso = remember { LeaveSubDateUtils.todayIsoDate() }
    val summary: TeacherMyDaySummary = remember(
        todayIso,
        uiState.filter.session,
        uiState.teachers,
        uiState.ownLinkedTeacher,
        uiState.ownTeacherScope,
        uiState.activeSessionTimetableCells,
        uiState.substitutions,
        uiState.effectivePeriodStructuresBySchool,
        uiState.schoolNamesByDocId,
        uiState.multiSchoolPendingBundles,
        uiState.allStudents,
        uiState.allMarks,
        uiState.classAssignments
    ) {
        uiState.buildTeacherMyDay(todayIso) ?: return@remember null
    } ?: return

    var showWeeklySchedule by remember { mutableStateOf(false) }
    var selectedWeekDay by remember(summary.dayOfWeek) { mutableStateOf(summary.dayOfWeek) }
    val isMultiSchoolTeacher = uiState.schools.size > 1
    val canViewMarks = uiState.canView(AppModule.MARKS)
    val canViewTimetable = uiState.canView(AppModule.TIMETABLE)
    val canViewCoScholastic = uiState.canView(AppModule.CO_SCHOLASTIC)
    val fontScale = LocalDensity.current.fontScale
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("teacher_my_day_card"),
        intensity = GlassIntensity.Prominent
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header — stacks action below title on narrow/large-font displays
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                val headerLeading: @Composable (Modifier) -> Unit = { leadMod ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = leadMod
                    ) {
                        Surface(
                            shape = RoundedCornerShape(radii.sm),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Today,
                                    contentDescription = "My Day",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = "My Day • ${summary.dayOfWeek.fullLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = "${summary.teacher.name}  •  ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(summary.dateIso)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (isTight || !canViewTimetable) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        headerLeading(Modifier.fillMaxWidth())
                        if (canViewTimetable) {
                            GlassButton(
                                text = "Full View",
                                onClick = onOpenTimetable,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Filled.CalendarMonth,
                                modifier = Modifier.testTag("my_day_open_timetable_button")
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        headerLeading(Modifier.weight(1f))
                        GlassButton(
                            text = "Full View",
                            onClick = onOpenTimetable,
                            variant = GlassButtonVariant.Text,
                            leadingIcon = Icons.Filled.CalendarMonth,
                            modifier = Modifier.testTag("my_day_open_timetable_button")
                        )
                    }
                }
            }

            // Quick KPI Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MyDayMetricPill(
                    label = "Today",
                    value = "${summary.todayRegularPeriods.size} period(s)",
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer
                )
                MyDayMetricPill(
                    label = "Substitutions",
                    value = "${summary.todaySubstitutions.size} today",
                    container = if (summary.todaySubstitutions.isNotEmpty()) AbsentAmberContainer else MaterialTheme.colorScheme.surfaceVariant,
                    content = if (summary.todaySubstitutions.isNotEmpty()) Color(0xFF4E2D00) else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (canViewMarks) {
                    MyDayMetricPill(
                        label = "Pending Marks",
                        value = "${summary.pendingMarksTasks.size} task(s)",
                        container = if (summary.pendingMarksTasks.isNotEmpty()) FailRedContainer else PassGreenContainer,
                        content = if (summary.pendingMarksTasks.isNotEmpty()) FailRed else PassGreen
                    )
                }
            }

            // 1. Today's Substitutions Assigned to Me
            if (summary.todaySubstitutions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(radii.md),
                    color = AbsentAmberContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("my_day_substitutions_section")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = "Substitutions",
                                tint = AbsentAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            AdaptiveTitleText(
                                text = "Today's Substitutions Assigned to You (${summary.todaySubstitutions.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF4E2D00)
                            )
                        }
                        summary.todaySubstitutions.forEach { sub ->
                            MyDayPeriodRow(item = sub, showSchool = isMultiSchoolTeacher)
                        }
                    }
                }
            }

            // 2. Today's Timetable / Weekly Timetable Switcher
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    val title = if (showWeeklySchedule) "Weekly Timetable" else "Today's Timetable"
                    val toggleRow: @Composable () -> Unit = {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                label = "Today",
                                selected = !showWeeklySchedule,
                                onClick = { showWeeklySchedule = false },
                                modifier = Modifier.testTag("my_day_toggle_today")
                            )
                            GlassChip(
                                label = "Weekly",
                                selected = showWeeklySchedule,
                                onClick = { showWeeklySchedule = true },
                                modifier = Modifier.testTag("my_day_toggle_weekly")
                            )
                        }
                    }
                    if (isTight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdaptiveTitleText(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            toggleRow()
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AdaptiveTitleText(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            toggleRow()
                        }
                    }
                }

                if (showWeeklySchedule) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DayOfWeekCode.entries.filter { it != DayOfWeekCode.SUN }.forEach { day ->
                            val count = summary.weeklyPeriodsByDay[day].orEmpty().size
                            GlassChip(
                                label = "${day.shortLabel} ($count)",
                                selected = selectedWeekDay == day,
                                onClick = { selectedWeekDay = day },
                                modifier = Modifier.testTag("my_day_week_${day.wireValue}")
                            )
                        }
                    }
                }

                val periodsToDisplay = if (showWeeklySchedule) {
                    summary.weeklyPeriodsByDay[selectedWeekDay].orEmpty()
                } else {
                    summary.todayRegularPeriods
                }

                if (periodsToDisplay.isEmpty()) {
                    GlassSurface(
                        shape = RoundedCornerShape(radii.sm),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (showWeeklySchedule) {
                                "No regular periods scheduled on ${selectedWeekDay.fullLabel}."
                            } else {
                                "No regular periods scheduled for today (${summary.dayOfWeek.fullLabel})."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        periodsToDisplay.forEach { period ->
                            MyDayPeriodRow(item = period, showSchool = isMultiSchoolTeacher)
                        }
                    }
                }
            }

            // 3. Class Teacher Sections (if any)
            if (summary.classTeacherSections.isNotEmpty() && canViewCoScholastic) {
                HorizontalDivider(color = colors.solidBorder)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdaptiveTitleText(
                        text = "My Class Teacher Section(s)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        summary.classTeacherSections.forEach { (schId, cls, sec) ->
                            GlassButton(
                                text = "Class $cls-$sec • Co-Scholastic & Att.",
                                onClick = { onOpenCoScholasticForSection(schId, cls, sec) },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Filled.FactCheck,
                                modifier = Modifier.testTag("my_day_ct_section_${cls}_$sec")
                            )
                        }
                    }
                }
            }

            // 4. My Pending Marks Tasks
            if (canViewMarks) {
                HorizontalDivider(color = colors.solidBorder)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    val pendingTitle = "My Pending Marks (${summary.pendingMarksTasks.size})"
                    if (isTight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AdaptiveTitleText(
                                text = pendingTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            GlassButton(
                                text = "View All",
                                onClick = onOpenPendingMarks,
                                variant = GlassButtonVariant.Text,
                                modifier = Modifier.testTag("my_day_view_all_pending_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AdaptiveTitleText(
                                text = pendingTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = "View All",
                                onClick = onOpenPendingMarks,
                                variant = GlassButtonVariant.Text,
                                modifier = Modifier.testTag("my_day_view_all_pending_button")
                            )
                        }
                    }
                }

                if (summary.pendingMarksTasks.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(radii.sm),
                        color = PassGreenContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = PassGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = "All assigned class-subject marks are up to date!",
                                style = MaterialTheme.typography.bodySmall,
                                color = PassGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        summary.pendingMarksTasks.take(4).forEach { item ->
                            GlassSurface(
                                shape = RoundedCornerShape(radii.sm),
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .minimumInteractiveComponentSize()
                                    .clickable { onOpenMarksForItem(item) }
                                    .testTag("my_day_pending_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EditNote,
                                        contentDescription = "Enter marks",
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        AdaptiveTitleText(
                                            text = "Class ${item.className}-${item.section} • ${item.subjectName} (${item.exam.label})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${item.enteredStudents} of ${item.totalStudents} entered" +
                                                if (isMultiSchoolTeacher) " • ${item.schoolName}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(
                                        text = "Enter",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        if (summary.pendingMarksTasks.size > 4) {
                            Text(
                                text = "+${summary.pendingMarksTasks.size - 4} more pending task(s). Tap View All to filter.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyDayPeriodRow(
    item: MyDayPeriodItem,
    showSchool: Boolean
) {
    val timeText = "${TeacherSetupValidator.formatMinutes(item.startMinutes)}–${TeacherSetupValidator.formatMinutes(item.endMinutes)}"
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    Surface(
        shape = RoundedCornerShape(radii.sm),
        color = if (item.isSubstitution) MaterialTheme.colorScheme.surface else colors.glassTintSubtle,
        border = BorderStroke(
            1.dp,
            if (item.isSubstitution) AbsentAmber.copy(alpha = 0.5f) else colors.glassSubtleBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = if (item.isSubstitution) AbsentAmber else colors.primaryAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = item.slotLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = "Class ${item.className}-${item.section}  •  ${item.subjectName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                val subtitle = buildString {
                    if (showSchool) append(item.schoolName)
                    if (item.isSubstitution && item.replacingTeacherName.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append("Covering for ${item.replacingTeacherName}")
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.isSubstitution) AbsentAmber else colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MyDayMetricPill(
    label: String,
    value: String,
    container: Color,
    content: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = content.copy(alpha = 0.8f),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = content,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Admin / Operator Home Pending Summary Tile showing incomplete marks counts per exam
 * (UT1, UT2, Half-Yearly, Annual) with 1-tap navigation to the full Marks Pending List.
 */
@Composable
fun AdminPendingMarksSummaryCard(
    uiState: SchoolUiState,
    onOpenPendingMarks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val examSummaries = remember(
        uiState.filter.session,
        uiState.multiSchoolPendingBundles,
        uiState.allStudents,
        uiState.allMarks,
        uiState.classAssignments,
        uiState.teachers
    ) {
        uiState.pendingMarksExamSummaries()
    }
    val totalPendingTasks = remember(examSummaries) { examSummaries.sumOf { it.pendingTaskCount } }
    val fontScale = LocalDensity.current.fontScale
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_pending_marks_summary_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.AssignmentLate,
                    contentDescription = "Pending marks summary",
                    tint = if (totalPendingTasks > 0) AbsentAmber else PassGreen,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = "Marks Pending by Exam",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    Text(
                        text = if (totalPendingTasks > 0) {
                            "$totalPendingTasks incomplete class-subject mark sheet(s) across ${uiState.filter.session}"
                        } else {
                            "All exam marks entered for ${uiState.filter.session}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            // 2x2 grid on narrow or large-font displays; 4-up row on wider displays
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                val columns = if (isTight) 2 else examSummaries.size.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    examSummaries.chunked(columns).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { sum ->
                                val hasPending = sum.pendingTaskCount > 0
                                Surface(
                                    shape = RoundedCornerShape(radii.sm),
                                    color = if (hasPending) AbsentAmberContainer else PassGreenContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onOpenPendingMarks)
                                        .testTag("admin_pending_tile_${sum.exam.name}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = sum.exam.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hasPending) Color(0xFF4E2D00) else PassGreen,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = sum.pendingTaskCount.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hasPending) AbsentAmber else PassGreen,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            if (rowItems.size < columns) {
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            GlassButton(
                text = "Open Marks Pending List & Reminders",
                onClick = onOpenPendingMarks,
                variant = GlassButtonVariant.Primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_open_pending_marks_button")
            )
        }
    }
}

/**
 * "My Exam Duties" card shown on Teacher Home whenever this teacher has
 * invigilator duties assigned (works even if the teacher does not have Exams module access).
 */
@Composable
fun TeacherMyExamDutiesHomeCard(
    duties: List<com.example.domain.ExamInvigilatorDutyRecord>,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (duties.isEmpty()) return
    val todayIso = remember { LeaveSubDateUtils.todayIsoDate() }
    val upcoming = remember(duties, todayIso) {
        duties.filter { it.dateIso >= todayIso }.ifEmpty { duties }.take(8)
    }
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("teacher_my_exam_duties_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AssignmentInd,
                    contentDescription = "My exam duties",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "मेरी परीक्षा ड्यूटी (My Exam Duties)", "My Exam Duties"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "कुल ${duties.size} कक्ष निरीक्षक ड्यूटी आवंटित",
                            "${duties.size} invigilator duty slot(s) assigned"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            HorizontalDivider(color = colors.solidBorder)
            upcoming.forEach { d ->
                val isToday = d.dateIso == todayIso
                Surface(
                    shape = RoundedCornerShape(radii.sm),
                    color = if (isToday) AbsentAmberContainer.copy(alpha = 0.7f) else colors.glassTintSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(d.dateIso)} • ${d.startTime}-${d.endTime}" + if (isToday) " (TODAY)" else "",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isToday) Color(0xFF4E2D00) else colors.primaryAccent
                            )
                            Text(
                                text = "${d.examTitle} — ${d.roomName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
