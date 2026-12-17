package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamSeatAllocation
import com.example.domain.StockItemSummary
import com.example.domain.TransportDuesSummary
import com.example.domain.TransportMonthDueStudentRow
import com.example.domain.TransportMonthlyProfitLossReport
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportRouteSummary
import com.example.domain.TransportTripType
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ExamTimetablePdfBundle(
    val school: SchoolEntity,
    val exam: ExamScheduleRecord,
    val className: String,
    val entries: List<ExamScheduleEntry>
)

data class AdmitCardStudentItem(
    val student: StudentEntity,
    val seat: ExamSeatAllocation?,
    val entries: List<ExamScheduleEntry>
)

data class AdmitCardsPdfBundle(
    val school: SchoolEntity,
    val exam: ExamScheduleRecord,
    val className: String,
    val items: List<AdmitCardStudentItem>,
    val signatures: com.example.domain.ResolvedDocumentSignatures? = null
)

data class RoomSeatingPdfBundle(
    val school: SchoolEntity,
    val exam: ExamScheduleRecord,
    val room: ExamRoomRecord,
    val allocations: List<ExamSeatAllocation>
)

data class DutyListPdfBundle(
    val school: SchoolEntity,
    val exam: ExamScheduleRecord,
    val duties: List<ExamInvigilatorDutyRecord>
)

data class StockReportPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val generatedDateIso: String,
    val summaries: List<StockItemSummary>
)

data class TransportRoutePdfBundle(
    val school: SchoolEntity,
    val session: String,
    val generatedDateIso: String,
    val summary: TransportRouteSummary
)

data class TransportDuesPdfBundle(
    val school: SchoolEntity,
    val session: String,
    val generatedDateIso: String,
    val duesSummary: TransportDuesSummary,
    val unassignedStudents: List<StudentEntity>,
    val routes: List<TransportRouteRecord>
)

data class TransportMonthlySummaryPdfBundle(
    val school: SchoolEntity,
    val generatedDateIso: String,
    val report: TransportMonthlyProfitLossReport
)

/**
 * Offline Native Vector A4 PDF Generators for Exams, Stock & Transport:
 * 1. Class Exam Timetable (A4 Portrait)
 * 2. Student Admit Cards (A4 Portrait, 2 cards per page with dashed cut line, logo, student photo,
 *    roll no, class, subjects with dates & times, room & seat, instructions, signatures)
 * 3. Seating List per Room (A4 Portrait, seat numbers + Student/Class/Roll + Invigilator Signature column)
 * 4. Invigilator Duty List (A4 Portrait, slot-wise room duties + per-teacher duty load summary)
 * 5. Stock Summary & Low-Stock Report (A4 Portrait)
 * 6. Transport Route-Wise Student List (A4 Portrait)
 * 7. Transport Driver's List with Guardian Mobiles (A4 Portrait, large print for bus/van drivers)
 */
object ExamsStockTransportPdfGenerator {

    const val A4_W = 595
    const val A4_H = 842
    private const val MARGIN = 26f
    private const val TEXT_SCALE = 4f
    private const val LETTER_SPACING_EM = 0.015f

    private val COLOR_PRIMARY = Color.parseColor("#1E3A5F")
    private val COLOR_ACCENT = Color.parseColor("#0F766E")
    private val COLOR_TINT = Color.parseColor("#EEF4FA")
    private val COLOR_ZEBRA = Color.parseColor("#F8FAFC")
    private val COLOR_BORDER = Color.parseColor("#64748B")
    private val COLOR_LIGHT_BORDER = Color.parseColor("#CBD5E1")
    private val COLOR_TEXT = Color.parseColor("#0F172A")
    private val COLOR_MUTED = Color.parseColor("#475569")
    private val COLOR_GREEN = Color.parseColor("#166534")
    private val COLOR_RED = Color.parseColor("#B91C1C")
    private val COLOR_AMBER_BG = Color.parseColor("#FEF3C7")
    private val COLOR_AMBER_TEXT = Color.parseColor("#92400E")

    // =========================================================================
    // 1. CLASS EXAM TIMETABLE (A4 PORTRAIT)
    // =========================================================================
    fun generateClassTimetablePdf(context: Context, bundle: ExamTimetablePdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "Timetable_${sanitize(bundle.exam.title, "Exam")}_${sanitize(bundle.className, "Class")}.pdf")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            drawClassTimetablePage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderClassTimetablePreviewBitmap(
        bundle: ExamTimetablePdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawClassTimetablePage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawClassTimetablePage(
        canvas: Canvas,
        bundle: ExamTimetablePdfBundle,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "${bundle.exam.title.uppercase(Locale.US)} — EXAM TIMETABLE",
            subtitle = "Class ${bundle.className}  •  Session ${bundle.exam.session}",
            context = context
        )
        y += 10f

        val cols = floatArrayOf(34f, 110f, 195f, 130f, (right - left) - 469f)
        val headers = listOf("S.No", "Date", "Subject", "Time", "Max Marks")
        y = drawTableHeader(canvas, left, y, cols, headers, context)

        val sorted = bundle.entries.sortedWith(compareBy({ it.dateIso }, { it.startTime }))
        if (sorted.isEmpty()) {
            drawScaledText(
                canvas,
                "No papers scheduled for Class ${bundle.className}.",
                left + 8f,
                y + 18f,
                makeTextPaint(10f, COLOR_MUTED, context = context),
                maxWidthPt = right - left - 16f
            )
            y += 30f
        } else {
            sorted.forEachIndexed { idx, entry ->
                val rowH = 22f
                y = drawTableRow(
                    canvas = canvas,
                    left = left,
                    y = y,
                    rowH = rowH,
                    cols = cols,
                    values = listOf(
                        "${idx + 1}",
                        PdfTypographyAndMoneyHelper.istDateFromIso(entry.dateIso),
                        entry.subjectName,
                        "${entry.startTime} - ${entry.endTime}",
                        "${entry.maxMarks}"
                    ),
                    shaded = idx % 2 == 1,
                    context = context
                )
            }
        }

        y += 18f
        drawScaledText(canvas, "Instructions:", left, y, makeTextPaint(9.5f, COLOR_PRIMARY, bold = true, context = context))
        y += 13f
        val instrPaint = makeTextPaint(8.5f, COLOR_MUTED, context = context)
        bundle.exam.admitCardInstructions.lines().filter { it.isNotBlank() }.take(5).forEach { rawLine ->
            val wrapped = PdfTypographyAndMoneyHelper.wrap(rawLine.trim(), instrPaint, (right - left - 8f) * TEXT_SCALE)
            wrapped.take(2).forEach { line ->
                if (y < A4_H - 60f) {
                    drawScaledText(canvas, line, left + 4f, y, instrPaint)
                    y += 12f
                }
            }
        }

        drawFooterSignatures(canvas, "Exam Controller", "Principal", context)
    }

