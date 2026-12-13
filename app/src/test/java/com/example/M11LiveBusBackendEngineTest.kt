package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.BusViewerBatchWriter
import com.example.data.cloud.BusViewerPublisher
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.BuiltBusViewers
import com.example.domain.BusLiveContract
import com.example.domain.BusLiveSnapshot
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.BusViewerBuildInput
import com.example.domain.BusViewerContract
import com.example.domain.BusViewerEngine
import com.example.domain.BusViewerLocalSchemaValidator
import com.example.domain.BusViewerTrigger
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.PrivacyNoticeTemplateRenderer
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.StopLocationParseResult
import com.example.domain.StopLocationParser
import com.example.domain.StudentDataCopyBuilder
import com.example.domain.StudentDataCopyInput
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random

/**
 * TASK M11 — Pure JVM tests for:
 * - StopLocationParser + optional stop coordinates in BusSummaryEngine
 * - BusViewerEngine (ACTIVE-only, 240 UID cap, truncated flag, zero PII)
 * - BusViewerPublisher (1500ms debounce, SHA-256 hash dedup, 400-op batching, immediate revocation)
 * - ChildSummaryEngine transport.busKey (and zero driver PII)
 * - BusLiveSnapshot diagnostics helpers (stale detection, age formatting)
 * - Privacy/DPDP live-bus notice + StudentDataCopy note + OrgCloudRepository cleanup
 * - M11 JSON contract fixtures + fixed-seed randomized property test
 */
class M11LiveBusBackendEngineTest {

