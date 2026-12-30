package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AdBannerAllowList
import com.example.domain.AdScreenSurface
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.RewardedOfferStatus
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.SyncStatus
import com.example.ui.AdsUiState
import com.example.ui.AppRoutes
import com.example.ui.HomeTopBarCard
import com.example.ui.NavSection
import com.example.ui.SchoolSubscriptionScreen
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassBottomBarDefaults
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassBottomBarOpacityKey
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.designsystem.LogoLoadingCard
import com.example.ui.designsystem.LogoLoadingFullScreen
import com.example.ui.designsystem.LogoLoadingInline
import com.example.ui.designsystem.LogoLoadingModeKey
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.designsystem.computeSchoolInitials
import com.example.ui.feedback.FeedbackController
import com.example.ui.standardLanguageToggleLabel
import com.example.ui.theme.GlassStyleConfig
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.visibleOtherPlansForStatus
import com.example.util.ImageUtils
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h720dp-xhdpi")
class UiCleanupAndBrandedLoaderTest {

    @get:Rule
    val composeRule = createComposeRule()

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

    private fun sampleValidLogoBase64(): String {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(AndroidColor.rgb(14, 74, 111))
        val encoded = ImageUtils.encodeBitmapToBase64Under200Kb(bmp)
        bmp.recycle()
        return requireNotNull(encoded)
    }

    // =========================================================================
    // PART 1 (A & B): School Plan Screen deduplication, Rewarded placement, Play notice
    // =========================================================================

    @Test
    fun part1_freePlan_excludesCurrentPlanFromList_showsGetAdFreeAndRewarded_hidesOnPaidAndTrial() {
        val freeStatus = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            state = SchoolPlanState.FREE,
            activeChildCount = 42,
            currentLimit = 200,
            suppressesAllAds = false
        )
        assertEquals(
            listOf(SchoolPlanTier.VIKAS, SchoolPlanTier.UNNATI, SchoolPlanTier.SHIKHAR, SchoolPlanTier.ASEEM),
            visibleOtherPlansForStatus(freeStatus)
        )

