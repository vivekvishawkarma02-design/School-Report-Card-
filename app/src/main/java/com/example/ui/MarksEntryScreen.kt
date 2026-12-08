package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.ExamType
import com.example.domain.MarkComponent
import com.example.domain.MarkValidationResult
import com.example.domain.ReportCalculations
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
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.theme.AppTheme

private enum class MarksEntryMode(val label: String) {
    CLASS_GRID("Class Grid"),
    SINGLE_STUDENT("One Student")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarksEntryScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onNavigateToStudents: () -> Unit,
    onNavigateToPendingMarks: () -> Unit = {},
    initialJumpExam: ExamType? = null,
    initialJumpSubject: String? = null,
    onJumpConsumed: () -> Unit = {},
    onOpenStudentProfile: (StudentEntity) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale

    var selectedExam by remember { mutableStateOf(initialJumpExam ?: ExamType.HALF_YEARLY) }
    var entryMode by remember { mutableStateOf(MarksEntryMode.CLASS_GRID) }
    var showMarksCsvDialog by remember { mutableStateOf(false) }
    var showMarksHistoryDialog by remember { mutableStateOf(false) }
    val canEditMarksModule = uiState.canEdit(AppModule.MARKS)
    val isTeacherRestricted = uiState.isTeacherRestricted

    val allowedClasses = remember(
        uiState.activeSchoolDocId,
        uiState.activeSchoolClassNames,
        uiState.currentMember,
        uiState.ownTeacherScope,
        uiState.classAssignments,
        uiState.teachers
    ) {
        uiState.allowedClassesForMarks()
    }
    val activeClassName = if (isTeacherRestricted) {
        allowedClasses.firstOrNull { it.equals(uiState.effectiveClassName, ignoreCase = true) }
            ?: allowedClasses.firstOrNull().orEmpty()
    } else {
        uiState.effectiveClassName
    }
    LaunchedEffect(isTeacherRestricted, allowedClasses, uiState.effectiveClassName) {
        if (isTeacherRestricted && allowedClasses.isNotEmpty() &&
            allowedClasses.none { it.equals(uiState.effectiveClassName, ignoreCase = true) }
        ) {
            viewModel?.selectClass(allowedClasses.first())
        }
    }

    val allowedSections = remember(
        uiState.activeSchoolDocId,
        activeClassName,
        uiState.availableSections,
        uiState.currentMember,
        uiState.ownTeacherScope,
        uiState.classAssignments,
        uiState.teachers
    ) {
        if (activeClassName.isBlank()) emptyList()
        else uiState.allowedSectionsForMarks(activeClassName)
    }
    LaunchedEffect(isTeacherRestricted, allowedSections, uiState.filter.section) {
        if (isTeacherRestricted && allowedSections.isNotEmpty() &&
            allowedSections.none { it.equals(uiState.filter.section, ignoreCase = true) }
        ) {
            viewModel?.selectSection(allowedSections.first())
        }
    }

    val subjects = remember(
        uiState.activeSchool.id,
        uiState.activeSchoolDocId,
        activeClassName,
        uiState.filter.section,
        uiState.subjects,
        uiState.schoolClasses,
        uiState.currentMember,
        uiState.ownTeacherScope,
        uiState.classAssignments,
        uiState.teachers
    ) {
        if (activeClassName.isBlank()) emptyList()
        else uiState.allowedSubjectsForMarks(activeClassName, uiState.filter.section)
    }
    var selectedSubject by remember { mutableStateOf(initialJumpSubject ?: subjects.firstOrNull().orEmpty()) }

    LaunchedEffect(initialJumpExam, initialJumpSubject, subjects) {
        if (initialJumpExam != null) {
            selectedExam = initialJumpExam
        }
        if (!initialJumpSubject.isNullOrBlank() && subjects.any { it.equals(initialJumpSubject, ignoreCase = true) }) {
            selectedSubject = subjects.first { it.equals(initialJumpSubject, ignoreCase = true) }
            onJumpConsumed()
        } else if (initialJumpExam != null && initialJumpSubject == null) {
            onJumpConsumed()
        }
    }

    LaunchedEffect(subjects) {
        if (selectedSubject !in subjects) {
            selectedSubject = subjects.firstOrNull().orEmpty()
        }
    }

    val isSelectedExamOpen = uiState.isExamOpenForCurrentSchool(selectedExam)
    val activeComponents = remember(selectedExam) {
        MarkComponent.componentsForExam(selectedExam)
    }
    val students = uiState.filteredStudents
    val selectedStudent = uiState.selectedStudent

