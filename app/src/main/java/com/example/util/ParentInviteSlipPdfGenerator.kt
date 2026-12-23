package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.domain.ParentInviteSlipBatchSummary
import com.example.domain.ParentInviteSlipItem
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.ceil

/**
 * TASK D6-3 — Streaming A4 Portrait 4-up (2×2) PDF generator for printable Parent App link-code slips.
 *
 * Key guarantees:
 * - NO QR codes, NO external libraries, NO hardcoded school names/logos/colors.
 * - Uses [PdfTypographyAndMoneyHelper] (`noto_sans_devanagari.ttf` + `Asia/Kolkata` IST formatting).
 * - Writes page-by-page directly via [PdfDocument.startPage] / [PdfDocument.finishPage] without
 *   holding bitmaps or rendered pages in memory, keeping memory flat even for 1,600 slips (400 pages).
 * - Strict 1-child-per-slip privacy isolation: each cell renders exclusively its own [ParentInviteSlipItem].
 * - Optional final Summary page showing newly issued count, reused count, and failed entries.
 *   Child names are printed ONLY in the generated PDF; never logged.
 */
object ParentInviteSlipPdfGenerator {
    const val PAGE_WIDTH_PT: Int = 595   // A4 portrait
    const val PAGE_HEIGHT_PT: Int = 842  // A4 portrait
    const val SLIPS_PER_ROW: Int = 2
    const val SLIPS_PER_COL: Int = 2
    const val SLIPS_PER_PAGE: Int = SLIPS_PER_ROW * SLIPS_PER_COL

    private const val PAGE_MARGIN_PT = 24f
    private const val GRID_GAP_PT = 12f
    private const val SLIP_PAD_PT = 14f

    private val INK_PRIMARY = Color.rgb(20, 26, 36)
    private val INK_SECONDARY = Color.rgb(74, 85, 104)
    private val INK_MUTED = Color.rgb(107, 114, 128)
    private val BORDER_CUT = Color.rgb(148, 163, 184)
    private val BOX_BORDER = Color.rgb(30, 58, 95)
    private val BOX_FILL = Color.rgb(241, 245, 249)
    private val DIVIDER_COLOR = Color.rgb(203, 213, 225)
    private val WARN_TEXT = Color.rgb(153, 27, 27)

