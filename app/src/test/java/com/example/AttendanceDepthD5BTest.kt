package com.example

import com.example.data.StudentEntity
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.domain.AcademicAttendanceDepthEngine
import com.example.domain.BusClassMismatchKind
import com.example.domain.CalendarHoliday
import com.example.domain.ChildBusBoardingSnapshot
import com.example.domain.ChildBusStatusContract
import com.example.domain.SchoolCalendarConfig
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceDepthD5BTest {

    @After
    fun tearDown() {
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `attendance_absentee_alerts_enabled defaults true and can be toggled off`() {
        AcademicDepthFlags.resetForTest()
        assertTrue(AcademicDepthFlags.isAttendanceAbsenteeAlertsEnabled())
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(attendanceAbsenteeAlertsEnabled = false))
        assertFalse(AcademicDepthFlags.isAttendanceAbsenteeAlertsEnabled())
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `consecutive absentee streak continues across Sunday holiday and RC-11 mid-month section switch`() {
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(attendanceAbsenteeAlertsEnabled = true))
        val calendar = SchoolCalendarConfig(
            schoolId = "sch_1",
            session = "2026-27",
            holidays = listOf(
                CalendarHoliday(
                    id = "hol_1",
                    name = "2nd Saturday",
                    startDate = "2026-07-11"
                )
            )
        )
        val stu = StudentEntity(
            id = 1L,
            schoolId = 10L,
            session = "2026-27",
            admNo = "A01",
            name = "Rohan",
            fatherName = "Father",
            motherName = "Mother",
            dob = "2015-01-01",
            mobile = "9999999999",
            address = "Lucknow",
            className = "5th",
            section = "B",
            rollNo = 3,
            usesTransport = true
        )
        val resolver: (StudentEntity) -> String = { "stu_1" }

        // Friday 2026-07-10 in Sec A (ABSENT), Saturday 11 holiday, Sunday 12 weekend,
        // Monday 2026-07-13 switched to Sec B (ABSENT), Tuesday 2026-07-14 in Sec B (ABSENT).
        val sheets = listOf(
            StudentAttendanceSheet(
                id = "s1", schoolId = "sch_1", session = "2026-27",
                className = "5th", section = "A", date = "2026-07-10",
                entries = mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT))
            ),
            StudentAttendanceSheet(
                id = "s2", schoolId = "sch_1", session = "2026-27",
                className = "5th", section = "B", date = "2026-07-13",
                entries = mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT))
            ),
            StudentAttendanceSheet(
                id = "s3", schoolId = "sch_1", session = "2026-27",
                className = "5th", section = "B", date = "2026-07-14",
                entries = mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT))
            )
        )

        val alerts = AcademicAttendanceDepthEngine.detectConsecutiveAbsenteeStreaks(
            sheets = sheets,
            calendar = calendar,
            schoolId = "sch_1",
            session = "2026-27",
            students = listOf(stu),
            studentDocIdResolver = resolver,
            minStreakDays = 3
        )
        assertEquals(1, alerts.size)
        assertEquals(3, alerts.first().consecutiveWorkingDays)
        assertEquals("2026-07-10", alerts.first().streakStartDate)
        assertEquals("2026-07-14", alerts.first().streakEndDate)
        assertTrue(alerts.first().includesSectionSwitch)
        assertEquals(listOf("5th-A", "5th-B"), alerts.first().sectionsInvolved)
    }

    @Test
    fun `detects classroom absent vs bus boarded and class present vs bus not boarded mismatches`() {
        val stu1 = StudentEntity(id = 1L, schoolId = 10L, session = "2026-27", admNo = "A1", name = "A", fatherName = "F1", motherName = "M1", dob = "2015-01-01", mobile = "9999999991", address = "Addr1", className = "5th", section = "A", rollNo = 1, usesTransport = true)
        val stu2 = StudentEntity(id = 2L, schoolId = 10L, session = "2026-27", admNo = "A2", name = "B", fatherName = "F2", motherName = "M2", dob = "2015-01-02", mobile = "9999999992", address = "Addr2", className = "5th", section = "A", rollNo = 2, usesTransport = true)
        val stu3 = StudentEntity(id = 3L, schoolId = 10L, session = "2026-27", admNo = "A3", name = "C", fatherName = "F3", motherName = "M3", dob = "2015-01-03", mobile = "9999999993", address = "Addr3", className = "5th", section = "A", rollNo = 3, usesTransport = false)
        val resolver: (StudentEntity) -> String = { "stu_${it.id}" }

        val sheet = StudentAttendanceSheet(
            id = "s_today", schoolId = "sch_1", session = "2026-27",
            className = "5th", section = "A", date = "2026-07-14",
            entries = mapOf(
                "stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT),
                "stu_2" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT),
                "stu_3" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
            )
        )
        val bus = listOf(
            ChildBusBoardingSnapshot("stu_1", "2026-07-14", ChildBusStatusContract.STATUS_BOARDED),
            ChildBusBoardingSnapshot("stu_2", "2026-07-14", ChildBusStatusContract.STATUS_NOT_BOARDED),
            ChildBusBoardingSnapshot("stu_3", "2026-07-14", ChildBusStatusContract.STATUS_NOT_BOARDED)
        )

        val mismatches = AcademicAttendanceDepthEngine.detectClassroomBusMismatches(
            dateIso = "2026-07-14",
            sheetsForSchool = listOf(sheet),
            boardingSnapshots = bus,
            students = listOf(stu1, stu2, stu3),
            studentDocIdResolver = resolver
        )
        assertEquals(2, mismatches.size)
        assertEquals(BusClassMismatchKind.BUS_BOARDED_CLASS_ABSENT, mismatches[0].kind)
        assertEquals(BusClassMismatchKind.CLASS_PRESENT_BUS_NOT_BOARDED, mismatches[1].kind)
    }
}
