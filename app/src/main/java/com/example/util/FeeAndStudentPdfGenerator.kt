package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionReportRow
import com.example.domain.DayCollectionRegisterSummary
import com.example.domain.FeeHeadType
import com.example.domain.FeeReceiptRecord
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardSideMode
import com.example.domain.OptionalItemSalesRow
import com.example.domain.PaymentMode
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SessionMonthCode
import com.example.domain.SignatureSlot
import com.example.domain.StudentDueCellBreakdown
import com.example.domain.StudentDuesListRow
import com.example.domain.UpiPaymentConfig
import com.example.domain.UpiPaymentEngine
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class FeeReceiptPdfBundle(
    val school: SchoolEntity,
    val receipt: FeeReceiptRecord,
    val totalStudentRemainingDueAfterReceipt: Int? = null,
    val signatures: ResolvedDocumentSignatures? = null,
    val verifyCode: String = ""
)

data class StudentDuesSlipPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val slipDateIso: String,
    val student: StudentEntity,
    val dueBreakdowns: List<StudentDueCellBreakdown>,
    val totalDueAmount: Int,
    val preparedByName: String = "",
    val upiConfig: UpiPaymentConfig? = null,
    val verifyCode: String = ""
)

data class DayCollectionPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val summary: DayCollectionRegisterSummary
)

data class DuesListPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val filterTitle: String,
    val asOfDateIso: String,
    val rows: List<StudentDuesListRow>
)

data class ConcessionReportPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val filterTitle: String,
    val rows: List<ConcessionReportRow>
)

data class OptionalSalesPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val filterTitle: String,
    val rows: List<OptionalItemSalesRow>
)

data class AdmissionFormPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val student: StudentEntity,
    val siblingNamesSummary: String = "",
    val signatures: ResolvedDocumentSignatures? = null
)

data class StudentIdCardsPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val students: List<StudentEntity>,
    val signatures: ResolvedDocumentSignatures? = null,
    val settings: IdCardPrintSettings = IdCardPrintSettings(sideMode = IdCardSideMode.FRONT_ONLY)
)

/**
 * Offline Native Vector PDF Generators for Fees and Student Register:
 * - A5 Fee Receipt (420 x 595 pt)
 * - A5 Per-Student Dues Slip (420 x 595 pt)
 * - A4 Day Collection Register (595 x 842 pt)
 * - A4 Dues List Report (595 x 842 pt)
 * - A4 Concession Report (595 x 842 pt)
 * - A4 Optional-Item Sales Report (595 x 842 pt)
 * - A4 Student Admission Form (595 x 842 pt)
 * - A4 Multi-Card Student ID Cards (595 x 842 pt, 8 cards per A4 page in 2x4 grid)
 *
 * Uses 4x Paint text scaling (TEXT_SCALE = 4f) for sharp vector typography without overlap.
 * Works 100% offline.
 */
object FeeAndStudentPdfGenerator {

    const val A4_W = 595
    const val A4_H = 842
    const val A5_W = 420
    const val A5_H = 595

    private const val A4_MARGIN = 24f
    private const val A5_MARGIN = 18f
    private const val TEXT_SCALE = 4f
    private const val LETTER_SPACING_EM = 0.015f

    internal val COLOR_BAND = Color.parseColor("#1E3A5F")
    internal val COLOR_SUB_BAND = Color.parseColor("#334E68")
    internal val COLOR_TINT = Color.parseColor("#E6EEF8")
    internal val COLOR_ZEBRA = Color.parseColor("#F8FAFC")
    internal val COLOR_BORDER = Color.parseColor("#64748B")
    internal val COLOR_LIGHT_BORDER = Color.parseColor("#CBD5E1")
    internal val COLOR_TEXT = Color.parseColor("#0F172A")
    internal val COLOR_MUTED = Color.parseColor("#475569")
    private val COLOR_PAID = Color.parseColor("#166534")
    private val COLOR_DUE = Color.parseColor("#B91C1C")
    private val COLOR_CONCESSION = Color.parseColor("#1D4ED8")
    private val COLOR_CANCELLED_BG = Color.parseColor("#FEE2E2")

