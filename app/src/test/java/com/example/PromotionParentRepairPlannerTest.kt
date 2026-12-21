package com.example

import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.data.cloud.PromotionParentRepairRepository
import com.example.domain.ExistingChildSummarySnapshot
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.PromotionDecision
import com.example.domain.PromotionParentRepairPlanner
import com.example.domain.PromotionRecord
import com.example.domain.RepairApplyRowResult
import com.example.domain.RepairPairDisposition
import com.example.domain.ResultStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromotionParentRepairPlannerTest {

    private val orgId = "org_1"
    private val schoolId = "sch_1"
    private val nowMs = 1_775_000_000_000L

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    private fun promo(
        oldId: String,
        newId: String,
        name: String = "Child $oldId",
        decision: PromotionDecision = PromotionDecision.PROMOTED
    ) = PromotionRecord(
        id = "prom_${oldId}_$newId",
        schoolId = schoolId,
        transitionId = "tr_1",
        fromSession = "2025-26",
        toSession = "2026-27",
        oldStudentDocId = oldId,
        newStudentDocId = newId,
        admNo = "A-$oldId",
        studentName = name,
        fatherName = "Father $oldId",
        mobile = "9800000000",
        fromClassName = "5",
        fromSection = "A",
        fromRollNo = 1,
        toClassName = "6",
        toSection = "B",
        toRollNo = 12,
        annualPercent = 82.0,
        annualResultStatus = ResultStatus.PASS,
        decision = decision,
        isAlumni = false
    )

    @Test
    fun dryRun_classifiesReadyAmbiguousNoEvidenceAndNonCarryStrictly() {
        val promotions = listOf(
            promo("old_ok", "new_ok", name = "SecretNameAarav"),
            promo("old_amb", "new_amb_1"),
            promo("old_amb", "new_amb_2"),
            promo("old_left", "new_left", decision = PromotionDecision.LEFT)
        )
        val summaries = mapOf(
            "old_ok" to ExistingChildSummarySnapshot(
                childKey = "old_ok",
                orgId = orgId,
                schoolId = schoolId,
                guardianUids = listOf("g1", "g2")
            ),
            "old_amb" to ExistingChildSummarySnapshot(
                childKey = "old_amb",
                orgId = orgId,
                schoolId = schoolId,
                guardianUids = listOf("g3")
            )
        )

        val plan = PromotionParentRepairPlanner.buildRepairPlan(
            orgId = orgId,
            schoolId = schoolId,
            schoolDisplayName = "Demo School",
            promotionRecords = promotions,
            existingSummariesByChildKey = summaries,
            knownTransitionCreatedIds = setOf("new_ok", "new_orphan_no_evidence"),
            nowMs = nowMs
        )

        assertEquals(1, plan.readyToRepairItems.size)
        assertEquals(2, plan.stuckParentsCount)
        assertEquals(2, plan.ambiguousCount)
        assertEquals(1, plan.noEvidenceCount)
        assertTrue(plan.items.any { it.newChildKey == "new_orphan_no_evidence" && it.disposition == RepairPairDisposition.NO_EVIDENCE_MANUAL_REVIEW })
        assertTrue(plan.items.any { it.oldChildKey == "old_left" && it.disposition == RepairPairDisposition.SKIP_NON_CARRY })

        val ready = plan.readyToRepairItems.single()
        assertEquals(listOf("g1", "g2"), ready.newSummaryPayload["guardianUids"])
        assertEquals("old_ok", ready.newSummaryPayload["promotedFromChildKey"])
        assertEquals(emptyList<String>(), ready.oldDetachUpdate["guardianUids"])
        assertEquals("new_ok", ready.oldDetachUpdate["promotedToChildKey"])
        assertNotNull(ready.undoEntry)

        // PII-free log summary MUST NOT contain student names or guardian UIDs
        val safeLog = plan.toSafeLogSummary()
        assertFalse(safeLog.contains("SecretNameAarav"))
        assertFalse(safeLog.contains("g1"))
        assertFalse(safeLog.contains("g2"))
    }

    @Test
    fun truncatesMoreThan4DistinctGuardianUids_andFlagsIt() {
        val plan = PromotionParentRepairPlanner.buildRepairPlan(
            orgId = orgId,
            schoolId = schoolId,
            schoolDisplayName = "Demo School",
            promotionRecords = listOf(promo("old_5", "new_5")),
            existingSummariesByChildKey = mapOf(
                "old_5" to ExistingChildSummarySnapshot(
                    childKey = "old_5",
                    orgId = orgId,
                    schoolId = schoolId,
                    guardianUids = listOf("g1", "g2", "g3", "g4", "g5", "g2")
                )
            ),
            nowMs = nowMs
        )
        val item = plan.readyToRepairItems.single()
        assertTrue(item.guardianUidsTruncated)
        assertEquals(1, item.droppedGuardianCount)
        assertEquals(listOf("g1", "g2", "g3", "g4"), item.carriedGuardianUids)
        assertEquals(1, plan.truncatedGuardianPairsCount)
    }

    @Test
    fun capsApplyRunAt200Pairs() {
        val promotions = (1..250).map { promo("old_$it", "new_$it") }
        val summaries = (1..250).associate {
            "old_$it" to ExistingChildSummarySnapshot("old_$it", orgId, schoolId, guardianUids = listOf("g_$it"))
        }
        val plan = PromotionParentRepairPlanner.buildRepairPlan(
            orgId = orgId,
            schoolId = schoolId,
            schoolDisplayName = "Demo School",
            promotionRecords = promotions,
            existingSummariesByChildKey = summaries,
            nowMs = nowMs
        )
        assertEquals(200, plan.readyToRepairItems.size)
        assertEquals(50, plan.capExceededCount)
    }

    @Test
    fun safeRunLogSummary_excludesNames() {
        val log = PromotionParentRepairPlanner.buildSafeRunLogSummary(
            listOf(
                RepairApplyRowResult("old_1", "new_1", "PrivateChildName", true, guardianUidsTruncated = true),
                RepairApplyRowResult("old_2", "new_2", "AnotherPrivateName", false, errorCode = "PermissionDenied")
            )
        )
        assertFalse(log.contains("PrivateChildName"))
        assertFalse(log.contains("AnotherPrivateName"))
        assertTrue(log.contains("ok=1"))
        assertTrue(log.contains("failed=1"))
        assertTrue(log.contains("truncated=1"))
    }

    @Test
    fun repository_rejectsNonOwnerWithSecurityException() = runBlocking {
        PromotionContinuityFlags.setForTest(
            PromotionContinuityFlagValues(v2Enabled = true, carryParentLinksEnabled = true)
        )
        val nonOwner = MemberAccessProfile(
            uid = "u_teacher",
            role = OrgRole.OFFICE_OPERATOR,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = listOf(schoolId),
            permissions = MemberPermissions()
        )
        val repo = PromotionParentRepairRepository()
        val dryRes = repo.dryRun(orgId, schoolId, "Demo", nonOwner)
        assertTrue(dryRes.isFailure)
        assertTrue(dryRes.exceptionOrNull() is SecurityException)
    }

    @Test
    fun repository_returnsEmptyWhenFlagOffForOwner() = runBlocking {
        PromotionContinuityFlags.resetForTest()
        val owner = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions()
        )
        val repo = PromotionParentRepairRepository()
        val dryRes = repo.dryRun(orgId, schoolId, "Demo", owner)
        assertTrue(dryRes.isSuccess)
        assertEquals(0, dryRes.getOrThrow().totalEvidencePairs)
    }
}
