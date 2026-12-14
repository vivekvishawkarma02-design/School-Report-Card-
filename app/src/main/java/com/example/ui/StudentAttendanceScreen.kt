package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LeaveSubDateUtils
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.designsystem.GlassScrollableTabStrip

private enum class StudentAttendanceTab(
    val labelEn: String,
    val labelHi: String,
    val tag: String
) {
    DAILY("Daily", "दैनिक", "satt_tab_daily"),
    CALENDAR("Calendar", "कैलेंडर", "satt_tab_calendar"),
    TERM_SUMMARY("Term Summary", "सत्र सारांश", "satt_tab_term_summary"),
    REPORTS("Reports & PDF", "रिपोर्ट व PDF", "satt_tab_reports")
}

@Composable
fun StudentAttendanceScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    initialSchoolDocId: String? = null,
    initialClassName: String? = null,
    initialSection: String? = null,
    initialDateIso: String? = null,
    initialTabIndex: Int? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onOpenStudentProfile: (com.example.data.StudentEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val isHindi = uiState.phase10HindiLabels

    val defaultCtSection = remember(uiState.effectiveOwnTeacherScope) {
        uiState.effectiveOwnTeacherScope?.classTeacherSections?.firstOrNull()?.split("|")
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var selectedSchoolDocId by remember {
        mutableStateOf(
            initialSchoolDocId?.takeIf { it.isNotBlank() }
                ?: defaultCtSection?.getOrNull(0)?.takeIf { !uiState.canViewSectionAttendance(uiState.activeSchoolDocId, uiState.effectiveClassName, uiState.filter.section) }
                ?: uiState.activeSchoolDocId
        )
    }
    var selectedClassName by remember {
        mutableStateOf(
            initialClassName?.takeIf { it.isNotBlank() }
                ?: defaultCtSection?.getOrNull(1)?.takeIf { !uiState.canViewSectionAttendance(selectedSchoolDocId, uiState.effectiveClassName, uiState.filter.section) }
                ?: uiState.effectiveClassName
        )
    }
    var selectedSection by remember {
        mutableStateOf(
            initialSection?.takeIf { it.isNotBlank() }
                ?: defaultCtSection?.getOrNull(2)?.takeIf { !uiState.canViewSectionAttendance(selectedSchoolDocId, selectedClassName, uiState.filter.section) }
                ?: uiState.filter.section
        )
    }
    var selectedDateIso by remember {
        mutableStateOf(initialDateIso?.takeIf { LeaveSubDateUtils.isValidIsoDate(it) } ?: LeaveSubDateUtils.todayIso())
    }

    LaunchedEffect(initialSchoolDocId, initialClassName, initialSection, initialDateIso, initialTabIndex) {
        var consumed = false
        if (!initialSchoolDocId.isNullOrBlank()) {
            selectedSchoolDocId = initialSchoolDocId
            consumed = true
        }
        if (!initialClassName.isNullOrBlank()) {
            selectedClassName = initialClassName
            consumed = true
        }
        if (!initialSection.isNullOrBlank()) {
            selectedSection = initialSection
            consumed = true
        }
        if (!initialDateIso.isNullOrBlank() && LeaveSubDateUtils.isValidIsoDate(initialDateIso)) {
            selectedDateIso = initialDateIso
            consumed = true
        }
        if (initialTabIndex != null && initialTabIndex in StudentAttendanceTab.entries.indices) {
            selectedTabIndex = initialTabIndex
            consumed = true
        }
        if (consumed) onInitialJumpConsumed()
    }

    // Keep school valid if state initializes after screen opens
    LaunchedEffect(uiState.activeSchoolDocId) {
        if (selectedSchoolDocId.isBlank() && uiState.activeSchoolDocId.isNotBlank()) {
            selectedSchoolDocId = uiState.activeSchoolDocId
        }
    }

    val schName = uiState.schoolRecordsByDocId[selectedSchoolDocId]?.name ?: uiState.activeSchool.name

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = p10Label(isHindi, "छात्र उपस्थिति", "Student Attendance"),
                subtitle = "$schName • ${p10Label(isHindi, "सत्र", "Session")} ${uiState.filter.session}",
                onBack = onBack,
                backTestTag = "student_attendance_back_button",
                planStatus = if (uiState.isInitialized) uiState.orgPlanStatus else null,
                isPlanLoaded = uiState.isInitialized,
                isHindi = isHindi
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = isHindi,
                modifier = Modifier.padding(
                    horizontal = DesignTokens.Spacing.lg,
                    vertical = DesignTokens.Spacing.xs
                )
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTabIndex,
                tabs = StudentAttendanceTab.entries.map {
                    p10Label(isHindi, it.labelHi, it.labelEn) to it.tag
                },
                onSelectTab = { selectedTabIndex = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs)
            )

            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (StudentAttendanceTab.entries[selectedTabIndex]) {
                    StudentAttendanceTab.DAILY -> DailyAttendanceTab(
                        uiState = uiState,
                        viewModel = viewModel,
                        selectedSchoolDocId = selectedSchoolDocId,
                        onSelectSchoolDocId = { selectedSchoolDocId = it },
                        selectedClassName = selectedClassName,
                        onSelectClassName = { selectedClassName = it },
                        selectedSection = selectedSection,
                        onSelectSection = { selectedSection = it },
                        selectedDateIso = selectedDateIso,
                        onSelectDateIso = { selectedDateIso = it },
                        onOpenStudentProfile = onOpenStudentProfile
                    )

                    StudentAttendanceTab.CALENDAR -> SchoolCalendarTab(
                        uiState = uiState,
                        viewModel = viewModel,
                        selectedSchoolDocId = selectedSchoolDocId,
                        onSelectSchoolDocId = { selectedSchoolDocId = it },
                        onOpenDailyForDate = { dateIso ->
                            selectedDateIso = dateIso
                            selectedTabIndex = 0
                        }
                    )

                    StudentAttendanceTab.TERM_SUMMARY -> TermAttendanceSummaryTab(
                        uiState = uiState,
                        viewModel = viewModel,
                        selectedSchoolDocId = selectedSchoolDocId,
                        selectedClassName = selectedClassName,
                        selectedSection = selectedSection
                    )

                    StudentAttendanceTab.REPORTS -> AttendanceReportsTab(
                        uiState = uiState,
                        viewModel = viewModel,
                        selectedSchoolDocId = selectedSchoolDocId,
                        selectedClassName = selectedClassName,
                        selectedSection = selectedSection,
                        selectedDateIso = selectedDateIso
                    )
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
