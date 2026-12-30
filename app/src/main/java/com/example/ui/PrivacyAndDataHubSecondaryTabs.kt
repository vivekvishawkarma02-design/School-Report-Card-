package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.example.ui.designsystem.GlassTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DataPrincipalRequestStatus
import com.example.domain.DataPrincipalRequestType
import com.example.domain.DataRequestEngine
import com.example.domain.IncidentLogRecord
import com.example.domain.IncidentLogValidator
import com.example.domain.IncidentStatus
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.RetentionCategory
import com.example.domain.RetentionEvaluator
import com.example.domain.RetentionRuleEntry
import com.example.domain.RetentionRuleMode
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.theme.AppTheme
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusChip
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.util.PdfExportHelper

// =============================================================================
// TAB 2 — DATA-PRINCIPAL REQUESTS & DATA COPY DEEP LINKS
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DataPrincipalRequestsHubTab(
    uiState: SchoolUiState,
    profile: SchoolPrivacyProfile,
    requests: List<DataPrincipalRequestRecord>,
    students: List<StudentEntity>,
    todayIso: String,
    isHi: Boolean,
    viewModel: SchoolViewModel?,
    onOpenStudentCorrection: (StudentEntity) -> Unit,
    onOpenErasureForStudent: (StudentEntity) -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    var filterMode by remember { mutableStateOf("OPEN") } // OPEN | OVERDUE | ALL
    var editingRequest by remember { mutableStateOf<DataPrincipalRequestRecord?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filtered = remember(requests, filterMode, todayIso) {
        when (filterMode) {
            "OVERDUE" -> requests.filter { DataRequestEngine.isOverdue(it, todayIso) }
            "OPEN" -> requests.filter { !it.status.isClosed }
            else -> requests
        }
    }

    val bottomClearance = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_requests_tab_list"),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 12.dp,
            bottom = bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(
                        label = suiteUiStr(isHi, "खुले", "Open"),
                        selected = filterMode == "OPEN",
                        onClick = { filterMode = "OPEN" }
                    )
                    GlassChip(
                        label = suiteUiStr(isHi, "अतिदेय", "Overdue"),
                        selected = filterMode == "OVERDUE",
                        onClick = { filterMode = "OVERDUE" }
                    )
                    GlassChip(
                        label = suiteUiStr(isHi, "सभी", "All"),
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" }
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("privacy_log_request_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(suiteUiStr(isHi, "अनुरोध दर्ज करें", "Log Request"))
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    title = suiteUiStr(isHi, "कोई अनुरोध नहीं मिला", "No requests found"),
                    message = suiteUiStr(isHi, "इस फ़िल्टर में कोई डेटा-प्रिंसिपल अनुरोध नहीं है।", "No data-principal requests in this filter.")
                )
            }
        } else {
            items(filtered, key = { it.id }) { req ->
                val isOverdue = DataRequestEngine.isOverdue(req, todayIso)
                val studentObj = students.firstOrNull {
                    (uiState.studentDocIdByLongId[it.id] ?: it.id.toString()) == req.studentId
                }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (suiteUiStr(isHi, req.type.labelHi, req.type.labelEn)) +
                                    if (req.studentDisplayName.isNotBlank()) " — ${req.studentDisplayName}" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusChip(
                                text = suiteUiStr(isHi, req.status.labelHi, req.status.labelEn),
                                tone = when (req.status) {
                                    DataPrincipalRequestStatus.DONE -> StatusMessageTone.SUCCESS
                                    DataPrincipalRequestStatus.REJECTED -> StatusMessageTone.NEUTRAL
                                    DataPrincipalRequestStatus.IN_PROGRESS -> StatusMessageTone.INFO
                                    DataPrincipalRequestStatus.OPEN -> StatusMessageTone.WARNING
                                }
                            )
                        }
                        if (isOverdue) {
                            val dueDisplay = formatIstDateDdMmmYyyy(req.dueDateIso)
                            StatusChip(
                                text = suiteUiFmt(isHi, "अतिदेय (नियत तिथि: {0})", "Overdue (Due: {0})", dueDisplay),
                                tone = StatusMessageTone.DANGER,
                                leadingIcon = Icons.Default.Warning
                            )
                        }
                        val relationLabel = req.requestedByRelation.ifBlank {
                            suiteUiStr(isHi, "अभिभावक", "Guardian")
                        }
                        val receivedDisplay = formatIstDateDdMmmYyyy(req.receivedDateIso)
                        val dueSuffix = if (req.dueDateIso.isNotBlank()) {
                            " • ${suiteUiStr(isHi, "नियत", "Due")}: ${formatIstDateDdMmmYyyy(req.dueDateIso)}"
                        } else ""
                        Text(
                            text = "${req.requestedByName} ($relationLabel) • $receivedDisplay$dueSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        if (req.details.isNotBlank()) {
                            Text(text = req.details, style = MaterialTheme.typography.bodySmall)
                        }
                        if (req.resolutionNote.isNotBlank()) {
                            Text(
                                text = (suiteUiStr(isHi, "समाधान: ", "Resolution: ")) + req.resolutionNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingRequest = req },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(suiteUiStr(isHi, "स्थिति बदलें", "Update Status"))
                            }
                            if (studentObj != null) {
                                when (req.type) {
                                    DataPrincipalRequestType.ACCESS_COPY -> {
                                        Button(
                                            onClick = {
                                                viewModel?.exportStudentDataCopy(studentObj, includePhoto = false) { pdf, json ->
                                                    if (pdf != null) {
                                                        PdfExportHelper.shareFile(context, pdf, "application/pdf", "Student Data Copy (PDF)")
                                                    } else if (json != null) {
                                                        PdfExportHelper.shareFile(context, json, "application/json", "Student Data Copy (JSON)")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(suiteUiStr(isHi, "डेटा-प्रति निर्यात", "Export Data Copy"))
                                        }
                                    }
                                    DataPrincipalRequestType.CORRECTION -> {
                                        Button(
                                            onClick = { onOpenStudentCorrection(studentObj) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(suiteUiStr(isHi, "छात्र प्रोफ़ाइल सुधारें", "Open Profile to Edit"))
                                        }
                                    }
                                    DataPrincipalRequestType.ERASURE -> {
                                        if (uiState.isOwner) {
                                            Button(
                                                onClick = { onOpenErasureForStudent(studentObj) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(suiteUiStr(isHi, "विलोपन समीक्षा", "Review & Erase"))
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingRequest != null) {
        DataRequestEditorDialog(
            initial = editingRequest ?: DataPrincipalRequestRecord(
                schoolId = uiState.activeSchoolDocId,
                receivedDateIso = todayIso,
                dueDateIso = DataRequestEngine.computeDueDateIso(todayIso, profile.responseTimePromiseDays)
            ),
            students = students,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            isHi = isHi,
            onDismiss = {
                showCreateDialog = false
                editingRequest = null
            },
            onSave = { rec ->
                viewModel?.saveDataPrincipalRequest(rec) { ok, _ ->
                    if (ok) {
                        showCreateDialog = false
                        editingRequest = null
                    }
                }
            }
        )
    }
}

// =============================================================================
// TAB 3 — RETENTION SETTINGS (ALL OFF BY DEFAULT) & OWNER-ONLY ERASURE
// =============================================================================

@Composable
internal fun RetentionAndErasureHubTab(
    uiState: SchoolUiState,
    retention: SchoolRetentionSettings,
    todayIso: String,
    isHi: Boolean,
    onSaveRetention: (SchoolRetentionSettings) -> Unit,
    onOpenErasureWizard: (StudentEntity?) -> Unit
) {
    val colors = AppTheme.colors
    var draftRules by remember(retention) {
        mutableStateOf(
            RetentionCategory.entries.associate { cat -> cat.id to retention.ruleFor(cat) }
        )
    }

    val activeSchoolStudents = remember(uiState.allStudents, uiState.activeSchool.id) {
        uiState.allStudents.filter { it.schoolId == uiState.activeSchool.id }
    }
    val flaggedLeftStudents = remember(activeSchoolStudents, uiState.studentDocIdByLongId, uiState.schoolCertificates, uiState.activeSchoolDocId, retention, todayIso) {
        RetentionEvaluator.findFlaggedLeftStudents(
            students = activeSchoolStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            certificates = uiState.schoolCertificates,
            schoolDocId = uiState.activeSchoolDocId,
            retentionSettings = retention,
            todayIso = todayIso
        )
    }

    val bottomClearance = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_retention_tab_list"),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 12.dp,
            bottom = bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                title = suiteUiStr(isHi, "कुछ भी अपने-आप नहीं हटता", "Nothing Auto-Deletes"),
                message = suiteUiStr(isHi, "सभी श्रेणियाँ डिफ़ॉल्ट रूप से 'सुरक्षित रखें (बंद)' पर हैं। कोई भी नियम चालू करने पर केवल विद्यालय छोड़ चुके छात्र समीक्षा सूची में दिखेंगे; वास्तविक विलोपन केवल संस्था स्वामी ही कर सकते हैं।", "Every category defaults to Keep (OFF). Turning a rule on only flags LEFT students for manual review — deletion/anonymisation is strictly Owner-only.")
            )
        }

        items(RetentionCategory.entries, key = { it.id }) { cat ->
            val rule = draftRules[cat.id] ?: RetentionRuleEntry(cat.id)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = suiteUiStr(isHi, cat.labelHi, cat.labelEn),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = rule.mode == RetentionRuleMode.FLAG_AFTER_YEARS,
                            onCheckedChange = { enabled ->
                                val updated = if (enabled) {
                                    rule.copy(mode = RetentionRuleMode.FLAG_AFTER_YEARS)
                                } else {
                                    rule.copy(mode = RetentionRuleMode.KEEP, years = 0)
                                }
                                draftRules = draftRules + (cat.id to updated)
                            },
                            modifier = Modifier.testTag("retention_switch_${cat.id}")
                        )
                    }
                    if (cat.isFeeOrAccountsRelated) {
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            message = suiteUiStr(isHi, PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_HI, PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_EN)
                        )
                    }
                    if (cat == RetentionCategory.DRIVER_APP_LINK_DATA) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = suiteUiStr(
                                isHi,
                                "कोई GPS इतिहास सहेजा नहीं जाता: busLive केवल चालू यात्रा का वर्तमान स्थान रखता है। दैनिक बोर्डिंग मार्क (childBusStatus) और ट्रिप सारांश (busTrips — केवल गिनती व स्टॉप समय, कोई निर्देशांक नहीं) लगभग 8 दिन (अधिकतम 10 दिन) बाद Firestore TTL से स्वतः हटते हैं। छात्र छोड़ने/आर्काइव/विलोपन पर busSummaries.childKeys व busViewers तुरंत अपडेट होते हैं। कृपया अपने वकील/CA से अनुमोदन कराएँ।",
                                "No GPS location history is stored: busLive holds only the current trip's latest coordinate. Daily boarding marks (childBusStatus) and trip summaries (busTrips — counts and stop timestamps only, zero coordinates) auto-expire after ~8 days (max 10 days) via Firestore TTL. Student leave/archive/erasure revokes busSummaries.childKeys and busViewers immediately. Have your lawyer/CA approve this retention note."
                            ),
                            modifier = Modifier.testTag("retention_driver_live_bus_note")
                        )
                    }
                    if (rule.mode == RetentionRuleMode.FLAG_AFTER_YEARS) {
                        GlassTextField(
                            value = if (rule.years > 0) rule.years.toString() else "",
                            onValueChange = { raw ->
                                val yrs = raw.filter(Char::isDigit).take(2).toIntOrNull()?.coerceIn(0, 50) ?: 0
                                draftRules = draftRules + (cat.id to rule.copy(years = yrs))
                            },
                            label = suiteUiStr(isHi, "छात्र छोड़ने के कितने वर्ष बाद समीक्षा हेतु चिह्नित करें? (स्कूल द्वारा तय)", "Flag for review after N years of leaving (school-set, no default)"),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = suiteUiStr(isHi, "स्थिति: सुरक्षित रखें (कोई स्वचालित चिह्नांकन नहीं)", "Mode: Keep indefinitely (OFF)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSaveRetention(retention.copy(rulesByCategoryId = draftRules))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("privacy_save_retention_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(suiteUiStr(isHi, "नियम सहेजें", "Save Retention Rules"))
            }
        }

        if (uiState.isOwner) {
            item {
                Button(
                    onClick = { onOpenErasureWizard(null) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.negativeAmount,
                        contentColor = colors.onNegativeAmount
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("privacy_open_erasure_wizard_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(suiteUiStr(isHi, "समीक्षा व विलोपन (स्वामी)", "Review & Erase (Owner)"))
                }
            }
        }

        item {
            Text(
                text = com.example.domain.i18n.suiteUiFmt(
                    isHi,
                    "समीक्षा हेतु चिह्नित पुराने छात्र ({0})",
                    "Flagged Former Students for Review ({0})",
                    flaggedLeftStudents.size
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (flaggedLeftStudents.isEmpty()) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.NEUTRAL,
                    message = suiteUiStr(isHi, "वर्तमान नियमों के अनुसार कोई छात्र समीक्षा हेतु चिह्नित नहीं है।", "No former students are currently flagged under your saved rules.")
                )
            }
        } else {
            items(flaggedLeftStudents, key = { it.studentDocId }) { item ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.student.name} (${item.student.className})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = (suiteUiStr(isHi, "छोड़ने की तिथि: ", "Left: ")) + formatIstDateDdMmmYyyy(item.leftDateIso) +
                                    " • " + item.flaggedCategories.joinToString(", ") { suiteUiStr(isHi, it.labelHi, it.labelEn) },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        if (uiState.isOwner) {
                            OutlinedButton(
                                onClick = { onOpenErasureWizard(item.student) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(suiteUiStr(isHi, "समीक्षा करें", "Review"))
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// TAB 4 — INCIDENT / BREACH LOG & EDITABLE GUIDANCE
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IncidentLogHubTab(
    uiState: SchoolUiState,
    profile: SchoolPrivacyProfile,
    incidents: List<IncidentLogRecord>,
    todayIso: String,
    isHi: Boolean,
    viewModel: SchoolViewModel?
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    var showGuidanceEditDialog by remember { mutableStateOf(false) }
    var editingIncident by remember { mutableStateOf<IncidentLogRecord?>(null) }
    var showCreateIncidentDialog by remember { mutableStateOf(false) }

    val bottomClearance = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_incidents_tab_list"),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 12.dp,
            bottom = bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = colors.primaryAccent)
                            Text(
                                text = suiteUiStr(isHi, "यदि कुछ गलत हो जाए (मार्गदर्शन)", "If Something Goes Wrong (Guidance)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = { showGuidanceEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = suiteUiStr(isHi, "संपादित करें", "Edit guidance"))
                        }
                    }
                    Text(
                        text = profile.effectiveIncidentGuidance(isHi),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (profile.hasGrievanceContact) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = (suiteUiStr(isHi, "शिकायत अधिकारी: ", "Grievance Officer: ")) +
                                listOf(profile.grievanceOfficerName, profile.grievanceOfficerPhone, profile.grievanceOfficerEmail)
                                    .filter { it.isNotBlank() }.joinToString(" • ")
                        )
                    }
                    Text(
                        text = suiteUiStr(isHi, PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_HI, PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showCreateIncidentDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("privacy_log_incident_button")
                ) {
                    Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(suiteUiStr(isHi, "घटना दर्ज करें", "Log Incident"))
                }
                OutlinedButton(
                    onClick = {
                        viewModel?.exportIncidentLogPdf { f ->
                            if (f != null) PdfExportHelper.shareFile(context, f, "application/pdf", "Incident Log PDF")
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("privacy_export_incidents_pdf_button")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(suiteUiStr(isHi, "घटना लॉग PDF", "Export Incident PDF"))
                }
            }
        }

        if (incidents.isEmpty()) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.SUCCESS,
                    message = suiteUiStr(isHi, "अभी कोई डेटा घटना दर्ज नहीं है।", "No data/privacy incidents logged.")
                )
            }
        } else {
            items(incidents, key = { it.id }) { inc ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatIstDateDdMmmYyyy(inc.discoveredDateIso)} • ~${inc.approxStudentCount} " + suiteUiStr(isHi, "छात्र", "student(s)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusChip(
                                text = suiteUiStr(isHi, inc.status.labelHi, inc.status.labelEn),
                                tone = when (inc.status) {
                                    IncidentStatus.OPEN -> StatusMessageTone.DANGER
                                    IncidentStatus.CONTAINED -> StatusMessageTone.WARNING
                                    IncidentStatus.CLOSED -> StatusMessageTone.SUCCESS
                                }
                            )
                        }
                        Text(text = inc.whatHappened, style = MaterialTheme.typography.bodySmall)
                        if (inc.containmentSteps.isNotBlank()) {
                            Text(
                                text = (suiteUiStr(isHi, "रोकथाम: ", "Containment: ")) + inc.containmentSteps,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        val yesLabel = suiteUiStr(isHi, "हाँ", "Yes")
                        val noLabel = suiteUiStr(isHi, "नहीं", "No")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusChip(
                                text = (suiteUiStr(isHi, "प्राधिकरण सूचित: ", "Authority notified: ")) +
                                    if (inc.reportedToAuthority) formatIstDateDdMmmYyyy(inc.authorityReportedDateIso).ifBlank { yesLabel } else noLabel,
                                tone = if (inc.reportedToAuthority) StatusMessageTone.INFO else StatusMessageTone.NEUTRAL
                            )
                            StatusChip(
                                text = (suiteUiStr(isHi, "अभिभावक सूचित: ", "Parents notified: ")) +
                                    if (inc.reportedToParents) formatIstDateDdMmmYyyy(inc.parentsReportedDateIso).ifBlank { yesLabel } else noLabel,
                                tone = if (inc.reportedToParents) StatusMessageTone.INFO else StatusMessageTone.NEUTRAL
                            )
                        }
                        OutlinedButton(
                            onClick = { editingIncident = inc },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(suiteUiStr(isHi, "अपडेट करें", "Edit / Update"))
                        }
                    }
                }
            }
        }
    }

    if (showGuidanceEditDialog) {
        EditIncidentGuidanceDialog(
            initialGuidance = profile.effectiveIncidentGuidance(isHi),
            isHi = isHi,
            onDismiss = { showGuidanceEditDialog = false },
            onSave = { updatedGuidance ->
                viewModel?.saveSchoolPrivacyProfile(profile.copy(incidentGuidanceText = updatedGuidance))
                showGuidanceEditDialog = false
            }
        )
    }

    if (showCreateIncidentDialog || editingIncident != null) {
        IncidentLogEditorDialog(
            initial = editingIncident ?: IncidentLogRecord(
                schoolId = uiState.activeSchoolDocId,
                discoveredDateIso = todayIso
            ),
            isHi = isHi,
            onDismiss = {
                showCreateIncidentDialog = false
                editingIncident = null
            },
            onSave = { rec ->
                viewModel?.saveIncidentLogRecord(rec) { ok, _ ->
                    if (ok) {
                        showCreateIncidentDialog = false
                        editingIncident = null
                    }
                }
            }
        )
    }
}