    private val nowMs = 1_796_800_000_000L

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public Academy",
        address = "12 Station Road, Lucknow"
    )

    private fun sampleRoute(
        id: String = "bus_north_1",
        stops: List<TransportStop> = listOf(
            TransportStop("s1", "Station Chowk", "07:30", 600, lat = 26.8467, lng = 80.9462),
            TransportStop("s2", "Gate No 2", "07:45", 600)
        ),
        active: Boolean = true
    ): TransportRouteRecord = TransportRouteRecord(
        id = id,
        schoolId = "sch_1",
        routeName = "North Bus 1",
        vehicleNumber = "UP32 AB 1234",
        vehicleType = "Bus",
        seatCapacity = 40,
        driverName = "Ramesh Secret Driver",
        driverPhone = "9876543210",
        driverLicenceNo = "DL04-SECRET-99",
        monthlyFeeRs = 600,
        stops = stops,
        active = active
    )

    private fun sampleStudent(
        id: Long,
        routeId: String = "bus_north_1",
        stopId: String = "s1",
        usesTransport: Boolean = true,
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = ""
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-$id",
        name = "Student $id",
        fatherName = "Father $id",
        motherName = "Mother $id",
        dob = "2016-05-01",
        mobile = "98111000${(10 + id).coerceAtMost(99)}",
        address = "Address $id",
        className = "5",
        section = "A",
        rollNo = id.toInt(),
        usesTransport = usesTransport,
        transportRouteId = routeId,
        transportRouteName = "North Bus 1",
        transportStopId = stopId,
        transportStopName = "Station Chowk",
        status = status,
        leftDate = leftDate
    )

    @Test
    fun stopLocationParser_parsesDecimalLinksGeoDevanagariAndRejectsInvalid() {
        assertEquals(StopLocationParseResult.Empty, StopLocationParser.parse("   "))
        assertEquals(StopLocationParseResult.Empty, StopLocationParser.parse(null))

        val comma = StopLocationParser.parse("26.8467, 80.9462") as StopLocationParseResult.Valid
        assertEquals(26.8467, comma.lat, 1e-6)
        assertEquals(80.9462, comma.lng, 1e-6)

        val space = StopLocationParser.parse("-33.8688 151.2093") as StopLocationParseResult.Valid
        assertEquals(-33.8688, space.lat, 1e-6)
        assertEquals(151.2093, space.lng, 1e-6)

        val mapsAt = StopLocationParser.parse("https://www.google.com/maps/place/Lucknow/@26.846708,80.946166,17z")
            as StopLocationParseResult.Valid
        assertEquals(26.846708, mapsAt.lat, 1e-6)
        assertEquals(80.946166, mapsAt.lng, 1e-6)

        val mapsQuery = StopLocationParser.parse("https://maps.google.com/?q=26.9124,75.7873")
            as StopLocationParseResult.Valid
        assertEquals(26.9124, mapsQuery.lat, 1e-6)
        assertEquals(75.7873, mapsQuery.lng, 1e-6)

        val mapsLl = StopLocationParser.parse("https://maps.apple.com/?ll=19.0760,72.8777&z=15")
            as StopLocationParseResult.Valid
        assertEquals(19.0760, mapsLl.lat, 1e-6)
        assertEquals(72.8777, mapsLl.lng, 1e-6)

        val geo = StopLocationParser.parse("geo:12.9716,77.5946?q=12.9716,77.5946(MG)")
            as StopLocationParseResult.Valid
        assertEquals(12.9716, geo.lat, 1e-6)
        assertEquals(77.5946, geo.lng, 1e-6)

        // Devanagari numerals normalize automatically
        val hindiDigits = StopLocationParser.parse("२६.८४६७, ८०.९४६२") as StopLocationParseResult.Valid
        assertEquals(26.8467, hindiDigits.lat, 1e-6)
        assertEquals(80.9462, hindiDigits.lng, 1e-6)

        // Boundary rejects
        assertTrue(StopLocationParser.parse("90.0001, 80.0") is StopLocationParseResult.Invalid)
        assertTrue(StopLocationParser.parse("26.8, -180.0001") is StopLocationParseResult.Invalid)
        assertTrue(StopLocationParser.parse("not a coordinate") is StopLocationParseResult.Invalid)
        assertTrue(StopLocationParser.parse("26.8467") is StopLocationParseResult.Invalid)
        assertFalse(StopLocationParser.isValidCoordinatePair(Double.NaN, 80.0))
        assertFalse(StopLocationParser.isValidCoordinatePair(26.0, Double.POSITIVE_INFINITY))

        // Formatting helpers
        assertEquals("26.8467, 80.9462", StopLocationParser.formatInput(26.8467, 80.9462))
        assertEquals("26.8467, 80.9462 ✓", StopLocationParser.formatPreview(26.8467, 80.9462))
        val uri = StopLocationParser.formatGeoUri(26.8467, 80.9462, "Station Chowk")
        assertTrue(uri.startsWith("geo:26.8467,80.9462?q=26.8467,80.9462("))
        assertTrue(uri.contains("Station%20Chowk"))
    }

    @Test
    fun busSummaryAndTransportStop_coordsIncludedIffBothValidAndOmittedOtherwise() {
        val validStop = TransportStop("s1", "Station", "07:30", lat = 26.8467, lng = 80.9462)
        val partialStop = TransportStop("s2", "Partial", "07:40", lat = 26.85, lng = null)
        val outOfBoundsStop = TransportStop("s3", "OutOfBounds", "07:50", lat = 95.0, lng = 80.0)

        assertTrue(validStop.hasValidCoordinates)
        assertFalse(partialStop.hasValidCoordinates)
        assertFalse(outOfBoundsStop.hasValidCoordinates)

        assertTrue("lat" in validStop.toMap() && "lng" in validStop.toMap())
        assertFalse("lat" in partialStop.toMap() || "lng" in partialStop.toMap())

        val route = sampleRoute(stops = listOf(validStop, partialStop, outOfBoundsStop))
        val built = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                route = route,
                allSchoolStudents = listOf(sampleStudent(1L)),
                studentDocIdByLongId = mapOf(1L to "stu_1"),
                nowMs = nowMs
            )
        )
        assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", route.id, built.payload).valid)
        @Suppress("UNCHECKED_CAST")
        val stopsOut = ((built.payload["routes"] as List<Map<String, Any>>)[0]["stops"] as List<Map<String, Any>>)
        assertEquals(26.8467, stopsOut[0]["lat"])
        assertEquals(80.9462, stopsOut[0]["lng"])
        assertFalse("lat" in stopsOut[1] || "lng" in stopsOut[1])
        assertFalse("lat" in stopsOut[2] || "lng" in stopsOut[2])
    }

    @Test
    fun busViewerEngine_activeOnlySortedUniqueCapped240WithZeroPii() {
        val activeStudents = (1..130).map { sampleStudent(it.toLong()) }
        val leftStudent = sampleStudent(501L, status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-11-15")
        val archivedStudent = sampleStudent(502L, status = StudentLifecycle.STATUS_ARCHIVED)
        val noTransportStudent = sampleStudent(503L, usesTransport = false)
        val otherBusStudent = sampleStudent(504L, routeId = "bus_other")
        val tcStudent = sampleStudent(505L)
        val tcCert = SchoolCertificateRecord(
            id = "cert_tc_505",
            schoolId = "sch_1",
            session = "2026-2027",
            certificateType = CertificateType.TC,
            certificateNumber = "TC-505",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            issueDateIso = "2026-12-01",
            studentId = "stu_505",
            studentName = "TC Boy",
            studentAdmNo = "ADM-505",
            fatherName = "F",
            motherName = "M",
            dob = "2016-01-01",
            className = "5",
            section = "A",
            rollNo = 505,
            status = CertificateStatus.ISSUED,
            issuedByUid = "owner",
            issuedByName = "Owner",
            issuedAtMs = nowMs
        )

        val guardianMap = LinkedHashMap<String, List<String>>()
        // 2 guardians per student => 260 unique UIDs across active students (plus duplicates & non-active UIDs)
        for (i in 1..130) {
            val idxStr = "%03d".format(i)
            guardianMap["stu_$i"] = listOf("g_b_$idxStr", "g_a_$idxStr", "shared_parent_uid")
        }
        guardianMap["stu_501"] = listOf("left_guardian_uid")
        guardianMap["stu_502"] = listOf("archived_guardian_uid")
        guardianMap["stu_503"] = listOf("non_transport_guardian_uid")
        guardianMap["stu_504"] = listOf("other_bus_guardian_uid")
        guardianMap["stu_505"] = listOf("tc_guardian_uid")

        val allStudents = activeStudents + listOf(leftStudent, archivedStudent, noTransportStudent, otherBusStudent, tcStudent)
        val built = BusViewerEngine.buildViewers(
            BusViewerBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                route = sampleRoute(),
                allSchoolStudents = allStudents,
                studentDocIdByLongId = allStudents.associate { it.id to "stu_${it.id}" },
                certificates = listOf(tcCert),
                guardianUidsByChildKey = guardianMap,
                nowMs = nowMs
            )
        )

        assertTrue(BusViewerLocalSchemaValidator.validate("org_1", "bus_north_1", built.payload).valid)
        assertEquals(BusViewerContract.MAX_GUARDIAN_UIDS, built.guardianUids.size)
        assertEquals(261, built.totalUniqueGuardians)
        assertTrue(built.truncated)
        assertEquals(built.guardianUids.sorted().distinct(), built.guardianUids)
        assertFalse("left_guardian_uid" in built.guardianUids)
        assertFalse("archived_guardian_uid" in built.guardianUids)
        assertFalse("non_transport_guardian_uid" in built.guardianUids)
        assertFalse("other_bus_guardian_uid" in built.guardianUids)
        assertFalse("tc_guardian_uid" in built.guardianUids)
        assertEquals(BusViewerContract.ALLOWED_TOP_LEVEL_KEYS, built.payload.keys)
        val dump = built.payload.toString()
        assertFalse(dump.contains("Ramesh"))
        assertFalse(dump.contains("9876543210"))
    }

    @Test
    fun busViewerPublisher_debouncesDedupsBatchesAndPublishesImmediateRevocation() = runBlocking {
        val writtenBatches = mutableListOf<List<BuiltBusViewers>>()
        val fakeWriter = object : BusViewerBatchWriter {
            override suspend fun writeBatch(orgId: String, viewersList: List<BuiltBusViewers>): Result<Int> {
                writtenBatches += viewersList
                return Result.success(viewersList.size)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = BusViewerPublisher(
                writer = fakeWriter,
                scope = scope,
                debounceMs = 60L,
                nowProvider = { nowMs }
            )

            val v1 = BusViewerEngine.buildViewers(
                BusViewerBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    route = sampleRoute(),
                    allSchoolStudents = listOf(sampleStudent(1L)),
                    studentDocIdByLongId = mapOf(1L to "stu_1"),
                    guardianUidsByChildKey = mapOf("stu_1" to listOf("g1")),
                    nowMs = nowMs
                )
            )
            val v2 = BusViewerEngine.buildViewers(
                BusViewerBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    route = sampleRoute(),
                    allSchoolStudents = listOf(sampleStudent(1L)),
                    studentDocIdByLongId = mapOf(1L to "stu_1"),
                    guardianUidsByChildKey = mapOf("stu_1" to listOf("g1", "g2")),
                    nowMs = nowMs + 10L
                )
            )

            // Coalesce within debounce window
            publisher.enqueue("org_1", v1, BusViewerTrigger.STUDENT_TRANSPORT_CHANGE)
            publisher.enqueue("org_1", v2, BusViewerTrigger.GUARDIAN_LINK_OR_UNLINK)
            delay(140L)
            assertEquals(1, writtenBatches.size)
            assertEquals(listOf("g1", "g2"), writtenBatches[0][0].guardianUids)

            // Same viewers hash skipped
            publisher.enqueue("org_1", v2.copy(payload = LinkedHashMap(v2.payload).apply { put("updatedAtMs", nowMs + 5000L) }), BusViewerTrigger.MANUAL_SYNC)
            delay(140L)
            assertEquals(1, writtenBatches.size)
            assertTrue(
                publisher.viewerDiagnostics.value["bus_north_1"]?.recentTriggers
                    ?.any { it.outcome == "SKIPPED_UNCHANGED" } == true
            )

            // Immediate revocation writes synchronously without waiting for debounce
            val vRevoked = BusViewerEngine.buildViewers(
                BusViewerBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    route = sampleRoute(),
                    allSchoolStudents = listOf(sampleStudent(1L)),
                    studentDocIdByLongId = mapOf(1L to "stu_1"),
                    guardianUidsByChildKey = mapOf("stu_1" to listOf("g1")),
                    nowMs = nowMs + 99_999L
                )
            )
            val immRes = publisher.publishImmediate("org_1", vRevoked, BusViewerTrigger.GUARDIAN_LINK_OR_UNLINK)
            assertEquals(true, immRes.getOrNull())
            assertEquals(2, writtenBatches.size)
            assertEquals(listOf("g1"), writtenBatches[1][0].guardianUids)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun childSummaryEngine_populatesTransportBusKeyWhenActiveAndOmitsDriverPii() {
        val route = sampleRoute()
        val stu = sampleStudent(1L, routeId = "bus_north_1", stopId = "s1")
        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_1",
                student = stu,
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = nowMs,
                transportRoutes = listOf(route)
            )
        )
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_1", built.payload).valid)
        @Suppress("UNCHECKED_CAST")
        val transport = built.payload["transport"] as? Map<String, Any>
        assertNotNull(transport)
        assertEquals("North Bus 1", transport!!["busName"])
        assertEquals("UP32 AB 1234", transport["busNumber"])
        assertEquals("Station Chowk", transport["stopName"])
        assertEquals("bus_north_1", transport["busKey"])

        val dump = built.payload.toString()
        assertFalse(dump.contains("Ramesh Secret Driver"))
        assertFalse(dump.contains("9876543210"))
        assertFalse(dump.contains("DL04-SECRET-99"))

        // LEFT student omits transport block completely
        val leftBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_1",
                student = stu.copy(status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-12-01"),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = nowMs,
                transportRoutes = listOf(route)
            )
        )
        assertFalse("transport" in leftBuilt.payload)
    }

    @Test
    fun busLiveSnapshot_fromMapStaleAndAgeFormatting() {
        val fresh = BusLiveSnapshot.fromMap(
            "bus_north_1",
            mapOf(
                "schemaVersion" to 1,
                "orgId" to "org_1",
                "busKey" to "bus_north_1",
                "driverUid" to "drv_1",
                "tripId" to "trip_abc12345",
                "shift" to "MORNING",
                "status" to BusLiveContract.STATUS_RUNNING,
                "lat" to 26.8467,
                "lng" to 80.9462,
                "accuracyM" to 12,
                "speedKmh" to 28,
                "startedAtMs" to (nowMs - 60_000L),
                "updatedAt" to (nowMs - 120_000L)
            )
        )
        assertNotNull(fresh)
        assertTrue(fresh!!.isRunning)
        assertFalse(fresh.isStale(nowMs))
        assertEquals("2m ago", fresh.formatAge(nowMs, isHindi = false))
        assertEquals("2 मिनट पहले", fresh.formatAge(nowMs, isHindi = true))

        val stale = fresh.copy(updatedAtMs = nowMs - 11L * 60L * 1000L)
        assertTrue(stale.isStale(nowMs))

        val ended = stale.copy(status = BusLiveContract.STATUS_ENDED)
        assertFalse(ended.isRunning)
        assertFalse(ended.isStale(nowMs))

        assertNull(BusLiveSnapshot.fromMap("bus_north_1", null))
        assertNull(BusLiveSnapshot.fromMap("bus_north_1", mapOf("status" to "BOGUS")))
    }

    @Test
    fun dpdpPrivacyNoticeDataCopyAndOrgCleanup_includeLiveBusStatements() = runBlocking {
        val defaultProfile = SchoolPrivacyProfile(schoolId = "sch_1")
        assertEquals(PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_EN, defaultProfile.effectiveLiveBusNotice(isHindi = false))
        assertEquals(PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_HI, defaultProfile.effectiveLiveBusNotice(isHindi = true))

        val customNotice = "Custom bus tracking policy approved by school board."
        val customProfile = defaultProfile.copy(
            categoryPurposeOverrides = mapOf(PrivacyDpdpNotices.LIVE_BUS_NOTICE_OVERRIDE_KEY to customNotice)
        )
        val sections = PrivacyNoticeTemplateRenderer.buildSections(customProfile, "Sunrise Academy", isHindi = false)
        assertEquals(7, sections.size)
        val combinedBody = sections.joinToString("\n") { it.body }
        assertTrue(combinedBody.contains(customNotice))
        assertNotEquals(PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_EN, customProfile.effectiveLiveBusNotice(false))

        val copyDoc = StudentDataCopyBuilder.build(
            StudentDataCopyInput(
                school = sampleSchool,
                schoolDocId = "sch_1",
                student = sampleStudent(1L),
                studentDocId = "stu_1",
                generatedDateIso = "2026-12-10"
            )
        )
        assertTrue(copyDoc.jsonText.contains("no live location history is stored"))
        assertTrue("busViewers" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("busLive" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
    }

    @Test
    fun m11Fixtures_validSchemaAcceptedAcrossDriverAndParentFixtures() {
        val driverDir = listOf(
            File("tests/fixtures/driver-link"),
            File("../tests/fixtures/driver-link")
        ).firstOrNull { it.isDirectory }
        assertNotNull(driverDir)

        val busSummaryCoords = parseJsonMap(File(driverDir!!, "busSummary_with_coords.json").readText())
        assertTrue(
            BusSummaryLocalSchemaValidator.validate(
                busSummaryCoords["orgId"] as String,
                busSummaryCoords["busKey"] as String,
                busSummaryCoords
            ).valid
        )

        val busViewersValid = parseJsonMap(File(driverDir, "busViewers_valid.json").readText())
        assertTrue(
            BusViewerLocalSchemaValidator.validate(
                busViewersValid["orgId"] as String,
                busViewersValid["busKey"] as String,
                busViewersValid
            ).valid
        )

        val busLiveRunning = parseJsonMap(File(driverDir, "busLive_running.json").readText())
        val runningSnap = BusLiveSnapshot.fromMap("bus_north_1", busLiveRunning)
        assertNotNull(runningSnap)
        assertTrue(runningSnap!!.isRunning)

        val busLiveEnded = parseJsonMap(File(driverDir, "busLive_ended.json").readText())
        val endedSnap = BusLiveSnapshot.fromMap("bus_north_1", busLiveEnded)
        assertNotNull(endedSnap)
        assertFalse(endedSnap!!.isRunning)

        val parentDir = listOf(
            File("tests/fixtures/parent-link"),
            File("../tests/fixtures/parent-link")
        ).firstOrNull { it.isDirectory }
        assertNotNull(parentDir)
        val richM11 = parseJsonMap(File(parentDir!!, "v1-rich-m11.json").readText())
        assertTrue(ChildSummaryLocalSchemaValidator.validate(richM11["orgId"] as String, richM11["childKey"] as String, richM11).valid)
        @Suppress("UNCHECKED_CAST")
        val tr = richM11["transport"] as Map<String, Any>
        assertEquals("bus_north_1", tr["busKey"])
    }

    @Test
    fun propertyTest_200RandomizedViewerBuildsRespectCapSortHashAndActiveFilter() {
        val rng = Random(11_2026L)
        repeat(200) { iter ->
            val route = sampleRoute(
                id = "bus_$iter",
                stops = listOf(TransportStop("s1", "Stop 1", lat = 26.5 + rng.nextDouble() * 0.5, lng = 80.5 + rng.nextDouble() * 0.5))
            )
            val studentCount = 1 + rng.nextInt(90)
            val students = (1..studentCount).map { idx ->
                sampleStudent(
                    id = idx.toLong(),
                    routeId = if (rng.nextInt(5) == 0) "other_bus" else route.id,
                    usesTransport = rng.nextInt(6) != 0,
                    status = when (rng.nextInt(5)) {
                        0 -> StudentLifecycle.STATUS_LEFT
                        1 -> StudentLifecycle.STATUS_ARCHIVED
                        else -> StudentLifecycle.STATUS_ACTIVE
                    },
                    leftDate = "2026-11-01"
                )
            }
            val guardianMap = students.associate { st ->
                val count = rng.nextInt(6)
                "stu_${st.id}" to List(count) { g -> "uid_${(st.id * 17 + g) % 300}_${iter}" }
            }
            val input = BusViewerBuildInput(
                orgId = "org_prop",
                schoolDocId = "sch_1",
                route = route,
                allSchoolStudents = students,
                studentDocIdByLongId = students.associate { it.id to "stu_${it.id}" },
                guardianUidsByChildKey = guardianMap,
                nowMs = nowMs + iter
            )
            val built1 = BusViewerEngine.buildViewers(input)
            val built2 = BusViewerEngine.buildViewers(input.copy(nowMs = nowMs + iter + 999L))

            assertTrue("Iter $iter schema invalid", BusViewerLocalSchemaValidator.validate("org_prop", route.id, built1.payload).valid)
            assertTrue("Iter $iter exceeded 240 UIDs", built1.guardianUids.size <= BusViewerContract.MAX_GUARDIAN_UIDS)
            assertEquals("Iter $iter not sorted distinct", built1.guardianUids.sorted().distinct(), built1.guardianUids)
            assertEquals("Iter $iter hash not deterministic across timestamp", built1.viewerHash, built2.viewerHash)

            // Verify only UIDs belonging to ACTIVE riders on this bus are included
            val allowedUids = students
                .filter { it.status == StudentLifecycle.STATUS_ACTIVE && it.usesTransport && it.transportRouteId == route.id }
                .flatMap { guardianMap["stu_${it.id}"].orEmpty() }
                .toSet()
            assertTrue("Iter $iter leaked disallowed UID", built1.guardianUids.all { it in allowedUids })
        }
    }

    private fun parseJsonMap(jsonText: String): Map<String, Any> {
        var pos = 0
        fun skipWs() {
            while (pos < jsonText.length && jsonText[pos].isWhitespace()) pos++
        }
        fun parseString(): String {
            pos++
            val sb = StringBuilder()
            while (pos < jsonText.length) {
                val c = jsonText[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\' && pos < jsonText.length) {
                    val esc = jsonText[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = jsonText.substring(pos, (pos + 4).coerceAtMost(jsonText.length))
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                    }
                } else sb.append(c)
            }
            return sb.toString()
        }
        fun parseValue(): Any? {
            skipWs()
            if (pos >= jsonText.length) return null
            return when (jsonText[pos]) {
                '{' -> {
                    pos++
                    val map = LinkedHashMap<String, Any>()
                    skipWs()
                    if (pos < jsonText.length && jsonText[pos] == '}') { pos++; return map }
                    while (pos < jsonText.length) {
                        skipWs()
                        val key = parseString()
                        skipWs()
                        if (pos < jsonText.length && jsonText[pos] == ':') pos++
                        parseValue()?.let { map[key] = it }
                        skipWs()
                        if (pos < jsonText.length && jsonText[pos] == ',') pos++
                        else { if (pos < jsonText.length && jsonText[pos] == '}') pos++; break }
                    }
                    map
                }
                '[' -> {
                    pos++
                    val list = ArrayList<Any>()
                    skipWs()
                    if (pos < jsonText.length && jsonText[pos] == ']') { pos++; return list }
                    while (pos < jsonText.length) {
                        parseValue()?.let { list.add(it) }
                        skipWs()
                        if (pos < jsonText.length && jsonText[pos] == ',') pos++
                        else { if (pos < jsonText.length && jsonText[pos] == ']') pos++; break }
                    }
                    list
                }
                '"' -> parseString()
                't', 'f' -> if (jsonText.startsWith("true", pos)) { pos += 4; true } else { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> {
                    val start = pos
                    while (pos < jsonText.length && (jsonText[pos].isDigit() || jsonText[pos] in charArrayOf('-', '+', '.', 'e', 'E'))) pos++
                    val token = jsonText.substring(start, pos)
                    token.toLongOrNull() ?: token.toDoubleOrNull() ?: token
                }
            }
        }
        @Suppress("UNCHECKED_CAST")
        return parseValue() as Map<String, Any>
    }
}
