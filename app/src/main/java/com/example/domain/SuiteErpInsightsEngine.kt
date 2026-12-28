package com.example.domain

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import java.security.MessageDigest
import java.util.Locale

data class AttendanceRiskRow(
    val studentId: Long,
    val studentName: String,
    val classLabel: String,
    val presentEquivalent: Double,
    val totalMarkedDays: Int,
    val percentage: Double,
    val severity: RiskSeverity
) {
    enum class RiskSeverity { CRITICAL, WATCHLIST }
}

data class QuickSubjectSnapshot(
    val subjectName: String,
    val averageRawScore: Double,
    val entriesCount: Int
)

data class QuickTopperEntry(
    val studentName: String,
    val classLabel: String,
    val totalScore: Double,
    val entriesCount: Int
)

data class QuickTestSeriesSnapshot(
    val totalStudentsScored: Int,
    val subjects: List<QuickSubjectSnapshot>,
    val weakestSubject: QuickSubjectSnapshot?,
    val toppers: List<QuickTopperEntry>
)

data class SuiteHealthSummary(
    val collectionRatePct: Int,
    val healthyAttendancePct: Int,
    val marksCoveragePct: Int
)

/**
 * Pure-Kotlin ERP insights engine powering Main App's Round 4 ERP Command Studio:
 * - Attendance Risk Radar (<75% critical, <85% watchlist)
 * - Bilingual Fee Defaulter WhatsApp/SMS reminder drafts
 * - Smart PTM slot schedule generator for Parent App publishing
 * - Deterministic daily Campus Gate Pickup verification code (matches Parent App offline)
 * - Quick Batch/Class marks snapshot across School, Academy & Coaching modes
 */
object SuiteErpInsightsEngine {

    fun computeAttendanceRisks(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        sheets: List<StudentAttendanceSheet>,
        activeSchoolDocId: String,
        activeSession: String
    ): List<AttendanceRiskRow> {
        if (sheets.isEmpty() || students.isEmpty()) return emptyList()
        val scopedSheets = sheets.filter { sheet ->
            (activeSchoolDocId.isBlank() || sheet.schoolId == activeSchoolDocId) &&
                (activeSession.isBlank() || sheet.session.equals(activeSession, ignoreCase = true))
        }
        if (scopedSheets.isEmpty()) return emptyList()

        val acc = mutableMapOf<String, Pair<Double, Int>>()
        for (sheet in scopedSheets) {
            for ((docId, entry) in sheet.entries) {
                val cur = acc[docId] ?: (0.0 to 0)
                acc[docId] = (cur.first + entry.status.weight) to (cur.second + 1)
            }
        }

        val risks = mutableListOf<AttendanceRiskRow>()
        for (student in students) {
            val docId = studentDocIdByLongId[student.id] ?: continue
            val (presentEq, totalDays) = acc[docId] ?: continue
            if (totalDays <= 0) continue
            val pct = (presentEq / totalDays.toDouble()) * 100.0
            val severity = when {
                pct < 75.0 -> AttendanceRiskRow.RiskSeverity.CRITICAL
                pct < 85.0 -> AttendanceRiskRow.RiskSeverity.WATCHLIST
                else -> continue
            }
            risks += AttendanceRiskRow(
                studentId = student.id,
                studentName = student.name,
                classLabel = listOf(student.className, student.section).filter { it.isNotBlank() }.joinToString("-"),
                presentEquivalent = presentEq,
                totalMarkedDays = totalDays,
                percentage = pct,
                severity = severity
            )
        }
        return risks.sortedBy { it.percentage }
    }

    fun buildFeeReminderMessage(
        schoolName: String,
        studentName: String,
        classLabel: String,
        dueRupees: Int,
        dueMonths: List<String>,
        upiId: String,
        isHindi: Boolean
    ): String {
        val cleanSchool = schoolName.ifBlank { "Campus" }
        val monthsNote = if (dueMonths.isNotEmpty()) {
            dueMonths.take(4).joinToString(", ")
        } else {
            if (isHindi) "चालू सत्र" else "Current Session"
        }
        val upiPart = upiId.trim().takeIf { it.contains("@") }?.let { vpa ->
            if (isHindi) "\nUPI से भुगतान करें: $vpa" else "\nPay via UPI: $vpa"
        }.orEmpty()
        return if (isHindi) {
            "नमस्ते अभिभावक,\n$cleanSchool से सूचना: $studentName ($classLabel) की ₹$dueRupees फ़ीस ($monthsNote) लंबित है। कृपया शीघ्र भुगतान कर रसीद प्राप्त करें।$upiPart\nधन्यवाद।"
        } else {
            "Dear Parent,\nFee reminder from $cleanSchool: ₹$dueRupees is pending for $studentName ($classLabel) for $monthsNote. Please clear the dues at the school desk or online.$upiPart\nThank you."
        }
    }

