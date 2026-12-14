package com.example.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.ads.AdDiagnosticsStore
import com.example.ads.AdMobController
import com.example.ads.AdMobRequestFactory
import com.example.ads.findActivityOrNull
import com.example.domain.AdBannerRetryPolicy
import com.example.domain.AdEligibilityResult
import com.example.domain.AdFormat
import com.example.domain.AdUnitIdsConfig
import com.example.domain.DebugSubscriptionSimulation
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.RewardedLadderEngine
import com.example.domain.RewardedOfferBlockReason
import com.example.domain.RewardedOfferStatus
import com.example.domain.SubscriptionPricingEngine
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.delay

/**
 * Shared layout dimensions for the FRAMELESS adaptive banner slot.
 * - Matches floating pill left/right margins (16.dp, 12.dp on <360.dp) with ZERO inner horizontal padding,
 *   ZERO background fill, and ZERO border/frame around the creative.
 * - Only a 14.dp rounded clip of the creative itself is applied.
 * - Plain transparent 12.dp top spacing sits OUTSIDE above the creative for Google's "Test Ad" badge.
 * - Height is computed dynamically from AdMob's `adSize.getHeightInPixels(context)` (50.dp default until known).
 * - Collapses completely to 0.dp when failed, not ready, consent missing, ineligible, offline, or IME open.
 */
val ADAPTIVE_BANNER_HORIZONTAL_MARGIN = 16.dp
val ADAPTIVE_BANNER_HORIZONTAL_MARGIN_COMPACT = 12.dp
val ADAPTIVE_BANNER_CORNER_RADIUS = 14.dp
val ADAPTIVE_BANNER_INNER_HORIZONTAL_PADDING = 0.dp
val ADAPTIVE_BANNER_INNER_TOP_MARGIN = 0.dp
val ADAPTIVE_BANNER_INNER_BOTTOM_PADDING = 0.dp
val ADAPTIVE_BANNER_DEFAULT_HEIGHT = 50.dp
val ADAPTIVE_BANNER_AD_CONTENT_HEIGHT = ADAPTIVE_BANNER_DEFAULT_HEIGHT
val ADAPTIVE_BANNER_RESERVED_HEIGHT = ADAPTIVE_BANNER_DEFAULT_HEIGHT
val ADAPTIVE_BANNER_TOP_MARGIN = 12.dp
val ADAPTIVE_BANNER_BAR_GAP = 4.dp

val AdBannerHorizontalMarginDpKey = SemanticsPropertyKey<Float>("AdBannerHorizontalMarginDp")
val AdBannerInnerTopMarginDpKey = SemanticsPropertyKey<Float>("AdBannerInnerTopMarginDp")
val AdBannerOuterTopMarginDpKey = SemanticsPropertyKey<Float>("AdBannerOuterTopMarginDp")
val AdBannerInnerHorizontalPaddingDpKey = SemanticsPropertyKey<Float>("AdBannerInnerHorizontalPaddingDp")
val AdBannerCornerRadiusDpKey = SemanticsPropertyKey<Float>("AdBannerCornerRadiusDp")
val AdBannerBarGapDpKey = SemanticsPropertyKey<Float>("AdBannerBarGapDp")
val AdBannerFramelessKey = SemanticsPropertyKey<Boolean>("AdBannerFrameless")
val AdBannerComputedHeightDpKey = SemanticsPropertyKey<Float>("AdBannerComputedHeightDp")

/**
 * Pure visibility check shared between [AdaptiveAdBannerSlot] and [WorkspaceShellScaffold] so the
 * host knows whether the banner band is currently occupying space below the scroll viewport.
 */
fun isAdaptiveBannerSlotVisible(
    eligibility: AdEligibilityResult,
    bannerUnitId: String,
    imeVisible: Boolean
): Boolean = eligibility.allowed &&
    AdUnitIdsConfig.isValidAdUnitId(bannerUnitId) &&
    !imeVisible

