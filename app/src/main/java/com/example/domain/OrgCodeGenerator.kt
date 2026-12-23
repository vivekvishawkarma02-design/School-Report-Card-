package com.example.domain

import java.security.SecureRandom
import java.util.Locale

sealed interface OrgCodeReservationResult {
    data class Available(
        val storageId: String,
        val displayCode: String,
        val attempts: Int
    ) : OrgCodeReservationResult

    data object Exhausted : OrgCodeReservationResult
    data class Error(val cause: Throwable) : OrgCodeReservationResult
}

/**
 * Pure-Kotlin generator and formatter for system-generated 8-character organisation codes.
 *
 * Format (new-style):
 * - Total length: exactly 8 characters.
 * - Prefix: 1 or 2 uppercase letters from A–Z excluding I and O (`[A-HJ-NP-Z]`, 24 letters).
 * - Suffix: remaining 7 or 6 digits (`[0-9]`).
 * - Total keyspace: (24 * 10^7) + (24^2 * 10^6) = 240,000,000 + 576,000,000 = 816,000,000.
 *
 * Prefix length is chosen proportionally (240 / 816 for 1 letter, 576 / 816 for 2 letters)
 * so every code in the 816,000,000 space has strictly equal probability (~29.60 bits entropy).
 *
 * Storage vs Display:
 * - Firestore `orgCodes/{id}` and `organisations/{O}.code` store lowercase ([storageId]) to
 *   satisfy the existing `n2(a)` security rule without changing `firestore.rules`.
 * - New-style codes are displayed and shared in UPPERCASE plain 8 chars (no hyphen).
 * - Legacy codes (e.g. 28-char lowercase email-derived codes) are preserved as-is by [displayCode].
 */
object OrgCodeGenerator {
    const val CODE_LENGTH: Int = 8
    const val LETTERS: String = "ABCDEFGHJKLMNPQRSTUVWXYZ" // 24 letters (A-Z excluding I, O)
    const val DIGITS: String = "0123456789"
    const val DEFAULT_MAX_RESERVATION_ATTEMPTS: Int = 5

    // Keyspace counts used for uniform proportional sampling across 1-letter and 2-letter codes.
    private const val ONE_LETTER_COUNT: Int = 24 * 10_000_000       // 240,000,000
    private const val TWO_LETTER_COUNT: Int = 24 * 24 * 1_000_000   // 576,000,000
    private const val TOTAL_SPACE: Int = ONE_LETTER_COUNT + TWO_LETTER_COUNT // 816,000,000

    private val NEW_STYLE_REGEX = Regex(
        pattern = "^(?:[A-HJ-NP-Z][0-9]{7}|[A-HJ-NP-Z]{2}[0-9]{6})$",
        option = RegexOption.IGNORE_CASE
    )

    private val secureRandom = SecureRandom()

    /** Generates a new 8-character UPPERCASE organisation code (e.g. `AB123456` or `K1234567`). */
    fun generateOrgCode(): String {
        val letterCount = if (secureRandom.nextInt(TOTAL_SPACE) < ONE_LETTER_COUNT) 1 else 2
        return buildCode(letterCount) { bound -> secureRandom.nextInt(bound) }
    }

    /** Internal deterministic hook for tests; produces an 8-character UPPERCASE code. */
    internal fun buildCode(letterCount: Int, nextInt: (Int) -> Int): String {
        require(letterCount == 1 || letterCount == 2) {
            "letterCount must be 1 or 2, got $letterCount"
        }
        val sb = StringBuilder(CODE_LENGTH)
        repeat(letterCount) {
            sb.append(LETTERS[nextInt(LETTERS.length)])
        }
        repeat(CODE_LENGTH - letterCount) {
            sb.append(DIGITS[nextInt(DIGITS.length)])
        }
        return sb.toString()
    }

    /** Returns true if [raw] (ignoring surrounding whitespace and case) matches the new 8-char format. */
    fun isNewStyleOrgCode(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.length == CODE_LENGTH && NEW_STYLE_REGEX.matches(trimmed)
    }

    /** Returns the lowercase Firestore document ID / `organisations.code` form. */
    fun storageId(raw: String): String = raw.trim().lowercase(Locale.US)

    /**
     * Returns the user-facing code string:
     * - New-style 8-char codes -> UPPERCASE plain 8 chars (e.g. `AB123456`, `K1234567`).
     * - Legacy codes -> trimmed as-is (preserves lowercase legacy IDs unchanged).
     */
    fun displayCode(raw: String): String {
        val trimmed = raw.trim()
        return if (isNewStyleOrgCode(trimmed)) trimmed.uppercase(Locale.US) else trimmed
    }

    /**
     * Attempts up to [maxAttempts] times to generate a code that is not yet reserved.
     *
     * Reuses the caller-provided [isAvailable] check (a single `orgCodes/{id}.get()` in prod)
     * without introducing any new Firestore call sites.
     */
    suspend fun generateAvailableCode(
        maxAttempts: Int = DEFAULT_MAX_RESERVATION_ATTEMPTS,
        generator: () -> String = ::generateOrgCode,
        isAvailable: suspend (storageId: String) -> Result<Boolean>
    ): OrgCodeReservationResult {
        require(maxAttempts >= 1) { "maxAttempts must be >= 1" }
        repeat(maxAttempts) { index ->
            val candidateDisplay = generator()
            val candidateId = storageId(candidateDisplay)
            val checkResult = isAvailable(candidateId)
            val available = checkResult.getOrElse { err ->
                return OrgCodeReservationResult.Error(err)
            }
            if (available) {
                return OrgCodeReservationResult.Available(
                    storageId = candidateId,
                    displayCode = displayCode(candidateDisplay),
                    attempts = index + 1
                )
            }
        }
        return OrgCodeReservationResult.Exhausted
    }
}
