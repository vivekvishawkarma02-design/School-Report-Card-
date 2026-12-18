package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CollectionQueryLimits
import com.example.ui.HistoryPaginationFooter
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.feedback.resolve
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * T4 Robolectric Compose UI test for Task D3-A:
 * - Compact viewport (w320dp-h640dp-mdpi), Hindi labels, fontScale = 1.3f.
 * - Verifies quiet footer text (`सबसे नई 200 प्रविष्टियाँ दिखाई जा रही हैं`).
 * - Verifies `"और पुरानी देखें"` button exists, is displayed, and meets >= 48.dp touch height.
 * - Verifies offline click shows offline FeedbackController error and triggers 0 Firestore fetches.
 * - Verifies 5-page session cap hides `"और पुरानी देखें"` while keeping the quiet footer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
class D3aHistoryPaginationRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun t4_footerAndLoadOlderButtonRenderAt320dpHindiFontScale13AndMeet48dpTouchTarget() {
        var clickCount = 0
        val decision = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 200,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = 0,
            exhausted = false
        )

        composeRule.setContent {
            val feedback = FeedbackController()
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    AppFeedbackHost(controller = feedback, isHindi = true) {
                        Box(modifier = Modifier.width(320.dp)) {
                            HistoryPaginationFooter(
                                shownCount = 200,
                                decision = decision,
                                isLoadingMore = false,
                                isOnline = true,
                                isHindi = true,
                                onLoadOlder = { clickCount++ },
                                testTagPrefix = "test_d3a"
                            )
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("सबसे नई 200 प्रविष्टियाँ दिखाई जा रही हैं").assertIsDisplayed()
        val loadOlderNode = composeRule.onNodeWithTag("test_d3a_load_older_button")
        loadOlderNode.assertIsDisplayed()
        loadOlderNode.assertHeightIsAtLeast(48.dp)

        loadOlderNode.performClick()
        assertEquals(1, clickCount)
    }

    @Test
    fun t4_offlineTapShowsFeedbackErrorAndTriggersZeroLoads() {
        var loadCalls = 0
        lateinit var feedbackController: FeedbackController
        val decision = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 200,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = 0,
            exhausted = false
        )

        composeRule.setContent {
            feedbackController = FeedbackController()
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    AppFeedbackHost(controller = feedbackController, isHindi = true) {
                        Box(modifier = Modifier.width(320.dp)) {
                            HistoryPaginationFooter(
                                shownCount = 200,
                                decision = decision,
                                isLoadingMore = false,
                                isOnline = false,
                                isHindi = true,
                                onLoadOlder = { loadCalls++ },
                                testTagPrefix = "test_offline"
                            )
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("और पुरानी देखें").performClick()
        composeRule.waitForIdle()

        assertEquals("Offline tap must NOT trigger Firestore page fetch", 0, loadCalls)
        val shown = feedbackController.activeBanner.value?.text?.resolve(composeRule.activity).orEmpty()
        assertTrue(
            "Expected Hindi offline error via FeedbackController, got: '$shown'",
            shown.contains("ऑफ़लाइन")
        )
        composeRule.onNodeWithText("ऑफ़लाइन", substring = true).assertIsDisplayed()
    }

    @Test
    fun t4_fivePageSessionCapHidesLoadOlderButtonWhileKeepingQuietFooter() {
        val cappedDecision = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 1200,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION,
            exhausted = false
        )

        composeRule.setContent {
            val feedback = FeedbackController()
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    AppFeedbackHost(controller = feedback, isHindi = true) {
                        Box(modifier = Modifier.width(320.dp)) {
                            HistoryPaginationFooter(
                                shownCount = 1200,
                                decision = cappedDecision,
                                isLoadingMore = false,
                                isOnline = true,
                                isHindi = true,
                                onLoadOlder = {},
                                testTagPrefix = "test_cap"
                            )
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("सबसे नई 1200 प्रविष्टियाँ दिखाई जा रही हैं").assertIsDisplayed()
        composeRule.onNodeWithTag("test_cap_load_older_button").assertDoesNotExist()
    }
}
