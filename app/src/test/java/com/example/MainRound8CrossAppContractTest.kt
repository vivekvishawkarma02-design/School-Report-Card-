package com.example

import com.example.data.StudentEntity
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteErpInsightsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainRound8CrossAppContractTest {

    @Test
    fun parentFeeProofWithoutLeadingBracketMatchesStudentAndExtractsRefAndAmount() {
        val student = StudentEntity(
            id = 101L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM-101",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "2014-05-10",
            mobile = "9000000001",
            address = "Main Road",
            className = "8",
            section = "A",
            rollNo = 1
        )
        val proofPost = SuiteCommunityPost(
            id = "p_1700000010000",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Fee Proof",
            authorName = "Aarav Sharma Parent",
            authorRole = "Parent",
            message = "UPI payment proof for Aarav Sharma [Ref:TXN-2500-4321] ₹2500 UTR:432198765432",
            likesCount = 0,
            isCrossSchool = false,
            createdAtLabel = "Just now",
            createdAtMs = 1_700_000_010_000L
        )
        val matches = SuiteErpInsightsEngine.matchPaymentIntentsToStudents(
            students = listOf(student),
            studentDocIdByLongId = mapOf(101L to "stu_101"),
            auditLogs = emptyList(),
            posts = listOf(proofPost),
            receipts = emptyList()
        )
        assertEquals(1, matches.size)
        val m = matches.first()
        assertEquals("TXN-2500-4321", m.refId)
        assertEquals("ADM-101", m.studentId)
        assertEquals(2500, m.amountRupees)
        assertFalse(m.verifiedInLedger)
    }

    @Test
    fun correlateGrievanceThreadsMatchesRefCaseInsensitivelyWithBracketedQuickReply() {
        val incoming = SuiteCommunityPost(
            id = "p_12345678",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Leave Request",
            authorName = "Parent",
            authorRole = "Parent",
            message = "[Leave Request] [Ref:AbCdEf12] Sick leave for tomorrow.",
            likesCount = 0,
            isCrossSchool = false,
            createdAtLabel = "Today",
            createdAtMs = 1_700_000_001_000L
        )
        val reply = SuiteCommunityPost(
            id = "r_1",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Leave Request",
            authorName = "OWNER (Office)",
            authorRole = "Office",
            message = "[Noted by Office] [ref:abcdef12] Approved.",
            likesCount = 0,
            isCrossSchool = false,
            createdAtLabel = "Just now",
            createdAtMs = 1_700_000_002_000L
        )
        val threads = SuiteErpInsightsEngine.correlateGrievanceThreads(listOf(incoming, reply))
        assertTrue(threads.containsKey(incoming.id))
        assertEquals(1, threads[incoming.id]?.size)
        assertEquals(reply.id, threads[incoming.id]?.first()?.id)
    }
}
