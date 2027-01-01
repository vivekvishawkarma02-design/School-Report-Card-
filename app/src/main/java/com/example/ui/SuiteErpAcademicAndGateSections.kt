package com.example.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.InstitutionEnvironment
import com.example.domain.QuickTestSeriesSnapshot
import com.example.domain.ScoreBandBucket
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.LocalFeedbackController
import com.example.util.CompactQrEncoder
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuiteErpTestSnapshotSection(
    testSnapshot: QuickTestSeriesSnapshot,
    scoreBands: List<ScoreBandBucket>,
    env: InstitutionEnvironment,
    schoolName: String,
    isHindi: Boolean,
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    if (testSnapshot.totalStudentsScored == 0) {
        Text(
            text = suiteUiStr(isHindi, "विश्लेषण के लिए अभी अंक दर्ज नहीं किए गए हैं।", "No marks recorded yet for this session to summarize."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatusChip(
            label = suiteUiFmt(isHindi, "छात्र: {0}", "Scored: {0}", testSnapshot.totalStudentsScored),
            tone = StatusTone.INFO,
        )
        testSnapshot.weakestSubject?.let { w ->
            StatusChip(
                label = suiteUiFmt(isHindi, "फोकस: {0}", "Weakest: {0}", w.subjectName),
                tone = StatusTone.WARNING,
            )
        }
    }
    if (testSnapshot.subjects.isNotEmpty()) {
        Text(
            text = suiteUiStr(isHindi, "विषय-वार औसत प्रदर्शन", "Subject-Wise Average Performance"),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        testSnapshot.subjects.take(8).forEach { subj ->
            SuiteErpHealthMeterRow(
                label = "${subj.subjectName} (${subj.entriesCount})",
                percent = subj.averageRawScore.toInt().coerceIn(0, 100),
            )
        }
    }
    if (scoreBands.any { it.count > 0 }) {
        Text(
            text = suiteUiStr(isHindi, "अंक बैंड वितरण", "Score Band Distribution"),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        scoreBands.forEach { band ->
            SuiteErpHealthMeterRow(
                label = "${p10Label(isHindi, band.labelHi, band.labelEn)} · ${band.count}",
                percent = band.sharePercent,
            )
        }
    }
    testSnapshot.toppers.forEachIndexed { idx, topper ->
        Text(
            text = "${idx + 1}. ${topper.studentName} (${topper.classLabel}) · ${"%.1f".format(topper.totalScore)} pts",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
    GlassChip(
        label = suiteUiStr(isHindi, "विश्लेषण शेयर करें", "Share Snapshot"),
        selected = false,
        leadingIcon = Icons.Default.Share,
        onClick = {
            val txt = SuiteErpInsightsEngine.buildTestSeriesShareText(
                schoolName = schoolName,
                environmentLabel = env.labelEn,
                snapshot = testSnapshot,
                isHindi = isHindi,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, txt)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                .onFailure {
                    feedback.showError(suiteUiStr(isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share report."))
                }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuiteErpPtmSlotsSection(
    ptmDateIso: String,
    onPtmDateIsoChange: (String) -> Unit,
    ptmVenue: String,
    onPtmVenueChange: (String) -> Unit,
    ptmSlotMinutes: Int,
    onPtmSlotMinutesChange: (Int) -> Unit,
    ptmSlotsCount: Int,
    onPtmSlotsCountChange: (Int) -> Unit,
    orgId: String,
    schoolName: String,
    actorName: String,
    offlinePrefs: OfflinePrefsStore,
    liveSyncRepo: SuiteLiveSyncRepository,
    coroutineScope: CoroutineScope,
    existingResources: List<SuiteStudyResource>,
    onResourcesUpdated: (List<SuiteStudyResource>) -> Unit,
    isHindi: Boolean,
) {
    val feedback = LocalFeedbackController.current
    GlassTextField(
        value = ptmDateIso,
        onValueChange = { onPtmDateIsoChange(it.take(16)) },
        label = suiteUiStr(isHindi, "PTM बैठक तिथि", "PTM Meeting Date"),
        modifier = Modifier.fillMaxWidth(),
    )
    GlassTextField(
        value = ptmVenue,
        onValueChange = { onPtmVenueChange(it.take(40)) },
        label = suiteUiStr(isHindi, "स्थान / बैच", "Room / Batch / Venue"),
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(10, 15, 20).forEach { mins ->
            GlassChip(
                label = suiteUiFmt(isHindi, "{0} मि. स्लॉट", "{0}m slot", mins),
                selected = ptmSlotMinutes == mins,
                onClick = { onPtmSlotMinutesChange(mins) },
            )
        }
        listOf(4, 6, 8).forEach { cnt ->
            GlassChip(
                label = suiteUiFmt(isHindi, "{0} स्लॉट", "{0} slots", cnt),
                selected = ptmSlotsCount == cnt,
                onClick = { onPtmSlotsCountChange(cnt) },
            )
        }
    }
    val previewNotice = remember(schoolName, ptmDateIso, ptmVenue, ptmSlotMinutes, ptmSlotsCount, isHindi) {
        SuiteErpInsightsEngine.buildPtmScheduleNotice(
            schoolName = schoolName,
            dateIso = ptmDateIso,
            startHour24 = 9,
            startMinute = 0,
            slotMinutes = ptmSlotMinutes,
            slotsCount = ptmSlotsCount,
            venueOrBatch = ptmVenue,
            isHindi = isHindi,
        )
    }
    GlassSurface(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = previewNotice,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(8.dp),
        )
    }
    GlassChip(
        label = suiteUiStr(isHindi, "Parent App पर प्रकाशित करें", "Publish PTM Notice to Parent App"),
        selected = true,
        leadingIcon = Icons.Default.CalendarMonth,
        onClick = {
            val resource = SuiteStudyResource(
                id = UUID.randomUUID().toString().take(10),
                kind = SuiteStudyResourceKind.STUDY_CARD,
                title = suiteUiFmt(isHindi, "PTM समय-सारिणी ({0})", "PTM Slot Schedule ({0})", ptmDateIso),
                subjectOrRoute = ptmVenue.ifBlank { "PTM" },
                targetAudience = SuiteTargetAudience.PARENT,
                body = previewNotice,
                createdByName = actorName,
                createdAtMs = System.currentTimeMillis(),
            )
            val updated = listOf(resource) + existingResources
            onResourcesUpdated(updated)
            offlinePrefs.saveStudyResources(orgId, updated)
            coroutineScope.launch {
                liveSyncRepo.publishStudyResource(orgId, resource)
                    .onSuccess {
                        feedback.showSuccess(
                            suiteUiStr(isHindi, "PTM स्लॉट सूचना Parent App के लिए प्रकाशित हुई!", "PTM schedule published to Parent App!")
                        )
                    }
                    .onFailure { err ->
                        feedback.showError(
                            suiteUiFmt(isHindi, "प्रकाशन विफल: {0}", "Publish failed: {0}", err.message ?: suiteUiStr(isHindi, "ऑफ़लाइन", "Offline"))
                        )
                    }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuiteErpGatePassSection(
    activeStudents: List<StudentEntity>,
    gateSearchQuery: String,
    onGateSearchQueryChange: (String) -> Unit,
    selectedPassStudentIdx: Int,
    onSelectPassStudentIdx: (Int) -> Unit,
    schoolName: String,
    todayIso: String,
    isHindi: Boolean,
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val filteredGateStudents = activeStudents.filter { stu ->
        val q = gateSearchQuery.trim()
        q.isBlank() || stu.name.contains(q, ignoreCase = true) || stu.admNo.contains(q, ignoreCase = true)
    }

    GlassTextField(
        value = gateSearchQuery,
        onValueChange = {
            onGateSearchQueryChange(it.take(40))
            onSelectPassStudentIdx(0)
        },
        label = suiteUiStr(isHindi, "गेट पास छात्र खोजें", "Search Gate Pass student"),
        leadingIcon = Icons.Default.Search,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (filteredGateStudents.isEmpty()) {
        Text(
            text = suiteUiStr(isHindi, "गेट पास सत्यापन के लिए कोई छात्र नहीं है।", "No matching students found for Campus Gate Passes."),
            style = MaterialTheme.typography.bodySmall,
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        filteredGateStudents.take(6).forEachIndexed { idx, stu ->
            GlassChip(
                label = stu.name.substringBefore(" "),
                selected = selectedPassStudentIdx == idx,
                onClick = { onSelectPassStudentIdx(idx) },
            )
        }
    }
    val stu = filteredGateStudents.getOrNull(selectedPassStudentIdx) ?: filteredGateStudents.first()
    val key = stu.admNo.ifBlank { stu.id.toString() }
    val gateCode = SuiteErpInsightsEngine.buildCampusGatePassCode(key, todayIso)
    val qrMatrix = remember(gateCode, key, todayIso) {
        CompactQrEncoder.encodeText("CAMPUS-GP|$todayIso|$key|$gateCode")
    }
    GlassSurface(
        intensity = GlassIntensity.Regular,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("erp_gate_pass_qr_card"),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = null)
                Text(
                    text = "$gateCode · ${stu.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }
            qrMatrix?.let { matrix ->
                QrCodeCanvasBox(
                    matrix = matrix,
                    boxSize = 136.dp,
                )
            }
            Text(
                text = suiteUiFmt(isHindi, "आज ({0}) का सत्यापन कोड जो Parent App डिजिटल पास से मेल खाता है।", "Daily verification QR & code ({0}) matching Parent App Digital Gate Pass.", todayIso),
                style = MaterialTheme.typography.bodySmall,
            )
            GlassChip(
                label = suiteUiStr(isHindi, "गेट पास शेयर करें", "Share Gate Pass"),
                selected = false,
                leadingIcon = Icons.Default.Share,
                onClick = {
                    val passText = "$schoolName Gate Pass ($todayIso)\nStudent: ${stu.name} ($key)\nCode: $gateCode"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, passText)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                        .onFailure {
                            feedback.showError(suiteUiStr(isHindi, "गेट पास शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share gate pass."))
                        }
                },
            )
        }
    }
}
