package com.example.domain

import java.util.Locale

// ============================================================================
// STOCK TRANSACTIONS & LEGACY COMPATIBLE LEDGER ENGINE
// ============================================================================

enum class StockTransactionType(
    val wireValue: String,
    val englishLabel: String,
    val hindiLabel: String,
    val requiresPositiveDelta: Boolean = false,
    val requiresNegativeDelta: Boolean = false,
    val requiresReason: Boolean = false,
    val isOwnerOnly: Boolean = false
) {
    STOCK_IN(
        wireValue = "STOCK_IN",
        englishLabel = "Purchase (Stock In)",
        hindiLabel = "खरीद (Stock In)",
        requiresPositiveDelta = true
    ),
    ADJUSTMENT(
        wireValue = "ADJUSTMENT",
        englishLabel = "Manual Adjustment",
        hindiLabel = "मैनुअल सुधार",
        requiresReason = true
    ),
    ISSUE(
        wireValue = "ISSUE",
        englishLabel = "Issue Out",
        hindiLabel = "जारी (Issue)",
        requiresNegativeDelta = true
    ),
    SALE(
        wireValue = "SALE",
        englishLabel = "Sale",
        hindiLabel = "बिक्री (Sale)",
        requiresNegativeDelta = true
    ),
    RETURN(
        wireValue = "RETURN",
        englishLabel = "Return In",
        hindiLabel = "वापसी (Return)",
        requiresPositiveDelta = true
    ),
    DAMAGE_LOSS(
        wireValue = "DAMAGE_LOSS",
        englishLabel = "Damage / Loss",
        hindiLabel = "क्षति / हानि",
        requiresNegativeDelta = true,
        requiresReason = true
    ),
    TRANSFER_OUT(
        wireValue = "TRANSFER_OUT",
        englishLabel = "Transfer Out",
        hindiLabel = "स्थानांतरण (बाहर)",
        requiresNegativeDelta = true,
        isOwnerOnly = true
    ),
    TRANSFER_IN(
        wireValue = "TRANSFER_IN",
        englishLabel = "Transfer In",
        hindiLabel = "स्थानांतरण (अंदर)",
        requiresPositiveDelta = true,
        isOwnerOnly = true
    ),
    OPENING_BALANCE(
        wireValue = "OPENING_BALANCE",
        englishLabel = "Opening Balance",
        hindiLabel = "प्रारंभिक स्टॉक"
    ),
    STOCK_TAKE_ADJUSTMENT(
        wireValue = "STOCK_TAKE_ADJUSTMENT",
        englishLabel = "Stock-Take Variance",
        hindiLabel = "स्टॉक मिलान सुधार",
        requiresReason = true
    );

    companion object {
        fun fromRaw(raw: String?): StockTransactionType {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.wireValue.equals(clean, ignoreCase = true) } ?: STOCK_IN
        }
    }
}

