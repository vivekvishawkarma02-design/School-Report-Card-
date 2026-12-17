package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.data.cloud.StableDocId
import com.example.domain.ChapterStatus
import com.example.domain.CurriculumDateMath
import com.example.domain.CurriculumPaceStatus
import com.example.domain.CurriculumPlanProgress
import com.example.domain.CurriculumPlanRecord
import java.io.File
import java.io.FileOutputStream

/**
 * TASK M4 — One-tap A4 Portrait PDF exporter for a class-subject Curriculum / Syllabus Plan.
 * Includes school logo & name header from existing school settings, progress summary
 * (% completed vs % expected + pace status), and full chapter breakdown.
 * Contains zero student personal data.
 */
object CurriculumPdfExporter {

    const val PAGE_W = 595
    const val PAGE_H = 842
    private const val MARGIN_X = 34f
    private const val TOP_MARGIN = 32f
    private const val BOTTOM_MARGIN = 40f

    fun buildFileName(school: SchoolEntity, plan: CurriculumPlanRecord): String {
        val sch = StableDocId.sanitizeSegment(school.name.ifBlank { "School" }).take(24)
        val cls = StableDocId.sanitizeSegment(plan.className).take(16)
        val sub = StableDocId.sanitizeSegment(plan.subjectName).take(24)
        val ses = StableDocId.sanitizeSegment(plan.session).take(16)
        return "${sch}_Syllabus_${cls}_${sub}_${ses}.pdf"
    }

