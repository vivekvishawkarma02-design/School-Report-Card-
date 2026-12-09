package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MemberStatus
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.OrgRole
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
                val dir = File(context.cacheDir, "reports").apply { mkdirs() }
                File(dir, fileName).apply { writeText(csvContent) }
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
