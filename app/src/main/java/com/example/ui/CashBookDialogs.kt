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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.PaymentMode
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIsoDateForFormDisplay
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.GlassChip
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    val feedbackHost = LocalAppFeedbackHost.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current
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
    var amountError by remember { mutableStateOf<String?>(null) }
    var editReasonError by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val amountFocusRequester = remember { FocusRequester() }
    val editReasonFocusRequester = remember { FocusRequester() }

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
                    errorMsg = null
                } else {
                    errorMsg = p10Label(isHindi, "चयनित फोटो लोड नहीं हो सकी।", "Could not load selected photo.")
                }
            }
        }
    }

    val formattedDialogDate = formatIsoDateForFormDisplay(dateIso, isHindi)
    val dialogTitle = when {
        editingEntry != null -> p10Label(isHindi, "एंट्री संपादित करें", "Edit Cash Book Entry")
        entryType == CashBookEntryType.EXPENSE -> suiteUiFmt(isHindi, "नया खर्च जोड़ें ({0})", "Add Expense ({0})", formattedDialogDate)
        else -> suiteUiFmt(isHindi, "अन्य आय जोड़ें ({0})", "Add Other Income ({0})", formattedDialogDate)
    }

    val onSaveClick: () -> Unit = {
        val amt = amountText.toIntOrNull() ?: 0
        val amtInvalid = amt <= 0
        val reasonInvalid = editingEntry != null && editReasonText.trim().isBlank()
        if (amtInvalid || reasonInvalid) {
            amountError = if (amtInvalid) {
                p10Label(isHindi, "कृपया 0 से अधिक राशि दर्ज करें।", "Enter an amount greater than 0.")
            } else {
                null
            }
            editReasonError = if (reasonInvalid) {
                p10Label(isHindi, "बदलाव का कारण आवश्यक है।", "Reason for editing is required.")
            } else {
                null
            }
            focusFirstInvalidField(
                listOf(
                    amtInvalid to amountFocusRequester,
                    reasonInvalid to editReasonFocusRequester
                )
            )
        } else {
            isSubmitting = true
            if (editingEntry == null) {
                onSaveNew(
                    selectedCategory, amt, selectedMode, noteText, billPhotoBase64,
                    selectedAdminUid, selectedAdminName, approvalNote
                ) { ok, err ->
                    isSubmitting = false
                    if (ok) {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        feedbackHost?.showSuccess(
                            p10Label(isHindi, "रोकड़ बही एंट्री सेव हो गई।", "Cash Book entry saved.")
                        )
                        onDismiss()
                    } else {
                        errorMsg = err
                        if (!err.isNullOrBlank()) {
                            feedbackHost?.showError(err)
                        }
                    }
                }
            } else {
                onSaveEdit(
                    editingEntry, selectedCategory, amt, selectedMode, noteText, billPhotoBase64,
                    editReasonText, selectedAdminUid, selectedAdminName, approvalNote
                ) { ok, err ->
                    isSubmitting = false
                    if (ok) {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        feedbackHost?.showSuccess(
                            p10Label(isHindi, "रोकड़ बही एंट्री अपडेट हो गई।", "Cash Book entry updated.")
                        )
                        onDismiss()
                    } else {
                        errorMsg = err
                        if (!err.isNullOrBlank()) {
                            feedbackHost?.showError(err)
                        }
                    }
                }
            }
        }
    }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = dialogTitle,
        isHindi = isHindi,
        primaryLabel = p10Label(isHindi, "सेव करें", "Save"),
        onPrimaryClick = onSaveClick,
        primaryLoading = isSubmitting,
        primaryTestTag = "cashbook_entry_save_button",
        secondaryLabel = p10Label(isHindi, "रद्द", "Cancel"),
        onSecondaryClick = onDismiss,
        secondaryEnabled = !isSubmitting,
        modifier = Modifier.testTag("cashbook_entry_bottom_sheet")
    ) {
        Text(
            text = p10Label(isHindi, "श्रेणी चुनें", "Select Category"),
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
                    label = localizeCashBookCategory(cat, isHindi),
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = cat
                        errorMsg = null
                    }
                )
            }
        }

        FormField(
            value = amountText,
            onValueChange = {
                amountText = it.filter(Char::isDigit)
                amountError = null
                errorMsg = null
            },
            label = p10Label(isHindi, "राशि (₹)", "Amount (₹)"),
            errorText = amountError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            focusRequester = amountFocusRequester,
            fieldTestTag = "cashbook_entry_amount_input",
            isHindi = isHindi
        )

        Text(
            text = p10Label(isHindi, "भुगतान माध्यम", "Payment Mode"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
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
                    selected = selectedMode == mode,
                    leadingIcon = modeIcon,
                    onClick = { selectedMode = mode }
                )
            }
        }

        FormField(
            value = noteText,
            onValueChange = { noteText = it },
            label = p10Label(isHindi, "विवरण / नोट (वैकल्पिक)", "Note / Bill details (optional)"),
            singleLine = false,
            maxLines = 3,
            fieldTestTag = "cashbook_entry_note_input",
            isHindi = isHindi
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            SecondaryButton(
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
                leadingIcon = Icons.Default.CameraAlt,
                isHindi = isHindi,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cashbook_pick_bill_photo_button")
            )
            if (billPhotoBase64.isNotBlank()) {
                IconButton(
                    onClick = { billPhotoBase64 = "" },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = p10Label(isHindi, "बिल फोटो हटाएँ", "Remove bill photo")
                    )
                }
            }
        }

        if (needsApproval) {
            val warnPalette = semanticColorsFor(StatusTone.WARNING)
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.card),
                color = warnPalette.container,
                border = BorderStroke(1.dp, warnPalette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = warnPalette.content)
                        Text(
                            text = suiteUiFmt(isHindi, "{0} से अधिक खर्च के लिए स्वामी स्वीकृति आवश्यक है।", "Expenses above {0} require Owner approval.", formatIndianRupees(settings.expenseApprovalLimitRs)),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = warnPalette.content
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
                    FormField(
                        value = approvalNote,
                        onValueChange = { approvalNote = it },
                        label = p10Label(isHindi, "स्वीकृति टिप्पणी", "Approval note (e.g. Approved on phone)"),
                        singleLine = true,
                        fieldTestTag = "cashbook_entry_approval_note_input",
                        isHindi = isHindi
                    )
                }
            }
        }

        if (editingEntry != null) {
            FormField(
                value = editReasonText,
                onValueChange = {
                    editReasonText = it
                    editReasonError = null
                    errorMsg = null
                },
                label = p10Label(isHindi, "बदलाव का कारण (अनिवार्य)", "Reason for editing (required)"),
                errorText = editReasonError,
                singleLine = false,
                maxLines = 2,
                focusRequester = editReasonFocusRequester,
                fieldTestTag = "cashbook_edit_reason_input",
                isHindi = isHindi
            )
        }

        if (!errorMsg.isNullOrBlank()) {
            val errorPalette = semanticColorsFor(StatusTone.ERROR)
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = errorPalette.container,
                border = BorderStroke(1.dp, errorPalette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = errorPalette.content,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(DesignTokens.Spacing.md)
                )
            }
        }
    }
}

