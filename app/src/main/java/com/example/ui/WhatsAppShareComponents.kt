package com.example.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DuplicateSendDetector
import com.example.domain.DuplicateSendWarning
import com.example.domain.FeeMessageSentLog
import com.example.domain.FeeMessageTemplates
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PhoneValidationResult
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueState
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.domain.WhatsAppPrivacySanitizer
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.FeedbackController
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.WhatsAppIntentLauncher
import com.example.util.WhatsAppLaunchResult
import java.io.File

data class WhatsAppShareRequest(
    val schoolDocId: String = "",
    val studentDocId: String = "",
    val studentName: String = "",
    val className: String = "",
    val section: String = "",
    val guardianName: String = "",
    val rawMobile: String = "",
    val messageType: WhatsAppMessageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
    val contextDetail: String = LeaveSubDateUtils.todayIso(),
    val initialMessage: String,
    val attachmentFile: File? = null,
    val attachmentMimeType: String = "application/pdf",
    val attachmentLabel: String = "",
    val allowDirectShareWithoutPhone: Boolean = false,
    val promptSentConfirmation: Boolean = true,
    val sentConfirmTestTag: String = "whatsapp_sent_confirm_button",
    val onSentRecorded: () -> Unit = {}
)

internal data class PendingNotInstalledPayload(
    val text: String,
    val file: File?,
    val mimeType: String
)

internal data class PendingSentConfirmationPayload(
    val request: WhatsAppShareRequest,
    val finalText: String,
    val validE164: String
)

