package com.example.domain

import java.util.Locale

data class TimetableRoomClashItem(
    val day: DayOfWeekCode,
    val slotId: String,
    val roomLabel: String,
    val cellIds: List<String>,
    val classSections: List<String>
)

data class TimetableTeacherClashItem(
    val day: DayOfWeekCode,
    val slotId: String,
    val teacherId: String,
    val teacherName: String,
    val cellIds: List<String>,
    val classSections: List<String>
)

data class TimetableClashAuditReport(
    val teacherClashes: List<TimetableTeacherClashItem> = emptyList(),
    val roomClashes: List<TimetableRoomClashItem> = emptyList()
) {
    val totalClashCount: Int get() = teacherClashes.size + roomClashes.size
    val clashCellIds: Set<String>
        get() = buildSet {
            teacherClashes.forEach { addAll(it.cellIds) }
            roomClashes.forEach { addAll(it.cellIds) }
        }
}

/**
 * D5B-6: Detects Teacher double-bookings and Shared Room clashes per `(school, session, day, slot)`
 * cleanly on pure-Kotlin models without touching Room v7 schema.
 */
object TimetableRoomClashEngine {

    fun roomSlotKey(className: String, section: String, day: DayOfWeekCode, slotId: String): String =
        "${className.trim().uppercase(Locale.US)}|${section.trim().uppercase(Locale.US)}|${day.wireValue}|${slotId.trim()}"

    fun detectClashes(
        cells: List<TimetableCell>,
        schoolDocId: String,
        session: String,
        roomAssignments: Map<String, String>
    ): TimetableClashAuditReport {
        val scopedCells = cells.filter {
            it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
        }
        if (scopedCells.isEmpty()) return TimetableClashAuditReport()

        val teacherClashes = ArrayList<TimetableTeacherClashItem>()
        scopedCells
            .filter { it.teacherId.isNotBlank() }
            .groupBy { Triple(it.day, it.slotId, it.teacherId.trim()) }
            .forEach { (key, group) ->
                val distinctSections = group.map { it.classSectionLabel }.distinct()
                if (group.size > 1 && distinctSections.size > 1) {
                    teacherClashes.add(
                        TimetableTeacherClashItem(
                            day = key.first,
                            slotId = key.second,
                            teacherId = key.third,
                            teacherName = group.firstOrNull { it.teacherName.isNotBlank() }?.teacherName ?: key.third,
                            cellIds = group.map { it.id },
                            classSections = distinctSections.sorted()
                        )
                    )
                }
            }

        val roomClashes = ArrayList<TimetableRoomClashItem>()
        if (roomAssignments.isNotEmpty()) {
            val normalizedRooms = roomAssignments.entries.associate { (k, v) ->
                k.trim().uppercase(Locale.US) to v.trim()
            }
            val roomGrouped = HashMap<Triple<DayOfWeekCode, String, String>, MutableList<Pair<TimetableCell, String>>>()
            scopedCells.forEach { cell ->
                val lookupKey = roomSlotKey(cell.className, cell.section, cell.day, cell.slotId).uppercase(Locale.US)
                val assignedRoom = normalizedRooms[lookupKey]?.takeIf { it.isNotBlank() } ?: return@forEach
                val normRoom = assignedRoom.uppercase(Locale.US)
                roomGrouped.getOrPut(Triple(cell.day, cell.slotId, normRoom)) { ArrayList() }
                    .add(cell to assignedRoom)
            }
            roomGrouped.forEach { (key, entries) ->
                val distinctSections = entries.map { it.first.classSectionLabel }.distinct()
                if (entries.size > 1 && distinctSections.size > 1) {
                    roomClashes.add(
                        TimetableRoomClashItem(
                            day = key.first,
                            slotId = key.second,
                            roomLabel = entries.first().second,
                            cellIds = entries.map { it.first.id },
                            classSections = distinctSections.sorted()
                        )
                    )
                }
            }
        }

        return TimetableClashAuditReport(
            teacherClashes = teacherClashes.sortedWith(compareBy({ it.day.sortOrder }, { it.slotId })),
            roomClashes = roomClashes.sortedWith(compareBy({ it.day.sortOrder }, { it.roomLabel }))
        )
    }

    fun formatFooterSummary(report: TimetableClashAuditReport): String {
        if (report.totalClashCount == 0) return ""
        val parts = buildList {
            if (report.teacherClashes.isNotEmpty()) add("${report.teacherClashes.size} teacher clash(es)")
            if (report.roomClashes.isNotEmpty()) add("${report.roomClashes.size} room clash(es)")
        }
        return "Alerts: ${parts.joinToString(", ")}"
    }
}
