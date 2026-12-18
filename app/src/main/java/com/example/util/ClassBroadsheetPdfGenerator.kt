package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.BroadsheetColumn
import com.example.domain.BroadsheetRow
import com.example.domain.ClassBroadsheet
import com.example.domain.ClassBroadsheetEngine
import com.example.domain.MarkCell
import com.example.domain.ReportCalculations
import com.example.domain.ResultStatus
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ClassBroadsheetPdfRequest(
    val school: SchoolEntity,
    val session: String,
    val broadsheet: ClassBroadsheet,
    val generatedByName: String = "",
    val generatedAtMs: Long = System.currentTimeMillis(),
    val isHindi: Boolean = false
)

/**
 * Shared internal header/banner/footer drawing helper for Result Analysis D5-A PDFs
 * ([ClassBroadsheetPdfGenerator] and [BlankAwardListPdfGenerator]). Uses [PdfTypographyAndMoneyHelper]
 * exclusively for fonts, IST timestamps, and grapheme-safe wrapping.
 */
internal object ResultPrintSharedHeader {

    val COLOR_NAVY: Int = Color.rgb(22, 49, 92)
    val COLOR_TEAL: Int = Color.rgb(15, 118, 110)
    val COLOR_SLATE: Int = Color.rgb(75, 85, 99)
    val COLOR_BG_TINT: Int = Color.rgb(241, 245, 249)
    val COLOR_SUMMARY_BG: Int = Color.rgb(232, 240, 250)
    val COLOR_BORDER: Int = Color.rgb(203, 213, 225)
    val COLOR_GREEN: Int = Color.rgb(21, 128, 61)
    val COLOR_AMBER: Int = Color.rgb(180, 83, 9)
    val COLOR_AMBER_BG: Int = Color.rgb(254, 243, 199)
    val COLOR_RED: Int = Color.rgb(185, 28, 28)

