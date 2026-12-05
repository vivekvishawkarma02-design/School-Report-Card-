package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.data.SchoolEntity
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.DocumentSignaturePrintRule
import com.example.domain.ResolvedDocumentSignatures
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
import com.example.util.CertificatePdfBundle
import com.example.util.CertificatesAndCashBookPdfGenerator
import com.example.util.SignaturePdfDrawHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * FIX-P1 Part 3 (Symptom C) PDF & Visual Regression Tests:
 * Proves that Bonafide, TC, and Character Certificate PDFs:
 * 1. Never draw a placeholder box or "SCHOOL SEAL" text when the seal is OFF or not uploaded.
 * 2. Keep the blank reserved space so signature lines and layout coordinates do not move.
 * 3. Still draw the uploaded school seal cleanly when enabled & uploaded (including TC position/size).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FixP1SealPdfTest {

    private val school = SchoolEntity(
        id = 1L,
        name = "SUNRISE MODEL SCHOOL",
        address = "42 Civil Lines, Demo City",
        mobile = "9876543210",
        email = "office@sunriseschool.example",
        active = true
    )

    // Matches CertificatesAndCashBookPdfGenerator: sigY = A4_H - 122f = 720f;
    // sealRect = RectF(A4_W / 2f - 46f, sigY - 46f, A4_W / 2f + 46f, sigY + 8f)
    private val sigY = CertificatesAndCashBookPdfGenerator.A4_H - 122f
    private val sealLeft = (CertificatesAndCashBookPdfGenerator.A4_W / 2f - 46f).roundToInt()
    private val sealRight = (CertificatesAndCashBookPdfGenerator.A4_W / 2f + 46f).roundToInt()
    private val sealTop = (sigY - 46f).roundToInt()
    private val sealBottom = (sigY + 8f).roundToInt()

    @Before
    fun clearSignatureCache() {
        SignatureBitmapCache.clear()
    }

    private fun makeCertificate(type: CertificateType): SchoolCertificateRecord =
        SchoolCertificateRecord(
            id = "cert_fix_p1_${type.wireValue}",
            schoolId = "school_1",
            session = "2026-2027",
            certificateType = type,
            certificateNumber = "${type.numberPrefix}-2627-FIX-0001",
            deviceNodeCode = "FIX",
            sequenceNo = 1,
            issueDateIso = "2026-05-10",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            studentAdmNo = "ADM-101",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "15-04-2016",
            className = "5th",
            section = "A",
            rollNo = 1,
            admissionDate = "01-04-2022",
            address = "42 Civil Lines, Demo City",
            reasonForLeaving = "Family relocation",
            lastAttendanceDateIso = "2026-05-05",
            conduct = "Very Good",
            promotionStatus = "Promoted to Class 6th",
            feeDuesStatus = "All school dues cleared",
            remarks = "Sincere student.",
            status = CertificateStatus.ISSUED,
            issuedByUid = "uid_owner",
            issuedByName = "Principal",
            issuedAtMs = 1715300000000L
        )

    private fun createSyntheticSealBase64(): SignatureProcessedImageResult.Success {
        val size = 200
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 65, 200)
            strokeWidth = 10f
            style = Paint.Style.STROKE
        }
        val c = size / 2f
        canvas.drawCircle(c, c, size * 0.40f, paint)
        canvas.drawCircle(c, c, size * 0.24f, paint)
        val res = SignatureEngine.processAndEncodeSignaturePng(
            source = bmp,
            isSeal = true,
            autoRemoveWhiteBg = true,
            bgRemovalStrength = 0.55f,
            keepColors = true
        )
        assertTrue("Seal encoding failed: $res", res is SignatureProcessedImageResult.Success)
        return res as SignatureProcessedImageResult.Success
    }

    private fun createSyntheticPrincipalSigBase64(): SignatureProcessedImageResult.Success {
        val bmp = Bitmap.createBitmap(260, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 30, 80)
            strokeWidth = 6f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(25f, 70f, 130f, 30f, paint)
        canvas.drawLine(130f, 30f, 235f, 65f, paint)
        val res = SignatureEngine.processAndEncodeSignaturePng(
            source = bmp,
            isSeal = false,
            autoRemoveWhiteBg = true,
            bgRemovalStrength = 0.55f,
            keepColors = false
        )
        assertTrue("Signature encoding failed: $res", res is SignatureProcessedImageResult.Success)
        return res as SignatureProcessedImageResult.Success
    }

    private fun countNonWhitePixels(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        var count = 0
        val x0 = left.coerceIn(0, bmp.width - 1)
        val x1 = right.coerceIn(0, bmp.width - 1)
        val y0 = top.coerceIn(0, bmp.height - 1)
        val y1 = bottom.coerceIn(0, bmp.height - 1)
        for (y in y0..y1) {
            for (x in x0..x1) {
                if (bmp.getPixel(x, y) != Color.WHITE) {
                    count++
                }
            }
        }
        return count
    }

    private fun countBlueStampPixels(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        var count = 0
        val x0 = left.coerceIn(0, bmp.width - 1)
        val x1 = right.coerceIn(0, bmp.width - 1)
        val y0 = top.coerceIn(0, bmp.height - 1)
        val y1 = bottom.coerceIn(0, bmp.height - 1)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val px = bmp.getPixel(x, y)
                if (Color.blue(px) > Color.red(px) + 40) {
                    count++
                }
            }
        }
        return count
    }

    private fun docTypeFor(type: CertificateType): SignatureDocumentType = when (type) {
        CertificateType.TC -> SignatureDocumentType.TRANSFER_CERTIFICATE
        CertificateType.BONAFIDE -> SignatureDocumentType.CERTIFICATE_GENERAL
        CertificateType.CHARACTER -> SignatureDocumentType.CERTIFICATE_GENERAL
    }

    private class RecordingCanvas(bitmap: Bitmap) : Canvas(bitmap) {
        val drawnTexts = mutableListOf<String>()
        val drawnRoundRects = mutableListOf<RectF>()

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            drawnTexts += text
            super.drawText(text, x, y, paint)
        }

        override fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) {
            drawnRoundRects += RectF(rect)
            super.drawRoundRect(rect, rx, ry, paint)
        }
    }

    @Test
    fun certificates_drawNoSchoolSealBoxOrText_whenSignaturesNullOrSwitchedOffOrSealMissing() {
        val sealEncoded = createSyntheticSealBase64()
        val sigEncoded = createSyntheticPrincipalSigBase64()

        val principalOnlyVersions = listOf(
            SchoolSignatureVersion(
                id = "v_principal",
                schoolId = "school_1",
                slot = SignatureSlot.PRINCIPAL,
                label = "Principal",
                imageBase64 = sigEncoded.base64,
                widthPx = sigEncoded.widthPx,
                heightPx = sigEncoded.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            )
        )
        val withSealVersions = principalOnlyVersions + SchoolSignatureVersion(
            id = "v_seal",
            schoolId = "school_1",
            slot = SignatureSlot.SCHOOL_SEAL,
            label = "School Seal",
            imageBase64 = sealEncoded.base64,
            widthPx = sealEncoded.widthPx,
            heightPx = sealEncoded.heightPx,
            effectiveFrom = "2026-04-01",
            active = true
        )
        val defaultConfig = SchoolSignaturePrintConfig(schoolId = "school_1")

        for (type in listOf(CertificateType.BONAFIDE, CertificateType.TC, CertificateType.CHARACTER)) {
            val cert = makeCertificate(type)
            val docType = docTypeFor(type)

            // Case 1: signatures = null
            val bmpNull = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
                CertificatePdfBundle(school = school, certificate = cert, signatures = null),
                scale = 1
            )
            val nonWhiteNull = countNonWhitePixels(bmpNull, sealLeft, sealTop, sealRight, sealBottom)
            bmpNull.recycle()
            assertEquals(
                "${type.name} (signatures=null) must leave seal area completely blank (no box / no SCHOOL SEAL text)",
                0,
                nonWhiteNull
            )

            // Case 2: seal uploaded, but printing switched OFF
            val resolvedOff: ResolvedDocumentSignatures = SignatureEngine.resolveDocumentSignatures(
                allVersions = withSealVersions,
                config = defaultConfig,
                schoolId = "school_1",
                documentType = docType,
                documentDateIso = cert.issueDateIso,
                printEnabledOverride = false
            )
            val bmpOff = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
                CertificatePdfBundle(school = school, certificate = cert, signatures = resolvedOff),
                scale = 1
            )
            val nonWhiteOff = countNonWhitePixels(bmpOff, sealLeft, sealTop, sealRight, sealBottom)
            bmpOff.recycle()
            assertEquals(
                "${type.name} (seal OFF) must leave seal area completely blank",
                0,
                nonWhiteOff
            )

            // Also record every Canvas.drawText & drawRoundRect call to prove zero "SCHOOL SEAL" text
            // and zero placeholder box in the seal area
            val recBmp = Bitmap.createBitmap(CertificatesAndCashBookPdfGenerator.A4_W, CertificatesAndCashBookPdfGenerator.A4_H, Bitmap.Config.ARGB_8888)
            val recCanvas = RecordingCanvas(recBmp)
            CertificatesAndCashBookPdfGenerator.drawCertificatePage(
                recCanvas,
                CertificatePdfBundle(school = school, certificate = cert, signatures = resolvedOff)
            )
            recBmp.recycle()
            assertFalse(
                "${type.name} must never draw 'SCHOOL SEAL' text (drawn=${recCanvas.drawnTexts})",
                recCanvas.drawnTexts.any { it.contains("SCHOOL SEAL", ignoreCase = true) }
            )
            val sealBoxRect = RectF(sealLeft.toFloat(), sealTop.toFloat(), sealRight.toFloat(), sealBottom.toFloat())
            assertFalse(
                "${type.name} must never draw a placeholder box in the seal area",
                recCanvas.drawnRoundRects.any { RectF.intersects(it, sealBoxRect) }
            )
            assertTrue(
                "${type.name} must keep signature block intact (Principal / Headmaster)",
                recCanvas.drawnTexts.any { it.contains("Principal / Headmaster") }
            )

            // Case 3: printing ON, Principal signature uploaded, but School Seal NOT uploaded
            val resolvedNoSeal = SignatureEngine.resolveDocumentSignatures(
                allVersions = principalOnlyVersions,
                config = defaultConfig,
                schoolId = "school_1",
                documentType = docType,
                documentDateIso = cert.issueDateIso,
                printEnabledOverride = true
            )
            val bmpNoSeal = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
                CertificatePdfBundle(school = school, certificate = cert, signatures = resolvedNoSeal),
                scale = 1
            )
            val nonWhiteNoSeal = countNonWhitePixels(bmpNoSeal, sealLeft, sealTop, sealRight, sealBottom)
            bmpNoSeal.recycle()
            assertEquals(
                "${type.name} (seal ON but not uploaded) must leave seal area completely blank",
                0,
                nonWhiteNoSeal
            )
        }
    }

    @Test
    fun certificates_stillDrawUploadedSchoolSeal_whenEnabled_andPreserveTcPositionAndSizeOptions() {
        val sealEncoded = createSyntheticSealBase64()
        val versions = listOf(
            SchoolSignatureVersion(
                id = "v_seal",
                schoolId = "school_1",
                slot = SignatureSlot.SCHOOL_SEAL,
                label = "School Seal",
                imageBase64 = sealEncoded.base64,
                widthPx = sealEncoded.widthPx,
                heightPx = sealEncoded.heightPx,
                effectiveFrom = "2026-04-01",
                active = true
            )
        )
        val defaultConfig = SchoolSignaturePrintConfig(schoolId = "school_1")

        // 1. Bonafide & Character draw uploaded seal in center sealRect
        for (type in listOf(CertificateType.BONAFIDE, CertificateType.CHARACTER)) {
            val cert = makeCertificate(type)
            val resolvedOn = SignatureEngine.resolveDocumentSignatures(
                allVersions = versions,
                config = defaultConfig,
                schoolId = "school_1",
                documentType = docTypeFor(type),
                documentDateIso = cert.issueDateIso,
                printEnabledOverride = true
            )
            val bmpOn = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
                CertificatePdfBundle(school = school, certificate = cert, signatures = resolvedOn),
                scale = 1
            )
            val bluePixels = countBlueStampPixels(bmpOn, sealLeft, sealTop, sealRight, sealBottom)
            bmpOn.recycle()
            assertTrue(
                "${type.name} (seal ON + uploaded) must draw uploaded blue seal stamp (found $bluePixels blue px)",
                bluePixels > 40
            )
        }

        // 2. TC respects TcSealPosition (LEFT, CENTER, RIGHT) and TcSealSizePreset (SMALL, MEDIUM, LARGE)
        val tcCert = makeCertificate(CertificateType.TC)
        val left = 28f
        val right = CertificatesAndCashBookPdfGenerator.A4_W - 28f
        val principalCenterX = right - 87.5f
        val sealCenterY = (sealTop + sealBottom) / 2f

        for (pos in TcSealPosition.entries) {
            val expectedCenterX = SignaturePdfDrawHelper.resolveTcSealCenterX(
                pageLeft = left,
                pageRight = right,
                principalCenterX = principalCenterX,
                position = pos
            )
            var prevSizeBluePixels = 0
            for (sizePreset in listOf(TcSealSizePreset.SMALL, TcSealSizePreset.MEDIUM, TcSealSizePreset.LARGE)) {
                val tcRule = DocumentSignaturePrintRule(
                    documentType = SignatureDocumentType.TRANSFER_CERTIFICATE,
                    tcSealPosition = pos,
                    tcSealSize = sizePreset
                )
                val cfg = defaultConfig.copy(
                    rulesByDocType = defaultConfig.rulesByDocType + (SignatureDocumentType.TRANSFER_CERTIFICATE to tcRule)
                )
                val resolvedTc = SignatureEngine.resolveDocumentSignatures(
                    allVersions = versions,
                    config = cfg,
                    schoolId = "school_1",
                    documentType = SignatureDocumentType.TRANSFER_CERTIFICATE,
                    documentDateIso = tcCert.issueDateIso,
                    printEnabledOverride = true
                )
                val bmp = CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(
                    CertificatePdfBundle(school = school, certificate = tcCert, signatures = resolvedTc),
                    scale = 1
                )
                val half = (sizePreset.sizePt / 2f + 6f).roundToInt()
                val bluePixels = countBlueStampPixels(
                    bmp,
                    (expectedCenterX - half).roundToInt(),
                    (sealCenterY - half).roundToInt(),
                    (expectedCenterX + half).roundToInt(),
                    (sealCenterY + half).roundToInt()
                )
                bmp.recycle()
                assertTrue(
                    "TC seal ($pos / $sizePreset) must render blue seal ink at x=$expectedCenterX (got $bluePixels)",
                    bluePixels > 30
                )
                assertTrue(
                    "Larger TC seal preset ($sizePreset) should draw >= smaller preset ink ($bluePixels vs $prevSizeBluePixels)",
                    bluePixels >= prevSizeBluePixels
                )
                prevSizeBluePixels = bluePixels
            }
        }
    }
}
