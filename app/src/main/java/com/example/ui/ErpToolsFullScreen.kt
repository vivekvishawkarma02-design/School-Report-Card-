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
