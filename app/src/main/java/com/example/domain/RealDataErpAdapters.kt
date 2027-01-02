package com.example.domain

import com.example.data.MarkEntity
import com.example.data.StudentEntity

/**
 * Pure real-data adapters connecting SchoolUiState entities directly to:
 * - LocalArchive3YrSheet (Students, Fee Receipts, Attendance Sheets, Marks, Gate Passes)
 * - IndianErp2026StudioSheet (Real Teachers/Leaves/Substitutions/Timetable, Attendance Risk, APAAR rows)
 * - AiCallingStudioSheet (Real Fee-Due queue from issued receipts with balanceDueOnReceipt > 0)
 *
 * Zero duplicate storage schemas; reads existing models as single source of truth.
 */
data class AiFeeDueQueueItem(
    val studentId: String,
    val studentName: String,
    val classLabel: String,
    val balanceDueInr: Int,
    val receiptNumber: String,
    val receiptDateIso: String,
    val guardianMobile: String = ""
)

object RealDataErpAdapters {

    private const val DAY_MS = 86_400_000L

    fun buildLocalArchiveRecords(
        students: List<StudentEntity>,
        feeReceipts: List<FeeReceiptRecord>,
        attendanceSheets: List<StudentAttendanceSheet>,
        marks: List<MarkEntity>,
        gatePasses: List<GatePassRecord>,
        nowMs: Long,
        maxPerCategory: Int = 60
    ): List<LocalArchiveRecord> = buildList {
        val studentById = students.associateBy { it.id }

        students.take(maxPerCategory).forEach { s ->
            val ts = SchoolCalendarEngine.epochDayFromIso(s.admissionDate)
                .takeIf { it > 0 }
                ?.let { it.toLong() * DAY_MS }
                ?: nowMs
            add(
                LocalArchiveRecord(
                    id = "stu_${s.id}",
                    category = "STUDENT",
                    title = s.name,
                    subtitle = "${s.className} ${s.section} · Roll ${s.rollNo}".trim(),
                    amountInr = 0,
                    recordedAtMs = ts,
                    payloadNote = s.admNo.takeIf { it.isNotBlank() }?.let { "Adm: $it" }.orEmpty()
                )
            )
        }

        feeReceipts.take(maxPerCategory).forEach { r ->
            val ts = r.issuedAtMs.takeIf { it > 0L }
                ?: (SchoolCalendarEngine.epochDayFromIso(r.receiptDateIso).takeIf { it > 0 }?.let { it.toLong() * DAY_MS } ?: nowMs)
            add(
                LocalArchiveRecord(
                    id = "rcpt_${r.id}",
                    category = "RECEIPT",
                    title = "${r.receiptNumber} · ${r.studentName}",
                    subtitle = "${r.className} ${r.section} · ${r.receiptDateIso} · Paid ₹${r.amountPaid} / Due ₹${r.balanceDueOnReceipt}".trim(),
                    amountInr = r.netPayableAmount,
                    recordedAtMs = ts,
                    payloadNote = r.status.name
                )
            )
        }

        attendanceSheets.take(maxPerCategory).forEach { sheet ->
            val ts = sheet.clientEditedAtMs.takeIf { it > 0L }
                ?: (sheet.dateEpochDay.takeIf { it > 0 }?.let { it.toLong() * DAY_MS } ?: nowMs)
            add(
                LocalArchiveRecord(
                    id = "att_${sheet.id.ifBlank { "${sheet.date}_${sheet.className}_${sheet.section}" }}",
                    category = "ATTENDANCE",
                    title = "${sheet.className} ${sheet.section} · ${sheet.date}".trim(),
                    subtitle = "P:${sheet.presentCount} A:${sheet.absentCount} L:${sheet.leaveCount} / ${sheet.totalStudents}",
                    amountInr = 0,
                    recordedAtMs = ts
                )
            )
        }

        marks.take(maxPerCategory).forEachIndexed { idx, m ->
            val sName = studentById[m.studentId]?.name ?: "Student #${m.studentId}"
            add(
                LocalArchiveRecord(
                    id = "mrk_${m.studentId}_${m.subjectName}_${m.componentKey}_$idx",
                    category = "EXAM",
                    title = "$sName · ${m.subjectName}",
                    subtitle = "${m.componentKey}: ${m.rawValue}",
                    amountInr = 0,
                    recordedAtMs = nowMs
                )
            )
        }

        gatePasses.take(maxPerCategory).forEach { gp ->
            val ts = SchoolCalendarEngine.epochDayFromIso(gp.dateIso)
                .takeIf { it > 0 }
                ?.let { it.toLong() * DAY_MS }
                ?: nowMs
            add(
                LocalArchiveRecord(
                    id = "gp_${gp.id}",
                    category = "NOTE",
                    title = "Gate Pass ${gp.passNumber} · ${gp.studentName}",
                    subtitle = "${gp.dateIso} ${gp.leaveTime} · ${gp.pickupPersonName} (${gp.pickupRelation})".trim(),
                    amountInr = 0,
                    recordedAtMs = ts,
                    payloadNote = gp.reason
                )
            )
        }
    }

