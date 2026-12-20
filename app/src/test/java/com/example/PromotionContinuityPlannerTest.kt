package com.example

import com.example.data.cloud.PromotionContinuityFlagPolicy
import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.ChildSummaryContract
import com.example.domain.ContinuityDisposition
import com.example.domain.ExistingChildSummarySnapshot
import com.example.domain.PromotionContinuityInputRow
import com.example.domain.PromotionContinuityPlanner
import com.example.domain.PromotionDecision
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TASK D6-1 — Unit tests for Option D (Phase 1) Session Promotion Continuity:
 * flags default OFF, carry-forward, DETAINED / LEFT / PASSED_OUT, late-promoted,
 * section/roll change, idempotency, batch chunking for 2,000 students, undo, and PII allow-list.
 */
class PromotionContinuityPlannerTest {

    private val nowMs = 1_796_800_000_000L
    private val orgId = "org_1"
    private val schoolId = "sch_1"

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    private fun oldSummary(
        childKey: String,
        guardians: List<String>,
        rootId: String = "",
        promotedTo: String = "",
        school: String = schoolId,
        org: String = orgId
    ): ExistingChildSummarySnapshot = ExistingChildSummarySnapshot(
        childKey = childKey,
        orgId = org,
        schoolId = school,
        studentRootId = rootId,
        promotedToChildKey = promotedTo,
        guardianUids = guardians,
        rawPayload = mapOf(
            "schoolDisplayName" to "Sunrise School",
            "childName" to "Student $childKey",
            "className" to "4",
            "mobile" to "9999999999", // sensitive key must NEVER be copied
            "fatherName" to "Sensitive Father"
        )
    )

