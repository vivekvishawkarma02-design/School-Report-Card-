package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ConcessionMode
import com.example.domain.CustomFeeChargeDraft
import com.example.domain.FeePaymentDraftComputation
import com.example.domain.FeePolicyCalculationResult
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.PaymentMode
import com.example.domain.SelectedOptionalSaleDraft
import com.example.domain.StockBelowZeroWarning
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OptionalItemsAndCustomChargesSection(
    currentStudentClassName: String,
    structure: FeeStructureConfig,
    selectedOptionalItems: SnapshotStateList<SelectedOptionalSaleDraft>,
    customCharges: SnapshotStateList<CustomFeeChargeDraft>,
    customChargeName: String,
    onCustomChargeNameChange: (String) -> Unit,
    customChargeAmountText: String,
    onCustomChargeAmountTextChange: (String) -> Unit,
    customChargeMonth: String,
    onCustomChargeMonthChange: (String) -> Unit,
    customChargeAddToCatalogue: Boolean,
    onCustomChargeAddToCatalogueChange: (Boolean) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val visibleCatalogue = remember(structure.optionalCatalogue, currentStudentClassName) {
        structure.optionalCatalogue.filter { item ->
            !item.hidden && (item.classFilter.isEmpty() || item.classFilter.any {
                it.equals(currentStudentClassName, ignoreCase = true)
            })
        }
    }
    val optCount = selectedOptionalItems.size + customCharges.size
    CollapsibleGlassSection(
        title = "Optional Items & Custom Charges",
        subtitle = "Catalogue add-ons and one-off charges",
        leadingIcon = Icons.Default.ShoppingBag,
        badgeText = if (optCount > 0) "$optCount Added" else null,
        initiallyExpanded = optCount > 0 || visibleCatalogue.isNotEmpty()
    ) {
        if (visibleCatalogue.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                visibleCatalogue.forEach { catItem ->
                    val selectedEntry = selectedOptionalItems.firstOrNull { it.catalogueItem.id == catItem.id }
                    GlassChip(
                        label = "${catItem.name} (Rs. ${catItem.price})",
                        selected = selectedEntry != null,
                        onClick = {
                            if (selectedEntry != null) {
                                selectedOptionalItems.remove(selectedEntry)
                            } else {
                                selectedOptionalItems.add(
                                    SelectedOptionalSaleDraft(
                                        catalogueItem = catItem,
                                        monthCode = structure.monthOrder.firstOrNull() ?: "APR",
                                        quantity = 1,
                                        unitPrice = catItem.price
                                    )
                                )
                            }
                        },
                        modifier = Modifier.testTag("fee_tick_optional_${catItem.name.lowercase()}")
                    )
                }
            }
        }

        selectedOptionalItems.forEachIndexed { idx, sel ->
            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Subtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.sm)
                ) {
                    val fontScale = LocalDensity.current.fontScale
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sel.catalogueItem.name,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            GlassChip(
                                label = sel.monthCode,
                                selected = true,
                                onClick = {
                                    val curIdx = structure.monthOrder.indexOf(sel.monthCode)
                                    val nextMonth = structure.monthOrder.getOrElse((curIdx + 1) % structure.monthOrder.size) { "APR" }
                                    selectedOptionalItems[idx] = sel.copy(monthCode = nextMonth)
                                }
                            )
                            IconButton(onClick = { selectedOptionalItems.removeAt(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove item", tint = colors.negativeAmount)
                            }
                        }
                        if (tight) {
                            GlassTextField(
                                value = sel.quantity.toString(),
                                onValueChange = { txt ->
                                    val q = txt.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                    selectedOptionalItems[idx] = sel.copy(quantity = q)
                                },
                                label = "Qty",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            GlassTextField(
                                value = sel.unitPrice.toString(),
                                onValueChange = { txt ->
                                    val p = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                                    selectedOptionalItems[idx] = sel.copy(unitPrice = p)
                                },
                                label = "Price (Rs.)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Box(modifier = Modifier.weight(1f)) {
                                    GlassTextField(
                                        value = sel.quantity.toString(),
                                        onValueChange = { txt ->
                                            val q = txt.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                            selectedOptionalItems[idx] = sel.copy(quantity = q)
                                        },
                                        label = "Qty",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }
                                Box(modifier = Modifier.weight(1.3f)) {
                                    GlassTextField(
                                        value = sel.unitPrice.toString(),
                                        onValueChange = { txt ->
                                            val p = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                                            selectedOptionalItems[idx] = sel.copy(unitPrice = p)
                                        },
                                        label = "Price (Rs.)",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))

        Text(
            text = "Other Charges (custom item not in catalogue)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    GlassTextField(
                        value = customChargeName,
                        onValueChange = onCustomChargeNameChange,
                        label = "Charge Name",
                        placeholder = "e.g., Sports Kit, ID Badge",
                        modifier = Modifier.testTag("fee_custom_charge_name_input")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = customChargeAmountText,
                                onValueChange = { onCustomChargeAmountTextChange(it.filter { ch -> ch.isDigit() }) },
                                label = "Rs.",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.testTag("fee_custom_charge_amount_input")
                            )
                        }
                        GlassChip(
                            label = customChargeMonth,
                            selected = true,
                            onClick = {
                                val curIdx = structure.monthOrder.indexOf(customChargeMonth)
                                onCustomChargeMonthChange(structure.monthOrder.getOrElse((curIdx + 1) % structure.monthOrder.size) { "APR" })
                            }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Box(modifier = Modifier.weight(1.3f)) {
                        GlassTextField(
                            value = customChargeName,
                            onValueChange = onCustomChargeNameChange,
                            label = "Charge Name",
                            placeholder = "e.g., Sports Kit, ID Badge",
                            modifier = Modifier.testTag("fee_custom_charge_name_input")
                        )
                    }
                    Box(modifier = Modifier.weight(0.9f)) {
                        GlassTextField(
                            value = customChargeAmountText,
                            onValueChange = { onCustomChargeAmountTextChange(it.filter { ch -> ch.isDigit() }) },
                            label = "Rs.",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.testTag("fee_custom_charge_amount_input")
                        )
                    }
                    GlassChip(
                        label = customChargeMonth,
                        selected = true,
                        onClick = {
                            val curIdx = structure.monthOrder.indexOf(customChargeMonth)
                            onCustomChargeMonthChange(structure.monthOrder.getOrElse((curIdx + 1) % structure.monthOrder.size) { "APR" })
                        }
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = customChargeAddToCatalogue,
                    onCheckedChange = onCustomChargeAddToCatalogueChange,
                    modifier = Modifier.testTag("fee_custom_charge_add_to_catalogue_checkbox")
                )
                Text(
                    "Add this to the catalogue",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            GlassButton(
                text = "Add Line",
                leadingIcon = Icons.Default.Add,
                onClick = {
                    val cleanName = customChargeName.trim()
                    val amt = customChargeAmountText.toIntOrNull()
                    if (cleanName.isNotBlank() && amt != null && amt > 0) {
                        customCharges.add(
                            CustomFeeChargeDraft(
                                id = UUID.randomUUID().toString().take(8),
                                name = cleanName,
                                amount = amt,
                                monthCode = customChargeMonth,
                                addToCatalogue = customChargeAddToCatalogue
                            )
                        )
                        onCustomChargeNameChange("")
                        onCustomChargeAmountTextChange("")
                        onCustomChargeAddToCatalogueChange(false)
                    }
                },
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("fee_custom_charge_add_button")
            )
        }

        customCharges.forEachIndexed { idx, cc ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${cc.name} (${cc.monthCode}) • Rs. ${cc.amount}" +
                        if (cc.addToCatalogue) " [+Catalogue]" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { customCharges.removeAt(idx) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove custom charge", tint = colors.negativeAmount)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConcessionAndCheckoutCard(
    structure: FeeStructureConfig,
    draftResult: FeePaymentDraftComputation?,
    isAdmin: Boolean,
    currentMemberName: String?,
    hasSelection: Boolean,
    belowZeroWarnings: List<StockBelowZeroWarning>,
    allowBelowZeroStockOverride: Boolean,
    onAllowBelowZeroStockOverrideChange: (Boolean) -> Unit,
    concessionMode: ConcessionMode,
    onConcessionModeChange: (ConcessionMode) -> Unit,
    concessionInputText: String,
    onConcessionInputTextChange: (String) -> Unit,
    concessionTargetLineId: String,
    onConcessionTargetLineIdChange: (String) -> Unit,
    concessionRemark: String,
    onConcessionRemarkChange: (String) -> Unit,
    adminApprovalConfirmed: Boolean,
    onAdminApprovalConfirmedChange: (Boolean) -> Unit,
    partialPaymentCustomEnabled: Boolean,
    onPartialPaymentCustomEnabledChange: (Boolean) -> Unit,
    customAmountPaidText: String,
    onCustomAmountPaidTextChange: (String) -> Unit,
    paymentMode: PaymentMode,
    onPaymentModeChange: (PaymentMode) -> Unit,
    paymentModeRef: String,
    onPaymentModeRefChange: (String) -> Unit,
    receiptNote: String,
    onReceiptNoteChange: (String) -> Unit,
    policyCalculation: FeePolicyCalculationResult? = null,
    isHindi: Boolean = false
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val subtotal = draftResult?.totalBeforeConcession ?: 0
    val concAmt = draftResult?.concessionAmount ?: 0
    val netPayable = draftResult?.netPayableAmount ?: 0
    val balAfter = draftResult?.balanceDueAfterPayment ?: 0

    GlassCard(intensity = GlassIntensity.Regular) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Icon(
                Icons.Default.LocalOffer,
                contentDescription = null,
                tint = colors.primaryAccent,
                modifier = Modifier.size(18.dp)
            )
            AdaptiveTitleText(
                text = "Concession & Payment Checkout",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = "No Concession",
                selected = concessionMode == ConcessionMode.NONE,
                onClick = {
                    onConcessionModeChange(ConcessionMode.NONE)
                    onConcessionInputTextChange("")
                }
            )
            GlassChip(
                label = "In Rupees (Rs.)",
                selected = concessionMode == ConcessionMode.RUPEES,
                onClick = { onConcessionModeChange(ConcessionMode.RUPEES) },
                modifier = Modifier.testTag("fee_concession_mode_rs")
            )
            GlassChip(
                label = "Percentage (%)",
                selected = concessionMode == ConcessionMode.PERCENTAGE,
                onClick = { onConcessionModeChange(ConcessionMode.PERCENTAGE) },
                modifier = Modifier.testTag("fee_concession_mode_pct")
            )
        }

        if (concessionMode != ConcessionMode.NONE) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        GlassTextField(
                            value = concessionInputText,
                            onValueChange = { onConcessionInputTextChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                            label = if (concessionMode == ConcessionMode.PERCENTAGE) "Concession %" else "Concession Rs.",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.testTag("fee_concession_value_input")
                        )
                        GlassTextField(
                            value = concessionRemark,
                            onValueChange = onConcessionRemarkChange,
                            label = "Mandatory Remark *",
                            placeholder = "sibling / teacher's child",
                            modifier = Modifier.testTag("fee_concession_remark_input")
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = concessionInputText,
                                onValueChange = { onConcessionInputTextChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                                label = if (concessionMode == ConcessionMode.PERCENTAGE) "Concession %" else "Concession Rs.",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.testTag("fee_concession_value_input")
                            )
                        }
                        Box(modifier = Modifier.weight(1.4f)) {
                            GlassTextField(
                                value = concessionRemark,
                                onValueChange = onConcessionRemarkChange,
                                label = "Mandatory Remark *",
                                placeholder = "sibling / teacher's child",
                                modifier = Modifier.testTag("fee_concession_remark_input")
                            )
                        }
                    }
                }
            }

            val currentLines = draftResult?.draftLines.orEmpty()
            if (currentLines.size > 1) {
                Text("Apply Concession On:", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = "Whole Receipt",
                        selected = concessionTargetLineId.isBlank(),
                        onClick = { onConcessionTargetLineIdChange("") }
                    )
                    currentLines.forEach { li ->
                        GlassChip(
                            label = li.title,
                            selected = concessionTargetLineId == li.lineId,
                            onClick = { onConcessionTargetLineIdChange(li.lineId) }
                        )
                    }
                }
            }

            if (draftResult?.requiresAdminApprovalForConcession == true) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Subtle,
                    tintOverride = colors.warningMoneyDueContainer,
                    borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Text(
                            text = "Owner Approval Required: Concession (${String.format("%.1f", draftResult.effectiveConcessionPercent)}%) exceeds the ${structure.maxConcessionPercentWithoutAdminApproval}% limit.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.warningMoneyDue
                        )
                        if (isAdmin) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = adminApprovalConfirmed,
                                    onCheckedChange = onAdminApprovalConfirmedChange
                                )
                                Text(
                                    "Approve as Owner (${currentMemberName ?: "Owner"})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Text(
                                text = "Only the Owner can approve concessions above ${structure.maxConcessionPercentWithoutAdminApproval}%.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.negativeAmount
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))

        // Totals Breakdown Box
        GlassSurface(
            shape = RoundedCornerShape(radii.md),
            intensity = GlassIntensity.Subtle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(spacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (policyCalculation != null && (
                        policyCalculation.siblingDiscountTotalRupees > 0 ||
                            policyCalculation.scholarshipConcessionTotalRupees > 0 ||
                            policyCalculation.lateFineComputedRupees > 0 ||
                            policyCalculation.refundableCautionTotalRupees > 0
                        )
                ) {
                    PolicyCheckoutBreakdownRows(
                        calculation = policyCalculation,
                        isHindi = isHindi
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Before Concession:", style = MaterialTheme.typography.bodyMedium)
                    Text("Rs. $subtotal", fontWeight = FontWeight.SemiBold)
                }
                if (concAmt > 0) {
                    val autoRemarkFallback = listOfNotNull(
                        if ((policyCalculation?.siblingDiscountTotalRupees ?: 0) > 0) "Sibling discount" else null,
                        policyCalculation?.appliedConcessionType?.name?.takeIf { it.isNotBlank() && (policyCalculation.scholarshipConcessionTotalRupees > 0) }
                    ).joinToString(" + ").ifBlank { "Policy discount" }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Less Concession (${concessionRemark.ifBlank { autoRemarkFallback }}):",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.positiveAmount
                        )
                        Text(
                            "- Rs. $concAmt",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.positiveAmount
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Net Payable Amount:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Rs. $netPayable",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                }
                if (balAfter > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Remaining Balance on Selected Cells (Stays Due):",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negativeAmount,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "Rs. $balAfter",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negativeAmount,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Partial Payment toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Checkbox(
                checked = partialPaymentCustomEnabled,
                onCheckedChange = {
                    onPartialPaymentCustomEnabledChange(it)
                    if (it && customAmountPaidText.isBlank()) {
                        onCustomAmountPaidTextChange(netPayable.toString())
                    }
                },
                modifier = Modifier.testTag("fee_partial_payment_checkbox")
            )
            Text(
                text = "Partial Payment (enter less than payable; balance stays due on cells)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }
        if (partialPaymentCustomEnabled) {
            GlassTextField(
                value = customAmountPaidText,
                onValueChange = { onCustomAmountPaidTextChange(it.filter { ch -> ch.isDigit() }) },
                label = "Actual Amount Paid Now (Rs.) *",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("fee_partial_payment_amount_input")
            )
        }

        Text("Payment Mode:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            PaymentMode.entries.forEach { mode ->
                GlassChip(
                    label = mode.label,
                    selected = paymentMode == mode,
                    onClick = { onPaymentModeChange(mode) },
                    modifier = Modifier.testTag("fee_payment_mode_${mode.wireValue.lowercase()}")
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (paymentMode != PaymentMode.CASH) {
                        GlassTextField(
                            value = paymentModeRef,
                            onValueChange = onPaymentModeRefChange,
                            label = "${paymentMode.label} Ref / Cheque No."
                        )
                    }
                    GlassTextField(
                        value = receiptNote,
                        onValueChange = onReceiptNoteChange,
                        label = "Receipt Note (optional)"
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (paymentMode != PaymentMode.CASH) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = paymentModeRef,
                                onValueChange = onPaymentModeRefChange,
                                label = "${paymentMode.label} Ref / Cheque No."
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1.2f)) {
                        GlassTextField(
                            value = receiptNote,
                            onValueChange = onReceiptNoteChange,
                            label = "Receipt Note (optional)"
                        )
                    }
                }
            }
        }

        if (draftResult?.validationError != null && hasSelection) {
            Text(
                text = draftResult.validationError,
                color = colors.negativeAmount,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (belowZeroWarnings.isNotEmpty()) {
            GlassSurface(
                tintOverride = colors.negativeAmountContainer,
                borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(radii.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fee_below_zero_stock_warning")
            ) {
                Column(
                    modifier = Modifier.padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Low stock warning",
                            tint = colors.negativeAmount,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Low Stock Warning (Below Zero)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.negativeAmount
                        )
                    }
                    belowZeroWarnings.forEach { w ->
                        Text(
                            text = "• ${w.itemName}: Available ${w.availableStock}, Selling ${w.requestedQty} (Projected: ${w.projectedStock})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                    if (isAdmin) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onAllowBelowZeroStockOverrideChange(!allowBelowZeroStockOverride) }
                        ) {
                            Checkbox(
                                checked = allowBelowZeroStockOverride,
                                onCheckedChange = onAllowBelowZeroStockOverrideChange,
                                modifier = Modifier.testTag("fee_stock_override_checkbox")
                            )
                            Text(
                                text = "Owner Override: Allow selling below zero stock",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Text(
                            text = "Reduce quantity, add Stock In, or ask the Owner to override.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.negativeAmount
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CancelFeeReceiptDialog(
    target: FeeReceiptRecord,
    onDismiss: () -> Unit,
    onConfirmCancel: (FeeReceiptRecord, String, (Boolean, String?) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Cancel Receipt ${target.receiptNumber}",
        confirmLabel = "Confirm Cancel",
        dismissLabel = "Keep Receipt",
        isDestructiveConfirm = true,
        confirmTestTag = "fee_cancel_confirm_button",
        onConfirm = {
            onConfirmCancel(target, reason) { ok, e ->
                if (ok) onDismiss() else err = e
            }
        }
    ) {
        if (!err.isNullOrBlank()) {
            Text(err!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            text = "Receipt ${target.receiptNumber} (Rs. ${target.amountPaid}) will stay visible as CANCELLED in the register and audit log, and its fee cells will become DUE again so you can issue a corrected receipt.",
            style = MaterialTheme.typography.bodySmall
        )
        GlassTextField(
            value = reason,
            onValueChange = { reason = it },
            label = "Mandatory Reason for Cancellation *",
            placeholder = "e.g., Wrong month ticked / Cheque bounced",
            modifier = Modifier.testTag("fee_cancel_reason_input")
        )
    }
}

@Composable
internal fun FeeWhatsAppSentDialog(
    studentName: String,
    e164: String,
    msgTypeLabel: String,
    onDismiss: () -> Unit,
    onConfirmSent: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Sent on WhatsApp?",
        confirmLabel = "Yes, Mark Sent",
        dismissLabel = "Not Sent",
        onConfirm = onConfirmSent
    ) {
        Text(
            "Did you send the $msgTypeLabel message to $studentName's guardian ($e164)? Tap 'Yes, Mark Sent' to record the date and time.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
