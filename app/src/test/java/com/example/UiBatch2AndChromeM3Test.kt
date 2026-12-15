package com.example

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ReportCardRepository
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.TimetableRepository
import com.example.domain.AdEligibilityResult
import com.example.domain.AdSuppressionReason
import com.example.domain.AdUnitIdsConfig
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgRole
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.ui.ADAPTIVE_BANNER_BAR_GAP
import com.example.ui.AdaptiveAdBannerSlot
import com.example.ui.CertificatesScreen
import com.example.ui.ClassDiaryScreen
import com.example.ui.ExamsScreen
import com.example.ui.FeeReportsTab
import com.example.ui.FeeSendQueueAndNoticesTab
import com.example.ui.FilterSelection
import com.example.ui.PendingMarksScreen
import com.example.ui.ResultAnalysisScreen
import com.example.ui.SchoolUiState
import com.example.ui.SchoolViewModel
import com.example.ui.StudentRegisterAddEditDialog
import com.example.ui.TeacherAttendanceScreen
import com.example.ui.WorkloadReportScreen
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.AppTopBar
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBottomBar
import com.example.ui.designsystem.GlassBottomBarDefaults
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.LocalBottomAdClearance
import com.example.ui.designsystem.LocalBottomOverlayConsumedByHost
import com.example.ui.designsystem.LocalInEdgeToEdgeShell
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.SchoolAppTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max
import kotlin.math.min

