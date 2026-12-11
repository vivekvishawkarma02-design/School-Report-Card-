package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.domain.AccessLevel
import com.example.domain.ChildParentLinkState
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentLinkBootstrapStep
import com.example.domain.ParentLinkMappedError
import com.example.domain.ParentLinkOperation
import com.example.domain.ParentLinkRecoveryAction
import com.example.domain.ParentLinkSelfTestReport
import com.example.domain.ParentLinkSelfTestStatus
import com.example.domain.ParentLinkSelfTestStepId
import com.example.domain.ParentLinkSelfTestStepResult
import com.example.domain.StudentLifecycle
import com.example.ui.ParentLinkSelfTestScreen
import com.example.ui.SchoolUiState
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
class ParentLinkingL2RobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleStudent = StudentEntity(
        id = 10L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-04-12",
        mobile = "9876543210",
        address = "45 Civil Lines",
        className = "5th",
        section = "A",
        rollNo = 7,
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private val ownerMember = CloudMember(
        id = "uid_owner_123456",
        uid = "uid_owner_123456",
        name = "School Owner",
        role = OrgRole.OWNER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        schools = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
    )

    private val teacherNoSettingsMember = CloudMember(
        id = "uid_teacher_123456",
        uid = "uid_teacher_123456",
        name = "Teacher One",
        role = OrgRole.TEACHER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = false,
        schools = listOf("sch_123456"),
        permissions = MemberPermissions(
            attendance = AccessLevel.EDIT,
            settings = AccessLevel.NONE
        ).toFirestoreMap()
    )

    private fun buildAllPassedReport(): ParentLinkSelfTestReport {
        val steps = listOf(
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_A_SESSION_MEMBERSHIP,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/members/uid_…",
                detailEn = "Member ACTIVE, role=OWNER",
                detailHi = "सदस्य ACTIVE, भूमिका=OWNER",
                readsUsed = 2
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_B_READ_CHILD_SUMMARY,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/childSummaries/stu_…",
                detailEn = "Summary exists (status=ACTIVE, guardians=1/4)",
                detailHi = "सारांश उपलब्ध (status=ACTIVE, अभिभावक=1/4)",
                readsUsed = 1
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/childSummaries/stu_…",
                detailEn = "Wrote 1,820 B preserving guardianUids",
                detailHi = "guardianUids सुरक्षित रखते हुए 1,820 B लिखा गया",
                writesUsed = 1
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_D_QUERY_PARENT_LINK_CODES,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/parentLinkCodes?childKey=stu_…",
                detailEn = "1 active code found",
                detailHi = "1 सक्रिय कोड मिला",
                readsUsed = 1
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_E_CREATE_TEMP_CODE,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/parentLinkCodes/T9X8…",
                detailEn = "Created 10-min test code T9X8… and verified read-back",
                detailHi = "10-मिनट परीक्षण कोड T9X8… बनाया और सत्यापित किया",
                readsUsed = 1,
                writesUsed = 1
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_F_REVOKE_TEMP_CODE,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/parentLinkCodes/T9X8…",
                detailEn = "Revoked temporary test code T9X8… (revoked=true, usesLeft=0)",
                detailHi = "परीक्षण कोड T9X8… तुरंत रद्द किया गया",
                writesUsed = 1
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_G_COLLECTION_GROUP_CHECK,
                status = ParentLinkSelfTestStatus.SKIPPED,
                maskedPath = "/{path=**}/childSummaries?guardianUids=uid_…",
                detailEn = "Skipped: Owner UID is not in guardianUids (expected)",
                detailHi = "छोड़ा गया: Owner UID guardianUids में नहीं है (अपेक्षित)",
                readsUsed = 1
            )
        )
        return ParentLinkSelfTestReport(
            maskedUserUid = "uid_…",
            maskedOrgId = "org_…",
            maskedSchoolId = "sch_…",
            maskedChildKey = "stu_…",
            roleLabel = "OWNER",
            modulePermissionsSummary = "OWNER (all modules edit)",
            steps = steps,
            totalReads = 6,
            totalWrites = 3,
            revokeCleanupFailedLoudWarning = false,
            isRunning = false,
            completedAtMs = 1_796_800_000_000L
        )
    }

    @Test
    fun `ParentLinkSelfTestScreen renders 7 steps, pass banner, ReadMeter and WriteMeter counts, and 48dp action buttons`() {
        var runClickedStudent: StudentEntity? = null
        val uiState = SchoolUiState(
            allStudents = listOf(sampleStudent),
            currentMember = ownerMember,
            phase10HindiLabels = false
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                Box(modifier = Modifier.height(900.dp)) {
                    ParentLinkSelfTestScreen(
                        uiState = uiState,
                        initialStudent = sampleStudent,
                        initialReportOverride = buildAllPassedReport(),
                        onRunTestOverride = { runClickedStudent = it },
                        onBack = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("parent_link_self_test_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_self_test_overall_pass_box").assertIsDisplayed()
        composeRule.onNodeWithText("ReadMeter: 6 • WriteMeter: 3").assertIsDisplayed()

        // Verify >= 48dp touch targets on Run, Copy, Share buttons
        val runBounds = composeRule.onNodeWithTag("parent_link_self_test_run_button").getUnclippedBoundsInRoot()
        assertTrue("Run button height ${runBounds.height} must be >= 48.dp", runBounds.height >= 48.dp)
        val copyBounds = composeRule.onNodeWithTag("parent_link_self_test_copy_button").getUnclippedBoundsInRoot()
        assertTrue("Copy button height ${copyBounds.height} must be >= 48.dp", copyBounds.height >= 48.dp)
        val shareBounds = composeRule.onNodeWithTag("parent_link_self_test_share_button").getUnclippedBoundsInRoot()
        assertTrue("Share button height ${shareBounds.height} must be >= 48.dp", shareBounds.height >= 48.dp)

        // Click Run -> invokes callback with selected student
        composeRule.onNodeWithTag("parent_link_self_test_run_button").performClick()
        assertEquals(10L, runClickedStudent?.id)

        // Click Copy -> copies privacy-safe report to clipboard
        composeRule.onNodeWithTag("parent_link_self_test_copy_button").performClick()
    }

    @Test
    fun `ParentLinkSelfTestScreen at 320dp and fontScale 1_3 in Hindi shows failing step, error code, hint, and loud revoke warning`() {
        val failedSteps = listOf(
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_A_SESSION_MEMBERSHIP,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/members/uid_…",
                readsUsed = 2
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_B_READ_CHILD_SUMMARY,
                status = ParentLinkSelfTestStatus.PASSED,
                maskedPath = "organisations/org_…/childSummaries/stu_…",
                readsUsed = 1
            ),
            ParentLinkSelfTestStepResult(
                step = ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY,
                status = ParentLinkSelfTestStatus.FAILED,
                maskedPath = "organisations/org_…/childSummaries/stu_…",
                errorCode = "PERMISSION_DENIED",
                errorMessage = "PERMISSION_DENIED: Missing or insufficient permissions.",
                hintEn = "Check that latest firestore.rules are deployed and your member doc is ACTIVE.",
                hintHi = "जाँचें कि नवीनतम firestore.rules डिप्लॉय हैं और आपका सदस्य दस्तावेज़ ACTIVE है।",
                writesUsed = 1
            )
        )
        val failedReport = ParentLinkSelfTestReport(
            maskedUserUid = "uid_…",
            maskedOrgId = "org_…",
            maskedSchoolId = "sch_…",
            maskedChildKey = "stu_…",
            roleLabel = "OWNER",
            modulePermissionsSummary = "OWNER (all modules edit)",
            steps = failedSteps,
            totalReads = 3,
            totalWrites = 1,
            revokeCleanupFailedLoudWarning = true,
            isRunning = false,
            completedAtMs = 1_796_800_000_000L
        )
        val uiState = SchoolUiState(
            allStudents = listOf(sampleStudent),
            currentMember = ownerMember,
            phase10HindiLabels = true
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                SchoolAppTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(320.dp).height(1100.dp)) {
                        ParentLinkSelfTestScreen(
                            uiState = uiState,
                            initialStudent = sampleStudent,
                            initialReportOverride = failedReport,
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("parent_link_self_test_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("parent_link_self_test_revoke_warning_box"))
        composeRule.onNodeWithTag("parent_link_self_test_revoke_warning_box").assertIsDisplayed()

        composeRule.onNodeWithTag("parent_link_self_test_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("parent_link_self_test_overall_fail_box"))
        composeRule.onNodeWithTag("parent_link_self_test_overall_fail_box").assertIsDisplayed()

        composeRule.onNodeWithTag("parent_link_self_test_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("parent_link_self_test_step_c"))
        composeRule.onNodeWithTag("parent_link_self_test_step_error_c").assertIsDisplayed()

        // Verify real FirebaseFirestoreException mapping under Robolectric (where SparseArray is active)
        val realFsEx = com.google.firebase.firestore.FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val mapped = com.example.domain.ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.CREATE_CODE,
            throwable = realFsEx,
            rawPathOverride = "organisations/org_sunrise/parentLinkCodes/K7M2P9QX"
        )
        assertEquals("PERMISSION_DENIED", mapped.firestoreCodeName)
        assertEquals("organisations/org_…/parentLinkCodes/K7M2…", mapped.maskedPath)
    }

    @Test
    fun `ParentLinkSelfTestScreen restricts access for non-Owner without Settings edit permission`() {
        val uiState = SchoolUiState(
            allStudents = listOf(sampleStudent),
            currentMember = teacherNoSettingsMember,
            phase10HindiLabels = false
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                Box(modifier = Modifier.height(700.dp)) {
                    ParentLinkSelfTestScreen(
                        uiState = uiState,
                        onBack = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("parent_link_self_test_restricted_box").assertIsDisplayed()
        assertEquals(
            0,
            composeRule.onAllNodesWithTag("parent_link_self_test_run_button").fetchSemanticsNodes().size
        )
    }

    @Test
    fun `StudentProfileParentAppCardContent renders 5-state machine, Last synced, 2-step bootstrap, and inline error recovery actions at 320dp fontScale 1_3`() {
        var createSummaryClicked = false
        var openSelfTestClicked = false

        val mappedError = ParentLinkMappedError(
            operation = ParentLinkOperation.GET_SUMMARY,
            firestoreCodeName = "NOT_FOUND",
            maskedPath = "organisations/org_…/childSummaries/stu_…",
            messageEn = "Parent summary document has not been created yet for this student.",
            messageHi = "इस छात्र के लिए अभी तक अभिभावक सारांश (childSummary) नहीं बना है।",
            hintEn = "Tap 'Create summary now' below to publish this student's parent summary immediately.",
            hintHi = "इस छात्र का सारांश तुरंत प्रकाशित करने के लिए नीचे 'अभी सारांश बनाएँ' दबाएँ।",
            recoveryAction = ParentLinkRecoveryAction.CREATE_SUMMARY_NOW
        )

        val stateWithErrorAndBootstrap = ChildParentLinkState(
            childKey = "stu_10",
            guardianUids = emptyList(),
            activeCodes = emptyList(),
            summaryExists = false,
            updatedAtMs = 1_796_800_000_000L,
            lastError = mappedError,
            bootstrapStep = ParentLinkBootstrapStep.PREPARING_PARENT_DATA
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                SchoolAppTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(320.dp)) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            StudentProfileParentAppCardContent(
                                studentName = "Aarav Sharma",
                                classSectionLabel = "5th-A",
                                schoolDisplayName = "Sunrise Public School",
                                isStudentActive = true,
                                linkState = stateWithErrorAndBootstrap,
                                isLoading = false,
                                canGenerateCode = true,
                                canRemoveGuardian = true,
                                isHindi = false,
                                onRefresh = {},
                                onCreateLinkCode = {},
                                onCopyCode = {},
                                onShareCodeWhatsApp = {},
                                onRevokeCode = {},
                                onRemoveGuardian = {},
                                canWriteSummary = true,
                                isOwnerOrAdmin = true,
                                onCreateSummaryNow = { createSummaryClicked = true },
                                onOpenSelfTest = { openSelfTestClicked = true }
                            )
                        }
                    }
                }
            }
        }

        // State badge + Last synced line
        composeRule.onNodeWithTag("parent_app_status_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_app_last_synced_text").assertIsDisplayed()

        // Inline error box + "Create summary now" + "Run Parent link check" buttons >= 48dp
        composeRule.onNodeWithTag("parent_app_error_box").performScrollTo().assertIsDisplayed()
        val createSummaryBtn = composeRule.onNodeWithTag("parent_error_create_summary_btn").performScrollTo().assertIsDisplayed()
        assertTrue(createSummaryBtn.getUnclippedBoundsInRoot().height >= 48.dp)
        createSummaryBtn.performClick()
        assertTrue(createSummaryClicked)

        val selfTestBtn = composeRule.onNodeWithTag("parent_error_open_self_test_btn").performScrollTo().assertIsDisplayed()
        assertTrue(selfTestBtn.getUnclippedBoundsInRoot().height >= 48.dp)
        selfTestBtn.performClick()
        assertTrue(openSelfTestClicked)
    }

    @Test
    fun `StudentProfileParentAppCardContent displays determinate 2-step bootstrap text when isLoading is true`() {
        val stateBootstrapping = ChildParentLinkState(
            childKey = "stu_10",
            summaryExists = false,
            bootstrapStep = ParentLinkBootstrapStep.PREPARING_PARENT_DATA
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                StudentProfileParentAppCardContent(
                    studentName = "Aarav Sharma",
                    classSectionLabel = "5th-A",
                    schoolDisplayName = "Sunrise Public School",
                    isStudentActive = true,
                    linkState = stateBootstrapping,
                    isLoading = true,
                    canGenerateCode = true,
                    canRemoveGuardian = true,
                    isHindi = false,
                    onRefresh = {},
                    onCreateLinkCode = {},
                    onCopyCode = {},
                    onShareCodeWhatsApp = {},
                    onRevokeCode = {},
                    onRemoveGuardian = {}
                )
            }
        }

        composeRule.onNodeWithTag("parent_app_loading_inline").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_app_bootstrap_step_text").assertIsDisplayed()
        composeRule.onNodeWithText("Step 1/2: Preparing parent data…").assertIsDisplayed()
    }

    @Test
    fun `ParentLinkSelfTestScreen renders M8 ParentSummaryHealthCard with last published time, doc size KB, truncated status, and recent triggers in Hindi at 320dp fontScale 1_3`() {
        val sampleDiag = com.example.data.cloud.ChildSummaryChildDiagnostics(
            childKey = "stu_10",
            lastPublishedAtMs = 1_796_800_000_000L,
            lastDocumentBytes = 4_608,
            lastTruncated = false,
            recentTriggers = listOf(
                com.example.data.cloud.ChildSummaryTriggerEvent(
                    trigger = com.example.domain.ChildSummaryTrigger.FEES,
                    timestampMs = 1_796_800_000_000L,
                    outcome = "WRITTEN"
                ),
                com.example.data.cloud.ChildSummaryTriggerEvent(
                    trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                    timestampMs = 1_796_799_000_000L,
                    outcome = "UNCHANGED"
                )
            )
        )
        val uiState = SchoolUiState(
            allStudents = listOf(sampleStudent),
            currentMember = ownerMember,
            phase10HindiLabels = true
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                SchoolAppTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(320.dp).height(1100.dp)) {
                        ParentLinkSelfTestScreen(
                            uiState = uiState,
                            initialStudent = sampleStudent,
                            childDiagnosticsOverride = sampleDiag,
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("parent_link_self_test_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("parent_link_summary_health_card"))
        composeRule.onNodeWithTag("parent_link_summary_health_card").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_summary_health_published").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_summary_health_size").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_summary_health_truncated").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_summary_health_triggers").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_summary_trigger_row_0").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_link_summary_trigger_row_1").assertIsDisplayed()
    }
}
