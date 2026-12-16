package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.design.AppDatePickerField
import com.example.data.StudentEntity
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.StockFeeChargeMode
import com.example.domain.StockInLineDraft
import com.example.domain.StockIssueLineDraft
import com.example.domain.StockMoneyFormat
import com.example.domain.StockRecipientType
import com.example.domain.StockSupplier
import com.example.domain.StockTransactionType
import com.example.domain.StockUnifiedItemSummary
import com.example.domain.StudentLifecycle
import com.example.domain.TeacherProfile
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockIssueAndSellTabContent(
    isHindi: Boolean,
    canEdit: Boolean,
    canEditFees: Boolean,
    summaries: List<StockUnifiedItemSummary>,
    students: List<StudentEntity>,
    teachers: List<TeacherProfile>,
    classNames: List<String>,
    onSubmitIssue: (
        recipientType: StockRecipientType,
        student: StudentEntity?,
        staffId: String,
        classKey: String,
        recipientName: String,
        lines: List<StockIssueLineDraft>,
        feeChargeMode: StockFeeChargeMode,
        paymentMode: PaymentMode,
        note: String,
        onDone: () -> Unit
    ) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    var recipientType by remember { mutableStateOf(StockRecipientType.STUDENT) }
    var studentQuery by remember { mutableStateOf("") }
    var selectedStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var selectedTeacher by remember { mutableStateOf<TeacherProfile?>(null) }
    var selectedClass by remember { mutableStateOf(classNames.firstOrNull().orEmpty()) }
    var feeChargeMode by remember { mutableStateOf(StockFeeChargeMode.FREE) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var note by remember { mutableStateOf("") }

    var pickedSummaryId by remember { mutableStateOf(summaries.firstOrNull()?.item?.id.orEmpty()) }
    var pickedVariantKey by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    val cart = remember { mutableStateListOf<StockIssueLineDraft>() }

    val activeStudents = remember(students) { students.filter { StudentLifecycle.isActive(it) } }
    val matchingStudents = remember(activeStudents, studentQuery) {
        val q = studentQuery.trim().lowercase()
        if (q.isEmpty()) activeStudents.take(6)
        else activeStudents.filter {
            it.name.lowercase().contains(q) || it.admNo.lowercase().contains(q) || it.className.lowercase().contains(q)
        }.take(6)
    }
    val pickedSummary = summaries.firstOrNull { it.item.id == pickedSummaryId } ?: summaries.firstOrNull()
    val cartTotalPaise = cart.sumOf { it.lineTotalPaise }

    if (!canEdit) {
        Column(modifier = Modifier.padding(spacing.md)) {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                icon = Icons.Default.Info,
                title = p10Label(isHindi, "केवल देखने की अनुमति", "View-only access"),
                message = p10Label(isHindi, "स्टॉक जारी या बेचने के लिए स्टॉक संपादन अनुमति चाहिए।", "Stock edit permission is required to issue or sell items.")
            )
        }
        return
    }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_issue_tab"),
        contentPadding = PaddingValues(start = spacing.md, top = spacing.sm, end = spacing.md, bottom = scrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        item(key = "recipient_card") {
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = p10Label(isHindi, "1. प्राप्तकर्ता चुनें", "1. Select Recipient"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(StockRecipientType.STUDENT, StockRecipientType.STAFF, StockRecipientType.CLASS_SECTION).forEach { rt ->
                            GlassChip(
                                label = p10Label(isHindi, rt.labelHi, rt.labelEn),
                                selected = recipientType == rt,
                                onClick = {
                                    recipientType = rt
                                    if (rt != StockRecipientType.STUDENT) feeChargeMode = StockFeeChargeMode.FREE
                                }
                            )
                        }
                    }

                    when (recipientType) {
                        StockRecipientType.STUDENT -> {
                            GlassTextField(
                                value = studentQuery,
                                onValueChange = { studentQuery = it },
                                label = p10Label(isHindi, "सक्रिय छात्र खोजें (नाम / प्रवेश सं.)", "Search active student (name / adm no)"),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                matchingStudents.forEach { stu ->
                                    GlassChip(
                                        label = "${stu.name} (${stu.className})",
                                        selected = selectedStudent?.id == stu.id,
                                        onClick = { selectedStudent = stu }
                                    )
                                }
                            }
                            val chosenStudent = selectedStudent
                            if (chosenStudent != null) {
                                StatusChip(
                                    text = p10Label(
                                        isHindi,
                                        "चयनित: ${chosenStudent.name} • ${chosenStudent.className}-${chosenStudent.section}",
                                        "Selected: ${chosenStudent.name} • ${chosenStudent.className}-${chosenStudent.section}"
                                    ),
                                    tone = StatusMessageTone.SUCCESS
                                )
                            }
                        }
                        StockRecipientType.STAFF -> {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                teachers.filter { it.active }.take(12).forEach { t ->
                                    GlassChip(
                                        label = t.name,
                                        selected = selectedTeacher?.id == t.id,
                                        onClick = { selectedTeacher = t }
                                    )
                                }
                            }
                        }
                        StockRecipientType.CLASS_SECTION -> {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                classNames.forEach { cls ->
                                    GlassChip(
                                        label = cls,
                                        selected = selectedClass == cls,
                                        onClick = { selectedClass = cls }
                                    )
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        item(key = "add_line_card") {
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = p10Label(isHindi, "2. वस्तुएँ जोड़ें", "2. Add Items"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (summaries.isEmpty()) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = p10Label(isHindi, "पहले 'वस्तुएँ' टैब में स्टॉक वस्तु जोड़ें।", "Add stock items in the Items tab first.")
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summaries.take(20).forEach { s ->
                                GlassChip(
                                    label = "${s.item.name} (${s.currentStock})",
                                    selected = pickedSummary?.item?.id == s.item.id,
                                    onClick = {
                                        pickedSummaryId = s.item.id
                                        pickedVariantKey = s.item.variants.firstOrNull()?.key.orEmpty()
                                    }
                                )
                            }
                        }
                        if (pickedSummary != null && pickedSummary.item.trackBySize && pickedSummary.item.variants.isNotEmpty()) {
                            Text(
                                text = p10Label(isHindi, "साइज़ / प्रकार चुनें", "Select Size / Variant"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                pickedSummary.item.variants.forEach { v ->
                                    val bal = pickedSummary.variantBalances.firstOrNull { it.variantKey == v.key }?.currentQty ?: 0
                                    GlassChip(
                                        label = "${v.label} ($bal)",
                                        selected = pickedVariantKey == v.key,
                                        onClick = { pickedVariantKey = v.key }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it.filter(Char::isDigit) },
                                label = p10Label(isHindi, "मात्रा", "Qty"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = p10Label(isHindi, "सूची में जोड़ें", "Add Line"),
                                leadingIcon = Icons.Default.Add,
                                variant = GlassButtonVariant.Secondary,
                                enabled = pickedSummary != null && (qtyText.toIntOrNull() ?: 0) > 0,
                                onClick = {
                                    val s = pickedSummary ?: return@GlassButton
                                    val q = qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                    val vOpt = s.item.variants.firstOrNull { it.key == pickedVariantKey }
                                    val price = s.item.effectiveSellingPricePaise(pickedVariantKey)
                                    cart.add(
                                        StockIssueLineDraft(
                                            itemId = s.item.id,
                                            itemName = s.item.name,
                                            variantKey = vOpt?.key.orEmpty(),
                                            variantLabel = vOpt?.label.orEmpty(),
                                            quantity = q,
                                            unitPricePaise = price,
                                            feeHeadId = s.item.feeHeadId
                                        )
                                    )
                                    qtyText = "1"
                                }
                            )
                        }
                    }

                    if (cart.isNotEmpty()) {
                        HorizontalDivider()
                        cart.forEachIndexed { idx, line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${line.itemName}${if (line.variantLabel.isNotBlank()) " (${line.variantLabel})" else ""} × ${line.quantity}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = StockMoneyFormat.formatCurrency(line.lineTotalPaise),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { cart.removeAt(idx) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove line", tint = colors.negativeAmount)
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "billing_card") {
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = p10Label(isHindi, "3. शुल्क / भुगतान विकल्प", "3. Billing & Submit"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (recipientType == StockRecipientType.STUDENT) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                StockFeeChargeMode.FREE,
                                StockFeeChargeMode.ADD_TO_FEE_DUES,
                                StockFeeChargeMode.COLLECT_NOW
                            ).forEach { mode ->
                                if (mode == StockFeeChargeMode.COLLECT_NOW && !canEditFees) return@forEach
                                GlassChip(
                                    label = p10Label(isHindi, mode.labelHi, mode.labelEn),
                                    selected = feeChargeMode == mode,
                                    onClick = { feeChargeMode = mode }
                                )
                            }
                        }
                        if (feeChargeMode == StockFeeChargeMode.COLLECT_NOW) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PaymentMode.entries.forEach { pm ->
                                    GlassChip(
                                        label = pm.label,
                                        selected = paymentMode == pm,
                                        onClick = { paymentMode = pm }
                                    )
                                }
                            }
                        }
                    }
                    GlassTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = p10Label(isHindi, "टिप्पणी (वैकल्पिक)", "Note (optional)"),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val totalLabel = if (feeChargeMode == StockFeeChargeMode.FREE) {
                        p10Label(isHindi, "निःशुल्क जारी (${cart.sumOf { it.quantity }} इकाई)", "Free Issue (${cart.sumOf { it.quantity }} qty)")
                    } else {
                        p10Label(
                            isHindi,
                            "कुल राशि: ${StockMoneyFormat.formatCurrency(cartTotalPaise)}",
                            "Total: ${StockMoneyFormat.formatCurrency(cartTotalPaise)}"
                        )
                    }
                    Text(
                        text = totalLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    val ready = cart.isNotEmpty() && when (recipientType) {
                        StockRecipientType.STUDENT -> selectedStudent != null
                        StockRecipientType.STAFF -> selectedTeacher != null
                        StockRecipientType.CLASS_SECTION -> selectedClass.isNotBlank()
                        else -> false
                    }
                    GlassButton(
                        text = p10Label(isHindi, "पुष्टि करें और सहेजें", "Confirm & Post"),
                        leadingIcon = Icons.Default.Check,
                        variant = GlassButtonVariant.Primary,
                        enabled = ready,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_issue_submit_btn"),
                        onClick = {
                            val rName = when (recipientType) {
                                StockRecipientType.STUDENT -> selectedStudent?.name.orEmpty()
                                StockRecipientType.STAFF -> selectedTeacher?.name.orEmpty()
                                StockRecipientType.CLASS_SECTION -> selectedClass
                                else -> ""
                            }
                            onSubmitIssue(
                                recipientType,
                                selectedStudent,
                                selectedTeacher?.id.orEmpty(),
                                selectedClass,
                                rName,
                                cart.toList(),
                                feeChargeMode,
                                paymentMode,
                                note
                            ) {
                                cart.clear()
                                note = ""
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockMultiLineInDialog(
    isHindi: Boolean,
    summaries: List<StockUnifiedItemSummary>,
    suppliers: List<StockSupplier>,
    onDismiss: () -> Unit,
    onSubmit: (
        lines: List<StockInLineDraft>,
        supplierId: String,
        supplierName: String,
        invoiceNo: String,
        dateIso: String,
        note: String
    ) -> Unit
) {
    var selectedSupplierId by remember { mutableStateOf("") }
    var supplierName by remember { mutableStateOf("") }
    var invoiceNo by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var note by remember { mutableStateOf("") }

    val initialItem = summaries.firstOrNull()
    var pickedId by remember { mutableStateOf(initialItem?.item?.id.orEmpty()) }
    var pickedVariantKey by remember {
        mutableStateOf(initialItem?.item?.variants?.firstOrNull()?.key.orEmpty())
    }
    var qtyText by remember { mutableStateOf("10") }
    var unitCostText by remember {
        mutableStateOf(
            initialItem?.item?.defaultCostPaise?.takeIf { it > 0L }
                ?.let { StockMoneyFormat.formatRupees(it) }
                .orEmpty()
        )
    }
    val lines = remember { mutableStateListOf<StockInLineDraft>() }

    val picked = summaries.firstOrNull { it.item.id == pickedId } ?: summaries.firstOrNull()
    val runningTotalPaise = lines.sumOf { it.quantity.toLong() * it.unitCostPaise }
    val fontScale = LocalDensity.current.fontScale

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्टॉक खरीद", "Record Purchase (Stock-In)"),
        confirmLabel = p10Label(isHindi, "खरीद सहेजें (${lines.size})", "Save Stock-In (${lines.size})"),
        confirmEnabled = lines.isNotEmpty(),
        onConfirm = { onSubmit(lines.toList(), selectedSupplierId, supplierName, invoiceNo, dateIso, note) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "stock_in_confirm_button",
        dismissTestTag = "stock_in_dismiss_button"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (suppliers.any { it.active }) {
                Text(
                    text = p10Label(isHindi, "सहेजे गए आपूर्तिकर्ता", "Saved Suppliers"),
                    style = MaterialTheme.typography.labelMedium,
                    color = AppTheme.colors.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    suppliers.filter { it.active }.take(8).forEach { sup ->
                        GlassChip(
                            label = sup.name,
                            selected = selectedSupplierId == sup.id,
                            onClick = {
                                selectedSupplierId = sup.id
                                supplierName = sup.name
                            }
                        )
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackSupplierRow = maxWidth < 340.dp || fontScale >= 1.5f
                if (stackSupplierRow) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassTextField(
                            value = supplierName,
                            onValueChange = { supplierName = it; selectedSupplierId = "" },
                            label = p10Label(isHindi, "आपूर्तिकर्ता", "Supplier"),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stock_in_supplier_input")
                        )
                        GlassTextField(
                            value = invoiceNo,
                            onValueChange = { invoiceNo = it },
                            label = p10Label(isHindi, "बिल सं.", "Invoice No"),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stock_in_invoice_input")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassTextField(
                            value = supplierName,
                            onValueChange = { supplierName = it; selectedSupplierId = "" },
                            label = p10Label(isHindi, "आपूर्तिकर्ता", "Supplier"),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_in_supplier_input")
                        )
                        GlassTextField(
                            value = invoiceNo,
                            onValueChange = { invoiceNo = it },
                            label = p10Label(isHindi, "बिल सं.", "Invoice No"),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_in_invoice_input")
                        )
                    }
                }
            }

            AppDatePickerField(
                isoDateValue = dateIso,
                onIsoDateSelected = { selected -> if (selected.isNotBlank()) dateIso = selected },
                label = p10Label(isHindi, "खरीद तिथि", "Purchase Date"),
                isHindi = isHindi,
                allowClear = false,
                fieldTestTag = "stock_in_date_field"
            )

            Text(
                text = p10Label(isHindi, "वस्तु चुनें", "Select Item"),
                style = MaterialTheme.typography.labelMedium,
                color = AppTheme.colors.textSecondary
            )
            if (summaries.isEmpty()) {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    message = p10Label(isHindi, "पहले स्टॉक वस्तु जोड़ें।", "Add stock items first.")
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summaries.take(15).forEach { s ->
                        GlassChip(
                            label = s.item.name,
                            selected = picked?.item?.id == s.item.id,
                            onClick = {
                                pickedId = s.item.id
                                pickedVariantKey = s.item.variants.firstOrNull()?.key.orEmpty()
                                if (s.item.defaultCostPaise > 0L) {
                                    unitCostText = StockMoneyFormat.formatRupees(s.item.defaultCostPaise)
                                }
                            }
                        )
                    }
                }
            }

            if (picked != null && picked.item.trackBySize && picked.item.variants.isNotEmpty()) {
                Text(
                    text = p10Label(isHindi, "साइज़ / प्रकार चुनें", "Select Size / Variant"),
                    style = MaterialTheme.typography.labelMedium,
                    color = AppTheme.colors.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    picked.item.variants.forEach { v ->
                        GlassChip(
                            label = v.label,
                            selected = pickedVariantKey == v.key,
                            onClick = { pickedVariantKey = v.key }
                        )
                    }
                }
            }

            val addLineAction: () -> Unit = {
                val s = picked
                if (s != null) {
                    val q = qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val costPaise = StockMoneyFormat.parseRupeesToPaise(unitCostText)
                    val vOpt = s.item.variants.firstOrNull { it.key == pickedVariantKey }
                    lines.add(
                        StockInLineDraft(
                            itemId = s.item.id,
                            itemName = s.item.name,
                            variantKey = vOpt?.key.orEmpty(),
                            variantLabel = vOpt?.label.orEmpty(),
                            quantity = q,
                            unitCostPaise = costPaise
                        )
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackQtyCost = maxWidth < 340.dp || fontScale >= 1.5f
                if (stackQtyCost) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it.filter(Char::isDigit) },
                                label = p10Label(isHindi, "मात्रा", "Qty"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.8f)
                                    .testTag("stock_in_qty_input")
                            )
                            GlassTextField(
                                value = unitCostText,
                                onValueChange = { unitCostText = it },
                                label = p10Label(isHindi, "लागत/इकाई (₹)", "Unit Cost (₹)"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stock_in_unit_cost_input")
                            )
                        }
                        GlassButton(
                            text = p10Label(isHindi, "पंक्ति जोड़ें (+)", "Add Line (+)"),
                            leadingIcon = Icons.Default.Add,
                            variant = GlassButtonVariant.Secondary,
                            enabled = picked != null && (qtyText.toIntOrNull() ?: 0) > 0,
                            onClick = addLineAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("stock_in_add_line_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it.filter(Char::isDigit) },
                            label = p10Label(isHindi, "मात्रा", "Qty"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("stock_in_qty_input")
                        )
                        GlassTextField(
                            value = unitCostText,
                            onValueChange = { unitCostText = it },
                            label = p10Label(isHindi, "लागत/इकाई (₹)", "Unit Cost (₹)"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_in_unit_cost_input")
                        )
                        GlassButton(
                            text = "+",
                            variant = GlassButtonVariant.Secondary,
                            enabled = picked != null && (qtyText.toIntOrNull() ?: 0) > 0,
                            onClick = addLineAction,
                            modifier = Modifier
                                .widthIn(min = 52.dp)
                                .heightIn(min = 48.dp)
                                .testTag("stock_in_add_line_button")
                        )
                    }
                }
            }

            if (lines.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = p10Label(isHindi, "जोड़ी गई पंक्तियाँ (${lines.size})", "Added Lines (${lines.size})"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppTheme.colors.textSecondary
                )
                lines.forEachIndexed { idx, line ->
                    val lineTotal = line.quantity.toLong() * line.unitCostPaise
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${line.itemName}${if (line.variantLabel.isNotBlank()) " (${line.variantLabel})" else ""} × ${line.quantity}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = AppTheme.colors.textPrimary
                            )
                            Text(
                                text = "${StockMoneyFormat.formatCurrency(line.unitCostPaise)} / इकाई = ${StockMoneyFormat.formatCurrency(lineTotal)}".let {
                                    if (isHindi) it
                                    else "${StockMoneyFormat.formatCurrency(line.unitCostPaise)} each = ${StockMoneyFormat.formatCurrency(lineTotal)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AppTheme.colors.textSecondary
                            )
                        }
                        IconButton(
                            onClick = { lines.removeAt(idx) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = p10Label(isHindi, "पंक्ति हटाएँ", "Remove line"),
                                tint = AppTheme.colors.negativeAmount
                            )
                        }
                    }
                }
                Text(
                    text = p10Label(
                        isHindi,
                        "कुल खरीद राशि: ${StockMoneyFormat.formatCurrency(runningTotalPaise)}",
                        "Running Total: ${StockMoneyFormat.formatCurrency(runningTotalPaise)}"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.primaryAccent,
                    modifier = Modifier.testTag("stock_in_total_text")
                )
            }

            GlassTextField(
                value = note,
                onValueChange = { note = it },
                label = p10Label(isHindi, "टिप्पणी", "Note"),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stock_in_note_input")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockReturnOrDamageDialog(
    isHindi: Boolean,
    txType: StockTransactionType,
    summary: StockUnifiedItemSummary,
    onDismiss: () -> Unit,
    onConfirm: (variantKey: String, variantLabel: String, qty: Int, reason: String) -> Unit
) {
    var variantKey by remember { mutableStateOf(summary.item.variants.firstOrNull()?.key.orEmpty()) }
    var qtyText by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, txType.hindiLabel, txType.englishLabel) + " — " + summary.item.name,
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        confirmEnabled = (qtyText.toIntOrNull() ?: 0) > 0 && (!txType.requiresReason || reason.trim().isNotEmpty()),
        onConfirm = {
            val vOpt = summary.item.variants.firstOrNull { it.key == variantKey }
            onConfirm(variantKey, vOpt?.label.orEmpty(), qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1, reason.trim())
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (summary.item.trackBySize && summary.item.variants.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.item.variants.forEach { v ->
                        GlassChip(label = v.label, selected = variantKey == v.key, onClick = { variantKey = v.key })
                    }
                }
            }
            GlassTextField(
                value = qtyText,
                onValueChange = { qtyText = it.filter(Char::isDigit) },
                label = p10Label(isHindi, "मात्रा", "Quantity"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = reason,
                onValueChange = { reason = it },
                label = p10Label(
                    isHindi,
                    if (txType.requiresReason) "कारण *" else "कारण / टिप्पणी",
                    if (txType.requiresReason) "Reason *" else "Reason / Note"
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
