package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.BusRouteBatchWriter
import com.example.data.cloud.BusRoutePublisher
import com.example.data.cloud.ChildSummaryBatchWriter
import com.example.data.cloud.ChildSummaryPublisher
import com.example.data.cloud.ExistingSummaryMeta
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.SummaryWriteOp
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.BuiltBusRoute
import com.example.domain.BusRouteEngine
import com.example.domain.BusRouteLocalSchemaValidator
import com.example.domain.BusRouteTrigger
import com.example.domain.BusViewerBuildInput
import com.example.domain.BusViewerEngine
import com.example.domain.CalendarHoliday
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.ChildSummaryM17Builder
import com.example.domain.ChildSummaryTrigger
import com.example.domain.ClassDiaryEntry
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamCategoryType
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.HalfWorkingDayEntry
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentMeetingRecord
import com.example.domain.PeriodSlot
import com.example.domain.PtmStudentCallEntry
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolNoticeRecord
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SlotType
import com.example.domain.TimetableCell
import com.example.domain.TransportPlanEngine
import com.example.domain.TransportPlanTier
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * TASK M17 — Unit tests for:
 * 1. `busRoutes/{busKey}` engine, local schema validator, and debounced/hash-dedup publisher
 * 2. `busViewers` guardian listing on FREE-plan buses with no GPS
 * 3. `childSummaries.transport` additive fields (`stopId`, `pickupOrder`, `dropOrder`, `shift`, `pickupTime`)
 * 4. `childSummaries.timetable` (zero teacher PII, zero substitutions, `breakAfter`, <= 3,500 B typical)
 * 5. `childSummaries.calendar` (IST today, multi-day holidays, half-working events, exams without rooms, PTM scoping, 20 cap)
 * 6. Diary cap raised to 60 + exact byte-cap trimming order + worst-case M17 size < 90,000 B
 * 7. 60s-debounced calendar republish & 1x/IST-day/school daily refresh guard
 * 8. `ORG_DELETE_SUBCOLLECTIONS` includes `"busRoutes"` (97 entries) and matches `firestore.rules`
 */
class M17ParentDataExpansionTest {

    private val nowMs = 1_796_800_000_000L // 2026-12-09
    private val orgId = "org_m17_test"
    private val schoolId = "sch_m17_1"
    private val session = "2026-2027"
    private val todayIso = "2026-12-09"

