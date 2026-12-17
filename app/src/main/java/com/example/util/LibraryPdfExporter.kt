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
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryReportsSnapshot
import java.io.File
import java.io.FileOutputStream

enum class LibraryPdfReportKind(val wire: String, val titleEn: String, val titleHi: String) {
    MOST_BORROWED("most_borrowed", "Most Borrowed Books Report", "सर्वाधिक उधार ली गई पुस्तकें"),
    NEVER_BORROWED("never_borrowed", "Never Borrowed Books Report", "कभी उधार न ली गई पुस्तकें"),
    OVERDUE("overdue", "Overdue Books Report", "अतिदेय (Overdue) पुस्तकें"),
    LOST_OR_DAMAGED("lost_damaged", "Lost & Damaged Books Report", "गुम व क्षतिग्रस्त पुस्तकें"),
    CATALOG("catalog", "Library Catalog Register", "पुस्तकालय पुस्तक सूची")
}

/**
 * TASK M5 — Multi-page A4 Portrait PDF exporter for Library Catalog and Reports.
 * Includes school logo & name header, page numbering, and Robolectric offscreen preview helper.
 */
object LibraryPdfExporter {
    const val PAGE_W = 595
    const val PAGE_H = 842
    private const val MARGIN_X = 34f
    private const val TOP_MARGIN = 32f
    private const val BOTTOM_MARGIN = 42f

    fun buildFileName(school: SchoolEntity, kind: LibraryPdfReportKind, todayIso: String): String {
        val sch = StableDocId.sanitizeSegment(school.name.ifBlank { "School" }).take(24)
        return "${sch}_Library_${kind.wire}_$todayIso.pdf"
    }

