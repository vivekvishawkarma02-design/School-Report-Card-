package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookMonthSummary
import com.example.domain.CertificateType
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SignatureSlot
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class CertificatePdfBundle(
    val school: SchoolEntity,
    val certificate: SchoolCertificateRecord,
    val signatures: ResolvedDocumentSignatures? = null
)

data class CashBookDayBookPdfBundle(
    val school: SchoolEntity,
    val summary: CashBookDaySummary
)

data class CashBookMonthSummaryPdfBundle(
    val school: SchoolEntity,
    val summary: CashBookMonthSummary
)

data class CashBookCategoryExpensePdfBundle(
    val school: SchoolEntity,
    val summary: CashBookMonthSummary
)

/**
 * Offline Native Vector A4 PDF Generators:
 * - Official A4 Portrait Transfer Certificate (TC), Bonafide Certificate, and Character Certificate
 *   (with school logo, header, decorative border, unique certificate number, student particulars,
 *   date, Principal signature line, reserved school seal space (blank when seal is off/missing), and diagonal red CANCELLED watermark if cancelled)
 * - A4 Portrait Cash Book Day Book (opening balance, fee receipts, manual other income,
 *   expenses, closing balance, counted cash & difference)
 * - A4 Portrait Cash Book Month Summary (daily totals + monthly totals)
 * - A4 Portrait Cash Book Category-Wise Expense Report
 *
 * Uses 4x Paint text scaling (TEXT_SCALE = 4f) for sharp, zero-overlap typography completely offline.
 */
object CertificatesAndCashBookPdfGenerator {

    const val A4_W = 595
    const val A4_H = 842
    private const val MARGIN = 28f
    private const val TEXT_SCALE = 4f
    private const val LETTER_SPACING_EM = 0.015f

    private val COLOR_PRIMARY = Color.parseColor("#1E3A5F")
    private val COLOR_GOLD = Color.parseColor("#B47B1B")
    private val COLOR_TINT = Color.parseColor("#EEF4FA")
    private val COLOR_ZEBRA = Color.parseColor("#F8FAFC")
    private val COLOR_BORDER = Color.parseColor("#64748B")
    private val COLOR_LIGHT_BORDER = Color.parseColor("#CBD5E1")
    private val COLOR_TEXT = Color.parseColor("#0F172A")
    private val COLOR_MUTED = Color.parseColor("#475569")
    private val COLOR_GREEN = Color.parseColor("#166534")
    private val COLOR_RED = Color.parseColor("#B91C1C")
    private val COLOR_CANCELLED_BG = Color.parseColor("#FEE2E2")

    // =========================================================================
    // 1. A4 CERTIFICATES (TC, BONAFIDE, CHARACTER)
    // =========================================================================
    fun generateCertificatePdf(context: Context, bundle: CertificatePdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase10_pdfs").apply { mkdirs() }
        val safeNo = sanitize(bundle.certificate.certificateNumber, "Cert")
        val outFile = File(dir, "${bundle.certificate.certificateType.numberPrefix}_${safeNo}.pdf")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            drawCertificatePage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderCertificatePreviewBitmap(
        bundle: CertificatePdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawCertificatePage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    internal fun drawCertificatePage(
        canvas: Canvas,
        bundle: CertificatePdfBundle,
        context: Context? = null
    ) {
        val school = bundle.school
        val c = bundle.certificate
        val left = MARGIN
        val right = A4_W - MARGIN
        val contentW = right - left

        // Double official border frame
        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_PRIMARY
            strokeWidth = 2.4f
        }
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_GOLD
            strokeWidth = 1.0f
        }
        canvas.drawRect(RectF(16f, 16f, A4_W - 16f, A4_H - 16f), outerPaint)
        canvas.drawRect(RectF(21f, 21f, A4_W - 21f, A4_H - 21f), innerPaint)

        // Header band with school logo + details
        var y = 34f
        val headerH = 88f
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY }
        canvas.drawRect(RectF(left, y, right, y + headerH), bandPaint)

