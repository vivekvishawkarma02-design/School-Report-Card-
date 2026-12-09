package com.example.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Supported AdMob ad formats across the application.
 */
enum class AdFormat(val logTag: String, val displayName: String) {
    BANNER("AdBanner", "Banner"),
    INTERSTITIAL("AdInterstitial", "Interstitial"),
    APP_OPEN("AdAppOpen", "App Open"),
    NATIVE("AdNative", "Native"),
    REWARDED("AdRewarded", "Rewarded")
}

/**
 * Debug-only diagnostic lifecycle stage shown in Settings -> About/Diagnostics.
 */
enum class AdDiagnosticStage {
    ELIGIBLE,
    HIDDEN,
    LOADING,
    FAILED,
    LOADED
}

/**
 * Immutable snapshot of the latest runtime status for a single ad format.
 * Contains zero personal data or school/user identifiers.
 */
data class AdFormatDiagnostic(
    val format: AdFormat,
    val stage: AdDiagnosticStage = AdDiagnosticStage.HIDDEN,
    val reason: String = "NOT_INITIALIZED",
    val widthDp: Int = 0,
    val heightDp: Int = 0,
    val errorCode: Int? = null,
    val errorMessage: String = "",
    val updatedAtMs: Long = 0L
) {
    fun formatStatusLine(): String = when (stage) {
        AdDiagnosticStage.ELIGIBLE -> "ELIGIBLE"
        AdDiagnosticStage.HIDDEN -> if (reason.isNotBlank()) "HIDDEN ($reason)" else "HIDDEN"
        AdDiagnosticStage.LOADING -> "LOADING"
        AdDiagnosticStage.FAILED -> {
            val codePart = errorCode?.toString() ?: "?"
            val msgPart = errorMessage.trim().take(64).ifBlank { "unknown" }
            "FAILED ($codePart, $msgPart)"
        }
        AdDiagnosticStage.LOADED -> {
            if (widthDp > 0 && heightDp > 0) "LOADED (${widthDp}x${heightDp})" else "LOADED"
        }
    }
}

/**
 * Pure retry/backoff and width-hysteresis policy for adaptive banner slots.
 * - Backoff schedule: 30s -> 60s -> 120s -> 120s -> 120s (max 5 tries per screen visit)
 * - Enforces >= 60s minimum interval between manual refresh attempts (AdMob guideline)
 * - Recreates AdView ONLY when width changes by more than 8dp
 */
object AdBannerRetryPolicy {
    const val MAX_TRIES_PER_VISIT: Int = 5
    const val MIN_REFRESH_INTERVAL_MS: Long = 60_000L
    const val WIDTH_RECREATE_THRESHOLD_DP: Int = 8
    const val DEFAULT_BANNER_HEIGHT_DP: Int = 50
    const val TOP_OUTER_SPACING_DP: Int = 12
    const val BAR_GAP_DP: Int = 4
    const val CORNER_RADIUS_DP: Int = 14

    val BACKOFF_DELAYS_MS: List<Long> = listOf(
        30_000L,
        60_000L,
        120_000L,
        120_000L,
        120_000L
    )

    /**
     * Returns the backoff delay in milliseconds after [consecutiveFailures] (1-based),
     * or null once [MAX_TRIES_PER_VISIT] failures have been reached for this screen visit.
     */
    fun nextRetryDelayMs(consecutiveFailures: Int): Long? {
        if (consecutiveFailures <= 0) return null
        if (consecutiveFailures > MAX_TRIES_PER_VISIT) return null
        return BACKOFF_DELAYS_MS[(consecutiveFailures - 1).coerceIn(0, BACKOFF_DELAYS_MS.lastIndex)]
    }

    /**
     * Enforces AdMob's >= 60s refresh rule for foreground/connectivity-triggered manual retries.
     */
    fun canTriggerManualRetry(lastRequestAtMs: Long, nowMs: Long): Boolean {
        if (lastRequestAtMs <= 0L) return true
        return (nowMs - lastRequestAtMs) >= MIN_REFRESH_INTERVAL_MS
    }

    /**
     * Returns true ONLY when the available banner slot width changed meaningfully (> 8dp),
     * preventing churn/recreation on minor 1-2dp layout jitter.
     */
    fun shouldRecreateAdViewForWidthChange(previousWidthDp: Int, newWidthDp: Int): Boolean {
        if (previousWidthDp <= 0 || newWidthDp <= 0) return true
        return abs(newWidthDp - previousWidthDp) > WIDTH_RECREATE_THRESHOLD_DP
    }

