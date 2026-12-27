package com.example.domain

/**
 * Customizable multi-template design settings for Fee Demand Slips, Digital Fee Cards,
 * and Fee Receipts across School and Coaching environments.
 */
enum class FeeCardTemplate(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val descEn: String,
    val descHi: String
) {
    CLASSIC_CHALLAN(
        wireValue = "CLASSIC_CHALLAN",
        labelEn = "Classic Challan",
        labelHi = "क्लासिक चालान",
        descEn = "Traditional bordered ledger box with itemized heads and accountant line.",
        descHi = "पारंपरिक बॉर्डर वाला चालान और विस्तृत शुल्क मद तालिका।"
    ),
    MODERN_BAND(
        wireValue = "MODERN_BAND",
        labelEn = "Modern Accent Band",
        labelHi = "मॉडर्न बैंड कार्ड",
        descEn = "Tinted header banner with highlighted payable summary bar.",
        descHi = "आकर्षक हेडर पट्टी और स्पष्ट कुल देय बॉक्स डिज़ाइन।"
    ),
    COMPACT_MINIMAL(
        wireValue = "COMPACT_MINIMAL",
        labelEn = "Minimal Ink-Saver",
        labelHi = "मिनिमल (कम स्याही)",
        descEn = "Ultra-clean monochrome outline optimized for fast thermal/laser printing.",
        descHi = "तेज़ प्रिंटिंग और कम स्याही वाला साफ़ लेआउट।"
    ),
    DIGITAL_GATEWAY_CARD(
        wireValue = "DIGITAL_GATEWAY_CARD",
        labelEn = "Digital QR & Online Ready",
        labelHi = "डिजिटल QR व ऑनलाइन रेडी",
        descEn = "Highlights UPI scan-to-pay block, verification code, and instant receipt badge.",
        descHi = "स्कैन-टू-पे UPI QR और ऑनलाइन सत्यापन बैज के साथ।"
    );

    companion object {
        fun fromWire(raw: String?): FeeCardTemplate =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC_CHALLAN
    }
}

enum class FeeSlipAccentPreset(
    val wireValue: String,
    val labelEn: String,
    val colorRgb: Triple<Int, Int, Int>,
    val tintRgb: Triple<Int, Int, Int>
) {
    ROYAL_BLUE("ROYAL_BLUE", "Royal Blue", Triple(30, 58, 95), Triple(230, 238, 248)),
    EMERALD_TEAL("EMERALD_TEAL", "Emerald Teal", Triple(15, 118, 110), Triple(228, 246, 244)),
    MAROON_CLASSIC("MAROON_CLASSIC", "Classic Maroon", Triple(127, 29, 29), Triple(252, 238, 238)),
    SLATE_DARK("SLATE_DARK", "Slate Charcoal", Triple(51, 65, 85), Triple(241, 245, 249));

    companion object {
        fun fromWire(raw: String?): FeeSlipAccentPreset =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ROYAL_BLUE
    }
}

data class FeeSlipDesignSettings(
    val template: FeeCardTemplate = FeeCardTemplate.MODERN_BAND,
    val accentPreset: FeeSlipAccentPreset = FeeSlipAccentPreset.ROYAL_BLUE,
    val showLateFineBreakdown: Boolean = true,
    val showPendingMonthsBadge: Boolean = true,
    val showUpiQrOnSlip: Boolean = true,
    val showOnlineGatewayBadge: Boolean = true,
    val showVerifyCode: Boolean = true,
    val customHeaderTitle: String = "",
    val customFooterNote: String = ""
)
