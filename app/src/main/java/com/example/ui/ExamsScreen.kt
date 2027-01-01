package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEngine
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatAllocation
import com.example.domain.ExamSeatingRecord
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamsScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEdit = uiState.canEditExams
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = schoolDocId, session = session)
    LaunchedEffect(schoolDocId, session) {
        viewModel.loadCurriculumForActiveSchool()
    }

    val schoolExams = remember(uiState.examSchedules, schoolDocId, session) {
        uiState.examSchedules
            .filter { it.schoolId == schoolDocId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true)) }
            .sortedByDescending { it.clientEditedAtMs }
    }
    val schoolRooms = remember(uiState.examRooms, schoolDocId) {
        uiState.examRooms.filter { it.schoolId == schoolDocId && it.active }.sortedBy { it.roomName }
    }
    val classNames = remember(uiState.activeSchoolClasses) {
        uiState.activeSchoolClasses.map { it.name }.distinct()
    }

    var selectedExamId by remember(schoolExams) {
        mutableStateOf(schoolExams.firstOrNull()?.id.orEmpty())
    }
    val selectedExam = schoolExams.firstOrNull { it.id == selectedExamId } ?: schoolExams.firstOrNull()
    var selectedTab by remember { mutableIntStateOf(0) }

    var showCreateExamDialog by remember { mutableStateOf(false) }
    var showAddPaperDialog by remember { mutableStateOf(false) }
    var showAddRoomDialog by remember { mutableStateOf(false) }
    var editingRoom by remember { mutableStateOf<ExamRoomRecord?>(null) }
    var showAllocateSeatingDialog by remember { mutableStateOf(false) }
    var movingSeatStudent by remember { mutableStateOf<ExamSeatAllocation?>(null) }
    var changingDuty by remember { mutableStateOf<ExamInvigilatorDutyRecord?>(null) }

    val selectedSeating = remember(uiState.examSeatings, selectedExam?.id) {
        selectedExam?.let { ex -> uiState.examSeatings.firstOrNull { it.examId == ex.id } }
    }
    val selectedDuties = remember(uiState.examDuties, selectedExam?.id) {
        selectedExam?.let { ex ->
            uiState.examDuties
                .filter { it.examId == ex.id }
                .sortedWith(compareBy({ it.dateIso }, { it.startTime }, { it.roomName }))
        }.orEmpty()
    }

    GlassBackdropCanvas {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "परीक्षा व प्रवेश पत्र", "Exams & Admit Cards"),
                subtitle = "${p10Label(isHindi, "सत्र", "Session")}: $session",
                onNavigationClick = onBack,
                backTestTag = "exams_back_button",
                applyStatusBarInsets = false
            )

            if (!uiState.canViewExams) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DesignTokens.Spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = p10Label(isHindi, "आपको परीक्षा मॉड्यूल की अनुमति नहीं है।", "You do not have access to the Exams module."),
                        message = "",
                        isHindi = isHindi
                    )
                }
                return@Column
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canEdit) {
                    PrimaryButton(
                        text = p10Label(isHindi, "नई परीक्षा", "New Exam"),
                        onClick = { showCreateExamDialog = true },
                        leadingIcon = Icons.Default.Add,
                        isHindi = isHindi,
                        modifier = Modifier.testTag("exams_create_button")
                    )
                }
                schoolExams.forEach { ex ->
                    GlassChip(
                        label = "${ex.title} (${ex.entries.size})",
                        selected = selectedExam?.id == ex.id,
                        onClick = { selectedExamId = ex.id }
                    )
                }
            }

            if (selectedExam == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DesignTokens.Spacing.xl),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = suiteUiFmt(isHindi, "इस सत्र ({0}) में अभी कोई परीक्षा नहीं बनी है।", "No exam schedule created for session {0} yet.", session),
                        message = p10Label(
                            isHindi,
                            "समय-सारणी, बैठक और प्रवेश पत्र बनाने के लिए नई परीक्षा शुरू करें।",
                            "Create your first exam to manage papers, seating rooms, invigilator duties, and admit cards."
                        ),
                        actionLabel = if (canEdit) p10Label(isHindi, "पहली परीक्षा बनाएँ", "Create First Exam") else null,
                        onActionClick = if (canEdit) { { showCreateExamDialog = true } } else null,
                        isHindi = isHindi
                    )
                }
            } else {
                val tabs = listOf(
                    p10Label(isHindi, "समय-सारणी", "Schedule") to "exams_tab_0",
                    p10Label(isHindi, "कक्ष व बैठक", "Rooms & Seating") to "exams_tab_1",
                    p10Label(isHindi, "कक्ष निरीक्षक", "Invigilators") to "exams_tab_2",
                    p10Label(isHindi, "प्रवेश पत्र", "Admit Cards") to "exams_tab_3"
                )
                GlassScrollableTabStrip(
                    selectedTabIndex = selectedTab,
                    tabs = tabs,
                    onSelectTab = { selectedTab = it }
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        0 -> ExamScheduleTab(
                            exam = selectedExam,
                            classNames = classNames,
                            canEdit = canEdit,
                            isHindi = isHindi,
                            onAddPaper = { showAddPaperDialog = true },
                            onRemovePaper = { viewModel.removeExamPaperEntry(selectedExam, it) },
                            onPrintClassTimetable = { cls -> viewModel.generateExamTimetablePdf(selectedExam, cls) },
                            onDeleteExam = { viewModel.deleteExamScheduleRecord(selectedExam) }
                        )

                        1 -> ExamRoomsAndSeatingTab(
                            exam = selectedExam,
                            rooms = schoolRooms,
                            seating = selectedSeating,
                            entityLookup = entityLookup,
                            canEdit = canEdit,
                            isHindi = isHindi,
                            onAddRoom = { editingRoom = null; showAddRoomDialog = true },
                            onEditRoom = { editingRoom = it; showAddRoomDialog = true },
                            onDeleteRoom = { viewModel.deleteExamRoomRecord(it) },
                            onOpenAllocateDialog = { showAllocateSeatingDialog = true },
                            onMoveStudent = { movingSeatStudent = it },
                            onPrintRoomSeating = { room -> viewModel.generateRoomSeatingPdf(selectedExam, room) }
                        )

                        2 -> ExamInvigilatorDutiesTab(
                            exam = selectedExam,
                            duties = selectedDuties,
                            entityLookup = entityLookup,
                            canEdit = canEdit,
                            isHindi = isHindi,
                            onAutoAssign = {
                                viewModel.autoAssignExamInvigilators(selectedExam) { ok, err ->
                                    if (!ok && err != null) viewModel.emitMessage(err)
                                }
                            },
                            onChangeDutyTeacher = { changingDuty = it },
                            onPrintDutyList = { viewModel.generateExamDutyListPdf(selectedExam) }
                        )

                        3 -> ExamAdmitCardsTab(
                            uiState = uiState,
                            viewModel = viewModel,
                            exam = selectedExam,
                            seating = selectedSeating,
                            entityLookup = entityLookup,
                            classNames = classNames,
                            canEdit = canEdit,
                            isHindi = isHindi
                        )
                    }
                }
            }
        }
    }

    if (showCreateExamDialog) {
        CreateExamDialog(
            session = session,
            isHindi = isHindi,
            onDismiss = { showCreateExamDialog = false },
            onSave = { type, title ->
                viewModel.createOrUpdateExamSchedule(null, type, title, session) { ok, err, newId ->
                    if (ok) {
                        if (!newId.isNullOrBlank()) selectedExamId = newId
                        showCreateExamDialog = false
                    } else if (err != null) {
                        viewModel.emitMessage(err)
                    }
                }
            }
        )
    }

    if (showAddPaperDialog && selectedExam != null) {
        AddExamPaperDialog(
            exam = selectedExam,
            classNames = classNames,
            uiState = uiState,
            isHindi = isHindi,
            onDismiss = { showAddPaperDialog = false },
            onSave = { cls, subj, dateIso, start, end, maxMarks, setError ->
                viewModel.addOrUpdateExamPaperEntry(selectedExam, cls, subj, dateIso, start, end, maxMarks) { ok, err ->
                    if (ok) showAddPaperDialog = false
                    else setError(err ?: "Validation failed")
                }
            }
        )
    }

    if (showAddRoomDialog) {
        ExamRoomDialog(
            existing = editingRoom,
            isHindi = isHindi,
            onDismiss = { showAddRoomDialog = false },
            onSave = { name, cap, setError ->
                viewModel.saveExamRoomRecord(editingRoom, name, cap) { ok, err ->
                    if (ok) showAddRoomDialog = false else setError(err ?: "Error saving room")
                }
            }
        )
    }

    if (showAllocateSeatingDialog && selectedExam != null) {
        AllocateSeatingDialog(
            exam = selectedExam,
            classNames = classNames,
            isHindi = isHindi,
            onDismiss = { showAllocateSeatingDialog = false },
            onConfirm = { classes, mode ->
                viewModel.autoAllocateExamSeating(selectedExam, classes, mode) { ok, err ->
                    if (ok) showAllocateSeatingDialog = false
                    else if (err != null) viewModel.emitMessage(err)
                }
            }
        )
    }

    val alloc = movingSeatStudent
    if (alloc != null && selectedSeating != null) {
        val resolvedStu = entityLookup.resolveStudent(
            studentIdOrKey = alloc.studentDocId,
            storedName = alloc.studentName,
            storedClassName = alloc.className,
            storedSection = alloc.section,
            storedRollNo = alloc.rollNo,
            storedAdmNo = alloc.studentAdmNo
        )
        GlassDialog(
            onDismissRequest = { movingSeatStudent = null },
            title = suiteUiFmt(isHindi, "कक्ष बदलें: {0}", "Move {0}", resolvedStu.displayNameWithStatus),
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = { movingSeatStudent = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = p10Fmt(
                        com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
                        "{0}-{1} (रोल {2}) • वर्तमान: {3} सीट #{4}",
                        "{0}-{1} (Roll {2}) • Current: {3} Seat #{4}",
                        resolvedStu.className,
                        resolvedStu.section,
                        resolvedStu.rollNo,
                        alloc.roomName,
                        alloc.seatNumber
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                schoolRooms.filter { it.id != alloc.roomId }.forEach { room ->
                    GlassButton(
                        text = suiteUiFmt(isHindi, "{0} (क्षमता {1})", "{0} (Capacity {1})", room.roomName, room.capacity),
                        onClick = {
                            viewModel.moveStudentExamSeatRoom(selectedSeating, alloc.studentDocId, room)
                            movingSeatStudent = null
                        },
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    val duty = changingDuty
    if (duty != null) {
        val teachers = uiState.effectivePhase11Teachers.filter { it.active }.sortedBy { it.name }
        GlassDialog(
            onDismissRequest = { changingDuty = null },
            title = p10Label(isHindi, "निरीक्षक बदलें", "Change Invigilator"),
            confirmLabel = p10Label(isHindi, "रद्द", "Cancel"),
            onConfirm = { changingDuty = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(duty.dateIso, isHindi)} (${duty.startTime}-${duty.endTime}) • ${duty.roomName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                teachers.forEach { t ->
                    val onLeave = ExamScheduleEngine.isTeacherOnApprovedLeave(t.id, duty.dateIso, uiState.effectivePhase11TeacherLeaves)
                    GlassButton(
                        text = if (onLeave) suiteUiFmt(isHindi, "{0} (अवकाश पर)", "{0} (On Leave)", t.name) else t.name,
                        onClick = {
                            viewModel.changeInvigilatorTeacherManually(duty, t)
                            changingDuty = null
                        },
                        variant = GlassButtonVariant.Secondary,
                        isDestructive = onLeave,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamScheduleTab(
    exam: ExamScheduleRecord,
    classNames: List<String>,
    canEdit: Boolean,
    isHindi: Boolean,
    onAddPaper: () -> Unit,
    onRemovePaper: (String) -> Unit,
    onPrintClassTimetable: (String) -> Unit,
    onDeleteExam: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val classesInExam = remember(exam.entries, classNames) {
        (classNames + exam.entries.map { it.className }).distinct()
    }
    var selectedClass by remember(classesInExam) { mutableStateOf(classesInExam.firstOrNull().orEmpty()) }
    val filteredEntries = remember(exam.entries, selectedClass) {
        exam.entries
            .filter { selectedClass.isBlank() || it.className.equals(selectedClass, ignoreCase = true) }
            .sortedWith(compareBy({ it.dateIso }, { it.startTime }))
    }
    val (minDate, maxDate) = remember(exam.session) { ExamScheduleEngine.sessionDateBounds(exam.session) }

    val showActionBar = canEdit || selectedClass.isNotBlank()
    val scrollBottomPadding = rememberScrollBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.lg,
                bottom = if (showActionBar) DesignTokens.Spacing.lg else scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            item {
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                        ) {
                            Text(
                                text = exam.title,
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    isHindi = isHindi
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "सत्र सीमा: ${AppDateFormatter.formatDisplayDate(minDate, true)} से ${AppDateFormatter.formatDisplayDate(maxDate, true)}",
                                    "Session range: ${AppDateFormatter.formatDisplayDate(minDate, false)} to ${AppDateFormatter.formatDisplayDate(maxDate, false)}"
                                ),
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.bodySmall,
                                    isHindi = isHindi
                                ),
                                color = colors.textSecondary
                            )
                        }
                        if (canEdit) {
                            IconButton(
                                onClick = onDeleteExam,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = p10Label(isHindi, "परीक्षा हटाएँ", "Delete exam"),
                                    tint = colors.negativeAmount
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        StatCard(
                            value = "${exam.entries.size}",
                            label = p10Label(isHindi, "कुल पेपर", "Total Papers"),
                            icon = Icons.Default.CalendarMonth,
                            isHindi = isHindi,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            value = "${filteredEntries.size}",
                            label = p10Label(
                                isHindi,
                                "कक्षा ${selectedClass.ifBlank { "सभी" }}",
                                "Class ${selectedClass.ifBlank { "All" }}"
                            ),
                            trendText = p10Label(isHindi, "चयनित", "Selected"),
                            trendTone = StatusTone.INFO,
                            isHindi = isHindi,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    classesInExam.forEach { cls ->
                        GlassChip(
                            label = suiteUiFmt(isHindi, "कक्षा {0}", "Class {0}", cls),
                            selected = selectedClass == cls,
                            onClick = { selectedClass = cls }
                        )
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = p10Label(isHindi, "कोई पेपर नहीं", "No papers scheduled"),
                        message = suiteUiFmt(isHindi, "कक्षा {0} के लिए अभी कोई पेपर नहीं जुड़ा है। नीचे 'पेपर जोड़ें' दबाएँ।", "No papers scheduled for Class {0} yet. Tap 'Add Paper' below.", selectedClass),
                        isHindi = isHindi
                    )
                }
            } else {
                items(filteredEntries, key = { it.entryId }) { entry ->
                    InfoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                            ) {
                                Text(
                                    text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "{0} • कक्षा {1}", "{0} • Class {1}", entry.subjectName, entry.className),
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        isHindi = isHindi
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${AppDateFormatter.formatDisplayDate(entry.dateIso, isHindi)} • ${entry.startTime} - ${entry.endTime}",
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.bodySmall,
                                        isHindi = isHindi
                                    ),
                                    color = colors.textSecondary
                                )
                                StatusChip(
                                    label = suiteUiFmt(isHindi, "अधिकतम अंक {0}", "Max {0} marks", entry.maxMarks),
                                    tone = StatusTone.INFO,
                                    isHindi = isHindi
                                )
                            }
                            if (canEdit) {
                                IconButton(
                                    onClick = { onRemovePaper(entry.entryId) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = p10Label(isHindi, "पेपर हटाएँ", "Remove paper"),
                                        tint = colors.negativeAmount
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canEdit || selectedClass.isNotBlank()) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                AdaptiveActionRow(
                    actions = buildList {
                        if (canEdit) {
                            add(
                                AdaptiveActionItem(
                                    id = "add_paper",
                                    label = p10Label(isHindi, "पेपर जोड़ें", "Add Paper"),
                                    icon = Icons.Default.Add,
                                    variant = GlassButtonVariant.Primary,
                                    onClick = onAddPaper,
                                    testTag = "exams_add_paper_button"
                                )
                            )
                        }
                        if (selectedClass.isNotBlank()) {
                            add(
                                AdaptiveActionItem(
                                    id = "print_tt",
                                    label = p10Label(isHindi, "टाइमटेबल PDF", "Timetable PDF"),
                                    icon = Icons.Default.PictureAsPdf,
                                    variant = GlassButtonVariant.Secondary,
                                    onClick = { onPrintClassTimetable(selectedClass) },
                                    testTag = "exams_print_timetable_button"
                                )
                            )
                        }
                    },
                    collapseToOverflowWhenTight = false,
                    testTagPrefix = "exams_schedule"
                )
            }
        }
    }
}

@Composable
internal fun ExamRoomsAndSeatingTab(
    exam: ExamScheduleRecord,
    rooms: List<ExamRoomRecord>,
    seating: ExamSeatingRecord?,
    entityLookup: com.example.domain.EntityLookup,
    canEdit: Boolean,
    isHindi: Boolean,
    onAddRoom: () -> Unit,
    onEditRoom: (ExamRoomRecord) -> Unit,
    onDeleteRoom: (ExamRoomRecord) -> Unit,
    onOpenAllocateDialog: () -> Unit,
    onMoveStudent: (ExamSeatAllocation) -> Unit,
    onPrintRoomSeating: (ExamRoomRecord) -> Unit
) {
    val colors = AppTheme.colors
    var selectedRoomId by remember(rooms) { mutableStateOf(rooms.firstOrNull()?.id.orEmpty()) }
    val selectedRoom = rooms.firstOrNull { it.id == selectedRoomId } ?: rooms.firstOrNull()
    val roomAllocations = remember(seating, selectedRoom?.id) {
        seating?.allocations
            ?.filter { it.roomId == selectedRoom?.id }
            ?.sortedBy { it.seatNumber }
            .orEmpty()
    }

    val scrollBottomPadding = rememberScrollBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.lg,
                bottom = if (canEdit) DesignTokens.Spacing.lg else scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            if (seating != null) {
                item {
                    val complete = seating.unallocatedStudentIds.isEmpty()
                    val statusColors = semanticColorsFor(if (complete) StatusTone.SUCCESS else StatusTone.WARNING)
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.card),
                        color = statusColors.container,
                        border = BorderStroke(1.dp, statusColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "बैठक योजना: ${seating.allocations.size} छात्र आवंटित (${seating.allocationMode.hindiLabel})" +
                                    if (seating.unallocatedStudentIds.isNotEmpty()) " • ${seating.unallocatedStudentIds.size} बिना सीट" else "",
                                "Seating Plan: ${seating.allocations.size} allocated (${seating.allocationMode.englishLabel})" +
                                    if (seating.unallocatedStudentIds.isNotEmpty()) " • ${seating.unallocatedStudentIds.size} unallocated" else ""
                            ),
                            style = DesignTokens.Type.scaledTextStyle(
                                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                isHindi = isHindi
                            ),
                            color = statusColors.content,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignTokens.Spacing.md)
                        )
                    }
                }
            }

            if (rooms.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.MeetingRoom,
                        title = p10Label(isHindi, "कोई परीक्षा कक्ष नहीं", "No exam rooms added"),
                        message = p10Label(isHindi, "कृपया पहले परीक्षा कक्ष और सीट क्षमता जोड़ें।", "Please define exam rooms and capacity first."),
                        isHindi = isHindi
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        rooms.forEach { room ->
                            val count = seating?.allocations?.count { it.roomId == room.id } ?: 0
                            GlassChip(
                                label = "${room.roomName} ($count/${room.capacity})",
                                selected = selectedRoom?.id == room.id,
                                onClick = { selectedRoomId = room.id }
                            )
                        }
                    }
                }

                if (selectedRoom != null) {
                    item {
                        InfoCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedRoom.roomName,
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            isHindi = isHindi
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = suiteUiFmt(isHindi, "क्षमता: {0} • आवंटित: {1}", "Capacity: {0} • Occupied: {1}", selectedRoom.capacity, roomAllocations.size),
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.bodySmall,
                                            isHindi = isHindi
                                        ),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (canEdit) {
                                    IconButton(
                                        onClick = { onDeleteRoom(selectedRoom) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = p10Label(isHindi, "कक्ष हटाएँ", "Delete room"),
                                            tint = colors.negativeAmount
                                        )
                                    }
                                }
                            }

                            AdaptiveActionRow(
                                actions = buildList {
                                    add(
                                        AdaptiveActionItem(
                                            id = "print_room",
                                            label = "PDF",
                                            icon = Icons.Default.PictureAsPdf,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = { onPrintRoomSeating(selectedRoom) },
                                            testTag = "exams_print_seating_button"
                                        )
                                    )
                                    if (canEdit) {
                                        add(
                                            AdaptiveActionItem(
                                                id = "edit_room",
                                                label = p10Label(isHindi, "संपादित करें", "Edit"),
                                                icon = Icons.Default.EventSeat,
                                                variant = GlassButtonVariant.Secondary,
                                                onClick = { onEditRoom(selectedRoom) }
                                            )
                                        )
                                    }
                                },
                                collapseToOverflowWhenTight = false,
                                testTagPrefix = "exams_room"
                            )
                        }
                    }

                    items(roomAllocations, key = { "${it.roomId}_${it.studentDocId}" }) { alloc ->
                        val resolvedStu = entityLookup.resolveStudent(
                            studentIdOrKey = alloc.studentDocId,
                            storedName = alloc.studentName,
                            storedClassName = alloc.className,
                            storedSection = alloc.section,
                            storedRollNo = alloc.rollNo,
                            storedAdmNo = alloc.studentAdmNo
                        )
                        InfoCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                                ) {
                                    Text(
                                        text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "सीट #{0} • {1}", "Seat #{0} • {1}", alloc.seatNumber, resolvedStu.displayNameWithStatus),
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            isHindi = isHindi
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = p10Fmt(
                                            com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
                                            "कक्षा {0}-{1} • रोल {2} • प्रवेश {3}",
                                            "Class {0}-{1} • Roll {2} • Adm {3}",
                                            resolvedStu.className,
                                            resolvedStu.section,
                                            resolvedStu.rollNo,
                                            resolvedStu.admNo
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.bodySmall,
                                            isHindi = isHindi
                                        ),
                                        color = colors.textSecondary
                                    )
                                }
                                if (canEdit && rooms.size > 1) {
                                    TextActionButton(
                                        text = p10Label(isHindi, "बदलें", "Move"),
                                        onClick = { onMoveStudent(alloc) },
                                        leadingIcon = Icons.Default.SwapHoriz,
                                        isHindi = isHindi
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canEdit) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                AdaptiveActionRow(
                    actions = listOf(
                        AdaptiveActionItem(
                            id = "add_room",
                            label = p10Label(isHindi, "कक्ष जोड़ें", "Add Room"),
                            icon = Icons.Default.MeetingRoom,
                            variant = GlassButtonVariant.Secondary,
                            onClick = onAddRoom,
                            testTag = "exams_add_room_button"
                        ),
                        AdaptiveActionItem(
                            id = "alloc_seating",
                            label = p10Label(isHindi, "ऑटो सीटिंग", "Auto-Allocate"),
                            icon = Icons.Default.AutoAwesome,
                            variant = GlassButtonVariant.Primary,
                            enabled = rooms.isNotEmpty(),
                            onClick = onOpenAllocateDialog,
                            testTag = "exams_allocate_seating_button"
                        )
                    ),
                    collapseToOverflowWhenTight = false,
                    testTagPrefix = "exams_seating_bar"
                )
            }
        }
    }
}


