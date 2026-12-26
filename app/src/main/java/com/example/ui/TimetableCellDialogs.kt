package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.domain.DayOfWeekCode
import com.example.domain.TeacherPickerOption
import com.example.domain.TeacherSlotAvailability
import com.example.domain.TimetableCell
import com.example.domain.TimetableConflictNotice
import com.example.domain.TimetableEngine
import com.example.domain.TimetableHardConflict
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetableCellEditorDialog(
    uiState: SchoolUiState,
    target: CellEditTarget,
    canEdit: Boolean,
    onSave: (subjectName: String, teacherId: String, locked: Boolean) -> Unit,
    onToggleLock: (TimetableCell) -> Unit,
    onClear: (TimetableCell) -> Unit,
    onCopyToDays: (subjectName: String, teacherId: String, targetDays: Collection<DayOfWeekCode>, onDone: (Int, List<String>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val existing = target.existingCell
    val schoolLongId = uiState.schoolDocIdByLongId.entries.firstOrNull { it.value == target.schoolDocId }?.key
        ?: uiState.activeSchool.id
    val classSubjects = remember(schoolLongId, target.className, existing?.subjectName, uiState.subjects, uiState.classAssignments) {
        buildList {
            uiState.subjectsForClass(target.className, schoolLongId).forEach { add(it) }
            uiState.classAssignments.firstOrNull {
                it.schoolId == target.schoolDocId &&
                    it.className.equals(target.className, ignoreCase = true) &&
                    it.section.equals(target.section, ignoreCase = true)
            }?.subjectAssignments?.forEach { sa ->
                if (none { it.equals(sa.subjectName, ignoreCase = true) }) add(sa.subjectName)
            }
            existing?.subjectName?.takeIf { it.isNotBlank() }?.let { exSub ->
                if (none { it.equals(exSub, ignoreCase = true) }) add(exSub)
            }
        }
    }

    var selectedSubject by remember(existing?.id) {
        mutableStateOf(existing?.subjectName?.ifBlank { classSubjects.firstOrNull().orEmpty() } ?: classSubjects.firstOrNull().orEmpty())
    }
    var selectedTeacherId by remember(existing?.id) {
        mutableStateOf(existing?.teacherId.orEmpty())
    }
    var lockedFlag by remember(existing?.id, existing?.locked) {
        mutableStateOf(existing?.locked == true)
    }
    var showCopyDialog by remember { mutableStateOf(false) }

    val cellId = remember(target, uiState.filter.session) {
        TimetableEngine.makeCellDocId(
            schoolId = target.schoolDocId,
            session = uiState.filter.session,
            className = target.className,
            section = target.section,
            day = target.day,
            slotId = target.slot.id
        )
    }

    val teacherOptions = remember(
        target,
        selectedSubject,
        uiState.teachers,
        uiState.activeSessionTimetableCells,
        uiState.effectivePeriodStructuresBySchool,
        uiState.classAssignments,
        uiState.schoolNamesByDocId
    ) {
        TimetableEngine.buildTeacherPickerOptions(
            schoolId = target.schoolDocId,
            session = uiState.filter.session,
            className = target.className,
            section = target.section,
            day = target.day,
            slotId = target.slot.id,
            subjectName = selectedSubject,
            currentCellId = cellId,
            teachers = uiState.availableTimetableTeachers(),
            cellsInSession = uiState.activeSessionTimetableCells,
            periodStructuresBySchool = uiState.effectivePeriodStructuresBySchool,
            classAssignments = uiState.classAssignments,
            schoolNamesById = uiState.schoolNamesByDocId
        )
    }

    LaunchedEffect(selectedSubject) {
        if (existing == null && selectedTeacherId.isBlank()) {
            val assignedFree = teacherOptions.firstOrNull {
                it.tier == 0 && it.availability == TeacherSlotAvailability.FREE
            } ?: teacherOptions.firstOrNull { it.tier == 0 }
            if (assignedFree != null) {
                selectedTeacherId = assignedFree.teacher.id
            }
        }
    }

    val selectedTeacherName = remember(selectedTeacherId, teacherOptions) {
        teacherOptions.firstOrNull { it.teacher.id == selectedTeacherId }?.teacher?.name.orEmpty()
    }
    val validation = remember(
        cellId,
        target,
        selectedSubject,
        selectedTeacherId,
        selectedTeacherName,
        lockedFlag,
        uiState.activeSessionTimetableCells,
        uiState.teachers,
        uiState.effectivePeriodStructuresBySchool,
        uiState.classAssignments,
        uiState.subjectRules,
        uiState.schoolNamesByDocId
    ) {
        TimetableEngine.validateCellPlacement(
            candidate = TimetableCell(
                id = cellId,
                schoolId = target.schoolDocId,
                session = uiState.filter.session,
                className = target.className,
                section = target.section,
                day = target.day,
                slotId = target.slot.id,
                subjectName = selectedSubject,
                teacherId = selectedTeacherId,
                teacherName = selectedTeacherName,
                locked = lockedFlag
            ),
            existingCellsInSession = uiState.activeSessionTimetableCells,
            teachers = uiState.teachers,
            periodStructuresBySchool = uiState.effectivePeriodStructuresBySchool,
            classAssignments = uiState.classAssignments,
            subjectRules = uiState.subjectRules,
            schoolNamesById = uiState.schoolNamesByDocId,
            allowReplaceSameCellId = true
        )
    }

    val isLockedForEdit = existing?.locked == true && lockedFlag

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "${target.className}-${target.section} • ${target.day.fullLabel}",
        subtitle = "${target.slot.label} (${target.slot.startTimeFormatted}–${target.slot.endTimeFormatted})",
        confirmLabel = if (!canEdit) "Close" else if (validation.softWarnings.isNotEmpty()) "Save Anyway" else "Save",
        onConfirm = {
            if (canEdit) {
                onSave(selectedSubject, selectedTeacherId, lockedFlag)
            } else {
                onDismiss()
            }
        },
        confirmEnabled = !canEdit || (!isLockedForEdit && selectedSubject.isNotBlank() && validation.canSave),
        dismissLabel = if (canEdit) "Cancel" else null,
        onDismiss = if (canEdit) onDismiss else null,
        confirmTestTag = "tt_editor_save_button"
    ) {
        if (!canEdit) {
            if (existing == null) {
                Text("This period is currently free.", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            } else {
                val entityLookup = rememberEntityLookup(uiState, schoolDocId = target.schoolDocId)
                val resolvedExistingTeacher = if (existing.teacherId.isNotBlank() || existing.teacherName.isNotBlank()) {
                    entityLookup.resolveTeacher(existing.teacherId, existing.teacherName).displayNameWithStatus
                } else {
                    "Unassigned"
                }
                Text("Subject: ${existing.subjectName}", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text("Teacher: $resolvedExistingTeacher", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                if (existing.locked) {
                    Text("Status: Locked", style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
                }
            }
        } else {
            if (existing != null) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (lockedFlag) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (lockedFlag) "Locked (unlock to change)" else "Unlocked",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                        Switch(
                            checked = lockedFlag,
                            onCheckedChange = { newLocked ->
                                lockedFlag = newLocked
                                onToggleLock(existing)
                            },
                            modifier = Modifier.testTag("tt_editor_lock_switch")
                        )
                    }
                }
            }

            Text(
                text = "1. Select Subject",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primaryAccent
            )
            if (classSubjects.isEmpty()) {
                Text(
                    text = "No subjects configured for Class ${target.className}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    classSubjects.forEach { subj ->
                        GlassChip(
                            label = subj,
                            selected = selectedSubject.equals(subj, ignoreCase = true),
                            enabled = !isLockedForEdit,
                            onClick = {
                                selectedSubject = subj
                                val assigned = teacherOptions.firstOrNull {
                                    it.tier == 0 && it.availability == TeacherSlotAvailability.FREE
                                }
                                if (existing == null && assigned != null) {
                                    selectedTeacherId = assigned.teacher.id
                                }
                            }
                        )
                    }
                }
            }

            Text(
                text = "2. Select Teacher (${teacherOptions.size})",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primaryAccent
            )
            if (teacherOptions.isEmpty()) {
                Text(
                    text = "No teachers found yet. Add teachers in Teachers & Setup first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    var lastTier = -1
                    teacherOptions.forEach { opt ->
                        if (opt.tier != lastTier) {
                            lastTier = opt.tier
                            val sectionTitle = when (opt.tier) {
                                0 -> "Assigned to ${target.className}-${target.section} • $selectedSubject"
                                1 -> "Others who can teach $selectedSubject"
                                else -> "Other teachers"
                            }
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        TeacherPickerRow(
                            option = opt,
                            selected = selectedTeacherId == opt.teacher.id,
                            enabled = !isLockedForEdit,
                            onClick = { selectedTeacherId = opt.teacher.id }
                        )
                    }
                }
            }

            if (validation.hardConflicts.isNotEmpty()) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Regular,
                    tintOverride = colors.negativeAmountContainer,
                    borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tt_editor_hard_conflict_box")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = colors.negativeAmount, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Hard Conflict — Cannot Save",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.negativeAmount,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        validation.hardConflicts.forEach { hc ->
                            Text(
                                text = "• ${hc.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.negativeAmount
                            )
                        }
                    }
                }
            }

            if (validation.softWarnings.isNotEmpty()) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Regular,
                    tintOverride = colors.warningMoneyDueContainer,
                    borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tt_editor_soft_warning_box")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.warningMoneyDue, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Soft Warning (Save Allowed)",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.warningMoneyDue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        validation.softWarnings.forEach { sw ->
                            Text(
                                text = "• ${sw.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            if (existing != null || (selectedSubject.isNotBlank() && validation.canSave)) {
                val secondaryActions = buildList {
                    add(
                        AdaptiveActionItem(
                            id = "copy_days",
                            label = "Copy Days",
                            icon = Icons.Default.ContentCopy,
                            variant = GlassButtonVariant.Secondary,
                            enabled = selectedSubject.isNotBlank() && validation.canSave,
                            testTag = "tt_editor_copy_button",
                            onClick = { showCopyDialog = true }
                        )
                    )
                    if (existing != null) {
                        add(
                            AdaptiveActionItem(
                                id = "clear_cell",
                                label = "Clear Cell",
                                icon = Icons.Default.DeleteOutline,
                                variant = GlassButtonVariant.Secondary,
                                enabled = !existing.locked,
                                isDestructive = true,
                                testTag = "tt_editor_clear_button",
                                onClick = { onClear(existing) }
                            )
                        )
                    }
                }
                AdaptiveActionRow(actions = secondaryActions)
            }
        }
    }

    if (showCopyDialog) {
        val structure = uiState.periodStructureForSchool(target.schoolDocId)
        val otherDays = structure.workingDays.sortedBy { it.sortOrder }.filter { it != target.day }
        CopyCellToDaysDialog(
            sourceDay = target.day,
            candidateDays = otherDays,
            subjectName = selectedSubject,
            teacherName = selectedTeacherName,
            onConfirmCopy = { chosenDays ->
                onCopyToDays(selectedSubject, selectedTeacherId, chosenDays) { _, _ ->
                    showCopyDialog = false
                }
            },
            onDismiss = { showCopyDialog = false }
        )
    }
}

