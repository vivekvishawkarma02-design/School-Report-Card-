package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DayOfWeekCode
import com.example.domain.FreeTeacherEntry
import com.example.domain.TeacherSetupValidator
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.example.util.PdfExportHelper
import com.example.util.TimetablePrintOrientation

// =============================================================================
// 1. TEACHER TIMETABLE TAB (All schools combined)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TeacherTimetableTab(
    uiState: SchoolUiState,
    selectedTeacherId: String,
    onSelectTeacherId: (String) -> Unit,
    clashCellIds: Set<String>,
    onJumpToCell: (TimetableCell) -> Unit,
    onPrintTeacher: () -> Unit
) {
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val teachers = remember(uiState.teachers, uiState.timetableCells) {
        uiState.availableTimetableTeachers()
    }
    val selectedTeacher = teachers.firstOrNull { it.id == selectedTeacherId } ?: teachers.firstOrNull()

    if (selectedTeacher == null) {
        EmptyState(
            icon = AppIcons.Teacher,
            title = "No teachers available",
            message = "Add teachers in Teachers & Setup or schedule timetable periods."
        )
        return
    }

    val summary = remember(
        selectedTeacher.id,
        uiState.filter.session,
        uiState.activeSessionTimetableCells,
        uiState.effectivePeriodStructuresBySchool,
        uiState.schoolNamesByDocId,
        uiState.teachers
    ) {
        TimetableEngine.buildTeacherTimetable(
            teacherId = selectedTeacher.id,
            fallbackTeacherName = selectedTeacher.name,
            teacherProfile = uiState.teachers.firstOrNull { it.id == selectedTeacher.id },
            session = uiState.filter.session,
            cellsInSession = uiState.activeSessionTimetableCells,
            periodStructuresBySchool = uiState.effectivePeriodStructuresBySchool,
            schoolNamesById = uiState.schoolNamesByDocId
        )
    }

    val primarySchoolDocId = selectedTeacher.schoolIds.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: uiState.activeSchoolDocId
    val primaryStructure = remember(primarySchoolDocId, uiState.effectivePeriodStructuresBySchool) {
        uiState.periodStructureForSchool(primarySchoolDocId)
    }
    val gridRows = remember(primaryStructure) { TimetableEngine.buildGridRows(primaryStructure) }
    val workingDays = remember(primaryStructure) {
        primaryStructure.workingDays.sortedBy { it.sortOrder }.ifEmpty { DayOfWeekCode.defaultWorkingDays }
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var forceMatrixView by remember { mutableStateOf(false) }
    var selectedDayCard by remember(workingDays) { mutableStateOf(workingDays.first()) }
    LaunchedEffect(workingDays) {
        if (selectedDayCard !in workingDays) selectedDayCard = workingDays.first()
    }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val usedCellIds = remember(summary, gridRows, workingDays) {
        val matched = mutableSetOf<String>()
        gridRows.filter { it.isEditablePeriodRow }.forEach { row ->
            workingDays.forEach { day ->
                val daySlot = row.slotByDay[day] ?: return@forEach
                val item = summary.itemsByDay[day].orEmpty().firstOrNull { candidate ->
                    candidate.cell.id !in matched && (
                        candidate.cell.slotId == daySlot.id ||
                            TimetableEngine.slotsOverlap(candidate.startMinutes, candidate.endMinutes, daySlot.startMinutes, daySlot.endMinutes)
                        )
                }
                if (item != null) matched.add(item.cell.id)
            }
        }
        matched
    }
    val extraShiftItems = remember(summary, usedCellIds) {
        summary.itemsByDay.values.flatten().filter { it.cell.id !in usedCellIds }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useCardsByDefault = maxWidth < 460.dp || fontScale > AdaptiveLayoutRules.LARGE_FONT_SCALE_THRESHOLD
        val showMatrix = !useCardsByDefault || forceMatrixView

        Column(modifier = Modifier.fillMaxSize()) {
            GlassCard(
                intensity = GlassIntensity.Regular,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    if (isTight) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactDropdownSelector(
                                label = "Teacher (all schools)",
                                selectedValue = selectedTeacher.name,
                                options = teachers.map { it.name },
                                onSelect = { name ->
                                    teachers.firstOrNull { it.name == name }?.let { onSelectTeacherId(it.id) }
                                },
                                testTag = "tt_teacher_picker"
                            )
                            GlassButton(
                                text = "Teacher PDF",
                                onClick = onPrintTeacher,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Print,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tt_teacher_print_btn")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                CompactDropdownSelector(
                                    label = "Teacher (all schools)",
                                    selectedValue = selectedTeacher.name,
                                    options = teachers.map { it.name },
                                    onSelect = { name ->
                                        teachers.firstOrNull { it.name == name }?.let { onSelectTeacherId(it.id) }
                                    },
                                    testTag = "tt_teacher_picker"
                                )
                            }
                            GlassButton(
                                text = "PDF",
                                onClick = onPrintTeacher,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Print,
                                modifier = Modifier.testTag("tt_teacher_print_btn")
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val loadOver = summary.totalPeriodsPerWeek > summary.weeklyLimit
                        Surface(
                            shape = RoundedCornerShape(AppTheme.radii.pill),
                            color = if (loadOver) colors.negativeAmountContainer else colors.positiveAmountContainer
                        ) {
                            Text(
                                text = "Load: ${summary.totalPeriodsPerWeek}/${summary.weeklyLimit}/wk",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (loadOver) colors.negativeAmount else colors.positiveAmount,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(AppTheme.radii.pill),
                            color = colors.solidSubtleSurface
                        ) {
                            Text(
                                text = "Free: ${summary.freePeriodsPerWeek}/wk",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (useCardsByDefault) {
                            GlassChip(
                                label = if (forceMatrixView) "Cards" else "Grid",
                                selected = forceMatrixView,
                                leadingIcon = if (forceMatrixView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                onClick = { forceMatrixView = !forceMatrixView }
                            )
                        }
                        if (showMatrix) {
                            TimetableZoomControls(zoomScale = zoomScale, onZoomChange = { zoomScale = it })
                        }
                    }
                }
            }

            if (!showMatrix) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("tt_teacher_grid")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        workingDays.forEach { day ->
                            val isOff = day in selectedTeacher.weeklyOffDays
                            GlassChip(
                                label = if (isOff) "${day.shortLabel} (OFF)" else day.shortLabel,
                                selected = selectedDayCard == day,
                                isWarning = isOff,
                                onClick = { selectedDayCard = day }
                            )
                        }
                    }

                    val dayItems = summary.itemsByDay[selectedDayCard].orEmpty().sortedBy { it.startMinutes }
                    val isOff = selectedDayCard in selectedTeacher.weeklyOffDays

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (dayItems.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = AppIcons.Timetable,
                                    title = if (isOff) "${selectedDayCard.fullLabel} is an Off Day" else "No classes on ${selectedDayCard.fullLabel}",
                                    message = if (isOff) "Weekly off day configured in teacher profile." else "All teaching slots are free for this teacher."
                                )
                            }
                        } else {
                            items(dayItems, key = { it.cell.id }) { item ->
                                val hasClash = item.cell.id in clashCellIds
                                GlassCard(
                                    onClick = { onJumpToCell(item.cell) },
                                    intensity = GlassIntensity.Regular,
                                    tintOverride = if (hasClash) colors.negativeAmountContainer else null,
                                    borderOverride = if (hasClash) BorderStroke(1.2.dp, colors.negativeAmount) else null
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "${TeacherSetupValidator.formatMinutes(item.startMinutes)} – ${TeacherSetupValidator.formatMinutes(item.endMinutes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                            AdaptiveTitleText(
                                                text = "${item.className}-${item.section} • ${item.subjectName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (hasClash) colors.negativeAmount else colors.textPrimary,
                                                maxLines = 2
                                            )
                                            Text(
                                                text = item.schoolName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.primaryAccent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val timeColWidth = (86f * zoomScale).dp
                val dayColWidth = (128f * zoomScale).dp
                val headerHeight = 42.dp
                val periodRowHeight = (74f * zoomScale).coerceAtLeast(58f).dp
                val breakRowHeight = (34f * zoomScale).coerceAtLeast(28f).dp

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                if (zoom != 1f) zoomScale = (zoomScale * zoom).coerceIn(0.75f, 1.5f)
                            }
                        }
                        .testTag("tt_teacher_grid")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(timeColWidth)
                                .height(headerHeight)
                                .border(0.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Period",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                        ) {
                            workingDays.forEach { day ->
                                val isOff = day in selectedTeacher.weeklyOffDays
                                Box(
                                    modifier = Modifier
                                        .width(dayColWidth)
                                        .height(headerHeight)
                                        .background(if (isOff) colors.warningMoneyDue else MaterialTheme.colorScheme.primary)
                                        .border(0.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isOff) "${day.shortLabel.uppercase()} (OFF)" else day.shortLabel.uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    val renderedIds = mutableSetOf<String>()
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(vScroll)
                    ) {
                        Column(modifier = Modifier.width(timeColWidth)) {
                            gridRows.forEach { row ->
                                val rowH = if (row.isEditablePeriodRow) periodRowHeight else breakRowHeight
                                Box(
                                    modifier = Modifier
                                        .width(timeColWidth)
                                        .height(rowH)
                                        .background(if (row.isEditablePeriodRow) colors.solidSurface else colors.solidSubtleSurface)
                                        .border(0.5.dp, colors.solidBorder)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            row.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            row.timeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = colors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                        ) {
                            gridRows.forEach { row ->
                                val rowH = if (row.isEditablePeriodRow) periodRowHeight else breakRowHeight
                                if (!row.isEditablePeriodRow) {
                                    Box(
                                        modifier = Modifier
                                            .width(dayColWidth * workingDays.size)
                                            .height(rowH)
                                            .background(colors.solidSubtleSurface.copy(alpha = 0.8f))
                                            .border(0.5.dp, colors.solidBorder),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${row.label} (${row.timeLabel})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                } else {
                                    Row {
                                        workingDays.forEach { day ->
                                            val daySlot = row.slotByDay[day]
                                            val matched = if (daySlot != null) {
                                                summary.itemsByDay[day].orEmpty().firstOrNull { item ->
                                                    item.cell.id !in renderedIds && (
                                                        item.cell.slotId == daySlot.id ||
                                                            TimetableEngine.slotsOverlap(item.startMinutes, item.endMinutes, daySlot.startMinutes, daySlot.endMinutes)
                                                        )
                                                }
                                            } else null
                                            if (matched != null) renderedIds.add(matched.cell.id)
                                            val hasClash = matched != null && matched.cell.id in clashCellIds
                                            val isOff = day in selectedTeacher.weeklyOffDays

                                            Box(
                                                modifier = Modifier
                                                    .width(dayColWidth)
                                                    .height(rowH)
                                                    .background(
                                                        when {
                                                            hasClash -> colors.negativeAmountContainer
                                                            isOff -> colors.warningMoneyDueContainer.copy(alpha = 0.55f)
                                                            matched != null -> colors.solidSurface
                                                            else -> colors.solidSubtleSurface.copy(alpha = 0.25f)
                                                        }
                                                    )
                                                    .border(
                                                        width = if (hasClash) 1.2.dp else 0.5.dp,
                                                        color = if (hasClash) colors.negativeAmount else colors.solidBorder
                                                    )
                                                    .then(
                                                        if (matched != null) Modifier.clickable { onJumpToCell(matched.cell) } else Modifier
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (matched != null) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                                    ) {
                                                        Text(
                                                            text = "${matched.className}-${matched.section} • ${TimetableEngine.shortSubjectName(matched.subjectName)}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (hasClash) colors.negativeAmount else colors.textPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = matched.schoolName,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.primaryAccent,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${TeacherSetupValidator.formatMinutes(matched.startMinutes)}–${TeacherSetupValidator.formatMinutes(matched.endMinutes)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontSize = 9.sp,
                                                            color = colors.textSecondary,
                                                            maxLines = 1
                                                        )
                                                    }
                                                } else {
                                                    Text(
                                                        text = if (isOff) "Off" else if (daySlot == null) "—" else "Free",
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
                    }
                }
            }

            if (extraShiftItems.isNotEmpty()) {
                GlassSurface(
                    shape = RoundedCornerShape(0.dp),
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Additional School Shift Periods (${extraShiftItems.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryAccent
                        )
                        extraShiftItems.forEach { item ->
                            Text(
                                text = "• ${item.day.shortLabel} ${TeacherSetupValidator.formatMinutes(item.startMinutes)}–${TeacherSetupValidator.formatMinutes(item.endMinutes)} • ${item.className}-${item.section} ${item.subjectName} (${item.schoolName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.clickable { onJumpToCell(item.cell) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. MASTER TIMETABLE TAB (One school: rows = class-section, columns = day x period)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MasterTimetableTab(
    uiState: SchoolUiState,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit,
    clashCellIds: Set<String>,
    onJumpToClassSection: (String, String) -> Unit,
    onJumpToCell: (TimetableCell) -> Unit,
    onPrintMaster: () -> Unit
) {
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val schoolLongId = uiState.schoolDocIdByLongId.entries.firstOrNull { it.value == selectedSchoolDocId }?.key
        ?: uiState.activeSchool.id
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = selectedSchoolDocId)
    val periodStructure = remember(selectedSchoolDocId, uiState.effectivePeriodStructuresBySchool) {
        uiState.periodStructureForSchool(selectedSchoolDocId)
    }
    val workingDays = remember(periodStructure) {
        periodStructure.workingDays.sortedBy { it.sortOrder }.ifEmpty { DayOfWeekCode.defaultWorkingDays }
    }
    val dayColumns = remember(periodStructure, workingDays) {
        workingDays.map { day ->
            day to periodStructure.slotsFor(day).filter { it.type.countsAsTeachingPeriod }
        }.filter { it.second.isNotEmpty() }
    }
    val flatCols = remember(dayColumns) {
        dayColumns.flatMap { (day, slots) ->
            slots.mapIndexed { idx, slot -> Triple(day, idx + 1, slot) }
        }
    }

    val classSectionRows = remember(
        schoolLongId,
        selectedSchoolDocId,
        uiState.schoolClasses,
        uiState.allStudents,
        uiState.classAssignments,
        uiState.activeSessionTimetableCells
    ) {
        val classes = uiState.classesForSchool(schoolLongId)
        classes.flatMap { cls ->
            uiState.sectionsForSchoolClass(schoolLongId, cls.name).map { sec ->
                val map = uiState.activeSessionTimetableCells
                    .filter {
                        it.schoolId == selectedSchoolDocId &&
                            it.className.equals(cls.name, ignoreCase = true) &&
                            it.section.equals(sec, ignoreCase = true)
                    }
                    .associateBy { it.day to it.slotId }
                Triple(cls.name, sec, map)
            }
        }
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var forceMatrixView by remember { mutableStateOf(false) }
    var selectedDayCard by remember(workingDays) { mutableStateOf(workingDays.first()) }
    LaunchedEffect(workingDays) {
        if (selectedDayCard !in workingDays) selectedDayCard = workingDays.first()
    }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useCardsByDefault = maxWidth < 460.dp || fontScale > AdaptiveLayoutRules.LARGE_FONT_SCALE_THRESHOLD
        val showMatrix = !useCardsByDefault || forceMatrixView

        Column(modifier = Modifier.fillMaxSize()) {
            GlassCard(
                intensity = GlassIntensity.Regular,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    if (isTight) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (uiState.activeSchools.size > 1) {
                                CompactDropdownSelector(
                                    label = "School",
                                    selectedValue = uiState.schoolNameByDocId(selectedSchoolDocId),
                                    options = uiState.activeSchools.map { it.name },
                                    onSelect = { picked ->
                                        uiState.activeSchools.firstOrNull { it.name == picked }?.let { s ->
                                            uiState.schoolDocIdByLongId[s.id]?.let(onSelectSchoolDocId)
                                        }
                                    },
                                    testTag = "tt_master_school_picker"
                                )
                            } else {
                                AdaptiveTitleText(
                                    text = uiState.schoolNameByDocId(selectedSchoolDocId),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryAccent,
                                    maxLines = 2
                                )
                            }
                            GlassButton(
                                text = "Master PDF",
                                onClick = onPrintMaster,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Print,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tt_master_print_btn")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.activeSchools.size > 1) {
                                Box(modifier = Modifier.weight(1f)) {
                                    CompactDropdownSelector(
                                        label = "School",
                                        selectedValue = uiState.schoolNameByDocId(selectedSchoolDocId),
                                        options = uiState.activeSchools.map { it.name },
                                        onSelect = { picked ->
                                            uiState.activeSchools.firstOrNull { it.name == picked }?.let { s ->
                                                uiState.schoolDocIdByLongId[s.id]?.let(onSelectSchoolDocId)
                                            }
                                        },
                                        testTag = "tt_master_school_picker"
                                    )
                                }
                            } else {
                                AdaptiveTitleText(
                                    text = uiState.schoolNameByDocId(selectedSchoolDocId),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryAccent,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            GlassButton(
                                text = "Master PDF",
                                onClick = onPrintMaster,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Print,
                                modifier = Modifier.testTag("tt_master_print_btn")
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${classSectionRows.size} class-sections • ${flatCols.size} periods/week",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (useCardsByDefault) {
                            GlassChip(
                                label = if (forceMatrixView) "Cards" else "Matrix",
                                selected = forceMatrixView,
                                leadingIcon = if (forceMatrixView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                onClick = { forceMatrixView = !forceMatrixView }
                            )
                        }
                        if (showMatrix) {
                            TimetableZoomControls(zoomScale = zoomScale, onZoomChange = { zoomScale = it })
                        }
                    }
                }
            }

            if (classSectionRows.isEmpty() || flatCols.isEmpty()) {
                EmptyState(
                    icon = AppIcons.Timetable,
                    title = "No master timetable data",
                    message = "No classes or teaching periods configured for this school.",
                    modifier = Modifier.weight(1f)
                )
                return@Column
            }

            if (!showMatrix) {
                // Stacked Class-Section Cards filtered by Day for phone / large-font readability
                val slotsForSelectedDay = remember(dayColumns, selectedDayCard) {
                    dayColumns.firstOrNull { it.first == selectedDayCard }?.second.orEmpty()
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("tt_master_grid")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        workingDays.forEach { day ->
                            GlassChip(
                                label = day.shortLabel,
                                selected = selectedDayCard == day,
                                onClick = { selectedDayCard = day }
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(classSectionRows, key = { "${it.first}_${it.second}" }) { (cls, sec, cellMap) ->
                            GlassCard(
                                intensity = GlassIntensity.Regular,
                                onClick = { onJumpToClassSection(cls, sec) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AdaptiveTitleText(
                                        text = "Class $cls-$sec",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.primaryAccent,
                                        maxLines = 1
                                    )
                                    val filledCount = slotsForSelectedDay.count { cellMap[selectedDayCard to it.id] != null }
                                    Text(
                                        text = "$filledCount / ${slotsForSelectedDay.size} filled",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                slotsForSelectedDay.forEachIndexed { idx, slot ->
                                    val cell = cellMap[selectedDayCard to slot.id]
                                    val hasClash = cell != null && cell.id in clashCellIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .clickable {
                                                if (cell != null) onJumpToCell(cell) else onJumpToClassSection(cls, sec)
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "P${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent,
                                            modifier = Modifier.width(32.dp)
                                        )
                                        if (cell != null) {
                                            val resolvedTch = entityLookup.resolveTeacher(cell.teacherId, cell.teacherName)
                                            Text(
                                                text = "${cell.subjectName} — ${resolvedTch.shortNameWithStatus}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (hasClash) colors.negativeAmount else colors.textPrimary,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Text(
                                                text = "Free",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val classColWidth = (80f * zoomScale).dp
                val cellColWidth = (74f * zoomScale).coerceAtLeast(56f).dp
                val dayHdrH = 24.dp
                val periodHdrH = 24.dp
                val rowH = (56f * zoomScale).coerceAtLeast(48f).dp

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                if (zoom != 1f) zoomScale = (zoomScale * zoom).coerceIn(0.75f, 1.5f)
                            }
                        }
                        .testTag("tt_master_grid")
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .width(classColWidth)
                                .height(dayHdrH + periodHdrH)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(0.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Class",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                        ) {
                            Row {
                                dayColumns.forEach { (day, slots) ->
                                    Box(
                                        modifier = Modifier
                                            .width(cellColWidth * slots.size)
                                            .height(dayHdrH)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .border(0.7.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            day.shortLabel.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                            Row {
                                flatCols.forEach { (_, pNum, _) ->
                                    Box(
                                        modifier = Modifier
                                            .width(cellColWidth)
                                            .height(periodHdrH)
                                            .background(colors.secondaryAccent)
                                            .border(0.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "P$pNum",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(vScroll)
                    ) {
                        Column(modifier = Modifier.width(classColWidth)) {
                            classSectionRows.forEach { (cls, sec, _) ->
                                Box(
                                    modifier = Modifier
                                        .width(classColWidth)
                                        .height(rowH)
                                        .background(colors.solidSurface)
                                        .border(0.5.dp, colors.solidBorder)
                                        .clickable { onJumpToClassSection(cls, sec) }
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$cls-$sec",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                        ) {
                            classSectionRows.forEach { (cls, sec, cellMap) ->
                                Row {
                                    flatCols.forEach { (day, _, slot) ->
                                        val cell = cellMap[day to slot.id]
                                        val hasClash = cell != null && cell.id in clashCellIds
                                        Box(
                                            modifier = Modifier
                                                .width(cellColWidth)
                                                .height(rowH)
                                                .background(
                                                    when {
                                                        hasClash -> colors.negativeAmountContainer
                                                        cell != null -> colors.solidSurface
                                                        else -> colors.solidSubtleSurface.copy(alpha = 0.25f)
                                                    }
                                                )
                                                .border(
                                                    width = if (hasClash) 1.1.dp else 0.5.dp,
                                                    color = if (hasClash) colors.negativeAmount else colors.solidBorder
                                                )
                                                .clickable {
                                                    if (cell != null) onJumpToCell(cell)
                                                    else onJumpToClassSection(cls, sec)
                                                }
                                                .padding(horizontal = 3.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (cell != null) {
                                                val resolvedTch = entityLookup.resolveTeacher(cell.teacherId, cell.teacherName)
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = TimetableEngine.shortSubjectName(cell.subjectName),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (hasClash) colors.negativeAmount else colors.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontSize = (10.5f * zoomScale.coerceIn(0.85f, 1.2f)).sp
                                                    )
                                                    Text(
                                                        text = resolvedTch.shortNameWithStatus,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (hasClash) colors.negativeAmount else colors.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontSize = (9.5f * zoomScale.coerceIn(0.85f, 1.15f)).sp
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
    }
}

// =============================================================================
// 3. FREE PERIODS TAB (Pick day & period -> list free active teachers across schools)
// =============================================================================

@Composable
internal fun FreePeriodsTab(
    uiState: SchoolUiState,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val structure = remember(selectedSchoolDocId, uiState.effectivePeriodStructuresBySchool) {
        uiState.periodStructureForSchool(selectedSchoolDocId)
    }
    val workingDays = remember(structure) {
        structure.workingDays.sortedBy { it.sortOrder }.ifEmpty { DayOfWeekCode.defaultWorkingDays }
    }
    var selectedDay by remember(workingDays) { mutableStateOf(workingDays.first()) }
    LaunchedEffect(workingDays) {
        if (selectedDay !in workingDays) selectedDay = workingDays.first()
    }

    val teachingSlots = remember(structure, selectedDay) {
        structure.slotsFor(selectedDay).filter { it.type.countsAsTeachingPeriod }
    }
    var selectedSlotId by remember(teachingSlots) { mutableStateOf(teachingSlots.firstOrNull()?.id.orEmpty()) }
    LaunchedEffect(teachingSlots) {
        if (teachingSlots.none { it.id == selectedSlotId }) {
            selectedSlotId = teachingSlots.firstOrNull()?.id.orEmpty()
        }
    }
    val selectedSlot = teachingSlots.firstOrNull { it.id == selectedSlotId } ?: teachingSlots.firstOrNull()

    val freeTeachers: List<FreeTeacherEntry> = remember(
        selectedSchoolDocId,
        uiState.filter.session,
        selectedDay,
        selectedSlot,
        uiState.teachers,
        uiState.activeSessionTimetableCells,
        uiState.effectivePeriodStructuresBySchool
    ) {
        if (selectedSlot == null) emptyList()
        else TimetableEngine.findFreeTeachers(
            schoolId = selectedSchoolDocId,
            session = uiState.filter.session,
            day = selectedDay,
            slot = selectedSlot,
            teachers = uiState.availableTimetableTeachers(),
            cellsInSession = uiState.activeSessionTimetableCells,
            periodStructuresBySchool = uiState.effectivePeriodStructuresBySchool
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassCard(
            intensity = GlassIntensity.Regular,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (uiState.activeSchools.size > 1) {
                CompactDropdownSelector(
                    label = "School Timing Reference",
                    selectedValue = uiState.schoolNameByDocId(selectedSchoolDocId),
                    options = uiState.activeSchools.map { it.name },
                    onSelect = { picked ->
                        uiState.activeSchools.firstOrNull { it.name == picked }?.let { s ->
                            uiState.schoolDocIdByLongId[s.id]?.let(onSelectSchoolDocId)
                        }
                    },
                    testTag = "tt_free_school_picker"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                workingDays.forEach { day ->
                    GlassChip(
                        label = day.shortLabel,
                        selected = selectedDay == day,
                        onClick = { selectedDay = day },
                        modifier = Modifier.testTag("tt_free_day_${day.wireValue}")
                    )
                }
            }

            if (teachingSlots.isNotEmpty()) {
                val slotOptions = teachingSlots.map { "${it.label} (${it.startTimeFormatted}–${it.endTimeFormatted})" }
                val curLabel = selectedSlot?.let { "${it.label} (${it.startTimeFormatted}–${it.endTimeFormatted})" } ?: slotOptions.first()
                CompactDropdownSelector(
                    label = "Period Slot",
                    selectedValue = curLabel,
                    options = slotOptions,
                    onSelect = { picked ->
                        val idx = slotOptions.indexOf(picked)
                        if (idx in teachingSlots.indices) selectedSlotId = teachingSlots[idx].id
                    },
                    testTag = "tt_free_slot_picker"
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("tt_free_teachers_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                val timeDesc = selectedSlot?.let { "${it.startTimeFormatted}–${it.endTimeFormatted}" }.orEmpty()
                Text(
                    text = "${freeTeachers.size} free teacher(s) on ${selectedDay.fullLabel} • $timeDesc (checked across all schools)",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primaryAccent
                )
            }
            if (freeTeachers.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Teacher,
                        title = "No free teachers",
                        message = "No active teachers are free during this slot."
                    )
                }
            } else {
                items(freeTeachers, key = { it.teacher.id }) { entry ->
                    GlassCard(intensity = GlassIntensity.Regular, contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StudentPhotoThumbnail(
                                photoBase64 = entry.teacher.photoBase64,
                                studentName = entry.teacher.name,
                                size = 42.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = entry.teacher.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 2
                                )
                                val subLine = entry.teacher.subjects.joinToString(", ").ifBlank { "No subjects listed" }
                                Text(
                                    text = subLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (entry.worksInSelectedSchool) "Works in this school" else "Other school in organisation",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.worksInSelectedSchool) colors.positiveAmount else colors.secondaryAccent
                                )
                            }
                            val nearLimit = entry.periodsToday >= entry.maxPeriodsPerDay
                            Surface(
                                shape = RoundedCornerShape(radii.pill),
                                color = if (nearLimit) colors.warningMoneyDueContainer else colors.positiveAmountContainer
                            ) {
                                Text(
                                    text = "${entry.periodsToday}/${entry.maxPeriodsPerDay} today",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (nearLimit) colors.warningMoneyDue else colors.positiveAmount,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 4. OFFLINE A4 PDF PRINT & BATCH EXPORT HUB + LIVE PREVIEW
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetablePrintHubDialog(
    schoolName: String,
    className: String,
    section: String,
    selectedTeacherName: String,
    hasSelectedTeacher: Boolean,
    onPrintClass: (TimetablePrintOrientation) -> Unit,
    onBatchAllClasses: (TimetablePrintOrientation, Boolean) -> Unit,
    onPrintTeacher: () -> Unit,
    onBatchAllTeachers: (Boolean) -> Unit,
    onPrintMaster: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var orientation by remember { mutableStateOf(TimetablePrintOrientation.LANDSCAPE) }
    var includeZip by remember { mutableStateOf(true) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Print & Export Timetables",
        subtitle = "Offline A4 PDF & batch ZIP exports",
        icon = Icons.Default.Print,
        confirmLabel = "Close",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null
    ) {
        Text(
            text = "Class Timetable Orientation",
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimetablePrintOrientation.entries.forEach { orient ->
                GlassChip(
                    label = orient.label,
                    selected = orientation == orient,
                    onClick = { orientation = orient }
                )
            }
        }

        GlassButton(
            text = "Class $className-$section PDF",
            onClick = { onPrintClass(orientation) },
            variant = GlassButtonVariant.Secondary,
            enabled = className.isNotBlank(),
            leadingIcon = Icons.Default.Print,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_single_class")
        )

        GlassButton(
            text = if (selectedTeacherName.isNotBlank()) "Teacher: $selectedTeacherName" else "Teacher Timetable",
            onClick = onPrintTeacher,
            variant = GlassButtonVariant.Secondary,
            enabled = hasSelectedTeacher,
            leadingIcon = Icons.Default.Person,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_single_teacher")
        )

        GlassButton(
            text = "Master — $schoolName",
            onClick = onPrintMaster,
            variant = GlassButtonVariant.Secondary,
            leadingIcon = Icons.Default.TableChart,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_master")
        )

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))

        Text(
            text = "Batch Exports",
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { includeZip = !includeZip }
        ) {
            Checkbox(checked = includeZip, onCheckedChange = { includeZip = it })
            Text(
                "Also bundle individual PDFs as a ZIP archive",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )
        }

        GlassButton(
            text = "All Classes (PDF${if (includeZip) "+ZIP" else ""})",
            onClick = { onBatchAllClasses(orientation, includeZip) },
            leadingIcon = Icons.Default.Archive,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_batch_classes")
        )

        GlassButton(
            text = "All Teachers (PDF${if (includeZip) "+ZIP" else ""})",
            onClick = { onBatchAllTeachers(includeZip) },
            leadingIcon = Icons.Default.FolderZip,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_batch_teachers")
        )
    }
}

@Composable
internal fun TimetablePdfPreviewDialog(
    pdfState: TimetablePdfPreviewState,
    onSavePdfToUri: (Uri) -> Unit,
    onSaveZipToUri: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController()
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val onFinishedPdfClosed = LocalOnFinishedPdfPreviewClosed.current
    val handleClosePreview = {
        val finishedSuccessfully = pdfState.generatedFile != null && !pdfState.isGenerating && pdfState.error == null
        onDismiss()
        if (finishedSuccessfully) {
            onFinishedPdfClosed(true)
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) onSavePdfToUri(uri)
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onSaveZipToUri(uri)
    }

    GlassDialog(
        onDismissRequest = { if (!pdfState.isGenerating) handleClosePreview() },
        title = pdfState.title.ifBlank { "Timetable PDF Preview" },
        subtitle = pdfState.statusLabel.takeIf { it.isNotBlank() },
        confirmLabel = "Done",
        onConfirm = handleClosePreview,
        confirmEnabled = !pdfState.isGenerating,
        dismissLabel = null,
        onDismiss = null
    ) {
        when {
            pdfState.isGenerating -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.example.ui.designsystem.LogoLoadingMark(
                        size = 56.dp,
                        progress = if (pdfState.progressTotal > 0) {
                            (pdfState.progressCurrent.toFloat() / pdfState.progressTotal).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                    )
                    if (pdfState.progressTotal > 0) {
                        LinearProgressIndicator(
                            progress = { (pdfState.progressCurrent.toFloat() / pdfState.progressTotal).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${pdfState.progressCurrent} / ${pdfState.progressTotal}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            pdfState.error != null -> {
                Text(
                    text = pdfState.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.negativeAmount
                )
            }

            pdfState.generatedFile != null -> {
                val pdfFile = pdfState.generatedFile
                val zipFile = pdfState.generatedZipFile

                if (pdfState.supportsSignatureToggle) {
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pdf_print_signatures_card"),
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        borderOverride = BorderStroke(1.dp, colors.solidBorder.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Print signatures and seal",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = pdfState.printSignaturesEnabled,
                                    onCheckedChange = { enabled ->
                                        pdfState.onTogglePrintSignatures?.invoke(enabled)
                                    },
                                    modifier = Modifier.testTag("pdf_print_signatures_switch")
                                )
                            }
                            if (pdfState.signatureSummaryLine.isNotBlank()) {
                                Text(
                                    text = pdfState.signatureSummaryLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.testTag("pdf_print_signatures_summary")
                                )
                            }
                        }
                    }
                }

                AdaptiveActionRow(
                    actions = listOf(
                        AdaptiveActionItem(
                            id = "print_pdf",
                            label = "Print",
                            icon = Icons.Default.Print,
                            variant = GlassButtonVariant.Primary,
                            testTag = "tt_preview_print_button",
                            onClick = {
                                PdfExportHelper.printPdfFile(
                                    context = context,
                                    file = pdfFile,
                                    jobName = pdfFile.nameWithoutExtension,
                                    isLandscape = pdfState.isLandscape
                                )
                            }
                        ),
                        AdaptiveActionItem(
                            id = "save_pdf",
                            label = "Save",
                            icon = Icons.Default.Download,
                            variant = GlassButtonVariant.Secondary,
                            testTag = "tt_preview_save_pdf_button",
                            onClick = { savePdfLauncher.launch(pdfFile.name) }
                        ),
                        AdaptiveActionItem(
                            id = "whatsapp_pdf",
                            label = "WhatsApp",
                            icon = Icons.Default.Share,
                            variant = GlassButtonVariant.Secondary,
                            testTag = "tt_preview_whatsapp_pdf_button",
                            onClick = {
                                waController.share(
                                    WhatsAppShareRequest(
                                        studentName = pdfState.title.ifBlank { pdfFile.nameWithoutExtension },
                                        messageType = com.example.domain.WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                        contextDetail = "pdf_preview",
                                        initialMessage = pdfState.title.ifBlank { pdfFile.nameWithoutExtension },
                                        attachmentFile = pdfFile,
                                        attachmentMimeType = "application/pdf",
                                        allowDirectShareWithoutPhone = true,
                                        promptSentConfirmation = false
                                    )
                                )
                            }
                        ),
                        AdaptiveActionItem(
                            id = "share_pdf",
                            label = "Share",
                            icon = Icons.Default.Share,
                            variant = GlassButtonVariant.Secondary,
                            testTag = "tt_preview_share_pdf_button",
                            onClick = {
                                PdfExportHelper.shareFile(
                                    context = context,
                                    file = pdfFile,
                                    mimeType = "application/pdf",
                                    chooserTitle = "Share Timetable PDF"
                                )
                            }
                        )
                    )
                )

                if (zipFile != null) {
                    AdaptiveActionRow(
                        actions = listOf(
                            AdaptiveActionItem(
                                id = "save_zip",
                                label = "Save ZIP",
                                icon = Icons.Default.FolderZip,
                                variant = GlassButtonVariant.Secondary,
                                testTag = "tt_preview_save_zip_button",
                                onClick = { saveZipLauncher.launch(zipFile.name) }
                            ),
                            AdaptiveActionItem(
                                id = "share_zip",
                                label = "Share ZIP",
                                icon = Icons.Default.Share,
                                variant = GlassButtonVariant.Secondary,
                                testTag = "tt_preview_share_zip_button",
                                onClick = {
                                    PdfExportHelper.shareFile(
                                        context = context,
                                        file = zipFile,
                                        mimeType = "application/zip",
                                        chooserTitle = "Share Timetable ZIP"
                                    )
                                }
                            )
                        )
                    )
                }

                if (pdfState.previewPages.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(pdfState.previewPages) { index, bmp ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Page ${index + 1} of ${pdfState.totalPages}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                val ratio = (bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f))
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.sm),
                                    intensity = GlassIntensity.Subtle,
                                    borderOverride = BorderStroke(1.dp, colors.solidBorder)
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Timetable page ${index + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(ratio)
                                            .background(Color.White)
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
