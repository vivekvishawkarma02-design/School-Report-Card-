package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookMonthSummary
import com.example.domain.CashBookSettingsConfig
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MemberStatus
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CashBookScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    initialTabIndex: Int? = null,
    initialDateIso: String? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val canEdit = OfficeOpsAccessEvaluator.canEditCashBook(uiState.accessProfile, activeSchoolDocId) ||
        uiState.canEditCashBook
    val isAdmin = uiState.isAdmin

    val settings = remember(uiState.cashBookSettingsList, activeSchoolDocId) {
        uiState.cashBookSettingsForSchool(activeSchoolDocId)
    }

    val activeAdmins = remember(uiState.orgMembers) {
        uiState.orgMembers.filter {
            it.memberStatus == MemberStatus.ACTIVE && it.orgRole == OrgRole.OWNER
        }
    }

    var selectedTab by remember { mutableIntStateOf((initialTabIndex ?: 0).coerceIn(0, 3)) }
    LaunchedEffect(initialTabIndex) {
        if (initialTabIndex != null) {
            selectedTab = initialTabIndex.coerceIn(0, 3)
            onInitialJumpConsumed()
        }
    }
    var selectedDateIso by remember { mutableStateOf(initialDateIso ?: LeaveSubDateUtils.todayIso()) }
    LaunchedEffect(initialDateIso) {
        if (!initialDateIso.isNullOrBlank()) {
            selectedDateIso = initialDateIso
            onInitialJumpConsumed()
        }
    }
    var selectedYearMonth by remember { mutableStateOf(selectedDateIso.take(7)) }

    var showEntryDialog by remember { mutableStateOf(false) }
    var entryDialogType by remember { mutableStateOf(CashBookEntryType.EXPENSE) }
    var editingEntry by remember { mutableStateOf<CashBookEntryRecord?>(null) }
    var cancelTargetEntry by remember { mutableStateOf<CashBookEntryRecord?>(null) }
    var cancelReasonInput by remember { mutableStateOf("") }
    var cancelError by remember { mutableStateOf<String?>(null) }
    var previewPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var showAuditLogDialog by remember { mutableStateOf(false) }

    val daySummary = remember(
        activeSchoolDocId,
        selectedDateIso,
        uiState.effectiveCashBookFeeReceipts,
        uiState.cashBookEntries,
        uiState.cashBookDayClosings,
        settings
    ) {
        CashBookEngine.computeDaySummary(
            schoolId = activeSchoolDocId,
            dateIso = selectedDateIso,
            feeReceipts = uiState.effectiveCashBookFeeReceipts,
            entries = uiState.cashBookEntries,
            dayClosings = uiState.cashBookDayClosings,
            settings = settings
        )
    }

    val monthSummary = remember(
        activeSchoolDocId,
        selectedYearMonth,
        uiState.effectiveCashBookFeeReceipts,
        uiState.cashBookEntries
    ) {
        CashBookEngine.computeMonthSummary(
            schoolId = activeSchoolDocId,
            yearMonth = selectedYearMonth,
            feeReceipts = uiState.effectiveCashBookFeeReceipts,
            entries = uiState.cashBookEntries
        )
    }

    val schoolAuditLogs = remember(uiState.cashBookAuditLogs, activeSchoolDocId) {
        uiState.cashBookAuditLogs
            .filter { it.schoolId == activeSchoolDocId }
            .sortedByDescending { it.clientCreatedAtMs }
    }

    fun shareCsvText(fileName: String, csvContent: String) {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                val dir = java.io.File(context.cacheDir, "reports").apply { mkdirs() }
                java.io.File(dir, fileName).apply { writeText(csvContent) }
            }
            com.example.util.WhatsAppIntentLauncher.shareViaOtherApps(
                context = context,
                file = file,
                mimeType = "text/csv",
                chooserTitle = "Share CSV"
            )
        }
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase10_cashbook_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "रोकड़ बही (Cash Book)", "Cash Book"),
                subtitle = activeSchool.name,
                onNavigationClick = onBack,
                backTestTag = "cashbook_back_button",
                titleTestTag = "cashbook_header_title",
                applyStatusBarInsets = false
            )

            // Quick utility bar: Audit Log + Hindi/English switch (wraps safely at 320dp + 1.5x)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassButton(
                    text = p10Label(isHindi, "ऑडिट लॉग", "Audit Log"),
                    onClick = { showAuditLogDialog = true },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.History,
                    modifier = Modifier.testTag("cashbook_audit_log_button")
                )
                BilingualLanguageToggleChip(
                    isHindi = isHindi,
                    onToggle = viewModel::toggleHindiLabels
                )
            }

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = listOf(
                    p10Label(isHindi, "आज (Today)", "Today") to "cashbook_tab_today",
                    p10Label(isHindi, "महीना (Month)", "Month") to "cashbook_tab_month",
                    p10Label(isHindi, "दिन बंद (Closing)", "Day Closing") to "cashbook_tab_closing",
                    p10Label(isHindi, "रिपोर्ट व सेटिंग", "Reports & Setup") to "cashbook_tab_reports"
                ),
                onSelectTab = { selectedTab = it }
            )

            Spacer(modifier = Modifier.height(spacing.xs))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    0 -> CashBookTodayTab(
                        selectedDateIso = selectedDateIso,
                        onShiftDate = { delta -> selectedDateIso = LeaveSubDateUtils.addDays(selectedDateIso, delta) },
                        onResetToday = { selectedDateIso = LeaveSubDateUtils.todayIso() },
                        daySummary = daySummary,
                        deletedUserUids = uiState.deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        onAddExpense = {
                            editingEntry = null
                            entryDialogType = CashBookEntryType.EXPENSE
                            showEntryDialog = true
                        },
                        onAddOtherIncome = {
                            editingEntry = null
                            entryDialogType = CashBookEntryType.OTHER_INCOME
                            showEntryDialog = true
                        },
                        onEditEntry = { entry ->
                            editingEntry = entry
                            entryDialogType = entry.entryType
                            showEntryDialog = true
                        },
                        onCancelEntry = { entry ->
                            cancelTargetEntry = entry
                            cancelReasonInput = ""
                            cancelError = null
                        },
                        onViewPhoto = { photo -> previewPhotoBase64 = photo }
                    )

                    1 -> CashBookMonthTab(
                        selectedYearMonth = selectedYearMonth,
                        onShiftMonth = { delta -> selectedYearMonth = shiftYearMonth(selectedYearMonth, delta) },
                        monthSummary = monthSummary,
                        isHindi = isHindi
                    )

                    2 -> DayClosingTabContent(
                        selectedDateIso = selectedDateIso,
                        onShiftDate = { delta -> selectedDateIso = LeaveSubDateUtils.addDays(selectedDateIso, delta) },
                        daySummary = daySummary,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        onSaveClosing = { opening, counted, note, cb ->
                            viewModel.saveCashBookDayClosing(selectedDateIso, opening, counted, note, cb)
                        }
                    )

                    3 -> CashBookReportsAndSettingsTab(
                        isHindi = isHindi,
                        canEdit = canEdit,
                        isAdmin = isAdmin,
                        settings = settings,
                        daySummary = daySummary,
                        monthSummary = monthSummary,
                        onPrintDayBookPdf = { viewModel.generateCashBookDayBookPdf(daySummary) },
                        onPrintMonthSummaryPdf = { viewModel.generateCashBookMonthSummaryPdf(monthSummary) },
                        onPrintCategoryPdf = { viewModel.generateCashBookCategoryExpensePdf(monthSummary) },
                        onExportDayCsv = {
                            shareCsvText(
                                "DayBook_${daySummary.dateIso}.csv",
                                CashBookEngine.buildDayBookCsv(activeSchool.name, daySummary)
                            )
                        },
                        onExportMonthCsv = {
                            shareCsvText(
                                "CategoryExpenses_${monthSummary.yearMonth}.csv",
                                CashBookEngine.buildMonthCategoryCsv(activeSchool.name, monthSummary)
                            )
                        },
                        onSaveSettings = { expCats, incCats, limit, defOpening ->
                            viewModel.saveCashBookSettings(expCats, incCats, limit, defOpening)
                        }
                    )
                }
            }
        }
    }

    // Dialog: Add or Edit Cash Book Entry
    if (showEntryDialog) {
        CashBookAddEditEntryDialog(
            isHindi = isHindi,
            dateIso = selectedDateIso,
            entryType = entryDialogType,
            editingEntry = editingEntry,
            settings = settings,
            isAdmin = isAdmin,
            activeAdmins = activeAdmins,
            onDismiss = { showEntryDialog = false },
            onSaveNew = { cat, amt, mode, note, photoB64, adminUid, adminName, apprNote, cb ->
                viewModel.addCashBookEntry(
                    dateIso = selectedDateIso,
                    entryType = entryDialogType,
                    category = cat,
                    amount = amt,
                    paymentMode = mode,
                    note = note,
                    billPhotoBase64 = photoB64,
                    approvedByAdminUid = adminUid,
                    approvedByAdminName = adminName,
                    approvalNote = apprNote,
                    onResult = cb
                )
            },
            onSaveEdit = { orig, cat, amt, mode, note, photoB64, editReason, adminUid, adminName, apprNote, cb ->
                viewModel.editCashBookEntry(
                    original = orig,
                    newCategory = cat,
                    newAmount = amt,
                    newPaymentMode = mode,
                    newNote = note,
                    newBillPhotoBase64 = photoB64,
                    editReason = editReason,
                    approvedByAdminUid = adminUid,
                    approvedByAdminName = adminName,
                    approvalNote = apprNote,
                    onResult = cb
                )
            }
        )
    }

    // Dialog: Cancel Entry with mandatory reason
    if (cancelTargetEntry != null) {
        val target = cancelTargetEntry!!
        GlassDialog(
            onDismissRequest = { cancelTargetEntry = null },
            title = p10Label(isHindi, "एंट्री रद्द करें?", "Cancel Cash Book Entry?"),
            subtitle = "${target.category} • ₹${target.amount} (${target.paymentMode.label})",
            icon = Icons.Default.Cancel,
            confirmLabel = p10Label(isHindi, "रद्द करें", "Cancel Entry"),
            onConfirm = {
                viewModel.cancelCashBookEntry(target, cancelReasonInput) { ok, err ->
                    if (ok) cancelTargetEntry = null else cancelError = err
                }
            },
            dismissLabel = p10Label(isHindi, "वापस", "Close"),
            isDestructiveConfirm = true,
            confirmTestTag = "cashbook_confirm_cancel_button"
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "एंट्री हटाई नहीं जाएगी — यह रद्द दिखेगी और ऑडिट लॉग में दर्ज होगी।",
                    "Nothing is silently deleted — this entry will be marked Cancelled and recorded in the audit log."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassTextField(
                value = cancelReasonInput,
                onValueChange = {
                    cancelReasonInput = it
                    cancelError = null
                },
                label = p10Label(isHindi, "रद्द करने का कारण (अनिवार्य)", "Cancellation reason (required)"),
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.testTag("cashbook_cancel_reason_input")
            )
            if (cancelError != null) {
                Text(
                    text = cancelError!!,
                    color = colors.negativeAmount,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Dialog: Bill Photo Preview
    if (!previewPhotoBase64.isNullOrBlank()) {
        val bmp = remember(previewPhotoBase64) { ImageUtils.decodeBase64ToBitmap(previewPhotoBase64) }
        GlassDialog(
            onDismissRequest = { previewPhotoBase64 = null },
            title = p10Label(isHindi, "बिल की फोटो", "Bill Photo"),
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = { previewPhotoBase64 = null },
            dismissLabel = null
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Bill photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(radii.md))
                )
            } else {
                Text(
                    text = "Unable to load photo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }

    // Dialog: Audit Log
    if (showAuditLogDialog) {
        GlassDialog(
            onDismissRequest = { showAuditLogDialog = false },
            title = p10Label(isHindi, "रोकड़ बही ऑडिट लॉग", "Cash Book Audit Log"),
            icon = Icons.Default.History,
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = { showAuditLogDialog = false },
            dismissLabel = null
        ) {
            if (schoolAuditLogs.isEmpty()) {
                EmptyState(
                    title = p10Label(isHindi, "कोई ऑडिट लॉग नहीं", "No Audit Events"),
                    message = p10Label(isHindi, "अभी कोई ऑडिट लॉग नहीं।", "No audit events recorded yet."),
                    icon = Icons.Default.History
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    items(schoolAuditLogs.take(60), key = { it.id }) { log ->
                        CashBookAuditRow(log, uiState.deletedUserUids)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CashBookTodayTab(
    selectedDateIso: String,
    onShiftDate: (Int) -> Unit,
    onResetToday: () -> Unit,
    daySummary: CashBookDaySummary,
    deletedUserUids: Set<String>,
    isHindi: Boolean,
    canEdit: Boolean,
    onAddExpense: () -> Unit,
    onAddOtherIncome: () -> Unit,
    onEditEntry: (CashBookEntryRecord) -> Unit,
    onCancelEntry: (CashBookEntryRecord) -> Unit,
    onViewPhoto: (String) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            contentPadding = PaddingValues(
                start = spacing.md,
                end = spacing.md,
                top = spacing.sm,
                bottom = spacing.xl
            )
        ) {
            // Date Switcher
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onShiftDate(-1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cashbook_prev_day_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous day",
                                tint = colors.primaryAccent
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = LeaveSubDateUtils.formatDisplayDate(selectedDateIso),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selectedDateIso != LeaveSubDateUtils.todayIso()) {
                                Text(
                                    text = p10Label(isHindi, "आज पर जाएँ", "Tap for Today"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable(onClick = onResetToday)
                                        .padding(vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { onShiftDate(1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cashbook_next_day_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next day",
                                tint = colors.primaryAccent
                            )
                        }
                    }
                }
            }

            // Key Number Summary Card (preserves exact CashBookEngine values)
            item {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "दिन का बैलेंस (Closing Balance)", "Closing Balance (Opening + In - Out)"),
                    keyValue = "₹${daySummary.closingBalance}",
                    keyLabel = p10Label(
                        isHindi,
                        "शुरुआती: ₹${daySummary.openingBalance} • नकद शेष: ₹${daySummary.expectedClosingCash}",
                        "Opening: ₹${daySummary.openingBalance} • Expected Cash: ₹${daySummary.expectedClosingCash}"
                    ),
                    leadingIcon = AppIcons.CashBook,
                    isWarning = daySummary.closingBalance < 0,
                    keyValueTestTag = "cashbook_closing_balance_value",
                    details = buildList {
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल आवक (In)", "Money In"),
                                value = "₹${daySummary.totalMoneyIn}",
                                accentColor = colors.positiveAmount,
                                testTag = "cashbook_money_in_value"
                            )
                        )
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल खर्च (Out)", "Money Out"),
                                value = "₹${daySummary.totalMoneyOut}",
                                accentColor = colors.negativeAmount,
                                testTag = "cashbook_money_out_value"
                            )
                        )
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "फीस + अन्य", "Fees + Other"),
                                value = p10Label(
                                    isHindi,
                                    "फीस ₹${daySummary.feeIncomeTotal} + अन्य ₹${daySummary.otherIncomeTotal}",
                                    "Fees ₹${daySummary.feeIncomeTotal} + Other ₹${daySummary.otherIncomeTotal}"
                                )
                            )
                        )
                        if (daySummary.lateFineInFeeIncome > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "विलंब शुल्क (फीस में)", "Late Fine (in Fees)"),
                                    value = "₹${daySummary.lateFineInFeeIncome}"
                                )
                            )
                        }
                        if (daySummary.oneTimeInFeeIncome > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "एकमुश्त शुल्क", "One-Time Fees"),
                                    value = "₹${daySummary.oneTimeInFeeIncome}"
                                )
                            )
                        }
                        if (daySummary.refundableCautionLiability > 0) {
                            add(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "वापसी धरोहर दायित्व", "Caution Liability"),
                                    value = "₹${daySummary.refundableCautionLiability}"
                                )
                            )
                        }
                        add(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "खर्च एंट्री", "Expenses"),
                                value = "${daySummary.activeExpenses.size} ${p10Label(isHindi, "एंट्री", "entries")}"
                            )
                        )
                    }
                )
            }

            // Section 1: Auto Fee Receipts
            item {
                AdaptiveTitleText(
                    text = p10Label(
                        isHindi,
                        "फीस रसीदों से आय (ऑटो) — ${daySummary.feeIncomeReceipts.size}",
                        "Fee Receipts Income (Auto from Phase 9) — ${daySummary.feeIncomeReceipts.size}"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.positiveAmount
                )
            }

            if (daySummary.feeIncomeReceipts.isEmpty()) {
                item {
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        Text(
                            text = p10Label(isHindi, "इस तिथि को कोई फीस रसीद नहीं।", "No active fee receipts on this date."),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            } else {
                items(daySummary.feeIncomeReceipts, key = { "fee_${it.id}" }) { rcp ->
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    Icon(
                                        Icons.Default.ReceiptLong,
                                        contentDescription = null,
                                        tint = colors.positiveAmount,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${rcp.studentName} (${rcp.className}-${rcp.section})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${rcp.receiptNumber} • ${rcp.paymentMode.label} • ${p10Label(isHindi, "फीस से ऑटो", "Auto from Fees")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.sm))
                            Text(
                                text = "+₹${rcp.amountPaid}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.positiveAmount,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Section 2: Manual Other Income
            if (daySummary.activeOtherIncomes.isNotEmpty()) {
                item {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "अन्य आय (Manual) — ${daySummary.activeOtherIncomes.size}", "Other Income — ${daySummary.activeOtherIncomes.size}"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.positiveAmount
                    )
                }
                items(daySummary.activeOtherIncomes, key = { it.id }) { entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        onEdit = { onEditEntry(entry) },
                        onCancel = { onCancelEntry(entry) },
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }

            // Section 3: Daily Expenses
            item {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "दैनिक खर्च (Expenses) — ${daySummary.activeExpenses.size}", "Daily Expenses — ${daySummary.activeExpenses.size}"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.negativeAmount
                )
            }
            if (daySummary.activeExpenses.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई खर्च नहीं", "No Expenses"),
                        message = p10Label(isHindi, "इस तिथि को कोई खर्च दर्ज नहीं है।", "No expenses recorded on this date."),
                        icon = AppIcons.CashBook
                    )
                }
            } else {
                items(daySummary.activeExpenses, key = { it.id }) { entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = canEdit,
                        onEdit = { onEditEntry(entry) },
                        onCancel = { onCancelEntry(entry) },
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }

            // Section 4: Cancelled Entries
            if (daySummary.cancelledEntries.isNotEmpty()) {
                item {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "रद्द की गई एंट्री (${daySummary.cancelledEntries.size})", "Cancelled Entries (${daySummary.cancelledEntries.size})"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary
                    )
                }
                items(daySummary.cancelledEntries, key = { it.id }) { entry ->
                    CashBookEntryCard(
                        entry = entry,
                        deletedUserUids = deletedUserUids,
                        isHindi = isHindi,
                        canEdit = false,
                        onEdit = {},
                        onCancel = {},
                        onViewPhoto = { onViewPhoto(entry.billPhotoBase64) }
                    )
                }
            }
        }

        if (canEdit) {
            StickyGlassActionBar(
                summaryText = p10Label(isHindi, "दिन का बैलेंस", "Closing Balance"),
                summaryValue = "₹${daySummary.closingBalance}",
                applyNavigationBarInsets = false
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (isTight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "खर्च जोड़ें", "Add Expense"),
                                onClick = onAddExpense,
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cashbook_add_expense_button")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "अन्य आय", "Other Income"),
                                onClick = onAddOtherIncome,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.AttachMoney,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cashbook_add_income_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "खर्च जोड़ें", "Add Expense"),
                                onClick = onAddExpense,
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cashbook_add_expense_button")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "अन्य आय", "Other Income"),
                                onClick = onAddOtherIncome,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.AttachMoney,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cashbook_add_income_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CashBookMonthTab(
    selectedYearMonth: String,
    onShiftMonth: (Int) -> Unit,
    monthSummary: CashBookMonthSummary,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.sm, bottom = spacing.xl)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onShiftMonth(-1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                            tint = colors.primaryAccent
                        )
                    }
                    Text(
                        text = selectedYearMonth,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    IconButton(
                        onClick = { onShiftMonth(1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next month",
                            tint = colors.primaryAccent
                        )
                    }
                }
            }
        }

        item {
            KeyNumberSummaryCard(
                title = p10Label(isHindi, "शुद्ध मासिक शेष (Net)", "Net Month Balance"),
                keyValue = "₹${monthSummary.netMonthBalance}",
                keyLabel = "${monthSummary.activeReceiptsCount} ${p10Label(isHindi, "फीस रसीदें", "fee receipts")}",
                leadingIcon = AppIcons.CashBook,
                isWarning = monthSummary.netMonthBalance < 0,
                keyValueTestTag = "cashbook_month_net_balance_value",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "मासिक आय", "Month In"),
                        value = "₹${monthSummary.totalMoneyIn}",
                        accentColor = colors.positiveAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "मासिक खर्च", "Month Out"),
                        value = "₹${monthSummary.totalMoneyOut}",
                        accentColor = colors.negativeAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "फीस + अन्य", "Fees + Other"),
                        value = "Fees ₹${monthSummary.totalFeeIncome} + Other ₹${monthSummary.totalOtherIncome}"
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "खर्च संख्या", "Expenses"),
                        value = "${monthSummary.categoryTotals.sumOf { it.entryCount }} ${p10Label(isHindi, "खर्च", "expenses")}"
                    )
                )
            )
        }

        item {
            AdaptiveTitleText(
                text = p10Label(isHindi, "श्रेणी के अनुसार खर्च (Category Totals)", "Category-Wise Expenses"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (monthSummary.categoryTotals.isEmpty()) {
            item {
                EmptyState(
                    title = p10Label(isHindi, "कोई खर्च नहीं", "No Monthly Expenses"),
                    message = p10Label(isHindi, "इस महीने कोई खर्च नहीं है।", "No expenses recorded in this month."),
                    icon = AppIcons.CashBook
                )
            }
        } else {
            items(monthSummary.categoryTotals, key = { it.category }) { cat ->
                GlassCard(intensity = GlassIntensity.Regular) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cat.category,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = "₹${cat.totalAmount} (${cat.sharePercent}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.negativeAmount,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (cat.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = colors.negativeAmount,
                        trackColor = colors.glassTintSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(radii.pill))
                    )
                    Text(
                        text = "${cat.entryCount} ${p10Label(isHindi, "एंट्री", "entries")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashBookEntryCard(
    entry: CashBookEntryRecord,
    deletedUserUids: Set<String> = emptySet(),
    isHindi: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onViewPhoto: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val accent = if (entry.isExpense) colors.negativeAmount else colors.positiveAmount
    val creatorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = entry.createdByUid,
        storedName = entry.createdByName,
        deletedUserUids = deletedUserUids
    )
    val editorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = entry.updatedByUid,
        storedName = entry.updatedByName,
        deletedUserUids = deletedUserUids
    )
    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("cashbook_entry_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.category,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (entry.isCancelled) colors.textSecondary else colors.textPrimary,
                    textDecoration = if (entry.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${entry.paymentMode.label} • $creatorLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = "${if (entry.isExpense) "-" else "+"}₹${entry.amount}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (entry.isCancelled) colors.textSecondary else accent,
                textDecoration = if (entry.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                softWrap = false
            )
        }

        if (entry.note.isNotBlank()) {
            Text(
                text = entry.note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )
        }

        if (entry.approvedByAdminName.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${p10Label(isHindi, "स्वामी स्वीकृति", "Approved by Owner")}: ${entry.approvedByAdminName}" +
                        if (entry.approvalNote.isNotBlank()) " (${entry.approvalNote})" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryAccent
                )
            }
        }

        if (entry.lastEditReason.isNotBlank() && !entry.isCancelled) {
            Text(
                text = "${p10Label(isHindi, "संपादन कारण", "Edited")}: ${entry.lastEditReason} ($editorLabel)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        if (entry.isCancelled) {
            Text(
                text = "${p10Label(isHindi, "रद्द कारण", "Cancelled")}: ${entry.cancelReason} (${entry.cancelledByName})",
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount
            )
        }

        if (entry.billPhotoBase64.isNotBlank() || (canEdit && !entry.isCancelled)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                if (entry.billPhotoBase64.isNotBlank()) {
                    GlassButton(
                        text = p10Label(isHindi, "बिल फोटो", "Bill Photo"),
                        onClick = onViewPhoto,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Image
                    )
                }
                if (canEdit && !entry.isCancelled) {
                    GlassButton(
                        text = p10Label(isHindi, "बदलें", "Edit"),
                        onClick = onEdit,
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Edit
                    )
                    GlassButton(
                        text = p10Label(isHindi, "रद्द करें", "Cancel"),
                        onClick = onCancel,
                        variant = GlassButtonVariant.Secondary,
                        isDestructive = true,
                        leadingIcon = Icons.Default.Cancel
                    )
                }
            }
        }
    }
}