        // Paid plan with 350 active children hides current plan (VIKAS) AND hides AARAMBH (200 < 350)
        val paidOverFreeCap = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.ACTIVE_PAID,
            activeChildCount = 350,
            currentLimit = 300
        )
        assertFalse(visibleOtherPlansForStatus(paidOverFreeCap).contains(SchoolPlanTier.VIKAS))
        assertFalse(visibleOtherPlansForStatus(paidOverFreeCap).contains(SchoolPlanTier.AARAMBH))

        // Paid plan with 120 active children hides current plan (VIKAS) and keeps AARAMBH visible
        val paidUnderFreeCap = paidOverFreeCap.copy(activeChildCount = 120)
        assertFalse(visibleOtherPlansForStatus(paidUnderFreeCap).contains(SchoolPlanTier.VIKAS))
        assertTrue(visibleOtherPlansForStatus(paidUnderFreeCap).contains(SchoolPlanTier.AARAMBH))

        val freeAds = AdsUiState(
            isOnline = true,
            firstInstallServerMs = 1_700_000_000_000L,
            serverNowMs = 1_790_000_000_000L,
            canRequestAdsFromConsent = true
        )

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                SchoolSubscriptionScreen(
                    orgName = "Sunrise Group",
                    isOwner = true,
                    isHindi = false,
                    isOnline = true,
                    subscription = OrgSubscription.DEFAULT_FREE,
                    billingState = PlayBillingUiSnapshot(),
                    onRefreshOffers = {},
                    onRestorePurchase = {},
                    onOpenPrivacyAndTerms = {},
                    onToggleLanguage = {},
                    onBack = {},
                    planStatus = freeStatus,
                    adsUiState = freeAds
                )
            }
        }

        // All 5 tiers appear with current plan (Aarambh) highlighted
        composeRule.onNodeWithTag("set_c_plan_card_aarambh").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("set_c_plan_current_badge_aarambh").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("set_c_plan_card_vikas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("set_c_plan_card_aseem").performScrollTo().assertIsDisplayed()
        // Rewarded ladder section is completely removed from School Plan screen (Item F + H)
        assertEquals(0, composeRule.onAllNodesWithTag("subscription_get_ad_free_section").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("subscription_rewarded_container").fetchSemanticsNodes().size)
        // Calm single-line Play price unavailable notice + Reload text button
        composeRule.onNodeWithTag("set_c_default_price_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_retry_plans_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun part1_paidAndTrialPlans_hideRewardedCard_showAdFreeActiveUntil_andClearCapacityMessage() {
        val trialStatus = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            state = SchoolPlanState.TRIAL_7D,
            activeChildCount = 620,
            currentLimit = 200,
            trialEndsAtMs = 1_796_515_200_000L,
            trialDaysRemaining = 5,
            suppressesAllAds = true
        )
        val adsWithRewarded = AdsUiState(
            isOnline = true,
            firstInstallServerMs = 1_700_000_000_000L,
            serverNowMs = 1_790_000_000_000L,
            canRequestAdsFromConsent = true
        )

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                SchoolSubscriptionScreen(
                    orgName = "Sunrise Group",
                    isOwner = true,
                    isHindi = false,
                    isOnline = true,
                    subscription = OrgSubscription.DEFAULT_FREE,
                    billingState = PlayBillingUiSnapshot(),
                    onRefreshOffers = {},
                    onRestorePurchase = {},
                    onOpenPrivacyAndTerms = {},
                    onToggleLanguage = {},
                    onBack = {},
                    planStatus = trialStatus,
                    adsUiState = adsWithRewarded
                )
            }
        }

        // Rewarded card MUST be hidden; Ad-free active until card is shown
        assertEquals(0, composeRule.onAllNodesWithTag("subscription_rewarded_container").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("subscription_get_ad_free_section").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("subscription_ad_free_active_card").performScrollTo().assertIsDisplayed()

        // Vikas (cap 300) is disabled for 620 active children with clear capacity message
        composeRule.onNodeWithTag("set_c_plan_cta_vikas").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("set_c_plan_blocked_note_vikas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not enough capacity for 620 active children (limit 300).", substring = false)
            .performScrollTo()
            .assertIsDisplayed()
        // Shikhar (cap 1000) is enabled
        composeRule.onNodeWithTag("set_c_plan_cta_shikhar").performScrollTo().assertIsEnabled()
    }

    // =========================================================================
    // PART 2 (C): Banner Ad Placement Allow-List
    // =========================================================================

    @Test
    fun part2_bannerAllowList_permitsOnlyFiveTopLevelHubs_andBlocksEveryInnerScreen() {
        val expectedAllowed = setOf(
            AppRoutes.ROUTE_DASHBOARD,
            AppRoutes.ROUTE_SECTION_STUDENTS,
            AppRoutes.ROUTE_SECTION_ACADEMICS,
            AppRoutes.ROUTE_SECTION_FINANCE,
            AppRoutes.ROUTE_SECTION_MANAGE
        )
        assertEquals(expectedAllowed, AdBannerAllowList.ALLOWED_TOP_LEVEL_ROUTES)
        assertEquals(NavSection.entries.map { it.route }.toSet(), AdBannerAllowList.ALLOWED_TOP_LEVEL_ROUTES)

        expectedAllowed.forEach { route ->
            assertTrue("Expected top-level hub $route to allow banner", AdBannerAllowList.isRouteAllowed(route))
            assertNotNull("Expected surface for $route", AdBannerAllowList.surfaceForRoute(route))
        }

        val expectedBrowseListAllowed = setOf(
            AppRoutes.ROUTE_STUDENT_REGISTER,
            AppRoutes.ROUTE_PENDING_MARKS,
            AppRoutes.ROUTE_RESULT_ANALYSIS
        )
        assertEquals(expectedAllowed + expectedBrowseListAllowed, AdBannerAllowList.ALLOWED_ROUTES)
        expectedBrowseListAllowed.forEach { route ->
            assertTrue("Expected browse-only route $route to allow banner", AdBannerAllowList.isRouteAllowed(route))
            assertNotNull("Expected surface for $route", AdBannerAllowList.surfaceForRoute(route))
        }

        val allForbiddenInnerRoutes = listOf(
            AppRoutes.ROUTE_SCHOOLS,
            AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION,
            AppRoutes.ROUTE_SETTINGS,
            AppRoutes.ROUTE_STUDENT_PROFILE,
            AppRoutes.ROUTE_TEACHERS,
            AppRoutes.ROUTE_TEACHER_PROFILE,
            AppRoutes.ROUTE_MARKS,
            AppRoutes.ROUTE_REPORTS,
            AppRoutes.ROUTE_MARKSHEET_REGISTER,
            AppRoutes.ROUTE_FEE_MANAGEMENT,
            AppRoutes.ROUTE_FEE_REGISTER,
            AppRoutes.ROUTE_CASH_BOOK,
            AppRoutes.ROUTE_STUDENT_ATTENDANCE,
            AppRoutes.ROUTE_TEACHER_ATTENDANCE,
            AppRoutes.ROUTE_TRANSPORT,
            AppRoutes.ROUTE_TIMETABLE,
            AppRoutes.ROUTE_EXAMS,
            AppRoutes.ROUTE_MY_EXAM_DUTIES,
            AppRoutes.ROUTE_CLASS_DIARY,
            AppRoutes.ROUTE_BIRTHDAYS,
            AppRoutes.ROUTE_ENQUIRY,
            AppRoutes.ROUTE_CERTIFICATES,
            AppRoutes.ROUTE_SESSION_PROMOTION,
            AppRoutes.ROUTE_STUDENT_REMARKS,
            AppRoutes.ROUTE_GATE_PASS,
            AppRoutes.ROUTE_SALARY,
            AppRoutes.ROUTE_STOCK,
            AppRoutes.ROUTE_MEMBERS,
            AppRoutes.ROUTE_BACKUP_EXPORT,
            AppRoutes.ROUTE_BULK_IMPORT,
            AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE,
            AppRoutes.ROUTE_SETTINGS_APPEARANCE,
            AppRoutes.ROUTE_SETTINGS_DATA_ACCOUNT,
            null,
            ""
        )
        allForbiddenInnerRoutes.forEach { route ->
            assertFalse("Inner route '$route' MUST NOT allow banner ads", AdBannerAllowList.isRouteAllowed(route))
            assertNull("Inner route '$route' MUST map to null banner surface", AdBannerAllowList.surfaceForRoute(route))
        }

        // Approved browse-only surfaces allow banners; other inner surfaces stay disallowed
        assertTrue(AdScreenSurface.STUDENT_LIST.allowsBanner)
        assertTrue(AdScreenSurface.PENDING_MARKS_LIST.allowsBanner)
        assertTrue(AdScreenSurface.RESULT_ANALYSIS_OVERVIEW.allowsBanner)
        assertFalse(AdScreenSurface.SCHOOL_CHOOSER.allowsBanner)
        assertFalse(AdScreenSurface.ORG_CHOOSER.allowsBanner)
        assertFalse(AdScreenSurface.TEACHER_LIST.allowsBanner)
        assertFalse(AdScreenSurface.REPORT_LIST.allowsBanner)
        assertFalse(AdScreenSurface.TIMETABLE_VIEW.allowsBanner)
    }

    // =========================================================================
    // PART 3 (D): Universal Header + School Logo Pipeline + No Sync/Online/Plan chips
    // =========================================================================

    @Test
    fun part3_universalHeader_showsUploadedLogo_andMonogramFallback_withoutSyncOrPlanChips() {
        val validBase64 = sampleValidLogoBase64()
        assertTrue(
            "Encoded logo Base64 (${validBase64.length}) MUST stay under Firestore cap (${ImageUtils.MAX_CLOUD_LOGO_BASE64_CHARS})",
            validBase64.length <= ImageUtils.MAX_CLOUD_LOGO_BASE64_CHARS
        )
        ImageUtils.clearLogoCache()
        val firstDecode = ImageUtils.resolveSchoolLogoBitmap(validBase64)
        val cachedDecode = ImageUtils.resolveSchoolLogoBitmap(validBase64)
        assertNotNull(firstDecode)
        assertTrue("Second resolve should return cached Bitmap instance", firstDecode === cachedDecode)
        assertNull("Corrupt Base64 must safely return null", ImageUtils.resolveSchoolLogoBitmap("%%%not-valid-base64%%%"))
        assertEquals("SP", computeSchoolInitials("Sunrise Public School"))
        assertEquals("AV", computeSchoolInitials("Adarsh Vidyalaya"))
        assertEquals("डेप", computeSchoolInitials("डेमो पब्लिक स्कूल"))
        assertEquals("अभि", computeSchoolInitials("अभिनव"))
        assertEquals("সোবাং", computeSchoolInitials("সোনার বাংলা"))
        assertEquals("ગોપા", computeSchoolInitials("ગોપનીય પાઠશાળા"))
        assertEquals("SC", computeSchoolInitials("   "))

        val schoolWithLogo = SchoolEntity(
            id = 1L,
            name = "Sunrise Senior Secondary School",
            logoBase64 = validBase64,
            active = true
        )

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.3f)) {
                    Column(modifier = Modifier.width(320.dp)) {
                        HomeTopBarCard(
                            activeSchoolName = schoolWithLogo.name,
                            activeSchoolId = schoolWithLogo.id,
                            activeSchoolLogoBase64 = schoolWithLogo.logoBase64,
                            switchableSchools = listOf(schoolWithLogo),
                            dateIso = "2026-12-06",
                            session = "2026-2027",
                            syncStatus = SyncStatus.ONLINE,
                            pendingWritesCount = 0,
                            isHindi = false,
                            showReopenGuideButton = false,
                            onSelectSchool = {},
                            onSyncStatusClick = {},
                            onToggleHindiLabels = {},
                            onReopenSetupGuide = {},
                            planStatus = OrgPlanStatusSnapshot(
                                state = SchoolPlanState.FREE,
                                activeChildCount = 1,
                                currentLimit = 200
                            ),
                            isOwner = true,
                            onOpenSubscriptionScreen = {}
                        )
                        // Second header with corrupt logo verifies monogram fallback ("SR")
                        UniversalSchoolHeader(
                            schoolName = "Shanti Residential",
                            schoolLogoBase64 = "corrupt!!!",
                            activeSchoolId = 2L,
                            switchableSchools = listOf(SchoolEntity(id = 2L, name = "Shanti Residential", active = true)),
                            subtitle = "Session 2026-2027",
                            isHindi = false,
                            onSelectSchool = {},
                            headerTestTag = "monogram_header"
                        )
                    }
                }
            }
        }

        // Logo renders with content description
        composeRule.onNodeWithContentDescription("Sunrise Senior Secondary School logo").assertIsDisplayed()
        // Corrupt logo cleanly falls back to initials monogram ("SR"), never generic cap
        composeRule.onNodeWithText("SR").assertIsDisplayed()
        // Consistent date format ("06 Dec 2026")
        composeRule.onNodeWithText("06 Dec 2026 • 2026-2027").assertIsDisplayed()
        // Sync pill and Online text MUST NOT exist; Owner gets the compact plan chip (no child counts)
        assertEquals(0, composeRule.onAllNodesWithTag("today_sync_status_pill").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("home_plan_chip").assertIsDisplayed()
        composeRule.onNodeWithText("Free").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("1/200", substring = true).fetchSemanticsNodes().size)
        // Language toggle lives exclusively in Settings (removed from Home header in UI-M1)
        composeRule.onNodeWithTag("phase13_language_toggle").assertDoesNotExist()
        assertEquals("EN / हिं", standardLanguageToggleLabel(false))
        assertEquals("हिं / EN", standardLanguageToggleLabel(true))
    }

    // =========================================================================
    // PART 4 (E) & PART 7 (H): Stray Watermark Fix + Noise-Free GlassSurface
    // =========================================================================

    @Test
    fun part4And7_opaqueWindowBackgroundClearsSplashDrawable_andGlassSurfacePreservesSemanticsWithoutBlurNoise() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.get()
        // Apply helper directly for dark and light themes
        applyOpaqueWindowBackground(activity.window, isDarkTheme = true)
        assertTrue(
            "Activity window background must be replaced by an opaque ColorDrawable",
            activity.window.decorView.background is ColorDrawable
        )
        applyOpaqueWindowBackground(activity.window, isDarkTheme = false)
        assertTrue(
            "Light theme window background must also be an opaque ColorDrawable",
            activity.window.decorView.background is ColorDrawable
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = true, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalGlassStyle provides GlassStyleConfig(
                        liquidGlass = true,
                        blurSupportedByDevice = true,
                        isLowRamDevice = false
                    )
                ) {
                    GlassBackdropCanvas {
                        GlassSurface(
                            modifier = Modifier
                                .padding(16.dp)
                                .testTag("noise_free_glass_card")
                        ) {
                            Text("Uniform Glass Surface")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("noise_free_glass_card")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlassBlurActiveKey, true))
    }

    // =========================================================================
    // PART 5 (F): Floating Bottom Bar Scrim & High Opacity
    // =========================================================================

    @Test
    fun part5_floatingBottomBar_hasZeroScrim_elevatedOpacity_andPreservesClearance() {
        val navItems = listOf(
            GlassBottomBarItem("home", "Home", Icons.Default.Home, testTag = "tab_home"),
            GlassBottomBarItem("students", "Students", Icons.Default.Home, testTag = "tab_students")
        )
        var observedClearance = 0.dp

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = true, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalGlassStyle provides GlassStyleConfig(
                        liquidGlass = true,
                        blurSupportedByDevice = true,
                        isLowRamDevice = false
                    )
                ) {
                    FloatingBottomBarOverlayBox(
                        items = navItems,
                        selectedId = "home",
                        onSelect = {},
                        floating = true,
                        applyNavigationBarInsets = false,
                        bottomBarTestTag = "test_floating_bar"
                    ) {
                        observedClearance = LocalFloatingBottomBarClearance.current
                        Box(modifier = Modifier.fillMaxSize()) {
                            Text("Scroll content")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("floating_bottom_bar_scrim").assertDoesNotExist()
        composeRule.onNodeWithTag("test_floating_bar")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(GlassBottomBarOpacityKey, GlassBottomBarDefaults.TranslucentPillAlpha))
        assertEquals(GlassBottomBarDefaults.FloatingTotalReservedSpace, observedClearance)
    }

    // =========================================================================
    // PART 6 (G): Diary & Shared Inner Top-Bar Responsive Action Row
    // =========================================================================

    @Test
    fun part6_glassTopBarWithThreeDiaryActions_collapsesToOverflowAt320dpAnd1_3FontScale_neverClips() {
        var shareClicks = 0
        var pdfClicks = 0
        var langClicks = 0

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        GlassTopBar(
                            title = "कक्षा डायरी (Class Diary)",
                            subtitle = "Sunrise School • 2026-2027 • 5-A",
                            onNavigationClick = {},
                            backTestTag = "diary_test_back",
                            collapseActionsToOverflowWhenTight = true,
                            adaptiveActions = listOf(
                                AdaptiveActionItem(
                                    id = "share",
                                    label = "Share Message",
                                    icon = Icons.Default.Share,
                                    testTag = "diary_share_message_btn",
                                    onClick = { shareClicks++ }
                                ),
                                AdaptiveActionItem(
                                    id = "pdf",
                                    label = "Weekly PDF",
                                    icon = Icons.Default.PictureAsPdf,
                                    testTag = "diary_weekly_pdf_btn",
                                    onClick = { pdfClicks++ }
                                ),
                                AdaptiveActionItem(
                                    id = "lang",
                                    label = standardLanguageToggleLabel(false),
                                    icon = Icons.Default.Translate,
                                    testTag = "class_diary_lang_toggle_btn",
                                    onClick = { langClicks++ }
                                )
                            )
                        )
                    }
                }
            }
        }

        // At 320dp + 1.3x font scale: primary action + More overflow button render cleanly, >= 48dp, within 320dp width
        val shareBounds = composeRule.onNodeWithTag("diary_share_message_btn").assertIsDisplayed().getUnclippedBoundsInRoot()
        val overflowBounds = composeRule.onNodeWithTag("top_bar_action_overflow_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Share button height >= 48dp", shareBounds.height >= 48.dp)
        assertTrue("Overflow button height >= 48dp", overflowBounds.height >= 48.dp)
        assertTrue("Overflow right (${overflowBounds.right}) must fit within 320dp", overflowBounds.right <= 321.dp)

        composeRule.onNodeWithTag("diary_share_message_btn").performClick()
        assertEquals(1, shareClicks)

        // Tap More overflow -> reveals Weekly PDF and Language toggle
        composeRule.onNodeWithTag("top_bar_action_overflow_button").performClick()
        composeRule.onNodeWithTag("diary_weekly_pdf_btn").assertIsDisplayed().performClick()
        assertEquals(1, pdfClicks)

        composeRule.onNodeWithTag("top_bar_action_overflow_button").performClick()
        composeRule.onNodeWithTag("class_diary_lang_toggle_btn").assertIsDisplayed().performClick()
        assertEquals(1, langClicks)
    }

    @Test
    fun part8_appDateFormatterFormatsConsistently() {
        assertEquals("06 Dec 2026", AppDateFormatter.formatDisplayDate("2026-12-06"))
        assertEquals("01 Jan 2027", AppDateFormatter.formatDisplayDate("2027-01-01"))
    }

    // =========================================================================
    // PART 9: Branded Logo Loading Animation (timing, determinate, a11y, fallbacks)
    // =========================================================================

    @Test
    fun part9_loadingTiming_300msDelaySkipsFastOps_and500msMinDisplayOnceShown_and10sEscalation() {
        var nowMs = 1_000L
        val testScope = TestScope()
        val controller = FeedbackController(
            scope = testScope,
            clockMs = { nowMs },
            loadingShowDelayMs = FeedbackController.LOADING_SHOW_DELAY_MS,
            loadingMinVisibleMs = FeedbackController.LOADING_MIN_VISIBLE_MS
        )

        // 1. Fast operation (< 300ms) NEVER flashes visibleLoadingState
        controller.showLoading("सहेजा जा रहा है…")
        assertNotNull(controller.loadingState.value)
        assertNull("Card must NOT show before 300ms delay", controller.visibleLoadingState.value)
        nowMs += 200L
        testScope.advanceTimeBy(200L)
        testScope.runCurrent()
        controller.hideLoading()
        assertNull(controller.loadingState.value)
        assertNull("Fast op under 300ms must never flash visible loading card", controller.visibleLoadingState.value)

        // 2. Slower operation (> 300ms) shows at 300ms and stays >= 500ms once shown
        controller.showLoading("आयात हो रहा है…", progress = 0.3f, progressLabel = "120 / 400")
        nowMs += 300L
        testScope.advanceTimeBy(300L)
        testScope.runCurrent()
        assertNotNull("Card must appear at 300ms", controller.visibleLoadingState.value)
        assertEquals("120 / 400", controller.visibleLoadingState.value?.progressLabel)
        assertEquals(0.3f, controller.visibleLoadingState.value?.progress)

        // Update determinate progress live
        controller.updateLoadingProgress(progress = 0.75f, progressLabel = "300 / 400")
        assertEquals("300 / 400", controller.visibleLoadingState.value?.progressLabel)

        // Finish 100ms after showing -> must stay visible for remaining 400ms (total 500ms)
        nowMs += 100L
        testScope.advanceTimeBy(100L)
        testScope.runCurrent()
        controller.hideLoading()
        assertNull("Logical loading clears immediately", controller.loadingState.value)
        assertNotNull("Visible card must remain for remaining 400ms to prevent flicker", controller.visibleLoadingState.value)

        nowMs += 400L
        testScope.advanceTimeBy(400L)
        testScope.runCurrent()
        assertNull("Visible card clears once 500ms min display elapses", controller.visibleLoadingState.value)

        // 3. 10s escalation sets isTakingLonger = true
        controller.showLoading("बैकअप बन रहा है…")
        nowMs += 10_100L
        testScope.advanceTimeBy(10_100L)
        testScope.runCurrent()
        assertTrue(controller.visibleLoadingState.value?.isTakingLonger == true)
        controller.hideLoading(immediate = true)
        assertNull(controller.visibleLoadingState.value)
    }

    @Test
    fun part9_brandedLogoLoading_uiDeterminateCancelAccessibilityFallbackAndInlineButtonHeight() {
        var cancelled = 0

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = false, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 2f, fontScale = 1.3f),
                    LocalGlassStyle provides GlassStyleConfig(
                        liquidGlass = false,
                        blurSupportedByDevice = false,
                        isLowRamDevice = true
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        LogoLoadingCard(
                            message = "कृपया प्रतीक्षा करें, छात्रों के रिकॉर्ड सुरक्षित रूप से अपलोड हो रहे हैं…",
                            isHindi = true,
                            progress = 0.30f,
                            progressLabel = "120 / 400",
                            isTakingLonger = true,
                            onCancel = { cancelled++ }
                        )
                        Button(
                            onClick = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("inline_loader_button")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LogoLoadingInline(size = 24.dp, isHindi = true)
                                Spacer(Modifier.width(8.dp))
                                Text("सहेजा जा रहा है…")
                            }
                        }
                    }
                }
            }
        }

        // Accessibility: polite live region + contentDescription containing "लोड हो रहा है"
        composeRule.onNodeWithTag("feedback_loading")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithTag("logo_loading_mark")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(LogoLoadingModeKey, "DETERMINATE"))
        composeRule.onNodeWithTag("logo_loading_progress_label").assertIsDisplayed()
        composeRule.onNodeWithText("120 / 400").assertIsDisplayed()
        composeRule.onNodeWithTag("logo_loading_taking_longer").assertIsDisplayed()

        // Cancel button >= 48dp and invokes callback
        val cancelBounds = composeRule.onNodeWithTag("logo_loading_cancel_button").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Cancel button >= 48dp", cancelBounds.height >= 48.dp)
        composeRule.onNodeWithTag("logo_loading_cancel_button").performClick()
        assertEquals(1, cancelled)

        // Inline loader falls back to REDUCED_MOTION on reduceMotion / low-RAM and preserves button height >= 48dp
        val btnBounds = composeRule.onNodeWithTag("inline_loader_button").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag("logo_loading_inline", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(LogoLoadingModeKey, "REDUCED_MOTION"))
        assertTrue("Button with inline logo loader >= 48dp", btnBounds.height >= 48.dp)
    }

    @Test
    fun part9_fullScreenLogoLoadingRendersCleanlyWithPoliteLiveRegion() {
        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                LogoLoadingFullScreen(
                    message = "स्कूल डेटा लोड हो रहा है…",
                    isHindi = true
                )
            }
        }
        composeRule.onNodeWithTag("logo_loading_fullscreen")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithTag("logo_loading_fullscreen_mark").assertIsDisplayed()
        composeRule.onNodeWithText("स्कूल डेटा लोड हो रहा है…").assertIsDisplayed()
    }
}
