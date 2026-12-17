package com.example.domain

import java.util.Locale

/**
 * Result of parsing an optional stop location input into WGS-84 latitude/longitude.
 */
sealed class StopLocationParseResult {
    data object Empty : StopLocationParseResult()
    data class Valid(val lat: Double, val lng: Double) : StopLocationParseResult()
    data class Invalid(val reasonEn: String, val reasonHi: String) : StopLocationParseResult()
}

/**
 * Pure-Kotlin parser, validator, and geo-URI formatter for optional bus stop coordinates.
 *
 * Accepts:
 * - `"26.8467, 80.9462"` or `"26.8467 80.9462"`
 * - Google Maps links containing `@26.8467,80.9462`, `?q=26.8467,80.9462`, `query=26.8467,80.9462`, or `ll=26.8467,80.9462`
 * - `geo:26.8467,80.9462` or `geo:26.8467,80.9462?q=26.8467,80.9462(Stop)`
 * - Devanagari numerals (`०१२३४५६७८९`) automatically normalized to ASCII digits.
 */
object StopLocationParser {

    private val COORD_PAIR_REGEX = Regex(
        """([-+]?\d+(?:\.\d+)?)\s*[,;\s]\s*([-+]?\d+(?:\.\d+)?)"""
    )
    private val MAPS_AT_REGEX = Regex(
        """@([-+]?\d+(?:\.\d+)?),([-+]?\d+(?:\.\d+)?)"""
    )
    private val MAPS_QUERY_REGEX = Regex(
        """(?i)(?:[?&](?:q|query|ll|center|destination|sll)=|geo:)(?:loc:)?([-+]?\d+(?:\.\d+)?)\s*,\s*([-+]?\d+(?:\.\d+)?)"""
    )
    private val SHORT_MAPS_LINK_REGEX = Regex(
        """(?i)\b(?:maps\.app\.goo\.gl|goo\.gl/maps|g\.co/maps)\b"""
    )
    private val STRICT_TWO_NUMBERS_REGEX = Regex(
        """^\s*([-+]?\d+(?:\.\d+)?)\s*[,;\s]+\s*([-+]?\d+(?:\.\d+)?)\s*$"""
    )

    fun parse(rawInput: String?): StopLocationParseResult {
        val normalized = normalizeDigits(rawInput).trim()
        if (normalized.isEmpty()) return StopLocationParseResult.Empty

        val isShortLink = SHORT_MAPS_LINK_REGEX.containsMatchIn(normalized)
        val pair: Pair<Double, Double>? = when {
            normalized.startsWith("geo:", ignoreCase = true) ||
                normalized.contains("maps", ignoreCase = true) ||
                normalized.contains("http://", ignoreCase = true) ||
                normalized.contains("https://", ignoreCase = true) -> {
                extractFromLinkOrGeo(normalized)
            }
            STRICT_TWO_NUMBERS_REGEX.matches(normalized) -> {
                val match = STRICT_TWO_NUMBERS_REGEX.matchEntire(normalized)
                parseMatch(match)
            }
            else -> null
        }

        if (pair == null) {
            return if (isShortLink) {
                StopLocationParseResult.Invalid(
                    reasonEn = "Short Maps links (maps.app.goo.gl) cannot be expanded offline. Open the pin in Google Maps, copy the coordinates (26.8467, 80.9462) or full URL, and paste here.",
                    reasonHi = "छोटा Maps लिंक (maps.app.goo.gl) ऑफ़लाइन नहीं खुल सकता। Google Maps में पिन खोलकर निर्देशांक (26.8467, 80.9462) या पूरा URL कॉपी कर के पेस्ट करें।"
                )
            } else {
                StopLocationParseResult.Invalid(
                    reasonEn = "Enter coordinates like 26.8467, 80.9462 or paste a Google Maps pin link.",
                    reasonHi = "26.8467, 80.9462 जैसे निर्देशांक लिखें या Google Maps पिन लिंक पेस्ट करें।"
                )
            }
        }

        val (lat, lng) = pair
        if (!isValidCoordinatePair(lat, lng)) {
            return StopLocationParseResult.Invalid(
                reasonEn = "Latitude must be -90..90 and longitude -180..180.",
                reasonHi = "अक्षांश -90..90 और देशांतर -180..180 के बीच होना चाहिए।"
            )
        }
        return StopLocationParseResult.Valid(lat = lat, lng = lng)
    }

    fun isValidCoordinatePair(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (!lat.isFinite() || !lng.isFinite()) return false
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }

    fun formatInput(lat: Double?, lng: Double?): String {
        if (!isValidCoordinatePair(lat, lng)) return ""
        return "${formatCoord(lat!!)}, ${formatCoord(lng!!)}"
    }

    fun formatPreview(lat: Double?, lng: Double?): String {
        if (!isValidCoordinatePair(lat, lng)) return ""
        return "${formatCoord(lat!!)}, ${formatCoord(lng!!)} ✓"
    }

    fun formatGeoUri(lat: Double, lng: Double, label: String = "Bus Stop"): String {
        val cleanLat = formatCoord(lat)
        val cleanLng = formatCoord(lng)
        val cleanLabel = label.trim().ifBlank { "Bus Stop" }.take(60)
        val encodedLabel = percentEncode(cleanLabel)
        return "geo:$cleanLat,$cleanLng?q=$cleanLat,$cleanLng($encodedLabel)"
    }

    private fun extractFromLinkOrGeo(input: String): Pair<Double, Double>? {
        MAPS_QUERY_REGEX.find(input)?.let { m ->
            parseMatch(m)?.let { return it }
        }
        MAPS_AT_REGEX.find(input)?.let { m ->
            parseMatch(m)?.let { return it }
        }
        COORD_PAIR_REGEX.find(input)?.let { m ->
            parseMatch(m)?.let { return it }
        }
        return null
    }

    private fun parseMatch(match: MatchResult?): Pair<Double, Double>? {
        if (match == null || match.groupValues.size < 3) return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        return lat to lng
    }

    private fun normalizeDigits(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch in '\u0966'..'\u096F') {
                sb.append(('0'.code + (ch.code - '\u0966'.code)).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun formatCoord(value: Double): String {
        val raw = String.format(Locale.US, "%.6f", value)
        val trimmed = raw.trimEnd('0').trimEnd('.')
        return if (trimmed == "-0") "0" else trimmed
    }

    private fun percentEncode(value: String): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'a'.code..'z'.code) ||
                (c in 'A'.code..'Z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code
            if (isUnreserved) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                val hi = (c ushr 4) and 0x0F
                val lo = c and 0x0F
                sb.append("0123456789ABCDEF"[hi])
                sb.append("0123456789ABCDEF"[lo])
            }
        }
        return sb.toString()
    }
}
