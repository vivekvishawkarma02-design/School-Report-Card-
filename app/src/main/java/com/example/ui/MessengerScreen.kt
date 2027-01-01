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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

private val QUICK_EMOJIS = listOf("👍", "❤️", "👏", "🙏", "😂", "✅", "📚", "❓")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessengerScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    onOpenUserProfile: () -> Unit,
    onOpenInboxDesk: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedbackController.current
    val colors = AppTheme.colors
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val userId = uiState.currentMember?.uid?.ifBlank { "local" } ?: "local"
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }

    val savedProfile = remember(userId, orgId) { offlinePrefs.loadUserProfile(userId, orgId) }
    val actorName = remember(savedProfile, uiState.currentMember, uiState.accessProfile) {
        savedProfile.displayName.ifBlank {
            uiState.currentMember?.name?.ifBlank { null }
                ?: uiState.accessProfile?.role?.name
                ?: "OWNER"
        }
    }
    val actorPhotoBitmap = remember(savedProfile.photoBase64, uiState.currentMember?.teacherPhotoBase64) {
        val raw = savedProfile.photoBase64.ifBlank { uiState.currentMember?.teacherPhotoBase64.orEmpty() }
        if (raw.isNotBlank()) ImageUtils.decodeBase64ToBitmap(raw, maxDimPx = 128) else null
    }

    var policy by remember(orgId) { mutableStateOf(offlinePrefs.loadOwnerSuiteControlPolicy(orgId)) }
    var posts by remember(orgId) { mutableStateOf(offlinePrefs.loadCommunityPosts(orgId)) }
    var videoRooms by remember(orgId) { mutableStateOf(offlinePrefs.loadVideoRooms(orgId)) }
    var customConvs by remember(orgId) { mutableStateOf(offlinePrefs.loadCustomConversations(orgId)) }
    var pinnedIds by remember(orgId) { mutableStateOf(offlinePrefs.loadPinnedPostIds(orgId)) }

    var isSyncing by remember { mutableStateOf(false) }
    var cloudSynced by remember { mutableStateOf(false) }
    var syncNonce by remember { mutableIntStateOf(0) }
    var syncError by remember { mutableStateOf<String?>(null) }

    var mainTab by remember { mutableIntStateOf(0) } // 0=Chats, 1=Calls & Live, 2=Directory
    var chatFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Groups, 2=Channels
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeConv by remember { mutableStateOf<MessengerConversation?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    // Pre-join call controls (Zoom-style meeting preferences)
    var callMode by remember { mutableStateOf(SuiteCallMode.LIVE_CLASS) }
    var callTopic by remember { mutableStateOf("") }
    var callTargetRole by remember { mutableStateOf("ALL") }
    var startMicMuted by remember { mutableStateOf(false) }
    var startVideoMuted by remember { mutableStateOf(false) }
    var waitingLobbyOn by remember { mutableStateOf(true) }

    LaunchedEffect(orgId, userId) {
        offlinePrefs.saveMessengerLastSeenMs(userId, orgId, System.currentTimeMillis())
    }

    LaunchedEffect(orgId, uiState.isOnline, syncNonce) {
        if (orgId.isNotBlank() && uiState.isOnline) {
            isSyncing = true
            syncError = null
            var okAny = false
            var firstErr: String? = null
            liveSyncRepo.fetchSuitePolicy(orgId).onSuccess { remote ->
                policy = remote
                offlinePrefs.saveOwnerSuiteControlPolicy(orgId, remote)
                okAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            liveSyncRepo.fetchCommunityPosts(orgId, policy.allowCrossSchoolNetwork).onSuccess { remote ->
                posts = remote
                offlinePrefs.saveCommunityPosts(orgId, remote)
                okAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            liveSyncRepo.fetchVideoRooms(orgId).onSuccess { remote ->
                videoRooms = remote
                offlinePrefs.saveVideoRooms(orgId, remote)
                okAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            cloudSynced = okAny
            if (!okAny && firstErr != null) syncError = firstErr
            isSyncing = false
        }
    }

    val builtInConversations = remember(isHindi, policy.allowCrossSchoolNetwork, uiState.schoolClasses, uiState.activeSchool.id) {
        buildList {
            add(
                MessengerConversation(
                    id = "builtin_campus",
                    kind = MessengerConversationKind.CHANNEL,
                    title = suiteUiStr(isHindi, "कैंपस घोषणाएँ व स्टाफ़", "Campus Announcements & Staff"),
                    description = suiteUiStr(isHindi, "स्कूल सूचनाएँ, बैठक व मुख्य प्रसारण", "Official campus broadcasts and staff updates"),
                    channel = SuiteCommunityChannel.CAMPUS_ANNOUNCEMENTS,
                    groupTag = "General",
                    adminOnlyPost = false
                )
            )
            add(
                MessengerConversation(
                    id = "builtin_batches",
                    kind = MessengerConversationKind.GROUP,
                    title = suiteUiStr(isHindi, "कक्षा व बैच चर्चा", "Class & Batch Groups"),
                    description = suiteUiStr(isHindi, "सभी कक्षाओं व शिक्षकों का मुख्य ग्रुप", "General class and teacher group room"),
                    channel = SuiteCommunityChannel.BATCH_OR_CLASS_GROUP,
                    groupTag = "General"
                )
            )
            uiState.schoolClasses
                .filter { it.schoolId == uiState.activeSchool.id }
                .take(8)
                .forEach { cls ->
                    add(
                        MessengerConversation(
                            id = "builtin_cls_${cls.id}",
                            kind = MessengerConversationKind.GROUP,
                            title = suiteUiFmt(isHindi, "कक्षा {0} ग्रुप", "Class {0} Group", cls.name),
                            description = suiteUiStr(isHindi, "होमवर्क, लाइव क्लास लिंक और चर्चा", "Homework, live class invites & discussions"),
                            channel = SuiteCommunityChannel.BATCH_OR_CLASS_GROUP,
                            groupTag = cls.name
                        )
                    )
                }
            add(
                MessengerConversation(
                    id = "builtin_parents",
                    kind = MessengerConversationKind.DESK,
                    title = suiteUiStr(isHindi, "अभिभावक डेस्क", "Parent Desk"),
                    description = suiteUiStr(isHindi, "अभिभावकों के प्रश्न व फ़ीडबैक संवाद", "Direct parent queries and office replies"),
                    channel = SuiteCommunityChannel.PARENT_DESK,
                    groupTag = "DM:AllParents"
                )
            )
            add(
                MessengerConversation(
                    id = "builtin_transport",
                    kind = MessengerConversationKind.DESK,
                    title = suiteUiStr(isHindi, "ट्रांसपोर्ट डिस्पैच", "Transport Dispatch"),
                    description = suiteUiStr(isHindi, "ड्राइवर अपडेट और रूट अलर्ट", "Live driver updates and route coordination"),
                    channel = SuiteCommunityChannel.TRANSPORT_DISPATCH,
                    groupTag = "DM:Drivers"
                )
            )
            if (policy.allowCrossSchoolNetwork) {
                add(
                    MessengerConversation(
                        id = "builtin_network",
                        kind = MessengerConversationKind.CHANNEL,
                        title = suiteUiStr(isHindi, "अंतर-विद्यालय फ़ोरम", "Inter-School Forum"),
                        description = suiteUiStr(isHindi, "अन्य विद्यालयों के शिक्षकों से अनुभव साझा करें", "Connect with educators across campuses"),
                        channel = SuiteCommunityChannel.CROSS_SCHOOL_NETWORK,
                        groupTag = "General"
                    )
                )
            }
        }
    }

    val allConversations = remember(customConvs, builtInConversations) {
        customConvs + builtInConversations
    }

    fun postsFor(conv: MessengerConversation): List<SuiteCommunityPost> =
        posts.filter { p ->
            when {
                conv.isCustom -> p.groupTag.equals(conv.groupTag, ignoreCase = true)
                conv.id == "builtin_campus" -> p.channel == SuiteCommunityChannel.CAMPUS_ANNOUNCEMENTS
                conv.id == "builtin_batches" -> p.channel == SuiteCommunityChannel.BATCH_OR_CLASS_GROUP && !p.groupTag.startsWith("GRP:") && !p.groupTag.startsWith("CHN:")
                conv.id.startsWith("builtin_cls_") -> p.channel == SuiteCommunityChannel.BATCH_OR_CLASS_GROUP && p.groupTag.equals(conv.groupTag, ignoreCase = true)
                conv.id == "builtin_parents" -> p.channel == SuiteCommunityChannel.PARENT_DESK
                conv.id == "builtin_transport" -> p.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH
                conv.id == "builtin_network" -> p.channel == SuiteCommunityChannel.CROSS_SCHOOL_NETWORK
                else -> p.channel == conv.channel && p.groupTag.equals(conv.groupTag, ignoreCase = true)
            }
        }.sortedByDescending { it.createdAtMs }

    fun launchZoomLikeRoom(mode: SuiteCallMode, topicRaw: String, targetRole: String) {
        val (typedTopic, roomCode, baseUrl) = VideoCallRoomPlanner.buildTypedRoom(
            orgCode = uiState.activeOrg?.code ?: "CAMPUS",
            mode = mode,
            rawTopic = topicRaw.ifBlank { mode.labelEn }
        )
        val configFlags = buildList {
            if (mode == SuiteCallMode.AUDIO_CALL || startVideoMuted) add("config.startWithVideoMuted=true")
            if (startMicMuted) add("config.startWithAudioMuted=true")
            if (!waitingLobbyOn) add("config.prejoinPageEnabled=false")
        }
        val launchUrl = if (configFlags.isNotEmpty() && !baseUrl.contains("#")) {
            "$baseUrl#${configFlags.joinToString("&")}"
        } else {
            VideoCallRoomPlanner.resolveLaunchUri(baseUrl, typedTopic)
        }
        val localRoom = SuiteVideoRoomRecord(
            id = roomCode,
            topic = typedTopic,
            roomCode = roomCode,
            joinUrl = baseUrl,
            targetRole = targetRole,
            createdByName = actorName,
            active = true,
            createdAtMs = System.currentTimeMillis()
        )
        val updatedRooms = (listOf(localRoom) + videoRooms).distinctBy { it.roomCode }.take(15)
        videoRooms = updatedRooms
        offlinePrefs.saveVideoRooms(orgId, updatedRooms)
        scope.launch {
            liveSyncRepo.createAndPublishVideoRoom(
                orgId = orgId,
                orgCode = uiState.activeOrg?.code ?: "CAMPUS",
                topic = typedTopic,
                targetRole = targetRole,
                actorName = actorName
            ).onSuccess {
                cloudSynced = true
                feedback.showSuccess(suiteUiFmt(isHindi, "{0} रूम लाइव सिंक हुआ।", "{0} room synced live!", suiteUiStr(isHindi, mode.labelHi, mode.labelEn)))
            }
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(launchUrl)))
        }.onFailure {
            feedback.showError(suiteUiStr(isHindi, "कॉल खोलने के लिए ब्राउज़र नहीं मिला — लिंक कॉपी करें।", "No browser found to open call — copy invite link."))
        }
    }

    val currentThread = activeConv
    if (currentThread != null) {
        MessengerConversationThreadView(
            conversation = currentThread,
            messages = postsFor(currentThread),
            pinnedIds = pinnedIds,
            canPost = uiState.isOwner || uiState.isAdmin || (!currentThread.adminOnlyPost && policy.allowTeachersCommunityPost),
            canModerate = uiState.isOwner || uiState.isAdmin,
            isHindi = isHindi,
            actorName = actorName,
            onBack = { activeConv = null },
            onStartCall = { mode ->
                launchZoomLikeRoom(
                    mode = mode,
                    topicRaw = "${currentThread.title} ${mode.labelEn}",
                    targetRole = when (currentThread.channel) {
                        SuiteCommunityChannel.PARENT_DESK -> "PARENT"
                        SuiteCommunityChannel.TRANSPORT_DISPATCH -> "TRANSPORT"
                        else -> "ALL"
                    }
                )
            },
            onSendMessage = { body ->
                val added = SuiteCommunityPost(
                    id = UUID.randomUUID().toString().take(8),
                    channel = currentThread.channel,
                    groupTag = currentThread.groupTag,
                    authorName = actorName,
                    authorRole = if (uiState.isOwner) "Owner" else if (uiState.isAdmin) "Admin" else "Staff",
                    message = body.trim().take(780),
                    isCrossSchool = currentThread.channel == SuiteCommunityChannel.CROSS_SCHOOL_NETWORK,
                    createdAtMs = System.currentTimeMillis()
                )
                val updated = listOf(added) + posts
                posts = updated
                offlinePrefs.saveCommunityPosts(orgId, updated)
                scope.launch {
                    liveSyncRepo.publishCommunityPost(orgId, schoolName, added).onSuccess { cloudSynced = true }
                }
            },
            onLikePost = { post ->
                val updated = posts.map { if (it.id == post.id) it.copy(likesCount = it.likesCount + 1) else it }
                posts = updated
                offlinePrefs.saveCommunityPosts(orgId, updated)
                scope.launch { liveSyncRepo.likeCommunityPost(orgId, post.id, post.isCrossSchool) }
            },
            onTogglePin = { post ->
                val next = if (post.id in pinnedIds) pinnedIds - post.id else pinnedIds + post.id
                pinnedIds = next
                offlinePrefs.savePinnedPostIds(orgId, next)
            },
            onDeletePost = { post ->
                val updated = posts.filterNot { it.id == post.id }
                posts = updated
                offlinePrefs.saveCommunityPosts(orgId, updated)
                scope.launch { liveSyncRepo.deleteCommunityPost(orgId, post.id, post.isCrossSchool) }
            },
            onDeleteConversation = if (currentThread.isCustom && (uiState.isOwner || uiState.isAdmin)) {
                {
                    val updated = customConvs.filterNot { it.id == currentThread.id }
                    customConvs = updated
                    offlinePrefs.saveCustomConversations(orgId, updated)
                    activeConv = null
                    feedback.showSuccess(suiteUiStr(isHindi, "ग्रुप/चैनल हटा दिया गया।", "Group or channel removed."))
                }
            } else null,
            modifier = modifier
        )
        return
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize().testTag("messenger_screen")) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                GlassTopBar(
                    title = suiteUiStr(isHindi, "कैंपस मैसेंजर", "Campus Messenger"),
                    subtitle = when {
                        !uiState.isOnline -> suiteUiStr(isHindi, "ऑफ़लाइन मोड", "Offline cache")
                        isSyncing -> suiteUiStr(isHindi, "सिंक हो रहा है…", "Syncing…")
                        cloudSynced -> suiteUiFmt(isHindi, "{0} सक्रिय रूम", "{0} live rooms", videoRooms.count { it.active })
                        else -> suiteUiStr(isHindi, "ग्रुप · चैनल · कॉल", "Groups · Channels · Calls")
                    },
                    onNavigationClick = onBack,
                    navigationContentDescription = suiteUiStr(isHindi, "वापस", "Back"),
                    actions = {
                        IconButton(
                            onClick = { searchOpen = !searchOpen },
                            modifier = Modifier.testTag("messenger_search_btn")
                        ) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = suiteUiStr(isHindi, "खोजें", "Search")
                            )
                        }
                        IconButton(
                            onClick = { if (uiState.isOnline && !isSyncing) syncNonce += 1 },
                            enabled = uiState.isOnline && !isSyncing,
                            modifier = Modifier.testTag("messenger_sync_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = suiteUiStr(isHindi, "रिफ़्रेश करें", "Refresh")
                            )
                        }
                        IconButton(
                            onClick = onOpenUserProfile,
                            modifier = Modifier.testTag("messenger_profile_avatar_btn")
                        ) {
                            if (actorPhotoBitmap != null) {
                                Image(
                                    bitmap = actorPhotoBitmap.asImageBitmap(),
                                    contentDescription = suiteUiStr(isHindi, "मेरी प्रोफ़ाइल", "My profile"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(30.dp).clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(colors.primaryAccent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = MessengerCatalogRules.monogramFor(actorName),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                if (mainTab == 0) {
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        containerColor = colors.primaryAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("messenger_create_group_channel_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = suiteUiStr(isHindi, "नया ग्रुप या चैनल", "New Group or Channel")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isSyncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (!uiState.isOnline || syncError != null) {
                    StatusMessageBox(
                        tone = StatusMessageTone.WARNING,
                        message = if (!uiState.isOnline) {
                            suiteUiStr(isHindi, "इंटरनेट बंद है — स्थानीय संदेश दिख रहे हैं।", "Offline — showing cached conversations.")
                        } else {
                            suiteUiFmt(isHindi, "सिंक सूचना: {0}", "Sync notice: {0}", syncError.orEmpty())
                        }
                    )
                }

                if (searchOpen) {
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it.take(40) },
                        label = suiteUiStr(isHindi, "ग्रुप, चैनल या संदेश खोजें", "Search chats, channels or messages"),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        label = suiteUiStr(isHindi, "चैट व चैनल", "Chats & Channels"),
                        selected = mainTab == 0,
                        leadingIcon = Icons.Default.Forum,
                        onClick = { mainTab = 0 },
                        modifier = Modifier.testTag("messenger_tab_chats")
                    )
                    GlassChip(
                        label = suiteUiFmt(isHindi, "कॉल व लाइव क्लास ({0})", "Calls & Live ({0})", videoRooms.count { it.active }),
                        selected = mainTab == 1,
                        leadingIcon = Icons.Default.VideoCall,
                        onClick = { mainTab = 1 },
                        modifier = Modifier.testTag("messenger_tab_calls")
                    )
                    GlassChip(
                        label = suiteUiStr(isHindi, "प्रोफ़ाइल व संपर्क", "Profile & Info"),
                        selected = mainTab == 2,
                        leadingIcon = Icons.Default.Person,
                        onClick = { mainTab = 2 },
                        modifier = Modifier.testTag("messenger_tab_profile")
                    )
                }

                when (mainTab) {
                    0 -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                label = suiteUiStr(isHindi, "सभी", "All"),
                                selected = chatFilter == 0,
                                onClick = { chatFilter = 0 }
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "ग्रुप", "Groups"),
                                selected = chatFilter == 1,
                                onClick = { chatFilter = 1 }
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "चैनल", "Channels"),
                                selected = chatFilter == 2,
                                onClick = { chatFilter = 2 }
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "+ नया ग्रुप/चैनल", "+ New Group/Channel"),
                                selected = false,
                                leadingIcon = Icons.Default.Add,
                                onClick = { showCreateDialog = true }
                            )
                        }

                        val q = searchQuery.trim()
                        val filteredConvs = allConversations.filter { conv ->
                            val matchesKind = when (chatFilter) {
                                1 -> conv.kind == MessengerConversationKind.GROUP
                                2 -> conv.kind == MessengerConversationKind.CHANNEL
                                else -> true
                            }
                            val convMsgs = postsFor(conv)
                            val matchesQuery = q.isBlank() ||
                                conv.title.contains(q, ignoreCase = true) ||
                                conv.description.contains(q, ignoreCase = true) ||
                                convMsgs.any { it.message.contains(q, ignoreCase = true) }
                            matchesKind && matchesQuery
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = rememberScrollBottomPadding() + 64.dp)
                        ) {
                            items(filteredConvs, key = { it.id }) { conv ->
                                val convMsgs = postsFor(conv)
                                val latest = convMsgs.firstOrNull()
                                GlassCard(
                                    intensity = GlassIntensity.Subtle,
                                    onClick = { activeConv = conv },
                                    modifier = Modifier.fillMaxWidth().testTag("messenger_conv_${conv.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (conv.kind == MessengerConversationKind.CHANNEL) {
                                                        colors.primaryAccent.copy(alpha = 0.22f)
                                                    } else {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = MessengerCatalogRules.monogramFor(conv.title),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (conv.kind == MessengerConversationKind.CHANNEL) colors.primaryAccent else MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = conv.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                )
                                                Text(
                                                    text = latest?.let { formatShortTime(it.createdAtMs) }
                                                        ?: suiteUiStr(isHindi, conv.kind.labelHi, conv.kind.labelEn),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textSecondary
                                                )
                                            }
                                            Text(
                                                text = latest?.let { "${it.authorName}: ${it.message}" } ?: conv.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                StatusChip(
                                                    label = suiteUiStr(isHindi, conv.kind.labelHi, conv.kind.labelEn),
                                                    tone = if (conv.kind == MessengerConversationKind.CHANNEL) StatusTone.INFO else StatusTone.NEUTRAL
                                                )
                                                if (conv.adminOnlyPost) {
                                                    StatusChip(
                                                        label = suiteUiStr(isHindi, "केवल प्रसारण", "Broadcast"),
                                                        tone = StatusTone.WARNING
                                                    )
                                                }
                                                if (convMsgs.isNotEmpty()) {
                                                    Text(
                                                        text = suiteUiFmt(isHindi, "{0} संदेश", "{0} msgs", convMsgs.size),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.primaryAccent
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = rememberScrollBottomPadding())
                        ) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = suiteUiStr(isHindi, "लाइव क्लास व ऑडियो/वीडियो कॉल रूम", "Start Live Class or Call Room"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            SuiteCallMode.entries.forEach { mode ->
                                                GlassChip(
                                                    label = suiteUiStr(isHindi, mode.labelHi, mode.labelEn),
                                                    selected = callMode == mode,
                                                    onClick = { callMode = mode }
                                                )
                                            }
                                        }
                                        GlassTextField(
                                            value = callTopic,
                                            onValueChange = { callTopic = it.take(48) },
                                            label = suiteUiStr(isHindi, "विषय (जैसे: कक्षा 10 गणित लाइव क्लास)", "Topic (e.g. Class 10 Maths Live)"),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf("ALL", "PARENT", "TEACHER", "TRANSPORT").forEach { role ->
                                                GlassChip(
                                                    label = when (role) {
                                                        "ALL" -> suiteUiStr(isHindi, "सभी", "All")
                                                        "PARENT" -> suiteUiStr(isHindi, "अभिभावक", "Parents")
                                                        "TEACHER" -> suiteUiStr(isHindi, "शिक्षक", "Teachers")
                                                        else -> suiteUiStr(isHindi, "परिवहन", "Transport")
                                                    },
                                                    selected = callTargetRole == role,
                                                    onClick = { callTargetRole = role }
                                                )
                                            }
                                        }
                                        HorizontalDivider()
                                        Text(
                                            text = suiteUiStr(isHindi, "प्री-जॉइन मीटिंग नियंत्रण", "Pre-Join Meeting Controls"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(suiteUiStr(isHindi, "शुरुआत में माइक म्यूट रखें", "Join with microphone muted"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            Switch(checked = startMicMuted, onCheckedChange = { startMicMuted = it })
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(suiteUiStr(isHindi, "शुरुआत में कैमरा बंद रखें", "Join with camera off"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            Switch(checked = startVideoMuted, onCheckedChange = { startVideoMuted = it })
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(suiteUiStr(isHindi, "प्री-जॉइन लॉबी जाँच दिखाएँ", "Show pre-join waiting check"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            Switch(checked = waitingLobbyOn, onCheckedChange = { waitingLobbyOn = it })
                                        }
                                        GlassButton(
                                            text = suiteUiFmt(isHindi, "{0} शुरू करें", "Start {0}", suiteUiStr(isHindi, callMode.labelHi, callMode.labelEn)),
                                            leadingIcon = if (callMode == SuiteCallMode.AUDIO_CALL) Icons.Default.Call else Icons.Default.VideoCall,
                                            onClick = { launchZoomLikeRoom(callMode, callTopic, callTargetRole) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                            if (videoRooms.isEmpty()) {
                                item {
                                    StatusMessageBox(
                                        tone = StatusMessageTone.INFO,
                                        message = suiteUiStr(isHindi, "अभी कोई सक्रिय कॉल या लाइव क्लास नहीं है। ऊपर से नया सत्र शुरू करें।", "No active calls or live classes yet. Start a session above.")
                                    )
                                }
                            } else {
                                items(videoRooms, key = { it.id }) { room ->
                                    GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = room.topic,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                )
                                                StatusChip(
                                                    label = if (room.active) suiteUiStr(isHindi, "लाइव", "LIVE") else suiteUiStr(isHindi, "समाप्त", "Ended"),
                                                    tone = if (room.active) StatusTone.SUCCESS else StatusTone.NEUTRAL
                                                )
                                            }
                                            Text(
                                                text = suiteUiFmt(isHindi, "कोड: {0} · लक्ष्य: {1}", "Code: {0} · Target: {1}", room.roomCode, room.targetRole),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (room.active) {
                                                    GlassChip(
                                                        label = suiteUiStr(isHindi, "जुड़ें", "Join"),
                                                        selected = true,
                                                        onClick = {
                                                            val uri = VideoCallRoomPlanner.resolveLaunchUri(room.joinUrl, room.topic)
                                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
                                                                .onFailure { feedback.showError(suiteUiStr(isHindi, "ब्राउज़र उपलब्ध नहीं है।", "No browser available.")) }
                                                        }
                                                    )
                                                }
                                                GlassChip(
                                                    label = suiteUiStr(isHindi, "लिंक कॉपी", "Copy Link"),
                                                    selected = false,
                                                    leadingIcon = Icons.Default.ContentCopy,
                                                    onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("Class Link", room.joinUrl))
                                                        feedback.showSuccess(suiteUiStr(isHindi, "इनवाइट लिंक कॉपी हुआ।", "Invite link copied."))
                                                    }
                                                )
                                                GlassChip(
                                                    label = suiteUiStr(isHindi, "शेयर", "Share"),
                                                    selected = false,
                                                    leadingIcon = Icons.Default.Share,
                                                    onClick = {
                                                        val share = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_TEXT, "${room.topic}\nCode: ${room.roomCode}\n${room.joinUrl}")
                                                        }
                                                        runCatching { context.startActivity(Intent.createChooser(share, null)) }
                                                    }
                                                )
                                                if (room.active && (uiState.isOwner || uiState.isAdmin)) {
                                                    GlassChip(
                                                        label = suiteUiStr(isHindi, "समाप्त करें", "End"),
                                                        selected = false,
                                                        onClick = {
                                                            val next = videoRooms.map { if (it.id == room.id) it.copy(active = false) else it }
                                                            videoRooms = next
                                                            offlinePrefs.saveVideoRooms(orgId, next)
                                                            scope.launch { liveSyncRepo.deactivateVideoRoom(orgId, room.id) }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = rememberScrollBottomPadding())
                        ) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (actorPhotoBitmap != null) {
                                                Image(
                                                    bitmap = actorPhotoBitmap.asImageBitmap(),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(58.dp).clip(CircleShape)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(58.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.primaryAccent.copy(alpha = 0.2f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = MessengerCatalogRules.monogramFor(actorName),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.primaryAccent
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(actorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text(
                                                    savedProfile.bio.ifBlank { suiteUiStr(isHindi, "अपना बायो, फ़ोन और पता अपडेट करें", "Add your photo, phone & address") },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary
                                                )
                                                Text(
                                                    suiteUiFmt(isHindi, "प्रोफ़ाइल पूर्णता: {0}%", "Profile complete: {0}%", savedProfile.completenessPercent),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.primaryAccent
                                                )
                                            }
                                        }
                                        GlassButton(
                                            text = suiteUiStr(isHindi, "मेरी प्रोफ़ाइल संपादित करें", "Edit My Profile"),
                                            onClick = onOpenUserProfile,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                            item {
                                GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            suiteUiStr(isHindi, "त्वरित कार्य", "Quick Links"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        GlassButton(
                                            text = suiteUiStr(isHindi, "ऑफ़िस इनबॉक्स डेस्क खोलें", "Open Office Inbox Desk"),
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = onOpenInboxDesk,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        GlassButton(
                                            text = suiteUiStr(isHindi, "नया ग्रुप या चैनल बनाएँ", "Create Group or Channel"),
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.Add,
                                            onClick = { showCreateDialog = true },
                                            modifier = Modifier.fillMaxWidth()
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

    if (showCreateDialog) {
        CreateConversationDialog(
            isHindi = isHindi,
            canCreateAdminOnly = uiState.isOwner || uiState.isAdmin,
            onDismiss = { showCreateDialog = false },
            onCreate = { kind, title, desc, adminOnly ->
                val cleanTitle = MessengerCatalogRules.normalizeTitle(title)
                val id = UUID.randomUUID().toString().take(8)
                val created = MessengerConversation(
                    id = "custom_$id",
                    kind = kind,
                    title = cleanTitle,
                    description = MessengerCatalogRules.normalizeDescription(desc),
                    channel = if (kind == MessengerConversationKind.CHANNEL) {
                        SuiteCommunityChannel.CAMPUS_ANNOUNCEMENTS
                    } else {
                        SuiteCommunityChannel.BATCH_OR_CLASS_GROUP
                    },
                    groupTag = MessengerCatalogRules.buildConversationTag(kind, cleanTitle, id),
                    adminOnlyPost = adminOnly,
                    isCustom = true,
                    createdByName = actorName,
                    createdAtMs = System.currentTimeMillis()
                )
                val updated = listOf(created) + customConvs
                customConvs = updated
                offlinePrefs.saveCustomConversations(orgId, updated)
                showCreateDialog = false
                activeConv = created
                feedback.showSuccess(
                    suiteUiFmt(isHindi, "{0} '{1}' बनाया गया!", "{0} '{1}' created!", suiteUiStr(isHindi, kind.labelHi, kind.labelEn), cleanTitle)
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessengerConversationThreadView(
    conversation: MessengerConversation,
    messages: List<SuiteCommunityPost>,
    pinnedIds: Set<String>,
    canPost: Boolean,
    canModerate: Boolean,
    isHindi: Boolean,
    actorName: String,
    onBack: () -> Unit,
    onStartCall: (SuiteCallMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onLikePost: (SuiteCommunityPost) -> Unit,
    onTogglePin: (SuiteCommunityPost) -> Unit,
    onDeletePost: (SuiteCommunityPost) -> Unit,
    onDeleteConversation: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var draft by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var selectedHashtag by remember { mutableStateOf("") }
    var replyQuote by remember { mutableStateOf<String?>(null) }

    val pinnedMsgs = remember(messages, pinnedIds) { messages.filter { it.id in pinnedIds } }
    val filteredMsgs = remember(messages, selectedHashtag) {
        messages.filter {
            selectedHashtag.isBlank() || it.message.contains(selectedHashtag, ignoreCase = true)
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
                    shape = RoundedCornerShape(10.dp)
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
                VideoCallRoomPlanner.socialHashtags.take(5).forEach { hash ->
                    GlassChip(
                        label = hash,
                        selected = selectedHashtag == hash,
                        onClick = { selectedHashtag = if (selectedHashtag == hash) "" else hash }
                    )
                }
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
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${post.authorName} · ${post.authorRole}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                                Text(text = post.message, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatShortTime(post.createdAtMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                    GlassChip(
                                        label = "${post.likesCount}",
                                        selected = false,
                                        leadingIcon = Icons.Default.ThumbUp,
                                        onClick = { onLikePost(post) }
                                    )
                                    GlassChip(
                                        label = suiteUiStr(isHindi, "जवाब", "Reply"),
                                        selected = false,
                                        onClick = { replyQuote = "@${post.authorName}: ${post.message.take(40)}" }
                                    )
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
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QUICK_EMOJIS.forEach { emoji ->
                                    GlassChip(
                                        label = emoji,
                                        selected = false,
                                        onClick = { draft = (draft + emoji).take(700) }
                                    )
                                }
                            }
                        }
                        if (conversation.channel == SuiteCommunityChannel.PARENT_DESK || conversation.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH) {
                            val quickReplies = if (conversation.channel == SuiteCommunityChannel.PARENT_DESK) {
                                listOf("[Noted] Received", "[Approved] Done", "[Fee Desk] Ledger checked")
                            } else {
                                listOf("[Noted] Received", "[Parents Notified] Sent", "[Backup Dispatched] Van sent")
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateConversationDialog(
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

private fun formatShortTime(tsMs: Long): String {
    if (tsMs <= 0L) return ""
    return runCatching {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(tsMs))
    }.getOrDefault("")
}
