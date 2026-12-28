package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AiConnectorPrefsStore
import com.example.data.AiErpConnectorClient
import com.example.domain.AiCallingAndSubscriptionEngine
import com.example.domain.AiCallingProvider
import com.example.domain.AiFeeDueQueueItem
import com.example.domain.FeedbackEffectSpec
import com.example.domain.FeedbackEffectsCatalog
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassTextField
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiCallingStudioSheet(
    schoolName: String,
    isHindi: Boolean,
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
    var apiKeyDraft by remember { mutableStateOf(prefs.getCallingApiKey()) }
    var dltConsentChecked by remember { mutableStateOf(false) }
    var usedToday by remember { mutableIntStateOf(prefs.getCallsUsedToday(todayIso)) }
    var sampleStudent by remember { mutableStateOf("Rohan Verma") }
    var sampleDueInr by remember { mutableStateOf("1500") }
    var dueDateText by remember { mutableStateOf("05 Jan") }
    var notice by remember { mutableStateOf("") }

    val quote = AiCallingAndSubscriptionEngine.computeSubscriptionQuote(extraSlabs)
    val avgMin = avgMinutesText.toDoubleOrNull()?.coerceIn(0.5, 15.0) ?: 1.5
    val estimate = AiCallingAndSubscriptionEngine.estimateMonthlyCost(
        provider = provider,
        dailyCalls = quote.maxDailyCalls,
        avgMinutesPerCall = avgMin,
        extraSlabs = extraSlabs
    )
    val remaining = AiCallingAndSubscriptionEngine.remainingDailyQuota(usedToday, extraSlabs)
    val scriptPreview = AiCallingAndSubscriptionEngine.buildFeeReminderScript(
        schoolName = schoolName.ifBlank { "My School" },
        studentName = sampleStudent.ifBlank { "Student" },
        dueAmountInr = sampleDueInr.toIntOrNull() ?: 0,
        dueDateLabel = dueDateText.ifBlank { "due date" },
        isHindi = isHindi
    )

    GlassSheet(
        onDismissRequest = onDismiss,
        title = if (isHindi) "AI फ़ीस कॉलिंग व सब्सक्रिप्शन टियर" else "AI Fee Calling & Subscription Tiers"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isHindi) "सक्रिय सब्सक्रिप्शन स्लैब" else "Active AI Calling Plan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "₹${quote.monthlyPriceInr} / ${if (isHindi) "माह" else "month"} · ${quote.minDailyCalls}–${quote.maxDailyCalls} ${if (isHindi) "कॉल/दिन" else "calls/day"}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) {
                            "बेस प्लान: ₹2,000/माह (10–20 कॉल/दिन) · प्रत्येक अतिरिक्त स्लैब (+10 कॉल/दिन): +₹1,000/माह"
                        } else {
                            "Base: ₹2,000/mo (10–20 calls/day) · Each extra slab (+10 calls/day): +₹1,000/mo"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = {
                            if (extraSlabs > 0) {
                                extraSlabs--
                                prefs.setCallingExtraSlabs(extraSlabs)
                            }
                        }) { Icon(Icons.Default.Remove, contentDescription = "Decrease slab") }
                        Text(
                            text = if (isHindi) "अतिरिक्त स्लैब: $extraSlabs" else "Extra Slabs: $extraSlabs",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(onClick = {
                            if (extraSlabs < 20) {
                                extraSlabs++
                                prefs.setCallingExtraSlabs(extraSlabs)
                                onTriggerEffect(FeedbackEffectsCatalog.find("SUBSCRIPTION", "UPDATED"))
                            }
                        }) { Icon(Icons.Default.Add, contentDescription = "Increase slab") }
                    }
                    LinearProgressIndicator(
                        progress = { (usedToday.toFloat() / quote.maxDailyCalls.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (isHindi) "आज का कोटा: $usedToday / ${quote.maxDailyCalls} (शेष: $remaining)" else "Today's quota: $usedToday / ${quote.maxDailyCalls} (remaining: $remaining)",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Text(
                text = if (isHindi) "वॉइस AI प्रदाता व वास्तविक लागत कैलकुलेटर" else "Voice AI Provider & Unit Economics",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AiCallingProvider.entries.forEach { p ->
                    FilterChip(
                        selected = provider == p,
                        onClick = {
                            provider = p
                            prefs.setCallingProviderWire(p.wireValue)
                        },
                        label = { Text("${p.label} (~₹${p.approxInrPerMinute}/m)") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Text(
                text = if (isHindi) provider.notesHi else provider.notesEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GlassTextField(
                value = avgMinutesText,
                onValueChange = { avgMinutesText = it.take(4) },
                label = if (isHindi) "औसत कॉल अवधि (मिनट — 1 से 2 मिनट सुझाव)" else "Avg Call Duration (minutes — 1–2 min recommended)",
                singleLine = true
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (estimate.isSustainableUnderPlan) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${estimate.monthlyCalls} calls/mo · ${estimate.monthlyMinutes} min/mo · Est. vendor: ₹${estimate.estimatedVendorCostInr}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) estimate.warningHi else estimate.warningEn,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            HorizontalDivider()

            GlassTextField(
                value = apiKeyDraft,
                onValueChange = { apiKeyDraft = it },
                label = "BYOP Voice API Key (${AiErpConnectorClient.maskKey(prefs.getCallingApiKey())})",
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(checked = dltConsentChecked, onCheckedChange = { dltConsentChecked = it })
                Text(
                    text = if (isHindi) {
                        "मैं पुष्टि करता हूँ कि अभिभावक सहमति व TRAI DLT नियम पूरे हैं।"
                    } else {
                        "I confirm parent opt-in consent & TRAI DLT compliance before dialing."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (dueQueue.isNotEmpty()) {
                Text(
                    text = if (isHindi) "असली बकाया फ़ीस छात्र (${dueQueue.size})" else "Real Fee-Due Queue (${dueQueue.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dueQueue.take(8).forEach { item ->
                        FilterChip(
                            selected = sampleStudent == item.studentName && sampleDueInr == item.balanceDueInr.toString(),
                            onClick = {
                                sampleStudent = item.studentName
                                sampleDueInr = item.balanceDueInr.toString()
                                dueDateText = item.receiptDateIso
                            },
                            label = { Text("${item.studentName} · ₹${item.balanceDueInr}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassTextField(value = sampleStudent, onValueChange = { sampleStudent = it }, label = if (isHindi) "छात्र नाम" else "Student", modifier = Modifier.weight(1f))
                GlassTextField(value = sampleDueInr, onValueChange = { sampleDueInr = it.filter(Char::isDigit).take(6) }, label = "₹ Due", modifier = Modifier.weight(0.6f))
            }
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Text(text = scriptPreview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
            }
            if (notice.isNotBlank()) {
                Text(text = notice, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassButton(
                    text = if (isHindi) "प्रदाता सहेजें" else "Save Provider",
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        prefs.setCallingApiKey(apiKeyDraft)
                        prefs.setCallingProviderWire(provider.wireValue)
                        prefs.setCallingExtraSlabs(extraSlabs)
                        notice = "Provider & slab saved locally."
                        onTriggerEffect(FeedbackEffectsCatalog.find("AI_CALLING", "SAVED"))
                    }
                )
                GlassButton(
                    text = if (isHindi) "टेस्ट कॉल क्यू करें" else "Queue Reminder Call",
                    leadingIcon = Icons.Default.Call,
                    enabled = dltConsentChecked && remaining > 0,
                    onClick = {
                        prefs.incrementCallsToday(todayIso)
                        usedToday = prefs.getCallsUsedToday(todayIso)
                        notice = if (prefs.getCallingApiKey().isBlank()) {
                            if (isHindi) "सिमुलेशन दर्ज (असली कॉल के लिए BYOP API key जोड़ें)।" else "Dry-run queued (add BYOP key for live carrier calls)."
                        } else {
                            if (isHindi) "रिमाइंडर कॉल कोटा में दर्ज हुई।" else "Reminder call logged against today's quota."
                        }
                        onTriggerEffect(FeedbackEffectsCatalog.find("AI_CALLING", "SENT"))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
