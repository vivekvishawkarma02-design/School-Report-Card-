package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.LibraryAccessEvaluator
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryMoneyFormat
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibrarySettingsRecord
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LogoLoadingCard
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

enum class LibraryTab(val en: String, val hi: String, val tag: String) {
    HUB("Hub", "मुख्य पृष्ठ", "library_tab_hub"),
    CATALOG("Catalog", "पुस्तक सूची", "library_tab_catalog"),
    CIRCULATION("Issue / Return", "जारी / वापसी", "library_tab_circulation"),
    OVERDUE("Overdue", "अतिदेय", "library_tab_overdue"),
    REPORTS("Reports", "रिपोर्ट", "library_tab_reports")
}

private enum class CatalogFilterMode(val en: String, val hi: String) {
    ACTIVE("Active", "सक्रिय"),
    AVAILABLE("Available Now", "उपलब्ध"),
    ISSUED("Has Issued", "जारी"),
    ARCHIVED("Archived", "संग्रहीत")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryModuleScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val hi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val canManage = uiState.canManageLibrary
    val canCollectCashBook = uiState.canCollectLibraryFineToCashBook
    val todayIso = remember { LibraryDateEngine.todayIsoIst() }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var selectedBookDetail by remember { mutableStateOf<LibraryBookRecord?>(null) }
    var editingBook by remember { mutableStateOf<LibraryBookRecord?>(null) }
    var openNewBookEditor by remember { mutableStateOf(false) }
    var showCsvImport by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var returningLoan by remember { mutableStateOf<LibraryLoanRecord?>(null) }
    var settlingFineLoan by remember { mutableStateOf<LibraryLoanRecord?>(null) }
    var borrowerHistoryTarget by remember { mutableStateOf<Pair<String, List<LibraryLoanRecord>>?>(null) }

    BackHandler {
        when {
            selectedBookDetail != null -> selectedBookDetail = null
            selectedTabIndex != 0 -> selectedTabIndex = 0
            else -> onBack()
        }
    }

    LaunchedEffect(schoolDocId) {
        viewModel.loadLibraryModuleIfNeeded()
    }

