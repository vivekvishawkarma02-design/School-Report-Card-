package com.example.domain

/**
 * Sanitizes Zoom / Google Meet / Microsoft Teams / generic HTTPS URLs for Class Diary
 * & Official Circulars. Strictly rejects non-HTTPS protocols (`http://`, `javascript:`,
 * `file://`, whitespace, control characters, or blank strings).
 */
object OnlineClassLinkHelper {
    private const val PREFIX = "[Live Class]"
    private val URL_REGEX = Regex("https://[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(?:/[^\\s<>\"']*)?")

    fun sanitizeMeetingUrl(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > 240) return null
        if (!clean.startsWith("https://", ignoreCase = true)) return null
        if (clean.any { it.isWhitespace() || it.isISOControl() }) return null
        val normalized = "https://" + clean.substring(8)
        return URL_REGEX.find(normalized)?.value?.takeIf { it.length == normalized.length }
    }

    fun extractMeetingUrl(note: String): String? =
        URL_REGEX.find(note)?.value?.let { sanitizeMeetingUrl(it) }

    fun stripMeetingLine(note: String): String {
        return note.lines()
            .filterNot { it.trim().startsWith(PREFIX, ignoreCase = true) || URL_REGEX.matches(it.trim()) }
            .joinToString("\n")
            .trim()
    }

    fun mergeNoteAndMeetingUrl(baseNote: String, rawMeetingUrl: String): String {
        val cleanBase = stripMeetingLine(baseNote)
        val cleanUrl = sanitizeMeetingUrl(rawMeetingUrl) ?: return cleanBase
        return if (cleanBase.isBlank()) {
            "$PREFIX $cleanUrl"
        } else {
            "$cleanBase\n$PREFIX $cleanUrl"
        }
    }
}
