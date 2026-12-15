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
import com.example.ui.design.DesignTokens
import com.example.ui.design.DestructiveButton
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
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
    val isHindi = uiState.phase10HindiLabels
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    var selectedSchoolDocId by remember { mutableStateOf("") } // "" = All Schools
    var selectedTeacherId by remember { mutableStateOf("") } // "" = All Teachers
    var periodMode by remember { mutableStateOf(WorkloadReportPeriodMode.WEEK) }
    var referenceDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIsoDate()) }

    val schoolOptions = remember(uiState.activeSchools, uiState.schoolDocIdByLongId, isHindi) {
        listOf("" to p10Label(isHindi, "सभी विद्यालय", "All Schools")) + uiState.activeSchools.mapNotNull { sch ->
            uiState.schoolDocIdByLongId[sch.id]?.let { it to sch.name }
        }
    }
    val allTeachers = remember(uiState.teachers, uiState.timetableCells) {
        uiState.availableTimetableTeachers()
    }
    val teacherOptions = remember(allTeachers, isHindi) {
        listOf("" to p10Label(isHindi, "सभी शिक्षक", "All Teachers")) + allTeachers.map { it.id to it.name }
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
                title = p10Label(isHindi, "शिक्षक कार्यभार रिपोर्ट", "Teacher Workload Report"),
                subtitle = p10Label(
                    isHindi,
                    "सत्र ${uiState.filter.session} • ${rows.size} शिक्षक • पीरियड, खाली व प्रतिस्थापन",
                    "Session ${uiState.filter.session} • ${rows.size} teacher(s) • Periods, Free & Subs"
                ),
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
                    start = DesignTokens.Spacing.screenHorizontal,
                    end = DesignTokens.Spacing.screenHorizontal,
                    top = DesignTokens.Spacing.md,
                    bottom = DesignTokens.Spacing.lg
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                item {
                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "फ़िल्टर और अवधि", "Filters & Period"),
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
                        DesignEmptyState(
                            icon = AppIcons.Timetable,
                            title = p10Label(isHindi, "कोई शिक्षक नहीं मिला", "No Matching Teachers"),
                            message = p10Label(
                                isHindi,
                                "चयनित फ़िल्टर से कोई शिक्षक मेल नहीं खाता। कार्यभार देखने के लिए शिक्षक या टाइमटेबल पीरियड जोड़ें।",
                                "No teachers match the selected filters yet. Add teachers or timetable periods to view workload."
                            ),
                            isHindi = isHindi
                        )
                    }
                } else {
                    items(rows, key = { it.teacherId }) { row ->
                        WorkloadTeacherCard(
                            row = row,
                            periodMode = periodMode,
                            schoolNamesByDocId = uiState.schoolNamesByDocId,
                            isHindi = isHindi
                        )
                    }
                }
            }

            StickyGlassActionBar(applyNavigationBarInsets = false) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap)) {
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF एक्सपोर्ट करें", "Export A4 PDF"),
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
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("workload_export_pdf_button")
                            )
                            SecondaryButton(
                                text = p10Label(isHindi, "CSV एक्सपोर्ट करें", "Export CSV"),
                                onClick = { exportCsvLauncher.launch("Workload_Report_${referenceDateIso}.csv") },
                                enabled = rows.isNotEmpty(),
                                leadingIcon = Icons.Filled.Download,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("workload_export_csv_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap)
                        ) {
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF एक्सपोर्ट", "Export A4 PDF"),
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
                                isHindi = isHindi,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("workload_export_pdf_button")
                            )
                            SecondaryButton(
                                text = p10Label(isHindi, "CSV एक्सपोर्ट", "Export CSV"),
                                onClick = { exportCsvLauncher.launch("Workload_Report_${referenceDateIso}.csv") },
                                enabled = rows.isNotEmpty(),
                                leadingIcon = Icons.Filled.Download,
                                isHindi = isHindi,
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
    schoolNamesByDocId: Map<String, String>,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val totalLoad = if (periodMode == WorkloadReportPeriodMode.WEEK) row.totalLoadThisWeek else row.totalLoadThisMonth
    val infoPalette = semanticColorsFor(StatusTone.INFO)

    InfoCard(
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
                    text = row.teacherName + if (!row.active) p10Label(isHindi, " (निष्क्रिय)", " (Inactive)") else "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                if (row.schoolNames.isNotEmpty()) {
                    Text(
                        text = row.schoolNames.joinToString(" • "),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StatusChip(
                label = p10Label(isHindi, "कुल: $totalLoad", "Total: $totalLoad"),
                tone = StatusTone.INFO,
                isHindi = isHindi
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        WorkloadStatChip(p10Label(isHindi, "पीरियड/सप्ताह", "Periods/wk"), "${row.scheduledPeriodsPerWeek}/${row.maxWeeklyCapacity}", Modifier.weight(1f))
                        WorkloadStatChip(p10Label(isHindi, "खाली/सप्ताह", "Free/wk"), "${row.freePeriodsPerWeek}", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        WorkloadStatChip(p10Label(isHindi, "प्रति. सप्ताह", "Subs Wk"), "${row.substitutionsThisWeek}", Modifier.weight(1f))
                        WorkloadStatChip(p10Label(isHindi, "प्रति. माह", "Subs Mo"), "${row.substitutionsThisMonth}", Modifier.weight(1f))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    WorkloadStatChip(p10Label(isHindi, "पीरियड/सप्ताह", "Periods/wk"), "${row.scheduledPeriodsPerWeek}/${row.maxWeeklyCapacity}", Modifier.weight(1f))
                    WorkloadStatChip(p10Label(isHindi, "खाली/सप्ताह", "Free/wk"), "${row.freePeriodsPerWeek}", Modifier.weight(1f))
                    WorkloadStatChip(p10Label(isHindi, "प्रति. सप्ताह", "Subs Wk"), "${row.substitutionsThisWeek}", Modifier.weight(1f))
                    WorkloadStatChip(p10Label(isHindi, "प्रति. माह", "Subs Mo"), "${row.substitutionsThisMonth}", Modifier.weight(1f))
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
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = infoPalette.container,
                border = BorderStroke(1.dp, infoPalette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = p10Label(isHindi, "बहु-विद्यालय: $perSchoolSummary", "Multi-school: $perSchoolSummary"),
                    style = MaterialTheme.typography.labelSmall,
                    color = infoPalette.content,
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
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.button),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.button),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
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
    val isHindi = uiState.phase10HindiLabels
    val canEdit = uiState.canEdit(AppModule.TIMETABLE)
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val dailyBottomPadding = rememberScrollBottomPadding()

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
                title = p10Label(isHindi, "शिक्षक उपस्थिति", "Teacher Attendance"),
                subtitle = "${uiState.schoolNameByDocId(selectedSchoolDocId)} • ${
                    if (canEdit) p10Label(isHindi, "संपादन अनुमति", "Timetable edit access")
                    else p10Label(isHindi, "केवल देखने की अनुमति", "View only")
                }",
                onNavigationClick = onBack,
                backTestTag = "teacher_att_back_button",
                applyStatusBarInsets = false
            )

            if (uiState.activeSchools.size > 1) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.screenHorizontal, vertical = spacing.xs)
                ) {
                    CompactDropdownSelector(
                        label = p10Label(isHindi, "विद्यालय", "School"),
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
                    p10Label(isHindi, "दैनिक शीट", "Daily Sheet") to "teacher_att_tab_daily",
                    p10Label(isHindi, "मासिक सारांश", "Monthly Summary") to "teacher_att_tab_monthly"
                ),
                onSelectTab = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.screenHorizontal, vertical = spacing.xs)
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
                        start = DesignTokens.Spacing.screenHorizontal,
                        end = DesignTokens.Spacing.screenHorizontal,
                        top = DesignTokens.Spacing.md,
                        bottom = dailyBottomPadding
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
                                IconButton(
                                    onClick = { selectedDateIso = LeaveSubDateUtils.addDays(selectedDateIso, -1) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("teacher_att_prev_day")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = p10Label(isHindi, "पिछला दिन", "Previous day"),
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
                                    TextActionButton(
                                        text = p10Label(isHindi, "आज पर जाएँ", "Jump to Today"),
                                        onClick = { selectedDateIso = LeaveSubDateUtils.todayIsoDate() },
                                        isHindi = isHindi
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
                                        contentDescription = p10Label(isHindi, "अगला दिन", "Next day"),
                                        tint = colors.primaryAccent
                                    )
                                }
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                val successPalette = semanticColorsFor(StatusTone.SUCCESS)
                                val warningPalette = semanticColorsFor(StatusTone.WARNING)
                                val infoPalette = semanticColorsFor(StatusTone.INFO)
                                val errorPalette = semanticColorsFor(StatusTone.ERROR)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                            AttendanceBadgeChip(p10Label(isHindi, "उपस्थित: $presentCount", "Present: $presentCount"), successPalette.container, successPalette.content, Modifier.weight(1f))
                                            AttendanceBadgeChip(p10Label(isHindi, "आधा दिन: $halfDayCount", "Half: $halfDayCount"), warningPalette.container, warningPalette.content, Modifier.weight(1f))
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                            AttendanceBadgeChip(p10Label(isHindi, "अवकाश: $leaveCount", "Leave: $leaveCount"), infoPalette.container, infoPalette.content, Modifier.weight(1f))
                                            AttendanceBadgeChip(p10Label(isHindi, "अनुपस्थित: $absentCount", "Absent: $absentCount"), errorPalette.container, errorPalette.content, Modifier.weight(1f))
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        AttendanceBadgeChip(p10Label(isHindi, "उपस्थित: $presentCount", "Present: $presentCount"), successPalette.container, successPalette.content, Modifier.weight(1f))
                                        AttendanceBadgeChip(p10Label(isHindi, "आधा: $halfDayCount", "Half: $halfDayCount"), warningPalette.container, warningPalette.content, Modifier.weight(1f))
                                        AttendanceBadgeChip(p10Label(isHindi, "अवकाश: $leaveCount", "Leave: $leaveCount"), infoPalette.container, infoPalette.content, Modifier.weight(1f))
                                        AttendanceBadgeChip(p10Label(isHindi, "अनुपस्थित: $absentCount", "Absent: $absentCount"), errorPalette.container, errorPalette.content, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    if (dailyRows.isEmpty()) {
                        item {
                            DesignEmptyState(
                                icon = AppIcons.Teacher,
                                title = p10Label(isHindi, "कोई सक्रिय शिक्षक नहीं", "No Active Teachers"),
                                message = p10Label(isHindi, "इस विद्यालय में अभी तक कोई सक्रिय शिक्षक असाइन नहीं है।", "No active teachers assigned to this school yet."),
                                isHindi = isHindi
                            )
                        }
                    } else {
                        items(dailyRows, key = { it.teacher.id }) { row ->
                            DailyTeacherAttendanceCard(
                                row = row,
                                canEdit = canEdit,
                                isHindi = isHindi,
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
                            start = DesignTokens.Spacing.screenHorizontal,
                            end = DesignTokens.Spacing.screenHorizontal,
                            top = DesignTokens.Spacing.md,
                            bottom = DesignTokens.Spacing.lg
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
                                            contentDescription = p10Label(isHindi, "पिछला माह", "Previous month"),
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
                                            contentDescription = p10Label(isHindi, "अगला माह", "Next month"),
                                            tint = colors.primaryAccent
                                        )
                                    }
                                }
                            }
                        }

                        if (monthlyRows.isEmpty()) {
                            item {
                                DesignEmptyState(
                                    icon = AppIcons.Teacher,
                                    title = p10Label(isHindi, "कोई मासिक सारांश नहीं", "No Monthly Summary"),
                                    message = p10Label(isHindi, "$monthLabel के लिए कोई सक्रिय शिक्षक नहीं मिला।", "No active teachers found for $monthLabel."),
                                    isHindi = isHindi
                                )
                            }
                        } else {
                            items(monthlyRows, key = { it.teacherId }) { row ->
                                InfoCard {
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
                                        val pctTone = when {
                                            row.attendancePercent >= 75.0 -> StatusTone.SUCCESS
                                            row.attendancePercent >= 50.0 -> StatusTone.WARNING
                                            else -> StatusTone.ERROR
                                        }
                                        StatusChip(
                                            label = pctText,
                                            tone = pctTone,
                                            isHindi = isHindi
                                        )
                                    }
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                        if (tight) {
                                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                    WorkloadStatChip(p10Label(isHindi, "उपस्थित", "Present"), "${row.presentDays}", Modifier.weight(1f))
                                                    WorkloadStatChip(p10Label(isHindi, "आधा दिन", "Half-Day"), "${row.halfDays}", Modifier.weight(1f))
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                    WorkloadStatChip(p10Label(isHindi, "अवकाश", "Leave"), "${row.onLeaveDays}", Modifier.weight(1f))
                                                    WorkloadStatChip(p10Label(isHindi, "अनुपस्थित", "Absent"), "${row.absentDays}", Modifier.weight(1f))
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                            ) {
                                                WorkloadStatChip(p10Label(isHindi, "उपस्थित", "Present"), "${row.presentDays}", Modifier.weight(1f))
                                                WorkloadStatChip(p10Label(isHindi, "आधा दिन", "Half-Day"), "${row.halfDays}", Modifier.weight(1f))
                                                WorkloadStatChip(p10Label(isHindi, "अवकाश", "Leave"), "${row.onLeaveDays}", Modifier.weight(1f))
                                                WorkloadStatChip(p10Label(isHindi, "अनुपस्थित", "Absent"), "${row.absentDays}", Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StickyGlassActionBar(applyNavigationBarInsets = false) {
                        PrimaryButton(
                            text = p10Label(isHindi, "मासिक उपस्थिति A4 PDF एक्सपोर्ट", "Export Monthly Attendance A4 PDF"),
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
                            isHindi = isHindi,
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
    onOpenExistingSubs: () -> Unit,
    isHindi: Boolean = false
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val statuses = listOf(
        TeacherAttendanceStatus.PRESENT,
        TeacherAttendanceStatus.HALF_DAY,
        TeacherAttendanceStatus.ON_LEAVE,
        TeacherAttendanceStatus.ABSENT
    )
    val statusTone = when (row.effectiveStatus) {
        TeacherAttendanceStatus.PRESENT -> StatusTone.SUCCESS
        TeacherAttendanceStatus.HALF_DAY -> StatusTone.WARNING
        TeacherAttendanceStatus.ON_LEAVE -> StatusTone.INFO
        TeacherAttendanceStatus.ABSENT -> StatusTone.ERROR
        TeacherAttendanceStatus.UNMARKED -> StatusTone.NEUTRAL
    }

    InfoCard(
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
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        isHindi = isHindi
                    ),
                    color = colors.textPrimary
                )
                if (row.isAutoFromApprovedLeave && row.approvedLeave != null) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "स्वीकृत अवकाश से स्वतः (${row.approvedLeave.reasonType.label})",
                            "Auto from approved leave (${row.approvedLeave.reasonType.label})"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            StatusChip(
                label = row.effectiveStatus.label,
                tone = statusTone,
                isHindi = isHindi
            )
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
                DestructiveButton(
                    text = p10Label(isHindi, "अवकाश बनाएँ व प्रतिस्थापन खोलें", "Create Approved Leave & Open Subs"),
                    onClick = onCreateLeaveAndOpenSubs,
                    leadingIcon = Icons.Filled.EventBusy,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_create_leave_subs_${row.teacher.id}")
                )
            } else {
                SecondaryButton(
                    text = p10Label(isHindi, "${row.date} के प्रतिस्थापन खोलें", "Open Substitutions for ${row.date}"),
                    onClick = onOpenExistingSubs,
                    leadingIcon = Icons.Filled.SwapHoriz,
                    isHindi = isHindi,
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
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.button),
        color = container,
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
