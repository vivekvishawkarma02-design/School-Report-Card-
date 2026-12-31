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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.DayOfWeekCode
import com.example.domain.FreeTeacherEntry
import com.example.domain.TeacherSetupValidator
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.domain.TimetableRoomClashEngine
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
import androidx.compose.ui.graphics.RectangleShape
import com.example.ui.designsystem.rememberScrollBottomPadding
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
    val isHindi = uiState.phase10HindiLabels
    val teachers = remember(uiState.teachers, uiState.timetableCells) {
        uiState.availableTimetableTeachers()
    }
    val selectedTeacher = teachers.firstOrNull { it.id == selectedTeacherId } ?: teachers.firstOrNull()

    if (selectedTeacher == null) {
        EmptyState(
            icon = AppIcons.Teacher,
            title = p10Label(isHindi, "कोई शिक्षक उपलब्ध नहीं", "No teachers available"),
            message = p10Label(isHindi, "शिक्षक व सेटअप में शिक्षक जोड़ें या समय-सारिणी पीरियड शेड्यूल करें।", "Add teachers in Teachers & Setup or schedule timetable periods.")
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
                                label = p10Label(isHindi, "शिक्षक (सभी स्कूल)", "Teacher (all schools)"),
                                selectedValue = selectedTeacher.name,
                                options = teachers.map { it.name },
                                onSelect = { name ->
                                    teachers.firstOrNull { it.name == name }?.let { onSelectTeacherId(it.id) }
                                },
                                testTag = "tt_teacher_picker"
                            )
                            GlassButton(
                                text = p10Label(isHindi, "शिक्षक PDF", "Teacher PDF"),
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
                                    label = p10Label(isHindi, "शिक्षक (सभी स्कूल)", "Teacher (all schools)"),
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
                                text = p10Fmt(isHindi, "लोड: {0}/{1}/सप्ताह", "Load: {0}/{1}/wk", summary.totalPeriodsPerWeek, summary.weeklyLimit),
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
                                text = p10Fmt(isHindi, "खाली: {0}/सप्ताह", "Free: {0}/wk", summary.freePeriodsPerWeek),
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
                                label = if (forceMatrixView) p10Label(isHindi, "कार्ड", "Cards") else p10Label(isHindi, "ग्रिड", "Grid"),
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

                    val bottomPadding = rememberScrollBottomPadding()
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (dayItems.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = AppIcons.Timetable,
                                    title = if (isOff) {
                                        p10Fmt(isHindi, "{0} अवकाश का दिन है", "{0} is an Off Day", selectedDayCard.fullLabel)
                                    } else {
                                        p10Fmt(isHindi, "{0} को कोई कक्षा नहीं", "No classes on {0}", selectedDayCard.fullLabel)
                                    },
                                    message = if (isOff) {
                                        p10Label(isHindi, "शिक्षक प्रोफ़ाइल में साप्ताहिक अवकाश सेट है।", "Weekly off day configured in teacher profile.")
                                    } else {
                                        p10Label(isHindi, "इस शिक्षक के लिए सभी शिक्षण स्लॉट खाली हैं।", "All teaching slots are free for this teacher.")
                                    }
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
                                p10Label(isHindi, "पीरियड", "Period"),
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
                                                            color = colors.textSecondary,
                                                            maxLines = 1
                                                        )
                                                    }
                                                } else {
                                                    Text(
                                                        text = if (isOff) p10Label(isHindi, "छुट्टी", "Off") else if (daySlot == null) "—" else p10Label(isHindi, "खाली", "Free"),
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
                    shape = RectangleShape,
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = p10Fmt(isHindi, "अतिरिक्त स्कूल शिफ्ट पीरियड ({0})", "Additional School Shift Periods ({0})", extraShiftItems.size),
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
    val isHindi = uiState.phase10HindiLabels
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

    val depthFlags by AcademicDepthFlags.state.collectAsState()
    val context = LocalContext.current
    val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
    var roomRevision by remember { mutableIntStateOf(0) }
    var showRoomDialog by remember { mutableStateOf(false) }
    val roomAssignments = remember(
        depthFlags.masterTimetableClashEnabled,
        uiState.activeOrgId,
        selectedSchoolDocId,
        uiState.filter.session,
        roomRevision
    ) {
        if (depthFlags.masterTimetableClashEnabled) {
            depthPrefs.loadTimetableRoomAssignments(uiState.activeOrgId, selectedSchoolDocId, uiState.filter.session)
        } else {
            emptyMap()
        }
    }
    val roomAndTeacherClashReport = remember(
        depthFlags.masterTimetableClashEnabled,
        uiState.activeSessionTimetableCells,
        selectedSchoolDocId,
        uiState.filter.session,
        roomAssignments
    ) {
        if (depthFlags.masterTimetableClashEnabled) {
            TimetableRoomClashEngine.detectClashes(
                cells = uiState.activeSessionTimetableCells,
                schoolDocId = selectedSchoolDocId,
                session = uiState.filter.session,
                roomAssignments = roomAssignments
            )
        } else {
            null
        }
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
                            if (uiState.activeSchools.size > 1) {
                                CompactDropdownSelector(
                                    label = p10Label(isHindi, "स्कूल", "School"),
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
                                text = p10Label(isHindi, "मास्टर PDF", "Master PDF"),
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
                                        label = p10Label(isHindi, "स्कूल", "School"),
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
                                text = p10Label(isHindi, "मास्टर PDF", "Master PDF"),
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
                        text = p10Fmt(isHindi, "{0} कक्षा-सेक्शन • {1} पीरियड/सप्ताह", "{0} class-sections • {1} periods/week", classSectionRows.size, flatCols.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (depthFlags.masterTimetableClashEnabled) {
                            GlassChip(
                                label = p10Fmt(isHindi, "कमरे ({0})", "Rooms ({0})", roomAssignments.size),
                                selected = showRoomDialog,
                                onClick = { showRoomDialog = true },
                                modifier = Modifier.testTag("tt_master_rooms_btn")
                            )
                        }
                        if (useCardsByDefault) {
                            GlassChip(
                                label = if (forceMatrixView) p10Label(isHindi, "कार्ड", "Cards") else p10Label(isHindi, "मैट्रिक्स", "Matrix"),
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
                if (roomAndTeacherClashReport != null && roomAndTeacherClashReport.totalClashCount > 0) {
                    val clashSummary = TimetableRoomClashEngine.formatFooterSummary(roomAndTeacherClashReport)
                    val firstDetail = roomAndTeacherClashReport.roomClashes.firstOrNull()?.let { rc ->
                        "${rc.roomLabel} (${rc.day.shortLabel}): ${rc.classSections.joinToString(", ")}"
                    } ?: roomAndTeacherClashReport.teacherClashes.firstOrNull()?.let { tc ->
                        "${tc.teacherName} (${tc.day.shortLabel}): ${tc.classSections.joinToString(", ")}"
                    }.orEmpty()
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.negativeAmountContainer,
                        border = BorderStroke(1.dp, colors.negativeAmount),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .testTag("tt_master_clash_alert_banner")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = clashSummary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.negativeAmount
                            )
                            if (firstDetail.isNotBlank()) {
                                Text(
                                    text = firstDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            if (showRoomDialog && depthFlags.masterTimetableClashEnabled) {
                TimetableRoomAssignmentDialog(
                    initialAssignments = roomAssignments,
                    classSections = classSectionRows.map { it.first to it.second },
                    days = workingDays,
                    slotsByDay = dayColumns.toMap(),
                    isHindi = uiState.phase10HindiLabels,
                    canEdit = uiState.isAdmin,
                    onDismiss = { showRoomDialog = false },
                    onSave = { updated ->
                        depthPrefs.saveTimetableRoomAssignments(
                            uiState.activeOrgId,
                            selectedSchoolDocId,
                            uiState.filter.session,
                            updated
                        )
                        roomRevision += 1
                    }
                )
            }

            if (classSectionRows.isEmpty() || flatCols.isEmpty()) {
                EmptyState(
                    icon = AppIcons.Timetable,
                    title = p10Label(isHindi, "कोई मास्टर समय-सारिणी डेटा नहीं", "No master timetable data"),
                    message = p10Label(isHindi, "इस स्कूल के लिए कोई कक्षा या शिक्षण पीरियड सेट नहीं है।", "No classes or teaching periods configured for this school."),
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
                                        text = p10Fmt(isHindi, "कक्षा {0}-{1}", "Class {0}-{1}", cls, sec),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.primaryAccent,
                                        maxLines = 1
                                    )
                                    val filledCount = slotsForSelectedDay.count { cellMap[selectedDayCard to it.id] != null }
                                    Text(
                                        text = p10Fmt(isHindi, "{0} / {1} भरे", "{0} / {1} filled", filledCount, slotsForSelectedDay.size),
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
                                                text = p10Label(isHindi, "खाली", "Free"),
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
                                p10Label(isHindi, "कक्षा", "Class"),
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
                                            color = MaterialTheme.colorScheme.onSecondary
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


