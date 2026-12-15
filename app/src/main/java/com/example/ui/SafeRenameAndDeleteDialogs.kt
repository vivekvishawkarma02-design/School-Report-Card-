package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CurrentSessionPropagationPlan
import com.example.domain.EntityLinkedRecordsSummary
import com.example.domain.NameAliasResolver
import com.example.domain.NameAliasSet
import com.example.domain.LeaveSubDateUtils
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import kotlin.math.ceil

@Composable
fun SafeRenameAliasDialog(
    title: String,
    entityLabel: String,
    oldName: String,
    targetType: RenameTargetType,
    existingCurrentNames: List<String>,
    aliasSet: NameAliasSet,
    classNameScope: String = "",
    uppercaseResult: Boolean = false,
    isAdmin: Boolean,
    confirmLabel: String = "Rename with Alias",
    onConfirmRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var inputName by remember(oldName) { mutableStateOf(oldName) }
    val normalizedCandidate = remember(inputName, uppercaseResult) {
        val t = inputName.trim()
        if (uppercaseResult) t.uppercase() else t
    }
    val validation = remember(normalizedCandidate, oldName, existingCurrentNames, aliasSet, targetType, classNameScope) {
        NameAliasResolver.validateNameOrRename(
            targetType = targetType,
            oldName = oldName,
            newName = normalizedCandidate,
            existingCurrentNames = existingCurrentNames,
            aliasSet = aliasSet,
            classNameScope = classNameScope
        )
    }
    val unchanged = normalizedCandidate.equals(oldName.trim(), ignoreCase = true)

    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = { onConfirmRename(normalizedCandidate) },
        confirmEnabled = isAdmin && !unchanged && normalizedCandidate.isNotBlank() && validation.isAllowed,
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "n5_rename_confirm_btn",
        dismissTestTag = "n5_rename_cancel_btn",
        modifier = Modifier.testTag("n5_rename_alias_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Saves an alias ($oldName → new name) so past marks, fee structures, timetable, attendance & report cards keep working without altering legal/past history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (!isAdmin) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Owner permission required to rename $entityLabel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        GlassTextField(
            value = inputName,
            onValueChange = { inputName = it },
            label = "New $entityLabel Name",
            singleLine = true,
            enabled = isAdmin,
            modifier = Modifier.testTag("n5_rename_new_name_input")
        )

        if (!unchanged && !validation.isAllowed && validation.blockingReason != null) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("n5_rename_blocking_error")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = validation.blockingReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        } else if (!unchanged && validation.warningMessage != null) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("n5_rename_warning_banner")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = validation.warningMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionRenamePickerDialog(
    schoolName: String,
    classes: List<String>,
    sectionsProvider: (String) -> List<String>,
    aliasSet: NameAliasSet,
    isAdmin: Boolean,
    onConfirmSectionRename: (className: String, oldSection: String, newSection: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedClass by remember(classes) { mutableStateOf("") } // "" means All classes
    val availableSections = remember(selectedClass, classes) {
        if (selectedClass.isNotBlank()) sectionsProvider(selectedClass)
        else (classes.flatMap { sectionsProvider(it) } + listOf("A", "B", "C")).distinct().sorted()
    }
    var oldSectionInput by remember(selectedClass) {
        mutableStateOf(availableSections.firstOrNull() ?: "A")
    }
    var newSectionInput by remember { mutableStateOf("") }

    val cleanOld = oldSectionInput.trim().uppercase()
    val cleanNew = newSectionInput.trim().uppercase()
    val validation = remember(cleanOld, cleanNew, availableSections, aliasSet, selectedClass) {
        if (cleanNew.isBlank()) null
        else NameAliasResolver.validateNameOrRename(
            targetType = RenameTargetType.SECTION,
            oldName = cleanOld,
            newName = cleanNew,
            existingCurrentNames = availableSections,
            aliasSet = aliasSet,
            classNameScope = selectedClass
        )
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Rename Section ($schoolName)",
        confirmLabel = "Save Section Alias",
        onConfirm = { onConfirmSectionRename(selectedClass, cleanOld, cleanNew) },
        confirmEnabled = isAdmin && cleanOld.isNotBlank() && cleanNew.isNotBlank() &&
            cleanOld != cleanNew && validation?.isAllowed == true,
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        modifier = Modifier.testTag("n5_section_rename_dialog")
    ) {
        if (!isAdmin) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Owner permission required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        Text("Scope Class (optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(
                label = "All Classes",
                selected = selectedClass.isBlank(),
                onClick = { selectedClass = "" }
            )
            classes.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = selectedClass.equals(cls, ignoreCase = true),
                    onClick = { selectedClass = cls }
                )
            }
        }

        Text("Old Section", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            availableSections.forEach { sec ->
                GlassChip(
                    label = sec,
                    selected = cleanOld == sec.uppercase(),
                    onClick = { oldSectionInput = sec.uppercase() }
                )
            }
        }
        GlassTextField(
            value = oldSectionInput,
            onValueChange = { oldSectionInput = it },
            label = "Current Section Name",
            singleLine = true,
            enabled = isAdmin
        )
        GlassTextField(
            value = newSectionInput,
            onValueChange = { newSectionInput = it },
            label = "New Section Name (e.g. ROSE, A1)",
            singleLine = true,
            enabled = isAdmin,
            modifier = Modifier.testTag("n5_section_new_name_input")
        )

        if (validation != null && !validation.isAllowed && validation.blockingReason != null) {
            Text(
                text = validation.blockingReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (validation?.warningMessage != null) {
            Text(
                text = validation.warningMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
fun PropagationOfferAndRunDialog(
    alias: RenameAliasRecord,
    plan: CurrentSessionPropagationPlan,
    propagationState: PropagationProgressState,
    isAdmin: Boolean,
    initialShowPreviewStep: Boolean = false,
    onExportBackupUri: (Uri) -> Unit,
    onStartPropagation: () -> Unit,
    onDismiss: () -> Unit
) {
    var showPreviewStep by remember(alias.id, initialShowPreviewStep) { mutableStateOf(initialShowPreviewStep) }
    var typedConfirmation by remember(alias.id) { mutableStateOf("") }
    var backupRequestedNote by remember(alias.id) { mutableStateOf(false) }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            backupRequestedNote = true
            onExportBackupUri(uri)
        }
    }

    val nonZeroCollections = remember(plan) {
        plan.collections.filter { it.docCount > 0 }
    }
    val estimatedBatches = remember(plan.totalWriteOps) {
        if (plan.totalWriteOps <= 0) 0
        else ceil(plan.totalWriteOps / CurrentSessionPropagationPlan.SAFE_BATCH_OP_LIMIT.toDouble()).toInt()
    }
    val nameMatchesExact = typedConfirmation.trim() == plan.newName.trim()
    val inProgressOrFinished = propagationState.isRunning ||
        propagationState.errorMessage != null ||
        propagationState.completedSummary != null

    val dialogTitle = when {
        propagationState.isRunning -> "Updating Current Session…"
        propagationState.completedSummary != null -> "Session Update Complete"
        propagationState.errorMessage != null -> "Update Stopped"
        showPreviewStep -> "Preview Current Session Update"
        else -> "Alias Saved Safely"
    }
    val confirmLabel = when {
        propagationState.isRunning -> "Running…"
        propagationState.errorMessage != null -> "Resume / Retry"
        propagationState.completedSummary != null -> "Done"
        showPreviewStep -> "Confirm & Update (${plan.totalDocsToUpdate})"
        else -> "Keep Alias Only"
    }
    val confirmEnabled = when {
        propagationState.isRunning -> false
        propagationState.errorMessage != null -> isAdmin
        propagationState.completedSummary != null -> true
        showPreviewStep -> isAdmin && plan.totalDocsToUpdate > 0 && nameMatchesExact
        else -> true
    }
    val confirmAction: () -> Unit = when {
        propagationState.isRunning -> ({})
        propagationState.errorMessage != null -> onStartPropagation
        propagationState.completedSummary != null -> onDismiss
        showPreviewStep -> onStartPropagation
        else -> onDismiss
    }
    val confirmTag = when {
        propagationState.isRunning -> "n5_propagation_running_btn"
        propagationState.errorMessage != null -> "n5_propagation_retry_btn"
        propagationState.completedSummary != null -> "n5_propagation_done_btn"
        showPreviewStep -> "n5_confirm_run_propagation_btn"
        else -> "n5_keep_alias_only_btn"
    }
    val showDismiss = !propagationState.isRunning && propagationState.completedSummary == null

    GlassDialog(
        onDismissRequest = { if (!propagationState.isRunning) onDismiss() },
        title = dialogTitle,
        confirmLabel = confirmLabel,
        onConfirm = confirmAction,
        confirmEnabled = confirmEnabled,
        dismissLabel = if (showDismiss) { if (showPreviewStep) "Cancel" else "Close" } else null,
        onDismiss = if (showDismiss) onDismiss else null,
        confirmTestTag = confirmTag,
        modifier = Modifier.testTag("n5_propagation_dialog")
    ) {
        val colors = AppTheme.colors
        if (inProgressOrFinished) {
            val progressFraction = if (propagationState.totalOps > 0) {
                (propagationState.doneOps.toFloat() / propagationState.totalOps.toFloat()).coerceIn(0f, 1f)
            } else 0f

            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("n5_propagation_progress_bar")
            )
            Text(
                text = "${propagationState.doneOps} / ${propagationState.totalOps} write op(s) • Batch limit 400",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            if (propagationState.stepLabel.isNotBlank()) {
                Text(
                    text = propagationState.stepLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            propagationState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("n5_propagation_error_box")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "$err\nAlready committed batches are saved. Safe to resume/retry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            propagationState.completedSummary?.let { summary ->
                Surface(
                    shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else if (!showPreviewStep) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${alias.targetType.label}: '${alias.oldName}' → '${alias.newName}'",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "All screens and reports already treat '${alias.oldName}' and '${alias.newName}' as the same name via this alias.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Text(
                text = if (plan.totalDocsToUpdate > 0) {
                    "Optional: ${plan.totalDocsToUpdate} document(s) in current session (${plan.session}) still use '${alias.oldName}'. You can preview and update them to '${plan.newName}' now, or leave history untouched."
                } else {
                    "All current session (${plan.session}) records already use '${plan.newName}'."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )

            if (isAdmin) {
                GlassButton(
                    text = "Update current session records to the new name",
                    onClick = { showPreviewStep = true },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Sync,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("n5_open_propagation_preview_btn")
                )
            }
        } else {
            if (!isAdmin) {
                Surface(
                    shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Only the Owner can propagate renames.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = colors.solidSubtleSurface,
                border = BorderStroke(1.dp, colors.solidBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("n5_propagation_preview_table")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Preview: Session ${plan.session} ('${plan.oldName}' → '${plan.newName}')",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    HorizontalDivider(color = colors.solidBorder)
                    if (nonZeroCollections.isEmpty()) {
                        Text(
                            text = "0 documents need changes — current session already matches '${plan.newName}'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    } else {
                        nonZeroCollections.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${row.docCount} doc(s) (${row.writeOpsCount} ops)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        HorizontalDivider(color = colors.solidBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Total ($estimatedBatches batch(es) ≤ 400 ops)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${plan.totalDocsToUpdate} doc(s)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    plan.preservedNotes.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (plan.totalDocsToUpdate > 0 && isAdmin) {
                GlassButton(
                    text = if (backupRequestedNote) "Backup Exported (Export Again)" else "Export Backup ZIP Before Starting",
                    onClick = {
                        val safeDate = LeaveSubDateUtils.todayIso().replace("-", "")
                        backupLauncher.launch("school_backup_before_rename_$safeDate.zip")
                    },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Download,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("n5_export_backup_before_sync_btn")
                )

                GlassTextField(
                    value = typedConfirmation,
                    onValueChange = { typedConfirmation = it },
                    label = "Type '${plan.newName}' to confirm",
                    singleLine = true,
                    modifier = Modifier.testTag("n5_confirm_new_name_input")
                )
            }
        }
    }
}

@Composable
fun EntitySafeDeleteDialog(
    summary: EntityLinkedRecordsSummary,
    isAdmin: Boolean,
    alternativeActionLabel: String? = null,
    onAlternativeAction: (() -> Unit)? = null,
    onConfirmHardDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val nonZero = summary.nonZeroModules
    val altLabel = alternativeActionLabel
    val altAction = onAlternativeAction
    val useAlternative = !summary.canHardDelete && altLabel != null && altAction != null

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (summary.canHardDelete) {
            "Delete ${summary.entityTypeLabel}?"
        } else {
            "${summary.entityTypeLabel} Has Linked Records"
        },
        icon = if (useAlternative) Icons.Default.Archive else Icons.Default.DeleteForever,
        confirmLabel = if (useAlternative) altLabel else "Delete Permanently",
        onConfirm = { if (useAlternative) altAction.invoke() else onConfirmHardDelete() },
        confirmEnabled = if (useAlternative) isAdmin else (summary.canHardDelete && isAdmin),
        isDestructiveConfirm = !useAlternative,
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = if (useAlternative) "n5_safe_archive_btn" else "n5_confirm_hard_delete_btn",
        dismissTestTag = "n5_safe_delete_cancel_btn",
        modifier = Modifier.testTag("n5_safe_delete_dialog")
    ) {
        val colors = AppTheme.colors
        Text(
            text = summary.entityTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        if (!isAdmin) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Only the Owner can archive or delete records.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        if (nonZero.isEmpty() && summary.activeStudentsCount == 0) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "0 linked records found across all modules. Safe to delete permanently.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = colors.solidSubtleSurface,
                border = BorderStroke(1.dp, colors.solidBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("n5_linked_modules_list")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Linked Records (${summary.totalLinkedRecords} total)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    HorizontalDivider(color = colors.solidBorder)
                    nonZero.forEach { mod ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mod.moduleLabel + if (mod.isImmutableHistory) " (Preserved)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${mod.count}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (mod.isImmutableHistory) colors.primaryAccent else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (summary.recommendedAlternative.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summary.recommendedAlternative,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!summary.canHardDelete) {
                Text(
                    text = "Permanent delete is blocked while linked records exist so history and financial audit trails stay intact.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
