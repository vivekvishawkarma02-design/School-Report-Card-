package com.example

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.SchoolEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudMembershipEntry
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudUserAccount
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.ui.NavSection
import com.example.ui.OrgPickerAndOnboardingScreen
import com.example.ui.OrgSessionUiState
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionLayoutKey
import com.example.ui.designsystem.AdaptiveActionLayoutMode
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLabelMode
import com.example.ui.designsystem.AdaptiveLabelModeKey
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassBottomBar
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassLiquidEnabledKey
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AnimatedSummaryNumber
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.calmScreenEnterTransition
import com.example.ui.theme.calmScreenExitTransition
import com.example.ui.theme.calmScreenPopEnterTransition
import com.example.ui.theme.calmScreenPopExitTransition
import com.example.ui.theme.rememberCountUpOnce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp-xhdpi")
class VisualPolishN6ARobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "w440dp-h720dp-xhdpi")
    fun adaptiveLabel_switchesBetweenFullShortAndIconOnly_andLongPressRevealsFullText() {
        var containerWidth by mutableStateOf(420.dp)
        var clickedCount = 0
        val fullLabel = "Student Attendance & Monthly Fee Collection Register"

        composeRule.setContent {
            SchoolAppTheme(liquidGlass = true) {
                Box(modifier = Modifier.width(containerWidth)) {
                    AdaptiveLabel(
                        fullText = fullLabel,
                        shortText = "Fees",
                        icon = AppIcons.Attendance,
                        onClick = { clickedCount++ },
                        modifier = Modifier.testTag("test_adaptive_label")
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val modeMatcher = SemanticsMatcher.keyIsDefined(AdaptiveLabelModeKey)

        // 1. Wide enough -> FullText
        val fullNode = composeRule.onNode(modeMatcher).assertIsDisplayed()
        assertEquals(
            "Expected FullText at 420dp",
            AdaptiveLabelMode.FullText.name,
            fullNode.fetchSemanticsNode().config[AdaptiveLabelModeKey]
        )
        val fullBounds = fullNode.getUnclippedBoundsInRoot()
        assertTrue("Touch target >= 48dp (was ${fullBounds.height})", fullBounds.height >= 47.5.dp)

        // 2. Medium width -> ShortText with full contentDescription
        containerWidth = 110.dp
        composeRule.waitForIdle()
        val shortNode = composeRule.onNode(modeMatcher).assertIsDisplayed()
        assertEquals(
            "Expected ShortText at 110dp",
            AdaptiveLabelMode.ShortText.name,
            shortNode.fetchSemanticsNode().config[AdaptiveLabelModeKey]
        )
        shortNode.assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf(fullLabel)
            )
        )

        // 3. Very tight width -> IconOnly with >= 48dp target, contentDescription, and long-press dialog
        containerWidth = 52.dp
        composeRule.waitForIdle()
        val iconOnlyNode = composeRule.onNode(modeMatcher).assertIsDisplayed()
        assertEquals(
            "Expected IconOnly at 52dp",
            AdaptiveLabelMode.IconOnly.name,
            iconOnlyNode.fetchSemanticsNode().config[AdaptiveLabelModeKey]
        )
        val iconBounds = iconOnlyNode.getUnclippedBoundsInRoot()
        assertTrue(
            "IconOnly touch target >= 48dp (w=${iconBounds.width}, h=${iconBounds.height})",
            iconBounds.width >= 47.5.dp && iconBounds.height >= 47.5.dp
        )

        iconOnlyNode.performClick()
        composeRule.waitForIdle()
        assertEquals(1, clickedCount)

        iconOnlyNode.performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_label_full_text").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w440dp-h720dp-xhdpi")
    fun adaptiveActionRow_switchesBetweenInlineWrappedAndOverflow() {
        var rowWidth by mutableStateOf(420.dp)
        var collapseOverflow by mutableStateOf(false)
        var exportClicked = 0

        val actions = listOf(
            AdaptiveActionItem(id = "add", label = "Add Student", icon = AppIcons.Student, onClick = {}),
            AdaptiveActionItem(id = "fees", label = "Collect Fees", icon = AppIcons.Fees, onClick = {}),
            AdaptiveActionItem(id = "export", label = "Export PDF", icon = AppIcons.Analysis, onClick = { exportClicked++ })
        )

        composeRule.setContent {
            SchoolAppTheme(liquidGlass = true) {
                Box(modifier = Modifier.width(rowWidth)) {
                    AdaptiveActionRow(
                        actions = actions,
                        collapseToOverflowWhenTight = collapseOverflow,
                        maxInlineWhenTight = 1,
                        testTagPrefix = "n6a_act"
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Wide (420dp, fontScale 1.0) -> Inline
        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveActionLayoutKey, AdaptiveActionLayoutMode.Inline.name)
        ).assertIsDisplayed()

        // 2. Narrow (320dp) -> Wrapped without clipping past 320dp
        rowWidth = 320.dp
        composeRule.waitForIdle()
        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveActionLayoutKey, AdaptiveActionLayoutMode.Wrapped.name)
        ).assertIsDisplayed()
        listOf("n6a_act_add", "n6a_act_fees", "n6a_act_export").forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$tag right (${bounds.right}) <= 320.5dp", bounds.right <= 320.5.dp)
            assertTrue("$tag height (${bounds.height}) >= 48dp", bounds.height >= 47.5.dp)
        }

        // 3. Narrow + collapseToOverflowWhenTight -> Overflow menu with >= 48dp trigger
        collapseOverflow = true
        composeRule.waitForIdle()
        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveActionLayoutKey, AdaptiveActionLayoutMode.Overflow.name)
        ).assertIsDisplayed()
        val overflowBtn = composeRule.onNodeWithTag("n6a_act_overflow_button").assertIsDisplayed()
        val overflowBounds = overflowBtn.getUnclippedBoundsInRoot()
        assertTrue(
            "Overflow button >= 48dp (w=${overflowBounds.width}, h=${overflowBounds.height})",
            overflowBounds.width >= 47.5.dp && overflowBounds.height >= 47.5.dp
        )

        overflowBtn.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("n6a_act_overflow_export").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, exportClicked)
    }

    @Test
    fun adaptiveTitleAndGlassTopBar_320dp_font1_5_noSqueezeOrOverlap_andLongPressRevealsFullTitle() {
        val longTitle = "Comprehensive Half-Yearly Academic Assessment & Attendance Summary Report"

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.5f)) {
                SchoolAppTheme(liquidGlass = true) {
                    Column(modifier = Modifier.width(320.dp)) {
                        GlassTopBar(
                            title = longTitle,
                            subtitle = "Session 2026-27",
                            onNavigationClick = {},
                            applyStatusBarInsets = false,
                            adaptiveActions = listOf(
                                AdaptiveActionItem(
                                    id = "sync",
                                    label = "Sync Now",
                                    icon = AppIcons.Backup,
                                    onClick = {},
                                    testTag = "top_bar_sync_btn"
                                ),
                                AdaptiveActionItem(
                                    id = "export",
                                    label = "Export",
                                    icon = AppIcons.Analysis,
                                    onClick = {},
                                    testTag = "top_bar_export_btn"
                                )
                            ),
                            modifier = Modifier.testTag("n6a_top_bar")
                        )

                        AdaptiveTitleText(
                            text = longTitle,
                            alwaysRevealOnLongPress = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("n6a_long_title")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertTrue(AdaptiveLayoutRules.isTightLayout(320.dp, 1.5f))
        assertFalse(AdaptiveLayoutRules.isTightLayout(400.dp, 1.0f))

        val titleBounds = composeRule.onNodeWithTag("glass_top_bar_title").assertIsDisplayed().getUnclippedBoundsInRoot()
        val syncBounds = composeRule.onNodeWithTag("top_bar_sync_btn").assertIsDisplayed().getUnclippedBoundsInRoot()
        val overflowBounds = composeRule.onNodeWithTag("top_bar_action_overflow_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue(
            "TopBar title must stay wide (>= 140dp) and never squeeze to 1 letter/line (w=${titleBounds.width})",
            titleBounds.width >= 140.dp && titleBounds.width > titleBounds.height
        )
        assertTrue(
            "Adaptive actions must move below title on narrow/1.5x font (title.bottom=${titleBounds.bottom}, sync.top=${syncBounds.top})",
            syncBounds.top >= titleBounds.bottom - 1.dp
        )
        assertTrue("Sync button fits <= 320dp", syncBounds.right <= 320.5.dp && syncBounds.height >= 47.5.dp)
        assertTrue("Overflow button fits <= 320dp and >= 48dp", overflowBounds.right <= 320.5.dp && overflowBounds.height >= 47.5.dp)
        composeRule.onNodeWithTag("top_bar_action_overflow_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_bar_export_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("top_bar_export_btn").performClick()
        composeRule.waitForIdle()

        // Long-press on long title opens full text dialog
        composeRule.onNodeWithTag("n6a_long_title").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_full_text_content").assertIsDisplayed()
    }

    @Test
    fun motionSystem_respectsCalmDurationsFirst8StaggerAndReduceMotion() {
        val normal = MotionConfig(reduceMotion = false)
        assertTrue(normal.screenTransitionDurationMs() in 200..300)
        assertTrue(normal.tabIndicatorDurationMs() in 200..300)
        assertTrue(MotionConfig.LIST_ENTER_STAGGER_MS <= 30)
        assertEquals(8, MotionConfig.LIST_ENTER_MAX_ITEMS)
        assertTrue(normal.shouldAnimateListItem(0))
        assertTrue(normal.shouldAnimateListItem(7))
        assertFalse(normal.shouldAnimateListItem(8))
        assertEquals(7 * MotionConfig.LIST_ENTER_STAGGER_MS, normal.listItemStaggerDelayMs(7))
        assertEquals(0, normal.listItemStaggerDelayMs(8))
        assertNotEquals(EnterTransition.None, calmScreenEnterTransition(normal))
        assertNotEquals(ExitTransition.None, calmScreenExitTransition(normal))
        assertNotEquals(EnterTransition.None, calmScreenPopEnterTransition(normal))
        assertNotEquals(ExitTransition.None, calmScreenPopExitTransition(normal))

        val reduced = MotionConfig(reduceMotion = true)
        assertEquals(0, reduced.screenTransitionDurationMs())
        assertEquals(0, reduced.tabIndicatorDurationMs())
        assertEquals(0, reduced.pressFeedbackDurationMs())
        assertEquals(0, reduced.listItemEnterDurationMs())
        assertEquals(0, reduced.summaryCountUpDurationMs())
        assertFalse(reduced.shouldAnimateShimmer)
        assertFalse(reduced.shouldAnimateListItem(0))
        assertEquals(0, reduced.listItemStaggerDelayMs(0))
        assertEquals(EnterTransition.None, calmScreenEnterTransition(reduced))
        assertEquals(ExitTransition.None, calmScreenExitTransition(reduced))
        assertEquals(EnterTransition.None, calmScreenPopEnterTransition(reduced))
        assertEquals(ExitTransition.None, calmScreenPopExitTransition(reduced))

        // AnimatedSummaryNumber settles cleanly and returns exact target immediately under reduce-motion
        var immediateValue = -1
        composeRule.setContent {
            CompositionLocalProvider(LocalMotionConfig provides reduced) {
                SchoolAppTheme(liquidGlass = false) {
                    immediateValue = rememberCountUpOnce(targetValue = 425, key = "reduced_test")
                    AnimatedSummaryNumber(
                        targetValue = 425,
                        formatter = { "₹$it" },
                        modifier = Modifier.testTag("summary_count_text")
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(425, immediateValue)
        composeRule.onNodeWithText("₹425").assertIsDisplayed()
    }

    @Test
    fun glassBottomBar_fiveTabsAt320dpFont1_5_noOverlapAndSlidingIndicatorMoves() {
        var selectedId by mutableStateOf("home")
        val items = listOf(
            GlassBottomBarItem("home", "Home", AppIcons.Today, testTag = "n6a_tab_home"),
            GlassBottomBarItem("students", "Students", AppIcons.Students, testTag = "n6a_tab_students"),
            GlassBottomBarItem("academics", "Academics", AppIcons.Academics, testTag = "n6a_tab_academics"),
            GlassBottomBarItem("finance", "Finance", AppIcons.Fees, testTag = "n6a_tab_finance"),
            GlassBottomBarItem("manage", "Manage", AppIcons.Settings, testTag = "n6a_tab_manage")
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.5f)) {
                SchoolAppTheme(darkTheme = true, liquidGlass = false) {
                    Box(modifier = Modifier.width(320.dp)) {
                        GlassBottomBar(
                            items = items,
                            selectedId = selectedId,
                            onSelect = { selectedId = it.id },
                            applyNavigationBarInsets = false,
                            modifier = Modifier.testTag("n6a_bottom_bar")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Liquid glass Off uses solid surface with same layout
        composeRule.onNodeWithTag("n6a_bottom_bar")
            .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, false))
            .assert(SemanticsMatcher.expectValue(GlassBlurActiveKey, false))

        val initialIndicator = composeRule.onNodeWithTag("glass_bottom_bar_indicator")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val boundsList = items.map { item ->
            val b = composeRule.onNodeWithTag(item.testTag!!).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("${item.id} height >= 48dp (was ${b.height})", b.height >= 47.5.dp)
            assertTrue("${item.id} right <= 320.5dp (was ${b.right})", b.right <= 320.5.dp)
            b
        }
        for (i in 0 until boundsList.size - 1) {
            assertTrue(
                "Adjacent bottom tabs must not overlap (${boundsList[i].right} <= ${boundsList[i + 1].left})",
                boundsList[i].right <= boundsList[i + 1].left + 1.dp
            )
        }

        // Selecting rightmost tab slides indicator to the right
        composeRule.onNodeWithTag("n6a_tab_manage").performClick()
        composeRule.waitForIdle()
        assertEquals("manage", selectedId)
        val movedIndicator = composeRule.onNodeWithTag("glass_bottom_bar_indicator")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Bottom bar indicator should slide right (from ${initialIndicator.left} to ${movedIndicator.left})",
            movedIndicator.left > initialIndicator.left + 100.dp
        )
    }

    @Test
    fun shellScreens_sectionHomeAndOrgPicker_renderCleanlyAt320dpFont1_5_liquidGlassOnAndOff() {
        var liquidGlass by mutableStateOf(true)
        var showOrgPicker by mutableStateOf(false)

        val sampleOrgState = OrgSessionUiState(
            isLoadingAccount = false,
            isSyncingMemberships = false,
            isOnline = true,
            userAccount = CloudUserAccount(
                id = "u1",
                uid = "u1",
                name = "Ananya Verma",
                email = "ananya.verma@example.org",
                memberships = listOf(
                    CloudMembershipEntry(
                        orgId = "org1",
                        orgName = "North Valley Education Trust",
                        orgCode = "NVET26",
                        role = OrgRole.OWNER.name,
                        status = MemberStatus.ACTIVE.wireValue
                    )
                )
            )
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.5f)) {
                SchoolAppTheme(darkTheme = false, liquidGlass = liquidGlass) {
                    Box(modifier = Modifier.fillMaxSize().width(320.dp)) {
                        if (!showOrgPicker) {
                            SectionHomePage(
                                section = NavSection.STUDENTS,
                                uiState = SchoolUiState(
                                    isInitialized = true,
                                    schools = listOf(SchoolEntity(id = 1L, name = "North Valley Campus")),
                                    activeOrg = CloudOrganisation(id = "org1", name = "North Valley Education Trust", code = "NVET26"),
                                    currentMember = CloudMember(
                                        id = "m1",
                                        uid = "u1",
                                        name = "Ananya Verma",
                                        role = OrgRole.OWNER.name,
                                        status = MemberStatus.ACTIVE.wireValue,
                                        allSchools = true,
                                        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
                                    )
                                ),
                                onNavigateToRoute = {}
                            )
                        } else {
                            OrgPickerAndOnboardingScreen(
                                state = sampleOrgState,
                                userDisplayName = "Ananya Verma",
                                userEmail = "ananya.verma@example.org",
                                onSelectOrg = {},
                                onCreateOrgClick = {},
                                onJoinOrgClick = {},
                                onRefresh = {},
                                onCancelPendingRequest = {},
                                onOpenLegalDoc = {},
                                onDeleteAccountClick = {},
                                onSignOutClick = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // SectionHomePage with Liquid glass On
        val studentsBar = composeRule.onNodeWithTag("section_top_bar_${NavSection.STUDENTS.id}")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, true))
            .getUnclippedBoundsInRoot()
        assertTrue("Section top bar fits <= 320dp", studentsBar.right <= 320.5.dp)

        // Toggle Liquid glass Off -> solid surface, same layout intact
        liquidGlass = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("section_top_bar_${NavSection.STUDENTS.id}")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, false))

        // Switch to OrgPickerAndOnboardingScreen -> pull-to-refresh + >= 48dp header buttons inside 320dp
        showOrgPicker = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("org_picker_pull_to_refresh").assertIsDisplayed()
        val refreshBounds = composeRule.onNodeWithTag("org_picker_refresh_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val signOutBounds = composeRule.onNodeWithTag("org_picker_signout_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Refresh button >= 48dp & inside 320dp", refreshBounds.height >= 47.5.dp && refreshBounds.right <= 320.5.dp)
        assertTrue("Sign-out button >= 48dp & inside 320dp", signOutBounds.height >= 47.5.dp && signOutBounds.right <= 320.5.dp)
    }

    @Test
    fun appIconsCatalog_providesConsistentDistinctIconsForShellModules() {
        val coreIcons = listOf(
            AppIcons.Today,
            AppIcons.Students,
            AppIcons.Academics,
            AppIcons.Fees,
            AppIcons.Transport,
            AppIcons.Attendance,
            AppIcons.Analysis,
            AppIcons.Student,
            AppIcons.Settings
        )
        assertEquals("Core shell icons must be distinct", coreIcons.size, coreIcons.toSet().size)
    }
}
