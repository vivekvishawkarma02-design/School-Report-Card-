package com.example.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Shared CSV formatting utility for D4-A money reports (pure Kotlin, zero Android/Firebase imports).
 *
 * - Always starts with UTF-8 BOM (`\uFEFF`) so Excel/Sheets renders Devanagari correctly.
 * - Uses [CsvFormulaSanitizer.escapeCell] for RFC-4180 quoting and OWASP formula-injection guard
 *   (`=`, `+`, `-`, `@`, `\t`, `\r` prefixed with `'`).
 * - Formats amounts strictly from `Long` paise to 2 decimal places (`0.00`) without `Double`.
 * - Formats dates in `Asia/Kolkata` (IST).
 */
object MoneyCsvFormatter {

    const val UTF8_BOM: String = "\uFEFF"

    private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val IST_DATE_OUT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)

    fun cell(raw: String): String {
        val guarded = CsvFormulaSanitizer.neutralizeFormulaPrefix(raw)
        val flattened = guarded.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        return if (flattened.contains(',') || flattened.contains('"')) {
            "\"${flattened.replace("\"", "\"\"")}\""
        } else {
            flattened
        }
    }

    fun row(cells: List<String>): String = cells.joinToString(",") { cell(it) }

    fun rawNumericRow(cells: List<Pair<String, Boolean>>): String =
        cells.joinToString(",") { (value, isNumeric) ->
            if (isNumeric) value else cell(value)
        }

    fun formatPaiseDecimal(paise: Long): String {
        val isNegative = paise < 0L
        val absVal = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else if (isNegative) -paise else paise
        val rupees = absVal / 100L
        val remPaise = (absVal % 100L).toInt()
        val prefix = if (isNegative && absVal > 0L) "-" else ""
        val pStr = if (remPaise < 10) "0$remPaise" else "$remPaise"
        return "$prefix$rupees.$pStr"
    }

    fun formatRupeesDecimal(rupees: Long): String = formatPaiseDecimal(rupees * 100L)

    fun formatIstDateFromIso(dateIso: String): String {
        val trimmed = dateIso.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            LocalDate.parse(trimmed.take(10)).format(IST_DATE_OUT)
        }.getOrElse { trimmed }
    }

    fun formatIstDateFromEpochMs(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return Instant.ofEpochMilli(epochMs).atZone(IST_ZONE).format(IST_DATE_OUT)
    }

    fun buildDocument(header: List<String>, rows: List<List<String>>): String = buildString {
        append(UTF8_BOM)
        append(row(header)).append("\r\n")
        for (r in rows) {
            append(row(r)).append("\r\n")
        }
    }

    /**
     * Builds a CSV document where cells tagged `isNumeric = true` skip formula-prefix escaping
     * (so negative numbers like `-125.00` stay numeric), while all text cells are OWASP-guarded.
     */
    fun buildTypedDocument(
        header: List<String>,
        rows: List<List<Pair<String, Boolean>>>
    ): String = buildString {
        append(UTF8_BOM)
        append(row(header)).append("\r\n")
        for (r in rows) {
            append(rawNumericRow(r)).append("\r\n")
        }
    }
}
