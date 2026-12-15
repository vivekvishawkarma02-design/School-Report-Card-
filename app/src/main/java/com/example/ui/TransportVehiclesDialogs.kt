package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudMember
import com.example.domain.CashBookEntryRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocumentType
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VehicleDocumentEditorDialog(
    existing: TransportVehicleDocumentRecord?,
    routes: List<TransportRouteRecord>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        route: TransportRouteRecord?,
        vehicleNumber: String,
        docType: VehicleDocumentType,
        docNumber: String,
        expiryDateIso: String,
        photoBase64: String,
        note: String,
        setError: (String) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    var selectedRouteId by remember { mutableStateOf(existing?.routeId ?: routes.firstOrNull()?.id.orEmpty()) }
    val selectedRoute = routes.firstOrNull { it.id == selectedRouteId }
    var vehicleNumber by remember { mutableStateOf(existing?.vehicleNumber ?: selectedRoute?.vehicleNumber.orEmpty()) }
    var docType by remember { mutableStateOf(existing?.docType ?: VehicleDocumentType.INSURANCE) }
    var docNumber by remember { mutableStateOf(existing?.documentNumber.orEmpty()) }
    var expiryDateIso by remember { mutableStateOf(existing?.expiryDateIso.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var photoBase64 by remember { mutableStateOf(existing?.photoBase64.orEmpty()) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                }
                if (!encoded.isNullOrBlank()) photoBase64 = encoded
                else errMsg = "Could not compress photo under 150 KB. Try another image."
            }
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "वाहन दस्तावेज़ जोड़ें", "Add Vehicle Document")
        else p10Label(isHindi, "दस्तावेज़ संपादित करें", "Edit Vehicle Document"),
        icon = Icons.Default.DirectionsBus,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            onSave(selectedRoute, vehicleNumber, docType, docNumber, expiryDateIso, photoBase64, note) { errMsg = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel")
    ) {
        if (routes.isNotEmpty()) {
            Text(p10Label(isHindi, "रूट चुनें (वैकल्पिक):", "Route / Vehicle:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                routes.forEach { rt ->
                    GlassChip(
                        label = "${rt.routeName} (${rt.vehicleNumber.ifBlank { "-" }})",
                        selected = selectedRouteId == rt.id,
                        onClick = {
                            selectedRouteId = rt.id
                            if (rt.vehicleNumber.isNotBlank()) vehicleNumber = rt.vehicleNumber
                        }
                    )
                }
            }
        }
        GlassTextField(
            value = vehicleNumber,
            onValueChange = { vehicleNumber = it },
            label = p10Label(isHindi, "गाड़ी नंबर *", "Vehicle Number *"),
            singleLine = true
        )
        Text(p10Label(isHindi, "दस्तावेज़ प्रकार:", "Document Type:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            VehicleDocumentType.entries.forEach { t ->
                GlassChip(
                    label = t.label(isHindi),
                    selected = docType == t,
                    onClick = { docType = t }
                )
            }
        }
        GlassTextField(
            value = docNumber,
            onValueChange = { docNumber = it },
            label = p10Label(isHindi, "पॉलिसी / दस्तावेज़ नं.", "Policy / Document No."),
            singleLine = true
        )
        GlassTextField(
            value = expiryDateIso,
            onValueChange = { expiryDateIso = it; errMsg = null },
            label = p10Label(isHindi, "समाप्ति तिथि *", "Expiry Date *"),
            placeholder = "2026-08-15",
            singleLine = true
        )
        GlassTextField(
            value = note,
            onValueChange = { note = it },
            label = p10Label(isHindi, "नोट", "Note (optional)"),
            singleLine = true
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            GlassButton(
                text = if (photoBase64.isBlank()) p10Label(isHindi, "फोटो जोड़ें", "Attach Photo")
                else p10Label(isHindi, "फोटो बदलें ✓", "Change Photo ✓"),
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.PhotoLibrary
            )
            if (photoBase64.isNotBlank()) {
                GlassButton(
                    text = p10Label(isHindi, "फोटो हटाएँ", "Remove Photo"),
                    onClick = { photoBase64 = "" },
                    variant = GlassButtonVariant.Text,
                    isDestructive = true
                )
            }
        }
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportExpenseEditorDialog(
    existing: CashBookEntryRecord?,
    routes: List<TransportRouteRecord>,
    categories: List<String>,
    isAdmin: Boolean,
    approvalLimitRs: Int,
    activeAdmins: List<CloudMember>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        dateIso: String,
        route: TransportRouteRecord?,
        vehicleNumber: String,
        transportCategory: String,
        amount: Int,
        paymentMode: PaymentMode,
        note: String,
        billPhotoBase64: String,
        editReason: String,
        approverUid: String,
        approverName: String,
        approvalNote: String,
        setError: (String) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var dateIso by remember { mutableStateOf(existing?.dateIso ?: LeaveSubDateUtils.todayIso()) }
    var selectedRouteId by remember { mutableStateOf(existing?.transportRouteId ?: routes.firstOrNull()?.id.orEmpty()) }
    val selectedRoute = routes.firstOrNull { it.id == selectedRouteId }
    var vehicleNumber by remember { mutableStateOf(existing?.vehicleNumber ?: selectedRoute?.vehicleNumber.orEmpty()) }
    var category by remember { mutableStateOf(existing?.transportCategory?.ifBlank { categories.firstOrNull() ?: "Diesel" } ?: (categories.firstOrNull() ?: "Diesel")) }
    var amountText by remember { mutableStateOf(if ((existing?.amount ?: 0) > 0) existing?.amount.toString() else "") }
    var paymentMode by remember { mutableStateOf(existing?.paymentMode ?: PaymentMode.CASH) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var billPhotoBase64 by remember { mutableStateOf(existing?.billPhotoBase64.orEmpty()) }
    var editReason by remember { mutableStateOf("") }
    var approverUid by remember { mutableStateOf(existing?.approvedByAdminUid.orEmpty()) }
    var approverName by remember { mutableStateOf(existing?.approvedByAdminName.orEmpty()) }
    var approvalNote by remember { mutableStateOf(existing?.approvalNote.orEmpty()) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountText.toIntOrNull() ?: 0
    val needsApprover = !isAdmin && approvalLimitRs > 0 && parsedAmount > approvalLimitRs

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                }
                if (!encoded.isNullOrBlank()) billPhotoBase64 = encoded
                else errMsg = "Could not compress bill photo under 150 KB."
            }
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "वाहन खर्च जोड़ें", "Log Vehicle Expense")
        else p10Label(isHindi, "खर्च संपादित करें", "Edit Vehicle Expense"),
        confirmLabel = p10Label(isHindi, "रोकड़ बही में सेव करें", "Save to Cash Book"),
        onConfirm = {
            onSave(
                dateIso,
                selectedRoute,
                vehicleNumber,
                category,
                parsedAmount,
                paymentMode,
                note,
                billPhotoBase64,
                editReason,
                approverUid,
                approverName,
                approvalNote
            ) { errMsg = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel")
    ) {
        GlassTextField(
            value = dateIso,
            onValueChange = { dateIso = it },
            label = p10Label(isHindi, "दिनांक", "Date"),
            placeholder = LeaveSubDateUtils.todayIso(),
            singleLine = true,
            enabled = existing == null
        )
        if (routes.isNotEmpty()) {
            Text(p10Label(isHindi, "रूट / वाहन:", "Route / Vehicle:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassChip(
                    label = p10Label(isHindi, "सामान्य", "General"),
                    selected = selectedRouteId.isBlank(),
                    onClick = { selectedRouteId = "" }
                )
                routes.forEach { rt ->
                    GlassChip(
                        label = "${rt.routeName} (${rt.vehicleNumber.ifBlank { "-" }})",
                        selected = selectedRouteId == rt.id,
                        onClick = {
                            selectedRouteId = rt.id
                            if (rt.vehicleNumber.isNotBlank()) vehicleNumber = rt.vehicleNumber
                        }
                    )
                }
            }
        }
        GlassTextField(
            value = vehicleNumber,
            onValueChange = { vehicleNumber = it },
            label = p10Label(isHindi, "गाड़ी नंबर (वैकल्पिक)", "Vehicle No (optional)"),
            singleLine = true
        )
        Text(p10Label(isHindi, "खर्च श्रेणी:", "Category:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            categories.forEach { cat ->
                GlassChip(
                    label = cat,
                    selected = category.equals(cat, ignoreCase = true),
                    onClick = { category = cat }
                )
            }
        }
        GlassTextField(
            value = amountText,
            onValueChange = { amountText = it.filter(Char::isDigit); errMsg = null },
            label = p10Label(isHindi, "राशि ₹ *", "Amount ₹ *"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )
        Text(p10Label(isHindi, "भुगतान माध्यम:", "Payment Mode:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            PaymentMode.entries.forEach { pm ->
                GlassChip(
                    label = pm.label,
                    selected = paymentMode == pm,
                    onClick = { paymentMode = pm }
                )
            }
        }
        GlassTextField(
            value = note,
            onValueChange = { note = it },
            label = p10Label(isHindi, "विवरण / नोट", "Note (e.g. 20L diesel, driver slip)"),
            singleLine = false,
            maxLines = 2
        )

        if (needsApprover) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Regular,
                tintOverride = colors.warningMoneyDueContainer,
                borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "${formatIndianRupees(approvalLimitRs)} से अधिक खर्च के लिए स्वामी स्वीकृति चुनें:",
                            "Expense above ${formatIndianRupees(approvalLimitRs)} requires Owner approval:"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.warningMoneyDue
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        activeAdmins.forEach { adm ->
                            val admLabel = adm.name.ifBlank { adm.email }
                            GlassChip(
                                label = admLabel,
                                selected = approverUid == adm.uid,
                                onClick = { approverUid = adm.uid; approverName = admLabel }
                            )
                        }
                    }
                    GlassTextField(
                        value = approvalNote,
                        onValueChange = { approvalNote = it },
                        label = p10Label(isHindi, "स्वीकृति नोट", "Approval Note"),
                        singleLine = true
                    )
                }
            }
        }

        if (existing != null) {
            GlassTextField(
                value = editReason,
                onValueChange = { editReason = it; errMsg = null },
                label = p10Label(isHindi, "बदलाव का कारण (अनिवार्य) *", "Edit Reason (Mandatory) *"),
                singleLine = true
            )
        }

        GlassButton(
            text = if (billPhotoBase64.isBlank()) p10Label(isHindi, "बिल फोटो जोड़ें", "Attach Bill Photo")
            else p10Label(isHindi, "बिल फोटो बदलें ✓", "Change Bill Photo ✓"),
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            variant = GlassButtonVariant.Secondary,
            leadingIcon = Icons.Default.PhotoLibrary
        )
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun CancelTransportExpenseDialog(
    entry: CashBookEntryRecord,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmCancel: (String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    var reason by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "खर्च रद्द करें (${formatIndianRupees(entry.amount)})", "Cancel Expense (${formatIndianRupees(entry.amount)})?"),
        confirmLabel = p10Label(isHindi, "खर्च रद्द करें", "Cancel Entry"),
        onConfirm = { onConfirmCancel(reason) { errMsg = it } },
        dismissLabel = p10Label(isHindi, "बंद करें", "Close"),
        isDestructiveConfirm = true
    ) {
        Text(
            p10Label(
                isHindi,
                "खर्च डिलीट नहीं होगा — Cash Book में ऑडिट कारण के साथ Cancelled दिखेगा।",
                "Nothing is silently deleted. This marks the Cash Book entry cancelled with your reason."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        GlassTextField(
            value = reason,
            onValueChange = { reason = it; errMsg = null },
            label = p10Label(isHindi, "रद्द करने का कारण *", "Cancellation Reason *"),
            singleLine = true
        )
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun TransportExpenseCategoriesDialog(
    currentCategories: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<String>, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val cats = remember { mutableStateListOf<String>().apply { addAll(currentCategories) } }
    var newCat by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "ट्रांसपोर्ट खर्च श्रेणियाँ", "Transport Expense Categories"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save Categories"),
        onConfirm = { onSave(cats.toList()) { errMsg = it } },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel")
    ) {
        cats.forEachIndexed { idx, c ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(c, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { if (cats.size > 1) cats.removeAt(idx) },
                    enabled = cats.size > 1,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove category $c", tint = colors.negativeAmount)
                }
            }
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = newCat,
                    onValueChange = { newCat = it },
                    label = p10Label(isHindi, "नई श्रेणी जोड़ें", "New Category"),
                    singleLine = true
                )
            }
            IconButton(
                onClick = {
                    val clean = newCat.trim()
                    if (clean.isNotEmpty() && cats.none { it.equals(clean, ignoreCase = true) }) {
                        cats.add(clean)
                        newCat = ""
                    }
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add category", tint = colors.primaryAccent)
            }
        }
        if (errMsg != null) Text(errMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
    }
}
