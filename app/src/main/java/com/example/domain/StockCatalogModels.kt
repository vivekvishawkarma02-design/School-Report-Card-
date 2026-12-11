package com.example.domain

import com.example.data.cloud.StableDocId
import java.util.Locale

// ============================================================================
// UNIVERSAL STOCK CATALOGUE, VARIANTS, SUPPLIERS, SETTINGS & TRANSFERS MODELS
// All monetary amounts are stored internally in paise (Long) for exact arithmetic.
// Zero hard-coded school item names or prices.
// ============================================================================

object StockMoneyFormat {
    /**
     * Exact integer decimal parser from a rupee string (e.g. `"19.99"`, `"250"`, `"12.5"`, `"10.995"`)
     * to paise (`Long`), using half-up rounding on the 3rd decimal digit with zero floating-point drift.
     * Blank, negative, or malformed strings return `0L`.
     */
    fun parseRupeesToPaise(raw: String): Long {
        val cleaned = raw.trim().replace(",", "").removePrefix("₹").trim()
        if (cleaned.isEmpty() || cleaned.startsWith("-")) return 0L
        val unsigned = cleaned.removePrefix("+")
        val dotIdx = unsigned.indexOf('.')
        val wholePart: String
        val fracPart: String
        if (dotIdx < 0) {
            wholePart = unsigned
            fracPart = ""
        } else {
            if (unsigned.indexOf('.', dotIdx + 1) >= 0) return 0L
            wholePart = unsigned.substring(0, dotIdx)
            fracPart = unsigned.substring(dotIdx + 1)
        }
        if (wholePart.isEmpty() && fracPart.isEmpty()) return 0L
        if (wholePart.any { !it.isDigit() } || fracPart.any { !it.isDigit() }) return 0L
        val whole = if (wholePart.isEmpty()) 0L else (wholePart.toLongOrNull() ?: return 0L)
        val d1 = fracPart.getOrNull(0)?.digitToInt() ?: 0
        val d2 = fracPart.getOrNull(1)?.digitToInt() ?: 0
        val d3 = fracPart.getOrNull(2)?.digitToInt() ?: 0
        var paise = whole * 100L + d1 * 10L + d2
        if (d3 >= 5) paise += 1L
        return paise.coerceAtLeast(0L)
    }

    fun rupeesToPaise(rupees: Double): Long =
        kotlin.math.round(rupees.coerceAtLeast(0.0) * 100.0).toLong().coerceAtLeast(0L)

    fun rupeesIntToPaise(rupees: Int): Long = rupees.coerceAtLeast(0).toLong() * 100L

    fun paiseToWholeRupees(paise: Long): Int =
        ((paise.coerceAtLeast(0L) + 50L) / 100L).toInt()

    fun formatRupees(paise: Long): String {
        val neg = paise < 0L
        val abs = kotlin.math.abs(paise)
        val whole = abs / 100L
        val rem = abs % 100L
        val body = if (rem == 0L) whole.toString() else String.format(Locale.US, "%d.%02d", whole, rem)
        return if (neg) "-$body" else body
    }

    fun formatCurrency(paise: Long): String = "₹${formatRupees(paise)}"
}

