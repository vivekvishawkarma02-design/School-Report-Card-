package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.ClassBroadsheetEngine
import com.example.domain.ResultAnalysisExamFilter
import java.io.File
import java.io.FileOutputStream

data class BlankAwardListSubjectSpec(
    val subjectName: String,
    val maxMarks: Int
)

data class BlankAwardListPdfRequest(
    val school: SchoolEntity,
    val session: String,
    val examFilter: ResultAnalysisExamFilter,
    val className: String,
    val section: String,
    val subjects: List<BlankAwardListSubjectSpec>,
    val students: List<StudentEntity>,
    val generatedByName: String = "",
    val generatedAtMs: Long = System.currentTimeMillis(),
    val isHindi: Boolean = false
)

/**
 * Generates an A4 Portrait Blank Award List PDF strictly for handwritten marks entry.
 * Contains ONLY student roster details (Roll + Student Name) and empty entry boxes—never
 * any marks data.
 */
object BlankAwardListPdfGenerator {

    const val A4_PORTRAIT_WIDTH = 595
    const val A4_PORTRAIT_HEIGHT = 842

    private const val MARGIN = 26f
    private const val CONTENT_WIDTH = A4_PORTRAIT_WIDTH - MARGIN * 2f // 543f
    private const val TABLE_START_Y = 104f
    private const val MAX_DRAW_Y = A4_PORTRAIT_HEIGHT - 76f
    private const val HEADER_H = 22f
    private const val ROW_H = 22f

    private data class AwardPageSpec(
        val subjectSpec: BlankAwardListSubjectSpec,
        val studentSlice: List<StudentEntity>,
        val isLastPageOfSubject: Boolean
    )

    fun generatePdf(context: Context, request: BlankAwardListPdfRequest): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeClass = request.className.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Class" }
        val safeSec = request.section.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Sec" }
        val safeExam = request.examFilter.key.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val subjTag = if (request.subjects.size == 1) {
            request.subjects.first().subjectName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(16).ifBlank { "Subject" }
        } else {
            "All_Subjects"
        }
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp(request.generatedAtMs)
        val file = File(dir, "Blank_Award_List_${safeClass}_${safeSec}_${subjTag}_${safeExam}_$stamp.pdf")

