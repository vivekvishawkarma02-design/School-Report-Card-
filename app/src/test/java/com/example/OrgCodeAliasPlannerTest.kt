package com.example

import com.example.data.StudentEntity
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.OrgCodeAliasFlagPolicy
import com.example.data.cloud.OrgCodeAliasFlags
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgCodeAliasEligibility
import com.example.domain.OrgCodeAliasPlanner
import com.example.domain.OrgCodeReservationResult
import com.example.domain.OrgRole
import com.example.domain.ParentInviteSlipPlanResult
import com.example.domain.ParentInviteSlipPlanner
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrgCodeAliasPlannerTest {

    private val legacyCode = "samplelegacyschool001orgcode"
    private val aliasCode = "ab123456"

    @After
    fun tearDown() {
        OrgCodeAliasFlags.resetForTest()
    }

    @Test
    fun evaluateEligibility_coversAllGates() {
        assertEquals(
            OrgCodeAliasEligibility.FlagDisabled,
            OrgCodeAliasPlanner.evaluateEligibility(
                featureEnabled = false,
                isOwner = true,
                primaryCode = legacyCode,
                existingAliasCode = ""
            )
        )
        assertEquals(
            OrgCodeAliasEligibility.NotOwner,
            OrgCodeAliasPlanner.evaluateEligibility(
                featureEnabled = true,
                isOwner = false,
                primaryCode = legacyCode,
                existingAliasCode = ""
            )
        )
        assertEquals(
            OrgCodeAliasEligibility.AlreadyHasAlias("AB123456"),
            OrgCodeAliasPlanner.evaluateEligibility(
                featureEnabled = true,
                isOwner = true,
                primaryCode = legacyCode,
                existingAliasCode = aliasCode
            )
        )
        assertEquals(
            OrgCodeAliasEligibility.AlreadyShortCode,
            OrgCodeAliasPlanner.evaluateEligibility(
                featureEnabled = true,
                isOwner = true,
                primaryCode = "k1234567",
                existingAliasCode = ""
            )
        )
        assertEquals(
            OrgCodeAliasEligibility.Eligible,
            OrgCodeAliasPlanner.evaluateEligibility(
                featureEnabled = true,
                isOwner = true,
                primaryCode = legacyCode,
                existingAliasCode = ""
            )
        )
    }

    @Test
    fun reserveAliasCode_skipsPrimaryCollisionAndRetriesUpToMaxAttempts() = runBlocking {
        val candidates = ArrayDeque(listOf("sampleleg", "ab123456", "cd234567"))
        val checked = mutableListOf<String>()
        val result = OrgCodeAliasPlanner.reserveAliasCode(
            featureEnabled = true,
            isOwner = true,
            primaryCode = "sampleleg",
            existingAliasCode = "",
            maxAttempts = 5,
            generator = { candidates.removeFirst() },
            isAvailable = { storageId ->
                checked.add(storageId)
                Result.success(storageId == "cd234567")
            }
        )
        assertTrue(result is OrgCodeReservationResult.Available)
        val reserved = result as OrgCodeReservationResult.Available
        assertEquals("cd234567", reserved.storageId)
        assertEquals("CD234567", reserved.displayCode)
        // Primary code collision must be skipped without calling isAvailable
        assertFalse(checked.contains("sampleleg"))
        assertEquals(listOf("ab123456", "cd234567"), checked)
    }

    @Test
    fun reserveAliasCode_rejectsIneligibleWithoutQueryingFirestore() = runBlocking {
        var calls = 0
        val result = OrgCodeAliasPlanner.reserveAliasCode(
            featureEnabled = false,
            isOwner = true,
            primaryCode = legacyCode,
            existingAliasCode = "",
            isAvailable = {
                calls++
                Result.success(true)
            }
        )
        assertTrue(result is OrgCodeReservationResult.Error)
        assertEquals(0, calls)
    }

    @Test
    fun reserveAliasCode_returnsExhaustedWhenAllAttemptsCollide() = runBlocking {
        var seq = 0
        val result = OrgCodeAliasPlanner.reserveAliasCode(
            featureEnabled = true,
            isOwner = true,
            primaryCode = legacyCode,
            existingAliasCode = "",
            maxAttempts = 3,
            generator = { "ab12345${seq++}" },
            isAvailable = { Result.success(false) }
        )
        assertTrue(result is OrgCodeReservationResult.Exhausted)
    }

    @Test
    fun effectiveDisplayCode_and_legacyWarning_behaveCorrectly() {
        assertEquals(legacyCode, OrgCodeAliasPlanner.effectiveCode(legacyCode, ""))
        assertEquals(legacyCode, OrgCodeAliasPlanner.effectiveDisplayCode(legacyCode, ""))
        assertTrue(OrgCodeAliasPlanner.shouldWarnLegacyLongCode(legacyCode, ""))

        assertEquals(aliasCode, OrgCodeAliasPlanner.effectiveCode(legacyCode, aliasCode))
        assertEquals("AB123456", OrgCodeAliasPlanner.effectiveDisplayCode(legacyCode, aliasCode))
        assertFalse(OrgCodeAliasPlanner.shouldWarnLegacyLongCode(legacyCode, aliasCode))

        val info = OrgCodeAliasPlanner.resolveDisplayInfo(legacyCode, aliasCode)
        assertTrue(info.hasAlias)
        assertEquals(legacyCode, info.primaryDisplayCode)
        assertEquals("AB123456", info.aliasDisplayCode)
        assertEquals("AB123456", info.effectiveDisplayCode)
        assertFalse(info.showLegacyCodeWarning)
    }

    @Test
    fun cloudOrganisation_and_payloadBuilders_matchRulesSchema() {
        val orgWithoutAlias = CloudOrganisation(id = "org_1", name = "Demo", code = legacyCode)
        assertFalse(orgWithoutAlias.hasAliasCode)
        assertEquals(legacyCode, orgWithoutAlias.effectiveCode)
        assertEquals(legacyCode, orgWithoutAlias.effectiveDisplayCode)

        val orgWithAlias = orgWithoutAlias.copy(aliasCode = aliasCode)
        assertTrue(orgWithAlias.hasAliasCode)
        assertEquals(aliasCode, orgWithAlias.effectiveCode)
        assertEquals("AB123456", orgWithAlias.effectiveDisplayCode)

        val orgCodeFields = OrgCodeAliasPlanner.buildOrgCodeDocFields(
            orgId = " org_1 ",
            orgName = " Demo School ".repeat(20),
            ownerUid = " owner_1 ",
            createdAtValue = "TS"
        )
        assertEquals(setOf("orgId", "name", "ownerUid", "createdAt"), orgCodeFields.keys)
        assertEquals("org_1", orgCodeFields["orgId"])
        assertEquals("owner_1", orgCodeFields["ownerUid"])
        assertEquals(120, (orgCodeFields["name"] as String).length)

        val updateFields = OrgCodeAliasPlanner.buildOrgAliasUpdateFields("AB123456", "TS")
        assertEquals(setOf("aliasCode", "updatedAt"), updateFields.keys)
        assertEquals("ab123456", updateFields["aliasCode"])
    }

    @Test
    fun parentInviteSlipPlanner_usesAliasDisplayAndSuppressesLegacyWarning() {
        assertEquals("AB123456", ParentInviteSlipPlanner.formatSchoolCodeForSlip(legacyCode, aliasCode))
        assertFalse(ParentInviteSlipPlanner.isLegacyLongSchoolCode(legacyCode, aliasCode))
        assertTrue(ParentInviteSlipPlanner.isLegacyLongSchoolCode(legacyCode, ""))

        val ownerProfile = MemberAccessProfile(
            uid = "owner_uid",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val student = StudentEntity(
            id = 1L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM-1",
            name = "Aarav Sharma",
            fatherName = "Father 1",
            motherName = "Mother 1",
            dob = "2016-01-01",
            mobile = "9999900001",
            address = "Line 1",
            className = "5",
            section = "A",
            rollNo = 1
        )
        val plan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-27",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = listOf(student),
            studentDocIdByLongId = mapOf(1L to "stu_1"),
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = legacyCode,
            schoolDisplayName = "Demo Public School",
            schoolAddress = "Station Road",
            nowMs = 1_700_000_000_000L,
            aliasCode = aliasCode
        )
        assertTrue(plan is ParentInviteSlipPlanResult.Ready)
        val ready = plan as ParentInviteSlipPlanResult.Ready
        assertEquals("AB123456", ready.schoolCodeDisplay)
        assertFalse(ready.legacyLongSchoolCodeWarning)
    }

    @Test
    fun flags_defaultToFalse() {
        assertEquals("org_alias_code_enabled", OrgCodeAliasFlagPolicy.KEY_ALIAS_CODE_ENABLED)
        assertFalse(OrgCodeAliasFlagPolicy.DEFAULT_ALIAS_CODE_ENABLED)
        assertEquals(mapOf("org_alias_code_enabled" to false), OrgCodeAliasFlagPolicy.defaultsMap())
        assertFalse(OrgCodeAliasFlags.isAliasCodeEnabled())
    }
}
