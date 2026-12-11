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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ExamCategoryType
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEngine
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatAllocation
import com.example.domain.ExamSeatingRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SeatingAllocationMode
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.util.AdmitCardStudentItem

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
                title = p10Label(isHindi, "परीक्षा व प्रवेश पत्र (Exams)", "Exams & Admit Cards"),
                subtitle = "${uiState.activeSchool.name} • $session",
                onNavigationClick = onBack,
                backTestTag = "exams_back_button",
                applyStatusBarInsets = false,
                actions = {
                    BilingualLanguageToggleChip(
                        isHindi = isHindi,
                        onToggle = { viewModel.toggleHindiLabels() },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )

            if (!uiState.canViewExams) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.lg),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = p10Label(isHindi, "आपको परीक्षा मॉड्यूल की अनुमति नहीं है।", "You do not have access to the Exams module."),
                        message = ""
                    )
                }
                return@Column
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = spacing.md, vertical = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canEdit) {
                    GlassButton(
                        text = p10Label(isHindi, "नई परीक्षा", "New Exam"),
                        onClick = { showCreateExamDialog = true },
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.Add,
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
                        .padding(spacing.lg),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = p10Label(
                            isHindi,
                            "इस सत्र ($session) में अभी कोई परीक्षा नहीं बनी है।",
                            "No exam schedule created for session $session yet."
                        ),
                        message = p10Label(
                            isHindi,
                            "समय-सारणी, बैठक और प्रवेश पत्र बनाने के लिए नई परीक्षा शुरू करें।",
                            "Create your first exam to manage papers, seating rooms, invigilator duties, and admit cards."
                        ),
                        actionLabel = if (canEdit) p10Label(isHindi, "पहली परीक्षा बनाएँ", "Create First Exam") else null,
                        onAction = if (canEdit) { { showCreateExamDialog = true } } else null
                    )
                }
            } else {
                val tabs = listOf(
                    p10Label(isHindi, "समय-सारणी (Schedule)", "Schedule") to "exams_tab_0",
                    p10Label(isHindi, "कक्ष व बैठक (Seating)", "Rooms & Seating") to "exams_tab_1",
                    p10Label(isHindi, "कक्ष निरीक्षक (Duties)", "Invigilators") to "exams_tab_2",
                    p10Label(isHindi, "प्रवेश पत्र (Admit Cards)", "Admit Cards") to "exams_tab_3"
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

    if (movingSeatStudent != null && selectedSeating != null) {
        val alloc = movingSeatStudent!!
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
            title = p10Label(isHindi, "कक्ष बदलें: ${resolvedStu.displayNameWithStatus}", "Move ${resolvedStu.displayNameWithStatus}"),
            confirmLabel = "Close",
            onConfirm = { movingSeatStudent = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${resolvedStu.className}-${resolvedStu.section} (Roll ${resolvedStu.rollNo}) • Current: ${alloc.roomName} Seat #${alloc.seatNumber}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                schoolRooms.filter { it.id != alloc.roomId }.forEach { room ->
                    GlassButton(
                        text = "${room.roomName} (Capacity ${room.capacity})",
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

    if (changingDuty != null) {
        val duty = changingDuty!!
        val teachers = uiState.effectivePhase11Teachers.filter { it.active }.sortedBy { it.name }
        GlassDialog(
            onDismissRequest = { changingDuty = null },
            title = p10Label(isHindi, "निरीक्षक बदलें", "Change Invigilator"),
            confirmLabel = "Cancel",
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
                        text = if (onLeave) "${t.name} (On Leave)" else t.name,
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

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(spacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                KeyNumberSummaryCard(
                    title = exam.title,
                    keyValue = "${exam.entries.size}",
                    keyLabel = p10Label(isHindi, "कुल पेपर", "Total papers"),
                    subtitle = p10Label(
                        isHindi,
                        "सत्र सीमा: ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(minDate, true)} से ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(maxDate, true)}",
                        "Session range: ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(minDate, false)} to ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(maxDate, false)}"
                    ),
                    leadingIcon = Icons.Default.CalendarMonth,
                    trailingAction = if (canEdit) {
                        {
                            IconButton(
                                onClick = onDeleteExam,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete exam", tint = colors.negativeAmount)
                            }
                        }
                    } else null,
                    details = listOf(
                        SummaryDetailMetric("Selected Class", selectedClass.ifBlank { "All" }),
                        SummaryDetailMetric("Papers Shown", "${filteredEntries.size}")
                    )
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    classesInExam.forEach { cls ->
                        GlassChip(
                            label = "Class $cls",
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
                        message = p10Label(
                            isHindi,
                            "कक्षा $selectedClass के लिए अभी कोई पेपर नहीं जुड़ा है। नीचे 'पेपर जोड़ें' दबाएँ।",
                            "No papers scheduled for Class $selectedClass yet. Tap 'Add Paper' below."
                        )
                    )
                }
            } else {
                items(filteredEntries, key = { it.entryId }) { entry ->
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${entry.subjectName} • Class ${entry.className}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(entry.dateIso, isHindi)} • ${entry.startTime} - ${entry.endTime} • Max ${entry.maxMarks}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (canEdit) {
                                IconButton(
                                    onClick = { onRemovePaper(entry.entryId) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove paper", tint = colors.negativeAmount)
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
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    var selectedRoomId by remember(rooms) { mutableStateOf(rooms.firstOrNull()?.id.orEmpty()) }
    val selectedRoom = rooms.firstOrNull { it.id == selectedRoomId } ?: rooms.firstOrNull()
    val roomAllocations = remember(seating, selectedRoom?.id) {
        seating?.allocations
            ?.filter { it.roomId == selectedRoom?.id }
            ?.sortedBy { it.seatNumber }
            .orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(spacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (seating != null) {
                item {
                    val complete = seating.unallocatedStudentIds.isEmpty()
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        tintOverride = if (complete) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                        borderOverride = BorderStroke(
                            1.dp,
                            (if (complete) colors.positiveAmount else colors.warningMoneyDue).copy(alpha = 0.4f)
                        ),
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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }
            }

            if (rooms.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.MeetingRoom,
                        title = p10Label(isHindi, "कोई परीक्षा कक्ष नहीं", "No exam rooms added"),
                        message = p10Label(isHindi, "कृपया पहले परीक्षा कक्ष और सीट क्षमता जोड़ें।", "Please define exam rooms and capacity first.")
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        GlassCard(intensity = GlassIntensity.Regular) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedRoom.roomName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Capacity: ${selectedRoom.capacity} • Occupied: ${roomAllocations.size}",
                                            style = MaterialTheme.typography.bodySmall,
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
                                            Icon(Icons.Default.Delete, contentDescription = "Delete room", tint = colors.negativeAmount)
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
                                                    label = "Edit",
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
                        GlassCard(intensity = GlassIntensity.Regular) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Seat #${alloc.seatNumber} • ${resolvedStu.displayNameWithStatus}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Class ${resolvedStu.className}-${resolvedStu.section} • Roll ${resolvedStu.rollNo} • Adm ${resolvedStu.admNo}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                if (canEdit && rooms.size > 1) {
                                    GlassButton(
                                        text = p10Label(isHindi, "बदलें", "Move"),
                                        onClick = { onMoveStudent(alloc) },
                                        variant = GlassButtonVariant.Text,
                                        leadingIcon = Icons.Default.SwapHoriz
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamInvigilatorDutiesTab(
    exam: ExamScheduleRecord,
    duties: List<ExamInvigilatorDutyRecord>,
    entityLookup: com.example.domain.EntityLookup,
    canEdit: Boolean,
    isHindi: Boolean,
    onAutoAssign: () -> Unit,
    onChangeDutyTeacher: (ExamInvigilatorDutyRecord) -> Unit,
    onPrintDutyList: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var groupByTeacher by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(spacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "तिथि व कक्ष अनुसार", "By Date & Room"),
                        selected = !groupByTeacher,
                        onClick = { groupByTeacher = false }
                    )
                    GlassChip(
                        label = p10Label(isHindi, "शिक्षक अनुसार (${duties.map { it.teacherId }.distinct().size})", "By Teacher"),
                        selected = groupByTeacher,
                        onClick = { groupByTeacher = true }
                    )
                }
            }

            if (duties.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.AssignmentInd,
                        title = p10Label(isHindi, "कोई ड्यूटी आवंटित नहीं", "No invigilator duties assigned"),
                        message = p10Label(
                            isHindi,
                            "नीचे 'ऑटो ड्यूटी लगाएँ' दबाएँ — छुट्टी पर रहने वाले शिक्षक अपने आप छूट जाएँगे।",
                            "Tap Auto-Assign below to balance duties while automatically avoiding teachers on leave."
                        )
                    )
                }
            } else if (!groupByTeacher) {
                items(duties, key = { it.id }) { duty ->
                    val resolvedTeacher = entityLookup.resolveTeacher(
                        teacherId = duty.teacherId,
                        storedName = duty.teacherName,
                        teacherUid = duty.teacherUid
                    )
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(duty.dateIso, isHindi)} • ${duty.startTime}-${duty.endTime} • ${duty.roomName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primaryAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = resolvedTeacher.displayNameWithStatus + if (duty.assignedManually) " (Manual)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            if (canEdit) {
                                GlassButton(
                                    text = p10Label(isHindi, "बदलें", "Change"),
                                    onClick = { onChangeDutyTeacher(duty) },
                                    variant = GlassButtonVariant.Text
                                )
                            }
                        }
                    }
                }
            } else {
                val grouped = duties.groupBy {
                    entityLookup.resolveTeacher(
                        teacherId = it.teacherId,
                        storedName = it.teacherName,
                        teacherUid = it.teacherUid
                    ).displayNameWithStatus
                }.entries.sortedBy { it.key }
                items(grouped, key = { it.key }) { (teacherName, list) ->
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "$teacherName (${list.size} duties)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            list.forEach { d ->
                                Text(
                                    text = "• ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(d.dateIso, isHindi)} (${d.startTime}-${d.endTime}) — ${d.roomName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        StickyGlassActionBar(applyNavigationBarInsets = false) {
            AdaptiveActionRow(
                actions = buildList {
                    if (canEdit) {
                        add(
                            AdaptiveActionItem(
                                id = "auto_assign",
                                label = p10Label(isHindi, "ऑटो ड्यूटी लगाएँ", "Auto-Assign"),
                                icon = Icons.Default.AssignmentInd,
                                variant = GlassButtonVariant.Primary,
                                onClick = onAutoAssign,
                                testTag = "exams_auto_assign_duties_button"
                            )
                        )
                    }
                    add(
                        AdaptiveActionItem(
                            id = "print_duties",
                            label = p10Label(isHindi, "ड्यूटी सूची PDF", "Duty List PDF"),
                            icon = Icons.Default.PictureAsPdf,
                            variant = GlassButtonVariant.Secondary,
                            enabled = duties.isNotEmpty(),
                            onClick = onPrintDutyList,
                            testTag = "exams_print_duties_button"
                        )
                    )
                },
                collapseToOverflowWhenTight = false,
                testTagPrefix = "exams_duties_bar"
            )
        }
    }
}

@Composable
private fun ExamAdmitCardsTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    exam: ExamScheduleRecord,
    seating: ExamSeatingRecord?,
    entityLookup: com.example.domain.EntityLookup,
    classNames: List<String>,
    canEdit: Boolean,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val classesAvailable = remember(classNames, exam.entries) {
        (classNames + exam.entries.map { it.className }).distinct()
    }
    var selectedClass by remember(classesAvailable) { mutableStateOf(classesAvailable.firstOrNull().orEmpty()) }
    var thresholdText by remember(exam.id, exam.withholdAdmitCardAboveDuesRs) {
        mutableStateOf(if (exam.withholdAdmitCardAboveDuesRs > 0) exam.withholdAdmitCardAboveDuesRs.toString() else "")
    }

    val schoolLongId = uiState.schoolRecordsByDocId[exam.schoolId]?.stableId ?: uiState.activeSchool.id
    val classStudents = remember(uiState.allStudents, schoolLongId, selectedClass) {
        uiState.allStudents
            .filter { it.schoolId == schoolLongId && com.example.domain.StudentLifecycle.isActive(it) && it.className.equals(selectedClass, ignoreCase = true) }
            .map { st -> uiState.studentDocIdFor(st.id).ifBlank { st.admNo } to st }
    }
    val duesMap = remember(uiState.effectivePhase11FeeReceipts, uiState.effectivePhase11FeeStructures, uiState.effectivePhase11FeeOverrides, exam.schoolId, exam.session, classStudents) {
        viewModel.computeStudentFeeDuesMapForSchool(exam.schoolId, exam.session)
    }
    val eligibilities = remember(exam, classStudents, duesMap, seating) {
        ExamScheduleEngine.evaluateAdmitCardEligibility(exam, classStudents, duesMap, seating)
    }
    val classEntries = remember(exam.entries, selectedClass) {
        exam.entries.filter { it.className.equals(selectedClass, ignoreCase = true) }
    }
    val printable = remember(eligibilities) { eligibilities.filter { it.canPrint } }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(spacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = p10Label(isHindi, "फीस बकाया चेतावनी (वैकल्पिक)", "Fee Dues Withhold Warning (Optional)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = thresholdText,
                                    onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() } },
                                    label = p10Label(isHindi, "बकाया सीमा ₹ (0 = बंद)", "Withhold above ₹ (0 = Off)"),
                                    singleLine = true,
                                    enabled = canEdit,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                            if (canEdit) {
                                GlassButton(
                                    text = p10Label(isHindi, "सेट करें", "Apply"),
                                    onClick = {
                                        viewModel.updateExamDuesWithholdThreshold(exam, thresholdText.toIntOrNull() ?: 0)
                                    },
                                    variant = GlassButtonVariant.Secondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            classesAvailable.forEach { cls ->
                                GlassChip(
                                    label = "Class $cls",
                                    selected = selectedClass == cls,
                                    onClick = { selectedClass = cls }
                                )
                            }
                        }
                    }
                }
            }

            if (eligibilities.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.Badge,
                        title = "No eligible students",
                        message = "No active students found in Class $selectedClass."
                    )
                }
            } else {
                items(eligibilities, key = { it.studentDocId }) { el ->
                    val withheldActive = el.isWithheldByDues && !el.isOverriddenByAdmin
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        tintOverride = if (withheldActive) colors.negativeAmountContainer.copy(alpha = 0.7f) else null,
                        borderOverride = if (withheldActive) BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.5f)) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val resolvedClass = entityLookup.resolveClassForStudent(el.student)
                                Text(
                                    text = "${el.student.name} (Roll ${el.student.rollNo} • ${resolvedClass.classSectionLabel})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                val seatTxt = el.seat?.let { "${it.roomName} • Seat #${it.seatNumber}" } ?: "Room TBA"
                                Text(
                                    text = "$seatTxt • Fee Due: ₹${el.totalFeeDueRs}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                if (el.isWithheldByDues) {
                                    Text(
                                        text = if (el.isOverriddenByAdmin) {
                                            p10Label(isHindi, "स्वामी अनुमति द्वारा स्वीकृत (Override)", "Allowed via Owner Override")
                                        } else {
                                            p10Label(isHindi, "चेतावनी: बकाया ₹${el.totalFeeDueRs} > ₹${exam.withholdAdmitCardAboveDuesRs}", "Warning: Dues ₹${el.totalFeeDueRs} > ₹${exam.withholdAdmitCardAboveDuesRs}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (el.isOverriddenByAdmin) colors.positiveAmount else colors.negativeAmount,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (el.isWithheldByDues && uiState.isAdmin) {
                                GlassButton(
                                    text = if (el.isOverriddenByAdmin) "Revoke" else "Override",
                                    onClick = { viewModel.toggleAdmitCardDuesOverride(exam, el.studentDocId) },
                                    variant = GlassButtonVariant.Secondary
                                )
                            }
                        }
                    }
                }
            }
        }

        StickyGlassActionBar(
            summaryText = "Class $selectedClass Ready",
            summaryValue = "${printable.size}/${eligibilities.size}",
            applyNavigationBarInsets = false
        ) {
            GlassButton(
                text = p10Label(
                    isHindi,
                    "कक्षा $selectedClass के प्रवेश पत्र PDF (${printable.size}/${eligibilities.size})",
                    "Print Class $selectedClass Admit Cards (${printable.size}/${eligibilities.size})"
                ),
                onClick = {
                    val items = printable.map { el ->
                        AdmitCardStudentItem(
                            student = el.student,
                            seat = el.seat,
                            entries = classEntries
                        )
                    }
                    viewModel.generateClassAdmitCardsPdf(exam, selectedClass, items)
                },
                enabled = printable.isNotEmpty(),
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.Badge,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exams_print_admit_cards_button")
            )
        }
    }
}

@Composable
private fun CreateExamDialog(
    session: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (ExamCategoryType, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(ExamCategoryType.UT_I) }
    var customTitle by remember { mutableStateOf(ExamCategoryType.UT_I.englishLabel) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "नई परीक्षा बनाएँ ($session)", "Create Exam ($session)"),
        confirmLabel = p10Label(isHindi, "बनाएँ", "Create"),
        onConfirm = { onSave(selectedType, customTitle) },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExamCategoryType.entries.forEach { t ->
                    GlassChip(
                        label = t.englishLabel,
                        selected = selectedType == t,
                        onClick = {
                            selectedType = t
                            if (t != ExamCategoryType.CUSTOM) customTitle = t.englishLabel
                            else customTitle = ""
                        }
                    )
                }
            }
            GlassTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = p10Label(isHindi, "परीक्षा का नाम", "Exam Title"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AddExamPaperDialog(
    exam: ExamScheduleRecord,
    classNames: List<String>,
    uiState: SchoolUiState,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Int, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale
    var selectedClass by remember { mutableStateOf(classNames.firstOrNull().orEmpty()) }
    var subjectName by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var startTime by remember { mutableStateOf("09:00") }
    var endTime by remember { mutableStateOf("12:00") }
    var maxMarks by remember { mutableStateOf("100") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val quickSubjects = remember(uiState.subjects, uiState.activeSchool.id) {
        uiState.subjects.map { it.name }.distinct().take(12)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "परीक्षा पेपर जोड़ें", "Add Exam Paper"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            onSave(selectedClass, subjectName, dateIso, startTime, endTime, maxMarks.toIntOrNull() ?: 100) {
                errorText = it
            }
        },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                classNames.forEach { cls ->
                    GlassChip(
                        label = "Class $cls",
                        selected = selectedClass == cls,
                        onClick = { selectedClass = cls }
                    )
                }
            }
            GlassTextField(
                value = subjectName,
                onValueChange = { subjectName = it; errorText = null },
                label = p10Label(isHindi, "विषय (Subject)", "Subject"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (quickSubjects.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickSubjects.forEach { s ->
                        GlassChip(
                            label = s,
                            selected = subjectName.equals(s, ignoreCase = true),
                            onClick = { subjectName = s; errorText = null }
                        )
                    }
                }
            }
            val incompleteChapters = remember(
                selectedClass,
                subjectName,
                uiState.curriculumPlansBySchool,
                uiState.activeSchoolDocId,
                uiState.filter.session
            ) {
                uiState.incompleteChaptersForExam(selectedClass, subjectName)
            }
            if (incompleteChapters != null) {
                Surface(
                    color = if (incompleteChapters > 0) colors.warningMoneyDueContainer else colors.positiveAmountContainer,
                    shape = RoundedCornerShape(radii.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_paper_curriculum_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = if (incompleteChapters > 0) colors.warningMoneyDue else colors.positiveAmount,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "अभी पूर्ण न हुए अध्याय: $incompleteChapters (केवल जानकारी हेतु)",
                                "Chapters not completed yet: $incompleteChapters (info only)"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (incompleteChapters > 0) colors.warningMoneyDue else colors.positiveAmount
                        )
                    }
                }
            }
            GlassTextField(
                value = dateIso,
                onValueChange = { dateIso = it; errorText = null },
                label = p10Label(isHindi, "तिथि (YYYY-MM-DD)", "Date (YYYY-MM-DD)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassTextField(
                            value = startTime,
                            onValueChange = { startTime = it; errorText = null },
                            label = "Start (HH:mm)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GlassTextField(
                            value = endTime,
                            onValueChange = { endTime = it; errorText = null },
                            label = "End (HH:mm)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = startTime,
                                onValueChange = { startTime = it; errorText = null },
                                label = "Start (HH:mm)",
                                singleLine = true
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = endTime,
                                onValueChange = { endTime = it; errorText = null },
                                label = "End (HH:mm)",
                                singleLine = true
                            )
                        }
                    }
                }
            }
            GlassTextField(
                value = maxMarks,
                onValueChange = { maxMarks = it.filter { ch -> ch.isDigit() } },
                label = "Max Marks",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            if (errorText != null) {
                Surface(color = colors.negativeAmountContainer, shape = RoundedCornerShape(radii.sm)) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = colors.negativeAmount, modifier = Modifier.size(18.dp))
                        Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = colors.negativeAmount)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamRoomDialog(
    existing: ExamRoomRecord?,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Int, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    var name by remember { mutableStateOf(existing?.roomName.orEmpty()) }
    var cap by remember { mutableStateOf((existing?.capacity ?: 30).toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "नया परीक्षा कक्ष", "Add Exam Room") else p10Label(isHindi, "कक्ष संपादित करें", "Edit Exam Room"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = { onSave(name, cap.toIntOrNull() ?: 0) { errorText = it } },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it; errorText = null },
                label = p10Label(isHindi, "कक्ष का नाम (जैसे Room 101)", "Room Name (e.g. Room 101)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = cap,
                onValueChange = { cap = it.filter { ch -> ch.isDigit() }; errorText = null },
                label = p10Label(isHindi, "सीट क्षमता", "Seat Capacity"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            if (errorText != null) {
                Text(errorText!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AllocateSeatingDialog(
    exam: ExamScheduleRecord,
    classNames: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<String>, SeatingAllocationMode) -> Unit
) {
    val colors = AppTheme.colors
    var mode by remember { mutableStateOf(SeatingAllocationMode.BY_ROLL_NUMBER) }
    val selected = remember {
        mutableStateListOf<String>().apply {
            val fromExam = exam.entries.map { it.className }.distinct()
            addAll(fromExam.ifEmpty { classNames })
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "ऑटो सीटिंग आवंटन", "Auto-Allocate Seating"),
        confirmLabel = p10Label(isHindi, "सीटिंग बनाएँ", "Allocate"),
        onConfirm = { onConfirm(selected.toList(), mode) },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                p10Label(isHindi, "बैठने का तरीका चुनें:", "Choose seating mode:"),
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            SeatingAllocationMode.entries.forEach { m ->
                GlassChip(
                    label = if (isHindi) m.hindiLabel else m.englishLabel,
                    selected = mode == m,
                    onClick = { mode = m },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(color = colors.solidBorder)
            Text(
                p10Label(isHindi, "शामिल कक्षाएँ:", "Include classes:"),
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                classNames.forEach { cls ->
                    val isSel = cls in selected
                    GlassChip(
                        label = "Class $cls",
                        selected = isSel,
                        onClick = {
                            if (isSel) selected.remove(cls) else selected.add(cls)
                        }
                    )
                }
            }
        }
    }
}
