package com.example.ads

import android.content.Context
import android.graphics.drawable.Drawable
import com.example.domain.AdFormat
import com.example.domain.AdUnitIdsConfig
import com.example.domain.NativeAdPlacementPolicy
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MediaContent
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure display snapshot of a loaded NativeAd (or test fixture in Robolectric)
 * rendered inside a Compose template using Material 3 theme colour roles.
 */
data class NativeAdDisplayAssets(
    val headline: String,
    val body: String? = null,
    val callToAction: String? = null,
    val advertiser: String? = null,
    val iconDrawable: Drawable? = null,
    val mediaContent: MediaContent? = null,
    val hasMediaPlaceholder: Boolean = false
)

fun NativeAd.toDisplayAssets(): NativeAdDisplayAssets = NativeAdDisplayAssets(
    headline = headline.orEmpty(),
    body = body,
    callToAction = callToAction,
    advertiser = advertiser,
    iconDrawable = icon?.drawable,
    mediaContent = mediaContent?.takeIf { it.hasVideoContent() || it.mainImage != null }
)

/**
 * Lifecycle-scoped loader/pool holding up to [NativeAdPlacementPolicy.MAX_ADS_PER_LIST]
 * NativeAd objects for a single browse-only list screen.
 * Strictly destroys every loaded NativeAd when [destroy] is called on dispose.
 */
class NativeAdPool(
    private val context: Context,
    private val unitIds: AdUnitIdsConfig,
    private val listKey: String
) {
    private val _ads = MutableStateFlow<List<NativeAd>>(emptyList())
    val ads: StateFlow<List<NativeAd>> = _ads.asStateFlow()

    private val isLoading = AtomicBoolean(false)
    private val isDestroyed = AtomicBoolean(false)

    fun loadIfNeeded(targetCount: Int, eligible: Boolean, canRequestAds: Boolean) {
        val safeTarget = targetCount.coerceIn(0, NativeAdPlacementPolicy.MAX_ADS_PER_LIST)
        if (isDestroyed.get() || safeTarget == 0) return
        if (!eligible || !canRequestAds || !unitIds.hasNativeUnit) {
            AdDiagnosticsStore.recordHidden(
                format = AdFormat.NATIVE,
                reason = when {
                    !eligible -> "INELIGIBLE"
                    !canRequestAds -> "CONSENT_NOT_GRANTED"
                    else -> "INVALID_UNIT_ID"
                },
                detail = "list=$listKey"
            )
            return
        }
        if (!AdMobController.isAdsRuntimeReady(context, unitIds)) {
            AdDiagnosticsStore.recordHidden(
                format = AdFormat.NATIVE,
                reason = "RUNTIME_NOT_READY",
                detail = "list=$listKey"
            )
            return
        }
        val currentSize = _ads.value.size
        if (currentSize >= safeTarget) return
        if (!isLoading.compareAndSet(false, true)) return

        val remainingToLoad = (safeTarget - currentSize).coerceIn(1, NativeAdPlacementPolicy.MAX_ADS_PER_LIST)
        AdDiagnosticsStore.recordLoading(
            format = AdFormat.NATIVE,
            detail = "list=$listKey count=$remainingToLoad"
        )
        try {
            val loader = AdLoader.Builder(context.applicationContext, unitIds.nativeId)
                .forNativeAd { nativeAd ->
                    if (isDestroyed.get()) {
                        runCatching { nativeAd.destroy() }
                        return@forNativeAd
                    }
                    val updated = (_ads.value + nativeAd).take(NativeAdPlacementPolicy.MAX_ADS_PER_LIST)
                    _ads.value = updated
                    AdDiagnosticsStore.recordLoaded(
                        format = AdFormat.NATIVE,
                        detail = "list=$listKey loaded=${updated.size}"
                    )
                }
                .withAdListener(object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoading.set(false)
                        AdDiagnosticsStore.recordFailed(
                            format = AdFormat.NATIVE,
                            errorCode = error.code,
                            errorMessage = error.message,
                            errorDomain = error.domain,
                            detail = "list=$listKey"
                        )
                    }

                    override fun onAdImpression() {
                        AdDiagnosticsStore.recordImpression(AdFormat.NATIVE, detail = "list=$listKey")
                    }

                    override fun onAdLoaded() {
                        isLoading.set(false)
                    }
                })
                .withNativeAdOptions(
                    NativeAdOptions.Builder()
                        .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                        .build()
                )
                .build()

            loader.loadAds(AdMobRequestFactory.buildZeroPiiAdRequest(), remainingToLoad)
        } catch (t: Throwable) {
            isLoading.set(false)
            AdDiagnosticsStore.recordFailed(
                format = AdFormat.NATIVE,
                errorCode = -1,
                errorMessage = t.message.orEmpty(),
                detail = "list=$listKey"
            )
        }
    }

    fun destroy() {
        if (!isDestroyed.compareAndSet(false, true)) return
        val existing = _ads.value
        _ads.value = emptyList()
        existing.forEach { ad ->
            runCatching { ad.destroy() }
        }
    }
}
