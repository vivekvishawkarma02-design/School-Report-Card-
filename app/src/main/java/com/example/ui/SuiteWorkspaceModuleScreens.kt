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

@Composable
private fun FullScreenModuleShell(
    title: String,
    subtitle: String?,
    testTag: String,
    isHindi: Boolean,
    onBack: () -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    GlassBackdropCanvas(modifier = Modifier.fillMaxSize().testTag(testTag)) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = title,
                subtitle = subtitle,
                onNavigationClick = onBack,
                navigationContentDescription = suiteUiStr(isHindi, "वापस", "Back"),
                actions = actions
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .padding(bottom = rememberScrollBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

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

@Composable
fun AiPaperStudioFullScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit
) {
    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    var activeEffect by remember { mutableStateOf<FeedbackEffectSpec?>(null) }

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "AI पेपर स्टूडियो (A4)", "AI Paper Studio (A4)"),
        subtitle = suiteUiStr(isHindi, "BYOK कनेक्टर व 1-up / 2-up प्रिंट", "BYOK connector & A4 layout"),
        testTag = "ai_paper_studio_screen",
        isHindi = isHindi,
        onBack = onBack
    ) {
        AiConnectorAndPaperStudioContent(
            schoolName = activeSchool.name.ifBlank { "My School" },
            schoolAddress = activeSchool.address,
            sessionLabel = uiState.filter.session.ifBlank { "2026-2027" },
            isHindi = isHindi,
            onTriggerEffect = { activeEffect = it }
        )
    }

    FeedbackBurstOverlay(effect = activeEffect, isHindi = isHindi, onFinished = { activeEffect = null })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyAndRouteToolsScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedbackController.current
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val schoolDocId = uiState.activeSchoolDocId
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val actorName = uiState.currentMember?.name?.ifBlank { null } ?: uiState.accessProfile?.role?.name ?: "OWNER"
    val env = rememberActiveInstitutionEnvironment(uiState)
    val kpi = remember(uiState) { uiState.buildHomeDailyWorkSnapshot().kpi }
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }

    var studyResources by remember(orgId) { mutableStateOf(offlinePrefs.loadStudyResources(orgId)) }
    var toolKind by remember { mutableStateOf(SuiteStudyResourceKind.STUDY_CARD) }
    var toolAudience by remember { mutableStateOf(SuiteTargetAudience.PARENT) }
    var toolTitle by remember { mutableStateOf("") }
    var toolSubjectOrRoute by remember { mutableStateOf("General") }
    var toolBody by remember { mutableStateOf("") }
    var toolOptionsRaw by remember { mutableStateOf("") }
    var audienceFilter by remember { mutableStateOf<SuiteTargetAudience?>(null) }

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "स्टडी व रूट टूल्स", "Study & Route Tools"),
        subtitle = suiteUiStr(isHindi, "क्विज़, पोल, नोटिस व बस चेकलिस्ट", "Flashcards, quizzes, polls & bus checklists"),
        testTag = "study_route_tools_screen",
        isHindi = isHindi,
        onBack = onBack
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    suiteUiStr(isHindi, "त्वरित क्रॉस-ऐप टेम्पलेट्स", "One-Tap Cross-App Templates"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.primaryAccent
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(label = suiteUiStr(isHindi, "PTM व सूचना", "PTM Notice"), selected = false, onClick = {
                        toolKind = SuiteStudyResourceKind.STUDY_CARD; toolAudience = SuiteTargetAudience.PARENT
                        toolTitle = suiteUiStr(isHindi, "महत्वपूर्ण परिसर सूचना", "Important Campus Circular")
                        toolSubjectOrRoute = suiteUiStr(isHindi, "सभी कक्षाएँ", "All Classes")
                        toolBody = suiteUiStr(isHindi, "अभिभावक-शिक्षक बैठक व मूल्यांकन समय-सारणी जारी। कृपया कैलेंडर व शुल्क स्थिति देखें।", "Parent-Teacher Meeting & assessment timetable published. Please check your child calendar and fee dues.")
                        toolOptionsRaw = ""
                    })
                    GlassChip(label = suiteUiStr(isHindi, "बस चेकलिस्ट", "Bus Checklist"), selected = false, onClick = {
                        toolKind = SuiteStudyResourceKind.ROUTE_CHECKLIST; toolAudience = SuiteTargetAudience.TRANSPORT
                        toolTitle = suiteUiStr(isHindi, "दैनिक प्री-ट्रिप बस जाँच", "Daily Pre-Trip Bus Verification")
                        toolSubjectOrRoute = suiteUiStr(isHindi, "सभी बस रूट", "All Bus Routes")
                        toolBody = suiteUiStr(isHindi, "ब्रेक व टायर जाँचें, फर्स्ट-एड बॉक्स देखें, आपातकालीन द्वार खाली रखें, GPS ट्रैकिंग चालू रखें", "Verify brakes and tyres, Check first-aid box, Confirm emergency gate clear, Keep GPS tracking active")
                        toolOptionsRaw = ""
                    })
                    GlassChip(label = suiteUiStr(isHindi, "क्विज़", "Quick Quiz"), selected = false, onClick = {
                        toolKind = SuiteStudyResourceKind.QUIZ_PACK; toolAudience = SuiteTargetAudience.PARENT
                        toolTitle = suiteUiStr(isHindi, "दैनिक अभ्यास प्रश्न", "Daily Concept Check")
                        toolSubjectOrRoute = suiteUiStr(isHindi, "सामान्य", "General")
                        toolBody = suiteUiStr(isHindi, "परीक्षा में बेहतर याद रखने के लिए कौन सी अध्ययन आदत सबसे प्रभावी है?", "Which study habit strengthens exam recall most effectively?")
                        toolOptionsRaw = suiteUiStr(isHindi, "सक्रिय दोहराव व नियमित रिवीज़न, नींद छोड़ना, केवल शीर्षक पढ़ना", "Active recall + spaced revision, Skipping sleep, Only reading headlines")
                    })
                    GlassChip(label = suiteUiStr(isHindi, "अभिभावक पोल", "Parent Poll"), selected = false, onClick = {
                        toolKind = SuiteStudyResourceKind.POLL; toolAudience = SuiteTargetAudience.PARENT
                        toolTitle = suiteUiStr(isHindi, "सुविधाजनक PTM समय स्लॉट", "Preferred PTM Time Slot")
                        toolSubjectOrRoute = suiteUiStr(isHindi, "सभी कक्षाएँ", "All Classes")
                        toolBody = suiteUiStr(isHindi, "इस माह की PTM के लिए शनिवार का सबसे उपयुक्त समय चुनें:", "Select the most convenient Saturday slot for this month's PTM:")
                        toolOptionsRaw = suiteUiStr(isHindi, "सुबह 9-11 बजे, दोपहर 11-1 बजे, दोपहर 2-4 बजे", "Morning 9-11 AM, Midday 11-1 PM, Afternoon 2-4 PM")
                    })
                    GlassChip(label = suiteUiStr(isHindi, "परीक्षा सूचना", "Exam Draft"), selected = false, onClick = {
                        val titles = uiState.examSchedules.filter { it.schoolId.toString() == uiState.activeSchool.id.toString() }.map { it.title }
                        val (t, s, b) = VideoCallRoomPlanner.buildExamScheduleCircularDraft(env, schoolName, titles)
                        toolKind = SuiteStudyResourceKind.STUDY_CARD; toolAudience = SuiteTargetAudience.PARENT
                        toolTitle = t; toolSubjectOrRoute = s; toolBody = b; toolOptionsRaw = ""
                    })
                    GlassChip(label = suiteUiStr(isHindi, "बकाया सूचना", "Fee Draft"), selected = false, onClick = {
                        val vpa = offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId).normalizedVpa
                        val (t, s, b) = VideoCallRoomPlanner.buildFeeReminderCircularDraft(schoolName, kpi.totalDuesRs, kpi.studentsWithDuesCount, vpa)
                        toolKind = SuiteStudyResourceKind.STUDY_CARD; toolAudience = SuiteTargetAudience.PARENT
                        toolTitle = t; toolSubjectOrRoute = s; toolBody = b; toolOptionsRaw = ""
                    })
                }
            }
        }

        GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuiteStudyResourceKind.entries.forEach { k ->
                        GlassChip(
                            label = suiteUiStr(isHindi, k.labelHi, k.labelEn),
                            selected = toolKind == k,
                            onClick = {
                                toolKind = k
                                if (k == SuiteStudyResourceKind.ROUTE_CHECKLIST) toolAudience = SuiteTargetAudience.TRANSPORT
                                else if (toolAudience == SuiteTargetAudience.TRANSPORT) toolAudience = SuiteTargetAudience.PARENT
                            }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuiteTargetAudience.entries.forEach { aud ->
                        GlassChip(
                            label = suiteUiFmt(isHindi, "लक्ष्य: {0}", "To: {0}", suiteUiStr(isHindi, aud.labelHi, aud.labelEn)),
                            selected = toolAudience == aud,
                            onClick = { toolAudience = aud }
                        )
                    }
                }
                GlassTextField(value = toolTitle, onValueChange = { toolTitle = it.take(80) }, label = suiteUiStr(isHindi, "शीर्षक", "Title"), singleLine = true, modifier = Modifier.fillMaxWidth())
                GlassTextField(value = toolSubjectOrRoute, onValueChange = { toolSubjectOrRoute = it.take(60) }, label = suiteUiStr(isHindi, "विषय / कक्षा / बस रूट", "Subject / Class / Route"), singleLine = true, modifier = Modifier.fillMaxWidth())
                GlassTextField(value = toolBody, onValueChange = { toolBody = it.take(900) }, label = suiteUiStr(isHindi, "विवरण / प्रश्न / चरण", "Details / Question / Steps"), singleLine = false, maxLines = 4, modifier = Modifier.fillMaxWidth())
                if (toolKind == SuiteStudyResourceKind.QUIZ_PACK || toolKind == SuiteStudyResourceKind.POLL) {
                    GlassTextField(value = toolOptionsRaw, onValueChange = { toolOptionsRaw = it.take(180) }, label = suiteUiStr(isHindi, "विकल्प (कॉमा से अलग)", "Options (comma-separated)"), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                GlassButton(
                    text = suiteUiStr(isHindi, "ऐप्स पर प्रकाशित करें", "Publish to Connected Apps"),
                    leadingIcon = Icons.Default.Build,
                    onClick = {
                        if (toolTitle.isNotBlank() && toolBody.isNotBlank()) {
                            val opts = toolOptionsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(6)
                            val created = SuiteStudyResource(
                                id = UUID.randomUUID().toString().take(8),
                                kind = toolKind,
                                title = toolTitle.trim(),
                                subjectOrRoute = toolSubjectOrRoute.trim().ifBlank { "General" },
                                targetAudience = toolAudience,
                                body = toolBody.trim(),
                                quizOptions = opts,
                                correctOptionIdx = if (toolKind == SuiteStudyResourceKind.QUIZ_PACK && opts.isNotEmpty()) 0 else -1,
                                createdByName = actorName,
                                createdAtMs = System.currentTimeMillis()
                            )
                            val next = (listOf(created) + studyResources).take(30)
                            studyResources = next
                            offlinePrefs.saveStudyResources(orgId, next)
                            toolTitle = ""; toolBody = ""; toolOptionsRaw = ""
                            scope.launch {
                                liveSyncRepo.publishStudyResource(orgId, created)
                                    .onSuccess { feedback.showSuccess(suiteUiFmt(isHindi, "{0} पर प्रकाशित हुआ!", "Published to {0}!", suiteUiStr(isHindi, toolAudience.labelHi, toolAudience.labelEn))) }
                                    .onFailure { err -> feedback.showError(suiteUiFmt(isHindi, "सिंक विफल: {0}", "Publish failed: {0}", err.message ?: "Offline")) }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassChip(label = suiteUiFmt(isHindi, "सभी ({0})", "All ({0})", studyResources.size), selected = audienceFilter == null, onClick = { audienceFilter = null })
            SuiteTargetAudience.entries.forEach { aud ->
                GlassChip(label = suiteUiStr(isHindi, aud.labelHi, aud.labelEn), selected = audienceFilter == aud, onClick = { audienceFilter = aud })
            }
        }
        studyResources.filter { audienceFilter == null || it.targetAudience == audienceFilter || it.targetAudience == SuiteTargetAudience.ALL }
            .take(15)
            .forEach { item ->
                GlassSurface(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${suiteUiStr(isHindi, item.kind.labelHi, item.kind.labelEn)} · ${suiteUiStr(isHindi, item.targetAudience.labelHi, item.targetAudience.labelEn)} (${item.subjectOrRoute})", style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.primaryAccent, fontWeight = FontWeight.Bold)
                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(item.body, style = MaterialTheme.typography.bodySmall)
                        }
                        if (uiState.isOwner || uiState.isAdmin) {
                            IconButton(onClick = {
                                val remaining = studyResources.filterNot { it.id == item.id }
                                studyResources = remaining
                                offlinePrefs.saveStudyResources(orgId, remaining)
                                scope.launch { liveSyncRepo.deleteStudyResource(orgId, item.id) }
                            }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = suiteUiStr(isHindi, "हटाएँ", "Delete"))
                            }
                        }
                    }
                }
            }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlinePayUpiQrScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val schoolDocId = uiState.activeSchoolDocId
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val kpi = remember(uiState) { uiState.buildHomeDailyWorkSnapshot().kpi }
    val upi = remember(orgId, schoolDocId) { offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId) }
    val slipDesign = remember(orgId, schoolDocId) { offlinePrefs.loadFeeSlipDesignSettings(orgId, schoolDocId) }
    val activeStudents = remember(uiState.sessionStudents) { uiState.sessionStudents.take(8) }
    var selectedIdx by remember { mutableIntStateOf(0) }
    var showUpiDialog by remember { mutableStateOf(false) }

    val picked = activeStudents.getOrNull(selectedIdx)
    val sampleAmount = if (kpi.totalDuesRs > 0) kpi.totalDuesRs.coerceAtMost(50000) else 1500

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "ऑनलाइन भुगतान व Bharat UPI QR", "Online Pay & Bharat UPI QR"),
        subtitle = suiteUiStr(isHindi, "लाइव शुल्क QR व स्लिप सेटअप", "Live fee QR & slip templates"),
        testTag = "online_pay_upi_qr_screen",
        isHindi = isHindi,
        onBack = onBack
    ) {
        StatusMessageBox(
            tone = if (upi.isValidForQr) StatusMessageTone.SUCCESS else StatusMessageTone.INFO,
            message = if (upi.isValidForQr) {
                suiteUiFmt(isHindi, "UPI सक्रिय: {0} · टेम्पलेट: {1} · कुल बकाया: ₹{2} ({3} छात्र)", "UPI Active: {0} · Template: {1} · Pending Dues: ₹{2} ({3} students)", upi.normalizedVpa, suiteUiStr(isHindi, slipDesign.template.labelHi, slipDesign.template.labelEn), kpi.totalDuesRs, kpi.studentsWithDuesCount)
            } else {
                suiteUiFmt(isHindi, "लाइव QR चालू करने के लिए नीचे अपना स्कूल UPI VPA सेट करें। कुल बकाया: ₹{0}", "Configure your School UPI VPA below to activate live QR slips. Pending Dues: ₹{0}", kpi.totalDuesRs)
            }
        )
        if (activeStudents.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                activeStudents.forEachIndexed { idx, stu ->
                    GlassChip(label = "${stu.name.take(16)} (${stu.admNo})", selected = selectedIdx == idx, onClick = { selectedIdx = idx })
                }
            }
        }
        if (upi.isValidForQr) {
            val uri = UpiPaymentEngine.buildUpiPayUri(upi, sampleAmount, schoolName, picked?.admNo ?: "CAMPUS").orEmpty()
            val matrix = remember(uri) { if (uri.isNotBlank()) CompactQrEncoder.encodeText(uri) else null }
            if (matrix != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        QrCodeCanvasBox(matrix = matrix, boxSize = 200.dp)
                        Text(picked?.name ?: schoolName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(upi.normalizedVpa, style = MaterialTheme.typography.labelMedium, color = AppTheme.colors.primaryAccent)
                    }
                }
            }
        }
        GlassButton(
            text = suiteUiStr(isHindi, "UPI QR सेटअप व पेमेंट कार्ड खोलें", "Configure & Share Interactive UPI QR"),
            leadingIcon = Icons.Default.QrCode2,
            onClick = { showUpiDialog = true },
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showUpiDialog) {
        SchoolUpiPaymentDialog(
            orgId = orgId,
            schoolDocId = schoolDocId,
            schoolName = schoolName,
            offlinePrefs = offlinePrefs,
            studentName = picked?.name.orEmpty(),
            studentAdmNo = picked?.admNo.orEmpty(),
            amountRupees = kpi.totalDuesRs.coerceAtLeast(0),
            canConfigureUpi = uiState.isOwner || uiState.isAdmin,
            isHindi = isHindi,
            onDismiss = { showUpiDialog = false }
        )
    }
}

