package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.StockMoneyFormat
import com.example.domain.StockTransactionRecord
import com.example.domain.StockTransactionType
import com.example.domain.StockUnifiedItemSummary
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockLedgerTabContent(
    isHindi: Boolean,
    transactions: List<StockTransactionRecord>
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    var typeFilter by remember { mutableStateOf<StockTransactionType?>(null) }
    var search by remember { mutableStateOf("") }

    val filtered = remember(transactions, typeFilter, search) {
        val q = search.trim().lowercase()
        transactions.filter { tx ->
            (typeFilter == null || tx.txType == typeFilter) &&
                (q.isEmpty() ||
                    tx.itemName.lowercase().contains(q) ||
                    tx.recipientName.lowercase().contains(q) ||
                    tx.supplier.lowercase().contains(q) ||
                    tx.reason.lowercase().contains(q))
        }.sortedByDescending { it.createdAtMs }
    }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_ledger_list"),
        contentPadding = PaddingValues(start = spacing.md, top = spacing.sm, end = spacing.md, bottom = scrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        item(key = "ledger_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = p10Label(isHindi, "वस्तु, छात्र या आपूर्तिकर्ता खोजें", "Search item, student, supplier"),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(
                        label = p10Label(isHindi, "सभी", "All"),
                        selected = typeFilter == null,
                        onClick = { typeFilter = null }
                    )
                    listOf(
                        StockTransactionType.STOCK_IN,
                        StockTransactionType.ISSUE,
                        StockTransactionType.SALE,
                        StockTransactionType.RETURN,
                        StockTransactionType.DAMAGE_LOSS,
                        StockTransactionType.STOCK_TAKE_ADJUSTMENT
                    ).forEach { t ->
                        GlassChip(
                            label = p10Label(isHindi, t.hindiLabel, t.englishLabel),
                            selected = typeFilter == t,
                            onClick = { typeFilter = if (typeFilter == t) null else t }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty_ledger") {
                EmptyState(
                    icon = Icons.Default.History,
                    title = p10Label(isHindi, "कोई स्टॉक प्रविष्टि नहीं", "No stock transactions"),
                    message = p10Label(
                        isHindi,
                        "खरीद, जारी, बिक्री, वापसी या स्टॉक मिलान करने पर यहाँ इतिहास दिखेगा।",
                        "Purchases, issues, sales, returns, and stock-takes appear here."
                    )
                )
            }
        } else {
            items(filtered, key = { it.id }) { tx ->
                val isPositive = tx.quantityDelta >= 0
                GlassCard(intensity = GlassIntensity.Subtle) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${tx.itemName}${if (tx.variantLabel.isNotBlank()) " (${tx.variantLabel})" else ""}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${com.example.ui.design.formatIstDateDdMmmYyyy(tx.dateIso)} • ${p10Label(isHindi, tx.txType.hindiLabel, tx.txType.englishLabel)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            StatusChip(
                                text = if (isPositive) "+${tx.quantityDelta}" else "${tx.quantityDelta}",
                                tone = if (isPositive) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING
                            )
                        }
                        val party = tx.recipientName.ifBlank { tx.supplier }
                        if (party.isNotBlank() || tx.reason.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    party.takeIf { it.isNotBlank() },
                                    tx.reason.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        val amtPaise = if (tx.totalPaise > 0L) tx.totalPaise else tx.effectiveTotalCostPaise
                        if (amtPaise > 0L || tx.receiptId.isNotBlank()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (amtPaise > 0L) {
                                    StatusChip(
                                        text = StockMoneyFormat.formatCurrency(amtPaise),
                                        tone = StatusMessageTone.INFO
                                    )
                                }
                                if (tx.receiptId.isNotBlank()) {
                                    StatusChip(
                                        text = p10Label(isHindi, "रसीद लिंक", "Receipt Linked"),
                                        tone = StatusMessageTone.SUCCESS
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockReportsTabContent(
    isHindi: Boolean,
    summaries: List<StockUnifiedItemSummary>,
    transactions: List<StockTransactionRecord>,
    onExportSummaryPdf: (lowStockOnly: Boolean) -> Unit,
    onExportLedgerPdf: () -> Unit,
    onExportCsv: (isLedger: Boolean) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val byCategory = remember(summaries) {
        summaries.groupBy { it.categoryName }.entries.sortedBy { it.key.lowercase() }
    }
    val totalCostVal = remember(summaries) { summaries.sumOf { it.valuationCostPaise } }
    val totalSaleVal = remember(summaries) { summaries.sumOf { it.valuationSalePaise } }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stock_reports_tab"),
        contentPadding = PaddingValues(start = spacing.md, top = spacing.sm, end = spacing.md, bottom = scrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        item(key = "export_actions") {
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = p10Label(isHindi, "PDF और CSV रिपोर्ट", "PDF & CSV Reports"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(
                            text = p10Label(isHindi, "स्टॉक सारांश PDF", "Stock Summary PDF"),
                            leadingIcon = Icons.Default.PictureAsPdf,
                            variant = GlassButtonVariant.Primary,
                            onClick = { onExportSummaryPdf(false) }
                        )
                        GlassButton(
                            text = p10Label(isHindi, "कम स्टॉक PDF", "Low-Stock PDF"),
                            leadingIcon = Icons.Default.PictureAsPdf,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { onExportSummaryPdf(true) }
                        )
                        GlassButton(
                            text = p10Label(isHindi, "स्टॉक खाता PDF", "Ledger PDF"),
                            leadingIcon = Icons.Default.PictureAsPdf,
                            variant = GlassButtonVariant.Secondary,
                            onClick = onExportLedgerPdf
                        )
                        GlassButton(
                            text = p10Label(isHindi, "सारांश CSV", "Summary CSV"),
                            leadingIcon = Icons.Default.Download,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { onExportCsv(false) }
                        )
                        GlassButton(
                            text = p10Label(isHindi, "खाता CSV", "Ledger CSV"),
                            leadingIcon = Icons.Default.Download,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { onExportCsv(true) }
                        )
                    }
                }
            }
        }

        item(key = "valuation_card") {
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = p10Label(isHindi, "श्रेणी अनुसार मूल्यांकन", "Valuation by Category"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "कुल लागत मूल्य: ${StockMoneyFormat.formatCurrency(totalCostVal)} • बिक्री मूल्य: ${StockMoneyFormat.formatCurrency(totalSaleVal)}",
                            "Total Cost Value: ${StockMoneyFormat.formatCurrency(totalCostVal)} • Sale Value: ${StockMoneyFormat.formatCurrency(totalSaleVal)}"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    byCategory.forEach { (catName, catItems) ->
                        val catCost = catItems.sumOf { it.valuationCostPaise }
                        val catQty = catItems.sumOf { it.currentStock }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = p10Label(isHindi, "$catName (${catItems.size} वस्तुएँ, मात्रा $catQty)", "$catName (${catItems.size} items, qty $catQty)"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = StockMoneyFormat.formatCurrency(catCost),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primaryAccent
                            )
                        }
                    }
                }
            }
        }

        item(key = "activity_summary") {
            GlassCard(intensity = GlassIntensity.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = p10Label(isHindi, "लेनदेन सारांश", "Transaction Summary"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "कुल प्रविष्टियाँ: ${transactions.size} • बिक्री: ${transactions.count { it.txType == StockTransactionType.SALE }} • जारी: ${transactions.count { it.txType == StockTransactionType.ISSUE }}",
                            "Total entries: ${transactions.size} • Sales: ${transactions.count { it.txType == StockTransactionType.SALE }} • Issues: ${transactions.count { it.txType == StockTransactionType.ISSUE }}"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