@Composable
internal fun DayClosingTabContent(
    selectedDateIso: String,
    onShiftDate: (Int) -> Unit,
    daySummary: CashBookDaySummary,
    isHindi: Boolean,
    canEdit: Boolean,
    onSaveClosing: (Int, Int, String, (Boolean, String?) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    var openingText by remember(selectedDateIso, daySummary.openingBalance) {
        mutableStateOf(daySummary.openingBalance.toString())
    }
    var countedText by remember(selectedDateIso, daySummary.savedClosing, daySummary.expectedClosingCash) {
        mutableStateOf((daySummary.savedClosing?.countedCash ?: daySummary.expectedClosingCash).toString())
    }
    var noteText by remember(selectedDateIso, daySummary.savedClosing) {
        mutableStateOf(daySummary.savedClosing?.note.orEmpty())
    }
    var saveErr by remember { mutableStateOf<String?>(null) }

    val openingVal = openingText.toIntOrNull() ?: daySummary.openingBalance
    val expectedClosing = openingVal + daySummary.totalCashIn - daySummary.totalCashOut
    val countedVal = countedText.toIntOrNull() ?: 0
    val difference = CashBookEngine.computeDayClosingDifference(expectedClosing, countedVal)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            GlassCard(intensity = GlassIntensity.Regular) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { onShiftDate(-1) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous day",
                            tint = colors.primaryAccent
                        )
                    }
                    Text(
                        text = "${p10Label(isHindi, "दिन बंद", "Day Closing")} • ${LeaveSubDateUtils.formatDisplayDate(selectedDateIso)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onShiftDate(1) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next day",
                            tint = colors.primaryAccent
                        )
                    }
                }
            }

            KeyNumberSummaryCard(
                title = p10Label(isHindi, "अनुमानित अंतिम नकद", "Expected Closing Cash"),
                keyValue = "₹$expectedClosing",
                leadingIcon = AppIcons.CashBook,
                isWarning = expectedClosing < 0,
                keyValueTestTag = "cashbook_expected_closing_value",
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "+ नकद आय", "+ Cash Money In"),
                        value = "₹${daySummary.totalCashIn}",
                        accentColor = colors.positiveAmount
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "- नकद खर्च", "- Cash Money Out"),
                        value = "₹${daySummary.totalCashOut}",
                        accentColor = colors.negativeAmount
                    )
                )
            )

            GlassCard(intensity = GlassIntensity.Regular) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "नकद हिसाब (Cash Drawer)", "Cash Drawer Calculation"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                GlassTextField(
                    value = openingText,
                    onValueChange = { openingText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = p10Label(isHindi, "शुरुआती नकद बैलेंस (Opening Cash ₹)", "Opening Cash Balance (₹)"),
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("cashbook_opening_balance_input")
                )

                ClosingLineRow(
                    p10Label(isHindi, "+ आज नकद आय (फीस + अन्य)", "+ Cash Money In (Fees + Other)"),
                    "₹${daySummary.totalCashIn}",
                    colors.positiveAmount
                )
                ClosingLineRow(
                    p10Label(isHindi, "- आज नकद खर्च", "- Cash Money Out (Expenses)"),
                    "₹${daySummary.totalCashOut}",
                    colors.negativeAmount
                )
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                ClosingLineRow(
                    p10Label(isHindi, "= अनुमानित अंतिम नकद (Expected Closing)", "= Expected Closing Cash"),
                    "₹$expectedClosing",
                    colors.primaryAccent,
                    bold = true
                )

                if (daySummary.nonCashInTotal > 0 || daySummary.nonCashOutTotal > 0) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "नॉन-कैश (UPI/बैंक/चेक): आवक ₹${daySummary.nonCashInTotal} • खर्च ₹${daySummary.nonCashOutTotal}",
                            "Non-cash (UPI/Bank/Cheque): In ₹${daySummary.nonCashInTotal} • Out ₹${daySummary.nonCashOutTotal}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                GlassTextField(
                    value = countedText,
                    onValueChange = { countedText = it.filter { c -> c.isDigit() || c == '-' } },
                    label = p10Label(isHindi, "गिने हुए नकद रुपये (Actual Cash Counted ₹)", "Actual Cash Counted (₹)"),
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("cashbook_counted_cash_input")
                )

                val diffBg = when {
                    difference == 0 -> colors.positiveAmountContainer
                    difference > 0 -> colors.warningMoneyDueContainer
                    else -> colors.negativeAmountContainer
                }
                val diffFg = when {
                    difference == 0 -> colors.positiveAmount
                    difference > 0 -> colors.warningMoneyDue
                    else -> colors.negativeAmount
                }
                Surface(
                    color = diffBg,
                    shape = RoundedCornerShape(radii.md),
                    border = BorderStroke(1.dp, diffFg.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(isHindi, "अंतर (Counted - Expected)", "Difference (Counted - Expected)"),
                            fontWeight = FontWeight.Bold,
                            color = diffFg,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = when {
                                difference == 0 -> p10Label(isHindi, "₹0 (मिलान सही)", "₹0 (Matched)")
                                difference > 0 -> "+₹$difference (${p10Label(isHindi, "अधिक", "Excess")})"
                                else -> "-₹${-difference} (${p10Label(isHindi, "कम", "Short")})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = diffFg
                        )
                    }
                }

                GlassTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = p10Label(isHindi, "टिप्पणी (यदि कोई अंतर है तो लिखें)", "Closing Note (explain any difference)"),
                    enabled = canEdit,
                    singleLine = false,
                    maxLines = 3
                )

                if (daySummary.savedClosing != null) {
                    Text(
                        text = "${p10Label(isHindi, "अंतिम सेव", "Last closed by")}: ${daySummary.savedClosing.closedByName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                if (saveErr != null) {
                    Text(
                        text = saveErr!!,
                        color = colors.negativeAmount,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.lg))
        }

        if (canEdit) {
            StickyGlassActionBar(
                summaryText = p10Label(isHindi, "अनुमानित अंतिम नकद", "Expected Cash"),
                summaryValue = "₹$expectedClosing",
                applyNavigationBarInsets = false
            ) {
                GlassButton(
                    text = p10Label(isHindi, "दिन बंद सेव करें", "Save Day Closing"),
                    onClick = {
                        onSaveClosing(openingVal, countedVal, noteText) { ok, err ->
                            saveErr = if (ok) null else err
                        }
                    },
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashbook_save_day_closing_button")
                )
            }
        }
    }
}

