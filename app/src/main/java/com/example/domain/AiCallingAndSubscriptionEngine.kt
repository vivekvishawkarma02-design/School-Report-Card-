package com.example.domain

import kotlin.math.roundToInt

/**
 * AI Calling (Fee Reminder) & Tiered Subscription Pricing Engine.
 * Base Plan: ₹2,000/month for 10–20 calls/day.
 * Extra Slab: +₹1,000/month for each additional slab (+10 calls/day).
 * Zero real dialing happens without owner-configured provider credentials & TRAI DLT consent.
 */
enum class AiCallingProvider(
    val wireValue: String,
    val label: String,
    val approxInrPerMinute: Double,
    val supportsIndicNative: Boolean,
    val notesEn: String,
    val notesHi: String
) {
    SARVAM_AI(
        "SARVAM_AI", "Sarvam AI (Samvaad)", 3.50, true,
        "All-inclusive Indian voice AI stack (11+ languages + telephony).",
        "भारत के लिए सबसे उपयुक्त — 11+ भाषाएँ व टेलीफ़ोनी शामिल।"
    ),
    BOLNA(
        "BOLNA", "Bolna AI", 4.15, true,
        "Multilingual Indic voice agent studio (value/volume rates).",
        "मल्टीलिंगुअल भारतीय वॉइस एजेंट स्टूडियो।"
    ),
    EXOTEL_BYO(
        "EXOTEL_BYO", "Exotel + BYO AI", 1.00, true,
        "Carrier call cost only (~₹0.80–₹1.00/min); AI LLM/TTS billed separately.",
        "केवल कॉल खर्च; AI LLM व आवाज़ का खर्च अलग।"
    ),
    VAPI(
        "VAPI", "Vapi (Global)", 9.00, false,
        "Flexible global orchestrator (~$0.08–$0.13/min incl. component costs).",
        "ग्लोबल ऑर्केस्ट्रेटर; खर्च थोड़ा ज़्यादा।"
    ),
    BLAND_AI(
        "BLAND_AI", "Bland AI (Global)", 12.00, false,
        "Enterprise bundled stack (~$0.12–$0.14/min + carrier fees).",
        "एंटरप्राइज़ स्टैक; भारी मासिक लागत।"
    );

    companion object {
        fun fromWire(raw: String?): AiCallingProvider =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: SARVAM_AI
    }
}

data class AiCallingSubscriptionQuote(
    val extraSlabs: Int,
    val minDailyCalls: Int,
    val maxDailyCalls: Int,
    val monthlyPriceInr: Int
)

data class AiCallingCostEstimate(
    val monthlyCalls: Int,
    val monthlyMinutes: Int,
    val estimatedVendorCostInr: Int,
    val subscriptionPriceInr: Int,
    val isSustainableUnderPlan: Boolean,
    val warningEn: String,
    val warningHi: String
)

object AiCallingAndSubscriptionEngine {

    const val BASE_MONTHLY_PRICE_INR = 2000
    const val BASE_MIN_DAILY_CALLS = 10
    const val BASE_MAX_DAILY_CALLS = 20
    const val EXTRA_SLAB_PRICE_INR = 1000
    const val EXTRA_SLAB_CALLS_PER_DAY = 10

    fun computeSubscriptionQuote(extraSlabs: Int): AiCallingSubscriptionQuote {
        val safeSlabs = extraSlabs.coerceIn(0, 20)
        return AiCallingSubscriptionQuote(
            extraSlabs = safeSlabs,
            minDailyCalls = if (safeSlabs == 0) BASE_MIN_DAILY_CALLS else BASE_MAX_DAILY_CALLS + (safeSlabs - 1) * EXTRA_SLAB_CALLS_PER_DAY + 1,
            maxDailyCalls = BASE_MAX_DAILY_CALLS + safeSlabs * EXTRA_SLAB_CALLS_PER_DAY,
            monthlyPriceInr = BASE_MONTHLY_PRICE_INR + safeSlabs * EXTRA_SLAB_PRICE_INR
        )
    }

    fun estimateMonthlyCost(
        provider: AiCallingProvider,
        dailyCalls: Int,
        avgMinutesPerCall: Double,
        extraSlabs: Int,
        daysPerMonth: Int = 30
    ): AiCallingCostEstimate {
        val quote = computeSubscriptionQuote(extraSlabs)
        val safeDaily = dailyCalls.coerceIn(1, quote.maxDailyCalls)
        val safeMin = avgMinutesPerCall.coerceIn(0.5, 15.0)
        val monthlyCalls = safeDaily * daysPerMonth
        val monthlyMinutes = (monthlyCalls * safeMin).roundToInt()
        val vendorCost = (monthlyMinutes * provider.approxInrPerMinute).roundToInt()
        val sustainable = vendorCost <= quote.monthlyPriceInr
        val warnEn = if (sustainable) {
            "Fits inside ₹${quote.monthlyPriceInr}/mo plan (keep reminders short: 1–2 min)."
        } else {
            "Estimated vendor cost (₹$vendorCost) exceeds ₹${quote.monthlyPriceInr}/mo! Shorten calls to ~1 min or add slabs / use BYOP billing."
        }
        val warnHi = if (sustainable) {
            "यह ₹${quote.monthlyPriceInr}/माह प्लान में सटीक बैठता है (कॉल 1–2 मिनट रखें)।"
        } else {
            "अनुमानित वेंडर खर्च (₹$vendorCost) आपके ₹${quote.monthlyPriceInr}/माह प्लान से अधिक है! कॉल 1 मिनट रखें या अतिरिक्त स्लैब जोड़ें।"
        }
        return AiCallingCostEstimate(
            monthlyCalls = monthlyCalls,
            monthlyMinutes = monthlyMinutes,
            estimatedVendorCostInr = vendorCost,
            subscriptionPriceInr = quote.monthlyPriceInr,
            isSustainableUnderPlan = sustainable,
            warningEn = warnEn,
            warningHi = warnHi
        )
    }

    fun remainingDailyQuota(usedToday: Int, extraSlabs: Int): Int {
        val max = computeSubscriptionQuote(extraSlabs).maxDailyCalls
        return (max - usedToday.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun buildFeeReminderScript(
        schoolName: String,
        studentName: String,
        dueAmountInr: Int,
        dueDateLabel: String,
        isHindi: Boolean
    ): String = if (isHindi) {
        "नमस्ते! मैं $schoolName से स्वचालित सहायक बोल रहा हूँ। $studentName की ₹$dueAmountInr फ़ीस $dueDateLabel तक देय है। कृपया समय पर भुगतान करें या स्कूल कार्यालय से संपर्क करें। धन्यवाद।"
    } else {
        "Hello! This is the automated fee desk assistant from $schoolName. A fee balance of Rs. $dueAmountInr for $studentName is due by $dueDateLabel. Please clear it at your convenience or contact the school office. Thank you."
    }
}
