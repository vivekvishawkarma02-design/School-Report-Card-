package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.domain.SignatureSlot
import com.example.domain.StudentLifecycle
import java.io.File
import java.io.FileOutputStream

/**
 * Extracted A4 Student Admission Form PDF generator (delegated from [FeeAndStudentPdfGenerator]).
 */
internal object StudentAdmissionFormPdfGenerator {

    private const val A4_W = FeeAndStudentPdfGenerator.A4_W
    private const val A4_H = FeeAndStudentPdfGenerator.A4_H
    private const val A4_MARGIN = 24f

    fun generateAdmissionFormPdf(context: Context, bundle: AdmissionFormPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_register_pdfs").apply { mkdirs() }
        val safeName = FeeAndStudentPdfGenerator.sanitize(bundle.student.name, "Student")
        val outFile = File(dir, "Admission_Form_${safeName}.pdf")
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create()
            val page = pdf.startPage(pageInfo)
            drawAdmissionFormPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderAdmissionFormPreviewBitmap(
        bundle: AdmissionFormPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawAdmissionFormPage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawAdmissionFormPage(
        canvas: Canvas,
        bundle: AdmissionFormPdfBundle,
        context: Context? = null
    ) {
        val st = bundle.student
        val left = A4_MARGIN
        val right = A4_W - A4_MARGIN
        val contentW = right - left

        val borderPaint = FeeAndStudentPdfGenerator.strokePaint(FeeAndStudentPdfGenerator.COLOR_BORDER, 1f)
        val lightStroke = FeeAndStudentPdfGenerator.strokePaint(FeeAndStudentPdfGenerator.COLOR_LIGHT_BORDER, 0.8f)
        val tintFill = FeeAndStudentPdfGenerator.fillPaint(FeeAndStudentPdfGenerator.COLOR_TINT)
        val zebraFill = FeeAndStudentPdfGenerator.fillPaint(FeeAndStudentPdfGenerator.COLOR_ZEBRA)

        canvas.drawRect(left, A4_MARGIN, right, A4_H - A4_MARGIN, borderPaint)

        var y = FeeAndStudentPdfGenerator.drawA4SchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "STUDENT ADMISSION & REGISTER RECORD",
            subtitle = "Academic Session: ${st.session.ifBlank { bundle.session }}",
            context = context
        )

        val secTitleP = FeeAndStudentPdfGenerator.textPaint(8.5f, Color.WHITE, bold = true, context = context)
        val labelP = FeeAndStudentPdfGenerator.textPaint(8f, FeeAndStudentPdfGenerator.COLOR_MUTED, bold = true, context = context)
        val valP = FeeAndStudentPdfGenerator.textPaint(8.5f, FeeAndStudentPdfGenerator.COLOR_TEXT, bold = true, context = context)
        val normP = FeeAndStudentPdfGenerator.textPaint(8f, FeeAndStudentPdfGenerator.COLOR_TEXT, bold = false, context = context)

        val photoBoxW = 86f
        val photoBoxH = 104f
        val photoLeft = right - 14f - photoBoxW
        val photoTop = y + 4f
        val photoRect = RectF(photoLeft, photoTop, photoLeft + photoBoxW, photoTop + photoBoxH)
        canvas.drawRect(photoRect, zebraFill)
        canvas.drawRect(photoRect, borderPaint)
        val studentPhotoBmp = ImageUtils.decodeBase64ToBitmap(st.photoBase64)
        if (studentPhotoBmp != null) {
            val inset = RectF(photoLeft + 2f, photoTop + 2f, photoLeft + photoBoxW - 2f, photoTop + photoBoxH - 2f)
            canvas.drawBitmap(studentPhotoBmp, null, inset, null)
        } else {
            val phP = FeeAndStudentPdfGenerator.textPaint(7.2f, FeeAndStudentPdfGenerator.COLOR_MUTED, bold = true, align = Paint.Align.CENTER, context = context)
            FeeAndStudentPdfGenerator.drawScaledText(canvas, "STUDENT", photoRect.centerX(), photoRect.centerY() - 4f, phP)
            FeeAndStudentPdfGenerator.drawScaledText(canvas, "PHOTO", photoRect.centerX(), photoRect.centerY() + 8f, phP)
        }

        val infoW = photoLeft - left - 20f
        fun drawFieldRow(yPos: Float, label1: String, val1: String, label2: String? = null, val2: String? = null) {
            canvas.drawRect(left + 12f, yPos, left + 12f + infoW, yPos + 22f, lightStroke)
            FeeAndStudentPdfGenerator.drawScaledText(canvas, label1, left + 18f, yPos + 14.5f, labelP)
            FeeAndStudentPdfGenerator.drawScaledText(
                canvas,
                FeeAndStudentPdfGenerator.fitText(val1.ifBlank { "-" }, valP, if (label2 == null) infoW - 110f else infoW * 0.34f),
                left + 115f,
                yPos + 14.5f,
                valP
            )
            if (label2 != null && val2 != null) {
                val midX = left + 12f + infoW * 0.54f
                FeeAndStudentPdfGenerator.drawScaledText(canvas, label2, midX, yPos + 14.5f, labelP)
                FeeAndStudentPdfGenerator.drawScaledText(canvas, FeeAndStudentPdfGenerator.fitText(val2.ifBlank { "-" }, valP, infoW * 0.25f), midX + 82f, yPos + 14.5f, valP)
            }
        }

        drawFieldRow(y + 4f, "Admission No:", st.admNo, "Adm. Date:", PdfTypographyAndMoneyHelper.istDateFromIso(st.admissionDate).ifBlank { "-" })
        drawFieldRow(y + 28f, "Student Name:", st.name)
        drawFieldRow(y + 52f, "Class & Section:", "${st.className} - ${st.section}", "Roll No:", st.rollNo.toString())
        drawFieldRow(y + 76f, "Date of Birth:", PdfTypographyAndMoneyHelper.istDateFromIso(st.dob).ifBlank { "-" }, "Status:", st.status.ifBlank { "ACTIVE" })
        y += 116f

        canvas.drawRect(left + 12f, y, right - 12f, y + 18f, FeeAndStudentPdfGenerator.fillPaint(FeeAndStudentPdfGenerator.COLOR_SUB_BAND))
        FeeAndStudentPdfGenerator.drawScaledText(canvas, "PARENT / GUARDIAN & CONTACT INFORMATION", left + 18f, y + 12.5f, secTitleP)
        y += 22f

        val fullRowW = contentW - 24f
        fun drawFullRow(label1: String, val1: String, label2: String? = null, val2: String? = null) {
            canvas.drawRect(left + 12f, y, right - 12f, y + 22f, lightStroke)
            FeeAndStudentPdfGenerator.drawScaledText(canvas, label1, left + 18f, y + 14.5f, labelP)
            FeeAndStudentPdfGenerator.drawScaledText(
                canvas,
                FeeAndStudentPdfGenerator.fitText(val1.ifBlank { "-" }, valP, if (label2 == null) fullRowW - 130f else fullRowW * 0.35f),
                left + 135f,
                y + 14.5f,
                valP
            )
            if (label2 != null && val2 != null) {
                val midX = left + 12f + fullRowW * 0.54f
                FeeAndStudentPdfGenerator.drawScaledText(canvas, label2, midX, y + 14.5f, labelP)
                FeeAndStudentPdfGenerator.drawScaledText(canvas, FeeAndStudentPdfGenerator.fitText(val2.ifBlank { "-" }, valP, fullRowW * 0.26f), midX + 95f, y + 14.5f, valP)
            }
            y += 24f
        }

        drawFullRow("Father's Name:", st.fatherName)
        drawFullRow("Mother's Name:", st.motherName)
        drawFullRow("Guardian Mobile 1:", st.mobile, "Second Mobile:", st.secondMobile.ifBlank { "-" })
        drawFullRow("Residential Address:", st.address)
        drawFullRow("Previous School:", st.previousSchool.ifBlank { "-" })
        drawFullRow(
            "Sibling Link / Family:",
            if (bundle.siblingNamesSummary.isNotBlank()) "${st.siblingGroupId} (${bundle.siblingNamesSummary})"
            else st.siblingGroupId.ifBlank { "None linked" }
        )

        y += 6f
        canvas.drawRect(left + 12f, y, right - 12f, y + 18f, FeeAndStudentPdfGenerator.fillPaint(FeeAndStudentPdfGenerator.COLOR_SUB_BAND))
        FeeAndStudentPdfGenerator.drawScaledText(canvas, "TRANSPORT & ENROLLMENT STATUS DETAILS", left + 18f, y + 12.5f, secTitleP)
        y += 22f

        drawFullRow(
            "Uses School Transport:",
            if (st.usesTransport) "YES" else "NO",
            "Monthly Transport:",
            if (st.usesTransport) PdfTypographyAndMoneyHelper.money(st.transportMonthlyAmount) else "N/A"
        )
        drawFullRow("Transport Route Name:", if (st.usesTransport) st.transportRouteName.ifBlank { "-" } else "Not Applicable")
        if (!StudentLifecycle.isActive(st)) {
            drawFullRow("Left School Date:", PdfTypographyAndMoneyHelper.istDateFromIso(st.leftDate).ifBlank { "-" }, "Reason for Leaving:", st.leftReason.ifBlank { "-" })
        }

        y += 14f
        canvas.drawRect(left + 12f, y, right - 12f, y + 54f, tintFill)
        canvas.drawRect(left + 12f, y, right - 12f, y + 54f, lightStroke)
        FeeAndStudentPdfGenerator.drawScaledText(canvas, "DECLARATION BY PARENT / GUARDIAN", left + 18f, y + 14f, labelP)
        val declLines = PdfTypographyAndMoneyHelper.wrap(
            "I hereby declare that the particulars furnished above including the student's date of birth are true and correct, " +
                "and I agree to abide by the rules, fee schedule, and discipline guidelines of the school.",
            normP,
            (contentW - 36f) * 4f
        )
        declLines.take(2).forEachIndexed { idx, line ->
            FeeAndStudentPdfGenerator.drawScaledText(canvas, line, left + 18f, y + 28f + idx * 13f, normP)
        }

        val sigY = A4_H - A4_MARGIN - 36f
        canvas.drawLine(left + 24f, sigY, left + 160f, sigY, borderPaint)
        FeeAndStudentPdfGenerator.drawScaledText(canvas, "Parent / Guardian Signature", left + 32f, sigY + 13f, labelP)

        canvas.drawLine(left + 225f, sigY, left + 355f, sigY, borderPaint)
        FeeAndStudentPdfGenerator.drawScaledText(canvas, "Admission Clerk", left + 255f, sigY + 13f, labelP)

        canvas.drawLine(right - 165f, sigY, right - 24f, sigY, borderPaint)
        FeeAndStudentPdfGenerator.drawScaledText(canvas, "Principal Signature & Seal", right - 152f, sigY + 13f, labelP)

        val sigs = bundle.signatures
        if (sigs != null && sigs.printEnabled) {
            if (sigs.hasSlotConfigured(SignatureSlot.FEE_CLERK) || sigs.hasSlotConfigured(SignatureSlot.CUSTOM)) {
                val clerkSlot = if (sigs.hasSlotConfigured(SignatureSlot.FEE_CLERK)) SignatureSlot.FEE_CLERK else SignatureSlot.CUSTOM
                SignaturePdfDrawHelper.drawSignatureAboveLine(
                    canvas = canvas,
                    signatures = sigs,
                    slot = clerkSlot,
                    anchorX = left + 290f,
                    lineY = sigY,
                    maxWidthPt = 88f,
                    maxHeightPt = 28f,
                    centerAroundX = true
                )
            }
            val rightSlot = sigs.configuredSlots.firstOrNull {
                !it.isSeal && it != SignatureSlot.FEE_CLERK
            } ?: SignatureSlot.PRINCIPAL
            SignaturePdfDrawHelper.drawSignatureAboveLine(
                canvas = canvas,
                signatures = sigs,
                slot = rightSlot,
                anchorX = right - 94f,
                lineY = sigY,
                maxWidthPt = 92f,
                maxHeightPt = 28f,
                centerAroundX = true
            )
            SignaturePdfDrawHelper.drawSchoolSeal(
                canvas = canvas,
                signatures = sigs,
                centerX = right - 185f,
                centerY = sigY - 14f,
                diameterPt = 42f
            )
        }
    }
}
