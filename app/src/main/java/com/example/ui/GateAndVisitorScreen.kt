package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import com.example.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LeaveSubDateUtils
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.VisitorStatus
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import androidx.compose.ui.text.style.TextDecoration
import com.example.domain.StudentLifecycle
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =============================================================================
// GATE PASS, DAILY GATE REGISTER & VISITOR REGISTER SCREEN
// =============================================================================

private enum class GateAndVisitorTab(val en: String, val hi: String) {
    ISSUE_PASS("Early Leave Pass", "गेट पास (जल्दी छुट्टी)"),
    GATE_REGISTER("Daily Gate Register", "दैनिक गेट रजिस्टर"),
    VISITOR_REGISTER("Visitor Register", "आगंतुक रजिस्टर")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GateAndVisitorScreen(
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    if (!uiState.canViewGateModule) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                GlassTopBar(
                    title = p10Label(hi, "गेट पास व आगंतुक रजिस्टर", "Gate Pass & Visitor Register"),
                    onNavigationClick = onBack,
                    backTestTag = "phase19_gate_back_btn"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = colors.negativeAmount,
                                modifier = Modifier.size(48.dp)
                            )
                            AdaptiveTitleText(
                                text = p10Label(
                                    hi,
                                    "गेट पास व आगंतुक रजिस्टर देखने की अनुमति नहीं है",
                                    "No access to Gate Pass & Visitor Register"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            GlassButton(
                                text = p10Label(hi, "वापस जाएँ", "Go Back"),
                                onClick = onBack,
                                variant = GlassButtonVariant.Primary
                            )
                        }
                    }
                }
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val activeSchoolDocId = uiState.activeSchoolDocId
    val activeSchoolLongId = uiState.activeSchool.id
    val schoolName = uiState.activeSchool.name
    val session = uiState.filter.session
    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val todaySummary = remember(uiState.gatePasses, uiState.visitorEntries, activeSchoolDocId, todayIso) {
        uiState.todayGateSummaryForActiveSchool(
            todayIso = todayIso,
            schoolDocId = activeSchoolDocId
        )
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(
                    hi,
                    "गेट पास, पिकअप व आगंतुक रजिस्टर",
                    "Gate Pass, Pickup & Visitor"
                ),
                subtitle = p10Label(
                    hi,
                    "$schoolName • आज गेट पास: ${todaySummary.todayEarlyLeavesCount}, आगंतुक: ${todaySummary.todayVisitorsTotal}",
                    "$schoolName • Leaves: ${todaySummary.todayEarlyLeavesCount} • Visitors: ${todaySummary.todayVisitorsTotal}"
                ),
                onNavigationClick = onBack,
                backTestTag = "phase19_gate_back_btn",
                adaptiveActions = listOf(
                    AdaptiveActionItem(
                        id = "gate_lang_toggle",
                        label = standardLanguageToggleLabel(hi),
                        icon = Icons.Default.Translate,
                        onClick = { viewModel.setHindiLabels(!hi) },
                        testTag = "phase19_gate_lang_toggle"
                    )
                )
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = GateAndVisitorTab.entries.map { tab ->
                    val badge = when (tab) {
                        GateAndVisitorTab.GATE_REGISTER -> if (todaySummary.todayEarlyLeavesCount > 0) " (${todaySummary.todayEarlyLeavesCount})" else ""
                        GateAndVisitorTab.VISITOR_REGISTER -> if (todaySummary.todayVisitorsInside > 0) " (${todaySummary.todayVisitorsInside} Inside)" else ""
                        else -> ""
                    }
                    ((if (hi) tab.hi else tab.en) + badge) to "gate_tab_${tab.name.lowercase()}"
                },
                onSelectTab = { selectedTab = it }
            )

