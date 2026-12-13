package com.example

import com.example.data.cloud.CloudMember
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.MemberAccessChangeDiff
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgMemberRoleDisplay
import com.example.domain.OrgRole
import com.example.domain.RolePresetOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * TASK M13 pure-Kotlin unit tests covering:
 * - OrgRole.DRIVER and OrgRole.HELPER in the existing OrgRole enum (no second role system)
 * - Safe parsing via OrgRole.fromRawOrNull() and fail-closed zero-access behavior for unknown roles
 *   and DRIVER/HELPER even when permissions map is empty, missing, or contains stale/corrupt grants
 * - All-NONE permissions preset for DRIVER and HELPER across all 23 AppModules
 * - RolePresetOption, assignablePresets, joinRequestRoles, bilingual labels, and MemberAccessChangeDiff
 * - canUseMainSchoolApp() gating (zero school listeners for DRIVER/HELPER/unknown)
 * - Additive M13 expireAt JSON fixtures under tests/fixtures/driver-link/
 */
class M13DriverHelperRolesTest {

    @Test
    fun orgRole_includesDriverAndHelper_withBilingualLabelsAndFlags() {
        assertEquals(OrgRole.DRIVER, OrgRole.fromRawOrNull("DRIVER"))
        assertEquals(OrgRole.DRIVER, OrgRole.fromRawOrNull("driver"))
        assertEquals(OrgRole.HELPER, OrgRole.fromRawOrNull("HELPER"))
        assertEquals(OrgRole.HELPER, OrgRole.fromRawOrNull("helper"))
        assertNull(OrgRole.fromRawOrNull("FUTURE_ROLE"))
        assertNull(OrgRole.fromRawOrNull(""))

        assertTrue(OrgRole.DRIVER.isTransportOnly)
        assertTrue(OrgRole.HELPER.isTransportOnly)
        assertFalse(OrgRole.OWNER.isTransportOnly)
        assertFalse(OrgRole.OFFICE_OPERATOR.isTransportOnly)
        assertFalse(OrgRole.TEACHER.isTransportOnly)
        assertFalse(OrgRole.OTHER.isTransportOnly)

        assertEquals("Driver", OrgRole.DRIVER.localizedLabel(isHindi = false))
        assertEquals("ड्राइवर", OrgRole.DRIVER.localizedLabel(isHindi = true))
        assertEquals("Helper / Conductor", OrgRole.HELPER.localizedLabel(isHindi = false))
        assertEquals("हेल्पर / कंडक्टर", OrgRole.HELPER.localizedLabel(isHindi = true))
        assertEquals("Helper", OrgRole.HELPER.localizedShortLabel(isHindi = false))
        assertEquals("हेल्पर", OrgRole.HELPER.localizedShortLabel(isHindi = true))

        assertTrue(OrgRole.DRIVER in OrgRole.assignablePresets)
        assertTrue(OrgRole.HELPER in OrgRole.assignablePresets)
        assertTrue(OrgRole.DRIVER in OrgRole.joinRequestRoles)
        assertTrue(OrgRole.HELPER in OrgRole.joinRequestRoles)
        assertFalse(OrgRole.OWNER in OrgRole.assignablePresets)
    }

    @Test
    fun permissionsPreset_driverAndHelper_areAllNoneAcrossAll23Modules() {
        val driverPreset = MemberPermissions.presetFor(OrgRole.DRIVER)
        val helperPreset = MemberPermissions.presetFor(OrgRole.HELPER)
        assertEquals(MemberPermissions(), driverPreset)
        assertEquals(MemberPermissions(), helperPreset)
        for (mod in AppModule.entries) {
            assertEquals("DRIVER must have NONE for $mod", AccessLevel.NONE, driverPreset.levelFor(mod))
            assertEquals("HELPER must have NONE for $mod", AccessLevel.NONE, helperPreset.levelFor(mod))
        }
    }

    @Test
    fun failClosed_unknownRoleWithoutExplicitPermissions_getsZeroSchoolAccess() {
        val unknownWithoutPerms = CloudMember(
            uid = "u_future",
            name = "Future Staff",
            role = "FUTURE_ROLE",
            status = "active",
            allSchools = true,
            schools = listOf("sch_1"),
            permissions = emptyMap(),
            hasExplicitPermissionsMap = false
        )
        assertNull(unknownWithoutPerms.knownOrgRole)
        val profile = unknownWithoutPerms.toAccessProfile()
        assertFalse(OrgAccessEvaluator.canUseMainSchoolApp(profile))
        assertFalse(OrgAccessEvaluator.canAccessSchool(profile, "sch_1"))
        for (mod in AppModule.entries) {
            assertFalse("Unknown role must not view $mod", OrgAccessEvaluator.canViewModule(profile, mod))
            assertFalse("Unknown role must not edit $mod", OrgAccessEvaluator.canEditModule(profile, mod))
        }
    }