    /**
     * Resolves a stable target width for an AdView given the previous width and newly measured width.
     */
    fun resolveStableAdViewWidth(previousWidthDp: Int, measuredWidthDp: Int): Int {
        val safeMeasured = measuredWidthDp.coerceAtLeast(1)
        if (previousWidthDp <= 0) return safeMeasured
        return if (shouldRecreateAdViewForWidthChange(previousWidthDp, safeMeasured)) {
            safeMeasured
        } else {
            previousWidthDp
        }
    }
}

/**
 * Pure geometry output for a frameless adaptive banner slot.
 */
data class AdBannerLayoutMetrics(
    val occupiesSpace: Boolean,
    val slotWidthDp: Int,
    val slotHeightDp: Int,
    val outerTopMarginDp: Int,
    val barGapDp: Int,
    val innerHorizontalPaddingDp: Int,
    val cornerRadiusDp: Int
)

object AdBannerLayoutCalculator {
    fun compute(
        availableScreenWidthDp: Int,
        horizontalMarginDp: Int,
        computedAdHeightDp: Int,
        isSlotVisible: Boolean
    ): AdBannerLayoutMetrics {
        if (!isSlotVisible) {
            return AdBannerLayoutMetrics(
                occupiesSpace = false,
                slotWidthDp = 0,
                slotHeightDp = 0,
                outerTopMarginDp = 0,
                barGapDp = 0,
                innerHorizontalPaddingDp = 0,
                cornerRadiusDp = AdBannerRetryPolicy.CORNER_RADIUS_DP
            )
        }
        val slotWidth = (availableScreenWidthDp - horizontalMarginDp * 2).coerceAtLeast(1)
        val slotHeight = if (computedAdHeightDp > 0) {
            computedAdHeightDp
        } else {
            AdBannerRetryPolicy.DEFAULT_BANNER_HEIGHT_DP
        }
        return AdBannerLayoutMetrics(
            occupiesSpace = true,
            slotWidthDp = slotWidth,
            slotHeightDp = slotHeight,
            outerTopMarginDp = AdBannerRetryPolicy.TOP_OUTER_SPACING_DP,
            barGapDp = AdBannerRetryPolicy.BAR_GAP_DP,
            innerHorizontalPaddingDp = 0,
            cornerRadiusDp = AdBannerRetryPolicy.CORNER_RADIUS_DP
        )
    }
}

/**
 * Natural break triggers allowed to show a preloaded interstitial.
 * Strictly AFTER a user finishes a workflow and returns to a calm screen.
 */
enum class AdNaturalBreakReason(val wireName: String) {
    PDF_SHARED_OR_SAVED_RETURN("pdf_shared_or_saved_return"),
    DAILY_ATTENDANCE_SAVED_AND_LEFT("daily_attendance_saved_and_left"),
    MARKS_SAVED_AND_LEFT("marks_saved_and_left"),
    LONG_REPORT_BACK_OUT("long_report_back_out")
}

/**
 * Persisted + session state governing conservative interstitial caps.
 */
data class InterstitialCapState(
    val lastShownMs: Long = 0L,
    val dailyLocalDate: String = "",
    val dailyShownCount: Int = 0,
    val firstSessionOfDayStartMs: Long = 0L,
    val firstSessionLocalDate: String = "",
    val shownInCurrentScreenSession: Boolean = false
) {
    fun effectiveDailyCount(localDate: String): Int =
        if (dailyLocalDate == localDate) dailyShownCount.coerceAtLeast(0) else 0

    fun recordShown(nowMs: Long, localDate: String): InterstitialCapState {
        val nextDaily = effectiveDailyCount(localDate) + 1
        return copy(
            lastShownMs = nowMs,
            dailyLocalDate = localDate,
            dailyShownCount = nextDaily,
            shownInCurrentScreenSession = true
        )
    }

    fun ensureFirstSessionOfDayRecorded(sessionStartMs: Long, localDate: String): InterstitialCapState {
        if (firstSessionLocalDate == localDate && firstSessionOfDayStartMs > 0L) return this
        return copy(
            firstSessionOfDayStartMs = sessionStartMs,
            firstSessionLocalDate = localDate
        )
    }
}

