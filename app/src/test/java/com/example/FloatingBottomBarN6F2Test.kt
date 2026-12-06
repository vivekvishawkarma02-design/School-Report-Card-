package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassBottomBar
import com.example.ui.designsystem.GlassBottomBarFloatingKey
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassLiquidEnabledKey
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.designsystem.LocalImeVisibleOverride
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.theme.SchoolAppTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingBottomBarN6F2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun fiveHindiNavItems(manageBadge: Int = 0): List<GlassBottomBarItem> = listOf(
        GlassBottomBarItem(
            id = "dashboard",
            label = "होम",
            icon = Icons.Outlined.Home,
            selectedIcon = Icons.Filled.Home,
            contentDescription = "होम",
            testTag = "nav_home"
        ),
        GlassBottomBarItem(
            id = "section_students",
            label = "छात्र",
            icon = Icons.Outlined.Groups,
            selectedIcon = Icons.Filled.Groups,
            contentDescription = "छात्र",
            testTag = "nav_students"
        ),
        GlassBottomBarItem(
            id = "section_academics",
            label = "शैक्षणिक",
            icon = Icons.Outlined.School,
            selectedIcon = Icons.Filled.School,
            contentDescription = "शैक्षणिक",
            testTag = "nav_academics"
        ),
        GlassBottomBarItem(
            id = "section_finance",
            label = "वित्त",
            icon = Icons.Outlined.AccountBalanceWallet,
            selectedIcon = Icons.Filled.AccountBalanceWallet,
            contentDescription = "वित्त व संचालन",
            testTag = "nav_finance"
        ),
        GlassBottomBarItem(
            id = "section_manage",
            label = "प्रबंधन",
            icon = Icons.Outlined.Tune,
            selectedIcon = Icons.Filled.Tune,
            contentDescription = "प्रबंधन",
            badgeCount = manageBadge,
            testTag = "nav_manage"
        )
    )

    private fun fiveEnglishNavItems(manageBadge: Int = 0): List<GlassBottomBarItem> = listOf(
        GlassBottomBarItem(
            id = "dashboard",
            label = "Home",
            icon = Icons.Outlined.Home,
            selectedIcon = Icons.Filled.Home,
            contentDescription = "Home",
            testTag = "nav_home"
        ),
        GlassBottomBarItem(
            id = "section_students",
            label = "Students",
            icon = Icons.Outlined.Groups,
            selectedIcon = Icons.Filled.Groups,
            contentDescription = "Students",
            testTag = "nav_students"
        ),
        GlassBottomBarItem(
            id = "section_academics",
            label = "Academics",
            icon = Icons.Outlined.School,
            selectedIcon = Icons.Filled.School,
            contentDescription = "Academics",
            testTag = "nav_academics"
        ),
        GlassBottomBarItem(
            id = "section_finance",
            label = "Finance",
            icon = Icons.Outlined.AccountBalanceWallet,
            selectedIcon = Icons.Filled.AccountBalanceWallet,
            contentDescription = "Finance & Ops",
            testTag = "nav_finance"
        ),
        GlassBottomBarItem(
            id = "section_manage",
            label = "Manage",
            icon = Icons.Outlined.Tune,
            selectedIcon = Icons.Filled.Tune,
            contentDescription = "Manage",
            badgeCount = manageBadge,
            testTag = "nav_manage"
        )
    )

    @Test
    fun floatingVsEdgeAttachedForms_andHardwareGlassFallback() {
        var isFloating by mutableStateOf(true)
        var liquidGlass by mutableStateOf(true)
        val items = fiveEnglishNavItems()

        composeRule.setContent {
            SchoolAppTheme(liquidGlass = liquidGlass, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    GlassBottomBar(
                        items = items,
                        selectedId = "dashboard",
                        onSelect = {},
                        floating = isFloating,
                        applyNavigationBarInsets = false,
                        modifier = Modifier.testTag("test_bottom_bar_pill")
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Default floating = true has side margins (16dp on 360dp screen) and GlassBottomBarFloatingKey = true
        val floatingBounds = composeRule.onNodeWithTag("test_bottom_bar_pill")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlassBottomBarFloatingKey, true))
            .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, true))
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Floating pill left margin must be >= 12dp (was ${floatingBounds.left})",
            floatingBounds.left >= 11.5.dp
        )
        assertTrue(
            "Floating pill right margin must leave >= 12dp from 360dp edge (right=${floatingBounds.right})",
            floatingBounds.right <= 348.5.dp
        )
        assertTrue(
            "Floating pill height must be in 64..72dp range (was ${floatingBounds.height})",
            floatingBounds.height in 63.5.dp..72.5.dp
        )

        // 2. Switching to floating = false renders classic edge-attached bar spanning full 360dp width
        isFloating = false
        liquidGlass = false
        composeRule.waitForIdle()

        val attachedBounds = composeRule.onNodeWithTag("test_bottom_bar_pill")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlassBottomBarFloatingKey, false))
            .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, false))
            .assert(SemanticsMatcher.expectValue(GlassBlurActiveKey, false))
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Edge-attached bar must start at 0dp (was ${attachedBounds.left})",
            attachedBounds.left <= 0.5.dp
        )
        assertTrue(
            "Edge-attached bar must span 360dp (was ${attachedBounds.width})",
            attachedBounds.width >= 359.5.dp
        )
    }

    @Test
    fun slidingPillIndicator_alignsWithSelectedIndex_inLtrAndRtl_andSixTabs_andReduceMotion() {
        var selectedId by mutableStateOf("dashboard")
        var layoutDir by mutableStateOf(LayoutDirection.Ltr)
        val sixItems = fiveEnglishNavItems() + GlassBottomBarItem(
            id = "section_reports",
            label = "Reports",
            icon = Icons.Outlined.Assessment,
            selectedIcon = Icons.Filled.Assessment,
            contentDescription = "Reports",
            testTag = "nav_reports_extra"
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                SchoolAppTheme(reduceMotion = true) {
                    Box(modifier = Modifier.width(360.dp)) {
                        GlassBottomBar(
                            items = sixItems,
                            selectedId = selectedId,
                            onSelect = { selectedId = it.id },
                            applyNavigationBarInsets = false,
                            modifier = Modifier.testTag("six_tab_bar")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // In LTR, index 0 (Home) is on the far left; pill center aligns with Home tab center
        val homeBoundsLtr = composeRule.onNodeWithTag("nav_home").getUnclippedBoundsInRoot()
        val indicatorHomeLtr = composeRule.onNodeWithTag("glass_bottom_bar_indicator").getUnclippedBoundsInRoot()
        val homeCenterLtr = (homeBoundsLtr.left + homeBoundsLtr.right) / 2f
        val pillCenterHomeLtr = (indicatorHomeLtr.left + indicatorHomeLtr.right) / 2f
        assertTrue(
            "In LTR, indicator center ($pillCenterHomeLtr) must align with Home tab center ($homeCenterLtr)",
            kotlin.math.abs((pillCenterHomeLtr - homeCenterLtr).value) <= 4f
        )

        // Click 6th tab ("nav_reports_extra") -> pill jumps immediately in reduceMotion mode to 6th tab center
        composeRule.onNodeWithTag("nav_reports_extra").performClick()
        composeRule.waitForIdle()
        assertEquals("section_reports", selectedId)

        val reportsBoundsLtr = composeRule.onNodeWithTag("nav_reports_extra").getUnclippedBoundsInRoot()
        val indicatorReportsLtr = composeRule.onNodeWithTag("glass_bottom_bar_indicator").getUnclippedBoundsInRoot()
        val reportsCenterLtr = (reportsBoundsLtr.left + reportsBoundsLtr.right) / 2f
        val pillCenterReportsLtr = (indicatorReportsLtr.left + indicatorReportsLtr.right) / 2f
        assertTrue(
            "In LTR, indicator center ($pillCenterReportsLtr) must align with 6th tab center ($reportsCenterLtr)",
            kotlin.math.abs((pillCenterReportsLtr - reportsCenterLtr).value) <= 4f
        )

        // Switch to RTL -> 6th tab is now on the far LEFT and Home (1st tab) is on the far RIGHT
        layoutDir = LayoutDirection.Rtl
        composeRule.waitForIdle()

        val reportsBoundsRtl = composeRule.onNodeWithTag("nav_reports_extra").getUnclippedBoundsInRoot()
        val indicatorReportsRtl = composeRule.onNodeWithTag("glass_bottom_bar_indicator").getUnclippedBoundsInRoot()
        val reportsCenterRtl = (reportsBoundsRtl.left + reportsBoundsRtl.right) / 2f
        val pillCenterReportsRtl = (indicatorReportsRtl.left + indicatorReportsRtl.right) / 2f
        assertTrue(
            "In RTL, indicator center ($pillCenterReportsRtl) must align with 6th tab center ($reportsCenterRtl)",
            kotlin.math.abs((pillCenterReportsRtl - reportsCenterRtl).value) <= 4f
        )
    }

    @Test
    fun badge99Plus_andTalkBackSemantics_roleTab_selected_andPositionMOfN() {
        var selectedId by mutableStateOf("dashboard")
        val items = fiveHindiNavItems(manageBadge = 145)

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    GlassBottomBar(
                        items = items,
                        selectedId = selectedId,
                        onSelect = { selectedId = it.id },
                        isHindi = true,
                        applyNavigationBarInsets = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Badge > 99 renders "99+" without hiding the "प्रबंधन" label
        composeRule.onNodeWithText("99+").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_manage").assertTextContains("प्रबंधन")

        // Verify TalkBack Role.Tab, selected state, and "1 में से 5" .. "5 में से 5" stateDescription
        composeRule.onNodeWithTag("nav_home")
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 में से 5"))

        composeRule.onNodeWithTag("nav_finance")
            .assertIsNotSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "4 में से 5"))

        // Full title ("वित्त व संचालन") is preserved in contentDescription even when compact label is "वित्त"
        val financeNode = composeRule.onNodeWithTag("nav_finance").fetchSemanticsNode()
        val contentDescList = financeNode.config[SemanticsProperties.ContentDescription]
        assertTrue(
            "ContentDescription must include full title 'वित्त व संचालन' and position '4 में से 5', was $contentDescList",
            contentDescList.any { it.contains("वित्त व संचालन") && it.contains("4 में से 5") }
        )
    }

    @Test
    fun narrow320dpAnd360dp_atFontScale1_3_fiveHindiAndEnglishTabs_allVisibleAnd48dpTouchTargets() {
        var screenWidth by mutableStateOf(320.dp)
        var currentItems by mutableStateOf(fiveHindiNavItems(manageBadge = 12))

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = 1.3f
                )
            ) {
                SchoolAppTheme(reduceMotion = true) {
                    Box(modifier = Modifier.width(screenWidth)) {
                        GlassBottomBar(
                            items = currentItems,
                            selectedId = currentItems.first().id,
                            onSelect = {},
                            applyNavigationBarInsets = false
                        )
                    }
                }
            }
        }

        listOf(
            320.dp to fiveHindiNavItems(manageBadge = 12),
            360.dp to fiveEnglishNavItems(manageBadge = 120)
        ).forEach { (targetWidth, targetItems) ->
            screenWidth = targetWidth
            currentItems = targetItems
            composeRule.waitForIdle()

            val boundsList = targetItems.map { item ->
                val node = composeRule.onNodeWithTag(item.testTag!!).assertIsDisplayed()
                node.assertTextContains(item.label)
                val b = node.getUnclippedBoundsInRoot()
                assertTrue(
                    "At width=$targetWidth fontScale=1.3, tab ${item.id} height (${b.height}) must be >= 48dp",
                    b.height >= 47.5.dp
                )
                assertTrue(
                    "At width=$targetWidth fontScale=1.3, tab ${item.id} right (${b.right}) must fit inside $targetWidth",
                    b.right <= targetWidth + 0.5.dp
                )
                b
            }
            for (i in 0 until boundsList.size - 1) {
                assertTrue(
                    "Adjacent tabs at $targetWidth must not overlap (${boundsList[i].right} <= ${boundsList[i + 1].left})",
                    boundsList[i].right <= boundsList[i + 1].left + 1.dp
                )
            }
        }
    }

    @Test
    fun feedbackLayerCoordination_loadingBlocksBottomBarClicks_imeHidesBar_andListAndFooterClearance() {
        val testScope = TestScope()
        val feedbackController = FeedbackController(
            scope = testScope,
            loadingShowDelayMs = 0L,
            loadingMinVisibleMs = 0L
        )
        var selectedId by mutableStateOf("dashboard")
        var imeOpen by mutableStateOf(false)
        val items = fiveHindiNavItems()

        composeRule.setContent {
            CompositionLocalProvider(LocalImeVisibleOverride provides imeOpen) {
                SchoolAppTheme(reduceMotion = true) {
                    AppFeedbackHost(
                        controller = feedbackController,
                        isHindi = true,
                        modifier = Modifier.width(360.dp).height(640.dp)
                    ) {
                        FloatingBottomBarOverlayBox(
                            items = items,
                            selectedId = selectedId,
                            onSelect = { selectedId = it.id },
                            applyNavigationBarInsets = false,
                            bottomBarTestTag = "coord_floating_bar"
                        ) {
                            val clearance = LocalFloatingBottomBarClearance.current
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("coord_scroll_list"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    top = 12.dp,
                                    end = 16.dp,
                                    bottom = 16.dp + clearance
                                )
                            ) {
                                itemsIndexed((1..15).toList()) { _, num ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("coord_row_$num"),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text("पंक्ति संख्या $num")
                                    }
                                }
                                item(key = "sticky_footer_item") {
                                    StickyGlassActionBar(
                                        summaryText = "कुल संग्रह",
                                        summaryValue = "₹12,500"
                                    ) {
                                        Text("सहेजें")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Top banner and floating bottom bar never overlap
        feedbackController.showSuccess("डेटा सफलतापूर्वक सहेजा गया")
        composeRule.waitForIdle()
        val bannerBounds = composeRule.onNodeWithTag("feedback_banner").assertIsDisplayed().getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("coord_floating_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Top banner bottom (${bannerBounds.bottom}) must stay above floating bottom bar top (${barBounds.top})",
            bannerBounds.bottom < barBounds.top
        )

        // 2. Last list item scrolls completely above the floating bottom bar
        composeRule.onNodeWithTag("coord_scroll_list").performScrollToNode(hasTestTag("coord_row_15"))
        composeRule.waitForIdle()
        val lastRowBounds = composeRule.onNodeWithTag("coord_row_15").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Last list row bottom (${lastRowBounds.bottom}) must not be hidden behind floating bottom bar top (${barBounds.top})",
            lastRowBounds.bottom <= barBounds.top + 0.5.dp
        )

        // 3. When loading card is open, bottom bar stays visible but clicks on tabs are blocked
        feedbackController.showLoading("रिपोर्ट तैयार हो रही है…")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feedback_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("coord_floating_bar").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_students").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "Bottom bar tab clicks MUST be blocked while loading overlay is active",
            "dashboard",
            selectedId
        )

        // Once loading finishes, clicking the tab navigates normally
        feedbackController.hideLoading()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_students").performClick()
        composeRule.waitForIdle()
        assertEquals("section_students", selectedId)

        // 4. When keyboard (IME) opens, floating bottom bar hides automatically; when IME closes, it returns
        imeOpen = true
        composeRule.waitForIdle()
        assertEquals(
            "Floating bottom bar must hide when soft keyboard (IME) is open",
            0,
            composeRule.onAllNodesWithTag("coord_floating_bar").fetchSemanticsNodes().size
        )

        imeOpen = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("coord_floating_bar").assertIsDisplayed()
    }
}
