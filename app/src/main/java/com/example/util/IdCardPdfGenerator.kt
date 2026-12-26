package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.util.Base64
import com.example.data.SchoolEntity
import com.example.domain.A4CardSlotPlacement
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardDuplexFlipEdge
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardPrivacyGuard
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.PdfBoxPt
import com.example.domain.ResolvedDocumentSignatures
import java.io.File
import java.io.FileOutputStream
import java.text.BreakIterator
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Result of decoding a single student/staff photo for an ID card.
 */
sealed interface IdCardPhotoDecodeOutcome {
    data object NoPhotoProvided : IdCardPhotoDecodeOutcome
    data class Decoded(
        val bitmap: Bitmap,
        val originalWidth: Int,
        val originalHeight: Int,
        val wasDownscaled: Boolean
    ) : IdCardPhotoDecodeOutcome
    data class CorruptOrUnreadable(val reason: String) : IdCardPhotoDecodeOutcome
}

/**
 * Pluggable photo source so unit tests can simulate 500+ large photos, corrupt photos,
 * and verify bitmap recycling without holding multiple photos in memory at once.
 */
interface IdCardPhotoSource {
    fun decodePhotoForCard(
        subject: IdCardSubjectData,
        targetWidthPx: Int = IdCardPdfGenerator.PRINT_PHOTO_TARGET_W_PX,
        targetHeightPx: Int = IdCardPdfGenerator.PRINT_PHOTO_TARGET_H_PX
    ): IdCardPhotoDecodeOutcome
}

/**
 * Page sink abstraction wrapping [android.graphics.pdf.PdfDocument] in production
 * while allowing Robolectric JVM tests to draw all pages onto real [Canvas] bitmaps
 * (since Robolectric does not shadow native Skia `PdfDocument`).
 */
interface IdCardPdfPageSink : AutoCloseable {
    fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas
    fun finishCurrentPage()
    fun writeTo(outFile: File)
}

class AndroidPdfDocumentPageSink : IdCardPdfPageSink {
    private val pdf = PdfDocument()
    private var currentPage: PdfDocument.Page? = null

    override fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(widthPt, heightPt, pageNumber).create())
        currentPage = page
        return page.canvas
    }

    override fun finishCurrentPage() {
        val page = currentPage ?: return
        pdf.finishPage(page)
        currentPage = null
    }

    override fun writeTo(outFile: File) {
        FileOutputStream(outFile).use { pdf.writeTo(it) }
    }

    override fun close() {
        currentPage = null
        pdf.close()
    }
}

/**
 * Default memory-safe Base64 photo decoder:
 * 1. Probes image bounds with `inJustDecodeBounds = true`.
 * 2. Downscales via `inSampleSize` + center-crop to ~300 DPI print target (`260 × 320 px`),
 *    never upscaling above source resolution.
 * 3. Catches any corrupt Base64 or malformed image bytes gracefully without throwing.
 */
object Base64IdCardPhotoSource : IdCardPhotoSource {
    override fun decodePhotoForCard(
        subject: IdCardSubjectData,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): IdCardPhotoDecodeOutcome {
        val rawBase64 = subject.photoBase64.trim()
        if (rawBase64.isEmpty()) return IdCardPhotoDecodeOutcome.NoPhotoProvided
        return try {
            val cleaned = if (rawBase64.contains(",")) rawBase64.substringAfter(",") else rawBase64
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            if (bytes.isEmpty()) {
                return IdCardPhotoDecodeOutcome.CorruptOrUnreadable("Empty decoded byte array")
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) {
                return IdCardPhotoDecodeOutcome.CorruptOrUnreadable("Invalid image header or dimensions")
            }

            var sampleSize = 1
            while ((srcW / (sampleSize * 2)) >= targetWidthPx && (srcH / (sampleSize * 2)) >= targetHeightPx) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return IdCardPhotoDecodeOutcome.CorruptOrUnreadable("BitmapFactory returned null")

            val fitted =IdCardPdfGenerator.centerCropAndDownscaleNeverUpscale(
                source = decoded,
                targetWidthPx = targetWidthPx,
                targetHeightPx = targetHeightPx
            )
            if (fitted !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            val wasDownscaled = srcW > fitted.width || srcH > fitted.height || sampleSize > 1
            IdCardPhotoDecodeOutcome.Decoded(
                bitmap = fitted,
                originalWidth = srcW,
                originalHeight = srcH,
                wasDownscaled = wasDownscaled
            )
        } catch (e: Throwable) {
            IdCardPhotoDecodeOutcome.CorruptOrUnreadable(e.message ?: "Corrupt image data")
        }
    }
}

data class IdCardBatchPdfRequest(
    val school: SchoolEntity,
    val session: String,
    val subjects: List<IdCardSubjectData>,
    val settings: IdCardPrintSettings = IdCardPrintSettings(),
    val signatures: ResolvedDocumentSignatures? = null,
    val isHindiLabels: Boolean = false,
    val chunkSize: Int = IdCardPdfGenerator.DEFAULT_CHUNK_SIZE
)

data class IdCardPdfGenerationResult(
    val pdfFile: File,
    val totalPages: Int,
    val totalCardsRendered: Int,
    val missingPhotoNames: List<String>,
    val skippedPhotoWarnings: List<String>,
    val recycledPhotoBitmapCount: Int
)

data class IdCardFittedTextResult(
    val fittedText: String,
    val resolvedFontSizePt: Float,
    val measuredWidthPt: Float,
    val measuredHeightPt: Float,
    val wasShrunk: Boolean,
    val wasEllipsized: Boolean
)

data class IdCardTextShapingMetrics(
    val text: String,
    val advanceWidthPt: Float,
    val nonZeroBounds: Boolean,
    val hasDevanagariCodepoints: Boolean,
    val hasRenderableGlyphs: Boolean
)

/**
 * TASK Q1-c: Dedicated Student & Staff CR80 ID Card Vector PDF & Preview Generator.
 *
 * Extracted from `FeeAndStudentPdfGenerator.kt` into its own file so `FeeAndStudentPdfGenerator.kt`
 * stays under 1,500 lines and contains zero ID-card drawing code.
 */
object IdCardPdfGenerator {

