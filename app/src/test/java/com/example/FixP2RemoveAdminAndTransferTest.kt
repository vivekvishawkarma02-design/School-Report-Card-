package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSavedRole
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgMemberRoleDisplay
import com.example.domain.OrgRole
import com.example.domain.PermissionSection
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.SalaryAccessEvaluator
import com.example.domain.SessionBackupAccessEvaluator
import com.example.domain.DiaryBirthdayAccessEvaluator
import com.example.domain.RemarksGateAccessEvaluator
import com.example.domain.FeeAccessEvaluator
import com.example.domain.RolePresetOption
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.ui.MemberAccessAndApprovalDialog
import com.example.ui.SchoolUiState
import com.example.ui.SettingsCatalog
import com.example.ui.TransferOwnershipDialog
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FIX-P2 Comprehensive Unit & Robolectric Tests:
 * 1. No "Admin" role in any role enum, preset list, assignable role list, or SettingsCatalog string.
 * 2. Legacy raw "ADMIN" member maps to OrgRole.OTHER and receives zero special privileges before migration.
 * 3. One-time legacy ADMIN -> OTHER ("Admin (old)") migration planner is idempotent and preserves permissions & school scope.
 * 4. Ownership transfer validation (typed school code, non-owner rejection, self-transfer rejection) and UI dialog + approve-sheet layouts across 320dp/360dp/411dp, font scales 1.0/1.3/1.5, light & dark themes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FixP2RemoveAdminAndTransferTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun noAdminRoleInAnyRoleListPresetOrSettingsCatalogStrings() {
        // 1. OrgRole has OWNER, OFFICE_OPERATOR, TEACHER, DRIVER, HELPER, OTHER (never ADMIN)
        assertEquals(
            listOf(
                OrgRole.OWNER,
                OrgRole.OFFICE_OPERATOR,
                OrgRole.TEACHER,
                OrgRole.DRIVER,
                OrgRole.HELPER,
                OrgRole.OTHER
            ),
            OrgRole.entries
        )
        assertEquals(
            listOf(
                OrgRole.OFFICE_OPERATOR,
                OrgRole.TEACHER,
                OrgRole.DRIVER,
                OrgRole.HELPER,
                OrgRole.OTHER
            ),
            OrgRole.assignablePresets
        )
        assertEquals(
            listOf(
                OrgRole.TEACHER,
                OrgRole.OFFICE_OPERATOR,
                OrgRole.DRIVER,
                OrgRole.HELPER,
                OrgRole.OTHER
            ),
            OrgRole.joinRequestRoles
        )
        assertTrue(OrgRole.entries.none { it.name.contains("ADMIN", ignoreCase = true) })
        assertTrue(OrgRole.entries.none { it.label.contains("Admin", ignoreCase = true) })
        assertTrue(OrgRole.entries.none { it.shortLabel.contains("Admin", ignoreCase = true) })

        // 2. RolePresetOption has TEACHER, OFFICE_STAFF, FEE_CLERK, LIBRARIAN, DRIVER, HELPER, OTHER (never ADMIN)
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
            RolePresetOption.entries
        )
        assertEquals(RolePresetOption.entries, RolePresetOption.visibleOptions(actorIsOwner = true))
        assertEquals(RolePresetOption.entries, RolePresetOption.visibleOptions(actorIsOwner = false))
        assertTrue(RolePresetOption.entries.none { it.name.contains("ADMIN", ignoreCase = true) })
        assertTrue(RolePresetOption.entries.none { it.label.contains("Admin", ignoreCase = true) })
        assertTrue(RolePresetOption.entries.none { it.subtitle.contains("Admin", ignoreCase = true) })

        // 3. SettingsCatalog groups and entries never mention an "Admin" role in English or Hindi
        SettingsCatalog.allEntries.forEach { entry ->
            assertFalse("Settings entry '${entry.id}' titleEn mentions Admin: ${entry.titleEn}", entry.titleEn.contains("Admin", ignoreCase = true))
            assertFalse("Settings entry '${entry.id}' helperEn mentions Admin: ${entry.helperEn}", entry.helperEn.contains("Admin", ignoreCase = true))
            assertFalse("Settings entry '${entry.id}' titleHi mentions एडमिन: ${entry.titleHi}", entry.titleHi.contains("एडमिन"))
            assertFalse("Settings entry '${entry.id}' helperHi mentions एडमिन: ${entry.helperHi}", entry.helperHi.contains("एडमिन"))
        }
        PermissionSection.entries.forEach { sec ->
            assertFalse("PermissionSection '${sec.name}' title mentions Admin: ${sec.title}", sec.title.contains("Admin", ignoreCase = true))
        }
    }

    @Test
    fun legacyAdminMemberGetsZeroSpecialPrivilegesBeforeMigration() {
        assertEquals(OrgRole.OTHER, OrgRole.fromRaw("ADMIN"))
        assertEquals(OrgRole.OTHER, OrgRole.fromRaw("admin"))

        // Legacy ADMIN doc with all-NONE module permissions gets zero access anywhere
        val legacyZero = MemberAccessProfile(
            uid = "u_legacy_admin",
            role = OrgRole.fromRaw("ADMIN"),
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions()
        )
        val owner = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val teacher = MemberAccessProfile(
            uid = "u_teacher",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions.presetFor(OrgRole.TEACHER)
        )

        assertFalse(OrgAccessEvaluator.isOwner(legacyZero))
        assertFalse(OrgAccessEvaluator.canAccessSchool(legacyZero, "sch_2"))
        AppModule.entries.forEach { module ->
            assertFalse("Legacy ADMIN with empty permissions must not view $module", OrgAccessEvaluator.canViewModule(legacyZero, module))
            assertFalse("Legacy ADMIN with empty permissions must not edit $module", OrgAccessEvaluator.canEditModule(legacyZero, module))
        }

        // Even if legacy ADMIN had full module permissions (except members), Owner-only capabilities are denied
        val legacyWithOperationalPerms = legacyZero.copy(
            allSchools = true,
            permissions = MemberPermissions.presetFor(OrgRole.OWNER).copy(members = AccessLevel.NONE)
        )
        val allMembers = listOf(owner, legacyWithOperationalPerms, teacher)
        assertNotNull(OrgAccessEvaluator.canAssignRole(legacyWithOperationalPerms, OrgRole.TEACHER))
        assertNotNull(OrgAccessEvaluator.canRemoveMember(legacyWithOperationalPerms, teacher, allMembers))
        assertFalse(OrgAccessEvaluator.canEditTargetMember(legacyWithOperationalPerms, teacher))
        assertNotNull(OrgAccessEvaluator.canDemoteRole(legacyWithOperationalPerms, teacher, OrgRole.OTHER, allMembers))
        assertNotNull(OrgAccessEvaluator.canTransferOwnership(legacyWithOperationalPerms, teacher))
        assertNotNull(OrgAccessEvaluator.canDeleteOrganisation(legacyWithOperationalPerms, "SCH01", "SCH01", backupExported = true))

        // Signatures & Seal management is strictly Owner-only on SchoolUiState
        val legacyUiState = SchoolUiState(
            isInitialized = true,
            activeOrg = CloudOrganisation(id = "org1", name = "School", code = "sch01"),
            currentMember = CloudMember(
                id = "u_legacy_admin",
                uid = "u_legacy_admin",
                name = "Legacy Admin",
                role = "ADMIN",
                status = "active",
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            )
        )
        assertFalse(legacyUiState.canManageSignatures)

        assertFalse(SessionBackupAccessEvaluator.canUseBackupExport(legacyWithOperationalPerms))
        assertFalse(SessionBackupAccessEvaluator.canIncludeSalaryInBackup(legacyWithOperationalPerms))
        assertFalse(SessionBackupAccessEvaluator.canUndoSessionStart(legacyWithOperationalPerms))
        assertFalse(SalaryAccessEvaluator.canLockOrUnlockSalaryMonth(legacyWithOperationalPerms))
        assertFalse(SalaryAccessEvaluator.canGrantSalaryPermission(legacyWithOperationalPerms))
        assertFalse(FeeAccessEvaluator.isConcessionWithinMemberLimit(legacyWithOperationalPerms, 50.0, 20, false))
        assertFalse(OfficeOpsAccessEvaluator.isExpenseWithinMemberLimit(legacyWithOperationalPerms, 8000, 5000, false))

        // Past attendance edit date is NOT accessible by legacy ADMIN without attendance permission
        assertNotNull(
            StudentAttendanceAccessEvaluator.validateEditDateLimit(
                member = legacyZero,
                teacherScope = null,
                schoolId = "sch_1",
                className = "5th",
                section = "A",
                targetDateIso = "2026-04-01",
                todayIso = "2026-08-17",
                classTeacherDaysBackLimit = 7
            )
        )

        // Legacy ADMIN with no classDiary / studentRemarks permissions cannot read/write diary or remarks
        assertFalse(DiaryBirthdayAccessEvaluator.canViewClassDiary(legacyZero, null, "sch_1"))
        assertFalse(RemarksGateAccessEvaluator.canViewStudentRemarksForClass(legacyZero, null, "sch_1", "5th", "A"))
        assertFalse(RemarksGateAccessEvaluator.canPrintStudentRemarkSummaryPdf(legacyZero, "sch_1"))
    }

    @Test
    fun legacyAdminMigration_isIdempotentAndPreservesPermissionsAndSchoolScope() {
        val customPerms = MemberPermissions(
            students = AccessLevel.EDIT,
            fees = AccessLevel.EDIT,
            cashBook = AccessLevel.VIEW,
            attendance = AccessLevel.EDIT
        )
        val candidatesRound1 = listOf(
            OrgAccessEvaluator.LegacyAdminCandidate(
                uid = "u_owner",
                name = "Owner User",
                rawRole = "OWNER",
                customRoleName = "",
                allSchools = true,
                schoolIds = emptyList(),
                permissions = MemberPermissions.presetFor(OrgRole.OWNER)
            ),
            OrgAccessEvaluator.LegacyAdminCandidate(
                uid = "u_old_admin_1",
                name = "Rakesh Sharma",
                rawRole = "ADMIN",
                customRoleName = "",
                allSchools = false,
                schoolIds = listOf("sch_1", "sch_2"),
                permissions = customPerms
            ),
            OrgAccessEvaluator.LegacyAdminCandidate(
                uid = "u_old_admin_2",
                name = "Sunita Verma",
                rawRole = "admin",
                customRoleName = "Vice Principal",
                allSchools = true,
                schoolIds = emptyList(),
                permissions = customPerms
            ),
            OrgAccessEvaluator.LegacyAdminCandidate(
                uid = "u_teacher",
                name = "Teacher User",
                rawRole = "TEACHER",
                customRoleName = "",
                allSchools = false,
                schoolIds = listOf("sch_1"),
                permissions = MemberPermissions.presetFor(OrgRole.TEACHER)
            )
        )

        val plan1 = OrgAccessEvaluator.planLegacyAdminMigrations(candidatesRound1)
        assertEquals(2, plan1.size)

        val first = plan1[0]
        assertEquals("u_old_admin_1", first.uid)
        assertEquals(OrgRole.OTHER, first.newRole)
        assertEquals("Admin (old)", first.newCustomRoleName)
        assertEquals(false, first.preservedAllSchools)
        assertEquals(listOf("sch_1", "sch_2"), first.preservedSchoolIds)
        assertEquals(customPerms, first.preservedPermissions)
        assertEquals("Admin (old)", OrgMemberRoleDisplay.resolveBadgeLabel(first.newRole, first.newCustomRoleName))
        assertTrue(first.auditSummary.contains("Admin (old)"))

        val second = plan1[1]
        assertEquals("u_old_admin_2", second.uid)
        assertEquals(OrgRole.OTHER, second.newRole)
        assertEquals("Vice Principal", second.newCustomRoleName)
        assertEquals(true, second.preservedAllSchools)
        assertEquals(customPerms, second.preservedPermissions)

        // Round 2 after migration has applied: rawRole is now "OTHER" -> returns empty list (idempotent)
        val candidatesRound2 = candidatesRound1.map { c ->
            val migrated = plan1.find { it.uid == c.uid }
            if (migrated != null) {
                c.copy(
                    rawRole = migrated.newRole.name,
                    customRoleName = migrated.newCustomRoleName
                )
            } else c
        }
        val plan2 = OrgAccessEvaluator.planLegacyAdminMigrations(candidatesRound2)
        assertTrue("Second migration run must be a no-op", plan2.isEmpty())
    }

    @Test
    fun ownershipTransferValidation_enforcesOwnerActiveTargetAndExactOrgCode() {
        val owner = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val activeTeacher = MemberAccessProfile(
            uid = "u_teacher",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions.presetFor(OrgRole.TEACHER)
        )
        val removedMember = activeTeacher.copy(uid = "u_removed", status = MemberStatus.REMOVED)

        // 1. Non-owner cannot transfer
        val nonOwnerCheck = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
            actor = activeTeacher,
            target = owner,
            typedCode = "sunrise-01",
            expectedOrgCode = "sunrise-01"
        )
        assertFalse(nonOwnerCheck.canConfirmTransfer)
        assertNotNull(nonOwnerCheck.errorMessage)

        // 2. Owner cannot transfer to self or removed member
        val selfCheck = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
            actor = owner,
            target = owner,
            typedCode = "sunrise-01",
            expectedOrgCode = "sunrise-01"
        )
        assertFalse(selfCheck.canConfirmTransfer)
        assertNotNull(selfCheck.errorMessage)

        val removedCheck = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
            actor = owner,
            target = removedMember,
            typedCode = "sunrise-01",
            expectedOrgCode = "sunrise-01"
        )
        assertFalse(removedCheck.canConfirmTransfer)
        assertNotNull(removedCheck.errorMessage)

        // 3. Wrong or blank org code blocks confirmation
        val wrongCodeCheck = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
            actor = owner,
            target = activeTeacher,
            typedCode = "sunrise-02",
            expectedOrgCode = "sunrise-01"
        )
        assertFalse(wrongCodeCheck.canConfirmTransfer)
        assertFalse(wrongCodeCheck.codeMatches)
        assertNotNull(wrongCodeCheck.errorMessage)

        // 4. Exact org code (case-insensitive & trimmed) enables confirmation
        val validCheck = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
            actor = owner,
            target = activeTeacher,
            typedCode = "  SUNRISE-01 ",
            expectedOrgCode = "sunrise-01"
        )
        assertTrue(validCheck.isOwner)
        assertTrue(validCheck.targetValid)
        assertTrue(validCheck.codeMatches)
        assertTrue(validCheck.canConfirmTransfer)
        assertNull(validCheck.errorMessage)
    }

    @Test
    fun transferOwnershipAndApproveDialogs_renderCleanlyAcrossWidthsFontScalesAndThemes() {
        val targetMember = CloudMember(
            id = "u_teacher_1",
            uid = "u_teacher_1",
            name = "Meera Nair",
            email = "meera@school.org",
            role = OrgRole.TEACHER.name,
            status = "active"
        )
        val sampleRequest = CloudJoinRequest(
            id = "jr_1",
            uid = "u_applicant",
            name = "अनिल कुमार",
            email = "anil@school.org",
            phone = "9876543210",
            message = "Mathematics teacher for Class 8"
        )
        val sampleSavedRoles = listOf(
            CloudSavedRole(
                id = "sr_accountant",
                name = "Senior Accountant",
                permissions = RolePresetOption.FEE_CLERK.defaultPermissions().toFirestoreMap()
            )
        )

        var showApproveSheet by mutableStateOf(false)
        var activeWidth by mutableStateOf(320.dp)
        var activeFontScale by mutableStateOf(1.0f)
        var darkTheme by mutableStateOf(false)
        var confirmedCode by mutableStateOf<String?>(null)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeFontScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(darkTheme = darkTheme, liquidGlass = true) {
                    Box(modifier = Modifier.width(activeWidth).fillMaxSize()) {
                        if (!showApproveSheet) {
                            TransferOwnershipDialog(
                                orgName = "Sunrise Public School",
                                orgCode = "sunrise-01",
                                targetMember = targetMember,
                                onConfirmTransfer = { confirmedCode = it },
                                onDismiss = {}
                            )
                        } else {
                            MemberAccessAndApprovalDialog(
                                title = "Approve Join Request",
                                subtitle = "Assign role and permissions for ${sampleRequest.name}",
                                joinRequest = sampleRequest,
                                existingMember = null,
                                availableSchools = listOf("sch_1" to "Main Campus", "sch_2" to "City Wing"),
                                savedRoles = sampleSavedRoles,
                                actorIsOwner = true,
                                actorIsAdmin = true,
                                confirmLabel = "Approve Member",
                                onConfirm = {},
                                onDismiss = {}
                            )
                        }
                    }
                }
            }
        }

        // Verify TransferOwnershipDialog across 320/360/411dp, 1.0/1.3/1.5 font scales, light & dark
        val widths = listOf(320.dp, 360.dp, 411.dp)
        val scales = listOf(1.0f, 1.3f, 1.5f)
        for (w in widths) {
            for (sc in scales) {
                activeWidth = w
                activeFontScale = sc
                darkTheme = (w == 360.dp)
                composeRule.waitForIdle()
                assertNoOneLetterPerLine(label = "TransferDialog_${w}_${sc}")
            }
        }

        // Verify TransferOwnershipDialog interaction: confirm button disabled until exact school code typed
        composeRule.onNodeWithTag("transfer_ownership_summary_new_owner").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_ownership_summary_former_owner").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_ownership_confirm_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("transfer_ownership_code_input").performTextInput("SUNRISE-01")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transfer_ownership_confirm_button").assertIsEnabled()
        composeRule.onNodeWithTag("transfer_ownership_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals("SUNRISE-01", confirmedCode)

        // Switch to Approve dialog and verify role presets (Teacher, Office Staff, Fee Clerk, Other + saved roles, NO Admin)
        showApproveSheet = true
        for (w in widths) {
            for (sc in scales) {
                activeWidth = w
                activeFontScale = sc
                darkTheme = (sc == 1.3f)
                composeRule.waitForIdle()
                assertNoOneLetterPerLine(label = "ApproveDialog_${w}_${sc}")
            }
        }

        composeRule.onNodeWithTag("role_preset_TEACHER").assertIsDisplayed()
        composeRule.onNodeWithTag("role_preset_OFFICE_STAFF").assertIsDisplayed()
        composeRule.onNodeWithTag("role_preset_FEE_CLERK").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("role_preset_OTHER").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("saved_role_chip_sr_accountant").assertExists()
        assertTrue(
            "role_preset_ADMIN must not exist in approve dialog",
            composeRule.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "role_preset_ADMIN"),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )
    }

    private fun assertNoOneLetterPerLine(label: String) {
        val allNodes = composeRule.onAllNodes(SemanticsMatcher("all") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
        for (node in allNodes) {
            val textList = node.config.getOrNull(SemanticsProperties.Text)
            val fullText = textList?.joinToString("") { it.text }?.trim().orEmpty()
            if (fullText.length >= 4 && fullText.any { it.isLetter() }) {
                val layoutResults = mutableListOf<TextLayoutResult>()
                val getLayout = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
                if (getLayout != null) {
                    getLayout.invoke(layoutResults)
                    val layout = layoutResults.firstOrNull()
                    if (layout != null && layout.lineCount >= 3) {
                        var singleCharLines = 0
                        for (lineIdx in 0 until layout.lineCount) {
                            val start = layout.getLineStart(lineIdx)
                            val end = layout.getLineEnd(lineIdx, visibleEnd = true)
                            val lineStr = fullText.substring(
                                start.coerceIn(0, fullText.length),
                                end.coerceIn(0, fullText.length)
                            ).trim()
                            if (lineStr.length == 1 && lineStr[0].isLetter()) {
                                singleCharLines++
                            }
                        }
                        assertFalse(
                            "$label: Text '$fullText' squeezed to 1 letter per line ($singleCharLines lines)",
                            singleCharLines >= 2
                        )
                    }
                }
            }
        }
    }
}
