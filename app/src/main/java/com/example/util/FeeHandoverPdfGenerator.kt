package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.FeeHandoverReport
import java.io.File
import java.io.FileOutputStream

/**
 * Offline A4 Portrait PDF generator for Fee Head-wise & Cashier Handover Report (D4-A Part 1).
 * Uses [PdfTypographyAndMoneyHelper] for bundled Devanagari font, Indian `₹` grouping, and IST dates.
 * Draws directly onto `PdfDocument` pages (zero full-report bitmap buffering).
 */
object FeeHandoverPdfGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - 2f * MARGIN

    private val INK_PRIMARY = Color.rgb(20, 30, 48)
    private val INK_SECONDARY = Color.rgb(90, 100, 118)
    private val BORDER_COLOR = Color.rgb(205, 212, 224)
    private val HEADER_BG = Color.rgb(238, 242, 248)
    private val OK_BG = Color.rgb(232, 245, 236)
    private val OK_INK = Color.rgb(22, 101, 52)
    private val WARN_BG = Color.rgb(254, 235, 235)
    private val WARN_INK = Color.rgb(153, 27, 27)

    fun generate(
        context: Context?,
        school: SchoolEntity,
        report: FeeHandoverReport,
        isHindi: Boolean = false,
        canExport: Boolean = true,
        outputDir: File? = null
    ): File? {
        if (!canExport) return null
        val targetDir = outputDir ?: run {
            val base = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
            File(base, "reports").apply { mkdirs() }
        }
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp()
        val file = File(targetDir, "Fee_Handover_${report.startDateIso}_${report.endDateIso}_$stamp.pdf")

        val doc = PdfDocument()
        try {
            var pageNo = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            var canvas = page.canvas
            var y = drawHeader(canvas, context, school, report, isHindi)

            val sectionPaint = PdfTypographyAndMoneyHelper.paint(context, 10.5f, bold = true, color = INK_PRIMARY)
            val labelPaint = PdfTypographyAndMoneyHelper.paint(context, 8.8f, bold = false, color = INK_PRIMARY)
            val labelBoldPaint = PdfTypographyAndMoneyHelper.paint(context, 8.8f, bold = true, color = INK_PRIMARY)
            val numPaint = PdfTypographyAndMoneyHelper.paint(context, 8.8f, bold = false, color = INK_PRIMARY, align = Paint.Align.RIGHT)
            val numBoldPaint = PdfTypographyAndMoneyHelper.paint(context, 8.8f, bold = true, color = INK_PRIMARY, align = Paint.Align.RIGHT)
            val metaPaint = PdfTypographyAndMoneyHelper.paint(context, 7.8f, bold = false, color = INK_SECONDARY)
            val borderPaint = Paint().apply { color = BORDER_COLOR; strokeWidth = 0.7f; style = Paint.Style.STROKE }
            val fillPaint = Paint().apply { color = HEADER_BG; style = Paint.Style.FILL }

            fun newPageIfNeeded(requiredHeight: Float) {
                if (y + requiredHeight > PAGE_H - 42f) {
                    drawFooter(canvas, context, pageNo, isHindi)
                    doc.finishPage(page)
                    pageNo++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                    canvas = page.canvas
                    y = MARGIN
                    val contText = if (isHindi) "फीस मद-वार व कैशियर हैंडओवर (जारी)" else "Fee Head-wise & Cashier Handover (Cont.)"
                    canvas.drawText(contText, MARGIN, y + 10f, sectionPaint)
                    y += 22f
                }
            }

            // Reconciliation Banner
            newPageIfNeeded(44f)
            val bannerBg = if (report.isReconciled) OK_BG else WARN_BG
            val bannerInk = if (report.isReconciled) OK_INK else WARN_INK
            val bannerPaint = PdfTypographyAndMoneyHelper.paint(context, 9.0f, bold = true, color = bannerInk)
            val bannerSubPaint = PdfTypographyAndMoneyHelper.paint(context, 7.8f, bold = false, color = bannerInk)
            canvas.drawRoundRect(
                RectF(MARGIN, y, MARGIN + CONTENT_W, y + 36f),
                4f, 4f,
                Paint().apply { color = bannerBg; style = Paint.Style.FILL }
            )
            canvas.drawRoundRect(
                RectF(MARGIN, y, MARGIN + CONTENT_W, y + 36f),
                4f, 4f,
                Paint().apply { color = bannerInk; strokeWidth = 0.8f; style = Paint.Style.STROKE }
            )
            val bannerTitle = if (report.isReconciled) {
                if (isHindi) "मिलान सही: मद-वार = माध्यम-वार = कैशियर-वार" else "RECONCILED OK: Head-wise = Mode-wise = Cashier-wise"
            } else {
                if (isHindi) {
                    "चेतावनी: ${report.mismatchCount} मिलान अंतर मिला! कृपया तुरंत जाँचें।"
                } else {
                    "WARNING: ${report.mismatchCount} reconciliation mismatch(es) detected! Verify immediately."
                }
            }
            val headRs = PdfTypographyAndMoneyHelper.money(report.headTotalPaise / 100L)
            val modeRs = PdfTypographyAndMoneyHelper.money(report.modeTotalPaise / 100L)
            val cashRs = PdfTypographyAndMoneyHelper.money(report.cashierTotalPaise / 100L)
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(bannerTitle, bannerPaint, CONTENT_W - 16f), MARGIN + 8f, y + 14f, bannerPaint)
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText("Head: $headRs  |  Mode: $modeRs  |  Cashier: $cashRs", bannerSubPaint, CONTENT_W - 16f),
                MARGIN + 8f, y + 28f, bannerSubPaint
            )
            y += 46f

            // Section 1: Head-wise Breakdown
            newPageIfNeeded(38f)
            canvas.drawText(
                if (isHindi) "1. मद-वार संग्रह (Head-wise Collection)" else "1. Head-wise Collection",
                MARGIN, y + 11f, sectionPaint
            )
            y += 16f
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, borderPaint)
            canvas.drawText(if (isHindi) "फीस मद" else "Fee Head", MARGIN + 6f, y + 13f, labelBoldPaint)
            canvas.drawText(if (isHindi) "पंक्तियाँ" else "Lines", MARGIN + CONTENT_W - 115f, y + 13f, numBoldPaint)
            canvas.drawText(if (isHindi) "राशि (₹)" else "Amount (₹)", MARGIN + CONTENT_W - 6f, y + 13f, numBoldPaint)
            y += 19f

            if (report.headRows.isEmpty()) {
                newPageIfNeeded(20f)
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 18f, borderPaint)
                canvas.drawText(if (isHindi) "कोई सक्रिय रसीद नहीं" else "No active receipts", MARGIN + 6f, y + 12.5f, metaPaint)
                y += 18f
            } else {
                for (row in report.headRows) {
                    newPageIfNeeded(18f)
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 18f, borderPaint)
                    canvas.drawText(PdfTypographyAndMoneyHelper.fitText(row.headLabel, labelPaint, CONTENT_W - 160f), MARGIN + 6f, y + 12.5f, labelPaint)
                    canvas.drawText(row.lineCount.toString(), MARGIN + CONTENT_W - 115f, y + 12.5f, numPaint)
                    canvas.drawText(PdfTypographyAndMoneyHelper.money(row.totalPaise / 100L), MARGIN + CONTENT_W - 6f, y + 12.5f, numPaint)
                    y += 18f
                }
            }
            newPageIfNeeded(20f)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, borderPaint)
            canvas.drawText(if (isHindi) "कुल (मद-वार)" else "Total (Head-wise)", MARGIN + 6f, y + 13f, labelBoldPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(report.headTotalPaise / 100L), MARGIN + CONTENT_W - 6f, y + 13f, numBoldPaint)
            y += 28f

            // Section 2: Mode-wise Breakdown
            newPageIfNeeded(38f)
            canvas.drawText(
                if (isHindi) "2. भुगतान माध्यम-वार (Mode-wise)" else "2. Payment Mode-wise Breakdown",
                MARGIN, y + 11f, sectionPaint
            )
            y += 16f
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, borderPaint)
            canvas.drawText(if (isHindi) "माध्यम" else "Mode", MARGIN + 6f, y + 13f, labelBoldPaint)
            canvas.drawText(if (isHindi) "रसीदें" else "Receipts", MARGIN + CONTENT_W - 115f, y + 13f, numBoldPaint)
            canvas.drawText(if (isHindi) "राशि (₹)" else "Amount (₹)", MARGIN + CONTENT_W - 6f, y + 13f, numBoldPaint)
            y += 19f
            for (row in report.modeRows) {
                newPageIfNeeded(18f)
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 18f, borderPaint)
                canvas.drawText(row.modeLabel, MARGIN + 6f, y + 12.5f, labelPaint)
                canvas.drawText(row.receiptCount.toString(), MARGIN + CONTENT_W - 115f, y + 12.5f, numPaint)
                canvas.drawText(PdfTypographyAndMoneyHelper.money(row.totalPaise / 100L), MARGIN + CONTENT_W - 6f, y + 12.5f, numPaint)
                y += 18f
            }
            newPageIfNeeded(20f)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, borderPaint)
            canvas.drawText(if (isHindi) "कुल (माध्यम-वार)" else "Total (Mode-wise)", MARGIN + 6f, y + 13f, labelBoldPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(report.modeTotalPaise / 100L), MARGIN + CONTENT_W - 6f, y + 13f, numBoldPaint)
            y += 28f

            // Section 3: Cashier Handover Breakdown
            newPageIfNeeded(38f)
            canvas.drawText(
                if (isHindi) "3. कैशियर हैंडओवर (Cashier Handover)" else "3. Cashier-wise Handover",
                MARGIN, y + 11f, sectionPaint
            )
            y += 16f
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, borderPaint)
            canvas.drawText(if (isHindi) "कैशियर" else "Cashier", MARGIN + 6f, y + 13f, labelBoldPaint)
            canvas.drawText(if (isHindi) "नकद" else "Cash", MARGIN + CONTENT_W - 190f, y + 13f, numBoldPaint)
            canvas.drawText(if (isHindi) "अन्य" else "Non-Cash", MARGIN + CONTENT_W - 105f, y + 13f, numBoldPaint)
            canvas.drawText(if (isHindi) "कुल (₹)" else "Total (₹)", MARGIN + CONTENT_W - 6f, y + 13f, numBoldPaint)
            y += 19f
            for (row in report.cashierRows) {
                newPageIfNeeded(18f)
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 18f, borderPaint)
                canvas.drawText(PdfTypographyAndMoneyHelper.fitText("${row.cashierName} (${row.receiptCount})", labelPaint, CONTENT_W - 265f), MARGIN + 6f, y + 12.5f, labelPaint)
                canvas.drawText(PdfTypographyAndMoneyHelper.money(row.cashPaise / 100L), MARGIN + CONTENT_W - 190f, y + 12.5f, numPaint)
                canvas.drawText(PdfTypographyAndMoneyHelper.money(row.nonCashPaise / 100L), MARGIN + CONTENT_W - 105f, y + 12.5f, numPaint)
                canvas.drawText(PdfTypographyAndMoneyHelper.money(row.totalPaise / 100L), MARGIN + CONTENT_W - 6f, y + 12.5f, numPaint)
                y += 18f
            }
            newPageIfNeeded(20f)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 19f, borderPaint)
            canvas.drawText(if (isHindi) "कुल (कैशियर-वार)" else "Total (Cashier-wise)", MARGIN + 6f, y + 13f, labelBoldPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(report.cashierTotalPaise / 100L), MARGIN + CONTENT_W - 6f, y + 13f, numBoldPaint)
            y += 28f

            // Allocation mismatches if any
            if (report.allocationMismatches.isNotEmpty()) {
                newPageIfNeeded(38f)
                val warnTitlePaint = PdfTypographyAndMoneyHelper.paint(context, 9.5f, bold = true, color = WARN_INK)
                canvas.drawText(
                    if (isHindi) "रसीद मद-आवंटन अंतर (${report.allocationMismatches.size}):" else "Receipt Line-Allocation Mismatches (${report.allocationMismatches.size}):",
                    MARGIN, y + 11f, warnTitlePaint
                )
                y += 16f
                for (m in report.allocationMismatches) {
                    newPageIfNeeded(16f)
                    val msg = "${m.receiptNumber}: Paid ${PdfTypographyAndMoneyHelper.money(m.receiptAmountPaidPaise / 100L)} vs Lines ${PdfTypographyAndMoneyHelper.money(m.sumLineAllocatedPaise / 100L)}"
                    canvas.drawText(msg, MARGIN + 6f, y + 11f, bannerSubPaint)
                    y += 14f
                }
                y += 10f
            }

            // Section 4: Cancelled receipts (excluded from totals)
            if (report.cancelledReceipts.isNotEmpty()) {
                newPageIfNeeded(38f)
                canvas.drawText(
                    if (isHindi) {
                        "4. रद्द रसीदें (कुल में शामिल नहीं — ${report.cancelledReceipts.size})"
                    } else {
                        "4. Cancelled Receipts (Excluded from Totals — ${report.cancelledReceipts.size})"
                    },
                    MARGIN, y + 11f, sectionPaint
                )
                y += 16f
                for (r in report.cancelledReceipts) {
                    newPageIfNeeded(18f)
                    val line = "${r.receiptNumber} • ${r.studentName} (${r.className}-${r.section}) • ${PdfTypographyAndMoneyHelper.money(r.amountPaid)} • ${r.cancelReason.ifBlank { "-" }}"
                    canvas.drawText(PdfTypographyAndMoneyHelper.fitText(line, metaPaint, CONTENT_W - 8f), MARGIN + 6f, y + 12f, metaPaint)
                    y += 15f
                }
                y += 12f
            }

            // Signature row
            newPageIfNeeded(56f)
            y += 14f
            val sigLinePaint = Paint().apply { color = INK_SECONDARY; strokeWidth = 0.7f }
            canvas.drawLine(MARGIN + 10f, y + 24f, MARGIN + 165f, y + 24f, sigLinePaint)
            canvas.drawLine(MARGIN + CONTENT_W - 165f, y + 24f, MARGIN + CONTENT_W - 10f, y + 24f, sigLinePaint)
            canvas.drawText(if (isHindi) "कैशियर हस्ताक्षर" else "Cashier Signature", MARGIN + 40f, y + 36f, metaPaint)
            canvas.drawText(if (isHindi) "लेखापाल / प्राचार्य हस्ताक्षर" else "Accountant / Principal", MARGIN + CONTENT_W - 150f, y + 36f, metaPaint)

            drawFooter(canvas, context, pageNo, isHindi)
            doc.finishPage(page)

            FileOutputStream(file).use { out -> doc.writeTo(out) }
            return file
        } finally {
            doc.close()
        }
    }

    private fun drawHeader(
        canvas: Canvas,
        context: Context?,
        school: SchoolEntity,
        report: FeeHandoverReport,
        isHindi: Boolean
    ): Float {
        val schoolPaint = PdfTypographyAndMoneyHelper.paint(context, 13.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER)
        val addrPaint = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = false, color = INK_SECONDARY, align = Paint.Align.CENTER)
        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 11.0f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER)
        val cx = PAGE_W / 2f
        var y = MARGIN

        val name = school.name.trim().ifBlank { "School" }
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(name, schoolPaint, CONTENT_W), cx, y + 12f, schoolPaint)
        y += 16f
        val sub = listOf(school.address.trim(), school.mobile.trim()).filter { it.isNotEmpty() }.joinToString(" • ")
        if (sub.isNotEmpty()) {
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(sub, addrPaint, CONTENT_W), cx, y + 8f, addrPaint)
            y += 12f
        }
        val title = if (isHindi) "फीस मद-वार एवं कैशियर हैंडओवर रिपोर्ट" else "Fee Head-wise & Cashier Handover Report"
        canvas.drawText(title, cx, y + 11f, titlePaint)
        y += 15f
        val fromDisp = PdfTypographyAndMoneyHelper.istDateFromIso(report.startDateIso)
        val toDisp = PdfTypographyAndMoneyHelper.istDateFromIso(report.endDateIso)
        canvas.drawText(
            "$fromDisp – $toDisp  |  Session: ${report.session}  |  Active: ${report.activeReceipts.size}  |  Cancelled: ${report.cancelledReceipts.size}",
            cx, y + 8f, addrPaint
        )
        y += 13f
        canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, Paint().apply { color = INK_PRIMARY; strokeWidth = 1f })
        return y + 10f
    }

    private fun drawFooter(canvas: Canvas, context: Context?, pageNo: Int, isHindi: Boolean) {
        val footerPaint = PdfTypographyAndMoneyHelper.paint(context, 7.2f, bold = false, color = INK_SECONDARY)
        val stamp = PdfTypographyAndMoneyHelper.istDateTime(System.currentTimeMillis())
        canvas.drawLine(MARGIN, PAGE_H - 30f, MARGIN + CONTENT_W, PAGE_H - 30f, Paint().apply { color = BORDER_COLOR; strokeWidth = 0.6f })
        canvas.drawText(
            if (isHindi) "जनरेट समय (IST): $stamp" else "Generated (IST): $stamp",
            MARGIN, PAGE_H - 18f, footerPaint
        )
        val pageLabel = if (isHindi) "पृष्ठ $pageNo" else "Page $pageNo"
        val pPaint = PdfTypographyAndMoneyHelper.paint(context, 7.2f, bold = false, color = INK_SECONDARY, align = Paint.Align.RIGHT)
        canvas.drawText(pageLabel, MARGIN + CONTENT_W, PAGE_H - 18f, pPaint)
    }
}