    private fun sampleSchool() = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School",
        address = "Civil Lines, Lucknow"
    )

    private fun sampleStudent(
        id: Long = 101L,
        usesTransport: Boolean = true,
        routeId: String = "bus_north_1",
        stopId: String = "st_2",
        stopName: String = "Station Chowk",
        tripType: TransportTripType = TransportTripType.BOTH_WAYS,
        status: String = "ACTIVE"
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = "ADM-$id",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Pooja Sharma",
        dob = "2016-05-14",
        mobile = "9876543210",
        address = "Sector 12, Lucknow",
        rollNo = 7,
        className = "5th",
        section = "A",
        usesTransport = usesTransport,
        transportRouteId = routeId,
        transportRouteName = "North Route 1",
        transportStopId = stopId,
        transportStopName = stopName,
        transportTripType = tripType.wireValue,
        status = status
    )

    private fun sampleRoute(
        id: String = "bus_north_1",
        vehicleType: String = "School Bus",
        active: Boolean = true,
        stops: List<TransportStop> = listOf(
            TransportStop("st_1", "Main Gate", "07:10", lat = 26.8467, lng = 80.9462),
            TransportStop("st_2", "Station Chowk", "07:25", lat = null, lng = null),
            TransportStop("st_3", "Sector 14", "07:40", lat = 26.8511, lng = 80.9522)
        )
    ) = TransportRouteRecord(
        id = id,
        schoolId = schoolId,
        routeName = "North Route 1",
        vehicleNumber = "UP32AB1234",
        vehicleType = vehicleType,
        driverName = "Ramesh Driver PII",
        driverPhone = "9876543210",
        stops = stops,
        active = active
    )

    private fun samplePeriodStructure(): SchoolPeriodStructure {
        val slots = listOf(
            PeriodSlot("p1", SlotType.PERIOD, "Period 1", 480, 520),      // 08:00-08:40
            PeriodSlot("p2", SlotType.PERIOD, "Period 2", 520, 560),      // 08:40-09:20
            PeriodSlot("b1", SlotType.SHORT_BREAK, "Recess", 560, 575),
            PeriodSlot("p3", SlotType.PERIOD, "Period 3", 575, 615),      // 09:35-10:15
            PeriodSlot("p4", SlotType.PERIOD, "Period 4", 615, 655),      // 10:15-10:55
            PeriodSlot("l1", SlotType.LUNCH, "Lunch", 655, 690),
            PeriodSlot("p5", SlotType.PERIOD, "Period 5", 690, 730)       // 11:30-12:10
        )
        return SchoolPeriodStructure(
            schoolId = schoolId,
            workingDays = DayOfWeekCode.defaultWorkingDays,
            slotsByDay = DayOfWeekCode.defaultWorkingDays.associateWith { slots }
        )
    }

    private fun ownerProfile() = MemberAccessProfile(
        uid = "uid_owner",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions(
            students = AccessLevel.EDIT,
            marks = AccessLevel.EDIT,
            timetable = AccessLevel.EDIT,
            attendance = AccessLevel.EDIT,
            fees = AccessLevel.EDIT,
            studentRegister = AccessLevel.EDIT,
            exams = AccessLevel.EDIT,
            transport = AccessLevel.EDIT,
            classDiary = AccessLevel.EDIT,
            settings = AccessLevel.EDIT,
            members = AccessLevel.EDIT
        )
    )

    private fun transportViewProfile() = MemberAccessProfile(
        uid = "uid_view",
        role = OrgRole.OFFICE_OPERATOR,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions(transport = AccessLevel.VIEW)
    )

    // =========================================================================
    // 1. busRoutes ENGINE, VALIDATOR & PUBLISHER
    // =========================================================================

    @Test
    fun busRouteEngine_buildsMorningForwardAndEveningReverse_withZeroPii() {
        val route = sampleRoute(vehicleType = "Mini Van")
        val built = BusRouteEngine.buildRoute(orgId, route, nowMs)
        assertNotNull(built)
        built!!

        assertEquals("VAN", built.vehicleClass)
        assertEquals(2, built.shifts.size)
        assertFalse(built.truncated)

        val morning = built.shifts[0]
        assertEquals("MORNING", morning.shift)
        assertEquals(listOf("Main Gate", "Station Chowk", "Sector 14"), morning.stops.map { it.name })
        assertEquals(listOf(1, 2, 3), morning.stops.map { it.order })
        assertEquals(listOf("07:10", "07:25", "07:40"), morning.stops.map { it.timeLabel })
        assertEquals(26.8467, morning.stops[0].lat!!, 0.0001)
        assertNull(morning.stops[1].lat)
        assertNull(morning.stops[1].lng)

        val evening = built.shifts[1]
        assertEquals("EVENING", evening.shift)
        assertEquals(listOf("Sector 14", "Station Chowk", "Main Gate"), evening.stops.map { it.name })
        assertEquals(listOf(1, 2, 3), evening.stops.map { it.order })
        assertEquals(listOf("", "", ""), evening.stops.map { it.timeLabel })

        // Verify local validator passes and ZERO driver PII leaked
        val check = BusRouteLocalSchemaValidator.validate(orgId, built.busKey, built.payload)
        assertTrue(check.failureReasonEn, check.valid)
        val serialized = built.payload.toString()
        assertFalse(serialized.contains("Ramesh"))
        assertFalse(serialized.contains("9876543210"))
    }

    @Test
    fun busRouteEngine_skipsActiveZeroStopBus_andPublishesEmptyShiftsForInactiveOrDeleted() {
        val zeroStopsActive = sampleRoute(stops = emptyList(), active = true)
        assertNull(BusRouteEngine.buildRoute(orgId, zeroStopsActive, nowMs))

        val inactive = sampleRoute(active = false)
        val builtInactive = BusRouteEngine.buildRoute(orgId, inactive, nowMs)
        assertNotNull(builtInactive)
        assertTrue(builtInactive!!.shifts.isEmpty())
        assertTrue(BusRouteLocalSchemaValidator.validate(orgId, builtInactive.busKey, builtInactive.payload).valid)

        val deleted = BusRouteEngine.buildEmptyRoute(orgId, "bus_deleted", "Bus", nowMs)
        assertNotNull(deleted)
        assertTrue(deleted!!.shifts.isEmpty())
        assertEquals("BUS", deleted.vehicleClass)
        assertTrue(BusRouteLocalSchemaValidator.validate(orgId, deleted.busKey, deleted.payload).valid)
    }

    @Test
    fun busRouteEngine_dropsPartialOrOutOfRangeCoords_andCapsAt40StopsWithTruncatedFlag() {
        val stops = (1..45).map { idx ->
            when (idx) {
                1 -> TransportStop("st_1", "Partial Lat", "07:05", lat = 26.8, lng = null)
                2 -> TransportStop("st_2", "Out of Range", "07:10", lat = 95.0, lng = 80.0)
                3 -> TransportStop("st_3", "Valid Coords", "07:15", lat = 26.85, lng = 80.95)
                else -> TransportStop("st_$idx", "Stop $idx", "07:20")
            }
        }
        val built = BusRouteEngine.buildRoute(orgId, sampleRoute(stops = stops), nowMs)!!
        assertTrue(built.truncated)
        assertEquals(true, built.payload["truncated"])
        assertEquals(40, built.shifts[0].stops.size)
        assertEquals(40, built.shifts[1].stops.size)
        assertNull(built.shifts[0].stops[0].lat)
        assertNull(built.shifts[0].stops[0].lng)
        assertNull(built.shifts[0].stops[1].lat)
        assertNull(built.shifts[0].stops[1].lng)
        assertNotNull(built.shifts[0].stops[2].lat)
        assertNotNull(built.shifts[0].stops[2].lng)
        assertTrue(BusRouteLocalSchemaValidator.validate(orgId, built.busKey, built.payload).valid)
    }

    @Test
    fun busRouteLocalSchemaValidator_rejectsPartialCoordsPiiAnd41Stops() {
        val valid = BusRouteEngine.buildRoute(orgId, sampleRoute(), nowMs)!!.payload

        val withPii = LinkedHashMap(valid).apply { put("driverPhone", "9876543210") }
        assertFalse(BusRouteLocalSchemaValidator.validate(orgId, "bus_north_1", withPii).valid)

        val partialCoords = LinkedHashMap(valid).apply {
            put(
                "shifts",
                listOf(
                    mapOf(
                        "shift" to "MORNING",
                        "stops" to listOf(
                            mapOf("order" to 1, "name" to "Bad", "timeLabel" to "07:15", "lat" to 26.8)
                        )
                    )
                )
            )
        }
        assertFalse(BusRouteLocalSchemaValidator.validate(orgId, "bus_north_1", partialCoords).valid)

        val stops41 = LinkedHashMap(valid).apply {
            put(
                "shifts",
                listOf(
                    mapOf(
                        "shift" to "MORNING",
                        "stops" to (1..41).map {
                            mapOf("order" to it, "name" to "S$it", "timeLabel" to "07:00")
                        }
                    )
                )
            )
        }
        assertFalse(BusRouteLocalSchemaValidator.validate(orgId, "bus_north_1", stops41).valid)
    }

    @Test
    fun busRoutePublisher_deduplicatesByHash_andGatesByPermission() = runBlocking {
        val written = mutableListOf<BuiltBusRoute>()
        val writer = object : BusRouteBatchWriter {
            override suspend fun writeBatch(orgId: String, routes: List<BuiltBusRoute>): Result<Int> {
                written.addAll(routes)
                return Result.success(routes.size)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = BusRoutePublisher(writer = writer, scope = scope, debounceMs = 10L)
            val built = BusRouteEngine.buildRoute(orgId, sampleRoute(), nowMs)!!

            // View-only transport staff cannot publish
            assertFalse(
                publisher.enqueueIfPermitted(orgId, schoolId, transportViewProfile(), built, BusRouteTrigger.ROUTE_SAVED)
            )
            // Owner can publish
            assertTrue(
                publisher.enqueueIfPermitted(orgId, schoolId, ownerProfile(), built, BusRouteTrigger.ROUTE_SAVED)
            )
            val firstCount = publisher.flushNow()
            assertEquals(1, firstCount)
            assertEquals(1, written.size)

            // Identical content with newer updatedAtMs -> same routeHash -> skipped
            val builtLater = BusRouteEngine.buildRoute(orgId, sampleRoute(), nowMs + 60_000L)!!
            assertEquals(built.routeHash, builtLater.routeHash)
            val secondWrite = publisher.publishImmediate(orgId, builtLater, BusRouteTrigger.ROUTE_SAVED)
            assertTrue(secondWrite.isSuccess)
            assertEquals(false, secondWrite.getOrNull())
            assertEquals(1, written.size)
        } finally {
            scope.cancel()
        }
    }

    // =========================================================================
    // 2. busViewers AUDIT: FREE-PLAN VEHICLES WITH NO GPS STILL LIST GUARDIANS
    // =========================================================================

    @Test
    fun busViewerEngine_listsGuardiansForFreePlanVehiclesWithoutGps() {
        val freeBus = sampleRoute(id = "bus_free_1", vehicleType = "School Bus", active = true)
        // Confirm this bus is FREE tier with gpsAllowed == false under default 0 paid slots
        val planEval = TransportPlanEngine.evaluateForRoutes(
            routes = listOf(freeBus),
            plan = null,
            nowMs = nowMs
        )
        val busState = planEval.entitlementFor("bus_free_1", freeBus.vehicleType)
        assertEquals(TransportPlanTier.FREE, busState.planTier)
        assertFalse(busState.gpsAllowed)

        val activeRider = sampleStudent(id = 101L, routeId = "bus_free_1", status = "ACTIVE")
        val leftRider = sampleStudent(id = 102L, routeId = "bus_free_1", status = "LEFT")
        val viewers = BusViewerEngine.buildViewers(
            BusViewerBuildInput(
                orgId = orgId,
                schoolDocId = schoolId,
                route = freeBus,
                allSchoolStudents = listOf(activeRider, leftRider),
                studentDocIdByLongId = mapOf(101L to "stu_101", 102L to "stu_102"),
                guardianUidsByChildKey = mapOf(
                    "stu_101" to listOf("uid_parent_1", "uid_parent_2"),
                    "stu_102" to listOf("uid_parent_left")
                ),
                nowMs = nowMs
            )
        )
        assertEquals(listOf("uid_parent_1", "uid_parent_2"), viewers.guardianUids)
        assertFalse(viewers.guardianUids.contains("uid_parent_left"))
    }

    // =========================================================================
    // 3. childSummaries.transport ADDITIVE FIELDS
    // =========================================================================

    @Test
    fun childSummaryTransport_addsStopIdOrdersShiftAndPickupTime_forAllTripTypes() {
        val route = sampleRoute()

        val bothWays = ChildSummaryM17Builder.buildTransportBlock(
            sampleStudent(tripType = TransportTripType.BOTH_WAYS, stopId = "st_2"),
            schoolId,
            listOf(route)
        )!!
        assertEquals("bus_north_1", bothWays.busKey)
        assertEquals("North Route 1", bothWays.busName)
        assertEquals("UP32AB1234", bothWays.busNumber)
        assertEquals("Station Chowk", bothWays.stopName)
        assertEquals("st_2", bothWays.stopId)
        assertEquals(2, bothWays.pickupOrder)
        assertEquals(2, bothWays.dropOrder) // 3 stops: reverse index of idx 1 is 3 - 1 = 2
        assertEquals("BOTH", bothWays.shift)
        assertEquals("07:25", bothWays.pickupTime)
        assertNull(bothWays.dropTime)

        val pickupOnly = ChildSummaryM17Builder.buildTransportBlock(
            sampleStudent(tripType = TransportTripType.PICKUP_ONLY, stopId = "st_1", stopName = "Main Gate"),
            schoolId,
            listOf(route)
        )!!
        assertEquals("MORNING", pickupOnly.shift)
        assertEquals(1, pickupOnly.pickupOrder)
        assertNull(pickupOnly.dropOrder)
        assertEquals("07:10", pickupOnly.pickupTime)

        val dropOnly = ChildSummaryM17Builder.buildTransportBlock(
            sampleStudent(tripType = TransportTripType.DROP_ONLY, stopId = "st_1", stopName = "Main Gate"),
            schoolId,
            listOf(route)
        )!!
        assertEquals("EVENING", dropOnly.shift)
        assertNull(dropOnly.pickupOrder)
        assertEquals(3, dropOnly.dropOrder) // 1st morning stop is 3rd evening drop
        assertNull(dropOnly.pickupTime)
    }

    // =========================================================================
    // 4. childSummaries.timetable (ZERO TEACHER PII, ZERO SUBS, SIZE <= 3,500 B)
    // =========================================================================

    @Test
    fun childSummaryTimetable_omitsWhenEmpty_stripsTeacherPii_marksBreaks_andStaysCompact() {
        val ps = samplePeriodStructure()
        assertNull(
            ChildSummaryM17Builder.buildTimetableBlock(
                schoolDocId = schoolId,
                session = session,
                className = "5th",
                section = "A",
                timetableCells = emptyList(),
                periodStructure = ps,
                nowMs = nowMs
            )
        )

        val subjects = listOf("Mathematics", "English", "Science", "Hindi", "Social Studies")
        val slotIds = listOf("p1", "p2", "p3", "p4", "p5")
        val cells = DayOfWeekCode.defaultWorkingDays.flatMap { day ->
            slotIds.mapIndexed { idx, slotId ->
                TimetableCell(
                    id = "${day.name}_$slotId",
                    schoolId = schoolId,
                    session = session,
                    className = "5th",
                    section = "A",
                    day = day,
                    slotId = slotId,
                    subjectName = subjects[idx],
                    teacherId = "tchr_secret_99",
                    teacherName = "Mrs. Sunita Verma 9876543210",
                    clientEditedAtMs = nowMs - 5000L
                )
            }
        }
        val tt = ChildSummaryM17Builder.buildTimetableBlock(
            schoolDocId = schoolId,
            session = session,
            className = "5th",
            section = "A",
            timetableCells = cells,
            periodStructure = ps,
            nowMs = nowMs
        )!!

        assertEquals(6, tt.days.size)
        val mon = tt.days.first()
        assertEquals(1, mon.day)
        assertEquals(5, mon.periods.size)
        assertEquals("08:00-08:40", mon.periods[0].time)
        assertNull(mon.periods[0].breakAfter)
        assertEquals(true, mon.periods[1].breakAfter) // SHORT_BREAK follows p2
        assertEquals(true, mon.periods[3].breakAfter) // LUNCH follows p4
        assertNull(mon.periods[4].breakAfter)

        val ttMap = tt.toMap()
        val rawStr = ttMap.toString()
        assertFalse(rawStr.contains("Sunita"))
        assertFalse(rawStr.contains("tchr_secret"))
        assertFalse(rawStr.contains("9876543210"))
        val ttBytes = ChildSummaryEngine.estimateUtf8DocumentBytes(ttMap)
        assertTrue("Expected typical timetable <= 3500 B, got $ttBytes B", ttBytes <= 3_500)
    }

    // =========================================================================
    // 5. childSummaries.calendar (IST TODAY, MULTI-DAY, EXAMS NO ROOMS, PTM SCOPE, 20 CAP)
    // =========================================================================

    @Test
    fun childSummaryCalendar_mergesSources_dropsPast_respectsPtmScope_andCapsAt20() {
        val cal = SchoolCalendarConfig(
            schoolId = schoolId,
            session = session,
            holidays = listOf(
                CalendarHoliday("h_past", "Old Holiday", "2026-11-01", "2026-11-02"),
                CalendarHoliday("h_winter", "Winter Break", "2026-12-25", "2027-01-03")
            ),
            halfWorkingDays = listOf(
                HalfWorkingDayEntry("hw_1", "2026-12-18", "Annual Sports Day")
            )
        )
        val exams = listOf(
            ExamScheduleRecord(
                id = "ex_1",
                schoolId = schoolId,
                session = session,
                examType = ExamCategoryType.HALF_YEARLY,
                title = "Unit Test 2",
                entries = listOf(
                    ExamScheduleEntry("e1", "5th", "Math", "2026-12-14", "09:00", "11:00"),
                    ExamScheduleEntry("e2", "5th", "Science", "2026-12-16", "09:00", "11:00")
                )
            ),
            ExamScheduleRecord(
                id = "ex_other_class",
                schoolId = schoolId,
                session = session,
                examType = ExamCategoryType.YEARLY,
                title = "Class 10 Pre-Board",
                entries = listOf(
                    ExamScheduleEntry("e3", "10th", "Physics", "2026-12-15", "09:00", "12:00")
                )
            )
        )
        val ptms = listOf(
            ParentMeetingRecord(
                id = "ptm_all",
                schoolId = schoolId,
                session = session,
                title = "Term 2 PTM",
                dateIso = "2026-12-20",
                className = "ALL",
                section = "ALL",
                entries = listOf(
                    PtmStudentCallEntry(
                        studentId = "stu_101",
                        studentName = "Secret Child",
                        className = "5th",
                        section = "A"
                    )
                ),
                createdByUid = "uid_owner",
                createdByName = "Principal"
            ),
            ParentMeetingRecord(
                id = "ptm_other_sec",
                schoolId = schoolId,
                session = session,
                title = "Class 5B PTM",
                dateIso = "2026-12-21",
                className = "5th",
                section = "B",
                createdByUid = "uid_owner",
                createdByName = "Principal"
            )
        )

        val (items, capped) = ChildSummaryM17Builder.buildCalendarBlock(
            schoolDocId = schoolId,
            session = session,
            className = "5th",
            section = "A",
            schoolCalendar = cal,
            examSchedules = exams,
            parentMeetings = ptms,
            todayIso = todayIso
        )
        assertNotNull(items)
        assertFalse(capped)
        assertEquals(4, items!!.size)
        assertEquals(listOf("2026-12-14", "2026-12-18", "2026-12-20", "2026-12-25"), items.map { it.dateIso })
        assertEquals(listOf("EXAM", "EVENT", "PTM", "HOLIDAY"), items.map { it.kind })
        assertEquals("2026-12-16", items[0].endDateIso)
        assertEquals("2027-01-03", items[3].endDateIso)
        // Verify ZERO PTM attendee PII
        assertFalse(items.map { it.toMap() }.toString().contains("Secret Child"))

        // Verify 25 upcoming items cap cleanly at 20
        val manyHolidays = (1..25).map { d ->
            val day = d.toString().padStart(2, '0')
            CalendarHoliday("h_$d", "Holiday $d", "2027-01-$day", "2027-01-$day")
        }
        val (cappedItems, wasCapped) = ChildSummaryM17Builder.buildCalendarBlock(
            schoolDocId = schoolId,
            session = session,
            className = "5th",
            section = "A",
            schoolCalendar = SchoolCalendarConfig(schoolId = schoolId, session = session, holidays = manyHolidays),
            examSchedules = emptyList(),
            parentMeetings = emptyList(),
            todayIso = todayIso
        )
        assertEquals(20, cappedItems!!.size)
        assertTrue(wasCapped)
    }

    // =========================================================================
    // 6. DIARY CAP 60, TRIMMING ORDER, WORST-CASE M17 SIZE < 90,000 B & LEFT CLEAR
    // =========================================================================

    @Test
    fun childSummaryEngine_allows60Diary_measuresWorstCaseM17Under90KB_andFollowsM17TrimOrder() {
        val ps = samplePeriodStructure()
        val cells = DayOfWeekCode.defaultWorkingDays.flatMap { day ->
            listOf("p1", "p2", "p3", "p4", "p5").mapIndexed { idx, slotId ->
                TimetableCell(
                    id = "${day.name}_$slotId",
                    schoolId = schoolId,
                    session = session,
                    className = "5th",
                    section = "A",
                    day = day,
                    slotId = slotId,
                    subjectName = "Subject ${idx + 1} Advanced Curriculum",
                    teacherId = "t1",
                    clientEditedAtMs = nowMs - 10_000L
                )
            }
        }
        val diary65 = (1..65).map { i ->
            val day = ((i - 1) % 28 + 1).toString().padStart(2, '0')
            val month = if (i <= 28) "10" else if (i <= 56) "11" else "12"
            ClassDiaryEntry(
                id = "d_$i",
                schoolId = schoolId,
                session = session,
                dateIso = "2026-$month-$day",
                className = "5th",
                section = "A",
                subjectName = "Mathematics $i",
                classwork = "Completed chapter exercise set $i with board examples.",
                homework = "Solve questions 1 to 15 from workbook page $i and revise formulas.",
                authorUid = "uid_t1",
                authorName = "Teacher 1"
            )
        }
        val notices10 = (1..10).map { i ->
            SchoolNoticeRecord(
                id = "n_$i",
                schoolId = schoolId,
                title = "School Notice #$i Important Circular",
                bodyText = "All students of class 5A are requested to bring their signed diary and project notebook by Friday.",
                noticeDateIso = "2026-12-0${(i % 9) + 1}",
                createdByUid = "uid_owner",
                createdByName = "Principal",
                createdAtMs = nowMs - i * 1000L
            )
        }
        val holidays20 = (1..20).map { i ->
            val day = i.toString().padStart(2, '0')
            CalendarHoliday("h_$i", "Scheduled School Holiday Event #$i", "2027-01-$day", "2027-01-$day")
        }

        val input = ChildSummaryBuildInput(
            orgId = orgId,
            schoolDocId = schoolId,
            school = sampleSchool(),
            studentDocId = "stu_101",
            student = sampleStudent(),
            session = session,
            todayIso = todayIso,
            nowMs = nowMs,
            existingGuardianUids = listOf("uid_g1"),
            schoolNotices = notices10,
            classDiaryEntries = diary65,
            schoolCalendar = SchoolCalendarConfig(schoolId = schoolId, session = session, holidays = holidays20),
            transportRoutes = listOf(sampleRoute()),
            timetableCells = cells,
            periodStructure = ps
        )

        val built = ChildSummaryEngine.buildSummary(input)
        val diaryList = built.payload["diary"] as List<*>
        val calList = built.payload["calendar"] as List<*>
        val ttMap = built.payload["timetable"] as Map<*, *>
        assertEquals(60, diaryList.size)
        assertEquals(20, calList.size)
        assertNotNull(ttMap["days"])
        assertTrue(
            "Worst-case M17 childSummary must be < 90,000 B, measured=${built.estimatedBytes} B",
            built.estimatedBytes < ChildSummaryContract.MAX_DOCUMENT_BYTES
        )
        println("M17_WORST_CASE_CHILD_SUMMARY_BYTES=${built.estimatedBytes}")

        // Local validator must accept this full M17 summary
        val validation = ChildSummaryLocalSchemaValidator.validate(orgId, "stu_101", built.payload)
        assertTrue(validation.failureReasonEn, validation.valid)

        // Verify byte-cap trimming order:
        // Force a tight cap below full size -> diary trims > 20 first, then calendar trims > 10, timetable kept!
        val tightCap = (built.estimatedBytes * 0.55).toInt().coerceAtLeast(6_000)
        val trimmed = ChildSummaryEngine.buildSummary(input.copy(maxDocumentBytes = tightCap))
        assertTrue(trimmed.truncated)
        assertTrue(trimmed.estimatedBytes <= tightCap)
        val trimmedDiary = trimmed.payload["diary"] as List<*>
        assertTrue("Expected diary trimmed to <= 20 first, got ${trimmedDiary.size}", trimmedDiary.size <= 20)
        assertTrue("Expected timetable preserved during step 1-2 trim", "timetable" in trimmed.payload)

        // Verify LEFT student omits timetable, calendar, and transport
        val leftBuilt = ChildSummaryEngine.buildSummary(
            input.copy(student = sampleStudent(status = "LEFT"))
        )
        assertEquals("LEFT", leftBuilt.payload["status"])
        assertFalse("timetable" in leftBuilt.payload)
        assertFalse("calendar" in leftBuilt.payload)
        assertFalse("transport" in leftBuilt.payload)
    }

    // =========================================================================
    // 7. 60s-DEBOUNCED CALENDAR REPUBLISH & DAILY IST 1x/DAY/SCHOOL GUARD
    // =========================================================================

    @Test
    fun childSummaryPublisher_debouncesCalendarRepublish_andEnforcesDailyIstGuard() = runBlocking {
        val committed = mutableListOf<SummaryWriteOp>()
        val writer = object : ChildSummaryBatchWriter {
            override suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta =
                ExistingSummaryMeta(exists = false)

            override suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>) {
                committed.addAll(items)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val publisher = ChildSummaryPublisher(
                writer = writer,
                scope = scope,
                debounceMs = 20L
            )

            // Daily IST guard: true once per (orgId, schoolId, date), false on repeat, true next day
            assertTrue(publisher.tryAcquireDailyCalendarRefresh(orgId, schoolId, "2026-12-09"))
            assertFalse(publisher.tryAcquireDailyCalendarRefresh(orgId, schoolId, "2026-12-09"))
            assertTrue(publisher.tryAcquireDailyCalendarRefresh(orgId, "sch_m17_2", "2026-12-09"))
            assertTrue(publisher.tryAcquireDailyCalendarRefresh(orgId, schoolId, "2026-12-10"))

            // Debounced calendar republish: 3 rapid calls coalesce into 1 provider invocation
            var providerCalls = 0
            val summary = ChildSummaryEngine.buildSummary(
                ChildSummaryBuildInput(
                    orgId = orgId,
                    schoolDocId = schoolId,
                    school = sampleSchool(),
                    studentDocId = "stu_101",
                    student = sampleStudent(),
                    session = session,
                    todayIso = todayIso,
                    nowMs = nowMs,
                    existingGuardianUids = listOf("uid_g1")
                )
            )
            repeat(3) {
                val scheduled = publisher.enqueueSchoolCalendarRepublish(
                    orgId = orgId,
                    schoolDocId = schoolId,
                    trigger = ChildSummaryTrigger.CALENDAR_EXAM,
                    actorProfile = ownerProfile(),
                    debounceMs = 60L
                ) {
                    providerCalls++
                    listOf(summary)
                }
                assertTrue(scheduled)
            }
            delay(220L)
            assertEquals(1, providerCalls)
            assertEquals(1, committed.size)
        } finally {
            scope.cancel()
        }
    }

    // =========================================================================
    // 8. TEARDOWN SUBCOLLECTION PARITY & IST DATE HELPER
    // =========================================================================

    @Test
    fun orgDeleteSubcollections_includesBusRoutes_andMatchesFirestoreRules() {
        assertTrue(OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS.contains("busRoutes"))
        assertEquals(102, OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS.size)

        // Check firestore.rules explicitly contains match /busRoutes/{I}
        val rulesFile = listOf(File("firestore.rules"), File("../firestore.rules")).firstOrNull { it.exists() }
        assertNotNull("firestore.rules must be readable from test working dir", rulesFile)
        val rulesText = rulesFile!!.readText()
        assertTrue(rulesText.contains("match /busRoutes/{I}"))

        // Verify IST date formatting around UTC/IST midnight boundary (2026-12-09 19:00 UTC == 2026-12-10 00:30 IST)
        val utcEveningMs = 1_796_842_800_000L // 2026-12-09T19:00:00Z
        assertEquals("2026-12-10", ChildSummaryM17Builder.todayIstIso(utcEveningMs))
    }
}
