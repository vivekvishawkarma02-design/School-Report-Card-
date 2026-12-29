package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.AppModule
import com.example.domain.OrgAccessEvaluator
import com.example.domain.StockItem
import com.example.domain.StockTransactionType
import com.example.domain.StockUnifiedItemSummary
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme
import com.example.util.PdfExportHelper
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val colors = AppTheme.colors
    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEdit = uiState.canEditStock
    val canEditFees = uiState.canEditFees
    val isOwner = OrgAccessEvaluator.isOwner(uiState.accessProfile)
    val canEditSettings = OrgAccessEvaluator.canEditModule(uiState.accessProfile, AppModule.SETTINGS)

    val categories = remember(uiState.stockCategories, schoolDocId) {
        uiState.stockCategories.filter { it.schoolId == schoolDocId }
    }
    val suppliers = remember(uiState.stockSuppliers, schoolDocId) {
        uiState.stockSuppliers.filter { it.schoolId == schoolDocId }
    }
    val stockSettings = remember(uiState.stockSettingsList, schoolDocId) {
        uiState.stockSettingsForSchool(schoolDocId)
    }
    val summaries = remember(
        uiState.stockCategories,
        uiState.stockItems,
        uiState.effectivePhase11FeeStructures,
        uiState.stockTransactions,
        uiState.effectivePhase11FeeReceipts,
        schoolDocId,
        session
    ) {
        uiState.unifiedStockSummariesForSchool(schoolDocId, session)
    }
    val schoolTransactions = remember(uiState.stockTransactions, schoolDocId) {
        uiState.stockTransactions.filter { it.schoolId == schoolDocId }
    }
    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id, session) {
        uiState.allStudents.filter {
            it.schoolId == uiState.activeSchool.id && it.session.equals(session, ignoreCase = true)
        }
    }
    val schoolClasses = remember(uiState.schoolClasses, uiState.activeSchool.id) {
        uiState.classesForSchool(uiState.activeSchool.id).map { it.name }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var lowStockOnly by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Dialog states
    var showQuickStartDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<StockItem?>(null) }
    var showItemEditor by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showSuppliersDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showStockInDialog by remember { mutableStateOf(false) }
    var showStockTakeDialog by remember { mutableStateOf(false) }
    var showTransfersDialog by remember { mutableStateOf(false) }
    var returnOrDamageTarget by remember { mutableStateOf<Pair<StockTransactionType, StockUnifiedItemSummary>?>(null) }

    val tabs = listOf(
        suiteUiFmt(isHindi, "वस्तुएँ ({0})", "Items ({0})", summaries.size),
        p10Label(isHindi, "जारी / बिक्री", "Issue / Sell"),
        suiteUiFmt(isHindi, "खाता ({0})", "Ledger ({0})", schoolTransactions.size),
        p10Label(isHindi, "रिपोर्ट", "Reports")
    )

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "स्टॉक व सामग्री", "Stock & Inventory"),
                subtitle = "${p10Label(isHindi, "सत्र", "Session")}: $session",
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                navigationContentDescription = p10Label(isHindi, "वापस", "Back"),
                onNavigationClick = onBack,
                actions = {
                    if (canEdit) {
                        IconButton(
                            onClick = { showStockInDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stock_topbar_stockin_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddShoppingCart,
                                contentDescription = p10Label(isHindi, "खरीद जोड़ें", "Stock In"),
                                tint = colors.primaryAccent
                            )
                        }
                        IconButton(
                            onClick = { showStockTakeDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stock_topbar_stocktake_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FactCheck,
                                contentDescription = p10Label(isHindi, "स्टॉक मिलान", "Stock Take"),
                                tint = colors.textPrimary
                            )
                        }
                    }
                    if (isOwner) {
                        IconButton(
                            onClick = { showTransfersDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stock_topbar_transfers_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = p10Label(isHindi, "शाखा स्थानांतरण", "Transfers"),
                                tint = colors.textPrimary
                            )
                        }
                    }
                }
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = isHindi,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = tabs.mapIndexed { idx, lbl -> lbl to "stock_tab_$idx" },
                onSelectTab = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> StockItemsTabContent(
                        isHindi = isHindi,
                        canEdit = canEdit,
                        categories = categories,
                        summaries = summaries,
                        selectedCategoryId = selectedCategoryId,
                        lowStockOnly = lowStockOnly,
                        searchQuery = searchQuery,
                        onSelectCategory = { selectedCategoryId = it },
                        onToggleLowStockOnly = { lowStockOnly = !lowStockOnly },
                        onSearchChange = { searchQuery = it },
                        onAddItem = {
                            editingItem = null
                            showItemEditor = true
                        },
                        onEditItem = { sum ->
                            editingItem = sum.item
                            showItemEditor = true
                        },
                        onQuickStartCategories = { showQuickStartDialog = true },
                        onOpenCategories = { showCategoriesDialog = true },
                        onOpenSuppliers = { showSuppliersDialog = true },
                        onOpenSettings = { showSettingsDialog = true },
                        onReturnItem = { sum -> returnOrDamageTarget = StockTransactionType.RETURN to sum },
                        onDamageItem = { sum -> returnOrDamageTarget = StockTransactionType.DAMAGE_LOSS to sum }
                    )
                    1 -> StockIssueAndSellTabContent(
                        isHindi = isHindi,
                        canEdit = canEdit,
                        canEditFees = canEditFees,
                        summaries = summaries,
                        students = schoolStudents,
                        teachers = uiState.effectivePhase12Teachers,
                        classNames = schoolClasses,
                        onSubmitIssue = { rType, stu, staffId, clsKey, rName, lines, chargeMode, payMode, noteText, onDone ->
                            viewModel?.recordStockIssueOrSale(
                                recipientType = rType,
                                student = stu,
                                staffId = staffId,
                                classKey = clsKey,
                                recipientName = rName,
                                lines = lines,
                                feeChargeMode = chargeMode,
                                paymentMode = payMode,
                                dateIso = com.example.domain.LeaveSubDateUtils.todayIso(),
                                note = noteText
                            ) { ok, _, _ ->
                                if (ok) onDone()
                            }
                        }
                    )
                    2 -> StockLedgerTabContent(
                        isHindi = isHindi,
                        transactions = schoolTransactions
                    )
                    else -> StockReportsTabContent(
                        isHindi = isHindi,
                        summaries = summaries,
                        transactions = schoolTransactions,
                        onExportSummaryPdf = { lowOnly ->
                            viewModel?.generateUniversalStockReportPdf(lowStockOnly = lowOnly) { file ->
                                if (file != null) {
                                    PdfExportHelper.shareFile(
                                        context,
                                        file,
                                        "application/pdf",
                                        p10Label(isHindi, "स्टॉक रिपोर्ट PDF साझा करें", "Share Stock Report PDF")
                                    )
                                }
                            }
                        },
                        onExportLedgerPdf = {
                            viewModel?.generateUniversalStockLedgerPdf(
                                filterDescription = "All Transactions",
                                transactions = schoolTransactions
                            ) { file ->
                                if (file != null) {
                                    PdfExportHelper.shareFile(
                                        context,
                                        file,
                                        "application/pdf",
                                        p10Label(isHindi, "स्टॉक खाता PDF साझा करें", "Share Stock Ledger PDF")
                                    )
                                }
                            }
                        },
                        onExportCsv = { isLedger ->
                            viewModel?.exportUniversalStockCsv(
                                isLedger = isLedger,
                                transactions = schoolTransactions
                            ) { file ->
                                if (file != null) {
                                    PdfExportHelper.shareFile(
                                        context,
                                        file,
                                        "text/csv",
                                        p10Label(isHindi, "स्टॉक CSV साझा करें", "Share Stock CSV")
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showQuickStartDialog) {
        StockQuickStartCategoriesDialog(
            isHindi = isHindi,
            onDismiss = { showQuickStartDialog = false },
            onApply = { keys ->
                viewModel?.applyStockQuickStartCategories(keys, isHindi) { ok, _ ->
                    if (ok) showQuickStartDialog = false
                }
            }
        )
    }

    if (showItemEditor) {
        StockItemEditorDialog(
            isHindi = isHindi,
            schoolDocId = schoolDocId,
            existing = editingItem,
            categories = categories,
            availableUnits = stockSettings.customUnits,
            defaultThreshold = stockSettings.defaultLowStockThreshold,
            onDismiss = { showItemEditor = false },
            onSave = { item, openingQty ->
                viewModel?.saveStockItem(item, openingQty) { ok, _ ->
                    if (ok) showItemEditor = false
                }
            }
        )
    }

    if (showCategoriesDialog) {
        StockCategoriesManagerDialog(
            isHindi = isHindi,
            schoolDocId = schoolDocId,
            categories = categories,
            onDismiss = { showCategoriesDialog = false },
            onSaveCategory = { cat -> viewModel?.saveStockCategory(cat) },
            onQuickStart = {
                showCategoriesDialog = false
                showQuickStartDialog = true
            }
        )
    }

    if (showSuppliersDialog) {
        StockSuppliersManagerDialog(
            isHindi = isHindi,
            schoolDocId = schoolDocId,
            suppliers = suppliers,
            onDismiss = { showSuppliersDialog = false },
            onSaveSupplier = { sup -> viewModel?.saveStockSupplier(sup) }
        )
    }

    if (showSettingsDialog) {
        StockSettingsDialog(
            isHindi = isHindi,
            settings = stockSettings,
            canEditNegativePolicy = canEditSettings,
            onDismiss = { showSettingsDialog = false },
            onSave = { updated ->
                viewModel?.saveStockSettings(updated) { ok, _ ->
                    if (ok) showSettingsDialog = false
                }
            }
        )
    }

    if (showStockInDialog) {
        StockMultiLineInDialog(
            isHindi = isHindi,
            summaries = summaries,
            suppliers = suppliers,
            onDismiss = { showStockInDialog = false },
            onSubmit = { lines, supId, supName, inv, dt, nt ->
                viewModel?.recordMultiLineStockIn(lines, supId, supName, inv, dt, nt) { ok, _ ->
                    if (ok) showStockInDialog = false
                }
            }
        )
    }

    if (showStockTakeDialog) {
        StockTakeDialog(
            isHindi = isHindi,
            summaries = summaries,
            onDismiss = { showStockTakeDialog = false },
            onSubmit = { rows, reason ->
                viewModel?.submitStockTakeVariances(rows, reason) { ok, _ ->
                    if (ok) showStockTakeDialog = false
                }
            }
        )
    }

    if (showTransfersDialog && isOwner) {
        StockTransfersDialog(
            isHindi = isHindi,
            activeSchoolDocId = schoolDocId,
            schoolNamesByDocId = uiState.schoolNamesByDocId,
            itemsInActiveSchool = uiState.stockItems.filter { it.schoolId == schoolDocId && it.active },
            transfers = uiState.stockTransfers,
            onDismiss = { showTransfersDialog = false },
            onCreateTransfer = { toSchool, itm, vKey, qty, nt ->
                viewModel?.initiateInterSchoolStockTransfer(
                    fromSchoolId = schoolDocId,
                    toSchoolId = toSchool,
                    item = itm,
                    variantKey = vKey,
                    quantity = qty,
                    unitCostPaise = itm.defaultCostPaise,
                    note = nt
                )
            },
            onResolveTransfer = { xfer, accept ->
                viewModel?.resolveInterSchoolStockTransfer(xfer, accept)
            },
            hasMoreTransfers = uiState.hasMoreStockTransfers,
            isLoadingMoreTransfers = uiState.isLoadingMoreStockTransfers,
            transfersPagesLoaded = uiState.stockTransfersPagesLoaded,
            transfersExhausted = uiState.stockTransfersExhausted,
            isOnline = uiState.isOnline,
            onLoadOlderTransfers = { viewModel?.loadMoreStockTransfers() }
        )
    }

    returnOrDamageTarget?.let { (txType, summary) ->
        StockReturnOrDamageDialog(
            isHindi = isHindi,
            txType = txType,
            summary = summary,
            onDismiss = { returnOrDamageTarget = null },
            onConfirm = { vKey, vLabel, qty, reason ->
                viewModel?.recordStockReturnOrDamage(
                    txType = txType,
                    itemId = summary.item.id,
                    itemName = summary.item.name,
                    variantKey = vKey,
                    variantLabel = vLabel,
                    quantity = qty,
                    reason = reason
                ) { ok, _ ->
                    if (ok) returnOrDamageTarget = null
                }
            }
        )
    }
}
