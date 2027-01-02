package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ByopFeeCallAdapter
import com.example.domain.AiCallingProvider
import com.example.domain.AiFeeDueQueueItem
import com.example.domain.FeeCallBridge
import com.example.domain.FeeCallConsent
import com.example.domain.FeeCallResult
import com.example.domain.FeeReminder
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTextField
import com.example.voice.voiceCode
import kotlinx.coroutines.launch

@Composable
private fun CallCheck(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = change)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeeCallPanel(
    school: String,
    isHindi: Boolean,
    queue: List<AiFeeDueQueueItem>,
    provider: AiCallingProvider,
    seconds: Int,
    remaining: Int,
    onAccepted: () -> Unit
) {
    val code = voiceCode(isHindi)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var student by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var hindi by remember { mutableStateOf(isHindi || code == "hi") }
    var cloud by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember(student, amount, date, phone, provider, hindi) { mutableStateOf("") }

    if (queue.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            queue.take(8).forEach { item ->
                GlassChip(
                    label = item.studentName + " · " + item.classLabel + " · ₹" + item.balanceDueInr,
                    selected = student == item.studentName && phone == item.guardianMobile,
                    enabled = !busy,
                    onClick = {
                        student = item.studentName
                        amount = item.balanceDueInr.toString()
                        phone = item.guardianMobile
                        date = "" // A receipt date is not a payment deadline.
                        notice = ""
                    }
                )
            }
        }
    }
    GlassTextField(student, { student = it.take(80); phone = ""; amount = ""; date = ""; notice = "" }, suiteUiStr(isHindi, "छात्र नाम", "Student"))
    GlassTextField(amount, { amount = it.filter(Char::isDigit).take(8) }, CallWords.due(code) + " · ₹")
    com.example.ui.design.AppDatePickerField(
        isoDateValue = date, onIsoDateSelected = { date = it },
        label = CallWords.date(code), isHindi = isHindi, required = true,
        modifier = Modifier.fillMaxWidth(), fieldTestTag = "fee_call_due_date"
    )
    GlassTextField(phone, { phone = it.take(24) }, CallWords.phone(code))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassChip(label = "हिंदी", selected = hindi, onClick = { hindi = true })
        GlassChip(label = "English", selected = !hindi, onClick = { hindi = false })
    }
    val draft = remember(school, student, amount, date, phone, hindi) {
        FeeReminder(school.trim(), student.trim(), amount.toIntOrNull() ?: 0, date, phone, hindi)
    }
    var guardian by remember(draft, provider) { mutableStateOf(false) }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(CallWords.script(code), style = MaterialTheme.typography.titleSmall)
            Text(if (draft.complete) draft.manualScript() else CallWords.review(code))
        }
    }
    CallCheck(CallWords.guardian(code), guardian) { guardian = it }
    val target = FeeCallBridge.dialTarget(draft, guardian)
    GlassButton(
        text = CallWords.sim(code), leadingIcon = Icons.Default.Call,
        modifier = Modifier.fillMaxWidth().testTag("fee_sim_dial"),
        enabled = target != null && !busy,
        onClick = {
            if (target != null) {
                val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", target, null))
                notice = if (runCatching { context.startActivity(intent) }.isSuccess) "" else CallWords.noDialer(code)
            }
        }
    )
    val supported = provider in listOf(AiCallingProvider.SARVAM_AI, AiCallingProvider.BOLNA, AiCallingProvider.EXOTEL_BYO)
    if (supported) {
        CallCheck("BYOP · " + provider.label, cloud) { if (!busy) cloud = it }
    }
    if (cloud && supported) {
        var token by remember(provider) { mutableStateOf("") }
        var agent by remember(provider) { mutableStateOf("") }
        var caller by remember(provider) { mutableStateOf("") }
        var account by remember(provider) { mutableStateOf("") }
        var workspace by remember(provider) { mutableStateOf("") }
        var connection by remember(provider) { mutableStateOf("") }
        var version by remember(provider) { mutableStateOf("") }
        val exotel = provider == AiCallingProvider.EXOTEL_BYO
        GlassTextField(token, { token = it.trim() }, if (exotel) "API Key:Token" else "API Key",
            visualTransformation = PasswordVisualTransformation())
        GlassTextField(agent, { agent = it.trim() }, if (exotel) "Flow ID" else "Agent / App ID")
        GlassTextField(caller, { caller = it.trim() }, if (exotel) "ExoPhone" else "Caller ID (+91…)")
        if (exotel || provider == AiCallingProvider.SARVAM_AI) {
            GlassTextField(account, { account = it.trim() }, if (exotel) "Account SID" else "Org ID")
        }
        if (provider == AiCallingProvider.SARVAM_AI) {
            GlassTextField(workspace, { workspace = it.trim() }, "Workspace ID")
            GlassTextField(connection, { connection = it.trim() }, "Connection ID")
            GlassTextField(version, { version = it.filter(Char::isDigit).take(6) }, "App version")
        }
        val adapter = ByopFeeCallAdapter(provider, token, agent, caller, account, workspace, connection, version.toIntOrNull() ?: 0)
        var dlt by remember(draft, provider, guardian) { mutableStateOf(false) }
        var live by remember(draft, provider, token, agent, caller, account, workspace, connection, version, seconds, dlt) {
            mutableStateOf(false)
        }
        if (draft.complete) Text(draft.cloudScript(), style = MaterialTheme.typography.bodySmall)
        CallCheck(CallWords.dlt(code), dlt) { dlt = it }
        if (adapter.configured && target != null && dlt) {
            CallCheck(CallWords.live(code) + " · " + provider.label + " · " + seconds + " s", live) { live = it }
        }
        val sendLive = live && adapter.configured && target != null && dlt
        GlassButton(
            text = if (busy) "…" else if (sendLive) CallWords.send(code) else CallWords.preview(code),
            variant = GlassButtonVariant.Secondary,
            enabled = !busy && guardian && dlt && draft.complete && (!sendLive || remaining > 0),
            modifier = Modifier.fillMaxWidth().testTag("fee_byop_submit"),
            onClick = {
                if (!busy) {
                    busy = true
                    notice = ""
                    val consent = FeeCallConsent(guardian, dlt, sendLive)
                    live = false
                    scope.launch {
                        try {
                            notice = when (FeeCallBridge.submit(draft, consent, remaining, seconds, adapter)) {
                                FeeCallResult.ACCEPTED -> {
                                    onAccepted()
                                    CallWords.accepted(code)
                                }
                                FeeCallResult.PREVIEW -> CallWords.noCall(code)
                                else -> CallWords.unknown(code)
                            }
                        } finally { busy = false }
                    }
                }
            }
        )
    }
    if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.bodyMedium)
}
