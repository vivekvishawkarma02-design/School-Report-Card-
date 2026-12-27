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
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Psychology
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.LocalSchoolAiAssistant
import com.example.domain.OwnerSuiteControlPolicy
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.UpiPaymentEngine
import com.example.domain.VideoCallRoomPlanner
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
    val feedback = LocalFeedbackController.current
    val env = rememberActiveInstitutionEnvironment(uiState)
    val orgId = uiState.activeOrgId
    val schoolDocId = uiState.activeSchoolDocId
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var policy by remember(orgId) { mutableStateOf(offlinePrefs.loadOwnerSuiteControlPolicy(orgId)) }
    var posts by remember(orgId) { mutableStateOf(offlinePrefs.loadCommunityPosts(orgId)) }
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
    var generatedRoom by remember { mutableStateOf<Pair<String, String>?>(null) }

    val tabLabels = listOf(
        "Community", "AI Helper", "Video Call", "Pay Gateway", "Owner Access"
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
                    GlassButton(
                        text = if (isHindi) "सुरक्षित वीडियो रूम बनाएँ" else "Create Video Call Room",
                        leadingIcon = Icons.Default.VideoCall,
                        onClick = {
                            generatedRoom = VideoCallRoomPlanner.buildMeetRoomUrl(
                                uiState.activeOrg?.code ?: "CAMPUS",
                                videoTopic
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    generatedRoom?.let { (roomCode, url) ->
                        StatusMessageBox(
                            tone = StatusMessageTone.SUCCESS,
                            message = "Room $roomCode ready! Parent PTM Access: ${if (policy.allowParentVideoPtm) "Enabled" else "Owner Restricted"}"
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
                    Text(
                        text = "Configure cross-app feature access for Teachers, Parents & Transport:",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    OwnerPolicyToggleRow("Teachers can post in Community", policy.allowTeachersCommunityPost) {
                        policy = policy.copy(allowTeachersCommunityPost = it)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                    }
                    OwnerPolicyToggleRow("Cross-School Educators Forum", policy.allowCrossSchoolNetwork) {
                        policy = policy.copy(allowCrossSchoolNetwork = it)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                    }
                    OwnerPolicyToggleRow("Parent App: Video PTM Access", policy.allowParentVideoPtm) {
                        policy = policy.copy(allowParentVideoPtm = it)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                    }
                    OwnerPolicyToggleRow("Parent App: Online Fee QR & Checkout", policy.allowParentOnlineFeeGateway) {
                        policy = policy.copy(allowParentOnlineFeeGateway = it)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                    }
                    OwnerPolicyToggleRow("Parent App: Offline Chess & Child Wiki", policy.allowParentOfflineChess) {
                        policy = policy.copy(allowParentOfflineChess = it, allowParentChildWiki = it)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                    }
                    OwnerPolicyToggleRow("Transport App: Dispatch Chat & Route Game", policy.allowTransportCommunityChat) {
                        policy = policy.copy(allowTransportCommunityChat = it, allowTransportOfflineGame = it)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                    }
                    StatusChip(
                        label = "Saved locally · Backend sync staged for rules review",
                        tone = StatusTone.INFO,
                        isHindi = isHindi
                    )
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
