package com.example

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.example.ui.designsystem.GlassCapability
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.feedback.FeedbackSanitizer
import com.example.ui.feedback.FeedbackText
import com.example.ui.feedback.FeedbackType
import com.example.ui.feedback.resolve
import com.example.ui.theme.SchoolAppTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFeedbackSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun queueOrderAndSingleActiveBannerAtATime() {
        val testScope = TestScope()
        var now = 1_000L
        val controller = FeedbackController(scope = testScope, clockMs = { now })

        assertTrue(controller.showSuccess("पहला संदेश"))
        val firstId = controller.activeBanner.value?.id ?: -1L
        assertTrue(firstId > 0L)

        now += 10L
        assertTrue(controller.showInfo("दूसरा संदेश"))
        now += 10L
        assertTrue(controller.showError("तीसरा संदेश"))

        // Exactly ONE active banner is shown at a time; queued banners wait in FIFO order.
        assertEquals(firstId, controller.activeBanner.value?.id)
        assertEquals(FeedbackType.SUCCESS, controller.activeBanner.value?.type)
        assertEquals(2, controller.queuedBannerCount)

        // Dismiss first -> second becomes active immediately
        controller.dismissCurrentBanner(firstId)
        assertTrue(controller.isBannerDismissed(firstId))
        val secondBanner = controller.activeBanner.value
        assertNotNull(secondBanner)
        assertEquals(FeedbackType.INFO, secondBanner?.type)
        assertEquals(1, controller.queuedBannerCount)

        // Dismiss second -> third becomes active
        controller.dismissCurrentBanner(secondBanner?.id)
        val thirdBanner = controller.activeBanner.value
        assertNotNull(thirdBanner)
        assertEquals(FeedbackType.ERROR, thirdBanner?.type)
        assertEquals(0, controller.queuedBannerCount)

        // Dismiss third -> queue is empty
        controller.dismissCurrentBanner(thirdBanner?.id)
        assertNull(controller.activeBanner.value)
        assertEquals(0, controller.queuedBannerCount)
    }

    @Test
    fun duplicateMessageWithinTwoSecondsIsSuppressed() {
        val testScope = TestScope()
        var now = 10_000L
        val controller = FeedbackController(scope = testScope, clockMs = { now })

        assertTrue(controller.showError("नेटवर्क त्रुटि: कृपया पुनः प्रयास करें"))
        assertNotNull(controller.activeBanner.value)

        // Same message and type 1.5s later -> suppressed (returns false)
        now += 1_500L
        assertFalse(controller.showError("नेटवर्क त्रुटि: कृपया पुनः प्रयास करें"))
        assertEquals(0, controller.queuedBannerCount)

        // Same message after 2.1s -> allowed (returns true)
        now += 600L // total +2_100L from first
        assertTrue(controller.showError("नेटवर्क त्रुटि: कृपया पुनः प्रयास करें"))
        assertEquals(1, controller.queuedBannerCount)
    }

    @Test
    fun bannerAutoDismissesAfterTwoPointFiveSeconds() {
        val testScope = TestScope()
        var now = 5_000L
        val controller = FeedbackController(scope = testScope, clockMs = { now })

        assertTrue(controller.showSuccess("सहेजा गया"))
        val active = controller.activeBanner.value
        assertNotNull(active)
        assertEquals(FeedbackController.DEFAULT_AUTO_DISMISS_MS, active!!.autoDismissMs)
        assertEquals(2_500L, active.autoDismissMs)

        // Before 2.5s -> still active
        testScope.advanceTimeBy(2_400L)
        testScope.runCurrent()
        assertNotNull(controller.activeBanner.value)

        // At 2.5s -> auto-dismissed
        testScope.advanceTimeBy(150L)
        testScope.runCurrent()
        assertNull(controller.activeBanner.value)
        assertTrue(controller.isBannerDismissed(active.id))
    }

    @Test
    fun loadingSlowThresholdAfterTenSecondsAndWithLoadingFinallyGuarantee() {
        val testScope = TestScope()
        val controller = FeedbackController(scope = testScope)

        controller.showLoading("डेटा लोड हो रहा है…")
        assertNotNull(controller.loadingState.value)
        assertFalse(controller.loadingState.value!!.isTakingLonger)

        // At 9.9s -> still normal loading
        testScope.advanceTimeBy(9_900L)
        testScope.runCurrent()
        assertFalse(controller.loadingState.value!!.isTakingLonger)

        // At 10.0s -> escalates to isTakingLonger = true ("थोड़ा समय लग रहा है…")
        testScope.advanceTimeBy(200L)
        testScope.runCurrent()
        assertTrue(controller.loadingState.value!!.isTakingLonger)

        controller.hideLoading()
        assertNull(controller.loadingState.value)

        // Verify withLoading guarantees hideLoading() in finally even when block throws
        var caughtException: IllegalStateException? = null
        try {
            runBlocking {
                controller.withLoading("PDF बन रही है…") {
                    assertNotNull(controller.loadingState.value)
                    throw IllegalStateException("Disk full")
                }
            }
        } catch (e: IllegalStateException) {
            caughtException = e
        }
        assertNotNull(caughtException)
        assertNull(
            "Loading overlay MUST be cleared in finally block even when an exception occurs",
            controller.loadingState.value
        )
    }

    @Test
    fun rotationSafeDismissedStateAndStringResAndSanitizer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testScope = TestScope()
        val controller = FeedbackController(scope = testScope)

        // @StringRes support resolves without Context inside ViewModel
        assertTrue(controller.showSuccess(R.string.feedback_message_copied))
        val banner = controller.activeBanner.value
        assertNotNull(banner)
        val resolvedText = banner!!.text.resolve(context)
        assertTrue(resolvedText.isNotBlank())

        // Once dismissed, re-triggering dismiss or recomposing after rotation does not replay it
        val dismissedId = banner.id
        controller.dismissCurrentBanner(dismissedId)
        assertTrue(controller.isBannerDismissed(dismissedId))
        assertNull(controller.activeBanner.value)

        // PII and stacktrace sanitization
        val rawLeak = "java.lang.RuntimeException: Failed for user test.teacher@school.edu " +
            "phone +91 9876543210 aadhaar 1234 5678 9012\n\tat com.example.Repo.save(Repo.kt:42)"
        val sanitized = FeedbackSanitizer.sanitizeMessage(rawLeak)
        assertFalse("Email must be masked", sanitized.contains("test.teacher@school.edu"))
        assertFalse("Phone must be masked", sanitized.contains("9876543210"))
        assertFalse("Aadhaar must be masked", sanitized.contains("1234 5678 9012"))
        assertFalse("Stacktrace frame must be stripped", sanitized.contains("Repo.kt:42"))
    }

    @Test
    fun composeBannerRetryCallbackAndTouchTarget() {
        val testScope = TestScope()
        val controller = FeedbackController(scope = testScope)
        var retryClicked = 0

        controller.showError(
            message = "सिंक विफल रहा। कृपया नेटवर्क जांचें।",
            retry = { retryClicked++ }
        )

        composeTestRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                AppFeedbackHost(
                    controller = controller,
                    isHindi = true
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text("Workspace Content")
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("feedback_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_retry_button").assertIsDisplayed()

        val retryBounds = composeTestRule
            .onNodeWithTag("feedback_retry_button")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Retry action button must meet >= 48.dp touch target height, was ${retryBounds.height}",
            retryBounds.height >= 48.dp
        )

        composeTestRule.onNodeWithTag("feedback_retry_button").performClick()
        assertEquals(1, retryClicked)
        assertEquals(0, composeTestRule.onAllNodesWithTag("feedback_banner").fetchSemanticsNodes().size)
    }

    @Test
    fun composeConfirmDialogAndLoadingSlowEscalationRenderWithRequiredTestTags() {
        val testScope = TestScope()
        val controller = FeedbackController(scope = testScope)
        var confirmed = 0
        var cancelledLoading = 0

        controller.confirm(
            title = "रिकॉर्ड हटाएं?",
            message = "क्या आप वाकई इस रिकॉर्ड को स्थायी रूप से हटाना चाहते हैं?",
            confirmLabel = "हटाएं",
            cancelLabel = "बंद करें",
            destructive = true,
            onConfirm = { confirmed++ }
        )

        controller.showLoading(
            message = "बैकअप तैयार हो रहा है…",
            onCancel = {
                cancelledLoading++
                controller.hideLoading()
            }
        )
        // Advance virtual clock past 10s so "थोड़ा समय लग रहा है…" appears
        testScope.advanceTimeBy(10_100L)
        testScope.runCurrent()

        composeTestRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                AppFeedbackHost(
                    controller = controller,
                    isHindi = true
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeTestRule.onNodeWithTag("feedback_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_loading").assertIsDisplayed()
        composeTestRule.onNodeWithText("थोड़ा समय लग रहा है…", substring = true).assertIsDisplayed()

        // Cancel loading button triggers callback and removes blocking loading overlay
        composeTestRule.onNodeWithText("रद्द करें").performClick()
        assertEquals(1, cancelledLoading)

        // Confirm dialog button has >= 48.dp height and triggers callback once unblocked
        val confirmBounds = composeTestRule
            .onNodeWithText("हटाएं")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Dialog confirm button must meet >= 48.dp height, was ${confirmBounds.height}",
            confirmBounds.height >= 48.dp
        )

        composeTestRule.onNodeWithText("हटाएं").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun smallWidth360dpAtFontScale1_3WrapsLongHindiAndEnglishWithoutClipping() {
        val testScope = TestScope()
        val controller = FeedbackController(scope = testScope)
        controller.showInfo(
            message = "यह एक बहुत लंबा हिंदी सूचना संदेश है जो 360dp चौड़ी स्क्रीन और 1.3x फ़ॉन्ट स्केल पर बिना कटे साफ़ दिखाई देना चाहिए।",
            actionLabel = "पुनः प्रयास करें",
            onAction = {}
        )

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = 1.3f
                )
            ) {
                SchoolAppTheme(reduceMotion = true) {
                    Box(modifier = Modifier.width(360.dp)) {
                        AppFeedbackHost(
                            controller = controller,
                            isHindi = true
                        ) {
                            Box(modifier = Modifier.width(360.dp))
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("feedback_banner").assertIsDisplayed()
        val bannerBounds = composeTestRule.onNodeWithTag("feedback_banner").getUnclippedBoundsInRoot()
        assertTrue(
            "Banner on 360dp screen at 1.3f fontScale must expand vertically to fit wrapped lines (${bannerBounds.height})",
            bannerBounds.height >= 56.dp
        )
    }

    @Test
    fun glassCapabilityEvaluatesHardwareAndFallbacksDeterministically() {
        // API 33 normal RAM (>= 2 GB), glass enabled -> real blur active
        val capApi33 = GlassCapability.evaluateHardware(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            isLowRamFlag = false,
            totalMemoryBytes = 4_000_000_000L,
            userLiquidGlassEnabled = true
        )
        assertTrue(capApi33.liquidGlassEnabled)
        assertTrue(capApi33.backdropBlurActive)
        assertTrue(capApi33.blurSupportedByDevice)
        assertFalse(capApi33.isLowRamDevice)

        // API 30 (< 31) -> real blur false, solid/tonal fallback
        val capApi30 = GlassCapability.evaluateHardware(
            sdkInt = Build.VERSION_CODES.R,
            isLowRamFlag = false,
            totalMemoryBytes = 4_000_000_000L,
            userLiquidGlassEnabled = null
        )
        assertFalse(capApi30.backdropBlurActive)
        assertFalse(capApi30.blurSupportedByDevice)

        // API 33 low-RAM device -> real blur disabled to avoid GPU frame drops
        val capLowRam = GlassCapability.evaluateHardware(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            isLowRamFlag = true,
            totalMemoryBytes = 1_500_000_000L,
            userLiquidGlassEnabled = true
        )
        assertTrue(capLowRam.isLowRamDevice)
        assertFalse(capLowRam.backdropBlurActive)
        assertFalse(capLowRam.liquidGlassEnabled)

        // User disables glass -> both blur and translucent surface disabled
        val capUserOff = GlassCapability.evaluateHardware(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            isLowRamFlag = false,
            totalMemoryBytes = 4_000_000_000L,
            userLiquidGlassEnabled = false
        )
        assertFalse(capUserOff.liquidGlassEnabled)
        assertFalse(capUserOff.backdropBlurActive)
    }

    @Test
    fun narrow320dpAtFontScale2_0FeedbackBannerAndActionStayInsideRootBounds() {
        val testScope = TestScope()
        val controller = FeedbackController(scope = testScope)
        controller.showError(
            message = "यह एक अत्यंत लंबा त्रुटि संदेश है ताकि 320dp स्क्रीन और दोगुने फ़ॉन्ट स्केल पर भी कोई बटन या टेक्स्ट स्क्रीन से बाहर न कटे।",
            actionLabel = "पुनः प्रयास करें",
            onAction = {}
        )

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = 2.0f
                )
            ) {
                SchoolAppTheme(reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        AppFeedbackHost(
                            controller = controller,
                            isHindi = true
                        ) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("feedback_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_retry_button").assertIsDisplayed()

        val bannerBounds = composeTestRule.onNodeWithTag("feedback_banner").getUnclippedBoundsInRoot()
        val retryBounds = composeTestRule.onNodeWithTag("feedback_retry_button").getUnclippedBoundsInRoot()
        assertTrue(
            "Banner must stay inside 320dp root width (${bannerBounds.left}..${bannerBounds.right})",
            bannerBounds.left >= 0.dp && bannerBounds.right <= 320.dp
        )
        assertTrue(
            "Retry action button must stay inside 320dp root width (${retryBounds.left}..${retryBounds.right})",
            retryBounds.left >= 0.dp && retryBounds.right <= 320.dp
        )
        assertTrue(
            "Action button stacked cleanly on narrow screen should expand banner vertically (${bannerBounds.height})",
            bannerBounds.height >= 96.dp
        )
    }
}
