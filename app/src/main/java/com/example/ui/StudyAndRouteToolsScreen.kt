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
