package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.StudentEntity
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AcademicGradingEngine
import com.example.domain.AppModule
import com.example.domain.CoScholasticArea
import com.example.domain.EntityLookup
import com.example.domain.ExamType
import com.example.domain.IdCardSubjectData
import com.example.domain.LeaveSubDateUtils
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.ResultFeeWithholdEngine
import com.example.domain.ResultStatus
import com.example.domain.SignatureDocumentType
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentRangeAttendanceSummaryRow
import com.example.domain.StudentRegisterEngine
import com.example.ui.design.ProgressRing
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

// =============================================================================
// TAB 1: OVERVIEW (Details, Guardian, Siblings, Authorised Pickups, Edit, PDFs)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentProfileOverviewTab(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    schoolStudents: List<StudentEntity>,
    entityLookup: EntityLookup,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    isHindi: Boolean,
    onEditStudent: () -> Unit
) {
    val siblings = remember(student, schoolStudents) {
        StudentRegisterEngine.findSiblingsForStudent(student, schoolStudents)
    }
    val authorizedPickups = remember(student, stuDocKey, schoolDocId, uiState.authorizedPickups) {
        uiState.authorizedPickups.filter { p ->
            p.schoolId == schoolDocId && (
                p.studentId == stuDocKey ||
                    p.studentId == student.id.toString() ||
                    (student.admNo.isNotBlank() && p.studentAdmNo.equals(student.admNo, ignoreCase = true))
                )
        }
    }
    var showAllSiblings by rememberSaveable { mutableStateOf(false) }
    var showAllPickups by rememberSaveable { mutableStateOf(false) }
    var showStudentIdCardPreview by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val whatsAppController = rememberWhatsAppShareController(uiState, viewModel)

    if (showStudentIdCardPreview && uiState.isOwner) {
        val activeSchool = uiState.schoolById(student.schoolId) ?: uiState.activeSchool
        val resolvedSigs = remember(uiState.schoolSignatures, schoolDocId, uiState.schoolSignaturePrintConfigs) {
            uiState.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.ID_CARD,
                documentDateIso = LeaveSubDateUtils.todayIso(),
                schoolDocId = schoolDocId,
                decodeBitmaps = true
            )
        }
        IdCardBatchPreviewAndGenerateDialog(
            school = activeSchool,
            schoolKey = schoolDocId.ifBlank { activeSchool.id.toString() },
            session = student.session.ifBlank { uiState.filter.session },
            subjects = listOf(IdCardSubjectData.fromStudent(student, defaultSession = uiState.filter.session)),
            signatures = resolvedSigs,
            offlinePrefs = offlinePrefs,
            isOwner = uiState.isOwner,
            isHindi = isHindi,
            whatsAppController = whatsAppController,
            batchScopeTitle = student.name,
            onDismiss = { showStudentIdCardPreview = false }
        )
    }

    val bottomPadding = rememberScrollBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding)
            .testTag("profile_overview_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary action buttons: Edit Student (if canEditStudentRegister) + PDF actions
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.canEditStudentRegister) {
                GlassButton(
                    text = suiteUiStr(isHindi, "छात्र संपादित करें", "Edit student"),
                    onClick = onEditStudent,
                    leadingIcon = Icons.Default.Edit,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("profile_edit_student_btn")
                )
            }
            if (uiState.canViewStudentRegister || uiState.canView(AppModule.STUDENTS)) {
                GlassButton(
                    text = suiteUiStr(isHindi, "प्रवेश फॉर्म PDF", "Admission Form PDF"),
                    onClick = { viewModel?.generateStudentAdmissionFormPdf(student) },
                    leadingIcon = Icons.Default.Description,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_admission_pdf_btn")
                )
                if (uiState.isOwner) {
                    GlassButton(
                        text = suiteUiStr(isHindi, "आईडी कार्ड PDF", "ID Card PDF"),
                        onClick = { showStudentIdCardPreview = true },
                        leadingIcon = Icons.Default.Badge,
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier.testTag("profile_id_card_pdf_btn")
                    )
                }
            }
        }

        // Student & Guardian Details Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_overview_details_card")
        ) {
            SectionHeader(
                title = suiteUiStr(isHindi, "छात्र व अभिभावक विवरण", "Student & Guardian Details")
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "प्रवेश संख्या", "Admission No."),
                value = student.admNo.ifBlank { "—" }
            )
            val resolvedClass = entityLookup.resolveClassForStudent(student)
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "कक्षा व सेक्शन", "Class & Section"),
                value = "${resolvedClass.classSectionCompact} (Roll ${student.rollNo})"
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "शैक्षणिक सत्र", "Academic Session"),
                value = student.session
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "जन्म तिथि", "Date of Birth"),
                value = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(student.dob, isHindi).ifBlank { "—" }
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "पिता का नाम", "Father's Name"),
                value = student.fatherName.ifBlank { "—" }
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "माता का नाम", "Mother's Name"),
                value = student.motherName.ifBlank { "—" }
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "मोबाइल नंबर", "Primary Mobile"),
                value = student.mobile.ifBlank { "—" }
            )
            if (student.secondMobile.isNotBlank()) {
                ProfileKeyValueRow(
                    label = suiteUiStr(isHindi, "दूसरा मोबाइल", "Second Mobile"),
                    value = student.secondMobile
                )
            }
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "पता", "Address"),
                value = student.address.ifBlank { "—" }
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "प्रवेश तिथि", "Admission Date"),
                value = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(student.admissionDate, isHindi).ifBlank { "—" }
            )
            if (student.previousSchool.isNotBlank()) {
                ProfileKeyValueRow(
                    label = suiteUiStr(isHindi, "पिछला स्कूल", "Previous School"),
                    value = student.previousSchool
                )
            }
            val isStudentActive = com.example.domain.StudentLifecycle.isActive(
                student = student,
                studentDocId = stuDocKey,
                certificates = uiState.schoolCertificates,
                schoolDocId = schoolDocId
            )
            if (!isStudentActive) {
                ProfileKeyValueRow(
                    label = suiteUiStr(isHindi, "छोड़ने की तिथि / कारण", "Left Date / Reason"),
                    value = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(student.leftDate, isHindi).ifBlank { "—" }} • ${student.leftReason.ifBlank { "—" }}"
                )
                if (student.leftTcNumber.isNotBlank()) {
                    ProfileKeyValueRow(
                        label = suiteUiStr(isHindi, "TC संख्या", "TC Number"),
                        value = student.leftTcNumber
                    )
                }
            }
            val transportHistory = remember(student.transportHistorySnapshot) {
                com.example.domain.StudentLifecycle.TransportHistorySnapshot.fromStorageString(student.transportHistorySnapshot)
            }
            if (transportHistory != null && transportHistory.hasRouteOrFare) {
                val perMonthUnit = suiteUiStr(isHindi, "/माह", "/mo")
                val defaultRouteName = suiteUiStr(isHindi, "रूट", "Route")
                ProfileKeyValueRow(
                    label = suiteUiStr(isHindi, "पूर्व परिवहन इतिहास", "Previous Transport History"),
                    value = "${transportHistory.routeName.ifBlank { defaultRouteName }} (${transportHistory.stopName.ifBlank { "—" }}) • ${transportHistory.monthRangeLabel()} • ${formatIndianRupees(transportHistory.monthlyAmount)}$perMonthUnit"
                )
            }
            val leavingHistory = remember(student.leavingHistoryJson) {
                com.example.domain.StudentLifecycle.parseLeavingHistory(student.leavingHistoryJson)
            }
            if (leavingHistory.isNotEmpty()) {
                ProfileKeyValueRow(
                    label = suiteUiStr(isHindi, "प्रवेश / छोड़ने का इतिहास", "Leaving & Re-admission History"),
                    value = leavingHistory.joinToString("\n") { ev ->
                        val tcTag = if (ev.tcNumber.isNotBlank()) " (${ev.tcNumber})" else ""
                        "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(ev.dateIso, isHindi)} • ${ev.eventType}$tcTag — ${ev.reason}"
                    }
                )
            }
        }

        // Parent App Guardian Linking Card (TASK C1)
        StudentProfileParentAppCard(
            student = student,
            stuDocKey = stuDocKey,
            schoolDocId = schoolDocId,
            uiState = uiState,
            viewModel = viewModel,
            whatsAppController = whatsAppController,
            isHindi = isHindi
        )

        // Siblings Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_overview_siblings_card")
        ) {
            SectionHeader(
                title = suiteUiFmt(isHindi, "भाई-बहन ({0})", "Siblings ({0})", siblings.size)
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (siblings.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "इस सत्र में कोई भाई-बहन लिंक नहीं है।", "No linked siblings found in this session."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visibleSiblings = if (showAllSiblings) siblings else siblings.take(5)
                visibleSiblings.forEach { sib ->
                    val sibClass = entityLookup.resolveClassForStudent(sib)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sib.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = suiteUiFmt(
                                    isHindi,
                                    "कक्षा {0} • रोल {1} • प्रवेश {2}",
                                    "Class {0} • Roll {1} • Adm {2}",
                                    sibClass.classSectionCompact,
                                    sib.rollNo,
                                    sib.admNo.ifBlank { "—" }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (siblings.size > 5) {
                    GlassButton(
                        text = if (showAllSiblings) {
                            suiteUiStr(isHindi, "कम दिखाएँ", "Show less")
                        } else {
                            suiteUiFmt(isHindi, "सभी देखें ({0})", "See all ({0})", siblings.size)
                        },
                        onClick = { showAllSiblings = !showAllSiblings },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("profile_siblings_see_all_btn")
                    )
                }
            }
        }

        // Authorised Pickups Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_overview_pickups_card")
        ) {
            SectionHeader(
                title = suiteUiFmt(isHindi, "अधिकृत पिकअप व्यक्ति ({0})", "Authorised Pickups ({0})", authorizedPickups.size)
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (authorizedPickups.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "कोई अधिकृत पिकअप व्यक्ति दर्ज नहीं है।", "No authorised pickup persons added yet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visiblePickups = if (showAllPickups) authorizedPickups else authorizedPickups.take(5)
                visiblePickups.forEach { pickup ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pickup.personName} (${pickup.relation})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pickup.active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (pickup.mobile.isNotBlank()) {
                                Text(
                                    text = pickup.mobile,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!pickup.active) {
                                val closedWhen = com.example.domain.StudentLifecycle.formatChipDate(pickup.closedDateIso)
                                val label = if (isHindi) {
                                    "बंद" + if (closedWhen.isNotBlank()) " · $closedWhen" else ""
                                } else {
                                    "Closed" + if (closedWhen.isNotBlank()) " · $closedWhen" else ""
                                }
                                Text(
                                    text = label + if (pickup.closedReason.isNotBlank()) " (${pickup.closedReason})" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
                if (authorizedPickups.size > 5) {
                    GlassButton(
                        text = if (showAllPickups) {
                            suiteUiStr(isHindi, "कम दिखाएँ", "Show less")
                        } else {
                            suiteUiFmt(isHindi, "सभी देखें ({0})", "See all ({0})", authorizedPickups.size)
                        },
                        onClick = { showAllPickups = !showAllPickups },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("profile_pickups_see_all_btn")
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 3: ATTENDANCE (Current Month, Term Summary, Last 5 Daily Entries)
// =============================================================================
@Composable
internal fun StudentProfileAttendanceTab(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    currentMonthSummary: StudentRangeAttendanceSummaryRow?,
    currentMonthMarkedDays: Int,
    uiState: SchoolUiState,
    isHindi: Boolean,
    onOpenAttendanceSheet: () -> Unit
) {
    val appColors = AppTheme.colors
    val term1Comp = remember(student.id, uiState.studentAttendanceSheets, uiState.schoolCalendars, uiState.allTermInfos) {
        uiState.computeStudentTermAttendance(student.id, 1)
    }
    val term2Comp = remember(student.id, uiState.studentAttendanceSheets, uiState.schoolCalendars, uiState.allTermInfos) {
        uiState.computeStudentTermAttendance(student.id, 2)
    }
    val term1Eff = remember(student.id, term1Comp, uiState.allTermInfos) {
        uiState.effectiveTermAttendanceForStudent(student.id, 1)
    }
    val term2Eff = remember(student.id, term2Comp, uiState.allTermInfos) {
        uiState.effectiveTermAttendanceForStudent(student.id, 2)
    }

    val dailyHistory = remember(stuDocKey, student, schoolDocId, uiState.studentAttendanceSheets) {
        uiState.studentAttendanceSheets
            .filter { sheet ->
                sheet.schoolId == schoolDocId &&
                    sheet.session.equals(student.session, ignoreCase = true) &&
                    sheet.className.equals(student.className, ignoreCase = true) &&
                    sheet.section.equals(student.section.ifBlank { "A" }, ignoreCase = true)
            }
            .mapNotNull { sheet ->
                val entry = sheet.entries[stuDocKey] ?: sheet.entries[student.id.toString()]
                if (entry != null) sheet.date to entry else null
            }
            .sortedByDescending { it.first }
    }

    var showAllDailyEntries by rememberSaveable { mutableStateOf(false) }

    val bottomPadding = rememberScrollBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding)
            .testTag("profile_attendance_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassButton(
            text = suiteUiStr(isHindi, "उपस्थिति रजिस्टर खोलें", "Open Attendance Sheet"),
            onClick = onOpenAttendanceSheet,
            leadingIcon = Icons.Default.FactCheck,
            variant = GlassButtonVariant.Primary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_open_attendance_btn")
        )

        // Current Month Summary Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_attendance_month_card")
        ) {
            SectionHeader(
                title = suiteUiStr(isHindi, "इस माह की उपस्थिति", "This Month Summary")
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (currentMonthSummary == null || currentMonthMarkedDays == 0) {
                Text(
                    text = suiteUiStr(isHindi, "इस माह में अभी कोई दैनिक उपस्थिति दर्ज नहीं है।", "No daily attendance marked for this month yet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val pctFloat = (currentMonthSummary.attendancePercent / 100.0).toFloat()
                val ringTone = when {
                    currentMonthSummary.attendancePercent >= 75.0 -> StatusTone.SUCCESS
                    currentMonthSummary.attendancePercent >= 60.0 -> StatusTone.WARNING
                    else -> StatusTone.ERROR
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProgressRing(
                        progress = pctFloat,
                        label = "${ReportCalculations.formatPercent(currentMonthSummary.attendancePercent)}%",
                        subLabel = p10Label(isHindi, "माह", "Month"),
                        tone = ringTone,
                        size = 76.dp,
                        isHindi = isHindi,
                        modifier = Modifier.testTag("profile_attendance_month_ring")
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ProfileKeyValueRow(
                            label = suiteUiStr(isHindi, "उपस्थिति प्रतिशत", "Attendance %"),
                            value = "${ReportCalculations.formatPercent(currentMonthSummary.attendancePercent)}% ($currentMonthMarkedDays/${currentMonthSummary.totalWorkingDays} days)"
                        )
                        ProfileKeyValueRow(
                            label = suiteUiStr(isHindi, "उपस्थित व देर से", "Present / Late"),
                            value = "${currentMonthSummary.presentCount} P • ${currentMonthSummary.lateCount} L"
                        )
                        ProfileKeyValueRow(
                            label = suiteUiStr(isHindi, "अनुपस्थित / अर्ध-दिवस / छुट्टी", "Absent / Half-day / Leave"),
                            value = "${currentMonthSummary.absentCount} A • ${currentMonthSummary.halfDayCount} HD • ${currentMonthSummary.leaveCount} LV"
                        )
                    }
                }
            }
        }

        // Term-I & Term-II Report Card Attendance
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_attendance_terms_card")
        ) {
            SectionHeader(
                title = suiteUiStr(isHindi, "टर्म-I व टर्म-II उपस्थिति सारांश", "Term Attendance Summary")
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "टर्म-I", "Term-I"),
                value = suiteUiFmt(isHindi, "{0} / {1} दिन", "{0} / {1} days", term1Eff.daysPresent, term1Eff.workingDays) +
                    if (term1Eff.isManual) suiteUiStr(isHindi, " (मैनुअल)", " (Manual)") else ""
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "टर्म-II", "Term-II"),
                value = suiteUiFmt(isHindi, "{0} / {1} दिन", "{0} / {1} days", term2Eff.daysPresent, term2Eff.workingDays) +
                    if (term2Eff.isManual) suiteUiStr(isHindi, " (मैनुअल)", " (Manual)") else ""
            )
        }

        // Last 5 Daily Entries with See All toggle
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_attendance_recent_card")
        ) {
            SectionHeader(
                title = suiteUiFmt(isHindi, "हाल की दैनिक उपस्थिति ({0})", "Recent Daily Attendance ({0})", dailyHistory.size)
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (dailyHistory.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "इस सत्र में कोई दैनिक उपस्थिति प्रविष्टि नहीं है।", "No daily attendance entries recorded yet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visibleEntries = if (showAllDailyEntries) dailyHistory else dailyHistory.take(5)
                visibleEntries.forEach { (dateIso, entry) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatIstDateDdMmmYyyy(dateIso),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (entry.reason.isNotBlank()) {
                                Text(
                                    text = entry.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "${entry.status.code} (${entry.status.label})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when (entry.status) {
                                StudentAttendanceStatus.PRESENT, StudentAttendanceStatus.LATE -> appColors.positiveAmount
                                StudentAttendanceStatus.ABSENT -> MaterialTheme.colorScheme.error
                                else -> appColors.warningMoneyDue
                            }
                        )
                    }
                }
                if (dailyHistory.size > 5) {
                    GlassButton(
                        text = if (showAllDailyEntries) {
                            suiteUiStr(isHindi, "कम दिखाएँ", "Show less")
                        } else {
                            suiteUiFmt(isHindi, "सभी देखें ({0})", "See all ({0})", dailyHistory.size)
                        },
                        onClick = { showAllDailyEntries = !showAllDailyEntries },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("profile_attendance_see_all_btn")
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 4: MARKS (Per-Exam Marks, Co-Scholastic, Open Report Card / Marks Entry)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentProfileMarksTab(
    student: StudentEntity,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    isHindi: Boolean,
    onOpenMarksEntry: () -> Unit,
    onOpenReportCard: () -> Unit,
    onOpenMarksheetRegister: () -> Unit = {}
) {
    val appColors = AppTheme.colors
    val context = LocalContext.current
    val subjects = remember(student.className, student.schoolId, uiState.schoolClasses, uiState.subjects) {
        uiState.subjectsForClass(student.className, student.schoolId)
    }
    val marksMap = remember(student.id, uiState.allMarks) {
        uiState.marksMapForStudent(student.id)
    }
    val passPercent = uiState.settings.passPercent
    val schDocId = uiState.schoolDocIdByLongId[student.schoolId] ?: uiState.activeSchoolDocId
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
    val gradingConfig = remember(uiState.activeOrgId, schDocId) {
        if (AcademicDepthFlags.isGradingStructureEnabled()) {
            offlinePrefs.loadAcademicGradingStructure(uiState.activeOrgId, schDocId).takeIf { it.enabled }
        } else null
    }
    val classGroupKey = remember(student.className, student.schoolId, uiState.classGroups, uiState.schoolClasses) {
        uiState.classGroupKeyForClass(student.className, student.schoolId)
    }
    var ownerWithholdOverride by remember(student.id) { mutableStateOf(false) }
    val withholdDecision = remember(uiState.activeOrgId, schDocId, student.id, uiState.feeReceipts, uiState.feeStructures, ownerWithholdOverride) {
        if (AcademicDepthFlags.isResultFeeWithholdEnabled()) {
            val policy = depthPrefs.loadResultFeeWithholdPolicy(uiState.activeOrgId, schDocId)
            val dueRs = uiState.computeStudentFeeAccount(student).totalRemainingDue
            ResultFeeWithholdEngine.evaluate(
                featureFlagEnabled = true,
                policy = policy,
                totalRemainingDueRs = dueRs,
                isOwnerOrAdmin = uiState.isAdmin,
                ownerOverrideActive = ownerWithholdOverride
            )
        } else null
    }
    val performance = remember(student.id, subjects, marksMap, passPercent, gradingConfig, classGroupKey) {
        ReportCalculations.calculateStudentPerformance(
            studentId = student.id,
            subjects = subjects,
            marksBySubjectAndKey = marksMap,
            passPercent = passPercent,
            gradingConfig = gradingConfig,
            classGroupKey = classGroupKey
        )
    }
    val ut1Report = remember(subjects, marksMap, passPercent, gradingConfig, classGroupKey) {
        ReportCalculations.calculateSingleExamReport(
            ExamType.UT1,
            subjects,
            marksMap,
            passPercent,
            gradingConfig = gradingConfig,
            classGroupKey = classGroupKey
        )
    }
    val ut2Report = remember(subjects, marksMap, passPercent, gradingConfig, classGroupKey) {
        ReportCalculations.calculateSingleExamReport(
            ExamType.UT2,
            subjects,
            marksMap,
            passPercent,
            gradingConfig = gradingConfig,
            classGroupKey = classGroupKey
        )
    }
    val coScholasticT1 = remember(student.id, uiState.allCoScholastic) {
        uiState.coScholasticMapForStudent(student.id, 1)
    }
    val coScholasticT2 = remember(student.id, uiState.allCoScholastic) {
        uiState.coScholasticMapForStudent(student.id, 2)
    }

    val latestIssuedMarksheet = remember(
        uiState.marksheetRegisters,
        student,
        uiState.studentDocIdByLongId
    ) {
        uiState.latestIssuedMarksheetForStudent(student)
    }
    val isMarksheetDrifted = remember(
        latestIssuedMarksheet,
        uiState.marksheetRegisters,
        uiState.allMarks,
        uiState.allStudents,
        uiState.schoolClasses,
        uiState.subjects,
        uiState.studentDocIdByLongId
    ) {
        latestIssuedMarksheet != null &&
            latestIssuedMarksheet.isIssued &&
            latestIssuedMarksheet.id in uiState.driftedMarksheetRecordIds()
    }

    var showAllSubjects by rememberSaveable { mutableStateOf(false) }
    var showIssueMarksheetDialog by remember { mutableStateOf(false) }
    var issueReportType by remember { mutableStateOf(ReportType.ANNUAL) }

    val bottomPadding = rememberScrollBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding)
            .testTag("profile_marks_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (withholdDecision?.isWithheld == true) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_marks_fee_withhold_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = appColors.warningMoneyDue
                    )
                    Text(
                        text = suiteUiStr(isHindi, withholdDecision.messageHi, withholdDecision.messageEn),
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.warningMoneyDue,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (withholdDecision.canOwnerOverride) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassChip(
                        label = suiteUiStr(isHindi, "मालिक ओवरराइड: परिणाम दिखाएँ", "Owner Override: Show Result"),
                        selected = false,
                        onClick = { ownerWithholdOverride = true },
                        modifier = Modifier.testTag("profile_marks_fee_override_btn")
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.canView(AppModule.REPORTS)) {
                GlassButton(
                    text = suiteUiStr(isHindi, "रिपोर्ट कार्ड खोलें", "Open Report Card"),
                    onClick = onOpenReportCard,
                    enabled = withholdDecision?.isWithheld != true,
                    leadingIcon = Icons.Default.Description,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("profile_open_report_card_btn")
                )
            }
            if (uiState.canView(AppModule.MARKS)) {
                GlassButton(
                    text = suiteUiStr(isHindi, "अंक प्रविष्टि खोलें", "Open Marks Entry"),
                    onClick = onOpenMarksEntry,
                    leadingIcon = Icons.Default.EditNote,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_open_marks_entry_btn")
                )
            }
            if (uiState.canAccessMarksheetRegister) {
                GlassButton(
                    text = p10Label(
                        isHindi,
                        stringResource(R.string.marksheet_issue_action),
                        stringResource(R.string.marksheet_issue_action_en)
                    ),
                    onClick = { showIssueMarksheetDialog = true },
                    leadingIcon = Icons.Default.Verified,
                    variant = if (uiState.canView(AppModule.REPORTS)) GlassButtonVariant.Secondary else GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("profile_issue_marksheet_btn")
                )
                GlassButton(
                    text = p10Label(
                        isHindi,
                        stringResource(R.string.marksheet_register_title),
                        stringResource(R.string.marksheet_register_title_en)
                    ),
                    onClick = onOpenMarksheetRegister,
                    leadingIcon = Icons.Default.Description,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_open_marksheet_register_btn")
                )
            }
        }

        if (uiState.canAccessMarksheetRegister && latestIssuedMarksheet != null) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_marksheet_status_card")
            ) {
                SectionHeader(
                    title = p10Label(isHindi, "जारी मार्कशीट रिकॉर्ड", "Issued Marksheet Status")
                )
                Spacer(modifier = Modifier.height(6.dp))
                ProfileKeyValueRow(
                    label = p10Label(isHindi, "नवीनतम सीरियल", "Latest Serial"),
                    value = "${latestIssuedMarksheet.serial} (${if (latestIssuedMarksheet.isCancelled) "Cancelled" else "Issued"} • ${latestIssuedMarksheet.examScopeKey})"
                )
                if (isMarksheetDrifted) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("profile_marksheet_drift_badge")
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = appColors.warningMoneyDue
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                stringResource(R.string.marksheet_marks_changed_badge),
                                stringResource(R.string.marksheet_marks_changed_badge_en)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = appColors.warningMoneyDue
                        )
                    }
                }
            }
        }

        // Per-Exam Summary Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_marks_exams_card")
        ) {
            SectionHeader(
                title = suiteUiStr(isHindi, "परीक्षावार परिणाम सारांश", "Per-Exam Performance Summary")
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProfileKeyValueRow(
                label = suiteUiFmt(isHindi, "UT-1 (अधिकतम {0})", "UT-1 (Max {0})", ut1Report.totalMax),
                value = "${ReportCalculations.formatNumber(ut1Report.totalObtained)} / ${ut1Report.totalMax} (${ReportCalculations.formatPercent(ut1Report.percentage)}% • ${ut1Report.grade})"
            )
            ProfileKeyValueRow(
                label = suiteUiFmt(isHindi, "टर्म-I / अर्धवार्षिक (अधिकतम {0})", "Term-I / Half-Yearly (Max {0})", performance.term1Max),
                value = "${ReportCalculations.formatNumber(performance.term1Total)} / ${performance.term1Max} (${ReportCalculations.formatPercent(performance.term1Percentage)}% • ${performance.term1Grade} • ${performance.term1Result.label})"
            )
            ProfileKeyValueRow(
                label = suiteUiFmt(isHindi, "UT-2 (अधिकतम {0})", "UT-2 (Max {0})", ut2Report.totalMax),
                value = "${ReportCalculations.formatNumber(ut2Report.totalObtained)} / ${ut2Report.totalMax} (${ReportCalculations.formatPercent(ut2Report.percentage)}% • ${ut2Report.grade})"
            )
            ProfileKeyValueRow(
                label = suiteUiFmt(isHindi, "टर्म-II / वार्षिक (अधिकतम {0})", "Term-II / Annual (Max {0})", performance.term2Max),
                value = "${ReportCalculations.formatNumber(performance.term2Total)} / ${performance.term2Max} (${ReportCalculations.formatPercent(performance.term2Percentage)}% • ${performance.term2Grade} • ${performance.term2Result.label})"
            )
            ProfileKeyValueRow(
                label = suiteUiStr(isHindi, "कुल वार्षिक परिणाम", "Overall Grand Total"),
                value = "${ReportCalculations.formatNumber(performance.overallTotal)} / ${performance.overallMax} (${ReportCalculations.formatPercent(performance.overallPercentage)}% • ${performance.overallGrade} • ${performance.overallResult.label})",
                highlightWarning = performance.overallResult == ResultStatus.FAIL
            )
        }

        // Subject-wise Marks Table (capped to 5 with See all)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_marks_subjects_card")
        ) {
            SectionHeader(
                title = suiteUiFmt(isHindi, "विषयवार अंक ({0})", "Subject-wise Marks ({0})", performance.subjects.size)
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (performance.subjects.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "इस कक्षा के लिए कोई विषय कॉन्फ़िगर नहीं है।", "No subjects configured for this class."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visibleSubjects = if (showAllSubjects) performance.subjects else performance.subjects.take(5)
                visibleSubjects.forEach { subj ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = subj.subjectName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = suiteUiFmt(
                                    isHindi,
                                    "टर्म-I: {0}/{1} ({2}) • टर्म-II: {3}/{4} ({5})",
                                    "Term-I: {0}/{1} ({2}) • Term-II: {3}/{4} ({5})",
                                    ReportCalculations.formatNumber(subj.t1Total),
                                    subj.t1Max,
                                    subj.t1Grade,
                                    ReportCalculations.formatNumber(subj.t2Total),
                                    subj.t2Max,
                                    subj.t2Grade
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${ReportCalculations.formatNumber(subj.grandTotal)}/${subj.grandMax} (${subj.grandGrade})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (performance.subjects.size > 5) {
                    GlassButton(
                        text = if (showAllSubjects) {
                            suiteUiStr(isHindi, "कम दिखाएँ", "Show less")
                        } else {
                            suiteUiFmt(isHindi, "सभी विषय देखें ({0})", "See all ({0})", performance.subjects.size)
                        },
                        onClick = { showAllSubjects = !showAllSubjects },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("profile_marks_see_all_subjects_btn")
                    )
                }
            }
        }

        // Co-Scholastic Grades
        if (coScholasticT1.isNotEmpty() || coScholasticT2.isNotEmpty()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_marks_coscholastic_card")
            ) {
                SectionHeader(
                    title = suiteUiStr(isHindi, "सह-शैक्षिक ग्रेड", "Co-Scholastic Grades")
                )
                Spacer(modifier = Modifier.height(6.dp))
                CoScholasticArea.entries.forEach { area ->
                    val g1 = coScholasticT1[area.code].orEmpty().ifBlank { "—" }
                    val g2 = coScholasticT2[area.code].orEmpty().ifBlank { "—" }
                    ProfileKeyValueRow(
                        label = area.shortLabel,
                        value = "T1: $g1 • T2: $g2"
                    )
                }
            }
        }
    }

    if (showIssueMarksheetDialog && uiState.canAccessMarksheetRegister) {
        GlassDialog(
            onDismissRequest = { showIssueMarksheetDialog = false },
            title = p10Label(
                isHindi,
                stringResource(R.string.marksheet_issue_confirm_title),
                stringResource(R.string.marksheet_issue_confirm_title_en)
            ),
            subtitle = suiteUiFmt(isHindi, "{0} • कक्षा {1}-{2}", "{0} • Class {1}-{2}", student.name, student.className, student.section),
            icon = Icons.Default.Verified,
            confirmLabel = p10Label(
                isHindi,
                stringResource(R.string.marksheet_issue_action),
                stringResource(R.string.marksheet_issue_action_en)
            ),
            onConfirm = {
                showIssueMarksheetDialog = false
                viewModel?.issueMarksheetForStudent(student, issueReportType)
            },
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
            onDismiss = { showIssueMarksheetDialog = false },
            confirmTestTag = "profile_issue_marksheet_confirm_btn",
            dismissTestTag = "profile_issue_marksheet_cancel_btn"
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_issue_confirm_body),
                    stringResource(R.string.marksheet_issue_confirm_body_en)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = appColors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportType.entries.forEach { rt ->
                    GlassChip(
                        label = when (rt) {
                            ReportType.UT1 -> "UT-1"
                            ReportType.UT2 -> "UT-2"
                            ReportType.HALF_YEARLY -> suiteUiStr(isHindi, "अर्धवार्षिक", "Half-Yearly")
                            ReportType.ANNUAL -> suiteUiStr(isHindi, "वार्षिक", "Annual")
                        },
                        selected = issueReportType == rt,
                        onClick = { issueReportType = rt },
                        modifier = Modifier.testTag("profile_issue_type_${rt.name.lowercase()}")
                    )
                }
            }
        }
    }
}
