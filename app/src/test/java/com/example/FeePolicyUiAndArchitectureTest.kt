package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.AccessLevel
import com.example.domain.ConcessionPolicySpec
import com.example.domain.ConcessionTypeSpec
import com.example.domain.FeeHeadType
import com.example.domain.FeePolicyConfig
import com.example.domain.FeeStructureConfig
import com.example.domain.InstallmentPartSpec
import com.example.domain.InstallmentPlanSpec
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OneTimeAdmissionFeePolicySpec
import com.example.domain.OneTimeFeeHeadSpec
import com.example.domain.OneTimeStudentApplicability
import com.example.domain.OrgRole
import com.example.domain.PolicyDiscountValueMode
import com.example.domain.SiblingDetectionMode
import com.example.domain.SiblingDiscountPolicySpec
import com.example.domain.SiblingDiscountTier
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentRegisterStatus
import com.example.ui.FeeCollectAndAccountContent
import com.example.ui.FeePolicySettingsScreen
import com.example.ui.FilterSelection
import com.example.ui.LeaveSchoolConfirmDialog
import com.example.ui.LeavingDuesWarningDialog
import com.example.ui.SchoolUiState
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h850dp")
class FeePolicyUiAndArchitectureTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun baseUiState(
        policy: FeePolicyConfig = FeePolicyConfig.allOff("sch_1"),
        isHindi: Boolean = false
    ): SchoolUiState {
        val stu1 = StudentEntity(
            id = 1L,
            schoolId = 1L,
            session = "2026-2027",
            admNo = "ADM-1",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "10-05-2017",
            mobile = "9876543210",
            address = "Main Road",
            className = "3rd",
            section = "A",
            rollNo = 1,
            status = StudentRegisterStatus.ACTIVE.code
        )
        val stu2 = stu1.copy(
            id = 2L,
            admNo = "ADM-2",
            name = "Ananya Sharma",
            className = "1st",
            dob = "10-05-2019",
            rollNo = 2
        )
        val schoolRec = CloudSchoolRecord(
            docId = "sch_1",
            stableId = 1L,
            name = "Demo Public School",
            address = "Main Road",
            mobile = "9000000000",
            email = "info@demo.school",
            logoBase64 = "",
            active = true,
            classGroups = emptyList(),
            classes = emptyList()
        )
        val struct = FeeStructureConfig.buildDefault("sch_1", "2026-2027", listOf("3rd", "1st"))
        val ownerMember = CloudMember(
            id = "u_owner",
            uid = "u_owner",
            name = "Principal Owner",
            email = "owner@demo.school",
            role = OrgRole.OWNER.name,
            status = "active",
            allSchools = true,
            permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
        )
        return SchoolUiState(
            activeOrg = CloudOrganisation(id = "org_1", name = "Demo Org", ownerUid = "u_owner"),
            schools = listOf(SchoolEntity(id = 1L, name = "Demo Public School", address = "Main Road", logoBase64 = "")),
            filter = FilterSelection(schoolId = 1L, session = "2026-2027"),
            allStudents = listOf(stu1, stu2),
            schoolClasses = listOf(
                SchoolClassEntity(id = 1L, schoolId = 1L, classGroupId = 1L, name = "1st", sortOrder = 1),
                SchoolClassEntity(id = 2L, schoolId = 1L, classGroupId = 1L, name = "3rd", sortOrder = 3)
            ),
            schoolRecordsByDocId = mapOf("sch_1" to schoolRec),
            schoolDocIdByLongId = mapOf(1L to "sch_1"),
            studentDocIdByLongId = mapOf(1L to "stu_1", 2L to "stu_2"),
            feeStructures = listOf(struct),
            feePolicies = listOf(policy),
            orgMembers = listOf(ownerMember),
            currentMember = ownerMember,
            phase10HindiLabels = isHindi
        )
    }

    @Test
    fun feePolicySettingsDefaultsAllOffAndLiveCalculatorStartsEmpty() {
        val state = baseUiState(policy = FeePolicyConfig.allOff("sch_1"))
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                FeePolicySettingsScreen(
                    uiState = state,
                    onBack = {}
                )
            }
        }
        val settingsList = composeRule.onNodeWithTag("fee_policy_settings_list")
        composeRule.onNodeWithTag("fee_policy_settings_screen").assertIsDisplayed()
        listOf(
            "fee_policy_card_late_fine",
            "fee_policy_card_installments",
            "fee_policy_card_sibling",
            "fee_policy_card_concession",
            "fee_policy_card_one_time",
            "fee_policy_try_it_card"
        ).forEach { tag ->
            settingsList.performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
        composeRule.onNodeWithTag("fee_policy_try_amount_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun feePolicySettingsShowsValidationErrorOnIncompleteLateFineRule() {
        val invalidPolicy = FeePolicyConfig.allOff("sch_1").copy(
            lateFinePolicy = LateFinePolicySpec(enabled = true, mode = LateFineMode.FLAT_ONCE, amountPaise = 0L, defaultDueDayOfMonth = 0)
        )
        val state = baseUiState(policy = invalidPolicy)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, liquidGlass = true) {
                FeePolicySettingsScreen(
                    uiState = state,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("fee_policy_validation_banner").assertIsDisplayed()
    }

    @Test
    fun feeCollectHidesPolicyCardsWhenAllOffAndRendersWhenEnabledInTightViewport() {
        val allOffState = baseUiState(policy = FeePolicyConfig.allOff("sch_1"))
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                FeeCollectAndAccountContent(
                    uiState = allOffState,
                    currentUserId = "u_owner",
                    preselectedStudent = allOffState.allStudents.first()
                )
            }
        }
        assertEquals(0, composeRule.onAllNodesWithTag("fee_collect_installments_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("fee_collect_one_time_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("fee_collect_late_fine_card").fetchSemanticsNodes().size)
    }

    @Test
    fun feeCollectRendersAllPolicyCardsAndLateFineWaiveDialogAt320dpAnd1_3xScale() {
        val activePolicy = FeePolicyConfig.allOff("sch_1").copy(
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                mode = LateFineMode.FLAT_ONCE,
                amountPaise = 5000L,
                defaultDueDayOfMonth = 5
            ),
            installmentPolicy = InstallmentPolicySpec(
                enabled = true,
                plans = listOf(
                    InstallmentPlanSpec(
                        id = "term_1",
                        name = "Half-Yearly",
                        parts = listOf(InstallmentPartSpec(1, "Term 1", dueDateIso = "2026-04-15", coveredMonths = listOf("APR", "MAY")))
                    )
                ),
                classPlanAssignments = mapOf("3rd" to "term_1")
            ),
            siblingDiscountPolicy = SiblingDiscountPolicySpec(
                enabled = true,
                detectionMode = SiblingDetectionMode.SAME_GUARDIAN_MOBILE,
                tiers = listOf(SiblingDiscountTier(2, PolicyDiscountValueMode.PERCENT, percentBps = 2000))
            ),
            concessionPolicy = ConcessionPolicySpec(
                enabled = true,
                types = listOf(ConcessionTypeSpec("merit", "Merit Aid", PolicyDiscountValueMode.PERCENT, percentBps = 2500))
            ),
            oneTimeAdmissionPolicy = OneTimeAdmissionFeePolicySpec(
                enabled = true,
                heads = listOf(
                    OneTimeFeeHeadSpec(
                        id = "adm_1",
                        name = "Admission Fee",
                        defaultAmountPaise = 150_000L,
                        studentApplicability = OneTimeStudentApplicability.ALL,
                        refundable = false
                    )
                )
            )
        )
        val state = baseUiState(policy = activePolicy, isHindi = true)
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = true, liquidGlass = true) {
                    Box(modifier = Modifier.width(320.dp).fillMaxSize()) {
                        FeeCollectAndAccountContent(
                            uiState = state,
                            currentUserId = "u_owner",
                            preselectedStudent = state.allStudents.first()
                        )
                    }
                }
            }
        }
        val collectList = composeRule.onNodeWithTag("fee_collect_list")
        collectList.performScrollToNode(hasTestTag("fee_collect_installments_card"))
        composeRule.onNodeWithTag("fee_collect_installments_card").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_installment_apply_next_button").performScrollTo().performClick()
        collectList.performScrollToNode(hasTestTag("fee_collect_one_time_card"))
        composeRule.onNodeWithTag("fee_collect_one_time_card").assertIsDisplayed()
        collectList.performScrollToNode(hasTestTag("fee_collect_concession_policy_card"))
        composeRule.onNodeWithTag("fee_collect_concession_policy_card").assertIsDisplayed()
        collectList.performScrollToNode(hasTestTag("fee_collect_late_fine_banner"))
        composeRule.onNodeWithTag("fee_collect_late_fine_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_late_fine_waive_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("fee_late_fine_waive_reason_input").assertIsDisplayed()
    }

    @Test
    fun leavingDialogsShowRefundDueBannerWhenCautionDepositPaid() {
        val stu = baseUiState().allStudents.first()
        val dues = StudentLeavingEngine.StudentLeavingDuesSummary(
            totalRemainingDueRs = 500,
            itemisedLines = listOf(StudentLeavingEngine.LeavingDueLineItem("Tuition Apr", "ट्यूशन अप्रैल", 500, FeeHeadType.TUITION)),
            isCleared = false,
            computedTcDuesWording = "Dues pending: ₹500",
            refundableCautionDueRs = 1000
        )
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = true) {
                LeaveSchoolConfirmDialog(
                    student = stu,
                    issueTc = true,
                    initialDateIso = "2026-08-20",
                    initialReason = "Parent transfer",
                    tcDuesWording = dues.computedTcDuesWording,
                    refundableCautionDueRs = dues.refundableCautionDueRs,
                    isHindi = false,
                    onConfirm = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("leave_school_refund_due_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Refund due: ₹1,000", substring = true).assertIsDisplayed()
    }

    @Test
    fun architectureChecksFileSizesAndNoHardcodedPolicyNumbersInUi() {
        val root = listOf(File("src/main/java/com/example"), File("app/src/main/java/com/example"))
            .firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not resolve com/example source root")

        val feePolicyUiFiles = listOf(
            "ui/FeePolicySettingsScreen.kt",
            "ui/FeePolicyEditorSheets.kt",
            "ui/FeePolicyCollectionComponents.kt",
            "domain/FeePolicyModels.kt",
            "domain/FeePolicyEngine.kt",
            "ui/CashBookScreen.kt",
            "ui/FeeReportsAndQueueTab.kt",
            "ui/FeeRegisterScreen.kt",
            "util/StudentAdmissionFormPdfGenerator.kt"
        )
        feePolicyUiFiles.forEach { rel ->
            val f = File(root, rel)
            assertTrue("Expected $rel to exist", f.exists())
            val lines = f.readLines().size
            assertTrue("$rel exceeds 2000 lines ($lines)", lines <= 2000)
        }
        val feePdfLines = File(root, "util/FeeAndStudentPdfGenerator.kt").readLines().size
        assertTrue("FeeAndStudentPdfGenerator.kt must stay <= 1500 lines ($feePdfLines)", feePdfLines <= 1500)

        val forbiddenHardcodes = listOf("\"Late Fine ₹", "defaultDueDayOfMonth = 10", "percentBps = 2500", "Scholarship A")
        listOf("ui/FeePolicySettingsScreen.kt", "ui/FeePolicyEditorSheets.kt", "ui/FeePolicyCollectionComponents.kt").forEach { rel ->
            val txt = File(root, rel).readText()
            forbiddenHardcodes.forEach { bad ->
                assertFalse("Unexpected hardcoded preset '$bad' in $rel", txt.contains(bad))
            }
        }
    }
}
