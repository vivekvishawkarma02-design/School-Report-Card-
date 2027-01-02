package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiConnectorPrefsStore
import com.example.domain.AiCallingAndSubscriptionEngine
import com.example.domain.AiCallingProvider
import com.example.domain.AiFeeDueQueueItem
import com.example.domain.FeedbackEffectSpec
import com.example.domain.FeedbackEffectsCatalog
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import java.util.Calendar
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiCallingStudioSheet(
    schoolName: String,
    isHindi: Boolean,
    canCall: Boolean = false,
    dueQueue: List<AiFeeDueQueueItem> = emptyList(),
    onTriggerEffect: (FeedbackEffectSpec) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { AiConnectorPrefsStore(context) }
    val todayIso = remember {
        val cal = Calendar.getInstance()
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    var extraSlabs by remember { mutableIntStateOf(prefs.getCallingExtraSlabs()) }
    var provider by remember { mutableStateOf(AiCallingProvider.fromWire(prefs.getCallingProviderWire())) }
    var avgMinutesText by remember { mutableStateOf("1.5") }
    var usedToday by remember { mutableIntStateOf(prefs.getCallsUsedToday(todayIso)) }
    val quote = AiCallingAndSubscriptionEngine.computeSubscriptionQuote(extraSlabs)
    val avgMin = avgMinutesText.toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(1.0, 2.0) ?: 1.5
    val estimate = AiCallingAndSubscriptionEngine.estimateMonthlyCost(
        provider = provider,
        dailyCalls = quote.maxDailyCalls,
        avgMinutesPerCall = avgMin,
        extraSlabs = extraSlabs
    )
    val remaining = AiCallingAndSubscriptionEngine.remainingDailyQuota(usedToday, extraSlabs)

    GlassSheet(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "AI फ़ीस कॉलिंग व सब्सक्रिप्शन टियर", "AI Fee Calling & Subscription Tiers")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = suiteUiStr(isHindi, "सक्रिय सब्सक्रिप्शन स्लैब", "Active AI Calling Plan"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "₹${quote.monthlyPriceInr} / ${suiteUiStr(isHindi, "माह", "month")} · ${quote.minDailyCalls}–${quote.maxDailyCalls} ${suiteUiStr(isHindi, "कॉल/दिन", "calls/day")}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = suiteUiStr(isHindi, "बेस प्लान: ₹2,000/माह (10–20 कॉल/दिन) · प्रत्येक अतिरिक्त स्लैब (+10 कॉल/दिन): +₹1,000/माह", "Base: ₹2,000/mo (10–20 calls/day) · Each extra slab (+10 calls/day): +₹1,000/mo"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = {
                            if (extraSlabs > 0) {
                                extraSlabs--
                                prefs.setCallingExtraSlabs(extraSlabs)
                            }
                        }) { Icon(Icons.Default.Remove, contentDescription = suiteUiStr(isHindi, "स्लैब घटाएँ", "Decrease slab")) }
                        Text(
                            text = suiteUiFmt(isHindi, "अतिरिक्त स्लैब: {0}", "Extra Slabs: {0}", extraSlabs),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(onClick = {
                            if (extraSlabs < 20) {
                                extraSlabs++
                                prefs.setCallingExtraSlabs(extraSlabs)
                                onTriggerEffect(FeedbackEffectsCatalog.find("SUBSCRIPTION", "UPDATED"))
                            }
                        }) { Icon(Icons.Default.Add, contentDescription = suiteUiStr(isHindi, "स्लैब बढ़ाएँ", "Increase slab")) }
                    }
                    LinearProgressIndicator(
                        progress = { (usedToday.toFloat() / quote.maxDailyCalls.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = suiteUiFmt(isHindi, "आज का कोटा: {0} / {1} (शेष: {2})", "Today's quota: {0} / {1} (remaining: {2})", usedToday, quote.maxDailyCalls, remaining),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Text(
                text = suiteUiStr(isHindi, "वॉइस AI प्रदाता व वास्तविक लागत कैलकुलेटर", "Voice AI Provider & Unit Economics"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AiCallingProvider.entries.forEach { p ->
                    GlassChip(
                        label = "${p.label} (~₹${p.approxInrPerMinute}/m)",
                        selected = provider == p,
                        onClick = {
                            provider = p
                            prefs.setCallingProviderWire(p.wireValue)
                        }
                    )
                }
            }
            Text(
                text = suiteUiStr(isHindi, provider.notesHi, provider.notesEn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GlassTextField(
                value = avgMinutesText,
                onValueChange = { avgMinutesText = it.take(4) },
                label = suiteUiStr(isHindi, "औसत कॉल अवधि (मिनट — 1 से 2 मिनट सुझाव)", "Avg Call Duration (minutes — 1–2 min recommended)"),
                singleLine = true
            )
            StatusMessageBox(
                tone = if (estimate.isSustainableUnderPlan) StatusMessageTone.INFO else StatusMessageTone.DANGER,
                title = suiteUiFmt(
                    isHindi,
                    "{0} कॉल/माह · {1} मि./माह · अनुमानित वेंडर: ₹{2}",
                    "{0} calls/mo · {1} min/mo · Est. vendor: ₹{2}",
                    estimate.monthlyCalls,
                    estimate.monthlyMinutes,
                    estimate.estimatedVendorCostInr
                ),
                message = suiteUiStr(isHindi, estimate.warningHi, estimate.warningEn),
                modifier = Modifier.fillMaxWidth()
            )

            if (com.example.BuildConfig.FEE_CALL_BRIDGE && canCall) {
                HorizontalDivider()
                FeeCallPanel(schoolName, isHindi, dueQueue, provider, (avgMin * 60).toInt(), remaining) {
                    prefs.incrementCallsToday(todayIso)
                    usedToday = prefs.getCallsUsedToday(todayIso)
                    onTriggerEffect(FeedbackEffectsCatalog.find("AI_CALLING", "SENT"))
                }
            }
        }
    }
}
