package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.ui.design.DesignTokens
import com.example.ui.design.FeedbackHost
import com.example.ui.design.FeedbackHostController
import com.example.ui.design.FeedbackKind
import com.example.ui.design.MotionPolicy
import com.example.ui.design.PlanStatusBadge
import com.example.ui.design.StatusTone
import com.example.ui.design.formatPlanBadgeLabel
import com.example.ui.design.planBadgeTone
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.SchoolAppTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiFoundationM1Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun feedbackHostController_replacesExistingMessageImmediately_andAutoDismisses() {
        val scope = TestScope()
        val controller = FeedbackHostController(scope)

        controller.showSuccess("Saved")
        assertEquals(FeedbackKind.SUCCESS, controller.currentMessage.value?.kind)
        assertEquals("Saved", controller.currentMessage.value?.text)

        var retried = false
        controller.showError("Could not save", retry = { retried = true })
        assertEquals(FeedbackKind.ERROR, controller.currentMessage.value?.kind)
        assertEquals("Could not save", controller.currentMessage.value?.text)
        controller.currentMessage.value?.onAction?.invoke()
        assertTrue(retried)

        scope.advanceTimeBy(FeedbackHostController.ERROR_DURATION_MS + 50L)
        scope.runCurrent()
        assertNull(controller.currentMessage.value)

        var undone = false
        controller.showUndo("Deleted item", onUndo = { undone = true })
        assertEquals(FeedbackKind.UNDO, controller.currentMessage.value?.kind)
        controller.currentMessage.value?.onAction?.invoke()
        assertTrue(undone)

        controller.dismiss()
        assertNull(controller.currentMessage.value)
    }

    @Test
    fun feedbackHost_rendersSuccessBanner_andUndoActionBar() {
        val scope = TestScope()
        val controller = FeedbackHostController(scope)
        var undoClicked = false

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                FeedbackHost(controller = controller, isHindi = false) {
                    androidx.compose.material3.Text("Screen body")
                }
            }
        }

        controller.showSuccess("Attendance saved")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feedback_host_banner_success").assertIsDisplayed()
        composeRule.onNodeWithText("Attendance saved").assertIsDisplayed()

        controller.showUndo("Entry removed", onUndo = { undoClicked = true })
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feedback_host_undo_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("feedback_host_undo_button").performClick()
        assertTrue(undoClicked)
    }

    @Test
    fun planBadge_hidesBeforeLoaded_andFormatsAllTiersWithoutCounts() {
        val free = OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.AARAMBH, state = SchoolPlanState.FREE)
        val trial = OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.VIKAS, state = SchoolPlanState.TRIAL_7D)
        val paid = OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.UNNATI, state = SchoolPlanState.ACTIVE_PAID)
        val grace = OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.SHIKHAR, state = SchoolPlanState.EXPIRED_GRACE)
        val expired = OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.ASEEM, state = SchoolPlanState.EXPIRED)

        assertEquals("Free", formatPlanBadgeLabel(free, isHindi = false))
        assertEquals("मुफ़्त", formatPlanBadgeLabel(free, isHindi = true))
        assertEquals("Trial", formatPlanBadgeLabel(trial, isHindi = false))
        assertEquals("ट्रायल", formatPlanBadgeLabel(trial, isHindi = true))
        assertEquals("Advance", formatPlanBadgeLabel(paid, isHindi = false))
        assertEquals("उन्नति", formatPlanBadgeLabel(paid, isHindi = true))
        assertEquals("Peak", formatPlanBadgeLabel(grace, isHindi = false))
        assertEquals("Unlimited", formatPlanBadgeLabel(expired, isHindi = false))

        assertEquals(StatusTone.NEUTRAL, planBadgeTone(free))
        assertEquals(StatusTone.INFO, planBadgeTone(trial))
        assertEquals(StatusTone.SUCCESS, planBadgeTone(paid))
        assertEquals(StatusTone.WARNING, planBadgeTone(grace))
        assertEquals(StatusTone.ERROR, planBadgeTone(expired))

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                PlanStatusBadge(
                    planStatus = free,
                    isLoaded = false,
                    isHindi = false
                )
            }
        }
        composeRule.onNodeWithText("Free").assertDoesNotExist()
    }

    @Test
    fun offlinePrefsStore_usesPhoneLocaleOnFirstLaunch_andPersistsChoice() {
        val context = RuntimeEnvironment.getApplication()
        val store = OfflinePrefsStore(context)
        context.getSharedPreferences("school_offline_prefs", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()

        assertTrue(store.defaultHindiFromLocale(Locale.forLanguageTag("hi-IN")))
        assertFalse(store.defaultHindiFromLocale(Locale.ENGLISH))

        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("hi-IN"))
            assertTrue(store.getHindiLabelsEnabled())
            // Changing locale after first launch does NOT overwrite persisted preference
            Locale.setDefault(Locale.ENGLISH)
            assertTrue(store.getHindiLabelsEnabled())
            // Changing via Settings updates it immediately
            store.setHindiLabelsEnabled(false)
            assertFalse(store.getHindiLabelsEnabled())
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun appearancePrefsStore_vibrationFeedbackDefaultsOn_andPersistsToggle() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("school_appearance_prefs", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()

        val store = AppearancePrefsStore(context)
        assertTrue(store.settings.value.vibrationFeedback)

        store.setVibrationFeedback(false)
        assertFalse(store.settings.value.vibrationFeedback)

        val reloaded = AppearancePrefsStore(context)
        assertFalse(reloaded.settings.value.vibrationFeedback)
    }

    @Test
    fun motionPolicy_disablesStaggerAndShimmerOnLowRamOrReduceMotion() {
        assertTrue(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = false, index = 0))
        assertFalse(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = false, index = 8))
        assertFalse(MotionPolicy.shouldAnimateStagger(reduceMotion = true, isLowRamDevice = false, index = 0))
        assertFalse(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = true, index = 0))
        assertTrue(MotionPolicy.shouldAnimateShimmer(reduceMotion = false, isLowRamDevice = false))
        assertFalse(MotionPolicy.shouldAnimateShimmer(reduceMotion = true, isLowRamDevice = false))
        assertFalse(MotionPolicy.shouldAnimateShimmer(reduceMotion = false, isLowRamDevice = true))
        assertEquals(40, DesignTokens.Motion.STAGGER_STEP_MS)
        assertEquals(8, DesignTokens.Motion.STAGGER_MAX_ITEMS)
    }

    @Test
    fun languageToggle_existsOnlyInSettings_zeroNonSettingsUiFilesReferenceIt() {
        val uiDir = listOf(
            File("app/src/main/java/com/example/ui"),
            File("src/main/java/com/example/ui")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate ui source directory from ${File(".").absolutePath}")

        val allowedSettingsFiles = setOf(
            "SettingsScreen.kt",
            "SettingsAppearanceAndPatternGroups.kt",
            "SettingsDataAndAccountGroups.kt",
            "CertificatesCashBookEnquiryViewModelExtensions.kt"
        )
        val forbiddenPatterns = listOf(
            "BilingualLanguageToggleChip",
            "HeaderLanguageToggleButton",
            "toggleHindiLabels("
        )

        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                if (file.name in allowedSettingsFiles) return@forEach
                val text = file.readText()
                forbiddenPatterns.forEach { pattern ->
                    if (text.contains(pattern)) {
                        violations.add("${file.name} contains '$pattern'")
                    }
                }
            }

        assertTrue(
            "Language toggle must exist ONLY in Settings. Violations: $violations",
            violations.isEmpty()
        )
    }
}
