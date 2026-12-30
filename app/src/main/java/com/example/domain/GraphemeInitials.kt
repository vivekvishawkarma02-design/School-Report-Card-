package com.example.domain

import java.util.Locale

private fun isIndicOrCombiningMark(codePoint: Int): Boolean {
    return when (Character.getType(codePoint).toByte()) {
        Character.NON_SPACING_MARK,
        Character.COMBINING_SPACING_MARK,
        Character.ENCLOSING_MARK -> true
        else -> codePoint == 0x200D || codePoint == 0x200C // ZWJ / ZWNJ
    }
}

/**
 * Splits [word] into up to [maxCount] grapheme clusters deterministically across all JVM
 * and Android versions so Indic vowel matras (Mn/Mc/Me, including Bengali/Gujarati/Devanagari)
 * always stay attached to their base consonant.
 */
fun extractGraphemeClusters(word: String, maxCount: Int): List<String> {
    if (word.isEmpty() || maxCount <= 0) return emptyList()
    val clusters = mutableListOf<String>()
    var i = 0
    val len = word.length
    while (i < len && clusters.size < maxCount) {
        val start = i
        var cp = word.codePointAt(i)
        i += Character.charCount(cp)
        // Skip standalone whitespace between clusters
        if (Character.isWhitespace(cp)) continue
        while (i < len) {
            val nextCp = word.codePointAt(i)
            if (isIndicOrCombiningMark(nextCp)) {
                i += Character.charCount(nextCp)
                cp = nextCp
            } else {
                break
            }
        }
        clusters.add(word.substring(start, i))
    }
    return clusters
}

/**
 * Computes crisp grapheme-safe 1–2 cluster initials from [name] for avatar/logo monograms.
 */
fun computeMonogramInitials(
    name: String,
    fallback: String = "SC",
    singleWordMaxClusters: Int = 2
): String {
    val parts = name
        .trim()
        .split(Regex("[\\s.,/-]+"))
        .filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> fallback
        parts.size == 1 -> extractGraphemeClusters(parts[0], singleWordMaxClusters)
            .joinToString("")
            .uppercase(Locale.ROOT)
            .ifBlank { fallback }
        else -> {
            val first = extractGraphemeClusters(parts[0], 1).firstOrNull().orEmpty()
            val second = extractGraphemeClusters(parts[1], 1).firstOrNull().orEmpty()
            "$first$second".uppercase(Locale.ROOT).ifBlank { fallback }
        }
    }
}
