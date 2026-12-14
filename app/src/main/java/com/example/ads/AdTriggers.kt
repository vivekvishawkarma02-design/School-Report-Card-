package com.example.ads

import android.app.Activity
import android.content.Context
import com.example.BuildConfig
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AdFormat
import com.example.domain.AdNaturalBreakReason
import com.example.domain.AdUnitIdsConfig
import com.example.domain.AdsPolicyEngine
import com.example.domain.AppOpenCapPolicy
import com.example.domain.AppOpenEligibilityInput
import com.example.domain.DebugSubscriptionSimulation
import com.example.domain.InterstitialCapPolicy
import com.example.domain.InterstitialMomentContext
import com.example.domain.OrgSubscription
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.ui.AdsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central, conservative trigger API for full-screen ads (Interstitial at natural breaks &
 * Startup App-Open ads on cold start or returning from background).
 *
 * Strictly enforces:
 *  - FREE plan only (TRIAL_7D / ACTIVE_PAID / EXPIRED_GRACE / ad-free reward = ZERO ads)
 *  - UMP consent required before any ad request
 *  - Never blocks the user, never delays splash, skips silently on any error
 *  - 10s cooldown after external intents / dialogs / permissions / biometric / app-lock
 *  - 60s cooldown after interstitial before startup App-Open can trigger
 *  - Zero PII in logs or AdRequests
 */
object AdTriggers {

    @Volatile
    private var appLaunchLocalMs: Long = 0L

    @Volatile
    private var launchCountThisInstall: Int = 0

    @Volatile
    private var previousAppVersionCode: Int = 0

    @Volatile
    private var coldStartAppOpenConsumed: Boolean = false

    @Volatile
    private var pendingForegroundAppOpen: Boolean = false

    @Volatile
    private var userNavigatedSinceLaunch: Boolean = false

    @Volatile
    private var lastExternalInteractionReturnMs: Long = 0L

    @Volatile
    private var lastExternalIntentLaunchedMs: Long = 0L

    @Volatile
    private var returningFromExternalOrSystemUi: Boolean = false

    @Volatile
    private var shownInterstitialInCurrentScreenSession: Boolean = false

    @Volatile
    private var lastRouteName: String? = null

    @Volatile
    private var lastInterstitialEventLocalMs: Long = 0L

    @Volatile
    private var interstitialCurrentlyShowing: Boolean = false

    @Volatile
    private var wasBackgroundedDuringInterstitial: Boolean = false

    private val _foregroundResumeEpoch = MutableStateFlow(0)
    val foregroundResumeEpoch: StateFlow<Int> = _foregroundResumeEpoch.asStateFlow()

    private val _interstitialClosedNormallyCount = MutableStateFlow(0)
    val interstitialClosedNormallyCount: StateFlow<Int> = _interstitialClosedNormallyCount.asStateFlow()

    private val _isPdfOrExportShowing = MutableStateFlow(false)
    val isPdfOrExportShowing: StateFlow<Boolean> = _isPdfOrExportShowing.asStateFlow()

    private val _isLoginOrConsentShowing = MutableStateFlow(false)
    val isLoginOrConsentShowing: StateFlow<Boolean> = _isLoginOrConsentShowing.asStateFlow()

    private const val EXTERNAL_INTENT_STOP_GRACE_MS: Long = 5_000L

    /**
     * Called once from MainActivity.onCreate on cold start.
     */
    fun onColdStartActivityCreated(
        prefs: OfflinePrefsStore,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (appLaunchLocalMs == 0L) {
            appLaunchLocalMs = nowMs
            val (count, prevVersion) = prefs.recordAppLaunchAndGetPreviousVersion(currentVersionCode)
            launchCountThisInstall = count
            previousAppVersionCode = prevVersion
            coldStartAppOpenConsumed = false
            pendingForegroundAppOpen = false
            userNavigatedSinceLaunch = false
            // Record first session of local day for the 3-minute warmup rule
            val localDate = InterstitialCapPolicy.localDateKey(nowMs)
            val existing = prefs.loadInterstitialCapState()
            val updated = existing.ensureFirstSessionOfDayRecorded(nowMs, localDate)
            if (updated != existing) {
                prefs.saveInterstitialCapState(updated)
            }
        }
    }