data class InterstitialMomentContext(
    val reason: AdNaturalBreakReason,
    val isParentFlow: Boolean = false,
    val isExitingApp: Boolean = false,
    val isTypingOrEditing: Boolean = false,
    val isPaymentOrReceiptInProgress: Boolean = false,
    val isDialogOrAppLockOpen: Boolean = false,
    val lastExternalInteractionReturnMs: Long = 0L,
    val appLaunchMs: Long = 0L
)

enum class InterstitialBlockReason {
    ALLOWED,
    SUBSCRIPTION_ACTIVE,
    MISSING_OR_INVALID_AD_IDS,
    REMOTE_DISABLED,
    OFFLINE,
    CONSENT_NOT_GRANTED,
    FIRST_24H_INSTALL_GRACE,
    AD_FREE_REWARD_ACTIVE,
    PARENT_FLOW_FORBIDDEN,
    UNSAFE_MOMENT,
    EXTERNAL_INTERACTION_COOLDOWN,
    FIRST_SESSION_WARMUP_GRACE,
    SCREEN_SESSION_CAP,
    MIN_GAP_NOT_ELAPSED,
    DAILY_CAP_REACHED
}

data class InterstitialDecision(
    val allowed: Boolean,
    val reason: InterstitialBlockReason
)

/**
 * Pure policy engine for conservative natural-break interstitials.
 * Hard caps (with Remote Config overrides):
 *  - Not during the first 3 minutes of the first session of the day
 *  - At least 5 minutes between interstitials (default 300s)
 *  - Max 4 per local day (resets by local date)
 *  - Max 1 per screen session
 *  - Never right after app launch, never exiting app, never during typing/editing,
 *    never within 10s of dialog/permission/biometric/app-lock/external-intent return,
 *    never during payment/receipt creation, never for non-FREE plans, never in Parent flow.
 */
object InterstitialCapPolicy {
    const val FIRST_SESSION_WARMUP_MS: Long = 3L * 60_000L
    const val LAUNCH_COOLDOWN_MS: Long = 30_000L
    const val EXTERNAL_INTERACTION_COOLDOWN_MS: Long = 10_000L
    const val DEFAULT_MIN_GAP_SECONDS: Int = 300
    const val DEFAULT_MAX_PER_DAY: Int = 4

    fun localDateKey(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs.coerceAtLeast(0L)).atZone(zoneId).toLocalDate().toString()

