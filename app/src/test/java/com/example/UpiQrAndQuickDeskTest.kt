package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.CircularTemplateKind
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DocumentVerifyEngine
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.MemberPermissions
import com.example.domain.OnlineClassLinkHelper
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.SchoolClubOption
import com.example.domain.SchoolHouseOption
import com.example.domain.UpiPaymentConfig
import com.example.domain.UpiPaymentEngine
import com.example.domain.VerifyDocType
import com.example.ui.SchoolUiState
import com.example.ui.SchoolUpiPaymentDialog
import com.example.ui.StudentQuickDeskDialog
import com.example.ui.theme.SchoolAppTheme
import com.example.util.CompactQrEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpiQrAndQuickDeskTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `UpiPaymentEngine validates VPA IFSC and builds deterministic NPCI URI`() {
        assertTrue(UpiPaymentEngine.isValidUpiVpa("sunrise.school@sbi"))
        assertFalse(UpiPaymentEngine.isValidUpiVpa("invalid-vpa"))
        assertTrue(UpiPaymentEngine.isValidIfsc("SBIN0001234"))
        assertFalse(UpiPaymentEngine.isValidIfsc("BADIFSC"))

        val uri = UpiPaymentEngine.buildUpiPayUri(
            config = UpiPaymentConfig(
                enabled = true,
                vpa = "sunrise.school@sbi",
                payeeName = "Sunrise Public School",
                includeAmountInQr = true
            ),
            amountRupees = 2400,
            schoolNameFallback = "School",
            studentAdmNo = "A-101"
        )
        assertNotNull(uri)
        assertTrue(uri!!.startsWith("upi://pay?pa=sunrise.school%40sbi"))
        assertTrue(uri.contains("&am=2400.00&cu=INR"))
        assertTrue(uri.contains("tn=Fee%20A-101"))
    }

    @Test
    fun `CompactQrEncoder generates valid finder timing and dark module matrix for UPI URI`() {
        val uri = "upi://pay?pa=sunrise.school%40sbi&pn=Sunrise%20School&am=1500.00&cu=INR&tn=Fee%20A101"
        val matrix = CompactQrEncoder.encodeText(uri)
        assertNotNull(matrix)
        val qr = matrix!!
        assertTrue("Expected QR matrix between 21 and 49, got ${qr.size}", qr.size in 21..49)
        // Top-left 7x7 finder outer ring
        assertTrue(qr.get(0, 0))
        assertTrue(qr.get(0, 6))
        assertTrue(qr.get(6, 0))
        assertFalse(qr.get(1, 1))
        assertTrue(qr.get(3, 3))
        // Top-right & bottom-left finder corners + dark module
        assertTrue(qr.get(0, qr.size - 1))
        assertTrue(qr.get(qr.size - 1, 0))
        assertTrue(qr.get(qr.size - 8, 8))
    }

    @Test
    fun `DocumentVerifyEngine OnlineClassLinkHelper and Grouping enums validate safely`() {
        val code1 = DocumentVerifyEngine.computeVerifyCode("org1", "sch1", VerifyDocType.FEE_RECEIPT, "RCP-01", "A-1", 1200)
        val code2 = DocumentVerifyEngine.computeVerifyCode("org1", "sch1", VerifyDocType.FEE_RECEIPT, "rcp-01", "a-1", 1200)
        assertTrue(code1.startsWith("VER-"))
        assertEquals(code1, code2)

        assertEquals(
            "https://meet.google.com/abc-defg-hij",
            OnlineClassLinkHelper.sanitizeMeetingUrl("  https://meet.google.com/abc-defg-hij ")
        )
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("http://insecure.example.com"))
        assertNull(OnlineClassLinkHelper.sanitizeMeetingUrl("javascript:alert(1)"))
        val merged = OnlineClassLinkHelper.mergeNoteAndMeetingUrl("Bring textbook", "https://meet.google.com/xyz-abcd-pqr")
        assertEquals("https://meet.google.com/xyz-abcd-pqr", OnlineClassLinkHelper.extractMeetingUrl(merged))
        assertEquals("Bring textbook", OnlineClassLinkHelper.stripMeetingLine(merged))

        assertTrue(CircularTemplateKind.entries.size >= 6)
        assertTrue(SchoolHouseOption.entries.any { it == SchoolHouseOption.RED })
        assertTrue(SchoolClubOption.entries.any { it == SchoolClubOption.SCIENCE })
    }

    @Test
    fun `SchoolUpiPaymentDialog saves VPA and displays scannable QR canvas`() {
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            SchoolAppTheme {
                SchoolUpiPaymentDialog(
                    orgId = "org_test",
                    schoolDocId = "sch_1",
                    schoolName = "Model Academy",
                    offlinePrefs = prefs,
                    studentName = "Aarav",
                    studentAdmNo = "ADM-77",
                    amountRupees = 1800,
                    canConfigureUpi = true,
                    isHindi = false,
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("school_upi_vpa_input").performTextInput("modelacademy@sbi")
        composeRule.onNodeWithTag("school_upi_confirm_btn").performClick()
        composeRule.onNodeWithTag("school_upi_qr_canvas").assertIsDisplayed()
        assertEquals("modelacademy@sbi", prefs.loadUpiPaymentConfig("org_test", "sch_1").vpa)
    }

    @Test
    fun `StudentQuickDeskDialog displays student summary and verifies offline receipt checksum`() {
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())
        val school = SchoolEntity(id = 1L, name = "Model Academy")
        val student = StudentEntity(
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
        val receipt = FeeReceiptRecord(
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
        val state = SchoolUiState(
            isInitialized = true,
            schools = listOf(school),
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
        composeRule.setContent {
            SchoolAppTheme {
                StudentQuickDeskDialog(
                    uiState = state,
                    offlinePrefs = prefs,
                    initialStudent = student,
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
        composeRule.onNodeWithTag("quick_desk_tab_verify").performClick()
        composeRule.onNodeWithTag("quick_desk_verify_input").performTextInput("RCP-2026-01")
        composeRule.onNodeWithTag("quick_desk_verify_result").assertIsDisplayed()
    }
}
