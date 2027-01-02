package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.MessengerCatalogRules
import com.example.domain.MessengerConversation
import com.example.domain.MessengerConversationKind
import com.example.domain.SuiteCallMode
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteVideoRoomRecord
import com.example.domain.VideoCallRoomPlanner
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import java.util.UUID
import kotlinx.coroutines.launch


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessengerConversationThreadView(
    conversation: MessengerConversation,
    messages: List<SuiteCommunityPost>,
    allConversations: List<MessengerConversation>,
    pinnedIds: Set<String>,
    syncedPostIds: Set<String>,
    reactionsByPostId: Map<String, Map<String, Int>>,
    canPost: Boolean,
    canModerate: Boolean,
    isHindi: Boolean,
    actorName: String,
    onBack: () -> Unit,
    onStartCall: (SuiteCallMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onLikePost: (SuiteCommunityPost) -> Unit,
    onToggleReaction: (SuiteCommunityPost, String) -> Unit,
    onForwardMessage: (SuiteCommunityPost, MessengerConversation) -> Unit,
    onTogglePin: (SuiteCommunityPost) -> Unit,
    onDeletePost: (SuiteCommunityPost) -> Unit,
    onDeleteConversation: (() -> Unit)?,
    onRetrySync: ((SuiteCommunityPost) -> Unit)? = null,
    onOpenAiHelper: (() -> Unit)? = null,
    pollVotesByPostId: Map<String, Int> = emptyMap(),
    onVotePoll: (SuiteCommunityPost, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val colors = AppTheme.colors
    var draft by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var selectedHashtag by remember { mutableStateOf("") }
    var replyQuote by remember { mutableStateOf<String?>(null) }
    var forwardTargetPost by remember { mutableStateOf<SuiteCommunityPost?>(null) }
    var reactingPostId by remember { mutableStateOf<String?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var threadSearchOpen by remember { mutableStateOf(false) }
    var threadSearchQuery by remember { mutableStateOf("") }
    var windowHours by remember { mutableIntStateOf(0) } // 0=All, 24=24h, 168=7d

    val forwardDestinations = remember(allConversations, conversation.id) {
        allConversations.filterNot { it.id == conversation.id }
    }

    val pinnedMsgs = remember(messages, pinnedIds) { messages.filter { it.id in pinnedIds } }
    val filteredMsgs = remember(messages, selectedHashtag, threadSearchQuery, windowHours) {
        val now = System.currentTimeMillis()
        val inWindow = filterMessagesByWindow(messages.map { it.createdAtMs }, windowHours, now).toSet()
        val q = threadSearchQuery.trim()
        messages.filterIndexed { idx, msg ->
            idx in inWindow &&
                (selectedHashtag.isBlank() || msg.message.contains(selectedHashtag, ignoreCase = true)) &&
                (q.isBlank() || msg.message.contains(q, ignoreCase = true) || msg.authorName.contains(q, ignoreCase = true))
        }
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize().testTag("messenger_thread_view")) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            GlassTopBar(
                title = conversation.title,
                subtitle = conversation.description.ifBlank { suiteUiStr(isHindi, conversation.kind.labelHi, conversation.kind.labelEn) },
                onNavigationClick = onBack,
                navigationContentDescription = suiteUiStr(isHindi, "वापस", "Back"),
                actions = {
                    IconButton(onClick = { threadSearchOpen = !threadSearchOpen; if (!threadSearchOpen) threadSearchQuery = "" }) {
                        Icon(
                            if (threadSearchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = suiteUiStr(isHindi, "चैट में खोजें…", "Search in chat…")
                        )
                    }
                    if (onOpenAiHelper != null) {
                        IconButton(onClick = onOpenAiHelper) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = suiteUiStr(isHindi, "AI से पूछें", "Ask AI"))
                        }
                    }
                    IconButton(onClick = { onStartCall(SuiteCallMode.AUDIO_CALL) }) {
                        Icon(Icons.Default.Call, contentDescription = suiteUiStr(isHindi, "ऑडियो कॉल", "Audio Call"))
                    }
                    IconButton(onClick = { onStartCall(SuiteCallMode.VIDEO_CALL) }) {
                        Icon(Icons.Default.VideoCall, contentDescription = suiteUiStr(isHindi, "वीडियो कॉल / लाइव क्लास", "Video Call / Live Class"))
                    }
                    if (onDeleteConversation != null) {
                        IconButton(onClick = onDeleteConversation) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = suiteUiStr(isHindi, "ग्रुप हटाएँ", "Delete conversation"))
                        }
                    }
                }
            )

            if (pinnedMsgs.isNotEmpty()) {
                Surface(
                    color = colors.primaryAccent.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(AppTheme.radii.sm)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Text(
                            text = pinnedMsgs.first().message,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GlassChip(label = suiteUiStr(isHindi, "सभी", "All"), selected = windowHours == 0, onClick = { windowHours = 0 })
                GlassChip(label = suiteUiStr(isHindi, "24 घंटे", "24h"), selected = windowHours == 24, onClick = { windowHours = 24 })
                GlassChip(label = suiteUiStr(isHindi, "7 दिन", "7d"), selected = windowHours == 168, onClick = { windowHours = 168 })
                VideoCallRoomPlanner.socialHashtags.take(3).forEach { hash ->
                    GlassChip(
                        label = hash,
                        selected = selectedHashtag == hash,
                        onClick = { selectedHashtag = if (selectedHashtag == hash) "" else hash }
                    )
                }
            }
            if (threadSearchOpen) {
                GlassTextField(
                    value = threadSearchQuery,
                    onValueChange = { threadSearchQuery = it.take(40) },
                    label = suiteUiStr(isHindi, "चैट में खोजें…", "Search in chat…"),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(filteredMsgs, key = { it.id }) { post ->
                    val isMine = post.authorName.equals(actorName, ignoreCase = true)
                    val isPinned = post.id in pinnedIds
                    val parsed = remember(post.message) { parseQuotedMessage(post.message) }
                    val msgReactions = reactionsByPostId[post.id].orEmpty()
                    val showReactPicker = reactingPostId == post.id
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            color = if (isMine) colors.primaryAccent.copy(alpha = 0.22f) else colors.solidSurface,
                            shape = RoundedCornerShape(
                                topStart = 14.dp,
                                topEnd = 14.dp,
                                bottomStart = if (isMine) 14.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 14.dp
                            ),
                            modifier = Modifier.widthIn(max = 304.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "${post.authorName} · ${post.authorRole}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                                if (parsed.forwarded) {
                                    StatusChip(
                                        label = suiteUiStr(isHindi, "फ़ॉरवर्ड किया गया", "Forwarded"),
                                        tone = StatusTone.INFO
                                    )
                                }
                                parsed.quoteHeader?.let { q ->
                                    MessengerQuotedBanner(quoteHeader = q)
                                }
                                val poll = remember(parsed.body) { parseChatPollMessage(parsed.body) }
                                if (poll != null) {
                                    ChatPollCard(
                                        poll = poll,
                                        selectedOptionIdx = pollVotesByPostId[post.id],
                                        isHindi = isHindi,
                                        onVote = { idx -> onVotePoll(post, idx) }
                                    )
                                } else {
                                    Text(text = parsed.body, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                }
                                MessengerReactionBar(
                                    reactions = msgReactions,
                                    onToggleReaction = { emoji -> onToggleReaction(post, emoji) }
                                )
                                if (showReactPicker) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        MESSAGE_REACTION_CHOICES.forEach { emoji ->
                                            GlassChip(
                                                label = emoji,
                                                selected = false,
                                                onClick = {
                                                    onToggleReaction(post, emoji)
                                                    reactingPostId = null
                                                }
                                            )
                                        }
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = formatShortTime(post.createdAtMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                    if (isMine) {
                                        val reactionTotal = msgReactions.values.sum()
                                        val receipt = resolveMessageReceipt(
                                            isSyncedToCloud = post.id in syncedPostIds,
                                            likesCount = post.likesCount,
                                            reactionCount = reactionTotal
                                        )
                                        MessageReceiptTicks(
                                            receipt = receipt,
                                            isHindi = isHindi
                                        )
                                        if (receipt.state == MessageReceiptState.PENDING_LOCAL && onRetrySync != null) {
                                            GlassChip(
                                                label = suiteUiStr(isHindi, "पुनः सिंक करें", "Retry sync"),
                                                selected = false,
                                                leadingIcon = Icons.Default.Sync,
                                                onClick = { onRetrySync(post) }
                                            )
                                        }
                                    }
                                    GlassChip(
                                        label = "${post.likesCount}",
                                        selected = false,
                                        leadingIcon = Icons.Default.ThumbUp,
                                        onClick = { onLikePost(post) }
                                    )
                                    GlassChip(
                                        label = "😊+",
                                        selected = showReactPicker,
                                        onClick = { reactingPostId = if (showReactPicker) null else post.id }
                                    )
                                    GlassChip(
                                        label = suiteUiStr(isHindi, "जवाब", "Reply"),
                                        selected = false,
                                        onClick = { replyQuote = "@${post.authorName}: ${parsed.body.take(40)}" }
                                    )
                                    GlassChip(
                                        label = suiteUiStr(isHindi, "फ़ॉरवर्ड", "Forward"),
                                        selected = false,
                                        leadingIcon = Icons.Default.Share,
                                        onClick = { forwardTargetPost = post }
                                    )
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Message", parsed.body))
                                            feedback.showSuccess(suiteUiStr(isHindi, "संदेश कॉपी हुआ।", "Message copied."))
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = suiteUiStr(isHindi, "संदेश कॉपी करें", "Copy message"),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (canModerate) {
                                        IconButton(onClick = { onTogglePin(post) }) {
                                            Icon(
                                                Icons.Default.Star,
                                                contentDescription = suiteUiStr(isHindi, "पिन करें", "Pin message"),
                                                tint = if (isPinned) colors.primaryAccent else colors.textSecondary
                                            )
                                        }
                                        IconButton(onClick = { onDeletePost(post) }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = suiteUiStr(isHindi, "हटाएँ", "Delete")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (canPost) {
                Surface(
                    color = colors.solidSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (replyQuote != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = suiteUiFmt(isHindi, "जवाब: {0}", "Replying to: {0}", replyQuote.orEmpty()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { replyQuote = null }) {
                                    Icon(Icons.Default.Close, contentDescription = suiteUiStr(isHindi, "रद्द", "Cancel reply"))
                                }
                            }
                        }
                        if (showEmojiBar) {
                            MessengerEmojiPackPicker(
                                isHindi = isHindi,
                                onPickEmoji = { emoji -> draft = (draft + emoji).take(700) }
                            )
                        }
                        if (conversation.channel == SuiteCommunityChannel.PARENT_DESK || conversation.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH) {
                            val quickReplies = if (conversation.channel == SuiteCommunityChannel.PARENT_DESK) {
                                listOf(
                                    suiteUiStr(isHindi, "[नोट] प्राप्त हुआ", "[Noted] Received"),
                                    suiteUiStr(isHindi, "[स्वीकृत] पूर्ण", "[Approved] Done"),
                                    suiteUiStr(isHindi, "[शुल्क डेस्क] खाता देखा गया", "[Fee Desk] Ledger checked")
                                )
                            } else {
                                listOf(
                                    suiteUiStr(isHindi, "[नोट] प्राप्त हुआ", "[Noted] Received"),
                                    suiteUiStr(isHindi, "[अभिभावकों को सूचित] भेजा गया", "[Parents Notified] Sent"),
                                    suiteUiStr(isHindi, "[बैकअप वैन] भेजी गई", "[Backup Dispatched] Van sent")
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                quickReplies.forEach { r ->
                                    GlassChip(label = r, selected = false, onClick = { draft = r })
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                label = "😊",
                                selected = showEmojiBar,
                                onClick = { showEmojiBar = !showEmojiBar }
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "पोल", "Poll"),
                                selected = false,
                                leadingIcon = Icons.Default.Poll,
                                onClick = { showPollDialog = true }
                            )
                            GlassTextField(
                                value = draft,
                                onValueChange = { draft = it.take(700) },
                                label = suiteUiStr(isHindi, "संदेश लिखें…", "Type a message…"),
                                singleLine = false,
                                maxLines = 3,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (draft.isNotBlank()) {
                                        val prefix = replyQuote?.let { "[$it]\n" }.orEmpty()
                                        val tagSuffix = selectedHashtag.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                                        onSendMessage(prefix + draft.trim() + tagSuffix)
                                        draft = ""
                                        replyQuote = null
                                        showEmojiBar = false
                                    }
                                },
                                modifier = Modifier.testTag("messenger_send_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = suiteUiStr(isHindi, "भेजें", "Send"),
                                    tint = colors.primaryAccent
                                )
                            }
                        }
                    }
                }
            } else {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    message = suiteUiStr(isHindi, "इस प्रसारण चैनल में केवल एडमिन/ओनर संदेश भेज सकते हैं।", "Only admins or the school owner can post in this broadcast channel."),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }

    forwardTargetPost?.let { post ->
        ForwardMessageDialog(
            isHindi = isHindi,
            destinations = forwardDestinations,
            messagePreview = parseQuotedMessage(post.message).body,
            onDismiss = { forwardTargetPost = null },
            onSelect = { target ->
                onForwardMessage(post, target)
                forwardTargetPost = null
            }
        )
    }

    if (showPollDialog) {
        CreateChatPollDialog(
            isHindi = isHindi,
            onDismiss = { showPollDialog = false },
            onCreate = { pollMsg ->
                onSendMessage(pollMsg)
                showPollDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreateConversationDialog(
    isHindi: Boolean,
    canCreateAdminOnly: Boolean,
    onDismiss: () -> Unit,
    onCreate: (MessengerConversationKind, String, String, Boolean) -> Unit
) {
    var kind by remember { mutableStateOf(MessengerConversationKind.GROUP) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var adminOnly by remember { mutableStateOf(false) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "नया ग्रुप या चैनल बनाएँ", "Create Group or Channel"),
        confirmLabel = suiteUiStr(isHindi, "बनाएँ", "Create"),
        confirmEnabled = MessengerCatalogRules.isValidTitle(title),
        onConfirm = { onCreate(kind, title, desc, kind == MessengerConversationKind.CHANNEL && adminOnly) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip(
                    label = suiteUiStr(isHindi, "ग्रुप (चर्चा)", "Group Chat"),
                    selected = kind == MessengerConversationKind.GROUP,
                    leadingIcon = Icons.Default.Groups,
                    onClick = { kind = MessengerConversationKind.GROUP }
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "चैनल (प्रसारण/लाइव क्लास)", "Broadcast Channel"),
                    selected = kind == MessengerConversationKind.CHANNEL,
                    leadingIcon = Icons.Default.Forum,
                    onClick = { kind = MessengerConversationKind.CHANNEL }
                )
            }
            GlassTextField(
                value = title,
                onValueChange = { title = it.take(48) },
                label = suiteUiStr(isHindi, "ग्रुप या चैनल का नाम", "Group or Channel Name"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = desc,
                onValueChange = { desc = it.take(160) },
                label = suiteUiStr(isHindi, "विवरण / विषय", "Description / Topic"),
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            if (kind == MessengerConversationKind.CHANNEL && canCreateAdminOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = suiteUiStr(isHindi, "केवल एडमिन पोस्ट कर पाएँ", "Only admins can post"),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = adminOnly, onCheckedChange = { adminOnly = it })
                }
            }
        }
    }
}

internal fun formatShortTime(tsMs: Long): String {
    if (tsMs <= 0L) return ""
    return runCatching {
        android.text.format.DateFormat.format("HH:mm", tsMs).toString()
    }.getOrDefault("")
}