@Composable
fun OwnerSuiteControlsScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedbackController.current
    val appearance = LocalAppearanceController.current
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val actorName = uiState.currentMember?.name?.ifBlank { null } ?: "OWNER"
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }
    var policy by remember(orgId) { mutableStateOf(offlinePrefs.loadOwnerSuiteControlPolicy(orgId)) }
    var synced by remember { mutableStateOf(false) }

    LaunchedEffect(orgId, uiState.isOnline) {
        if (orgId.isNotBlank() && uiState.isOnline) {
            liveSyncRepo.fetchSuitePolicy(orgId).onSuccess {
                policy = it
                offlinePrefs.saveOwnerSuiteControlPolicy(orgId, it)
                appearance?.setUiPattern(it.uiPattern)
                synced = true
            }
        }
    }

    val persist: (OwnerSuiteControlPolicy, Boolean) -> Unit = { updated, notify ->
        policy = updated
        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, updated)
        scope.launch {
            liveSyncRepo.saveSuitePolicy(orgId, updated, actorName)
                .onSuccess {
                    synced = true
                    if (notify) feedback.showSuccess(suiteUiStr(isHindi, "नीतियाँ तीनों ऐप्स पर सिंक हुईं।", "Policy synced across Main, Parent & Transport."))
                }
                .onFailure { err ->
                    feedback.showError(suiteUiFmt(isHindi, "सिंक विफल: {0}", "Sync failed: {0}", err.message ?: "Offline"))
                }
        }
    }

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "स्वामी नियंत्रण व सूट नीतियाँ", "Owner Access & Suite Controls"),
        subtitle = suiteUiStr(isHindi, "मेन · अभिभावक · परिवहन नियंत्रण", "Cross-app feature permissions"),
        testTag = "owner_suite_controls_screen",
        isHindi = isHindi,
        onBack = onBack
    ) {
        StatusChip(
            label = if (synced) suiteUiStr(isHindi, "लाइव Firestore सिंक सक्रिय", "Live Firestore Sync Active")
            else suiteUiStr(isHindi, "स्थानीय रूप से सहेजा गया", "Saved locally · Syncs online"),
            tone = if (synced) StatusTone.SUCCESS else StatusTone.INFO
        )
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SuiteToggleRow(suiteUiStr(isHindi, "शिक्षक मैसेंजर में पोस्ट कर सकते हैं", "Teachers can post in Messenger"), policy.allowTeachersCommunityPost) { persist(policy.copy(allowTeachersCommunityPost = it), false) }
                SuiteToggleRow(suiteUiStr(isHindi, "अंतर-विद्यालय शिक्षक फ़ोरम", "Inter-School Educators Forum"), policy.allowCrossSchoolNetwork) { persist(policy.copy(allowCrossSchoolNetwork = it), false) }
                SuiteToggleRow(suiteUiStr(isHindi, "अभिभावक ऐप: वीडियो PTM", "Parent App: Video PTM Access"), policy.allowParentVideoPtm) { persist(policy.copy(allowParentVideoPtm = it), false) }
                SuiteToggleRow(suiteUiStr(isHindi, "अभिभावक ऐप: ऑनलाइन फ़ीस QR", "Parent App: Online Fee QR"), policy.allowParentOnlineFeeGateway) { persist(policy.copy(allowParentOnlineFeeGateway = it), false) }
                SuiteToggleRow(suiteUiStr(isHindi, "अभिभावक ऐप: शतरंज व विकि", "Parent App: Chess & Child Wiki"), policy.allowParentOfflineChess) { persist(policy.copy(allowParentOfflineChess = it, allowParentChildWiki = it), false) }
                SuiteToggleRow(suiteUiStr(isHindi, "स्टडी व रूट टूल्स सक्रिय", "Study & Route Tools Enabled"), policy.studyToolsEnabled) { persist(policy.copy(studyToolsEnabled = it), false) }
                SuiteToggleRow(suiteUiStr(isHindi, "ट्रांसपोर्ट ऐप: डिस्पैच चैट", "Transport App: Dispatch Chat"), policy.allowTransportCommunityChat) { persist(policy.copy(allowTransportCommunityChat = it, allowTransportOfflineGame = false), false) }
            }
        }
        GlassTextField(
            value = policy.announcementBanner,
            onValueChange = { policy = policy.copy(announcementBanner = it.take(180)) },
            label = suiteUiStr(isHindi, "लाइव कैंपस बैनर (Parent व Transport पर दिखेगा)", "Live Campus Banner (Parent & Transport)"),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        GlassButton(
            text = suiteUiStr(isHindi, "नीतियाँ लाइव सिंक करें", "Sync Policy & Banner Live"),
            leadingIcon = Icons.Default.Sync,
            onClick = { persist(policy, true) },
            modifier = Modifier.fillMaxWidth()
        )
        GlassButton(
            text = suiteUiStr(isHindi, "दिखावट और भाषा खोलें", "Open Appearance & Language"),
            variant = GlassButtonVariant.Secondary,
            onClick = onOpenAppearance,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SuiteToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun LocalArchive3YrFullScreen(
    uiState: SchoolUiState,
    incomingFileUri: Uri? = null,
    onBack: () -> Unit
) {
    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    var activeEffect by remember { mutableStateOf<FeedbackEffectSpec?>(null) }
    val archiveSeeds = remember(
        uiState.allStudents, uiState.feeReceipts, uiState.studentAttendanceSheets,
        uiState.allMarks, uiState.gatePasses, uiState.activeOrgId
    ) {
        RealDataErpAdapters.buildLocalArchiveRecords(
            students = uiState.allStudents,
            feeReceipts = uiState.feeReceipts,
            attendanceSheets = uiState.studentAttendanceSheets,
            marks = uiState.allMarks,
            gatePasses = uiState.gatePasses,
            nowMs = System.currentTimeMillis()
        )
    }

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "3-वर्षीय लोकल बैकअप व एडिटर", "3-Year Local Archive & Editor"),
        subtitle = suiteUiStr(isHindi, "ऑफ़लाइन .srcarchive पढ़ें व सुधारें", "Inspect & edit .srcarchive files offline"),
        testTag = "local_archive_3yr_screen",
        isHindi = isHindi,
        onBack = onBack
    ) {
        LocalArchive3YrContent(
            orgId = uiState.activeOrgId,
            schoolName = activeSchool.name.ifBlank { "My School" },
            seedRecords = archiveSeeds,
            incomingFileUri = incomingFileUri,
            isHindi = isHindi,
            onTriggerEffect = { activeEffect = it }
        )
    }

    FeedbackBurstOverlay(effect = activeEffect, isHindi = isHindi, onFinished = { activeEffect = null })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ErpToolsFullScreen(
    uiState: SchoolUiState,
    onBack: () -> Unit,
    onOpenUdiseExport: () -> Unit = {},
    onOpenResultAnalysis: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    onOpenGatePass: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = uiState.phase10HindiLabels
    val orgId = uiState.activeOrgId
    val schoolDocId = uiState.activeSchoolDocId
    val schoolName = uiState.activeSchool.name.ifBlank { "Campus" }
    val actorName = uiState.currentMember?.name?.ifBlank { null } ?: "OWNER"
    val env = rememberActiveInstitutionEnvironment(uiState)
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }
    var resources by remember(orgId) { mutableStateOf(offlinePrefs.loadStudyResources(orgId)) }
    val posts = remember(orgId) { offlinePrefs.loadCommunityPosts(orgId) }
    var showErp2026Sheet by remember { mutableStateOf(false) }
    var activeEffect by remember { mutableStateOf<FeedbackEffectSpec?>(null) }

    FullScreenModuleShell(
        title = suiteUiStr(isHindi, "ERP टूल्स व विश्लेषण", "ERP Tools & Insights"),
        subtitle = suiteUiStr(isHindi, "रिस्क रडार, PTM, गेट जाँच व ERP 2026", "Risk radar, PTM, gate checks & ERP 2026"),
        testTag = "erp_tools_screen",
        isHindi = isHindi,
        onBack = onBack
    ) {
        GlassCard(intensity = GlassIntensity.Subtle, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    suiteUiStr(isHindi, "सीधे संबंधित मॉड्यूल खोलें", "Jump to Connected Modules"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.primaryAccent
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(label = suiteUiStr(isHindi, "APAAR / UDISE+", "APAAR / UDISE+"), selected = false, onClick = onOpenUdiseExport)
                    GlassChip(label = suiteUiStr(isHindi, "NEP HPC व विश्लेषण", "NEP HPC / Analysis"), selected = false, onClick = onOpenResultAnalysis)
                    GlassChip(label = suiteUiStr(isHindi, "स्मार्ट प्रॉक्सी / अवकाश", "Smart Proxy / Leave"), selected = false, onClick = onOpenTimetable)
                    GlassChip(label = suiteUiStr(isHindi, "OTP गेट पास", "OTP Gate Pass"), selected = false, onClick = onOpenGatePass)
                    GlassChip(label = suiteUiStr(isHindi, "ERP 2026 वर्कबेंच", "Open ERP 2026 Sheet"), selected = false, onClick = { showErp2026Sheet = true })
                }
            }
        }
        HorizontalDivider()
        SuiteErpCommandStudioTab(
            uiState = uiState,
            env = env,
            orgId = orgId,
            schoolDocId = schoolDocId,
            schoolName = schoolName,
            actorName = actorName,
            offlinePrefs = offlinePrefs,
            liveSyncRepo = liveSyncRepo,
            coroutineScope = scope,
            existingResources = resources,
            onResourcesUpdated = { resources = it },
            livePosts = posts,
            isHindi = isHindi
        )
    }

    if (showErp2026Sheet) {
        val activeSchool = uiState.activeSchool
        val calNow = remember {
            val c = java.util.Calendar.getInstance()
            String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
        }
        val realTeacherSlots = remember(uiState.teachers, uiState.teacherLeaves, uiState.substitutions, uiState.timetableCells, calNow) {
            RealDataErpAdapters.buildTeacherAvailabilitySlots(uiState.teachers, uiState.teacherLeaves, uiState.substitutions, uiState.timetableCells, calNow)
        }
        val realRiskAlerts = remember(uiState.allStudents, uiState.studentDocIdByLongId, uiState.studentAttendanceSheets, uiState.feeReceipts) {
            RealDataErpAdapters.buildStudentRiskAlerts(uiState.allStudents, uiState.studentDocIdByLongId, uiState.studentAttendanceSheets, uiState.feeReceipts, System.currentTimeMillis())
        }
        val realApaarRows = remember(uiState.allStudents) { RealDataErpAdapters.buildApaarSeedRows(uiState.allStudents) }
        IndianErp2026StudioSheet(
            schoolName = activeSchool.name.ifBlank { "My School" },
            sessionLabel = uiState.filter.session.ifBlank { "2026-2027" },
            isHindi = isHindi,
            realTeacherSlots = realTeacherSlots,
            realRiskAlerts = realRiskAlerts,
            realApaarRows = realApaarRows,
            onTriggerEffect = { activeEffect = it },
            onDismiss = { showErp2026Sheet = false }
        )
    }

    FeedbackBurstOverlay(effect = activeEffect, isHindi = isHindi, onFinished = { activeEffect = null })
}