    // =========================================================================
    // 2. STUDENT ADMIT CARDS (A4 PORTRAIT, 2 CARDS PER PAGE)
    // =========================================================================
    fun generateAdmitCardsPdf(context: Context, bundle: AdmitCardsPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "AdmitCards_${sanitize(bundle.exam.title, "Exam")}_${sanitize(bundle.className, "Class")}.pdf")
        val pairs = bundle.items.chunked(2).ifEmpty { listOf(emptyList()) }
        val pdf = PdfDocument()
        try {
            pairs.forEachIndexed { idx, pair ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawAdmitCardPage(page.canvas, bundle.school, bundle.exam, pair, bundle.signatures, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderAdmitCardPreviewBitmaps(
        bundle: AdmitCardsPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val pairs = bundle.items.chunked(2).ifEmpty { listOf(emptyList()) }
        return pairs.map { pair ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawAdmitCardPage(canvas, bundle.school, bundle.exam, pair, bundle.signatures, context)
            canvas.restore()
            bmp
        }
    }

    private fun drawAdmitCardPage(
        canvas: Canvas,
        school: SchoolEntity,
        exam: ExamScheduleRecord,
        pair: List<AdmitCardStudentItem>,
        signatures: com.example.domain.ResolvedDocumentSignatures? = null,
        context: Context? = null
    ) {
        val cardTop1 = 18f
        val cardH = 392f
        val cardTop2 = 432f

        if (pair.isNotEmpty()) {
            drawSingleAdmitCard(canvas, school, exam, pair[0], cardTop1, cardH, signatures, context)
        }
        // Dashed cut line in middle
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        }
        canvas.drawLine(14f, 421f, A4_W - 14f, 421f, dashPaint)
        drawScaledText(canvas, "✂ CUT HERE", A4_W / 2f, 419f, makeTextPaint(7f, COLOR_MUTED, align = Paint.Align.CENTER, context = context))

        if (pair.size > 1) {
            drawSingleAdmitCard(canvas, school, exam, pair[1], cardTop2, cardH, signatures, context)
        }
    }

    private fun drawSingleAdmitCard(
        canvas: Canvas,
        school: SchoolEntity,
        exam: ExamScheduleRecord,
        item: AdmitCardStudentItem,
        topY: Float,
        cardH: Float,
        signatures: com.example.domain.ResolvedDocumentSignatures? = null,
        context: Context? = null
    ) {
        val left = 20f
        val right = A4_W - 20f
        val bottomY = topY + cardH
        val cardW = right - left

        // Outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_PRIMARY
            strokeWidth = 1.6f
        }
        canvas.drawRect(RectF(left, topY, right, bottomY), borderPaint)

        // Header bar
        val hdrH = 50f
        val hdrBg = Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.FILL }
        canvas.drawRect(RectF(left, topY, right, topY + hdrH), hdrBg)

        // Logo box
        val logoBox = RectF(left + 8f, topY + 6f, left + 46f, topY + 44f)
        canvas.drawRoundRect(logoBox, 4f, 4f, Paint().apply { color = Color.WHITE })
        val logoBmp = ImageUtils.decodeBase64ToBitmap(school.logoBase64)
        if (logoBmp != null) {
            canvas.drawBitmap(logoBmp, null, RectF(logoBox.left + 2f, logoBox.top + 2f, logoBox.right - 2f, logoBox.bottom - 2f), null)
        } else {
            drawScaledText(
                canvas,
                school.name.take(3).uppercase(Locale.US),
                logoBox.centerX(),
                logoBox.centerY() + 4f,
                makeTextPaint(9f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
            )
        }

        val hdrTextW = right - (left + 54f) - 10f
        // School title + badge
        drawScaledText(
            canvas,
            school.name.uppercase(Locale.US),
            left + 54f,
            topY + 19f,
            makeTextPaint(11f, Color.WHITE, bold = true, context = context),
            maxWidthPt = hdrTextW
        )
        drawScaledText(
            canvas,
            "${school.address.ifBlank { school.mobile }} • Session ${exam.session}",
            left + 54f,
            topY + 32f,
            makeTextPaint(7.8f, Color.parseColor("#E2E8F0"), context = context),
            maxWidthPt = hdrTextW
        )
        drawScaledText(
            canvas,
            "ADMIT CARD — ${exam.title.uppercase(Locale.US)}",
            left + 54f,
            topY + 44f,
            makeTextPaint(8.8f, Color.parseColor("#FDE68A"), bold = true, context = context),
            maxWidthPt = hdrTextW
        )

        // Student Info + Photo box
        val infoTop = topY + hdrH + 7f
        val photoW = 54f
        val photoH = 64f
        val photoRect = RectF(right - 10f - photoW, infoTop, right - 10f, infoTop + photoH)
        canvas.drawRect(photoRect, Paint().apply { color = COLOR_ZEBRA; style = Paint.Style.FILL })
        canvas.drawRect(photoRect, Paint().apply { color = COLOR_BORDER; style = Paint.Style.STROKE; strokeWidth = 0.8f })
        val photoBmp = ImageUtils.decodeBase64ToBitmap(item.student.photoBase64)
        if (photoBmp != null) {
            canvas.drawBitmap(photoBmp, null, RectF(photoRect.left + 1.5f, photoRect.top + 1.5f, photoRect.right - 1.5f, photoRect.bottom - 1.5f), null)
        } else {
            drawScaledText(canvas, "PHOTO", photoRect.centerX(), photoRect.centerY() + 3f, makeTextPaint(7.5f, COLOR_MUTED, align = Paint.Align.CENTER, context = context))
        }

        val col1X = left + 10f
        val col2X = left + 255f
        val col1ValW = col2X - (col1X + 44f) - 8f
        val col2ValW = photoRect.left - (col2X + 36f) - 8f
        var iy = infoTop + 11f
        val labelPaint = makeTextPaint(8.2f, COLOR_MUTED, bold = true, context = context)
        val valPaint = makeTextPaint(8.8f, COLOR_TEXT, bold = true, context = context)

        drawScaledText(canvas, "Student:", col1X, iy, labelPaint)
        drawScaledText(canvas, item.student.name, col1X + 44f, iy, valPaint, maxWidthPt = col1ValW)
        drawScaledText(canvas, "Class:", col2X, iy, labelPaint)
        drawScaledText(canvas, "${item.student.className} - ${item.student.section}", col2X + 36f, iy, valPaint, maxWidthPt = col2ValW)

        iy += 15f
        drawScaledText(canvas, "Father:", col1X, iy, labelPaint)
        drawScaledText(canvas, item.student.fatherName.ifBlank { "-" }, col1X + 44f, iy, makeTextPaint(8.5f, COLOR_TEXT, context = context), maxWidthPt = col1ValW)
        drawScaledText(canvas, "Roll No:", col2X, iy, labelPaint)
        drawScaledText(canvas, "${item.student.rollNo}  (Adm: ${item.student.admNo})", col2X + 36f, iy, valPaint, maxWidthPt = col2ValW)

        iy += 15f
        val roomLabel = item.seat?.roomName?.ifBlank { "TBA" } ?: "TBA"
        val seatLabel = item.seat?.let { "Seat #${it.seatNumber}" } ?: "TBA"
        drawScaledText(canvas, "Room:", col1X, iy, labelPaint)
        drawScaledText(canvas, roomLabel, col1X + 44f, iy, makeTextPaint(8.8f, COLOR_ACCENT, bold = true, context = context), maxWidthPt = col1ValW)
        drawScaledText(canvas, "Seat No:", col2X, iy, labelPaint)
        drawScaledText(canvas, seatLabel, col2X + 36f, iy, makeTextPaint(8.8f, COLOR_ACCENT, bold = true, context = context), maxWidthPt = col2ValW)

        iy += 15f
        val dobDisp = item.student.dob.ifBlank { "-" }.let { if (it == "-") "-" else PdfTypographyAndMoneyHelper.istDateFromIso(it) }
        drawScaledText(canvas, "D.O.B.:", col1X, iy, labelPaint)
        drawScaledText(canvas, dobDisp, col1X + 44f, iy, makeTextPaint(8.2f, COLOR_TEXT, context = context), maxWidthPt = col1ValW)
        drawScaledText(canvas, "Mobile:", col2X, iy, labelPaint)
        drawScaledText(canvas, item.student.mobile.ifBlank { "-" }, col2X + 36f, iy, makeTextPaint(8.2f, COLOR_TEXT, context = context), maxWidthPt = col2ValW)

        // Subject Timetable grid inside Admit Card (fits up to 8 subjects cleanly; 2-column compact if > 7)
        val tableTop = infoTop + photoH + 6f
        val sortedEntries = item.entries.sortedWith(compareBy({ it.dateIso }, { it.startTime }))
        val tableLeft = left + 8f
        val tableW = cardW - 16f

        if (sortedEntries.size <= 7) {
            val cols = floatArrayOf(80f, tableW - 220f, 100f, 40f)
            var ty = drawMiniTableHeader(canvas, tableLeft, tableTop, cols, listOf("Date", "Subject", "Time", "Invig."), context)
            sortedEntries.forEachIndexed { idx, e ->
                ty = drawMiniTableRow(
                    canvas, tableLeft, ty, 17f, cols,
                    listOf(PdfTypographyAndMoneyHelper.istDateFromIso(e.dateIso), e.subjectName, "${e.startTime}-${e.endTime}", ""),
                    shaded = idx % 2 == 1,
                    context = context
                )
            }
        } else {
            // Two-column compact schedule when a class has 8-14 papers
            val halfW = (tableW - 6f) / 2f
            val cols = floatArrayOf(58f, halfW - 122f, 64f)
            val halfCount = (sortedEntries.size + 1) / 2
            var ty1 = drawMiniTableHeader(canvas, tableLeft, tableTop, cols, listOf("Date", "Subject", "Time"), context)
            var ty2 = drawMiniTableHeader(canvas, tableLeft + halfW + 6f, tableTop, cols, listOf("Date", "Subject", "Time"), context)
            sortedEntries.take(halfCount).forEachIndexed { idx, e ->
                ty1 = drawMiniTableRow(
                    canvas, tableLeft, ty1, 16f, cols,
                    listOf(PdfTypographyAndMoneyHelper.istDateFromIso(e.dateIso), e.subjectName, "${e.startTime}-${e.endTime}"),
                    shaded = idx % 2 == 1,
                    context = context
                )
            }
            sortedEntries.drop(halfCount).take(halfCount).forEachIndexed { idx, e ->
                ty2 = drawMiniTableRow(
                    canvas, tableLeft + halfW + 6f, ty2, 16f, cols,
                    listOf(PdfTypographyAndMoneyHelper.istDateFromIso(e.dateIso), e.subjectName, "${e.startTime}-${e.endTime}"),
                    shaded = idx % 2 == 1,
                    context = context
                )
            }
        }

        // Bottom instructions + Signatures
        val sigY = bottomY - 14f
        val instrY = bottomY - 46f
        val firstInstr = exam.admitCardInstructions.lines().firstOrNull { it.isNotBlank() }.orEmpty()
        drawScaledText(
            canvas,
            "Note: $firstInstr",
            left + 10f,
            instrY,
            makeTextPaint(7.2f, COLOR_MUTED, context = context),
            maxWidthPt = cardW - 20f
        )

        val linePaint = Paint().apply { color = COLOR_BORDER; strokeWidth = 0.7f }
        SignaturePdfDrawHelper.drawSignatureAboveLine(
            canvas = canvas,
            signatures = signatures,
            slot = com.example.domain.SignatureSlot.CLASS_TEACHER,
            anchorX = left + 70f,
            lineY = sigY - 11f,
            maxWidthPt = 100f,
            maxHeightPt = 20f
        )
        canvas.drawLine(left + 14f, sigY - 11f, left + 125f, sigY - 11f, linePaint)
        drawScaledText(canvas, "Class Teacher", left + 70f, sigY, makeTextPaint(7.8f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context))

        SignaturePdfDrawHelper.drawSignatureAboveLine(
            canvas = canvas,
            signatures = signatures,
            slot = com.example.domain.SignatureSlot.EXAM_INCHARGE,
            anchorX = left + cardW / 2f,
            lineY = sigY - 11f,
            maxWidthPt = 100f,
            maxHeightPt = 20f
        )
        canvas.drawLine(left + cardW / 2f - 55f, sigY - 11f, left + cardW / 2f + 55f, sigY - 11f, linePaint)
        drawScaledText(canvas, "Exam Controller", left + cardW / 2f, sigY, makeTextPaint(7.8f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context))

        SignaturePdfDrawHelper.drawSignatureAboveLine(
            canvas = canvas,
            signatures = signatures,
            slot = com.example.domain.SignatureSlot.PRINCIPAL,
            anchorX = right - 70f,
            lineY = sigY - 11f,
            maxWidthPt = 100f,
            maxHeightPt = 20f
        )
        SignaturePdfDrawHelper.drawSchoolSeal(
            canvas = canvas,
            signatures = signatures,
            centerX = right - 148f,
            centerY = sigY - 18f,
            diameterPt = 30f
        )
        canvas.drawLine(right - 125f, sigY - 11f, right - 14f, sigY - 11f, linePaint)
        drawScaledText(canvas, "Principal Signature", right - 70f, sigY, makeTextPaint(7.8f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context))
    }

    // =========================================================================
    // 3. SEATING LIST PER ROOM (A4 PORTRAIT, MULTI-PAGE)
    // =========================================================================
    fun generateSeatingListPdf(context: Context, bundle: RoomSeatingPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "Seating_${sanitize(bundle.exam.title, "Exam")}_${sanitize(bundle.room.roomName, "Room")}.pdf")
        val pages = bundle.allocations.sortedBy { it.seatNumber }.chunked(26).ifEmpty { listOf(emptyList()) }
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawSeatingListPage(page.canvas, bundle, chunk, idx + 1, pages.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderSeatingListPreviewBitmaps(
        bundle: RoomSeatingPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val pages = bundle.allocations.sortedBy { it.seatNumber }.chunked(26).ifEmpty { listOf(emptyList()) }
        return pages.mapIndexed { idx, chunk ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawSeatingListPage(canvas, bundle, chunk, idx + 1, pages.size, context)
            canvas.restore()
            bmp
        }
    }

    private fun drawSeatingListPage(
        canvas: Canvas,
        bundle: RoomSeatingPdfBundle,
        rows: List<ExamSeatAllocation>,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "SEATING PLAN — ${bundle.room.roomName.uppercase(Locale.US)}",
            subtitle = "${bundle.exam.title} (${bundle.exam.session})  •  Occupied: ${bundle.allocations.size}/${bundle.room.capacity}  •  Page $pageNo/$totalPages",
            context = context
        )
        y += 8f

        val totalW = right - left
        val cols = floatArrayOf(46f, 80f, 60f, totalW - 356f, 80f, 90f)
        y = drawTableHeader(canvas, left, y, cols, listOf("Seat", "Class", "Roll No", "Student Name", "Adm No", "Sign"), context)
        rows.forEachIndexed { idx, alloc ->
            y = drawTableRow(
                canvas = canvas,
                left = left,
                y = y,
                rowH = 22f,
                cols = cols,
                values = listOf(
                    "#${alloc.seatNumber}",
                    "${alloc.className}-${alloc.section}",
                    "${alloc.rollNo}",
                    alloc.studentName,
                    alloc.studentAdmNo,
                    ""
                ),
                shaded = idx % 2 == 1,
                context = context
            )
        }
        drawFooterSignatures(canvas, "Invigilator Signature", "Exam Controller", context)
    }

    // =========================================================================
    // 4. INVIGILATOR DUTY LIST (A4 PORTRAIT)
    // =========================================================================
    fun generateDutyListPdf(context: Context, bundle: DutyListPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "DutyList_${sanitize(bundle.exam.title, "Exam")}.pdf")
        val sorted = bundle.duties.sortedWith(compareBy({ it.dateIso }, { it.startTime }, { it.roomName }))
        val pages = sorted.chunked(24).ifEmpty { listOf(emptyList()) }
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawDutyListPage(page.canvas, bundle, chunk, idx + 1, pages.size, isLastPage = idx == pages.lastIndex, context = context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderDutyListPreviewBitmap(
        bundle: DutyListPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val sorted = bundle.duties.sortedWith(compareBy({ it.dateIso }, { it.startTime }, { it.roomName }))
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawDutyListPage(canvas, bundle, sorted.take(24), 1, 1, isLastPage = true, context = context)
        canvas.restore()
        return bmp
    }

    private fun drawDutyListPage(
        canvas: Canvas,
        bundle: DutyListPdfBundle,
        rows: List<ExamInvigilatorDutyRecord>,
        pageNo: Int,
        totalPages: Int,
        isLastPage: Boolean,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "INVIGILATOR DUTY ROSTER",
            subtitle = "${bundle.exam.title} (${bundle.exam.session})  •  Total Duties: ${bundle.duties.size}  •  Page $pageNo/$totalPages",
            context = context
        )
        y += 8f

        val totalW = right - left
        val cols = floatArrayOf(78f, 95f, 100f, totalW - 363f, 90f)
        y = drawTableHeader(canvas, left, y, cols, listOf("Date", "Time", "Room", "Invigilator Teacher", "Signature"), context)
        rows.forEachIndexed { idx, d ->
            y = drawTableRow(
                canvas = canvas,
                left = left,
                y = y,
                rowH = 22f,
                cols = cols,
                values = listOf(
                    PdfTypographyAndMoneyHelper.istDateFromIso(d.dateIso),
                    "${d.startTime}-${d.endTime}",
                    d.roomName,
                    d.teacherName,
                    ""
                ),
                shaded = idx % 2 == 1,
                context = context
            )
        }

        if (isLastPage && bundle.duties.isNotEmpty() && y < A4_H - 125f) {
            y += 14f
            drawScaledText(canvas, "Teacher-Wise Duty Count Summary:", left, y, makeTextPaint(9f, COLOR_PRIMARY, bold = true, context = context))
            y += 13f
            val counts = bundle.duties.groupBy { it.teacherName }.entries.sortedBy { it.key }
            val lineText = counts.joinToString("   |   ") { "${it.key}: ${it.value.size}" }
            val sumPaint = makeTextPaint(8.3f, COLOR_TEXT, context = context)
            PdfTypographyAndMoneyHelper.wrap(lineText, sumPaint, (right - left) * TEXT_SCALE).take(2).forEach { line ->
                drawScaledText(canvas, line, left, y, sumPaint)
                y += 11f
            }
        }
        drawFooterSignatures(canvas, "Exam Controller", "Principal", context)
    }

    // =========================================================================
    // 5. STOCK SUMMARY & LOW-STOCK REPORT (A4 PORTRAIT)
    // =========================================================================
    fun generateStockReportPdf(context: Context, bundle: StockReportPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "StockReport_${sanitize(bundle.session, "Session")}_${sanitize(bundle.generatedDateIso, "Today")}.pdf")
        val pdf = PdfDocument()
        try {
            val pages = bundle.summaries.chunked(24).ifEmpty { listOf(emptyList()) }
            pages.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawStockReportPage(page.canvas, bundle, chunk, idx + 1, pages.size, isLastPage = idx == pages.lastIndex, context = context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderStockReportPreviewBitmap(
        bundle: StockReportPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawStockReportPage(canvas, bundle, bundle.summaries.take(24), 1, 1, isLastPage = true, context = context)
        canvas.restore()
        return bmp
    }

    private fun drawStockReportPage(
        canvas: Canvas,
        bundle: StockReportPdfBundle,
        rows: List<StockItemSummary>,
        pageNo: Int,
        totalPages: Int,
        isLastPage: Boolean,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val lowCount = bundle.summaries.count { it.isLowStock }
        val dateDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(bundle.generatedDateIso)
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "SCHOOL STOCK SUMMARY REPORT",
            subtitle = "Session ${bundle.session}  •  As on $dateDisplay  •  Items: ${bundle.summaries.size}  •  Low Stock: $lowCount  •  Page $pageNo/$totalPages",
            context = context
        )
        y += 8f

        val totalW = right - left
        val cols = floatArrayOf(totalW - 402f, 54f, 44f, 44f, 44f, 44f, 52f, 52f, 68f)
        y = drawTableHeader(
            canvas, left, y, cols,
            listOf("Item Name", "Price", "Open", "In", "Sold", "Adj", "Stock", "Min", "Status"),
            context = context
        )
        rows.forEachIndexed { idx, s ->
            val statusText = when {
                s.currentStock <= 0 -> "OUT"
                s.isLowStock -> "LOW"
                else -> "OK"
            }
            val bgColor = if (s.isLowStock) COLOR_AMBER_BG else if (idx % 2 == 1) COLOR_ZEBRA else Color.WHITE
            y = drawTableRow(
                canvas = canvas,
                left = left,
                y = y,
                rowH = 22f,
                cols = cols,
                values = listOf(
                    "${s.item.name} (${s.item.unit})",
                    PdfTypographyAndMoneyHelper.money(s.item.price),
                    "${s.openingStock}",
                    "+${s.purchasedIn}",
                    "-${s.soldOnReceipts}",
                    if (s.manualAdjustmentsNet >= 0) "+${s.manualAdjustmentsNet}" else "${s.manualAdjustmentsNet}",
                    "${s.currentStock}",
                    "${s.item.lowStockLevel}",
                    statusText
                ),
                shaded = false,
                explicitBgColor = bgColor,
                lastColColor = if (s.currentStock <= 0) COLOR_RED else if (s.isLowStock) COLOR_AMBER_TEXT else COLOR_GREEN,
                context = context
            )
        }

        if (isLastPage) {
            y += 12f
            val totalVal = bundle.summaries.sumOf { it.estimatedStockValueRs }
            val totalSpend = bundle.summaries.sumOf { it.totalPurchaseSpendRs }
            val box = RectF(left, y, right, y + 32f)
            canvas.drawRect(box, Paint().apply { color = COLOR_TINT; style = Paint.Style.FILL })
            canvas.drawRect(box, Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.STROKE; strokeWidth = 0.8f })
            drawScaledText(
                canvas,
                "Total Stock Value (at Selling Price): ${PdfTypographyAndMoneyHelper.money(totalVal)}    •    Total Purchase Spend: ${PdfTypographyAndMoneyHelper.money(totalSpend)}",
                left + 10f,
                y + 20f,
                makeTextPaint(9.2f, COLOR_PRIMARY, bold = true, context = context),
                maxWidthPt = right - left - 20f
            )
        }
        drawFooterSignatures(canvas, "Store In-Charge", "Principal", context)
    }

    // =========================================================================
    // 6. TRANSPORT ROUTE-WISE STUDENT LIST (A4 PORTRAIT)
    // =========================================================================
    fun generateTransportRouteListPdf(context: Context, bundle: TransportRoutePdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "RouteList_${sanitize(bundle.summary.route.routeName, "Route")}.pdf")
        val pages = bundle.summary.assignedStudents.chunked(24).ifEmpty { listOf(emptyList()) }
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawTransportRouteListPage(page.canvas, bundle, chunk, idx + 1, pages.size, isLastPage = idx == pages.lastIndex, context = context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderTransportRouteListPreviewBitmap(
        bundle: TransportRoutePdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawTransportRouteListPage(canvas, bundle, bundle.summary.assignedStudents.take(24), 1, 1, isLastPage = true, context = context)
        canvas.restore()
        return bmp
    }

    private fun drawTransportRouteListPage(
        canvas: Canvas,
        bundle: TransportRoutePdfBundle,
        rows: List<StudentEntity>,
        pageNo: Int,
        totalPages: Int,
        isLastPage: Boolean,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val route = bundle.summary.route
        val rentPart = if (route.monthlyRentRs > 0) " (${PdfTypographyAndMoneyHelper.money(route.monthlyRentRs)}/mo)" else ""
        val ownerTxt = "${route.vehicleOwnership.labelEn}$rentPart"
        val licTxt = route.driverLicenceNo.takeIf { it.isNotBlank() }?.let { " • DL: $it" }.orEmpty()
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "TRANSPORT ROUTE LIST — ${route.routeName.uppercase(Locale.US)}",
            subtitle = "${route.vehicleType} ${route.vehicleNumber.ifBlank { "-" }} ($ownerTxt)  •  Driver: ${route.driverName.ifBlank { "-" }} (${route.driverPhone.ifBlank { "-" }})$licTxt  •  Seats: ${bundle.summary.seatsUsed}/${route.seatCapacity}  •  P$pageNo/$totalPages",
            context = context
        )
        y += 8f

        val totalW = right - left
        val cols = floatArrayOf(28f, totalW - 398f, 55f, 118f, 65f, 76f, 56f)
        y = drawTableHeader(canvas, left, y, cols, listOf("#", "Student Name", "Class", "Stop (Time)", "Trip", "Mob.", "Fee/Mo"), context)
        val startOffset = (pageNo - 1) * 24
        rows.forEachIndexed { idx, st ->
            val stopObj = route.findStop(st.transportStopId, st.transportStopName)
            val stopOrder = stopObj?.let { s ->
                val ord = route.stops.indexOfFirst { it.stopId == s.stopId } + 1
                val tm = s.pickupTime.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                if (ord > 0) "$ord.${s.stopName}$tm" else "${s.stopName}$tm"
            } ?: st.transportStopName.ifBlank { "-" }
            val tripShort = when (TransportTripType.fromRaw(st.transportTripType)) {
                TransportTripType.BOTH_WAYS -> "Both"
                TransportTripType.PICKUP_ONLY -> "Pickup"
                TransportTripType.DROP_ONLY -> "Drop"
            }
            y = drawTableRow(
                canvas = canvas,
                left = left,
                y = y,
                rowH = 22f,
                cols = cols,
                values = listOf(
                    "${startOffset + idx + 1}",
                    st.name,
                    "${st.className}-${st.section}",
                    stopOrder,
                    tripShort,
                    st.mobile.ifBlank { st.secondMobile.ifBlank { "-" } },
                    PdfTypographyAndMoneyHelper.money(st.transportMonthlyAmount)
                ),
                shaded = idx % 2 == 1,
                context = context
            )
        }

        if (isLastPage) {
            y += 12f
            val box = RectF(left, y, right, y + 30f)
            canvas.drawRect(box, Paint().apply { color = COLOR_TINT; style = Paint.Style.FILL })
            canvas.drawRect(box, Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.STROKE; strokeWidth = 0.8f })
            drawScaledText(
                canvas,
                "Students on Route: ${bundle.summary.seatsUsed}/${route.seatCapacity}    •    Expected Monthly Income: ${PdfTypographyAndMoneyHelper.money(bundle.summary.expectedMonthlyIncomeRs)}",
                left + 10f,
                y + 19f,
                makeTextPaint(9.2f, COLOR_PRIMARY, bold = true, context = context),
                maxWidthPt = right - left - 20f
            )
        }
        drawFooterSignatures(canvas, "Transport In-Charge", "Principal", context)
    }

