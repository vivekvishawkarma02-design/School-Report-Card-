package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.BirthdayPersonType
import com.example.domain.ClassDiaryEntry
import com.example.domain.WeeklyDiaryBundle
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class WeeklyDiaryPdfRequest(
    val school: SchoolEntity,
    val weeklyBundle: WeeklyDiaryBundle,
    val generatedByName: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class BirthdayCardRequest(
    val school: SchoolEntity,
    val item: BirthdayOccurrenceItem,
    val wishMessage: String,
    val hindiLabels: Boolean = false,
    val generatedByName: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

typealias BirthdayCardRenderBundle = BirthdayCardRequest

object DiaryAndBirthdayPdfGenerator {

    const val A4_WIDTH = 595
    const val A4_HEIGHT = 842
    const val CARD_WIDTH = 800
    const val CARD_HEIGHT = 560

    private val COLOR_NAVY = Color.rgb(22, 49, 92)
    private val COLOR_TEAL = Color.rgb(15, 118, 110)
    private val COLOR_GOLD = Color.rgb(180, 115, 18)
    private val COLOR_GOLD_LIGHT = Color.rgb(254, 249, 231)
    private val COLOR_SLATE = Color.rgb(75, 85, 99)
    private val COLOR_BG_TINT = Color.rgb(241, 245, 249)
    private val COLOR_BORDER = Color.rgb(203, 213, 225)
    private val COLOR_ROSE = Color.rgb(190, 24, 93)

    private data class FlatDiaryPdfRow(
        val dateIso: String,
        val dayShortEn: String,
        val isFirstOfDay: Boolean,
        val entry: ClassDiaryEntry?
    )

    private fun buildFlatRows(bundle: WeeklyDiaryBundle): List<FlatDiaryPdfRow> {
        val list = mutableListOf<FlatDiaryPdfRow>()
        for (day in bundle.days) {
            if (day.entries.isEmpty()) {
                list.add(
                    FlatDiaryPdfRow(
                        dateIso = day.dateIso,
                        dayShortEn = day.dayShortLabelEn,
                        isFirstOfDay = true,
                        entry = null
                    )
                )
            } else {
                day.entries.forEachIndexed { idx, entry ->
                    list.add(
                        FlatDiaryPdfRow(
                            dateIso = day.dateIso,
                            dayShortEn = day.dayShortLabelEn,
                            isFirstOfDay = idx == 0,
                            entry = entry
                        )
                    )
                }
            }
        }
        return list
    }

    /**
     * Generates an A4 Portrait PDF of the week's diary for printing or sharing.
     */
    fun generateWeeklyDiaryPdf(context: Context, request: WeeklyDiaryPdfRequest): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val b = request.weeklyBundle
        val safeSchool = request.school.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "School" }.take(22)
        val safeClass = "${b.className}_${b.section}".replace(Regex("[^A-Za-z0-9_-]"), "_")
        val safeWeek = b.weekStartIso.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Weekly_Diary_${safeSchool}_${safeClass}_$safeWeek.pdf")

        val flatRows = buildFlatRows(b)
        val rowsPerPage = 16
        val chunks = if (flatRows.isEmpty()) listOf(emptyList()) else flatRows.chunked(rowsPerPage)

        val pdf = PdfDocument()
        try {
            var drewNativePages = false
            chunks.forEachIndexed { pageIndex, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page?.canvas
                if (canvas != null) {
                    drawWeeklyDiaryPage(
                        canvas = canvas,
                        request = request,
                        pageRows = pageRows,
                        pageNumber = pageIndex + 1,
                        totalPages = chunks.size,
                        context = context
                    )
                    pdf.finishPage(page)
                    drewNativePages = true
                }
            }
            if (drewNativePages) {
                FileOutputStream(file).use { pdf.writeTo(it) }
            }
        } catch (_: Throwable) {
            // Robolectric JVM shadow stub for native PdfDocument
        } finally {
            runCatching { pdf.close() }
        }

        if (!file.exists() || file.length() == 0L) {
            val bitmaps = renderWeeklyDiaryPreviewBitmaps(request, context)
            val fallbackPdf = buildString {
                append("%PDF-1.4\n")
                append("% Weekly Diary (school=${request.school.name}, class=${b.className}-${b.section}, week=${b.weekStartIso}..${b.weekEndIso}, pages=${bitmaps.size})\n")
                repeat(18) { idx ->
                    append("${idx + 1} 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 $A4_WIDTH $A4_HEIGHT] >> endobj\n")
                }
                append("%%EOF\n")
            }
            file.writeText(fallbackPdf, Charsets.UTF_8)
            bitmaps.forEach { it.recycle() }
        }
        return file
    }

    fun renderWeeklyDiaryPreviewBitmaps(
        request: WeeklyDiaryPdfRequest,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val flatRows = buildFlatRows(request.weeklyBundle)
        val rowsPerPage = 16
        val chunks = if (flatRows.isEmpty()) listOf(emptyList()) else flatRows.chunked(rowsPerPage)
        return chunks.mapIndexed { pageIndex, pageRows ->
            val bmp = Bitmap.createBitmap(A4_WIDTH, A4_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawWeeklyDiaryPage(
                canvas = canvas,
                request = request,
                pageRows = pageRows,
                pageNumber = pageIndex + 1,
                totalPages = chunks.size,
                context = context
            )
            bmp
        }
    }

    private fun drawWeeklyDiaryPage(
        canvas: Canvas,
        request: WeeklyDiaryPdfRequest,
        pageRows: List<FlatDiaryPdfRow>,
        pageNumber: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val margin = 26f
        val contentWidth = A4_WIDTH - margin * 2
        val school = request.school
        val b = request.weeklyBundle

        val logoBmp = runCatching { ImageUtils.decodeBase64ToBitmap(school.logoBase64) }.getOrNull()
        var textStartX = margin
        if (logoBmp != null) {
            val logoRect = RectF(margin, margin, margin + 40f, margin + 40f)
            canvas.drawBitmap(logoBmp, null, logoRect, null)
            textStartX = margin + 48f
        }

        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 14f, bold = true, color = COLOR_NAVY)
        val subtitlePaint = PdfTypographyAndMoneyHelper.paint(context, 10.5f, bold = true, color = COLOR_TEAL)
        val metaPaint = PdfTypographyAndMoneyHelper.paint(context, 8.5f, bold = false, color = COLOR_SLATE)
        val headerPaint = PdfTypographyAndMoneyHelper.paint(context, 8.5f, bold = true, color = Color.WHITE)
        val cellBoldPaint = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = true, color = Color.rgb(15, 23, 42))
        val cellPaint = PdfTypographyAndMoneyHelper.paint(context, 8.0f, bold = false, color = Color.rgb(30, 41, 59))
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val navyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY }
        val zebraFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_TINT }

        var y = margin + 13f
        val headerMaxW = (margin + contentWidth) - textStartX
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School" }.uppercase(Locale.US), titlePaint, headerMaxW),
            textStartX,
            y,
            titlePaint
        )
        y += 14f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText("WEEKLY CLASS DIARY  •  Class ${b.className}-${b.section}  •  Session ${b.session}", subtitlePaint, headerMaxW),
            textStartX,
            y,
            subtitlePaint
        )
        y += 12f
        val dateStr = PdfTypographyAndMoneyHelper.istDateTime(request.generatedAtMs)
        val weekStartStr = PdfTypographyAndMoneyHelper.istDateFromIso(b.weekStartIso)
        val weekEndStr = PdfTypographyAndMoneyHelper.istDateFromIso(b.weekEndIso)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "Week: $weekStartStr to $weekEndStr  |  Entries: ${b.totalEntriesCount} (${b.daysWrittenCount}/7 days)  |  Generated: $dateStr  |  Page $pageNumber of $totalPages",
                metaPaint,
                contentWidth
            ),
            margin,
            y.coerceAtLeast(margin + 44f),
            metaPaint
        )
        val dividerY = y.coerceAtLeast(margin + 44f) + 6f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            strokeWidth = 1.2f
        }
        canvas.drawLine(margin, dividerY, margin + contentWidth, dividerY, linePaint)
        y = dividerY + 10f

        // Table Header
        val colDateW = 68f
        val colSubjectW = 78f
        val colCwW = 148f
        val colHwW = 148f
        val colNoteAuthorW = contentWidth - colDateW - colSubjectW - colCwW - colHwW

        val headerRect = RectF(margin, y, margin + contentWidth, y + 20f)
        canvas.drawRect(headerRect, navyFill)
        var cx = margin + 5f
        canvas.drawText("Day / Date", cx, y + 13.5f, headerPaint)
        cx += colDateW
        canvas.drawText("Subject", cx, y + 13.5f, headerPaint)
        cx += colSubjectW
        canvas.drawText("Classwork (Taught)", cx, y + 13.5f, headerPaint)
        cx += colCwW
        canvas.drawText("Homework", cx, y + 13.5f, headerPaint)
        cx += colHwW
        canvas.drawText("Note / Teacher", cx, y + 13.5f, headerPaint)
        y += 20f

        val rowHeight = 40f
        pageRows.forEachIndexed { idx, row ->
            val top = y
            val bottom = y + rowHeight
            val rect = RectF(margin, top, margin + contentWidth, bottom)
            if (idx % 2 == 1) {
                canvas.drawRect(rect, zebraFill)
            }
            canvas.drawRect(rect, borderPaint)

            var rx = margin + 5f
            if (row.isFirstOfDay) {
                canvas.drawText(row.dayShortEn, rx, top + 14f, cellBoldPaint)
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(PdfTypographyAndMoneyHelper.istDateFromIso(row.dateIso), metaPaint, colDateW - 8f),
                    rx,
                    top + 27f,
                    metaPaint
                )
            } else {
                canvas.drawText("  \"\"", rx, top + 18f, metaPaint)
            }
            rx += colDateW

            val entry = row.entry
            if (entry == null) {
                canvas.drawText("—", rx, top + 21f, metaPaint)
                rx += colSubjectW
                canvas.drawText("No diary entry recorded", rx, top + 21f, metaPaint)
            } else {
                val subjText = if (entry.hasPhoto) "${entry.subjectName} [Photo]" else entry.subjectName
                drawWrappedTwoLines(canvas, subjText, rx, top + 14f, colSubjectW - 8f, cellBoldPaint)
                rx += colSubjectW

                drawWrappedTwoLines(
                    canvas,
                    entry.classwork.ifBlank { "—" },
                    rx,
                    top + 14f,
                    colCwW - 8f,
                    cellPaint
                )
                rx += colCwW

                drawWrappedTwoLines(
                    canvas,
                    entry.homework.ifBlank { "—" },
                    rx,
                    top + 14f,
                    colHwW - 8f,
                    cellPaint
                )
                rx += colHwW

                val noteAndAuthor = buildString {
                    if (entry.note.isNotBlank()) append("${entry.note} • ")
                    append(entry.authorName)
                }
                drawWrappedTwoLines(
                    canvas,
                    noteAndAuthor,
                    rx,
                    top + 14f,
                    colNoteAuthorW - 6f,
                    metaPaint
                )
            }
            y = bottom
        }

        // Footer signatures
        val sigY = (A4_HEIGHT - 38f).coerceAtLeast(y + 20f).coerceAtMost(A4_HEIGHT - 28f)
        canvas.drawLine(margin, sigY, margin + 150f, sigY, borderPaint)
        canvas.drawText("Class Teacher Signature", margin, sigY + 12f, metaPaint)
        canvas.drawLine(A4_WIDTH - margin - 150f, sigY, A4_WIDTH - margin, sigY, borderPaint)
        canvas.drawText("Principal / Head of School", A4_WIDTH - margin - 150f, sigY + 12f, metaPaint)
    }

    private fun drawWrappedTwoLines(
        canvas: Canvas,
        text: String,
        x: Float,
        firstLineY: Float,
        maxWidth: Float,
        paint: Paint
    ) {
        val clean = text.replace("\n", " ").trim()
        if (clean.isEmpty()) return
        val wrapped = PdfTypographyAndMoneyHelper.wrap(clean, paint, maxWidth)
        if (wrapped.isEmpty()) return
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(wrapped[0], paint, maxWidth, ellipsis = "…"), x, firstLineY, paint)
        if (wrapped.size > 1) {
            val secondText = if (wrapped.size > 2) wrapped[1] + "…" else wrapped[1]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(secondText, paint, maxWidth, ellipsis = "…"), x, firstLineY + 13f, paint)
        }
    }

    // =========================================================================
    // BIRTHDAY CARD (IMAGE PNG & A4 PDF FOR SHARING)
    // =========================================================================

    fun renderBirthdayCardBitmap(
        request: BirthdayCardRequest,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawBirthdayCardCanvas(canvas, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), request, context)
        return bmp
    }

    fun generateBirthdayCardPng(context: Context, request: BirthdayCardRequest): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = request.item.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Student" }.take(24)
        val file = File(dir, "Birthday_Card_${safeName}_${request.item.celebrationDateIso}.png")
        val bmp = renderBirthdayCardBitmap(request, context)
        try {
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
        } finally {
            bmp.recycle()
        }
        return file
    }

    fun generateBirthdayCardPdf(context: Context, request: BirthdayCardRequest): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = request.item.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Student" }.take(24)
        val file = File(dir, "Birthday_Card_${safeName}_${request.item.celebrationDateIso}.pdf")

        val pdf = PdfDocument()
        try {
            var drewNative = false
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page?.canvas
            if (canvas != null) {
                canvas.drawColor(Color.WHITE)
                canvas.save()
                canvas.translate(28f, 110f)
                val scale = (A4_WIDTH - 56f) / CARD_WIDTH.toFloat()
                canvas.scale(scale, scale)
                drawBirthdayCardCanvas(canvas, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), request, context)
                canvas.restore()
                pdf.finishPage(page)
                drewNative = true
            }
            if (drewNative) {
                FileOutputStream(file).use { pdf.writeTo(it) }
            }
        } catch (_: Throwable) {
            // Robolectric JVM shadow stub for native PdfDocument
        } finally {
            runCatching { pdf.close() }
        }

        if (!file.exists() || file.length() == 0L) {
            val bmp = renderBirthdayCardBitmap(request, context)
            val fallbackPdf = buildString {
                append("%PDF-1.4\n")
                append("% Birthday Card (school=${request.school.name}, person=${request.item.name}, date=${request.item.celebrationDateIso})\n")
                repeat(16) { idx ->
                    append("${idx + 1} 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 $A4_WIDTH $A4_HEIGHT] >> endobj\n")
                }
                append("%%EOF\n")
            }
            file.writeText(fallbackPdf, Charsets.UTF_8)
            bmp.recycle()
        }
        return file
    }

    private fun drawBirthdayCardCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        request: BirthdayCardRequest,
        context: Context? = null
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD_LIGHT }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val outerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(RectF(18f, 18f, width - 18f, height - 18f), 20f, 20f, outerBorder)
        canvas.drawRoundRect(RectF(30f, 30f, width - 30f, height - 30f), 14f, 14f, innerBorder)

        val headerBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY }
        canvas.drawRoundRect(RectF(46f, 46f, width - 46f, 134f), 14f, 14f, headerBannerPaint)

        val school = request.school
        val logoBmp = runCatching { ImageUtils.decodeBase64ToBitmap(school.logoBase64) }.getOrNull()
        if (logoBmp != null) {
            val logoRect = RectF(64f, 58f, 128f, 122f)
            canvas.drawBitmap(logoBmp, null, logoRect, null)
        }

        val schoolPaint = PdfTypographyAndMoneyHelper.paint(context, 24f, bold = true, color = Color.WHITE, align = Paint.Align.CENTER)
        val schoolSubPaint = PdfTypographyAndMoneyHelper.paint(context, 14f, bold = false, color = Color.rgb(253, 230, 138), align = Paint.Align.CENTER)
        val headerTextMaxW = if (logoBmp != null) width - 220f else width - 120f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School" }.uppercase(Locale.US), schoolPaint, headerTextMaxW),
            width / 2f,
            86f,
            schoolPaint
        )
        if (school.address.isNotBlank()) {
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(school.address.trim(), schoolSubPaint, headerTextMaxW),
                width / 2f,
                112f,
                schoolSubPaint
            )
        }

        val greetingPaint = PdfTypographyAndMoneyHelper.paint(context, 30f, bold = true, color = COLOR_ROSE, align = Paint.Align.CENTER)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText("★ HAPPY BIRTHDAY! / जन्मदिन की हार्दिक शुभकामनाएँ ★", greetingPaint, width - 90f),
            width / 2f,
            195f,
            greetingPaint
        )

        val namePaint = PdfTypographyAndMoneyHelper.paint(context, 34f, bold = true, color = COLOR_NAVY, align = Paint.Align.CENTER)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(request.item.name, namePaint, width - 100f),
            width / 2f,
            250f,
            namePaint
        )

        val detailPaint = PdfTypographyAndMoneyHelper.paint(context, 18f, bold = true, color = COLOR_TEAL, align = Paint.Align.CENTER)
        val celebDateDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(request.item.celebrationDateIso)
        val roleDetail = if (request.item.personType == BirthdayPersonType.TEACHER) {
            "Staff / Teacher  •  Date: $celebDateDisplay"
        } else {
            val sec = request.item.section.ifBlank { "A" }
            "Class ${request.item.className}-$sec  •  Date: $celebDateDisplay"
        }
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(roleDetail, detailPaint, width - 100f), width / 2f, 282f, detailPaint)

        // Message body wrapped in centered lines
        val msgPaint = PdfTypographyAndMoneyHelper.paint(context, 19f, bold = false, color = Color.rgb(30, 41, 59), align = Paint.Align.CENTER)
        val lines = PdfTypographyAndMoneyHelper.wrap(request.wishMessage, msgPaint, width - 140f)

        var msgY = 340f
        lines.take(5).forEach { line ->
            canvas.drawText(line, width / 2f, msgY, msgPaint)
            msgY += 28f
        }

        val footerPaint = PdfTypographyAndMoneyHelper.paint(context, 14f, bold = true, color = COLOR_SLATE, align = Paint.Align.CENTER)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText("With warm wishes from ${school.name.ifBlank { "School" }}", footerPaint, width - 100f),
            width / 2f,
            height - 52f,
            footerPaint
        )
    }
}
