package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.BusSummaryBatchWriter
import com.example.data.cloud.BusSummaryPublisher
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.AccessLevel
import com.example.domain.BackupExportDataset
import com.example.domain.BackupExportScope
import com.example.domain.BackupExportZipEngine
import com.example.domain.BuiltBusSummary
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.BusSummaryRouteSpec
import com.example.domain.BusSummarySanitizer
import com.example.domain.BusSummaryTrigger
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.DataCategoryKey
import com.example.domain.DriverAddValidation
import com.example.domain.DriverBridgeAccessPolicy
import com.example.domain.DriverLinkBackupCsvEngine
import com.example.domain.DriverLinkBackupRecord
import com.example.domain.DriverLinkCodeEngine
import com.example.domain.DriverLinkCodeRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.PrivacyNoticeTemplateRenderer
import com.example.domain.RetentionCategory
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocumentType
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
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Random
import java.util.zip.ZipInputStream

class BusSummaryM10Test {

    private val nowMs = 1_796_800_000_000L

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School • सूर्योदय पब्लिक स्कूल",
        address = "12 Station Road, Lucknow",
        mobile = "9812345678",
        email = "office@sunrise.example"
    )

    private fun stop(idx: Int, time: String = "07:${(10 + idx).coerceAtMost(59)}"): TransportStop =
        TransportStop(
            stopId = "stop_$idx",
            stopName = "Stop $idx • स्टॉप $idx",
            pickupTime = time,
            monthlyFeeRs = 600
        )

    private fun sampleRoute(
        id: String = "bus_north_1",
        schoolId: String = "sch_1",
        stops: List<TransportStop> = listOf(stop(2, "07:20"), stop(1, "7:10 AM")),
        active: Boolean = true
    ): TransportRouteRecord = TransportRouteRecord(
        id = id,
        schoolId = schoolId,
        routeName = "North Bus 1",
        vehicleNumber = "UP32 AB 1234",
        vehicleType = "Bus",
        seatCapacity = 42,
        driverName = "Ramesh Kumar (DL-SECRET)",
        driverPhone = "9876543210",
        monthlyFeeRs = 800,
        stops = stops,
        active = active
    )

    private fun sampleStudent(
        id: Long,
        routeId: String = "bus_north_1",
        stopId: String = "stop_1",
        usesTransport: Boolean = true,
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = "",
        name: String = "Student $id",
        className: String = "5",
        section: String = "A",
        rollNo: Int = id.toInt()
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-$id",
        name = name,
        fatherName = "Father Secret $id",
        motherName = "Mother Secret $id",
        dob = "2016-05-10",
        mobile = "98111000${(10 + id).coerceAtMost(99)}",
        secondMobile = "99111000${(10 + id).coerceAtMost(99)}",
        address = "Private Home Address $id",
        photoBase64 = "data:image/jpeg;base64,SENSITIVE_BASE64_$id",
        className = className,
        section = section,
        rollNo = rollNo,
        usesTransport = usesTransport,
        transportRouteId = routeId,
        transportStopId = stopId,
        status = status,
        leftDate = leftDate
    )

    private fun baseInput(
        route: TransportRouteRecord = sampleRoute(),
        students: List<StudentEntity> = emptyList(),
        certificates: List<SchoolCertificateRecord> = emptyList(),
        vehicleDocs: List<TransportVehicleDocumentRecord> = emptyList(),
        existingDrivers: List<String> = listOf("driver_uid_01"),
        photoUrls: Map<String, String> = emptyMap(),
        suppressPhotos: Set<String> = emptySet(),
        guardianCounts: Map<String, Int> = emptyMap(),
        routeSpecs: List<BusSummaryRouteSpec> = emptyList(),
        forceInactive: Boolean = false,
        maxBytes: Int = BusSummaryContract.MAX_DOCUMENT_BYTES
    ): BusSummaryBuildInput = BusSummaryBuildInput(
        orgId = "org_1",
        schoolDocId = "sch_1",
        school = sampleSchool,
        route = route,
        allSchoolStudents = students,
        studentDocIdByLongId = students.associate { it.id to "stu_${it.id}" },
        certificates = certificates,
        vehicleDocuments = vehicleDocs,
        existingDriverUids = existingDrivers,
        existingPhotoUrlByChildKey = photoUrls,
        suppressPhotoChildKeys = suppressPhotos,
        guardianCountByChildKey = guardianCounts,
        explicitRouteSpecs = routeSpecs,
        forceInactive = forceInactive,
        nowMs = nowMs,
        maxDocumentBytes = maxBytes
    )

    @Test
    fun buildSummary_excludesLeftArchivedTcAndNonTransportStudents() {
        val activeOk = sampleStudent(1L, stopId = "stop_1", name = "Aarav Sharma")
        val leftStu = sampleStudent(2L, stopId = "stop_1", status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-12-01", name = "Left Boy")
        val archivedStu = sampleStudent(3L, stopId = "stop_1", status = StudentLifecycle.STATUS_ARCHIVED, name = "Archived Girl")
        val noTransport = sampleStudent(4L, stopId = "stop_1", usesTransport = false, name = "No Transport")
        val otherBus = sampleStudent(5L, routeId = "bus_other", stopId = "stop_1", name = "Other Bus")
        val tcStu = sampleStudent(6L, stopId = "stop_1", name = "TC Issued Student")
        val tcCert = SchoolCertificateRecord(
            id = "cert_tc_6",
            schoolId = "sch_1",
            session = "2026-2027",
            certificateType = CertificateType.TC,
            certificateNumber = "TC-2026-006",
            deviceNodeCode = "D1",
            sequenceNo = 6,
            issueDateIso = "2026-12-05",
            studentId = "stu_6",
            studentName = "TC Issued Student",
            studentAdmNo = "ADM-6",
            fatherName = "F6",
            motherName = "M6",
            dob = "2016-01-01",
            className = "5",
            section = "A",
            rollNo = 6,
            status = CertificateStatus.ISSUED,
            issuedByUid = "owner_1",
            issuedByName = "Owner",
            issuedAtMs = nowMs
        )

        val built = BusSummaryEngine.buildSummary(
            baseInput(
                students = listOf(activeOk, leftStu, archivedStu, noTransport, otherBus, tcStu),
                certificates = listOf(tcCert),
                photoUrls = mapOf(
                    "stu_1" to "https://cdn.example.com/stu_1.jpg",
                    "stu_2" to "https://cdn.example.com/stu_2.jpg"
                ),
                guardianCounts = mapOf("stu_1" to 2)
            )
        )

        val validation = BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", built.payload)
        assertTrue("Expected valid payload: ${validation.failureReasonEn}", validation.valid)
        assertEquals(1, built.studentCount)
        val routes = built.payload["routes"] as List<*>
        val routeMap = routes[0] as Map<*, *>
        val stops = routeMap["stops"] as List<*>
        val allStudentMaps = stops.flatMap { (it as Map<*, *>)["students"] as List<*> }
        assertEquals(1, allStudentMaps.size)
        val stMap = allStudentMaps[0] as Map<*, *>
        assertEquals("stu_1", stMap["childKey"])
        assertEquals("https://cdn.example.com/stu_1.jpg", stMap["photoUrl"])
        assertEquals(2, stMap["guardianCount"])
        val dump = built.payload.toString()
        assertFalse(dump.contains("9876543210"))
        assertFalse(dump.contains("DL-SECRET"))
        assertFalse(dump.contains("SENSITIVE_BASE64"))
        assertFalse(dump.contains("Left Boy"))
        assertFalse(dump.contains("Archived Girl"))
        assertFalse(dump.contains("TC Issued Student"))
    }

    @Test
    fun buildSummary_handlesEmptyBusAndPhotoConsentWithdrawal() {
        val stu = sampleStudent(11L, stopId = "stop_1", name = "Meera Verma")
        val withConsent = BusSummaryEngine.buildSummary(
            baseInput(
                route = sampleRoute(stops = listOf(stop(1, "7:30 AM"))),
                students = listOf(stu),
                photoUrls = mapOf("stu_11" to "https://cdn.example.com/11.jpg")
            )
        )
        val withdrawn = BusSummaryEngine.buildSummary(
            baseInput(
                route = sampleRoute(stops = listOf(stop(1, "7:30 AM"))),
                students = listOf(stu),
                photoUrls = mapOf("stu_11" to "https://cdn.example.com/11.jpg"),
                suppressPhotos = setOf("stu_11")
            )
        )
        assertNotEquals(withConsent.summaryHash, withdrawn.summaryHash)
        val stMap = (((withdrawn.payload["routes"] as List<*>)[0] as Map<*, *>)["stops"] as List<*>)[0]
            .let { ((it as Map<*, *>)["students"] as List<*>)[0] as Map<*, *> }
        assertFalse("Withdrawn photoUrl must be omitted", stMap.containsKey("photoUrl"))

        val emptyBus = BusSummaryEngine.buildSummary(
            baseInput(route = sampleRoute(stops = emptyList()), students = emptyList())
        )
        assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", emptyBus.payload).valid)
        assertEquals(0, emptyBus.studentCount)
        assertEquals(0, emptyBus.stopCount)
    }

    @Test
    fun buildSummary_preservesStopOrderAndNormalizesTimeHHmm() {
        val stops = listOf(
            TransportStop("s1", "First Stop", "7:05 AM"),
            TransportStop("s2", "Second Stop", "2:15 PM"),
            TransportStop("s3", "Bad Time Stop", "invalid-time"),
            TransportStop("s4", "24h Stop", "18:09")
        )
        val built = BusSummaryEngine.buildSummary(baseInput(route = sampleRoute(stops = stops)))
        val builtStops = (((built.payload["routes"] as List<*>)[0] as Map<*, *>)["stops"] as List<*>)
            .map { it as Map<*, *> }
        assertEquals(listOf(1, 2, 3, 4), builtStops.map { it["order"] })
        assertEquals("07:05", builtStops[0]["plannedTime"])
        assertEquals("14:15", builtStops[1]["plannedTime"])
        assertNull("Invalid plannedTime must be omitted", builtStops[2]["plannedTime"])
        assertEquals("18:09", builtStops[3]["plannedTime"])
    }

    @Test
    fun buildSummary_vehicleChecksExcludesDocNumbersPhotosNotesAndKeepsLatestExpiryOnly() {
        val docs = listOf(
            TransportVehicleDocumentRecord(
                id = "doc_ins_old",
                schoolId = "sch_1",
                routeId = "bus_north_1",
                vehicleNumber = "UP32 AB 1234",
                docType = VehicleDocumentType.INSURANCE,
                documentNumber = "POL-OLD-999",
                expiryDateIso = "2026-05-01",
                photoBase64 = "data:image/png;base64,SECRET",
                note = "Secret agent phone 9988776655"
            ),
            TransportVehicleDocumentRecord(
                id = "doc_ins_new",
                schoolId = "sch_1",
                routeId = "bus_north_1",
                vehicleNumber = "UP32 AB 1234",
                docType = VehicleDocumentType.INSURANCE,
                documentNumber = "POL-NEW-888",
                expiryDateIso = "2027-08-31",
                note = "Private note"
            ),
            TransportVehicleDocumentRecord(
                id = "doc_puc",
                schoolId = "sch_1",
                routeId = "",
                vehicleNumber = "up32 ab 1234",
                docType = VehicleDocumentType.PUC,
                documentNumber = "PUC-1234",
                expiryDateIso = "2027-01-15"
            ),
            TransportVehicleDocumentRecord(
                id = "doc_bad_date",
                schoolId = "sch_1",
                routeId = "bus_north_1",
                vehicleNumber = "UP32 AB 1234",
                docType = VehicleDocumentType.PERMIT,
                documentNumber = "PERMIT-555",
                expiryDateIso = "2027-99-99"
            )
        )

        val built = BusSummaryEngine.buildSummary(baseInput(vehicleDocs = docs))
        @Suppress("UNCHECKED_CAST")
        val vc = built.payload["vehicleChecks"] as Map<String, Any>
        assertEquals("2027-08-31", vc["insuranceExpiry"])
        assertEquals("2027-01-15", vc["pucExpiry"])
        assertFalse(vc.containsKey("permitExpiry"))
        assertTrue((vc.keys - BusSummaryContract.ALLOWED_VEHICLE_CHECK_KEYS).isEmpty())
        val dump = built.payload.toString()
        assertFalse(dump.contains("POL-NEW-888"))
        assertFalse(dump.contains("PUC-1234"))
        assertFalse(dump.contains("9988776655"))
    }

    @Test
    fun buildSummary_dualMorningEveningRoutesAndCaps_enforcedWithTrimmingUnderByteBudget() {
        val stops45 = (1..45).map { stop(it) }
        val students75 = (1..75).map { idx ->
            sampleStudent(
                id = idx.toLong(),
                stopId = "stop_${((idx - 1) % 30) + 1}",
                name = "छात्र नाम लंबा ${"अ".repeat(30)} #$idx"
            )
        }
        val specMorning = BusSummaryRouteSpec(
            routeName = "Morning Pickup",
            shift = BusSummaryContract.SHIFT_MORNING,
            stops = stops45.take(25),
            assignedStudents = students75.take(40)
        )
        val specEvening = BusSummaryRouteSpec(
            routeName = "Evening Drop",
            shift = BusSummaryContract.SHIFT_EVENING,
            stops = stops45.drop(25),
            assignedStudents = students75.drop(40)
        )
        val specExtra3 = BusSummaryRouteSpec(
            routeName = "Ignored Third Route",
            shift = BusSummaryContract.SHIFT_BOTH,
            stops = listOf(stop(99)),
            assignedStudents = emptyList()
        )

        // Normal cap enforcement (40 stops, 60 students, <= 2 routes)
        val capped = BusSummaryEngine.buildSummary(
            baseInput(
                routeSpecs = listOf(specMorning, specEvening, specExtra3),
                photoUrls = (1..75).associate { "stu_$it" to "https://cdn.example.com/photo_$it.jpg" }
            )
        )
        assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", capped.payload).valid)
        assertEquals(2, capped.routeCount)
        assertTrue(capped.stopCount <= BusSummaryContract.MAX_STOPS_PER_BUS)
        assertTrue(capped.studentCount <= BusSummaryContract.MAX_STUDENTS_PER_BUS)
        assertTrue("Over-cap bus should mark truncated=true", capped.truncated)

        // Tight byte budget forces photoUrl stripping first, then trailing trimming
        val tight = BusSummaryEngine.buildSummary(
            baseInput(
                routeSpecs = listOf(specMorning, specEvening),
                photoUrls = (1..75).associate { "stu_$it" to "https://cdn.example.com/very/long/url/segment/photo_$it.jpg" },
                maxBytes = 3_500
            )
        )
        assertTrue(tight.truncated)
        assertTrue("Expected ${tight.estimatedBytes} < 3500", tight.estimatedBytes < 3_500)
        assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", "bus_north_1", tight.payload).valid)
    }

    @Test
    fun buildSummary_summaryHashStableAcrossVolatileMetadata() {
        val base = BusSummaryEngine.buildSummary(baseInput(students = listOf(sampleStudent(1L))))
        val mutatedVolatile = LinkedHashMap<String, Any>(base.payload).apply {
            put("updatedAtMs", nowMs + 999_999L)
            put("publishedAtMs", nowMs + 999_999L)
            put("driverUids", listOf("d1", "d2"))
            put("lastLinkCode", "DRVC1234")
            put("summaryHash", "0000000000000000")
        }
        assertEquals(base.summaryHash, BusSummaryEngine.computeSummaryHash(mutatedVolatile))

        val renamedBus = BusSummaryEngine.buildSummary(
            baseInput(route = sampleRoute().copy(routeName = "South Bus 9"), students = listOf(sampleStudent(1L)))
        )
        assertNotEquals(base.summaryHash, renamedBus.summaryHash)
    }

    @Test
    fun buildSummary_propertyTest_220RandomizedSeedsNeverLeakOrExceedBudget() {
        val rng = Random(10_2026L)
        val phoneLeakMarker = "9898767654"
        val licenceLeakMarker = "DL042026999"

        repeat(220) { iter ->
            val stopCount = rng.nextInt(52)
            val stops = (1..stopCount).map { sIdx ->
                TransportStop(
                    stopId = "s_$sIdx",
                    stopName = "स्टॉप $sIdx ${"क".repeat(rng.nextInt(1, 25))} 👨‍👩‍👧 $sIdx",
                    pickupTime = when (rng.nextInt(4)) {
                        0 -> "07:${(10 + rng.nextInt(50))}"
                        1 -> "2:${(10 + rng.nextInt(45))} PM"
                        2 -> "bad-time"
                        else -> ""
                    }
                )
            }
            val stuCount = rng.nextInt(80)
            val students = (1..stuCount).map { stIdx ->
                val isLeft = rng.nextInt(5) == 0
                val isArchived = !isLeft && rng.nextInt(7) == 0
                val usesTr = rng.nextInt(8) != 0
                val targetStop = if (stops.isNotEmpty()) stops[rng.nextInt(stops.size)].stopId else "s_1"
                StudentEntity(
                    id = stIdx.toLong(),
                    schoolId = 1L,
                    session = "2026-2027",
                    admNo = "ADM-$iter-$stIdx",
                    name = "बच्चा $stIdx ${"र".repeat(rng.nextInt(1, 28))}",
                    fatherName = "GuardianSecret_$phoneLeakMarker",
                    motherName = "MotherSecret_$iter",
                    dob = "2016-01-01",
                    mobile = phoneLeakMarker,
                    secondMobile = phoneLeakMarker,
                    address = "Secret Colony $iter",
                    photoBase64 = "data:image/jpeg;base64,LEAK_BLOB",
                    className = "${1 + rng.nextInt(12)}",
                    section = listOf("A", "B", "C")[rng.nextInt(3)],
                    rollNo = stIdx,
                    usesTransport = usesTr,
                    transportRouteId = if (rng.nextInt(9) == 0) "other_bus" else "bus_prop_$iter",
                    transportStopId = targetStop,
                    status = when {
                        isLeft -> StudentLifecycle.STATUS_LEFT
                        isArchived -> StudentLifecycle.STATUS_ARCHIVED
                        else -> StudentLifecycle.STATUS_ACTIVE
                    },
                    leftDate = if (isLeft) "2026-11-01" else ""
                )
            }
            val route = TransportRouteRecord(
                id = "bus_prop_$iter",
                schoolId = "sch_1",
                routeName = "बस रूट $iter ${"ख".repeat(rng.nextInt(1, 25))}",
                vehicleNumber = "UP32 Z ${1000 + iter}",
                driverName = "Driver ($licenceLeakMarker)",
                driverPhone = phoneLeakMarker,
                stops = stops,
                active = rng.nextBoolean()
            )
            val vDocs = listOf(
                TransportVehicleDocumentRecord(
                    id = "vd_$iter",
                    schoolId = "sch_1",
                    routeId = route.id,
                    vehicleNumber = route.vehicleNumber,
                    docType = VehicleDocumentType.entries[rng.nextInt(VehicleDocumentType.entries.size)],
                    documentNumber = licenceLeakMarker,
                    expiryDateIso = if (rng.nextBoolean()) "2027-06-30" else "bad-date",
                    note = "Call $phoneLeakMarker"
                )
            )
            val built = BusSummaryEngine.buildSummary(
                BusSummaryBuildInput(
                    orgId = "org_prop",
                    schoolDocId = "sch_1",
                    school = sampleSchool,
                    route = route,
                    allSchoolStudents = students,
                    studentDocIdByLongId = students.associate { it.id to "stu_prop_${it.id}" },
                    vehicleDocuments = vDocs,
                    existingDriverUids = List(rng.nextInt(4)) { "drv_$it" },
                    existingPhotoUrlByChildKey = students.associate {
                        "stu_prop_${it.id}" to if (rng.nextBoolean()) "https://cdn.example.com/${it.id}.jpg" else "data:image/jpeg;base64,BAD"
                    },
                    nowMs = nowMs
                )
            )

            val res = BusSummaryLocalSchemaValidator.validate("org_prop", route.id, built.payload)
            assertTrue("Iter $iter invalid: ${res.failureReasonEn}", res.valid)
            assertTrue("Iter $iter exceeded 90KB: ${built.estimatedBytes}", built.estimatedBytes < BusSummaryContract.MAX_DOCUMENT_BYTES)
            val allKeys = BusSummarySanitizer.collectAllKeys(built.payload)
            assertTrue("Iter $iter had forbidden keys: ${allKeys.intersect(BusSummaryContract.FORBIDDEN_KEYS)}", allKeys.intersect(BusSummaryContract.FORBIDDEN_KEYS).isEmpty())
            val dump = built.payload.toString()
            assertFalse("Iter $iter leaked phone", dump.contains(phoneLeakMarker))
            assertFalse("Iter $iter leaked licence/doc no", dump.contains(licenceLeakMarker))
            assertFalse("Iter $iter leaked base64", dump.contains("LEAK_BLOB"))
            // Check no LEFT or ARCHIVED childKey present
            val activeKeys = students.filter { it.status == StudentLifecycle.STATUS_ACTIVE }
                .map { "stu_prop_${it.id}" }.toSet()
            val routesList = built.payload["routes"] as List<*>
            for (rObj in routesList) {
                for (sObj in (rObj as Map<*, *>)["stops"] as List<*>) {
                    for (stObj in (sObj as Map<*, *>)["students"] as List<*>) {
                        val ck = (stObj as Map<*, *>)["childKey"] as String
                        assertTrue("Iter $iter included non-active childKey $ck", ck in activeKeys)
                    }
                }
            }
            // Verify UTF-8 has zero replacement characters or split surrogates
            for (ch in dump) {
                assertFalse("Iter $iter contained unpaired or replacement char", ch == '\uFFFD')
            }
        }
    }

    @Test
    fun fixtures_validAcceptedAndInvalidRejectedByLocalValidator() {
        val dir = listOf(
            File("tests/fixtures/driver-link"),
            File("../tests/fixtures/driver-link")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Expected tests/fixtures/driver-link directory", dir)

        val validFiles = listOf("busSummary_minimal.json", "busSummary_full_caps.json", "busSummary_left_removed.json")
        for (name in validFiles) {
            val map = parseJsonMap(File(dir!!, name).readText())
            val res = BusSummaryLocalSchemaValidator.validate(
                orgId = map["orgId"] as String,
                busKey = map["busKey"] as String,
                payload = map
            )
            assertTrue("Expected valid fixture $name, got: ${res.failureReasonEn}", res.valid)
        }

        val invalidFiles = listOf("busSummary_over_cap.json", "busSummary_forbidden_key.json", "busSummary_wrong_type.json")
        for (name in invalidFiles) {
            val map = parseJsonMap(File(dir!!, name).readText())
            val res = BusSummaryLocalSchemaValidator.validate(
                orgId = map["orgId"] as String,
                busKey = map["busKey"] as String,
                payload = map
            )
            assertFalse("Expected invalid fixture $name to be rejected", res.valid)
        }
    }

    @Test
    fun driverLinkCodeEngine_generationValidationTokenShareAndMask() {
        val rec = DriverLinkCodeEngine.createCodeRecord(
            orgId = "org_1",
            schoolId = "sch_1",
            busKey = "bus_north_1",
            createdByUid = "owner_1",
            nowMs = nowMs
        )
        assertEquals(8, rec.code.length)
        assertTrue(DriverLinkCodeEngine.isValidCodeFormat(rec.code))
        assertEquals(1, rec.maxUses)
        assertEquals(1, rec.usesLeft)
        assertEquals(nowMs + 7 * 86_400_000L, rec.expiresAtMs)
        assertEquals("org_1~${rec.code}", rec.linkToken)
        assertEquals("org_1" to rec.code, DriverLinkCodeEngine.parseLinkToken(rec.linkToken))

        // Validate redeem outcomes
        assertEquals(
            DriverAddValidation.Allowed,
            DriverLinkCodeEngine.validateAddDriver(rec, "org_1", "bus_north_1", "ACTIVE", listOf("d1"), "d2", nowMs + 1000)
        )
        assertEquals(
            DriverAddValidation.AlreadyLinked,
            DriverLinkCodeEngine.validateAddDriver(rec, "org_1", "bus_north_1", "ACTIVE", listOf("d1"), "d1", nowMs + 1000)
        )
        assertTrue(
            DriverLinkCodeEngine.validateAddDriver(rec, "org_1", "bus_north_1", "ACTIVE", listOf("d1", "d2"), "d3", nowMs + 1000) is DriverAddValidation.Rejected
        )
        assertTrue(
            DriverLinkCodeEngine.validateAddDriver(rec, "org_1", "bus_north_1", "INACTIVE", emptyList(), "d1", nowMs + 1000) is DriverAddValidation.Rejected
        )
        assertTrue(
            DriverLinkCodeEngine.validateAddDriver(rec, "org_1", "bus_north_1", "ACTIVE", emptyList(), "d1", rec.expiresAtMs + 1) is DriverAddValidation.Rejected
        )
        assertTrue(
            DriverLinkCodeEngine.validateAddDriver(rec.copy(revoked = true), "org_1", "bus_north_1", "ACTIVE", emptyList(), "d1", nowMs + 1000) is DriverAddValidation.Rejected
        )
        assertTrue(
            DriverLinkCodeEngine.validateAddDriver(rec.copy(usesLeft = 0), "org_1", "bus_north_1", "ACTIVE", emptyList(), "d1", nowMs + 1000) is DriverAddValidation.Rejected
        )

        val shareEn = DriverLinkCodeEngine.buildShareMessage("Sunrise School", "North Bus", "UP32 AB 1234", rec.linkToken, rec.expiresAtMs, false)
        assertTrue(shareEn.contains(rec.linkToken))
        assertEquals("…2345", DriverLinkCodeEngine.maskDriverUidTail("driver_uid_abc12345"))
    }

    @Test
    fun driverBridgeAccessPolicy_roleMatrixMatchesRules() {
        fun member(
            role: OrgRole = OrgRole.OTHER,
            status: MemberStatus = MemberStatus.ACTIVE,
            schools: List<String> = listOf("sch_1"),
            perms: MemberPermissions = MemberPermissions()
        ) = MemberAccessProfile(
            uid = "u1",
            role = role,
            status = status,
            allSchools = role == OrgRole.OWNER,
            allowedSchoolIds = schools,
            permissions = perms
        )

        val owner = member(OrgRole.OWNER)
        val transportEdit = member(perms = MemberPermissions(transport = AccessLevel.EDIT))
        val settingsEdit = member(perms = MemberPermissions(settings = AccessLevel.EDIT))
        val transportView = member(perms = MemberPermissions(transport = AccessLevel.VIEW))
        val studentsEdit = member(perms = MemberPermissions(students = AccessLevel.EDIT))
        val feeClerk = member(perms = MemberPermissions(fees = AccessLevel.EDIT))
        val teacher = member(role = OrgRole.TEACHER, perms = MemberPermissions(marks = AccessLevel.EDIT))
        val otherSchool = member(schools = listOf("sch_2"), perms = MemberPermissions(transport = AccessLevel.EDIT))
        val pending = member(status = MemberStatus.REMOVED, perms = MemberPermissions(transport = AccessLevel.EDIT))

        assertTrue(DriverBridgeAccessPolicy.canManageDriverLinks(owner, "sch_1"))
        assertTrue(DriverBridgeAccessPolicy.canManageDriverLinks(transportEdit, "sch_1"))
        assertTrue(DriverBridgeAccessPolicy.canManageDriverLinks(settingsEdit, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canManageDriverLinks(transportView, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canManageDriverLinks(studentsEdit, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canManageDriverLinks(feeClerk, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canManageDriverLinks(teacher, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canManageDriverLinks(otherSchool, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canManageDriverLinks(pending, "sch_1"))

        assertTrue(DriverBridgeAccessPolicy.canWriteBusSummary(studentsEdit, "sch_1"))
        assertTrue(DriverBridgeAccessPolicy.canViewBusSummary(transportView, "sch_1"))
        assertFalse(DriverBridgeAccessPolicy.canWriteBusSummary(transportView, "sch_1"))
    }

    @Test
    fun busSummaryPublisher_debouncesDeduplicatesRetriesAndTracksDiagnostics() = runBlocking {
        var failNext = false
        val batches = mutableListOf<List<BuiltBusSummary>>()
        val fakeWriter = object : BusSummaryBatchWriter {
            override suspend fun writeBatch(orgId: String, summaries: List<BuiltBusSummary>): Result<Int> {
                if (failNext) {
                    failNext = false
                    return Result.failure(IllegalStateException("Simulated offline"))
                }
                batches += summaries
                return Result.success(summaries.size)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = BusSummaryPublisher(
                writer = fakeWriter,
                scope = scope,
                debounceMs = 60L,
                nowProvider = { nowMs }
            )
            val s1 = BusSummaryEngine.buildSummary(baseInput(students = listOf(sampleStudent(1L))))
            val s2 = BusSummaryEngine.buildSummary(
                baseInput(route = sampleRoute().copy(routeName = "Coalesced Name"), students = listOf(sampleStudent(1L)))
            )

            // Coalesce rapid updates for the same bus within debounce window
            publisher.enqueue("org_1", s1, BusSummaryTrigger.ROUTE_OR_STOP_EDIT)
            publisher.enqueue("org_1", s2, BusSummaryTrigger.STUDENT_PROFILE_EDIT)
            delay(140L)

            assertEquals(1, batches.size)
            assertEquals(1, batches[0].size)
            assertEquals(s2.summaryHash, batches[0][0].summaryHash)

            // Duplicate hash is skipped
            publisher.enqueue("org_1", s2, BusSummaryTrigger.MANUAL_SYNC)
            delay(140L)
            assertEquals(1, batches.size)

            // Failure queues retry, next flush succeeds
            failNext = true
            val s3 = BusSummaryEngine.buildSummary(
                baseInput(route = sampleRoute().copy(routeName = "Retry Name"), students = listOf(sampleStudent(1L)))
            )
            publisher.enqueue("org_1", s3, BusSummaryTrigger.BUS_OR_DRIVER_EDIT)
            delay(140L)
            assertEquals(1, batches.size)
            val retried = publisher.flushNow()
            assertEquals(1, retried)
            assertEquals(2, batches.size)

            val diag = publisher.busDiagnostics.value["bus_north_1"]
            assertNotNull(diag)
            assertTrue(diag!!.recentTriggers.any { it.outcome == "SKIPPED_UNCHANGED" })
            assertTrue(diag.recentTriggers.any { it.outcome == "WRITTEN" })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun backupCsvOrgCleanupAndDpdpPrivacyNotice_includeM10() {
        val records = listOf(
            DriverLinkBackupRecord("sch_1", "bus_1", "=North, \"Bus\"", "UP32 AB 1", "ACTIVE", listOf("d1", "d2"), 100L),
            DriverLinkBackupRecord("sch_1", "bus_2", "दक्षिण बस", "UP32 CD 2", "INACTIVE", emptyList(), 200L)
        )
        val csv = DriverLinkBackupCsvEngine.exportCsv(records)
        assertTrue(csv.startsWith("\uFEFF"))
        val parsed = DriverLinkBackupCsvEngine.parseCsvIdempotent(csv + "\r\n\"sch_1\",\"bus_1\",\"=North, \"\"Bus\"\"\",\"UP32 AB 1\",\"ACTIVE\",\"d1\",\"50\"")
        assertEquals(2, parsed.size)
        assertEquals(listOf("d1", "d2"), parsed.first { it.busKey == "bus_1" }.driverUids)
        assertEquals("दक्षिण बस", parsed.first { it.busKey == "bus_2" }.busName)

        // Owner backup ZIP includes driver_links.csv
        val owner = MemberAccessProfile(
            uid = "owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val zipRes = BackupExportZipEngine.buildBackupZip(
            dataset = BackupExportDataset(
                orgName = "Sunrise",
                scope = BackupExportScope.ORGANISATION,
                schools = listOf(sampleSchool),
                schoolDocIdByStableId = mapOf(1L to "sch_1"),
                classGroups = emptyList(),
                schoolClasses = emptyList(),
                subjects = emptyList(),
                students = emptyList(),
                marks = emptyList(),
                feeStructures = emptyList(),
                feeOverrides = emptyList(),
                feeReceipts = emptyList(),
                attendanceSheets = emptyList(),
                teachers = emptyList(),
                cashBookEntries = emptyList(),
                certificates = emptyList(),
                driverLinks = records,
                activeSession = "2026-2027"
            ),
            actorMember = owner,
            exportedAtMs = nowMs
        ).getOrThrow()
        assertTrue("driver_links.csv" in zipRes.includedFiles)
        val entries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(zipRes.zipBytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries += e.name
            }
        }
        assertTrue("driver_links.csv" in entries)

        // Org delete cleanup includes busSummaries and driverLinkCodes
        assertTrue("busSummaries" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("driverLinkCodes" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)

        // DPDP retention & privacy notice mention Driver App cleanly
        assertEquals("driver_app_link_data", RetentionCategory.DRIVER_APP_LINK_DATA.id)
        assertEquals("driver_app_link", DataCategoryKey.DRIVER_APP_LINK.id)
        val noticeEn = PrivacyNoticeTemplateRenderer.buildSections(
            profile = SchoolPrivacyProfile(schoolId = "sch_1"),
            schoolDisplayName = "Sunrise Public School",
            isHindi = false
        ).joinToString("\n") { it.body }
        assertTrue(noticeEn.contains("Transport Driver app"))
    }

    private fun parseJsonMap(jsonText: String): Map<String, Any> {
        var pos = 0
        fun skipWs() {
            while (pos < jsonText.length && jsonText[pos].isWhitespace()) pos++
        }
        fun parseString(): String {
            pos++ // '"'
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
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }
        fun parseValue(): Any? {
            skipWs()
            if (pos >= jsonText.length) return null
            return when (val ch = jsonText[pos]) {
                '{' -> {
                    pos++
                    val map = LinkedHashMap<String, Any>()
                    skipWs()
                    if (pos < jsonText.length && jsonText[pos] == '}') {
                        pos++
                        return map
                    }
                    while (pos < jsonText.length) {
                        skipWs()
                        val key = parseString()
                        skipWs()
                        if (pos < jsonText.length && jsonText[pos] == ':') pos++
                        val v = parseValue()
                        if (v != null) map[key] = v
                        skipWs()
                        if (pos < jsonText.length && jsonText[pos] == ',') {
                            pos++
                        } else {
                            if (pos < jsonText.length && jsonText[pos] == '}') pos++
                            break
                        }
                    }
                    map
                }
                '[' -> {
                    pos++
                    val list = ArrayList<Any>()
                    skipWs()
                    if (pos < jsonText.length && jsonText[pos] == ']') {
                        pos++
                        return list
                    }
                    while (pos < jsonText.length) {
                        parseValue()?.let { list.add(it) }
                        skipWs()
                        if (pos < jsonText.length && jsonText[pos] == ',') {
                            pos++
                        } else {
                            if (pos < jsonText.length && jsonText[pos] == ']') pos++
                            break
                        }
                    }
                    list
                }
                '"' -> parseString()
                't', 'f' -> {
                    if (jsonText.startsWith("true", pos)) {
                        pos += 4; true
                    } else {
                        pos += 5; false
                    }
                }
                'n' -> {
                    pos += 4; null
                }
                else -> {
                    val start = pos
                    while (pos < jsonText.length && (jsonText[pos].isDigit() || jsonText[pos] in charArrayOf('-', '+', '.', 'e', 'E'))) {
                        pos++
                    }
                    val token = jsonText.substring(start, pos)
                    token.toLongOrNull() ?: token.toDoubleOrNull() ?: token
                }
            }
        }
        @Suppress("UNCHECKED_CAST")
        return parseValue() as Map<String, Any>
    }
}
