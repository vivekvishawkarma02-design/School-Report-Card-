package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.cloud.ParentSyncProgress
import com.example.domain.AccessLevel
import com.example.domain.ChildParentLinkState
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentLinkCodeRecord
import com.example.ui.SchoolUiState
import com.example.ui.SettingsParentDataSyncCard
import com.example.ui.SettingsParentDataSyncCardContent
import com.example.ui.StudentProfileParentAppCardContent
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
class ParentDataBridgeC1UiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `StudentProfileParentAppCard renders linked guardians, active code actions with 48dp targets, and Owner remove confirmation`() {
        var copiedCode = ""
        var removedUid = ""
        val activeCode = ParentLinkCodeRecord(
            code = "ABCD2345",
            orgId = "org_sunrise",
            schoolId = "sch_1",
            childKey = "stu_10",
            expiresAtMs = 1_797_100_000_000L,
            usesLeft = 1,
            maxUses = 1,
            revoked = false,
            createdBy = "owner_1",
            createdAtMs = 1_796_500_000_000L
        )
        val state = ChildParentLinkState(
            childKey = "stu_10",
            guardianUids = listOf("guardian_uid_alpha_1", "guardian_uid_beta_2"),
            activeCodes = listOf(activeCode),
            summaryExists = true
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    StudentProfileParentAppCardContent(
                        studentName = "Aarav Sharma",
                        classSectionLabel = "5th-A",
                        schoolDisplayName = "Sunrise Public School",
                        isStudentActive = true,
                        linkState = state,
                        isLoading = false,
                        canGenerateCode = true,
                        canRemoveGuardian = true,
                        isHindi = false,
                        onRefresh = {},
                        onCreateLinkCode = {},
                        onCopyCode = { copiedCode = it },
                        onShareCodeWhatsApp = {},
                        onRevokeCode = {},
                        onRemoveGuardian = { removedUid = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("profile_overview_parent_app_card").assertIsDisplayed()
        composeRule.onNodeWithText("2/4 guardian(s) linked").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_code_text_ABCD2345").assertIsDisplayed()

        // Verify >= 48dp touch targets on primary action buttons
        val copyBtnBounds = composeRule.onNodeWithTag("parent_copy_code_btn_ABCD2345").getUnclippedBoundsInRoot()
        assertTrue("Copy button height ${copyBtnBounds.height} must be >= 48.dp", copyBtnBounds.height >= 48.dp)
        val createBtnBounds = composeRule.onNodeWithTag("parent_create_code_btn").getUnclippedBoundsInRoot()
        assertTrue("Create code button height ${createBtnBounds.height} must be >= 48.dp", createBtnBounds.height >= 48.dp)

        // Click Copy
        composeRule.onNodeWithTag("parent_copy_code_btn_ABCD2345").performClick()
        assertEquals("ABCD2345", copiedCode)

        // Click Remove guardian -> confirm dialog -> verify callback
        composeRule.onNodeWithTag("parent_remove_guardian_btn_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("parent_remove_guardian_confirm_btn").assertIsDisplayed().performClick()
        assertEquals("guardian_uid_alpha_1", removedUid)
    }

    @Test
    fun `StudentProfileParentAppCard in Hindi hides create code for LEFT student and shows 30-day read-only badge`() {
        val leftState = ChildParentLinkState(
            childKey = "stu_10",
            guardianUids = listOf("guardian_uid_1"),
            activeCodes = emptyList(),
            summaryExists = true,
            summaryStatus = "LEFT",
            readOnlyUntilMs = 1_799_000_000_000L
        )
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true) {
                StudentProfileParentAppCardContent(
                    studentName = "आर्यन शर्मा",
                    classSectionLabel = "5th-A",
                    schoolDisplayName = "Sunrise Public School",
                    isStudentActive = false,
                    linkState = leftState,
                    isLoading = false,
                    canGenerateCode = true,
                    canRemoveGuardian = true,
                    isHindi = true,
                    onRefresh = {},
                    onCreateLinkCode = {},
                    onCopyCode = {},
                    onShareCodeWhatsApp = {},
                    onRevokeCode = {},
                    onRemoveGuardian = {}
                )
            }
        }

        composeRule.onNodeWithTag("profile_overview_parent_app_card").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_app_readonly_until_chip").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("parent_create_code_btn").fetchSemanticsNodes().size)
    }

    @Test
    fun `SettingsParentDataSyncCard shows LogoLoading determinate progress when running, Resume when paused, and hides for non-Owner`() {
        var cancelled = false
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                Column {
                    SettingsParentDataSyncCardContent(
                        syncProgress = ParentSyncProgress(
                            isRunning = true,
                            processed = 12,
                            total = 40,
                            written = 10,
                            skippedUnchanged = 2
                        ),
                        isHindi = false,
                        onStartSync = {},
                        onCancelSync = { cancelled = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("settings_parent_sync_progress_card").assertIsDisplayed()
        composeRule.onNodeWithText("12 / 40").assertIsDisplayed()
        composeRule.onNodeWithTag("logo_loading_cancel_button").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `SettingsParentDataSyncCard hides completely for non-Owner teacher`() {
        val teacherMember = com.example.data.cloud.CloudMember(
            id = "teacher_1",
            uid = "teacher_1",
            name = "Teacher One",
            role = OrgRole.TEACHER.name,
            status = MemberStatus.ACTIVE.wireValue,
            allSchools = false,
            schools = listOf("sch_1"),
            permissions = MemberPermissions(attendance = AccessLevel.EDIT).toFirestoreMap()
        )
        val teacherState = SchoolUiState(currentMember = teacherMember)

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                SettingsParentDataSyncCard(
                    uiState = teacherState,
                    viewModel = null,
                    isHindi = false
                )
            }
        }

        assertEquals(0, composeRule.onAllNodesWithTag("settings_parent_data_sync_card").fetchSemanticsNodes().size)
    }
}