    fun evaluate(
        moment: InterstitialMomentContext,
        effectiveSubscription: OrgSubscription,
        rewardedState: RewardedAdFreeState,
        remoteConfig: RemoteAdsConfig,
        unitIds: AdUnitIdsConfig,
        capState: InterstitialCapState,
        isOnline: Boolean,
        canRequestAdsFromConsent: Boolean,
        firstInstallServerMs: Long,
        serverNowMs: Long,
        localNowMs: Long,
        localDate: String = localDateKey(localNowMs),
        debugBypassInstallGrace: Boolean = false
    ): InterstitialDecision {
        if (moment.isParentFlow) {
            return InterstitialDecision(false, InterstitialBlockReason.PARENT_FLOW_FORBIDDEN)
        }
        if (effectiveSubscription.isEntitledAt(serverNowMs)) {
            return InterstitialDecision(false, InterstitialBlockReason.SUBSCRIPTION_ACTIVE)
        }
        if (!unitIds.hasInterstitialUnit) {
            return InterstitialDecision(false, InterstitialBlockReason.MISSING_OR_INVALID_AD_IDS)
        }
        if (!remoteConfig.globalEnabled ||
            !remoteConfig.adsInterstitialEnabled ||
            !remoteConfig.pdfCloseInterstitialEnabled
        ) {
            return InterstitialDecision(false, InterstitialBlockReason.REMOTE_DISABLED)
        }
        if (!isOnline) {
            return InterstitialDecision(false, InterstitialBlockReason.OFFLINE)
        }
        if (!canRequestAdsFromConsent) {
            return InterstitialDecision(false, InterstitialBlockReason.CONSENT_NOT_GRANTED)
        }
        if (!debugBypassInstallGrace && AdsPolicyEngine.isWithinFirst24hGrace(firstInstallServerMs, serverNowMs)) {
            return InterstitialDecision(false, InterstitialBlockReason.FIRST_24H_INSTALL_GRACE)
        }
        if (rewardedState.isAdFreeAt(serverNowMs)) {
            return InterstitialDecision(false, InterstitialBlockReason.AD_FREE_REWARD_ACTIVE)
        }
        if (moment.isExitingApp ||
            moment.isTypingOrEditing ||
            moment.isPaymentOrReceiptInProgress ||
            moment.isDialogOrAppLockOpen
        ) {
            return InterstitialDecision(false, InterstitialBlockReason.UNSAFE_MOMENT)
        }
        if (moment.appLaunchMs > 0L && (localNowMs - moment.appLaunchMs) in 0L until LAUNCH_COOLDOWN_MS) {
            return InterstitialDecision(false, InterstitialBlockReason.UNSAFE_MOMENT)
        }
        if (moment.lastExternalInteractionReturnMs > 0L &&
            (localNowMs - moment.lastExternalInteractionReturnMs) in 0L until EXTERNAL_INTERACTION_COOLDOWN_MS
        ) {
            return InterstitialDecision(false, InterstitialBlockReason.EXTERNAL_INTERACTION_COOLDOWN)
        }
        // First 3 minutes of the first session of the day
        val trackedState = capState.ensureFirstSessionOfDayRecorded(
            sessionStartMs = if (moment.appLaunchMs > 0L) moment.appLaunchMs else localNowMs,
            localDate = localDate
        )
        if (trackedState.firstSessionLocalDate == localDate &&
            trackedState.firstSessionOfDayStartMs > 0L &&
            (localNowMs - trackedState.firstSessionOfDayStartMs) in 0L until FIRST_SESSION_WARMUP_MS
        ) {
            return InterstitialDecision(false, InterstitialBlockReason.FIRST_SESSION_WARMUP_GRACE)
        }
        if (capState.shownInCurrentScreenSession) {
            return InterstitialDecision(false, InterstitialBlockReason.SCREEN_SESSION_CAP)
        }
        val maxPerDay = remoteConfig.adsInterstitialMaxPerDay.coerceIn(0, 10)
        if (maxPerDay == 0 || capState.effectiveDailyCount(localDate) >= maxPerDay) {
            return InterstitialDecision(false, InterstitialBlockReason.DAILY_CAP_REACHED)
        }
        val minGapMs = remoteConfig.adsInterstitialMinGapSeconds.coerceIn(60, 3_600) * 1_000L
        if (capState.lastShownMs > 0L && (localNowMs - capState.lastShownMs) < minGapMs) {
            return InterstitialDecision(false, InterstitialBlockReason.MIN_GAP_NOT_ELAPSED)
        }
        return InterstitialDecision(true, InterstitialBlockReason.ALLOWED)
    }
}

/**
 * Pure policy engine for conservative cold-start App-Open ads.
 */
data class AppOpenEligibilityInput(
    val isColdStart: Boolean,
    val launchCount: Int,
    val previousAppVersionCode: Int,
    val currentAppVersionCode: Int,
    val isReturningFromExternalOrSystemUi: Boolean,
    val isAppLocked: Boolean,
    val hasUserAlreadyNavigated: Boolean,
    val isParentFlow: Boolean,
    val cachedSubscriptionKnown: Boolean,
    val cachedSubscription: OrgSubscription,
    val rewardedState: RewardedAdFreeState,
    val remoteConfig: RemoteAdsConfig,
    val unitIds: AdUnitIdsConfig,
    val isOnline: Boolean,
    val canRequestAdsFromConsent: Boolean,
    val isAdAlreadyLoaded: Boolean,
    val lastShownMs: Long,
    val firstInstallServerMs: Long,
    val serverNowMs: Long,
    val localNowMs: Long,
    val debugBypassInstallGrace: Boolean = false
)

enum class AppOpenBlockReason {
    ALLOWED,
    NOT_COLD_START,
    FIRST_LAUNCH_EVER,
    AFTER_APP_UPDATE,
    EXTERNAL_OR_SYSTEM_RETURN,
    APP_LOCKED_OR_NAVIGATED,
    PARENT_FLOW_FORBIDDEN,
    SUBSCRIPTION_STATE_UNKNOWN,
    SUBSCRIPTION_ACTIVE,
    MISSING_OR_INVALID_AD_IDS,
    REMOTE_DISABLED,
    OFFLINE,
    CONSENT_NOT_GRANTED,
    FIRST_24H_INSTALL_GRACE,
    AD_FREE_REWARD_ACTIVE,
    MIN_GAP_NOT_ELAPSED,
    NOT_PRELOADED
}

