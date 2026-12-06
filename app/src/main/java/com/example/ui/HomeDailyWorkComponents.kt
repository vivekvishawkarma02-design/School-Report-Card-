package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.FeeReceiptRecord
import com.example.domain.FirstTimeGuideState
import com.example.domain.FirstTimeGuideStepId
import com.example.domain.HomeAttentionItem
import com.example.domain.HomeAttentionType
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.HomeRecentReceiptItem
import com.example.domain.HomeRecentStudentItem
import com.example.domain.HomeScheduleItem
import com.example.domain.HomeScheduleType
import com.example.domain.HomeShortcutId
import com.example.domain.HomeStudentSearchResult
import com.example.domain.HomeTodayKpiMetrics
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.SchoolPlanState
import com.example.domain.SyncStatus
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AnimatedSummaryNumber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

internal fun formatHomeHumanDate(dateIso: String): String = runCatching {
    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
    if (parsed != null) SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(parsed) else dateIso
}.getOrDefault(dateIso)

internal fun formatHomeRupees(amount: Int): String {
    val formatter = NumberFormat.getIntegerInstance(Locale("en", "IN"))
    return if (amount < 0) "-₹${formatter.format(-amount)}" else "₹${formatter.format(amount)}"
}

internal fun iconForHomeShortcut(id: HomeShortcutId): ImageVector = when (id) {
    HomeShortcutId.TAKE_ATTENDANCE -> Icons.Default.HowToReg
    HomeShortcutId.COLLECT_FEE -> Icons.Default.Payments
    HomeShortcutId.ADD_STUDENT -> Icons.Default.PersonAdd
    HomeShortcutId.ENTER_MARKS -> Icons.Default.EditNote
    HomeShortcutId.ADD_ENQUIRY -> Icons.Default.ContactPhone
    HomeShortcutId.SEND_DUES_REMINDERS -> Icons.Default.NotificationsActive
    HomeShortcutId.CASH_BOOK -> Icons.Default.AccountBalanceWallet
    HomeShortcutId.CLASS_DIARY -> Icons.Default.MenuBook
    HomeShortcutId.TIMETABLE -> Icons.Default.CalendarMonth
    HomeShortcutId.PENDING_MARKS -> Icons.Default.AssignmentLate
    HomeShortcutId.EXAMS -> Icons.Default.EventNote
    HomeShortcutId.MY_EXAM_DUTIES -> Icons.Default.FactCheck
    HomeShortcutId.STUDENT_REGISTER -> Icons.Default.Groups
    HomeShortcutId.CERTIFICATES -> Icons.Default.Description
    HomeShortcutId.REPORTS -> Icons.Default.Assessment
    HomeShortcutId.TRANSPORT -> Icons.Default.DirectionsBus
    HomeShortcutId.GATE_PASS -> Icons.Default.Badge
    HomeShortcutId.BIRTHDAYS -> Icons.Default.Cake
    HomeShortcutId.REMARKS_PTM -> Icons.AutoMirrored.Filled.Assignment
}

