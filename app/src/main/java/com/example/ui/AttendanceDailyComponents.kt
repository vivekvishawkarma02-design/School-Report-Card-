package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.AuthorDisplayHelper
import com.example.domain.SchoolCalendarEngine
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SectionDailyAttendanceStatus
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentLifecycle
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.Avatar
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.formatIstDateTime
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.StudentNameWithStatus

internal fun statusIconFor(status: StudentAttendanceStatus): ImageVector = when (status) {
    StudentAttendanceStatus.PRESENT -> Icons.Filled.CheckCircle
    StudentAttendanceStatus.ABSENT -> Icons.Filled.Cancel
    StudentAttendanceStatus.LEAVE -> Icons.Filled.EventNote
    StudentAttendanceStatus.LATE -> Icons.Filled.Schedule
    StudentAttendanceStatus.HALF_DAY -> Icons.Filled.Schedule
}

internal fun statusToneFor(status: StudentAttendanceStatus): StatusTone = when (status) {
    StudentAttendanceStatus.PRESENT -> StatusTone.SUCCESS
    StudentAttendanceStatus.ABSENT -> StatusTone.ERROR
    StudentAttendanceStatus.LEAVE -> StatusTone.INFO
    StudentAttendanceStatus.LATE -> StatusTone.WARNING
    StudentAttendanceStatus.HALF_DAY -> StatusTone.WARNING
}

internal fun statusLabelBilingual(status: StudentAttendanceStatus, isHindi: Boolean): String =
    if (!isHindi) {
        status.label
    } else {
        when (status) {
            StudentAttendanceStatus.PRESENT -> "उपस्थित"
            StudentAttendanceStatus.ABSENT -> "अनुपस्थित"
            StudentAttendanceStatus.LEAVE -> "अवकाश"
            StudentAttendanceStatus.LATE -> "विलंब"
            StudentAttendanceStatus.HALF_DAY -> "आधा दिन"
        }
    }

