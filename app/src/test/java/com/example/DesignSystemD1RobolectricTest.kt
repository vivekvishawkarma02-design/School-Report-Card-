package com.example

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.ui.AppNavigationRegistry
import com.example.ui.AppRoutes
import com.example.ui.AppearanceSettingsCard
import com.example.ui.LegalDocType
import com.example.ui.SectionCardGroup
import com.example.ui.SettingsAboutAndLegalCard
import com.example.ui.SettingsCatalog
import com.example.ui.SettingsJumpAction
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.ErrorState
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassBottomBar
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassLiquidEnabledKey
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LoadingState
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.isGlassBlurActive
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.AppearanceSettings
import com.example.ui.theme.DeviceCapabilityDetector
import com.example.ui.theme.DeviceCapabilitySnapshot
import com.example.ui.theme.GlassStyleConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.MotionPreferences
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.darkAppSemanticColors
import com.example.ui.theme.lightAppSemanticColors
import java.io.File
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp-xhdpi")
class DesignSystemD1RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val opaqueBg = background.copy(alpha = 1f)
        val effectiveFg = if (foreground.alpha < 1f) foreground.compositeOver(opaqueBg) else foreground
        val l1 = effectiveFg.luminance().toDouble()
        val l2 = opaqueBg.luminance().toDouble()
        val brighter = max(l1, l2)
        val darker = min(l1, l2)
        return (brighter + 0.05) / (darker + 0.05)
    }

    private fun clearAppearancePrefs(context: Context) {
        context.getSharedPreferences(AppearancePrefsStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun lightAndDarkGlassTextContrastMeetsAtLeast4_5To1() {
        val light = lightAppSemanticColors()
        val lightGlassComposite = light.glassTint.compositeOver(light.solidSubtleSurface)
        assertTrue(contrastRatio(light.textPrimary, lightGlassComposite) >= 4.5)
        assertTrue(contrastRatio(light.textSecondary, lightGlassComposite) >= 4.5)
        assertTrue(contrastRatio(light.warningMoneyDue, lightGlassComposite) >= 4.5)
        assertTrue(contrastRatio(light.negativeAmount, lightGlassComposite) >= 4.5)
        assertTrue(contrastRatio(light.warningMoneyDue, light.warningMoneyDueContainer) >= 4.5)
        assertTrue(contrastRatio(light.negativeAmount, light.negativeAmountContainer) >= 4.5)

        val dark = darkAppSemanticColors()
        val darkGlassComposite = dark.glassTint.compositeOver(dark.solidSubtleSurface)
        assertTrue(contrastRatio(dark.textPrimary, darkGlassComposite) >= 4.5)
        assertTrue(contrastRatio(dark.textSecondary, darkGlassComposite) >= 4.5)
        assertTrue(contrastRatio(dark.warningMoneyDue, darkGlassComposite) >= 4.5)
        assertTrue(contrastRatio(dark.negativeAmount, darkGlassComposite) >= 4.5)
        assertTrue(contrastRatio(dark.warningMoneyDue, dark.warningMoneyDueContainer) >= 4.5)
        assertTrue(contrastRatio(dark.negativeAmount, dark.negativeAmountContainer) >= 4.5)
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun allCoreComponents_renderCleanlyAt320dp_fontScale1_3_noClipOrTinyTargets() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(liquidGlass = true) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassTopBar(
                            title = "Term Assessment & Fee Summary",
                            subtitle = "Academic Session 2026-27",
                            onNavigationClick = {},
                            applyStatusBarInsets = false,
                            actions = {
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Alerts")
                                }
                            },
                            modifier = Modifier.testTag("test_glass_top_bar")
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(
                                title = "Monthly Attendance Overview",
                                subtitle = "Class 6-A summary",
                                leadingIcon = Icons.Default.School,
                                actionLabel = "View All",
                                onAction = {},
                                modifier = Modifier.testTag("test_section_header")
                            )

                            GlassCard(modifier = Modifier.testTag("test_glass_card")) {
                                Text("Pending Fee Dues: ₹1,250", modifier = Modifier.testTag("test_card_text"))
                            }

                            GlassListItem(
                                headline = "Mathematics Half-Yearly Marks",
                                supportingText = "All 38 learners graded",
                                badgeText = "₹1,250 Due",
                                isWarning = true,
                                leadingIcon = Icons.Default.AccountBalanceWallet,
                                onClick = {},
                                modifier = Modifier.testTag("test_glass_list_item")
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassButton(
                                    text = "Save Marks",
                                    onClick = {},
                                    variant = GlassButtonVariant.Primary,
                                    leadingIcon = Icons.Default.Assessment,
                                    modifier = Modifier.testTag("test_btn_primary")
                                )
                                GlassButton(
                                    text = "Export PDF",
                                    onClick = {},
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.testTag("test_btn_secondary")
                                )
                                GlassButton(
                                    text = "Skip",
                                    onClick = {},
                                    variant = GlassButtonVariant.Text,
                                    modifier = Modifier.testTag("test_btn_text")
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassChip(
                                    label = "All Classes",
                                    selected = true,
                                    onClick = {},
                                    modifier = Modifier.testTag("test_chip_normal")
                                )
                                GlassChip(
                                    label = "Dues Pending",
                                    selected = false,
                                    isWarning = true,
                                    leadingIcon = Icons.Default.WarningAmber,
                                    onClick = {},
                                    modifier = Modifier.testTag("test_chip_warning")
                                )
                            }

                            GlassTextField(
                                value = "Class 6-A",
                                onValueChange = {},
                                label = "Class & Section",
                                supportingText = "Active section",
                                modifier = Modifier.testTag("test_text_field")
                            )

                            EmptyState(
                                title = "No Pending Requests",
                                message = "New join requests will appear here.",
                                actionLabel = "Refresh",
                                onAction = {},
                                modifier = Modifier.testTag("test_empty_state")
                            )

                            ErrorState(
                                title = "Offline Mode",
                                message = "Changes will sync when internet returns.",
                                retryLabel = "Retry Now",
                                onRetry = {},
                                modifier = Modifier.testTag("test_error_state")
                            )

                            LoadingState(
                                itemCount = 2,
                                modifier = Modifier.testTag("test_loading_state")
                            )
                        }

                        GlassBottomBar(
                            items = listOf(
                                GlassBottomBarItem("home", "Home", Icons.Default.Home, testTag = "test_nav_home"),
                                GlassBottomBarItem("students", "Students", Icons.Default.Groups, testTag = "test_nav_students"),
                                GlassBottomBarItem("marks", "Marks", Icons.Default.EditNote, testTag = "test_nav_marks"),
                                GlassBottomBarItem("reports", "Reports", Icons.Default.Description, testTag = "test_nav_reports")
                            ),
                            selectedId = "home",
                            onSelect = {},
                            applyNavigationBarInsets = false,
                            modifier = Modifier.testTag("test_glass_bottom_bar")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val topBarBounds = composeRule.onNodeWithTag("test_glass_top_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val topBarTitle = composeRule.onNodeWithTag("glass_top_bar_title").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "TopBar title must wrap normally (topBar=${topBarBounds.width}, w=${topBarTitle.width}, h=${topBarTitle.height})",
            topBarTitle.width > topBarTitle.height
        )
        assertTrue("TopBar title right <= 320dp", topBarTitle.right <= 320.5.dp)

        val navBtn = composeRule.onNodeWithTag("glass_top_bar_nav_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("TopBar nav button >= 48dp", navBtn.height >= 47.5.dp && navBtn.width >= 47.5.dp)

        val secTitle = composeRule.onNodeWithTag("section_header_title").assertIsDisplayed().getUnclippedBoundsInRoot()
        val secAction = composeRule.onNodeWithTag("section_header_action").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "SectionHeader title not squeezed vertically (w=${secTitle.width}, h=${secTitle.height})",
            secTitle.width > secTitle.height
        )
        assertTrue("SectionHeader action >= 48dp", secAction.height >= 47.5.dp)
        assertTrue("SectionHeader action fits inside 320dp", secAction.right <= 320.5.dp)

        listOf(
            "test_glass_card",
            "test_glass_list_item",
            "test_btn_primary",
            "test_btn_secondary",
            "test_btn_text",
            "test_chip_normal",
            "test_chip_warning",
            "test_text_field",
            "test_empty_state",
            "test_error_state",
            "test_loading_state",
            "test_glass_bottom_bar"
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue("$tag right (${bounds.right}) <= 320.5dp", bounds.right <= 320.5.dp)
        }

        listOf(
            "test_glass_list_item",
            "test_btn_primary",
            "test_btn_secondary",
            "test_btn_text",
            "test_chip_normal",
            "test_chip_warning",
            "empty_state_action",
            "error_state_retry",
            "test_nav_home"
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue("$tag touch height >= 48dp (was ${bounds.height})", bounds.height >= 47.5.dp)
        }
    }

    @Test
    fun glassDialog_320dp_font1_3_scrollsAndKeepsButtonsReachable() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(liquidGlass = true) {
                    GlassDialog(
                        onDismissRequest = {},
                        title = "Confirm Session Archive Operation",
                        subtitle = "This action updates the active workspace",
                        icon = Icons.Default.WarningAmber,
                        confirmLabel = "Confirm Archive",
                        dismissLabel = "Cancel",
                        onConfirm = {},
                        onDismiss = {}
                    ) {
                        repeat(12) { idx ->
                            Text("Detail line ${idx + 1}: All student marks and attendance logs remain safely backed up.")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val titleBounds = composeRule.onNodeWithTag("glass_dialog_title").assertIsDisplayed().getUnclippedBoundsInRoot()
        val confirmBounds = composeRule.onNodeWithTag("glass_dialog_confirm").assertIsDisplayed().getUnclippedBoundsInRoot()
        val dismissBounds = composeRule.onNodeWithTag("glass_dialog_dismiss").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("Dialog title fits <= 320dp", titleBounds.right <= 320.5.dp)
        assertTrue("Confirm button >= 48dp & inside 320dp", confirmBounds.height >= 47.5.dp && confirmBounds.right <= 320.5.dp)
        assertTrue("Dismiss button >= 48dp & inside 320dp", dismissBounds.height >= 47.5.dp && dismissBounds.right <= 320.5.dp)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun glassSheet_320dp_font1_3_rendersAndScrollsWithoutOverflow() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(liquidGlass = true) {
                    GlassSheet(
                        onDismissRequest = {},
                        title = "Filter Fee Defaulters",
                        subtitle = "Select class & balance threshold",
                        footer = {
                            GlassButton(
                                text = "Apply Filter",
                                onClick = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheet_apply_btn")
                            )
                        }
                    ) {
                        repeat(10) { idx ->
                            GlassListItem(
                                headline = "Class ${idx + 1} Summary",
                                badgeText = "₹${(idx + 1) * 500}",
                                isWarning = idx % 2 == 0
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val titleBounds = composeRule.onNodeWithTag("glass_sheet_title").assertIsDisplayed().getUnclippedBoundsInRoot()
        val closeBounds = composeRule.onNodeWithTag("glass_sheet_close").assertIsDisplayed().getUnclippedBoundsInRoot()
        val applyBounds = composeRule.onNodeWithTag("sheet_apply_btn").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("Sheet title fits <= 320dp", titleBounds.right <= 320.5.dp)
        assertTrue("Sheet close button >= 48dp", closeBounds.height >= 47.5.dp && closeBounds.width >= 47.5.dp)
        assertTrue("Sheet footer button >= 48dp & fits <= 320dp", applyBounds.height >= 47.5.dp && applyBounds.right <= 320.5.dp)
    }

    @Test
    fun liquidGlass_toggleSwitchesBetweenBlurTranslucentAndSolidSurface() {
        // Android 12+ with Liquid glass ON -> translucent + blur active
        val capableOn = GlassStyleConfig(liquidGlass = true, blurSupportedByDevice = true)
        assertTrue(capableOn.glassEnabled)
        assertTrue(capableOn.useBackdropBlur)
        assertTrue(isGlassBlurActive(capableOn, sdkInt = Build.VERSION_CODES.S))

        // Liquid glass OFF -> solid surfaces, no blur
        val capableOff = GlassStyleConfig(liquidGlass = false, blurSupportedByDevice = true)
        assertFalse(capableOff.glassEnabled)
        assertFalse(capableOff.useBackdropBlur)
        assertFalse(isGlassBlurActive(capableOff, sdkInt = Build.VERSION_CODES.S))

        // Older phone (API < 31) with Liquid glass ON -> translucent surfaces WITHOUT blur
        val olderPhoneOn = GlassStyleConfig(liquidGlass = true, blurSupportedByDevice = false)
        assertTrue("Older phone with Liquid glass ON must render translucent surface", olderPhoneOn.glassEnabled)
        assertFalse("Older phone must NOT enable RenderEffect blur", olderPhoneOn.useBackdropBlur)
        assertFalse(isGlassBlurActive(olderPhoneOn, sdkInt = Build.VERSION_CODES.P))

        var liquidGlassState by mutableStateOf(true)
        composeRule.setContent {
            SchoolAppTheme(liquidGlass = liquidGlassState) {
                Box(modifier = Modifier.width(300.dp)) {
                    GlassSurface(modifier = Modifier.testTag("blur_check_surface")) {
                        Text("Surface Content")
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("blur_check_surface").assert(
            SemanticsMatcher.expectValue(GlassBlurActiveKey, true)
        ).assert(
            SemanticsMatcher.expectValue(GlassLiquidEnabledKey, true)
        )

        liquidGlassState = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("blur_check_surface").assert(
            SemanticsMatcher.expectValue(GlassBlurActiveKey, false)
        ).assert(
            SemanticsMatcher.expectValue(GlassLiquidEnabledKey, false)
        )
    }

    @Test
    fun appearanceCard_containsOnlyTwoSwitches_andWorksAt320dpFont1_5() {
        var darkState by mutableStateOf(false)
        var glassState by mutableStateOf(true)
        var hindiState by mutableStateOf(false)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.5f)) {
                SchoolAppTheme(darkTheme = darkState, liquidGlass = glassState) {
                    Box(modifier = Modifier.width(320.dp)) {
                        AppearanceSettingsCard(
                            settings = AppearanceSettings(
                                darkMode = darkState,
                                liquidGlass = glassState,
                                defaultLiquidGlass = true,
                                isBlurSupportedByDevice = true,
                                isLowRamDevice = false
                            ),
                            onDarkModeChange = { darkState = it },
                            onLiquidGlassChange = { glassState = it },
                            isHindi = hindiState
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_appearance_card").assertIsDisplayed()

        // Must contain ONLY two switches and zero other appearance controls
        val switches = composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        ).fetchSemanticsNodes()
        assertEquals("Appearance card must have ONLY two switches", 2, switches.size)

        val darkSwitch = composeRule.onNodeWithTag("appearance_dark_mode_switch").assertIsDisplayed()
        val glassSwitch = composeRule.onNodeWithTag("appearance_liquid_glass_switch").assertIsDisplayed()

        // Verify no Light/Dark/System or Simple look UI remains
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_theme_system").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_theme_light").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_theme_dark").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_simple_look_switch").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Simple look", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("System", ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Light", ignoreCase = true).fetchSemanticsNodes().size)

        // Verify N6A 320dp @ fontScale 1.5f bounds and >= 48dp touch targets
        val cardBounds = composeRule.onNodeWithTag("settings_appearance_card").getUnclippedBoundsInRoot()
        val darkBounds = darkSwitch.getUnclippedBoundsInRoot()
        val glassBounds = glassSwitch.getUnclippedBoundsInRoot()
        assertTrue("Appearance card fits <= 320dp (was ${cardBounds.right})", cardBounds.right <= 320.5.dp)
        assertTrue("Dark switch touch target >= 48dp (w=${darkBounds.width}, h=${darkBounds.height})", darkBounds.height >= 47.5.dp && darkBounds.width >= 47.5.dp)
        assertTrue("Liquid glass switch touch target >= 48dp (w=${glassBounds.width}, h=${glassBounds.height})", glassBounds.height >= 47.5.dp && glassBounds.width >= 47.5.dp)
        assertTrue("Dark switch right <= 320dp", darkBounds.right <= 320.5.dp)
        assertTrue("Liquid glass switch right <= 320dp", glassBounds.right <= 320.5.dp)

        // Verify instant toggle callbacks
        darkSwitch.performClick()
        glassSwitch.performClick()
        composeRule.waitForIdle()
        assertTrue(darkState)
        assertFalse(glassState)

        // Verify Hindi labels also render cleanly at 320dp @ fontScale 1.5f
        hindiState = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("डार्क मोड").assertIsDisplayed()
        composeRule.onNodeWithText("लिक्विड ग्लास").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("सिम्पल लुक", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun darkModeFirstLaunch_followsSystemOnceThenPersistsUserChoice() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val capable = DeviceCapabilitySnapshot(
            blurSupportedByDevice = true,
            isLowRamDevice = false,
            defaultLiquidGlass = true
        )

        // Case 1: Phone starts in Dark mode -> first launch resolves true & persists it
        clearAppearancePrefs(context)
        val firstLaunchDark = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { true },
            capability = capable
        )
        assertTrue("First launch should follow phone dark mode once", firstLaunchDark.settings.value.darkMode)

        // Later launch when phone switches to Light mode -> MUST stay true (user's persisted choice)
        val laterLaunchWhenPhoneIsLight = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = capable
        )
        assertTrue("After first launch, Dark mode must ignore system changes", laterLaunchWhenPhoneIsLight.settings.value.darkMode)

        // Case 2: Phone starts in Light mode -> first launch resolves false & persists it
        clearAppearancePrefs(context)
        val firstLaunchLight = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = capable
        )
        assertFalse("First launch should follow phone light mode once", firstLaunchLight.settings.value.darkMode)

        // Later launch when phone switches to Dark mode -> MUST stay false
        val laterLaunchWhenPhoneIsDark = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { true },
            capability = capable
        )
        assertFalse("After first launch, Light choice must ignore system changes", laterLaunchWhenPhoneIsDark.settings.value.darkMode)

        // User toggles Dark mode On -> persists across restarts
        laterLaunchWhenPhoneIsDark.setDarkMode(true)
        val reloaded = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = capable
        )
        assertTrue(reloaded.settings.value.darkMode)
    }

    @Test
    fun legacyPreferences_migrateDarkLightSystemAndSimpleLookCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(AppearancePrefsStore.PREFS_NAME, Context.MODE_PRIVATE)
        val capable = DeviceCapabilitySnapshot(
            blurSupportedByDevice = true,
            isLowRamDevice = false,
            defaultLiquidGlass = true
        )

        // 1. Legacy DARK + Simple look ON -> Dark mode On, Liquid glass Off
        clearAppearancePrefs(context)
        prefs.edit()
            .putString(AppearancePrefsStore.LEGACY_KEY_THEME_MODE, "dark")
            .putBoolean(AppearancePrefsStore.LEGACY_KEY_SIMPLE_LOOK, true)
            .commit()
        val migratedDarkSimple = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = capable
        )
        assertTrue("Legacy DARK must migrate to Dark mode On", migratedDarkSimple.settings.value.darkMode)
        assertFalse("Legacy Simple look ON must migrate to Liquid glass Off", migratedDarkSimple.settings.value.liquidGlass)
        assertFalse("Legacy theme key should be cleaned up", prefs.contains(AppearancePrefsStore.LEGACY_KEY_THEME_MODE))
        assertFalse("Legacy simple look key should be cleaned up", prefs.contains(AppearancePrefsStore.LEGACY_KEY_SIMPLE_LOOK))

        // 2. Legacy LIGHT + Simple look OFF -> Dark mode Off, Liquid glass On
        clearAppearancePrefs(context)
        prefs.edit()
            .putString(AppearancePrefsStore.LEGACY_KEY_THEME_MODE, "light")
            .putBoolean(AppearancePrefsStore.LEGACY_KEY_SIMPLE_LOOK, false)
            .commit()
        val migratedLightGlass = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { true },
            capability = capable
        )
        assertFalse("Legacy LIGHT must migrate to Dark mode Off", migratedLightGlass.settings.value.darkMode)
        assertTrue("Legacy Simple look OFF must migrate to Liquid glass On", migratedLightGlass.settings.value.liquidGlass)

        // 3. Legacy SYSTEM -> resolves once from phone (Dark) and persists permanently
        clearAppearancePrefs(context)
        prefs.edit()
            .putString(AppearancePrefsStore.LEGACY_KEY_THEME_MODE, "system")
            .commit()
        val migratedSystemDark = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { true },
            capability = capable
        )
        assertTrue("Legacy SYSTEM should resolve once from phone (dark)", migratedSystemDark.settings.value.darkMode)
        val afterSystemMigration = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = capable
        )
        assertTrue("Migrated SYSTEM value must persist and ignore later phone changes", afterSystemMigration.settings.value.darkMode)

        // 4. Legacy SYSTEM -> resolves once from phone (Light) and persists permanently
        clearAppearancePrefs(context)
        prefs.edit()
            .putString(AppearancePrefsStore.LEGACY_KEY_THEME_MODE, "system")
            .commit()
        val migratedSystemLight = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = capable
        )
        assertFalse("Legacy SYSTEM should resolve once from phone (light)", migratedSystemLight.settings.value.darkMode)
    }

    @Test
    fun liquidGlassDefault_matchesDeviceCapabilityAndPersists() {
        assertFalse("Android 9 (API 28) defaults Liquid glass Off", DeviceCapabilityDetector.defaultLiquidGlassEnabled(sdkInt = 28, isLowRamDevice = false, totalMemoryBytes = 6_000_000_000L))
        assertFalse("Android 11 (API 30) defaults Liquid glass Off", DeviceCapabilityDetector.defaultLiquidGlassEnabled(sdkInt = 30, isLowRamDevice = false, totalMemoryBytes = 6_000_000_000L))
        assertFalse("Low-RAM device defaults Liquid glass Off", DeviceCapabilityDetector.defaultLiquidGlassEnabled(sdkInt = 34, isLowRamDevice = true, totalMemoryBytes = 6_000_000_000L))
        assertFalse("Sub-2GB RAM device defaults Liquid glass Off", DeviceCapabilityDetector.defaultLiquidGlassEnabled(sdkInt = 34, isLowRamDevice = false, totalMemoryBytes = 1_500_000_000L))
        assertTrue("Capable Android 12+ device defaults Liquid glass On", DeviceCapabilityDetector.defaultLiquidGlassEnabled(sdkInt = 31, isLowRamDevice = false, totalMemoryBytes = 4_000_000_000L))
        assertTrue("Capable Android 14 device defaults Liquid glass On", DeviceCapabilityDetector.defaultLiquidGlassEnabled(sdkInt = 34, isLowRamDevice = false, totalMemoryBytes = 6_000_000_000L))

        val context = ApplicationProvider.getApplicationContext<Context>()

        // Capable device defaults On
        clearAppearancePrefs(context)
        val capableStore = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = DeviceCapabilitySnapshot(blurSupportedByDevice = true, isLowRamDevice = false, defaultLiquidGlass = true)
        )
        assertTrue(capableStore.settings.value.liquidGlass)

        // Older / low-RAM device defaults Off, and user toggle persists
        clearAppearancePrefs(context)
        val olderSnapshot = DeviceCapabilitySnapshot(blurSupportedByDevice = false, isLowRamDevice = true, defaultLiquidGlass = false)
        val olderStore = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = olderSnapshot
        )
        assertFalse(olderStore.settings.value.liquidGlass)
        olderStore.setLiquidGlass(true)

        val reloadedOlder = AppearancePrefsStore(
            context = context,
            systemDarkProvider = { false },
            capability = olderSnapshot
        )
        assertTrue("User toggling Liquid glass On on older phone must persist", reloadedOlder.settings.value.liquidGlass)
    }

    @Test
    fun reduceMotionHelper_returnsZeroDurationsWhenEnabled() {
        assertTrue(MotionPreferences.isReduceMotionActive(animatorDurationScale = 0f, animatorsEnabled = true))
        assertTrue(MotionPreferences.isReduceMotionActive(animatorDurationScale = 1f, animatorsEnabled = false))
        assertFalse(MotionPreferences.isReduceMotionActive(animatorDurationScale = 1f, animatorsEnabled = true))

        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(MotionPreferences.isReduceMotionEnabled(context))
        val reducedMotion = MotionPreferences.resolveMotionConfig(context)
        assertEquals(0, reducedMotion.screenTransitionDurationMs())
        assertEquals(0, reducedMotion.pressFeedbackDurationMs())
        assertEquals(0, reducedMotion.listItemEnterDurationMs())
        assertFalse(reducedMotion.shouldAnimateShimmer)

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertFalse(MotionPreferences.isReduceMotionEnabled(context))
        val normalMotion = MotionPreferences.resolveMotionConfig(context)
        assertEquals(MotionConfig.SCREEN_TRANSITION_MS, normalMotion.screenTransitionDurationMs())
        assertEquals(MotionConfig.PRESS_FEEDBACK_MS, normalMotion.pressFeedbackDurationMs())
        assertEquals(MotionConfig.LIST_ITEM_ENTER_MS, normalMotion.listItemEnterDurationMs())
        assertTrue(normalMotion.shouldAnimateShimmer)
    }

    @Test
    fun designPreview_completelyRemovedFromAppRoutesRegistryAboutAndSources() {
        // 1. Settings > About card must NOT show Design Preview button
        composeRule.setContent {
            SchoolAppTheme {
                SettingsAboutAndLegalCard(
                    versionName = "1.0.0",
                    versionCode = 1,
                    onOpenLegalDoc = { _: LegalDocType -> }
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("settings_about_design_preview_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Design Preview", substring = true, ignoreCase = true).fetchSemanticsNodes().size)

        // 2. DebugDesignPreviewScreen class must not exist on classpath
        try {
            Class.forName("com.example.ui.DebugDesignPreviewScreenKt")
            fail("DebugDesignPreviewScreenKt should have been completely removed")
        } catch (_: ClassNotFoundException) {
            // expected
        }

        // 3. AppRoutes, AppNavigationRegistry, SectionCardGroup, SettingsJumpAction & SettingsCatalog have no Design Preview
        val routeFields = AppRoutes::class.java.declaredFields
            .filter { it.type == String::class.java }
            .map { it.name to (it.get(null) as String) }
        assertFalse(routeFields.any { it.first.contains("DESIGN_PREVIEW", ignoreCase = true) })
        assertFalse(routeFields.any { it.second.contains("design_preview", ignoreCase = true) })
        assertFalse(AppNavigationRegistry.allRoutes.any { it.route.contains("design_preview", ignoreCase = true) })
        assertFalse(SectionCardGroup.entries.any { it.name == "MANAGE_TOOLS" || it.titleEn.contains("Developer Tools", ignoreCase = true) })
        assertFalse(SettingsJumpAction.entries.any { it.name.contains("DESIGN_PREVIEW", ignoreCase = true) })
        assertFalse(SettingsCatalog.allEntries.any { it.titleEn.contains("Design Preview", ignoreCase = true) })

        // 4. Release-style source scan: verify zero references remain in main/debug/release source trees
        val srcRoots = listOf("src/main", "src/debug", "src/release", "app/src/main", "app/src/debug", "app/src/release")
            .map { File(it) }
            .filter { it.exists() && it.isDirectory }
        assertTrue("Expected at least one source root to exist for release-style check", srcRoots.isNotEmpty())
        val forbiddenTokens = listOf(
            "DebugDesignPreviewScreen",
            "ROUTE_DESIGN_PREVIEW",
            "addDebugDesignPreviewRoute",
            "OPEN_DESIGN_PREVIEW",
            "Design Preview",
            "debug_design_preview",
            "MANAGE_TOOLS"
        )
        srcRoots.forEach { root ->
            root.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
                .forEach { file ->
                    val content = file.readText()
                    forbiddenTokens.forEach { token ->
                        assertFalse(
                            "Forbidden Design Preview reference '$token' found in ${file.path}",
                            content.contains(token)
                        )
                    }
                }
        }
    }
}
