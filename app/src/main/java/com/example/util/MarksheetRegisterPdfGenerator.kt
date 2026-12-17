package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SignatureSlot
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class MarksheetReprintPdfBundle(
    val school: SchoolEntity,
    val record: MarksheetRegisterRecord,
    val classTeacherName: String = "",
    val signatures: ResolvedDocumentSignatures? = null
)

data class MarksheetRegisterSummaryPdfBundle(
    val school: SchoolEntity,
    val records: List<MarksheetRegisterRecord>,
    val driftedIds: Set<String> = emptySet(),
    val filterSummary: String = ""
)

/**
 * Offline native vector A4 PDF generators for the Marksheet Register (Task R2):
 * 1. Snapshot Reprint PDF: prints strictly from the frozen [MarksheetRegisterRecord] snapshot
 *    (serial `MS-...`, student particulars, Term-I/Term-II/Exam subject marks, totals, grade, result,
 *    signatures + school seal, plus red diagonal CANCELLED watermark if cancelled).
 * 2. Marksheet Register Summary PDF: A4 table listing issued/cancelled marksheets & totals.
 */
object MarksheetRegisterPdfGenerator {

    const val A4_W = 595
    const val A4_H = 842
    private const val MARGIN = 26f
    private const val TEXT_SCALE = 4f
    private const val LETTER_SPACING_EM = 0.02f

    private val COLOR_PRIMARY = Color.parseColor("#1E3A5F")
    private val COLOR_GOLD = Color.parseColor("#B47B1B")
    private val COLOR_TINT = Color.parseColor("#EEF4FA")
    private val COLOR_ZEBRA = Color.parseColor("#F8FAFC")
    private val COLOR_BORDER = Color.parseColor("#64748B")
    private val COLOR_TEXT = Color.parseColor("#0F172A")
    private val COLOR_MUTED = Color.parseColor("#475569")
    private val COLOR_RED = Color.parseColor("#B91C1C")
    private val COLOR_CANCELLED_BG = Color.parseColor("#FEE2E2")
    private val COLOR_GREEN = Color.parseColor("#166534")

    fun generateReprintPdf(context: Context, bundle: MarksheetReprintPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "marksheet_register").apply { mkdirs() }
        val safeSerial = sanitize(bundle.record.serial, "MS")
        val outFile = File(dir, "Marksheet_$safeSerial.pdf")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            drawReprintPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderReprintBitmapForVerification(
        bundle: MarksheetReprintPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawReprintPage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    internal fun drawReprintPage(canvas: Canvas, bundle: MarksheetReprintPdfBundle, context: Context? = null) {
        val school = bundle.school
        val rec = bundle.record
        val left = MARGIN
        val right = A4_W - MARGIN
        val contentW = right - left

        // Double border frame
        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_PRIMARY
            strokeWidth = 2.0f
        }
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_GOLD
            strokeWidth = 0.9f
        }
        canvas.drawRect(RectF(14f, 14f, A4_W - 14f, A4_H - 14f), outerPaint)
        canvas.drawRect(RectF(19f, 19f, A4_W - 19f, A4_H - 19f), innerPaint)

