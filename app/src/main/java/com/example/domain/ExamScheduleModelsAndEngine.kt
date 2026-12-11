package com.example.domain

import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import java.util.Locale

// ============================================================================
// EXAM SCHEDULE, ROOMS & SEATING, INVIGILATOR DUTIES, ADMIT CARDS
// ============================================================================

enum class ExamCategoryType(val wireValue: String, val englishLabel: String, val hindiLabel: String) {
    UT_I("UT_I", "UT-I", "प्रथम इकाई परीक्षा (UT-I)"),
    UT_II("UT_II", "UT-II", "द्वितीय इकाई परीक्षा (UT-II)"),
    HALF_YEARLY("HALF_YEARLY", "Half-Yearly", "अर्धवार्षिक परीक्षा (Half-Yearly)"),
    YEARLY("YEARLY", "Yearly", "वार्षिक परीक्षा (Yearly)"),
    CUSTOM("CUSTOM", "Custom", "अन्य परीक्षा (Custom)");

    companion object {
        fun fromRaw(raw: String?): ExamCategoryType =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: CUSTOM
    }
}

data class ExamScheduleEntry(
    val entryId: String,
    val className: String,
    val subjectName: String,
    val dateIso: String, // YYYY-MM-DD
    val startTime: String, // HH:mm
    val endTime: String, // HH:mm
    val maxMarks: Int = 100
) {
    fun toMap(): Map<String, Any> = mapOf(
        "entryId" to entryId.trim().take(80),
        "className" to className.trim().take(40),
        "subjectName" to subjectName.trim().take(80),
        "dateIso" to dateIso.trim().take(10),
        "startTime" to startTime.trim().take(8),
        "endTime" to endTime.trim().take(8),
        "maxMarks" to maxMarks.coerceIn(1, 1000).toLong()
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): ExamScheduleEntry? {
            if (raw == null) return null
            val id = (raw["entryId"] as? String)?.trim().orEmpty()
            val cls = (raw["className"] as? String)?.trim().orEmpty()
            val subj = (raw["subjectName"] as? String)?.trim().orEmpty()
            val date = (raw["dateIso"] as? String)?.trim().orEmpty()
            val start = (raw["startTime"] as? String)?.trim().orEmpty()
            val end = (raw["endTime"] as? String)?.trim().orEmpty()
            if (cls.isEmpty() || subj.isEmpty() || date.isEmpty()) return null
            return ExamScheduleEntry(
                entryId = id.ifEmpty { "${cls}_${subj}_${date}" },
                className = cls,
                subjectName = subj,
                dateIso = date,
                startTime = start.ifEmpty { "09:00" },
                endTime = end.ifEmpty { "12:00" },
                maxMarks = (raw["maxMarks"] as? Number)?.toInt()?.coerceIn(1, 1000) ?: 100
            )
        }
    }
}

