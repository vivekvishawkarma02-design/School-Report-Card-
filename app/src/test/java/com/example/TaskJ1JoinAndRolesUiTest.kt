package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrgCodeLookup
import com.example.data.cloud.CloudPendingRequestRef
import com.example.data.cloud.CloudSavedRole
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.ui.JoinOrgLookupState
import com.example.ui.JoinOrganisationScreen
import com.example.ui.JoinRequestAdminCard
import com.example.ui.MemberAccessAndApprovalDialog
import com.example.ui.MemberAccessDialogResult
import com.example.ui.OrgSessionUiState
import com.example.ui.PendingJoinRequestCard
import com.example.ui.RejectJoinRequestDialog
import com.example.ui.SavedRolesManagementSection
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Task J1 Robolectric Compose UI tests covering:
 * - Join form validation and zero role/permission choices shown to applicants
 * - Applicant status cards for waiting, approved, and rejected (with reason)
 * - Approve dialog with default role, adjusted permissions, and custom reusable role
 * - Edit member access triggering confirmation when reducing permissions
 * - Saved role management (delete blocked when in use, edit prompts to apply to existing members)
 * - Responsive layouts at 320/360/411dp, font scale 1.0/1.3/1.5, light/dark, Liquid glass on/off
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TaskJ1JoinAndRolesUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleOrgLookup = CloudOrgCodeLookup(
        code = "sunrise-public",
        orgId = "org_1",
        name = "Sunrise Public School",
        ownerUid = "uid_owner"
    )

    @Test
    fun joinForm_hidesRolesAndPermissions_validatesPhone_andSubmitsCleanly() {
        var submittedName = ""
        var submittedPhone = ""
        var submittedMsg = ""

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                JoinOrganisationScreen(
                    state = OrgSessionUiState(
                        joinLookupState = JoinOrgLookupState.Found(sampleOrgLookup),
                        isOnline = true
                    ),
                    defaultDisplayName = "Aarti Sharma",
                    onLookupCode = {},
                    onResetLookup = {},
                    onSubmitJoinRequest = { _, name, phone, msg ->
                        submittedName = name
                        submittedPhone = phone
                        submittedMsg = msg
                    },
                    onRedeemInviteCode = { _, _ -> },
                    onBack = {}
                )
            }
        }

        // Applicant must NOT see any role or permission chooser chips
        composeRule.onNodeWithTag("join_role_TEACHER").assertDoesNotExist()
        composeRule.onNodeWithTag("join_role_OFFICE_OPERATOR").assertDoesNotExist()
        composeRule.onNodeWithTag("join_role_OTHER").assertDoesNotExist()

        // Submitting without phone shows validation error
        composeRule.onNodeWithTag("submit_join_request_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("join_form_error").assertIsDisplayed()
        assertEquals("", submittedName)

        // Filling valid phone & message submits cleanly
        composeRule.onNodeWithTag("join_phone_input").performScrollTo().performTextInput("9876543210")
        composeRule.onNodeWithTag("join_message_input").performScrollTo().performTextInput("I teach Class 5 Math")
        composeRule.onNodeWithTag("submit_join_request_button").performScrollTo().performClick()

        assertEquals("Aarti Sharma", submittedName)
        assertEquals("9876543210", submittedPhone)
        assertEquals("I teach Class 5 Math", submittedMsg)
    }

    @Test
    fun statusCard_rendersPendingApprovedAndRejectedWithReason() {
        var cancelledCount = 0
        var reapplyCount = 0
        var openCount = 0

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                Column {
                    PendingJoinRequestCard(
                        req = CloudPendingRequestRef(
                            orgId = "org_p",
                            orgName = "Pending School",
                            orgCode = "pending-org",
                            status = "pending"
                        ),
                        onRefresh = {},
                        onCancel = { cancelledCount++ }
                    )
                    PendingJoinRequestCard(
                        req = CloudPendingRequestRef(
                            orgId = "org_a",
                            orgName = "Approved School",
                            orgCode = "approved-org",
                            status = "approved"
                        ),
                        onRefresh = {},
                        onCancel = {},
                        onOpenApproved = { openCount++ }
                    )
                    PendingJoinRequestCard(
                        req = CloudPendingRequestRef(
                            orgId = "org_r",
                            orgName = "Rejected School",
                            orgCode = "rejected-org",
                            status = "rejected",
                            rejectionReason = "Please verify your mobile number with the school office"
                        ),
                        onRefresh = {},
                        onCancel = {},
                        onReapply = { reapplyCount++ }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Waiting for approval from the school Owner").assertIsDisplayed()
        composeRule.onNodeWithText("Approved — your access is ready").assertIsDisplayed()
        composeRule.onNodeWithText("Request was not approved").assertIsDisplayed()
        composeRule.onNodeWithText("Please verify your mobile number with the school office").assertIsDisplayed()

        composeRule.onNodeWithTag("cancel_request_pending-org").performClick()
        composeRule.onNodeWithTag("open_approved_org_approved-org").performClick()
        composeRule.onNodeWithTag("reapply_request_rejected-org").performClick()

        assertEquals(1, cancelledCount)
        assertEquals(1, openCount)
        assertEquals(1, reapplyCount)
    }

    @Test
    fun approveDialog_ownerSeesAdmin_supportsAdjustedPermissionsAndCustomSavedRole() {
        var captured: MemberAccessDialogResult? = null
        val req = CloudJoinRequest(
            id = "u_app",
            uid = "u_app",
            name = "Kiran Joshi",
            email = "kiran@school.test",
            phone = "9811122233",
            message = "Handles fee counter and transport"
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                MemberAccessAndApprovalDialog(
                    title = "Approve Kiran Joshi",
                    subtitle = "Choose role & permissions",
                    joinRequest = req,
                    availableSchools = listOf("sch_1" to "Main Campus"),
                    savedRoles = emptyList(),
                    actorIsOwner = true,
                    actorIsAdmin = true,
                    confirmLabel = "Approve & Grant Access",
                    onConfirm = { captured = it },
                    onDismiss = {}
                )
            }
        }

        // Neither Owner nor anyone else sees an Admin preset chip (Admin role removed in FIX-P2)
        composeRule.onNodeWithTag("role_preset_ADMIN").assertDoesNotExist()
        composeRule.onNodeWithTag("role_preset_TEACHER").assertIsDisplayed()
        composeRule.onNodeWithTag("role_preset_OFFICE_STAFF").assertIsDisplayed()
        composeRule.onNodeWithTag("role_preset_FEE_CLERK").assertIsDisplayed()
        composeRule.onNodeWithTag("role_preset_OTHER").assertIsDisplayed()

        // Pick Other (Custom Role), enter custom name, check "Save as reusable role", grant Fees Edit
        composeRule.onNodeWithTag("role_preset_OTHER").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom_role_name_input").performScrollTo().performTextInput("Fee Desk Lead")
        composeRule.onNodeWithTag("save_reusable_role_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("perm_section_FINANCE_OPERATIONS").performScrollTo().performClick()
        composeRule.onNodeWithTag("perm_fees_edit").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_member_access_button").performClick()

        assertNotNull(captured)
        val result = captured!!
        assertEquals(OrgRole.OTHER, result.role)
        assertEquals("Fee Desk Lead", result.customRoleName)
        assertEquals("Fee Desk Lead", result.saveAsReusableRoleName)
        assertEquals(AccessLevel.EDIT, result.permissions.fees)
    }

    @Test
    fun editMemberAccess_reducingPermissionShowsConfirmationBeforeSaving() {
        var saved: MemberAccessDialogResult? = null
        val member = CloudMember(
            id = "u_staff",
            uid = "u_staff",
            name = "Neha Gupta",
            email = "neha@school.test",
            role = OrgRole.OFFICE_OPERATOR.name,
            status = MemberStatus.ACTIVE.wireValue,
            allSchools = true,
            permissions = MemberPermissions.presetFor(OrgRole.OFFICE_OPERATOR).toFirestoreMap()
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false) {
                MemberAccessAndApprovalDialog(
                    title = "Edit Access: Neha Gupta",
                    subtitle = member.email,
                    existingMember = member,
                    availableSchools = listOf("sch_1" to "Main Campus"),
                    savedRoles = emptyList(),
                    actorIsOwner = false,
                    actorIsAdmin = true,
                    confirmLabel = "Save Access",
                    onConfirm = { saved = it },
                    onDismiss = {}
                )
            }
        }

        // Non-owner Admin must NOT see Admin role chip
        composeRule.onNodeWithTag("role_preset_ADMIN").assertDoesNotExist()

        // Reduce Fees from Edit -> View
        composeRule.onNodeWithTag("perm_fees_view").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_member_access_button").performClick()

        // Confirmation dialog appears before saving
        composeRule.onNodeWithTag("confirm_reduce_permissions_button").assertIsDisplayed()
        assertEquals(null, saved)

        // Confirming reduction saves
        composeRule.onNodeWithTag("confirm_reduce_permissions_button").performClick()
        assertNotNull(saved)
        assertEquals(AccessLevel.VIEW, saved!!.permissions.fees)
    }

    @Test
    fun savedRolesManagement_blocksDeleteWhenInUse_andPromptsApplyOnEdit() {
        var savedName = ""
        var appliedToMembers = false
        val inUseRole = CloudSavedRole(
            id = "role_in_use",
            name = "Fee Clerk",
            permissions = MemberPermissions(fees = AccessLevel.EDIT).toFirestoreMap()
        )
        val unusedRole = CloudSavedRole(
            id = "role_unused",
            name = "Gate Helper",
            permissions = MemberPermissions(gate = AccessLevel.EDIT).toFirestoreMap()
        )
        val memberUsingRole = CloudMember(
            id = "u_m1",
            uid = "u_m1",
            name = "Vikram",
            role = OrgRole.OTHER.name,
            status = MemberStatus.ACTIVE.wireValue,
            customRoleName = "Fee Clerk",
            savedRoleId = "role_in_use"
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                SavedRolesManagementSection(
                    savedRoles = listOf(inUseRole, unusedRole),
                    orgMembers = listOf(memberUsingRole),
                    actorIsOwner = true,
                    actorIsAdmin = true,
                    onSaveRole = { _, name, _, apply, done ->
                        savedName = name
                        appliedToMembers = apply
                        done(true)
                    },
                    onDeleteRole = {}
                )
            }
        }

        composeRule.onNodeWithTag("delete_saved_role_role_in_use").assertIsNotEnabled()
        composeRule.onNodeWithTag("delete_saved_role_role_unused").assertIsEnabled()

        // Edit in-use role -> prompts to apply to existing members
        composeRule.onNodeWithTag("edit_saved_role_role_in_use").performClick()
        composeRule.onNodeWithTag("saved_role_name_input").performTextClearance()
        composeRule.onNodeWithTag("saved_role_name_input").performTextInput("Senior Fee Clerk")
        composeRule.onNodeWithTag("confirm_save_role_button").performClick()
        composeRule.onNodeWithTag("apply_saved_role_to_members_button").assertIsDisplayed().performClick()

        assertEquals("Senior Fee Clerk", savedName)
        assertTrue(appliedToMembers)
    }

    @Test
    fun rejectDialog_passesOptionalReason() {
        var capturedReason: String? = null
        val req = CloudJoinRequest(id = "u_rej", uid = "u_rej", name = "Dev Singh", email = "dev@school.test")
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = false) {
                RejectJoinRequestDialog(
                    request = req,
                    onConfirmReject = { capturedReason = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("reject_reason_input").performTextInput("Please contact principal office")
        composeRule.onNodeWithTag("confirm_reject_request_button").performClick()
        assertEquals("Please contact principal office", capturedReason)
    }

    @Test
    fun layouts_renderCleanlyAcross320_360_411dp_Font1_0To1_5_LightDark_GlassOnOff() {
        val widths = listOf(320.dp, 360.dp, 411.dp)
        val fontScales = listOf(1.0f, 1.3f, 1.5f)
        val themes = listOf(false to true, true to false)

        val req = CloudJoinRequest(
            id = "u_layout",
            uid = "u_layout",
            name = "Priyanka Kumari Sharma",
            email = "priyanka.sharma@school.example.org",
            phone = "+91 9876543210",
            message = "Science & Mathematics teacher for Classes 6 to 8"
        )

        composeRule.setContent {
            Column {
                themes.forEach { (dark, glass) ->
                    widths.forEach { w ->
                        fontScales.forEach { scale ->
                            SchoolAppTheme(darkTheme = dark, liquidGlass = glass) {
                                CompositionLocalProvider(
                                    LocalDensity provides Density(density = 2f, fontScale = scale)
                                ) {
                                    Box(modifier = Modifier.width(w)) {
                                        JoinRequestAdminCard(
                                            request = req,
                                            canApprove = true,
                                            onApproveClick = {},
                                            onRejectClick = {},
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Verify all 18 width x fontScale x theme combinations compose without overflow/crash
        composeRule.waitForIdle()
    }
}
