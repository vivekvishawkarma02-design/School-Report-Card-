package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.StockCatalogEngine
import com.example.domain.StockCategory
import com.example.domain.StockItem
import com.example.domain.StockMoneyFormat
import com.example.domain.StockSettings
import com.example.domain.StockSupplier
import com.example.domain.StockUnifiedItemSummary
import com.example.domain.StockVariantOption
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockItemsTabContent(
    isHindi: Boolean,
    canEdit: Boolean,
    categories: List<StockCategory>,
    summaries: List<StockUnifiedItemSummary>,
    selectedCategoryId: String?,
    lowStockOnly: Boolean,
    searchQuery: String,
    onSelectCategory: (String?) -> Unit,
    onToggleLowStockOnly: () -> Unit,
    onSearchChange: (String) -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (StockUnifiedItemSummary) -> Unit,
    onQuickStartCategories: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSuppliers: () -> Unit,
    onOpenSettings: () -> Unit,
    onReturnItem: (StockUnifiedItemSummary) -> Unit,
    onDamageItem: (StockUnifiedItemSummary) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val lowCount = remember(summaries) { summaries.count { it.isLowStock } }
    val totalValuation = remember(summaries) { summaries.sumOf { it.valuationCostPaise } }
    val filtered = remember(summaries, selectedCategoryId, lowStockOnly, searchQuery) {
        val q = searchQuery.trim().lowercase()
        summaries.filter { s ->
            (!lowStockOnly || s.isLowStock) &&
                (selectedCategoryId == null || s.item.categoryId == selectedCategoryId) &&
                (q.isEmpty() || s.item.name.lowercase().contains(q) || s.categoryName.lowercase().contains(q))
        }
    }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_items_list"),
        contentPadding = PaddingValues(start = spacing.md, top = spacing.sm, end = spacing.md, bottom = scrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        item(key = "kpi") {
            KeyNumberSummaryCard(
                title = p10Label(isHindi, "स्टॉक मूल्यांकन (लागत)", "Stock Valuation (Cost)"),
                keyValue = StockMoneyFormat.formatCurrency(totalValuation),
                isWarning = lowCount > 0,
                badgeText = if (lowCount > 0) p10Label(isHindi, "$lowCount कम स्टॉक", "$lowCount Low") else null,
                details = listOf(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "कुल वस्तुएँ", "Items"),
                        value = "${summaries.size}"
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "श्रेणियाँ", "Categories"),
                        value = "${categories.count { it.active }}"
                    ),
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "कम स्टॉक", "Low Stock"),
                        value = "$lowCount",
                        accentColor = if (lowCount > 0) colors.negativeAmount else colors.positiveAmount
                    )
                )
            )
        }

        if (lowCount > 0) {
            item(key = "low_stock_alert") {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    icon = Icons.Default.Warning,
                    title = p10Label(isHindi, "कम स्टॉक चेतावनी", "Low Stock Alert"),
                    message = p10Label(
                        isHindi,
                        "$lowCount वस्तुएँ न्यूनतम स्तर पर या उससे नीचे हैं।",
                        "$lowCount item(s) are at or below their reorder level."
                    ),
                    extraContent = {
                        GlassChip(
                            label = if (lowStockOnly) p10Label(isHindi, "सभी दिखाएँ", "Show All")
                            else p10Label(isHindi, "केवल कम स्टॉक", "Low Only"),
                            selected = lowStockOnly,
                            onClick = onToggleLowStockOnly
                        )
                    }
                )
            }
        }

        item(key = "manager_actions") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                if (canEdit) {
                    GlassButton(
                        text = p10Label(isHindi, "वस्तु जोड़ें", "Add Item"),
                        leadingIcon = Icons.Default.Add,
                        variant = GlassButtonVariant.Primary,
                        onClick = onAddItem,
                        modifier = Modifier.testTag("stock_add_item_btn")
                    )
                    GlassButton(
                        text = p10Label(isHindi, "श्रेणियाँ", "Categories"),
                        leadingIcon = Icons.Default.Category,
                        variant = GlassButtonVariant.Secondary,
                        onClick = onOpenCategories,
                        modifier = Modifier.testTag("stock_categories_btn")
                    )
                    GlassButton(
                        text = p10Label(isHindi, "आपूर्तिकर्ता", "Suppliers"),
                        leadingIcon = Icons.Default.LocalShipping,
                        variant = GlassButtonVariant.Secondary,
                        onClick = onOpenSuppliers,
                        modifier = Modifier.testTag("stock_suppliers_btn")
                    )
                    GlassButton(
                        text = p10Label(isHindi, "सेटिंग्स", "Settings"),
                        leadingIcon = Icons.Default.Settings,
                        variant = GlassButtonVariant.Secondary,
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("stock_settings_btn")
                    )
                }
            }
        }

        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    label = p10Label(isHindi, "वस्तु या श्रेणी खोजें", "Search item or category"),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (categories.any { it.active }) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = p10Label(isHindi, "सभी", "All"),
                            selected = selectedCategoryId == null,
                            onClick = { onSelectCategory(null) }
                        )
                        categories.filter { it.active }.forEach { cat ->
                            GlassChip(
                                label = cat.name,
                                selected = selectedCategoryId == cat.id,
                                onClick = { onSelectCategory(if (selectedCategoryId == cat.id) null else cat.id) }
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Default.Inventory2,
                    title = p10Label(isHindi, "कोई स्टॉक वस्तु नहीं मिली", "No stock items yet"),
                    message = p10Label(
                        isHindi,
                        "अपने विद्यालय के अनुसार श्रेणियाँ (किताबें, वर्दी, स्टेशनरी आदि) और वस्तुएँ जोड़ें।",
                        "Define your own categories and items (books, uniforms, stationery, sports, lab, anything)."
                    ),
                    actionLabel = if (canEdit && categories.isEmpty()) p10Label(isHindi, "त्वरित श्रेणियाँ जोड़ें", "Quick Start Categories")
                    else if (canEdit) p10Label(isHindi, "वस्तु जोड़ें", "Add Item") else null,
                    onAction = if (canEdit && categories.isEmpty()) onQuickStartCategories
                    else if (canEdit) onAddItem else null
                )
            }
        } else {
            items(filtered, key = { it.item.id }) { summary ->
                StockUnifiedItemCard(
                    summary = summary,
                    isHindi = isHindi,
                    canEdit = canEdit,
                    onEdit = { onEditItem(summary) },
                    onReturn = { onReturnItem(summary) },
                    onDamage = { onDamageItem(summary) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockUnifiedItemCard(
    summary: StockUnifiedItemSummary,
    isHindi: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onReturn: () -> Unit,
    onDamage: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stock_item_card_${summary.item.id}"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${summary.categoryName} • ${StockMoneyFormat.formatCurrency(summary.item.sellingPricePaise)} / ${summary.item.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                StatusChip(
                    text = "${summary.currentStock} ${summary.item.unit}",
                    tone = if (summary.isLowStock) StatusMessageTone.DANGER else StatusMessageTone.SUCCESS
                )
                if (canEdit && !summary.isLegacyOnly) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = p10Label(isHindi, "संपादित करें", "Edit item"),
                            tint = colors.primaryAccent
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                StatusChip(
                    text = p10Label(
                        isHindi,
                        "आवक +${summary.totalIn} • जावक -${summary.totalOut}",
                        "In +${summary.totalIn} • Out -${summary.totalOut}"
                    ),
                    tone = StatusMessageTone.NEUTRAL
                )
                if (summary.weightedAvgCostPaise > 0L) {
                    StatusChip(
                        text = p10Label(
                            isHindi,
                            "औसत लागत ${StockMoneyFormat.formatCurrency(summary.weightedAvgCostPaise)}",
                            "Avg Cost ${StockMoneyFormat.formatCurrency(summary.weightedAvgCostPaise)}"
                        ),
                        tone = StatusMessageTone.INFO
                    )
                }
                if (summary.isLegacyOnly) {
                    StatusChip(
                        text = p10Label(isHindi, "पुराना कैटलॉग", "Legacy Catalogue"),
                        tone = StatusMessageTone.INFO
                    )
                }
            }

            if (summary.variantBalances.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    summary.variantBalances.forEach { vb ->
                        StatusChip(
                            text = "${vb.variantLabel}: ${vb.currentQty}",
                            tone = if (vb.isLowStock) StatusMessageTone.WARNING else StatusMessageTone.NEUTRAL
                        )
                    }
                }
            }

            if (canEdit) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassButton(
                        text = p10Label(isHindi, "वापसी", "Return"),
                        leadingIcon = Icons.Default.Undo,
                        variant = GlassButtonVariant.Text,
                        onClick = onReturn
                    )
                    GlassButton(
                        text = p10Label(isHindi, "क्षति / हानि", "Damage / Loss"),
                        leadingIcon = Icons.Default.ReportProblem,
                        variant = GlassButtonVariant.Text,
                        onClick = onDamage
                    )
                }
            }
        }
    }
}

