package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppModule
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TeacherAttendanceStatus
import com.example.domain.TeacherDailyAttendanceRow
import com.example.domain.TeacherMonthlyAttendanceSummaryRow
import com.example.domain.TeacherWorkloadReportRow
import com.example.domain.WorkloadReportPeriodMode
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

// =============================================================================
// 1. WORKLOAD REPORT SCREEN (A4 PDF + CSV + MULTI-SCHOOL)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkloadReportScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    var selectedSchoolDocId by remember { mutableStateOf("") } // "" = All Schools
    var selectedTeacherId by remember { mutableStateOf("") } // "" = All Teachers
    var periodMode by remember { mutableStateOf(WorkloadReportPeriodMode.WEEK) }
    var referenceDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIsoDate()) }

    val schoolOptions = remember(uiState.activeSchools, uiState.schoolDocIdByLongId) {
        listOf("" to "All Schools") + uiState.activeSchools.mapNotNull { sch ->
            uiState.schoolDocIdByLongId[sch.id]?.let { it to sch.name }
        }
    }
    val allTeachers = remember(uiState.teachers, uiState.timetableCells) {
        uiState.availableTimetableTeachers()
    }
    val teacherOptions = remember(allTeachers) {
        listOf("" to "All Teachers") + allTeachers.map { it.id to it.name }
    }

    val rows: List<TeacherWorkloadReportRow> = remember(
        referenceDateIso,
        selectedSchoolDocId,
        selectedTeacherId,
        uiState.filter.session,
        uiState.teachers,
        uiState.activeSessionTimetableCells,
        uiState.classAssignments,
        uiState.substitutions,
        uiState.effectivePeriodStructuresBySchool,
        uiState.schoolNamesByDocId
    ) {
        uiState.computeWorkloadReport(
            referenceDateIso = referenceDateIso,
            schoolIdFilter = selectedSchoolDocId.ifBlank { null },
            teacherIdFilter = selectedTeacherId.ifBlank { null }
        )
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportWorkloadCsvToUri(
                destinationUri = uri,
                referenceDateIso = referenceDateIso,
                periodMode = periodMode,
                schoolIdFilter = selectedSchoolDocId.ifBlank { null },
                teacherIdFilter = selectedTeacherId.ifBlank { null }
            )
        }
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Teacher Workload Report",
                subtitle = "Session ${uiState.filter.session} • ${rows.size} teacher(s) • Periods, Free & Subs",
                onNavigationClick = onBack,
                backTestTag = "workload_back_button",
                applyStatusBarInsets = false
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("workload_report_list"),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    end = spacing.lg,
                    top = spacing.md,
                    bottom = spacing.lg
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item {
                    CollapsibleGlassSection(
                        title = "Filters & Period",
                        subtitle = "${periodMode.label} • $referenceDateIso",
                        leadingIcon = Icons.Filled.Tune,
                        initiallyExpanded = true
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                    if (schoolOptions.size > 2) {
                                        CompactDropdownSelector(
                                            label = "School Scope",
                                            selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: "All Schools",
                                            options = schoolOptions.map { it.second },
                                            onSelect = { picked ->
                                                selectedSchoolDocId = schoolOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "workload_school_filter"
                                        )
                                    }
                                    CompactDropdownSelector(
                                        label = "Teacher",
                                        selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: "All Teachers",
                                        options = teacherOptions.map { it.second },
                                        onSelect = { picked ->
                                            selectedTeacherId = teacherOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        testTag = "workload_teacher_filter"
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    if (schoolOptions.size > 2) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            CompactDropdownSelector(
                                                label = "School Scope",
                                                selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: "All Schools",
                                                options = schoolOptions.map { it.second },
                                                onSelect = { picked ->
                                                    selectedSchoolDocId = schoolOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                                },
                                                testTag = "workload_school_filter"
                                            )
                                        }
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        CompactDropdownSelector(
                                            label = "Teacher",
                                            selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: "All Teachers",
                                            options = teacherOptions.map { it.second },
                                            onSelect = { picked ->
                                                selectedTeacherId = teacherOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                            },
                                            testTag = "workload_teacher_filter"
                                        )
                                    }
                                }
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            WorkloadReportPeriodMode.entries.forEach { mode ->
                                GlassChip(
                                    label = mode.label,
                                    selected = periodMode == mode,
                                    onClick = { periodMode = mode },
                                    modifier = Modifier.testTag("workload_mode_${mode.name}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    val delta = if (periodMode == WorkloadReportPeriodMode.WEEK) -7 else -30
                                    referenceDateIso = LeaveSubDateUtils.addDays(referenceDateIso, delta)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("workload_prev_period")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous period",
                                    tint = colors.primaryAccent
                                )
                            }
                            Text(
                                text = referenceDateIso,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            IconButton(
                                onClick = {
                                    val delta = if (periodMode == WorkloadReportPeriodMode.WEEK) 7 else 30
                                    referenceDateIso = LeaveSubDateUtils.addDays(referenceDateIso, delta)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("workload_next_period")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next period",
                                    tint = colors.primaryAccent
                                )
                            }
                        }
                    }
                }

                if (rows.isEmpty()) {
                    item {
                        EmptyState(
                            icon = AppIcons.Timetable,
                            title = "No Matching Teachers",
                            message = "No teachers match the selected filters yet. Add teachers or timetable periods to view workload."
                        )
                    }
                } else {
                    items(rows, key = { it.teacherId }) { row ->
                        WorkloadTeacherCard(
                            row = row,
                            periodMode = periodMode,
                            schoolNamesByDocId = uiState.schoolNamesByDocId
                        )
                    }
                }
            }

            StickyGlassActionBar(applyNavigationBarInsets = false) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            GlassButton(
                                text = "Export A4 PDF",
                                onClick = {
                                    viewModel.generateWorkloadReportPdf(
                                        referenceDateIso = referenceDateIso,
                                        periodMode = periodMode,
                                        schoolIdFilter = selectedSchoolDocId.ifBlank { null },
                                        teacherIdFilter = selectedTeacherId.ifBlank { null }
                                    )
                                },
                                enabled = rows.isNotEmpty(),
                                leadingIcon = Icons.Filled.PictureAsPdf,
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("workload_export_pdf_button")
                            )
                            GlassButton(
                                text = "Export CSV",
                                onClick = { exportCsvLauncher.launch("Workload_Report_${referenceDateIso}.csv") },
                                enabled = rows.isNotEmpty(),
                                leadingIcon = Icons.Filled.Download,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("workload_export_csv_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassButton(
                                text = "Export A4 PDF",
                                onClick = {
                                    viewModel.generateWorkloadReportPdf(
                                        referenceDateIso = referenceDateIso,
                                        periodMode = periodMode,
                                        schoolIdFilter = selectedSchoolDocId.ifBlank { null },
                                        teacherIdFilter = selectedTeacherId.ifBlank { null }
                                    )
                                },
                                enabled = rows.isNotEmpty(),
                                leadingIcon = Icons.Filled.PictureAsPdf,
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("workload_export_pdf_button")
                            )
                            GlassButton(
                                text = "Export CSV",
                                onClick = { exportCsvLauncher.launch("Workload_Report_${referenceDateIso}.csv") },
                                enabled = rows.isNotEmpty(),
                                leadingIcon = Icons.Filled.Download,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("workload_export_csv_button")
                            )
                        }
                    }
                }
            }
        }
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkloadTeacherCard(
    row: TeacherWorkloadReportRow,
    periodMode: WorkloadReportPeriodMode,
    schoolNamesByDocId: Map<String, String>
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val totalLoad = if (periodMode == WorkloadReportPeriodMode.WEEK) row.totalLoadThisWeek else row.totalLoadThisMonth

    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workload_card_${row.teacherId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = row.teacherName + if (!row.active) " (Inactive)" else "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                if (row.schoolNames.isNotEmpty()) {
                    Text(
                        text = row.schoolNames.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = colors.secondaryContainer
            ) {
                Text(
                    text = "Total: $totalLoad",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSecondaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        WorkloadStatChip("Periods/wk", "${row.scheduledPeriodsPerWeek}/${row.maxWeeklyCapacity}", Modifier.weight(1f))
                        WorkloadStatChip("Free/wk", "${row.freePeriodsPerWeek}", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        WorkloadStatChip("Subs Wk", "${row.substitutionsThisWeek}", Modifier.weight(1f))
                        WorkloadStatChip("Subs Mo", "${row.substitutionsThisMonth}", Modifier.weight(1f))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    WorkloadStatChip("Periods/wk", "${row.scheduledPeriodsPerWeek}/${row.maxWeeklyCapacity}", Modifier.weight(1f))
                    WorkloadStatChip("Free/wk", "${row.freePeriodsPerWeek}", Modifier.weight(1f))
                    WorkloadStatChip("Subs Wk", "${row.substitutionsThisWeek}", Modifier.weight(1f))
                    WorkloadStatChip("Subs Mo", "${row.substitutionsThisMonth}", Modifier.weight(1f))
                }
            }
        }

        if (row.schoolIds.size > 1) {
            val perSchoolSummary = row.schoolIds.joinToString("  |  ") { schId ->
                val sName = schoolNamesByDocId[schId] ?: schId
                val p = row.perSchoolScheduledPeriods[schId] ?: 0
                val sub = if (periodMode == WorkloadReportPeriodMode.WEEK) {
                    row.perSchoolSubsWeek[schId] ?: 0
                } else {
                    row.perSchoolSubsMonth[schId] ?: 0
                }
                "$sName: ${p}p + ${sub} sub"
            }
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = colors.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Multi-school: $perSchoolSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 6.dp)
                )
            }
        }

        if (row.classSubjectBreakdown.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                row.classSubjectBreakdown.forEach { item ->
                    GlassSurface(
                        shape = RoundedCornerShape(radii.sm),
                        intensity = GlassIntensity.Subtle
                    ) {
                        Text(
                            text = "${item.className}-${item.section} ${item.subjectName} (${item.periodsPerWeek})",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkloadStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

// =============================================================================
// 2. TEACHER ATTENDANCE SCREEN (DAILY SHEET + MONTHLY SUMMARY + A4 PDF)
// =============================================================================

@Composable
fun TeacherAttendanceScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    onJumpToSubstitutionsForDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val canEdit = uiState.canEdit(AppModule.TIMETABLE)
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Daily Sheet, 1 = Monthly Summary
    var selectedSchoolDocId by remember(uiState.activeSchoolDocId) {
        mutableStateOf(
            uiState.activeSchoolDocId.ifBlank {
                uiState.activeSchools.firstOrNull()?.let { uiState.schoolDocIdByLongId[it.id] }.orEmpty()
            }
        )
    }
    LaunchedEffect(uiState.activeSchools, uiState.schoolDocIdByLongId) {
        if (selectedSchoolDocId.isBlank()) {
            selectedSchoolDocId = uiState.activeSchoolDocId.ifBlank {
                uiState.activeSchools.firstOrNull()?.let { uiState.schoolDocIdByLongId[it.id] }.orEmpty()
            }
        }
    }

    var selectedDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIsoDate()) }
    val todayCal = remember { Calendar.getInstance() }
    var selectedYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH) + 1) }

    LaunchedEffect(selectedDateIso.take(7)) {
        viewModel.ensureTeacherAttendanceMonthLoaded(selectedDateIso.take(7))
    }
    LaunchedEffect(selectedYear, selectedMonth) {
        val ym = String.format(Locale.US, "%04d-%02d", selectedYear, selectedMonth)
        viewModel.ensureTeacherAttendanceMonthLoaded(ym)
    }

    val monthLabel = remember(selectedYear, selectedMonth) {
        val cal = GregorianCalendar(selectedYear, (selectedMonth - 1).coerceIn(0, 11), 1)
        SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    }

    val dailyRows: List<TeacherDailyAttendanceRow> = remember(
        selectedSchoolDocId,
        selectedDateIso,
        uiState.teachers,
        uiState.timetableCells,
        uiState.teacherAttendanceRecords,
        uiState.teacherLeaves
    ) {
        if (selectedSchoolDocId.isBlank()) emptyList()
        else uiState.buildDailyTeacherAttendance(selectedSchoolDocId, selectedDateIso)
    }

    val monthlyRows: List<TeacherMonthlyAttendanceSummaryRow> = remember(
        selectedSchoolDocId,
        selectedYear,
        selectedMonth,
        uiState.teachers,
        uiState.timetableCells,
        uiState.teacherAttendanceRecords,
        uiState.teacherLeaves,
        uiState.effectivePeriodStructuresBySchool
    ) {
        if (selectedSchoolDocId.isBlank()) emptyList()
        else uiState.buildMonthlyTeacherAttendance(selectedSchoolDocId, selectedYear, selectedMonth)
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Teacher Attendance",
                subtitle = "${uiState.schoolNameByDocId(selectedSchoolDocId)} • ${if (canEdit) "Timetable edit access" else "View only"}",
                onNavigationClick = onBack,
                backTestTag = "teacher_att_back_button",
                applyStatusBarInsets = false
            )

            if (uiState.activeSchools.size > 1) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg, vertical = spacing.xs)
                ) {
                    CompactDropdownSelector(
                        label = "School",
                        selectedValue = uiState.schoolNameByDocId(selectedSchoolDocId),
                        options = uiState.activeSchools.map { it.name },
                        onSelect = { picked ->
                            uiState.activeSchools.firstOrNull { it.name == picked }?.let { s ->
                                uiState.schoolDocIdByLongId[s.id]?.let { selectedSchoolDocId = it }
                            }
                        },
                        testTag = "teacher_att_school_picker"
                    )
                }
            }

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = listOf(
                    "Daily Sheet" to "teacher_att_tab_daily",
                    "Monthly Summary" to "teacher_att_tab_monthly"
                ),
                onSelectTab = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.xs)
            )

            if (selectedTab == 0) {
                val presentCount = dailyRows.count { it.effectiveStatus == TeacherAttendanceStatus.PRESENT }
                val halfDayCount = dailyRows.count { it.effectiveStatus == TeacherAttendanceStatus.HALF_DAY }
                val leaveCount = dailyRows.count { it.effectiveStatus == TeacherAttendanceStatus.ON_LEAVE }
                val absentCount = dailyRows.count { it.effectiveStatus == TeacherAttendanceStatus.ABSENT }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("teacher_att_daily_list"),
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = { selectedDateIso = LeaveSubDateUtils.addDays(selectedDateIso, -1) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("teacher_att_prev_day")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Previous day",
                                        tint = colors.primaryAccent
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val dow = LeaveSubDateUtils.dayOfWeekForDate(selectedDateIso)?.fullLabel.orEmpty()
                                    AdaptiveTitleText(
                                        text = "$dow, $selectedDateIso",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent,
                                        maxLines = 1
                                    )
                                    GlassButton(
                                        text = "Jump to Today",
                                        onClick = { selectedDateIso = LeaveSubDateUtils.todayIsoDate() },
                                        variant = GlassButtonVariant.Text
                                    )
                                }
                                IconButton(
                                    onClick = { selectedDateIso = LeaveSubDateUtils.addDays(selectedDateIso, 1) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("teacher_att_next_day")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Next day",
                                        tint = colors.primaryAccent
                                    )
                                }
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                            AttendanceBadgeChip("Present: $presentCount", colors.positiveAmountContainer, colors.onSuccessContainer, Modifier.weight(1f))
                                            AttendanceBadgeChip("Half: $halfDayCount", colors.warningMoneyDueContainer, colors.onWarningContainer, Modifier.weight(1f))
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                            AttendanceBadgeChip("Leave: $leaveCount", colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f))
                                            AttendanceBadgeChip("Absent: $absentCount", colors.negativeAmountContainer, colors.onDangerContainer, Modifier.weight(1f))
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        AttendanceBadgeChip("Present: $presentCount", colors.positiveAmountContainer, colors.onSuccessContainer, Modifier.weight(1f))
                                        AttendanceBadgeChip("Half: $halfDayCount", colors.warningMoneyDueContainer, colors.onWarningContainer, Modifier.weight(1f))
                                        AttendanceBadgeChip("Leave: $leaveCount", colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f))
                                        AttendanceBadgeChip("Absent: $absentCount", colors.negativeAmountContainer, colors.onDangerContainer, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    if (dailyRows.isEmpty()) {
                        item {
                            EmptyState(
                                icon = AppIcons.Teacher,
                                title = "No Active Teachers",
                                message = "No active teachers assigned to this school yet."
                            )
                        }
                    } else {
                        items(dailyRows, key = { it.teacher.id }) { row ->
                            DailyTeacherAttendanceCard(
                                row = row,
                                canEdit = canEdit,
                                onSelectStatus = { newStatus ->
                                    viewModel.saveTeacherAttendance(
                                        schoolDocId = selectedSchoolDocId,
                                        dateIso = selectedDateIso,
                                        teacher = row.teacher,
                                        status = newStatus,
                                        linkedLeaveId = row.approvedLeave?.id.orEmpty()
                                    )
                                },
                                onCreateLeaveAndOpenSubs = {
                                    viewModel.markTeacherAbsentAndCreateLeave(
                                        schoolDocId = selectedSchoolDocId,
                                        dateIso = selectedDateIso,
                                        teacher = row.teacher,
                                        onReadyForSubstitutions = { date ->
                                            onJumpToSubstitutionsForDate(date)
                                        }
                                    )
                                },
                                onOpenExistingSubs = {
                                    onJumpToSubstitutionsForDate(selectedDateIso)
                                }
                            )
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("teacher_att_monthly_list"),
                        contentPadding = PaddingValues(
                            start = spacing.lg,
                            end = spacing.lg,
                            top = spacing.md,
                            bottom = spacing.lg
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        item {
                            GlassCard(intensity = GlassIntensity.Regular) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (selectedMonth == 1) {
                                                selectedMonth = 12
                                                selectedYear -= 1
                                            } else {
                                                selectedMonth -= 1
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("teacher_att_prev_month")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = "Previous month",
                                            tint = colors.primaryAccent
                                        )
                                    }
                                    Text(
                                        text = monthLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent
                                    )
                                    IconButton(
                                        onClick = {
                                            if (selectedMonth == 12) {
                                                selectedMonth = 1
                                                selectedYear += 1
                                            } else {
                                                selectedMonth += 1
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("teacher_att_next_month")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Next month",
                                            tint = colors.primaryAccent
                                        )
                                    }
                                }
                            }
                        }

                        if (monthlyRows.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = AppIcons.Teacher,
                                    title = "No Monthly Summary",
                                    message = "No active teachers found for $monthLabel."
                                )
                            }
                        } else {
                            items(monthlyRows, key = { it.teacherId }) { row ->
                                GlassCard(intensity = GlassIntensity.Regular) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        AdaptiveTitleText(
                                            text = row.teacherName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val pctText = String.format(Locale.US, "%.1f%%", row.attendancePercent)
                                        GlassSurface(
                                            shape = RoundedCornerShape(AppTheme.radii.sm),
                                            intensity = GlassIntensity.Subtle,
                                            tintOverride = colors.secondaryContainer
                                        ) {
                                            Text(
                                                text = pctText,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                        if (tight) {
                                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                    WorkloadStatChip("Present", "${row.presentDays}", Modifier.weight(1f))
                                                    WorkloadStatChip("Half-Day", "${row.halfDays}", Modifier.weight(1f))
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                    WorkloadStatChip("Leave", "${row.onLeaveDays}", Modifier.weight(1f))
                                                    WorkloadStatChip("Absent", "${row.absentDays}", Modifier.weight(1f))
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                            ) {
                                                WorkloadStatChip("Present", "${row.presentDays}", Modifier.weight(1f))
                                                WorkloadStatChip("Half-Day", "${row.halfDays}", Modifier.weight(1f))
                                                WorkloadStatChip("Leave", "${row.onLeaveDays}", Modifier.weight(1f))
                                                WorkloadStatChip("Absent", "${row.absentDays}", Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StickyGlassActionBar(applyNavigationBarInsets = false) {
                        GlassButton(
                            text = "Export Monthly Attendance A4 PDF",
                            onClick = {
                                viewModel.generateMonthlyTeacherAttendancePdf(
                                    schoolDocId = selectedSchoolDocId,
                                    year = selectedYear,
                                    month1Based = selectedMonth,
                                    monthLabel = monthLabel
                                )
                            },
                            enabled = monthlyRows.isNotEmpty(),
                            leadingIcon = Icons.Filled.PictureAsPdf,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_att_export_pdf_button")
                        )
                    }
                }
            }
        }
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DailyTeacherAttendanceCard(
    row: TeacherDailyAttendanceRow,
    canEdit: Boolean,
    onSelectStatus: (TeacherAttendanceStatus) -> Unit,
    onCreateLeaveAndOpenSubs: () -> Unit,
    onOpenExistingSubs: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val statuses = listOf(
        TeacherAttendanceStatus.PRESENT,
        TeacherAttendanceStatus.HALF_DAY,
        TeacherAttendanceStatus.ON_LEAVE,
        TeacherAttendanceStatus.ABSENT
    )
    GlassCard(
        intensity = GlassIntensity.Regular,
        borderOverride = if (row.effectiveStatus == TeacherAttendanceStatus.ABSENT) {
            BorderStroke(1.5.dp, colors.negativeAmount.copy(alpha = 0.6f))
        } else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("att_row_${row.teacher.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.teacher.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (row.isAutoFromApprovedLeave && row.approvedLeave != null) {
                    Text(
                        text = "Auto from approved leave (${row.approvedLeave.reasonType.label})",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = when (row.effectiveStatus) {
                    TeacherAttendanceStatus.PRESENT -> colors.positiveAmountContainer
                    TeacherAttendanceStatus.HALF_DAY -> colors.warningMoneyDueContainer
                    TeacherAttendanceStatus.ON_LEAVE -> colors.secondaryContainer
                    TeacherAttendanceStatus.ABSENT -> colors.negativeAmountContainer
                    TeacherAttendanceStatus.UNMARKED -> colors.solidSubtleSurface
                }
            ) {
                Text(
                    text = row.effectiveStatus.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when (row.effectiveStatus) {
                        TeacherAttendanceStatus.PRESENT -> colors.onSuccessContainer
                        TeacherAttendanceStatus.HALF_DAY -> colors.onWarningContainer
                        TeacherAttendanceStatus.ON_LEAVE -> colors.onSecondaryContainer
                        TeacherAttendanceStatus.ABSENT -> colors.onDangerContainer
                        TeacherAttendanceStatus.UNMARKED -> colors.textSecondary
                    },
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            statuses.forEach { st ->
                val selected = row.effectiveStatus == st
                GlassChip(
                    label = st.shortCode,
                    selected = selected,
                    isWarning = st == TeacherAttendanceStatus.ABSENT && selected,
                    onClick = { if (canEdit) onSelectStatus(st) },
                    modifier = Modifier.testTag("att_btn_${row.teacher.id}_${st.wireValue}")
                )
            }
        }

        if (row.effectiveStatus == TeacherAttendanceStatus.ABSENT && canEdit) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
            if (row.approvedLeave == null) {
                GlassButton(
                    text = "Create Approved Leave & Open Subs",
                    onClick = onCreateLeaveAndOpenSubs,
                    leadingIcon = Icons.Filled.EventBusy,
                    variant = GlassButtonVariant.Primary,
                    isDestructive = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_create_leave_subs_${row.teacher.id}")
                )
            } else {
                GlassButton(
                    text = "Open Substitutions for ${row.date}",
                    onClick = onOpenExistingSubs,
                    leadingIcon = Icons.Filled.SwapHoriz,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_open_subs_${row.teacher.id}")
                )
            }
        }
    }
}

@Composable
private fun AttendanceBadgeChip(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        shape = RoundedCornerShape(AppTheme.radii.sm),
        intensity = GlassIntensity.Subtle,
        tintOverride = container,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}
