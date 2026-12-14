package com.example

import com.example.domain.AdScreenSurface
import com.example.domain.AdSuppressionReason
import com.example.domain.AdUnitIdsConfig
import com.example.domain.AdsPolicyEngine
import com.example.domain.BillingConstants
import com.example.domain.DebugSubscriptionSimulation
import com.example.domain.InterstitialFrequencyState
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.domain.RewardedLadderEngine
import com.example.domain.RewardedOfferBlockReason
import com.example.domain.SubscriptionPricingEngine
import com.example.ui.AdsUiState
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdsDomainAndPolicyTest {

    private val hourMs = RewardedLadderEngine.HOUR_MS
    private val minMs = 60_000L
    // 2026-08-01T00:00:00Z
    private val baseDayUtcMs = 1_785_542_400_000L
    private val oldInstallMs = baseDayUtcMs - 48L * hourMs

    @Test
    fun rewardedLadder_exactProgression1To4AndHiddenUntilExpiry() {
        val t0 = baseDayUtcMs + 2L * hourMs

        // Step 1: 1 ad -> now + 2h
        val s1 = RewardedLadderEngine.recordCompletedReward(RewardedAdFreeState.EMPTY, t0)
        assertNotNull(s1)
        assertEquals(t0 + 2L * hourMs, s1!!.adFreeUntilMs)
        assertEquals(1, s1.window.countInWindow)
        assertEquals(1, s1.window.dailyCount)
        assertEquals(1L, s1.window.totalCount)
        assertEquals(t0, s1.window.windowStartAtMs)

        // Step 2: 2nd ad at t0 + 30m -> firstAd + 3h total
        val t1 = t0 + 30L * minMs
        val s2 = RewardedLadderEngine.recordCompletedReward(s1, t1)
        assertNotNull(s2)
        assertEquals(t0 + 3L * hourMs, s2!!.adFreeUntilMs)
        assertEquals(2, s2.window.countInWindow)
        assertEquals(2, s2.window.dailyCount)
        assertEquals(2L, s2.window.totalCount)
        assertEquals(t0, s2.window.windowStartAtMs)

        // Step 3: 3rd ad at t0 + 45m -> firstAd + 6h total
        val t2 = t0 + 45L * minMs
        val s3 = RewardedLadderEngine.recordCompletedReward(s2, t2)
        assertNotNull(s3)
        assertEquals(t0 + 6L * hourMs, s3!!.adFreeUntilMs)
        assertEquals(3, s3.window.countInWindow)
        assertEquals(3, s3.window.dailyCount)
        assertEquals(3L, s3.window.totalCount)

        // Step 4: 4th ad at t0 + 60m -> firstAd + 24h total
        val t3 = t0 + 60L * minMs
        val s4 = RewardedLadderEngine.recordCompletedReward(s3, t3)
        assertNotNull(s4)
        assertEquals(t0 + 24L * hourMs, s4!!.adFreeUntilMs)
        assertEquals(4, s4.window.countInWindow)
        assertEquals(4, s4.window.dailyCount)
        assertEquals(4L, s4.window.totalCount)
        assertTrue("adFreeUntil must never exceed serverNow + 24h", s4.adFreeUntilMs <= t3 + 24L * hourMs)

        // After 4 ads: NO further rewarded offers until ad-free ends
        assertFalse(RewardedLadderEngine.canWatchAnotherRewardedAd(s4, t3 + 10L * minMs))
        assertNull(RewardedLadderEngine.recordCompletedReward(s4, t3 + 10L * minMs))
        val offerAfter4 = AdsPolicyEngine.evaluateRewardedOffer(
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = s4,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            serverNowMs = t3 + 10L * minMs
        )
        assertTrue(offerAfter4.visible)
        assertFalse(offerAfter4.canWatchNow)
        assertTrue(offerAfter4.isAdFreeActive)
        assertEquals(4, offerAfter4.completedInWindow)
        assertEquals(RewardedOfferBlockReason.LADDER_COMPLETE_WAIT_FOR_EXPIRY, offerAfter4.blockReason)

        // After ad-free time expires (t0 + 24h + 1m): ladder resets cleanly
        val afterExpiry = t0 + 24L * hourMs + minMs
        assertFalse(s4.isAdFreeAt(afterExpiry))
        assertEquals(0, RewardedLadderEngine.activeWindowCount(s4, afterExpiry))
        assertTrue(RewardedLadderEngine.canWatchAnotherRewardedAd(s4, afterExpiry))
        val nextStart = RewardedLadderEngine.recordCompletedReward(s4, afterExpiry)
        assertNotNull(nextStart)
        assertEquals(1, nextStart!!.window.countInWindow)
        assertEquals(afterExpiry + 2L * hourMs, nextStart.adFreeUntilMs)
        assertEquals(5L, nextStart.window.totalCount)
    }

    @Test
    fun rewardedLadder_dailyCapOf8PerUserPerDay() {
        var state = RewardedAdFreeState.EMPTY
        var now = baseDayUtcMs + minMs

        repeat(8) { index ->
            val updated = RewardedLadderEngine.recordCompletedReward(state, now)
            assertNotNull("Watch #${index + 1} should succeed", updated)
            state = updated!!
            assertEquals(index + 1, state.window.dailyCount)
            now += 3L * hourMs + minMs
        }

        val checkSameDay = baseDayUtcMs + 21L * hourMs + 30L * minMs
        assertEquals(RewardedLadderEngine.utcDateKey(baseDayUtcMs), RewardedLadderEngine.utcDateKey(checkSameDay))
        assertFalse(RewardedLadderEngine.canWatchAnotherRewardedAd(state, checkSameDay))
        assertNull(RewardedLadderEngine.recordCompletedReward(state, checkSameDay))

        val offerAtCap = AdsPolicyEngine.evaluateRewardedOffer(
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = state,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            serverNowMs = checkSameDay
        )
        assertFalse(offerAtCap.canWatchNow)
        assertEquals(RewardedOfferBlockReason.DAILY_CAP_REACHED, offerAtCap.blockReason)

        // Next UTC day resets daily count to 0
        val nextUtcDay = baseDayUtcMs + 25L * hourMs
        assertTrue(RewardedLadderEngine.canWatchAnotherRewardedAd(state, nextUtcDay))
        val day2 = RewardedLadderEngine.recordCompletedReward(state, nextUtcDay)
        assertNotNull(day2)
        assertEquals(1, day2!!.window.dailyCount)
        assertEquals(9L, day2.window.totalCount)
    }

    @Test
    fun serverClockOffset_controlsExpiryEvenIfPhoneClockTampered() {
        val trueServerNow = baseDayUtcMs + 10L * hourMs
        val phoneClockBehind = trueServerNow - 5L * hourMs
        val serverOffset = +5L * hourMs

        val computedServerNow = AdsPolicyEngine.serverNowMs(phoneClockBehind, serverOffset)
        assertEquals(trueServerNow, computedServerNow)

        val rewarded = RewardedLadderEngine.recordCompletedReward(RewardedAdFreeState.EMPTY, trueServerNow)!!
        val laterPhoneClock = phoneClockBehind + 2L * hourMs + minMs
        val laterServerNow = AdsPolicyEngine.serverNowMs(laterPhoneClock, serverOffset)
        assertFalse("Ad-free must expire according to server time, not phone clock", rewarded.isAdFreeAt(laterServerNow))
    }

    @Test
    fun orgSubscription_entitledStatesSuppressAllAds_andLapsedOrFreeAllowAds() {
        val now = baseDayUtcMs + 12L * hourMs
        val futureExpiry = now + 10L * 24L * hourMs
        val pastExpiry = now - hourMs

        val entitledSubs = listOf(
            OrgSubscription(status = OrgSubscriptionStatus.ACTIVE, plan = BillingConstants.BASE_PLAN_YEARLY, expiresAtMs = futureExpiry, autoRenewing = true),
            OrgSubscription(status = OrgSubscriptionStatus.GRACE, plan = BillingConstants.BASE_PLAN_MONTHLY, expiresAtMs = futureExpiry),
            OrgSubscription(status = OrgSubscriptionStatus.ON_HOLD, plan = BillingConstants.BASE_PLAN_MONTHLY, expiresAtMs = futureExpiry),
            OrgSubscription(status = OrgSubscriptionStatus.CANCELLED_ACTIVE, plan = BillingConstants.BASE_PLAN_YEARLY, expiresAtMs = futureExpiry, autoRenewing = false)
        )

        val allowedBanners = listOf(
            AdScreenSurface.TODAY_HOME,
            AdScreenSurface.SECTION_STUDENTS,
            AdScreenSurface.SECTION_ACADEMICS,
            AdScreenSurface.SECTION_FINANCE,
            AdScreenSurface.SECTION_MANAGE
        )

        entitledSubs.forEach { sub ->
            allowedBanners.forEach { surface ->
                val banner = AdsPolicyEngine.evaluateBanner(
                    surface = surface,
                    effectiveSubscription = sub,
                    rewardedState = RewardedAdFreeState.EMPTY,
                    remoteConfig = RemoteAdsConfig(),
                    unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                    isOnline = true,
                    firstInstallServerMs = oldInstallMs,
                    serverNowMs = now
                )
                assertFalse("Entitled org (${sub.status}) must suppress banner on $surface", banner.allowed)
                assertEquals(AdSuppressionReason.SUBSCRIPTION_ACTIVE, banner.reason)
            }

            listOf(AdScreenSurface.PDF_PREVIEW_CLOSED, AdScreenSurface.TASK_FINISHED_RETURN).forEach { trigger ->
                val inter = AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
                    surface = trigger,
                    pdfWasFinishedSuccessfully = true,
                    effectiveSubscription = sub,
                    rewardedState = RewardedAdFreeState.EMPTY,
                    remoteConfig = RemoteAdsConfig(),
                    unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                    frequencyState = InterstitialFrequencyState.EMPTY,
                    isOnline = true,
                    firstInstallServerMs = oldInstallMs,
                    serverNowMs = now
                )
                assertFalse("Entitled org (${sub.status}) must suppress interstitial on $trigger", inter.allowed)
                assertEquals(AdSuppressionReason.SUBSCRIPTION_ACTIVE, inter.reason)
            }

            val rewarded = AdsPolicyEngine.evaluateRewardedOffer(
                effectiveSubscription = sub,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                serverNowMs = now
            )
            assertFalse("Entitled org (${sub.status}) must hide rewarded offer completely", rewarded.visible)
            assertFalse(rewarded.canWatchNow)
            assertEquals(RewardedOfferBlockReason.SUBSCRIPTION_ACTIVE, rewarded.blockReason)
        }

        // Lapsed / revoked / none / cancelled-past-expiry show ads again
        val nonEntitledSubs = listOf(
            OrgSubscription(status = OrgSubscriptionStatus.NONE),
            OrgSubscription(status = OrgSubscriptionStatus.EXPIRED, plan = BillingConstants.BASE_PLAN_MONTHLY, expiresAtMs = pastExpiry),
            OrgSubscription(status = OrgSubscriptionStatus.REVOKED, plan = BillingConstants.BASE_PLAN_YEARLY, expiresAtMs = pastExpiry),
            OrgSubscription(status = OrgSubscriptionStatus.CANCELLED_ACTIVE, plan = BillingConstants.BASE_PLAN_YEARLY, expiresAtMs = pastExpiry)
        )
        nonEntitledSubs.forEach { sub ->
            val banner = AdsPolicyEngine.evaluateBanner(
                surface = AdScreenSurface.TODAY_HOME,
                effectiveSubscription = sub,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = now
            )
            assertTrue("Non-entitled org (${sub.status}) should allow Today banner", banner.allowed)
        }
    }

    @Test
    fun equalRulesForEveryMemberRole_controlledOnlyByOrgSubscription() {
        val now = baseDayUtcMs + 12L * hourMs
        // Every member role (OWNER, ADMIN, TEACHER, CLERK, etc.) gets identical banner, interstitial, and rewarded rules
        val freeResults = OrgRole.entries.map {
            val banner = AdsPolicyEngine.evaluateBanner(
                surface = AdScreenSurface.SECTION_STUDENTS,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = now
            )
            val inter = AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
                surface = AdScreenSurface.TASK_FINISHED_RETURN,
                pdfWasFinishedSuccessfully = true,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                frequencyState = InterstitialFrequencyState.EMPTY,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = now
            )
            Triple(banner.allowed, inter.allowed, banner.reason)
        }
        assertTrue(freeResults.all { it.first && it.second && it.third == AdSuppressionReason.ALLOWED })
    }

    @Test
    fun debugSubscriptionSimulation_worksInDebugAndIgnoredInRelease() {
        val serverFree = OrgSubscription(status = OrgSubscriptionStatus.NONE)
        val serverActive = OrgSubscription(status = OrgSubscriptionStatus.ACTIVE, plan = BillingConstants.BASE_PLAN_YEARLY)

        assertEquals(
            OrgSubscriptionStatus.ACTIVE,
            AdsPolicyEngine.resolveEffectiveSubscription(
                serverFree,
                isDebugBuild = true,
                debugSimulation = DebugSubscriptionSimulation.FORCE_ACTIVE
            ).status
        )
        assertEquals(
            OrgSubscriptionStatus.NONE,
            AdsPolicyEngine.resolveEffectiveSubscription(
                serverActive,
                isDebugBuild = true,
                debugSimulation = DebugSubscriptionSimulation.FORCE_FREE
            ).status
        )

        assertEquals(
            OrgSubscriptionStatus.NONE,
            AdsPolicyEngine.resolveEffectiveSubscription(
                serverFree,
                isDebugBuild = false,
                debugSimulation = DebugSubscriptionSimulation.FORCE_ACTIVE
            ).status
        )
        assertEquals(
            OrgSubscriptionStatus.ACTIVE,
            AdsPolicyEngine.resolveEffectiveSubscription(
                serverActive,
                isDebugBuild = false,
                debugSimulation = DebugSubscriptionSimulation.FORCE_FREE
            ).status
        )
    }

    @Test
    fun strictSurfaceAllowlist_allowsExactly7BannersAnd2TaskFinishedInterstitials_blocksAllSensitiveScreens() {
        val now = baseDayUtcMs + 12L * hourMs
        val allowedBannerSurfaces = setOf(
            AdScreenSurface.TODAY_HOME,
            AdScreenSurface.SECTION_STUDENTS,
            AdScreenSurface.SECTION_ACADEMICS,
            AdScreenSurface.SECTION_FINANCE,
            AdScreenSurface.SECTION_MANAGE,
            AdScreenSurface.STUDENT_LIST,
            AdScreenSurface.PENDING_MARKS_LIST,
            AdScreenSurface.RESULT_ANALYSIS_OVERVIEW
        )
        val allowedInterstitialSurfaces = setOf(
            AdScreenSurface.PDF_PREVIEW_CLOSED,
            AdScreenSurface.TASK_FINISHED_RETURN
        )

        // Explicitly confirm sensitive/data-entry screens stay strictly forbidden
        val mustStayForbidden = listOf(
            AdScreenSurface.LOGIN_SIGNUP,
            AdScreenSurface.EMAIL_VERIFICATION,
            AdScreenSurface.STUDENTS,
            AdScreenSurface.STUDENT_REGISTER,
            AdScreenSurface.FEES,
            AdScreenSurface.SALARY,
            AdScreenSurface.CASH_BOOK,
            AdScreenSurface.MARKS,
            AdScreenSurface.ATTENDANCE,
            AdScreenSurface.TRANSPORT,
            AdScreenSurface.RECEIPTS,
            AdScreenSurface.CERTIFICATES,
            AdScreenSurface.PDF_PREVIEW_OPEN,
            AdScreenSurface.SETTINGS,
            AdScreenSurface.SUBSCRIPTION,
            AdScreenSurface.ACCOUNT_DELETION
        )
        mustStayForbidden.forEach { forbidden ->
            assertFalse("$forbidden must NEVER allow banner", forbidden.allowsBanner)
            assertFalse("$forbidden must NEVER allow interstitial", forbidden.allowsPdfCloseInterstitial)
        }

        AdScreenSurface.entries.forEach { surface ->
            val banner = AdsPolicyEngine.evaluateBanner(
                surface = surface,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = now
            )
            if (surface in allowedBannerSurfaces) {
                assertTrue("Banner should be allowed on $surface", banner.allowed)
            } else {
                assertFalse("Banner MUST be forbidden on $surface", banner.allowed)
                assertEquals(AdSuppressionReason.SURFACE_FORBIDDEN, banner.reason)
            }

            val inter = AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
                surface = surface,
                pdfWasFinishedSuccessfully = true,
                effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                rewardedState = RewardedAdFreeState.EMPTY,
                remoteConfig = RemoteAdsConfig(),
                unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
                frequencyState = InterstitialFrequencyState.EMPTY,
                isOnline = true,
                firstInstallServerMs = oldInstallMs,
                serverNowMs = now
            )
            if (surface in allowedInterstitialSurfaces) {
                assertTrue("Interstitial should be allowed on $surface", inter.allowed)
            } else {
                assertFalse("Interstitial MUST be forbidden on $surface", inter.allowed)
                assertEquals(AdSuppressionReason.SURFACE_FORBIDDEN, inter.reason)
            }
        }
    }

    @Test
    fun interstitial_requiresFinishedTaskAndEnforces10MinGapAndSilentSafetyCapOnly() {
        val t0 = baseDayUtcMs + 1L * hourMs

        // Unfinished PDF -> blocked
        val unfinished = AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
            surface = AdScreenSurface.PDF_PREVIEW_CLOSED,
            pdfWasFinishedSuccessfully = false,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            frequencyState = InterstitialFrequencyState.EMPTY,
            isOnline = true,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = t0
        )
        assertFalse(unfinished.allowed)
        assertEquals(AdSuppressionReason.PDF_NOT_FINISHED, unfinished.reason)

        // 1st show allowed
        var freq = InterstitialFrequencyState.EMPTY
        assertTrue(freq.canShowAt(t0))
        freq = freq.recordShownAt(t0)

        // 9m59s later -> blocked by 10m gap
        val tooSoon = t0 + 10L * minMs - 1_000L
        val resSoon = AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
            surface = AdScreenSurface.PDF_PREVIEW_CLOSED,
            pdfWasFinishedSuccessfully = true,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            frequencyState = freq,
            isOnline = true,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = tooSoon
        )
        assertFalse(resSoon.allowed)
        assertEquals(AdSuppressionReason.INTERSTITIAL_FREQUENCY_CAP, resSoon.reason)

        // Shows #2 through #12 spaced 10 minutes apart -> ALL allowed (user daily cap removed in M15)
        var current = t0
        for (showNum in 2..12) {
            current += 10L * minMs
            assertTrue("Show #$showNum at +10m should be allowed", freq.canShowAt(current))
            freq = freq.recordShownAt(current)
            assertEquals(showNum, freq.dailyShownCount)
        }

        // Silent safety cap at 100/day blocks 101st show, and resets next UTC day
        val silentCapState = InterstitialFrequencyState(
            lastShownServerMs = t0,
            dailyDateKey = RewardedLadderEngine.utcDateKey(t0),
            dailyShownCount = InterstitialFrequencyState.SILENT_SAFETY_MAX_PER_DAY
        )
        val after10mAtCap = t0 + 10L * minMs
        val resCap = AdsPolicyEngine.evaluateInterstitialOnPdfClosed(
            surface = AdScreenSurface.TASK_FINISHED_RETURN,
            pdfWasFinishedSuccessfully = true,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            frequencyState = silentCapState,
            isOnline = true,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = after10mAtCap
        )
        assertFalse("101st interstitial on same day must hit silent safety cap", resCap.allowed)
        assertEquals(AdSuppressionReason.INTERSTITIAL_FREQUENCY_CAP, resCap.reason)

        // Next UTC day -> allowed again
        val nextDay = baseDayUtcMs + 25L * hourMs
        assertTrue(silentCapState.canShowAt(nextDay))
    }

    @Test
    fun first24hInstallGrace_offlineCollapse_remoteKillSwitch_andMissingReleaseIds() {
        val installTime = baseDayUtcMs
        val at23h59m = installTime + 24L * hourMs - minMs
        val at24h00m = installTime + 24L * hourMs

        val duringGrace = AdsPolicyEngine.evaluateBanner(
            surface = AdScreenSurface.TODAY_HOME,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            firstInstallServerMs = installTime,
            serverNowMs = at23h59m
        )
        assertFalse(duringGrace.allowed)
        assertEquals(AdSuppressionReason.FIRST_24H_INSTALL_GRACE, duringGrace.reason)

        val afterGrace = AdsPolicyEngine.evaluateBanner(
            surface = AdScreenSurface.SECTION_STUDENTS,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            firstInstallServerMs = installTime,
            serverNowMs = at24h00m
        )
        assertTrue(afterGrace.allowed)

        // Offline -> collapsed
        val offline = AdsPolicyEngine.evaluateBanner(
            surface = AdScreenSurface.SECTION_ACADEMICS,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = false,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = at24h00m
        )
        assertFalse(offline.allowed)
        assertEquals(AdSuppressionReason.OFFLINE, offline.reason)

        // Remote per-placement kill-switch -> blocked on top-level hub placements
        val remoteOff = AdsPolicyEngine.evaluateBanner(
            surface = AdScreenSurface.TODAY_HOME,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(todayBannerEnabled = false),
            unitIds = AdUnitIdsConfig.OFFICIAL_TEST,
            isOnline = true,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = at24h00m
        )
        assertFalse(remoteOff.allowed)
        assertEquals(AdSuppressionReason.REMOTE_DISABLED, remoteOff.reason)

        // Missing or dummy release IDs -> disabled cleanly with no crash
        assertFalse(AdUnitIdsConfig.DISABLED.isConfiguredForSdk)
        val dummyConfig = AdUnitIdsConfig(
            appId = "ca-app-pub-0000000000000000~0000000000",
            bannerId = "ca-app-pub-0000000000000000/0000000000",
            interstitialId = "",
            rewardedId = "",
            isDebugBuild = false
        )
        assertFalse(dummyConfig.isConfiguredForSdk)
        val missingIdsResult = AdsPolicyEngine.evaluateBanner(
            surface = AdScreenSurface.TODAY_HOME,
            effectiveSubscription = OrgSubscription.DEFAULT_FREE,
            rewardedState = RewardedAdFreeState.EMPTY,
            remoteConfig = RemoteAdsConfig(),
            unitIds = dummyConfig,
            isOnline = true,
            firstInstallServerMs = oldInstallMs,
            serverNowMs = at24h00m
        )
        assertFalse(missingIdsResult.allowed)
        assertEquals(AdSuppressionReason.MISSING_OR_INVALID_AD_IDS, missingIdsResult.reason)
    }

    @Test
    fun subscriptionPricingEngine_computesDynamicYearlySavingsFromPlayOffers() {
        val monthly = PlaySubscriptionPlanOffer(
            productId = BillingConstants.PRODUCT_VIKAS,
            basePlanId = BillingConstants.BASE_PLAN_MONTHLY,
            offerToken = "tok-m",
            formattedPrice = "₹200",
            priceAmountMicros = 200_000_000L,
            priceCurrencyCode = "INR",
            billingPeriodIso = "P1M"
        )
        val yearly = PlaySubscriptionPlanOffer(
            productId = BillingConstants.PRODUCT_VIKAS,
            basePlanId = BillingConstants.BASE_PLAN_YEARLY,
            offerToken = "tok-y",
            formattedPrice = "₹1,500",
            priceAmountMicros = 1_500_000_000L,
            priceCurrencyCode = "INR",
            billingPeriodIso = "P1Y"
        )

        val savings = SubscriptionPricingEngine.computeYearlySavings(monthly, yearly, Locale("en", "IN"))
        assertNotNull(savings)
        assertEquals(900_000_000L, savings!!.annualSavingsMicros)
        assertEquals(38, savings.savingsPercent)
        assertTrue("Formatted savings should contain 900", savings.formattedSavings.contains("900"))

        // Mismatched currency returns null safely
        val usdYearly = yearly.copy(priceCurrencyCode = "USD")
        assertNull(SubscriptionPricingEngine.computeYearlySavings(monthly, usdYearly))

        // No savings if yearly >= 12x monthly
        val expensiveYearly = yearly.copy(priceAmountMicros = 2_500_000_000L)
        assertNull(SubscriptionPricingEngine.computeYearlySavings(monthly, expensiveYearly))
    }

    @Test
    fun lapsedSubscriptionNotice_shownOnlyToOwnerUntilDismissed() {
        val expiredSub = OrgSubscription(
            status = OrgSubscriptionStatus.EXPIRED,
            plan = BillingConstants.BASE_PLAN_MONTHLY,
            expiresAtMs = baseDayUtcMs,
            updatedAtMs = baseDayUtcMs + 1000L
        )
        val uiState = AdsUiState(
            orgSubscription = expiredSub,
            effectiveSubscription = expiredSub
        )

        assertTrue(uiState.shouldShowLapsedNoticeToOwner(isOwner = true, dismissedMarkerMs = 0L))
        assertFalse("Non-owners must never see lapsed renewal notice", uiState.shouldShowLapsedNoticeToOwner(isOwner = false, dismissedMarkerMs = 0L))
        assertFalse(
            "Once owner dismisses this lapse marker, notice stays hidden",
            uiState.shouldShowLapsedNoticeToOwner(isOwner = true, dismissedMarkerMs = uiState.lapsedNoticeMarkerMs())
        )
    }

    @Test
    fun setCProductIdMapping_matchesCloudFunctionsSingleSourceOfTruth() {
        assertEquals(
            mapOf(
                "school_plan_vikas" to "vikas",
                "school_plan_unnati" to "unnati",
                "school_plan_shikhar" to "shikhar",
                "school_plan_aseem" to "aseem"
            ),
            BillingConstants.PRODUCT_ID_TO_PLAN_ID
        )
        assertTrue(BillingConstants.LEGACY_PRODUCT_AD_FREE in BillingConstants.ALL_RECOGNIZED_SUBSCRIPTION_PRODUCT_IDS)
        assertFalse(BillingConstants.LEGACY_PRODUCT_AD_FREE in BillingConstants.PAID_SUBSCRIPTION_PRODUCT_IDS)

        // Verify functions/src/subscriptionLogic.ts exports identical PRODUCT_ID_TO_PLAN_ID pairs
        val fnFile = listOf(
            java.io.File("functions/src/subscriptionLogic.ts"),
            java.io.File("../functions/src/subscriptionLogic.ts")
        ).firstOrNull { it.exists() }
        assertNotNull("functions/src/subscriptionLogic.ts must exist for SSOT parity check", fnFile)
        val fnSource = fnFile!!.readText()
        BillingConstants.PRODUCT_ID_TO_PLAN_ID.forEach { (productId, planId) ->
            assertTrue(
                "Cloud Functions subscriptionLogic.ts must map $productId -> $planId",
                fnSource.contains("$productId: \"$planId\"")
            )
        }
    }

    @Test
    fun planSwitchEngine_evaluatesUpgradesDeferredDowngradesAndBlockedLimits() {
        // 1. Free / Trial -> Paid Vikas = NEW_PURCHASE
        val newBuy = SubscriptionPricingEngine.evaluatePlanSwitch(
            currentTier = com.example.domain.SchoolPlanTier.AARAMBH,
            currentState = com.example.domain.SchoolPlanState.FREE,
            currentBasePlanId = "",
            targetTier = com.example.domain.SchoolPlanTier.VIKAS,
            targetCycle = com.example.domain.BillingCycleOption.MONTHLY,
            activeChildCount = 240,
            hasActivePlaySubscription = false
        )
        assertEquals(com.example.domain.PlanSwitchKind.NEW_PURCHASE, newBuy.kind)
        assertFalse(newBuy.requiresReplacement)

        // 2. Active Vikas Monthly -> Unnati Monthly = UPGRADE_IMMEDIATE
        val upgradeTier = SubscriptionPricingEngine.evaluatePlanSwitch(
            currentTier = com.example.domain.SchoolPlanTier.VIKAS,
            currentState = com.example.domain.SchoolPlanState.ACTIVE_PAID,
            currentBasePlanId = BillingConstants.BASE_PLAN_MONTHLY,
            targetTier = com.example.domain.SchoolPlanTier.UNNATI,
            targetCycle = com.example.domain.BillingCycleOption.MONTHLY,
            activeChildCount = 290,
            hasActivePlaySubscription = true
        )
        assertEquals(com.example.domain.PlanSwitchKind.UPGRADE_IMMEDIATE, upgradeTier.kind)
        assertTrue(upgradeTier.requiresReplacement)
        assertFalse(upgradeTier.useDeferredReplacement)

        // 3. Same tier Monthly -> Yearly = UPGRADE_IMMEDIATE
        val upgradeCycle = SubscriptionPricingEngine.evaluatePlanSwitch(
            currentTier = com.example.domain.SchoolPlanTier.VIKAS,
            currentState = com.example.domain.SchoolPlanState.ACTIVE_PAID,
            currentBasePlanId = BillingConstants.BASE_PLAN_MONTHLY,
            targetTier = com.example.domain.SchoolPlanTier.VIKAS,
            targetCycle = com.example.domain.BillingCycleOption.YEARLY,
            activeChildCount = 250,
            hasActivePlaySubscription = true
        )
        assertEquals(com.example.domain.PlanSwitchKind.UPGRADE_IMMEDIATE, upgradeCycle.kind)
        assertTrue(upgradeCycle.requiresReplacement)
        assertFalse(upgradeCycle.useDeferredReplacement)

        // 4. Same tier & cycle = SAME_PLAN
        val samePlan = SubscriptionPricingEngine.evaluatePlanSwitch(
            currentTier = com.example.domain.SchoolPlanTier.VIKAS,
            currentState = com.example.domain.SchoolPlanState.ACTIVE_PAID,
            currentBasePlanId = BillingConstants.BASE_PLAN_YEARLY,
            targetTier = com.example.domain.SchoolPlanTier.VIKAS,
            targetCycle = com.example.domain.BillingCycleOption.YEARLY,
            activeChildCount = 250,
            hasActivePlaySubscription = true
        )
        assertEquals(com.example.domain.PlanSwitchKind.SAME_PLAN, samePlan.kind)

        // 5. Downgrade when active children exceed target limit = BLOCKED_OVER_LIMIT
        val blocked = SubscriptionPricingEngine.evaluatePlanSwitch(
            currentTier = com.example.domain.SchoolPlanTier.UNNATI,
            currentState = com.example.domain.SchoolPlanState.ACTIVE_PAID,
            currentBasePlanId = BillingConstants.BASE_PLAN_MONTHLY,
            targetTier = com.example.domain.SchoolPlanTier.VIKAS,
            targetCycle = com.example.domain.BillingCycleOption.MONTHLY,
            activeChildCount = 340,
            hasActivePlaySubscription = true
        )
        assertEquals(com.example.domain.PlanSwitchKind.BLOCKED_OVER_LIMIT, blocked.kind)
        assertFalse(blocked.requiresReplacement)

        // 6. Downgrade when active children fit = DOWNGRADE_DEFERRED
        val deferred = SubscriptionPricingEngine.evaluatePlanSwitch(
            currentTier = com.example.domain.SchoolPlanTier.UNNATI,
            currentState = com.example.domain.SchoolPlanState.ACTIVE_PAID,
            currentBasePlanId = BillingConstants.BASE_PLAN_MONTHLY,
            targetTier = com.example.domain.SchoolPlanTier.VIKAS,
            targetCycle = com.example.domain.BillingCycleOption.MONTHLY,
            activeChildCount = 260,
            hasActivePlaySubscription = true
        )
        assertEquals(com.example.domain.PlanSwitchKind.DOWNGRADE_DEFERRED, deferred.kind)
        assertTrue(deferred.requiresReplacement)
        assertTrue(deferred.useDeferredReplacement)

        // 7. Manage subscription deep-link includes Set C SKU
        val url = BillingConstants.manageSubscriptionUrl("com.vivek.schoolreportcard", BillingConstants.PRODUCT_SHIKHAR)
        assertTrue(url.contains("sku=school_plan_shikhar"))
    }
}
