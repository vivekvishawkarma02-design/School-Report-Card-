package com.example

import com.example.domain.CurriculumThresholdSettings
import com.example.domain.DriverLinkCodeRecord
import com.example.domain.FeePolicyConfig
import com.example.domain.LibraryBookRecord
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanRequestDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TASK M16 (C2): Schema Forward-Compatibility Guard Tests.
 *
 * Ensures existing `fromMap` parsers and enum decoders accept:
 * 1) Higher future `schemaVersion` values (`schemaVersion = 2` / `99`) without crashing or dropping docs.
 * 2) Extra unknown future fields alongside existing required fields.
 * 3) Unknown role strings fail closed via `OrgRole.fromRawOrNull(...) == null` instead of silently elevating.
 */
class SchemaForwardCompatTest {

    @Test
    fun parsersAcceptHigherSchemaVersionAndUnknownFieldsWithoutCrashing() {
        // 1. TransportPlanDocument
        val plan = TransportPlanDocument.fromMap(
            mapOf(
                "schemaVersion" to 2,
                "busSlots" to 3,
                "vanSlots" to 2,
                "validUntilMs" to 2_000_000_000_000L,
                "graceHours" to 48,
                "state" to "ACTIVE",
                "updatedAtMs" to 1_750_000_000_000L,
                "note" to "Future upgrade",
                "activatedBy" to "admin_future",
                "futureTierBadge" to "GOLD_PLUS",
                "futureNestedMap" to mapOf("x" to 123, "y" to "abc")
            )
        )
        assertNotNull(plan)
        assertEquals(2, plan!!.schemaVersion)
        assertEquals(3, plan.busSlots)
        assertEquals(2, plan.vanSlots)

        // 2. TransportPlanRequestDocument
        val planReq = TransportPlanRequestDocument.fromMap(
            mapOf(
                "schemaVersion" to 3,
                "requestedBusSlots" to 2,
                "requestedVanSlots" to 1,
                "months" to 3,
                "contactPhone" to "9876543210",
                "note" to "Please activate",
                "status" to "REQUESTED",
                "createdAtMs" to 1_750_000_000_000L,
                "updatedAtMs" to 1_750_000_000_000L,
                "futureBillingRegion" to "IN-NORTH"
            )
        )
        assertNotNull(planReq)
        assertEquals(3, planReq!!.schemaVersion)
        assertEquals(2, planReq.requestedBusSlots)

        // 3. FeePolicyConfig
        val feePolicy = FeePolicyConfig.fromMap(
            id = "sch_1",
            raw = mapOf(
                "schemaVersion" to 2,
                "schoolId" to "sch_1",
                "policyRevision" to 4,
                "effectiveFromDateIso" to "2026-04-01",
                "roundingMode" to "NEAREST",
                "futureDiscountFlag" to true,
                "futureMetadata" to listOf("v2", "promo")
            )
        )
        assertEquals(2, feePolicy.schemaVersion)
        assertEquals(4, feePolicy.policyRevision)
        assertEquals("sch_1", feePolicy.schoolId)

        // 4. DriverLinkCodeRecord
        val driverCode = DriverLinkCodeRecord.fromMap(
            docId = "DRV99881",
            data = mapOf(
                "schemaVersion" to 2,
                "code" to "DRV99881",
                "orgId" to "org_1",
                "schoolId" to "sch_1",
                "busKey" to "bus_1",
                "expiresAtMs" to 1_900_000_000_000L,
                "usesLeft" to 2,
                "maxUses" to 5,
                "revoked" to false,
                "createdBy" to "owner_1",
                "createdAtMs" to 1_750_000_000_000L,
                "futureVehicleTag" to "EV_BUS"
            )
        )
        assertNotNull(driverCode)
        assertEquals("bus_1", driverCode!!.busKey)
        assertEquals(2, driverCode.usesLeft)

        // 5. LibraryBookRecord
        val book = LibraryBookRecord.fromMap(
            docId = "lbook_sch_1_abc",
            raw = mapOf(
                "schemaVersion" to 2,
                "schoolId" to "sch_1",
                "title" to "Physics Vol 2",
                "author" to "H.C. Verma",
                "copies" to emptyList<Any>(),
                "unknownFutureField" to "safe_to_ignore"
            )
        )
        assertNotNull(book)
        assertEquals("Physics Vol 2", book!!.title)

        // 6. CurriculumThresholdSettings
        val threshold = CurriculumThresholdSettings.fromMap(
            docId = "sch_1",
            data = mapOf(
                "schemaVersion" to 4,
                "schoolId" to "sch_1",
                "slightlyBehindPct" to 12,
                "behindPct" to 25,
                "futureAiFlag" to false
            )
        )
        assertEquals(12, threshold.slightlyBehindPct)
        assertEquals(25, threshold.behindPct)
    }

    @Test
    fun memberPermissionsAndRoles_failClosedOnUnknownValues() {
        val perms = MemberPermissions.fromMap(
            mapOf(
                "students" to "edit",
                "futureNewModule" to "edit",
                "marks" to "FUTURE_UNKNOWN_LEVEL"
            )
        )
        assertEquals(com.example.domain.AccessLevel.EDIT, perms.students)
        assertEquals(com.example.domain.AccessLevel.NONE, perms.marks)

        assertNull(OrgRole.fromRawOrNull("FUTURE_SUPER_ADMIN"))
        assertEquals(OrgRole.DRIVER, OrgRole.fromRawOrNull("DRIVER"))
        assertEquals(OrgRole.HELPER, OrgRole.fromRawOrNull("HELPER"))
        assertTrue(OrgRole.DRIVER.isTransportOnly)
        assertTrue(OrgRole.HELPER.isTransportOnly)
    }
}
