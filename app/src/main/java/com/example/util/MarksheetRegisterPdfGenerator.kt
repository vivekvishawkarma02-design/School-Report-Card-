package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SignatureSlot
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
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
        val dir = File(context.cacheDir, "marksheet_register").apply { mkdirs() }
        val safeSerial = sanitize(bundle.record.serial, "MS")
        val outFile = File(dir, "Marksheet_$safeSerial.pdf")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            drawReprintPage(page.canvas, bundle)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderReprintBitmapForVerification(bundle: MarksheetReprintPdfBundle, scale: Int = 2): Bitmap {
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawReprintPage(canvas, bundle)
        canvas.restore()
        return bmp
    }

    internal fun drawReprintPage(canvas: Canvas, bundle: MarksheetReprintPdfBundle) {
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
                makePaint(14f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER)
            )
        }

        val textCenterX = (left + 78f + right - 10f) / 2f
        drawScaledText(
            canvas,
            ellipsize(school.name.uppercase(Locale.US), 42),
            textCenterX,
            y + 27f,
            makePaint(15.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER)
        )
        if (school.address.isNotBlank()) {
            drawScaledText(
                canvas,
                ellipsize(school.address, 65),
                textCenterX,
                y + 44f,
                makePaint(9f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER)
            )
        }
        val contact = listOfNotNull(
            school.mobile.takeIf { it.isNotBlank() }?.let { "Mob: $it" },
            school.email.takeIf { it.isNotBlank() }?.let { "Email: $it" }
        ).joinToString("  |  ")
        if (contact.isNotBlank()) {
            drawScaledText(
                canvas,
                ellipsize(contact, 72),
                textCenterX,
                y + 60f,
                makePaint(8.5f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER)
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
        drawScaledText(
            canvas,
            ellipsize(reportHeading, 64),
            A4_W / 2f,
            y + 17f,
            makePaint(10.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER)
        )
        y += 34f

        // Serial + Issue date + Reprint info row
        val dateStr = formatDateTime(rec.issuedAtMs)
        drawScaledText(
            canvas,
            "Serial: ${rec.serial}",
            left + 2f,
            y + 11f,
            makePaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT)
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
            makePaint(8.8f, COLOR_MUTED, bold = false, align = Paint.Align.RIGHT)
        )
        y += 18f

        if (rec.replacesSerial.isNotBlank()) {
            drawScaledText(
                canvas,
                "Re-issued in replacement of cancelled Serial: ${rec.replacesSerial}",
                left + 2f,
                y + 9f,
                makePaint(8.5f, COLOR_GOLD, bold = true, align = Paint.Align.LEFT)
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
        val labelP = makePaint(8.8f, COLOR_MUTED, bold = true, align = Paint.Align.LEFT)
        val valP = makePaint(9.4f, COLOR_TEXT, bold = true, align = Paint.Align.LEFT)

        drawScaledText(canvas, "Student:", left + 8f, y + 16f, labelP)
        drawScaledText(canvas, ellipsize(rec.studentName, 30), left + 60f, y + 16f, valP)
        drawScaledText(canvas, "Class/Sec:", midX + 8f, y + 16f, labelP)
        drawScaledText(canvas, "${rec.className} - ${rec.section} (Roll ${rec.rollNo})", midX + 66f, y + 16f, valP)

        drawScaledText(canvas, "Adm No:", left + 8f, y + 33f, labelP)
        drawScaledText(canvas, rec.studentAdmNo.ifBlank { "-" }, left + 60f, y + 33f, valP)
        drawScaledText(canvas, "Exams:", midX + 8f, y + 33f, labelP)
        drawScaledText(canvas, ellipsize(rec.examsCovered.joinToString(", "), 26), midX + 66f, y + 33f, valP)

        if (rec.fatherName.isNotBlank() || rec.motherName.isNotBlank()) {
            drawScaledText(canvas, "Father:", left + 8f, y + 51f, labelP)
            drawScaledText(canvas, ellipsize(rec.fatherName.ifBlank { "-" }, 30), left + 60f, y + 51f, valP)
            drawScaledText(canvas, "Mother:", midX + 8f, y + 51f, labelP)
            drawScaledText(canvas, ellipsize(rec.motherName.ifBlank { "-" }, 26), midX + 66f, y + 51f, valP)
        }
        y += profileH + 12f

        // Marks table (frozen subjectsSnapshot)
        val reportType = rec.resolvedReportType()
        y = drawSnapshotMarksTable(canvas, left, y, contentW, rec, reportType, borderPaint)
        y += 12f

        // Overall result strip
        val summaryH = 38f
        val sumRect = RectF(left, y, right, y + summaryH)
        canvas.drawRect(sumRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TINT })
        canvas.drawRect(sumRect, borderPaint)

        val resColor = if (rec.resultStatus.equals("PASS", ignoreCase = true)) COLOR_GREEN else COLOR_RED
        val totStr = "${ReportCalculations.formatNumber(rec.totalObtained)} / ${rec.totalMax}"
        val pctStr = "${ReportCalculations.formatPercent(rec.percentage)}%"
        drawScaledText(canvas, "Total Marks: $totStr", left + 10f, y + 23f, makePaint(10f, COLOR_TEXT, bold = true, align = Paint.Align.LEFT))
        drawScaledText(canvas, "Percentage: $pctStr", left + contentW * 0.40f, y + 23f, makePaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT))
        drawScaledText(canvas, "Grade: ${rec.grade}", left + contentW * 0.68f, y + 23f, makePaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT))
        drawScaledText(canvas, "Result: ${rec.resultStatus}", right - 10f, y + 23f, makePaint(10.5f, resColor, bold = true, align = Paint.Align.RIGHT))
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
            drawScaledText(
                canvas,
                "CANCELLED ON ${formatDateTime(rec.cancelledAtMs)} BY ${rec.cancelledByName.ifBlank { "Owner" }}",
                left + 10f,
                y + 16f,
                makePaint(9f, COLOR_RED, bold = true, align = Paint.Align.LEFT)
            )
            val reasonLine = buildString {
                append("Reason: ").append(rec.cancelReason)
                if (rec.replacedBySerial.isNotBlank()) append("  |  Replaced By: ").append(rec.replacedBySerial)
            }
            drawScaledText(
                canvas,
                ellipsize(reasonLine, 84),
                left + 10f,
                y + 31f,
                makePaint(8.8f, COLOR_TEXT, bold = false, align = Paint.Align.LEFT)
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
        val subLabels = listOf("", bundle.classTeacherName, school.name.take(24))
        labels.forEachIndexed { idx, lbl ->
            val cx = left + slotW * idx + slotW / 2f
            canvas.drawLine(cx - 56f, footerLineY, cx + 56f, footerLineY, linePaint)
            drawScaledText(canvas, lbl, cx, footerLineY + 12f, makePaint(8.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER))
            val sub = subLabels[idx].trim()
            if (sub.isNotEmpty()) {
                drawScaledText(canvas, ellipsize(sub, 24), cx, footerLineY + 23f, makePaint(7.6f, COLOR_MUTED, bold = false, align = Paint.Align.CENTER))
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
        drawScaledText(
            canvas,
            "Issued By: ${rec.issuedByName.ifBlank { "Owner" }}  |  Snapshot Hash: ${rec.marksHash.take(12)}  |  Snapshot Copy (Unchanged by subsequent edits)",
            left,
            A4_H - 22f,
            makePaint(7.2f, COLOR_MUTED, bold = false, align = Paint.Align.LEFT)
        )

        // Diagonal CANCELLED watermark if cancelled
        if (rec.isCancelled) {
            canvas.save()
            canvas.rotate(-32f, A4_W / 2f, A4_H / 2f)
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 185, 28, 28)
                textSize = 72f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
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
        borderPaint: Paint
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
        val hdrP = makePaint(7.8f, Color.WHITE, bold = true, align = Paint.Align.CENTER)
        val hdrLeftP = makePaint(8.0f, Color.WHITE, bold = true, align = Paint.Align.LEFT)
        columns.forEachIndexed { idx, (title, w) ->
            if (idx == 0) {
                drawScaledText(canvas, title, cx + 5f, y + 15.5f, hdrLeftP)
            } else {
                drawScaledText(canvas, title, cx + w / 2f, y + 15.5f, hdrP)
            }
            cx += w
        }
        y += headerH

        val cellLeftP = makePaint(8.2f, COLOR_TEXT, bold = true, align = Paint.Align.LEFT)
        val cellCenterP = makePaint(8.0f, COLOR_TEXT, bold = false, align = Paint.Align.CENTER)
        val cellBoldP = makePaint(8.2f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER)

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
                    drawScaledText(canvas, ellipsize(text, 22), x + 5f, y + 14f, cellLeftP)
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
        val dir = File(context.cacheDir, "marksheet_register").apply { mkdirs() }
        val outFile = File(dir, "Marksheet_Register_${System.currentTimeMillis()}.pdf")
        val pdf = PdfDocument()
        try {
            val rowsPerPage = 26
            val chunks = if (bundle.records.isEmpty()) listOf(emptyList()) else bundle.records.chunked(rowsPerPage)
            chunks.forEachIndexed { pageIdx, pageRows ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageIdx + 1).create())
                drawRegisterSummaryPage(page.canvas, bundle, pageRows, pageIdx + 1, chunks.size)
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
        scale: Int = 1
    ): List<Bitmap> {
        val rowsPerPage = 26
        val chunks = if (bundle.records.isEmpty()) listOf(emptyList()) else bundle.records.chunked(rowsPerPage)
        return chunks.mapIndexed { pageIdx, pageRows ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawRegisterSummaryPage(canvas, bundle, pageRows, pageIdx + 1, chunks.size)
            canvas.restore()
            bmp
        }
    }

    private fun drawRegisterSummaryPage(
        canvas: Canvas,
        bundle: MarksheetRegisterSummaryPdfBundle,
        rows: List<MarksheetRegisterRecord>,
        pageNo: Int,
        totalPages: Int
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val width = right - left
        var y = 28f

        canvas.drawRect(RectF(left, y, right, y + 48f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY })
        drawScaledText(
            canvas,
            "${bundle.school.name.uppercase(Locale.US)} — MARKSHEET REGISTER",
            A4_W / 2f,
            y + 21f,
            makePaint(12.5f, Color.WHITE, bold = true, align = Paint.Align.CENTER)
        )
        drawScaledText(
            canvas,
            ellipsize(bundle.filterSummary.ifBlank { "Issued & Cancelled Official Marksheets" }, 80),
            A4_W / 2f,
            y + 38f,
            makePaint(8.5f, Color.parseColor("#E2E8F0"), bold = false, align = Paint.Align.CENTER)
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
            makePaint(9f, COLOR_PRIMARY, bold = true, align = Paint.Align.LEFT)
        )
        drawScaledText(
            canvas,
            "Page $pageNo / $totalPages",
            right,
            y + 10f,
            makePaint(8.5f, COLOR_MUTED, bold = false, align = Paint.Align.RIGHT)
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
                makePaint(8f, COLOR_PRIMARY, bold = true, align = if (idx <= 1) Paint.Align.LEFT else Paint.Align.CENTER)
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
                drawScaledText(
                    canvas,
                    ellipsize(vals[cIdx], 22),
                    if (cIdx <= 1) cx + 4f else cx + w / 2f,
                    y + 14.5f,
                    makePaint(7.8f, color, bold = cIdx == 0, align = if (cIdx <= 1) Paint.Align.LEFT else Paint.Align.CENTER)
                )
                cx += w
            }
            y += rowH
        }
    }

    private fun makePaint(sizePt: Float, color: Int, bold: Boolean, align: Paint.Align): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            this.textSize = sizePt * TEXT_SCALE
            this.typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            this.textAlign = align
            this.letterSpacing = LETTER_SPACING_EM
        }

    private fun drawScaledText(canvas: Canvas, text: String, x: Float, baselineY: Float, paint: Paint) {
        canvas.save()
        canvas.translate(x, baselineY)
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(text, 0f, 0f, paint)
        canvas.restore()
    }

    private fun formatDateTime(ms: Long): String {
        if (ms <= 0L) return "-"
        return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(ms))
    }

    private fun ellipsize(raw: String, maxChars: Int): String =
        if (raw.length <= maxChars) raw else raw.take(maxChars - 1) + "…"

    private fun sanitize(raw: String, fallback: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifEmpty { fallback }
}
