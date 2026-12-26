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
import com.example.domain.SubjectComponentSplitRule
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
