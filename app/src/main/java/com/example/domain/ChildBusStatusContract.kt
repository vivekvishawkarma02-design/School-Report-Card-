package com.example.domain

import java.util.Locale

/**
 * Result of parsing a `childBusStatus` Firestore document ID.
 * Supports both v1 legacy `{childKey}_{yyyyMMdd}` and v1.1 `{childKey}_{yyyyMMdd}_{M|E}`.
 */
data class ParsedChildBusStatusId(
    val childKey: String,
    val compactDate: String,
    val isoDate: String,
    val shift: String?
)

/**
 * TASK D7a — Canonical contract helper for `organisations/{orgId}/childBusStatus/{docId}` (v1.1).
 *
 * Key rules shared across Transport App, Parent App, and Main App:
 * - Legacy v1 ID: `{childKey}_{yyyyMMdd}` (reads/writes accepted during transition window).
 * - v1.1 shift-aware ID: `{childKey}_{yyyyMMdd}_{M|E}` (`M` -> `MORNING`, `E` -> `EVENING`).
 * - `driverUid` stores the UID of the linked `DRIVER` or `HELPER` who initially created the doc
 *   ("marked by") and stays immutable across updates, while any linked active crew member on the
 *   same `ACTIVE` bus may update status/timestamps/stopOrder (`c8` 7-key allow-list).
 */
object ChildBusStatusContract {
    const val SCHEMA_VERSION: Int = 1

    const val SHIFT_MORNING: String = BusSummaryContract.SHIFT_MORNING
    const val SHIFT_EVENING: String = BusSummaryContract.SHIFT_EVENING
    const val SUFFIX_MORNING: String = "M"
    const val SUFFIX_EVENING: String = "E"

    const val STATUS_BOARDED: String = "BOARDED"
    const val STATUS_DROPPED: String = "DROPPED"
    const val STATUS_ABSENT: String = "ABSENT"
    const val STATUS_NOT_BOARDED: String = "NOT_BOARDED"

    const val MAX_BOARDED_ABSENT_NOT_BOARDED_TTL_DAYS: Long = 10L
    const val RECOMMENDED_TTL_DAYS: Long = 8L

    val VALID_SHIFTS: Set<String> = setOf(SHIFT_MORNING, SHIFT_EVENING)
    val VALID_STATUSES: Set<String> = setOf(
        STATUS_BOARDED,
        STATUS_DROPPED,
        STATUS_ABSENT,
        STATUS_NOT_BOARDED
    )
    val CREATE_INITIAL_STATUSES: Set<String> = setOf(
        STATUS_BOARDED,
        STATUS_ABSENT,
        STATUS_NOT_BOARDED
    )
    val MUTABLE_UPDATE_KEYS: Set<String> = setOf(
        "status",
        "boardedAtMs",
        "boardedStopOrder",
        "droppedAtMs",
        "droppedStopOrder",
        "updatedAtMs",
        "serverTime"
    )

    private val COMPACT_DATE_REGEX = Regex("""^\d{8}$""")
    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val LEGACY_DOC_REGEX = Regex("""^(.+)_(\d{8})$""")
    private val SHIFTED_DOC_REGEX = Regex("""^(.+)_(\d{8})_([ME])$""")

    fun shiftSuffix(shift: String): String = when (shift.trim().uppercase(Locale.US)) {
        SHIFT_MORNING -> SUFFIX_MORNING
        SHIFT_EVENING -> SUFFIX_EVENING
        else -> throw IllegalArgumentException("Unsupported childBusStatus shift: $shift")
    }

    fun shiftFromSuffix(suffix: String): String? = when (suffix.trim().uppercase(Locale.US)) {
        SUFFIX_MORNING -> SHIFT_MORNING
        SUFFIX_EVENING -> SHIFT_EVENING
        else -> null
    }

    fun toCompactDate(dateInput: String): String {
        val trimmed = dateInput.trim()
        return when {
            ISO_DATE_REGEX.matches(trimmed) -> trimmed.replace("-", "")
            COMPACT_DATE_REGEX.matches(trimmed) -> trimmed
            else -> throw IllegalArgumentException("Expected yyyy-MM-dd or yyyyMMdd date, got: $dateInput")
        }
    }

    fun buildLegacyDocId(childKey: String, dateInput: String): String {
        val cleanKey = childKey.trim()
        require(cleanKey.isNotEmpty() && cleanKey.length <= BusSummaryContract.MAX_CHILD_KEY_CHARS) {
            "Invalid childKey length: ${cleanKey.length}"
        }
        return "${cleanKey}_${toCompactDate(dateInput)}"
    }

    fun buildShiftDocId(childKey: String, dateInput: String, shift: String): String {
        val cleanKey = childKey.trim()
        require(cleanKey.isNotEmpty() && cleanKey.length <= BusSummaryContract.MAX_CHILD_KEY_CHARS) {
            "Invalid childKey length: ${cleanKey.length}"
        }
        return "${cleanKey}_${toCompactDate(dateInput)}_${shiftSuffix(shift)}"
    }

    fun parseDocId(docId: String): ParsedChildBusStatusId? {
        val trimmed = docId.trim()
        val shifted = SHIFTED_DOC_REGEX.matchEntire(trimmed)
        if (shifted != null) {
            val childKey = shifted.groupValues[1]
            val compact = shifted.groupValues[2]
            val suffix = shifted.groupValues[3]
            val shift = shiftFromSuffix(suffix) ?: return null
            return ParsedChildBusStatusId(
                childKey = childKey,
                compactDate = compact,
                isoDate = formatIsoFromCompact(compact),
                shift = shift
            )
        }
        val legacy = LEGACY_DOC_REGEX.matchEntire(trimmed) ?: return null
        val compact = legacy.groupValues[2]
        return ParsedChildBusStatusId(
            childKey = legacy.groupValues[1],
            compactDate = compact,
            isoDate = formatIsoFromCompact(compact),
            shift = null
        )
    }

    /**
     * Mirrors `K4(pv, nx)` in `firestore.rules`.
     */
    fun isAllowedTransition(previousStatus: String, nextStatus: String): Boolean {
        val prev = previousStatus.trim().uppercase(Locale.US)
        val next = nextStatus.trim().uppercase(Locale.US)
        if (prev !in VALID_STATUSES || next !in VALID_STATUSES) return false
        return when {
            prev == next -> true
            prev == STATUS_NOT_BOARDED || prev == STATUS_ABSENT ->
                next in setOf(STATUS_BOARDED, STATUS_ABSENT, STATUS_NOT_BOARDED)
            prev == STATUS_BOARDED ->
                next in setOf(STATUS_DROPPED, STATUS_ABSENT, STATUS_NOT_BOARDED)
            prev == STATUS_DROPPED -> next == STATUS_BOARDED
            else -> false
        }
    }

    private fun formatIsoFromCompact(compact: String): String =
        "${compact.substring(0, 4)}-${compact.substring(4, 6)}-${compact.substring(6, 8)}"
}