        // Logo box on left
        val logoBox = RectF(left + 12f, y + 10f, left + 76f, y + 74f)
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(logoBox, 6f, 6f, whiteFill)
        val logoBmp = ImageUtils.decodeBase64ToBitmap(school.logoBase64)
        if (logoBmp != null) {
            canvas.drawBitmap(logoBmp, null, RectF(logoBox.left + 4f, logoBox.top + 4f, logoBox.right - 4f, logoBox.bottom - 4f), null)
        } else {
            val initPaint = makePaint(16f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
            drawScaledText(canvas, school.name.take(3).uppercase(Locale.US), logoBox.centerX(), logoBox.centerY() + 6f, initPaint)
        }

        val textCenterX = (left + 84f + right - 12f) / 2f
        val schoolTitlePaint = makePaint(17f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        val schoolSubPaint = makePaint(9.5f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER, context = context)
        drawScaledText(canvas, ellipsize(school.name.uppercase(Locale.US), 42), textCenterX, y + 30f, schoolTitlePaint)
        if (school.address.isNotBlank()) {
            drawScaledText(canvas, ellipsize(school.address, 65), textCenterX, y + 49f, schoolSubPaint)
        }
        val contact = buildList {
            if (school.mobile.isNotBlank()) add("Mob: ${school.mobile}")
            if (school.email.isNotBlank()) add("Email: ${school.email}")
        }.joinToString("  |  ")
        if (contact.isNotBlank()) {
            drawScaledText(canvas, ellipsize(contact, 72), textCenterX, y + 66f, schoolSubPaint)
        }
        y += headerH + 18f

        // Official Certificate Title Ribbon
        val ribbonW = 290f
        val ribbonLeft = (A4_W - ribbonW) / 2f
        val ribbonRect = RectF(ribbonLeft, y, ribbonLeft + ribbonW, y + 30f)
        val ribbonFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TINT }
        val ribbonStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_GOLD
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(ribbonRect, 5f, 5f, ribbonFill)
        canvas.drawRoundRect(ribbonRect, 5f, 5f, ribbonStroke)
        drawScaledText(
            canvas,
            c.certificateType.englishTitle.uppercase(Locale.US),
            A4_W / 2f,
            y + 20f,
            makePaint(13f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
        )
        y += 44f

        // Metadata row: Certificate No. | Session | Date
        val metaBold = makePaint(10f, COLOR_TEXT, bold = true, context = context)
        val metaRight = makePaint(10f, COLOR_TEXT, bold = true, align = Paint.Align.RIGHT, context = context)
        val issueDateLabel = PdfTypographyAndMoneyHelper.istDateFromIso(c.issueDateIso)
        drawScaledText(canvas, "Certificate No.: ${c.certificateNumber}", left + 6f, y, metaBold)
        drawScaledText(canvas, "Session: ${c.session}", A4_W / 2f, y, makePaint(10f, COLOR_MUTED, bold = true, align = Paint.Align.CENTER, context = context))
        drawScaledText(canvas, "Date: $issueDateLabel", right - 6f, y, metaRight)
        y += 12f
        drawHorizontalRule(canvas, left + 4f, right - 4f, y, COLOR_LIGHT_BORDER, 1f)
        y += 18f

        if (c.reissuedFromCertNumber.isNotBlank()) {
            drawScaledText(
                canvas,
                "Re-issued in place of cancelled certificate: ${c.reissuedFromCertNumber}",
                left + 6f,
                y,
                makePaint(8.5f, COLOR_MUTED, italic = true, context = context)
            )
            y += 16f
        }

        // Body tailored per certificate type
        when (c.certificateType) {
            CertificateType.TC -> y = drawTransferCertificateBody(canvas, school, c, left + 6f, right - 6f, y, context)
            CertificateType.BONAFIDE -> y = drawBonafideCertificateBody(canvas, school, c, left + 6f, right - 6f, y, context)
            CertificateType.CHARACTER -> y = drawCharacterCertificateBody(canvas, school, c, left + 6f, right - 6f, y, context)
        }

        // Cancelled banner & diagonal watermark if cancelled
        if (c.isCancelled) {
            val warnRect = RectF(left + 12f, y.coerceAtMost(625f), right - 12f, (y + 38f).coerceAtMost(665f))
            canvas.drawRoundRect(warnRect, 4f, 4f, Paint().apply { color = COLOR_CANCELLED_BG })
            drawScaledText(
                canvas,
                "CANCELLED ON ${formatEpochDate(c.cancelledAtMs)} BY ${c.cancelledByName} — REASON: ${ellipsize(c.cancelReason, 54)}",
                warnRect.centerX(),
                warnRect.centerY() + 4f,
                makePaint(8.5f, COLOR_RED, bold = true, align = Paint.Align.CENTER, context = context)
            )

            canvas.save()
            canvas.rotate(-32f, A4_W / 2f, A4_H / 2f)
            val wmPaint = makePaint(62f, Color.argb(46, 185, 28, 28), bold = true, align = Paint.Align.CENTER, context = context)
            drawScaledText(canvas, "CANCELLED", A4_W / 2f, A4_H / 2f + 16f, wmPaint)
            canvas.restore()
        }

        // Signature Block at bottom
        val sigY = A4_H - 122f
        drawHorizontalRule(canvas, left + 10f, left + 150f, sigY, COLOR_BORDER, 0.9f)
        drawScaledText(canvas, "Prepared / Checked By", left + 80f, sigY + 14f, makePaint(9f, COLOR_MUTED, bold = true, align = Paint.Align.CENTER, context = context))
        drawScaledText(canvas, ellipsize(c.issuedByName, 26), left + 80f, sigY + 27f, makePaint(8.5f, COLOR_TEXT, align = Paint.Align.CENTER, context = context))

        // Reserved school seal area in center (stays blank when seal is switched off or not uploaded;
        // layout coordinates remain identical so nothing moves)
        val sealRect = RectF(A4_W / 2f - 46f, sigY - 46f, A4_W / 2f + 46f, sigY + 8f)

        // Principal signature on right
        drawHorizontalRule(canvas, right - 165f, right - 10f, sigY, COLOR_BORDER, 0.9f)
        drawScaledText(canvas, "Principal / Headmaster", right - 87.5f, sigY + 14f, makePaint(9.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context))
        drawScaledText(canvas, ellipsize(school.name, 30), right - 87.5f, sigY + 27f, makePaint(8.5f, COLOR_MUTED, align = Paint.Align.CENTER, context = context))

        val sigs = bundle.signatures
        if (sigs != null && sigs.printEnabled && !c.isCancelled) {
            val leftSlot = when {
                sigs.hasSlotConfigured(SignatureSlot.CLASS_TEACHER) -> SignatureSlot.CLASS_TEACHER
                sigs.hasSlotConfigured(SignatureSlot.FEE_CLERK) -> SignatureSlot.FEE_CLERK
                sigs.hasSlotConfigured(SignatureSlot.CUSTOM) -> SignatureSlot.CUSTOM
                else -> null
            }
            if (leftSlot != null) {
                SignaturePdfDrawHelper.drawSignatureAboveLine(
                    canvas = canvas,
                    signatures = sigs,
                    slot = leftSlot,
                    anchorX = left + 80f,
                    lineY = sigY,
                    maxWidthPt = 104f,
                    maxHeightPt = 32f,
                    centerAroundX = true
                )
            }

            val principalSlot = when {
                sigs.hasSlotConfigured(SignatureSlot.PRINCIPAL) -> SignatureSlot.PRINCIPAL
                sigs.hasSlotConfigured(SignatureSlot.DIRECTOR_OWNER) -> SignatureSlot.DIRECTOR_OWNER
                else -> SignatureSlot.PRINCIPAL
            }
            val principalCenterX = right - 87.5f
            SignaturePdfDrawHelper.drawSignatureAboveLine(
                canvas = canvas,
                signatures = sigs,
                slot = principalSlot,
                anchorX = principalCenterX,
                lineY = sigY,
                maxWidthPt = 112f,
                maxHeightPt = 34f,
                centerAroundX = true
            )

            val isTc = c.certificateType == CertificateType.TC
            val sealCenterX = if (isTc) {
                SignaturePdfDrawHelper.resolveTcSealCenterX(
                    pageLeft = left,
                    pageRight = right,
                    principalCenterX = principalCenterX,
                    position = sigs.tcSealPosition
                )
            } else {
                sealRect.centerX()
            }
            val sealDiameter = if (isTc) sigs.tcSealSize.sizePt else 48f
            SignaturePdfDrawHelper.drawSchoolSeal(
                canvas = canvas,
                signatures = sigs,
                centerX = sealCenterX,
                centerY = sealRect.centerY(),
                diameterPt = sealDiameter
            )
        }

        // Footer bar
        val footerY = A4_H - 36f
        drawHorizontalRule(canvas, left, right, footerY - 12f, COLOR_LIGHT_BORDER, 0.7f)
        drawScaledText(
            canvas,
            "Issued Date: $issueDateLabel  |  Admission No.: ${c.studentAdmNo}  |  Cert No.: ${c.certificateNumber}",
            A4_W / 2f,
            footerY,
            makePaint(8f, COLOR_MUTED, align = Paint.Align.CENTER, context = context)
        )
    }

    private fun drawTransferCertificateBody(
        canvas: Canvas,
        school: SchoolEntity,
        c: SchoolCertificateRecord,
        left: Float,
        right: Float,
        startY: Float,
        context: Context? = null
    ): Float {
        var y = startY
        val intro = "This is to certify that the following particulars of the student are true and correct as per the School Admission Register of ${school.name}."
        y = drawWrappedParagraph(canvas, intro, left, right, y, 10f, COLOR_TEXT, lineHeight = 15f, context = context)
        y += 10f

        val rows = listOf(
            "1. Admission No." to c.studentAdmNo.ifBlank { "-" },
            "2. Name of Pupil" to c.studentName.ifBlank { "-" },
            "3. Father's / Guardian's Name" to c.fatherName.ifBlank { "-" },
            "4. Mother's Name" to c.motherName.ifBlank { "-" },
            "5. Date of Birth (as per register)" to PdfTypographyAndMoneyHelper.istDateFromIso(c.dob).ifBlank { "-" },
            "6. Date of First Admission" to PdfTypographyAndMoneyHelper.istDateFromIso(c.admissionDate).ifBlank { "-" },
            "7. Class & Section Last Studied" to "${c.className} - Section ${c.section} (Roll No. ${c.rollNo})",
            "8. Academic Session" to c.session,
            "9. Last Date of Attendance" to PdfTypographyAndMoneyHelper.istDateFromIso(c.lastAttendanceDateIso.ifBlank { c.issueDateIso }),
            "10. Promotion / Result Status" to c.promotionStatus.ifBlank { "As per annual record" },
            "11. Fee & School Dues Status" to c.feeDuesStatus.ifBlank { "All school dues cleared" },
            "12. Reason for Leaving School" to c.reasonForLeaving.ifBlank { "Parent's request" },
            "13. General Conduct & Behaviour" to c.conduct.ifBlank { "Good" },
            "14. Residential Address" to c.address.ifBlank { "-" },
            "15. Any Other Remarks" to c.remarks.ifBlank { "Wishing the student bright success ahead." }
        )

        val rowH = 26f
        val splitX = left + (right - left) * 0.44f
        val stroke = Paint().apply {
            style = Paint.Style.STROKE
            color = COLOR_LIGHT_BORDER
            strokeWidth = 0.7f
        }
        val zebra = Paint().apply { color = COLOR_ZEBRA }
        val labelPaint = makePaint(9.5f, COLOR_PRIMARY, bold = true, context = context)
        val valPaint = makePaint(9.5f, COLOR_TEXT, bold = false, context = context)

        rows.forEachIndexed { idx, (label, value) ->
            val rect = RectF(left, y, right, y + rowH)
            if (idx % 2 == 1) canvas.drawRect(rect, zebra)
            canvas.drawRect(rect, stroke)
            canvas.drawLine(splitX, y, splitX, y + rowH, stroke)
            drawScaledText(canvas, label, left + 8f, y + 17f, labelPaint)
            drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(value, valPaint, (right - splitX - 16f) * TEXT_SCALE), splitX + 8f, y + 17f, valPaint)
            y += rowH
        }
        return y + 14f
    }

