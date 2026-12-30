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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.design.AppDatePickerField
import com.example.ui.design.AppDialog
import com.example.ui.design.FeedbackKind
import com.example.ui.design.FormField
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.GlassChip
import com.example.domain.i18n.suiteUiStr
import com.example.data.StudentEntity
import com.example.domain.ConsentChannel
import com.example.domain.ConsentEntry
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.ConsentRegisterEngine
import com.example.domain.ConsentStatus
import com.example.domain.FeeAccessEvaluator
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.ui.theme.AppTheme
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.util.PdfExportHelper
import com.example.util.WhatsAppIntentLauncher

/**
 * TASK M6 Part 2 — Student Profile "Consent / सहमति" tab.
 *
 * Displays per-purpose consent status, completeness meter, explicit withdrawal warnings,
 * Mark Received / Withdraw dialogs, Print Consent Form (A4 PDF), sanitized WhatsApp pending
 * reminder (disabled with explanatory chip if WhatsApp consent is withdrawn), and
 * Student Data Copy (PDF + JSON) export.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentProfileConsentTab(
    student: StudentEntity,
    studentDocId: String,
    schoolDocId: String,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    onOpenPrivacyHub: (() -> Unit)? = null
) {
    val isHi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val context = LocalContext.current
    val todayIso = remember { LeaveSubDateUtils.todayIso() }

    LaunchedEffect(studentDocId, schoolDocId) {
        viewModel?.loadStudentConsentRecord(studentDocId, schoolDocId)
    }

    val profile = uiState.privacyProfileForSchool(schoolDocId)
    val activePurposes = remember(profile) { profile.activePurposes() }
    val record = uiState.consentRecordsByStudentId[studentDocId]
    val summary = remember(activePurposes, record) {
        ConsentRegisterEngine.evaluateCompleteness(activePurposes, record)
    }
    val canEdit = remember(uiState, schoolDocId) {
        uiState.isOwner || uiState.canEdit(com.example.domain.AppModule.SETTINGS) ||
            FeeAccessEvaluator.canEditStudentRegister(uiState.accessProfile, schoolDocId)
    }
    val whatsAppWithdrawn = uiState.isStudentWhatsAppConsentWithdrawn(studentDocId, schoolDocId)
    val photoWithdrawn = uiState.isStudentPhotoConsentWithdrawn(studentDocId, schoolDocId)
    val parentAppWithdrawn = uiState.isStudentParentAppConsentWithdrawn(studentDocId, schoolDocId)

    var markPurpose by remember { mutableStateOf<ConsentPurposeDefinition?>(null) }
    var withdrawPurpose by remember { mutableStateOf<ConsentPurposeDefinition?>(null) }

    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("student_consent_tab_list"),
        contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Completeness summary & quick actions
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = suiteUiStr(isHi, "अभिभावक सहमति स्थिति", "Guardian Consent Status"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        StatusChip(
                            text = "${summary.givenCount}/${summary.totalActivePurposes} " + suiteUiStr(isHi, "प्राप्त", "Given"),
                            tone = when {
                                summary.totalActivePurposes == 0 -> StatusMessageTone.NEUTRAL
                                summary.withdrawnCount > 0 -> StatusMessageTone.WARNING
                                summary.pendingCount == 0 -> StatusMessageTone.SUCCESS
                                else -> StatusMessageTone.INFO
                            }
                        )
                    }

                    if (photoWithdrawn || parentAppWithdrawn || whatsAppWithdrawn) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (parentAppWithdrawn) {
                                StatusChip(
                                    text = suiteUiStr(isHi, "अभिभावक ऐप सहमति वापस — लिंक रद्द", "Parent app consent withdrawn"),
                                    tone = StatusMessageTone.DANGER,
                                    leadingIcon = Icons.Default.Block
                                )
                            }
                            if (photoWithdrawn) {
                                StatusChip(
                                    text = suiteUiStr(isHi, "फ़ोटो सहमति वापस — फ़ोटो छिपी है", "Photo consent withdrawn — hidden"),
                                    tone = StatusMessageTone.WARNING,
                                    leadingIcon = Icons.Default.Warning
                                )
                            }
                            if (whatsAppWithdrawn) {
                                StatusChip(
                                    text = suiteUiStr(isHi, "व्हाट्सऐप सहमति वापस — संदेश बंद", "WhatsApp consent withdrawn — disabled"),
                                    tone = StatusMessageTone.WARNING,
                                    leadingIcon = Icons.Default.Block
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel?.exportConsentFormsPdf(listOf(student)) { file ->
                                    if (file != null) PdfExportHelper.shareFile(context, file, "application/pdf", "Consent Form (A4 PDF)")
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("student_consent_print_form_button")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(suiteUiStr(isHi, "सहमति फ़ॉर्म PDF", "Consent Form PDF"))
                        }

                        if (summary.hasAnyPending) {
                            if (whatsAppWithdrawn) {
                                StatusChip(
                                    text = suiteUiStr(isHi, "व्हाट्सऐप अनुस्मारक अक्षम (सहमति वापस)", "WhatsApp reminder disabled (consent withdrawn)"),
                                    tone = StatusMessageTone.WARNING,
                                    leadingIcon = Icons.Default.Block,
                                    modifier = Modifier.testTag("student_consent_whatsapp_disabled_chip")
                                )
                            } else {
                                OutlinedButton(
                                    enabled = student.mobile.isNotBlank(),
                                    onClick = {
                                        val phone = WhatsAppPhoneNormalizer.normalizeOrNull(student.mobile)?.waMeDigits
                                        if (phone.isNullOrBlank()) {
                                            viewModel?.emitMessage(suiteUiStr(isHi, "वैध मोबाइल नंबर दर्ज नहीं है।", "Valid guardian mobile number not found."))
                                        } else {
                                            val msg = ConsentRegisterEngine.buildWhatsAppPendingReminder(
                                                studentName = student.name,
                                                schoolName = uiState.activeSchool.name,
                                                pendingPurposeNames = if (summary.pendingPurposeNamesHi.size == summary.pendingPurposeNamesEn.size) {
                                                    summary.pendingPurposeNamesHi.zip(summary.pendingPurposeNamesEn) { hi, en -> suiteUiStr(isHi, hi, en) }
                                                } else if (isHi) {
                                                    summary.pendingPurposeNamesHi
                                                } else {
                                                    summary.pendingPurposeNamesEn
                                                },
                                                grievanceContactLine = profile.grievanceOfficerPhone.ifBlank { profile.grievanceOfficerEmail },
                                                isHindi = isHi
                                            )
                                            WhatsAppIntentLauncher.openWhatsAppChat(context, phone, msg)
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("student_consent_whatsapp_reminder_button")
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(suiteUiStr(isHi, "व्हाट्सऐप अनुस्मारक", "WhatsApp Reminder"))
                                }
                            }
                        }

                        if (uiState.canManagePrivacyHub) {
                            OutlinedButton(
                                onClick = {
                                    viewModel?.exportStudentDataCopy(student, includePhoto = false) { pdf, json ->
                                        if (pdf != null) {
                                            PdfExportHelper.shareFile(context, pdf, "application/pdf", "Student Data Copy (PDF)")
                                        } else if (json != null) {
                                            PdfExportHelper.shareFile(context, json, "application/json", "Student Data Copy (JSON)")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("student_consent_export_data_copy_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(suiteUiStr(isHi, "डेटा प्रति (PDF व JSON)", "Data Copy (PDF & JSON)"))
                            }
                        }
                    }
                }
            }
        }

        if (activePurposes.isEmpty()) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    title = suiteUiStr(isHi, "कोई सहमति उद्देश्य परिभाषित नहीं", "No consent purposes configured"),
                    message = suiteUiStr(isHi, "सेटिंग्स -> गोपनीयता और डेटा में जाकर स्कूल के सहमति उद्देश्य जोड़ें।", "Add your school's consent purposes in Settings -> Privacy & Data.")
                )
                if (onOpenPrivacyHub != null && uiState.canManagePrivacyHub) {
                    Spacer(Modifier.heightIn(min = 6.dp))
                    Button(
                        onClick = onOpenPrivacyHub,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(suiteUiStr(isHi, "गोपनीयता और डेटा खोलें", "Open Privacy & Data"))
                    }
                }
            }
        } else {
            items(activePurposes, key = { it.key }) { purpose ->
                val entry = record?.entries?.get(purpose.key)
                val status = entry?.status ?: ConsentStatus.PENDING
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = purpose.displayName(isHi),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusChip(
                                text = suiteUiStr(isHi, status.labelHi, status.labelEn),
                                tone = when (status) {
                                    ConsentStatus.GIVEN -> StatusMessageTone.SUCCESS
                                    ConsentStatus.WITHDRAWN -> StatusMessageTone.DANGER
                                    ConsentStatus.PENDING -> StatusMessageTone.WARNING
                                }
                            )
                        }
                        val desc = purpose.displayDescription(isHi)
                        if (desc.isNotBlank()) {
                            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        if (entry != null && status != ConsentStatus.PENDING) {
                            Text(
                                text = buildString {
                                    if (entry.givenByName.isNotBlank()) append("${entry.givenByName} (${entry.givenByRelation})")
                                    if (entry.consentDateIso.isNotBlank()) append(" • ${formatIstDateDdMmmYyyy(entry.consentDateIso)}")
                                    append(" • ${suiteUiStr(isHi, entry.channel.labelHi, entry.channel.labelEn)}")
                                    if (status == ConsentStatus.WITHDRAWN && entry.withdrawalDateIso.isNotBlank()) {
                                        val withdrawnLabel = suiteUiStr(isHi, "वापस", "Withdrawn")
                                        append("\n$withdrawnLabel ${formatIstDateDdMmmYyyy(entry.withdrawalDateIso)}: ${entry.withdrawalReason}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }

                        if (canEdit) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (status != ConsentStatus.GIVEN) {
                                    Button(
                                        onClick = { markPurpose = purpose },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("consent_mark_given_${purpose.key}")
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(suiteUiStr(isHi, "प्राप्त दर्ज करें", "Mark Received"))
                                    }
                                }
                                if (status == ConsentStatus.GIVEN) {
                                    OutlinedButton(
                                        onClick = { withdrawPurpose = purpose },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("consent_withdraw_${purpose.key}")
                                    ) {
                                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(suiteUiStr(isHi, "वापस लें", "Withdraw"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    markPurpose?.let { purpose ->
        MarkConsentReceivedDialog(
            student = student,
            purpose = purpose,
            noticeVersion = profile.noticeVersion,
            todayIso = todayIso,
            isHi = isHi,
            onDismiss = { markPurpose = null },
            onSave = { entry ->
                viewModel?.updateStudentConsentEntry(student, studentDocId, entry) { ok, _ ->
                    if (ok) markPurpose = null
                }
            }
        )
    }

    withdrawPurpose?.let { purpose ->
        val existing = record?.entries?.get(purpose.key)
        WithdrawConsentDialog(
            purpose = purpose,
            existingEntry = existing,
            todayIso = todayIso,
            isHi = isHi,
            onDismiss = { withdrawPurpose = null },
            onConfirmWithdraw = { entry ->
                viewModel?.updateStudentConsentEntry(student, studentDocId, entry) { ok, _ ->
                    if (ok) withdrawPurpose = null
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarkConsentReceivedDialog(
    student: StudentEntity,
    purpose: ConsentPurposeDefinition,
    noticeVersion: String,
    todayIso: String,
    isHi: Boolean,
    onDismiss: () -> Unit,
    onSave: (ConsentEntry) -> Unit
) {
    val feedback = LocalAppFeedbackHost.current
    var guardianName by remember { mutableStateOf(student.fatherName.ifBlank { student.motherName }) }
    var relation by remember { mutableStateOf(if (student.fatherName.isNotBlank()) "Father" else if (student.motherName.isNotBlank()) "Mother" else "Guardian") }
    var channel by remember { mutableStateOf(ConsentChannel.PAPER_FORM) }
    var dateIso by remember { mutableStateOf(todayIso) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val guardianFocus = remember { FocusRequester() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "सहमति प्राप्त दर्ज करें", "Mark Consent Received"),
        confirmLabel = suiteUiStr(isHi, "सहेजें", "Save"),
        onConfirm = {
            val entry = ConsentEntry(
                purposeKey = purpose.key,
                status = ConsentStatus.GIVEN,
                givenByName = guardianName.trim(),
                givenByRelation = relation.trim(),
                consentDateIso = dateIso.trim(),
                channel = channel,
                noticeVersionAccepted = noticeVersion
            )
            val check = ConsentRegisterEngine.validateConsentEntry(entry)
            if (!check.isValid) {
                errorMsg = suiteUiStr(isHi, check.errorHi, check.errorEn)
                if (guardianName.isBlank()) {
                    focusFirstInvalidField(listOf(true to guardianFocus))
                }
            } else {
                feedback?.showSuccess(
                    suiteUiStr(isHi, "सहमति सहेजी गई।", "Consent recorded.")
                )
                onSave(entry)
            }
        },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        isHindi = isHi
    ) {
        Text(
            text = purpose.displayName(isHi),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        errorMsg?.takeIf { guardianName.isNotBlank() }?.let { err ->
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
        }
        FormField(
            value = guardianName,
            onValueChange = {
                guardianName = it.take(120)
                if (guardianName.isNotBlank()) errorMsg = null
            },
            label = suiteUiStr(isHi, "अभिभावक का नाम *", "Guardian Name *"),
            errorText = if (guardianName.isBlank()) errorMsg else null,
            focusRequester = guardianFocus,
            isHindi = isHi
        )
        FormField(
            value = relation,
            onValueChange = { relation = it.take(40) },
            label = suiteUiStr(isHi, "संबंध", "Relation"),
            isHindi = isHi
        )
        AppDatePickerField(
            isoDateValue = dateIso,
            onIsoDateSelected = { dateIso = it },
            label = suiteUiStr(isHi, "तिथि", "Date"),
            isHindi = isHi,
            required = true,
            allowClear = false
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConsentChannel.entries.forEach { ch ->
                GlassChip(
                    label = suiteUiStr(isHi, ch.labelHi, ch.labelEn),
                    selected = channel == ch,
                    onClick = { channel = ch }
                )
            }
        }
    }
}

@Composable
internal fun WithdrawConsentDialog(
    purpose: ConsentPurposeDefinition,
    existingEntry: ConsentEntry?,
    todayIso: String,
    isHi: Boolean,
    onDismiss: () -> Unit,
    onConfirmWithdraw: (ConsentEntry) -> Unit
) {
    val feedback = LocalAppFeedbackHost.current
    val effect = remember(purpose) { ConsentRegisterEngine.planWithdrawalEffect(listOf(purpose), purpose.key) }
    var reason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val effectPreview = when {
        effect.revokeParentAppAccess -> suiteUiStr(
            isHi,
            "प्रभाव: इस छात्र के सभी सक्रिय अभिभावक ऐप लिंक कोड रद्द होंगे और लिंक किए गए अभिभावक हटाए जाएँगे।",
            "Effect: Revokes all active Parent app link codes and unlinks guardians for this student."
        )
        effect.hideStudentPhoto -> suiteUiStr(
            isHi,
            "प्रभाव: प्रोफ़ाइल, आईडी कार्ड, निर्यात और अभिभावक सारांश से छात्र की फ़ोटो छिपा दी जाएगी।",
            "Effect: Hides student photo in profile, ID cards, exports, and Parent app summary."
        )
        effect.disableWhatsAppShare -> suiteUiStr(
            isHi,
            "प्रभाव: इस छात्र के लिए व्हाट्सऐप संदेश बटन अक्षम हो जाएँगे।",
            "Effect: Disables WhatsApp sharing buttons for this student with an explanatory chip."
        )
        else -> suiteUiStr(
            isHi,
            "प्रभाव: छात्र प्रोफ़ाइल में चेतावनी चिप दिखाई देगी।",
            "Effect: Shows a visible withdrawal warning chip on this student's consent profile."
        )
    }

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "सहमति वापस लें", "Withdraw Consent"),
        confirmLabel = suiteUiStr(isHi, "वापसी की पुष्टि करें", "Confirm Withdrawal"),
        onConfirm = {
            val entry = (existingEntry ?: ConsentEntry(purposeKey = purpose.key)).copy(
                status = ConsentStatus.WITHDRAWN,
                withdrawalDateIso = todayIso,
                withdrawalReason = reason.trim()
            )
            val check = ConsentRegisterEngine.validateConsentEntry(entry)
            if (!check.isValid) {
                errorMsg = suiteUiStr(isHi, check.errorHi, check.errorEn)
            } else {
                feedback?.showInfo(
                    suiteUiStr(isHi, "सहमति वापस दर्ज हुई।", "Consent withdrawal saved.")
                )
                onConfirmWithdraw(entry)
            }
        },
        dismissLabel = suiteUiStr(isHi, "रद्द करें", "Cancel"),
        destructive = true,
        isHindi = isHi
    ) {
        Text(
            text = purpose.displayName(isHi),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        StatusMessageBox(tone = StatusMessageTone.WARNING, message = effectPreview)
        errorMsg?.let { err ->
            StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
        }
        FormField(
            value = reason,
            onValueChange = { reason = it.take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) },
            label = suiteUiStr(isHi, "कारण (वैकल्पिक)", "Withdrawal reason (optional)"),
            singleLine = false,
            maxLines = 3,
            isHindi = isHi
        )
    }
}
