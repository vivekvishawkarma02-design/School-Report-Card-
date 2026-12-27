package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.LaunchSuiteFlagValues
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.DocumentVerifyEngine
import com.example.domain.FeeHeadType
import com.example.domain.StudentDueCellBreakdown
import com.example.domain.StudentDuesListRow
import com.example.domain.UpiPaymentConfig
import com.example.domain.UpiPaymentEngine
import com.example.domain.VerifyDocType
import com.example.ui.SchoolUpiPaymentDialog
import com.example.ui.theme.SchoolAppTheme
import com.example.util.CompactQrEncoder
import com.example.util.FeeDemandSlipPdfGenerator
import org.junit.After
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpiQrSlipFeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        LaunchSuiteFeatureFlags.resetForTest()
    }

    @Test
    fun `UpiPaymentEngine validates VPA IFSC and returns null when VPA blank`() {
        assertTrue(LaunchSuiteFeatureFlags.isUpiSlipQrEnabled())
        assertTrue(UpiPaymentEngine.isValidUpiVpa("model.school@sbi"))
        assertFalse(UpiPaymentEngine.isValidUpiVpa("invalid-vpa"))
        assertFalse(UpiPaymentEngine.isValidUpiVpa(""))
        assertTrue(UpiPaymentEngine.isValidIfsc("SBIN0001234"))
        assertFalse(UpiPaymentEngine.isValidIfsc("BADIFSC"))

        val blankUri = UpiPaymentEngine.buildUpiPayUri(
            config = UpiPaymentConfig(enabled = true, vpa = ""),
            amountRupees = 1200,
            schoolNameFallback = "School"
        )
        assertNull(blankUri)

        val uri = UpiPaymentEngine.buildUpiPayUri(
            config = UpiPaymentConfig(
                enabled = true,
                vpa = "model.school@sbi",
                payeeName = "Model Public School",
                includeAmountInQr = true
            ),
            amountRupees = 2400,
            schoolNameFallback = "School",
            studentAdmNo = "A-101"
        )
        assertNotNull(uri)
        val nonNullUri = requireNotNull(uri)
        assertTrue(nonNullUri.startsWith("upi://pay?pa=model.school%40sbi"))
        assertTrue(nonNullUri.contains("&am=2400.00&cu=INR"))
        assertTrue(nonNullUri.contains("tn=Fee%20A-101"))
    }

    @Test
    fun `CompactQrEncoder generates valid finder timing and dark module matrix`() {
        val uri = "upi://pay?pa=model.school%40sbi&pn=Model%20School&am=1500.00&cu=INR&tn=Fee%20A101"
        val matrix = CompactQrEncoder.encodeText(uri)
        assertNotNull(matrix)
        val qr = requireNotNull(matrix)
        assertTrue("Expected QR matrix between 21 and 49, got ${qr.size}", qr.size in 21..49)
        assertTrue(qr.get(0, 0))
        assertTrue(qr.get(0, 6))
        assertTrue(qr.get(6, 0))
        assertFalse(qr.get(1, 1))
        assertTrue(qr.get(3, 3))
        assertTrue(qr.get(0, qr.size - 1))
        assertTrue(qr.get(qr.size - 1, 0))
        assertTrue(qr.get(qr.size - 8, 8))
    }

    @Test
    fun `DocumentVerifyEngine computes deterministic uppercase verify codes`() {
        val code1 = DocumentVerifyEngine.computeVerifyCode("org1", "sch1", VerifyDocType.FEE_RECEIPT, "RCP-01", "A-1", 1200)
        val code2 = DocumentVerifyEngine.computeVerifyCode("org1", "sch1", VerifyDocType.FEE_RECEIPT, "rcp-01", "a-1", 1200)
        assertTrue(code1.startsWith("VER-"))
        assertEquals(code1, code2)
    }

    @Test
    fun `FeeDemandSlipPdfGenerator renders safely with flag OFF and with flag ON plus valid UPI`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val school = SchoolEntity(id = 1L, name = "Model Academy", address = "Station Road")
        val row = StudentDuesListRow(
            schoolDocId = "sch_1",
            schoolName = "Model Academy",
            studentDocId = "stu_1",
            student = StudentEntity(
                id = 1L,
                schoolId = 1L,
                session = "2026-27",
                admNo = "ADM-101",
                name = "Aarav Sharma",
                fatherName = "Rajesh Sharma",
                motherName = "Meera Sharma",
                dob = "2015-05-01",
                mobile = "9876543210",
                address = "Ward 2",
                className = "6th",
                section = "A",
                rollNo = 3
            ),
            dueBreakdowns = listOf(
                StudentDueCellBreakdown(
                    monthCode = "APR",
                    headType = FeeHeadType.TUITION,
                    label = "Tuition Fee",
                    dueAmount = 1500
                )
            ),
            dueByHead = mapOf(FeeHeadType.TUITION to 1500),
            dueMonths = listOf("APR"),
            totalDueAmount = 1500
        )
        val cfg = UpiPaymentConfig(enabled = true, vpa = "model@sbi", payeeName = "Model Academy")

        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(upiSlipQrEnabled = false))
        val pdfFlagOff = FeeDemandSlipPdfGenerator.generate(
            context = ctx,
            request = FeeDemandSlipPdfGenerator.Request(
                school = school,
                session = "2026-27",
                asOfDateIso = "2026-12-25",
                rows = listOf(row),
                upiConfig = cfg,
                orgId = "org1",
                schoolDocId = "sch_1"
            ),
            canExport = true
        )
        assertNotNull(pdfFlagOff)
        assertTrue(requireNotNull(pdfFlagOff).length() > 80L)
        assertTrue(requireNotNull(pdfFlagOff).readText().startsWith("%PDF"))

        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(upiSlipQrEnabled = true))
        val pdfFlagOn = FeeDemandSlipPdfGenerator.generate(
            context = ctx,
            request = FeeDemandSlipPdfGenerator.Request(
                school = school,
                session = "2026-27",
                asOfDateIso = "2026-12-25",
                rows = listOf(row),
                upiConfig = cfg,
                orgId = "org1",
                schoolDocId = "sch_1"
            ),
            canExport = true
        )
        assertNotNull(pdfFlagOn)
        assertTrue(requireNotNull(pdfFlagOn).length() > 80L)
        assertTrue(requireNotNull(pdfFlagOn).readText().startsWith("%PDF"))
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
}
