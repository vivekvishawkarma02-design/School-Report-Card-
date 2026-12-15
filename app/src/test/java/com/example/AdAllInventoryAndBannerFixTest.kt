package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.ads.AdDiagnosticsStore
import com.example.ads.AdMobController
import com.example.ads.NativeAdDisplayAssets
import com.example.domain.AdBannerAllowList
import com.example.domain.AdBannerLayoutCalculator
import com.example.domain.AdBannerRetryPolicy
import com.example.domain.AdDiagnosticStage
import com.example.domain.AdEligibilityResult
import com.example.domain.AdFormat
import com.example.domain.AdFormatDiagnostic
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
import com.example.domain.InterstitialMomentContext
import com.example.domain.NativeAdPlacementPolicy
import com.example.domain.NativeInterleavedRow
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.domain.RewardedAdsWindow
import com.example.domain.SchoolPlanEngine
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.ui.AdBannerComputedHeightDpKey
import com.example.ui.AdBannerFramelessKey
import com.example.ui.AdaptiveAdBannerSlot
import com.example.ui.AppRoutes
import com.example.ui.DebugAdsDiagnosticsSection
import com.example.ui.NativeListAdCard
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBottomBarDefaults
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.LocalBottomOverlayConsumedByHost
import com.example.ui.designsystem.LocalImeVisibleOverride
import com.example.ui.designsystem.ScrollClearanceDefaults
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdAllInventoryAndBannerFixTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val oldInstallMs = 1_700_000_000_000L
    private val nowMs = oldInstallMs + 72L * 3_600_000L

    // =========================================================================
    // PART 1 & 2 — FRAMELESS BANNER SIZING, 0dp COLLAPSE, SCROLL SYNC, BACKOFF
    // =========================================================================

    @Test
    @Config(sdk = [34], qualifiers = "w420dp-h800dp-xhdpi")
    fun bannerFrameless_sizesFromComputedAdSizeHeight_across320_360_411dp_andFontScale1_3() {
        var screenWidth by mutableStateOf(320.dp)
        var computedHeight by mutableStateOf(50)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    FloatingBottomBarOverlayBox(
                        items = listOf(GlassBottomBarItem(id = "home", label = "Home", icon = Icons.Default.Home)),
                        selectedId = "home",
                        onSelect = {},
                        bottomBarTestTag = "test_pill",
                        modifier = Modifier.width(screenWidth).height(640.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth())
                            AdaptiveAdBannerSlot(
                                eligibility = AdEligibilityResult(true, AdSuppressionReason.ALLOWED),
                                canRequestAds = true,
                                bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                                testTagPrefix = "frameless",
                                useTestPlaceholderInRobolectric = true,
                                adSizeHeightOverrideDp = computedHeight
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 320dp with 50dp creative height
        val slot320 = composeRule.onNodeWithTag("frameless_banner_slot").assertIsDisplayed()
        val bounds320 = slot320.getUnclippedBoundsInRoot()
        val host320 = composeRule.onNodeWithTag("frameless_banner_ad_host", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val pill320 = composeRule.onNodeWithTag("test_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(true, slot320.fetchSemanticsNode().config.getOrNull(AdBannerFramelessKey))
        assertEquals(50f, slot320.fetchSemanticsNode().config.getOrNull(AdBannerComputedHeightDpKey) ?: 0f, 0.1f)
        assertEquals(50f, bounds320.height.value, 0.5f)
        assertEquals(bounds320.width.value, host320.width.value, 0.5f)
        assertEquals(bounds320.top.value, host320.top.value, 0.5f)
        assertEquals(8f, (pill320.top - bounds320.bottom).value, 0.5f)
        assertEquals(pill320.left.value, bounds320.left.value, 0.5f)
        assertEquals(pill320.right.value, bounds320.right.value, 0.5f)

        // 360dp with 60dp adaptive creative height
        screenWidth = 360.dp
        computedHeight = 60
        composeRule.waitForIdle()
        val bounds360 = composeRule.onNodeWithTag("frameless_banner_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
        val pill360 = composeRule.onNodeWithTag("test_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(60f, bounds360.height.value, 0.5f)
        assertEquals(328f, bounds360.width.value, 0.5f) // 360 - 16*2
        assertEquals(8f, (pill360.top - bounds360.bottom).value, 0.5f)
        assertEquals(pill360.left.value, bounds360.left.value, 0.5f)

        // 411dp with 64dp adaptive creative height
        screenWidth = 411.dp
        computedHeight = 64
        composeRule.waitForIdle()
        val bounds411 = composeRule.onNodeWithTag("frameless_banner_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
        val pill411 = composeRule.onNodeWithTag("test_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(64f, bounds411.height.value, 0.5f)
        assertEquals(379f, bounds411.width.value, 0.5f) // 411 - 16*2
        assertEquals(8f, (pill411.top - bounds411.bottom).value, 0.5f)
        assertEquals(pill411.right.value, bounds411.right.value, 0.5f)
    }

    @Test
    fun bannerCollapsesTo0dp_whenFailedOrNotReadyOrNoConsentOrIneligibleOrImeOpen_andUpdatesScrollPadding() {
        var simulateFailed by mutableStateOf(false)
        var runtimeReady by mutableStateOf(true)
        var canRequestAds by mutableStateOf(true)
        var eligible by mutableStateOf(true)
        var imeOpen by mutableStateOf(false)
        var reportedVisible by mutableStateOf(false)
        var observedScrollBottomPadding by mutableStateOf(0.dp)

        composeRule.setContent {
            CompositionLocalProvider(LocalImeVisibleOverride provides imeOpen) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    FloatingBottomBarOverlayBox(
                        items = listOf(GlassBottomBarItem(id = "home", label = "Home", icon = Icons.Default.Home)),
                        selectedId = "home",
                        onSelect = {},
                        modifier = Modifier.width(360.dp).height(640.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            CompositionLocalProvider(LocalBottomOverlayConsumedByHost provides reportedVisible) {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    observedScrollBottomPadding = rememberScrollBottomPadding()
                                }
                            }
                            AdaptiveAdBannerSlot(
                                eligibility = AdEligibilityResult(
                                    allowed = eligible,
                                    reason = if (eligible) AdSuppressionReason.ALLOWED else AdSuppressionReason.OFFLINE
                                ),
                                canRequestAds = canRequestAds,
                                bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                                testTagPrefix = "collapse_test",
                                useTestPlaceholderInRobolectric = true,
                                forceRuntimeReadyForTest = runtimeReady,
                                simulateLoadFailedForTest = simulateFailed,
                                onSlotVisibilityChanged = { reportedVisible = it }
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Initially visible: host consumes overlay, scroll padding is only BreathingGap (12dp)
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertIsDisplayed()
        assertTrue(reportedVisible)
        assertEquals(ScrollClearanceDefaults.BreathingGap, observedScrollBottomPadding)

        // 1. Load failed -> 0.dp complete collapse, scroll padding resumes floating bar clearance
        simulateFailed = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertDoesNotExist()
        assertFalse(reportedVisible)
        assertTrue(
            "Collapsed banner must restore floating bar scroll padding without ad height",
            observedScrollBottomPadding >= GlassBottomBarDefaults.BarMaxHeight
        )

        // Restore -> visible again
        simulateFailed = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertIsDisplayed()
        assertTrue(reportedVisible)

        // 2. Runtime not ready -> 0.dp collapse
        runtimeReady = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertDoesNotExist()
        assertFalse(reportedVisible)
        runtimeReady = true
        composeRule.waitForIdle()

        // 3. Consent missing -> 0.dp collapse
        canRequestAds = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertDoesNotExist()
        assertFalse(reportedVisible)
        canRequestAds = true
        composeRule.waitForIdle()

        // 4. Ineligible / offline -> 0.dp collapse
        eligible = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertDoesNotExist()
        assertFalse(reportedVisible)
        eligible = true
        composeRule.waitForIdle()

        // 5. IME open -> 0.dp collapse
        imeOpen = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapse_test_banner_slot").assertDoesNotExist()
        assertFalse(reportedVisible)
    }

    @Test
    fun bannerRetryBackoff_widthHysteresis_andAdaptiveWidthNeverInflatesAboveHostWidth() {
        assertNull(AdBannerRetryPolicy.nextRetryDelayMs(0))
        assertEquals(30_000L, AdBannerRetryPolicy.nextRetryDelayMs(1))
        assertEquals(60_000L, AdBannerRetryPolicy.nextRetryDelayMs(2))
        assertEquals(120_000L, AdBannerRetryPolicy.nextRetryDelayMs(3))
        assertEquals(120_000L, AdBannerRetryPolicy.nextRetryDelayMs(4))
        assertEquals(120_000L, AdBannerRetryPolicy.nextRetryDelayMs(5))
        assertNull("Max 5 retries per visit", AdBannerRetryPolicy.nextRetryDelayMs(6))

        assertTrue(AdBannerRetryPolicy.canTriggerManualRetry(lastRequestAtMs = 0L, nowMs = 1_000L))
        assertFalse(AdBannerRetryPolicy.canTriggerManualRetry(lastRequestAtMs = 10_000L, nowMs = 69_999L))
        assertTrue(AdBannerRetryPolicy.canTriggerManualRetry(lastRequestAtMs = 10_000L, nowMs = 70_000L))

        // Width hysteresis (> 8dp change needed to recreate AdView)
        assertEquals(328, AdBannerRetryPolicy.resolveStableAdViewWidth(328, 336))
        assertEquals(337, AdBannerRetryPolicy.resolveStableAdViewWidth(328, 337))
        assertEquals(319, AdBannerRetryPolicy.resolveStableAdViewWidth(328, 319))

        // Adaptive banner width MUST NEVER inflate above real slot width (old bug clamped to 300dp on 296dp slot!)
        val compactSize = AdMobController.adaptiveBannerSize(composeRule.activity, widthDp = 296)
        assertTrue("Requested banner width (${compactSize.width}) must never exceed slot width 296dp", compactSize.width <= 296)

        val fallbackMetrics = AdBannerLayoutCalculator.compute(360, 16, computedAdHeightDp = 0, isSlotVisible = true)
        assertEquals(50, fallbackMetrics.slotHeightDp)
        assertEquals(0, fallbackMetrics.innerHorizontalPaddingDp)
        assertEquals(12, fallbackMetrics.outerTopMarginDp)
        val measuredMetrics = AdBannerLayoutCalculator.compute(411, 16, computedAdHeightDp = 62, isSlotVisible = true)
        assertEquals(62, measuredMetrics.slotHeightDp)
        val collapsedMetrics = AdBannerLayoutCalculator.compute(411, 16, computedAdHeightDp = 62, isSlotVisible = false)
        assertFalse(collapsedMetrics.occupiesSpace)
        assertEquals(0, collapsedMetrics.slotHeightDp)
    }

    // =========================================================================
    // PART 3 — BANNER ALLOWLIST (EXACTLY 8 ROUTES: 5 HUBS + 3 BROWSE-ONLY)
    // =========================================================================

    @Test
    fun bannerAllowList_containsExactly5HubsAnd3BrowseOnlyRoutes_forbidsSensitiveAndSettingsRoutes() {
        val allowedRoutes = listOf(
            AppRoutes.ROUTE_DASHBOARD,
            AppRoutes.ROUTE_SECTION_STUDENTS,
            AppRoutes.ROUTE_SECTION_ACADEMICS,
            AppRoutes.ROUTE_SECTION_FINANCE,
            AppRoutes.ROUTE_SECTION_MANAGE,
            AppRoutes.ROUTE_STUDENT_REGISTER,
            AppRoutes.ROUTE_PENDING_MARKS,
            AppRoutes.ROUTE_RESULT_ANALYSIS
        )
        assertEquals(8, allowedRoutes.size)
        allowedRoutes.forEach { route ->
            val surface = AdBannerAllowList.surfaceForRoute(route)
            assertNotNull("Route $route must map to an allowed banner surface", surface)
            assertTrue("Surface $surface must allow banners", surface!!.allowsBanner)
        }

        val forbiddenRoutes = listOf(
            AppRoutes.ROUTE_MARKS,
            AppRoutes.ROUTE_STUDENT_ATTENDANCE,
            AppRoutes.ROUTE_TEACHER_ATTENDANCE,
            AppRoutes.ROUTE_FEE_MANAGEMENT,
            AppRoutes.ROUTE_FEE_REGISTER,
            AppRoutes.ROUTE_FEE_POLICY_RULES,
            AppRoutes.ROUTE_CASH_BOOK,
            AppRoutes.ROUTE_SALARY,
            AppRoutes.ROUTE_CERTIFICATES,
            AppRoutes.ROUTE_SETTINGS,
            AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION,
            AppRoutes.ROUTE_REPORTS,
            AppRoutes.ROUTE_MARKSHEET_REGISTER,
            AppRoutes.ROUTE_BULK_IMPORT,
            AppRoutes.ROUTE_SCHOOLS
        )
        forbiddenRoutes.forEach { route ->
            assertNull("Sensitive/form/money/settings route $route must NEVER show banners", AdBannerAllowList.surfaceForRoute(route))
        }
    }

    // =========================================================================
    // PART 4 — NATURAL-BREAK INTERSTITIAL CAPS & RULES
    // =========================================================================

    @Test
    fun interstitialCapPolicy_enforcesWarmup_minGap_dailyMax_dateRollover_screenSession_andExclusions() {
        val day1 = "2026-12-09"
        val day2 = "2026-12-10"
        val launchMs = nowMs - 10L * 60_000L // launched 10m ago
        val baseCap = InterstitialCapState(
            firstSessionOfDayStartMs = launchMs,
            firstSessionLocalDate = day1,
            lastShownMs = 0L,
            dailyShownCount = 0,
            dailyLocalDate = day1,
            shownInCurrentScreenSession = false
        )
        val baseMoment = InterstitialMomentContext(
            reason = AdNaturalBreakReason.PDF_SHARED_OR_SAVED_RETURN,
            appLaunchMs = launchMs
        )

        fun eval(
            moment: InterstitialMomentContext = baseMoment,
            sub: OrgSubscription = OrgSubscription.DEFAULT_FREE,
            rewarded: RewardedAdFreeState = RewardedAdFreeState.EMPTY,
            remote: RemoteAdsConfig = RemoteAdsConfig(),
            units: AdUnitIdsConfig = AdUnitIdsConfig.OFFICIAL_TEST,
            cap: InterstitialCapState = baseCap,
            online: Boolean = true,
            consent: Boolean = true,
            localNow: Long = nowMs,
            localDate: String = day1
        ) = InterstitialCapPolicy.evaluate(
            moment = moment,
            effectiveSubscription = sub,
            rewardedState = rewarded,
            remoteConfig = remote,
            unitIds = units,
            capState = cap,
            isOnline = online,
            canRequestAdsFromConsent = consent,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = nowMs,
            localNowMs = localNow,
            localDate = localDate
        )

        // Happy path for all 4 natural-break triggers
        AdNaturalBreakReason.entries.forEach { reason ->
            assertTrue("$reason must be allowed when all caps met", eval(moment = baseMoment.copy(reason = reason)).allowed)
        }

        // First 30s post launch blocked
        assertEquals(InterstitialBlockReason.UNSAFE_MOMENT, eval(moment = baseMoment.copy(appLaunchMs = nowMs - 10_000L)).reason)

        // First 3 min of first session of day blocked
        val earlySessionCap = baseCap.copy(firstSessionOfDayStartMs = nowMs - 120_000L)
        assertEquals(InterstitialBlockReason.FIRST_SESSION_WARMUP_GRACE, eval(cap = earlySessionCap).reason)

        // Min gap 10 min enforced (M15)
        val shown2mAgo = baseCap.copy(lastShownMs = nowMs - 120_000L, dailyShownCount = 1)
        assertEquals(InterstitialBlockReason.MIN_GAP_NOT_ELAPSED, eval(cap = shown2mAgo).reason)
        val shown9mAgo = baseCap.copy(lastShownMs = nowMs - 540_000L, dailyShownCount = 1)
        assertEquals(InterstitialBlockReason.MIN_GAP_NOT_ELAPSED, eval(cap = shown9mAgo).reason)
        val shown11mAgo = baseCap.copy(lastShownMs = nowMs - 660_000L, dailyShownCount = 1)
        assertTrue(eval(cap = shown11mAgo).allowed)

        // No user-facing daily cap: 4+ shows are allowed; silent 100/day safety cap protects & resets on next local day
        val fourShownSameDay = baseCap.copy(lastShownMs = nowMs - 660_000L, dailyShownCount = 4, dailyLocalDate = day1)
        assertTrue("M15 removes user daily cap above 4 shows/day", eval(cap = fourShownSameDay, localDate = day1).allowed)
        val silentSafetyMaxedDay1 = baseCap.copy(
            lastShownMs = nowMs - 660_000L,
            dailyShownCount = InterstitialCapPolicy.SILENT_SAFETY_DAILY_CAP,
            dailyLocalDate = day1
        )
        assertEquals(InterstitialBlockReason.DAILY_CAP_REACHED, eval(cap = silentSafetyMaxedDay1, localDate = day1).reason)
        assertTrue(
            "Silent safety cap resets on new local date",
            eval(
                cap = silentSafetyMaxedDay1.copy(firstSessionLocalDate = day2, firstSessionOfDayStartMs = nowMs - 660_000L),
                localDate = day2
            ).allowed
        )

        // Max 1 per screen session
        assertEquals(InterstitialBlockReason.SCREEN_SESSION_CAP, eval(cap = baseCap.copy(shownInCurrentScreenSession = true)).reason)

        // Context exclusions
        assertEquals(InterstitialBlockReason.PARENT_FLOW_FORBIDDEN, eval(moment = baseMoment.copy(isParentFlow = true)).reason)
        assertEquals(InterstitialBlockReason.UNSAFE_MOMENT, eval(moment = baseMoment.copy(isExitingApp = true)).reason)
        assertEquals(InterstitialBlockReason.UNSAFE_MOMENT, eval(moment = baseMoment.copy(isTypingOrEditing = true)).reason)
        assertEquals(InterstitialBlockReason.UNSAFE_MOMENT, eval(moment = baseMoment.copy(isPaymentOrReceiptInProgress = true)).reason)
        assertEquals(InterstitialBlockReason.UNSAFE_MOMENT, eval(moment = baseMoment.copy(isDialogOrAppLockOpen = true)).reason)
        assertEquals(
            InterstitialBlockReason.EXTERNAL_INTERACTION_COOLDOWN,
            eval(moment = baseMoment.copy(lastExternalInteractionReturnMs = nowMs - 5_000L)).reason
        )
        assertTrue(
            "After 10s external cooldown expires, interstitial allowed again",
            eval(moment = baseMoment.copy(lastExternalInteractionReturnMs = nowMs - 11_000L)).allowed
        )

        // Plan, consent, offline, remote config overrides (deprecated adsInterstitialMaxPerDay is ignored)
        assertEquals(InterstitialBlockReason.SUBSCRIPTION_ACTIVE, eval(sub = OrgSubscription(status = OrgSubscriptionStatus.ACTIVE)).reason)
        assertEquals(InterstitialBlockReason.CONSENT_NOT_GRANTED, eval(consent = false).reason)
        assertEquals(InterstitialBlockReason.OFFLINE, eval(online = false).reason)
        assertEquals(InterstitialBlockReason.REMOTE_DISABLED, eval(remote = RemoteAdsConfig(adsInterstitialEnabled = false)).reason)
        @Suppress("DEPRECATION")
        val ignoredDailyCapConfig = RemoteAdsConfig(adsInterstitialMaxPerDay = 0)
        assertEquals(InterstitialBlockReason.ALLOWED, eval(remote = ignoredDailyCapConfig).reason)
        assertEquals(InterstitialBlockReason.MISSING_OR_INVALID_AD_IDS, eval(units = AdUnitIdsConfig.OFFICIAL_TEST.copy(interstitialId = "")).reason)
    }

    // =========================================================================
    // PART 5 — CONSERVATIVE COLD-START APP-OPEN POLICY
    // =========================================================================

    @Test
    fun appOpenCapPolicy_strictlyReturningUserColdStart_cachedFreeOnly_4hGap_preloadedOnly() {
        val baseInput = AppOpenEligibilityInput(
            isColdStart = true,
            launchCount = 2,
            previousAppVersionCode = 10,
            currentAppVersionCode = 10,
            isReturningFromExternalOrSystemUi = false,
            isAppLocked = false,
            hasUserAlreadyNavigated = false,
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
            serverNowMs = nowMs,
            localNowMs = nowMs
        )

        assertTrue(AppOpenCapPolicy.evaluate(baseInput).allowed)
        assertEquals(AppOpenBlockReason.FIRST_LAUNCH_EVER, AppOpenCapPolicy.evaluate(baseInput.copy(launchCount = 1)).reason)
        assertEquals(AppOpenBlockReason.AFTER_APP_UPDATE, AppOpenCapPolicy.evaluate(baseInput.copy(previousAppVersionCode = 9)).reason)
        assertEquals(AppOpenBlockReason.NOT_COLD_START, AppOpenCapPolicy.evaluate(baseInput.copy(isColdStart = false)).reason)
        assertEquals(AppOpenBlockReason.EXTERNAL_OR_SYSTEM_RETURN, AppOpenCapPolicy.evaluate(baseInput.copy(isReturningFromExternalOrSystemUi = true)).reason)
        assertEquals(AppOpenBlockReason.APP_LOCKED_OR_NAVIGATED, AppOpenCapPolicy.evaluate(baseInput.copy(isAppLocked = true)).reason)
        assertEquals(AppOpenBlockReason.APP_LOCKED_OR_NAVIGATED, AppOpenCapPolicy.evaluate(baseInput.copy(hasUserAlreadyNavigated = true)).reason)
        assertEquals(AppOpenBlockReason.PARENT_FLOW_FORBIDDEN, AppOpenCapPolicy.evaluate(baseInput.copy(isParentFlow = true)).reason)
        assertEquals(AppOpenBlockReason.SUBSCRIPTION_STATE_UNKNOWN, AppOpenCapPolicy.evaluate(baseInput.copy(cachedSubscriptionKnown = false)).reason)
        assertEquals(AppOpenBlockReason.SUBSCRIPTION_ACTIVE, AppOpenCapPolicy.evaluate(baseInput.copy(cachedSubscription = OrgSubscription(status = OrgSubscriptionStatus.ACTIVE))).reason)
        assertEquals(AppOpenBlockReason.NOT_PRELOADED, AppOpenCapPolicy.evaluate(baseInput.copy(isAdAlreadyLoaded = false)).reason)
        assertEquals(AppOpenBlockReason.CONSENT_NOT_GRANTED, AppOpenCapPolicy.evaluate(baseInput.copy(canRequestAdsFromConsent = false)).reason)
        assertEquals(AppOpenBlockReason.OFFLINE, AppOpenCapPolicy.evaluate(baseInput.copy(isOnline = false)).reason)
        assertEquals(AppOpenBlockReason.REMOTE_DISABLED, AppOpenCapPolicy.evaluate(baseInput.copy(remoteConfig = RemoteAdsConfig(adsAppOpenEnabled = false))).reason)
        assertEquals(AppOpenBlockReason.MISSING_OR_INVALID_AD_IDS, AppOpenCapPolicy.evaluate(baseInput.copy(unitIds = AdUnitIdsConfig.OFFICIAL_TEST.copy(appOpenId = ""))).reason)

        // > 30 minute gap enforced (M15); allowed on cold start OR foreground return
        val shown29mAgo = baseInput.copy(lastShownMs = nowMs - 29L * 60_000L)
        assertEquals(AppOpenBlockReason.MIN_GAP_NOT_ELAPSED, AppOpenCapPolicy.evaluate(shown29mAgo).reason)
        val shownExactly30mAgo = baseInput.copy(lastShownMs = nowMs - 30L * 60_000L)
        assertEquals(AppOpenBlockReason.MIN_GAP_NOT_ELAPSED, AppOpenCapPolicy.evaluate(shownExactly30mAgo).reason)
        val shown31mAgo = baseInput.copy(lastShownMs = nowMs - 31L * 60_000L)
        assertTrue(AppOpenCapPolicy.evaluate(shown31mAgo).allowed)
        val foregroundResumeAllowed = baseInput.copy(
            isColdStart = false,
            isForegroundResume = true,
            hasUserAlreadyNavigated = true,
            lastShownMs = nowMs - 31L * 60_000L
        )
        assertTrue(AppOpenCapPolicy.evaluate(foregroundResumeAllowed).allowed)
    }

    // =========================================================================
    // PART 6 — NATIVE ADVANCED PLACEMENT & COMPOSE CARD (EN + HI, 320dp 1.3x)
    // =========================================================================

    @Test
    fun nativeAdPlacementPolicy_firstAfter8_every15_max3_disabledOnSearchFilterOrSelection() {
        assertEquals(emptyList<Int>(), NativeAdPlacementPolicy.computeAfterItemIndices(7, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false))
        assertEquals(listOf(7), NativeAdPlacementPolicy.computeAfterItemIndices(8, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false))
        assertEquals(listOf(7), NativeAdPlacementPolicy.computeAfterItemIndices(22, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false))
        assertEquals(listOf(7, 22), NativeAdPlacementPolicy.computeAfterItemIndices(23, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false))
        assertEquals(listOf(7, 22, 37), NativeAdPlacementPolicy.computeAfterItemIndices(38, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false))
        assertEquals(listOf(7, 22, 37), NativeAdPlacementPolicy.computeAfterItemIndices(200, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false))

        val items = (1..45).toList()
        val interleaved = NativeAdPlacementPolicy.interleave(items, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = false)
        val adSlots = interleaved.mapIndexedNotNull { idx, row ->
            if (row is NativeInterleavedRow.NativeAdSlot) idx to row.slotIndex else null
        }
        assertEquals(3, adSlots.size)
        // First ad appears right after item 8 (at interleaved position 8)
        assertEquals(8 to 0, adSlots[0])

        // Disabled when searching/filtering or in selection mode
        val whileSearching = NativeAdPlacementPolicy.interleave(items, isEligible = true, isSearchingOrFiltering = true, isSelectionMode = false)
        assertTrue(whileSearching.none { it is NativeInterleavedRow.NativeAdSlot })
        val whileSelecting = NativeAdPlacementPolicy.interleave(items, isEligible = true, isSearchingOrFiltering = false, isSelectionMode = true)
        assertTrue(whileSelecting.none { it is NativeInterleavedRow.NativeAdSlot })

        // Eligibility checks
        val ok = NativeAdPlacementPolicy.evaluateEligibility(
            listKey = "student_register",
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            canRequestAdsFromConsent = true,
            isSearchingOrFiltering = false,
            isSelectionMode = false,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = nowMs
        )
        assertTrue(ok.allowed)
        assertEquals(
            AdSuppressionReason.SURFACE_FORBIDDEN,
            NativeAdPlacementPolicy.evaluateEligibility(
                listKey = "student_register",
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                isSearchingOrFiltering = true,
                isSelectionMode = false,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs
            ).reason
        )
        assertEquals(
            AdSuppressionReason.SURFACE_FORBIDDEN,
            NativeAdPlacementPolicy.evaluateEligibility(
                listKey = "student_register",
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                isSearchingOrFiltering = false,
                isSelectionMode = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs
            ).reason
        )
    }

    @Test
    fun nativeListAdCard_320dp_font1_3_hindiAndEnglish_showsClearAdBadgeAnd48dpCta() {
        var isHindi by mutableStateOf(false)
        val sampleAssets = NativeAdDisplayAssets(
            headline = "School Notebook Bundle Offer",
            body = "Durable ruled notebooks for all classes with fast doorstep delivery.",
            callToAction = "Learn More",
            advertiser = "Test Advertiser",
            hasMediaPlaceholder = true
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        NativeListAdCard(
                            nativeAd = null,
                            isHindi = isHindi,
                            assetsOverride = sampleAssets,
                            testTag = "test_native_card"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val cardBounds = composeRule.onNodeWithTag("test_native_card").assertIsDisplayed().getUnclippedBoundsInRoot()
        val ctaBounds = composeRule.onNodeWithTag("test_native_card_content_cta", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Native ad card must fit 320dp width", cardBounds.right <= 320.5.dp)
        assertTrue("Native CTA touch target must be >= 48dp", ctaBounds.height >= 47.5.dp)
        assertTrue(composeRule.onAllNodesWithText("Ad", substring = false, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())

        isHindi = true
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("विज्ञापन", substring = false, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    // =========================================================================
    // PART 8 — FULL ELIGIBILITY DECISION MATRIX (MATCHES docs/ADS_ELIGIBILITY.md)
    // =========================================================================

    @Test
    fun eligibilityDecisionMatrix_matchesDocsAcrossAllPlansAndStates() {
        val activeReward = RewardedAdFreeState(
            adFreeUntilMs = nowMs + 3_600_000L,
            window = RewardedAdsWindow(windowStartAtMs = nowMs - 60_000L, countInWindow = 1)
        )

        fun subForPlanState(planState: SchoolPlanState): OrgSubscription {
            val status = OrgPlanStatusSnapshot(
                currentPlan = if (planState == SchoolPlanState.FREE || planState == SchoolPlanState.EXPIRED) SchoolPlanTier.AARAMBH else SchoolPlanTier.VIKAS,
                state = planState,
                activeChildCount = 120,
                currentLimit = 200,
                suppressesAllAds = planState.suppressesAllAds
            )
            return SchoolPlanEngine.mergePlanWithOrgSubscriptionForAds(
                orgSubscription = OrgSubscription.DEFAULT_FREE,
                planStatus = status,
                isDebugBuild = false,
                debugSimulation = com.example.domain.DebugSubscriptionSimulation.FOLLOW_SERVER
            )
        }

        val planCases = mapOf(
            SchoolPlanState.FREE to true,
            SchoolPlanState.TRIAL_7D to false,
            SchoolPlanState.ACTIVE_PAID to false,
            SchoolPlanState.EXPIRED_GRACE to false,
            SchoolPlanState.EXPIRED to true
        )

        planCases.forEach { (planState, shouldAllowAds) ->
            val sub = subForPlanState(planState)
            val banner = AdsPolicyEngine.evaluateBanner(
                surface = AdScreenSurface.TODAY_HOME,
                effectiveSubscription = sub,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs
            )
            assertEquals("Banner for $planState", shouldAllowAds, banner.allowed)

            val interstitial = InterstitialCapPolicy.evaluate(
                moment = InterstitialMomentContext(AdNaturalBreakReason.PDF_SHARED_OR_SAVED_RETURN, appLaunchMs = nowMs - 600_000L),
                effectiveSubscription = sub,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                capState = InterstitialCapState(firstSessionOfDayStartMs = nowMs - 600_000L, firstSessionLocalDate = "2026-12-09"),
                isOnline = true,
                canRequestAdsFromConsent = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs,
                localNowMs = nowMs,
                localDate = "2026-12-09"
            )
            assertEquals("Interstitial for $planState", shouldAllowAds, interstitial.allowed)

            val appOpen = AppOpenCapPolicy.evaluate(
                AppOpenEligibilityInput(
                    isColdStart = true,
                    launchCount = 3,
                    previousAppVersionCode = 5,
                    currentAppVersionCode = 5,
                    isReturningFromExternalOrSystemUi = false,
                    isAppLocked = false,
                    hasUserAlreadyNavigated = false,
                    isParentFlow = false,
                    cachedSubscriptionKnown = true,
                    cachedSubscription = sub,
                    rewardedState = RewardedAdFreeState.EMPTY,
                    remoteConfig = RemoteAdsConfig(),
                    unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                    isOnline = true,
                    canRequestAdsFromConsent = true,
                    isAdAlreadyLoaded = true,
                    lastShownMs = 0L,
                    firstInstallServerMs = oldInstallMs,
                    serverNowMs = nowMs,
                    localNowMs = nowMs
                )
            )
            assertEquals("AppOpen for $planState", shouldAllowAds, appOpen.allowed)

            val native = NativeAdPlacementPolicy.evaluateEligibility(
                listKey = "student_register",
                effectiveSubscription = sub,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                isSearchingOrFiltering = false,
                isSelectionMode = false,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs
            )
            assertEquals("Native for $planState", shouldAllowAds, native.allowed)
        }

        // Rewarded ad-free time blocks all 4 ad formats
        val freeSub = subForPlanState(SchoolPlanState.FREE)
        assertFalse(
            AdsPolicyEngine.evaluateBanner(
                surface = AdScreenSurface.TODAY_HOME,
                effectiveSubscription = freeSub,
                rewardedState = activeReward,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs
            ).allowed
        )
        assertFalse(
            NativeAdPlacementPolicy.evaluateEligibility(
                listKey = "fee_reports_dues",
                effectiveSubscription = freeSub,
                rewardedState = activeReward,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                canRequestAdsFromConsent = true,
                isSearchingOrFiltering = false,
                isSelectionMode = false,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = nowMs
            ).allowed
        )
    }

    // =========================================================================
    // PART 1 — DEBUG DIAGNOSTICS FORMATTING & SETTINGS RENDER
    // =========================================================================

    @Test
    fun debugDiagnostics_formatsAllStates_andRendersInDebugBuilds() {
        assertEquals("ELIGIBLE", AdFormatDiagnostic(AdFormat.BANNER, AdDiagnosticStage.ELIGIBLE).formatStatusLine())
        assertEquals("HIDDEN (OFFLINE)", AdFormatDiagnostic(AdFormat.BANNER, AdDiagnosticStage.HIDDEN, reason = "OFFLINE").formatStatusLine())
        assertEquals("LOADING", AdFormatDiagnostic(AdFormat.INTERSTITIAL, AdDiagnosticStage.LOADING).formatStatusLine())
        assertEquals(
            "FAILED (3, No fill)",
            AdFormatDiagnostic(AdFormat.BANNER, AdDiagnosticStage.FAILED, errorCode = 3, errorMessage = "No fill").formatStatusLine()
        )
        assertEquals(
            "LOADED (328x60)",
            AdFormatDiagnostic(AdFormat.BANNER, AdDiagnosticStage.LOADED, widthDp = 328, heightDp = 60).formatStatusLine()
        )

        AdDiagnosticsStore.recordLoaded(AdFormat.BANNER, widthDp = 328, heightDp = 60)
        AdDiagnosticsStore.recordHidden(AdFormat.APP_OPEN, reason = "FIRST_LAUNCH_EVER")

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                Box(modifier = Modifier.width(320.dp)) {
                    DebugAdsDiagnosticsSection(isHindi = false)
                }
            }
        }
        composeRule.waitForIdle()
        if (BuildConfig.DEBUG) {
            composeRule.onNodeWithTag("debug_ads_diagnostics_section").assertIsDisplayed()
            composeRule.onNodeWithTag("debug_ad_diag_banner").assertIsDisplayed()
            composeRule.onNodeWithTag("debug_ad_diag_interstitial").assertIsDisplayed()
            composeRule.onNodeWithTag("debug_ad_diag_app_open").assertIsDisplayed()
            composeRule.onNodeWithTag("debug_ad_diag_native").assertIsDisplayed()
        }
    }

    // =========================================================================
    // ARCHITECTURE GUARDS — SDK ISOLATION, NO HARDCODED RELEASE IDS, NO TOAST/COLORS
    // =========================================================================

    @Test
    fun architectureGuard_adSdkIsolated_noHardcodedReleaseUnitIds_noToastOrHexColorsInNewAdFiles() {
        val root = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (File(cwd, "app/src/main/java").exists()) cwd else cwd.parentFile ?: cwd
        }
        val mainJavaDir = File(root, "app/src/main/java/com/example")
        val allowedAdSdkFiles = setOf(
            "AdMobController.kt",
            "AdDiagnosticsStore.kt",
            "AdTriggers.kt",
            "NativeAdController.kt",
            "AdsComponents.kt",
            "NativeAdCard.kt"
        )
        val sdkViolations = mutableListOf<String>()
        val realUnitIdViolations = mutableListOf<String>()
        val realAdUnitRegex = Regex("""ca-app-pub-(?!3940256099942544)\d{16}/\d{10}""")

        mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                if (file.name !in allowedAdSdkFiles && text.contains("import com.google.android.gms.ads.")) {
                    sdkViolations += file.relativeTo(mainJavaDir).path
                }
                if (realAdUnitRegex.containsMatchIn(text)) {
                    realUnitIdViolations += file.relativeTo(mainJavaDir).path
                }
            }

        assertTrue("Google Mobile Ads SDK imports must stay isolated to ads/ & ad slot UI helpers: $sdkViolations", sdkViolations.isEmpty())
        assertTrue("No hardcoded production AdMob unit IDs allowed in source: $realUnitIdViolations", realUnitIdViolations.isEmpty())

        // New ad UI files must not use Toast/Snackbar or hardcoded Color(0x...) hex literals
        listOf("ui/NativeAdCard.kt", "ui/QuickRewardOptInPanel.kt").forEach { relPath ->
            val newUiFile = File(mainJavaDir, relPath)
            val newUiText = newUiFile.readText()
            assertFalse("$relPath must not use Toast", newUiText.contains("Toast.makeText"))
            assertFalse("$relPath must not use Snackbar", newUiText.contains("Snackbar"))
            assertFalse("$relPath must use theme colour roles only (no hardcoded hex Color)", Regex("""Color\(0x[0-9A-Fa-f]+\)""").containsMatchIn(newUiText))
        }

        // Verify docs exist
        assertTrue("docs/ADS_ELIGIBILITY.md must exist", File(root, "docs/ADS_ELIGIBILITY.md").exists())
        assertTrue("docs/ADS_POLICY_AND_PLACEMENTS.md must exist", File(root, "docs/ADS_POLICY_AND_PLACEMENTS.md").exists())
        assertTrue("docs/ADS_REMOTE_CONFIG_KEYS.md must exist", File(root, "docs/ADS_REMOTE_CONFIG_KEYS.md").exists())
    }
}
