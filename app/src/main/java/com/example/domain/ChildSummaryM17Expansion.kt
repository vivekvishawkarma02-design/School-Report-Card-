package com.example.domain

import com.example.data.StudentEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * TASK M17 — Parent-facing additive data blocks for `organisations/{orgId}/childSummaries/{childKey}`:
 * - Additive `transport` fields (`stopId`, `pickupOrder`, `dropOrder`, `shift`, `pickupTime`, `dropTime`)
 * - `timetable` block (current-session class+section weekly schedule; zero teacher names/phones; zero substitutions)
 * - `calendar` block (next <= 20 upcoming school holidays, events, exam start dates, and PTM dates from today IST)
 * - Raised diary cap (`60` entries) and deterministic trimming helpers
 *
 * Extracted into its own pure-Kotlin file so [ChildSummaryEngine] remains well under the 2,000-line ceiling.
 */
object ChildSummaryM17Contract {
    const val MAX_TIMETABLE_DAYS: Int = 7
    const val MAX_TIMETABLE_PERIODS_PER_DAY: Int = 10
    const val MAX_TIMETABLE_PERIOD_NUMBER: Int = 12
    const val MAX_TIMETABLE_SUBJECT_CHARS: Int = 40
    const val MAX_TIMETABLE_TIME_CHARS: Int = 11

    const val MAX_CALENDAR_ITEMS: Int = 20
    const val MIN_CALENDAR_ITEMS_ON_TRIM: Int = 10
    const val MAX_CALENDAR_TITLE_CHARS: Int = 60

    const val DIARY_TRIM_STEP1_LIMIT: Int = 20

    const val CALENDAR_KIND_HOLIDAY: String = "HOLIDAY"
    const val CALENDAR_KIND_EVENT: String = "EVENT"
    const val CALENDAR_KIND_EXAM: String = "EXAM"
    const val CALENDAR_KIND_PTM: String = "PTM"
    const val CALENDAR_KIND_OTHER: String = "OTHER"

    const val TRANSPORT_SHIFT_MORNING: String = "MORNING"
    const val TRANSPORT_SHIFT_EVENING: String = "EVENING"
    const val TRANSPORT_SHIFT_BOTH: String = "BOTH"

    val VALID_CALENDAR_KINDS: Set<String> = setOf(
        CALENDAR_KIND_HOLIDAY,
        CALENDAR_KIND_EVENT,
        CALENDAR_KIND_EXAM,
        CALENDAR_KIND_PTM,
        CALENDAR_KIND_OTHER
    )
    val VALID_TRANSPORT_SHIFTS: Set<String> = setOf(
        TRANSPORT_SHIFT_MORNING,
        TRANSPORT_SHIFT_EVENING,
        TRANSPORT_SHIFT_BOTH
    )

    val ALLOWED_TIMETABLE_KEYS: Set<String> = setOf("updatedAtMs", "days")
    val ALLOWED_TIMETABLE_DAY_KEYS: Set<String> = setOf("day", "periods")
    val ALLOWED_TIMETABLE_PERIOD_KEYS: Set<String> = setOf("n", "subject", "time", "breakAfter")
    val ALLOWED_CALENDAR_ITEM_KEYS: Set<String> = setOf("dateIso", "endDateIso", "title", "kind")

    val ISO_DATE_REGEX: Regex = Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$")
    val TIME_HHMM_REGEX: Regex = Regex("^$|^([01][0-9]|2[0-3]):[0-5][0-9]$")
}

data class ChildSummaryTimetablePeriod(
    val n: Int,
    val subject: String,
    val time: String = "",
    val breakAfter: Boolean? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "n" to n.coerceIn(1, ChildSummaryM17Contract.MAX_TIMETABLE_PERIOD_NUMBER),
        "subject" to ChildSummarySanitizer.safeTruncate(
            subject.trim(),
            ChildSummaryM17Contract.MAX_TIMETABLE_SUBJECT_CHARS,
            addEllipsis = false
        ),
        "time" to time.trim().take(ChildSummaryM17Contract.MAX_TIMETABLE_TIME_CHARS)
    ).apply {
        if (breakAfter == true) {
            put("breakAfter", true)
        }
    }
}

