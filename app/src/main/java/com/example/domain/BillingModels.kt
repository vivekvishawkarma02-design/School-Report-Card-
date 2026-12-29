package com.example.domain

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale
import kotlin.math.roundToInt
import com.example.domain.i18n.suiteUiStr

/**
 * Single Source of Truth for Google Play Billing Set C product & base plan constants.
 * Must stay 1:1 aligned with `functions/src/subscriptionLogic.ts`.
 * Local currency prices are ALWAYS read dynamically from Google Play when loaded.
 */
object BillingConstants {
    const val PRODUCT_VIKAS = "school_plan_vikas"
    const val PRODUCT_UNNATI = "school_plan_unnati"
    const val PRODUCT_SHIKHAR = "school_plan_shikhar"
    const val PRODUCT_ASEEM = "school_plan_aseem"

    /** Legacy pre-N8 product ID kept ONLY for restoring/RTDN migration of existing subscribers. */
    const val LEGACY_PRODUCT_AD_FREE = "school_ad_free"

    /** Kept as alias for [LEGACY_PRODUCT_AD_FREE] in legacy queue/restore fallbacks. */
    const val SUBSCRIPTION_PRODUCT_ID = LEGACY_PRODUCT_AD_FREE

    const val BASE_PLAN_MONTHLY = "monthly"
    const val BASE_PLAN_YEARLY = "yearly"
    const val FUNCTIONS_REGION = "asia-south1"
    const val FN_VERIFY_PURCHASE = "verifyPurchase"
    const val FN_CREATE_REWARDED_NONCE = "createRewardedAdNonce"

    val ALLOWED_BASE_PLANS: Set<String> = setOf(BASE_PLAN_MONTHLY, BASE_PLAN_YEARLY)

    /**
     * Exact 1:1 mapping from Google Play subscription productId to Set C planId.
     * Must match `PRODUCT_ID_TO_PLAN_ID` in `functions/src/subscriptionLogic.ts`.
     */
    val PRODUCT_ID_TO_PLAN_ID: Map<String, String> = linkedMapOf(
        PRODUCT_VIKAS to SchoolPlanTier.VIKAS.id,
        PRODUCT_UNNATI to SchoolPlanTier.UNNATI.id,
        PRODUCT_SHIKHAR to SchoolPlanTier.SHIKHAR.id,
        PRODUCT_ASEEM to SchoolPlanTier.ASEEM.id
    )

    val PLAN_ID_TO_PRODUCT_ID: Map<String, String> = linkedMapOf(
        SchoolPlanTier.VIKAS.id to PRODUCT_VIKAS,
        SchoolPlanTier.UNNATI.id to PRODUCT_UNNATI,
        SchoolPlanTier.SHIKHAR.id to PRODUCT_SHIKHAR,
        SchoolPlanTier.ASEEM.id to PRODUCT_ASEEM
    )

    /** The 4 paid Set C products queried from Google Play for new/upgrade/downgrade purchases. */
    val PAID_SUBSCRIPTION_PRODUCT_IDS: List<String> = listOf(
        PRODUCT_VIKAS,
        PRODUCT_UNNATI,
        PRODUCT_SHIKHAR,
        PRODUCT_ASEEM
    )

    /** All product IDs accepted in restore/RTDN/server verification (Set C + legacy). */
    val ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS: Set<String> =
        PAID_SUBSCRIPTION_PRODUCT_IDS.toSet() + LEGACY_PRODUCT_AD_FREE

    fun tierForProductId(productId: String?): SchoolPlanTier? {
        val clean = productId?.trim()?.lowercase(Locale.US).orEmpty()
        val planId = PRODUCT_ID_TO_PLAN_ID[clean] ?: return null
        return SchoolPlanCatalog.fromId(planId)
    }

    fun productIdForTier(tier: SchoolPlanTier): String? = PLAN_ID_TO_PRODUCT_ID[tier.id]

    fun basePlanIdForCycle(cycle: BillingCycleOption): String = when (cycle) {
        BillingCycleOption.MONTHLY -> BASE_PLAN_MONTHLY
        BillingCycleOption.YEARLY -> BASE_PLAN_YEARLY
    }