    const val DEFAULT_CHUNK_SIZE = 40
    const val PRINT_PHOTO_TARGET_W_PX = 270 // ~300 DPI for ~23 mm photo frame width
    const val PRINT_PHOTO_TARGET_H_PX = 330 // ~300 DPI for ~28 mm photo frame height

    private const val TEXT_SCALE = 4f
    private const val LETTER_SPACING_EM = 0.01f

    internal val COLOR_TEXT_DARK = Color.parseColor("#0F172A")
    internal val COLOR_TEXT_MUTED = Color.parseColor("#475569")
    internal val COLOR_BORDER_MUTED = Color.parseColor("#CBD5E1")
    private val COLOR_CROP_MARK = Color.parseColor("#64748B")
    internal val COLOR_GOLD_ACCENT = Color.parseColor("#F59E0B")
    internal val COLOR_GOLD_LIGHT = Color.parseColor("#FEF3C7")

    // =========================================================================
    // 1. PUBLIC ENTRY POINTS & DELEGATES FOR BACKWARD COMPATIBILITY
    // =========================================================================

    fun generateStudentIdCardsPdf(
        context: Context,
        bundle: StudentIdCardsPdfBundle,
        settings: IdCardPrintSettings = IdCardPrintSettings()
    ): File {
        val subjects = bundle.students.map { st ->
            IdCardSubjectData.fromStudent(st, defaultSession = bundle.session)
        }
        val result = generateIdCardsBatchPdf(
            context = context,
            request = IdCardBatchPdfRequest(
                school = bundle.school,
                session = bundle.session,
                subjects = subjects,
                settings = settings.enforceQ1cInvariants(),
                signatures = bundle.signatures
            )
        )
        return result.pdfFile
    }

    fun renderStudentIdCardsPreviewBitmaps(
        bundle: StudentIdCardsPdfBundle,
        scale: Int = 2,
        settings: IdCardPrintSettings = IdCardPrintSettings(),
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val subjects = bundle.students.map { st ->
            IdCardSubjectData.fromStudent(st, defaultSession = bundle.session)
        }
        return renderPreviewBitmaps(
            request = IdCardBatchPdfRequest(
                school = bundle.school,
                session = bundle.session,
                subjects = subjects,
                settings = settings.enforceQ1cInvariants(),
                signatures = bundle.signatures
            ),
            scale = scale,
            maxSheetPairs = 4,
            context = context
        )
    }

    /**
     * Generates the first-page Front and (when Duplex is enabled) Back preview bitmaps
     * for the pre-generation preview dialog.
     */
    fun renderFirstPageFrontAndBackPreview(
        request: IdCardBatchPdfRequest,
        scale: Int = 2,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        return renderPreviewBitmaps(
            request = request,
            scale = scale,
            maxSheetPairs = 1,
            context = context
        )
    }