@Composable
fun StockQuickStartCategoriesDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit
) {
    val selected = remember {
        mutableStateListOf<String>().apply {
            addAll(StockCatalogEngine.quickStartCategoryTemplates.take(4).map { it.key })
        }
    }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "त्वरित श्रेणियाँ चुनें", "Quick Start Categories"),
        confirmLabel = p10Label(isHindi, "चयनित जोड़ें", "Add Selected"),
        confirmEnabled = selected.isNotEmpty(),
        onConfirm = { onApply(selected.toSet()) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = p10Label(
                    isHindi,
                    "केवल श्रेणी नाम जोड़े जाएंगे — कोई तय कीमत या वस्तु नहीं।",
                    "Only category names are added — no hard-coded items or prices."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary
            )
            StockCatalogEngine.quickStartCategoryTemplates.forEach { opt ->
                val isChecked = opt.key in selected
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (opt.key !in selected) selected.add(opt.key)
                            } else {
                                selected.remove(opt.key)
                            }
                        }
                    )
                    Text(
                        text = p10Label(isHindi, "${opt.nameHi} (${opt.nameEn})", opt.nameEn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockItemEditorDialog(
    isHindi: Boolean,
    schoolDocId: String,
    existing: StockItem?,
    categories: List<StockCategory>,
    availableUnits: List<String>,
    defaultThreshold: Int,
    onDismiss: () -> Unit,
    onSave: (StockItem, Int) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var categoryId by remember { mutableStateOf(existing?.categoryId ?: categories.firstOrNull { it.active }?.id.orEmpty()) }
    var unit by remember { mutableStateOf(existing?.unit ?: availableUnits.firstOrNull() ?: "pcs") }
    var sellPriceText by remember {
        mutableStateOf(if (existing != null && existing.sellingPricePaise > 0L) StockMoneyFormat.formatRupees(existing.sellingPricePaise) else "")
    }
    var costPriceText by remember {
        mutableStateOf(if (existing != null && existing.defaultCostPaise > 0L) StockMoneyFormat.formatRupees(existing.defaultCostPaise) else "")
    }
    var thresholdText by remember { mutableStateOf((existing?.lowStockThreshold ?: defaultThreshold).toString()) }
    var openingStockText by remember { mutableStateOf("0") }
    var trackBySize by remember { mutableStateOf(existing?.trackBySize ?: false) }
    var variantInput by remember { mutableStateOf("") }
    val variants = remember { mutableStateListOf<StockVariantOption>().apply { existing?.variants?.let { addAll(it) } } }
    var feeLinkEnabled by remember { mutableStateOf(existing?.feeLinkEnabled ?: false) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "नई स्टॉक वस्तु", "Add Stock Item")
        else p10Label(isHindi, "वस्तु संपादित करें", "Edit Stock Item"),
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        confirmEnabled = name.trim().isNotEmpty(),
        onConfirm = {
            val sellPaise = StockMoneyFormat.parseRupeesToPaise(sellPriceText)
            val costPaise = StockMoneyFormat.parseRupeesToPaise(costPriceText)
            val thr = thresholdText.toIntOrNull()?.coerceAtLeast(0) ?: defaultThreshold
            val item = (existing ?: StockItem(schoolId = schoolDocId, categoryId = categoryId, name = name.trim())).copy(
                schoolId = schoolDocId,
                categoryId = categoryId,
                name = name.trim(),
                unit = unit.trim().ifBlank { "pcs" },
                sellingPricePaise = sellPaise,
                defaultCostPaise = costPaise,
                lowStockThreshold = thr,
                trackBySize = trackBySize,
                variants = if (trackBySize) variants.toList() else emptyList(),
                feeLinkEnabled = feeLinkEnabled
            )
            onSave(item, openingStockText.toIntOrNull()?.coerceAtLeast(0) ?: 0)
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it },
                label = p10Label(isHindi, "वस्तु का नाम *", "Item name *"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (categories.any { it.active }) {
                Text(
                    text = p10Label(isHindi, "श्रेणी", "Category"),
                    style = MaterialTheme.typography.labelMedium,
                    color = AppTheme.colors.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.filter { it.active }.forEach { cat ->
                        GlassChip(
                            label = cat.name,
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id }
                        )
                    }
                }
            }
            Text(
                text = p10Label(isHindi, "इकाई (Unit)", "Unit"),
                style = MaterialTheme.typography.labelMedium,
                color = AppTheme.colors.textSecondary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                availableUnits.take(8).forEach { u ->
                    GlassChip(label = u, selected = unit.equals(u, ignoreCase = true), onClick = { unit = u })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = sellPriceText,
                    onValueChange = { sellPriceText = it },
                    label = p10Label(isHindi, "बिक्री मूल्य (₹)", "Sell Price (₹)"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassTextField(
                    value = costPriceText,
                    onValueChange = { costPriceText = it },
                    label = p10Label(isHindi, "लागत मूल्य (₹)", "Default Cost (₹)"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it.filter(Char::isDigit) },
                    label = p10Label(isHindi, "कम स्टॉक सीमा", "Low-Stock Alert"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (existing == null) {
                    GlassTextField(
                        value = openingStockText,
                        onValueChange = { openingStockText = it.filter(Char::isDigit) },
                        label = p10Label(isHindi, "प्रारंभिक स्टॉक", "Opening Stock"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = p10Label(isHindi, "साइज़ / प्रकार के अनुसार ट्रैक करें", "Track by Size / Variant"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = trackBySize, onCheckedChange = { trackBySize = it })
            }
            if (trackBySize) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassTextField(
                        value = variantInput,
                        onValueChange = { variantInput = it },
                        label = p10Label(isHindi, "उदा. S, M, L या 28, 30", "e.g. S, M, L or 28, 30"),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = p10Label(isHindi, "जोड़ें", "Add"),
                        variant = GlassButtonVariant.Secondary,
                        enabled = variantInput.trim().isNotEmpty(),
                        onClick = {
                            val lbl = variantInput.trim().take(24)
                            val key = StockVariantOption.normalizeKey(lbl)
                            if (key.isNotEmpty() && variants.none { it.key.equals(key, ignoreCase = true) }) {
                                variants.add(StockVariantOption(key = key, label = lbl))
                            }
                            variantInput = ""
                        }
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    variants.forEach { v ->
                        GlassChip(
                            label = "${v.label} ×",
                            selected = true,
                            onClick = { variants.remove(v) }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = p10Label(isHindi, "शुल्क खाते से जोड़ने योग्य", "Allow billing to Student Fees"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = feeLinkEnabled, onCheckedChange = { feeLinkEnabled = it })
            }
        }
    }
}

@Composable
fun StockCategoriesManagerDialog(
    isHindi: Boolean,
    schoolDocId: String,
    categories: List<StockCategory>,
    onDismiss: () -> Unit,
    onSaveCategory: (StockCategory) -> Unit,
    onQuickStart: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्टॉक श्रेणियाँ", "Stock Categories"),
        confirmLabel = p10Label(isHindi, "बंद करें", "Done"),
        onConfirm = onDismiss,
        dismissLabel = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = p10Label(isHindi, "नई श्रेणी का नाम", "New category name"),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = p10Label(isHindi, "जोड़ें", "Add"),
                    variant = GlassButtonVariant.Primary,
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        onSaveCategory(
                            StockCategory(
                                schoolId = schoolDocId,
                                name = newName.trim(),
                                sortOrder = categories.size,
                                active = true
                            )
                        )
                        newName = ""
                    }
                )
            }
            GlassButton(
                text = p10Label(isHindi, "त्वरित श्रेणियाँ चुनें", "Quick Start Templates"),
                variant = GlassButtonVariant.Secondary,
                onClick = onQuickStart
            )
            HorizontalDivider()
            categories.forEach { cat ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = cat.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = cat.active,
                        onCheckedChange = { onSaveCategory(cat.copy(active = it)) }
                    )
                }
            }
        }
    }
}

@Composable
fun StockSuppliersManagerDialog(
    isHindi: Boolean,
    schoolDocId: String,
    suppliers: List<StockSupplier>,
    onDismiss: () -> Unit,
    onSaveSupplier: (StockSupplier) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "आपूर्तिकर्ता सूची", "Stock Suppliers"),
        confirmLabel = p10Label(isHindi, "बंद करें", "Done"),
        onConfirm = onDismiss,
        dismissLabel = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it },
                label = p10Label(isHindi, "आपूर्तिकर्ता का नाम", "Supplier name"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = phone,
                onValueChange = { phone = it },
                label = p10Label(isHindi, "फ़ोन (वैकल्पिक)", "Phone (optional)"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassButton(
                text = p10Label(isHindi, "आपूर्तिकर्ता जोड़ें", "Add Supplier"),
                variant = GlassButtonVariant.Primary,
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    onSaveSupplier(StockSupplier(schoolId = schoolDocId, name = name.trim(), phone = phone.trim()))
                    name = ""
                    phone = ""
                }
            )
            if (suppliers.isNotEmpty()) {
                HorizontalDivider()
                suppliers.forEach { sup ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sup.name, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textPrimary)
                            if (sup.phone.isNotBlank()) {
                                Text(sup.phone, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
                            }
                        }
                        Switch(
                            checked = sup.active,
                            onCheckedChange = { onSaveSupplier(sup.copy(active = it)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StockSettingsDialog(
    isHindi: Boolean,
    settings: StockSettings,
    canEditNegativePolicy: Boolean,
    onDismiss: () -> Unit,
    onSave: (StockSettings) -> Unit
) {
    var allowNegative by remember { mutableStateOf(settings.allowNegativeStock) }
    var defaultThreshold by remember { mutableStateOf(settings.defaultLowStockThreshold.toString()) }
    var customUnitsText by remember { mutableStateOf(settings.customUnits.joinToString(", ")) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्टॉक सेटिंग्स", "Stock Settings"),
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        onConfirm = {
            val units = customUnitsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            onSave(
                settings.copy(
                    allowNegativeStock = allowNegative,
                    defaultLowStockThreshold = defaultThreshold.toIntOrNull()?.coerceIn(0, 10_000) ?: 5,
                    customUnits = units.ifEmpty { StockSettings.DEFAULT_UNITS }
                )
            )
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(isHindi, "ऋणात्मक स्टॉक की अनुमति दें", "Allow Negative Stock"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.textPrimary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "डिफ़ॉल्ट रूप से बंद है। बदलने के लिए सेटिंग्स अनुमति आवश्यक है।",
                            "Default OFF. Changing requires Settings edit permission."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                }
                Switch(
                    checked = allowNegative,
                    enabled = canEditNegativePolicy,
                    onCheckedChange = { allowNegative = it }
                )
            }
            GlassTextField(
                value = defaultThreshold,
                onValueChange = { defaultThreshold = it.filter(Char::isDigit) },
                label = p10Label(isHindi, "डिफ़ॉल्ट कम-स्टॉक चेतावनी स्तर", "Default low-stock threshold"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = customUnitsText,
                onValueChange = { customUnitsText = it },
                label = p10Label(isHindi, "इकाइयाँ (कॉमा से अलग)", "Units (comma-separated)"),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
