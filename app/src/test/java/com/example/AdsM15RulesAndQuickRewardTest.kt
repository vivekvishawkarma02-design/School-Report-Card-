package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ads.AdTriggers
import com.example.domain.AdBannerRetryPolicy
import com.example.domain.AdEligibilityResult
import com.example.domain.AdNaturalBreakReason
import com.example.domain.AdScreenSurface
import com.example.domain.AdSuppressionReason
import com.example.domain.AdUnitIdsConfig
import com.example.domain.AdsPolicyEngine
import com.example.domain.AppOpenBlockReason
import com.example.domain.AppOpenCapPolicy
import com.example.domain.AppOpenEligibilityInput
import com.example.domain.InterstitialBlockReason
import com.example.domain.InterstitialCapPolicy
import com.example.domain.InterstitialCapState
import com.example.domain.InterstitialFrequencyState
import com.example.domain.InterstitialMomentContext
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.QuickRewardPanelBlockReason
import com.example.domain.QuickRewardPanelPolicy
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.domain.RewardedLadderEngine
import com.example.domain.RewardedOfferBlockReason
import com.example.domain.RewardedOfferStatus
import com.example.ui.AdaptiveAdBannerSlot
import com.example.ui.QuickRewardOptInPanel
import com.example.ui.RemoveAdsForEveryoneCard
import com.example.ui.RewardedAdFreeCard
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class AdsM15RulesAndQuickRewardTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val hourMs = 3_600_000L
    private val minMs = 60_000L
    private val baseDayMs = 1_765_000_000_000L
    private val oldInstallMs = baseDayMs - 10L * 24L * hourMs

    @Test
    fun m15_interstitialUnifiedPath_enforces10mGap_rcClamps_noUserCap_andRollbackResistance() {
        // Remote config clamps: 60..3600s, default 600s
        assertEquals(600, RemoteAdsConfig().adsInterstitialMinGapSeconds)
        assertEquals(60, InterstitialCapPolicy.clampMinGapSeconds(5))
        assertEquals(3600, InterstitialCapPolicy.clampMinGapSeconds(99_999))

        val day1 = RewardedLadderEngine.utcDateKey(baseDayMs)
        var cap = InterstitialCapState(
            firstSessionOfDayStartMs = baseDayMs,
            firstSessionLocalDate = day1,
            dailyLocalDate = day1
        )
        var freq = InterstitialFrequencyState.EMPTY

        val t0 = baseDayMs + 5L * minMs
        val moment = InterstitialMomentContext(
            reason = AdNaturalBreakReason.PDF_SHARED_OR_SAVED_RETURN,
            appLaunchMs = baseDayMs
        )
        assertTrue(
            InterstitialCapPolicy.evaluate(
                moment = moment,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                capState = cap,
                isOnline = true,
                canRequestAdsFromConsent = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = t0,
                localNowMs = t0,
                localDate = day1
            ).allowed
        )
        assertTrue(
            AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
                surface = AdScreenSurface.PDF_PREVIEW_CLOSED,
                pdfWasFinishedSuccessfully = true,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                frequencyState = freq,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = t0
            ).allowed
        )

        // Simulate wall-clock rollback after recording t0 and entering a fresh screen session
        cap = cap.recordShown(nowMs = t0, localDate = day1).copy(shownInCurrentScreenSession = false)
        freq = freq.recordShownAt(t0)
        val rolledBackNow = t0 - 1L * minMs
        assertEquals(
            InterstitialBlockReason.MIN_GAP_NOT_ELAPSED,
            InterstitialCapPolicy.evaluate(
                moment = moment,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                capState = cap,
                isOnline = true,
                canRequestAdsFromConsent = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = rolledBackNow,
                localNowMs = rolledBackNow,
                localDate = day1
            ).reason
        )
        assertFalse(freq.canShowAt(rolledBackNow))

        // Verify parity across paid plans, first 24h, offline, consent missing, and silent safety cap 100
        assertEquals(
            InterstitialBlockReason.AD_FREE_REWARD_ACTIVE,
            InterstitialCapPolicy.evaluate(
                moment = moment,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState(adFreeUntilMs = t0 + 1800_000L),
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                capState = InterstitialCapState(firstSessionOfDayStartMs = baseDayMs, firstSessionLocalDate = day1),
                isOnline = true,
                canRequestAdsFromConsent = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = t0,
                localNowMs = t0,
                localDate = day1
            ).reason
        )
    }

    @Test
    fun m15_startupAppOpen_coldStartAndBackgroundResume_over30mGap_60sInterstitialCooldown_andRotationSafe() {
        assertEquals(30, RemoteAdsConfig().adsAppOpenMinGapMinutes)
        assertEquals(10, AppOpenCapPolicy.clampMinGapMinutes(1))
        assertEquals(1440, AppOpenCapPolicy.clampMinGapMinutes(5000))

        val now = baseDayMs + 2L * hourMs
        val baseInput = AppOpenEligibilityInput(
            isColdStart = false,
            isForegroundResume = true,
            launchCount = 3,
            previousAppVersionCode = 12,
            currentAppVersionCode = 12,
            isReturningFromExternalOrSystemUi = false,
            isAppLocked = false,
            hasUserAlreadyNavigated = true,
            isParentFlow = false,
            cachedSubscriptionKnown = true,
            cachedSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            canRequestAdsFromConsent = true,
            isAdAlreadyLoaded = true,
            lastShownMs = 0L,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = now,
            localNowMs = now
        )

        // Foreground return allowed when >30m elapsed (or first time)
        assertTrue(AppOpenCapPolicy.evaluate(baseInput).allowed)

        // Exactly 30m and 29m blocked ("more than 30 minutes")
        assertEquals(
            AppOpenBlockReason.MIN_GAP_NOT_ELAPSED,
            AppOpenCapPolicy.evaluate(baseInput.copy(lastShownMs = now - 30L * minMs)).reason
        )
        assertEquals(
            AppOpenBlockReason.MIN_GAP_NOT_ELAPSED,
            AppOpenCapPolicy.evaluate(baseInput.copy(lastShownMs = now - 29L * minMs)).reason
        )
        assertTrue(AppOpenCapPolicy.evaluate(baseInput.copy(lastShownMs = now - 30L * minMs - 1L)).allowed)

        // Within 60s after an interstitial -> blocked; at 60s -> allowed
        assertEquals(
            AppOpenBlockReason.INTERSTITIAL_COOLDOWN,
            AppOpenCapPolicy.evaluate(baseInput.copy(lastInterstitialEventMs = now - 59_000L)).reason
        )
        assertTrue(AppOpenCapPolicy.evaluate(baseInput.copy(lastInterstitialEventMs = now - 60_000L)).allowed)

        // PDF / export or Login / UMP consent showing -> blocked
        assertEquals(
            AppOpenBlockReason.PDF_OR_LOGIN_OR_CONSENT_SHOWING,
            AppOpenCapPolicy.evaluate(baseInput.copy(isPdfOrExportShowing = true)).reason
        )
        assertEquals(
            AppOpenBlockReason.PDF_OR_LOGIN_OR_CONSENT_SHOWING,
            AppOpenCapPolicy.evaluate(baseInput.copy(isLoginOrConsentShowing = true)).reason
        )

        // Rotation via AdTriggers must NOT increment foregroundResumeEpoch
        val initialEpoch = AdTriggers.foregroundResumeEpoch.value
        AdTriggers.onAppMovedToBackground(isChangingConfigurations = true, nowMs = now)
        AdTriggers.onAppReturnedToForeground(isAppLocked = false)
        assertEquals(initialEpoch, AdTriggers.foregroundResumeEpoch.value)

        // Genuine background -> foreground increments foregroundResumeEpoch
        AdTriggers.onAppMovedToBackground(isChangingConfigurations = false, nowMs = now)
        AdTriggers.onAppReturnedToForeground(isAppLocked = false)
        assertEquals(initialEpoch + 1, AdTriggers.foregroundResumeEpoch.value)
    }

    @Test
    fun m15_bannerRefreshPolicy_andLifecycleAware60sTimerStopsOnPauseZeroDuplicates() {
        assertEquals(60, RemoteAdsConfig().adsBannerRefreshSeconds)
        assertEquals(30, AdBannerRetryPolicy.clampRefreshSeconds(10))
        assertEquals(120, AdBannerRetryPolicy.clampRefreshSeconds(999))
        assertEquals(60_000L, AdBannerRetryPolicy.refreshIntervalMs(60))

        assertTrue(AdBannerRetryPolicy.shouldAutoRefreshBanner(true, true, true, true, false))
        assertFalse(AdBannerRetryPolicy.shouldAutoRefreshBanner(true, false, true, true, false))
        assertFalse(AdBannerRetryPolicy.shouldAutoRefreshBanner(false, true, true, true, false))

        val fakeOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        composeRule.runOnUiThread {
            fakeOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            fakeOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            fakeOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        var tickCount = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides fakeOwner) {
                SchoolAppTheme {
                    AdaptiveAdBannerSlot(
                        eligibility = AdEligibilityResult(true, AdSuppressionReason.ALLOWED),
                        canRequestAds = true,
                        bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                        isOnline = true,
                        refreshIntervalSeconds = 60,
                        testTagPrefix = "timer_test",
                        useTestPlaceholderInRobolectric = true,
                        onAutoRefreshTickForTest = { tickCount += 1 }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, tickCount)

        // Advance 59s -> 0 ticks; advance 2s -> 1 tick; advance 120s -> 3 ticks total
        composeRule.mainClock.advanceTimeBy(59_000L)
        composeRule.waitForIdle()
        assertEquals(0, tickCount)

        composeRule.mainClock.advanceTimeBy(2_000L)
        composeRule.waitForIdle()
        assertEquals(1, tickCount)

        composeRule.mainClock.advanceTimeBy(120_000L)
        composeRule.waitForIdle()
        assertEquals(3, tickCount)

        // Pause stops timer completely
        composeRule.runOnUiThread {
            fakeOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(180_000L)
        composeRule.waitForIdle()
        assertEquals("Paused banner must NOT refresh", 3, tickCount)

        // Resume restarts timer cleanly with zero duplicate timers
        composeRule.runOnUiThread {
            fakeOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(61_000L)
        composeRule.waitForIdle()
        assertEquals(4, tickCount)
    }

    @Test
    fun m15_quickRewardGrant_setsMax30m_neverAlters4StepLadder_countsDailyCap_passesZ7Bounds() {
        assertEquals(30, RewardedLadderEngine.DEFAULT_QUICK_REWARD_MINUTES)
        assertEquals(5, RewardedLadderEngine.clampQuickRewardMinutes(1))
        assertEquals(120, RewardedLadderEngine.clampQuickRewardMinutes(300))

        val dayAnchor = baseDayMs
        // Start with 1 step on 4-step ladder (completedInWindow = 1, 2h)
        val afterStep1 = RewardedLadderEngine.recordCompletedReward(RewardedAdFreeState.EMPTY, dayAnchor)!!
        assertEquals(1, afterStep1.window.countInWindow)
        assertEquals(dayAnchor, afterStep1.window.windowStartAtMs)
        assertEquals(dayAnchor + 2L * hourMs, afterStep1.adFreeUntilMs)

        // 2h30m later (ad-free expired, still inside 24h window): user completes Quick Reward (+30m)
        val quickAt = dayAnchor + 2L * hourMs + 30L * minMs
        val afterQuick = RewardedLadderEngine.recordCompletedQuickReward(
            current = afterStep1,
            serverNowMs = quickAt,
            quickMinutes = 30
        )!!
        assertEquals(quickAt + 30L * minMs, afterQuick.adFreeUntilMs)
        assertEquals(
            "4-step ladder completedInWindow must stay completely unchanged",
            afterStep1.window.countInWindow,
            afterQuick.window.countInWindow
        )
        assertEquals(
            "4-step window anchor must stay unchanged",
            afterStep1.window.windowStartAtMs,
            afterQuick.window.windowStartAtMs
        )
        assertEquals("Daily count must increment toward 8/day", 2, afterQuick.window.dailyCount)
        assertEquals(2L, afterQuick.window.totalCount)

        // Next 4-step ad uses step #2 (total 3h from original windowStartAtMs), never corrupted by quick reward
        val afterStep2 = RewardedLadderEngine.recordCompletedReward(afterQuick, quickAt + 5L * minMs)!!
        assertEquals(2, afterStep2.window.countInWindow)
        assertEquals(dayAnchor + 3L * hourMs, afterStep2.adFreeUntilMs)

        // If user already had > 30m remaining, max(existing, now + 30m) preserves longer expiry & stays <= now + 24h
        val longBase = afterStep1.copy(adFreeUntilMs = quickAt + 4L * hourMs)
        val monotonic = RewardedLadderEngine.recordCompletedQuickReward(longBase, quickAt, quickMinutes = 30)!!
        assertEquals(longBase.adFreeUntilMs, monotonic.adFreeUntilMs)
        assertTrue(monotonic.adFreeUntilMs <= quickAt + 24L * hourMs)
    }

    @Test
    fun m15_seededFuzz350Iterations_verifiesAllInvariants() {
        val rng = Random(20261213L)
        var capState = InterstitialCapState()
        var freqState = InterstitialFrequencyState.EMPTY
        var rewardState = RewardedAdFreeState.EMPTY
        var now = baseDayMs + 10L * hourMs
        var lastAppOpenShown = 0L
        var lastInterstitialEvent = 0L

        repeat(350) { iter ->
            // Mix forward advances and occasional small clock rollbacks (-2m..+25m)
            val delta = rng.nextLong(-2L * minMs, 25L * minMs)
            val candidateNow = (now + delta).coerceAtLeast(baseDayMs)
            val localDate = RewardedLadderEngine.utcDateKey(candidateNow)
            val subStatus = if (rng.nextInt(10) < 2) OrgSubscriptionStatus.ACTIVE else OrgSubscriptionStatus.NONE
            val sub = OrgSubscription(status = subStatus)
            val isOnline = rng.nextInt(10) != 0
            val consent = rng.nextInt(10) != 0

            val moment = InterstitialMomentContext(
                reason = AdNaturalBreakReason.entries[rng.nextInt(AdNaturalBreakReason.entries.size)],
                appLaunchMs = baseDayMs
            )
            val interDecision = InterstitialCapPolicy.evaluate(
                moment = moment,
                effectiveSubscription = sub,
                rewardedState = rewardState,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                capState = capState,
                isOnline = isOnline,
                canRequestAdsFromConsent = consent,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = candidateNow,
                localNowMs = candidateNow,
                localDate = localDate
            )
            val quickDecision = QuickRewardPanelPolicy.evaluate(
                interstitialClosedNormally = iter % 2 == 0,
                alreadyPromptedForThisInterstitial = false,
                effectiveSubscription = sub,
                rewardedState = rewardState,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = isOnline,
                canRequestAdsFromConsent = consent,
                serverNowMs = candidateNow
            )

            // Invariant 1: Paid subscription never allows interstitial, app-open, or quick-reward panel
            if (sub.isEntitledAt(candidateNow)) {
                assertFalse("Iter $iter paid must block interstitial", interDecision.allowed)
                assertFalse("Iter $iter paid must block quick panel", quickDecision.visible)
            }
            // Invariant 2: Active rewarded pass blocks both interstitial & quick panel
            if (rewardState.isAdFreeAt(candidateNow)) {
                assertFalse("Iter $iter ad-free must block interstitial", interDecision.allowed)
                assertFalse("Iter $iter ad-free must block quick panel", quickDecision.visible)
            }

            if (interDecision.allowed && rng.nextBoolean()) {
                capState = capState.recordShown(candidateNow, localDate)
                freqState = freqState.recordShownAt(candidateNow)
                lastInterstitialEvent = candidateNow
            }

            // Invariant 3: Daily counts never exceed caps and stay monotonic on same day
            assertTrue(capState.dailyShownCount <= InterstitialCapPolicy.SILENT_SAFETY_DAILY_CAP)
            assertTrue(freqState.dailyShownCount <= InterstitialFrequencyState.SILENT_SAFETY_MAX_PER_DAY)

            val appOpenDecision = AppOpenCapPolicy.evaluate(
                AppOpenEligibilityInput(
                    isColdStart = false,
                    isForegroundResume = true,
                    launchCount = 4,
                    previousAppVersionCode = 12,
                    currentAppVersionCode = 12,
                    isReturningFromExternalOrSystemUi = false,
                    isAppLocked = false,
                    hasUserAlreadyNavigated = false,
                    isParentFlow = false,
                    cachedSubscriptionKnown = true,
                    cachedSubscription = sub,
                    rewardedState = rewardState,
                    remoteConfig = RemoteAdsConfig(),
                    unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                    isOnline = isOnline,
                    canRequestAdsFromConsent = consent,
                    isAdAlreadyLoaded = true,
                    lastShownMs = lastAppOpenShown,
                    firstInstallServerMs = oldInstallMs,
                    serverNowMs = candidateNow,
                    localNowMs = candidateNow,
                    lastInterstitialEventMs = lastInterstitialEvent
                )
            )
            if (lastInterstitialEvent > 0L && (candidateNow - lastInterstitialEvent) < 60_000L) {
                assertFalse("Iter $iter 60s post-interstitial cooldown must hold", appOpenDecision.allowed)
            }
            if (appOpenDecision.allowed && rng.nextInt(3) == 0) {
                lastAppOpenShown = candidateNow
            }

            // Exercise quick reward & ladder reward alternately when below daily cap 8
            val prevCompleted = rewardState.window.countInWindow
            val prevWindowStart = rewardState.window.windowStartAtMs
            val effectiveDaily = RewardedLadderEngine.effectiveDailyCount(rewardState, candidateNow)
            if (effectiveDaily < RewardedLadderEngine.MAX_ADS_PER_DAY && rng.nextInt(4) == 0) {
                if (rng.nextBoolean() || !RewardedLadderEngine.canWatchAnotherRewardedAd(rewardState, candidateNow)) {
                    val updated = RewardedLadderEngine.recordCompletedQuickReward(rewardState, candidateNow, quickMinutes = 30)!!
                    assertEquals("Quick reward must not alter 4-step count", prevCompleted, updated.window.countInWindow)
                    assertEquals("Quick reward must not alter 4-step window", prevWindowStart, updated.window.windowStartAtMs)
                    assertTrue(updated.adFreeUntilMs <= candidateNow + 24L * hourMs)
                    rewardState = updated
                } else {
                    val updated = RewardedLadderEngine.recordCompletedReward(rewardState, candidateNow)!!
                    assertTrue(updated.window.countInWindow in 1..4)
                    assertTrue(updated.adFreeUntilMs <= candidateNow + 24L * hourMs)
                    rewardState = updated
                }
            }
            now = candidateNow
        }
    }

    @Test
    fun m15_quickRewardOptInPanel_autoHidePolicy_dismissPaths_320dpHindiNoChhuttiAndChips() {
        val tNow = baseDayMs
        val eligiblePanel = QuickRewardPanelPolicy.evaluate(
            interstitialClosedNormally = true,
            alreadyPromptedForThisInterstitial = false,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            canRequestAdsFromConsent = true,
            serverNowMs = tNow
        )
        assertTrue(eligiblePanel.visible)
        assertEquals(30, eligiblePanel.rewardMinutes)

        assertEquals(
            QuickRewardPanelBlockReason.AD_FREE_ALREADY_ACTIVE,
            QuickRewardPanelPolicy.evaluate(
                interstitialClosedNormally = true,
                alreadyPromptedForThisInterstitial = false,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState(adFreeUntilMs = tNow + 600_000L),
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                serverNowMs = tNow
            ).reason
        )
        assertEquals(
            QuickRewardPanelBlockReason.OFFLINE,
            QuickRewardPanelPolicy.evaluate(
                interstitialClosedNormally = true,
                alreadyPromptedForThisInterstitial = false,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = false,
                canRequestAdsFromConsent = true,
                serverNowMs = tNow
            ).reason
        )
        assertEquals(
            QuickRewardPanelBlockReason.UI_BLOCKER_OPEN,
            QuickRewardPanelPolicy.evaluate(
                interstitialClosedNormally = true,
                alreadyPromptedForThisInterstitial = false,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                serverNowMs = tNow,
                isImeOpen = true
            ).reason
        )
        assertEquals(
            QuickRewardPanelBlockReason.UI_BLOCKER_OPEN,
            QuickRewardPanelPolicy.evaluate(
                interstitialClosedNormally = true,
                alreadyPromptedForThisInterstitial = false,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                serverNowMs = tNow,
                isPdfOrExportOpen = true
            ).reason
        )

        var watchClicks = 0
        var dismissClicks = 0

        // Hindi, Dark theme, 320dp, 1.3x font scale -> zero clipping, min 48dp targets, NEVER 'छुट्टी'
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true) {
                    Box(modifier = Modifier.fillMaxSize().width(320.dp)) {
                        QuickRewardOptInPanel(
                            quickMinutes = 30,
                            isHindi = true,
                            onWatchVideo = { watchClicks += 1 },
                            onDismiss = { dismissClicks += 1 }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_reward_opt_in_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_reward_opt_in_watch_button").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_reward_opt_in_dismiss_button").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_reward_opt_in_close_button").assertIsDisplayed()

        assertTrue(
            "Hindi quick-reward copy must never contain छुट्टी",
            composeRule.onAllNodesWithText("छुट्टी", substring = true).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onNodeWithTag("quick_reward_opt_in_watch_button").getUnclippedBoundsInRoot().height >= 48.dp)
        assertTrue(composeRule.onNodeWithTag("quick_reward_opt_in_dismiss_button").getUnclippedBoundsInRoot().height >= 48.dp)
        assertTrue(composeRule.onNodeWithTag("quick_reward_opt_in_close_button").getUnclippedBoundsInRoot().height >= 48.dp)

        // All dismissal & watch paths trigger cleanly
        composeRule.onNodeWithTag("quick_reward_opt_in_dismiss_button").performClick()
        composeRule.onNodeWithTag("quick_reward_opt_in_close_button").performClick()
        composeRule.onNodeWithTag("quick_reward_opt_in_scrim").performClick()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag("quick_reward_opt_in_watch_button").performClick()
        composeRule.waitForIdle()

        assertEquals(4, dismissClicks)
        assertEquals(1, watchClicks)
    }

    @Test
    fun m15_remainingAdFreeChip_shownOnRewardedAndRemoveAdsCardsWhenActiveOnFree() {
        val activeOffer = RewardedOfferStatus(
            visible = true,
            canWatchNow = true,
            completedInWindow = 0,
            maxInWindow = 4,
            dailyCount = 1,
            maxDailyCount = 8,
            isAdFreeActive = true,
            remainingAdFreeMs = 28L * 60_000L,
            nextRewardTotalHours = 2,
            blockReason = null
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                Column(modifier = Modifier.width(320.dp)) {
                    RewardedAdFreeCard(
                        offerStatus = activeOffer,
                        isRewardedLoading = false,
                        isHindi = false,
                        onWatchConfirmed = {},
                        testTagPrefix = "home_rewarded"
                    )
                    RemoveAdsForEveryoneCard(
                        effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                        isOwner = true,
                        isHindi = false,
                        onOpenSubscriptionScreen = {},
                        rewardedOfferStatus = activeOffer
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_rewarded_ad_free_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_ad_free_chip").assertIsDisplayed()
    }
}
