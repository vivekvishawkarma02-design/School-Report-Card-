package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AccessLevel
import com.example.domain.AttendanceSummary
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ClassSectionAssignment
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.ExamCategoryType
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatAllocation
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.MarkComponent
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.SalaryComponentItem
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryPaymentStatus
import com.example.domain.SalaryRuleConfig
import com.example.domain.SalarySlipPageSize
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolSignaturePrintConfig
import com.example.domain.SchoolSignatureVersion
import com.example.domain.SignatureBitmapCache
import com.example.domain.SignatureDocumentType
import com.example.domain.SignatureEngine
import com.example.domain.SignatureProcessedImageResult
import com.example.domain.SignatureSlot
import com.example.domain.TcSealPosition
import com.example.domain.TcSealSizePreset
import com.example.domain.TeacherProfile
import com.example.ui.SchoolUiState
import com.example.ui.SettingsCatalog
import com.example.ui.SettingsGroupDetailScreen
import com.example.ui.SettingsGroupId
import com.example.ui.SettingsJumpAction
import com.example.ui.SignaturesScreen
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import com.example.util.AdmissionFormPdfBundle
import com.example.util.AdmitCardStudentItem
import com.example.util.AdmitCardsPdfBundle
import com.example.util.CertificatePdfBundle
import com.example.util.CertificatesAndCashBookPdfGenerator
import com.example.util.ExamsStockTransportPdfGenerator
import com.example.util.FeeAndStudentPdfGenerator
import com.example.util.FeeReceiptPdfBundle
import com.example.util.PdfReportGenerator
import com.example.util.SalaryPdfGenerator
import com.example.util.SalarySlipPdfBundle
import com.example.util.StudentIdCardsPdfBundle
import com.example.util.StudentReportBundle
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h846dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignaturesAndSealTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun clearCache() {
        SignatureBitmapCache.clear()
    }

    private fun createSyntheticSignatureBitmap(
        width: Int = 320,
        height: Int = 120,
        inkColor: Int = Color.rgb(15, 35, 80)
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            strokeWidth = 6f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(30f, 80f, 150f, 35f, paint)
        canvas.drawLine(150f, 35f, 280f, 75f, paint)
        return bmp
    }

    private fun createSyntheticSealBitmap(
        size: Int = 220,
        inkColor: Int = Color.rgb(20, 70, 210)
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            strokeWidth = 8f
            style = Paint.Style.STROKE
        }
        val c = size / 2f
        canvas.drawCircle(c, c, size * 0.40f, paint)
        canvas.drawCircle(c, c, size * 0.25f, paint)
        return bmp
    }

    private fun requireSuccess(result: SignatureProcessedImageResult): SignatureProcessedImageResult.Success {
        assertTrue("Expected Success but got $result", result is SignatureProcessedImageResult.Success)
        return result as SignatureProcessedImageResult.Success
    }

    @Test
    fun backgroundRemoval_turnsWhitePaperTransparentAndPreservesInkAndSealColours() {
        val rawSig = createSyntheticSignatureBitmap(
            width = 300,
            height = 120,
            inkColor = Color.rgb(18, 32, 72)
        )
        val transparentSig = SignatureEngine.removeWhiteBackground(
            source = rawSig,
            strength = 0.55f,
            keepColors = false
        )

        val cornerPixel = transparentSig.getPixel(4, 4)
        assertEquals("White background pixel must become transparent", 0, Color.alpha(cornerPixel))

        var maxInkAlpha = 0
        for (y in 20 until 100) {
            for (x in 30 until 270) {
                val a = Color.alpha(transparentSig.getPixel(x, y))
                if (a > maxInkAlpha) maxInkAlpha = a
            }
        }
        assertTrue("Signature ink stroke must remain opaque (maxAlpha=$maxInkAlpha)", maxInkAlpha > 200)

        val rawSeal = createSyntheticSealBitmap(
            size = 200,
            inkColor = Color.rgb(20, 70, 210)
        )
        val coloredSeal = SignatureEngine.removeWhiteBackground(
            source = rawSeal,
            strength = 0.55f,
            keepColors = true
        )
        val monochromeSeal = SignatureEngine.removeWhiteBackground(
            source = rawSeal,
            strength = 0.55f,
            keepColors = false
        )

        var foundColoredInk = false
        var foundLowChromaInk = false
        for (y in 0 until coloredSeal.height) {
            for (x in 0 until coloredSeal.width) {
                val cp = coloredSeal.getPixel(x, y)
                if (Color.alpha(cp) > 180) {
                    if (Color.blue(cp) > Color.red(cp) + 40) {
                        foundColoredInk = true
                    }
                    val mp = monochromeSeal.getPixel(x, y)
                    if (Color.alpha(mp) > 180 &&
                        abs(Color.red(mp) - Color.green(mp)) <= 15 &&
                        abs(Color.blue(mp) - Color.red(mp)) <= 15
                    ) {
                        foundLowChromaInk = true
                    }
                }
            }
        }
        assertTrue("Keep colours ON must preserve blue stamp colour on school seal", foundColoredInk)
        assertTrue("Keep colours OFF must convert ink to neutral/low-chroma ink tone", foundLowChromaInk)
    }

    @Test
    fun sizeAndDimensionLimits_enforcedForSignaturesSealsAndOversizedPayloads() {
        val hugeSig = createSyntheticSignatureBitmap(width = 1200, height = 600)
        val processedSig = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = hugeSig,
                isSeal = false,
                autoRemoveWhiteBg = true,
                bgRemovalStrength = 0.55f,
                keepColors = false
            )
        )

        assertTrue("Signature width must be <= 600 px (was ${processedSig.widthPx})", processedSig.widthPx <= 600)
        assertTrue("Signature height must be <= 240 px (was ${processedSig.heightPx})", processedSig.heightPx <= 240)
        assertTrue(
            "Signature PNG must be <= 80 KB (${SignatureEngine.MAX_PNG_BYTES} bytes), was ${processedSig.pngBytes.size}",
            processedSig.pngBytes.size <= SignatureEngine.MAX_PNG_BYTES
        )

        val hugeSeal = createSyntheticSealBitmap(size = 1000)
        val processedSeal = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = hugeSeal,
                isSeal = true,
                autoRemoveWhiteBg = true,
                bgRemovalStrength = 0.55f,
                keepColors = true
            )
        )

        assertTrue("Seal width must be <= 500 px (was ${processedSeal.widthPx})", processedSeal.widthPx <= 500)
        assertTrue("Seal height must be <= 500 px (was ${processedSeal.heightPx})", processedSeal.heightPx <= 500)
        assertTrue(
            "Seal PNG must be <= 80 KB, was ${processedSeal.pngBytes.size}",
            processedSeal.pngBytes.size <= SignatureEngine.MAX_PNG_BYTES
        )

        val oversizedFakeBytes = ByteArray(SignatureEngine.MAX_PNG_BYTES + 2048) { (it % 251).toByte() }
        val validationResult = SignatureEngine.validateEncodedPng(
            pngBytes = oversizedFakeBytes,
            widthPx = 300,
            heightPx = 120,
            isSeal = false
        )
        assertTrue("Payload > 80 KB must return Error", validationResult is SignatureProcessedImageResult.Error)
        val err = validationResult as SignatureProcessedImageResult.Error
        assertTrue(
            "Error message must mention 80 KB limit: ${err.messageEn}",
            err.messageEn.contains("80 KB")
        )

        val dimValidation = SignatureEngine.validateEncodedPng(
            pngBytes = processedSig.pngBytes,
            widthPx = 900,
            heightPx = 300,
            isSeal = false
        )
        assertTrue("Oversized dimensions must return Error", dimValidation is SignatureProcessedImageResult.Error)
    }

    @Test
    fun historicalVersionResolution_picksVersionEffectiveOnDocumentDateAndHandlesEmptySlotsCacheAndToggle() {
        val sigBmpV1 = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = createSyntheticSignatureBitmap(inkColor = Color.rgb(10, 20, 60)),
                isSeal = false
            )
        )
        val sigBmpV2 = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = createSyntheticSignatureBitmap(inkColor = Color.rgb(60, 10, 20)),
                isSeal = false
            )
        )
        val sealBmp = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = createSyntheticSealBitmap(),
                isSeal = true
            )
        )

        val principalV1 = SchoolSignatureVersion(
            id = "sig_prin_v1",
            schoolId = "school_1",
            slot = SignatureSlot.PRINCIPAL,
            label = "Principal (Dr. Old)",
            imageBase64 = sigBmpV1.base64,
            widthPx = sigBmpV1.widthPx,
            heightPx = sigBmpV1.heightPx,
            effectiveFrom = "2026-04-01",
            active = false,
            createdBy = "uid_owner",
            createdAtMs = 1_712_000_000_000L
        )
        val principalV2 = SchoolSignatureVersion(
            id = "sig_prin_v2",
            schoolId = "school_1",
            slot = SignatureSlot.PRINCIPAL,
            label = "Principal (Dr. New)",
            imageBase64 = sigBmpV2.base64,
            widthPx = sigBmpV2.widthPx,
            heightPx = sigBmpV2.heightPx,
            effectiveFrom = "2026-05-01",
            active = true,
            createdBy = "uid_owner",
            createdAtMs = 1_714_500_000_000L
        )
        val sealV1 = SchoolSignatureVersion(
            id = "sig_seal_v1",
            schoolId = "school_1",
            slot = SignatureSlot.SCHOOL_SEAL,
            label = "School Seal",
            imageBase64 = sealBmp.base64,
            widthPx = sealBmp.widthPx,
            heightPx = sealBmp.heightPx,
            effectiveFrom = "2026-04-01",
            active = true,
            createdBy = "uid_owner",
            createdAtMs = 1_712_000_000_000L
        )
        val allVersions = listOf(principalV1, principalV2, sealV1)
        val config = SchoolSignaturePrintConfig(schoolId = "school_1")

        val oldCertResolved = SignatureEngine.resolveDocumentSignatures(
            allVersions = allVersions,
            config = config,
            schoolId = "school_1",
            documentType = SignatureDocumentType.CERTIFICATE_GENERAL,
            documentDateIso = "2026-04-15"
        )
        assertTrue(oldCertResolved.printEnabled)
        val oldPrinSlot = oldCertResolved.itemFor(SignatureSlot.PRINCIPAL)
        assertNotNull(oldPrinSlot)
        assertEquals("Old certificate reprint must use v1 effective on 2026-04-15", "sig_prin_v1", oldPrinSlot!!.version?.id)
        assertEquals("Principal (Dr. Old)", oldPrinSlot.displayLabel)

        val newCertResolved = SignatureEngine.resolveDocumentSignatures(
            allVersions = allVersions,
            config = config,
            schoolId = "school_1",
            documentType = SignatureDocumentType.CERTIFICATE_GENERAL,
            documentDateIso = "2026-05-20"
        )
        val newPrinSlot = newCertResolved.itemFor(SignatureSlot.PRINCIPAL)
        assertNotNull(newPrinSlot)
        assertEquals("New certificate must use v2 effective from 2026-05-01", "sig_prin_v2", newPrinSlot!!.version?.id)
        assertEquals("Principal (Dr. New)", newPrinSlot.displayLabel)

        val newCertResolvedAgain = SignatureEngine.resolveDocumentSignatures(
            allVersions = allVersions,
            config = config,
            schoolId = "school_1",
            documentType = SignatureDocumentType.CERTIFICATE_GENERAL,
            documentDateIso = "2026-05-21"
        )
        assertSame(
            "SignatureBitmapCache should reuse cached bitmap across PDF prints",
            newCertResolved.bitmapFor(SignatureSlot.PRINCIPAL),
            newCertResolvedAgain.bitmapFor(SignatureSlot.PRINCIPAL)
        )

        val receiptResolved = SignatureEngine.resolveDocumentSignatures(
            allVersions = allVersions,
            config = config,
            schoolId = "school_1",
            documentType = SignatureDocumentType.FEE_RECEIPT,
            documentDateIso = "2026-05-20"
        )
        val feeClerkSlot = receiptResolved.itemFor(SignatureSlot.FEE_CLERK)
        assertNotNull(feeClerkSlot)
        assertNull("Empty FEE_CLERK slot must have null version so a blank line is printed", feeClerkSlot!!.version)
        assertEquals(SignatureSlot.FEE_CLERK.defaultPrintLabelEn, feeClerkSlot.displayLabel)
        assertNotNull("SCHOOL_SEAL must be resolved on Fee Receipt", receiptResolved.itemFor(SignatureSlot.SCHOOL_SEAL)?.version)
        assertTrue(
            "Summary line should show Fee Clerk (blank line) and School Seal",
            receiptResolved.summaryLine(isHindi = false).contains("blank line")
        )

        val switchOffResolved = SignatureEngine.resolveDocumentSignatures(
            allVersions = allVersions,
            config = config,
            schoolId = "school_1",
            documentType = SignatureDocumentType.FEE_RECEIPT,
            documentDateIso = "2026-05-20",
            printEnabledOverride = false
        )
        assertFalse(switchOffResolved.printEnabled)
        assertNull(switchOffResolved.itemFor(SignatureSlot.SCHOOL_SEAL))
        assertNull(switchOffResolved.bitmapFor(SignatureSlot.SCHOOL_SEAL))
        assertTrue(
            "Switch OFF summary line must indicate OFF",
            switchOffResolved.summaryLine(isHindi = false).contains("OFF", ignoreCase = true)
        )
    }

    @Test
    fun goldenPdfTests_all8DocumentTypesRenderCleanlyWithSignaturesOffAndOn_preservingExactNumbers() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val school = SchoolEntity(
            id = 1L,
            name = "North Campus Model School",
            address = "123 Station Road",
            mobile = "9876543210",
            email = "info@example.com",
            active = true
        )
        val student = StudentEntity(
            id = 1L,
            schoolId = 1L,
            session = "2026-2027",
            admNo = "ADM-001",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "15-04-2016",
            mobile = "9876543210",
            address = "123 Station Road",
            className = "5th",
            section = "A",
            rollNo = 1,
            admissionDate = "01-04-2022"
        )

        val sigResult = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = createSyntheticSignatureBitmap(),
                isSeal = false
            )
        )
        val sealResult = requireSuccess(
            SignatureEngine.processAndEncodeSignaturePng(
                source = createSyntheticSealBitmap(),
                isSeal = true
            )
        )

        val allVersions = listOf(
            SchoolSignatureVersion(
                id = "v_prin",
                schoolId = "school_1",
                slot = SignatureSlot.PRINCIPAL,
                label = "Principal",
                imageBase64 = sigResult.base64,
                widthPx = sigResult.widthPx,
                heightPx = sigResult.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            ),
            SchoolSignatureVersion(
                id = "v_clerk",
                schoolId = "school_1",
                slot = SignatureSlot.FEE_CLERK,
                label = "Fee Clerk",
                imageBase64 = sigResult.base64,
                widthPx = sigResult.widthPx,
                heightPx = sigResult.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            ),
            SchoolSignatureVersion(
                id = "v_exam",
                schoolId = "school_1",
                slot = SignatureSlot.EXAM_INCHARGE,
                label = "Exam In-Charge",
                imageBase64 = sigResult.base64,
                widthPx = sigResult.widthPx,
                heightPx = sigResult.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            ),
            SchoolSignatureVersion(
                id = "v_dir",
                schoolId = "school_1",
                slot = SignatureSlot.DIRECTOR_OWNER,
                label = "Director / Owner",
                imageBase64 = sigResult.base64,
                widthPx = sigResult.widthPx,
                heightPx = sigResult.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            ),
            SchoolSignatureVersion(
                id = "v_ct",
                schoolId = "school_1",
                slot = SignatureSlot.CLASS_TEACHER,
                label = "Class Teacher",
                teacherId = "teacher_1",
                imageBase64 = sigResult.base64,
                widthPx = sigResult.widthPx,
                heightPx = sigResult.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            ),
            SchoolSignatureVersion(
                id = "v_seal",
                schoolId = "school_1",
                slot = SignatureSlot.SCHOOL_SEAL,
                label = "School Seal",
                imageBase64 = sealResult.base64,
                widthPx = sealResult.widthPx,
                heightPx = sealResult.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            )
        )
        val config = SchoolSignaturePrintConfig(schoolId = "school_1")

        fun resolve(type: SignatureDocumentType, on: Boolean) = SignatureEngine.resolveDocumentSignatures(
            allVersions = allVersions,
            config = config,
            schoolId = "school_1",
            documentType = type,
            documentDateIso = "2026-05-15",
            classTeacherId = "teacher_1",
            classTeacherName = "Mrs. Kavita",
            printEnabledOverride = on,
            decodeBitmaps = true
        )

        val receipt = FeeReceiptRecord(
            id = "rcp_1",
            schoolId = "school_1",
            session = "2026-2027",
            receiptNumber = "RCP-2627-A1B-0001",
            deviceNodeCode = "A1B",
            sequenceNo = 1,
            receiptDateIso = "2026-05-15",
            studentId = "stu_1",
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TUITION",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition Fee (Apr)",
                    quantity = 1,
                    unitPrice = 1500,
                    lineGrossAmount = 1500,
                    concessionAllocated = 100,
                    paidAllocated = 1400
                )
            ),
            totalBeforeConcession = 1500,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 100,
            netPayableAmount = 1400,
            amountPaid = 1400,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "uid_owner",
            receivedByName = "Clerk",
            issuedAtMs = 1_715_700_000_000L
        )
        val receiptBundleOff = FeeReceiptPdfBundle(school, receipt, signatures = resolve(SignatureDocumentType.FEE_RECEIPT, false))
        val receiptBundleOn = FeeReceiptPdfBundle(school, receipt, signatures = resolve(SignatureDocumentType.FEE_RECEIPT, true))
        assertEquals(1500, receiptBundleOff.receipt.totalBeforeConcession)
        assertEquals(1500, receiptBundleOn.receipt.totalBeforeConcession)
        assertEquals(100, receiptBundleOn.receipt.concessionAmount)
        assertEquals(1400, receiptBundleOn.receipt.amountPaid)
        val rcpBmpOff = FeeAndStudentPdfGenerator.renderFeeReceiptPreviewBitmap(receiptBundleOff, scale = 1)
        val rcpBmpOn = FeeAndStudentPdfGenerator.renderFeeReceiptPreviewBitmap(receiptBundleOn, scale = 1)
        assertEquals(rcpBmpOff.width, rcpBmpOn.width)
        assertEquals(rcpBmpOff.height, rcpBmpOn.height)
        rcpBmpOff.recycle()
        rcpBmpOn.recycle()

        val subjects = listOf("Mathematics", "English")
        val marksMap = mapOf(
            ("Mathematics" to MarkComponent.T1_UT.key) to "24",
            ("Mathematics" to MarkComponent.T1_EXAM.key) to "52",
            ("Mathematics" to MarkComponent.T2_UT.key) to "26",
            ("Mathematics" to MarkComponent.T2_EXAM.key) to "54",
            ("English" to MarkComponent.T1_UT.key) to "22",
            ("English" to MarkComponent.T1_EXAM.key) to "48",
            ("English" to MarkComponent.T2_UT.key) to "24",
            ("English" to MarkComponent.T2_EXAM.key) to "50"
        )
        val perf = ReportCalculations.calculateStudentPerformance(
            studentId = student.id,
            subjects = subjects,
            marksBySubjectAndKey = marksMap,
            passPercent = 33
        )
        val reportBundleOff = StudentReportBundle(
            student = student,
            school = school,
            subjects = subjects,
            marksBySubjectAndKey = marksMap,
            performance = perf,
            attendance = AttendanceSummary(t1Present = 92, t1Working = 100, t2Present = 94, t2Working = 100),
            coScholasticT1 = emptyMap(),
            coScholasticT2 = emptyMap(),
            term1Info = null,
            term2Info = null,
            classTeacherName = "Mrs. Kavita",
            signatures = resolve(SignatureDocumentType.REPORT_CARD, false)
        )
        val reportBundleOn = reportBundleOff.copy(
            signatures = resolve(SignatureDocumentType.REPORT_CARD, true)
        )
        assertEquals(reportBundleOff.performance.overallTotal, reportBundleOn.performance.overallTotal, 0.0001)
        assertEquals(reportBundleOff.performance.overallMax, reportBundleOn.performance.overallMax)
        assertEquals(reportBundleOff.performance.overallPercentage, reportBundleOn.performance.overallPercentage, 0.0001)
        val repBmpOff = PdfReportGenerator.renderReportFirstPageBitmapForVerification(
            settings = SchoolSettingsEntity(),
            reportType = ReportType.ANNUAL,
            bundle = reportBundleOff
        )
        val repBmpOn = PdfReportGenerator.renderReportFirstPageBitmapForVerification(
            settings = SchoolSettingsEntity(),
            reportType = ReportType.ANNUAL,
            bundle = reportBundleOn
        )
        assertEquals(PdfReportGenerator.PORTRAIT_W, repBmpOff.width)
        assertEquals(repBmpOff.width, repBmpOn.width)
        assertEquals(repBmpOff.height, repBmpOn.height)
        assertFalse("Report card with signatures ON must draw signature/seal pixels", repBmpOff.sameAs(repBmpOn))
        repBmpOff.recycle()
        repBmpOn.recycle()

        val bonCert = SchoolCertificateRecord(
            id = "cert_bon",
            schoolId = "school_1",
            session = "2026-2027",
            certificateType = CertificateType.BONAFIDE,
            certificateNumber = "BON-2627-A1B-0001",
            deviceNodeCode = "A1B",
            sequenceNo = 1,
            issueDateIso = "2026-05-15",
            studentId = "stu_1",
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            motherName = student.motherName,
            dob = student.dob,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            status = CertificateStatus.ISSUED,
            issuedByUid = "uid_owner",
            issuedByName = "Admin",
            issuedAtMs = 1_715_700_000_000L
        )
        val bonBmp = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
            CertificatePdfBundle(school, bonCert, signatures = resolve(SignatureDocumentType.CERTIFICATE_GENERAL, true)),
            scale = 1
        )
        assertEquals(CertificatesAndCashBookPdfGenerator.A4_W, bonBmp.width)
        bonBmp.recycle()

        val tcCert = bonCert.copy(
            id = "cert_tc",
            certificateType = CertificateType.TC,
            certificateNumber = "TC-2627-A1B-0001"
        )
        TcSealPosition.entries.forEach { pos ->
            TcSealSizePreset.entries.forEach { sizePreset ->
                val tcSig = resolve(SignatureDocumentType.TRANSFER_CERTIFICATE, true).copy(
                    tcSealPosition = pos,
                    tcSealSize = sizePreset
                )
                val tcBmp = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
                    CertificatePdfBundle(school, tcCert, signatures = tcSig),
                    scale = 1
                )
                assertEquals(CertificatesAndCashBookPdfGenerator.A4_W, tcBmp.width)
                tcBmp.recycle()
            }
        }

        val schedule = ExamScheduleRecord(
            id = "sched_1",
            schoolId = "school_1",
            session = "2026-2027",
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half Yearly Exam",
            entries = listOf(
                ExamScheduleEntry(
                    entryId = "e1",
                    className = "5th",
                    subjectName = "Mathematics",
                    dateIso = "2026-09-15",
                    startTime = "09:00",
                    endTime = "12:00"
                )
            )
        )
        val admitBundle = AdmitCardsPdfBundle(
            school = school,
            exam = schedule,
            className = "5th",
            items = listOf(
                AdmitCardStudentItem(
                    student = student,
                    seat = ExamSeatAllocation(
                        roomId = "r1",
                        roomName = "Room 101",
                        seatNumber = 1,
                        studentDocId = "stu_1",
                        studentName = student.name,
                        studentAdmNo = student.admNo,
                        className = "5th",
                        section = "A",
                        rollNo = 1
                    ),
                    entries = schedule.entries
                )
            ),
            signatures = resolve(SignatureDocumentType.ADMIT_CARD, true)
        )
        val admitBitmaps = ExamsStockTransportPdfGenerator.renderAdmitCardPreviewBitmaps(admitBundle, scale = 1)
        assertTrue(admitBitmaps.isNotEmpty())
        assertEquals(ExamsStockTransportPdfGenerator.A4_W, admitBitmaps.first().width)
        admitBitmaps.forEach { it.recycle() }

        val idBundle = StudentIdCardsPdfBundle(
            school = school,
            session = "2026-2027",
            students = listOf(student),
            signatures = resolve(SignatureDocumentType.ID_CARD, true)
        )
        val idBitmaps = FeeAndStudentPdfGenerator.renderStudentIdCardsPreviewBitmaps(idBundle, scale = 1)
        assertTrue(idBitmaps.isNotEmpty())
        assertEquals(FeeAndStudentPdfGenerator.A4_W, idBitmaps.first().width)
        idBitmaps.forEach { it.recycle() }

        val salaryRecord = SalaryMonthlyRecord(
            id = "sal_1",
            schoolId = "school_1",
            yearMonth = "2026-05",
            staffId = "teacher_1",
            staffName = "Mrs. Kavita",
            designation = "Teacher",
            workingDaysInMonth = 26,
            presentDays = 26,
            basicSalaryRs = 18000,
            allowances = listOf(SalaryComponentItem("a1", "HRA", 2000)),
            totalAllowancesRs = 2000,
            grossEarningsRs = 20000,
            fixedDeductions = listOf(SalaryComponentItem("d1", "PF", 1000)),
            totalFixedDeductionsRs = 1000,
            netPayableRs = 19000,
            status = SalaryPaymentStatus.PAID,
            paidDateIso = "2026-05-31",
            paymentMode = PaymentMode.UPI
        )
        val salaryRuleConfig = SalaryRuleConfig(schoolId = "school_1")
        val salBundleOff = SalarySlipPdfBundle(
            school = school,
            record = salaryRecord,
            ruleConfig = salaryRuleConfig,
            pageSize = SalarySlipPageSize.A4,
            signatures = resolve(SignatureDocumentType.SALARY_SLIP, false)
        )
        val salBundleOn = SalarySlipPdfBundle(
            school = school,
            record = salaryRecord,
            ruleConfig = salaryRuleConfig,
            pageSize = SalarySlipPageSize.A4,
            signatures = resolve(SignatureDocumentType.SALARY_SLIP, true)
        )
        assertEquals(20000, salBundleOn.record.grossEarningsRs)
        assertEquals(19000, salBundleOn.record.netPayableRs)
        val salBmpOff = SalaryPdfGenerator.renderSalarySlipPreviewBitmap(salBundleOff, scale = 1f)
        val salBmpOn = SalaryPdfGenerator.renderSalarySlipPreviewBitmap(salBundleOn, scale = 1f)
        assertEquals(salBmpOff.width, salBmpOn.width)
        salBmpOff.recycle()
        salBmpOn.recycle()

        val admBundle = AdmissionFormPdfBundle(
            school = school,
            session = "2026-2027",
            student = student,
            signatures = resolve(SignatureDocumentType.ADMISSION_FORM, true)
        )
        val admBmp = FeeAndStudentPdfGenerator.renderAdmissionFormPreviewBitmap(admBundle, scale = 1)
        assertEquals(FeeAndStudentPdfGenerator.A4_W, admBmp.width)
        admBmp.recycle()
    }

    @Test
    fun permissionsAndLayout_ownerAdminOnlyCanEdit_andScreenRendersCleanlyAt320dp360dp411dpAndFontScales10_13_15() {
        val school1 = SchoolEntity(id = 1L, name = "North Branch", active = true)
        val school2 = SchoolEntity(id = 2L, name = "South Branch", active = true)
        val teacher = TeacherProfile(
            id = "teacher_1",
            name = "Anita Verma",
            subjects = listOf("Mathematics"),
            schoolIds = listOf("school_1"),
            active = true
        )

        fun buildStateForRole(role: OrgRole): SchoolUiState {
            val perms = MemberPermissions.presetFor(role).copy(settings = AccessLevel.EDIT)
            return SchoolUiState(
                isInitialized = true,
                schools = listOf(school1, school2),
                schoolDocIdByLongId = mapOf(1L to "school_1", 2L to "school_2"),
                teachers = listOf(teacher),
                classAssignments = listOf(
                    ClassSectionAssignment(
                        id = "ca_1",
                        schoolId = "school_1",
                        className = "5th",
                        section = "A",
                        classTeacherId = "teacher_1"
                    )
                ),
                activeOrg = CloudOrganisation(id = "org1", name = "Education Trust", code = "edu"),
                currentMember = CloudMember(
                    id = "m_${role.name}",
                    uid = "uid_${role.name}",
                    name = "User ${role.name}",
                    role = role.name,
                    status = "active",
                    allSchools = true,
                    permissions = perms.toFirestoreMap()
                )
            )
        }

        val ownerState = buildStateForRole(OrgRole.OWNER)
        val adminState = buildStateForRole(OrgRole.fromRaw("ADMIN"))
        val teacherState = buildStateForRole(OrgRole.TEACHER)
        val clerkState = buildStateForRole(OrgRole.OFFICE_OPERATOR)
        val viewerState = buildStateForRole(OrgRole.OTHER)

        assertTrue(ownerState.canManageSignatures)
        assertFalse(adminState.canManageSignatures)
        assertFalse(teacherState.canManageSignatures)
        assertFalse(clerkState.canManageSignatures)
        assertFalse(viewerState.canManageSignatures)

        assertTrue(
            SettingsCatalog.searchEntries("Signatures", ownerState)
                .any { it.id == "school_signatures_and_seal" && it.action == SettingsJumpAction.OPEN_SIGNATURES_AND_SEAL }
        )
        assertTrue(
            SettingsCatalog.searchEntries("हस्ताक्षर", ownerState)
                .any { it.id == "school_signatures_and_seal" }
        )

        var activeState by mutableStateOf(ownerState)
        var activeWidth by mutableStateOf(320.dp)
        var activeFontScale by mutableStateOf(1.5f)
        var darkTheme by mutableStateOf(false)
        var liquidGlass by mutableStateOf(true)
        var renderInSettingsGroup by mutableStateOf(false)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeFontScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(darkTheme = darkTheme, liquidGlass = liquidGlass) {
                    Box(modifier = Modifier.width(activeWidth).fillMaxSize()) {
                        if (renderInSettingsGroup) {
                            SettingsGroupDetailScreen(
                                group = SettingsGroupId.SCHOOL_PROFILE,
                                uiState = activeState,
                                onBack = {}
                            )
                        } else {
                            SignaturesScreen(
                                uiState = activeState,
                                onBack = {}
                            )
                        }
                    }
                }
            }
        }

        val widths = listOf(320.dp, 360.dp, 411.dp)
        val scales = listOf(1.0f, 1.3f, 1.5f)
        for (w in widths) {
            for (sc in scales) {
                activeWidth = w
                activeFontScale = sc
                darkTheme = (w == 360.dp)
                liquidGlass = (sc != 1.3f)
                composeRule.waitForIdle()
                assertNoOneLetterPerLineOrOverflow(widthDp = w, label = "SignaturesTab0_${w}_${sc}")
            }
        }

        liquidGlass = false
        composeRule.waitForIdle()
        val blurNodes = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(GlassBlurActiveKey),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        blurNodes.forEach { node ->
            assertEquals(false, node.config.getOrNull(GlassBlurActiveKey))
        }

        activeWidth = 320.dp
        activeFontScale = 1.5f
        liquidGlass = true
        composeRule.onNodeWithTag("signatures_tab_rules").performClick()
        composeRule.waitForIdle()
        assertNoOneLetterPerLineOrOverflow(widthDp = 320.dp, label = "SignaturesTab1_PrintRules_320dp_1.5x")

        composeRule.onNodeWithTag("signatures_tab_slots").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("signatures_content_list")
            .performScrollToNode(hasTestTag("sig_slot_principal_card"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sig_slot_principal_upload_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sig_dialog_mode_draw_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("sig_dialog_sample_doc_preview").performScrollTo().assertIsDisplayed()
        assertNoOneLetterPerLineOrOverflow(widthDp = 411.dp, label = "SignatureUploadDialog_1.5x")
        composeRule.onNodeWithTag("sig_dialog_cancel_button").performClick()
        composeRule.waitForIdle()

        activeState = teacherState
        composeRule.waitForIdle()
        assertTrue(
            "Teacher must not see upload button",
            composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "sig_slot_principal_upload_button"))
                .fetchSemanticsNodes().isEmpty()
        )

        activeState = ownerState
        renderInSettingsGroup = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_signatures_and_seal_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_open_signatures_seal_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phase_s1_signatures_screen").assertIsDisplayed()
    }

    private fun assertNoOneLetterPerLineOrOverflow(widthDp: Dp, label: String) {
        val density = composeRule.density
        val rootWidthPx = with(density) { widthDp.toPx() }
        val minTouchPx = with(density) { 47.dp.toPx() }
        val allNodes = composeRule.onAllNodes(SemanticsMatcher("all") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()

        for (node in allNodes) {
            val textList = node.config.getOrNull(SemanticsProperties.Text)
            val fullText = textList?.joinToString("") { it.text }?.trim().orEmpty()
            if (fullText.length >= 4 && fullText.any { it.isLetter() }) {
                val layoutResults = mutableListOf<TextLayoutResult>()
                val getLayout = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
                if (getLayout != null) {
                    getLayout.invoke(layoutResults)
                    val layout = layoutResults.firstOrNull()
                    if (layout != null && layout.lineCount >= 3) {
                        var singleCharLines = 0
                        for (lineIdx in 0 until layout.lineCount) {
                            val start = layout.getLineStart(lineIdx)
                            val end = layout.getLineEnd(lineIdx, visibleEnd = true)
                            val lineStr = fullText.substring(
                                start.coerceIn(0, fullText.length),
                                end.coerceIn(0, fullText.length)
                            ).trim()
                            if (lineStr.length == 1 && lineStr[0].isLetter()) {
                                singleCharLines++
                            }
                        }
                        assertFalse(
                            "$label: Text '$fullText' squeezed to 1 letter per line ($singleCharLines lines)",
                            singleCharLines >= 2
                        )
                    }
                }
            }
            val bounds = node.boundsInRoot
            if (bounds.width > 0f && bounds.height > 0f && fullText.isNotEmpty()) {
                assertTrue(
                    "$label: Text '$fullText' overflows right screen edge (${bounds.right} > ${rootWidthPx + 16f})",
                    bounds.right <= rootWidthPx + 16f
                )
            }
            if (node.config.contains(SemanticsActions.OnClick)) {
                val tag = node.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
                val measuredHeightPx = node.size.height.toFloat()
                if (tag.isNotBlank() && bounds.width > 0f && measuredHeightPx > 0f) {
                    assertTrue(
                        "$label: Interactive node '$tag' touch height ${measuredHeightPx}px < 48dp ($minTouchPx px)",
                        measuredHeightPx >= minTouchPx
                    )
                }
            }
        }
    }
}
