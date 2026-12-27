package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import java.text.BreakIterator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Single source of truth for offline PDF typography, Indian rupee formatting, IST date/time
 * formatting, and grapheme-safe Devanagari/Latin text wrapping across PDF generators.
 *
 * Uses `res/font/noto_sans_devanagari.ttf` ([R.font.noto_sans_devanagari]) with a `@Volatile`
 * in-memory cache and safe fallback to [Typeface.SANS_SERIF] so Robolectric and headless callers
 * never crash if resources are unavailable.
 */
object PdfTypographyAndMoneyHelper {

    private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val IST_DATE_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val IST_DATE_TIME_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    private val IST_FILE_STAMP_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.ENGLISH)
    private val HI_LOCALE: Locale = Locale.forLanguageTag("hi-IN")

    @Volatile
    private var cachedRegular: Typeface? = null

    @Volatile
    private var cachedBold: Typeface? = null

    /**
     * Pre-loads and caches the bundled Devanagari typeface when a [Context] is available so
     * subsequent preview renders with `context = null` reuse the cached typeface.
     */
    fun warmUp(context: Context?) {
        if (context == null) return
        regular(context)
        bold(context)
    }

    /**
     * Returns the regular PDF typeface backed by `res/font/noto_sans_devanagari.ttf`, cached in
     * a `@Volatile` field. Safely falls back to [Typeface.SANS_SERIF] if loading fails or returns null.
     */
    fun regular(context: Context?): Typeface {
        cachedRegular?.let { return it }
        if (context != null) {
            val loaded = runCatching {
                ResourcesCompat.getFont(context, R.font.noto_sans_devanagari)
            }.getOrNull()
            if (loaded != null) {
                val normal = runCatching { Typeface.create(loaded, Typeface.NORMAL) }.getOrNull() ?: loaded
                cachedRegular = normal
                return normal
            }
        }
        return runCatching { Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL) }
            .getOrNull() ?: Typeface.SANS_SERIF
    }

    /**
     * Returns the bold PDF typeface backed by `res/font/noto_sans_devanagari.ttf`, cached in a
     * `@Volatile` field. Safely falls back to bold [Typeface.SANS_SERIF] if loading fails.
     */
    fun bold(context: Context?): Typeface {
        cachedBold?.let { return it }
        val base = if (context != null) regular(context) else cachedRegular
        if (base != null && cachedRegular != null) {
            val derived = runCatching { Typeface.create(base, Typeface.BOLD) }.getOrNull() ?: base
            cachedBold = derived
            return derived
        }
        return runCatching { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            .getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    /**
     * Formats [amount] in Indian 2-2-3 digit grouping prefixed with `₹` (e.g. `₹1,25,000`,
     * `-₹1,250`, `₹0`). Delegates to [formatIndianRupees] as the single grouping implementation.
     */
    fun money(amount: Long, showPlusSign: Boolean = false): String =
        formatIndianRupees(amount, showPlusSign = showPlusSign)

    /**
     * Formats [amount] in Indian 2-2-3 digit grouping prefixed with `₹`.
     * Delegates to [formatIndianRupees] as the single grouping implementation.
     */
    fun money(amount: Int, showPlusSign: Boolean = false): String =
        formatIndianRupees(amount, showPlusSign = showPlusSign)

    /**
     * Formats [amount] in Indian 2-2-3 digit grouping without the `₹` symbol (e.g. `1,25,000`,
     * `-1,250`, `0`) for CSV-like outputs and table columns whose header already displays `(₹)`.
     */
    fun moneyPlain(amount: Long): String =
        formatIndianRupees(amount, showPlusSign = false).replace("₹", "")

    /**
     * Formats [amount] in Indian 2-2-3 digit grouping without the `₹` symbol.
     */
    fun moneyPlain(amount: Int): String =
        moneyPlain(amount.toLong())

    /**
     * Formats [epochMs] as `DD MMM YYYY` in `Asia/Kolkata` (e.g. `17 Dec 2026`).
     * Returns `""` when [epochMs] is non-positive.
     */
    fun istDate(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return Instant.ofEpochMilli(epochMs).atZone(IST_ZONE).format(IST_DATE_FMT)
    }

    /**
     * Formats [epochMs] as `DD MMM YYYY, hh:mm a` in `Asia/Kolkata` (e.g. `17 Dec 2026, 09:30 AM`).
     * Returns `""` when [epochMs] is non-positive.
     */
    fun istDateTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return Instant.ofEpochMilli(epochMs).atZone(IST_ZONE).format(IST_DATE_TIME_FMT)
    }

    /**
     * Formats an ISO/date string (`YYYY-MM-DD`, `DD-MM-YYYY`, `DD/MM/YYYY`) into `DD MMM YYYY`
     * in `Asia/Kolkata` via [formatIstDateDdMmmYyyy].
     */
    fun istDateFromIso(rawDate: String): String =
        formatIstDateDdMmmYyyy(rawDate)

    /**
     * Returns an IST `yyyyMMdd_HHmm` file stamp for generated PDF filenames without using
     * `SimpleDateFormat`.
     */
    fun istFileStamp(epochMs: Long = System.currentTimeMillis()): String {
        val safeMs = if (epochMs > 0L) epochMs else System.currentTimeMillis()
        return Instant.ofEpochMilli(safeMs).atZone(IST_ZONE).format(IST_FILE_STAMP_FMT)
    }

    /**
     * Builds an anti-aliased, subpixel-rendered [Paint] using this helper's regular or bold
     * typeface.
     */
    fun paint(
        context: Context?,
        sizePx: Float,
        bold: Boolean = false,
        color: Int = Color.BLACK,
        align: Paint.Align = Paint.Align.LEFT,
        italic: Boolean = false,
        letterSpacingEm: Float = 0f
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        isAntiAlias = true
        isSubpixelText = true
        textSize = sizePx
        this.color = color
        textAlign = align
        if (letterSpacingEm != 0f) {
            letterSpacing = letterSpacingEm
        }
        val base = if (bold) bold(context) else regular(context)
        typeface = if (italic) {
            val style = if (bold) Typeface.BOLD_ITALIC else Typeface.ITALIC
            runCatching { Typeface.create(base, style) }.getOrNull() ?: base
        } else {
            base
        }
    }

    /**
     * Wraps [text] to fit within [maxWidth] using [paint]. Preserves explicit line breaks, wraps
     * at whitespace word boundaries, and splits oversized single words strictly on Unicode grapheme
     * cluster boundaries via [BreakIterator] so Devanagari conjuncts and matras are never broken.
     */
    fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
        val normalized = text.trim()
        if (normalized.isEmpty()) return emptyList()
        if (maxWidth <= 0f) return listOf(normalized)

        val result = mutableListOf<String>()
        val paragraphs = normalized.split('\n')
        for (paragraph in paragraphs) {
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            val current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.clear()
                    current.append(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        result += current.toString()
                        current.clear()
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current.append(word)
                    } else {
                        val chunks = splitWordByGraphemes(word, paint, maxWidth)
                        if (chunks.size > 1) {
                            for (i in 0 until chunks.lastIndex) {
                                result += chunks[i]
                            }
                        }
                        if (chunks.isNotEmpty()) {
                            current.append(chunks.last())
                        }
                    }
                }
            }
            if (current.isNotEmpty()) {
                result += current.toString()
            }
        }
        return result
    }

    /**
     * Truncates [text] to fit within [maxWidth] using [paint] and appends [ellipsis], cutting
     * only at Unicode grapheme cluster boundaries so Devanagari conjuncts/matras remain valid.
     */
    fun fitText(
        text: String,
        paint: Paint,
        maxWidth: Float,
        ellipsis: String = "..."
    ): String {
        val clean = text.trim()
        if (clean.isEmpty() || maxWidth <= 0f) return ""
        if (paint.measureText(clean) <= maxWidth) return clean

        val boundaries = graphemeBoundaries(clean)
        var bestEnd = 0
        for (end in boundaries) {
            if (end <= 0) continue
            val rawPrefix = clean.substring(0, end).trimEnd()
            if (rawPrefix.endsWith('\u094D') || rawPrefix.endsWith('\u200C') || rawPrefix.endsWith('\u200D')) {
                continue
            }
            val candidate = rawPrefix + ellipsis
            if (paint.measureText(candidate) <= maxWidth) {
                bestEnd = end
            } else {
                break
            }
        }
        var prefix = if (bestEnd > 0) clean.substring(0, bestEnd).trimEnd() else ""
        while (prefix.isNotEmpty() && (prefix.last() == '\u094D' || prefix.last() == '\u200C' || prefix.last() == '\u200D')) {
            prefix = prefix.dropLast(1).trimEnd()
        }
        return if (prefix.isEmpty()) {
            if (paint.measureText(ellipsis) <= maxWidth) ellipsis else ""
        } else {
            prefix + ellipsis
        }
    }

    private fun splitWordByGraphemes(word: String, paint: Paint, maxWidth: Float): List<String> {
        val boundaries = graphemeBoundaries(word)
        if (boundaries.size <= 1) return listOf(word)

        val chunks = mutableListOf<String>()
        var start = 0
        var lastFittingEnd = 0
        var idx = 0
        while (idx < boundaries.size) {
            val end = boundaries[idx]
            val piece = word.substring(start, end)
            if (paint.measureText(piece) <= maxWidth || lastFittingEnd == start) {
                if (!piece.endsWith('\u094D') || lastFittingEnd == start) {
                    lastFittingEnd = end
                }
                idx++
            } else {
                chunks += word.substring(start, lastFittingEnd)
                start = lastFittingEnd
            }
        }
        if (start < word.length) {
            chunks += word.substring(start, word.length)
        }
        return chunks
    }

    private fun graphemeBoundaries(text: String): List<Int> {
        val iterator = BreakIterator.getCharacterInstance(HI_LOCALE)
        iterator.setText(text)
        val ends = mutableListOf<Int>()
        iterator.first()
        var next = iterator.next()
        while (next != BreakIterator.DONE) {
            ends += next
            next = iterator.next()
        }
        return ends
    }
}
