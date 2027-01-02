package com.example.ui

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal data class ConferenceLaunchOptions(
    val displayName: String = "",
    val startMicMuted: Boolean = false,
    val startVideoMuted: Boolean = false,
    val waitingLobbyOn: Boolean = true,
    val audioOnlyLowData: Boolean = false,
    val disableAppPrompt: Boolean = true
)

internal val MEETING_DURATION_CHOICES: List<Int> = listOf(30, 45, 60, 90)

internal fun normalizeMeetingCode(raw: String): String =
    raw.trim()
        .removePrefix("https://meet.jit.si/")
        .removePrefix("http://meet.jit.si/")
        .substringBefore("#")
        .substringBefore("?")
        .removePrefix("StudySuite_")
        .replace(Regex("[^A-Za-z0-9_-]"), "")
        .take(48)

internal fun buildRoomUrlFromCode(rawCode: String): Pair<String, String>? {
    val clean = normalizeMeetingCode(rawCode)
    if (clean.length < 4) return null
    return clean to "https://meet.jit.si/StudySuite_$clean"
}

internal fun buildConferenceLaunchUrl(
    baseUrl: String,
    options: ConferenceLaunchOptions
): String {
    val clean = baseUrl.trim()
    if (clean.isBlank() || clean.contains("#")) return clean
    val parts = buildList {
        if (options.startMicMuted) add("config.startWithAudioMuted=true")
        if (options.startVideoMuted || options.audioOnlyLowData) add("config.startWithVideoMuted=true")
        if (options.audioOnlyLowData) add("config.startAudioOnly=true")
        if (!options.waitingLobbyOn) add("config.prejoinPageEnabled=false")
        if (options.disableAppPrompt) add("config.disableDeepLinking=true")
        val cleanName = options.displayName.trim().take(48)
        if (cleanName.isNotBlank()) {
            val encoded = URLEncoder.encode(cleanName, StandardCharsets.UTF_8.name()).replace("+", "%20")
            add("userInfo.displayName=%22$encoded%22")
        }
    }
    return if (parts.isEmpty()) clean else "$clean#${parts.joinToString("&")}"
}

internal fun buildFormattedMeetingInvite(
    topic: String,
    roomCode: String,
    joinUrl: String,
    hostName: String,
    passcode: String,
    scheduleNote: String,
    durationMinutes: Int,
    isHindi: Boolean
): String = buildString {
    appendLine(topic.trim())
    appendLine(suiteUiFmt(isHindi, "मीटिंग कोड: {0}", "Meeting Code: {0}", roomCode))
    if (passcode.isNotBlank()) {
        appendLine(suiteUiFmt(isHindi, "पासकोड: {0}", "Passcode: {0}", passcode.trim()))
    }
    if (hostName.isNotBlank()) {
        appendLine(suiteUiFmt(isHindi, "होस्ट: {0}", "Host: {0}", hostName.trim()))
    }
    if (scheduleNote.isNotBlank()) {
        appendLine(suiteUiFmt(isHindi, "समय: {0} ({1} मिनट)", "Schedule: {0} ({1} min)", scheduleNote.trim(), durationMinutes))
    } else if (durationMinutes > 0) {
        appendLine(suiteUiFmt(isHindi, "अवधि: {0} मिनट", "Duration: {0} min", durationMinutes))
    }
    append(joinUrl.trim())
}

internal fun launchMeetingCalendarEvent(
    context: Context,
    title: String,
    description: String,
    durationMinutes: Int
): Boolean = runCatching {
    val startMs = System.currentTimeMillis() + 5 * 60_000L
    val endMs = startMs + durationMinutes.coerceIn(15, 240) * 60_000L
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, title.take(100))
        putExtra(CalendarContract.Events.DESCRIPTION, description.take(600))
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
    }
    context.startActivity(intent)
    true
}.getOrDefault(false)

@Composable
internal fun JoinMeetingByCodeCard(
    isHindi: Boolean,
    onJoinCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var codeInput by remember { mutableStateOf("") }
    val valid = remember(codeInput) { normalizeMeetingCode(codeInput).length >= 4 }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = modifier.fillMaxWidth().testTag("join_meeting_by_code_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = suiteUiStr(isHindi, "कोड से मीटिंग या लाइव क्लास में जुड़ें", "Join Session by Code"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
            GlassTextField(
                value = codeInput,
                onValueChange = { codeInput = it.take(72) },
                label = suiteUiStr(isHindi, "रूम कोड दर्ज करें", "Enter room code"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("join_meeting_code_field")
            )
            GlassButton(
                text = suiteUiStr(isHindi, "सत्र में जुड़ें", "Join Session"),
                leadingIcon = Icons.Default.Login,
                variant = GlassButtonVariant.Secondary,
                enabled = valid,
                onClick = { onJoinCode(codeInput) },
                modifier = Modifier.fillMaxWidth().testTag("join_meeting_code_btn")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeetingInviteActionChips(
    isHindi: Boolean,
    onCopyInvite: () -> Unit,
    onShareInvite: () -> Unit,
    onAddToCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GlassChip(
            label = suiteUiStr(isHindi, "पूरा आमंत्रण कॉपी", "Copy Invite"),
            selected = false,
            leadingIcon = Icons.Default.ContentCopy,
            onClick = onCopyInvite
        )
        GlassChip(
            label = suiteUiStr(isHindi, "शेयर", "Share"),
            selected = false,
            leadingIcon = Icons.Default.Share,
            onClick = onShareInvite
        )
        GlassChip(
            label = suiteUiStr(isHindi, "कैलेंडर में जोड़ें", "Add to Calendar"),
            selected = false,
            leadingIcon = Icons.Default.CalendarMonth,
            onClick = onAddToCalendar
        )
    }
}
