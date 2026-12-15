package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.OfflinePrefsStore
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.feedback.FeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.AppLockController
import com.example.util.AppLockGraceDelay
import com.example.util.CrashReporter
import com.example.util.DeviceCredentialCapability

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSecurityAndCrashDiagnosticsCard(
    appLockController: AppLockController,
    offlinePrefs: OfflinePrefsStore,
    fragmentActivity: FragmentActivity?,
    feedbackController: FeedbackController?,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val appLockState by appLockController.uiState.collectAsStateWithLifecycle()
    val crashReportingEnabled by CrashReporter.isCollectionEnabled.collectAsStateWithLifecycle()
    remember(offlinePrefs) { offlinePrefs.isScreenshotProtectionEnabled() }
    val effectiveScreenshotProtection by OfflinePrefsStore.screenshotProtectionState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val rowClipShape = RoundedCornerShape(AppTheme.radii.sm)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_security_and_crash_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = colors.primaryAccent
                )
                AdaptiveTitleText(
                    text = if (isHindi) "सुरक्षा और क्रैश रिपोर्ट" else "Security & Crash Diagnostics",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }

            // 1. Optional App Lock Switch
            val appLockLabel = if (isHindi) "ऐप लॉक (App lock)" else "App lock"
            val appLockHelper = if (isHindi) {
                "फ़िंगरप्रिंट, फेस या फ़ोन स्क्रीन लॉक से ऐप सुरक्षित करें (केवल इस फ़ोन पर, कोई कस्टम पिन सेव नहीं होता)।"
            } else {
                "Protect this app with your fingerprint, face, or phone screen lock (device-local only; no custom PIN is stored)."
            }
            val appLockSemanticsDesc = if (isHindi) {
                "ऐप लॉक स्विच, वर्तमान स्थिति: ${if (appLockState.isEnabled) "चालू" else "बंद"}"
            } else {
                "App lock switch, currently ${if (appLockState.isEnabled) "on" else "off"}"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(rowClipShape)
                    .semantics { contentDescription = appLockSemanticsDesc }
                    .toggleable(
                        value = appLockState.isEnabled,
                        role = Role.Switch,
                        onValueChange = { wantEnable ->
                            if (wantEnable) {
                                appLockController.requestEnableAppLock(
                                    activity = fragmentActivity,
                                    isHindi = isHindi
                                ) { enabled, msgEn, msgHi ->
                                    val msg = if (isHindi) msgHi else msgEn
                                    if (enabled) {
                                        feedbackController?.showSuccess(msg)
                                        CrashReporter.updateContextKeys(lockEnabled = true)
                                    } else {
                                        feedbackController?.showError(msg)
                                    }
                                }
                            } else {
                                appLockController.disableAppLock()
                                CrashReporter.updateContextKeys(lockEnabled = false)
                                val msgEn = "App lock turned off on this device."
                                val msgHi = "इस फ़ोन पर ऐप लॉक बंद कर दिया गया।"
                                feedbackController?.showSuccess(if (isHindi) msgHi else msgEn)
                            }
                        }
                    )
                    .padding(vertical = 4.dp)
                    .testTag("settings_app_lock_switch"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = appLockLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = appLockHelper,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = appLockState.isEnabled,
                    onCheckedChange = null
                )
            }

            if (appLockState.deviceCapability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
                com.example.ui.designsystem.StatusMessageBox(
                    tone = com.example.ui.designsystem.StatusMessageTone.WARNING,
                    icon = Icons.Default.WarningAmber,
                    message = if (isHindi) {
                        "इस फ़ोन में स्क्रीन लॉक सेट नहीं है। ऐप लॉक चालू करने के लिए पहले Android Settings → Security में फ़िंगरप्रिंट, पिन या पैटर्न सेट करें।"
                    } else {
                        "No screen lock is set on this phone. Please set a phone PIN, pattern, or fingerprint in Android Settings → Security first."
                    },
                    cornerRadius = AppTheme.radii.sm,
                    contentPadding = 10.dp,
                    modifier = Modifier.testTag("settings_app_lock_no_screen_lock_banner")
                )
            }

            // Grace delay chips (Immediately / 30 s / 2 min / 5 min)
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_app_lock_grace_section")
            ) {
                Text(
                    text = if (isHindi) {
                        "बैकग्राउंड में जाने के बाद कब लॉक हो (Lock delay):"
                    } else {
                        "Lock after leaving app (Grace delay):"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_app_lock_grace_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLockGraceDelay.entries.forEach { delay ->
                        val selected = appLockState.graceDelay == delay
                        val label = if (isHindi) delay.labelHi else delay.labelEn
                        GlassChip(
                            label = label,
                            selected = selected,
                            leadingIcon = if (selected) Icons.Default.Check else null,
                            onClick = {
                                appLockController.setGraceDelay(delay)
                                val msgEn = "App lock delay set to ${delay.labelEn}."
                                val msgHi = "ऐप लॉक समय '${delay.labelHi}' सेट किया गया।"
                                feedbackController?.showSuccess(if (isHindi) msgHi else msgEn)
                            },
                            modifier = Modifier.testTag("settings_app_lock_grace_${delay.seconds}s")
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))

            // 2. Privacy-Safe Crashlytics Toggle
            val crashTitle = if (isHindi) "क्रैश रिपोर्ट भेजें (Share crash reports)" else "Share crash reports"
            val crashHelper = if (isHindi) {
                "ऐप की त्रुटियाँ सुधारने के लिए गोपनीयता-सुरक्षित क्रैश लॉग भेजें। कोई भी छात्र, अभिभावक, स्टाफ़, स्कूल का नाम, फ़ोन नंबर, ईमेल या राशि कभी नहीं भेजी जाती।"
            } else {
                "Send privacy-safe crash logs to help fix bugs. Never sends student, parent, staff, or school names, phones, emails, admission numbers, or fee/salary amounts."
            }
            val crashSemanticsDesc = if (isHindi) {
                "क्रैश रिपोर्ट भेजें स्विच, वर्तमान स्थिति: ${if (crashReportingEnabled) "चालू" else "बंद"}"
            } else {
                "Share crash reports switch, currently ${if (crashReportingEnabled) "on" else "off"}"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(rowClipShape)
                    .semantics { contentDescription = crashSemanticsDesc }
                    .toggleable(
                        value = crashReportingEnabled,
                        role = Role.Switch,
                        onValueChange = { enabled ->
                            CrashReporter.setCollectionEnabled(enabled, offlinePrefs)
                            val msgEn = if (enabled) {
                                "Privacy-safe crash reporting enabled."
                            } else {
                                "Crash reporting turned off on this device."
                            }
                            val msgHi = if (enabled) {
                                "गोपनीयता-सुरक्षित क्रैश रिपोर्ट चालू की गई।"
                            } else {
                                "इस फ़ोन पर क्रैश रिपोर्ट भेजना बंद कर दिया गया।"
                            }
                            feedbackController?.showSuccess(if (isHindi) msgHi else msgEn)
                        }
                    )
                    .padding(vertical = 4.dp)
                    .testTag("settings_crash_reporting_switch"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BugReport,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = crashTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = crashHelper,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = crashReportingEnabled,
                    onCheckedChange = null
                )
            }

            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))

            // 3. Optional Screenshot & Recents Protection Toggle (Default OFF)
            val screenshotTitle = if (isHindi) {
                "स्क्रीनशॉट और स्क्रीन रिकॉर्डिंग रोकें"
            } else {
                "Block screenshots & screen recording"
            }
            val screenshotHelper = if (isHindi) {
                "वैकल्पिक सुरक्षा (डिफ़ॉल्ट बंद): चालू रखने पर ऐप में स्क्रीनशॉट और रीसेंट ऐप्स प्रीव्यू छिपे रहते हैं।"
            } else {
                "Optional extra privacy (default OFF): prevents screenshots, screen recording, and recent-apps thumbnail preview."
            }
            val screenshotSemanticsDesc = if (isHindi) {
                "स्क्रीनशॉट सुरक्षा स्विच, वर्तमान स्थिति: ${if (effectiveScreenshotProtection) "चालू" else "बंद"}"
            } else {
                "Screenshot protection switch, currently ${if (effectiveScreenshotProtection) "on" else "off"}"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(rowClipShape)
                    .semantics { contentDescription = screenshotSemanticsDesc }
                    .toggleable(
                        value = effectiveScreenshotProtection,
                        role = Role.Switch,
                        onValueChange = { enabled ->
                            offlinePrefs.setScreenshotProtectionEnabled(enabled)
                            val msgEn = if (enabled) {
                                "Screenshot & recents protection turned on."
                            } else {
                                "Screenshot & recents protection turned off."
                            }
                            val msgHi = if (enabled) {
                                "स्क्रीनशॉट और रीसेंट प्रीव्यू सुरक्षा चालू की गई।"
                            } else {
                                "स्क्रीनशॉट और रीसेंट प्रीव्यू सुरक्षा बंद की गई।"
                            }
                            feedbackController?.showSuccess(if (isHindi) msgHi else msgEn)
                        }
                    )
                    .padding(vertical = 4.dp)
                    .testTag("settings_screenshot_protection_switch"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PrivacyTip,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = screenshotTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = screenshotHelper,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = effectiveScreenshotProtection,
                    onCheckedChange = null
                )
            }
        }
    }
}