data class AppOpenDecision(
    val allowed: Boolean,
    val reason: AppOpenBlockReason
)

object AppOpenCapPolicy {
    const val DEFAULT_MIN_GAP_MINUTES: Int = 240 // 4 hours

    fun evaluate(input: AppOpenEligibilityInput): AppOpenDecision {
        if (input.isParentFlow) {
            return AppOpenDecision(false, AppOpenBlockReason.PARENT_FLOW_FORBIDDEN)
        }
        if (!input.isColdStart) {
            return AppOpenDecision(false, AppOpenBlockReason.NOT_COLD_START)
        }
        if (input.launchCount < 2) {
            return AppOpenDecision(false, AppOpenBlockReason.FIRST_LAUNCH_EVER)
        }
        if (input.previousAppVersionCode <= 0 || input.previousAppVersionCode != input.currentAppVersionCode) {
            return AppOpenDecision(false, AppOpenBlockReason.AFTER_APP_UPDATE)
        }
        if (input.isReturningFromExternalOrSystemUi) {
            return AppOpenDecision(false, AppOpenBlockReason.EXTERNAL_OR_SYSTEM_RETURN)
        }
        if (input.isAppLocked || input.hasUserAlreadyNavigated) {
            return AppOpenDecision(false, AppOpenBlockReason.APP_LOCKED_OR_NAVIGATED)
        }
        if (!input.cachedSubscriptionKnown) {
            return AppOpenDecision(false, AppOpenBlockReason.SUBSCRIPTION_STATE_UNKNOWN)
        }
        if (input.cachedSubscription.isEntitledAt(input.serverNowMs)) {
            return AppOpenDecision(false, AppOpenBlockReason.SUBSCRIPTION_ACTIVE)
        }
        if (!input.unitIds.hasAppOpenUnit) {
            return AppOpenDecision(false, AppOpenBlockReason.MISSING_OR_INVALID_AD_IDS)
        }
        if (!input.remoteConfig.globalEnabled || !input.remoteConfig.adsAppOpenEnabled) {
            return AppOpenDecision(false, AppOpenBlockReason.REMOTE_DISABLED)
        }
        if (!input.isOnline) {
            return AppOpenDecision(false, AppOpenBlockReason.OFFLINE)
        }
        if (!input.canRequestAdsFromConsent) {
            return AppOpenDecision(false, AppOpenBlockReason.CONSENT_NOT_GRANTED)
        }
        if (!input.debugBypassInstallGrace &&
            AdsPolicyEngine.isWithinFirst24hGrace(input.firstInstallServerMs, input.serverNowMs)
        ) {
            return AppOpenDecision(false, AppOpenBlockReason.FIRST_24H_INSTALL_GRACE)
        }
        if (input.rewardedState.isAdFreeAt(input.serverNowMs)) {
            return AppOpenDecision(false, AppOpenBlockReason.AD_FREE_REWARD_ACTIVE)
        }
        val minGapMs = input.remoteConfig.adsAppOpenMinGapMinutes.coerceIn(60, 1_440) * 60_000L
        if (input.lastShownMs > 0L && (input.localNowMs - input.lastShownMs) < minGapMs) {
            return AppOpenDecision(false, AppOpenBlockReason.MIN_GAP_NOT_ELAPSED)
        }
        if (!input.isAdAlreadyLoaded) {
            return AppOpenDecision(false, AppOpenBlockReason.NOT_PRELOADED)
        }
        return AppOpenDecision(true, AppOpenBlockReason.ALLOWED)
    }
}

/**
 * Pure policy & index calculation for in-list Native Advanced ads (browse-only long lists).
 * - First ad after item 8 (0-based content index 7)
 * - Then every 15 items (after item 23 -> index 22, after item 38 -> index 37)
 * - Max 3 native ads per list
 * - Zero ads while searching/filtering or in multi-select mode
 */
sealed interface NativeInterleavedRow<out T> {
    data class Content<T>(val item: T, val originalIndex: Int) : NativeInterleavedRow<T>
    data class NativeAdSlot(val slotIndex: Int) : NativeInterleavedRow<Nothing>
}

object NativeAdPlacementPolicy {
    const val FIRST_AD_AFTER_ITEMS: Int = 8
    const val REPEAT_EVERY_ITEMS: Int = 15
    const val MAX_ADS_PER_LIST: Int = 3

    val ALLOWED_NATIVE_LIST_KEYS: Set<String> = linkedSetOf(
        "student_register",
        "fee_reports_dues"
    )

