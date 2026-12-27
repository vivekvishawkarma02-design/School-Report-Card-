package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.BusSummaryBatchWriter
import com.example.data.cloud.BusSummaryPublisher
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.BuiltBusSummary
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.BusSummarySanitizer
import com.example.domain.BusSummaryTrigger
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.DataCategoryKey
import com.example.domain.ErasureOperationKind
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.RetentionCategory
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentErasureExecutor
import com.example.domain.StudentErasureInventory
import com.example.domain.StudentErasureOptions
import com.example.domain.StudentErasurePlanner
import com.example.domain.StudentErasureStore
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * TASK M12 — Pure JVM unit tests for:
 * - `busSummaries.childKeys` & `childKeysTruncated` (ACTIVE-only, sorted unique, cap 60, hash sensitivity, < 90KB)
 * - Immediate non-debounced `BusSummaryPublisher.publishImmediate` revocation when a student leaves/is archived/erased
 * - Student DPDP erasure planner + executor `DELETE_CHILD_BUS_STATUS` best-effort cleanup (counts-only audit)
 * - `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS` completeness (91 subcollections incl. `childBusStatus`, `busTrips`)
 * - DPDP notices & retention labels (8-day TTL, zero GPS history, lawyer/CA approval, <= 300 chars)
 * - All 6 additive M12 JSON fixtures in `tests/fixtures/driver-link/`
 */
class M12BusBoardingBackendTest {

