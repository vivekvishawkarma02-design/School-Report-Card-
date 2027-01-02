package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.MessengerConversation
import com.example.domain.MessengerConversationKind
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.theme.AppTheme

internal data class MessengerEmojiPack(
    val id: String,
    val labelHi: String,
    val labelEn: String,
    val emojis: List<String>
)

internal val MESSENGER_EMOJI_PACKS: List<MessengerEmojiPack> = listOf(
    MessengerEmojiPack(
        id = "smileys",
        labelHi = "भाव",
        labelEn = "Smileys",
        emojis = listOf("😊", "😂", "😍", "👍", "❤️", "🙏", "👏", "🎉", "🤝", "🤗", "😅", "🤔")
    ),
    MessengerEmojiPack(
        id = "school",
        labelHi = "स्कूल",
        labelEn = "School",
        emojis = listOf("📚", "📝", "✏️", "🎓", "🧮", "🔬", "🏆", "⭐", "📅", "⏰", "🏫", "💡")
    ),
    MessengerEmojiPack(
        id = "actions",
        labelHi = "कार्रवाई",
        labelEn = "Actions",
        emojis = listOf("✅", "❓", "⚠️", "📌", "📢", "🔔", "💬", "📞", "🎥", "📎", "🔍", "🚀")
    ),
    MessengerEmojiPack(
        id = "campus",
        labelHi = "कैंपस",
        labelEn = "Campus",
        emojis = listOf("🚌", "🎒", "📋", "💳", "🧾", "🩺", "⚽", "🎵", "🎨", "🌱", "☀️", "🛡️")
    )
)

internal val MESSAGE_REACTION_CHOICES: List<String> = listOf("👍", "❤️", "👏", "🙏", "😂", "✅")

internal const val FORWARDED_PREFIX: String = "↪ "

internal data class ParsedQuotedMessage(
    val quoteHeader: String?,
    val forwarded: Boolean,
    val body: String
)

/**
 * Parses native forwarded and quoted-reply markers stored in plain message strings
 * so bubbles can render rich previews without altering the cloud schema.
 */
internal fun parseQuotedMessage(raw: String): ParsedQuotedMessage {
    var working = raw
    var forwarded = false
    if (working.startsWith(FORWARDED_PREFIX)) {
        forwarded = true
        working = working.removePrefix(FORWARDED_PREFIX)
    } else if (working.startsWith("[Forwarded]\n")) {
        forwarded = true
        working = working.removePrefix("[Forwarded]\n")
    }
    var quoteHeader: String? = null
    if (working.startsWith("[@")) {
        val closeIdx = working.indexOf("]\n")
        if (closeIdx in 3..120) {
            quoteHeader = working.substring(1, closeIdx).trim()
            working = working.substring(closeIdx + 2)
        }
    }
    return ParsedQuotedMessage(
        quoteHeader = quoteHeader,
        forwarded = forwarded,
        body = working.ifBlank { raw }
    )
}

internal enum class MessageReceiptState {
    PENDING_LOCAL,
    DELIVERED_CLOUD,
    ACKNOWLEDGED
}

internal data class MessageReceiptInfo(
    val state: MessageReceiptState,
    val seenCount: Int
)

/**
 * Resolves honest single-tick / double-tick / acknowledged delivery state
 * from verified cloud-sync presence and member reactions/likes.
 */
internal fun resolveMessageReceipt(
    isSyncedToCloud: Boolean,
    likesCount: Int,
    reactionCount: Int
): MessageReceiptInfo {
    val engagement = (likesCount.coerceAtLeast(0) + reactionCount.coerceAtLeast(0))
    return when {
        engagement > 0 -> MessageReceiptInfo(MessageReceiptState.ACKNOWLEDGED, engagement)
        isSyncedToCloud -> MessageReceiptInfo(MessageReceiptState.DELIVERED_CLOUD, 0)
        else -> MessageReceiptInfo(MessageReceiptState.PENDING_LOCAL, 0)
    }
}

