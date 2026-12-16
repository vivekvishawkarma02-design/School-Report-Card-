package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.domain.AdEligibilityResult
import com.example.domain.AdSuppressionReason
import com.example.domain.AdUnitIdsConfig
import com.example.domain.ExamType
import com.example.domain.HomeTodayKpiMetrics
import com.example.domain.PendingMarksItem
import com.example.ui.ADAPTIVE_BANNER_BAR_GAP
import com.example.ui.AdaptiveAdBannerSlot
import com.example.ui.OwnerTodayKpiGrid
import com.example.ui.PendingMarksItemCard
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBottomBar
import com.example.ui.designsystem.GlassBottomBarDefaults
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassBottomBarOpacityKey
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.StatusChipToneKey
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.StatusMessageToneKey
import com.example.ui.designsystem.computeScrollBottomPadding
import com.example.ui.designsystem.statusMessagePalette
import com.example.ui.theme.GlassTintDark
import com.example.ui.theme.GlassTintElevatedDark
import com.example.ui.theme.GlassTintElevatedLight
import com.example.ui.theme.GlassTintLight
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.darkAppSemanticColors
import com.example.ui.theme.lightAppSemanticColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.max
import kotlin.math.min

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.performScrollTo
import org.robolectric.annotation.GraphicsMode

