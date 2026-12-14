package com.example.domain

/**
 * Shared CSV cell formula-injection neutralizer (OWASP CSV Injection mitigation).
 * Prefixes `'` whenever a cell begins (after optional whitespace) with a formula
 * trigger character (`=`, `+`, `@`, `\t`, `\r`, or non-numeric `-`).
 */
object CsvFormulaSanitizer {
    private val PURE_SIGNED_NUMBER = Regex("^-[0-9]+(\\.[0-9]+)?$")

    fun neutralizeFormulaPrefix(raw: String): String {
        if (raw.isEmpty()) return raw
        val first = raw[0]
        if (first == '\t' || first == '\r') {
            return "'$raw"
        }
        val trimmed = raw.trimStart()
        if (trimmed.isEmpty()) return raw
        val lead = trimmed[0]
        val isDangerous = lead == '=' || lead == '+' || lead == '@' || lead == '\t' || lead == '\r' ||
            (lead == '-' && !PURE_SIGNED_NUMBER.matches(trimmed.trimEnd()))
        return if (isDangerous) "'$raw" else raw
    }

    fun escapeCell(
        raw: String,
        stripNewlines: Boolean = false,
        quoteSpaces: Boolean = false
    ): String {
        val base = if (stripNewlines) {
            raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        } else {
            raw
        }
        val safe = neutralizeFormulaPrefix(base)
        val needsQuotes = safe.contains(',') ||
            safe.contains('"') ||
            safe.contains('\n') ||
            safe.contains('\r') ||
            (quoteSpaces && safe.contains(' '))
        return if (needsQuotes) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }
}