@Composable
internal fun MessageReceiptTicks(
    receipt: MessageReceiptInfo,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val tint = if (receipt.state == MessageReceiptState.ACKNOWLEDGED) {
        colors.primaryAccent
    } else {
        colors.textSecondary
    }
    val icon = if (receipt.state == MessageReceiptState.PENDING_LOCAL) {
        Icons.Default.Check
    } else {
        Icons.Default.DoneAll
    }
    val description = when (receipt.state) {
        MessageReceiptState.PENDING_LOCAL -> suiteUiStr(isHindi, "स्थानीय रूप से सहेजा", "Saved locally")
        MessageReceiptState.DELIVERED_CLOUD -> suiteUiStr(isHindi, "पहुँच गया", "Delivered")
        MessageReceiptState.ACKNOWLEDGED -> com.example.domain.i18n.suiteUiFmt(isHindi, "{0} लोगों ने देखा", "Seen by {0}", receipt.seenCount)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        if (receipt.seenCount > 0) {
            Text(
                text = receipt.seenCount.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
    }
}

internal fun formatForwardedMessageBody(raw: String): String {
    val cleaned = raw.trim()
    return if (cleaned.startsWith(FORWARDED_PREFIX)) cleaned else "$FORWARDED_PREFIX$cleaned"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessengerEmojiPackPicker(
    isHindi: Boolean,
    onPickEmoji: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var selectedPackIndex by remember { mutableIntStateOf(0) }
    val activePack = MESSENGER_EMOJI_PACKS.getOrElse(selectedPackIndex) { MESSENGER_EMOJI_PACKS.first() }

    Surface(
        color = colors.solidSubtleSurface,
        shape = RoundedCornerShape(AppTheme.radii.md),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MESSENGER_EMOJI_PACKS.forEachIndexed { idx, pack ->
                    GlassChip(
                        label = suiteUiStr(isHindi, pack.labelHi, pack.labelEn),
                        selected = idx == selectedPackIndex,
                        onClick = { selectedPackIndex = idx }
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                activePack.emojis.forEach { glyph ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(AppTheme.radii.sm))
                            .background(colors.solidSurface)
                            .clickable { onPickEmoji(glyph) }
                    ) {
                        Text(text = glyph, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MessengerQuotedBanner(
    quoteHeader: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppTheme.radii.sm))
            .background(colors.primaryAccent.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .heightIn(min = 20.dp)
                .clip(RoundedCornerShape(AppTheme.radii.xs))
                .background(colors.primaryAccent)
        )
        Text(
            text = quoteHeader,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessengerReactionBar(
    reactions: Map<String, Int>,
    onToggleReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (reactions.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        reactions.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .forEach { (emoji, count) ->
                GlassChip(
                    label = if (count > 1) "$emoji $count" else emoji,
                    selected = true,
                    onClick = { onToggleReaction(emoji) }
                )
            }
    }
}

@Composable
internal fun ForwardMessageDialog(
    isHindi: Boolean,
    destinations: List<MessengerConversation>,
    messagePreview: String,
    onDismiss: () -> Unit,
    onSelect: (MessengerConversation) -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "संदेश फ़ॉरवर्ड करें", "Forward Message"),
        confirmLabel = suiteUiStr(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MessengerQuotedBanner(quoteHeader = messagePreview.take(120))
            if (destinations.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "फ़ॉरवर्ड के लिए कोई अन्य ग्रुप या चैनल उपलब्ध नहीं है।", "No other groups or channels available to forward."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Text(
                    text = suiteUiStr(isHindi, "लक्ष्य ग्रुप या चैनल चुनें", "Select destination group or channel"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    destinations.take(15).forEach { target ->
                        Surface(
                            color = colors.solidSurface,
                            shape = RoundedCornerShape(AppTheme.radii.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(target) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (target.kind == MessengerConversationKind.CHANNEL) Icons.Default.Forum else Icons.Default.Groups,
                                    contentDescription = null,
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = suiteUiStr(isHindi, target.kind.labelHi, target.kind.labelEn),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