data class ChildSummaryTimetableDay(
    val day: Int, // 1..7 (Mon=1 .. Sun=7)
    val periods: List<ChildSummaryTimetablePeriod> = emptyList()
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "day" to day.coerceIn(1, ChildSummaryM17Contract.MAX_TIMETABLE_DAYS),
        "periods" to periods.take(ChildSummaryM17Contract.MAX_TIMETABLE_PERIODS_PER_DAY).map { it.toMap() }
    )
}

data class ChildSummaryTimetableBlock(
    val updatedAtMs: Long,
    val days: List<ChildSummaryTimetableDay> = emptyList()
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "updatedAtMs" to updatedAtMs.coerceAtLeast(BusRouteContract.MIN_EPOCH_MS),
        "days" to days.take(ChildSummaryM17Contract.MAX_TIMETABLE_DAYS).map { it.toMap() }
    )
}

data class ChildSummaryCalendarItem(
    val dateIso: String,
    val endDateIso: String? = null,
    val title: String,
    val kind: String
) {
    fun toMap(): Map<String, Any> {
        val cleanKind = kind.trim().uppercase(Locale.US)
            .takeIf { it in ChildSummaryM17Contract.VALID_CALENDAR_KINDS }
            ?: ChildSummaryM17Contract.CALENDAR_KIND_OTHER
        val cleanTitle = ChildSummarySanitizer.safeTruncate(
            title.trim(),
            ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS
        ).ifBlank { "Event" }
        val cleanStart = dateIso.trim().take(10)
        val cleanEnd = endDateIso?.trim()?.take(10)
            ?.takeIf { ChildSummaryM17Contract.ISO_DATE_REGEX.matches(it) && it > cleanStart }
        return linkedMapOf<String, Any>(
            "dateIso" to cleanStart,
            "title" to cleanTitle,
            "kind" to cleanKind
        ).apply {
            if (cleanEnd != null) {
                put("endDateIso", cleanEnd)
            }
        }
    }
}

object ChildSummaryM17Builder {

    /** Returns `yyyy-MM-dd` in IST (`Asia/Kolkata`) for [nowMs]. */
    fun todayIstIso(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        return sdf.format(Date(nowMs))
    }

    /**
     * Builds the child's `transport` block preserving all pre-M17 fields (`busName`, `busNumber`,
     * `stopName`, `busKey`) and adding M17 fields (`stopId`, `pickupOrder`, `dropOrder`, `shift`,
     * `pickupTime`, `dropTime`) when derivable from the student's route & stop.
     */
    fun buildTransportBlock(
        student: StudentEntity,
        schoolDocId: String,
        routes: List<TransportRouteRecord>
    ): ChildSummaryTransportBlock? {
        if (!student.usesTransport) return null
        val schoolRoutes = routes.filter { it.schoolId == schoolDocId }
        val resolved = TransportEngine.resolveDisplay(student, schoolRoutes)
        val matchedRoute = schoolRoutes.firstOrNull {
            it.id == student.transportRouteId || it.routeName.equals(student.transportRouteName, ignoreCase = true)
        }
        val busName = ChildSummarySanitizer.sanitizeFreeText(
            matchedRoute?.routeName?.ifBlank { resolved.routeName } ?: resolved.routeName,
            80
        )
        val busNumber = ChildSummarySanitizer.sanitizeFreeText(
            matchedRoute?.vehicleNumber.orEmpty(),
            32
        )
        val stopName = ChildSummarySanitizer.sanitizeFreeText(resolved.stopName, 80)
        val busKey = matchedRoute?.id?.trim()?.take(64).orEmpty()
        if (busName.isBlank() && busNumber.isBlank() && stopName.isBlank() && busKey.isBlank()) return null

        val tripType = TransportTripType.fromRaw(student.transportTripType)
        val shift = when (tripType) {
            TransportTripType.PICKUP_ONLY -> ChildSummaryM17Contract.TRANSPORT_SHIFT_MORNING
            TransportTripType.DROP_ONLY -> ChildSummaryM17Contract.TRANSPORT_SHIFT_EVENING
            TransportTripType.BOTH_WAYS -> ChildSummaryM17Contract.TRANSPORT_SHIFT_BOTH
        }

        val validStops = matchedRoute?.stops?.filter { it.stopName.isNotBlank() }.orEmpty()
        val matchedStopIdx = if (matchedRoute != null && validStops.isNotEmpty()) {
            val cleanStopId = student.transportStopId.trim()
            val cleanStopName = resolved.stopName.trim()
            val byId = if (cleanStopId.isNotEmpty()) {
                validStops.indexOfFirst { it.stopId == cleanStopId }
            } else {
                -1
            }
            if (byId >= 0) {
                byId
            } else if (cleanStopName.isNotEmpty()) {
                validStops.indexOfFirst { it.stopName.equals(cleanStopName, ignoreCase = true) }
            } else {
                -1
            }
        } else {
            -1
        }
        val matchedStop = validStops.getOrNull(matchedStopIdx)
        val stopId = (matchedStop?.stopId?.trim() ?: student.transportStopId.trim())
            .take(64)
            .takeIf { it.isNotEmpty() }

        val cappedTotal = validStops.size.coerceAtMost(BusRouteContract.MAX_STOPS_PER_SHIFT)
        val forwardOrder = if (matchedStopIdx in 0 until cappedTotal) matchedStopIdx + 1 else null
        val reverseOrder = if (matchedStopIdx in 0 until cappedTotal) cappedTotal - matchedStopIdx else null

        val pickupOrder = when (tripType) {
            TransportTripType.PICKUP_ONLY, TransportTripType.BOTH_WAYS -> forwardOrder
            TransportTripType.DROP_ONLY -> null
        }
        val dropOrder = when (tripType) {
            TransportTripType.DROP_ONLY, TransportTripType.BOTH_WAYS -> reverseOrder
            TransportTripType.PICKUP_ONLY -> null
        }
        val pickupTime = if (tripType != TransportTripType.DROP_ONLY) {
            BusSummarySanitizer.normalizeTimeHHmm(matchedStop?.pickupTime)
        } else {
            null
        }

        return ChildSummaryTransportBlock(
            busName = busName,
            busNumber = busNumber,
            stopName = stopName,
            busKey = busKey,
            stopId = stopId,
            pickupOrder = pickupOrder,
            dropOrder = dropOrder,
            shift = shift,
            pickupTime = pickupTime,
            dropTime = null
        )
    }