@Composable
private fun ClosingLineRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(AppTheme.spacing.sm))
        Text(
            text = value,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashBookReportsAndSettingsTab(
    isHindi: Boolean,
    canEdit: Boolean,
    isAdmin: Boolean,
    settings: CashBookSettingsConfig,
    daySummary: CashBookDaySummary,
    monthSummary: CashBookMonthSummary,
    onPrintDayBookPdf: () -> Unit,
    onPrintMonthSummaryPdf: () -> Unit,
    onPrintCategoryPdf: () -> Unit,
    onExportDayCsv: () -> Unit,
    onExportMonthCsv: () -> Unit,
    onSaveSettings: (List<String>, List<String>, Int, Int) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    var expenseCats by remember(settings.expenseCategories) { mutableStateOf(settings.expenseCategories) }
    var newCategoryText by remember { mutableStateOf("") }
    var limitText by remember(settings.expenseApprovalLimitRs) { mutableStateOf(settings.expenseApprovalLimitRs.toString()) }
    var defaultOpeningText by remember(settings.defaultOpeningBalanceRs) { mutableStateOf(settings.defaultOpeningBalanceRs.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        GlassCard(intensity = GlassIntensity.Regular) {
            AdaptiveTitleText(
                text = p10Label(isHindi, "A4 PDF रिपोर्ट (प्रिंट / सेव / शेयर)", "A4 PDF Reports (Print / Save / Share)"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            val formattedDayBookDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(daySummary.dateIso, isHindi)
            GlassButton(
                text = p10Label(isHindi, "दैनिक रोकड़ बही PDF ($formattedDayBookDate)", "Day Book A4 PDF ($formattedDayBookDate)"),
                onClick = onPrintDayBookPdf,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_daybook_button")
            )
            GlassButton(
                text = p10Label(isHindi, "मासिक सारांश PDF (${monthSummary.yearMonth})", "Month Summary A4 PDF (${monthSummary.yearMonth})"),
                onClick = onPrintMonthSummaryPdf,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_month_button")
            )
            GlassButton(
                text = p10Label(isHindi, "श्रेणी-वार खर्च PDF (${monthSummary.yearMonth})", "Category-Wise Expense A4 PDF (${monthSummary.yearMonth})"),
                onClick = onPrintCategoryPdf,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashbook_pdf_category_button")
            )
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                GlassButton(
                    text = p10Label(isHindi, "दिन CSV", "Day CSV"),
                    onClick = onExportDayCsv,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Share,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cashbook_csv_day_button")
                )
                GlassButton(
                    text = p10Label(isHindi, "माह CSV", "Month CSV"),
                    onClick = onExportMonthCsv,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Share,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cashbook_csv_month_button")
                )
            }
        }

        CollapsibleGlassSection(
            title = p10Label(isHindi, "खर्च श्रेणियाँ व स्वीकृति सीमा", "Expense Categories & Approval Limit"),
            subtitle = p10Label(isHindi, "सीमा, शुरुआती बैलेंस व श्रेणियाँ", "Approval limit, default opening & categories"),
            leadingIcon = AppIcons.Settings,
            initiallyExpanded = true
        ) {
            GlassTextField(
                value = limitText,
                onValueChange = { limitText = it.filter(Char::isDigit) },
                label = p10Label(
                    isHindi,
                    "बड़े खर्च की स्वामी स्वीकृति सीमा (₹) — केवल Owner बदल सकते हैं",
                    "Large Expense Owner Approval Limit (₹) — Owner only"
                ),
                enabled = isAdmin,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.testTag("cashbook_approval_limit_input")
            )

            GlassTextField(
                value = defaultOpeningText,
                onValueChange = { defaultOpeningText = it.filter { c -> c.isDigit() || c == '-' } },
                label = p10Label(isHindi, "डिफ़ॉल्ट शुरुआती बैलेंस (₹)", "Default Opening Balance (₹)"),
                enabled = canEdit,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )

            Text(
                text = p10Label(isHindi, "खर्च श्रेणियाँ (हटाने के लिए X दबाएँ)", "Expense Categories"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                expenseCats.forEach { cat ->
                    val removable = canEdit && expenseCats.size > 1
                    GlassChip(
                        label = if (removable) "$cat ×" else cat,
                        selected = true,
                        enabled = removable,
                        onClick = {
                            if (removable) {
                                expenseCats = expenseCats.filterNot { it == cat }
                            }
                        }
                    )
                }
            }

            if (canEdit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = newCategoryText,
                            onValueChange = { newCategoryText = it },
                            label = p10Label(isHindi, "नई श्रेणी जोड़ें", "Add new category"),
                            singleLine = true
                        )
                    }
                    GlassButton(
                        text = p10Label(isHindi, "जोड़ें", "Add"),
                        onClick = {
                            val clean = newCategoryText.trim()
                            if (clean.isNotEmpty() && expenseCats.none { it.equals(clean, ignoreCase = true) }) {
                                expenseCats = expenseCats + clean
                                newCategoryText = ""
                            }
                        },
                        variant = GlassButtonVariant.Secondary
                    )
                }

                GlassButton(
                    text = p10Label(isHindi, "सेटिंग सेव करें", "Save Cash Book Settings"),
                    onClick = {
                        onSaveSettings(
                            expenseCats,
                            settings.otherIncomeCategories,
                            limitText.toIntOrNull() ?: settings.expenseApprovalLimitRs,
                            defaultOpeningText.toIntOrNull() ?: settings.defaultOpeningBalanceRs
                        )
                    },
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashbook_save_settings_button")
                )
            }
        }
        Spacer(modifier = Modifier.height(spacing.xl))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashBookAddEditEntryDialog(
    isHindi: Boolean,
    dateIso: String,
    entryType: CashBookEntryType,
    editingEntry: CashBookEntryRecord?,
    settings: CashBookSettingsConfig,
    isAdmin: Boolean,
    activeAdmins: List<com.example.data.cloud.CloudMember>,
    onDismiss: () -> Unit,
    onSaveNew: (String, Int, PaymentMode, String, String, String, String, String, (Boolean, String?) -> Unit) -> Unit,
    onSaveEdit: (CashBookEntryRecord, String, Int, PaymentMode, String, String, String, String, String, String, (Boolean, String?) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val categories = if (entryType == CashBookEntryType.EXPENSE) settings.expenseCategories else settings.otherIncomeCategories

    var selectedCategory by remember { mutableStateOf(editingEntry?.category ?: categories.firstOrNull().orEmpty()) }
    var amountText by remember { mutableStateOf(editingEntry?.amount?.toString().orEmpty()) }
    var selectedMode by remember { mutableStateOf(editingEntry?.paymentMode ?: PaymentMode.CASH) }
    var noteText by remember { mutableStateOf(editingEntry?.note.orEmpty()) }
    var billPhotoBase64 by remember { mutableStateOf(editingEntry?.billPhotoBase64.orEmpty()) }
    var editReasonText by remember { mutableStateOf("") }
    var selectedAdminUid by remember { mutableStateOf(editingEntry?.approvedByAdminUid.orEmpty()) }
    var selectedAdminName by remember { mutableStateOf(editingEntry?.approvedByAdminName.orEmpty()) }
    var approvalNote by remember { mutableStateOf(editingEntry?.approvalNote.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val amountInt = amountText.toIntOrNull() ?: 0
    val needsApproval = entryType == CashBookEntryType.EXPENSE &&
        !isAdmin &&
        settings.expenseApprovalLimitRs > 0 &&
        amountInt > settings.expenseApprovalLimitRs

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                }
                if (encoded != null) {
                    billPhotoBase64 = encoded
                } else {
                    errorMsg = "Could not load selected photo."
                }
            }
        }
    }

    val formattedDialogDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(dateIso, isHindi)
    val dialogTitle = when {
        editingEntry != null -> p10Label(isHindi, "एंट्री संपादित करें", "Edit Cash Book Entry")
        entryType == CashBookEntryType.EXPENSE -> p10Label(isHindi, "नया खर्च जोड़ें ($formattedDialogDate)", "Add Expense ($formattedDialogDate)")
        else -> p10Label(isHindi, "अन्य आय जोड़ें ($formattedDialogDate)", "Add Other Income ($formattedDialogDate)")
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = dialogTitle,
        icon = AppIcons.CashBook,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            val amt = amountText.toIntOrNull() ?: 0
            if (editingEntry == null) {
                onSaveNew(
                    selectedCategory, amt, selectedMode, noteText, billPhotoBase64,
                    selectedAdminUid, selectedAdminName, approvalNote
                ) { ok, err ->
                    if (ok) onDismiss() else errorMsg = err
                }
            } else {
                onSaveEdit(
                    editingEntry, selectedCategory, amt, selectedMode, noteText, billPhotoBase64,
                    editReasonText, selectedAdminUid, selectedAdminName, approvalNote
                ) { ok, err ->
                    if (ok) onDismiss() else errorMsg = err
                }
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        confirmTestTag = "cashbook_entry_save_button"
    ) {
        Text(
            text = p10Label(isHindi, "श्रेणी चुनें (Category)", "Select Category"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            categories.forEach { cat ->
                GlassChip(
                    label = cat,
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = cat
                        errorMsg = null
                    }
                )
            }
        }

        GlassTextField(
            value = amountText,
            onValueChange = {
                amountText = it.filter(Char::isDigit)
                errorMsg = null
            },
            label = p10Label(isHindi, "राशि (₹)", "Amount (₹)"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.testTag("cashbook_entry_amount_input")
        )

        Text(
            text = p10Label(isHindi, "भुगतान माध्यम (Mode)", "Payment Mode"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            PaymentMode.entries.forEach { mode ->
                GlassChip(
                    label = mode.label,
                    selected = selectedMode == mode,
                    onClick = { selectedMode = mode }
                )
            }
        }

        GlassTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = p10Label(isHindi, "विवरण / नोट (वैकल्पिक)", "Note / Bill details (optional)"),
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.testTag("cashbook_entry_note_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            GlassButton(
                text = if (billPhotoBase64.isBlank()) {
                    p10Label(isHindi, "बिल फोटो जोड़ें (वैकल्पिक)", "Attach Bill Photo (optional)")
                } else {
                    p10Label(isHindi, "बिल फोटो बदलें ✓", "Bill Photo Attached ✓")
                },
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.CameraAlt,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cashbook_pick_bill_photo_button")
            )
            if (billPhotoBase64.isNotBlank()) {
                IconButton(
                    onClick = { billPhotoBase64 = "" },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Remove bill photo")
                }
            }
        }

        if (needsApproval) {
            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Regular,
                tintOverride = colors.warningMoneyDueContainer,
                borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.warningMoneyDue)
                        Text(
                            text = p10Label(
                                isHindi,
                                "₹${settings.expenseApprovalLimitRs} से अधिक खर्च के लिए स्वामी स्वीकृति आवश्यक है।",
                                "Expenses above ₹${settings.expenseApprovalLimitRs} require Owner approval."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.warningMoneyDue
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        activeAdmins.forEach { admin ->
                            val label = admin.name.ifBlank { admin.email }
                            GlassChip(
                                label = label,
                                selected = selectedAdminUid == admin.uid,
                                onClick = {
                                    selectedAdminUid = admin.uid
                                    selectedAdminName = label
                                    errorMsg = null
                                }
                            )
                        }
                    }
                    GlassTextField(
                        value = approvalNote,
                        onValueChange = { approvalNote = it },
                        label = p10Label(isHindi, "स्वीकृति टिप्पणी", "Approval note (e.g. Approved on phone)"),
                        singleLine = true
                    )
                }
            }
        }

        if (editingEntry != null) {
            GlassTextField(
                value = editReasonText,
                onValueChange = {
                    editReasonText = it
                    errorMsg = null
                },
                label = p10Label(isHindi, "बदलाव का कारण (अनिवार्य)", "Reason for editing (required)"),
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.testTag("cashbook_edit_reason_input")
            )
        }

        if (errorMsg != null) {
            Text(
                text = errorMsg!!,
                color = colors.negativeAmount,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CashBookAuditRow(log: CashBookAuditLogRecord, deletedUserUids: Set<String> = emptySet()) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
        authorUid = log.actorUid,
        storedName = log.actorName,
        deletedUserUids = deletedUserUids
    )
    GlassSurface(
        shape = RoundedCornerShape(radii.sm),
        intensity = GlassIntensity.Subtle,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = log.action,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                Text(
                    text = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(log.dateIso),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            if (log.reason.isNotBlank()) {
                Text("Reason: ${log.reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            Text("By: $actorLabel", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        }
    }
}

private fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
    val parts = yearMonth.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val total = (y * 12 + (m - 1)) + deltaMonths
    val ny = total / 12
    val nm = (total % 12) + 1
    return String.format(Locale.US, "%04d-%02d", ny, nm)
}
