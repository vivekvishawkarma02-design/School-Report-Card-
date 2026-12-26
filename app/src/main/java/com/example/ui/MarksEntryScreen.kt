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
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StudentEntity
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AcademicGradingEngine
import com.example.domain.AcademicGradingStructureConfig
import com.example.domain.AppModule
import com.example.domain.ExamPublishLockEngine
import com.example.domain.ExamType
import com.example.domain.MarkComponent
import com.example.domain.MarkValidationResult
import com.example.domain.ReportCalculations
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.OfflineBanner
import com.example.ui.design.SkeletonList
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

private enum class MarksEntryMode(val labelEn: String, val labelHi: String) {
    CLASS_GRID("Class Grid", "कक्षा ग्रिड"),
    SINGLE_STUDENT("One Student", "एक छात्र")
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
    val isHindi = uiState.phase10HindiLabels

    var selectedExam by remember { mutableStateOf(initialJumpExam ?: ExamType.HALF_YEARLY) }
    var entryMode by remember { mutableStateOf(MarksEntryMode.CLASS_GRID) }
    var showMarksCsvDialog by remember { mutableStateOf(false) }
    var showMarksHistoryDialog by remember { mutableStateOf(false) }
    var showExamLockDialog by remember { mutableStateOf(false) }
    val depthFlags by AcademicDepthFlags.state.collectAsState()
    val context = LocalContext.current
    val lockPrefs = remember(context) { OfflinePrefsStore(context) }
    val activeGradingConfig = remember(
        depthFlags.gradingStructureEnabled,
        uiState.activeOrgId,
        uiState.activeSchoolDocId
    ) {
        if (depthFlags.gradingStructureEnabled) {
            lockPrefs.loadAcademicGradingStructure(uiState.activeOrgId, uiState.activeSchoolDocId)
                .takeIf { it.enabled }
        } else null
    }
    var lockRevision by remember { mutableIntStateOf(0) }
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
    val examLocks = remember(
        depthFlags.examPublishLockEnabled,
        uiState.activeOrgId,
        uiState.activeSchoolDocId,
        uiState.filter.session,
        lockRevision
    ) {
        if (depthFlags.examPublishLockEnabled) {
            lockPrefs.loadExamPublishLocks(uiState.activeOrgId, uiState.activeSchoolDocId, uiState.filter.session)
        } else {
            emptyList()
        }
    }
    val isExamPublishedLocked = depthFlags.examPublishLockEnabled &&
        ExamPublishLockEngine.isExamScopeLocked(
            locks = examLocks,
            examType = selectedExam,
            className = activeClassName,
            section = uiState.filter.section
        )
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

