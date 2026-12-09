package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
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
import com.example.domain.DiscountStackingMode
import com.example.domain.FeeHeadType
import com.example.domain.FeePolicyEngine
import com.example.domain.InstallmentPartSpec
import com.example.domain.InstallmentPlanSpec
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFineCapMode
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.OneTimeAdmissionFeePolicySpec
import com.example.domain.OneTimeFeeHeadSpec
import com.example.domain.OneTimeStudentApplicability
import com.example.domain.PartialAllocationMode
import com.example.domain.PolicyDiscountValueMode
import com.example.domain.SessionMonthCode
import com.example.domain.SiblingDetectionMode
import com.example.domain.SiblingDiscountPolicySpec
import com.example.domain.SiblingDiscountTier
import com.example.domain.SiblingRecipientOrder
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private fun paiseToInputText(paise: Long): String =
    if (paise > 0L) (paise / 100L).toString() else ""

private fun bpsToPercentInputText(bps: Int): String =
    if (bps > 0) FeePolicyEngine.formatBpsPercent(bps) else ""

private fun parsePercentToBps(raw: String): Int {
    val parsed = raw.trim().toDoubleOrNull() ?: return 0
    return (parsed * 100.0).roundToInt().coerceIn(0, 10_000)
}

private fun parseRupeesToPaise(raw: String): Long {
    val parsed = raw.trim().toDoubleOrNull() ?: return 0L
    return (parsed * 100.0).roundToInt().toLong().coerceAtLeast(0L)
}

