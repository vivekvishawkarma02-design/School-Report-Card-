package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.InstitutionEnvironment
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PhoneNormalizer
import com.example.domain.PhoneValidationResult
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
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
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Round 4 ERP Command Studio (Tab 7 inside SuiteCommunityAndAiModal):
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
    livePosts: List<com.example.domain.SuiteCommunityPost>? = null,
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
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
            0 -> {
                val filteredDues = duesRows.filter { row ->
                    val q = feesSearchQuery.trim()
                    q.isBlank() ||
                        row.student.name.contains(q, ignoreCase = true) ||
                        row.student.admNo.contains(q, ignoreCase = true)
                }
                val totalRecoverable = filteredDues.sumOf { it.totalDueAmount }
                GlassTextField(
                    value = feesSearchQuery,
                    onValueChange = { feesSearchQuery = it.take(40) },
                    label = suiteUiStr(isHindi, "छात्र या प्रवेश नं. खोजें", "Search defaulter (name / adm no.)"),
                    leadingIcon = Icons.Default.Search,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (paymentProofs.isNotEmpty()) {
                    GlassSurface(
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("erp_upi_proof_queue_card")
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
                                    text = suiteUiFmt(isHindi, "ऑनलाइन UPI भुगतान प्रमाण कतार ({0})", "Online UPI Payment Proofs ({0})", paymentProofs.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                                androidx.compose.material3.Icon(Icons.Default.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            paymentProofs.take(4).forEach { proof ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${proof.studentName} · #${proof.refId}${if (proof.amountRupees > 0) " · ₹${proof.amountRupees}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    )
                                    if (proof.verifiedInLedger) {
                                        StatusChip(
                                            label = suiteUiStr(isHindi, "मिलान ✓", "Matched ✓"),
                                            tone = StatusTone.SUCCESS,
                                            leadingIcon = Icons.Default.CheckCircle
                                        )
                                    } else if (proof.refId in verifiedProofRefs) {
                                        StatusChip(
                                            label = suiteUiStr(isHindi, "दर्ज (पुष्टि नहीं)", "Recorded"),
                                            tone = StatusTone.INFO
                                        )
                                    } else {
                                        GlassChip(
                                            label = suiteUiStr(isHindi, "दर्ज करें", "Record"),
                                            selected = false,
                                            onClick = {
                                                val matchedStu = activeStudents.firstOrNull {
                                                    it.name.equals(proof.studentName, ignoreCase = true) ||
                                                        (proof.studentId.isNotBlank() && it.admNo.equals(proof.studentId, ignoreCase = true))
                                                }
                                                val stuDocId = matchedStu?.let { uiState.studentDocIdByLongId[it.id] }.orEmpty()
                                                val cleanVpa = upiId.trim()
                                                when {
                                                    proof.amountRupees <= 0 -> feedback.showError(
                                                        suiteUiStr(isHindi, "प्रमाण संदेश में सही राशि (₹) नहीं मिली — मैनुअल फ़ीस डेस्क से दर्ज करें।", "No valid rupee amount found in proof — record manually via Fee Desk.")
                                                    )
                                                    stuDocId.isBlank() || !com.example.domain.UpiPaymentEngine.isValidUpiVpa(cleanVpa) -> feedback.showError(
                                                        suiteUiStr(isHindi, "दर्ज करने से पहले छात्र मिलान और मान्य स्कूल UPI आईडी सेट करें।", "Link student and configure a valid school UPI ID before recording.")
                                                    )
                                                    else -> {
                                                        val amountPaise = proof.amountRupees * 100L
                                                        val encodedRef = android.net.Uri.encode(proof.refId)
                                                        val upiUri = "upi://pay?pa=${android.net.Uri.encode(cleanVpa)}&am=${proof.amountRupees}&tn=$encodedRef"
                                                        coroutineScope.launch {
                                                            liveSyncRepo.verifyOnlineFeeGatewayIntent(
                                                                orgId = orgId,
                                                                studentId = stuDocId,
                                                                referenceId = proof.refId,
                                                                amountPaise = amountPaise,
                                                                upiUri = upiUri
                                                            ).onSuccess { resultStatus ->
                                                                verifiedProofRefs = verifiedProofRefs + proof.refId
                                                                feedback.showSuccess(
                                                                    suiteUiFmt(isHindi, "सूचना दर्ज ({0}) — यह बैंक से भुगतान की पुष्टि नहीं है।", "Recorded ({0}) — this is not bank payment confirmation.", resultStatus)
                                                                )
                                                            }.onFailure { err ->
                                                                feedback.showError(
                                                                    suiteUiFmt(isHindi, "दर्ज नहीं हो सका: {0}", "Record failed: {0}", err.message ?: suiteUiStr(isHindi, "ऑफ़लाइन", "Offline"))
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("erp_verify_proof_btn_${proof.refId}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(1 to "All Dues", 1000 to "₹1,000+", 5000 to "₹5,000+").forEach { (minAmt, label) ->
                        GlassChip(
                            label = label,
                            selected = minDueBucket == minAmt,
                            onClick = { minDueBucket = minAmt },
                        )
                    }
                    StatusChip(
                        label = suiteUiFmt(isHindi, "कुल बकाया: ₹{0}", "Total: ₹{0}", totalRecoverable),
                        tone = if (totalRecoverable > 0) StatusTone.WARNING else StatusTone.SUCCESS,
                    )
                }
                if (filteredDues.isEmpty()) {
                    Text(
                        text = suiteUiStr(isHindi, "इस फ़िल्टर में कोई बकाया छात्र नहीं मिला।", "No students with pending dues match this filter."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                filteredDues.take(8).forEach { row ->
                    val classLabel = listOf(row.student.className, row.student.section).filter { it.isNotBlank() }.joinToString("-")
                    val msg = SuiteErpInsightsEngine.buildFeeReminderMessage(
                        schoolName = schoolName,
                        studentName = row.student.name,
                        classLabel = classLabel,
                        dueRupees = row.totalDueAmount,
                        dueMonths = row.dueMonths,
                        upiId = upiId,
                        isHindi = isHindi,
                    )
                    GlassSurface(
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${row.student.name} ($classLabel)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                StatusChip(label = "₹${row.totalDueAmount}", tone = StatusTone.WARNING)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GlassChip(
                                    label = suiteUiStr(isHindi, "रिमाइंडर शेयर", "Share Reminder"),
                                    selected = false,
                                    leadingIcon = Icons.Default.Share,
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Fee Reminder - ${row.student.name}")
                                            putExtra(Intent.EXTRA_TEXT, msg)
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                                            .onFailure {
                                                feedback.showError(suiteUiStr(isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share reminder."))
                                            }
                                    },
                                )
                                val waCheck = PhoneNormalizer.normalizeIndianMobile(row.student.mobile)
                                if (waCheck is PhoneValidationResult.Valid && waCheck.waMeDigits.isNotBlank()) {
                                    GlassChip(
                                        label = "WhatsApp",
                                        selected = false,
                                        onClick = {
                                            val waUrl = PhoneNormalizer.buildWaMeLink(waCheck.waMeDigits, msg)
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val filteredRisks = attendanceRisks.filter { risk ->
                    val q = riskSearchQuery.trim()
                    q.isBlank() ||
                        risk.studentName.contains(q, ignoreCase = true) ||
                        risk.classLabel.contains(q, ignoreCase = true)
                }
                GlassTextField(
                    value = riskSearchQuery,
                    onValueChange = { riskSearchQuery = it.take(40) },
                    label = suiteUiStr(isHindi, "छात्र या कक्षा खोजें", "Filter risk list (student / class)"),
                    leadingIcon = Icons.Default.Search,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filteredRisks.isEmpty()) {
                    Text(
                        text = suiteUiStr(isHindi, "सभी अंकित छात्र 85% या अधिक उपस्थिति पर हैं।", "No attendance risk alerts yet (all marked students >= 85% or sheets not synced)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                filteredRisks.take(8).forEach { risk ->
                    GlassSurface(
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${risk.studentName} (${risk.classLabel})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                )
                                StatusChip(
                                    label = "${"%.1f".format(risk.percentage)}%",
                                    tone = if (risk.severity == com.example.domain.AttendanceRiskRow.RiskSeverity.CRITICAL) {
                                        StatusTone.ERROR
                                    } else {
                                        StatusTone.WARNING
                                    },
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (risk.percentage.toFloat() / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "अभिभावक सूचना भेजें", "Share Advisory"),
                                selected = false,
                                leadingIcon = Icons.Default.Share,
                                onClick = {
                                    val text = SuiteErpInsightsEngine.buildAttendanceRiskAdvisory(schoolName, risk, isHindi)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                                        .onFailure {
                                            feedback.showError(suiteUiStr(isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share advisory."))
                                        }
                                },
                            )
                        }
                    }
                }
            }

            2 -> {
                if (testSnapshot.totalStudentsScored == 0) {
                    Text(
                        text = suiteUiStr(isHindi, "विश्लेषण के लिए अभी अंक दर्ज नहीं किए गए हैं।", "No marks recorded yet for this session to summarize."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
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
            }

            3 -> {
                GlassTextField(
                    value = ptmDateIso,
                    onValueChange = { ptmDateIso = it.take(16) },
                    label = suiteUiStr(isHindi, "PTM बैठक तिथि", "PTM Meeting Date"),
                    modifier = Modifier.fillMaxWidth(),
                )
                GlassTextField(
                    value = ptmVenue,
                    onValueChange = { ptmVenue = it.take(40) },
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
                            onClick = { ptmSlotMinutes = mins },
                        )
                    }
                    listOf(4, 6, 8).forEach { cnt ->
                        GlassChip(
                            label = suiteUiFmt(isHindi, "{0} स्लॉट", "{0} slots", cnt),
                            selected = ptmSlotsCount == cnt,
                            onClick = { ptmSlotsCount = cnt },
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

            else -> {
                val filteredGateStudents = activeStudents.filter { stu ->
                    val q = gateSearchQuery.trim()
                    q.isBlank() || stu.name.contains(q, ignoreCase = true) || stu.admNo.contains(q, ignoreCase = true)
                }
                GlassTextField(
                    value = gateSearchQuery,
                    onValueChange = {
                        gateSearchQuery = it.take(40)
                        selectedPassStudentIdx = 0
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
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        filteredGateStudents.take(6).forEachIndexed { idx, stu ->
                            GlassChip(
                                label = stu.name.substringBefore(" "),
                                selected = selectedPassStudentIdx == idx,
                                onClick = { selectedPassStudentIdx = idx },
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
                                androidx.compose.material3.Icon(Icons.Default.QrCode2, contentDescription = null)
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
            }
        }
    }
}

@Composable
private fun SuiteErpHealthMeterRow(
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
