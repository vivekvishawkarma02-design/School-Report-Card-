package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DayOfWeekCode
import com.example.domain.PeriodSlot
import com.example.domain.SubjectWeeklyProgress
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassTimetableTab(
    uiState: SchoolUiState,
    canEdit: Boolean,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit,
    selectedClassName: String,
    onSelectClassName: (String) -> Unit,
    selectedSection: String,
    onSelectSection: (String) -> Unit,
    sectionsForClass: List<String>,
    clashCellIds: Set<String>,
    onCellClick: (CellEditTarget) -> Unit
) {
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val isHindi = uiState.phase10HindiLabels
    val schoolLongId = uiState.schoolDocIdByLongId.entries.firstOrNull { it.value == selectedSchoolDocId }?.key
        ?: uiState.activeSchool.id
    val classesInSchool = remember(schoolLongId, uiState.schoolClasses) { uiState.classesForSchool(schoolLongId) }
    val periodStructure = remember(selectedSchoolDocId, uiState.effectivePeriodStructuresBySchool) {
        uiState.periodStructureForSchool(selectedSchoolDocId)
    }
    val workingDays = remember(periodStructure) {
        periodStructure.workingDays.sortedBy { it.sortOrder }.ifEmpty { DayOfWeekCode.defaultWorkingDays }
    }
    val gridRows = remember(periodStructure) { TimetableEngine.buildGridRows(periodStructure) }

    val classCells = remember(
        uiState.activeSessionTimetableCells,
        selectedSchoolDocId,
        selectedClassName,
        selectedSection
    ) {
        uiState.activeSessionTimetableCells.filter {
            it.schoolId == selectedSchoolDocId &&
                it.className.equals(selectedClassName, ignoreCase = true) &&
                it.section.equals(selectedSection, ignoreCase = true)
        }
    }
    val cellLookup = remember(classCells) {
        classCells.associateBy { it.day to it.slotId }
    }

    val classSubjects = remember(schoolLongId, selectedClassName, uiState.subjects, uiState.schoolClasses, uiState.classGroups) {
        uiState.subjectsForClass(selectedClassName, schoolLongId)
    }
    val progressList = remember(
        selectedSchoolDocId,
        uiState.filter.session,
        selectedClassName,
        selectedSection,
        classSubjects,
        uiState.activeSessionTimetableCells,
        uiState.classAssignments
    ) {
        TimetableEngine.buildClassSubjectProgress(
            schoolId = selectedSchoolDocId,
            session = uiState.filter.session,
            className = selectedClassName,
            section = selectedSection,
            classSubjects = classSubjects,
            cellsInSession = uiState.activeSessionTimetableCells,
            classAssignments = uiState.classAssignments
        )
    }

    val assignment = remember(uiState.classAssignments, selectedSchoolDocId, selectedClassName, selectedSection) {
        uiState.classAssignments.firstOrNull {
            it.schoolId == selectedSchoolDocId &&
                it.className.equals(selectedClassName, ignoreCase = true) &&
                it.section.equals(selectedSection, ignoreCase = true)
        }
    }
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = selectedSchoolDocId)
    val classTeacherName = remember(assignment, entityLookup) {
        assignment?.classTeacherId?.takeIf { it.isNotBlank() }?.let { ctId ->
            entityLookup.resolveTeacher(ctId).displayNameWithStatus
        }.orEmpty()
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
                    val stackPickers = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    if (stackPickers) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (uiState.activeSchools.size > 1) {
                                val schoolOptions = uiState.activeSchools.map { it.name }
                                val currentSchoolName = uiState.schoolNameByDocId(selectedSchoolDocId)
                                CompactDropdownSelector(
                                    label = p10Label(isHindi, "स्कूल", "School"),
                                    selectedValue = currentSchoolName,
                                    options = schoolOptions,
                                    onSelect = { picked ->
                                        val sch = uiState.activeSchools.firstOrNull { it.name == picked }
                                        sch?.let { s -> uiState.schoolDocIdByLongId[s.id]?.let(onSelectSchoolDocId) }
                                    },
                                    testTag = "tt_school_picker"
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    CompactDropdownSelector(
                                        label = p10Label(isHindi, "कक्षा", "Class"),
                                        selectedValue = selectedClassName.ifBlank { "—" },
                                        options = classesInSchool.map { it.name }.ifEmpty { listOf("—") },
                                        onSelect = onSelectClassName,
                                        testTag = "tt_class_picker"
                                    )
                                }
                                Box(modifier = Modifier.weight(0.8f)) {
                                    CompactDropdownSelector(
                                        label = p10Label(isHindi, "सेक", "Sec"),
                                        selectedValue = selectedSection,
                                        options = sectionsForClass,
                                        onSelect = onSelectSection,
                                        testTag = "tt_section_picker"
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.activeSchools.size > 1) {
                                val schoolOptions = uiState.activeSchools.map { it.name }
                                val currentSchoolName = uiState.schoolNameByDocId(selectedSchoolDocId)
                                Box(modifier = Modifier.weight(1.3f)) {
                                    CompactDropdownSelector(
                                        label = p10Label(isHindi, "स्कूल", "School"),
                                        selectedValue = currentSchoolName,
                                        options = schoolOptions,
                                        onSelect = { picked ->
                                            val sch = uiState.activeSchools.firstOrNull { it.name == picked }
                                            sch?.let { s -> uiState.schoolDocIdByLongId[s.id]?.let(onSelectSchoolDocId) }
                                        },
                                        testTag = "tt_school_picker"
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                CompactDropdownSelector(
                                    label = p10Label(isHindi, "कक्षा", "Class"),
                                    selectedValue = selectedClassName.ifBlank { "—" },
                                    options = classesInSchool.map { it.name }.ifEmpty { listOf("—") },
                                    onSelect = onSelectClassName,
                                    testTag = "tt_class_picker"
                                )
                            }
                            Box(modifier = Modifier.weight(0.75f)) {
                                CompactDropdownSelector(
                                    label = p10Label(isHindi, "सेक", "Sec"),
                                    selectedValue = selectedSection,
                                    options = sectionsForClass,
                                    onSelect = onSelectSection,
                                    testTag = "tt_section_picker"
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = buildString {
                            append(p10Fmt(isHindi, "कक्षा {0}-{1}", "Class {0}-{1}", selectedClassName, selectedSection))
                            if (classTeacherName.isNotBlank()) append(" • ${p10Fmt(isHindi, "कक्षा शि.: {0}", "CT: {0}", classTeacherName)}")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryAccent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            TimetableZoomControls(
                                zoomScale = zoomScale,
                                onZoomChange = { zoomScale = it }
                            )
                        }
                    }
                }

                if (progressList.isNotEmpty()) {
                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "साप्ताहिक विषय आवंटन", "Weekly Subject Allocation"),
                        badgeText = "${progressList.size}",
                        initiallyExpanded = false
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            progressList.forEach { prog ->
                                SubjectProgressPill(progress = prog)
                            }
                        }
                    }
                }
            }

            if (selectedClassName.isBlank() || gridRows.isEmpty()) {
                EmptyState(
                    icon = AppIcons.Timetable,
                    title = p10Label(isHindi, "समय-सारणी कॉन्फ़िगर नहीं है", "Timetable not configured"),
                    message = p10Label(isHindi, "समय-सारणी देखने या संपादित करने के लिए कक्षाएँ और पीरियड संरचना सेट करें।", "Configure classes and period structure to view or edit the timetable."),
                    modifier = Modifier.weight(1f)
                )
                return@Column
            }

            if (!showMatrix) {
                // Readable stacked day cards on phones / large fonts
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("tt_class_grid")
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

                    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = scrollBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(gridRows, key = { "card_${selectedDayCard.wireValue}_${it.rowIndex}" }) { row ->
                            val daySlot = row.slotByDay[selectedDayCard]
                            val cell = daySlot?.let { cellLookup[selectedDayCard to it.id] }
                            val hasClash = cell != null && cell.id in clashCellIds
                            val resolvedTeacherLabel = if (cell != null && (cell.teacherId.isNotBlank() || cell.teacherName.isNotBlank())) {
                                entityLookup.resolveTeacher(cell.teacherId, cell.teacherName).displayNameWithStatus
                            } else ""

                            if (!row.isEditablePeriodRow) {
                                GlassSurface(
                                    shape = RoundedCornerShape(AppTheme.radii.md),
                                    intensity = GlassIntensity.Subtle,
                                    tintOverride = colors.solidSubtleSurface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = row.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = row.timeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            } else {
                                GlassCard(
                                    onClick = if (daySlot != null) {
                                        {
                                            onCellClick(
                                                CellEditTarget(
                                                    schoolDocId = selectedSchoolDocId,
                                                    className = selectedClassName,
                                                    section = selectedSection,
                                                    day = selectedDayCard,
                                                    slot = daySlot,
                                                    rowIndex = row.rowIndex,
                                                    existingCell = cell
                                                )
                                            )
                                        }
                                    } else null,
                                    intensity = GlassIntensity.Regular,
                                    tintOverride = if (hasClash) colors.negativeAmountContainer else null,
                                    borderOverride = when {
                                        hasClash -> BorderStroke(1.2.dp, colors.negativeAmount)
                                        cell?.locked == true -> BorderStroke(1.2.dp, colors.primaryAccent)
                                        else -> null
                                    },
                                    modifier = if (daySlot != null) {
                                        Modifier.testTag("tt_cell_${selectedDayCard.wireValue}_${row.rowIndex}")
                                    } else Modifier
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "${row.label} • ${row.timeLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                            when {
                                                daySlot == null -> Text(
                                                    text = p10Label(isHindi, "निर्धारित नहीं", "Not scheduled"),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textSecondary
                                                )
                                                cell == null -> Text(
                                                    text = if (canEdit) p10Label(isHindi, "+ पीरियड देने के लिए टैप करें", "+ Tap to assign period") else p10Label(isHindi, "खाली पीरियड", "Free period"),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = colors.primaryAccent
                                                )
                                                else -> {
                                                    AdaptiveTitleText(
                                                        text = cell.subjectName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (hasClash) colors.negativeAmount else colors.textPrimary,
                                                        maxLines = 2
                                                    )
                                                    Text(
                                                        text = resolvedTeacherLabel.ifBlank {
                                                            cell.teacherName.ifBlank { TimetableEngine.shortTeacherName(cell.teacherId) }
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (hasClash) colors.negativeAmount else colors.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (hasClash) {
                                                Icon(
                                                    imageVector = Icons.Default.ErrorOutline,
                                                    contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "टकराव मिला", "Clash detected"),
                                                    tint = colors.negativeAmount
                                                )
                                            }
                                            if (cell?.locked == true) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "लॉक किया गया", "Locked"),
                                                    tint = colors.primaryAccent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 2D Scrollable + Zoomable Grid
                val timeColWidth = (88f * zoomScale).dp
                val dayColWidth = (116f * zoomScale).dp
                val headerHeight = 44.dp
                val periodRowHeight = (66f * zoomScale).coerceAtLeast(52f).dp
                val breakRowHeight = (36f * zoomScale).coerceAtLeast(30f).dp

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                if (zoom != 1f) {
                                    zoomScale = (zoomScale * zoom).coerceIn(0.75f, 1.5f)
                                }
                            }
                        }
                        .testTag("tt_class_grid")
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
                                text = p10Label(isHindi, "पीरियड", "Period"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                        ) {
                            workingDays.forEach { day ->
                                Box(
                                    modifier = Modifier
                                        .width(dayColWidth)
                                        .height(headerHeight)
                                        .border(0.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.shortLabel.uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(vScroll)
                    ) {
                        Column(modifier = Modifier.width(timeColWidth)) {
                            gridRows.forEach { row ->
                                val rowH = if (row.isEditablePeriodRow) periodRowHeight else breakRowHeight
                                val bg = if (row.isEditablePeriodRow) colors.solidSurface else colors.solidSubtleSurface
                                Box(
                                    modifier = Modifier
                                        .width(timeColWidth)
                                        .height(rowH)
                                        .background(bg)
                                        .border(0.5.dp, colors.solidBorder)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = row.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = (11f * zoomScale.coerceIn(0.85f, 1.2f)).sp
                                        )
                                        Text(
                                            text = row.timeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = (9.5f * zoomScale.coerceIn(0.85f, 1.15f)).sp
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
                                            text = "${row.label}  (${row.timeLabel})",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Row {
                                        workingDays.forEach { day ->
                                            val daySlot = row.slotByDay[day]
                                            val cell = daySlot?.let { cellLookup[day to it.id] }
                                            val hasClash = cell != null && cell.id in clashCellIds
                                            val resolvedTeacherLabel = if (cell != null && (cell.teacherId.isNotBlank() || cell.teacherName.isNotBlank())) {
                                                entityLookup.resolveTeacher(cell.teacherId, cell.teacherName).displayNameWithStatus
                                            } else ""
                                            ClassTimetableGridCell(
                                                daySlot = daySlot,
                                                cell = cell,
                                                resolvedTeacherLabel = resolvedTeacherLabel,
                                                hasClash = hasClash,
                                                canEdit = canEdit,
                                                isHindi = isHindi,
                                                zoomScale = zoomScale,
                                                width = dayColWidth,
                                                height = rowH,
                                                testTag = "tt_cell_${day.wireValue}_${row.rowIndex}",
                                                onClick = {
                                                    if (daySlot != null) {
                                                        onCellClick(
                                                            CellEditTarget(
                                                                schoolDocId = selectedSchoolDocId,
                                                                className = selectedClassName,
                                                                section = selectedSection,
                                                                day = day,
                                                                slot = daySlot,
                                                                rowIndex = row.rowIndex,
                                                                existingCell = cell
                                                            )
                                                        )
                                                    }
                                                }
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
private fun ClassTimetableGridCell(
    daySlot: PeriodSlot?,
    cell: TimetableCell?,
    resolvedTeacherLabel: String = "",
    hasClash: Boolean,
    canEdit: Boolean,
    zoomScale: Float,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    testTag: String,
    onClick: () -> Unit,
    isHindi: Boolean = false
) {
    val colors = AppTheme.colors
    val bgColor = when {
        daySlot == null -> colors.solidSubtleSurface.copy(alpha = 0.5f)
        hasClash -> colors.negativeAmountContainer
        cell != null -> colors.solidSurface
        else -> colors.solidSubtleSurface.copy(alpha = 0.25f)
    }
    val borderColor = when {
        hasClash -> colors.negativeAmount
        cell?.locked == true -> colors.primaryAccent
        else -> colors.solidBorder
    }
    val borderWidth = if (hasClash || cell?.locked == true) 1.2.dp else 0.5.dp

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(bgColor)
            .border(borderWidth, borderColor)
            .then(
                if (daySlot != null) {
                    Modifier
                        .testTag(testTag)
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        when {
            daySlot == null -> {
                Text(
                    text = "—",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            cell == null -> {
                Text(
                    text = if (canEdit) p10Label(isHindi, "+ जोड़ें", "+ Add") else p10Label(isHindi, "खाली", "Free"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            else -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = cell.subjectName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hasClash) colors.negativeAmount else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = (12f * zoomScale.coerceIn(0.85f, 1.25f)).sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = resolvedTeacherLabel.ifBlank {
                            cell.teacherName.ifBlank { TimetableEngine.shortTeacherName(cell.teacherId) }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasClash) colors.negativeAmount else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = (10.5f * zoomScale.coerceIn(0.85f, 1.2f)).sp,
                        textAlign = TextAlign.Center
                    )
                }
                if (cell.locked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "लॉक किया गया", "Locked"),
                        tint = colors.primaryAccent,
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.TopEnd)
                    )
                }
                if (hasClash) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "टकराव मिला", "Clash detected"),
                        tint = colors.negativeAmount,
                        modifier = Modifier
                            .size(14.dp)
                            .align(Alignment.TopStart)
                    )
                } else if (cell.hasPendingWrites) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.warningMoneyDue)
                            .align(Alignment.TopStart)
                    )
                }
            }
        }
    }
}

@Composable
internal fun TimetableZoomControls(
    zoomScale: Float,
    onZoomChange: (Float) -> Unit
) {
    val colors = AppTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = { onZoomChange((zoomScale - 0.15f).coerceIn(0.75f, 1.5f)) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("tt_zoom_out")
        ) {
            Icon(Icons.Default.ZoomOut, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "ज़ूम आउट", "Zoom out"), modifier = Modifier.size(20.dp))
        }
        Text(
            text = "${(zoomScale * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
            modifier = Modifier
                .clickable { onZoomChange(1f) }
                .padding(horizontal = 4.dp)
        )
        IconButton(
            onClick = { onZoomChange((zoomScale + 0.15f).coerceIn(0.75f, 1.5f)) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("tt_zoom_in")
        ) {
            Icon(Icons.Default.ZoomIn, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "ज़ूम इन", "Zoom in"), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SubjectProgressPill(progress: SubjectWeeklyProgress) {
    val colors = AppTheme.colors
    val (bg, fg) = when {
        progress.isExactMatch -> colors.positiveAmountContainer to colors.positiveAmount
        progress.isOver -> colors.negativeAmountContainer to colors.negativeAmount
        progress.assignedCount > 0 && progress.placedCount > 0 -> colors.warningMoneyDueContainer to colors.warningMoneyDue
        else -> colors.solidSubtleSurface to colors.textSecondary
    }
    Surface(
        shape = RoundedCornerShape(AppTheme.radii.pill),
        color = bg,
        border = BorderStroke(0.8.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = progress.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}
