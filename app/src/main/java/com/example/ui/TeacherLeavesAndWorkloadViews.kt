package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.LeaveReason
import com.example.domain.LeaveStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PeriodSlot
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TeacherSubstitutionWorkloadSummary
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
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
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

@Composable
internal fun TeacherLeavesView(
    uiState: SchoolUiState,
    canEdit: Boolean,
    ownLinkedTeacher: TeacherProfile?,
    onAddLeave: (Boolean) -> Unit,
    onEditLeave: (TeacherLeaveRecord) -> Unit,
    onApprove: (TeacherLeaveRecord) -> Unit,
    onReject: (TeacherLeaveRecord) -> Unit,
    onCancelLeave: (TeacherLeaveRecord) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isHindi = uiState.phase10HindiLabels
    val currentUid = uiState.currentMember?.uid.orEmpty()
    val entityLookup = rememberEntityLookup(uiState)
    val pendingLeaves = remember(uiState.teacherLeaves) {
        uiState.teacherLeaves.filter { it.status == LeaveStatus.PENDING }
    }
    val otherLeaves = remember(uiState.teacherLeaves) {
        uiState.teacherLeaves.filter { it.status != LeaveStatus.PENDING }
    }
    val bottomPadding = rememberScrollBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.xs,
                bottom = if (canEdit || ownLinkedTeacher != null) spacing.lg else bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            if (!canEdit && ownLinkedTeacher == null) {
                item(key = "leaves_view_only") {
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        Text(
                            text = p10Label(isHindi, "केवल देखने की अनुमति। यदि आपको अवकाश का अनुरोध करना है तो स्कूल स्वामी से अपने खाते को शिक्षक प्रोफ़ाइल से जोड़ने को कहें।", "View-only access. Ask the school Owner to link your account to your teacher profile if you need to request leave."),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (pendingLeaves.isNotEmpty()) {
                item(key = "leaves_pending_header") {
                    Text(
                        text = p10Fmt(isHindi, "लंबित अवकाश अनुरोध ({0})", "Pending Leave Requests ({0})", pendingLeaves.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.warningMoneyDue
                    )
                }
                items(pendingLeaves, key = { it.id }) { leave ->
                    val resolvedName = entityLookup.resolveTeacher(leave.teacherId, leave.teacherName).displayNameWithStatus
                    LeaveRecordCard(
                        leave = leave,
                        resolvedTeacherDisplayName = resolvedName,
                        canEdit = canEdit,
                        isHindi = isHindi,
                        isOwnPending = leave.requestedByUid == currentUid && leave.status == LeaveStatus.PENDING,
                        onApprove = { onApprove(leave) },
                        onReject = { onReject(leave) },
                        onEdit = { onEditLeave(leave) },
                        onCancel = { onCancelLeave(leave) }
                    )
                }
            }

            item(key = "leaves_recorded_header") {
                Text(
                    text = p10Fmt(isHindi, "दर्ज अवकाश ({0})", "Recorded Leaves ({0})", otherLeaves.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            if (otherLeaves.isEmpty()) {
                item(key = "leaves_empty") {
                    EmptyState(
                        icon = Icons.Filled.EventBusy,
                        title = p10Label(isHindi, "कोई दर्ज अवकाश नहीं", "No Recorded Leaves"),
                        message = p10Label(isHindi, "अभी तक कोई स्वीकृत, अस्वीकृत या रद्द अवकाश दर्ज नहीं हुआ है।", "No approved, rejected, or cancelled leaves recorded yet.")
                    )
                }
            } else {
                items(otherLeaves, key = { it.id }) { leave ->
                    val resolvedName = entityLookup.resolveTeacher(leave.teacherId, leave.teacherName).displayNameWithStatus
                    LeaveRecordCard(
                        leave = leave,
                        resolvedTeacherDisplayName = resolvedName,
                        canEdit = canEdit,
                        isHindi = isHindi,
                        isOwnPending = false,
                        onApprove = { onApprove(leave) },
                        onReject = { onReject(leave) },
                        onEdit = { onEditLeave(leave) },
                        onCancel = { onCancelLeave(leave) }
                    )
                }
            }
        }

        if (canEdit || ownLinkedTeacher != null) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                if (canEdit) {
                    GlassButton(
                        text = p10Label(isHindi, "शिक्षक अनुपस्थित / अवकाश जोड़ें", "Mark Teacher Absent / Add Leave"),
                        onClick = { onAddLeave(false) },
                        leadingIcon = Icons.Filled.Add,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p6_mark_absent_btn")
                    )
                } else if (ownLinkedTeacher != null) {
                    GlassButton(
                        text = p10Fmt(isHindi, "अवकाश अनुरोध ({0})", "Request Leave ({0})", ownLinkedTeacher.name),
                        onClick = { onAddLeave(true) },
                        leadingIcon = Icons.Filled.EventBusy,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p6_request_self_leave_btn")
                    )
                }
            }
        }
    }
}

@Composable
internal fun LeaveRecordCard(
    leave: TeacherLeaveRecord,
    resolvedTeacherDisplayName: String = leave.teacherName.ifBlank { leave.teacherId },
    canEdit: Boolean,
    isOwnPending: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val statusTone = when (leave.status) {
        LeaveStatus.APPROVED -> StatusTone.SUCCESS
        LeaveStatus.PENDING -> StatusTone.WARNING
        LeaveStatus.REJECTED -> StatusTone.ERROR
        LeaveStatus.CANCELLED -> StatusTone.NEUTRAL
    }

    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("p6_leave_card_${leave.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = resolvedTeacherDisplayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (leave.startDate == leave.endDate) {
                        LeaveSubDateUtils.formatDisplayDate(leave.startDate)
                    } else {
                        "${leave.startDate} to ${leave.endDate}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            StatusChip(
                label = leave.status.label,
                tone = statusTone,
                isHindi = isHindi
            )
        }

        val halfDayStr = if (leave.halfDay && leave.halfDaySlotIds.isNotEmpty()) {
            p10Fmt(isHindi, " • आधा दिन ({0} स्लॉट)", " • Half-day ({0} slot(s))", leave.halfDaySlotIds.size)
        } else if (leave.halfDay) {
            p10Label(isHindi, " • आधा दिन", " • Half-day")
        } else {
            p10Label(isHindi, " • पूरा दिन", " • Full day")
        }
        Text(
            text = "${leave.reasonType.label}$halfDayStr${if (leave.reasonNote.isNotBlank()) " — ${leave.reasonNote}" else ""}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        val metaLine = buildString {
            if (leave.requestedByName.isNotBlank()) append("By ${leave.requestedByName}")
            if (leave.approvedByName.isNotBlank() && leave.status in listOf(LeaveStatus.APPROVED, LeaveStatus.REJECTED)) {
                if (isNotEmpty()) append(" • ")
                append("${if (leave.status == LeaveStatus.APPROVED) "Approved" else "Rejected"} by ${leave.approvedByName}")
            }
        }
        if (metaLine.isNotEmpty()) {
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        if (canEdit && leave.status == LeaveStatus.PENDING) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        GlassButton(
                            text = p10Label(isHindi, "स्वीकृत करें", "Approve"),
                            onClick = onApprove,
                            leadingIcon = Icons.Filled.Check,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("p6_approve_leave_${leave.id}")
                        )
                        GlassButton(
                            text = p10Label(isHindi, "अस्वीकार करें", "Reject"),
                            onClick = onReject,
                            leadingIcon = Icons.Filled.Cancel,
                            variant = GlassButtonVariant.Secondary,
                            isDestructive = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("p6_reject_leave_${leave.id}")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "स्वीकृत करें", "Approve"),
                            onClick = onApprove,
                            leadingIcon = Icons.Filled.Check,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("p6_approve_leave_${leave.id}")
                        )
                        GlassButton(
                            text = p10Label(isHindi, "अस्वीकार करें", "Reject"),
                            onClick = onReject,
                            leadingIcon = Icons.Filled.Cancel,
                            variant = GlassButtonVariant.Secondary,
                            isDestructive = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("p6_reject_leave_${leave.id}")
                        )
                    }
                }
            }
        }

        if ((canEdit || isOwnPending) && leave.status != LeaveStatus.CANCELLED) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                GlassButton(
                    text = p10Label(isHindi, "संपादित करें", "Edit"),
                    onClick = onEdit,
                    leadingIcon = Icons.Filled.Edit,
                    variant = GlassButtonVariant.Secondary
                )
                GlassButton(
                    text = p10Label(isHindi, "अवकाश रद्द करें", "Cancel Leave"),
                    onClick = onCancel,
                    variant = GlassButtonVariant.Text,
                    isDestructive = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TeacherLeaveEditorDialog(
    existing: TeacherLeaveRecord?,
    isSelfRequest: Boolean,
    ownLinkedTeacher: TeacherProfile?,
    allTeachers: List<TeacherProfile>,
    sampleSlots: List<PeriodSlot>,
    defaultDate: String,
    onSave: (String, String, String, String, LeaveReason, String, Boolean, List<String>) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val activeTeachers = remember(allTeachers) { allTeachers.filter { it.active }.ifEmpty { allTeachers } }
    var selectedTeacherId by remember {
        mutableStateOf(
            existing?.teacherId
                ?: if (isSelfRequest) ownLinkedTeacher?.id.orEmpty() else activeTeachers.firstOrNull()?.id.orEmpty()
        )
    }
    var startDate by remember { mutableStateOf(existing?.startDate ?: defaultDate) }
    var endDate by remember { mutableStateOf(existing?.endDate ?: defaultDate) }
    var reason by remember { mutableStateOf(existing?.reasonType ?: LeaveReason.CASUAL_LEAVE) }
    var note by remember { mutableStateOf(existing?.reasonNote.orEmpty()) }
    var halfDay by remember { mutableStateOf(existing?.halfDay ?: false) }
    var selectedSlotIds by remember { mutableStateOf(existing?.halfDaySlotIds?.toSet() ?: emptySet()) }

    val selectedTeacherName = remember(selectedTeacherId, activeTeachers, ownLinkedTeacher, existing) {
        activeTeachers.firstOrNull { it.id == selectedTeacherId }?.name
            ?: ownLinkedTeacher?.takeIf { it.id == selectedTeacherId }?.name
            ?: existing?.teacherName.orEmpty()
    }
    val validDates = LeaveSubDateUtils.isValidIsoDate(startDate) &&
        LeaveSubDateUtils.isValidIsoDate(endDate) &&
        endDate >= startDate

    GlassDialog(
        onDismissRequest = onDismiss,
        title = when {
            existing != null -> p10Label(isHindi, "शिक्षक अवकाश संपादित करें", "Edit Teacher Leave")
            isSelfRequest -> p10Label(isHindi, "मेरा अवकाश अनुरोध", "Request My Leave")
            else -> p10Label(isHindi, "शिक्षक अनुपस्थित दर्ज करें", "Mark Teacher Absent")
        },
        icon = Icons.Filled.EventBusy,
        confirmLabel = if (isSelfRequest && existing == null) p10Label(isHindi, "अनुरोध भेजें", "Submit Request") else p10Label(isHindi, "अवकाश सेव करें", "Save Leave"),
        onConfirm = {
            if (selectedTeacherId.isNotBlank() && validDates && (!halfDay || selectedSlotIds.isNotEmpty())) {
                onSave(
                    selectedTeacherId,
                    selectedTeacherName,
                    startDate,
                    endDate,
                    reason,
                    note,
                    halfDay,
                    selectedSlotIds.toList()
                )
            }
        },
        confirmEnabled = selectedTeacherId.isNotBlank() && validDates && (!halfDay || selectedSlotIds.isNotEmpty()),
        confirmTestTag = "p6_save_leave_btn",
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (isSelfRequest) {
                Text(
                    text = p10Fmt(isHindi, "शिक्षक: {0} (स्वीकृति हेतु लंबित रूप में भेजा जाएगा)", "Teacher: {0} (will be submitted as Pending for approval)", selectedTeacherName),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            } else if (existing != null) {
                Text(
                    text = p10Fmt(isHindi, "शिक्षक: {0}", "Teacher: {0}", selectedTeacherName.ifBlank { existing.teacherName }),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            } else {
                Text(p10Label(isHindi, "शिक्षक चुनें", "Select Teacher"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    activeTeachers.forEach { t ->
                        GlassChip(
                            label = t.name,
                            selected = selectedTeacherId == t.id,
                            onClick = { selectedTeacherId = t.id }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = startDate,
                        onValueChange = { startDate = it.trim().take(10) },
                        label = p10Label(isHindi, "प्रारंभ तिथि", "Start Date"),
                        placeholder = defaultDate,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p6_leave_start_input")
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = endDate,
                        onValueChange = { endDate = it.trim().take(10) },
                        label = p10Label(isHindi, "समाप्ति तिथि", "End Date"),
                        placeholder = defaultDate,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p6_leave_end_input")
                    )
                }
            }

            Text(p10Label(isHindi, "कारण", "Reason"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                LeaveReason.entries.forEach { r ->
                    GlassChip(
                        label = r.label,
                        selected = reason == r,
                        onClick = { reason = r }
                    )
                }
            }

            GlassTextField(
                value = note,
                onValueChange = { note = it.take(240) },
                label = p10Label(isHindi, "वैकल्पिक टिप्पणी", "Optional note"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(p10Label(isHindi, "आधा दिन (केवल चुने गए पीरियड)", "Half-day (specific periods only)"), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Switch(checked = halfDay, onCheckedChange = { halfDay = it })
            }

            if (halfDay && sampleSlots.isNotEmpty()) {
                Text(
                    text = p10Label(isHindi, "अनुपस्थित पीरियड चुनें:", "Select absent periods:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    sampleSlots.forEach { slot ->
                        val isSelected = slot.label in selectedSlotIds || slot.id in selectedSlotIds
                        GlassChip(
                            label = slot.label,
                            selected = isSelected,
                            onClick = {
                                selectedSlotIds = if (isSelected) {
                                    selectedSlotIds - slot.label - slot.id
                                } else {
                                    selectedSlotIds + slot.label
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WorkloadWithSubsView(
    referenceDate: String,
    workloads: List<TeacherSubstitutionWorkloadSummary>,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()
    val (weekStart, weekEnd) = remember(referenceDate) { LeaveSubDateUtils.weekDateRangeFor(referenceDate) }
    val monthKey = remember(referenceDate) { LeaveSubDateUtils.monthPrefix(referenceDate) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.xs,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        item(key = "workload_header") {
            GlassCard(
                intensity = GlassIntensity.Subtle,
                tintOverride = colors.secondaryContainer
            ) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "प्रतिस्थापन सहित शिक्षक कार्यभार", "Teacher Workload Including Substitutions"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSecondaryContainer
                )
                Text(
                    text = p10Fmt(isHindi, "सप्ताह: {0} से {1} • माह: {2}", "Week: {0} to {1} • Month: {2}", weekStart, weekEnd, monthKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        if (workloads.isEmpty()) {
            item(key = "workload_empty") {
                EmptyState(
                    icon = AppIcons.Teacher,
                    title = p10Label(isHindi, "कोई शिक्षक नहीं मिला", "No Teachers Found"),
                    message = p10Label(isHindi, "प्रतिस्थापन सहित कार्यभार गणना हेतु शिक्षक या समय-सारणी जोड़ें।", "Add teachers or timetable slots to compute workload with substitutions.")
                )
            }
        } else {
            items(workloads, key = { it.teacherId }) { item ->
                val over = item.totalWeeklyLoadWithSubs > item.weeklyLimit
                GlassCard(
                    intensity = GlassIntensity.Regular,
                    borderOverride = if (over) BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.55f)) else null
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.teacherName,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Fmt(isHindi, "नियमित: {0}/सप्ताह • इस सप्ताह प्रति.: +{1}", "Regular: {0}/wk • Subs this week: +{1}", item.regularWeeklyPeriods, item.substitutionsThisWeek),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = p10Fmt(isHindi, "{0} / {1} सप्ताह", "{0} / {1} wk", item.totalWeeklyLoadWithSubs, item.weeklyLimit),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (over) colors.negativeAmount else colors.primaryAccent
                            )
                            Text(
                                text = p10Fmt(isHindi, "{0} प्रति. ({1})", "{0} sub(s) in {1}", item.substitutionsThisMonth, monthKey),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
