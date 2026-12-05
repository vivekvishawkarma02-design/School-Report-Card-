package com.example.domain

// ============================================================================
// STOCK (UNIFIED WITH OPTIONAL FEE ITEMS)
// ============================================================================

enum class StockTransactionType(val wireValue: String, val englishLabel: String, val hindiLabel: String) {
    STOCK_IN("STOCK_IN", "Purchase (Stock In)", "खरीद (Stock In)"),
    ADJUSTMENT("ADJUSTMENT", "Manual Adjustment", "मैनुअल सुधार");

    companion object {
        fun fromRaw(raw: String?): StockTransactionType =
            if (raw.equals("ADJUSTMENT", ignoreCase = true)) ADJUSTMENT else STOCK_IN
    }
}

data class StockTransactionRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val itemId: String,
    val itemName: String,
    val txType: StockTransactionType,
    val dateIso: String, // YYYY-MM-DD
    val quantityDelta: Int, // > 0 for STOCK_IN; non-zero (+/-) for ADJUSTMENT
    val unitCostRs: Int = 0,
    val totalCostRs: Int = 0,
    val supplier: String = "",
    val reason: String = "", // mandatory for ADJUSTMENT
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "itemId" to itemId.trim().take(80),
        "itemName" to itemName.trim().take(100),
        "txType" to txType.wireValue,
        "dateIso" to dateIso.trim().take(10),
        "quantityDelta" to quantityDelta.toLong(),
        "unitCostRs" to unitCostRs.coerceAtLeast(0).toLong(),
        "totalCostRs" to totalCostRs.coerceAtLeast(0).toLong(),
        "supplier" to supplier.trim().take(120),
        "reason" to reason.trim().take(300),
        "createdByUid" to createdByUid,
        "createdByName" to createdByName.trim().take(120),
        "createdAtMs" to createdAtMs
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StockTransactionRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val itemId = (data["itemId"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || itemId.isEmpty()) return null
            return StockTransactionRecord(
                id = docId,
                schoolId = schoolId,
                session = (data["session"] as? String)?.trim().orEmpty(),
                itemId = itemId,
                itemName = (data["itemName"] as? String)?.trim().orEmpty(),
                txType = StockTransactionType.fromRaw(data["txType"] as? String),
                dateIso = (data["dateIso"] as? String)?.trim().orEmpty(),
                quantityDelta = (data["quantityDelta"] as? Number)?.toInt() ?: 0,
                unitCostRs = (data["unitCostRs"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                totalCostRs = (data["totalCostRs"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                supplier = (data["supplier"] as? String).orEmpty(),
                reason = (data["reason"] as? String).orEmpty(),
                createdByUid = (data["createdByUid"] as? String).orEmpty(),
                createdByName = (data["createdByName"] as? String).orEmpty(),
                createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

enum class StockLedgerKind(val label: String) {
    PURCHASE_IN("Stock In"),
    RECEIPT_SALE_OUT("Fee Receipt Sale"),
    RECEIPT_CANCEL_RETURN("Receipt Cancelled (Returned)"),
    MANUAL_ADJUSTMENT("Manual Adjustment")
}

data class StockLedgerEvent(
    val id: String,
    val dateIso: String,
    val timestampMs: Long,
    val itemId: String,
    val itemName: String,
    val kind: StockLedgerKind,
    val quantityDelta: Int,
    val detail: String,
    val actorName: String
)

data class StockItemSummary(
    val item: OptionalFeeCatalogueItem,
    val openingStock: Int,
    val purchasedIn: Int,
    val soldOnReceipts: Int,
    val cancelledReturnCount: Int,
    val manualAdjustmentsNet: Int,
    val currentStock: Int,
    val isLowStock: Boolean,
    val totalPurchaseSpendRs: Int,
    val estimatedStockValueRs: Int
)

data class StockBelowZeroWarning(
    val itemId: String,
    val itemName: String,
    val availableStock: Int,
    val requestedQty: Int,
    val projectedStock: Int
)

object StockEngine {

    /**
     * Matches a [FeeReceiptLineItem] to an [OptionalFeeCatalogueItem] by `catalogueItemId`
     * (primary) or by normalized name fallback (for legacy receipts created before catalogueItemId).
     */
    private fun matchCatalogueItemId(
        line: FeeReceiptLineItem,
        catalogue: List<OptionalFeeCatalogueItem>
    ): String? {
        if (line.lineType != FeeLineItemType.OPTIONAL_ITEM) return null
        if (line.catalogueItemId.isNotBlank() && catalogue.any { it.id == line.catalogueItemId }) {
            return line.catalogueItemId
        }
        val cleanTitle = line.title.trim()
        return catalogue.firstOrNull {
            cleanTitle.equals(it.name, ignoreCase = true) ||
                cleanTitle.startsWith("${it.name} (", ignoreCase = true)
        }?.id
    }

    /**
     * Computes live stock balances for every item in the unified `optionalCatalogue`:
     * `currentStock = openingStock + purchasedIn + manualAdjustmentsNet - activeReceiptSoldQty`.
     * Cancelled receipts automatically return their sold quantity (they are excluded from active sales).
     */
    fun computeStockSummary(
        schoolId: String,
        session: String,
        catalogue: List<OptionalFeeCatalogueItem>,
        transactions: List<StockTransactionRecord>,
        feeReceipts: List<FeeReceiptRecord>
    ): List<StockItemSummary> {
        val scopedTx = transactions.filter {
            it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
        }
        val scopedReceipts = feeReceipts.filter {
            it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
        }

        val activeSoldByItem = mutableMapOf<String, Int>()
        val cancelledReturnedByItem = mutableMapOf<String, Int>()
        for (rcp in scopedReceipts) {
            for (line in rcp.lineItems) {
                val itemId = matchCatalogueItemId(line, catalogue) ?: continue
                val qty = line.quantity.coerceAtLeast(1)
                if (rcp.isCancelled) {
                    cancelledReturnedByItem[itemId] = (cancelledReturnedByItem[itemId] ?: 0) + qty
                } else {
                    activeSoldByItem[itemId] = (activeSoldByItem[itemId] ?: 0) + qty
                }
            }
        }

        return catalogue.filter { !it.hidden }.map { item ->
            val itemTx = scopedTx.filter { it.itemId == item.id }
            val purchasedIn = itemTx.filter { it.txType == StockTransactionType.STOCK_IN }.sumOf { it.quantityDelta.coerceAtLeast(0) }
            val purchaseSpend = itemTx.filter { it.txType == StockTransactionType.STOCK_IN }.sumOf { it.totalCostRs.coerceAtLeast(0) }
            val adjNet = itemTx.filter { it.txType == StockTransactionType.ADJUSTMENT }.sumOf { it.quantityDelta }
            val soldActive = activeSoldByItem[item.id] ?: 0
            val cancelledRet = cancelledReturnedByItem[item.id] ?: 0
            val current = item.openingStock + purchasedIn + adjNet - soldActive
            StockItemSummary(
                item = item,
                openingStock = item.openingStock,
                purchasedIn = purchasedIn,
                soldOnReceipts = soldActive,
                cancelledReturnCount = cancelledRet,
                manualAdjustmentsNet = adjNet,
                currentStock = current,
                isLowStock = current <= item.lowStockLevel,
                totalPurchaseSpendRs = purchaseSpend,
                estimatedStockValueRs = (current.coerceAtLeast(0)) * item.price.coerceAtLeast(0)
            )
        }
    }

    fun buildUnifiedLedger(
        schoolId: String,
        session: String,
        catalogue: List<OptionalFeeCatalogueItem>,
        transactions: List<StockTransactionRecord>,
        feeReceipts: List<FeeReceiptRecord>
    ): List<StockLedgerEvent> {
        val events = mutableListOf<StockLedgerEvent>()
        val itemNames = catalogue.associate { it.id to it.name }

        transactions
            .filter { it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true)) }
            .forEach { tx ->
                events += StockLedgerEvent(
                    id = "tx_${tx.id}",
                    dateIso = tx.dateIso,
                    timestampMs = tx.createdAtMs,
                    itemId = tx.itemId,
                    itemName = itemNames[tx.itemId] ?: tx.itemName,
                    kind = if (tx.txType == StockTransactionType.STOCK_IN) StockLedgerKind.PURCHASE_IN else StockLedgerKind.MANUAL_ADJUSTMENT,
                    quantityDelta = tx.quantityDelta,
                    detail = if (tx.txType == StockTransactionType.STOCK_IN) {
                        buildString {
                            if (tx.supplier.isNotBlank()) append("Supplier: ${tx.supplier}")
                            if (tx.totalCostRs > 0) {
                                if (isNotEmpty()) append(" • ")
                                append("Cost: ₹${tx.totalCostRs}")
                            }
                            if (tx.reason.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(tx.reason)
                            }
                        }.ifBlank { "Purchase" }
                    } else {
                        tx.reason
                    },
                    actorName = tx.createdByName
                )
            }

        feeReceipts
            .filter { it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true)) }
            .forEach { rcp ->
                rcp.lineItems.forEachIndexed { idx, line ->
                    val itemId = matchCatalogueItemId(line, catalogue) ?: return@forEachIndexed
                    val qty = line.quantity.coerceAtLeast(1)
                    val iName = itemNames[itemId] ?: line.title
                    events += StockLedgerEvent(
                        id = "sale_${rcp.id}_$idx",
                        dateIso = rcp.receiptDateIso,
                        timestampMs = rcp.issuedAtMs,
                        itemId = itemId,
                        itemName = iName,
                        kind = StockLedgerKind.RECEIPT_SALE_OUT,
                        quantityDelta = -qty,
                        detail = "Receipt ${rcp.receiptNumber} • ${rcp.studentName} (${rcp.className}-${rcp.section})",
                        actorName = rcp.receivedByName
                    )
                    if (rcp.isCancelled) {
                        events += StockLedgerEvent(
                            id = "ret_${rcp.id}_$idx",
                            dateIso = rcp.receiptDateIso,
                            timestampMs = if (rcp.cancelledAtMs > 0L) rcp.cancelledAtMs else rcp.issuedAtMs + 1L,
                            itemId = itemId,
                            itemName = iName,
                            kind = StockLedgerKind.RECEIPT_CANCEL_RETURN,
                            quantityDelta = +qty,
                            detail = "Cancelled ${rcp.receiptNumber} (${rcp.cancelReason})",
                            actorName = rcp.cancelledByName
                        )
                    }
                }
            }

        return events.sortedWith(compareByDescending<StockLedgerEvent> { it.dateIso }.thenByDescending { it.timestampMs })
    }

    /**
     * Checks if selling [requestedQtyByItemId] on a fee receipt would take any item below 0 stock.
     */
    fun checkBelowZeroSaleWarnings(
        requestedQtyByItemId: Map<String, Int>,
        summaries: List<StockItemSummary>
    ): List<StockBelowZeroWarning> {
        val byId = summaries.associateBy { it.item.id }
        return requestedQtyByItemId.mapNotNull { (itemId, reqQty) ->
            if (reqQty <= 0) return@mapNotNull null
            val sum = byId[itemId] ?: return@mapNotNull null
            val projected = sum.currentStock - reqQty
            if (projected < 0) {
                StockBelowZeroWarning(
                    itemId = itemId,
                    itemName = sum.item.name,
                    availableStock = sum.currentStock,
                    requestedQty = reqQty,
                    projectedStock = projected
                )
            } else null
        }
    }

    fun validateStockTransaction(
        txType: StockTransactionType,
        quantityDelta: Int,
        reason: String
    ): String? {
        if (txType == StockTransactionType.STOCK_IN && quantityDelta <= 0) {
            return "Purchase quantity must be greater than 0."
        }
        if (txType == StockTransactionType.ADJUSTMENT) {
            if (quantityDelta == 0) return "Adjustment quantity cannot be 0."
            if (reason.trim().isEmpty()) return "Please enter a reason for manual stock adjustment."
        }
        return null
    }
}
