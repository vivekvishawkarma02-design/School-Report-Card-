package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.LaunchSuiteFlagValues
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.ui.SchoolUiState
import com.example.ui.StudentQuickDeskDialog
import com.example.ui.theme.SchoolAppTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuickDeskFeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        LaunchSuiteFeatureFlags.resetForTest()
    }

    private fun sampleState(student: StudentEntity, receipt: FeeReceiptRecord): SchoolUiState =
        SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Model Academy")),
            activeOrg = CloudOrganisation(id = "org1", name = "Model Trust", code = "model"),
            currentMember = CloudMember(
                id = "m1",
                uid = "u1",
                name = "Principal",
                role = OrgRole.OWNER.name,
                status = "active",
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            allStudents = listOf(student),
            feeReceipts = listOf(receipt)
        )

    private val sampleStudent = StudentEntity(
        id = 5L,
        schoolId = 1L,
        session = "2026-27",
        admNo = "ADM-50",
        name = "Diya Verma",
        fatherName = "Suresh Verma",
        motherName = "Kavita Verma",
        dob = "2015-03-10",
        mobile = "9876500000",
        address = "Line 2",
        className = "7th",
        section = "B",
        rollNo = 9
    )

    private val sampleReceipt = FeeReceiptRecord(
        id = "r1",
        schoolId = "school_1",
        session = "2026-27",
        receiptNumber = "RCP-2026-01",
        deviceNodeCode = "D1",
        sequenceNo = 1,
        receiptDateIso = "2026-12-25",
        studentId = "stu_5",
        studentName = "Diya Verma",
        studentAdmNo = "ADM-50",
        fatherName = "Suresh Verma",
        className = "7th",
        section = "B",
        rollNo = 9,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l1",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "APR",
                headKey = "TUITION",
                title = "Tuition",
                quantity = 1,
                unitPrice = 1500,
                lineGrossAmount = 1500
            )
        ),
        totalBeforeConcession = 1500,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionInputValue = 0.0,
        concessionAmount = 0,
        concessionRemark = "",
        concessionGivenByName = "",
        concessionApprovedByAdminUid = "",
        concessionApprovedByAdminName = "",
        netPayableAmount = 1500,
        amountPaid = 1500,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.UPI,
        paymentNote = "UTR123",
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u1",
        receivedByName = "Admin",
        issuedAtMs = 1766628000000L
    )

    @Test
    fun `StudentQuickDeskDialog hides houses when flag OFF and verifies receipt`() {
        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(housesClubsEnabled = false))
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            SchoolAppTheme {
                StudentQuickDeskDialog(
                    uiState = sampleState(sampleStudent, sampleReceipt),
                    offlinePrefs = prefs,
                    initialStudent = sampleStudent,
                    isHindi = false,
                    onCollectFee = {},
                    onOpenStudentProfile = {},
                    onOpenTransport = {},
                    onOpenGatePass = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("quick_desk_student_summary").assertIsDisplayed()
        composeRule.onAllNodesWithTag("quick_desk_house_red").assertCountEquals(0)
        composeRule.onNodeWithTag("quick_desk_tab_verify").performClick()
        composeRule.onNodeWithTag("quick_desk_verify_input").performTextInput("RCP-2026-01")
        composeRule.onNodeWithTag("quick_desk_verify_result").assertIsDisplayed()
    }

    @Test
    fun `StudentQuickDeskDialog shows Houses and Clubs when flag ON`() {
        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(housesClubsEnabled = true))
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            SchoolAppTheme {
                StudentQuickDeskDialog(
                    uiState = sampleState(sampleStudent, sampleReceipt),
                    offlinePrefs = prefs,
                    initialStudent = sampleStudent,
                    isHindi = false,
                    onCollectFee = {},
                    onOpenStudentProfile = {},
                    onOpenTransport = {},
                    onOpenGatePass = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("quick_desk_house_red").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_desk_club_science").performScrollTo().assertIsDisplayed()
    }
}