            when (GateAndVisitorTab.entries[selectedTab]) {
                GateAndVisitorTab.ISSUE_PASS -> {
                    IssueEarlyLeavePassTab(
                        viewModel = viewModel,
                        uiState = uiState,
                        hi = hi,
                        activeSchoolDocId = activeSchoolDocId,
                        activeSchoolLongId = activeSchoolLongId,
                        session = session,
                        todayIso = todayIso,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                GateAndVisitorTab.GATE_REGISTER -> {
                    DailyGateRegisterTab(
                        viewModel = viewModel,
                        uiState = uiState,
                        hi = hi,
                        activeSchoolDocId = activeSchoolDocId,
                        session = session,
                        todayIso = todayIso,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                GateAndVisitorTab.VISITOR_REGISTER -> {
                    VisitorRegisterTab(
                        viewModel = viewModel,
                        uiState = uiState,
                        hi = hi,
                        activeSchoolDocId = activeSchoolDocId,
                        todayIso = todayIso,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }

    // Shared PDF Preview Dialog (A5 Gate Pass Slip)
    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }
}

// =============================================================================
// TAB 1: ISSUE EARLY LEAVE PASS (A5 Pass Slip + Authorised Pickup / One-Time)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IssueEarlyLeavePassTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    activeSchoolLongId: Long,
    session: String,
    todayIso: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val allClasses = remember(uiState.schoolClasses, activeSchoolLongId) {
        val raw = uiState.classesForSchool(activeSchoolLongId).map { it.name.trim() }.filter { it.isNotBlank() }.distinct()
        raw.ifEmpty { listOf("1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th") }
    }
    var selectedClass by remember(allClasses) { mutableStateOf(allClasses.firstOrNull().orEmpty()) }
    val tcIndex = remember(uiState.schoolCertificates) {
        StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    val sectionsForClass = remember(uiState.allStudents, activeSchoolLongId, selectedClass, tcIndex, activeSchoolDocId) {
        uiState.allStudents
            .filter {
                it.schoolId == activeSchoolLongId &&
                    it.className.trim().equals(selectedClass, ignoreCase = true) &&
                    StudentLifecycle.isActive(
                        student = it,
                        studentDocId = uiState.studentDocIdFor(it.id),
                        tcIndex = tcIndex,
                        schoolDocId = activeSchoolDocId
                    )
            }
            .map { it.section.trim().uppercase(Locale.US).ifBlank { "A" } }
            .distinct()
            .sorted()
            .ifEmpty { listOf("A") }
    }
    var selectedSection by remember(sectionsForClass) { mutableStateOf(sectionsForClass.firstOrNull() ?: "A") }

    val classStudents = remember(uiState.allStudents, activeSchoolLongId, session, selectedClass, selectedSection, tcIndex, activeSchoolDocId) {
        uiState.allStudents
            .filter {
                it.schoolId == activeSchoolLongId &&
                    it.session == session &&
                    StudentLifecycle.isActive(
                        student = it,
                        studentDocId = uiState.studentDocIdFor(it.id),
                        tcIndex = tcIndex,
                        schoolDocId = activeSchoolDocId
                    ) &&
                    it.className.trim().equals(selectedClass, ignoreCase = true) &&
                    it.section.trim().ifBlank { "A" }.equals(selectedSection, ignoreCase = true)
            }
            .sortedWith(compareBy({ if (it.rollNo > 0) it.rollNo else Int.MAX_VALUE }, { it.name.lowercase(Locale.US) }))
    }
    var selectedStudentId by remember(classStudents) {
        mutableStateOf(classStudents.firstOrNull()?.id ?: 0L)
    }
    val selectedStudent = remember(classStudents, selectedStudentId) {
        classStudents.firstOrNull { it.id == selectedStudentId } ?: classStudents.firstOrNull()
    }

    val authorizedListForStudent = remember(uiState.authorizedPickups, activeSchoolDocId, selectedStudent) {
        val st = selectedStudent
        if (st == null) {
            emptyList()
        } else {
            val stDocKey = uiState.resolveStudentDocKey(st)
            val legacyKey = st.id.toString()
            uiState.authorizedPickups.filter {
                it.schoolId == activeSchoolDocId &&
                    it.active &&
                    (it.studentId == stDocKey || it.studentId == legacyKey)
            }
        }
    }

    var passDateIso by remember { mutableStateOf(todayIso) }
    var leaveTimeLabel by remember {
        mutableStateOf(SimpleDateFormat("hh:mm a", Locale.US).format(Date()))
    }
    var leaveReason by remember { mutableStateOf("") }
    var useAuthorizedList by remember(authorizedListForStudent) {
        mutableStateOf(authorizedListForStudent.isNotEmpty())
    }
    var selectedAuthorizedId by remember(authorizedListForStudent) {
        mutableStateOf(authorizedListForStudent.firstOrNull()?.id.orEmpty())
    }
    val selectedAuthorizedPerson = remember(authorizedListForStudent, selectedAuthorizedId) {
        authorizedListForStudent.firstOrNull { it.id == selectedAuthorizedId }
            ?: authorizedListForStudent.firstOrNull()
    }

    var oneTimeName by remember { mutableStateOf("") }
    var oneTimeRelation by remember { mutableStateOf("Father") }
    var oneTimeMobile by remember { mutableStateOf("") }
    var oneTimeNote by remember { mutableStateOf("") }
    var guardianPhoneConfirmed by remember { mutableStateOf(false) }

    LaunchedEffect(selectedStudent, authorizedListForStudent) {
        if (authorizedListForStudent.isEmpty() && selectedStudent != null) {
            useAuthorizedList = false
            if (oneTimeName.isBlank()) {
                oneTimeName = selectedStudent.fatherName.ifBlank { selectedStudent.motherName }
                oneTimeRelation = if (selectedStudent.fatherName.isNotBlank()) "Father" else "Guardian"
                oneTimeMobile = selectedStudent.mobile.ifBlank { selectedStudent.secondMobile }
            }
        }
    }

    val defaultApprover = remember(uiState.currentMember) {
        uiState.currentMember?.name?.ifBlank { "Principal / Class Teacher" } ?: "Principal / Class Teacher"
    }
    var approvedByName by remember(defaultApprover) { mutableStateOf(defaultApprover) }

    val canMarkHalfDay = remember(
        activeSchoolDocId,
        selectedClass,
        selectedSection,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        viewModel.canMarkHalfDayAttendanceFromGatePass(activeSchoolDocId, selectedClass, selectedSection)
    }
    var markHalfDayAttendance by remember(canMarkHalfDay) { mutableStateOf(canMarkHalfDay) }

    var showAddAuthorizedPickupDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                AdaptiveTitleText(
                    text = p10Label(
                        hi,
                        "जल्दी छुट्टी गेट पास बनाएँ (A5 पर्ची)",
                        "Issue Early Leave Gate Pass (A5 Slip)"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )

                Text(
                    text = p10Label(hi, "कक्षा चुनें:", "Select Class:"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    allClasses.forEach { cls ->
                        GlassChip(
                            label = cls,
                            selected = selectedClass.equals(cls, ignoreCase = true),
                            onClick = { selectedClass = cls },
                            modifier = Modifier.testTag("gate_pass_class_chip_$cls")
                        )
                    }
                }

                if (sectionsForClass.size > 1) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Text(
                            text = p10Label(hi, "सेक्शन:", "Section:"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        sectionsForClass.forEach { sec ->
                            GlassChip(
                                label = sec,
                                selected = selectedSection.equals(sec, ignoreCase = true),
                                onClick = { selectedSection = sec }
                            )
                        }
                    }
                }

                Text(
                    text = p10Label(
                        hi,
                        "छात्र चुनें (${classStudents.size}):",
                        "Select Student (${classStudents.size}):"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (classStudents.isEmpty()) {
                    Text(
                        text = p10Label(hi, "इस कक्षा में कोई छात्र नहीं है।", "No students in this class."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        classStudents.forEach { st ->
                            val r = if (st.rollNo > 0) "#${st.rollNo} " else ""
                            GlassChip(
                                label = "$r${st.name}",
                                selected = selectedStudent?.id == st.id,
                                onClick = { selectedStudentId = st.id },
                                modifier = Modifier.testTag("gate_pass_student_chip_${st.id}")
                            )
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            GlassTextField(
                                value = passDateIso,
                                onValueChange = { passDateIso = it },
                                label = p10Label(hi, "तारीख (YYYY-MM-DD)", "Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gate_pass_date_input")
                            )
                            GlassTextField(
                                value = leaveTimeLabel,
                                onValueChange = { leaveTimeLabel = it },
                                label = p10Label(hi, "समय", "Leave Time"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gate_pass_time_input")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassTextField(
                                value = passDateIso,
                                onValueChange = { passDateIso = it },
                                label = p10Label(hi, "तारीख (YYYY-MM-DD)", "Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gate_pass_date_input")
                            )
                            GlassTextField(
                                value = leaveTimeLabel,
                                onValueChange = { leaveTimeLabel = it },
                                label = p10Label(hi, "समय", "Leave Time"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gate_pass_time_input")
                            )
                        }
                    }
                }

                GlassTextField(
                    value = leaveReason,
                    onValueChange = { leaveReason = it },
                    label = p10Label(hi, "जल्दी जाने का कारण (Reason)", "Reason for Early Leave"),
                    placeholder = p10Label(hi, "उदा. डॉक्टर की अपॉइंटमेंट / बुखार / पारिवारिक कार्य", "e.g. Doctor appointment / Fever / Family function"),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_pass_reason_input")
                )

                HorizontalDivider(color = colors.glassSubtleBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AdaptiveTitleText(
                        text = p10Label(hi, "बच्चे को कौन ले जा रहा है?", "Who is taking the child?"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.canEditAuthorizedPickups && selectedStudent != null) {
                        GlassButton(
                            text = p10Label(hi, "अधिकृत व्यक्ति जोड़ें", "Add Authorised"),
                            onClick = { showAddAuthorizedPickupDialog = true },
                            variant = GlassButtonVariant.Text,
                            leadingIcon = Icons.Default.PersonAdd,
                            modifier = Modifier.testTag("gate_pass_add_auth_pickup_btn")
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(
                            hi,
                            "अधिकृत सूची (${authorizedListForStudent.size})",
                            "Authorised List (${authorizedListForStudent.size})"
                        ),
                        selected = useAuthorizedList,
                        onClick = { useAuthorizedList = true },
                        modifier = Modifier.testTag("gate_pass_mode_authorized")
                    )
                    GlassChip(
                        label = p10Label(hi, "एक-बारगी (फ़ोन पुष्टि)", "One-Time (Phone Confirm)"),
                        selected = !useAuthorizedList,
                        onClick = { useAuthorizedList = false },
                        modifier = Modifier.testTag("gate_pass_mode_onetime")
                    )
                }

                if (useAuthorizedList) {
                    if (authorizedListForStudent.isEmpty()) {
                        GlassSurface(
                            shape = RoundedCornerShape(10.dp),
                            tintOverride = colors.warningMoneyDueContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = p10Label(
                                    hi,
                                    "इस छात्र के लिए कोई अधिकृत पिकअप व्यक्ति दर्ज नहीं है। ऊपर '+ अधिकृत व्यक्ति जोड़ें' दबाएँ या 'एक-बारगी व्यक्ति' चुनें।",
                                    "No authorised pickup persons saved for this student yet. Tap '+ Add Authorised' or switch to 'One-Time'."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warningMoneyDue,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        authorizedListForStudent.forEach { person ->
                            val isSel = selectedAuthorizedPerson?.id == person.id
                            GlassSurface(
                                shape = RoundedCornerShape(10.dp),
                                tintOverride = if (isSel) colors.positiveAmountContainer else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { selectedAuthorizedId = person.id }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (person.photoBase64.isNotBlank()) {
                                        val bmp = remember(person.photoBase64) {
                                            ImageUtils.decodeBase64ToBitmap(person.photoBase64)
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = person.personName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${person.personName} (${person.relation})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = person.mobile.ifBlank { "No mobile" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (isSel) colors.positiveAmount else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                GlassTextField(
                                    value = oneTimeName,
                                    onValueChange = { oneTimeName = it },
                                    label = p10Label(hi, "ले जाने वाले का नाम", "Pickup Person Name"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("gate_pass_onetime_name_input")
                                )
                                GlassTextField(
                                    value = oneTimeRelation,
                                    onValueChange = { oneTimeRelation = it },
                                    label = p10Label(hi, "संबंध (Relation)", "Relation"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("gate_pass_onetime_relation_input")
                                )
                                GlassTextField(
                                    value = oneTimeMobile,
                                    onValueChange = { oneTimeMobile = it },
                                    label = p10Label(hi, "मोबाइल नंबर", "Mobile Number"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("gate_pass_onetime_mobile_input")
                                )
                                GlassTextField(
                                    value = oneTimeNote,
                                    onValueChange = { oneTimeNote = it },
                                    label = p10Label(hi, "पहचान / नोट (Note)", "ID / Note"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("gate_pass_onetime_note_input")
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassTextField(
                                        value = oneTimeName,
                                        onValueChange = { oneTimeName = it },
                                        label = p10Label(hi, "ले जाने वाले का नाम", "Pickup Person Name"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("gate_pass_onetime_name_input")
                                    )
                                    GlassTextField(
                                        value = oneTimeRelation,
                                        onValueChange = { oneTimeRelation = it },
                                        label = p10Label(hi, "संबंध (Relation)", "Relation"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("gate_pass_onetime_relation_input")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassTextField(
                                        value = oneTimeMobile,
                                        onValueChange = { oneTimeMobile = it },
                                        label = p10Label(hi, "मोबाइल नंबर", "Mobile Number"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("gate_pass_onetime_mobile_input")
                                    )
                                    GlassTextField(
                                        value = oneTimeNote,
                                        onValueChange = { oneTimeNote = it },
                                        label = p10Label(hi, "पहचान / नोट (Note)", "ID / Note"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("gate_pass_onetime_note_input")
                                    )
                                }
                            }
                        }
                    }

                    GlassSurface(
                        shape = RoundedCornerShape(10.dp),
                        tintOverride = if (guardianPhoneConfirmed) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { guardianPhoneConfirmed = !guardianPhoneConfirmed }
                            .testTag("gate_pass_guardian_phone_confirm_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = guardianPhoneConfirmed,
                                onCheckedChange = { guardianPhoneConfirmed = it },
                                modifier = Modifier.testTag("gate_pass_guardian_phone_confirm_cb")
                            )
                            Icon(
                                imageVector = Icons.Default.PhoneCallback,
                                contentDescription = null,
                                tint = if (guardianPhoneConfirmed) colors.positiveAmount else colors.warningMoneyDue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = p10Label(
                                    hi,
                                    "अभिभावक से फ़ोन पर पुष्टि की गई (अनिवार्य टिक)",
                                    "Confirmed with guardian by phone (Required for one-time pickup)"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                GlassTextField(
                    value = approvedByName,
                    onValueChange = { approvedByName = it },
                    label = p10Label(hi, "किसने अनुमति दी (Approved By)", "Approved By"),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_pass_approved_by_input")
                )

                GlassSurface(
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = markHalfDayAttendance && canMarkHalfDay,
                                onCheckedChange = { if (canMarkHalfDay) markHalfDayAttendance = it },
                                enabled = canMarkHalfDay,
                                modifier = Modifier.testTag("gate_pass_half_day_cb")
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "उपस्थिति रजिस्टर में आज की उपस्थिति 'अर्ध-दिवस (Half-Day)' दर्ज करें",
                                    "Also mark today's attendance as Half-Day for this student"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        if (!canMarkHalfDay) {
                            Text(
                                text = p10Label(
                                    hi,
                                    "नोट: इस कक्षा की उपस्थिति बदलने की अनुमति आपके पास नहीं है, इसलिए केवल गेट पास बनेगा (उपस्थिति कक्षा शिक्षक दर्ज करेंगे)।",
                                    "Note: You do not have Attendance edit access for this class-section; gate pass will be created without modifying attendance."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
                            )
                        }
                    }
                }

                if (uiState.canEditGateModule) {
                    GlassButton(
                        text = p10Label(
                            hi,
                            "गेट पास जारी करें व A5 पर्ची देखें",
                            "Issue Gate Pass & Preview A5 Slip"
                        ),
                        onClick = {
                            val st = selectedStudent
                            if (st == null) {
                                viewModel.feedbackController.showError(
                                    if (hi) R.string.feedback_select_student_hi else R.string.feedback_select_student_en
                                )
                                return@GlassButton
                            }
                            viewModel.issueEarlyLeaveGatePass(
                                schoolDocId = activeSchoolDocId,
                                session = session,
                                student = st,
                                dateIso = passDateIso,
                                leaveTime = leaveTimeLabel,
                                reason = leaveReason,
                                pickupFromAuthorizedList = useAuthorizedList,
                                authorizedPickupPerson = selectedAuthorizedPerson,
                                oneTimePersonName = oneTimeName,
                                oneTimePersonRelation = oneTimeRelation,
                                oneTimePersonMobile = oneTimeMobile,
                                oneTimeNote = oneTimeNote,
                                guardianPhoneConfirmed = guardianPhoneConfirmed,
                                approvedByName = approvedByName,
                                markHalfDayAttendance = markHalfDayAttendance,
                                autoPreviewPdf = true
                            ) { ok, msg, _ ->
                                viewModel.feedbackController.showResult(ok, msg)
                                if (ok) {
                                    leaveReason = ""
                                    oneTimeNote = ""
                                }
                            }
                        },
                        enabled = selectedStudent != null && leaveReason.trim().isNotBlank() &&
                            ((useAuthorizedList && selectedAuthorizedPerson != null) ||
                                (!useAuthorizedList && oneTimeName.trim().isNotBlank() && guardianPhoneConfirmed)),
                        leadingIcon = Icons.Default.PictureAsPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gate_pass_issue_btn")
                    )
                } else {
                    Text(
                        text = p10Label(
                            hi,
                            "केवल देखने की अनुमति (View Only)",
                            "View Only — Gate edit permission is required to issue passes."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }

    if (showAddAuthorizedPickupDialog && selectedStudent != null) {
        AddAuthorizedPickupPersonDialog(
            studentName = selectedStudent.name,
            hi = hi,
            onDismiss = { showAddAuthorizedPickupDialog = false },
            onSave = { pName, pRel, pMob, pPhoto ->
                viewModel.saveAuthorizedPickupPerson(
                    schoolDocId = activeSchoolDocId,
                    student = selectedStudent,
                    personName = pName,
                    relation = pRel,
                    mobile = pMob,
                    photoBase64 = pPhoto
                ) { ok, msg ->
                    viewModel.feedbackController.showResult(ok, msg)
                    if (ok) {
                        useAuthorizedList = true
                        showAddAuthorizedPickupDialog = false
                    }
                }
            }
        )
    }
}

@Composable
internal fun AddAuthorizedPickupPersonDialog(
    studentName: String,
    hi: Boolean,
    onDismiss: () -> Unit,
    onSave: (personName: String, relation: String, mobile: String, photoBase64: String) -> Unit
) {
    val context = LocalContext.current
    val spacing = AppTheme.spacing
    var name by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("Father") }
    var mobile by remember { mutableStateOf("") }
    var photoBase64 by remember { mutableStateOf("") }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
            if (!encoded.isNullOrBlank()) {
                photoBase64 = encoded
            }
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(
            hi,
            "अधिकृत पिकअप व्यक्ति जोड़ें ($studentName)",
            "Add Authorised Pickup Person ($studentName)"
        ),
        confirmLabel = p10Label(hi, "सहेजें", "Save"),
        confirmEnabled = name.trim().isNotBlank() && relation.trim().isNotBlank(),
        confirmTestTag = "auth_pickup_save_btn",
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        onConfirm = { onSave(name, relation, mobile, photoBase64) }
    ) {
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(hi, "नाम (Name)", "Full Name"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_pickup_name_input")
        )
        GlassTextField(
            value = relation,
            onValueChange = { relation = it },
            label = p10Label(hi, "संबंध (पिता/माता/चाचा आदि)", "Relation (Father/Mother/Uncle etc.)"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_pickup_relation_input")
        )
        GlassTextField(
            value = mobile,
            onValueChange = { mobile = it },
            label = p10Label(hi, "मोबाइल नंबर", "Mobile Number"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_pickup_mobile_input")
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            GlassButton(
                text = if (photoBase64.isBlank()) {
                    p10Label(hi, "फोटो जोड़ें", "Add Photo")
                } else {
                    p10Label(hi, "फोटो बदलें", "Change Photo")
                },
                onClick = {
                    photoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.AddPhotoAlternate
            )
            if (photoBase64.isNotBlank()) {
                val bmp = remember(photoBase64) { ImageUtils.decodeBase64ToBitmap(photoBase64) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 2: DAILY GATE REGISTER (Date / Date Range + CSV Export for Owner & Admins)
// =============================================================================

@Composable
private fun DailyGateRegisterTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    session: String,
    todayIso: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = activeSchoolDocId, session = session)
    var startDateIso by remember { mutableStateOf(todayIso) }
    var endDateIso by remember { mutableStateOf(todayIso) }

    val filteredPasses = remember(
        uiState.gatePasses,
        activeSchoolDocId,
        session,
        startDateIso,
        endDateIso
    ) {
        RemarksPtmAndGateEngine.filterGatePasses(
            passes = uiState.gatePasses,
            schoolId = activeSchoolDocId,
            session = session,
            fromDateIso = startDateIso,
            toDateIso = endDateIso
        )
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportGateRegisterCsvToUri(
                destinationUri = uri,
                passes = filteredPasses
            )
        }
    }

    val gateTcIndex = remember(uiState.schoolCertificates) {
        StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    LazyColumn(
        modifier = modifier.windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                AdaptiveTitleText(
                    text = p10Label(
                        hi,
                        "दैनिक गेट रजिस्टर (${filteredPasses.size} पास)",
                        "Daily Gate Register (${filteredPasses.size} passes)"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            GlassTextField(
                                value = startDateIso,
                                onValueChange = { startDateIso = it },
                                label = p10Label(hi, "प्रारंभ तिथि (YYYY-MM-DD)", "From Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gate_reg_from_date_input")
                            )
                            GlassTextField(
                                value = endDateIso,
                                onValueChange = { endDateIso = it },
                                label = p10Label(hi, "अंतिम तिथि (YYYY-MM-DD)", "To Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gate_reg_to_date_input")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassTextField(
                                value = startDateIso,
                                onValueChange = { startDateIso = it },
                                label = p10Label(hi, "प्रारंभ तिथि (YYYY-MM-DD)", "From Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gate_reg_from_date_input")
                            )
                            GlassTextField(
                                value = endDateIso,
                                onValueChange = { endDateIso = it },
                                label = p10Label(hi, "अंतिम तिथि (YYYY-MM-DD)", "To Date"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gate_reg_to_date_input")
                            )
                        }
                    }
                }

                if (uiState.canExportGateRegisterCsv) {
                    AdaptiveActionRow(
                        actions = listOf(
                            AdaptiveActionItem(
                                id = "gate_save_csv",
                                label = p10Label(hi, "CSV सहेजें", "Save CSV"),
                                icon = Icons.Default.Download,
                                testTag = "gate_reg_save_csv_btn",
                                onClick = {
                                    saveCsvLauncher.launch("Gate_Register_${startDateIso}_to_${endDateIso}.csv")
                                }
                            ),
                            AdaptiveActionItem(
                                id = "gate_share_csv",
                                label = p10Label(hi, "CSV साझा करें", "Share CSV"),
                                icon = Icons.Default.Share,
                                testTag = "gate_reg_share_csv_btn",
                                onClick = {
                                    viewModel.shareGateRegisterCsv(
                                        passes = filteredPasses,
                                        startDateIso = startDateIso,
                                        endDateIso = endDateIso
                                    )
                                }
                            )
                        ),
                        collapseToOverflowWhenTight = false
                    )
                }
            }
        }

        if (filteredPasses.isEmpty()) {
            item {
                EmptyState(
                    title = p10Label(hi, "कोई गेट पास नहीं मिला", "No gate passes found"),
                    message = p10Label(
                        hi,
                        "चयनित तिथि सीमा में कोई गेट पास नहीं मिला।",
                        "No early leave gate passes found in the selected date range."
                    ),
                    icon = Icons.Default.MeetingRoom
                )
            }
        } else {
            items(filteredPasses, key = { it.id }) { pass ->
                val resolvedStu = entityLookup.resolveStudent(
                    studentIdOrKey = pass.studentId,
                    storedName = pass.studentName,
                    storedClassName = pass.className,
                    storedSection = pass.section,
                    storedAdmNo = pass.studentAdmNo
                )
                val matchedStudentEntity = remember(uiState.allStudents, uiState.studentDocIdByLongId, pass.studentId) {
                    uiState.allStudents.firstOrNull { st ->
                        uiState.studentDocIdFor(st.id) == pass.studentId || st.id.toString() == pass.studentId
                    }
                }
                val resolvedPickup = if (!pass.isOneTimePickup && pass.pickupPersonId.isNotBlank()) {
                    entityLookup.resolveAuthorizedPickup(
                        pickupPersonId = pass.pickupPersonId,
                        storedName = pass.pickupPersonName,
                        storedRelation = pass.pickupRelation,
                        storedMobile = pass.pickupMobile
                    )
                } else {
                    null
                }
                val pickupDisplayName = resolvedPickup?.displayNameWithStatus ?: pass.pickupPersonName
                val pickupRelation = resolvedPickup?.relation ?: pass.pickupRelation
                val pickupMobile = resolvedPickup?.mobile ?: pass.pickupMobile
                val isCancelled = pass.isCancelled
                GlassCard(
                    tintOverride = if (isCancelled) colors.negativeAmountContainer else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_pass_card_${pass.passNumber}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (matchedStudentEntity != null) {
                                StudentNameWithStatus(
                                    student = matchedStudentEntity,
                                    studentDocId = uiState.studentDocIdFor(matchedStudentEntity.id),
                                    certificates = uiState.schoolCertificates,
                                    tcIndex = gateTcIndex,
                                    schoolDocId = activeSchoolDocId,
                                    isHindi = hi,
                                    nameStyle = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "(${resolvedStu.className}-${resolvedStu.section}) • ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(pass.dateIso, hi)} • ${pass.leaveTime}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            } else {
                                Text(
                                    text = "${resolvedStu.displayNameWithStatus} (${resolvedStu.className}-${resolvedStu.section})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(pass.dateIso, hi)} • ${pass.leaveTime}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(spacing.sm))
                        Surface(
                            color = if (isCancelled) colors.negativeAmount else colors.positiveAmountContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (isCancelled) {
                                    p10Label(hi, "रद्द • ${pass.passNumber}", "CANCELLED • ${pass.passNumber}")
                                } else {
                                    pass.passNumber
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                textDecoration = if (isCancelled) TextDecoration.LineThrough else null,
                                color = if (isCancelled) MaterialTheme.colorScheme.onError else colors.positiveAmount,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isCancelled && pass.cancelReason.isNotBlank()) {
                        Text(
                            text = "${p10Label(hi, "रद्द कारण", "Cancelled")}: ${pass.cancelReason}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.negativeAmount
                        )
                    }

                    Text(
                        text = "${p10Label(hi, "कारण", "Reason")}: ${pass.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                    val modeStr = if (!pass.isOneTimePickup) {
                        p10Label(hi, "अधिकृत सूची", "Authorised List")
                    } else {
                        p10Label(hi, "एक-बारगी (फ़ोन पुष्टि ✓)", "One-Time (Phone Confirmed ✓)")
                    }
                    Text(
                        text = "${p10Label(hi, "ले जाने वाले", "Taken By")}: $pickupDisplayName ($pickupRelation) • $pickupMobile [$modeStr]",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${p10Label(hi, "अनुमति", "Approved By")}: ${pass.approvedByName}" +
                                if (pass.markedHalfDayAttendance) " • Half-Day ✓" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = p10Label(hi, "A5 पर्ची PDF", "A5 Slip PDF"),
                            onClick = { viewModel.previewGatePassA5Pdf(pass) },
                            variant = GlassButtonVariant.Text,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            modifier = Modifier.testTag("gate_pass_reprint_btn_${pass.passNumber}")
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// TAB 3: VISITOR REGISTER (Check-In + One-Tap Sign Out)
// =============================================================================

@Composable
private fun VisitorRegisterTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    todayIso: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var filterDateIso by remember { mutableStateOf(todayIso) }

    var visitorName by remember { mutableStateOf("") }
    var visitorMobile by remember { mutableStateOf("") }
    var visitorPurpose by remember { mutableStateOf("") }
    var whomToMeet by remember { mutableStateOf("Principal / Office") }
    var timeInLabel by remember {
        mutableStateOf(SimpleDateFormat("hh:mm a", Locale.US).format(Date()))
    }
    var visitorPhotoBase64 by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
            if (!encoded.isNullOrBlank()) {
                visitorPhotoBase64 = encoded
            }
        }
    }

    val visitorsForDate = remember(uiState.visitorEntries, activeSchoolDocId, filterDateIso) {
        val cleanDate = filterDateIso.trim()
        uiState.visitorEntries
            .filter { it.schoolId == activeSchoolDocId && (cleanDate.isBlank() || it.dateIso == cleanDate) }
            .sortedByDescending { it.createdAtMs }
    }

    LazyColumn(
        modifier = modifier.windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (uiState.canEditGateModule) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    AdaptiveTitleText(
                        text = p10Label(hi, "नया आगंतुक प्रवेश (Visitor Check-In)", "New Visitor Entry"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                GlassTextField(
                                    value = visitorName,
                                    onValueChange = { visitorName = it },
                                    label = p10Label(hi, "आगंतुक का नाम", "Visitor Name"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_name_input")
                                )
                                GlassTextField(
                                    value = visitorMobile,
                                    onValueChange = { visitorMobile = it },
                                    label = p10Label(hi, "मोबाइल नंबर", "Mobile"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_mobile_input")
                                )
                                GlassTextField(
                                    value = visitorPurpose,
                                    onValueChange = { visitorPurpose = it },
                                    label = p10Label(hi, "आने का उद्देश्य (Purpose)", "Purpose"),
                                    placeholder = p10Label(hi, "उदा. प्रवेश पूछताछ / शुल्क", "e.g. Admission Enquiry"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_purpose_input")
                                )
                                GlassTextField(
                                    value = whomToMeet,
                                    onValueChange = { whomToMeet = it },
                                    label = p10Label(hi, "किससे मिलना है", "Whom to Meet"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_whom_input")
                                )
                                GlassTextField(
                                    value = timeInLabel,
                                    onValueChange = { timeInLabel = it },
                                    label = p10Label(hi, "प्रवेश समय (Time In)", "Time In"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_time_in_input")
                                )
                                GlassButton(
                                    text = if (visitorPhotoBase64.isBlank()) {
                                        p10Label(hi, "फोटो (वैकल्पिक)", "Photo (Optional)")
                                    } else {
                                        p10Label(hi, "फोटो जुड़ा ✓", "Photo Added ✓")
                                    },
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.AddPhotoAlternate,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("visitor_photo_btn")
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassTextField(
                                        value = visitorName,
                                        onValueChange = { visitorName = it },
                                        label = p10Label(hi, "आगंतुक का नाम", "Visitor Name"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_name_input")
                                    )
                                    GlassTextField(
                                        value = visitorMobile,
                                        onValueChange = { visitorMobile = it },
                                        label = p10Label(hi, "मोबाइल नंबर", "Mobile"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_mobile_input")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    GlassTextField(
                                        value = visitorPurpose,
                                        onValueChange = { visitorPurpose = it },
                                        label = p10Label(hi, "आने का उद्देश्य (Purpose)", "Purpose"),
                                        placeholder = p10Label(hi, "उदा. प्रवेश पूछताछ / शुल्क", "e.g. Admission Enquiry"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_purpose_input")
                                    )
                                    GlassTextField(
                                        value = whomToMeet,
                                        onValueChange = { whomToMeet = it },
                                        label = p10Label(hi, "किससे मिलना है", "Whom to Meet"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_whom_input")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassTextField(
                                        value = timeInLabel,
                                        onValueChange = { timeInLabel = it },
                                        label = p10Label(hi, "प्रवेश समय (Time In)", "Time In"),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_time_in_input")
                                    )
                                    GlassButton(
                                        text = if (visitorPhotoBase64.isBlank()) {
                                            p10Label(hi, "फोटो (वैकल्पिक)", "Photo")
                                        } else {
                                            p10Label(hi, "फोटो जुड़ा ✓", "Photo ✓")
                                        },
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        variant = GlassButtonVariant.Secondary,
                                        leadingIcon = Icons.Default.AddPhotoAlternate,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("visitor_photo_btn")
                                    )
                                }
                            }
                        }
                    }

                    GlassButton(
                        text = p10Label(hi, "आगंतुक प्रवेश दर्ज करें", "Record Visitor Check-In"),
                        onClick = {
                            viewModel.addVisitorEntry(
                                schoolDocId = activeSchoolDocId,
                                dateIso = filterDateIso,
                                visitorName = visitorName,
                                mobile = visitorMobile,
                                purpose = visitorPurpose,
                                whomToMeet = whomToMeet,
                                timeIn = timeInLabel,
                                photoBase64 = visitorPhotoBase64
                            ) { ok, msg ->
                                viewModel.feedbackController.showResult(ok, msg)
                                if (ok) {
                                    visitorName = ""
                                    visitorMobile = ""
                                    visitorPurpose = ""
                                    visitorPhotoBase64 = ""
                                    timeInLabel = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                                }
                            }
                        },
                        enabled = visitorName.trim().isNotBlank() && visitorPurpose.trim().isNotBlank(),
                        leadingIcon = Icons.Default.Badge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("visitor_checkin_btn")
                    )
                }
            }
        }

        // Date Filter & Count
        item {
            val insideCount = visitorsForDate.count { it.isInside }
            KeyNumberSummaryCard(
                title = p10Label(hi, "आगंतुक सूची", "Visitors on Date"),
                keyValue = "${visitorsForDate.size}",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(hi, "अंदर", "Inside"),
                        value = "$insideCount",
                        accentColor = colors.warningMoneyDue
                    ),
                    SummaryDetailMetric(
                        label = p10Label(hi, "बाहर गए", "Signed Out"),
                        value = "${visitorsForDate.size - insideCount}",
                        accentColor = colors.positiveAmount
                    )
                ),
                extraContent = {
                    GlassTextField(
                        value = filterDateIso,
                        onValueChange = { filterDateIso = it },
                        label = p10Label(hi, "तिथि", "Date"),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            )
        }

        if (visitorsForDate.isEmpty()) {
            item {
                EmptyState(
                    title = p10Label(hi, "कोई आगंतुक नहीं", "No visitor entries"),
                    message = p10Label(
                        hi,
                        "इस तिथि पर कोई आगंतुक प्रविष्टि नहीं है।",
                        "No visitor entries recorded for this date."
                    ),
                    icon = Icons.Default.Badge
                )
            }
        } else {
            items(visitorsForDate, key = { it.id }) { visitor ->
                val isInside = visitor.status == VisitorStatus.IN
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("visitor_card_${visitor.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        if (visitor.photoBase64.isNotBlank()) {
                            val bmp = remember(visitor.photoBase64) {
                                ImageUtils.decodeBase64ToBitmap(visitor.photoBase64)
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = visitor.visitorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = visitor.visitorName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    color = if (isInside) colors.warningMoneyDueContainer else colors.positiveAmountContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (hi) visitor.status.labelHi else visitor.status.labelEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isInside) colors.warningMoneyDue else colors.positiveAmount,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${p10Label(hi, "उद्देश्य", "Purpose")}: ${visitor.purpose} • ${p10Label(hi, "मिलना", "Meet")}: ${visitor.whomToMeet}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                            val timeSummary = if (visitor.timeOut.isNotBlank()) {
                                "In: ${visitor.timeIn} • Out: ${visitor.timeOut}"
                            } else {
                                "In: ${visitor.timeIn}"
                            }
                            Text(
                                text = "${visitor.mobile.ifBlank { "No phone" }} • $timeSummary",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (isInside && uiState.canEditGateModule) {
                        GlassButton(
                            text = p10Label(hi, "बाहर गए (Sign Out)", "Sign Out"),
                            onClick = {
                                viewModel.signOutVisitorEntry(visitor) { ok, msg ->
                                    viewModel.feedbackController.showResult(ok, msg)
                                }
                            },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.AutoMirrored.Filled.ExitToApp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("visitor_signout_btn_${visitor.id}")
                        )
                    }
                }
            }
        }
    }
}