    /**
     * Called whenever the app launches an external intent, system picker, share sheet, WhatsApp,
     * Play Billing sheet, permission dialog, biometric prompt, or returns from App Lock.
     */
    fun recordExternalInteractionReturn(source: String = "", nowMs: Long = System.currentTimeMillis()) {
        lastExternalInteractionReturnMs = nowMs
        if (source != "app_lock_unlock") {
            lastExternalIntentLaunchedMs = nowMs
        }
        returningFromExternalOrSystemUi = true
        if (source.isNotBlank()) {
            AdDiagnosticsStore.logEvent(AdFormat.INTERSTITIAL, "EXTERNAL_COOLDOWN_SET source=$source")
        }
    }

    /**
     * Called from MainActivity lifecycle ON_STOP.
     * Arms a background-return startup App-Open check UNLESS stopping for a configuration change
     * or immediately after launching an external/system UI intent.
     */
    fun onAppMovedToBackground(
        isChangingConfigurations: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (isChangingConfigurations) return
        if (interstitialCurrentlyShowing) {
            wasBackgroundedDuringInterstitial = true
        }
        val launchedExternalRecently = lastExternalIntentLaunchedMs > 0L &&
            (nowMs - lastExternalIntentLaunchedMs) in 0L until EXTERNAL_INTENT_STOP_GRACE_MS
        if (!launchedExternalRecently) {
            returningFromExternalOrSystemUi = false
            pendingForegroundAppOpen = true
        }
    }

    /**
     * Called from MainActivity lifecycle ON_START after AppLockController.onAppForegrounded().
     */
    fun onAppReturnedToForeground(isAppLocked: Boolean) {
        if (isAppLocked) {
            pendingForegroundAppOpen = false
            cancelPendingAppOpen()
            return
        }
        if (pendingForegroundAppOpen) {
            _foregroundResumeEpoch.value += 1
        }
    }

    fun setPdfOrExportShowing(showing: Boolean) {
        if (_isPdfOrExportShowing.value != showing) {
            _isPdfOrExportShowing.value = showing
        }
    }

    fun setLoginOrConsentShowing(showing: Boolean) {
        if (_isLoginOrConsentShowing.value != showing) {
            _isLoginOrConsentShowing.value = showing
        }
    }

    fun isAnyPdfOrLoginOrConsentShowing(): Boolean =
        _isPdfOrExportShowing.value ||
            _isLoginOrConsentShowing.value ||
            AdMobController.isConsentFormShowing.value

    /**
     * Called when the user navigates between routes in the workspace.
     * - Cancels any pending cold-start App-Open opportunity (never interrupt navigation)
     * - Resets the per-screen-session interstitial cap when entering a new screen
     */
    fun onRouteChanged(newRoute: String?) {
        if (newRoute != null && newRoute != lastRouteName) {
            if (lastRouteName != null) {
                userNavigatedSinceLaunch = true
                coldStartAppOpenConsumed = true
            }
            lastRouteName = newRoute
            shownInterstitialInCurrentScreenSession = false
        }
    }

    /**
     * Explicitly cancels any pending cold-start App-Open show (e.g., user tapped a screen or locked app).
     */
    fun cancelPendingAppOpen() {
        userNavigatedSinceLaunch = true
        coldStartAppOpenConsumed = true
        pendingForegroundAppOpen = false
    }

