package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.BusLiveContract
import com.example.domain.BusLiveSnapshot
import com.example.domain.BusLiveStatusCode
import com.example.domain.BusLiveStatusNoteCode
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.ChildBusStatusContract
import com.example.domain.StopLocationParseResult
import com.example.domain.StopLocationParser
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TASK D7a — Pure JVM tests for BUS CONTRACT v1.1:
 * - Dual `childBusStatus` doc ID builder/parser (`{childKey}_{yyyyMMdd}` + `{childKey}_{yyyyMMdd}_{M|E}`)
 * - 120 `childKeys` cap in `BusSummaryEngine` + `BusSummaryLocalSchemaValidator`
 * - `BusLiveSnapshot` statusCode / statusNoteCode parsing & defaults
 * - `StopLocationParser` support for `q=loc:` and explicit offline guidance on Google Maps short links
 */
class D7aBusContractDomainTest {

    private val nowMs = 1_796_800_000_000L

    @Test
    fun childBusStatusContract_buildsAndParsesBothLegacyAndShiftAwareIds() {
        assertEquals("stu_01_20261217", ChildBusStatusContract.buildLegacyDocId("stu_01", "2026-12-17"))
        assertEquals(
            "stu_01_20261217_M",
            ChildBusStatusContract.buildShiftDocId("stu_01", "2026-12-17", ChildBusStatusContract.SHIFT_MORNING)
        )
        assertEquals(
            "stu_01_20261217_E",
            ChildBusStatusContract.buildShiftDocId("stu_01", "20261217", ChildBusStatusContract.SHIFT_EVENING)
        )

        val parsedShift = ChildBusStatusContract.parseDocId("child_abc_1_20261217_M")
        assertNotNull(parsedShift)
        assertEquals("child_abc_1", parsedShift!!.childKey)
        assertEquals("20261217", parsedShift.compactDate)
        assertEquals("2026-12-17", parsedShift.isoDate)
        assertEquals("MORNING", parsedShift.shift)

        val parsedLegacy = ChildBusStatusContract.parseDocId("child_abc_1_20261217")
        assertNotNull(parsedLegacy)
        assertEquals("child_abc_1", parsedLegacy!!.childKey)
        assertEquals("20261217", parsedLegacy.compactDate)
        assertEquals("2026-12-17", parsedLegacy.isoDate)
        assertNull(parsedLegacy.shift)

        assertNull(ChildBusStatusContract.parseDocId("child_20261217_X"))
        assertNull(ChildBusStatusContract.parseDocId("invalid"))

        assertTrue(ChildBusStatusContract.isAllowedTransition("BOARDED", "DROPPED"))
        assertTrue(ChildBusStatusContract.isAllowedTransition("ABSENT", "BOARDED"))
        assertFalse(ChildBusStatusContract.isAllowedTransition("DROPPED", "ABSENT"))
    }

    @Test
    fun busSummaryEngine_buildsAndValidates120ChildKeysWith90KbBudget() {
        val route = TransportRouteRecord(
            id = "bus_jumbo_1",
            schoolId = "sch_1",
            routeName = "Jumbo Bus 1",
            vehicleNumber = "UP32 JB 0001",
            vehicleType = "Bus",
            seatCapacity = 130,
            stops = listOf(TransportStop("s1", "Chowk", "07:30", 600, lat = 26.8467, lng = 80.9462)),
            active = true
        )
        val students = (1L..120L).map { idx ->
            StudentEntity(
                id = idx,
                schoolId = 1L,
                session = "2026-2027",
                admNo = "ADM-$idx",
                name = "Student $idx",
                fatherName = "Father $idx",
                motherName = "Mother $idx",
                dob = "2016-05-01",
                mobile = "9811100000",
                address = "Address $idx",
                className = "6",
                section = "A",
                rollNo = idx.toInt(),
                usesTransport = true,
                transportRouteId = "bus_jumbo_1",
                transportRouteName = "Jumbo Bus 1",
                transportStopId = "s1",
                transportStopName = "Chowk",
                status = StudentLifecycle.STATUS_ACTIVE
            )
        }
        val docIds = students.associate { it.id to "stu_%03d".format(it.id) }

        val built = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = SchoolEntity(id = 1L, name = "Sunrise School"),
                route = route,
                allSchoolStudents = students,
                studentDocIdByLongId = docIds,
                nowMs = nowMs
            )
        )

        assertEquals(120, built.childKeys.size)
        assertFalse(built.childKeysTruncated)
        assertEquals(BusSummaryContract.MAX_STUDENTS_PER_BUS, built.studentCount)
        assertTrue(built.estimatedBytes < BusSummaryContract.MAX_DOCUMENT_BYTES)
        val validation = BusSummaryLocalSchemaValidator.validate("org_1", "bus_jumbo_1", built.payload)
        assertTrue(validation.failureReasonEn, validation.valid)
    }

    @Test
    fun busLiveSnapshot_parsesStatusCodeAndNoteCodeSafelyWithV1Fallbacks() {
        val delayed = BusLiveSnapshot.fromMap(
            busKey = "bus_north_1",
            data = mapOf(
                "busKey" to "bus_north_1",
                "orgId" to "org_1",
                "driverUid" to "drv_1",
                "tripId" to "trip_1",
                "shift" to "MORNING",
                "status" to "RUNNING",
                "statusCode" to "DELAYED",
                "statusNoteCode" to "TRAFFIC",
                "lat" to 26.8467,
                "lng" to 80.9462,
                "startedAtMs" to nowMs,
                "updatedAtMs" to nowMs
            )
        )
        assertNotNull(delayed)
        assertEquals(BusLiveStatusCode.DELAYED, delayed!!.resolvedStatusCode)
        assertEquals(BusLiveStatusNoteCode.TRAFFIC, delayed.resolvedStatusNoteCode)

        val v1Running = BusLiveSnapshot.fromMap(
            busKey = "bus_north_1",
            data = mapOf(
                "status" to BusLiveContract.STATUS_RUNNING,
                "updatedAtMs" to nowMs
            )
        )
        assertNotNull(v1Running)
        assertEquals(BusLiveStatusCode.RUNNING, v1Running!!.resolvedStatusCode)
        assertNull(v1Running.resolvedStatusNoteCode)

        val v1Ended = BusLiveSnapshot.fromMap(
            busKey = "bus_north_1",
            data = mapOf(
                "status" to BusLiveContract.STATUS_ENDED,
                "updatedAtMs" to nowMs
            )
        )
        assertNotNull(v1Ended)
        assertEquals(BusLiveStatusCode.ENDED, v1Ended!!.resolvedStatusCode)
    }

    @Test
    fun stopLocationParser_supportsLocPrefixAndExplainsShortLinksOffline() {
        val qLoc = StopLocationParser.parse("https://maps.google.com/?q=loc:26.8467,80.9462")
            as StopLocationParseResult.Valid
        assertEquals(26.8467, qLoc.lat, 1e-6)
        assertEquals(80.9462, qLoc.lng, 1e-6)

        val shortLink = StopLocationParser.parse("https://maps.app.goo.gl/XyZ123ShortPin")
            as StopLocationParseResult.Invalid
        assertTrue(shortLink.reasonEn.contains("offline", ignoreCase = true))
        assertTrue(shortLink.reasonHi.contains("ऑफ़लाइन"))

        val gooGlShort = StopLocationParser.parse("https://goo.gl/maps/AbCdEf")
            as StopLocationParseResult.Invalid
        assertTrue(gooGlShort.reasonEn.contains("maps.app.goo.gl"))
    }
}