    fun evaluateEligibility(
        listKey: String,
        effectiveSubscription: OrgSubscription,
        rewardedState: RewardedAdFreeState,
        remoteConfig: RemoteAdsConfig,
        unitIds: AdUnitIdsConfig,
        isOnline: Boolean,
        canRequestAdsFromConsent: Boolean,
        firstInstallServerMs: Long,
        serverNowMs: Long,
        isSearchingOrFiltering: Boolean = false,
        isSelectionMode: Boolean = false,
        debugBypassInstallGrace: Boolean = false
    ): AdEligibilityResult {
        if (listKey !in ALLOWED_NATIVE_LIST_KEYS || isSearchingOrFiltering || isSelectionMode) {
            return AdEligibilityResult(false, AdSuppressionReason.SURFACE_FORBIDDEN)
        }
        if (effectiveSubscription.isEntitledAt(serverNowMs)) {
            return AdEligibilityResult(false, AdSuppressionReason.SUBSCRIPTION_ACTIVE)
        }
        if (!unitIds.hasNativeUnit) {
            return AdEligibilityResult(false, AdSuppressionReason.MISSING_OR_INVALID_AD_IDS)
        }
        if (!remoteConfig.globalEnabled || !remoteConfig.adsNativeEnabled) {
            return AdEligibilityResult(false, AdSuppressionReason.REMOTE_DISABLED)
        }
        if (!isOnline) {
            return AdEligibilityResult(false, AdSuppressionReason.OFFLINE)
        }
        if (!canRequestAdsFromConsent) {
            return AdEligibilityResult(false, AdSuppressionReason.REMOTE_DISABLED)
        }
        if (!debugBypassInstallGrace &&
            AdsPolicyEngine.isWithinFirst24hGrace(firstInstallServerMs, serverNowMs)
        ) {
            return AdEligibilityResult(false, AdSuppressionReason.FIRST_24H_INSTALL_GRACE)
        }
        if (rewardedState.isAdFreeAt(serverNowMs)) {
            return AdEligibilityResult(false, AdSuppressionReason.AD_FREE_REWARD_ACTIVE)
        }
        return AdEligibilityResult(true, AdSuppressionReason.ALLOWED)
    }

    /**
     * Returns the 0-based content indices AFTER which a native ad row should be inserted.
     * Example for 50 items -> [7, 22, 37] (after item 8, item 23, item 38; max 3 ads).
     */
    fun computeAfterItemIndices(
        itemCount: Int,
        isEligible: Boolean,
        isSearchingOrFiltering: Boolean,
        isSelectionMode: Boolean
    ): List<Int> {
        if (!isEligible || isSearchingOrFiltering || isSelectionMode) return emptyList()
        if (itemCount < FIRST_AD_AFTER_ITEMS) return emptyList()
        val result = mutableListOf<Int>()
        var afterCount = FIRST_AD_AFTER_ITEMS
        while (afterCount <= itemCount && result.size < MAX_ADS_PER_LIST) {
            result += (afterCount - 1)
            afterCount += REPEAT_EVERY_ITEMS
        }
        return result
    }

    /**
     * Interleaves atomic list cards with native ad slots so a native ad NEVER splits a row
     * from its own action buttons.
     */
    fun <T> interleave(
        items: List<T>,
        isEligible: Boolean,
        isSearchingOrFiltering: Boolean,
        isSelectionMode: Boolean
    ): List<NativeInterleavedRow<T>> {
        val adAfterIndices = computeAfterItemIndices(
            itemCount = items.size,
            isEligible = isEligible,
            isSearchingOrFiltering = isSearchingOrFiltering,
            isSelectionMode = isSelectionMode
        )
        if (adAfterIndices.isEmpty()) {
            return items.mapIndexed { idx, item -> NativeInterleavedRow.Content(item, idx) }
        }
        val adSlotByAfterIndex = adAfterIndices.withIndex().associate { (slotIdx, afterIdx) -> afterIdx to slotIdx }
        val output = ArrayList<NativeInterleavedRow<T>>(items.size + adAfterIndices.size)
        items.forEachIndexed { idx, item ->
            output += NativeInterleavedRow.Content(item, idx)
            val slotIdx = adSlotByAfterIndex[idx]
            if (slotIdx != null) {
                output += NativeInterleavedRow.NativeAdSlot(slotIdx)
            }
        }
        return output
    }
}
