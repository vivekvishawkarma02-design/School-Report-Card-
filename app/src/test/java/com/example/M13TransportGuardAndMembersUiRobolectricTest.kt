package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.ui.MemberAccessAndApprovalDialog
import com.example.ui.MemberAccessDialogResult
import com.example.ui.MemberCard
import com.example.ui.MembersDirectoryFilter
import com.example.ui.MembersDirectoryFilterBar
import com.example.ui.TransportOnlyAppGuardScreen
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TASK M13 Robolectric Compose UI tests verifying:
 * - TransportOnlyAppGuardScreen for DRIVER and HELPER in English & Hindi, Light & Dark themes,
 *   320dp compact width and 1.3x font scale, with Sign Out and Switch Organisation actions
 * - MembersDirectoryFilterBar & MemberCard showing Driver/Helper badge and linked bus count
 * - MemberAccessAndApprovalDialog displaying driver_helper_app_hint and enforcing all-NONE
 *   permissions and empty school scope when Driver or Helper is selected
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M13TransportGuardAndMembersUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun transportGuardScreen_english_320dp_13xFont_darkTheme_actionsWork() {
        var signedOut = false
        var switchedOrg = false

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, liquidGlass = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        TransportOnlyAppGuardScreen(
                            role = OrgRole.DRIVER,
                            schoolName = "Sunrise Public School",
                            isHindi = false,
                            canSwitchOrganisation = true,
                            onSwitchOrganisation = { switchedOrg = true },
                            onSignOut = { signedOut = true }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("transport_only_guard_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_guard_title").assertIsDisplayed()
        composeRule.onNodeWithText("You are a Driver of Sunrise Public School. Please use the School Transport app.").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_guard_app_card").assertIsDisplayed()

        composeRule.onNodeWithTag("transport_guard_switch_org_button").performScrollTo().performClick()
        assertTrue(switchedOrg)

        composeRule.onNodeWithTag("transport_guard_sign_out_button").performScrollTo().performClick()
        assertTrue(signedOut)
    }

    @Test
    fun transportGuardScreen_hindi_helperRole_hidesSwitchButtonWhenSingleOrg() {
        var signedOut = false

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false) {
                Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                    TransportOnlyAppGuardScreen(
                        role = OrgRole.HELPER,
                        schoolName = "सनराइज पब्लिक स्कूल",
                        isHindi = true,
                        canSwitchOrganisation = false,
                        onSwitchOrganisation = {},
                        onSignOut = { signedOut = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("transport_only_guard_screen").assertIsDisplayed()
        composeRule.onNodeWithText("School Transport ऐप का उपयोग करें").assertIsDisplayed()
        composeRule.onNodeWithText("आप सनराइज पब्लिक स्कूल के हेल्पर हैं। कृपया School Transport ऐप का उपयोग करें।").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_guard_switch_org_button").assertDoesNotExist()
        composeRule.onNodeWithTag("transport_guard_sign_out_button").performScrollTo().performClick()
        assertTrue(signedOut)
    }

    @Test
    fun membersDirectoryFilterBar_andDriverMemberCard_displayBadgeAndBusCount() {
        var selectedFilter = MembersDirectoryFilter.ALL
        val driverMember = CloudMember(
            uid = "drv_01",
            name = "Ramesh Yadav",
            email = "ramesh@school.test",
            role = "DRIVER",
            status = "active",
            allSchools = false,
            schools = emptyList(),
            permissions = emptyMap(),
            hasExplicitPermissionsMap = true
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                Column(modifier = Modifier.width(360.dp)) {
                    MembersDirectoryFilterBar(
                        selectedFilter = selectedFilter,
                        totalCount = 5,
                        staffCount = 3,
                        transportCount = 2,
                        isHindi = false,
                        onSelectFilter = { selectedFilter = it }
                    )
                    MemberCard(
                        member = driverMember,
                        isSelf = false,
                        isHindi = false,
                        linkedBusCount = 2,
                        schoolNamesByDocId = mapOf("sch_1" to "Sunrise School"),
                        canEdit = true,
                        canRemove = true,
                        canTransferOwnership = false,
                        onEdit = {},
                        onRemove = {},
                        onTransfer = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("members_filter_transport").assertIsDisplayed().performClick()
        assertEquals(MembersDirectoryFilter.TRANSPORT, selectedFilter)

        composeRule.onNodeWithTag("member_role_chip_drv_01").assertIsDisplayed()
        composeRule.onNodeWithText("Driver").assertIsDisplayed()
        composeRule.onNodeWithTag("member_linked_buses_drv_01").assertIsDisplayed()
        composeRule.onNodeWithText("School Transport app only • Linked buses: 2").assertIsDisplayed()
    }

    @Test
    fun approvalDialog_selectingDriver_showsTransportHintAndForcesAllNonePermissions() {
        var confirmed: MemberAccessDialogResult? = null
        val joinReq = CloudJoinRequest(
            uid = "drv_req_1",
            name = "Suresh Kumar",
            email = "suresh@school.test",
            phone = "9876543210",
            requestedRole = "DRIVER",
            message = "Route 2 Bus Driver",
            status = "pending"
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false) {
                MemberAccessAndApprovalDialog(
                    title = "Approve Suresh Kumar",
                    subtitle = "Choose role",
                    joinRequest = joinReq,
                    availableSchools = listOf("sch_1" to "Sunrise Public School"),
                    savedRoles = emptyList(),
                    actorIsOwner = true,
                    actorIsAdmin = true,
                    confirmLabel = "Approve & Grant Access",
                    isHindi = false,
                    onConfirm = { confirmed = it },
                    onDismiss = {}
                )
            }
        }

        // Pre-selected as DRIVER -> hint banner is displayed inside the scrollable dialog
        composeRule.onNodeWithTag("driver_helper_app_hint").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_member_access_button").performClick()

        val result = confirmed
        assertNotNull("Expected dialog confirm callback to fire", result)
        assertEquals(OrgRole.DRIVER, result!!.role)
        assertFalse(result.allSchools)
        assertTrue(result.schoolIds.isEmpty())
        assertEquals(MemberPermissions(), result.permissions)
    }
}
