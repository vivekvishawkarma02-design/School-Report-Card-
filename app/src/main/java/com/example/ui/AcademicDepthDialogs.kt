package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AcademicGradingEngine
import com.example.domain.AcademicGradingStructureConfig
import com.example.domain.ExamPublishLockEngine
import com.example.domain.ExamPublishLockRecord
import com.example.domain.ExamType
import com.example.domain.ExamUnlockAuditEntry
import com.example.domain.ResultFeeWithholdPolicy
import com.example.domain.SubjectComponentSplitRule
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField

private val DEFAULT_CLASS_GROUPS = listOf(
    "PRIMARY" to "Primary",
    "MIDDLE" to "Middle",
    "SECONDARY" to "Secondary",
    "SENIOR_SECONDARY" to "Sr. Secondary"
)

/**
 * D5B-1: Universal, org/school-scoped grading boundaries, class-group pass percentages,
 * and optional Theory + Practical subject component split configuration modal.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradingStructureSettingsDialog(
    initialConfig: AcademicGradingStructureConfig,
    isHindi: Boolean,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: (AcademicGradingStructureConfig) -> Unit
) {
    var enabled by remember(initialConfig) { mutableStateOf(initialConfig.enabled) }
    var defaultPassText by remember(initialConfig) { mutableStateOf(initialConfig.defaultPassPercent.toString()) }
    var groupPassMap by remember(initialConfig) { mutableStateOf(initialConfig.passPercentByClassGroup) }
    var splits by remember(initialConfig) { mutableStateOf(initialConfig.subjectSplits) }
    var newSubjectName by remember { mutableStateOf("") }
    var newTheoryMax by remember { mutableStateOf("70") }
    var newPracticalMax by remember { mutableStateOf("30") }
    var validationError by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "ग्रेडिंग व विषय-विभाजन नियम" else "Grading & Subject Split Rules",
        subtitle = if (isHindi) {
            "कक्षा-समूह के उत्तीर्ण % और थ्योरी+प्रैक्टिकल विभाजन कॉन्फ़िगर करें।"
        } else {
            "Configure class-group pass thresholds, grade scale, and Theory + Practical splits."
        },
        icon = Icons.Default.Tune,
        confirmLabel = if (isHindi) "नियम सहेजें" else "Save Rules",
        confirmEnabled = canEdit,
        confirmTestTag = "grading_structure_save_button",
        onConfirm = {
            val basePass = defaultPassText.toIntOrNull()
            if (basePass == null || basePass !in 1..100) {
                validationError = if (isHindi) "डिफ़ॉल्ट उत्तीर्ण % 1 से 100 के बीच रखें।" else "Default pass % must be between 1 and 100."
                return@GlassDialog
            }
            if (!AcademicGradingEngine.isValidGradeScale(initialConfig.gradeBoundaries)) {
                validationError = if (isHindi) "ग्रेड स्केल मान्य नहीं है।" else "Grade boundary scale is invalid."
                return@GlassDialog
            }
            onSave(
                initialConfig.copy(
                    enabled = enabled,
                    defaultPassPercent = basePass,
                    passPercentByClassGroup = groupPassMap,
                    subjectSplits = splits
                )
            )
            onDismiss()
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "कस्टम ग्रेडिंग व स्प्लिट सक्रिय करें" else "Enable custom grading & splits",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isHindi) {
                            "बंद रहने पर डिफ़ॉल्ट 33% और मानक ग्रेड स्केल लागू रहेगा।"
                        } else {
                            "When OFF, legacy 33% default grading remains unchanged."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { if (canEdit) enabled = it },
                    enabled = canEdit,
                    modifier = Modifier.testTag("grading_structure_enable_switch")
                )
            }

            GlassTextField(
                value = defaultPassText,
                onValueChange = { defaultPassText = it.filter(Char::isDigit).take(3); validationError = null },
                enabled = canEdit,
                label = if (isHindi) "डिफ़ॉल्ट उत्तीर्ण प्रतिशत (%)" else "Default pass %",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = if (isHindi) "कक्षा-समूह अनुसार उत्तीर्ण %" else "Class-group pass % overrides",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            DEFAULT_CLASS_GROUPS.forEach { (key, label) ->
                val curVal = groupPassMap[key]?.toString().orEmpty()
                GlassTextField(
                    value = curVal,
                    onValueChange = { raw ->
                        val cleaned = raw.filter(Char::isDigit).take(3)
                        val parsed = cleaned.toIntOrNull()?.takeIf { it in 1..100 }
                        groupPassMap = if (cleaned.isEmpty()) {
                            groupPassMap - key
                        } else if (parsed != null) {
                            groupPassMap + (key to parsed)
                        } else {
                            groupPassMap
                        }
                    },
                    enabled = canEdit,
                    label = "$label ($key)",
                    supportingText = if (isHindi) "खाली = डिफ़ॉल्ट" else "Blank = default",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = if (isHindi) "ग्रेड सीमाएँ (${initialConfig.gradeBoundaries.size} स्लैब)" else "Active Grade Scale (${initialConfig.gradeBoundaries.size} bands)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                initialConfig.gradeBoundaries.forEach { band ->
                    StatusChip(
                        label = "${band.grade}: >=${band.minPercent.toInt()}%",
                        tone = if (band.grade.equals("E", ignoreCase = true)) StatusTone.WARNING else StatusTone.INFO,
                        isHindi = isHindi
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = if (isHindi) "थ्योरी + प्रैक्टिकल विषय विभाजन" else "Theory + Practical Subject Splits",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (splits.isEmpty()) {
                Text(
                    text = if (isHindi) "अभी कोई विभाजन नियम नहीं जोड़ा गया है।" else "No Theory + Practical split rules configured yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                splits.forEachIndexed { idx, rule ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        intensity = GlassIntensity.Subtle
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.subjectName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "TH ${rule.theoryMaxMarks} + PR ${rule.practicalMaxMarks} (min ${rule.minTheoryPassPercent}% / ${rule.minPracticalPassPercent}%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (canEdit) {
                                GlassButton(
                                    text = if (isHindi) "हटाएँ" else "Remove",
                                    onClick = { splits = splits.filterIndexed { i, _ -> i != idx } },
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (canEdit) {
                GlassTextField(
                    value = newSubjectName,
                    onValueChange = { newSubjectName = it },
                    label = if (isHindi) "विषय का नाम" else "Subject name",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassTextField(
                        value = newTheoryMax,
                        onValueChange = { newTheoryMax = it.filter(Char::isDigit).take(3) },
                        label = if (isHindi) "थ्योरी अधिकतम" else "Theory max",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    GlassTextField(
                        value = newPracticalMax,
                        onValueChange = { newPracticalMax = it.filter(Char::isDigit).take(3) },
                        label = if (isHindi) "प्रैक्टिकल अधिकतम" else "Practical max",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                GlassButton(
                    text = if (isHindi) "विषय विभाजन जोड़ें" else "Add Subject Split",
                    onClick = {
                        val sName = newSubjectName.trim()
                        val thMax = newTheoryMax.toIntOrNull() ?: 0
                        val prMax = newPracticalMax.toIntOrNull() ?: 0
                        if (sName.isEmpty() || (thMax + prMax) <= 0) {
                            validationError = if (isHindi) "मान्य विषय व अंक दर्ज करें।" else "Enter a valid subject name and positive marks."
                        } else {
                            val rule = SubjectComponentSplitRule(
                                subjectName = sName,
                                theoryMaxMarks = thMax,
                                practicalMaxMarks = prMax
                            )
                            splits = splits.filterNot { it.subjectName.equals(sName, ignoreCase = true) } + rule
                            newSubjectName = ""
                            validationError = null
                        }
                    },
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * D5B-2: Exam Publish & Result Lock modal with mandatory Owner/Admin unlock reason & audit log.
 * Client-side UI + ViewModel enforcement here; server-side Firestore `marks` rule enforcement
 * is rules-dependent / separate work.
 */
