package com.example.domain

import java.text.BreakIterator
import java.util.Locale

/**
 * Splits [word] into up to [maxCount] Unicode grapheme clusters so Indic scripts
 * (Devanagari, Bengali, Gujarati, Tamil, Telugu, etc.) never lose vowel matras or combining marks.
 */
fun extractGraphemeClusters(word: String, maxCount: Int): List<String> {
    if (word.isEmpty() || maxCount <= 0) return emptyList()
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(word)
    val clusters = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE && clusters.size < maxCount) {
        val cluster = word.substring(start, end)
        if (cluster.isNotBlank()) clusters.add(cluster)
        start = end
        end = iterator.next()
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