/**
 * TASK UI-4 verification tests:
 *  - Part 5.1: Grain guard architecture & flat pixel-fill checks (Home KPI cards, Result Analysis, buttons)
 *  - Part 5.2: Clean translucent floating bottom bar (0.84f glass / 1.0f fallback), 4.dp ad-to-bar gap,
 *              shared horizontal edges at 320.dp and 360.dp, and exact bottom scroll padding
 *  - Part 5.3: WCAG AA contrast for StatusMessageBox & StatusChip (all 5 tones in light + dark),
 *              320.dp & fontScale=1.3f Robolectric tests for Term Attendance, Result Analysis,
 *              Fee Management, and Marks Pending List chips, plus architecture guard against
 *              unpaired light-only container tokens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Ui4MainAppGrainAdAndContrastTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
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
            ?: error("Could not locate app/src/main/java/com/example/ui directory from ${File(".").absolutePath}")
    }

    // =========================================================================
    // 5.1 GRAIN GUARD TESTS (ARCHITECTURE + FLAT CARD FILL PIXEL CHECK)
    // =========================================================================

    @Test
    fun part5_1_architectureGrainGuard_noForbiddenGradientsBlursDithersOrFractionalCardTokens() {
        // 1. All card surface tokens must be 100% opaque (alpha == 1.0f) so 8-bit alpha compositing never speckles
        assertEquals("GlassTintLight must be fully opaque", 1.0f, GlassTintLight.alpha, 0.001f)
        assertEquals("GlassTintElevatedLight must be fully opaque", 1.0f, GlassTintElevatedLight.alpha, 0.001f)
        assertEquals("GlassTintDark must be fully opaque", 1.0f, GlassTintDark.alpha, 0.001f)
        assertEquals("GlassTintElevatedDark must be fully opaque", 1.0f, GlassTintElevatedDark.alpha, 0.001f)

        // 2. Scan every Kotlin source file under app/src/main/java/com/example/ui/
        val uiDir = resolveUiSourceDir()
        val ktFiles = uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected UI Kotlin files to scan", ktFiles.size >= 30)

        val allowListedVerticalScrimFiles = setOf("StatusBarProtection.kt")
        val violations = mutableListOf<String>()

        ktFiles.forEach { file ->
            val lines = file.readLines()
            lines.forEachIndexed { idx, rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.startsWith("//") ||
                    trimmed.startsWith("*") ||
                    trimmed.startsWith("/*") ||
                    trimmed.endsWith("*/")
                ) {
                    return@forEachIndexed
                }
                val lineNo = idx + 1

                if (trimmed.contains("Brush.radialGradient") ||
                    trimmed.contains("Brush.sweepGradient") ||
                    trimmed.contains("Brush.linearGradient")
                ) {
                    violations += "${file.name}:$lineNo uses forbidden gradient: $trimmed"
                }

                if (trimmed.contains("Brush.verticalGradient") && file.name !in allowListedVerticalScrimFiles) {
                    violations += "${file.name}:$lineNo uses Brush.verticalGradient outside allow-listed scrims: $trimmed"
                }

                if (trimmed.contains("RenderEffect") ||
                    trimmed.contains("createBlurEffect") ||
                    trimmed.contains("BlurMaskFilter") ||
                    trimmed.contains("Modifier.blur(") ||
                    trimmed.contains(".blur(") ||
                    trimmed.contains("isDither = true") ||
                    trimmed.contains("isDither=true")
                ) {
                    violations += "${file.name}:$lineNo uses forbidden blur/dither effect: $trimmed"
                }

                if (Regex("""\bripple\s*\(""").containsMatchIn(trimmed)) {
                    violations += "${file.name}:$lineNo uses speckled M3 ripple(): $trimmed"
                }
            }
        }

        assertTrue(
            "Found grain/speckle sources in UI code:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun part5_1_homeKpiCardsInDarkMode_renderWithUniformFlatFillAndZeroGrainVariance() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).padding(16.dp)) {
                    OwnerTodayKpiGrid(
                        kpi = HomeTodayKpiMetrics(
                            canViewAttendance = true,
                            attendancePercent = 92,
                            sectionsMarkedToday = 8,
                            totalSectionsToday = 10,
                            unmarkedClassesCount = 2,
                            canViewFees = true,
                            feesCollectedTodayRs = 14500,
                            feesCollectedReceiptCount = 6,
                            totalDuesRs = 48000,
                            studentsWithDuesCount = 14,
                            canViewCashBook = true,
                            cashBookBalanceRs = 112500,
                            todayExpensesRs = 1200
                        ),
                        isLoading = false,
                        isHindi = false,
                        onOpenAttendanceToday = {},
                        onOpenTodayCollection = {},
                        onOpenDuesList = {},
                        onOpenCashBookToday = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_kpi_fees_today").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_attendance").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_total_dues").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_cash_balance").assertIsDisplayed()

        // Render the KPI grid host view into an ARGB_8888 Bitmap and verify that a horizontal strip
        // across the top-right background of the "Fees collected today" card has zero pixel variance.
        val rootView = composeRule.activity.window.decorView.rootView
        val bmp = Bitmap.createBitmap(
            rootView.width.coerceAtLeast(360),
            rootView.height.coerceAtLeast(300),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        rootView.draw(canvas)

        val feesBounds = composeRule.onNodeWithTag("home_kpi_fees_today").getUnclippedBoundsInRoot()
        val density = composeRule.density.density
        val sampleY = ((feesBounds.top.value + 10f) * density).toInt().coerceIn(0, bmp.height - 1)
        val startX = ((feesBounds.right.value - 36f) * density).toInt().coerceIn(0, bmp.width - 12)
        val sampledPixels = (0 until 10).map { dx -> bmp.getPixel(startX + dx, sampleY) }.toSet()
        assertEquals(
            "Top-right background strip of 'Fees collected today' card must be a uniform flat colour (1 unique pixel value)",
            1,
            sampledPixels.size
        )
    }

    // =========================================================================
    // 5.2 BOTTOM-BAR & AD-CARD LAYOUT TESTS (ROBOLECTRIC)
    // =========================================================================

    @Test
    fun part5_2_floatingBottomBar_translucentInGlassMode_opaqueInFallbackMode_andFlatIndicator() {
        var useFallback by mutableStateOf(false)
        val items = listOf(
            GlassBottomBarItem(id = "home", label = "Home", icon = Icons.Default.Home),
            GlassBottomBarItem(id = "settings", label = "Settings", icon = Icons.Default.Settings)
        )

        composeRule.setContent {
            SchoolAppTheme(
                darkTheme = true,
                liquidGlass = !useFallback,
                reduceMotion = true
            ) {
                GlassBottomBar(
                    items = items,
                    selectedId = "home",
                    onSelect = {},
                    floating = true,
                    applyNavigationBarInsets = false,
                    modifier = Modifier.width(360.dp).testTag("ui4_bottom_bar")
                )
            }
        }
        composeRule.waitForIdle()

        // Capable mode (!useSolidFallback): translucent alpha in 0.80..0.88 (0.84f)
        val glassNode = composeRule.onNodeWithTag("ui4_bottom_bar").assertIsDisplayed()
        val glassSemantics = glassNode.fetchSemanticsNode().config
        val glassAlpha = glassSemantics.getOrNull(GlassBottomBarOpacityKey) ?: 0f
        assertTrue("Capable phone pill alpha must be in 0.80f..0.88f, got $glassAlpha", glassAlpha in 0.80f..0.88f)
        composeRule.onNodeWithTag("glass_bottom_bar_indicator", useUnmergedTree = true).assertIsDisplayed()

        // Fallback mode (liquidGlass = false): opaque alpha == 1.0f
        useFallback = true
        composeRule.waitForIdle()
        val fallbackSemantics = composeRule.onNodeWithTag("ui4_bottom_bar").fetchSemanticsNode().config
        assertEquals(1.0f, fallbackSemantics.getOrNull(GlassBottomBarOpacityKey) ?: 0f, 0.001f)
    }

    @Test
    fun part5_2_adCardSits8dpAboveFloatingBarAndSharesLeftRightEdgesAt320dpAnd360dp() {
        assertEquals(8.dp, ADAPTIVE_BANNER_BAR_GAP)
        var screenWidth by mutableStateOf(360.dp)

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                FloatingBottomBarOverlayBox(
                    items = listOf(
                        GlassBottomBarItem(id = "home", label = "Home", icon = Icons.Default.Home)
                    ),
                    selectedId = "home",
                    onSelect = {},
                    bottomBarTestTag = "ui4_pill",
                    modifier = Modifier.width(screenWidth).height(640.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth())
                        AdaptiveAdBannerSlot(
                            eligibility = AdEligibilityResult(true, AdSuppressionReason.ALLOWED),
                            canRequestAds = true,
                            bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                            testTagPrefix = "ui4_ad",
                            useTestPlaceholderInRobolectric = true
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // At 360.dp width: 16.dp side margins, 8.dp vertical gap
        val ad360 = composeRule.onNodeWithTag("ui4_ad_banner_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
        val pill360 = composeRule.onNodeWithTag("ui4_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
        val gap360 = pill360.top - ad360.bottom
        assertEquals("Gap between ad card bottom and floating bar top must be 8.dp", 8f, gap360.value, 0.5f)
        assertEquals("Ad card left edge must match floating bar left edge at 360dp", pill360.left.value, ad360.left.value, 1.0f)
        assertEquals("Ad card right edge must match floating bar right edge at 360dp", pill360.right.value, ad360.right.value, 1.0f)
        assertEquals(16f, ad360.left.value, 0.5f)

        // At 320.dp compact width: 12.dp side margins, 8.dp vertical gap, still sharing exact left/right edges
        screenWidth = 320.dp
        composeRule.waitForIdle()
        val ad320 = composeRule.onNodeWithTag("ui4_ad_banner_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
        val pill320 = composeRule.onNodeWithTag("ui4_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
        val gap320 = pill320.top - ad320.bottom
        assertEquals("Gap between ad card bottom and floating bar top must be 8.dp at 320dp", 8f, gap320.value, 0.5f)
        assertEquals("Ad card left edge must match floating bar left edge at 320dp", pill320.left.value, ad320.left.value, 1.0f)
        assertEquals("Ad card right edge must match floating bar right edge at 320dp", pill320.right.value, ad320.right.value, 1.0f)
        assertEquals(12f, ad320.left.value, 0.5f)
    }

    @Test
    fun part5_2_scrollPaddingMaths_withAdActiveAndWithAdHidden() {
        // When ad overlays the transparent bottom region: floating bar clearance (84.dp) + visible ad
        // overlay (50.dp + 8.dp gap = 58.dp) + 16.dp breathing gap = 158.dp.
        val paddingWithAd = computeScrollBottomPadding(
            floatingBarClearance = GlassBottomBarDefaults.FloatingTotalReservedSpace,
            navBarBottomInset = 24.dp,
            bottomOverlayConsumedByHost = false,
            inEdgeToEdgeShell = true,
            visibleAdOverlayHeight = 58.dp
        )
        assertEquals(158.dp, paddingWithAd)

        // When ad is hidden (paid/ad-free/offline): floating bar clearance (84.dp) + 16.dp = 100.dp.
        val paddingWithoutAd = computeScrollBottomPadding(
            floatingBarClearance = GlassBottomBarDefaults.FloatingTotalReservedSpace,
            navBarBottomInset = 24.dp,
            bottomOverlayConsumedByHost = false,
            inEdgeToEdgeShell = true,
            visibleAdOverlayHeight = 0.dp
        )
        assertEquals(100.dp, paddingWithoutAd)
    }

    // =========================================================================
    // 5.3 WARNING/INFO BOX & CHIP CONTRAST TESTS (UNIT + ROBOLECTRIC + ARCH)
    // =========================================================================

    @Test
    fun part5_3_statusMessageBoxAndStatusChip_allFiveTonesMeetWcagAaInLightAndDarkThemes() {
        val themes = listOf(
            "Light" to lightAppSemanticColors(),
            "Dark" to darkAppSemanticColors()
        )
        for ((themeName, colors) in themes) {
            for (tone in StatusMessageTone.entries) {
                val palette = statusMessagePalette(tone, colors)
                val bodyRatio = contrastRatio(palette.contentColor, palette.containerColor)
                val iconRatio = contrastRatio(palette.iconTint, palette.containerColor)
                assertTrue(
                    "$themeName theme $tone StatusMessageBox/StatusChip body contrast must be >= 4.5:1 (got ${"%.2f".format(bodyRatio)}:1)",
                    bodyRatio >= 4.5
                )
                assertTrue(
                    "$themeName theme $tone StatusMessageBox/StatusChip icon contrast must be >= 3.0:1 (got ${"%.2f".format(iconRatio)}:1)",
                    iconRatio >= 3.0
                )
            }
        }
    }

    @Test
    fun part5_3_fourProblemScreensAt320dpAnd1_3FontScaleInDarkMode_renderReadableHighContrastBoxesAndChips() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Term Attendance: "Report Card Auto-Fill is OFF…"
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            title = "Report Card Auto-Fill is OFF",
                            message = "Auto-Fill is OFF — existing manual attendance on report cards is untouched until you enable the toggle above.",
                            icon = Icons.Default.Info,
                            modifier = Modifier.testTag("term_attendance_autofill_status_box")
                        )

                        // 2. Result Analysis: "Marks incomplete…" + "View Missing" button
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            title = "Marks incomplete: 12 student-subject mark entries are still missing",
                            message = "Overall pass %, topper rank, and weak-subject analysis may change once all marks are entered.",
                            icon = Icons.Default.Warning,
                            modifier = Modifier.testTag("phase17_incomplete_marks_banner")
                        ) {
                            GlassButton(
                                text = "View Missing",
                                onClick = {},
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("result_analysis_view_missing_button")
                            )
                        }

                        // 3. Fee Management: "Read-only: This student has left…" + "Transport setup needs attention"
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            title = "Read-only: This student has left the school (TC issued)",
                            message = "Historical ledger and receipts are preserved for audit, but new payments and fee edits are disabled.",
                            icon = Icons.Default.PersonOff,
                            modifier = Modifier.testTag("fee_left_student_readonly_banner")
                        )

                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            title = "Transport setup needs attention",
                            message = "Student is marked as using school transport, but no transport route is selected.",
                            icon = Icons.Default.DirectionsBus,
                            modifier = Modifier.testTag("fee_transport_warning_banner")
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassButton(
                                    text = "Fix in Register",
                                    onClick = {},
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("fee_fix_transport_register_btn")
                                )
                                GlassButton(
                                    text = "Open Transport",
                                    onClick = {},
                                    variant = GlassButtonVariant.Text,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("fee_fix_transport_module_btn")
                                )
                            }
                        }

                        // 4. Marks Pending List: "UT1" exam chip inside PendingMarksItemCard
                        PendingMarksItemCard(
                            item = PendingMarksItem(
                                schoolDocId = "sch_1",
                                schoolName = "Demo School",
                                className = "10",
                                section = "A",
                                subjectName = "Mathematics",
                                exam = ExamType.UT1,
                                totalStudents = 30,
                                enteredStudents = 18,
                                responsibleTeacherId = "t1",
                                responsibleTeacherName = "R. Sharma"
                            ),
                            showSchoolName = false,
                            showRemindButton = true,
                            canEnterMarks = true,
                            onRemind = {},
                            onEnterMarks = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Verify all 4 problem boxes & chips are displayed with WARNING tone semantics
        composeRule.onNodeWithTag("term_attendance_autofill_status_box")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StatusMessageToneKey, StatusMessageTone.WARNING))

        composeRule.onNodeWithTag("phase17_incomplete_marks_banner")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StatusMessageToneKey, StatusMessageTone.WARNING))

        val viewMissingBounds = composeRule.onNodeWithTag("result_analysis_view_missing_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue("View Missing button must be >= 48.dp tall", viewMissingBounds.height >= 47.5.dp)

        composeRule.onNodeWithTag("fee_left_student_readonly_banner")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StatusMessageToneKey, StatusMessageTone.WARNING))

        composeRule.onNodeWithTag("fee_transport_warning_banner")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StatusMessageToneKey, StatusMessageTone.WARNING))

        val fixRegisterBounds = composeRule.onNodeWithTag("fee_fix_transport_register_btn")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue("Fix in Register button must be >= 48.dp tall", fixRegisterBounds.height >= 47.5.dp)

        composeRule.onNodeWithTag("pending_item_10_A_Mathematics_UT1")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("pending_exam_chip_10_A_Mathematics_UT1")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StatusChipToneKey, StatusMessageTone.WARNING))
        composeRule.onNodeWithText("UT1").assertIsDisplayed()
    }

    @Test
    fun part5_3_architectureContrastGuard_noUnpairedLightOnlyContainersOrDarkBrownTextInUiScreens() {
        val uiDir = resolveUiSourceDir()
        val ktFiles = uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "Color.kt" && it.name != "DesignTokens.kt" }
            .toList()

        val violations = mutableListOf<String>()
        ktFiles.forEach { file ->
            file.readLines().forEachIndexed { idx, rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                val lineNo = idx + 1

                if (trimmed.contains("AbsentAmberContainer") ||
                    trimmed.contains("FailRedContainer") ||
                    trimmed.contains("PassGreenContainer") ||
                    trimmed.contains("0xFF4E2D00") ||
                    trimmed.contains("0xFF6B4200")
                ) {
                    violations += "${file.name}:$lineNo uses light-only container or dark-brown text: $trimmed"
                }
            }
        }

        assertTrue(
            "Found light-only containers or hardcoded dark-brown text in UI files:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
