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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.theme.AppTheme
import com.example.ui.designsystem.StatusChip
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isHi) "छात्र डेटा समीक्षा व विलोपन (केवल स्वामी)" else "Review & Erase Student Data (Owner Only)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("privacy_erasure_wizard_content"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!uiState.isOwner) {
                    StatusMessageBox(
                        tone = StatusMessageTone.DANGER,
                        message = if (isHi) "यह उपकरण केवल संगठन स्वामी (Owner) के लिए है।" else "Only the Organisation Owner can run student erasure."
                    )
                    return@Column
                }

                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    message = if (isHi) PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_HI else PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_EN
                )

                if (errorMessage != null) {
                    StatusMessageBox(tone = StatusMessageTone.DANGER, message = errorMessage!!)
                }

                // Step 1: Pick Student
                Text(
                    text = if (isHi) "1. छात्र चुनें" else "1. Select Student",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                if (preselectedStudent == null) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(if (isHi) "नाम / प्रवेश संख्या खोजें" else "Search student name or admission no.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        matchingStudents.forEach { st ->
                            val statusTag = if (com.example.domain.StudentLifecycle.isActive(st)) "Active" else "Left"
                            FilterChip(
                                selected = selectedStudent?.id == st.id,
                                onClick = {
                                    selectedStudent = st
                                    previewPlan = null
                                    lastResult = null
                                },
                                label = { Text("${st.name} (${st.className} • $statusTag)") }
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
                    text = if (isHi) "2. विलोपन विकल्प" else "2. Erasure Options",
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
                            text = if (isHi) "शुल्क खाता व रसीद संख्या सुरक्षित रखें" else "Keep fee ledger & receipt numbering",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (isHi) "डिफ़ॉल्ट चालू: रसीदों में नाम 'Former student #XXXX' से बदला जाएगा।"
                            else "Default ON: replaces name on receipts with 'Former student #XXXX'.",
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
                        text = if (isHi) "परीक्षा अंक भी हटाएँ" else "Also delete academic marks",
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
                        text = if (isHi) "केवल ड्राई-रन पूर्वावलोकन (कुछ नहीं बदलेगा)" else "Dry-run preview only (writes nothing)",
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
                    Text(if (isHi) "योजना की जाँच व पूर्वावलोकन करें" else "Inspect & Preview Exact Plan")
                }

                previewPlan?.let { plan ->
                    HorizontalDivider()
                    Text(
                        text = (if (isHi) "3. पूर्वावलोकन योजना — " else "3. Exact Plan — ") +
                            "${plan.actions.size} step(s), ${plan.totalPlannedDocOps} doc op(s)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    StatusChip(
                        text = (if (isHi) "नया लेबल: " else "Anonymised label: ") + plan.anonymisedDisplayLabel,
                        tone = StatusMessageTone.INFO
                    )
                    plan.actions.forEach { act ->
                        Text(
                            text = "• ${act.stepIndex + 1}. ${if (isHi) act.descriptionHi else act.descriptionEn}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (!dryRunMode) {
                        HorizontalDivider()
                        Text(
                            text = if (isHi) "4. बैकअप व स्वामी पुष्टि" else "4. Backup Gate & Owner Confirmation",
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
                            Text(if (isHi) "पहले बैकअप निर्यात खोलें" else "Open Backup Export First")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = backupConfirmed,
                                onCheckedChange = { backupConfirmed = it },
                                modifier = Modifier.testTag("erasure_backup_checkbox")
                            )
                            Text(
                                text = if (isHi) "मैंने हाल ही में बैकअप लिया है / मेरे पास अपना बैकअप है।"
                                else "I have completed a recent backup / I have my own backup.",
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
                                text = if (isHi) "स्वामी पुष्टि ($ownerEmail): मैं समझता/समझती हूँ कि यह क्रिया वापस नहीं ली जा सकती।"
                                else "Owner confirmation ($ownerEmail): I understand this cannot be undone.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedTextField(
                            value = typedConfirmation,
                            onValueChange = { typedConfirmation = it.take(12) },
                            label = { Text(if (isHi) "पुष्टि के लिए ERASE टाइप करें" else "Type ERASE to confirm") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("erasure_type_confirm_input")
                        )
                    }
                }

                lastResult?.let { res ->
                    StatusMessageBox(
                        tone = if (res.completed) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING,
                        title = if (res.dryRun) {
                            if (isHi) "ड्राई-रन पूर्ण (कोई डेटा नहीं बदला)" else "Dry-Run Complete (Zero Writes)"
                        } else if (res.completed) {
                            if (isHi) "विलोपन पूर्ण (गणना ऑडिट लॉग सहेजा गया)" else "Erasure Complete (Counts-Only Audit Logged)"
                        } else {
                            if (isHi) "प्रक्रिया रोकी गई — आगे से जारी रखें" else "Paused — Ready to Resume"
                        },
                        message = res.auditSummaryCountsOnly.ifBlank { "No document operations required." }
                    )
                    if (res.cancelled && previewPlan != null) {
                        Button(
                            onClick = {
                                viewModel?.executeStudentErasurePlan(previewPlan!!, resumeFromStepIndex = res.nextResumeStepIndex) { nextRes, err ->
                                    lastResult = nextRes
                                    errorMessage = err
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHi) "रोके गए चरण से जारी रखें" else "Resume from Step ${res.nextResumeStepIndex + 1}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (uiState.isOwner) {
                Button(
                    enabled = canExecuteLive,
                    onClick = {
                        val plan = previewPlan ?: return@Button
                        viewModel?.executeStudentErasurePlan(plan, resumeFromStepIndex = 0) { res, err ->
                            lastResult = res
                            errorMessage = err
                        }
                    },
                    colors = if (dryRunMode) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
                        containerColor = colors.negativeAmount,
                        contentColor = colors.onNegativeAmount
                    ),
                    modifier = Modifier.testTag("erasure_execute_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (dryRunMode) (if (isHi) "ड्राई-रन चलाएँ" else "Run Dry-Run")
                        else (if (isHi) "स्थायी रूप से मिटाएँ" else "Erase / Anonymise Now")
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHi) "बंद करें" else "Close")
            }
        }
    )
}