    fun cycleForBasePlanId(basePlanId: String?): BillingCycleOption? = when (basePlanId?.trim()?.lowercase(Locale.US)) {
        BASE_PLAN_MONTHLY -> BillingCycleOption.MONTHLY
        BASE_PLAN_YEARLY -> BillingCycleOption.YEARLY
        else -> null
    }

    fun manageSubscriptionUrl(packageName: String, productId: String? = null): String {
        val cleanProduct = productId?.trim().orEmpty()
        return if (cleanProduct.isNotEmpty() && cleanProduct in ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS) {
            "https://play.google.com/store/account/subscriptions?sku=$cleanProduct&package=$packageName"
        } else {
            "https://play.google.com/store/account/subscriptions?package=$packageName"
        }
    }
}

/**
 * Dynamic offer info read directly from Google Play's ProductDetails.
 */
data class PlaySubscriptionPlanOffer(
    val productId: String,
    val basePlanId: String,
    val offerToken: String,
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val priceCurrencyCode: String,
    val billingPeriodIso: String
) {
    val isYearly: Boolean get() = basePlanId == BillingConstants.BASE_PLAN_YEARLY
    val isMonthly: Boolean get() = basePlanId == BillingConstants.BASE_PLAN_MONTHLY
    val planTier: SchoolPlanTier? get() = BillingConstants.tierForProductId(productId)
}

data class TierPlayOffers(
    val tier: SchoolPlanTier,
    val productId: String,
    val monthly: PlaySubscriptionPlanOffer? = null,
    val yearly: PlaySubscriptionPlanOffer? = null
) {
    fun offerFor(cycle: BillingCycleOption): PlaySubscriptionPlanOffer? = when (cycle) {
        BillingCycleOption.MONTHLY -> monthly
        BillingCycleOption.YEARLY -> yearly
    }

    val yearlySavings: YearlySavingsSummary?
        get() = SubscriptionPricingEngine.computeYearlySavings(monthly, yearly)

    val hasAnyOffer: Boolean get() = monthly != null || yearly != null
}

data class PlayOwnedSubscriptionSummary(
    val purchaseToken: String,
    val productId: String,
    val isAutoRenewing: Boolean = false
)

enum class PlanSwitchKind {
    FREE_TIER,
    SAME_PLAN,
    NEW_PURCHASE,
    UPGRADE_IMMEDIATE,
    DOWNGRADE_DEFERRED,
    BLOCKED_OVER_LIMIT
}

data class PlanSwitchEvaluation(
    val kind: PlanSwitchKind,
    val targetTier: SchoolPlanTier,
    val targetCycle: BillingCycleOption,
    val targetProductId: String?,
    val targetBasePlanId: String,
    val requiresReplacement: Boolean,
    val useDeferredReplacement: Boolean
)

data class YearlySavingsSummary(
    val annualSavingsMicros: Long,
    val formattedSavings: String,
    val savingsPercent: Int
)

/**
 * Queued purchase waiting for online server verification (e.g. purchased while offline or network dropped).
 */
data class PendingPurchaseVerification(
    val orgId: String,
    val purchaseToken: String,
    val productId: String = BillingConstants.LEGACY_PRODUCT_AD_FREE,
    val basePlanId: String = "",
    val queuedAtMs: Long = 0L
)

/**
 * Snapshot of Google Play Billing state for the Owner subscription screen.
 */
data class PlayBillingUiSnapshot(
    val isConnected: Boolean = false,
    val isPlayBillingAvailable: Boolean = true,
    val isLoadingProducts: Boolean = false,
    val isVerifyingPurchase: Boolean = false,
    val isPendingPayment: Boolean = false,
    val offersByTier: Map<SchoolPlanTier, TierPlayOffers> = emptyMap(),
    val activeOwnedPurchase: PlayOwnedSubscriptionSummary? = null,
    val hasQueuedOfflineVerification: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    fun offerFor(tier: SchoolPlanTier, cycle: BillingCycleOption): PlaySubscriptionPlanOffer? =
        offersByTier[tier]?.offerFor(cycle)

    val hasAnyLoadedPlayOffers: Boolean
        get() = offersByTier.values.any { it.hasAnyOffer }

    val primaryPaidMonthlyOffer: PlaySubscriptionPlanOffer?
        get() = offersByTier[SchoolPlanTier.VIKAS]?.monthly ?: offersByTier.values.firstNotNullOfOrNull { it.monthly }

    val primaryPaidYearlyOffer: PlaySubscriptionPlanOffer?
        get() = offersByTier[SchoolPlanTier.VIKAS]?.yearly ?: offersByTier.values.firstNotNullOfOrNull { it.yearly }
}

