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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.ConsentChannel
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.ConsentPurposeEffectKind
import com.example.ui.design.AppDialog
import com.example.ui.design.FormField
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt
import com.example.ui.designsystem.StatusMessageTone

@Composable
internal fun EditCategoryPurposeDialog(
    initialDraft: String,
    isHi: Boolean,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "डेटा श्रेणी का उद्देश्य संपादित करें", "Edit Category Purpose"),
        confirmLabel = suiteUiStr(isHi, "लागू करें", "Apply"),
        onConfirm = { onApply(draft) },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        FormField(
            value = draft,
            onValueChange = { draft = it.take(300) },
            label = suiteUiStr(isHi, "स्कूल का उद्देश्य", "School Purpose Description"),
            singleLine = false,
            maxLines = 4,
            helperText = suiteUiStr(
                isHi,
                "परिवर्तन सहेजने के लिए ऊपर 'प्रोफ़ाइल सहेजें' दबाएँ।",
                "Tap 'Save Profile' after editing to save changes."
            ),
            isHindi = isHi
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddConsentPurposeDialog(
    isHi: Boolean,
    existingCount: Int,
    onDismiss: () -> Unit,
    onAdd: (ConsentPurposeDefinition) -> Unit
) {
    var nameEn by remember { mutableStateOf("") }
    var nameHi by remember { mutableStateOf("") }
    var descEn by remember { mutableStateOf("") }
    var required by remember { mutableStateOf(false) }
    var effectKind by remember { mutableStateOf(ConsentPurposeEffectKind.GENERAL) }
    var nameError by remember { mutableStateOf<String?>(null) }
    val nameFocus = remember { FocusRequester() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "नया सहमति उद्देश्य जोड़ें", "Add Consent Purpose"),
        confirmLabel = suiteUiStr(isHi, "जोड़ें", "Add"),
        onConfirm = {
            if (nameEn.isBlank() && nameHi.isBlank()) {
                nameError = suiteUiStr(
                    isHi,
                    "कृपया कम से कम अंग्रेज़ी या हिंदी नाम लिखें।",
                    "Please enter at least an English or Hindi purpose name."
                )
                focusFirstInvalidField(listOf(true to nameFocus))
            } else {
                val key = ConsentPurposeDefinition.makeKey(nameEn.ifBlank { nameHi })
                onAdd(
                    ConsentPurposeDefinition(
                        key = key,
                        nameEn = nameEn.ifBlank { nameHi }.trim(),
                        nameHi = nameHi.trim(),
                        descriptionEn = descEn.trim(),
                        requiredForAdmission = required,
                        effectKind = effectKind,
                        active = true,
                        sortOrder = existingCount
                    )
                )
            }
        },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        FormField(
            value = nameEn,
            onValueChange = {
                nameEn = it.take(100)
                if (nameEn.isNotBlank() || nameHi.isNotBlank()) nameError = null
            },
            label = suiteUiStr(isHi, "अंग्रेज़ी नाम *", "Purpose Name (English) *"),
            errorText = nameError,
            focusRequester = nameFocus,
            isHindi = isHi
        )
        FormField(
            value = nameHi,
            onValueChange = {
                nameHi = it.take(100)
                if (nameEn.isNotBlank() || nameHi.isNotBlank()) nameError = null
            },
            label = suiteUiStr(isHi, "नाम (हिंदी, वैकल्पिक)", "Name (Hindi, optional)"),
            isHindi = isHi
        )
        FormField(
            value = descEn,
            onValueChange = { descEn = it.take(300) },
            label = suiteUiStr(isHi, "विवरण", "Description"),
            singleLine = false,
            maxLines = 3,
            isHindi = isHi
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = suiteUiStr(isHi, "वापसी प्रभाव:", "Withdrawal Effect:"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ConsentPurposeEffectKind.entries.forEach { kind ->
                    GlassChip(
                        label = suiteUiStr(isHi, kind.labelHi, kind.labelEn),
                        selected = effectKind == kind,
                        onClick = { effectKind = kind }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = required, onCheckedChange = { required = it })
            Text(
                text = suiteUiStr(isHi, "प्रवेश के लिए आवश्यक चिह्नित करें", "Mark as required for admission"),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BulkMarkConsentDialog(
    isHi: Boolean,
    purposes: List<ConsentPurposeDefinition>,
    targetStudents: List<StudentEntity>,
    classLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (ConsentPurposeDefinition, ConsentChannel) -> Unit
) {
    var selectedPurpose by remember { mutableStateOf(purposes.first()) }
    var selectedChannel by remember { mutableStateOf(ConsentChannel.PAPER_FORM) }

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "बल्क सहमति दर्ज करें", "Bulk Mark Consent Received"),
        confirmLabel = suiteUiFmt(isHi, "पुष्टि करें ({0})", "Confirm ({0})", targetStudents.size),
        onConfirm = { onConfirm(selectedPurpose, selectedChannel) },
        confirmEnabled = targetStudents.isNotEmpty(),
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        StatusMessageBox(
            tone = StatusMessageTone.INFO,
            message = suiteUiFmt(
                isHi,
                "पूर्वावलोकन: {0} के {1} सक्रिय छात्रों के लिए सहमति 'प्राप्त' चिह्नित होगी (बाद में Undo उपलब्ध है)।",
                "Preview: {1} active student(s) in {0} will be marked GIVEN (Undo is available right after).",
                classLabel,
                targetStudents.size
            )
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = suiteUiStr(isHi, "उद्देश्य चुनें:", "Select Purpose:"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                purposes.forEach { p ->
                    GlassChip(
                        label = p.displayName(isHi),
                        selected = selectedPurpose.key == p.key,
                        onClick = { selectedPurpose = p }
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = suiteUiStr(isHi, "माध्यम:", "Channel:"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ConsentChannel.entries.forEach { ch ->
                    GlassChip(
                        label = suiteUiStr(isHi, ch.labelHi, ch.labelEn),
                        selected = selectedChannel == ch,
                        onClick = { selectedChannel = ch }
                    )
                }
            }
        }
    }
}
