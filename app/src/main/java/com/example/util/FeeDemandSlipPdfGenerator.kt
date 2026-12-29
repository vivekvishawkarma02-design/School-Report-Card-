package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.DocumentVerifyEngine
import com.example.domain.FeeCardTemplate
import com.example.domain.FeeSlipDesignSettings
import com.example.domain.StudentDuesListRow
import com.example.domain.UpiPaymentConfig
import com.example.domain.UpiPaymentEngine
import com.example.domain.VerifyDocType
import java.io.File
import java.io.FileOutputStream
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Offline **4-up A4 Portrait** Fee Demand Slip / Challan PDF generator (D4-A Part 2).
 *
 * - Renders 4 independent slips per A4 page (2×2 grid) with dashed cut guides.
 * - Streams strictly **page-by-page** directly onto `PdfDocument` canvas — NO full-dataset
 *   bitmap buffering, safe for 1,500–3,000 students.
 * - Strict per-student isolation: each slip reads exclusively from its own [StudentDuesListRow].
 * - Uses [PdfTypographyAndMoneyHelper] for bundled Devanagari font, Indian `₹` grouping, and IST dates.
 */
object FeeDemandSlipPdfGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val OUTER_MARGIN = 18f
    private const val GUTTER = 14f
    private const val SLIPS_PER_PAGE = 4

    private const val SLIP_W = (PAGE_W - 2f * OUTER_MARGIN - GUTTER) / 2f
    private const val SLIP_H = (PAGE_H - 2f * OUTER_MARGIN - GUTTER) / 2f

    private val INK_PRIMARY = Color.rgb(18, 28, 46)
    private val INK_SECONDARY = Color.rgb(88, 98, 116)
    private val BORDER_COLOR = Color.rgb(160, 170, 186)
    private val CUT_COLOR = Color.rgb(180, 186, 196)
    private val TINT_BG = Color.rgb(240, 244, 250)

    data class Request(
        val school: SchoolEntity,
        val session: String,
        val asOfDateIso: String,
        val dueDateIso: String = "",
        val rows: List<StudentDuesListRow>,
        val isHindi: Boolean = false,
        val upiConfig: UpiPaymentConfig? = null,
        val orgId: String = "",
        val schoolDocId: String = "",
        val designSettings: FeeSlipDesignSettings = FeeSlipDesignSettings()
    )

    fun generate(
        context: Context?,
        request: Request,
        canExport: Boolean = true,
        outputDir: File? = null
    ): File? {
        if (!canExport) return null
        val targetDir = outputDir ?: run {
            val base = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
            File(base, "reports").apply { mkdirs() }
        }
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp()
        val file = File(targetDir, "Fee_Demand_Slips_4up_${request.session}_$stamp.pdf")

        // Pre-allocate paints once and reuse across all 1,500–3,000 slips to avoid GC pressure.
        val design = request.designSettings
        val (accR, accG, accB) = design.accentPreset.colorRgb
        val (tR, tG, tB) = design.accentPreset.tintRgb
        val activeInk = if (design.template == FeeCardTemplate.COMPACT_MINIMAL) INK_PRIMARY else Color.rgb(accR, accG, accB)
        val activeTint = if (design.template == FeeCardTemplate.COMPACT_MINIMAL) Color.WHITE else Color.rgb(tR, tG, tB)
        val upiConfig = if (design.showUpiQrOnSlip) {
            request.upiConfig?.takeIf {
                com.example.data.cloud.LaunchSuiteFeatureFlags.isUpiSlipQrEnabled() && it.isValidForQr
            }
        } else null
        val verifyOrgId = request.orgId
        val verifySchoolDocId = request.schoolDocId
        val schoolPaint = PdfTypographyAndMoneyHelper.paint(context, 9.5f, bold = true, color = activeInk, align = Paint.Align.CENTER)
        val addrPaint = PdfTypographyAndMoneyHelper.paint(context, 6.6f, bold = false, color = INK_SECONDARY, align = Paint.Align.CENTER)
        val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 8.0f, bold = true, color = if (design.template == FeeCardTemplate.MODERN_BAND) Color.WHITE else activeInk, align = Paint.Align.CENTER)
        val labelPaint = PdfTypographyAndMoneyHelper.paint(context, 7.2f, bold = false, color = INK_PRIMARY)
        val labelBoldPaint = PdfTypographyAndMoneyHelper.paint(context, 7.3f, bold = true, color = INK_PRIMARY)
        val numPaint = PdfTypographyAndMoneyHelper.paint(context, 7.2f, bold = false, color = INK_PRIMARY, align = Paint.Align.RIGHT)
        val numBoldPaint = PdfTypographyAndMoneyHelper.paint(context, 7.8f, bold = true, color = activeInk, align = Paint.Align.RIGHT)
        val metaPaint = PdfTypographyAndMoneyHelper.paint(context, 6.6f, bold = false, color = INK_SECONDARY)
        val borderPaint = Paint().apply { color = if (design.template == FeeCardTemplate.COMPACT_MINIMAL) INK_PRIMARY else BORDER_COLOR; strokeWidth = 0.8f; style = Paint.Style.STROKE }
        val tintPaint = Paint().apply { color = activeTint; style = Paint.Style.FILL }
        val modernBandPaint = Paint().apply { color = activeInk; style = Paint.Style.FILL }
        val cutPaint = Paint().apply {
            color = CUT_COLOR
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        val dividerPaint = Paint().apply { color = BORDER_COLOR; strokeWidth = 0.5f }

        val schoolName = request.school.name.trim().ifBlank { "School" }
        val schoolSub = listOf(request.school.address.trim(), request.school.mobile.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" • ")
        val asOfDisp = PdfTypographyAndMoneyHelper.istDateFromIso(request.asOfDateIso).ifBlank { request.asOfDateIso }
        val dueDateDisp = if (request.dueDateIso.isNotBlank()) {
            PdfTypographyAndMoneyHelper.istDateFromIso(request.dueDateIso).ifBlank { request.dueDateIso }
        } else {
            ""
        }

        val doc = PdfDocument()
        try {
            val totalRows = request.rows.size
            val totalPages = if (totalRows == 0) 1 else (totalRows + SLIPS_PER_PAGE - 1) / SLIPS_PER_PAGE
            var rowIndex = 0

            for (pageNo in 1..totalPages) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                val canvas = page.canvas

                // Dashed cut lines dividing the 2×2 grid
                val midX = PAGE_W / 2f
                val midY = PAGE_H / 2f
                canvas.drawLine(midX, OUTER_MARGIN / 2f, midX, PAGE_H - OUTER_MARGIN / 2f, cutPaint)
                canvas.drawLine(OUTER_MARGIN / 2f, midY, PAGE_W - OUTER_MARGIN / 2f, midY, cutPaint)

                if (totalRows == 0) {
                    val emptyMsg = if (request.isHindi) {
                        "चयनित फ़िल्टर के लिए कोई बकाया डिमांड स्लिप नहीं है।"
                    } else {
                        "No pending fee demand slips for the selected filter."
                    }
                    canvas.drawText(emptyMsg, PAGE_W / 2f, PAGE_H / 2f, titlePaint)
                } else {
                    for (slot in 0 until SLIPS_PER_PAGE) {
                        if (rowIndex >= totalRows) break
                        val col = slot % 2
                        val gridRow = slot / 2
                        val left = OUTER_MARGIN + col * (SLIP_W + GUTTER)
                        val top = OUTER_MARGIN + gridRow * (SLIP_H + GUTTER)
                        drawSingleSlip(
                            canvas = canvas,
                            left = left,
                            top = top,
                            row = request.rows[rowIndex],
                            schoolName = schoolName,
                            schoolSub = schoolSub,
                            session = request.session,
                            asOfDisp = asOfDisp,
                            dueDateDisp = dueDateDisp,
                            isHindi = request.isHindi,
                            schoolPaint = schoolPaint,
                            addrPaint = addrPaint,
                            titlePaint = titlePaint,
                            labelPaint = labelPaint,
                            labelBoldPaint = labelBoldPaint,
                            numPaint = numPaint,
                            numBoldPaint = numBoldPaint,
                            metaPaint = metaPaint,
                            borderPaint = borderPaint,
                            tintPaint = tintPaint,
                            modernBandPaint = modernBandPaint,
                            dividerPaint = dividerPaint,
                            upiConfig = upiConfig,
                            orgId = verifyOrgId,
                            schoolDocId = verifySchoolDocId,
                            designSettings = design
                        )
                        rowIndex++
                    }
                }

                doc.finishPage(page)
            }

            FileOutputStream(file).use { out -> doc.writeTo(out) }
            return file
        } finally {
            doc.close()
        }
    }

    private fun drawSingleSlip(
        canvas: Canvas,
        left: Float,
        top: Float,
        row: StudentDuesListRow,
        schoolName: String,
        schoolSub: String,
        session: String,
        asOfDisp: String,
        dueDateDisp: String,
        isHindi: Boolean,
        schoolPaint: Paint,
        addrPaint: Paint,
        titlePaint: Paint,
        labelPaint: Paint,
        labelBoldPaint: Paint,
        numPaint: Paint,
        numBoldPaint: Paint,
        metaPaint: Paint,
        borderPaint: Paint,
        tintPaint: Paint,
        modernBandPaint: Paint,
        dividerPaint: Paint,
        upiConfig: UpiPaymentConfig? = null,
        orgId: String = "",
        schoolDocId: String = "",
        designSettings: FeeSlipDesignSettings = FeeSlipDesignSettings()
    ) {
        val right = left + SLIP_W
        val bottom = top + SLIP_H
        val pad = 10f
        val innerW = SLIP_W - 2f * pad
        val cx = left + SLIP_W / 2f

        // Outer box & header tint matching selected FeeCardTemplate
        canvas.drawRect(left, top, right, bottom, borderPaint)
        when (designSettings.template) {
            FeeCardTemplate.MODERN_BAND -> {
                canvas.drawRect(left, top, right, top + 28f, tintPaint)
                canvas.drawRect(left, top + 28f, right, top + 46f, modernBandPaint)
            }
            FeeCardTemplate.COMPACT_MINIMAL -> {
                canvas.drawLine(left, top + 46f, right, top + 46f, borderPaint)
            }
            FeeCardTemplate.DIGITAL_GATEWAY_CARD -> {
                canvas.drawRect(left, top, right, top + 46f, tintPaint)
                canvas.drawRect(left, top, left + 4f, bottom, modernBandPaint)
            }
            FeeCardTemplate.CLASSIC_CHALLAN -> {
                canvas.drawRect(left, top, right, top + 46f, tintPaint)
                canvas.drawLine(left, top + 46f, right, top + 46f, dividerPaint)
            }
        }

        // School header (never hardcoded)
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(schoolName, schoolPaint, innerW), cx, top + 14f, schoolPaint)
        if (schoolSub.isNotEmpty()) {
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(schoolSub, addrPaint, innerW), cx, top + 24f, addrPaint)
        }
        val defaultTitle = suiteUiFmt(isHindi, "फीस डिमांड स्लिप / चालान ({0})", "FEE DEMAND SLIP / CHALLAN ({0})", session)
        val customHdr = designSettings.customHeaderTitle.trim()
        val title = if (customHdr.isNotEmpty()) "$customHdr ($session)" else defaultTitle
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(title, titlePaint, innerW), cx, top + 39f, titlePaint)

        // Student block (strictly isolated to `row`)
        var y = top + 58f
        val stu = row.student
        val nameLabel = suiteUiFmt(isHindi, "छात्र: {0}", "Student: {0}", stu.name)
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(nameLabel, labelBoldPaint, innerW), left + pad, y, labelBoldPaint)
        y += 12f

        val fatherText = stu.fatherName.ifBlank { stu.motherName }.ifBlank { "-" }
        val classLine = if (isHindi) {
            "कक्षा: ${stu.className}-${stu.section}  |  रोल: ${stu.rollNo}  |  प्रवेश सं.: ${stu.admNo.ifBlank { "-" }}"
        } else {
            "Class: ${stu.className}-${stu.section}  |  Roll: ${stu.rollNo}  |  Adm: ${stu.admNo.ifBlank { "-" }}"
        }
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(classLine, labelPaint, innerW), left + pad, y, labelPaint)
        y += 11f
        canvas.drawText(
            PdfTypographyAndMoneyHelper.fitText(
                suiteUiFmt(isHindi, "अभिभावक: {0}", "Guardian: {0}", fatherText),
                metaPaint, innerW
            ),
            left + pad, y, metaPaint
        )
        y += 11f

        val dateMeta = buildString {
            append(suiteUiFmt(isHindi, "दिनांक: {0}", "Date: {0}", asOfDisp))
            if (dueDateDisp.isNotEmpty()) {
                append(suiteUiFmt(isHindi, "  |  देय तिथि: {0}", "  |  Due By: {0}", dueDateDisp))
            }
        }
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(dateMeta, metaPaint, innerW), left + pad, y, metaPaint)
        y += 10f

        // Pending months
        val monthsStr = row.dueMonths.joinToString(", ").ifBlank { "-" }
        val wrappedMonths = PdfTypographyAndMoneyHelper.wrap(
            suiteUiFmt(isHindi, "लंबित माह: {0}", "Pending Months: {0}", monthsStr),
            metaPaint,
            innerW
        ).take(2)
        for (line in wrappedMonths) {
            y += 9.5f
            canvas.drawText(line, left + pad, y, metaPaint)
        }
        y += 8f

        // Head-wise table header
        canvas.drawRect(left + pad, y, right - pad, y + 15f, tintPaint)
        canvas.drawRect(left + pad, y, right - pad, y + 15f, dividerPaint)
        canvas.drawText(suiteUiStr(isHindi, "फीस मद (Fee Head)", "Fee Head"), left + pad + 4f, y + 10.5f, labelBoldPaint)
        canvas.drawText(suiteUiStr(isHindi, "बकाया (₹)", "Due (₹)"), right - pad - 4f, y + 10.5f, numBoldPaint)
        y += 15f

        // Up to 10 visible head rows (overflow grouped cleanly as "Other Heads" so slip never overflows)
        val sortedHeads = row.dueByHead.entries.sortedByDescending { it.value }
        val maxRows = 10
        val visibleHeads = if (sortedHeads.size <= maxRows) sortedHeads else sortedHeads.take(maxRows - 1)
        val overflowSum = if (sortedHeads.size <= maxRows) 0 else sortedHeads.drop(maxRows - 1).sumOf { it.value }

        for ((headType, amt) in visibleHeads) {
            canvas.drawLine(left + pad, y + 14f, right - pad, y + 14f, dividerPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(headType.label, labelPaint, innerW - 68f), left + pad + 4f, y + 10.5f, labelPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(amt), right - pad - 4f, y + 10.5f, numPaint)
            y += 14f
        }
        if (overflowSum > 0) {
            canvas.drawLine(left + pad, y + 14f, right - pad, y + 14f, dividerPaint)
            canvas.drawText(suiteUiStr(isHindi, "अन्य मद", "Other Heads"), left + pad + 4f, y + 10.5f, labelPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(overflowSum), right - pad - 4f, y + 10.5f, numPaint)
            y += 14f
        }
        if (designSettings.showLateFineBreakdown && row.lateFineAmount > 0) {
            canvas.drawLine(left + pad, y + 14f, right - pad, y + 14f, dividerPaint)
            canvas.drawText(suiteUiStr(isHindi, "विलंब शुल्क (अनुमानित)", "Late Fine (Est.)"), left + pad + 4f, y + 10.5f, labelPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(row.lateFineAmount), right - pad - 4f, y + 10.5f, numPaint)
            y += 14f
        }

        // Total row anchored near bottom
        val totalY = bottom - 56f
        canvas.drawRect(left + pad, totalY, right - pad, totalY + 18f, tintPaint)
        canvas.drawRect(left + pad, totalY, right - pad, totalY + 18f, borderPaint)
        val totalPayable = if (row.lateFineAmount > 0) row.totalWithLateFineAmount else row.totalDueAmount
        canvas.drawText(suiteUiStr(isHindi, "कुल देय राशि", "TOTAL DUE"), left + pad + 4f, totalY + 12.5f, labelBoldPaint)
        canvas.drawText(PdfTypographyAndMoneyHelper.money(totalPayable), right - pad - 4f, totalY + 12.5f, numBoldPaint)

        // Footer: Scannable UPI QR (when enabled & payable > 0) + Verification Code + Accountant signature
        val qrUri = if (totalPayable > 0 && upiConfig != null) {
            UpiPaymentEngine.buildUpiPayUri(
                config = upiConfig,
                amountRupees = totalPayable,
                schoolNameFallback = schoolName,
                studentAdmNo = row.student.admNo
            )
        } else null
        val qrMatrix = qrUri?.let { CompactQrEncoder.encodeText(it) }
        val verifyCode = if (designSettings.showVerifyCode && orgId.isNotBlank()) {
            DocumentVerifyEngine.computeVerifyCode(
                orgId = orgId,
                schoolDocId = schoolDocId,
                docType = VerifyDocType.DEMAND_SLIP,
                referenceNumber = "$session-${row.student.admNo}",
                admNo = row.student.admNo,
                amountRupees = totalPayable
            )
        } else ""

        if (qrMatrix != null && upiConfig != null) {
            val qrSize = 33f
            val qrLeft = left + pad
            val qrTop = bottom - 36f
            CompactQrEncoder.drawOnCanvas(canvas, qrMatrix, qrLeft, qrTop, qrSize, quietModules = 1)
            val textX = qrLeft + qrSize + 5f
            val maxTxtW = (right - pad - 92f - textX).coerceAtLeast(52f)
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(
                    suiteUiFmt(isHindi, "UPI भुगतान: {0}", "UPI: {0}", upiConfig.normalizedVpa),
                    metaPaint, maxTxtW
                ),
                textX, bottom - 26f, metaPaint
            )
            if (verifyCode.isNotBlank()) {
                canvas.drawText(
                    PdfTypographyAndMoneyHelper.fitText(verifyCode, metaPaint, maxTxtW),
                    textX, bottom - 16f, metaPaint
                )
            }
        } else {
            val customFoot = designSettings.customFooterNote.trim()
            val note = customFoot.ifBlank {
                suiteUiStr(isHindi, "कृपया समय पर कार्यालय में शुल्क जमा कर रसीद प्राप्त करें।", "Please deposit at school office & collect official receipt.")
            }
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(note, metaPaint, innerW), left + pad, bottom - 28f, metaPaint)
            if (verifyCode.isNotBlank()) {
                canvas.drawText(verifyCode, left + pad, bottom - 14f, metaPaint)
            }
        }
        canvas.drawLine(right - pad - 90f, bottom - 13f, right - pad, bottom - 13f, dividerPaint)
        canvas.drawText(suiteUiStr(isHindi, "लेखापाल हस्ताक्षर", "Accountant"), right - pad - 68f, bottom - 5f, metaPaint)
    }
}