    // =========================================================================
    // 1. A5 FEE RECEIPT PDF (420 x 595 pt)
    // =========================================================================
    fun generateFeeReceiptPdf(context: Context, bundle: FeeReceiptPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }
        val safeRcp = sanitize(bundle.receipt.receiptNumber, "Receipt")
        val outFile = File(dir, "Fee_Receipt_${safeRcp}.pdf")
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(A5_W, A5_H, 1).create()
            val page = pdf.startPage(pageInfo)
            drawFeeReceiptPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderFeeReceiptPreviewBitmap(
        bundle: FeeReceiptPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A5_W * scale, A5_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawFeeReceiptPage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawFeeReceiptPage(
        canvas: Canvas,
        bundle: FeeReceiptPdfBundle,
        context: Context? = null
    ) {
        val r = bundle.receipt
        val left = A5_MARGIN
        val right = A5_W - A5_MARGIN
        val contentW = right - left

        val borderPaint = strokePaint(COLOR_BORDER, 1f)
        val lightStroke = strokePaint(COLOR_LIGHT_BORDER, 0.7f)
        val bandFill = fillPaint(COLOR_BAND)
        val tintFill = fillPaint(COLOR_TINT)
        val zebraFill = fillPaint(COLOR_ZEBRA)

        val schoolTitleP = textPaint(11.5f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context)
        val schoolSubP = textPaint(7.2f, COLOR_MUTED, bold = false, align = Paint.Align.CENTER, context = context)
        val bandTitleP = textPaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        val labelP = textPaint(7.2f, COLOR_MUTED, bold = true, context = context)
        val valP = textPaint(7.6f, COLOR_TEXT, bold = true, context = context)
        val thP = textPaint(7f, Color.WHITE, bold = true, context = context)
        val tdP = textPaint(7f, COLOR_TEXT, bold = false, context = context)
        val tdBoldP = textPaint(7.2f, COLOR_TEXT, bold = true, context = context)
        val bigTotalP = textPaint(9.5f, COLOR_PAID, bold = true, context = context)
        val dueBoldP = textPaint(8f, COLOR_DUE, bold = true, context = context)
        val footP = textPaint(6.5f, COLOR_MUTED, bold = false, context = context)

        // Outer border
        canvas.drawRect(left, A5_MARGIN, right, A5_H - A5_MARGIN, borderPaint)

        var y = A5_MARGIN + 8f
        // School Logo & Header
        val logoBmp = ImageUtils.decodeBase64ToBitmap(bundle.school.logoBase64)
        if (logoBmp != null) {
            val dst = RectF(left + 8f, y, left + 40f, y + 32f)
            canvas.drawBitmap(logoBmp, null, dst, null)
        }
        val centerX = (left + right) / 2f
        drawScaledText(canvas, bundle.school.name.ifBlank { "SCHOOL FEE RECEIPT" }.uppercase(Locale.US), centerX, y + 12f, schoolTitleP)
        val addrLine = listOf(bundle.school.address, bundle.school.mobile.takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        if (addrLine.isNotBlank()) {
            drawScaledText(canvas, fitText(addrLine, schoolSubP, contentW - 76f), centerX, y + 23f, schoolSubP)
        }
        y += 36f

        // Title Banner
        val bannerTitle = if (r.isCancelled) "FEE RECEIPT (CANCELLED)" else "FEE RECEIPT — SESSION ${r.session}"
        val bannerFill = if (r.isCancelled) fillPaint(COLOR_DUE) else bandFill
        canvas.drawRect(left, y, right, y + 18f, bannerFill)
        drawScaledText(canvas, bannerTitle, centerX, y + 12.5f, bandTitleP)
        y += 22f

        if (r.isCancelled) {
            canvas.drawRect(left + 6f, y, right - 6f, y + 18f, fillPaint(COLOR_CANCELLED_BG))
            val cancelP = textPaint(7f, COLOR_DUE, bold = true, context = context)
            drawScaledText(
                canvas,
                fitText("CANCELLED: ${r.cancelReason} (By ${r.cancelledByName})", cancelP, contentW - 20f),
                left + 10f,
                y + 12f,
                cancelP
            )
            y += 22f
        }

        // Student & Receipt Metadata Box
        val metaTop = y
        val metaH = 54f
        canvas.drawRect(left + 6f, metaTop, right - 6f, metaTop + metaH, zebraFill)
        canvas.drawRect(left + 6f, metaTop, right - 6f, metaTop + metaH, lightStroke)

        val col1X = left + 12f
        val col2X = left + contentW * 0.54f

        drawScaledText(canvas, "Receipt No:", col1X, metaTop + 13f, labelP)
        drawScaledText(canvas, fitText(r.receiptNumber, valP, contentW * 0.35f), col1X + 48f, metaTop + 13f, valP)

        drawScaledText(canvas, "Date:", col2X, metaTop + 13f, labelP)
        drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.istDateFromIso(r.receiptDateIso), valP, contentW * 0.28f), col2X + 38f, metaTop + 13f, valP)

        drawScaledText(canvas, "Student:", col1X, metaTop + 26f, labelP)
        drawScaledText(canvas, fitText(r.studentName, valP, contentW * 0.38f), col1X + 48f, metaTop + 26f, valP)

        drawScaledText(canvas, "Adm No:", col2X, metaTop + 26f, labelP)
        drawScaledText(canvas, fitText(r.studentAdmNo.ifBlank { "-" }, valP, contentW * 0.28f), col2X + 38f, metaTop + 26f, valP)

        drawScaledText(canvas, "Father:", col1X, metaTop + 39f, labelP)
        drawScaledText(canvas, fitText(r.fatherName.ifBlank { "-" }, tdP, contentW * 0.38f), col1X + 48f, metaTop + 39f, tdP)

        drawScaledText(canvas, "Class:", col2X, metaTop + 39f, labelP)
        drawScaledText(canvas, "${r.className}-${r.section} (Roll ${r.rollNo})", col2X + 38f, metaTop + 39f, valP)

        drawScaledText(canvas, "Months:", col1X, metaTop + 50f, labelP)
        drawScaledText(canvas, fitText(r.paidMonthsSummary(), tdBoldP, contentW * 0.38f), col1X + 48f, metaTop + 50f, tdBoldP)

        drawScaledText(canvas, "Mode:", col2X, metaTop + 50f, labelP)
        drawScaledText(canvas, r.paymentMode.label, col2X + 38f, metaTop + 50f, valP)

        y = metaTop + metaH + 8f

        // Line Items Table
        val tLeft = left + 6f
        val tRight = right - 6f
        val tW = tRight - tLeft
        // Columns: S.No (22), Particular (150), Month (38), Gross (44), Conc (38), Paid (48), Bal (32)
        val cSno = 20f
        val cPart = tW - (20f + 38f + 44f + 38f + 46f + 38f)
        val cMon = 38f
        val cGross = 44f
        val cConc = 38f
        val cPaid = 46f

        val x0 = tLeft
        val x1 = x0 + cSno
        val x2 = x1 + cPart
        val x3 = x2 + cMon
        val x4 = x3 + cGross
        val x5 = x4 + cConc
        val x6 = x5 + cPaid
        val x7 = tRight

        val thH = 16f
        canvas.drawRect(x0, y, x7, y + thH, fillPaint(COLOR_SUB_BAND))
        drawScaledText(canvas, "#", x0 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Particular / Fee Head", x1 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Month", x2 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Amount", x3 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Conc.", x4 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Paid", x5 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Due", x6 + 4f, y + 11f, thP)
        y += thH

        val rowH = 15.5f
        val maxRows = 14
        val displayLines = r.lineItems.take(maxRows)
        displayLines.forEachIndexed { idx, item ->
            if (idx % 2 == 1) {
                canvas.drawRect(x0, y, x7, y + rowH, zebraFill)
            }
            canvas.drawRect(x0, y, x7, y + rowH, lightStroke)
            val qtySuffix = if (item.quantity > 1) " (${item.quantity}x${item.unitPrice})" else ""
            val titleStr = fitText(item.title + qtySuffix, tdP, cPart - 8f)
            val mShort = SessionMonthCode.shortLabelFor(item.monthCode)
            drawScaledText(canvas, "${idx + 1}", x0 + 4f, y + 11f, tdP)
            drawScaledText(canvas, titleStr, x1 + 4f, y + 11f, tdP)
            drawScaledText(canvas, mShort, x2 + 4f, y + 11f, tdP)
            drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(item.lineGrossAmount), tdP, cGross - 6f), x3 + 4f, y + 11f, tdP)
            drawScaledText(canvas, if (item.concessionAllocated > 0) fitText(PdfTypographyAndMoneyHelper.money(-item.concessionAllocated), tdP, cConc - 6f) else "-", x4 + 4f, y + 11f, tdP)
            drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(item.paidAllocated), tdBoldP, cPaid - 6f), x5 + 4f, y + 11f, tdBoldP)
            drawScaledText(canvas, if (item.balanceDueAfterLine > 0) fitText(PdfTypographyAndMoneyHelper.money(item.balanceDueAfterLine), tdP, (x7 - x6) - 6f) else PdfTypographyAndMoneyHelper.money(0), x6 + 4f, y + 11f, tdP)
            y += rowH
        }
        if (r.lineItems.size > maxRows) {
            canvas.drawRect(x0, y, x7, y + rowH, lightStroke)
            drawScaledText(canvas, "... +${r.lineItems.size - maxRows} more item(s)", x1 + 4f, y + 11f, tdP)
            y += rowH
        }

        y += 6f

        val policyLine = r.policySnapshot?.takeIf { it.hasAnyPolicyEffect }?.let { snap ->
            buildList {
                if (snap.siblingDiscountPaise > 0L) {
                    val amt = com.example.domain.FeePolicyConfig.paiseToWholeRupees(snap.siblingDiscountPaise)
                    add("Sibling ${PdfTypographyAndMoneyHelper.money(-amt)}")
                }
                if (snap.concessionPaise > 0L) {
                    val label = snap.concessionTypeName.ifBlank { "Scholarship" }
                    val amt = com.example.domain.FeePolicyConfig.paiseToWholeRupees(snap.concessionPaise)
                    add("$label ${PdfTypographyAndMoneyHelper.money(-amt)}")
                }
                if (snap.lateFineChargedPaise > 0L) {
                    val amt = com.example.domain.FeePolicyConfig.paiseToWholeRupees(snap.lateFineChargedPaise)
                    add("Late Fine ${PdfTypographyAndMoneyHelper.money(amt, showPlusSign = true)}")
                } else if (snap.lateFineWaivedPaise > 0L) {
                    val amt = com.example.domain.FeePolicyConfig.paiseToWholeRupees(snap.lateFineWaivedPaise)
                    add("Fine Waived ${PdfTypographyAndMoneyHelper.money(amt)}")
                }
                if (snap.refundableCautionPaise > 0L) {
                    val amt = com.example.domain.FeePolicyConfig.paiseToWholeRupees(snap.refundableCautionPaise)
                    add("Caution(Ref) ${PdfTypographyAndMoneyHelper.money(amt)}")
                }
            }.joinToString(" | ")
        }.orEmpty()

        // Totals & Concession Summary Box
        val sumTop = y
        val sumH = if (policyLine.isNotBlank()) 84f else 74f
        canvas.drawRect(tLeft, sumTop, tRight, sumTop + sumH, tintFill)
        canvas.drawRect(tLeft, sumTop, tRight, sumTop + sumH, borderPaint)

        val leftSumX = tLeft + 8f
        val rightSumLabelX = tLeft + tW * 0.52f
        val rightSumValX = tRight - 8f
        val rightValP = textPaint(7.6f, COLOR_TEXT, bold = true, align = Paint.Align.RIGHT, context = context)
        val rightConcP = textPaint(7.6f, COLOR_CONCESSION, bold = true, align = Paint.Align.RIGHT, context = context)
        val rightBigPaidP = textPaint(9.5f, COLOR_PAID, bold = true, align = Paint.Align.RIGHT, context = context)
        val rightDueP = textPaint(7.8f, COLOR_DUE, bold = true, align = Paint.Align.RIGHT, context = context)

        // Left side of summary box: Concession remark, policy breakdown, payment note, received by
        if (r.concessionAmount > 0) {
            val modeDesc = if (r.concessionMode == ConcessionMode.PERCENTAGE) {
                "Concession (${String.format(Locale.US, "%.1f", r.concessionInputValue)}%)"
            } else {
                "Concession (${PdfTypographyAndMoneyHelper.money(r.concessionAmount)})"
            }
            drawScaledText(canvas, modeDesc, leftSumX, sumTop + 14f, textPaint(7.2f, COLOR_CONCESSION, bold = true, context = context))
            drawScaledText(
                canvas,
                fitText("Remark: ${r.concessionRemark.ifBlank { "-" }}", tdP, tW * 0.48f),
                leftSumX,
                sumTop + 25f,
                tdP
            )
            val givenBy = buildString {
                if (r.concessionGivenByName.isNotBlank()) append("By: ${r.concessionGivenByName}")
                if (r.concessionApprovedByAdminName.isNotBlank()) append(" (Appr: ${r.concessionApprovedByAdminName})")
            }
            if (givenBy.isNotBlank()) {
                drawScaledText(canvas, fitText(givenBy, footP, tW * 0.48f), leftSumX, sumTop + 35f, footP)
            }
        } else {
            drawScaledText(canvas, "Concession: Nil", leftSumX, sumTop + 14f, labelP)
        }

        if (r.paymentNote.isNotBlank()) {
            drawScaledText(canvas, fitText("Note: ${r.paymentNote}", tdP, tW * 0.48f), leftSumX, sumTop + 48f, tdP)
        }
        if (bundle.totalStudentRemainingDueAfterReceipt != null) {
            drawScaledText(
                canvas,
                fitText("Overall Account Due: ${PdfTypographyAndMoneyHelper.money(bundle.totalStudentRemainingDueAfterReceipt)}", dueBoldP, tW * 0.48f),
                leftSumX,
                sumTop + 61f,
                dueBoldP
            )
        }
        if (policyLine.isNotBlank()) {
            drawScaledText(
                canvas,
                fitText("Policy: $policyLine", footP, tW * 0.48f),
                leftSumX,
                sumTop + 74f,
                footP
            )
        }

        // Right side of summary box: Numbers
        drawScaledText(canvas, "Total Before Concession:", rightSumLabelX, sumTop + 14f, labelP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(r.totalBeforeConcession), rightSumValX, sumTop + 14f, rightValP)

        drawScaledText(canvas, "Less Concession:", rightSumLabelX, sumTop + 27f, labelP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(-r.concessionAmount), rightSumValX, sumTop + 27f, rightConcP)

        drawScaledText(canvas, "Net Payable Amount:", rightSumLabelX, sumTop + 40f, labelP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(r.netPayableAmount), rightSumValX, sumTop + 40f, rightValP)

        drawScaledText(canvas, "AMOUNT PAID (${r.paymentMode.label}):", rightSumLabelX, sumTop + 55f, bigTotalP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(r.amountPaid), rightSumValX, sumTop + 55f, rightBigPaidP)

        drawScaledText(canvas, "Balance Due on Receipt:", rightSumLabelX, sumTop + 68f, labelP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(r.balanceDueOnReceipt), rightSumValX, sumTop + 68f, rightDueP)

        // Footer Signatures
        val sigY = (A5_H - A5_MARGIN - 12f).coerceAtLeast(sumTop + sumH + 22f)
        drawScaledText(canvas, "Received By: ${r.receivedByName.ifBlank { "Authorized Clerk" }}", tLeft + 4f, sigY - 10f, tdBoldP)
        val offlineFooter = if (bundle.verifyCode.isNotBlank()) {
            "Offline-First Sync • Verify: ${bundle.verifyCode}"
        } else {
            "Computer generated fee receipt • Offline-First Sync"
        }
        drawScaledText(canvas, offlineFooter, tLeft + 4f, sigY, footP)
        val sigRightP = textPaint(7.2f, COLOR_TEXT, bold = true, align = Paint.Align.RIGHT, context = context)
        drawScaledText(canvas, "Cashier / Authorized Signatory", tRight - 4f, sigY, sigRightP)

        val sigs = bundle.signatures
        if (sigs != null && sigs.printEnabled) {
            val nonSealSlot = sigs.configuredSlots.firstOrNull { !it.isSeal } ?: SignatureSlot.FEE_CLERK
            SignaturePdfDrawHelper.drawSignatureAboveLine(
                canvas = canvas,
                signatures = sigs,
                slot = nonSealSlot,
                anchorX = tRight - 52f,
                lineY = sigY - 9f,
                maxWidthPt = 78f,
                maxHeightPt = 22f,
                centerAroundX = true
            )
            SignaturePdfDrawHelper.drawSchoolSeal(
                canvas = canvas,
                signatures = sigs,
                centerX = (tLeft + tRight) * 0.56f,
                centerY = sigY - 15f,
                diameterPt = 34f
            )
        }
    }

    // =========================================================================
    // 2. A5 PER-STUDENT DUES SLIP PDF (420 x 595 pt)
    // =========================================================================
    fun generateStudentDuesSlipPdf(context: Context, bundle: StudentDuesSlipPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }
        val safeName = sanitize(bundle.student.name, "Student")
        val outFile = File(dir, "Dues_Slip_${safeName}_${sanitize(bundle.slipDateIso, "Date")}.pdf")
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(A5_W, A5_H, 1).create()
            val page = pdf.startPage(pageInfo)
            drawStudentDuesSlipPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderStudentDuesSlipPreviewBitmap(
        bundle: StudentDuesSlipPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A5_W * scale, A5_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawStudentDuesSlipPage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawStudentDuesSlipPage(
        canvas: Canvas,
        bundle: StudentDuesSlipPdfBundle,
        context: Context? = null
    ) {
        val st = bundle.student
        val left = A5_MARGIN
        val right = A5_W - A5_MARGIN
        val contentW = right - left

        val borderPaint = strokePaint(COLOR_BORDER, 1f)
        val lightStroke = strokePaint(COLOR_LIGHT_BORDER, 0.7f)
        val bandFill = fillPaint(COLOR_BAND)
        val tintFill = fillPaint(COLOR_TINT)
        val zebraFill = fillPaint(COLOR_ZEBRA)

        val schoolTitleP = textPaint(11.5f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context)
        val schoolSubP = textPaint(7.2f, COLOR_MUTED, bold = false, align = Paint.Align.CENTER, context = context)
        val bandTitleP = textPaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        val labelP = textPaint(7.2f, COLOR_MUTED, bold = true, context = context)
        val valP = textPaint(7.6f, COLOR_TEXT, bold = true, context = context)
        val thP = textPaint(7.2f, Color.WHITE, bold = true, context = context)
        val tdP = textPaint(7.2f, COLOR_TEXT, bold = false, context = context)
        val tdBoldP = textPaint(7.4f, COLOR_TEXT, bold = true, context = context)
        val dueBigP = textPaint(9.5f, COLOR_DUE, bold = true, context = context)
        val footP = textPaint(6.8f, COLOR_MUTED, bold = false, context = context)

        canvas.drawRect(left, A5_MARGIN, right, A5_H - A5_MARGIN, borderPaint)

        var y = A5_MARGIN + 8f
        val logoBmp = ImageUtils.decodeBase64ToBitmap(bundle.school.logoBase64)
        if (logoBmp != null) {
            val dst = RectF(left + 8f, y, left + 40f, y + 32f)
            canvas.drawBitmap(logoBmp, null, dst, null)
        }
        val centerX = (left + right) / 2f
        drawScaledText(canvas, bundle.school.name.ifBlank { "FEE DUES SLIP" }.uppercase(Locale.US), centerX, y + 12f, schoolTitleP)
        val addrLine = listOf(bundle.school.address, bundle.school.mobile.takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        if (addrLine.isNotBlank()) {
            drawScaledText(canvas, fitText(addrLine, schoolSubP, contentW - 76f), centerX, y + 23f, schoolSubP)
        }
        y += 36f

        canvas.drawRect(left, y, right, y + 18f, bandFill)
        drawScaledText(canvas, "FEE DUES REMINDER SLIP — SESSION ${bundle.session}", centerX, y + 12.5f, bandTitleP)
        y += 22f

        // Student Info Box
        val metaTop = y
        val metaH = 44f
        canvas.drawRect(left + 6f, metaTop, right - 6f, metaTop + metaH, zebraFill)
        canvas.drawRect(left + 6f, metaTop, right - 6f, metaTop + metaH, lightStroke)

        val col1X = left + 12f
        val col2X = left + contentW * 0.56f

        drawScaledText(canvas, "Student:", col1X, metaTop + 13f, labelP)
        drawScaledText(canvas, fitText(st.name, valP, contentW * 0.38f), col1X + 46f, metaTop + 13f, valP)

        drawScaledText(canvas, "Date:", col2X, metaTop + 13f, labelP)
        drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.istDateFromIso(bundle.slipDateIso), valP, contentW * 0.28f), col2X + 38f, metaTop + 13f, valP)

        drawScaledText(canvas, "Father:", col1X, metaTop + 26f, labelP)
        drawScaledText(canvas, fitText(st.fatherName.ifBlank { "-" }, tdP, contentW * 0.38f), col1X + 46f, metaTop + 26f, tdP)

        drawScaledText(canvas, "Class:", col2X, metaTop + 26f, labelP)
        drawScaledText(canvas, "${st.className}-${st.section} (Roll ${st.rollNo})", col2X + 38f, metaTop + 26f, valP)

        drawScaledText(canvas, "Adm No:", col1X, metaTop + 39f, labelP)
        drawScaledText(canvas, st.admNo.ifBlank { "-" }, col1X + 46f, metaTop + 39f, tdP)

        drawScaledText(canvas, "Mobile:", col2X, metaTop + 39f, labelP)
        drawScaledText(canvas, st.mobile.ifBlank { "-" }, col2X + 38f, metaTop + 39f, tdP)

        y = metaTop + metaH + 8f

        // Dues Table
        val tLeft = left + 6f
        val tRight = right - 6f
        val tW = tRight - tLeft
        val cSno = 26f
        val cMon = 72f
        val cHead = tW - (26f + 72f + 76f)
        val x0 = tLeft
        val x1 = x0 + cSno
        val x2 = x1 + cMon
        val x3 = x2 + cHead
        val x4 = tRight

        val thH = 16f
        canvas.drawRect(x0, y, x4, y + thH, fillPaint(COLOR_SUB_BAND))
        drawScaledText(canvas, "S.No", x0 + 4f, y + 11f, thP)
        drawScaledText(canvas, "Month", x1 + 6f, y + 11f, thP)
        drawScaledText(canvas, "Fee Head", x2 + 6f, y + 11f, thP)
        drawScaledText(canvas, "Amount Due", x3 + 6f, y + 11f, thP)
        y += thH

        val rowH = 15.5f
        val maxRows = 18
        if (bundle.dueBreakdowns.isEmpty()) {
            canvas.drawRect(x0, y, x4, y + 22f, lightStroke)
            drawScaledText(canvas, "No pending fee dues. All billed heads are paid.", x1 + 6f, y + 14f, tdBoldP)
            y += 22f
        } else {
            bundle.dueBreakdowns.take(maxRows).forEachIndexed { idx, cell ->
                if (idx % 2 == 1) {
                    canvas.drawRect(x0, y, x4, y + rowH, zebraFill)
                }
                canvas.drawRect(x0, y, x4, y + rowH, lightStroke)
                drawScaledText(canvas, "${idx + 1}", x0 + 6f, y + 11f, tdP)
                drawScaledText(canvas, SessionMonthCode.fullLabelFor(cell.monthCode), x1 + 6f, y + 11f, tdP)
                drawScaledText(canvas, cell.headType.label, x2 + 6f, y + 11f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(cell.dueAmount), tdBoldP, (x4 - x3) - 8f), x3 + 6f, y + 11f, tdBoldP)
                y += rowH
            }
            if (bundle.dueBreakdowns.size > maxRows) {
                canvas.drawRect(x0, y, x4, y + rowH, lightStroke)
                drawScaledText(canvas, "... +${bundle.dueBreakdowns.size - maxRows} more due item(s)", x2 + 6f, y + 11f, tdP)
                y += rowH
            }
        }

        y += 8f
        canvas.drawRect(tLeft, y, tRight, y + 28f, tintFill)
        canvas.drawRect(tLeft, y, tRight, y + 28f, borderPaint)
        drawScaledText(canvas, "TOTAL FEE DUE:", tLeft + 10f, y + 18f, dueBigP)
        val rightDueP = textPaint(10.5f, COLOR_DUE, bold = true, align = Paint.Align.RIGHT, context = context)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(bundle.totalDueAmount), tRight - 10f, y + 18f, rightDueP)
        y += 38f

        val validUpi = bundle.upiConfig?.takeIf {
            com.example.data.cloud.LaunchSuiteFeatureFlags.isUpiSlipQrEnabled() &&
                it.isValidForQr &&
                bundle.totalDueAmount > 0
        }
        val qrMatrix = validUpi?.let { cfg ->
            UpiPaymentEngine.buildUpiPayUri(
                config = cfg,
                amountRupees = bundle.totalDueAmount,
                schoolNameFallback = bundle.school.name,
                studentAdmNo = st.admNo
            )
        }?.let { uri -> CompactQrEncoder.encodeText(uri) }

        if (qrMatrix != null && validUpi != null) {
            val qrSize = 44f
            val qrTop = (y - 6f).coerceAtMost(A5_H - A5_MARGIN - qrSize - 24f)
            CompactQrEncoder.drawOnCanvas(canvas, qrMatrix, tLeft + 4f, qrTop, qrSize, quietModules = 2)
            val txtX = tLeft + qrSize + 12f
            drawScaledText(canvas, "Scan to Pay via UPI (INR ${bundle.totalDueAmount})", txtX, qrTop + 12f, tdBoldP)
            drawScaledText(canvas, fitText("UPI ID: ${validUpi.normalizedVpa}", footP, contentW - qrSize - 20f), txtX, qrTop + 23f, footP)
            val bankHint = listOfNotNull(
                validUpi.bankAccountHint.takeIf { it.isNotBlank() },
                validUpi.ifscCode.takeIf { it.isNotBlank() }?.let { "IFSC $it" }
            ).joinToString(" • ")
            if (bankHint.isNotBlank()) {
                drawScaledText(canvas, fitText(bankHint, footP, contentW - qrSize - 20f), txtX, qrTop + 34f, footP)
            } else if (bundle.verifyCode.isNotBlank()) {
                drawScaledText(canvas, "Verify: ${bundle.verifyCode}", txtX, qrTop + 34f, footP)
            }
        } else {
            drawScaledText(
                canvas,
                "Dear Parent/Guardian, kindly clear the above pending fee dues at the school office at the earliest.",
                tLeft + 4f,
                y,
                footP
            )
            if (bundle.verifyCode.isNotBlank()) {
                drawScaledText(canvas, "Verify: ${bundle.verifyCode}", tLeft + 4f, y + 11f, footP)
            }
        }

        val sigY = A5_H - A5_MARGIN - 12f
        drawScaledText(canvas, "Prepared By: ${bundle.preparedByName.ifBlank { "Fee Clerk" }}", tLeft + 4f, sigY, tdBoldP)
        val sigRightP = textPaint(7.2f, COLOR_TEXT, bold = true, align = Paint.Align.RIGHT, context = context)
        drawScaledText(canvas, "School Office Signatory", tRight - 4f, sigY, sigRightP)
    }

    // =========================================================================
    // 3. A4 DAY COLLECTION REGISTER PDF (595 x 842 pt)
    // =========================================================================
    fun generateDayCollectionPdf(context: Context, bundle: DayCollectionPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }
        val safeRange = sanitize("${bundle.summary.startDateIso}_to_${bundle.summary.endDateIso}", "Date")
        val outFile = File(dir, "Day_Collection_${safeRange}.pdf")
        val pages = buildDayCollectionPages(bundle)
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, pageSlice ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_W, A4_H, index + 1).create()
                val page = pdf.startPage(pageInfo)
                drawDayCollectionPage(page.canvas, bundle, pageSlice, index + 1, pages.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderDayCollectionPreviewBitmaps(
        bundle: DayCollectionPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val pages = buildDayCollectionPages(bundle)
        return pages.mapIndexed { index, slice ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawDayCollectionPage(canvas, bundle, slice, index + 1, pages.size, context)
            canvas.restore()
            bmp
        }
    }

    private data class DayCollectionPageSlice(
        val activeRows: List<FeeReceiptRecord>,
        val cancelledRows: List<FeeReceiptRecord>,
        val startActiveIndex: Int
    )

    private fun buildDayCollectionPages(bundle: DayCollectionPdfBundle): List<DayCollectionPageSlice> {
        val active = bundle.summary.activeReceipts
        val cancelled = bundle.summary.cancelledReceipts
        if (active.isEmpty() && cancelled.isEmpty()) {
            return listOf(DayCollectionPageSlice(emptyList(), emptyList(), 0))
        }
        val rowsPerPage = 24
        val slices = mutableListOf<DayCollectionPageSlice>()
        var offset = 0
        while (offset < active.size) {
            val chunk = active.subList(offset, (offset + rowsPerPage).coerceAtMost(active.size))
            val isLastActiveChunk = (offset + chunk.size) >= active.size
            val canFitCancelled = isLastActiveChunk && (chunk.size + cancelled.size + 3 <= rowsPerPage)
            slices.add(
                DayCollectionPageSlice(
                    activeRows = chunk,
                    cancelledRows = if (canFitCancelled) cancelled else emptyList(),
                    startActiveIndex = offset
                )
            )
            offset += chunk.size
            if (isLastActiveChunk && !canFitCancelled && cancelled.isNotEmpty()) {
                slices.add(DayCollectionPageSlice(emptyList(), cancelled, active.size))
            }
        }
        if (active.isEmpty() && cancelled.isNotEmpty()) {
            slices.add(DayCollectionPageSlice(emptyList(), cancelled, 0))
        }
        return slices
    }

    private fun drawDayCollectionPage(
        canvas: Canvas,
        bundle: DayCollectionPdfBundle,
        slice: DayCollectionPageSlice,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = A4_MARGIN
        val right = A4_W - A4_MARGIN
        val contentW = right - left
        val s = bundle.summary
        val startDateLabel = PdfTypographyAndMoneyHelper.istDateFromIso(s.startDateIso)
        val endDateLabel = PdfTypographyAndMoneyHelper.istDateFromIso(s.endDateIso)

        var y = drawA4SchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "DAY COLLECTION REGISTER ($startDateLabel to $endDateLabel)",
            subtitle = "Session ${bundle.session} • Page $pageNo of $totalPages",
            context = context
        )

        val borderPaint = strokePaint(COLOR_BORDER, 0.9f)
        val lightStroke = strokePaint(COLOR_LIGHT_BORDER, 0.7f)
        val zebraFill = fillPaint(COLOR_ZEBRA)
        val tintFill = fillPaint(COLOR_TINT)
        val thP = textPaint(7.2f, Color.WHITE, bold = true, context = context)
        val tdP = textPaint(7.1f, COLOR_TEXT, bold = false, context = context)
        val tdBoldP = textPaint(7.3f, COLOR_TEXT, bold = true, context = context)

        // Summary Bar on Page 1
        val cashAmt = s.totalByMode[PaymentMode.CASH] ?: 0
        val upiAmt = s.totalByMode[PaymentMode.UPI] ?: 0
        val chqAmt = s.totalByMode[PaymentMode.CHEQUE] ?: 0
        val othAmt = s.totalByMode[PaymentMode.OTHER] ?: 0

        val hasPolicyTotals = s.totalLateFineCollected > 0 || s.totalOneTimeCollected > 0 || s.totalRefundableCautionCollected > 0
        val barHeight = if (hasPolicyTotals) 44f else 32f
        canvas.drawRect(left, y, right, y + barHeight, tintFill)
        canvas.drawRect(left, y, right, y + barHeight, borderPaint)
        drawScaledText(
            canvas,
            fitText(
                "Active Receipts: ${s.activeReceipts.size}   |   Gross: ${PdfTypographyAndMoneyHelper.money(s.totalGrossBeforeConcession)}   |   Concession: ${PdfTypographyAndMoneyHelper.money(s.totalConcessionGiven)}   |   NET COLLECTED: ${PdfTypographyAndMoneyHelper.money(s.totalNetCollected)}",
                tdBoldP,
                contentW - 16f
            ),
            left + 8f,
            y + 13f,
            tdBoldP
        )
        drawScaledText(
            canvas,
            fitText(
                "By Mode — Cash: ${PdfTypographyAndMoneyHelper.money(cashAmt)}   |   UPI: ${PdfTypographyAndMoneyHelper.money(upiAmt)}   |   Cheque: ${PdfTypographyAndMoneyHelper.money(chqAmt)}   |   Other: ${PdfTypographyAndMoneyHelper.money(othAmt)}   |   Cancelled Receipts: ${s.cancelledReceipts.size}",
                tdP,
                contentW - 16f
            ),
            left + 8f,
            y + 26f,
            tdP
        )
        if (hasPolicyTotals) {
            val policyLine = buildList {
                if (s.totalLateFineCollected > 0) add("Late Fine Collected: ${PdfTypographyAndMoneyHelper.money(s.totalLateFineCollected)}")
                if (s.totalOneTimeCollected > 0) add("One-Time / Adm. Fees: ${PdfTypographyAndMoneyHelper.money(s.totalOneTimeCollected)}")
                if (s.totalRefundableCautionCollected > 0) add("Refundable Caution Liability: ${PdfTypographyAndMoneyHelper.money(s.totalRefundableCautionCollected)}")
            }.joinToString("   |   ")
            drawScaledText(canvas, fitText(policyLine, tdP, contentW - 16f), left + 8f, y + 38f, tdP)
        }
        y += barHeight + 8f

        if (slice.activeRows.isNotEmpty() || s.activeReceipts.isEmpty()) {
            // Active Receipts Table Header
            val x0 = left
            val x1 = x0 + 24f   // #
            val x2 = x1 + 92f   // Receipt No
            val x3 = x2 + 54f   // Date
            val x4 = x3 + 116f  // Student
            val x5 = x4 + 48f   // Class
            val x6 = x5 + 72f   // Months
            val x7 = x6 + 42f   // Conc
            val x8 = x7 + 52f   // Paid
            val x9 = right      // Mode

            canvas.drawRect(x0, y, x9, y + 17f, fillPaint(COLOR_SUB_BAND))
            drawScaledText(canvas, "#", x0 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Receipt No.", x1 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Date", x2 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Student Name", x3 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Class", x4 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Months", x5 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Conc.", x6 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Paid", x7 + 4f, y + 12f, thP)
            drawScaledText(canvas, "Mode", x8 + 4f, y + 12f, thP)
            y += 17f

            if (slice.activeRows.isEmpty()) {
                canvas.drawRect(x0, y, x9, y + 20f, lightStroke)
                drawScaledText(canvas, "No active receipts issued in this date range.", x1 + 4f, y + 14f, tdP)
                y += 24f
            } else {
                val rowH = 16f
                slice.activeRows.forEachIndexed { idx, r ->
                    if (idx % 2 == 1) canvas.drawRect(x0, y, x9, y + rowH, zebraFill)
                    canvas.drawRect(x0, y, x9, y + rowH, lightStroke)
                    drawScaledText(canvas, "${slice.startActiveIndex + idx + 1}", x0 + 4f, y + 11.5f, tdP)
                    drawScaledText(canvas, fitText(r.receiptNumber, tdBoldP, 86f), x1 + 4f, y + 11.5f, tdBoldP)
                    drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.istDateFromIso(r.receiptDateIso), tdP, 48f), x2 + 4f, y + 11.5f, tdP)
                    drawScaledText(canvas, fitText(r.studentName, tdP, 110f), x3 + 4f, y + 11.5f, tdP)
                    drawScaledText(canvas, "${r.className}-${r.section}", x4 + 4f, y + 11.5f, tdP)
                    drawScaledText(canvas, fitText(r.paidMonthsSummary(), tdP, 66f), x5 + 4f, y + 11.5f, tdP)
                    drawScaledText(canvas, if (r.concessionAmount > 0) fitText(PdfTypographyAndMoneyHelper.money(r.concessionAmount), tdP, 36f) else "-", x6 + 4f, y + 11.5f, tdP)
                    drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(r.amountPaid), tdBoldP, 46f), x7 + 4f, y + 11.5f, tdBoldP)
                    drawScaledText(canvas, r.paymentMode.label, x8 + 4f, y + 11.5f, tdP)
                    y += rowH
                }
                y += 10f
            }
        }

        // Cancelled Receipts Section (Shown separately as required)
        if (slice.cancelledRows.isNotEmpty()) {
            drawScaledText(
                canvas,
                "CANCELLED RECEIPTS (${slice.cancelledRows.size}) — Excluded from Net Collection Totals",
                left,
                y + 10f,
                textPaint(8f, COLOR_DUE, bold = true, context = context)
            )
            y += 15f
            val x0 = left
            val x1 = x0 + 96f  // Receipt No
            val x2 = x1 + 54f  // Date
            val x3 = x2 + 108f // Student
            val x4 = x3 + 56f  // Orig Paid
            val x5 = right     // Reason & Cancelled By

            canvas.drawRect(x0, y, x5, y + 16f, fillPaint(COLOR_DUE))
            drawScaledText(canvas, "Receipt No.", x0 + 4f, y + 11.5f, thP)
            drawScaledText(canvas, "Date", x1 + 4f, y + 11.5f, thP)
            drawScaledText(canvas, "Student", x2 + 4f, y + 11.5f, thP)
            drawScaledText(canvas, "Amount", x3 + 4f, y + 11.5f, thP)
            drawScaledText(canvas, "Cancellation Reason & Cancelled By", x4 + 4f, y + 11.5f, thP)
            y += 16f

            val rowH = 16f
            slice.cancelledRows.take(15).forEach { r ->
                canvas.drawRect(x0, y, x5, y + rowH, fillPaint(COLOR_CANCELLED_BG))
                canvas.drawRect(x0, y, x5, y + rowH, lightStroke)
                drawScaledText(canvas, fitText(r.receiptNumber, tdBoldP, 90f), x0 + 4f, y + 11.5f, tdBoldP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.istDateFromIso(r.receiptDateIso), tdP, 48f), x1 + 4f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText("${r.studentName} (${r.className}-${r.section})", tdP, 102f), x2 + 4f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(r.amountPaid), tdP, 50f), x3 + 4f, y + 11.5f, tdP)
                drawScaledText(
                    canvas,
                    fitText("${r.cancelReason} [By: ${r.cancelledByName}]", tdP, contentW - 320f),
                    x4 + 4f,
                    y + 11.5f,
                    tdP
                )
                y += rowH
            }
        }

        drawA4Footer(canvas, pageNo, totalPages, context)
    }

    // =========================================================================
    // 4. A4 DUES LIST REPORT PDF (595 x 842 pt)
    // =========================================================================
    fun generateDuesListPdf(context: Context, bundle: DuesListPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }
        val safeTitle = sanitize(bundle.filterTitle, "Dues")
        val outFile = File(dir, "Fee_Dues_List_${safeTitle}.pdf")
        val chunks = if (bundle.rows.isEmpty()) listOf(emptyList()) else bundle.rows.chunked(28)
        val pdf = PdfDocument()
        try {
            chunks.forEachIndexed { idx, chunk ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create()
                val page = pdf.startPage(pageInfo)
                drawDuesListPage(page.canvas, bundle, chunk, idx * 28, idx + 1, chunks.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderDuesListPreviewBitmaps(
        bundle: DuesListPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val chunks = if (bundle.rows.isEmpty()) listOf(emptyList()) else bundle.rows.chunked(28)
        return chunks.mapIndexed { idx, chunk ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawDuesListPage(canvas, bundle, chunk, idx * 28, idx + 1, chunks.size, context)
            canvas.restore()
            bmp
        }
    }

    private fun drawDuesListPage(
        canvas: Canvas,
        bundle: DuesListPdfBundle,
        rows: List<StudentDuesListRow>,
        startOffset: Int,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = A4_MARGIN
        val right = A4_W - A4_MARGIN
        val contentW = right - left
        var y = drawA4SchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "STUDENT FEE DUES LIST — ${bundle.filterTitle}",
            subtitle = "Session ${bundle.session} • As of ${PdfTypographyAndMoneyHelper.istDateFromIso(bundle.asOfDateIso)} • Page $pageNo of $totalPages",
            context = context
        )

        val borderPaint = strokePaint(COLOR_BORDER, 0.9f)
        val lightStroke = strokePaint(COLOR_LIGHT_BORDER, 0.7f)
        val zebraFill = fillPaint(COLOR_ZEBRA)
        val tintFill = fillPaint(COLOR_TINT)
        val thP = textPaint(7.1f, Color.WHITE, bold = true, context = context)
        val tdP = textPaint(7f, COLOR_TEXT, bold = false, context = context)
        val tdBoldP = textPaint(7.2f, COLOR_TEXT, bold = true, context = context)

        val grandTotal = bundle.rows.sumOf { it.totalDueAmount }
        val totalLateFine = bundle.rows.sumOf { it.lateFineAmount }
        val grandWithFine = bundle.rows.sumOf { it.totalWithLateFineAmount }
        val totalTuition = bundle.rows.sumOf { it.dueByHead[FeeHeadType.TUITION] ?: 0 }
        val totalTransport = bundle.rows.sumOf { it.dueByHead[FeeHeadType.TRANSPORT] ?: 0 }
        val totalExam = bundle.rows.sumOf { row ->
            FeeHeadType.examHeads.sumOf { row.dueByHead[it] ?: 0 }
        }

        val barH = if (totalLateFine > 0) 32f else 22f
        canvas.drawRect(left, y, right, y + barH, tintFill)
        canvas.drawRect(left, y, right, y + barH, borderPaint)
        drawScaledText(
            canvas,
            fitText(
                "Students with Dues: ${bundle.rows.size}   |   Tuition Due: ${PdfTypographyAndMoneyHelper.money(totalTuition)}   |   Transport Due: ${PdfTypographyAndMoneyHelper.money(totalTransport)}   |   Exam Due: ${PdfTypographyAndMoneyHelper.money(totalExam)}   |   TOTAL DUE: ${PdfTypographyAndMoneyHelper.money(grandTotal)}",
                tdBoldP,
                contentW - 16f
            ),
            left + 8f,
            y + 14.5f,
            tdBoldP
        )
        if (totalLateFine > 0) {
            drawScaledText(
                canvas,
                fitText(
                    "Estimated Accrued Late Fine: ${PdfTypographyAndMoneyHelper.money(totalLateFine)}   |   TOTAL WITH LATE FINE: ${PdfTypographyAndMoneyHelper.money(grandWithFine)}",
                    tdP,
                    contentW - 16f
                ),
                left + 8f,
                y + 26.5f,
                tdP
            )
        }
        y += barH + 6f

        val x0 = left
        val x1 = x0 + 22f   // #
        val x2 = x1 + 52f   // AdmNo
        val x3 = x2 + 108f  // Name
        val x4 = x3 + 46f   // Class
        val x5 = x4 + 66f   // Mobile
        val x6 = x5 + 88f   // Due Months
        val x7 = x6 + 44f   // Tuition
        val x8 = x7 + 44f   // Trans
        val x9 = x8 + 38f   // Exam
        val x10 = right     // Total

        canvas.drawRect(x0, y, x10, y + 17f, fillPaint(COLOR_SUB_BAND))
        drawScaledText(canvas, "#", x0 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Adm No", x1 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Student Name", x2 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Class", x3 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Mobile", x4 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Due Months", x5 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Tuition", x6 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Trans.", x7 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Exam", x8 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Total", x9 + 3f, y + 12f, thP)
        y += 17f

        if (rows.isEmpty()) {
            canvas.drawRect(x0, y, x10, y + 22f, lightStroke)
            drawScaledText(canvas, "No pending fee dues match the selected filter.", x2 + 4f, y + 15f, tdP)
        } else {
            val rowH = 16f
            rows.forEachIndexed { idx, row ->
                if (idx % 2 == 1) canvas.drawRect(x0, y, x10, y + rowH, zebraFill)
                canvas.drawRect(x0, y, x10, y + rowH, lightStroke)
                val tuit = row.dueByHead[FeeHeadType.TUITION] ?: 0
                val tran = row.dueByHead[FeeHeadType.TRANSPORT] ?: 0
                val exam = FeeHeadType.examHeads.sumOf { row.dueByHead[it] ?: 0 }
                val monthsStr = row.dueMonths.joinToString(",") { SessionMonthCode.shortLabelFor(it) }
                drawScaledText(canvas, "${startOffset + idx + 1}", x0 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(row.student.admNo, tdP, 48f), x1 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(row.student.name, tdBoldP, 102f), x2 + 3f, y + 11.5f, tdBoldP)
                drawScaledText(canvas, "${row.student.className}-${row.student.section}", x3 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(row.student.mobile, tdP, 62f), x4 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(monthsStr, tdP, 82f), x5 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(tuit), tdP, 40f), x6 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(tran), tdP, 40f), x7 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(exam), tdP, 34f), x8 + 3f, y + 11.5f, tdP)
                val totalCellStr = if (row.lateFineAmount > 0) {
                    "${PdfTypographyAndMoneyHelper.money(row.totalDueAmount)}+${PdfTypographyAndMoneyHelper.money(row.lateFineAmount)}"
                } else {
                    PdfTypographyAndMoneyHelper.money(row.totalDueAmount)
                }
                drawScaledText(canvas, fitText(totalCellStr, tdBoldP, (x10 - x9) - 4f), x9 + 3f, y + 11.5f, tdBoldP)
                y += rowH
            }
        }
        drawA4Footer(canvas, pageNo, totalPages, context)
    }

    // =========================================================================
    // 5. A4 CONCESSION REPORT PDF (595 x 842 pt)
    // =========================================================================
    fun generateConcessionReportPdf(context: Context, bundle: ConcessionReportPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }
        val outFile = File(dir, "Concession_Report_${sanitize(bundle.session, "Session")}.pdf")
        val chunks = if (bundle.rows.isEmpty()) listOf(emptyList()) else bundle.rows.chunked(26)
        val pdf = PdfDocument()
        try {
            chunks.forEachIndexed { idx, chunk ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create()
                val page = pdf.startPage(pageInfo)
                drawConcessionReportPage(page.canvas, bundle, chunk, idx * 26, idx + 1, chunks.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderConcessionReportPreviewBitmaps(
        bundle: ConcessionReportPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val chunks = if (bundle.rows.isEmpty()) listOf(emptyList()) else bundle.rows.chunked(26)
        return chunks.mapIndexed { idx, chunk ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawConcessionReportPage(canvas, bundle, chunk, idx * 26, idx + 1, chunks.size, context)
            canvas.restore()
            bmp
        }
    }

    private fun drawConcessionReportPage(
        canvas: Canvas,
        bundle: ConcessionReportPdfBundle,
        rows: List<ConcessionReportRow>,
        startOffset: Int,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = A4_MARGIN
        val right = A4_W - A4_MARGIN
        var y = drawA4SchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "FEE CONCESSION REPORT — ${bundle.filterTitle}",
            subtitle = "Session ${bundle.session} • Page $pageNo of $totalPages",
            context = context
        )

        val borderPaint = strokePaint(COLOR_BORDER, 0.9f)
        val lightStroke = strokePaint(COLOR_LIGHT_BORDER, 0.7f)
        val zebraFill = fillPaint(COLOR_ZEBRA)
        val tintFill = fillPaint(COLOR_TINT)
        val thP = textPaint(7.1f, Color.WHITE, bold = true, context = context)
        val tdP = textPaint(7f, COLOR_TEXT, bold = false, context = context)
        val tdBoldP = textPaint(7.2f, COLOR_TEXT, bold = true, context = context)

        val totalConc = bundle.rows.sumOf { it.concessionAmount }
        canvas.drawRect(left, y, right, y + 22f, tintFill)
        canvas.drawRect(left, y, right, y + 22f, borderPaint)
        drawScaledText(
            canvas,
            fitText(
                "Total Concession Receipts: ${bundle.rows.size}   |   TOTAL CONCESSION GRANTED: ${PdfTypographyAndMoneyHelper.money(totalConc)}",
                tdBoldP,
                right - left - 16f
            ),
            left + 8f,
            y + 14.5f,
            tdBoldP
        )
        y += 28f

        val x0 = left
        val x1 = x0 + 22f   // #
        val x2 = x1 + 88f   // Receipt No
        val x3 = x2 + 54f   // Date
        val x4 = x3 + 104f  // Student
        val x5 = x4 + 44f   // Class
        val x6 = x5 + 52f   // Conc Amt
        val x7 = x6 + 105f  // Remark
        val x8 = right      // Given / Approved By

        canvas.drawRect(x0, y, x8, y + 17f, fillPaint(COLOR_SUB_BAND))
        drawScaledText(canvas, "#", x0 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Receipt No.", x1 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Date", x2 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Student Name", x3 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Class", x4 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Concession", x5 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Remark", x6 + 3f, y + 12f, thP)
        drawScaledText(canvas, "Given / Approved By", x7 + 3f, y + 12f, thP)
        y += 17f

        if (rows.isEmpty()) {
            canvas.drawRect(x0, y, x8, y + 22f, lightStroke)
            drawScaledText(canvas, "No concessions granted in this period.", x1 + 4f, y + 15f, tdP)
        } else {
            val rowH = 16.5f
            rows.forEachIndexed { idx, row ->
                if (idx % 2 == 1) canvas.drawRect(x0, y, x8, y + rowH, zebraFill)
                canvas.drawRect(x0, y, x8, y + rowH, lightStroke)
                val givenStr = buildString {
                    append(row.givenByName.ifBlank { "-" })
                    if (row.approvedByAdminName.isNotBlank()) append(" (${row.approvedByAdminName})")
                }
                drawScaledText(canvas, "${startOffset + idx + 1}", x0 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(row.receiptNumber, tdP, 82f), x1 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.istDateFromIso(row.receiptDateIso), tdP, 48f), x2 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(row.studentName, tdBoldP, 98f), x3 + 3f, y + 11.5f, tdBoldP)
                drawScaledText(canvas, "${row.className}-${row.section}", x4 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(row.concessionAmount), tdBoldP, 46f), x5 + 3f, y + 11.5f, tdBoldP)
                drawScaledText(canvas, fitText(row.remark, tdP, 99f), x6 + 3f, y + 11.5f, tdP)
                drawScaledText(canvas, fitText(givenStr, tdP, x8 - x7 - 6f), x7 + 3f, y + 11.5f, tdP)
                y += rowH
            }
        }
        drawA4Footer(canvas, pageNo, totalPages, context)
    }

    // =========================================================================
    // 6. A4 OPTIONAL-ITEM SALES REPORT PDF (595 x 842 pt)
    // =========================================================================
    fun generateOptionalSalesPdf(context: Context, bundle: OptionalSalesPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }
        val outFile = File(dir, "Optional_Item_Sales_${sanitize(bundle.session, "Session")}.pdf")
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create()
            val page = pdf.startPage(pageInfo)
            drawOptionalSalesPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderOptionalSalesPreviewBitmap(
        bundle: OptionalSalesPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawOptionalSalesPage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawOptionalSalesPage(
        canvas: Canvas,
        bundle: OptionalSalesPdfBundle,
        context: Context? = null
    ) {
        val left = A4_MARGIN
        val right = A4_W - A4_MARGIN
        var y = drawA4SchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "OPTIONAL ITEMS & OTHER CHARGES SALES REPORT",
            subtitle = "Session ${bundle.session} • ${bundle.filterTitle}",
            context = context
        )

        val borderPaint = strokePaint(COLOR_BORDER, 0.9f)
        val lightStroke = strokePaint(COLOR_LIGHT_BORDER, 0.7f)
        val zebraFill = fillPaint(COLOR_ZEBRA)
        val tintFill = fillPaint(COLOR_TINT)
        val thP = textPaint(7.4f, Color.WHITE, bold = true, context = context)
        val tdP = textPaint(7.4f, COLOR_TEXT, bold = false, context = context)
        val tdBoldP = textPaint(7.6f, COLOR_TEXT, bold = true, context = context)

        val totalQty = bundle.rows.sumOf { it.totalQuantitySold }
        val totalGross = bundle.rows.sumOf { it.totalGrossAmount }
        val totalNet = bundle.rows.sumOf { it.totalNetCollected }

        canvas.drawRect(left, y, right, y + 22f, tintFill)
        canvas.drawRect(left, y, right, y + 22f, borderPaint)
        drawScaledText(
            canvas,
            fitText(
                "Items Sold: ${bundle.rows.size}   |   Total Quantity: $totalQty   |   Gross Sales: ${PdfTypographyAndMoneyHelper.money(totalGross)}   |   Net Collected: ${PdfTypographyAndMoneyHelper.money(totalNet)}",
                tdBoldP,
                right - left - 16f
            ),
            left + 8f,
            y + 14.5f,
            tdBoldP
        )
        y += 28f

        val x0 = left
        val x1 = x0 + 34f
        val x2 = x1 + 220f
        val x3 = x2 + 80f
        val x4 = x3 + 80f
        val x5 = x4 + 80f
        val x6 = right

        canvas.drawRect(x0, y, x6, y + 18f, fillPaint(COLOR_SUB_BAND))
        drawScaledText(canvas, "S.No", x0 + 4f, y + 12.5f, thP)
        drawScaledText(canvas, "Optional Item / Charge Name", x1 + 6f, y + 12.5f, thP)
        drawScaledText(canvas, "Qty Sold", x2 + 6f, y + 12.5f, thP)
        drawScaledText(canvas, "Receipts", x3 + 6f, y + 12.5f, thP)
        drawScaledText(canvas, "Gross Value", x4 + 6f, y + 12.5f, thP)
        drawScaledText(canvas, "Net Collected", x5 + 6f, y + 12.5f, thP)
        y += 18f

        if (bundle.rows.isEmpty()) {
            canvas.drawRect(x0, y, x6, y + 22f, lightStroke)
            drawScaledText(canvas, "No optional items or custom charges sold in this period.", x1 + 6f, y + 15f, tdP)
        } else {
            val rowH = 18f
            bundle.rows.take(32).forEachIndexed { idx, row ->
                if (idx % 2 == 1) canvas.drawRect(x0, y, x6, y + rowH, zebraFill)
                canvas.drawRect(x0, y, x6, y + rowH, lightStroke)
                drawScaledText(canvas, "${idx + 1}", x0 + 6f, y + 12.5f, tdP)
                drawScaledText(canvas, fitText(row.itemName, tdBoldP, 210f), x1 + 6f, y + 12.5f, tdBoldP)
                drawScaledText(canvas, "${row.totalQuantitySold}", x2 + 6f, y + 12.5f, tdP)
                drawScaledText(canvas, "${row.receiptCount}", x3 + 6f, y + 12.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(row.totalGrossAmount), tdP, 70f), x4 + 6f, y + 12.5f, tdP)
                drawScaledText(canvas, fitText(PdfTypographyAndMoneyHelper.money(row.totalNetCollected), tdBoldP, (x6 - x5) - 10f), x5 + 6f, y + 12.5f, tdBoldP)
                y += rowH
            }
        }
        drawA4Footer(canvas, 1, 1, context)
    }

    // =========================================================================
    // 7. A4 STUDENT ADMISSION FORM PDF (595 x 842 pt) — Extracted delegate
    // =========================================================================
    fun generateAdmissionFormPdf(context: Context, bundle: AdmissionFormPdfBundle): File =
        StudentAdmissionFormPdfGenerator.generateAdmissionFormPdf(context, bundle)

    fun renderAdmissionFormPreviewBitmap(
        bundle: AdmissionFormPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap =
        StudentAdmissionFormPdfGenerator.renderAdmissionFormPreviewBitmap(bundle, scale, context)

    // =========================================================================
    // 8. STUDENT ID CARDS PDF — Thin delegates to IdCardPdfGenerator (TASK Q1-c)
    // =========================================================================
    fun generateStudentIdCardsPdf(context: Context, bundle: StudentIdCardsPdfBundle): File =
        IdCardPdfGenerator.generateStudentIdCardsPdf(context, bundle, bundle.settings)

    fun renderStudentIdCardsPreviewBitmaps(bundle: StudentIdCardsPdfBundle, scale: Int = 2): List<Bitmap> =
        IdCardPdfGenerator.renderStudentIdCardsPreviewBitmaps(bundle, scale, bundle.settings)

    // =========================================================================
    // SHARED DRAWING & TEXT HELPERS
    // =========================================================================
    internal fun drawA4SchoolHeader(
        canvas: Canvas,
        school: SchoolEntity,
        title: String,
        subtitle: String,
        context: Context? = null
    ): Float {
        val left = A4_MARGIN
        val right = A4_W - A4_MARGIN
        val contentW = right - left
        val centerX = (left + right) / 2f

        var y = A4_MARGIN
        val logoBmp = ImageUtils.decodeBase64ToBitmap(school.logoBase64)
        if (logoBmp != null) {
            val dst = RectF(left + 4f, y, left + 40f, y + 36f)
            canvas.drawBitmap(logoBmp, null, dst, null)
        }

        val schoolP = textPaint(13f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context)
        val addrP = textPaint(7.8f, COLOR_MUTED, bold = false, align = Paint.Align.CENTER, context = context)
        drawScaledText(canvas, school.name.ifBlank { "SCHOOL REPORT" }.uppercase(Locale.US), centerX, y + 14f, schoolP)
        val addrLine = listOf(school.address, school.mobile.takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        if (addrLine.isNotBlank()) {
            drawScaledText(canvas, fitText(addrLine, addrP, contentW - 84f), centerX, y + 26f, addrP)
        }
        y += 40f

        canvas.drawRect(left, y, right, y + 20f, fillPaint(COLOR_BAND))
        val bandP = textPaint(8.8f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        drawScaledText(canvas, fitText(title, bandP, contentW - 16f), centerX, y + 13.5f, bandP)
        y += 24f

        val subP = textPaint(7.6f, COLOR_MUTED, bold = true, context = context)
        drawScaledText(canvas, fitText(subtitle, subP, contentW - 4f), left + 2f, y + 8f, subP)
        return y + 14f
    }

    private fun drawA4Footer(canvas: Canvas, pageNo: Int, totalPages: Int, context: Context? = null) {
        val y = A4_H - 12f
        val p = textPaint(6.8f, COLOR_MUTED, bold = false, context = context)
        drawScaledText(canvas, "Generated offline • School Fee & Register Module", A4_MARGIN, y, p)
        val rp = textPaint(6.8f, COLOR_MUTED, bold = true, align = Paint.Align.RIGHT, context = context)
        drawScaledText(canvas, "Page $pageNo of $totalPages", A4_W - A4_MARGIN, y, rp)
    }

    internal fun textPaint(
        sizePt: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
        context: Context? = null
    ): Paint = PdfTypographyAndMoneyHelper.paint(
        context = context,
        sizePx = sizePt * TEXT_SCALE,
        bold = bold,
        color = color,
        align = align,
        letterSpacingEm = LETTER_SPACING_EM
    )

    internal fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.FILL
        this.color = color
    }

    internal fun strokePaint(color: Int, widthPt: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        this.color = color
        this.strokeWidth = widthPt
    }

    internal fun fitText(text: String, paint: Paint, maxWidthPt: Float): String {
        if (maxWidthPt <= 6f) return ""
        return PdfTypographyAndMoneyHelper.fitText(text, paint, maxWidthPt * TEXT_SCALE)
    }

    internal fun drawScaledText(canvas: Canvas, text: String, xPt: Float, yPt: Float, paint: Paint) {
        if (text.isEmpty()) return
        canvas.save()
        canvas.translate(xPt, yPt)
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(text, 0f, 0f, paint)
        canvas.restore()
    }

    internal fun sanitize(raw: String, fallback: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').ifBlank { fallback }
}
