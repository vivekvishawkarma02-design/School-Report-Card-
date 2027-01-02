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