    fun buildAttendanceRiskAdvisory(
        schoolName: String,
        row: AttendanceRiskRow,
        isHindi: Boolean
    ): String {
        val pctText = String.format(Locale.US, "%.1f", row.percentage)
        return if (isHindi) {
            "उपस्थिति सूचना — $schoolName\n${row.studentName} (${row.classLabel}) की वर्तमान उपस्थिति $pctText% (${row.totalMarkedDays} में से ${String.format(Locale.US, "%.1f", row.presentEquivalent)} दिन) है। परीक्षा पात्रता के लिए न्यूनतम 75% उपस्थिति आवश्यक है। कृपया नियमित उपस्थिति सुनिश्चित करें।"
        } else {
            "Attendance Advisory — $schoolName\n${row.studentName} (${row.classLabel}) currently has $pctText% attendance (${String.format(Locale.US, "%.1f", row.presentEquivalent)}/${row.totalMarkedDays} days). Minimum 75% attendance is recommended for exam eligibility. Please contact the class teacher if support is needed."
        }
    }

    fun buildPtmScheduleNotice(
        schoolName: String,
        dateIso: String,
        startHour24: Int,
        startMinute: Int,
        slotMinutes: Int,
        slotsCount: Int,
        venueOrBatch: String,
        isHindi: Boolean
    ): String {
        val safeSlot = slotMinutes.coerceIn(5, 60)
        val safeCount = slotsCount.coerceIn(1, 24)
        val cleanVenue = venueOrBatch.trim().ifBlank { if (isHindi) "मुख्य परिसर" else "Main Campus" }
        val lines = mutableListOf<String>()
        lines += if (isHindi) {
            "अभिभावक-शिक्षक बैठक (PTM) समय-सारिणी — ${schoolName.ifBlank { "कैंपस" }}"
        } else {
            "PTM Slot Schedule — ${schoolName.ifBlank { "Campus" }}"
        }
        lines += "${if (isHindi) "तिथि" else "Date"}: ${dateIso.trim().ifBlank { "TBD" }} | ${if (isHindi) "स्थान/बैच" else "Venue/Batch"}: $cleanVenue"
        val baseTotalMinutes = startHour24.coerceIn(6, 20) * 60 + startMinute.coerceIn(0, 59)
        for (i in 0 until safeCount) {
            val fromM = baseTotalMinutes + i * safeSlot
            val toM = fromM + safeSlot
            val fromStr = String.format(Locale.US, "%02d:%02d", (fromM / 60) % 24, fromM % 60)
            val toStr = String.format(Locale.US, "%02d:%02d", (toM / 60) % 24, toM % 60)
            lines += "• Slot ${i + 1}: $fromStr – $toStr"
        }
        lines += if (isHindi) {
            "कृपया Messenger -> Feedback & Leave में अपना पसंदीदा स्लॉट लिखकर भेजें।"
        } else {
            "Please reply with your preferred slot via Messenger -> Feedback & Leave."
        }
        return lines.joinToString("\n")
    }