/**
 * Pure domain calculations for Google Play dynamic prices, billing period labels,
 * yearly savings, Set C plan mapping/upgrade/downgrade checks, and date formatting.
 */
object SubscriptionPricingEngine {

    fun resolvePlanFromOffer(offer: PlaySubscriptionPlanOffer): Pair<SchoolPlanTier, BillingCycleOption>? {
        val tier = BillingConstants.tierForProductId(offer.productId) ?: return null
        val cycle = BillingConstants.cycleForBasePlanId(offer.basePlanId) ?: return null
        return tier to cycle
    }

    /**
     * Evaluates selecting [targetTier] + [targetCycle] given the org's current state and active child count.
     * - Downgrade to a plan whose capacity < [activeChildCount] is strictly blocked (`BLOCKED_OVER_LIMIT`).
     * - Free starter tier (`AARAMBH`) never starts a Play Billing flow (`FREE_TIER`).
     * - Upgrade (higher tier or same tier monthly -> yearly) applies immediately (`UPGRADE_IMMEDIATE`).
     * - Downgrade (lower tier or same tier yearly -> monthly, when active children fit) uses Google Play
     *   `DEFERRED` replacement mode (`DOWNGRADE_DEFERRED`).
     */
    fun evaluatePlanSwitch(
        currentTier: SchoolPlanTier,
        currentState: SchoolPlanState,
        currentBasePlanId: String,
        targetTier: SchoolPlanTier,
        targetCycle: BillingCycleOption,
        activeChildCount: Int,
        hasActivePlaySubscription: Boolean
    ): PlanSwitchEvaluation {
        val targetBasePlan = BillingConstants.basePlanIdForCycle(targetCycle)
        val targetProduct = BillingConstants.productIdForTier(targetTier)

        if (targetTier == SchoolPlanTier.AARAMBH) {
            return PlanSwitchEvaluation(
                kind = PlanSwitchKind.FREE_TIER,
                targetTier = targetTier,
                targetCycle = targetCycle,
                targetProductId = null,
                targetBasePlanId = targetBasePlan,
                requiresReplacement = false,
                useDeferredReplacement = false
            )
        }

        val currentCycle = BillingConstants.cycleForBasePlanId(currentBasePlanId)
        val isPaidActiveNow = hasActivePlaySubscription ||
            currentState == SchoolPlanState.ACTIVE_PAID ||
            currentState == SchoolPlanState.EXPIRED_GRACE

        if (isPaidActiveNow &&
            targetTier == currentTier &&
            (currentCycle == null || currentCycle == targetCycle)
        ) {
            return PlanSwitchEvaluation(
                kind = PlanSwitchKind.SAME_PLAN,
                targetTier = targetTier,
                targetCycle = targetCycle,
                targetProductId = targetProduct,
                targetBasePlanId = targetBasePlan,
                requiresReplacement = false,
                useDeferredReplacement = false
            )
        }

        if (activeChildCount > targetTier.maxActiveChildren) {
            return PlanSwitchEvaluation(
                kind = PlanSwitchKind.BLOCKED_OVER_LIMIT,
                targetTier = targetTier,
                targetCycle = targetCycle,
                targetProductId = targetProduct,
                targetBasePlanId = targetBasePlan,
                requiresReplacement = false,
                useDeferredReplacement = false
            )
        }

        if (!isPaidActiveNow || currentTier == SchoolPlanTier.AARAMBH) {
            return PlanSwitchEvaluation(
                kind = PlanSwitchKind.NEW_PURCHASE,
                targetTier = targetTier,
                targetCycle = targetCycle,
                targetProductId = targetProduct,
                targetBasePlanId = targetBasePlan,
                requiresReplacement = false,
                useDeferredReplacement = false
            )
        }

        val isUpgrade = targetTier.ordinal > currentTier.ordinal ||
            (targetTier == currentTier && currentCycle == BillingCycleOption.MONTHLY && targetCycle == BillingCycleOption.YEARLY)

        return if (isUpgrade) {
            PlanSwitchEvaluation(
                kind = PlanSwitchKind.UPGRADE_IMMEDIATE,
                targetTier = targetTier,
                targetCycle = targetCycle,
                targetProductId = targetProduct,
                targetBasePlanId = targetBasePlan,
                requiresReplacement = true,
                useDeferredReplacement = false
            )
        } else {
            PlanSwitchEvaluation(
                kind = PlanSwitchKind.DOWNGRADE_DEFERRED,
                targetTier = targetTier,
                targetCycle = targetCycle,
                targetProductId = targetProduct,
                targetBasePlanId = targetBasePlan,
                requiresReplacement = true,
                useDeferredReplacement = true
            )
        }
    }

