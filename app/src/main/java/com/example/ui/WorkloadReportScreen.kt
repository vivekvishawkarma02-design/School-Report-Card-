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
import com.example.ui.design.formatIstMonthYear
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
import java.util.Calendar
import java.util.Locale
import com.example.domain.i18n.suiteUiFmt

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
                subtitle = suiteUiFmt(isHindi, "सत्र {0} • {1} शिक्षक • पीरियड, खाली व प्रतिस्थापन", "Session {0} • {1} teacher(s) • Periods, Free & Subs", uiState.filter.session, rows.size),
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
                                            label = p10Label(isHindi, "स्कूल दायरा", "School Scope"),
                                            selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: p10Label(isHindi, "सभी स्कूल", "All Schools"),
                                            options = schoolOptions.map { it.second },
                                            onSelect = { picked ->
                                                selectedSchoolDocId = schoolOptions.firstOrNull { it.second == picked }?.first.orEmpty()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "workload_school_filter"
                                        )
                                    }
                                    CompactDropdownSelector(
                                        label = p10Label(isHindi, "शिक्षक", "Teacher"),
                                        selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: p10Label(isHindi, "सभी शिक्षक", "All Teachers"),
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
                                                label = p10Label(isHindi, "स्कूल दायरा", "School Scope"),
                                                selectedValue = schoolOptions.firstOrNull { it.first == selectedSchoolDocId }?.second ?: p10Label(isHindi, "सभी स्कूल", "All Schools"),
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
                                            label = p10Label(isHindi, "शिक्षक", "Teacher"),
                                            selectedValue = teacherOptions.firstOrNull { it.first == selectedTeacherId }?.second ?: p10Label(isHindi, "सभी शिक्षक", "All Teachers"),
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
                                    contentDescription = p10Label(isHindi, "पिछली अवधि", "Previous period"),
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
                                    contentDescription = p10Label(isHindi, "अगली अवधि", "Next period"),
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
                label = suiteUiFmt(isHindi, "कुल: {0}", "Total: {0}", totalLoad),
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
                    text = suiteUiFmt(isHindi, "बहु-विद्यालय: {0}", "Multi-school: {0}", perSchoolSummary),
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
internal fun WorkloadStatChip(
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

