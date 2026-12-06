package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AppModule
import com.example.domain.ExamType
import com.example.domain.PendingMarksEngine
import com.example.domain.PendingMarksItem
import com.example.domain.WhatsAppMessageType
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme

@Composable
fun PendingMarksScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    onOpenMarksForItem: (PendingMarksItem) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val waController = rememberWhatsAppShareController(uiState)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val fontScale = LocalDensity.current.fontScale
    val isTeacherRestricted = uiState.isTeacherRestricted
    val canEditMarks = uiState.canEdit(AppModule.MARKS)

    var selectedSchoolDocId by remember { mutableStateOf("") }
    var selectedClassFilter by remember { mutableStateOf("") }
    var selectedExamFilter by remember { mutableStateOf<ExamType?>(null) }
    var selectedTeacherId by remember { mutableStateOf("") }

    val entityLookup = rememberEntityLookup(uiState)

    val allVisibleItems = remember(
        uiState.filter.session,
        uiState.multiSchoolPendingBundles,
        uiState.allStudents,
        uiState.allMarks,
        uiState.classAssignments,
        uiState.teachers,
        uiState.ownTeacherScope,
        isTeacherRestricted,
        entityLookup
    ) {
        uiState.computePendingMarksItems(forceOwnTeacherOnly = isTeacherRestricted).map { item ->
            if (item.responsibleTeacherId.isBlank()) {
                item
            } else {
                val resolvedTch = entityLookup.resolveTeacher(
                    teacherId = item.responsibleTeacherId,
                    storedName = item.responsibleTeacherName
                )
                item.copy(responsibleTeacherName = resolvedTch.displayNameWithStatus)
            }
        }
    }

    val filteredItems = remember(
        allVisibleItems,
        selectedSchoolDocId,
        selectedClassFilter,
        selectedExamFilter,
        selectedTeacherId
    ) {
        allVisibleItems.filter { item ->
            (selectedSchoolDocId.isBlank() || item.schoolDocId == selectedSchoolDocId) &&
                (selectedClassFilter.isBlank() || item.className.equals(selectedClassFilter, ignoreCase = true)) &&
                (selectedExamFilter == null || item.exam == selectedExamFilter) &&
                (selectedTeacherId.isBlank() || item.responsibleTeacherId == selectedTeacherId)
        }
    }

    val schoolOptions = remember(uiState.activeSchools, uiState.schoolDocIdByLongId) {
        listOf("" to "All Schools") + uiState.activeSchools.mapNotNull { sch ->
            uiState.schoolDocIdByLongId[sch.id]?.let { docId -> docId to sch.name }
        }
    }
    val classOptions = remember(allVisibleItems, selectedSchoolDocId) {
        val classes = allVisibleItems
            .filter { selectedSchoolDocId.isBlank() || it.schoolDocId == selectedSchoolDocId }
            .map { it.className }
            .distinct()
            .sorted()
        listOf("" to "All Classes") + classes.map { it to "Class $it" }
    }
    val teacherOptions = remember(allVisibleItems, uiState.teachers) {
        val fromItems = allVisibleItems
            .filter { it.responsibleTeacherId.isNotBlank() }
            .map { it.responsibleTeacherId to it.responsibleTeacherName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        listOf("" to "All Teachers") + fromItems
    }

    val totalMissingStudents = remember(filteredItems) { filteredItems.sumOf { it.missingStudents } }

    GlassBackdropCanvas(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = if (isTeacherRestricted) "My Pending Marks" else "Marks Pending List",
                subtitle = if (isTeacherRestricted) {
                    "Session ${uiState.filter.session} • Your assigned class-subjects only"
                } else {
                    "Session ${uiState.filter.session} • ${filteredItems.size} pending item(s)"
                },
                onNavigationClick = onBack,
                backTestTag = "pending_marks_back_button",
                applyStatusBarInsets = false
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("pending_marks_list"),
                contentPadding = PaddingValues(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item {
                    KeyNumberSummaryCard(
                        title = "Pending Marks Queue",
                        keyValue = "${filteredItems.size}",
                        keyLabel = "Subjects pending",
                        subtitle = "Session ${uiState.filter.session}",
                        leadingIcon = Icons.Default.AssignmentLate,
                        isWarning = filteredItems.isNotEmpty(),
                        keyColor = if (filteredItems.isNotEmpty()) colors.warningMoneyDue else colors.positiveAmount,
                        details = listOf(
                            SummaryDetailMetric("Missing entries", "$totalMissingStudents"),
                            SummaryDetailMetric("Total tracked", "${allVisibleItems.size}")
                        )
                    )
                }

                item {
                    CollapsibleGlassSection(
                        title = "Exam & Class Filters",
                        subtitle = selectedExamFilter?.label ?: "All Exams",
                        initiallyExpanded = true
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassChip(
                                    label = "All Exams (${allVisibleItems.size})",
                                    selected = selectedExamFilter == null,
                                    onClick = { selectedExamFilter = null },
                                    modifier = Modifier.testTag("pending_exam_ALL")
                                )
                                ExamType.entries.forEach { exam ->
                                    val count = allVisibleItems.count { it.exam == exam }
                                    GlassChip(
                                        label = "${exam.label} ($count)",
                                        selected = selectedExamFilter == exam,
                                        onClick = { selectedExamFilter = exam },
                                        modifier = Modifier.testTag("pending_exam_${exam.name}")
                                    )
                                }
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (schoolOptions.size > 2) {
                                            CompactDropdownSelector(
                                                label = "School",
                                                selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: "All Schools",
                                                options = schoolOptions.map { it.second },
                                                onSelect = { picked ->
                                                    selectedSchoolDocId = schoolOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                testTag = "pending_school_filter"
                                            )
                                        }
                                        CompactDropdownSelector(
                                            label = "Class",
                                            selectedValue = classOptions.firstOrNull { it.first == selectedClassFilter }?.second ?: "All Classes",
                                            options = classOptions.map { it.second },
                                            onSelect = { picked ->
                                                selectedClassFilter = classOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "pending_class_filter"
                                        )
                                        if (!isTeacherRestricted && teacherOptions.size > 1) {
                                            CompactDropdownSelector(
                                                label = "Teacher",
                                                selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: "All Teachers",
                                                options = teacherOptions.map { it.second },
                                                onSelect = { picked ->
                                                    selectedTeacherId = teacherOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                testTag = "pending_teacher_filter"
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (schoolOptions.size > 2) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                CompactDropdownSelector(
                                                    label = "School",
                                                    selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: "All Schools",
                                                    options = schoolOptions.map { it.second },
                                                    onSelect = { picked ->
                                                        selectedSchoolDocId = schoolOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                    },
                                                    testTag = "pending_school_filter"
                                                )
                                            }
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            CompactDropdownSelector(
                                                label = "Class",
                                                selectedValue = classOptions.firstOrNull { it.first == selectedClassFilter }?.second ?: "All Classes",
                                                options = classOptions.map { it.second },
                                                onSelect = { picked ->
                                                    selectedClassFilter = classOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                },
                                                testTag = "pending_class_filter"
                                            )
                                        }
                                        if (!isTeacherRestricted && teacherOptions.size > 1) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                CompactDropdownSelector(
                                                    label = "Teacher",
                                                    selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: "All Teachers",
                                                    options = teacherOptions.map { it.second },
                                                    onSelect = { picked ->
                                                        selectedTeacherId = teacherOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                    },
                                                    testTag = "pending_teacher_filter"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredItems.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.CheckCircle,
                            title = "No Pending Marks Found",
                            message = if (isTeacherRestricted) {
                                "All of your assigned subjects for the selected filter are complete."
                            } else {
                                "All marks for the selected school, class, exam, and teacher filter are complete."
                            }
                        )
                    }
                } else {
                    items(
                        items = filteredItems,
                        key = { "${it.schoolDocId}_${it.className}_${it.section}_${it.subjectName}_${it.exam.name}" }
                    ) { item ->
                        PendingMarksItemCard(
                            item = item,
                            showSchoolName = uiState.activeSchools.size > 1,
                            showRemindButton = !isTeacherRestricted,
                            canEnterMarks = canEditMarks,
                            onRemind = {
                                val reminderText = PendingMarksEngine.buildReminderWhatsAppText(item)
                                val teacherMobile = uiState.teachers
                                    .firstOrNull { it.id == item.responsibleTeacherId }
                                    ?.mobile
                                    .orEmpty()
                                waController.share(
                                    WhatsAppShareRequest(
                                        schoolDocId = item.schoolDocId,
                                        studentName = "${item.className}-${item.section} ${item.subjectName}",
                                        className = item.className,
                                        section = item.section,
                                        guardianName = item.responsibleTeacherName,
                                        rawMobile = teacherMobile,
                                        messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                        contextDetail = "pending_${item.exam.name}",
                                        initialMessage = reminderText,
                                        allowDirectShareWithoutPhone = true,
                                        promptSentConfirmation = false
                                    )
                                )
                            },
                            onEnterMarks = { onOpenMarksForItem(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingMarksItemCard(
    item: PendingMarksItem,
    showSchoolName: Boolean,
    showRemindButton: Boolean,
    canEnterMarks: Boolean,
    onRemind: () -> Unit,
    onEnterMarks: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val ratio = if (item.totalStudents > 0) {
        (item.enteredStudents.toFloat() / item.totalStudents.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val actions = remember(showRemindButton, canEnterMarks, item) {
        buildList {
            if (showRemindButton) {
                add(
                    AdaptiveActionItem(
                        id = "remind",
                        label = "Remind",
                        icon = Icons.Default.Share,
                        variant = GlassButtonVariant.Secondary,
                        onClick = onRemind,
                        testTag = "pending_remind_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}"
                    )
                )
            }
            if (canEnterMarks) {
                add(
                    AdaptiveActionItem(
                        id = "enter",
                        label = "Enter Marks",
                        icon = Icons.Default.EditNote,
                        variant = GlassButtonVariant.Primary,
                        onClick = onEnterMarks,
                        testTag = "pending_enter_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}"
                    )
                )
            }
        }
    }

    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("pending_item_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Class ${item.className}-${item.section} • ${item.subjectName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Teacher: ${item.responsibleTeacherName}")
                            if (showSchoolName) append(" • ${item.schoolName}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(radii.sm),
                    color = colors.warningMoneyDueContainer,
                    border = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = item.exam.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onWarningMoneyDue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${item.enteredStudents} of ${item.totalStudents} students entered",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent
                )
                Text(
                    text = "${item.missingStudents} pending",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.warningMoneyDue
                )
            }

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = colors.primaryAccent,
                trackColor = colors.solidSubtleSurface
            )

            if (actions.isNotEmpty()) {
                AdaptiveActionRow(
                    actions = actions,
                    collapseToOverflowWhenTight = false,
                    testTagPrefix = "pending_card_${item.className}_${item.section}"
                )
            }
        }
    }
}