@Composable
internal fun AttendanceCountSummaryStrip(
    presentCount: Int,
    lateCount: Int,
    halfDayCount: Int,
    leaveCount: Int,
    absentCount: Int,
    isHindi: Boolean
) {
    val animPresent = rememberAnimatedCountUp(presentCount + lateCount, key = "present_${presentCount + lateCount}")
    val animAbsent = rememberAnimatedCountUp(absentCount, key = "absent_$absentCount")
    val animLeave = rememberAnimatedCountUp(leaveCount, key = "leave_$leaveCount")
    val animHalf = rememberAnimatedCountUp(halfDayCount, key = "half_$halfDayCount")

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
        if (tight) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    AttendanceCountTile(
                        label = p10Label(isHindi, "उपस्थित", "Present"),
                        count = animPresent,
                        icon = Icons.Filled.CheckCircle,
                        tone = StatusTone.SUCCESS,
                        isHindi = isHindi,
                        modifier = Modifier.weight(1f)
                    )
                    AttendanceCountTile(
                        label = p10Label(isHindi, "अनुपस्थित", "Absent"),
                        count = animAbsent,
                        icon = Icons.Filled.Cancel,
                        tone = StatusTone.ERROR,
                        isHindi = isHindi,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    AttendanceCountTile(
                        label = p10Label(isHindi, "अवकाश", "Leave"),
                        count = animLeave,
                        icon = Icons.Filled.EventNote,
                        tone = StatusTone.INFO,
                        isHindi = isHindi,
                        modifier = Modifier.weight(1f)
                    )
                    AttendanceCountTile(
                        label = p10Label(isHindi, "आधा दिन", "Half-Day"),
                        count = animHalf,
                        icon = Icons.Filled.Schedule,
                        tone = StatusTone.WARNING,
                        isHindi = isHindi,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                AttendanceCountTile(
                    label = p10Label(isHindi, "उपस्थित", "Present"),
                    count = animPresent,
                    icon = Icons.Filled.CheckCircle,
                    tone = StatusTone.SUCCESS,
                    isHindi = isHindi,
                    modifier = Modifier.weight(1f)
                )
                AttendanceCountTile(
                    label = p10Label(isHindi, "अनुपस्थित", "Absent"),
                    count = animAbsent,
                    icon = Icons.Filled.Cancel,
                    tone = StatusTone.ERROR,
                    isHindi = isHindi,
                    modifier = Modifier.weight(1f)
                )
                AttendanceCountTile(
                    label = p10Label(isHindi, "अवकाश", "Leave"),
                    count = animLeave,
                    icon = Icons.Filled.EventNote,
                    tone = StatusTone.INFO,
                    isHindi = isHindi,
                    modifier = Modifier.weight(1f)
                )
                AttendanceCountTile(
                    label = p10Label(isHindi, "आधा दिन", "Half-Day"),
                    count = animHalf,
                    icon = Icons.Filled.Schedule,
                    tone = StatusTone.WARNING,
                    isHindi = isHindi,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AttendanceCountTile(
    label: String,
    count: Int,
    icon: ImageVector,
    tone: StatusTone,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = semanticColorsFor(tone)
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        color = palette.container,
        border = BorderStroke(1.dp, palette.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.sm, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.content,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.content,
                    maxLines = 1
                )
            }
            Text(
                text = label,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.labelSmall,
                    isHindi = isHindi
                ),
                color = palette.content,
                textAlign = TextAlign.Center,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentAttendanceRowCard(
    student: StudentEntity,
    studentDocId: String,
    certificates: List<SchoolCertificateRecord>,
    tcIndex: StudentLifecycle.TcIssuedIndex?,
    schoolDocId: String,
    isHindi: Boolean,
    isLeftOrInactive: Boolean,
    photoConsentWithdrawn: Boolean,
    entry: StudentAttendanceEntry,
    canEdit: Boolean,
    onSetStatus: (StudentAttendanceStatus) -> Unit,
    onCycleStatus: () -> Unit,
    onOpenChooser: () -> Unit,
    onShareAbsentMsg: () -> Unit,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val activeTone = if (isLeftOrInactive) StatusTone.NEUTRAL else statusToneFor(entry.status)
    val activePalette = semanticColorsFor(activeTone)

    InfoCard(
        onClick = if (canEdit || isLeftOrInactive) onOpenChooser else null,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            Avatar(
                name = student.name,
                photoBase64 = if (photoConsentWithdrawn) "" else student.photoBase64,
                size = 40.dp,
                contentDescription = student.name
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                StudentNameWithStatus(
                    student = student,
                    studentDocId = studentDocId,
                    certificates = certificates,
                    tcIndex = tcIndex,
                    schoolDocId = schoolDocId,
                    isHindi = isHindi,
                    nameStyle = MaterialTheme.typography.bodyLarge,
                    nameMaxLines = 2
                )
                val subText = buildString {
                    append(if (isHindi) "रोल ${student.rollNo} • प्रवेश ${student.admNo}" else "Roll ${student.rollNo} • Adm ${student.admNo}")
                    if (entry.reason.isNotBlank()) append(" • ${entry.reason}")
                }
                Text(
                    text = subText,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.bodySmall,
                        isHindi = isHindi
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onOpenProfile,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("attendance_open_profile_${student.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = p10Label(isHindi, "${student.name} का प्रोफ़ाइल खोलें", "Open profile for ${student.name}"),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (!isLeftOrInactive && entry.status == StudentAttendanceStatus.ABSENT) {
                IconButton(
                    onClick = onShareAbsentMsg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("share_guardian_absent_${student.rollNo}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = p10Label(isHindi, "${student.name} अनुपस्थिति संदेश भेजें", "Share absent message for ${student.name}"),
                        tint = semanticColorsFor(StatusTone.ERROR).content
                    )
                }
            }
        }

        if (isLeftOrInactive) {
            StatusChip(
                label = p10Label(isHindi, "केवल देखने योग्य • विद्यालय छोड़ा", "Read-only (Left / TC)"),
                tone = StatusTone.NEUTRAL,
                isHindi = isHindi,
                modifier = Modifier.testTag("status_pill_roll_${student.rollNo}")
            )
        } else {
            val quickStatuses = listOf(
                StudentAttendanceStatus.PRESENT,
                StudentAttendanceStatus.ABSENT,
                StudentAttendanceStatus.LEAVE
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                val quickRowContent: @Composable (Modifier) -> Unit = { rowMod ->
                    Row(
                        modifier = rowMod,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickStatuses.forEach { targetStatus ->
                            val isSelected = entry.status == targetStatus
                            val palette = semanticColorsFor(statusToneFor(targetStatus))
                            Surface(
                                shape = RoundedCornerShape(DesignTokens.Radius.button),
                                color = if (isSelected) palette.solid else palette.container.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) palette.solid else palette.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = "${student.name}, ${statusLabelBilingual(targetStatus, isHindi)}"
                                    }
                                    .clickable(enabled = canEdit, role = Role.RadioButton) {
                                        if (hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSetStatus(targetStatus)
                                    }
                                    .testTag("att_quick_${targetStatus.code}_${student.rollNo}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = statusIconFor(targetStatus),
                                        contentDescription = null,
                                        tint = if (isSelected) palette.onSolid else palette.content,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = targetStatus.code,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSelected) palette.onSolid else palette.content,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
                val cyclePillContent: @Composable (Modifier) -> Unit = { pillMod ->
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.button),
                        color = activePalette.container,
                        border = BorderStroke(1.dp, activePalette.border),
                        modifier = pillMod
                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                            .semantics {
                                contentDescription = p10Label(
                                    isHindi,
                                    "स्थिति बदलें: ${statusLabelBilingual(entry.status, true)}",
                                    "Cycle or edit status: ${entry.status.label}"
                                )
                            }
                            .clickable(enabled = canEdit, role = Role.Button) {
                                if (hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onCycleStatus()
                            }
                            .testTag("status_pill_roll_${student.rollNo}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (entry.status == StudentAttendanceStatus.LATE || entry.status == StudentAttendanceStatus.HALF_DAY) {
                                    statusIconFor(entry.status)
                                } else {
                                    Icons.Filled.MoreHoriz
                                },
                                contentDescription = null,
                                tint = activePalette.content,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (entry.status == StudentAttendanceStatus.LATE || entry.status == StudentAttendanceStatus.HALF_DAY) {
                                    "${entry.status.code} • ${statusLabelBilingual(entry.status, isHindi)}"
                                } else {
                                    statusLabelBilingual(entry.status, isHindi)
                                },
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    isHindi = isHindi
                                ),
                                color = activePalette.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (tight) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                    ) {
                        quickRowContent(Modifier.fillMaxWidth())
                        cyclePillContent(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickRowContent(Modifier.weight(1f))
                        cyclePillContent(Modifier)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AttendanceStudentChooserSheet(
    student: StudentEntity,
    currentEntry: StudentAttendanceEntry,
    isHindi: Boolean,
    onApply: (StudentAttendanceStatus, String) -> Unit,
    onDismiss: () -> Unit
) {
    var pickedStatus by remember(student.id) { mutableStateOf(currentEntry.status) }
    var reasonText by remember(student.id) { mutableStateOf(currentEntry.reason) }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "Roll ${student.rollNo} • ${student.name}",
        isHindi = isHindi,
        primaryLabel = p10Label(isHindi, "लागू करें", "Apply"),
        onPrimaryClick = { onApply(pickedStatus, reasonText.trim()) },
        primaryTestTag = "attendance_chooser_apply_button",
        secondaryLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onSecondaryClick = onDismiss,
        modifier = Modifier.testTag("attendance_student_chooser_sheet")
    ) {
        Text(
            text = p10Label(isHindi, "उपस्थिति स्थिति चुनें:", "Select attendance status:"),
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.labelLarge,
                isHindi = isHindi
            ),
            color = MaterialTheme.colorScheme.onSurface
        )

        StudentAttendanceStatus.entries.forEach { st ->
            val selected = pickedStatus == st
            val tone = statusToneFor(st)
            val palette = semanticColorsFor(tone)
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = if (selected) palette.container else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) palette.solid else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.RadioButton) { pickedStatus = st }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    Icon(
                        imageVector = statusIconFor(st),
                        contentDescription = null,
                        tint = palette.content,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${st.code} — ${statusLabelBilingual(st, isHindi)}",
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = p10Label(isHindi, "भार ${st.weight}", "Weight ${st.weight}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        FormField(
            value = reasonText,
            onValueChange = { reasonText = it },
            label = p10Label(isHindi, "वैकल्पिक कारण / नोट", "Optional reason / note (e.g. fever, family trip)"),
            singleLine = true,
            fieldTestTag = "attendance_chooser_reason_input",
            isHindi = isHindi
        )
    }
}

@Composable
internal fun AttendanceExceptionDialog(
    selectedDateIso: String,
    schoolName: String,
    initialNote: String,
    isHindi: Boolean,
    onAddException: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteInput by remember { mutableStateOf(initialNote) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "कार्य दिवस अपवाद जोड़ें", "Add Working Day Exception"),
        confirmLabel = p10Label(isHindi, "अपवाद जोड़ें", "Add Exception"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onConfirm = { onAddException(noteInput) },
        isHindi = isHindi
    ) {
        Text(
            text = p10Label(
                isHindi,
                "$schoolName के लिए ${formatIstDateDdMmmYyyy(selectedDateIso)} को कार्य दिवस के रूप में चिह्नित करें।",
                "Mark ${formatIstDateDdMmmYyyy(selectedDateIso)} as a working day for $schoolName so teachers can take attendance."
            ),
            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = isHindi),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FormField(
            value = noteInput,
            onValueChange = { noteInput = it },
            label = p10Label(isHindi, "कारण / नोट", "Reason / Note"),
            singleLine = true,
            isHindi = isHindi
        )
    }
}

@Composable
internal fun AttendanceEditHistoryDialog(
    className: String,
    section: String,
    selectedDateIso: String,
    logs: List<StudentAttendanceEditLog>,
    deletedUserUids: Set<String>,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    isHindi: Boolean,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(
            isHindi,
            "संपादन लॉग • $className-$section (${formatIstDateDdMmmYyyy(selectedDateIso)})",
            "Edit Log • $className-$section (${formatIstDateDdMmmYyyy(selectedDateIso)})"
        ),
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        isHindi = isHindi,
        lazyContent = {
            items(logs, key = { it.id }) { log ->
                val editorLabel = AuthorDisplayHelper.resolveAuthorName(
                    authorUid = log.editorUid,
                    storedName = log.editorName,
                    deletedUserUids = deletedUserUids
                )
                InfoCard {
                    Text(
                        text = "$editorLabel • ${formatIstDateTime(log.clientEditedAtMs, isHindi = isHindi)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = log.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (hasMore) {
                item(key = "attendance_edit_logs_load_more") {
                    SecondaryButton(
                        text = if (isLoadingMore) p10Label(isHindi, "लोड हो रहा है...", "Loading...") else p10Label(isHindi, "और लोड करें", "Load more"),
                        onClick = onLoadMore,
                        enabled = !isLoadingMore,
                        isHindi = isHindi,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    )
}

@Composable
internal fun AttendanceAdminSectionsDialog(
    selectedDateIso: String,
    schoolName: String,
    sectionStatuses: List<SectionDailyAttendanceStatus>,
    isHindi: Boolean,
    onSelectSection: (className: String, section: String) -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = p10Label(
            isHindi,
            "अनुभाग स्थिति • ${formatIstDateDdMmmYyyy(selectedDateIso)}",
            "Section Status • ${formatIstDateDdMmmYyyy(selectedDateIso)}"
        ),
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        isHindi = isHindi,
        lazyContent = {
            if (sectionStatuses.isEmpty()) {
                item(key = "attendance_sections_empty") {
                    Text(
                        text = p10Label(isHindi, "$schoolName में कोई अनुभाग नहीं मिला।", "No sections found in $schoolName."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(sectionStatuses, key = { "${it.className}_${it.section}" }) { sec ->
                    InfoCard(
                        onClick = { onSelectSection(sec.className, sec.section) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${p10Label(isHindi, "कक्षा", "Class")} ${sec.className}-${sec.section}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (sec.taken) {
                                        p10Label(
                                            isHindi,
                                            "उपस्थित ${sec.presentEquivalent}/${sec.totalStudents} (${sec.presentPercent}%)",
                                            "Present ${sec.presentEquivalent}/${sec.totalStudents} (${sec.presentPercent}%)"
                                        )
                                    } else {
                                        p10Label(isHindi, "अभी तक दर्ज नहीं", "Not taken yet")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusChip(
                                label = if (sec.taken) p10Label(isHindi, "पूर्ण", "TAKEN") else p10Label(isHindi, "लंबित", "PENDING"),
                                tone = if (sec.taken) StatusTone.SUCCESS else StatusTone.ERROR,
                                isHindi = isHindi
                            )
                        }
                    }
                }
            }
        }
    )
}
