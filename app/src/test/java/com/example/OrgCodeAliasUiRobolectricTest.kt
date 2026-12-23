package com.example

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.OrgCodeAliasFlagValues
import com.example.data.cloud.OrgCodeAliasFlags
import com.example.ui.OrgCodeAliasCard
import com.example.ui.theme.SchoolAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OrgCodeAliasUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val legacyCode = "samplelegacyschool001orgcode"
    private val aliasCode = "ab123456"

    @After
    fun tearDown() {
        OrgCodeAliasFlags.resetForTest()
    }

    @Test
    fun aliasCard_hiddenForNonOwner_evenWhenFlagOnAndLegacyOrg() {
        OrgCodeAliasFlags.setForTest(OrgCodeAliasFlagValues(aliasCodeEnabled = true))
        composeRule.setContent {
            SchoolAppTheme {
                OrgCodeAliasCard(
                    org = CloudOrganisation(id = "org_1", name = "Demo School", code = legacyCode, aliasCode = ""),
                    isOwner = false,
                    isHindi = true,
                    onCreateAlias = {}
                )
            }
        }
        assertEquals(0, composeRule.onAllNodesWithTag("org_code_alias_card").fetchSemanticsNodes().size)
    }

    @Test
    fun aliasCard_hiddenWhenFlagOffAndNoAliasExists() {
        OrgCodeAliasFlags.setForTest(OrgCodeAliasFlagValues(aliasCodeEnabled = false))
        composeRule.setContent {
            SchoolAppTheme {
                OrgCodeAliasCard(
                    org = CloudOrganisation(id = "org_1", name = "Demo School", code = legacyCode, aliasCode = ""),
                    isOwner = true,
                    isHindi = true,
                    onCreateAlias = {}
                )
            }
        }
        assertEquals(0, composeRule.onAllNodesWithTag("org_code_alias_card").fetchSemanticsNodes().size)
    }

    @Test
    fun aliasCard_hiddenWhenAlreadyShortCodeAndNoAlias() {
        OrgCodeAliasFlags.setForTest(OrgCodeAliasFlagValues(aliasCodeEnabled = true))
        composeRule.setContent {
            SchoolAppTheme {
                OrgCodeAliasCard(
                    org = CloudOrganisation(id = "org_1", name = "Demo School", code = "k1234567", aliasCode = ""),
                    isOwner = true,
                    isHindi = true,
                    onCreateAlias = {}
                )
            }
        }
        assertEquals(0, composeRule.onAllNodesWithTag("org_code_alias_card").fetchSemanticsNodes().size)
    }

    @Test
    fun aliasCard_eligibleOwner_showsCreateButtonAndOpensGlassDialog() {
        OrgCodeAliasFlags.setForTest(OrgCodeAliasFlagValues(aliasCodeEnabled = true))
        composeRule.setContent {
            SchoolAppTheme {
                OrgCodeAliasCard(
                    org = CloudOrganisation(id = "org_1", name = "Demo School", code = legacyCode, aliasCode = ""),
                    isOwner = true,
                    isHindi = true,
                    onCreateAlias = {}
                )
            }
        }
        composeRule.onNodeWithTag("org_code_alias_card").assertIsDisplayed()
        composeRule.onNodeWithTag("org_alias_create_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithTag("org_alias_confirm_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("org_alias_cancel_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun aliasCard_existingAlias_remainsVisibleEvenWhenFlagOff() {
        OrgCodeAliasFlags.setForTest(OrgCodeAliasFlagValues(aliasCodeEnabled = false))
        composeRule.setContent {
            SchoolAppTheme {
                OrgCodeAliasCard(
                    org = CloudOrganisation(
                        id = "org_1",
                        name = "Demo School",
                        code = legacyCode,
                        aliasCode = aliasCode
                    ),
                    isOwner = true,
                    isHindi = true,
                    onCreateAlias = {}
                )
            }
        }
        composeRule.onNodeWithTag("org_code_alias_card").assertIsDisplayed()
        composeRule.onNodeWithTag("org_alias_display_code").assertIsDisplayed()
        composeRule.onNodeWithText("AB123456").assertIsDisplayed()
        composeRule.onNodeWithTag("org_alias_legacy_code").assertIsDisplayed()
        composeRule.onNodeWithText(legacyCode).assertIsDisplayed()
        composeRule.onNodeWithTag("org_alias_copy_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        assertEquals(0, composeRule.onAllNodesWithTag("org_alias_create_btn").fetchSemanticsNodes().size)
    }
}
