package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

// ============================================================================
// UNIVERSAL STOCK CATALOGUE ENGINE
// Pure Kotlin domain engine — zero Android/Firestore dependencies.
// - Merges school-defined StockItems + legacy OptionalFeeCatalogueItems
// - Computes variant-level & total balances, weighted-average unit cost,
//   valuation in paise (Long), negative stock enforcement, stock-take variance,
//   inter-school transfer conservation, receipt double-deduction guard, and CSV.
// ============================================================================

object StockCatalogEngine {

    /**
     * Optional user-triggered Quick Start category templates (category names ONLY).
     * Never creates items or prices automatically.
     */
    val QUICK_START_CATEGORIES: List<StockQuickStartCategoryOption> = listOf(
        StockQuickStartCategoryOption("books_notebooks", "Books & Notebooks", "किताबें और कॉपियाँ"),
        StockQuickStartCategoryOption("uniforms", "Uniforms", "यूनिफ़ॉर्म"),
        StockQuickStartCategoryOption("stationery", "Stationery", "स्टेशनरी"),
        StockQuickStartCategoryOption("sports_lab", "Sports & Lab", "खेल और प्रयोगशाला"),
        StockQuickStartCategoryOption("kits_packs", "Kits & Packs", "किट और पैक")
    )

    val quickStartCategoryTemplates: List<StockQuickStartCategoryOption>
        get() = QUICK_START_CATEGORIES

    fun buildUnifiedItemSummaries(
        schoolId: String,
        categories: List<StockCategory>,
        items: List<StockItem>,
        legacyCatalogue: List<OptionalFeeCatalogueItem>,
        transactions: List<StockTransactionRecord>,
        receipts: List<FeeReceiptRecord>,
        session: String = ""
    ): List<StockUnifiedItemSummary> = computeUnifiedSummaries(
        schoolId = schoolId,
        session = session,
        categories = categories,
        stockItems = items,
        legacyCatalogue = legacyCatalogue,
        transactions = transactions,
        feeReceipts = receipts
    )

    fun validateStudentCanReceiveStock(student: StudentEntity): StockValidationIssue? {
        if (StudentLifecycle.isActive(student)) return null
        return StockValidationIssue(
            code = "STUDENT_INACTIVE",
            messageEn = "${student.name} has left school or is archived. Stock cannot be issued.",
            messageHi = "${student.name} विद्यालय छोड़ चुके हैं या संग्रहीत हैं। स्टॉक जारी नहीं किया जा सकता।"
        )
    }

    fun validateIssueLines(
        lines: List<StockIssueLineDraft>,
        summaries: List<StockUnifiedItemSummary>,
        allowNegativeStock: Boolean
    ): List<StockValidationIssue> = validateOutgoingLines(
        lines = lines,
        summariesByItemId = summaries.associateBy { it.item.id },
        settings = StockSettings(schoolId = "", allowNegativeStock = allowNegativeStock)
    )

    fun buildStockTakeTransactions(
        schoolId: String,
        session: String,
        dateIso: String,
        rows: List<StockTakeDraftRow>,
        reason: String,
        batchId: String
    ): List<StockTransactionRecord> = buildStockTakeAdjustments(
        schoolId = schoolId,
        session = session,
        dateIso = dateIso,
        rows = rows,
        reason = reason,
        batchId = batchId,
        actorUid = "",
        actorName = "",
        nowMs = System.currentTimeMillis()
    ).first

