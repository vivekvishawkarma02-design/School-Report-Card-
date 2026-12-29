package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.StockItem
import com.example.domain.StockTakeDraftRow
import com.example.domain.StockTransferRecord
import com.example.domain.StockTransferStatus
import com.example.domain.StockUnifiedItemSummary
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

@Composable
fun StockTakeDialog(
    isHindi: Boolean,
    summaries: List<StockUnifiedItemSummary>,
    onDismiss: () -> Unit,
    onSubmit: (List<StockTakeDraftRow>, String) -> Unit
) {
    val rowsSpec = remember(summaries) {
        buildList {
            summaries.forEach { s ->
                if (s.item.trackBySize && s.variantBalances.isNotEmpty()) {
                    s.variantBalances.forEach { vb ->
                        add(
                            StockTakeDraftRow(
                                itemId = s.item.id,
                                itemName = s.item.name,
                                variantKey = vb.variantKey,
                                variantLabel = vb.variantLabel,
                                systemQty = vb.currentQty,
                                countedQty = vb.currentQty
                            )
                        )
                    }
                } else {
                    add(
                        StockTakeDraftRow(
                            itemId = s.item.id,
                            itemName = s.item.name,
                            systemQty = s.currentStock,
                            countedQty = s.currentStock
                        )
                    )
                }
            }
        }
    }
    val countedTextByKey = remember(rowsSpec) {
        mutableStateMapOf<String, String>().apply {
            rowsSpec.forEach { r -> put("${r.itemId}|${r.variantKey}", r.systemQty.toString()) }
        }
    }
    var reason by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val draftRows = rowsSpec.map { r ->
        val key = "${r.itemId}|${r.variantKey}"
        val counted = countedTextByKey[key]?.toIntOrNull() ?: r.systemQty
        r.copy(countedQty = counted)
    }
    val filteredRows = remember(draftRows, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) draftRows
        else draftRows.filter {
            it.itemName.lowercase().contains(q) || it.variantLabel.lowercase().contains(q)
        }
    }
    val changedCount = draftRows.count { it.varianceDelta != 0 }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "भौतिक स्टॉक मिलान", "Physical Stock-Take"),
        confirmLabel = suiteUiFmt(isHindi, "अंतर सहेजें ({0})", "Post Variances ({0})", changedCount),
        confirmEnabled = changedCount > 0,
        onConfirm = { onSubmit(draftRows, reason) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "stock_take_confirm_button",
        dismissTestTag = "stock_take_dismiss_button",
        lazyContent = {
            item(key = "stock_take_note") {
                GlassTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = p10Label(isHindi, "मिलान टिप्पणी", "Stock-take note"),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_take_note_input")
                )
            }
            if (rowsSpec.size > 8) {
                item(key = "stock_take_search") {
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = p10Label(isHindi, "वस्तु खोजें", "Search items"),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_take_search_input")
                    )
                }
            }
            if (filteredRows.isEmpty()) {
                item(key = "stock_take_empty") {
                    StatusMessageBox(
                        tone = StatusMessageTone.INFO,
                        message = p10Label(
                            isHindi,
                            "खोज से कोई स्टॉक वस्तु नहीं मिली।",
                            "No stock items match your search."
                        )
                    )
                }
            } else {
                items(filteredRows, key = { "${it.itemId}|${it.variantKey}" }) { row ->
                    val key = "${row.itemId}|${row.variantKey}"
                    val delta = row.varianceDelta
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_take_row_${row.itemId}_${row.variantKey}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${row.itemName}${if (row.variantLabel.isNotBlank()) " (${row.variantLabel})" else ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = AppTheme.colors.textPrimary
                            )
                            Text(
                                text = suiteUiFmt(isHindi, "सिस्टम: {0}", "System: {0}", row.systemQty),
                                style = MaterialTheme.typography.bodySmall,
                                color = AppTheme.colors.textSecondary
                            )
                        }
                        if (delta != 0) {
                            StatusChip(
                                text = if (delta > 0) "+$delta" else "$delta",
                                tone = if (delta > 0) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING
                            )
                        }
                        GlassTextField(
                            value = countedTextByKey[key].orEmpty(),
                            onValueChange = { countedTextByKey[key] = it.filter(Char::isDigit) },
                            label = p10Label(isHindi, "गिनती", "Count"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .widthIn(min = 88.dp, max = 112.dp)
                                .testTag("stock_take_count_${row.itemId}_${row.variantKey}")
                        )
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockTransfersDialog(
    isHindi: Boolean,
    activeSchoolDocId: String,
    schoolNamesByDocId: Map<String, String>,
    itemsInActiveSchool: List<StockItem>,
    transfers: List<StockTransferRecord>,
    onDismiss: () -> Unit,
    onCreateTransfer: (toSchoolId: String, item: StockItem, variantKey: String, qty: Int, note: String) -> Unit,
    onResolveTransfer: (StockTransferRecord, Boolean) -> Unit,
    hasMoreTransfers: Boolean = false,
    isLoadingMoreTransfers: Boolean = false,
    transfersPagesLoaded: Int = 0,
    transfersExhausted: Boolean = false,
    isOnline: Boolean = true,
    onLoadOlderTransfers: () -> Unit = {}
) {
    val otherSchools = remember(schoolNamesByDocId, activeSchoolDocId) {
        schoolNamesByDocId.entries.filter { it.key != activeSchoolDocId }
    }
    var targetSchoolId by remember { mutableStateOf(otherSchools.firstOrNull()?.key.orEmpty()) }
    var pickedItem by remember { mutableStateOf(itemsInActiveSchool.firstOrNull()) }
    var variantKey by remember { mutableStateOf(pickedItem?.variants?.firstOrNull()?.key.orEmpty()) }
    var qtyText by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "शाखा स्टॉक स्थानांतरण", "Inter-School Stock Transfers"),
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = null,
        confirmTestTag = "stock_transfers_close_button",
        lazyContent = {
            item(key = "transfer_form") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (otherSchools.isEmpty()) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = p10Label(
                                isHindi,
                                "अंतर-विद्यालय स्थानांतरण के लिए संगठन में कम से कम 2 विद्यालय आवश्यक हैं।",
                                "At least 2 schools in your organisation are needed for inter-school stock transfers."
                            )
                        )
                    } else if (itemsInActiveSchool.isNotEmpty()) {
                        Text(
                            text = p10Label(isHindi, "नया स्थानांतरण बनाएँ", "Create Transfer (2-Step)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = p10Label(isHindi, "प्राप्तकर्ता विद्यालय", "Destination School"),
                            style = MaterialTheme.typography.labelMedium,
                            color = AppTheme.colors.textSecondary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            otherSchools.forEach { (id, name) ->
                                GlassChip(label = name, selected = targetSchoolId == id, onClick = { targetSchoolId = id })
                            }
                        }
                        Text(
                            text = p10Label(isHindi, "वस्तु चुनें", "Select Item"),
                            style = MaterialTheme.typography.labelMedium,
                            color = AppTheme.colors.textSecondary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsInActiveSchool.take(10).forEach { itm ->
                                GlassChip(
                                    label = itm.name,
                                    selected = pickedItem?.id == itm.id,
                                    onClick = {
                                        pickedItem = itm
                                        variantKey = itm.variants.firstOrNull()?.key.orEmpty()
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it.filter(Char::isDigit) },
                                label = p10Label(isHindi, "मात्रा", "Qty"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.6f)
                            )
                            GlassTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = p10Label(isHindi, "टिप्पणी", "Note"),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        GlassButton(
                            text = p10Label(isHindi, "स्थानांतरण भेजें", "Send Transfer"),
                            variant = GlassButtonVariant.Primary,
                            enabled = targetSchoolId.isNotBlank() && pickedItem != null && (qtyText.toIntOrNull() ?: 0) > 0,
                            onClick = {
                                val itm = pickedItem ?: return@GlassButton
                                onCreateTransfer(targetSchoolId, itm, variantKey, qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1, note)
                                note = ""
                            }
                        )
                    }
                    if (transfers.isNotEmpty()) {
                        HorizontalDivider()
                    }
                }
            }
            items(transfers, key = { it.id }) { xfer ->
                val fromName = schoolNamesByDocId[xfer.fromSchoolId] ?: xfer.fromSchoolId
                val toName = schoolNamesByDocId[xfer.toSchoolId] ?: xfer.toSchoolId
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${xfer.itemName} × ${xfer.quantity}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AppTheme.colors.textPrimary
                        )
                        StatusChip(
                            text = p10Label(isHindi, xfer.status.labelHi, xfer.status.labelEn),
                            tone = when (xfer.status) {
                                StockTransferStatus.PENDING -> StatusMessageTone.WARNING
                                StockTransferStatus.ACCEPTED -> StatusMessageTone.SUCCESS
                                StockTransferStatus.CANCELLED -> StatusMessageTone.NEUTRAL
                            }
                        )
                    }
                    Text(
                        text = "$fromName → $toName",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary
                    )
                    if (xfer.status == StockTransferStatus.PENDING) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(
                                text = p10Label(isHindi, "स्वीकार करें", "Accept"),
                                variant = GlassButtonVariant.Primary,
                                onClick = { onResolveTransfer(xfer, true) }
                            )
                            GlassButton(
                                text = p10Label(isHindi, "रद्द करें", "Cancel"),
                                variant = GlassButtonVariant.Text,
                                onClick = { onResolveTransfer(xfer, false) }
                            )
                        }
                    }
                }
            }
            val transfersFooterDecision = com.example.data.cloud.CollectionQueryLimits.evaluateHistoryFooter(
                liveItemCount = transfers.size,
                displayedItemCount = transfers.size,
                pageSize = com.example.data.cloud.CollectionQueryLimits.STOCK_TRANSFER_PAGE_SIZE,
                hasMoreFromServer = hasMoreTransfers,
                pagesLoaded = transfersPagesLoaded,
                exhausted = transfersExhausted
            )
            historyPaginationFooterItem(
                key = "stock_transfers_footer",
                shownCount = transfers.size,
                decision = transfersFooterDecision,
                isLoadingMore = isLoadingMoreTransfers,
                isOnline = isOnline,
                isHindi = isHindi,
                onLoadOlder = onLoadOlderTransfers,
                testTagPrefix = "stock_transfers"
            )
        }
    )
}
