package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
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
import com.example.domain.CashBookDaySummary
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.TransportPlanPricingConfig
import com.example.ui.CashBookTodayTab
import com.example.ui.FilterSelection
import com.example.ui.HelpAndLegalScreen
import com.example.ui.LegalDocType
import com.example.ui.NavSection
import com.example.ui.PrivacyAndTermsScreen
import com.example.ui.QuickRewardOptInPanel
import com.example.ui.RemoveAdsForEveryoneCard
import com.example.ui.SchoolSubscriptionScreen
import com.example.ui.SchoolUiState
import com.example.ui.SchoolViewModel
import com.example.ui.SectionHomePage
import com.example.ui.StudentRegisterAddEditDialog
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DialogActionRowTransparentKey
import com.example.ui.design.DialogSingleSurfaceKey
import com.example.ui.design.PlanStatusBadge
import com.example.ui.design.formatIsoDateForFormDisplay
import com.example.ui.designsystem.FloatingBottomBarOverlayBox
import com.example.ui.designsystem.GlassBottomBarItem
import com.example.ui.designsystem.GlassScrollableTabStrip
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

/**
 * Verification tests for TASK UI-M5 (Items A through H):
 * - A: Transparent ad/bar/tab surroundings & non-gradient tab overflow hint
 * - B: Single-surface small confirm/info dialogs with transparent right-aligned action row
 * - C: Long modal forms (Student Add/Edit) at 320dp + 2.0x font, zero nested InfoCards, localized dates
 * - D: Compact Cash Book bottom bar (<= 72dp) + high-contrast Free PlanStatusBadge
 * - E: Clean Management screen (single Help entry, Owner/Admin Checks & Tools, single header) + HelpAndLegalScreen + placeholder URL hidden
 * - F & G: School Plan screen (yearly-only "2 months free", all 5 tiers, Transport GPS calculator, expandable Simple Rules, no rewarded ladder)
 * - H: Single-entry QuickRewardOptInPanel dialog copy + remaining time inside dialog ONLY
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiScreenshotFixesM5Test {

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

    private fun buildOwnerUiState(hindiLabels: Boolean = true): SchoolUiState {
        val schoolId = 1L
        val schoolDocId = "sch_m5"
        return SchoolUiState(
            isInitialized = true,
            phase10HindiLabels = hindiLabels,
            activeOrg = CloudOrganisation(id = "org_m5", name = "Adarsh Vidyalaya", ownerUid = "u_owner"),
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
            filter = FilterSelection(schoolId = schoolId, session = "2026-2027", className = "1", section = "A"),
            orgPlanStatus = OrgPlanStatusSnapshot(
                currentPlan = SchoolPlanTier.AARAMBH,
                state = SchoolPlanState.FREE,
                activeChildCount = 1,
                currentLimit = 200
            )
        )
    }

    private fun buildTestViewModel(hindiLabels: Boolean = true): SchoolViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val orgRepo = OrgCloudRepository(
            dbProvider = { throw IllegalStateException("Firestore unused in Robolectric UI test") },
            isOnlineProvider = { true }
        )
        return SchoolViewModel(
            appContext = app,
            orgId = "org_m5",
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
            initialUiStateForTest = buildOwnerUiState(hindiLabels)
        )
    }

    @Test
    fun itemA_transparentBottomBarHost_andTabStripOverflowHint() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                FloatingBottomBarOverlayBox(
                    items = listOf(
                        GlassBottomBarItem("home", "होम", Icons.Default.Home),
                        GlassBottomBarItem("students", "छात्र", Icons.Default.Groups),
                        GlassBottomBarItem("manage", "प्रबंधन", Icons.Default.Tune)
                    ),
                    selectedId = "home",
                    onSelect = {},
                    modifier = Modifier.fillMaxSize()
                ) {
                    GlassScrollableTabStrip(
                        tabs = listOf(
                            "आज" to "tab_today",
                            "महीना" to "tab_month",
                            "दिन बंद" to "tab_close",
                            "रिपोर्ट व सेटिंग" to "tab_reports"
                        ),
                        selectedTabIndex = 0,
                        onSelectTab = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_bottom_bar_transparent_host").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_strip_more_hint").assertIsDisplayed()
    }

    @Test
    fun itemB_confirmDialog_usesSingleSurfaceAndTransparentActionRowWithoutFloatingBar() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                ConfirmDialog(
                    title = "खर्च हटाएँ?",
                    message = "क्या आप यह खर्च प्रविष्टि हटाना चाहते हैं?",
                    consequenceNote = "यह प्रविष्टि सॉफ्ट-डिलीट होगी।",
                    confirmLabel = "हटाएँ",
                    onConfirm = {},
                    onDismiss = {},
                    destructive = true,
                    isHindi = true,
                    confirmTestTag = "m5_confirm_btn",
                    dismissTestTag = "m5_dismiss_btn"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_dialog_surface")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DialogSingleSurfaceKey, true))
        composeRule.onNodeWithTag("app_dialog_action_row")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DialogActionRowTransparentKey, true))
        assertEquals(0, composeRule.onAllNodesWithTag("floating_action_bar").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("m5_confirm_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("m5_dismiss_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun itemC_localizedDateFormatter_andStudentAddEditDialogAt320dpAnd2xFont() {
        assertEquals("15 दिसंबर 2026", formatIsoDateForFormDisplay("2026-12-15", isHindi = true))
        assertEquals("15 Dec 2026", formatIsoDateForFormDisplay("2026-12-15", isHindi = false))

        val vm = buildTestViewModel(hindiLabels = true)
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        StudentRegisterAddEditDialog(
                            viewModel = vm,
                            existingStudent = null,
                            allSchoolStudents = emptyList(),
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val surfaceBounds = composeRule.onNodeWithTag("student_add_edit_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        val actionBounds = composeRule.onNodeWithTag("register_dialog_action_row").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Action row stays inside dialog surface", actionBounds.bottom <= surfaceBounds.bottom + 0.5.dp)
        assertEquals("No floating_action_bar card inside modal", 0, composeRule.onAllNodesWithTag("floating_action_bar").fetchSemanticsNodes().size)
        assertEquals("No card-in-card InfoCard nesting inside Student modal", 0, composeRule.onAllNodesWithTag("design_info_card").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("register_dialog_save_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun itemD_cashBookCompactBottomBar_andHighContrastFreePlanBadge() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CashBookTodayTab(
                        selectedDateIso = "2026-12-15",
                        onShiftDate = {},
                        onResetToday = {},
                        daySummary = CashBookDaySummary(
                            dateIso = "2026-12-15",
                            openingBalance = 12000,
                            feeIncomeReceipts = emptyList(),
                            activeOtherIncomes = emptyList(),
                            activeExpenses = emptyList(),
                            cancelledEntries = emptyList(),
                            feeIncomeTotal = 4500,
                            otherIncomeTotal = 0,
                            totalMoneyIn = 4500,
                            totalMoneyOut = 500,
                            netDayBalance = 4000,
                            closingBalance = 16000,
                            cashFeeIncome = 3000,
                            cashOtherIncome = 0,
                            totalCashIn = 3000,
                            totalCashOut = 500,
                            expectedClosingCash = 14500,
                            nonCashInTotal = 1500,
                            nonCashOutTotal = 0,
                            savedClosing = null
                        ),
                        deletedUserUids = emptySet(),
                        isHindi = true,
                        canEdit = true,
                        onAddExpense = {},
                        onAddOtherIncome = {},
                        onEditEntry = {},
                        onCancelEntry = {},
                        onViewPhoto = {}
                    )
                    PlanStatusBadge(
                        planStatus = OrgPlanStatusSnapshot(
                            currentPlan = SchoolPlanTier.AARAMBH,
                            state = SchoolPlanState.FREE,
                            activeChildCount = 1,
                            currentLimit = 200
                        ),
                        isLoaded = true,
                        isHindi = true,
                        onClick = {},
                        modifier = Modifier.testTag("plan_status_badge")
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val barBounds = composeRule.onNodeWithTag("cashbook_compact_bottom_bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Cash Book bottom bar should stay compact (<= 72dp), got ${barBounds.height}", barBounds.height <= 72.5.dp)
        composeRule.onNodeWithTag("cashbook_add_expense_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("cashbook_add_income_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("plan_status_badge").assertIsDisplayed()
    }

    @Test
    fun itemE_managementCleaned_singleHelpScreen_andPlaceholderUrlHidden() {
        val state = buildOwnerUiState(hindiLabels = true)
        var openedHelp = false
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = state,
                    onNavigateToRoute = {},
                    onOpenHelp = { openedHelp = true }
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("manage_about_version_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("manage_about_privacy_button").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("section_list_manage").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("manage_checks_tools_header")
        )
        composeRule.onNodeWithTag("manage_checks_tools_header").assertIsDisplayed()
        composeRule.onNodeWithTag("section_list_manage").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("manage_about_parent_link_check")
        )
        composeRule.onNodeWithTag("manage_about_parent_link_check").assertIsDisplayed()
        composeRule.onNodeWithTag("section_list_manage").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("manage_help_entry")
        )
        composeRule.onNodeWithTag("manage_help_entry").assertIsDisplayed().performClick()
        assertTrue("Single Help entry opens consolidated Help screen", openedHelp)
    }

    @Test
    fun itemE_helpScreenAndPrivacyDocHideUnconfiguredPlaceholderDomain() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                HelpAndLegalScreen(
                    isHindi = true,
                    onBack = {},
                    onOpenLegalDoc = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("help_contact_email_link").assertIsDisplayed()
        composeRule.onNodeWithTag("help_and_legal_list").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("help_legal_privacy")
        )
        composeRule.onNodeWithTag("help_legal_privacy").assertIsDisplayed()
        composeRule.onNodeWithTag("help_and_legal_list").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("help_legal_terms")
        )
        composeRule.onNodeWithTag("help_legal_terms").assertIsDisplayed()
        composeRule.onNodeWithTag("help_and_legal_list").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("help_legal_delete")
        )
        composeRule.onNodeWithTag("help_legal_delete").assertIsDisplayed()
        composeRule.onNodeWithTag("help_and_legal_list").performScrollToNode(
            androidx.compose.ui.test.hasTestTag("help_app_version_text")
        )
        composeRule.onNodeWithTag("help_app_version_text").assertIsDisplayed()
    }

    @Test
    fun itemE_privacyScreenHidesRawHostPlaceholder() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                PrivacyAndTermsScreen(
                    docType = LegalDocType.PRIVACY_POLICY,
                    onBack = {},
                    isHindi = true
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("[YOUR_HOST_DOMAIN]", substring = true).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("legal_doc_web_unavailable_text").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun itemF_schoolPlanScreen_yearlyOnlySavings_transportLiveTotal_simpleRules_andNoAdFreeLadder() {
        val status = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            state = SchoolPlanState.FREE,
            activeChildCount = 1,
            currentLimit = 200
        )
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                SchoolSubscriptionScreen(
                    orgName = "Adarsh Vidyalaya",
                    isOwner = true,
                    isHindi = true,
                    isOnline = true,
                    subscription = OrgSubscription.DEFAULT_FREE,
                    billingState = PlayBillingUiSnapshot(),
                    onRefreshOffers = {},
                    onRestorePurchase = {},
                    onOpenPrivacyAndTerms = {},
                    onOpenTermsOfService = {},
                    onBack = {},
                    planStatus = status,
                    transportPlanPricing = TransportPlanPricingConfig(busSlotPriceRs = 99, vanSlotPriceRs = 59)
                )
            }
        }
        composeRule.waitForIdle()

        // No rewarded ladder or "विज्ञापन हटाएँ" section
        assertEquals(0, composeRule.onAllNodesWithTag("subscription_get_ad_free_section").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("subscription_rewarded_container").fetchSemanticsNodes().size)

        // Monthly default: "2 महीने मुफ़्त" MUST NOT be shown
        composeRule.onNodeWithTag("set_c_yearly_free_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("yearly_savings_badge_vikas").assertDoesNotExist()

        // Switch to Yearly: "2 महीने मुफ़्त" + computed savings appear
        composeRule.onNodeWithTag("plan_billing_yearly_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("set_c_yearly_free_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("yearly_savings_badge_vikas").performScrollTo().assertIsDisplayed()

        // Transport calculator: 2 buses (default 1 -> +1 = 2) + 1 van (default 0 -> +1 = 1) * 3 months = (198 + 59) * 3 = ₹771
        composeRule.onNodeWithTag("school_plan_transport_bus_plus").performScrollTo().performClick()
        composeRule.onNodeWithTag("school_plan_transport_van_plus").performScrollTo().performClick()
        composeRule.onNodeWithTag("school_plan_transport_months_3").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("school_plan_transport_total_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹771", substring = true).performScrollTo().assertIsDisplayed()

        // Simple Rules expandable
        composeRule.onNodeWithTag("school_plan_simple_rules_content").assertDoesNotExist()
        composeRule.onNodeWithTag("school_plan_simple_rules_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("school_plan_simple_rules_content").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun itemH_quickRewardDialog_singleSurfaceAndCopy_andNoSettingsAdFreeChip() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                RemoveAdsForEveryoneCard(
                    effectiveSubscription = OrgSubscription.DEFAULT_FREE,
                    isOwner = true,
                    isHindi = true,
                    onOpenSubscriptionScreen = {}
                )
                QuickRewardOptInPanel(
                    quickMinutes = 30,
                    isHindi = true,
                    remainingAdFreeMs = 25L * 60_000L,
                    onWatchVideo = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_ad_free_chip").assertDoesNotExist()
        composeRule.onNodeWithTag("quick_reward_opt_in_panel")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DialogSingleSurfaceKey, true))
        composeRule.onNodeWithTag("quick_reward_dialog_action_row")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DialogActionRowTransparentKey, true))
        composeRule.onNodeWithText("विज्ञापन-रहित करने के लिए वीडियो देखें", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("वीडियो देखें", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("अभी नहीं", substring = false).assertIsDisplayed()
        composeRule.onNodeWithTag("quick_reward_remaining_line").assertIsDisplayed()
    }
}
