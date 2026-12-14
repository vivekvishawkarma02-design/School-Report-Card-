package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.BusSummaryBatchWriter
import com.example.data.cloud.BusSummaryPublisher
import com.example.domain.BuiltBusSummary
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.BusSummarySanitizer
import com.example.domain.BusSummaryTrigger
import com.example.domain.RemoteAdsConfig
import com.example.domain.StudentLifecycle
import com.example.domain.TransportPlanConstants
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanEngine
import com.example.domain.TransportPlanLifecycleState
import com.example.domain.TransportPlanPricingConfig
import com.example.domain.TransportPlanRequestDocument
import com.example.domain.TransportPlanTier
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportVehicleClass
import com.example.domain.TransportVehicleEntitlementInput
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
 * TASK M14 — Pure JVM tests for per-vehicle Transport Plan entitlements, pricing/request
 * validation, BusSummary plan metadata integration, debounced republishing, 4 worked examples,
 * 350-iteration seeded property tests, and contract fixture checks.
 */
class M14TransportPlanEngineTest {

    private val baseNowMs = 1_800_000_000_000L

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Vidya Mandir Public School",
        address = "Station Road"
    )

    private fun makeRoute(
        id: String,
        vehicleType: String = "Bus",
        createdAtMs: Long = 1_790_000_000_000L,
        planPinned: Boolean = false,
        active: Boolean = true,
        stops: List<TransportStop> = listOf(
            TransportStop("s1", "Station Chowk", "07:30", 600),
            TransportStop("s2", "Main Gate", "07:45", 600)
        )
    ): TransportRouteRecord = TransportRouteRecord(
        id = id,
        schoolId = "sch_1",
        routeName = "Route $id",
        vehicleNumber = "UP32-${id.takeLast(4).uppercase()}",
        vehicleType = vehicleType,
        seatCapacity = 40,
        driverName = "Secret Driver Name",
        driverPhone = "9876543210",
        driverLicenceNo = "DL-SECRET-1234",
        monthlyFeeRs = 700,
        stops = stops,
        active = active,
        planPinned = planPinned,
        createdAtMs = createdAtMs
    )

    private fun makeStudent(
        id: Long,
        routeId: String,
        stopId: String = "s1"
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-$id",
        name = "Student $id",
        fatherName = "Father $id",
        motherName = "Mother $id",
        dob = "2016-05-01",
        mobile = "98111000${(10 + (id % 89))}",
        address = "Address $id",
        className = "5",
        section = "A",
        rollNo = id.toInt(),
        usesTransport = true,
        transportRouteId = routeId,
        transportRouteName = "Route $routeId",
        transportStopId = stopId,
        transportStopName = "Station Chowk",
        status = StudentLifecycle.STATUS_ACTIVE
    )

    // -------------------------------------------------------------------------
    // 1. Vehicle Classifier
    // -------------------------------------------------------------------------

    @Test
    fun classifyVehicleClass_handlesCaseSpacesHindiEmptyNullAndBusVariants() {
        assertEquals(TransportVehicleClass.VAN, TransportPlanEngine.classifyVehicleClass("Van"))
        assertEquals(TransportVehicleClass.VAN, TransportPlanEngine.classifyVehicleClass("van"))
        assertEquals(TransportVehicleClass.VAN, TransportPlanEngine.classifyVehicleClass("  Mini Van  "))
        assertEquals(TransportVehicleClass.VAN, TransportPlanEngine.classifyVehicleClass("वैन"))
        assertEquals(TransportVehicleClass.VAN, TransportPlanEngine.classifyVehicleClass("स्कूल वैन"))

        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass("Bus"))
        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass("School Bus"))
        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass("Tempo Traveller"))
        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass(""))
        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass("   "))
        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass(null))
        assertEquals(TransportVehicleClass.BUS, TransportPlanEngine.classifyVehicleClass("Auto"))
    }

    // -------------------------------------------------------------------------
    // 2. Worked Examples 1-4 (Exact Owner Decisions & Grace Boundaries)
    // -------------------------------------------------------------------------

    @Test
    fun workedExample1_singleBusNoPlan_isFreeWithoutGpsAndWithAds() {
        val routes = listOf(makeRoute(id = "bus_1", vehicleType = "Bus", createdAtMs = 1_000L))
        val eval = TransportPlanEngine.evaluateForRoutes(routes, plan = null, nowMs = baseNowMs)

        assertEquals(TransportPlanLifecycleState.NO_PLAN, eval.state)
        assertEquals(1, eval.busFreeAllowance)
        assertEquals(1, eval.vanFreeAllowance)
        assertEquals(0, eval.effectiveBusSlots)
        assertEquals(0, eval.totalOverLimitCount)

        val ent = eval.entitlementFor("bus_1")
        assertEquals(TransportVehicleClass.BUS, ent.vehicleClass)
        assertEquals(TransportPlanTier.FREE, ent.planTier)
        assertFalse(ent.gpsAllowed)
        assertTrue(ent.adsRequired)
        assertEquals(0L, ent.planValidUntilMs)
        assertEquals(0L, ent.planGraceUntilMs)
        assertEquals(TransportPlanConstants.MSG_NONE, ent.planMessageCode)
    }

    @Test
    fun workedExample2_threeBusesAndOnePaidSlot_assignsPaidFreeOverLimitDeterministically() {
        val routes = listOf(
            makeRoute(id = "bus_1", vehicleType = "School Bus", createdAtMs = 1_000L),
            makeRoute(id = "bus_2", vehicleType = "Bus", createdAtMs = 2_000L),
            makeRoute(id = "bus_3", vehicleType = "Bus", createdAtMs = 3_000L),
            makeRoute(id = "van_1", vehicleType = "Mini Van", createdAtMs = 4_000L)
        )
        val plan = TransportPlanDocument(
            busSlots = 1,
            vanSlots = 0,
            validUntilMs = baseNowMs + 10L * TransportPlanConstants.DAY_MS,
            graceHours = 24
        )
        val eval = TransportPlanEngine.evaluateForRoutes(routes, plan = plan, nowMs = baseNowMs)

        assertEquals(TransportPlanLifecycleState.ACTIVE, eval.state)
        assertEquals(1, eval.busPaidAssignedCount)
        assertEquals(1, eval.busOverLimitCount)
        assertEquals(0, eval.vanOverLimitCount)

        val b1 = eval.entitlementFor("bus_1")
        assertEquals(TransportPlanTier.PAID, b1.planTier)
        assertTrue(b1.gpsAllowed)
        assertFalse(b1.adsRequired)
        assertEquals(plan.validUntilMs, b1.planValidUntilMs)
        assertEquals(plan.graceUntilMs, b1.planGraceUntilMs)
        assertEquals(TransportPlanConstants.MSG_NONE, b1.planMessageCode)

        val b2 = eval.entitlementFor("bus_2")
        assertEquals(TransportPlanTier.FREE, b2.planTier)
        assertFalse(b2.gpsAllowed)
        assertTrue(b2.adsRequired)
        assertEquals(0L, b2.planValidUntilMs)
        assertEquals(0L, b2.planGraceUntilMs)
        assertEquals(TransportPlanConstants.MSG_NONE, b2.planMessageCode)

        val b3 = eval.entitlementFor("bus_3")
        assertEquals(TransportPlanTier.OVER_LIMIT, b3.planTier)
        assertFalse(b3.gpsAllowed)
        assertTrue(b3.adsRequired)
        assertEquals(TransportPlanConstants.MSG_NOT_IN_PLAN, b3.planMessageCode)

        // Independent VAN free allowance untouched
        val v1 = eval.entitlementFor("van_1")
        assertEquals(TransportVehicleClass.VAN, v1.vehicleClass)
        assertEquals(TransportPlanTier.FREE, v1.planTier)
    }

    @Test
    fun workedExample3_expiredAnd24HourGraceBoundaries() {
        val routes = listOf(
            makeRoute(id = "bus_1", createdAtMs = 1_000L),
            makeRoute(id = "bus_2", createdAtMs = 2_000L),
            makeRoute(id = "bus_3", createdAtMs = 3_000L)
        )
        val validUntil = baseNowMs
        val plan = TransportPlanDocument(
            busSlots = 1,
            vanSlots = 0,
            validUntilMs = validUntil,
            graceHours = 24
        )
        val graceUntil = validUntil + 24L * TransportPlanConstants.HOUR_MS
        assertEquals(graceUntil, plan.graceUntilMs)

        // At exact validUntilMs -> still ACTIVE
        val atValid = TransportPlanEngine.evaluateForRoutes(routes, plan, nowMs = validUntil)
        assertEquals(TransportPlanLifecycleState.ACTIVE, atValid.state)
        assertEquals(TransportPlanTier.PAID, atValid.entitlementFor("bus_1").planTier)
        assertTrue(atValid.isExpiringSoon)

        // At validUntilMs + 1 -> IN_GRACE, benefits still ACTIVE
        val startGrace = TransportPlanEngine.evaluateForRoutes(routes, plan, nowMs = validUntil + 1L)
        assertEquals(TransportPlanLifecycleState.IN_GRACE, startGrace.state)
        assertEquals(TransportPlanTier.PAID, startGrace.entitlementFor("bus_1").planTier)
        assertTrue(startGrace.entitlementFor("bus_1").gpsAllowed)
        assertFalse(startGrace.entitlementFor("bus_1").adsRequired)
        assertTrue(startGrace.isExpiringSoon)

        // At exact graceUntilMs -> still IN_GRACE, benefits still ACTIVE
        val endGrace = TransportPlanEngine.evaluateForRoutes(routes, plan, nowMs = graceUntil)
        assertEquals(TransportPlanLifecycleState.IN_GRACE, endGrace.state)
        assertEquals(TransportPlanTier.PAID, endGrace.entitlementFor("bus_1").planTier)
        assertTrue(endGrace.entitlementFor("bus_1").gpsAllowed)

        // At graceUntilMs + 1 -> EXPIRED: 0 paid slots, bus_1 -> FREE + PLAN_EXPIRED, bus_2 -> OVER_LIMIT + PLAN_EXPIRED, bus_3 -> OVER_LIMIT + NOT_IN_PLAN
        val afterGrace = TransportPlanEngine.evaluateForRoutes(routes, plan, nowMs = graceUntil + 1L)
        assertEquals(TransportPlanLifecycleState.EXPIRED, afterGrace.state)
        assertEquals(0, afterGrace.effectiveBusSlots)
        assertFalse(afterGrace.isExpiringSoon)

        val b1After = afterGrace.entitlementFor("bus_1")
        assertEquals(TransportPlanTier.FREE, b1After.planTier)
        assertFalse(b1After.gpsAllowed)
        assertTrue(b1After.adsRequired)
        assertEquals(TransportPlanConstants.MSG_PLAN_EXPIRED, b1After.planMessageCode)

        val b2After = afterGrace.entitlementFor("bus_2")
        assertEquals(TransportPlanTier.OVER_LIMIT, b2After.planTier)
        assertFalse(b2After.gpsAllowed)
        assertTrue(b2After.adsRequired)
        assertEquals(TransportPlanConstants.MSG_PLAN_EXPIRED, b2After.planMessageCode)

        val b3After = afterGrace.entitlementFor("bus_3")
        assertEquals(TransportPlanTier.OVER_LIMIT, b3After.planTier)
        assertEquals(TransportPlanConstants.MSG_NOT_IN_PLAN, b3After.planMessageCode)

        // Cancelled state is informational only: active benefits still respect validUntilMs / graceUntilMs
        val cancelledPlan = plan.copy(state = TransportPlanConstants.STATE_CANCELLED)
        val cancelledStillValid = TransportPlanEngine.evaluateForRoutes(routes, cancelledPlan, nowMs = validUntil)
        assertEquals(TransportPlanLifecycleState.ACTIVE, cancelledStillValid.state)
        assertTrue(cancelledStillValid.isCancelledInformational)
        assertEquals(TransportPlanTier.PAID, cancelledStillValid.entitlementFor("bus_1").planTier)
    }

    @Test
    fun workedExample4_pinningOverridesCreationOrderAndFlagsExtraPins() {
        val routes = listOf(
            makeRoute(id = "bus_1", createdAtMs = 1_000L, planPinned = false),
            makeRoute(id = "bus_2", createdAtMs = 2_000L, planPinned = true),
            makeRoute(id = "bus_3", createdAtMs = 3_000L, planPinned = true),
            makeRoute(id = "bus_4", createdAtMs = 4_000L, planPinned = false)
        )
        val plan = TransportPlanDocument(
            busSlots = 1,
            vanSlots = 0,
            validUntilMs = baseNowMs + 20L * TransportPlanConstants.DAY_MS,
            graceHours = 24
        )
        val eval = TransportPlanEngine.evaluateForRoutes(routes, plan, nowMs = baseNowMs)

        // Oldest pinned (bus_2) gets the single paid slot
        assertEquals(TransportPlanTier.PAID, eval.entitlementFor("bus_2").planTier)
        assertFalse(eval.entitlementFor("bus_2").pinIgnoredDueToSlotCap)

        // bus_1 is oldest unpinned -> gets FREE; bus_3 had extra pin -> ignored due to slot cap & falls to OVER_LIMIT (2nd un-covered)
        assertEquals(TransportPlanTier.FREE, eval.entitlementFor("bus_1").planTier)
        val b3 = eval.entitlementFor("bus_3")
        assertEquals(TransportPlanTier.OVER_LIMIT, b3.planTier)
        assertTrue(b3.pinIgnoredDueToSlotCap)
        assertTrue("bus_3" in eval.ignoredPinBusKeys)
        assertEquals(TransportPlanTier.OVER_LIMIT, eval.entitlementFor("bus_4").planTier)

        // Slot-reduction demotion preview: reducing 1 -> 0 demotes bus_2
        val inputs = TransportPlanEngine.toEntitlementInputs(routes)
        val demotions = TransportPlanEngine.previewSlotReductionDemotions(
            vehicles = inputs,
            currentPlan = plan,
            proposedBusSlots = 0,
            proposedVanSlots = 0,
            nowMs = baseNowMs
        )
        assertEquals(listOf("bus_2"), demotions.map { it.busKey })
    }

    // -------------------------------------------------------------------------
    // 3. 350-Iteration Seeded Fuzz / Property Test
    // -------------------------------------------------------------------------

    @Test
    fun propertyTest_350RandomizedEvaluationsAndBusSummariesHoldAllInvariants() {
        val rng = Random(14_2026L)
        repeat(350) { iter ->
            val routeCount = rng.nextInt(14) + 1
            val vehicles = (1..routeCount).map { idx ->
                val isVan = rng.nextInt(3) == 0
                TransportVehicleEntitlementInput(
                    busKey = "veh_${iter}_$idx",
                    vehicleClass = if (isVan) TransportVehicleClass.VAN else TransportVehicleClass.BUS,
                    createdAtMs = 1_000_000L + rng.nextInt(50_000).toLong(),
                    planPinned = rng.nextInt(4) == 0,
                    displayName = if (isVan) "Van $idx" else "Bus $idx",
                    isActive = rng.nextInt(8) != 0
                )
            }
            val busSlots = rng.nextInt(11)
            val vanSlots = rng.nextInt(11)
            val graceHours = rng.nextInt(73)
            val offsetHours = rng.nextInt(120) - 60 // -60h..+59h around validUntil
            val validUntil = if (rng.nextInt(6) == 0) 0L else baseNowMs + offsetHours * TransportPlanConstants.HOUR_MS
            val plan = if (rng.nextInt(8) == 0) null else TransportPlanDocument(
                busSlots = busSlots,
                vanSlots = vanSlots,
                validUntilMs = validUntil,
                graceHours = graceHours
            )

            val eval1 = TransportPlanEngine.evaluate(vehicles, plan, baseNowMs)
            // Determinism under list shuffling
            val shuffled = vehicles.toMutableList().apply { shuffle(Random(iter.toLong() + 99L)) }
            val eval2 = TransportPlanEngine.evaluate(shuffled, plan, baseNowMs)

            assertEquals("Iter $iter state mismatch", eval1.state, eval2.state)
            assertEquals("Iter $iter paid keys not deterministic under shuffle", eval1.paidBusKeys, eval2.paidBusKeys)
            assertEquals("Iter $iter overLimit keys not deterministic", eval1.overLimitBusKeys, eval2.overLimitBusKeys)

            // Paid counts never exceed effective slots
            assertTrue("Iter $iter bus paid > effective", eval1.busPaidAssignedCount <= eval1.effectiveBusSlots)
            assertTrue("Iter $iter van paid > effective", eval1.vanPaidAssignedCount <= eval1.effectiveVanSlots)

            // Tier invariants for every vehicle
            vehicles.forEach { v ->
                val ent = eval1.entitlementFor(v.busKey)
                if (!v.isActive) {
                    assertEquals(TransportPlanTier.FREE, ent.planTier)
                    assertFalse(ent.gpsAllowed)
                    assertTrue(ent.adsRequired)
                } else if (ent.planTier == TransportPlanTier.PAID) {
                    assertTrue("PAID must allow GPS", ent.gpsAllowed)
                    assertFalse("PAID must suppress ads", ent.adsRequired)
                    assertTrue("PAID must have positive validUntil", ent.planValidUntilMs > 0L)
                    assertTrue("PAID grace >= validUntil", ent.planGraceUntilMs >= ent.planValidUntilMs)
                } else {
                    assertFalse("Non-PAID must disallow GPS", ent.gpsAllowed)
                    assertTrue("Non-PAID must require ads", ent.adsRequired)
                    assertEquals("Non-PAID validUntil=0", 0L, ent.planValidUntilMs)
                    assertEquals("Non-PAID graceUntil=0", 0L, ent.planGraceUntilMs)
                }
            }

            // Unpinned last-added BUS becomes OVER_LIMIT when active buses > (effectiveBusSlots + FREE_BUS_ALLOWANCE) and no pins interfere
            val activeBuses = vehicles.filter { it.isActive && it.vehicleClass == TransportVehicleClass.BUS && !it.planPinned }
            val pinnedBusCount = vehicles.count { it.isActive && it.vehicleClass == TransportVehicleClass.BUS && it.planPinned }
            if (pinnedBusCount == 0 && activeBuses.size > eval1.effectiveBusSlots + TransportPlanConstants.FREE_BUS_ALLOWANCE) {
                val lastAddedBus = activeBuses.maxWith(compareBy<TransportVehicleEntitlementInput>({ it.createdAtMs }, { it.busKey }))
                assertEquals(TransportPlanTier.OVER_LIMIT, eval1.entitlementFor(lastAddedBus.busKey).planTier)
            }

            // Sample first active vehicle into BusSummaryEngine to verify zero forbidden keys & valid schema
            val firstActive = vehicles.firstOrNull { it.isActive }
            if (firstActive != null) {
                val route = makeRoute(
                    id = firstActive.busKey,
                    vehicleType = if (firstActive.vehicleClass == TransportVehicleClass.VAN) "Mini Van" else "School Bus",
                    planPinned = firstActive.planPinned
                )
                val ent = eval1.entitlementFor(firstActive.busKey)
                val built = BusSummaryEngine.buildSummary(
                    BusSummaryBuildInput(
                        orgId = "org_prop",
                        schoolDocId = "sch_1",
                        school = sampleSchool,
                        route = route,
                        allSchoolStudents = listOf(makeStudent(1L, route.id)),
                        studentDocIdByLongId = mapOf(1L to "stu_1"),
                        nowMs = baseNowMs,
                        vehicleEntitlement = ent
                    )
                )
                assertTrue(
                    "Iter $iter invalid BusSummary payload",
                    BusSummaryLocalSchemaValidator.validate("org_prop", route.id, built.payload).valid
                )
                val allKeys = BusSummarySanitizer.collectAllKeys(built.payload)
                assertTrue(
                    "Iter $iter forbidden key leaked: ${allKeys.intersect(BusSummaryContract.FORBIDDEN_KEYS)}",
                    allKeys.intersect(BusSummaryContract.FORBIDDEN_KEYS).isEmpty()
                )
            }
        }
    }

    @Test
    fun archivingActivePaidVehicleFreesSlotForNextVehicle() {
        val bus1 = makeRoute("bus_1", createdAtMs = 1_000L, active = true)
        val bus2 = makeRoute("bus_2", createdAtMs = 2_000L, active = true)
        val bus3 = makeRoute("bus_3", createdAtMs = 3_000L, active = true)
        val plan = TransportPlanDocument(busSlots = 1, vanSlots = 0, validUntilMs = baseNowMs + 10L * TransportPlanConstants.DAY_MS)

        val beforeArchive = TransportPlanEngine.evaluateForRoutes(listOf(bus1, bus2, bus3), plan, baseNowMs)
        assertEquals(TransportPlanTier.PAID, beforeArchive.entitlementFor("bus_1").planTier)
        assertEquals(TransportPlanTier.FREE, beforeArchive.entitlementFor("bus_2").planTier)
        assertEquals(TransportPlanTier.OVER_LIMIT, beforeArchive.entitlementFor("bus_3").planTier)

        val afterArchive = TransportPlanEngine.evaluateForRoutes(
            listOf(bus1.copy(active = false), bus2, bus3),
            plan,
            baseNowMs
        )
        assertEquals(TransportPlanTier.FREE, afterArchive.entitlementFor("bus_1").planTier)
        assertEquals(TransportPlanTier.PAID, afterArchive.entitlementFor("bus_2").planTier)
        assertEquals(TransportPlanTier.FREE, afterArchive.entitlementFor("bus_3").planTier)
    }

    // -------------------------------------------------------------------------
    // 4. BusSummaryEngine + BusSummaryPublisher Integration & 90 KB Budget
    // -------------------------------------------------------------------------

    @Test
    fun summaryHash_includesSemanticPlanFieldsAndExcludesPlanPublishedAtMs() {
        val route = makeRoute("bus_1", vehicleType = "School Bus", createdAtMs = 1_000L)
        val freeEval = TransportPlanEngine.evaluateForRoutes(listOf(route), plan = null, nowMs = baseNowMs)
        val paidPlan = TransportPlanDocument(busSlots = 1, validUntilMs = baseNowMs + 30L * TransportPlanConstants.DAY_MS)
        val paidEval = TransportPlanEngine.evaluateForRoutes(listOf(route), plan = paidPlan, nowMs = baseNowMs)

        fun buildWith(ent: com.example.domain.VehiclePlanEntitlement, ts: Long): BuiltBusSummary =
            BusSummaryEngine.buildSummary(
                BusSummaryBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    school = sampleSchool,
                    route = route,
                    allSchoolStudents = listOf(makeStudent(1L, route.id)),
                    studentDocIdByLongId = mapOf(1L to "stu_1"),
                    nowMs = ts,
                    vehicleEntitlement = ent
                )
            )

        val free1 = buildWith(freeEval.entitlementFor("bus_1"), baseNowMs)
        val free2LaterTs = buildWith(freeEval.entitlementFor("bus_1"), baseNowMs + 60_000L)
        val paid1 = buildWith(paidEval.entitlementFor("bus_1"), baseNowMs)

        // Volatile planPublishedAtMs / publishedAtMs does not change hash
        assertEquals(free1.summaryHash, free2LaterTs.summaryHash)
        // Semantic plan change DOES change hash
        assertNotEquals(free1.summaryHash, paid1.summaryHash)

        // Changing planMessageCode alone also changes hash
        val expiredPlan = paidPlan.copy(validUntilMs = baseNowMs - 100L * TransportPlanConstants.HOUR_MS, graceHours = 24)
        val expiredEval = TransportPlanEngine.evaluateForRoutes(listOf(route), plan = expiredPlan, nowMs = baseNowMs)
        val expiredSummary = buildWith(expiredEval.entitlementFor("bus_1"), baseNowMs)
        assertNotEquals(free1.summaryHash, expiredSummary.summaryHash)
        assertEquals(TransportPlanConstants.MSG_PLAN_EXPIRED, expiredSummary.payload["planMessageCode"])
    }

    @Test
    fun debouncedRepublish_updatesOnlyAffectedBusesWhenPlanChanges() = runBlocking {
        val writtenBatches = mutableListOf<List<BuiltBusSummary>>()
        val fakeWriter = object : BusSummaryBatchWriter {
            override suspend fun writeBatch(orgId: String, summaries: List<BuiltBusSummary>): Result<Int> {
                writtenBatches += summaries
                return Result.success(summaries.size)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = BusSummaryPublisher(
                writer = fakeWriter,
                scope = scope,
                debounceMs = 40L,
                nowProvider = { baseNowMs }
            )
            val bus1 = makeRoute("bus_1", vehicleType = "Bus", createdAtMs = 1_000L)
            val bus2 = makeRoute("bus_2", vehicleType = "Bus", createdAtMs = 2_000L)
            val van1 = makeRoute("van_1", vehicleType = "Van", createdAtMs = 3_000L)
            val routes = listOf(bus1, bus2, van1)

            val initialEval = TransportPlanEngine.evaluateForRoutes(routes, plan = null, nowMs = baseNowMs)
            routes.forEach { r ->
                val summary = BusSummaryEngine.buildSummary(
                    BusSummaryBuildInput(
                        orgId = "org_1",
                        schoolDocId = "sch_1",
                        school = sampleSchool,
                        route = r,
                        nowMs = baseNowMs,
                        vehicleEntitlement = initialEval.entitlementFor(r.id)
                    )
                )
                publisher.enqueue("org_1", summary, BusSummaryTrigger.MANUAL_SYNC)
            }
            delay(100L)
            assertEquals(1, writtenBatches.size)
            assertEquals(setOf("bus_1", "bus_2", "van_1"), writtenBatches[0].map { it.busKey }.toSet())

            // Activate 1 BUS slot: bus_1 promotes FREE->PAID, bus_2 promotes OVER_LIMIT->FREE, while van_1 stays FREE (unchanged)
            val updatedPlan = TransportPlanDocument(
                busSlots = 1,
                vanSlots = 0,
                validUntilMs = baseNowMs + 30L * TransportPlanConstants.DAY_MS
            )
            val updatedEval = TransportPlanEngine.evaluateForRoutes(routes, plan = updatedPlan, nowMs = baseNowMs + 5_000L)
            routes.forEach { r ->
                val summary = BusSummaryEngine.buildSummary(
                    BusSummaryBuildInput(
                        orgId = "org_1",
                        schoolDocId = "sch_1",
                        school = sampleSchool,
                        route = r,
                        nowMs = baseNowMs + 5_000L,
                        vehicleEntitlement = updatedEval.entitlementFor(r.id)
                    )
                )
                publisher.enqueue("org_1", summary, BusSummaryTrigger.TRANSPORT_PLAN_CHANGE)
            }
            delay(100L)

            assertEquals(2, writtenBatches.size)
            assertEquals(setOf("bus_1", "bus_2"), writtenBatches[1].map { it.busKey }.toSet())
            assertEquals(
                "SKIPPED_UNCHANGED",
                publisher.busDiagnostics.value["van_1"]?.recentTriggers?.firstOrNull()?.outcome
            )

            // Activate 1 VAN slot: ONLY van_1 updates (FREE -> PAID), both buses stay SKIPPED_UNCHANGED
            val vanPlan = updatedPlan.copy(vanSlots = 1)
            val vanEval = TransportPlanEngine.evaluateForRoutes(routes, plan = vanPlan, nowMs = baseNowMs + 10_000L)
            routes.forEach { r ->
                val summary = BusSummaryEngine.buildSummary(
                    BusSummaryBuildInput(
                        orgId = "org_1",
                        schoolDocId = "sch_1",
                        school = sampleSchool,
                        route = r,
                        nowMs = baseNowMs + 10_000L,
                        vehicleEntitlement = vanEval.entitlementFor(r.id)
                    )
                )
                publisher.enqueue("org_1", summary, BusSummaryTrigger.TRANSPORT_PLAN_CHANGE)
            }
            delay(100L)

            assertEquals(3, writtenBatches.size)
            assertEquals(listOf("van_1"), writtenBatches[2].map { it.busKey })
            assertEquals("PAID", writtenBatches[2][0].payload["planTier"])
            assertEquals(
                "SKIPPED_UNCHANGED",
                publisher.busDiagnostics.value["bus_1"]?.recentTriggers?.firstOrNull()?.outcome
            )
            assertEquals(
                "SKIPPED_UNCHANGED",
                publisher.busDiagnostics.value["bus_2"]?.recentTriggers?.firstOrNull()?.outcome
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun tenBusesAndTenVansWith60StudentsEach_stayUnder90KbAndContainZeroPricesOrPhones() {
        val routes = (1..10).map { i -> makeRoute("bus_$i", "Bus", 1_000L * i) } +
            (1..10).map { i -> makeRoute("van_$i", "Van", 20_000L + 1_000L * i) }
        val plan = TransportPlanDocument(
            busSlots = 10,
            vanSlots = 10,
            validUntilMs = baseNowMs + 30L * TransportPlanConstants.DAY_MS
        )
        val eval = TransportPlanEngine.evaluateForRoutes(routes, plan, baseNowMs)
        assertEquals(10, eval.busPaidAssignedCount)
        assertEquals(10, eval.vanPaidAssignedCount)

        for (route in routes) {
            val students = (1..60).map { s -> makeStudent(s.toLong(), route.id) }
            val built = BusSummaryEngine.buildSummary(
                BusSummaryBuildInput(
                    orgId = "org_1",
                    schoolDocId = "sch_1",
                    school = sampleSchool,
                    route = route,
                    allSchoolStudents = students,
                    studentDocIdByLongId = students.associate { it.id to "stu_${it.id}" },
                    nowMs = baseNowMs,
                    vehicleEntitlement = eval.entitlementFor(route.id)
                )
            )
            assertTrue("Over 90KB: ${built.estimatedBytes}", built.estimatedBytes < BusSummaryContract.MAX_DOCUMENT_BYTES)
            assertTrue(BusSummaryLocalSchemaValidator.validate("org_1", route.id, built.payload).valid)
            val dumpWithoutHash = (built.payload - "summaryHash").toString()
            assertFalse(dumpWithoutHash.contains("9876543210"))
            assertFalse(dumpWithoutHash.contains("₹"))
            assertFalse(dumpWithoutHash.contains("busSlotPriceRs"))
            assertFalse(dumpWithoutHash.contains("vanSlotPriceRs"))
            val allKeys = BusSummarySanitizer.collectAllKeys(built.payload)
            assertTrue(allKeys.intersect(BusSummaryContract.FORBIDDEN_KEYS).isEmpty())
        }
    }

    // -------------------------------------------------------------------------
    // 5. Pricing Config & Request Validation
    // -------------------------------------------------------------------------

    @Test
    fun pricingConfig_clampsPrices1To9999AndCalculatesMonthlyAndTotalEstimates() {
        val defaultPricing = TransportPlanPricingConfig()
        assertEquals(99, defaultPricing.safeBusPriceRs)
        assertEquals(59, defaultPricing.safeVanPriceRs)
        assertEquals(99 * 2 + 59 * 3, defaultPricing.estimateMonthlyRs(2, 3))
        assertEquals((99 * 2 + 59 * 3) * 6, defaultPricing.estimateTotalRs(2, 3, 6))

        val fromLowRemote = TransportPlanPricingConfig.fromRemoteAdsConfig(
            RemoteAdsConfig(busSlotPriceRs = -5, vanSlotPriceRs = 0)
        )
        assertEquals(1, fromLowRemote.safeBusPriceRs)
        assertEquals(1, fromLowRemote.safeVanPriceRs)

        val fromHighRemote = TransportPlanPricingConfig.fromRemoteAdsConfig(
            RemoteAdsConfig(busSlotPriceRs = 50_000, vanSlotPriceRs = 10_000)
        )
        assertEquals(9999, fromHighRemote.safeBusPriceRs)
        assertEquals(9999, fromHighRemote.safeVanPriceRs)
    }

    @Test
    fun transportPlanRequestDocument_sanitizesValidatesPhoneSlotsMonthsAndStatus() {
        assertEquals("+919876543210", TransportPlanRequestDocument.sanitizePhone(" +91 98765-43210 "))
        assertEquals("9876543210", TransportPlanRequestDocument.sanitizePhone("98765+43210abc"))
        assertNull(TransportPlanRequestDocument.validatePhone("+919876543210"))
        assertNotNull(TransportPlanRequestDocument.validatePhone("12345"))
        assertNotNull(TransportPlanRequestDocument.validatePhone(""))

        val validReq = TransportPlanRequestDocument(
            requestedBusSlots = 2,
            requestedVanSlots = 1,
            months = 3,
            contactPhone = "+919876543210",
            note = "Call 10 AM - 5 PM",
            createdAtMs = baseNowMs,
            updatedAtMs = baseNowMs,
            orgName = "Sunrise Trust",
            ownerName = "Principal"
        )
        assertTrue(TransportPlanRequestDocument.validateForWrite(validReq).isEmpty())

        val badReq = validReq.copy(
            requestedBusSlots = 11,
            months = 5,
            contactPhone = "abc",
            status = "approved",
            updatedAtMs = baseNowMs - 10L
        )
        val errors = TransportPlanRequestDocument.validateForWrite(badReq)
        assertTrue(errors.size >= 4)

        val roundTrip = TransportPlanRequestDocument.fromMap(validReq.toFirestoreMap())
        assertEquals(validReq, roundTrip)
    }

    // -------------------------------------------------------------------------
    // 6. Contract Fixtures Verification
    // -------------------------------------------------------------------------

    @Test
    fun m14Fixtures_matchKotlinValidators() {
        val dir = listOf(
            File("tests/fixtures/driver-link"),
            File("../tests/fixtures/driver-link")
        ).firstOrNull { it.isDirectory }
        assertNotNull(dir)

        fun load(name: String): Map<String, Any> = parseJsonMap(File(dir!!, name).readText())

        listOf("busSummary_paid.json", "busSummary_free.json", "busSummary_over_limit.json").forEach { file ->
            val map = load(file)
            assertTrue(
                "Expected $file to validate cleanly",
                BusSummaryLocalSchemaValidator.validate(map["orgId"] as String, map["busKey"] as String, map).valid
            )
        }
        listOf("busSummary_plan_invalid_paid_no_gps.json", "busSummary_plan_invalid_free_no_ads.json").forEach { file ->
            val map = load(file)
            assertFalse(
                "Expected $file to fail validation",
                BusSummaryLocalSchemaValidator.validate(map["orgId"] as String, map["busKey"] as String, map).valid
            )
        }

        val validPlan = TransportPlanDocument.fromMap(load("transportPlan_valid.json"))
        assertNotNull(validPlan)
        assertEquals(2, validPlan!!.busSlots)
        assertEquals(1, validPlan.vanSlots)

        val validReq = TransportPlanRequestDocument.fromMap(load("transportPlanRequest_valid.json"))
        assertNotNull(validReq)
        assertTrue(TransportPlanRequestDocument.validateForWrite(validReq!!).isEmpty())

        val badPhoneReq = TransportPlanRequestDocument.fromMap(load("transportPlanRequest_invalid_phone.json"))!!
        assertFalse(TransportPlanRequestDocument.validateForWrite(badPhoneReq).isEmpty())

        val badStatusReq = TransportPlanRequestDocument.fromMap(load("transportPlanRequest_invalid_status.json"))!!
        assertFalse(TransportPlanRequestDocument.validateForWrite(badStatusReq).isEmpty())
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
