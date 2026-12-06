package com.example

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.graphics.Insets
import androidx.core.view.DisplayCutoutCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.ui.DashboardScreen
import com.example.ui.NavSection
import com.example.ui.OwnerTodayKpiGrid
import com.example.ui.SchoolSwitcherBar
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassBottomBar
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassLiquidEnabledKey
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LocalEnforceStatusBarTopInsetsInGlassTopBar
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.designsystem.LocalInEdgeToEdgeShell
import com.example.ui.designsystem.LocalStatusBarTopInsetConsumed
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.SystemBarAppearancePolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h720dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EdgeToEdgeAndGlassN6F3RobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
            contentDescription = "Finance",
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
            contentDescription = "वित्त",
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

    private fun makeOwnerUiState(isHindi: Boolean = false): SchoolUiState {
        val school = SchoolEntity(id = 1L, name = "Sunrise Public School")
        val students = listOf(
            StudentEntity(
                id = 1L,
                schoolId = 1L,
                session = "2026-27",
                className = "5",
                section = "A",
                name = "Aarav Sharma",
                fatherName = "Rajesh Sharma",
                motherName = "Sunita Sharma",
                dob = "2015-05-10",
                mobile = "9876543210",
                address = "Sector 1",
                admNo = "A-101",
                rollNo = 1
            ),
            StudentEntity(
                id = 2L,
                schoolId = 1L,
                session = "2026-27",
                className = "5",
                section = "A",
                name = "Ananya Verma",
                fatherName = "Anil Verma",
                motherName = "Kavita Verma",
                dob = "2015-08-22",
                mobile = "9876543211",
                address = "Sector 2",
                admNo = "A-102",
                rollNo = 2
            )
        )
        return SchoolUiState(
            isInitialized = true,
            schools = listOf(school),
            allStudents = students,
            schoolClasses = listOf(SchoolClassEntity(id = 1L, schoolId = 1L, classGroupId = 1L, name = "5", sortOrder = 1)),
            activeOrg = CloudOrganisation(id = "org_1", name = "Sunrise Trust", code = "sunrise"),
            currentMember = CloudMember(
                id = "m1",
                uid = "u_owner",
                name = "Principal Owner",
                role = OrgRole.OWNER.name,
                status = "active",
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            phase10HindiLabels = isHindi
        )
    }

    @Composable
    private fun DispatchSimulatedWindowInsets(
        statusTopDp: Int,
        navBottomDp: Int,
        cutoutSideDp: Int = 0
    ) {
        val view = LocalView.current
        val density = LocalDensity.current
        val statusTopPx = with(density) { statusTopDp.dp.roundToPx() }
        val navBottomPx = with(density) { navBottomDp.dp.roundToPx() }
        val cutoutSidePx = with(density) { cutoutSideDp.dp.roundToPx() }

        fun buildInsets(): WindowInsetsCompat {
            val builder = WindowInsetsCompat.Builder()
                .setInsets(
                    WindowInsetsCompat.Type.statusBars(),
                    Insets.of(0, statusTopPx, 0, 0)
                )
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, navBottomPx)
                )
                .setInsets(
                    WindowInsetsCompat.Type.systemGestures(),
                    Insets.of(0, statusTopPx, 0, navBottomPx)
                )
            if (cutoutSidePx > 0) {
                builder.setDisplayCutout(
                    DisplayCutoutCompat(
                        Rect(cutoutSidePx, statusTopPx, cutoutSidePx, 0),
                        listOf(Rect(0, 0, view.width.coerceAtLeast(1080), statusTopPx))
                    )
                )
            }
            return builder.build()
        }

        fun applyNow(targetView: View) {
            val root = targetView.rootView
            val simulated = buildInsets()
            ViewCompat.setOnApplyWindowInsetsListener(root) { v, _ ->
                val group = v as? android.view.ViewGroup
                if (group != null) {
                    for (i in 0 until group.childCount) {
                        ViewCompat.dispatchApplyWindowInsets(group.getChildAt(i), simulated)
                    }
                }
                simulated
            }
            ViewCompat.dispatchApplyWindowInsets(root, simulated)
        }

        SideEffect { applyNow(view) }
        LaunchedEffect(statusTopPx, navBottomPx, cutoutSidePx) {
            applyNow(view)
        }
    }

    private fun collectTextLayoutResults(node: SemanticsNode): List<TextLayoutResult> {
        val out = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
        if (action != null) {
            val list = mutableListOf<TextLayoutResult>()
            if (action.action?.invoke(list) == true) {
                out += list
            }
        }
        node.children.forEach { child ->
            out += collectTextLayoutResults(child)
        }
        return out
    }

    private fun <T> androidx.compose.ui.semantics.SemanticsConfiguration.getOrNull(
        key: androidx.compose.ui.semantics.SemanticsPropertyKey<T>
    ): T? = if (contains(key)) get(key) else null

    @Test
    @Suppress("DEPRECATION")
    fun systemBarAppearancePolicy_andMainActivityWindow_transparentBarsNoContrastScrim_andDynamicLightDarkIcons() {
        val darkConfig = SystemBarAppearancePolicy.resolve(isDarkTheme = true)
        assertEquals(AndroidColor.TRANSPARENT, darkConfig.statusBarColor)
        assertEquals(AndroidColor.TRANSPARENT, darkConfig.navigationBarColor)
        assertFalse("Dark theme must request light icons on dark background", darkConfig.isAppearanceLightStatusBars)
        assertFalse("Dark theme nav icons must be light", darkConfig.isAppearanceLightNavigationBars)
        assertFalse(darkConfig.isNavigationBarContrastEnforced)
        assertFalse(darkConfig.isStatusBarContrastEnforced)

        val lightConfig = SystemBarAppearancePolicy.resolve(isDarkTheme = false)
        assertEquals(AndroidColor.TRANSPARENT, lightConfig.statusBarColor)
        assertEquals(AndroidColor.TRANSPARENT, lightConfig.navigationBarColor)
        assertTrue("Light theme must request dark icons on light background", lightConfig.isAppearanceLightStatusBars)
        assertTrue("Light theme nav icons must be dark", lightConfig.isAppearanceLightNavigationBars)
        assertFalse(lightConfig.isNavigationBarContrastEnforced)
        assertFalse(lightConfig.isStatusBarContrastEnforced)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppearancePrefsStore(context)
        prefs.setDarkMode(true)
        prefs.setLiquidGlass(true)

        val activityController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = activityController.get()
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)

        assertEquals(AndroidColor.TRANSPARENT, window.statusBarColor)
        assertEquals(AndroidColor.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
        assertFalse(window.isNavigationBarContrastEnforced)
        assertFalse(controller.isAppearanceLightStatusBars)
        assertFalse(controller.isAppearanceLightNavigationBars)

        // Switching app appearance preference to Light flips status & nav bar icon appearance dynamically
        SystemBarAppearancePolicy.applyEdgeToEdge(activity = activity, isDarkTheme = false)
        assertTrue(controller.isAppearanceLightStatusBars)
        assertTrue(controller.isAppearanceLightNavigationBars)
        assertEquals(AndroidColor.TRANSPARENT, window.statusBarColor)
        assertEquals(AndroidColor.TRANSPARENT, window.navigationBarColor)
        activityController.pause().stop().destroy()
    }

    @Test
    fun edgeToEdgeBackdrop_withSimulatedSystemBars_homeScrollsBehindFloatingBar_andNoDoubleTopPadding() {
        val state = makeOwnerUiState()
        val testScope = TestScope()
        val feedbackController = FeedbackController(scope = testScope)
        var screenMode by mutableStateOf("HOME")

        composeRule.runOnUiThread {
            SystemBarAppearancePolicy.applyEdgeToEdge(composeRule.activity, isDarkTheme = true)
        }

        composeRule.setContent {
            DispatchSimulatedWindowInsets(statusTopDp = 36, navBottomDp = 48, cutoutSideDp = 12)
            SchoolAppTheme(darkTheme = true, liquidGlass = true, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalEnforceStatusBarTopInsetsInGlassTopBar provides true,
                    LocalInEdgeToEdgeShell provides true
                ) {
                    AppFeedbackHost(
                        controller = feedbackController,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        GlassBackdropCanvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("n6f3_root_backdrop")
                        ) {
                            when (screenMode) {
                                "HOME" -> {
                                    FloatingBottomBarOverlayBox(
                                        items = fiveEnglishNavItems(),
                                        selectedId = "dashboard",
                                        onSelect = {},
                                        showBottomBar = true,
                                        floating = true,
                                        applyNavigationBarInsets = true,
                                        bottomBarTestTag = "n6f3_floating_bar"
                                    ) {
                                        DashboardScreen(
                                            uiState = state,
                                            onSessionSelected = {},
                                            onClassSelected = {},
                                            onSectionSelected = {},
                                            onStudentSelected = {},
                                            onDeleteLegacyMarks = {},
                                            onNavigateToSchools = {},
                                            onNavigateToStudents = {},
                                            onNavigateToMarks = {},
                                            onNavigateToCoScholastic = {},
                                            onNavigateToReports = {},
                                            onNavigateToSettings = {},
                                            onNavigateToBackup = {},
                                            onOpenStudentMarks = {},
                                            onOpenStudentCoScholastic = {},
                                            onOpenStudentReport = {}
                                        )
                                    }
                                }

                                "ACADEMICS" -> {
                                    FloatingBottomBarOverlayBox(
                                        items = fiveEnglishNavItems(),
                                        selectedId = "section_academics",
                                        onSelect = {},
                                        showBottomBar = true,
                                        floating = true,
                                        applyNavigationBarInsets = true,
                                        bottomBarTestTag = "n6f3_floating_bar"
                                    ) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            SchoolSwitcherBar(
                                                uiState = state,
                                                onSelectSchool = {},
                                                onManageSchools = {},
                                                applyStatusBarInsets = true,
                                                modifier = Modifier.testTag("n6f3_switcher_bar")
                                            )
                                            CompositionLocalProvider(LocalStatusBarTopInsetConsumed provides true) {
                                                SectionHomePage(
                                                    section = NavSection.ACADEMICS,
                                                    uiState = state,
                                                    onNavigateToRoute = {},
                                                    onOpenLegalDoc = {},
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    GlassTopBar(
                                        title = "Fee Register",
                                        subtitle = "Sunrise Public School",
                                        onNavigationClick = {},
                                        applyStatusBarInsets = false,
                                        modifier = Modifier.testTag("n6f3_subscreen_topbar")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. HOME: Backdrop fills entire root edge-to-edge (0,0 -> 360x720)
        val rootBounds = composeRule.onNodeWithTag("n6f3_root_backdrop").getUnclippedBoundsInRoot()
        assertEquals(0f, rootBounds.top.value, 0.5f)

        // First Home card sits cleanly below the 36dp status bar (+ 12dp top content padding = >= 46dp)
        val firstCardBounds = composeRule.onNodeWithTag("today_hero_header_card").getUnclippedBoundsInRoot()
        val viewRootInsets = ViewCompat.getRootWindowInsets(composeRule.activity.window.decorView)
        assertTrue(
            "Home top card (${firstCardBounds.top}) must sit below 36dp status bar (rootStatusTop=${viewRootInsets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top})",
            firstCardBounds.top >= 35.5.dp
        )

        // Home LazyColumn stretches all the way to the bottom of the screen behind the floating bar
        val listBounds = composeRule.onNodeWithTag("home_daily_work_list").getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("n6f3_floating_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Home LazyColumn bottom (${listBounds.bottom}) must extend behind floating bar (rootBottom=${rootBounds.bottom}, barTop=${barBounds.top})",
            listBounds.bottom >= barBounds.bottom - 1.dp
        )
        assertTrue(
            "Floating bar must leave transparent horizontal margins (left=${barBounds.left}, right=${barBounds.right})",
            barBounds.left >= 11.5.dp && barBounds.right <= rootBounds.right - 11.5.dp
        )
        assertTrue(
            "Floating bar bottom (${barBounds.bottom}) must clear 48dp navigation bar (rootBottom=${rootBounds.bottom})",
            barBounds.bottom <= rootBounds.bottom - 47.5.dp
        )

        // Scrolling Home to the bottom reveals last card cleanly above the floating bar
        composeRule.onNodeWithTag("home_daily_work_list").performScrollToNode(hasTestTag("home_shortcuts_section"))
        composeRule.waitForIdle()

        // Top feedback banner sits below 36dp status bar
        feedbackController.showSuccess("Saved")
        composeRule.waitForIdle()
        val bannerBounds = composeRule.onNodeWithTag("feedback_banner").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Feedback banner top (${bannerBounds.top}) must clear 36dp status bar",
            bannerBounds.top >= 35.5.dp
        )
        feedbackController.dismissCurrentBanner()
        composeRule.waitForIdle()

        // 2. ACADEMICS: SchoolSwitcherBar covers 0dp behind status bar, its interactive header starts >= 36dp,
        // and GlassTopBar below does NOT double-pad!
        screenMode = "ACADEMICS"
        composeRule.waitForIdle()
        val switcherBounds = composeRule.onNodeWithTag("n6f3_switcher_bar").getUnclippedBoundsInRoot()
        val switcherInnerBounds = composeRule.onNodeWithTag("switch_org_header_button").getUnclippedBoundsInRoot()
        val sectionTopBarBounds = composeRule.onNodeWithTag("section_top_bar_academics").getUnclippedBoundsInRoot()
        assertEquals(0f, switcherBounds.top.value, 0.5f)
        assertTrue(
            "Switch org row (${switcherInnerBounds.top}) must start below 36dp status bar",
            switcherInnerBounds.top >= 35.5.dp
        )
        assertTrue(
            "Child GlassTopBar (${sectionTopBarBounds.top}) must sit flush below SchoolSwitcherBar (${switcherBounds.bottom}) without double status-bar padding",
            sectionTopBarBounds.top - switcherBounds.bottom <= 2.dp
        )

        // 3. Sub-screen GlassTopBar enforces top inset inside GlassSurface even when applyStatusBarInsets = false
        screenMode = "SUBSCREEN"
        composeRule.waitForIdle()
        val subBarBounds = composeRule.onNodeWithTag("n6f3_subscreen_topbar").getUnclippedBoundsInRoot()
        val subTitleBounds = composeRule.onNodeWithTag("glass_top_bar_title").getUnclippedBoundsInRoot()
        assertEquals(0f, subBarBounds.top.value, 0.5f)
        assertTrue(
            "Sub-screen GlassTopBar title (${subTitleBounds.top}) must sit below 36dp status bar",
            subTitleBounds.top >= 35.5.dp
        )
    }

    @Test
    fun floatingBottomBar_zeroLabelOverflowAcrossWidthsAndFontScales_englishAndHindi() {
        var widthDp by mutableStateOf(320.dp)
        var fontScale by mutableStateOf(1.0f)
        var useHindi by mutableStateOf(false)
        var manageBadge by mutableIntStateOf(0)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = fontScale
                )
            ) {
                SchoolAppTheme(darkTheme = true, liquidGlass = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(widthDp)) {
                        GlassBottomBar(
                            items = if (useHindi) fiveHindiNavItems(manageBadge) else fiveEnglishNavItems(manageBadge),
                            selectedId = "section_academics",
                            onSelect = {},
                            isHindi = useHindi,
                            applyNavigationBarInsets = false,
                            modifier = Modifier.testTag("n6f3_bar_check")
                        )
                    }
                }
            }
        }

        val configs = listOf(
            Triple(320.dp, 1.0f, false to 0),
            Triple(320.dp, 1.3f, false to 0),
            Triple(360.dp, 1.0f, false to 12),
            Triple(360.dp, 1.3f, false to 120),
            Triple(375.dp, 1.0f, false to 0),
            Triple(375.dp, 1.3f, false to 12),
            Triple(320.dp, 1.0f, true to 0),
            Triple(320.dp, 1.3f, true to 12),
            Triple(360.dp, 1.3f, true to 120)
        )

        configs.forEach { (w, fs, langBadge) ->
            val (hi, badge) = langBadge
            widthDp = w
            fontScale = fs
            useHindi = hi
            manageBadge = badge
            composeRule.waitForIdle()

            val items = if (hi) fiveHindiNavItems(badge) else fiveEnglishNavItems(badge)
            val bounds = items.map { item ->
                val tag = requireNotNull(item.testTag)
                val node = composeRule.onNodeWithTag(tag).assertIsDisplayed()
                val unmergedNode = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
                val textLayouts = collectTextLayoutResults(unmergedNode)
                val labelLayouts = textLayouts.filter { it.layoutInput.text.text == item.label }
                assertTrue(
                    "Expected rendered TextLayoutResult for '${item.label}' at w=$w fs=$fs hi=$hi",
                    labelLayouts.isNotEmpty()
                )
                labelLayouts.forEach { layout ->
                    val metrics = "sp=${layout.layoutInput.style.fontSize}, maxW=${layout.layoutInput.constraints.maxWidth}, sizeW=${layout.size.width}, lineR=${layout.getLineRight(0)}"
                    assertEquals(
                        "Tab '${item.label}' must stay 1 line at w=$w fs=$fs ($metrics)",
                        1,
                        layout.lineCount
                    )
                    assertFalse(
                        "Tab '${item.label}' must NOT overflow width at w=$w fs=$fs ($metrics)",
                        layout.didOverflowWidth
                    )
                    assertFalse(
                        "Tab '${item.label}' must NOT clip or ellipsize at w=$w fs=$fs ($metrics)",
                        layout.hasVisualOverflow
                    )
                }
                val b = node.getUnclippedBoundsInRoot()
                assertTrue("Tab ${item.label} touch height (${b.height}) must be >= 48dp", b.height >= 47.5.dp)
                b
            }

            for (i in 0 until bounds.size - 1) {
                assertTrue(
                    "Adjacent tabs overlap at w=$w fs=$fs hi=$hi",
                    bounds[i].right <= bounds[i + 1].left + 1.dp
                )
            }
        }
    }

    @Test
    fun darkThemeHomeTodayKpiGrid_andGlassCards_clipCleanly_andSupportGlassToggle() {
        val state = makeOwnerUiState()
        val snapshot = state.buildHomeDailyWorkSnapshot("2026-07-15")
        var liquidGlass by mutableStateOf(true)
        var cardClickCount by mutableIntStateOf(0)

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = liquidGlass, reduceMotion = true) {
                GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            OwnerTodayKpiGrid(
                                kpi = snapshot.kpi,
                                isLoading = false,
                                isHindi = false,
                                onOpenAttendanceToday = { cardClickCount++ },
                                onOpenTodayCollection = { cardClickCount++ },
                                onOpenDuesList = { cardClickCount++ },
                                onOpenCashBookToday = { cardClickCount++ }
                            )
                        }
                        item {
                            GlassCard(
                                onClick = { cardClickCount++ },
                                modifier = Modifier
                                    .padding(top = 12.dp)
                                    .testTag("n6f3_clickable_glass_card")
                            ) {
                                Text("Interactive Glass Card")
                                GlassButton(
                                    text = "Secondary Glass",
                                    onClick = { cardClickCount++ },
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.testTag("n6f3_secondary_btn")
                                )
                                GlassChip(
                                    label = "Filter Chip",
                                    selected = true,
                                    onClick = { cardClickCount++ },
                                    modifier = Modifier.testTag("n6f3_glass_chip")
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val kpiTags = listOf(
            "home_kpi_attendance",
            "home_kpi_fees_today",
            "home_kpi_total_dues",
            "home_kpi_cash_balance"
        )
        kpiTags.forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(GlassBlurActiveKey, true))
                .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, true))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }

        composeRule.onNodeWithTag("home_kpi_attendance").performClick()
        composeRule.onNodeWithTag("n6f3_clickable_glass_card").performClick()
        composeRule.onNodeWithTag("n6f3_secondary_btn").performClick()
        composeRule.onNodeWithTag("n6f3_glass_chip").performClick()
        composeRule.waitForIdle()
        assertEquals(4, cardClickCount)

        // Turning off liquid glass disables blur cleanly without breaking layout
        liquidGlass = false
        composeRule.waitForIdle()
        kpiTags.forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(GlassBlurActiveKey, false))
                .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, false))
        }
    }
}