data class ExamScheduleRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val examType: ExamCategoryType,
    val title: String,
    val entries: List<ExamScheduleEntry> = emptyList(),
    val withholdAdmitCardAboveDuesRs: Int = 0, // 0 = disabled (optional feature)
    val admitCardOverrideStudentIds: List<String> = emptyList(),
    val admitCardInstructions: String = DEFAULT_ADMIT_INSTRUCTIONS,
    val createdByUid: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "examType" to examType.wireValue,
        "title" to title.trim().take(120),
        "entries" to entries.take(300).map { it.toMap() },
        "withholdAdmitCardAboveDuesRs" to withholdAdmitCardAboveDuesRs.coerceIn(0, 10_000_000).toLong(),
        "admitCardOverrideStudentIds" to admitCardOverrideStudentIds.distinct().take(500),
        "admitCardInstructions" to admitCardInstructions.trim().take(500),
        "createdByUid" to createdByUid.ifBlank { uid },
        "updatedByUid" to uid,
        "updatedByName" to editorName.trim().take(120),
        "clientEditedAtMs" to nowMs
    )

    companion object {
        const val DEFAULT_ADMIT_INSTRUCTIONS =
            "1. Bring this Admit Card daily to the examination hall.\n2. Report 15 minutes before the scheduled start time.\n3. Electronic gadgets and unfair means are strictly prohibited."

        fun makeDocId(schoolId: String, session: String, slug: String): String =
            "exam_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}_${StableDocId.sanitizeSegment(slug)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): ExamScheduleRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val title = (data["title"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || title.isEmpty()) return null
            val parsedEntries = (data["entries"] as? List<*>)
                ?.mapNotNull { ExamScheduleEntry.fromMap(it as? Map<*, *>) }
                .orEmpty()
            val overrides = (data["admitCardOverrideStudentIds"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            return ExamScheduleRecord(
                id = docId,
                schoolId = schoolId,
                session = (data["session"] as? String)?.trim().orEmpty(),
                examType = ExamCategoryType.fromRaw(data["examType"] as? String),
                title = title,
                entries = parsedEntries,
                withholdAdmitCardAboveDuesRs = (data["withholdAdmitCardAboveDuesRs"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                admitCardOverrideStudentIds = overrides,
                admitCardInstructions = (data["admitCardInstructions"] as? String)?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_ADMIT_INSTRUCTIONS,
                createdByUid = (data["createdByUid"] as? String).orEmpty(),
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class ExamRoomRecord(
    val id: String,
    val schoolId: String,
    val roomName: String,
    val capacity: Int,
    val active: Boolean = true,
    val updatedByUid: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "roomName" to roomName.trim().take(60),
        "capacity" to capacity.coerceIn(1, 500).toLong(),
        "active" to active,
        "updatedByUid" to uid,
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(schoolId: String, roomName: String): String =
            "eroom_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(roomName)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): ExamRoomRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val roomName = (data["roomName"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || roomName.isEmpty()) return null
            return ExamRoomRecord(
                id = docId,
                schoolId = schoolId,
                roomName = roomName,
                capacity = (data["capacity"] as? Number)?.toInt()?.coerceIn(1, 500) ?: 30,
                active = (data["active"] as? Boolean) ?: true,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

enum class SeatingAllocationMode(val wireValue: String, val englishLabel: String, val hindiLabel: String) {
    BY_ROLL_NUMBER("BY_ROLL_NUMBER", "By Roll Number", "रोल नंबर अनुसार"),
    MIXED_BY_CLASS("MIXED_BY_CLASS", "Mixed by Class", "कक्षा मिलाकर (Mixed)");

    companion object {
        fun fromRaw(raw: String?): SeatingAllocationMode =
            if (raw.equals("MIXED_BY_CLASS", ignoreCase = true)) MIXED_BY_CLASS else BY_ROLL_NUMBER
    }
}

data class ExamSeatAllocation(
    val roomId: String,
    val roomName: String,
    val seatNumber: Int,
    val studentDocId: String,
    val studentName: String,
    val studentAdmNo: String,
    val className: String,
    val section: String,
    val rollNo: Int
) {
    fun toMap(): Map<String, Any> = mapOf(
        "roomId" to roomId,
        "roomName" to roomName.take(60),
        "seatNumber" to seatNumber.coerceAtLeast(1).toLong(),
        "studentDocId" to studentDocId,
        "studentName" to studentName.take(120),
        "studentAdmNo" to studentAdmNo.take(60),
        "className" to className.take(40),
        "section" to section.take(10),
        "rollNo" to rollNo.coerceAtLeast(1).toLong()
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): ExamSeatAllocation? {
            if (raw == null) return null
            val roomId = (raw["roomId"] as? String)?.trim().orEmpty()
            val stuId = (raw["studentDocId"] as? String)?.trim().orEmpty()
            if (roomId.isEmpty() || stuId.isEmpty()) return null
            return ExamSeatAllocation(
                roomId = roomId,
                roomName = (raw["roomName"] as? String).orEmpty(),
                seatNumber = (raw["seatNumber"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
                studentDocId = stuId,
                studentName = (raw["studentName"] as? String).orEmpty(),
                studentAdmNo = (raw["studentAdmNo"] as? String).orEmpty(),
                className = (raw["className"] as? String).orEmpty(),
                section = (raw["section"] as? String).orEmpty().ifBlank { "A" },
                rollNo = (raw["rollNo"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
            )
        }
    }
}

data class ExamSeatingRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val examId: String,
    val allocationMode: SeatingAllocationMode = SeatingAllocationMode.BY_ROLL_NUMBER,
    val includedClasses: List<String> = emptyList(),
    val roomIds: List<String> = emptyList(),
    val allocations: List<ExamSeatAllocation> = emptyList(),
    val unallocatedStudentIds: List<String> = emptyList(),
    val updatedByUid: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "examId" to examId,
        "allocationMode" to allocationMode.wireValue,
        "includedClasses" to includedClasses.distinct().take(60),
        "roomIds" to roomIds.distinct().take(100),
        "allocations" to allocations.take(2500).map { it.toMap() },
        "unallocatedStudentIds" to unallocatedStudentIds.distinct().take(1000),
        "updatedByUid" to uid,
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(examId: String): String = "seat_${StableDocId.sanitizeSegment(examId)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): ExamSeatingRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val examId = (data["examId"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || examId.isEmpty()) return null
            return ExamSeatingRecord(
                id = docId,
                schoolId = schoolId,
                session = (data["session"] as? String)?.trim().orEmpty(),
                examId = examId,
                allocationMode = SeatingAllocationMode.fromRaw(data["allocationMode"] as? String),
                includedClasses = (data["includedClasses"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                roomIds = (data["roomIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                allocations = (data["allocations"] as? List<*>)?.mapNotNull { ExamSeatAllocation.fromMap(it as? Map<*, *>) }.orEmpty(),
                unallocatedStudentIds = (data["unallocatedStudentIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class ExamInvigilatorDutyRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val examId: String,
    val examTitle: String,
    val dateIso: String,
    val startTime: String,
    val endTime: String,
    val roomId: String,
    val roomName: String,
    val teacherId: String,
    val teacherUid: String = "", // Linked member UID so teachers see "My exam duties" on Home
    val teacherName: String,
    val assignedManually: Boolean = false,
    val updatedByUid: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(uid: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "examId" to examId,
        "examTitle" to examTitle.trim().take(120),
        "dateIso" to dateIso.trim().take(10),
        "startTime" to startTime.trim().take(8),
        "endTime" to endTime.trim().take(8),
        "roomId" to roomId,
        "roomName" to roomName.trim().take(60),
        "teacherId" to teacherId,
        "teacherUid" to teacherUid.trim().take(128),
        "teacherName" to teacherName.trim().take(120),
        "assignedManually" to assignedManually,
        "updatedByUid" to uid,
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(examId: String, dateIso: String, startTime: String, roomId: String): String =
            "duty_${StableDocId.sanitizeSegment(examId)}_${StableDocId.sanitizeSegment(dateIso)}_${StableDocId.sanitizeSegment(startTime)}_${StableDocId.sanitizeSegment(roomId)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): ExamInvigilatorDutyRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val examId = (data["examId"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || examId.isEmpty()) return null
            return ExamInvigilatorDutyRecord(
                id = docId,
                schoolId = schoolId,
                session = (data["session"] as? String)?.trim().orEmpty(),
                examId = examId,
                examTitle = (data["examTitle"] as? String).orEmpty(),
                dateIso = (data["dateIso"] as? String).orEmpty(),
                startTime = (data["startTime"] as? String).orEmpty(),
                endTime = (data["endTime"] as? String).orEmpty(),
                roomId = (data["roomId"] as? String).orEmpty(),
                roomName = (data["roomName"] as? String).orEmpty(),
                teacherId = (data["teacherId"] as? String).orEmpty(),
                teacherUid = (data["teacherUid"] as? String).orEmpty(),
                teacherName = (data["teacherName"] as? String).orEmpty(),
                assignedManually = (data["assignedManually"] as? Boolean) ?: false,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class ExamSlotKey(
    val dateIso: String,
    val startTime: String,
    val endTime: String
)

data class ExamDutyAssignmentResult(
    val duties: List<ExamInvigilatorDutyRecord>,
    val unfilledSlots: List<Pair<ExamSlotKey, ExamRoomRecord>>
)

data class ExamAdmitCardEligibility(
    val student: StudentEntity,
    val studentDocId: String,
    val totalFeeDueRs: Int,
    val isWithheldByDues: Boolean,
    val isOverriddenByAdmin: Boolean,
    val seat: ExamSeatAllocation?
) {
    val canPrint: Boolean get() = !isWithheldByDues || isOverriddenByAdmin
}

object ExamScheduleEngine {

    /**
     * Parses session string like `"2026-2027"` into inclusive date bounds `("2026-04-01", "2027-03-31")`.
     * Supports `"2026-27"` or `"2026"` as well.
     */
    fun sessionDateBounds(session: String): Pair<String, String> {
        val nums = Regex("\\d{2,4}").findAll(session).map { it.value }.toList()
        val startYear = nums.firstOrNull()?.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: 2026
        val endYear = nums.getOrNull(1)?.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: (startYear + 1)
        val safeEndYear = if (endYear >= startYear) endYear else startYear + 1
        return String.format(Locale.US, "%04d-04-01", startYear) to String.format(Locale.US, "%04d-03-31", safeEndYear)
    }

    fun isDateWithinSession(dateIso: String, session: String): Boolean {
        if (!LeaveSubDateUtils.isValidIsoDate(dateIso)) return false
        val (minDate, maxDate) = sessionDateBounds(session)
        return dateIso >= minDate && dateIso <= maxDate
    }

    fun parseTimeMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun timesOverlap(startA: String, endA: String, startB: String, endB: String): Boolean {
        val sA = parseTimeMinutes(startA) ?: return true
        val eA = parseTimeMinutes(endA) ?: return true
        val sB = parseTimeMinutes(startB) ?: return true
        val eB = parseTimeMinutes(endB) ?: return true
        return sA < eB && sB < eA
    }

    /**
     * Validates a single exam paper entry against session date bounds, valid times,
     * duplicate subject for the same class, and time-clash on the same day for the same class.
     */
    fun validateEntry(
        candidate: ExamScheduleEntry,
        session: String,
        existingEntries: List<ExamScheduleEntry>,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        calendar: SchoolCalendarConfig? = null
    ): String? {
        if (candidate.className.trim().isEmpty()) return "Please choose a class."
        if (candidate.subjectName.trim().isEmpty()) return "Please choose a subject."
        if (!LeaveSubDateUtils.isValidIsoDate(candidate.dateIso)) return "Please enter a valid date (YYYY-MM-DD)."
        if (!isDateWithinSession(candidate.dateIso, session)) {
            val (minD, maxD) = sessionDateBounds(session)
            return "Exam date ${candidate.dateIso} must fall within session $session ($minD to $maxD)."
        }
        if (calendar != null) {
            val dayStatus = SchoolCalendarEngine.dayStatus(calendar, candidate.dateIso)
            if (dayStatus is DayCalendarStatus.NonWorking) {
                return "Exam date ${candidate.dateIso} falls on a non-working day (${dayStatus.reasonTitle}). Please pick a working day."
            }
        }
        val startMin = parseTimeMinutes(candidate.startTime) ?: return "Invalid start time (use HH:mm, e.g. 09:00)."
        val endMin = parseTimeMinutes(candidate.endTime) ?: return "Invalid end time (use HH:mm, e.g. 12:00)."
        if (endMin <= startMin) return "End time (${candidate.endTime}) must be after start time (${candidate.startTime})."

        val peers = existingEntries.filter { it.entryId != candidate.entryId }
        val sameSubject = peers.firstOrNull {
            aliasSet.classesMatch(it.className, candidate.className) &&
                aliasSet.subjectsMatch(it.subjectName, candidate.subjectName)
        }
        if (sameSubject != null) {
            return "${candidate.subjectName} is already scheduled for Class ${candidate.className} on ${sameSubject.dateIso}."
        }
        val clash = peers.firstOrNull {
            aliasSet.classesMatch(it.className, candidate.className) &&
                it.dateIso == candidate.dateIso &&
                timesOverlap(candidate.startTime, candidate.endTime, it.startTime, it.endTime)
        }
        if (clash != null) {
            return "Time clash for Class ${candidate.className} on ${candidate.dateIso}: ${clash.subjectName} (${clash.startTime}-${clash.endTime}) overlaps with ${candidate.startTime}-${candidate.endTime}."
        }
        return null
    }

    fun validateAllEntries(
        entries: List<ExamScheduleEntry>,
        session: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        calendar: SchoolCalendarConfig? = null
    ): List<String> {
        val errors = mutableListOf<String>()
        entries.forEachIndexed { idx, entry ->
            val err = validateEntry(entry, session, entries.take(idx), aliasSet, calendar)
            if (err != null) errors += err
        }
        return errors
    }

    /**
     * Auto-allocates students across [rooms] according to [mode]:
     * - [SeatingAllocationMode.BY_ROLL_NUMBER]: fills seats sequentially grouped by class, section, rollNo.
     * - [SeatingAllocationMode.MIXED_BY_CLASS]: interleaves students round-robin across classes so adjacent
     *   seats belong to different classes whenever multiple classes are included.
     */
    fun allocateSeating(
        schoolId: String,
        session: String,
        examId: String,
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        rooms: List<ExamRoomRecord>,
        mode: SeatingAllocationMode
    ): ExamSeatingRecord {
        val activeRooms = rooms.filter { it.active && it.capacity > 0 }.sortedBy { it.roomName.lowercase(Locale.US) }
        val activeStudents = studentsWithDocIds.filter { StudentLifecycle.isActive(it.second) }

        val orderedStudents: List<Pair<String, StudentEntity>> = when (mode) {
            SeatingAllocationMode.BY_ROLL_NUMBER -> activeStudents.sortedWith(
                compareBy<Pair<String, StudentEntity>>(
                    { it.second.className.lowercase(Locale.US) },
                    { it.second.section.lowercase(Locale.US) },
                    { it.second.rollNo },
                    { it.second.name.lowercase(Locale.US) }
                )
            )
            SeatingAllocationMode.MIXED_BY_CLASS -> {
                val buckets = activeStudents
                    .groupBy { it.second.className.trim().lowercase(Locale.US) }
                    .toSortedMap()
                    .values
                    .map { bucket ->
                        ArrayDeque(
                            bucket.sortedWith(
                                compareBy<Pair<String, StudentEntity>>(
                                    { it.second.section.lowercase(Locale.US) },
                                    { it.second.rollNo },
                                    { it.second.name.lowercase(Locale.US) }
                                )
                            )
                        )
                    }
                val interleaved = mutableListOf<Pair<String, StudentEntity>>()
                var progressed = true
                while (progressed) {
                    progressed = false
                    for (q in buckets) {
                        if (q.isNotEmpty()) {
                            interleaved += q.removeFirst()
                            progressed = true
                        }
                    }
                }
                interleaved
            }
        }

        val allocations = mutableListOf<ExamSeatAllocation>()
        var idx = 0
        for (room in activeRooms) {
            for (seatNo in 1..room.capacity) {
                if (idx >= orderedStudents.size) break
                val (docId, st) = orderedStudents[idx++]
                allocations += ExamSeatAllocation(
                    roomId = room.id,
                    roomName = room.roomName,
                    seatNumber = seatNo,
                    studentDocId = docId,
                    studentName = st.name,
                    studentAdmNo = st.admNo,
                    className = st.className,
                    section = st.section,
                    rollNo = st.rollNo
                )
            }
        }
        val unallocated = orderedStudents.drop(idx).map { it.first }
        return ExamSeatingRecord(
            id = ExamSeatingRecord.makeDocId(examId),
            schoolId = schoolId,
            session = session,
            examId = examId,
            allocationMode = mode,
            includedClasses = activeStudents.map { it.second.className }.distinct().sorted(),
            roomIds = activeRooms.map { it.id },
            allocations = allocations,
            unallocatedStudentIds = unallocated
        )
    }

    /**
     * Manual seating adjustment: moves a student to [targetRoom] at next free seat (or swaps if occupied).
     */
    fun moveStudentToRoom(
        seating: ExamSeatingRecord,
        studentDocId: String,
        targetRoom: ExamRoomRecord
    ): ExamSeatingRecord {
        val current = seating.allocations.firstOrNull { it.studentDocId == studentDocId } ?: return seating
        if (current.roomId == targetRoom.id) return seating

        val targetExisting = seating.allocations.filter { it.roomId == targetRoom.id }
        val usedSeats = targetExisting.map { it.seatNumber }.toSet()
        val freeSeat = (1..targetRoom.capacity).firstOrNull { it !in usedSeats }
            ?: (targetExisting.maxOfOrNull { it.seatNumber } ?: 0) + 1

        val updated = seating.allocations.map { alloc ->
            if (alloc.studentDocId == studentDocId) {
                alloc.copy(roomId = targetRoom.id, roomName = targetRoom.roomName, seatNumber = freeSeat)
            } else alloc
        }
        return seating.copy(allocations = updated)
    }

    fun uniqueExamSlots(exam: ExamScheduleRecord): List<ExamSlotKey> =
        exam.entries
            .map { ExamSlotKey(it.dateIso, it.startTime, it.endTime) }
            .distinct()
            .sortedWith(compareBy<ExamSlotKey>({ it.dateIso }, { it.startTime }, { it.endTime }))

    fun isTeacherOnApprovedLeave(
        teacherId: String,
        dateIso: String,
        leaves: List<TeacherLeaveRecord>
    ): Boolean = leaves.any { lv ->
        lv.teacherId == teacherId &&
            lv.status == LeaveStatus.APPROVED &&
            dateIso >= lv.startDate &&
            dateIso <= lv.endDate
    }

    /**
     * Auto-assigns invigilators to each `(slot, room)` for [exam]:
     * - Avoids inactive teachers and teachers not working at this school.
     * - Avoids teachers on APPROVED leave on `slot.dateIso`.
     * - Avoids teacher's weekly off-day on `slot.dateIso`.
     * - Avoids double-booking a teacher in overlapping exam slots on the same day.
     * - Balances total duty load (picks teacher with fewest total duties, then fewest duties on that day).
     */
    fun autoAssignInvigilators(
        exam: ExamScheduleRecord,
        rooms: List<ExamRoomRecord>,
        teachers: List<TeacherProfile>,
        leaves: List<TeacherLeaveRecord>,
        existingManualDuties: List<ExamInvigilatorDutyRecord> = emptyList()
    ): ExamDutyAssignmentResult {
        val slots = uniqueExamSlots(exam)
        val activeRooms = rooms.filter { it.active }.sortedBy { it.roomName.lowercase(Locale.US) }
        val eligibleTeachers = teachers.filter { t ->
            t.active && (t.schoolIds.isEmpty() || exam.schoolId in t.schoolIds)
        }.sortedBy { it.name.lowercase(Locale.US) }

        val result = mutableListOf<ExamInvigilatorDutyRecord>()
        val unfilled = mutableListOf<Pair<ExamSlotKey, ExamRoomRecord>>()
        val totalDutyCount = mutableMapOf<String, Int>()
        val dayDutyCount = mutableMapOf<Pair<String, String>, Int>()

        // Preserve manually pinned duties first (if not on approved leave and not self-overlapping)
        // so later overlapping auto-assigned slots never double-book a manually pinned teacher.
        val manualByKey = existingManualDuties
            .filter { it.examId == exam.id && it.assignedManually }
            .associateBy { "${it.dateIso}|${it.startTime}|${it.endTime}|${it.roomId}" }

        val validPinnedKeys = mutableSetOf<String>()
        for (slot in slots) {
            for (room in activeRooms) {
                val key = "${slot.dateIso}|${slot.startTime}|${slot.endTime}|${room.id}"
                val pinned = manualByKey[key] ?: continue
                val alreadyBusy = result.any { d ->
                    d.teacherId == pinned.teacherId &&
                        d.dateIso == slot.dateIso &&
                        timesOverlap(d.startTime, d.endTime, slot.startTime, slot.endTime)
                }
                if (!isTeacherOnApprovedLeave(pinned.teacherId, slot.dateIso, leaves) && !alreadyBusy) {
                    result += pinned
                    validPinnedKeys += key
                    totalDutyCount[pinned.teacherId] = (totalDutyCount[pinned.teacherId] ?: 0) + 1
                    dayDutyCount[pinned.teacherId to slot.dateIso] =
                        (dayDutyCount[pinned.teacherId to slot.dateIso] ?: 0) + 1
                }
            }
        }

        for (slot in slots) {
            val dow = LeaveSubDateUtils.dayOfWeekForDate(slot.dateIso)
            for (room in activeRooms) {
                val key = "${slot.dateIso}|${slot.startTime}|${slot.endTime}|${room.id}"
                if (key in validPinnedKeys) continue

                val candidate = eligibleTeachers
                    .filter { t ->
                        val onLeave = isTeacherOnApprovedLeave(t.id, slot.dateIso, leaves)
                        val isOffDay = dow != null && dow in t.weeklyOffDays
                        val busyInOverlap = result.any { d ->
                            d.teacherId == t.id &&
                                d.dateIso == slot.dateIso &&
                                timesOverlap(d.startTime, d.endTime, slot.startTime, slot.endTime)
                        }
                        !onLeave && !isOffDay && !busyInOverlap
                    }
                    .minWithOrNull(
                        compareBy<TeacherProfile>(
                            { totalDutyCount[it.id] ?: 0 },
                            { dayDutyCount[it.id to slot.dateIso] ?: 0 },
                            { it.name.lowercase(Locale.US) }
                        )
                    )

                if (candidate != null) {
                    val duty = ExamInvigilatorDutyRecord(
                        id = ExamInvigilatorDutyRecord.makeDocId(exam.id, slot.dateIso, slot.startTime, room.id),
                        schoolId = exam.schoolId,
                        session = exam.session,
                        examId = exam.id,
                        examTitle = exam.title,
                        dateIso = slot.dateIso,
                        startTime = slot.startTime,
                        endTime = slot.endTime,
                        roomId = room.id,
                        roomName = room.roomName,
                        teacherId = candidate.id,
                        teacherUid = candidate.linkedMemberUid,
                        teacherName = candidate.name,
                        assignedManually = false
                    )
                    result += duty
                    totalDutyCount[candidate.id] = (totalDutyCount[candidate.id] ?: 0) + 1
                    dayDutyCount[candidate.id to slot.dateIso] =
                        (dayDutyCount[candidate.id to slot.dateIso] ?: 0) + 1
                } else {
                    unfilled += slot to room
                }
            }
        }
        return ExamDutyAssignmentResult(duties = result, unfilledSlots = unfilled)
    }

    fun evaluateAdmitCardEligibility(
        exam: ExamScheduleRecord,
        studentsWithDocIds: List<Pair<String, StudentEntity>>,
        duesByStudentDocId: Map<String, Int>,
        seating: ExamSeatingRecord?
    ): List<ExamAdmitCardEligibility> {
        val seatByStudent = seating?.allocations?.associateBy { it.studentDocId }.orEmpty()
        val threshold = exam.withholdAdmitCardAboveDuesRs
        val overrideSet = exam.admitCardOverrideStudentIds.toSet()
        return studentsWithDocIds
            .filter { StudentLifecycle.isActive(it.second) }
            .sortedWith(compareBy<Pair<String, StudentEntity>>({ it.second.section }, { it.second.rollNo }, { it.second.name }))
            .map { (docId, st) ->
                val due = duesByStudentDocId[docId] ?: 0
                val withheld = threshold > 0 && due > threshold
                ExamAdmitCardEligibility(
                    student = st,
                    studentDocId = docId,
                    totalFeeDueRs = due,
                    isWithheldByDues = withheld,
                    isOverriddenByAdmin = docId in overrideSet,
                    seat = seatByStudent[docId]
                )
            }
    }
}
