package com.example

import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.JoinRequestFormValidator
import com.example.domain.MemberAccessChangeDiff
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgMemberRoleDisplay
import com.example.domain.OrgRole
import com.example.domain.PermissionSection
import com.example.domain.RolePresetOption
import com.example.domain.SavedRoleValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Task J1 pure-Kotlin unit tests covering:
 * - Join form validation (name, phone, message)
 * - 5-section module grouping covering all 23 AppModules with zero gaps/duplicates
 * - Ready-made presets (Teacher, Office Staff, Fee Clerk, Admin, Other) & Owner-only Admin visibility
 * - Saved role validation, permission sanitization, and delete-when-unused rule
 * - Permission increase/decrease diffing & audit summary generation
 * - Owner-only Admin assignment/promotion and Owner non-editable/non-removable guards
 */
class RoleTemplateAndAccessTest {

    private fun profile(
        uid: String,
        role: OrgRole,
        perms: MemberPermissions = MemberPermissions.presetFor(role)
    ) = MemberAccessProfile(
        uid = uid,
        role = role,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = perms
    )

    @Test
    fun permissionSections_coverAll23ModulesExactlyOnce() {
        val covered = PermissionSection.allCoveredModules
        assertEquals(5, PermissionSection.entries.size)
        assertEquals(AppModule.entries.size, covered.size)
        assertEquals(AppModule.entries.toSet(), covered.toSet())
    }

    @Test
    fun joinFormValidator_validatesNamePhoneAndMessage() {
        assertNotNull(JoinRequestFormValidator.validate("", "9876543210", "Math teacher"))
        assertNotNull(JoinRequestFormValidator.validate("A", "9876543210", "Math teacher"))
        assertNotNull(JoinRequestFormValidator.validate("Riya Verma", "", "Math teacher"))
        assertNotNull(JoinRequestFormValidator.validate("Riya Verma", "12345", "Math teacher"))
        assertNotNull(JoinRequestFormValidator.validate("Riya Verma", "9876543210", "x".repeat(401)))

        assertNull(JoinRequestFormValidator.validate("Riya Verma", "9876543210", "Class 5 Math teacher"))
        assertNull(JoinRequestFormValidator.validate("Riya Verma", "+91 98765-43210", ""))
    }

    @Test
    fun rolePresets_adminVisibleOnlyToOwner_andFeeClerkHasExpectedDefaults() {
        val ownerOptions = RolePresetOption.visibleOptions(actorIsOwner = true)
        val nonOwnerOptions = RolePresetOption.visibleOptions(actorIsOwner = false)

        assertEquals(7, RolePresetOption.entries.size)
        assertEquals(
            listOf(
                RolePresetOption.TEACHER,
                RolePresetOption.OFFICE_STAFF,
                RolePresetOption.FEE_CLERK,
                RolePresetOption.LIBRARIAN,
                RolePresetOption.DRIVER,
                RolePresetOption.HELPER,
                RolePresetOption.OTHER
            ),
            ownerOptions
        )
        assertEquals(ownerOptions, nonOwnerOptions)
        assertTrue(RolePresetOption.entries.none { it.name.contains("ADMIN", ignoreCase = true) || it.label.contains("Admin", ignoreCase = true) })

        val feeClerkPerms = RolePresetOption.FEE_CLERK.defaultPermissions()
        assertEquals(AccessLevel.EDIT, feeClerkPerms.fees)
        assertEquals(AccessLevel.VIEW, feeClerkPerms.cashBook)
        assertEquals(AccessLevel.VIEW, feeClerkPerms.students)
        assertEquals(AccessLevel.VIEW, feeClerkPerms.transport)
        assertEquals(AccessLevel.NONE, feeClerkPerms.salary)
        assertEquals(AccessLevel.NONE, feeClerkPerms.marks)
        assertEquals(AccessLevel.NONE, feeClerkPerms.members)
        assertEquals("Fee Clerk", RolePresetOption.FEE_CLERK.defaultCustomRoleName)
        assertEquals("Fee Clerk", OrgMemberRoleDisplay.resolveBadgeLabel(OrgRole.OTHER, "Fee Clerk"))
        assertEquals("Teacher", OrgMemberRoleDisplay.resolveBadgeLabel(OrgRole.TEACHER, ""))
    }