    // =========================================================================
    // 7. TRANSPORT DRIVER'S LIST WITH GUARDIAN MOBILES (A4 PORTRAIT)
    // =========================================================================
    fun generateTransportDriverListPdf(context: Context, bundle: TransportRoutePdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "DriverList_${sanitize(bundle.summary.route.routeName, "Route")}.pdf")
        val pages = bundle.summary.assignedStudents.chunked(22).ifEmpty { listOf(emptyList()) }
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { idx, chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, idx + 1).create())
                drawDriverListPage(page.canvas, bundle, chunk, idx + 1, pages.size, context)
                pdf.finishPage(page)
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderTransportDriverListPreviewBitmap(
        bundle: TransportRoutePdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawDriverListPage(canvas, bundle, bundle.summary.assignedStudents.take(22), 1, 1, context)
        canvas.restore()
        return bmp
    }

    private fun drawDriverListPage(
        canvas: Canvas,
        bundle: TransportRoutePdfBundle,
        rows: List<StudentEntity>,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val route = bundle.summary.route
        val condInfo = route.conductorName.takeIf { it.isNotBlank() }?.let { "  •  Conductor: $it (${route.conductorPhone.ifBlank { "-" }})" }.orEmpty()
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "DRIVER'S PICKUP & DROP CONTACT SHEET",
            subtitle = "Route: ${route.routeName} (${route.vehicleType} ${route.vehicleNumber.ifBlank { "-" }})  •  Driver: ${route.driverName.ifBlank { "-" }} (${route.driverPhone.ifBlank { "-" }})$condInfo  •  P$pageNo/$totalPages",
            context = context
        )
        y += 8f

        val totalW = right - left
        val cols = floatArrayOf(26f, 118f, 54f, totalW - 418f, 108f, 112f)
        y = drawTableHeader(canvas, left, y, cols, listOf("#", "Stop & Time", "Trip", "Student (Class)", "Guardian", "Mobile(s)"), context)
        val startOffset = (pageNo - 1) * 22
        rows.forEachIndexed { idx, st ->
            val stopObj = route.findStop(st.transportStopId, st.transportStopName)
            val stopDisp = stopObj?.let { s ->
                val ord = route.stops.indexOfFirst { it.stopId == s.stopId } + 1
                val tm = s.pickupTime.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                if (ord > 0) "$ord.${s.stopName}$tm" else "${s.stopName}$tm"
            } ?: st.transportStopName.ifBlank { route.routeName }
            val tripShort = when (TransportTripType.fromRaw(st.transportTripType)) {
                TransportTripType.BOTH_WAYS -> "Both"
                TransportTripType.PICKUP_ONLY -> "Pickup"
                TransportTripType.DROP_ONLY -> "Drop"
            }
            val phones = listOf(st.mobile.trim(), st.secondMobile.trim()).filter { it.isNotEmpty() }.joinToString(" / ").ifBlank { "-" }
            y = drawTableRow(
                canvas = canvas,
                left = left,
                y = y,
                rowH = 24f,
                cols = cols,
                values = listOf(
                    "${startOffset + idx + 1}",
                    stopDisp,
                    tripShort,
                    "${st.name} (${st.className}-${st.section})",
                    st.fatherName.ifBlank { st.motherName.ifBlank { "-" } },
                    phones
                ),
                shaded = idx % 2 == 1,
                context = context
            )
        }
        drawFooterSignatures(canvas, "Driver Signature", "Transport In-Charge", context)
    }

    // =========================================================================
    // 8. TRANSPORT DUES, UNASSIGNED STUDENTS & FEE LIST PDF (A4 PORTRAIT)
    // =========================================================================
    fun generateTransportDuesAndFeeListPdf(context: Context, bundle: TransportDuesPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val outFile = File(dir, "TransportDues_${sanitize(bundle.duesSummary.monthCode, "Month")}_${sanitize(bundle.session, "Ses")}.pdf")
        val rowPages = bundle.duesSummary.rows.chunked(22).ifEmpty { listOf(emptyList()) }
        val pdf = PdfDocument()
        try {
            var pageIdx = 1
            val totalPages = rowPages.size + 1
            rowPages.forEach { chunk ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageIdx).create())
                drawTransportDuesRowsPage(page.canvas, bundle, chunk, pageIdx, totalPages, isLastDuesPage = pageIdx == rowPages.size, context = context)
                pdf.finishPage(page)
                pageIdx++
            }
            val schedulePage = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageIdx).create())
            drawTransportUnassignedAndFeeSchedulePage(schedulePage.canvas, bundle, pageIdx, totalPages, context)
            pdf.finishPage(schedulePage)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderTransportDuesPreviewBitmaps(
        bundle: TransportDuesPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val rowPages = bundle.duesSummary.rows.chunked(22).ifEmpty { listOf(emptyList()) }
        val totalPages = rowPages.size + 1
        val out = mutableListOf<Bitmap>()
        rowPages.forEachIndexed { idx, chunk ->
            val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale.toFloat(), scale.toFloat())
            drawTransportDuesRowsPage(canvas, bundle, chunk, idx + 1, totalPages, isLastDuesPage = idx == rowPages.lastIndex, context = context)
            canvas.restore()
            out += bmp
        }
        val bmp2 = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val c2 = Canvas(bmp2)
        c2.drawColor(Color.WHITE)
        c2.save()
        c2.scale(scale.toFloat(), scale.toFloat())
        drawTransportUnassignedAndFeeSchedulePage(c2, bundle, totalPages, totalPages, context)
        c2.restore()
        out += bmp2
        return out
    }

    private fun drawTransportDuesRowsPage(
        canvas: Canvas,
        bundle: TransportDuesPdfBundle,
        rows: List<TransportMonthDueStudentRow>,
        pageNo: Int,
        totalPages: Int,
        isLastDuesPage: Boolean,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val d = bundle.duesSummary
        val dateDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(bundle.generatedDateIso)
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "TRANSPORT DUES REPORT — ${d.monthCode}",
            subtitle = "Session ${bundle.session}  •  As on $dateDisplay  •  Pending Students: ${d.totalStudentsDue}  •  Total Due: ${PdfTypographyAndMoneyHelper.money(d.totalDueRs)}  •  P$pageNo/$totalPages",
            context = context
        )
        y += 8f

        val totalW = right - left
        val cols = floatArrayOf(totalW - 392f, 62f, 108f, 62f, 52f, 54f, 54f)
        y = drawTableHeader(canvas, left, y, cols, listOf("Student Name", "Class", "Route / Stop", "Trip", "Fee", "Paid", "Due"), context)
        if (rows.isEmpty()) {
            drawScaledText(
                canvas,
                "No pending transport dues for ${d.monthCode}.",
                left + 8f,
                y + 18f,
                makeTextPaint(9.5f, COLOR_GREEN, bold = true, context = context),
                maxWidthPt = totalW - 16f
            )
            y += 28f
        } else {
            rows.forEachIndexed { idx, row ->
                val tripShort = when (row.tripType) {
                    TransportTripType.BOTH_WAYS -> "Both"
                    TransportTripType.PICKUP_ONLY -> "Pickup"
                    TransportTripType.DROP_ONLY -> "Drop"
                }
                y = drawTableRow(
                    canvas = canvas,
                    left = left,
                    y = y,
                    rowH = 22f,
                    cols = cols,
                    values = listOf(
                        row.student.name,
                        "${row.student.className}-${row.student.section}",
                        "${row.routeName} • ${row.stopName}",
                        tripShort,
                        PdfTypographyAndMoneyHelper.money(row.scheduledRs),
                        PdfTypographyAndMoneyHelper.money(row.paidRs),
                        PdfTypographyAndMoneyHelper.money(row.dueRs)
                    ),
                    shaded = idx % 2 == 1,
                    lastColColor = COLOR_RED,
                    context = context
                )
            }
        }

        if (isLastDuesPage && y < A4_H - 95f) {
            y += 10f
            val box = RectF(left, y, right, y + 32f)
            canvas.drawRect(box, Paint().apply { color = COLOR_TINT; style = Paint.Style.FILL })
            canvas.drawRect(box, Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.STROKE; strokeWidth = 0.8f })
            drawScaledText(
                canvas,
                "Expected (${d.monthCode}): ${PdfTypographyAndMoneyHelper.money(d.totalExpectedRs)}    •    Collected: ${PdfTypographyAndMoneyHelper.money(d.totalCollectedRs)}    •    Total Due: ${PdfTypographyAndMoneyHelper.money(d.totalDueRs)}",
                left + 10f,
                y + 20f,
                makeTextPaint(9f, COLOR_PRIMARY, bold = true, context = context),
                maxWidthPt = right - left - 20f
            )
        }
        drawFooterSignatures(canvas, "Transport Clerk", "Principal", context)
    }

    private fun drawTransportUnassignedAndFeeSchedulePage(
        canvas: Canvas,
        bundle: TransportDuesPdfBundle,
        pageNo: Int,
        totalPages: Int,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val totalW = right - left
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "TRANSPORT FEE SCHEDULE & STUDENTS NEEDING ROUTE",
            subtitle = "Session ${bundle.session}  •  Routes: ${bundle.routes.size}  •  Without Route: ${bundle.unassignedStudents.size}  •  P$pageNo/$totalPages",
            context = context
        )
        y += 10f

        drawScaledText(canvas, "1. Route & Stop Monthly Fee List", left, y, makeTextPaint(10f, COLOR_PRIMARY, bold = true, context = context))
        y += 6f
        val rCols = floatArrayOf(130f, 88f, 64f, 68f, 64f, totalW - 414f)
        y = drawTableHeader(canvas, left, y, rCols, listOf("Route", "Vehicle No", "Both Ways", "Pickup Only", "Drop Only", "Stops & Custom Fees"), context)
        bundle.routes.take(14).forEachIndexed { idx, rt ->
            val pFee = PdfTypographyAndMoneyHelper.money(if (rt.pickupOnlyFeeRs > 0) rt.pickupOnlyFeeRs else rt.monthlyFeeRs)
            val dFee = PdfTypographyAndMoneyHelper.money(if (rt.dropOnlyFeeRs > 0) rt.dropOnlyFeeRs else rt.monthlyFeeRs)
            val stopsTxt = if (rt.stops.isEmpty()) "Route fee only" else rt.stops.joinToString(", ") {
                val sf = if (it.monthlyFeeRs > 0) " ${PdfTypographyAndMoneyHelper.money(it.monthlyFeeRs)}" else ""
                "${it.stopName}$sf"
            }
            y = drawTableRow(
                canvas, left, y, 22f, rCols,
                listOf(
                    rt.routeName,
                    rt.vehicleNumber.ifBlank { "-" },
                    PdfTypographyAndMoneyHelper.money(rt.monthlyFeeRs),
                    pFee,
                    dFee,
                    stopsTxt
                ),
                shaded = idx % 2 == 1,
                context = context
            )
        }

        y += 16f
        drawScaledText(
            canvas,
            "2. Students Marked on Transport Without a Route (${bundle.unassignedStudents.size})",
            left, y, makeTextPaint(10f, COLOR_RED, bold = true, context = context)
        )
        y += 6f
        if (bundle.unassignedStudents.isEmpty()) {
            drawScaledText(canvas, "All transport students are mapped to a route.", left + 6f, y + 14f, makeTextPaint(8.8f, COLOR_GREEN, context = context))
        } else {
            val uCols = floatArrayOf(30f, 160f, 75f, 95f, totalW - 360f)
            y = drawTableHeader(canvas, left, y, uCols, listOf("#", "Student Name", "Class", "Mobile", "Current Remark / Saved Text"), context)
            bundle.unassignedStudents.take(10).forEachIndexed { idx, st ->
                y = drawTableRow(
                    canvas, left, y, 20f, uCols,
                    listOf(
                        "${idx + 1}",
                        st.name,
                        "${st.className}-${st.section}",
                        st.mobile.ifBlank { "-" },
                        st.transportRouteName.ifBlank { "No route / ${PdfTypographyAndMoneyHelper.money(st.transportMonthlyAmount)}" }
                    ),
                    shaded = idx % 2 == 1,
                    context = context
                )
            }
        }
        drawFooterSignatures(canvas, "Transport Clerk", "Principal", context)
    }

    // =========================================================================
    // 9. TRANSPORT MONTHLY SUMMARY (INCOME VS EXPENSE PROFIT/LOSS A4 PDF)
    // =========================================================================
    fun generateTransportMonthlySummaryPdf(context: Context, bundle: TransportMonthlySummaryPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "phase11_pdfs").apply { mkdirs() }
        val rpt = bundle.report
        val outFile = File(dir, "TransportSummary_${sanitize(rpt.monthCode, "Month")}_${sanitize(rpt.session, "Ses")}.pdf")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            drawTransportMonthlySummaryPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun renderTransportMonthlySummaryPreviewBitmap(
        bundle: TransportMonthlySummaryPdfBundle,
        scale: Int = 2,
        context: Context? = null
    ): Bitmap {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val bmp = Bitmap.createBitmap(A4_W * scale, A4_H * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale.toFloat(), scale.toFloat())
        drawTransportMonthlySummaryPage(canvas, bundle, context)
        canvas.restore()
        return bmp
    }

    private fun drawTransportMonthlySummaryPage(
        canvas: Canvas,
        bundle: TransportMonthlySummaryPdfBundle,
        context: Context? = null
    ) {
        val left = MARGIN
        val right = A4_W - MARGIN
        val totalW = right - left
        val rpt = bundle.report
        val dateDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(bundle.generatedDateIso)
        var y = drawCompactSchoolHeader(
            canvas = canvas,
            school = bundle.school,
            title = "TRANSPORT MONTHLY INCOME & EXPENSE SUMMARY — ${rpt.monthCode}",
            subtitle = "Session ${rpt.session} (${rpt.yearMonthIso})  •  Generated $dateDisplay  •  Cash Book Linked",
            context = context
        )
        y += 10f

        val cols = floatArrayOf(totalW - 392f, 82f, 62f, 62f, 62f, 62f, 62f)
        y = drawTableHeader(canvas, left, y, cols, listOf("Route", "Vehicle", "Expected", "Collected", "Dues", "Expense", "Net P/L"), context)
        rpt.vehicleRows.take(22).forEachIndexed { idx, row ->
            val plColor = if (row.profitOrLossRs >= 0) COLOR_GREEN else COLOR_RED
            val plText = PdfTypographyAndMoneyHelper.money(row.profitOrLossRs, showPlusSign = true)
            y = drawTableRow(
                canvas, left, y, 22f, cols,
                listOf(
                    row.routeName,
                    row.vehicleNumber,
                    PdfTypographyAndMoneyHelper.money(row.expectedIncomeRs),
                    PdfTypographyAndMoneyHelper.money(row.collectedIncomeRs),
                    PdfTypographyAndMoneyHelper.money(row.duesRs),
                    PdfTypographyAndMoneyHelper.money(row.expenseRs),
                    plText
                ),
                shaded = idx % 2 == 1,
                lastColColor = plColor,
                context = context
            )
        }
        if (rpt.unallocatedExpensesRs > 0) {
            val zeroMoney = PdfTypographyAndMoneyHelper.money(0)
            y = drawTableRow(
                canvas, left, y, 22f, cols,
                listOf(
                    "General / Unallocated",
                    "-",
                    zeroMoney,
                    zeroMoney,
                    zeroMoney,
                    PdfTypographyAndMoneyHelper.money(rpt.unallocatedExpensesRs),
                    PdfTypographyAndMoneyHelper.money(-rpt.unallocatedExpensesRs)
                ),
                shaded = false,
                explicitBgColor = COLOR_AMBER_BG,
                lastColColor = COLOR_RED,
                context = context
            )
        }

        y += 14f
        val netColor = if (rpt.netProfitOrLossRs >= 0) COLOR_GREEN else COLOR_RED
        val netText = if (rpt.netProfitOrLossRs >= 0) {
            "PROFIT ${PdfTypographyAndMoneyHelper.money(rpt.netProfitOrLossRs, showPlusSign = true)}"
        } else {
            "LOSS ${PdfTypographyAndMoneyHelper.money(rpt.netProfitOrLossRs)}"
        }
        val box = RectF(left, y, right, y + 48f)
        canvas.drawRect(box, Paint().apply { color = COLOR_TINT; style = Paint.Style.FILL })
        canvas.drawRect(box, Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.STROKE; strokeWidth = 0.9f })
        drawScaledText(
            canvas,
            "Expected Income: ${PdfTypographyAndMoneyHelper.money(rpt.totalExpectedIncomeRs)}    •    Collected: ${PdfTypographyAndMoneyHelper.money(rpt.totalCollectedIncomeRs)}    •    Pending Dues: ${PdfTypographyAndMoneyHelper.money(rpt.totalDuesRs)}",
            left + 10f,
            y + 19f,
            makeTextPaint(9.2f, COLOR_PRIMARY, bold = true, context = context),
            maxWidthPt = right - left - 20f
        )
        drawScaledText(
            canvas,
            "Total Vehicle Expenses (Cash Book): ${PdfTypographyAndMoneyHelper.money(rpt.totalExpenseRs)}        •        School Net Result: $netText",
            left + 10f,
            y + 37f,
            makeTextPaint(9.5f, netColor, bold = true, context = context),
            maxWidthPt = right - left - 20f
        )
        drawFooterSignatures(canvas, "Transport Clerk", "Principal / Treasurer", context)
    }

    // =========================================================================
    // SHARED DRAWING PRIMITIVES
    // =========================================================================
    private fun drawCompactSchoolHeader(
        canvas: Canvas,
        school: SchoolEntity,
        title: String,
        subtitle: String,
        context: Context? = null
    ): Float {
        val left = MARGIN
        val right = A4_W - MARGIN
        val top = 22f
        val hdrH = 66f

        canvas.drawRect(RectF(left, top, right, top + hdrH), Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.FILL })

        val logoBox = RectF(left + 8f, top + 8f, left + 56f, top + 56f)
        canvas.drawRoundRect(logoBox, 5f, 5f, Paint().apply { color = Color.WHITE })
        val logoBmp = ImageUtils.decodeBase64ToBitmap(school.logoBase64)
        if (logoBmp != null) {
            canvas.drawBitmap(logoBmp, null, RectF(logoBox.left + 3f, logoBox.top + 3f, logoBox.right - 3f, logoBox.bottom - 3f), null)
        } else {
            drawScaledText(
                canvas,
                school.name.take(3).uppercase(Locale.US),
                logoBox.centerX(),
                logoBox.centerY() + 5f,
                makeTextPaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.CENTER, context = context)
            )
        }

        val textMaxW = right - (left + 66f) - 10f
        drawScaledText(
            canvas,
            school.name.uppercase(Locale.US),
            left + 66f,
            top + 22f,
            makeTextPaint(12.5f, Color.WHITE, bold = true, context = context),
            maxWidthPt = textMaxW
        )
        drawScaledText(
            canvas,
            title,
            left + 66f,
            top + 40f,
            makeTextPaint(10.5f, Color.parseColor("#FDE68A"), bold = true, context = context),
            maxWidthPt = textMaxW
        )
        drawScaledText(
            canvas,
            subtitle,
            left + 66f,
            top + 55f,
            makeTextPaint(8.2f, Color.parseColor("#E2E8F0"), context = context),
            maxWidthPt = textMaxW
        )
        return top + hdrH
    }

    private fun drawTableHeader(
        canvas: Canvas,
        left: Float,
        y: Float,
        cols: FloatArray,
        headers: List<String>,
        context: Context? = null
    ): Float {
        val rowH = 22f
        val totalW = cols.sum()
        canvas.drawRect(RectF(left, y, left + totalW, y + rowH), Paint().apply { color = COLOR_TINT; style = Paint.Style.FILL })
        val borderPaint = Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        var x = left
        headers.forEachIndexed { idx, h ->
            val w = cols[idx]
            canvas.drawRect(RectF(x, y, x + w, y + rowH), borderPaint)
            drawScaledText(canvas, h, x + 5f, y + 14.5f, makeTextPaint(8.5f, COLOR_PRIMARY, bold = true, context = context), maxWidthPt = w - 8f)
            x += w
        }
        return y + rowH
    }

    private fun drawTableRow(
        canvas: Canvas,
        left: Float,
        y: Float,
        rowH: Float,
        cols: FloatArray,
        values: List<String>,
        shaded: Boolean,
        explicitBgColor: Int? = null,
        lastColColor: Int? = null,
        context: Context? = null
    ): Float {
        val totalW = cols.sum()
        val bg = explicitBgColor ?: if (shaded) COLOR_ZEBRA else Color.WHITE
        canvas.drawRect(RectF(left, y, left + totalW, y + rowH), Paint().apply { color = bg; style = Paint.Style.FILL })
        val borderPaint = Paint().apply { color = COLOR_LIGHT_BORDER; style = Paint.Style.STROKE; strokeWidth = 0.6f }
        var x = left
        values.forEachIndexed { idx, v ->
            val w = cols[idx]
            canvas.drawRect(RectF(x, y, x + w, y + rowH), borderPaint)
            val txtColor = if (idx == values.lastIndex && lastColColor != null) lastColColor else COLOR_TEXT
            val bold = idx == values.lastIndex && lastColColor != null
            drawScaledText(
                canvas,
                v,
                x + 5f,
                y + rowH * 0.65f,
                makeTextPaint(8.3f, txtColor, bold = bold, context = context),
                maxWidthPt = w - 8f
            )
            x += w
        }
        return y + rowH
    }

    private fun drawMiniTableHeader(
        canvas: Canvas,
        left: Float,
        y: Float,
        cols: FloatArray,
        headers: List<String>,
        context: Context? = null
    ): Float {
        val rowH = 16f
        val totalW = cols.sum()
        canvas.drawRect(RectF(left, y, left + totalW, y + rowH), Paint().apply { color = COLOR_TINT; style = Paint.Style.FILL })
        val borderPaint = Paint().apply { color = COLOR_PRIMARY; style = Paint.Style.STROKE; strokeWidth = 0.7f }
        var x = left
        headers.forEachIndexed { idx, h ->
            val w = cols[idx]
            canvas.drawRect(RectF(x, y, x + w, y + rowH), borderPaint)
            drawScaledText(canvas, h, x + 4f, y + 11f, makeTextPaint(7.4f, COLOR_PRIMARY, bold = true, context = context), maxWidthPt = w - 6f)
            x += w
        }
        return y + rowH
    }

    private fun drawMiniTableRow(
        canvas: Canvas,
        left: Float,
        y: Float,
        rowH: Float,
        cols: FloatArray,
        values: List<String>,
        shaded: Boolean,
        context: Context? = null
    ): Float {
        val totalW = cols.sum()
        val bg = if (shaded) COLOR_ZEBRA else Color.WHITE
        canvas.drawRect(RectF(left, y, left + totalW, y + rowH), Paint().apply { color = bg; style = Paint.Style.FILL })
        val borderPaint = Paint().apply { color = COLOR_LIGHT_BORDER; style = Paint.Style.STROKE; strokeWidth = 0.5f }
        var x = left
        values.forEachIndexed { idx, v ->
            val w = cols[idx]
            canvas.drawRect(RectF(x, y, x + w, y + rowH), borderPaint)
            drawScaledText(canvas, v, x + 4f, y + rowH * 0.68f, makeTextPaint(7.4f, COLOR_TEXT, context = context), maxWidthPt = w - 6f)
            x += w
        }
        return y + rowH
    }

    private fun drawFooterSignatures(canvas: Canvas, leftLabel: String, rightLabel: String, context: Context? = null) {
        val sigY = A4_H - 36f
        val linePaint = Paint().apply { color = COLOR_BORDER; strokeWidth = 0.8f }
        canvas.drawLine(MARGIN + 10f, sigY - 12f, MARGIN + 150f, sigY - 12f, linePaint)
        drawScaledText(canvas, leftLabel, MARGIN + 80f, sigY, makeTextPaint(8.8f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context))

        canvas.drawLine(A4_W - MARGIN - 150f, sigY - 12f, A4_W - MARGIN - 10f, sigY - 12f, linePaint)
        drawScaledText(canvas, rightLabel, A4_W - MARGIN - 80f, sigY, makeTextPaint(8.8f, COLOR_TEXT, bold = true, align = Paint.Align.CENTER, context = context))
    }

    private fun makeTextPaint(
        sizePt: Float,
        textColor: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
        context: Context? = null
    ): Paint = PdfTypographyAndMoneyHelper.paint(
        context = context,
        sizePx = sizePt * TEXT_SCALE,
        bold = bold,
        color = textColor,
        align = align,
        letterSpacingEm = LETTER_SPACING_EM
    )

    private fun drawScaledText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
        maxWidthPt: Float? = null
    ) {
        val toDraw = if (maxWidthPt != null) {
            PdfTypographyAndMoneyHelper.fitText(text, paint, maxWidthPt * TEXT_SCALE)
        } else {
            text
        }
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(toDraw, 0f, 0f, paint)
        canvas.restore()
    }

    private fun sanitize(raw: String, fallback: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").take(36).ifBlank { fallback }
}
