package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ConcessionPolicySpec
import com.example.domain.ConcessionTypeSpec
import com.example.domain.FeeHeadType
import com.example.domain.FeePolicyEngine
import com.example.domain.OneTimeAdmissionFeePolicySpec
import com.example.domain.OneTimeFeeHeadSpec
import com.example.domain.OneTimeStudentApplicability
import com.example.domain.PolicyDiscountValueMode
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConcessionPolicyEditorDialog(
    initial: ConcessionPolicySpec,
    isHindi: Boolean,
    onSave: (ConcessionPolicySpec) -> Unit,
    onDismiss: () -> Unit
) {
    val types = remember(initial) { mutableStateListOf<ConcessionTypeSpec>().apply { addAll(initial.types) } }
    var capPctText by remember(initial) { mutableStateOf(initial.maxDiscountCapPercent.coerceIn(1, 100).toString()) }

    var newName by remember { mutableStateOf("") }
    var newMode by remember { mutableStateOf(PolicyDiscountValueMode.PERCENT) }
    var newValueText by remember { mutableStateOf("") }
    var newRequiresApproval by remember { mutableStateOf(true) }
    var selectedHeads by remember { mutableStateOf(setOf(FeeHeadType.TUITION.key)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "छात्रवृत्ति व छूट प्रकार" else "Scholarship / Concession Types",
        subtitle = if (isHindi) {
            "योग्यता, आर्थिक सहायता, स्टाफ़ वार्ड या आरटीई जैसी छूट जोड़ें"
        } else {
            "Configure reusable concession/scholarship categories"
        },
        confirmLabel = if (isHindi) "नियम लागू करें" else "Apply Rule",
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        confirmTestTag = "concession_editor_confirm",
        onConfirm = {
            if (types.isEmpty()) {
                errorMsg = if (isHindi) "कम से कम एक छात्रवृत्ति / छूट प्रकार जोड़ें।" else "Add at least one concession type."
                return@GlassDialog
            }
            val cap = capPctText.trim().toIntOrNull()?.coerceIn(1, 100) ?: 100
            onSave(
                initial.copy(
                    enabled = true,
                    types = types.toList(),
                    maxDiscountCapPercent = cap
                )
            )
        },
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMsg)
        }

        GlassTextField(
            value = capPctText,
            onValueChange = { capPctText = it.filter(Char::isDigit).take(3) },
            label = if (isHindi) "अधिकतम कुल छूट सीमा (%)" else "Max Combined Discount Cap (%)",
            placeholder = "100",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.testTag("concession_cap_pct_input")
        )

        types.forEachIndexed { idx, spec ->
            val vText = if (spec.mode == PolicyDiscountValueMode.PERCENT) {
                "${FeePolicyEngine.formatBpsPercent(spec.percentBps)}%"
            } else {
                formatIndianRupees(spec.flatAmountPaise / 100L)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${spec.name} • $vText",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { types.removeAt(idx) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = if (isHindi) "छूट प्रकार हटाएँ" else "Remove concession type"
                    )
                }
            }
        }

        HorizontalDivider()

        GlassTextField(
            value = newName,
            onValueChange = { newName = it; errorMsg = null },
            label = if (isHindi) "नया छात्रवृत्ति / छूट नाम" else "New Concession / Scholarship Name",
            placeholder = if (isHindi) "उदा. मेरिट छात्रवृत्ति / स्टाफ़ वार्ड" else "e.g. Merit Scholarship",
            modifier = Modifier.testTag("concession_new_name_input")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PolicyDiscountValueMode.entries.forEach { vm ->
                GlassChip(
                    label = if (isHindi) vm.labelHi else vm.labelEn,
                    selected = newMode == vm,
                    onClick = { newMode = vm; newValueText = "" }
                )
            }
        }

        GlassTextField(
            value = newValueText,
            onValueChange = { newValueText = it; errorMsg = null },
            label = if (newMode == PolicyDiscountValueMode.PERCENT) {
                if (isHindi) "प्रतिशत (%)" else "Percentage (%)"
            } else {
                if (isHindi) "निश्चित राशि (₹)" else "Flat Amount (₹)"
            },
            placeholder = if (newMode == PolicyDiscountValueMode.PERCENT) {
                if (isHindi) "उदा. 50" else "e.g. 50"
            } else {
                if (isHindi) "उदा. 500" else "e.g. 500"
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("concession_new_value_input")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            STANDARD_HEAD_KEYS.forEach { (key, label) ->
                val isSelected = key in selectedHeads
                GlassChip(
                    label = label,
                    selected = isSelected,
                    onClick = {
                        selectedHeads = if (isSelected) selectedHeads - key else selectedHeads + key
                    }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = newRequiresApproval, onCheckedChange = { newRequiresApproval = it })
            Text(
                text = if (isHindi) "प्रबंधक या व्यवस्थापक अनुमोदन आवश्यक" else "Requires Owner/Admin approval",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        GlassButton(
            text = if (isHindi) "छूट प्रकार जोड़ें" else "Add Concession Type",
            leadingIcon = Icons.Default.Add,
            variant = GlassButtonVariant.Secondary,
            onClick = {
                val cleanName = newName.trim()
                val pctBps = if (newMode == PolicyDiscountValueMode.PERCENT) parsePercentToBps(newValueText) else 0
                val flatPaise = if (newMode == PolicyDiscountValueMode.FLAT_PAISE) parseRupeesToPaise(newValueText) else 0L
                if (cleanName.isBlank() || (pctBps <= 0 && flatPaise <= 0L)) {
                    errorMsg = if (isHindi) "नाम व छूट मान दर्ज करें।" else "Enter a name and value greater than 0."
                    return@GlassButton
                }
                types.add(
                    ConcessionTypeSpec(
                        id = "conc_${UUID.randomUUID().toString().take(6)}",
                        name = cleanName,
                        mode = newMode,
                        percentBps = pctBps,
                        flatAmountPaise = flatPaise,
                        applicableHeads = selectedHeads.toList(),
                        requiresApproval = newRequiresApproval
                    )
                )
                newName = ""
                newValueText = ""
                errorMsg = null
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("concession_add_type_button")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OneTimeAdmissionPolicyEditorDialog(
    initial: OneTimeAdmissionFeePolicySpec,
    isHindi: Boolean,
    onSave: (OneTimeAdmissionFeePolicySpec) -> Unit,
    onDismiss: () -> Unit
) {
    val heads = remember(initial) { mutableStateListOf<OneTimeFeeHeadSpec>().apply { addAll(initial.heads) } }
    var newHeadName by remember { mutableStateOf("") }
    var newHeadAmountText by remember { mutableStateOf("") }
    var newApplicability by remember { mutableStateOf(OneTimeStudentApplicability.NEW_ONLY) }
    var newRefundable by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "प्रवेश व एकमुश्त शुल्क मद" else "Admission / One-Time Fees",
        subtitle = if (isHindi) {
            "प्रवेश, पंजीकरण, विकास या वापसी योग्य कॉशन मनी जैसे एकमुश्त शुल्क जोड़ें"
        } else {
            "Configure one-time charges collected once per student"
        },
        confirmLabel = if (isHindi) "नियम लागू करें" else "Apply Rule",
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        confirmTestTag = "one_time_editor_confirm",
        onConfirm = {
            if (heads.isEmpty()) {
                errorMsg = if (isHindi) "कम से कम एक एकमुश्त शुल्क मद जोड़ें।" else "Add at least one one-time fee head."
                return@GlassDialog
            }
            onSave(
                initial.copy(
                    enabled = true,
                    heads = heads.toList()
                )
            )
        },
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMsg)
        }

        heads.forEachIndexed { idx, head ->
            val refundLabel = if (head.refundable) {
                if (isHindi) " • वापसी योग्य" else " • Refundable"
            } else ""
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${head.name} • ${formatIndianRupees(head.defaultAmountPaise / 100L)}$refundLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isHindi) head.studentApplicability.labelHi else head.studentApplicability.labelEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                }
                IconButton(
                    onClick = { heads.removeAt(idx) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = if (isHindi) "शुल्क मद हटाएँ" else "Remove head"
                    )
                }
            }
        }

        HorizontalDivider()

        GlassTextField(
            value = newHeadName,
            onValueChange = { newHeadName = it; errorMsg = null },
            label = if (isHindi) "एकमुश्त शुल्क मद नाम" else "One-Time Fee Head Name",
            placeholder = if (isHindi) "उदा. प्रवेश शुल्क / कॉशन मनी" else "e.g. Admission Fee / Caution Money",
            modifier = Modifier.testTag("one_time_new_name_input")
        )

        GlassTextField(
            value = newHeadAmountText,
            onValueChange = { newHeadAmountText = it; errorMsg = null },
            label = if (isHindi) "डिफ़ॉल्ट राशि (₹)" else "Default Amount (₹)",
            placeholder = if (isHindi) "उदा. 2000" else "e.g. 2000",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("one_time_new_amount_input")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OneTimeStudentApplicability.entries.forEach { app ->
                GlassChip(
                    label = if (isHindi) app.labelHi else app.labelEn,
                    selected = newApplicability == app,
                    onClick = { newApplicability = app }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isHindi) "वापसी योग्य सुरक्षा / कॉशन मनी" else "Refundable Caution / Security Deposit",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = newRefundable,
                onCheckedChange = { newRefundable = it }
            )
        }

        GlassButton(
            text = if (isHindi) "मद जोड़ें" else "Add Fee Head",
            leadingIcon = Icons.Default.Add,
            variant = GlassButtonVariant.Secondary,
            onClick = {
                val cleanName = newHeadName.trim()
                val amountPaise = parseRupeesToPaise(newHeadAmountText)
                if (cleanName.isBlank() || amountPaise <= 0L) {
                    errorMsg = if (isHindi) "नाम और ${formatIndianRupees(0)} से अधिक राशि दर्ज करें।" else "Enter head name and amount greater than ${formatIndianRupees(0)}."
                    return@GlassButton
                }
                heads.add(
                    OneTimeFeeHeadSpec(
                        id = "ot_${UUID.randomUUID().toString().take(6)}",
                        name = cleanName,
                        defaultAmountPaise = amountPaise,
                        studentApplicability = newApplicability,
                        refundable = newRefundable
                    )
                )
                newHeadName = ""
                newHeadAmountText = ""
                newRefundable = false
                errorMsg = null
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("one_time_add_head_button")
        )
    }
}