// ============================================================================
// 1. TOP BAR: School name (clickable switcher ONLY if > 1 school) + Today's date
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeTopBarCard(
    activeSchoolName: String,
    activeSchoolId: Long,
    switchableSchools: List<SchoolEntity>,
    dateIso: String,
    session: String,
    syncStatus: SyncStatus,
    pendingWritesCount: Int,
    isHindi: Boolean,
    showReopenGuideButton: Boolean,
    onSelectSchool: (Long) -> Unit,
    onSyncStatusClick: () -> Unit,
    onToggleHindiLabels: () -> Unit,
    onReopenSetupGuide: () -> Unit,
    modifier: Modifier = Modifier,
    planStatus: OrgPlanStatusSnapshot? = null,
    isOwner: Boolean = false,
    onOpenSubscriptionScreen: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val canSwitchSchools = switchableSchools.size > 1
    var showSchoolMenu by remember { mutableStateOf(false) }

    val formattedDate = remember(dateIso) {
        formatHomeHumanDate(dateIso)
    }

    val hasPendingWrites = pendingWritesCount > 0 && syncStatus == SyncStatus.ONLINE
    val syncLabel = when {
        hasPendingWrites -> if (isHindi) "$pendingWritesCount सेव बाकी" else "$pendingWritesCount pending"
        syncStatus == SyncStatus.ONLINE -> if (isHindi) "सिंक है" else "Synced"
        syncStatus == SyncStatus.SYNCING -> if (isHindi) "सिंक..." else "Syncing"
        syncStatus == SyncStatus.OFFLINE -> if (isHindi) "ऑफ़लाइन" else "Offline"
        else -> if (isHindi) "सिंक त्रुटि" else "Sync issue"
    }
    val syncIcon = when {
        hasPendingWrites -> Icons.Default.Sync
        syncStatus == SyncStatus.ONLINE -> Icons.Default.CloudDone
        syncStatus == SyncStatus.SYNCING -> Icons.Default.Sync
        syncStatus == SyncStatus.OFFLINE -> Icons.Default.CloudOff
        else -> Icons.Default.WarningAmber
    }
    val syncTone = when {
        hasPendingWrites -> colors.warningMoneyDue
        syncStatus == SyncStatus.ONLINE -> colors.positiveAmount
        syncStatus == SyncStatus.SYNCING -> MaterialTheme.colorScheme.primary
        syncStatus == SyncStatus.OFFLINE -> colors.warningMoneyDue
        else -> colors.negativeAmount
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("today_hero_header_card"),
        intensity = GlassIntensity.Prominent,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (canSwitchSchools) {
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .heightIn(min = 48.dp)
                                .clickable { showSchoolMenu = true }
                                .testTag("home_school_switcher_trigger")
                        } else {
                            Modifier.testTag("home_school_title_static")
                        }
                    )
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AdaptiveTitleText(
                            text = activeSchoolName.ifBlank { if (isHindi) "विद्यालय" else "School" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 2,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (canSwitchSchools) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = if (isHindi) "स्कूल बदलें" else "Switch school",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = "$formattedDate • $session",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_today_date_label")
                    )
                }
            }

            if (canSwitchSchools) {
                DropdownMenu(
                    expanded = showSchoolMenu,
                    onDismissRequest = { showSchoolMenu = false },
                    modifier = Modifier.testTag("home_school_switcher_menu")
                ) {
                    switchableSchools.forEach { school ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = school.name,
                                    fontWeight = if (school.id == activeSchoolId) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = if (school.id == activeSchoolId) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        colors.textSecondary
                                    }
                                )
                            },
                            onClick = {
                                showSchoolMenu = false
                                onSelectSchool(school.id)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_school_option_${school.id}")
                        )
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdaptiveLabel(
                fullText = syncLabel,
                shortText = syncLabel,
                icon = syncIcon,
                contentColor = syncTone,
                onClick = onSyncStatusClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("today_sync_status_pill")
            )
            AdaptiveLabel(
                fullText = if (isHindi) "EN / हिं" else "EN / हिं",
                shortText = if (isHindi) "हिं" else "EN",
                icon = Icons.Default.Translate,
                contentColor = MaterialTheme.colorScheme.primary,
                onClick = onToggleHindiLabels,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("phase13_language_toggle")
            )
            if (showReopenGuideButton) {
                AdaptiveLabel(
                    fullText = if (isHindi) "सेटअप गाइड" else "Setup guide",
                    shortText = if (isHindi) "गाइड" else "Guide",
                    icon = Icons.Default.CheckCircle,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = onReopenSetupGuide,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reopen_setup_guide_button")
                )
            }
            if (isOwner && planStatus != null) {
                val capLabel = planStatus.chipLimitLabel(isHindi)
                val tierLabel = planStatus.currentPlan.displayName(isHindi)
                val trialNote = if (planStatus.state == SchoolPlanState.TRIAL_7D && planStatus.trialDaysRemaining > 0) {
                    if (isHindi) " • ${planStatus.trialDaysRemaining}दि" else " • ${planStatus.trialDaysRemaining}d"
                } else ""
                val chipTone = when {
                    planStatus.isOverLimit -> colors.negativeAmount
                    planStatus.isApproachingLimit -> colors.warningMoneyDue
                    else -> MaterialTheme.colorScheme.primary
                }
                AdaptiveLabel(
                    fullText = "$tierLabel • ${planStatus.activeChildCount}/$capLabel$trialNote",
                    shortText = "${planStatus.activeChildCount}/$capLabel$trialNote",
                    icon = if (planStatus.isOverLimit || planStatus.isApproachingLimit) {
                        Icons.Default.WarningAmber
                    } else {
                        Icons.Default.WorkspacePremium
                    },
                    contentColor = chipTone,
                    onClick = onOpenSubscriptionScreen,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_plan_chip")
                )
            }
        }
    }
}

