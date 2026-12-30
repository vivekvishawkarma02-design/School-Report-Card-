package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.StudentErasureExecutionResult
import com.example.domain.StudentErasureOptions
import com.example.domain.StudentErasurePlan
import com.example.ui.design.AppDialog
import com.example.ui.design.FormField
import com.example.ui.theme.AppTheme
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusChip
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone

/**
 * TASK M6 Part 4 — Owner-only "Review & Erase" Wizard Dialog.
 *
 * Guarantees:
 * - Strictly Owner-gated.
 * - `keepFeeLedgerAndReceipts = true` default ON (receipt numbering preserved, name replaced with `"Former student #<last4>"`).
 * - Backup gate before live execution (encourages Backup Export or explicit confirmation).
 * - Inspectable dry-run preview before execution.
 * - Typed confirmation (`ERASE`) + signed-in Owner email/name acknowledgment.
 * - Resumable if cancelled mid-way; writes counts-only audit log (zero PII).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivacyErasureWizardDialog(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    preselectedStudent: StudentEntity? = null,
    onOpenBackupExport: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val isHi = uiState.phase10HindiLabels
    val colors = AppTheme.colors

    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id) {
        uiState.allStudents
            .filter { it.schoolId == uiState.activeSchool.id }
            .sortedWith(compareBy<StudentEntity> { com.example.domain.StudentLifecycle.isActive(it) }.thenBy { it.name.lowercase() })
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStudent by remember { mutableStateOf(preselectedStudent) }
    var keepFeeReceipts by remember { mutableStateOf(true) }
    var includeMarksDeletion by remember { mutableStateOf(false) }
    var dryRunMode by remember { mutableStateOf(false) }
    var backupConfirmed by remember { mutableStateOf(false) }
    var ownerReconfirmChecked by remember { mutableStateOf(false) }
    var typedConfirmation by remember { mutableStateOf("") }

    var previewPlan by remember { mutableStateOf<StudentErasurePlan?>(null) }
    var lastResult by remember { mutableStateOf<StudentErasureExecutionResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val matchingStudents = remember(schoolStudents, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) schoolStudents.take(8)
        else schoolStudents.filter {
            it.name.lowercase().contains(q) || it.admNo.lowercase().contains(q) || it.className.lowercase().contains(q)
        }.take(8)
    }

    val ownerEmail = uiState.currentMember?.email?.ifBlank { uiState.currentMember.name } ?: uiState.currentMember?.name.orEmpty()
    val canExecuteLive = previewPlan != null &&
        (dryRunMode || (backupConfirmed && ownerReconfirmChecked && typedConfirmation.trim().equals("ERASE", ignoreCase = true)))

    AppDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHi, "छात्र डेटा समीक्षा व विलोपन (केवल स्वामी)", "Review & Erase Student Data (Owner Only)"),
        confirmLabel = when {
            !uiState.isOwner -> suiteUiStr(isHi, "बंद करें", "Close")
            dryRunMode -> suiteUiStr(isHi, "ड्राई-रन चलाएँ", "Run Dry-Run")
            else -> suiteUiStr(isHi, "स्थायी रूप से मिटाएँ", "Erase / Anonymise Now")
        },
        onConfirm = {
            if (!uiState.isOwner) {
                onDismiss()
            } else {
                val plan = previewPlan ?: return@AppDialog
                viewModel?.executeStudentErasurePlan(plan, resumeFromStepIndex = 0) { res, err ->
                    lastResult = res
                    errorMessage = err
                }
            }
        },
        dismissLabel = if (uiState.isOwner) (suiteUiStr(isHi, "बंद करें", "Close")) else null,
        confirmEnabled = if (uiState.isOwner) canExecuteLive else true,
        destructive = uiState.isOwner && !dryRunMode,
        isHindi = isHi,
        confirmTestTag = if (uiState.isOwner) "erasure_execute_button" else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("privacy_erasure_wizard_content"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!uiState.isOwner) {
                StatusMessageBox(
                    tone = StatusMessageTone.DANGER,
                    message = suiteUiStr(isHi, "यह उपकरण केवल संस्था स्वामी के लिए है।", "Only the Organisation Owner can run student erasure.")
                )
                return@Column
            }

            StatusMessageBox(
                tone = StatusMessageTone.WARNING,
                message = suiteUiStr(isHi, PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_HI, PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_EN)
            )

            errorMessage?.let { err ->
                StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
            }

            // Step 1: Pick Student
            Text(
                text = suiteUiStr(isHi, "1. छात्र चुनें", "1. Select Student"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            if (preselectedStudent == null) {
                FormField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = suiteUiStr(isHi, "नाम / प्रवेश संख्या खोजें", "Search student name or admission no."),
                    isHindi = isHi
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    matchingStudents.forEach { st ->
                        val statusTag = if (com.example.domain.StudentLifecycle.isActive(st)) {
                            suiteUiStr(isHi, "सक्रिय", "Active")
                        } else {
                            suiteUiStr(isHi, "छोड़ा", "Left")
                        }
                        GlassChip(
                            label = "${st.name} (${st.className} • $statusTag)",
                            selected = selectedStudent?.id == st.id,
                            onClick = {
                                selectedStudent = st
                                previewPlan = null
                                lastResult = null
                            }
                        )
                    }
                }
            } else {
                StatusChip(
                    text = "${preselectedStudent.name} (${preselectedStudent.className} • ${preselectedStudent.admNo})",
                    tone = StatusMessageTone.INFO
                )
            }

            // Step 2: Options
            HorizontalDivider()
            Text(
                text = suiteUiStr(isHi, "2. विलोपन विकल्प", "2. Erasure Options"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = suiteUiStr(isHi, "शुल्क खाता व रसीद संख्या सुरक्षित रखें", "Keep fee ledger & receipt numbering"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = suiteUiStr(isHi, "डिफ़ॉल्ट चालू: रसीदों में नाम 'Former student #XXXX' से बदला जाएगा।", "Default ON: replaces name on receipts with 'Former student #XXXX'."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = keepFeeReceipts,
                    onCheckedChange = {
                        keepFeeReceipts = it
                        previewPlan = null
                    },
                    modifier = Modifier.testTag("erasure_keep_fee_switch")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = suiteUiStr(isHi, "परीक्षा अंक भी हटाएँ", "Also delete academic marks"),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = includeMarksDeletion,
                    onCheckedChange = {
                        includeMarksDeletion = it
                        previewPlan = null
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = suiteUiStr(isHi, "केवल ड्राई-रन पूर्वावलोकन (कुछ नहीं बदलेगा)", "Dry-run preview only (writes nothing)"),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = dryRunMode,
                    onCheckedChange = {
                        dryRunMode = it
                        previewPlan = null
                    },
                    modifier = Modifier.testTag("erasure_dry_run_switch")
                )
            }

            // Step 3: Inspect & Preview Plan
            OutlinedButton(
                enabled = selectedStudent != null,
                onClick = {
                    val st = selectedStudent ?: return@OutlinedButton
                    errorMessage = null
                    viewModel?.prepareStudentErasurePlan(
                        student = st,
                        options = StudentErasureOptions(
                            keepFeeLedgerAndReceipts = keepFeeReceipts,
                            dryRun = dryRunMode,
                            backupConfirmed = backupConfirmed,
                            includeMarksDeletion = includeMarksDeletion
                        )
                    ) { plan, err ->
                        previewPlan = plan
                        errorMessage = err
                        lastResult = null
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("erasure_preview_plan_button")
            ) {
                Icon(Icons.Default.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(suiteUiStr(isHi, "योजना की जाँच व पूर्वावलोकन करें", "Inspect & Preview Exact Plan"))
            }

            previewPlan?.let { plan ->
                HorizontalDivider()
                Text(
                    text = suiteUiFmt(
                        isHi,
                        "3. पूर्वावलोकन योजना — {0} चरण, {1} दस्तावेज़ कार्य",
                        "3. Exact Plan — {0} step(s), {1} doc op(s)",
                        plan.actions.size,
                        plan.totalPlannedDocOps
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                StatusChip(
                    text = (suiteUiStr(isHi, "नया लेबल: ", "Anonymised label: ")) + plan.anonymisedDisplayLabel,
                    tone = StatusMessageTone.INFO
                )
                plan.actions.forEach { act ->
                    Text(
                        text = "• ${act.stepIndex + 1}. ${suiteUiStr(isHi, act.descriptionHi, act.descriptionEn)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (!dryRunMode) {
                    HorizontalDivider()
                    Text(
                        text = suiteUiStr(isHi, "4. बैकअप व स्वामी पुष्टि", "4. Backup Gate & Owner Confirmation"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = onOpenBackupExport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(suiteUiStr(isHi, "पहले बैकअप निर्यात खोलें", "Open Backup Export First"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = backupConfirmed,
                            onCheckedChange = { backupConfirmed = it },
                            modifier = Modifier.testTag("erasure_backup_checkbox")
                        )
                        Text(
                            text = suiteUiStr(isHi, "मैंने हाल ही में बैकअप लिया है / मेरे पास अपना बैकअप है।", "I have completed a recent backup / I have my own backup."),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = ownerReconfirmChecked,
                            onCheckedChange = { ownerReconfirmChecked = it },
                            modifier = Modifier.testTag("erasure_owner_reconfirm_checkbox")
                        )
                        Text(
                            text = suiteUiFmt(
                                isHi,
                                "स्वामी पुष्टि ({0}): मैं समझता/समझती हूँ कि यह क्रिया वापस नहीं ली जा सकती।",
                                "Owner confirmation ({0}): I understand this cannot be undone.",
                                ownerEmail
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    FormField(
                        value = typedConfirmation,
                        onValueChange = { typedConfirmation = it.take(12) },
                        label = suiteUiStr(isHi, "पुष्टि के लिए ERASE टाइप करें", "Type ERASE to confirm"),
                        isHindi = isHi,
                        fieldTestTag = "erasure_type_confirm_input"
                    )
                }
            }

            lastResult?.let { res ->
                StatusMessageBox(
                    tone = if (res.completed) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING,
                    title = if (res.dryRun) {
                        suiteUiStr(isHi, "ड्राई-रन पूर्ण (कोई डेटा नहीं बदला)", "Dry-Run Complete (Zero Writes)")
                    } else if (res.completed) {
                        suiteUiStr(isHi, "विलोपन पूर्ण (गणना ऑडिट लॉग सहेजा गया)", "Erasure Complete (Counts-Only Audit Logged)")
                    } else {
                        suiteUiStr(isHi, "प्रक्रिया रोकी गई — आगे से जारी रखें", "Paused — Ready to Resume")
                    },
                    message = res.auditSummaryCountsOnly.ifBlank {
                        suiteUiStr(isHi, "किसी दस्तावेज़ कार्रवाई की आवश्यकता नहीं है।", "No document operations required.")
                    }
                )
                val planToResume = previewPlan
                if (res.cancelled && planToResume != null) {
                    Button(
                        onClick = {
                            viewModel?.executeStudentErasurePlan(planToResume, resumeFromStepIndex = res.nextResumeStepIndex) { nextRes, err ->
                                lastResult = nextRes
                                errorMessage = err
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(suiteUiFmt(isHi, "चरण {0} से जारी रखें", "Resume from Step {0}", res.nextResumeStepIndex + 1))
                    }
                }
            }
        }
    }
}
