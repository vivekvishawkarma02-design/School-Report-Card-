package com.example

import com.example.data.StudentEntity
import com.example.data.cloud.BusViewerBatchWriter
import com.example.data.cloud.BusViewerPublisher
import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.BuiltBusViewers
import com.example.domain.BusViewerBuildInput
import com.example.domain.BusViewerEngine
import com.example.domain.BusViewerTrigger
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.applyPromotionBusViewerCacheCleanup
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TASK D6-3 (Part 4) — Verifies old-session `BusViewer` guardian-cache cleanup and republish
 * after promotion, strictly gated behind `promotion_continuity_v2_enabled`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PromotionBusViewerCleanupTest {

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

    private class RecordingWriter : BusViewerBatchWriter {
        val written = mutableListOf<BuiltBusViewers>()
        override suspend fun writeBatch(orgId: String, viewersList: List<BuiltBusViewers>): Result<Int> {
            written.addAll(viewersList)
            return Result.success(viewersList.size)
        }
    }

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    @Test
    fun v2On_clearsStaleOldSessionGuardianCacheEntries_andPublishesCleanViewers() = runTest {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(v2Enabled = true))
        val writer = RecordingWriter()
        val publisher = BusViewerPublisher(
            writer = writer,
            scope = TestScope(StandardTestDispatcher(testScheduler)),
            debounceMs = 0L,
            nowProvider = { nowMs }
        )

        publisher.updateGuardianUidsCache(
            mapOf(
                "stu_old_2025" to listOf("parent_left"),
                "stu_new_2026" to listOf("parent_active")
            )
        )

        val cleanedCount = applyPromotionBusViewerCacheCleanup(
            publisher = publisher,
            oldChildKeys = listOf("stu_old_2025"),
            v2Enabled = PromotionContinuityFlags.isV2Enabled()
        )
        assertEquals(1, cleanedCount)
        assertTrue(
            "Old session childKey must be cleared from guardian cache after promotion",
            publisher.snapshotCachedGuardianUids()["stu_old_2025"].orEmpty().isEmpty()
        )
        assertEquals(
            "Active new session childKey must remain intact",
            listOf("parent_active"),
            publisher.snapshotCachedGuardianUids()["stu_new_2026"]
        )

        val passedOutOldStudent = StudentEntity(
            id = 101L,
            schoolId = 1L,
            session = "2025-2026",
            admNo = "ADM-101",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "2014-05-01",
            mobile = "9811100001",
            address = "Station Road",
            className = "10",
            section = "A",
            rollNo = 1,
            usesTransport = true,
            transportRouteId = "bus_r1",
            status = StudentLifecycle.STATUS_ACTIVE
        )
        val activeNewStudent = passedOutOldStudent.copy(
            id = 201L,
            session = "2026-2027",
            className = "6",
            rollNo = 4
        )
        val viewers = BusViewerEngine.buildViewers(
            BusViewerBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                route = route,
                allSchoolStudents = listOf(passedOutOldStudent, activeNewStudent),
                studentDocIdByLongId = mapOf(101L to "stu_old_2025", 201L to "stu_new_2026"),
                guardianUidsByChildKey = publisher.snapshotCachedGuardianUids(),
                nowMs = nowMs,
                activeSession = "2026-2027",
                filterByActiveSession = true
            )
        )

        publisher.publishImmediate("org_1", viewers, BusViewerTrigger.STUDENT_LEFT_OR_ARCHIVE, forceWrite = true)
        advanceUntilIdle()
        assertEquals(1, writer.written.size)
        assertEquals(listOf("parent_active"), writer.written.single().guardianUids)
        assertFalse("parent_left" in writer.written.single().guardianUids)
    }

    @Test
    fun v2Off_doesNotTouchGuardianCacheDuringPromotion() = runTest {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(v2Enabled = false))
        val writer = RecordingWriter()
        val publisher = BusViewerPublisher(
            writer = writer,
            scope = TestScope(StandardTestDispatcher(testScheduler)),
            debounceMs = 0L,
            nowProvider = { nowMs }
        )

        publisher.updateGuardianUidsCache(mapOf("stu_old_2025" to listOf("parent_left")))
        val cleanedCount = applyPromotionBusViewerCacheCleanup(
            publisher = publisher,
            oldChildKeys = listOf("stu_old_2025"),
            v2Enabled = PromotionContinuityFlags.isV2Enabled()
        )
        assertEquals(0, cleanedCount)
        assertEquals(
            listOf("parent_left"),
            publisher.snapshotCachedGuardianUids()["stu_old_2025"]
        )
    }
}
