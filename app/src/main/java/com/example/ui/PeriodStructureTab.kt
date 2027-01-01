package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DayOfWeekCode
import com.example.domain.PeriodSlot
import com.example.domain.PeriodValidationResult
import com.example.domain.SlotType
import com.example.domain.TeacherSetupValidator
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodStructureTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    canEdit: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val isHindi = uiState.phase10HindiLabels
    val activeSchoolDocId = uiState.activeSchoolDocId
    if (activeSchoolDocId.isBlank()) {
        EmptyState(
            icon = AppIcons.Timetable,
            title = p10Label(isHindi, "कोई सक्रिय स्कूल चयनित नहीं", "No active school selected"),
            message = p10Label(isHindi, "दैनिक पीरियड व समय सेट करने के लिए पहले कोई स्कूल चुनें या जोड़ें।", "Select or add a school first to configure daily periods and timings."),
            modifier = modifier
        )
        return
    }

    val savedStructure = remember(activeSchoolDocId, uiState.periodStructuresBySchool) {
        uiState.periodStructureForSchool(activeSchoolDocId)
    }

    var draft by remember(activeSchoolDocId, savedStructure) { mutableStateOf(savedStructure) }
    var selectedDay by remember(activeSchoolDocId) {
        mutableStateOf(savedStructure.workingDays.firstOrNull() ?: DayOfWeekCode.MON)
    }
    var hasLocalEdits by remember(activeSchoolDocId, savedStructure) { mutableStateOf(false) }

    LaunchedEffect(draft.workingDays) {
        if (selectedDay !in draft.workingDays && draft.workingDays.isNotEmpty()) {
            selectedDay = draft.workingDays.first()
        }
    }

    var editingSlotPair by remember { mutableStateOf<Pair<Int?, PeriodSlot>?>(null) }
    var showCopyDayDialog by remember { mutableStateOf(false) }

    val validation = remember(draft) { TeacherSetupValidator.validatePeriodStructure(draft) }
    val daySlots = draft.slotsFor(selectedDay)

    Column(modifier = modifier.fillMaxSize()) {
        val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = scrollBottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(intensity = GlassIntensity.Prominent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = p10Fmt(isHindi, "{0} — समय-सारणी", "{0} — Schedule", com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool)),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent,
                                maxLines = 2
                            )
                            Text(
                                text = p10Fmt(isHindi, "{0} कार्य दिवस • {1} शिक्षण पीरियड/सप्ताह", "{0} working day(s) • {1} teaching periods/week", draft.workingDays.size, draft.totalTeachingPeriodsPerWeek()) +
                                    if (!savedStructure.isCustomized) p10Label(isHindi, " (डिफ़ॉल्ट टेम्प्लेट)", " (Default template)") else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        if (canEdit) {
                            IconButton(
                                onClick = {
                                    draft = TeacherSetupValidator.buildDefaultPeriodStructure(activeSchoolDocId)
                                    hasLocalEdits = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("period_reset_default_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = p10Label(uiState.phase10HindiLabels, "डिफ़ॉल्ट टेम्प्लेट लोड करें", "Load default template"),
                                    tint = colors.primaryAccent
                                )
                            }
                        }
                    }

                    Text(
                        text = p10Label(isHindi, "कार्य दिवस", "Working Days"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DayOfWeekCode.entries.forEach { day ->
                            val isWorking = day in draft.workingDays
                            GlassChip(
                                label = day.shortLabel,
                                selected = isWorking,
                                leadingIcon = if (isWorking) Icons.Default.Check else null,
                                onClick = {
                                    if (!canEdit) return@GlassChip
                                    val newDays = if (isWorking) {
                                        if (draft.workingDays.size <= 1) return@GlassChip
                                        draft.workingDays - day
                                    } else {
                                        (draft.workingDays + day).sortedBy { it.sortOrder }
                                    }
                                    val newSlotsMap = draft.slotsByDay.toMutableMap()
                                    if (!isWorking && newSlotsMap[day].isNullOrEmpty()) {
                                        val template = TeacherSetupValidator.buildDefaultDaySlots(
                                            periodCount = if (day == DayOfWeekCode.SAT) 5 else 8,
                                            includeLunch = day != DayOfWeekCode.SAT
                                        ).mapIndexed { i, s -> s.copy(id = "${day.wireValue}_slot_${i + 1}") }
                                        newSlotsMap[day] = template
                                    }
                                    draft = draft.copy(workingDays = newDays, slotsByDay = newSlotsMap)
                                    hasLocalEdits = true
                                },
                                modifier = Modifier.testTag("working_day_${day.wireValue}")
                            )
                        }
                    }
                }
            }

            if (validation is PeriodValidationResult.Invalid) {
                item {
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Regular,
                        tintOverride = colors.negativeAmountContainer,
                        borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("period_validation_error_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = colors.negativeAmount,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = p10Label(uiState.phase10HindiLabels, "सेव करने से पहले समय त्रुटियाँ सुधारें", "Fix Timing Errors Before Saving"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.negativeAmount,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            validation.errors.take(4).forEach { err ->
                                Text(
                                    text = "• $err",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.negativeAmount
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        draft.workingDays.forEach { day ->
                            val pCount = draft.teachingPeriodsPerDay(day)
                            GlassChip(
                                label = "${day.shortLabel} ($pCount)",
                                selected = selectedDay == day,
                                onClick = { selectedDay = day },
                                modifier = Modifier.testTag("select_day_${day.wireValue}")
                            )
                        }
                    }

                    if (canEdit) {
                        AdaptiveActionRow(
                            actions = listOf(
                                AdaptiveActionItem(
                                    id = "add_slot",
                                    label = p10Label(isHindi, "स्लॉट जोड़ें", "Add Slot"),
                                    icon = Icons.Default.Add,
                                    variant = GlassButtonVariant.Primary,
                                    testTag = "period_add_slot_button",
                                    onClick = {
                                        val lastEnd = daySlots.lastOrNull()?.endMinutes ?: (8 * 60)
                                        val nextEnd = (lastEnd + 40).coerceAtMost(24 * 60)
                                        val nextPeriodNum = daySlots.count { it.type == SlotType.PERIOD } + 1
                                        editingSlotPair = null to PeriodSlot(
                                            id = "${selectedDay.wireValue}_${UUID.randomUUID().toString().take(6)}",
                                            type = SlotType.PERIOD,
                                            label = "Period $nextPeriodNum",
                                            startMinutes = lastEnd.coerceAtMost(23 * 60 + 55),
                                            endMinutes = nextEnd.coerceAtLeast((lastEnd + 5).coerceAtMost(24 * 60))
                                        )
                                    }
                                ),
                                AdaptiveActionItem(
                                    id = "copy_day",
                                    label = p10Label(isHindi, "दिन कॉपी करें", "Copy Day"),
                                    icon = Icons.Default.ContentCopy,
                                    variant = GlassButtonVariant.Secondary,
                                    enabled = draft.workingDays.size > 1,
                                    testTag = "period_copy_day_button",
                                    onClick = { showCopyDayDialog = true }
                                )
                            )
                        )
                    }
                }
            }

            if (daySlots.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.Schedule,
                        title = p10Fmt(isHindi, "{0} को कोई स्लॉट नहीं", "No slots on {0}", selectedDay.fullLabel),
                        message = p10Label(isHindi, "'स्लॉट जोड़ें' या अन्य दिन से 'दिन कॉपी करें' दबाएँ।", "Tap 'Add Slot' or 'Copy Day' from another day.")
                    )
                }
            } else {
                itemsIndexed(daySlots, key = { idx, s -> "${selectedDay.wireValue}_${s.id}_$idx" }) { index, slot ->
                    PeriodSlotCard(
                        slot = slot,
                        canEdit = canEdit,
                        canMoveUp = index > 0,
                        canMoveDown = index < daySlots.lastIndex,
                        onMoveUp = {
                            val updated = daySlots.toMutableList()
                            val item = updated.removeAt(index)
                            updated.add(index - 1, item)
                            draft = draft.copy(slotsByDay = draft.slotsByDay + (selectedDay to updated))
                            hasLocalEdits = true
                        },
                        onMoveDown = {
                            val updated = daySlots.toMutableList()
                            val item = updated.removeAt(index)
                            updated.add(index + 1, item)
                            draft = draft.copy(slotsByDay = draft.slotsByDay + (selectedDay to updated))
                            hasLocalEdits = true
                        },
                        onEdit = { editingSlotPair = index to slot },
                        onDelete = {
                            val updated = daySlots.toMutableList().apply { removeAt(index) }
                            draft = draft.copy(slotsByDay = draft.slotsByDay + (selectedDay to updated))
                            hasLocalEdits = true
                        }
                    )
                }
            }
        }

        if (canEdit) {
            StickyGlassActionBar(
                summaryText = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool),
                summaryValue = p10Fmt(isHindi, "{0} पी./सप्ताह", "{0} pds/wk", draft.totalTeachingPeriodsPerWeek()),
                applyNavigationBarInsets = false
            ) {
                GlassButton(
                    text = if (!savedStructure.isCustomized) {
                        p10Label(isHindi, "पीरियड संरचना सेव करें", "Save Period Structure")
                    } else if (hasLocalEdits) {
                        p10Fmt(isHindi, "बदलाव सेव करें ({0}/सप्ताह)", "Save Changes ({0}/wk)", draft.totalTeachingPeriodsPerWeek())
                    } else {
                        p10Fmt(isHindi, "सहेजा गया ({0}/सप्ताह)", "Saved ({0}/wk)", draft.totalTeachingPeriodsPerWeek())
                    },
                    onClick = {
                        viewModel.savePeriodStructure(draft) { ok, _ ->
                            if (ok) hasLocalEdits = false
                        }
                    },
                    enabled = validation is PeriodValidationResult.Valid && (hasLocalEdits || !savedStructure.isCustomized),
                    leadingIcon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_period_structure_button")
                )
            }
        }
    }

    editingSlotPair?.let { (slotIndex, initialSlot) ->
        PeriodSlotEditDialog(
            day = selectedDay,
            initialSlot = initialSlot,
            existingOtherSlots = daySlots.filterIndexed { idx, _ -> idx != slotIndex },
            isHindi = isHindi,
            onConfirm = { newSlot ->
                val updated = daySlots.toMutableList()
                if (slotIndex == null) {
                    updated.add(newSlot)
                    updated.sortBy { it.startMinutes }
                } else {
                    updated[slotIndex] = newSlot
                }
                draft = draft.copy(slotsByDay = draft.slotsByDay + (selectedDay to updated))
                hasLocalEdits = true
                editingSlotPair = null
            },
            onDismiss = { editingSlotPair = null }
        )
    }

    if (showCopyDayDialog) {
        CopyDayDialog(
            sourceDay = selectedDay,
            workingDays = draft.workingDays,
            isHindi = isHindi,
            onConfirm = { targets ->
                draft = TeacherSetupValidator.copyDaySlots(draft, selectedDay, targets)
                hasLocalEdits = true
                showCopyDayDialog = false
            },
            onDismiss = { showCopyDayDialog = false }
        )
    }
}

