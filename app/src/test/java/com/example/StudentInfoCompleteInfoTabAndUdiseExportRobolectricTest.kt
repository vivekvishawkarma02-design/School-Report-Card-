package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AccessLevel
import com.example.domain.DuplicateConfidence
import com.example.domain.DuplicateStudentMatch
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentLifecycle
import com.example.ui.DuplicateStudentWarningDialog
import com.example.ui.FilterSelection
import com.example.ui.SchoolUiState
import com.example.ui.StudentProfileTab
import com.example.ui.UdiseExportScreen
import com.example.ui.UnifiedStudentProfileScreen
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class StudentInfoCompleteInfoTabAndUdiseExportRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleStudent(
        id: Long = 101L,
        admNo: String = "ADM-101",
        name: String = "Aarav Sharma",
        className: String = "5",
        section: String = "A"
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        classId = 10L,
        session = "2026-27",
        admNo = admNo,
        name = name,
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-05-12",
        mobile = "9876543210",
        address = "12 Civil Lines, Lucknow",
        className = className,
        section = section,
        rollNo = 7,
        admissionDate = "2024-04-01",
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private fun buildUiState(
        student: StudentEntity = sampleStudent(),
        role: OrgRole = OrgRole.OWNER,
        perms: MemberPermissions = MemberPermissions.presetFor(role),
        infoMap: Map<String, StudentInfoRecord> = mapOf(
            "stu_101" to StudentInfoRecord(
                studentId = "stu_101",
                schoolId = "sch_1",
                pen = "12345678901",
                apaarId = "123456789012",
                aadhaarLast4 = "7890",
                aadhaarOnFile = true,
                gender = "MALE",
                motherTongue = "Hindi",
                socialCategory = "GENERAL",
                district = "Lucknow",
                pincode = "226001"
            )
        )
    ): SchoolUiState {
        val school = SchoolEntity(id = 1L, name = "Sunrise Academy")
        return SchoolUiState(
            isInitialized = true,
            schools = listOf(school),
            schoolClasses = listOf(SchoolClassEntity(id = 10L, schoolId = 1L, classGroupId = 1L, name = "5", sortOrder = 1)),
            allStudents = listOf(student),
            schoolDocIdByLongId = mapOf(1L to "sch_1"),
            studentDocIdByLongId = mapOf(student.id to "stu_101"),
            filter = FilterSelection(schoolId = 1L, session = "2026-27", className = "5", section = "A"),
            activeOrg = CloudOrganisation(id = "org1", name = "Sunrise Trust", code = "sunrise"),
            currentMember = CloudMember(
                id = "m1",
                uid = "uid_1",
                name = "Principal",
                role = role.name,
                status = "active",
                allSchools = true,
                permissions = perms.toFirestoreMap()
            ),
            studentInfoByDocId = infoMap,
            studentInfoLoadedSchools = setOf("sch_1"),
            phase10HindiLabels = false
        )
    }

    @Test
    fun unifiedStudentProfile_opensDirectlyToCompleteInfoTab_masksAadhaarByDefaultAndTogglesAtLargeFontScale() {
        val student = sampleStudent()
        val state = buildUiState(student)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    AppFeedbackHost(controller = FeedbackController()) {
                        UnifiedStudentProfileScreen(
                            studentId = student.id,
                            uiState = state,
                            viewModel = null,
                            initialTab = StudentProfileTab.COMPLETE_INFO,
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_complete_info_tab_content").assertIsDisplayed()
        composeRule.onNodeWithTag("complete_info_aadhaar_last4_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("complete_info_aadhaar_last4_input").assertTextContains("•••• •••• 7890")

        // When AppLock is disabled, tapping eye icon toggles between masked and plain last-4
        composeRule.onNodeWithTag("complete_info_aadhaar_eye_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("complete_info_aadhaar_last4_input").assertTextContains("7890")

        composeRule.onNodeWithTag("complete_info_aadhaar_eye_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("complete_info_aadhaar_last4_input").assertTextContains("•••• •••• 7890")
    }

    @Test
    fun duplicateWarningDialog_requiresTwoTapConfirmationForStrongMatch() {
        val student = sampleStudent()
        var confirmedCreate = false
        var openedExisting: StudentEntity? = null

        val match = DuplicateStudentMatch(
            existingStudent = student,
            confidence = DuplicateConfidence.STRONG,
            score = 95,
            reasonsEn = listOf("Exact name match", "Same DOB"),
            reasonsHi = listOf("नाम मेल खाता है", "समान जन्म तिथि")
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    DuplicateStudentWarningDialog(
                        matches = listOf(match),
                        isHindi = false,
                        onOpenExistingStudent = { openedExisting = it },
                        onConfirmCreateAnyway = { confirmedCreate = true },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Before ticking confirmation checkbox, tapping confirm button must NOT invoke onConfirmCreateAnyway
        composeRule.onNodeWithTag("duplicate_warning_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(false, confirmedCreate)

        // Tap Step 1 checkbox row, then Step 2 confirm button
        composeRule.onNodeWithTag("duplicate_strong_override_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("duplicate_warning_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertTrue("2-tap confirmation must allow saving after explicit override tick", confirmedCreate)

        // Verify Open Existing callback
        composeRule.onNodeWithTag("duplicate_open_existing_btn_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(student.id, openedExisting?.id)
    }

    @Test
    fun udiseExportScreen_dpdpDialogGuardsAadhaarLast4_fixDeepLinks_andRoleGateBlocksUnauthorized() {
        val incompleteStudent = sampleStudent(id = 101L, admNo = "ADM-101")
        val ownerState = buildUiState(
            student = incompleteStudent,
            infoMap = mapOf(
                "stu_101" to StudentInfoRecord(
                    studentId = "stu_101",
                    schoolId = "sch_1",
                    gender = "MALE",
                    district = "" // missing district -> flagged in validation
                )
            )
        )
        var fixedStudent: StudentEntity? = null

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    AppFeedbackHost(controller = FeedbackController()) {
                        UdiseExportScreen(
                            uiState = ownerState,
                            viewModel = null,
                            onFixStudent = { fixedStudent = it },
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("udise_export_root").assertIsDisplayed()

        // Tap Fix on flagged student -> triggers deep-link callback
        composeRule.onNodeWithTag("udise_export_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("udise_fix_ADM-101"))
        composeRule.onNodeWithTag("udise_fix_ADM-101").performClick()
        composeRule.waitForIdle()
        assertEquals(incompleteStudent.id, fixedStudent?.id)

        // Tapping Aadhaar Last 4 column opens DPDP confirmation dialog before opting in
        composeRule.onNodeWithTag("udise_export_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("udise_col_aadhaarLast4"))
        composeRule.onNodeWithTag("udise_col_aadhaarLast4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("udise_dpdp_cancel_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("udise_dpdp_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("udise_dpdp_confirm_btn").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("udise_export_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("udise_columns_section_header"))
        composeRule.onNodeWithText("Aadhaar Last-4 ON", substring = true).assertIsDisplayed()
    }

    @Test
    fun udiseExportScreen_showsAccessDeniedForTeacherWithoutStudentsEdit() {
        val teacherState = buildUiState(
            role = OrgRole.TEACHER,
            perms = MemberPermissions(students = AccessLevel.NONE, marks = AccessLevel.EDIT)
        )

        composeRule.setContent {
            SchoolAppTheme {
                AppFeedbackHost(controller = FeedbackController()) {
                    UdiseExportScreen(
                        uiState = teacherState,
                        viewModel = null,
                        onFixStudent = {},
                        onBack = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("udise_export_denied_empty").assertIsDisplayed()
    }
}