data class StockCategory(
    val id: String = "",
    val schoolId: String,
    val name: String,
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "name" to name.trim().take(60),
        "sortOrder" to sortOrder.coerceIn(0, 1000).toLong(),
        "active" to active,
        "updatedByUid" to uid,
        "updatedByName" to editorName.trim().take(120),
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(schoolId: String, suffix: String): String =
            "scat_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(suffix)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StockCategory? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val name = (data["name"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || name.isEmpty()) return null
            return StockCategory(
                id = docId,
                schoolId = schoolId,
                name = name,
                sortOrder = (data["sortOrder"] as? Number)?.toInt()?.coerceIn(0, 1000) ?: 0,
                active = (data["active"] as? Boolean) ?: true,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class StockVariantOption(
    val key: String,
    val label: String,
    val sellingPricePaiseOverride: Long = 0L, // 0 = inherit item sellingPricePaise
    val lowStockThresholdOverride: Int = -1   // -1 = inherit item lowStockThreshold
) {
    fun toMap(): Map<String, Any> = mapOf(
        "key" to key.trim().take(48),
        "label" to label.trim().take(48),
        "sellingPricePaiseOverride" to sellingPricePaiseOverride.coerceAtLeast(0L),
        "lowStockThresholdOverride" to lowStockThresholdOverride.coerceIn(-1, 100_000).toLong()
    )

    companion object {
        fun fromMap(raw: Any?): StockVariantOption? {
            val map = raw as? Map<*, *> ?: return null
            val label = (map["label"] as? String)?.trim().orEmpty()
            val key = (map["key"] as? String)?.trim().orEmpty().ifBlank { normalizeKey(label) }
            if (key.isEmpty() || label.isEmpty()) return null
            return StockVariantOption(
                key = key.take(48),
                label = label.take(48),
                sellingPricePaiseOverride = (map["sellingPricePaiseOverride"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                lowStockThresholdOverride = (map["lowStockThresholdOverride"] as? Number)?.toInt()?.coerceIn(-1, 100_000) ?: -1
            )
        }

        fun normalizeKey(label: String): String =
            StableDocId.sanitizeSegment(label.trim().uppercase(Locale.US)).take(48)
    }
}

data class StockItem(
    val id: String = "",
    val schoolId: String,
    val categoryId: String,
    val name: String,
    val unit: String = "pcs",
    val sellingPricePaise: Long = 0L,
    val defaultCostPaise: Long = 0L,
    val lowStockThreshold: Int = 5,
    val trackBySize: Boolean = false,
    val variants: List<StockVariantOption> = emptyList(),
    val feeLinkEnabled: Boolean = false,
    val feeHeadId: String = "",
    val legacyCatalogueItemId: String = "",
    val sku: String = "",
    val description: String = "",
    val active: Boolean = true,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    val sellingPriceRsInt: Int get() = StockMoneyFormat.paiseToWholeRupees(sellingPricePaise)

    fun effectiveSellingPricePaise(variantKey: String = ""): Long {
        if (variantKey.isBlank()) return sellingPricePaise
        val override = variants.firstOrNull { it.key.equals(variantKey, ignoreCase = true) }?.sellingPricePaiseOverride ?: 0L
        return if (override > 0L) override else sellingPricePaise
    }

    fun effectiveLowStockThreshold(variantKey: String = ""): Int {
        if (variantKey.isBlank()) return lowStockThreshold
        val override = variants.firstOrNull { it.key.equals(variantKey, ignoreCase = true) }?.lowStockThresholdOverride ?: -1
        return if (override >= 0) override else lowStockThreshold
    }

    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = buildMap {
        put("schoolId", schoolId)
        put("categoryId", categoryId.trim().take(128))
        put("name", name.trim().take(100))
        put("unit", unit.trim().ifBlank { "pcs" }.take(24))
        put("sellingPricePaise", sellingPricePaise.coerceIn(0L, 100_000_000L))
        put("defaultCostPaise", defaultCostPaise.coerceIn(0L, 100_000_000L))
        put("lowStockThreshold", lowStockThreshold.coerceIn(0, 100_000).toLong())
        put("trackBySize", trackBySize)
        put("variants", variants.take(30).map { it.toMap() })
        put("feeLinkEnabled", feeLinkEnabled)
        put("feeHeadId", feeHeadId.trim().take(128))
        put("legacyCatalogueItemId", legacyCatalogueItemId.trim().take(80))
        put("active", active)
        if (sku.isNotBlank()) put("sku", sku.trim().take(40))
        if (description.isNotBlank()) put("description", description.trim().take(240))
        put("updatedByUid", uid)
        put("updatedByName", editorName.trim().take(120))
        put("clientEditedAtMs", nowMs)
    }

    companion object {
        fun makeDocId(schoolId: String, suffix: String): String =
            "sitm_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(suffix)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StockItem? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val name = (data["name"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || name.isEmpty()) return null
            val rawVariants = data["variants"] as? List<*>
            val parsedVariants = rawVariants?.mapNotNull { StockVariantOption.fromMap(it) }.orEmpty()
            return StockItem(
                id = docId,
                schoolId = schoolId,
                categoryId = (data["categoryId"] as? String)?.trim().orEmpty(),
                name = name,
                unit = (data["unit"] as? String)?.trim()?.ifBlank { "pcs" } ?: "pcs",
                sellingPricePaise = (data["sellingPricePaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                defaultCostPaise = (data["defaultCostPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                lowStockThreshold = (data["lowStockThreshold"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 5,
                trackBySize = (data["trackBySize"] as? Boolean) ?: false,
                variants = parsedVariants,
                feeLinkEnabled = (data["feeLinkEnabled"] as? Boolean) ?: false,
                feeHeadId = (data["feeHeadId"] as? String)?.trim().orEmpty(),
                legacyCatalogueItemId = (data["legacyCatalogueItemId"] as? String)?.trim().orEmpty(),
                sku = (data["sku"] as? String)?.trim().orEmpty(),
                description = (data["description"] as? String)?.trim().orEmpty(),
                active = (data["active"] as? Boolean) ?: true,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class StockSupplier(
    val id: String = "",
    val schoolId: String,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val active: Boolean = true,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "name" to name.trim().take(120),
        "phone" to phone.trim().take(24),
        "notes" to notes.trim().take(300),
        "active" to active,
        "updatedByUid" to uid,
        "updatedByName" to editorName.trim().take(120),
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(schoolId: String, suffix: String): String =
            "ssup_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(suffix)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StockSupplier? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val name = (data["name"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || name.isEmpty()) return null
            return StockSupplier(
                id = docId,
                schoolId = schoolId,
                name = name,
                phone = (data["phone"] as? String)?.trim().orEmpty(),
                notes = (data["notes"] as? String)?.trim().orEmpty(),
                active = (data["active"] as? Boolean) ?: true,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class StockSettings(
    val id: String = "",
    val schoolId: String,
    val allowNegativeStock: Boolean = false,
    val defaultLowStockThreshold: Int = 5,
    val customUnits: List<String> = DEFAULT_UNITS,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "allowNegativeStock" to allowNegativeStock,
        "defaultLowStockThreshold" to defaultLowStockThreshold.coerceIn(0, 10_000).toLong(),
        "customUnits" to customUnits.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(25),
        "updatedByUid" to uid,
        "updatedByName" to editorName.trim().take(120),
        "clientEditedAtMs" to nowMs
    )

    companion object {
        val DEFAULT_UNITS = listOf("pcs", "set", "pair", "pack", "box", "kg", "litre", "dozen")

        fun defaultFor(schoolId: String): StockSettings = StockSettings(
            id = schoolId,
            schoolId = schoolId,
            allowNegativeStock = false,
            defaultLowStockThreshold = 5,
            customUnits = DEFAULT_UNITS
        )

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StockSettings? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty().ifBlank { docId }
            if (schoolId.isEmpty()) return null
            val rawUnits = (data["customUnits"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
                .orEmpty()
            return StockSettings(
                id = docId,
                schoolId = schoolId,
                allowNegativeStock = (data["allowNegativeStock"] as? Boolean) ?: false,
                defaultLowStockThreshold = (data["defaultLowStockThreshold"] as? Number)?.toInt()?.coerceIn(0, 10_000) ?: 5,
                customUnits = if (rawUnits.isEmpty()) DEFAULT_UNITS else rawUnits,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

enum class StockTransferStatus(val wireValue: String, val labelEn: String, val labelHi: String) {
    PENDING("PENDING", "Pending Acceptance", "स्वीकृति लंबित"),
    ACCEPTED("ACCEPTED", "Accepted", "स्वीकृत"),
    CANCELLED("CANCELLED", "Cancelled", "रद्द");

    companion object {
        fun fromRaw(raw: String?): StockTransferStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

data class StockTransferRecord(
    val id: String = "",
    val fromSchoolId: String,
    val toSchoolId: String,
    val itemId: String,
    val itemName: String,
    val variantKey: String = "",
    val quantity: Int,
    val unitCostPaise: Long = 0L,
    val transferGroupId: String,
    val note: String = "",
    val status: StockTransferStatus = StockTransferStatus.PENDING,
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMs: Long = 0L,
    val resolvedByUid: String = "",
    val resolvedByName: String = "",
    val resolvedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toCreateFirestoreMap(uid: String, actorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "fromSchoolId" to fromSchoolId,
        "toSchoolId" to toSchoolId,
        "itemId" to itemId,
        "itemName" to itemName.trim().take(100),
        "variantKey" to variantKey.trim().take(48),
        "quantity" to quantity.coerceIn(1, 100_000).toLong(),
        "unitCostPaise" to unitCostPaise.coerceIn(0L, 100_000_000L),
        "transferGroupId" to transferGroupId.trim().take(128),
        "note" to note.trim().take(300),
        "status" to StockTransferStatus.PENDING.wireValue,
        "createdByUid" to uid,
        "createdByName" to actorName.trim().take(120),
        "createdAtMs" to nowMs,
        "resolvedByUid" to "",
        "resolvedByName" to "",
        "resolvedAtMs" to 0L
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StockTransferRecord? {
            if (data == null) return null
            val fromSchoolId = (data["fromSchoolId"] as? String)?.trim().orEmpty()
            val toSchoolId = (data["toSchoolId"] as? String)?.trim().orEmpty()
            val itemId = (data["itemId"] as? String)?.trim().orEmpty()
            if (fromSchoolId.isEmpty() || toSchoolId.isEmpty() || itemId.isEmpty()) return null
            return StockTransferRecord(
                id = docId,
                fromSchoolId = fromSchoolId,
                toSchoolId = toSchoolId,
                itemId = itemId,
                itemName = (data["itemName"] as? String)?.trim().orEmpty(),
                variantKey = (data["variantKey"] as? String)?.trim().orEmpty(),
                quantity = (data["quantity"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
                unitCostPaise = (data["unitCostPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                transferGroupId = (data["transferGroupId"] as? String)?.trim().orEmpty(),
                note = (data["note"] as? String)?.trim().orEmpty(),
                status = StockTransferStatus.fromRaw(data["status"] as? String),
                createdByUid = (data["createdByUid"] as? String).orEmpty(),
                createdByName = (data["createdByName"] as? String).orEmpty(),
                createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L,
                resolvedByUid = (data["resolvedByUid"] as? String).orEmpty(),
                resolvedByName = (data["resolvedByName"] as? String).orEmpty(),
                resolvedAtMs = (data["resolvedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

/**
 * A due line added to a student's fee account (`StudentFeeOverride.stockDueCharges`)
 * when stock is issued with `StockFeeChargeMode.ADD_TO_FEE_DUES`.
 */
data class StudentStockDueCharge(
    val chargeId: String,
    val itemId: String,
    val itemName: String,
    val variantLabel: String = "",
    val quantity: Int = 1,
    val amountRs: Int = 0,
    val dateIso: String = "",
    val stockTxId: String = ""
) {
    val displayTitle: String
        get() = buildString {
            append(itemName)
            if (variantLabel.isNotBlank()) append(" ($variantLabel)")
            if (quantity > 1) append(" x$quantity")
        }

    fun toMap(): Map<String, Any> = mapOf(
        "chargeId" to chargeId.trim().take(64),
        "itemId" to itemId.trim().take(80),
        "itemName" to itemName.trim().take(100),
        "variantLabel" to variantLabel.trim().take(48),
        "quantity" to quantity.coerceAtLeast(1).toLong(),
        "amountRs" to amountRs.coerceAtLeast(0).toLong(),
        "dateIso" to dateIso.trim().take(16),
        "stockTxId" to stockTxId.trim().take(128)
    )

    companion object {
        fun fromMap(raw: Any?): StudentStockDueCharge? {
            val map = raw as? Map<*, *> ?: return null
            val chargeId = (map["chargeId"] as? String)?.trim().orEmpty()
            val itemName = (map["itemName"] as? String)?.trim().orEmpty()
            if (chargeId.isEmpty() || itemName.isEmpty()) return null
            return StudentStockDueCharge(
                chargeId = chargeId,
                itemId = (map["itemId"] as? String)?.trim().orEmpty(),
                itemName = itemName,
                variantLabel = (map["variantLabel"] as? String)?.trim().orEmpty(),
                quantity = (map["quantity"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
                amountRs = (map["amountRs"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                dateIso = (map["dateIso"] as? String)?.trim().orEmpty(),
                stockTxId = (map["stockTxId"] as? String)?.trim().orEmpty()
            )
        }
    }
}

data class StockVariantBalance(
    val variantKey: String,
    val variantLabel: String,
    val currentQty: Int,
    val lowStockThreshold: Int,
    val isLowStock: Boolean,
    val sellingPricePaise: Long
)

data class StockUnifiedItemSummary(
    val item: StockItem,
    val categoryName: String,
    val isLegacyOnly: Boolean = false,
    val openingStock: Int = 0,
    val totalIn: Int = 0,
    val totalOut: Int = 0,
    val netAdjustments: Int = 0,
    val currentStock: Int = 0,
    val isLowStock: Boolean = false,
    val weightedAvgCostPaise: Long = 0L,
    val valuationCostPaise: Long = 0L,
    val valuationSalePaise: Long = 0L,
    val variantBalances: List<StockVariantBalance> = emptyList()
)

data class StockInLineDraft(
    val itemId: String,
    val itemName: String,
    val variantKey: String = "",
    val variantLabel: String = "",
    val quantity: Int,
    val unitCostPaise: Long
)

data class StockIssueLineDraft(
    val itemId: String,
    val itemName: String,
    val variantKey: String = "",
    val variantLabel: String = "",
    val quantity: Int,
    val unitPricePaise: Long,
    val feeHeadId: String = ""
) {
    val lineTotalPaise: Long get() = quantity.coerceAtLeast(0).toLong() * unitPricePaise.coerceAtLeast(0L)
}

data class StockTakeDraftRow(
    val itemId: String,
    val itemName: String,
    val variantKey: String = "",
    val variantLabel: String = "",
    val systemQty: Int,
    val countedQty: Int
) {
    val varianceDelta: Int get() = countedQty - systemQty
}

data class StockValidationIssue(
    val code: String,
    val messageEn: String,
    val messageHi: String
)

data class StockQuickStartCategoryOption(
    val key: String,
    val nameEn: String,
    val nameHi: String
)