@Composable
private fun PeriodSlotCard(
    slot: PeriodSlot,
    canEdit: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale

    val badgeBg = when (slot.type) {
        SlotType.PERIOD -> MaterialTheme.colorScheme.primaryContainer
        SlotType.ASSEMBLY -> colors.secondaryContainer
        SlotType.SHORT_BREAK -> colors.warningMoneyDueContainer
        SlotType.LUNCH -> colors.positiveAmountContainer
    }
    val badgeFg = when (slot.type) {
        SlotType.PERIOD -> colors.primaryAccent
        SlotType.ASSEMBLY -> colors.onSecondaryContainer
        SlotType.SHORT_BREAK -> colors.warningMoneyDue
        SlotType.LUNCH -> colors.positiveAmount
    }

    GlassCard(
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackActions = canEdit && AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)

            @Composable
            fun SlotInfo(infoModifier: Modifier) {
                Column(modifier = infoModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(radii.xs), color = badgeBg) {
                            Text(
                                text = slot.type.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        AdaptiveTitleText(
                            text = slot.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "{0} – {1}  ({2} मि.)", "{0} – {1}  ({2} min)", slot.startTimeFormatted, slot.endTimeFormatted, slot.durationMinutes),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            @Composable
            fun ActionIcons() {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "ऊपर ले जाएँ", "Move up"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "नीचे ले जाएँ", "Move down"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "स्लॉट संपादित करें", "Edit slot"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "स्लॉट हटाएँ", "Delete slot"),
                            tint = colors.negativeAmount,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SlotInfo(Modifier.fillMaxWidth())
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        ActionIcons()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SlotInfo(Modifier.weight(1f))
                    if (canEdit) {
                        ActionIcons()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeriodSlotEditDialog(
    day: DayOfWeekCode,
    initialSlot: PeriodSlot,
    existingOtherSlots: List<PeriodSlot>,
    onConfirm: (PeriodSlot) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    var slotType by remember(initialSlot) { mutableStateOf(initialSlot.type) }
    var label by remember(initialSlot) { mutableStateOf(initialSlot.label) }
    var startText by remember(initialSlot) { mutableStateOf(initialSlot.startTimeFormatted) }
    var endText by remember(initialSlot) { mutableStateOf(initialSlot.endTimeFormatted) }

    val parsedStart = TeacherSetupValidator.parseTimeToMinutes(startText)
    val parsedEnd = TeacherSetupValidator.parseTimeToMinutes(endText)

    val liveError = remember(parsedStart, parsedEnd, slotType, label, existingOtherSlots, isHindi) {
        when {
            parsedStart == null -> p10Label(isHindi, "प्रारंभ समय 24-घंटे HH:mm प्रारूप में हो (जैसे 08:15)।", "Start time must be in 24-hour HH:mm format (e.g. 08:15).")
            parsedEnd == null -> p10Label(isHindi, "समाप्ति समय 24-घंटे HH:mm प्रारूप में हो (जैसे 08:55)।", "End time must be in 24-hour HH:mm format (e.g. 08:55).")
            parsedEnd <= parsedStart -> p10Fmt(isHindi, "समाप्ति समय ({0}) प्रारंभ समय ({1}) के बाद होना चाहिए।", "End time ({0}) must be after start time ({1}).", TeacherSetupValidator.formatMinutes(parsedEnd), TeacherSetupValidator.formatMinutes(parsedStart))
            else -> {
                val candidate = initialSlot.copy(
                    type = slotType,
                    label = label.trim().ifBlank { slotType.label },
                    startMinutes = parsedStart,
                    endMinutes = parsedEnd
                )
                val overlapping = existingOtherSlots.firstOrNull { other ->
                    candidate.startMinutes < other.endMinutes && other.startMinutes < candidate.endMinutes
                }
                if (overlapping != null) {
                    p10Fmt(isHindi, "'{0}' ({1}–{2}) से ओवरलैप होता है।", "Overlaps with '{0}' ({1}–{2}).", overlapping.label, overlapping.startTimeFormatted, overlapping.endTimeFormatted)
                } else null
            }
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Fmt(isHindi, "{0} स्लॉट", "{0} Slot", day.fullLabel),
        confirmLabel = p10Label(isHindi, "स्लॉट सेव करें", "Save Slot"),
        onConfirm = {
            val start = parsedStart ?: return@GlassDialog
            val end = parsedEnd ?: return@GlassDialog
            onConfirm(
                initialSlot.copy(
                    type = slotType,
                    label = label.trim().ifBlank { slotType.label },
                    startMinutes = start,
                    endMinutes = end
                )
            )
        },
        confirmEnabled = liveError == null && parsedStart != null && parsedEnd != null,
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "slot_dialog_save_button"
    ) {
        Text(p10Label(isHindi, "स्लॉट प्रकार", "Slot Type"), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SlotType.entries.forEach { t ->
                GlassChip(
                    label = t.label,
                    selected = slotType == t,
                    onClick = {
                        slotType = t
                        if (label.isBlank() || SlotType.entries.any { it.label == label } || label == "Morning Assembly") {
                            label = if (t == SlotType.ASSEMBLY) "Morning Assembly" else t.label
                        }
                    }
                )
            }
        }

        GlassTextField(
            value = label,
            onValueChange = { label = it },
            label = p10Label(isHindi, "स्लॉट लेबल", "Slot Label"),
            singleLine = true,
            modifier = Modifier.testTag("slot_label_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = startText,
                    onValueChange = { startText = it },
                    label = p10Label(isHindi, "प्रारंभ (HH:mm)", "Start (HH:mm)"),
                    singleLine = true,
                    modifier = Modifier.testTag("slot_start_input")
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = endText,
                    onValueChange = { endText = it },
                    label = p10Label(isHindi, "समाप्ति (HH:mm)", "End (HH:mm)"),
                    singleLine = true,
                    modifier = Modifier.testTag("slot_end_input")
                )
            }
        }

        if (parsedStart != null) {
            Text(p10Label(isHindi, "त्वरित अवधि", "Quick Duration"), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(15, 30, 35, 40, 45).forEach { mins ->
                    GlassChip(
                        label = "${mins}m",
                        selected = parsedEnd == (parsedStart + mins).coerceAtMost(1440),
                        onClick = {
                            val newEnd = (parsedStart + mins).coerceAtMost(1440)
                            endText = TeacherSetupValidator.formatMinutes(newEnd)
                        }
                    )
                }
            }
        }

        liveError?.let { err ->
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Regular,
                tintOverride = colors.negativeAmountContainer,
                borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("slot_overlap_error")
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
internal fun CopyDayDialog(
    sourceDay: DayOfWeekCode,
    workingDays: List<DayOfWeekCode>,
    onConfirm: (List<DayOfWeekCode>) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val candidates = remember(workingDays, sourceDay) {
        workingDays.filter { it != sourceDay }
    }
    val selected = remember(candidates) {
        mutableStateListOf<DayOfWeekCode>().apply {
            addAll(candidates.filter { it != DayOfWeekCode.SAT })
            if (isEmpty()) addAll(candidates)
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Fmt(isHindi, "{0} कॉपी करें", "Copy {0}", sourceDay.fullLabel),
        subtitle = p10Fmt(isHindi, "लक्ष्य दिन के स्लॉट को {0} के स्लॉट से बदलें", "Replace target day slots with {0}'s slots", sourceDay.fullLabel),
        icon = Icons.Default.ContentCopy,
        confirmLabel = p10Fmt(isHindi, "कॉपी करें ({0})", "Copy ({0})", selected.size),
        onConfirm = { onConfirm(selected.toList()) },
        confirmEnabled = selected.isNotEmpty(),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "confirm_copy_day_button"
    ) {
        candidates.forEach { day ->
            val checked = day in selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        if (checked) selected.remove(day) else selected.add(day)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { isChecked ->
                        if (isChecked) {
                            if (day !in selected) selected.add(day)
                        } else {
                            selected.remove(day)
                        }
                    }
                )
                Text(day.fullLabel, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            }
        }
    }
}
