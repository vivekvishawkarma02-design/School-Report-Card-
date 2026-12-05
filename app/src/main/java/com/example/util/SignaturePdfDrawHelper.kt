package com.example.util

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SignatureSlot
import com.example.domain.TcSealPosition
import kotlin.math.min

/**
 * TASK S1: Shared PDF drawing helper for rendering transparent signature PNGs above
 * signature lines and round school seals on PDF canvases without altering existing layout.
 */
object SignaturePdfDrawHelper {

    fun drawSignatureAboveLine(
        canvas: Canvas,
        signatures: ResolvedDocumentSignatures?,
        slot: SignatureSlot,
        anchorX: Float,
        lineY: Float,
        maxWidthPt: Float,
        maxHeightPt: Float,
        centerAroundX: Boolean = true,
        verticalGapAboveLinePt: Float = 2f
    ) {
        if (signatures == null || !signatures.printEnabled) return
        val bitmap = signatures.bitmapFor(slot) ?: return
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return

        val scale = min(maxWidthPt / bitmap.width.toFloat(), maxHeightPt / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale

        val left = if (centerAroundX) anchorX - drawW / 2f else anchorX
        val bottom = lineY - verticalGapAboveLinePt
        val top = bottom - drawH
        val dst = RectF(left, top, left + drawW, bottom)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, null, dst, paint)
    }

    fun drawSchoolSeal(
        canvas: Canvas,
        signatures: ResolvedDocumentSignatures?,
        centerX: Float,
        centerY: Float,
        diameterPt: Float,
        alpha: Int = 225
    ) {
        if (signatures == null || !signatures.printEnabled) return
        val bitmap = signatures.bitmapFor(SignatureSlot.SCHOOL_SEAL) ?: return
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return

        val scale = min(diameterPt / bitmap.width.toFloat(), diameterPt / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val dst = RectF(
            centerX - drawW / 2f,
            centerY - drawH / 2f,
            centerX + drawW / 2f,
            centerY + drawH / 2f
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha.coerceIn(0, 255)
        }
        canvas.drawBitmap(bitmap, null, dst, paint)
    }

    fun resolveTcSealCenterX(
        pageLeft: Float,
        pageRight: Float,
        principalCenterX: Float,
        position: TcSealPosition
    ): Float {
        return when (position) {
            TcSealPosition.LEFT -> (pageLeft + 150f).coerceIn(pageLeft + 44f, pageRight - 44f)
            TcSealPosition.CENTER -> (pageLeft + pageRight) / 2f
            TcSealPosition.RIGHT -> (principalCenterX - 52f).coerceIn(pageLeft + 44f, pageRight - 44f)
        }
    }
}