@Composable
fun AdaptiveAdBannerSlot(
    eligibility: AdEligibilityResult,
    canRequestAds: Boolean,
    bannerUnitId: String,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    useTestPlaceholderInRobolectric: Boolean = false,
    isOnline: Boolean = true,
    routeLabel: String = "",
    forceRuntimeReadyForTest: Boolean? = null,
    simulateLoadFailedForTest: Boolean = false,
    adSizeHeightOverrideDp: Int? = null,
    refreshIntervalSeconds: Int = AdBannerRetryPolicy.DEFAULT_REFRESH_SECONDS,
    onAutoRefreshTickForTest: (() -> Unit)? = null,
    onSlotVisibilityChanged: (Boolean) -> Unit = {}
) {
    val density = LocalDensity.current
    val imeVisible = com.example.ui.designsystem.LocalImeVisibleOverride.current
        ?: (WindowInsets.ime.getBottom(density) > 0)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val runtimeReady = forceRuntimeReadyForTest ?: if (useTestPlaceholderInRobolectric) {
        true
    } else {
        remember(context, bannerUnitId) {
            AdMobController.isPlayServicesAvailable(context)
        }
    }

    val policyVisible = isAdaptiveBannerSlotVisible(eligibility, bannerUnitId, imeVisible)
    if (!policyVisible) {
        LaunchedEffect(eligibility.reason, bannerUnitId, imeVisible, routeLabel) {
            val reason = when {
                imeVisible -> "IME_VISIBLE"
                !AdUnitIdsConfig.isValidAdUnitId(bannerUnitId) -> "INVALID_UNIT_ID"
                else -> eligibility.reason.name
            }
            AdDiagnosticsStore.recordHidden(
                format = AdFormat.BANNER,
                reason = reason,
                detail = "route=$routeLabel consent=$canRequestAds runtime=$runtimeReady online=$isOnline"
            )
            onSlotVisibilityChanged(false)
        }
        return
    }

    var loadFailed by remember(bannerUnitId, routeLabel) { mutableStateOf(simulateLoadFailedForTest) }
    var consecutiveFailures by remember(bannerUnitId, routeLabel) { mutableIntStateOf(0) }
    var retryEpoch by remember(bannerUnitId, routeLabel) { mutableIntStateOf(0) }
    var lastRequestAtMs by remember(bannerUnitId, routeLabel) { mutableLongStateOf(0L) }
    var measuredLoadedHeightDp by remember(bannerUnitId, routeLabel) { mutableIntStateOf(0) }
    var didRemeasureAfterLoad by remember(bannerUnitId, routeLabel) { mutableStateOf(false) }

    LaunchedEffect(simulateLoadFailedForTest) {
        loadFailed = simulateLoadFailedForTest
    }

    // Backoff retry loop (30s, 60s, 120s, max 5 tries per screen visit) — never tight-loops
    LaunchedEffect(loadFailed, consecutiveFailures, isOnline, canRequestAds, runtimeReady) {
        if (!useTestPlaceholderInRobolectric && loadFailed && isOnline) {
            val delayMs = AdBannerRetryPolicy.nextRetryDelayMs(consecutiveFailures)
            if (delayMs != null) {
                AdDiagnosticsStore.logEvent(
                    AdFormat.BANNER,
                    "RETRY_SCHEDULED attempt=${consecutiveFailures + 1} delayMs=$delayMs route=$routeLabel"
                )
                delay(delayMs)
                if (!canRequestAds) {
                    AdMobController.gatherConsentAndInitializeIfAllowed(
                        activity = context.findActivityOrNull(),
                        isOnline = true
                    )
                }
                lastRequestAtMs = System.currentTimeMillis()
                loadFailed = false
                retryEpoch += 1
            }
        }
    }

    // Connectivity-restored retry (respecting >= 60s refresh rule)
    var wasOffline by remember { mutableStateOf(!isOnline) }
    LaunchedEffect(isOnline) {
        if (!useTestPlaceholderInRobolectric && isOnline && wasOffline) {
            wasOffline = false
            if (!canRequestAds) {
                AdMobController.gatherConsentAndInitializeIfAllowed(
                    activity = context.findActivityOrNull(),
                    isOnline = true
                )
            }
            if (loadFailed && AdBannerRetryPolicy.canTriggerManualRetry(lastRequestAtMs, System.currentTimeMillis())) {
                consecutiveFailures = 0
                lastRequestAtMs = System.currentTimeMillis()
                loadFailed = false
                retryEpoch += 1
            }
        } else if (!isOnline) {
            wasOffline = true
        }
    }

    // Complete 0.dp collapse when not ready, consent not obtained, or load failed (no empty card, no gap!)
    val canRenderBanner = if (useTestPlaceholderInRobolectric) {
        runtimeReady && canRequestAds && !loadFailed
    } else {
        runtimeReady && canRequestAds && !loadFailed
    }

    LaunchedEffect(canRenderBanner, runtimeReady, canRequestAds, loadFailed, routeLabel) {
        onSlotVisibilityChanged(canRenderBanner)
        if (!canRenderBanner) {
            val hiddenReason = when {
                !runtimeReady -> "RUNTIME_NOT_READY"
                !canRequestAds -> "CONSENT_NOT_GRANTED"
                loadFailed -> "LOAD_FAILED_COLLAPSED"
                else -> "HIDDEN"
            }
            if (!loadFailed) {
                AdDiagnosticsStore.recordHidden(
                    format = AdFormat.BANNER,
                    reason = hiddenReason,
                    detail = "route=$routeLabel online=$isOnline"
                )
            }
        } else {
            AdDiagnosticsStore.recordEligible(
                format = AdFormat.BANNER,
                detail = "route=$routeLabel consent=$canRequestAds runtime=$runtimeReady"
            )
        }
    }

    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    // Lifecycle resume/pause tracking + retry when collapsed due to failure (respects >= 60s refresh rule)
    DisposableEffect(lifecycleOwner, isOnline, useTestPlaceholderInRobolectric) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumed = true
                    if (!useTestPlaceholderInRobolectric && isOnline) {
                        if (!canRequestAds) {
                            AdMobController.gatherConsentAndInitializeIfAllowed(
                                activity = context.findActivityOrNull(),
                                isOnline = true
                            )
                        }
                        if (loadFailed && AdBannerRetryPolicy.canTriggerManualRetry(lastRequestAtMs, System.currentTimeMillis())) {
                            consecutiveFailures = 0
                            lastRequestAtMs = System.currentTimeMillis()
                            loadFailed = false
                            retryEpoch += 1
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!canRenderBanner) {
        return
    }

    val floatingClearance = com.example.ui.designsystem.LocalFloatingBottomBarClearance.current
    val inEdgeToEdgeShell = com.example.ui.designsystem.LocalInEdgeToEdgeShell.current
    val navBottomInset = with(density) {
        WindowInsets.navigationBars
            .only(WindowInsetsSides.Bottom)
            .union(WindowInsets.systemGestures.only(WindowInsetsSides.Bottom))
            .getBottom(this)
            .toDp()
    }
    // Floating pill's visual top edge sits at measuredPillHeight + FloatingBottomMargin (10dp) + navBottomInset.
    // Placing the creative's bottom edge at pillTopFromBottom + ADAPTIVE_BANNER_BAR_GAP (4dp) keeps a crisp 4dp gap.
    val measuredPillTopFromBottom = com.example.ui.designsystem.LocalFloatingBottomBarTopFromBottom.current
    val pillTopFromBottom = if (measuredPillTopFromBottom > 0.dp) {
        measuredPillTopFromBottom
    } else {
        com.example.ui.designsystem.GlassBottomBarDefaults.BarMaxHeight +
            com.example.ui.designsystem.GlassBottomBarDefaults.FloatingBottomMargin +
            navBottomInset
    }
    val bottomClearance = when {
        floatingClearance > 0.dp -> pillTopFromBottom + ADAPTIVE_BANNER_BAR_GAP
        inEdgeToEdgeShell -> navBottomInset + ADAPTIVE_BANNER_BAR_GAP
        else -> 0.dp
    }

    val bannerShape = RoundedCornerShape(ADAPTIVE_BANNER_CORNER_RADIUS)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val resolvedHorizontalMargin =
            com.example.ui.designsystem.GlassBottomBarDefaults.resolveHorizontalMargin(maxWidth)
        val rawSlotWidthDp = (maxWidth - resolvedHorizontalMargin * 2).value.toInt().coerceAtLeast(1)

        // Recreate AdView ONLY when width changes meaningfully (> 8dp)
        var stableSlotWidthDp by remember(bannerUnitId) { mutableIntStateOf(rawSlotWidthDp) }
        val resolvedWidthDp = AdBannerRetryPolicy.resolveStableAdViewWidth(stableSlotWidthDp, rawSlotWidthDp)
        if (resolvedWidthDp != stableSlotWidthDp) {
            stableSlotWidthDp = resolvedWidthDp
        }

        // Compute AdSize FIRST from the REAL available slot width (zero inner padding),
        // then size the container from adSize.getHeightInPixels(context) -> dp (default 50dp while unknown).
        val computedAdSize = remember(context, stableSlotWidthDp) {
            AdMobController.adaptiveBannerSize(context, stableSlotWidthDp)
        }
        val computedAdHeightDp = adSizeHeightOverrideDp ?: remember(context, computedAdSize) {
            AdMobController.adaptiveBannerHeightDp(context, computedAdSize)
        }
        val effectiveHeightDp = (if (measuredLoadedHeightDp > 0) measuredLoadedHeightDp else computedAdHeightDp)
            .coerceAtLeast(AdBannerRetryPolicy.DEFAULT_BANNER_HEIGHT_DP)
            .dp

        // FRAMELESS container: NO background fill, NO border, NO inner horizontal padding.
        // Plain transparent >= 12.dp top spacing sits OUTSIDE above the creative for Google's "Test Ad" badge.
        // Only a 14.dp rounded clip of the creative itself is applied.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = resolvedHorizontalMargin,
                    end = resolvedHorizontalMargin,
                    top = ADAPTIVE_BANNER_TOP_MARGIN,
                    bottom = bottomClearance
                )
                .height(effectiveHeightDp)
                .clip(bannerShape)
                .clipToBounds()
                .semantics {
                    this[AdBannerHorizontalMarginDpKey] = resolvedHorizontalMargin.value
                    this[AdBannerInnerTopMarginDpKey] = ADAPTIVE_BANNER_INNER_TOP_MARGIN.value
                    this[AdBannerOuterTopMarginDpKey] = ADAPTIVE_BANNER_TOP_MARGIN.value
                    this[AdBannerInnerHorizontalPaddingDpKey] = ADAPTIVE_BANNER_INNER_HORIZONTAL_PADDING.value
                    this[AdBannerCornerRadiusDpKey] = ADAPTIVE_BANNER_CORNER_RADIUS.value
                    this[AdBannerBarGapDpKey] = ADAPTIVE_BANNER_BAR_GAP.value
                    this[AdBannerFramelessKey] = true
                    this[AdBannerComputedHeightDpKey] = effectiveHeightDp.value
                }
                .testTag("${testTagPrefix}_banner_slot"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("${testTagPrefix}_banner_ad_host"),
                contentAlignment = Alignment.Center
            ) {
                if (useTestPlaceholderInRobolectric) {
                    if (onAutoRefreshTickForTest != null) {
                        val clampedRefreshSec = remember(refreshIntervalSeconds) {
                            AdBannerRetryPolicy.clampRefreshSeconds(refreshIntervalSeconds)
                        }
                        LaunchedEffect(
                            isLifecycleResumed,
                            isOnline,
                            canRequestAds,
                            loadFailed,
                            clampedRefreshSec,
                            routeLabel
                        ) {
                            val canLoop = AdBannerRetryPolicy.shouldAutoRefreshBanner(
                                isVisible = canRenderBanner,
                                isLifecycleResumed = isLifecycleResumed,
                                isOnline = isOnline,
                                canRequestAds = canRequestAds,
                                loadFailed = loadFailed
                            )
                            if (canLoop) {
                                val refreshDelayMs = AdBannerRetryPolicy.refreshIntervalMs(clampedRefreshSec)
                                while (true) {
                                    delay(refreshDelayMs)
                                    lastRequestAtMs = System.currentTimeMillis()
                                    onAutoRefreshTickForTest.invoke()
                                }
                            }
                        }
                    }
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("${testTagPrefix}_banner_reserved_space")
                    )
                } else {
                    val adView = remember(context, bannerUnitId, stableSlotWidthDp, retryEpoch) {
                        try {
                            lastRequestAtMs = System.currentTimeMillis()
                            AdDiagnosticsStore.recordLoading(
                                format = AdFormat.BANNER,
                                widthDp = stableSlotWidthDp,
                                heightDp = computedAdHeightDp,
                                detail = "route=$routeLabel adSize=${computedAdSize.width}x${computedAdHeightDp}dp container=${stableSlotWidthDp}x${effectiveHeightDp.value.toInt()}dp"
                            )
                            AdView(context).apply {
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                adUnitId = bannerUnitId
                                setAdSize(computedAdSize)
                                adListener = object : AdListener() {
                                    override fun onAdLoaded() {
                                        consecutiveFailures = 0
                                        loadFailed = false
                                        val loadedSize = adSize ?: computedAdSize
                                        val loadedH = AdMobController.adaptiveBannerHeightDp(context, loadedSize)
                                        // One re-measure only if AdMob returned a slightly different final height
                                        if (!didRemeasureAfterLoad && loadedH > 0 && loadedH != computedAdHeightDp) {
                                            didRemeasureAfterLoad = true
                                            measuredLoadedHeightDp = loadedH
                                        }
                                        AdDiagnosticsStore.recordLoaded(
                                            format = AdFormat.BANNER,
                                            widthDp = loadedSize.width.takeIf { it > 0 } ?: stableSlotWidthDp,
                                            heightDp = loadedH,
                                            detail = "route=$routeLabel"
                                        )
                                    }

                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                        consecutiveFailures += 1
                                        loadFailed = true
                                        AdDiagnosticsStore.recordFailed(
                                            format = AdFormat.BANNER,
                                            errorCode = error.code,
                                            errorMessage = error.message,
                                            errorDomain = error.domain,
                                            detail = "route=$routeLabel attempt=$consecutiveFailures size=${stableSlotWidthDp}x${computedAdHeightDp}dp"
                                        )
                                    }

                                    override fun onAdImpression() {
                                        AdDiagnosticsStore.recordImpression(
                                            format = AdFormat.BANNER,
                                            detail = "route=$routeLabel size=${stableSlotWidthDp}x${effectiveHeightDp.value.toInt()}dp"
                                        )
                                    }
                                }
                                loadAd(AdMobRequestFactory.buildZeroPiiAdRequest())
                            }
                        } catch (t: Throwable) {
                            consecutiveFailures += 1
                            loadFailed = true
                            AdDiagnosticsStore.recordFailed(
                                format = AdFormat.BANNER,
                                errorCode = -1,
                                errorMessage = t.message.orEmpty(),
                                detail = "route=$routeLabel create_exception"
                            )
                            null
                        }
                    }

                    if (adView != null) {
                        val clampedRefreshSec = remember(refreshIntervalSeconds) {
                            AdBannerRetryPolicy.clampRefreshSeconds(refreshIntervalSeconds)
                        }
                        LaunchedEffect(
                            adView,
                            isLifecycleResumed,
                            isOnline,
                            canRequestAds,
                            loadFailed,
                            clampedRefreshSec,
                            routeLabel
                        ) {
                            val canLoop = AdBannerRetryPolicy.shouldAutoRefreshBanner(
                                isVisible = canRenderBanner,
                                isLifecycleResumed = isLifecycleResumed,
                                isOnline = isOnline,
                                canRequestAds = canRequestAds,
                                loadFailed = loadFailed
                            )
                            if (canLoop) {
                                val refreshDelayMs = AdBannerRetryPolicy.refreshIntervalMs(clampedRefreshSec)
                                while (true) {
                                    delay(refreshDelayMs)
                                    lastRequestAtMs = System.currentTimeMillis()
                                    AdDiagnosticsStore.recordLoading(
                                        format = AdFormat.BANNER,
                                        widthDp = stableSlotWidthDp,
                                        heightDp = computedAdHeightDp,
                                        detail = "auto_refresh route=$routeLabel intervalSec=$clampedRefreshSec"
                                    )
                                    runCatching { adView.loadAd(AdMobRequestFactory.buildZeroPiiAdRequest()) }
                                }
                            }
                        }
                        DisposableEffect(adView, lifecycleOwner) {
                            val pauseResumeObserver = LifecycleEventObserver { _, event ->
                                when (event) {
                                    Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                                    Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                                    else -> Unit
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(pauseResumeObserver)
                            onDispose {
                                lifecycleOwner.lifecycle.removeObserver(pauseResumeObserver)
                                runCatching { adView.destroy() }
                            }
                        }
                        AndroidView(
                            factory = { adView },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("${testTagPrefix}_banner_adview")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Optional, never-forced card: "Watch ads to remove ads for a while".
 * - Hidden completely when organisation has active/grace subscription.
 * - Shows remaining ad-free time and progress (e.g., "2 of 4 ads").
 * - Opens a short explanation dialog BEFORE any rewarded ad starts.
 * - Mobile-first: stacked Column layout, zero clipping at 320dp and 1.5x font, >= 48.dp touch target.
 */
@Composable
fun RewardedAdFreeCard(
    offerStatus: RewardedOfferStatus,
    isHindi: Boolean,
    isRewardedLoading: Boolean,
    onWatchConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    testTagPrefix: String = "rewarded_card"
) {
    if (!offerStatus.visible) return

    val colors = AppTheme.colors
    var showExplanationDialog by remember { mutableStateOf(false) }

    val remainingText = remember(offerStatus.remainingAdFreeMs, isHindi) {
        RewardedLadderEngine.formatRemainingTime(offerStatus.remainingAdFreeMs, isHindi)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_container"),
        tintOverride = if (offerStatus.isAdFreeActive) {
            colors.secondaryContainer.copy(alpha = 0.62f)
        } else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (offerStatus.isAdFreeActive) Icons.Default.CheckCircle else Icons.Default.PlayCircleOutline,
                contentDescription = null,
                tint = if (offerStatus.isAdFreeActive) colors.secondaryAccent else colors.primaryAccent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (offerStatus.isAdFreeActive) {
                        p10Label(
                            isHindi,
                            "विज्ञापन-रहित समय चालू: $remainingText शेष",
                            "Ad-free active: $remainingText left"
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "विज्ञापन-रहित समय पाने के लिए विज्ञापन देखें",
                            "Watch ads to remove ads for a while"
                        )
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )

                val progressLabel = p10Label(
                    isHindi,
                    "प्रगति: ${offerStatus.completedInWindow} / ${offerStatus.maxInWindow} विज्ञापन (आज ${offerStatus.dailyCount}/${offerStatus.maxDailyCount})",
                    "Progress: ${offerStatus.completedInWindow} of ${offerStatus.maxInWindow} ads (today ${offerStatus.dailyCount}/${offerStatus.maxDailyCount})"
                )
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        if (offerStatus.isAdFreeActive) {
            GlassChip(
                label = p10Label(
                    isHindi,
                    "विज्ञापन-रहित: $remainingText शेष",
                    "Ad-free: $remainingText left"
                ),
                selected = true,
                leadingIcon = Icons.Default.CheckCircle,
                onClick = {},
                modifier = Modifier.testTag("${testTagPrefix}_ad_free_chip")
            )
        }

        LinearProgressIndicator(
            progress = {
                (offerStatus.completedInWindow.toFloat() / offerStatus.maxInWindow.coerceAtLeast(1))
                    .coerceIn(0f, 1f)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .testTag("${testTagPrefix}_progress")
        )

        when {
            offerStatus.canWatchNow -> {
                val nextHours = offerStatus.nextRewardTotalHours ?: 2
                val buttonText = if (isRewardedLoading) {
                    p10Label(isHindi, "विज्ञापन लोड हो रहा है...", "Loading ad...")
                } else if (offerStatus.isAdFreeActive) {
                    p10Label(
                        isHindi,
                        "एक और विज्ञापन देखें (कुल ${nextHours} घंटे विज्ञापन-रहित समय)",
                        "Watch another ad (total ${nextHours}h ad-free)"
                    )
                } else {
                    p10Label(
                        isHindi,
                        "विज्ञापन देखें (${nextHours} घंटे विज्ञापन-रहित समय)",
                        "Watch an ad (${nextHours}h ad-free)"
                    )
                }
                GlassButton(
                    text = buttonText,
                    onClick = { showExplanationDialog = true },
                    enabled = !isRewardedLoading,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = if (isRewardedLoading) null else Icons.Default.PlayCircleOutline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_watch_button")
                )
            }

            offerStatus.blockReason == RewardedOfferBlockReason.LADDER_COMPLETE_WAIT_FOR_EXPIRY -> {
                Text(
                    text = p10Label(
                        isHindi,
                        "4 में से 4 विज्ञापन पूरे हो गए। विज्ञापन-रहित समय समाप्त होने के बाद अगला विकल्प दिखेगा।",
                        "4 of 4 ads completed. More rewarded offers appear after your ad-free time ends."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("${testTagPrefix}_complete_note")
                )
            }

            offerStatus.blockReason == RewardedOfferBlockReason.DAILY_CAP_REACHED -> {
                Text(
                    text = p10Label(
                        isHindi,
                        "आज की 8 रिवॉर्ड विज्ञापन सीमा पूरी हो गई। कल फिर देख सकते हैं।",
                        "Daily limit of 8 rewarded ads reached. Available again tomorrow."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("${testTagPrefix}_daily_cap_note")
                )
            }
        }
    }

    if (showExplanationDialog) {
        RewardedAdExplanationDialog(
            offerStatus = offerStatus,
            isHindi = isHindi,
            onDismiss = { showExplanationDialog = false },
            onStartAd = {
                showExplanationDialog = false
                onWatchConfirmed()
            }
        )
    }
}

@Composable
fun RewardedAdExplanationDialog(
    offerStatus: RewardedOfferStatus,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onStartAd: () -> Unit
) {
    val colors = AppTheme.colors
    val nextStep = (offerStatus.completedInWindow + 1).coerceIn(1, RewardedLadderEngine.MAX_ADS_PER_LADDER)
    val nextHours = offerStatus.nextRewardTotalHours ?: RewardedLadderEngine.ladderTotalHoursForStep(nextStep)

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.PlayCircleOutline,
        title = p10Label(
            isHindi,
            "विज्ञापन-रहित समय पाएं",
            "Earn ad-free time"
        ),
        confirmLabel = p10Label(isHindi, "विज्ञापन शुरू करें", "Start ad"),
        confirmTestTag = "rewarded_dialog_start_button",
        dismissLabel = p10Label(isHindi, "अभी नहीं", "Not now"),
        dismissTestTag = "rewarded_dialog_cancel_button",
        onConfirm = onStartAd
    ) {
        Text(
            text = p10Label(
                isHindi,
                "यह पूरी तरह वैकल्पिक है। पूरा वीडियो विज्ञापन देखने पर ही आपको विज्ञापन-रहित समय मिलेगा — बीच में बंद करने पर कोई समय नहीं मिलेगा।",
                "This is completely optional. You receive ad-free time only when you finish the full rewarded ad — closing early grants nothing."
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
        GlassSurface(
            shape = RoundedCornerShape(10.dp),
            tintOverride = colors.secondaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "इस विज्ञापन के बाद (विज्ञापन #$nextStep / 4): पहले विज्ञापन से कुल $nextHours घंटे विज्ञापन-रहित समय।",
                        "After this ad (ad #$nextStep of 4): $nextHours hours ad-free in total from your first ad."
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSecondaryContainer
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "विज्ञापन-रहित समय सीढ़ी: 1 विज्ञापन = 2 घंटे • 2 = कुल 3 घंटे • 3 = कुल 6 घंटे • 4 = कुल 24 घंटे।",
                        "Ladder: 1 ad = 2h • 2 ads = 3h total • 3 ads = 6h total • 4 ads = 24h total."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Organisation-level subscription entry card shown in Settings.
 * - For OWNER: opens the dedicated "Remove ads for my school" subscription screen.
 * - For non-OWNER members: displays ONLY a plain status line ("Your school is ad-free" or "Ask your school owner to remove ads").
 */
@Composable
fun RemoveAdsForEveryoneCard(
    effectiveSubscription: OrgSubscription,
    isOwner: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onOpenSubscriptionScreen: (() -> Unit)? = null,
    planStatus: OrgPlanStatusSnapshot? = null,
    rewardedOfferStatus: RewardedOfferStatus? = null
) {
    val colors = AppTheme.colors
    val isEntitled = effectiveSubscription.suppressesAllAds
    val dateLabel = remember(effectiveSubscription.expiresAtMs) {
        SubscriptionPricingEngine.formatSubscriptionDate(effectiveSubscription.expiresAtMs)
    }
    val remainingAdFreeText = remember(rewardedOfferStatus?.remainingAdFreeMs, isHindi) {
        rewardedOfferStatus?.takeIf { it.isAdFreeActive }?.let {
            RewardedLadderEngine.formatRemainingTime(it.remainingAdFreeMs, isHindi)
        }.orEmpty()
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remove_ads_for_everyone_card"),
        tintOverride = if (isEntitled) colors.secondaryContainer.copy(alpha = 0.62f) else null
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isEntitled) Icons.Default.Verified else Icons.Default.WorkspacePremium,
                contentDescription = null,
                tint = if (isEntitled) colors.secondaryAccent else colors.primaryAccent
            )
            Text(
                text = if (isOwner) {
                    p10Label(
                        isHindi,
                        "स्कूल प्लान और विज्ञापन हटाएँ",
                        "School Plans & Ad-Free"
                    )
                } else if (isEntitled) {
                    p10Label(
                        isHindi,
                        "आपका स्कूल विज्ञापन-रहित है",
                        "Your school is ad-free"
                    )
                } else {
                    p10Label(
                        isHindi,
                        "स्कूल विज्ञापन स्थिति",
                        "School ads status"
                    )
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }

        if (!isEntitled && remainingAdFreeText.isNotEmpty()) {
            GlassChip(
                label = p10Label(
                    isHindi,
                    "विज्ञापन-रहित: $remainingAdFreeText शेष",
                    "Ad-free: $remainingAdFreeText left"
                ),
                selected = true,
                leadingIcon = Icons.Default.CheckCircle,
                onClick = {},
                modifier = Modifier.testTag("settings_ad_free_chip")
            )
        }

        if (!isOwner) {
            Text(
                text = if (isEntitled) {
                    p10Label(
                        isHindi,
                        "आपका स्कूल विज्ञापन-रहित है — इस संस्था के किसी भी सदस्य को कोई विज्ञापन नहीं दिखेगा।",
                        "Your school is ad-free — no ads are shown to any member of this school."
                    )
                } else {
                    p10Label(
                        isHindi,
                        "विज्ञापन हटाने के लिए अपने स्कूल ओनर से कहें।",
                        "Ask your school owner to remove ads."
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.testTag(
                    if (isEntitled) "member_school_ad_free_text" else "remove_ads_ask_owner_text"
                )
            )
        } else {
            val statusLine = if (planStatus != null) {
                val capStr = planStatus.chipLimitLabel(isHindi)
                val tierStr = planStatus.currentPlan.displayName(isHindi)
                val stateStr = planStatus.state.badgeLabel(isHindi)
                val childSummary = p10Label(
                    isHindi,
                    "$tierStr ($stateStr) • सक्रिय बच्चे: ${planStatus.activeChildCount}/$capStr",
                    "$tierStr ($stateStr) • Active children: ${planStatus.activeChildCount}/$capStr"
                )
                if (effectiveSubscription.status == OrgSubscriptionStatus.ACTIVE && dateLabel.isNotBlank()) {
                    "$childSummary • ${p10Label(isHindi, "अगला नवीनीकरण: $dateLabel", "Next renewal: $dateLabel")}"
                } else {
                    childSummary
                }
            } else {
                when (effectiveSubscription.status) {
                    OrgSubscriptionStatus.ACTIVE -> if (dateLabel.isNotBlank()) {
                        p10Label(
                            isHindi,
                            "सब्सक्रिप्शन सक्रिय • अगला नवीनीकरण: $dateLabel",
                            "Subscription active • Next renewal: $dateLabel"
                        )
                    } else {
                        p10Label(isHindi, "सब्सक्रिप्शन सक्रिय — पूरा स्कूल विज्ञापन-रहित है।", "Subscription active — your school is ad-free.")
                    }
                    OrgSubscriptionStatus.GRACE -> p10Label(
                        isHindi,
                        "ग्रेस अवधि चालू — भुगतान अपडेट करें; विज्ञापन अभी बंद हैं।",
                        "Grace period active — update payment in Google Play; ads remain off."
                    )
                    OrgSubscriptionStatus.ON_HOLD -> p10Label(
                        isHindi,
                        "खाता होल्ड पर — Google Play में भुगतान ठीक करें; विज्ञापन अभी बंद हैं।",
                        "Account on hold — fix payment in Google Play; ads remain off."
                    )
                    OrgSubscriptionStatus.CANCELLED_ACTIVE -> if (dateLabel.isNotBlank()) {
                        p10Label(
                            isHindi,
                            "रद्द किया गया • $dateLabel तक विज्ञापन-रहित चालू रहेगा।",
                            "Cancelled • Ad-free remains valid until $dateLabel."
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "रद्द किया गया • वर्तमान अवधि समाप्त होने तक विज्ञापन-रहित।",
                            "Cancelled • Ad-free remains valid until end of current period."
                        )
                    }
                    OrgSubscriptionStatus.EXPIRED -> p10Label(
                        isHindi,
                        "सब्सक्रिप्शन समाप्त हो गया है — दोबारा शुरू करने के लिए प्लान देखें।",
                        "Subscription expired — open plans to renew for your school."
                    )
                    OrgSubscriptionStatus.REVOKED -> p10Label(
                        isHindi,
                        "सब्सक्रिप्शन रिफंड या निरस्त हो गया है — विज्ञापन फिर से चालू हैं।",
                        "Subscription was refunded or revoked — ads are active again."
                    )
                    OrgSubscriptionStatus.NONE -> p10Label(
                        isHindi,
                        "एक प्लान से स्कूल के सभी शिक्षकों और स्टाफ के लिए सभी विज्ञापन हटाएँ। सभी काम के फ़ीचर हमेशा मुफ्त रहेंगे।",
                        "Remove all ads for every teacher and staff member with one school plan. All work features stay free forever."
                    )
                }
            }

            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.testTag("owner_subscription_status_summary")
            )

            if (onOpenSubscriptionScreen != null) {
                GlassButton(
                    text = if (isEntitled) {
                        p10Label(
                            isHindi,
                            "स्कूल प्लान और सदस्यता देखें",
                            "View school plans & subscription"
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "स्कूल प्लान देखें / अपग्रेड करें",
                            "View School Plans / Upgrade"
                        )
                    },
                    onClick = onOpenSubscriptionScreen,
                    variant = if (isEntitled) GlassButtonVariant.Secondary else GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_school_subscription_button")
                )
            }
        }
    }
}

/**
 * Short dismissible notice shown ONLY to the Organisation Owner when the school's subscription
 * has lapsed (expired or revoked), giving one-tap access to renew without blocking work.
 */
@Composable
fun OwnerLapsedSubscriptionNoticeBanner(
    subscription: OrgSubscription,
    isHindi: Boolean,
    onOpenSubscriptionScreen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner_lapsed_subscription_notice"),
        tintOverride = colors.warningMoneyDueContainer
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = colors.warningMoneyDue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (subscription.status == OrgSubscriptionStatus.REVOKED) {
                    p10Label(
                        isHindi,
                        "स्कूल का विज्ञापन-रहित प्लान निरस्त/रिफंड हो गया",
                        "School ad-free subscription was revoked"
                    )
                } else {
                    p10Label(
                        isHindi,
                        "स्कूल का विज्ञापन-रहित प्लान समाप्त हो गया",
                        "School ad-free subscription expired"
                    )
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }
        Text(
            text = p10Label(
                isHindi,
                "आपके स्कूल का सारा डेटा और सभी काम के फ़ीचर पहले की तरह चालू हैं। विज्ञापन दोबारा बंद करने के लिए प्लान रिन्यू करें।",
                "All your school data and work features remain fully unlocked. Renew anytime to remove ads again."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        AdaptiveActionRow(
            actions = listOf(
                AdaptiveActionItem(
                    id = "lapsed_renew",
                    label = p10Label(isHindi, "प्लान देखें", "View plans"),
                    testTag = "lapsed_notice_renew_button",
                    onClick = onOpenSubscriptionScreen
                ),
                AdaptiveActionItem(
                    id = "lapsed_dismiss",
                    label = p10Label(isHindi, "बाद में", "Later"),
                    testTag = "lapsed_notice_dismiss_button",
                    onClick = onDismiss
                )
            ),
            collapseToOverflowWhenTight = false
        )
    }
}

/**
 * Settings entry & dialog for "Privacy and ad choices" (Google UMP consent + Android ad opt-out guidance).
 */
@Composable
fun PrivacyAndAdChoicesDialog(
    isHindi: Boolean,
    isPrivacyOptionsRequired: Boolean,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val activity = remember(context) { context.findActivityOrNull() }

    DisposableEffect(Unit) {
        com.example.ads.AdTriggers.setLoginOrConsentShowing(true)
        onDispose {
            com.example.ads.AdTriggers.setLoginOrConsentShowing(false)
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.PrivacyTip,
        title = p10Label(isHindi, "गोपनीयता और विज्ञापन विकल्प", "Privacy and ad choices"),
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        dismissLabel = null,
        onConfirm = onDismiss
    ) {
        Text(
            text = p10Label(
                isHindi,
                "हम कभी भी छात्र, अभिभावक, स्टाफ या स्कूल का डेटा विज्ञापन SDK को नहीं भेजते। विज्ञापन केवल होम, संस्था/स्कूल चयन और सूची/टाइमटेबल देखने की स्क्रीन पर ही दिखते हैं — डेटा एंट्री, फीस, अंक या PDF के अंदर कभी नहीं।",
                "We never share student, guardian, staff, or school data with the ad SDK. Ads appear only on Today home, chooser, and list/timetable view screens — never on data entry, fees, marks, or inside PDFs."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        HorizontalDivider(color = colors.glassSubtleBorder)
        Text(
            text = p10Label(
                isHindi,
                "व्यक्तिगत विज्ञापन बंद करने के लिए: फोन की Settings → Google → Ads → Delete advertising ID या Opt out of Ads Personalization चुनें।",
                "To turn off personalised ads: open Phone Settings → Google → Ads → Delete advertising ID or opt out of ad personalisation."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (isPrivacyOptionsRequired) {
            GlassButton(
                text = p10Label(isHindi, "सहमति विकल्प बदलें (UMP)", "Manage consent choices"),
                onClick = {
                    AdMobController.showPrivacyOptionsForm(activity) { shown, errMsg ->
                        if (shown) {
                            onFeedback(
                                errMsg ?: p10Label(
                                    isHindi,
                                    "विज्ञापन सहमति विकल्प अपडेट किए गए।",
                                    "Ad consent choices updated."
                                )
                            )
                        } else {
                            onFeedback(
                                p10Label(
                                    isHindi,
                                    "सहमति फॉर्म अभी उपलब्ध नहीं है।",
                                    "Consent form is not required in your region right now."
                                )
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ump_privacy_options_button")
            )
        }

        GlassButton(
            text = p10Label(isHindi, "फोन गोपनीयता सेटिंग्स खोलें", "Open phone privacy settings"),
            onClick = {
                try {
                    val intent = Intent(Settings.ACTION_PRIVACY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Throwable) {
                    try {
                        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(fallback)
                    } catch (_: Throwable) {
                        onFeedback(
                            p10Label(
                                isHindi,
                                "कृपया फोन की Settings → Google → Ads खोलें।",
                                "Please open Phone Settings → Google → Ads."
                            )
                        )
                    }
                }
            },
            variant = GlassButtonVariant.Secondary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_device_ad_settings_button")
        )
    }
}

/**
 * Debug-only developer switch for testing subscription ON/OFF and 24h install grace locally.
 * Strictly compiled/rendered ONLY when BuildConfig.DEBUG is true; does NOT exist in release builds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugAdsSimulationSection(
    isHindi: Boolean,
    currentSimulation: DebugSubscriptionSimulation,
    bypassInstallGrace: Boolean,
    onSimulationChanged: (DebugSubscriptionSimulation) -> Unit,
    onBypassInstallGraceChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!BuildConfig.DEBUG) return

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("debug_ads_simulation_card"),
        tintOverride = colors.negativeAmountContainer.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.BugReport,
                contentDescription = null,
                tint = colors.negativeAmount
            )
            Text(
                text = p10Label(
                    isHindi,
                    "डेवलपर विज्ञापन टेस्ट (केवल Debug बिल्ड)",
                    "Developer Ads Testing (Debug build only)"
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }
        Text(
            text = p10Label(
                isHindi,
                "केवल स्थानीय परीक्षण के लिए सब्सक्रिप्शन और 24-घंटे इंस्टॉल नियम सिमुलेट करें। रिलीज़ बिल्ड में यह विकल्प नहीं होता।",
                "Locally simulate subscription on/off and first-24h install grace for QA. Stripped from release builds."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = p10Label(isHindi, "सर्वर अनुसार", "Follow server"),
                selected = currentSimulation == DebugSubscriptionSimulation.FOLLOW_SERVER,
                onClick = { onSimulationChanged(DebugSubscriptionSimulation.FOLLOW_SERVER) },
                modifier = Modifier.testTag("debug_sub_follow_server")
            )
            GlassChip(
                label = p10Label(isHindi, "सब्सक्रिप्शन ON", "Simulate Sub ON"),
                selected = currentSimulation == DebugSubscriptionSimulation.FORCE_ACTIVE,
                onClick = { onSimulationChanged(DebugSubscriptionSimulation.FORCE_ACTIVE) },
                modifier = Modifier.testTag("debug_sub_force_active")
            )
            GlassChip(
                label = p10Label(isHindi, "सब्सक्रिप्शन OFF", "Simulate Sub OFF"),
                selected = currentSimulation == DebugSubscriptionSimulation.FORCE_FREE,
                onClick = { onSimulationChanged(DebugSubscriptionSimulation.FORCE_FREE) },
                modifier = Modifier.testTag("debug_sub_force_free")
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "24 घंटे नया-इंस्टॉल इंतजार छोड़ें",
                    "Bypass 24h first-install grace"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = bypassInstallGrace,
                onCheckedChange = onBypassInstallGraceChanged,
                modifier = Modifier
                    .semantics { contentDescription = "Bypass 24h first install grace" }
                    .testTag("debug_bypass_install_grace_switch")
            )
        }

        DebugAdsDiagnosticsSection(isHindi = isHindi)
    }
}
