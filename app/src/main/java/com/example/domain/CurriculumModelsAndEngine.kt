package com.example.domain

import com.example.data.cloud.StableDocId
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

// =============================================================================
// TASK M4 — UNIVERSAL CURRICULUM / SYLLABUS TRACKER
// Pure Kotlin domain models, progress engine, CSV importer, copy/template
// engine, and access evaluator. Zero Android/Compose imports.
// Zero hardcoded board/medium/syllabus data. Zero personal student data.
// =============================================================================

object CurriculumLimits {
    const val MAX_CHAPTERS_PER_PLAN = 60
    const val MAX_TOPICS_PER_CHAPTER = 20
    const val MAX_CHAPTER_TITLE_LENGTH = 160
    const val MAX_TOPIC_LENGTH = 120
    const val MAX_TEACHER_NOTE_LENGTH = 200
    const val MAX_TEMPLATE_NAME_LENGTH = 120
    const val MAX_TEMPLATE_DESC_LENGTH = 300
    const val MAX_PLANNED_PERIODS = 500
    const val DEFAULT_SLIGHTLY_BEHIND_PCT = 10
    const val DEFAULT_BEHIND_PCT = 25
    const val MIN_SLIGHTLY_BEHIND_PCT = 1
    const val MAX_SLIGHTLY_BEHIND_PCT = 80
    const val MAX_BEHIND_PCT = 95
}

enum class ChapterStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    NOT_STARTED("NOT_STARTED", "Not started", "शुरू नहीं"),
    IN_PROGRESS("IN_PROGRESS", "In progress", "जारी"),
    COMPLETED("COMPLETED", "Completed", "पूर्ण");

    companion object {
        fun fromWire(raw: String?): ChapterStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NOT_STARTED
    }
}

enum class CurriculumPaceStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ON_TRACK("ON_TRACK", "On track", "समय पर"),
    SLIGHTLY_BEHIND("SLIGHTLY_BEHIND", "Slightly behind", "थोड़ा पीछे"),
    BEHIND("BEHIND", "Behind", "पीछे"),
    NO_PLAN("NO_PLAN", "No chapters", "कोई अध्याय नहीं")
}