    /**
     * Central Interstitial trigger at natural workflow breaks ONLY.
     * Never blocks the user; shows ONLY if already preloaded, eligible, consented, and within caps.
     */
    fun onNaturalBreak(
        reason: AdNaturalBreakReason,
        activity: Activity?,
        context: Context,
        adsUiState: AdsUiState,
        prefs: OfflinePrefsStore,
        isParentFlow: Boolean = false,
        isExitingApp: Boolean = false,
        isTypingOrEditing: Boolean = false,
        isPaymentOrReceiptInProgress: Boolean = false,
        isDialogOrAppLockOpen: Boolean = false,
        onShownRecordServerFreq: (() -> Unit)? = null,
        onDismissedNormally: (() -> Unit)? = null
    ): Boolean {
        val localNowMs = System.currentTimeMillis()
        val localDate = InterstitialCapPolicy.localDateKey(localNowMs)
        val persistedCap = prefs.loadInterstitialCapState()
            .ensureFirstSessionOfDayRecorded(
                sessionStartMs = if (appLaunchLocalMs > 0L) appLaunchLocalMs else localNowMs,
                localDate = localDate
            )
            .copy(shownInCurrentScreenSession = shownInterstitialInCurrentScreenSession)

        val moment = InterstitialMomentContext(
            reason = reason,
            isParentFlow = isParentFlow,
            isExitingApp = isExitingApp,
            isTypingOrEditing = isTypingOrEditing,
            isPaymentOrReceiptInProgress = isPaymentOrReceiptInProgress,
            isDialogOrAppLockOpen = isDialogOrAppLockOpen,
            lastExternalInteractionReturnMs = lastExternalInteractionReturnMs,
            appLaunchMs = appLaunchLocalMs
        )

        val decision = InterstitialCapPolicy.evaluate(
            moment = moment,
            effectiveSubscription = adsUiState.effectiveSubscription,
            rewardedState = adsUiState.rewardedState,
            remoteConfig = adsUiState.remoteConfig,
            unitIds = adsUiState.unitIds,
            capState = persistedCap,
            isOnline = adsUiState.isOnline,
            canRequestAdsFromConsent = adsUiState.canRequestAdsFromConsent,
            firstInstallServerMs = adsUiState.firstInstallServerMs,
            serverNowMs = adsUiState.serverNowMs,
            localNowMs = localNowMs,
            localDate = localDate,
            debugBypassInstallGrace = adsUiState.unitIds.isDebugBuild && adsUiState.debugBypassInstallGrace
        )

        if (!decision.allowed) {
            AdDiagnosticsStore.recordHidden(
                format = AdFormat.INTERSTITIAL,
                reason = decision.reason.name,
                detail = "trigger=${reason.wireName} sub=${adsUiState.effectiveSubscription.status.wireValue}"
            )
            return false
        }

        AdDiagnosticsStore.recordEligible(
            format = AdFormat.INTERSTITIAL,
            detail = "trigger=${reason.wireName}"
        )

        wasBackgroundedDuringInterstitial = false
        val shown = AdMobController.showPreloadedInterstitialIfReady(
            activity = activity,
            onShown = {
                val shownNowMs = System.currentTimeMillis()
                interstitialCurrentlyShowing = true
                lastInterstitialEventLocalMs = shownNowMs
                val shownDate = InterstitialCapPolicy.localDateKey(shownNowMs)
                val updated = persistedCap.recordShown(shownNowMs, shownDate)
                shownInterstitialInCurrentScreenSession = true
                prefs.saveInterstitialCapState(updated)
                onShownRecordServerFreq?.invoke()
                // Preload next ad silently for a future natural break (respects caps)
                AdMobController.preloadInterstitialIfEligible(
                    context = context.applicationContext,
                    eligible = !adsUiState.effectiveSubscription.suppressesAllAds && adsUiState.isOnline,
                    unitIds = adsUiState.unitIds
                )
            },
            onDismissedNormally = {
                interstitialCurrentlyShowing = false
                lastInterstitialEventLocalMs = System.currentTimeMillis()
                if (!wasBackgroundedDuringInterstitial) {
                    _interstitialClosedNormallyCount.value += 1
                    onDismissedNormally?.invoke()
                }
            },
            onFailedToShow = {
                interstitialCurrentlyShowing = false
                wasBackgroundedDuringInterstitial = false
            }
        )
        if (!shown) {
            interstitialCurrentlyShowing = false
            // Never block user waiting for load; silently preload for next break
            AdMobController.preloadInterstitialIfEligible(
                context = context.applicationContext,
                eligible = true,
                unitIds = adsUiState.unitIds
            )
        }
        return shown
    }

