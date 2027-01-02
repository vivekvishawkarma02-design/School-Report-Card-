package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme

internal const val CHAT_POLL_PREFIX: String = "[POLL] "
internal const val DAY_MS: Long = 24L * 60L * 60L * 1000L
internal const val WEEK_MS: Long = 7L * DAY_MS

internal data class ChatPoll(
    val question: String,
    val options: List<String>
)

internal fun formatChatPollMessage(question: String, rawOptions: List<String>): String? {
    val cleanQ = question.replace("\n", " ").trim().take(180)
    val cleanOpts = rawOptions
        .map { it.replace("\n", " ").trim().take(80) }
        .filter { it.isNotBlank() }
        .distinct()
        .take(4)
    if (cleanQ.length < 3 || cleanOpts.size < 2) return null
    return buildString {
        append(CHAT_POLL_PREFIX)
        append(cleanQ)
        cleanOpts.forEach { opt ->
            append("\n• ")
            append(opt)
        }
    }.take(680)
}

internal fun parseChatPollMessage(rawBody: String): ChatPoll? {
    val trimmed = rawBody.trim()
    if (!trimmed.startsWith(CHAT_POLL_PREFIX)) return null
    val lines = trimmed.removePrefix(CHAT_POLL_PREFIX).lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.size < 3) return null
    val question = lines.first().take(180)
    val options = lines.drop(1).map { line ->
        line.removePrefix("•").removePrefix("-").trim().take(80)
    }.filter { it.isNotBlank() }.take(4)
    if (question.isBlank() || options.size < 2) return null
    return ChatPoll(question = question, options = options)
}

internal fun filterMessagesByWindow(
    createdAtMsList: List<Long>,
    windowHours: Int,
    nowMs: Long
): List<Int> {
    if (windowHours <= 0) return createdAtMsList.indices.toList()
    val cutoff = nowMs - windowHours * 3_600_000L
    return createdAtMsList.indices.filter { idx -> createdAtMsList[idx] >= cutoff }
}

@Composable
internal fun ChatPollCard(
    poll: ChatPoll,
    selectedOptionIdx: Int?,
    isHindi: Boolean,
    onVote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().testTag("messenger_poll_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Poll,
                contentDescription = null,
                tint = colors.primaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = suiteUiStr(isHindi, "पोल", "Poll"),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
        }
        Text(
            text = poll.question,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        poll.options.forEachIndexed { idx, opt ->
            val picked = selectedOptionIdx == idx
            val fill = if (selectedOptionIdx != null) {
                if (picked) 1f else 0f
            } else {
                0f
            }
            Surface(
                color = if (picked) colors.primaryAccent.copy(alpha = 0.16f) else colors.solidSurface,
                shape = RoundedCornerShape(AppTheme.radii.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onVote(idx) }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = opt,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (picked) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = suiteUiStr(isHindi, "आपका वोट", "Your vote"),
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (selectedOptionIdx != null) {
                        LinearProgressIndicator(
                            progress = { fill },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.primaryAccent
                        )
                    }
                }
            }
        }
        Text(
            text = if (selectedOptionIdx != null) {
                suiteUiFmt(isHindi, "आपका वोट दर्ज · {0}", "Your vote saved · {0}", poll.options.getOrElse(selectedOptionIdx) { "" })
            } else {
                suiteUiStr(isHindi, "वोट देने के लिए विकल्प चुनें", "Tap an option to vote (saved on device)")
            },
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
internal fun CreateChatPollDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var question by remember { mutableStateOf("") }
    var opt1 by remember { mutableStateOf("") }
    var opt2 by remember { mutableStateOf("") }
    var opt3 by remember { mutableStateOf("") }
    var opt4 by remember { mutableStateOf("") }
    val built = remember(question, opt1, opt2, opt3, opt4) {
        formatChatPollMessage(question, listOf(opt1, opt2, opt3, opt4))
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "चैट पोल बनाएँ", "Create Chat Poll"),
        confirmLabel = suiteUiStr(isHindi, "पोस्ट करें", "Post"),
        confirmEnabled = built != null,
        onConfirm = { built?.let(onCreate) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = question,
                onValueChange = { question = it.take(180) },
                label = suiteUiStr(isHindi, "पोल प्रश्न लिखें…", "Poll question…"),
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = opt1,
                onValueChange = { opt1 = it.take(80) },
                label = suiteUiStr(isHindi, "विकल्प 1 *", "Option 1 *"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = opt2,
                onValueChange = { opt2 = it.take(80) },
                label = suiteUiStr(isHindi, "विकल्प 2 *", "Option 2 *"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = opt3,
                onValueChange = { opt3 = it.take(80) },
                label = suiteUiStr(isHindi, "विकल्प 3 (वैकल्पिक)", "Option 3 (optional)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = opt4,
                onValueChange = { opt4 = it.take(80) },
                label = suiteUiStr(isHindi, "विकल्प 4 (वैकल्पिक)", "Option 4 (optional)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