    @Test
    fun failClosed_driverAndHelper_getZeroSchoolAccessEvenWithCorruptPermissionsMap() {
        val corruptPerms = AppModule.entries.associate { it.key to "edit" }
        for (roleStr in listOf("DRIVER", "HELPER")) {
            val member = CloudMember(
                uid = "u_$roleStr",
                name = "Transport Staff",
                role = roleStr,
                status = "active",
                allSchools = true,
                schools = listOf("sch_1"),
                permissions = corruptPerms,
                hasExplicitPermissionsMap = true
            )
            assertTrue(member.isTransportOnly)
            assertEquals(MemberPermissions(), member.parsedPermissions)
            val profile = member.toAccessProfile()
            assertTrue(OrgAccessEvaluator.isTransportOnly(profile))
            assertFalse(OrgAccessEvaluator.canUseMainSchoolApp(profile))
            assertFalse(OrgAccessEvaluator.isOwner(profile))
            assertFalse(OrgAccessEvaluator.needsTeacherProfileOnboarding(profile))
            assertFalse(OrgAccessEvaluator.canAccessSchool(profile, "sch_1"))
            for (mod in AppModule.entries) {
                assertFalse("$roleStr must not view $mod", OrgAccessEvaluator.canViewModule(profile, mod))
                assertFalse("$roleStr must not edit $mod", OrgAccessEvaluator.canEditModule(profile, mod))
            }
        }
    }

    @Test
    fun rolePresetOption_driverAndHelper_inferenceAndDiffs() {
        assertEquals(RolePresetOption.DRIVER, RolePresetOption.inferFromMember(OrgRole.DRIVER, ""))
        assertEquals(RolePresetOption.HELPER, RolePresetOption.inferFromMember(OrgRole.HELPER, ""))
        assertTrue(RolePresetOption.DRIVER.isTransportOnly)
        assertTrue(RolePresetOption.HELPER.isTransportOnly)
        assertEquals(MemberPermissions(), RolePresetOption.DRIVER.defaultPermissions())
        assertEquals(MemberPermissions(), RolePresetOption.HELPER.defaultPermissions())

        assertEquals("Driver", OrgMemberRoleDisplay.resolveBadgeLabel(OrgRole.DRIVER, "", isHindi = false))
        assertEquals("ड्राइवर", OrgMemberRoleDisplay.resolveBadgeLabel(OrgRole.DRIVER, "", isHindi = true))
        assertEquals("Helper", OrgMemberRoleDisplay.resolveBadgeLabel(OrgRole.HELPER, "", isHindi = false))
        assertEquals("हेल्पर", OrgMemberRoleDisplay.resolveBadgeLabel(OrgRole.HELPER, "", isHindi = true))

        val owner = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        assertNull(OrgAccessEvaluator.canAssignRole(owner, OrgRole.DRIVER))
        assertNull(OrgAccessEvaluator.canAssignRole(owner, OrgRole.HELPER))

        val diff = MemberAccessChangeDiff.compute(
            oldRole = OrgRole.TEACHER,
            newRole = OrgRole.DRIVER,
            oldCustomRoleName = "",
            newCustomRoleName = "",
            oldAllSchools = false,
            newAllSchools = false,
            oldSchoolIds = listOf("sch_1"),
            newSchoolIds = emptyList(),
            oldPermissions = MemberPermissions.presetFor(OrgRole.TEACHER),
            newPermissions = MemberPermissions.presetFor(OrgRole.DRIVER)
        )
        assertTrue(diff.roleDemoted)
        assertTrue(diff.hasAnyReduction)
    }

    @Test
    fun m13ExpireAtFixtures_existAndContainValidSchemaKeys() {
        val rootCandidates = listOf(File("tests/fixtures/driver-link"), File("../tests/fixtures/driver-link"))
        val dir = rootCandidates.firstOrNull { it.isDirectory }
        assertNotNull("Expected tests/fixtures/driver-link directory", dir)

        val cbsFile = File(dir!!, "childBusStatus_created_with_expireAt.json")
        assertTrue("Missing childBusStatus_created_with_expireAt.json", cbsFile.isFile)
        val cbsText = cbsFile.readText()
        assertTrue(cbsText.contains("\"expireAtMs\""))
        assertTrue(cbsText.contains("\"expireAt\""))
        assertTrue(cbsText.contains("\"status\": \"BOARDED\""))

        val tripFile = File(dir, "busTrip_valid_with_expireAt.json")
        assertTrue("Missing busTrip_valid_with_expireAt.json", tripFile.isFile)
        val tripText = tripFile.readText()
        assertTrue(tripText.contains("\"expireAtMs\""))
        assertTrue(tripText.contains("\"expireAt\""))
        assertTrue(tripText.contains("\"endedBy\": \"DRIVER\""))
        assertFalse("busTrip fixture must NOT contain GPS coordinates", tripText.contains("\"lat\""))
    }
}
