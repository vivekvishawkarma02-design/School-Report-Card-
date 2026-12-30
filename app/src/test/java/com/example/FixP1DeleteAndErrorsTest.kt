package com.example

import com.example.data.cloud.OrgCloudRepository
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OfflineSyncEngine
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgRole
import com.example.domain.SyncStatus
import com.example.util.FirestoreOperationException
import com.example.util.OperationType
import com.example.util.SYNC_TECH_LINE_SEPARATOR
import com.example.util.buildSyncErrorDetails
import com.example.util.extractTechnicalErrorLine
import com.example.util.formatTaggedSyncError
import com.example.util.formatTechnicalErrorLine
import com.example.util.formatTechnicalLineLabel
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.friendlyFirestoreErrorTextOnly
import com.example.util.sanitizeFirestorePathForDisplay
import com.example.util.wrapFirestoreOperationError
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FIX-P1 Unit Tests:
 * - Delete Organisation guard messages (English & Hindi) and checklist evaluation
 * - Delete Organisation complete subcollection coverage (65 org + 5 school subcollections)
 * - Technical error line ("<collection path> / <operation>", no data) in Hindi & English
 * - SyncUiState tagged sync error splitting
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FixP1DeleteAndErrorsTest {

    private fun actor(role: OrgRole, status: MemberStatus = MemberStatus.ACTIVE): MemberAccessProfile =
        MemberAccessProfile(
            uid = "uid_${role.name.lowercase()}",
            role = role,
            status = status,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(role)
        )

    @Test
    fun canDeleteOrganisation_blocksNonOwnersInEnglishAndHindi() {
        val nonOwners = listOf(
            null,
            actor(OrgRole.fromRaw("ADMIN")),
            actor(OrgRole.OFFICE_OPERATOR),
            actor(OrgRole.TEACHER),
            actor(OrgRole.OTHER),
            actor(OrgRole.OWNER, status = MemberStatus.REMOVED)
        )
        for (member in nonOwners) {
            val en = OrgAccessEvaluator.canDeleteOrganisation(
                actor = member,
                typedCode = "SCHOOL1",
                expectedOrgCode = "SCHOOL1",
                backupExported = true,
                isHindi = false
            )
            val hi = OrgAccessEvaluator.canDeleteOrganisation(
                actor = member,
                typedCode = "SCHOOL1",
                expectedOrgCode = "SCHOOL1",
                backupExported = true,
                isHindi = true
            )
            assertNotNull("Expected English guard message for $member", en)
            assertTrue("Expected Owner mention in English guard: $en", en!!.contains("Owner"))
            assertNotNull("Expected Hindi guard message for $member", hi)
            assertTrue("Expected Owner mention in Hindi guard: $hi", hi!!.contains("Owner") || hi.contains("मालिक"))
        }
    }

    @Test
    fun canDeleteOrganisation_blocksWhenBackupMissingOrCodeMismatch_allowsOwnerWhenBothMet() {
        val owner = actor(OrgRole.OWNER)

        // 1. Backup missing
        val noBackupEn = OrgAccessEvaluator.canDeleteOrganisation(
            actor = owner,
            typedCode = "SUNRISE26",
            expectedOrgCode = "SUNRISE26",
            backupExported = false,
            isHindi = false
        )
        val noBackupHi = OrgAccessEvaluator.canDeleteOrganisation(
            actor = owner,
            typedCode = "SUNRISE26",
            expectedOrgCode = "SUNRISE26",
            backupExported = false,
            isHindi = true
        )
        assertNotNull(noBackupEn)
        assertTrue(noBackupEn!!.contains("backup", ignoreCase = true))
        assertNotNull(noBackupHi)
        assertTrue(noBackupHi!!.contains("बैकअप"))

        // 2. Backup saved, code mismatch
        val wrongCodeEn = OrgAccessEvaluator.canDeleteOrganisation(
            actor = owner,
            typedCode = "WRONG",
            expectedOrgCode = "SUNRISE26",
            backupExported = true,
            isHindi = false
        )
        val wrongCodeHi = OrgAccessEvaluator.canDeleteOrganisation(
            actor = owner,
            typedCode = "WRONG",
            expectedOrgCode = "SUNRISE26",
            backupExported = true,
            isHindi = true
        )
        assertNotNull(wrongCodeEn)
        assertTrue(wrongCodeEn!!.contains("SUNRISE26"))
        assertNotNull(wrongCodeHi)
        assertTrue(wrongCodeHi!!.contains("SUNRISE26"))

        // 3. Both met (including case-insensitive + trimmed whitespace)
        assertNull(
            OrgAccessEvaluator.canDeleteOrganisation(
                actor = owner,
                typedCode = "  sunrise26  ",
                expectedOrgCode = "SUNRISE26",
                backupExported = true,
                isHindi = false
            )
        )
        assertNull(
            OrgAccessEvaluator.canDeleteOrganisation(
                actor = owner,
                typedCode = "SUNRISE26",
                expectedOrgCode = "SUNRISE26",
                backupExported = true,
                isHindi = true
            )
        )
    }

    @Test
    fun evaluateDeleteOrganisationChecklist_ticksEachConditionAndDisablesConfirmUntilBothMet() {
        val owner = actor(OrgRole.OWNER)
        val admin = actor(OrgRole.fromRaw("ADMIN"))

        val neither = OrgAccessEvaluator.evaluateDeleteOrganisationChecklist(
            actor = owner,
            typedCode = "",
            expectedOrgCode = "SCH-42",
            backupExported = false
        )
        assertTrue(neither.isOwner)
        assertFalse(neither.backupSaved)
        assertFalse(neither.codeMatches)
        assertFalse(neither.canConfirm)
        assertNotNull(neither.guardMessage)

        val backupOnly = OrgAccessEvaluator.evaluateDeleteOrganisationChecklist(
            actor = owner,
            typedCode = "SCH-4",
            expectedOrgCode = "SCH-42",
            backupExported = true
        )
        assertTrue(backupOnly.backupSaved)
        assertFalse(backupOnly.codeMatches)
        assertFalse(backupOnly.canConfirm)
        assertNotNull(backupOnly.guardMessage)

        val codeOnly = OrgAccessEvaluator.evaluateDeleteOrganisationChecklist(
            actor = owner,
            typedCode = "sch-42",
            expectedOrgCode = "SCH-42",
            backupExported = false
        )
        assertFalse(codeOnly.backupSaved)
        assertTrue(codeOnly.codeMatches)
        assertFalse(codeOnly.canConfirm)
        assertNotNull(codeOnly.guardMessage)

        val nonOwnerEvenWithBoth = OrgAccessEvaluator.evaluateDeleteOrganisationChecklist(
            actor = admin,
            typedCode = "SCH-42",
            expectedOrgCode = "SCH-42",
            backupExported = true
        )
        assertFalse(nonOwnerEvenWithBoth.isOwner)
        assertFalse(nonOwnerEvenWithBoth.canConfirm)
        assertNotNull(nonOwnerEvenWithBoth.guardMessage)

        val ready = OrgAccessEvaluator.evaluateDeleteOrganisationChecklist(
            actor = owner,
            typedCode = "sch-42",
            expectedOrgCode = "SCH-42",
            backupExported = true
        )
        assertTrue(ready.isOwner)
        assertTrue(ready.backupSaved)
        assertTrue(ready.codeMatches)
        assertTrue(ready.canConfirm)
        assertNull(ready.guardMessage)
    }

    @Test
    fun deleteOrganisationSubcollectionLists_coverEveryCollectionIncludingJ1AndS1WithNoDuplicates() {
        val orgCols = OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS
        val schoolCols = OrgCloudRepository.SCHOOL_DELETE_SUBCOLLECTIONS

        assertEquals("ORG_DELETE_SUBCOLLECTIONS must have no duplicate names", orgCols.size, orgCols.toSet().size)
        assertEquals("SCHOOL_DELETE_SUBCOLLECTIONS must have no duplicate names", schoolCols.size, schoolCols.toSet().size)
        assertEquals(103, orgCols.size)
        assertEquals(5, schoolCols.size)

        // Verify newly added / critical collections are included
        val requiredOrgCols = listOf(
            "joinRequests", "inviteCodes", "savedRoles", "auditLog", "deletedUsers",
            "feePolicy", "childSummaries", "parentLinkCodes",
            "schoolSignatures", "schoolSignaturePrintConfigs",
            "marksheetRegisters", "marksheetCounters", "subscription",
            "busSummaries", "driverLinkCodes", "busViewers", "busLive", "busRoutes", "childBusStatus", "busTrips",
            "transportPlan", "transportPlanRequests",
            "privacyProfile", "consentRecords", "dataRequests", "retentionSettings", "incidentLog",
            "curriculumPlans", "curriculumTemplates", "curriculumSettings",
            "libraryBooks", "libraryLoans", "librarySettings",
            "classDiaryEntries", "classDiaryHistory", "schoolBirthdayConfigs", "birthdayWishes",
            "studentRemarks", "studentRemarkCategories", "parentMeetings",
            "studentAuthorizedPickups", "gatePasses", "visitorEntries",
            "schoolClassOrders", "sessionTransitions", "promotionRecords", "bulkImportLogs", "backupExportLogs",
            "studentInfo",
            "stockCategories", "stockItems", "stockSuppliers", "stockSettings", "stockTransfers",
            "documentTypes", "studentDocuments"
        )
        for (col in requiredOrgCols) {
            assertTrue("Missing org subcollection in delete list: $col", col in orgCols)
        }
        assertEquals(
            setOf("students", "marks", "markEditLogs", "coScholastic", "termInfo"),
            schoolCols.toSet()
        )
    }

    @Test
    fun technicalErrorLine_formatsSanitizedPathAndOperationWithoutDataInEnglishAndHindi() {
        assertEquals(
            "organisations/org_1/schoolSignatures/sig_1 / create",
            formatTechnicalErrorLine("/organisations/org_1//schoolSignatures/sig_1?secret=abc extra data", OperationType.CREATE)
        )
        assertEquals(
            "organisations/org_1/members/u1",
            sanitizeFirestorePathForDisplay("  /organisations/org_1/members/u1?foo=bar leaked_email@x.com ")
        )
        assertEquals(
            "Technical: organisations/org_1/members/u1 / update",
            formatTechnicalLineLabel("organisations/org_1/members/u1 / update", isHindi = false)
        )
        assertEquals(
            "तकनीकी: organisations/org_1/members/u1 / update",
            formatTechnicalLineLabel("organisations/org_1/members/u1 / update", isHindi = true)
        )

        val permErr = FirebaseFirestoreException(
            "PERMISSION_DENIED: Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val wrapped = wrapFirestoreOperationError(
            exception = permErr,
            operationType = OperationType.WRITE,
            path = "organisations/org_1/members/u_applicant"
        )
        assertTrue(wrapped is FirestoreOperationException)
        assertEquals(
            "organisations/org_1/members/u_applicant / write",
            extractTechnicalErrorLine(wrapped)
        )

        val msgEn = friendlyFirestoreErrorMessage(wrapped, "Approval failed", isHindi = false)
        assertTrue(msgEn.contains("You do not have permission"))
        assertTrue(msgEn.contains("Technical: organisations/org_1/members/u_applicant / write"))

        val msgHi = friendlyFirestoreErrorMessage(wrapped, "असफल", isHindi = true)
        assertTrue(msgHi.contains("इस काम की अनुमति नहीं है"))
        assertTrue(msgHi.contains("तकनीकी: organisations/org_1/members/u_applicant / write"))

        val textOnlyEn = friendlyFirestoreErrorTextOnly(wrapped, "Approval failed", isHindi = false)
        assertFalse(textOnlyEn.contains("organisations/org_1"))

        val details = buildSyncErrorDetails(wrapped, "Approval failed", isHindi = false)
        assertTrue(details.friendlyMessage.contains("permission"))
        assertEquals("organisations/org_1/members/u_applicant / write", details.technicalLine)
    }

    @Test
    fun offlineSyncEngine_splitsTaggedSyncErrorIntoFriendlyMessageAndTechnicalLine() {
        val permErr = FirebaseFirestoreException(
            "PERMISSION_DENIED",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val tagged = formatTaggedSyncError(
            exception = permErr,
            fallback = "Sync failed",
            operationType = OperationType.LIST,
            path = "organisations/org_1/schoolSignatures",
            isHindi = false
        )
        assertTrue(tagged.contains(SYNC_TECH_LINE_SEPARATOR))

        val uiState = OfflineSyncEngine.computeSyncUiState(
            isOnline = true,
            pendingCount = 0,
            syncErrorMessage = tagged,
            lastSyncedAtMs = 1234L
        )
        assertEquals(SyncStatus.ERROR, uiState.status)
        val errMsg = uiState.errorMessage
        assertNotNull(errMsg)
        assertFalse(errMsg!!.contains("__SYNC_TECH__"))
        assertFalse(errMsg.contains("schoolSignatures"))
        assertEquals("organisations/org_1/schoolSignatures / list", uiState.technicalErrorLine)
    }
}
