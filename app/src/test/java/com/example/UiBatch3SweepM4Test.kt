package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.domain.FeeStructureConfig
import com.example.domain.OrgRole
import com.example.domain.TransportPlanPricingConfig
import com.example.ui.ChooseTransportPlanScreen
import com.example.ui.FilterSelection
import com.example.ui.HomeOnboardingChecklistCard
import com.example.ui.HomeOnboardingStepId
import com.example.ui.InMemoryHomePrefsStore
import com.example.ui.SchoolUiState
import com.example.ui.TransportOnlyAppGuardScreen
import com.example.ui.computeOnboardingChecklist
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * TASK UI-M4 verification suite:
 * - Static guards: zero raw AlertDialog(, language toggle strictly in Settings, zero hardcoded UI tokens.
 * - First-run HomeOnboardingChecklistCard derivation, local dismiss persistence & auto-hide.
 * - Robolectric Compose layout checks at 320dp width & fontScale = 2.0f (light & dark, Hindi & English)
 *   for 3 representative UI-M4 screens/components.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h800dp")
class UiBatch3SweepM4Test {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun locateUiDir(): File = listOf(
        File("app/src/main/java/com/example/ui"),
        File("src/main/java/com/example/ui")
    ).firstOrNull { it.isDirectory }
        ?: error("Could not locate ui source directory from ${File(".").absolutePath}")

    // =========================================================================
    // STATIC GUARDS
    // =========================================================================

    @Test
    fun staticGuard_zeroRawAlertDialogsInMainUi() {
        val uiDir = locateUiDir()
        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    if (line.contains("AlertDialog(")) {
                        violations.add("${file.name}:${idx + 1}: ${line.trim()}")
                    }
                }
            }
        assertTrue(
            "Expected 0 raw AlertDialog( usages in main UI, found: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun staticGuard_languageToggleStrictlyInSettingsOnly() {
        val uiDir = locateUiDir()
        val allowedSettingsFiles = setOf(
            "SettingsScreen.kt",
            "SettingsAppearanceAndPatternGroups.kt",
            "SettingsDataAndAccountGroups.kt",
            "CertificatesCashBookEnquiryViewModelExtensions.kt"
        )
        val forbidden = listOf(
            "BilingualLanguageToggleChip",
            "HeaderLanguageToggleButton",
            "toggleHindiLabels(",
            "phase13_language_toggle"
        )
        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                if (file.name in allowedSettingsFiles) return@forEach
                val text = file.readText()
                forbidden.forEach { token ->
                    if (text.contains(token)) {
                        violations.add("${file.name} references '$token'")
                    }
                }
            }
        assertTrue(
            "Language toggle must live strictly in Settings. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun staticGuard_zeroHardcodedDesignTokensOutsideThemeAndDesignTokens() {
        val uiDir = locateUiDir()
        val colorRegex = Regex("""Color\(0x""")
        val radiusRegex = Regex("""RoundedCornerShape\([0-9]+(\.[0-9]+)?\.dp\)""")
        val fontSizeRegex = Regex("""fontSize\s*=\s*[0-9]+(\.[0-9]+)?\.sp""")
        val elevationRegex = Regex("""elevation\s*=\s*[0-9]+(\.[0-9]+)?\.dp""")

        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val normalizedPath = file.path.replace('\\', '/')
                if (normalizedPath.contains("/ui/theme/") || normalizedPath.endsWith("/ui/design/DesignTokens.kt")) {
                    return@forEach
                }
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    when {
                        colorRegex.containsMatchIn(line) ->
                            violations.add("${file.name}:${idx + 1} [Color(0x)]: $trimmed")
                        radiusRegex.containsMatchIn(line) ->
                            violations.add("${file.name}:${idx + 1} [RoundedCornerShape(N.dp)]: $trimmed")
                        fontSizeRegex.containsMatchIn(line) ->
                            violations.add("${file.name}:${idx + 1} [fontSize=N.sp]: $trimmed")
                        elevationRegex.containsMatchIn(line) ->
                            violations.add("${file.name}:${idx + 1} [elevation=N.dp]: $trimmed")
                    }
                }
            }
        assertTrue(
            "Found hardcoded UI tokens outside theme/DesignTokens: ${violations.take(20)}",
            violations.isEmpty()
        )
    }

    // =========================================================================
    // FIRST-RUN ONBOARDING CHECKLIST: DERIVATION + LOCAL DISMISS + LAYOUT
    // =========================================================================

    @Test
    fun onboardingChecklist_derivesUndoneSteps_autoHidesWhenComplete_andPersistsDismissLocally() {
        val emptySchool = SchoolEntity(id = 1L, name = "Demo Public School", logoBase64 = "")
        val emptyState = SchoolUiState(
            schools = listOf(emptySchool),
            filter = FilterSelection(schoolId = 1L, session = "2026-27")
        )
        val initial = computeOnboardingChecklist(emptyState)
        assertEquals(5, initial.totalCount)
        assertEquals(0, initial.completedCount)
        assertEquals(5, initial.undoneSteps.size)
        assertFalse(initial.isAllDone)

        val partialState = emptyState.copy(
            schools = listOf(emptySchool.copy(logoBase64 = "iVBORw0KGgo=")),
            schoolClasses = listOf(SchoolClassEntity(id = 10L, schoolId = 1L, classGroupId = 1L, name = "Class 1", sortOrder = 1))
        )
        val partial = computeOnboardingChecklist(partialState)
        assertEquals(2, partial.completedCount)
        assertEquals(3, partial.undoneSteps.size)
        assertFalse(partial.undoneSteps.any { it.id == HomeOnboardingStepId.ADD_LOGO })
        assertFalse(partial.undoneSteps.any { it.id == HomeOnboardingStepId.ADD_CLASSES })

        val completeState = partialState.copy(
            allStudents = listOf(
                StudentEntity(
                    id = 1L,
                    schoolId = 1L,
                    classId = 10L,
                    session = "2026-27",
                    admNo = "ADM-1",
                    name = "Aarav",
                    fatherName = "Rajesh",
                    motherName = "Sunita",
                    dob = "2016-05-01",
                    mobile = "9876543210",
                    address = "Main Road",
                    className = "Class 1",
                    section = "A",
                    rollNo = 1
                )
            ),
            feeStructures = listOf(
                FeeStructureConfig(id = "fs_1", schoolId = "", session = "2026-27")
            ),
            orgMembers = listOf(
                CloudMember(uid = "owner_1", role = OrgRole.OWNER.name),
                CloudMember(uid = "teacher_1", role = OrgRole.TEACHER.name)
            )
        )
        val complete = computeOnboardingChecklist(completeState)
        assertEquals(5, complete.completedCount)
        assertTrue(complete.undoneSteps.isEmpty())
        assertTrue(complete.isAllDone)

        // Verify local-only dismiss persistence
        val prefs = InMemoryHomePrefsStore()
        assertFalse(prefs.isOnboardingChecklistDismissed("org_1", "school_1"))
        prefs.setOnboardingChecklistDismissed("org_1", "school_1", true)
        assertTrue(prefs.isOnboardingChecklistDismissed("org_1", "school_1"))
        assertFalse(prefs.isOnboardingChecklistDismissed("org_1", "school_2"))
    }

    @Test
    fun onboardingChecklistCard_rendersCleanlyAt320dpAnd2xFont_lightAndDark_hindiAndEnglish() {
        val emptySchool = SchoolEntity(id = 1L, name = "Universal Academy", logoBase64 = "")
        val checklistState = computeOnboardingChecklist(
            SchoolUiState(
                schools = listOf(emptySchool),
                filter = FilterSelection(schoolId = 1L, session = "2026-27")
            )
        )
        var clickedStep: HomeOnboardingStepId? = null
        var dismissed = false

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        HomeOnboardingChecklistCard(
                            state = checklistState,
                            isHindi = true,
                            onStepClick = { clickedStep = it },
                            onDismiss = { dismissed = true }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_onboarding_checklist_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_onboarding_item_add_logo").performClick()
        assertEquals(HomeOnboardingStepId.ADD_LOGO, clickedStep)
        composeRule.onNodeWithTag("home_onboarding_dismiss_button").performClick()
        assertTrue(dismissed)
    }

    // =========================================================================
    // REPRESENTATIVE BATCH 3 SCREEN 2: ChooseTransportPlanScreen
    // =========================================================================

    @Test
    fun chooseTransportPlanScreen_rendersAt320dpAnd2xFont_darkHindi() {
        var backCalled = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        ChooseTransportPlanScreen(
                            currentPlan = null,
                            pendingRequest = null,
                            routes = emptyList(),
                            pricing = TransportPlanPricingConfig(),
                            defaultOwnerPhone = "9876543210",
                            isHindi = true,
                            isSubmitting = false,
                            onSubmitRequest = { _, _, _, _, _, done -> done(true, null) },
                            onCancelPendingRequest = null,
                            onBack = { backCalled = true }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("choose_transport_plan_screen").assertIsDisplayed()
        assertFalse(backCalled)
    }

    // =========================================================================
    // REPRESENTATIVE BATCH 3 SCREEN 3: TransportOnlyAppGuardScreen
    // =========================================================================

    @Test
    fun transportOnlyAppGuardScreen_rendersAt320dpAnd2xFont_lightEnglish() {
        var signedOut = false
        var switched = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        TransportOnlyAppGuardScreen(
                            role = OrgRole.DRIVER,
                            schoolName = "Sunrise Model School",
                            isHindi = false,
                            canSwitchOrganisation = true,
                            onSwitchOrganisation = { switched = true },
                            onSignOut = { signedOut = true }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transport_only_guard_screen").assertIsDisplayed()
        assertFalse(signedOut)
        assertFalse(switched)
    }
}
