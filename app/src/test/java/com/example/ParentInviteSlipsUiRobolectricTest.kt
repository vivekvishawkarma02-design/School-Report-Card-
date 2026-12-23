package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.example.data.SchoolEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.AccessLevel
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.ui.NavSection
import com.example.ui.ParentInviteSlipsDialog
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.shouldShowParentInviteSlipsEntry
import com.example.ui.theme.SchoolAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ParentInviteSlipsUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val ownerMember = CloudMember(
        id = "owner_uid",
        uid = "owner_uid",
        name = "Owner",
        role = OrgRole.OWNER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
    )

    private val unauthorizedTeacherMember = CloudMember(
        id = "teacher_uid",
        uid = "teacher_uid",
        name = "Teacher",
        role = OrgRole.TEACHER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = false,
        schools = listOf("sch_1"),
        permissions = MemberPermissions.presetFor(OrgRole.TEACHER).copy(
            students = AccessLevel.VIEW,
            studentRegister = AccessLevel.VIEW,
            settings = AccessLevel.NONE
        ).toFirestoreMap()
    )

    private val ownerProfile: MemberAccessProfile = ownerMember.toAccessProfile()
    private val unauthorizedTeacherProfile: MemberAccessProfile = unauthorizedTeacherMember.toAccessProfile()

    private fun baseState(member: CloudMember, orgCode: String = "ab123456") = SchoolUiState(
        schools = listOf(SchoolEntity(id = 1L, name = "Demo Public School", address = "Station Road")),
        activeOrg = CloudOrganisation(id = "org_1", name = "Demo Org", code = orgCode),
        schoolDocIdByLongId = mapOf(1L to "sch_1"),
        currentMember = member
    )

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    @Test
    fun visibilityHelper_gatesOnBothFlagAndPermission() {
        assertFalse(shouldShowParentInviteSlipsEntry(false, ownerProfile, "sch_1"))
        assertFalse(shouldShowParentInviteSlipsEntry(true, unauthorizedTeacherProfile, "sch_1"))
        assertTrue(shouldShowParentInviteSlipsEntry(true, ownerProfile, "sch_1"))
    }

    @Test
    fun manageSection_flagOff_hidesPrintSlipsButtonEvenForOwner() {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(inviteSlipsEnabled = false))
        composeRule.setContent {
            SchoolAppTheme {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = baseState(ownerMember),
                    onNavigateToRoute = {}
                )
            }
        }
        assertEquals(0, composeRule.onAllNodesWithTag("print_parent_invite_slips_button").fetchSemanticsNodes().size)
    }

    @Test
    fun manageSection_flagOnUnauthorizedTeacher_hidesPrintSlipsButton() {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(inviteSlipsEnabled = true))
        composeRule.setContent {
            SchoolAppTheme {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = baseState(unauthorizedTeacherMember),
                    onNavigateToRoute = {}
                )
            }
        }
        assertEquals(0, composeRule.onAllNodesWithTag("print_parent_invite_slips_button").fetchSemanticsNodes().size)
    }

    @Test
    fun manageSection_flagOnOwner_showsPrintSlipsButton() {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(inviteSlipsEnabled = true))
        composeRule.setContent {
            SchoolAppTheme {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = baseState(ownerMember),
                    onNavigateToRoute = {}
                )
            }
        }
        composeRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("print_parent_invite_slips_button"))
        composeRule.onNodeWithTag("print_parent_invite_slips_button").assertIsDisplayed()
    }

    @Test
    fun dialog_legacyLongSchoolCode_showsPrivacyWarning() {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(inviteSlipsEnabled = true))
        composeRule.setContent {
            SchoolAppTheme {
                ParentInviteSlipsDialog(
                    uiState = baseState(ownerMember, orgCode = "samplelegacyschool001orgcode"),
                    viewModel = null,
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("parent_invite_slips_legacy_code_warning").assertIsDisplayed()
    }
}
