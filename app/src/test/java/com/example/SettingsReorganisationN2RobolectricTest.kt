package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.ClassGroupEntity
import com.example.data.SchoolEntity
import com.example.data.SubjectEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AccessLevel
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.ui.AppNavigationRegistry
import com.example.ui.AppRoutes
import com.example.ui.NavSection
import com.example.ui.SchoolUiState
import com.example.ui.SchoolViewModel
import com.example.ui.SettingsCatalog
import com.example.ui.SettingsGroupDetailScreen
import com.example.ui.SettingsGroupId
import com.example.ui.SettingsJumpAction
import com.example.ui.SettingsScreen
import com.example.ui.theme.SchoolAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class SettingsReorganisationN2RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun makeState(
        role: OrgRole = OrgRole.OWNER,
        permissions: MemberPermissions = MemberPermissions.presetFor(role),
        isHindi: Boolean = false
    ): SchoolUiState {
        val school = SchoolEntity(id = 1L, name = "North Campus Model School")
        val group = ClassGroupEntity(
            id = 10L,
            schoolId = 1L,
            name = "Primary (1st to 5th)",
            shortLabel = "1st-5th",
            sortOrder = 0,
            templateKey = "PRIMARY"
        )
        val subject = SubjectEntity(
            id = 100L,
            schoolId = 1L,
            classGroupId = 10L,
            name = "Mathematics",
            sortOrder = 0
        )
        return SchoolUiState(
            isInitialized = true,
            schools = listOf(school),
            classGroups = listOf(group),
            subjects = listOf(subject),
            activeOrg = CloudOrganisation(id = "org1", name = "North Education Trust", code = "north"),
            currentMember = CloudMember(
                id = "m1",
                uid = "uid_1",
                name = "Staff Member",
                email = "staff@example.com",
                role = role.name,
                status = "active",
                allSchools = true,
                permissions = permissions.toFirestoreMap()
            ),
            phase10HindiLabels = isHindi
        )
    }

    @Test
    fun catalog_coversAll8GroupsAllPreExistingSettingsAndAll14ScatteredConfigs() {
        val ownerState = makeState(OrgRole.OWNER)

        // 1. All 8 groups exist and are visible to OWNER
        val visibleGroups = SettingsCatalog.visibleGroups(ownerState)
        assertEquals(8, SettingsGroupId.entries.size)
        assertEquals(8, visibleGroups.size)

        // 2. All 14 scattered configs (13 models + TermInfo) are linked in SettingsCatalog
        val expectedScatteredConfigs = setOf(
            "SchoolCalendarConfig",
            "TermInfo",
            "SchoolClassOrderConfig",
            "SubjectRule",
            "ClassSectionAssignment",
            "SchoolPeriodStructure",
            "FeeStructureConfig",
            "FeeMessageTemplates",
            "CashBookSettingsConfig",
            "TransportSettingsConfig",
            "SalaryRuleConfig",
            "EnquirySettingsConfig",
            "SchoolRemarkCategoryConfig",
            "SchoolBirthdayConfig"
        )
        val registeredScatteredTypes = SettingsCatalog.scatteredConfigEntries()
            .mapNotNull { it.scatteredConfigType }
            .toSet()
        assertEquals(
            "All 14 scattered configs must be linked in SettingsCatalog",
            expectedScatteredConfigs,
            registeredScatteredTypes
        )

        // 3. Every pre-existing setting from old SettingsScreen is present in SettingsCatalog
        val expectedPreExistingIds = setOf(
            "school_names_quick_edit",
            "school_logo_address_contact_branches",
            "academic_sessions_manage",
            "classes_and_sections_setup",
            "subjects_by_class_group",
            "members_directory_roles_access",
            "pass_percentage_and_exam_structure",
            "report_card_print_options",
            "exams_open_for_teachers",
            "student_attendance_rules",
            "appearance_dark_mode_and_glass",
            "app_display_language",
            "json_offline_backup_restore",
            "marks_csv_import_template",
            "zip_backup_and_csv_export",
            "organisation_and_account_controls",
            "subscription_remove_ads_privacy",
            "about_legal_delete_account"
        )
        val allIds = SettingsCatalog.allEntries.map { it.id }.toSet()
        expectedPreExistingIds.forEach { id ->
            assertTrue("Pre-existing setting '$id' must be present in SettingsCatalog", id in allIds)
        }

        // 4. All 8 Settings Group sub-routes are registered as sub-screens in AppNavigationRegistry
        // and do NOT clutter the Manage section home page
        val manageSectionCards = AppNavigationRegistry.cardsForSection(NavSection.MANAGE, ownerState)
        SettingsGroupId.entries.forEach { group ->
            val routeInfo = AppNavigationRegistry.infoFor(group.route)
            assertNotNull("RouteInfo must exist for ${group.route}", routeInfo)
            assertTrue("${group.route} must be a sub-screen", AppNavigationRegistry.isSubScreenRoute(group.route))
            assertFalse("${group.route} must not be dumped onto Manage SectionHomePage", manageSectionCards.any { it.route == group.route })
        }
    }

    @Test
    fun permissions_filterGroupsAndEntriesForOwnerAdminViewOnlyTeacherAndZeroAccess() {
        // 1. OWNER sees all 8 groups and all entries including salary_rules_config (canEdit=true)
        val ownerState = makeState(OrgRole.OWNER)
        assertEquals(8, SettingsCatalog.visibleGroups(ownerState).size)
        val salaryEntry = SettingsCatalog.allEntries.first { it.id == "salary_rules_config" }
        assertTrue(salaryEntry.canAccess(ownerState))
        assertTrue(salaryEntry.canEdit(ownerState))

        // 2. Non-owner staff with broad permissions except Salary (salary = NONE) sees all 8 groups, but salary_rules_config is hidden
        val nonOwnerFullPerms = MemberPermissions.presetFor(OrgRole.OWNER).copy(salary = AccessLevel.NONE)
        val adminState = makeState(OrgRole.OFFICE_OPERATOR, nonOwnerFullPerms)
        assertEquals(8, SettingsCatalog.visibleGroups(adminState).size)
        assertFalse("Salary rules must be hidden for non-owner without Salary permission", salaryEntry.canAccess(adminState))

        // 3. Non-owner staff granted Salary VIEW sees salary_rules_config as read-only (only Owner can edit SalaryRuleConfig)
        val adminWithSalaryView = makeState(
            role = OrgRole.OFFICE_OPERATOR,
            permissions = nonOwnerFullPerms.copy(salary = AccessLevel.VIEW)
        )
        assertTrue(salaryEntry.canAccess(adminWithSalaryView))
        assertFalse("SalaryRuleConfig must remain Owner-only for editing", salaryEntry.canEdit(adminWithSalaryView))

        // 4. VIEW-ONLY member (SETTINGS=VIEW, FEES=VIEW) sees School Profile and Fees as View-only
        // and does NOT see JSON backup, Marks CSV import, or ZIP export
        val viewOnlyState = makeState(
            role = OrgRole.OTHER,
            permissions = MemberPermissions(
                settings = AccessLevel.VIEW,
                fees = AccessLevel.VIEW
            )
        )
        assertTrue(SettingsGroupId.SCHOOL_PROFILE.canAccess(viewOnlyState))
        assertFalse(SettingsGroupId.SCHOOL_PROFILE.canEdit(viewOnlyState))
        assertTrue(SettingsGroupId.FEES_MONEY_TRANSPORT.canAccess(viewOnlyState))
        assertFalse(SettingsGroupId.FEES_MONEY_TRANSPORT.canEdit(viewOnlyState))
        assertFalse(SettingsGroupId.MEMBERS_PERMISSIONS.canAccess(viewOnlyState))

        val dataEntriesForViewOnly = SettingsCatalog.entriesForGroup(SettingsGroupId.DATA_BACKUP_ACCOUNT, viewOnlyState)
            .map { it.id }
            .toSet()
        assertFalse("JSON backup must be hidden for view-only user", "json_offline_backup_restore" in dataEntriesForViewOnly)
        assertFalse("Marks CSV import must be hidden for view-only user", "marks_csv_import_template" in dataEntriesForViewOnly)
        assertFalse("ZIP backup export must be hidden for view-only user", "zip_backup_and_csv_export" in dataEntriesForViewOnly)
        assertTrue("Account controls must remain visible", "organisation_and_account_controls" in dataEntriesForViewOnly)

        // 5. ZERO-ACCESS member (all NONE) sees ONLY Appearance & Language and Data, Backup & Account
        // and cannot access restricted Settings Group routes via deep link
        val zeroState = makeState(OrgRole.OTHER, MemberPermissions())
        val zeroGroups = SettingsCatalog.visibleGroups(zeroState)
        assertEquals(
            listOf(SettingsGroupId.APPEARANCE_LANGUAGE, SettingsGroupId.DATA_BACKUP_ACCOUNT),
            zeroGroups
        )
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE, zeroState))
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_ACADEMIC_YEAR, zeroState))
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_CLASSES_SUBJECTS, zeroState))
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_MEMBERS, zeroState))
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_FEES_MONEY, zeroState))
        assertFalse(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_EXAMS_REPORTS, zeroState))
        assertTrue(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_APPEARANCE, zeroState))
        assertTrue(AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SETTINGS_DATA_ACCOUNT, zeroState))
    }

    @Test
    fun searchBox_findsSettingsInEnglishAndHindiAndJumpsDirectlyToTarget() {
        val ownerState = makeState(OrgRole.OWNER)
        var lastExecutedAction: SettingsJumpAction? = null
        var lastOpenedGroup: SettingsGroupId? = null

        // Direct unit check on bilingual search engine
        assertTrue(SettingsCatalog.searchEntries("Class Order", ownerState).any { it.id == "class_promotion_order_config" })
        assertTrue(SettingsCatalog.searchEntries("वेतन", ownerState).any { it.id == "salary_rules_config" })
        assertTrue(SettingsCatalog.searchEntries("कैलेंडर", ownerState).any { it.id == "school_calendar_holidays" })
        assertTrue(SettingsCatalog.searchEntries("विषय नियम", ownerState).any { it.id == "subject_rules_weekly_periods" })
        assertTrue(SettingsCatalog.searchEntries("CSV", ownerState).any { it.id == "marks_csv_import_template" })

        composeRule.setContent {
            SchoolAppTheme {
                SettingsScreen(
                    uiState = ownerState,
                    onOpenGroup = { lastOpenedGroup = it },
                    onExecuteJumpAction = { lastExecutedAction = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Type "वेतन" (Hindi for Salary) in the search box and tap the result
        composeRule.onNodeWithTag("settings_search_input").performTextInput("वेतन")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_result_salary_rules_config")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(SettingsJumpAction.OPEN_SALARY_RULES, lastExecutedAction)

        // Clear search and type "Pass Percentage", which jumps to EXAMS_ATTENDANCE_REPORTS group page
        composeRule.onNodeWithTag("settings_search_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_input").performTextInput("Pass Percentage")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_result_pass_percentage_and_exam_structure")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(SettingsGroupId.EXAMS_ATTENDANCE_REPORTS, lastOpenedGroup)
    }

    @Test
    fun focusBackupSection_opensDataBackupAccountPageWithSeparatedJsonMarksCsvAndZipCards() {
        val ownerState = makeState(OrgRole.OWNER)
        var focusConsumed = false
        var zipExportClicked = false

        composeRule.setContent {
            SchoolAppTheme {
                SettingsScreen(
                    uiState = ownerState,
                    focusBackupSection = true,
                    onBackupFocusConsumed = { focusConsumed = true },
                    onOpenZipBackupExport = { zipExportClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue("focusBackupSection must be consumed immediately", focusConsumed)
        // Must land directly on Data, Backup & Account detail page (NOT Subjects!)
        composeRule.onNodeWithTag("settings_group_detail_data_backup_account").assertIsDisplayed()

        // 1. JSON Offline Backup Card is present and separated
        composeRule.onNodeWithTag("settings_backup_section_card")
            .performScrollTo()
            .assertIsDisplayed()

        // 2. Marks CSV Import Card is present in its OWN separate card
        composeRule.onNodeWithTag("settings_marks_csv_card")
            .performScrollTo()
            .assertIsDisplayed()

        // 3. Full ZIP Backup & CSV Export entry is present and opens ROUTE_BACKUP_EXPORT
        composeRule.onNodeWithTag("settings_open_zip_backup_export_card")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertTrue("Tapping ZIP Backup card must trigger onOpenZipBackupExport", zipExportClicked)
    }

    @Test
    fun narrow320dpFontScale1_3_rendersAll8GroupCardsAndGroupDetailsWithoutClippingAnd48dpTargets() {
        val ownerState = makeState(OrgRole.OWNER)

        composeRule.setContent {
            SchoolAppTheme {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)
                ) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SettingsScreen(
                            uiState = ownerState
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Verify search box and all 8 group cards fit within 320dp and have height >= 48dp
        val searchBounds = composeRule.onNodeWithTag("settings_search_input").getUnclippedBoundsInRoot()
        assertTrue("Search box right (${searchBounds.right}) must be <= 320.5.dp", searchBounds.right <= 320.5.dp)

        SettingsGroupId.entries.forEach { group ->
            val node = composeRule.onNodeWithTag(group.testTag)
            node.performScrollTo()
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("${group.id} card right (${bounds.right}) must fit within 320dp", bounds.right <= 320.5.dp)
            assertTrue("${group.id} card height (${bounds.height}) must be >= 48dp", bounds.height >= 48.dp)
        }

        // Open Fees, Money & Transport group and verify all 6 scattered config links fit at 320dp @ 1.3x
        composeRule.onNodeWithTag(SettingsGroupId.FEES_MONEY_TRANSPORT.testTag)
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_group_detail_fees_money_transport").assertIsDisplayed()
        val feeEntries = SettingsCatalog.entriesForGroup(SettingsGroupId.FEES_MONEY_TRANSPORT, ownerState)
        assertEquals(6, feeEntries.size)
        feeEntries.forEach { entry ->
            val node = composeRule.onNodeWithTag(entry.testTag)
            node.performScrollTo()
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("${entry.id} right (${bounds.right}) must fit within 320dp", bounds.right <= 320.5.dp)
            assertTrue("${entry.id} height (${bounds.height}) must be >= 48dp", bounds.height >= 48.dp)
        }
    }

    @Test
    fun appearanceGroupDetail_containsOnlyTwoAppearanceSwitchesAndNoLegacyThemeOrPreviewControls() {
        val ownerState = makeState(OrgRole.OWNER)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        SettingsGroupDetailScreen(
                            group = SettingsGroupId.APPEARANCE_LANGUAGE,
                            uiState = ownerState,
                            onBack = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_group_detail_appearance_language").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_appearance_card").assertIsDisplayed()

        // ONLY two switches in the Appearance section
        val allSwitches = composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        ).fetchSemanticsNodes()
        assertEquals("Appearance group must have ONLY two switches", 2, allSwitches.size)

        composeRule.onNodeWithTag("appearance_dark_mode_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_liquid_glass_switch").assertIsDisplayed()

        // No Light/Dark/System radio/chip controls, no "Simple look", no "Design Preview"
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_theme_system").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_theme_light").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_theme_dark").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("appearance_simple_look_switch").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Simple look", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Design Preview", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("settings_about_design_preview_button").fetchSemanticsNodes().size)
    }
}