    @Test
    fun remoteConfigFlags_defaultBothFalse_andCarryRequiresBothOn() {
        PromotionContinuityFlags.resetForTest()
        val defaults = PromotionContinuityFlagPolicy.defaultsMap()
        assertEquals(false, defaults[PromotionContinuityFlagPolicy.KEY_V2_ENABLED])
        assertEquals(false, defaults[PromotionContinuityFlagPolicy.KEY_CARRY_PARENT_LINKS_ENABLED])
        assertFalse(PromotionContinuityFlags.isV2Enabled())
        assertFalse(PromotionContinuityFlags.isCarryParentLinksActive())

        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(v2Enabled = false, carryParentLinksEnabled = true))
        assertFalse(PromotionContinuityFlags.isCarryParentLinksActive())

        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(v2Enabled = true, carryParentLinksEnabled = false))
        assertFalse(PromotionContinuityFlags.isCarryParentLinksActive())

        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(v2Enabled = true, carryParentLinksEnabled = true))
        assertTrue(PromotionContinuityFlags.isCarryParentLinksActive())
    }

    @Test
    fun carryPlan_carriesPromotedGraceAndDetained_evenWithSectionAndRollChange_noPiiLeak() {
        val rows = listOf(
            PromotionContinuityInputRow("stu_p1", "stu_p2", PromotionDecision.PROMOTED, "5", "C", 19),
            PromotionContinuityInputRow("stu_g1", "stu_g2", PromotionDecision.PROMOTED_BY_GRACE, "5", "B", 8),
            PromotionContinuityInputRow("stu_d1", "stu_d2", PromotionDecision.DETAINED, "4", "B", 22)
        )
        val existing = mapOf(
            "stu_p1" to oldSummary("stu_p1", listOf("uid_1", "uid_2"), rootId = "sroot_existing"),
            "stu_g1" to oldSummary("stu_g1", listOf("uid_3")),
            "stu_d1" to oldSummary("stu_d1", listOf("uid_4", "uid_4", "uid_5", "uid_6", "uid_7"))
        )

        val plan = PromotionContinuityPlanner.buildCarryPlan(orgId, schoolId, rows, existing, nowMs)
        assertEquals(3, plan.carryAndDetachItems.size)
        assertEquals(0, plan.skippedNonCarryCount)

        val promoted = plan.items.first { it.oldChildKey == "stu_p1" }
        assertEquals("sroot_existing", promoted.studentRootId)
        assertEquals("stu_p1", promoted.newSummaryPayload["promotedFromChildKey"])
        assertEquals("C", promoted.newSummaryPayload["section"])
        assertEquals(19L, promoted.newSummaryPayload["rollNo"])
        assertEquals(listOf("uid_1", "uid_2"), promoted.newSummaryPayload["guardianUids"])
        assertEquals(emptyList<String>(), promoted.oldDetachUpdate["guardianUids"])
        assertEquals("stu_p2", promoted.oldDetachUpdate["promotedToChildKey"])
        // Ensure immutable rootId is NOT re-written unnecessarily when already present
        assertFalse(promoted.oldDetachUpdate.containsKey("studentRootId"))
        // Ensure strict allow-list (zero PII leaked)
        assertTrue(promoted.newSummaryPayload.keys.all { it in ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS })
        assertFalse(promoted.newSummaryPayload.containsKey("mobile"))
        assertFalse(promoted.newSummaryPayload.containsKey("fatherName"))

        // Detained caps distinct UIDs at 4 and sets studentRootId for first time
        val detained = plan.items.first { it.oldChildKey == "stu_d1" }
        assertEquals(listOf("uid_4", "uid_5", "uid_6", "uid_7"), detained.carriedGuardianUids)
        assertTrue(detained.oldDetachUpdate.containsKey("studentRootId"))
    }

    @Test
    fun carryPlan_skipsLeftAndPassedOut_withoutTouchingOldLinks() {
        val rows = listOf(
            PromotionContinuityInputRow("stu_l1", "stu_l2", PromotionDecision.LEFT, "", "", 0),
            PromotionContinuityInputRow("stu_a1", "stu_a2", PromotionDecision.PASSED_OUT, "", "", 0)
        )
        val existing = mapOf(
            "stu_l1" to oldSummary("stu_l1", listOf("uid_left")),
            "stu_a1" to oldSummary("stu_a1", listOf("uid_alumni"))
        )
        val plan = PromotionContinuityPlanner.buildCarryPlan(orgId, schoolId, rows, existing, nowMs)
        assertEquals(2, plan.skippedNonCarryCount)
        assertTrue(plan.itemsNeedingNewWrite.isEmpty())
        assertTrue(plan.itemsNeedingOldDetach.isEmpty())
    }

    @Test
    fun carryPlan_handlesLatePromotionAndCrossSchoolRejection() {
        val rows = listOf(
            PromotionContinuityInputRow("stu_late_old", "stu_late_new", PromotionDecision.PROMOTED, "6", "A", 3),
            PromotionContinuityInputRow("stu_other_sch", "stu_other_new", PromotionDecision.PROMOTED, "6", "A", 4)
        )
        val existing = mapOf(
            "stu_late_old" to oldSummary("stu_late_old", listOf("uid_late")),
            "stu_other_sch" to oldSummary("stu_other_sch", listOf("uid_x"), school = "sch_OTHER")
        )
        val plan = PromotionContinuityPlanner.buildCarryPlan(orgId, schoolId, rows, existing, nowMs)
        assertEquals(1, plan.itemsNeedingNewWrite.size)
        assertEquals("stu_late_old", plan.itemsNeedingNewWrite.first().oldChildKey)
        assertEquals(1, plan.skippedNoGuardiansCount)
    }

    @Test
    fun carryPlan_isIdempotent_andResumesDetachOnlyAfterPartialFailure() {
        val rows = listOf(
            PromotionContinuityInputRow("stu_old", "stu_new", PromotionDecision.PROMOTED, "5", "A", 1)
        )
        // Case 1: Already carried AND detached
        val completedState = mapOf(
            "stu_old" to oldSummary("stu_old", emptyList(), rootId = "sroot_stu_old", promotedTo = "stu_new"),
            "stu_new" to ExistingChildSummarySnapshot(
                childKey = "stu_new", orgId = orgId, schoolId = schoolId,
                studentRootId = "sroot_stu_old", promotedFromChildKey = "stu_old",
                guardianUids = listOf("uid_1")
            )
        )
        val rerun = PromotionContinuityPlanner.buildCarryPlan(orgId, schoolId, rows, completedState, nowMs)
        assertEquals(1, rerun.skippedAlreadyCarriedCount)
        assertTrue(rerun.itemsNeedingNewWrite.isEmpty())
        assertTrue(rerun.itemsNeedingOldDetach.isEmpty())

        // Case 2: Phase 1 succeeded, Phase 2 crashed before detach
        val partialState = mapOf(
            "stu_old" to oldSummary("stu_old", listOf("uid_1"), rootId = "sroot_stu_old"),
            "stu_new" to ExistingChildSummarySnapshot(
                childKey = "stu_new", orgId = orgId, schoolId = schoolId,
                studentRootId = "sroot_stu_old", promotedFromChildKey = "stu_old",
                guardianUids = listOf("uid_1")
            )
        )
        val resumed = PromotionContinuityPlanner.buildCarryPlan(orgId, schoolId, rows, partialState, nowMs)
        assertEquals(1, resumed.detachOnlyItems.size)
        assertEquals(ContinuityDisposition.DETACH_ONLY, resumed.items.first().disposition)
        assertFalse(resumed.items.first().needsNewWrite)
        assertTrue(resumed.items.first().needsOldDetach)
    }

    @Test
    fun undoPlan_restoresOldFirst_thenClearsNew_andIsIdempotent() {
        val stateAfterCarry = mapOf(
            "stu_old" to oldSummary("stu_old", emptyList(), rootId = "sroot_stu_old", promotedTo = "stu_new"),
            "stu_new" to ExistingChildSummarySnapshot(
                childKey = "stu_new", orgId = orgId, schoolId = schoolId,
                studentRootId = "sroot_stu_old", promotedFromChildKey = "stu_old",
                guardianUids = listOf("uid_1", "uid_2")
            )
        )
        val undoPlan = PromotionContinuityPlanner.buildUndoPlan(
            orgId = orgId,
            schoolId = schoolId,
            pairs = listOf("stu_old" to "stu_new"),
            existingByChildKey = stateAfterCarry,
            nowMs = nowMs
        )
        assertEquals(1, undoPlan.itemsNeedingOldRestore.size)
        assertEquals(1, undoPlan.itemsNeedingNewClear.size)
        val item = undoPlan.items.first()
        assertEquals(listOf("uid_1", "uid_2"), item.restoreOldUpdate["guardianUids"])
        assertEquals("", item.restoreOldUpdate["promotedToChildKey"])
        assertEquals(emptyList<String>(), item.clearNewUpdate["guardianUids"])

        // Idempotent re-run after undo completed
        val stateAfterUndo = mapOf(
            "stu_old" to oldSummary("stu_old", listOf("uid_1", "uid_2"), rootId = "sroot_stu_old", promotedTo = ""),
            "stu_new" to ExistingChildSummarySnapshot(
                childKey = "stu_new", orgId = orgId, schoolId = schoolId,
                studentRootId = "sroot_stu_old", promotedFromChildKey = "stu_old",
                guardianUids = emptyList()
            )
        )
        val undoRerun = PromotionContinuityPlanner.buildUndoPlan(
            orgId, schoolId, listOf("stu_old" to "stu_new"), stateAfterUndo, nowMs
        )
        assertTrue(undoRerun.items.isEmpty())
    }

    @Test
    fun batchChunking_for2000Students_staysStrictlyUnderFirestore500OpLimit() {
        val rows = (1..2000).map { i ->
            PromotionContinuityInputRow("stu_old_$i", "stu_new_$i", PromotionDecision.PROMOTED, "6", "A", i)
        }
        val existing = (1..2000).associate { i ->
            "stu_old_$i" to oldSummary("stu_old_$i", listOf("uid_$i"))
        }
        val plan = PromotionContinuityPlanner.buildCarryPlan(orgId, schoolId, rows, existing, nowMs)
        assertEquals(2000, plan.itemsNeedingNewWrite.size)
        assertEquals(2000, plan.itemsNeedingOldDetach.size)
        val writeChunks = plan.chunkedNewWrites()
        val detachChunks = plan.chunkedOldDetaches()
        assertEquals(5, writeChunks.size)
        assertEquals(5, detachChunks.size)
        assertTrue(writeChunks.all { it.size <= PromotionContinuityPlanner.MAX_BATCH_OPS && it.size < 500 })
        assertTrue(detachChunks.all { it.size <= PromotionContinuityPlanner.MAX_BATCH_OPS && it.size < 500 })
    }
}
