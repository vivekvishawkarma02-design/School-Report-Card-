package com.example.billing

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.domain.BillingConstants
import com.example.domain.PlayOwnedSubscriptionSummary
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.SchoolPlanTier
import com.example.domain.TierPlayOffers
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class PlayPurchaseSnapshot(
    val purchaseToken: String,
    val productId: String,
    val obfuscatedAccountId: String?,
    val isAcknowledged: Boolean,
    val isAutoRenewing: Boolean,
    val purchaseState: Int
)

enum class PlayBillingErrorCode {
    BILLING_UNAVAILABLE,
    OFFLINE_OR_SERVICE_UNAVAILABLE,
    DEVELOPER_ERROR,
    ITEM_UNAVAILABLE,
    SERVICE_DISCONNECTED,
    UNKNOWN
}

interface PlayBillingCallbacks {
    fun onConnectionStateChanged(connected: Boolean, billingAvailable: Boolean)
    fun onOffersLoaded(
        offersByTier: Map<SchoolPlanTier, TierPlayOffers>,
        errorCode: PlayBillingErrorCode?,
        sanitizedMessage: String?
    )
    fun onActiveOwnedPurchaseDetected(owned: PlayOwnedSubscriptionSummary?)
    fun onPurchaseCompletedReadyForServer(purchase: PlayPurchaseSnapshot)
    fun onPurchasePending()
    fun onPurchaseCancelled()
    fun onPurchaseFlowError(errorCode: PlayBillingErrorCode, sanitizedMessage: String)
    fun onRestoredPurchasesFound(
        purchases: List<PlayPurchaseSnapshot>,
        errorCode: PlayBillingErrorCode?,
        sanitizedMessage: String?
    )
}

/**
 * Wrapper around Google Play Billing Library 7.x for Set C school subscriptions
 * (`school_plan_vikas`, `school_plan_unnati`, `school_plan_shikhar`, `school_plan_aseem`)
 * plus legacy compatibility for `school_ad_free` during restore/migration.
 *
 * - Queries real localised prices & billing periods for all 4 paid products from Google Play.
 * - Supports upgrade (`WITH_TIME_PRORATION` / `CHARGE_PRORATED_PRICE`) and deferred downgrade (`DEFERRED`).
 * - Links every purchase to the organisation via `setObfuscatedAccountId(orgId)` (zero user PII).
 */
