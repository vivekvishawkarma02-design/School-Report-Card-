package com.example

import com.example.data.StudentEntity
import com.example.data.cloud.PromotionContinuityFlagPolicy
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.AccessLevel
import com.example.domain.ChildParentLinkState
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentInviteSlipPlanResult
import com.example.domain.ParentInviteSlipPlanner
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParentLinkCodeRecord
import com.example.domain.StudentLifecycle
import com.example.ui.runParentInviteSlipBatch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ParentInviteSlipPlannerTest {

    // 2026-12-22 20:00 UTC => 2026-12-23 01:30 IST (tests IST date rollover!)
    private val nowMs = Instant.parse("2026-12-22T20:00:00Z").toEpochMilli()

    private val ownerProfile = MemberAccessProfile(
        uid = "owner_uid",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    private val unauthorizedTeacherProfile = MemberAccessProfile(
        uid = "teacher_uid",
        role = OrgRole.TEACHER,
        status = MemberStatus.ACTIVE,
        allSchools = false,
        allowedSchoolIds = listOf("sch_1"),
        permissions = MemberPermissions.presetFor(OrgRole.TEACHER).copy(
            students = AccessLevel.VIEW,
            studentRegister = AccessLevel.VIEW,
            settings = AccessLevel.NONE
        )
    )

    private fun makeStudent(id: Long, name: String, className: String = "5", section: String = "A", session: String = "2026-2027") =
        StudentEntity(
            id = id,
            schoolId = 1L,
            session = session,
            admNo = "ADM-$id",
            name = name,
            fatherName = "Father $id",
            motherName = "Mother $id",
            dob = "2016-01-01",
            mobile = "9999900001",
            address = "Line 1",
            className = className,
            section = section,
            rollNo = id.toInt(),
            status = StudentLifecycle.STATUS_ACTIVE
        )

    private fun makeCode(
        code: String,
        childKey: String,
        expiresAtMs: Long = nowMs + ParentLinkCodeEngine.LINK_CODE_TTL_MS,
        usesLeft: Int = 4,
        maxUses: Int = 4,
        revoked: Boolean = false
    ) = ParentLinkCodeRecord(
        code = code,
        orgId = "org_1",
        schoolId = "sch_1",
        childKey = childKey,
        expiresAtMs = expiresAtMs,
        usesLeft = usesLeft,
        maxUses = maxUses,
        revoked = revoked,
        createdBy = "owner_uid",
        createdAtMs = nowMs
    )

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    @Test
    fun flagPolicy_defaultsToFalse_withRenamedKey() {
        assertEquals("promotion_invite_slips_enabled", PromotionContinuityFlagPolicy.KEY_INVITE_SLIPS_ENABLED)
        assertEquals(false, PromotionContinuityFlagPolicy.DEFAULT_INVITE_SLIPS_ENABLED)
        assertEquals(false, PromotionContinuityFlagPolicy.defaultsMap()["promotion_invite_slips_enabled"])
        assertFalse(PromotionContinuityFlags.isInviteSlipsEnabled())
    }

    @Test
    fun buildPlan_flagOff_returnsFlagDisabled() {
        val res = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = false,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-2027",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = listOf(makeStudent(1L, "आरव")),
            studentDocIdByLongId = mapOf(1L to "stu_1"),
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = "ab123456",
            schoolDisplayName = "Sample School",
            schoolAddress = "Main Road",
            nowMs = nowMs
        )
        assertTrue(res is ParentInviteSlipPlanResult.FlagDisabled)
    }

    @Test
    fun buildPlan_unauthorizedTeacher_returnsDenied_andDirectBatchCallRefuses() = runTest {
        val deniedPlan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = unauthorizedTeacherProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-2027",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = listOf(makeStudent(1L, "आरव")),
            studentDocIdByLongId = mapOf(1L to "stu_1"),
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = "ab123456",
            schoolDisplayName = "Sample School",
            schoolAddress = "Main Road",
            nowMs = nowMs
        )
        assertTrue(deniedPlan is ParentInviteSlipPlanResult.Denied)

        val ownerPlan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-2027",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = listOf(makeStudent(1L, "आरव")),
            studentDocIdByLongId = mapOf(1L to "stu_1"),
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = "ab123456",
            schoolDisplayName = "Sample School",
            schoolAddress = "Main Road",
            nowMs = nowMs
        )
        assertTrue(ownerPlan is ParentInviteSlipPlanResult.Ready)

        var createCalls = 0
        val refused = runParentInviteSlipBatch(
            featureEnabled = true,
            accessProfile = unauthorizedTeacherProfile,
            schoolDocId = "sch_1",
            plan = ownerPlan,
            schoolDisplayName = "Sample School",
            schoolAddress = "Main Road",
            schoolCodeDisplay = "AB123456",
            createNewCode = { _, _, _ ->
                createCalls++
                Result.success(makeCode("ABCD2345", "stu_1"))
            }
        )
        assertTrue(refused.isFailure)
        assertTrue(refused.exceptionOrNull() is SecurityException)
        assertEquals(0, createCalls)

        val refusedFlagOff = runParentInviteSlipBatch(
            featureEnabled = false,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            plan = ownerPlan,
            schoolDisplayName = "Sample School",
            schoolAddress = "Main Road",
            schoolCodeDisplay = "AB123456",
            createNewCode = { _, _, _ ->
                createCalls++
                Result.success(makeCode("ABCD2345", "stu_1"))
            }
        )
        assertTrue(refusedFlagOff.isFailure)
        assertEquals("INVITE_SLIPS_FLAG_OFF", refusedFlagOff.exceptionOrNull()?.message)
        assertEquals(0, createCalls)
    }

    @Test
    fun buildPlan_detectsUnlinked_reusesOnlyValidCode_skipsLinkedAndExpired() {
        val students = listOf(
            makeStudent(1L, "Linked Child"),
            makeStudent(2L, "Missing Summary"),
            makeStudent(3L, "Empty Guardians Reusable Code"),
            makeStudent(4L, "Empty Guardians Expired Code"),
            makeStudent(5L, "Empty Guardians Revoked Code"),
            makeStudent(6L, "Empty Guardians Used Up Code"),
            makeStudent(7L, "Old Session Child", session = "2025-2026")
        )
        val docIds = students.associate { it.id to "stu_${it.id}" }
        val linkStates = mapOf(
            "stu_1" to ChildParentLinkState(childKey = "stu_1", summaryExists = true, guardianUids = listOf("g1")),
            "stu_2" to ChildParentLinkState(childKey = "stu_2", summaryExists = false, guardianUids = emptyList()),
            "stu_3" to ChildParentLinkState(
                childKey = "stu_3",
                summaryExists = true,
                guardianUids = emptyList(),
                activeCodes = listOf(makeCode("WXYZ6789", "stu_3", usesLeft = 2, maxUses = 4))
            ),
            "stu_4" to ChildParentLinkState(
                childKey = "stu_4",
                summaryExists = true,
                guardianUids = emptyList(),
                activeCodes = listOf(makeCode("EXPR2345", "stu_4", expiresAtMs = nowMs - 1000L))
            ),
            "stu_5" to ChildParentLinkState(
                childKey = "stu_5",
                summaryExists = true,
                guardianUids = emptyList(),
                activeCodes = listOf(makeCode("REVK2345", "stu_5", revoked = true))
            ),
            "stu_6" to ChildParentLinkState(
                childKey = "stu_6",
                summaryExists = true,
                guardianUids = emptyList(),
                activeCodes = listOf(makeCode("ZERO2345", "stu_6", usesLeft = 0))
            )
        )

        val res = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-2027",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = students,
            studentDocIdByLongId = docIds,
            certificates = emptyList(),
            childLinkStatesByKey = linkStates,
            orgCode = "k1234567",
            schoolDisplayName = "Demo Public School",
            schoolAddress = "Station Road",
            nowMs = nowMs
        ) as ParentInviteSlipPlanResult.Ready

        assertEquals(6, res.totalActiveStudentsInSelection)
        assertEquals(1, res.alreadyLinkedCount)
        assertEquals(5, res.totalUnlinkedCount)
        assertEquals(1, res.reuseCount)
        assertEquals(4, res.newCodeCount)
        assertEquals("K1234567", res.schoolCodeDisplay)
        assertFalse(res.legacyLongSchoolCodeWarning)
        val reusable = res.candidatesToProcess.first { it.childKey == "stu_3" }.existingUsableCode
        assertNotNull(reusable)
        assertEquals("WXYZ6789", reusable?.code)
    }

    @Test
    fun batching_60StudentsAnd1600Students_respectsCapOf200() = runTest {
        val sixty = (1L..60L).map { makeStudent(it, "Student $it") }
        val sixtyPlan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-2027",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = sixty,
            studentDocIdByLongId = sixty.associate { it.id to "stu_${it.id}" },
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = "samplelegacyschool001orgcode",
            schoolDisplayName = "Demo Public School",
            schoolAddress = "Station Road",
            nowMs = nowMs
        ) as ParentInviteSlipPlanResult.Ready
        assertEquals(60, sixtyPlan.candidatesToProcess.size)
        assertEquals(0, sixtyPlan.deferredOverCapCount)
        assertEquals("samplelegacyschool001orgcode", sixtyPlan.schoolCodeDisplay)
        assertTrue(sixtyPlan.legacyLongSchoolCodeWarning)

        val large = (1L..1600L).map { makeStudent(it, "Student $it") }
        val largePlan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-2027",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = large,
            studentDocIdByLongId = large.associate { it.id to "stu_${it.id}" },
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = "ab123456",
            schoolDisplayName = "Demo Public School",
            schoolAddress = "Station Road",
            nowMs = nowMs
        ) as ParentInviteSlipPlanResult.Ready
        assertEquals(1600, largePlan.totalUnlinkedCount)
        assertEquals(200, largePlan.candidatesToProcess.size)
        assertEquals(1400, largePlan.deferredOverCapCount)

        val batchRes = runParentInviteSlipBatch(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            plan = sixtyPlan,
            schoolDisplayName = "Demo Public School",
            schoolAddress = "Station Road",
            schoolCodeDisplay = sixtyPlan.schoolCodeDisplay,
            createNewCode = { student, key, maxUses ->
                assertEquals(ParentLinkCodeEngine.MAX_USES_PER_CODE, maxUses)
                if (student.id == 5L) {
                    Result.failure(IllegalStateException("Network timeout"))
                } else {
                    Result.success(makeCode("ABCD2345", key, maxUses = maxUses, usesLeft = maxUses))
                }
            }
        ).getOrThrow()
        assertEquals(59, batchRes.first.size)
        assertEquals(59, batchRes.second.newlyIssuedCount)
        assertEquals(0, batchRes.second.reusedCount)
        assertEquals(1, batchRes.second.failures.size)
        assertEquals("Student 5", batchRes.second.failures.single().childName)
    }

    @Test
    fun formatting_codeGroupingAndIstExpiryMath() {
        assertEquals("ABCD 2345", ParentInviteSlipPlanner.formatChildCode4x4("abcd2345"))
        assertEquals("ABCD 2345", ParentInviteSlipPlanner.formatChildCode4x4("org_1~abcd2345"))
        assertEquals("WXYZ 67", ParentInviteSlipPlanner.formatChildCode4x4("wxyz67"))

        val expiryMs = nowMs + ParentLinkCodeEngine.LINK_CODE_TTL_MS
        val expectedIst = Instant.ofEpochMilli(expiryMs)
            .atZone(ZoneId.of("Asia/Kolkata"))
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
        // 2026-12-22T20:00Z + 7 days = 2026-12-29T20:00Z = 2026-12-30 IST!
        assertEquals("30 Dec 2026", expectedIst)
        assertEquals(expectedIst, ParentInviteSlipPlanner.formatExpiryDateIst(expiryMs))
        assertEquals(4, ParentInviteSlipPlanner.DEFAULT_MAX_USES_PER_SLIP)
    }
}