    fun validateTransferRequest(
        fromSchoolId: String,
        toSchoolId: String,
        quantity: Int,
        availableQty: Int,
        allowNegativeStock: Boolean
    ): StockValidationIssue? {
        if (fromSchoolId.isBlank() || toSchoolId.isBlank() || fromSchoolId == toSchoolId) {
            return StockValidationIssue(
                code = "INVALID_BRANCHES",
                messageEn = "Source and destination schools must be different.",
                messageHi = "स्रोत और गंतव्य विद्यालय अलग-अलग होने चाहिए।"
            )
        }
        if (quantity <= 0) {
            return StockValidationIssue(
                code = "INVALID_QTY",
                messageEn = "Transfer quantity must be greater than 0.",
                messageHi = "स्थानांतरण मात्रा 0 से अधिक होनी चाहिए।"
            )
        }
        if (!allowNegativeStock && quantity > availableQty) {
            return StockValidationIssue(
                code = "INSUFFICIENT_SOURCE_STOCK",
                messageEn = "Insufficient stock at source branch (available: $availableQty).",
                messageHi = "स्रोत शाखा में पर्याप्त स्टॉक नहीं है (उपलब्ध: $availableQty)।"
            )
        }
        return null
    }

    fun buildPairedTransferTransactions(
        transfer: StockTransferRecord,
        destinationItemId: String,
        session: String,
        dateIso: String,
        fromSchoolName: String,
        toSchoolName: String
    ): Pair<StockTransactionRecord, StockTransactionRecord> {
        val (outTx, inTx) = buildTransferAcceptanceTransactions(
            transfer = transfer,
            destinationItemId = destinationItemId,
            session = session,
            dateIso = dateIso,
            actorUid = "",
            actorName = "",
            nowMs = System.currentTimeMillis()
        )
        return outTx.copy(
            recipientName = toSchoolName.ifBlank { transfer.toSchoolId }
        ) to inTx.copy(
            recipientName = fromSchoolName.ifBlank { transfer.fromSchoolId }
        )
    }

    fun buildQuickStartCategories(
        schoolId: String,
        selectedKeys: Set<String>,
        existingCategories: List<StockCategory>,
        useHindiNames: Boolean = false
    ): List<StockCategory> {
        val existingNames = existingCategories
            .filter { it.schoolId == schoolId && it.active }
            .map { it.name.trim().lowercase(Locale.US) }
            .toSet()
        var nextSort = (existingCategories.filter { it.schoolId == schoolId }.maxOfOrNull { it.sortOrder } ?: 0) + 1
        return QUICK_START_CATEGORIES
            .filter { it.key in selectedKeys }
            .mapNotNull { opt ->
                val label = if (useHindiNames) opt.nameHi else opt.nameEn
                if (label.trim().lowercase(Locale.US) in existingNames) return@mapNotNull null
                StockCategory(
                    id = StockCategory.makeDocId(schoolId, opt.key),
                    schoolId = schoolId,
                    name = label,
                    sortOrder = nextSort++,
                    active = true
                )
            }
    }

    /**
     * Deduplicates transactions by `clientRequestId` (when present) to make offline retries idempotent.
     */
    fun deduplicateTransactions(transactions: List<StockTransactionRecord>): List<StockTransactionRecord> {
        val seenClientIds = HashSet<String>()
        val result = ArrayList<StockTransactionRecord>(transactions.size)
        for (tx in transactions) {
            val reqId = tx.clientRequestId.trim()
            if (reqId.isNotEmpty()) {
                val compositeKey = "${tx.schoolId}|${tx.itemId}|${tx.variantKey}|$reqId"
                if (!seenClientIds.add(compositeKey)) continue
            }
            result += tx
        }
        return result
    }

