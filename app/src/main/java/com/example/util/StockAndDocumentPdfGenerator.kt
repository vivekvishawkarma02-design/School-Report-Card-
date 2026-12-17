package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.ClassDocumentPendingRow
import com.example.domain.StockTransactionRecord
import com.example.domain.StockUnifiedItemSummary
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * A4 PDF generators for Universal Stock reports & Student Document Tracker (M10).
 * Keeps `ExamsStockTransportPdfGenerator.kt` compact and chunks large tables (`<= 200` rows per pass).
 */
object StockAndDocumentPdfGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - MARGIN * 2f
    private const val FOOTER_Y = PAGE_H - 22f
    private const val MAX_ROWS_PER_CHUNK = 200

    private class PdfPaints(context: Context) {
        val titlePaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 14f,
            bold = true,
            color = Color.rgb(20, 35, 60)
        )
        val subPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 9.5f,
            bold = false,
            color = Color.rgb(75, 85, 99)
        )
        val headerTextPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 8.5f,
            bold = true,
            color = Color.WHITE
        )
        val rowTextPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 8.2f,
            bold = false,
            color = Color.rgb(17, 24, 39)
        )
        val boldRowPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 8.2f,
            bold = true,
            color = Color.rgb(17, 24, 39)
        )
        val alertRowPaint = PdfTypographyAndMoneyHelper.paint(
            context = context,
            sizePx = 8.2f,
            bold = true,
            color = Color.rgb(185, 28, 28)
        )
    }

    private val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 58, 138)
        style = Paint.Style.FILL
    }
    private val zebraBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 247, 250)
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(209, 213, 219)
        strokeWidth = 0.6f
    }

    private fun formatMoneyPaise(paise: Long): String {
        val neg = paise < 0L
        val absPaise = abs(paise)
        val whole = absPaise / 100L
        val rem = absPaise % 100L
        val signedWhole = if (neg && whole > 0L) -whole else whole
        val base = PdfTypographyAndMoneyHelper.money(signedWhole)
        val withSign = if (neg && whole == 0L && rem > 0L) "-$base" else base
        return if (rem == 0L) withSign else "$withSign.${rem.toString().padStart(2, '0')}"
    }

    private fun drawHeader(
        canvas: Canvas,
        paints: PdfPaints,
        school: SchoolEntity,
        title: String,
        subtitle: String,
        pageNo: Int
    ): Float {
        var y = MARGIN + 12f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(school.name.ifBlank { "School" }, paints.titlePaint, CONTENT_W),
            MARGIN,
            y,
            paints.titlePaint
        )
        y += 15f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(title, paints.boldRowPaint, CONTENT_W),
            MARGIN,
            y,
            paints.boldRowPaint
        )
        y += 12f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(subtitle, paints.subPaint, CONTENT_W),
            MARGIN,
            y,
            paints.subPaint
        )
        y += 8f
        canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
        canvas.drawText("Page $pageNo", PAGE_W - MARGIN - 40f, FOOTER_Y, paints.subPaint)
        return y + 10f
    }

    private fun drawTableColumns(
        canvas: Canvas,
        paints: PdfPaints,
        y: Float,
        columns: List<Pair<String, Float>>
    ): Float {
        canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 18f, headerBgPaint)
        var x = MARGIN + 4f
        columns.forEach { (label, width) ->
            canvas.drawText(label, x, y + 12.5f, paints.headerTextPaint)
            x += width
        }
        return y + 18f
    }

    private fun writePdf(context: Context, fileName: String, doc: PdfDocument): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }

    fun generateUniversalStockSummaryPdf(
        context: Context,
        school: SchoolEntity,
        session: String,
        generatedDateIso: String,
        summaries: List<StockUnifiedItemSummary>,
        lowStockOnly: Boolean = false
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val paints = PdfPaints(context)
        val doc = PdfDocument()
        val rows = if (lowStockOnly) summaries.filter { it.isLowStock } else summaries
        val totalCostVal = rows.sumOf { it.valuationCostPaise }
        val totalSaleVal = rows.sumOf { it.valuationSalePaise }
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(generatedDateIso).ifBlank { generatedDateIso }
        val title = if (lowStockOnly) "Low-Stock Alert Report ($session)" else "Universal Stock Summary & Valuation ($session)"
        val subtitle = "Date: $displayDate  •  Items: ${rows.size}  •  Cost Value: ${formatMoneyPaise(totalCostVal)}  •  Sale Value: ${formatMoneyPaise(totalSaleVal)}"
        val cols = listOf(
            "Item" to 135f,
            "Category" to 78f,
            "Unit" to 38f,
            "In/Out" to 58f,
            "Stock" to 46f,
            "Avg Cost" to 62f,
            "Sell" to 52f,
            "Valuation" to 62f
        )

        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        var canvas = page.canvas
        var y = drawTableColumns(canvas, paints, drawHeader(canvas, paints, school, title, subtitle, pageNo), cols)

        if (rows.isEmpty()) {
            canvas.drawText("No stock items found.", MARGIN + 4f, y + 16f, paints.subPaint)
        } else {
            var rowIdx = 0
            rows.chunked(MAX_ROWS_PER_CHUNK).forEach { chunk ->
                chunk.forEach { s ->
                    if (y > PAGE_H - 46f) {
                        doc.finishPage(page)
                        pageNo++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                        canvas = page.canvas
                        y = drawTableColumns(canvas, paints, drawHeader(canvas, paints, school, title, subtitle, pageNo), cols)
                    }
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 17f, zebraBgPaint)
                    }
                    val values = listOf(
                        s.item.name,
                        s.categoryName,
                        s.item.unit,
                        "+${s.totalIn}/-${s.totalOut}",
                        "${s.currentStock}${if (s.isLowStock) " !" else ""}",
                        formatMoneyPaise(s.weightedAvgCostPaise),
                        formatMoneyPaise(s.item.sellingPricePaise),
                        formatMoneyPaise(s.valuationCostPaise)
                    )
                    var x = MARGIN + 4f
                    values.forEachIndexed { idx, value ->
                        val paint = if (idx == 4 && s.isLowStock) paints.alertRowPaint else paints.rowTextPaint
                        val fitted = PdfTypographyAndMoneyHelper.fitText(value, paint, (cols[idx].second - 6f).coerceAtLeast(16f))
                        canvas.drawText(fitted, x, y + 12f, paint)
                        x += cols[idx].second
                    }
                    canvas.drawLine(MARGIN, y + 17f, PAGE_W - MARGIN, y + 17f, linePaint)
                    y += 17f
                    rowIdx++
                }
            }
        }
        doc.finishPage(page)
        val prefix = if (lowStockOnly) "low_stock_alert" else "universal_stock_summary"
        return writePdf(context, "${prefix}_${generatedDateIso.replace("-", "")}.pdf", doc)
    }

    fun generateStockLedgerPdf(
        context: Context,
        school: SchoolEntity,
        session: String,
        generatedDateIso: String,
        filterDescription: String,
        transactions: List<StockTransactionRecord>
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val paints = PdfPaints(context)
        val doc = PdfDocument()
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(generatedDateIso).ifBlank { generatedDateIso }
        val title = "Stock Transactions Ledger ($session)"
        val subtitle = "Date: $displayDate  •  $filterDescription  •  Rows: ${transactions.size}"
        val cols = listOf(
            "Date" to 62f,
            "Type" to 80f,
            "Item / Variant" to 136f,
            "Qty" to 38f,
            "Recipient / Supplier" to 112f,
            "Amount" to 55f,
            "Ref" to 48f
        )

        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        var canvas = page.canvas
        var y = drawTableColumns(canvas, paints, drawHeader(canvas, paints, school, title, subtitle, pageNo), cols)

        if (transactions.isEmpty()) {
            canvas.drawText("No transactions match the selected filter.", MARGIN + 4f, y + 16f, paints.subPaint)
        } else {
            var rowIdx = 0
            transactions.chunked(MAX_ROWS_PER_CHUNK).forEach { chunk ->
                chunk.forEach { tx ->
                    if (y > PAGE_H - 46f) {
                        doc.finishPage(page)
                        pageNo++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                        canvas = page.canvas
                        y = drawTableColumns(canvas, paints, drawHeader(canvas, paints, school, title, subtitle, pageNo), cols)
                    }
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 17f, zebraBgPaint)
                    }
                    val itemLabel = buildString {
                        append(tx.itemName)
                        if (tx.variantLabel.isNotBlank()) append(" (${tx.variantLabel})")
                    }
                    val party = tx.recipientName.ifBlank { tx.supplier }.ifBlank { tx.reason }
                    val amtPaise = if (tx.totalPaise > 0L) tx.totalPaise else tx.effectiveTotalCostPaise
                    val ref = tx.receiptId.ifBlank { tx.invoiceNo }
                    val txDateDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(tx.dateIso.take(10))
                        .ifBlank { tx.dateIso.take(10) }
                    val values = listOf(
                        txDateDisplay,
                        tx.txType.englishLabel,
                        itemLabel,
                        if (tx.quantityDelta > 0) "+${tx.quantityDelta}" else tx.quantityDelta.toString(),
                        party,
                        if (amtPaise > 0L) formatMoneyPaise(amtPaise) else "—",
                        ref.ifBlank { "—" }
                    )
                    var x = MARGIN + 4f
                    values.forEachIndexed { idx, value ->
                        val paint = if (idx == 3 && tx.quantityDelta < 0) paints.alertRowPaint else paints.rowTextPaint
                        val fitted = PdfTypographyAndMoneyHelper.fitText(value, paint, (cols[idx].second - 6f).coerceAtLeast(16f))
                        canvas.drawText(fitted, x, y + 12f, paint)
                        x += cols[idx].second
                    }
                    canvas.drawLine(MARGIN, y + 17f, PAGE_W - MARGIN, y + 17f, linePaint)
                    y += 17f
                    rowIdx++
                }
            }
        }
        doc.finishPage(page)
        return writePdf(context, "stock_ledger_${generatedDateIso.replace("-", "")}.pdf", doc)
    }

    fun generateStudentDocumentsPendingPdf(
        context: Context,
        school: SchoolEntity,
        session: String,
        generatedDateIso: String,
        classFilterLabel: String,
        rows: List<ClassDocumentPendingRow>
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val paints = PdfPaints(context)
        val doc = PdfDocument()
        val displayDate = PdfTypographyAndMoneyHelper.istDateFromIso(generatedDateIso).ifBlank { generatedDateIso }
        val title = "Student Documents Pending Report ($session)"
        val subtitle = "Date: $displayDate  •  Scope: $classFilterLabel  •  Students with Pending/Expired: ${rows.size}"
        val cols = listOf(
            "Student" to 122f,
            "Class" to 56f,
            "Status" to 48f,
            "Pending / Expired Documents" to 215f,
            "Originals Held" to 90f
        )

        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        var canvas = page.canvas
        var y = drawTableColumns(canvas, paints, drawHeader(canvas, paints, school, title, subtitle, pageNo), cols)

        if (rows.isEmpty()) {
            canvas.drawText("All required documents are complete for the selected scope.", MARGIN + 4f, y + 16f, paints.subPaint)
        } else {
            var rowIdx = 0
            rows.chunked(MAX_ROWS_PER_CHUNK).forEach { chunk ->
                chunk.forEach { row ->
                    if (y > PAGE_H - 46f) {
                        doc.finishPage(page)
                        pageNo++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                        canvas = page.canvas
                        y = drawTableColumns(canvas, paints, drawHeader(canvas, paints, school, title, subtitle, pageNo), cols)
                    }
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 18f, zebraBgPaint)
                    }
                    val pendingList = row.allAttentionNames.joinToString(", ")
                    val originals = row.originalHeldNames.joinToString(", ").ifBlank { "—" }
                    val values = listOf(
                        row.studentName,
                        "${row.className}-${row.section}",
                        "${row.receivedCount}/${row.requiredTotal}",
                        pendingList.ifBlank { "Complete" },
                        originals
                    )
                    var x = MARGIN + 4f
                    values.forEachIndexed { idx, value ->
                        val paint = if (idx == 3 && row.allAttentionNames.isNotEmpty()) paints.alertRowPaint else paints.rowTextPaint
                        val fitted = PdfTypographyAndMoneyHelper.fitText(value, paint, (cols[idx].second - 6f).coerceAtLeast(16f))
                        canvas.drawText(fitted, x, y + 12.5f, paint)
                        x += cols[idx].second
                    }
                    canvas.drawLine(MARGIN, y + 18f, PAGE_W - MARGIN, y + 18f, linePaint)
                    y += 18f
                    rowIdx++
                }
            }
        }
        doc.finishPage(page)
        return writePdf(context, "student_documents_pending_${generatedDateIso.replace("-", "")}.pdf", doc)
    }
}
