package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.CoachingTemplate
import com.example.domain.InstitutionEnvironment
import com.example.domain.InstitutionEnvironmentResolver
import com.example.ui.InstitutionModeAndBatchCard
import com.example.ui.SchoolUiState
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InstitutionEnvironmentAndCoachingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `resolver prefers explicit override and otherwise detects coaching template keys`() {
        assertEquals(
            InstitutionEnvironment.SCHOOL,
            InstitutionEnvironmentResolver.resolve(null, listOf("primary", "middle"))
        )
        assertEquals(
            InstitutionEnvironment.COACHING,
            InstitutionEnvironmentResolver.resolve(null, listOf("coaching_jee", "coaching_neet"))
        )
        assertEquals(
            InstitutionEnvironment.SCHOOL,
            InstitutionEnvironmentResolver.resolve(
                InstitutionEnvironment.SCHOOL,
                listOf("coaching_jee")
            )
        )
        assertEquals(
            InstitutionEnvironment.COACHING,
            InstitutionEnvironmentResolver.resolve(
                InstitutionEnvironment.COACHING,
                listOf("primary")
            )
        )
    }

    @Test
    fun `coaching template structures seed batches cleanly into cloud groups and classes`() {
        val (groups, classes) = OrgCloudRepository.buildCoachingTemplateStructures()
        assertEquals(CoachingTemplate.allCoachingBatchGroups.size, groups.size)
        assertTrue(groups.all { it.templateKey.startsWith("coaching_") })
        assertTrue(classes.any { it.name.contains("JEE", ignoreCase = true) })
        assertTrue(classes.any { it.name.contains("NEET", ignoreCase = true) })
    }

    @Test
    fun `academic depth prefs store persists institution environment override per org and school`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = AcademicDepthPrefsStore(ctx)
        store.clearAll()

        store.setInstitutionEnvironmentOverride("org_a", "sch_1", InstitutionEnvironment.COACHING)
        store.setInstitutionEnvironmentOverride("org_a", "sch_2", InstitutionEnvironment.SCHOOL)

        assertEquals(
            InstitutionEnvironment.COACHING,
            store.getInstitutionEnvironmentOverride("org_a", "sch_1")
        )
        assertEquals(
            InstitutionEnvironment.SCHOOL,
            store.getInstitutionEnvironmentOverride("org_a", "sch_2")
        )
    }

    @Test
    fun `batch group summary aggregates enrolled students across grouped units`() {
        val summaries = InstitutionEnvironmentResolver.buildBatchGroupSummaries(
            groupNameToUnits = listOf(
                "Engineering / JEE" to listOf("JEE Morning Batch", "JEE Dropper Batch"),
                "Medical / NEET" to listOf("NEET Target Batch")
            ),
            studentUnitNames = listOf("JEE Morning Batch", "JEE Morning Batch", "NEET Target Batch")
        )
        assertEquals(2, summaries.size)
        assertEquals(2, summaries[0].studentCount)
        assertEquals(1, summaries[1].studentCount)
    }

    @Test
    fun `academy environment resolves from academy template keys and supports module customization`() {
        assertEquals(
            InstitutionEnvironment.ACADEMY,
            InstitutionEnvironmentResolver.resolve(null, listOf("academy_junior", "academy_senior"))
        )
        assertEquals(
            InstitutionEnvironment.ACADEMY,
            InstitutionEnvironmentResolver.resolve(InstitutionEnvironment.COACHING, listOf("academy_junior"))
        )
        val (groups, classes) = OrgCloudRepository.buildAcademyTemplateStructures()
        assertTrue(groups.all { it.templateKey.startsWith("academy_") })
        assertTrue(classes.any { it.name.contains("Academy", ignoreCase = true) })

        val serialized = com.example.domain.SuiteFeatureModule.serialize(
            setOf(com.example.domain.SuiteFeatureModule.MARKS_EXAMS, com.example.domain.SuiteFeatureModule.FEES_UPI)
        )
        val parsed = com.example.domain.SuiteFeatureModule.parse(serialized)
        assertEquals(2, parsed.size)
        assertTrue(com.example.domain.SuiteFeatureModule.MARKS_EXAMS in parsed)
        assertTrue(com.example.domain.SuiteFeatureModule.FEES_UPI in parsed)
    }

    @Test
    fun `InstitutionModeAndBatchCard auto-selects mode and omits manual switcher chips from UI`() {
        composeRule.setContent {
            SchoolAppTheme {
                InstitutionModeAndBatchCard(
                    uiState = SchoolUiState(),
                    isHindi = false
                )
            }
        }
        composeRule.onNodeWithTag("institution_mode_batch_card").assertIsDisplayed()
        composeRule.onNodeWithTag("institution_mode_chip_school").assertDoesNotExist()
        composeRule.onNodeWithTag("institution_mode_chip_academy").assertDoesNotExist()
        composeRule.onNodeWithTag("institution_mode_chip_coaching").assertDoesNotExist()
    }
}
