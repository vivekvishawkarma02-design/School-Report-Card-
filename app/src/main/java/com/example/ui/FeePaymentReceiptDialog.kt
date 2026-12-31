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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import java.util.UUID
import com.example.domain.i18n.suiteUiFmt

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
    onCustomChargeAddToCatalogueChange: (Boolean) -> Unit,
    isHindi: Boolean = false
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
        title = p10Label(isHindi, "वैकल्पिक आइटम व अतिरिक्त शुल्क", "Optional Items & Custom Charges"),
        subtitle = p10Label(isHindi, "कैटलॉग ऐड-ऑन और एकमुश्त शुल्क", "Catalogue add-ons and one-off charges"),
        leadingIcon = Icons.Default.ShoppingBag,
        badgeText = if (optCount > 0) p10Fmt(isHindi, "{0} जोड़े गए", "{0} Added", optCount) else null,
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
                        label = "${catItem.name} (${formatIndianRupees(catItem.price)})",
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
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = spacing.xs)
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
                                Icon(Icons.Default.Delete, contentDescription = p10Label(isHindi, "आइटम हटाएँ", "Remove item"), tint = colors.negativeAmount)
                            }
                        }
                        if (tight) {
                            FormField(
                                value = sel.quantity.toString(),
                                onValueChange = { txt ->
                                    val q = txt.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                    selectedOptionalItems[idx] = sel.copy(quantity = q)
                                },
                                label = p10Label(isHindi, "मात्रा", "Qty"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            FormField(
                                value = sel.unitPrice.toString(),
                                onValueChange = { txt ->
                                    val p = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                                    selectedOptionalItems[idx] = sel.copy(unitPrice = p)
                                },
                                label = p10Label(isHindi, "मूल्य (₹)", "Price (₹)"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Box(modifier = Modifier.weight(1f)) {
                                    FormField(
                                        value = sel.quantity.toString(),
                                        onValueChange = { txt ->
                                            val q = txt.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                            selectedOptionalItems[idx] = sel.copy(quantity = q)
                                        },
                                        label = p10Label(isHindi, "मात्रा", "Qty"),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }
                                Box(modifier = Modifier.weight(1.3f)) {
                                    FormField(
                                        value = sel.unitPrice.toString(),
                                        onValueChange = { txt ->
                                            val p = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                                            selectedOptionalItems[idx] = sel.copy(unitPrice = p)
                                        },
                                        label = p10Label(isHindi, "मूल्य (₹)", "Price (₹)"),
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
            text = p10Label(isHindi, "अन्य शुल्क (कैटलॉग में नहीं)", "Other Charges (custom item not in catalogue)"),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    FormField(
                        value = customChargeName,
                        onValueChange = onCustomChargeNameChange,
                        label = p10Label(isHindi, "शुल्क का नाम", "Charge Name"),
                        placeholder = p10Label(isHindi, "उदा. स्पोर्ट्स किट, आईडी बैज", "e.g., Sports Kit, ID Badge"),
                        fieldTestTag = "fee_custom_charge_name_input"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = customChargeAmountText,
                                onValueChange = { onCustomChargeAmountTextChange(it.filter { ch -> ch.isDigit() }) },
                                label = p10Label(isHindi, "राशि (₹)", "Amount (₹)"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                fieldTestTag = "fee_custom_charge_amount_input"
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
                        FormField(
                            value = customChargeName,
                            onValueChange = onCustomChargeNameChange,
                            label = p10Label(isHindi, "शुल्क का नाम", "Charge Name"),
                            placeholder = p10Label(isHindi, "उदा. स्पोर्ट्स किट, आईडी बैज", "e.g., Sports Kit, ID Badge"),
                            fieldTestTag = "fee_custom_charge_name_input"
                        )
                    }
                    Box(modifier = Modifier.weight(0.9f)) {
                        FormField(
                            value = customChargeAmountText,
                            onValueChange = { onCustomChargeAmountTextChange(it.filter { ch -> ch.isDigit() }) },
                            label = p10Label(isHindi, "राशि (₹)", "Amount (₹)"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            fieldTestTag = "fee_custom_charge_amount_input"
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
                    p10Label(isHindi, "इसे कैटलॉग में जोड़ें", "Add this to the catalogue"),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            GlassButton(
                text = p10Label(isHindi, "लाइन जोड़ें", "Add Line"),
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
                    text = "${cc.name} (${cc.monthCode}) • ${formatIndianRupees(cc.amount)}" +
                        if (cc.addToCatalogue) p10Label(isHindi, " [+कैटलॉग]", " [+Catalogue]") else "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { customCharges.removeAt(idx) }) {
                    Icon(Icons.Default.Delete, contentDescription = p10Label(isHindi, "अतिरिक्त शुल्क हटाएँ", "Remove custom charge"), tint = colors.negativeAmount)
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
    isHindi: Boolean = false,
    onOpenUpiQrDialog: (() -> Unit)? = null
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
                text = p10Label(isHindi, "छूट व भुगतान चेकआउट", "Concession & Payment Checkout"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = p10Label(isHindi, "कोई छूट नहीं", "No Concession"),
                selected = concessionMode == ConcessionMode.NONE,
                onClick = {
                    onConcessionModeChange(ConcessionMode.NONE)
                    onConcessionInputTextChange("")
                }
            )
            GlassChip(
                label = p10Label(isHindi, "रुपये में (₹)", "In Rupees (Rs.)"),
                selected = concessionMode == ConcessionMode.RUPEES,
                onClick = { onConcessionModeChange(ConcessionMode.RUPEES) },
                modifier = Modifier.testTag("fee_concession_mode_rs")
            )
            GlassChip(
                label = p10Label(isHindi, "प्रतिशत (%)", "Percentage (%)"),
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
                        FormField(
                            value = concessionInputText,
                            onValueChange = { onConcessionInputTextChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                            label = if (concessionMode == ConcessionMode.PERCENTAGE) p10Label(isHindi, "छूट %", "Concession %") else p10Label(isHindi, "छूट ₹", "Concession ₹"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            fieldTestTag = "fee_concession_value_input",
                            isHindi = isHindi
                        )
                        FormField(
                            value = concessionRemark,
                            onValueChange = onConcessionRemarkChange,
                            label = p10Label(isHindi, "अनिवार्य टिप्पणी *", "Mandatory Remark *"),
                            placeholder = p10Label(isHindi, "भाई-बहन / शिक्षक संतान", "sibling / teacher's child"),
                            fieldTestTag = "fee_concession_remark_input",
                            isHindi = isHindi
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = concessionInputText,
                                onValueChange = { onConcessionInputTextChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                                label = if (concessionMode == ConcessionMode.PERCENTAGE) p10Label(isHindi, "छूट %", "Concession %") else p10Label(isHindi, "छूट ₹", "Concession ₹"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                fieldTestTag = "fee_concession_value_input",
                                isHindi = isHindi
                            )
                        }
                        Box(modifier = Modifier.weight(1.4f)) {
                            FormField(
                                value = concessionRemark,
                                onValueChange = onConcessionRemarkChange,
                                label = p10Label(isHindi, "अनिवार्य टिप्पणी *", "Mandatory Remark *"),
                                placeholder = p10Label(isHindi, "भाई-बहन / शिक्षक संतान", "sibling / teacher's child"),
                                fieldTestTag = "fee_concession_remark_input",
                                isHindi = isHindi
                            )
                        }
                    }
                }
            }

            val currentLines = draftResult?.draftLines.orEmpty()
            if (currentLines.size > 1) {
                Text(p10Label(isHindi, "छूट इस पर लागू करें:", "Apply Concession On:"), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "पूरी रसीद", "Whole Receipt"),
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
                            text = p10Fmt(
                                isHindi,
                                "स्वामी की अनुमति आवश्यक: छूट ({0}%) {1}% सीमा से अधिक है।",
                                "Owner Approval Required: Concession ({0}%) exceeds the {1}% limit.",
                                String.format("%.1f", draftResult.effectiveConcessionPercent),
                                structure.maxConcessionPercentWithoutAdminApproval
                            ),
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
                                    p10Fmt(isHindi, "स्वामी के रूप में स्वीकृत करें ({0})", "Approve as Owner ({0})", currentMemberName ?: p10Label(isHindi, "स्वामी", "Owner")),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Text(
                                text = p10Fmt(isHindi, "केवल स्वामी ही {0}% से अधिक की छूट स्वीकृत कर सकते हैं।", "Only the Owner can approve concessions above {0}%.", structure.maxConcessionPercentWithoutAdminApproval),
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
                    Text(
                        p10Label(isHindi, "छूट से पहले कुल:", "Total Before Concession:"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(formatIndianRupees(subtotal), fontWeight = FontWeight.SemiBold)
                }
                if (concAmt > 0) {
                    val autoRemarkFallback = listOfNotNull(
                        if ((policyCalculation?.siblingDiscountTotalRupees ?: 0) > 0) {
                            p10Label(isHindi, "भाई-बहन छूट", "Sibling discount")
                        } else null,
                        policyCalculation?.appliedConcessionType?.name?.takeIf {
                            it.isNotBlank() && (policyCalculation.scholarshipConcessionTotalRupees > 0)
                        }
                    ).joinToString(" + ").ifBlank { p10Label(isHindi, "नीति छूट", "Policy discount") }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Text(
                            suiteUiFmt(isHindi, "घटाई गई छूट ({0}):", "Less Concession ({0}):", concessionRemark.ifBlank { autoRemarkFallback }),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.positiveAmount,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "- ${formatIndianRupees(concAmt)}",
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
                        p10Label(isHindi, "शुद्ध देय राशि:", "Net Payable Amount:"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatIndianRupees(netPayable),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                }
                if (balAfter > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Text(
                            p10Label(
                                isHindi,
                                "चुने हुए माह पर शेष बकाया (बाद में देय):",
                                "Remaining Balance on Selected Cells (Stays Due):"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negativeAmount,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            formatIndianRupees(balAfter),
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
                text = p10Label(isHindi, "आंशिक भुगतान (देय से कम राशि दर्ज करें; शेष बकाया रहेगा)", "Partial Payment (enter less than payable; balance stays due on cells)"),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }
        if (partialPaymentCustomEnabled) {
            FormField(
                value = customAmountPaidText,
                onValueChange = { onCustomAmountPaidTextChange(it.filter { ch -> ch.isDigit() }) },
                label = p10Label(isHindi, "अभी प्राप्त वास्तविक राशि (₹) *", "Actual Amount Paid Now (₹) *"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                fieldTestTag = "fee_partial_payment_amount_input",
                isHindi = isHindi
            )
        }

        Text(p10Label(isHindi, "भुगतान माध्यम:", "Payment Mode:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            PaymentMode.entries.forEach { mode ->
                val modeIcon = when (mode) {
                    PaymentMode.CASH -> Icons.Default.Payments
                    PaymentMode.UPI -> Icons.Default.QrCode2
                    PaymentMode.CHEQUE -> Icons.Default.ReceiptLong
                    PaymentMode.OTHER -> Icons.Default.AccountBalance
                }
                GlassChip(
                    label = localizePaymentMode(mode, isHindi),
                    selected = paymentMode == mode,
                    leadingIcon = modeIcon,
                    onClick = { onPaymentModeChange(mode) },
                    modifier = Modifier.testTag("fee_payment_mode_${mode.wireValue.lowercase()}")
                )
            }
        }

        if (onOpenUpiQrDialog != null && (paymentMode == PaymentMode.UPI || isAdmin)) {
            GlassButton(
                text = if (paymentMode == PaymentMode.UPI) {
                    p10Label(isHindi, "स्कूल UPI QR दिखाएँ / सेटअप करें", "Show / Setup School UPI QR")
                } else {
                    p10Label(isHindi, "स्कूल UPI QR सेटअप", "School UPI QR Setup")
                },
                leadingIcon = Icons.Default.QrCode2,
                variant = GlassButtonVariant.Secondary,
                onClick = onOpenUpiQrDialog,
                modifier = Modifier.testTag("fee_show_upi_qr_button")
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (paymentMode != PaymentMode.CASH) {
                        FormField(
                            value = paymentModeRef,
                            onValueChange = onPaymentModeRefChange,
                            label = p10Fmt(isHindi, "{0} संदर्भ / चेक नं.", "{0} Ref / Cheque No.", localizePaymentMode(paymentMode, isHindi)),
                            isHindi = isHindi
                        )
                    }
                    FormField(
                        value = receiptNote,
                        onValueChange = onReceiptNoteChange,
                        label = p10Label(isHindi, "रसीद टिप्पणी (वैकल्पिक)", "Receipt Note (optional)"),
                        isHindi = isHindi
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (paymentMode != PaymentMode.CASH) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormField(
                                value = paymentModeRef,
                                onValueChange = onPaymentModeRefChange,
                                label = p10Fmt(isHindi, "{0} संदर्भ / चेक नं.", "{0} Ref / Cheque No.", localizePaymentMode(paymentMode, isHindi)),
                                isHindi = isHindi
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1.2f)) {
                        FormField(
                            value = receiptNote,
                            onValueChange = onReceiptNoteChange,
                            label = p10Label(isHindi, "रसीद टिप्पणी (वैकल्पिक)", "Receipt Note (optional)"),
                            isHindi = isHindi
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
                            contentDescription = p10Label(isHindi, "कम स्टॉक चेतावनी", "Low stock warning"),
                            tint = colors.negativeAmount,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = p10Label(isHindi, "कम स्टॉक चेतावनी (शून्य से नीचे)", "Low Stock Warning (Below Zero)"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.negativeAmount
                        )
                    }
                    belowZeroWarnings.forEach { w ->
                        Text(
                            text = p10Fmt(isHindi, "• {0}: उपलब्ध {1}, बिक्री {2} (शेष: {3})", "• {0}: Available {1}, Selling {2} (Projected: {3})", w.itemName, w.availableStock, w.requestedQty, w.projectedStock),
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
                                text = p10Label(isHindi, "स्वामी ओवरराइड: शून्य से कम स्टॉक बिक्री की अनुमति दें", "Owner Override: Allow selling below zero stock"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Text(
                            text = p10Label(isHindi, "मात्रा घटाएँ, स्टॉक आवक जोड़ें, या स्वामी से ओवरराइड कराएँ।", "Reduce quantity, add Stock In, or ask the Owner to override."),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.negativeAmount
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeeReceiptPreviewBottomSheet(
    receipt: FeeReceiptRecord,
    schoolName: String,
    isHindi: Boolean = false,
    orgId: String = "",
    onPrintPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val verifyCode = remember(orgId, receipt) {
        if (orgId.isBlank() || receipt.isCancelled) {
            null
        } else {
            com.example.domain.DocumentVerifyEngine.computeVerifyCode(
                orgId = orgId,
                schoolDocId = receipt.schoolId,
                docType = com.example.domain.VerifyDocType.FEE_RECEIPT,
                referenceNumber = receipt.receiptNumber,
                admNo = receipt.studentAdmNo,
                amountRupees = receipt.amountPaid
            )
        }
    }
    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "शुल्क रसीद {0}", "Fee Receipt {0}", receipt.receiptNumber),
        isHindi = isHindi,
        primaryLabel = p10Label(isHindi, "A5 रसीद पीडीएफ़ प्रिंट या शेयर करें", "Print / Share A5 Receipt PDF"),
        onPrimaryClick = {
            onPrintPdf()
            onDismiss()
        },
        primaryIcon = Icons.Default.PictureAsPdf,
        primaryTestTag = "fee_receipt_preview_pdf_btn",
        modifier = Modifier.testTag("fee_receipt_preview_sheet")
    ) {
        Text(
            text = "$schoolName • ${formatIstDateDdMmmYyyy(receipt.receiptDateIso)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        StatusChip(
            label = if (receipt.isCancelled) {
                p10Label(isHindi, "रद्द की गई रसीद", "Cancelled Receipt")
            } else {
                "${formatIndianRupees(receipt.amountPaid)} • ${localizePaymentMode(receipt.paymentMode, isHindi)}"
            },
            tone = if (receipt.isCancelled) StatusTone.ERROR else StatusTone.SUCCESS,
            leadingIcon = if (receipt.isCancelled) Icons.Default.Cancel else Icons.Default.CheckCircle,
            isHindi = isHindi
        )
        InfoCard {
            Text(
                text = "${receipt.studentName} (${receipt.className}-${receipt.section})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (receipt.studentAdmNo.isNotBlank() || receipt.fatherName.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        receipt.studentAdmNo.takeIf { it.isNotBlank() }?.let { p10Fmt(isHindi, "प्रवेश: {0}", "Adm: {0}", it) },
                        receipt.fatherName.takeIf { it.isNotBlank() }?.let { p10Fmt(isHindi, "पिता: {0}", "Father: {0}", it) }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()
            receipt.lineItems.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatIndianRupees(item.paidAllocated),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (receipt.concessionAmount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = p10Label(isHindi, "छूट", "Concession"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Text(
                        text = "- ${formatIndianRupees(receipt.concessionAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = p10Label(isHindi, "कुल भुगतान", "Total Paid"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = formatIndianRupees(receipt.amountPaid),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "${p10Label(isHindi, "प्राप्तकर्ता", "Received by")}: ${receipt.receivedByName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            verifyCode?.let { code ->
                StatusChip(
                    label = suiteUiFmt(isHindi, "सत्यापन कोड: {0}", "Verify Code: {0}", code),
                    tone = StatusTone.INFO,
                    leadingIcon = Icons.Default.QrCode2,
                    isHindi = isHindi,
                    modifier = Modifier.testTag("fee_receipt_verify_code_chip")
                )
            }
        }
    }
}

@Composable
internal fun CancelFeeReceiptDialog(
    target: FeeReceiptRecord,
    onDismiss: () -> Unit,
    onConfirmCancel: (FeeReceiptRecord, String, (Boolean, String?) -> Unit) -> Unit,
    isHindi: Boolean = false
) {
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    val reasonFocus = remember { FocusRequester() }
    val errorColors = com.example.ui.design.semanticColorsFor(StatusTone.ERROR)

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "रसीद रद्द करें {0}", "Cancel Receipt {0}", target.receiptNumber),
        confirmLabel = p10Label(isHindi, "रद्द करने की पुष्टि करें", "Confirm Cancel"),
        dismissLabel = p10Label(isHindi, "रसीद रखें", "Keep Receipt"),
        destructive = true,
        isHindi = isHindi,
        confirmTestTag = "fee_cancel_confirm_button",
        onConfirm = {
            if (reason.trim().length < 3) {
                err = p10Label(isHindi, "कम से कम 3 अक्षरों का कारण दर्ज करें।", "Please enter a cancellation reason (at least 3 characters).")
                focusFirstInvalidField(listOf(true to reasonFocus))
            } else {
                onConfirmCancel(target, reason) { ok, e ->
                    if (ok) {
                        onDismiss()
                    } else {
                        err = e
                        focusFirstInvalidField(listOf(true to reasonFocus))
                    }
                }
            }
        }
    ) {
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(DesignTokens.Radius.button),
            color = errorColors.container,
            border = BorderStroke(1.dp, errorColors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = suiteUiFmt(isHindi, "रसीद {0} ({1}) रजिस्टर व ऑडिट लॉग में रद्द दिखेगी, और इसके शुल्क मद फिर से बकाया हो जाएँगे।", "Receipt {0} ({1}) will stay visible as CANCELLED in the register and audit log, and its fee cells will become DUE again so you can issue a corrected receipt.", target.receiptNumber, formatIndianRupees(target.amountPaid)),
                style = MaterialTheme.typography.bodySmall,
                color = errorColors.content,
                modifier = Modifier.padding(DesignTokens.Spacing.md)
            )
        }
        FormField(
            value = reason,
            onValueChange = {
                reason = it
                err = null
            },
            label = p10Label(isHindi, "रद्द करने का अनिवार्य कारण *", "Mandatory Reason for Cancellation *"),
            placeholder = p10Label(isHindi, "उदा. गलत महीना चुना / चेक बाउंस", "e.g., Wrong month ticked / Cheque bounced"),
            errorText = err,
            singleLine = false,
            maxLines = 3,
            focusRequester = reasonFocus,
            fieldTestTag = "fee_cancel_reason_input",
            isHindi = isHindi
        )
    }
}

@Composable
internal fun FeeWhatsAppSentDialog(
    studentName: String,
    e164: String,
    msgTypeLabel: String,
    onDismiss: () -> Unit,
    onConfirmSent: () -> Unit,
    isHindi: Boolean = false
) {
    ConfirmDialog(
        title = p10Label(isHindi, "WhatsApp पर भेजा गया?", "Sent on WhatsApp?"),
        message = suiteUiFmt(isHindi, "क्या आपने {1} के अभिभावक ({2}) को {0} संदेश भेज दिया? तिथि व समय दर्ज करने के लिए 'हाँ, भेजा' दबाएँ।", "Did you send the {0} message to {1}'s guardian ({2})? Tap 'Yes, Mark Sent' to record the date and time.", msgTypeLabel, studentName, e164),
        confirmLabel = p10Label(isHindi, "हाँ, भेजा", "Yes, Mark Sent"),
        dismissLabel = p10Label(isHindi, "नहीं भेजा", "Not Sent"),
        isHindi = isHindi,
        onConfirm = onConfirmSent,
        onDismiss = onDismiss
    )
}