class PlayBillingManager(
    context: Context,
    private val callbacks: PlayBillingCallbacks
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isConnecting = AtomicBoolean(false)
    private var billingClient: BillingClient? = null
    private val cachedProductDetailsById = ConcurrentHashMap<String, ProductDetails>()

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun ensureClient(): BillingClient? {
        billingClient?.let { return it }
        return try {
            val pendingParams = PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
            BillingClient.newBuilder(appContext)
                .setListener(this)
                .enablePendingPurchases(pendingParams)
                .build()
                .also { billingClient = it }
        } catch (_: Throwable) {
            runOnMain { callbacks.onConnectionStateChanged(connected = false, billingAvailable = false) }
            null
        }
    }

    fun connectAndLoadProducts() {
        val client = ensureClient() ?: return
        if (client.isReady) {
            runOnMain { callbacks.onConnectionStateChanged(connected = true, billingAvailable = true) }
            querySubscriptionOffers(client)
            queryOwnedSubscriptionsQuietly(client)
            return
        }
        if (!isConnecting.compareAndSet(false, true)) return
        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    isConnecting.set(false)
                    when (billingResult.responseCode) {
                        BillingClient.BillingResponseCode.OK -> {
                            runOnMain {
                                callbacks.onConnectionStateChanged(connected = true, billingAvailable = true)
                            }
                            querySubscriptionOffers(client)
                            queryOwnedSubscriptionsQuietly(client)
                        }
                        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
                        BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED -> {
                            runOnMain {
                                callbacks.onConnectionStateChanged(connected = false, billingAvailable = false)
                                callbacks.onOffersLoaded(
                                    offersByTier = emptyMap(),
                                    errorCode = PlayBillingErrorCode.BILLING_UNAVAILABLE,
                                    sanitizedMessage = mapBillingError(billingResult).second
                                )
                            }
                        }
                        else -> {
                            val (code, msg) = mapBillingError(billingResult)
                            runOnMain {
                                callbacks.onConnectionStateChanged(connected = false, billingAvailable = true)
                                callbacks.onOffersLoaded(
                                    offersByTier = emptyMap(),
                                    errorCode = code,
                                    sanitizedMessage = msg
                                )
                            }
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    isConnecting.set(false)
                    runOnMain {
                        callbacks.onConnectionStateChanged(connected = false, billingAvailable = true)
                        callbacks.onPurchaseFlowError(
                            PlayBillingErrorCode.SERVICE_DISCONNECTED,
                            "Google Play connection was interrupted. Please try again."
                        )
                    }
                }
            })
        } catch (_: Throwable) {
            isConnecting.set(false)
            runOnMain {
                callbacks.onConnectionStateChanged(connected = false, billingAvailable = false)
            }
        }
    }

    private fun querySubscriptionOffers(client: BillingClient) {
        try {
            val products = BillingConstants.PAID_SUBSCRIPTION_PRODUCT_IDS.map { productId ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(productId)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            }
            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(products)
                .build()

            client.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    val (code, msg) = mapBillingError(billingResult)
                    runOnMain {
                        callbacks.onOffersLoaded(
                            offersByTier = emptyMap(),
                            errorCode = code,
                            sanitizedMessage = msg
                        )
                    }
                    return@queryProductDetailsAsync
                }

                val nextMap = linkedMapOf<SchoolPlanTier, TierPlayOffers>()
                productDetailsList.forEach { details ->
                    val pid = details.productId
                    val tier = BillingConstants.tierForProductId(pid) ?: return@forEach
                    cachedProductDetailsById[pid] = details
                    val offers = details.subscriptionOfferDetails.orEmpty()
                    val monthly = extractBasePlanOffer(details, offers, BillingConstants.BASE_PLAN_MONTHLY)
                    val yearly = extractBasePlanOffer(details, offers, BillingConstants.BASE_PLAN_YEARLY)
                    nextMap[tier] = TierPlayOffers(
                        tier = tier,
                        productId = pid,
                        monthly = monthly,
                        yearly = yearly
                    )
                }

                runOnMain {
                    callbacks.onOffersLoaded(
                        offersByTier = nextMap,
                        errorCode = null,
                        sanitizedMessage = null
                    )
                }
            }
        } catch (_: Throwable) {
            runOnMain {
                callbacks.onOffersLoaded(
                    offersByTier = emptyMap(),
                    errorCode = PlayBillingErrorCode.UNKNOWN,
                    sanitizedMessage = "Could not load plans from Google Play right now."
                )
            }
        }
    }

    private fun queryOwnedSubscriptionsQuietly(client: BillingClient) {
        try {
            if (!client.isReady) return
            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
            client.queryPurchasesAsync(params) { billingResult, purchases ->
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
                val activeOwned = purchases
                    .filter { purchase ->
                        purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                            purchase.products.any { it in BillingConstants.ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS }
                    }
                    .firstOrNull()
                val summary = activeOwned?.let { purchase ->
                    val pid = purchase.products.firstOrNull {
                        it in BillingConstants.ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS
                    }.orEmpty()
                    PlayOwnedSubscriptionSummary(
                        purchaseToken = purchase.purchaseToken,
                        productId = pid,
                        isAutoRenewing = purchase.isAutoRenewing
                    )
                }
                runOnMain { callbacks.onActiveOwnedPurchaseDetected(summary) }
            }
        } catch (_: Throwable) {
            // Non-blocking detection only
        }
    }

    private fun extractBasePlanOffer(
        productDetails: ProductDetails,
        offers: List<ProductDetails.SubscriptionOfferDetails>,
        basePlanId: String
    ): PlaySubscriptionPlanOffer? {
        val matching = offers.filter { it.basePlanId == basePlanId }
        val selected = matching.firstOrNull { it.offerId == null } ?: matching.firstOrNull() ?: return null
        val phases = selected.pricingPhases.pricingPhaseList
        val recurringPhase = phases.lastOrNull { it.priceAmountMicros > 0L } ?: phases.lastOrNull() ?: return null
        return PlaySubscriptionPlanOffer(
            productId = productDetails.productId,
            basePlanId = basePlanId,
            offerToken = selected.offerToken,
            formattedPrice = recurringPhase.formattedPrice,
            priceAmountMicros = recurringPhase.priceAmountMicros,
            priceCurrencyCode = recurringPhase.priceCurrencyCode,
            billingPeriodIso = recurringPhase.billingPeriod
        )
    }

    /**
     * Launches Google Play Billing sheet for the selected Set C plan offer.
     * Caller MUST verify active OWNER role & active-child limit fit before invoking.
     */
    fun launchSubscriptionPurchase(
        activity: Activity?,
        orgId: String,
        offer: PlaySubscriptionPlanOffer,
        oldPurchaseToken: String? = null,
        useDeferredReplacement: Boolean = false,
        sameBillingPeriod: Boolean = true
    ): Boolean {
        if (activity == null || orgId.isBlank()) {
            runOnMain {
                callbacks.onPurchaseFlowError(
                    PlayBillingErrorCode.UNKNOWN,
                    "Could not open Google Play purchase window."
                )
            }
            return false
        }
        val client = ensureClient()
        val details = cachedProductDetailsById[offer.productId]
        if (client == null || !client.isReady || details == null) {
            connectAndLoadProducts()
            runOnMain {
                callbacks.onPurchaseFlowError(
                    PlayBillingErrorCode.OFFLINE_OR_SERVICE_UNAVAILABLE,
                    "Connecting to Google Play. Please try again in a moment."
                )
            }
            return false
        }

        return try {
            val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .setOfferToken(offer.offerToken)
                .build()
            val cleanOrg = orgId.take(64)
            val flowBuilder = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(productDetailsParams))
                .setObfuscatedAccountId(cleanOrg)
                .setObfuscatedProfileId("org_${orgId.take(60)}")

            val cleanOldToken = oldPurchaseToken?.trim().orEmpty()
            if (cleanOldToken.isNotEmpty()) {
                val replacementMode = when {
                    useDeferredReplacement ->
                        BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.DEFERRED
                    sameBillingPeriod ->
                        BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.CHARGE_PRORATED_PRICE
                    else ->
                        BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
                }
                val updateParams = BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                    .setOldPurchaseToken(cleanOldToken)
                    .setSubscriptionReplacementMode(replacementMode)
                    .build()
                flowBuilder.setSubscriptionUpdateParams(updateParams)
            }

            com.example.util.AppLockController.notifyGlobalOverlaySheetLaunched("play_billing_purchase_sheet")
            val result = client.launchBillingFlow(activity, flowBuilder.build())
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                when (result.responseCode) {
                    BillingClient.BillingResponseCode.USER_CANCELED ->
                        runOnMain { callbacks.onPurchaseCancelled() }
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED ->
                        queryActivePurchasesForRestore()
                    else -> {
                        val (code, msg) = mapBillingError(result)
                        runOnMain { callbacks.onPurchaseFlowError(code, msg) }
                    }
                }
                false
            } else {
                true
            }
        } catch (t: Throwable) {
            com.example.util.CrashReporter.recordNonFatal(t, "play_billing_launch_flow")
            runOnMain {
                callbacks.onPurchaseFlowError(
                    PlayBillingErrorCode.UNKNOWN,
                    "Google Play purchase could not be started."
                )
            }
            false
        }
    }

    fun queryActivePurchasesForRestore() {
        val client = ensureClient()
        if (client == null) {
            runOnMain {
                callbacks.onRestoredPurchasesFound(
                    emptyList(),
                    PlayBillingErrorCode.BILLING_UNAVAILABLE,
                    "Google Play Billing is not available on this device."
                )
            }
            return
        }
        if (!client.isReady) {
            connectAndLoadProducts()
            runOnMain {
                callbacks.onRestoredPurchasesFound(
                    emptyList(),
                    PlayBillingErrorCode.OFFLINE_OR_SERVICE_UNAVAILABLE,
                    "Connecting to Google Play. Please tap Restore again in a moment."
                )
            }
            return
        }
        try {
            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
            client.queryPurchasesAsync(params) { billingResult, purchases ->
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    val (code, msg) = mapBillingError(billingResult)
                    runOnMain {
                        callbacks.onRestoredPurchasesFound(emptyList(), code, msg)
                    }
                    return@queryPurchasesAsync
                }
                val matching = purchases
                    .filter { purchase ->
                        purchase.products.any { it in BillingConstants.ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS }
                    }
                    .map { it.toSnapshot() }
                runOnMain {
                    callbacks.onRestoredPurchasesFound(matching, null, null)
                }
            }
        } catch (_: Throwable) {
            runOnMain {
                callbacks.onRestoredPurchasesFound(
                    emptyList(),
                    PlayBillingErrorCode.UNKNOWN,
                    "Could not check Google Play purchases."
                )
            }
        }
    }

    /**
     * Client-side acknowledgement backup invoked ONLY AFTER the server verifies the purchase.
     * The Cloud Function also acknowledges purchases directly via Google Play Developer API.
     */
    fun acknowledgePurchaseIfNeeded(purchaseToken: String) {
        val client = billingClient ?: return
        if (!client.isReady || purchaseToken.isBlank()) return
        try {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchaseToken)
                .build()
            client.acknowledgePurchase(params) { _ ->
                // Best-effort backup; server-side acknowledgement is authoritative.
            }
        } catch (_: Throwable) {
            // Never crash on backup acknowledge
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val matching = purchases.orEmpty().filter { purchase ->
                    purchase.products.any { it in BillingConstants.ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS }
                }
                matching.forEach { purchase ->
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED -> {
                            runOnMain {
                                callbacks.onPurchaseCompletedReadyForServer(purchase.toSnapshot())
                            }
                        }
                        Purchase.PurchaseState.PENDING -> {
                            runOnMain { callbacks.onPurchasePending() }
                        }
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                runOnMain { callbacks.onPurchaseCancelled() }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryActivePurchasesForRestore()
            }
            else -> {
                val (code, msg) = mapBillingError(billingResult)
                runOnMain { callbacks.onPurchaseFlowError(code, msg) }
            }
        }
    }

    fun destroy() {
        try {
            billingClient?.endConnection()
        } catch (_: Throwable) {
        }
        billingClient = null
        cachedProductDetailsById.clear()
    }

    private fun Purchase.toSnapshot(): PlayPurchaseSnapshot {
        val matchedProduct = products.firstOrNull {
            it in BillingConstants.ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS
        } ?: BillingConstants.LEGACY_PRODUCT_AD_FREE
        return PlayPurchaseSnapshot(
            purchaseToken = purchaseToken,
            productId = matchedProduct,
            obfuscatedAccountId = accountIdentifiers?.obfuscatedAccountId,
            isAcknowledged = isAcknowledged,
            isAutoRenewing = isAutoRenewing,
            purchaseState = purchaseState
        )
    }

    private fun mapBillingError(result: BillingResult): Pair<PlayBillingErrorCode, String> = when (result.responseCode) {
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
        BillingClient.BillingResponseCode.NETWORK_ERROR ->
            PlayBillingErrorCode.OFFLINE_OR_SERVICE_UNAVAILABLE to
                "No internet connection or Google Play is temporarily unavailable."
        BillingClient.BillingResponseCode.SERVICE_DISCONNECTED ->
            PlayBillingErrorCode.SERVICE_DISCONNECTED to
                "Google Play connection was interrupted. Please try again."
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
        BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED ->
            PlayBillingErrorCode.BILLING_UNAVAILABLE to
                "Google Play Billing is not available on this device or account."
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE ->
            PlayBillingErrorCode.ITEM_UNAVAILABLE to
                "Subscription plan is not yet active in Google Play Console."
        BillingClient.BillingResponseCode.DEVELOPER_ERROR ->
            PlayBillingErrorCode.DEVELOPER_ERROR to
                "Google Play setup is incomplete or could not switch plans right now."
        else ->
            PlayBillingErrorCode.UNKNOWN to
                "Could not complete Google Play request (code ${result.responseCode})."
    }

    companion object {
        fun openPlayManageSubscriptions(context: Context, productId: String? = null): Boolean {
            return try {
                val uri = Uri.parse(BillingConstants.manageSubscriptionUrl(context.packageName, productId))
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }
}
