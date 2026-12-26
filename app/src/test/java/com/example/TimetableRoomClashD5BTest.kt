package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.DayOfWeekCode
import com.example.domain.TimetableCell
import com.example.domain.TimetableRoomClashEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimetableRoomClashD5BTest {

    @After
    fun tearDown() {
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `master_timetable_clash_enabled defaults true and can be toggled off`() {
        AcademicDepthFlags.resetForTest()
        assertTrue(AcademicDepthFlags.isMasterTimetableClashEnabled())
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(masterTimetableClashEnabled = false))
        assertFalse(AcademicDepthFlags.isMasterTimetableClashEnabled())
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `detects both teacher double-booking and shared room clash across sections`() {
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(masterTimetableClashEnabled = true))
        val prefs = AcademicDepthPrefsStore(ApplicationProvider.getApplicationContext())

        val c1 = TimetableCell(
            id = "c1", schoolId = "sch_1", session = "2026-27",
            className = "9th", section = "A", day = DayOfWeekCode.MON,
            slotId = "p2", subjectName = "SCIENCE", teacherId = "t1", teacherName = "A. Sharma"
        )
        val c2 = TimetableCell(
            id = "c2", schoolId = "sch_1", session = "2026-27",
            className = "10th", section = "A", day = DayOfWeekCode.MON,
            slotId = "p2", subjectName = "PHYSICS", teacherId = "t1", teacherName = "A. Sharma"
        )
        val c3 = TimetableCell(
            id = "c3", schoolId = "sch_1", session = "2026-27",
            className = "8th", section = "B", day = DayOfWeekCode.TUE,
            slotId = "p3", subjectName = "COMPUTER", teacherId = "t2", teacherName = "R. Verma"
        )
        val c4 = TimetableCell(
            id = "c4", schoolId = "sch_1", session = "2026-27",
            className = "7th", section = "A", day = DayOfWeekCode.TUE,
            slotId = "p3", subjectName = "IT", teacherId = "t3", teacherName = "S. Roy"
        )

        val roomMap = mapOf(
            TimetableRoomClashEngine.roomSlotKey("8th", "B", DayOfWeekCode.TUE, "p3") to "Computer Lab",
            TimetableRoomClashEngine.roomSlotKey("7th", "A", DayOfWeekCode.TUE, "p3") to "computer lab"
        )
        prefs.saveTimetableRoomAssignments("org_1", "sch_1", "2026-27", roomMap)
        val loadedRooms = prefs.loadTimetableRoomAssignments("org_1", "sch_1", "2026-27")

        val report = TimetableRoomClashEngine.detectClashes(
            cells = listOf(c1, c2, c3, c4),
            schoolDocId = "sch_1",
            session = "2026-27",
            roomAssignments = loadedRooms
        )
        assertEquals(1, report.teacherClashes.size)
        assertEquals(1, report.roomClashes.size)
        assertEquals(2, report.totalClashCount)
        assertTrue(report.clashCellIds.containsAll(listOf("c1", "c2", "c3", "c4")))
        val footer = TimetableRoomClashEngine.formatFooterSummary(report)
        assertTrue(footer.contains("1 teacher clash"))
        assertTrue(footer.contains("1 room clash"))
    }
}
