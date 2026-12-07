package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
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
import com.example.data.StudentEntity
import com.example.domain.CalendarHoliday
import com.example.domain.DayOfWeekCode
import com.example.domain.HalfWorkingDayEntry
import com.example.domain.HolidayKind
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme
import java.util.Locale

private val MONTH_LABELS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

// =============================================================================
// TAB 2: SCHOOL CALENDAR (PER SCHOOL & SESSION)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolCalendarTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val session = uiState.filter.session
    val savedCal = remember(uiState.schoolCalendars, selectedSchoolDocId, session, uiState.periodStructuresBySchool) {
        uiState.calendarForSchool(selectedSchoolDocId, session)
    }
    val canEditCal = uiState.canEditSchoolCalendar(selectedSchoolDocId)
    val schoolName = uiState.schoolRecordsByDocId[selectedSchoolDocId]?.name ?: uiState.activeSchool.name

    var workingDays by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.workingDays) }
    var term1Start by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.term1StartDate) }
    var term1End by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.term1EndDate) }
    var term2Start by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.term2StartDate) }
    var term2End by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.term2EndDate) }
    var holidays by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.holidays) }
    var halfWorkingDays by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.halfWorkingDays) }
    var workingDayExceptions by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.workingDayExceptions) }

    var showAddHolidayDialog by remember { mutableStateOf(false) }
    var showAddHalfDayDialog by remember { mutableStateOf(false) }

    var calcStart by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.term1StartDate) }
    var calcEnd by remember(selectedSchoolDocId, session, savedCal) { mutableStateOf(savedCal.term1EndDate) }

    val draftConfig = remember(
        selectedSchoolDocId, session, workingDays, holidays, halfWorkingDays, workingDayExceptions,
        term1Start, term1End, term2Start, term2End
    ) {
        SchoolCalendarConfig(
            id = SchoolCalendarConfig.makeDocId(selectedSchoolDocId, session),
            schoolId = selectedSchoolDocId,
            session = session,
            workingDays = workingDays.ifEmpty { listOf(DayOfWeekCode.MON) },
            holidays = holidays,
            halfWorkingDays = halfWorkingDays,
            workingDayExceptions = workingDayExceptions,
            term1StartDate = term1Start.trim(),
            term1EndDate = term1End.trim(),
            term2StartDate = term2Start.trim(),
            term2EndDate = term2End.trim()
        )
    }

    val termValidationError = remember(session, term1Start, term1End, term2Start, term2End) {
        SchoolCalendarEngine.validateTermDates(
            session = session,
            term1Start = term1Start.trim(),
            term1End = term1End.trim(),
            term2Start = term2Start.trim(),
            term2End = term2End.trim()
        )
    }

    val t1Stats = remember(draftConfig, term1Start, term1End) {
        SchoolCalendarEngine.countWorkingDaysInRange(draftConfig, term1Start.trim(), term1End.trim())
    }
    val t2Stats = remember(draftConfig, term2Start, term2End) {
        SchoolCalendarEngine.countWorkingDaysInRange(draftConfig, term2Start.trim(), term2End.trim())
    }
    val customRangeStats = remember(draftConfig, calcStart, calcEnd) {
        SchoolCalendarEngine.countWorkingDaysInRange(draftConfig, calcStart.trim(), calcEnd.trim())
    }

    val visibleSchools = remember(uiState.schools, uiState.schoolDocIdByLongId) {
        uiState.schools.mapNotNull { sch ->
            val docId = uiState.schoolDocIdByLongId[sch.id].orEmpty()
            if (docId.isBlank()) null else docId to sch.name
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            if (visibleSchools.size > 1) {
                item {
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        CompactDropdownSelector(
                            label = "School ($session)",
                            selectedValue = schoolName,
                            options = visibleSchools.map { it.second },
                            onSelect = { chosen ->
                                visibleSchools.firstOrNull { it.second == chosen }?.let { onSelectSchoolDocId(it.first) }
                            },
                            testTag = "calendar_school_picker"
                        )
                    }
                }
            }

            // 1. Working Days of Week
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    AdaptiveTitleText(
                        text = "Working Days of the Week",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    Text(
                        text = "Defaulted from $schoolName's period structure; toggle to override for session $session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        DayOfWeekCode.entries.forEach { day ->
                            val selected = day in workingDays
                            GlassChip(
                                label = day.shortLabel,
                                selected = selected,
                                onClick = {
                                    if (!canEditCal) return@GlassChip
                                    workingDays = if (selected && workingDays.size > 1) {
                                        workingDays - day
                                    } else if (!selected) {
                                        (workingDays + day).sortedBy { it.sortOrder }
                                    } else {
                                        workingDays
                                    }
                                },
                                modifier = Modifier.testTag("cal_day_${day.wireValue}")
                            )
                        }
                    }
                }
            }

            // 2. Term-I and Term-II Date Ranges
            item {
                CollapsibleGlassSection(
                    title = "Term Dates (Session $session)",
                    subtitle = "Term-I ${t1Stats.workingDays}d • Term-II ${t2Stats.workingDays}d",
                    leadingIcon = Icons.Filled.CalendarMonth,
                    initiallyExpanded = true
                ) {
                    Text(
                        text = "Format: YYYY-MM-DD. Term-I and Term-II cannot overlap and must stay inside session $session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )

                    Text(
                        text = "Term-I  •  ${t1Stats.workingDays} working day(s) (${t1Stats.holidayDays} holiday)",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.secondaryAccent,
                        fontWeight = FontWeight.Bold
                    )
                    ResponsiveDatePair(
                        startValue = term1Start,
                        onStartChange = { term1Start = it },
                        startLabel = "Term-I Start",
                        startTag = "cal_t1_start",
                        endValue = term1End,
                        onEndChange = { term1End = it },
                        endLabel = "Term-I End",
                        endTag = "cal_t1_end",
                        readOnly = !canEditCal
                    )

                    Text(
                        text = "Term-II  •  ${t2Stats.workingDays} working day(s) (${t2Stats.holidayDays} holiday)",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.secondaryAccent,
                        fontWeight = FontWeight.Bold
                    )
                    ResponsiveDatePair(
                        startValue = term2Start,
                        onStartChange = { term2Start = it },
                        startLabel = "Term-II Start",
                        startTag = "cal_t2_start",
                        endValue = term2End,
                        onEndChange = { term2End = it },
                        endLabel = "Term-II End",
                        endTag = "cal_t2_end",
                        readOnly = !canEditCal
                    )

                    if (termValidationError != null) {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.sm),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = colors.negativeAmountContainer,
                            borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = termValidationError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.negativeAmount,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(spacing.sm)
                            )
                        }
                    }
                }
            }

            // 3. Holidays & Declared Off Days
            item {
                CollapsibleGlassSection(
                    title = "Holidays & Declared Off",
                    badgeText = "${holidays.size}",
                    leadingIcon = Icons.Filled.EventBusy,
                    initiallyExpanded = true
                ) {
                    if (canEditCal) {
                        GlassButton(
                            text = "Add Holiday / Off Day",
                            onClick = { showAddHolidayDialog = true },
                            leadingIcon = Icons.Filled.Add,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cal_add_holiday_button")
                        )
                    }

                    if (holidays.isEmpty()) {
                        Text(
                            text = "No holidays added yet. Add single dates (e.g. National Holiday), date ranges (e.g. Winter Break), or declared-off days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    } else {
                        holidays.sortedBy { it.startDate }.forEachIndexed { idx, hol ->
                            if (idx > 0) HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hol.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    val rangeLabel = if (hol.startDate == hol.endDate) hol.startDate else "${hol.startDate} to ${hol.endDate}"
                                    Text(
                                        text = "${hol.kind.label}  •  $rangeLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                if (canEditCal) {
                                    IconButton(
                                        onClick = { holidays = holidays.filterNot { it.id == hol.id } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove holiday",
                                            tint = colors.negativeAmount
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Optional Half Working Days & Working-Day Exceptions
            item {
                CollapsibleGlassSection(
                    title = "Half Working Days & Exceptions",
                    badgeText = "${halfWorkingDays.size + workingDayExceptions.size}",
                    leadingIcon = Icons.Filled.Schedule,
                    initiallyExpanded = halfWorkingDays.isNotEmpty() || workingDayExceptions.isNotEmpty()
                ) {
                    if (canEditCal) {
                        GlassButton(
                            text = "Add Half Working Day",
                            onClick = { showAddHalfDayDialog = true },
                            leadingIcon = Icons.Filled.Add,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cal_add_halfday_button")
                        )
                    }
                    Text(
                        text = "Half working days still count as 1 working day in report card totals and are highlighted on daily sheets and the monthly register.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    halfWorkingDays.sortedBy { it.date }.forEachIndexed { idx, hd ->
                        if (idx > 0) HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hd.name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                Text(hd.date, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            if (canEditCal) {
                                IconButton(
                                    onClick = { halfWorkingDays = halfWorkingDays.filterNot { it.id == hd.id } },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove half working day", tint = colors.negativeAmount)
                                }
                            }
                        }
                    }

                    if (workingDayExceptions.isNotEmpty()) {
                        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
                        Text(
                            text = "Owner Working-Day Exceptions (${workingDayExceptions.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent
                        )
                        workingDayExceptions.sortedBy { it.date }.forEach { ex ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${ex.date} — ${ex.note}", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                }
                                if (canEditCal) {
                                    IconButton(
                                        onClick = { workingDayExceptions = workingDayExceptions.filterNot { it.date == ex.date } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove working day exception", tint = colors.negativeAmount)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Live Working-Days Calculator (Any Date Range)
            item {
                CollapsibleGlassSection(
                    title = "Live Working-Days Calculator",
                    subtitle = "${customRangeStats.workingDays} working days",
                    leadingIcon = Icons.Filled.Calculate,
                    initiallyExpanded = true,
                    modifier = Modifier.testTag("cal_working_days_calculator")
                ) {
                    ResponsiveDatePair(
                        startValue = calcStart,
                        onStartChange = { calcStart = it },
                        startLabel = "From (YYYY-MM-DD)",
                        startTag = null,
                        endValue = calcEnd,
                        onEndChange = { calcEnd = it },
                        endLabel = "To (YYYY-MM-DD)",
                        endTag = null,
                        readOnly = false
                    )
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        tintOverride = colors.secondaryContainer
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.md)
                        ) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        CalcStatPill("Working", "${customRangeStats.workingDays}", highlight = true)
                                        CalcStatPill("Half-Days", "${customRangeStats.halfWorkingDays}")
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        CalcStatPill("Holidays", "${customRangeStats.holidayDays}")
                                        CalcStatPill("Weekly Off", "${customRangeStats.weeklyOffDays}")
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    CalcStatPill("Working", "${customRangeStats.workingDays}", highlight = true)
                                    CalcStatPill("Half-Days", "${customRangeStats.halfWorkingDays}")
                                    CalcStatPill("Holidays", "${customRangeStats.holidayDays}")
                                    CalcStatPill("Weekly Off", "${customRangeStats.weeklyOffDays}")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canEditCal) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                GlassButton(
                    text = "Save School Calendar ($schoolName)",
                    onClick = { viewModel.saveSchoolCalendar(draftConfig) },
                    enabled = termValidationError == null,
                    leadingIcon = Icons.Filled.Save,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cal_save_button")
                )
            }
        }
    }

    if (showAddHolidayDialog) {
        AddHolidayDialog(
            defaultDate = LeaveSubDateUtils.todayIso(),
            onAdd = { hol ->
                holidays = (holidays + hol).sortedBy { it.startDate }
                showAddHolidayDialog = false
            },
            onDismiss = { showAddHolidayDialog = false }
        )
    }

    if (showAddHalfDayDialog) {
        AddHalfWorkingDayDialog(
            defaultDate = LeaveSubDateUtils.todayIso(),
            onAdd = { hd ->
                halfWorkingDays = (halfWorkingDays.filterNot { it.date == hd.date } + hd).sortedBy { it.date }
                showAddHalfDayDialog = false
            },
            onDismiss = { showAddHalfDayDialog = false }
        )
    }
}

@Composable
private fun ResponsiveDatePair(
    startValue: String,
    onStartChange: (String) -> Unit,
    startLabel: String,
    startTag: String?,
    endValue: String,
    onEndChange: (String) -> Unit,
    endLabel: String,
    endTag: String?,
    readOnly: Boolean
) {
    val spacing = AppTheme.spacing
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
        if (tight) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassTextField(
                    value = startValue,
                    onValueChange = onStartChange,
                    readOnly = readOnly,
                    label = startLabel,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().let { m -> if (startTag != null) m.testTag(startTag) else m }
                )
                GlassTextField(
                    value = endValue,
                    onValueChange = onEndChange,
                    readOnly = readOnly,
                    label = endLabel,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().let { m -> if (endTag != null) m.testTag(endTag) else m }
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = startValue,
                        onValueChange = onStartChange,
                        readOnly = readOnly,
                        label = startLabel,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().let { m -> if (startTag != null) m.testTag(startTag) else m }
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = endValue,
                        onValueChange = onEndChange,
                        readOnly = readOnly,
                        label = endLabel,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().let { m -> if (endTag != null) m.testTag(endTag) else m }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalcStatPill(label: String, value: String, highlight: Boolean = false) {
    val colors = AppTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) colors.primaryAccent else colors.onSecondaryContainer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddHolidayDialog(
    defaultDate: String,
    onAdd: (CalendarHoliday) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var name by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf(defaultDate) }
    var endDate by remember { mutableStateOf(defaultDate) }
    var kind by remember { mutableStateOf(HolidayKind.HOLIDAY) }
    var error by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Add Holiday / Declared Off",
        icon = Icons.Filled.EventBusy,
        confirmLabel = "Add",
        onConfirm = {
            val s = startDate.trim()
            val e = endDate.trim().ifBlank { s }
            when {
                name.trim().isEmpty() -> error = "Enter a holiday name."
                !LeaveSubDateUtils.isValidIsoDate(s) || !LeaveSubDateUtils.isValidIsoDate(e) ->
                    error = "Use valid YYYY-MM-DD dates."
                e < s -> error = "End date cannot be before start date."
                else -> onAdd(
                    CalendarHoliday(
                        id = "hol_${s.replace("-", "_")}_${System.currentTimeMillis() % 10000}",
                        name = name.trim(),
                        startDate = s,
                        endDate = e,
                        kind = kind
                    )
                )
            }
        },
        dismissLabel = "Cancel"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = "Name (e.g. Winter Break)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                HolidayKind.entries.forEach { k ->
                    GlassChip(
                        label = k.label,
                        selected = kind == k,
                        onClick = { kind = k }
                    )
                }
            }
            GlassTextField(
                value = startDate,
                onValueChange = {
                    startDate = it
                    if (endDate.isBlank() || endDate < it) endDate = it
                    error = null
                },
                label = "Start Date (YYYY-MM-DD)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = endDate,
                onValueChange = { endDate = it; error = null },
                label = "End Date (same for single day)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) {
                Text(error!!, style = MaterialTheme.typography.bodySmall, color = colors.negativeAmount)
            }
        }
    }
}

@Composable
private fun AddHalfWorkingDayDialog(
    defaultDate: String,
    onAdd: (HalfWorkingDayEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var name by remember { mutableStateOf("Half Working Day") }
    var date by remember { mutableStateOf(defaultDate) }
    var error by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Add Half Working Day",
        icon = Icons.Filled.Schedule,
        confirmLabel = "Add",
        onConfirm = {
            val d = date.trim()
            if (!LeaveSubDateUtils.isValidIsoDate(d)) {
                error = "Use a valid YYYY-MM-DD date."
            } else {
                onAdd(
                    HalfWorkingDayEntry(
                        id = "half_${d.replace("-", "_")}",
                        date = d,
                        name = name.trim().ifBlank { "Half Working Day" }
                    )
                )
            }
        },
        dismissLabel = "Cancel"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = date,
                onValueChange = { date = it; error = null },
                label = "Date (YYYY-MM-DD)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = "Label (e.g. PTM Half Day)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) {
                Text(error!!, style = MaterialTheme.typography.bodySmall, color = colors.negativeAmount)
            }
        }
    }
}

// =============================================================================
// TAB 3: TERM SUMMARY & REPORT CARD AUTO-FILL / RECALCULATE
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TermAttendanceSummaryTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    selectedSchoolDocId: String,
    selectedClassName: String,
    selectedSection: String
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    var selectedTerm by remember { mutableIntStateOf(1) }
    var confirmSectionRecalc by remember { mutableStateOf(false) }
    var confirmStudentRecalc by remember { mutableStateOf<StudentEntity?>(null) }

    LaunchedEffect(uiState.filter.session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
    }

    val schoolRec = uiState.schoolRecordsByDocId[selectedSchoolDocId]
    val schLongId = schoolRec?.stableId ?: uiState.activeSchool.id
    val autoFillOn = schoolRec?.autoFillReportAttendance ?: false
    val normSec = selectedSection.trim().uppercase().ifBlank { "A" }
    val canRecalc = uiState.canEditSectionAttendance(selectedSchoolDocId, selectedClassName, normSec) ||
        uiState.canEditCoScholasticForSection(selectedClassName, normSec)

    val cal = uiState.calendarForSchool(selectedSchoolDocId, uiState.filter.session)
    val (termStart, termEnd) = SchoolCalendarEngine.termDateRange(cal, selectedTerm)
    val termWorkingDays = SchoolCalendarEngine.countWorkingDaysInRange(cal, termStart, termEnd).workingDays

    val students = remember(uiState.allStudents, schLongId, uiState.filter.session, selectedClassName, normSec) {
        uiState.allStudents
            .filter {
                it.schoolId == schLongId &&
                    it.session == uiState.filter.session &&
                    !com.example.domain.StudentLifecycle.isArchived(it) &&
                    it.className.equals(selectedClassName, ignoreCase = true) &&
                    it.section.equals(normSec, ignoreCase = true)
            }
            .sortedWith(compareBy({ it.rollNo }, { it.name.lowercase() }))
    }

    val manualCountInSection = remember(students, selectedTerm, uiState.allTermInfos, uiState.termInfoManualOverrideByStudentTerm, autoFillOn) {
        students.count { st ->
            uiState.effectiveTermAttendanceForStudent(st.id, selectedTerm).isManual
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.md,
            bottom = spacing.xl
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                AdaptiveTitleText(
                    text = "Term Attendance — Class $selectedClassName-$normSec",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    listOf(1 to "Term-I", 2 to "Term-II").forEach { (termNo, label) ->
                        GlassChip(
                            label = label,
                            selected = selectedTerm == termNo,
                            onClick = { selectedTerm = termNo },
                            modifier = Modifier.testTag("term_summary_chip_$termNo")
                        )
                    }
                }

                Text(
                    text = "Range: $termStart to $termEnd  •  Calendar Working Days: $termWorkingDays",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                GlassSurface(
                    shape = RoundedCornerShape(radii.sm),
                    intensity = GlassIntensity.Subtle,
                    tintOverride = if (autoFillOn) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (autoFillOn) {
                            "Report Card Auto-Fill is ON for ${schoolRec?.name ?: uiState.activeSchool.name}. Daily totals (P=1, Lt=1, H=0.5, A/L=0) fill report cards automatically while manually typed values stay protected."
                        } else {
                            "Report Card Auto-Fill is OFF (default). Report cards use manually typed attendance until you enable the switch in Settings or tap Recalculate below."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (autoFillOn) colors.positiveAmount else colors.onWarningMoneyDue,
                        modifier = Modifier.padding(spacing.sm)
                    )
                }

                if (canRecalc && students.isNotEmpty()) {
                    GlassButton(
                        text = "Recalculate Section Term-$selectedTerm",
                        onClick = { confirmSectionRecalc = true },
                        leadingIcon = Icons.Filled.Refresh,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recalc_section_term_button")
                    )
                }
            }
        }

        if (students.isEmpty()) {
            item {
                EmptyState(
                    icon = AppIcons.Attendance,
                    title = "No Students Found",
                    message = "No students in Class $selectedClassName-$normSec for session ${uiState.filter.session}."
                )
            }
        } else {
            items(students, key = { "ts_${it.id}_$selectedTerm" }) { st ->
                val comp = uiState.computeStudentTermAttendance(st.id, selectedTerm)
                val eff = uiState.effectiveTermAttendanceForStudent(st.id, selectedTerm)
                val pctStr = String.format(Locale.US, "%.1f%%", comp.attendancePercent)

                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Roll ${st.rollNo} • ${st.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Daily: ${comp.formattedRawDaysPresent()}/${comp.totalWorkingDays} ($pctStr)  •  P:${comp.presentCount} Lt:${comp.lateCount} H:${comp.halfDayCount} L:${comp.leaveCount} A:${comp.absentCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(radii.sm),
                            color = when {
                                eff.isManual -> colors.warningMoneyDueContainer
                                eff.isAutoFilled -> colors.positiveAmountContainer
                                else -> colors.solidSubtleSurface
                            }
                        ) {
                            Text(
                                text = when {
                                    eff.isManual -> "Manual"
                                    eff.isAutoFilled -> "Auto"
                                    else -> "Saved"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    eff.isManual -> colors.warningMoneyDue
                                    eff.isAutoFilled -> colors.positiveAmount
                                    else -> colors.textSecondary
                                },
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                            )
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                Text(
                                    text = "Report Card Value: ${eff.daysPresent} / ${eff.workingDays}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.primaryAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (canRecalc) {
                                    GlassButton(
                                        text = "Recalculate",
                                        onClick = {
                                            if (eff.isManual) {
                                                confirmStudentRecalc = st
                                            } else {
                                                viewModel.recalculateStudentTermAttendance(st.id, selectedTerm)
                                            }
                                        },
                                        leadingIcon = Icons.Filled.Refresh,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("recalc_student_${st.id}")
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Report Card Value: ${eff.daysPresent} / ${eff.workingDays}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.primaryAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (canRecalc) {
                                    GlassButton(
                                        text = "Recalculate",
                                        onClick = {
                                            if (eff.isManual) {
                                                confirmStudentRecalc = st
                                            } else {
                                                viewModel.recalculateStudentTermAttendance(st.id, selectedTerm)
                                            }
                                        },
                                        leadingIcon = Icons.Filled.Refresh,
                                        variant = GlassButtonVariant.Text,
                                        modifier = Modifier.testTag("recalc_student_${st.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmSectionRecalc) {
        val manualWarning = if (manualCountInSection > 0) {
            " This will overwrite manually typed attendance values for $manualCountInSection student(s) in Class $selectedClassName-$normSec."
        } else ""
        GlassDialog(
            onDismissRequest = { confirmSectionRecalc = false },
            title = "Recalculate Term-$selectedTerm Attendance?",
            icon = Icons.Filled.Refresh,
            confirmLabel = "Recalculate All",
            onConfirm = {
                confirmSectionRecalc = false
                viewModel.recalculateSectionTermAttendance(
                    schoolDocId = selectedSchoolDocId,
                    className = selectedClassName,
                    section = normSec,
                    termNo = selectedTerm
                )
            },
            dismissLabel = "Cancel",
            isDestructiveConfirm = manualCountInSection > 0
        ) {
            Text(
                "Update Term-$selectedTerm report card attendance for all ${students.size} student(s) from daily attendance sheets?$manualWarning",
                color = colors.textPrimary
            )
        }
    }

    confirmStudentRecalc?.let { st ->
        GlassDialog(
            onDismissRequest = { confirmStudentRecalc = null },
            title = "Overwrite Manual Attendance?",
            icon = Icons.Filled.Refresh,
            confirmLabel = "Overwrite",
            onConfirm = {
                confirmStudentRecalc = null
                viewModel.recalculateStudentTermAttendance(st.id, selectedTerm)
            },
            dismissLabel = "Cancel",
            isDestructiveConfirm = true
        ) {
            Text(
                "${st.name} has a manually entered Term-$selectedTerm attendance value. Replace it with the calculated daily attendance total?",
                color = colors.textPrimary
            )
        }
    }
}

// =============================================================================
// TAB 4: REPORTS, OFFLINE A4 PDFS & LOW ATTENDANCE CSV
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceReportsTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    selectedSchoolDocId: String,
    selectedClassName: String,
    selectedSection: String,
    selectedDateIso: String
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val normSec = selectedSection.trim().uppercase().ifBlank { "A" }
    val cal = uiState.calendarForSchool(selectedSchoolDocId, uiState.filter.session)
    val todayParts = selectedDateIso.split("-")

    LaunchedEffect(uiState.filter.session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
    }
    var selectedYear by remember(selectedDateIso) { mutableIntStateOf(todayParts.getOrNull(0)?.toIntOrNull() ?: 2026) }
    var selectedMonth by remember(selectedDateIso) { mutableIntStateOf(todayParts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 4) }

    var summaryStart by remember(selectedSchoolDocId, uiState.filter.session) { mutableStateOf(cal.term1StartDate) }
    var summaryEnd by remember(selectedSchoolDocId, uiState.filter.session) { mutableStateOf(cal.term1EndDate) }

    var lowScopeWholeSchool by remember { mutableStateOf(false) }
    var lowThresholdText by remember { mutableStateOf("75") }
    val lowThreshold = (lowThresholdText.toIntOrNull() ?: 75).coerceIn(1, 100)

    val lowRows = remember(
        uiState.studentAttendanceSheets, uiState.allStudents, selectedSchoolDocId,
        selectedClassName, normSec, lowScopeWholeSchool, summaryStart, summaryEnd, lowThreshold
    ) {
        uiState.computeLowAttendanceRows(
            schoolDocIdFilter = selectedSchoolDocId,
            classNameFilter = if (lowScopeWholeSchool) null else selectedClassName,
            sectionFilter = if (lowScopeWholeSchool) null else normSec,
            startDate = summaryStart.trim(),
            endDate = summaryEnd.trim(),
            thresholdPercent = lowThreshold
        )
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportLowAttendanceCsvToUri(
                destinationUri = uri,
                schoolDocId = selectedSchoolDocId,
                classNameFilter = if (lowScopeWholeSchool) null else selectedClassName,
                sectionFilter = if (lowScopeWholeSchool) null else normSec,
                startDate = summaryStart.trim(),
                endDate = summaryEnd.trim(),
                thresholdPercent = lowThreshold
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.md,
            bottom = spacing.xl
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        // 1. Daily Attendance Sheet PDF
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                AdaptiveTitleText(
                    text = "1. Daily Attendance Sheet (A4 Portrait PDF)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                Text(
                    text = "Section: Class $selectedClassName-$normSec  •  Date: $selectedDateIso",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                GlassButton(
                    text = "Preview & Print Daily Sheet PDF",
                    onClick = {
                        viewModel.generateDailyAttendancePdf(
                            schoolDocId = selectedSchoolDocId,
                            className = selectedClassName,
                            section = normSec,
                            dateIso = selectedDateIso
                        )
                    },
                    leadingIcon = Icons.Filled.PictureAsPdf,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_daily_pdf_button")
                )
            }
        }

        // 2. Monthly Attendance Register PDF
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                AdaptiveTitleText(
                    text = "2. Monthly Attendance Register (A4 Landscape PDF)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                Text(
                    text = "Class $selectedClassName-$normSec • Up to 31 days across, shaded holidays, P/A/L/Lt/H codes, per-student and per-day totals, paginated for 50+ students.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                val (sy, ey) = SchoolCalendarEngine.parseSessionYears(uiState.filter.session)
                val years = listOf(sy, ey).distinct().map { it.toString() }
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            CompactDropdownSelector(
                                label = "Month",
                                selectedValue = MONTH_LABELS[(selectedMonth - 1).coerceIn(0, 11)],
                                options = MONTH_LABELS,
                                onSelect = { chosen ->
                                    val idx = MONTH_LABELS.indexOf(chosen)
                                    if (idx >= 0) selectedMonth = idx + 1
                                },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "report_month_picker"
                            )
                            CompactDropdownSelector(
                                label = "Year",
                                selectedValue = selectedYear.toString(),
                                options = years,
                                onSelect = { chosen -> chosen.toIntOrNull()?.let { selectedYear = it } },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "report_year_picker"
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            CompactDropdownSelector(
                                label = "Month",
                                selectedValue = MONTH_LABELS[(selectedMonth - 1).coerceIn(0, 11)],
                                options = MONTH_LABELS,
                                onSelect = { chosen ->
                                    val idx = MONTH_LABELS.indexOf(chosen)
                                    if (idx >= 0) selectedMonth = idx + 1
                                },
                                modifier = Modifier.weight(1.3f),
                                testTag = "report_month_picker"
                            )
                            CompactDropdownSelector(
                                label = "Year",
                                selectedValue = selectedYear.toString(),
                                options = years,
                                onSelect = { chosen -> chosen.toIntOrNull()?.let { selectedYear = it } },
                                modifier = Modifier.weight(0.7f),
                                testTag = "report_year_picker"
                            )
                        }
                    }
                }
                GlassButton(
                    text = "Preview & Print Monthly Register PDF",
                    onClick = {
                        val label = "${MONTH_LABELS[(selectedMonth - 1).coerceIn(0, 11)]} $selectedYear"
                        viewModel.generateMonthlyRegisterPdf(
                            schoolDocId = selectedSchoolDocId,
                            className = selectedClassName,
                            section = normSec,
                            year = selectedYear,
                            month1Based = selectedMonth,
                            monthLabel = label
                        )
                    },
                    leadingIcon = Icons.Filled.CalendarMonth,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_monthly_pdf_button")
                )
            }
        }

        // 3. Date Range Selector + Student-wise Summary PDF
        item {
            CollapsibleGlassSection(
                title = "3. Student-Wise Summary (Date Range)",
                leadingIcon = Icons.Filled.PictureAsPdf,
                initiallyExpanded = true
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = "Term-I",
                        selected = summaryStart == cal.term1StartDate && summaryEnd == cal.term1EndDate,
                        onClick = { summaryStart = cal.term1StartDate; summaryEnd = cal.term1EndDate }
                    )
                    GlassChip(
                        label = "Term-II",
                        selected = summaryStart == cal.term2StartDate && summaryEnd == cal.term2EndDate,
                        onClick = { summaryStart = cal.term2StartDate; summaryEnd = cal.term2EndDate }
                    )
                    GlassChip(
                        label = "Full Session",
                        selected = summaryStart == cal.term1StartDate && summaryEnd == cal.term2EndDate,
                        onClick = { summaryStart = cal.term1StartDate; summaryEnd = cal.term2EndDate }
                    )
                }
                ResponsiveDatePair(
                    startValue = summaryStart,
                    onStartChange = { summaryStart = it },
                    startLabel = "From",
                    startTag = null,
                    endValue = summaryEnd,
                    onEndChange = { summaryEnd = it },
                    endLabel = "To",
                    endTag = null,
                    readOnly = false
                )
                GlassButton(
                    text = "Preview & Print Student Summary PDF",
                    onClick = {
                        viewModel.generateStudentAttendanceSummaryPdf(
                            schoolDocId = selectedSchoolDocId,
                            className = selectedClassName,
                            section = normSec,
                            startDate = summaryStart.trim(),
                            endDate = summaryEnd.trim()
                        )
                    },
                    leadingIcon = Icons.Filled.PictureAsPdf,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_summary_pdf_button")
                )
            }
        }

        // 4. Low Attendance List
        item {
            GlassCard(
                intensity = GlassIntensity.Regular,
                modifier = Modifier.testTag("report_low_attendance_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = colors.negativeAmount)
                    AdaptiveTitleText(
                        text = "4. Low Attendance List (< $lowThreshold%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = "Class $selectedClassName-$normSec",
                        selected = !lowScopeWholeSchool,
                        onClick = { lowScopeWholeSchool = false },
                        modifier = Modifier.testTag("low_scope_section")
                    )
                    GlassChip(
                        label = "Whole School",
                        selected = lowScopeWholeSchool,
                        onClick = { lowScopeWholeSchool = true },
                        modifier = Modifier.testTag("low_scope_school")
                    )
                    Box(modifier = Modifier.width(104.dp)) {
                        GlassTextField(
                            value = lowThresholdText,
                            onValueChange = { lowThresholdText = it.filter(Char::isDigit).take(3) },
                            label = "Min %",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("low_threshold_input")
                        )
                    }
                }

                Text(
                    text = "${lowRows.size} student(s) below $lowThreshold% between $summaryStart and $summaryEnd.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lowRows.isNotEmpty()) colors.negativeAmount else colors.positiveAmount,
                    fontWeight = FontWeight.SemiBold
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            GlassButton(
                                text = "A4 PDF",
                                onClick = {
                                    viewModel.generateLowAttendancePdf(
                                        schoolDocId = selectedSchoolDocId,
                                        classNameFilter = if (lowScopeWholeSchool) null else selectedClassName,
                                        sectionFilter = if (lowScopeWholeSchool) null else normSec,
                                        startDate = summaryStart.trim(),
                                        endDate = summaryEnd.trim(),
                                        thresholdPercent = lowThreshold
                                    )
                                },
                                leadingIcon = Icons.Filled.PictureAsPdf,
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_low_pdf_button")
                            )
                            GlassButton(
                                text = "Export CSV",
                                onClick = {
                                    val scopeSlug = if (lowScopeWholeSchool) "WholeSchool" else "${selectedClassName}_$normSec"
                                    exportCsvLauncher.launch("LowAttendance_${scopeSlug}_below${lowThreshold}pct.csv")
                                },
                                leadingIcon = Icons.Filled.Download,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_low_csv_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassButton(
                                text = "A4 PDF",
                                onClick = {
                                    viewModel.generateLowAttendancePdf(
                                        schoolDocId = selectedSchoolDocId,
                                        classNameFilter = if (lowScopeWholeSchool) null else selectedClassName,
                                        sectionFilter = if (lowScopeWholeSchool) null else normSec,
                                        startDate = summaryStart.trim(),
                                        endDate = summaryEnd.trim(),
                                        thresholdPercent = lowThreshold
                                    )
                                },
                                leadingIcon = Icons.Filled.PictureAsPdf,
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_low_pdf_button")
                            )
                            GlassButton(
                                text = "Export CSV",
                                onClick = {
                                    val scopeSlug = if (lowScopeWholeSchool) "WholeSchool" else "${selectedClassName}_$normSec"
                                    exportCsvLauncher.launch("LowAttendance_${scopeSlug}_below${lowThreshold}pct.csv")
                                },
                                leadingIcon = Icons.Filled.Download,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_low_csv_button")
                            )
                        }
                    }
                }

                if (lowRows.isNotEmpty()) {
                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
                    lowRows.take(25).forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${row.student.className}-${row.student.section} • Roll ${row.student.rollNo} • ${row.student.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Present: ${String.format(Locale.US, "%.1f", row.weightedDaysPresent)}/${row.totalWorkingDays}  •  Absent: ${row.absentCount}  •  Leave: ${row.leaveCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.1f%%", row.attendancePercent),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.negativeAmount
                            )
                        }
                    }
                    if (lowRows.size > 25) {
                        Text(
                            text = "Showing first 25 of ${lowRows.size}. Export PDF or CSV for the full list.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