    /**
     * Generates a deterministic 4-char daily Campus Gate Pickup code (`GP-XXXX`)
     * shared identically by Main App and Parent App without requiring network state.
     */
    fun buildCampusGatePassCode(studentKey: String, dateIso: String): String {
        val seed = "${studentKey.trim().uppercase(Locale.US)}|${dateIso.trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = buildString(4) {
            for (i in 0 until 4) {
                val b = digest[i].toInt() and 0xFF
                append(alphabet[b % alphabet.length])
            }
        }
        return "GP-$code"
    }

    fun computeQuickTestSeriesSnapshot(
        students: List<StudentEntity>,
        marks: List<MarkEntity>
    ): QuickTestSeriesSnapshot {
        if (students.isEmpty() || marks.isEmpty()) {
            return QuickTestSeriesSnapshot(0, emptyList(), null, emptyList())
        }
        val studentById = students.associateBy { it.id }
        val subjectSums = mutableMapOf<String, Pair<Double, Int>>()
        val studentSums = mutableMapOf<Long, Pair<Double, Int>>()

        for (mark in marks) {
            if (mark.studentId !in studentById) continue
            val value = mark.rawValue.trim().toDoubleOrNull() ?: continue
            if (!value.isFinite() || value < 0.0) continue
            val sKey = mark.subjectName.trim().ifBlank { "General" }
            val sCur = subjectSums[sKey] ?: (0.0 to 0)
            subjectSums[sKey] = (sCur.first + value) to (sCur.second + 1)

            val stCur = studentSums[mark.studentId] ?: (0.0 to 0)
            studentSums[mark.studentId] = (stCur.first + value) to (stCur.second + 1)
        }

        val subjects = subjectSums.map { (name, pair) ->
            QuickSubjectSnapshot(
                subjectName = name,
                averageRawScore = pair.first / pair.second.toDouble(),
                entriesCount = pair.second
            )
        }.sortedByDescending { it.averageRawScore }

        val toppers = studentSums.mapNotNull { (stuId, pair) ->
            val stu = studentById[stuId] ?: return@mapNotNull null
            val label = listOf(stu.className, stu.section).filter { it.isNotBlank() }.joinToString("-")
            QuickTopperEntry(
                studentName = stu.name,
                classLabel = label,
                totalScore = pair.first,
                entriesCount = pair.second
            )
        }.sortedByDescending { it.totalScore }.take(3)

        return QuickTestSeriesSnapshot(
            totalStudentsScored = studentSums.size,
            subjects = subjects,
            weakestSubject = subjects.minByOrNull { it.averageRawScore },
            toppers = toppers
        )
    }

    fun buildTestSeriesShareText(
        schoolName: String,
        environmentLabel: String,
        snapshot: QuickTestSeriesSnapshot,
        isHindi: Boolean
    ): String = buildString {
        appendLine("${schoolName.ifBlank { "Campus" }} — ${if (isHindi) "परीक्षा / बैच विश्लेषण" else "$environmentLabel Test Snapshot"}")
        appendLine("${if (isHindi) "मूल्यांकित छात्र" else "Students Scored"}: ${snapshot.totalStudentsScored}")
        snapshot.weakestSubject?.let { weak ->
            appendLine(
                "${if (isHindi) "फोकस विषय" else "Needs Focus Subject"}: ${weak.subjectName} (${String.format(Locale.US, "%.1f", weak.averageRawScore)} avg)"
            )
        }
        if (snapshot.toppers.isNotEmpty()) {
            appendLine(if (isHindi) "शीर्ष 3 प्रदर्शन:" else "Top 3 Performers:")
            snapshot.toppers.forEachIndexed { idx, t ->
                appendLine("  ${idx + 1}. ${t.studentName} (${t.classLabel}) — ${String.format(Locale.US, "%.1f", t.totalScore)}")
            }
        }
    }.trim()

    fun computeSuiteHealthSummary(
        totalStudents: Int,
        studentsWithDuesCount: Int,
        attendanceRiskCount: Int,
        scoredStudentsCount: Int
    ): SuiteHealthSummary {
        val safeTotal = totalStudents.coerceAtLeast(0)
        if (safeTotal == 0) return SuiteHealthSummary(100, 100, 0)
        val duesClearPct = (((safeTotal - studentsWithDuesCount).coerceIn(0, safeTotal)) * 100.0 / safeTotal).toInt().coerceIn(0, 100)
        val attHealthyPct = (((safeTotal - attendanceRiskCount).coerceIn(0, safeTotal)) * 100.0 / safeTotal).toInt().coerceIn(0, 100)
        val marksPct = ((scoredStudentsCount.coerceIn(0, safeTotal)) * 100.0 / safeTotal).toInt().coerceIn(0, 100)
        return SuiteHealthSummary(
            collectionRatePct = duesClearPct,
            healthyAttendancePct = attHealthyPct,
            marksCoveragePct = marksPct
        )
    }
}