    /**
     * Computes unified item summaries across both new [stockItems] and any unmigrated legacy
     * [legacyCatalogue] items, incorporating all 10 [StockTransactionType] values and legacy
     * [FeeReceiptRecord] `OPTIONAL_ITEM` lines without double-deducting receipts that already
     * have linked `SALE` transactions.
     */
    fun computeUnifiedSummaries(
        schoolId: String,
        session: String,
        categories: List<StockCategory>,
        stockItems: List<StockItem>,
        legacyCatalogue: List<OptionalFeeCatalogueItem>,
        transactions: List<StockTransactionRecord>,
        feeReceipts: List<FeeReceiptRecord>
    ): List<StockUnifiedItemSummary> {
        val categoryNameById = categories
            .filter { it.schoolId == schoolId }
            .associate { it.id to it.name }

        val activeItems = stockItems.filter { it.schoolId == schoolId && it.active }
        val linkedLegacyIds = activeItems
            .mapNotNull { it.legacyCatalogueItemId.trim().takeIf(String::isNotBlank) }
            .toSet()

        val legacyOpeningByItemId = mutableMapOf<String, Int>()
        val legacyById = legacyCatalogue.associateBy { it.id }
        activeItems.forEach { item ->
            if (item.legacyCatalogueItemId.isNotBlank()) {
                legacyOpeningByItemId[item.id] = legacyById[item.legacyCatalogueItemId]?.openingStock ?: 0
            }
        }

        val unmigratedLegacyItems = legacyCatalogue
            .filter { !it.hidden && it.id !in linkedLegacyIds }
            .map { leg ->
                legacyOpeningByItemId[leg.id] = leg.openingStock
                StockItem(
                    id = leg.id,
                    schoolId = schoolId,
                    categoryId = "",
                    name = leg.name,
                    unit = leg.unit.ifBlank { "pcs" },
                    sellingPricePaise = StockMoneyFormat.rupeesIntToPaise(leg.price),
                    defaultCostPaise = 0L,
                    lowStockThreshold = leg.lowStockLevel.coerceAtLeast(0),
                    trackBySize = false,
                    variants = emptyList(),
                    feeLinkEnabled = true,
                    legacyCatalogueItemId = leg.id,
                    active = true
                )
            }

        val allItems = activeItems + unmigratedLegacyItems
        val legacyToUnifiedId = buildMap<String, String> {
            activeItems.forEach { item ->
                put(item.id, item.id)
                if (item.legacyCatalogueItemId.isNotBlank()) {
                    put(item.legacyCatalogueItemId, item.id)
                }
            }
            unmigratedLegacyItems.forEach { put(it.id, it.id) }
        }

        val scopedTx = deduplicateTransactions(
            transactions.filter {
                it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
            }
        )
        val scopedReceipts = feeReceipts.filter {
            it.schoolId == schoolId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true))
        }
        val receiptsById = scopedReceipts.associateBy { it.id }
        val txLinkedReceiptIds = scopedTx.mapNotNull { it.receiptId.trim().takeIf(String::isNotBlank) }.toSet()

        // Count active receipt optional-item sales for receipts that do NOT already have linked stock transactions
        val legacyReceiptSalesByUnifiedId = mutableMapOf<String, Int>()
        for (rcp in scopedReceipts) {
            if (rcp.isCancelled || rcp.id in txLinkedReceiptIds) continue
            for (line in rcp.lineItems) {
                if (line.lineType != FeeLineItemType.OPTIONAL_ITEM) continue
                val matchedId = legacyToUnifiedId[line.catalogueItemId]
                    ?: allItems.firstOrNull {
                        line.title.trim().equals(it.name, ignoreCase = true) ||
                            line.title.trim().startsWith("${it.name} (", ignoreCase = true)
                    }?.id
                    ?: continue
                val qty = line.quantity.coerceAtLeast(1)
                legacyReceiptSalesByUnifiedId[matchedId] = (legacyReceiptSalesByUnifiedId[matchedId] ?: 0) + qty
            }
        }

        val txByUnifiedId = scopedTx.groupBy { tx ->
            legacyToUnifiedId[tx.itemId] ?: tx.itemId
        }

        val activeItemIds = activeItems.mapTo(mutableSetOf()) { it.id }

        return allItems.map { item ->
            val itemTx = txByUnifiedId[item.id].orEmpty()
                .sortedWith(compareBy<StockTransactionRecord> { it.dateIso }.thenBy { it.createdAtMs })
            val legacyOpening = legacyOpeningByItemId[item.id] ?: 0
            val openingTx = itemTx.filter { it.txType == StockTransactionType.OPENING_BALANCE }.sumOf { it.quantityDelta }
            val openingTotal = legacyOpening + openingTx

            var totalIn = 0
            var totalOut = 0
            var netAdj = 0
            val variantQtyMap = mutableMapOf<String, Int>()

            // Weighted-average moving cost tracking (in paise)
            // Start from legacyOpening only; OPENING_BALANCE transactions are folded in once inside the loop below.
            var runningQtyForAvg = legacyOpening.coerceAtLeast(0)
            var runningAvgCostPaise = item.defaultCostPaise.coerceAtLeast(0L)
            var runningValuePaise = runningQtyForAvg.toLong() * runningAvgCostPaise

            for (tx in itemTx) {
                val linkedReceipt = tx.receiptId.takeIf(String::isNotBlank)?.let { receiptsById[it] }
                val effectiveDelta = if (linkedReceipt?.isCancelled == true && tx.quantityDelta < 0) {
                    0
                } else {
                    tx.quantityDelta
                }
                if (effectiveDelta == 0) continue

                when (tx.txType) {
                    StockTransactionType.OPENING_BALANCE -> {
                        val qtyOpen = effectiveDelta.coerceAtLeast(0)
                        if (qtyOpen > 0) {
                            val unitCost = when {
                                tx.effectiveUnitCostPaise > 0L -> tx.effectiveUnitCostPaise
                                tx.effectiveTotalCostPaise > 0L ->
                                    (tx.effectiveTotalCostPaise + qtyOpen.toLong() / 2L) / qtyOpen.toLong()
                                else -> runningAvgCostPaise
                            }
                            val newQty = runningQtyForAvg + qtyOpen
                            if (newQty > 0) {
                                runningValuePaise += qtyOpen.toLong() * unitCost
                                runningQtyForAvg = newQty
                                runningAvgCostPaise = (runningValuePaise + runningQtyForAvg.toLong() / 2L) / runningQtyForAvg.toLong()
                            }
                        }
                    }
                    StockTransactionType.STOCK_IN,
                    StockTransactionType.RETURN,
                    StockTransactionType.TRANSFER_IN -> {
                        val qtyIn = effectiveDelta.coerceAtLeast(0)
                        totalIn += qtyIn
                        if (qtyIn > 0) {
                            val unitCost = when {
                                tx.effectiveUnitCostPaise > 0L -> tx.effectiveUnitCostPaise
                                tx.effectiveTotalCostPaise > 0L ->
                                    (tx.effectiveTotalCostPaise + qtyIn.toLong() / 2L) / qtyIn.toLong()
                                else -> runningAvgCostPaise
                            }
                            val newQty = runningQtyForAvg + qtyIn
                            if (newQty > 0) {
                                runningValuePaise += qtyIn.toLong() * unitCost
                                runningQtyForAvg = newQty
                                runningAvgCostPaise = (runningValuePaise + runningQtyForAvg.toLong() / 2L) / runningQtyForAvg.toLong()
                            }
                        }
                    }
                    StockTransactionType.ISSUE,
                    StockTransactionType.SALE,
                    StockTransactionType.DAMAGE_LOSS,
                    StockTransactionType.TRANSFER_OUT -> {
                        val qtyOut = (-effectiveDelta).coerceAtLeast(0)
                        totalOut += qtyOut
                        runningQtyForAvg = (runningQtyForAvg - qtyOut).coerceAtLeast(0)
                        runningValuePaise = runningQtyForAvg.toLong() * runningAvgCostPaise
                    }
                    StockTransactionType.ADJUSTMENT,
                    StockTransactionType.STOCK_TAKE_ADJUSTMENT -> {
                        netAdj += effectiveDelta
                        runningQtyForAvg = (runningQtyForAvg + effectiveDelta).coerceAtLeast(0)
                        runningValuePaise = runningQtyForAvg.toLong() * runningAvgCostPaise
                    }
                }

                if (tx.variantKey.isNotBlank()) {
                    val vKey = tx.variantKey.trim()
                    variantQtyMap[vKey] = (variantQtyMap[vKey] ?: 0) + effectiveDelta
                }
            }

            val legacyReceiptSales = legacyReceiptSalesByUnifiedId[item.id] ?: 0
            totalOut += legacyReceiptSales

            val currentStock = openingTotal + totalIn - totalOut + netAdj
            val variantBalances = if (item.trackBySize && item.variants.isNotEmpty()) {
                item.variants.map { v ->
                    val qty = variantQtyMap[v.key] ?: 0
                    val thresh = item.effectiveLowStockThreshold(v.key)
                    StockVariantBalance(
                        variantKey = v.key,
                        variantLabel = v.label,
                        currentQty = qty,
                        lowStockThreshold = thresh,
                        isLowStock = qty <= thresh,
                        sellingPricePaise = item.effectiveSellingPricePaise(v.key)
                    )
                }
            } else {
                emptyList()
            }

            val isLegacyOnly = item.id !in activeItemIds
            val hasLegacyActivity = openingTotal != 0 || totalIn != 0 || totalOut != 0 || netAdj != 0
            val anyVariantLow = variantBalances.any { it.isLowStock }
            val isLow = if (isLegacyOnly && !hasLegacyActivity) {
                false
            } else {
                currentStock <= item.lowStockThreshold || anyVariantLow
            }
            val positiveQty = currentStock.coerceAtLeast(0).toLong()
            val effectiveAvgCost = if (runningAvgCostPaise > 0L) runningAvgCostPaise else item.defaultCostPaise

            StockUnifiedItemSummary(
                item = item,
                categoryName = categoryNameById[item.categoryId].orEmpty(),
                isLegacyOnly = isLegacyOnly,
                openingStock = openingTotal,
                totalIn = totalIn,
                totalOut = totalOut,
                netAdjustments = netAdj,
                currentStock = currentStock,
                isLowStock = isLow,
                weightedAvgCostPaise = effectiveAvgCost,
                valuationCostPaise = positiveQty * effectiveAvgCost,
                valuationSalePaise = positiveQty * item.sellingPricePaise.coerceAtLeast(0L),
                variantBalances = variantBalances
            )
        }.sortedWith(compareBy<StockUnifiedItemSummary> { !it.isLowStock }.thenBy { it.categoryName.lowercase(Locale.US) }.thenBy { it.item.name.lowercase(Locale.US) })
    }

    /**
     * Validates an outgoing Issue / Sale / Damage / Transfer batch against:
     * - active student check (blocks LEFT / ARCHIVED students)
     * - positive quantities
     * - negative stock guard (when `settings.allowNegativeStock == false`)
     */
    fun validateOutgoingLines(
        lines: List<StockIssueLineDraft>,
        summariesByItemId: Map<String, StockUnifiedItemSummary>,
        settings: StockSettings,
        targetStudent: StudentEntity? = null,
        targetStudentDocId: String = "",
        tcIndex: StudentLifecycle.TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): List<StockValidationIssue> {
        val issues = mutableListOf<StockValidationIssue>()
        if (targetStudent != null) {
            val active = StudentLifecycle.isActive(
                student = targetStudent,
                studentDocId = targetStudentDocId,
                tcIndex = tcIndex,
                schoolDocId = schoolDocId
            )
            if (!active) {
                issues += StockValidationIssue(
                    code = "STUDENT_INACTIVE",
                    messageEn = "${targetStudent.name} has left school or is archived. Stock cannot be issued.",
                    messageHi = "${targetStudent.name} विद्यालय छोड़ चुके हैं या संग्रहीत हैं। स्टॉक जारी नहीं किया जा सकता।"
                )
            }
        }
        if (lines.isEmpty()) {
            issues += StockValidationIssue(
                code = "EMPTY_LINES",
                messageEn = "Add at least one item to issue or sell.",
                messageHi = "कम से कम एक आइटम चुनें।"
            )
            return issues
        }

        // Aggregate requested quantity per (itemId, variantKey)
        val requestedBySlot = mutableMapOf<Pair<String, String>, Int>()
        for (line in lines) {
            if (line.quantity <= 0) {
                issues += StockValidationIssue(
                    code = "NON_POSITIVE_QTY",
                    messageEn = "Quantity for ${line.itemName} must be greater than 0.",
                    messageHi = "${line.itemName} की मात्रा 0 से अधिक होनी चाहिए।"
                )
                continue
            }
            val key = line.itemId to line.variantKey.trim()
            requestedBySlot[key] = (requestedBySlot[key] ?: 0) + line.quantity
        }

        if (!settings.allowNegativeStock) {
            for ((slot, reqQty) in requestedBySlot) {
                val (itemId, variantKey) = slot
                val summary = summariesByItemId[itemId] ?: continue
                val available = if (variantKey.isNotBlank() && summary.variantBalances.isNotEmpty()) {
                    summary.variantBalances.firstOrNull { it.variantKey.equals(variantKey, ignoreCase = true) }?.currentQty ?: 0
                } else {
                    summary.currentStock
                }
                if (reqQty > available) {
                    val label = if (variantKey.isNotBlank()) "${summary.item.name} ($variantKey)" else summary.item.name
                    issues += StockValidationIssue(
                        code = "NEGATIVE_STOCK_BLOCKED",
                        messageEn = "Insufficient stock for $label (available: $available, requested: $reqQty).",
                        messageHi = "$label का पर्याप्त स्टॉक नहीं है (उपलब्ध: $available, आवश्यक: $reqQty)।"
                    )
                }
            }
        }
        return issues
    }

    /**
     * Generates `STOCK_TAKE_ADJUSTMENT` transactions for every row whose counted quantity differs
     * from system quantity. Zero-variance rows produce no transactions.
     */
    fun buildStockTakeAdjustments(
        schoolId: String,
        session: String,
        dateIso: String,
        rows: List<StockTakeDraftRow>,
        reason: String,
        batchId: String,
        actorUid: String,
        actorName: String,
        nowMs: Long
    ): Pair<List<StockTransactionRecord>, StockValidationIssue?> {
        val nonZero = rows.filter { it.varianceDelta != 0 }
        if (nonZero.isEmpty()) {
            return emptyList<StockTransactionRecord>() to null
        }
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return emptyList<StockTransactionRecord>() to StockValidationIssue(
                code = "REASON_REQUIRED",
                messageEn = "Please enter a stock-take note/reason for variances.",
                messageHi = "स्टॉक मिलान अंतर के लिए कारण दर्ज करें।"
            )
        }
        val txList = nonZero.mapIndexed { idx, row ->
            StockTransactionRecord(
                id = "",
                schoolId = schoolId,
                session = session,
                itemId = row.itemId,
                itemName = row.itemName,
                txType = StockTransactionType.STOCK_TAKE_ADJUSTMENT,
                dateIso = dateIso,
                quantityDelta = row.varianceDelta,
                reason = cleanReason,
                createdByUid = actorUid,
                createdByName = actorName,
                createdAtMs = nowMs + idx,
                variantKey = row.variantKey,
                variantLabel = row.variantLabel,
                batchId = batchId,
                clientRequestId = "${batchId}_${idx}"
            )
        }
        return txList to null
    }

    /**
     * Validates an inter-school stock transfer request (Owner-only, distinct branches, positive qty,
     * and checks source school availability when `allowNegativeStock == false`).
     */
    fun validateTransferRequest(
        fromSchoolId: String,
        toSchoolId: String,
        itemSummary: StockUnifiedItemSummary?,
        variantKey: String,
        quantity: Int,
        isOwner: Boolean,
        sourceSettings: StockSettings
    ): StockValidationIssue? {
        if (!isOwner) {
            return StockValidationIssue(
                code = "OWNER_ONLY",
                messageEn = "Only the School Owner can transfer stock between branches.",
                messageHi = "केवल स्कूल स्वामी (Owner) शाखाओं के बीच स्टॉक स्थानांतरित कर सकते हैं।"
            )
        }
        if (fromSchoolId.isBlank() || toSchoolId.isBlank() || fromSchoolId == toSchoolId) {
            return StockValidationIssue(
                code = "INVALID_BRANCHES",
                messageEn = "Source and destination schools must be different.",
                messageHi = "स्रोत और गंतव्य विद्यालय अलग-अलग होने चाहिए।"
            )
        }
        if (itemSummary == null) {
            return StockValidationIssue(
                code = "ITEM_NOT_FOUND",
                messageEn = "Please select a stock item to transfer.",
                messageHi = "स्थानांतरण के लिए स्टॉक आइटम चुनें।"
            )
        }
        if (quantity <= 0) {
            return StockValidationIssue(
                code = "INVALID_QTY",
                messageEn = "Transfer quantity must be greater than 0.",
                messageHi = "स्थानांतरण मात्रा 0 से अधिक होनी चाहिए।"
            )
        }
        if (!sourceSettings.allowNegativeStock) {
            val available = if (variantKey.isNotBlank() && itemSummary.variantBalances.isNotEmpty()) {
                itemSummary.variantBalances.firstOrNull { it.variantKey.equals(variantKey, ignoreCase = true) }?.currentQty ?: 0
            } else {
                itemSummary.currentStock
            }
            if (quantity > available) {
                return StockValidationIssue(
                    code = "INSUFFICIENT_SOURCE_STOCK",
                    messageEn = "Insufficient stock at source branch (available: $available).",
                    messageHi = "स्रोत शाखा में पर्याप्त स्टॉक नहीं है (उपलब्ध: $available)।"
                )
            }
        }
        return null
    }

    /**
     * Builds the paired net-0 conservation transactions (`TRANSFER_OUT` in source school, `TRANSFER_IN`
     * in destination school) when an Owner accepts a PENDING transfer.
     */
    fun buildTransferAcceptanceTransactions(
        transfer: StockTransferRecord,
        destinationItemId: String,
        session: String,
        dateIso: String,
        actorUid: String,
        actorName: String,
        nowMs: Long
    ): Pair<StockTransactionRecord, StockTransactionRecord> {
        val qty = transfer.quantity.coerceAtLeast(1)
        val totalCostPaise = qty.toLong() * transfer.unitCostPaise.coerceAtLeast(0L)
        val costRsUnit = StockMoneyFormat.paiseToWholeRupees(transfer.unitCostPaise)
        val costRsTotal = StockMoneyFormat.paiseToWholeRupees(totalCostPaise)

        val outTx = StockTransactionRecord(
            id = "",
            schoolId = transfer.fromSchoolId,
            session = session,
            itemId = transfer.itemId,
            itemName = transfer.itemName,
            txType = StockTransactionType.TRANSFER_OUT,
            dateIso = dateIso,
            quantityDelta = -qty,
            unitCostRs = costRsUnit,
            totalCostRs = costRsTotal,
            reason = transfer.note.ifBlank { "Branch transfer out" },
            createdByUid = actorUid,
            createdByName = actorName,
            createdAtMs = nowMs,
            variantKey = transfer.variantKey,
            variantLabel = transfer.variantKey,
            recipientType = StockRecipientType.SCHOOL_TRANSFER,
            unitCostPaise = transfer.unitCostPaise,
            totalCostPaise = totalCostPaise,
            transferGroupId = transfer.transferGroupId,
            counterpartySchoolId = transfer.toSchoolId,
            clientRequestId = "tr_out_${transfer.transferGroupId}"
        )
        val inTx = StockTransactionRecord(
            id = "",
            schoolId = transfer.toSchoolId,
            session = session,
            itemId = destinationItemId.ifBlank { transfer.itemId },
            itemName = transfer.itemName,
            txType = StockTransactionType.TRANSFER_IN,
            dateIso = dateIso,
            quantityDelta = qty,
            unitCostRs = costRsUnit,
            totalCostRs = costRsTotal,
            reason = transfer.note.ifBlank { "Branch transfer in" },
            createdByUid = actorUid,
            createdByName = actorName,
            createdAtMs = nowMs + 1L,
            variantKey = transfer.variantKey,
            variantLabel = transfer.variantKey,
            recipientType = StockRecipientType.SCHOOL_TRANSFER,
            unitCostPaise = transfer.unitCostPaise,
            totalCostPaise = totalCostPaise,
            transferGroupId = transfer.transferGroupId,
            counterpartySchoolId = transfer.fromSchoolId,
            clientRequestId = "tr_in_${transfer.transferGroupId}"
        )
        return outTx to inTx
    }

    /**
     * Builds the optional stock summary CSV (RFC-4180 + spreadsheet formula neutralization).
     */
    fun buildStockSummaryCsv(summaries: List<StockUnifiedItemSummary>): String = buildString {
        appendLine("Category,Item,Unit,Opening,In,Out,Adj,Current Stock,Low Threshold,Status,Avg Cost (Rs),Selling Price (Rs),Stock Value Cost (Rs)")
        summaries.forEach { s ->
            val status = when {
                s.currentStock <= 0 -> "OUT_OF_STOCK"
                s.isLowStock -> "LOW_STOCK"
                else -> "OK"
            }
            appendLine(
                listOf(
                    csvCell(s.categoryName.ifBlank { "Uncategorized" }),
                    csvCell(s.item.name),
                    csvCell(s.item.unit),
                    s.openingStock.toString(),
                    s.totalIn.toString(),
                    s.totalOut.toString(),
                    s.netAdjustments.toString(),
                    s.currentStock.toString(),
                    s.item.lowStockThreshold.toString(),
                    status,
                    StockMoneyFormat.formatRupees(s.weightedAvgCostPaise),
                    StockMoneyFormat.formatRupees(s.item.sellingPricePaise),
                    StockMoneyFormat.formatRupees(s.valuationCostPaise)
                ).joinToString(",")
            )
        }
    }

    fun buildLedgerCsv(events: List<StockLedgerEvent>): String = buildString {
        appendLine("Date,Item,Variant,Type,Qty Delta,Recipient,Detail,Value (Rs),Actor")
        events.forEach { e ->
            appendLine(
                listOf(
                    csvCell(e.dateIso),
                    csvCell(e.itemName),
                    csvCell(e.variantLabel),
                    csvCell(e.kind.label),
                    e.quantityDelta.toString(),
                    csvCell(e.recipientName),
                    csvCell(e.detail),
                    StockMoneyFormat.formatRupees(e.valuePaise),
                    csvCell(e.actorName)
                ).joinToString(",")
            )
        }
    }

    @JvmName("buildLedgerCsvFromTransactions")
    fun buildLedgerCsv(transactions: List<StockTransactionRecord>): String = buildString {
        appendLine("Date,Item,Variant,Type,Qty Delta,Recipient,Supplier,Detail,Value (Rs),Actor")
        transactions.sortedByDescending { it.createdAtMs }.forEach { tx ->
            val valuePaise = if (tx.totalPaise > 0L) tx.totalPaise else tx.effectiveTotalCostPaise
            appendLine(
                listOf(
                    csvCell(tx.dateIso),
                    csvCell(tx.itemName),
                    csvCell(tx.variantLabel),
                    csvCell(tx.txType.englishLabel),
                    tx.quantityDelta.toString(),
                    csvCell(tx.recipientName),
                    csvCell(tx.supplier),
                    csvCell(tx.note.ifBlank { tx.reason }),
                    StockMoneyFormat.formatRupees(valuePaise),
                    csvCell(tx.createdByName)
                ).joinToString(",")
            )
        }
    }

    fun csvCell(raw: String): String {
        val trimmed = raw.replace("\r", " ").replace("\n", " ")
        val neutralized = if (trimmed.isNotEmpty() && trimmed[0] in listOf('=', '+', '-', '@', '\t')) {
            "'$trimmed"
        } else {
            trimmed
        }
        return if (neutralized.contains(',') || neutralized.contains('"')) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }
}
