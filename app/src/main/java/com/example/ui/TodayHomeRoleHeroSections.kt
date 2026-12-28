package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.FeeClerkTodayData
import com.example.domain.LeaveStatus
import com.example.domain.TeacherTodayData
import com.example.domain.TodayHomeEngine
import com.example.domain.TodayQuickAction
import com.example.domain.TodayQuickActionId
import com.example.ui.design.DesignTokens
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.ui.theme.rememberCountUpOnce

// ============================================================================
// 4. TEACHER "TODAY" HERO SECTION (Big Take Attendance CTA + Pending Marks + Leave Status)
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherTodayHeroSection(
    teacherData: TeacherTodayData,
    dateIso: String,
    isHindi: Boolean,
    canViewMarks: Boolean,
    canViewTimetable: Boolean,
    onTakeAttendance: (String, String, String, String) -> Unit,
    onOpenPendingMarks: () -> Unit,
    onOpenLeaveTab: () -> Unit,
    onOpenExamDuties: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val fontScale = LocalDensity.current.fontScale
    val colors = AppTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("teacher_today_hero_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (teacherData.classAttendanceTargets.isNotEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                intensity = GlassIntensity.Prominent
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "मेरी कक्षा की आज की हाज़िरी", "My Section Attendance Today"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    teacherData.classAttendanceTargets.forEach { target ->
                        val statusSub = if (target.alreadyTakenToday) {
                            p10Label(
                                isHindi,
                                "हाज़िरी हो चुकी • ${target.presentCount}/${target.studentCount} उपस्थित",
                                "Taken • ${target.presentCount}/${target.studentCount} present"
                            )
                        } else {
                            p10Label(
                                isHindi,
                                "अभी हाज़िरी बाकी (${target.studentCount} छात्र)",
                                "Not taken yet (${target.studentCount} students)"
                            )
                        }
                        val ctaTint = if (target.alreadyTakenToday) {
                            colors.positiveAmountContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                        val ctaAccent = if (target.alreadyTakenToday) {
                            colors.positiveAmount
                        } else {
                            colors.primaryAccent
                        }
                        GlassCard(
                            onClick = {
                                onTakeAttendance(target.schoolDocId, target.className, target.section, dateIso)
                            },
                            intensity = GlassIntensity.Prominent,
                            tintOverride = ctaTint,
                            borderOverride = BorderStroke(1.dp, ctaAccent.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("teacher_big_take_attendance_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FactCheck,
                                    contentDescription = null,
                                    tint = ctaAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    AdaptiveTitleText(
                                        text = p10Label(
                                            isHindi,
                                            "हाज़िरी लें — कक्षा ${target.className}-${target.section}",
                                            "Take Attendance — Class ${target.className}-${target.section}"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 2
                                    )
                                    Text(
                                        text = statusSub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = ctaAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val singleCol = maxWidth < 340.dp && fontScale >= 1.3f
            val pendingTile: @Composable (Modifier) -> Unit = { mod ->
                val animatedPending = rememberCountUpOnce(teacherData.pendingMarksCount)
                TodayMetricTile(
                    title = p10Label(isHindi, "बकाया अंक प्रविष्टि", "Pending Marks Entry"),
                    bigValue = animatedPending.toString(),
                    subtitle = if (teacherData.pendingMarksCount > 0) {
                        p10Label(isHindi, "भरने के लिए टैप करें", "Tap to complete marks")
                    } else {
                        p10Label(isHindi, "सभी अंक पूरे हैं", "All marks up to date")
                    },
                    icon = Icons.Filled.AssignmentLate,
                    accentColor = if (teacherData.pendingMarksCount > 0) colors.warningMoneyDue else colors.positiveAmount,
                    containerTint = null,
                    onClick = onOpenPendingMarks,
                    modifier = mod.testTag("teacher_today_pending_marks")
                )
            }
            val dutiesTile: @Composable (Modifier) -> Unit = { mod ->
                val animatedDuties = rememberCountUpOnce(teacherData.upcomingExamDutiesCount)
                TodayMetricTile(
                    title = p10Label(isHindi, "मेरी परीक्षा ड्यूटी", "My Exam Duties"),
                    bigValue = animatedDuties.toString(),
                    subtitle = if (teacherData.upcomingExamDutiesCount > 0) {
                        p10Label(isHindi, "आगामी निरीक्षक ड्यूटी", "Upcoming invigilation")
                    } else {
                        p10Label(isHindi, "कोई आगामी ड्यूटी नहीं", "No upcoming duties")
                    },
                    icon = Icons.Filled.EventNote,
                    accentColor = colors.primaryAccent,
                    containerTint = null,
                    onClick = onOpenExamDuties,
                    modifier = mod.testTag("teacher_today_exam_duties")
                )
            }
            if (singleCol) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canViewMarks) pendingTile(Modifier.fillMaxWidth())
                    dutiesTile(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canViewMarks) pendingTile(Modifier.weight(1f))
                    dutiesTile(Modifier.weight(1f))
                }
            }
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("teacher_today_leave_status")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    val titleRow: @Composable (Modifier) -> Unit = { mod ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = mod
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventBusy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "मेरी छुट्टी की स्थिति", "My Leave Status"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                    }
                    if (isTight || !canViewTimetable) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            titleRow(Modifier.fillMaxWidth())
                            if (canViewTimetable) {
                                GlassButton(
                                    text = p10Label(isHindi, "छुट्टी देखें", "Open Leaves"),
                                    onClick = onOpenLeaveTab,
                                    variant = GlassButtonVariant.Text,
                                    modifier = Modifier.testTag("teacher_open_leave_button")
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            titleRow(Modifier.weight(1f))
                            GlassButton(
                                text = p10Label(isHindi, "छुट्टी देखें", "Open Leaves"),
                                onClick = onOpenLeaveTab,
                                variant = GlassButtonVariant.Text,
                                modifier = Modifier.testTag("teacher_open_leave_button")
                            )
                        }
                    }
                }

                if (teacherData.leaveStatus.totalCount == 0) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "अभी कोई छुट्टी का आवेदन नहीं है।",
                            "No leave applications recorded yet."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LeaveCountChip(
                            label = p10Label(isHindi, "लंबित: ${teacherData.leaveStatus.pendingCount}", "Pending: ${teacherData.leaveStatus.pendingCount}"),
                            bg = colors.warningMoneyDueContainer,
                            fg = colors.onWarningContainer
                        )
                        LeaveCountChip(
                            label = p10Label(isHindi, "स्वीकृत: ${teacherData.leaveStatus.approvedCount}", "Approved: ${teacherData.leaveStatus.approvedCount}"),
                            bg = colors.positiveAmountContainer,
                            fg = colors.onSuccessContainer
                        )
                        if (teacherData.leaveStatus.rejectedCount > 0) {
                            LeaveCountChip(
                                label = p10Label(isHindi, "अस्वीकृत: ${teacherData.leaveStatus.rejectedCount}", "Rejected: ${teacherData.leaveStatus.rejectedCount}"),
                                bg = colors.negativeAmountContainer,
                                fg = colors.onDangerContainer
                            )
                        }
                    }
                    teacherData.leaveStatus.recentLeaves.forEach { lv ->
                        val statusLabel = when (lv.status) {
                            LeaveStatus.APPROVED -> p10Label(isHindi, "स्वीकृत", "Approved")
                            LeaveStatus.PENDING -> p10Label(isHindi, "लंबित", "Pending")
                            LeaveStatus.REJECTED -> p10Label(isHindi, "अस्वीकृत", "Rejected")
                            LeaveStatus.CANCELLED -> p10Label(isHindi, "रद्द", "Cancelled")
                        }
                        val dateRange = if (lv.startDate == lv.endDate) lv.startDate else "${lv.startDate} → ${lv.endDate}"
                        Text(
                            text = "• $dateRange — ${lv.reasonType.label} ($statusLabel)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaveCountChip(label: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(AppTheme.radii.sm),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

// ============================================================================
// 5. FEE CLERK "TODAY" HERO SECTION (1-Tap Instant Search + Today Collection + Send Queue)
// ============================================================================

@Composable
fun FeeClerkTodayHeroSection(
    feeClerkData: FeeClerkTodayData,
    students: List<StudentEntity>,
    isHindi: Boolean,
    onCollectFeeForStudent: (StudentEntity) -> Unit,
    onOpenFeeCollection: () -> Unit,
    onOpenSendQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val matchingStudents = remember(students, searchQuery) {
        TodayHomeEngine.searchStudentsForFeeClerk(students, searchQuery, limit = 8)
    }
    val fontScale = LocalDensity.current.fontScale
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fee_clerk_today_hero_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            intensity = GlassIntensity.Prominent
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "छात्र खोजें और तुरंत फीस लें", "Find Student & Collect Fee (1 Tap)"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = p10Label(isHindi, "छात्र खोजें", "Search student"),
                    placeholder = p10Label(
                        isHindi,
                        "नाम, एडमिशन नंबर या मोबाइल नंबर लिखें…",
                        "Type student name, admission no. or mobile…"
                    ),
                    leadingIcon = Icons.Filled.Search,
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("fee_clerk_clear_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = p10Label(isHindi, "साफ़ करें", "Clear")
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fee_clerk_student_search")
                )

                if (searchQuery.isBlank()) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "सक्रिय छात्र: ${feeClerkData.totalActiveStudentsInSchool} • नाम, एडमिशन नं. या मोबाइल के आखिरी 4 अंक लिखें।",
                            "${feeClerkData.totalActiveStudentsInSchool} active students • Search by name, admission no., or mobile digits."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else if (matchingStudents.isEmpty()) {
                    FriendlyEmptyStateCard(
                        icon = Icons.Filled.Search,
                        title = p10Label(isHindi, "कोई छात्र नहीं मिला", "No matching student found"),
                        message = p10Label(
                            isHindi,
                            "स्पेलिंग जांचें, मोबाइल नंबर के आखिरी अंक डालें या ऊपर से सही स्कूल चुनें।",
                            "Check spelling, try mobile digits, or switch school from the top bar."
                        ),
                        actionLabel = p10Label(isHindi, "खोज साफ़ करें", "Clear search"),
                        onAction = { searchQuery = "" }
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        matchingStudents.forEach { st ->
                            GlassSurface(
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .minimumInteractiveComponentSize()
                                    .clickable { onCollectFeeForStudent(st) }
                                    .testTag("fee_clerk_result_${st.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        AdaptiveTitleText(
                                            text = st.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        val details = buildList {
                                            add("${st.className}-${st.section}")
                                            if (st.admNo.isNotBlank()) add("Adm ${st.admNo}")
                                            if (st.mobile.isNotBlank()) add(st.mobile)
                                        }.joinToString(" • ")
                                        Text(
                                            text = details,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    GlassButton(
                                        text = p10Label(isHindi, "फीस लें", "Collect"),
                                        onClick = { onCollectFeeForStudent(st) },
                                        variant = GlassButtonVariant.Primary,
                                        modifier = Modifier.testTag("fee_clerk_collect_btn_${st.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val singleCol = maxWidth < 340.dp && fontScale >= 1.3f
            val collectionTile: @Composable (Modifier) -> Unit = { mod ->
                val animatedRs = rememberCountUpOnce(feeClerkData.todayCollectionRs)
                TodayMetricTile(
                    title = p10Label(isHindi, "आज की कुल वसूली", "Today's Collection"),
                    bigValue = formatRs(animatedRs),
                    subtitle = p10Label(
                        isHindi,
                        "${feeClerkData.todayReceiptCount} रसीद आज",
                        "${feeClerkData.todayReceiptCount} receipt(s) today"
                    ),
                    icon = Icons.Filled.AccountBalanceWallet,
                    accentColor = colors.positiveAmount,
                    containerTint = null,
                    onClick = onOpenFeeCollection,
                    modifier = mod.testTag("fee_clerk_today_collection")
                )
            }
            val queueTile: @Composable (Modifier) -> Unit = { mod ->
                val animatedQueue = rememberCountUpOnce(feeClerkData.unsentDuesQueueCount)
                TodayMetricTile(
                    title = p10Label(isHindi, "भेजने बाकी बकाया", "Unsent Dues Queue"),
                    bigValue = animatedQueue.toString(),
                    subtitle = if (feeClerkData.unsentDuesQueueCount > 0) {
                        p10Label(
                            isHindi,
                            "कुल ${formatRs(feeClerkData.unsentDuesTotalRs)} • व्हाट्सऐप भेजें",
                            "${formatRs(feeClerkData.unsentDuesTotalRs)} due • Send now"
                        )
                    } else {
                        p10Label(isHindi, "सभी रिमाइंडर भेजे गए", "All reminders sent")
                    },
                    icon = Icons.Filled.MarkChatUnread,
                    accentColor = if (feeClerkData.unsentDuesQueueCount > 0) colors.warningMoneyDue else colors.positiveAmount,
                    containerTint = null,
                    onClick = onOpenSendQueue,
                    modifier = mod.testTag("fee_clerk_unsent_dues")
                )
            }
            if (singleCol) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    collectionTile(Modifier.fillMaxWidth())
                    queueTile(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    collectionTile(Modifier.weight(1f))
                    queueTile(Modifier.weight(1f))
                }
            }
        }
    }
}

// ============================================================================
// 6. BOTTOM / FLOATING QUICK ACTIONS ROW (3 Most-Used Actions for User's Role)
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayQuickActionsBar(
    actions: List<TodayQuickAction>,
    isHindi: Boolean,
    onActionClick: (TodayQuickActionId) -> Unit,
    modifier: Modifier = Modifier
) {
    if (actions.isEmpty()) return
    val fontScale = LocalDensity.current.fontScale
    val radii = AppTheme.radii

    GlassSurface(
        shape = RoundedCornerShape(radii.lg),
        intensity = GlassIntensity.Prominent,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("phase13_quick_actions_bar")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
            if (isTight) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    actions.take(3).forEachIndexed { index, action ->
                        QuickActionPillButton(
                            action = action,
                            isPrimary = index == 0,
                            isHindi = isHindi,
                            onClick = { onActionClick(action.id) }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    actions.take(3).forEachIndexed { index, action ->
                        QuickActionPillButton(
                            action = action,
                            isPrimary = index == 0,
                            isHindi = isHindi,
                            onClick = { onActionClick(action.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionPillButton(
    action: TodayQuickAction,
    isPrimary: Boolean,
    isHindi: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = quickActionIcon(action.id)
    val bg = if (isPrimary) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    }
    val fg = if (isPrimary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.button),
        color = bg,
        modifier = modifier
            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(action.testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = p10Label(isHindi, action.titleHi, action.titleEn),
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = p10Label(isHindi, action.titleHi, action.titleEn),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun quickActionIcon(id: TodayQuickActionId): ImageVector = when (id) {
    TodayQuickActionId.TAKE_STUDENT_ATTENDANCE -> Icons.Filled.FactCheck
    TodayQuickActionId.COLLECT_FEE -> Icons.Filled.AccountBalanceWallet
    TodayQuickActionId.SEND_FEE_QUEUE -> Icons.Filled.MarkChatUnread
    TodayQuickActionId.ENTER_MARKS -> Icons.Filled.EditNote
    TodayQuickActionId.PENDING_MARKS -> Icons.Filled.AssignmentLate
    TodayQuickActionId.TIMETABLE -> Icons.Filled.CalendarMonth
    TodayQuickActionId.TEACHER_LEAVE -> Icons.Filled.EventBusy
    TodayQuickActionId.CASH_BOOK -> Icons.Filled.AccountBalance
    TodayQuickActionId.ENQUIRY -> Icons.Filled.ContactPhone
    TodayQuickActionId.STOCK -> Icons.Filled.Inventory2
    TodayQuickActionId.EXAMS -> Icons.Filled.EventNote
    TodayQuickActionId.STUDENT_REGISTER -> Icons.Filled.Badge
    TodayQuickActionId.CERTIFICATES -> Icons.Filled.Verified
    TodayQuickActionId.SCHOOLS -> Icons.Filled.School
}

// ============================================================================
// 7. REUSABLE FRIENDLY EMPTY STATE CARD
// ============================================================================

@Composable
fun FriendlyEmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    EmptyState(
        icon = icon,
        title = title,
        message = message,
        actionLabel = actionLabel,
        onAction = onAction,
        modifier = modifier
    )
}

internal fun formatRs(amount: Int): String =
    com.example.ui.design.formatIndianRupees(amount)

@Composable
internal fun TodayMetricTile(
    title: String,
    bigValue: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    containerTint: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val glass = AppTheme.glass
    val resolvedTint = containerTint ?: if (glass.glassEnabled) colors.glassTint else colors.solidSurface
    val resolvedBorder = if (containerTint != null) accentColor.copy(alpha = 0.35f) else {
        if (glass.glassEnabled) colors.glassBorder else colors.solidBorder
    }

    Surface(
        shape = RoundedCornerShape(radii.lg),
        color = resolvedTint,
        border = BorderStroke(1.dp, resolvedBorder),
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(radii.lg))
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = accentColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = bigValue,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            AdaptiveTitleText(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