@Stable
class WhatsAppShareController(
    private val context: Context,
    private val feedback: FeedbackController,
    private val isHindi: Boolean,
    private val sentLogsProvider: () -> List<FeeMessageSentLog>,
    private val onLogSent: (WhatsAppShareRequest, String, String) -> Unit
) {
    internal var previewRequest by mutableStateOf<WhatsAppShareRequest?>(null)
    internal var notInstalledPayload by mutableStateOf<PendingNotInstalledPayload?>(null)
    internal var sentConfirmPayload by mutableStateOf<PendingSentConfirmationPayload?>(null)

    fun share(request: WhatsAppShareRequest) {
        val cleaned = WhatsAppPrivacySanitizer.sanitizeOutgoingText(request.initialMessage)
        previewRequest = request.copy(initialMessage = cleaned)
    }

    internal fun launchFromPreview(request: WhatsAppShareRequest, editedText: String) {
        val sanitizedText = WhatsAppPrivacySanitizer.sanitizeOutgoingText(editedText).trim()
        val phoneRes = WhatsAppPhoneNormalizer.normalizeIndianMobile(request.rawMobile)
        val validPhone = phoneRes as? PhoneValidationResult.Valid

        if (request.attachmentFile == null && validPhone == null && !request.allowDirectShareWithoutPhone) {
            val reason = (phoneRes as? PhoneValidationResult.Invalid)?.reason
                ?: if (isHindi) "मान्य 10 अंकों का भारतीय मोबाइल नंबर नहीं मिला।" else "Valid 10-digit Indian mobile number is required."
            feedback.showError(reason)
            return
        }

        val launchResult = when {
            request.attachmentFile != null -> {
                WhatsAppIntentLauncher.shareFileToWhatsApp(
                    context = context,
                    file = request.attachmentFile,
                    mimeType = request.attachmentMimeType,
                    caption = sanitizedText,
                    waMeDigitsOptional = validPhone?.waMeDigits
                )
            }
            validPhone != null -> {
                WhatsAppIntentLauncher.openWhatsAppChat(
                    context = context,
                    waMeDigits = validPhone.waMeDigits,
                    messageText = sanitizedText
                )
            }
            else -> {
                WhatsAppIntentLauncher.shareTextDirectToWhatsApp(
                    context = context,
                    messageText = sanitizedText
                )
            }
        }

        previewRequest = null
        when (launchResult) {
            is WhatsAppLaunchResult.Launched -> {
                if (request.promptSentConfirmation) {
                    sentConfirmPayload = PendingSentConfirmationPayload(
                        request = request,
                        finalText = sanitizedText,
                        validE164 = validPhone?.e164WithPlus.orEmpty()
                    )
                }
            }
            is WhatsAppLaunchResult.NotInstalled -> {
                notInstalledPayload = PendingNotInstalledPayload(
                    text = sanitizedText,
                    file = request.attachmentFile,
                    mimeType = request.attachmentMimeType
                )
            }
        }
    }

    internal fun shareViaOtherAppsFromPreview(request: WhatsAppShareRequest, editedText: String) {
        val sanitizedText = WhatsAppPrivacySanitizer.sanitizeOutgoingText(editedText).trim()
        previewRequest = null
        val ok = WhatsAppIntentLauncher.shareViaOtherApps(
            context = context,
            text = sanitizedText,
            file = request.attachmentFile,
            mimeType = request.attachmentMimeType,
            chooserTitle = if (isHindi) "अन्य ऐप से साझा करें" else "Share via other apps"
        )
        if (!ok) {
            feedback.showError(
                if (isHindi) "साझा करने के लिए कोई ऐप उपलब्ध नहीं है।" else "No app available to share this content."
            )
        }
    }

    internal fun copyFromPreview(editedText: String) {
        val sanitizedText = WhatsAppPrivacySanitizer.sanitizeOutgoingText(editedText).trim()
        WhatsAppIntentLauncher.copyToClipboard(context, "WhatsApp Message", sanitizedText)
        feedback.showSuccess(if (isHindi) "संदेश क्लिपबोर्ड पर कॉपी हो गया" else "Message copied to clipboard")
    }

    internal fun duplicateWarningFor(request: WhatsAppShareRequest): DuplicateSendWarning? {
        if (request.studentDocId.isBlank()) return null
        return DuplicateSendDetector.findDuplicateSentToday(
            sentLogs = sentLogsProvider(),
            studentId = request.studentDocId,
            messageType = request.messageType
        )
    }

    internal fun confirmSent() {
        val payload = sentConfirmPayload ?: return
        sentConfirmPayload = null
        onLogSent(payload.request, payload.finalText, payload.validE164)
        payload.request.onSentRecorded()
    }

    internal fun dismissSentConfirm() {
        sentConfirmPayload = null
    }

    internal fun copyFromNotInstalled() {
        val payload = notInstalledPayload ?: return
        WhatsAppIntentLauncher.copyToClipboard(context, "WhatsApp Message", payload.text)
        feedback.showSuccess(if (isHindi) "संदेश कॉपी हो गया" else "Message copied to clipboard")
        notInstalledPayload = null
    }

    internal fun shareOtherFromNotInstalled() {
        val payload = notInstalledPayload ?: return
        notInstalledPayload = null
        val ok = WhatsAppIntentLauncher.shareViaOtherApps(
            context = context,
            text = payload.text,
            file = payload.file,
            mimeType = payload.mimeType,
            chooserTitle = if (isHindi) "अन्य ऐप से भेजें" else "Share via other apps"
        )
        if (!ok) {
            feedback.showError(
                if (isHindi) "कोई साझा करने वाला ऐप नहीं मिला।" else "No sharing app found on this device."
            )
        }
    }
}