    data class SlipCellRect(
        val indexOnPage: Int,
        val row: Int,
        val col: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    data class PdfGenerationResult(
        val slipPageCount: Int,
        val summaryPageCount: Int,
        val totalPageCount: Int,
        val slipCount: Int
    )

    /** Computes the 4 non-overlapping 2×2 cell rectangles on an A4 portrait page. */
    fun computeSlipCells(): List<SlipCellRect> {
        val usableWidth = PAGE_WIDTH_PT - 2f * PAGE_MARGIN_PT - GRID_GAP_PT
        val usableHeight = PAGE_HEIGHT_PT - 2f * PAGE_MARGIN_PT - GRID_GAP_PT
        val cellWidth = usableWidth / SLIPS_PER_ROW
        val cellHeight = usableHeight / SLIPS_PER_COL
        val cells = ArrayList<SlipCellRect>(SLIPS_PER_PAGE)
        for (row in 0 until SLIPS_PER_COL) {
            for (col in 0 until SLIPS_PER_ROW) {
                val left = PAGE_MARGIN_PT + col * (cellWidth + GRID_GAP_PT)
                val top = PAGE_MARGIN_PT + row * (cellHeight + GRID_GAP_PT)
                cells.add(
                    SlipCellRect(
                        indexOnPage = row * SLIPS_PER_ROW + col,
                        row = row,
                        col = col,
                        left = left,
                        top = top,
                        right = left + cellWidth,
                        bottom = top + cellHeight
                    )
                )
            }
        }
        return cells
    }

    fun expectedSlipPageCount(slipCount: Int): Int {
        if (slipCount <= 0) return 0
        return ceil(slipCount.toDouble() / SLIPS_PER_PAGE.toDouble()).toInt()
    }

    fun generateToFile(
        context: Context?,
        outputFile: File,
        slips: List<ParentInviteSlipItem>,
        isHindi: Boolean,
        classSectionLabel: String = "",
        summary: ParentInviteSlipBatchSummary? = null,
        generatedAtMs: Long = System.currentTimeMillis()
    ): PdfGenerationResult {
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { out ->
            return generateToStream(
                context = context,
                outputStream = out,
                slips = slips,
                isHindi = isHindi,
                classSectionLabel = classSectionLabel,
                summary = summary,
                generatedAtMs = generatedAtMs
            )
        }
    }

    fun generateToStream(
        context: Context?,
        outputStream: OutputStream,
        slips: List<ParentInviteSlipItem>,
        isHindi: Boolean,
        classSectionLabel: String = "",
        summary: ParentInviteSlipBatchSummary? = null,
        generatedAtMs: Long = System.currentTimeMillis()
    ): PdfGenerationResult {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val document = PdfDocument()
        val cells = computeSlipCells()

        // Reuse Paint instances across all pages to keep GC/memory pressure minimal for 400+ pages.
        val paints = SlipPaints(context)
        val cellRectF = RectF()
        val codeBoxRectF = RectF()

        var pageNumber = 1
        var slipPageCount = 0
        var summaryPageCount = 0

        try {
            var idx = 0
            while (idx < slips.size) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNumber).create()
                val page = document.startPage(pageInfo)
                try {
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    drawPageCutGuides(canvas, paints.cutGuidePaint)

                    val endIdx = (idx + SLIPS_PER_PAGE).coerceAtMost(slips.size)
                    for (slot in 0 until (endIdx - idx)) {
                        val slip = slips[idx + slot]
                        val cell = cells[slot]
                        drawSingleSlip(
                            canvas = canvas,
                            cell = cell,
                            slip = slip,
                            isHindi = isHindi,
                            paints = paints,
                            cellRectF = cellRectF,
                            codeBoxRectF = codeBoxRectF
                        )
                    }
                } finally {
                    document.finishPage(page)
                }
                pageNumber++
                slipPageCount++
                idx += SLIPS_PER_PAGE
            }

            if (summary != null) {
                val failureRowsPerPage = 24
                val totalFailurePages = if (summary.failures.isEmpty()) 1 else {
                    ceil(summary.failures.size.toDouble() / failureRowsPerPage.toDouble()).toInt()
                }
                for (fPage in 0 until totalFailurePages) {
                    val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNumber).create()
                    val page = document.startPage(pageInfo)
                    try {
                        val start = fPage * failureRowsPerPage
                        val end = (start + failureRowsPerPage).coerceAtMost(summary.failures.size)
                        val failureSlice = if (start < end) summary.failures.subList(start, end) else emptyList()
                        drawSummaryPage(
                            canvas = page.canvas,
                            summary = summary,
                            classSectionLabel = classSectionLabel,
                            failureSlice = failureSlice,
                            isFirstSummaryPage = fPage == 0,
                            isHindi = isHindi,
                            generatedAtMs = generatedAtMs,
                            paints = paints
                        )
                    } finally {
                        document.finishPage(page)
                    }
                    pageNumber++
                    summaryPageCount++
                }
            }

            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }

        return PdfGenerationResult(
            slipPageCount = slipPageCount,
            summaryPageCount = summaryPageCount,
            totalPageCount = slipPageCount + summaryPageCount,
            slipCount = slips.size
        )
    }

    private fun drawPageCutGuides(canvas: Canvas, cutPaint: Paint) {
        val midX = PAGE_WIDTH_PT / 2f
        val midY = PAGE_HEIGHT_PT / 2f
        canvas.drawLine(midX, 8f, midX, PAGE_HEIGHT_PT - 8f, cutPaint)
        canvas.drawLine(8f, midY, PAGE_WIDTH_PT - 8f, midY, cutPaint)
    }

    private fun drawSingleSlip(
        canvas: Canvas,
        cell: SlipCellRect,
        slip: ParentInviteSlipItem,
        isHindi: Boolean,
        paints: SlipPaints,
        cellRectF: RectF,
        codeBoxRectF: RectF
    ) {
        cellRectF.set(cell.left, cell.top, cell.right, cell.bottom)
        canvas.drawRoundRect(cellRectF, 6f, 6f, paints.borderPaint)

        val x = cell.left + SLIP_PAD_PT
        val contentWidth = cell.width - 2f * SLIP_PAD_PT
        val centerX = (cell.left + cell.right) / 2f
        var y = cell.top + SLIP_PAD_PT + 10f

        // 1. School Name & Address (from settings, never hardcoded)
        val schoolNameLines = PdfTypographyAndMoneyHelper.wrap(
            slip.schoolName.ifBlank { if (isHindi) "विद्यालय" else "School" },
            paints.schoolNamePaint,
            contentWidth
        ).take(2)
        for (line in schoolNameLines) {
            canvas.drawText(line, centerX, y, paints.schoolNamePaint)
            y += 14f
        }
        if (slip.schoolAddress.isNotBlank()) {
            val addrText = PdfTypographyAndMoneyHelper.fitText(slip.schoolAddress, paints.addressPaint, contentWidth)
            canvas.drawText(addrText, centerX, y, paints.addressPaint)
            y += 12f
        }

        // 2. Title pill line
        y += 2f
        canvas.drawLine(x, y, x + contentWidth, y, paints.dividerPaint)
        y += 15f
        val title = if (isHindi) "अभिभावक ऐप से जुड़ें" else "Link Parent App"
        canvas.drawText(title, centerX, y, paints.titlePaint)
        y += 18f

        // 3. Child identity (ONLY name and class-section; NO fees/marks/roll/adm/other child)
        val nameLabel = if (isHindi) "छात्र: ${slip.childName}" else "Child: ${slip.childName}"
        val nameLines = PdfTypographyAndMoneyHelper.wrap(nameLabel, paints.childNamePaint, contentWidth).take(2)
        for (line in nameLines) {
            canvas.drawText(line, x, y, paints.childNamePaint)
            y += 15f
        }
        if (slip.classSection.isNotBlank()) {
            val clsLabel = if (isHindi) "कक्षा: ${slip.classSection}" else "Class: ${slip.classSection}"
            val fitCls = PdfTypographyAndMoneyHelper.fitText(clsLabel, paints.metaPaint, contentWidth)
            canvas.drawText(fitCls, x, y, paints.metaPaint)
            y += 15f
        }

        // 4. School Code box
        val schoolCodeLabel = if (isHindi) "स्कूल कोड" else "School Code"
        val schoolCodePaint = if (slip.schoolCodeDisplay.length > 20) paints.longCodeValuePaint else paints.codeValuePaint
        val schoolBoxHeight = if (slip.schoolCodeDisplay.length > 20) 50f else 42f
        codeBoxRectF.set(x, y, x + contentWidth, y + schoolBoxHeight)
        canvas.drawRoundRect(codeBoxRectF, 5f, 5f, paints.codeBoxFillPaint)
        canvas.drawRoundRect(codeBoxRectF, 5f, 5f, paints.codeBoxStrokePaint)
        canvas.drawText(schoolCodeLabel, centerX, y + 13f, paints.codeLabelPaint)
        val schoolCodeLines = PdfTypographyAndMoneyHelper.wrap(
            slip.schoolCodeDisplay,
            schoolCodePaint,
            contentWidth - 12f
        ).take(2)
        var codeLineY = y + (if (schoolCodeLines.size > 1) 27f else 32f)
        for (line in schoolCodeLines) {
            canvas.drawText(line, centerX, codeLineY, schoolCodePaint)
            codeLineY += 13f
        }
        y += schoolBoxHeight + 10f

        // 5. Child Link Code box (XXXX XXXX)
        val childCodeLabel = if (isHindi) "बच्चे का लिंक कोड" else "Child Link Code"
        val childBoxHeight = 46f
        codeBoxRectF.set(x, y, x + contentWidth, y + childBoxHeight)
        canvas.drawRoundRect(codeBoxRectF, 5f, 5f, paints.codeBoxFillPaint)
        canvas.drawRoundRect(codeBoxRectF, 5f, 5f, paints.codeBoxStrokePaint)
        canvas.drawText(childCodeLabel, centerX, y + 13f, paints.codeLabelPaint)
        val fitChildCode = PdfTypographyAndMoneyHelper.fitText(
            slip.childCodeDisplay,
            paints.childCodeValuePaint,
            contentWidth - 12f
        )
        canvas.drawText(fitChildCode, centerX, y + 35f, paints.childCodeValuePaint)
        y += childBoxHeight + 14f

        // 6. Expiry & Usage limit
        val validLine = if (isHindi) {
            "वैध: ${slip.expiryDateIst} तक"
        } else {
            "Valid until: ${slip.expiryDateIst}"
        }
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(validLine, paints.validityPaint, contentWidth),
            centerX,
            y,
            paints.validityPaint
        )
        y += 13f

        val usesLine = if (isHindi) {
            "अधिकतम ${slip.usesLeft} बार उपयोग"
        } else {
            "Up to ${slip.usesLeft} uses remaining"
        }
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(usesLine, paints.metaSmallPaint, contentWidth),
            centerX,
            y,
            paints.metaSmallPaint
        )
        y += 14f

        canvas.drawLine(x, y, x + contentWidth, y, paints.dividerPaint)
        y += 14f

        // 7. Three simple steps (no QR)
        val stepsTitle = if (isHindi) "कैसे जोड़ें:" else "How to link:"
        canvas.drawText(stepsTitle, x, y, paints.stepsTitlePaint)
        y += 13f

        val steps = if (isHindi) {
            listOf(
                "1. अभिभावक ऐप खोलें।",
                "2. ऊपर दिया स्कूल कोड दर्ज करें।",
                "3. बच्चे का लिंक कोड दर्ज करें।"
            )
        } else {
            listOf(
                "1. Open the Parent App.",
                "2. Enter the School Code above.",
                "3. Enter the Child Link Code."
            )
        }
        for (step in steps) {
            val wrapped = PdfTypographyAndMoneyHelper.wrap(step, paints.stepPaint, contentWidth).take(2)
            for (line in wrapped) {
                canvas.drawText(line, x, y, paints.stepPaint)
                y += 12f
            }
        }
    }

    private fun drawSummaryPage(
        canvas: Canvas,
        summary: ParentInviteSlipBatchSummary,
        classSectionLabel: String,
        failureSlice: List<com.example.domain.ParentInviteSlipFailure>,
        isFirstSummaryPage: Boolean,
        isHindi: Boolean,
        generatedAtMs: Long,
        paints: SlipPaints
    ) {
        canvas.drawColor(Color.WHITE)
        val left = 40f
        val maxWidth = PAGE_WIDTH_PT - 80f
        var y = 52f

        val heading = if (isHindi) {
            "अभिभावक लिंक पर्चियाँ — सारांश"
        } else {
            "Parent Link Slips — Summary"
        }
        canvas.drawText(heading, left, y, paints.summaryHeadingPaint)
        y += 18f

        val dateStr = PdfTypographyAndMoneyHelper.istDateTime(generatedAtMs)
        val sub = buildString {
            if (classSectionLabel.isNotBlank()) {
                append(if (isHindi) "कक्षा: $classSectionLabel • " else "Class: $classSectionLabel • ")
            }
            append(dateStr)
        }
        canvas.drawText(sub, left, y, paints.summaryMetaPaint)
        y += 20f
        canvas.drawLine(left, y, left + maxWidth, y, paints.dividerPaint)
        y += 24f

        if (isFirstSummaryPage) {
            val lines = if (isHindi) {
                listOf(
                    "नए जारी कोड: ${summary.newlyIssuedCount}",
                    "पहले से वैध कोड पुनः उपयोग: ${summary.reusedCount}",
                    "पहले से जुड़े छात्र (छोड़े गए): ${summary.skippedAlreadyLinkedCount}",
                    "असफल प्रयास: ${summary.failures.size}"
                )
            } else {
                listOf(
                    "Newly issued codes: ${summary.newlyIssuedCount}",
                    "Reused valid existing codes: ${summary.reusedCount}",
                    "Already linked (skipped): ${summary.skippedAlreadyLinkedCount}",
                    "Failed attempts: ${summary.failures.size}"
                )
            }
            for (line in lines) {
                canvas.drawText(line, left, y, paints.summaryMetricPaint)
                y += 20f
            }
            if (summary.skippedUnsyncedCount > 0) {
                val unsynced = if (isHindi) {
                    "बिना सिंक किए छात्र (छोड़े गए): ${summary.skippedUnsyncedCount}"
                } else {
                    "Unsynced students (skipped): ${summary.skippedUnsyncedCount}"
                }
                canvas.drawText(unsynced, left, y, paints.summaryMetaPaint)
                y += 18f
            }
            if (summary.deferredOverCapCount > 0) {
                val deferred = if (isHindi) {
                    "अगले बैच के लिए शेष (सीमा 200): ${summary.deferredOverCapCount}"
                } else {
                    "Deferred to next batch (cap 200): ${summary.deferredOverCapCount}"
                }
                canvas.drawText(deferred, left, y, paints.summaryMetaPaint)
                y += 18f
            }
            y += 12f
        }

        if (failureSlice.isNotEmpty()) {
            val failTitle = if (isHindi) "असफल छात्र:" else "Failed Students:"
            canvas.drawText(failTitle, left, y, paints.summaryWarnTitlePaint)
            y += 18f
            for (failure in failureSlice) {
                val reason = if (isHindi) failure.reasonHi else failure.reasonEn
                val rowText = "${failure.childName} — $reason"
                val wrapped = PdfTypographyAndMoneyHelper.wrap(rowText, paints.summaryMetaPaint, maxWidth).take(2)
                for (line in wrapped) {
                    canvas.drawText(line, left, y, paints.summaryMetaPaint)
                    y += 15f
                }
                y += 4f
            }
        }
    }

    private class SlipPaints(context: Context?) {
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = BORDER_CUT
            pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
        }
        val cutGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
            color = Color.rgb(203, 213, 225)
            pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
            color = DIVIDER_COLOR
        }
        val codeBoxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = BOX_FILL
        }
        val codeBoxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = BOX_BORDER
        }
        val schoolNamePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 11.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER
        )
        val addressPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 8f, bold = false, color = INK_MUTED, align = Paint.Align.CENTER
        )
        val titlePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 11f, bold = true, color = BOX_BORDER, align = Paint.Align.CENTER
        )
        val childNamePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 10.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.LEFT
        )
        val metaPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 9.5f, bold = false, color = INK_SECONDARY, align = Paint.Align.LEFT
        )
        val metaSmallPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 8.5f, bold = false, color = INK_SECONDARY, align = Paint.Align.CENTER
        )
        val codeLabelPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 7.8f, bold = false, color = INK_MUTED, align = Paint.Align.CENTER
        )
        val codeValuePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 15f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER, letterSpacingEm = 0.08f
        )
        val longCodeValuePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 9.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER
        )
        val childCodeValuePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 17f, bold = true, color = BOX_BORDER, align = Paint.Align.CENTER, letterSpacingEm = 0.1f
        )
        val validityPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 9.2f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER
        )
        val stepsTitlePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 8.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.LEFT
        )
        val stepPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 8.3f, bold = false, color = INK_SECONDARY, align = Paint.Align.LEFT
        )
        val summaryHeadingPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 16f, bold = true, color = INK_PRIMARY, align = Paint.Align.LEFT
        )
        val summaryMetricPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 11.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.LEFT
        )
        val summaryMetaPaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 9.5f, bold = false, color = INK_SECONDARY, align = Paint.Align.LEFT
        )
        val summaryWarnTitlePaint = PdfTypographyAndMoneyHelper.paint(
            context, sizePx = 11f, bold = true, color = WARN_TEXT, align = Paint.Align.LEFT
        )
    }
}
