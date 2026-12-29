package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.domain.CashBookEntryRecord
import com.example.domain.IndianAmountInWords
import java.io.File
import java.io.FileOutputStream
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Offline Payment Voucher PDF generator for a Cash Book expense entry (D4-A Part 3A).
 * Renders A5 Landscape (595 × 420 pt) classic voucher format with Indian numbering amount in words
 * via [IndianAmountInWords], IST date, payment mode, narration, and signature lines.
 *
 * NOTE: `CashBookEntryRecord` does not store a separate `payeeName` field; `note` / `category`
 * are displayed as narration and a blank fill line is provided on the Payee row if no name exists.
 */
object CashBookVoucherPdfGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 420
    private const val MARGIN = 26f
    private const val CONTENT_W = PAGE_W - 2f * MARGIN

    private val INK_PRIMARY = Color.rgb(18, 28, 46)
    private val INK_SECONDARY = Color.rgb(90, 100, 118)
    private val BORDER_COLOR = Color.rgb(170, 180, 196)
    private val TINT_BG = Color.rgb(240, 244, 250)

    fun generate(
        context: Context?,
        school: SchoolEntity,
        entry: CashBookEntryRecord,
        isHindi: Boolean = false,
        canExport: Boolean = true,
        outputDir: File? = null
    ): File? {
        if (!canExport) return null
        val targetDir = outputDir ?: run {
            val base = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
            File(base, "reports").apply { mkdirs() }
        }
        val voucherNo = entry.id.takeLast(10).uppercase()
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp()
        val file = File(targetDir, "Payment_Voucher_${entry.dateIso}_${voucherNo}_$stamp.pdf")

        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
            val canvas = page.canvas

            val schoolPaint = PdfTypographyAndMoneyHelper.paint(context, 13.5f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER)
            val addrPaint = PdfTypographyAndMoneyHelper.paint(context, 8.0f, bold = false, color = INK_SECONDARY, align = Paint.Align.CENTER)
            val titlePaint = PdfTypographyAndMoneyHelper.paint(context, 11.0f, bold = true, color = INK_PRIMARY, align = Paint.Align.CENTER)
            val labelPaint = PdfTypographyAndMoneyHelper.paint(context, 9.0f, bold = true, color = INK_PRIMARY)
            val valuePaint = PdfTypographyAndMoneyHelper.paint(context, 9.2f, bold = false, color = INK_PRIMARY)
            val amountPaint = PdfTypographyAndMoneyHelper.paint(context, 14.0f, bold = true, color = INK_PRIMARY, align = Paint.Align.RIGHT)
            val metaPaint = PdfTypographyAndMoneyHelper.paint(context, 7.6f, bold = false, color = INK_SECONDARY)
            val borderPaint = Paint().apply { color = BORDER_COLOR; strokeWidth = 1.0f; style = Paint.Style.STROKE }
            val thinPaint = Paint().apply { color = BORDER_COLOR; strokeWidth = 0.6f }
            val tintPaint = Paint().apply { color = TINT_BG; style = Paint.Style.FILL }

            // Outer frame
            canvas.drawRect(MARGIN, MARGIN, PAGE_W - MARGIN, PAGE_H - MARGIN, borderPaint)

            // Header band
            canvas.drawRect(MARGIN, MARGIN, PAGE_W - MARGIN, MARGIN + 64f, tintPaint)
            canvas.drawLine(MARGIN, MARGIN + 64f, PAGE_W - MARGIN, MARGIN + 64f, borderPaint)

            val cx = PAGE_W / 2f
            val schoolName = school.name.trim().ifBlank { "School" }
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(schoolName, schoolPaint, CONTENT_W - 20f), cx, MARGIN + 19f, schoolPaint)
            val schoolSub = listOf(school.address.trim(), school.mobile.trim()).filter { it.isNotEmpty() }.joinToString(" • ")
            if (schoolSub.isNotEmpty()) {
                canvas.drawText(PdfTypographyAndMoneyHelper.fitText(schoolSub, addrPaint, CONTENT_W - 20f), cx, MARGIN + 33f, addrPaint)
            }
            canvas.drawText(
                suiteUiStr(isHindi, "भुगतान वाउचर (PAYMENT VOUCHER)", "PAYMENT VOUCHER"),
                cx, MARGIN + 52f, titlePaint
            )

            // Voucher No & IST Date
            var y = MARGIN + 82f
            val dateDisp = PdfTypographyAndMoneyHelper.istDateFromIso(entry.dateIso).ifBlank { entry.dateIso }
            canvas.drawText(
                (suiteUiStr(isHindi, "वाउचर सं.: ", "Voucher No.: ")) + voucherNo,
                MARGIN + 14f, y, labelPaint
            )
            val datePaint = PdfTypographyAndMoneyHelper.paint(context, 9.2f, bold = true, color = INK_PRIMARY, align = Paint.Align.RIGHT)
            canvas.drawText(
                (suiteUiStr(isHindi, "तिथि (IST): ", "Date (IST): ")) + dateDisp,
                PAGE_W - MARGIN - 14f, y, datePaint
            )
            y += 12f
            canvas.drawLine(MARGIN + 12f, y, PAGE_W - MARGIN - 12f, y, thinPaint)

            // Payee row (note: CashBookEntryRecord has no separate payeeName field)
            y += 22f
            canvas.drawText(suiteUiStr(isHindi, "भुगतान प्राप्तकर्ता (Payee):", "Paid To (Payee):"), MARGIN + 14f, y, labelPaint)
            val payeeVal = if (entry.vehicleNumber.isNotBlank()) {
                "${entry.category} (${entry.vehicleNumber})"
            } else {
                entry.category
            }
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(payeeVal, valuePaint, CONTENT_W - 180f), MARGIN + 150f, y, valuePaint)
            y += 10f
            canvas.drawLine(MARGIN + 148f, y, PAGE_W - MARGIN - 14f, y, thinPaint)

            // Mode & Category
            y += 22f
            canvas.drawText(suiteUiStr(isHindi, "भुगतान माध्यम:", "Payment Mode:"), MARGIN + 14f, y, labelPaint)
            canvas.drawText(entry.paymentMode.label, MARGIN + 150f, y, valuePaint)
            canvas.drawText(suiteUiStr(isHindi, "स्थिति:", "Status:"), MARGIN + 300f, y, labelPaint)
            canvas.drawText(entry.status.wireValue, MARGIN + 355f, y, valuePaint)

            // Narration (wrapped cleanly)
            y += 24f
            canvas.drawText(suiteUiStr(isHindi, "विवरण (Narration):", "Narration / Purpose:"), MARGIN + 14f, y, labelPaint)
            val narrationText = entry.note.trim().ifBlank { entry.transportCategory.trim().ifBlank { "-" } }
            val narrationLines = PdfTypographyAndMoneyHelper.wrap(narrationText, valuePaint, CONTENT_W - 170f).take(3)
            var ny = y
            for (line in narrationLines) {
                canvas.drawText(line, MARGIN + 150f, ny, valuePaint)
                ny += 13f
            }
            y = maxOf(y + 18f, ny + 6f)

            // Amount box (digits + Indian numbering words)
            val boxTop = y + 6f
            val boxBottom = boxTop + 66f
            canvas.drawRoundRect(RectF(MARGIN + 14f, boxTop, PAGE_W - MARGIN - 14f, boxBottom), 4f, 4f, tintPaint)
            canvas.drawRoundRect(RectF(MARGIN + 14f, boxTop, PAGE_W - MARGIN - 14f, boxBottom), 4f, 4f, borderPaint)

            canvas.drawText(suiteUiStr(isHindi, "राशि (अंकों में)", "Amount (in Figures)"), MARGIN + 26f, boxTop + 20f, labelPaint)
            canvas.drawText(PdfTypographyAndMoneyHelper.money(entry.amount.toLong()), PAGE_W - MARGIN - 26f, boxTop + 24f, amountPaint)
            canvas.drawLine(MARGIN + 22f, boxTop + 32f, PAGE_W - MARGIN - 22f, boxTop + 32f, thinPaint)

            val words = IndianAmountInWords.formatCurrency(entry.amount.toLong(), paise = 0, isHindi = isHindi)
            val wordsLabel = suiteUiFmt(isHindi, "शब्दों में: {0}", "In Words: {0}", words)
            val wordLines = PdfTypographyAndMoneyHelper.wrap(wordsLabel, valuePaint, CONTENT_W - 52f).take(2)
            var wy = boxTop + 46f
            for (wl in wordLines) {
                canvas.drawText(wl, MARGIN + 26f, wy, valuePaint)
                wy += 12f
            }

            // Approval metadata (if present)
            if (entry.approvedByAdminName.isNotBlank()) {
                canvas.drawText(
                    (suiteUiStr(isHindi, "स्वीकृत द्वारा: ", "Approved by: ")) + entry.approvedByAdminName +
                        (if (entry.approvalNote.isNotBlank()) " (${entry.approvalNote})" else ""),
                    MARGIN + 14f, boxBottom + 16f, metaPaint
                )
            }

            // Signature lines
            val sigY = PAGE_H - MARGIN - 36f
            val colW = (CONTENT_W - 60f) / 3f
            val labels = if (isHindi) {
                listOf("तैयारकर्ता", "स्वीकृतिदाता / प्राचार्य", "प्राप्तकर्ता हस्ताक्षर")
            } else {
                listOf("Prepared By", "Approved By / Principal", "Receiver's Signature")
            }
            for (i in 0..2) {
                val sx1 = MARGIN + 16f + i * (colW + 14f)
                val sx2 = sx1 + colW
                canvas.drawLine(sx1, sigY, sx2, sigY, thinPaint)
                val sPaint = PdfTypographyAndMoneyHelper.paint(context, 7.8f, bold = false, color = INK_SECONDARY, align = Paint.Align.CENTER)
                canvas.drawText(labels[i], (sx1 + sx2) / 2f, sigY + 12f, sPaint)
            }

            // Footer
            val stampText = PdfTypographyAndMoneyHelper.istDateTime(System.currentTimeMillis())
            val noteGap = suiteUiStr(isHindi, " (नोट: अलग प्राप्तकर्ता नाम फ़ील्ड उपलब्ध नहीं)", "")
            canvas.drawText(
                (suiteUiFmt(isHindi, "जनरेट समय (IST): {0}", "Generated (IST): {0}", stampText)) + noteGap,
                MARGIN + 14f, PAGE_H - MARGIN - 8f, metaPaint
            )

            doc.finishPage(page)
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            return file
        } finally {
            doc.close()
        }
    }
}