@Composable
internal fun CashBookAuditRow(
    log: CashBookAuditLogRecord,
    deletedUserUids: Set<String> = emptySet(),
    isHindi: Boolean = false
) {
    val colors = AppTheme.colors
    val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = log.actorUid,
        storedName = log.actorName,
        deletedUserUids = deletedUserUids
    )
    val actionTone = when {
        log.action.contains("CANCEL", ignoreCase = true) -> StatusTone.ERROR
        log.action.contains("EDIT", ignoreCase = true) -> StatusTone.WARNING
        else -> StatusTone.INFO
    }
    val actionLabel = when (log.action.uppercase()) {
        "EXPENSE_ADDED" -> p10Label(isHindi, "खर्च जोड़ा गया", "Expense Added")
        "INCOME_ADDED" -> p10Label(isHindi, "आय जोड़ी गई", "Income Added")
        "ENTRY_EDITED" -> p10Label(isHindi, "एंट्री संपादित", "Entry Edited")
        "ENTRY_CANCELLED" -> p10Label(isHindi, "एंट्री रद्द", "Entry Cancelled")
        "DAY_CLOSED" -> p10Label(isHindi, "दिन बंद", "Day Closed")
        "SETTINGS_UPDATED" -> p10Label(isHindi, "सेटिंग अपडेट", "Settings Updated")
        else -> log.action
    }
    val displaySummary = remember(log.summary, isHindi) {
        if (!isHindi) {
            log.summary
        } else {
            val match = Regex("""^Day (\d{4}-\d{2}-\d{2}): Expected (-?₹?-?\d+), Counted (-?₹?-?\d+), Diff (-?₹?-?\d+)$""")
                .matchEntire(log.summary.trim())
            if (match != null) {
                val (d, exp, cnt, diff) = match.destructured
                p10Fmt(
                    true,
                    "दिन {0}: अपेक्षित {1}, गिना {2}, अंतर {3}",
                    log.summary,
                    formatIstDateDdMmmYyyy(d),
                    exp,
                    cnt,
                    diff
                )
            } else {
                log.summary
            }
        }
    }
    val displayReason = if (isHindi && log.reason.equals("Day closing recorded", ignoreCase = true)) {
        p10Label(true, "दैनिक बंद दर्ज किया गया", log.reason)
    } else {
        log.reason
    }
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusChip(
                label = actionLabel,
                tone = actionTone,
                isHindi = isHindi
            )
            Text(
                text = formatIstDateDdMmmYyyy(log.dateIso),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
        Text(displaySummary, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
        if (displayReason.isNotBlank()) {
            Text(
                text = p10Fmt(isHindi, "कारण: {0}", "Reason: {0}", displayReason),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        Text(
            text = p10Fmt(isHindi, "द्वारा: {0}", "By: {0}", actorLabel),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}
