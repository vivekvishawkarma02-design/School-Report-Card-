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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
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
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.HomeShortcutId
import com.example.domain.HomeStudentSearchResult
import com.example.domain.HomeTodayKpiMetrics
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.SyncStatus
import com.example.ui.design.DesignTokens
import com.example.ui.design.SkeletonBlock
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.AppWindowWidthClass
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.theme.AnimatedSummaryNumber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.ThemeDashboardLayout
import com.example.ui.theme.architectureCardDecoration
import com.example.ui.theme.calmEnterOnce
import com.example.ui.theme.shapeForArchitecture
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

internal fun formatHomeHumanDate(dateIso: String): String =
    AppDateFormatter.formatDisplayDate(dateIso)

internal fun formatHomeRupees(amount: Int): String =
    com.example.ui.design.formatIndianRupees(amount)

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
// 1. UNIVERSAL HEADER: School logo + School name (+ switcher ONLY if > 1 school) + Date & Session
// ============================================================================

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
    activeSchoolLogoBase64: String = "",
    planStatus: OrgPlanStatusSnapshot? = null,
    isOwner: Boolean = false,
    onOpenSubscriptionScreen: () -> Unit = {},
    onOpenMessenger: (() -> Unit)? = null,
    onOpenAiHelper: (() -> Unit)? = null,
    messengerUnreadCount: Int = 0
) {
    val resolvedLogoBase64 = activeSchoolLogoBase64.ifBlank {
        switchableSchools.firstOrNull { it.id == activeSchoolId }?.logoBase64.orEmpty()
    }
    val formattedDate = remember(dateIso, isHindi) {
        AppDateFormatter.formatDisplayDate(dateIso, isHindi)
    }
    val subtitle = remember(formattedDate, session) {
        if (session.isNotBlank()) "$formattedDate • $session" else formattedDate
    }

    UniversalSchoolHeader(
        schoolName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchoolName, isHindi),
        schoolLogoBase64 = resolvedLogoBase64,
        activeSchoolId = activeSchoolId,
        switchableSchools = switchableSchools,
        subtitle = subtitle,
        isHindi = isHindi,
        onSelectSchool = onSelectSchool,
        onToggleLanguage = null,
        planStatus = planStatus,
        isOwner = isOwner,
        onOpenSubscriptionScreen = onOpenSubscriptionScreen,
        planChipTestTag = "home_plan_chip",
        showReopenGuideButton = showReopenGuideButton,
        onReopenSetupGuide = onReopenSetupGuide,
        asCard = true,
        applyStatusBarInsets = false,
        headerTestTag = "today_hero_header_card",
        switcherTestTag = "home_school_switcher_trigger",
        staticTitleTestTag = "home_school_title_static",
        subtitleTestTag = "home_today_date_label",
        trailingActions = if (onOpenAiHelper != null || onOpenMessenger != null) {
            {
                if (onOpenAiHelper != null) {
                    androidx.compose.material3.IconButton(
                        onClick = onOpenAiHelper,
                        modifier = Modifier.testTag("home_header_ai_helper_button")
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.AutoAwesome,
                            contentDescription = suiteUiStr(isHindi, "AI सहायक", "AI Helper"),
                            tint = AppTheme.colors.primaryAccent
                        )
                    }
                }
                if (onOpenMessenger != null) {
                    androidx.compose.material3.IconButton(
                        onClick = onOpenMessenger,
                        modifier = Modifier.testTag("home_header_messenger_button")
                    ) {
                        if (messengerUnreadCount > 0) {
                            androidx.compose.material3.BadgedBox(
                                badge = {
                                    androidx.compose.material3.Badge {
                                        androidx.compose.material3.Text(if (messengerUnreadCount > 9) "9+" else "$messengerUnreadCount")
                                    }
                                }
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Forum,
                                    contentDescription = suiteUiStr(isHindi, "कैंपस मैसेंजर", "Campus Messenger"),
                                    tint = AppTheme.colors.primaryAccent
                                )
                            }
                        } else {
                            androidx.compose.material3.Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.Forum,
                                contentDescription = suiteUiStr(isHindi, "कैंपस मैसेंजर", "Campus Messenger"),
                                tint = AppTheme.colors.primaryAccent
                            )
                        }
                    }
                }
            }
        } else null,
        modifier = modifier
    )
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
    modifier: Modifier = Modifier,
    onOpenQuickDesk: ((StudentEntity?) -> Unit)? = null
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
            label = suiteUiStr(isHindi, "छात्र खोजें (नाम, प्रवेश क्र., फ़ोन)", "Search student (name, adm no, phone)"),
            placeholder = suiteUiStr(isHindi, "नाम / प्रवेश क्र. / मोबाइल...", "Type name, adm no or phone…"),
            leadingIcon = Icons.Default.Search,
            trailingIcon = if (rawQuery.isNotEmpty() || onOpenQuickDesk != null) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onOpenQuickDesk != null) {
                            IconButton(
                                onClick = { onOpenQuickDesk(searchResults.firstOrNull()?.student) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_quick_desk_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = suiteUiStr(
                                        isHindi,
                                        "वन-टैप छात्र डेस्क व रसीद सत्यापन",
                                        "1-Tap Student Desk & Verify"
                                    ),
                                    tint = colors.primaryAccent
                                )
                            }
                        }
                        if (rawQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { rawQuery = "" },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_student_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = suiteUiStr(isHindi, "साफ़ करें", "Clear search")
                                )
                            }
                        }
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
                            text = suiteUiStr(isHindi, "हाल की खोज", "Recent searches"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = suiteUiStr(isHindi, "हटाएँ", "Clear"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppTheme.radii.sm))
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
                    text = suiteUiStr(isHindi, "कोई छात्र नहीं मिला", "No matching student found"),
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
    val rowShape = RoundedCornerShape(AppTheme.radii.md)
    Surface(
        shape = rowShape,
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(rowShape)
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
                    if (item.admNo.isNotBlank()) add(suiteUiFmt(isHindi, "प्रवेश {0}", "Adm {0}", item.admNo))
                    if (item.mobile.isNotBlank()) add(item.mobile)
                }.joinToString(" • ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showQuickCollect) {
                GlassButton(
                    text = suiteUiStr(isHindi, "फीस", "Collect"),
                    onClick = onCollectFee,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("fee_clerk_collect_btn_${item.student.id}")
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = suiteUiStr(isHindi, "प्रोफ़ाइल खोलें", "Open profile"),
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
            title = suiteUiStr(isHindi, "आज का सारांश", "Today"),
            subtitle = suiteUiStr(isHindi, "डिटेल देखने के लिए कार्ड पर टैप करें", "Tap any card to open filtered view"))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useSingleColumn = maxWidth < 290.dp ||
                (maxWidth < 340.dp && density.fontScale >= 1.35f) ||
                density.fontScale >= 1.75f
            val useFourColumns = !useSingleColumn &&
                AdaptiveLayoutRules.windowWidthClassFor(maxWidth) == AppWindowWidthClass.Expanded &&
                density.fontScale < 1.35f
            val cards: List<@Composable (Modifier) -> Unit> = listOf(
                { mod ->
                    HomeKpiCard(
                        title = suiteUiStr(isHindi, "आज की हाज़िरी", "Today's attendance"),
                        icon = Icons.Default.HowToReg,
                        accent = MaterialTheme.colorScheme.primary,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewAttendance,
                        numericTarget = kpi.attendancePercent,
                        numberFormatter = { "$it%" },
                        fallbackValueText = if (kpi.totalSectionsToday == 0) "—" else "0%",
                        subtitle = when {
                            !kpi.canViewAttendance -> suiteUiStr(isHindi, "अनुमति नहीं", "No access")
                            kpi.totalSectionsToday == 0 -> suiteUiStr(isHindi, "कोई कक्षा नहीं", "No classes")
                            kpi.unmarkedClassesCount > 0 -> suiteUiFmt(isHindi, "{0} कक्षा बाकी", "{0} not marked", kpi.unmarkedClassesCount)
                            else -> suiteUiFmt(isHindi, "सभी {0} दर्ज", "All {0} marked", kpi.totalSectionsToday)
                        },
                        onClick = if (kpi.canViewAttendance) onOpenAttendanceToday else null,
                        cardTag = "home_kpi_attendance",
                        skeletonTag = "home_kpi_skeleton_attendance",
                        modifier = mod.calmEnterOnce(0)
                    )
                },
                { mod ->
                    HomeKpiCard(
                        title = suiteUiStr(isHindi, "आज फीस वसूली", "Fees collected today"),
                        icon = Icons.Default.Payments,
                        accent = colors.positiveAmount,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewFees,
                        numericTarget = kpi.feesCollectedTodayRs,
                        numberFormatter = { formatHomeRupees(it) },
                        fallbackValueText = formatHomeRupees(0),
                        subtitle = if (!kpi.canViewFees) {
                            suiteUiStr(isHindi, "अनुमति नहीं", "No access")
                        } else suiteUiFmt(isHindi, "{0} रसीद", "{0} receipt(s)", kpi.feesCollectedReceiptCount),
                        onClick = if (kpi.canViewFees) onOpenTodayCollection else null,
                        cardTag = "home_kpi_fees_today",
                        skeletonTag = "home_kpi_skeleton_fees_today",
                        modifier = mod.calmEnterOnce(1)
                    )
                },
                { mod ->
                    HomeKpiCard(
                        title = suiteUiStr(isHindi, "कुल बकाया फीस", "Total dues"),
                        icon = Icons.Default.CurrencyRupee,
                        accent = if (kpi.totalDuesRs > 0) colors.warningMoneyDue else colors.positiveAmount,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewFees,
                        numericTarget = kpi.totalDuesRs,
                        numberFormatter = { formatHomeRupees(it) },
                        fallbackValueText = formatHomeRupees(0),
                        subtitle = if (!kpi.canViewFees) {
                            suiteUiStr(isHindi, "अनुमति नहीं", "No access")
                        } else suiteUiFmt(isHindi, "{0} छात्र", "{0} student(s)", kpi.studentsWithDuesCount),
                        onClick = if (kpi.canViewFees) onOpenDuesList else null,
                        cardTag = "home_kpi_total_dues",
                        skeletonTag = "home_kpi_skeleton_total_dues",
                        modifier = mod.calmEnterOnce(2)
                    )
                },
                { mod ->
                    HomeKpiCard(
                        title = suiteUiStr(isHindi, "रोकड़ बही शेष", "Cash book balance"),
                        icon = Icons.Default.AccountBalance,
                        accent = MaterialTheme.colorScheme.secondary,
                        isLoading = isLoading,
                        hasPermission = kpi.canViewCashBook,
                        numericTarget = kpi.cashBookBalanceRs,
                        numberFormatter = { formatHomeRupees(it) },
                        fallbackValueText = formatHomeRupees(0),
                        subtitle = if (!kpi.canViewCashBook) {
                            suiteUiStr(isHindi, "अनुमति नहीं", "No access")
                        } else suiteUiFmt(isHindi, "आज खर्च: {0}", "Today out: {0}", formatHomeRupees(kpi.todayExpensesRs)),
                        onClick = if (kpi.canViewCashBook) onOpenCashBookToday else null,
                        cardTag = "home_kpi_cash_balance",
                        skeletonTag = "home_kpi_skeleton_cash_balance",
                        modifier = mod.calmEnterOnce(3)
                    )
                }
            )

            val archLayout = AppTheme.architecture.dashboardLayout
            val useListLedgerLayout = useSingleColumn ||
                archLayout == ThemeDashboardLayout.LEDGER_REGISTER ||
                archLayout == ThemeDashboardLayout.SWISS_INDEX_COLUMNS
            val useBentoAsymmetric = !useListLedgerLayout && !useFourColumns &&
                (archLayout == ThemeDashboardLayout.BENTO_ASYMMETRIC ||
                    archLayout == ThemeDashboardLayout.EXPRESSIVE_HERO)
            if (useListLedgerLayout) {
                Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)) {
                    cards.forEach { card -> card(Modifier.fillMaxWidth()) }
                }
            } else if (useFourColumns) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)
                ) {
                    cards.forEach { card -> card(Modifier.weight(1f)) }
                }
            } else if (useBentoAsymmetric) {
                Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
                    cards[0](Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)
                    ) {
                        cards[1](Modifier.weight(1f))
                        cards[2](Modifier.weight(1f))
                    }
                    cards[3](Modifier.fillMaxWidth())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)
                    ) {
                        cards[0](Modifier.weight(1f))
                        cards[1](Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)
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
    val arch = AppTheme.architecture
    val badgeContainer = when (accent) {
        colors.positiveAmount -> colors.positiveAmountContainer
        colors.warningMoneyDue -> colors.warningMoneyDueContainer
        colors.negativeAmount -> colors.negativeAmountContainer
        MaterialTheme.colorScheme.secondary -> colors.secondaryContainer
        else -> colors.infoContainer
    }
    GlassCard(
        modifier = modifier.testTag(cardTag),
        onClick = if (isLoading) null else onClick,
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(AppTheme.spacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = shapeForArchitecture(arch, arch.cornerSmallDp),
                color = badgeContainer,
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
            SkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .testTag(skeletonTag),
                height = 24.dp,
                cornerRadius = DesignTokens.Spacing.xs
            )
            SkeletonBlock(
                modifier = Modifier.fillMaxWidth(0.85f),
                height = 14.dp,
                cornerRadius = DesignTokens.Spacing.xs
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
                maxLines = 2,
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
                text = suiteUiStr(isHindi, "त्वरित कार्य", "Shortcuts"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (canEditShortcuts) {
                AdaptiveLabel(
                    fullText = suiteUiStr(isHindi, "बदलें", "Edit"),
                    shortText = suiteUiStr(isHindi, "बदलें", "Edit"),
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
                text = suiteUiStr(isHindi, "कोई शॉर्टकट पिन नहीं है — जोड़ने के लिए 'बदलें' दबाएँ", "No shortcuts pinned — tap Edit to pin up to 8"),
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
                val dashLayout = AppTheme.architecture.dashboardLayout
                val columns = when {
                    containerWidth >= 540.dp && density.fontScale <= 1.25f -> 4
                    containerWidth < 260.dp || (density.fontScale >= 1.75f && containerWidth < 380.dp) -> 1
                    dashLayout == ThemeDashboardLayout.LEDGER_REGISTER ||
                        dashLayout == ThemeDashboardLayout.SWISS_INDEX_COLUMNS -> 1
                    dashLayout == ThemeDashboardLayout.BENTO_ASYMMETRIC &&
                        containerWidth >= 340.dp &&
                        density.fontScale <= 1.25f -> 3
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
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val label = when {
        isHindi && compactLabel -> shortcut.shortTitleHi
        isHindi -> shortcut.titleHi
        compactLabel -> shortcut.shortTitleEn
        else -> shortcut.titleEn
    }
    val tileShape = shapeForArchitecture(arch, arch.cornerButtonDp)
    val badgeShape = shapeForArchitecture(arch, arch.cornerSmallDp)
    val isListMode = arch.dashboardLayout == ThemeDashboardLayout.LEDGER_REGISTER ||
        arch.dashboardLayout == ThemeDashboardLayout.SWISS_INDEX_COLUMNS
    Surface(
        shape = tileShape,
        color = palette.subtleSurface,
        border = BorderStroke(arch.borderWidthDp.dp, palette.border.copy(alpha = 0.72f)),
        modifier = modifier
            .heightIn(min = if (isListMode) 56.dp else 72.dp)
            .architectureCardDecoration(arch, palette)
            .clip(tileShape)
            .clickable(onClick = onClick)
            .testTag(shortcut.testTag)
    ) {
        if (isListMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassSurface(
                    shape = badgeShape,
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForHomeShortcut(shortcut),
                            contentDescription = label,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                GlassSurface(
                    shape = badgeShape,
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForHomeShortcut(shortcut),
                            contentDescription = label,
                            tint = colors.primaryAccent,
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
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
        title = suiteUiStr(isHindi, "शॉर्टकट बदलें", "Edit shortcuts"),
        subtitle = suiteUiFmt(isHindi, "{0}/{1} पिन किए गए", "{0}/{1} pinned — reorder or toggle", pinned.size, HomeShortcutId.MAX_PINNED_SHORTCUTS),
        confirmLabel = suiteUiStr(isHindi, "सहेजें", "Save"),
        onConfirm = { onSave(pinned.toList()) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        confirmTestTag = "home_shortcut_save_button",
        dismissTestTag = "home_shortcut_cancel_button",
        modifier = Modifier.testTag("home_edit_shortcuts_dialog")
    ) {
        GlassButton(
            text = suiteUiStr(isHindi, "डिफ़ॉल्ट रीसेट करें", "Reset to defaults"),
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
                text = suiteUiStr(isHindi, "पिन किए गए (क्रम बदलें)", "Pinned (tap arrows to reorder)"),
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
                        text = suiteUiStr(isHindi, shortcut.titleHi, shortcut.titleEn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        maxLines = 2,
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
                            contentDescription = suiteUiStr(isHindi, "ऊपर", "Move up"))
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
                            contentDescription = suiteUiStr(isHindi, "नीचे", "Move down"))
                    }
                }
            }
        }

        if (unpinned.isNotEmpty()) {
            HorizontalDivider(color = colors.glassSubtleBorder)
            Text(
                text = suiteUiStr(isHindi, "अन्य उपलब्ध शॉर्टकट", "More available shortcuts"),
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
                        text = suiteUiStr(isHindi, shortcut.titleHi, shortcut.titleEn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (canPinMore) colors.textPrimary else colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