private val STANDARD_HEAD_KEYS: List<Pair<String, String>> = listOf(
    FeeHeadType.TUITION.key to "Tuition",
    FeeHeadType.TRANSPORT.key to "Transport",
    FeeHeadType.EXAM_UT1.key to "UT 1",
    FeeHeadType.EXAM_UT2.key to "UT 2",
    FeeHeadType.EXAM_HY.key to "Half-Yearly",
    FeeHeadType.EXAM_YEARLY.key to "Yearly Exam"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LateFinePolicyEditorDialog(
    initial: LateFinePolicySpec,
    isHindi: Boolean,
    onSave: (LateFinePolicySpec) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember(initial) { mutableStateOf(initial.mode) }
    var rateText by remember(initial) {
        mutableStateOf(
            if (initial.mode.isPercentage) bpsToPercentInputText(initial.percentBps)
            else paiseToInputText(initial.amountPaise)
        )
    }
    var graceDaysText by remember(initial) {
        mutableStateOf(if (initial.graceDays > 0) initial.graceDays.toString() else "")
    }
    var dueDayText by remember(initial) {
        mutableStateOf(if (initial.defaultDueDayOfMonth > 0) initial.defaultDueDayOfMonth.toString() else "")
    }
    var capMode by remember(initial) { mutableStateOf(initial.maxCapMode) }
    var capValueText by remember(initial) {
        mutableStateOf(
            when (initial.maxCapMode) {
                LateFineCapMode.NONE -> ""
                LateFineCapMode.FIXED_AMOUNT -> paiseToInputText(initial.maxCapPaise)
                LateFineCapMode.PERCENT_OF_FEE -> bpsToPercentInputText(initial.maxCapPercentBps)
            }
        )
    }
    var selectedHeads by remember(initial) { mutableStateOf(initial.includedHeads.toSet()) }
    var waivableByOwnerOrAdmin by remember(initial) { mutableStateOf(initial.waivableByOwnerOrAdmin) }
    var allowFeeEditorWaive by remember(initial) { mutableStateOf(initial.allowFeeEditorWaive) }
    var useHolidayCalendar by remember(initial) { mutableStateOf(initial.useSchoolHolidayCalendar) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "विलंब शुल्क नियम (Late Fine)" else "Late Fine Rule",
        subtitle = if (isHindi) {
            "नियत तिथि के बाद बकाया शुल्क पर जुड़ने वाला विलंब शुल्क सेट करें"
        } else {
            "Configure late fine applied to overdue fee balances"
        },
        confirmLabel = if (isHindi) "नियम लागू करें" else "Apply Rule",
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        confirmTestTag = "late_fine_editor_confirm",
        onConfirm = {
            val amountPaise = if (mode.isPercentage) 0L else parseRupeesToPaise(rateText)
            val percentBps = if (mode.isPercentage) parsePercentToBps(rateText) else 0
            val grace = graceDaysText.trim().toIntOrNull()?.coerceIn(0, 365) ?: 0
            val dueDay = dueDayText.trim().toIntOrNull() ?: 0
            if (dueDay !in 0..28 && dueDayText.isNotBlank()) {
                errorMsg = if (isHindi) "नियत दिन 1 से 28 के बीच होना चाहिए।" else "Due day must be between 1 and 28."
                return@GlassDialog
            }
            if (!mode.isPercentage && amountPaise <= 0L) {
                errorMsg = if (isHindi) "कृपया ₹0 से अधिक विलंब शुल्क राशि दर्ज करें।" else "Please enter a fine amount greater than ₹0."
                return@GlassDialog
            }
            if (mode.isPercentage && percentBps <= 0) {
                errorMsg = if (isHindi) "कृपया 0% से अधिक प्रतिशत दर्ज करें।" else "Please enter a fine percentage greater than 0%."
                return@GlassDialog
            }
            val capPaise = if (capMode == LateFineCapMode.FIXED_AMOUNT) parseRupeesToPaise(capValueText) else 0L
            val capPctBps = if (capMode == LateFineCapMode.PERCENT_OF_FEE) parsePercentToBps(capValueText) else 0
            if (capMode == LateFineCapMode.FIXED_AMOUNT && capPaise <= 0L) {
                errorMsg = if (isHindi) "अधिकतम सीमा राशि ₹0 से अधिक होनी चाहिए।" else "Max cap amount must be greater than ₹0."
                return@GlassDialog
            }
            if (capMode == LateFineCapMode.PERCENT_OF_FEE && capPctBps <= 0) {
                errorMsg = if (isHindi) "अधिकतम प्रतिशत सीमा 0% से अधिक होनी चाहिए।" else "Max cap percentage must be greater than 0%."
                return@GlassDialog
            }
            onSave(
                initial.copy(
                    enabled = true,
                    mode = mode,
                    amountPaise = amountPaise,
                    percentBps = percentBps,
                    graceDays = grace,
                    defaultDueDayOfMonth = dueDay.coerceIn(0, 28),
                    maxCapMode = capMode,
                    maxCapPaise = capPaise,
                    maxCapPercentBps = capPctBps,
                    includedHeads = selectedHeads.toList(),
                    waivableByOwnerOrAdmin = waivableByOwnerOrAdmin,
                    allowFeeEditorWaive = allowFeeEditorWaive,
                    useSchoolHolidayCalendar = useHolidayCalendar
                )
            )
        },
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMsg)
        }

        Text(
            text = if (isHindi) "विलंब शुल्क प्रकार चुनें" else "Calculation Mode",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LateFineMode.entries.forEach { m ->
                GlassChip(
                    label = if (isHindi) m.labelHi else m.labelEn,
                    selected = mode == m,
                    onClick = {
                        if (mode.isPercentage != m.isPercentage) rateText = ""
                        mode = m
                        errorMsg = null
                    },
                    modifier = Modifier.testTag("late_fine_mode_${m.wireValue}")
                )
            }
        }

        GlassTextField(
            value = rateText,
            onValueChange = {
                rateText = it
                errorMsg = null
            },
            label = if (mode.isPercentage) {
                if (isHindi) "दर (%)" else "Fine Rate (%)"
            } else {
                if (isHindi) "विलंब शुल्क राशि (₹)" else "Fine Amount (₹)"
            },
            placeholder = if (mode.isPercentage) {
                if (isHindi) "उदा. 2" else "e.g. 2"
            } else {
                if (isHindi) "उदा. 50" else "e.g. 50"
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("late_fine_rate_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = dueDayText,
                    onValueChange = { dueDayText = it.filter(Char::isDigit).take(2); errorMsg = null },
                    label = if (isHindi) "मासिक नियत दिन (1–28)" else "Monthly due day (1–28)",
                    placeholder = "e.g. 10",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("late_fine_due_day_input")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = graceDaysText,
                    onValueChange = { graceDaysText = it.filter(Char::isDigit).take(3); errorMsg = null },
                    label = if (isHindi) "छूट दिन (Grace)" else "Grace days",
                    placeholder = "e.g. 5",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("late_fine_grace_days_input")
                )
            }
        }

        Text(
            text = if (isHindi) "अधिकतम सीमा (Max Cap)" else "Maximum Cap",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LateFineCapMode.entries.forEach { c ->
                GlassChip(
                    label = if (isHindi) c.labelHi else c.labelEn,
                    selected = capMode == c,
                    onClick = {
                        capMode = c
                        capValueText = ""
                        errorMsg = null
                    }
                )
            }
        }
        if (capMode != LateFineCapMode.NONE) {
            GlassTextField(
                value = capValueText,
                onValueChange = { capValueText = it; errorMsg = null },
                label = if (capMode == LateFineCapMode.FIXED_AMOUNT) {
                    if (isHindi) "अधिकतम सीमा राशि (₹)" else "Max Cap Amount (₹)"
                } else {
                    if (isHindi) "अधिकतम प्रतिशत (%)" else "Max Cap Percentage (%)"
                },
                placeholder = if (capMode == LateFineCapMode.FIXED_AMOUNT) "e.g. 500" else "e.g. 25",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("late_fine_cap_value_input")
            )
        }

        Text(
            text = if (isHindi) "लागू शुल्क मद (खाली = सभी सामान्य मद)" else "Applicable Fee Heads (empty = all standard heads)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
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
            Checkbox(
                checked = waivableByOwnerOrAdmin,
                onCheckedChange = { waivableByOwnerOrAdmin = it }
            )
            Text(
                text = if (isHindi) "Owner / Admin कारण सहित विलंब शुल्क माफ़ कर सकते हैं" else "Owner / Admin can waive fine with reason",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = allowFeeEditorWaive,
                onCheckedChange = { allowFeeEditorWaive = it }
            )
            Text(
                text = if (isHindi) "फ़ीस क्लर्क (Fees Edit) को भी माफ़ करने की अनुमति दें" else "Allow Fee Editors to waive fine at counter",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = useHolidayCalendar,
                onCheckedChange = { useHolidayCalendar = it }
            )
            Text(
                text = if (isHindi) "स्कूल अवकाश कैलेंडर के दिन गिनती से बाहर रखें" else "Exclude school calendar holidays when counting days",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InstallmentPolicyEditorDialog(
    initial: InstallmentPolicySpec,
    classNames: List<String>,
    isHindi: Boolean,
    onSave: (InstallmentPolicySpec) -> Unit,
    onDismiss: () -> Unit
) {
    val plans = remember(initial) { mutableStateListOf<InstallmentPlanSpec>().apply { addAll(initial.plans) } }
    var classAssignments by remember(initial) { mutableStateOf(initial.classPlanAssignments) }
    var partialMode by remember(initial) { mutableStateOf(initial.partialAllocationMode) }

    var newPlanName by remember { mutableStateOf("") }
    var newPartLabel by remember { mutableStateOf("") }
    var newPartShareOrRupees by remember { mutableStateOf("") }
    var newPartIsFixedRupees by remember { mutableStateOf(false) }
    var newPartDueDate by remember { mutableStateOf("") }
    var editingPlanIndex by remember { mutableStateOf(if (plans.isNotEmpty()) 0 else -1) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "किस्त योजनाएँ (Installments)" else "Installment Plans",
        subtitle = if (isHindi) {
            "सत्र को किस्तों में बाँटें (मासिक शुल्क ग्रिड के साथ या स्थान पर)"
        } else {
            "Define installment plans with due dates and % or ₹ shares"
        },
        confirmLabel = if (isHindi) "योजनाएँ लागू करें" else "Apply Plans",
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        confirmTestTag = "installment_editor_confirm",
        onConfirm = {
            if (plans.isEmpty()) {
                errorMsg = if (isHindi) "कम से कम एक किस्त योजना जोड़ें।" else "Add at least one installment plan."
                return@GlassDialog
            }
            if (plans.any { it.parts.isEmpty() }) {
                errorMsg = if (isHindi) "प्रत्येक योजना में कम से कम 1 किस्त जोड़ें।" else "Each plan must contain at least 1 installment part."
                return@GlassDialog
            }
            onSave(
                initial.copy(
                    enabled = true,
                    plans = plans.toList(),
                    classPlanAssignments = classAssignments,
                    partialAllocationMode = partialMode
                )
            )
        },
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMsg)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = newPlanName,
                    onValueChange = { newPlanName = it; errorMsg = null },
                    label = if (isHindi) "नई किस्त योजना का नाम" else "New Plan Name",
                    placeholder = if (isHindi) "उदा. Quarterly / 2-Term" else "e.g. Quarterly Plan",
                    modifier = Modifier.testTag("installment_new_plan_name")
                )
            }
            GlassButton(
                text = if (isHindi) "जोड़ें" else "Add",
                leadingIcon = Icons.Default.Add,
                variant = GlassButtonVariant.Secondary,
                onClick = {
                    val clean = newPlanName.trim()
                    if (clean.isBlank()) {
                        errorMsg = if (isHindi) "योजना का नाम लिखें।" else "Enter a plan name."
                    } else {
                        val id = "plan_${UUID.randomUUID().toString().take(6)}"
                        plans.add(InstallmentPlanSpec(id = id, name = clean))
                        editingPlanIndex = plans.lastIndex
                        newPlanName = ""
                        errorMsg = null
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("installment_add_plan_button")
            )
        }

        if (plans.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                plans.forEachIndexed { idx, plan ->
                    GlassChip(
                        label = "${plan.name} (${plan.parts.size})",
                        selected = editingPlanIndex == idx,
                        onClick = { editingPlanIndex = idx }
                    )
                }
            }
        }

        val activePlan = plans.getOrNull(editingPlanIndex)
        if (activePlan != null) {
            GlassCard(modifier = Modifier.fillMaxWidth(), intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activePlan.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = {
                                val removedId = activePlan.id
                                plans.removeAt(editingPlanIndex)
                                classAssignments = classAssignments.filterValues { it != removedId }
                                editingPlanIndex = plans.lastIndex
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove plan")
                        }
                    }

                    activePlan.parts.forEachIndexed { pIdx, part ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val amtText = if (part.fixedAmountPaise > 0L) {
                                "₹${part.fixedAmountPaise / 100L}"
                            } else {
                                "${FeePolicyEngine.formatBpsPercent(part.shareBps)}%"
                            }
                            Text(
                                text = "${pIdx + 1}. ${part.label} • $amtText${if (part.dueDateIso.isNotBlank()) " • ${part.dueDateIso}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val updatedParts = activePlan.parts.toMutableList().apply { removeAt(pIdx) }
                                        .mapIndexed { i, it -> it.copy(partIndex = i + 1) }
                                    plans[editingPlanIndex] = activePlan.copy(parts = updatedParts)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove part", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider()

                    GlassTextField(
                        value = newPartLabel,
                        onValueChange = { newPartLabel = it; errorMsg = null },
                        label = if (isHindi) "किस्त नाम" else "Part Label",
                        placeholder = if (isHindi) "उदा. Installment 1" else "e.g. Q1 / Term 1",
                        modifier = Modifier.testTag("installment_part_label")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassChip(
                            label = if (isHindi) "प्रतिशत (%)" else "Percentage (%)",
                            selected = !newPartIsFixedRupees,
                            onClick = { newPartIsFixedRupees = false }
                        )
                        GlassChip(
                            label = if (isHindi) "निश्चित राशि (₹)" else "Fixed Amount (₹)",
                            selected = newPartIsFixedRupees,
                            onClick = { newPartIsFixedRupees = true }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = newPartShareOrRupees,
                                onValueChange = { newPartShareOrRupees = it; errorMsg = null },
                                label = if (newPartIsFixedRupees) "Amount (₹)" else "Share (%)",
                                placeholder = if (newPartIsFixedRupees) "e.g. 5000" else "e.g. 50",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.testTag("installment_part_value")
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = newPartDueDate,
                                onValueChange = { newPartDueDate = it.trim(); errorMsg = null },
                                label = if (isHindi) "नियत तिथि (YYYY-MM-DD)" else "Due Date (YYYY-MM-DD)",
                                placeholder = "YYYY-MM-DD",
                                modifier = Modifier.testTag("installment_part_due_date")
                            )
                        }
                    }

                    GlassButton(
                        text = if (isHindi) "किस्त भाग जोड़ें" else "Add Installment Part",
                        leadingIcon = Icons.Default.Add,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            val lbl = newPartLabel.trim()
                            val shareBps = if (!newPartIsFixedRupees) parsePercentToBps(newPartShareOrRupees) else 0
                            val fixedPaise = if (newPartIsFixedRupees) parseRupeesToPaise(newPartShareOrRupees) else 0L
                            if (lbl.isBlank() || (shareBps <= 0 && fixedPaise <= 0L)) {
                                errorMsg = if (isHindi) "किस्त नाम और राशि/प्रतिशत दर्ज करें।" else "Enter part label and share % or ₹ amount."
                                return@GlassButton
                            }
                            if (newPartDueDate.isNotBlank() && !newPartDueDate.matches(Regex("^20\\d{2}-[01]\\d-[0-3]\\d$"))) {
                                errorMsg = if (isHindi) "तिथि YYYY-MM-DD प्रारूप में लिखें।" else "Use YYYY-MM-DD date format."
                                return@GlassButton
                            }
                            val nextIdx = activePlan.parts.size + 1
                            val newPart = InstallmentPartSpec(
                                partIndex = nextIdx,
                                label = lbl,
                                shareBps = shareBps,
                                fixedAmountPaise = fixedPaise,
                                dueDateIso = newPartDueDate,
                                coveredMonths = SessionMonthCode.defaultAprilToMarchOrder
                            )
                            plans[editingPlanIndex] = activePlan.copy(parts = activePlan.parts + newPart)
                            newPartLabel = ""
                            newPartShareOrRupees = ""
                            newPartDueDate = ""
                            errorMsg = null
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("installment_add_part_button")
                    )

                    if (classNames.isNotEmpty()) {
                        Text(
                            text = if (isHindi) "इस योजना से जुड़ने वाली कक्षाएँ चुनें:" else "Assign to classes:",
                            style = MaterialTheme.typography.labelMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            classNames.forEach { cls ->
                                val assignedToActive = classAssignments[cls] == activePlan.id
                                GlassChip(
                                    label = cls,
                                    selected = assignedToActive,
                                    onClick = {
                                        classAssignments = if (assignedToActive) {
                                            classAssignments - cls
                                        } else {
                                            classAssignments + (cls to activePlan.id)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = if (isHindi) "आंशिक भुगतान आवंटन नियम" else "Partial Payment Allocation",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PartialAllocationMode.entries.forEach { pm ->
                GlassChip(
                    label = if (isHindi) pm.labelHi else pm.labelEn,
                    selected = partialMode == pm,
                    onClick = { partialMode = pm }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SiblingDiscountPolicyEditorDialog(
    initial: SiblingDiscountPolicySpec,
    isHindi: Boolean,
    onSave: (SiblingDiscountPolicySpec) -> Unit,
    onDismiss: () -> Unit
) {
    var detectionMode by remember(initial) { mutableStateOf(initial.detectionMode) }
    var recipientOrder by remember(initial) { mutableStateOf(initial.recipientOrder) }
    var stackingMode by remember(initial) { mutableStateOf(initial.stackingMode) }
    val tiers = remember(initial) { mutableStateListOf<SiblingDiscountTier>().apply { addAll(initial.tiers) } }
    var selectedHeads by remember(initial) { mutableStateOf(initial.applicableHeads.toSet()) }

    var nextOrder by remember { mutableStateOf((tiers.maxOfOrNull { it.siblingOrder } ?: 1) + 1) }
    var tierMode by remember { mutableStateOf(PolicyDiscountValueMode.PERCENT) }
    var tierValueText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "भाई-बहन छूट नियम (Sibling Discount)" else "Sibling Discount Rule",
        subtitle = if (isHindi) {
            "एक ही परिवार के बच्चों के लिए स्तर-वार छूट सेट करें"
        } else {
            "Configure family sibling tiers, detection & stacking rules"
        },
        confirmLabel = if (isHindi) "नियम लागू करें" else "Apply Rule",
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        confirmTestTag = "sibling_editor_confirm",
        onConfirm = {
            if (tiers.isEmpty()) {
                errorMsg = if (isHindi) "कम से कम एक भाई-बहन छूट स्तर जोड़ें।" else "Add at least one sibling discount tier."
                return@GlassDialog
            }
            onSave(
                initial.copy(
                    enabled = true,
                    detectionMode = detectionMode,
                    tiers = tiers.sortedBy { it.siblingOrder },
                    applicableHeads = selectedHeads.toList(),
                    recipientOrder = recipientOrder,
                    stackingMode = stackingMode
                )
            )
        },
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMsg)
        }

        StatusMessageBox(
            tone = StatusMessageTone.INFO,
            icon = Icons.Default.Info,
            message = if (isHindi) {
                "मोबाइल या पिता नाम से मिले सुझाव बिना स्टाफ़ पुष्टि के स्वतः लागू नहीं होते।"
            } else {
                "Heuristic matches (same mobile / father) are shown as suggestions and never auto-apply without confirmation."
            }
        )

        tiers.forEachIndexed { idx, t ->
            val desc = if (t.mode == PolicyDiscountValueMode.PERCENT) {
                "${FeePolicyEngine.formatBpsPercent(t.percentBps)}%"
            } else {
                "₹${t.flatAmountPaise / 100L}"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "${t.siblingOrder}nd/rd/th बच्चा: $desc" else "Child #${t.siblingOrder}: $desc",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                IconButton(
                    onClick = { tiers.removeAt(idx) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove tier")
                }
            }
        }

        Text(
            text = if (isHindi) "छूट स्तर जोड़ें" else "Add Sibling Tier",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(2, 3, 4).forEach { ord ->
                GlassChip(
                    label = when (ord) {
                        2 -> if (isHindi) "2nd बच्चा" else "2nd child"
                        3 -> if (isHindi) "3rd बच्चा" else "3rd child"
                        else -> if (isHindi) "4th+ बच्चा" else "4th+ child"
                    },
                    selected = nextOrder == ord,
                    onClick = { nextOrder = ord }
                )
            }
            PolicyDiscountValueMode.entries.forEach { vm ->
                GlassChip(
                    label = if (isHindi) vm.labelHi else vm.labelEn,
                    selected = tierMode == vm,
                    onClick = { tierMode = vm; tierValueText = "" }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = tierValueText,
                    onValueChange = { tierValueText = it; errorMsg = null },
                    label = if (tierMode == PolicyDiscountValueMode.PERCENT) "Discount (%)" else "Discount (₹)",
                    placeholder = if (tierMode == PolicyDiscountValueMode.PERCENT) "e.g. 25" else "e.g. 300",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("sibling_tier_value_input")
                )
            }
            GlassButton(
                text = if (isHindi) "जोड़ें" else "Add",
                leadingIcon = Icons.Default.Add,
                variant = GlassButtonVariant.Secondary,
                onClick = {
                    val pctBps = if (tierMode == PolicyDiscountValueMode.PERCENT) parsePercentToBps(tierValueText) else 0
                    val flatPaise = if (tierMode == PolicyDiscountValueMode.FLAT_PAISE) parseRupeesToPaise(tierValueText) else 0L
                    if (pctBps <= 0 && flatPaise <= 0L) {
                        errorMsg = if (isHindi) "कृपया वैध छूट मान दर्ज करें।" else "Enter a discount value greater than 0."
                        return@GlassButton
                    }
                    tiers.removeAll { it.siblingOrder == nextOrder }
                    tiers.add(
                        SiblingDiscountTier(
                            siblingOrder = nextOrder,
                            mode = tierMode,
                            percentBps = pctBps,
                            flatAmountPaise = flatPaise
                        )
                    )
                    tierValueText = ""
                    nextOrder = (nextOrder + 1).coerceAtMost(4)
                    errorMsg = null
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("sibling_add_tier_button")
            )
        }

        Text(
            text = if (isHindi) "पहचान व क्रम नियम" else "Detection & Recipient Order",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SiblingDetectionMode.entries.forEach { dm ->
                GlassChip(
                    label = if (isHindi) dm.labelHi else dm.labelEn,
                    selected = detectionMode == dm,
                    onClick = { detectionMode = dm }
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SiblingRecipientOrder.entries.forEach { ro ->
                GlassChip(
                    label = if (isHindi) ro.labelHi else ro.labelEn,
                    selected = recipientOrder == ro,
                    onClick = { recipientOrder = ro }
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiscountStackingMode.entries.forEach { sm ->
                GlassChip(
                    label = if (isHindi) sm.labelHi else sm.labelEn,
                    selected = stackingMode == sm,
                    onClick = { stackingMode = sm }
                )
            }
        }

        Text(
            text = if (isHindi) "लागू शुल्क मद (खाली = ट्यूशन व सामान्य मद)" else "Applicable Heads (empty = standard fee heads)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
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
    }
}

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
        title = if (isHindi) "छात्रवृत्ति / छूट प्रकार" else "Scholarship / Concession Types",
        subtitle = if (isHindi) {
            "योग्यता, आर्थिक सहायता, स्टाफ़ वार्ड या RTE जैसी छूट जोड़ें"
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
                "₹${spec.flatAmountPaise / 100L}"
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
                    Icon(Icons.Default.Delete, contentDescription = "Remove concession type")
                }
            }
        }

        HorizontalDivider()

        GlassTextField(
            value = newName,
            onValueChange = { newName = it; errorMsg = null },
            label = if (isHindi) "नया छात्रवृत्ति / छूट नाम" else "New Concession / Scholarship Name",
            placeholder = if (isHindi) "उदा. Merit Scholarship / Staff Ward" else "e.g. Merit Scholarship",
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
            label = if (newMode == PolicyDiscountValueMode.PERCENT) "Percentage (%)" else "Flat Amount (₹)",
            placeholder = if (newMode == PolicyDiscountValueMode.PERCENT) "e.g. 50" else "e.g. 500",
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
                text = if (isHindi) "Owner/Admin अनुमोदन आवश्यक" else "Requires Owner/Admin approval",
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
        title = if (isHindi) "प्रवेश / एकमुश्त शुल्क मद (M9)" else "Admission / One-Time Fees (M9)",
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${head.name} • ₹${head.defaultAmountPaise / 100L}$refundLabel",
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
                    Icon(Icons.Default.Delete, contentDescription = "Remove head")
                }
            }
        }

        HorizontalDivider()

        GlassTextField(
            value = newHeadName,
            onValueChange = { newHeadName = it; errorMsg = null },
            label = if (isHindi) "एकमुश्त शुल्क मद नाम" else "One-Time Fee Head Name",
            placeholder = if (isHindi) "उदा. Admission Fee / Caution Money" else "e.g. Admission Fee / Caution Money",
            modifier = Modifier.testTag("one_time_new_name_input")
        )

        GlassTextField(
            value = newHeadAmountText,
            onValueChange = { newHeadAmountText = it; errorMsg = null },
            label = if (isHindi) "डिफ़ॉल्ट राशि (₹)" else "Default Amount (₹)",
            placeholder = "e.g. 2000",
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
                text = if (isHindi) "वापसी योग्य सुरक्षा / कॉशन मनी (Refundable)" else "Refundable Caution / Security Deposit",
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
                    errorMsg = if (isHindi) "नाम और ₹0 से अधिक राशि दर्ज करें।" else "Enter head name and amount greater than ₹0."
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
