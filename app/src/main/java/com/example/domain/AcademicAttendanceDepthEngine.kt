package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

data class ConsecutiveAbsenteeAlert(
    val student: StudentEntity,
    val studentDocId: String,
    val consecutiveWorkingDays: Int,
    val streakStartDate: String,
    val streakEndDate: String,
    val includesSectionSwitch: Boolean,
    val sectionsInvolved: List<String>
)

enum class BusClassMismatchKind(val labelEn: String, val labelHi: String) {
    BUS_BOARDED_CLASS_ABSENT(
        "Boarded bus but marked Absent in class",
        "बस में चढ़ा पर कक्षा में अनुपस्थित दर्ज"
    ),
    CLASS_PRESENT_BUS_NOT_BOARDED(
        "Present in class but Bus Not Boarded / Absent",
        "कक्षा में उपस्थित पर बस बोर्डिंग अनुपस्थित"
    )
}

data class ChildBusBoardingSnapshot(
    val studentDocId: String,
    val date: String,
    val busStatus: String, // ChildBusStatusContract constants
    val shiftCode: String = "M"
)

data class ClassroomBusMismatchAlert(
    val student: StudentEntity,
    val studentDocId: String,
    val date: String,
    val attendanceStatus: StudentAttendanceStatus,
    val busStatus: String,
    val kind: BusClassMismatchKind
)

/**
 * D5B-5: Consecutive working-day absentee streak detector (resilient across RC-11 mid-month section switches
 * and weekends/holidays) + Classroom-vs-Transport boarding mismatch evaluator.
 */
object AcademicAttendanceDepthEngine {

    fun detectConsecutiveAbsenteeStreaks(
        sheets: List<StudentAttendanceSheet>,
        calendar: SchoolCalendarConfig,
        schoolId: String,
        session: String,
        students: List<StudentEntity>,
        studentDocIdResolver: (StudentEntity) -> String,
        minStreakDays: Int = 3
    ): List<ConsecutiveAbsenteeAlert> {
        val threshold = minStreakDays.coerceAtLeast(2)
        if (sheets.isEmpty() || students.isEmpty()) return emptyList()

        // Deduplicate per date across all sections by (studentDocId, date) picking latest clientEditedAtMs
        // so RC-11 mid-month section transfers retain continuity without resetting the streak.
        data class DayObs(
            val date: String,
            val epochDay: Int,
            val status: StudentAttendanceStatus,
            val section: String,
            val editedAtMs: Long,
            val sheetId: String
        )

        val perStudentByDate = HashMap<String, MutableMap<String, DayObs>>()
        for (sheet in sheets) {
            if (sheet.schoolId != schoolId || !sheet.session.equals(session, ignoreCase = true)) continue
            if (!SchoolCalendarEngine.isWorkingDay(calendar, sheet.date)) continue
            val epoch = SchoolCalendarEngine.epochDayFromIso(sheet.date)
            for ((stuDocId, entry) in sheet.entries) {
                val map = perStudentByDate.getOrPut(stuDocId) { HashMap() }
                val prev = map[sheet.date]
                if (prev == null ||
                    sheet.clientEditedAtMs > prev.editedAtMs ||
                    (sheet.clientEditedAtMs == prev.editedAtMs && sheet.id > prev.sheetId)
                ) {
                    map[sheet.date] = DayObs(
                        date = sheet.date,
                        epochDay = epoch,
                        status = entry.status,
                        section = "${sheet.className}-${sheet.section}",
                        editedAtMs = sheet.clientEditedAtMs,
                        sheetId = sheet.id
                    )
                }
            }
        }

        val alerts = ArrayList<ConsecutiveAbsenteeAlert>()
        for (student in students) {
            if (StudentLifecycle.isArchived(student)) continue
            val docId = studentDocIdResolver(student)
            if (docId.isBlank()) continue
            val observations = perStudentByDate[docId]?.values
                ?.sortedByDescending { it.epochDay }
                ?: continue
            if (observations.isEmpty()) continue

            // Walk backward from the latest observed working day for this student.
            var count = 0
            var endDate = ""
            var startDate = ""
            val sections = LinkedHashSet<String>()
            for (obs in observations) {
                if (obs.status == StudentAttendanceStatus.ABSENT) {
                    if (count == 0) endDate = obs.date
                    startDate = obs.date
                    count++
                    sections.add(obs.section)
                } else {
                    break
                }
            }
            if (count >= threshold) {
                alerts.add(
                    ConsecutiveAbsenteeAlert(
                        student = student,
                        studentDocId = docId,
                        consecutiveWorkingDays = count,
                        streakStartDate = startDate,
                        streakEndDate = endDate,
                        includesSectionSwitch = sections.size > 1,
                        sectionsInvolved = sections.toList().reversed()
                    )
                )
            }
        }
        return alerts.sortedWith(
            compareByDescending<ConsecutiveAbsenteeAlert> { it.consecutiveWorkingDays }
                .thenBy { it.student.className }
                .thenBy { it.student.section }
                .thenBy { it.student.rollNo }
        )
    }

    fun detectClassroomBusMismatches(
        dateIso: String,
        sheetsForSchool: List<StudentAttendanceSheet>,
        boardingSnapshots: List<ChildBusBoardingSnapshot>,
        students: List<StudentEntity>,
        studentDocIdResolver: (StudentEntity) -> String
    ): List<ClassroomBusMismatchAlert> {
        if (boardingSnapshots.isEmpty() || sheetsForSchool.isEmpty()) return emptyList()
        val boardingByStu = boardingSnapshots
            .filter { it.date == dateIso }
            .associateBy { it.studentDocId }
        if (boardingByStu.isEmpty()) return emptyList()

        val entryByStu = HashMap<String, StudentAttendanceStatus>()
        sheetsForSchool.filter { it.date == dateIso }.forEach { sheet ->
            sheet.entries.forEach { (stuDocId, entry) ->
                entryByStu[stuDocId] = entry.status
            }
        }

        val alerts = ArrayList<ClassroomBusMismatchAlert>()
        for (st in students) {
            if (StudentLifecycle.isArchived(st) || !st.usesTransport) continue
            val docId = studentDocIdResolver(st)
            val bus = boardingByStu[docId] ?: continue
            val attStatus = entryByStu[docId] ?: continue
            val normBus = bus.busStatus.trim().uppercase(Locale.US)
            when {
                normBus == ChildBusStatusContract.STATUS_BOARDED && attStatus == StudentAttendanceStatus.ABSENT -> {
                    alerts.add(
                        ClassroomBusMismatchAlert(
                            student = st,
                            studentDocId = docId,
                            date = dateIso,
                            attendanceStatus = attStatus,
                            busStatus = normBus,
                            kind = BusClassMismatchKind.BUS_BOARDED_CLASS_ABSENT
                        )
                    )
                }
                normBus in setOf(ChildBusStatusContract.STATUS_NOT_BOARDED, ChildBusStatusContract.STATUS_ABSENT) &&
                    attStatus == StudentAttendanceStatus.PRESENT -> {
                    alerts.add(
                        ClassroomBusMismatchAlert(
                            student = st,
                            studentDocId = docId,
                            date = dateIso,
                            attendanceStatus = attStatus,
                            busStatus = normBus,
                            kind = BusClassMismatchKind.CLASS_PRESENT_BUS_NOT_BOARDED
                        )
                    )
                }
            }
        }
        return alerts.sortedBy { it.student.rollNo }
    }
}