data class CurriculumChapter(
    val id: String,
    val order: Int,
    val title: String,
    val topics: List<String> = emptyList(),
    val plannedStartDate: String = "",
    val plannedEndDate: String = "",
    val plannedPeriods: Int = 0,
    val status: ChapterStatus = ChapterStatus.NOT_STARTED,
    val actualCompletedDate: String = "",
    val completedByUid: String = "",
    val teacherNote: String = ""
) {
    fun normalized(fallbackOrder: Int = order): CurriculumChapter = copy(
        id = id.trim().ifBlank { "ch_$fallbackOrder" }.take(64),
        order = if (order >= 1) order else fallbackOrder.coerceAtLeast(1),
        title = title.trim().take(CurriculumLimits.MAX_CHAPTER_TITLE_LENGTH),
        topics = topics
            .map { it.trim().take(CurriculumLimits.MAX_TOPIC_LENGTH) }
            .filter { it.isNotEmpty() }
            .take(CurriculumLimits.MAX_TOPICS_PER_CHAPTER),
        plannedStartDate = plannedStartDate.trim().take(10),
        plannedEndDate = plannedEndDate.trim().take(10),
        plannedPeriods = plannedPeriods.coerceIn(0, CurriculumLimits.MAX_PLANNED_PERIODS),
        actualCompletedDate = if (status == ChapterStatus.COMPLETED) actualCompletedDate.trim().take(10) else "",
        completedByUid = if (status == ChapterStatus.COMPLETED) completedByUid.trim().take(128) else "",
        teacherNote = teacherNote.trim().take(CurriculumLimits.MAX_TEACHER_NOTE_LENGTH)
    )

    fun toStructureFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id.trim().take(64),
        "order" to order.coerceAtLeast(1).toLong(),
        "title" to title.trim().take(CurriculumLimits.MAX_CHAPTER_TITLE_LENGTH),
        "topics" to topics.map { it.trim().take(CurriculumLimits.MAX_TOPIC_LENGTH) }
            .filter { it.isNotEmpty() }
            .take(CurriculumLimits.MAX_TOPICS_PER_CHAPTER),
        "plannedStartDate" to plannedStartDate.trim().take(10),
        "plannedEndDate" to plannedEndDate.trim().take(10),
        "plannedPeriods" to plannedPeriods.coerceIn(0, CurriculumLimits.MAX_PLANNED_PERIODS).toLong()
    )

    fun toProgressFirestoreMap(): Map<String, Any> = mapOf(
        "status" to status.wireValue,
        "actualCompletedDate" to if (status == ChapterStatus.COMPLETED) actualCompletedDate.trim().take(10) else "",
        "completedByUid" to if (status == ChapterStatus.COMPLETED) completedByUid.trim().take(128) else "",
        "teacherNote" to teacherNote.trim().take(CurriculumLimits.MAX_TEACHER_NOTE_LENGTH)
    )

    companion object {
        fun fromMaps(
            rawStructure: Map<*, *>,
            rawProgress: Map<*, *>?,
            fallbackOrder: Int
        ): CurriculumChapter? {
            val title = (rawStructure["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            val id = (rawStructure["id"] as? String)?.trim().orEmpty().ifBlank { "ch_$fallbackOrder" }
            val order = (rawStructure["order"] as? Number)?.toInt()?.takeIf { it >= 1 } ?: fallbackOrder
            val topics = (rawStructure["topics"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.take(CurriculumLimits.MAX_TOPICS_PER_CHAPTER)
                .orEmpty()
            val pStart = (rawStructure["plannedStartDate"] as? String)?.trim().orEmpty().take(10)
            val pEnd = (rawStructure["plannedEndDate"] as? String)?.trim().orEmpty().take(10)
            val periods = ((rawStructure["plannedPeriods"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, CurriculumLimits.MAX_PLANNED_PERIODS)

            val prog = rawProgress ?: rawStructure
            val status = ChapterStatus.fromWire(prog["status"] as? String)
            val actualDate = if (status == ChapterStatus.COMPLETED) {
                (prog["actualCompletedDate"] as? String)?.trim().orEmpty().take(10)
            } else ""
            val completedBy = if (status == ChapterStatus.COMPLETED) {
                (prog["completedByUid"] as? String)?.trim().orEmpty().take(128)
            } else ""
            val note = (prog["teacherNote"] as? String)?.trim().orEmpty()
                .take(CurriculumLimits.MAX_TEACHER_NOTE_LENGTH)

            return CurriculumChapter(
                id = id.take(64),
                order = order,
                title = title.take(CurriculumLimits.MAX_CHAPTER_TITLE_LENGTH),
                topics = topics,
                plannedStartDate = pStart,
                plannedEndDate = pEnd,
                plannedPeriods = periods,
                status = status,
                actualCompletedDate = actualDate,
                completedByUid = completedBy,
                teacherNote = note
            )
        }
    }
}

/**
 * One Firestore document per (schoolId, session, className, subjectName).
 * Separates manager-controlled `chapters` structure from teacher-updatable `progressByChapterId`
 * inside the SAME document so Firestore Rules can enforce progress-only updates for teachers
 * cleanly while keeping read cost at 1 read per class-subject plan.
 */
data class CurriculumPlanRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val className: String,
    val subjectName: String,
    val chapters: List<CurriculumChapter> = emptyList(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(
        actorUid: String,
        actorName: String,
        clientEditedAtMs: Long,
        updatedAtValue: Any,
        createdAtValue: Any? = null
    ): Map<String, Any> {
        val cleanChapters = chapters
            .take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)
            .mapIndexed { index, ch -> ch.normalized(index + 1).copy(order = index + 1) }
        val progressMap = linkedMapOf<String, Any>()
        cleanChapters.forEach { ch ->
            if (ch.status != ChapterStatus.NOT_STARTED || ch.teacherNote.isNotBlank()) {
                progressMap[ch.id] = ch.toProgressFirestoreMap()
            }
        }
        val out = linkedMapOf<String, Any>(
            "schoolId" to schoolId.trim().take(128),
            "session" to session.trim().take(30),
            "className" to className.trim().take(40),
            "subjectName" to subjectName.trim().take(80),
            "chapters" to cleanChapters.map { it.toStructureFirestoreMap() },
            "progressByChapterId" to progressMap,
            "updatedByUid" to actorUid.trim().take(128),
            "updatedByName" to actorName.trim().ifBlank { "Member" }.take(120),
            "clientEditedAtMs" to clientEditedAtMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
        if (createdAtValue != null) {
            out["createdAt"] = createdAtValue
        }
        return out
    }

    fun toProgressOnlyUpdateMap(
        actorUid: String,
        actorName: String,
        clientEditedAtMs: Long,
        updatedAtValue: Any
    ): Map<String, Any> {
        val progressMap = linkedMapOf<String, Any>()
        chapters.take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN).forEach { ch ->
            val norm = ch.normalized()
            if (norm.status != ChapterStatus.NOT_STARTED || norm.teacherNote.isNotBlank()) {
                progressMap[norm.id] = norm.toProgressFirestoreMap()
            }
        }
        return mapOf(
            "progressByChapterId" to progressMap,
            "updatedByUid" to actorUid.trim().take(128),
            "updatedByName" to actorName.trim().ifBlank { "Teacher" }.take(120),
            "clientEditedAtMs" to clientEditedAtMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
    }

    companion object {
        fun makeDocId(
            schoolId: String,
            session: String,
            className: String,
            subjectName: String
        ): String {
            val s1 = StableDocId.sanitizeSegment(schoolId)
            val s2 = StableDocId.sanitizeSegment(session)
            val s3 = StableDocId.sanitizeSegment(className)
            val s4 = StableDocId.sanitizeSegment(subjectName)
            val raw = "curr_${s1}_${s2}_${s3}_${s4}"
            return if (raw.length <= 120) raw else {
                val key = "$schoolId|$session|$className|$subjectName"
                var h = -3750763034362895579L
                for (ch in key) {
                    h = (h xor ch.code.toLong()) * 1099511628211L
                }
                val hash = h.toULong().toString(16)
                "curr_${s1.take(24)}_${s2.take(16)}_${s3.take(16)}_${s4.take(20)}_$hash".take(120)
            }
        }

        fun fromMap(
            docId: String,
            data: Map<String, Any>?,
            hasPendingWrites: Boolean = false
        ): CurriculumPlanRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val session = (data["session"] as? String)?.trim().orEmpty()
            val className = (data["className"] as? String)?.trim().orEmpty()
            val subjectName = (data["subjectName"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || session.isEmpty() || className.isEmpty() || subjectName.isEmpty()) {
                return null
            }
            val progressById = (data["progressByChapterId"] as? Map<*, *>).orEmpty()
            val rawChapters = (data["chapters"] as? List<*>).orEmpty()
            val chapters = rawChapters.mapIndexedNotNull { idx, entry ->
                val map = entry as? Map<*, *> ?: return@mapIndexedNotNull null
                val chId = (map["id"] as? String)?.trim().orEmpty().ifBlank { "ch_${idx + 1}" }
                val prog = progressById[chId] as? Map<*, *>
                CurriculumChapter.fromMaps(map, prog, idx + 1)
            }.sortedBy { it.order }.take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)

            return CurriculumPlanRecord(
                id = docId,
                schoolId = schoolId,
                session = session,
                className = className,
                subjectName = subjectName,
                chapters = chapters,
                updatedByUid = (data["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (data["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class CurriculumTemplateRecord(
    val id: String,
    val schoolId: String,
    val name: String,
    val subjectName: String = "",
    val description: String = "",
    val chapters: List<CurriculumChapter> = emptyList(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(
        actorUid: String,
        actorName: String,
        clientEditedAtMs: Long,
        updatedAtValue: Any,
        createdAtValue: Any? = null
    ): Map<String, Any> {
        val cleanChapters = chapters
            .take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)
            .mapIndexed { index, ch ->
                ch.copy(
                    order = index + 1,
                    status = ChapterStatus.NOT_STARTED,
                    actualCompletedDate = "",
                    completedByUid = "",
                    teacherNote = ""
                ).normalized(index + 1)
            }
        val out = linkedMapOf<String, Any>(
            "schoolId" to schoolId.trim().take(128),
            "name" to name.trim().take(CurriculumLimits.MAX_TEMPLATE_NAME_LENGTH),
            "subjectName" to subjectName.trim().take(80),
            "description" to description.trim().take(CurriculumLimits.MAX_TEMPLATE_DESC_LENGTH),
            "chapters" to cleanChapters.map { it.toStructureFirestoreMap() },
            "updatedByUid" to actorUid.trim().take(128),
            "updatedByName" to actorName.trim().ifBlank { "Admin" }.take(120),
            "clientEditedAtMs" to clientEditedAtMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
        if (createdAtValue != null) {
            out["createdAt"] = createdAtValue
        }
        return out
    }

    companion object {
        fun makeDocId(schoolId: String, name: String, nowMs: Long = System.currentTimeMillis()): String {
            val s1 = StableDocId.sanitizeSegment(schoolId).take(32)
            val s2 = StableDocId.sanitizeSegment(name).take(40)
            return "ctpl_${s1}_${s2}_${nowMs % 1_000_000L}".take(120)
        }

        fun fromMap(
            docId: String,
            data: Map<String, Any>?,
            hasPendingWrites: Boolean = false
        ): CurriculumTemplateRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val name = (data["name"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || name.isEmpty()) return null
            val rawChapters = (data["chapters"] as? List<*>).orEmpty()
            val chapters = rawChapters.mapIndexedNotNull { idx, entry ->
                val map = entry as? Map<*, *> ?: return@mapIndexedNotNull null
                CurriculumChapter.fromMaps(map, null, idx + 1)
            }.sortedBy { it.order }.take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)

            return CurriculumTemplateRecord(
                id = docId,
                schoolId = schoolId,
                name = name,
                subjectName = (data["subjectName"] as? String)?.trim().orEmpty(),
                description = (data["description"] as? String)?.trim().orEmpty(),
                chapters = chapters,
                updatedByUid = (data["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (data["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class CurriculumThresholdSettings(
    val schoolId: String,
    val slightlyBehindPct: Int = CurriculumLimits.DEFAULT_SLIGHTLY_BEHIND_PCT,
    val behindPct: Int = CurriculumLimits.DEFAULT_BEHIND_PCT,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L
) {
    fun sanitized(): CurriculumThresholdSettings {
        val slight = slightlyBehindPct.coerceIn(
            CurriculumLimits.MIN_SLIGHTLY_BEHIND_PCT,
            CurriculumLimits.MAX_SLIGHTLY_BEHIND_PCT
        )
        val behind = behindPct.coerceIn(
            (slight + 1).coerceAtMost(CurriculumLimits.MAX_BEHIND_PCT),
            CurriculumLimits.MAX_BEHIND_PCT
        )
        return copy(slightlyBehindPct = slight, behindPct = behind)
    }

    fun toFirestoreMap(
        actorUid: String,
        actorName: String,
        clientEditedAtMs: Long,
        updatedAtValue: Any
    ): Map<String, Any> {
        val clean = sanitized()
        return mapOf(
            "schoolId" to clean.schoolId.trim().take(128),
            "slightlyBehindPct" to clean.slightlyBehindPct.toLong(),
            "behindPct" to clean.behindPct.toLong(),
            "updatedByUid" to actorUid.trim().take(128),
            "updatedByName" to actorName.trim().ifBlank { "Admin" }.take(120),
            "clientEditedAtMs" to clientEditedAtMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
    }

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?): CurriculumThresholdSettings {
            if (data == null) return CurriculumThresholdSettings(schoolId = docId)
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty().ifBlank { docId }
            val slight = (data["slightlyBehindPct"] as? Number)?.toInt()
                ?: CurriculumLimits.DEFAULT_SLIGHTLY_BEHIND_PCT
            val behind = (data["behindPct"] as? Number)?.toInt()
                ?: CurriculumLimits.DEFAULT_BEHIND_PCT
            return CurriculumThresholdSettings(
                schoolId = schoolId,
                slightlyBehindPct = slight,
                behindPct = behind,
                updatedByUid = (data["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (data["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L
            ).sanitized()
        }
    }
}

// =============================================================================
// PURE IST DATE MATH (Asia/Kolkata, injectable clock, zero timezone drift)
// =============================================================================

object CurriculumDateMath {
    private val IST_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val ISO_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    fun todayIstIso(nowMs: Long = System.currentTimeMillis()): String {
        val cal = GregorianCalendar(IST_TZ).apply { timeInMillis = nowMs }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return formatIso(y, m, d)
    }

    fun formatIso(year: Int, month: Int, day: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun isValidIsoDate(raw: String): Boolean = parseIsoToEpochDay(raw) != null

    /**
     * Parses strict `YYYY-MM-DD` to days since 1970-01-01 (proleptic Gregorian civil calendar).
     * Rejects impossible calendar dates like `2026-02-30` or `2026-13-01`.
     */
    fun parseIsoToEpochDay(raw: String): Long? {
        val m = ISO_REGEX.matchEntire(raw.trim()) ?: return null
        val year = m.groupValues[1].toIntOrNull() ?: return null
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val day = m.groupValues[3].toIntOrNull() ?: return null
        if (year < 1900 || year > 2199 || month !in 1..12) return null
        val maxDay = daysInMonth(year, month)
        if (day !in 1..maxDay) return null
        return civilToEpochDay(year, month, day)
    }

    fun epochDayToIso(epochDay: Long): String {
        val z = epochDay + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + (if (mp < 10L) 3L else -9L)
        val finalYear = y + (if (m <= 2L) 1L else 0L)
        return formatIso(finalYear.toInt(), m.toInt(), d.toInt())
    }

    /**
     * Shifts an ISO date by [yearsDelta] years and [daysDelta] days.
     * Clamps leap day Feb 29 -> Feb 28 when shifting into a non-leap year.
     * Returns `""` if input is blank or invalid.
     */
    fun shiftIsoDate(iso: String, yearsDelta: Int = 0, daysDelta: Int = 0): String {
        val trimmed = iso.trim()
        if (trimmed.isEmpty()) return ""
        val m = ISO_REGEX.matchEntire(trimmed) ?: return ""
        val origY = m.groupValues[1].toIntOrNull() ?: return ""
        val origM = m.groupValues[2].toIntOrNull() ?: return ""
        val origD = m.groupValues[3].toIntOrNull() ?: return ""
        if (origM !in 1..12 || origD !in 1..daysInMonth(origY, origM)) return ""
        val targetY = (origY + yearsDelta).coerceIn(1900, 2199)
        val clampedD = origD.coerceAtMost(daysInMonth(targetY, origM))
        val shiftedEpochDay = civilToEpochDay(targetY, origM, clampedD) + daysDelta.toLong()
        return epochDayToIso(shiftedEpochDay)
    }

    /**
     * Returns `(mondayIso, sundayIso)` for the ISO week containing [todayIso].
     */
    fun weekBoundsMonToSun(todayIso: String): Pair<String, String>? {
        val day = parseIsoToEpochDay(todayIso) ?: return null
        val dowMon0 = (((day + 3L) % 7L) + 7L) % 7L
        val monday = day - dowMon0
        val sunday = monday + 6L
        return epochDayToIso(monday) to epochDayToIso(sunday)
    }

    /**
     * Validates that [dateIso] is a real date and, if [session] matches `YYYY-YY` or `YYYY-YYYY`,
     * falls within `[startYear-01-01, endYear-12-31]` so teachers stay within the session window.
     */
    fun isDateWithinSession(dateIso: String, session: String): Boolean {
        val day = parseIsoToEpochDay(dateIso) ?: return false
        val sessionYears = parseSessionYearBounds(session) ?: return true
        val minDay = civilToEpochDay(sessionYears.first, 1, 1)
        val maxDay = civilToEpochDay(sessionYears.second, 12, 31)
        return day in minDay..maxDay
    }

    fun parseSessionYearBounds(session: String): Pair<Int, Int>? {
        val trimmed = session.trim()
        val mFull = Regex("^(20\\d{2})\\s*[-/]\\s*(20\\d{2})$").matchEntire(trimmed)
        if (mFull != null) {
            val y1 = mFull.groupValues[1].toInt()
            val y2 = mFull.groupValues[2].toInt()
            if (y2 >= y1) return y1 to y2
        }
        val mShort = Regex("^(20\\d{2})\\s*[-/]\\s*(\\d{2})$").matchEntire(trimmed)
        if (mShort != null) {
            val y1 = mShort.groupValues[1].toInt()
            val century = (y1 / 100) * 100
            var y2 = century + mShort.groupValues[2].toInt()
            if (y2 < y1) y2 += 100
            return y1 to y2
        }
        val mSingle = Regex("^(20\\d{2})$").matchEntire(trimmed)
        if (mSingle != null) {
            val y = mSingle.groupValues[1].toInt()
            return y to y
        }
        return null
    }

    private fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    private fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 0
    }

    private fun civilToEpochDay(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2L) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }
}

// =============================================================================
// PROGRESS, DASHBOARD, REMINDERS & EXAM-LINK ENGINE
// =============================================================================

data class CurriculumPlanProgress(
    val plan: CurriculumPlanRecord,
    val totalChapters: Int,
    val completedChapters: Int,
    val inProgressChapters: Int,
    val notStartedChapters: Int,
    val completedPercent: Int,
    val expectedPercent: Int,
    val lagPercentPoints: Int,
    val paceStatus: CurriculumPaceStatus,
    val overdueChapterCount: Int,
    val assignedTeacherIds: List<String> = emptyList(),
    val assignedTeacherNames: List<String> = emptyList()
)

data class CurriculumDashboardSummary(
    val allItems: List<CurriculumPlanProgress>,
    val mostBehindTop10: List<CurriculumPlanProgress>,
    val onTrackCount: Int,
    val slightlyBehindCount: Int,
    val behindCount: Int,
    val noPlanCount: Int,
    val averageCompletedPercent: Int,
    val averageExpectedPercent: Int
)

data class TeacherChapterReminderItem(
    val planId: String,
    val schoolId: String,
    val session: String,
    val className: String,
    val subjectName: String,
    val chapter: CurriculumChapter,
    val isOverdue: Boolean,
    val daysOverdue: Int
)

data class TeacherCurriculumReminders(
    val thisWeekChapters: List<TeacherChapterReminderItem> = emptyList(),
    val overdueChapters: List<TeacherChapterReminderItem> = emptyList()
) {
    val hasAny: Boolean get() = thisWeekChapters.isNotEmpty() || overdueChapters.isNotEmpty()
}

object CurriculumProgressEngine {

    fun expectedChapterFraction(chapter: CurriculumChapter, todayDay: Long): Double {
        val startDay = CurriculumDateMath.parseIsoToEpochDay(chapter.plannedStartDate)
        val endDay = CurriculumDateMath.parseIsoToEpochDay(chapter.plannedEndDate)
        return when {
            endDay != null -> when {
                todayDay >= endDay -> 1.0
                startDay != null && startDay <= endDay -> {
                    if (todayDay < startDay) 0.0
                    else {
                        val totalDays = (endDay - startDay + 1L).coerceAtLeast(1L)
                        val elapsedDays = (todayDay - startDay + 1L).coerceIn(0L, totalDays)
                        elapsedDays.toDouble() / totalDays.toDouble()
                    }
                }
                else -> 0.0
            }
            startDay != null -> if (todayDay >= startDay) 0.5 else 0.0
            else -> 0.0
        }
    }

    fun evaluatePlan(
        plan: CurriculumPlanRecord,
        todayIso: String = CurriculumDateMath.todayIstIso(),
        thresholds: CurriculumThresholdSettings = CurriculumThresholdSettings(plan.schoolId),
        assignedTeacherIds: List<String> = emptyList(),
        assignedTeacherNames: List<String> = emptyList()
    ): CurriculumPlanProgress {
        val cleanThresholds = thresholds.sanitized()
        val total = plan.chapters.size
        if (total == 0) {
            return CurriculumPlanProgress(
                plan = plan,
                totalChapters = 0,
                completedChapters = 0,
                inProgressChapters = 0,
                notStartedChapters = 0,
                completedPercent = 0,
                expectedPercent = 0,
                lagPercentPoints = 0,
                paceStatus = CurriculumPaceStatus.NO_PLAN,
                overdueChapterCount = 0,
                assignedTeacherIds = assignedTeacherIds,
                assignedTeacherNames = assignedTeacherNames
            )
        }

        val todayDay = CurriculumDateMath.parseIsoToEpochDay(todayIso)
            ?: CurriculumDateMath.parseIsoToEpochDay(CurriculumDateMath.todayIstIso())!!

        var completed = 0
        var inProgress = 0
        var notStarted = 0
        var expectedSum = 0.0
        var overdue = 0

        for (ch in plan.chapters) {
            when (ch.status) {
                ChapterStatus.COMPLETED -> completed++
                ChapterStatus.IN_PROGRESS -> inProgress++
                ChapterStatus.NOT_STARTED -> notStarted++
            }
            expectedSum += expectedChapterFraction(ch, todayDay)
            if (ch.status != ChapterStatus.COMPLETED) {
                val endDay = CurriculumDateMath.parseIsoToEpochDay(ch.plannedEndDate)
                if (endDay != null && endDay < todayDay) {
                    overdue++
                }
            }
        }

        val completedPct = ((completed.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        val expectedPct = ((expectedSum / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        val lag = (expectedPct - completedPct).coerceAtLeast(0)

        val pace = when {
            lag >= cleanThresholds.behindPct -> CurriculumPaceStatus.BEHIND
            lag >= cleanThresholds.slightlyBehindPct -> CurriculumPaceStatus.SLIGHTLY_BEHIND
            else -> CurriculumPaceStatus.ON_TRACK
        }

        return CurriculumPlanProgress(
            plan = plan,
            totalChapters = total,
            completedChapters = completed,
            inProgressChapters = inProgress,
            notStartedChapters = notStarted,
            completedPercent = completedPct,
            expectedPercent = expectedPct,
            lagPercentPoints = lag,
            paceStatus = pace,
            overdueChapterCount = overdue,
            assignedTeacherIds = assignedTeacherIds,
            assignedTeacherNames = assignedTeacherNames
        )
    }

    fun buildDashboardSummary(
        plans: List<CurriculumPlanRecord>,
        schoolId: String,
        session: String,
        todayIso: String = CurriculumDateMath.todayIstIso(),
        thresholds: CurriculumThresholdSettings = CurriculumThresholdSettings(schoolId),
        teachers: List<TeacherProfile> = emptyList(),
        classAssignments: List<ClassSectionAssignment> = emptyList(),
        filterClassName: String? = null,
        filterTeacherId: String? = null,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): CurriculumDashboardSummary {
        val teacherById = teachers.associateBy { it.id }

        val scopedPlans = plans.filter {
            it.schoolId == schoolId && it.session.equals(session, ignoreCase = true)
        }

        val evaluated = scopedPlans.map { plan ->
            val matchedTeacherIds = linkedSetOf<String>()
            val matchedTeacherNames = linkedSetOf<String>()
            for (ca in classAssignments) {
                if (ca.schoolId != schoolId) continue
                if (!aliasSet.classesMatch(ca.className, plan.className)) continue
                for (sa in ca.subjectAssignments) {
                    if (sa.teacherId.isNotBlank() && aliasSet.subjectsMatch(sa.subjectName, plan.subjectName)) {
                        matchedTeacherIds.add(sa.teacherId)
                        val tName = teacherById[sa.teacherId]?.name?.takeIf { it.isNotBlank() }
                        if (tName != null) matchedTeacherNames.add(tName)
                    }
                }
            }
            evaluatePlan(
                plan = plan,
                todayIso = todayIso,
                thresholds = thresholds,
                assignedTeacherIds = matchedTeacherIds.toList(),
                assignedTeacherNames = matchedTeacherNames.toList()
            )
        }.filter { row ->
            val classOk = filterClassName.isNullOrBlank() ||
                aliasSet.classesMatch(row.plan.className, filterClassName)
            val teacherOk = filterTeacherId.isNullOrBlank() ||
                filterTeacherId in row.assignedTeacherIds
            classOk && teacherOk
        }.sortedWith(
            compareBy<CurriculumPlanProgress> { it.plan.className.lowercase(Locale.US) }
                .thenBy { it.plan.subjectName.lowercase(Locale.US) }
        )

        val mostBehind = evaluated
            .filter { it.totalChapters > 0 && (it.lagPercentPoints > 0 || it.overdueChapterCount > 0) }
            .sortedWith(
                compareByDescending<CurriculumPlanProgress> { it.lagPercentPoints }
                    .thenByDescending { it.overdueChapterCount }
                    .thenBy { it.completedPercent }
                    .thenBy { it.plan.className.lowercase(Locale.US) }
                    .thenBy { it.plan.subjectName.lowercase(Locale.US) }
            )
            .take(10)

        val nonEmpty = evaluated.filter { it.totalChapters > 0 }
        val avgCompleted = if (nonEmpty.isEmpty()) 0 else nonEmpty.map { it.completedPercent }.average().roundToInt()
        val avgExpected = if (nonEmpty.isEmpty()) 0 else nonEmpty.map { it.expectedPercent }.average().roundToInt()

        return CurriculumDashboardSummary(
            allItems = evaluated,
            mostBehindTop10 = mostBehind,
            onTrackCount = evaluated.count { it.paceStatus == CurriculumPaceStatus.ON_TRACK },
            slightlyBehindCount = evaluated.count { it.paceStatus == CurriculumPaceStatus.SLIGHTLY_BEHIND },
            behindCount = evaluated.count { it.paceStatus == CurriculumPaceStatus.BEHIND },
            noPlanCount = evaluated.count { it.paceStatus == CurriculumPaceStatus.NO_PLAN },
            averageCompletedPercent = avgCompleted,
            averageExpectedPercent = avgExpected
        )
    }

    fun computeTeacherReminders(
        assignedPlans: List<CurriculumPlanRecord>,
        todayIso: String = CurriculumDateMath.todayIstIso()
    ): TeacherCurriculumReminders {
        val todayDay = CurriculumDateMath.parseIsoToEpochDay(todayIso) ?: return TeacherCurriculumReminders()
        val weekPair = CurriculumDateMath.weekBoundsMonToSun(todayIso) ?: return TeacherCurriculumReminders()
        val weekStartDay = CurriculumDateMath.parseIsoToEpochDay(weekPair.first) ?: return TeacherCurriculumReminders()
        val weekEndDay = CurriculumDateMath.parseIsoToEpochDay(weekPair.second) ?: return TeacherCurriculumReminders()

        val overdue = mutableListOf<TeacherChapterReminderItem>()
        val thisWeek = mutableListOf<TeacherChapterReminderItem>()

        for (plan in assignedPlans) {
            for (ch in plan.chapters) {
                if (ch.status == ChapterStatus.COMPLETED) continue
                val startDay = CurriculumDateMath.parseIsoToEpochDay(ch.plannedStartDate)
                val endDay = CurriculumDateMath.parseIsoToEpochDay(ch.plannedEndDate)

                if (endDay != null && endDay < todayDay) {
                    overdue.add(
                        TeacherChapterReminderItem(
                            planId = plan.id,
                            schoolId = plan.schoolId,
                            session = plan.session,
                            className = plan.className,
                            subjectName = plan.subjectName,
                            chapter = ch,
                            isOverdue = true,
                            daysOverdue = (todayDay - endDay).toInt().coerceAtLeast(1)
                        )
                    )
                } else {
                    val overlapsThisWeek = when {
                        startDay != null && endDay != null -> startDay <= weekEndDay && endDay >= weekStartDay
                        startDay != null -> startDay in weekStartDay..weekEndDay
                        endDay != null -> endDay in weekStartDay..weekEndDay
                        else -> false
                    }
                    if (overlapsThisWeek) {
                        thisWeek.add(
                            TeacherChapterReminderItem(
                                planId = plan.id,
                                schoolId = plan.schoolId,
                                session = plan.session,
                                className = plan.className,
                                subjectName = plan.subjectName,
                                chapter = ch,
                                isOverdue = false,
                                daysOverdue = 0
                            )
                        )
                    }
                }
            }
        }

        return TeacherCurriculumReminders(
            thisWeekChapters = thisWeek.sortedWith(
                compareBy<TeacherChapterReminderItem> { it.chapter.plannedStartDate.ifBlank { "9999-99-99" } }
                    .thenBy { it.className.lowercase(Locale.US) }
                    .thenBy { it.subjectName.lowercase(Locale.US) }
                    .thenBy { it.chapter.order }
            ),
            overdueChapters = overdue.sortedWith(
                compareByDescending<TeacherChapterReminderItem> { it.daysOverdue }
                    .thenBy { it.className.lowercase(Locale.US) }
                    .thenBy { it.subjectName.lowercase(Locale.US) }
                    .thenBy { it.chapter.order }
            )
        )
    }

    fun incompleteChapterCountForExam(
        plans: List<CurriculumPlanRecord>,
        schoolId: String,
        session: String,
        className: String,
        subjectName: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Int? {
        if (className.isBlank() || subjectName.isBlank()) return null
        val match = plans.firstOrNull { p ->
            p.schoolId == schoolId &&
                p.session.equals(session, ignoreCase = true) &&
                aliasSet.classesMatch(p.className, className) &&
                aliasSet.subjectsMatch(p.subjectName, subjectName)
        } ?: return null
        if (match.chapters.isEmpty()) return null
        return match.chapters.count { it.status != ChapterStatus.COMPLETED }
    }
}

// =============================================================================
// ACCESS EVALUATOR (REUSES OrgAccessEvaluator + TeacherWorkloadAccessEvaluator)
// =============================================================================

object CurriculumAccessEvaluator {

    fun canManageCurriculum(member: MemberAccessProfile?, schoolId: String): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!OrgAccessEvaluator.canAccessSchool(member, schoolId)) return false
        val m = member!!
        if (m.role == OrgRole.OWNER) return true
        if (OrgAccessEvaluator.canEditModule(m, AppModule.SETTINGS)) return true
        if (m.role == OrgRole.TEACHER) return false
        return OrgAccessEvaluator.canEditModule(m, AppModule.EXAMS) ||
            OrgAccessEvaluator.canEditModule(m, AppModule.TIMETABLE) ||
            OrgAccessEvaluator.canEditModule(m, AppModule.TEACHERS)
    }

    fun canAccessCurriculumScreen(
        member: MemberAccessProfile?,
        schoolId: String,
        hasLinkedTeacher: Boolean = false
    ): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!OrgAccessEvaluator.canAccessSchool(member, schoolId)) return false
        val m = member!!
        if (canManageCurriculum(m, schoolId)) return true
        if (m.role == OrgRole.TEACHER || hasLinkedTeacher) return true
        return OrgAccessEvaluator.canViewModule(m, AppModule.MARKS) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.EXAMS) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.TIMETABLE) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.TEACHERS) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.CLASS_DIARY) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.REPORTS)
    }

    fun isTeacherAssignedToClassSubject(
        member: MemberAccessProfile?,
        teacherScope: TeacherAccessScope?,
        schoolId: String,
        className: String,
        subjectName: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        if (!OrgAccessEvaluator.canAccessSchool(member, schoolId)) return false
        if (teacherScope != null) {
            val fromSectionTokens = teacherScope.assignedClassSectionSubjects.any { token ->
                val parts = token.split("|")
                parts.size >= 4 &&
                    parts[0] == schoolId &&
                    aliasSet.classesMatch(parts[1], className) &&
                    aliasSet.subjectsMatch(parts[3], subjectName)
            }
            if (fromSectionTokens) return true
            return teacherScope.assignedClassSubjects.any { token ->
                val parts = token.split("|")
                parts.size >= 3 &&
                    parts[0] == schoolId &&
                    aliasSet.classesMatch(parts[1], className) &&
                    aliasSet.subjectsMatch(parts[2], subjectName)
            }
        }
        val m = member!!
        if (m.assignedClassSubjects.isEmpty()) return false
        return m.assignedClassSubjects.any { token ->
            val parts = token.split("|")
            when {
                parts.size >= 4 -> parts[0] == schoolId &&
                    aliasSet.classesMatch(parts[1], className) &&
                    aliasSet.subjectsMatch(parts[3], subjectName)
                parts.size == 3 -> parts[0] == schoolId &&
                    aliasSet.classesMatch(parts[1], className) &&
                    aliasSet.subjectsMatch(parts[2], subjectName)
                else -> false
            }
        }
    }

    fun canUpdateChapterProgress(
        member: MemberAccessProfile?,
        teacherScope: TeacherAccessScope?,
        schoolId: String,
        className: String,
        subjectName: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Boolean {
        if (canManageCurriculum(member, schoolId)) return true
        if (!OrgAccessEvaluator.isActive(member)) return false
        val m = member!!
        if (m.role != OrgRole.TEACHER) return false
        return isTeacherAssignedToClassSubject(m, teacherScope, schoolId, className, subjectName, aliasSet)
    }

    fun visiblePlansForMember(
        plans: List<CurriculumPlanRecord>,
        member: MemberAccessProfile?,
        teacherScope: TeacherAccessScope?,
        schoolId: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): List<CurriculumPlanRecord> {
        if (!OrgAccessEvaluator.isActive(member)) return emptyList()
        val m = member!!
        val schoolPlans = plans.filter { it.schoolId == schoolId }
        if (m.role != OrgRole.TEACHER) return schoolPlans
        return schoolPlans.filter { plan ->
            isTeacherAssignedToClassSubject(m, teacherScope, schoolId, plan.className, plan.subjectName, aliasSet)
        }
    }
}

// =============================================================================
// COPY / DATE SHIFT & SCHOOL TEMPLATE ENGINE
// =============================================================================

object CurriculumCopyAndTemplateEngine {

    fun copyPlanWithDateShift(
        source: CurriculumPlanRecord,
        targetSchoolId: String = source.schoolId,
        targetSession: String,
        targetClassName: String,
        targetSubjectName: String,
        shiftYears: Int = 0,
        shiftDays: Int = 0
    ): CurriculumPlanRecord {
        val docId = CurriculumPlanRecord.makeDocId(
            schoolId = targetSchoolId,
            session = targetSession,
            className = targetClassName,
            subjectName = targetSubjectName
        )
        val copiedChapters = source.chapters
            .take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)
            .mapIndexed { idx, ch ->
                ch.copy(
                    id = "ch_${idx + 1}_${StableDocId.sanitizeSegment(ch.title).take(24)}".take(64),
                    order = idx + 1,
                    plannedStartDate = CurriculumDateMath.shiftIsoDate(ch.plannedStartDate, shiftYears, shiftDays),
                    plannedEndDate = CurriculumDateMath.shiftIsoDate(ch.plannedEndDate, shiftYears, shiftDays),
                    status = ChapterStatus.NOT_STARTED,
                    actualCompletedDate = "",
                    completedByUid = "",
                    teacherNote = ""
                ).normalized(idx + 1)
            }
        return CurriculumPlanRecord(
            id = docId,
            schoolId = targetSchoolId,
            session = targetSession.trim(),
            className = targetClassName.trim(),
            subjectName = targetSubjectName.trim(),
            chapters = copiedChapters
        )
    }

    fun createTemplateFromPlan(
        plan: CurriculumPlanRecord,
        templateName: String,
        description: String = "",
        keepPlannedDates: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): CurriculumTemplateRecord {
        val cleanName = templateName.trim().ifBlank { "${plan.subjectName} Template" }
            .take(CurriculumLimits.MAX_TEMPLATE_NAME_LENGTH)
        val cleanChapters = plan.chapters
            .take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)
            .mapIndexed { idx, ch ->
                ch.copy(
                    id = "tch_${idx + 1}",
                    order = idx + 1,
                    plannedStartDate = if (keepPlannedDates) ch.plannedStartDate else "",
                    plannedEndDate = if (keepPlannedDates) ch.plannedEndDate else "",
                    status = ChapterStatus.NOT_STARTED,
                    actualCompletedDate = "",
                    completedByUid = "",
                    teacherNote = ""
                ).normalized(idx + 1)
            }
        return CurriculumTemplateRecord(
            id = CurriculumTemplateRecord.makeDocId(plan.schoolId, cleanName, nowMs),
            schoolId = plan.schoolId,
            name = cleanName,
            subjectName = plan.subjectName,
            description = description.trim().take(CurriculumLimits.MAX_TEMPLATE_DESC_LENGTH),
            chapters = cleanChapters
        )
    }

    fun applyTemplateToPlan(
        template: CurriculumTemplateRecord,
        schoolId: String,
        session: String,
        className: String,
        subjectName: String,
        existingPlan: CurriculumPlanRecord? = null
    ): CurriculumPlanRecord {
        val docId = CurriculumPlanRecord.makeDocId(schoolId, session, className, subjectName)
        val existingByNormTitle = existingPlan?.chapters
            ?.associateBy { it.title.trim().lowercase(Locale.US) }
            .orEmpty()
        val chapters = template.chapters
            .take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)
            .mapIndexed { idx, ch ->
                val prev = existingByNormTitle[ch.title.trim().lowercase(Locale.US)]
                ch.copy(
                    id = prev?.id ?: "ch_${idx + 1}_${StableDocId.sanitizeSegment(ch.title).take(24)}".take(64),
                    order = idx + 1,
                    status = prev?.status ?: ChapterStatus.NOT_STARTED,
                    actualCompletedDate = prev?.actualCompletedDate.orEmpty(),
                    completedByUid = prev?.completedByUid.orEmpty(),
                    teacherNote = prev?.teacherNote.orEmpty()
                ).normalized(idx + 1)
            }
        return CurriculumPlanRecord(
            id = docId,
            schoolId = schoolId,
            session = session.trim(),
            className = className.trim(),
            subjectName = subjectName.trim(),
            chapters = chapters
        )
    }
}

// =============================================================================
// UNIVERSAL CSV IMPORT ENGINE (BOM, Hindi/UTF-8, RFC-4180 quotes, CRLF, idempotent)
// =============================================================================

data class CurriculumCsvRowError(
    val rowNumber: Int,
    val messageEn: String,
    val messageHi: String
)

data class CurriculumCsvImportResult(
    val plans: List<CurriculumPlanRecord>,
    val totalRowsParsed: Int,
    val validChapterCount: Int,
    val preservedProgressCount: Int,
    val errors: List<CurriculumCsvRowError>
) {
    val hasErrors: Boolean get() = errors.isNotEmpty()
}

object CurriculumCsvImportEngine {

    const val SAMPLE_CSV_HEADER = "class,subject,order,chapter_title,topics,planned_start,planned_end,planned_periods"

    fun parseCsv(
        rawCsv: String,
        schoolId: String,
        session: String,
        existingPlans: List<CurriculumPlanRecord> = emptyList()
    ): CurriculumCsvImportResult {
        val stripped = rawCsv.removePrefix("\uFEFF")
        val rows = parseRfc4180Rows(stripped)
        if (rows.isEmpty()) {
            return CurriculumCsvImportResult(
                plans = emptyList(),
                totalRowsParsed = 0,
                validChapterCount = 0,
                preservedProgressCount = 0,
                errors = listOf(
                    CurriculumCsvRowError(
                        rowNumber = 1,
                        messageEn = "CSV file is empty.",
                        messageHi = "CSV फ़ाइल खाली है।"
                    )
                )
            )
        }

        val headerRow = rows.first().map { normalizeHeader(it) }
        val colClass = findColumn(headerRow, "class", "classname", "class_name", "grade", "कक्षा")
        val colSubject = findColumn(headerRow, "subject", "subjectname", "subject_name", "विषय")
        val colTitle = findColumn(headerRow, "chapter_title", "chaptertitle", "chapter", "title", "unit", "unit_title", "अध्याय")
        val colOrder = findColumn(headerRow, "order", "chapter_no", "chapterno", "unit_no", "sr_no", "srno", "no", "क्रम")
        val colTopics = findColumn(headerRow, "topics", "subtopics", "sub_topics", "topic", "उपविषय")
        val colStart = findColumn(headerRow, "planned_start", "planned_start_date", "start_date", "start", "प्रारंभ_तिथि")
        val colEnd = findColumn(headerRow, "planned_end", "planned_end_date", "end_date", "end", "समाप्ति_तिथि")
        val colPeriods = findColumn(headerRow, "planned_periods", "periods", "period_count", "पीरियड")

        if (colClass < 0 || colSubject < 0 || colTitle < 0) {
            return CurriculumCsvImportResult(
                plans = emptyList(),
                totalRowsParsed = 0,
                validChapterCount = 0,
                preservedProgressCount = 0,
                errors = listOf(
                    CurriculumCsvRowError(
                        rowNumber = 1,
                        messageEn = "Missing required header columns. Required: class, subject, chapter_title.",
                        messageHi = "आवश्यक हेडर कॉलम नहीं मिले। आवश्यक: class, subject, chapter_title।"
                    )
                )
            )
        }

        data class ParsedRow(
            val rowNumber: Int,
            val className: String,
            val subjectName: String,
            val order: Int?,
            val title: String,
            val topics: List<String>,
            val startDate: String,
            val endDate: String,
            val periods: Int
        )

        val errors = mutableListOf<CurriculumCsvRowError>()
        val grouped = linkedMapOf<Pair<String, String>, MutableList<ParsedRow>>()
        var dataRowsSeen = 0

        for (i in 1 until rows.size) {
            val row = rows[i]
            val rowNumber = i + 1
            if (row.all { it.isBlank() }) continue
            dataRowsSeen++

            val cls = row.getOrNull(colClass)?.trim().orEmpty()
            val subj = row.getOrNull(colSubject)?.trim().orEmpty()
            val title = row.getOrNull(colTitle)?.trim().orEmpty()
            if (cls.isEmpty()) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: 'class' is empty.", "पंक्ति $rowNumber: 'class' खाली है।"))
                continue
            }
            if (cls.length > 40) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: 'class' exceeds 40 characters.", "पंक्ति $rowNumber: 'class' 40 अक्षरों से अधिक है।"))
                continue
            }
            if (subj.isEmpty()) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: 'subject' is empty.", "पंक्ति $rowNumber: 'subject' खाली है।"))
                continue
            }
            if (subj.length > 80) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: 'subject' exceeds 80 characters.", "पंक्ति $rowNumber: 'subject' 80 अक्षरों से अधिक है।"))
                continue
            }
            if (title.isEmpty()) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: 'chapter_title' is empty.", "पंक्ति $rowNumber: 'chapter_title' खाली है।"))
                continue
            }

            val rawOrder = if (colOrder >= 0) row.getOrNull(colOrder)?.trim().orEmpty() else ""
            val parsedOrder: Int? = if (rawOrder.isEmpty()) null else {
                val n = rawOrder.toIntOrNull()
                if (n == null || n < 1) {
                    errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: invalid 'order' ('$rawOrder').", "पंक्ति $rowNumber: अमान्य 'order' ('$rawOrder')।"))
                    continue
                }
                n
            }

            val rawTopics = if (colTopics >= 0) row.getOrNull(colTopics)?.trim().orEmpty() else ""
            val topics = if (rawTopics.isEmpty()) {
                emptyList()
            } else {
                rawTopics.split(';', '|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
            if (topics.size > CurriculumLimits.MAX_TOPICS_PER_CHAPTER) {
                errors.add(
                    CurriculumCsvRowError(
                        rowNumber,
                        "Row $rowNumber: too many topics (${topics.size}; max ${CurriculumLimits.MAX_TOPICS_PER_CHAPTER}).",
                        "पंक्ति $rowNumber: बहुत अधिक उपविषय (${topics.size}; अधिकतम ${CurriculumLimits.MAX_TOPICS_PER_CHAPTER})।"
                    )
                )
                continue
            }

            val startDate = if (colStart >= 0) row.getOrNull(colStart)?.trim().orEmpty() else ""
            val endDate = if (colEnd >= 0) row.getOrNull(colEnd)?.trim().orEmpty() else ""
            if (startDate.isNotEmpty() && !CurriculumDateMath.isValidIsoDate(startDate)) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: invalid 'planned_start' ('$startDate', use YYYY-MM-DD).", "पंक्ति $rowNumber: अमान्य 'planned_start' ('$startDate', YYYY-MM-DD उपयोग करें)।"))
                continue
            }
            if (endDate.isNotEmpty() && !CurriculumDateMath.isValidIsoDate(endDate)) {
                errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: invalid 'planned_end' ('$endDate', use YYYY-MM-DD).", "पंक्ति $rowNumber: अमान्य 'planned_end' ('$endDate', YYYY-MM-DD उपयोग करें)।"))
                continue
            }
            if (startDate.isNotEmpty() && endDate.isNotEmpty()) {
                val sDay = CurriculumDateMath.parseIsoToEpochDay(startDate)!!
                val eDay = CurriculumDateMath.parseIsoToEpochDay(endDate)!!
                if (eDay < sDay) {
                    errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: 'planned_end' ($endDate) is before 'planned_start' ($startDate).", "पंक्ति $rowNumber: 'planned_end' ($endDate), 'planned_start' ($startDate) से पहले है।"))
                    continue
                }
            }

            val rawPeriods = if (colPeriods >= 0) row.getOrNull(colPeriods)?.trim().orEmpty() else ""
            val periods = if (rawPeriods.isEmpty()) 0 else {
                val p = rawPeriods.toIntOrNull()
                if (p == null || p < 0 || p > CurriculumLimits.MAX_PLANNED_PERIODS) {
                    errors.add(CurriculumCsvRowError(rowNumber, "Row $rowNumber: invalid 'planned_periods' ('$rawPeriods').", "पंक्ति $rowNumber: अमान्य 'planned_periods' ('$rawPeriods')।"))
                    continue
                }
                p
            }

            val key = cls to subj
            grouped.getOrPut(key) { mutableListOf() }.add(
                ParsedRow(
                    rowNumber = rowNumber,
                    className = cls,
                    subjectName = subj,
                    order = parsedOrder,
                    title = title.take(CurriculumLimits.MAX_CHAPTER_TITLE_LENGTH),
                    topics = topics.map { it.take(CurriculumLimits.MAX_TOPIC_LENGTH) },
                    startDate = startDate,
                    endDate = endDate,
                    periods = periods
                )
            )
        }

        val existingByDocId = existingPlans.associateBy { it.id }
        val builtPlans = mutableListOf<CurriculumPlanRecord>()
        var totalValidChapters = 0
        var preservedProgress = 0

        for ((key, parsedRows) in grouped) {
            val (className, subjectName) = key
            val sortedRows = parsedRows.sortedWith(
                compareBy<ParsedRow> { it.order ?: Int.MAX_VALUE }.thenBy { it.rowNumber }
            )
            val dedupedRows = linkedMapOf<String, ParsedRow>()
            for (r in sortedRows) {
                dedupedRows[r.title.trim().lowercase(Locale.US)] = r
            }
            val finalRows = dedupedRows.values.toList()
            if (finalRows.size > CurriculumLimits.MAX_CHAPTERS_PER_PLAN) {
                errors.add(
                    CurriculumCsvRowError(
                        rowNumber = finalRows[CurriculumLimits.MAX_CHAPTERS_PER_PLAN].rowNumber,
                        messageEn = "$className • $subjectName has ${finalRows.size} chapters (max ${CurriculumLimits.MAX_CHAPTERS_PER_PLAN}); extra rows were skipped.",
                        messageHi = "$className • $subjectName में ${finalRows.size} अध्याय हैं (अधिकतम ${CurriculumLimits.MAX_CHAPTERS_PER_PLAN}); अतिरिक्त पंक्तियाँ छोड़ी गईं।"
                    )
                )
            }
            val boundedRows = finalRows.take(CurriculumLimits.MAX_CHAPTERS_PER_PLAN)
            val docId = CurriculumPlanRecord.makeDocId(schoolId, session, className, subjectName)
            val existing = existingByDocId[docId]
            val existingByTitle = existing?.chapters?.associateBy { it.title.trim().lowercase(Locale.US) }.orEmpty()
            val existingByOrder = existing?.chapters?.associateBy { it.order }.orEmpty()
            val usedExistingIds = mutableSetOf<String>()

            val chapters = boundedRows.mapIndexed { idx, r ->
                val targetOrder = idx + 1
                val matchedExisting = existingByTitle[r.title.trim().lowercase(Locale.US)]
                    ?.takeIf { it.id !in usedExistingIds }
                    ?: r.order?.let { existingByOrder[it] }?.takeIf { it.id !in usedExistingIds }
                if (matchedExisting != null) {
                    usedExistingIds.add(matchedExisting.id)
                    if (matchedExisting.status != ChapterStatus.NOT_STARTED || matchedExisting.teacherNote.isNotBlank()) {
                        preservedProgress++
                    }
                }
                val chId = matchedExisting?.id
                    ?: "ch_${targetOrder}_${StableDocId.sanitizeSegment(r.title).take(24)}".take(64)
                CurriculumChapter(
                    id = chId,
                    order = targetOrder,
                    title = r.title,
                    topics = r.topics,
                    plannedStartDate = r.startDate,
                    plannedEndDate = r.endDate,
                    plannedPeriods = r.periods,
                    status = matchedExisting?.status ?: ChapterStatus.NOT_STARTED,
                    actualCompletedDate = matchedExisting?.actualCompletedDate.orEmpty(),
                    completedByUid = matchedExisting?.completedByUid.orEmpty(),
                    teacherNote = matchedExisting?.teacherNote.orEmpty()
                ).normalized(targetOrder)
            }
            totalValidChapters += chapters.size
            builtPlans.add(
                CurriculumPlanRecord(
                    id = docId,
                    schoolId = schoolId,
                    session = session.trim(),
                    className = className,
                    subjectName = subjectName,
                    chapters = chapters
                )
            )
        }

        return CurriculumCsvImportResult(
            plans = builtPlans,
            totalRowsParsed = dataRowsSeen,
            validChapterCount = totalValidChapters,
            preservedProgressCount = preservedProgress,
            errors = errors
        )
    }

    fun exportPlansToCsv(plans: List<CurriculumPlanRecord>, includeProgressColumns: Boolean = false): String {
        val sb = StringBuilder()
        if (includeProgressColumns) {
            sb.appendLine("school_id,session,class,subject,order,chapter_title,topics,planned_start,planned_end,planned_periods,status,actual_completed_date,teacher_note")
        } else {
            sb.appendLine(SAMPLE_CSV_HEADER)
        }
        plans.sortedWith(
            compareBy<CurriculumPlanRecord> { it.session }
                .thenBy { it.className.lowercase(Locale.US) }
                .thenBy { it.subjectName.lowercase(Locale.US) }
        ).forEach { plan ->
            plan.chapters.sortedBy { it.order }.forEach { ch ->
                val topicsJoined = ch.topics.joinToString("; ")
                if (includeProgressColumns) {
                    sb.appendLine(
                        listOf(
                            plan.schoolId,
                            plan.session,
                            plan.className,
                            plan.subjectName,
                            ch.order.toString(),
                            ch.title,
                            topicsJoined,
                            ch.plannedStartDate,
                            ch.plannedEndDate,
                            ch.plannedPeriods.toString(),
                            ch.status.wireValue,
                            ch.actualCompletedDate,
                            ch.teacherNote
                        ).joinToString(",") { escapeCsvCell(it) }
                    )
                } else {
                    sb.appendLine(
                        listOf(
                            plan.className,
                            plan.subjectName,
                            ch.order.toString(),
                            ch.title,
                            topicsJoined,
                            ch.plannedStartDate,
                            ch.plannedEndDate,
                            ch.plannedPeriods.toString()
                        ).joinToString(",") { escapeCsvCell(it) }
                    )
                }
            }
        }
        return sb.toString()
    }

    private fun escapeCsvCell(raw: String): String {
        val safe = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        return if (safe.any { it == ',' || it == '"' }) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else safe
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(" ", "_").replace("-", "_")

    private fun findColumn(headers: List<String>, vararg aliases: String): Int =
        headers.indexOfFirst { h -> aliases.any { it == h } }

    internal fun parseRfc4180Rows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && input[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    cell.append(ch)
                    i++
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (cell.isEmpty()) {
                            inQuotes = true
                        } else {
                            cell.append(ch)
                        }
                        i++
                    }
                    ',' -> {
                        currentRow.add(cell.toString())
                        cell.setLength(0)
                        i++
                    }
                    '\r' -> {
                        currentRow.add(cell.toString())
                        cell.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                        if (i + 1 < n && input[i + 1] == '\n') i += 2 else i++
                    }
                    '\n' -> {
                        currentRow.add(cell.toString())
                        cell.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                        i++
                    }
                    else -> {
                        cell.append(ch)
                        i++
                    }
                }
            }
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }
}