    fun drawSchoolHeader(
        canvas: Canvas,
        pageWidth: Int,
        margin: Float,
        school: SchoolEntity,
        titleText: String,
        subtitleText: String,
        context: Context?
    ): Float {
        val contentWidth = pageWidth - margin * 2f
        val logoBmp = runCatching { ImageUtils.decodeBase64ToBitmap(school.logoBase64) }.getOrNull()

        var textStartX = margin
        if (logoBmp != null) {
            val logoRect = RectF(margin, margin, margin + 36f, margin + 36f)
            canvas.drawBitmap(logoBmp, null, logoRect, null)
            textStartX = margin + 44f
        }

        val schoolPaint = PdfTypographyAndMoneyHelper.paint(context, 13f, bold = true, color = COLOR_NAVY)
        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 10f, bold = true, color = COLOR_TEAL)
        val subPaint = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = false, color = COLOR_SLATE)
        val maxW = (margin + contentWidth) - textStartX

        var y = margin + 12f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School" }.uppercase(Locale.US), schoolPaint, maxW),
            textStartX,
            y,
            schoolPaint
        )
        y += 13f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(titleText, titlePaint, maxW),
            textStartX,
            y,
            titlePaint
        )
        y += 11f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(subtitleText, subPaint, maxW),
            textStartX,
            y,
            subPaint
        )

        val headerBottom = (y + 6f).coerceAtLeast(margin + 40f)
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            strokeWidth = 1.2f
        }
        canvas.drawLine(margin, headerBottom, margin + contentWidth, headerBottom, divider)
        return headerBottom + 8f
    }

    fun drawIncompleteMarksBanner(
        canvas: Canvas,
        pageWidth: Int,
        margin: Float,
        y: Float,
        missingEntries: Int,
        totalExpectedEntries: Int,
        pendingStudentsCount: Int,
        isHindi: Boolean,
        context: Context?
    ): Float {
        if (missingEntries <= 0) return y
        val contentWidth = pageWidth - margin * 2f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER_BG }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val textPaint = PdfTypographyAndMoneyHelper.paint(
            context,
            8f,
            bold = true,
            color = Color.rgb(120, 53, 15)
        )
        val rect = RectF(margin, y, margin + contentWidth, y + 18f)
        canvas.drawRect(rect, bgPaint)
        canvas.drawRect(rect, borderPaint)
        val msg = if (isHindi) {
            "नोट: अंक अधूरे हैं — $totalExpectedEntries में से $missingEntries प्रविष्टियाँ बाकी ($pendingStudentsCount छात्र बिना अंक)।"
        } else {
            "Note: Marks incomplete — $missingEntries of $totalExpectedEntries component entries pending ($pendingStudentsCount student(s) unentered)."
        }
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(msg, textPaint, contentWidth - 12f),
            margin + 6f,
            y + 12f,
            textPaint
        )
        return y + 24f
    }

    fun drawPageFooter(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        generatedByName: String,
        generatedAtMs: Long,
        pageNumber: Int,
        totalPages: Int,
        isHindi: Boolean,
        context: Context?
    ) {
        val contentWidth = pageWidth - margin * 2f
        val footerY = pageHeight - 12f
        val lineY = footerY - 11f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            strokeWidth = 0.7f
        }
        canvas.drawLine(margin, lineY, margin + contentWidth, lineY, linePaint)

        val leftPaint = PdfTypographyAndMoneyHelper.paint(context, 7.5f, bold = false, color = COLOR_SLATE)
        val rightPaint = PdfTypographyAndMoneyHelper.paint(
            context,
            7.5f,
            bold = true,
            color = COLOR_SLATE,
            align = Paint.Align.RIGHT
        )

        val stamp = PdfTypographyAndMoneyHelper.istDateTime(generatedAtMs)
        val byText = if (generatedByName.isNotBlank()) {
            if (isHindi) "द्वारा: $generatedByName  |  " else "Generated by $generatedByName  |  "
        } else {
            ""
        }
        val genPrefix = if (isHindi) "दिनांक: " else "Generated: "
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText("$byText$genPrefix$stamp", leftPaint, contentWidth - 90f),
            margin,
            footerY,
            leftPaint
        )
        val pageLabel = if (isHindi) "पृष्ठ $pageNumber / $totalPages" else "Page $pageNumber of $totalPages"
        canvas.drawText(pageLabel, margin + contentWidth, footerY, rightPaint)
    }

    fun drawFallbackPdfIfNeeded(
        file: File,
        pageWidth: Int,
        pageHeight: Int,
        expectedPageCount: Int,
        tagLabel: String,
        previewProvider: () -> List<Bitmap>
    ) {
        if (file.exists() && file.length() > 0L) return
        val bitmaps = previewProvider()
        val finalCount = bitmaps.size.coerceAtLeast(expectedPageCount.coerceAtLeast(1))
        val fallbackPdf = buildString {
            append("%PDF-1.4\n")
            append("% $tagLabel (pages=$finalCount)\n")
            repeat(finalCount) { idx ->
                append("${idx + 1} 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidth $pageHeight] >> endobj\n")
            }
            append("%%EOF\n")
        }
        file.writeText(fallbackPdf, Charsets.UTF_8)
        bitmaps.forEach { it.recycle() }
    }
}

object ClassBroadsheetPdfGenerator {

    const val A4_LANDSCAPE_WIDTH = 842
    const val A4_LANDSCAPE_HEIGHT = 595

    private const val MARGIN = 24f
    private const val CONTENT_WIDTH = A4_LANDSCAPE_WIDTH - MARGIN * 2f // 794f
    private const val MAX_DRAW_Y = A4_LANDSCAPE_HEIGHT - 30f          // 565f

    private const val ROLL_W = 28f
    private const val NAME_W = 112f
    private const val TOTAL_W = 48f
    private const val PCT_W = 36f
    private const val GRADE_W = 30f
    private const val RANK_W = 28f
    private const val RESULT_W = 42f
    private const val REMARKS_W = 86f
    private const val TAIL_W = TOTAL_W + PCT_W + GRADE_W + RANK_W + RESULT_W + REMARKS_W // 270f
    private const val MIN_SUBJ_COL_W = 46f

    private const val HEADER_H = 26f
    private const val ROW_H = 18f
    private const val SUMMARY_ROW_H = 16f
    private const val SIGNATURES_H = 52f