@Composable
fun rememberWhatsAppShareController(
    uiState: SchoolUiState? = null,
    viewModel: SchoolViewModel? = null
): WhatsAppShareController {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val isHindi = uiState?.phase10HindiLabels ?: false
    val currentLogs by remember(uiState?.feeMessageSentLogs) {
        mutableStateOf(uiState?.feeMessageSentLogs ?: emptyList())
    }
    val controller = remember(context, feedback, viewModel) {
        WhatsAppShareController(
            context = context,
            feedback = feedback,
            isHindi = isHindi,
            sentLogsProvider = { viewModel?.uiState?.value?.feeMessageSentLogs ?: uiState?.feeMessageSentLogs ?: emptyList() },
            onLogSent = { req, finalText, validE164 ->
                viewModel?.logWhatsAppMessageSent(
                    schoolDocId = req.schoolDocId,
                    studentDocId = req.studentDocId,
                    studentName = req.studentName,
                    className = req.className,
                    section = req.section,
                    guardianName = req.guardianName,
                    rawMobile = validE164.ifBlank { req.rawMobile },
                    messageType = req.messageType,
                    contextDetail = req.contextDetail,
                    messageText = finalText
                )
            }
        )
    }

    WhatsAppShareHost(
        controller = controller,
        isHindi = isHindi
    )
    val _logsTouch = currentLogs.size
    return controller
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatsAppShareHost(
    controller: WhatsAppShareController,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val previewReq = controller.previewRequest
    if (previewReq != null) {
        var messageDraft by remember(previewReq) { mutableStateOf(previewReq.initialMessage) }
        val phoneCheck = remember(previewReq.rawMobile) {
            WhatsAppPhoneNormalizer.normalizeIndianMobile(previewReq.rawMobile)
        }
        val dupWarning = remember(previewReq) { controller.duplicateWarningFor(previewReq) }
        val hasPrivacyRisk = remember(messageDraft) {
            WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(messageDraft)
        }
        val canOpenWhatsApp = (phoneCheck is PhoneValidationResult.Valid) ||
            previewReq.allowDirectShareWithoutPhone ||
            previewReq.attachmentFile != null

        GlassDialog(
            onDismissRequest = { controller.previewRequest = null },
            title = if (isHindi) "व्हाट्सएप संदेश पूर्वावलोकन" else "WhatsApp Share Preview",
            subtitle = if (isHindi) previewReq.messageType.labelHi else previewReq.messageType.labelEn,
            icon = Icons.AutoMirrored.Filled.Send,
            confirmLabel = if (isHindi) "व्हाट्सएप खोलें" else "Open WhatsApp",
            confirmEnabled = canOpenWhatsApp && (messageDraft.isNotBlank() || previewReq.attachmentFile != null),
            confirmTestTag = "whatsapp_preview_send_button",
            dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
            onConfirm = { controller.launchFromPreview(previewReq, messageDraft) },
            onDismiss = { controller.previewRequest = null }
        ) {
            if (previewReq.studentName.isNotBlank() || previewReq.guardianName.isNotBlank()) {
                val classSuffix = listOf(previewReq.className, previewReq.section)
                    .filter { it.isNotBlank() }
                    .joinToString("-")
                Text(
                    text = buildString {
                        if (previewReq.studentName.isNotBlank()) append(previewReq.studentName)
                        if (classSuffix.isNotBlank()) append(" ($classSuffix)")
                        if (previewReq.guardianName.isNotBlank()) append(" • ${previewReq.guardianName}")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }

            when (phoneCheck) {
                is PhoneValidationResult.Valid -> {
                    Surface(
                        color = colors.positiveAmount.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(radii.sm)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "नंबर: ${phoneCheck.e164WithPlus}"
                            } else {
                                "Recipient: ${phoneCheck.e164WithPlus}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.positiveAmount,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                is PhoneValidationResult.Invalid -> {
                    if (!previewReq.allowDirectShareWithoutPhone || previewReq.rawMobile.isNotBlank()) {
                        Surface(
                            color = if (previewReq.allowDirectShareWithoutPhone) {
                                colors.primaryAccent.copy(alpha = 0.14f)
                            } else {
                                colors.negativeAmount.copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(radii.sm)
                        ) {
                            Text(
                                text = if (previewReq.allowDirectShareWithoutPhone) {
                                    if (isHindi) "सीधा साझा मोड — व्हाट्सएप में संपर्क चुनें" else "Direct share mode — choose chat inside WhatsApp"
                                } else {
                                    phoneCheck.reason
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (previewReq.allowDirectShareWithoutPhone) colors.primaryAccent else colors.negativeAmount,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (dupWarning != null) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(radii.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_duplicate_warning_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isHindi) dupWarning.messageHi else dupWarning.messageEn,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (hasPrivacyRisk) {
                Surface(
                    color = colors.negativeAmount.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(radii.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isHindi) {
                            "सुरक्षा चेतावनी: आधार/पैन जैसी पहचान संख्या भेजते समय स्वतः हटा दी जाएगी।"
                        } else {
                            "Privacy guard: Aadhaar/PAN/document IDs will be redacted automatically before sending."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.negativeAmount,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (previewReq.attachmentFile != null) {
                Surface(
                    color = colors.primaryAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(radii.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_preview_attachment_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Attachment,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = previewReq.attachmentLabel.ifBlank { previewReq.attachmentFile.name },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            GlassTextField(
                value = messageDraft,
                onValueChange = { messageDraft = it },
                label = if (isHindi) "संदेश (संपादित करें)" else "Message (edit before sending)",
                singleLine = false,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whatsapp_preview_message_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassButton(
                    text = if (isHindi) "कॉपी करें" else "Copy Text",
                    onClick = { controller.copyFromPreview(messageDraft) },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.ContentCopy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("whatsapp_preview_copy_button")
                )
                GlassButton(
                    text = if (isHindi) "अन्य ऐप से भेजें" else "Other Apps",
                    onClick = { controller.shareViaOtherAppsFromPreview(previewReq, messageDraft) },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Share,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("whatsapp_preview_other_apps_button")
                )
            }
        }
    }

    val notInstalled = controller.notInstalledPayload
    if (notInstalled != null) {
        GlassDialog(
            onDismissRequest = { controller.notInstalledPayload = null },
            title = if (isHindi) "व्हाट्सएप इंस्टॉल नहीं है" else "WhatsApp not installed",
            subtitle = if (isHindi) {
                "इस डिवाइस पर WhatsApp या WhatsApp Business नहीं मिला।"
            } else {
                "Neither WhatsApp nor WhatsApp Business was found on this device."
            },
            icon = Icons.Default.Warning,
            confirmLabel = if (isHindi) "अन्य ऐप से साझा करें" else "Share via other apps",
            confirmTestTag = "whatsapp_not_installed_share_other_btn",
            dismissLabel = if (isHindi) "बंद करें" else "Close",
            onConfirm = { controller.shareOtherFromNotInstalled() },
            onDismiss = { controller.notInstalledPayload = null }
        ) {
            GlassButton(
                text = if (isHindi) "संदेश कॉपी करें" else "Copy text",
                onClick = { controller.copyFromNotInstalled() },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.ContentCopy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("whatsapp_not_installed_copy_btn")
            )
        }
    }

    val confirmPayload = controller.sentConfirmPayload
    if (confirmPayload != null) {
        val req = confirmPayload.request
        val displayTarget = buildString {
            if (req.guardianName.isNotBlank()) append(req.guardianName) else append(req.studentName.ifBlank { "Recipient" })
            val masked = WhatsAppPhoneNormalizer.maskMobileForLog(confirmPayload.validE164)
            if (masked != "—") append(" ($masked)")
        }
        GlassDialog(
            onDismissRequest = { controller.dismissSentConfirm() },
            title = if (isHindi) "क्या संदेश भेजा गया? (Sent?)" else "Sent?",
            icon = Icons.Default.CheckCircle,
            confirmLabel = if (isHindi) "हाँ, भेजा दर्ज करें" else "Yes, Mark Sent",
            confirmTestTag = req.sentConfirmTestTag,
            dismissLabel = if (isHindi) "अभी नहीं" else "Not Yet",
            onConfirm = { controller.confirmSent() },
            onDismiss = { controller.dismissSentConfirm() }
        ) {
            Text(
                text = if (isHindi) {
                    "क्या आपने $displayTarget को ${req.messageType.labelHi} व्हाट्सएप पर भेजा? समय दर्ज करने के लिए 'हाँ, भेजा दर्ज करें' चुनें।"
                } else {
                    "Did you send the WhatsApp ${req.messageType.labelEn} to $displayTarget? Mark as Sent to record date and time."
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatsAppBulkQueueDialog(
    queueState: WhatsAppBulkQueueState,
    sentLogs: List<FeeMessageSentLog>,
    isHindi: Boolean,
    onUpdateState: (WhatsAppBulkQueueState) -> Unit,
    onMarkItemSent: (com.example.domain.WhatsAppBulkQueueItem, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val currentItem = queueState.currentItem
    var showNotInstalledFallback by remember { mutableStateOf<String?>(null) }

    if (showNotInstalledFallback != null) {
        val fallbackText = showNotInstalledFallback!!
        GlassDialog(
            onDismissRequest = { showNotInstalledFallback = null },
            title = if (isHindi) "व्हाट्सएप इंस्टॉल नहीं है" else "WhatsApp not installed",
            confirmLabel = if (isHindi) "अन्य ऐप से भेजें" else "Share via other apps",
            confirmTestTag = "whatsapp_queue_not_installed_share_btn",
            dismissLabel = if (isHindi) "बंद करें" else "Close",
            onConfirm = {
                showNotInstalledFallback = null
                WhatsAppIntentLauncher.shareViaOtherApps(context, fallbackText)
            },
            onDismiss = { showNotInstalledFallback = null }
        ) {
            GlassButton(
                text = if (isHindi) "संदेश कॉपी करें" else "Copy text",
                onClick = {
                    WhatsAppIntentLauncher.copyToClipboard(context, "WhatsApp Queue", fallbackText)
                    feedback.showSuccess(if (isHindi) "संदेश कॉपी हो गया" else "Message copied")
                    showNotInstalledFallback = null
                },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.ContentCopy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            )
        }
    }

    if (queueState.isFinished || currentItem == null) {
        GlassDialog(
            onDismissRequest = onDismiss,
            title = if (isHindi) "${queueState.titleHi} — पूर्ण" else "${queueState.titleEn} — Complete",
            icon = Icons.Default.CheckCircle,
            confirmLabel = if (isHindi) "पूर्ण" else "Done",
            confirmTestTag = "whatsapp_queue_done_btn",
            dismissLabel = null,
            onConfirm = onDismiss
        ) {
            Text(
                text = if (isHindi) {
                    "कुल: ${queueState.totalCount} • भेजे गए: ${queueState.sentIds.size} • छोड़े गए: ${queueState.skippedIds.size}"
                } else {
                    "Total: ${queueState.totalCount} • Sent: ${queueState.sentIds.size} • Skipped: ${queueState.skippedIds.size}"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        return
    }

    var editedMessage by remember(currentItem.id, currentItem.messageText) {
        mutableStateOf(WhatsAppPrivacySanitizer.sanitizeOutgoingText(currentItem.messageText))
    }
    val validPhone = remember(currentItem.rawMobile) {
        WhatsAppPhoneNormalizer.normalizeOrNull(currentItem.rawMobile)
    }
    val dupWarning = remember(currentItem.studentDocId, currentItem.messageType, sentLogs) {
        DuplicateSendDetector.findDuplicateSentToday(
            sentLogs = sentLogs,
            studentId = currentItem.studentDocId,
            messageType = currentItem.messageType
        )
    }

    if (queueState.awaitingSentConfirmation) {
        GlassDialog(
            onDismissRequest = {
                onUpdateState(WhatsAppBulkQueueEngine.cancelSentPromptStayOnCurrent(queueState))
            },
            title = if (isHindi) "क्या संदेश भेजा गया?" else "Sent?",
            subtitle = queueState.progressLabel(isHindi),
            icon = Icons.Default.CheckCircle,
            confirmLabel = if (isHindi) "हाँ, भेजा (अगला)" else "Yes, Mark Sent & Next",
            confirmTestTag = "whatsapp_queue_confirm_sent_btn",
            dismissLabel = if (isHindi) "अभी नहीं" else "Not Yet",
            onConfirm = {
                onMarkItemSent(currentItem, editedMessage)
                onUpdateState(WhatsAppBulkQueueEngine.markCurrentSentAndAdvance(queueState))
            },
            onDismiss = {
                onUpdateState(WhatsAppBulkQueueEngine.cancelSentPromptStayOnCurrent(queueState))
            }
        ) {
            Text(
                text = if (isHindi) {
                    "${currentItem.studentName} (${currentItem.guardianName}) को भेजा गया दर्ज कर अगले पर जाएं?"
                } else {
                    "Mark sent for ${currentItem.studentName} (${currentItem.guardianName}) and move to next?"
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
        return
    }

    GlassDialog(
        onDismissRequest = { onUpdateState(WhatsAppBulkQueueEngine.pauseQueue(queueState)) },
        title = if (isHindi) queueState.titleHi else queueState.titleEn,
        subtitle = queueState.progressLabel(isHindi),
        icon = Icons.AutoMirrored.Filled.Send,
        confirmLabel = if (isHindi) "भेजें (WhatsApp)" else "Send",
        confirmEnabled = validPhone != null && editedMessage.isNotBlank(),
        confirmTestTag = "whatsapp_queue_send_btn",
        dismissLabel = if (isHindi) "रोकें (Pause)" else "Pause",
        onConfirm = {
            val phone = validPhone ?: return@GlassDialog
            when (WhatsAppIntentLauncher.openWhatsAppChat(context, phone.waMeDigits, editedMessage)) {
                is WhatsAppLaunchResult.Launched -> {
                    onUpdateState(WhatsAppBulkQueueEngine.markLaunched(queueState))
                }
                is WhatsAppLaunchResult.NotInstalled -> {
                    showNotInstalledFallback = editedMessage
                }
            }
        },
        onDismiss = { onUpdateState(WhatsAppBulkQueueEngine.pauseQueue(queueState)) }
    ) {
        val ratio = ((queueState.currentIndex + 1).toFloat() / queueState.totalCount.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("whatsapp_queue_progress")
        )
        Text(
            text = if (isHindi) {
                "भेजे गए: ${queueState.sentIds.size} • छोड़े गए: ${queueState.skippedIds.size} • शेष: ${queueState.remainingCount}"
            } else {
                "Sent: ${queueState.sentIds.size} • Skipped: ${queueState.skippedIds.size} • Remaining: ${queueState.remainingCount}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )

        GlassSurface(
            shape = RoundedCornerShape(radii.md),
            intensity = GlassIntensity.Subtle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${currentItem.studentName} (${currentItem.classSection})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (validPhone != null) {
                        "${currentItem.guardianName} • ${validPhone.e164WithPlus}"
                    } else {
                        "${currentItem.guardianName} • ${if (isHindi) "अमान्य नंबर: ${currentItem.rawMobile.ifBlank { "—" }}" else "Invalid phone: ${currentItem.rawMobile.ifBlank { "—" }}"}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (validPhone != null) colors.positiveAmount else colors.negativeAmount
                )
            }
        }

        if (dupWarning != null) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(radii.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isHindi) dupWarning.messageHi else dupWarning.messageEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        GlassTextField(
            value = editedMessage,
            onValueChange = { editedMessage = it },
            label = if (isHindi) "संदेश" else "Message",
            singleLine = false,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth()
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassButton(
                text = if (isHindi) "भेजा?" else "Mark Sent?",
                onClick = { onUpdateState(WhatsAppBulkQueueEngine.markLaunched(queueState)) },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.CheckCircle,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whatsapp_queue_mark_sent_btn")
            )
            GlassButton(
                text = if (isHindi) "छोड़ें" else "Skip",
                onClick = { onUpdateState(WhatsAppBulkQueueEngine.skipCurrentAndAdvance(queueState)) },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.SkipNext,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whatsapp_queue_skip_btn")
            )
            GlassButton(
                text = if (isHindi) "अगला" else "Next",
                onClick = { onUpdateState(WhatsAppBulkQueueEngine.advanceNextWithoutMarking(queueState)) },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.SkipNext,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whatsapp_queue_next_btn")
            )
            GlassButton(
                text = if (isHindi) "रोकें" else "Pause",
                onClick = { onUpdateState(WhatsAppBulkQueueEngine.pauseQueue(queueState)) },
                variant = GlassButtonVariant.Text,
                leadingIcon = Icons.Default.Pause,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whatsapp_queue_pause_btn")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolWhatsAppTemplatesDialog(
    initialTemplates: FeeMessageTemplates,
    isOwner: Boolean,
    isHindi: Boolean,
    onSaveTemplates: (FeeMessageTemplates, onDone: (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var selectedType by remember { mutableStateOf(WhatsAppMessageType.FEE_DUE_REMINDER) }
    var draftMap by remember(initialTemplates) {
        mutableStateOf(
            mapOf(
                WhatsAppMessageType.FEE_DUE_REMINDER to initialTemplates.feeDueTemplate,
                WhatsAppMessageType.FEE_RECEIPT to initialTemplates.feeReceiptTemplate,
                WhatsAppMessageType.TRANSPORT_DUE_REMINDER to initialTemplates.transportDueTemplate,
                WhatsAppMessageType.ATTENDANCE_ABSENT to initialTemplates.absentNoteTemplate,
                WhatsAppMessageType.RESULT_MARKSHEET_READY to initialTemplates.resultReadyTemplate,
                WhatsAppMessageType.DIARY_HOMEWORK to initialTemplates.diaryNoteTemplate,
                WhatsAppMessageType.BIRTHDAY_WISH to initialTemplates.birthdayTemplate,
                WhatsAppMessageType.ENQUIRY_FOLLOW_UP to initialTemplates.enquiryTemplate,
                WhatsAppMessageType.PTM_INVITE to initialTemplates.ptmTemplate,
                WhatsAppMessageType.GENERAL_ANNOUNCEMENT to initialTemplates.generalTemplate
            )
        )
    }
    val placeholders = listOf("{student}", "{guardian}", "{class}", "{amount}", "{date}", "{months}", "{school}", "{exam}", "{homework}")

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "व्हाट्सएप संदेश टेम्पलेट (10)" else "School WhatsApp Templates (10)",
        subtitle = if (!isOwner) {
            if (isHindi) "केवल स्कूल स्वामी (Owner) संपादित कर सकते हैं" else "Owner-only editing (View only)"
        } else {
            if (isHindi) "सभी 10 स्कूल मॉड्यूल संदेश टेम्पलेट बदलें" else "Customize bilingual templates across all school modules"
        },
        confirmLabel = if (isOwner) {
            if (isHindi) "टेम्पलेट सहेजें" else "Save Templates"
        } else {
            if (isHindi) "बंद करें" else "Close"
        },
        confirmEnabled = true,
        confirmTestTag = "owner_templates_save_button",
        dismissLabel = if (isOwner) (if (isHindi) "रद्द करें" else "Cancel") else null,
        onConfirm = {
            if (!isOwner) {
                onDismiss()
                return@GlassDialog
            }
            val updated = FeeMessageTemplates(
                feeDueTemplate = draftMap[WhatsAppMessageType.FEE_DUE_REMINDER].orEmpty(),
                feeReceiptTemplate = draftMap[WhatsAppMessageType.FEE_RECEIPT].orEmpty(),
                transportDueTemplate = draftMap[WhatsAppMessageType.TRANSPORT_DUE_REMINDER].orEmpty(),
                absentNoteTemplate = draftMap[WhatsAppMessageType.ATTENDANCE_ABSENT].orEmpty(),
                resultReadyTemplate = draftMap[WhatsAppMessageType.RESULT_MARKSHEET_READY].orEmpty(),
                diaryNoteTemplate = draftMap[WhatsAppMessageType.DIARY_HOMEWORK].orEmpty(),
                birthdayTemplate = draftMap[WhatsAppMessageType.BIRTHDAY_WISH].orEmpty(),
                enquiryTemplate = draftMap[WhatsAppMessageType.ENQUIRY_FOLLOW_UP].orEmpty(),
                ptmTemplate = draftMap[WhatsAppMessageType.PTM_INVITE].orEmpty(),
                generalTemplate = draftMap[WhatsAppMessageType.GENERAL_ANNOUNCEMENT].orEmpty()
            )
            onSaveTemplates(updated) { ok ->
                if (ok) onDismiss()
            }
        },
        onDismiss = onDismiss
    ) {
        if (!isOwner) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(radii.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isHindi) {
                        "टेम्पलेट केवल स्कूल स्वामी (Owner) ही संपादित कर सकते हैं।"
                    } else {
                        "Only the School Owner can edit school WhatsApp templates."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WhatsAppMessageType.entries.forEach { msgType ->
                GlassChip(
                    label = if (isHindi) msgType.labelHi else msgType.labelEn,
                    selected = selectedType == msgType,
                    onClick = { selectedType = msgType },
                    modifier = Modifier.testTag("template_chip_${msgType.name.lowercase()}")
                )
            }
        }

        HorizontalDivider()

        val activeText = draftMap[selectedType].orEmpty()
        GlassTextField(
            value = activeText,
            onValueChange = { updated ->
                if (isOwner) {
                    draftMap = draftMap + (selectedType to updated)
                }
            },
            label = if (isHindi) selectedType.labelHi else selectedType.labelEn,
            readOnly = !isOwner,
            singleLine = false,
            maxLines = 5,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("owner_template_editor_input")
        )

        if (isOwner) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val _tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    placeholders.forEach { token ->
                        GlassChip(
                            label = token,
                            selected = activeText.contains(token, ignoreCase = true),
                            onClick = {
                                val next = if (activeText.endsWith(" ") || activeText.isEmpty()) {
                                    "$activeText$token"
                                } else {
                                    "$activeText $token"
                                }
                                draftMap = draftMap + (selectedType to next)
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.size(2.dp))
            GlassButton(
                text = if (isHindi) "डिफ़ॉल्ट हिंदी/अंग्रेज़ी पुनर्स्थापित करें" else "Reset Selected to Default",
                onClick = {
                    val def = selectedType.defaultTemplate(isHindi)
                    draftMap = draftMap + (selectedType to def)
                },
                variant = GlassButtonVariant.Text,
                leadingIcon = Icons.Default.RestartAlt,
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}