    /**
     * Renders page 1 of the A4 portrait syllabus report onto an offscreen [Bitmap] for
     * in-app preview and Robolectric vector rendering verification.
     */
    fun renderPage1PreviewBitmap(
        school: SchoolEntity,
        plan: CurriculumPlanRecord,
        progress: CurriculumPlanProgress,
        todayIso: String = CurriculumDateMath.todayIstIso(),
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(PAGE_W, PAGE_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        drawSinglePagePreview(canvas, school, plan, progress, todayIso, context)
        return bmp
    }

    private fun drawSinglePagePreview(
        canvas: Canvas,
        school: SchoolEntity,
        plan: CurriculumPlanRecord,
        progress: CurriculumPlanProgress,
        todayIso: String,
        context: Context? = null
    ) {
        val titlePaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 15f,
            bold = true,
            color = Color.parseColor("#0F172A")
        )
        val bodyPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 9.5f,
            bold = false,
            color = Color.parseColor("#1E293B")
        )
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val innerW = PAGE_W - MARGIN_X * 2f - 20f
        var y = TOP_MARGIN
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School Curriculum Plan" }, titlePaint, PAGE_W - MARGIN_X * 2f),
            MARGIN_X,
            y + 15f,
            titlePaint
        )
        y += 32f
        canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, borderPaint)
        y += 14f
        val box = RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 54f)
        canvas.drawRoundRect(box, 6f, 6f, bgPaint)
        canvas.drawRoundRect(box, 6f, 6f, borderPaint)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "Curriculum Plan — Class ${plan.className} • ${plan.subjectName} (${plan.session})",
                bodyPaint,
                innerW
            ),
            MARGIN_X + 10f,
            y + 18f,
            bodyPaint
        )
        val todayDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(todayIso)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "Completed: ${progress.completedChapters}/${progress.totalChapters} (${progress.completedPercent}%) | Expected: ${progress.expectedPercent}% | As of: $todayDisplay",
                bodyPaint,
                innerW
            ),
            MARGIN_X + 10f,
            y + 38f,
            bodyPaint
        )
        y += 68f
        plan.chapters.sortedBy { it.order }.take(20).forEach { ch ->
            if (y < PAGE_H - BOTTOM_MARGIN) {
                canvas.drawRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 24f), borderPaint)
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText("${ch.order}. ${ch.title} [${ch.status.labelEn}]", bodyPaint, PAGE_W - MARGIN_X * 2f - 16f),
                    MARGIN_X + 8f,
                    y + 15f,
                    bodyPaint
                )
                y += 24f
            }
        }
    }

    fun generatePlanPdf(
        context: Context,
        school: SchoolEntity,
        plan: CurriculumPlanRecord,
        progress: CurriculumPlanProgress,
        todayIso: String = CurriculumDateMath.todayIstIso()
    ): Result<File> = runCatching {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, buildFileName(school, plan))
        val doc = PdfDocument()
        try {
            val titlePaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 15f,
                bold = true,
                color = Color.parseColor("#0F172A")
            )
            val subtitlePaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 9.5f,
                bold = false,
                color = Color.parseColor("#475569")
            )
            val sectionPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 11f,
                bold = true,
                color = Color.parseColor("#0F172A")
            )
            val bodyPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 9.2f,
                bold = false,
                color = Color.parseColor("#1E293B")
            )
            val smallPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 8.2f,
                bold = false,
                color = Color.parseColor("#475569")
            )
            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F1F5F9")
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                style = Paint.Style.FILL
            }
            val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (progress.paceStatus) {
                    CurriculumPaceStatus.ON_TRACK -> Color.parseColor("#15803D")
                    CurriculumPaceStatus.SLIGHTLY_BEHIND -> Color.parseColor("#B45309")
                    CurriculumPaceStatus.BEHIND -> Color.parseColor("#B91C1C")
                    CurriculumPaceStatus.NO_PLAN -> Color.parseColor("#64748B")
                }
                style = Paint.Style.FILL
            }

            val logoBmp = ImageUtils.resolveSchoolLogoBitmap(school.logoBase64, maxDimPx = 128)
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            var canvas: Canvas = page.canvas
            var y = TOP_MARGIN

            fun drawPageFooter(c: Canvas, pNo: Int) {
                c.drawLine(MARGIN_X, PAGE_H - 28f, PAGE_W - MARGIN_X, PAGE_H - 28f, borderPaint)
                c.drawText(
                    PdfTypographyAndMoneyHelper.fitText(
                        "${school.name.ifBlank { "School" }} • Class ${plan.className} • ${plan.subjectName} (${plan.session})",
                        smallPaint,
                        PAGE_W - MARGIN_X * 2f - 54f
                    ),
                    MARGIN_X,
                    PAGE_H - 15f,
                    smallPaint
                )
                val pLabel = "Page $pNo"
                c.drawText(pLabel, PAGE_W - MARGIN_X - smallPaint.measureText(pLabel), PAGE_H - 15f, smallPaint)
            }

            fun startNextPage() {
                drawPageFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                y = TOP_MARGIN
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(
                        "Syllabus Plan: Class ${plan.className} • ${plan.subjectName} (${plan.session}) (cont.)",
                        sectionPaint,
                        PAGE_W - MARGIN_X * 2f
                    ),
                    MARGIN_X,
                    y + 12f,
                    sectionPaint
                )
                y += 24f
            }

            // 1. School Header (Logo + School Name + Address)
            var textLeft = MARGIN_X
            if (logoBmp != null) {
                val logoRect = RectF(MARGIN_X, y, MARGIN_X + 40f, y + 40f)
                canvas.drawBitmap(logoBmp, null, logoRect, null)
                textLeft = MARGIN_X + 50f
            }
            val headerTextMaxW = PAGE_W - MARGIN_X - textLeft
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School Curriculum Plan" }, titlePaint, headerTextMaxW),
                textLeft,
                y + 15f,
                titlePaint
            )
            val addrLine = listOfNotNull(
                school.address.takeIf { it.isNotBlank() },
                school.mobile.takeIf { it.isNotBlank() }?.let { "Ph: $it" }
            ).joinToString("  •  ")
            if (addrLine.isNotBlank()) {
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(addrLine, subtitlePaint, headerTextMaxW, ellipsis = "…"),
                    textLeft,
                    y + 30f,
                    subtitlePaint
                )
            }
            y += 48f
            canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, borderPaint)
            y += 14f

            // 2. Plan Title & Progress Summary Box
            val summaryRect = RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 66f)
            canvas.drawRoundRect(summaryRect, 6f, 6f, headerBgPaint)
            canvas.drawRoundRect(summaryRect, 6f, 6f, borderPaint)

            val summaryTextW = PAGE_W - MARGIN_X * 2f - 20f
            val todayDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(todayIso)
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(
                    "Curriculum / Syllabus Plan — Class ${plan.className} • ${plan.subjectName}",
                    sectionPaint,
                    summaryTextW
                ),
                MARGIN_X + 10f,
                y + 18f,
                sectionPaint
            )
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(
                    "Session: ${plan.session}   •   As of: $todayDisplay   •   Status: ${progress.paceStatus.labelEn}",
                    smallPaint,
                    summaryTextW
                ),
                MARGIN_X + 10f,
                y + 33f,
                smallPaint
            )
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(
                    "Completed: ${progress.completedChapters}/${progress.totalChapters} (${progress.completedPercent}%)   |   Expected by today: ${progress.expectedPercent}%   |   In progress: ${progress.inProgressChapters}   |   Overdue: ${progress.overdueChapterCount}",
                    bodyPaint,
                    summaryTextW
                ),
                MARGIN_X + 10f,
                y + 47f,
                bodyPaint
            )
            val barRect = RectF(MARGIN_X + 10f, y + 54f, PAGE_W - MARGIN_X - 10f, y + 60f)
            canvas.drawRoundRect(barRect, 3f, 3f, barTrackPaint)
            val fillWidth = (barRect.width() * (progress.completedPercent / 100f)).coerceIn(0f, barRect.width())
            if (fillWidth > 0f) {
                canvas.drawRoundRect(RectF(barRect.left, barRect.top, barRect.left + fillWidth, barRect.bottom), 3f, 3f, barFillPaint)
            }
            y += 78f

            // 3. Chapter Rows
            val chapters = plan.chapters.sortedBy { it.order }
            if (chapters.isEmpty()) {
                canvas.drawText("No chapters added yet.", MARGIN_X, y + 14f, bodyPaint)
            } else {
                // Table header
                val tblW = PAGE_W - (MARGIN_X * 2)
                val headerRect = RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 20f)
                canvas.drawRect(headerRect, headerBgPaint)
                canvas.drawRect(headerRect, borderPaint)
                canvas.drawText("#", MARGIN_X + 6f, y + 14f, smallPaint)
                canvas.drawText("Chapter & Topics / Teacher Note", MARGIN_X + 26f, y + 14f, smallPaint)
                canvas.drawText("Planned Window", MARGIN_X + tblW * 0.56f, y + 14f, smallPaint)
                canvas.drawText("Periods", MARGIN_X + tblW * 0.77f, y + 14f, smallPaint)
                canvas.drawText("Status", MARGIN_X + tblW * 0.86f, y + 14f, smallPaint)
                y += 20f

                for (ch in chapters) {
                    val titleLines = PdfTypographyAndMoneyHelper.wrap(ch.title, bodyPaint, tblW * 0.50f).take(2)
                    val topicsText = if (ch.topics.isNotEmpty()) "Topics: ${ch.topics.joinToString(", ")}" else ""
                    val topicLines = if (topicsText.isNotBlank()) PdfTypographyAndMoneyHelper.wrap(topicsText, smallPaint, tblW * 0.50f).take(2) else emptyList()
                    val noteLines = if (ch.teacherNote.isNotBlank()) PdfTypographyAndMoneyHelper.wrap("Note: ${ch.teacherNote}", smallPaint, tblW * 0.50f).take(2) else emptyList()

                    val rowH = (16f + (titleLines.size - 1) * 11f + topicLines.size * 10f + noteLines.size * 10f + 10f).coerceAtLeast(28f)
                    if (y + rowH > PAGE_H - BOTTOM_MARGIN) {
                        startNextPage()
                    }

                    val rowRect = RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + rowH)
                    canvas.drawRect(rowRect, borderPaint)

                    canvas.drawText(ch.order.toString(), MARGIN_X + 6f, y + 14f, bodyPaint)
                    var ty = y + 14f
                    titleLines.forEach { line ->
                        canvas.drawText(line, MARGIN_X + 26f, ty, bodyPaint)
                        ty += 11f
                    }
                    topicLines.forEach { line ->
                        canvas.drawText(line, MARGIN_X + 26f, ty, smallPaint)
                        ty += 10f
                    }
                    noteLines.forEach { line ->
                        canvas.drawText(line, MARGIN_X + 26f, ty, smallPaint)
                        ty += 10f
                    }

                    val startFmt = ch.plannedStartDate.takeIf { it.isNotBlank() }?.let { PdfTypographyAndMoneyHelper.istDateFromIso(it) }.orEmpty()
                    val endFmt = ch.plannedEndDate.takeIf { it.isNotBlank() }?.let { PdfTypographyAndMoneyHelper.istDateFromIso(it) }.orEmpty()
                    val windowTxt = when {
                        startFmt.isNotBlank() && endFmt.isNotBlank() -> "$startFmt to $endFmt"
                        startFmt.isNotBlank() -> "From $startFmt"
                        endFmt.isNotBlank() -> "By $endFmt"
                        else -> "—"
                    }
                    canvas.drawText(
                        PdfTypographyAndMoneyHelper.fitText(windowTxt, smallPaint, tblW * 0.20f, ellipsis = "…"),
                        MARGIN_X + tblW * 0.56f,
                        y + 14f,
                        smallPaint
                    )
                    canvas.drawText(if (ch.plannedPeriods > 0) "${ch.plannedPeriods}" else "—", MARGIN_X + tblW * 0.78f, y + 14f, smallPaint)

                    val statusColor = when (ch.status) {
                        ChapterStatus.COMPLETED -> Color.parseColor("#15803D")
                        ChapterStatus.IN_PROGRESS -> Color.parseColor("#1D4ED8")
                        ChapterStatus.NOT_STARTED -> Color.parseColor("#64748B")
                    }
                    val statusPaint = PdfTypographyAndMoneyHelper.paint(
                        context = context,
                        sizePx = 8.2f,
                        bold = true,
                        color = statusColor
                    )
                    canvas.drawText(ch.status.labelEn, MARGIN_X + tblW * 0.86f, y + 14f, statusPaint)
                    if (ch.status == ChapterStatus.COMPLETED && ch.actualCompletedDate.isNotBlank()) {
                        canvas.drawText(
                            PdfTypographyAndMoneyHelper.istDateFromIso(ch.actualCompletedDate),
                            MARGIN_X + tblW * 0.86f,
                            y + 24f,
                            smallPaint
                        )
                    }

                    y += rowH
                }
            }

            drawPageFooter(canvas, pageNum)
            doc.finishPage(page)

            FileOutputStream(outFile).use { fos ->
                doc.writeTo(fos)
                fos.flush()
            }
        } finally {
            doc.close()
        }
        outFile
    }
}