    val topActions = remember(
        uiState.isAdmin,
        canEditMarksModule,
        uiState.lastMarkUndo,
        isHindi,
        depthFlags.examPublishLockEnabled,
        isExamPublishedLocked
    ) {
        buildList {
            add(
                AdaptiveActionItem(
                    id = "pending",
                    label = p10Label(isHindi, "बाकी अंक", "Pending"),
                    icon = Icons.Default.AssignmentLate,
                    variant = GlassButtonVariant.Secondary,
                    onClick = onNavigateToPendingMarks,
                    testTag = "marks_pending_shortcut_button"
                )
            )
            if (depthFlags.examPublishLockEnabled && (uiState.isAdmin || isExamPublishedLocked)) {
                add(
                    AdaptiveActionItem(
                        id = "exam_lock",
                        label = if (isExamPublishedLocked) {
                            p10Label(isHindi, "लॉक है", "Locked")
                        } else {
                            p10Label(isHindi, "लॉक करें", "Publish Lock")
                        },
                        icon = if (isExamPublishedLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { showExamLockDialog = true },
                        testTag = "marks_exam_lock_button"
                    )
                )
            }
            if (uiState.isAdmin) {
                add(
                    AdaptiveActionItem(
                        id = "history",
                        label = p10Label(isHindi, "इतिहास", "History"),
                        icon = Icons.Default.History,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { showMarksHistoryDialog = true },
                        testTag = "marks_history_button"
                    )
                )
            }
            if (canEditMarksModule && uiState.lastMarkUndo != null && !isExamPublishedLocked) {
                add(
                    AdaptiveActionItem(
                        id = "undo",
                        label = p10Label(isHindi, "पूर्ववत", "Undo"),
                        icon = Icons.AutoMirrored.Filled.Undo,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { viewModel?.undoLastMarkEdit() },
                        testTag = "undo_mark_button"
                    )
                )
            }
            if (canEditMarksModule && !isExamPublishedLocked) {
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

    val scrollBottomPadding = rememberScrollBottomPadding()

    GlassBackdropCanvas(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = if (canEditMarksModule) p10Label(isHindi, "अंक दर्ज करें", "Enter Marks") else p10Label(isHindi, "अंक (केवल देखें)", "Marks (View Only)"),
                subtitle = p10Label(
                    isHindi,
                    "आंतरिक (10) + यूनिट (30) + परीक्षा (60)",
                    "IA (10) + UT (30) + Exam (60)"
                ),
                onNavigationClick = onBack,
                backTestTag = "marks_back_button",
                applyStatusBarInsets = false
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = DesignTokens.Spacing.lg,
                    end = DesignTokens.Spacing.lg,
                    top = DesignTokens.Spacing.md,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                item {
                    OfflineBanner(
                        isOffline = !uiState.isOnline,
                        isHindi = isHindi
                    )
                }

                item {
                    AdaptiveActionRow(
                        actions = topActions,
                        collapseToOverflowWhenTight = false,
                        testTagPrefix = "marks_header"
                    )
                }

                item {
                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "कक्षा, परीक्षा व प्रविष्टि मोड", "Class, Exam & Entry Mode"),
                        subtitle = "${selectedExam.label} • ${p10Label(isHindi, entryMode.labelHi, entryMode.labelEn)}",
                        initiallyExpanded = true
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            if (isTeacherRestricted) {
                                val noneLabel = p10Label(isHindi, "कोई नहीं", "None")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompactDropdownSelector(
                                        label = p10Label(isHindi, "सत्र", "Session"),
                                        selectedValue = uiState.filter.session,
                                        options = uiState.settings.sessionsList(),
                                        onSelect = { viewModel?.selectSession(it) },
                                        modifier = Modifier.weight(1.2f),
                                        testTag = "picker_session"
                                    )
                                    CompactDropdownSelector(
                                        label = p10Label(
                                            isHindi,
                                            "मेरी कक्षाएँ (${allowedClasses.size})",
                                            "My Classes (${allowedClasses.size})"
                                        ),
                                        selectedValue = activeClassName.ifBlank { noneLabel },
                                        options = allowedClasses.ifEmpty { listOf(noneLabel) },
                                        onSelect = { picked -> if (picked != noneLabel) viewModel?.selectClass(picked) },
                                        modifier = Modifier.weight(1f),
                                        testTag = "picker_class"
                                    )
                                    CompactDropdownSelector(
                                        label = p10Label(isHindi, "सेक्शन", "Sec"),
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
                                    val closedTag = p10Label(isHindi, "बंद", "Closed")
                                    GlassChip(
                                        label = if (isTeacherRestricted && !openForMe) "${exam.label} ($closedTag)" else exam.label,
                                        selected = selectedExam == exam,
                                        onClick = { selectedExam = exam },
                                        leadingIcon = if (isTeacherRestricted && !openForMe) Icons.Default.Lock else null,
                                        isWarning = isTeacherRestricted && !openForMe,
                                        modifier = Modifier.testTag("exam_chip_${exam.name}")
                                    )
                                }
                            }

                            if (isTeacherRestricted && !isSelectedExamOpen) {
                                val warningColors = semanticColorsFor(StatusTone.WARNING)
                                Surface(
                                    shape = RoundedCornerShape(DesignTokens.Radius.card),
                                    color = warningColors.container,
                                    border = BorderStroke(1.dp, warningColors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("marks_exam_closed_banner")
                                ) {
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "${selectedExam.label} के लिए अंक प्रविष्टि अभी स्कूल स्वामी द्वारा बंद है (केवल देखें)।",
                                            "${selectedExam.label} is currently closed for teacher marks entry by the school Owner (view-only)."
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.bodySmall,
                                            isHindi = isHindi
                                        ),
                                        color = warningColors.content,
                                        modifier = Modifier.padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm)
                                    )
                                }
                            }

                            if (isExamPublishedLocked) {
                                val warningColors = semanticColorsFor(StatusTone.WARNING)
                                Surface(
                                    shape = RoundedCornerShape(DesignTokens.Radius.card),
                                    color = warningColors.container,
                                    border = BorderStroke(1.dp, warningColors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("marks_exam_published_lock_banner")
                                ) {
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "${selectedExam.label} (कक्षा $activeClassName-${uiState.filter.section}) प्रकाशित व लॉक है (केवल पढ़ें)। अनलॉक करने के लिए स्वामी/एडमिन द्वारा कारण सहित अनुमति आवश्यक है।",
                                            "${selectedExam.label} (Class $activeClassName-${uiState.filter.section}) is published & locked (read-only). Owner/Admin unlock with reason is required."
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.bodySmall,
                                            isHindi = isHindi
                                        ),
                                        color = warningColors.content,
                                        modifier = Modifier.padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm)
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
                                                    label = p10Label(isHindi, mode.labelHi, mode.labelEn),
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
                                            isHindi = isHindi,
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
                                                    label = p10Label(isHindi, mode.labelHi, mode.labelEn),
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
                                            isHindi = isHindi,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!uiState.isInitialized && students.isEmpty()) {
                    item {
                        SkeletonList(count = 4)
                    }
                } else if (isTeacherRestricted && (allowedClasses.isEmpty() || subjects.isEmpty())) {
                    item {
                        EmptyState(
                            icon = Icons.Default.Lock,
                            title = p10Label(isHindi, "${uiState.activeSchool.name} में कोई विषय असाइन नहीं है", "No assigned subjects in ${uiState.activeSchool.name}"),
                            message = p10Label(
                                isHindi,
                                "आप केवल उन्हीं कक्षा-सेक्शन-विषयों के अंक दर्ज कर सकते हैं जो आपको असाइन हैं।",
                                "You can only enter marks for class-section-subject combinations assigned to you in Teachers & Assignments. Ask your school Owner to link your teacher profile and assign your subjects."
                            ),
                            isHindi = isHindi
                        )
                    }
                } else if (students.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.EditNote,
                            title = p10Label(isHindi, "अंक दर्ज करने के लिए कोई छात्र नहीं", "No students to enter marks for"),
                            message = p10Label(
                                isHindi,
                                "पहले कक्षा $activeClassName-${uiState.filter.section} में छात्र जोड़ें।",
                                "Add students in Class $activeClassName-${uiState.filter.section} first."
                            ),
                            actionLabel = if (uiState.canView(AppModule.STUDENTS)) p10Label(isHindi, "छात्र सूची खोलें", "Go to Students") else null,
                            onActionClick = if (uiState.canView(AppModule.STUDENTS)) onNavigateToStudents else null,
                            isHindi = isHindi
                        )
                    }
                } else if (subjects.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.EditNote,
                            title = p10Label(isHindi, "कोई विषय उपलब्ध नहीं", "No subjects configured"),
                            message = p10Label(
                                isHindi,
                                "कक्षा $activeClassName-${uiState.filter.section} के लिए अभी कोई विषय सेट नहीं है।",
                                "No subjects are configured for Class $activeClassName-${uiState.filter.section} yet."
                            ),
                            isHindi = isHindi
                        )
                    }
                } else if (entryMode == MarksEntryMode.CLASS_GRID) {
                    val maxSum = activeComponents.sumOf { it.maxMarks }
                    item {
                        val infoColors = semanticColorsFor(StatusTone.INFO)
                        Surface(
                            shape = RoundedCornerShape(DesignTokens.Radius.card),
                            color = infoColors.container,
                            border = BorderStroke(1.dp, infoColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$selectedSubject • ${activeComponents.joinToString(" + ") { "${it.shortLabel} (${it.maxMarks})" }}",
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        isHindi = isHindi
                                    ),
                                    color = infoColors.content,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip(
                                    label = p10Label(isHindi, "अधिकतम $maxSum", "Max $maxSum"),
                                    tone = StatusTone.INFO,
                                    isHindi = isHindi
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
                            gradingConfig = activeGradingConfig,
                            examLocked = isExamPublishedLocked,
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
                        InfoCard(
                            onClick = { onOpenStudentProfile(selectedStudent) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("marks_single_student_open_profile_${selectedStudent.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                                        text = p10Label(isHindi, "रोल ${selectedStudent.rollNo}", "Roll ${selectedStudent.rollNo}"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                StatusChip(
                                    label = "${ReportCalculations.formatNumber(grandObt)}/$grandMax (${ReportCalculations.formatPercent(grandPct)}%)",
                                    tone = StatusTone.INFO,
                                    isHindi = isHindi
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
                            gradingConfig = activeGradingConfig,
                            examLocked = isExamPublishedLocked,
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
                } else {
                    item {
                        EmptyState(
                            icon = Icons.Default.EditNote,
                            title = p10Label(isHindi, "छात्र चुनें", "Select a student"),
                            message = p10Label(
                                isHindi,
                                "एक-एक करके विषयवार अंक देखने या दर्ज करने के लिए ऊपर से किसी छात्र को चुनें।",
                                "Choose a student above to view or enter subject-wise marks."
                            ),
                            isHindi = isHindi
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
        val historySuffix = p10Label(isHindi, "अंक इतिहास", "Marks History")
        val (dialogTitle, logsToShow) = if (entryMode == MarksEntryMode.SINGLE_STUDENT && selectedStudent != null) {
            "${selectedStudent.name} — $historySuffix" to uiState.markEditLogsForStudent(selectedStudent.id)
        } else {
            val classLogs = uiState.markEditLogs.filter {
                it.className.equals(activeClassName, ignoreCase = true) || activeClassName.isBlank()
            }
            val classLabel = p10Label(isHindi, "कक्षा $activeClassName", "Class $activeClassName")
            "$classLabel — $historySuffix" to classLogs.ifEmpty { uiState.markEditLogs }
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

    if (showExamLockDialog && depthFlags.examPublishLockEnabled) {
        val auditLog = remember(
            uiState.activeOrgId,
            uiState.activeSchoolDocId,
            uiState.filter.session,
            lockRevision
        ) {
            lockPrefs.loadExamUnlockAuditLog(uiState.activeOrgId, uiState.activeSchoolDocId, uiState.filter.session)
        }
        val actorUid = uiState.currentMember?.uid.orEmpty().ifBlank { "owner" }
        val actorName = uiState.currentMember?.name?.ifBlank { uiState.currentMember.email } ?: "Admin"
        ExamPublishLockDialog(
            selectedExam = selectedExam,
            className = activeClassName,
            section = uiState.filter.section,
            isCurrentlyLocked = isExamPublishedLocked,
            isOwnerOrAdmin = uiState.isAdmin,
            auditLog = auditLog,
            isHindi = isHindi,
            onDismiss = { showExamLockDialog = false },
            onLock = { note ->
                val res = ExamPublishLockEngine.lockScope(
                    existingLocks = examLocks,
                    isOwnerOrAdmin = uiState.isAdmin,
                    examType = selectedExam,
                    className = activeClassName,
                    section = uiState.filter.section,
                    actorUid = actorUid,
                    actorName = actorName,
                    note = note
                )
                if (res.allowed) {
                    lockPrefs.saveExamPublishLocks(
                        uiState.activeOrgId,
                        uiState.activeSchoolDocId,
                        uiState.filter.session,
                        res.updatedLocks
                    )
                    res.auditEntry?.let {
                        lockPrefs.appendExamUnlockAuditEntry(
                            uiState.activeOrgId,
                            uiState.activeSchoolDocId,
                            uiState.filter.session,
                            it
                        )
                    }
                    lockRevision += 1
                    res.updatedLocks.lastOrNull()
                } else {
                    null
                }
            },
            onUnlock = { reason ->
                val res = ExamPublishLockEngine.unlockScope(
                    existingLocks = examLocks,
                    isOwnerOrAdmin = uiState.isAdmin,
                    examType = selectedExam,
                    className = activeClassName,
                    section = uiState.filter.section,
                    reason = reason,
                    actorUid = actorUid,
                    actorName = actorName
                )
                if (res.allowed) {
                    lockPrefs.saveExamPublishLocks(
                        uiState.activeOrgId,
                        uiState.activeSchoolDocId,
                        uiState.filter.session,
                        res.updatedLocks
                    )
                    res.auditEntry?.let {
                        lockPrefs.appendExamUnlockAuditEntry(
                            uiState.activeOrgId,
                            uiState.activeSchoolDocId,
                            uiState.filter.session,
                            it
                        )
                    }
                    lockRevision += 1
                    null
                } else {
                    if (isHindi) res.errorHi else res.errorEn
                }
            }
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
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (entryMode == MarksEntryMode.CLASS_GRID) {
        CompactDropdownSelector(
            label = p10Label(isHindi, "विषय (${subjects.size})", "Subject (${subjects.size})"),
            selectedValue = selectedSubject.ifEmpty { "-" },
            options = subjects,
            onSelect = onSubjectSelected,
            modifier = modifier,
            testTag = "marks_subject_picker"
        )
    } else {
        val rollPrefix = p10Label(isHindi, "रोल ", "R")
        val noStudentsLabel = p10Label(isHindi, "कोई छात्र नहीं", "No students")
        val stOptions = students.map { "$rollPrefix${it.rollNo} • ${it.name}" }
        val currentLabel = selectedStudent?.let { "$rollPrefix${it.rollNo} • ${it.name}" } ?: noStudentsLabel
        CompactDropdownSelector(
            label = p10Label(isHindi, "छात्र", "Student"),
            selectedValue = currentLabel,
            options = stOptions.ifEmpty { listOf(noStudentsLabel) },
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
    gradingConfig: AcademicGradingStructureConfig? = null,
    examLocked: Boolean = false,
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
    val effectivePass = if (gradingConfig != null && gradingConfig.enabled) {
        AcademicGradingEngine.effectivePassPercent(
            gradingConfig,
            uiState.classGroupKeyForClass(student.className, student.schoolId),
            uiState.settings.passPercent
        )
    } else uiState.settings.passPercent
    val rowGrade = if (rowAny) ReportCalculations.evaluateGrade(rowPct, effectivePass, gradingConfig).grade else "-"

    InfoCard {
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
                    shape = RoundedCornerShape(DesignTokens.Radius.button),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "#${student.rollNo}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
            StatusChip(
                label = if (rowAny) "${ReportCalculations.formatNumber(rowTotal)}/$maxSum ($rowGrade)" else "—/$maxSum",
                tone = if (rowAny && rowGrade == "E") StatusTone.ERROR else StatusTone.NEUTRAL,
                isHindi = uiState.phase10HindiLabels
            )
        }

        MarkCellsAdaptiveRow(
            components = components,
            cellKeyFor = { "${student.id}_${subjectName}_${it.key}" },
            storedValueFor = { stMarks[subjectName to it.key].orEmpty() },
            readOnlyFor = { examLocked || !uiState.canEditMarkFor(student, subjectName, it.key) },
            testTagFor = { "mark_cell_${student.id}_${it.key}" },
            invalidDrafts = invalidDrafts,
            cellErrors = cellErrors,
            isHindi = uiState.phase10HindiLabels,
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

@Composable
private fun SingleStudentSubjectCard(
    student: StudentEntity,
    subject: String,
    stMarks: Map<Pair<String, String>, String>,
    components: List<MarkComponent>,
    maxPerSub: Int,
    uiState: SchoolUiState,
    gradingConfig: AcademicGradingStructureConfig? = null,
    examLocked: Boolean = false,
    cellErrors: Map<String, String>,
    invalidDrafts: Map<String, String>,
    onSaveCell: (MarkComponent, String) -> Unit
) {
    val colors = AppTheme.colors
    val subTotal = components.sumOf { comp ->
        ReportCalculations.numericMarkValue(stMarks[subject to comp.key])
    }
    val subAny = components.any { !stMarks[subject to it.key].isNullOrBlank() }
    val effectivePass = if (gradingConfig != null && gradingConfig.enabled) {
        AcademicGradingEngine.effectivePassPercent(
            gradingConfig,
            uiState.classGroupKeyForClass(student.className, student.schoolId),
            uiState.settings.passPercent
        )
    } else uiState.settings.passPercent
    val subGrade = if (subAny) {
        ReportCalculations.evaluateGrade(
            ReportCalculations.calculatePercentage(subTotal, maxPerSub.toDouble()),
            effectivePass,
            gradingConfig
        ).grade
    } else "-"

    InfoCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = subject,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatusChip(
                label = if (subAny) "${ReportCalculations.formatNumber(subTotal)}/$maxPerSub ($subGrade)" else "—/$maxPerSub",
                tone = if (subAny && subGrade == "E") StatusTone.ERROR else StatusTone.INFO,
                isHindi = uiState.phase10HindiLabels
            )
        }

        MarkCellsAdaptiveRow(
            components = components,
            cellKeyFor = { "${student.id}_${subject}_${it.key}" },
            storedValueFor = { stMarks[subject to it.key].orEmpty() },
            readOnlyFor = { examLocked || !uiState.canEditMarkFor(student, subject, it.key) },
            testTagFor = { "solo_cell_${subject}_${it.key}" },
            invalidDrafts = invalidDrafts,
            cellErrors = cellErrors,
            isHindi = uiState.phase10HindiLabels,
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

@Composable
private fun MarkCellsAdaptiveRow(
    components: List<MarkComponent>,
    cellKeyFor: (MarkComponent) -> String,
    storedValueFor: (MarkComponent) -> String,
    readOnlyFor: (MarkComponent) -> Boolean,
    testTagFor: (MarkComponent) -> String,
    invalidDrafts: Map<String, String>,
    cellErrors: Map<String, String>,
    isHindi: Boolean,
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
                                isHindi = isHindi,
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
                        isHindi = isHindi,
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
    isHindi: Boolean = false,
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
            maxLines = 2,
            softWrap = true,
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
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary.copy(alpha = 0.55f)
                    )
                }
            }
        }

        if (!readOnly) {
            val abContentDesc = if (isAbsent) {
                p10Label(isHindi, "$label का अनुपस्थित चिह्न हटाएँ", "Clear absent mark for $label")
            } else {
                p10Label(isHindi, "$label को अनुपस्थित चिह्नित करें", "Mark absent for $label")
            }
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = if (isAbsent) colors.warningMoneyDue else colors.solidSubtleSurface,
                border = BorderStroke(1.dp, if (isAbsent) colors.warningMoneyDue else colors.solidBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = abContentDesc }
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
