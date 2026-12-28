package com.example

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import com.example.domain.AttendanceRiskRow
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.SuiteErpInsightsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuiteErpInsightsEngineTest {

    private fun student(id: Long, name: String, cls: String = "10", sec: String = "A") = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-27",
        admNo = "ADM$id",
        name = name,
        fatherName = "Parent $id",
        motherName = "Mother $id",
        dob = "2012-01-01",
        mobile = "9876543210",
        address = "Campus Road",
        className = cls,
        section = sec,
        rollNo = id.toInt(),
    )

    @Test
    fun attendanceRisksClassifyCriticalAndWatchlistAccurately() {
        val students = listOf(student(1, "Aarav"), student(2, "Diya"), student(3, "Kabir"))
        val docMap = mapOf(1L to "s1", 2L to "s2", 3L to "s3")
        val sheets = (1..5).map { d ->
            StudentAttendanceSheet(
                id = "sheet_$d",
                schoolId = "sch1",
                session = "2026-27",
                className = "10",
                section = "A",
                date = "2026-12-0$d",
                entries = mapOf(
                    "s1" to StudentAttendanceEntry(if (d <= 2) StudentAttendanceStatus.PRESENT else StudentAttendanceStatus.ABSENT), // 40%
                    "s2" to StudentAttendanceEntry(if (d <= 4) StudentAttendanceStatus.PRESENT else StudentAttendanceStatus.ABSENT), // 80%
                    "s3" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT), // 100%
                ),
            )
        }

        val risks = SuiteErpInsightsEngine.computeAttendanceRisks(students, docMap, sheets, "sch1", "2026-27")
        assertEquals(2, risks.size)
        assertEquals("Aarav", risks[0].studentName)
        assertEquals(AttendanceRiskRow.RiskSeverity.CRITICAL, risks[0].severity)
        assertEquals("Diya", risks[1].studentName)
        assertEquals(AttendanceRiskRow.RiskSeverity.WATCHLIST, risks[1].severity)
    }

    @Test
    fun feeReminderAndPtmNoticeIncludeRequiredDetails() {
        val reminder = SuiteErpInsightsEngine.buildFeeReminderMessage(
            schoolName = "Sunrise Academy",
            studentName = "Riya",
            classLabel = "9-B",
            dueRupees = 2400,
            dueMonths = listOf("Nov", "Dec"),
            upiId = "sunrise@upi",
            isHindi = false,
        )
        assertTrue(reminder.contains("Sunrise Academy"))
        assertTrue(reminder.contains("₹2400"))
        assertTrue(reminder.contains("sunrise@upi"))

        val ptm = SuiteErpInsightsEngine.buildPtmScheduleNotice(
            schoolName = "Sunrise Academy",
            dateIso = "2026-12-30",
            startHour24 = 9,
            startMinute = 0,
            slotMinutes = 15,
            slotsCount = 4,
            venueOrBatch = "Room 101",
            isHindi = false,
        )
        assertTrue(ptm.contains("Slot 1: 09:00 – 09:15"))
        assertTrue(ptm.contains("Slot 4: 09:45 – 10:00"))
    }

    @Test
    fun campusGatePassCodeIsDeterministicAndMatchesDate() {
        val c1 = SuiteErpInsightsEngine.buildCampusGatePassCode("adm101", "2026-12-27")
        val c2 = SuiteErpInsightsEngine.buildCampusGatePassCode("ADM101", "2026-12-27")
        val c3 = SuiteErpInsightsEngine.buildCampusGatePassCode("ADM101", "2026-12-28")
        assertTrue(c1.startsWith("GP-") && c1.length == 7)
        assertEquals(c1, c2)
        assertNotEquals(c1, c3)
    }

    @Test
    fun quickTestSeriesSnapshotFindsWeakestSubjectAndToppers() {
        val students = listOf(student(1, "Asha"), student(2, "Rohan"))
        val marks = listOf(
            MarkEntity(1, "Maths", "UT1", "90"),
            MarkEntity(1, "Physics", "UT1", "50"),
            MarkEntity(2, "Maths", "UT1", "80"),
            MarkEntity(2, "Physics", "UT1", "40"),
        )
        val snap = SuiteErpInsightsEngine.computeQuickTestSeriesSnapshot(students, marks)
        assertEquals(2, snap.totalStudentsScored)
        assertEquals("Physics", snap.weakestSubject?.subjectName)
        assertEquals("Asha", snap.toppers.first().studentName)
    }

    @Test
    fun suiteHealthSummaryComputesBoundedPercentagesSafely() {
        val zero = SuiteErpInsightsEngine.computeSuiteHealthSummary(0, 0, 0, 0)
        assertEquals(100, zero.collectionRatePct)
        assertEquals(100, zero.healthyAttendancePct)
        assertEquals(0, zero.marksCoveragePct)

        val real = SuiteErpInsightsEngine.computeSuiteHealthSummary(
            totalStudents = 10,
            studentsWithDuesCount = 3,
            attendanceRiskCount = 2,
            scoredStudentsCount = 8,
        )
        assertEquals(70, real.collectionRatePct)
        assertEquals(80, real.healthyAttendancePct)
        assertEquals(80, real.marksCoveragePct)
    }
}
