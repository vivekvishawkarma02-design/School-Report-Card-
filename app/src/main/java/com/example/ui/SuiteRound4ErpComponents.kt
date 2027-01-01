package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.InstitutionEnvironment
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.SuiteStudyResource
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import kotlinx.coroutines.CoroutineScope

/**
 * ERP Command Studio:
 * Consolidates real-data fee defaulter reminders, attendance risk radar (<75% / <85%),
 * batch/class test snapshot, smart PTM slot scheduler -> Parent App publishing,
 * and deterministic Campus Gate Pass verification (`GP-XXXX`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuiteErpCommandStudioTab(
    uiState: SchoolUiState,
    env: InstitutionEnvironment,
    orgId: String,
    schoolDocId: String,
    schoolName: String,
    actorName: String,
    offlinePrefs: OfflinePrefsStore,
    liveSyncRepo: SuiteLiveSyncRepository,
    coroutineScope: CoroutineScope,
    existingResources: List<SuiteStudyResource>,
    onResourcesUpdated: (List<SuiteStudyResource>) -> Unit,
    isHindi: Boolean,
    livePosts: List<SuiteCommunityPost>? = null,
) {
    var section by remember { mutableIntStateOf(0) }
    var minDueBucket by remember { mutableIntStateOf(1) }
    var feesSearchQuery by remember { mutableStateOf("") }
    var riskSearchQuery by remember { mutableStateOf("") }
    var gateSearchQuery by remember { mutableStateOf("") }
    var verifiedProofRefs by remember(orgId) { mutableStateOf<Set<String>>(emptySet()) }

    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val activeStudents = remember(uiState.allStudents, uiState.activeSchool.id, uiState.filter.session) {
        uiState.allStudents.filter { stu ->
            stu.schoolId == uiState.activeSchool.id &&
                (uiState.filter.session.isBlank() || stu.session.equals(uiState.filter.session, ignoreCase = true))
        }
    }
    val upiId = remember(orgId, schoolDocId, offlinePrefs) {
        offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId).vpa
    }

    val duesRows = remember(
        activeStudents,
        uiState.studentDocIdByLongId,
        uiState.feeStructures,
        uiState.studentFeeOverrides,
        uiState.feeReceipts,
        schoolDocId,
        schoolName,
        uiState.filter.session,
        minDueBucket,
        todayIso
    ) {
        val structure = uiState.feeStructures.firstOrNull {
            it.schoolId == schoolDocId && it.session.equals(uiState.filter.session, ignoreCase = true)
        } ?: return@remember emptyList()
        val withIds = activeStudents.mapNotNull { stu ->
            val docId = uiState.studentDocIdByLongId[stu.id] ?: return@mapNotNull null
            docId to stu
        }
        if (withIds.isEmpty()) return@remember emptyList()
        FeeReportsAndQueueEngine.buildDuesList(
            studentsWithDocIds = withIds,
            schoolDocId = schoolDocId,
            schoolName = schoolName,
            structure = structure,
            overridesByStudentDocId = uiState.studentFeeOverrides
                .filter { it.schoolId == schoolDocId && it.session.equals(uiState.filter.session, ignoreCase = true) }
                .associateBy { it.studentId },
            receipts = uiState.feeReceipts.filter {
                it.schoolId == schoolDocId && it.session.equals(uiState.filter.session, ignoreCase = true)
            },
            minimumDueAmount = minDueBucket,
            policy = uiState.feePolicies.firstOrNull { it.schoolId == schoolDocId },
            todayIso = todayIso,
            schoolCalendar = uiState.schoolCalendars.firstOrNull {
                it.schoolId == schoolDocId && it.session.equals(uiState.filter.session, ignoreCase = true)
            },
        ).sortedByDescending { it.totalDueAmount }
    }

    val attendanceRisks = remember(
        activeStudents,
        uiState.studentDocIdByLongId,
        uiState.studentAttendanceSheets,
        schoolDocId,
        uiState.filter.session
    ) {
        SuiteErpInsightsEngine.computeAttendanceRisks(
            students = activeStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            sheets = uiState.studentAttendanceSheets,
            activeSchoolDocId = schoolDocId,
            activeSession = uiState.filter.session,
        )
    }

    val testSnapshot = remember(activeStudents, uiState.allMarks) {
        SuiteErpInsightsEngine.computeQuickTestSeriesSnapshot(activeStudents, uiState.allMarks)
    }
    val scoreBands = remember(activeStudents, uiState.allMarks) {
        SuiteErpInsightsEngine.computeScoreBandDistribution(activeStudents, uiState.allMarks)
    }
    val paymentProofs = remember(
        activeStudents,
        uiState.studentDocIdByLongId,
        uiState.cashBookAuditLogs,
        uiState.feeReceipts,
        orgId,
        offlinePrefs,
        livePosts
    ) {
        SuiteErpInsightsEngine.matchPaymentIntentsToStudents(
            students = activeStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            auditLogs = uiState.cashBookAuditLogs,
            posts = livePosts ?: offlinePrefs.loadCommunityPosts(orgId),
            receipts = uiState.feeReceipts
        )
    }

    var ptmDateIso by remember { mutableStateOf(todayIso) }
    var ptmVenue by remember { mutableStateOf(if (env == InstitutionEnvironment.SCHOOL) "Main Campus" else "Batch Hall") }
    var ptmSlotMinutes by remember { mutableIntStateOf(15) }
    var ptmSlotsCount by remember { mutableIntStateOf(6) }
    var selectedPassStudentIdx by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("suite_erp_command_studio"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val duesStudentCount = remember(duesRows) { duesRows.map { it.student.id }.toSet().size }
        val healthSummary = remember(
            activeStudents.size,
            duesStudentCount,
            attendanceRisks.size,
            testSnapshot.totalStudentsScored
        ) {
            SuiteErpInsightsEngine.computeSuiteHealthSummary(
                totalStudents = activeStudents.size,
                studentsWithDuesCount = duesStudentCount,
                attendanceRiskCount = attendanceRisks.size,
                scoredStudentsCount = testSnapshot.totalStudentsScored,
            )
        }
        GlassSurface(
            intensity = GlassIntensity.Regular,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("suite_erp_health_snapshot_card"),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = suiteUiFmt(
                            isHindi,
                            "{0} स्वास्थ्य सारांश",
                            "{0} Health Snapshot",
                            suiteUiStr(isHindi, env.labelHi, env.labelEn)
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                    )
                    StatusChip(
                        label = suiteUiFmt(isHindi, "{0} छात्र", "{0} Students", activeStudents.size),
                        tone = StatusTone.INFO,
                    )
                }
                SuiteErpHealthMeterRow(
                    label = suiteUiStr(isHindi, "शुल्क स्थिति स्पष्ट", "Fee Accounts Clear"),
                    percent = healthSummary.collectionRatePct,
                )
                SuiteErpHealthMeterRow(
                    label = suiteUiStr(isHindi, "नियमित उपस्थिति", "Healthy Attendance"),
                    percent = healthSummary.healthyAttendancePct,
                )
                SuiteErpHealthMeterRow(
                    label = suiteUiStr(isHindi, "परीक्षा अंक कवरेज", "Exam Marks Coverage"),
                    percent = healthSummary.marksCoveragePct,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                suiteUiFmt(isHindi, "फ़ीस रिमाइंडर ({0})", "Fee Reminders ({0})", duesRows.size),
                suiteUiFmt(isHindi, "उपस्थिति जोखिम ({0})", "Attendance Risk ({0})", attendanceRisks.size),
                suiteUiStr(isHindi, "टेस्ट विश्लेषण", "Test Snapshot"),
                suiteUiStr(isHindi, "PTM स्लॉट", "PTM Slots"),
                suiteUiStr(isHindi, "गेट पास जाँच", "Gate Pass"),
            ).forEachIndexed { idx, label ->
                GlassChip(
                    label = label,
                    selected = section == idx,
                    onClick = { section = idx },
                )
            }
        }

        HorizontalDivider()

        when (section) {
            0 -> SuiteErpFeeRemindersSection(
                uiState = uiState,
                activeStudents = activeStudents,
                duesRows = duesRows,
                paymentProofs = paymentProofs,
                verifiedProofRefs = verifiedProofRefs,
                onMarkProofRecorded = { refId -> verifiedProofRefs = verifiedProofRefs + refId },
                feesSearchQuery = feesSearchQuery,
                onFeesSearchQueryChange = { feesSearchQuery = it },
                minDueBucket = minDueBucket,
                onMinDueBucketChange = { minDueBucket = it },
                orgId = orgId,
                schoolName = schoolName,
                upiId = upiId,
                liveSyncRepo = liveSyncRepo,
                coroutineScope = coroutineScope,
                isHindi = isHindi,
            )

            1 -> SuiteErpAttendanceRiskSection(
                attendanceRisks = attendanceRisks,
                riskSearchQuery = riskSearchQuery,
                onRiskSearchQueryChange = { riskSearchQuery = it },
                schoolName = schoolName,
                isHindi = isHindi,
            )

            2 -> SuiteErpTestSnapshotSection(
                testSnapshot = testSnapshot,
                scoreBands = scoreBands,
                env = env,
                schoolName = schoolName,
                isHindi = isHindi,
            )

            3 -> SuiteErpPtmSlotsSection(
                ptmDateIso = ptmDateIso,
                onPtmDateIsoChange = { ptmDateIso = it },
                ptmVenue = ptmVenue,
                onPtmVenueChange = { ptmVenue = it },
                ptmSlotMinutes = ptmSlotMinutes,
                onPtmSlotMinutesChange = { ptmSlotMinutes = it },
                ptmSlotsCount = ptmSlotsCount,
                onPtmSlotsCountChange = { ptmSlotsCount = it },
                orgId = orgId,
                schoolName = schoolName,
                actorName = actorName,
                offlinePrefs = offlinePrefs,
                liveSyncRepo = liveSyncRepo,
                coroutineScope = coroutineScope,
                existingResources = existingResources,
                onResourcesUpdated = onResourcesUpdated,
                isHindi = isHindi,
            )

            else -> SuiteErpGatePassSection(
                activeStudents = activeStudents,
                gateSearchQuery = gateSearchQuery,
                onGateSearchQueryChange = { gateSearchQuery = it },
                selectedPassStudentIdx = selectedPassStudentIdx,
                onSelectPassStudentIdx = { selectedPassStudentIdx = it },
                schoolName = schoolName,
                todayIso = todayIso,
                isHindi = isHindi,
            )
        }
    }
}

@Composable
internal fun SuiteErpHealthMeterRow(
    label: String,
    percent: Int,
) {
    val safePct = percent.coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
            )
            Text(
                text = "$safePct%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        LinearProgressIndicator(
            progress = { safePct / 100f },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