    /**
     * Computes exact yearly saving purely from Google Play's dynamic monthly and yearly prices.
     * Returns null if either plan is missing, currencies differ, or yearly is not cheaper than 12× monthly.
     */
    fun computeYearlySavings(
        monthly: PlaySubscriptionPlanOffer?,
        yearly: PlaySubscriptionPlanOffer?,
        locale: Locale = Locale.getDefault()
    ): YearlySavingsSummary? {
        if (monthly == null || yearly == null) return null
        if (monthly.priceAmountMicros <= 0L || yearly.priceAmountMicros <= 0L) return null
        if (!monthly.priceCurrencyCode.equals(yearly.priceCurrencyCode, ignoreCase = true)) return null

        val twelveMonthsMicros = monthly.priceAmountMicros * 12L
        val savingsMicros = twelveMonthsMicros - yearly.priceAmountMicros
        if (savingsMicros <= 0L) return null

        val pct = ((savingsMicros.toDouble() / twelveMonthsMicros.toDouble()) * 100.0).roundToInt().coerceIn(1, 99)
        val formatted = formatCurrencyFromMicros(savingsMicros, yearly.priceCurrencyCode, locale)
        return YearlySavingsSummary(
            annualSavingsMicros = savingsMicros,
            formattedSavings = formatted,
            savingsPercent = pct
        )
    }

    fun formatCurrencyFromMicros(
        amountMicros: Long,
        currencyCode: String,
        locale: Locale = Locale.getDefault()
    ): String {
        val majorAmount = amountMicros / 1_000_000.0
        return try {
            val fmt = NumberFormat.getCurrencyInstance(locale)
            val currency = Currency.getInstance(currencyCode.uppercase(Locale.US))
            fmt.currency = currency
            if (amountMicros % 1_000_000L == 0L) {
                fmt.maximumFractionDigits = 0
                fmt.minimumFractionDigits = 0
            } else {
                fmt.maximumFractionDigits = 2
            }
            fmt.format(majorAmount)
        } catch (_: Throwable) {
            val rounded = if (amountMicros % 1_000_000L == 0L) "${amountMicros / 1_000_000L}" else String.format(Locale.US, "%.2f", majorAmount)
            "$currencyCode $rounded"
        }
    }

    fun formatBillingPeriodLabel(isoPeriod: String, isHindi: Boolean): String = when (isoPeriod.trim().uppercase(Locale.US)) {
        "P1M" -> suiteUiStr(isHindi, "प्रति माह", "per month")
        "P1Y" -> suiteUiStr(isHindi, "प्रति वर्ष", "per year")
        "P3M" -> suiteUiStr(isHindi, "प्रति 3 माह", "per 3 months")
        "P6M" -> suiteUiStr(isHindi, "प्रति 6 माह", "per 6 months")
        "P1W" -> suiteUiStr(isHindi, "प्रति सप्ताह", "per week")
        else -> if (isHindi) "नवीकरणीय अवधि" else isoPeriod.ifBlank { "recurring" }
    }

    fun formatSubscriptionDate(epochMs: Long?, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (epochMs == null || epochMs <= 0L) return ""
        return try {
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
                .withZone(zoneId)
                .format(Instant.ofEpochMilli(epochMs))
        } catch (_: Throwable) {
            ""
        }
    }
}
