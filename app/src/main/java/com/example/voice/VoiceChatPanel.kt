package com.example.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassTextField

@Composable
internal fun VoiceDrawerButton(hi: Boolean, open: () -> Unit) {
    if (BuildConfig.OFFLINE_ASSISTANT) {
        IconButton(onClick = open, modifier = Modifier.testTag("open_voice_chat")) {
            Icon(Icons.Default.Mic, contentDescription = VoiceText.drawer(voiceCode(hi)))
        }
    }
}

@Composable
internal fun VoiceChatPanel(
    hi: Boolean,
    draft: String,
    onDraft: (String) -> Unit,
    response: String,
    send: () -> Unit,
    modes: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        modes()
        VoiceInput(hi) { onDraft(appendDictation(draft, it).take(400)) }
        GlassTextField(
            value = draft,
            onValueChange = { onDraft(it.take(400)) },
            label = VoiceText.drawer(voiceCode(hi)),
            modifier = Modifier.fillMaxWidth(),
            singleLine = false
        )
        TextButton(onClick = send, enabled = draft.isNotBlank(), modifier = Modifier.testTag("voice_send")) {
            Text(suiteUiStr(hi, "भेजें", "Send"))
        }
        if (response.isNotBlank()) Text(response, style = MaterialTheme.typography.bodyMedium)
        VoicePackControls(hi)
        HomeworkPreviewCard(hi)
    }
}