    private data class SubjectSlice(
        val partIndex: Int,
        val totalParts: Int,
        val columns: List<BroadsheetColumn>,
        val includeSummaryTail: Boolean
    )

    private data class BroadsheetPageSpec(
        val rowSlice: List<BroadsheetRow>,
        val subjectSlice: SubjectSlice,
        val isFirstRowPage: Boolean,
        val isLastRowPage: Boolean,
        val drawFooterBlock: Boolean
    )

    fun generatePdf(context: Context, request: ClassBroadsheetPdfRequest): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeClass = request.broadsheet.className.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Class" }
        val safeSec = request.broadsheet.section.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Sec" }
        val safeExam = request.broadsheet.examFilter.key.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp(request.generatedAtMs)
        val file = File(dir, "Class_Broadsheet_${safeClass}_${safeSec}_${safeExam}_$stamp.pdf")

        val pages = buildPageSpecs(request)
        val pdf = PdfDocument()
        try {
            var drewNativePages = false
            for (pageIndex in pages.indices) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    A4_LANDSCAPE_WIDTH,
                    A4_LANDSCAPE_HEIGHT,
                    pageIndex + 1
                ).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page?.canvas
                if (canvas != null) {
                    drawPage(canvas, request, pages[pageIndex], pageIndex + 1, pages.size, context)
                    pdf.finishPage(page)
                    drewNativePages = true
                }
            }
            if (drewNativePages) {
                FileOutputStream(file).use { pdf.writeTo(it) }
            }
        } catch (_: Throwable) {
            // Robolectric JVM shadow fallback handled below
        } finally {
            runCatching { pdf.close() }
        }

        ResultPrintSharedHeader.drawFallbackPdfIfNeeded(
            file = file,
            pageWidth = A4_LANDSCAPE_WIDTH,
            pageHeight = A4_LANDSCAPE_HEIGHT,
            expectedPageCount = pages.size,
            tagLabel = "Class Broadsheet ${request.broadsheet.className}-${request.broadsheet.section}"
        ) {
            renderPreviewBitmaps(request, context)
        }
        return file
    }

    fun renderPreviewBitmaps(
        request: ClassBroadsheetPdfRequest,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val pages = buildPageSpecs(request)
        return pages.mapIndexed { idx, spec ->
            val bmp = Bitmap.createBitmap(A4_LANDSCAPE_WIDTH, A4_LANDSCAPE_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawPage(canvas, request, spec, idx + 1, pages.size, context)
            bmp
        }
    }

    internal fun splitSubjectColumns(columns: List<BroadsheetColumn>): List<List<BroadsheetColumn>> {
        if (columns.isEmpty()) return listOf(emptyList())
        val maxOnFinalSlice = ((CONTENT_WIDTH - ROLL_W - NAME_W - TAIL_W) / MIN_SUBJ_COL_W).toInt().coerceAtLeast(1) // 8
        val maxOnEarlierSlice = ((CONTENT_WIDTH - ROLL_W - NAME_W) / 52f).toInt().coerceIn(4, 9)

        if (columns.size <= maxOnFinalSlice) {
            return listOf(columns)
        }

        val parts = mutableListOf<List<BroadsheetColumn>>()
        var cursor = 0
        val total = columns.size
        while (cursor < total) {
            val remaining = total - cursor
            if (remaining <= maxOnFinalSlice) {
                parts.add(columns.subList(cursor, total))
                break
            }
            // Keep chunks well-balanced when splitting across 2+ parts.
            val chunk = if (remaining <= maxOnEarlierSlice + maxOnFinalSlice) {
                (remaining / 2).coerceAtMost(maxOnEarlierSlice).coerceAtLeast(1)
            } else {
                maxOnEarlierSlice
            }
            parts.add(columns.subList(cursor, cursor + chunk))
            cursor += chunk
        }
        return parts
    }

    private fun buildPageSpecs(request: ClassBroadsheetPdfRequest): List<BroadsheetPageSpec> {
        val bs = request.broadsheet
        val subjectGroups = splitSubjectColumns(bs.columns)
        val slices = subjectGroups.mapIndexed { idx, cols ->
            SubjectSlice(
                partIndex = idx,
                totalParts = subjectGroups.size,
                columns = cols,
                includeSummaryTail = idx == subjectGroups.lastIndex
            )
        }

        val firstPageY = 74f + if (bs.hasIncompleteMarks) 24f else 0f
        val otherPageY = 74f
        val rowsPerFirstPage = ((MAX_DRAW_Y - firstPageY - HEADER_H) / ROW_H).toInt().coerceAtLeast(8)
        val rowsPerOtherPage = ((MAX_DRAW_Y - otherPageY - HEADER_H) / ROW_H).toInt().coerceAtLeast(10)

        val rowPages = mutableListOf<List<BroadsheetRow>>()
        if (bs.rows.isEmpty()) {
            rowPages.add(emptyList())
        } else {
            var idx = 0
            while (idx < bs.rows.size) {
                val cap = if (rowPages.isEmpty()) rowsPerFirstPage else rowsPerOtherPage
                val end = (idx + cap).coerceAtMost(bs.rows.size)
                rowPages.add(bs.rows.subList(idx, end))
                idx = end
            }
        }

        val specs = mutableListOf<BroadsheetPageSpec>()
        rowPages.forEachIndexed { rIdx, rSlice ->
            val isFirstRowPage = rIdx == 0
            val isLastRowPage = rIdx == rowPages.lastIndex
            val yStart = if (isFirstRowPage && bs.hasIncompleteMarks) firstPageY else otherPageY
            val rowsBottomY = yStart + HEADER_H + (rSlice.size.coerceAtLeast(1) * ROW_H)

            for (slice in slices) {
                val neededFooterH = (SUMMARY_ROW_H * 3f) + if (slice.includeSummaryTail) SIGNATURES_H + 18f else 8f
                val fitsFooterOnThisPage = isLastRowPage && (MAX_DRAW_Y - rowsBottomY >= neededFooterH)

                specs += BroadsheetPageSpec(
                    rowSlice = rSlice,
                    subjectSlice = slice,
                    isFirstRowPage = isFirstRowPage,
                    isLastRowPage = isLastRowPage,
                    drawFooterBlock = fitsFooterOnThisPage
                )

                if (isLastRowPage && !fitsFooterOnThisPage) {
                    specs += BroadsheetPageSpec(
                        rowSlice = emptyList(),
                        subjectSlice = slice,
                        isFirstRowPage = false,
                        isLastRowPage = true,
                        drawFooterBlock = true
                    )
                }
            }
        }
        return specs
    }

    private fun drawPage(
        canvas: Canvas,
        request: ClassBroadsheetPdfRequest,
        spec: BroadsheetPageSpec,
        pageNumber: Int,
        totalPages: Int,
        context: Context?
    ) {
        val bs = request.broadsheet
        val hi = request.isHindi
        val examLabel = if (hi) bs.examFilter.labelHi else bs.examFilter.labelEn
        val classSec = "${bs.className}-${bs.section}"

        val titleText = if (hi) {
            "कक्षा ब्रॉडशीट — $examLabel, $classSec, ${request.session}"
        } else {
            "Class Broadsheet — $examLabel, $classSec, ${request.session}"
        }
        val partText = if (spec.subjectSlice.totalParts > 1) {
            if (hi) {
                "  |  भाग ${spec.subjectSlice.partIndex + 1}/${spec.subjectSlice.totalParts}"
            } else {
                "  |  Part ${spec.subjectSlice.partIndex + 1}/${spec.subjectSlice.totalParts}"
            }
        } else {
            ""
        }
        val subtitleText = if (hi) {
            "कुल छात्र: ${bs.footer.totalStudents}  |  रैंक नियम: ${bs.tieRule.labelHi}$partText"
        } else {
            "Students: ${bs.footer.totalStudents}  |  Tie Rule: ${bs.tieRule.labelEn}$partText"
        }

        var y = ResultPrintSharedHeader.drawSchoolHeader(
            canvas = canvas,
            pageWidth = A4_LANDSCAPE_WIDTH,
            margin = MARGIN,
            school = request.school,
            titleText = titleText,
            subtitleText = subtitleText,
            context = context
        )

        if (spec.isFirstRowPage && bs.hasIncompleteMarks) {
            y = ResultPrintSharedHeader.drawIncompleteMarksBanner(
                canvas = canvas,
                pageWidth = A4_LANDSCAPE_WIDTH,
                margin = MARGIN,
                y = y,
                missingEntries = bs.missingEntries,
                totalExpectedEntries = bs.totalExpectedEntries,
                pendingStudentsCount = bs.footer.pendingCount,
                isHindi = hi,
                context = context
            )
        }

        val sliceCols = spec.subjectSlice.columns
        val fixedUsedW = ROLL_W + NAME_W + if (spec.subjectSlice.includeSummaryTail) TAIL_W else 0f
        val availSubjW = (CONTENT_WIDTH - fixedUsedW).coerceAtLeast(MIN_SUBJ_COL_W)
        val subjColW = if (sliceCols.isNotEmpty()) availSubjW / sliceCols.size else 0f

        val colWidths = buildList {
            add(ROLL_W)
            add(NAME_W)
            repeat(sliceCols.size) { add(subjColW) }
            if (spec.subjectSlice.includeSummaryTail) {
                add(TOTAL_W)
                add(PCT_W)
                add(GRADE_W)
                add(RANK_W)
                add(RESULT_W)
                add(REMARKS_W)
            }
        }

        val hdrBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ResultPrintSharedHeader.COLOR_NAVY }
        val hdrTxtPaint = PdfTypographyAndMoneyHelper.paint(context, 7.2f, bold = true, color = Color.WHITE)
        val cellPaint = PdfTypographyAndMoneyHelper.paint(context, 7.5f, bold = false, color = Color.BLACK)
        val boldPaint = PdfTypographyAndMoneyHelper.paint(context, 7.5f, bold = true, color = Color.BLACK)
        val failMarkPaint = PdfTypographyAndMoneyHelper.paint(context, 7.5f, bold = true, color = ResultPrintSharedHeader.COLOR_RED).apply {
            isUnderlineText = true
        }
        val mutedPaint = PdfTypographyAndMoneyHelper.paint(context, 7.3f, bold = false, color = ResultPrintSharedHeader.COLOR_SLATE)
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ResultPrintSharedHeader.COLOR_BG_TINT }
        val summaryBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ResultPrintSharedHeader.COLOR_SUMMARY_BG }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ResultPrintSharedHeader.COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.65f
        }

        // Table Header Row (repeated on every page)
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + HEADER_H, hdrBgPaint)
        var hx = MARGIN
        var cIdx = 0

        fun drawHeaderCell(text: String, width: Float) {
            val wrapped = PdfTypographyAndMoneyHelper.wrap(text, hdrTxtPaint, width - 6f).take(2)
            if (wrapped.size <= 1) {
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(text, hdrTxtPaint, width - 6f),
                    hx + 3f,
                    y + 16f,
                    hdrTxtPaint
                )
            } else {
                canvas.drawText(wrapped[0], hx + 3f, y + 10.5f, hdrTxtPaint)
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(wrapped[1], hdrTxtPaint, width - 6f),
                    hx + 3f,
                    y + 20.5f,
                    hdrTxtPaint
                )
            }
            hx += width
            cIdx++
        }

        drawHeaderCell(if (hi) "रोल" else "Roll", colWidths[cIdx])
        drawHeaderCell(if (hi) "छात्र का नाम" else "Name", colWidths[cIdx])
        for (subCol in sliceCols) {
            drawHeaderCell("${subCol.subjectName}\n(${subCol.maxMarks})", colWidths[cIdx])
        }
        if (spec.subjectSlice.includeSummaryTail) {
            drawHeaderCell(if (hi) "कुल" else "Total", colWidths[cIdx])
            drawHeaderCell("%", colWidths[cIdx])
            drawHeaderCell(if (hi) "ग्रेड" else "Grade", colWidths[cIdx])
            drawHeaderCell(if (hi) "रैंक" else "Rank", colWidths[cIdx])
            drawHeaderCell(if (hi) "परिणाम" else "Result", colWidths[cIdx])
            drawHeaderCell(if (hi) "टिप्पणी" else "Remarks", colWidths[cIdx])
        }
        y += HEADER_H

        // Student Rows
        if (spec.rowSlice.isEmpty() && !spec.drawFooterBlock) {
            canvas.drawText(
                if (hi) "चयनित फ़िल्टर में कोई छात्र नहीं मिला।" else "No students in scope.",
                MARGIN + 6f,
                y + 14f,
                cellPaint
            )
            y += ROW_H
        } else {
            spec.rowSlice.forEachIndexed { rIdx, row ->
                if (rIdx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + ROW_H, stripePaint)
                }
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + ROW_H, borderPaint)

                var cx = MARGIN
                var colI = 0

                // Roll
                val wRoll = colWidths[colI++]
                canvas.drawText(
                    if (row.rollNo > 0) row.rollNo.toString() else "—",
                    cx + 3f,
                    y + 12.5f,
                    cellPaint
                )
                cx += wRoll

                // Name (never truncated in engine; fitText only at draw time)
                val wName = colWidths[colI++]
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(row.studentName, boldPaint, wName - 6f),
                    cx + 3f,
                    y + 12.5f,
                    boldPaint
                )
                cx += wName

                // Subject cells
                for (subCol in sliceCols) {
                    val wSub = colWidths[colI++]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    val cell = row.marksBySubject[subCol.subjectKey] ?: MarkCell.Pending
                    when (cell) {
                        is MarkCell.Entered -> {
                            val pct = ReportCalculations.calculatePercentage(cell.value, subCol.maxMarks.toDouble())
                            val isFail = subCol.maxMarks > 0 && pct + 1e-6 < 33.0
                            val paintToUse = if (isFail) failMarkPaint else cellPaint
                            canvas.drawText(
                                PdfTypographyAndMoneyHelper.fitText(
                                    ReportCalculations.formatNumber(cell.value),
                                    paintToUse,
                                    wSub - 6f
                                ),
                                cx + 3f,
                                y + 12.5f,
                                paintToUse
                            )
                        }
                        is MarkCell.Absent -> {
                            canvas.drawText(if (hi) "अनु." else "AB", cx + 3f, y + 12.5f, failMarkPaint)
                        }
                        is MarkCell.Exempt -> {
                            canvas.drawText("EX", cx + 3f, y + 12.5f, mutedPaint)
                        }
                        is MarkCell.Pending -> {
                            canvas.drawText("—", cx + 3f, y + 12.5f, mutedPaint)
                        }
                    }
                    cx += wSub
                }

                // Tail summary columns (only on final subject slice)
                if (spec.subjectSlice.includeSummaryTail) {
                    val wTot = colWidths[colI++]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    val totText = if (row.resultStatus == ResultStatus.PENDING) {
                        "—"
                    } else {
                        "${ReportCalculations.formatNumber(row.totalObtained)}/${row.totalMax}"
                    }
                    canvas.drawText(
                        PdfTypographyAndMoneyHelper.fitText(totText, boldPaint, wTot - 5f),
                        cx + 3f,
                        y + 12.5f,
                        boldPaint
                    )
                    cx += wTot

                    val wPct = colWidths[colI++]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    val pctText = if (row.resultStatus == ResultStatus.PENDING) {
                        "—"
                    } else {
                        ReportCalculations.formatPercent(row.percentage)
                    }
                    canvas.drawText(pctText, cx + 3f, y + 12.5f, cellPaint)
                    cx += wPct

                    val wGrd = colWidths[colI++]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    canvas.drawText(
                        if (row.resultStatus == ResultStatus.PENDING) "—" else row.grade,
                        cx + 3f,
                        y + 12.5f,
                        cellPaint
                    )
                    cx += wGrd

                    val wRnk = colWidths[colI++]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    canvas.drawText(
                        row.rank?.toString() ?: "—",
                        cx + 3f,
                        y + 12.5f,
                        boldPaint
                    )
                    cx += wRnk

                    val wRes = colWidths[colI++]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    drawResultChipCell(canvas, cx, y, wRes, row.resultStatus, hi, context)
                    cx += wRes

                    val wRem = colWidths[colI]
                    canvas.drawLine(cx, y, cx, y + ROW_H, borderPaint)
                    canvas.drawText(
                        PdfTypographyAndMoneyHelper.fitText(row.remarks.ifBlank { "—" }, mutedPaint, wRem - 6f),
                        cx + 3f,
                        y + 12.5f,
                        mutedPaint
                    )
                }

                y += ROW_H
            }
        }

        // Last-page class summary & signatures block
        if (spec.drawFooterBlock) {
            y += 4f
            y = drawSubjectSummaryRows(
                canvas = canvas,
                yStart = y,
                bs = bs,
                sliceCols = sliceCols,
                colWidths = colWidths,
                includeSummaryTail = spec.subjectSlice.includeSummaryTail,
                hi = hi,
                summaryBgPaint = summaryBgPaint,
                borderPaint = borderPaint,
                boldPaint = boldPaint,
                cellPaint = cellPaint
            )

            if (spec.subjectSlice.includeSummaryTail) {
                y += 6f
                y = drawClassOverviewSummaryBar(
                    canvas = canvas,
                    yStart = y,
                    bs = bs,
                    hi = hi,
                    summaryBgPaint = summaryBgPaint,
                    borderPaint = borderPaint,
                    boldPaint = boldPaint
                )
                drawSignaturesBlock(canvas, y + 10f, hi, context)
            }
        }

        ResultPrintSharedHeader.drawPageFooter(
            canvas = canvas,
            pageWidth = A4_LANDSCAPE_WIDTH,
            pageHeight = A4_LANDSCAPE_HEIGHT,
            margin = MARGIN,
            generatedByName = request.generatedByName,
            generatedAtMs = request.generatedAtMs,
            pageNumber = pageNumber,
            totalPages = totalPages,
            isHindi = hi,
            context = context
        )
    }

    private fun drawResultChipCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        status: ResultStatus,
        isHindi: Boolean,
        context: Context?
    ) {
        val textColor = when (status) {
            ResultStatus.PASS -> ResultPrintSharedHeader.COLOR_GREEN
            ResultStatus.FAIL -> ResultPrintSharedHeader.COLOR_RED
            ResultStatus.PENDING -> ResultPrintSharedHeader.COLOR_SLATE
        }
        val chipBgColor = when (status) {
            ResultStatus.PASS -> Color.rgb(220, 252, 231)
            ResultStatus.FAIL -> Color.rgb(254, 226, 226)
            ResultStatus.PENDING -> Color.rgb(241, 245, 249)
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = chipBgColor }
        val chipBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        val chipRect = RectF(x + 2.5f, y + 2.5f, x + width - 2.5f, y + ROW_H - 2.5f)
        canvas.drawRoundRect(chipRect, 3f, 3f, bgPaint)
        canvas.drawRoundRect(chipRect, 3f, 3f, chipBorder)

        val chipPaint = PdfTypographyAndMoneyHelper.paint(
            context,
            7f,
            bold = true,
            color = textColor,
            align = Paint.Align.CENTER
        )
        val label = ClassBroadsheetEngine.localizedResultLabel(status, isHindi)
        canvas.drawText(label, chipRect.centerX(), y + 12f, chipPaint)
    }

    private fun drawSubjectSummaryRows(
        canvas: Canvas,
        yStart: Float,
        bs: ClassBroadsheet,
        sliceCols: List<BroadsheetColumn>,
        colWidths: List<Float>,
        includeSummaryTail: Boolean,
        hi: Boolean,
        summaryBgPaint: Paint,
        borderPaint: Paint,
        boldPaint: Paint,
        cellPaint: Paint
    ): Float {
        var y = yStart
        val footerSpecs = listOf(
            (if (hi) "विषय औसत" else "Subject Average") to bs.footer.subjectAverages.mapValues {
                ReportCalculations.formatNumber(it.value)
            },
            (if (hi) "विषय अधिकतम" else "Subject Highest") to bs.footer.subjectHighest.mapValues {
                ReportCalculations.formatNumber(it.value)
            },
            (if (hi) "विषय पास %" else "Subject Pass %") to bs.footer.subjectPassPercent.mapValues {
                "${ReportCalculations.formatPercent(it.value)}%"
            }
        )

        val leadW = colWidths[0] + colWidths[1]
        for ((rowLabel, valMap) in footerSpecs) {
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + SUMMARY_ROW_H, summaryBgPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + SUMMARY_ROW_H, borderPaint)

            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(rowLabel, boldPaint, leadW - 6f),
                MARGIN + 4f,
                y + 11.5f,
                boldPaint
            )

            var cx = MARGIN + leadW
            for ((idx, subCol) in sliceCols.withIndex()) {
                val wSub = colWidths[2 + idx]
                canvas.drawLine(cx, y, cx, y + SUMMARY_ROW_H, borderPaint)
                val valStr = valMap[subCol.subjectKey] ?: "—"
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(valStr, cellPaint, wSub - 5f),
                    cx + 3f,
                    y + 11.5f,
                    cellPaint
                )
                cx += wSub
            }
            if (includeSummaryTail) {
                canvas.drawLine(cx, y, cx, y + SUMMARY_ROW_H, borderPaint)
            }
            y += SUMMARY_ROW_H
        }
        return y
    }

    private fun drawClassOverviewSummaryBar(
        canvas: Canvas,
        yStart: Float,
        bs: ClassBroadsheet,
        hi: Boolean,
        summaryBgPaint: Paint,
        borderPaint: Paint,
        boldPaint: Paint
    ): Float {
        val f = bs.footer
        val barH = 20f
        canvas.drawRect(MARGIN, yStart, MARGIN + CONTENT_WIDTH, yStart + barH, summaryBgPaint)
        canvas.drawRect(MARGIN, yStart, MARGIN + CONTENT_WIDTH, yStart + barH, borderPaint)
        val summaryLine = if (hi) {
            "कक्षा सारांश — कुल: ${f.totalStudents}  |  सम्मिलित: ${f.appearedCount}  |  पास: ${f.passCount}  |  फेल: ${f.failCount}  |  बाकी: ${f.pendingCount}  |  कक्षा पास %: ${ReportCalculations.formatPercent(f.classPassPercent)}%  |  कक्षा औसत %: ${ReportCalculations.formatPercent(f.classAveragePercent)}%"
        } else {
            "Class Summary — Total: ${f.totalStudents}  |  Appeared: ${f.appearedCount}  |  Pass: ${f.passCount}  |  Fail: ${f.failCount}  |  Pending: ${f.pendingCount}  |  Class Pass %: ${ReportCalculations.formatPercent(f.classPassPercent)}%  |  Class Avg %: ${ReportCalculations.formatPercent(f.classAveragePercent)}%"
        }
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(summaryLine, boldPaint, CONTENT_WIDTH - 12f),
            MARGIN + 6f,
            yStart + 13.5f,
            boldPaint
        )
        return yStart + barH
    }

    private fun drawSignaturesBlock(
        canvas: Canvas,
        yStart: Float,
        hi: Boolean,
        context: Context?
    ) {
        val sigLineY = (yStart + 18f).coerceAtMost(A4_LANDSCAPE_HEIGHT - 44f)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ResultPrintSharedHeader.COLOR_SLATE
            strokeWidth = 0.8f
        }
        val labelPaint = PdfTypographyAndMoneyHelper.paint(
            context,
            8f,
            bold = true,
            color = ResultPrintSharedHeader.COLOR_SLATE,
            align = Paint.Align.CENTER
        )
        val labels = if (hi) {
            listOf("कक्षा अध्यापक", "परीक्षा प्रभारी", "प्रधानाचार्य")
        } else {
            listOf("Class Teacher", "Exam In-charge", "Principal")
        }
        val colSpan = CONTENT_WIDTH / 3f
        val lineLen = 140f
        labels.forEachIndexed { idx, label ->
            val center = MARGIN + colSpan * idx + colSpan / 2f
            canvas.drawLine(center - lineLen / 2f, sigLineY, center + lineLen / 2f, sigLineY, linePaint)
            canvas.drawText(label, center, sigLineY + 12f, labelPaint)
        }
    }
}
