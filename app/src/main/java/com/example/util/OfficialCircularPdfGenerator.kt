package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.SchoolEntity
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SignatureSlot
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class OfficialCircularPdfBundle(
    val school: SchoolEntity,
    val title: String,
    val body: String,
    val noticeDateIso: String,
    val circularRef: String = "",
    val meetingUrl: String = "",
    val isHindi: Boolean = false,
    val signatures: ResolvedDocumentSignatures? = null
)

/**
 * Generates branded A4 Official School Circular PDF with bundled Devanagari D2 typography
 * ([PdfTypographyAndMoneyHelper]), org school name/logo, and optional principal/office signature slot.
 */
object OfficialCircularPdfGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 34f
    private val SAFE_HTTPS_URL = Regex("https://[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(?:/[^\\s<>\"']*)?")

    internal fun sanitizeOptionalMeetingUrl(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > 240) return null
        if (!clean.startsWith("https://", ignoreCase = true)) return null
        if (clean.any { it.isWhitespace() || it.isISOControl() }) return null
        val normalized = "https://" + clean.substring(8)
        return SAFE_HTTPS_URL.find(normalized)?.value?.takeIf { it.length == normalized.length }
    }

    fun generate(context: Context, bundle: OfficialCircularPdfBundle): File {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val dir = File(context.cacheDir, "circular_pdfs").apply { mkdirs() }
        val stamp = PdfTypographyAndMoneyHelper.istFileStamp()
        val outFile = File(dir, "School_Circular_$stamp.pdf")

        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
            drawPage(page.canvas, bundle, context)
            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    private fun drawPage(canvas: Canvas, bundle: OfficialCircularPdfBundle, context: Context) {
        val left = MARGIN
        val right = PAGE_W - MARGIN
        val contentW = right - left
        val borderPaint = Paint().apply {
            color = Color.rgb(32, 54, 92)
            strokeWidth = 1.4f
            style = Paint.Style.STROKE
        }
        val subtleBorder = Paint().apply {
            color = Color.rgb(190, 200, 214)
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
        }
        val bandPaint = Paint().apply { color = Color.rgb(24, 48, 86); style = Paint.Style.FILL }
        val tintPaint = Paint().apply { color = Color.rgb(242, 246, 252); style = Paint.Style.FILL }

        val schoolPaint = PdfTypographyAndMoneyHelper.paint(context, 15f, bold = true, color = Color.rgb(18, 28, 46), align = Paint.Align.CENTER)
        val subPaint = PdfTypographyAndMoneyHelper.paint(context, 9f, bold = false, color = Color.rgb(86, 98, 118), align = Paint.Align.CENTER)
        val bandPaintText = PdfTypographyAndMoneyHelper.paint(context, 10.5f, bold = true, color = Color.WHITE, align = Paint.Align.CENTER)
        val headingPaint = PdfTypographyAndMoneyHelper.paint(context, 13.5f, bold = true, color = Color.rgb(18, 28, 46))
        val metaPaint = PdfTypographyAndMoneyHelper.paint(context, 9.2f, bold = true, color = Color.rgb(62, 74, 94))
        val bodyPaint = PdfTypographyAndMoneyHelper.paint(context, 10.8f, bold = false, color = Color.rgb(26, 36, 52))
        val footPaint = PdfTypographyAndMoneyHelper.paint(context, 8.5f, bold = false, color = Color.rgb(86, 98, 118))

        canvas.drawRect(left, MARGIN, right, PAGE_H - MARGIN, borderPaint)

        var y = MARGIN + 16f
        val logoBmp = ImageUtils.decodeBase64ToBitmap(bundle.school.logoBase64)
        if (logoBmp != null) {
            canvas.drawBitmap(logoBmp, null, RectF(left + 14f, y, left + 56f, y + 42f), null)
        }
        val centerX = PAGE_W / 2f
        val schoolTitle = bundle.school.name.ifBlank { "SCHOOL CIRCULAR" }.uppercase(Locale.US)
        canvas.drawText(PdfTypographyAndMoneyHelper.fitText(schoolTitle, schoolPaint, contentW - 120f), centerX, y + 18f, schoolPaint)
        val contactLine = listOf(
            bundle.school.address.trim(),
            bundle.school.mobile.trim().takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" • ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(PdfTypographyAndMoneyHelper.fitText(contactLine, subPaint, contentW - 120f), centerX, y + 34f, subPaint)
        }
        y += 52f

        canvas.drawRect(left, y, right, y + 24f, bandPaint)
        val bannerLabel = if (bundle.isHindi) "आधिकारिक विद्यालय सूचना / परिपत्र" else "OFFICIAL SCHOOL NOTICE / CIRCULAR"
        canvas.drawText(bannerLabel, centerX, y + 16f, bandPaintText)
        y += 38f

        val dateFormatted = PdfTypographyAndMoneyHelper.istDateFromIso(bundle.noticeDateIso).ifBlank { bundle.noticeDateIso }
        val refLabel = bundle.circularRef.ifBlank { "CIR-${bundle.noticeDateIso.replace("-", "")}" }
        canvas.drawText(
            if (bundle.isHindi) "संदर्भ: $refLabel" else "Ref No.: $refLabel",
            left + 16f,
            y,
            metaPaint
        )
        val rightMeta = PdfTypographyAndMoneyHelper.paint(context, 9.2f, bold = true, color = Color.rgb(62, 74, 94), align = Paint.Align.RIGHT)
        canvas.drawText(
            if (bundle.isHindi) "दिनांक: $dateFormatted" else "Date: $dateFormatted",
            right - 16f,
            y,
            rightMeta
        )
        y += 12f
        canvas.drawLine(left + 16f, y, right - 16f, y, subtleBorder)
        y += 24f

        val titleLines = PdfTypographyAndMoneyHelper.wrap(bundle.title.trim(), headingPaint, contentW - 32f).take(3)
        for (line in titleLines) {
            canvas.drawText(line, left + 16f, y, headingPaint)
            y += 19f
        }
        y += 10f

        val maxBodyY = PAGE_H - MARGIN - 130f
        for (paragraph in bundle.body.trim().lines()) {
            if (paragraph.isBlank()) {
                y += 10f
                continue
            }
            val lines = PdfTypographyAndMoneyHelper.wrap(paragraph, bodyPaint, contentW - 32f)
            for (line in lines) {
                if (y > maxBodyY) break
                canvas.drawText(line, left + 16f, y, bodyPaint)
                y += 16f
            }
            y += 6f
        }

        val cleanMeetUrl = if (LaunchSuiteFeatureFlags.isLiveClassLinksEnabled()) {
            sanitizeOptionalMeetingUrl(bundle.meetingUrl)
        } else {
            null
        }
        if (cleanMeetUrl != null && y < maxBodyY) {
            y += 8f
            canvas.drawRect(left + 16f, y, right - 16f, y + 40f, tintPaint)
            canvas.drawRect(left + 16f, y, right - 16f, y + 40f, subtleBorder)
            canvas.drawText(
                if (bundle.isHindi) "ऑनलाइन कक्षा / समूह लिंक:" else "Online Class / Meeting Link:",
                left + 24f,
                y + 15f,
                metaPaint
            )
            canvas.drawText(
                PdfTypographyAndMoneyHelper.fitText(cleanMeetUrl, bodyPaint, contentW - 48f),
                left + 24f,
                y + 30f,
                bodyPaint
            )
        }

        val sigY = PAGE_H - MARGIN - 28f
        canvas.drawText(
            if (bundle.isHindi) "विद्यालय कार्यालय द्वारा जारी" else "Issued by School Office",
            left + 16f,
            sigY,
            footPaint
        )
        canvas.drawLine(right - 160f, sigY - 14f, right - 16f, sigY - 14f, subtleBorder)
        val sigRight = PdfTypographyAndMoneyHelper.paint(context, 9f, bold = true, color = Color.rgb(18, 28, 46), align = Paint.Align.RIGHT)
        canvas.drawText(
            if (bundle.isHindi) "प्रधानाचार्य / अधिकृत हस्ताक्षर" else "Principal / Authorized Signatory",
            right - 16f,
            sigY,
            sigRight
        )

        val sigs = bundle.signatures
        if (sigs != null && sigs.printEnabled) {
            val slot = sigs.configuredSlots.firstOrNull { !it.isSeal } ?: SignatureSlot.PRINCIPAL
            SignaturePdfDrawHelper.drawSignatureAboveLine(
                canvas = canvas,
                signatures = sigs,
                slot = slot,
                anchorX = right - 88f,
                lineY = sigY - 16f,
                maxWidthPt = 110f,
                maxHeightPt = 32f,
                centerAroundX = true
            )
            SignaturePdfDrawHelper.drawSchoolSeal(
                canvas = canvas,
                signatures = sigs,
                centerX = PAGE_W * 0.52f,
                centerY = sigY - 22f,
                diameterPt = 44f
            )
        }
    }
}
