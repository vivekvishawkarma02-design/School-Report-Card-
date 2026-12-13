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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.theme.AppTheme
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_requests_tab_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = filterMode == "OPEN",
                        onClick = { filterMode = "OPEN" },
                        label = { Text(if (isHi) "खुले" else "Open") }
                    )
                    FilterChip(
                        selected = filterMode == "OVERDUE",
                        onClick = { filterMode = "OVERDUE" },
                        label = { Text(if (isHi) "अतिदेय" else "Overdue") }
                    )
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text(if (isHi) "सभी" else "All") }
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
                    Text(if (isHi) "अनुरोध दर्ज करें" else "Log Request")
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    message = if (isHi) "इस फ़िल्टर में कोई डेटा-प्रिंसिपल अनुरोध नहीं है।" else "No data-principal requests in this filter."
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
                                text = (if (isHi) req.type.labelHi else req.type.labelEn) +
                                    if (req.studentDisplayName.isNotBlank()) " — ${req.studentDisplayName}" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusChip(
                                text = if (isHi) req.status.labelHi else req.status.labelEn,
                                tone = when (req.status) {
                                    DataPrincipalRequestStatus.DONE -> StatusMessageTone.SUCCESS
                                    DataPrincipalRequestStatus.REJECTED -> StatusMessageTone.NEUTRAL
                                    DataPrincipalRequestStatus.IN_PROGRESS -> StatusMessageTone.INFO
                                    DataPrincipalRequestStatus.OPEN -> StatusMessageTone.WARNING
                                }
                            )
                        }
                        if (isOverdue) {
                            StatusChip(
                                text = if (isHi) "अतिदेय (नियत तिथि: ${req.dueDateIso})" else "Overdue (Due: ${req.dueDateIso})",
                                tone = StatusMessageTone.DANGER,
                                leadingIcon = Icons.Default.Warning
                            )
                        }
                        Text(
                            text = "${req.requestedByName} (${req.requestedByRelation.ifBlank { "Guardian" }}) • ${req.receivedDateIso}" +
                                if (req.dueDateIso.isNotBlank()) " • Due: ${req.dueDateIso}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        if (req.details.isNotBlank()) {
                            Text(text = req.details, style = MaterialTheme.typography.bodySmall)
                        }
                        if (req.resolutionNote.isNotBlank()) {
                            Text(
                                text = (if (isHi) "समाधान: " else "Resolution: ") + req.resolutionNote,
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
                                Text(if (isHi) "स्थिति बदलें" else "Update Status")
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
                                            Text(if (isHi) "डेटा-प्रति निर्यात" else "Export Data Copy")
                                        }
                                    }
                                    DataPrincipalRequestType.CORRECTION -> {
                                        Button(
                                            onClick = { onOpenStudentCorrection(studentObj) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isHi) "छात्र प्रोफ़ाइल सुधारें" else "Open Profile to Edit")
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
                                                Text(if (isHi) "विलोपन समीक्षा" else "Review & Erase")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DataRequestEditorDialog(
    initial: DataPrincipalRequestRecord,
    students: List<StudentEntity>,
    studentDocIdByLongId: Map<Long, String>,
    isHi: Boolean,
    onDismiss: () -> Unit,
    onSave: (DataPrincipalRequestRecord) -> Unit
) {
    var reqType by remember { mutableStateOf(initial.type) }
    var status by remember { mutableStateOf(initial.status) }
    var studentId by remember { mutableStateOf(initial.studentId) }
    var studentName by remember { mutableStateOf(initial.studentDisplayName) }
    var studentSearch by remember { mutableStateOf("") }
    var requestedByName by remember { mutableStateOf(initial.requestedByName) }
    var requestedByRelation by remember { mutableStateOf(initial.requestedByRelation.ifBlank { "Parent" }) }
    var receivedDateIso by remember { mutableStateOf(initial.receivedDateIso) }
    var dueDateIso by remember { mutableStateOf(initial.dueDateIso) }
    var details by remember { mutableStateOf(initial.details) }
    var resolutionNote by remember { mutableStateOf(initial.resolutionNote) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val matchingStudents = remember(studentSearch, students) {
        val q = studentSearch.trim().lowercase()
        if (q.isEmpty()) students.take(5)
        else students.filter { it.name.lowercase().contains(q) || it.admNo.lowercase().contains(q) }.take(6)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial.id.isBlank()) (if (isHi) "नया डेटा अनुरोध दर्ज करें" else "Log Data-Principal Request")
                else (if (isHi) "डेटा अनुरोध अपडेट करें" else "Update Data-Principal Request")
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (validationError != null) {
                    StatusMessageBox(tone = StatusMessageTone.DANGER, message = validationError!!)
                }
                Text(if (isHi) "अनुरोध प्रकार:" else "Request Type:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DataPrincipalRequestType.entries.forEach { t ->
                        FilterChip(
                            selected = reqType == t,
                            onClick = { reqType = t },
                            label = { Text(if (isHi) t.labelHi else t.labelEn) }
                        )
                    }
                }
                if (initial.id.isBlank()) {
                    OutlinedTextField(
                        value = studentSearch,
                        onValueChange = { studentSearch = it },
                        label = { Text(if (isHi) "छात्र खोजें (वैकल्पिक)" else "Find Student (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        matchingStudents.forEach { st ->
                            val docId = studentDocIdByLongId[st.id] ?: st.id.toString()
                            FilterChip(
                                selected = studentId == docId,
                                onClick = {
                                    studentId = docId
                                    studentName = "${st.name} (${st.className})"
                                },
                                label = { Text("${st.name} (${st.className})") }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = requestedByName,
                    onValueChange = { requestedByName = it.take(120) },
                    label = { Text(if (isHi) "अनुरोधकर्ता का नाम *" else "Requested By (Name) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = requestedByRelation,
                    onValueChange = { requestedByRelation = it.take(40) },
                    label = { Text(if (isHi) "संबंध (पिता/माता/अभिभावक)" else "Relation (Father / Mother / Guardian)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = receivedDateIso,
                        onValueChange = { receivedDateIso = it.take(20) },
                        label = { Text(if (isHi) "प्राप्ति तिथि" else "Received ISO") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDateIso,
                        onValueChange = { dueDateIso = it.take(20) },
                        label = { Text(if (isHi) "नियत तिथि" else "Due Date ISO") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
                    label = { Text(if (isHi) "विवरण (कोई आईडी नंबर न लिखें)" else "Details (do not enter Aadhaar/PAN)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(if (isHi) "स्थिति:" else "Status:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DataPrincipalRequestStatus.entries.forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(if (isHi) s.labelHi else s.labelEn) }
                        )
                    }
                }
                OutlinedTextField(
                    value = resolutionNote,
                    onValueChange = { resolutionNote = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
                    label = { Text(if (isHi) "समाधान टिप्पणी" else "Resolution Note") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val candidate = initial.copy(
                    type = reqType,
                    status = status,
                    studentId = studentId,
                    studentDisplayName = studentName,
                    requestedByName = requestedByName.trim(),
                    requestedByRelation = requestedByRelation.trim(),
                    receivedDateIso = receivedDateIso.trim(),
                    dueDateIso = dueDateIso.trim(),
                    details = details.trim(),
                    resolutionNote = resolutionNote.trim()
                )
                val check = DataRequestEngine.validate(candidate)
                if (!check.isValid) {
                    validationError = if (isHi) check.errorHi else check.errorEn
                } else {
                    validationError = null
                    onSave(candidate)
                }
            }) {
                Text(if (isHi) "सहेजें" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHi) "रद्द करें" else "Cancel") }
        }
    )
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_retention_tab_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                title = if (isHi) "कुछ भी अपने-आप नहीं हटता (Zero Auto-Delete)" else "Nothing Auto-Deletes",
                message = if (isHi) "सभी श्रेणियाँ डिफ़ॉल्ट रूप से 'सुरक्षित रखें (बंद)' पर हैं। कोई भी नियम चालू करने पर केवल स्कूल छोड़ चुके (LEFT) छात्र समीक्षा सूची में दिखेंगे; वास्तविक विलोपन केवल स्वामी (Owner) ही कर सकते हैं।"
                else "Every category defaults to Keep (OFF). Turning a rule on only flags LEFT students for manual review — deletion/anonymisation is strictly Owner-only."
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
                            text = if (isHi) cat.labelHi else cat.labelEn,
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
                            message = if (isHi) PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_HI else PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_EN
                        )
                    }
                    if (cat == RetentionCategory.DRIVER_APP_LINK_DATA) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = if (isHi) {
                                "कोई GPS इतिहास सहेजा नहीं जाता: busLive केवल चालू यात्रा का वर्तमान स्थान रखता है। दैनिक बोर्डिंग मार्क (childBusStatus) और ट्रिप सारांश (busTrips — केवल गिनती व स्टॉप समय, कोई निर्देशांक नहीं) लगभग 8 दिन (अधिकतम 10 दिन) बाद Firestore TTL से स्वतः हटते हैं। छात्र छोड़ने/आर्काइव/विलोपन पर busSummaries.childKeys व busViewers तुरंत अपडेट होते हैं। कृपया अपने वकील/CA से अनुमोदन कराएँ।"
                            } else {
                                "No GPS location history is stored: busLive holds only the current trip's latest coordinate. Daily boarding marks (childBusStatus) and trip summaries (busTrips — counts and stop timestamps only, zero coordinates) auto-expire after ~8 days (max 10 days) via Firestore TTL. Student leave/archive/erasure revokes busSummaries.childKeys and busViewers immediately. Have your lawyer/CA approve this retention note."
                            },
                            modifier = Modifier.testTag("retention_driver_live_bus_note")
                        )
                    }
                    if (rule.mode == RetentionRuleMode.FLAG_AFTER_YEARS) {
                        OutlinedTextField(
                            value = if (rule.years > 0) rule.years.toString() else "",
                            onValueChange = { raw ->
                                val yrs = raw.filter(Char::isDigit).take(2).toIntOrNull()?.coerceIn(0, 50) ?: 0
                                draftRules = draftRules + (cat.id to rule.copy(years = yrs))
                            },
                            label = {
                                Text(
                                    if (isHi) "छात्र छोड़ने के कितने वर्ष बाद समीक्षा हेतु चिह्नित करें? (स्कूल द्वारा तय)"
                                    else "Flag for review after N years of leaving (school-set, no default)"
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = if (isHi) "स्थिति: सुरक्षित रखें (कोई स्वचालित चिह्नांकन नहीं)" else "Mode: Keep indefinitely (OFF)",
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
                Text(if (isHi) "नियम सहेजें" else "Save Retention Rules")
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
                    Text(if (isHi) "समीक्षा व विलोपन (स्वामी)" else "Review & Erase (Owner)")
                }
            }
        }

        item {
            Text(
                text = if (isHi) "समीक्षा हेतु चिह्नित पुराने छात्र (${flaggedLeftStudents.size})" else "Flagged Former Students for Review (${flaggedLeftStudents.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (flaggedLeftStudents.isEmpty()) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.NEUTRAL,
                    message = if (isHi) "वर्तमान नियमों के अनुसार कोई छात्र समीक्षा हेतु चिह्नित नहीं है।" else "No former students are currently flagged under your saved rules."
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
                                text = (if (isHi) "छोड़ने की तिथि: " else "Left: ") + item.leftDateIso +
                                    " • " + item.flaggedCategories.joinToString(", ") { if (isHi) it.labelHi else it.labelEn },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        if (uiState.isOwner) {
                            OutlinedButton(
                                onClick = { onOpenErasureWizard(item.student) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (isHi) "समीक्षा करें" else "Review")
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_incidents_tab_list"),
        contentPadding = PaddingValues(12.dp),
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
                                text = if (isHi) "यदि कुछ गलत हो जाए (मार्गदर्शन)" else "If Something Goes Wrong (Guidance)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = { showGuidanceEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = if (isHi) "संपादित करें" else "Edit guidance")
                        }
                    }
                    Text(
                        text = profile.effectiveIncidentGuidance(isHi),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (profile.hasGrievanceContact) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = (if (isHi) "शिकायत अधिकारी: " else "Grievance Officer: ") +
                                listOf(profile.grievanceOfficerName, profile.grievanceOfficerPhone, profile.grievanceOfficerEmail)
                                    .filter { it.isNotBlank() }.joinToString(" • ")
                        )
                    }
                    Text(
                        text = if (isHi) PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_HI else PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN,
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
                    Text(if (isHi) "घटना दर्ज करें" else "Log Incident")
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
                    Text(if (isHi) "घटना लॉग PDF" else "Export Incident PDF")
                }
            }
        }

        if (incidents.isEmpty()) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.SUCCESS,
                    message = if (isHi) "अभी कोई डेटा घटना दर्ज नहीं है।" else "No data/privacy incidents logged."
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
                                text = "${inc.discoveredDateIso} • ~${inc.approxStudentCount} " + if (isHi) "छात्र" else "student(s)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusChip(
                                text = if (isHi) inc.status.labelHi else inc.status.labelEn,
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
                                text = (if (isHi) "रोकथाम: " else "Containment: ") + inc.containmentSteps,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusChip(
                                text = (if (isHi) "प्राधिकरण सूचित: " else "Authority notified: ") +
                                    if (inc.reportedToAuthority) (inc.authorityReportedDateIso.ifBlank { "Yes" }) else "No",
                                tone = if (inc.reportedToAuthority) StatusMessageTone.INFO else StatusMessageTone.NEUTRAL
                            )
                            StatusChip(
                                text = (if (isHi) "अभिभावक सूचित: " else "Parents notified: ") +
                                    if (inc.reportedToParents) (inc.parentsReportedDateIso.ifBlank { "Yes" }) else "No",
                                tone = if (inc.reportedToParents) StatusMessageTone.INFO else StatusMessageTone.NEUTRAL
                            )
                        }
                        OutlinedButton(
                            onClick = { editingIncident = inc },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isHi) "अपडेट करें" else "Edit / Update")
                        }
                    }
                }
            }
        }
    }

    if (showGuidanceEditDialog) {
        var draftGuidance by remember(profile) { mutableStateOf(profile.effectiveIncidentGuidance(isHi)) }
        AlertDialog(
            onDismissRequest = { showGuidanceEditDialog = false },
            title = { Text(if (isHi) "घटना मार्गदर्शन संपादित करें" else "Edit Incident Guidance") },
            text = {
                OutlinedTextField(
                    value = draftGuidance,
                    onValueChange = { draftGuidance = it.take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN) },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel?.saveSchoolPrivacyProfile(profile.copy(incidentGuidanceText = draftGuidance.trim()))
                    showGuidanceEditDialog = false
                }) {
                    Text(if (isHi) "सहेजें" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGuidanceEditDialog = false }) { Text(if (isHi) "रद्द करें" else "Cancel") }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncidentLogEditorDialog(
    initial: IncidentLogRecord,
    isHi: Boolean,
    onDismiss: () -> Unit,
    onSave: (IncidentLogRecord) -> Unit
) {
    var discoveredDateIso by remember { mutableStateOf(initial.discoveredDateIso) }
    var whatHappened by remember { mutableStateOf(initial.whatHappened) }
    var approxCountText by remember { mutableStateOf(initial.approxStudentCount.toString()) }
    var containmentSteps by remember { mutableStateOf(initial.containmentSteps) }
    var reportedAuthority by remember { mutableStateOf(initial.reportedToAuthority) }
    var authorityDate by remember { mutableStateOf(initial.authorityReportedDateIso) }
    var reportedParents by remember { mutableStateOf(initial.reportedToParents) }
    var parentsDate by remember { mutableStateOf(initial.parentsReportedDateIso) }
    var status by remember { mutableStateOf(initial.status) }
    var selectedCats by remember { mutableStateOf(initial.affectedCategories.toSet()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial.id.isBlank()) (if (isHi) "नई डेटा घटना दर्ज करें" else "Log Privacy / Data Incident")
                else (if (isHi) "घटना अपडेट करें" else "Update Incident")
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (errorMsg != null) {
                    StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMsg!!)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discoveredDateIso,
                        onValueChange = { discoveredDateIso = it.take(20) },
                        label = { Text(if (isHi) "तिथि (YYYY-MM-DD)" else "Discovered ISO") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = approxCountText,
                        onValueChange = { approxCountText = it.filter(Char::isDigit).take(6) },
                        label = { Text(if (isHi) "लगभग छात्र संख्या" else "Approx Students") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = whatHappened,
                    onValueChange = { whatHappened = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
                    label = { Text(if (isHi) "क्या हुआ? *" else "What happened? *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(if (isHi) "प्रभावित डेटा श्रेणियाँ:" else "Affected Data Categories:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RetentionCategory.entries.take(8).forEach { cat ->
                        val label = if (isHi) cat.labelHi else cat.labelEn
                        val selected = cat.labelEn in selectedCats
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedCats = if (selected) selectedCats - cat.labelEn else selectedCats + cat.labelEn
                            },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = containmentSteps,
                    onValueChange = { containmentSteps = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
                    label = { Text(if (isHi) "रोकथाम के कदम" else "Containment Steps Taken") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reportedAuthority, onCheckedChange = { reportedAuthority = it })
                    Text(if (isHi) "प्राधिकरण को सूचित किया" else "Reported to authority (manual)")
                }
                if (reportedAuthority) {
                    OutlinedTextField(
                        value = authorityDate,
                        onValueChange = { authorityDate = it.take(20) },
                        label = { Text(if (isHi) "प्राधिकरण सूचना तिथि" else "Authority Report Date ISO") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reportedParents, onCheckedChange = { reportedParents = it })
                    Text(if (isHi) "अभिभावकों को सूचित किया" else "Reported to parents (manual)")
                }
                if (reportedParents) {
                    OutlinedTextField(
                        value = parentsDate,
                        onValueChange = { parentsDate = it.take(20) },
                        label = { Text(if (isHi) "अभिभावक सूचना तिथि" else "Parents Notification Date ISO") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(if (isHi) "स्थिति:" else "Status:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IncidentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(if (isHi) st.labelHi else st.labelEn) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val candidate = initial.copy(
                    discoveredDateIso = discoveredDateIso.trim(),
                    whatHappened = whatHappened.trim(),
                    affectedCategories = selectedCats.toList(),
                    approxStudentCount = approxCountText.toIntOrNull() ?: 0,
                    containmentSteps = containmentSteps.trim(),
                    reportedToAuthority = reportedAuthority,
                    authorityReportedDateIso = if (reportedAuthority) authorityDate.trim() else "",
                    reportedToParents = reportedParents,
                    parentsReportedDateIso = if (reportedParents) parentsDate.trim() else "",
                    status = status
                )
                val check = IncidentLogValidator.validate(candidate)
                if (!check.isValid) {
                    errorMsg = if (isHi) check.errorHi else check.errorEn
                } else {
                    errorMsg = null
                    onSave(candidate)
                }
            }) {
                Text(if (isHi) "सहेजें" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHi) "रद्द करें" else "Cancel") }
        }
    )
}
