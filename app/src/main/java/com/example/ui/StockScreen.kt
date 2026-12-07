package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.StockEngine
import com.example.domain.StockItemSummary
import com.example.domain.StockTransactionType
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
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

@Composable
fun StockScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEdit = uiState.canEditStock

    val structure = remember(uiState.effectivePhase11FeeStructures, schoolDocId, session) {
        uiState.feeStructureForCampusOps(schoolDocId, session)
    }
    val summaries = remember(structure, uiState.stockTransactions, uiState.effectivePhase11FeeReceipts, schoolDocId, session) {
        StockEngine.computeStockSummary(
            schoolId = schoolDocId,
            session = session,
            catalogue = structure.optionalCatalogue,
            transactions = uiState.stockTransactions,
            feeReceipts = uiState.effectivePhase11FeeReceipts
        )
    }
    val ledger = remember(structure, uiState.stockTransactions, uiState.effectivePhase11FeeReceipts, schoolDocId, session) {
        StockEngine.buildUnifiedLedger(
            schoolId = schoolDocId,
            session = session,
            catalogue = structure.optionalCatalogue,
            transactions = uiState.stockTransactions,
            feeReceipts = uiState.effectivePhase11FeeReceipts
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var lowStockOnly by remember { mutableStateOf(false) }
    var showItemDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<OptionalFeeCatalogueItem?>(null) }
    var stockInItem by remember { mutableStateOf<OptionalFeeCatalogueItem?>(null) }
    var adjustItem by remember { mutableStateOf<OptionalFeeCatalogueItem?>(null) }

    val lowStockCount = summaries.count { it.isLowStock }
    val totalStockValue = summaries.sumOf { it.estimatedStockValueRs }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "स्टॉक रजिस्टर (Stock)", "School Stock"),
                subtitle = p10Label(
                    isHindi,
                    "फीस रसीद के साथ एकीकृत • $session",
                    "Unified with Fee Counter • $session"
                ),
                onNavigationClick = onBack,
                navigationContentDescription = "Back",
                backTestTag = "stock_back_button",
                applyStatusBarInsets = false,
                actions = {
                    BilingualLanguageToggleChip(
                        isHindi = isHindi,
                        onToggle = { viewModel?.toggleHindiLabels() },
                        modifier = Modifier.padding(end = spacing.xs)
                    )
                }
            )

            if (!uiState.canViewStock) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.lg),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Stock,
                        title = p10Label(isHindi, "अनुमति आवश्यक", "Access Restricted"),
                        message = p10Label(
                            isHindi,
                            "आपको स्टॉक मॉड्यूल की अनुमति नहीं है।",
                            "You do not have access to the Stock module."
                        )
                    )
                }
            } else {
                GlassScrollableTabStrip(
                    selectedTabIndex = selectedTab,
                    tabs = listOf(
                        p10Label(isHindi, "स्टॉक सारांश (${summaries.size})", "Summary (${summaries.size})") to "stock_tab_summary",
                        p10Label(isHindi, "लेन-देन इतिहास (${ledger.size})", "History (${ledger.size})") to "stock_tab_history"
                    ),
                    onSelectTab = { selectedTab = it }
                )

                if (selectedTab == 0) {
                    val displayItems = if (lowStockOnly) summaries.filter { it.isLowStock } else summaries
                    Column(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(
                                start = spacing.lg,
                                end = spacing.lg,
                                top = spacing.md,
                                bottom = spacing.lg
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            item {
                                KeyNumberSummaryCard(
                                    title = p10Label(isHindi, "कुल स्टॉक स्थिति", "Inventory Overview"),
                                    subtitle = p10Label(isHindi, "सत्र $session", "Session $session"),
                                    keyLabel = p10Label(isHindi, "कुल अनुमानित स्टॉक मूल्य", "Estimated Stock Value"),
                                    keyValue = "₹$totalStockValue",
                                    keyValueTestTag = "stock_total_value",
                                    leadingIcon = AppIcons.Stock,
                                    isWarning = lowStockCount > 0,
                                    badgeText = if (lowStockCount > 0) {
                                        p10Label(isHindi, "$lowStockCount कम स्टॉक", "$lowStockCount Low")
                                    } else {
                                        p10Label(isHindi, "स्टॉक ठीक", "Healthy")
                                    },
                                    details = listOf(
                                        SummaryDetailMetric(
                                            label = p10Label(isHindi, "कुल वस्तुएँ", "Total Items"),
                                            value = "${summaries.size}",
                                            testTag = "stock_total_items_metric"
                                        ),
                                        SummaryDetailMetric(
                                            label = p10Label(isHindi, "कम स्टॉक", "Low Stock"),
                                            value = "$lowStockCount",
                                            accentColor = if (lowStockCount > 0) colors.negativeAmount else colors.positiveAmount,
                                            testTag = "stock_low_count_metric"
                                        )
                                    )
                                )
                            }

                            if (lowStockCount > 0) {
                                item {
                                    GlassSurface(
                                        shape = RoundedCornerShape(radii.md),
                                        intensity = GlassIntensity.Regular,
                                        tintOverride = colors.warningMoneyDueContainer,
                                        borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.65f))
                                    ) {
                                        BoxWithConstraints(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(spacing.md)
                                        ) {
                                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                            if (tight) {
                                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Warning,
                                                            contentDescription = null,
                                                            tint = colors.warningMoneyDue
                                                        )
                                                        Text(
                                                            text = p10Label(
                                                                isHindi,
                                                                "$lowStockCount आइटम कम स्टॉक चेतावनी स्तर पर हैं।",
                                                                "$lowStockCount item(s) at or below low-stock warning level."
                                                            ),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = colors.textPrimary
                                                        )
                                                    }
                                                    GlassChip(
                                                        label = if (lowStockOnly) p10Label(isHindi, "सभी दिखाएँ", "Show All") else p10Label(isHindi, "सिर्फ कम स्टॉक", "Low Only"),
                                                        selected = lowStockOnly,
                                                        isWarning = true,
                                                        onClick = { lowStockOnly = !lowStockOnly }
                                                    )
                                                }
                                            } else {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Warning,
                                                        contentDescription = null,
                                                        tint = colors.warningMoneyDue
                                                    )
                                                    Text(
                                                        text = p10Label(
                                                            isHindi,
                                                            "$lowStockCount आइटम कम स्टॉक चेतावनी स्तर पर हैं।",
                                                            "$lowStockCount item(s) at or below low-stock warning level."
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.textPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    GlassChip(
                                                        label = if (lowStockOnly) p10Label(isHindi, "सभी दिखाएँ", "Show All") else p10Label(isHindi, "सिर्फ कम स्टॉक", "Low Only"),
                                                        selected = lowStockOnly,
                                                        isWarning = true,
                                                        onClick = { lowStockOnly = !lowStockOnly }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (displayItems.isEmpty()) {
                                item {
                                    EmptyState(
                                        icon = AppIcons.Stock,
                                        title = p10Label(isHindi, "कोई स्टॉक आइटम नहीं", "No Stock Items"),
                                        message = if (lowStockOnly) {
                                            p10Label(isHindi, "कम स्टॉक श्रेणी में कोई वस्तु नहीं है।", "No items currently below the low-stock level.")
                                        } else {
                                            p10Label(isHindi, "नीचे 'नया आइटम' बटन से स्टॉक कैटलॉग जोड़ें।", "Add books, uniforms, or supplies using Add Item below.")
                                        }
                                    )
                                }
                            } else {
                                items(displayItems, key = { it.item.id }) { s ->
                                    StockItemCard(
                                        summary = s,
                                        canEdit = canEdit,
                                        isHindi = isHindi,
                                        onStockIn = { stockInItem = s.item },
                                        onAdjust = { adjustItem = s.item },
                                        onEdit = { editingItem = s.item; showItemDialog = true }
                                    )
                                }
                            }
                        }

                        StickyGlassActionBar(applyNavigationBarInsets = false) {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight && canEdit) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        GlassButton(
                                            text = p10Label(isHindi, "नया आइटम", "Add Item"),
                                            onClick = { editingItem = null; showItemDialog = true },
                                            leadingIcon = Icons.Filled.Add,
                                            variant = GlassButtonVariant.Primary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("stock_add_item_button")
                                        )
                                        GlassButton(
                                            text = p10Label(isHindi, "A4 स्टॉक रिपोर्ट", "A4 Stock PDF"),
                                            onClick = { viewModel?.generateStockSummaryReportPdf() },
                                            leadingIcon = Icons.Filled.PictureAsPdf,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("stock_print_report_button")
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        if (canEdit) {
                                            GlassButton(
                                                text = p10Label(isHindi, "नया आइटम", "Add Item"),
                                                onClick = { editingItem = null; showItemDialog = true },
                                                leadingIcon = Icons.Filled.Add,
                                                variant = GlassButtonVariant.Primary,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("stock_add_item_button")
                                            )
                                        }
                                        GlassButton(
                                            text = p10Label(isHindi, "A4 स्टॉक रिपोर्ट", "A4 Stock PDF"),
                                            onClick = { viewModel?.generateStockSummaryReportPdf() },
                                            leadingIcon = Icons.Filled.PictureAsPdf,
                                            variant = if (canEdit) GlassButtonVariant.Secondary else GlassButtonVariant.Primary,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("stock_print_report_button")
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        if (ledger.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = AppIcons.Stock,
                                    title = p10Label(isHindi, "कोई इतिहास नहीं", "No Stock Movements"),
                                    message = p10Label(
                                        isHindi,
                                        "अभी तक कोई स्टॉक खरीद, बिक्री या सुधार नहीं हुआ है।",
                                        "No stock movements recorded yet."
                                    )
                                )
                            }
                        } else {
                            items(ledger, key = { it.id }) { ev ->
                                val isPos = ev.quantityDelta >= 0
                                val deltaColor = if (isPos) colors.positiveAmount else colors.negativeAmount
                                val deltaBg = if (isPos) colors.positiveAmountContainer else colors.negativeAmountContainer
                                GlassCard(intensity = GlassIntensity.Regular) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            AdaptiveTitleText(
                                                text = "${ev.itemName} • ${ev.kind.label}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                maxLines = 2
                                            )
                                            Text(
                                                text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(ev.dateIso, isHindi)} • ${ev.detail}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        Surface(
                                            color = deltaBg,
                                            shape = RoundedCornerShape(radii.sm)
                                        ) {
                                            Text(
                                                text = if (isPos) "+${ev.quantityDelta}" else "${ev.quantityDelta}",
                                                color = deltaColor,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showItemDialog) {
        StockCatalogueItemDialog(
            existing = editingItem,
            isHindi = isHindi,
            onDismiss = { showItemDialog = false },
            onSave = { name, unit, price, openStock, lowLevel, setError ->
                viewModel?.saveStockCatalogueItem(editingItem, name, unit, price, openStock, lowLevel) { ok, err ->
                    if (ok) showItemDialog = false else setError(err ?: "Unable to save item")
                }
            }
        )
    }

    if (stockInItem != null) {
        StockInPurchaseDialog(
            item = stockInItem!!,
            isHindi = isHindi,
            onDismiss = { stockInItem = null },
            onSave = { dateIso, qty, unitCost, supplier, setError ->
                viewModel?.recordStockInOrAdjustment(
                    item = stockInItem!!,
                    txType = StockTransactionType.STOCK_IN,
                    dateIso = dateIso,
                    quantityDelta = qty,
                    unitCostRs = unitCost,
                    supplier = supplier
                ) { ok, err ->
                    if (ok) stockInItem = null else setError(err ?: "Unable to save purchase")
                }
            }
        )
    }

    if (adjustItem != null) {
        StockManualAdjustmentDialog(
            item = adjustItem!!,
            isHindi = isHindi,
            onDismiss = { adjustItem = null },
            onSave = { delta, reason, setError ->
                viewModel?.recordStockInOrAdjustment(
                    item = adjustItem!!,
                    txType = StockTransactionType.ADJUSTMENT,
                    dateIso = LeaveSubDateUtils.todayIso(),
                    quantityDelta = delta,
                    reason = reason
                ) { ok, err ->
                    if (ok) adjustItem = null else setError(err ?: "Unable to save adjustment")
                }
            }
        )
    }
}

@Composable
private fun StockItemCard(
    summary: StockItemSummary,
    canEdit: Boolean,
    isHindi: Boolean,
    onStockIn: () -> Unit,
    onAdjust: () -> Unit,
    onEdit: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val badgeBg: Color
    val badgeFg: Color
    when {
        summary.currentStock <= 0 -> {
            badgeBg = colors.negativeAmountContainer
            badgeFg = colors.negativeAmount
        }
        summary.isLowStock -> {
            badgeBg = colors.warningMoneyDueContainer
            badgeFg = colors.warningMoneyDue
        }
        else -> {
            badgeBg = colors.positiveAmountContainer
            badgeFg = colors.positiveAmount
        }
    }

    GlassCard(
        intensity = GlassIntensity.Regular,
        borderOverride = if (summary.isLowStock) BorderStroke(1.dp, badgeFg.copy(alpha = 0.5f)) else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppIcons.Stock,
                contentDescription = null,
                tint = colors.primaryAccent,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AdaptiveTitleText(
                    text = summary.item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2
                )
                Text(
                    text = "₹${summary.item.price} / ${summary.item.unit} • Min alert: ${summary.item.lowStockLevel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Surface(color = badgeBg, shape = RoundedCornerShape(radii.sm)) {
                Text(
                    text = "${summary.currentStock} ${summary.item.unit}",
                    color = badgeFg,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 6.dp)
                )
            }
        }

        Text(
            text = "Open: ${summary.openingStock}  •  In: +${summary.purchasedIn}  •  Fee Sales: -${summary.soldOnReceipts}" +
                (if (summary.cancelledReturnCount > 0) " (Ret +${summary.cancelledReturnCount})" else "") +
                (if (summary.manualAdjustmentsNet != 0) "  •  Adj: ${if (summary.manualAdjustmentsNet > 0) "+" else ""}${summary.manualAdjustmentsNet}" else ""),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (canEdit) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "खरीद (+)", "Stock In"),
                            onClick = onStockIn,
                            leadingIcon = Icons.Filled.AddShoppingCart,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "सुधार", "Adjust"),
                                onClick = onAdjust,
                                leadingIcon = Icons.Filled.Tune,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit item",
                                    tint = colors.primaryAccent
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "खरीद (+)", "Stock In"),
                            onClick = onStockIn,
                            leadingIcon = Icons.Filled.AddShoppingCart,
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = p10Label(isHindi, "सुधार", "Adjust"),
                            onClick = onAdjust,
                            leadingIcon = Icons.Filled.Tune,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit item",
                                tint = colors.primaryAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockCatalogueItemDialog(
    existing: OptionalFeeCatalogueItem?,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, Int, Int, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var unit by remember { mutableStateOf(existing?.unit ?: "pcs") }
    var price by remember { mutableStateOf((existing?.price ?: 0).let { if (it > 0) it.toString() else "" }) }
    var opening by remember { mutableStateOf((existing?.openingStock ?: 0).toString()) }
    var lowLevel by remember { mutableStateOf((existing?.lowStockLevel ?: 5).toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "नया स्टॉक आइटम", "New Stock Item")
        else p10Label(isHindi, "आइटम संपादित करें", "Edit Stock Item"),
        icon = AppIcons.Stock,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            onSave(
                name,
                unit,
                price.toIntOrNull() ?: 0,
                opening.toIntOrNull() ?: 0,
                lowLevel.toIntOrNull() ?: 5
            ) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it; errorText = null },
                label = p10Label(isHindi, "आइटम नाम (टाई, बेल्ट, किताब...)", "Item Name (Tie, Belt, Books...)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = p10Label(isHindi, "इकाई (pcs/set)", "Unit (pcs/set)"),
                        singleLine = true
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = price,
                        onValueChange = { price = it.filter { ch -> ch.isDigit() } },
                        label = p10Label(isHindi, "बिक्री मूल्य ₹", "Selling Price ₹"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = opening,
                        onValueChange = { opening = it.filter { ch -> ch.isDigit() } },
                        label = p10Label(isHindi, "ओपनिंग स्टॉक", "Opening Stock"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = lowLevel,
                        onValueChange = { lowLevel = it.filter { ch -> ch.isDigit() } },
                        label = p10Label(isHindi, "कम स्टॉक सीमा", "Low Alert"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            if (errorText != null) {
                Text(errorText!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StockInPurchaseDialog(
    item: OptionalFeeCatalogueItem,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var dateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var qty by remember { mutableStateOf("") }
    var unitCost by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्टॉक खरीद: ${item.name}", "Stock In: ${item.name}"),
        icon = Icons.Filled.AddShoppingCart,
        confirmLabel = p10Label(isHindi, "स्टॉक जोड़ें", "Add Stock"),
        onConfirm = {
            onSave(dateIso, qty.toIntOrNull() ?: 0, unitCost.toIntOrNull() ?: 0, supplier) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = dateIso,
                onValueChange = { dateIso = it },
                label = "Date (YYYY-MM-DD)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = qty,
                        onValueChange = { qty = it.filter { ch -> ch.isDigit() }; errorText = null },
                        label = p10Label(isHindi, "मात्रा (${item.unit})", "Qty (${item.unit})"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = unitCost,
                        onValueChange = { unitCost = it.filter { ch -> ch.isDigit() } },
                        label = p10Label(isHindi, "खरीद दर ₹", "Cost / ${item.unit} ₹"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            GlassTextField(
                value = supplier,
                onValueChange = { supplier = it },
                label = p10Label(isHindi, "सप्लायर / दुकान का नाम", "Supplier Name"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (errorText != null) {
                Text(errorText!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockManualAdjustmentDialog(
    item: OptionalFeeCatalogueItem,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var isIncrease by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "मैनुअल सुधार: ${item.name}", "Manual Adjustment: ${item.name}"),
        icon = Icons.Filled.Tune,
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            val q = qty.toIntOrNull() ?: 0
            val delta = if (isIncrease) q else -q
            onSave(delta, reason) { errorText = it }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassChip(
                    label = p10Label(isHindi, "घटाएँ (-)", "Reduce (-)"),
                    selected = !isIncrease,
                    isWarning = !isIncrease,
                    onClick = { isIncrease = false }
                )
                GlassChip(
                    label = p10Label(isHindi, "बढ़ाएँ (+)", "Increase (+)"),
                    selected = isIncrease,
                    onClick = { isIncrease = true }
                )
            }
            GlassTextField(
                value = qty,
                onValueChange = { qty = it.filter { ch -> ch.isDigit() }; errorText = null },
                label = p10Label(isHindi, "मात्रा", "Quantity"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = reason,
                onValueChange = { reason = it; errorText = null },
                label = p10Label(isHindi, "कारण (अनिवार्य — जैसे क्षतिग्रस्त / गिनती मिलान)", "Reason (Mandatory — e.g. Damaged / Audit)"),
                modifier = Modifier.fillMaxWidth()
            )
            if (errorText != null) {
                Text(errorText!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
