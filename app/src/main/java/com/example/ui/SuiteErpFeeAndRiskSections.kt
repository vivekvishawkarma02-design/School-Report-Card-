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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.AttendanceRiskRow
import com.example.domain.PendingPaymentProofMatch
import com.example.domain.PhoneNormalizer
import com.example.domain.PhoneValidationResult
import com.example.domain.StudentDuesListRow
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.UpiPaymentEngine
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.LocalFeedbackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuiteErpFeeRemindersSection(
    uiState: SchoolUiState,
    activeStudents: List<StudentEntity>,
    duesRows: List<StudentDuesListRow>,
    paymentProofs: List<PendingPaymentProofMatch>,
    verifiedProofRefs: Set<String>,
    onMarkProofRecorded: (String) -> Unit,
    feesSearchQuery: String,
    onFeesSearchQueryChange: (String) -> Unit,
    minDueBucket: Int,
    onMinDueBucketChange: (Int) -> Unit,
    orgId: String,
    schoolName: String,
    upiId: String,
    liveSyncRepo: SuiteLiveSyncRepository,
    coroutineScope: CoroutineScope,
    isHindi: Boolean,
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val filteredDues = duesRows.filter { row ->
        val q = feesSearchQuery.trim()
        q.isBlank() ||
            row.student.name.contains(q, ignoreCase = true) ||
            row.student.admNo.contains(q, ignoreCase = true)
    }
    val totalRecoverable = filteredDues.sumOf { it.totalDueAmount }

    GlassTextField(
        value = feesSearchQuery,
        onValueChange = { onFeesSearchQueryChange(it.take(40)) },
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
                    Icon(Icons.Default.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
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
                                        stuDocId.isBlank() || !UpiPaymentEngine.isValidUpiVpa(cleanVpa) -> feedback.showError(
                                            suiteUiStr(isHindi, "दर्ज करने से पहले छात्र मिलान और मान्य स्कूल UPI आईडी सेट करें।", "Link student and configure a valid school UPI ID before recording.")
                                        )
                                        else -> {
                                            val amountPaise = proof.amountRupees * 100L
                                            val encodedRef = Uri.encode(proof.refId)
                                            val upiUri = "upi://pay?pa=${Uri.encode(cleanVpa)}&am=${proof.amountRupees}&tn=$encodedRef"
                                            coroutineScope.launch {
                                                liveSyncRepo.verifyOnlineFeeGatewayIntent(
                                                    orgId = orgId,
                                                    studentId = stuDocId,
                                                    referenceId = proof.refId,
                                                    amountPaise = amountPaise,
                                                    upiUri = upiUri
                                                ).onSuccess { resultStatus ->
                                                    onMarkProofRecorded(proof.refId)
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
        listOf(
            1 to suiteUiStr(isHindi, "सभी बकाया", "All Dues"),
            1000 to "₹1,000+",
            5000 to "₹5,000+"
        ).forEach { (minAmt, label) ->
            GlassChip(
                label = label,
                selected = minDueBucket == minAmt,
                onClick = { onMinDueBucketChange(minAmt) },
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

@Composable
internal fun SuiteErpAttendanceRiskSection(
    attendanceRisks: List<AttendanceRiskRow>,
    riskSearchQuery: String,
    onRiskSearchQueryChange: (String) -> Unit,
    schoolName: String,
    isHindi: Boolean,
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val filteredRisks = attendanceRisks.filter { risk ->
        val q = riskSearchQuery.trim()
        q.isBlank() ||
            risk.studentName.contains(q, ignoreCase = true) ||
            risk.classLabel.contains(q, ignoreCase = true)
    }

    GlassTextField(
        value = riskSearchQuery,
        onValueChange = { onRiskSearchQueryChange(it.take(40)) },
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
                        tone = if (risk.severity == AttendanceRiskRow.RiskSeverity.CRITICAL) {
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
