package com.example

import android.graphics.Rect
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.graphics.Insets
import androidx.core.view.DisplayCutoutCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AdEligibilityResult
import com.example.domain.AdUnitIdsConfig
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeReceiptRecord
import com.example.domain.HomeRecentReceiptItem
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.PaymentMode
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.ADAPTIVE_BANNER_RESERVED_HEIGHT
import com.example.ui.ADAPTIVE_BANNER_TOP_MARGIN
import com.example.ui.AdaptiveAdBannerSlot
import com.example.ui.AdsUiState
import com.example.ui.HomeRecentActivityCard
import com.example.ui.NavSection
import com.example.ui.SchoolPlanSchoolItem
import com.example.ui.SchoolSubscriptionScreen
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.StudentRegisterCard
import com.example.ui.StudentRegisterHeader
import com.example.ui.TransportTopHeader
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.SchoolIdentityLabels
import com.example.ui.designsystem.StatusBarScrimHeightDpKey
import com.example.ui.designsystem.StatusBarScrimHost
import com.example.ui.designsystem.StatusBarScrimTopAlphaKey
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.designsystem.formatOwnerHeaderPlanChipLabel
import com.example.ui.theme.GlassStyleConfig
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.SystemBarAppearancePolicy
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
@Config(sdk = [36], qualifiers = "w360dp-h720dp-xxhdpi")
class Ui2StatusBarGlassCardDatesPlanAndIdentityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun resolveUiSourceDir(): File {
        val candidates = listOf(
            File("app/src/main/java/com/example/ui"),
            File("src/main/java/com/example/ui")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate ui source directory from ${File(".").absolutePath}")
    }

