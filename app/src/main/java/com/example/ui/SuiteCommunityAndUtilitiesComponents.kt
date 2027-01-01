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
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalAppearanceController
import com.example.util.CompactQrEncoder
import java.util.UUID
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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
                    text = suiteUiStr(isHindi, "यूनिवर्सल मैसेंजर, AI व लाइव कॉल हब", "Universal Messenger, AI & Live Class Hub"),
                    style = MaterialTheme.typography.titleSmall,
                    color = AppTheme.colors.primaryAccent
                )
            }
            Text(
                text = suiteUiFmt(isHindi, "WhatsApp ग्रुप चैट, सोशल फ़ीड, ऑडियो व वीडियो कॉल, लाइव क्लास, UPI क्यूआर और ऑफ़िस इनबॉक्स · सक्रिय चैट: {0} · इनबॉक्स: {1}.", "School & batch groups, Twitter-style social feed, audio/video calls, live classes, UPI QR & Owner controls · Active rooms: {0} · Inbox: {1}.", activeRoomsCount, incomingDeskCount),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary
            )

            var showMoreTools by remember { mutableStateOf(false) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    label = suiteUiStr(isHindi, "मैसेंजर व फ़ीड", "Messenger & Feed"),
                    selected = false,
                    leadingIcon = Icons.Default.Forum,
                    onClick = { activeModalTab = 0 },
                    modifier = Modifier.testTag("suite_hub_chat_chip")
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "AI सहायक", "AI Helper"),
                    selected = false,
                    leadingIcon = Icons.Default.AutoAwesome,
                    onClick = { activeModalTab = 1 },
                    modifier = Modifier.testTag("suite_hub_ai_chip")
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "कॉल व लाइव क्लास", "Calls & Live Class"),
                    selected = false,
                    leadingIcon = Icons.Default.VideoCall,
                    onClick = { activeModalTab = 2 },
                    modifier = Modifier.testTag("suite_hub_video_chip")
                )
                if (uiState.canViewFees) {
                    GlassChip(
                        label = suiteUiStr(isHindi, "ऑनलाइन फ़ीस QR", "Online Pay & QR"),
                        selected = false,
                        leadingIcon = Icons.Default.Payments,
                        onClick = { activeModalTab = 3 },
                        modifier = Modifier.testTag("suite_hub_pay_chip")
                    )
                }
                GlassChip(
                    label = suiteUiFmt(isHindi, "ऑफ़िस इनबॉक्स · {0}", "Inbox Desk ({0})", incomingDeskCount),
                    selected = false,
                    leadingIcon = Icons.Default.Forum,
                    onClick = { activeModalTab = 6 },
                    modifier = Modifier.testTag("suite_hub_inbox_chip")
                )
                if (uiState.isOwner) {
                    GlassChip(
                        label = suiteUiStr(isHindi, "स्वामी नियंत्रण", "Owner Access"),
                        selected = false,
                        leadingIcon = Icons.Default.AdminPanelSettings,
                        onClick = { activeModalTab = 4 },
                        modifier = Modifier.testTag("suite_hub_owner_chip")
                    )
                }
                GlassChip(
                    label = if (showMoreTools) {
                        suiteUiStr(isHindi, "कम टूल दिखाएँ", "Fewer tools")
                    } else {
                        suiteUiStr(isHindi, "और टूल", "More tools")
                    },
                    selected = showMoreTools,
                    leadingIcon = Icons.Default.Build,
                    onClick = { showMoreTools = !showMoreTools },
                    modifier = Modifier.testTag("suite_hub_more_tools_chip")
                )
                if (showMoreTools) {
                    GlassChip(
                        label = suiteUiStr(isHindi, "स्टडी व रूट टूल", "Suite Tools"),
                        selected = false,
                        leadingIcon = Icons.Default.Build,
                        onClick = { activeModalTab = 5 },
                        modifier = Modifier.testTag("suite_hub_tools_chip")
                    )
                    GlassChip(
                        label = suiteUiStr(isHindi, "AI पेपर स्टूडियो (A4)", "AI Paper Studio (A4)"),
                        selected = false,
                        leadingIcon = Icons.Default.AutoAwesome,
                        onClick = { showAiPaperStudio = true },
                        modifier = Modifier.testTag("suite_hub_ai_paper_studio_chip")
                    )
                    if (uiState.isOwner || uiState.isAdmin) {
                        GlassChip(
                            label = suiteUiStr(isHindi, "ERP टूल्स", "ERP Studio"),
                            selected = false,
                            leadingIcon = Icons.Default.Build,
                            onClick = { activeModalTab = 7 },
                            modifier = Modifier.testTag("suite_hub_erp_studio_chip")
                        )
                        GlassChip(
                            label = suiteUiStr(isHindi, "3-वर्षीय लोकल बैकअप", "3-Yr Archive & Editor"),
                            selected = false,
                            leadingIcon = Icons.Default.Build,
                            onClick = { showLocalArchiveSheet = true },
                            modifier = Modifier.testTag("suite_hub_local_archive_chip")
                        )
                        GlassChip(
                            label = suiteUiStr(isHindi, "ERP 2026 (APAAR/HPC)", "ERP 2026 (APAAR/HPC)"),
                            selected = false,
                            leadingIcon = Icons.Default.AutoAwesome,
                            onClick = { showErp2026Studio = true },
                            modifier = Modifier.testTag("suite_hub_erp_2026_chip")
                        )
                    }
                }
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
        title = suiteUiStr(isHindi, "कैंपस स्लाइड चैट", "Campus Slide Chat"),
        isHindi = isHindi,
        onDismiss = { showSlideChatDrawer = false }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hubPosts.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "अभी कोई संदेश नहीं — 'मैसेंजर व फ़ीड' से बातचीत शुरू करें।", "No messages yet — open Messenger & Feed to post."),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.textSecondary
                )
            } else {
                hubPosts.take(12).forEach { post ->
                    GlassSurface(
                        intensity = GlassIntensity.Subtle,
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
                text = suiteUiStr(isHindi, "पूरा मैसेंजर खोलें", "Open Full Messenger"),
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
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }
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
        title = tabLabels.getOrElse(selectedTab) { suiteUiStr(isHindi, "सूट हब", "Suite Hub") },
        confirmLabel = suiteUiStr(isHindi, "बंद करें", "Done"),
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
                        !uiState.isOnline -> suiteUiStr(isHindi, "ऑफ़लाइन मोड", "Offline Cache")
                        isSyncing -> suiteUiStr(isHindi, "सिंक हो रहा है...", "Syncing...")
                        cloudSyncedLabel -> suiteUiStr(isHindi, "क्लाउड सिंक पूर्ण", "Cloud Synced")
                        else -> suiteUiStr(isHindi, "स्थानीय डेटा", "Local Cache")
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
                        contentDescription = suiteUiStr(isHindi, "क्लाउड डेटा रिफ़्रेश करें", "Refresh cloud sync")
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
                        suiteUiStr(isHindi, "इंटरनेट बंद है — स्थानीय डेटा दिख रहा है। बदलाव ऑनलाइन होने पर सिंक होंगे।", "Offline — showing cached local data. Reconnect to sync updates.")
                    } else {
                        suiteUiFmt(isHindi, "सिंक त्रुटि: {0}", "Sync notice: {0}", lastSyncError.orEmpty())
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
                                label = suiteUiStr(isHindi, ch.titleHi, ch.titleEn),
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
                        GlassSurface(
                            intensity = GlassIntensity.Subtle,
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
                                        label = suiteUiStr(isHindi, "जवाब", "Reply"),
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
                                                contentDescription = suiteUiStr(isHindi, "हटाएँ", "Delete")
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
                            label = suiteUiFmt(
                                isHindi,
                                "{0} ({1}) में पोस्ट करें",
                                "Post to {0} ({1})",
                                suiteUiStr(isHindi, selectedChannel.titleHi, selectedChannel.titleEn),
                                selectedGroupTag
                            ),
                            singleLine = false,
                            maxLines = 2
                        )
                        GlassButton(
                            text = suiteUiStr(isHindi, "संदेश भेजें", "Send Message"),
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
                            message = suiteUiStr(
                                isHindi,
                                "सामुदायिक चैनलों में पोस्ट करना वर्तमान में स्कूल मालिक द्वारा प्रतिबंधित है।",
                                "Posting in community channels is currently restricted by the School Owner."
                            )
                        )
                    }
                }

                1 -> {
                    GlassTextField(
                        value = aiQuery,
                        onValueChange = { aiQuery = it.take(160) },
                        label = suiteUiStr(isHindi, "स्कूल, फ़ीस या बैच के बारे में पूछें", "Ask AI Helper (fees, batches, video call, offline quiz)"),
                        singleLine = true
                    )
                    GlassButton(
                        text = suiteUiStr(isHindi, "उत्तर प्राप्त करें", "Ask On-Device AI"),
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
                                label = suiteUiStr(isHindi, cm.labelHi, cm.labelEn),
                                selected = callMode == cm,
                                onClick = { callMode = cm }
                            )
                        }
                    }
                    GlassTextField(
                        value = videoTopic,
                        onValueChange = { videoTopic = it.take(40) },
                        label = suiteUiStr(isHindi, "रूम / बैच / ऑडियो / लाइव क्लास विषय", "Room / Batch / Audio / Live Class Topic"),
                        singleLine = true
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL", "PARENT", "TRANSPORT", "TEACHER").forEach { role ->
                            GlassChip(
                                label = when (role) {
                                    "ALL" -> suiteUiStr(isHindi, "सभी", "ALL")
                                    "PARENT" -> suiteUiStr(isHindi, "अभिभावक", "PARENT")
                                    "TRANSPORT" -> suiteUiStr(isHindi, "परिवहन", "TRANSPORT")
                                    "TEACHER" -> suiteUiStr(isHindi, "शिक्षक", "TEACHER")
                                    else -> role
                                },
                                selected = videoTargetRole == role,
                                onClick = { videoTargetRole = role }
                            )
                        }
                    }
                    GlassButton(
                        text = suiteUiFmt(isHindi, "{0} रूम शुरू करें", "Launch {0} Room", suiteUiStr(isHindi, callMode.labelHi, callMode.labelEn)),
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
                                    feedback.showSuccess(
                                        suiteUiFmt(isHindi, "{1} ऐप्स पर {0} रूम लाइव सिंक हुआ।", "{0} room synced live to {1} apps", callMode.labelEn, videoTargetRole)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    generatedRoom?.let { (roomCode, url) ->
                        StatusMessageBox(
                            tone = StatusMessageTone.SUCCESS,
                            message = suiteUiFmt(
                                isHindi,
                                "रूम {0} ({1}) लाइव है! अभिभावक कॉल व क्लास अनुमति: {2}",
                                "Room {0} live for {1}! Parent Call/Class Access: {2}",
                                roomCode,
                                videoTargetRole,
                                if (policy.allowParentVideoPtm) suiteUiStr(isHindi, "चालू", "Enabled") else suiteUiStr(isHindi, "स्वामी द्वारा सीमित", "Owner Restricted")
                            )
                        )
                        GlassButton(
                            text = suiteUiFmt(isHindi, "ब्राउज़र में {0} से जुड़ें", "Join {0} in Browser", suiteUiStr(isHindi, callMode.labelHi, callMode.labelEn)),
                            variant = GlassButtonVariant.Secondary,
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }.onFailure {
                                    feedback.showError(
                                        suiteUiFmt(isHindi, "{0} खोलने के लिए कोई ब्राउज़र इंस्टॉल नहीं है।", "No browser installed to open {0}", url)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (videoRooms.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = suiteUiFmt(isHindi, "सक्रिय व हाल के सत्र ({0})", "Active & Recent Sessions ({0})", videoRooms.size),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        videoRooms.take(5).forEach { r ->
                            GlassSurface(
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${r.topic} · ${r.targetRole} · ${if (r.active) suiteUiStr(isHindi, "लाइव", "LIVE") else suiteUiStr(isHindi, "समाप्त", "Ended")}",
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
                                                label = suiteUiStr(isHindi, "जुड़ें", "Join"),
                                                selected = true,
                                                onClick = {
                                                    val targetUri = VideoCallRoomPlanner.resolveLaunchUri(r.joinUrl, r.topic)
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUri)))
                                                    }.onFailure {
                                                        feedback.showError(suiteUiStr(isHindi, "कोई ब्राउज़र इंस्टॉल नहीं है।", "No browser installed"))
                                                    }
                                                }
                                            )
                                            if (uiState.isOwner || uiState.isAdmin) {
                                                GlassChip(
                                                    label = suiteUiStr(isHindi, "समाप्त करें", "End"),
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
                        text = suiteUiStr(isHindi, "UPI क्यूआर सेटअप व पेमेंट कार्ड खोलें", "Configure & Share Interactive UPI QR"),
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
                                            suiteUiStr(isHindi, "नीतियाँ मेन, अभिभावक व ट्रांसपोर्ट पर सिंक हुईं।", "Owner policy synced across Main, Parent & Transport.")
                                        )
                                    }
                                }
                                .onFailure { err ->
                                    feedback.showError(
                                        suiteUiFmt(isHindi, "नीति सिंक विफल: {0}", "Policy sync failed: {0}", err.message ?: suiteUiStr(isHindi, "ऑफ़लाइन", "Offline"))
                                    )
                                }
                        }
                    }
                    Text(
                        text = suiteUiStr(isHindi, "शिक्षक, अभिभावक व ट्रांसपोर्ट के लिए क्रॉस-ऐप सुविधाएँ नियंत्रित करें:", "Configure cross-app feature access for Teachers, Parents & Transport:"),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "शिक्षक कम्युनिटी में पोस्ट कर सकते हैं", "Teachers can post in Community"),
                        policy.allowTeachersCommunityPost
                    ) {
                        persistPolicy(policy.copy(allowTeachersCommunityPost = it), false)
                    }
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "क्रॉस-स्कूल शिक्षक फ़ोरम", "Cross-School Educators Forum"),
                        policy.allowCrossSchoolNetwork
                    ) {
                        persistPolicy(policy.copy(allowCrossSchoolNetwork = it), false)
                    }
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "अभिभावक ऐप: वीडियो PTM", "Parent App: Video PTM Access"),
                        policy.allowParentVideoPtm
                    ) {
                        persistPolicy(policy.copy(allowParentVideoPtm = it), false)
                    }
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "अभिभावक ऐप: ऑनलाइन फ़ीस QR", "Parent App: Online Fee QR & Checkout"),
                        policy.allowParentOnlineFeeGateway
                    ) {
                        persistPolicy(policy.copy(allowParentOnlineFeeGateway = it), false)
                    }
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "अभिभावक ऐप: शतरंज व विकि", "Parent App: Offline Chess & Child Wiki"),
                        policy.allowParentOfflineChess
                    ) {
                        persistPolicy(policy.copy(allowParentOfflineChess = it, allowParentChildWiki = it), false)
                    }
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "सूट टूल्स: फ़्लैशकार्ड, क्विज़ व चेकलिस्ट", "Suite Tools: Study Flashcards, Quizzes & Route Checklists"),
                        policy.studyToolsEnabled
                    ) {
                        persistPolicy(policy.copy(studyToolsEnabled = it), false)
                    }
                    OwnerPolicyToggleRow(
                        suiteUiStr(isHindi, "ट्रांसपोर्ट ऐप: डिस्पैच चैट", "Transport App: Dispatch Chat"),
                        policy.allowTransportCommunityChat
                    ) {
                        persistPolicy(policy.copy(allowTransportCommunityChat = it, allowTransportOfflineGame = false), false)
                    }
                    Text(
                        text = suiteUiStr(
                            isHindi,
                            "UI थीम बदलने के लिए सेटिंग्स → दिखावट और भाषा खोलें (वर्तमान: ${policy.uiPattern.labelHi})।",
                            "Change the shared UI theme from Settings → Appearance & Language (current: ${policy.uiPattern.labelEn})."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    GlassTextField(
                        value = policy.announcementBanner,
                        onValueChange = { text -> policy = policy.copy(announcementBanner = text.take(180)) },
                        label = "Live Campus Banner (shown on Parent & Transport)",
                        singleLine = true
                    )
                    GlassButton(
                        text = suiteUiStr(isHindi, "नीतियाँ लाइव सिंक करें", "Sync Policy & Banner Live"),
                        leadingIcon = Icons.Default.Sync,
                        onClick = { persistPolicy(policy, true) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusChip(
                        label = if (cloudSyncedLabel) {
                            suiteUiStr(isHindi, "लाइव Firestore सिंक सक्रिय", "Live Firestore Sync Active")
                        } else {
                            suiteUiStr(isHindi, "स्थानीय रूप से सहेजा गया · ऑनलाइन होने पर सिंक होगा", "Saved locally · Syncs automatically online")
                        },
                        tone = if (cloudSyncedLabel) StatusTone.SUCCESS else StatusTone.INFO,
                        isHindi = isHindi
                    )
                }

                5 -> {
                    Text(
                        text = suiteUiStr(
                            isHindi,
                            "फ़्लैशकार्ड, क्विज़, पोल (Parent ऐप) या प्री-ट्रिप चेकलिस्ट (Transport ऐप) प्रकाशित करें:",
                            "Publish interactive Flashcards, Quizzes, Polls (Parent App) or Pre-Trip Checklists (Transport App):"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    Text(
                        text = suiteUiStr(isHindi, "त्वरित टेम्पलेट्स", "One-Tap Cross-App Templates"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.primaryAccent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassChip(
                            label = suiteUiStr(isHindi, "PTM व छुट्टी सूचना", "PTM / Notice"),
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
                            label = suiteUiStr(isHindi, "ड्राइवर चेकलिस्ट", "Bus Checklist"),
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
                            label = suiteUiStr(isHindi, "त्वरित अभ्यास क्विज़", "Quick Quiz"),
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
                            label = suiteUiStr(isHindi, "अभिभावक पोल", "Parent Poll"),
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
                            label = suiteUiStr(isHindi, "आपात सूचना", "Emergency Notice"),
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
                            label = suiteUiStr(isHindi, "लाइव परीक्षा सूचना", "Live Exam Draft"),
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
                            label = suiteUiStr(isHindi, "लाइव बकाया सूचना", "Live Fee Draft"),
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
                            label = suiteUiStr(isHindi, "दस्तावेज़ जाँच", "Docs Checklist"),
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
                            label = suiteUiStr(isHindi, "लाइव बस रूट", "Live Bus Routes"),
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
                                label = suiteUiStr(isHindi, k.labelHi, k.labelEn),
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
                                label = suiteUiFmt(isHindi, "लक्ष्य: {0}", "To: {0}", suiteUiStr(isHindi, audLabelHi, aud.labelEn)),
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
                        text = suiteUiStr(isHindi, "ऐप्स पर प्रकाशित करें", "Publish to Connected Apps"),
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
                                                suiteUiFmt(isHindi, "{0} पर प्रकाशित किया गया!", "Published to {0}!", suiteUiStr(isHindi, audLabelHi, targetAudience.labelEn))
                                            )
                                        }
                                        .onFailure { err ->
                                            feedback.showError(
                                                suiteUiFmt(isHindi, "क्लाउड प्रकाशन विफल: {0}", "Cloud publish failed: {0}", err.message ?: suiteUiStr(isHindi, "ऑफ़लाइन", "Offline"))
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
                            label = suiteUiFmt(isHindi, "सभी ({0})", "All ({0})", studyResources.size),
                            selected = toolAudienceFilter == null,
                            onClick = { toolAudienceFilter = null }
                        )
                        SuiteTargetAudience.entries.forEach { aud ->
                            GlassChip(
                                label = suiteUiStr(isHindi, aud.labelHi, aud.labelEn),
                                selected = toolAudienceFilter == aud,
                                onClick = { toolAudienceFilter = aud }
                            )
                        }
                    }
                    val visibleResources = studyResources.filter { item ->
                        toolAudienceFilter == null || item.targetAudience == toolAudienceFilter || item.targetAudience == SuiteTargetAudience.ALL
                    }
                    visibleResources.take(6).forEach { item ->
                        GlassSurface(
                            intensity = GlassIntensity.Subtle,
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
                                            contentDescription = suiteUiStr(isHindi, "हटाएँ", "Delete")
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
                        label = suiteUiStr(isHindi, "इनबॉक्स खोजें (नाम / संदेश / बैच)", "Search inbox (author / message / tag)"),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = suiteUiStr(isHindi, "एकीकृत ऑफ़िस इनबॉक्स — अभिभावक फ़ीडबैक व ड्राइवर अलर्ट", "Unified School Office Inbox — Live Parent Requests & Transport Alerts"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = AppTheme.colors.primaryAccent
                    )
                    if (allDeskPosts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = suiteUiFmt(isHindi, "निपटान प्रगति: {0} / {1} उत्तरित", "Office Resolution: {0} / {1} replied", repliedDeskCount, allDeskPosts.size),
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
                            label = suiteUiFmt(isHindi, "सभी · {0}", "All Desk ({0})", allDeskPosts.size),
                            selected = inboxFilter == 0,
                            onClick = { inboxFilter = 0 }
                        )
                        GlassChip(
                            label = suiteUiFmt(isHindi, "अभिभावक · {0}", "Parent Desk ({0})", parentPosts.size),
                            selected = inboxFilter == 1,
                            onClick = { inboxFilter = 1 }
                        )
                        GlassChip(
                            label = suiteUiFmt(isHindi, "ट्रांसपोर्ट · {0}", "Driver Alerts ({0})", driverPosts.size),
                            selected = inboxFilter == 2,
                            onClick = { inboxFilter = 2 }
                        )
                    }
                    if (shownInboxPosts.isEmpty()) {
                        Text(
                            text = suiteUiStr(isHindi, "अभी कोई नया अभिभावक अनुरोध या ड्राइवर अलर्ट नहीं है।", "No incoming parent feedback, leave requests, or driver alerts yet."),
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
                        GlassSurface(
                            intensity = GlassIntensity.Subtle,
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
                                            suiteUiStr(isHindi, "उत्तरित", "Replied ✓")
                                        } else {
                                            suiteUiStr(isHindi, "लंबित", "Pending")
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
                                                                suiteUiFmt(isHindi, "कार्यालय उत्तर ({0}) सिंक हुआ!", "Office reply ({0}) synced!", replyStatus)
                                                            )
                                                        }
                                                        .onFailure { err ->
                                                            feedback.showError(
                                                                suiteUiFmt(isHindi, "उत्तर सिंक विफल: {0}", "Reply sync failed: {0}", err.message ?: suiteUiStr(isHindi, "ऑफ़लाइन", "Offline"))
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
