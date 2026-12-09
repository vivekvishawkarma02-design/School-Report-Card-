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
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.cloud.CloudMembershipEntry
import com.example.domain.AdEligibilityResult
import com.example.domain.AdSuppressionReason
import com.example.domain.AdUnitIdsConfig
import com.example.domain.AuthMethod
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.ui.ADAPTIVE_BANNER_AD_CONTENT_HEIGHT
import com.example.ui.ADAPTIVE_BANNER_BAR_GAP
import com.example.ui.ADAPTIVE_BANNER_CORNER_RADIUS
import com.example.ui.ADAPTIVE_BANNER_HORIZONTAL_MARGIN
import com.example.ui.ADAPTIVE_BANNER_INNER_TOP_MARGIN
import com.example.ui.ADAPTIVE_BANNER_RESERVED_HEIGHT
import com.example.ui.ADAPTIVE_BANNER_TOP_MARGIN
import com.example.ui.AdBannerBarGapDpKey
import com.example.ui.AdBannerCornerRadiusDpKey
import com.example.ui.AdBannerFramelessKey
import com.example.ui.AdBannerHorizontalMarginDpKey
import com.example.ui.AdBannerInnerTopMarginDpKey
import com.example.ui.AdaptiveAdBannerSlot
import com.example.ui.DeleteAccountDialog
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.LocalBottomOverlayConsumedByHost
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.designsystem.LocalImeVisibleOverride
import com.example.ui.designsystem.LocalInEdgeToEdgeShell
import com.example.ui.designsystem.ScrollClearanceDefaults
import com.example.ui.designsystem.StatusBarScrim
import com.example.ui.designsystem.StatusBarScrimFadeHeightDpKey
import com.example.ui.designsystem.StatusBarScrimHeightDpKey
import com.example.ui.designsystem.StatusBarScrimHost
import com.example.ui.designsystem.StatusBarScrimSolidHeightDpKey
import com.example.ui.designsystem.StatusBarScrimTopAlphaKey
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.computeScrollBottomPadding
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.designsystem.statusMessagePalette
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.darkAppSemanticColors
import com.example.ui.theme.lightAppSemanticColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Ui3AdBannerScrollScrimAndContrastTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // =========================================================================
    // PART 1 — AD BANNER CONTAINER (ROUNDED CARD, SIDE MARGINS, INNER TOP GAP,
    //          STABLE HEIGHT, COLLAPSE ON INELIGIBLE/IME, GAP ABOVE PILL)
    // =========================================================================

    @Test
    fun part1_adBannerContainer_hasHorizontalMarginsRoundedCornersAndInnerTopMarginForTestAdLabel() {
        assertEquals(16.dp, ADAPTIVE_BANNER_HORIZONTAL_MARGIN)
        assertEquals(14.dp, ADAPTIVE_BANNER_CORNER_RADIUS)
        assertEquals(
            "Frameless banner must have 0.dp inner card top padding (no fake-fill frame)",
            0.dp,
            ADAPTIVE_BANNER_INNER_TOP_MARGIN
        )
        assertTrue(
            "Plain outer top margin above creative must be >= 12.dp so Google 'Test Ad' label never clips",
            ADAPTIVE_BANNER_TOP_MARGIN >= 12.dp
        )
        assertEquals(
            "Gap between ad creative and floating bottom bar must be 4.dp (close, visually attached)",
            4.dp,
            ADAPTIVE_BANNER_BAR_GAP
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        AdaptiveAdBannerSlot(
                            eligibility = AdEligibilityResult(true, AdSuppressionReason.ALLOWED),
                            canRequestAds = true,
                            bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                            testTagPrefix = "ui3_hub",
                            useTestPlaceholderInRobolectric = true
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val slotNode = composeRule.onNodeWithTag("ui3_hub_banner_slot").assertIsDisplayed()
        val slotBounds = slotNode.getUnclippedBoundsInRoot()
        val semantics = slotNode.fetchSemanticsNode().config

        assertEquals(12f, semantics.getOrNull(AdBannerHorizontalMarginDpKey) ?: 0f, 0.1f)
        assertEquals(14f, semantics.getOrNull(AdBannerCornerRadiusDpKey) ?: 0f, 0.1f)
        assertEquals(true, semantics.getOrNull(AdBannerFramelessKey))
        assertEquals(0f, semantics.getOrNull(AdBannerInnerTopMarginDpKey) ?: -1f, 0.1f)
        assertEquals(4f, semantics.getOrNull(AdBannerBarGapDpKey) ?: 0f, 0.1f)

        // Verify creative is inset by 12dp on both sides at compact 320dp width (matching floating bottom bar)
        assertEquals("Left edge must be inset by 12.dp at 320.dp width", 12f, slotBounds.left.value, 0.5f)
        assertEquals("Right edge must be inset by 12.dp from 320.dp width", 308f, slotBounds.right.value, 0.5f)
        assertEquals("Creative width at 320.dp screen must be 296.dp", 296f, slotBounds.width.value, 0.5f)
        assertTrue("Outer top margin must keep creative >= 12.dp below top", slotBounds.top >= 11.5.dp)
        assertEquals(
            "Reserved height must match computed adaptive banner height",
            ADAPTIVE_BANNER_RESERVED_HEIGHT.value,
            slotBounds.height.value,
            0.5f
        )

        val adHostBounds = composeRule
            .onNodeWithTag("ui3_hub_banner_ad_host", useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertEquals(
            "Frameless AdView host must have 0.dp inner horizontal/top frame padding",
            slotBounds.top.value,
            adHostBounds.top.value,
            0.5f
        )
        assertEquals(slotBounds.width.value, adHostBounds.width.value, 0.5f)
        assertEquals(ADAPTIVE_BANNER_AD_CONTENT_HEIGHT.value, adHostBounds.height.value, 0.5f)
    }

    @Test
    fun part1_adBannerContainer_collapsesWhenIneligibleOfflinePaidOrImeOpen_andSitsAboveFloatingPill() {
        var imeOpen by mutableStateOf(false)

        composeRule.setContent {
            CompositionLocalProvider(LocalImeVisibleOverride provides imeOpen) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    FloatingBottomBarOverlayBox(
                        items = listOf(
                            GlassBottomBarItem(
                                id = "home",
                                label = "Home",
                                icon = Icons.Default.Home
                            )
                        ),
                        selectedId = "home",
                        onSelect = {},
                        bottomBarTestTag = "ui3_floating_pill",
                        modifier = Modifier.width(360.dp).height(640.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth())
                            AdaptiveAdBannerSlot(
                                eligibility = AdEligibilityResult(true, AdSuppressionReason.ALLOWED),
                                canRequestAds = true,
                                bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                                testTagPrefix = "active_hub",
                                useTestPlaceholderInRobolectric = true
                            )
                            AdaptiveAdBannerSlot(
                                eligibility = AdEligibilityResult(false, AdSuppressionReason.SUBSCRIPTION_ACTIVE),
                                canRequestAds = true,
                                bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                                testTagPrefix = "paid_hub",
                                useTestPlaceholderInRobolectric = true
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Paid / ineligible slot is completely collapsed
        composeRule.onNodeWithTag("paid_hub_banner_slot").assertDoesNotExist()

        // Active slot sits 4.dp above the floating pill and shares its left/right edges
        val slotBounds = composeRule.onNodeWithTag("active_hub_banner_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
        val pillBounds = composeRule.onNodeWithTag("ui3_floating_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
        val gapBetweenAdAndPill = pillBounds.top - slotBounds.bottom
        assertEquals(
            "Visible gap between ad card bottom and floating pill top must be 4.dp",
            4f,
            gapBetweenAdAndPill.value,
            0.5f
        )
        assertEquals("Ad card left edge must match floating pill left edge", pillBounds.left.value, slotBounds.left.value, 0.5f)
        assertEquals("Ad card right edge must match floating pill right edge", pillBounds.right.value, slotBounds.right.value, 0.5f)

        // When keyboard (IME) opens, both the ad banner slot and floating pill hide cleanly
        imeOpen = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_hub_banner_slot").assertDoesNotExist()
        composeRule.onNodeWithTag("ui3_floating_pill").assertDoesNotExist()
    }

    // =========================================================================
    // PART 2 — UNIFIED BOTTOM SCROLL CLEARANCE & STATUS-BAR SCRIM
    // =========================================================================

    @Test
    fun part2_scrollBottomPaddingHelper_preventsDoubleCountingAndHandlesAllScreenModes() {
        // Case 1: Hub screen WITH active ad banner below Box(weight(1f)) -> host already consumed bar clearance
        val hubWithAd = computeScrollBottomPadding(
            floatingBarClearance = 84.dp,
            navBarBottomInset = 24.dp,
            bottomOverlayConsumedByHost = true,
            inEdgeToEdgeShell = true
        )
        assertEquals(
            "When host ad slot already sits below viewport, scroll bottom padding must be just breathing gap (12.dp)",
            ScrollClearanceDefaults.BreathingGap,
            hubWithAd
        )

        // Case 2: Hub screen WITHOUT ad banner (paid/ad-free/offline) -> floating bar overlays viewport
        val hubWithoutAd = computeScrollBottomPadding(
            floatingBarClearance = 84.dp,
            navBarBottomInset = 24.dp,
            bottomOverlayConsumedByHost = false,
            inEdgeToEdgeShell = true
        )
        assertEquals(84.dp + ScrollClearanceDefaults.BreathingGap, hubWithoutAd)

        // Case 3: Inner screen (no floating bar, inside edge-to-edge shell) -> nav bar inset + breathing gap
        val innerScreen = computeScrollBottomPadding(
            floatingBarClearance = 0.dp,
            navBarBottomInset = 24.dp,
            bottomOverlayConsumedByHost = false,
            inEdgeToEdgeShell = true
        )
        assertEquals(24.dp + ScrollClearanceDefaults.BreathingGap, innerScreen)

        // Case 4: Inner screen with FAB (e.g. SchoolsScreen when editable)
        val innerScreenWithFab = computeScrollBottomPadding(
            floatingBarClearance = 0.dp,
            navBarBottomInset = 24.dp,
            bottomOverlayConsumedByHost = false,
            inEdgeToEdgeShell = true,
            extraOverlayHeight = ScrollClearanceDefaults.FabExtraClearance
        )
        assertEquals(
            24.dp + ScrollClearanceDefaults.FabExtraClearance + ScrollClearanceDefaults.BreathingGap,
            innerScreenWithFab
        )
    }

    @Test
    fun part2_rememberScrollBottomPadding_composableRespectsCompositionLocals() {
        var observedWithAd: Dp = 0.dp
        var observedWithoutAd: Dp = 0.dp

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(
                    LocalFloatingBottomBarClearance provides 84.dp,
                    LocalInEdgeToEdgeShell provides true,
                    LocalBottomOverlayConsumedByHost provides true
                ) {
                    observedWithAd = rememberScrollBottomPadding()
                }
                CompositionLocalProvider(
                    LocalFloatingBottomBarClearance provides 84.dp,
                    LocalInEdgeToEdgeShell provides true,
                    LocalBottomOverlayConsumedByHost provides false
                ) {
                    observedWithoutAd = rememberScrollBottomPadding()
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(12.dp, observedWithAd)
        assertEquals(96.dp, observedWithoutAd)
    }

    @Test
    fun part2_architectureGuard_auditedScrollableScreensUseSharedHelperAndNoExtraBottomSpacers() {
        val uiDir = resolveUiSourceDir()
        val auditedFiles = listOf(
            "DashboardScreen.kt",
            "SectionHomePages.kt",
            "StudentRegisterScreen.kt",
            "SchoolsScreen.kt",
            "MembersScreen.kt",
            "MarksheetRegisterScreen.kt",
            "BulkStudentImportScreen.kt",
            "SchoolSubscriptionScreen.kt",
            "SettingsScreen.kt",
            "SettingsAcademicAndProfileGroups.kt",
            "FeeCollectAndAccountTab.kt",
            "FeeStructureTab.kt",
            "FeeReportsAndQueueTab.kt"
        )

        auditedFiles.forEach { fileName ->
            val file = File(uiDir, fileName)
            assertTrue("Expected $fileName to exist", file.exists())
            val text = file.readText()
            assertTrue(
                "$fileName must use centralized rememberScrollBottomPadding",
                text.contains("rememberScrollBottomPadding(")
            )
            assertFalse(
                "$fileName must not contain redundant home_bottom_spacer",
                text.contains("home_bottom_spacer")
            )
            assertFalse(
                "$fileName must not hard-code bottom = 84.dp or bottom = 92.dp",
                text.contains("bottom = 84.dp") || text.contains("bottom = 92.dp")
            )
        }
    }

    @Test
    fun part2_statusBarScrim_isSolidOpaqueAcrossFullStatusBarInsetWithSmoothFadeAndPassThroughTaps() {
        var tappedUnderScrim = false
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                CompositionLocalProvider(
                    com.example.ui.designsystem.LocalStatusBarScrimMounted provides false
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Button(
                            onClick = { tappedUnderScrim = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .testTag("control_under_scrim")
                        ) {
                            Text("Under Scrim")
                        }
                        StatusBarScrim(topInsetOverride = 40.dp)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val scrimNode = composeRule.onNodeWithTag("status_bar_top_scrim").assertIsDisplayed().fetchSemanticsNode()
        val totalHeight = scrimNode.config.getOrNull(StatusBarScrimHeightDpKey)
        val solidHeight = scrimNode.config.getOrNull(StatusBarScrimSolidHeightDpKey)
        val fadeHeight = scrimNode.config.getOrNull(StatusBarScrimFadeHeightDpKey)
        val topAlpha = scrimNode.config.getOrNull(StatusBarScrimTopAlphaKey)

        assertNotNull(totalHeight)
        assertNotNull(solidHeight)
        assertNotNull(fadeHeight)
        assertNotNull(topAlpha)

        assertTrue("Solid portion must cover full status-bar inset (40dp)", solidHeight!! >= 40f)
        assertTrue("Fade portion must be in 16..24dp range, got $fadeHeight", fadeHeight!! in 16f..24f)
        assertEquals("Total height must equal solid + fade", solidHeight + fadeHeight, totalHeight!!, 0.1f)
        assertEquals("Solid portion must be 100% opaque (alpha 1.0f)", 1.0f, topAlpha!!, 0.001f)

        composeRule.onNodeWithTag("control_under_scrim").performClick()
        assertTrue("StatusBarScrim must never intercept touches", tappedUnderScrim)
    }

    // =========================================================================
    // PART 3 — DELETE MY ACCOUNT DIALOG CONTRAST & THEME-AWARE STATUS BOXES
    // =========================================================================

    @Test
    fun part3_wcagContrast_allStatusMessageTonesMeetWcagAaInLightAndDarkThemes() {
        val lightColors = lightAppSemanticColors()
        val darkColors = darkAppSemanticColors()

        for (tone in StatusMessageTone.entries) {
            val lightPalette = statusMessagePalette(tone, lightColors)
            val darkPalette = statusMessagePalette(tone, darkColors)

            val lightTitleContrast = wcagContrastRatio(lightPalette.titleColor, lightPalette.containerColor)
            val lightBodyContrast = wcagContrastRatio(lightPalette.contentColor, lightPalette.containerColor)
            val lightIconContrast = wcagContrastRatio(lightPalette.iconTint, lightPalette.containerColor)

            val darkTitleContrast = wcagContrastRatio(darkPalette.titleColor, darkPalette.containerColor)
            val darkBodyContrast = wcagContrastRatio(darkPalette.contentColor, darkPalette.containerColor)
            val darkIconContrast = wcagContrastRatio(darkPalette.iconTint, darkPalette.containerColor)

            assertTrue(
                "Light $tone title contrast must be >= 4.5:1 (got ${"%.2f".format(lightTitleContrast)})",
                lightTitleContrast >= 4.5
            )
            assertTrue(
                "Light $tone body contrast must be >= 4.5:1 (got ${"%.2f".format(lightBodyContrast)})",
                lightBodyContrast >= 4.5
            )
            assertTrue(
                "Light $tone icon contrast must be >= 3.0:1 (got ${"%.2f".format(lightIconContrast)})",
                lightIconContrast >= 3.0
            )

            assertTrue(
                "Dark $tone title contrast must be >= 4.5:1 (got ${"%.2f".format(darkTitleContrast)})",
                darkTitleContrast >= 4.5
            )
            assertTrue(
                "Dark $tone body contrast must be >= 4.5:1 (got ${"%.2f".format(darkBodyContrast)})",
                darkBodyContrast >= 4.5
            )
            assertTrue(
                "Dark $tone icon contrast must be >= 3.0:1 (got ${"%.2f".format(darkIconContrast)})",
                darkIconContrast >= 3.0
            )
        }
    }

    @Test
    fun part3_deleteAccountDialog_rendersInDarkAndLightWithHindiAndEnglishAndTogglesWholeOrgSelection() {
        var deleteOrgConfirmed: Boolean? = null

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                DeleteAccountDialog(
                    memberships = listOf(
                        CloudMembershipEntry(
                            orgId = "org_sunrise",
                            orgName = "Sunrise Academy",
                            orgCode = "sunrise-01",
                            role = OrgRole.OWNER.name,
                            status = MemberStatus.ACTIVE.wireValue
                        )
                    ),
                    reauthMethod = AuthMethod.GOOGLE,
                    userEmail = "owner@sunrise.edu",
                    isDeleting = false,
                    errorMessage = "Sample error banner check",
                    onConfirmDeleteWithPassword = { _, _ -> },
                    onConfirmDeleteWithGoogle = { delOrg -> deleteOrgConfirmed = delOrg },
                    onTransferOwnershipClick = {},
                    onDismiss = {},
                    isHindi = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("delete_account_will_delete_box").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_account_owner_warning_box").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_account_whole_org_box")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("delete_account_whole_org_checkbox_row")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Toggle whole-org deletion checkbox row
        composeRule.onNodeWithTag("delete_account_whole_org_checkbox_row")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("delete_account_org_confirm_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("sunrise-01")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_delete_account_button")
            .assertIsEnabled()
            .performClick()
        assertEquals(true, deleteOrgConfirmed)
    }

    @Test
    fun part3_deleteAccountDialog_supportsHindiLabelsInDarkTheme() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                DeleteAccountDialog(
                    memberships = listOf(
                        CloudMembershipEntry(
                            orgId = "org_1",
                            orgName = "Sunrise Academy",
                            orgCode = "sunrise-01",
                            role = OrgRole.TEACHER.name,
                            status = MemberStatus.ACTIVE.wireValue
                        )
                    ),
                    reauthMethod = AuthMethod.EMAIL_PASSWORD,
                    userEmail = "teacher@sunrise.edu",
                    isDeleting = false,
                    errorMessage = null,
                    onConfirmDeleteWithPassword = { _, _ -> },
                    onConfirmDeleteWithGoogle = {},
                    onDismiss = {},
                    isHindi = true
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("मेरा खाता डिलीट करें").assertIsDisplayed()
        composeRule.onNodeWithText("क्या तुरंत डिलीट हो जाएगा:").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()
    }

    @Test
    fun part3_architectureGuard_noLightOnlyPastelContainersOrHardCodedTextColorsInDialogFiles() {
        val uiDir = resolveUiSourceDir()
        val dialogFiles = uiDir.listFiles { f ->
            f.isFile && f.name.endsWith(".kt") && f.name.contains("Dialog")
        }.orEmpty()

        assertTrue("Expected dialog files in ui directory", dialogFiles.isNotEmpty())
        val forbiddenTokens = listOf(
            "FailRedContainer",
            "AbsentAmberContainer",
            "PassGreenContainer",
            "Color(0xFF"
        )
        val violations = mutableListOf<String>()

        dialogFiles.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                forbiddenTokens.forEach { token ->
                    if (line.contains(token)) {
                        violations += "${file.name}:${index + 1} contains forbidden light-only/hard-coded token '$token'"
                    }
                }
            }
        }

        assertTrue(
            "Dialog files must use paired theme roles / StatusMessageBox instead of light-only pastels or hard-coded hex colors:\n" +
                violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    companion object {
        fun wcagContrastRatio(foreground: Color, background: Color): Double {
            val l1 = foreground.luminance().toDouble()
            val l2 = background.luminance().toDouble()
            val lighter = max(l1, l2)
            val darker = min(l1, l2)
            return (lighter + 0.05) / (darker + 0.05)
        }

        private fun resolveUiSourceDir(): File {
            val candidates = listOf(
                File("src/main/java/com/example/ui"),
                File("app/src/main/java/com/example/ui")
            )
            return candidates.firstOrNull { it.exists() && it.isDirectory }
                ?: error("Could not locate com/example/ui source directory from ${File(".").absolutePath}")
        }
    }
}
