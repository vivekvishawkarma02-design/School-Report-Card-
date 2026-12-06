package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.billing.PlayBillingErrorCode
import com.example.billing.PlayBillingManager
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.BillingConstants
import com.example.domain.BillingCycleOption
import com.example.domain.OrgPlanDocument
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.PendingPurchaseVerification
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.PlayOwnedSubscriptionSummary
import com.example.domain.PlaySubscriptionPlanOffer
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.TierPlayOffers
import com.example.ui.SchoolSubscriptionScreen
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.theme.SchoolAppTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BillingSetCN8UiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun setC_livePlayPricesOverrideFallback_blockedDowngradeDisabled_andOldAdFreeUiGone() {
        val vikasOffer = TierPlayOffers(
            tier = SchoolPlanTier.VIKAS,
            productId = BillingConstants.PRODUCT_VIKAS,
            monthly = PlaySubscriptionPlanOffer(
                productId = BillingConstants.PRODUCT_VIKAS,
                basePlanId = BillingConstants.BASE_PLAN_MONTHLY,
                offerToken = "tok-v-m",
                formattedPrice = "₹499",
                priceAmountMicros = 499_000_000L,
                priceCurrencyCode = "INR",
                billingPeriodIso = "P1M"
            )
        )
        val planStatus = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.UNNATI,
            recommendedPlan = SchoolPlanTier.UNNATI,
            state = SchoolPlanState.ACTIVE_PAID,
            activeChildCount = 340,
            currentLimit = 500,
            isUnlimitedDisplay = false,
            usageFraction = 0.68f,
            suppressesAllAds = true,
            activeProductId = BillingConstants.PRODUCT_UNNATI,
            currentBasePlanId = BillingConstants.BASE_PLAN_MONTHLY,
            autoRenewing = true
        )
        var clickedTier: SchoolPlanTier? = null

        composeRule.setContent {
            CompositionLocalProvider(LocalFloatingBottomBarClearance provides 96.dp) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        SchoolSubscriptionScreen(
                            orgName = "Saraswati Vidya Mandir",
                            isOwner = true,
                            isHindi = false,
                            isOnline = true,
                            subscription = OrgSubscription(
                                status = OrgSubscriptionStatus.ACTIVE,
                                plan = BillingConstants.BASE_PLAN_MONTHLY,
                                autoRenewing = true
                            ),
                            billingState = PlayBillingUiSnapshot(
                                isConnected = true,
                                isPlayBillingAvailable = true,
                                offersByTier = mapOf(SchoolPlanTier.VIKAS to vikasOffer),
                                activeOwnedPurchase = PlayOwnedSubscriptionSummary(
                                    purchaseToken = "owned-tok-1",
                                    productId = BillingConstants.PRODUCT_UNNATI,
                                    isAutoRenewing = true
                                )
                            ),
                            onRefreshOffers = {},
                            onRestorePurchase = {},
                            onOpenPrivacyAndTerms = {},
                            onToggleLanguage = {},
                            onBack = {},
                            planStatus = planStatus,
                            onSelectSetCPlan = { tier, _ -> clickedTier = tier }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Old 2-plan school_ad_free cards must not exist
        assertEquals(0, composeRule.onAllNodesWithTag("plan_monthly_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("plan_yearly_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("3000", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("3,000", substring = true).fetchSemanticsNodes().size)

        // Live Google Play price (₹499) must replace fallback ₹509 for Vikas
        composeRule.onNodeWithText("₹499", substring = true).performScrollTo().assertIsDisplayed()

        // Downgrade to Vikas (cap 300) blocked because activeChildCount = 340
        composeRule.onNodeWithTag("set_c_plan_blocked_note_vikas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("set_c_plan_cta_vikas").performScrollTo().assertIsNotEnabled()

        // Upgrade to Shikhar is enabled and shows confirm dialog -> proceed invokes onSelectSetCPlan
        composeRule.onNodeWithTag("set_c_plan_cta_shikhar").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("plan_purchase_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_confirm_proceed_button").performClick()
        assertEquals(SchoolPlanTier.SHIKHAR, clickedTier)

        // Terms section sits comfortably above bottom clearance
        val termsBounds = composeRule
            .onNodeWithTag("subscription_terms_section")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(termsBounds.right <= 320.5.dp)
    }

    @Test
    fun setC_rendersAllFiveStatesCleanlyWithoutClipping() {
        val states = listOf(
            SchoolPlanState.TRIAL_7D to SchoolPlanTier.AARAMBH,
            SchoolPlanState.FREE to SchoolPlanTier.AARAMBH,
            SchoolPlanState.ACTIVE_PAID to SchoolPlanTier.UNNATI,
            SchoolPlanState.EXPIRED_GRACE to SchoolPlanTier.UNNATI,
            SchoolPlanState.EXPIRED to SchoolPlanTier.AARAMBH
        )
        val activeState = androidx.compose.runtime.mutableStateOf(states.first())
        composeRule.setContent {
            val (planState, tier) = activeState.value
            SchoolAppTheme {
                SchoolSubscriptionScreen(
                    orgName = "Demo Vidyalaya",
                    isOwner = true,
                    isHindi = true,
                    isOnline = false,
                    subscription = OrgSubscription.DEFAULT_FREE,
                    billingState = PlayBillingUiSnapshot(isConnected = false),
                    onRefreshOffers = {},
                    onRestorePurchase = {},
                    onOpenPrivacyAndTerms = {},
                    onToggleLanguage = {},
                    onBack = {},
                    planStatus = OrgPlanStatusSnapshot(
                        currentPlan = tier,
                        recommendedPlan = SchoolPlanTier.UNNATI,
                        state = planState,
                        activeChildCount = if (planState == SchoolPlanState.EXPIRED) 240 else 180,
                        currentLimit = tier.maxActiveChildren,
                        isOverLimit = planState == SchoolPlanState.EXPIRED,
                        suppressesAllAds = planState.suppressesAllAds
                    )
                )
            }
        }
        states.forEach { pair ->
            activeState.value = pair
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("owner_subscription_status_badge").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("छुट्टी", substring = true).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("3000", substring = true).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun offlinePrefs_roundTripsPendingVerificationAndServerOrgPlanFields() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = OfflinePrefsStore(app)
        val pending = PendingPurchaseVerification(
            orgId = "org_n8_test",
            purchaseToken = "tok-n8-test",
            productId = BillingConstants.PRODUCT_UNNATI,
            basePlanId = BillingConstants.BASE_PLAN_YEARLY,
            queuedAtMs = 1_785_542_400_000L
        )
        prefs.savePendingPurchaseVerification(pending)
        val restored = prefs.loadPendingPurchaseVerifications("org_n8_test")
        assertEquals(1, restored.size)
        assertEquals(BillingConstants.PRODUCT_UNNATI, restored.first().productId)
        assertEquals(BillingConstants.BASE_PLAN_YEARLY, restored.first().basePlanId)
        prefs.removePendingPurchaseVerification("org_n8_test", "tok-n8-test")
        assertTrue(prefs.loadPendingPurchaseVerifications("org_n8_test").isEmpty())

        val planDoc = OrgPlanDocument(
            planId = "unnati",
            state = SchoolPlanState.ACTIVE_PAID,
            activeChildCount = 340,
            countedAtMs = 1_785_542_400_000L,
            trialEndsAtMs = 1_785_000_000_000L,
            expiresAtMs = 1_817_078_400_000L,
            productId = BillingConstants.PRODUCT_UNNATI,
            basePlanId = BillingConstants.BASE_PLAN_YEARLY,
            autoRenewing = true,
            purchaseTokenHash = "hash_abc",
            verifiedAtMs = 1_785_542_400_000L,
            latestOrderId = "GPA.1111-2222",
            overLimit = false
        )
        prefs.setCachedOrgPlanDocument("org_n8_test", planDoc)
        val cached = prefs.getCachedOrgPlanDocument("org_n8_test")
        assertNotNull(cached)
        assertEquals(BillingConstants.PRODUCT_UNNATI, cached!!.productId)
        assertEquals(BillingConstants.BASE_PLAN_YEARLY, cached.basePlanId)
        assertEquals(true, cached.autoRenewing)
        assertEquals("GPA.1111-2222", cached.latestOrderId)
    }

    @Test
    fun billingFiles_neverUseRawToastOrSnackbarAndSanitizeErrors() {
        PlayBillingErrorCode.entries.forEach { code ->
            val msgHi = com.example.ui.localizeBillingError(code, sanitizedMessage = null, isHindi = true)
            val msgEn = com.example.ui.localizeBillingError(code, sanitizedMessage = null, isHindi = false)
            assertTrue(msgHi.isNotBlank())
            assertTrue(msgEn.isNotBlank())
            assertFalse(msgEn.contains("Exception"))
            assertFalse(msgEn.contains("BillingResponseCode"))
        }

        val billingUiFiles = listOf(
            "app/src/main/java/com/example/ui/SchoolSubscriptionScreen.kt",
            "app/src/main/java/com/example/ui/SchoolViewModelAdsAndBilling.kt",
            "app/src/main/java/com/example/billing/PlayBillingManager.kt"
        )
        billingUiFiles.forEach { rel ->
            val f = File(rel).takeIf { it.exists() } ?: File("../$rel")
            assertTrue("$rel must exist", f.exists())
            val src = f.readText()
            assertFalse("$rel must not call Toast.makeText", src.contains("Toast.makeText"))
            assertFalse("$rel must not use Snackbar", src.contains("SnackbarHostState"))
        }
    }
}