    val cellErrors = remember { mutableStateMapOf<String, String>() }
    val invalidDrafts = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(uiState.filter, selectedExam, selectedSubject, entryMode) {
        cellErrors.clear()
        invalidDrafts.clear()
    }

    val topActions = remember(uiState.isAdmin, canEditMarksModule, uiState.lastMarkUndo) {
        buildList {
            add(
                AdaptiveActionItem(
                    id = "pending",
                    label = "Pending",
                    icon = Icons.Default.AssignmentLate,
                    variant = GlassButtonVariant.Secondary,
                    onClick = onNavigateToPendingMarks,
                    testTag = "marks_pending_shortcut_button"
                )
            )
            if (uiState.isAdmin) {
                add(
                    AdaptiveActionItem(
                        id = "history",
                        label = "History",
                        icon = Icons.Default.History,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { showMarksHistoryDialog = true },
                        testTag = "marks_history_button"
                    )
                )
            }
            if (canEditMarksModule && uiState.lastMarkUndo != null) {
                add(
                    AdaptiveActionItem(
                        id = "undo",
                        label = "Undo",
                        icon = Icons.AutoMirrored.Filled.Undo,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { viewModel?.undoLastMarkEdit() },
                        testTag = "undo_mark_button"
                    )
                )
            }
            if (canEditMarksModule) {
                add(
                    AdaptiveActionItem(
                        id = "csv",
                        label = "CSV",
                        icon = Icons.Default.UploadFile,
                        variant = GlassButtonVariant.Primary,
                        onClick = { showMarksCsvDialog = true },
                        testTag = "import_marks_csv_button"
                    )
                )
            }
        }
    }