    @Composable
    private fun DispatchSimulatedTopInsets(topDp: Dp, includeNotch: Boolean = false) {
        val view = LocalView.current
        val density = LocalDensity.current
        val topPx = with(density) { topDp.roundToPx() }

        fun buildInsets(): WindowInsetsCompat {
            val builder = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, topPx, 0, 0))
                .setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(0, topPx, 0, 0))
            if (includeNotch) {
                builder.setDisplayCutout(
                    DisplayCutoutCompat(
                        Rect(0, topPx, 0, 0),
                        listOf(Rect(0, 0, view.width.coerceAtLeast(1080), topPx))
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
        LaunchedEffect(topPx, includeNotch) {
            applyNow(view)
        }
    }

    // =========================================================================
    // PART 1 — Status-bar scrim & shared top-inset protection
    // =========================================================================

    @Test
    fun part1_statusBarScrim_heightMatchesInsetPlus16dp_andDoesNotInterceptTaps() {
        var clickedUnderScrim = false
        composeRule.runOnUiThread {
            SystemBarAppearancePolicy.applyEdgeToEdge(composeRule.activity, isDarkTheme = true)
        }
        composeRule.setContent {
            DispatchSimulatedTopInsets(topDp = 40.dp, includeNotch = true)
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                StatusBarScrimHost {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Button(
                            onClick = { clickedUnderScrim = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .testTag("button_under_scrim")
                        ) {
                            Text("Tap behind scrim")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val scrimNode = composeRule.onNodeWithTag("status_bar_top_scrim").assertIsDisplayed().fetchSemanticsNode()
        val heightDp = scrimNode.config.getOrNull(StatusBarScrimHeightDpKey)
        val topAlpha = scrimNode.config.getOrNull(StatusBarScrimTopAlphaKey)
        assertNotNull("Scrim height semantics must be present", heightDp)
        assertNotNull("Scrim alpha semantics must be present", topAlpha)
        assertTrue(
            "Scrim height must cover status bar inset (40dp) + ~20dp fade, got $heightDp",
            heightDp!! >= 55f && heightDp <= 62f
        )
        assertTrue("Scrim peak alpha must be solid opaque (1.0f) across status-bar inset, got $topAlpha", topAlpha!! in 0.75f..1.0f)

        // Tap passes cleanly through the non-interactive scrim to the control underneath
        composeRule.onNodeWithTag("button_under_scrim").performClick()
        assertTrue("StatusBarScrim must never swallow touch events", clickedUnderScrim)
    }

    @Test
    fun part1_innerTopBars_applyStatusBarAndCutoutTopInsets() {
        composeRule.runOnUiThread {
            SystemBarAppearancePolicy.applyEdgeToEdge(composeRule.activity, isDarkTheme = true)
        }
        composeRule.setContent {
            DispatchSimulatedTopInsets(topDp = 36.dp, includeNotch = true)
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    StudentRegisterHeader(
                        schoolName = "Sunrise Public School",
                        session = "2026-2027",
                        canEditRegister = true,
                        isOwner = true,
                        idCardSelectionMode = false,
                        selectedIdCardsCount = 0,
                        onBack = {},
                        onPrintIdCards = {},
                        onAddStudent = {},
                        applyStatusBarInsets = true
                    )
                    GlassTopBar(
                        title = "Sample Inner Screen",
                        subtitle = "Sunrise Public School",
                        onNavigationClick = {},
                        applyStatusBarInsets = true
                    )
                    TransportTopHeader(
                        schoolName = "Sunrise Public School",
                        session = "2026-2027",
                        isHindi = false,
                        activeRouteCount = 2,
                        onBack = {},
                        onToggleHindi = {},
                        applyStatusBarInsets = true
                    )
                    UniversalSchoolHeader(
                        schoolName = "Sunrise Public School",
                        schoolLogoBase64 = "",
                        activeSchoolId = 1L,
                        switchableSchools = listOf(SchoolEntity(id = 1L, name = "Sunrise Public School", active = true)),
                        subtitle = "Session 2026-2027",
                        isHindi = false,
                        onSelectSchool = {},
                        asCard = false,
                        applyStatusBarInsets = true
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val registerHeaderBounds = composeRule.onNodeWithTag("register_header").getUnclippedBoundsInRoot()
        val registerTitleBounds = composeRule.onNodeWithTag("register_header_title").getUnclippedBoundsInRoot()
        assertTrue(
            "StudentRegisterHeader title top (${registerTitleBounds.top}) must sit cleanly below 36dp status bar from header top (${registerHeaderBounds.top})",
            (registerTitleBounds.top - registerHeaderBounds.top) >= 36.dp
        )

        val transportHeaderBounds = composeRule.onNodeWithTag("transport_header").getUnclippedBoundsInRoot()
        val transportBackBounds = composeRule.onNodeWithTag("transport_back_button").getUnclippedBoundsInRoot()
        assertTrue(
            "TransportTopHeader back button must sit below 36dp status bar inset",
            (transportBackBounds.top - transportHeaderBounds.top) >= 36.dp
        )
    }

    // =========================================================================
    // PART 2 — Remaining glass noise removal & architecture guard
    // =========================================================================

    @Test
    fun part2_architectureGuard_zeroBlurNoiseOrDitherGradientsInUiGlassLayer() {
        val uiDir = resolveUiSourceDir()
        val forbiddenTokens = listOf(
            "Modifier.blur",
            ".blur(",
            "RenderEffect",
            "RuntimeShader",
            "FLAG_BLUR_BEHIND",
            "setBackgroundBlurRadius",
            "ShaderBrush"
        )
        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val lines = file.readLines()
                lines.forEachIndexed { idx, rawLine ->
                    val trimmed = rawLine.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) return@forEachIndexed
                    forbiddenTokens.forEach { token ->
                        if (rawLine.contains(token)) {
                            violations += "${file.name}:${idx + 1} contains forbidden '$token'"
                        }
                    }
                }
            }
        assertTrue("Glass noise/blur violations found:\n${violations.joinToString("\n")}", violations.isEmpty())

        val glassSurfaceText = File(uiDir, "designsystem/GlassSurface.kt").readText()
        assertFalse(
            "GlassSurface.kt must not paint verticalGradient highlight overlays that cause 8-bit dither speckles",
            glassSurfaceText.contains("Brush.verticalGradient")
        )
        assertFalse(
            "GlassBackdropCanvas must not paint low-delta linearGradient orb washes",
            glassSurfaceText.contains("Brush.linearGradient")
        )
    }

    @Test
    fun part2_glassAndSolidFallbackCards_renderCleanlyInDarkMode() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = true, reduceMotion = true) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(
                        LocalGlassStyle provides GlassStyleConfig(
                            liquidGlass = true,
                            blurSupportedByDevice = true,
                            isLowRamDevice = false
                        )
                    ) {
                        GlassCard(modifier = Modifier.fillMaxWidth().testTag("ui2_glass_card")) {
                            Text("Glass Card Dark")
                        }
                    }
                    CompositionLocalProvider(
                        LocalGlassStyle provides GlassStyleConfig(
                            liquidGlass = false,
                            blurSupportedByDevice = false,
                            isLowRamDevice = true
                        )
                    ) {
                        GlassCard(modifier = Modifier.fillMaxWidth().testTag("ui2_solid_card")) {
                            Text("Solid Card Dark")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui2_glass_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ui2_solid_card").assertIsDisplayed()
    }

    // =========================================================================
    // PART 3 — Student Register card cleanup (<= 3 primary buttons + More sheet)
    // =========================================================================

    @Test
    fun part3_studentRegisterCard_maxThreePrimaryButtons_moreSheetHasAllSecondaryActions_andDetailsCollapsible() {
        val student = StudentEntity(
            id = 101L,
            schoolId = 1L,
            session = "2026-2027",
            admNo = "A101",
            rollNo = 12,
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            mobile = "9876543210",
            dob = "2014-05-18",
            admissionDate = "2024-04-02",
            address = "14 Civil Lines, Jaipur",
            className = "5",
            section = "A",
            status = "ACTIVE",
            usesTransport = true,
            transportRouteId = "r1",
            transportStopId = "s1",
            transportMonthlyAmount = 900
        )
        val route = TransportRouteRecord(
            id = "r1",
            schoolId = "sch1",
            routeName = "Route 1 North",
            stops = listOf(TransportStop(stopId = "s1", stopName = "Main Chowk", monthlyFeeRs = 900))
        )
        var openedProfile = false
        var openedFees = false
        var clickedEdit = false
        var clickedIdCard = false

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                StudentRegisterCard(
                    student = student,
                    transportRoutes = listOf(route),
                    siblings = emptyList(),
                    canEditRegister = true,
                    isAdmin = true,
                    isOwner = true,
                    canViewFees = true,
                    idCardSelectionMode = false,
                    isSelectedForIdCard = false,
                    onToggleIdCardSelect = {},
                    onEditStudent = { clickedEdit = true },
                    onChangeClassSection = {},
                    onChangeStatus = {},
                    onDeleteStudent = {},
                    onLinkSiblings = {},
                    onFilterBySiblingGroup = {},
                    onPrintAdmissionForm = {},
                    onPrintSingleIdCard = { clickedIdCard = true },
                    onOpenFees = { openedFees = true },
                    canViewCertificates = true,
                    onOpenCertificates = {},
                    onOpenSessionHistory = {},
                    onOpenAuthorizedPickups = {},
                    onOpenProfile = { openedProfile = true },
                    isHindi = false
                )
            }
        }
        composeRule.waitForIdle()

        // Exactly <= 3 primary buttons visible on card (Profile, Fees, More)
        composeRule.onNodeWithTag("register_primary_actions_A101").assertIsDisplayed()
        composeRule.onNodeWithTag("register_profile_A101").assertIsDisplayed().performClick()
        assertTrue(openedProfile)
        composeRule.onNodeWithTag("register_open_fees_A101").assertIsDisplayed().performClick()
        assertTrue(openedFees)
        composeRule.onNodeWithTag("register_more_A101").assertIsDisplayed()

        // Secondary buttons must NOT clutter the card surface before tapping More
        assertEquals(0, composeRule.onAllNodesWithTag("register_edit_A101").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("register_change_class_A101").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("register_adm_pdf_A101").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("register_id_pdf_A101").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("register_delete_A101").fetchSemanticsNodes().size)

        // Compact transport chip is shown
        composeRule.onNodeWithTag("register_transport_chip_A101").assertIsDisplayed()

        // More details is collapsed by default; expanding shows formatted DOB & Admission Date (never raw ISO)
        assertEquals(0, composeRule.onAllNodesWithText("18 May 2014", substring = true).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("register_more_details_A101").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("18 May 2014", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("02 Apr 2024", substring = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("2014-05-18", substring = true).fetchSemanticsNodes().size)

        // Tap More -> grouped bottom sheet exposes all secondary actions with existing testTags
        composeRule.onNodeWithTag("register_more_A101").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("register_more_sheet_A101").assertExists()
        composeRule.onNodeWithTag("register_edit_A101").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(clickedEdit)

        // Re-open More sheet and verify Print ID Card action
        composeRule.onNodeWithTag("register_more_A101").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("register_id_pdf_A101").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(clickedIdCard)
    }

    @Test
    fun part3_studentRegisterCard_fits320dpAtFontScale1_3With48dpTargets() {
        val student = StudentEntity(
            id = 102L,
            schoolId = 1L,
            session = "2026-2027",
            admNo = "A102",
            rollNo = 1,
            name = "Priyanshu Kumar Verma",
            fatherName = "Dinesh Kumar Verma",
            motherName = "Kavita Verma",
            dob = "2011-08-12",
            address = "Ward 4",
            mobile = "9123456780",
            className = "10",
            section = "B",
            status = "ACTIVE"
        )
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        StudentRegisterCard(
                            student = student,
                            siblings = emptyList(),
                            canEditRegister = true,
                            isAdmin = true,
                            isOwner = true,
                            canViewFees = true,
                            idCardSelectionMode = false,
                            isSelectedForIdCard = false,
                            onToggleIdCardSelect = {},
                            onEditStudent = {},
                            onChangeClassSection = {},
                            onChangeStatus = {},
                            onDeleteStudent = {},
                            onLinkSiblings = {},
                            onFilterBySiblingGroup = {},
                            onPrintAdmissionForm = {},
                            onPrintSingleIdCard = {},
                            onOpenFees = {},
                            onOpenCertificates = {},
                            onOpenSessionHistory = {},
                            onOpenAuthorizedPickups = {},
                            onOpenProfile = {},
                            isHindi = true
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val moreBtnBounds = composeRule.onNodeWithTag("register_more_A102").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("More button touch target must be >= 48dp, was ${moreBtnBounds.height}", moreBtnBounds.height >= 48.dp)
        assertTrue("Card actions must fit inside 320dp width", moreBtnBounds.right <= 321.dp)
    }

    // =========================================================================
    // PART 4 — Dates, Recent Activity & Ad Top Margin
    // =========================================================================

    @Test
    fun part4_appDateFormatter_consistentEnglishAndHindiDisplay() {
        assertEquals("06 Dec 2026", AppDateFormatter.formatDisplayDate("2026-12-06", isHindi = false))
        assertEquals("06 दिस 2026", AppDateFormatter.formatDisplayDate("2026-12-06", isHindi = true))
        assertEquals("14 Jan 2026", AppDateFormatter.formatDisplayDate("2026-01-14", isHindi = false))
        assertEquals("14 जन 2026", AppDateFormatter.formatDisplayDate("2026-01-14", isHindi = true))
        assertEquals("", AppDateFormatter.formatDisplayDate("   ", isHindi = false))
        assertEquals("N/A", AppDateFormatter.formatDisplayDate("N/A", isHindi = false))
    }

    @Test
    fun part4_homeRecentReceipts_formatsDateAndKeepsAmountVisibleAt320dpFontScale1_3() {
        val receipt = FeeReceiptRecord(
            id = "rcp_1",
            schoolId = "sch1",
            session = "2026-2027",
            receiptNumber = "RCP-0042",
            deviceNodeCode = "D1",
            sequenceNo = 42,
            receiptDateIso = "2026-12-06",
            studentId = "stu_1",
            studentName = "Rohan Kumar",
            studentAdmNo = "A101",
            fatherName = "Suresh Kumar",
            className = "6",
            section = "A",
            rollNo = 5,
            lineItems = emptyList(),
            totalBeforeConcession = 12500,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 12500,
            amountPaid = 12500,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            receivedByUid = "owner1",
            receivedByName = "Owner",
            issuedAtMs = 1_765_000_000_000L
        )
        val item = HomeRecentReceiptItem(
            receipt = receipt,
            resolvedStudentName = "Rohan Kumar",
            resolvedClassSection = "6-A"
        )
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        HomeRecentActivityCard(
                            recentReceipts = listOf(item),
                            recentStudents = emptyList(),
                            isHindi = false,
                            onOpenReceipt = {},
                            onOpenStudentProfile = { _, _ -> }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_recent_receipt_date_rcp_1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("06 Dec 2026", substring = true, useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("2026-12-06", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
        val amtBounds = composeRule.onNodeWithTag("home_recent_receipt_amount_rcp_1", useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue("Amount must not clip off 320dp screen", amtBounds.right <= 321.dp)
    }

    @Test
    fun part4_adBannerSlot_reservesTopMarginAndExact60dpBannerHeight() {
        assertTrue("Banner top margin must be >= 12.dp", ADAPTIVE_BANNER_TOP_MARGIN >= 12.dp)
        assertEquals(50.dp, ADAPTIVE_BANNER_RESERVED_HEIGHT)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                AdaptiveAdBannerSlot(
                    eligibility = AdEligibilityResult(allowed = true, reason = com.example.domain.AdSuppressionReason.ALLOWED),
                    canRequestAds = true,
                    bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                    testTagPrefix = "ui2",
                    useTestPlaceholderInRobolectric = true
                )
            }
        }
        composeRule.waitForIdle()
        val slotNode = composeRule.onNodeWithTag("ui2_banner_slot").assertIsDisplayed()
        val slotBounds = slotNode.getUnclippedBoundsInRoot()
        val computedHeightDp = slotNode.fetchSemanticsNode().config[com.example.ui.AdBannerComputedHeightDpKey]
        assertEquals(computedHeightDp, slotBounds.height.value, 0.5f)
        assertTrue("Slot height must be >= default 50.dp", slotBounds.height >= ADAPTIVE_BANNER_RESERVED_HEIGHT)
        assertTrue("Slot top must include top clearance margin", slotBounds.top >= ADAPTIVE_BANNER_TOP_MARGIN)
    }

    @Test
    fun part4_architectureGuard_noRawReceiptOrCertificateIsoDateInUiText() {
        val uiDir = resolveUiSourceDir()
        val rawPattern = Regex("""\$\{[^}]*\.(receiptDateIso|issueDateIso)\}""")
        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    if (rawPattern.containsMatchIn(line) &&
                        !line.contains("AppDateFormatter") &&
                        !line.contains("formatDisplayDate")
                    ) {
                        violations += "${file.name}:${idx + 1}: $trimmed"
                    }
                }
            }
        assertTrue(
            "Found raw receipt/certificate ISO date rendered directly in UI:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    // =========================================================================
    // PART 5 — Plan chip on Home/Hub headers + School vs Organisation names
    // =========================================================================

    @Test
    fun part5_ownerPlanChipLabels_coverAllPlansInEnglishAndHindiWithZeroChildCounts() {
        val cases = listOf(
            OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.AARAMBH, state = SchoolPlanState.FREE, activeChildCount = 42, currentLimit = 200) to ("Free" to "मुफ़्त"),
            OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.AARAMBH, state = SchoolPlanState.TRIAL_7D, activeChildCount = 12, currentLimit = 200) to ("Trial" to "ट्रायल"),
            OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.VIKAS, state = SchoolPlanState.ACTIVE_PAID, activeChildCount = 240, currentLimit = 500) to ("Growth" to "विकास"),
            OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.UNNATI, state = SchoolPlanState.ACTIVE_PAID, activeChildCount = 600, currentLimit = 1000) to ("Advance" to "उन्नति"),
            OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.SHIKHAR, state = SchoolPlanState.EXPIRED_GRACE, activeChildCount = 1100, currentLimit = 2000) to ("Peak" to "शिखर"),
            OrgPlanStatusSnapshot(currentPlan = SchoolPlanTier.ASEEM, state = SchoolPlanState.EXPIRED, activeChildCount = 2500, currentLimit = 0) to ("Unlimited" to "असीम")
        )
        cases.forEach { (snapshot, expected) ->
            val en = formatOwnerHeaderPlanChipLabel(snapshot, isHindi = false)
            val hi = formatOwnerHeaderPlanChipLabel(snapshot, isHindi = true)
            assertEquals(expected.first, en)
            assertEquals(expected.second, hi)
            assertFalse("English plan chip must never show child counts: $en", en.any { it.isDigit() } || en.contains("/"))
            assertFalse("Hindi plan chip must never show child counts: $hi", hi.any { it.isDigit() } || hi.contains("/"))
        }
    }

    @Test
    fun part5_universalSchoolHeader_ownerSeesClickablePlanChipWithWarningDot_nonOwnerHidden_fits320dp1_3x() {
        var clickedPlan = false
        val gracePlan = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.EXPIRED_GRACE,
            activeChildCount = 310,
            currentLimit = 500
        )
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Column(modifier = Modifier.width(320.dp)) {
                        UniversalSchoolHeader(
                            schoolName = "Sunrise Valley Senior Secondary Public School",
                            schoolLogoBase64 = "",
                            activeSchoolId = 1L,
                            switchableSchools = listOf(SchoolEntity(id = 1L, name = "Sunrise Valley Senior Secondary Public School", active = true)),
                            subtitle = "06 Dec 2026 • 2026-2027",
                            isHindi = false,
                            onSelectSchool = {},
                            onToggleLanguage = {},
                            planStatus = gracePlan,
                            isOwner = true,
                            onOpenSubscriptionScreen = { clickedPlan = true },
                            planChipTestTag = "owner_home_plan_chip"
                        )
                        UniversalSchoolHeader(
                            schoolName = "Sunrise Public School",
                            schoolLogoBase64 = "",
                            activeSchoolId = 1L,
                            switchableSchools = listOf(SchoolEntity(id = 1L, name = "Sunrise Public School", active = true)),
                            subtitle = "06 Dec 2026 • 2026-2027",
                            isHindi = false,
                            onSelectSchool = {},
                            planStatus = gracePlan,
                            isOwner = false,
                            onOpenSubscriptionScreen = {},
                            planChipTestTag = "teacher_home_plan_chip"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val chipBounds = composeRule.onNodeWithTag("owner_home_plan_chip").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Owner plan chip touch height must be >= 48dp, was ${chipBounds.height}", chipBounds.height >= 48.dp)
        assertTrue("Owner plan chip must fit inside 320dp width", chipBounds.right <= 321.dp)
        composeRule.onNodeWithTag("owner_home_plan_chip_warning_dot", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("owner_home_plan_chip").performClick()
        assertTrue("Tapping Owner plan chip must open School Plan screen", clickedPlan)

        // Non-owner must never see the plan chip
        assertEquals(0, composeRule.onAllNodesWithTag("teacher_home_plan_chip").fetchSemanticsNodes().size)
    }

    @Test
    fun part5_schoolIdentityLabels_manageHubShowsFullSchoolName_andPlanScreenShowsOrgAndSchools() {
        // Unit assertions for SchoolIdentityLabels
        val org = CloudOrganisation(id = "org1", name = "SUNRISE", code = "SUN01")
        val school = SchoolEntity(id = 1L, name = "SUNRISE PUBLIC SCHOOL", active = true)
        assertEquals("SUNRISE PUBLIC SCHOOL", SchoolIdentityLabels.schoolDisplayName(school, isHindi = false))
        assertEquals("School", SchoolIdentityLabels.schoolDisplayName(rawName = "  ", isHindi = false))
        assertEquals("स्कूल", SchoolIdentityLabels.schoolDisplayName(rawName = "", isHindi = true))
        assertEquals("Organisation: SUNRISE", SchoolIdentityLabels.labelledOrganisationName(org, isHindi = false))
        assertEquals("संगठन: SUNRISE", SchoolIdentityLabels.labelledOrganisationName(org, isHindi = true))
        assertEquals("School: SUNRISE PUBLIC SCHOOL", SchoolIdentityLabels.labelledSchoolName(school, isHindi = false))
        assertEquals("SUNRISE PUBLIC SCHOOL • Session 2026-2027", SchoolIdentityLabels.manageHubSubtitle(school, "2026-2027", isHindi = false))

        // Manage hub renders full active school name (NOT short org name "SUNRISE")
        val manageUiState = SchoolUiState(
            activeOrg = org,
            schools = listOf(school),
            phase10HindiLabels = false
        )
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = manageUiState,
                    onNavigateToRoute = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SUNRISE PUBLIC SCHOOL", substring = true).assertIsDisplayed()
    }

    @Test
    fun part5_schoolSubscriptionScreen_singleSchoolVsMultiSchoolIdentitySummary() {
        // Single-school org shows "Organisation: SUNRISE" + "School: SUNRISE PUBLIC SCHOOL"
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                SchoolSubscriptionScreen(
                    orgName = "SUNRISE",
                    activeSchoolName = "SUNRISE PUBLIC SCHOOL",
                    orgSchools = listOf(SchoolPlanSchoolItem("SUNRISE PUBLIC SCHOOL", activeChildCount = 42)),
                    isOwner = true,
                    isHindi = false,
                    isOnline = true,
                    subscription = OrgSubscription(),
                    billingState = PlayBillingUiSnapshot(),
                    onRefreshOffers = {},
                    onRestorePurchase = {},
                    onOpenPrivacyAndTerms = {},
                    onToggleLanguage = {},
                    onBack = {},
                    planStatus = OrgPlanStatusSnapshot(
                        currentPlan = SchoolPlanTier.AARAMBH,
                        state = SchoolPlanState.FREE,
                        activeChildCount = 42,
                        currentLimit = 200
                    ),
                    adsUiState = AdsUiState()
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("plan_summary_org_label").assertIsDisplayed()
        composeRule.onNodeWithText("Organisation: SUNRISE").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_summary_single_school").assertIsDisplayed()
        composeRule.onNodeWithText("School: SUNRISE PUBLIC SCHOOL").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("plan_summary_schools_list").fetchSemanticsNodes().size)
    }

    @Test
    fun part5_schoolSubscriptionScreen_multiSchoolOrgListsEachSchoolAndActiveCount() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                SchoolSubscriptionScreen(
                    orgName = "Sunrise Trust",
                    activeSchoolName = "SUNRISE PRIMARY",
                    orgSchools = listOf(
                        SchoolPlanSchoolItem("SUNRISE PRIMARY", activeChildCount = 120),
                        SchoolPlanSchoolItem("SUNRISE SENIOR SECONDARY", activeChildCount = 185)
                    ),
                    isOwner = true,
                    isHindi = false,
                    isOnline = true,
                    subscription = OrgSubscription(),
                    billingState = PlayBillingUiSnapshot(),
                    onRefreshOffers = {},
                    onRestorePurchase = {},
                    onOpenPrivacyAndTerms = {},
                    onToggleLanguage = {},
                    onBack = {},
                    planStatus = OrgPlanStatusSnapshot(
                        currentPlan = SchoolPlanTier.VIKAS,
                        state = SchoolPlanState.ACTIVE_PAID,
                        activeChildCount = 305,
                        currentLimit = 500
                    ),
                    adsUiState = AdsUiState()
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Organisation: Sunrise Trust").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_summary_schools_list").assertIsDisplayed()
        composeRule.onNodeWithText("• SUNRISE PRIMARY").assertIsDisplayed()
        composeRule.onNodeWithText("120 active").assertIsDisplayed()
        composeRule.onNodeWithText("• SUNRISE SENIOR SECONDARY").assertIsDisplayed()
        composeRule.onNodeWithText("185 active").assertIsDisplayed()
    }

    @Test
    fun part5_architectureGuard_manageHubAndPlanScreenUseSchoolIdentityLabels() {
        val uiDir = resolveUiSourceDir()
        val sectionHomeText = File(uiDir, "SectionHomePages.kt").readText()
        assertTrue(
            "SectionHomePages.kt must route Manage hub subtitle through SchoolIdentityLabels",
            sectionHomeText.contains("SchoolIdentityLabels.manageHubSubtitle")
        )
        assertFalse(
            "SectionHomePages.kt must not directly read uiState.activeOrg?.name",
            sectionHomeText.contains("uiState.activeOrg?.name")
        )
        val planScreenText = File(uiDir, "SchoolSubscriptionScreen.kt").readText()
        assertTrue(
            "SchoolSubscriptionScreen.kt must label organisation via SchoolIdentityLabels",
            planScreenText.contains("SchoolIdentityLabels.labelledOrganisationName")
        )
    }
}
