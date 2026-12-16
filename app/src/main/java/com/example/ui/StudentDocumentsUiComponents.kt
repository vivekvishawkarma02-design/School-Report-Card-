package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.DocumentApplicableScope
import com.example.domain.DocumentTypeConfig
import com.example.domain.LeaveSubDateUtils
import com.example.domain.ResolvedStudentDocumentItem
import com.example.domain.StudentDocumentEngine
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentStatus
import com.example.domain.StudentDocumentSummary
import com.example.domain.WhatsAppMessageType
import com.example.ui.design.AppDatePickerField
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.EmptyState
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
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

// ============================================================================
// STUDENT DOCUMENT TRACKER (M10) UI COMPONENTS
// Metadata-only checklist (no photos/PDFs/Base64/ID numbers).
// Bilingual EN + HI, 48dp touch targets, theme roles via StatusMessageBox/StatusChip.
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentDocumentsProfileTab(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    schoolName: String,
    availableClasses: List<String>,
    docTypes: List<DocumentTypeConfig>,
    summary: StudentDocumentSummary,
    canEdit: Boolean,
    isHindi: Boolean,
    onUpdateEntry: (docTypeId: String, entry: StudentDocumentEntry) -> Unit,
    onSaveDocType: (config: DocumentTypeConfig, onDone: (Boolean) -> Unit) -> Unit,
    onApplyQuickStart: (selectedKeys: Set<String>, onDone: (Boolean) -> Unit) -> Unit,
    onSendWhatsAppReminder: ((message: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val todayIso = remember { LeaveSubDateUtils.todayIso() }

    var showManageTypesDialog by remember { mutableStateOf(false) }
    var showQuickStartDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ResolvedStudentDocumentItem?>(null) }

    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("student_documents_profile_tab"),
        contentPadding = PaddingValues(start = spacing.md, top = spacing.md, end = spacing.md, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item(key = "doc_privacy_notice") {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                icon = Icons.Default.Info,
                title = p10Label(isHindi, "दस्तावेज़ चेकलिस्ट (गोपनीयता सुरक्षित)", "Document Checklist (Privacy Safe)"),
                message = p10Label(
                    isHindi,
                    "केवल दस्तावेज़ की स्थिति और मूल प्रति का रिकॉर्ड रखा जाता है — कोई फ़ोटो, PDF या आधार व पैन नंबर संग्रहीत नहीं होता।",
                    "Tracks status & original-held flags only — no photos, PDFs, or Aadhaar/PAN numbers are stored."
                ),
                modifier = Modifier.testTag("student_documents_privacy_notice")
            )
        }

        item(key = "doc_summary_card") {
            GlassCard(
                intensity = GlassIntensity.Subtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("student_documents_summary_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(isHindi, "दस्तावेज़ सारांश", "Documents Summary"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (canEdit) {
                            GlassButton(
                                text = p10Label(isHindi, "प्रकार प्रबंधित करें", "Manage Types"),
                                leadingIcon = Icons.Default.Settings,
                                variant = GlassButtonVariant.Secondary,
                                onClick = { showManageTypesDialog = true },
                                modifier = Modifier.testTag("student_docs_manage_types_btn")
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        StatusChip(
                            text = p10Label(
                                isHindi,
                                "प्राप्त: ${summary.requiredReceivedCount}/${summary.requiredTotal}",
                                "Received: ${summary.requiredReceivedCount}/${summary.requiredTotal}"
                            ),
                            tone = if (summary.isComplete) StatusMessageTone.SUCCESS else StatusMessageTone.INFO,
                            leadingIcon = Icons.Default.CheckCircle
                        )
                        if (summary.pendingRequiredNames.isNotEmpty()) {
                            StatusChip(
                                text = p10Label(
                                    isHindi,
                                    "लंबित: ${summary.pendingRequiredNames.size}",
                                    "Pending: ${summary.pendingRequiredNames.size}"
                                ),
                                tone = StatusMessageTone.WARNING,
                                leadingIcon = Icons.Default.WarningAmber
                            )
                        }
                        if (summary.expiredNames.isNotEmpty()) {
                            StatusChip(
                                text = p10Label(
                                    isHindi,
                                    "समाप्त: ${summary.expiredNames.size}",
                                    "Expired: ${summary.expiredNames.size}"
                                ),
                                tone = StatusMessageTone.DANGER,
                                leadingIcon = Icons.Default.WarningAmber
                            )
                        }
                        if (summary.originalHeldNames.isNotEmpty()) {
                            StatusChip(
                                text = p10Label(
                                    isHindi,
                                    "मूल प्रति पास: ${summary.originalHeldNames.size}",
                                    "Originals Held: ${summary.originalHeldNames.size}"
                                ),
                                tone = StatusMessageTone.INFO,
                                leadingIcon = Icons.Default.FolderOpen
                            )
                        }
                    }

                    if (summary.hasPendingRequired && onSendWhatsAppReminder != null) {
                        val pendingAll = (summary.pendingRequiredNames + summary.expiredNames).distinct()
                        GlassButton(
                            text = p10Label(
                                isHindi,
                                "WhatsApp अनुस्मारक भेजें (${pendingAll.size} लंबित)",
                                "Send WhatsApp Reminder (${pendingAll.size} pending)"
                            ),
                            leadingIcon = Icons.Default.Send,
                            variant = GlassButtonVariant.Secondary,
                            onClick = {
                                val msg = StudentDocumentEngine.buildPendingDocumentsWhatsAppMessage(
                                    studentName = student.name,
                                    className = "${student.className}-${student.section}",
                                    schoolName = schoolName,
                                    pendingDocumentNames = pendingAll,
                                    hindi = isHindi
                                )
                                onSendWhatsAppReminder(msg)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("student_docs_whatsapp_reminder_btn")
                        )
                    }
                }
            }
        }

        if (docTypes.isEmpty()) {
            item(key = "doc_empty_state") {
                EmptyState(
                    title = p10Label(isHindi, "कोई दस्तावेज़ प्रकार कॉन्फ़िगर नहीं है", "No document types configured"),
                    message = p10Label(
                        isHindi,
                        "अपनी शाला के दस्तावेज़ जोड़ें या त्वरित शुरुआत टेम्पलेट चुनें।",
                        "Define your school's document checklist or choose optional Quick Start templates."
                    ),
                    icon = Icons.Default.Description,
                    actionLabel = if (canEdit) p10Label(isHindi, "त्वरित शुरुआत टेम्पलेट", "Quick Start Templates") else null,
                    onAction = if (canEdit) ({ showQuickStartDialog = true }) else null,
                    modifier = Modifier.testTag("student_docs_empty_state")
                )
            }
        } else if (summary.applicableItems.isEmpty()) {
            item(key = "doc_none_applicable") {
                EmptyState(
                    title = p10Label(isHindi, "इस छात्र के लिए कोई लागू दस्तावेज़ नहीं", "No applicable documents"),
                    message = p10Label(
                        isHindi,
                        "वर्तमान दस्तावेज़ नियम इस छात्र की कक्षा या प्रवेश श्रेणी पर लागू नहीं होते।",
                        "Current document rules do not apply to this student's class or admission scope."
                    ),
                    icon = Icons.Default.Description
                )
            }
        } else {
            items(
                items = summary.applicableItems,
                key = { it.docType.id }
            ) { item ->
                StudentDocumentChecklistRowCard(
                    item = item,
                    canEdit = canEdit,
                    isHindi = isHindi,
                    todayIso = todayIso,
                    onQuickStatusChange = { newStatus ->
                        val nextReceived = if (newStatus == StudentDocumentStatus.RECEIVED) {
                            item.entry.receivedDateIso.ifBlank { todayIso }
                        } else {
                            item.entry.receivedDateIso
                        }
                        onUpdateEntry(
                            item.docType.id,
                            item.entry.copy(
                                status = newStatus,
                                receivedDateIso = nextReceived,
                                originalHeld = if (newStatus == StudentDocumentStatus.RECEIVED) item.entry.originalHeld else false
                            )
                        )
                    },
                    onEditDetails = { editingItem = item }
                )
            }
        }
    }

    editingItem?.let { item ->
        StudentDocumentEntryEditDialog(
            item = item,
            todayIso = todayIso,
            isHindi = isHindi,
            onDismiss = { editingItem = null },
            onSave = { updated ->
                onUpdateEntry(item.docType.id, updated)
                editingItem = null
            }
        )
    }

    if (showManageTypesDialog) {
        StudentDocumentTypesManagerDialog(
            schoolDocId = schoolDocId,
            docTypes = docTypes,
            availableClasses = availableClasses,
            isHindi = isHindi,
            onDismiss = { showManageTypesDialog = false },
            onSaveDocType = onSaveDocType,
            onOpenQuickStart = {
                showManageTypesDialog = false
                showQuickStartDialog = true
            }
        )
    }

    if (showQuickStartDialog) {
        StudentDocumentQuickStartDialog(
            isHindi = isHindi,
            onDismiss = { showQuickStartDialog = false },
            onApply = { keys ->
                onApplyQuickStart(keys) { ok ->
                    if (ok) showQuickStartDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentDocumentChecklistRowCard(
    item: ResolvedStudentDocumentItem,
    canEdit: Boolean,
    isHindi: Boolean,
    todayIso: String,
    onQuickStatusChange: (StudentDocumentStatus) -> Unit,
    onEditDetails: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val statusTone = when (item.effectiveStatus) {
        StudentDocumentStatus.RECEIVED -> StatusMessageTone.SUCCESS
        StudentDocumentStatus.PENDING -> if (item.docType.required) StatusMessageTone.WARNING else StatusMessageTone.NEUTRAL
        StudentDocumentStatus.NOT_REQUIRED -> StatusMessageTone.NEUTRAL
        StudentDocumentStatus.EXPIRED -> StatusMessageTone.DANGER
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_doc_row_${item.docType.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.docType.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = buildString {
                            append(if (item.docType.required) p10Label(isHindi, "अनिवार्य", "Required") else p10Label(isHindi, "वैकल्पिक", "Optional"))
                            if (item.entry.receivedDateIso.isNotBlank()) {
                                append(" • ")
                                append(p10Label(isHindi, "प्राप्त: ", "Recd: "))
                                append(formatIstDateDdMmmYyyy(item.entry.receivedDateIso))
                            }
                            if (item.docType.hasExpiry && item.entry.expiryDateIso.isNotBlank()) {
                                append(" • ")
                                append(p10Label(isHindi, "समाप्ति: ", "Exp: "))
                                append(formatIstDateDdMmmYyyy(item.entry.expiryDateIso))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                StatusChip(
                    text = if (isHindi) item.effectiveStatus.labelHi else item.effectiveStatus.labelEn,
                    tone = statusTone
                )
            }

            if (item.entry.originalHeld || item.entry.noteShort.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    if (item.entry.originalHeld) {
                        StatusChip(
                            text = p10Label(isHindi, "मूल प्रति विद्यालय के पास", "Original Held"),
                            tone = StatusMessageTone.INFO
                        )
                    }
                    if (item.entry.noteShort.isNotBlank()) {
                        Text(
                            text = item.entry.noteShort,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (canEdit) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        StudentDocumentStatus.RECEIVED,
                        StudentDocumentStatus.PENDING,
                        StudentDocumentStatus.NOT_REQUIRED
                    ).forEach { st ->
                        GlassChip(
                            label = if (isHindi) st.labelHi else st.labelEn,
                            selected = item.entry.status == st,
                            onClick = { onQuickStatusChange(st) },
                            modifier = Modifier.testTag("student_doc_status_${item.docType.id}_${st.wireValue}")
                        )
                    }
                    GlassChip(
                        label = p10Label(isHindi, "विवरण / मूल प्रति", "Details / Original"),
                        selected = false,
                        onClick = onEditDetails,
                        modifier = Modifier.testTag("student_doc_edit_${item.docType.id}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentDocumentEntryEditDialog(
    item: ResolvedStudentDocumentItem,
    todayIso: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (StudentDocumentEntry) -> Unit
) {
    val colors = AppTheme.colors
    var status by remember(item) { mutableStateOf(item.entry.status) }
    var receivedDate by remember(item) { mutableStateOf(item.entry.receivedDateIso.ifBlank { todayIso }) }
    var expiryDate by remember(item) { mutableStateOf(item.entry.expiryDateIso) }
    var originalHeld by remember(item) { mutableStateOf(item.entry.originalHeld) }
    var noteShort by remember(item) { mutableStateOf(item.entry.noteShort) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.Description,
        title = item.docType.name,
        subtitle = p10Label(isHindi, "दस्तावेज़ स्थिति अपडेट करें", "Update document status"),
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        confirmTestTag = "student_doc_entry_save_btn",
        onConfirm = {
            val validation = StudentDocumentEngine.validateNoteShort(noteShort)
            if (!validation.isValid) {
                errorMsg = if (isHindi) validation.errorHi else validation.errorEn
                return@GlassDialog
            }
            onSave(
                item.entry.copy(
                    status = status,
                    receivedDateIso = if (status == StudentDocumentStatus.RECEIVED) receivedDate.trim().take(10) else "",
                    expiryDateIso = if (item.docType.hasExpiry) expiryDate.trim().take(10) else "",
                    originalHeld = status == StudentDocumentStatus.RECEIVED && originalHeld,
                    noteShort = validation.sanitizedNote
                )
            )
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudentDocumentStatus.entries.forEach { st ->
                GlassChip(
                    label = if (isHindi) st.labelHi else st.labelEn,
                    selected = status == st,
                    onClick = { status = st }
                )
            }
        }

        if (status == StudentDocumentStatus.RECEIVED) {
            AppDatePickerField(
                isoDateValue = receivedDate,
                onIsoDateSelected = { receivedDate = it },
                label = p10Label(isHindi, "प्राप्ति तिथि", "Received Date"),
                isHindi = isHindi,
                required = false,
                allowClear = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(isHindi, "मूल प्रति विद्यालय के पास रखी है", "Original held by school"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "विद्यालय छोड़ते समय लौटाने की चेतावनी दिखेगी",
                            "Will trigger a return reminder when student leaves"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = originalHeld,
                    onCheckedChange = { originalHeld = it },
                    modifier = Modifier.testTag("student_doc_original_held_switch")
                )
            }
        }

        if (item.docType.hasExpiry) {
            AppDatePickerField(
                isoDateValue = expiryDate,
                onIsoDateSelected = { expiryDate = it },
                label = p10Label(isHindi, "समाप्ति तिथि", "Expiry Date"),
                isHindi = isHindi,
                required = false,
                allowClear = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        GlassTextField(
            value = noteShort,
            onValueChange = {
                noteShort = it
                errorMsg = null
            },
            label = p10Label(isHindi, "संक्षिप्त टिप्पणी (अधिकतम 80 अक्षर, कोई ID नंबर नहीं)", "Short Note (max 80 chars, no ID numbers)"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("student_doc_note_input")
        )

        errorMsg?.let { err ->
            StatusMessageBox(
                tone = StatusMessageTone.DANGER,
                message = err,
                modifier = Modifier.testTag("student_doc_note_error")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentDocumentTypesManagerDialog(
    schoolDocId: String,
    docTypes: List<DocumentTypeConfig>,
    availableClasses: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSaveDocType: (config: DocumentTypeConfig, onDone: (Boolean) -> Unit) -> Unit,
    onOpenQuickStart: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var editingType by remember { mutableStateOf<DocumentTypeConfig?>(null) }
    var name by remember { mutableStateOf("") }
    var required by remember { mutableStateOf(true) }
    var hasExpiry by remember { mutableStateOf(false) }
    var scope by remember { mutableStateOf(DocumentApplicableScope.ALL) }
    var selectedClasses by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun loadForEdit(dt: DocumentTypeConfig?) {
        editingType = dt
        name = dt?.name.orEmpty()
        required = dt?.required ?: true
        hasExpiry = dt?.hasExpiry ?: false
        scope = dt?.applicableTo ?: DocumentApplicableScope.ALL
        selectedClasses = dt?.applicableClasses?.toSet().orEmpty()
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.Description,
        title = p10Label(isHindi, "दस्तावेज़ प्रकार प्रबंधित करें", "Manage Document Types"),
        subtitle = p10Label(isHindi, "अपनी शाला के दस्तावेज़ जोड़ें या बदलें", "Configure your school's document checklist"),
        confirmLabel = p10Label(isHindi, "बंद करें", "Done"),
        onConfirm = onDismiss
    ) {
        GlassButton(
            text = p10Label(isHindi, "त्वरित शुरुआत टेम्पलेट जोड़ें", "Add Quick Start Templates"),
            leadingIcon = Icons.Default.Add,
            variant = GlassButtonVariant.Secondary,
            onClick = onOpenQuickStart,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("doc_types_quick_start_btn")
        )

        HorizontalDivider(color = colors.solidBorder)

        Text(
            text = if (editingType != null) {
                p10Label(isHindi, "दस्तावेज़ प्रकार संपादित करें", "Edit Document Type")
            } else {
                p10Label(isHindi, "नया दस्तावेज़ प्रकार जोड़ें", "Add New Document Type")
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )

        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = p10Label(isHindi, "दस्तावेज़ का नाम", "Document Name"),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("doc_type_name_input")
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassChip(
                label = p10Label(isHindi, "अनिवार्य", "Required"),
                selected = required,
                onClick = { required = !required }
            )
            GlassChip(
                label = p10Label(isHindi, "समाप्ति तिथि होती है", "Has Expiry Date"),
                selected = hasExpiry,
                onClick = { hasExpiry = !hasExpiry }
            )
        }

        Text(
            text = p10Label(isHindi, "लागू दायरा", "Applicable To"),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DocumentApplicableScope.entries.forEach { sc ->
                GlassChip(
                    label = if (isHindi) sc.labelHi else sc.labelEn,
                    selected = scope == sc,
                    onClick = { scope = sc }
                )
            }
        }

        if (scope == DocumentApplicableScope.SELECTED_CLASSES && availableClasses.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                availableClasses.forEach { cls ->
                    val sel = cls in selectedClasses
                    GlassChip(
                        label = cls,
                        selected = sel,
                        onClick = {
                            selectedClasses = if (sel) selectedClasses - cls else selectedClasses + cls
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (editingType != null) {
                GlassButton(
                    text = p10Label(isHindi, "रद्द", "Cancel"),
                    variant = GlassButtonVariant.Secondary,
                    onClick = { loadForEdit(null) },
                    modifier = Modifier.weight(1f)
                )
            }
            GlassButton(
                text = if (editingType != null) p10Label(isHindi, "अपडेट करें", "Update") else p10Label(isHindi, "जोड़ें", "Add"),
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val base = editingType
                    val cfg = DocumentTypeConfig(
                        id = base?.id.orEmpty(),
                        schoolId = schoolDocId,
                        name = name.trim(),
                        required = required,
                        applicableTo = scope,
                        applicableClasses = if (scope == DocumentApplicableScope.SELECTED_CLASSES) selectedClasses.toList() else emptyList(),
                        hasExpiry = hasExpiry,
                        sortOrder = base?.sortOrder ?: docTypes.size,
                        active = base?.active ?: true
                    )
                    onSaveDocType(cfg) { ok ->
                        if (ok) loadForEdit(null)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("doc_type_save_btn")
            )
        }

        if (docTypes.isNotEmpty()) {
            HorizontalDivider(color = colors.solidBorder)
            docTypes.forEach { dt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dt.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${if (dt.required) p10Label(isHindi, "अनिवार्य", "Required") else p10Label(isHindi, "वैकल्पिक", "Optional")} • ${if (isHindi) dt.applicableTo.labelHi else dt.applicableTo.labelEn}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassChip(
                            label = p10Label(isHindi, "संपादित", "Edit"),
                            selected = editingType?.id == dt.id,
                            onClick = { loadForEdit(dt) }
                        )
                        Switch(
                            checked = dt.active,
                            onCheckedChange = { active ->
                                onSaveDocType(dt.copy(active = active)) {}
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudentDocumentQuickStartDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit
) {
    val colors = AppTheme.colors
    var selected by remember {
        mutableStateOf(StudentDocumentEngine.quickStartOptions.filter { it.defaultRequired }.map { it.key }.toSet())
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.Description,
        title = p10Label(isHindi, "दस्तावेज़ त्वरित शुरुआत", "Document Quick Start"),
        subtitle = p10Label(
            isHindi,
            "अपनी शाला में जोड़ने के लिए दस्तावेज़ चुनें (बाद में बदला जा सकता है)",
            "Choose document types to add to your school (editable anytime)"
        ),
        confirmLabel = p10Label(isHindi, "चयनित जोड़ें (${selected.size})", "Add Selected (${selected.size})"),
        confirmTestTag = "doc_quick_start_apply_btn",
        onConfirm = { if (selected.isNotEmpty()) onApply(selected) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        StudentDocumentEngine.quickStartOptions.forEach { opt ->
            val checked = opt.key in selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { c ->
                        selected = if (c) selected + opt.key else selected - opt.key
                    }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) opt.nameHi else opt.nameEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (opt.defaultRequired) p10Label(isHindi, "अनिवार्य", "Required") else p10Label(isHindi, "वैकल्पिक", "Optional"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentDocumentBulkUpdateDialog(
    studentCount: Int,
    docTypes: List<DocumentTypeConfig>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onApply: (docTypeId: String, status: StudentDocumentStatus, originalHeld: Boolean, noteShort: String) -> Unit
) {
    val colors = AppTheme.colors
    val activeTypes = remember(docTypes) { docTypes.filter { it.active } }
    var selectedTypeId by remember(activeTypes) { mutableStateOf(activeTypes.firstOrNull()?.id.orEmpty()) }
    var selectedStatus by remember { mutableStateOf(StudentDocumentStatus.RECEIVED) }
    var originalHeld by remember { mutableStateOf(false) }
    var noteShort by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.CheckCircle,
        title = p10Label(isHindi, "सामूहिक दस्तावेज़ अपडेट", "Bulk Mark Documents"),
        subtitle = p10Label(
            isHindi,
            "$studentCount चयनित/फ़िल्टर किए गए सक्रिय छात्रों पर लागू होगा",
            "Applies to $studentCount currently filtered active students"
        ),
        confirmLabel = p10Label(isHindi, "अपडेट करें", "Apply to $studentCount"),
        confirmTestTag = "doc_bulk_apply_btn",
        onConfirm = {
            if (selectedTypeId.isBlank()) {
                errorMsg = p10Label(isHindi, "कृपया दस्तावेज़ प्रकार चुनें।", "Please select a document type.")
                return@GlassDialog
            }
            val valRes = StudentDocumentEngine.validateNoteShort(noteShort)
            if (!valRes.isValid) {
                errorMsg = if (isHindi) valRes.errorHi else valRes.errorEn
                return@GlassDialog
            }
            onApply(
                selectedTypeId,
                selectedStatus,
                selectedStatus == StudentDocumentStatus.RECEIVED && originalHeld,
                valRes.sanitizedNote
            )
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        if (activeTypes.isEmpty()) {
            StatusMessageBox(
                tone = StatusMessageTone.WARNING,
                message = p10Label(isHindi, "पहले कम से कम एक दस्तावेज़ प्रकार जोड़ें।", "Please add at least one document type first.")
            )
        } else {
            Text(
                text = p10Label(isHindi, "दस्तावेज़ चुनें", "Select Document"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                activeTypes.forEach { dt ->
                    GlassChip(
                        label = dt.name,
                        selected = selectedTypeId == dt.id,
                        onClick = { selectedTypeId = dt.id }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = p10Label(isHindi, "स्थिति", "Status"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    StudentDocumentStatus.RECEIVED,
                    StudentDocumentStatus.PENDING,
                    StudentDocumentStatus.NOT_REQUIRED
                ).forEach { st ->
                    GlassChip(
                        label = if (isHindi) st.labelHi else st.labelEn,
                        selected = selectedStatus == st,
                        onClick = { selectedStatus = st }
                    )
                }
            }

            if (selectedStatus == StudentDocumentStatus.RECEIVED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = p10Label(isHindi, "मूल प्रति विद्यालय के पास", "Original held by school"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Switch(checked = originalHeld, onCheckedChange = { originalHeld = it })
                }
            }

            GlassTextField(
                value = noteShort,
                onValueChange = {
                    noteShort = it
                    errorMsg = null
                },
                label = p10Label(isHindi, "संक्षिप्त टिप्पणी (वैकल्पिक, <= 80 अक्षर)", "Short Note (optional, <= 80 chars)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            errorMsg?.let { err ->
                StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
            }
        }
    }
}
