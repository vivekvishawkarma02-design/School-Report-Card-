package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.LegalConfig
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.TextActionButton
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.feedback.FeedbackController
import com.example.util.AppLockController
import com.example.util.MaskedErrorEntry
import com.example.util.MaskedErrorLog
import com.example.util.SupportReportBuilder
import com.example.util.SupportReportState

/**
 * Snapshot of non-PII diagnostic context passed from app state into the Help support sheet.
 */
data class SupportDiagnosticsContext(
    val planId: String = "aarambh",
    val role: String = "NONE",
    val isOnline: Boolean = true,
    val pendingWriteCount: Int? = null,
    val lockEnabled: Boolean = false,
    val isDarkTheme: Boolean = false
)

internal enum class SupportShareOutcome {
    OPENED_CHOOSER,
    FALLBACK_COPIED
}

internal fun copySupportReportToClipboard(context: Context, reportText: String): Boolean {
    return runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("Support Diagnostics", reportText))
        true
    }.getOrDefault(false)
}

internal fun shareSupportReportOrFallbackCopy(
    context: Context,
    reportText: String,
    subject: String,
    chooserTitle: String
): SupportShareOutcome {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_EMAIL, arrayOf(LegalConfig.CONTACT_EMAIL_PLACEHOLDER))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, reportText)
    }
    val hasHandler = runCatching {
        context.packageManager.queryIntentActivities(sendIntent, 0).isNotEmpty()
    }.getOrDefault(false)

    if (!hasHandler) {
        copySupportReportToClipboard(context, reportText)
        return SupportShareOutcome.FALLBACK_COPIED
    }

    return runCatching {
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        AppLockController.notifyGlobalExternalIntentLaunched("support_report_share")
        context.startActivity(chooser)
        SupportShareOutcome.OPENED_CHOOSER
    }.getOrElse {
        copySupportReportToClipboard(context, reportText)
        SupportShareOutcome.FALLBACK_COPIED
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SupportReportBottomSheet(
    isHindi: Boolean,
    diagnosticsContext: SupportDiagnosticsContext,
    feedbackController: FeedbackController,
    onDismissRequest: () -> Unit,
    initialEntriesOverride: List<MaskedErrorEntry>? = null,
    onShareOverride: ((String) -> SupportShareOutcome)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var userNote by rememberSaveable { mutableStateOf("") }
    var entries by remember {
        mutableStateOf(initialEntriesOverride ?: MaskedErrorLog.readEntries(context))
    }
    LaunchedEffect(context, initialEntriesOverride) {
        if (initialEntriesOverride == null) {
            entries = MaskedErrorLog.readEntries(context)
        }
    }

    val generatedAtMs = remember { System.currentTimeMillis() }
    val deviceModel = remember {
        listOf(Build.MANUFACTURER.orEmpty().trim(), Build.MODEL.orEmpty().trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android" }
    }

    val reportText = remember(
        isHindi,
        diagnosticsContext,
        userNote,
        entries,
        generatedAtMs,
        deviceModel
    ) {
        SupportReportBuilder.build(
            SupportReportState(
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                isDebugBuild = BuildConfig.DEBUG,
                androidSdkInt = Build.VERSION.SDK_INT,
                deviceModel = deviceModel,
                languageTag = if (isHindi) "hi" else "en",
                themeTag = if (diagnosticsContext.isDarkTheme) "dark" else "light",
                planId = diagnosticsContext.planId,
                lockEnabled = diagnosticsContext.lockEnabled,
                role = diagnosticsContext.role,
                isOnline = diagnosticsContext.isOnline,
                pendingWriteCount = diagnosticsContext.pendingWriteCount,
                entries = entries,
                userNote = userNote,
                generatedAtMs = generatedAtMs
            )
        )
    }

    val onCopyClick: () -> Unit = {
        val copied = copySupportReportToClipboard(context, reportText)
        if (copied) {
            feedbackController.showSuccess(
                p10Label(
                    isHindi,
                    "सहायता रिपोर्ट क्लिपबोर्ड पर कॉपी हो गई।",
                    "Support report copied to clipboard."
                )
            )
        } else {
            feedbackController.showError(
                p10Label(
                    isHindi,
                    "रिपोर्ट कॉपी नहीं हो सकी। कृपया फिर से प्रयास करें।",
                    "Could not copy report. Please try again."
                )
            )
        }
    }

    val onShareClick: () -> Unit = {
        val subject = p10Label(
            isHindi,
            "School Report Card सहायता रिपोर्ट",
            "School Report Card Support Report"
        )
        val chooserTitle = p10Label(
            isHindi,
            "सहायता रिपोर्ट शेयर करें",
            "Share support report"
        )
        val outcome = onShareOverride?.invoke(reportText)
            ?: shareSupportReportOrFallbackCopy(
                context = context,
                reportText = reportText,
                subject = subject,
                chooserTitle = chooserTitle
            )
        when (outcome) {
            SupportShareOutcome.OPENED_CHOOSER -> {
                feedbackController.showInfo(
                    p10Label(
                        isHindi,
                        "शेयर विकल्प खुल गया है — केवल आपके द्वारा चुनी गई रिपोर्ट ही भेजी जाएगी।",
                        "Share sheet opened — only what you choose to send leaves this device."
                    )
                )
            }
            SupportShareOutcome.FALLBACK_COPIED -> {
                feedbackController.showInfo(
                    p10Label(
                        isHindi,
                        "कोई ईमेल या शेयर ऐप नहीं मिला — रिपोर्ट क्लिपबोर्ड पर कॉपी कर दी गई है।",
                        "No share or email app found — report copied to clipboard."
                    )
                )
            }
        }
    }

    val onClearClick: () -> Unit = {
        MaskedErrorLog.clear(context)
        entries = emptyList()
        feedbackController.showSuccess(
            p10Label(
                isHindi,
                "स्थानीय डायग्नोस्टिक लॉग साफ़ कर दिए गए।",
                "Local diagnostic log cleared."
            )
        )
    }

    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        title = p10Label(isHindi, "समस्या बताओ", "Report a problem"),
        subtitle = p10Label(
            isHindi,
            "केवल तकनीकी विवरण और हाल की छिपी हुई त्रुटियाँ",
            "Technical details and recent masked errors only"
        ),
        isHindi = isHindi,
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackPrimaryButtons = maxWidth < 290.dp || (density.fontScale >= 1.25f && maxWidth < 340.dp)
                    if (stackPrimaryButtons) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            PrimaryButton(
                                text = p10Label(isHindi, "शेयर करें", "Share"),
                                onClick = onShareClick,
                                leadingIcon = Icons.Default.Share,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("support_report_share_button")
                            )
                            SecondaryButton(
                                text = p10Label(isHindi, "कॉपी करें", "Copy"),
                                onClick = onCopyClick,
                                leadingIcon = Icons.Default.ContentCopy,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("support_report_copy_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            SecondaryButton(
                                text = p10Label(isHindi, "कॉपी करें", "Copy"),
                                onClick = onCopyClick,
                                leadingIcon = Icons.Default.ContentCopy,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("support_report_copy_button")
                            )
                            PrimaryButton(
                                text = p10Label(isHindi, "शेयर करें", "Share"),
                                onClick = onShareClick,
                                leadingIcon = Icons.Default.Share,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("support_report_share_button")
                            )
                        }
                    }
                }
                TextActionButton(
                    text = p10Label(isHindi, "डायग्नोस्टिक्स साफ़ करें", "Clear diagnostics"),
                    onClick = onClearClick,
                    leadingIcon = Icons.Default.DeleteSweep,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("support_report_clear_button")
                )
            }
        }
    ) {
        StatusMessageBox(
            tone = StatusMessageTone.INFO,
            icon = Icons.Default.Info,
            message = p10Label(
                isHindi,
                "इसमें कोई नाम, फ़ोन या फ़ीस की जानकारी नहीं जाती। यह रिपोर्ट तब तक फ़ोन से बाहर नहीं जाती जब तक आप स्वयं शेयर न करें।",
                "No names, phone numbers, or fee details are included. Nothing leaves your device unless you choose Share."
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("support_report_privacy_note")
        )

        FormField(
            value = userNote,
            onValueChange = { updated ->
                userNote = updated.take(SupportReportBuilder.MAX_USER_NOTE_LENGTH)
            },
            label = p10Label(isHindi, "समस्या का विवरण (वैकल्पिक)", "Describe the issue (optional)"),
            placeholder = p10Label(
                isHindi,
                "कृपया यहाँ किसी व्यक्ति का नाम, फ़ोन नंबर या व्यक्तिगत जानकारी न लिखें",
                "Please avoid typing personal names, phones, or IDs here"
            ),
            helperText = p10Label(
                isHindi,
                "कोई व्यक्तिगत जानकारी न लिखें (${userNote.length}/${SupportReportBuilder.MAX_USER_NOTE_LENGTH})",
                "Do not enter personal details (${userNote.length}/${SupportReportBuilder.MAX_USER_NOTE_LENGTH})"
            ),
            singleLine = false,
            maxLines = 4,
            fieldTestTag = "support_report_note_input",
            isHindi = isHindi
        )

        Text(
            text = p10Label(isHindi, "रिपोर्ट पूर्वावलोकन (केवल पढ़ने के लिए)", "Report Preview (Read-only)"),
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                isHindi = isHindi
            ),
            color = MaterialTheme.colorScheme.onSurface
        )

        InfoCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("support_report_preview_card")
        ) {
            SelectionContainer {
                Text(
                    text = reportText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = DesignTokens.Spacing.xs)
                        .testTag("support_report_preview_text")
                )
            }
        }
    }
}