    fun renderPage1PreviewBitmap(
        school: SchoolEntity,
        kind: LibraryPdfReportKind,
        books: List<LibraryBookRecord>,
        snapshot: LibraryReportsSnapshot,
        todayIso: String = LibraryDateEngine.todayIsoIst(),
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(PAGE_W, PAGE_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val rows = buildDisplayRows(kind, books, snapshot)
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(todayIso).ifBlank { todayIso }
        val titlePaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 15f,
            bold = true,
            color = Color.parseColor("#0F172A")
        )
        val bodyPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 9.2f,
            bold = false,
            color = Color.parseColor("#1E293B")
        )
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val contentW = PAGE_W - MARGIN_X * 2f
        var y = TOP_MARGIN
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School Library" }, titlePaint, contentW),
            MARGIN_X,
            y + 15f,
            titlePaint
        )
        y += 22f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "${kind.titleEn} • As of $displayDate (${rows.size} entries)",
                bodyPaint,
                contentW
            ),
            MARGIN_X,
            y + 12f,
            bodyPaint
        )
        y += 24f
        canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, borderPaint)
        y += 10f
        rows.take(26).forEach { (col1, col2, col3) ->
            if (y < PAGE_H - BOTTOM_MARGIN) {
                canvas.drawRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 22f), borderPaint)
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(col1, bodyPaint, 228f),
                    MARGIN_X + 6f,
                    y + 14f,
                    bodyPaint
                )
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(col2, bodyPaint, 165f),
                    MARGIN_X + 240f,
                    y + 14f,
                    bodyPaint
                )
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(col3, bodyPaint, 104f),
                    PAGE_W - MARGIN_X - 110f,
                    y + 14f,
                    bodyPaint
                )
                y += 22f
            }
        }
        return bmp
    }

    fun generateReportPdf(
        context: Context,
        school: SchoolEntity,
        kind: LibraryPdfReportKind,
        books: List<LibraryBookRecord>,
        snapshot: LibraryReportsSnapshot,
        todayIso: String = LibraryDateEngine.todayIsoIst()
    ): Result<File> = runCatching {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, buildFileName(school, kind, todayIso))
        val rows = buildDisplayRows(kind, books, snapshot)
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(todayIso).ifBlank { todayIso }
        val doc = PdfDocument()
        try {
            val titlePaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 15f,
                bold = true,
                color = Color.parseColor("#0F172A")
            )
            val subPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 9.5f,
                bold = false,
                color = Color.parseColor("#475569")
            )
            val headerPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 9.5f,
                bold = true,
                color = Color.parseColor("#0F172A")
            )
            val bodyPaint = PdfTypographyAndMoneyHelper.paint(
                context = context,
                sizePx = 8.8f,
                bold = false,
                color = Color.parseColor("#1E293B")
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
            val logoBmp = ImageUtils.resolveSchoolLogoBitmap(school.logoBase64, maxDimPx = 120)

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            var canvas = page.canvas
            var y = TOP_MARGIN

            fun drawHeader(c: Canvas, isFirst: Boolean): Float {
                var cy = TOP_MARGIN
                if (isFirst) {
                    var textX = MARGIN_X
                    if (logoBmp != null) {
                        val dest = RectF(MARGIN_X, cy, MARGIN_X + 36f, cy + 36f)
                        c.drawBitmap(logoBmp, null, dest, null)
                        textX = MARGIN_X + 46f
                    }
                    val headerTextW = (PAGE_W - MARGIN_X - textX).coerceAtLeast(80f)
                    c.drawText(
                        PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School Library" }, titlePaint, headerTextW),
                        textX,
                        cy + 15f,
                        titlePaint
                    )
                    c.drawText(
                        PdfTypographyAndMoneyHelper.fitText("${kind.titleEn} • As of $displayDate • Total: ${rows.size}", subPaint, headerTextW),
                        textX,
                        cy + 31f,
                        subPaint
                    )
                    cy += 46f
                } else {
                    c.drawText(
                        PdfTypographyAndMoneyHelper.fitText(
                            "${school.name.ifBlank { "School" }} — ${kind.titleEn} (Page $pageNum)",
                            subPaint,
                            PAGE_W - MARGIN_X * 2f
                        ),
                        MARGIN_X,
                        cy + 12f,
                        subPaint
                    )
                    cy += 24f
                }
                val hBox = RectF(MARGIN_X, cy, PAGE_W - MARGIN_X, cy + 22f)
                c.drawRect(hBox, headerBgPaint)
                c.drawRect(hBox, borderPaint)
                c.drawText("Title / Book", MARGIN_X + 6f, cy + 14f, headerPaint)
                c.drawText("Details / Borrower", MARGIN_X + 235f, cy + 14f, headerPaint)
                c.drawText("Status / Count", PAGE_W - MARGIN_X - 115f, cy + 14f, headerPaint)
                return cy + 22f
            }

            fun finishCurrentPage() {
                canvas.drawLine(MARGIN_X, PAGE_H - 28f, PAGE_W - MARGIN_X, PAGE_H - 28f, borderPaint)
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(
                        "${school.name.ifBlank { "School" }} • ${kind.titleEn} ($displayDate)",
                        subPaint,
                        PAGE_W - MARGIN_X * 2f - 54f
                    ),
                    MARGIN_X,
                    PAGE_H - 14f,
                    subPaint
                )
                canvas.drawText("Page $pageNum", PAGE_W - MARGIN_X - 42f, PAGE_H - 14f, subPaint)
                doc.finishPage(page)
            }

            y = drawHeader(canvas, isFirst = true)

            if (rows.isEmpty()) {
                canvas.drawText("No records found for this report.", MARGIN_X + 6f, y + 18f, bodyPaint)
            } else {
                rows.forEach { (c1, c2, c3) ->
                    if (y + 22f > PAGE_H - BOTTOM_MARGIN) {
                        finishCurrentPage()
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                        canvas = page.canvas
                        y = drawHeader(canvas, isFirst = false)
                    }
                    canvas.drawRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 22f), borderPaint)
                    canvas.drawText(
                        PdfTypographyAndMoneyHelper.fitText(c1, bodyPaint, 223f),
                        MARGIN_X + 6f,
                        y + 14f,
                        bodyPaint
                    )
                    canvas.drawText(
                        PdfTypographyAndMoneyHelper.fitText(c2, bodyPaint, 168f),
                        MARGIN_X + 235f,
                        y + 14f,
                        bodyPaint
                    )
                    canvas.drawText(
                        PdfTypographyAndMoneyHelper.fitText(c3, bodyPaint, 109f),
                        PAGE_W - MARGIN_X - 115f,
                        y + 14f,
                        bodyPaint
                    )
                    y += 22f
                }
            }

            finishCurrentPage()
            FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        } finally {
            doc.close()
        }
        outFile
    }

    private fun formatFinePaise(paise: Long): String {
        val safe = paise.coerceAtLeast(0L)
        val rs = safe / 100L
        val rem = safe % 100L
        val formattedRs = PdfTypographyAndMoneyHelper.money(rs)
        return if (rem == 0L) formattedRs else "$formattedRs.${rem.toString().padStart(2, '0')}"
    }

    private fun buildDisplayRows(
        kind: LibraryPdfReportKind,
        books: List<LibraryBookRecord>,
        snapshot: LibraryReportsSnapshot
    ): List<Triple<String, String, String>> = when (kind) {
        LibraryPdfReportKind.MOST_BORROWED -> snapshot.mostBorrowed.map { r ->
            Triple(r.book.title, r.book.author, "${r.issueCount} issue(s)")
        }
        LibraryPdfReportKind.NEVER_BORROWED -> snapshot.neverBorrowed.map { r ->
            Triple(r.book.title, r.book.author.ifBlank { r.book.category }, "${r.book.totalCopiesCount} copy/copies")
        }
        LibraryPdfReportKind.OVERDUE -> snapshot.overdue.map { item ->
            val l = item.loan
            val cls = if (l.borrowerClassName.isNotBlank()) " (${l.borrowerClassName}-${l.borrowerSection})" else ""
            val fine = if (item.estimatedFinePaise > 0L) " • ${formatFinePaise(item.estimatedFinePaise)}" else ""
            Triple("${l.bookTitle} [${l.accessionNumber}]", "${l.borrowerName}$cls", "${item.overdueDays}d late$fine")
        }
        LibraryPdfReportKind.LOST_OR_DAMAGED -> snapshot.lostOrDamagedLoans.map { l ->
            val retDate = PdfTypographyAndMoneyHelper.istDateFromIso(l.returnDateIso).ifBlank { l.returnDateIso }
            Triple("${l.bookTitle} [${l.accessionNumber}]", l.borrowerName, "${l.status.labelEn} ($retDate)")
        }
        LibraryPdfReportKind.CATALOG -> books.map { b ->
            val shelf = b.shelfLocation.ifBlank { b.category.ifBlank { "-" } }
            Triple(b.title, "${b.author} • $shelf", "${b.availableCopiesCount}/${b.totalCopiesCount} avail")
        }
    }
}
