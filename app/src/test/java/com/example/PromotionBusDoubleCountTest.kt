package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryEngine
import com.example.domain.BusViewerBuildInput
import com.example.domain.BusViewerEngine
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * TASK D6-1 — Verifies the session-promotion double-count fix in `BusSummaryEngine` and
 * `BusViewerEngine` behind `promotion_continuity_v2_enabled` (`filterByActiveSession`).
 */
class PromotionBusDoubleCountTest {

    private val nowMs = 1_796_800_000_000L

    private val route = TransportRouteRecord(
        id = "bus_r1",
        schoolId = "sch_1",
        routeName = "North Route",
        vehicleNumber = "UP32 AB 1234",
        vehicleType = "Bus",
        seatCapacity = 40,
        stops = listOf(TransportStop("s1", "Station Road", "07:30", 600)),
        active = true
    )

    private val oldSessionStudent = StudentEntity(
        id = 101L,
        schoolId = 1L,
        session = "2025-2026",
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-05-01",
        mobile = "9811100001",
        address = "Station Road",
        className = "4",
        section = "A",
        rollNo = 12,
        usesTransport = true,
        transportRouteId = "bus_r1",
        transportRouteName = "North Route",
        transportStopId = "s1",
        transportStopName = "Station Road",
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private val promotedNewSessionStudent = oldSessionStudent.copy(
        id = 201L,
        session = "2026-2027",
        className = "5",
        section = "B",
        rollNo = 7,
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private val docIds = mapOf(
        101L to "stu_old_2025",
        201L to "stu_new_2026"
    )

    @Test
    fun busSummaryEngine_flagOn_doesNotDoubleCountPromotedStudentInActiveSession() {
        val summary = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = SchoolEntity(id = 1L, name = "Demo Public School"),
                route = route,
                allSchoolStudents = listOf(oldSessionStudent, promotedNewSessionStudent),
                studentDocIdByLongId = docIds,
                nowMs = nowMs,
                activeSession = "2026-2027",
                filterByActiveSession = true
            )
        )

        assertEquals(
            "Promoted student must only be counted once in bus summary roster",
            1,
            summary.studentCount
        )
        assertEquals(
            "Promoted student must only contribute one childKey",
            listOf("stu_new_2026"),
            summary.childKeys
        )
    }

    @Test
    fun busSummaryEngine_flagOff_preservesLegacyBehaviourUnchanged() {
        val summary = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = SchoolEntity(id = 1L, name = "Demo Public School"),
                route = route,
                allSchoolStudents = listOf(oldSessionStudent, promotedNewSessionStudent),
                studentDocIdByLongId = docIds,
                nowMs = nowMs,
                activeSession = "2026-2027",
                filterByActiveSession = false
            )
        )

        assertEquals(2, summary.studentCount)
        assertEquals(listOf("stu_new_2026", "stu_old_2025"), summary.childKeys.sorted())
    }

    @Test
    fun busViewerEngine_flagOn_onlyIncludesGuardiansOfActiveSessionStudent() {
        val viewers = BusViewerEngine.buildViewers(
            BusViewerBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                route = route,
                allSchoolStudents = listOf(oldSessionStudent, promotedNewSessionStudent),
                studentDocIdByLongId = docIds,
                guardianUidsByChildKey = mapOf(
                    "stu_old_2025" to listOf("parent_old"),
                    "stu_new_2026" to listOf("parent_new")
                ),
                nowMs = nowMs,
                activeSession = "2026-2027",
                filterByActiveSession = true
            )
        )

        assertEquals(listOf("parent_new"), viewers.guardianUids)
    }

    @Test
    fun busViewerEngine_flagOff_preservesLegacyBehaviourUnchanged() {
        val viewers = BusViewerEngine.buildViewers(
            BusViewerBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                route = route,
                allSchoolStudents = listOf(oldSessionStudent, promotedNewSessionStudent),
                studentDocIdByLongId = docIds,
                guardianUidsByChildKey = mapOf(
                    "stu_old_2025" to listOf("parent_old"),
                    "stu_new_2026" to listOf("parent_new")
                ),
                nowMs = nowMs,
                activeSession = "2026-2027",
                filterByActiveSession = false
            )
        )

        assertEquals(listOf("parent_new", "parent_old"), viewers.guardianUids)
    }
}
