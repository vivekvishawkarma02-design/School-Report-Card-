package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.PaymentMode
import com.example.ui.designsystem.AppIcons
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
internal fun CashBookAddEditEntryDialog(
    isHindi: Boolean,
    dateIso: String,
    entryType: CashBookEntryType,
    editingEntry: CashBookEntryRecord?,
    settings: CashBookSettingsConfig,
    isAdmin: Boolean,
    activeAdmins: List<com.example.data.cloud.CloudMember>,
    onDismiss: () -> Unit,
    onSaveNew: (String, Int, PaymentMode, String, String, String, String, String, (Boolean, String?) -> Unit) -> Unit,
    onSaveEdit: (CashBookEntryRecord, String, Int, PaymentMode, String, String, String, String, String, String, (Boolean, String?) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val categories = if (entryType == CashBookEntryType.EXPENSE) settings.expenseCategories else settings.otherIncomeCategories

    var selectedCategory by remember { mutableStateOf(editingEntry?.category ?: categories.firstOrNull().orEmpty()) }
    var amountText by remember { mutableStateOf(editingEntry?.amount?.toString().orEmpty()) }
    var selectedMode by remember { mutableStateOf(editingEntry?.paymentMode ?: PaymentMode.CASH) }
    var noteText by remember { mutableStateOf(editingEntry?.note.orEmpty()) }
    var billPhotoBase64 by remember { mutableStateOf(editingEntry?.billPhotoBase64.orEmpty()) }
    var editReasonText by remember { mutableStateOf("") }
    var selectedAdminUid by remember { mutableStateOf(editingEntry?.approvedByAdminUid.orEmpty()) }
    var selectedAdminName by remember { mutableStateOf(editingEntry?.approvedByAdminName.orEmpty()) }
    var approvalNote by remember { mutableStateOf(editingEntry?.approvalNote.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val amountInt = amountText.toIntOrNull() ?: 0
    val needsApproval = entryType == CashBookEntryType.EXPENSE &&
        !isAdmin &&
        settings.expenseApprovalLimitRs > 0 &&
        amountInt > settings.expenseApprovalLimitRs

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                }
                if (encoded != null) {
                    billPhotoBase64 = encoded
                } else {
                    errorMsg = "Could not load selected photo."
                }
            }
        }
    }

    val formattedDialogDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(dateIso, isHindi)
    val dialogTitle = when {
        editingEntry != null -> p10Label(isHindi, "एंट्री संपादित करें", "Edit Cash Book Entry")
        entryType == CashBookEntryType.EXPENSE -> p10Label(isHindi, "नया खर्च जोड़ें ($formattedDialogDate)", "Add Expense ($formattedDialogDate)")
        else -> p10Label(isHindi, "अन्य आय जोड़ें ($formattedDialogDate)", "Add Other Income ($formattedDialogDate)")
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = dialogTitle,
        icon = AppIcons.CashBook,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            val amt = amountText.toIntOrNull() ?: 0
            if (editingEntry == null) {
                onSaveNew(
                    selectedCategory, amt, selectedMode, noteText, billPhotoBase64,
                    selectedAdminUid, selectedAdminName, approvalNote
                ) { ok, err ->
                    if (ok) onDismiss() else errorMsg = err
                }
            } else {
                onSaveEdit(
                    editingEntry, selectedCategory, amt, selectedMode, noteText, billPhotoBase64,
                    editReasonText, selectedAdminUid, selectedAdminName, approvalNote
                ) { ok, err ->
                    if (ok) onDismiss() else errorMsg = err
                }
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        confirmTestTag = "cashbook_entry_save_button"
    ) {
        Text(
            text = p10Label(isHindi, "श्रेणी चुनें (Category)", "Select Category"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            categories.forEach { cat ->
                GlassChip(
                    label = cat,
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = cat
                        errorMsg = null
                    }
                )
            }
        }

        GlassTextField(
            value = amountText,
            onValueChange = {
                amountText = it.filter(Char::isDigit)
                errorMsg = null
            },
            label = p10Label(isHindi, "राशि (₹)", "Amount (₹)"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.testTag("cashbook_entry_amount_input")
        )

        Text(
            text = p10Label(isHindi, "भुगतान माध्यम (Mode)", "Payment Mode"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            PaymentMode.entries.forEach { mode ->
                GlassChip(
                    label = mode.label,
                    selected = selectedMode == mode,
                    onClick = { selectedMode = mode }
                )
            }
        }

        GlassTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = p10Label(isHindi, "विवरण / नोट (वैकल्पिक)", "Note / Bill details (optional)"),
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.testTag("cashbook_entry_note_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            GlassButton(
                text = if (billPhotoBase64.isBlank()) {
                    p10Label(isHindi, "बिल फोटो जोड़ें (वैकल्पिक)", "Attach Bill Photo (optional)")
                } else {
                    p10Label(isHindi, "बिल फोटो बदलें ✓", "Bill Photo Attached ✓")
                },
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.CameraAlt,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cashbook_pick_bill_photo_button")
            )
            if (billPhotoBase64.isNotBlank()) {
                IconButton(
                    onClick = { billPhotoBase64 = "" },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Remove bill photo")
                }
            }
        }

        if (needsApproval) {
            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Regular,
                tintOverride = colors.warningMoneyDueContainer,
                borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.warningMoneyDue)
                        Text(
                            text = p10Label(
                                isHindi,
                                "₹${settings.expenseApprovalLimitRs} से अधिक खर्च के लिए स्वामी स्वीकृति आवश्यक है।",
                                "Expenses above ₹${settings.expenseApprovalLimitRs} require Owner approval."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.warningMoneyDue
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        activeAdmins.forEach { admin ->
                            val label = admin.name.ifBlank { admin.email }
                            GlassChip(
                                label = label,
                                selected = selectedAdminUid == admin.uid,
                                onClick = {
                                    selectedAdminUid = admin.uid
                                    selectedAdminName = label
                                    errorMsg = null
                                }
                            )
                        }
                    }
                    GlassTextField(
                        value = approvalNote,
                        onValueChange = { approvalNote = it },
                        label = p10Label(isHindi, "स्वीकृति टिप्पणी", "Approval note (e.g. Approved on phone)"),
                        singleLine = true
                    )
                }
            }
        }

        if (editingEntry != null) {
            GlassTextField(
                value = editReasonText,
                onValueChange = {
                    editReasonText = it
                    errorMsg = null
                },
                label = p10Label(isHindi, "बदलाव का कारण (अनिवार्य)", "Reason for editing (required)"),
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.testTag("cashbook_edit_reason_input")
            )
        }

        if (errorMsg != null) {
            Text(
                text = errorMsg!!,
                color = colors.negativeAmount,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun CashBookAuditRow(log: CashBookAuditLogRecord, deletedUserUids: Set<String> = emptySet()) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = log.actorUid,
        storedName = log.actorName,
        deletedUserUids = deletedUserUids
    )
    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = log.action,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                Text(
                    text = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(log.dateIso),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            if (log.reason.isNotBlank()) {
                Text("Reason: ${log.reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            Text("By: $actorLabel", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        }
    }
}
