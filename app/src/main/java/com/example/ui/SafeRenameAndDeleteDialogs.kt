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
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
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
        confirmLabel = if (confirmLabel == "Rename with Alias") p10Label(isHindi, "उपनाम से नाम बदलें", "Rename with Alias") else confirmLabel,
        onConfirm = { onConfirmRename(normalizedCandidate) },
        confirmEnabled = isAdmin && !unchanged && normalizedCandidate.isNotBlank() && validation.isAllowed,
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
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
                    text = p10Fmt(isHindi, "एक उपनाम ({0} → नया नाम) सहेजा जाता है ताकि पुराने अंक, शुल्क संरचना, समय-सारणी, उपस्थिति व रिपोर्ट कार्ड बिना इतिहास बदले जुड़े रहें।", "Saves an alias ({0} → new name) so past marks, fee structures, timetable, attendance & report cards keep working without altering legal/past history.", oldName),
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
                        text = p10Fmt(isHindi, "{0} का नाम बदलने के लिए स्वामी अनुमति आवश्यक है।", "Owner permission required to rename {0}.", entityLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        GlassTextField(
            value = inputName,
            onValueChange = { inputName = it },
            label = p10Fmt(isHindi, "नया {0} नाम", "New {0} Name", entityLabel),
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
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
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
        title = p10Fmt(isHindi, "सेक्शन नाम बदलें ({0})", "Rename Section ({0})", schoolName),
        confirmLabel = p10Label(isHindi, "सेक्शन उपनाम सेव करें", "Save Section Alias"),
        onConfirm = { onConfirmSectionRename(selectedClass, cleanOld, cleanNew) },
        confirmEnabled = isAdmin && cleanOld.isNotBlank() && cleanNew.isNotBlank() &&
            cleanOld != cleanNew && validation?.isAllowed == true,
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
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
                    text = p10Label(isHindi, "स्वामी अनुमति आवश्यक है।", "Owner permission required."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        Text(p10Label(isHindi, "लक्ष्य कक्षा (वैकल्पिक)", "Scope Class (optional)"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(
                label = p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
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

        Text(p10Label(isHindi, "पुराना सेक्शन", "Old Section"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
            label = p10Label(isHindi, "वर्तमान सेक्शन नाम", "Current Section Name"),
            singleLine = true,
            enabled = isAdmin
        )
        GlassTextField(
            value = newSectionInput,
            onValueChange = { newSectionInput = it },
            label = p10Label(isHindi, "नया सेक्शन नाम (जैसे ROSE, A1)", "New Section Name (e.g. ROSE, A1)"),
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
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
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
        propagationState.isRunning -> p10Label(isHindi, "वर्तमान सत्र अपडेट हो रहा है…", "Updating Current Session…")
        propagationState.completedSummary != null -> p10Label(isHindi, "सत्र अपडेट पूर्ण", "Session Update Complete")
        propagationState.errorMessage != null -> p10Label(isHindi, "अपडेट रुका", "Update Stopped")
        showPreviewStep -> p10Label(isHindi, "सत्र अपडेट पूर्वावलोकन", "Preview Current Session Update")
        else -> p10Label(isHindi, "उपनाम सुरक्षित रूप से सहेजा गया", "Alias Saved Safely")
    }
    val confirmLabel = when {
        propagationState.isRunning -> p10Label(isHindi, "चल रहा है…", "Running…")
        propagationState.errorMessage != null -> p10Label(isHindi, "पुनः प्रयास करें", "Resume / Retry")
        propagationState.completedSummary != null -> p10Label(isHindi, "पूर्ण", "Done")
        showPreviewStep -> p10Fmt(isHindi, "पुष्टि कर अपडेट करें ({0})", "Confirm & Update ({0})", plan.totalDocsToUpdate)
        else -> p10Label(isHindi, "केवल उपनाम रखें", "Keep Alias Only")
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
        dismissLabel = if (showDismiss) { if (showPreviewStep) p10Label(isHindi, "रद्द करें", "Cancel") else p10Label(isHindi, "बंद करें", "Close") } else null,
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
                text = p10Fmt(isHindi, "{0} / {1} लेखन कार्य • बैच सीमा 400", "{0} / {1} write op(s) • Batch limit 400", propagationState.doneOps, propagationState.totalOps),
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
                            text = p10Fmt(isHindi, "{0}\nपहले से सहेजे गए बैच सुरक्षित हैं। फिर से शुरू/प्रयास करना सुरक्षित है।", "{0}\nAlready committed batches are saved. Safe to resume/retry.", err),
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
                        text = p10Fmt(isHindi, "इस उपनाम से सभी स्क्रीन व रिपोर्ट पहले से '{0}' और '{1}' को एक ही नाम मानती हैं।", "All screens and reports already treat '{0}' and '{1}' as the same name via this alias.", alias.oldName, alias.newName),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Text(
                text = if (plan.totalDocsToUpdate > 0) {
                    p10Fmt(
                        isHindi,
                        "वैकल्पिक: वर्तमान सत्र ({0}) में {1} दस्तावेज़ अभी भी '{2}' का उपयोग करते हैं। आप पूर्वावलोकन कर उन्हें '{3}' में बदल सकते हैं, या इतिहास अपरिवर्तित छोड़ सकते हैं।",
                        "Optional: {1} document(s) in current session ({0}) still use '{2}'. You can preview and update them to '{3}' now, or leave history untouched.",
                        plan.session,
                        plan.totalDocsToUpdate,
                        alias.oldName,
                        plan.newName
                    )
                } else {
                    p10Fmt(isHindi, "वर्तमान सत्र ({0}) के सभी रिकॉर्ड पहले से '{1}' का उपयोग करते हैं।", "All current session ({0}) records already use '{1}'.", plan.session, plan.newName)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )

            if (isAdmin) {
                GlassButton(
                    text = p10Label(isHindi, "वर्तमान सत्र रिकॉर्ड नए नाम पर अपडेट करें", "Update current session records to the new name"),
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
                        text = p10Label(isHindi, "केवल स्वामी ही नाम बदलाव लागू कर सकते हैं।", "Only the Owner can propagate renames."),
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
                        text = p10Fmt(isHindi, "पूर्वावलोकन: सत्र {0} ('{1}' → '{2}')", "Preview: Session {0} ('{1}' → '{2}')", plan.session, plan.oldName, plan.newName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    HorizontalDivider(color = colors.solidBorder)
                    if (nonZeroCollections.isEmpty()) {
                        Text(
                            text = p10Fmt(isHindi, "0 दस्तावेज़ों में बदलाव आवश्यक — वर्तमान सत्र पहले से '{0}' से मेल खाता है।", "0 documents need changes — current session already matches '{0}'.", plan.newName),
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
                                    text = p10Fmt(isHindi, "{0} दस्तावेज़ ({1} कार्य)", "{0} doc(s) ({1} ops)", row.docCount, row.writeOpsCount),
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
                                text = p10Fmt(isHindi, "कुल ({0} बैच ≤ 400 कार्य)", "Total ({0} batch(es) ≤ 400 ops)", estimatedBatches),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Fmt(isHindi, "{0} दस्तावेज़", "{0} doc(s)", plan.totalDocsToUpdate),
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
                    text = if (backupRequestedNote) p10Label(isHindi, "बैकअप निर्यात हुआ (फिर से करें)", "Backup Exported (Export Again)") else p10Label(isHindi, "शुरू करने से पहले बैकअप ZIP निर्यात करें", "Export Backup ZIP Before Starting"),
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
                    label = p10Fmt(isHindi, "पुष्टि हेतु '{0}' टाइप करें", "Type '{0}' to confirm", plan.newName),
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
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val nonZero = summary.nonZeroModules
    val altLabel = alternativeActionLabel
    val altAction = onAlternativeAction
    val useAlternative = !summary.canHardDelete && altLabel != null && altAction != null

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (summary.canHardDelete) {
            p10Fmt(isHindi, "{0} हटाएँ?", "Delete {0}?", summary.entityTypeLabel)
        } else {
            p10Fmt(isHindi, "{0} से जुड़े रिकॉर्ड मौजूद हैं", "{0} Has Linked Records", summary.entityTypeLabel)
        },
        icon = if (useAlternative) Icons.Default.Archive else Icons.Default.DeleteForever,
        confirmLabel = if (useAlternative) altLabel else p10Label(isHindi, "स्थायी रूप से हटाएँ", "Delete Permanently"),
        onConfirm = { if (useAlternative) altAction.invoke() else onConfirmHardDelete() },
        confirmEnabled = if (useAlternative) isAdmin else (summary.canHardDelete && isAdmin),
        isDestructiveConfirm = !useAlternative,
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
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
                        text = p10Label(isHindi, "केवल स्वामी ही रिकॉर्ड संग्रहीत या हटा सकते हैं।", "Only the Owner can archive or delete records."),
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
                    text = p10Label(isHindi, "सभी मॉड्यूल में 0 जुड़े रिकॉर्ड मिले। स्थायी रूप से हटाना सुरक्षित है।", "0 linked records found across all modules. Safe to delete permanently."),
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
                        text = p10Fmt(isHindi, "जुड़े रिकॉर्ड (कुल {0})", "Linked Records ({0} total)", summary.totalLinkedRecords),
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
                    text = p10Label(isHindi, "इतिहास व वित्तीय ऑडिट ट्रेल सुरक्षित रखने के लिए जुड़े रिकॉर्ड होने पर स्थायी रूप से हटाना अवरुद्ध है।", "Permanent delete is blocked while linked records exist so history and financial audit trails stay intact."),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