        val pages = buildPageSpecs(request)
        val pdf = PdfDocument()
        try {
            var drewNativePages = false
            for (pageIndex in pages.indices) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    A4_PORTRAIT_WIDTH,
                    A4_PORTRAIT_HEIGHT,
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
            pageWidth = A4_PORTRAIT_WIDTH,
            pageHeight = A4_PORTRAIT_HEIGHT,
            expectedPageCount = pages.size,
            tagLabel = "Blank Award List ${request.className}-${request.section}"
        ) {
            renderPreviewBitmaps(request, context)
        }
        return file
    }

    fun renderPreviewBitmaps(
        request: BlankAwardListPdfRequest,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val pages = buildPageSpecs(request)
        return pages.mapIndexed { idx, spec ->
            val bmp = Bitmap.createBitmap(A4_PORTRAIT_WIDTH, A4_PORTRAIT_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            drawPage(canvas, request, spec, idx + 1, pages.size, context)
            bmp
        }
    }

    private fun buildPageSpecs(request: BlankAwardListPdfRequest): List<AwardPageSpec> {
        val sortedStudents = ClassBroadsheetEngine.sortStudentsByRollAndName(request.students)
        val subjectList = request.subjects.ifEmpty {
            listOf(BlankAwardListSubjectSpec(subjectName = "Subject", maxMarks = request.examFilter.maxPerSubject))
        }
        val rowsPerPage = ((MAX_DRAW_Y - TABLE_START_Y - HEADER_H) / ROW_H).toInt().coerceAtLeast(16)

        val pages = mutableListOf<AwardPageSpec>()
        for (subj in subjectList) {
            if (sortedStudents.isEmpty()) {
                pages += AwardPageSpec(subj, emptyList(), isLastPageOfSubject = true)
            } else {
                var idx = 0
                while (idx < sortedStudents.size) {
                    val end = (idx + rowsPerPage).coerceAtMost(sortedStudents.size)
                    pages += AwardPageSpec(
                        subjectSpec = subj,
                        studentSlice = sortedStudents.subList(idx, end),
                        isLastPageOfSubject = end >= sortedStudents.size
                    )
                    idx = end
                }
            }
        }
        return pages
    }

    private fun drawPage(
        canvas: Canvas,
        request: BlankAwardListPdfRequest,
        spec: AwardPageSpec,
        pageNumber: Int,
        totalPages: Int,
        context: Context?
    ) {
        val hi = request.isHindi
        val examLabel = if (hi) request.examFilter.labelHi else request.examFilter.labelEn
        val classSec = "${request.className}-${request.section}"
        val titleText = if (hi) {
            "खाली अवॉर्ड-लिस्ट — $examLabel, $classSec, ${request.session}"
        } else {
            "Blank Award List — $examLabel, $classSec, ${request.session}"
        }
        val subtitleText = if (hi) {
            "विषय: ${spec.subjectSpec.subjectName}  |  अधिकतम अंक: ${spec.subjectSpec.maxMarks}  |  दिनांक: _______________"
        } else {
            "Subject: ${spec.subjectSpec.subjectName}  |  Max Marks: ${spec.subjectSpec.maxMarks}  |  Date: _______________"
        }

        val yStart = ResultPrintSharedHeader.drawSchoolHeader(
            canvas = canvas,
            pageWidth = A4_PORTRAIT_WIDTH,
            margin = MARGIN,
            school = request.school,
            titleText = titleText,
            subtitleText = subtitleText,
            context = context
        ).coerceAtLeast(TABLE_START_Y - 12f)

        val hdrBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ResultPrintSharedHeader.COLOR_NAVY }
        val hdrTxtPaint = PdfTypographyAndMoneyHelper.paint(context, 8f, bold = true, color = Color.WHITE)
        val cellPaint = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = false, color = Color.BLACK)
        val boldPaint = PdfTypographyAndMoneyHelper.paint(context, 8.2f, bold = true, color = Color.BLACK)
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ResultPrintSharedHeader.COLOR_BG_TINT }
        val boxBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ResultPrintSharedHeader.COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }

        // Columns: Roll | Student name | Marks obtained (empty box) | In words (empty) | Remarks
        val colWidths = floatArrayOf(38f, 175f, 88f, 146f, CONTENT_WIDTH - 447f)
        val headers = if (hi) {
            listOf("रोल", "छात्र का नाम", "प्राप्तांक", "शब्दों में", "टिप्पणी")
        } else {
            listOf("Roll", "Student Name", "Marks Obtained", "In Words", "Remarks")
        }

        var y = yStart
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + HEADER_H, hdrBgPaint)
        var hx = MARGIN
        headers.forEachIndexed { idx, label ->
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(label, hdrTxtPaint, colWidths[idx] - 6f),
                hx + 4f,
                y + 14.5f,
                hdrTxtPaint
            )
            hx += colWidths[idx]
        }
        y += HEADER_H

        if (spec.studentSlice.isEmpty()) {
            canvas.drawText(
                if (hi) "इस कक्षा-सेक्शन में कोई छात्र नहीं है।" else "No students in this class-section.",
                MARGIN + 6f,
                y + 18f,
                cellPaint
            )
        } else {
            spec.studentSlice.forEachIndexed { idx, st ->
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + ROW_H, stripePaint)
                }
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + ROW_H, boxBorderPaint)

                var cx = MARGIN
                canvas.drawText(
                    if (st.rollNo > 0) st.rollNo.toString() else "—",
                    cx + 4f,
                    y + 14.5f,
                    cellPaint
                )
                cx += colWidths[0]

                canvas.drawLine(cx, y, cx, y + ROW_H, boxBorderPaint)
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(st.name, boldPaint, colWidths[1] - 8f),
                    cx + 4f,
                    y + 14.5f,
                    boldPaint
                )
                cx += colWidths[1]

                // Strictly empty boxes for Marks Obtained, In Words, Remarks
                for (emptyIdx in 2..4) {
                    canvas.drawLine(cx, y, cx, y + ROW_H, boxBorderPaint)
                    val innerBox = RectF(cx + 3f, y + 3f, cx + colWidths[emptyIdx] - 3f, y + ROW_H - 3f)
                    canvas.drawRect(innerBox, boxBorderPaint)
                    cx += colWidths[emptyIdx]
                }

                y += ROW_H
            }
        }

        // Signature lines near bottom above footer
        val sigLineY = (A4_PORTRAIT_HEIGHT - 44f).coerceAtLeast(y + 24f).coerceAtMost(A4_PORTRAIT_HEIGHT - 42f)
        val sigLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ResultPrintSharedHeader.COLOR_SLATE
            strokeWidth = 0.8f
        }
        val sigLabelPaint = PdfTypographyAndMoneyHelper.paint(
            context,
            8f,
            bold = true,
            color = ResultPrintSharedHeader.COLOR_SLATE
        )
        canvas.drawLine(MARGIN, sigLineY, MARGIN + 175f, sigLineY, sigLinePaint)
        canvas.drawText(
            if (hi) "विषय शिक्षक / निरीक्षक के हस्ताक्षर" else "Teacher / Invigilator Signature",
            MARGIN,
            sigLineY + 11f,
            sigLabelPaint
        )
        canvas.drawLine(MARGIN + CONTENT_WIDTH - 175f, sigLineY, MARGIN + CONTENT_WIDTH, sigLineY, sigLinePaint)
        canvas.drawText(
            if (hi) "परीक्षा प्रभारी के हस्ताक्षर" else "Exam In-charge Signature",
            MARGIN + CONTENT_WIDTH - 175f,
            sigLineY + 11f,
            sigLabelPaint
        )

        ResultPrintSharedHeader.drawPageFooter(
            canvas = canvas,
            pageWidth = A4_PORTRAIT_WIDTH,
            pageHeight = A4_PORTRAIT_HEIGHT,
            margin = MARGIN,
            generatedByName = request.generatedByName,
            generatedAtMs = request.generatedAtMs,
            pageNumber = pageNumber,
            totalPages = totalPages,
            isHindi = hi,
            context = context
        )
    }
}