        // Header banner
        var y = 30f
        val headerH = 78f
        canvas.drawRect(RectF(left, y, right, y + headerH), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY })

        val logoBox = RectF(left + 10f, y + 9f, left + 70f, y + 69f)
        canvas.drawRoundRect(logoBox, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val logoBmp = ImageUtils.decodeBase64ToBitmap(school.logoBase64)
        if (logoBmp != null) {
            try {
                canvas.drawBitmap(
                    logoBmp,
                    null,
                    RectF(logoBox.left + 3f, logoBox.top + 3f, logoBox.right - 3f, logoBox.bottom - 3f),
                    null
                )
            } finally {
                logoBmp.recycle()
            }
        } else {
            drawScaledText(
                canvas,
                school.name.take(3).uppercase(Locale.US),
                logoBox.centerX(),
                logoBox.centerY() + 6f,
                makePaint(14f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
            )
        }

        val textCenterX = (left + 78f + right - 10f) / 2f
        val headerTextMaxW = ((right - 10f) - (left + 78f)).coerceAtLeast(80f)
        val schoolTitlePaint = makePaint(15.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        drawScaledText(
            canvas,
            fitScaled(school.name.uppercase(Locale.US), schoolTitlePaint, headerTextMaxW),
            textCenterX,
            y + 27f,
            schoolTitlePaint
        )
        if (school.address.isNotBlank()) {
            val addrPaint = makePaint(9f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER, context = context)
            drawScaledText(
                canvas,
                fitScaled(school.address, addrPaint, headerTextMaxW),
                textCenterX,
                y + 44f,
                addrPaint
            )
        }
        val contact = listOfNotNull(
            school.mobile.takeIf { it.isNotBlank() }?.let { "Mob: $it" },
            school.email.takeIf { it.isNotBlank() }?.let { "Email: $it" }
        ).joinToString("  |  ")
        if (contact.isNotBlank()) {
            val contactPaint = makePaint(8.5f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER, context = context)
            drawScaledText(
                canvas,
                fitScaled(contact, contactPaint, headerTextMaxW),
                textCenterX,
                y + 60f,
                contactPaint
            )
        }
        y += headerH + 12f

        // Title & Serial strip
        val titleStrip = RectF(left, y, right, y + 26f)
        canvas.drawRoundRect(titleStrip, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TINT })
        canvas.drawRoundRect(
            titleStrip,
            4f,
            4f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = COLOR_GOLD
                strokeWidth = 1f
            }
        )
        val reportHeading = "${rec.templateLabel.ifBlank { "MARKSHEET" }}  •  SESSION ${rec.session}".uppercase(Locale.US)
        val headingPaint = makePaint(10.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
        drawScaledText(
            canvas,
            fitScaled(reportHeading, headingPaint, contentW - 16f),
            A4_W / 2f,
            y + 17f,
            headingPaint
        )
        y += 34f

        // Serial + Issue date + Reprint info row
        val dateStr = formatDateTime(rec.issuedAtMs)
        drawScaledText(
            canvas,
            "Serial: ${rec.serial}",
            left + 2f,
            y + 11f,
            makePaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT, context = context)
        )
        val rightMeta = buildString {
            append("Issued: ").append(dateStr)
            if (rec.reprintCount > 0) append("  |  Reprint #").append(rec.reprintCount)
        }
        drawScaledText(
            canvas,
            rightMeta,
            right - 2f,
            y + 11f,
            makePaint(8.8f, COLOR_MUTED, bold = false, align = Paint.Align.RIGHT, context = context)
        )
        y += 18f

        if (rec.replacesSerial.isNotBlank()) {
            drawScaledText(
                canvas,
                "Re-issued in replacement of cancelled Serial: ${rec.replacesSerial}",
                left + 2f,
                y + 9f,
                makePaint(8.5f, COLOR_GOLD, bold = true, align = Paint.Align.LEFT, context = context)
            )
            y += 14f
        }

        // Student profile grid (frozen snapshot)
        val profileH = if (rec.fatherName.isNotBlank() || rec.motherName.isNotBlank()) 62f else 42f
        val profileRect = RectF(left, y, right, y + profileH)
        canvas.drawRect(profileRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ZEBRA })
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_BORDER
            strokeWidth = 0.8f
        }
        canvas.drawRect(profileRect, borderPaint)
        val midX = left + contentW * 0.56f
        val labelP = makePaint(8.8f, COLOR_MUTED, bold = true, align = Paint.Align.LEFT, context = context)
        val valP = makePaint(9.4f, COLOR_TEXT, bold = true, align = Paint.Align.LEFT, context = context)
        val leftValW = (midX - 6f) - (left + 60f)
        val rightValW = (right - 6f) - (midX + 66f)

        drawScaledText(canvas, "Student:", left + 8f, y + 16f, labelP)
        drawScaledText(canvas, fitScaled(rec.studentName, valP, leftValW), left + 60f, y + 16f, valP)
        drawScaledText(canvas, "Class/Sec:", midX + 8f, y + 16f, labelP)
        drawScaledText(canvas, fitScaled("${rec.className} - ${rec.section} (Roll ${rec.rollNo})", valP, rightValW), midX + 66f, y + 16f, valP)

        drawScaledText(canvas, "Adm No:", left + 8f, y + 33f, labelP)
        drawScaledText(canvas, fitScaled(rec.studentAdmNo.ifBlank { "-" }, valP, leftValW), left + 60f, y + 33f, valP)
        drawScaledText(canvas, "Exams:", midX + 8f, y + 33f, labelP)
        drawScaledText(canvas, fitScaled(rec.examsCovered.joinToString(", "), valP, rightValW), midX + 66f, y + 33f, valP)

        if (rec.fatherName.isNotBlank() || rec.motherName.isNotBlank()) {
            drawScaledText(canvas, "Father:", left + 8f, y + 51f, labelP)
            drawScaledText(canvas, fitScaled(rec.fatherName.ifBlank { "-" }, valP, leftValW), left + 60f, y + 51f, valP)
            drawScaledText(canvas, "Mother:", midX + 8f, y + 51f, labelP)
            drawScaledText(canvas, fitScaled(rec.motherName.ifBlank { "-" }, valP, rightValW), midX + 66f, y + 51f, valP)
        }
        y += profileH + 12f

        // Marks table (frozen subjectsSnapshot)
        val reportType = rec.resolvedReportType()
        y = drawSnapshotMarksTable(canvas, left, y, contentW, rec, reportType, borderPaint, context)
        y += 12f

        // Overall result strip
        val summaryH = 38f
        val sumRect = RectF(left, y, right, y + summaryH)
        canvas.drawRect(sumRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TINT })
        canvas.drawRect(sumRect, borderPaint)

        val resColor = if (rec.resultStatus.equals("PASS", ignoreCase = true)) COLOR_GREEN else COLOR_RED
        val totStr = "${ReportCalculations.formatNumber(rec.totalObtained)} / ${rec.totalMax}"
        val pctStr = "${ReportCalculations.formatPercent(rec.percentage)}%"
        drawScaledText(canvas, "Total Marks: $totStr", left + 10f, y + 23f, makePaint(10f, COLOR_TEXT, bold = true, align = Paint.Align.LEFT, context = context))
        drawScaledText(canvas, "Percentage: $pctStr", left + contentW * 0.40f, y + 23f, makePaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT, context = context))
        drawScaledText(canvas, "Grade: ${rec.grade}", left + contentW * 0.68f, y + 23f, makePaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT, context = context))
        drawScaledText(canvas, "Result: ${rec.resultStatus}", right - 10f, y + 23f, makePaint(10.5f, resColor, bold = true, align = Paint.Align.RIGHT, context = context))
        y += summaryH + 14f

        // Cancelled notice box (if cancelled)
        if (rec.isCancelled) {
            val cancelRect = RectF(left, y, right, y + 40f)
            canvas.drawRect(cancelRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CANCELLED_BG })
            canvas.drawRect(cancelRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = COLOR_RED
                strokeWidth = 1.2f
            })
            val cancelHeaderPaint = makePaint(9f, COLOR_RED, bold = true, align = Paint.Align.LEFT, context = context)
            drawScaledText(
                canvas,
                fitScaled("CANCELLED ON ${formatDateTime(rec.cancelledAtMs)} BY ${rec.cancelledByName.ifBlank { "Owner" }}", cancelHeaderPaint, contentW - 20f),
                left + 10f,
                y + 16f,
                cancelHeaderPaint
            )
            val reasonLine = buildString {
                append("Reason: ").append(rec.cancelReason)
                if (rec.replacedBySerial.isNotBlank()) append("  |  Replaced By: ").append(rec.replacedBySerial)
            }
            val reasonPaint = makePaint(8.8f, COLOR_TEXT, bold = false, align = Paint.Align.LEFT, context = context)
            drawScaledText(
                canvas,
                fitScaled(reasonLine, reasonPaint, contentW - 20f),
                left + 10f,
                y + 31f,
                reasonPaint
            )
        }

        // Signatures footer
        val footerLineY = A4_H - 64f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            strokeWidth = 0.8f
        }
        val slotW = contentW / 3f
        val labels = listOf("Parent / Guardian", "Class Teacher", "Principal / Director")
        val subLabels = listOf("", bundle.classTeacherName, school.name)
        val subFooterPaint = makePaint(7.6f, COLOR_MUTED, bold = false, align = Paint.Align.CENTER, context = context)
        labels.forEachIndexed { idx, lbl ->
            val cx = left + slotW * idx + slotW / 2f
            canvas.drawLine(cx - 56f, footerLineY, cx + 56f, footerLineY, linePaint)
            drawScaledText(canvas, lbl, cx, footerLineY + 12f, makePaint(8.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context))
            val sub = subLabels[idx].trim()
            if (sub.isNotEmpty()) {
                drawScaledText(canvas, fitScaled(sub, subFooterPaint, slotW - 12f), cx, footerLineY + 23f, subFooterPaint)
            }
        }
        if (bundle.signatures != null && bundle.signatures.printEnabled) {
            val ctX = left + slotW * 1.5f
            val prinX = left + slotW * 2.5f
            SignaturePdfDrawHelper.drawSignatureAboveLine(canvas, bundle.signatures, SignatureSlot.CLASS_TEACHER, ctX, footerLineY, 82f, 24f)
            SignaturePdfDrawHelper.drawSignatureAboveLine(canvas, bundle.signatures, SignatureSlot.PRINCIPAL, prinX, footerLineY, 82f, 24f)
            SignaturePdfDrawHelper.drawSchoolSeal(canvas, bundle.signatures, left + slotW * 2.0f, footerLineY - 14f, 38f)
        }

        // Issued metadata micro-footer
        val microPaint = makePaint(7.2f, COLOR_MUTED, bold = false, align = Paint.Align.LEFT, context = context)
        drawScaledText(
            canvas,
            fitScaled(
                "Issued By: ${rec.issuedByName.ifBlank { "Owner" }}  |  Snapshot Hash: ${rec.marksHash.take(12)}  |  Snapshot Copy (Unchanged by subsequent edits)",
                microPaint,
                contentW
            ),
            left,
            A4_H - 22f,
            microPaint
        )

        // Diagonal CANCELLED watermark if cancelled
        if (rec.isCancelled) {
            canvas.save()
            canvas.rotate(-32f, A4_W / 2f, A4_H / 2f)
            val wmPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 72f,
                bold = true,
                color = Color.argb(46, 185, 28, 28)
            ).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CANCELLED", A4_W / 2f, A4_H / 2f, wmPaint)
            canvas.restore()
        }
    }

    private fun drawSnapshotMarksTable(
        canvas: Canvas,
        left: Float,
        startY: Float,
        width: Float,
        rec: MarksheetRegisterRecord,
        reportType: ReportType,
        borderPaint: Paint,
        context: Context? = null
    ): Float {
        var y = startY
        val headerH = 24f
        val rowH = 21f

        val columns: List<Pair<String, Float>> = when (reportType) {
            ReportType.UT1, ReportType.UT2 -> listOf(
                "Subject" to width * 0.44f,
                "Marks" to width * 0.20f,
                "Max" to width * 0.16f,
                "Grade" to width * 0.20f
            )
            ReportType.HALF_YEARLY -> listOf(
                "Subject" to width * 0.34f,
                "IA(10)" to width * 0.12f,
                "UT1(30)" to width * 0.13f,
                "H.Y.(60)" to width * 0.13f,
                "Total(100)" to width * 0.16f,
                "Grade" to width * 0.12f
            )
            ReportType.ANNUAL -> listOf(
                "Subject" to width * 0.28f,
                "T1 IA" to width * 0.08f,
                "UT1" to width * 0.07f,
                "H.Y." to width * 0.07f,
                "T1" to width * 0.08f,
                "T2 IA" to width * 0.08f,
                "UT2" to width * 0.07f,
                "Yrly" to width * 0.07f,
                "T2" to width * 0.08f,
                "Total" to width * 0.07f,
                "Gr" to width * 0.05f
            )
        }

        // Table Header
        canvas.drawRect(RectF(left, y, left + width, y + headerH), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY })
        var cx = left
        val hdrP = makePaint(7.8f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        val hdrLeftP = makePaint(8.0f, Color.WHITE, bold = true, align = Paint.Align.LEFT, context = context)
        columns.forEachIndexed { idx, (title, w) ->
            if (idx == 0) {
                drawScaledText(canvas, title, cx + 5f, y + 15.5f, hdrLeftP)
            } else {
                drawScaledText(canvas, title, cx + w / 2f, y + 15.5f, hdrP)
            }
            cx += w
        }
        y += headerH

        val cellLeftP = makePaint(8.2f, COLOR_TEXT, bold = true, align = Paint.Align.LEFT, context = context)
        val cellCenterP = makePaint(8.0f, COLOR_TEXT, bold = false, align = Paint.Align.CENTER, context = context)
        val cellBoldP = makePaint(8.2f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)

        val rows = rec.subjectsSnapshot
        if (rows.isEmpty()) {
            val emptyRect = RectF(left, y, left + width, y + rowH)
            canvas.drawRect(emptyRect, borderPaint)
            drawScaledText(canvas, "No subjects recorded in snapshot", left + width / 2f, y + 14f, cellCenterP)
            return y + rowH
        }

        rows.forEachIndexed { rIdx, sub ->
            val bg = if (rIdx % 2 == 1) COLOR_ZEBRA else Color.WHITE
            val rowRect = RectF(left, y, left + width, y + rowH)
            canvas.drawRect(rowRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            canvas.drawRect(rowRect, borderPaint)

            val values: List<String> = when (reportType) {
                ReportType.UT1 -> listOf(
                    sub.subjectName,
                    ReportCalculations.displayMarkValue(sub.t1Ut),
                    sub.t1Max.toString(),
                    sub.t1Grade
                )
                ReportType.UT2 -> listOf(
                    sub.subjectName,
                    ReportCalculations.displayMarkValue(sub.t2Ut),
                    sub.t2Max.toString(),
                    sub.t2Grade
                )
                ReportType.HALF_YEARLY -> listOf(
                    sub.subjectName,
                    ReportCalculations.displayMarkValue(sub.t1Ia),
                    ReportCalculations.displayMarkValue(sub.t1Ut),
                    ReportCalculations.displayMarkValue(sub.t1Hy),
                    ReportCalculations.formatNumber(sub.t1Total),
                    sub.t1Grade
                )
                ReportType.ANNUAL -> listOf(
                    sub.subjectName,
                    ReportCalculations.displayMarkValue(sub.t1Ia),
                    ReportCalculations.displayMarkValue(sub.t1Ut),
                    ReportCalculations.displayMarkValue(sub.t1Hy),
                    ReportCalculations.formatNumber(sub.t1Total),
                    ReportCalculations.displayMarkValue(sub.t2Ia),
                    ReportCalculations.displayMarkValue(sub.t2Ut),
                    ReportCalculations.displayMarkValue(sub.t2Yearly),
                    ReportCalculations.formatNumber(sub.t2Total),
                    ReportCalculations.formatNumber(sub.grandTotal),
                    sub.overallGrade
                )
            }

            var x = left
            columns.forEachIndexed { cIdx, (_, w) ->
                if (cIdx > 0) {
                    canvas.drawLine(x, y, x, y + rowH, borderPaint)
                }
                val text = values.getOrElse(cIdx) { "-" }
                if (cIdx == 0) {
                    drawScaledText(canvas, fitScaled(text, cellLeftP, w - 10f), x + 5f, y + 14f, cellLeftP)
                } else {
                    val p = if (cIdx >= columns.size - 2) cellBoldP else cellCenterP
                    drawScaledText(canvas, text, x + w / 2f, y + 14f, p)
                }
                x += w
            }
            y += rowH
        }
        return y
    }

    // =========================================================================
    // 2. A4 MARKSHEET REGISTER SUMMARY PDF
    // =========================================================================
    fun generateRegisterSummaryPdf(context: Context, bundle: MarksheetRegisterSummaryPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "marksheet_register").apply { mkdirs() }
        val outFile = File(dir, "Marksheet_Register_${PdfTypographyAndMoneyHelper.istFileStamp()}.pdf")
        val pdf = PdfDocument()
        try {
            val rowsPerPage = 26
            val chunks = if (bundle.records.isEmpty()) listOf(emptyList()) else bundle.records.chunked(rowsPerPage)
            chunks.forEachIndexed { pageIdx, pageRows ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageIdx + 1).create())
                drawRegisterSummaryPage(page.canvas, bundle, pageRows, pageIdx + 1, chunks.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderSummaryBitmapsForVerification(
        bundle: MarksheetRegisterSummaryPdfBundle,
        scale: Int = 1,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val rowsPerPage = 26
        val chunks = if (bundle.records.isEmpty()) listOf(emptyList()) else bundle.records.chunked(rowsPerPage)
        return chunks.mapIndexed { pageIdx, pageRows ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawRegisterSummaryPage(canvas, bundle, pageRows, pageIdx + 1, chunks.size, context)
            canvas.restore()
            bmp
        }
    }

    private fun drawRegisterSummaryPage(
        canvas: Canvas,
        bundle: MarksheetRegisterSummaryPdfBundle,
        rows: List<MarksheetRegisterRecord>,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val width = right - left
        var y = 28f

        canvas.drawRect(RectF(left, y, right, y + 48f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY })
        val summaryTitlePaint = makePaint(12.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER, context = context)
        drawScaledText(
            canvas,
            fitScaled("${bundle.school.name.uppercase(Locale.US)} — MARKSHEET REGISTER", summaryTitlePaint, width - 16f),
            A4_W / 2f,
            y + 21f,
            summaryTitlePaint
        )
        val summarySubPaint = makePaint(8.5f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER, context = context)
        drawScaledText(
            canvas,
            fitScaled(bundle.filterSummary.ifBlank { "Issued & Cancelled Official Marksheets" }, summarySubPaint, width - 16f),
            A4_W / 2f,
            y + 38f,
            summarySubPaint
        )
        y += 58f

        val issuedCount = bundle.records.count { it.isIssued }
        val cancelledCount = bundle.records.count { it.isCancelled }
        val driftedCount = bundle.records.count { it.isIssued && it.id in bundle.driftedIds }
        drawScaledText(
            canvas,
            "Records: ${bundle.records.size}  |  Issued: $issuedCount  |  Cancelled: $cancelledCount  |  Marks Changed: $driftedCount",
            left,
            y + 10f,
            makePaint(9f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT, context = context)
        )
        drawScaledText(
            canvas,
            "Page $pageNo / $totalPages",
            right,
            y + 10f,
            makePaint(8.5f, COLOR_MUTED, bold = false, align = Paint.Align.RIGHT, context = context)
        )
        y += 18f

        val cols = listOf(
            "Serial" to width * 0.22f,
            "Student" to width * 0.23f,
            "Class" to width * 0.11f,
            "Exam" to width * 0.12f,
            "%" to width * 0.09f,
            "Status" to width * 0.13f,
            "Repr." to width * 0.10f
        )
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_BORDER
            strokeWidth = 0.7f
        }

        canvas.drawRect(RectF(left, y, right, y + 22f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TINT })
        canvas.drawRect(RectF(left, y, right, y + 22f), borderPaint)
        var x = left
        cols.forEachIndexed { idx, (title, w) ->
            drawScaledText(
                canvas,
                title,
                if (idx <= 1) x + 4f else x + w / 2f,
                y + 14.5f,
                makePaint(8f, COLOR_PRIMARY, bold = true, align = if (idx <= 1) Paint.Align.LEFT else Paint.Align.CENTER, context = context)
            )
            x += w
        }
        y += 22f

        val rowH = 22f
        rows.forEachIndexed { idx, r ->
            val rect = RectF(left, y, right, y + rowH)
            canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (idx % 2 == 1) COLOR_ZEBRA else Color.WHITE })
            canvas.drawRect(rect, borderPaint)

            val driftSuffix = if (r.isIssued && r.id in bundle.driftedIds) " *" else ""
            val vals = listOf(
                r.serial,
                r.studentName,
                "${r.className}-${r.section}",
                r.examScopeKey,
                "${ReportCalculations.formatPercent(r.percentage)}%",
                r.status.labelEn + driftSuffix,
                r.reprintCount.toString()
            )
            var cx = left
            cols.forEachIndexed { cIdx, (_, w) ->
                if (cIdx > 0) canvas.drawLine(cx, y, cx, y + rowH, borderPaint)
                val color = if (cIdx == 5 && r.isCancelled) COLOR_RED else COLOR_TEXT
                val cellPaint = makePaint(
                    sizePt = 7.8f,
                    color = color,
                    bold = cIdx == 0,
                    align = if (cIdx <= 1) Paint.Align.LEFT else Paint.Align.CENTER,
                    context = context
                )
                drawScaledText(
                    canvas,
                    fitScaled(vals[cIdx], cellPaint, w - 8f),
                    if (cIdx <= 1) cx + 4f else cx + w / 2f,
                    y + 14.5f,
                    cellPaint
                )
                cx += w
            }
            y += rowH
        }
    }

    private fun makePaint(
        sizePt: Float,
        color: Int,
        bold: Boolean,
        align: Paint.Align,
        context: Context? = null
    ): Paint =
        PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = sizePt * TEXT_SCALE,
            bold = bold,
            color = color
        ).apply {
            this.flags = this.flags or Paint.LINEAR_TEXT_FLAG
            this.textAlign = align
            this.letterSpacing = LETTER_SPACING_EM
        }

    private fun fitScaled(text: String, paint: Paint, maxWidthPt: Float): String =
        PdfTypographyAndMoneyHelper.fitText(text, paint, (maxWidthPt * TEXT_SCALE).coerceAtLeast(8f))

    private fun drawScaledText(canvas: Canvas, text: String, x: Float, baselineY: Float, paint: Paint) {
        canvas.save()
        canvas.translate(x, baselineY)
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(text, 0f, 0f, paint)
        canvas.restore()
    }

    private fun formatDateTime(ms: Long): String {
        if (ms <= 0L) return "-"
        return PdfTypographyAndMoneyHelper.istDateTime(ms).ifBlank { "-" }
    }

    private fun sanitize(raw: String, fallback: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifEmpty { fallback }
}
