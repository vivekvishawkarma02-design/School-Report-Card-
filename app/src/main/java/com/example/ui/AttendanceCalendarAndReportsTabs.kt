package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.CalendarHoliday
import com.example.domain.DayCalendarStatus
import com.example.domain.DayOfWeekCode
import com.example.domain.HalfWorkingDayEntry
import com.example.domain.HolidayKind
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.DesignTokens
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.ProgressRing
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassChip
import com.example.ui.theme.AppTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

private val MONTH_LABELS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private val WEEKDAY_HEADERS_EN = listOf("M", "T", "W", "T", "F", "S", "S")
private val WEEKDAY_HEADERS_HI = listOf("सो", "मं", "बु", "गु", "शु", "श", "र")

// =============================================================================
// TAB 2: SCHOOL CALENDAR (PER SCHOOL & SESSION + MONTHLY GRID)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SchoolCalendarTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit,
    onOpenDailyForDate: (String) -> Unit = {}
) {
    val isHindi = uiState.phase10HindiLabels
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
    var quickDialogDefaultDate by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var selectedGridDateIso by remember { mutableStateOf<String?>(null) }

    val todayParts = remember { LeaveSubDateUtils.todayIso().split("-") }
    var gridYear by remember { mutableIntStateOf(todayParts.getOrNull(0)?.toIntOrNull() ?: 2026) }
    var gridMonth by remember { mutableIntStateOf(todayParts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 4) }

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
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.md,
                bottom = DesignTokens.Spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            if (visibleSchools.size > 1) {
                item {
                    InfoCard {
                        CompactDropdownSelector(
                            label = "${p10Label(isHindi, "विद्यालय", "School")} ($session)",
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

            // Monthly Attendance Calendar Grid Card with ProgressRing
            item {
                MonthlyCalendarGridCard(
                    config = draftConfig,
                    session = session,
                    year = gridYear,
                    month1Based = gridMonth,
                    onYearChange = { gridYear = it },
                    onMonthChange = { gridMonth = it },
                    onDayTap = { dateIso -> selectedGridDateIso = dateIso },
                    isHindi = isHindi
                )
            }

            // 1. Working Days of Week
            item {
                InfoCard {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "सप्ताह के कार्य दिवस", "Working Days of the Week"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "$schoolName की पीरियड संरचना से डिफ़ॉल्ट; सत्र $session के लिए बदलें।",
                            "Defaulted from $schoolName's period structure; toggle to override for session $session."
                        ),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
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
                    title = p10Label(isHindi, "सत्र तिथियाँ (सत्र $session)", "Term Dates (Session $session)"),
                    subtitle = "${p10Label(isHindi, "सत्र-I", "Term-I")} ${t1Stats.workingDays}d • ${p10Label(isHindi, "सत्र-II", "Term-II")} ${t2Stats.workingDays}d",
                    leadingIcon = Icons.Filled.CalendarMonth,
                    initiallyExpanded = true
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "प्रारूप: YYYY-MM-DD। सत्र-I और सत्र-II ओवरलैप नहीं कर सकते और सत्र $session में रहने चाहिए।",
                            "Format: YYYY-MM-DD. Term-I and Term-II cannot overlap and must stay inside session $session."
                        ),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "${p10Label(isHindi, "सत्र-I", "Term-I")} • ${t1Stats.workingDays} ${p10Label(isHindi, "कार्य दिवस", "working day(s)")} (${t1Stats.holidayDays} ${p10Label(isHindi, "अवकाश", "holiday")})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    ResponsiveDatePair(
                        startValue = term1Start,
                        onStartChange = { term1Start = it },
                        startLabel = p10Label(isHindi, "सत्र-I प्रारंभ", "Term-I Start"),
                        startTag = "cal_t1_start",
                        endValue = term1End,
                        onEndChange = { term1End = it },
                        endLabel = p10Label(isHindi, "सत्र-I समाप्ति", "Term-I End"),
                        endTag = "cal_t1_end",
                        readOnly = !canEditCal,
                        isHindi = isHindi
                    )

                    Text(
                        text = "${p10Label(isHindi, "सत्र-II", "Term-II")} • ${t2Stats.workingDays} ${p10Label(isHindi, "कार्य दिवस", "working day(s)")} (${t2Stats.holidayDays} ${p10Label(isHindi, "अवकाश", "holiday")})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    ResponsiveDatePair(
                        startValue = term2Start,
                        onStartChange = { term2Start = it },
                        startLabel = p10Label(isHindi, "सत्र-II प्रारंभ", "Term-II Start"),
                        startTag = "cal_t2_start",
                        endValue = term2End,
                        onEndChange = { term2End = it },
                        endLabel = p10Label(isHindi, "सत्र-II समाप्ति", "Term-II End"),
                        endTag = "cal_t2_end",
                        readOnly = !canEditCal,
                        isHindi = isHindi
                    )

                    if (termValidationError != null) {
                        val errorPalette = semanticColorsFor(StatusTone.ERROR)
                        Surface(
                            shape = RoundedCornerShape(DesignTokens.Radius.button),
                            color = errorPalette.container,
                            border = BorderStroke(1.dp, errorPalette.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = termValidationError,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = errorPalette.content,
                                modifier = Modifier.padding(DesignTokens.Spacing.sm)
                            )
                        }
                    }
                }
            }

            // 3. Holidays & Declared Off Days
            item {
                CollapsibleGlassSection(
                    title = p10Label(isHindi, "अवकाश व घोषित छुट्टियाँ", "Holidays & Declared Off"),
                    badgeText = "${holidays.size}",
                    leadingIcon = Icons.Filled.EventBusy,
                    initiallyExpanded = true
                ) {
                    if (canEditCal) {
                        SecondaryButton(
                            text = p10Label(isHindi, "अवकाश / छुट्टी जोड़ें", "Add Holiday / Off Day"),
                            onClick = {
                                quickDialogDefaultDate = LeaveSubDateUtils.todayIso()
                                showAddHolidayDialog = true
                            },
                            leadingIcon = Icons.Filled.Add,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cal_add_holiday_button")
                        )
                    }

                    if (holidays.isEmpty()) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "अभी तक कोई अवकाश नहीं जोड़ा गया है। एकल तिथियाँ या अवधि जोड़ें।",
                                "No holidays added yet. Add single dates (e.g. National Holiday), date ranges (e.g. Winter Break), or declared-off days."
                            ),
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        holidays.sortedBy { it.startDate }.forEachIndexed { idx, hol ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hol.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val rangeLabel = if (hol.startDate == hol.endDate) {
                                        formatIstDateDdMmmYyyy(hol.startDate)
                                    } else {
                                        "${formatIstDateDdMmmYyyy(hol.startDate)} – ${formatIstDateDdMmmYyyy(hol.endDate)}"
                                    }
                                    Text(
                                        text = "${hol.kind.label} • $rangeLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (canEditCal) {
                                    IconButton(
                                        onClick = { holidays = holidays.filterNot { it.id == hol.id } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = p10Label(isHindi, "अवकाश हटाएँ", "Remove holiday"),
                                            tint = semanticColorsFor(StatusTone.ERROR).content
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
                    title = p10Label(isHindi, "आधे कार्य दिवस व अपवाद", "Half Working Days & Exceptions"),
                    badgeText = "${halfWorkingDays.size + workingDayExceptions.size}",
                    leadingIcon = Icons.Filled.Schedule,
                    initiallyExpanded = halfWorkingDays.isNotEmpty() || workingDayExceptions.isNotEmpty()
                ) {
                    if (canEditCal) {
                        SecondaryButton(
                            text = p10Label(isHindi, "आधा कार्य दिवस जोड़ें", "Add Half Working Day"),
                            onClick = {
                                quickDialogDefaultDate = LeaveSubDateUtils.todayIso()
                                showAddHalfDayDialog = true
                            },
                            leadingIcon = Icons.Filled.Add,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cal_add_halfday_button")
                        )
                    }
                    Text(
                        text = p10Label(
                            isHindi,
                            "आधे कार्य दिवस रिपोर्ट कार्ड योग में 1 कार्य दिवस के रूप में गिने जाते हैं।",
                            "Half working days still count as 1 working day in report card totals and are highlighted on daily sheets and the monthly calendar."
                        ),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    halfWorkingDays.sortedBy { it.date }.forEachIndexed { idx, hd ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hd.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text("${formatIstDateDdMmmYyyy(hd.date)} (${hd.date})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (canEditCal) {
                                IconButton(
                                    onClick = { halfWorkingDays = halfWorkingDays.filterNot { it.id == hd.id } },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = p10Label(isHindi, "आधा दिवस हटाएँ", "Remove half working day"),
                                        tint = semanticColorsFor(StatusTone.ERROR).content
                                    )
                                }
                            }
                        }
                    }

                    if (workingDayExceptions.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text(
                            text = p10Label(isHindi, "स्वामी कार्य-दिवस अपवाद (${workingDayExceptions.size})", "Owner Working-Day Exceptions (${workingDayExceptions.size})"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        workingDayExceptions.sortedBy { it.date }.forEach { ex ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${formatIstDateDdMmmYyyy(ex.date)} — ${ex.note}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                if (canEditCal) {
                                    IconButton(
                                        onClick = { workingDayExceptions = workingDayExceptions.filterNot { it.date == ex.date } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = p10Label(isHindi, "अपवाद हटाएँ", "Remove working day exception"),
                                            tint = semanticColorsFor(StatusTone.ERROR).content
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Live Working-Days Calculator
            item {
                CollapsibleGlassSection(
                    title = p10Label(isHindi, "लाइव कार्य-दिवस कैलकुलेटर", "Live Working-Days Calculator"),
                    subtitle = "${customRangeStats.workingDays} ${p10Label(isHindi, "कार्य दिवस", "working days")}",
                    leadingIcon = Icons.Filled.Calculate,
                    initiallyExpanded = true,
                    modifier = Modifier.testTag("cal_working_days_calculator")
                ) {
                    ResponsiveDatePair(
                        startValue = calcStart,
                        onStartChange = { calcStart = it },
                        startLabel = p10Label(isHindi, "से (YYYY-MM-DD)", "From (YYYY-MM-DD)"),
                        startTag = null,
                        endValue = calcEnd,
                        onEndChange = { calcEnd = it },
                        endLabel = p10Label(isHindi, "तक (YYYY-MM-DD)", "To (YYYY-MM-DD)"),
                        endTag = null,
                        readOnly = false,
                        isHindi = isHindi
                    )
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.card),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignTokens.Spacing.md)
                        ) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        CalcStatPill(p10Label(isHindi, "कार्य", "Working"), "${customRangeStats.workingDays}", highlight = true)
                                        CalcStatPill(p10Label(isHindi, "आधा दिन", "Half-Days"), "${customRangeStats.halfWorkingDays}")
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        CalcStatPill(p10Label(isHindi, "अवकाश", "Holidays"), "${customRangeStats.holidayDays}")
                                        CalcStatPill(p10Label(isHindi, "साप्ताहिक", "Weekly Off"), "${customRangeStats.weeklyOffDays}")
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    CalcStatPill(p10Label(isHindi, "कार्य", "Working"), "${customRangeStats.workingDays}", highlight = true)
                                    CalcStatPill(p10Label(isHindi, "आधा दिन", "Half-Days"), "${customRangeStats.halfWorkingDays}")
                                    CalcStatPill(p10Label(isHindi, "अवकाश", "Holidays"), "${customRangeStats.holidayDays}")
                                    CalcStatPill(p10Label(isHindi, "साप्ताहिक", "Weekly Off"), "${customRangeStats.weeklyOffDays}")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canEditCal) {
            FloatingActionBar(
                primaryLabel = p10Label(isHindi, "कैलेंडर सहेजें ($schoolName)", "Save Calendar ($schoolName)"),
                onPrimaryClick = { viewModel.saveSchoolCalendar(draftConfig) },
                primaryEnabled = termValidationError == null,
                primaryIcon = Icons.Filled.Save,
                primaryTestTag = "cal_save_button",
                isHindi = isHindi
            )
        }
    }

    // Day Tap AppBottomSheet
    selectedGridDateIso?.let { tappedIso ->
        val dayStatus = SchoolCalendarEngine.dayStatus(draftConfig, tappedIso)
        val daySummaries = uiState.computeTodayAttendanceSummaries(tappedIso)
            .firstOrNull { it.schoolDocId == selectedSchoolDocId }
        val dayTone = when (dayStatus) {
            is DayCalendarStatus.Working -> if (dayStatus.isHalfWorkingDay) StatusTone.WARNING else StatusTone.SUCCESS
            is DayCalendarStatus.NonWorking -> if (dayStatus.isHoliday) StatusTone.ERROR else StatusTone.NEUTRAL
        }
        val dayIcon = when (dayStatus) {
            is DayCalendarStatus.Working -> if (dayStatus.isHalfWorkingDay) Icons.Filled.Schedule else Icons.Filled.CheckCircle
            is DayCalendarStatus.NonWorking -> if (dayStatus.isHoliday) Icons.Filled.EventBusy else Icons.Filled.Weekend
        }

        AppBottomSheet(
            onDismissRequest = { selectedGridDateIso = null },
            title = formatIstDateDdMmmYyyy(tappedIso),
            isHindi = isHindi,
            modifier = Modifier.testTag("calendar_day_detail_sheet")
        ) {
            StatusChip(
                label = when (dayStatus) {
                    is DayCalendarStatus.Working -> when {
                        dayStatus.isHalfWorkingDay -> p10Label(isHindi, "आधा कार्य दिवस: ${dayStatus.halfDayName}", "Half Working Day: ${dayStatus.halfDayName}")
                        dayStatus.isExceptionOverride -> p10Label(isHindi, "कार्य दिवस अपवाद: ${dayStatus.exceptionNote}", "Working Exception: ${dayStatus.exceptionNote}")
                        else -> p10Label(isHindi, "कार्य दिवस", "Working Day")
                    }
                    is DayCalendarStatus.NonWorking -> dayStatus.reasonTitle
                },
                tone = dayTone,
                leadingIcon = dayIcon,
                isHindi = isHindi
            )

            val takenSections = daySummaries?.sectionStatuses?.filter { it.taken }.orEmpty()
            if (takenSections.isNotEmpty()) {
                InfoCard {
                    Text(
                        text = p10Label(isHindi, "दर्ज अनुभाग (${takenSections.size})", "Recorded Sections (${takenSections.size})"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    takenSections.take(6).forEach { sec ->
                        Text(
                            text = "${sec.className}-${sec.section}: ${sec.presentEquivalent}/${sec.totalStudents} (${sec.presentPercent}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Text(
                    text = p10Label(isHindi, "इस तिथि के लिए अभी तक कोई उपस्थिति शीट दर्ज नहीं है।", "No attendance sheets saved for this date yet."),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                SecondaryButton(
                    text = p10Label(isHindi, "दैनिक टैब खोलें", "Open Daily Tab"),
                    onClick = {
                        selectedGridDateIso = null
                        onOpenDailyForDate(tappedIso)
                    },
                    isHindi = isHindi
                )
                if (canEditCal) {
                    SecondaryButton(
                        text = p10Label(isHindi, "अवकाश जोड़ें", "Mark Holiday"),
                        onClick = {
                            quickDialogDefaultDate = tappedIso
                            selectedGridDateIso = null
                            showAddHolidayDialog = true
                        },
                        leadingIcon = Icons.Filled.EventBusy,
                        isHindi = isHindi
                    )
                }
            }
        }
    }

    if (showAddHolidayDialog) {
        AddHolidayDialog(
            defaultDate = quickDialogDefaultDate,
            isHindi = isHindi,
            onAdd = { hol ->
                holidays = (holidays + hol).sortedBy { it.startDate }
                showAddHolidayDialog = false
            },
            onDismiss = { showAddHolidayDialog = false }
        )
    }

    if (showAddHalfDayDialog) {
        AddHalfWorkingDayDialog(
            defaultDate = quickDialogDefaultDate,
            isHindi = isHindi,
            onAdd = { hd ->
                halfWorkingDays = (halfWorkingDays.filterNot { it.date == hd.date } + hd).sortedBy { it.date }
                showAddHalfDayDialog = false
            },
            onDismiss = { showAddHalfDayDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyCalendarGridCard(
    config: SchoolCalendarConfig,
    session: String,
    year: Int,
    month1Based: Int,
    onYearChange: (Int) -> Unit,
    onMonthChange: (Int) -> Unit,
    onDayTap: (String) -> Unit,
    isHindi: Boolean
) {
    val (sy, ey) = SchoolCalendarEngine.parseSessionYears(session)
    val years = listOf(sy, ey).distinct().map { it.toString() }
    val ym = remember(year, month1Based) {
        YearMonth.of(year.coerceIn(2000, 2100), month1Based.coerceIn(1, 12))
    }
    val monthStartIso = String.format(Locale.US, "%04d-%02d-01", ym.year, ym.monthValue)
    val monthEndIso = String.format(Locale.US, "%04d-%02d-%02d", ym.year, ym.monthValue, ym.lengthOfMonth())
    val stats = remember(config, monthStartIso, monthEndIso) {
        SchoolCalendarEngine.countWorkingDaysInRange(config, monthStartIso, monthEndIso)
    }
    val workingProgress = if (stats.totalCalendarDays > 0) {
        stats.workingDays.toFloat() / stats.totalCalendarDays.toFloat()
    } else 0f

    InfoCard(modifier = Modifier.testTag("calendar_monthly_grid_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            ProgressRing(
                progress = workingProgress,
                label = "${stats.workingDays}d",
                subLabel = p10Label(isHindi, "कार्य", "Work"),
                tone = StatusTone.SUCCESS,
                size = 68.dp,
                isHindi = isHindi
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${MONTH_LABELS[(ym.monthValue - 1).coerceIn(0, 11)]} ${ym.year}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "कार्य: ${stats.workingDays} • आधे: ${stats.halfWorkingDays} • अवकाश: ${stats.holidayDays}",
                        "Working: ${stats.workingDays} • Half: ${stats.halfWorkingDays} • Holidays: ${stats.holidayDays}"
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = p10Label(isHindi, "विवरण देखने के लिए किसी तिथि पर टैप करें", "Tap any date for day details"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            CompactDropdownSelector(
                label = p10Label(isHindi, "माह", "Month"),
                selectedValue = MONTH_LABELS[(month1Based - 1).coerceIn(0, 11)],
                options = MONTH_LABELS,
                onSelect = { chosen ->
                    val idx = MONTH_LABELS.indexOf(chosen)
                    if (idx >= 0) onMonthChange(idx + 1)
                },
                modifier = Modifier.weight(1.3f),
                testTag = "calendar_grid_month_picker"
            )
            CompactDropdownSelector(
                label = p10Label(isHindi, "वर्ष", "Year"),
                selectedValue = year.toString(),
                options = years,
                onSelect = { chosen -> chosen.toIntOrNull()?.let(onYearChange) },
                modifier = Modifier.weight(0.7f),
                testTag = "calendar_grid_year_picker"
            )
        }

        // Legend with distinct color AND icon
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
        ) {
            StatusChip(p10Label(isHindi, "कार्य", "Working"), StatusTone.SUCCESS, leadingIcon = Icons.Filled.CheckCircle, isHindi = isHindi)
            StatusChip(p10Label(isHindi, "आधा दिन", "Half-Day"), StatusTone.WARNING, leadingIcon = Icons.Filled.Schedule, isHindi = isHindi)
            StatusChip(p10Label(isHindi, "अवकाश", "Holiday"), StatusTone.ERROR, leadingIcon = Icons.Filled.EventBusy, isHindi = isHindi)
            StatusChip(p10Label(isHindi, "साप्ताहिक", "Off"), StatusTone.NEUTRAL, leadingIcon = Icons.Filled.Weekend, isHindi = isHindi)
        }

        // Weekday header row
        val headers = if (isHindi) WEEKDAY_HEADERS_HI else WEEKDAY_HEADERS_EN
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            headers.forEach { hdr ->
                Text(
                    text = hdr,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val firstDowOffset = (ym.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value).coerceIn(0, 6)
        val totalCells = firstDowOffset + ym.lengthOfMonth()
        val weeks = (totalCells + 6) / 7

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in 0 until weeks) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 7) {
                        val dayNum = week * 7 + col - firstDowOffset + 1
                        if (dayNum !in 1..ym.lengthOfMonth()) {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                            val dateIso = String.format(Locale.US, "%04d-%02d-%02d", ym.year, ym.monthValue, dayNum)
                            val st = SchoolCalendarEngine.dayStatus(config, dateIso)
                            val tone = when (st) {
                                is DayCalendarStatus.Working -> if (st.isHalfWorkingDay) StatusTone.WARNING else StatusTone.SUCCESS
                                is DayCalendarStatus.NonWorking -> if (st.isHoliday) StatusTone.ERROR else StatusTone.NEUTRAL
                            }
                            val palette = semanticColorsFor(tone)
                            val icon = when (st) {
                                is DayCalendarStatus.Working -> if (st.isHalfWorkingDay) Icons.Filled.Schedule else Icons.Filled.CheckCircle
                                is DayCalendarStatus.NonWorking -> if (st.isHoliday) Icons.Filled.EventBusy else Icons.Filled.Weekend
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.container,
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .semantics {
                                        contentDescription = "${formatIstDateDdMmmYyyy(dateIso)}, ${if (st is DayCalendarStatus.Working) "Working" else st.toString()}"
                                    }
                                    .clickable(role = Role.Button) { onDayTap(dateIso) }
                                    .testTag("calendar_day_cell_$dateIso")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.content,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = palette.content,
                                        modifier = Modifier.size(11.dp)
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

@Composable
internal fun ResponsiveDatePair(
    startValue: String,
    onStartChange: (String) -> Unit,
    startLabel: String,
    startTag: String?,
    endValue: String,
    onEndChange: (String) -> Unit,
    endLabel: String,
    endTag: String?,
    readOnly: Boolean,
    isHindi: Boolean = false
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
        if (tight) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                FormField(
                    value = startValue,
                    onValueChange = onStartChange,
                    readOnly = readOnly,
                    label = startLabel,
                    singleLine = true,
                    fieldTestTag = startTag,
                    isHindi = isHindi
                )
                FormField(
                    value = endValue,
                    onValueChange = onEndChange,
                    readOnly = readOnly,
                    label = endLabel,
                    singleLine = true,
                    fieldTestTag = endTag,
                    isHindi = isHindi
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                Box(modifier = Modifier.weight(1f)) {
                    FormField(
                        value = startValue,
                        onValueChange = onStartChange,
                        readOnly = readOnly,
                        label = startLabel,
                        singleLine = true,
                        fieldTestTag = startTag,
                        isHindi = isHindi
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    FormField(
                        value = endValue,
                        onValueChange = onEndChange,
                        readOnly = readOnly,
                        label = endLabel,
                        singleLine = true,
                        fieldTestTag = endTag,
                        isHindi = isHindi
                    )
                }
            }
        }
    }
}

@Composable
private fun CalcStatPill(label: String, value: String, highlight: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddHolidayDialog(
    defaultDate: String,
    isHindi: Boolean,
    onAdd: (CalendarHoliday) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf(defaultDate) }
    var endDate by remember { mutableStateOf(defaultDate) }
    var kind by remember { mutableStateOf(HolidayKind.HOLIDAY) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var dateError by remember { mutableStateOf<String?>(null) }

    val nameFocus = remember { FocusRequester() }
    val startFocus = remember { FocusRequester() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "अवकाश / घोषित छुट्टी जोड़ें", "Add Holiday / Declared Off"),
        confirmLabel = p10Label(isHindi, "जोड़ें", "Add"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        isHindi = isHindi,
        onConfirm = {
            val s = startDate.trim()
            val e = endDate.trim().ifBlank { s }
            val errName = if (name.trim().isEmpty()) p10Label(isHindi, "अवकाश का नाम दर्ज करें।", "Enter a holiday name.") else null
            val errDate = when {
                !LeaveSubDateUtils.isValidIsoDate(s) || !LeaveSubDateUtils.isValidIsoDate(e) ->
                    p10Label(isHindi, "मान्य YYYY-MM-DD तिथियाँ दर्ज करें।", "Use valid YYYY-MM-DD dates.")
                e < s -> p10Label(isHindi, "समाप्ति तिथि प्रारंभ तिथि से पहले नहीं हो सकती।", "End date cannot be before start date.")
                else -> null
            }
            nameError = errName
            dateError = errDate
            if (errName != null || errDate != null) {
                focusFirstInvalidField(
                    listOf(
                        (errName != null) to nameFocus,
                        (errDate != null) to startFocus
                    )
                )
            } else {
                onAdd(
                    CalendarHoliday(
                        id = "hol_${s.replace("-", "_")}_${System.currentTimeMillis() % 10000}",
                        name = name.trim(),
                        startDate = s,
                        endDate = e,
                        kind = kind
                    )
                )
            }
        }
    ) {
        FormField(
            value = name,
            onValueChange = { name = it; nameError = null },
            label = p10Label(isHindi, "नाम (जैसे शीतकालीन अवकाश)", "Name (e.g. Winter Break)"),
            errorText = nameError,
            focusRequester = nameFocus,
            singleLine = true,
            isHindi = isHindi
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
        ) {
            HolidayKind.entries.forEach { k ->
                GlassChip(
                    label = k.label,
                    selected = kind == k,
                    onClick = { kind = k }
                )
            }
        }
        FormField(
            value = startDate,
            onValueChange = {
                startDate = it
                if (endDate.isBlank() || endDate < it) endDate = it
                dateError = null
            },
            label = p10Label(isHindi, "प्रारंभ तिथि (YYYY-MM-DD)", "Start Date (YYYY-MM-DD)"),
            errorText = dateError,
            focusRequester = startFocus,
            singleLine = true,
            isHindi = isHindi
        )
        FormField(
            value = endDate,
            onValueChange = { endDate = it; dateError = null },
            label = p10Label(isHindi, "समाप्ति तिथि (एकल दिन के लिए समान)", "End Date (same for single day)"),
            singleLine = true,
            isHindi = isHindi
        )
    }
}

@Composable
private fun AddHalfWorkingDayDialog(
    defaultDate: String,
    isHindi: Boolean,
    onAdd: (HalfWorkingDayEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("Half Working Day") }
    var date by remember { mutableStateOf(defaultDate) }
    var dateError by remember { mutableStateOf<String?>(null) }
    val dateFocus = remember { FocusRequester() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "आधा कार्य दिवस जोड़ें", "Add Half Working Day"),
        confirmLabel = p10Label(isHindi, "जोड़ें", "Add"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        isHindi = isHindi,
        onConfirm = {
            val d = date.trim()
            if (!LeaveSubDateUtils.isValidIsoDate(d)) {
                dateError = p10Label(isHindi, "मान्य YYYY-MM-DD तिथि दर्ज करें।", "Use a valid YYYY-MM-DD date.")
                focusFirstInvalidField(listOf(true to dateFocus))
            } else {
                onAdd(
                    HalfWorkingDayEntry(
                        id = "half_${d.replace("-", "_")}",
                        date = d,
                        name = name.trim().ifBlank { "Half Working Day" }
                    )
                )
            }
        }
    ) {
        FormField(
            value = date,
            onValueChange = { date = it; dateError = null },
            label = p10Label(isHindi, "तिथि (YYYY-MM-DD)", "Date (YYYY-MM-DD)"),
            errorText = dateError,
            focusRequester = dateFocus,
            singleLine = true,
            isHindi = isHindi
        )
        FormField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(isHindi, "लेबल (जैसे PTM आधा दिन)", "Label (e.g. PTM Half Day)"),
            singleLine = true,
            isHindi = isHindi
        )
    }
}