// ============================================================================
// 2. TOP SEARCH BOX (Debounced local-first search + Recent searches)
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeStudentSearchCard(
    uiState: SchoolUiState,
    recentStudentIds: List<String>,
    isFeeClerk: Boolean,
    isHindi: Boolean,
    onOpenStudentProfile: (StudentEntity, String) -> Unit,
    onQuickCollectFee: ((StudentEntity, String) -> Unit)? = null,
    onClearRecentSearches: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var rawQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }

    val activeStudents = uiState.sessionStudents
    LaunchedEffect(rawQuery, activeStudents.size) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            debouncedQuery = ""
        } else {
            if (activeStudents.size > 100) {
                delay(150L)
            }
            debouncedQuery = trimmed
        }
    }

    val lookup = remember(
        uiState.activeSchoolDocId,
        uiState.filter.session,
        uiState.allStudents,
        uiState.schoolClasses,
        uiState.teachers
    ) {
        uiState.entityLookup(uiState.activeSchoolDocId, uiState.filter.session)
    }

    val searchResults = remember(debouncedQuery, activeStudents, lookup, uiState.studentDocIdByLongId) {
        if (debouncedQuery.isBlank()) {
            emptyList()
        } else {
            HomeDailyWorkEngine.searchStudents(
                students = activeStudents,
                entityLookup = lookup,
                studentDocIdByLongId = uiState.studentDocIdByLongId,
                query = debouncedQuery,
                limit = 6
            )
        }
    }

    val recentStudents = remember(recentStudentIds, activeStudents, lookup, uiState.studentDocIdByLongId) {
        HomeDailyWorkEngine.resolveRecentSearchedStudents(
            recentDocIds = recentStudentIds,
            accessibleStudents = activeStudents,
            entityLookup = lookup,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            limit = 5
        )
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_student_search_card"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        GlassTextField(
            value = rawQuery,
            onValueChange = { rawQuery = it },
            label = if (isHindi) "छात्र खोजें (नाम, प्रवेश क्र., फ़ोन)" else "Search student (name, adm no, phone)",
            placeholder = if (isHindi) "नाम / Adm No / मोबाइल..." else "Type name, adm no or phone…",
            leadingIcon = Icons.Default.Search,
            trailingIcon = if (rawQuery.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { rawQuery = "" },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_student_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = if (isHindi) "साफ़ करें" else "Clear search"
                        )
                    }
                }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(if (isFeeClerk) "fee_clerk_student_search" else "home_student_search_input")
        )

        if (rawQuery.isBlank()) {
            if (recentStudents.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isHindi) "हाल की खोज" else "Recent searches",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = if (isHindi) "हटाएँ" else "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearRecentSearches)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("home_recent_search_clear")
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recentStudents.forEach { item ->
                        GlassChip(
                            label = "${item.resolvedName} (${item.resolvedClassSection})",
                            selected = false,
                            onClick = { onOpenStudentProfile(item.student, item.studentDocId) },
                            modifier = Modifier.testTag("home_recent_search_${item.student.id}")
                        )
                    }
                }
            }
        } else if (debouncedQuery.isNotBlank()) {
            if (searchResults.isEmpty()) {
                Text(
                    text = if (isHindi) "कोई छात्र नहीं मिला" else "No matching student found",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("home_student_search_empty")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    searchResults.forEach { item ->
                        HomeStudentSearchResultRow(
                            item = item,
                            isHindi = isHindi,
                            showQuickCollect = onQuickCollectFee != null,
                            onOpenProfile = { onOpenStudentProfile(item.student, item.studentDocId) },
                            onCollectFee = { onQuickCollectFee?.invoke(item.student, item.studentDocId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStudentSearchResultRow(
    item: HomeStudentSearchResult,
    isHindi: Boolean,
    showQuickCollect: Boolean,
    onOpenProfile: () -> Unit,
    onCollectFee: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenProfile)
            .testTag("home_search_result_${item.student.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.resolvedName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildList {
                    if (item.resolvedClassSection.isNotBlank()) add(item.resolvedClassSection)
                    if (item.admNo.isNotBlank()) add("Adm ${item.admNo}")
                    if (item.mobile.isNotBlank()) add(item.mobile)
                }.joinToString(" • ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showQuickCollect) {
                GlassButton(
                    text = if (isHindi) "फीस" else "Collect",
                    onClick = onCollectFee,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("fee_clerk_collect_btn_${item.student.id}")
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (isHindi) "प्रोफ़ाइल खोलें" else "Open profile",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// ============================================================================
// 3. OWNER / ADMIN "TODAY" 4 KPI CARDS (Skeleton / "—" no perm / Live count-up)
// ============================================================================

@Composable
fun OwnerTodayKpiGrid(
    kpi: HomeTodayKpiMetrics,
    isLoading: Boolean,
    isHindi: Boolean,
    onOpenAttendanceToday: () -> Unit,
    onOpenTodayCollection: () -> Unit,
    onOpenDuesList: () -> Unit,
    onOpenCashBookToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val colors = AppTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner_admin_today_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "आज का सारांश" else "Today",
            subtitle = if (isHindi) "डिटेल देखने के लिए कार्ड पर टैप करें" else "Tap any card to open filtered view"
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useSingleColumn = maxWidth < 340.dp && density.fontScale >= 1.35f
            val cards: List<@Composable (Modifier) -> Unit> = listOf(
                { mod ->
                    HomeKpiCard(
                        title = if (isHindi) "आज की हाज़िरी" else "Today's attendance",
                        icon = Icons.Default.HowToReg,
                        accent = MaterialTheme.colorScheme.primary,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewAttendance,
                        numericTarget = kpi.attendancePercent,
                        numberFormatter = { "$it%" },
                        fallbackValueText = if (kpi.totalSectionsToday == 0) "—" else "0%",
                        subtitle = when {
                            !kpi.canViewAttendance -> if (isHindi) "अनुमति नहीं" else "No access"
                            kpi.totalSectionsToday == 0 -> if (isHindi) "कोई कक्षा नहीं" else "No classes"
                            kpi.unmarkedClassesCount > 0 -> if (isHindi) {
                                "${kpi.unmarkedClassesCount} कक्षा बाकी"
                            } else {
                                "${kpi.unmarkedClassesCount} not marked"
                            }
                            else -> if (isHindi) {
                                "सभी ${kpi.totalSectionsToday} दर्ज"
                            } else {
                                "All ${kpi.totalSectionsToday} marked"
                            }
                        },
                        onClick = if (kpi.canViewAttendance) onOpenAttendanceToday else null,
                        cardTag = "home_kpi_attendance",
                        skeletonTag = "home_kpi_skeleton_attendance",
                        modifier = mod.calmEnterOnce(0)
                    )
                },
                { mod ->
                    HomeKpiCard(
                        title = if (isHindi) "आज फीस वसूली" else "Fees collected today",
                        icon = Icons.Default.Payments,
                        accent = colors.positiveAmount,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewFees,
                        numericTarget = kpi.feesCollectedTodayRs,
                        numberFormatter = { formatHomeRupees(it) },
                        fallbackValueText = formatHomeRupees(0),
                        subtitle = if (!kpi.canViewFees) {
                            if (isHindi) "अनुमति नहीं" else "No access"
                        } else if (isHindi) {
                            "${kpi.feesCollectedReceiptCount} रसीद"
                        } else {
                            "${kpi.feesCollectedReceiptCount} receipt(s)"
                        },
                        onClick = if (kpi.canViewFees) onOpenTodayCollection else null,
                        cardTag = "home_kpi_fees_today",
                        skeletonTag = "home_kpi_skeleton_fees_today",
                        modifier = mod.calmEnterOnce(1)
                    )
                },
                { mod ->
                    HomeKpiCard(
                        title = if (isHindi) "कुल बकाया फीस" else "Total dues",
                        icon = Icons.Default.CurrencyRupee,
                        accent = if (kpi.totalDuesRs > 0) colors.warningMoneyDue else colors.positiveAmount,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewFees,
                        numericTarget = kpi.totalDuesRs,
                        numberFormatter = { formatHomeRupees(it) },
                        fallbackValueText = formatHomeRupees(0),
                        subtitle = if (!kpi.canViewFees) {
                            if (isHindi) "अनुमति नहीं" else "No access"
                        } else if (isHindi) {
                            "${kpi.studentsWithDuesCount} छात्र"
                        } else {
                            "${kpi.studentsWithDuesCount} student(s)"
                        },
                        onClick = if (kpi.canViewFees) onOpenDuesList else null,
                        cardTag = "home_kpi_total_dues",
                        skeletonTag = "home_kpi_skeleton_total_dues",
                        modifier = mod.calmEnterOnce(2)
                    )
                },
                { mod ->
                    HomeKpiCard(
                        title = if (isHindi) "रोकड़ बही शेष" else "Cash book balance",
                        icon = Icons.Default.AccountBalance,
                        accent = MaterialTheme.colorScheme.secondary,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewCashBook,
                        numericTarget = kpi.cashBookBalanceRs,
                        numberFormatter = { formatHomeRupees(it) },
                        fallbackValueText = formatHomeRupees(0),
                        subtitle = if (!kpi.canViewCashBook) {
                            if (isHindi) "अनुमति नहीं" else "No access"
                        } else if (isHindi) {
                            "आज खर्च: ${formatHomeRupees(kpi.todayExpensesRs)}"
                        } else {
                            "Today out: ${formatHomeRupees(kpi.todayExpensesRs)}"
                        },
                        onClick = if (kpi.canViewCashBook) onOpenCashBookToday else null,
                        cardTag = "home_kpi_cash_balance",
                        skeletonTag = "home_kpi_skeleton_cash_balance",
                        modifier = mod.calmEnterOnce(3)
                    )
                }
            )

            if (useSingleColumn) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    cards.forEach { card -> card(Modifier.fillMaxWidth()) }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        cards[0](Modifier.weight(1f))
                        cards[1](Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        cards[2](Modifier.weight(1f))
                        cards[3](Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeKpiCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    isLoading: Boolean,
    hasPermission: Boolean,
    numericTarget: Int?,
    numberFormatter: (Int) -> String,
    fallbackValueText: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    cardTag: String,
    skeletonTag: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = modifier.testTag(cardTag),
        onClick = if (isLoading) null else onClick,
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (!isLoading && onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.textSecondary.copy(alpha = 0.18f))
                    .testTag(skeletonTag)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(colors.textSecondary.copy(alpha = 0.12f))
            )
        } else {
            if (!hasPermission) {
                Text(
                    text = "—",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.testTag("${cardTag}_no_perm")
                )
            } else if (numericTarget != null) {
                AnimatedSummaryNumber(
                    targetValue = numericTarget,
                    formatter = numberFormatter,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    key = cardTag,
                    modifier = Modifier.testTag("${cardTag}_value")
                )
            } else {
                Text(
                    text = fallbackValueText,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("${cardTag}_value")
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ============================================================================
// 4. SHORTCUTS GRID (Up to 8 large icon buttons + Edit dialog)
// ============================================================================

@Composable
fun HomeShortcutsGridCard(
    shortcuts: List<HomeShortcutId>,
    canEditShortcuts: Boolean,
    isHindi: Boolean,
    onShortcutClick: (HomeShortcutId) -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (shortcuts.isEmpty() && !canEditShortcuts) return
    val colors = AppTheme.colors
    val density = LocalDensity.current

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_shortcuts_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isHindi) "त्वरित कार्य" else "Shortcuts",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (canEditShortcuts) {
                AdaptiveLabel(
                    fullText = if (isHindi) "बदलें" else "Edit",
                    shortText = if (isHindi) "बदलें" else "Edit",
                    icon = Icons.Default.Edit,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = onEditClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_edit_shortcuts_button")
                )
            }
        }

        if (shortcuts.isEmpty()) {
            Text(
                text = if (isHindi) "कोई शॉर्टकट पिन नहीं है — जोड़ने के लिए 'बदलें' दबाएँ" else "No shortcuts pinned — tap Edit to pin up to 8",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phase13_quick_actions_bar")
            ) {
                val containerWidth = maxWidth
                val columns = when {
                    containerWidth >= 540.dp && density.fontScale <= 1.25f -> 4
                    containerWidth < 260.dp -> 1
                    else -> 2
                }
                val rows = shortcuts.chunked(columns)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEachIndexed { colIdx, item ->
                                val idx = rowIdx * columns + colIdx
                                HomeShortcutTile(
                                    shortcut = item,
                                    isHindi = isHindi,
                                    compactLabel = containerWidth < 360.dp || density.fontScale >= 1.25f,
                                    onClick = { onShortcutClick(item) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .calmEnterOnce(idx)
                                )
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeShortcutTile(
    shortcut: HomeShortcutId,
    isHindi: Boolean,
    compactLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val label = when {
        isHindi && compactLabel -> shortcut.shortTitleHi
        isHindi -> shortcut.titleHi
        compactLabel -> shortcut.shortTitleEn
        else -> shortcut.titleEn
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(shortcut.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = iconForHomeShortcut(shortcut),
                        contentDescription = label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EditHomeShortcutsDialog(
    availableShortcuts: List<HomeShortcutId>,
    currentPinned: List<HomeShortcutId>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<HomeShortcutId>) -> Unit,
    onResetToDefaults: () -> Unit
) {
    val colors = AppTheme.colors
    val pinned = remember(currentPinned) {
        mutableStateListOf<HomeShortcutId>().apply {
            addAll(currentPinned.filter { it in availableShortcuts }.distinct().take(HomeShortcutId.MAX_PINNED_SHORTCUTS))
        }
    }
    val unpinned = availableShortcuts.filter { it !in pinned }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "शॉर्टकट बदलें" else "Edit shortcuts",
        subtitle = if (isHindi) {
            "${pinned.size}/${HomeShortcutId.MAX_PINNED_SHORTCUTS} पिन किए गए"
        } else {
            "${pinned.size}/${HomeShortcutId.MAX_PINNED_SHORTCUTS} pinned — reorder or toggle"
        },
        confirmLabel = if (isHindi) "सहेजें" else "Save",
        onConfirm = { onSave(pinned.toList()) },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        confirmTestTag = "home_shortcut_save_button",
        dismissTestTag = "home_shortcut_cancel_button",
        modifier = Modifier.testTag("home_edit_shortcuts_dialog")
    ) {
        GlassButton(
            text = if (isHindi) "डिफ़ॉल्ट रीसेट करें" else "Reset to defaults",
            onClick = {
                onResetToDefaults()
                onDismiss()
            },
            variant = GlassButtonVariant.Secondary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_shortcut_reset_defaults")
        )

        if (pinned.isNotEmpty()) {
            Text(
                text = if (isHindi) "पिन किए गए (क्रम बदलें)" else "Pinned (tap arrows to reorder)",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
            pinned.forEachIndexed { index, shortcut ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Checkbox(
                        checked = true,
                        onCheckedChange = { pinned.remove(shortcut) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_toggle_${shortcut.wireKey}")
                    )
                    Icon(
                        imageVector = iconForHomeShortcut(shortcut),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHindi) shortcut.titleHi else shortcut.titleEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = index > 0,
                        onClick = {
                            if (index > 0) {
                                val item = pinned.removeAt(index)
                                pinned.add(index - 1, item)
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_move_up_${shortcut.wireKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = if (isHindi) "ऊपर" else "Move up"
                        )
                    }
                    IconButton(
                        enabled = index < pinned.lastIndex,
                        onClick = {
                            if (index < pinned.lastIndex) {
                                val item = pinned.removeAt(index)
                                pinned.add(index + 1, item)
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_move_down_${shortcut.wireKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = if (isHindi) "नीचे" else "Move down"
                        )
                    }
                }
            }
        }

        if (unpinned.isNotEmpty()) {
            HorizontalDivider(color = colors.glassSubtleBorder)
            Text(
                text = if (isHindi) "अन्य उपलब्ध शॉर्टकट" else "More available shortcuts",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            unpinned.forEach { shortcut ->
                val canPinMore = pinned.size < HomeShortcutId.MAX_PINNED_SHORTCUTS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = canPinMore) {
                            if (canPinMore) pinned.add(shortcut)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = false,
                        enabled = canPinMore,
                        onCheckedChange = { checked ->
                            if (checked && canPinMore) pinned.add(shortcut)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_toggle_${shortcut.wireKey}")
                    )
                    Icon(
                        imageVector = iconForHomeShortcut(shortcut),
                        contentDescription = null,
                        tint = if (canPinMore) colors.textSecondary else colors.textSecondary.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHindi) shortcut.titleHi else shortcut.titleEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (canPinMore) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

// ============================================================================
// 5. NEEDS ATTENTION (Hide whole section when empty -> calm "All caught up")
// ============================================================================

@Composable
fun HomeNeedsAttentionSection(
    items: List<HomeAttentionItem>,
    isHindi: Boolean,
    onAttentionClick: (HomeAttentionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    if (items.isEmpty()) {
        GlassCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("home_needs_attention_all_caught_up"),
            intensity = GlassIntensity.Subtle,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = colors.positiveAmount,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isHindi) "सब कार्य पूरे हैं — आज कोई लंबित ध्यान देने योग्य काम नहीं" else "All caught up — nothing urgent needs attention right now",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
        return
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_needs_attention_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "ध्यान देने योग्य" else "Needs attention",
            subtitle = if (isHindi) "${items.size} विषय बाकी" else "${items.size} item(s) to check"
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { idx, item ->
                val icon = when (item.type) {
                    HomeAttentionType.MISSING_ATTENDANCE -> Icons.Default.HowToReg
                    HomeAttentionType.PENDING_MARKS -> Icons.Default.AssignmentLate
                    HomeAttentionType.PENDING_JOIN_REQUESTS -> Icons.Default.Groups
                    HomeAttentionType.TRANSPORT_DOCS_EXPIRING -> Icons.Default.DirectionsBus
                    HomeAttentionType.TODAY_BIRTHDAYS -> Icons.Default.Cake
                    HomeAttentionType.FEE_FOLLOWUPS_DUE -> Icons.Default.Payments
                    HomeAttentionType.ENQUIRY_FOLLOWUPS_DUE -> Icons.Default.ContactPhone
                }
                val tone = if (item.isUrgent) colors.warningMoneyDue else MaterialTheme.colorScheme.primary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.glassTintSubtle,
                    border = BorderStroke(1.dp, colors.glassSubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onAttentionClick(item) }
                        .calmEnterOnce(idx)
                        .testTag(item.testTag)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tone.copy(alpha = 0.14f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = tone,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) item.titleHi else item.titleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) item.subtitleHi else item.subtitleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tone.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = item.count.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tone,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 6. TODAY'S SCHEDULE (Exams, PTM, Duties, Substitutions)
// ============================================================================

@Composable
fun HomeTodayScheduleCard(
    items: List<HomeScheduleItem>,
    isHindi: Boolean,
    onScheduleItemClick: (HomeScheduleItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val colors = AppTheme.colors

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_today_schedule_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "आज का कार्यक्रम" else "Today's schedule",
            subtitle = if (isHindi) "परीक्षा, PTM, ड्यूटी व प्रतिस्थापन" else "Exams, PTM, duties & substitutions"
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                val (icon, badgeLabel) = when (item.type) {
                    HomeScheduleType.EXAM -> Icons.Default.EventNote to (if (isHindi) "परीक्षा" else "Exam")
                    HomeScheduleType.PTM -> Icons.AutoMirrored.Filled.Assignment to "PTM"
                    HomeScheduleType.EXAM_DUTY -> Icons.Default.FactCheck to (if (isHindi) "ड्यूटी" else "Duty")
                    HomeScheduleType.SUBSTITUTION -> Icons.Default.SwapHoriz to (if (isHindi) "प्रतिस्थापन" else "Sub")
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.glassTintSubtle,
                    border = BorderStroke(1.dp, colors.glassSubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onScheduleItemClick(item) }
                        .testTag(item.testTag)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = badgeLabel,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) item.titleHi else item.titleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) item.subtitleHi else item.subtitleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.timeLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = item.timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 7. RECENT ACTIVITY (Last 5 receipts + Last 5 added students)
// ============================================================================

@Composable
fun HomeRecentActivityCard(
    recentReceipts: List<HomeRecentReceiptItem>,
    recentStudents: List<HomeRecentStudentItem>,
    isHindi: Boolean,
    onOpenReceipt: (FeeReceiptRecord) -> Unit,
    onOpenStudentProfile: (StudentEntity, String) -> Unit,
    onOpenFeeRegister: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (recentReceipts.isEmpty() && recentStudents.isEmpty()) return
    val colors = AppTheme.colors

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_recent_activity_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "हाल की गतिविधि" else "Recent activity",
            subtitle = if (isHindi) "रसीद या छात्र प्रोफ़ाइल खोलने के लिए टैप करें" else "Tap a receipt or student to open"
        )

        if (recentReceipts.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "अंतिम रसीदें (${recentReceipts.size})" else "Recent receipts (${recentReceipts.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (onOpenFeeRegister != null) {
                    GlassChip(
                        label = if (isHindi) "शुल्क रजिस्टर" else "Fee Register",
                        selected = false,
                        onClick = onOpenFeeRegister,
                        modifier = Modifier.testTag("home_recent_receipts_open_fee_register")
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recentReceipts.forEach { item ->
                    val r = item.receipt
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.glassTintSubtle,
                        border = BorderStroke(1.dp, colors.glassSubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenReceipt(r) }
                            .testTag("home_recent_receipt_${r.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = colors.positiveAmount,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.resolvedStudentName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${r.receiptNumber} • ${item.resolvedClassSection} • ${r.receiptDateIso}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = formatHomeRupees(r.amountPaid),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.positiveAmount,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (recentReceipts.isNotEmpty() && recentStudents.isNotEmpty()) {
            HorizontalDivider(
                color = colors.glassSubtleBorder,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        if (recentStudents.isNotEmpty()) {
            Text(
                text = if (isHindi) "नए जोड़े गए छात्र (${recentStudents.size})" else "Recently added students (${recentStudents.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recentStudents.forEach { item ->
                    val st = item.student
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.glassTintSubtle,
                        border = BorderStroke(1.dp, colors.glassSubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenStudentProfile(st, item.studentDocId) }
                            .testTag("home_recent_student_${st.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = st.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildList {
                                    if (item.resolvedClassSection.isNotBlank()) add(item.resolvedClassSection)
                                    if (st.admNo.isNotBlank()) add("Adm ${st.admNo}")
                                }.joinToString(" • ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 8. EMPTY SCHOOL SETUP GUIDE & COMPACT SETUP PROGRESS CARD
// ============================================================================

@Composable
fun HomeEmptySchoolSetupCard(
    hasClasses: Boolean,
    hasFeeStructure: Boolean,
    isHindi: Boolean,
    showSkipButton: Boolean,
    onAddClasses: () -> Unit,
    onAddStudents: () -> Unit,
    onSetFees: () -> Unit,
    onSkipGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val doneCount = listOf(hasClasses, false, hasFeeStructure).count { it }
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_empty_school_guide"),
        intensity = GlassIntensity.Prominent,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("first_time_setup_guide_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "अपना स्कूल शुरू करें" else "Set up your school",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isHindi) {
                            "दैनिक काम शुरू करने के लिए ये 3 आसान चरण पूरे करें"
                        } else {
                            "Complete these 3 quick steps to start daily work"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (showSkipButton) {
                    Text(
                        text = if (isHindi) "बाद में" else "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onSkipGuide)
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .testTag("skip_setup_guide_button")
                    )
                }
            }

            LinearProgressIndicator(
                progress = { doneCount / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )

            EmptySchoolStepRow(
                stepNumber = 1,
                title = if (isHindi) "कक्षाएँ जोड़ें" else "Add classes",
                subtitle = if (hasClasses) {
                    if (isHindi) "कक्षाएँ तैयार हैं" else "Classes configured"
                } else {
                    if (isHindi) "स्कूल की कक्षाएँ और सेक्शन बनाएँ" else "Create classes and sections for your school"
                },
                completed = hasClasses,
                onClick = onAddClasses,
                testTag = "home_empty_step_classes"
            )
            EmptySchoolStepRow(
                stepNumber = 2,
                title = if (isHindi) "छात्र जोड़ें" else "Add students",
                subtitle = if (isHindi) "छात्र रजिस्टर में नाम जोड़ें या Excel से आयात करें" else "Add students one by one or import in bulk",
                completed = false,
                onClick = onAddStudents,
                testTag = "home_empty_step_students"
            )
            EmptySchoolStepRow(
                stepNumber = 3,
                title = if (isHindi) "फीस संरचना सेट करें" else "Set fees",
                subtitle = if (hasFeeStructure) {
                    if (isHindi) "फीस सेट है" else "Fee structure saved"
                } else {
                    if (isHindi) "मासिक ट्यूशन व परीक्षा शुल्क तय करें" else "Configure monthly tuition and exam fees"
                },
                completed = hasFeeStructure,
                onClick = onSetFees,
                testTag = "home_empty_step_fees"
            )
        }
    }
}

@Composable
private fun EmptySchoolStepRow(
    stepNumber: Int,
    title: String,
    subtitle: String,
    completed: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (completed) colors.positiveAmount.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (completed) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.positiveAmount,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = stepNumber.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Compact setup progress strip shown for Owner/Admin when the school already has students
 * but still has unfinished onboarding steps (and the user hasn't skipped the guide).
 * Preserves Phase 13 test tags (`first_time_setup_guide_card`, `skip_setup_guide_button`)
 * without crowding daily work cards.
 */
@Composable
fun HomeCompactSetupProgressCard(
    guide: FirstTimeGuideState,
    isHindi: Boolean,
    onStepClick: (FirstTimeGuideStepId) -> Unit,
    onSkipGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val nextStep = guide.steps.firstOrNull { !it.isCompleted } ?: return
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("first_time_setup_guide_card"),
        intensity = GlassIntensity.Subtle,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onStepClick(nextStep.id) }
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = if (isHindi) {
                        "सेटअप ${guide.completedCount}/${guide.totalCount} • अगला: ${nextStep.titleHi}"
                    } else {
                        "Setup ${guide.completedCount}/${guide.totalCount} • Next: ${nextStep.titleEn}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (isHindi) "हटाएँ" else "Skip",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onSkipGuide)
                    .padding(horizontal = 10.dp, vertical = 14.dp)
                    .testTag("skip_setup_guide_button")
            )
        }
    }
}

// ============================================================================
// 9. NO-ACCESS CALM STATE (Users with zero module permissions assigned yet)
// ============================================================================

@Composable
fun HomeNoAccessCard(
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_no_access_card"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = if (isHindi) "अभी कोई मॉड्यूल आवंटित नहीं है" else "No modules assigned yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isHindi) {
                    "कृपया अपने स्कूल स्वामी (Owner) से अनुमति देने का अनुरोध करें।"
                } else {
                    "Ask your school Owner to assign your role or modules."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
