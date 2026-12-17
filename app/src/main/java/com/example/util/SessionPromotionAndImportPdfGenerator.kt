package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.BulkImportExecutionReport
import com.example.domain.BulkImportPreviewRow
import com.example.domain.ImportRowAction
import com.example.domain.PromotionDecision
import com.example.domain.PromotionRecord
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class PromotionRegisterPdfBundle(
    val school: SchoolEntity,
    val fromSession: String,
    val toSession: String,
    val className: String,
    val records: List<PromotionRecord>,
    val confirmedByName: String,
    val confirmedAtMs: Long
)

/**
 * Offline A4 PDF Generators for Session Promotion & Bulk Student Import:
 * 1. Promotion Register PDF (A4 `595 x 842`) per class: Promoted, By Grace (with remarks & approver),
 *    Detained, Left, Passed Out / Alumni, Carried-forward dues, confirmation date & confirmer.
 * 2. Bulk Student Import Result Report PDF (A4 `595 x 842`).
 */
object SessionPromotionAndImportPdfGenerator {

    const val A4_WIDTH = 595
    const val A4_HEIGHT = 842

    private val COLOR_NAVY = Color.rgb(22, 49, 92)
    private val COLOR_SLATE = Color.rgb(75, 85, 99)
    private val COLOR_BG_TINT = Color.rgb(241, 245, 249)
    private val COLOR_BORDER = Color.rgb(203, 213, 225)
    private val COLOR_GREEN = Color.rgb(21, 128, 61)
    private val COLOR_AMBER = Color.rgb(180, 83, 9)
    private val COLOR_RED = Color.rgb(185, 28, 28)

    fun generatePromotionRegisterPdf(
        context: Context,
        bundle: PromotionRegisterPdfBundle
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeCls = bundle.className.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "All" }
        val safeSes = "${bundle.fromSession}_to_${bundle.toSession}".replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Promotion_Register_${safeCls}_$safeSes.pdf")

