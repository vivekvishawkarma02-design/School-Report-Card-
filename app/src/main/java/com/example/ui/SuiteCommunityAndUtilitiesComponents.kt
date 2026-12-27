package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.LocalSchoolAiAssistant
import com.example.domain.OwnerSuiteControlPolicy
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.SuiteUiPattern
import com.example.domain.SuiteVideoRoomRecord
import com.example.domain.UpiPaymentEngine
import com.example.domain.VideoCallRoomPlanner
import kotlinx.coroutines.launch
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalAppearanceController
import java.util.UUID

/**
 * Interactive Dashboard launcher card unifying:
 * 1) WhatsApp-style Campus, Class/Batch & Inter-School Community
 * 2) Lightweight On-Device School AI Assistant
 * 3) Video Call Room Launcher (Class / PTM / Coaching Doubt Session)
 * 4) Owner Granular Cross-App Access Matrix (Main / Parent / Transport)
 * 5) Online Fee Payment Gateway & Receipt Simulator
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuiteCommunityAndUtilitiesCard(
    uiState: SchoolUiState,
    isHindi: Boolean,
    onOpenTeacherQuiz: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeModalTab by remember { mutableStateOf<Int?>(null) }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("suite_community_utilities_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Forum, contentDescription = null, tint = AppTheme.colors.primaryAccent)
                AdaptiveTitleText(
                    text = if (isHindi) "कम्युनिटी चैट, AI सहायक, वीडियो कॉल व क्विज़" else "Community Groups, AI Helper, Video & Quiz Hub",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppTheme.colors.primaryAccent
                )
            }
            Text(
                text = if (isHindi) {
                    "कक्षा/बैच ग्रुप, अंतर-स्कूल संवाद, AI सहायक, वीडियो कॉल और स्वामी द्वारा नियंत्रित ऐप एक्सेस।"
                } else {
                    "Class/batch groups, inter-school Q&A, local AI helper, instant video PTM/classes, UPI checkout & Owner app controls."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    label = if (isHindi) "ग्रुप चैट" else "Group Chat",
                    selected = false,
                    leadingIcon = Icons.Default.Forum,
                    onClick = { activeModalTab = 0 },
                    modifier = Modifier.testTag("suite_hub_chat_chip")
                )
                GlassChip(
                    label = if (isHindi) "AI सहायक" else "AI Helper",
                    selected = false,
                    leadingIcon = Icons.Default.AutoAwesome,
                    onClick = { activeModalTab = 1 },
                    modifier = Modifier.testTag("suite_hub_ai_chip")
                )
                GlassChip(
                    label = if (isHindi) "वीडियो कॉल" else "Video Call",
                    selected = false,
                    leadingIcon = Icons.Default.VideoCall,
                    onClick = { activeModalTab = 2 },
                    modifier = Modifier.testTag("suite_hub_video_chip")
                )
                GlassChip(
                    label = if (isHindi) "ऑनलाइन फ़ीस QR" else "Online Pay & QR",
                    selected = false,
                    leadingIcon = Icons.Default.Payments,
                    onClick = { activeModalTab = 3 },
                    modifier = Modifier.testTag("suite_hub_pay_chip")
                )
                GlassChip(
                    label = if (isHindi) "ऑफ़िस इनबॉक्स" else "Inbox Desk",
                    selected = false,
                    leadingIcon = Icons.Default.Forum,
                    onClick = { activeModalTab = 6 },
                    modifier = Modifier.testTag("suite_hub_inbox_chip")
                )
                GlassChip(
                    label = if (isHindi) "स्टडी व रूट टूल" else "Suite Tools",
                    selected = false,
                    leadingIcon = Icons.Default.Build,
                    onClick = { activeModalTab = 5 },
                    modifier = Modifier.testTag("suite_hub_tools_chip")
                )
                if (uiState.isOwner) {
                    GlassChip(
                        label = if (isHindi) "स्वामी नियंत्रण" else "Owner Access",
                        selected = false,
                        leadingIcon = Icons.Default.AdminPanelSettings,
                        onClick = { activeModalTab = 4 },
                        modifier = Modifier.testTag("suite_hub_owner_chip")
                    )
                }
                GlassChip(
                    label = if (isHindi) "टीचर क्विज़" else "Teacher Quiz",
                    selected = false,
                    leadingIcon = Icons.Default.Psychology,
                    onClick = onOpenTeacherQuiz,
                    modifier = Modifier.testTag("suite_hub_quiz_chip")
                )
            }
        }
    }

    activeModalTab?.let { initialTab ->
        SuiteCommunityAndAiModal(
            uiState = uiState,
            initialTab = initialTab,
            isHindi = isHindi,
            onDismiss = { activeModalTab = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuiteCommunityAndAiModal(
    uiState: SchoolUiState,
    initialTab: Int,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember { SuiteLiveSyncRepository() }
    val coroutineScope = rememberCoroutineScope()
    val feedback = LocalFeedbackController.current
    val appearanceController = LocalAppearanceController.current
    val env = rememberActiveInstitutionEnvironment(uiState)
    val orgId = uiState.activeOrgId
    val schoolDocId = uiState.activeSchoolDocId
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val actorName = uiState.accessProfile?.role?.name ?: "OWNER"

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var policy by remember(orgId) { mutableStateOf(offlinePrefs.loadOwnerSuiteControlPolicy(orgId)) }
    var posts by remember(orgId) { mutableStateOf(offlinePrefs.loadCommunityPosts(orgId)) }
    var studyResources by remember(orgId) { mutableStateOf(offlinePrefs.loadStudyResources(orgId)) }
    var videoRooms by remember(orgId) { mutableStateOf(offlinePrefs.loadVideoRooms(orgId)) }
    var cloudSyncedLabel by remember { mutableStateOf(false) }

    var selectedChannel by remember { mutableStateOf(SuiteCommunityChannel.CAMPUS_ANNOUNCEMENTS) }
    var newMessageText by remember { mutableStateOf("") }
    var selectedGroupTag by remember {
        mutableStateOf(
            uiState.schoolClasses.firstOrNull { it.schoolId == uiState.activeSchool.id }?.name ?: "General"
        )
    }

    var aiQuery by remember { mutableStateOf("") }
    var aiReply by remember {
        mutableStateOf(
            LocalSchoolAiAssistant.answerQuery(
                query = "",
                environment = env,
                schoolName = schoolName,
                studentCount = uiState.allStudents.count { it.schoolId == uiState.activeSchool.id },
                classCount = uiState.schoolClasses.count { it.schoolId == uiState.activeSchool.id },
                receiptCount = uiState.feeReceipts.size,
                pendingDuesRupees = 0
            )
        )
    }

    var videoTopic by remember { mutableStateOf("PTM & Live Class") }
    var videoTargetRole by remember { mutableStateOf("ALL") }
    var generatedRoom by remember { mutableStateOf<Pair<String, String>?>(null) }

    var toolKind by remember { mutableStateOf(SuiteStudyResourceKind.STUDY_CARD) }
    var toolAudience by remember { mutableStateOf(SuiteTargetAudience.PARENT) }
    var toolTitle by remember { mutableStateOf("") }
    var toolSubjectOrRoute by remember { mutableStateOf(selectedGroupTag) }
    var toolBody by remember { mutableStateOf("") }
    var toolOptionsRaw by remember { mutableStateOf("") }
    var toolAudienceFilter by remember { mutableStateOf<SuiteTargetAudience?>(null) }
    var inboxFilter by remember { mutableIntStateOf(0) }

    LaunchedEffect(orgId, uiState.isOnline) {
        if (orgId.isNotBlank() && uiState.isOnline) {
            var syncedAny = false
            liveSyncRepo.fetchSuitePolicy(orgId).onSuccess { remotePolicy ->
                policy = remotePolicy
                offlinePrefs.saveOwnerSuiteControlPolicy(orgId, remotePolicy)
                appearanceController?.setUiPattern(remotePolicy.uiPattern)
                syncedAny = true
            }
            liveSyncRepo.fetchCommunityPosts(orgId, policy.allowCrossSchoolNetwork).onSuccess { remotePosts ->
                if (remotePosts.isNotEmpty()) {
                    posts = remotePosts
                    offlinePrefs.saveCommunityPosts(orgId, remotePosts)
                }
                syncedAny = true
            }
            liveSyncRepo.fetchStudyResources(orgId).onSuccess { remoteRes ->
                if (remoteRes.isNotEmpty()) {
                    studyResources = remoteRes
                    offlinePrefs.saveStudyResources(orgId, remoteRes)
                }
                syncedAny = true
            }
            liveSyncRepo.fetchVideoRooms(orgId).onSuccess { remoteRooms ->
                if (remoteRooms.isNotEmpty()) {
                    videoRooms = remoteRooms
                    offlinePrefs.saveVideoRooms(orgId, remoteRooms)
                }
                syncedAny = true
            }
            cloudSyncedLabel = syncedAny
        }
    }

    val tabLabels = listOf(
        "Community", "AI Helper", "Video Call", "Pay Gateway", "Owner Access", "Suite Tools", "Inbox Desk"
    )

    GlassDialog(
        onDismissRequest = onDismiss,
        title = tabLabels.getOrElse(selectedTab) { "Suite Hub" },
        confirmLabel = if (isHindi) "बंद करें" else "Done",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabLabels.forEachIndexed { idx, label ->
                    if (idx == 4 && !uiState.isOwner) return@forEachIndexed
                    GlassChip(
                        label = label,
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx }
                    )
                }
            }

            HorizontalDivider()

            when (selectedTab) {
                0 -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SuiteCommunityChannel.entries.forEach { ch ->
                            if (ch == SuiteCommunityChannel.CROSS_SCHOOL_NETWORK && !policy.allowCrossSchoolNetwork) {
                                return@forEach
                            }
                            GlassChip(
                                label = if (isHindi) ch.titleHi else ch.titleEn,
                                selected = selectedChannel == ch,
                                onClick = { selectedChannel = ch }
                            )
                        }
                    }

                    val channelPosts = posts.filter { it.channel == selectedChannel }
                    channelPosts.takeLast(6).forEach { post ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${post.authorName} · ${post.authorRole} (${post.groupTag})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppTheme.colors.primaryAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(text = post.message, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = {
                                    val updated = posts.map {
                                        if (it.id == post.id) it.copy(likesCount = it.likesCount + 1) else it
                                    }
                                    posts = updated
                                    offlinePrefs.saveCommunityPosts(orgId, updated)
                                    coroutineScope.launch {
                                        liveSyncRepo.likeCommunityPost(orgId, post.id, post.isCrossSchool)
                                    }
                                }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.ThumbUp, contentDescription = "Like")
                                        Text("${post.likesCount}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    val canPostHere = uiState.isOwner || policy.allowTeachersCommunityPost
                    if (canPostHere) {
                        if (selectedChannel == SuiteCommunityChannel.PARENT_DESK ||
                            selectedChannel == SuiteCommunityChannel.TRANSPORT_DISPATCH
                        ) {
                            val quickReplies = if (selectedChannel == SuiteCommunityChannel.PARENT_DESK) {
                                listOf("Noted by Office ✓", "Approved ✓", "Fee Desk Updated", "Kindly Visit Campus Desk")
                            } else {
                                listOf("Noted by Desk ✓", "Parents Notified", "Check Vehicle Log", "Alternate Van Sent")
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickReplies.forEach { reply ->
                                    GlassChip(
                                        label = reply,
                                        selected = false,
                                        onClick = { newMessageText = reply }
                                    )
                                }
                            }
                        }
                        GlassTextField(
                            value = newMessageText,
                            onValueChange = { newMessageText = it.take(240) },
                            label = "Post to ${selectedChannel.titleEn} ($selectedGroupTag)",
                            singleLine = false,
                            maxLines = 2
                        )
                        GlassButton(
                            text = if (isHindi) "संदेश भेजें" else "Send Message",
                            leadingIcon = Icons.AutoMirrored.Filled.Send,
                            onClick = {
                                if (newMessageText.isNotBlank()) {
                                    val added = SuiteCommunityPost(
                                        id = UUID.randomUUID().toString().take(8),
                                        channel = selectedChannel,
                                        groupTag = selectedGroupTag,
                                        authorName = uiState.accessProfile?.role?.name ?: "OWNER",
                                        authorRole = if (uiState.isOwner) "Owner" else "Staff",
                                        message = newMessageText.trim(),
                                        isCrossSchool = selectedChannel == SuiteCommunityChannel.CROSS_SCHOOL_NETWORK
                                    )
                                    val updated = posts + added
                                    posts = updated
                                    offlinePrefs.saveCommunityPosts(orgId, updated)
                                    newMessageText = ""
                                    coroutineScope.launch {
                                        liveSyncRepo.publishCommunityPost(orgId, schoolName, added).onSuccess {
                                            cloudSyncedLabel = true
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            message = "Posting in community channels is currently restricted by the School Owner."
                        )
                    }
                }

                1 -> {
                    GlassTextField(
                        value = aiQuery,
                        onValueChange = { aiQuery = it.take(160) },
                        label = if (isHindi) "स्कूल, फ़ीस या बैच के बारे में पूछें" else "Ask AI Helper (fees, batches, video call, offline quiz)",
                        singleLine = true
                    )
                    GlassButton(
                        text = if (isHindi) "उत्तर प्राप्त करें" else "Ask On-Device AI",
                        leadingIcon = Icons.Default.AutoAwesome,
                        onClick = {
                            aiReply = LocalSchoolAiAssistant.answerQuery(
                                query = aiQuery,
                                environment = env,
                                schoolName = schoolName,
                                studentCount = uiState.allStudents.count { it.schoolId == uiState.activeSchool.id },
                                classCount = uiState.schoolClasses.count { it.schoolId == uiState.activeSchool.id },
                                receiptCount = uiState.feeReceipts.size,
                                pendingDuesRupees = 0
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusMessageBox(tone = StatusMessageTone.INFO, message = aiReply)
                }

                2 -> {
                    GlassTextField(
                        value = videoTopic,
                        onValueChange = { videoTopic = it.take(40) },
                        label = "Room / Batch / PTM Topic",
                        singleLine = true
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL", "PARENT", "TRANSPORT", "TEACHER").forEach { role ->
                            GlassChip(
                                label = role,
                                selected = videoTargetRole == role,
                                onClick = { videoTargetRole = role }
                            )
                        }
                    }
                    GlassButton(
                        text = if (isHindi) "लाइव वीडियो रूम बनाएँ" else "Create & Broadcast Video Room",
                        leadingIcon = Icons.Default.VideoCall,
                        onClick = {
                            val pair = VideoCallRoomPlanner.buildMeetRoomUrl(
                                uiState.activeOrg?.code ?: "CAMPUS",
                                videoTopic
                            )
                            generatedRoom = pair
                            val localRoom = SuiteVideoRoomRecord(
                                id = pair.first,
                                topic = videoTopic.ifBlank { "Live Class / PTM" },
                                roomCode = pair.first,
                                joinUrl = pair.second,
                                targetRole = videoTargetRole,
                                createdByName = actorName,
                                active = true,
                                createdAtMs = System.currentTimeMillis()
                            )
                            val updatedRooms = (listOf(localRoom) + videoRooms).distinctBy { it.roomCode }.take(10)
                            videoRooms = updatedRooms
                            offlinePrefs.saveVideoRooms(orgId, updatedRooms)
                            coroutineScope.launch {
                                liveSyncRepo.createAndPublishVideoRoom(
                                    orgId = orgId,
                                    orgCode = uiState.activeOrg?.code ?: "CAMPUS",
                                    topic = videoTopic,
                                    targetRole = videoTargetRole,
                                    actorName = actorName
                                ).onSuccess {
                                    cloudSyncedLabel = true
                                    feedback.showSuccess("Video room synced live to $videoTargetRole apps")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    generatedRoom?.let { (roomCode, url) ->
                        StatusMessageBox(
                            tone = StatusMessageTone.SUCCESS,
                            message = "Room $roomCode live for $videoTargetRole! Parent PTM Access: ${if (policy.allowParentVideoPtm) "Enabled" else "Owner Restricted"}"
                        )
                        GlassButton(
                            text = "Launch Encrypted Video Room",
                            variant = GlassButtonVariant.Secondary,
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }.onFailure {
                                    feedback.showError("No browser installed to open $url")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (videoRooms.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = "Recent Live Rooms (${videoRooms.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        videoRooms.take(3).forEach { r ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = "${r.topic} (${r.targetRole})", style = MaterialTheme.typography.labelMedium)
                                        Text(text = r.roomCode, style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.textSecondary)
                                    }
                                    GlassChip(
                                        label = "Join",
                                        selected = true,
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.joinUrl)))
                                            }.onFailure {
                                                feedback.showError("No browser installed")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    val upi = offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId)
                    StatusMessageBox(
                        tone = if (upi.isValidForQr) StatusMessageTone.SUCCESS else StatusMessageTone.INFO,
                        message = if (upi.isValidForQr) {
                            "UPI Checkout Active: ${upi.normalizedVpa} (${upi.payeeName.ifBlank { schoolName }}). All generated fee slips include scan-to-pay QR."
                        } else {
                            "Configure your School UPI VPA under Settings -> Fees to activate live UPI QR slips & instant receipt generation."
                        }
                    )
                    if (upi.isValidForQr) {
                        val sampleUri = UpiPaymentEngine.buildUpiPayUri(
                            config = upi,
                            amountRupees = 1500,
                            schoolNameFallback = schoolName,
                            studentAdmNo = "TEST-001"
                        ).orEmpty()
                        Text(
                            text = "Sample Gateway Payload: $sampleUri",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                }

                4 -> {
                    val persistPolicy: (OwnerSuiteControlPolicy) -> Unit = { updatedPolicy ->
                        policy = updatedPolicy
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, updatedPolicy)
                        coroutineScope.launch {
                            liveSyncRepo.saveSuitePolicy(orgId, updatedPolicy, actorName).onSuccess {
                                cloudSyncedLabel = true
                            }
                        }
                    }
                    Text(
                        text = "Configure cross-app feature access for Teachers, Parents & Transport:",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    OwnerPolicyToggleRow("Teachers can post in Community", policy.allowTeachersCommunityPost) {
                        persistPolicy(policy.copy(allowTeachersCommunityPost = it))
                    }
                    OwnerPolicyToggleRow("Cross-School Educators Forum", policy.allowCrossSchoolNetwork) {
                        persistPolicy(policy.copy(allowCrossSchoolNetwork = it))
                    }
                    OwnerPolicyToggleRow("Parent App: Video PTM Access", policy.allowParentVideoPtm) {
                        persistPolicy(policy.copy(allowParentVideoPtm = it))
                    }
                    OwnerPolicyToggleRow("Parent App: Online Fee QR & Checkout", policy.allowParentOnlineFeeGateway) {
                        persistPolicy(policy.copy(allowParentOnlineFeeGateway = it))
                    }
                    OwnerPolicyToggleRow("Parent App: Offline Chess & Child Wiki", policy.allowParentOfflineChess) {
                        persistPolicy(policy.copy(allowParentOfflineChess = it, allowParentChildWiki = it))
                    }
                    OwnerPolicyToggleRow("Suite Tools: Study Flashcards, Quizzes & Route Checklists", policy.studyToolsEnabled) {
                        persistPolicy(policy.copy(studyToolsEnabled = it))
                    }
                    OwnerPolicyToggleRow("Transport App: Dispatch Chat & Route Game", policy.allowTransportCommunityChat) {
                        persistPolicy(policy.copy(allowTransportCommunityChat = it, allowTransportOfflineGame = it))
                    }
                    Text(
                        text = if (isHindi) "सूट UI पैटर्न" else "Suite UI Pattern",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SuiteUiPattern.entries.forEach { pattern ->
                            GlassChip(
                                label = if (isHindi) pattern.labelHi else pattern.labelEn,
                                selected = policy.uiPattern == pattern,
                                onClick = {
                                    appearanceController?.setUiPattern(pattern)
                                    persistPolicy(policy.copy(uiPattern = pattern))
                                }
                            )
                        }
                    }
                    GlassTextField(
                        value = policy.announcementBanner,
                        onValueChange = { text -> policy = policy.copy(announcementBanner = text.take(180)) },
                        label = "Live Campus Banner (shown on Parent & Transport)",
                        singleLine = true
                    )
                    GlassButton(
                        text = if (isHindi) "नीतियाँ लाइव सिंक करें" else "Sync Policy & Banner Live",
                        leadingIcon = Icons.Default.Sync,
                        onClick = {
                            persistPolicy(policy)
                            feedback.showSuccess("Owner policy synced across Main, Parent & Transport")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusChip(
                        label = if (cloudSyncedLabel) {
                            "Live Firestore Sync Active"
                        } else {
                            "Saved locally · Syncs automatically online"
                        },
                        tone = if (cloudSyncedLabel) StatusTone.SUCCESS else StatusTone.INFO,
                        isHindi = isHindi
                    )
                }

                5 -> {
                    Text(
                        text = "Publish interactive Flashcards, Quizzes, Polls (Parent App) or Pre-Trip Checklists (Transport App):",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    Text(
                        text = if (isHindi) "त्वरित टेम्पलेट्स" else "One-Tap Cross-App Templates",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.primaryAccent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassChip(
                            label = if (isHindi) "PTM व छुट्टी सूचना" else "PTM / Notice",
                            selected = false,
                            onClick = {
                                toolKind = SuiteStudyResourceKind.STUDY_CARD
                                toolAudience = SuiteTargetAudience.PARENT
                                toolTitle = "Important Campus Circular"
                                toolSubjectOrRoute = "All Classes"
                                toolBody = "Parent-Teacher Meeting & assessment timetable published. Please check your child calendar and fee dues."
                                toolOptionsRaw = ""
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "ड्राइवर चेकलिस्ट" else "Bus Checklist",
                            selected = false,
                            onClick = {
                                toolKind = SuiteStudyResourceKind.ROUTE_CHECKLIST
                                toolAudience = SuiteTargetAudience.TRANSPORT
                                toolTitle = "Daily Pre-Trip Bus Verification"
                                toolSubjectOrRoute = "All Bus Routes"
                                toolBody = "Verify brakes and tyres, Check first-aid box, Confirm emergency gate clear, Keep GPS tracking active"
                                toolOptionsRaw = ""
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "त्वरित अभ्यास क्विज़" else "Quick Quiz",
                            selected = false,
                            onClick = {
                                toolKind = SuiteStudyResourceKind.QUIZ_PACK
                                toolAudience = SuiteTargetAudience.PARENT
                                toolTitle = "Daily Concept Check"
                                toolSubjectOrRoute = selectedGroupTag
                                toolBody = "Which study habit strengthens exam recall most effectively?"
                                toolOptionsRaw = "Active recall + spaced revision, Skipping sleep, Only reading headlines"
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "अभिभावक पोल" else "Parent Poll",
                            selected = false,
                            onClick = {
                                toolKind = SuiteStudyResourceKind.POLL
                                toolAudience = SuiteTargetAudience.PARENT
                                toolTitle = "Preferred PTM Time Slot"
                                toolSubjectOrRoute = selectedGroupTag
                                toolBody = "Select the most convenient Saturday slot for this month's PTM:"
                                toolOptionsRaw = "Morning 9-11 AM, Midday 11-1 PM, Afternoon 2-4 PM"
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "आपात सूचना" else "Emergency Notice",
                            selected = false,
                            onClick = {
                                toolKind = SuiteStudyResourceKind.POLL
                                toolAudience = SuiteTargetAudience.ALL
                                toolTitle = "Urgent Campus & Bus Advisory"
                                toolSubjectOrRoute = "All Parents & Drivers"
                                toolBody = "Schedule advisory issued. Confirm receipt and follow updated transport timings."
                                toolOptionsRaw = "Acknowledged, Need Assistance"
                            }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SuiteStudyResourceKind.entries.forEach { k ->
                            GlassChip(
                                label = if (isHindi) k.labelHi else k.labelEn,
                                selected = toolKind == k,
                                onClick = {
                                    toolKind = k
                                    if (k == SuiteStudyResourceKind.ROUTE_CHECKLIST) {
                                        toolAudience = SuiteTargetAudience.TRANSPORT
                                    } else if (toolAudience == SuiteTargetAudience.TRANSPORT) {
                                        toolAudience = SuiteTargetAudience.PARENT
                                    }
                                }
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SuiteTargetAudience.entries.forEach { aud ->
                            val audLabelHi = when (aud) {
                                SuiteTargetAudience.ALL -> "सभी ऐप्स"
                                SuiteTargetAudience.PARENT -> "अभिभावक ऐप"
                                SuiteTargetAudience.TRANSPORT -> "ट्रांसपोर्ट ऐप"
                            }
                            GlassChip(
                                label = if (isHindi) "लक्ष्य: $audLabelHi" else "To: ${aud.labelEn}",
                                selected = toolAudience == aud,
                                onClick = { toolAudience = aud }
                            )
                        }
                    }
                    GlassTextField(
                        value = toolTitle,
                        onValueChange = { toolTitle = it.take(80) },
                        label = if (toolKind == SuiteStudyResourceKind.ROUTE_CHECKLIST) "Checklist / Directive Title" else "Topic Title",
                        singleLine = true
                    )
                    GlassTextField(
                        value = toolSubjectOrRoute,
                        onValueChange = { toolSubjectOrRoute = it.take(60) },
                        label = if (toolKind == SuiteStudyResourceKind.ROUTE_CHECKLIST) "Target Bus Route (e.g. Route 1)" else "Subject / Class / Batch",
                        singleLine = true
                    )
                    GlassTextField(
                        value = toolBody,
                        onValueChange = { toolBody = it.take(400) },
                        label = if (toolKind == SuiteStudyResourceKind.ROUTE_CHECKLIST) "Checklist steps (comma or line separated)" else "Card Explanation / Question",
                        singleLine = false,
                        maxLines = 3
                    )
                    if (toolKind == SuiteStudyResourceKind.QUIZ_PACK || toolKind == SuiteStudyResourceKind.POLL) {
                        GlassTextField(
                            value = toolOptionsRaw,
                            onValueChange = { toolOptionsRaw = it.take(180) },
                            label = "Options comma-separated (e.g. Option A, Option B, Option C)",
                            singleLine = true
                        )
                    }
                    GlassButton(
                        text = if (isHindi) "ऐप्स पर प्रकाशित करें" else "Publish to Connected Apps",
                        leadingIcon = Icons.Default.Build,
                        onClick = {
                            if (toolTitle.isNotBlank() && toolBody.isNotBlank()) {
                                val targetAudience = toolAudience
                                val parsedOptions = toolOptionsRaw.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .take(6)
                                val created = SuiteStudyResource(
                                    id = UUID.randomUUID().toString().take(8),
                                    kind = toolKind,
                                    title = toolTitle.trim(),
                                    subjectOrRoute = toolSubjectOrRoute.trim().ifBlank { "General" },
                                    targetAudience = targetAudience,
                                    body = toolBody.trim(),
                                    quizOptions = parsedOptions,
                                    correctOptionIdx = if (toolKind == SuiteStudyResourceKind.QUIZ_PACK && parsedOptions.isNotEmpty()) 0 else -1,
                                    createdByName = actorName,
                                    createdAtMs = System.currentTimeMillis()
                                )
                                val updatedList = (listOf(created) + studyResources).take(30)
                                studyResources = updatedList
                                offlinePrefs.saveStudyResources(orgId, updatedList)
                                toolTitle = ""
                                toolBody = ""
                                toolOptionsRaw = ""
                                coroutineScope.launch {
                                    liveSyncRepo.publishStudyResource(orgId, created).onSuccess {
                                        cloudSyncedLabel = true
                                        feedback.showSuccess("Published to ${targetAudience.labelEn}!")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassChip(
                            label = "All (${studyResources.size})",
                            selected = toolAudienceFilter == null,
                            onClick = { toolAudienceFilter = null }
                        )
                        SuiteTargetAudience.entries.forEach { aud ->
                            GlassChip(
                                label = aud.labelEn,
                                selected = toolAudienceFilter == aud,
                                onClick = { toolAudienceFilter = aud }
                            )
                        }
                    }
                    val visibleResources = studyResources.filter { item ->
                        toolAudienceFilter == null || item.targetAudience == toolAudienceFilter || item.targetAudience == SuiteTargetAudience.ALL
                    }
                    visibleResources.take(6).forEach { item ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${item.kind.labelEn} · ${item.targetAudience.labelEn} (${item.subjectOrRoute})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppTheme.colors.primaryAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(text = item.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(text = item.body, style = MaterialTheme.typography.bodySmall)
                                }
                                if (uiState.isOwner || uiState.isAdmin) {
                                    IconButton(onClick = {
                                        val remaining = studyResources.filterNot { it.id == item.id }
                                        studyResources = remaining
                                        offlinePrefs.saveStudyResources(orgId, remaining)
                                        coroutineScope.launch {
                                            liveSyncRepo.deleteStudyResource(orgId, item.id)
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = if (isHindi) "हटाएँ" else "Delete"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val parentPosts = posts.filter { it.channel == SuiteCommunityChannel.PARENT_DESK }
                    val driverPosts = posts.filter { it.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH }
                    val allDeskPosts = (parentPosts + driverPosts).asReversed()
                    val shownInboxPosts = when (inboxFilter) {
                        1 -> parentPosts.asReversed()
                        2 -> driverPosts.asReversed()
                        else -> allDeskPosts
                    }
                    Text(
                        text = if (isHindi) {
                            "एकीकृत ऑफ़िस इनबॉक्स — अभिभावक फ़ीडबैक व ड्राइवर अलर्ट"
                        } else {
                            "Unified School Office Inbox — Live Parent Requests & Transport Alerts"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = AppTheme.colors.primaryAccent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassChip(
                            label = if (isHindi) "सभी · ${allDeskPosts.size}" else "All Desk (${allDeskPosts.size})",
                            selected = inboxFilter == 0,
                            onClick = { inboxFilter = 0 }
                        )
                        GlassChip(
                            label = if (isHindi) "अभिभावक · ${parentPosts.size}" else "Parent Desk (${parentPosts.size})",
                            selected = inboxFilter == 1,
                            onClick = { inboxFilter = 1 }
                        )
                        GlassChip(
                            label = if (isHindi) "ट्रांसपोर्ट · ${driverPosts.size}" else "Driver Alerts (${driverPosts.size})",
                            selected = inboxFilter == 2,
                            onClick = { inboxFilter = 2 }
                        )
                    }
                    if (shownInboxPosts.isEmpty()) {
                        Text(
                            text = if (isHindi) "अभी कोई नया अभिभावक अनुरोध या ड्राइवर अलर्ट नहीं है।" else "No incoming parent feedback, leave requests, or driver alerts yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    shownInboxPosts.take(8).forEach { post ->
                        val isParentPost = post.channel == SuiteCommunityChannel.PARENT_DESK
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${post.authorName} · ${post.channel.titleEn} · ${post.groupTag}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppTheme.colors.primaryAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(text = post.message, style = MaterialTheme.typography.bodySmall)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val actions = if (isParentPost) {
                                        listOf("Approved", "Reviewing", "Fee Desk Checked")
                                    } else {
                                        listOf("Backup Dispatched", "Parents Notified", "Resolved")
                                    }
                                    actions.forEach { replyStatus ->
                                        GlassChip(
                                            label = replyStatus,
                                            selected = false,
                                            onClick = {
                                                val officeReply = SuiteCommunityPost(
                                                    id = UUID.randomUUID().toString().take(8),
                                                    channel = post.channel,
                                                    groupTag = post.groupTag,
                                                    authorName = "$actorName (Office)",
                                                    authorRole = "Office",
                                                    message = "[$replyStatus] Re: ${post.message.take(70)}",
                                                    likesCount = 1,
                                                    isCrossSchool = false,
                                                    createdAtLabel = "Just now"
                                                )
                                                val nextPosts = posts + officeReply
                                                posts = nextPosts
                                                offlinePrefs.saveCommunityPosts(orgId, nextPosts)
                                                coroutineScope.launch {
                                                    liveSyncRepo.publishCommunityPost(orgId, schoolName, officeReply)
                                                    feedback.showSuccess("Office reply ($replyStatus) synced!")
                                                }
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
    }
}

@Composable
private fun OwnerPolicyToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
