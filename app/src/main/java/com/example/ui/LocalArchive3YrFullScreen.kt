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