@Composable
private fun TeacherPickerRow(
    option: TeacherPickerOption,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val (badgeBg, badgeFg) = when (option.availability) {
        TeacherSlotAvailability.FREE -> colors.positiveAmountContainer to colors.positiveAmount
        TeacherSlotAvailability.BUSY -> colors.negativeAmountContainer to colors.negativeAmount
        TeacherSlotAvailability.OFF_DAY -> colors.warningMoneyDueContainer to colors.warningMoneyDue
        TeacherSlotAvailability.DAILY_LIMIT_REACHED -> colors.negativeAmountContainer to colors.negativeAmount
        TeacherSlotAvailability.INACTIVE -> colors.solidSubtleSurface to colors.textSecondary
    }

    GlassCard(
        onClick = onClick,
        enabled = enabled,
        intensity = GlassIntensity.Subtle,
        shape = RoundedCornerShape(radii.sm),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        tintOverride = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else null,
        borderOverride = BorderStroke(
            width = if (selected) 1.5.dp else 0.8.dp,
            color = if (selected) colors.primaryAccent else colors.solidBorder
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.teacher.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = option.statusDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeFg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(radii.xs),
                color = badgeBg
            ) {
                Text(
                    text = when (option.availability) {
                        TeacherSlotAvailability.FREE -> "Free"
                        TeacherSlotAvailability.BUSY -> "Busy"
                        TeacherSlotAvailability.OFF_DAY -> "Off Day"
                        TeacherSlotAvailability.DAILY_LIMIT_REACHED -> "Limit"
                        TeacherSlotAvailability.INACTIVE -> "Inactive"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
internal fun CopyCellToDaysDialog(
    sourceDay: DayOfWeekCode,
    candidateDays: List<DayOfWeekCode>,
    subjectName: String,
    teacherName: String,
    onConfirmCopy: (Set<DayOfWeekCode>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var selectedDays by remember { mutableStateOf(emptySet<DayOfWeekCode>()) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Copy Cell to Other Days",
        subtitle = "Copy $subjectName${if (teacherName.isNotBlank()) " ($teacherName)" else ""} from ${sourceDay.fullLabel}",
        icon = Icons.Default.ContentCopy,
        confirmLabel = "Copy (${selectedDays.size})",
        onConfirm = { onConfirmCopy(selectedDays) },
        confirmEnabled = selectedDays.isNotEmpty(),
        dismissLabel = "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "tt_copy_confirm_button"
    ) {
        candidateDays.forEach { day ->
            val checked = day in selectedDays
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        selectedDays = if (checked) selectedDays - day else selectedDays + day
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = {
                        selectedDays = if (it) selectedDays + day else selectedDays - day
                    }
                )
                Text(day.fullLabel, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            }
        }
        Text(
            text = "Days with hard conflicts or locked cells will be skipped automatically.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
internal fun TimetableClashReportDialog(
    clashes: List<TimetableHardConflict>,
    canEdit: Boolean,
    onJumpToCell: (TimetableCell) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (clashes.isNotEmpty()) "Clash Report (${clashes.size})" else "No Timetable Clashes",
        icon = if (clashes.isNotEmpty()) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
        confirmLabel = "Close",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null,
        lazyContent = {
            if (clashes.isEmpty()) {
                item(key = "no_clashes") {
                    Text(
                        text = "All scheduled periods across every school in this organisation pass hard conflict checks (no double-booked teachers, no class overlaps, no off-day or daily-limit violations).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            } else {
                itemsIndexed(
                    items = clashes,
                    key = { idx, clash ->
                        "clash_${idx}_${clash.type.name}_${clash.primaryCell?.id ?: 0L}_${clash.conflictingCell?.id ?: 0L}"
                    }
                ) { _, clash ->
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        tintOverride = colors.negativeAmountContainer,
                        borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = clash.type.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.negativeAmount,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = clash.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        val jumpActions = buildList {
                            clash.primaryCell?.let { cellA ->
                                add(
                                    AdaptiveActionItem(
                                        id = "fix_a",
                                        label = if (canEdit) "Fix ${cellA.classSectionLabel}" else "View ${cellA.classSectionLabel}",
                                        variant = GlassButtonVariant.Secondary,
                                        onClick = { onJumpToCell(cellA) }
                                    )
                                )
                            }
                            clash.conflictingCell?.let { cellB ->
                                add(
                                    AdaptiveActionItem(
                                        id = "fix_b",
                                        label = if (canEdit) "Fix ${cellB.classSectionLabel}" else "View ${cellB.classSectionLabel}",
                                        variant = GlassButtonVariant.Secondary,
                                        onClick = { onJumpToCell(cellB) }
                                    )
                                )
                            }
                        }
                        if (jumpActions.isNotEmpty()) {
                            AdaptiveActionRow(actions = jumpActions)
                        }
                    }
                }
            }
        }
    )
}

@Composable
internal fun TimetableConflictNoticeDialog(
    conflicts: List<TimetableConflictNotice>,
    schoolNamesByDocId: Map<String, String>,
    onDismiss: () -> Unit,
    onClearAll: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Replaced Offline Edits",
        icon = Icons.Default.WarningAmber,
        confirmLabel = "Acknowledge & Clear",
        onConfirm = onClearAll,
        dismissLabel = "Close",
        onDismiss = onDismiss,
        lazyContent = {
            itemsIndexed(
                items = conflicts,
                key = { idx, c -> "conflict_${idx}_${c.schoolId}_${c.day.name}_${c.classSectionLabel}" }
            ) { _, c ->
                GlassCard(
                    intensity = GlassIntensity.Regular,
                    tintOverride = colors.warningMoneyDueContainer
                ) {
                    Text(
                        text = "${c.classSectionLabel} (${schoolNamesByDocId[c.schoolId] ?: c.schoolId}) • ${c.day.shortLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.warningMoneyDue
                    )
                    Text(
                        text = "Your offline edit: ${c.yourSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Newer edit kept (${c.winnerName}): ${c.winningSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
            }
        }
    )
}