enum class StockRecipientType(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    NONE("", "None", "कोई नहीं"),
    STUDENT("STUDENT", "Student", "छात्र"),
    STAFF("STAFF", "Staff / Teacher", "स्टाफ / शिक्षक"),
    CLASS_SECTION("CLASS_SECTION", "Class / Section", "कक्षा / वर्ग"),
    SCHOOL_TRANSFER("SCHOOL_TRANSFER", "Branch Transfer", "शाखा स्थानांतरण");

    companion object {
        fun fromRaw(raw: String?): StockRecipientType =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class StockFeeChargeMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    NONE("", "Not billed", "शुल्क नहीं"),
    FREE("FREE", "Free / Included", "निःशुल्क / शामिल"),
    ADD_TO_FEE_DUES("ADD_TO_FEE_DUES", "Add to Fee Dues", "शुल्क बकाया में जोड़ें"),
    COLLECT_NOW("COLLECT_NOW", "Collect Now (Receipt)", "अभी भुगतान लें (रसीद)");

    companion object {
        fun fromRaw(raw: String?): StockFeeChargeMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NONE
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
    val quantityDelta: Int,
    val unitCostRs: Int = 0,
    val totalCostRs: Int = 0,
    val supplier: String = "",
    val reason: String = "", // mandatory for ADJUSTMENT / DAMAGE_LOSS / STOCK_TAKE_ADJUSTMENT
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false,
    // Universal Stock optional fields (omitted from Firestore payload when blank/0 to stay 100% legacy-compatible)
    val variantKey: String = "",
    val variantLabel: String = "",
    val recipientType: StockRecipientType = StockRecipientType.NONE,
    val studentId: String = "",
    val staffId: String = "",
    val classKey: String = "",
    val recipientName: String = "",
    val unitCostPaise: Long = 0L,
    val totalCostPaise: Long = 0L,
    val unitPricePaise: Long = 0L,
    val totalPaise: Long = 0L,
    val feeChargeMode: StockFeeChargeMode = StockFeeChargeMode.NONE,
    val receiptId: String = "",
    val feeHeadId: String = "",
    val batchId: String = "",
    val supplierId: String = "",
    val invoiceNo: String = "",
    val note: String = "",
    val clientRequestId: String = "",
    val transferGroupId: String = "",
    val counterpartySchoolId: String = ""
) {
    val effectiveUnitCostPaise: Long
        get() = if (unitCostPaise > 0L) unitCostPaise else unitCostRs.coerceAtLeast(0).toLong() * 100L

    val effectiveTotalCostPaise: Long
        get() = if (totalCostPaise > 0L) totalCostPaise else totalCostRs.coerceAtLeast(0).toLong() * 100L

    fun toFirestoreMap(): Map<String, Any> = buildMap {
        put("schoolId", schoolId)
        put("session", session.trim().take(30))
        put("itemId", itemId.trim().take(80))
        put("itemName", itemName.trim().take(100))
        put("txType", txType.wireValue)
        put("dateIso", dateIso.trim().take(10))
        put("quantityDelta", quantityDelta.toLong())
        put("unitCostRs", unitCostRs.coerceAtLeast(0).toLong())
        put("totalCostRs", totalCostRs.coerceAtLeast(0).toLong())
        put("supplier", supplier.trim().take(120))
        put("reason", reason.trim().take(300))
        put("createdByUid", createdByUid)
        put("createdByName", createdByName.trim().take(120))
        put("createdAtMs", createdAtMs)
        if (variantKey.isNotBlank()) put("variantKey", variantKey.trim().take(48))
        if (variantLabel.isNotBlank()) put("variantLabel", variantLabel.trim().take(48))
        if (recipientType != StockRecipientType.NONE) put("recipientType", recipientType.wireValue)
        if (studentId.isNotBlank()) put("studentId", studentId.trim().take(128))
        if (staffId.isNotBlank()) put("staffId", staffId.trim().take(128))
        if (classKey.isNotBlank()) put("classKey", classKey.trim().take(40))
        if (recipientName.isNotBlank()) put("recipientName", recipientName.trim().take(120))
        if (unitCostPaise > 0L) put("unitCostPaise", unitCostPaise.coerceAtLeast(0L))
        if (totalCostPaise > 0L) put("totalCostPaise", totalCostPaise.coerceAtLeast(0L))
        if (unitPricePaise > 0L) put("unitPricePaise", unitPricePaise.coerceAtLeast(0L))
        if (totalPaise > 0L) put("totalPaise", totalPaise.coerceAtLeast(0L))
        if (feeChargeMode != StockFeeChargeMode.NONE) put("feeChargeMode", feeChargeMode.wireValue)
        if (receiptId.isNotBlank()) put("receiptId", receiptId.trim().take(128))
        if (feeHeadId.isNotBlank()) put("feeHeadId", feeHeadId.trim().take(120))
        if (batchId.isNotBlank()) put("batchId", batchId.trim().take(128))
        if (supplierId.isNotBlank()) put("supplierId", supplierId.trim().take(128))
        if (invoiceNo.isNotBlank()) put("invoiceNo", invoiceNo.trim().take(128))
        if (note.isNotBlank()) put("note", note.trim().take(300))
        if (clientRequestId.isNotBlank()) put("clientRequestId", clientRequestId.trim().take(128))
        if (transferGroupId.isNotBlank()) put("transferGroupId", transferGroupId.trim().take(128))
        if (counterpartySchoolId.isNotBlank()) put("counterpartySchoolId", counterpartySchoolId.trim().take(128))
    }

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
                hasPendingWrites = hasPendingWrites,
                variantKey = (data["variantKey"] as? String)?.trim().orEmpty(),
                variantLabel = (data["variantLabel"] as? String)?.trim().orEmpty(),
                recipientType = StockRecipientType.fromRaw(data["recipientType"] as? String),
                studentId = (data["studentId"] as? String)?.trim().orEmpty(),
                staffId = (data["staffId"] as? String)?.trim().orEmpty(),
                classKey = (data["classKey"] as? String)?.trim().orEmpty(),
                recipientName = (data["recipientName"] as? String)?.trim().orEmpty(),
                unitCostPaise = (data["unitCostPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                totalCostPaise = (data["totalCostPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                unitPricePaise = (data["unitPricePaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                totalPaise = (data["totalPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                feeChargeMode = StockFeeChargeMode.fromRaw(data["feeChargeMode"] as? String),
                receiptId = (data["receiptId"] as? String)?.trim().orEmpty(),
                feeHeadId = (data["feeHeadId"] as? String)?.trim().orEmpty(),
                batchId = (data["batchId"] as? String)?.trim().orEmpty(),
                supplierId = (data["supplierId"] as? String)?.trim().orEmpty(),
                invoiceNo = (data["invoiceNo"] as? String)?.trim().orEmpty(),
                note = (data["note"] as? String)?.trim().orEmpty(),
                clientRequestId = (data["clientRequestId"] as? String)?.trim().orEmpty(),
                transferGroupId = (data["transferGroupId"] as? String)?.trim().orEmpty(),
                counterpartySchoolId = (data["counterpartySchoolId"] as? String)?.trim().orEmpty()
            )
        }
    }
}

enum class StockLedgerKind(val label: String, val labelHi: String = label) {
    PURCHASE_IN("Stock In", "खरीद"),
    RECEIPT_SALE_OUT("Fee Receipt Sale", "फ़ीस रसीद बिक्री"),
    RECEIPT_CANCEL_RETURN("Receipt Cancelled (Returned)", "रसीद रद्द (वापसी)"),
    MANUAL_ADJUSTMENT("Manual Adjustment", "मैनुअल सुधार"),
    ISSUE_OUT("Issued", "जारी"),
    DIRECT_SALE_OUT("Stock Sale", "स्टॉक बिक्री"),
    RETURN_IN("Return", "वापसी"),
    DAMAGE_LOSS_OUT("Damage / Loss", "क्षति / हानि"),
    TRANSFER_OUT("Transfer Out", "शाखा स्थानांतरण (-)"),
    TRANSFER_IN("Transfer In", "शाखा स्थानांतरण (+)"),
    OPENING_BALANCE("Opening Balance", "प्रारंभिक स्टॉक"),
    STOCK_TAKE("Stock-Take", "स्टॉक मिलान")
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
    val actorName: String,
    val variantLabel: String = "",
    val recipientName: String = "",
    val receiptId: String = "",
    val valuePaise: Long = 0L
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
     * Computes live stock balances for every item in the legacy `optionalCatalogue`.
     * Prevents double-deduction for receipts already linked to a SALE StockTransactionRecord,
     * and reverses cancelled receipts automatically.
     */
    fun computeStockSummary(
        schoolId: String,
        session: String,
        catalogue: List<OptionalFeeCatalogueItem>,
        transactions: List<StockTransactionRecord>,
        feeReceipts: List<FeeReceiptRecord>
    ): List<StockItemSummary> {
        val scopedTx = StockCatalogEngine.deduplicateTransactions(
            transactions.filter {
                it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
            }
        )
        val scopedReceipts = feeReceipts.filter {
            it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
        }
        val receiptsById = scopedReceipts.associateBy { it.id }
        val txLinkedReceiptIds = scopedTx.mapNotNull { it.receiptId.takeIf(String::isNotBlank) }.toSet()

        val activeSoldByItem = mutableMapOf<String, Int>()
        val cancelledReturnedByItem = mutableMapOf<String, Int>()
        for (rcp in scopedReceipts) {
            if (rcp.id in txLinkedReceiptIds) continue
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
            val purchasedIn = itemTx
                .filter { it.txType == StockTransactionType.STOCK_IN || it.txType == StockTransactionType.TRANSFER_IN }
                .sumOf { it.quantityDelta.coerceAtLeast(0) }
            val purchaseSpend = itemTx
                .filter { it.txType == StockTransactionType.STOCK_IN }
                .sumOf {
                    if (it.totalCostPaise > 0L) (it.totalCostPaise / 100L).toInt()
                    else it.totalCostRs.coerceAtLeast(0)
                }
            val openingFromTx = itemTx
                .filter { it.txType == StockTransactionType.OPENING_BALANCE }
                .sumOf { it.quantityDelta }
            var cancelledTxRet = 0
            val otherNet = itemTx
                .filter {
                    it.txType != StockTransactionType.STOCK_IN &&
                        it.txType != StockTransactionType.TRANSFER_IN &&
                        it.txType != StockTransactionType.OPENING_BALANCE
                }
                .sumOf { tx ->
                    val linkedReceipt = tx.receiptId.takeIf(String::isNotBlank)?.let { receiptsById[it] }
                    if (linkedReceipt?.isCancelled == true && tx.quantityDelta < 0) {
                        cancelledTxRet += -tx.quantityDelta
                        0
                    } else {
                        tx.quantityDelta
                    }
                }
            val soldActive = activeSoldByItem[item.id] ?: 0
            val cancelledRet = (cancelledReturnedByItem[item.id] ?: 0) + cancelledTxRet
            val current = item.openingStock + openingFromTx + purchasedIn + otherNet - soldActive
            StockItemSummary(
                item = item,
                openingStock = item.openingStock + openingFromTx,
                purchasedIn = purchasedIn,
                soldOnReceipts = soldActive,
                cancelledReturnCount = cancelledRet,
                manualAdjustmentsNet = otherNet,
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
        val scopedTx = transactions.filter {
            it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
        }
        val scopedReceipts = feeReceipts.filter {
            it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
        }
        val receiptsById = scopedReceipts.associateBy { it.id }
        val txLinkedReceiptIds = scopedTx.mapNotNull { it.receiptId.takeIf(String::isNotBlank) }.toSet()

        scopedTx.forEach { tx ->
            val kind = when (tx.txType) {
                StockTransactionType.STOCK_IN -> StockLedgerKind.PURCHASE_IN
                StockTransactionType.ADJUSTMENT -> StockLedgerKind.MANUAL_ADJUSTMENT
                StockTransactionType.ISSUE -> StockLedgerKind.ISSUE_OUT
                StockTransactionType.SALE -> StockLedgerKind.DIRECT_SALE_OUT
                StockTransactionType.RETURN -> StockLedgerKind.RETURN_IN
                StockTransactionType.DAMAGE_LOSS -> StockLedgerKind.DAMAGE_LOSS_OUT
                StockTransactionType.TRANSFER_OUT -> StockLedgerKind.TRANSFER_OUT
                StockTransactionType.TRANSFER_IN -> StockLedgerKind.TRANSFER_IN
                StockTransactionType.OPENING_BALANCE -> StockLedgerKind.OPENING_BALANCE
                StockTransactionType.STOCK_TAKE_ADJUSTMENT -> StockLedgerKind.STOCK_TAKE
            }
            val iName = itemNames[tx.itemId] ?: tx.itemName
            val detail = buildString {
                if (tx.variantLabel.isNotBlank()) append("[${tx.variantLabel}] ")
                if (tx.recipientName.isNotBlank()) append("${tx.recipientName}")
                if (tx.supplier.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("Supplier: ${tx.supplier}")
                }
                if (tx.invoiceNo.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("Inv: ${tx.invoiceNo}")
                }
                val costRs = if (tx.totalCostPaise > 0L) tx.totalCostPaise / 100L else tx.totalCostRs.toLong()
                if (costRs > 0L) {
                    if (isNotEmpty()) append(" • ")
                    append("Cost: ₹$costRs")
                } else if (tx.totalPaise > 0L) {
                    if (isNotEmpty()) append(" • ")
                    append("₹${StockMoneyFormat.formatRupees(tx.totalPaise)}")
                }
                if (tx.reason.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(tx.reason)
                }
                if (tx.note.isNotBlank() && tx.note != tx.reason) {
                    if (isNotEmpty()) append(" • ")
                    append(tx.note)
                }
            }.ifBlank { tx.txType.englishLabel }

            events += StockLedgerEvent(
                id = "tx_${tx.id}",
                dateIso = tx.dateIso,
                timestampMs = tx.createdAtMs,
                itemId = tx.itemId,
                itemName = iName,
                kind = kind,
                quantityDelta = tx.quantityDelta,
                detail = detail,
                actorName = tx.createdByName,
                variantLabel = tx.variantLabel,
                recipientName = tx.recipientName,
                receiptId = tx.receiptId,
                valuePaise = if (tx.totalPaise > 0L) tx.totalPaise else tx.effectiveTotalCostPaise
            )
            val linkedReceipt = tx.receiptId.takeIf(String::isNotBlank)?.let { receiptsById[it] }
            if (linkedReceipt?.isCancelled == true && tx.quantityDelta < 0) {
                events += StockLedgerEvent(
                    id = "tx_cancel_${tx.id}",
                    dateIso = linkedReceipt.receiptDateIso.ifBlank { tx.dateIso },
                    timestampMs = if (linkedReceipt.cancelledAtMs > 0L) linkedReceipt.cancelledAtMs else tx.createdAtMs + 1L,
                    itemId = tx.itemId,
                    itemName = iName,
                    kind = StockLedgerKind.RECEIPT_CANCEL_RETURN,
                    quantityDelta = -tx.quantityDelta,
                    detail = "Cancelled ${linkedReceipt.receiptNumber} (${linkedReceipt.cancelReason})",
                    actorName = linkedReceipt.cancelledByName,
                    variantLabel = tx.variantLabel,
                    recipientName = tx.recipientName,
                    receiptId = linkedReceipt.id
                )
            }
        }

        scopedReceipts
            .filter { it.id !in txLinkedReceiptIds }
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
                        actorName = rcp.receivedByName,
                        recipientName = rcp.studentName,
                        receiptId = rcp.id,
                        valuePaise = line.lineGrossAmount.coerceAtLeast(0).toLong() * 100L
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
                            actorName = rcp.cancelledByName,
                            recipientName = rcp.studentName,
                            receiptId = rcp.id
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
        if (quantityDelta == 0) return "Quantity change cannot be 0."
        if (txType.requiresPositiveDelta && quantityDelta <= 0) {
            return "${txType.englishLabel} quantity must be greater than 0."
        }
        if (txType.requiresNegativeDelta && quantityDelta >= 0) {
            return "${txType.englishLabel} quantity must be negative."
        }
        if (txType.requiresReason && reason.trim().isEmpty()) {
            return "Please enter a reason for ${txType.englishLabel.lowercase(Locale.US)}."
        }
        return null
    }
}