    /**
     * Conservative Startup App-Open evaluation & non-blocking show/preload (cold start OR
     * coming back from background after > 30 minutes).
     * Uses cached subscription state — if unknown, SKIPS completely.
     * Never delays splash; only shows if an App-Open ad is already loaded in memory.
     */
    fun onColdStartAppOpenOpportunity(
        activity: Activity?,
        context: Context,
        prefs: OfflinePrefsStore,
        remoteConfig: RemoteAdsConfig,
        unitIds: AdUnitIdsConfig,
        isOnline: Boolean,
        canRequestAdsFromConsent: Boolean,
        isAppLocked: Boolean,
        rewardedState: RewardedAdFreeState = RewardedAdFreeState.EMPTY,
        serverNowMs: Long = System.currentTimeMillis(),
        isParentFlow: Boolean = false,
        isForegroundResume: Boolean = false,
        isPdfOrExportShowing: Boolean = _isPdfOrExportShowing.value,
        isLoginOrConsentShowing: Boolean = _isLoginOrConsentShowing.value || AdMobController.isConsentFormShowing.value
    ): Boolean {
        val localNowMs = System.currentTimeMillis()
        val effectiveForegroundResume = isForegroundResume && pendingForegroundAppOpen
        if (isForegroundResume) {
            pendingForegroundAppOpen = false
        }
        val lastOrgId = prefs.getLastActiveOrgIdAnyUser().orEmpty()
        val cachedKnown = lastOrgId.isNotBlank() && prefs.hasCachedOrgSubscription(lastOrgId)
        val cachedBaseSub = if (cachedKnown) {
            prefs.getCachedOrgSubscription(lastOrgId)
        } else {
            OrgSubscription.DEFAULT_FREE
        }
        val cachedPlanDoc = if (cachedKnown) prefs.getCachedOrgPlanDocument(lastOrgId) else null
        val cachedMergedSub = if (cachedPlanDoc != null && cachedPlanDoc.state.suppressesAllAds && !cachedBaseSub.suppressesAllAds) {
            OrgSubscription(
                status = com.example.domain.OrgSubscriptionStatus.ACTIVE,
                plan = cachedPlanDoc.planId,
                expiresAtMs = cachedPlanDoc.expiresAtMs ?: cachedPlanDoc.trialEndsAtMs.takeIf { it > 0L }
            )
        } else {
            cachedBaseSub
        }
        val debugSim = if (BuildConfig.DEBUG) prefs.getDebugSubscriptionSimulation() else DebugSubscriptionSimulation.FOLLOW_SERVER
        val debugBypass = BuildConfig.DEBUG && prefs.getDebugBypassInstallGrace()
        val effectiveCachedSub = AdsPolicyEngine.resolveEffectiveSubscription(
            orgSubscription = cachedMergedSub,
            isDebugBuild = BuildConfig.DEBUG,
            debugSimulation = debugSim
        )
        val firstInstallMs = prefs.getOrInitFirstInstallMs(serverNowMs)

        val input = AppOpenEligibilityInput(
            isColdStart = !coldStartAppOpenConsumed,
            launchCount = launchCountThisInstall,
            previousAppVersionCode = previousAppVersionCode,
            currentAppVersionCode = BuildConfig.VERSION_CODE,
            isReturningFromExternalOrSystemUi = returningFromExternalOrSystemUi,
            isAppLocked = isAppLocked,
            hasUserAlreadyNavigated = userNavigatedSinceLaunch,
            isParentFlow = isParentFlow,
            cachedSubscriptionKnown = cachedKnown || (BuildConfig.DEBUG && debugSim == DebugSubscriptionSimulation.FORCE_FREE),
            cachedSubscription = effectiveCachedSub,
            rewardedState = rewardedState,
            remoteConfig = remoteConfig,
            unitIds = unitIds,
            isOnline = isOnline,
            canRequestAdsFromConsent = canRequestAdsFromConsent,
            isAdAlreadyLoaded = AdMobController.isAppOpenAdReady(localNowMs),
            lastShownMs = prefs.getLastAppOpenShownMs(),
            firstInstallServerMs = firstInstallMs,
            serverNowMs = serverNowMs,
            localNowMs = localNowMs,
            debugBypassInstallGrace = debugBypass,
            isForegroundResume = effectiveForegroundResume,
            lastInterstitialEventMs = lastInterstitialEventLocalMs,
            isPdfOrExportShowing = isPdfOrExportShowing,
            isLoginOrConsentShowing = isLoginOrConsentShowing || AdMobController.isConsentFormShowing.value
        )

        val decision = AppOpenCapPolicy.evaluate(input)
        if (!decision.allowed) {
            AdDiagnosticsStore.recordHidden(
                format = AdFormat.APP_OPEN,
                reason = decision.reason.name,
                detail = "known=$cachedKnown launch=$launchCountThisInstall resume=$effectiveForegroundResume"
            )
            // If only missing preload (all other gates passed), silently warm cache for next startup opportunity
            if (decision.reason == com.example.domain.AppOpenBlockReason.NOT_PRELOADED) {
                AdMobController.preloadAppOpenIfEligible(
                    context = context.applicationContext,
                    eligible = true,
                    unitIds = unitIds
                )
            }
            return false
        }

        if (!effectiveForegroundResume) {
            coldStartAppOpenConsumed = true
        }
        pendingForegroundAppOpen = false
        AdDiagnosticsStore.recordEligible(
            AdFormat.APP_OPEN,
            detail = if (effectiveForegroundResume) "foreground_resume" else "cold_start_returning"
        )
        val shown = AdMobController.showPreloadedAppOpenIfReady(
            activity = activity,
            onShown = {
                prefs.setLastAppOpenShownMs(System.currentTimeMillis())
            },
            onDismissed = {
                AdMobController.preloadAppOpenIfEligible(
                    context = context.applicationContext,
                    eligible = !effectiveCachedSub.suppressesAllAds && isOnline && canRequestAdsFromConsent,
                    unitIds = unitIds
                )
            }
        )
        return shown
    }
}
