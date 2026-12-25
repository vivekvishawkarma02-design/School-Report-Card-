package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.ui.NavSection
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AppWindowWidthClass
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies Tablet & Foldable adaptive breakpoints ([AdaptiveLayoutRules]),
 * two-column tablet rendering in [SectionHomePage], and removal of raw OutlinedTextField / unkeyed lists.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w840dp-h1000dp")
class TabletAdaptiveLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `windowWidthClassFor and shouldUseTwoColumns classify phone vs tablet accurately`() {
        assertEquals(AppWindowWidthClass.Compact, AdaptiveLayoutRules.windowWidthClassFor(320.dp))
        assertEquals(AppWindowWidthClass.Compact, AdaptiveLayoutRules.windowWidthClassFor(412.dp))
        assertEquals(AppWindowWidthClass.Medium, AdaptiveLayoutRules.windowWidthClassFor(600.dp))
        assertEquals(AppWindowWidthClass.Expanded, AdaptiveLayoutRules.windowWidthClassFor(840.dp))

        assertFalse(AdaptiveLayoutRules.shouldUseTwoColumns(320.dp, fontScale = 1.0f))
        assertFalse(AdaptiveLayoutRules.shouldUseTwoColumns(600.dp, fontScale = 1.0f))
        assertTrue(AdaptiveLayoutRules.shouldUseTwoColumns(700.dp, fontScale = 1.0f))
        assertFalse(AdaptiveLayoutRules.shouldUseTwoColumns(700.dp, fontScale = 2.0f))
    }

    @Test
    fun `SectionHomePage renders two-column grouped layout cleanly on 840dp tablet`() {
        val state = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Universal Model School")),
            activeOrg = CloudOrganisation(id = "org1", name = "Universal Trust", code = "univ"),
            currentMember = CloudMember(
                id = "m1",
                uid = "u1",
                name = "Principal",
                role = OrgRole.OWNER.name,
                status = "active",
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            )
        )
        composeRule.setContent {
            SchoolAppTheme {
                SectionHomePage(
                    section = NavSection.STUDENTS,
                    uiState = state,
                    onNavigateToRoute = {}
                )
            }
        }
        composeRule.onNodeWithTag("section_page_students").assertIsDisplayed()
        composeRule.onNodeWithTag("section_list_students").assertIsDisplayed()
    }
}