    fun renderPreviewBitmaps(
        request: IdCardBatchPdfRequest,
        scale: Int = 2,
        maxSheetPairs: Int = 2,
        photoSource: IdCardPhotoSource = Base64IdCardPhotoSource,
        context: Context? = null
    ): List<Bitmap> {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val cleanSettings = request.settings.enforceQ1cInvariants()
        val safeScale = scale.coerceIn(1, 3)
        val logoBmp = ImageUtils.decodeBase64ToBitmap(request.school.logoBase64)
        val outBitmaps = mutableListOf<Bitmap>()

        try {
            if (cleanSettings.paperMode == IdCardPaperMode.SINGLE_CARD_CR80) {
                val pageW = IdCardLayoutEngine.singleCardPageWidthPt(cleanSettings.orientation)
                val pageH = IdCardLayoutEngine.singleCardPageHeightPt(cleanSettings.orientation)
                val previewSubjects = if (request.subjects.isEmpty()) {
                    listOf(null)
                } else {
                    request.subjects.take(maxSheetPairs.coerceAtLeast(1))
                }
                previewSubjects.forEach { subj ->
                    val frontBmp = Bitmap.createBitmap(pageW * safeScale, pageH * safeScale, Bitmap.Config.ARGB_8888)
                    val frontCanvas = Canvas(frontBmp)
                    frontCanvas.drawColor(Color.WHITE)
                    frontCanvas.save()
                    frontCanvas.scale(safeScale.toFloat(), safeScale.toFloat())
                    if (subj == null) {
                        drawEmptySheetMessage(frontCanvas, pageW.toFloat(), pageH.toFloat())
                    } else {
                        IdCardPdfCardFaceRenderer.drawSingleCardFrontInBox(
                            canvas = frontCanvas,
                            targetBox = PdfBoxPt(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                            school = request.school,
                            session = request.session,
                            subject = subj,
                            settings = cleanSettings,
                            logoBmp = logoBmp,
                            signatures = request.signatures,
                            photoSource = photoSource,
                            onPhotoRecycled = {},
                            onPhotoWarning = {}
                        )
                    }
                    frontCanvas.restore()
                    outBitmaps.add(frontBmp)

                    if (cleanSettings.sideMode.includesBackSide && subj != null) {
                        val backBmp = Bitmap.createBitmap(pageW * safeScale, pageH * safeScale, Bitmap.Config.ARGB_8888)
                        val backCanvas = Canvas(backBmp)
                        backCanvas.drawColor(Color.WHITE)
                        backCanvas.save()
                        backCanvas.scale(safeScale.toFloat(), safeScale.toFloat())
                        IdCardPdfCardFaceRenderer.drawSingleCardBackInBox(
                            canvas = backCanvas,
                            targetBox = PdfBoxPt(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                            school = request.school,
                            session = request.session,
                            subject = subj,
                            settings = cleanSettings,
                            logoBmp = logoBmp,
                            signatures = request.signatures
                        )
                        backCanvas.restore()
                        outBitmaps.add(backBmp)
                    }
                }
            } else {
                val pageW = IdCardLayoutEngine.A4_W_PT
                val pageH = IdCardLayoutEngine.A4_H_PT
                val cardsPerPage = cleanSettings.orientation.cardsPerA4Page
                val sheets = if (request.subjects.isEmpty()) {
                    listOf(emptyList())
                } else {
                    request.subjects.chunked(cardsPerPage).take(maxSheetPairs.coerceAtLeast(1))
                }
                val totalPdfPages = IdCardLayoutEngine.computeTotalPdfPages(
                    subjectCount = request.subjects.size,
                    orientation = cleanSettings.orientation,
                    paperMode = cleanSettings.paperMode,
                    sideMode = cleanSettings.sideMode
                )

                var pdfPageNumber = 1
                sheets.forEachIndexed { sheetIdx, sheetSubjects ->
                    val frontBmp = Bitmap.createBitmap(pageW * safeScale, pageH * safeScale, Bitmap.Config.ARGB_8888)
                    val frontCanvas = Canvas(frontBmp)
                    frontCanvas.drawColor(Color.WHITE)
                    frontCanvas.save()
                    frontCanvas.scale(safeScale.toFloat(), safeScale.toFloat())
                    drawA4FrontSheet(
                        canvas = frontCanvas,
                        school = request.school,
                        session = request.session,
                        sheetSubjects = sheetSubjects,
                        settings = cleanSettings,
                        logoBmp = logoBmp,
                        signatures = request.signatures,
                        pageNo = pdfPageNumber++,
                        totalPages = totalPdfPages,
                        sheetIndex = sheetIdx,
                        photoSource = photoSource,
                        onCardProcessed = {},
                        onPhotoRecycled = {},
                        onPhotoWarning = {}
                    )
                    frontCanvas.restore()
                    outBitmaps.add(frontBmp)

                    if (cleanSettings.sideMode.includesBackSide && sheetSubjects.isNotEmpty()) {
                        val backBmp = Bitmap.createBitmap(pageW * safeScale, pageH * safeScale, Bitmap.Config.ARGB_8888)
                        val backCanvas = Canvas(backBmp)
                        backCanvas.drawColor(Color.WHITE)
                        backCanvas.save()
                        backCanvas.scale(safeScale.toFloat(), safeScale.toFloat())
                        drawA4BackSheetDuplex(
                            canvas = backCanvas,
                            school = request.school,
                            session = request.session,
                            sheetSubjects = sheetSubjects,
                            settings = cleanSettings,
                            logoBmp = logoBmp,
                            signatures = request.signatures,
                            pageNo = pdfPageNumber++,
                            totalPages = totalPdfPages,
                            sheetIndex = sheetIdx
                        )
                        backCanvas.restore()
                        outBitmaps.add(backBmp)
                    }
                }
            }
        } finally {
            if (logoBmp != null && !logoBmp.isRecycled) {
                logoBmp.recycle()
            }
        }
        return outBitmaps
    }

    /**
     * Memory-safe, chunked (40 cards per chunk), cancellable PDF generator for Student & Staff ID cards.
     * Decodes one photo at a time and recycles each photo bitmap immediately after drawing that card.
     */
    fun generateIdCardsBatchPdf(
        context: Context,
        request: IdCardBatchPdfRequest,
        photoSource: IdCardPhotoSource = Base64IdCardPhotoSource,
        isCancelled: () -> Boolean = { false },
        onProgress: (completedCards: Int, totalCards: Int) -> Unit = { _, _ -> },
        pageSinkFactory: () -> IdCardPdfPageSink = { AndroidPdfDocumentPageSink() }
    ): IdCardPdfGenerationResult {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val cleanSettings = request.settings.enforceQ1cInvariants()
        val dir = File(context.cacheDir, "phase9_register_pdfs").apply { mkdirs() }
        val safeSchool = sanitizeFileName(request.school.name, "School")
        val prefix = if (request.subjects.firstOrNull()?.kind == IdCardSubjectKind.STAFF) {
            "Staff_ID_Cards"
        } else {
            "Student_ID_Cards"
        }
        val outFile = File(dir, "${prefix}_${safeSchool}.pdf")

        val missingPhotoNames = request.subjects
            .filter { !it.hasPhoto }
            .map { it.fullName }
        val skippedPhotoWarnings = mutableListOf<String>()
        var recycledBitmaps = 0
        var completedCards = 0
        val totalCards = request.subjects.size
        val effectiveChunkSize = request.chunkSize.coerceIn(1, 100)

        val logoBmp = ImageUtils.decodeBase64ToBitmap(request.school.logoBase64)
        val pdfSink = pageSinkFactory()

        try {
            onProgress(0, totalCards)
            if (isCancelled()) throw CancellationException("ID card generation cancelled.")

            val totalPdfPages = IdCardLayoutEngine.computeTotalPdfPages(
                subjectCount = totalCards,
                orientation = cleanSettings.orientation,
                paperMode = cleanSettings.paperMode,
                sideMode = cleanSettings.sideMode
            )

            if (cleanSettings.paperMode == IdCardPaperMode.SINGLE_CARD_CR80) {
                val pageW = IdCardLayoutEngine.singleCardPageWidthPt(cleanSettings.orientation)
                val pageH = IdCardLayoutEngine.singleCardPageHeightPt(cleanSettings.orientation)
                if (request.subjects.isEmpty()) {
                    val canvas = pdfSink.beginPage(pageW, pageH, 1)
                    drawEmptySheetMessage(canvas, pageW.toFloat(), pageH.toFloat())
                    pdfSink.finishCurrentPage()
                } else {
                    var pdfPageNo = 1
                    request.subjects.chunked(effectiveChunkSize).forEach { chunk ->
                        if (isCancelled()) throw CancellationException("ID card generation cancelled.")
                        chunk.forEach { subj ->
                            if (isCancelled()) throw CancellationException("ID card generation cancelled.")
                            val frontCanvas = pdfSink.beginPage(pageW, pageH, pdfPageNo++)
                            IdCardPdfCardFaceRenderer.drawSingleCardFrontInBox(
                                canvas = frontCanvas,
                                targetBox = PdfBoxPt(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                                school = request.school,
                                session = request.session,
                                subject = subj,
                                settings = cleanSettings,
                                logoBmp = logoBmp,
                                signatures = request.signatures,
                                photoSource = photoSource,
                                onPhotoRecycled = { recycledBitmaps++ },
                                onPhotoWarning = { skippedPhotoWarnings.add(it) }
                            )
                            pdfSink.finishCurrentPage()

                            if (cleanSettings.sideMode.includesBackSide) {
                                val backCanvas = pdfSink.beginPage(pageW, pageH, pdfPageNo++)
                                IdCardPdfCardFaceRenderer.drawSingleCardBackInBox(
                                    canvas = backCanvas,
                                    targetBox = PdfBoxPt(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                                    school = request.school,
                                    session = request.session,
                                    subject = subj,
                                    settings = cleanSettings,
                                    logoBmp = logoBmp,
                                    signatures = request.signatures
                                )
                                pdfSink.finishCurrentPage()
                            }
                            completedCards++
                            onProgress(completedCards, totalCards)
                        }
                    }
                }
            } else {
                val pageW = IdCardLayoutEngine.A4_W_PT
                val pageH = IdCardLayoutEngine.A4_H_PT
                val cardsPerPage = cleanSettings.orientation.cardsPerA4Page

                if (request.subjects.isEmpty()) {
                    val canvas = pdfSink.beginPage(pageW, pageH, 1)
                    drawEmptySheetMessage(canvas, pageW.toFloat(), pageH.toFloat())
                    drawA4SheetFooter(
                        canvas = canvas,
                        pageNo = 1,
                        totalPages = 1,
                        sideLabel = "FRONT",
                        settings = cleanSettings
                    )
                    pdfSink.finishCurrentPage()
                } else {
                    var pdfPageNo = 1
                    var globalSheetIdx = 0
                    // Process in chunks of 40 cards (which neatly spans 5 portrait pages or 4 landscape pages)
                    request.subjects.chunked(effectiveChunkSize).forEach { batchChunk ->
                        if (isCancelled()) throw CancellationException("ID card generation cancelled.")
                        val sheetsInChunk = batchChunk.chunked(cardsPerPage)
                        sheetsInChunk.forEach { sheetSubjects ->
                            if (isCancelled()) throw CancellationException("ID card generation cancelled.")
                            val frontCanvas = pdfSink.beginPage(pageW, pageH, pdfPageNo++)
                            drawA4FrontSheet(
                                canvas = frontCanvas,
                                school = request.school,
                                session = request.session,
                                sheetSubjects = sheetSubjects,
                                settings = cleanSettings,
                                logoBmp = logoBmp,
                                signatures = request.signatures,
                                pageNo = pdfPageNo - 1,
                                totalPages = totalPdfPages,
                                sheetIndex = globalSheetIdx,
                                photoSource = photoSource,
                                onCardProcessed = {
                                    completedCards++
                                    onProgress(completedCards, totalCards)
                                },
                                onPhotoRecycled = { recycledBitmaps++ },
                                onPhotoWarning = { skippedPhotoWarnings.add(it) }
                            )
                            pdfSink.finishCurrentPage()

                            if (cleanSettings.sideMode.includesBackSide) {
                                val backCanvas = pdfSink.beginPage(pageW, pageH, pdfPageNo++)
                                drawA4BackSheetDuplex(
                                    canvas = backCanvas,
                                    school = request.school,
                                    session = request.session,
                                    sheetSubjects = sheetSubjects,
                                    settings = cleanSettings,
                                    logoBmp = logoBmp,
                                    signatures = request.signatures,
                                    pageNo = pdfPageNo - 1,
                                    totalPages = totalPdfPages,
                                    sheetIndex = globalSheetIdx
                                )
                                pdfSink.finishCurrentPage()
                            }
                            globalSheetIdx++
                        }
                    }
                }
            }

            pdfSink.writeTo(outFile)
            return IdCardPdfGenerationResult(
                pdfFile = outFile,
                totalPages = totalPdfPages,
                totalCardsRendered = completedCards,
                missingPhotoNames = missingPhotoNames,
                skippedPhotoWarnings = skippedPhotoWarnings,
                recycledPhotoBitmapCount = recycledBitmaps
            )
        } finally {
            pdfSink.close()
            if (logoBmp != null && !logoBmp.isRecycled) {
                logoBmp.recycle()
            }
        }
    }

    // =========================================================================
    // 2. A4 FRONT & DUPLEX-MIRRORED BACK SHEET RENDERERS
    // =========================================================================

    private fun drawA4FrontSheet(
        canvas: Canvas,
        school: SchoolEntity,
        session: String,
        sheetSubjects: List<IdCardSubjectData>,
        settings: IdCardPrintSettings,
        logoBmp: Bitmap?,
        signatures: ResolvedDocumentSignatures?,
        pageNo: Int,
        totalPages: Int,
        sheetIndex: Int,
        photoSource: IdCardPhotoSource,
        onCardProcessed: () -> Unit,
        onPhotoRecycled: () -> Unit,
        onPhotoWarning: (String) -> Unit
    ) {
        if (sheetSubjects.isEmpty()) {
            drawEmptySheetMessage(
                canvas,
                IdCardLayoutEngine.A4_W_PT.toFloat(),
                IdCardLayoutEngine.A4_H_PT.toFloat()
            )
            drawA4SheetFooter(canvas, pageNo, totalPages, "FRONT", settings)
            return
        }

        val placements = IdCardLayoutEngine.computeA4GridPlacements(settings.orientation)
        sheetSubjects.forEachIndexed { idx, subj ->
            val slot = placements.getOrNull(idx) ?: return@forEachIndexed
            if (settings.showCropMarksOnA4) {
                drawCropMarks(canvas, slot)
            }
            IdCardPdfCardFaceRenderer.drawSingleCardFrontInBox(
                canvas = canvas,
                targetBox = slot.cardBox,
                school = school,
                session = session,
                subject = subj,
                settings = settings,
                logoBmp = logoBmp,
                signatures = signatures,
                photoSource = photoSource,
                onPhotoRecycled = onPhotoRecycled,
                onPhotoWarning = onPhotoWarning
            )
            onCardProcessed()
        }

        drawA4SheetFooter(
            canvas = canvas,
            pageNo = pageNo,
            totalPages = totalPages,
            sideLabel = "FRONT (Sheet ${sheetIndex + 1})",
            settings = settings
        )
    }

    private fun drawA4BackSheetDuplex(
        canvas: Canvas,
        school: SchoolEntity,
        session: String,
        sheetSubjects: List<IdCardSubjectData>,
        settings: IdCardPrintSettings,
        logoBmp: Bitmap?,
        signatures: ResolvedDocumentSignatures?,
        pageNo: Int,
        totalPages: Int,
        sheetIndex: Int
    ) {
        val placements = IdCardLayoutEngine.computeA4GridPlacements(settings.orientation)
        val totalRows = settings.orientation.a4Rows
        val totalCols = settings.orientation.a4Cols
        val slotByRowCol = placements.associateBy { it.row to it.col }

        sheetSubjects.forEachIndexed { idx, subj ->
            val frontSlot = placements.getOrNull(idx) ?: return@forEachIndexed
            val (backRow, backCol) = IdCardLayoutEngine.mapFrontToBackGridSlot(
                frontRow = frontSlot.row,
                frontCol = frontSlot.col,
                totalRows = totalRows,
                totalCols = totalCols,
                flipEdge = settings.duplexFlipEdge
            )
            val backSlot = slotByRowCol[backRow to backCol] ?: frontSlot
            if (settings.showCropMarksOnA4) {
                drawCropMarks(canvas, backSlot)
            }
            IdCardPdfCardFaceRenderer.drawSingleCardBackInBox(
                canvas = canvas,
                targetBox = backSlot.cardBox,
                school = school,
                session = session,
                subject = subj,
                settings = settings,
                logoBmp = logoBmp,
                signatures = signatures
            )
        }

        val flipDesc = if (settings.duplexFlipEdge == IdCardDuplexFlipEdge.LONG_EDGE) {
            "Duplex Flip: Long Edge"
        } else {
            "Duplex Flip: Short Edge"
        }
        drawA4SheetFooter(
            canvas = canvas,
            pageNo = pageNo,
            totalPages = totalPages,
            sideLabel = "BACK (Sheet ${sheetIndex + 1} • $flipDesc)",
            settings = settings
        )
    }

    private fun drawCropMarks(canvas: Canvas, slot: A4CardSlotPlacement) {
        val paint = strokePaint(COLOR_CROP_MARK, 0.5f)
        slot.cropMarks.forEach { mark ->
            canvas.drawLine(mark.x1, mark.y1, mark.x2, mark.y2, paint)
        }
    }

    private fun drawA4SheetFooter(
        canvas: Canvas,
        pageNo: Int,
        totalPages: Int,
        sideLabel: String,
        settings: IdCardPrintSettings
    ) {
        val y = IdCardLayoutEngine.A4_H_PT - 6f
        val leftP = textPaint(6.2f, COLOR_TEXT_MUTED, bold = false)
        val rightP = textPaint(6.2f, COLOR_TEXT_MUTED, bold = true, align = Paint.Align.RIGHT)
        val infoLine = "CR80 ID Cards (${settings.template.labelEn} • ${settings.orientation.wireValue}) • $sideLabel"
        drawScaledText(canvas, infoLine, 24f, y, leftP)
        drawScaledText(canvas, "Page $pageNo of $totalPages", IdCardLayoutEngine.A4_W_PT - 24f, y, rightP)
    }

    private fun drawEmptySheetMessage(canvas: Canvas, pageW: Float, pageH: Float) {
        val p = textPaint(9.5f, COLOR_TEXT_MUTED, bold = true, align = Paint.Align.CENTER)
        drawScaledText(canvas, "No students or staff selected for ID Cards.", pageW / 2f, pageH / 2f, p)
    }

    /**
     * Builds the ordered list of `(Label, Value)` pairs to display on the front of the card
     * based on [subject] and [settings].
     *
     * Privacy rules enforced:
     * - Mobile is included ONLY when `settings.showStudentMobile` (for students) or
     *   `settings.showStaffMobile` (for staff) is explicitly enabled (both default to `false`).
     * - Blood group is included ONLY when `settings.showBloodGroupIfPresent` is `true` AND
     *   `subject.bloodGroup` is non-blank.
     * - Never includes Aadhaar, PAN, or government document numbers.
     */
    fun buildFrontDetailRows(
        subject: IdCardSubjectData,
        settings: IdCardPrintSettings
    ): List<Pair<String, String>> {
        val cleanSettings = settings.enforceQ1cInvariants()
        val rows = mutableListOf<Pair<String, String>>()

        if (subject.kind == IdCardSubjectKind.STUDENT) {
            rows.add("Class:" to subject.primaryRoleOrClassLine)
            if (cleanSettings.showFatherGuardianName && subject.secondaryLineValue.isNotBlank()) {
                rows.add("Father:" to subject.secondaryLineValue)
            }
            if (cleanSettings.showDob && subject.dob.isNotBlank()) {
                val dobDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(subject.dob).ifBlank { subject.dob }
                rows.add("DOB:" to dobDisplay)
            }
            if (cleanSettings.showBloodGroupIfPresent && subject.bloodGroup.isNotBlank()) {
                rows.add("Blood Grp:" to subject.bloodGroup)
            }
            if (cleanSettings.showStudentMobile && subject.mobile.isNotBlank()) {
                rows.add("Mobile:" to subject.mobile)
            }
        } else {
            rows.add("Role:" to subject.primaryRoleOrClassLine)
            if (subject.secondaryLineValue.isNotBlank()) {
                rows.add("Dept/Sub:" to subject.secondaryLineValue)
            }
            if (cleanSettings.showDob && subject.dob.isNotBlank()) {
                val dobDisplay = PdfTypographyAndMoneyHelper.istDateFromIso(subject.dob).ifBlank { subject.dob }
                rows.add("DOB:" to dobDisplay)
            }
            if (cleanSettings.showBloodGroupIfPresent && subject.bloodGroup.isNotBlank()) {
                rows.add("Blood Grp:" to subject.bloodGroup)
            }
            if (cleanSettings.showStaffMobile && subject.mobile.isNotBlank()) {
                rows.add("Mobile:" to subject.mobile)
            }
        }

        // Validity row is always clear on the front if space permits (< 5 rows)
        if (rows.size < 5) {
            rows.add("Validity:" to cleanSettings.resolvedValidityLine(subject.session))
        }
        return rows.take(5)
    }

    // =========================================================================
    // 4. PHOTO DOWNSCALING & HINDI / SHRINK-TO-FIT TEXT ENGINE
    // =========================================================================

    fun extractInitials(fullName: String): String {
        val cleaned = fullName.trim()
        if (cleaned.isEmpty()) return "ID"
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val clusters = words.take(2).mapNotNull { firstGraphemeCluster(it) }
        return clusters.joinToString("").uppercase(Locale.ROOT).ifBlank { "ID" }
    }

    /**
     * Center-crops [source] to match the aspect ratio of `targetWidthPx : targetHeightPx`
     * and downscales to `(targetWidthPx, targetHeightPx)` — NEVER upscaling above the source resolution.
     */
    fun centerCropAndDownscaleNeverUpscale(
        source: Bitmap,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Bitmap {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val targetAspect = targetWidthPx.toFloat() / targetHeightPx.toFloat()
        val srcAspect = srcW.toFloat() / srcH.toFloat()

        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int

        if (srcAspect > targetAspect) {
            cropH = srcH
            cropW = (srcH * targetAspect).roundToInt().coerceIn(1, srcW)
            cropX = ((srcW - cropW) / 2).coerceAtLeast(0)
            cropY = 0
        } else {
            cropW = srcW
            cropH = (srcW / targetAspect).roundToInt().coerceIn(1, srcH)
            cropX = 0
            cropY = ((srcH - cropH) / 2).coerceAtLeast(0)
        }

        // Never upscale above the cropped source dimensions
        val finalW = min(cropW, targetWidthPx).coerceAtLeast(1)
        val finalH = min(cropH, targetHeightPx).coerceAtLeast(1)

        if (cropX == 0 && cropY == 0 && cropW == srcW && cropH == srcH && finalW == srcW && finalH == srcH) {
            return source
        }

        val out = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val srcRect = Rect(cropX, cropY, cropX + cropW, cropY + cropH)
        val dstRect = RectF(0f, 0f, finalW.toFloat(), finalH.toFloat())
        canvas.drawBitmap(
            source,
            srcRect,
            dstRect,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        return out
    }

    /**
     * Auto-shrinks [text] from [initialSizePt] down to [minSizePt] in `0.5 pt` steps so it fits
     * inside [maxWidthPt]. If it still exceeds [maxWidthPt] at [minSizePt], truncates cleanly on
     * Unicode grapheme cluster boundaries (`BreakIterator.getCharacterInstance`) and appends `…`
     * so Hindi matras and conjuncts (`क्ष`, `त्र`, `ज्ञ`, `श्र`, `ि`, `ी`, `ु`, `ू`) are never cut mid-cluster.
     */
    fun shrinkAndFitText(
        text: String,
        initialSizePt: Float,
        minSizePt: Float,
        maxWidthPt: Float,
        bold: Boolean = false
    ): IdCardFittedTextResult {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty() || maxWidthPt <= 4f) {
            return IdCardFittedTextResult("", minSizePt, 0f, 0f, wasShrunk = false, wasEllipsized = false)
        }

        var sizePt = max(initialSizePt, minSizePt)
        var wasShrunk = false

        while (sizePt >= minSizePt - 0.01f) {
            val paint = textPaint(sizePt, COLOR_TEXT_DARK, bold = bold)
            val widthPt = measureTextPt(paint, clean)
            if (widthPt <= maxWidthPt) {
                val fm = paint.fontMetrics
                val heightPt = (fm.descent - fm.ascent) / TEXT_SCALE
                return IdCardFittedTextResult(
                    fittedText = clean,
                    resolvedFontSizePt = sizePt,
                    measuredWidthPt = widthPt,
                    measuredHeightPt = heightPt,
                    wasShrunk = wasShrunk,
                    wasEllipsized = false
                )
            }
            if (sizePt - 0.5f < minSizePt) break
            sizePt -= 0.5f
            wasShrunk = true
        }

        // At minSizePt, ellipsize on grapheme cluster boundaries via PdfTypographyAndMoneyHelper
        val minPaint = textPaint(minSizePt, COLOR_TEXT_DARK, bold = bold)
        var rawFitted = PdfTypographyAndMoneyHelper.fitText(
            text = clean,
            paint = minPaint,
            maxWidth = maxWidthPt * TEXT_SCALE,
            ellipsis = "…"
        )
        if (rawFitted.endsWith("…")) {
            var prefix = rawFitted.dropLast(1).trimEnd()
            while (prefix.endsWith('\u094D')) {
                prefix = prefix.dropLast(1).trimEnd()
            }
            rawFitted = if (prefix.isEmpty()) "…" else "$prefix…"
        }
        val ellipsized = if (rawFitted.isEmpty()) "…" else rawFitted
        val finalW = measureTextPt(minPaint, ellipsized).coerceAtMost(maxWidthPt)
        val fm = minPaint.fontMetrics
        val finalH = (fm.descent - fm.ascent) / TEXT_SCALE
        return IdCardFittedTextResult(
            fittedText = ellipsized,
            resolvedFontSizePt = minSizePt,
            measuredWidthPt = finalW,
            measuredHeightPt = finalH,
            wasShrunk = true,
            wasEllipsized = true
        )
    }

    /**
     * Splits [text] into complete Unicode grapheme clusters so Devanagari base consonants +
     * halants (`्`) + dependent vowel signs (matras) stay together as indivisible units.
     */
    fun splitGraphemeClusters(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val iterator = BreakIterator.getCharacterInstance(Locale.forLanguageTag("hi-IN"))
        iterator.setText(text)
        val clusters = mutableListOf<String>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            val rawCluster = text.substring(start, end)
            // If this slice starts with a Devanagari virama/halant or combining mark, merge with previous
            if (clusters.isNotEmpty() && isDevanagariCombiningContinuation(rawCluster)) {
                val prev = clusters.removeAt(clusters.lastIndex)
                clusters.add(prev + rawCluster)
            } else {
                clusters.add(rawCluster)
            }
            start = end
            end = iterator.next()
        }
        return clusters
    }

    private fun firstGraphemeCluster(word: String): String? =
        splitGraphemeClusters(word).firstOrNull()

    private fun isDevanagariCombiningContinuation(cluster: String): Boolean {
        if (cluster.isEmpty()) return false
        val code = cluster.codePointAt(0)
        // Devanagari combining signs: 0x0900..0x0903, 0x093A..0x094F, 0x0951..0x0957, 0x0962..0x0963
        return (code in 0x0900..0x0903) ||
            (code in 0x093A..0x094F) ||
            (code in 0x0951..0x0957) ||
            (code in 0x0962..0x0963)
    }

    /**
     * Shapes and measures [text] (including Hindi conjuncts and matras) to verify non-empty
     * glyph runs and positive visual advance bounds.
     */
    fun verifyTextShapingHasGlyphs(text: String, fontSizePt: Float = 9f): IdCardTextShapingMetrics {
        val clean = text.trim()
        if (clean.isEmpty()) {
            return IdCardTextShapingMetrics("", 0f, nonZeroBounds = false, hasDevanagariCodepoints = false, hasRenderableGlyphs = false)
        }
        val paint = textPaint(fontSizePt, COLOR_TEXT_DARK, bold = true)
        val advancePt = measureTextPt(paint, clean)
        val bounds = Rect()
        paint.getTextBounds(clean, 0, clean.length, bounds)
        val hasDevanagari = clean.any { ch -> ch.code in 0x0900..0x097F }
        val nonZeroBounds = advancePt > 0f && (bounds.width() > 0 || bounds.height() > 0)
        return IdCardTextShapingMetrics(
            text = clean,
            advanceWidthPt = advancePt,
            nonZeroBounds = nonZeroBounds,
            hasDevanagariCodepoints = hasDevanagari,
            hasRenderableGlyphs = advancePt > 0f
        )
    }

    internal fun wrapTextIntoLines(
        text: String,
        fontSizePt: Float,
        maxWidthPt: Float,
        maxLines: Int
    ): List<String> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return emptyList()
        val paint = textPaint(fontSizePt, COLOR_TEXT_DARK, bold = false)
        val wrapped = PdfTypographyAndMoneyHelper.wrap(clean, paint, maxWidthPt * TEXT_SCALE)
        if (wrapped.size <= maxLines) return wrapped
        val keepCount = (maxLines - 1).coerceAtLeast(0)
        val head = wrapped.take(keepCount)
        val tail = wrapped.drop(keepCount).joinToString(" ")
        val fittedTail = shrinkAndFitText(tail, fontSizePt, fontSizePt, maxWidthPt, bold = false).fittedText
        return head + fittedTail
    }

    internal fun textPaint(
        sizePt: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT
    ): Paint = PdfTypographyAndMoneyHelper.paint(
        context = null,
        sizePx = sizePt * TEXT_SCALE,
        bold = bold,
        color = color,
        align = align,
        letterSpacingEm = LETTER_SPACING_EM
    )

    internal fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.FILL
        this.color = color
    }

    internal fun strokePaint(color: Int, widthPt: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        this.color = color
        this.strokeWidth = widthPt
    }

    internal fun measureTextPt(paint: Paint, text: String): Float =
        paint.measureText(text) / TEXT_SCALE

    internal fun drawScaledText(canvas: Canvas, text: String, xPt: Float, yPt: Float, paint: Paint) {
        if (text.isEmpty()) return
        canvas.save()
        canvas.translate(xPt, yPt)
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(text, 0f, 0f, paint)
        canvas.restore()
    }

    internal fun parseColorSafe(hex: String, fallback: Int): Int =
        try {
            Color.parseColor(IdCardAccentPreset.normalizeHex(hex))
        } catch (_: Exception) {
            fallback
        }

    internal fun blendWithWhite(color: Int, whiteRatio: Float): Int {
        val ratio = whiteRatio.coerceIn(0f, 1f)
        val r = (Color.red(color) * (1f - ratio) + 255f * ratio).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - ratio) + 255f * ratio).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - ratio) + 255f * ratio).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun sanitizeFileName(raw: String, fallback: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').ifBlank { fallback }
}
