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
import com.example.data.cloud.StableDocId
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryMoneyFormat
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
        todayIso: String = LibraryDateEngine.todayIsoIst()
    ): Bitmap {
        val bmp = Bitmap.createBitmap(PAGE_W, PAGE_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val rows = buildDisplayRows(kind, books, snapshot)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.2f
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        var y = TOP_MARGIN
        canvas.drawText(school.name.ifBlank { "School Library" }, MARGIN_X, y + 15f, titlePaint)
        y += 22f
        canvas.drawText("${kind.titleEn} • As of $todayIso (${rows.size} entries)", MARGIN_X, y + 12f, bodyPaint)
        y += 24f
        canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, borderPaint)
        y += 10f
        rows.take(26).forEach { (col1, col2, col3) ->
            if (y < PAGE_H - BOTTOM_MARGIN) {
                canvas.drawRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + 22f), borderPaint)
                canvas.drawText(col1.take(44), MARGIN_X + 6f, y + 14f, bodyPaint)
                canvas.drawText(col2.take(28), MARGIN_X + 240f, y + 14f, bodyPaint)
                canvas.drawText(col3.take(22), PAGE_W - MARGIN_X - 110f, y + 14f, bodyPaint)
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
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, buildFileName(school, kind, todayIso))
        val rows = buildDisplayRows(kind, books, snapshot)
        val doc = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 15f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 8.8f
            }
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
                    c.drawText(school.name.ifBlank { "School Library" }, textX, cy + 15f, titlePaint)
                    c.drawText("${kind.titleEn} • As of $todayIso • Total: ${rows.size}", textX, cy + 31f, subPaint)
                    cy += 46f
                } else {
                    c.drawText("${school.name.ifBlank { "School" }} — ${kind.titleEn} (Page $pageNum)", MARGIN_X, cy + 12f, subPaint)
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
                    "${school.name.ifBlank { "School" }} • ${kind.titleEn} ($todayIso)",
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
                    canvas.drawText(c1.take(42), MARGIN_X + 6f, y + 14f, bodyPaint)
                    canvas.drawText(c2.take(32), MARGIN_X + 235f, y + 14f, bodyPaint)
                    canvas.drawText(c3.take(22), PAGE_W - MARGIN_X - 115f, y + 14f, bodyPaint)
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
            val fine = if (item.estimatedFinePaise > 0L) " • ${LibraryMoneyFormat.formatPaise(item.estimatedFinePaise)}" else ""
            Triple("${l.bookTitle} [${l.accessionNumber}]", "${l.borrowerName}$cls", "${item.overdueDays}d late$fine")
        }
        LibraryPdfReportKind.LOST_OR_DAMAGED -> snapshot.lostOrDamagedLoans.map { l ->
            Triple("${l.bookTitle} [${l.accessionNumber}]", l.borrowerName, "${l.status.labelEn} (${l.returnDateIso})")
        }
        LibraryPdfReportKind.CATALOG -> books.map { b ->
            val shelf = b.shelfLocation.ifBlank { b.category.ifBlank { "-" } }
            Triple(b.title, "${b.author} • $shelf", "${b.availableCopiesCount}/${b.totalCopiesCount} avail")
        }
    }
}
