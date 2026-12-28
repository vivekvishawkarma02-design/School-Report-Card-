package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.AcademicDepthFlags
import com.example.domain.AcademicAttendanceDepthEngine
import com.example.domain.SchoolCalendarEngine
import com.example.domain.StudentLifecycle
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassChip
import java.util.Locale

private val REPORT_MONTH_LABELS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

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
    val isHindi = uiState.phase10HindiLabels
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

    val schoolRecord = uiState.schoolRecordsByDocId[selectedSchoolDocId]
    val schLongId = schoolRecord?.stableId ?: uiState.activeSchool.id
    val sectionStudentCount = remember(uiState.allStudents, schLongId, uiState.filter.session, selectedClassName, normSec) {
        uiState.allStudents.count {
            it.schoolId == schLongId &&
                it.session == uiState.filter.session &&
                !StudentLifecycle.isArchived(it) &&
                it.className.equals(selectedClassName, ignoreCase = true) &&
                it.section.equals(normSec, ignoreCase = true)
        }
    }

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

    val depthFlags by AcademicDepthFlags.state.collectAsStateWithLifecycle()
    val consecutiveAlerts = remember(
        depthFlags.attendanceAbsenteeAlertsEnabled,
        uiState.studentAttendanceSheets,
        cal,
        selectedSchoolDocId,
        uiState.filter.session,
        uiState.allStudents,
        uiState.studentDocIdByLongId
    ) {
        if (!depthFlags.attendanceAbsenteeAlertsEnabled) {
            emptyList()
        } else {
            AcademicAttendanceDepthEngine.detectConsecutiveAbsenteeStreaks(
                sheets = uiState.studentAttendanceSheets,
                calendar = cal,
                schoolId = selectedSchoolDocId,
                session = uiState.filter.session,
                students = uiState.allStudents,
                studentDocIdResolver = { st -> uiState.studentDocIdFor(st.id) },
                minStreakDays = 3
            )
        }
    }

    val animSectionCount = rememberAnimatedCountUp(sectionStudentCount, key = "rep_sec_$sectionStudentCount")
    val animLowCount = rememberAnimatedCountUp(lowRows.size, key = "rep_low_${lowRows.size}")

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

    val bottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.lg,
            end = DesignTokens.Spacing.lg,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        // Summary KPI Strip
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                        StatCard(
                            value = animSectionCount.toString(),
                            label = p10Label(isHindi, "अनुभाग छात्र", "Section Students"),
                            trendText = "${p10Label(isHindi, "कक्षा", "Class")} $selectedClassName-$normSec",
                            trendTone = StatusTone.INFO,
                            icon = Icons.Filled.Groups,
                            isHindi = isHindi,
                            modifier = Modifier.fillMaxWidth()
                        )
                        StatCard(
                            value = animLowCount.toString(),
                            label = p10Label(isHindi, "< $lowThreshold% उपस्थिति", "Below $lowThreshold%"),
                            trendText = if (lowRows.isEmpty()) p10Label(isHindi, "सब ठीक", "On track") else p10Label(isHindi, "ध्यान दें", "Review"),
                            trendTone = if (lowRows.isEmpty()) StatusTone.SUCCESS else StatusTone.ERROR,
                            icon = Icons.Filled.WarningAmber,
                            isHindi = isHindi,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        StatCard(
                            value = animSectionCount.toString(),
                            label = p10Label(isHindi, "अनुभाग छात्र", "Section Students"),
                            trendText = "${p10Label(isHindi, "कक्षा", "Class")} $selectedClassName-$normSec",
                            trendTone = StatusTone.INFO,
                            icon = Icons.Filled.Groups,
                            isHindi = isHindi,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            value = animLowCount.toString(),
                            label = p10Label(isHindi, "< $lowThreshold% उपस्थिति", "Below $lowThreshold%"),
                            trendText = if (lowRows.isEmpty()) p10Label(isHindi, "सब ठीक", "On track") else p10Label(isHindi, "ध्यान दें", "Review"),
                            trendTone = if (lowRows.isEmpty()) StatusTone.SUCCESS else StatusTone.ERROR,
                            icon = Icons.Filled.WarningAmber,
                            isHindi = isHindi,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 1. Daily Attendance Sheet PDF
        item {
            InfoCard {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "1. दैनिक उपस्थिति पत्रक (A4 पोर्ट्रेट PDF)", "1. Daily Attendance Sheet (A4 Portrait PDF)"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${p10Label(isHindi, "अनुभाग", "Section")}: ${p10Label(isHindi, "कक्षा", "Class")} $selectedClassName-$normSec • ${p10Label(isHindi, "तिथि", "Date")}: ${formatIstDateDdMmmYyyy(selectedDateIso)}",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryButton(
                    text = p10Label(isHindi, "दैनिक पत्रक PDF देखें व प्रिंट करें", "Preview & Print Daily Sheet PDF"),
                    onClick = {
                        viewModel.generateDailyAttendancePdf(
                            schoolDocId = selectedSchoolDocId,
                            className = selectedClassName,
                            section = normSec,
                            dateIso = selectedDateIso
                        )
                    },
                    leadingIcon = Icons.Filled.PictureAsPdf,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_daily_pdf_button")
                )
            }
        }

        // 2. Monthly Attendance Register PDF
        item {
            InfoCard {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "2. मासिक उपस्थिति रजिस्टर (A4 लैंडस्केप PDF)", "2. Monthly Attendance Register (A4 Landscape PDF)"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "कक्षा $selectedClassName-$normSec • 31 दिन, अवकाश चिह्न, P/A/L/Lt/H कोड, छात्र व दैनिक योग।",
                        "Class $selectedClassName-$normSec • Up to 31 days across, shaded holidays, P/A/L/Lt/H codes, per-student and per-day totals, paginated for 50+ students."
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val (sy, ey) = SchoolCalendarEngine.parseSessionYears(uiState.filter.session)
                val years = listOf(sy, ey).distinct().map { it.toString() }
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "माह", "Month"),
                                selectedValue = REPORT_MONTH_LABELS[(selectedMonth - 1).coerceIn(0, 11)],
                                options = REPORT_MONTH_LABELS,
                                onSelect = { chosen ->
                                    val idx = REPORT_MONTH_LABELS.indexOf(chosen)
                                    if (idx >= 0) selectedMonth = idx + 1
                                },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "report_month_picker"
                            )
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "वर्ष", "Year"),
                                selectedValue = selectedYear.toString(),
                                options = years,
                                onSelect = { chosen -> chosen.toIntOrNull()?.let { selectedYear = it } },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "report_year_picker"
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "माह", "Month"),
                                selectedValue = REPORT_MONTH_LABELS[(selectedMonth - 1).coerceIn(0, 11)],
                                options = REPORT_MONTH_LABELS,
                                onSelect = { chosen ->
                                    val idx = REPORT_MONTH_LABELS.indexOf(chosen)
                                    if (idx >= 0) selectedMonth = idx + 1
                                },
                                modifier = Modifier.weight(1.3f),
                                testTag = "report_month_picker"
                            )
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "वर्ष", "Year"),
                                selectedValue = selectedYear.toString(),
                                options = years,
                                onSelect = { chosen -> chosen.toIntOrNull()?.let { selectedYear = it } },
                                modifier = Modifier.weight(0.7f),
                                testTag = "report_year_picker"
                            )
                        }
                    }
                }
                PrimaryButton(
                    text = p10Label(isHindi, "मासिक रजिस्टर PDF देखें व प्रिंट करें", "Preview & Print Monthly Register PDF"),
                    onClick = {
                        val label = "${REPORT_MONTH_LABELS[(selectedMonth - 1).coerceIn(0, 11)]} $selectedYear"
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
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_monthly_pdf_button")
                )
            }
        }

        // 3. Date Range Selector + Student-wise Summary PDF
        item {
            CollapsibleGlassSection(
                title = p10Label(isHindi, "3. छात्र-वार सारांश (तिथि सीमा)", "3. Student-Wise Summary (Date Range)"),
                leadingIcon = Icons.Filled.PictureAsPdf,
                initiallyExpanded = true
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "सत्र-I", "Term-I"),
                        selected = summaryStart == cal.term1StartDate && summaryEnd == cal.term1EndDate,
                        onClick = { summaryStart = cal.term1StartDate; summaryEnd = cal.term1EndDate }
                    )
                    GlassChip(
                        label = p10Label(isHindi, "सत्र-II", "Term-II"),
                        selected = summaryStart == cal.term2StartDate && summaryEnd == cal.term2EndDate,
                        onClick = { summaryStart = cal.term2StartDate; summaryEnd = cal.term2EndDate }
                    )
                    GlassChip(
                        label = p10Label(isHindi, "पूर्ण सत्र", "Full Session"),
                        selected = summaryStart == cal.term1StartDate && summaryEnd == cal.term2EndDate,
                        onClick = { summaryStart = cal.term1StartDate; summaryEnd = cal.term2EndDate }
                    )
                }
                ResponsiveDatePair(
                    startValue = summaryStart,
                    onStartChange = { summaryStart = it },
                    startLabel = p10Label(isHindi, "से", "From"),
                    startTag = null,
                    endValue = summaryEnd,
                    onEndChange = { summaryEnd = it },
                    endLabel = p10Label(isHindi, "तक", "To"),
                    endTag = null,
                    readOnly = false,
                    isHindi = isHindi
                )
                PrimaryButton(
                    text = p10Label(isHindi, "छात्र सारांश PDF देखें व प्रिंट करें", "Preview & Print Student Summary PDF"),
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
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_summary_pdf_button")
                )
            }
        }

        // 4. Low Attendance List with Horizontal Trend Bars
        item {
            val errorPalette = semanticColorsFor(StatusTone.ERROR)
            val successPalette = semanticColorsFor(StatusTone.SUCCESS)
            InfoCard(
                modifier = Modifier.testTag("report_low_attendance_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = errorPalette.content)
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "4. कम उपस्थिति सूची (< $lowThreshold%)", "4. Low Attendance List (< $lowThreshold%)"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    GlassChip(
                        label = "${p10Label(isHindi, "कक्षा", "Class")} $selectedClassName-$normSec",
                        selected = !lowScopeWholeSchool,
                        onClick = { lowScopeWholeSchool = false },
                        modifier = Modifier.testTag("low_scope_section")
                    )
                    GlassChip(
                        label = p10Label(isHindi, "पूरा विद्यालय", "Whole School"),
                        selected = lowScopeWholeSchool,
                        onClick = { lowScopeWholeSchool = true },
                        modifier = Modifier.testTag("low_scope_school")
                    )
                    Box(modifier = Modifier.width(116.dp)) {
                        FormField(
                            value = lowThresholdText,
                            onValueChange = { lowThresholdText = it.filter(Char::isDigit).take(3) },
                            label = p10Label(isHindi, "न्यूनतम %", "Min %"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            fieldTestTag = "low_threshold_input",
                            isHindi = isHindi
                        )
                    }
                }

                StatusChip(
                    label = p10Label(
                        isHindi,
                        "${formatIstDateDdMmmYyyy(summaryStart)} से ${formatIstDateDdMmmYyyy(summaryEnd)} तक ${lowRows.size} छात्र $lowThreshold% से कम",
                        "${lowRows.size} student(s) below $lowThreshold% (${formatIstDateDdMmmYyyy(summaryStart)} – ${formatIstDateDdMmmYyyy(summaryEnd)})"
                    ),
                    tone = if (lowRows.isNotEmpty()) StatusTone.ERROR else StatusTone.SUCCESS,
                    leadingIcon = if (lowRows.isNotEmpty()) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                    isHindi = isHindi
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF", "A4 PDF"),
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
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_low_pdf_button")
                            )
                            SecondaryButton(
                                text = p10Label(isHindi, "CSV निर्यात", "Export CSV"),
                                onClick = {
                                    val scopeSlug = if (lowScopeWholeSchool) "WholeSchool" else "${selectedClassName}_$normSec"
                                    exportCsvLauncher.launch("LowAttendance_${scopeSlug}_below${lowThreshold}pct.csv")
                                },
                                leadingIcon = Icons.Filled.Download,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_low_csv_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF", "A4 PDF"),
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
                                isHindi = isHindi,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_low_pdf_button")
                            )
                            SecondaryButton(
                                text = p10Label(isHindi, "CSV निर्यात", "Export CSV"),
                                onClick = {
                                    val scopeSlug = if (lowScopeWholeSchool) "WholeSchool" else "${selectedClassName}_$normSec"
                                    exportCsvLauncher.launch("LowAttendance_${scopeSlug}_below${lowThreshold}pct.csv")
                                },
                                leadingIcon = Icons.Filled.Download,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_low_csv_button")
                            )
                        }
                    }
                }

                if (lowRows.isEmpty()) {
                    EmptyState(
                        icon = Icons.Filled.CheckCircle,
                        title = p10Label(isHindi, "सभी छात्र लक्ष्य से ऊपर", "All Students Meet Threshold"),
                        message = p10Label(
                            isHindi,
                            "चयनित अवधि में कोई छात्र $lowThreshold% से कम उपस्थिति में नहीं है।",
                            "No students are below $lowThreshold% attendance in the selected date range."
                        ),
                        isHindi = isHindi
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    lowRows.take(25).forEach { row ->
                        val ratio = (row.attendancePercent.toFloat() / 100f).coerceIn(0f, 1f)
                        val barTone = if (ratio < 0.5f) StatusTone.ERROR else StatusTone.WARNING
                        val barPalette = semanticColorsFor(barTone)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "${row.student.className}-${row.student.section} • Roll ${row.student.rollNo} • ${row.student.name}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "उपस्थित: ${String.format(Locale.US, "%.1f", row.weightedDaysPresent)}/${row.totalWorkingDays} • अनुपस्थित: ${row.absentCount} • अवकाश: ${row.leaveCount}",
                                            "Present: ${String.format(Locale.US, "%.1f", row.weightedDaysPresent)}/${row.totalWorkingDays} • Absent: ${row.absentCount} • Leave: ${row.leaveCount}"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusChip(
                                    label = String.format(Locale.US, "%.1f%%", row.attendancePercent),
                                    tone = barTone,
                                    isHindi = isHindi
                                )
                            }
                            // Horizontal flat trend bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(DesignTokens.Radius.chip))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio.coerceAtLeast(0.04f))
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(DesignTokens.Radius.chip))
                                        .background(barPalette.solid)
                                )
                            }
                        }
                    }
                    if (lowRows.size > 25) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "पहले 25 / ${lowRows.size} छात्र दिख रहे हैं। पूरी सूची के लिए PDF या CSV निर्यात करें।",
                                "Showing first 25 of ${lowRows.size}. Export PDF or CSV for the full list."
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (depthFlags.attendanceAbsenteeAlertsEnabled) {
            item {
                InfoCard(
                    modifier = Modifier.testTag("attendance_consecutive_alerts_card")
                ) {
                    AdaptiveTitleText(
                        text = p10Label(
                            isHindi,
                            "लगातार अनुपस्थिति अलर्ट (3+ कार्य-दिवस)",
                            "Consecutive Absentee Alerts (3+ Working Days)"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "अवकाश/रविवार व सेक्शन बदलाव को अनदेखा किए बिना निरंतर अनुपस्थिति की पहचान।",
                            "Tracks consecutive working-day absences cleanly across holidays, Sundays, and RC-11 mid-month section transfers."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (consecutiveAlerts.isEmpty()) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "वर्तमान सत्र में 3+ लगातार कार्य-दिवस अनुपस्थित कोई छात्र नहीं है।",
                                "No students currently have 3+ consecutive working-day absences."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        consecutiveAlerts.take(20).forEach { alert ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${alert.student.className}-${alert.student.section} • ${alert.student.name}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    val rangeTxt = "${alert.streakStartDate} → ${alert.streakEndDate}" +
                                        if (alert.includesSectionSwitch) " (${alert.sectionsInvolved.joinToString("→")})" else ""
                                    Text(
                                        text = rangeTxt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusChip(
                                    label = "${alert.consecutiveWorkingDays}d A",
                                    tone = StatusTone.ERROR,
                                    isHindi = isHindi
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