    fun buildTeacherAvailabilitySlots(
        teachers: List<TeacherProfile>,
        leaves: List<TeacherLeaveRecord>,
        substitutions: List<SubstitutionRecord>,
        timetableCells: List<TimetableCell>,
        isoDate: String,
        slotId: String = ""
    ): List<TeacherAvailabilitySlot> = teachers.filter { it.active }.map { t ->
        val isAbsent = leaves.any { lv ->
            (lv.teacherId == t.id || lv.teacherName.equals(t.name, ignoreCase = true)) &&
                lv.coversApprovedPeriod(isoDate, slotId)
        }
        val isBusy = slotId.isNotBlank() && timetableCells.any { cell ->
            cell.slotId.equals(slotId, ignoreCase = true) && cell.teacherId == t.id
        }
        val assignedToday = substitutions.count { sub ->
            sub.date == isoDate && sub.substituteTeacherId == t.id
        }
        TeacherAvailabilitySlot(
            teacherName = t.name,
            subjectSpecialty = t.subjects.firstOrNull().orEmpty(),
            isAbsent = isAbsent,
            isBusyThisPeriod = isBusy,
            proxiesAssignedToday = assignedToday
        )
    }

    fun buildAiFeeDueQueue(
        feeReceipts: List<FeeReceiptRecord>,
        limit: Int = 25
    ): List<AiFeeDueQueueItem> = feeReceipts
        .filter { it.status == FeeReceiptStatus.ISSUED }
        .groupBy { it.studentId.ifBlank { "${it.studentName}|${it.className}" } }
        .mapNotNull { (_, group) ->
            val latest = group.maxByOrNull { it.issuedAtMs } ?: return@mapNotNull null
            if (latest.balanceDueOnReceipt <= 0) return@mapNotNull null
            AiFeeDueQueueItem(
                studentId = latest.studentId,
                studentName = latest.studentName,
                classLabel = "${latest.className} ${latest.section}".trim(),
                balanceDueInr = latest.balanceDueOnReceipt,
                receiptNumber = latest.receiptNumber,
                receiptDateIso = latest.receiptDateIso
            )
        }
        .sortedByDescending { it.balanceDueInr }
        .take(limit)

    fun buildStudentRiskAlerts(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        attendanceSheets: List<StudentAttendanceSheet>,
        feeReceipts: List<FeeReceiptRecord>,
        nowMs: Long
    ): List<StudentRiskAlert> {
        val todayDay = (nowMs / DAY_MS).toInt()
        val dueByStudentId = feeReceipts
            .filter { it.status == FeeReceiptStatus.ISSUED && it.balanceDueOnReceipt > 0 }
            .groupBy { it.studentId }

        return students.map { s ->
            val docId = studentDocIdByLongId[s.id].orEmpty().ifBlank { s.id.toString() }
            var totalDays = 0
            var attended = 0.0
            attendanceSheets.forEach { sheet ->
                val entry = sheet.entries[docId] ?: sheet.entries[s.id.toString()] ?: return@forEach
                totalDays++
                attended += entry.status.weight
            }
            val attPct = if (totalDays > 0) ((attended / totalDays.toDouble()) * 100.0).toInt() else 100
            val oldestDue = dueByStudentId[docId]
                ?.minOfOrNull { it.issuedAtMs.takeIf { ms -> ms > 0L } ?: nowMs }
            val overdueDays = if (oldestDue != null) {
                (((nowMs - oldestDue) / DAY_MS).toInt()).coerceAtLeast(0)
            } else {
                0
            }
            IndianErp2026ModulesEngine.evaluateStudentRisk(
                StudentRiskInput(
                    studentName = "${s.name} (${s.className} ${s.section})".trim(),
                    attendancePercent = attPct,
                    priorExamPercent = 0,
                    latestExamPercent = 0,
                    overdueFeeDays = overdueDays.coerceAtMost(365)
                )
            ).also {
                @Suppress("UNUSED_EXPRESSION")
                todayDay
            }
        }.filter { it.severity != "LOW" }
            .sortedBy { if (it.severity == "HIGH") 0 else 1 }
    }

    fun buildApaarSeedRows(students: List<StudentEntity>): List<ApaarUdiseRow> =
        students.take(40).map { s ->
            ApaarUdiseRow(
                studentId = s.admNo.ifBlank { s.id.toString() },
                studentName = s.name,
                className = "${s.className} ${s.section}".trim(),
                apaarId = "",
                penId = "",
                parentConsentGiven = false
            )
        }
}
