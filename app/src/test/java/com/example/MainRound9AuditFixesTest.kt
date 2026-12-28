package com.example

import com.example.data.StudentEntity
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.PaymentMode
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteErpInsightsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainRound9AuditFixesTest {

    @Test
    fun paymentProofDoesNotFalseMatchUnrelatedOlderReceiptForSameStudent() {
        val student = StudentEntity(
            id = 55L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM-55",
            name = "Priya Verma",
            fatherName = "Suresh Verma",
            motherName = "Kavita Verma",
            dob = "2015-03-11",
            mobile = "9000000055",
            address = "Station Road",
            className = "6",
            section = "B",
            rollNo = 4
        )
        val aprilReceipt = FeeReceiptRecord(
            id = "rcp_april",
            schoolId = "sch_1",
            session = "2026-27",
            receiptNumber = "RCP-0001",
            deviceNodeCode = "A1",
            sequenceNo = 1,
            receiptDateIso = "2026-04-05",
            studentId = "stu_55",
            studentName = "Priya Verma",
            studentAdmNo = "ADM-55",
            fatherName = "Suresh Verma",
            className = "6",
            section = "B",
            rollNo = 4,
            lineItems = emptyList(),
            totalBeforeConcession = 1000,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 1000,
            amountPaid = 1000,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            paymentNote = "April tuition cash",
            receivedByUid = "u1",
            receivedByName = "Clerk",
            issuedAtMs = 1_700_000_000_000L,
            status = FeeReceiptStatus.ISSUED
        )
        val newProof = SuiteCommunityPost(
            id = "p_new",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Fee Proof",
            authorName = "Priya Verma Parent",
            authorRole = "Parent",
            message = "UPI payment proof for Priya Verma [Ref:TXN-1500-9999] ₹1500 UTR:999988887777",
            likesCount = 0,
            isCrossSchool = false,
            createdAtLabel = "Just now",
            createdAtMs = 1_700_000_050_000L
        )
        val unmatched = SuiteErpInsightsEngine.matchPaymentIntentsToStudents(
            students = listOf(student),
            studentDocIdByLongId = mapOf(55L to "stu_55"),
            auditLogs = emptyList(),
            posts = listOf(newProof),
            receipts = listOf(aprilReceipt)
        )
        assertEquals(1, unmatched.size)
        assertFalse(unmatched.first().verifiedInLedger)

        val matched = SuiteErpInsightsEngine.matchPaymentIntentsToStudents(
            students = listOf(student),
            studentDocIdByLongId = mapOf(55L to "stu_55"),
            auditLogs = emptyList(),
            posts = listOf(newProof),
            receipts = listOf(aprilReceipt.copy(id = "rcp_may", receiptNumber = "RCP-0002", paymentNote = "Verified TXN-1500-9999"))
        )
        assertEquals(1, matched.size)
        assertTrue(matched.first().verifiedInLedger)
    }
}
