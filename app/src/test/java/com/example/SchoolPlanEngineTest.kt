package com.example

import com.example.data.StudentEntity
import com.example.domain.BillingCycleOption
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.DebugSubscriptionSimulation
import com.example.domain.OrgPlanDocument
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.RemoteAdsConfig
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolPlanCatalog
import com.example.domain.SchoolPlanEngine
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolPlanEngineTest {

    private fun sampleStudent(
        id: Long,
        admNo: String = "ADM-$id",
        session: String = "2026-2027",
        status: String = "ACTIVE"
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = admNo,
        name = "Student $id",
        fatherName = "Parent $id",
        motherName = "Mother $id",
        dob = "2016-05-01",
        mobile = "9876543210",
        address = "Lucknow",
        className = "1",
        section = "A",
        rollNo = id.toInt(),
        status = status
    )

    @Test
    fun setCTierBoundariesAndPricesMatchSpecification() {
        assertEquals(SchoolPlanTier.AARAMBH, SchoolPlanCatalog.planForActiveCount(0))
        assertEquals(SchoolPlanTier.AARAMBH, SchoolPlanCatalog.planForActiveCount(200))
        assertEquals(SchoolPlanTier.VIKAS, SchoolPlanCatalog.planForActiveCount(201))
        assertEquals(SchoolPlanTier.VIKAS, SchoolPlanCatalog.planForActiveCount(300))
        assertEquals(SchoolPlanTier.UNNATI, SchoolPlanCatalog.planForActiveCount(301))
        assertEquals(SchoolPlanTier.UNNATI, SchoolPlanCatalog.planForActiveCount(500))
        assertEquals(SchoolPlanTier.SHIKHAR, SchoolPlanCatalog.planForActiveCount(501))
        assertEquals(SchoolPlanTier.SHIKHAR, SchoolPlanCatalog.planForActiveCount(1_000))
        assertEquals(SchoolPlanTier.ASEEM, SchoolPlanCatalog.planForActiveCount(1_001))
        assertEquals(SchoolPlanTier.ASEEM, SchoolPlanCatalog.planForActiveCount(2_999))
        assertEquals(SchoolPlanTier.ASEEM, SchoolPlanCatalog.planForActiveCount(3_000))
        assertEquals(SchoolPlanTier.ASEEM, SchoolPlanCatalog.planForActiveCount(3_001))

        assertEquals(0, SchoolPlanTier.AARAMBH.defaultMonthlyPriceRs)
        assertEquals(509, SchoolPlanTier.VIKAS.defaultMonthlyPriceRs)
        assertEquals(849, SchoolPlanTier.UNNATI.defaultMonthlyPriceRs)
        assertEquals(1_525, SchoolPlanTier.SHIKHAR.defaultMonthlyPriceRs)
        assertEquals(2_499, SchoolPlanTier.ASEEM.defaultMonthlyPriceRs)

        assertTrue(SchoolPlanTier.AARAMBH.hasAds)
        SchoolPlanTier.entries.filter { it != SchoolPlanTier.AARAMBH }.forEach { paidTier ->
            assertFalse("${paidTier.id} must be ad-free", paidTier.hasAds)
        }

        // Yearly = 10x monthly (2 months free)
        SchoolPlanTier.entries.forEach { tier ->
            assertEquals(tier.defaultMonthlyPriceRs * 10, tier.defaultYearlyPriceRs)
        }
    }

    @Test
    fun aseemNeverLeaks3000InUiStringsAndNoChhuttiWord() {
        SchoolPlanTier.entries.forEach { tier ->
            val labels = listOf(
                tier.nameHi,
                tier.nameEn,
                tier.rangeLabel(true),
                tier.rangeLabel(false),
                tier.compactCapLabel(true),
                tier.compactCapLabel(false),
                SchoolPlanCatalog.formatPriceRs(tier.defaultMonthlyPriceRs, true),
                SchoolPlanCatalog.formatPriceRs(tier.defaultMonthlyPriceRs, false),
                SchoolPlanCatalog.formatPriceRs(tier.defaultYearlyPriceRs, true),
                SchoolPlanCatalog.formatPriceRs(tier.defaultYearlyPriceRs, false)
            )
            labels.forEach { text ->
                assertFalse("Label leaked 3000: $text", text.contains("3000"))
                assertFalse("Label leaked 3,000: $text", text.contains("3,000"))
                assertFalse("Label used forbidden word: $text", text.contains("छुट्टी"))
            }
        }
        assertEquals("Unlimited children", SchoolPlanTier.ASEEM.rangeLabel(false))
        assertEquals("असीमित बच्चे", SchoolPlanTier.ASEEM.rangeLabel(true))
        assertEquals("Unlimited", SchoolPlanTier.ASEEM.compactCapLabel(false))
        assertEquals("असीमित", SchoolPlanTier.ASEEM.compactCapLabel(true))
    }

    @Test
    fun sevenDayTrialUnlocksPaidCapacityAndSuppressesAdsThenTransitionsToFree() {
        val createdAt = 1_700_000_000_000L
        val dayMs = SchoolPlanCatalog.DAY_MS

        // Day 3 of 7-day trial with 250 students -> TRIAL_7D unlocks capacity & ads off
        val trialSnapshot = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(
                planId = SchoolPlanTier.AARAMBH.id,
                state = SchoolPlanState.TRIAL_7D,
                trialEndsAtMs = createdAt + 7 * dayMs
            ),
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = createdAt,
            activeChildCount = 250,
            countedAtMs = createdAt + 3 * dayMs,
            nowMs = createdAt + 3 * dayMs
        )
        assertEquals(SchoolPlanState.TRIAL_7D, trialSnapshot.state)
        assertTrue(trialSnapshot.suppressesAllAds)
        assertTrue(trialSnapshot.isUnlimitedDisplay)
        assertFalse(trialSnapshot.isOverLimit)
        assertEquals(4, trialSnapshot.trialDaysRemaining)
        assertTrue(SchoolPlanEngine.checkCanAddNewStudents(trialSnapshot, 1).allowed)

        // Day 8 -> Trial expired -> Starter FREE applies (200 cap, over limit at 250, ads ON)
        val expiredTrialSnapshot = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(
                planId = SchoolPlanTier.AARAMBH.id,
                state = SchoolPlanState.TRIAL_7D,
                trialEndsAtMs = createdAt + 7 * dayMs
            ),
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = createdAt,
            activeChildCount = 250,
            countedAtMs = createdAt + 8 * dayMs,
            nowMs = createdAt + 8 * dayMs
        )
        assertEquals(SchoolPlanState.FREE, expiredTrialSnapshot.state)
        assertEquals(SchoolPlanTier.AARAMBH, expiredTrialSnapshot.currentPlan)
        assertFalse(expiredTrialSnapshot.suppressesAllAds)
        assertTrue(expiredTrialSnapshot.isOverLimit)
        assertFalse(SchoolPlanEngine.checkCanAddNewStudents(expiredTrialSnapshot, 1).allowed)
    }

    @Test
    fun approachingLimitAt90PercentAndOverLimitChecksForPaidAndFreePlans() {
        val baseTime = 1_700_000_000_000L
        val expiredTrialDoc = OrgPlanDocument(
            planId = SchoolPlanTier.AARAMBH.id,
            state = SchoolPlanState.FREE,
            trialEndsAtMs = baseTime - 1_000L
        )

        // 179/200 (< 90%) -> normal
        val below90 = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = expiredTrialDoc,
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = baseTime - 10 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 179,
            countedAtMs = baseTime,
            nowMs = baseTime
        )
        assertFalse(below90.isApproachingLimit)
        assertFalse(below90.isOverLimit)

        // 180/200 (== 90%) -> approaching limit
        val at90 = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = expiredTrialDoc,
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = baseTime - 10 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 180,
            countedAtMs = baseTime,
            nowMs = baseTime
        )
        assertTrue(at90.isApproachingLimit)
        assertFalse(at90.isOverLimit)
        assertTrue(at90.shouldShowHomeApproachingBanner)

        // 270/300 on VIKAS paid plan -> approaching
        val vikasDoc = OrgPlanDocument(
            planId = SchoolPlanTier.VIKAS.id,
            state = SchoolPlanState.ACTIVE_PAID,
            trialEndsAtMs = baseTime - 10 * SchoolPlanCatalog.DAY_MS,
            expiresAtMs = baseTime + 20 * SchoolPlanCatalog.DAY_MS
        )
        val vikasAt90 = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = vikasDoc,
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = baseTime - 30 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 270,
            countedAtMs = baseTime,
            nowMs = baseTime
        )
        assertEquals(SchoolPlanTier.VIKAS, vikasAt90.currentPlan)
        assertTrue(vikasAt90.isApproachingLimit)
        assertFalse(vikasAt90.isOverLimit)

        // ASEEM with 2,900/3,000 must NEVER show 3,000 or trigger approaching banner
        val aseemDoc = OrgPlanDocument(
            planId = SchoolPlanTier.ASEEM.id,
            state = SchoolPlanState.ACTIVE_PAID,
            trialEndsAtMs = baseTime - 10 * SchoolPlanCatalog.DAY_MS,
            expiresAtMs = baseTime + 20 * SchoolPlanCatalog.DAY_MS
        )
        val aseemSnap = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = aseemDoc,
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = baseTime - 30 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 2_900,
            countedAtMs = baseTime,
            nowMs = baseTime
        )
        assertTrue(aseemSnap.isUnlimitedDisplay)
        assertFalse(aseemSnap.isApproachingLimit)
        assertFalse(aseemSnap.isOverLimit)
        assertEquals("Unlimited", aseemSnap.chipLimitLabel(false))
    }

    @Test
    fun activePaidAndExpiredGraceSuppressAdsWhileExpiredReEnablesAds() {
        val now = 1_700_000_000_000L
        val graceStatus = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(
                planId = SchoolPlanTier.UNNATI.id,
                state = SchoolPlanState.EXPIRED_GRACE,
                trialEndsAtMs = now - 5 * SchoolPlanCatalog.DAY_MS
            ),
            orgSubscription = OrgSubscription(status = OrgSubscriptionStatus.GRACE, plan = "unnati_monthly"),
            orgCreatedAtMs = now - 40 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 350,
            countedAtMs = now,
            nowMs = now
        )
        assertEquals(SchoolPlanState.EXPIRED_GRACE, graceStatus.state)
        assertTrue(graceStatus.suppressesAllAds)

        val mergedGrace = SchoolPlanEngine.mergePlanWithOrgSubscriptionForAds(
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            planStatus = graceStatus,
            isDebugBuild = false,
            debugSimulation = DebugSubscriptionSimulation.FOLLOW_SERVER
        )
        assertTrue(mergedGrace.suppressesAllAds)

        val expiredStatus = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(
                planId = SchoolPlanTier.UNNATI.id,
                state = SchoolPlanState.EXPIRED,
                trialEndsAtMs = now - 5 * SchoolPlanCatalog.DAY_MS
            ),
            orgSubscription = OrgSubscription(status = OrgSubscriptionStatus.EXPIRED, plan = "unnati_monthly"),
            orgCreatedAtMs = now - 40 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 250,
            countedAtMs = now,
            nowMs = now
        )
        assertEquals(SchoolPlanState.EXPIRED, expiredStatus.state)
        assertEquals(SchoolPlanTier.AARAMBH, expiredStatus.currentPlan)
        assertFalse(expiredStatus.suppressesAllAds)
        assertTrue(expiredStatus.isOverLimit)

        // Remote Config overrides trial days & internal Aseem cap
        val customCfg = RemoteAdsConfig(planTrialDays = 14, aseemInternalCap = 4_500)
        assertEquals(14, SchoolPlanCatalog.effectiveTrialDays(customCfg))
        assertEquals(4_500, SchoolPlanCatalog.effectiveAseemCap(customCfg))
    }

    @Test
    fun canonicalActiveChildCounterExcludesLeftArchivedOtherSessionAndTcIssued() {
        val active1 = sampleStudent(1L, admNo = "A-01", session = "2026-2027", status = "ACTIVE")
        val active2 = sampleStudent(2L, admNo = "A-02", session = "2026-2027", status = "ACTIVE")
        val leftStu = sampleStudent(3L, admNo = "A-03", session = "2026-2027", status = "LEFT")
        val archivedStu = sampleStudent(4L, admNo = "A-04", session = "2026-2027", status = "ARCHIVED")
        val oldSession = sampleStudent(5L, admNo = "A-05", session = "2025-2026", status = "ACTIVE")
        val tcIssuedStu = sampleStudent(6L, admNo = "A-06", session = "2026-2027", status = "ACTIVE")
        val tcCancelledStu = sampleStudent(7L, admNo = "A-07", session = "2026-2027", status = "ACTIVE")

        val certs = listOf(
            SchoolCertificateRecord(
                id = "tc1",
                schoolId = "sch_1",
                session = "2026-2027",
                certificateType = CertificateType.TC,
                certificateNumber = "TC-2026-001",
                deviceNodeCode = "N1",
                sequenceNo = 1,
                issueDateIso = "2026-06-15",
                studentId = "doc_6",
                studentName = "Student 6",
                studentAdmNo = "A-06",
                fatherName = "Parent 6",
                motherName = "Mother 6",
                dob = "2016-05-01",
                className = "1",
                section = "A",
                rollNo = 6,
                status = CertificateStatus.ISSUED,
                issuedByUid = "u_owner",
                issuedByName = "Owner",
                issuedAtMs = 1_700_000_000_000L
            ),
            SchoolCertificateRecord(
                id = "tc2",
                schoolId = "sch_1",
                session = "2026-2027",
                certificateType = CertificateType.TC,
                certificateNumber = "TC-2026-002",
                deviceNodeCode = "N1",
                sequenceNo = 2,
                issueDateIso = "2026-06-16",
                studentId = "doc_7",
                studentName = "Student 7",
                studentAdmNo = "A-07",
                fatherName = "Parent 7",
                motherName = "Mother 7",
                dob = "2016-05-01",
                className = "1",
                section = "A",
                rollNo = 7,
                status = CertificateStatus.CANCELLED,
                issuedByUid = "u_owner",
                issuedByName = "Owner",
                issuedAtMs = 1_700_000_100_000L
            )
        )

        val count = SchoolPlanEngine.countActiveStudentsInSession(
            students = listOf(active1, active2, leftStu, archivedStu, oldSession, tcIssuedStu, tcCancelledStu),
            currentSession = "2026-2027",
            studentDocIdByLongId = mapOf(
                1L to "doc_1",
                2L to "doc_2",
                6L to "doc_6",
                7L to "doc_7"
            ),
            certificates = certs,
            schoolDocId = "sch_1"
        )
        // active1, active2, and tcCancelledStu (cancelled TC keeps child active) = 3
        assertEquals(3, count)
    }

    @Test
    fun bulkImportAllowsUpdatesEvenWhenOverLimitButBlocksExcessAdditions() {
        val now = 1_700_000_000_000L
        val overLimitSnap = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(
                planId = SchoolPlanTier.AARAMBH.id,
                state = SchoolPlanState.FREE,
                trialEndsAtMs = now - 10 * SchoolPlanCatalog.DAY_MS
            ),
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = now - 30 * SchoolPlanCatalog.DAY_MS,
            activeChildCount = 205,
            countedAtMs = now,
            nowMs = now
        )

        // Adding 4 new students when already at 205/200 -> 9 rows over limit (since 0 slots left? wait: 205 + 4 - 200 = 9)
        val blockedAdds = SchoolPlanEngine.evaluateBulkImportLimit(
            planStatus = overLimitSnap,
            addRowsCount = 4,
            updateRowsCount = 12
        )
        assertFalse(blockedAdds.allowed)
        assertEquals(9, blockedAdds.rowsOverLimit)
        assertEquals(SchoolPlanTier.VIKAS, blockedAdds.recommendedPlan)

        // Updating existing students ONLY (0 new additions) is ALWAYS allowed even when over limit!
        val updateOnly = SchoolPlanEngine.evaluateBulkImportLimit(
            planStatus = overLimitSnap,
            addRowsCount = 0,
            updateRowsCount = 12
        )
        assertTrue(updateOnly.allowed)
        assertEquals(0, updateOnly.rowsOverLimit)
    }

    @Test
    fun billingCycleEnumContainsMonthlyAndYearlyOnly() {
        assertEquals(listOf(BillingCycleOption.MONTHLY, BillingCycleOption.YEARLY), BillingCycleOption.entries)
    }
}
