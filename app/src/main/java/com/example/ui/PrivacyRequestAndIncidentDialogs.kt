package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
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
import com.example.ui.design.AppDialog
import com.example.ui.design.FormField
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.StatusMessageTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DataRequestEditorDialog(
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
    val requestedByFocus = remember { FocusRequester() }

    val matchingStudents = remember(studentSearch, students) {
        val q = studentSearch.trim().lowercase()
        if (q.isEmpty()) students.take(5)
        else students.filter { it.name.lowercase().contains(q) || it.admNo.lowercase().contains(q) }.take(6)
    }

    AppDialog(
        onDismissRequest = onDismiss,
        title = if (initial.id.isBlank()) {
            suiteUiStr(isHi, "नया डेटा अनुरोध दर्ज करें", "Log Data-Principal Request")
        } else {
            suiteUiStr(isHi, "डेटा अनुरोध अपडेट करें", "Update Data-Principal Request")
        },
        confirmLabel = suiteUiStr(isHi, "सहेजें", "Save"),
        onConfirm = {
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
                validationError = suiteUiStr(isHi, check.errorHi, check.errorEn)
                if (requestedByName.isBlank()) {
                    focusFirstInvalidField(listOf(true to requestedByFocus))
                }
            } else {
                validationError = null
                onSave(candidate)
            }
        },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        validationError?.let { err ->
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
        }
        Text(
            text = suiteUiStr(isHi, "अनुरोध प्रकार:", "Request Type:"),
            style = MaterialTheme.typography.labelMedium
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DataPrincipalRequestType.entries.forEach { t ->
                GlassChip(
                    label = suiteUiStr(isHi, t.labelHi, t.labelEn),
                    selected = reqType == t,
                    onClick = { reqType = t }
                )
            }
        }
        if (initial.id.isBlank()) {
            FormField(
                value = studentSearch,
                onValueChange = { studentSearch = it },
                label = suiteUiStr(isHi, "छात्र खोजें (वैकल्पिक)", "Find Student (optional)"),
                isHindi = isHi
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                matchingStudents.forEach { st ->
                    val docId = studentDocIdByLongId[st.id] ?: st.id.toString()
                    GlassChip(
                        label = "${st.name} (${st.className})",
                        selected = studentId == docId,
                        onClick = {
                            studentId = docId
                            studentName = "${st.name} (${st.className})"
                        }
                    )
                }
            }
        }
        FormField(
            value = requestedByName,
            onValueChange = {
                requestedByName = it.take(120)
                if (requestedByName.isNotBlank()) validationError = null
            },
            label = suiteUiStr(isHi, "अनुरोधकर्ता का नाम *", "Requested By (Name) *"),
            errorText = if (requestedByName.isBlank() && validationError != null) validationError else null,
            focusRequester = requestedByFocus,
            isHindi = isHi
        )
        FormField(
            value = requestedByRelation,
            onValueChange = { requestedByRelation = it.take(40) },
            label = suiteUiStr(isHi, "संबंध (पिता/माता/अभिभावक)", "Relation (Father / Mother / Guardian)"),
            isHindi = isHi
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FormField(
                value = receivedDateIso,
                onValueChange = { receivedDateIso = it.take(20) },
                label = suiteUiStr(isHi, "प्राप्ति तिथि", "Received Date"),
                isHindi = isHi,
                modifier = Modifier.weight(1f)
            )
            FormField(
                value = dueDateIso,
                onValueChange = { dueDateIso = it.take(20) },
                label = suiteUiStr(isHi, "नियत तिथि", "Due Date"),
                isHindi = isHi,
                modifier = Modifier.weight(1f)
            )
        }
        FormField(
            value = details,
            onValueChange = { details = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
            label = suiteUiStr(isHi, "विवरण (कोई आईडी नंबर न लिखें)", "Details (do not enter Aadhaar/PAN)"),
            singleLine = false,
            maxLines = 3,
            isHindi = isHi
        )
        Text(
            text = suiteUiStr(isHi, "स्थिति:", "Status:"),
            style = MaterialTheme.typography.labelMedium
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DataPrincipalRequestStatus.entries.forEach { s ->
                GlassChip(
                    label = suiteUiStr(isHi, s.labelHi, s.labelEn),
                    selected = status == s,
                    onClick = { status = s }
                )
            }
        }
        FormField(
            value = resolutionNote,
            onValueChange = { resolutionNote = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
            label = suiteUiStr(isHi, "समाधान टिप्पणी", "Resolution Note"),
            singleLine = false,
            maxLines = 3,
            isHindi = isHi
        )
    }
}

@Composable
internal fun EditIncidentGuidanceDialog(
    initialGuidance: String,
    isHi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draftGuidance by remember(initialGuidance) { mutableStateOf(initialGuidance) }

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "घटना मार्गदर्शन संपादित करें", "Edit Incident Guidance"),
        confirmLabel = suiteUiStr(isHi, "सहेजें", "Save"),
        onConfirm = { onSave(draftGuidance.trim()) },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        FormField(
            value = draftGuidance,
            onValueChange = { draftGuidance = it.take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN) },
            label = suiteUiStr(isHi, "मार्गदर्शन पाठ", "Incident Guidance Text"),
            singleLine = false,
            maxLines = 6,
            isHindi = isHi
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IncidentLogEditorDialog(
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
    val whatHappenedFocus = remember { FocusRequester() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = if (initial.id.isBlank()) {
            suiteUiStr(isHi, "नई डेटा घटना दर्ज करें", "Log Privacy / Data Incident")
        } else {
            suiteUiStr(isHi, "घटना अपडेट करें", "Update Incident")
        },
        confirmLabel = suiteUiStr(isHi, "सहेजें", "Save"),
        onConfirm = {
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
                errorMsg = suiteUiStr(isHi, check.errorHi, check.errorEn)
                if (whatHappened.isBlank()) {
                    focusFirstInvalidField(listOf(true to whatHappenedFocus))
                }
            } else {
                errorMsg = null
                onSave(candidate)
            }
        },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        errorMsg?.let { err ->
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FormField(
                value = discoveredDateIso,
                onValueChange = { discoveredDateIso = it.take(20) },
                label = suiteUiStr(isHi, "घटना तिथि", "Discovered Date"),
                isHindi = isHi,
                modifier = Modifier.weight(1f)
            )
            FormField(
                value = approxCountText,
                onValueChange = { approxCountText = it.filter(Char::isDigit).take(6) },
                label = suiteUiStr(isHi, "लगभग छात्र संख्या", "Approx Students"),
                isHindi = isHi,
                modifier = Modifier.weight(1f)
            )
        }
        FormField(
            value = whatHappened,
            onValueChange = {
                whatHappened = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN)
                if (whatHappened.isNotBlank()) errorMsg = null
            },
            label = suiteUiStr(isHi, "क्या हुआ? *", "What happened? *"),
            singleLine = false,
            maxLines = 3,
            errorText = if (whatHappened.isBlank() && errorMsg != null) errorMsg else null,
            focusRequester = whatHappenedFocus,
            isHindi = isHi
        )
        Text(
            text = suiteUiStr(isHi, "प्रभावित डेटा श्रेणियाँ:", "Affected Data Categories:"),
            style = MaterialTheme.typography.labelMedium
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            RetentionCategory.entries.take(8).forEach { cat ->
                val label = suiteUiStr(isHi, cat.labelHi, cat.labelEn)
                val selected = cat.labelEn in selectedCats
                GlassChip(
                    label = label,
                    selected = selected,
                    onClick = {
                        selectedCats = if (selected) selectedCats - cat.labelEn else selectedCats + cat.labelEn
                    }
                )
            }
        }
        FormField(
            value = containmentSteps,
            onValueChange = { containmentSteps = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
            label = suiteUiStr(isHi, "रोकथाम के कदम", "Containment Steps Taken"),
            singleLine = false,
            maxLines = 3,
            isHindi = isHi
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = reportedAuthority, onCheckedChange = { reportedAuthority = it })
            Text(suiteUiStr(isHi, "प्राधिकरण को सूचित किया", "Reported to authority (manual)"))
        }
        if (reportedAuthority) {
            FormField(
                value = authorityDate,
                onValueChange = { authorityDate = it.take(20) },
                label = suiteUiStr(isHi, "प्राधिकरण सूचना तिथि", "Authority Report Date"),
                isHindi = isHi
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = reportedParents, onCheckedChange = { reportedParents = it })
            Text(suiteUiStr(isHi, "अभिभावकों को सूचित किया", "Reported to parents (manual)"))
        }
        if (reportedParents) {
            FormField(
                value = parentsDate,
                onValueChange = { parentsDate = it.take(20) },
                label = suiteUiStr(isHi, "अभिभावक सूचना तिथि", "Parents Notification Date"),
                isHindi = isHi
            )
        }
        Text(
            text = suiteUiStr(isHi, "स्थिति:", "Status:"),
            style = MaterialTheme.typography.labelMedium
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IncidentStatus.entries.forEach { st ->
                GlassChip(
                    label = suiteUiStr(isHi, st.labelHi, st.labelEn),
                    selected = status == st,
                    onClick = { status = st }
                )
            }
        }
    }
}