    /**
     * Builds the child's current-session weekly class+section timetable block.
     *
     * Guarantees:
     * - ZERO teacher names, teacher IDs, or phone numbers.
     * - ZERO substitution data (permanent class timetable cells only).
     * - Returns `null` (omits `timetable` key) when no timetable entries exist for this class/section.
     */
    fun buildTimetableBlock(
        schoolDocId: String,
        session: String,
        className: String,
        section: String,
        timetableCells: List<TimetableCell>,
        periodStructure: SchoolPeriodStructure?,
        nowMs: Long,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): ChildSummaryTimetableBlock? {
        val cleanClass = className.trim()
        if (cleanClass.isEmpty() || timetableCells.isEmpty()) return null
        val normSec = section.trim().uppercase(Locale.US).ifBlank { "A" }

        val classCells = timetableCells.filter { cell ->
            cell.schoolId == schoolDocId &&
                (session.isBlank() || cell.session.equals(session, ignoreCase = true)) &&
                aliasSet.classesMatch(cell.className, cleanClass) &&
                cell.section.trim().uppercase(Locale.US).ifBlank { "A" } == normSec &&
                cell.subjectName.isNotBlank()
        }
        if (classCells.isEmpty()) return null

        val cellsByDay = classCells.groupBy { it.day }
        val daysOut = ArrayList<ChildSummaryTimetableDay>()
        var latestEditMs = 0L

        for (dayCode in DayOfWeekCode.entries.sortedBy { it.sortOrder }) {
            val dayCells = cellsByDay[dayCode].orEmpty()
            if (dayCells.isEmpty()) continue

            val structureSlots = periodStructure?.slotsFor(dayCode).orEmpty()
            val slotIndexById = structureSlots.mapIndexed { idx, slot -> slot.id to idx }.toMap()
            val teachingOrdinalBySlotId = LinkedHashMap<String, Int>()
            var teachingCounter = 0
            for (slot in structureSlots) {
                if (slot.type.countsAsTeachingPeriod) {
                    teachingCounter++
                    teachingOrdinalBySlotId[slot.id] = teachingCounter
                }
            }

            // Deduplicate by slotId keeping most recently edited cell
            val dedupBySlot = LinkedHashMap<String, TimetableCell>()
            for (cell in dayCells) {
                val prev = dedupBySlot[cell.slotId]
                if (prev == null || cell.clientEditedAtMs >= prev.clientEditedAtMs) {
                    dedupBySlot[cell.slotId] = cell
                }
            }

            val orderedCells = dedupBySlot.values.sortedWith(
                compareBy<TimetableCell> { slotIndexById[it.slotId] ?: Int.MAX_VALUE }
                    .thenBy { extractTrailingIntOrMax(it.slotId) }
                    .thenBy { it.slotId }
            )

            val periodsOut = ArrayList<ChildSummaryTimetablePeriod>()
            orderedCells.forEachIndexed { idx, cell ->
                if (periodsOut.size >= ChildSummaryM17Contract.MAX_TIMETABLE_PERIODS_PER_DAY) return@forEachIndexed
                if (cell.clientEditedAtMs > latestEditMs) latestEditMs = cell.clientEditedAtMs

                val cleanSubject = ChildSummarySanitizer.sanitizeFreeText(
                    cell.subjectName,
                    ChildSummaryM17Contract.MAX_TIMETABLE_SUBJECT_CHARS
                ).ifBlank {
                    ChildSummarySanitizer.safeTruncate(
                        cell.subjectName.trim(),
                        ChildSummaryM17Contract.MAX_TIMETABLE_SUBJECT_CHARS,
                        addEllipsis = false
                    )
                }
                if (cleanSubject.isBlank()) return@forEachIndexed

                val slotIdx = slotIndexById[cell.slotId]
                val slot = slotIdx?.let { structureSlots.getOrNull(it) }
                val periodNum = (teachingOrdinalBySlotId[cell.slotId]
                    ?: extractTrailingIntOrNull(cell.slotId)
                    ?: (idx + 1))
                    .coerceIn(1, ChildSummaryM17Contract.MAX_TIMETABLE_PERIOD_NUMBER)

                val timeStr = if (slot != null && slot.startMinutes in 0..1439 && slot.endMinutes in 1..1440 && slot.endMinutes > slot.startMinutes) {
                    formatPeriodRangeHHmm(slot.startMinutes, slot.endMinutes)
                } else {
                    ""
                }

                val hasBreakAfter = if (slotIdx != null) {
                    val nextSlot = structureSlots.getOrNull(slotIdx + 1)
                    nextSlot != null && (nextSlot.type == SlotType.SHORT_BREAK || nextSlot.type == SlotType.LUNCH)
                } else {
                    false
                }

                periodsOut.add(
                    ChildSummaryTimetablePeriod(
                        n = periodNum,
                        subject = cleanSubject,
                        time = timeStr,
                        breakAfter = if (hasBreakAfter) true else null
                    )
                )
            }

            if (periodsOut.isNotEmpty()) {
                daysOut.add(
                    ChildSummaryTimetableDay(
                        day = dayCode.sortOrder + 1, // Mon=1 .. Sun=7
                        periods = periodsOut
                    )
                )
            }
        }

        if (daysOut.isEmpty()) return null
        val effectiveUpdatedMs = when {
            latestEditMs >= BusRouteContract.MIN_EPOCH_MS && latestEditMs <= nowMs -> latestEditMs
            else -> nowMs.coerceAtLeast(BusRouteContract.MIN_EPOCH_MS)
        }
        return ChildSummaryTimetableBlock(
            updatedAtMs = effectiveUpdatedMs,
            days = daysOut.take(ChildSummaryM17Contract.MAX_TIMETABLE_DAYS)
        )
    }