    GlassBackdropCanvas(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = if (canEditMarksModule) "Enter Marks" else "Marks (View Only)",
                subtitle = "${uiState.activeSchool.name} • IA (10) + UT (30) + Exam (60)",
                onNavigationClick = onBack,
                backTestTag = "marks_back_button",
                applyStatusBarInsets = false
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item {
                    AdaptiveActionRow(
                        actions = topActions,
                        collapseToOverflowWhenTight = false,
                        testTagPrefix = "marks_header"
                    )
                }

                item {
                    CollapsibleGlassSection(
                        title = "Class, Exam & Entry Mode",
                        subtitle = "${selectedExam.label} • ${entryMode.label}",
                        initiallyExpanded = true
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            if (isTeacherRestricted) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompactDropdownSelector(
                                        label = "Session",
                                        selectedValue = uiState.filter.session,
                                        options = uiState.settings.sessionsList(),
                                        onSelect = { viewModel?.selectSession(it) },
                                        modifier = Modifier.weight(1.2f),
                                        testTag = "picker_session"
                                    )
                                    CompactDropdownSelector(
                                        label = "My Classes (${allowedClasses.size})",
                                        selectedValue = activeClassName.ifBlank { "None" },
                                        options = allowedClasses.ifEmpty { listOf("None") },
                                        onSelect = { picked -> if (picked != "None") viewModel?.selectClass(picked) },
                                        modifier = Modifier.weight(1f),
                                        testTag = "picker_class"
                                    )
                                    CompactDropdownSelector(
                                        label = "Sec",
                                        selectedValue = uiState.filter.section,
                                        options = allowedSections.ifEmpty { listOf(uiState.filter.section) },
                                        onSelect = { viewModel?.selectSection(it) },
                                        modifier = Modifier.weight(0.75f),
                                        testTag = "picker_section"
                                    )
                                }
                            } else {
                                SessionClassSectionBar(
                                    uiState = uiState,
                                    onSessionSelected = { viewModel?.selectSession(it) },
                                    onClassSelected = { viewModel?.selectClass(it) },
                                    onSectionSelected = { viewModel?.selectSection(it) }
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExamType.entries.forEach { exam ->
                                    val openForMe = uiState.isExamOpenForCurrentSchool(exam)
                                    GlassChip(
                                        label = if (isTeacherRestricted && !openForMe) "${exam.label} (Closed)" else exam.label,
                                        selected = selectedExam == exam,
                                        onClick = { selectedExam = exam },
                                        leadingIcon = if (isTeacherRestricted && !openForMe) Icons.Default.Lock else null,
                                        isWarning = isTeacherRestricted && !openForMe,
                                        modifier = Modifier.testTag("exam_chip_${exam.name}")
                                    )
                                }
                            }

                            if (isTeacherRestricted && !isSelectedExamOpen) {
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.md),
                                    intensity = GlassIntensity.Subtle,
                                    tintOverride = colors.warningMoneyDueContainer,
                                    borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("marks_exam_closed_banner")
                                ) {
                                    Text(
                                        text = "${selectedExam.label} is currently closed for teacher marks entry by the school Owner (view-only).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                                    )
                                }
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                                if (tight) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            MarksEntryMode.entries.forEach { mode ->
                                                GlassChip(
                                                    label = mode.label,
                                                    selected = entryMode == mode,
                                                    onClick = { entryMode = mode },
                                                    modifier = Modifier.testTag("mode_${mode.name}")
                                                )
                                            }
                                        }
                                        MarksSubjectOrStudentPicker(
                                            entryMode = entryMode,
                                            subjects = subjects,
                                            selectedSubject = selectedSubject,
                                            onSubjectSelected = { selectedSubject = it },
                                            students = students,
                                            selectedStudent = selectedStudent,
                                            onStudentSelected = { viewModel?.selectStudent(it) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            MarksEntryMode.entries.forEach { mode ->
                                                GlassChip(
                                                    label = mode.label,
                                                    selected = entryMode == mode,
                                                    onClick = { entryMode = mode },
                                                    modifier = Modifier.testTag("mode_${mode.name}")
                                                )
                                            }
                                        }
                                        MarksSubjectOrStudentPicker(
                                            entryMode = entryMode,
                                            subjects = subjects,
                                            selectedSubject = selectedSubject,
                                            onSubjectSelected = { selectedSubject = it },
                                            students = students,
                                            selectedStudent = selectedStudent,
                                            onStudentSelected = { viewModel?.selectStudent(it) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isTeacherRestricted && (allowedClasses.isEmpty() || subjects.isEmpty())) {
                    item {
                        EmptyState(
                            icon = Icons.Default.Lock,
                            title = "No assigned subjects in ${uiState.activeSchool.name}",
                            message = "You can only enter marks for class-section-subject combinations assigned to you in Teachers & Assignments. Ask your school Owner to link your teacher profile and assign your subjects."
                        )
                    }
                } else if (students.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.EditNote,
                            title = "No students to enter marks for",
                            message = "Add students in Class $activeClassName-${uiState.filter.section} first.",
                            actionLabel = if (uiState.canView(AppModule.STUDENTS)) "Go to Students" else null,
                            onAction = if (uiState.canView(AppModule.STUDENTS)) onNavigateToStudents else null
                        )
                    }
                } else if (entryMode == MarksEntryMode.CLASS_GRID) {
                    val maxSum = activeComponents.sumOf { it.maxMarks }
                    item {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = colors.primaryAccent.copy(alpha = 0.12f),
                            borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.30f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$selectedSubject • ${activeComponents.joinToString(" + ") { "${it.shortLabel} (${it.maxMarks})" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Max $maxSum",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                    }

                    itemsIndexed(students, key = { _, st -> st.id }) { _, student ->
                        ClassMarkStudentCard(
                            student = student,
                            subjectName = selectedSubject,
                            components = activeComponents,
                            maxSum = maxSum,
                            uiState = uiState,
                            cellErrors = cellErrors,
                            invalidDrafts = invalidDrafts,
                            onSaveCell = { comp, text ->
                                val cellKey = "${student.id}_${selectedSubject}_${comp.key}"
                                val res = viewModel?.saveMark(student, selectedSubject, comp, text)
                                    ?: MarkValidationResult.Valid("")
                                when (res) {
                                    is MarkValidationResult.Valid -> {
                                        cellErrors.remove(cellKey)
                                        invalidDrafts.remove(cellKey)
                                    }
                                    is MarkValidationResult.Invalid -> {
                                        cellErrors[cellKey] = res.message
                                        invalidDrafts[cellKey] = text
                                    }
                                }
                            },
                            onOpenStudentProfile = { onOpenStudentProfile(student) }
                        )
                    }
                } else if (selectedStudent != null) {
                    val stMarks = uiState.marksMapForStudent(selectedStudent.id)
                    val maxPerSub = activeComponents.sumOf { it.maxMarks }
                    val grandMax = maxPerSub * subjects.size
                    val grandObt = subjects.sumOf { sub ->
                        activeComponents.sumOf { comp -> ReportCalculations.numericMarkValue(stMarks[sub to comp.key]) }
                    }
                    val grandPct = ReportCalculations.calculatePercentage(grandObt, grandMax.toDouble())

                    item {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = colors.primaryAccent.copy(alpha = 0.12f),
                            borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.30f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { onOpenStudentProfile(selectedStudent) }
                                .testTag("marks_single_student_open_profile_${selectedStudent.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    StudentNameWithStatus(
                                        student = selectedStudent,
                                        studentDocId = uiState.studentDocIdFor(selectedStudent.id),
                                        certificates = uiState.schoolCertificates,
                                        schoolDocId = uiState.activeSchoolDocId,
                                        isHindi = uiState.phase10HindiLabels,
                                        nameStyle = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Roll ${selectedStudent.rollNo}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Text(
                                    text = "${ReportCalculations.formatNumber(grandObt)}/$grandMax (${ReportCalculations.formatPercent(grandPct)}%)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                    }

                    itemsIndexed(subjects, key = { _, sub -> sub }) { _, subject ->
                        SingleStudentSubjectCard(
                            student = selectedStudent,
                            subject = subject,
                            stMarks = stMarks,
                            components = activeComponents,
                            maxPerSub = maxPerSub,
                            uiState = uiState,
                            cellErrors = cellErrors,
                            invalidDrafts = invalidDrafts,
                            onSaveCell = { comp, text ->
                                val cellKey = "${selectedStudent.id}_${subject}_${comp.key}"
                                val res = viewModel?.saveMark(selectedStudent, subject, comp, text)
                                    ?: MarkValidationResult.Valid("")
                                when (res) {
                                    is MarkValidationResult.Valid -> {
                                        cellErrors.remove(cellKey)
                                        invalidDrafts.remove(cellKey)
                                    }
                                    is MarkValidationResult.Invalid -> {
                                        cellErrors[cellKey] = res.message
                                        invalidDrafts[cellKey] = text
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (viewModel != null) {
        MarksCsvImportController(
            uiState = uiState,
            viewModel = viewModel,
            showSetupDialog = showMarksCsvDialog,
            onDismissSetupDialog = { showMarksCsvDialog = false }
        )
    }

    if (showMarksHistoryDialog) {
        val (dialogTitle, logsToShow) = if (entryMode == MarksEntryMode.SINGLE_STUDENT && selectedStudent != null) {
            "${selectedStudent.name} — Marks History" to uiState.markEditLogsForStudent(selectedStudent.id)
        } else {
            val classLogs = uiState.markEditLogs.filter {
                it.className.equals(activeClassName, ignoreCase = true) || activeClassName.isBlank()
            }
            "Class $activeClassName — Marks History" to classLogs.ifEmpty { uiState.markEditLogs }
        }
        StudentMarksHistoryDialog(
            title = dialogTitle,
            logs = logsToShow,
            conflicts = uiState.markConflicts,
            deletedUserUids = uiState.deletedUserUids,
            entityLookup = rememberEntityLookup(uiState),
            hasMore = uiState.hasMoreMarkEditLogs,
            isLoadingMore = uiState.isLoadingMoreMarkEditLogs,
            onLoadMore = { viewModel?.loadMoreMarkEditLogs() },
            onDismiss = { showMarksHistoryDialog = false }
        )
    }
}

@Composable
private fun MarksSubjectOrStudentPicker(
    entryMode: MarksEntryMode,
    subjects: List<String>,
    selectedSubject: String,
    onSubjectSelected: (String) -> Unit,
    students: List<StudentEntity>,
    selectedStudent: StudentEntity?,
    onStudentSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (entryMode == MarksEntryMode.CLASS_GRID) {
        CompactDropdownSelector(
            label = "Subject (${subjects.size})",
            selectedValue = selectedSubject.ifEmpty { "-" },
            options = subjects,
            onSelect = onSubjectSelected,
            modifier = modifier,
            testTag = "marks_subject_picker"
        )
    } else {
        val stOptions = students.map { "R${it.rollNo} • ${it.name}" }
        val currentLabel = selectedStudent?.let { "R${it.rollNo} • ${it.name}" } ?: "No students"
        CompactDropdownSelector(
            label = "Student",
            selectedValue = currentLabel,
            options = stOptions.ifEmpty { listOf("No students") },
            onSelect = { chosen ->
                val idx = stOptions.indexOf(chosen)
                if (idx in students.indices) onStudentSelected(students[idx].id)
            },
            modifier = modifier,
            testTag = "marks_student_picker"
        )
    }
}

@Composable
private fun ClassMarkStudentCard(
    student: StudentEntity,
    subjectName: String,
    components: List<MarkComponent>,
    maxSum: Int,
    uiState: SchoolUiState,
    cellErrors: Map<String, String>,
    invalidDrafts: Map<String, String>,
    onSaveCell: (MarkComponent, String) -> Unit,
    onOpenStudentProfile: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val stMarks = uiState.marksMapForStudent(student.id)
    val rowTotal = components.sumOf { comp ->
        ReportCalculations.numericMarkValue(stMarks[subjectName to comp.key])
    }
    val rowAny = components.any { comp ->
        !stMarks[subjectName to comp.key].isNullOrBlank()
    }
    val rowPct = ReportCalculations.calculatePercentage(rowTotal, maxSum.toDouble())
    val rowGrade = if (rowAny) ReportCalculations.calculateGrade(rowPct).grade else "-"

    GlassCard(intensity = GlassIntensity.Regular) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onOpenStudentProfile)
                        .testTag("marks_open_profile_${student.id}")
                ) {
                    Surface(
                        shape = RoundedCornerShape(radii.sm),
                        color = colors.primaryAccent
                    ) {
                        Text(
                            text = "#${student.rollNo}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    StudentNameWithStatus(
                        student = student,
                        studentDocId = uiState.studentDocIdFor(student.id),
                        certificates = uiState.schoolCertificates,
                        schoolDocId = uiState.activeSchoolDocId,
                        isHindi = uiState.phase10HindiLabels,
                        nameStyle = MaterialTheme.typography.titleSmall,
                        nameMaxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(radii.sm),
                    color = colors.secondaryContainer
                ) {
                    Text(
                        text = if (rowAny) "${ReportCalculations.formatNumber(rowTotal)}/$maxSum ($rowGrade)" else "—/$maxSum",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            MarkCellsAdaptiveRow(
                components = components,
                cellKeyFor = { "${student.id}_${subjectName}_${it.key}" },
                storedValueFor = { stMarks[subjectName to it.key].orEmpty() },
                readOnlyFor = { !uiState.canEditMarkFor(student, subjectName, it.key) },
                testTagFor = { "mark_cell_${student.id}_${it.key}" },
                invalidDrafts = invalidDrafts,
                cellErrors = cellErrors,
                onCommit = onSaveCell
            )

            val rowErrors = components.mapNotNull { comp ->
                val k = "${student.id}_${subjectName}_${comp.key}"
                cellErrors[k]?.let { "${comp.shortLabel}: $it" }
            }
            if (rowErrors.isNotEmpty()) {
                Text(
                    text = rowErrors.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.negativeAmount,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SingleStudentSubjectCard(
    student: StudentEntity,
    subject: String,
    stMarks: Map<Pair<String, String>, String>,
    components: List<MarkComponent>,
    maxPerSub: Int,
    uiState: SchoolUiState,
    cellErrors: Map<String, String>,
    invalidDrafts: Map<String, String>,
    onSaveCell: (MarkComponent, String) -> Unit
) {
    val colors = AppTheme.colors
    val subTotal = components.sumOf { comp ->
        ReportCalculations.numericMarkValue(stMarks[subject to comp.key])
    }
    val subAny = components.any { !stMarks[subject to it.key].isNullOrBlank() }
    val subGrade = if (subAny) {
        ReportCalculations.calculateGrade(
            ReportCalculations.calculatePercentage(subTotal, maxPerSub.toDouble())
        ).grade
    } else "-"

    GlassCard(intensity = GlassIntensity.Regular) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subject,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (subAny) "${ReportCalculations.formatNumber(subTotal)}/$maxPerSub ($subGrade)" else "—/$maxPerSub",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.secondaryAccent
                )
            }

            MarkCellsAdaptiveRow(
                components = components,
                cellKeyFor = { "${student.id}_${subject}_${it.key}" },
                storedValueFor = { stMarks[subject to it.key].orEmpty() },
                readOnlyFor = { !uiState.canEditMarkFor(student, subject, it.key) },
                testTagFor = { "solo_cell_${subject}_${it.key}" },
                invalidDrafts = invalidDrafts,
                cellErrors = cellErrors,
                onCommit = onSaveCell
            )

            val rowErrors = components.mapNotNull { comp ->
                val k = "${student.id}_${subject}_${comp.key}"
                cellErrors[k]?.let { "${comp.shortLabel}: $it" }
            }
            if (rowErrors.isNotEmpty()) {
                Text(
                    text = rowErrors.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.negativeAmount,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MarkCellsAdaptiveRow(
    components: List<MarkComponent>,
    cellKeyFor: (MarkComponent) -> String,
    storedValueFor: (MarkComponent) -> String,
    readOnlyFor: (MarkComponent) -> Boolean,
    testTagFor: (MarkComponent) -> String,
    invalidDrafts: Map<String, String>,
    cellErrors: Map<String, String>,
    onCommit: (MarkComponent, String) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tightGrid = (maxWidth < 340.dp || fontScale > 1.25f) && components.size > 2
        if (tightGrid) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                components.chunked(2).forEach { chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chunk.forEach { comp ->
                            val key = cellKeyFor(comp)
                            MarkInputCell(
                                label = "${comp.shortLabel} (${comp.maxMarks})",
                                storedValue = storedValueFor(comp),
                                invalidDraft = invalidDrafts[key],
                                errorText = cellErrors[key],
                                readOnly = readOnlyFor(comp),
                                onCommit = { text -> onCommit(comp, text) },
                                modifier = Modifier.weight(1f),
                                testTag = testTagFor(comp)
                            )
                        }
                        if (chunk.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                components.forEach { comp ->
                    val key = cellKeyFor(comp)
                    MarkInputCell(
                        label = "${comp.shortLabel} (${comp.maxMarks})",
                        storedValue = storedValueFor(comp),
                        invalidDraft = invalidDrafts[key],
                        errorText = cellErrors[key],
                        readOnly = readOnlyFor(comp),
                        onCommit = { text -> onCommit(comp, text) },
                        modifier = Modifier.weight(1f),
                        testTag = testTagFor(comp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkInputCell(
    label: String,
    storedValue: String,
    invalidDraft: String?,
    errorText: String?,
    readOnly: Boolean = false,
    onCommit: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val focusManager = LocalFocusManager.current
    var text by remember(storedValue, invalidDraft) { mutableStateOf(invalidDraft ?: storedValue) }
    var isFocused by remember { mutableStateOf(false) }

    val isAbsent = text.trim().equals("AB", ignoreCase = true)
    val hasError = errorText != null

    val borderColor = when {
        hasError -> colors.negativeAmount
        isAbsent -> colors.warningMoneyDue
        isFocused && !readOnly -> colors.primaryAccent
        else -> colors.solidBorder
    }
    val bgColor = when {
        hasError -> colors.negativeAmountContainer
        isAbsent -> colors.warningMoneyDueContainer
        readOnly -> colors.solidSubtleSurface.copy(alpha = 0.65f)
        else -> colors.solidSubtleSurface
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Surface(
            shape = RoundedCornerShape(radii.md),
            color = bgColor,
            border = BorderStroke(if ((isFocused && !readOnly) || hasError) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { updated ->
                        if (!readOnly) {
                            text = updated.take(6)
                            onCommit(text)
                        }
                    },
                    readOnly = readOnly,
                    enabled = !readOnly,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = when {
                            hasError -> colors.onDangerContainer
                            isAbsent -> colors.onWarningContainer
                            else -> colors.textPrimary
                        }
                    ),
                    cursorBrush = SolidColor(colors.primaryAccent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            if (!readOnly) onCommit(text)
                            focusManager.moveFocus(FocusDirection.Next)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                        .onFocusChanged { state ->
                            if (isFocused && !state.isFocused && !readOnly) {
                                onCommit(text)
                            }
                            isFocused = state.isFocused
                        }
                )
                if (text.isEmpty()) {
                    Text(
                        text = "—",
                        color = colors.textSecondary.copy(alpha = 0.55f),
                        fontSize = 14.sp
                    )
                }
            }
        }

        if (!readOnly) {
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = if (isAbsent) colors.warningMoneyDue else colors.solidSubtleSurface,
                border = BorderStroke(1.dp, if (isAbsent) colors.warningMoneyDue else colors.solidBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable {
                        val nextVal = if (isAbsent) "" else "AB"
                        text = nextVal
                        onCommit(nextVal)
                    }
                    .testTag("${testTag}_ab")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AB",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (isAbsent) colors.onWarningMoneyDue else colors.textSecondary
                    )
                }
            }
        }
    }
}