@Composable
fun ExamPublishLockDialog(
    selectedExam: ExamType,
    className: String,
    section: String,
    isCurrentlyLocked: Boolean,
    isOwnerOrAdmin: Boolean,
    auditLog: List<ExamUnlockAuditEntry>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onLock: (note: String) -> ExamPublishLockRecord?,
    onUnlock: (reason: String) -> String?
) {
    var reasonOrNote by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.getDefault()) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) {
            if (isCurrentlyLocked) "अंक लॉक हटाएँ (${selectedExam.label})" else "परीक्षा अंक प्रकाशित व लॉक करें"
        } else {
            if (isCurrentlyLocked) "Unlock Published Marks (${selectedExam.label})" else "Publish & Lock Marks (${selectedExam.label})"
        },
        subtitle = if (isHindi) {
            "कक्षा $className-$section • सर्वर नियम सुरक्षा अलग से लागू होती है।"
        } else {
            "Class $className-$section • Server rule enforcement is separate (rules-dependent)."
        },
        icon = if (isCurrentlyLocked) Icons.Default.LockOpen else Icons.Default.Lock,
        confirmLabel = if (isHindi) {
            if (isCurrentlyLocked) "अनलॉक करें" else "प्रकाशित व लॉक करें"
        } else {
            if (isCurrentlyLocked) "Unlock Exam" else "Publish & Lock"
        },
        confirmEnabled = isOwnerOrAdmin,
        confirmTestTag = "exam_lock_confirm_button",
        onConfirm = {
            if (isCurrentlyLocked) {
                val err = onUnlock(reasonOrNote)
                if (err != null) {
                    errorMessage = err
                } else {
                    onDismiss()
                }
            } else {
                onLock(reasonOrNote)
                onDismiss()
            }
        },
        dismissLabel = if (isHindi) "बंद करें" else "Close",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!isOwnerOrAdmin) {
                Text(
                    text = if (isHindi) {
                        "केवल स्कूल स्वामी या एडमिन परीक्षा लॉक/अनलॉक कर सकते हैं।"
                    } else {
                        "Only the school Owner or Admin can publish, lock, or unlock exams."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                GlassTextField(
                    value = reasonOrNote,
                    onValueChange = { reasonOrNote = it; errorMessage = null },
                    label = if (isCurrentlyLocked) {
                        if (isHindi) "अनलॉक का कारण (अनिवार्य)" else "Reason to unlock (required)"
                    } else {
                        if (isHindi) "प्रकाशन टिप्पणी (वैकल्पिक)" else "Publish note (optional)"
                    },
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_lock_reason_input")
                )
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("exam_lock_error_text")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = if (isHindi) "हालिया लॉक / अनलॉक ऑडिट लॉग" else "Recent Lock / Unlock Audit Log",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (auditLog.isEmpty()) {
                Text(
                    text = if (isHindi) "अभी कोई लॉक/अनलॉक प्रविष्टि नहीं है।" else "No lock or unlock transitions logged yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                auditLog.take(8).forEach { entry ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        intensity = GlassIntensity.Subtle
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusChip(
                                    label = "${entry.examKey} • ${entry.action}",
                                    tone = if (entry.action == ExamPublishLockEngine.ACTION_LOCKED) StatusTone.WARNING else StatusTone.INFO,
                                    isHindi = isHindi
                                )
                                Text(
                                    text = Instant.ofEpochMilli(entry.timestampMs.coerceAtLeast(0L))
                                        .atZone(ZoneId.systemDefault())
                                        .format(dateFmt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${entry.actorName.ifBlank { entry.actorUid }} • ${entry.reason}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * D5B-3 [OWNER TO CONFIRM]: School-level fee-due result withhold policy configuration modal.
 */
@Composable
fun ResultFeeWithholdPolicyDialog(
    initialPolicy: ResultFeeWithholdPolicy,
    isHindi: Boolean,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: (ResultFeeWithholdPolicy) -> Unit
) {
    var enabled by remember(initialPolicy) { mutableStateOf(initialPolicy.enabled) }
    var thresholdText by remember(initialPolicy) { mutableStateOf(initialPolicy.minDueThresholdRs.toString()) }
    var messageEn by remember(initialPolicy) { mutableStateOf(initialPolicy.holdMessageEn) }
    var messageHi by remember(initialPolicy) { mutableStateOf(initialPolicy.holdMessageHi) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "शुल्क बकाया परिणाम रोक नियम" else "Fee-Due Result Withhold Policy",
        subtitle = if (isHindi) {
            "स्वामी पुष्टिकरण नियम: तय सीमा से अधिक बकाया होने पर प्रगति कार्ड/साझा रोकें।"
        } else {
            "[OWNER TO CONFIRM] Hold student result card & sharing when pending dues exceed threshold."
        },
        confirmLabel = if (isHindi) "नियम सहेजें" else "Save Policy",
        confirmEnabled = canEdit,
        confirmTestTag = "fee_withhold_save_button",
        onConfirm = {
            val threshold = (thresholdText.toIntOrNull() ?: 0).coerceAtLeast(0)
            onSave(
                initialPolicy.copy(
                    enabled = enabled,
                    minDueThresholdRs = threshold,
                    holdMessageEn = messageEn.trim().ifBlank { ResultFeeWithholdPolicy.DEFAULT_MESSAGE_EN },
                    holdMessageHi = messageHi.trim().ifBlank { ResultFeeWithholdPolicy.DEFAULT_MESSAGE_HI }
                )
            )
            onDismiss()
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isHindi) "बकाया शुल्क पर परिणाम रोकें" else "Hold result when dues exceed limit",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { if (canEdit) enabled = it },
                    enabled = canEdit,
                    modifier = Modifier.testTag("fee_withhold_enable_switch")
                )
            }
            GlassTextField(
                value = thresholdText,
                onValueChange = { thresholdText = it.filter(Char::isDigit).take(6) },
                enabled = canEdit,
                label = if (isHindi) "न्यूनतम बकाया सीमा (₹)" else "Minimum due threshold (Rs.)",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = messageEn,
                onValueChange = { messageEn = it },
                enabled = canEdit,
                label = if (isHindi) "अंग्रेजी संदेश" else "Hold message (English)",
                singleLine = false,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = messageHi,
                onValueChange = { messageHi = it },
                enabled = canEdit,
                label = if (isHindi) "हिंदी संदेश" else "Hold message (Hindi)",
                singleLine = false,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * D5B-6: Assign physical rooms (e.g. Lab 1, Room 204) to timetable slots without modifying Room v7 schema.
 */
@Composable
fun TimetableRoomAssignmentDialog(
    initialAssignments: Map<String, String>,
    classSections: List<Pair<String, String>>,
    days: List<com.example.domain.DayOfWeekCode>,
    slotsByDay: Map<com.example.domain.DayOfWeekCode, List<com.example.domain.PeriodSlot>>,
    isHindi: Boolean,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    var selectedSectionIdx by remember { mutableStateOf(0) }
    var selectedDayIdx by remember { mutableStateOf(0) }
    var selectedSlotIdx by remember { mutableStateOf(0) }
    var assignments by remember(initialAssignments) { mutableStateOf(initialAssignments) }

    val activeSec = classSections.getOrNull(selectedSectionIdx)
    val activeDay = days.getOrNull(selectedDayIdx)
    val activeSlots = if (activeDay != null) slotsByDay[activeDay].orEmpty() else emptyList()
    val activeSlot = activeSlots.getOrNull(selectedSlotIdx)
    val currentKey = if (activeSec != null && activeDay != null && activeSlot != null) {
        com.example.domain.TimetableRoomClashEngine.roomSlotKey(activeSec.first, activeSec.second, activeDay, activeSlot.id)
    } else ""
    var roomText by remember(currentKey, assignments) { mutableStateOf(assignments[currentKey].orEmpty()) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "कक्ष / लैब आवंटन" else "Room / Lab Assignments",
        subtitle = if (isHindi) {
            "एक ही समय पर दो कक्षाओं में एक ही कमरा होने पर टकराव अलर्ट दिखेगा।"
        } else {
            "Assign a room or lab per slot to detect double-booked rooms in the Master Timetable."
        },
        confirmLabel = if (isHindi) "सहेजें" else "Save Rooms",
        confirmEnabled = canEdit,
        confirmTestTag = "timetable_rooms_save_button",
        onConfirm = {
            val next = if (currentKey.isNotBlank()) {
                if (roomText.isBlank()) assignments - currentKey else assignments + (currentKey to roomText.trim())
            } else assignments
            onSave(next)
            onDismiss()
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (activeSec != null) {
                Text(
                    text = "${activeSec.first}-${activeSec.second} • ${activeDay?.shortLabel ?: "-"} • ${activeSlot?.label ?: "-"}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassButton(
                    text = if (isHindi) "अगली कक्षा" else "Next Class",
                    onClick = {
                        if (classSections.isNotEmpty()) {
                            selectedSectionIdx = (selectedSectionIdx + 1) % classSections.size
                        }
                    },
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
                GlassButton(
                    text = if (isHindi) "अगला दिन" else "Next Day",
                    onClick = {
                        if (days.isNotEmpty()) {
                            selectedDayIdx = (selectedDayIdx + 1) % days.size
                            selectedSlotIdx = 0
                        }
                    },
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
                GlassButton(
                    text = if (isHindi) "अगला पीरियड" else "Next Slot",
                    onClick = {
                        if (activeSlots.isNotEmpty()) {
                            selectedSlotIdx = (selectedSlotIdx + 1) % activeSlots.size
                        }
                    },
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
            }
            if (currentKey.isNotBlank()) {
                GlassTextField(
                    value = roomText,
                    onValueChange = { raw ->
                        roomText = raw
                        assignments = if (raw.isBlank()) assignments - currentKey else assignments + (currentKey to raw.trim())
                    },
                    enabled = canEdit,
                    label = if (isHindi) "कमरा / लैब नाम (जैसे Lab 1)" else "Room / Lab label (e.g. Lab 1)",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = if (isHindi) "आवंटित कक्ष स्लॉट: ${assignments.size}" else "Assigned room slots: ${assignments.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