    if (!uiState.canViewLibrary) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                GlassTopBar(
                    title = if (hi) "पुस्तकालय" else "Library",
                    onNavigationClick = onBack,
                    backTestTag = "library_back_btn"
                )
                Box(
                    modifier = Modifier.fillMaxSize().padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = if (hi) "पुस्तकालय की अनुमति नहीं है" else "No Library Access",
                        message = if (hi) {
                            "कृपया संस्था स्वामी से इस विद्यालय के लिए अनुमति देने को कहें।"
                        } else {
                            "Ask the school Owner to grant Library, Stock, Students, or Fees access for this school."
                        },
                        icon = Icons.Default.WarningAmber,
                        actionLabel = if (hi) "वापस जाएँ" else "Go Back",
                        onAction = onBack
                    )
                }
            }
        }
        return
    }

    val books = remember(uiState.libraryBooksBySchool, schoolDocId) {
        uiState.libraryBooksForSchool(schoolDocId)
    }
    val loans = remember(uiState.libraryLoansBySchool, schoolDocId) {
        uiState.libraryLoansForSchool(schoolDocId)
    }
    val settings = remember(uiState.librarySettingsBySchool, schoolDocId) {
        uiState.librarySettingsForSchool(schoolDocId)
    }
    val summary = remember(books, loans, todayIso) {
        LibraryPolicyEngine.computeHubSummary(books, loans, todayIso)
    }
    val teacherAllowedClasses = remember(uiState.accessProfile, uiState.effectiveOwnTeacherScope, schoolDocId, uiState.activeSchoolAliasSet) {
        LibraryAccessEvaluator.teacherAllowedClasses(
            member = uiState.accessProfile,
            teacherScope = uiState.effectiveOwnTeacherScope,
            schoolDocId = schoolDocId,
            aliasSet = uiState.activeSchoolAliasSet
        )
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            GlassTopBar(
                title = if (hi) "पुस्तकालय" else "Library",
                onNavigationClick = onBack,
                backTestTag = "library_back_btn",
                actions = {
                    if (canManage) {
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("library_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = if (hi) "नियम व सेटिंग्स" else "Library Settings",
                                tint = colors.textPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.loadLibraryModuleIfNeeded(forceRefresh = true) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("library_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = if (hi) "रिफ्रेश" else "Refresh",
                            tint = colors.textPrimary
                        )
                    }
                }
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = hi,
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTabIndex,
                tabs = LibraryTab.entries.map { (if (hi) it.hi else it.en) to it.tag },
                onSelectTab = { selectedTabIndex = it }
            )

            if (uiState.isLoadingLibrary && schoolDocId !in uiState.libraryLoadedSchools) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(spacing.lg),
                    contentAlignment = Alignment.Center
                ) {
                    LogoLoadingCard(
                        message = if (hi) "पुस्तकालय डेटा लोड हो रहा है…" else "Loading library catalog & loans…",
                        isHindi = hi
                    )
                }
            } else {
                when (LibraryTab.entries[selectedTabIndex]) {
                    LibraryTab.HUB -> LibraryHubTab(
                        summary = summary,
                        loans = loans,
                        settings = settings,
                        canManage = canManage,
                        canCollectCashBook = canCollectCashBook,
                        isHindi = hi,
                        onNavigateTab = { selectedTabIndex = it.ordinal },
                        onOpenAddBook = { openNewBookEditor = true },
                        onOpenCsvImport = { showCsvImport = true },
                        onOpenSettings = { showSettings = true },
                        onSettleFine = { settlingFineLoan = it },
                        onOpenBorrowerHistory = { borrowerId, name ->
                            borrowerHistoryTarget = name to loans.filter { it.borrowerId == borrowerId }
                        }
                    )
                    LibraryTab.CATALOG -> LibraryCatalogTab(
                        books = books,
                        canManage = canManage,
                        isHindi = hi,
                        onOpenBookDetail = { selectedBookDetail = it },
                        onOpenAddBook = { openNewBookEditor = true },
                        onOpenCsvImport = { showCsvImport = true }
                    )
                    LibraryTab.CIRCULATION -> LibraryCirculationTab(
                        uiState = uiState,
                        viewModel = viewModel,
                        books = books,
                        loans = loans,
                        settings = settings,
                        canManage = canManage,
                        isHindi = hi,
                        onReturnLoan = { returningLoan = it },
                        onOpenBorrowerHistory = { borrowerId, name ->
                            borrowerHistoryTarget = name to loans.filter { it.borrowerId == borrowerId }
                        }
                    )
                    LibraryTab.OVERDUE -> LibraryOverdueTab(
                        uiState = uiState,
                        books = books,
                        loans = loans,
                        settings = settings,
                        teacherAllowedClasses = teacherAllowedClasses,
                        canManage = canManage,
                        isHindi = hi,
                        onRenewLoan = { viewModel.renewLibraryLoan(it) },
                        onReturnLoan = { returningLoan = it }
                    )
                    LibraryTab.REPORTS -> LibraryReportsTab(
                        uiState = uiState,
                        books = books,
                        loans = loans,
                        settings = settings,
                        isHindi = hi
                    )
                }
            }
        }
    }

    selectedBookDetail?.let { book ->
        val latest = books.firstOrNull { it.id == book.id } ?: book
        val bookLoans = loans.filter { it.bookId == latest.id }
        LibraryBookDetailDialog(
            book = latest,
            bookLoans = bookLoans,
            canManage = canManage,
            isHindi = hi,
            onEdit = {
                selectedBookDetail = null
                editingBook = latest
            },
            onToggleArchive = { archive ->
                viewModel.toggleArchiveLibraryBook(latest, archive) { ok, _ ->
                    if (ok) selectedBookDetail = null
                }
            },
            onDelete = {
                viewModel.deleteUnusedLibraryBook(latest) { ok, _ ->
                    if (ok) selectedBookDetail = null
                }
            },
            onReturnLoan = { loan ->
                selectedBookDetail = null
                returningLoan = loan
            },
            onDismiss = { selectedBookDetail = null }
        )
    }

    if (openNewBookEditor || editingBook != null) {
        LibraryBookEditorDialog(
            existingBook = editingBook,
            allBooks = books,
            allLoans = loans,
            settings = settings,
            schoolDocId = schoolDocId,
            isHindi = hi,
            onSave = { saved, existsInCloud, nextSeq ->
                viewModel.saveLibraryBook(saved, existsInCloud, nextSeq) { ok, _ ->
                    if (ok) {
                        openNewBookEditor = false
                        editingBook = null
                    }
                }
            },
            onDismiss = {
                openNewBookEditor = false
                editingBook = null
            }
        )
    }

    if (showCsvImport) {
        LibraryCsvImportDialog(
            viewModel = viewModel,
            isHindi = hi,
            onDismiss = { showCsvImport = false }
        )
    }

    if (showSettings) {
        LibrarySettingsDialog(
            settings = settings,
            isHindi = hi,
            onSave = { cfg ->
                viewModel.saveLibrarySettings(cfg) { ok, _ ->
                    if (ok) showSettings = false
                }
            },
            onDismiss = { showSettings = false }
        )
    }

    returningLoan?.let { loan ->
        val bookPrice = books.firstOrNull { it.id == loan.bookId }?.pricePaise ?: 0L
        LibraryReturnBookDialog(
            loan = loan,
            bookPricePaise = bookPrice,
            settings = settings,
            canCollectFineToCashBook = canCollectCashBook,
            isHindi = hi,
            onConfirmReturn = { cond, fineAction, pm, note ->
                viewModel.returnLibraryLoan(loan, cond, fineAction, pm, note) { ok, _, _ ->
                    if (ok) returningLoan = null
                }
            },
            onDismiss = { returningLoan = null }
        )
    }

    settlingFineLoan?.let { loan ->
        LibrarySettleFineDialog(
            loan = loan,
            canCollectToCashBook = canCollectCashBook,
            canWaive = canManage,
            isHindi = hi,
            onSettle = { waive, pm, note ->
                viewModel.settlePendingLibraryFine(loan, waive, pm, note) { ok, _, _ ->
                    if (ok) settlingFineLoan = null
                }
            },
            onDismiss = { settlingFineLoan = null }
        )
    }

    borrowerHistoryTarget?.let { (name, list) ->
        LibraryBorrowerHistoryDialog(
            borrowerName = name,
            borrowerSubtitle = if (hi) "कुल निर्गम: ${list.size}" else "Total loans: ${list.size}",
            loans = list,
            isHindi = hi,
            onDismiss = { borrowerHistoryTarget = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryHubTab(
    summary: com.example.domain.LibraryHubSummary,
    loans: List<LibraryLoanRecord>,
    settings: LibrarySettingsRecord,
    canManage: Boolean,
    canCollectCashBook: Boolean,
    isHindi: Boolean,
    onNavigateTab: (LibraryTab) -> Unit,
    onOpenAddBook: () -> Unit,
    onOpenCsvImport: () -> Unit,
    onOpenSettings: () -> Unit,
    onSettleFine: (LibraryLoanRecord) -> Unit,
    onOpenBorrowerHistory: (String, String) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    val pendingFineLoans = remember(loans) { loans.filter { it.hasPendingFine } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("library_hub_list"),
        contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, top = spacing.md, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (!canManage) {
            item {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    icon = Icons.Default.LocalLibrary,
                    title = if (isHindi) "केवल पठन दृश्य" else "Read-Only Library Access",
                    message = if (isHindi) {
                        "आप पुस्तक सूची और अपनी कक्षा के अतिदेय रिकॉर्ड देख सकते हैं।"
                    } else {
                        "You can browse catalog & overdue items. Only Owner, Principal or Librarian can issue/edit books."
                    }
                )
            }
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                LibraryStatCard(
                    label = if (isHindi) "शीर्षक" else "Titles",
                    value = "${summary.activeTitles}",
                    sub = if (summary.totalTitles > summary.activeTitles) {
                        if (isHindi) "कुल ${summary.totalTitles}" else "${summary.totalTitles} total"
                    } else null,
                    modifier = Modifier.widthIn(min = 136.dp).weight(1f, fill = false),
                    testTag = "library_stat_titles"
                )
                LibraryStatCard(
                    label = if (isHindi) "कुल प्रतियाँ" else "Copies",
                    value = "${summary.totalCopies}",
                    sub = if (isHindi) "${summary.availableCopies} उपलब्ध" else "${summary.availableCopies} available",
                    modifier = Modifier.widthIn(min = 136.dp).weight(1f, fill = false),
                    testTag = "library_stat_copies"
                )
                LibraryStatCard(
                    label = if (isHindi) "जारी" else "Issued",
                    value = "${summary.issuedCount}",
                    sub = null,
                    modifier = Modifier.widthIn(min = 136.dp).weight(1f, fill = false),
                    testTag = "library_stat_issued"
                )
                LibraryStatCard(
                    label = if (isHindi) "अतिदेय" else "Overdue",
                    value = "${summary.overdueCount}",
                    sub = if (summary.overdueCount > 0) (if (isHindi) "ध्यान दें" else "Needs follow-up") else null,
                    isAlert = summary.overdueCount > 0,
                    modifier = Modifier.widthIn(min = 136.dp).weight(1f, fill = false),
                    testTag = "library_stat_overdue"
                )
                LibraryStatCard(
                    label = if (isHindi) "बकाया जुर्माना" else "Pending Fines",
                    value = LibraryMoneyFormat.formatPaise(summary.totalPendingFinePaise),
                    sub = if (isHindi) "${summary.pendingFineLoansCount} निर्गम" else "${summary.pendingFineLoansCount} loan(s)",
                    isAlert = summary.totalPendingFinePaise > 0L,
                    modifier = Modifier.widthIn(min = 136.dp).weight(1f, fill = false),
                    testTag = "library_stat_fines"
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        text = if (isHindi) "त्वरित कार्य" else "Quick Actions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        GlassButton(
                            text = if (isHindi) "पुस्तक जारी / वापसी" else "Issue / Return",
                            leadingIcon = Icons.Default.AutoStories,
                            onClick = { onNavigateTab(LibraryTab.CIRCULATION) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_quick_circulation")
                        )
                        GlassButton(
                            text = if (isHindi) "पुस्तक सूची" else "Browse Catalog",
                            leadingIcon = Icons.Default.MenuBook,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { onNavigateTab(LibraryTab.CATALOG) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        if (canManage) {
                            GlassButton(
                                text = if (isHindi) "नई पुस्तक जोड़ें" else "Add Book",
                                leadingIcon = Icons.Default.Add,
                                variant = GlassButtonVariant.Secondary,
                                onClick = onOpenAddBook,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_quick_add_book")
                            )
                            GlassButton(
                                text = if (isHindi) "CSV इम्पोर्ट" else "CSV Import",
                                leadingIcon = Icons.Default.UploadFile,
                                variant = GlassButtonVariant.Secondary,
                                onClick = onOpenCsvImport,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                            GlassButton(
                                text = if (isHindi) "नियम" else "Rules",
                                leadingIcon = Icons.Default.Tune,
                                variant = GlassButtonVariant.Text,
                                onClick = onOpenSettings,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isHindi) {
                            "वर्तमान नियम: छात्र ${settings.studentLoanDays} दिन (अधिकतम ${settings.studentMaxBooks}) • स्टाफ ${settings.staffLoanDays} दिन (अधिकतम ${settings.staffMaxBooks}) • जुर्माना: ${if (settings.finesEnabled) "चालू" else "बंद"}"
                        } else {
                            "Current Rules: Student ${settings.studentLoanDays}d (max ${settings.studentMaxBooks}) • Staff ${settings.staffLoanDays}d (max ${settings.staffMaxBooks}) • Fines: ${if (settings.finesEnabled) "ON" else "OFF (default)"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (pendingFineLoans.isNotEmpty()) {
            item {
                Text(
                    text = if (isHindi) "बकाया पुस्तकालय जुर्माना (${pendingFineLoans.size})" else "Pending Library Fines (${pendingFineLoans.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(pendingFineLoans, key = { "fine_${it.id}" }) { loan ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(spacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = loan.borrowerName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${loan.bookTitle} [${loan.accessionNumber}] • ${if (isHindi) "वापसी" else "Returned"} ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(loan.returnDateIso, isHindi)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            StatusChip(
                                text = LibraryMoneyFormat.formatPaise(loan.fineDuePaise),
                                tone = StatusMessageTone.WARNING
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (canManage || canCollectCashBook) {
                                GlassButton(
                                    text = if (isHindi) "निपटान करें" else "Settle",
                                    leadingIcon = Icons.Default.CurrencyRupee,
                                    onClick = { onSettleFine(loan) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_settle_${loan.id}")
                                )
                            }
                            GlassButton(
                                text = if (isHindi) "इतिहास" else "History",
                                variant = GlassButtonVariant.Text,
                                onClick = { onOpenBorrowerHistory(loan.borrowerId, loan.borrowerName) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryStatCard(
    label: String,
    value: String,
    sub: String?,
    isAlert: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppTheme.colors
    GlassCard(modifier = modifier.then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (isAlert) MaterialTheme.colorScheme.error else colors.textPrimary,
                maxLines = 1
            )
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryCatalogTab(
    books: List<LibraryBookRecord>,
    canManage: Boolean,
    isHindi: Boolean,
    onOpenBookDetail: (LibraryBookRecord) -> Unit,
    onOpenAddBook: () -> Unit,
    onOpenCsvImport: () -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val bottomPadding = rememberScrollBottomPadding()
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(CatalogFilterMode.ACTIVE) }

    val filtered = remember(books, search, filterMode) {
        val q = search.trim().lowercase()
        books.filter { b ->
            val modeMatch = when (filterMode) {
                CatalogFilterMode.ACTIVE -> !b.archived
                CatalogFilterMode.AVAILABLE -> !b.archived && b.availableCopiesCount > 0
                CatalogFilterMode.ISSUED -> !b.archived && b.issuedCopiesCount > 0
                CatalogFilterMode.ARCHIVED -> b.archived
            }
            if (!modeMatch) return@filter false
            if (q.isEmpty()) return@filter true
            b.title.lowercase().contains(q) ||
                b.author.lowercase().contains(q) ||
                b.isbn.lowercase().contains(q) ||
                b.category.lowercase().contains(q) ||
                b.shelfLocation.lowercase().contains(q) ||
                b.copies.any { it.accessionNumber.lowercase().contains(q) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("library_catalog_list"),
        contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, top = spacing.md, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        item {
            GlassTextField(
                value = search,
                onValueChange = { search = it },
                label = if (isHindi) "पुस्तक, लेखक, ISBN या परिग्रहण संख्या खोजें" else "Search title, author, ISBN, shelf or accession",
                leadingIcon = Icons.Default.Search,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("library_catalog_search")
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CatalogFilterMode.entries.forEach { m ->
                    GlassChip(
                        selected = filterMode == m,
                        label = if (isHindi) m.hi else m.en,
                        onClick = { filterMode = m }
                    )
                }
            }
        }
        if (canManage) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassButton(
                        text = if (isHindi) "नई पुस्तक जोड़ें" else "Add Book",
                        leadingIcon = Icons.Default.Add,
                        onClick = onOpenAddBook,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("library_catalog_add_btn")
                    )
                    GlassButton(
                        text = if (isHindi) "CSV इम्पोर्ट" else "Import CSV",
                        leadingIcon = Icons.Default.UploadFile,
                        variant = GlassButtonVariant.Secondary,
                        onClick = onOpenCsvImport,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    title = if (isHindi) "कोई पुस्तक नहीं मिली" else "No Books Found",
                    message = if (canManage) {
                        if (isHindi) "नई पुस्तक जोड़ें या CSV से इम्पोर्ट करें।" else "Add a book or bulk import your catalog via CSV."
                    } else {
                        if (isHindi) "इस फ़िल्टर में कोई पुस्तक नहीं है।" else "No catalog books match this filter."
                    },
                    icon = Icons.Default.MenuBook
                )
            }
        } else {
            items(filtered, key = { it.id }) { book ->
                GlassCard(
                    onClick = { onOpenBookDetail(book) },
                    modifier = Modifier.fillMaxWidth().testTag("library_book_card_${book.id}")
                ) {
                    Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(book.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = listOf(book.author, book.category, book.shelfLocation).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            StatusChip(
                                text = "${book.availableCopiesCount}/${book.totalCopiesCount}",
                                tone = when {
                                    book.archived -> StatusMessageTone.NEUTRAL
                                    book.availableCopiesCount > 0 -> StatusMessageTone.SUCCESS
                                    else -> StatusMessageTone.WARNING
                                }
                            )
                        }
                        Text(
                            text = book.copies.take(4).joinToString(", ") { it.accessionNumber } +
                                if (book.copies.size > 4) " +${book.copies.size - 4} more" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryBookDetailDialog(
    book: LibraryBookRecord,
    bookLoans: List<LibraryLoanRecord>,
    canManage: Boolean,
    isHindi: Boolean,
    onEdit: () -> Unit,
    onToggleArchive: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onReturnLoan: (LibraryLoanRecord) -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.MenuBook,
        title = book.title,
        subtitle = listOf(book.author, book.publisher, book.isbn).filter { it.isNotBlank() }.joinToString(" • "),
        confirmLabel = if (canManage) (if (isHindi) "संपादित करें" else "Edit Book") else (if (isHindi) "बंद करें" else "Close"),
        onConfirm = if (canManage) onEdit else onDismiss,
        dismissLabel = if (isHindi) "वापस" else "Back",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (book.pricePaise > 0L || book.shelfLocation.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        book.shelfLocation.takeIf { it.isNotBlank() }?.let { "Shelf: $it" },
                        book.language.takeIf { it.isNotBlank() }?.let { "Lang: $it" },
                        book.pricePaise.takeIf { it > 0L }?.let { "Price: ${LibraryMoneyFormat.formatPaise(it)}" }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = if (isHindi) "भौतिक प्रतियाँ (${book.copies.size})" else "Physical Copies (${book.copies.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            book.copies.forEach { copy ->
                val activeLoan = bookLoans.firstOrNull { it.isOpen && it.accessionNumber.equals(copy.accessionNumber, ignoreCase = true) }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(copy.accessionNumber, fontWeight = FontWeight.SemiBold)
                            if (activeLoan != null) {
                                Text(
                                    text = if (isHindi) {
                                        "${activeLoan.borrowerName} को जारी (देय ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(activeLoan.dueDateIso, isHindi)})"
                                    } else {
                                        "Issued to ${activeLoan.borrowerName} (Due ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(activeLoan.dueDateIso, isHindi)})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusChip(
                                text = if (isHindi) copy.status.labelHi else copy.status.labelEn,
                                tone = when (copy.status) {
                                    LibraryCopyStatus.AVAILABLE -> StatusMessageTone.SUCCESS
                                    LibraryCopyStatus.ISSUED -> StatusMessageTone.INFO
                                    LibraryCopyStatus.DAMAGED, LibraryCopyStatus.LOST -> StatusMessageTone.DANGER
                                    LibraryCopyStatus.ARCHIVED -> StatusMessageTone.NEUTRAL
                                }
                            )
                            if (canManage && activeLoan != null) {
                                GlassButton(
                                    text = if (isHindi) "वापसी" else "Return",
                                    onClick = { onReturnLoan(activeLoan) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (canManage) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassButton(
                        text = if (book.archived) (if (isHindi) "पुनः सक्रिय करें" else "Unarchive") else (if (isHindi) "संग्रहीत करें" else "Archive Book"),
                        leadingIcon = if (book.archived) Icons.Default.Unarchive else Icons.Default.Archive,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { onToggleArchive(!book.archived) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                    if (!book.hasHistory && book.issuedCopiesCount == 0) {
                        GlassButton(
                            text = if (isHindi) "हटाएँ" else "Delete",
                            leadingIcon = Icons.Default.Delete,
                            isDestructive = true,
                            variant = GlassButtonVariant.Text,
                            onClick = onDelete,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
            }
        }
    }
}
