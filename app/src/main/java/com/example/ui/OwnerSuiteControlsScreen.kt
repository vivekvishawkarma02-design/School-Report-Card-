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