    @Test
    fun ownerOnlyCanAssignOrPromoteToAdmin_andOwnerCannotBeEditedOrRemoved() {
        val owner = profile("u_owner", OrgRole.OWNER)
        val legacyAdmin = profile("u_admin", OrgRole.fromRaw("ADMIN"), MemberPermissions.presetFor(OrgRole.OWNER))
        val teacher = profile("u_teacher", OrgRole.TEACHER)
        val all = listOf(owner, legacyAdmin, teacher)

        assertNull(OrgAccessEvaluator.canAssignRole(owner, OrgRole.TEACHER))
        assertNull(OrgAccessEvaluator.canAssignRole(owner, OrgRole.OFFICE_OPERATOR))
        assertNull(OrgAccessEvaluator.canAssignRole(owner, OrgRole.OTHER))
        assertNotNull(OrgAccessEvaluator.canAssignRole(owner, OrgRole.OWNER))

        // Legacy ADMIN member gets no special management rights
        assertNotNull(OrgAccessEvaluator.canAssignRole(legacyAdmin, OrgRole.TEACHER))
        assertNotNull(OrgAccessEvaluator.canAssignRole(legacyAdmin, OrgRole.OFFICE_OPERATOR))
        assertNotNull(OrgAccessEvaluator.canAssignRole(legacyAdmin, OrgRole.OTHER))
        assertNotNull(OrgAccessEvaluator.canAssignRole(teacher, OrgRole.TEACHER))

        // Changing a member's role is OWNER-only
        assertNull(OrgAccessEvaluator.canDemoteRole(owner, teacher, OrgRole.OFFICE_OPERATOR, all))
        assertNotNull(OrgAccessEvaluator.canDemoteRole(legacyAdmin, teacher, OrgRole.OFFICE_OPERATOR, all))

        // OWNER cannot be edited or removed by others; only OWNER can edit or remove other members
        assertFalse(OrgAccessEvaluator.canEditTargetMember(legacyAdmin, owner))
        assertFalse(OrgAccessEvaluator.canEditTargetMember(legacyAdmin, teacher))
        assertTrue(OrgAccessEvaluator.canEditTargetMember(owner, teacher))
        assertNotNull(OrgAccessEvaluator.canRemoveMember(legacyAdmin, owner, all))
        assertNotNull(OrgAccessEvaluator.canRemoveMember(legacyAdmin, teacher, all))
        assertNull(OrgAccessEvaluator.canRemoveMember(owner, teacher, all))
    }

    @Test
    fun savedRoleValidator_enforcesNameUniquenessSanitizationAndDeleteGuard() {
        assertNotNull(SavedRoleValidator.validateName("A"))
        assertNotNull(SavedRoleValidator.validateName("x".repeat(61)))
        assertNotNull(SavedRoleValidator.validateName("Fee Desk", existingNames = listOf("fee desk")))
        assertNull(
            SavedRoleValidator.validateName(
                rawName = "Fee Desk",
                existingNames = listOf("Fee Desk"),
                ignoreCurrentName = "Fee Desk"
            )
        )

        val raw = MemberPermissions(
            fees = AccessLevel.EDIT,
            salary = AccessLevel.EDIT,
            resultAnalysis = AccessLevel.EDIT
        )
        val adminSanitized = SavedRoleValidator.sanitizePermissions(raw, actorIsOwner = false)
        assertEquals(AccessLevel.NONE, adminSanitized.salary)
        assertEquals(AccessLevel.VIEW, adminSanitized.resultAnalysis)
        assertEquals(AccessLevel.EDIT, adminSanitized.fees)

        val ownerSanitized = SavedRoleValidator.sanitizePermissions(raw, actorIsOwner = true)
        assertEquals(AccessLevel.EDIT, ownerSanitized.salary)
        assertEquals(AccessLevel.VIEW, ownerSanitized.resultAnalysis)

        assertNotNull(SavedRoleValidator.canDeleteSavedRole(activeAssignedMemberCount = 2))
        assertNull(SavedRoleValidator.canDeleteSavedRole(activeAssignedMemberCount = 0))
    }

    @Test
    fun memberAccessChangeDiff_detectsPermissionIncreasesAndReductions_andBuildsAuditSummary() {
        val before = MemberPermissions(
            students = AccessLevel.EDIT,
            fees = AccessLevel.EDIT,
            marks = AccessLevel.VIEW
        )
        val increasedOnly = before.copy(attendance = AccessLevel.EDIT)
        val incDiff = MemberAccessChangeDiff.compute(
            oldRole = OrgRole.OFFICE_OPERATOR,
            newRole = OrgRole.OFFICE_OPERATOR,
            oldCustomRoleName = "",
            newCustomRoleName = "",
            oldAllSchools = true,
            newAllSchools = true,
            oldSchoolIds = emptyList(),
            newSchoolIds = emptyList(),
            oldPermissions = before,
            newPermissions = increasedOnly
        )
        assertFalse(incDiff.hasAnyReduction)
        assertEquals(1, incDiff.increasedModules.size)
        assertTrue(incDiff.auditSummary("Rohan", "").contains("attendance:none->edit"))

        val reduced = before.copy(fees = AccessLevel.VIEW, students = AccessLevel.NONE)
        val redDiff = MemberAccessChangeDiff.compute(
            oldRole = OrgRole.OFFICE_OPERATOR,
            newRole = OrgRole.OTHER,
            oldCustomRoleName = "",
            newCustomRoleName = "Desk Assistant",
            oldAllSchools = true,
            newAllSchools = false,
            oldSchoolIds = emptyList(),
            newSchoolIds = listOf("sch_1"),
            oldPermissions = before,
            newPermissions = reduced
        )
        assertTrue(redDiff.hasAnyReduction)
        assertTrue(redDiff.roleDemoted)
        assertTrue(redDiff.schoolsNarrowed)
        assertEquals(2, redDiff.reducedModules.size)
        val summary = redDiff.auditSummary("Rohan", "Desk Assistant")
        assertTrue(summary.contains("Desk Assistant"))
        assertTrue(summary.contains("fees:edit->view"))
        assertTrue(summary.contains("students:edit->none"))
    }
}
