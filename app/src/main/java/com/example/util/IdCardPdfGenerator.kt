package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.util.Base64
import com.example.data.SchoolEntity
import com.example.domain.A4CardSlotPlacement
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardCanonicalLayout
import com.example.domain.IdCardDuplexFlipEdge
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardPrivacyGuard
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.IdCardTemplate
import com.example.domain.PdfBoxPt
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SignatureSlot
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

    private val COLOR_TEXT_DARK = Color.parseColor("#0F172A")
    private val COLOR_TEXT_MUTED = Color.parseColor("#475569")
    private val COLOR_BORDER_MUTED = Color.parseColor("#CBD5E1")
    private val COLOR_CROP_MARK = Color.parseColor("#64748B")
    private val COLOR_GOLD_ACCENT = Color.parseColor("#F59E0B")
    private val COLOR_GOLD_LIGHT = Color.parseColor("#FEF3C7")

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
        settings: IdCardPrintSettings = IdCardPrintSettings()
    ): List<Bitmap> {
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
            maxSheetPairs = 4
        )
    }

    /**
     * Generates the first-page Front and (when Duplex is enabled) Back preview bitmaps
     * for the pre-generation preview dialog.
     */
    fun renderFirstPageFrontAndBackPreview(
        request: IdCardBatchPdfRequest,
        scale: Int = 2
    ): List<Bitmap> {
        return renderPreviewBitmaps(
            request = request,
            scale = scale,
            maxSheetPairs = 1
        )
    }

    fun renderPreviewBitmaps(
        request: IdCardBatchPdfRequest,
        scale: Int = 2,
        maxSheetPairs: Int = 2,
        photoSource: IdCardPhotoSource = Base64IdCardPhotoSource
    ): List<Bitmap> {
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
                        drawSingleCardFrontInBox(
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
                        drawSingleCardBackInBox(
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
                            drawSingleCardFrontInBox(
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
                                drawSingleCardBackInBox(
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
            drawSingleCardFrontInBox(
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
            drawSingleCardBackInBox(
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

    // =========================================================================
    // 3. SINGLE CARD FRONT & BACK RENDERING IN CANONICAL CR80 SPACE
    // =========================================================================

    private fun drawSingleCardFrontInBox(
        canvas: Canvas,
        targetBox: PdfBoxPt,
        school: SchoolEntity,
        session: String,
        subject: IdCardSubjectData,
        settings: IdCardPrintSettings,
        logoBmp: Bitmap?,
        signatures: ResolvedDocumentSignatures?,
        photoSource: IdCardPhotoSource,
        onPhotoRecycled: () -> Unit,
        onPhotoWarning: (String) -> Unit
    ) {
        val canonicalW = IdCardLayoutEngine.canonicalCardWidthPt(settings.orientation)
        val canonicalH = IdCardLayoutEngine.canonicalCardHeightPt(settings.orientation)
        val scaleX = targetBox.width / canonicalW
        val scaleY = targetBox.height / canonicalH
        val uniformScale = min(scaleX, scaleY)

        val detailRows = buildFrontDetailRows(subject, settings)
        val layout = IdCardLayoutEngine.buildCanonicalFrontLayout(
            orientation = settings.orientation,
            detailRowCount = detailRows.size.coerceAtLeast(1)
        )

        val accentColor = parseColorSafe(settings.accentColorHex, Color.parseColor("#1E3A5F"))
        val accentLightColor = blendWithWhite(accentColor, 0.88f)
        val accentMidColor = blendWithWhite(accentColor, 0.25f)

        canvas.save()
        canvas.translate(targetBox.left, targetBox.top)
        canvas.scale(uniformScale, uniformScale)

        // 1. Card Base & Template Background
        val cardRect = RectF(0f, 0f, canonicalW, canonicalH)
        canvas.drawRoundRect(cardRect, 6f, 6f, fillPaint(Color.WHITE))

        when (settings.template) {
            IdCardTemplate.CLASSIC -> {
                val hdrRect = RectF(0f, 0f, canonicalW, layout.headerBox.bottom)
                canvas.drawRoundRect(hdrRect, 6f, 6f, fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 6f, canonicalW, layout.headerBox.bottom, fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 1.8f, canonicalW, layout.headerBox.bottom, fillPaint(COLOR_GOLD_ACCENT))
                canvas.drawRect(0f, layout.footerBox.top, canonicalW, canonicalH, fillPaint(accentLightColor))
            }
            IdCardTemplate.MODERN_BAND -> {
                val hdrRect = RectF(0f, 0f, canonicalW, layout.headerBox.bottom)
                canvas.drawRoundRect(hdrRect, 6f, 6f, fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 6f, canonicalW, layout.headerBox.bottom, fillPaint(accentColor))
                // Left accent stripe
                canvas.drawRect(0f, layout.headerBox.bottom, 3.5f, canonicalH - 4f, fillPaint(accentMidColor))
                canvas.drawRect(0f, layout.footerBox.top, canonicalW, canonicalH, fillPaint(accentLightColor))
            }
            IdCardTemplate.MINIMAL -> {
                // Clean white header with crisp accent bottom rule
                canvas.drawRect(0f, layout.headerBox.bottom - 1.5f, canonicalW, layout.headerBox.bottom, fillPaint(accentColor))
                canvas.drawLine(6f, layout.footerBox.top, canonicalW - 6f, layout.footerBox.top, strokePaint(COLOR_BORDER_MUTED, 0.7f))
            }
        }

        // Card outer border
        canvas.drawRoundRect(cardRect, 6f, 6f, strokePaint(accentColor, 1.1f))

        // 2. School Logo & Header Text
        val isDarkHeader = settings.template != IdCardTemplate.MINIMAL
        val headerTitleColor = if (isDarkHeader) Color.WHITE else accentColor
        val headerSubColor = if (isDarkHeader) Color.parseColor("#E2E8F0") else COLOR_TEXT_MUTED
        val headerTagColor = if (isDarkHeader) COLOR_GOLD_LIGHT else accentColor

        val hasLogo = logoBmp != null && !logoBmp.isRecycled
        if (hasLogo) {
            val logoDst = RectF(
                layout.logoBox.left,
                layout.logoBox.top,
                layout.logoBox.right,
                layout.logoBox.bottom
            )
            if (isDarkHeader) {
                canvas.drawRoundRect(logoDst, 4f, 4f, fillPaint(Color.WHITE))
            }
            val insetLogo = RectF(logoDst.left + 1.5f, logoDst.top + 1.5f, logoDst.right - 1.5f, logoDst.bottom - 1.5f)
            canvas.drawBitmap(logoBmp, null, insetLogo, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }

        val headerTextLeft = if (hasLogo) layout.headerTextBox.left else 7f
        val headerTextMaxW = (canonicalW - headerTextLeft - 6f).coerceAtLeast(40f)
        val rawSchoolName = IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.name).ifBlank { "SCHOOL IDENTITY CARD" }

        val schoolFit = shrinkAndFitText(
            text = rawSchoolName,
            initialSizePt = if (settings.orientation == IdCardOrientation.PORTRAIT) 7.8f else 8.4f,
            minSizePt = 5.6f,
            maxWidthPt = headerTextMaxW,
            bold = true
        )
        val schoolPaint = textPaint(schoolFit.resolvedFontSizePt, headerTitleColor, bold = true)
        drawScaledText(canvas, schoolFit.fittedText, headerTextLeft, layout.headerBox.top + 12f, schoolPaint)

        val schoolMetaLine = listOf(
            IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.address),
            IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.mobile).takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" • ")

        if (schoolMetaLine.isNotBlank()) {
            val subFit = shrinkAndFitText(
                text = schoolMetaLine,
                initialSizePt = 5.4f,
                minSizePt = 4.6f,
                maxWidthPt = headerTextMaxW,
                bold = false
            )
            drawScaledText(
                canvas,
                subFit.fittedText,
                headerTextLeft,
                layout.headerBox.top + 22f,
                textPaint(subFit.resolvedFontSizePt, headerSubColor, bold = false)
            )
        }

        val kindTag = if (subject.kind == IdCardSubjectKind.STAFF) {
            "STAFF ID • ${settings.resolvedValidityLine(subject.session.ifBlank { session })}"
        } else {
            "STUDENT ID • ${settings.resolvedValidityLine(subject.session.ifBlank { session })}"
        }
        val tagFit = shrinkAndFitText(
            text = kindTag,
            initialSizePt = 5.4f,
            minSizePt = 4.5f,
            maxWidthPt = headerTextMaxW,
            bold = true
        )
        drawScaledText(
            canvas,
            tagFit.fittedText,
            headerTextLeft,
            layout.headerBox.bottom - 5f,
            textPaint(tagFit.resolvedFontSizePt, headerTagColor, bold = true)
        )

        // 3. Photo Box (One photo decoded at a time, immediately recycled after draw)
        val photoRect = RectF(
            layout.photoBox.left,
            layout.photoBox.top,
            layout.photoBox.right,
            layout.photoBox.bottom
        )
        val cornerRadius = if (settings.photoShape == IdCardPhotoShape.ROUNDED) 7f else 1.5f
        canvas.drawRoundRect(photoRect, cornerRadius, cornerRadius, fillPaint(accentLightColor))

        val decodeOutcome = photoSource.decodePhotoForCard(
            subject = subject,
            targetWidthPx = PRINT_PHOTO_TARGET_W_PX,
            targetHeightPx = PRINT_PHOTO_TARGET_H_PX
        )

        when (decodeOutcome) {
            is IdCardPhotoDecodeOutcome.Decoded -> {
                val bmp = decodeOutcome.bitmap
                try {
                    val inset = RectF(
                        photoRect.left + 1.2f,
                        photoRect.top + 1.2f,
                        photoRect.right - 1.2f,
                        photoRect.bottom - 1.2f
                    )
                    canvas.save()
                    val clipPath = Path().apply {
                        addRoundRect(inset, cornerRadius, cornerRadius, Path.Direction.CW)
                    }
                    canvas.clipPath(clipPath)
                    canvas.drawBitmap(
                        bmp,
                        null,
                        inset,
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                    canvas.restore()
                } finally {
                    if (!bmp.isRecycled) {
                        bmp.recycle()
                        onPhotoRecycled()
                    }
                }
            }
            is IdCardPhotoDecodeOutcome.CorruptOrUnreadable -> {
                onPhotoWarning("Skipped unreadable photo for ${subject.fullName} (${decodeOutcome.reason})")
                drawVectorSilhouettePlaceholder(canvas, photoRect, subject.fullName, accentColor)
            }
            is IdCardPhotoDecodeOutcome.NoPhotoProvided -> {
                drawVectorSilhouettePlaceholder(canvas, photoRect, subject.fullName, accentColor)
            }
        }
        canvas.drawRoundRect(photoRect, cornerRadius, cornerRadius, strokePaint(accentColor, 0.9f))

        // 4. Admission / Staff Code Pill Badge
        val badgeRect = RectF(
            layout.badgePillBox.left,
            layout.badgePillBox.top,
            layout.badgePillBox.right,
            layout.badgePillBox.bottom
        )
        val badgeBg = if (settings.template == IdCardTemplate.MODERN_BAND) accentColor else accentLightColor
        val badgeTextCol = if (settings.template == IdCardTemplate.MODERN_BAND) Color.WHITE else accentColor
        canvas.drawRoundRect(badgeRect, 4f, 4f, fillPaint(badgeBg))
        val badgeFit = shrinkAndFitText(
            text = subject.badgeCodeLabel,
            initialSizePt = 5.8f,
            minSizePt = 4.6f,
            maxWidthPt = badgeRect.width() - 6f,
            bold = true
        )
        drawScaledText(
            canvas,
            badgeFit.fittedText,
            badgeRect.centerX(),
            badgeRect.centerY() + 2.1f,
            textPaint(badgeFit.resolvedFontSizePt, badgeTextCol, bold = true, align = Paint.Align.CENTER)
        )

        // 5. Auto-Shrink Subject Full Name (Hindi + English Conjunct/Matra Safe)
        val nameBox = layout.nameBox
        val isPortrait = settings.orientation == IdCardOrientation.PORTRAIT
        val nameFit = shrinkAndFitText(
            text = subject.fullName,
            initialSizePt = if (isPortrait) 8.6f else 8.8f,
            minSizePt = 5.6f,
            maxWidthPt = nameBox.width - 4f,
            bold = true
        )
        val nameAlign = if (isPortrait) Paint.Align.CENTER else Paint.Align.LEFT
        val nameX = if (isPortrait) nameBox.centerX else nameBox.left
        drawScaledText(
            canvas,
            nameFit.fittedText,
            nameX,
            nameBox.top + 10.5f,
            textPaint(nameFit.resolvedFontSizePt, accentColor, bold = true, align = nameAlign)
        )

        // 6. Structured Detail Rows (Strictly within layout.detailRowBoxes)
        val labelWidthPt = if (isPortrait) 38f else 44f
        detailRows.forEachIndexed { idx, (label, value) ->
            val rowBox = layout.detailRowBoxes.getOrNull(idx) ?: return@forEachIndexed
            val baselineY = rowBox.top + min(rowBox.height * 0.78f, 8.8f)

            val labelFit = shrinkAndFitText(
                text = label,
                initialSizePt = 5.8f,
                minSizePt = 4.6f,
                maxWidthPt = labelWidthPt - 2f,
                bold = true
            )
            drawScaledText(
                canvas,
                labelFit.fittedText,
                rowBox.left,
                baselineY,
                textPaint(labelFit.resolvedFontSizePt, COLOR_TEXT_MUTED, bold = true)
            )

            val valueLeft = rowBox.left + labelWidthPt
            val valueMaxW = (rowBox.right - valueLeft - 2f).coerceAtLeast(24f)
            val valueFit = shrinkAndFitText(
                text = value.ifBlank { "-" },
                initialSizePt = 6.2f,
                minSizePt = 4.8f,
                maxWidthPt = valueMaxW,
                bold = true
            )
            drawScaledText(
                canvas,
                valueFit.fittedText,
                valueLeft,
                baselineY,
                textPaint(valueFit.resolvedFontSizePt, COLOR_TEXT_DARK, bold = true)
            )
        }

        // 7. Footer Bar + Optional Principal Signatory
        val footerTop = layout.footerBox.top
        val footerBaseY = canonicalH - 5.5f
        val leftBadgeText = when {
            subject.transportBadge.isNotBlank() -> "BUS: ${subject.transportBadge}"
            subject.kind == IdCardSubjectKind.STAFF -> "AUTHORIZED STAFF"
            else -> "REGULAR STUDENT"
        }
        val leftFooterMaxW = (layout.signatureBox.left - 10f).coerceAtLeast(36f)
        val leftFootFit = shrinkAndFitText(
            text = leftBadgeText,
            initialSizePt = 5.4f,
            minSizePt = 4.4f,
            maxWidthPt = leftFooterMaxW,
            bold = true
        )
        drawScaledText(
            canvas,
            leftFootFit.fittedText,
            6f,
            footerBaseY,
            textPaint(leftFootFit.resolvedFontSizePt, COLOR_TEXT_MUTED, bold = true)
        )

        if (settings.showPrincipalSignature) {
            drawScaledText(
                canvas,
                "Principal Signatory",
                canonicalW - 6f,
                footerBaseY,
                textPaint(5.4f, accentColor, bold = true, align = Paint.Align.RIGHT)
            )
            if (signatures != null && signatures.printEnabled) {
                val idSlot = signatures.configuredSlots.firstOrNull { !it.isSeal } ?: SignatureSlot.PRINCIPAL
                SignaturePdfDrawHelper.drawSignatureAboveLine(
                    canvas = canvas,
                    signatures = signatures,
                    slot = idSlot,
                    anchorX = layout.signatureBox.centerX,
                    lineY = footerBaseY - 6.5f,
                    maxWidthPt = 44f,
                    maxHeightPt = 13f,
                    centerAroundX = true,
                    verticalGapAboveLinePt = 0.5f
                )
                SignaturePdfDrawHelper.drawSchoolSeal(
                    canvas = canvas,
                    signatures = signatures,
                    centerX = layout.signatureBox.left - 12f,
                    centerY = footerTop + 10f,
                    diameterPt = 17f
                )
            }
        }

        canvas.restore()
    }

    private fun drawSingleCardBackInBox(
        canvas: Canvas,
        targetBox: PdfBoxPt,
        school: SchoolEntity,
        session: String,
        subject: IdCardSubjectData,
        settings: IdCardPrintSettings,
        logoBmp: Bitmap?,
        signatures: ResolvedDocumentSignatures?
    ) {
        val canonicalW = IdCardLayoutEngine.canonicalCardWidthPt(settings.orientation)
        val canonicalH = IdCardLayoutEngine.canonicalCardHeightPt(settings.orientation)
        val uniformScale = min(targetBox.width / canonicalW, targetBox.height / canonicalH)

        val accentColor = parseColorSafe(settings.accentColorHex, Color.parseColor("#1E3A5F"))
        val accentLightColor = blendWithWhite(accentColor, 0.90f)

        canvas.save()
        canvas.translate(targetBox.left, targetBox.top)
        canvas.scale(uniformScale, uniformScale)

        val cardRect = RectF(0f, 0f, canonicalW, canonicalH)
        canvas.drawRoundRect(cardRect, 6f, 6f, fillPaint(Color.WHITE))

        // Top header bar on back
        val backHeaderH = 22f
        canvas.drawRoundRect(RectF(0f, 0f, canonicalW, backHeaderH), 6f, 6f, fillPaint(accentColor))
        canvas.drawRect(0f, backHeaderH - 6f, canonicalW, backHeaderH, fillPaint(accentColor))
        canvas.drawRoundRect(cardRect, 6f, 6f, strokePaint(accentColor, 1.1f))

        val backHdrFit = shrinkAndFitText(
            text = "महत्वपूर्ण विवरण • IMPORTANT INFORMATION",
            initialSizePt = 6.0f,
            minSizePt = 4.8f,
            maxWidthPt = canonicalW - 12f,
            bold = true
        )
        drawScaledText(
            canvas,
            backHdrFit.fittedText,
            canonicalW / 2f,
            14f,
            textPaint(backHdrFit.resolvedFontSizePt, Color.WHITE, bold = true, align = Paint.Align.CENTER)
        )

        var y = backHeaderH + 11f
        val contentLeft = 8f
        val contentW = canonicalW - 16f
        val lineStep = if (settings.orientation == IdCardOrientation.PORTRAIT) 11.5f else 9.8f

        fun drawBackSection(title: String, body: String) {
            if (body.isBlank() || y > canonicalH - 36f) return
            val titleFit = shrinkAndFitText(title, 5.5f, 4.6f, contentW, bold = true)
            drawScaledText(
                canvas,
                titleFit.fittedText,
                contentLeft,
                y,
                textPaint(titleFit.resolvedFontSizePt, accentColor, bold = true)
            )
            y += lineStep * 0.82f

            val lines = wrapTextIntoLines(
                text = body,
                fontSizePt = 5.6f,
                maxWidthPt = contentW,
                maxLines = 2
            )
            lines.forEach { ln ->
                if (y <= canonicalH - 32f) {
                    drawScaledText(
                        canvas,
                        ln,
                        contentLeft,
                        y,
                        textPaint(5.6f, COLOR_TEXT_DARK, bold = false)
                    )
                    y += lineStep * 0.82f
                }
            }
            y += 2.5f
        }

        // 1. Optional Student/Holder Residential Address on Back
        if (settings.showBackStudentAddress && subject.residentialAddress.isNotBlank()) {
            drawBackSection(
                title = "Address / पता:",
                body = subject.residentialAddress
            )
        }

        // 2. Emergency Contact Phone(s)
        if (settings.showBackEmergencyPhones) {
            val emergencyLine = listOfNotNull(
                subject.emergencyPhone.takeIf { it.isNotBlank() }?.let { "Guardian/Staff: $it" },
                IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.mobile).takeIf { it.isNotBlank() }?.let { "School Office: $it" }
            ).joinToString("  |  ")
            if (emergencyLine.isNotBlank()) {
                drawBackSection(
                    title = "Emergency Contact / आपातकालीन संपर्क:",
                    body = emergencyLine
                )
            }
        }

        // 3. School Campus Address & Return Line
        val schoolReturnAddr = listOf(
            IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.name),
            IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.address),
            IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.mobile).takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty()
        ).filter { it.isNotBlank() }.joinToString(", ")

        if (settings.showBackReturnLine) {
            drawBackSection(
                title = settings.resolvedBackReturnLine(),
                body = schoolReturnAddr
            )
        } else if (schoolReturnAddr.isNotBlank()) {
            drawBackSection(
                title = "School Address / विद्यालय पता:",
                body = schoolReturnAddr
            )
        }

        // 4. Owner-editable Short Instructions + Validity
        drawBackSection(
            title = "Instructions / निर्देश (${settings.resolvedValidityLine(subject.session.ifBlank { session })}):",
            body = settings.resolvedBackInstructionsLine()
        )

        // 5. Back Bottom Bar with School Logo watermark / Principal Signature
        val footerTop = canonicalH - 26f
        canvas.drawRect(1f, footerTop, canonicalW - 1f, canonicalH - 1f, fillPaint(accentLightColor))
        canvas.drawLine(6f, footerTop, canonicalW - 6f, footerTop, strokePaint(COLOR_BORDER_MUTED, 0.6f))

        if (logoBmp != null && !logoBmp.isRecycled) {
            val smLogo = RectF(8f, footerTop + 4f, 24f, canonicalH - 4f)
            canvas.drawBitmap(logoBmp, null, smLogo, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        val validityFoot = settings.resolvedValidityLine(subject.session.ifBlank { session })
        val valX = if (logoBmp != null && !logoBmp.isRecycled) 28f else 8f
        val valFit = shrinkAndFitText(
            text = "Valid: $validityFoot",
            initialSizePt = 5.3f,
            minSizePt = 4.4f,
            maxWidthPt = (canonicalW - valX - 68f).coerceAtLeast(36f),
            bold = true
        )
        drawScaledText(
            canvas,
            valFit.fittedText,
            valX,
            canonicalH - 8f,
            textPaint(valFit.resolvedFontSizePt, COLOR_TEXT_MUTED, bold = true)
        )

        if (settings.showPrincipalSignature) {
            drawScaledText(
                canvas,
                "Issuing Authority",
                canonicalW - 8f,
                canonicalH - 5f,
                textPaint(5.2f, accentColor, bold = true, align = Paint.Align.RIGHT)
            )
            if (signatures != null && signatures.printEnabled) {
                val idSlot = signatures.configuredSlots.firstOrNull { !it.isSeal } ?: SignatureSlot.PRINCIPAL
                SignaturePdfDrawHelper.drawSignatureAboveLine(
                    canvas = canvas,
                    signatures = signatures,
                    slot = idSlot,
                    anchorX = canonicalW - 34f,
                    lineY = canonicalH - 11f,
                    maxWidthPt = 42f,
                    maxHeightPt = 12f,
                    centerAroundX = true,
                    verticalGapAboveLinePt = 0.5f
                )
            }
        }

        canvas.restore()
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
                rows.add("DOB:" to subject.dob)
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
                rows.add("DOB:" to subject.dob)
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
    // 4. PHOTO SILHOUETTE, DOWNSCALING & HINDI / SHRINK-TO-FIT TEXT ENGINE
    // =========================================================================

    private fun drawVectorSilhouettePlaceholder(
        canvas: Canvas,
        photoRect: RectF,
        fullName: String,
        accentColor: Int
    ) {
        val silhouetteColor = blendWithWhite(accentColor, 0.45f)
        val cx = photoRect.centerX()
        val cy = photoRect.centerY()
        val rHead = min(photoRect.width(), photoRect.height()) * 0.17f

        // Head circle
        canvas.drawCircle(cx, cy - rHead * 0.85f, rHead, fillPaint(silhouetteColor))

        // Shoulders arc
        val shoulderW = photoRect.width() * 0.56f
        val shoulderH = photoRect.height() * 0.30f
        val shoulderRect = RectF(
            cx - shoulderW / 2f,
            cy + rHead * 0.35f,
            cx + shoulderW / 2f,
            cy + rHead * 0.35f + shoulderH
        )
        canvas.drawRoundRect(shoulderRect, shoulderW * 0.35f, shoulderW * 0.35f, fillPaint(silhouetteColor))

        // Initials pill at bottom of photo frame
        val initials = extractInitials(fullName)
        if (initials.isNotEmpty()) {
            val initP = textPaint(6.2f, accentColor, bold = true, align = Paint.Align.CENTER)
            drawScaledText(canvas, initials, cx, photoRect.bottom - 4.5f, initP)
        }
    }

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

        // At minSizePt, ellipsize on grapheme cluster boundaries
        val minPaint = textPaint(minSizePt, COLOR_TEXT_DARK, bold = bold)
        val graphemes = splitGraphemeClusters(clean)
        val ellipsis = "…"
        var low = 0
        var high = graphemes.size
        while (low < high) {
            val mid = (low + high + 1) / 2
            val candidate = graphemes.subList(0, mid).joinToString("").trimEnd() + ellipsis
            if (measureTextPt(minPaint, candidate) <= maxWidthPt) {
                low = mid
            } else {
                high = mid - 1
            }
        }
        val ellipsized = if (low <= 0) {
            ellipsis
        } else {
            graphemes.subList(0, low).joinToString("").trimEnd() + ellipsis
        }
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

    private fun wrapTextIntoLines(
        text: String,
        fontSizePt: Float,
        maxWidthPt: Float,
        maxLines: Int
    ): List<String> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return emptyList()
        val paint = textPaint(fontSizePt, COLOR_TEXT_DARK, bold = false)
        if (measureTextPt(paint, clean) <= maxWidthPt) return listOf(clean)

        val words = clean.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()

        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (measureTextPt(paint, candidate) <= maxWidthPt) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    if (lines.size >= maxLines) break
                    current = StringBuilder(w)
                } else {
                    val fitted = shrinkAndFitText(w, fontSizePt, fontSizePt, maxWidthPt, bold = false)
                    lines.add(fitted.fittedText)
                    if (lines.size >= maxLines) break
                }
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            val lastFit = shrinkAndFitText(current.toString(), fontSizePt, fontSizePt, maxWidthPt, bold = false)
            lines.add(lastFit.fittedText)
        }
        return lines.take(maxLines)
    }

    private fun textPaint(
        sizePt: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.color = color
        this.textSize = sizePt * TEXT_SCALE
        this.typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        this.textAlign = align
        this.letterSpacing = LETTER_SPACING_EM
    }

    private fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.FILL
        this.color = color
    }

    private fun strokePaint(color: Int, widthPt: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        this.color = color
        this.strokeWidth = widthPt
    }

    private fun measureTextPt(paint: Paint, text: String): Float =
        paint.measureText(text) / TEXT_SCALE

    private fun drawScaledText(canvas: Canvas, text: String, xPt: Float, yPt: Float, paint: Paint) {
        if (text.isEmpty()) return
        canvas.save()
        canvas.translate(xPt, yPt)
        canvas.scale(1f / TEXT_SCALE, 1f / TEXT_SCALE)
        canvas.drawText(text, 0f, 0f, paint)
        canvas.restore()
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int =
        try {
            Color.parseColor(IdCardAccentPreset.normalizeHex(hex))
        } catch (_: Exception) {
            fallback
        }

    private fun blendWithWhite(color: Int, whiteRatio: Float): Int {
        val ratio = whiteRatio.coerceIn(0f, 1f)
        val r = (Color.red(color) * (1f - ratio) + 255f * ratio).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - ratio) + 255f * ratio).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - ratio) + 255f * ratio).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun sanitizeFileName(raw: String, fallback: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').ifBlank { fallback }
}