        val pdf = PdfDocument()
        try {
            val rows = bundle.records.sortedWith(
                compareBy<PromotionRecord> { it.fromSection }
                    .thenBy { it.fromRollNo }
                    .thenBy { it.studentName.lowercase(Locale.US) }
            )
            val rowsPerPage = 24
            val chunks = if (rows.isEmpty()) listOf(emptyList()) else rows.chunked(rowsPerPage)

            chunks.forEachIndexed { pageIndex, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                drawPromotionRegisterPage(
                    canvas = page.canvas,
                    bundle = bundle,
                    pageRows = pageRows,
                    pageNumber = pageIndex + 1,
                    totalPages = chunks.size,
                    startSerial = pageIndex * rowsPerPage + 1,
                    context = context
                )
                pdf.finishPage(page)
            }
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    fun renderPromotionRegisterPreviewBitmaps(
        bundle: PromotionRegisterPdfBundle,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val rows = bundle.records.sortedWith(
            compareBy<PromotionRecord> { it.fromSection }
                .thenBy { it.fromRollNo }
                .thenBy { it.studentName.lowercase(Locale.US) }
        )
        val rowsPerPage = 24
        val chunks = if (rows.isEmpty()) listOf(emptyList()) else rows.chunked(rowsPerPage)
        return chunks.mapIndexed { pageIndex, pageRows ->
            val bmp = Bitmap.createBitmap(A4_WIDTH, A4_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawPromotionRegisterPage(
                canvas = canvas,
                bundle = bundle,
                pageRows = pageRows,
                pageNumber = pageIndex + 1,
                totalPages = chunks.size,
                startSerial = pageIndex * rowsPerPage + 1,
                context = context
            )
            bmp
        }
    }

    private fun drawPromotionRegisterPage(
        canvas: Canvas,
        bundle: PromotionRegisterPdfBundle,
        pageRows: List<PromotionRecord>,
        pageNumber: Int,
        totalPages: Int,
        startSerial: Int,
        context: Context? = null
    ) {
        val margin = 26f
        val contentWidth = A4_WIDTH - margin * 2

        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 14f, bold = true, color = COLOR_NAVY)
        val sectionTitlePaint = PdfTypographyAndMoneyHelper.paint(context, 10f, bold = true, color = COLOR_NAVY)
        val subtitlePaint = PdfTypographyAndMoneyHelper.paint(context, 9.5f, bold = false, color = COLOR_SLATE)
        val fatherPaint = PdfTypographyAndMoneyHelper.paint(context, 7f, bold = false, color = COLOR_SLATE)
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            style = Paint.Style.FILL
        }
        val headerTextPaint = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = true, color = Color.WHITE)
        val cellPaint = PdfTypographyAndMoneyHelper.paint(context, 8f, bold = false, color = Color.BLACK)
        val boldCellPaint = PdfTypographyAndMoneyHelper.paint(context, 8f, bold = true, color = Color.BLACK)
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BG_TINT
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }

        var y = margin + 12f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(bundle.school.name.ifBlank { "School" }.uppercase(Locale.US), titlePaint, contentWidth),
            margin,
            y,
            titlePaint
        )
        y += 14f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "PROMOTION REGISTER — Class ${bundle.className}  |  Session ${bundle.fromSession} -> ${bundle.toSession}",
                sectionTitlePaint,
                contentWidth
            ),
            margin,
            y,
            sectionTitlePaint
        )
        y += 13f

        val confMs = if (bundle.confirmedAtMs > 0L) bundle.confirmedAtMs else System.currentTimeMillis()
        val confDate = PdfTypographyAndMoneyHelper.istDateTime(confMs)
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "Confirmed By: ${bundle.confirmedByName.ifBlank { "Admin" }}   |   Date: $confDate   |   Page $pageNumber of $totalPages",
                subtitlePaint,
                contentWidth
            ),
            margin,
            y,
            subtitlePaint
        )
        y += 12f

        // Summary chips bar on page 1
        if (pageNumber == 1) {
            val all = bundle.records
            val promoted = all.count { it.decision == PromotionDecision.PROMOTED }
            val grace = all.count { it.decision == PromotionDecision.PROMOTED_BY_GRACE }
            val detained = all.count { it.decision == PromotionDecision.DETAINED }
            val left = all.count { it.decision == PromotionDecision.LEFT }
            val passedOut = all.count { it.decision == PromotionDecision.PASSED_OUT }
            val totalDues = all.sumOf { it.carriedForwardDueRs }

            val boxRect = RectF(margin, y, margin + contentWidth, y + 24f)
            canvas.drawRect(boxRect, stripePaint)
            canvas.drawRect(boxRect, borderPaint)
            val summaryText = "Total: ${all.size}  |  Promoted: $promoted  |  Grace: $grace  |  Detained: $detained  |  Left: $left  |  Passed Out: $passedOut  |  Dues C/F: ${PdfTypographyAndMoneyHelper.money(totalDues)}"
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(summaryText, boldCellPaint, contentWidth - 16f),
                margin + 8f,
                y + 15f,
                boldCellPaint
            )
            y += 32f
        }

        // Table Header
        val colWidths = floatArrayOf(24f, 52f, 108f, 44f, 52f, 78f, 64f, 54f, contentWidth - 476f)
        val headers = listOf("Sr", "Adm No", "Student / Father", "Old", "Annual%", "Decision", "New Class", "Due C/F", "Remarks / Approver")
        val headerHeight = 20f
        canvas.drawRect(margin, y, margin + contentWidth, y + headerHeight, headerBgPaint)

        var x = margin
        headers.forEachIndexed { idx, label ->
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(label, headerTextPaint, colWidths[idx] - 6f),
                x + 3f,
                y + 13f,
                headerTextPaint
            )
            x += colWidths[idx]
        }
        y += headerHeight

        val rowHeight = 26f
        pageRows.forEachIndexed { idx, rec ->
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, stripePaint)
            }
            canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, borderPaint)

            val decisionColor = when (rec.decision) {
                PromotionDecision.PROMOTED, PromotionDecision.PASSED_OUT -> COLOR_GREEN
                PromotionDecision.PROMOTED_BY_GRACE -> COLOR_AMBER
                PromotionDecision.DETAINED, PromotionDecision.LEFT -> COLOR_RED
                PromotionDecision.NEEDS_REVIEW -> COLOR_SLATE
            }
            val newClassLabel = when {
                rec.isAlumni || rec.decision == PromotionDecision.PASSED_OUT -> "Alumni"
                rec.toClassName.isBlank() -> "—"
                else -> "${rec.toClassName}-${rec.toSection} #${rec.toRollNo}"
            }
            val remarkLine = buildString {
                if (rec.graceRemark.isNotBlank()) {
                    append(rec.graceRemark)
                    if (rec.graceApprovedByName.isNotBlank()) append(" (${rec.graceApprovedByName})")
                } else {
                    append("—")
                }
            }

            var cx = margin
            canvas.drawText((startSerial + idx).toString(), cx + 3f, y + 14f, cellPaint); cx += colWidths[0]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(rec.admNo.ifBlank { "—" }, cellPaint, colWidths[1] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[1]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(rec.studentName, boldCellPaint, colWidths[2] - 6f), cx + 3f, y + 11f, boldCellPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(rec.fatherName, fatherPaint, colWidths[2] - 6f), cx + 3f, y + 21f, fatherPaint)
            cx += colWidths[2]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText("${rec.fromSection}#${rec.fromRollNo}", cellPaint, colWidths[3] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[3]
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText("${String.format(Locale.US, "%.1f", rec.annualPercent)}% ${rec.annualResultStatus.name.take(1)}", cellPaint, colWidths[4] - 6f),
                cx + 3f,
                y + 14f,
                cellPaint
            ); cx += colWidths[4]
            boldCellPaint.color = decisionColor
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(rec.decision.labelEn, boldCellPaint, colWidths[5] - 6f), cx + 3f, y + 14f, boldCellPaint)
            boldCellPaint.color = Color.BLACK
            cx += colWidths[5]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(newClassLabel, cellPaint, colWidths[6] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[6]
            val dueText = if (rec.carriedForwardDueRs > 0) PdfTypographyAndMoneyHelper.money(rec.carriedForwardDueRs) else "—"
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(dueText, cellPaint, colWidths[7] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[7]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(remarkLine, cellPaint, colWidths[8] - 6f), cx + 3f, y + 14f, cellPaint)

            y += rowHeight
        }

        // Signature footer on last page
        if (pageNumber == totalPages) {
            val sigY = (A4_HEIGHT - 48f).coerceAtLeast(y + 26f)
            canvas.drawLine(margin, sigY, margin + 150f, sigY, borderPaint)
            canvas.drawText("Class Teacher / Operator", margin, sigY + 12f, subtitlePaint)
            canvas.drawLine(A4_WIDTH - margin - 150f, sigY, A4_WIDTH - margin, sigY, borderPaint)
            canvas.drawText("Principal / Owner Signature", A4_WIDTH - margin - 150f, sigY + 12f, subtitlePaint)
        }
    }

    fun generateBulkImportReportPdf(
        context: Context,
        report: BulkImportExecutionReport
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp(report.importedAtMs)
        val file = File(dir, "Bulk_Import_Report_$stamp.pdf")

        val pdf = PdfDocument()
        try {
            val rowsPerPage = 26
            val chunks = if (report.rows.isEmpty()) listOf(emptyList()) else report.rows.chunked(rowsPerPage)
            chunks.forEachIndexed { pageIndex, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                drawBulkImportReportPage(page.canvas, report, pageRows, pageIndex + 1, chunks.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    fun renderBulkImportReportPreviewBitmaps(
        report: BulkImportExecutionReport,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val rowsPerPage = 26
        val chunks = if (report.rows.isEmpty()) listOf(emptyList()) else report.rows.chunked(rowsPerPage)
        return chunks.mapIndexed { pageIndex, pageRows ->
            val bmp = Bitmap.createBitmap(A4_WIDTH, A4_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawBulkImportReportPage(canvas, report, pageRows, pageIndex + 1, chunks.size, context)
            bmp
        }
    }

    private fun drawBulkImportReportPage(
        canvas: Canvas,
        report: BulkImportExecutionReport,
        pageRows: List<BulkImportPreviewRow>,
        pageNumber: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val margin = 26f
        val contentWidth = A4_WIDTH - margin * 2
        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 13.5f, bold = true, color = COLOR_NAVY)
        val subPaint = PdfTypographyAndMoneyHelper.paint(context, 9f, bold = false, color = COLOR_SLATE)
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY }
        val headerTxt = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = true, color = Color.WHITE)
        val cellPaint = PdfTypographyAndMoneyHelper.paint(context, 8f, bold = false, color = Color.BLACK)
        val summaryBoldPaint = PdfTypographyAndMoneyHelper.paint(context, 8f, bold = true, color = Color.BLACK)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_TINT }

        var y = margin + 12f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText("${report.schoolName.ifBlank { "School" }} — BULK STUDENT IMPORT REPORT", titlePaint, contentWidth),
            margin,
            y,
            titlePaint
        )
        y += 14f
        val dateText = PdfTypographyAndMoneyHelper.istDateTime(if (report.importedAtMs > 0L) report.importedAtMs else System.currentTimeMillis())
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "Session: ${report.session}  |  File: ${report.fileName}  |  By: ${report.actorName}  |  $dateText  |  Page $pageNumber/$totalPages",
                subPaint,
                contentWidth
            ),
            margin,
            y,
            subPaint
        )
        y += 14f

        if (pageNumber == 1) {
            canvas.drawRect(margin, y, margin + contentWidth, y + 24f, stripePaint)
            canvas.drawRect(margin, y, margin + contentWidth, y + 24f, borderPaint)
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(
                    "Total Rows: ${report.totalRows}   |   Added: ${report.addedCount}   |   Updated: ${report.updatedCount}   |   Skipped: ${report.skippedCount}   |   Errors: ${report.errorCount}",
                    summaryBoldPaint,
                    contentWidth - 16f
                ),
                margin + 8f,
                y + 15f,
                summaryBoldPaint
            )
            y += 32f
        }

        val colWidths = floatArrayOf(30f, 54f, 115f, 52f, 64f, 82f, contentWidth - 397f)
        val headers = listOf("Row", "Status", "Student Name", "Class", "Adm No", "Mobile (+91)", "Notes / Problems")
        canvas.drawRect(margin, y, margin + contentWidth, y + 18f, headerBg)
        var x = margin
        headers.forEachIndexed { idx, h ->
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(h, headerTxt, colWidths[idx] - 6f), x + 3f, y + 12f, headerTxt)
            x += colWidths[idx]
        }
        y += 18f

        val rowHeight = 23f
        pageRows.forEachIndexed { idx, r ->
            if (idx % 2 == 1) canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, stripePaint)
            canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, borderPaint)
            val note = when (r.action) {
                ImportRowAction.ADD -> "Imported"
                ImportRowAction.UPDATE -> r.updateDiffs.joinToString("; ") { "${it.fieldLabel}: ${it.newValue}" }.ifBlank { "Updated" }
                ImportRowAction.SKIP -> "Skipped"
                ImportRowAction.ERROR -> r.problems.joinToString("; ") { it.message }
            }
            var cx = margin
            canvas.drawText(r.rowNumber.toString(), cx + 3f, y + 14f, cellPaint); cx += colWidths[0]
            cellPaint.color = when (r.action) {
                ImportRowAction.ADD -> COLOR_GREEN
                ImportRowAction.UPDATE -> COLOR_AMBER
                ImportRowAction.ERROR -> COLOR_RED
                ImportRowAction.SKIP -> COLOR_SLATE
            }
            canvas.drawText(r.action.name, cx + 3f, y + 14f, cellPaint)
            cellPaint.color = Color.BLACK
            cx += colWidths[1]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(r.values.name, cellPaint, colWidths[2] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[2]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText("${r.values.className}-${r.values.section}", cellPaint, colWidths[3] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[3]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(r.values.admNo.ifBlank { "—" }, cellPaint, colWidths[4] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[4]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(r.normalizedMobile.ifBlank { r.values.mobile }, cellPaint, colWidths[5] - 6f), cx + 3f, y + 14f, cellPaint); cx += colWidths[5]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(note, cellPaint, colWidths[6] - 6f), cx + 3f, y + 14f, cellPaint)
            y += rowHeight
        }
    }

    private data class ErrorReportPdfLine(
        val rowNumber: Int,
        val isBlocking: Boolean,
        val field: String,
        val problem: String
    )

    fun generateBulkImportErrorReportPdf(
        context: Context,
        schoolName: String,
        session: String,
        fileName: String,
        previewRows: List<BulkImportPreviewRow>
    ): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp()
        val file = File(dir, "Bulk_Import_Error_Report_$stamp.pdf")
        val lines = flattenErrorReportLines(previewRows)
        val rowsPerPage = 24
        val chunks = if (lines.isEmpty()) listOf(emptyList()) else lines.chunked(rowsPerPage)

        val pdf = PdfDocument()
        try {
            chunks.forEachIndexed { pageIndex, pageLines ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                drawBulkImportErrorReportPage(
                    canvas = page.canvas,
                    schoolName = schoolName,
                    session = session,
                    fileName = fileName,
                    totalErrors = lines.count { it.isBlocking },
                    totalWarnings = lines.count { !it.isBlocking },
                    pageLines = pageLines,
                    pageNumber = pageIndex + 1,
                    totalPages = chunks.size,
                    context = context
                )
                pdf.finishPage(page)
            }
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    fun renderBulkImportErrorReportPreviewBitmaps(
        schoolName: String,
        session: String,
        fileName: String,
        previewRows: List<BulkImportPreviewRow>,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val lines = flattenErrorReportLines(previewRows)
        val rowsPerPage = 24
        val chunks = if (lines.isEmpty()) listOf(emptyList()) else lines.chunked(rowsPerPage)
        return chunks.mapIndexed { pageIndex, pageLines ->
            val bmp = Bitmap.createBitmap(A4_WIDTH, A4_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawBulkImportErrorReportPage(
                canvas = canvas,
                schoolName = schoolName,
                session = session,
                fileName = fileName,
                totalErrors = lines.count { it.isBlocking },
                totalWarnings = lines.count { !it.isBlocking },
                pageLines = pageLines,
                pageNumber = pageIndex + 1,
                totalPages = chunks.size,
                context = context
            )
            bmp
        }
    }

    private fun flattenErrorReportLines(previewRows: List<BulkImportPreviewRow>): List<ErrorReportPdfLine> =
        previewRows.sortedBy { it.rowNumber }.flatMap { row ->
            row.problems.map { p ->
                ErrorReportPdfLine(
                    rowNumber = row.rowNumber,
                    isBlocking = p.isBlocking,
                    field = p.kind.reportFieldEn,
                    problem = p.message
                )
            }
        }

    private fun drawBulkImportErrorReportPage(
        canvas: Canvas,
        schoolName: String,
        session: String,
        fileName: String,
        totalErrors: Int,
        totalWarnings: Int,
        pageLines: List<ErrorReportPdfLine>,
        pageNumber: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val margin = 26f
        val contentWidth = A4_WIDTH - margin * 2
        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 13.5f, bold = true, color = COLOR_NAVY)
        val subPaint = PdfTypographyAndMoneyHelper.paint(context, 9f, bold = false, color = COLOR_SLATE)
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY }
        val headerTxt = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = true, color = Color.WHITE)
        val cellPaint = PdfTypographyAndMoneyHelper.paint(context, 8f, bold = false, color = Color.BLACK)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_TINT }

        var y = margin + 12f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText("${schoolName.ifBlank { "School" }} — BULK IMPORT ERROR REPORT", titlePaint, contentWidth),
            margin,
            y,
            titlePaint
        )
        y += 14f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                "Session: $session  |  File: $fileName  |  Errors: $totalErrors  |  Warnings: $totalWarnings  |  Page $pageNumber/$totalPages",
                subPaint,
                contentWidth
            ),
            margin,
            y,
            subPaint
        )
        y += 14f

        val colWidths = floatArrayOf(36f, 58f, 92f, contentWidth - 186f)
        val headers = listOf("Row", "Severity", "Field", "Problem")
        canvas.drawRect(margin, y, margin + contentWidth, y + 18f, headerBg)
        var x = margin
        headers.forEachIndexed { idx, h ->
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(h, headerTxt, colWidths[idx] - 6f), x + 3f, y + 12f, headerTxt)
            x += colWidths[idx]
        }
        y += 18f

        val rowHeight = 28f
        if (pageLines.isEmpty()) {
            canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, borderPaint)
            canvas.drawText("No blocking errors or warnings detected.", margin + 8f, y + 17f, cellPaint)
            return
        }

        pageLines.forEachIndexed { idx, item ->
            if (idx % 2 == 1) canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, stripePaint)
            canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, borderPaint)
            var cx = margin
            canvas.drawText(item.rowNumber.toString(), cx + 4f, y + 16f, cellPaint); cx += colWidths[0]
            cellPaint.color = if (item.isBlocking) COLOR_RED else COLOR_AMBER
            canvas.drawText(if (item.isBlocking) "ERROR" else "WARNING", cx + 4f, y + 16f, cellPaint)
            cellPaint.color = Color.BLACK
            cx += colWidths[1]
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(item.field, cellPaint, colWidths[2] - 8f), cx + 4f, y + 16f, cellPaint); cx += colWidths[2]

            val wrapped = PdfTypographyAndMoneyHelper.wrap(item.problem, cellPaint, colWidths[3] - 8f)
            when {
                wrapped.isEmpty() -> Unit
                wrapped.size == 1 -> canvas.drawText(wrapped[0], cx + 4f, y + 16f, cellPaint)
                else -> {
                    canvas.drawText(wrapped[0], cx + 4f, y + 11f, cellPaint)
                    val second = if (wrapped.size > 2) {
                        PdfTypographyAndMoneyHelper.fitText(wrapped.drop(1).joinToString(" "), cellPaint, colWidths[3] - 8f)
                    } else {
                        wrapped[1]
                    }
                    canvas.drawText(second, cx + 4f, y + 22f, cellPaint)
                }
            }
            y += rowHeight
        }
    }
}
