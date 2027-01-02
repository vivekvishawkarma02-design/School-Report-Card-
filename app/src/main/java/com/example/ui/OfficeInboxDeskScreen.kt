package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.FeedbackEffectSpec
import com.example.domain.OwnerSuiteControlPolicy
import com.example.domain.RealDataErpAdapters
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.UpiPaymentEngine
import com.example.domain.VideoCallRoomPlanner
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.FeedbackBurstOverlay
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalAppearanceController
import com.example.util.CompactQrEncoder
import java.util.UUID
import kotlinx.coroutines.launch


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficeInboxDeskScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedbackController.current
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val actorName = uiState.currentMember?.name?.ifBlank { null } ?: uiState.accessProfile?.role?.name ?: "OFFICE"
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }

    var posts by remember(orgId) { mutableStateOf(offlinePrefs.loadCommunityPosts(orgId)) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncNonce by remember { mutableIntStateOf(0) }
    var inboxFilter by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(orgId, uiState.isOnline, syncNonce) {
        if (orgId.isNotBlank() && uiState.isOnline) {
            isSyncing = true
            liveSyncRepo.fetchCommunityPosts(orgId, includeCrossSchoolForum = false).onSuccess {
                posts = it
                offlinePrefs.saveCommunityPosts(orgId, it)
            }
            isSyncing = false
        }
    }

    val matchedRepliesByPostId = remember(posts) {
        SuiteErpInsightsEngine.correlateGrievanceThreads(posts)
    }
    val isIncomingSender: (SuiteCommunityPost) -> Boolean = { p ->
        p.authorRole.equals("Parent", ignoreCase = true) ||
            p.authorRole.equals("Driver", ignoreCase = true) ||
            (!p.message.startsWith("[Approved") &&
                !p.message.startsWith("[Declined") &&
                !p.message.startsWith("[Reviewing") &&
                !p.message.startsWith("[Fee Desk") &&
                !p.message.startsWith("[Fee Follow") &&
                !p.message.startsWith("[Noted") &&
                !p.message.startsWith("[Backup") &&
                !p.message.startsWith("[Parents Notified") &&
                !p.message.startsWith("[Resolved"))
    }
    val q = searchQuery.trim()
    val matches: (SuiteCommunityPost) -> Boolean = { p ->
        q.isBlank() || p.message.contains(q, ignoreCase = true) ||
            p.authorName.contains(q, ignoreCase = true) ||
            p.groupTag.contains(q, ignoreCase = true)
    }
    val parentPosts = posts.filter { it.channel == SuiteCommunityChannel.PARENT_DESK && isIncomingSender(it) && matches(it) }
    val driverPosts = posts.filter { it.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH && isIncomingSender(it) && matches(it) }
    val allDesk = (parentPosts + driverPosts).sortedByDescending { it.createdAtMs }
    val repliedCount = allDesk.count { matchedRepliesByPostId[it.id]?.isNotEmpty() == true }
    val shownPosts = when (inboxFilter) {
        1 -> parentPosts.sortedByDescending { it.createdAtMs }
        2 -> driverPosts.sortedByDescending { it.createdAtMs }
        else -> allDesk
    }

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "ऑफ़िस इनबॉक्स डेस्क", "Office Inbox Desk"),
        subtitle = suiteUiStr(isHindi, "अभिभावक अनुरोध व ड्राइवर अलर्ट", "Parent requests & transport alerts"),
        testTag = "office_inbox_desk_screen",
        isHindi = isHindi,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = { if (uiState.isOnline && !isSyncing) syncNonce += 1 },
                enabled = uiState.isOnline && !isSyncing
            ) {
                Icon(Icons.Default.Sync, contentDescription = suiteUiStr(isHindi, "रिफ़्रेश करें", "Refresh"))
            }
        }
    ) {
        if (isSyncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        GlassTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it.take(40) },
            label = suiteUiStr(isHindi, "खोजें (नाम / संदेश / बैच)", "Search inbox (name / message / tag)"),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (allDesk.isNotEmpty()) {
            GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = suiteUiFmt(isHindi, "निपटान प्रगति: {0} / {1} उत्तरित", "Office Resolution: {0} / {1} replied", repliedCount, allDesk.size),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        progress = { (repliedCount.toFloat() / allDesk.size.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassChip(label = suiteUiFmt(isHindi, "सभी · {0}", "All ({0})", allDesk.size), selected = inboxFilter == 0, onClick = { inboxFilter = 0 })
            GlassChip(label = suiteUiFmt(isHindi, "अभिभावक · {0}", "Parent Desk ({0})", parentPosts.size), selected = inboxFilter == 1, onClick = { inboxFilter = 1 })
            GlassChip(label = suiteUiFmt(isHindi, "ट्रांसपोर्ट · {0}", "Driver Alerts ({0})", driverPosts.size), selected = inboxFilter == 2, onClick = { inboxFilter = 2 })
        }
        if (shownPosts.isEmpty()) {
            StatusMessageBox(
                tone = StatusMessageTone.INFO,
                message = suiteUiStr(isHindi, "अभी कोई नया अभिभावक अनुरोध या ड्राइवर अलर्ट नहीं है।", "No incoming parent feedback, leave requests, or driver alerts yet.")
            )
        } else {
            shownPosts.take(25).forEach { post ->
                val isParent = post.channel == SuiteCommunityChannel.PARENT_DESK
                val matchedReplies = matchedRepliesByPostId[post.id].orEmpty()
                val hasReply = matchedReplies.isNotEmpty()
                val incomingRef = remember(post.message, post.id) {
                    SuiteErpInsightsEngine.refPattern.find(post.message)?.groupValues?.getOrNull(1) ?: post.id.take(8)
                }
                GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${post.authorName} · ${suiteUiStr(isHindi, post.channel.titleHi, post.channel.titleEn)} · ${post.groupTag}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = AppTheme.colors.primaryAccent,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            StatusChip(
                                label = if (hasReply) suiteUiStr(isHindi, "उत्तरित", "Replied") else suiteUiStr(isHindi, "लंबित", "Pending"),
                                tone = if (hasReply) StatusTone.SUCCESS else StatusTone.WARNING
                            )
                        }
                        Text(post.message, style = MaterialTheme.typography.bodyMedium)
                        matchedReplies.lastOrNull()?.let { latest ->
                            Text("${latest.authorName}: ${latest.message}", style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.positiveAmount)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val actions = if (isParent) listOf("Approved", "Declined", "Reviewing", "Fee Desk Checked", "Fee Follow-Up")
                            else listOf("Backup Dispatched", "Parents Notified", "Resolved")
                            actions.forEach { replyStatus ->
                                GlassChip(
                                    label = replyStatus,
                                    selected = false,
                                    onClick = {
                                        val reply = SuiteCommunityPost(
                                            id = UUID.randomUUID().toString().take(8),
                                            channel = post.channel,
                                            groupTag = post.groupTag,
                                            authorName = "$actorName (Office)",
                                            authorRole = "Office",
                                            message = "[$replyStatus] [Ref:$incomingRef] Re: ${post.message.take(60)}",
                                            likesCount = 1,
                                            isCrossSchool = false,
                                            createdAtMs = System.currentTimeMillis()
                                        )
                                        val next = listOf(reply) + posts
                                        posts = next
                                        offlinePrefs.saveCommunityPosts(orgId, next)
                                        scope.launch {
                                            liveSyncRepo.publishCommunityPost(orgId, schoolName, reply)
                                                .onSuccess { feedback.showSuccess(suiteUiFmt(isHindi, "कार्यालय उत्तर ({0}) सिंक हुआ!", "Office reply ({0}) synced!", replyStatus)) }
                                                .onFailure { err -> feedback.showError(suiteUiFmt(isHindi, "उत्तर सिंक विफल: {0}", "Reply sync failed: {0}", err.message ?: "Offline")) }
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
