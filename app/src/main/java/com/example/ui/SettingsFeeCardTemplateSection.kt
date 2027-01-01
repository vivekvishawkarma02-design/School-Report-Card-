package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.FeeCardTemplate
import com.example.domain.FeeSlipAccentPreset
import com.example.domain.FeeSlipDesignSettings
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.LocalFeedbackController
import com.example.domain.i18n.suiteUiStr

/**
 * Per-school visual Fee Slip & Digital Fee Card multi-template customizer
 * stored locally in [OfflinePrefsStore].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsFeeCardTemplateCard(
    orgId: String,
    schoolDocId: String,
    canEdit: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val feedback = LocalFeedbackController.current
    var draft by remember(orgId, schoolDocId) {
        mutableStateOf(offlinePrefs.loadFeeSlipDesignSettings(orgId, schoolDocId))
    }
    var showCustomize by remember { mutableStateOf(false) }

    fun saveSettings(updated: FeeSlipDesignSettings, toast: Boolean = false) {
        draft = updated
        offlinePrefs.saveFeeSlipDesignSettings(orgId, schoolDocId, updated)
        if (toast) {
            feedback.showSuccess(
                suiteUiStr(isHindi, "शुल्क कार्ड टेम्पलेट सहेजा गया।", "Fee Card template & slip layout saved.")
            )
        }
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_fee_card_template_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = suiteUiStr(isHindi, "शुल्क कार्ड व स्लिप टेम्पलेट (4 डिज़ाइन)", "Fee Card & Demand Slip Templates (4 Styles)"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = suiteUiStr(isHindi, draft.template.descHi, draft.template.descEn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeeCardTemplate.entries.forEach { tpl ->
                    val selected = draft.template == tpl
                    GlassChip(
                        label = suiteUiStr(isHindi, tpl.labelHi, tpl.labelEn),
                        selected = selected,
                        enabled = canEdit,
                        leadingIcon = if (selected) Icons.Default.Check else null,
                        onClick = { saveSettings(draft.copy(template = tpl), toast = true) },
                        modifier = Modifier.testTag("fee_tpl_chip_${tpl.wireValue}")
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeeSlipAccentPreset.entries.forEach { accent ->
                    val selected = draft.accentPreset == accent
                    val accentLabel = when (accent) {
                        FeeSlipAccentPreset.ROYAL_BLUE -> suiteUiStr(isHindi, "रॉयल नीला", accent.labelEn)
                        FeeSlipAccentPreset.EMERALD_TEAL -> suiteUiStr(isHindi, "पन्ना हरा", accent.labelEn)
                        FeeSlipAccentPreset.MAROON_CLASSIC -> suiteUiStr(isHindi, "क्लासिक मरून", accent.labelEn)
                        FeeSlipAccentPreset.SLATE_DARK -> suiteUiStr(isHindi, "स्लेट चारकोल", accent.labelEn)
                    }
                    GlassChip(
                        label = accentLabel,
                        selected = selected,
                        enabled = canEdit,
                        leadingIcon = if (selected) Icons.Default.Check else null,
                        onClick = { saveSettings(draft.copy(accentPreset = accent), toast = false) }
                    )
                }
            }

            GlassButton(
                text = if (showCustomize) {
                    suiteUiStr(isHindi, "कस्टमाइज़ विकल्प छिपाएँ", "Hide Slip Field Options")
                } else {
                    suiteUiStr(isHindi, "शुल्क स्लिप फ़ील्ड कस्टमाइज़ करें", "Customize Fee Slip Fields & Note")
                },
                onClick = { showCustomize = !showCustomize },
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_fee_slip_customizer_btn")
            )

            AnimatedVisibility(visible = showCustomize) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = suiteUiStr(isHindi, "UPI QR कोड स्लिप पर दिखाएँ", "Show Scannable UPI QR on Slip"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = draft.showUpiQrOnSlip,
                            enabled = canEdit,
                            onCheckedChange = { saveSettings(draft.copy(showUpiQrOnSlip = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = suiteUiStr(isHindi, "विलंब शुल्क अलग से दिखाएँ", "Show Late Fine Breakdown"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = draft.showLateFineBreakdown,
                            enabled = canEdit,
                            onCheckedChange = { saveSettings(draft.copy(showLateFineBreakdown = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = suiteUiStr(isHindi, "सत्यापन कोड प्रिंट करें", "Print Receipt Verify Code"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = draft.showVerifyCode,
                            enabled = canEdit,
                            onCheckedChange = { saveSettings(draft.copy(showVerifyCode = it)) }
                        )
                    }
                    GlassTextField(
                        value = draft.customHeaderTitle,
                        onValueChange = { if (canEdit) saveSettings(draft.copy(customHeaderTitle = it.take(60))) },
                        label = suiteUiStr(isHindi, "कस्टम स्लिप शीर्षक (वैकल्पिक)", "Custom Slip Header Title (Optional)"),
                        singleLine = true
                    )
                    GlassTextField(
                        value = draft.customFooterNote,
                        onValueChange = { if (canEdit) saveSettings(draft.copy(customFooterNote = it.take(120))) },
                        label = suiteUiStr(isHindi, "कस्टम फ़ुटर संदेश", "Custom Footer Instruction Note"),
                        singleLine = true
                    )
                }
            }
        }
    }
}
