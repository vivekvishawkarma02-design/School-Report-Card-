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
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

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
    val isHindi = uiState.phase10HindiLabels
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
        listOf("" to p10Label(isHindi, "सभी स्कूल", "All Schools")) + uiState.activeSchools.mapNotNull { sch ->
            uiState.schoolDocIdByLongId[sch.id]?.let { docId -> docId to sch.name }
        }
    }
    val classOptions = remember(allVisibleItems, selectedSchoolDocId, isHindi) {
        val classes = allVisibleItems
            .filter { selectedSchoolDocId.isBlank() || it.schoolDocId == selectedSchoolDocId }
            .map { it.className }
            .distinct()
            .sorted()
        listOf("" to p10Label(isHindi, "सभी कक्षाएँ", "All Classes")) + classes.map { it to p10Fmt(isHindi, "कक्षा {0}", "Class {0}", it) }
    }
    val teacherOptions = remember(allVisibleItems, uiState.teachers, isHindi) {
        val fromItems = allVisibleItems
            .filter { it.responsibleTeacherId.isNotBlank() }
            .map { it.responsibleTeacherId to it.responsibleTeacherName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        listOf("" to p10Label(isHindi, "सभी शिक्षक", "All Teachers")) + fromItems
    }

    val totalMissingStudents = remember(filteredItems) { filteredItems.sumOf { it.missingStudents } }
    val scrollBottomPadding = rememberScrollBottomPadding()

    GlassBackdropCanvas(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = if (isTeacherRestricted) {
                    p10Label(isHindi, "मेरे बाकी अंक", "My Pending Marks")
                } else {
                    p10Label(isHindi, "बाकी अंक सूची", "Marks Pending List")
                },
                subtitle = if (isTeacherRestricted) {
                    suiteUiFmt(isHindi, "सत्र {0} • केवल आपके असाइन विषय", "Session {0} • Your assigned class-subjects only", uiState.filter.session)
                } else {
                    suiteUiFmt(isHindi, "सत्र {0} • {1} विषय बाकी", "Session {0} • {1} pending item(s)", uiState.filter.session, filteredItems.size)
                },
                onNavigationClick = onBack,
                backTestTag = "pending_marks_back_button",
                applyStatusBarInsets = false
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("pending_marks_list"),
                contentPadding = PaddingValues(
                    start = DesignTokens.Spacing.lg,
                    end = DesignTokens.Spacing.lg,
                    top = DesignTokens.Spacing.md,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                item {
                    KeyNumberSummaryCard(
                        title = p10Label(isHindi, "बाकी अंक कतार", "Pending Marks Queue"),
                        keyValue = "${filteredItems.size}",
                        keyLabel = p10Label(isHindi, "विषय बाकी", "Subjects pending"),
                        subtitle = suiteUiFmt(isHindi, "सत्र {0}", "Session {0}", uiState.filter.session),
                        leadingIcon = Icons.Default.AssignmentLate,
                        isWarning = filteredItems.isNotEmpty(),
                        keyColor = if (filteredItems.isNotEmpty()) colors.warningMoneyDue else colors.positiveAmount,
                        details = listOf(
                            SummaryDetailMetric(p10Label(isHindi, "बाकी प्रविष्टियाँ", "Missing entries"), "$totalMissingStudents"),
                            SummaryDetailMetric(p10Label(isHindi, "कुल विषय", "Total tracked"), "${allVisibleItems.size}")
                        )
                    )
                }

                item {
                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "परीक्षा व कक्षा फ़िल्टर", "Exam & Class Filters"),
                        subtitle = selectedExamFilter?.label ?: p10Label(isHindi, "सभी परीक्षाएँ", "All Exams"),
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
                                    label = p10Fmt(isHindi, "सभी परीक्षाएँ ({0})", "All Exams ({0})", allVisibleItems.size),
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
                                                label = p10Label(isHindi, "स्कूल", "School"),
                                                selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: p10Label(isHindi, "सभी स्कूल", "All Schools"),
                                                options = schoolOptions.map { it.second },
                                                onSelect = { picked ->
                                                    selectedSchoolDocId = schoolOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                testTag = "pending_school_filter"
                                            )
                                        }
                                        CompactDropdownSelector(
                                            label = p10Label(isHindi, "कक्षा", "Class"),
                                            selectedValue = classOptions.firstOrNull { it.first == selectedClassFilter }?.second ?: p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
                                            options = classOptions.map { it.second },
                                            onSelect = { picked ->
                                                selectedClassFilter = classOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "pending_class_filter"
                                        )
                                        if (!isTeacherRestricted && teacherOptions.size > 1) {
                                            CompactDropdownSelector(
                                                label = p10Label(isHindi, "शिक्षक", "Teacher"),
                                                selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: p10Label(isHindi, "सभी शिक्षक", "All Teachers"),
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
                                                    label = p10Label(isHindi, "स्कूल", "School"),
                                                    selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: p10Label(isHindi, "सभी स्कूल", "All Schools"),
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
                                                label = p10Label(isHindi, "कक्षा", "Class"),
                                                selectedValue = classOptions.firstOrNull { it.first == selectedClassFilter }?.second ?: p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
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
                                                    label = p10Label(isHindi, "शिक्षक", "Teacher"),
                                                    selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: p10Label(isHindi, "सभी शिक्षक", "All Teachers"),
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
                            title = p10Label(isHindi, "कोई बाकी अंक नहीं मिले", "No Pending Marks Found"),
                            message = if (isTeacherRestricted) {
                                p10Label(
                                    isHindi,
                                    "चयनित फ़िल्टर के आपके सभी असाइन विषयों के अंक पूरे हो चुके हैं।",
                                    "All of your assigned subjects for the selected filter are complete."
                                )
                            } else {
                                p10Label(
                                    isHindi,
                                    "चयनित स्कूल, कक्षा, परीक्षा और शिक्षक के सभी अंक पूरे हो चुके हैं।",
                                    "All marks for the selected school, class, exam, and teacher filter are complete."
                                )
                            },
                            isHindi = isHindi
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
                            isHindi = isHindi,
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
internal fun PendingMarksItemCard(
    item: PendingMarksItem,
    showSchoolName: Boolean,
    showRemindButton: Boolean,
    canEnterMarks: Boolean,
    onRemind: () -> Unit,
    onEnterMarks: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val ratio = if (item.totalStudents > 0) {
        (item.enteredStudents.toFloat() / item.totalStudents.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val actions = remember(showRemindButton, canEnterMarks, item, isHindi) {
        buildList {
            if (showRemindButton) {
                add(
                    AdaptiveActionItem(
                        id = "remind",
                        label = p10Label(isHindi, "याद दिलाएँ", "Remind"),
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
                        label = p10Label(isHindi, "अंक दर्ज करें", "Enter Marks"),
                        icon = Icons.Default.EditNote,
                        variant = GlassButtonVariant.Primary,
                        onClick = onEnterMarks,
                        testTag = "pending_enter_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}"
                    )
                )
            }
        }
    }

    InfoCard(
        modifier = Modifier.testTag("pending_item_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p10Fmt(isHindi, "कक्षा {0}-{1} • {2}", "Class {0}-{1} • {2}", item.className, item.section, item.subjectName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(p10Fmt(isHindi, "शिक्षक: {0}", "Teacher: {0}", item.responsibleTeacherName))
                        if (showSchoolName) append(" • ${item.schoolName}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusChip(
                text = item.exam.label,
                tone = StatusMessageTone.WARNING,
                cornerRadius = radii.sm,
                modifier = Modifier.testTag("pending_exam_chip_${item.className}_${item.section}_${item.subjectName}_${item.exam.name}")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = p10Fmt(isHindi, "{0} में से {1} छात्रों के अंक दर्ज", "{1} of {0} students entered", item.totalStudents, item.enteredStudents),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryAccent
            )
            Text(
                text = p10Fmt(isHindi, "{0} लंबित", "{0} pending", item.missingStudents),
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
                .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.xs)),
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