    private val nowMs = 1_796_800_000_000L

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School",
        address = "Lucknow"
    )

    private fun sampleRoute(id: String = "bus_north_1"): TransportRouteRecord = TransportRouteRecord(
        id = id,
        schoolId = "sch_1",
        routeName = "North Bus 1",
        vehicleNumber = "UP32 AB 1234",
        vehicleType = "Bus",
        seatCapacity = 60,
        driverName = "Ramesh Driver",
        driverPhone = "9876543210",
        driverLicenceNo = "DL-SECRET-01",
        monthlyFeeRs = 600,
        stops = listOf(
            TransportStop("s1", "Station Chowk", "07:30", 600, lat = 26.8467, lng = 80.9462),
            TransportStop("s2", "Gate No 2", "07:45", 600)
        ),
        active = true
    )

    private fun sampleStudent(
        id: Long,
        routeId: String = "bus_north_1",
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
        transportStopId = "s1",
        transportStopName = "Station Chowk",
        status = status,
        leftDate = leftDate
    )

    @Test
    fun busSummaryEngine_childKeys_activeOnlySortedUniqueAndExcludesLeftArchivedTcAndNonTransport() {
        val students = listOf(
            sampleStudent(3L),
            sampleStudent(1L),
            sampleStudent(2L, status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-12-01"),
            sampleStudent(4L, status = StudentLifecycle.STATUS_ARCHIVED),
            sampleStudent(5L, usesTransport = false),
            sampleStudent(6L, routeId = "bus_other"),
            sampleStudent(7L) // TC issued below
        )
        val docIds = students.associate { it.id to "stu_%02d".format(it.id) }
        val tcCert = SchoolCertificateRecord(
            id = "cert_tc_7",
            schoolId = "sch_1",
            session = "2026-27",
            certificateType = CertificateType.TC,
            certificateNumber = "TC/2026-27/A1/0001",
            deviceNodeCode = "A1",
            sequenceNo = 1,
            issueDateIso = "2026-12-02",
            studentId = "stu_07",
            studentName = "Student 7",
            studentAdmNo = "ADM-7",
            fatherName = "Father 7",
            motherName = "Mother 7",
            dob = "2016-05-01",
            className = "5",
            section = "A",
            rollNo = 7,
            status = CertificateStatus.ISSUED,
            issuedByUid = "owner_1",
            issuedByName = "Owner",
            issuedAtMs = nowMs - 86_400_000L
        )

        val built = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                route = sampleRoute(),
                allSchoolStudents = students,
                studentDocIdByLongId = docIds,
                certificates = listOf(tcCert),
                nowMs = nowMs
            )
        )

        assertEquals(listOf("stu_01", "stu_03"), built.childKeys)
        assertFalse(built.childKeysTruncated)
        assertEquals(listOf("stu_01", "stu_03"), built.payload["childKeys"])
        assertFalse("childKeysTruncated" in built.payload)
        assertTrue(built.estimatedBytes < BusSummaryContract.MAX_DOCUMENT_BYTES)
        assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", built.payload).valid)
    }

    @Test
    fun busSummaryEngine_childKeys_capsAt120AndSetsChildKeysTruncatedFlag() {
        val students = (1L..125L).map { sampleStudent(it) }
        val docIds = students.associate { it.id to "stu_%03d".format(it.id) }

        val built = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                route = sampleRoute(),
                allSchoolStudents = students,
                studentDocIdByLongId = docIds,
                nowMs = nowMs
            )
        )

        assertEquals(120, built.childKeys.size)
        assertEquals("stu_001", built.childKeys.first())
        assertEquals("stu_120", built.childKeys.last())
        assertTrue(built.childKeysTruncated)
        assertEquals(true, built.payload["childKeysTruncated"])
        assertTrue(built.estimatedBytes < BusSummaryContract.MAX_DOCUMENT_BYTES)
        assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", built.payload).valid)

        // Removing 6 students drops below cap -> childKeysTruncated omitted & summaryHash changes
        val reduced = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                route = sampleRoute(),
                allSchoolStudents = students.take(119),
                studentDocIdByLongId = docIds,
                nowMs = nowMs + 1000
            )
        )
        assertEquals(119, reduced.childKeys.size)
        assertFalse(reduced.childKeysTruncated)
        assertFalse("childKeysTruncated" in reduced.payload)
        assertNotEquals(built.summaryHash, reduced.summaryHash)
    }

    @Test
    fun busSummaryLocalSchemaValidator_rejectsOverCapOrOversizedChildKeysAndNonBooleanTruncated() {
        val base = BusSummaryEngine.buildSummary(
            BusSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                route = sampleRoute(),
                allSchoolStudents = listOf(sampleStudent(1L)),
                studentDocIdByLongId = mapOf(1L to "stu_01"),
                nowMs = nowMs
            )
        ).payload

        val overCap = LinkedHashMap(base).apply {
            put("childKeys", (1..121).map { "stu_$it" })
        }
        assertFalse(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", overCap).valid)

        val tooLongKey = LinkedHashMap(base).apply {
            put("childKeys", listOf("a".repeat(65)))
        }
        assertFalse(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", tooLongKey).valid)

        val badTruncType = LinkedHashMap(base).apply {
            put("childKeysTruncated", "true")
        }
        assertFalse(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", badTruncType).valid)

        // Sanitizer strips invalid entries & deduplicates/sorts
        val cleaned = BusSummarySanitizer.enforceAllowList(
            LinkedHashMap(base).apply {
                put("childKeys", listOf("stu_b", "", "stu_a", "stu_b", "x".repeat(65)))
            }
        )
        assertEquals(listOf("stu_a", "stu_b"), cleaned["childKeys"])
    }

    @Test
    fun busSummaryPublisher_immediateRevocationFlushesRemovedChildKeyWithoutDebounce() = runBlocking {
        val writtenPayloads = mutableListOf<BuiltBusSummary>()
        val writer = object : BusSummaryBatchWriter {
            override suspend fun writeBatch(orgId: String, summaries: List<BuiltBusSummary>): Result<Int> {
                writtenPayloads.addAll(summaries)
                return Result.success(summaries.size)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = BusSummaryPublisher(writer = writer, scope = scope, debounceMs = 10_000L)
            val s1 = sampleStudent(1L)
            val s2 = sampleStudent(2L)
            val docIds = mapOf(1L to "stu_01", 2L to "stu_02")

            val beforeLeave = BusSummaryEngine.buildSummary(
                BusSummaryBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    school = sampleSchool,
                    route = sampleRoute(),
                    allSchoolStudents = listOf(s1, s2),
                    studentDocIdByLongId = docIds,
                    nowMs = nowMs
                )
            )
            assertTrue(
                publisher.publishImmediate("org_1", beforeLeave, BusSummaryTrigger.MANUAL_SYNC, forceWrite = true).isSuccess
            )
            assertEquals(listOf("stu_01", "stu_02"), writtenPayloads.last().childKeys)

            // Student 2 leaves -> immediate publish removes stu_02 from childKeys
            val afterLeave = BusSummaryEngine.buildSummary(
                BusSummaryBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    school = sampleSchool,
                    route = sampleRoute(),
                    allSchoolStudents = listOf(s1, s2.copy(status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-12-13")),
                    studentDocIdByLongId = docIds,
                    nowMs = nowMs + 5_000L
                )
            )
            val res = publisher.publishImmediate(
                orgId = "org_1",
                summary = afterLeave,
                trigger = BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE,
                forceWrite = false
            )
            assertEquals(Result.success(true), res)
            assertEquals(2, writtenPayloads.size)
            assertEquals(listOf("stu_01"), writtenPayloads.last().childKeys)

            // Repeating identical state skips write via summaryHash dedup
            val dupRes = publisher.publishImmediate(
                orgId = "org_1",
                summary = afterLeave,
                trigger = BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE,
                forceWrite = false
            )
            assertEquals(Result.success(false), dupRes)
            assertEquals(2, writtenPayloads.size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun studentErasure_plansAndExecutesChildBusStatusBestEffortCleanupWithCountsOnlyAudit() = runBlocking {
        val inventory = StudentErasureInventory(
            studentDocId = "stu_01",
            schoolDocId = "sch_1",
            hasStudentDoc = true,
            hasChildSummaryDoc = true,
            childBusStatusDocIds = listOf("stu_01_20261212", "stu_01_20261213")
        )
        val plan = StudentErasurePlanner.buildPlan(
            orgId = "org_1",
            inventory = inventory,
            admNo = "ADM-1",
            options = StudentErasureOptions(keepFeeLedgerAndReceipts = true, dryRun = false, backupConfirmed = true)
        )

        val busAction = plan.actions.firstOrNull { it.kind == ErasureOperationKind.DELETE_CHILD_BUS_STATUS }
        assertNotNull(busAction)
        assertEquals("childBusStatus", busAction!!.targetCollection)
        assertEquals(listOf("stu_01_20261212", "stu_01_20261213"), busAction.targetDocIds)

        val cleanedBusStatusIds = mutableListOf<String>()
        var auditSummary = ""
        val fakeStore = object : StudentErasureStore {
            override suspend fun anonymiseStudentProfile(orgId: String, schoolDocId: String, studentDocId: String, anonymisedName: String, clearPhoto: Boolean) {}
            override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {}
            override suspend fun scrubConsentRecord(orgId: String, schoolDocId: String, studentDocId: String) {}
            override suspend fun revokeParentLinkCodesBatch(orgId: String, codesChunk: List<String>) {}
            override suspend fun anonymiseFeeReceiptsBatch(orgId: String, receiptDocIdsChunk: List<String>, anonymisedName: String) {}
            override suspend fun deleteSchoolSubcollectionDocsBatch(orgId: String, schoolDocId: String, subcollection: String, docIdsChunk: List<String>) {}
            override suspend fun deleteOrgSubcollectionDocsBatch(orgId: String, collection: String, docIdsChunk: List<String>) {}
            override suspend fun deleteChildBusStatusBestEffortBatch(orgId: String, docIdsChunk: List<String>) {
                cleanedBusStatusIds.addAll(docIdsChunk)
            }
            override suspend fun writeCountsOnlyAuditLog(orgId: String, schoolDocId: String, summaryCountsOnly: String) {
                auditSummary = summaryCountsOnly
            }
        }

        val execRes = StudentErasureExecutor.execute(plan, fakeStore)
        assertTrue(execRes.completed)
        assertEquals(listOf("stu_01_20261212", "stu_01_20261213"), cleanedBusStatusIds)
        assertTrue(auditSummary.contains("childBusStatusCleaned=2"))
        assertFalse(auditSummary.contains("stu_01"))
    }

    @Test
    fun dpdpNoticesAndOrgTeardown_includeM12SubcollectionsAndTtlCopyWithinLimits() {
        val en = PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_EN
        val hi = PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_HI
        assertTrue("EN notice (${en.length}) must be <= ${PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN}", en.length <= PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN)
        assertTrue("HI notice (${hi.length}) must be <= ${PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN}", hi.length <= PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN)
        assertTrue(en.contains("8 days"))
        assertTrue(en.contains("no GPS history"))
        assertTrue(en.contains("lawyer/CA"))
        assertTrue(hi.contains("8 दिन"))
        assertTrue(hi.contains("वकील/CA"))

        assertEquals(14, RetentionCategory.entries.size)
        assertEquals(13, DataCategoryKey.entries.size)
        assertTrue(DataCategoryKey.DRIVER_APP_LINK.defaultPurposeEn.contains("childBusStatus"))
        assertTrue(DataCategoryKey.DRIVER_APP_LINK.defaultPurposeEn.contains("busTrips"))

        val cols = OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS
        assertEquals(102, cols.size)
        assertEquals(cols.size, cols.toSet().size)
        assertTrue("busRoutes" in cols)
        assertTrue("childBusStatus" in cols)
        assertTrue("busTrips" in cols)
    }

    @Test
    fun m12Fixtures_allSixJsonFixturesMatchExactTransportT3Contract() {
        val driverDir = listOf(
            File("tests/fixtures/driver-link"),
            File("../tests/fixtures/driver-link")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Expected tests/fixtures/driver-link directory", driverDir)

        // 1. childBusStatus_created.json — valid initial BOARDED doc
        val created = parseJsonMap(File(driverDir!!, "childBusStatus_created.json").readText())
        val requiredBoardingKeys = setOf(
            "schemaVersion", "orgId", "childKey", "busKey", "date", "shift", "tripId",
            "driverUid", "status", "updatedAtMs", "serverTime", "expireAtMs"
        )
        val optionalBoardingKeys = setOf("boardedAtMs", "boardedStopOrder", "droppedAtMs", "droppedStopOrder")
        assertTrue(created.keys.containsAll(requiredBoardingKeys))
        assertTrue((created.keys - requiredBoardingKeys - optionalBoardingKeys).isEmpty())
        assertEquals(1L, created["schemaVersion"])
        assertEquals("BOARDED", created["status"])
        assertEquals(12, (created["tripId"] as String).length)
        val updMs = (created["updatedAtMs"] as Number).toLong()
        val expMs = (created["expireAtMs"] as Number).toLong()
        assertTrue(expMs > updMs && expMs <= updMs + 864_000_000L)

        // 2. childBusStatus_update_7keys.json — exact 7 mutable keys
        val update7 = parseJsonMap(File(driverDir, "childBusStatus_update_7keys.json").readText())
        assertEquals(
            setOf("status", "boardedAtMs", "boardedStopOrder", "droppedAtMs", "droppedStopOrder", "updatedAtMs", "serverTime"),
            update7.keys
        )
        assertEquals("DROPPED", update7["status"])

        // 3. childBusStatus_bad_extra_key.json — must fail allow-list check (extra childName/lat)
        val badExtra = parseJsonMap(File(driverDir, "childBusStatus_bad_extra_key.json").readText())
        val disallowed = badExtra.keys - requiredBoardingKeys - optionalBoardingKeys
        assertEquals(setOf("childName", "lat"), disallowed)

        // 4. busTrip_valid.json — exact 18 keys, stopsReached has zero lat/lng
        val tripValid = parseJsonMap(File(driverDir, "busTrip_valid.json").readText())
        val exactTripKeys = setOf(
            "schemaVersion", "orgId", "busKey", "tripId", "driverUid", "shift", "date",
            "startedAtMs", "endedAtMs", "endedBy", "distanceKm", "pingsSent",
            "stopsReached", "boardedCount", "droppedCount", "absentCount", "expireAtMs", "serverTime"
        )
        assertEquals(18, tripValid.size)
        assertEquals(exactTripKeys, tripValid.keys)
        @Suppress("UNCHECKED_CAST")
        val stopsValid = tripValid["stopsReached"] as List<Map<String, Any>>
        assertEquals(2, stopsValid.size)
        for (stop in stopsValid) {
            assertTrue(stop.keys.containsAll(setOf("order", "arrivedAtMs")))
            assertTrue((stop.keys - setOf("order", "arrivedAtMs", "departedAtMs")).isEmpty())
            assertFalse("lat" in stop || "lng" in stop)
        }

        // 5. busTrip_with_coords_invalid.json — must fail stopsReached allow-list because of lat/lng
        val tripBadCoords = parseJsonMap(File(driverDir, "busTrip_with_coords_invalid.json").readText())
        @Suppress("UNCHECKED_CAST")
        val stopsBad = tripBadCoords["stopsReached"] as List<Map<String, Any>>
        assertTrue(stopsBad.any { "lat" in it || "lng" in it })
        assertTrue((stopsBad.first().keys - setOf("order", "arrivedAtMs", "departedAtMs")).containsAll(setOf("lat", "lng")))

        // 6. busSummary_with_childKeys.json — valid busSummary with childKeys
        val busSummaryWithKeys = parseJsonMap(File(driverDir, "busSummary_with_childKeys.json").readText())
        val valRes = BusSummaryLocalSchemaValidator.validate(
            busSummaryWithKeys["orgId"] as String,
            busSummaryWithKeys["busKey"] as String,
            busSummaryWithKeys
        )
        assertTrue(valRes.failureReasonEn, valRes.valid)
        @Suppress("UNCHECKED_CAST")
        val childKeys = busSummaryWithKeys["childKeys"] as List<String>
        assertEquals(listOf("stu_01", "stu_02"), childKeys)
    }

    // Minimal deterministic JSON parser matching M10/M11 JVM tests (no org.json Android stub dependency)
    private fun parseJsonMap(raw: String): Map<String, Any> {
        val parser = SimpleJsonParser(raw)
        @Suppress("UNCHECKED_CAST")
        return parser.parseValue() as Map<String, Any>
    }

    private class SimpleJsonParser(private val s: String) {
        private var i = 0
        private fun skipWs() {
            while (i < s.length && s[i].isWhitespace()) i++
        }
        fun parseValue(): Any? {
            skipWs()
            return when (s[i]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { i += 4; true }
                'f' -> { i += 5; false }
                'n' -> { i += 4; null }
                else -> parseNumber()
            }
        }
        private fun parseObject(): Map<String, Any> {
            i++
            val map = LinkedHashMap<String, Any>()
            skipWs()
            if (s[i] == '}') { i++; return map }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                require(s[i] == ':')
                i++
                val v = parseValue()
                if (v != null) map[key] = v
                skipWs()
                if (s[i] == ',') { i++; continue }
                require(s[i] == '}')
                i++
                return map
            }
        }
        private fun parseArray(): List<Any> {
            i++
            val list = ArrayList<Any>()
            skipWs()
            if (s[i] == ']') { i++; return list }
            while (true) {
                val v = parseValue()
                if (v != null) list.add(v)
                skipWs()
                if (s[i] == ',') { i++; continue }
                require(s[i] == ']')
                i++
                return list
            }
        }
        private fun parseString(): String {
            i++
            val sb = StringBuilder()
            while (s[i] != '"') {
                if (s[i] == '\\') {
                    i++
                    sb.append(
                        when (s[i]) {
                            'n' -> '\n'
                            't' -> '\t'
                            '"' -> '"'
                            '\\' -> '\\'
                            else -> s[i]
                        }
                    )
                } else {
                    sb.append(s[i])
                }
                i++
            }
            i++
            return sb.toString()
        }
        private fun parseNumber(): Number {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "-+.eE")) i++
            val tok = s.substring(start, i)
            return if ('.' in tok || 'e' in tok || 'E' in tok) tok.toDouble() else tok.toLong()
        }
    }
}
