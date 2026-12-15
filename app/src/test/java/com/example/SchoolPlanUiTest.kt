package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.TimetableRepository
import com.example.domain.BillingCycleOption
import com.example.domain.BulkImportLimitEvaluation
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.PlayBillingUiSnapshot
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.ui.BulkImportPlanLimitPreviewBanner
import com.example.ui.DashboardScreen
import com.example.ui.FilterSelection
import com.example.ui.InMemoryHomePrefsStore
import com.example.ui.LocalHomePrefsStore
import com.example.ui.SchoolSubscriptionScreen
import com.example.ui.SchoolUiState
import com.example.ui.SchoolViewModel
import com.example.ui.StudentRegisterAddEditDialog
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class SchoolPlanUiTest {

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

    private fun buildUiState(
        role: OrgRole = OrgRole.OWNER,
        isHindi: Boolean = false,
        planStatus: OrgPlanStatusSnapshot = OrgPlanStatusSnapshot()
    ): SchoolUiState {
        val schoolId = 1L
        val schoolDocId = "sch_1"
        val session = "2026-2027"
        return SchoolUiState(
            isInitialized = true,
            phase10HindiLabels = isHindi,
            activeOrg = CloudOrganisation(id = "org_1", name = "Adarsh Vidyalaya", ownerUid = "u_owner"),
            currentMember = CloudMember(
                id = if (role == OrgRole.OWNER) "u_owner" else "u_teacher",
                uid = if (role == OrgRole.OWNER) "u_owner" else "u_teacher",
                name = if (role == OrgRole.OWNER) "Owner User" else "Teacher User",
                email = "user@school.test",
                role = role.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(role).toFirestoreMap()
            ),
            schools = listOf(SchoolEntity(id = schoolId, name = "Adarsh Vidyalaya", active = true)),
            schoolRecordsByDocId = mapOf(
                schoolDocId to CloudSchoolRecord(
                    docId = schoolDocId,
                    stableId = schoolId,
                    name = "Adarsh Vidyalaya",
                    address = "Lucknow",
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
            allStudents = listOf(
                StudentEntity(
                    id = 10L,
                    schoolId = schoolId,
                    session = session,
                    admNo = "A-01",
                    name = "Rohan Sharma",
                    fatherName = "Mohan Sharma",
                    motherName = "Seema Sharma",
                    dob = "2016-04-12",
                    mobile = "9876543210",
                    address = "Lucknow",
                    className = "1",
                    section = "A",
                    rollNo = 1
                )
            ),
            filter = FilterSelection(schoolId = schoolId, session = session, className = "1", section = "A"),
            orgPlanStatus = planStatus
        )
    }

    private fun buildViewModel(state: SchoolUiState): SchoolViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val orgRepo = OrgCloudRepository(
            dbProvider = { throw IllegalStateException("Firestore unused in Robolectric UI test") },
            isOnlineProvider = { true }
        )
        return SchoolViewModel(
            appContext = app,
            orgId = "org_1",
            currentUserId = state.currentMember?.uid ?: "u_owner",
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
    fun schoolPlansScreen_320dp_font1_3_showsAll5SetCTiersYearlyToggleNeverShows3000() {
        var selectedTier: SchoolPlanTier? = null
        var selectedCycle: BillingCycleOption? = null
        var refreshCountClicked = false

        val planStatus = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            recommendedPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.FREE,
            activeChildCount = 190,
            currentLimit = 200,
            isUnlimitedDisplay = false,
            usageFraction = 0.95f,
            isApproachingLimit = true,
            isOverLimit = false,
            suppressesAllAds = false
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = base.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        SchoolSubscriptionScreen(
                            orgName = "Adarsh Vidyalaya",
                            isOwner = true,
                            isHindi = false,
                            isOnline = true,
                            subscription = OrgSubscription.DEFAULT_FREE,
                            billingState = PlayBillingUiSnapshot(),
                            onRefreshOffers = {},
                            onSubscribePlan = {},
                            onRestorePurchase = {},
                            onOpenPrivacyAndTerms = {},
                            onToggleLanguage = {},
                            onBack = {},
                            planStatus = planStatus,
                            onRefreshChildCount = { refreshCountClicked = true },
                            onSelectSetCPlan = { tier, cycle ->
                                selectedTier = tier
                                selectedCycle = cycle
                            }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Internal cap 3,000 must NEVER leak into the UI
        assertEquals(0, composeRule.onAllNodesWithText("3000", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("3,000", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("छुट्टी", substring = true).fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("owner_subscription_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_limit_alert_card").performScrollTo().assertIsDisplayed()

        val refreshBtn = composeRule.onNodeWithTag("plan_refresh_count_button").performScrollTo().assertIsDisplayed()
        assertTrue(refreshBtn.getUnclippedBoundsInRoot().height >= 47.5.dp)
        refreshBtn.performClick()
        assertTrue(refreshCountClicked)

        // Monthly selected by default: "2 months free" badge MUST NOT appear on Monthly
        composeRule.onNodeWithTag("set_c_yearly_free_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("set_c_default_price_note").performScrollTo().assertIsDisplayed()

        // Switch to Yearly billing and verify "2 months free" badge + 10x prices + callback
        composeRule.onNodeWithTag("plan_billing_yearly_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("set_c_yearly_free_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹5,090 / year", substring = true).performScrollTo().assertIsDisplayed()

        // All 5 tiers render cleanly at 320dp, with current Aarambh highlighted and paid CTAs >= 48dp
        composeRule.onNodeWithTag("set_c_plan_card_aarambh").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("set_c_plan_current_badge_aarambh").performScrollTo().assertIsDisplayed()
        SchoolPlanTier.entries.filter { it != SchoolPlanTier.AARAMBH }.forEach { tier ->
            val card = composeRule.onNodeWithTag("set_c_plan_card_${tier.id}").performScrollTo().assertIsDisplayed()
            assertTrue("${tier.id} card fits 320dp", card.getUnclippedBoundsInRoot().right <= 320.5.dp)
            val cta = composeRule.onNodeWithTag("set_c_plan_cta_${tier.id}").performScrollTo().assertIsDisplayed()
            assertTrue("${tier.id} CTA >= 48dp", cta.getUnclippedBoundsInRoot().height >= 47.5.dp)
        }

        composeRule.onNodeWithTag("set_c_plan_cta_vikas").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("plan_purchase_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_confirm_proceed_button").performClick()
        assertEquals(SchoolPlanTier.VIKAS, selectedTier)
        assertEquals(BillingCycleOption.YEARLY, selectedCycle)
    }

    @Test
    fun schoolPlansScreen_nonOwnerSeesOwnerOnlyMessageAndNoPlanCards() {
        composeRule.setContent {
            SchoolAppTheme {
                Box(modifier = Modifier.width(320.dp)) {
                    SchoolSubscriptionScreen(
                        orgName = "Adarsh Vidyalaya",
                        isOwner = false,
                        isHindi = true,
                        isOnline = true,
                        subscription = OrgSubscription.DEFAULT_FREE,
                        billingState = PlayBillingUiSnapshot(),
                        onRefreshOffers = {},
                        onSubscribePlan = {},
                        onRestorePurchase = {},
                        onOpenPrivacyAndTerms = {},
                        onToggleLanguage = {},
                        onBack = {},
                        planStatus = OrgPlanStatusSnapshot()
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("non_owner_subscription_card").assertIsDisplayed()
        composeRule.onNodeWithTag("non_owner_status_line").assertIsDisplayed()
        composeRule.onNodeWithTag("set_c_plan_card_vikas").assertDoesNotExist()
    }

    @Test
    fun dashboardScreen_ownerSeesHomeChipAndApproachingBanner_nonOwnerHidden() {
        val approachingPlan = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            recommendedPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.FREE,
            activeChildCount = 185,
            currentLimit = 200,
            isUnlimitedDisplay = false,
            usageFraction = 0.925f,
            isApproachingLimit = true,
            isOverLimit = false,
            suppressesAllAds = false
        )
        var openedPlans = false
        val ownerState = buildUiState(role = OrgRole.OWNER, isHindi = false, planStatus = approachingPlan)

        composeRule.setContent {
            CompositionLocalProvider(LocalHomePrefsStore provides InMemoryHomePrefsStore()) {
                SchoolAppTheme {
                    DashboardScreen(
                        uiState = ownerState,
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
                        onOpenStudentReport = {},
                        todayIsoOverride = "2026-07-15",
                        onOpenSubscriptionScreen = { openedPlans = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Owner sees the compact plan chip (without child counts) and tapping it opens School Plans
        composeRule.onNodeWithTag("home_plan_chip").assertIsDisplayed().performClick()
        assertTrue(openedPlans)
        openedPlans = false

        composeRule.onNodeWithTag("home_daily_work_list")
            .performScrollToNode(hasTestTag("home_plan_limit_banner"))
        composeRule.onNodeWithTag("home_plan_limit_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_plan_limit_upgrade_btn").assertIsDisplayed().performClick()
        assertTrue(openedPlans)
    }

    @Test
    fun dashboardScreen_nonOwnerTeacherNeverSeesPlanChipOrLimitBanner() {
        val overPlan = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            recommendedPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.FREE,
            activeChildCount = 210,
            currentLimit = 200,
            isOverLimit = true,
            suppressesAllAds = false
        )
        val teacherState = buildUiState(role = OrgRole.TEACHER, isHindi = false, planStatus = overPlan)
        composeRule.setContent {
            CompositionLocalProvider(LocalHomePrefsStore provides InMemoryHomePrefsStore()) {
                SchoolAppTheme {
                    DashboardScreen(
                        uiState = teacherState,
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
                        onOpenStudentReport = {},
                        todayIsoOverride = "2026-07-15"
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_plan_chip").assertDoesNotExist()
        composeRule.onNodeWithTag("home_plan_limit_banner").assertDoesNotExist()
    }

    @Test
    fun addStudentBlockedWhenOverLimit_whileExistingStudentEditRemainsEnabled() {
        val overPlan = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            recommendedPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.FREE,
            activeChildCount = 205,
            currentLimit = 200,
            isOverLimit = true,
            suppressesAllAds = false
        )
        val state = buildUiState(role = OrgRole.OWNER, isHindi = false, planStatus = overPlan)
        val vm = buildViewModel(state)

        // New student dialog -> blocked banner & save disabled
        composeRule.setContent {
            SchoolAppTheme {
                StudentRegisterAddEditDialog(
                    viewModel = vm,
                    existingStudent = null,
                    allSchoolStudents = state.allStudents,
                    onOpenSubscriptionScreen = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("student_add_limit_blocked_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("register_dialog_save_button").assertIsNotEnabled()
    }

    @Test
    fun editExistingStudentRemainsEnabledWhenOverLimit() {
        val overPlan = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            recommendedPlan = SchoolPlanTier.VIKAS,
            state = SchoolPlanState.FREE,
            activeChildCount = 205,
            currentLimit = 200,
            isOverLimit = true,
            suppressesAllAds = false
        )
        val state = buildUiState(role = OrgRole.OWNER, isHindi = false, planStatus = overPlan)
        val vm = buildViewModel(state)

        composeRule.setContent {
            SchoolAppTheme {
                StudentRegisterAddEditDialog(
                    viewModel = vm,
                    existingStudent = state.allStudents.first(),
                    allSchoolStudents = state.allStudents,
                    onOpenSubscriptionScreen = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("student_add_limit_blocked_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("register_dialog_save_button").assertIsEnabled()
    }

    @Test
    fun bulkImportLimitPreviewBannerShowsExcessCountAt320dpFont1_3() {
        var upgradeClicked = false
        val eval = BulkImportLimitEvaluation(
            allowed = false,
            activeCount = 198,
            currentLimit = 200,
            isUnlimitedDisplay = false,
            addRowsCount = 7,
            updateRowsCount = 3,
            allowedNewAdditions = 2,
            rowsOverLimit = 5,
            recommendedPlan = SchoolPlanTier.VIKAS
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = base.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Column(modifier = Modifier.width(320.dp).padding(12.dp)) {
                        BulkImportPlanLimitPreviewBanner(
                            evaluation = eval,
                            isOwner = true,
                            isHindi = false,
                            onUpgradeClick = { upgradeClicked = true }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val banner = composeRule.onNodeWithTag("bulk_import_limit_preview_banner").assertIsDisplayed()
        assertTrue(banner.getUnclippedBoundsInRoot().right <= 320.5.dp)
        composeRule.onNodeWithText("5 rows exceed current plan limit", substring = true).assertIsDisplayed()
        val btn = composeRule.onNodeWithTag("bulk_import_limit_upgrade_button").assertIsDisplayed()
        assertTrue(btn.getUnclippedBoundsInRoot().height >= 47.5.dp)
        btn.performClick()
        assertTrue(upgradeClicked)
    }
}