    private fun drawBonafideCertificateBody(
        canvas: Canvas,
        school: SchoolEntity,
        c: SchoolCertificateRecord,
        left: Float,
        right: Float,
        startY: Float,
        context: Context? = null
    ): Float {
        var y = startY + 12f
        drawScaledText(
            canvas,
            "TO WHOMSOEVER IT MAY CONCERN",
            (left + right) / 2f,
            y,
            makePaint(12f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
        )
        y += 28f

        val p1 = "This is to certify that Master / Kumari ${c.studentName.uppercase(Locale.US)}, " +
            "Son / Daughter of Shri ${c.fatherName.ifBlank { "____________________" }}" +
            (if (c.motherName.isNotBlank()) " and Smt. ${c.motherName}" else "") +
            ", bearing Admission No. ${c.studentAdmNo.ifBlank { "-" }}, is a bonafide student of " +
            "${school.name} studying in Class ${c.className} (Section ${c.section}, Roll No. ${c.rollNo}) " +
            "during the academic session ${c.session}."
        y = drawWrappedParagraph(canvas, p1, left + 6f, right - 6f, y, 11.5f, COLOR_TEXT, lineHeight = 20f, context = context)
        y += 18f

        val details = listOf(
            "Student Full Name" to c.studentName,
            "Admission Number" to c.studentAdmNo.ifBlank { "-" },
            "Father's Name" to c.fatherName.ifBlank { "-" },
            "Mother's Name" to c.motherName.ifBlank { "-" },
            "Date of Birth" to PdfTypographyAndMoneyHelper.istDateFromIso(c.dob).ifBlank { "-" },
            "Class & Section" to "${c.className} - ${c.section}",
            "Academic Session" to c.session,
            "Residential Address" to c.address.ifBlank { "-" },
            "Conduct" to c.conduct.ifBlank { "Good" }
        )
        y = drawKeyValueBox(canvas, details, left + 6f, right - 6f, y, context)
        y += 18f

        val p2 = if (c.remarks.isNotBlank()) {
            "Remarks / Purpose: ${c.remarks}"
        } else {
            "To the best of our knowledge, the student bears a ${c.conduct.lowercase(Locale.US)} moral character. " +
                "This certificate is issued on request for official / scholarship / verification purposes."
        }
        y = drawWrappedParagraph(canvas, p2, left + 6f, right - 6f, y, 11f, COLOR_TEXT, lineHeight = 19f, context = context)
        return y + 14f
    }

    private fun drawCharacterCertificateBody(
        canvas: Canvas,
        school: SchoolEntity,
        c: SchoolCertificateRecord,
        left: Float,
        right: Float,
        startY: Float,
        context: Context? = null
    ): Float {
        var y = startY + 12f
        drawScaledText(
            canvas,
            "TO WHOMSOEVER IT MAY CONCERN",
            (left + right) / 2f,
            y,
            makePaint(12f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
        )
        y += 28f

        val p1 = "This is to certify that Master / Kumari ${c.studentName.uppercase(Locale.US)}, " +
            "Son / Daughter of Shri ${c.fatherName.ifBlank { "____________________" }}" +
            (if (c.motherName.isNotBlank()) " and Smt. ${c.motherName}" else "") +
            ", Admission No. ${c.studentAdmNo.ifBlank { "-" }}, has been a student of ${school.name} " +
            "in Class ${c.className} (Section ${c.section}) during the academic session ${c.session}."
        y = drawWrappedParagraph(canvas, p1, left + 6f, right - 6f, y, 11.5f, COLOR_TEXT, lineHeight = 20f, context = context)
        y += 16f

        val p2 = "During his / her stay in the institution, his / her general conduct, discipline, and moral character " +
            "have been found to be ${c.conduct.uppercase(Locale.US)}. He / She has not been involved in any act of indiscipline."
        y = drawWrappedParagraph(canvas, p2, left + 6f, right - 6f, y, 11.5f, COLOR_TEXT, lineHeight = 20f, context = context)
        y += 18f

        val details = listOf(
            "Student Name" to c.studentName,
            "Admission No." to c.studentAdmNo.ifBlank { "-" },
            "Father's Name" to c.fatherName.ifBlank { "-" },
            "Date of Birth" to PdfTypographyAndMoneyHelper.istDateFromIso(c.dob).ifBlank { "-" },
            "Class & Session" to "${c.className} (${c.section}) • ${c.session}",
            "Conduct & Character" to c.conduct.ifBlank { "Good" },
            "Remarks" to c.remarks.ifBlank { "We wish the student every success in future endeavours." }
        )
        y = drawKeyValueBox(canvas, details, left + 6f, right - 6f, y, context)
        return y + 18f
    }

    private fun drawKeyValueBox(
        canvas: Canvas,
        rows: List<Pair<String, String>>,
        left: Float,
        right: Float,
        startY: Float,
        context: Context? = null
    ): Float {
        var y = startY
        val rowH = 27f
        val splitX = left + (right - left) * 0.36f
        val stroke = Paint().apply {
            style = Paint.Style.STROKE
            color = COLOR_LIGHT_BORDER
            strokeWidth = 0.8f
        }
        val zebra = Paint().apply { color = COLOR_ZEBRA }
        val keyPaint = makePaint(10f, COLOR_PRIMARY, bold = true, context = context)
        val valPaint = makePaint(10f, COLOR_TEXT, context = context)
        rows.forEachIndexed { idx, (k, v) ->
            val rect = RectF(left, y, right, y + rowH)
            if (idx % 2 == 0) canvas.drawRect(rect, zebra)
            canvas.drawRect(rect, stroke)
            canvas.drawLine(splitX, y, splitX, y + rowH, stroke)
            drawScaledText(canvas, k, left + 8f, y + 18f, keyPaint)
            drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(v, valPaint, (right - splitX - 16f) * TEXT_SCALE), splitX + 8f, y + 18f, valPaint)
            y += rowH
        }
        return y
    }

    // =========================================================================
    // 2. A4 CASH BOOK DAY BOOK PDF
    // =========================================================================
    private data class DayBookPdfRow(
        val typeLabel: String,
        val particulars: String,
        val mode: String,
        val moneyIn: Int,
        val moneyOut: Int,
        val note: String
    )

    private fun buildDayBookRows(summary: CashBookDaySummary): List<DayBookPdfRow> {
        val list = mutableListOf<DayBookPdfRow>()
        for (rcp in summary.feeIncomeReceipts) {
            list += DayBookPdfRow(
                typeLabel = "Fee Receipt",
                particulars = "${rcp.receiptNumber} • ${rcp.studentName} (${rcp.className}-${rcp.section})",
                mode = rcp.paymentMode.label,
                moneyIn = rcp.amountPaid,
                moneyOut = 0,
                note = rcp.receivedByName
            )
        }
        for (inc in summary.activeOtherIncomes) {
            list += DayBookPdfRow(
                typeLabel = "Other Income",
                particulars = inc.category,
                mode = inc.paymentMode.label,
                moneyIn = inc.amount,
                moneyOut = 0,
                note = inc.note.ifBlank { inc.createdByName }
            )
        }
        for (exp in summary.activeExpenses) {
            val appr = if (exp.approvedByAdminName.isNotBlank()) " [Appr: ${exp.approvedByAdminName}]" else ""
            list += DayBookPdfRow(
                typeLabel = "Expense",
                particulars = exp.category,
                mode = exp.paymentMode.label,
                moneyIn = 0,
                moneyOut = exp.amount,
                note = "${exp.note.ifBlank { exp.createdByName }}$appr"
            )
        }
        return list
    }

    fun generateCashBookDayBookPdf(context: Context, bundle: CashBookDayBookPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase10_pdfs").apply { mkdirs() }
        val safeDate = sanitize(bundle.summary.dateIso, "Day")
        val outFile = File(dir, "CashBook_DayBook_${safeDate}.pdf")
        val rows = buildDayBookRows(bundle.summary)
        val chunks = if (rows.isEmpty()) listOf(emptyList()) else rows.chunked(24)
        val pdf = PdfDocument()
        try {
            chunks.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawDayBookPage(page.canvas, bundle, chunk, idx + 1, chunks.size, isLastPage = idx == chunks.lastIndex, context = context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderCashBookDayBookPreviewBitmaps(
        bundle: CashBookDayBookPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val rows = buildDayBookRows(bundle.summary)
        val chunks = if (rows.isEmpty()) listOf(emptyList()) else rows.chunked(24)
        return chunks.mapIndexed { idx, chunk ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawDayBookPage(canvas, bundle, chunk, idx + 1, chunks.size, isLastPage = idx == chunks.lastIndex, context = context)
            canvas.restore()
            bmp
        }
    }

    private fun drawDayBookPage(
        canvas: Canvas,
        bundle: CashBookDayBookPdfBundle,
        rows: List<DayBookPdfRow>,
        pageNo: Int,
        totalPages: Int,
        isLastPage: Boolean,
        context: Context? = null
    ) {
        val s = bundle.summary
        val dateLabel = PdfTypographyAndMoneyHelper.istDateFromIso(s.dateIso)
        var y = drawReportHeader(
            canvas,
            bundle.school,
            title = "CASH BOOK — DAY BOOK ($dateLabel)",
            subtitle = "Fee Receipts: ${s.feeIncomeReceipts.size}  |  Other Income: ${s.activeOtherIncomes.size}  |  Expenses: ${s.activeExpenses.size}",
            context = context
        )

        // Summary KPI boxes on page 1
        if (pageNo == 1) {
            y = drawKpiStrip(
                canvas,
                y,
                listOf(
                    Triple("Opening Balance", PdfTypographyAndMoneyHelper.money(s.openingBalance), COLOR_PRIMARY),
                    Triple("Money In", PdfTypographyAndMoneyHelper.money(s.totalMoneyIn), COLOR_GREEN),
                    Triple("Money Out", PdfTypographyAndMoneyHelper.money(s.totalMoneyOut), COLOR_RED),
                    Triple("Closing Balance", PdfTypographyAndMoneyHelper.money(s.closingBalance), COLOR_PRIMARY)
                ),
                context = context
            )
            y += 10f
        }

        // Table Header
        val left = MARGIN
        val right = A4_W - MARGIN
        val colType = left
        val colPart = left + 74f
        val colMode = left + 270f
        val colIn = left + 332f
        val colOut = left + 402f
        val colNote = left + 468f

        canvas.drawRect(RectF(left, y, right, y + 22f), Paint().apply { color = COLOR_PRIMARY })
        val th = makePaint(8.5f, Color.WHITE, bold = true, context = context)
        drawScaledText(canvas, "Type", colType + 4f, y + 15f, th)
        drawScaledText(canvas, "Particulars / Receipt", colPart + 4f, y + 15f, th)
        drawScaledText(canvas, "Mode", colMode + 4f, y + 15f, th)
        drawScaledText(canvas, "In (₹)", colIn + 56f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Out (₹)", colOut + 56f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Note", colNote + 4f, y + 15f, th)
        y += 22f

        val rowH = 21f
        val border = Paint().apply { style = Paint.Style.STROKE; color = COLOR_LIGHT_BORDER; strokeWidth = 0.6f }
        if (rows.isEmpty()) {
            canvas.drawRect(RectF(left, y, right, y + 28f), border)
            drawScaledText(canvas, "No cash book transactions recorded for $dateLabel.", A4_W / 2f, y + 18f, makePaint(9.5f, COLOR_MUTED, align = Paint.Align.CENTER, context = context))
            y += 32f
        } else {
            val partPaint = makePaint(8f, COLOR_TEXT, context = context)
            val modePaint = makePaint(8f, COLOR_MUTED, context = context)
            val notePaint = makePaint(7.5f, COLOR_MUTED, context = context)
            rows.forEachIndexed { idx, row ->
                val rect = RectF(left, y, right, y + rowH)
                if (idx % 2 == 1) canvas.drawRect(rect, Paint().apply { color = COLOR_ZEBRA })
                canvas.drawRect(rect, border)
                drawScaledText(canvas, ellipsize(row.typeLabel, 13), colType + 4f, y + 14f, makePaint(8f, if (row.moneyOut > 0) COLOR_RED else COLOR_GREEN, bold = true, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(row.particulars, partPaint, (colMode - colPart - 8f) * TEXT_SCALE), colPart + 4f, y + 14f, partPaint)
                drawScaledText(canvas, ellipsize(row.mode, 10), colMode + 4f, y + 14f, modePaint)
                drawScaledText(canvas, if (row.moneyIn > 0) PdfTypographyAndMoneyHelper.moneyPlain(row.moneyIn) else "-", colIn + 56f, y + 14f, makePaint(8.5f, COLOR_GREEN, bold = row.moneyIn > 0, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, if (row.moneyOut > 0) PdfTypographyAndMoneyHelper.moneyPlain(row.moneyOut) else "-", colOut + 56f, y + 14f, makePaint(8.5f, COLOR_RED, bold = row.moneyOut > 0, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(row.note, notePaint, (right - colNote - 8f) * TEXT_SCALE), colNote + 4f, y + 14f, notePaint)
                y += rowH
            }
        }

        if (isLastPage) {
            y += 10f
            val boxRect = RectF(left, y, right, y + 72f)
            canvas.drawRoundRect(boxRect, 4f, 4f, Paint().apply { color = COLOR_TINT })
            canvas.drawRoundRect(boxRect, 4f, 4f, Paint().apply { style = Paint.Style.STROKE; color = COLOR_PRIMARY; strokeWidth = 0.9f })
            drawScaledText(canvas, "DAY CLOSING & CASH RECONCILIATION", left + 10f, y + 16f, makePaint(9f, COLOR_PRIMARY, bold = true, context = context))
            val line1Paint = makePaint(8.5f, COLOR_TEXT, context = context)
            val line1 = "Cash In: ${PdfTypographyAndMoneyHelper.money(s.totalCashIn)}   |   Cash Out: ${PdfTypographyAndMoneyHelper.money(s.totalCashOut)}   |   Non-Cash In: ${PdfTypographyAndMoneyHelper.money(s.nonCashInTotal)}   |   Non-Cash Out: ${PdfTypographyAndMoneyHelper.money(s.nonCashOutTotal)}"
            drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(line1, line1Paint, (right - left - 20f) * TEXT_SCALE), left + 10f, y + 33f, line1Paint)
            val closing = s.savedClosing
            val line2 = if (closing != null) {
                "Expected Cash: ${PdfTypographyAndMoneyHelper.money(closing.expectedClosingCash)}   |   Actual Counted Cash: ${PdfTypographyAndMoneyHelper.money(closing.countedCash)}   |   Difference: ${PdfTypographyAndMoneyHelper.money(closing.cashDifference)}   (Closed by ${closing.closedByName})"
            } else {
                "Expected Closing Cash: ${PdfTypographyAndMoneyHelper.money(s.expectedClosingCash)}   |   Day Closing not yet finalised"
            }
            val line2Paint = makePaint(8.5f, if ((closing?.cashDifference ?: 0) != 0) COLOR_RED else COLOR_GREEN, bold = true, context = context)
            drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(line2, line2Paint, (right - left - 20f) * TEXT_SCALE), left + 10f, y + 52f, line2Paint)
        }

        drawReportFooter(canvas, pageNo, totalPages, context)
    }

    // =========================================================================
    // 3. A4 CASH BOOK MONTH SUMMARY PDF
    // =========================================================================
    fun generateCashBookMonthSummaryPdf(context: Context, bundle: CashBookMonthSummaryPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase10_pdfs").apply { mkdirs() }
        val safeYm = sanitize(bundle.summary.yearMonth, "Month")
        val outFile = File(dir, "CashBook_MonthSummary_${safeYm}.pdf")
        val chunks = if (bundle.summary.dailyRows.isEmpty()) listOf(emptyList()) else bundle.summary.dailyRows.chunked(26)
        val pdf = PdfDocument()
        try {
            chunks.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawMonthSummaryPage(page.canvas, bundle, chunk, idx + 1, chunks.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderCashBookMonthSummaryPreviewBitmaps(
        bundle: CashBookMonthSummaryPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val chunks = if (bundle.summary.dailyRows.isEmpty()) listOf(emptyList()) else bundle.summary.dailyRows.chunked(26)
        return chunks.mapIndexed { idx, chunk ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawMonthSummaryPage(canvas, bundle, chunk, idx + 1, chunks.size, context)
            canvas.restore()
            bmp
        }
    }

    private fun drawMonthSummaryPage(
        canvas: Canvas,
        bundle: CashBookMonthSummaryPdfBundle,
        rows: List<com.example.domain.CashBookDailyRollupRow>,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val s = bundle.summary
        var y = drawReportHeader(
            canvas,
            bundle.school,
            title = "CASH BOOK — MONTHLY SUMMARY (${s.yearMonth})",
            subtitle = "Active Fee Receipts: ${s.activeReceiptsCount}  |  Active Cash Book Entries: ${s.activeEntries.size}",
            context = context
        )
        if (pageNo == 1) {
            y = drawKpiStrip(
                canvas,
                y,
                listOf(
                    Triple("Fee Income", PdfTypographyAndMoneyHelper.money(s.totalFeeIncome), COLOR_GREEN),
                    Triple("Other Income", PdfTypographyAndMoneyHelper.money(s.totalOtherIncome), COLOR_PRIMARY),
                    Triple("Total Expenses", PdfTypographyAndMoneyHelper.money(s.totalMoneyOut), COLOR_RED),
                    Triple("Net Month Balance", PdfTypographyAndMoneyHelper.money(s.netMonthBalance), COLOR_PRIMARY)
                ),
                context = context
            )
            y += 10f
        }

        val left = MARGIN
        val right = A4_W - MARGIN
        val cols = listOf(left, left + 95f, left + 185f, left + 275f, left + 365f, left + 455f)
        canvas.drawRect(RectF(left, y, right, y + 22f), Paint().apply { color = COLOR_PRIMARY })
        val th = makePaint(8.5f, Color.WHITE, bold = true, context = context)
        drawScaledText(canvas, "Date", cols[0] + 6f, y + 15f, th)
        drawScaledText(canvas, "Fee In (₹)", cols[1] + 75f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Other In (₹)", cols[2] + 75f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Total In (₹)", cols[3] + 75f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Expenses (₹)", cols[4] + 75f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Net Day (₹)", right - 6f, y + 15f, makePaint(8.5f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        y += 22f

        val rowH = 22f
        val border = Paint().apply { style = Paint.Style.STROKE; color = COLOR_LIGHT_BORDER; strokeWidth = 0.6f }
        if (rows.isEmpty()) {
            canvas.drawRect(RectF(left, y, right, y + 28f), border)
            drawScaledText(canvas, "No transactions recorded in ${s.yearMonth}.", A4_W / 2f, y + 18f, makePaint(9.5f, COLOR_MUTED, align = Paint.Align.CENTER, context = context))
        } else {
            rows.forEachIndexed { idx, r ->
                val rect = RectF(left, y, right, y + rowH)
                if (idx % 2 == 1) canvas.drawRect(rect, Paint().apply { color = COLOR_ZEBRA })
                canvas.drawRect(rect, border)
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.istDateFromIso(r.dateIso), cols[0] + 6f, y + 15f, makePaint(8.5f, COLOR_TEXT, bold = true, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.moneyPlain(r.feeIncome), cols[1] + 75f, y + 15f, makePaint(8.5f, COLOR_GREEN, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.moneyPlain(r.otherIncome), cols[2] + 75f, y + 15f, makePaint(8.5f, COLOR_TEXT, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.moneyPlain(r.totalIn), cols[3] + 75f, y + 15f, makePaint(8.5f, COLOR_GREEN, bold = true, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.moneyPlain(r.totalOut), cols[4] + 75f, y + 15f, makePaint(8.5f, COLOR_RED, bold = true, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.moneyPlain(r.netDay), right - 6f, y + 15f, makePaint(8.5f, if (r.netDay >= 0) COLOR_PRIMARY else COLOR_RED, bold = true, align = Paint.Align.RIGHT, context = context))
                y += rowH
            }
        }
        drawReportFooter(canvas, pageNo, totalPages, context)
    }

    // =========================================================================
    // 4. A4 CATEGORY-WISE EXPENSE REPORT PDF
    // =========================================================================
    fun generateCashBookCategoryExpensePdf(context: Context, bundle: CashBookCategoryExpensePdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase10_pdfs").apply { mkdirs() }
        val safeYm = sanitize(bundle.summary.yearMonth, "Month")
        val outFile = File(dir, "CashBook_CategoryExpenses_${safeYm}.pdf")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            drawCategoryExpensePage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderCashBookCategoryExpensePreviewBitmap(
        bundle: CashBookCategoryExpensePdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawCategoryExpensePage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawCategoryExpensePage(
        canvas: Canvas,
        bundle: CashBookCategoryExpensePdfBundle,
        context: Context? = null
    ) {
        val s = bundle.summary
        var y = drawReportHeader(
            canvas,
            bundle.school,
            title = "CATEGORY-WISE EXPENSE REPORT (${s.yearMonth})",
            subtitle = "Total Expenses: ${PdfTypographyAndMoneyHelper.money(s.totalMoneyOut)}  across ${s.categoryTotals.size} categories",
            context = context
        )

        val left = MARGIN
        val right = A4_W - MARGIN
        canvas.drawRect(RectF(left, y, right, y + 24f), Paint().apply { color = COLOR_PRIMARY })
        val th = makePaint(9f, Color.WHITE, bold = true, context = context)
        drawScaledText(canvas, "#", left + 8f, y + 16f, th)
        drawScaledText(canvas, "Expense Category", left + 36f, y + 16f, th)
        drawScaledText(canvas, "Entries", left + 310f, y + 16f, makePaint(9f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Amount (₹)", left + 430f, y + 16f, makePaint(9f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        drawScaledText(canvas, "Share %", right - 8f, y + 16f, makePaint(9f, Color.WHITE, bold = true, align = Paint.Align.RIGHT, context = context))
        y += 24f

        val rowH = 26f
        val border = Paint().apply { style = Paint.Style.STROKE; color = COLOR_LIGHT_BORDER; strokeWidth = 0.7f }
        if (s.categoryTotals.isEmpty()) {
            canvas.drawRect(RectF(left, y, right, y + 32f), border)
            drawScaledText(canvas, "No expenses recorded in ${s.yearMonth}.", A4_W / 2f, y + 20f, makePaint(9.5f, COLOR_MUTED, align = Paint.Align.CENTER, context = context))
            y += 32f
        } else {
            s.categoryTotals.forEachIndexed { idx, cat ->
                val rect = RectF(left, y, right, y + rowH)
                if (idx % 2 == 1) canvas.drawRect(rect, Paint().apply { color = COLOR_ZEBRA })
                canvas.drawRect(rect, border)
                drawScaledText(canvas, "${idx + 1}", left + 8f, y + 17f, makePaint(9f, COLOR_MUTED, context = context))
                val catPaint = makePaint(9.5f, COLOR_TEXT, bold = true, context = context)
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(cat.category, catPaint, 220f * TEXT_SCALE), left + 36f, y + 17f, catPaint)
                drawScaledText(canvas, "${cat.entryCount}", left + 310f, y + 17f, makePaint(9f, COLOR_TEXT, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(cat.totalAmount), left + 430f, y + 17f, makePaint(9.5f, COLOR_RED, bold = true, align = Paint.Align.RIGHT, context = context))
                drawScaledText(canvas, "${cat.sharePercent}%", right - 8f, y + 17f, makePaint(9f, COLOR_PRIMARY, bold = true, align = Paint.Align.RIGHT, context = context))
                y += rowH
            }
            // Total Row
            val totRect = RectF(left, y, right, y + 28f)
            canvas.drawRect(totRect, Paint().apply { color = COLOR_TINT })
            canvas.drawRect(totRect, Paint().apply { style = Paint.Style.STROKE; color = COLOR_PRIMARY; strokeWidth = 0.9f })
            drawScaledText(canvas, "TOTAL EXPENSES", left + 36f, y + 18f, makePaint(9.5f, COLOR_PRIMARY, bold = true, context = context))
            drawScaledText(canvas, "${s.categoryTotals.sumOf { it.entryCount }}", left + 310f, y + 18f, makePaint(9.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.RIGHT, context = context))
            drawScaledText(canvas, PdfTypographyAndMoneyHelper.money(s.totalMoneyOut), left + 430f, y + 18f, makePaint(10f, COLOR_RED, bold = true, align = Paint.Align.RIGHT, context = context))
            drawScaledText(canvas, "100%", right - 8f, y + 18f, makePaint(9.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.RIGHT, context = context))
        }
        drawReportFooter(canvas, 1, 1, context)
    }

    // =========================================================================
    // SHARED DRAWING PRIMITIVES
    // =========================================================================
    private fun drawReportHeader(
        canvas: Canvas,
        school: SchoolEntity,
        title: String,
        subtitle: String,
        context: Context? = null
    ): Float {
        val left = MARGIN
        val right = A4_W - MARGIN
        var y = 26f
        canvas.drawRect(RectF(left, y, right, y + 58f), Paint().apply { color = COLOR_PRIMARY })
        val logoBmp = ImageUtils.decodeBase64ToBitmap(school.logoBase64)
        if (logoBmp != null) {
            val lBox = RectF(left + 8f, y + 7f, left + 52f, y + 51f)
            canvas.drawRoundRect(lBox, 4f, 4f, Paint().apply { color = Color.WHITE })
            canvas.drawBitmap(logoBmp, null, RectF(lBox.left + 2f, lBox.top + 2f, lBox.right - 2f, lBox.bottom - 2f), null)
        }
        val cx = A4_W / 2f
        val titleP = makePaint(13.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        val bandTitleP = makePaint(10f, Color.parseColor("#FDE68A"), bold = true, align = Paint.Align.CENTER, context = context)
        val subP = makePaint(8f, Color.parseColor("#E2E8F0"), align = Paint.Align.CENTER, context = context)
        val availW = (right - left - 116f) * TEXT_SCALE
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(school.name.uppercase(Locale.US), titleP, availW), cx, y + 22f, titleP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(title, bandTitleP, availW), cx, y + 38f, bandTitleP)
        drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(subtitle, subP, availW), cx, y + 51f, subP)
        y += 68f
        return y
    }

    private fun drawKpiStrip(
        canvas: Canvas,
        startY: Float,
        items: List<Triple<String, String, Int>>,
        context: Context? = null
    ): Float {
        val left = MARGIN
        val right = A4_W - MARGIN
        val gap = 8f
        val boxW = ((right - left) - gap * (items.size - 1)) / items.size
        val boxH = 42f
        items.forEachIndexed { i, (label, value, valueColor) ->
            val bx = left + i * (boxW + gap)
            val rect = RectF(bx, startY, bx + boxW, startY + boxH)
            canvas.drawRoundRect(rect, 4f, 4f, Paint().apply { color = COLOR_TINT })
            canvas.drawRoundRect(rect, 4f, 4f, Paint().apply { style = Paint.Style.STROKE; color = COLOR_LIGHT_BORDER; strokeWidth = 0.8f })
            drawScaledText(canvas, label, rect.centerX(), startY + 14f, makePaint(8f, COLOR_MUTED, bold = true, align = Paint.Align.CENTER, context = context))
            val valPaint = makePaint(11f, valueColor, bold = true, align = Paint.Align.CENTER, context = context)
            drawScaledText(canvas, PdfTypographyAndMoneyHelper.fitText(value, valPaint, (boxW - 10f) * TEXT_SCALE), rect.centerX(), startY + 32f, valPaint)
        }
        return startY + boxH
    }

    private fun drawReportFooter(canvas: Canvas, pageNo: Int, totalPages: Int, context: Context? = null) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val fy = A4_H - 26f
        drawHorizontalRule(canvas, left, right, fy - 12f, COLOR_LIGHT_BORDER, 0.7f)
        drawScaledText(canvas, "Generated Offline • Cash Book & Accounts Register", left, fy, makePaint(8f, COLOR_MUTED, context = context))
        drawScaledText(canvas, "Page $pageNo of $totalPages", right, fy, makePaint(8f, COLOR_MUTED, align = Paint.Align.RIGHT, context = context))
    }

    private fun drawWrappedParagraph(
        canvas: Canvas,
        text: String,
        left: Float,
        right: Float,
        startY: Float,
        sizePt: Float,
        color: Int,
        lineHeight: Float,
        context: Context? = null
    ): Float {
        val paint = makePaint(sizePt, color, context = context)
        val maxWidthScaled = (right - left) * TEXT_SCALE
        var y = startY
        for (line in PdfTypographyAndMoneyHelper.wrap(text, paint, maxWidthScaled)) {
            drawScaledText(canvas, line, left, y, paint)
            y += lineHeight
        }
        return y
    }

    private fun makePaint(
        sizePt: Float,
        color: Int,
        bold: Boolean = false,
        italic: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
        context: Context? = null
    ): Paint = PdfTypographyAndMoneyHelper.paint(
        context = context,
        sizePx = sizePt * TEXT_SCALE,
        bold = bold,
        color = color,
        align = align,
        italic = italic,
        letterSpacingEm = LETTER_SPACING_EM
    )

    private fun drawScaledText(canvas: Canvas, text: String, xPt: Float, yPt: Float, paint: Paint) {
        canvas.save()
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(text, xPt * TEXT_SCALE, yPt * TEXT_SCALE, paint)
        canvas.restore()
    }

    private fun drawHorizontalRule(canvas: Canvas, x1: Float, x2: Float, y: Float, color: Int, width: Float) {
        canvas.drawLine(x1, y, x2, y, Paint().apply { this.color = color; strokeWidth = width })
    }

    private fun ellipsize(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take((maxChars - 1).coerceAtLeast(1)) + "…"

    private fun sanitize(raw: String, fallback: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { fallback }

    private fun formatEpochDate(epochMs: Long): String =
        PdfTypographyAndMoneyHelper.istDate(epochMs).ifBlank { "-" }
}
