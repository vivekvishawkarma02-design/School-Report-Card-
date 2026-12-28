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
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.domain.SuiteCallMode
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.SuiteFeatureModule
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
import com.example.util.CompactQrEncoder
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
    var showAiPaperStudio by remember { mutableStateOf(false) }
    var showAiCallingStudio by remember { mutableStateOf(false) }
    var showLocalArchiveSheet by remember { mutableStateOf(false) }
    var showErp2026Studio by remember { mutableStateOf(false) }
    var showSlideChatDrawer by remember { mutableStateOf(false) }
    val incomingArchiveUri = com.example.LocalIncomingArchiveUri.current
    androidx.compose.runtime.LaunchedEffect(incomingArchiveUri) {
        if (incomingArchiveUri != null) {
            showLocalArchiveSheet = true
        }
    }
    var activeFeedbackEffect by remember { mutableStateOf<com.example.domain.FeedbackEffectSpec?>(null) }
    val hubContext = LocalContext.current
    val hubPrefs = remember(hubContext) { OfflinePrefsStore(hubContext) }
    val orgIdHub = uiState.activeOrgId
    val hubPosts = remember(hubContext, orgIdHub, activeModalTab) { hubPrefs.loadCommunityPosts(orgIdHub) }
    val hubRooms = remember(hubContext, orgIdHub, activeModalTab) { hubPrefs.loadVideoRooms(orgIdHub) }
    val activeRoomsCount = hubRooms.count { it.active }
    val incomingDeskCount = hubPosts.count {
        (it.channel == SuiteCommunityChannel.PARENT_DESK || it.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH) &&
            (it.authorRole.equals("Parent", ignoreCase = true) || it.authorRole.equals("Driver", ignoreCase = true))
    }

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
                    text = if (isHindi) "यूनिवर्सल मैसेंजर, AI, लाइव कॉल व क्विज़ हब" else "Universal Messenger, AI, Live Class & Quiz Hub",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppTheme.colors.primaryAccent
                )
            }
            Text(
                text = if (isHindi) {
                    "WhatsApp ग्रुप चैट, सोशल फ़ीड, ऑडियो व वीडियो कॉल, लाइव क्लास, UPI क्यूआर और ऑफ़िस इनबॉक्स · सक्रिय चैट: $activeRoomsCount · इनबॉक्स: $incomingDeskCount."
                } else {
                    "School & batch groups, Twitter-style social feed, audio/video calls, live classes, UPI QR & Owner controls · Active rooms: $activeRoomsCount · Inbox: $incomingDeskCount."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    label = if (isHindi) "मैसेंजर व फ़ीड" else "Messenger & Feed",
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
                    label = if (isHindi) "कॉल व लाइव क्लास" else "Calls & Live Class",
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
                    label = if (isHindi) "ऑफ़िस इनबॉक्स · $incomingDeskCount" else "Inbox Desk ($incomingDeskCount)",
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
                GlassChip(
                    label = if (isHindi) "ERP टूल्स" else "ERP Studio",
                    selected = false,
                    leadingIcon = Icons.Default.Build,
                    onClick = { activeModalTab = 7 },
                    modifier = Modifier.testTag("suite_hub_erp_studio_chip")
                )
                GlassChip(
                    label = if (isHindi) "स्लाइड चैट" else "Slide Chat",
                    selected = false,
                    leadingIcon = Icons.Default.Forum,
                    onClick = { showSlideChatDrawer = true },
                    modifier = Modifier.testTag("suite_hub_slide_chat_chip")
                )
                GlassChip(
                    label = if (isHindi) "AI पेपर स्टूडियो (A4)" else "AI Paper Studio (A4)",
                    selected = false,
                    leadingIcon = Icons.Default.AutoAwesome,
                    onClick = { showAiPaperStudio = true },
                    modifier = Modifier.testTag("suite_hub_ai_paper_studio_chip")
                )
                GlassChip(
                    label = if (isHindi) "AI कॉलिंग (₹2,000+)" else "AI Calling (₹2,000+)",
                    selected = false,
                    leadingIcon = Icons.Default.VideoCall,
                    onClick = { showAiCallingStudio = true },
                    modifier = Modifier.testTag("suite_hub_ai_calling_chip")
                )
                GlassChip(
                    label = if (isHindi) "3-वर्षीय लोकल बैकअप" else "3-Yr Archive & Editor",
                    selected = false,
                    leadingIcon = Icons.Default.Build,
                    onClick = { showLocalArchiveSheet = true },
                    modifier = Modifier.testTag("suite_hub_local_archive_chip")
                )
                GlassChip(
                    label = if (isHindi) "ERP 2026 (APAAR/HPC)" else "ERP 2026 (APAAR/HPC)",
                    selected = false,
                    leadingIcon = Icons.Default.AutoAwesome,
                    onClick = { showErp2026Studio = true },
                    modifier = Modifier.testTag("suite_hub_erp_2026_chip")
                )
            }
        }
    }

    if (showErp2026Studio) {
        val activeSchool = uiState.schools.firstOrNull { it.id == uiState.filter.schoolId } ?: uiState.schools.firstOrNull()
        val calNow = remember {
            val c = java.util.Calendar.getInstance()
            String.format(
                java.util.Locale.US,
                "%04d-%02d-%02d",
                c.get(java.util.Calendar.YEAR),
                c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH)
            )
        }
        val realTeacherSlots = remember(uiState.teachers, uiState.teacherLeaves, uiState.substitutions, uiState.timetableCells, calNow) {
            com.example.domain.RealDataErpAdapters.buildTeacherAvailabilitySlots(
                teachers = uiState.teachers,
                leaves = uiState.teacherLeaves,
                substitutions = uiState.substitutions,
                timetableCells = uiState.timetableCells,
                isoDate = calNow
            )
        }
        val realRiskAlerts = remember(uiState.allStudents, uiState.studentDocIdByLongId, uiState.studentAttendanceSheets, uiState.feeReceipts) {
            com.example.domain.RealDataErpAdapters.buildStudentRiskAlerts(
                students = uiState.allStudents,
                studentDocIdByLongId = uiState.studentDocIdByLongId,
                attendanceSheets = uiState.studentAttendanceSheets,
                feeReceipts = uiState.feeReceipts,
                nowMs = System.currentTimeMillis()
            )
        }
        val realApaarRows = remember(uiState.allStudents) {
            com.example.domain.RealDataErpAdapters.buildApaarSeedRows(uiState.allStudents)
        }
        IndianErp2026StudioSheet(
            schoolName = activeSchool?.name?.ifBlank { "My School" } ?: "My School",
            sessionLabel = uiState.filter.session.ifBlank { "2026-2027" },
            isHindi = isHindi,
            realTeacherSlots = realTeacherSlots,
            realRiskAlerts = realRiskAlerts,
            realApaarRows = realApaarRows,
            onTriggerEffect = { activeFeedbackEffect = it },
            onDismiss = { showErp2026Studio = false }
        )
    }

    if (showAiPaperStudio) {
        val activeSchool = uiState.schools.firstOrNull { it.id == uiState.filter.schoolId } ?: uiState.schools.firstOrNull()
        AiConnectorAndPaperStudioSheet(
            schoolName = activeSchool?.name?.ifBlank { "My School" } ?: "My School",
            schoolAddress = activeSchool?.address.orEmpty(),
            sessionLabel = uiState.filter.session.ifBlank { "2026-2027" },
            isHindi = isHindi,
            onTriggerEffect = { activeFeedbackEffect = it },
            onDismiss = { showAiPaperStudio = false }
        )
    }

    if (showAiCallingStudio) {
        val activeSchool = uiState.schools.firstOrNull { it.id == uiState.filter.schoolId } ?: uiState.schools.firstOrNull()
        val dueQueue = remember(uiState.feeReceipts) {
            com.example.domain.RealDataErpAdapters.buildAiFeeDueQueue(uiState.feeReceipts)
        }
        AiCallingStudioSheet(
            schoolName = activeSchool?.name?.ifBlank { "My School" } ?: "My School",
            isHindi = isHindi,
            dueQueue = dueQueue,
            onTriggerEffect = { activeFeedbackEffect = it },
            onDismiss = { showAiCallingStudio = false }
        )
    }

    if (showLocalArchiveSheet) {
        val activeSchool = uiState.schools.firstOrNull { it.id == uiState.filter.schoolId } ?: uiState.schools.firstOrNull()
        val archiveSeeds = remember(
            uiState.allStudents,
            uiState.feeReceipts,
            uiState.studentAttendanceSheets,
            uiState.allMarks,
            uiState.gatePasses,
            uiState.activeOrgId
        ) {
            com.example.domain.RealDataErpAdapters.buildLocalArchiveRecords(
                students = uiState.allStudents,
                feeReceipts = uiState.feeReceipts,
                attendanceSheets = uiState.studentAttendanceSheets,
                marks = uiState.allMarks,
                gatePasses = uiState.gatePasses,
                nowMs = System.currentTimeMillis()
            )
        }
        LocalArchive3YrSheet(
            orgId = uiState.activeOrgId,
            schoolName = activeSchool?.name?.ifBlank { "My School" } ?: "My School",
            seedRecords = archiveSeeds,
            incomingFileUri = incomingArchiveUri,
            isHindi = isHindi,
            onTriggerEffect = { activeFeedbackEffect = it },
            onDismiss = { showLocalArchiveSheet = false }
        )
    }

    com.example.ui.designsystem.SlideChatDrawerOverlay(
        visible = showSlideChatDrawer,
        title = if (isHindi) "कैंपस स्लाइड चैट" else "Campus Slide Chat",
        isHindi = isHindi,
        onDismiss = { showSlideChatDrawer = false }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hubPosts.isEmpty()) {
                Text(
                    text = if (isHindi) "अभी कोई संदेश नहीं — 'मैसेंजर व फ़ीड' से बातचीत शुरू करें।" else "No messages yet — open Messenger & Feed to post.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.textSecondary
                )
            } else {
                hubPosts.take(12).forEach { post ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${post.authorName} · ${post.authorRole}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(post.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            GlassButton(
                text = if (isHindi) "पूरा मैसेंजर खोलें" else "Open Full Messenger",
                onClick = {
                    showSlideChatDrawer = false
                    activeModalTab = 0
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    com.example.ui.designsystem.FeedbackBurstOverlay(
        effect = activeFeedbackEffect,
        isHindi = isHindi,
        onFinished = { activeFeedbackEffect = null }
    )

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
    var isSyncing by remember { mutableStateOf(false) }
    var lastSyncError by remember { mutableStateOf<String?>(null) }
    var syncNonce by remember { mutableIntStateOf(0) }

    var selectedChannel by remember { mutableStateOf(SuiteCommunityChannel.CAMPUS_ANNOUNCEMENTS) }
    var newMessageText by remember { mutableStateOf("") }
    val schoolClassesForHub = remember(uiState.schoolClasses, uiState.activeSchool.id) {
        uiState.schoolClasses.filter { it.schoolId == uiState.activeSchool.id }
    }
    val homeKpiSnapshot = remember(uiState) { uiState.buildHomeDailyWorkSnapshot().kpi }
    var selectedGroupTag by remember {
        mutableStateOf(
            schoolClassesForHub.firstOrNull()?.name ?: "General"
        )
    }
    var replyTargetAuthor by remember { mutableStateOf("") }
    var selectedSocialHashtag by remember { mutableStateOf("") }

    var aiQuery by remember { mutableStateOf("") }
    var aiReply by remember {
        mutableStateOf(
            LocalSchoolAiAssistant.answerQuery(
                query = "",
                environment = env,
                schoolName = schoolName,
                studentCount = uiState.allStudents.count { it.schoolId == uiState.activeSchool.id },
                classCount = schoolClassesForHub.size,
                receiptCount = uiState.feeReceipts.size,
                pendingDuesRupees = homeKpiSnapshot.totalDuesRs
            )
        )
    }

    var callMode by remember { mutableStateOf(SuiteCallMode.VIDEO_CALL) }
    var videoTopic by remember { mutableStateOf("PTM & Live Class") }
    var videoTargetRole by remember { mutableStateOf("ALL") }
    var generatedRoom by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showHubUpiModal by remember { mutableStateOf(false) }
    var selectedQrStudentIdx by remember { mutableIntStateOf(0) }

    var toolKind by remember { mutableStateOf(SuiteStudyResourceKind.STUDY_CARD) }
    var toolAudience by remember { mutableStateOf(SuiteTargetAudience.PARENT) }
    var toolTitle by remember { mutableStateOf("") }
    var toolSubjectOrRoute by remember { mutableStateOf(selectedGroupTag) }
    var toolBody by remember { mutableStateOf("") }
    var toolOptionsRaw by remember { mutableStateOf("") }
    var toolAudienceFilter by remember { mutableStateOf<SuiteTargetAudience?>(null) }
    var inboxFilter by remember { mutableIntStateOf(0) }
    var inboxSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(orgId, uiState.isOnline, syncNonce) {
        if (orgId.isNotBlank() && uiState.isOnline) {
            isSyncing = true
            lastSyncError = null
            var syncedAny = false
            var firstErr: String? = null
            liveSyncRepo.fetchSuitePolicy(orgId).onSuccess { remotePolicy ->
                policy = remotePolicy
                offlinePrefs.saveOwnerSuiteControlPolicy(orgId, remotePolicy)
                appearanceController?.setUiPattern(remotePolicy.uiPattern)
                syncedAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            liveSyncRepo.fetchCommunityPosts(orgId, policy.allowCrossSchoolNetwork).onSuccess { remotePosts ->
                posts = remotePosts
                offlinePrefs.saveCommunityPosts(orgId, remotePosts)
                syncedAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            liveSyncRepo.fetchStudyResources(orgId).onSuccess { remoteRes ->
                studyResources = remoteRes
                offlinePrefs.saveStudyResources(orgId, remoteRes)
                syncedAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            liveSyncRepo.fetchVideoRooms(orgId).onSuccess { remoteRooms ->
                videoRooms = remoteRooms
                offlinePrefs.saveVideoRooms(orgId, remoteRooms)
                syncedAny = true
            }.onFailure { if (firstErr == null) firstErr = it.message }
            cloudSyncedLabel = syncedAny
            if (!syncedAny && firstErr != null) {
                lastSyncError = firstErr
            }
            isSyncing = false
        }
    }

    val tabLabels = if (isHindi) {
        listOf(
            "मैसेंजर", "AI सहायक", "कॉल व क्लास", "UPI व QR", "स्वामी नियंत्रण", "सूट टूल्स", "इनबॉक्स डेस्क", "ERP स्टूडियो"
        )
    } else {
        listOf(
            "Messenger", "AI Helper", "Calls & Live Class", "Pay & QR", "Owner Access", "Suite Tools", "Inbox Desk", "ERP Studio"
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = tabLabels.getOrElse(selectedTab) { if (isHindi) "सूट हब" else "Suite Hub" },
        confirmLabel = if (isHindi) "बंद करें" else "Done",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(
                    label = when {
                        !uiState.isOnline -> if (isHindi) "ऑफ़लाइन मोड" else "Offline Cache"
                        isSyncing -> if (isHindi) "सिंक हो रहा है..." else "Syncing..."
                        cloudSyncedLabel -> if (isHindi) "क्लाउड सिंक पूर्ण" else "Cloud Synced"
                        else -> if (isHindi) "स्थानीय डेटा" else "Local Cache"
                    },
                    tone = when {
                        !uiState.isOnline -> StatusTone.WARNING
                        cloudSyncedLabel -> StatusTone.SUCCESS
                        else -> StatusTone.INFO
                    }
                )
                IconButton(
                    onClick = { if (uiState.isOnline && !isSyncing) syncNonce += 1 },
                    enabled = uiState.isOnline && !isSyncing,
                    modifier = Modifier.testTag("suite_hub_sync_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = if (isHindi) "क्लाउड डेटा रिफ़्रेश करें" else "Refresh cloud sync"
                    )
                }
            }
            if (isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (!uiState.isOnline || lastSyncError != null) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    message = if (!uiState.isOnline) {
                        if (isHindi) "इंटरनेट बंद है — स्थानीय डेटा दिख रहा है। बदलाव ऑनलाइन होने पर सिंक होंगे।" else "Offline — showing cached local data. Reconnect to sync updates."
                    } else {
                        if (isHindi) "सिंक त्रुटि: ${lastSyncError.orEmpty()}" else "Sync notice: ${lastSyncError.orEmpty()}"
                    }
                )
            }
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

                    val groupTagChoices = remember(schoolClassesForHub) {
                        buildList {
                            add("General")
                            add("DM:AllParents")
                            add("DM:Drivers")
                            schoolClassesForHub.take(6).forEach { add(it.name) }
                        }.distinct()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        groupTagChoices.forEach { tag ->
                            GlassChip(
                                label = tag,
                                selected = selectedGroupTag == tag,
                                onClick = { selectedGroupTag = tag }
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VideoCallRoomPlanner.socialHashtags.forEach { hash ->
                            GlassChip(
                                label = hash,
                                selected = selectedSocialHashtag == hash,
                                onClick = {
                                    selectedSocialHashtag = if (selectedSocialHashtag == hash) "" else hash
                                }
                            )
                        }
                    }

                    val channelPosts = posts
                        .filter { it.channel == selectedChannel }
                        .filter {
                            selectedSocialHashtag.isBlank() ||
                                it.message.contains(selectedSocialHashtag, ignoreCase = true) ||
                                it.groupTag.contains(selectedSocialHashtag, ignoreCase = true)
                        }
                        .sortedByDescending { it.createdAtMs }
                    channelPosts.take(8).forEach { post ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${post.authorName} · ${post.authorRole} (${post.groupTag})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppTheme.colors.primaryAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(text = post.message, style = MaterialTheme.typography.bodySmall)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    GlassChip(
                                        label = if (isHindi) "जवाब" else "Reply",
                                        selected = false,
                                        onClick = {
                                            replyTargetAuthor = post.authorName
                                            if (!newMessageText.startsWith("@")) {
                                                newMessageText = "@${post.authorName} "
                                            }
                                        }
                                    )
                                    GlassChip(
                                        label = "${post.likesCount}",
                                        selected = false,
                                        leadingIcon = Icons.Default.ThumbUp,
                                        onClick = {
                                            val updated = posts.map {
                                                if (it.id == post.id) it.copy(likesCount = it.likesCount + 1) else it
                                            }
                                            posts = updated
                                            offlinePrefs.saveCommunityPosts(orgId, updated)
                                            coroutineScope.launch {
                                                liveSyncRepo.likeCommunityPost(orgId, post.id, post.isCrossSchool)
                                            }
                                        }
                                    )
                                    if (uiState.isOwner || uiState.isAdmin) {
                                        IconButton(onClick = {
                                            val remaining = posts.filterNot { it.id == post.id }
                                            posts = remaining
                                            offlinePrefs.saveCommunityPosts(orgId, remaining)
                                            coroutineScope.launch {
                                                liveSyncRepo.deleteCommunityPost(orgId, post.id, post.isCrossSchool)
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

                    val canPostHere = uiState.isOwner || policy.allowTeachersCommunityPost
                    if (canPostHere) {
                        if (selectedChannel == SuiteCommunityChannel.PARENT_DESK ||
                            selectedChannel == SuiteCommunityChannel.TRANSPORT_DISPATCH
                        ) {
                            val quickReplies = if (selectedChannel == SuiteCommunityChannel.PARENT_DESK) {
                                listOf("[Noted by Office] Noted", "[Approved] Request approved", "[Fee Desk Updated] Ledger checked", "[Reviewing] Kindly visit campus desk")
                            } else {
                                listOf("[Noted by Desk] Received", "[Parents Notified] Alert shared", "[Reviewing] Check vehicle log", "[Backup Dispatched] Alternate van sent")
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
                            onValueChange = { newMessageText = it.take(700) },
                            label = "Post to ${selectedChannel.titleEn} ($selectedGroupTag)",
                            singleLine = false,
                            maxLines = 2
                        )
                        GlassButton(
                            text = if (isHindi) "संदेश भेजें" else "Send Message",
                            leadingIcon = Icons.AutoMirrored.Filled.Send,
                            onClick = {
                                if (newMessageText.isNotBlank()) {
                                    val tagSuffix = selectedSocialHashtag.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                                    val added = SuiteCommunityPost(
                                        id = UUID.randomUUID().toString().take(8),
                                        channel = selectedChannel,
                                        groupTag = selectedGroupTag,
                                        authorName = uiState.accessProfile?.role?.name ?: "OWNER",
                                        authorRole = if (uiState.isOwner) "Owner" else "Staff",
                                        message = (newMessageText.trim() + tagSuffix).take(780),
                                        isCrossSchool = selectedChannel == SuiteCommunityChannel.CROSS_SCHOOL_NETWORK,
                                        createdAtMs = System.currentTimeMillis()
                                    )
                                    val updated = listOf(added) + posts
                                    posts = updated
                                    offlinePrefs.saveCommunityPosts(orgId, updated)
                                    newMessageText = ""
                                    replyTargetAuthor = ""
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
                                classCount = schoolClassesForHub.size,
                                receiptCount = uiState.feeReceipts.size,
                                pendingDuesRupees = homeKpiSnapshot.totalDuesRs
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusMessageBox(tone = StatusMessageTone.INFO, message = aiReply)
                }

                2 -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SuiteCallMode.entries.forEach { cm ->
                            GlassChip(
                                label = if (isHindi) cm.labelHi else cm.labelEn,
                                selected = callMode == cm,
                                onClick = { callMode = cm }
                            )
                        }
                    }
                    GlassTextField(
                        value = videoTopic,
                        onValueChange = { videoTopic = it.take(40) },
                        label = "Room / Batch / Audio / Live Class Topic",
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
                        text = if (isHindi) "लाइव कॉल या क्लास शुरू करें" else "Launch ${callMode.labelEn} Room",
                        leadingIcon = Icons.Default.VideoCall,
                        onClick = {
                            val (typedTopic, roomCode, cleanUrl) = VideoCallRoomPlanner.buildTypedRoom(
                                orgCode = uiState.activeOrg?.code ?: "CAMPUS",
                                mode = callMode,
                                rawTopic = videoTopic
                            )
                            val launchUrl = VideoCallRoomPlanner.resolveLaunchUri(cleanUrl, typedTopic)
                            generatedRoom = roomCode to launchUrl
                            val localRoom = SuiteVideoRoomRecord(
                                id = roomCode,
                                topic = typedTopic,
                                roomCode = roomCode,
                                joinUrl = cleanUrl,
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
                                    topic = typedTopic,
                                    targetRole = videoTargetRole,
                                    actorName = actorName
                                ).onSuccess {
                                    cloudSyncedLabel = true
                                    feedback.showSuccess("${callMode.labelEn} room synced live to $videoTargetRole apps")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    generatedRoom?.let { (roomCode, url) ->
                        StatusMessageBox(
                            tone = StatusMessageTone.SUCCESS,
                            message = "Room $roomCode live for $videoTargetRole! Parent Call/Class Access: ${if (policy.allowParentVideoPtm) "Enabled" else "Owner Restricted"}"
                        )
                        GlassButton(
                            text = "Join ${callMode.labelEn} in Browser",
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
                            text = "Active & Recent Sessions (${videoRooms.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        videoRooms.take(5).forEach { r ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${r.topic} · ${r.targetRole} · ${if (r.active) "LIVE" else "Ended"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(text = r.roomCode, style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.textSecondary)
                                    if (r.active) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            GlassChip(
                                                label = "Join",
                                                selected = true,
                                                onClick = {
                                                    val targetUri = VideoCallRoomPlanner.resolveLaunchUri(r.joinUrl, r.topic)
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUri)))
                                                    }.onFailure {
                                                        feedback.showError("No browser installed")
                                                    }
                                                }
                                            )
                                            if (uiState.isOwner || uiState.isAdmin) {
                                                GlassChip(
                                                    label = "End",
                                                    selected = false,
                                                    onClick = {
                                                        val next = videoRooms.map { if (it.id == r.id) it.copy(active = false) else it }
                                                        videoRooms = next
                                                        offlinePrefs.saveVideoRooms(orgId, next)
                                                        coroutineScope.launch {
                                                            liveSyncRepo.deactivateVideoRoom(orgId, r.id)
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

                3 -> {
                    val upi = offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId)
                    val slipDesign = offlinePrefs.loadFeeSlipDesignSettings(orgId, schoolDocId)
                    val activeStudents = remember(uiState.sessionStudents) { uiState.sessionStudents.take(5) }
                    val pickedStudent = activeStudents.getOrNull(selectedQrStudentIdx)
                    val sampleAmount = if (homeKpiSnapshot.totalDuesRs > 0) homeKpiSnapshot.totalDuesRs.coerceAtMost(50000) else 1500
                    StatusMessageBox(
                        tone = if (upi.isValidForQr) StatusMessageTone.SUCCESS else StatusMessageTone.INFO,
                        message = if (upi.isValidForQr) {
                            "UPI Checkout Active: ${upi.normalizedVpa} · Template: ${slipDesign.template.labelEn} · Pending School Dues: Rs. ${homeKpiSnapshot.totalDuesRs} (${homeKpiSnapshot.studentsWithDuesCount} students)."
                        } else {
                            "Configure your School UPI VPA below or under Settings -> Fees to activate live UPI QR slips (Pending Dues: Rs. ${homeKpiSnapshot.totalDuesRs})."
                        }
                    )
                    if (activeStudents.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            activeStudents.forEachIndexed { idx, stu ->
                                GlassChip(
                                    label = "${stu.name.take(14)} (${stu.admNo})",
                                    selected = selectedQrStudentIdx == idx,
                                    onClick = { selectedQrStudentIdx = idx }
                                )
                            }
                        }
                    }
                    if (upi.isValidForQr) {
                        val qrPayloadUri = UpiPaymentEngine.buildUpiPayUri(
                            config = upi,
                            amountRupees = sampleAmount,
                            schoolNameFallback = schoolName,
                            studentAdmNo = pickedStudent?.admNo ?: "CAMPUS"
                        ).orEmpty()
                        val qrMatrix = remember(qrPayloadUri) {
                            if (qrPayloadUri.isNotBlank()) CompactQrEncoder.encodeText(qrPayloadUri) else null
                        }
                        if (qrMatrix != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                QrCodeCanvasBox(matrix = qrMatrix, boxSize = 156.dp)
                            }
                        }
                    }
                    GlassButton(
                        text = if (isHindi) "UPI क्यूआर सेटअप व पेमेंट कार्ड खोलें" else "Configure & Share Interactive UPI QR",
                        leadingIcon = Icons.Default.QrCode2,
                        onClick = { showHubUpiModal = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                4 -> {
                    val persistPolicy: (OwnerSuiteControlPolicy, Boolean) -> Unit = { updatedPolicy, notify ->
                        policy = updatedPolicy
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, updatedPolicy)
                        coroutineScope.launch {
                            liveSyncRepo.saveSuitePolicy(orgId, updatedPolicy, actorName)
                                .onSuccess {
                                    cloudSyncedLabel = true
                                    if (notify) {
                                        feedback.showSuccess(
                                            if (isHindi) "नीतियाँ मेन, अभिभावक व ट्रांसपोर्ट पर सिंक हुईं।" else "Owner policy synced across Main, Parent & Transport."
                                        )
                                    }
                                }
                                .onFailure { err ->
                                    feedback.showError(
                                        if (isHindi) "नीति सिंक विफल: ${err.message ?: "ऑफ़लाइन"}" else "Policy sync failed: ${err.message ?: "Offline"}"
                                    )
                                }
                        }
                    }
                    Text(
                        text = if (isHindi) {
                            "शिक्षक, अभिभावक व ट्रांसपोर्ट के लिए क्रॉस-ऐप सुविधाएँ नियंत्रित करें:"
                        } else {
                            "Configure cross-app feature access for Teachers, Parents & Transport:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    OwnerPolicyToggleRow(
                        if (isHindi) "शिक्षक कम्युनिटी में पोस्ट कर सकते हैं" else "Teachers can post in Community",
                        policy.allowTeachersCommunityPost
                    ) {
                        persistPolicy(policy.copy(allowTeachersCommunityPost = it), false)
                    }
                    OwnerPolicyToggleRow(
                        if (isHindi) "क्रॉस-स्कूल शिक्षक फ़ोरम" else "Cross-School Educators Forum",
                        policy.allowCrossSchoolNetwork
                    ) {
                        persistPolicy(policy.copy(allowCrossSchoolNetwork = it), false)
                    }
                    OwnerPolicyToggleRow(
                        if (isHindi) "अभिभावक ऐप: वीडियो PTM" else "Parent App: Video PTM Access",
                        policy.allowParentVideoPtm
                    ) {
                        persistPolicy(policy.copy(allowParentVideoPtm = it), false)
                    }
                    OwnerPolicyToggleRow(
                        if (isHindi) "अभिभावक ऐप: ऑनलाइन फ़ीस QR" else "Parent App: Online Fee QR & Checkout",
                        policy.allowParentOnlineFeeGateway
                    ) {
                        persistPolicy(policy.copy(allowParentOnlineFeeGateway = it), false)
                    }
                    OwnerPolicyToggleRow(
                        if (isHindi) "अभिभावक ऐप: शतरंज व विकि" else "Parent App: Offline Chess & Child Wiki",
                        policy.allowParentOfflineChess
                    ) {
                        persistPolicy(policy.copy(allowParentOfflineChess = it, allowParentChildWiki = it), false)
                    }
                    OwnerPolicyToggleRow(
                        if (isHindi) "सूट टूल्स: फ़्लैशकार्ड, क्विज़ व चेकलिस्ट" else "Suite Tools: Study Flashcards, Quizzes & Route Checklists",
                        policy.studyToolsEnabled
                    ) {
                        persistPolicy(policy.copy(studyToolsEnabled = it), false)
                    }
                    OwnerPolicyToggleRow(
                        if (isHindi) "ट्रांसपोर्ट ऐप: डिस्पैच चैट व गेम" else "Transport App: Dispatch Chat & Route Game",
                        policy.allowTransportCommunityChat
                    ) {
                        persistPolicy(policy.copy(allowTransportCommunityChat = it, allowTransportOfflineGame = it), false)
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
                                    persistPolicy(policy.copy(uiPattern = pattern), false)
                                }
                            )
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isHindi) policy.uiPattern.labelHi else policy.uiPattern.labelEn,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = AppTheme.colors.primaryAccent
                            )
                            Text(
                                text = if (isHindi) policy.uiPattern.subtitleHi else policy.uiPattern.subtitleEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppTheme.colors.textSecondary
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
                        onClick = { persistPolicy(policy, true) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusChip(
                        label = if (cloudSyncedLabel) {
                            if (isHindi) "लाइव Firestore सिंक सक्रिय" else "Live Firestore Sync Active"
                        } else {
                            if (isHindi) "स्थानीय रूप से सहेजा गया · ऑनलाइन होने पर सिंक होगा" else "Saved locally · Syncs automatically online"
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
                        GlassChip(
                            label = if (isHindi) "लाइव परीक्षा सूचना" else "Live Exam Draft",
                            selected = false,
                            onClick = {
                                val examTitles = uiState.examSchedules
                                    .filter { it.schoolId.toString() == uiState.activeSchool.id.toString() }
                                    .map { it.title }
                                val (tTitle, tSubj, tBody) = VideoCallRoomPlanner.buildExamScheduleCircularDraft(env, schoolName, examTitles)
                                toolKind = SuiteStudyResourceKind.STUDY_CARD
                                toolAudience = SuiteTargetAudience.PARENT
                                toolTitle = tTitle
                                toolSubjectOrRoute = tSubj
                                toolBody = tBody
                                toolOptionsRaw = ""
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "लाइव बकाया सूचना" else "Live Fee Draft",
                            selected = false,
                            onClick = {
                                val vpa = offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId).normalizedVpa
                                val (tTitle, tSubj, tBody) = VideoCallRoomPlanner.buildFeeReminderCircularDraft(
                                    schoolName = schoolName,
                                    totalDuesRs = homeKpiSnapshot.totalDuesRs,
                                    studentsWithDues = homeKpiSnapshot.studentsWithDuesCount,
                                    upiVpa = vpa
                                )
                                toolKind = SuiteStudyResourceKind.STUDY_CARD
                                toolAudience = SuiteTargetAudience.PARENT
                                toolTitle = tTitle
                                toolSubjectOrRoute = tSubj
                                toolBody = tBody
                                toolOptionsRaw = ""
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "दस्तावेज़ जाँच" else "Docs Checklist",
                            selected = false,
                            onClick = {
                                val (tTitle, tSubj, tBody) = VideoCallRoomPlanner.buildDocumentChecklistCircularDraft(env, schoolName)
                                toolKind = SuiteStudyResourceKind.STUDY_CARD
                                toolAudience = SuiteTargetAudience.PARENT
                                toolTitle = tTitle
                                toolSubjectOrRoute = tSubj
                                toolBody = tBody
                                toolOptionsRaw = ""
                            }
                        )
                        GlassChip(
                            label = if (isHindi) "लाइव बस रूट" else "Live Bus Routes",
                            selected = false,
                            onClick = {
                                val routeLabels = uiState.transportRoutes
                                    .filter { it.schoolId.toString() == uiState.activeSchool.id.toString() && it.active }
                                    .map { "${it.routeName} (${it.vehicleNumber.ifBlank { "Bus" }})" }
                                val (tTitle, tSubj, tBody) = VideoCallRoomPlanner.buildRouteChecklistCircularDraft(routeLabels)
                                toolKind = SuiteStudyResourceKind.ROUTE_CHECKLIST
                                toolAudience = SuiteTargetAudience.TRANSPORT
                                toolTitle = tTitle
                                toolSubjectOrRoute = tSubj
                                toolBody = tBody
                                toolOptionsRaw = ""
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
                        onValueChange = { toolBody = it.take(900) },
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
                                    liveSyncRepo.publishStudyResource(orgId, created)
                                        .onSuccess {
                                            cloudSyncedLabel = true
                                            val audLabelHi = when (targetAudience) {
                                                SuiteTargetAudience.ALL -> "सभी ऐप्स"
                                                SuiteTargetAudience.PARENT -> "अभिभावक ऐप"
                                                SuiteTargetAudience.TRANSPORT -> "ट्रांसपोर्ट ऐप"
                                            }
                                            feedback.showSuccess(
                                                if (isHindi) "$audLabelHi पर प्रकाशित किया गया!" else "Published to ${targetAudience.labelEn}!"
                                            )
                                        }
                                        .onFailure { err ->
                                            feedback.showError(
                                                if (isHindi) "क्लाउड प्रकाशन विफल: ${err.message ?: "ऑफ़लाइन"}" else "Cloud publish failed: ${err.message ?: "Offline"}"
                                            )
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
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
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

                6 -> {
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
                    val q = inboxSearchQuery.trim()
                    val matchesInboxQuery: (SuiteCommunityPost) -> Boolean = { p ->
                        q.isBlank() || p.message.contains(q, ignoreCase = true) ||
                            p.authorName.contains(q, ignoreCase = true) ||
                            p.groupTag.contains(q, ignoreCase = true)
                    }
                    val parentPosts = posts.filter {
                        it.channel == SuiteCommunityChannel.PARENT_DESK && isIncomingSender(it) && matchesInboxQuery(it)
                    }
                    val driverPosts = posts.filter {
                        it.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH && isIncomingSender(it) && matchesInboxQuery(it)
                    }
                    val allDeskPosts = (parentPosts + driverPosts).sortedByDescending { it.createdAtMs }
                    val repliedDeskCount = allDeskPosts.count { matchedRepliesByPostId[it.id]?.isNotEmpty() == true }
                    val resolutionRatio = if (allDeskPosts.isNotEmpty()) {
                        (repliedDeskCount.toFloat() / allDeskPosts.size.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val shownInboxPosts = when (inboxFilter) {
                        1 -> parentPosts.sortedByDescending { it.createdAtMs }
                        2 -> driverPosts.sortedByDescending { it.createdAtMs }
                        else -> allDeskPosts
                    }
                    GlassTextField(
                        value = inboxSearchQuery,
                        onValueChange = { inboxSearchQuery = it.take(40) },
                        label = if (isHindi) "इनबॉक्स खोजें (नाम / संदेश / बैच)" else "Search inbox (author / message / tag)",
                        modifier = Modifier.fillMaxWidth()
                    )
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
                    if (allDeskPosts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isHindi) {
                                    "निपटान प्रगति: $repliedDeskCount / ${allDeskPosts.size} उत्तरित"
                                } else {
                                    "Office Resolution: $repliedDeskCount / ${allDeskPosts.size} replied"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { resolutionRatio },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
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
                        val matchedReplies = matchedRepliesByPostId[post.id].orEmpty()
                        val hasOfficeReply = matchedReplies.isNotEmpty()
                        val incomingRef = remember(post.message, post.id) {
                            SuiteErpInsightsEngine.refPattern
                                .find(post.message)?.groupValues?.getOrNull(1)
                                ?: post.id.take(8)
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${post.authorName} · ${post.channel.titleEn} · ${post.groupTag}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppTheme.colors.primaryAccent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    )
                                    StatusChip(
                                        label = if (hasOfficeReply) {
                                            if (isHindi) "उत्तरित" else "Replied ✓"
                                        } else {
                                            if (isHindi) "लंबित" else "Pending"
                                        },
                                        tone = if (hasOfficeReply) StatusTone.SUCCESS else StatusTone.WARNING
                                    )
                                }
                                Text(text = post.message, style = MaterialTheme.typography.bodySmall)
                                matchedReplies.lastOrNull()?.let { latestReply ->
                                    Text(
                                        text = "${latestReply.authorName}: ${latestReply.message}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppTheme.colors.positiveAmount
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val actions = if (isParentPost) {
                                        listOf("Approved", "Declined", "Reviewing", "Fee Desk Checked", "Fee Follow-Up")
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
                                                    message = "[$replyStatus] [Ref:$incomingRef] Re: ${post.message.take(60)}",
                                                    likesCount = 1,
                                                    isCrossSchool = false,
                                                    createdAtLabel = "Just now",
                                                    createdAtMs = System.currentTimeMillis()
                                                )
                                                val nextPosts = listOf(officeReply) + posts
                                                posts = nextPosts
                                                offlinePrefs.saveCommunityPosts(orgId, nextPosts)
                                                coroutineScope.launch {
                                                    liveSyncRepo.publishCommunityPost(orgId, schoolName, officeReply)
                                                        .onSuccess {
                                                            feedback.showSuccess(
                                                                if (isHindi) "कार्यालय उत्तर ($replyStatus) सिंक हुआ!" else "Office reply ($replyStatus) synced!"
                                                            )
                                                        }
                                                        .onFailure { err ->
                                                            feedback.showError(
                                                                if (isHindi) "उत्तर सिंक विफल: ${err.message ?: "ऑफ़लाइन"}" else "Reply sync failed: ${err.message ?: "Offline"}"
                                                            )
                                                        }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    SuiteErpCommandStudioTab(
                        uiState = uiState,
                        env = env,
                        orgId = orgId,
                        schoolDocId = schoolDocId,
                        schoolName = schoolName,
                        actorName = actorName,
                        offlinePrefs = offlinePrefs,
                        liveSyncRepo = liveSyncRepo,
                        coroutineScope = coroutineScope,
                        existingResources = studyResources,
                        onResourcesUpdated = { studyResources = it },
                        livePosts = posts,
                        isHindi = isHindi,
                    )
                }
            }
        }
    }

    if (showHubUpiModal) {
        val activeStu = uiState.sessionStudents.getOrNull(selectedQrStudentIdx)
        SchoolUpiPaymentDialog(
            orgId = orgId,
            schoolDocId = schoolDocId,
            schoolName = schoolName,
            offlinePrefs = offlinePrefs,
            studentName = activeStu?.name.orEmpty(),
            studentAdmNo = activeStu?.admNo.orEmpty(),
            amountRupees = homeKpiSnapshot.totalDuesRs.coerceAtLeast(0),
            canConfigureUpi = uiState.isOwner || uiState.isAdmin,
            isHindi = isHindi,
            onDismiss = { showHubUpiModal = false }
        )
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
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