    /**
     * Builds up to 20 upcoming school calendar items from [todayIso] (IST) onward, merging:
     * - Holidays (`HOLIDAY`, preserving multi-day `endDateIso`)
     * - Half-working / special school days (`EVENT`)
     * - Exam start dates for the child's class/session (`EXAM`, NO rooms/seating/invigilators)
     * - Parent-Teacher Meetings scoped to whole school or the child's class/section (`PTM`, NO attendee/call PII)
     *
     * Returns `(null, false)` when no upcoming items exist (omits `calendar` key).
     */
    fun buildCalendarBlock(
        schoolDocId: String,
        session: String,
        className: String,
        section: String,
        schoolCalendar: SchoolCalendarConfig?,
        examSchedules: List<ExamScheduleRecord>,
        parentMeetings: List<ParentMeetingRecord>,
        todayIso: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Pair<List<ChildSummaryCalendarItem>?, Boolean> {
        val cleanToday = todayIso.trim().take(10)
            .takeIf { ChildSummaryM17Contract.ISO_DATE_REGEX.matches(it) }
            ?: todayIstIso()
        val normSec = section.trim().uppercase(Locale.US).ifBlank { "A" }
        val cleanClass = className.trim()

        val rawItems = ArrayList<ChildSummaryCalendarItem>()

        // 1. Holidays & Half-working days from SchoolCalendarConfig
        if (schoolCalendar != null) {
            for (h in schoolCalendar.holidays) {
                val start = h.startDate.trim().take(10)
                if (!ChildSummaryM17Contract.ISO_DATE_REGEX.matches(start)) continue
                val rawEnd = h.endDate.trim().take(10)
                    .takeIf { ChildSummaryM17Contract.ISO_DATE_REGEX.matches(it) && it >= start }
                    ?: start
                if (rawEnd < cleanToday) continue
                val effectiveStart = if (start < cleanToday) cleanToday else start
                val effectiveEnd = if (rawEnd > effectiveStart) rawEnd else null
                val title = ChildSummarySanitizer.sanitizeFreeText(
                    h.name,
                    ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS
                )
                if (title.isBlank()) continue
                rawItems.add(
                    ChildSummaryCalendarItem(
                        dateIso = effectiveStart,
                        endDateIso = effectiveEnd,
                        title = title,
                        kind = ChildSummaryM17Contract.CALENDAR_KIND_HOLIDAY
                    )
                )
            }
            for (hw in schoolCalendar.halfWorkingDays) {
                val d = hw.date.trim().take(10)
                if (!ChildSummaryM17Contract.ISO_DATE_REGEX.matches(d) || d < cleanToday) continue
                val title = ChildSummarySanitizer.sanitizeFreeText(
                    hw.name.ifBlank { "Half Day" },
                    ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS
                )
                if (title.isBlank()) continue
                rawItems.add(
                    ChildSummaryCalendarItem(
                        dateIso = d,
                        endDateIso = null,
                        title = title,
                        kind = ChildSummaryM17Contract.CALENDAR_KIND_EVENT
                    )
                )
            }
        }

        // 2. Exam start dates (no rooms/seating/invigilators)
        for (sched in examSchedules) {
            if (sched.schoolId != schoolDocId) continue
            if (session.isNotBlank() && !sched.session.equals(session, ignoreCase = true)) continue
            val matchingDates = sched.entries
                .filter { entry ->
                    val d = entry.dateIso.trim().take(10)
                    ChildSummaryM17Contract.ISO_DATE_REGEX.matches(d) &&
                        (cleanClass.isBlank() || entry.className.isBlank() || aliasSet.classesMatch(entry.className, cleanClass))
                }
                .map { it.dateIso.trim().take(10) }
                .sorted()
            if (matchingDates.isEmpty()) continue
            val startDate = matchingDates.first()
            val endDate = matchingDates.last()
            if (endDate < cleanToday) continue
            val effectiveStart = if (startDate < cleanToday) cleanToday else startDate
            val effectiveEnd = if (endDate > effectiveStart) endDate else null
            val baseTitle = sched.title.ifBlank { sched.examType.englishLabel }
            val title = ChildSummarySanitizer.sanitizeFreeText(
                baseTitle,
                ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS
            )
            if (title.isBlank()) continue
            rawItems.add(
                ChildSummaryCalendarItem(
                    dateIso = effectiveStart,
                    endDateIso = effectiveEnd,
                    title = title,
                    kind = ChildSummaryM17Contract.CALENDAR_KIND_EXAM
                )
            )
        }

        // 3. Parent-Teacher Meetings (whole school or matching class/section; no attendee PII)
        for (ptm in parentMeetings) {
            if (ptm.schoolId != schoolDocId) continue
            if (session.isNotBlank() && !ptm.session.equals(session, ignoreCase = true)) continue
            val d = ptm.dateIso.trim().take(10)
            if (!ChildSummaryM17Contract.ISO_DATE_REGEX.matches(d) || d < cleanToday) continue
            val classMatches = ptm.isWholeSchool ||
                (cleanClass.isNotBlank() && aliasSet.classesMatch(ptm.className, cleanClass))
            if (!classMatches) continue
            val ptmSec = ptm.section.trim().uppercase(Locale.US)
            val sectionMatches = ptm.isWholeSchool ||
                ptmSec.isEmpty() ||
                ptmSec == "ALL" ||
                ptmSec == normSec
            if (!sectionMatches) continue
            val title = ChildSummarySanitizer.sanitizeFreeText(
                ptm.title.ifBlank { "Parent-Teacher Meeting" },
                ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS
            )
            if (title.isBlank()) continue
            rawItems.add(
                ChildSummaryCalendarItem(
                    dateIso = d,
                    endDateIso = null,
                    title = title,
                    kind = ChildSummaryM17Contract.CALENDAR_KIND_PTM
                )
            )
        }

        if (rawItems.isEmpty()) return null to false

        // Deduplicate & sort chronologically
        val deduped = LinkedHashMap<String, ChildSummaryCalendarItem>()
        for (item in rawItems) {
            val key = "${item.dateIso}|${item.endDateIso.orEmpty()}|${item.kind}|${item.title.lowercase(Locale.US)}"
            if (key !in deduped) {
                deduped[key] = item
            }
        }
        val sorted = deduped.values.sortedWith(
            compareBy<ChildSummaryCalendarItem> { it.dateIso }
                .thenBy { it.endDateIso.orEmpty() }
                .thenBy { it.kind }
                .thenBy { it.title }
        )
        val wasCapped = sorted.size > ChildSummaryM17Contract.MAX_CALENDAR_ITEMS
        return sorted.take(ChildSummaryM17Contract.MAX_CALENDAR_ITEMS) to wasCapped
    }

    /** Allow-list filter helper used by [ChildSummarySanitizer.enforceAllowList] for `timetable`. */
    fun filterTimetableMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        val updatedAtMs = (raw["updatedAtMs"] as? Number)?.toLong() ?: return emptyMap()
        val daysRaw = raw["days"] as? List<*> ?: return emptyMap()
        val cleanDays = daysRaw.take(ChildSummaryM17Contract.MAX_TIMETABLE_DAYS).mapNotNull { dayItem ->
            val dm = dayItem as? Map<*, *> ?: return@mapNotNull null
            val dayNum = (dm["day"] as? Number)?.toInt()?.takeIf { it in 1..7 } ?: return@mapNotNull null
            val periodsRaw = dm["periods"] as? List<*> ?: emptyList<Any>()
            val cleanPeriods = periodsRaw.take(ChildSummaryM17Contract.MAX_TIMETABLE_PERIODS_PER_DAY)
                .mapNotNull { pItem ->
                    val pm = pItem as? Map<*, *> ?: return@mapNotNull null
                    val pOut = LinkedHashMap<String, Any>()
                    for ((pk, pv) in pm) {
                        val key = pk as? String ?: continue
                        if (key in ChildSummaryM17Contract.ALLOWED_TIMETABLE_PERIOD_KEYS && pv != null) {
                            pOut[key] = pv
                        }
                    }
                    if ("n" in pOut && "subject" in pOut && "time" in pOut) pOut else null
                }
            linkedMapOf<String, Any>(
                "day" to dayNum,
                "periods" to cleanPeriods
            )
        }
        out["updatedAtMs"] = updatedAtMs
        out["days"] = cleanDays
        return out
    }