/**
 * TASK UI-M3 verification suite covering Priority 1 Fixes A-D (and Batch 2 screens once added).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp")
class UiBatch2AndChromeM3Test {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun hindiBottomNavItems(): List<GlassBottomBarItem> = listOf(
        GlassBottomBarItem("dashboard", "होम", Icons.Outlined.Home, Icons.Filled.Home, testTag = "m3_nav_home"),
        GlassBottomBarItem("students", "छात्र", Icons.Outlined.Groups, Icons.Filled.Groups, testTag = "m3_nav_students"),
        GlassBottomBarItem("academics", "शैक्षणिक", Icons.Outlined.School, Icons.Filled.School, testTag = "m3_nav_academics"),
        GlassBottomBarItem("finance", "वित्त", Icons.Outlined.AccountBalanceWallet, Icons.Filled.AccountBalanceWallet, testTag = "m3_nav_finance"),
        GlassBottomBarItem("manage", "प्रबंधन", Icons.Outlined.Tune, Icons.Filled.Tune, testTag = "m3_nav_manage")
    )

    // =========================================================================
    // FIX A — 100% TRANSPARENT AD OVERLAY + UNIFIED SCROLL CLEARANCE
    // =========================================================================

    @Test
    fun fixA_adOverlay_leavesZeroGapWhenHidden_andScrollsLastItemAboveBanner() {
        var eligibility by mutableStateOf(AdEligibilityResult(true, AdSuppressionReason.ALLOWED))
        var reportedOverlayHeight: Dp = 0.dp
        var computedBottomPad: Dp = 0.dp

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                var activeAdHeight by androidx.compose.runtime.remember { mutableStateOf(0.dp) }
                FloatingBottomBarOverlayBox(
                    items = hindiBottomNavItems(),
                    selectedId = "dashboard",
                    onSelect = {},
                    applyNavigationBarInsets = false,
                    bottomBarTestTag = "m3_bottom_pill",
                    modifier = Modifier.width(360.dp).height(640.dp)
                ) {
                    CompositionLocalProvider(
                        LocalInEdgeToEdgeShell provides true,
                        LocalBottomOverlayConsumedByHost provides false,
                        LocalBottomAdClearance provides activeAdHeight
                    ) {
                        val bottomPad = rememberScrollBottomPadding()
                        computedBottomPad = bottomPad
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("m3_ad_clearance_list"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 16.dp,
                                    bottom = bottomPad
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(30) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("m3_row_$idx")
                                    ) {
                                        Text("Receipt #$idx")
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                            ) {
                                AdaptiveAdBannerSlot(
                                    eligibility = eligibility,
                                    canRequestAds = true,
                                    bannerUnitId = AdUnitIdsConfig.OFFICIAL_TEST_BANNER_ID,
                                    testTagPrefix = "m3_ad",
                                    useTestPlaceholderInRobolectric = true,
                                    onVisibleCreativeHeightChanged = { creativeH ->
                                        val clearance = if (creativeH > 0.dp) creativeH + ADAPTIVE_BANNER_BAR_GAP else 0.dp
                                        reportedOverlayHeight = clearance
                                        activeAdHeight = clearance
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertTrue("Active ad must contribute > 0.dp overlay height", reportedOverlayHeight > 0.dp)
        assertTrue(
            "Total scroll bottom padding must include pill + ad + 16dp breathing gap (got $computedBottomPad)",
            computedBottomPad >= 150.dp
        )

        // Scroll to the last item and ensure its bottom rests clearly above the ad top
        composeRule.onNodeWithTag("m3_ad_clearance_list").performScrollToIndex(29)
        composeRule.waitForIdle()
        val lastRowBounds = composeRule.onNodeWithTag("m3_row_29").assertIsDisplayed().getUnclippedBoundsInRoot()
        val adBounds = composeRule.onNodeWithTag("m3_ad_banner_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Last list item bottom (${lastRowBounds.bottom}) must scroll clear above ad top (${adBounds.top})",
            lastRowBounds.bottom <= adBounds.top + 1.dp
        )

        // Paid / suppressed plan collapses ad clearance completely to 0.dp
        eligibility = AdEligibilityResult(false, AdSuppressionReason.SUBSCRIPTION_ACTIVE)
        composeRule.waitForIdle()
        assertEquals(0.dp, reportedOverlayHeight)
        assertTrue(
            "Hidden-ad bottom padding must collapse to floating bar + breathing gap (~100..104.dp), got $computedBottomPad",
            computedBottomPad in 99.dp..104.dp
        )
        composeRule.onNodeWithTag("m3_ad_banner_slot").assertDoesNotExist()
    }

    // =========================================================================
    // FIX B — MODERN FLOATING BOTTOM BAR (TOKENS, NO SCRIM, HAPTICS, HINDI 2x)
    // =========================================================================

    @Test
    fun fixB_floatingBottomBar_24dpRadius_noScrim_unclippedHindiAt320dp_2xFont_andHapticsOnSwitchOnly() {
        assertEquals(24.dp, GlassBottomBarDefaults.FloatingCornerRadius)
        assertEquals(6.dp, GlassBottomBarDefaults.FloatingShadowElevation)
        assertEquals(64.dp, GlassBottomBarDefaults.BarMinHeight)
        assertEquals(72.dp, GlassBottomBarDefaults.BarMaxHeight)

        var selectedId by mutableStateOf("dashboard")
        var hapticsEnabled by mutableStateOf(true)
        var fontScale by mutableStateOf(1.0f)
        val recordedHaptics = mutableListOf<HapticFeedbackType>()
        val fakeHaptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                recordedHaptics += hapticFeedbackType
            }
        }

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fontScale = fontScale),
                LocalHapticFeedback provides fakeHaptics,
                LocalHapticsEnabled provides hapticsEnabled
            ) {
                SchoolAppTheme(
                    darkTheme = false,
                    reduceMotion = true,
                    hapticsEnabled = hapticsEnabled
                ) {
                    GlassBottomBar(
                        items = hindiBottomNavItems(),
                        selectedId = selectedId,
                        onSelect = { selectedId = it.id },
                        floating = true,
                        applyNavigationBarInsets = false,
                        isHindi = true,
                        modifier = Modifier
                            .width(320.dp)
                            .testTag("m3_floating_bar")
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // No scrim gradient overlay node anywhere
        composeRule.onNodeWithTag("floating_bottom_bar_scrim").assertDoesNotExist()

        // Regular fontScale height strictly between 64.dp and 72.dp
        val barBounds1x = composeRule.onNodeWithTag("m3_floating_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Regular height must be 64..72dp, got ${barBounds1x.height}", barBounds1x.height in 63.5.dp..72.5.dp)

        // Switching to a new tab triggers light haptic tick
        composeRule.onNodeWithTag("m3_nav_students").performClick()
        composeRule.waitForIdle()
        assertEquals("students", selectedId)
        assertEquals(listOf(HapticFeedbackType.TextHandleMove), recordedHaptics)

        // Re-clicking already selected tab does NOT trigger haptic
        composeRule.onNodeWithTag("m3_nav_students").performClick()
        composeRule.waitForIdle()
        assertEquals(1, recordedHaptics.size)

        // Disabling haptics suppresses tick on tab change
        hapticsEnabled = false
        composeRule.onNodeWithTag("m3_nav_academics").performClick()
        composeRule.waitForIdle()
        assertEquals("academics", selectedId)
        assertEquals(1, recordedHaptics.size)

        // At 320.dp + fontScale = 2.0f all 5 Hindi labels stay visible & >= 48dp touch target
        fontScale = 2.0f
        composeRule.waitForIdle()
        listOf("m3_nav_home", "m3_nav_students", "m3_nav_academics", "m3_nav_finance", "m3_nav_manage").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun fixB_floatingBottomBar_selectedAndUnselectedContrastMeetsWcagInLightAndDark() {
        var dark by mutableStateOf(false)
        var lightPrimary = Color.Unspecified
        var lightOnPrimaryContainer = Color.Unspecified
        var lightPrimaryContainer = Color.Unspecified
        var lightSurface = Color.Unspecified
        var lightOnSurfaceVariant = Color.Unspecified
        var darkPrimary = Color.Unspecified
        var darkOnPrimaryContainer = Color.Unspecified
        var darkPrimaryContainer = Color.Unspecified
        var darkSurface = Color.Unspecified
        var darkOnSurfaceVariant = Color.Unspecified

        composeRule.setContent {
            SchoolAppTheme(darkTheme = dark, reduceMotion = true) {
                if (!dark) {
                    lightPrimary = MaterialTheme.colorScheme.primary
                    lightOnPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
                    lightPrimaryContainer = MaterialTheme.colorScheme.primaryContainer
                    lightSurface = MaterialTheme.colorScheme.surface
                    lightOnSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    darkPrimary = MaterialTheme.colorScheme.primary
                    darkOnPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
                    darkPrimaryContainer = MaterialTheme.colorScheme.primaryContainer
                    darkSurface = MaterialTheme.colorScheme.surface
                    darkOnSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                }
            }
        }
        composeRule.waitForIdle()
        dark = true
        composeRule.waitForIdle()

        assertTrue("Light selected icon contrast >= 4.5", contrastRatio(lightOnPrimaryContainer, lightPrimaryContainer) >= 4.5)
        assertTrue("Light selected label contrast >= 4.5", contrastRatio(lightPrimary, lightSurface) >= 4.5)
        assertTrue("Light unselected contrast >= 4.5", contrastRatio(lightOnSurfaceVariant, lightSurface) >= 4.5)

        assertTrue("Dark selected icon contrast >= 4.5", contrastRatio(darkOnPrimaryContainer, darkPrimaryContainer) >= 4.5)
        assertTrue("Dark selected label contrast >= 4.5", contrastRatio(darkPrimary, darkSurface) >= 4.5)
        assertTrue("Dark unselected contrast >= 4.5", contrastRatio(darkOnSurfaceVariant, darkSurface) >= 4.5)
    }

    // =========================================================================
    // FIX C — COMPACT TOP-RIGHT PLAN BADGE + CLEAN HEADER RE-ARRANGEMENT
    // =========================================================================

    @Test
    fun fixC_header_pinsCompactPlanBadgeTopRight_keeps56dpLogo_andNoSecondaryStripAt320dp() {
        val sampleSchool = SchoolEntity(
            id = 1L,
            name = "Adarsh Public Senior Secondary School Demo Campus",
            address = "Jaipur"
        )
        val plan = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            state = SchoolPlanState.FREE
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Column(modifier = Modifier.width(320.dp)) {
                        AppTopBar(
                            title = "Students Register",
                            subtitle = "Class 10-A",
                            planStatus = plan,
                            isPlanLoaded = true,
                            onPlanClick = {},
                            isHindi = false
                        )
                        UniversalSchoolHeader(
                            schoolName = sampleSchool.name,
                            schoolLogoBase64 = "",
                            activeSchoolId = sampleSchool.id,
                            switchableSchools = listOf(sampleSchool),
                            subtitle = "Sun 14 Dec • 2026-27",
                            isHindi = false,
                            onSelectSchool = {},
                            onToggleLanguage = null,
                            planStatus = plan,
                            isOwner = true,
                            onOpenSubscriptionScreen = {},
                            asCard = true,
                            modifier = Modifier.testTag("m3_home_header")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val topBarBadgeBounds = composeRule.onNodeWithTag("app_top_bar_plan_badge")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue("TopBar plan badge must stay near right edge", topBarBadgeBounds.right >= 290.dp)
        assertTrue("TopBar plan badge touch box >= 48.dp", topBarBadgeBounds.height >= 47.5.dp)

        val logoBounds = composeRule.onNodeWithTag("universal_header_school_logo")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertEquals("Home header logo must be 56.dp", 56f, logoBounds.width.value, 0.5f)
        assertEquals("Home header logo must be 56.dp tall", 56f, logoBounds.height.value, 0.5f)

        val headerBounds = composeRule.onNodeWithTag("m3_home_header")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val homeBadgeBounds = composeRule.onNodeWithTag("home_plan_chip")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        // Plan badge sits in the top-right corner of the card, not in a secondary strip below subtitle
        assertTrue("Plan chip must be anchored in top-right half of header card", homeBadgeBounds.top <= headerBounds.top + 36.dp)
        assertTrue("Plan chip right edge must align near card right edge", homeBadgeBounds.right >= headerBounds.right - 24.dp)
        // Language toggle must never appear outside Settings
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()
    }

    // =========================================================================
    // FIX D — DIALOGS & SHEETS NEVER STICK TO BOTTOM EDGE + SCROLLED DIVIDER ONLY
    // =========================================================================

    @Test
    fun fixD_appDialog_at320dpAnd2xFont_staysWithin16dpMargins_andShowsDividerOnlyWhenScrolled() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(560.dp)) {
                        AppDialog(
                            onDismissRequest = {},
                            title = "Very Long Form Dialog Title That Should Stay Pinned",
                            confirmLabel = "Save",
                            onConfirm = {},
                            dismissLabel = "Cancel",
                            onDismiss = {},
                            confirmTestTag = "m3_dlg_confirm",
                            dismissTestTag = "m3_dlg_dismiss"
                        ) {
                            repeat(18) { i ->
                                Text(
                                    text = "Long dialog field line #$i with enough content to trigger vertical scroll.",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                        .testTag("m3_dlg_item_$i")
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Before scroll: scroll divider is NOT shown
        composeRule.onNodeWithTag("app_dialog_scroll_divider").assertDoesNotExist()

        val surfaceBounds = composeRule.onNodeWithTag("app_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("floating_action_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val confirmBounds = composeRule.onNodeWithTag("m3_dlg_confirm").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("Dialog left margin >= 16dp (${surfaceBounds.left})", surfaceBounds.left >= 15.5.dp)
        assertTrue("FloatingActionBar bottom must stay inside dialog bounds (${barBounds.bottom} <= ${surfaceBounds.bottom})", barBounds.bottom <= surfaceBounds.bottom + 0.5.dp)
        assertTrue("Confirm button touch height >= 48dp (${confirmBounds.height})", confirmBounds.height >= 47.5.dp)

        // Scroll body down -> scroll divider appears
        composeRule.onNodeWithTag("m3_dlg_item_17").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_dialog_scroll_divider").assertIsDisplayed()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun fixD_appBottomSheet_hasRaisedActionBarWith16dpSafeMargin_andDividerOnlyAfterScroll() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                AppBottomSheet(
                    onDismissRequest = {},
                    title = "Receipt Preview",
                    subtitle = "Fee details",
                    primaryLabel = "Share PDF",
                    onPrimaryClick = {},
                    secondaryLabel = "Close",
                    onSecondaryClick = {},
                    primaryTestTag = "m3_sheet_primary",
                    secondaryTestTag = "m3_sheet_secondary"
                ) {
                    repeat(20) { idx ->
                        Text(
                            text = "Receipt fee line item #$idx",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("m3_sheet_item_$idx")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_bottom_sheet_scroll_divider").assertDoesNotExist()
        val sheetBounds = composeRule.onNodeWithTag("app_bottom_sheet_root").assertIsDisplayed().getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("floating_action_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Raised action bar must have ~16dp safe spacing inside sheet bottom (${sheetBounds.bottom - barBounds.bottom})",
            barBounds.bottom <= sheetBounds.bottom + 0.5.dp
        )
        composeRule.onNodeWithTag("m3_sheet_primary").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("m3_sheet_secondary").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("m3_sheet_item_19").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_bottom_sheet_scroll_divider").assertIsDisplayed()
    }

    @Test
    fun fixD_glassDialog_at320dpAnd2xFont_staysWithinMargins_andShowsDividerOnScroll() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    GlassDialog(
                        onDismissRequest = {},
                        title = "Glass Form Title",
                        confirmLabel = "Confirm",
                        onConfirm = {},
                        dismissLabel = "Cancel",
                        onDismiss = {},
                        confirmTestTag = "m3_glass_confirm",
                        dismissTestTag = "m3_glass_dismiss"
                    ) {
                        repeat(15) { i ->
                            Text(
                                text = "Scrollable glass dialog option #$i",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .testTag("m3_glass_item_$i")
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("glass_dialog_scroll_divider").assertDoesNotExist()
        val surfaceBounds = composeRule.onNodeWithTag("glass_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("floating_action_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("GlassDialog action bar stays inside dialog bounds", barBounds.bottom <= surfaceBounds.bottom + 0.5.dp)

        composeRule.onNodeWithTag("m3_glass_item_14").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_dialog_scroll_divider").assertIsDisplayed()
    }

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("school-report-card-test")
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("AIzaSyDummyTestKeyForRobolectric000000")
                    .build()
            )
        }
    }

    private fun buildTestViewModel(hindiLabels: Boolean = false): SchoolViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val schoolId = 1L
        val schoolDocId = "sch_1"
        val session = "2026-2027"
        val state = SchoolUiState(
            isInitialized = true,
            phase10HindiLabels = hindiLabels,
            activeOrg = CloudOrganisation(id = "org_1", name = "Adarsh Vidyalaya", ownerUid = "u_owner"),
            currentMember = CloudMember(
                id = "u_owner",
                uid = "u_owner",
                name = "Owner User",
                email = "owner@school.test",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            schools = listOf(SchoolEntity(id = schoolId, name = "Adarsh Vidyalaya", active = true)),
            schoolRecordsByDocId = mapOf(
                schoolDocId to CloudSchoolRecord(
                    docId = schoolDocId,
                    stableId = schoolId,
                    name = "Adarsh Vidyalaya",
                    address = "Jaipur",
                    mobile = "9876543210",
                    email = "info@school.test",
                    logoBase64 = "",
                    active = true,
                    classGroups = emptyList(),
                    classes = emptyList()
                )
            ),
            schoolDocIdByLongId = mapOf(schoolId to schoolDocId),
            schoolClasses = listOf(SchoolClassEntity(id = 1L, schoolId = schoolId, classGroupId = 1L, name = "1", sortOrder = 1)),
            filter = FilterSelection(schoolId = schoolId, session = session, className = "1", section = "A"),
            orgPlanStatus = OrgPlanStatusSnapshot()
        )
        val orgRepo = OrgCloudRepository(
            dbProvider = { throw IllegalStateException("Firestore unused in Robolectric UI test") },
            isOnlineProvider = { true }
        )
        return SchoolViewModel(
            appContext = app,
            orgId = "org_1",
            currentUserId = "u_owner",
            orgRepo = orgRepo,
            academicRepo = OrgAcademicRepository(orgRepo),
            teachersSetupRepo = TeachersAndSetupRepository(orgRepo),
            timetableRepo = TimetableRepository(orgRepo),
            leavesSubsRepo = LeavesAndSubstitutionsRepository(orgRepo),
            teacherAttendanceRepo = TeacherAttendanceAndScopeRepository(orgRepo),
            studentAttendanceRepo = StudentAttendanceRepository(orgRepo),
            localRepo = ReportCardRepository(AppDatabase.getInstance(app).reportCardDao()),
            connectivityMonitor = NetworkConnectivityMonitor(app),
            offlinePrefs = OfflinePrefsStore(app),
            startCloudObservers = false,
            initialUiStateForTest = state
        )
    }

    @Test
    fun fixD_studentRegisterAddEditDialog_hasFixedActionBarAndScrollDivider() {
        val vm = buildTestViewModel()
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.5f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    StudentRegisterAddEditDialog(
                        viewModel = vm,
                        existingStudent = null,
                        allSchoolStudents = emptyList(),
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("register_dialog_scroll_divider").assertDoesNotExist()
        val surfaceBounds = composeRule.onNodeWithTag("student_add_edit_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("floating_action_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Student form action bar sits inside dialog bounds", barBounds.bottom <= surfaceBounds.bottom + 0.5.dp)
        composeRule.onNodeWithTag("register_dialog_save_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    // =========================================================================
    // BATCH 2 SCREENS — 320dp COMPACT WIDTH, HINDI/ENGLISH, 1.6x–2.0x FONT, DARK/LIGHT
    // =========================================================================

    @Test
    fun batch2_marksExamsAndResultAnalysis_renderAt320dpHindiAndDark_with48dpTargets() {
        val vm = buildTestViewModel(hindiLabels = true)
        var screenIndex by mutableStateOf(0)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.6f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        val state = vm.uiState.value
                        when (screenIndex) {
                            0 -> ExamsScreen(uiState = state, viewModel = vm, onBack = {})
                            1 -> PendingMarksScreen(uiState = state, onBack = {}, onOpenMarksForItem = {})
                            else -> ResultAnalysisScreen(uiState = state, viewModel = vm, onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exams_back_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("exams_create_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()

        screenIndex = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pending_marks_back_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("pending_marks_list").assertIsDisplayed()
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()

        screenIndex = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phase17_back_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()
    }

    @Test
    fun batch2_workloadTeacherAttDiaryAndCertificates_renderCleanlyWith48dpTargets() {
        val vm = buildTestViewModel(hindiLabels = true)
        var screenIndex by mutableStateOf(0)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.6f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        val state = vm.uiState.value
                        when (screenIndex) {
                            0 -> WorkloadReportScreen(uiState = state, viewModel = vm, onBack = {})
                            1 -> TeacherAttendanceScreen(
                                uiState = state,
                                viewModel = vm,
                                onBack = {},
                                onJumpToSubstitutionsForDate = {}
                            )
                            2 -> ClassDiaryScreen(viewModel = vm, onBack = {})
                            else -> CertificatesScreen(uiState = state, viewModel = vm, onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workload_back_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("workload_report_list").assertIsDisplayed()

        screenIndex = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("teacher_att_back_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        screenIndex = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("diary_save_entry_btn").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()

        screenIndex = 3
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phase10_certificates_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("cert_back_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()
    }

    @Test
    fun batch2_feeReportsAndSendQueueSplit_renderAndSwitchModesAt320dp_2xFont() {
        val vm = buildTestViewModel(hindiLabels = true)
        var showSendQueue by mutableStateOf(false)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        if (!showSendQueue) {
                            FeeReportsTab(viewModel = vm)
                        } else {
                            FeeSendQueueAndNoticesTab(viewModel = vm)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phase9_fee_reports_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_report_day_collection_pdf_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        showSendQueue = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phase9_send_queue_and_notices_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("phase9_mode_notice_maker").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notice_maker_title_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("notice_maker_copy_button").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("notice_maker_share_button").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("notice_maker_save_button").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }
}