    /** Allow-list filter helper used by [ChildSummarySanitizer.enforceAllowList] for `calendar`. */
    fun filterCalendarList(raw: List<*>): List<Map<String, Any>> {
        return raw.take(ChildSummaryM17Contract.MAX_CALENDAR_ITEMS).mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val out = LinkedHashMap<String, Any>()
            for ((k, v) in m) {
                val key = k as? String ?: continue
                if (key in ChildSummaryM17Contract.ALLOWED_CALENDAR_ITEM_KEYS && v != null) {
                    out[key] = v
                }
            }
            if ("dateIso" in out && "title" in out && "kind" in out) out else null
        }
    }

    private fun formatPeriodRangeHHmm(startMinutes: Int, endMinutes: Int): String {
        val sh = (startMinutes / 60).coerceIn(0, 23)
        val sm = (startMinutes % 60).coerceIn(0, 59)
        val eh = (endMinutes / 60).coerceIn(0, 23)
        val em = (endMinutes % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d-%02d:%02d", sh, sm, eh, em)
    }

    private fun extractTrailingIntOrNull(raw: String): Int? {
        val digits = raw.takeLastWhile { it.isDigit() }
        return digits.toIntOrNull()
    }

    private fun extractTrailingIntOrMax(raw: String): Int =
        extractTrailingIntOrNull(raw) ?: Int.MAX_VALUE
}
