package com.example

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import com.example.domain.AttendanceRiskRow
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.PaymentMode
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportRouteSummary
import com.example.domain.TransportSchoolSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuiteErpInsightsEngineTest {

    private fun student(id: Long, name: String, cls: String = "10", sec: String = "A") = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-27",
        admNo = "ADM$id",
        name = name,
        fatherName = "Parent $id",
        motherName = "Mother $id",
        dob = "2012-01-01",
        mobile = "9876543210",
        address = "Campus Road",
        className = cls,
        section = sec,
        rollNo = id.toInt(),
    )

    @Test
    fun attendanceRisksClassifyCriticalAndWatchlistAccurately() {
        val students = listOf(student(1, "Aarav"), student(2, "Diya"), student(3, "Kabir"))
        val docMap = mapOf(1L to "s1", 2L to "s2", 3L to "s3")
        val sheets = (1..5).map { d ->
            StudentAttendanceSheet(
                id = "sheet_$d",
                schoolId = "sch1",
                session = "2026-27",
                className = "10",
                section = "A",
                date = "2026-12-0$d",
                entries = mapOf(
                    "s1" to StudentAttendanceEntry(if (d <= 2) StudentAttendanceStatus.PRESENT else StudentAttendanceStatus.ABSENT), // 40%
                    "s2" to StudentAttendanceEntry(if (d <= 4) StudentAttendanceStatus.PRESENT else StudentAttendanceStatus.ABSENT), // 80%
                    "s3" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT), // 100%
                ),
            )
        }

        val risks = SuiteErpInsightsEngine.computeAttendanceRisks(students, docMap, sheets, "sch1", "2026-27")
        assertEquals(2, risks.size)
        assertEquals("Aarav", risks[0].studentName)
        assertEquals(AttendanceRiskRow.RiskSeverity.CRITICAL, risks[0].severity)
        assertEquals("Diya", risks[1].studentName)
        assertEquals(AttendanceRiskRow.RiskSeverity.WATCHLIST, risks[1].severity)
    }

    @Test
    fun feeReminderAndPtmNoticeIncludeRequiredDetails() {
        val reminder = SuiteErpInsightsEngine.buildFeeReminderMessage(
            schoolName = "Sunrise Academy",
            studentName = "Riya",
            classLabel = "9-B",
            dueRupees = 2400,
            dueMonths = listOf("Nov", "Dec"),
            upiId = "sunrise@upi",
            isHindi = false,
        )
        assertTrue(reminder.contains("Sunrise Academy"))
        assertTrue(reminder.contains("₹2400"))
        assertTrue(reminder.contains("sunrise@upi"))

        val ptm = SuiteErpInsightsEngine.buildPtmScheduleNotice(
            schoolName = "Sunrise Academy",
            dateIso = "2026-12-30",
            startHour24 = 9,
            startMinute = 0,
            slotMinutes = 15,
            slotsCount = 4,
            venueOrBatch = "Room 101",
            isHindi = false,
        )
        assertTrue(ptm.contains("Slot 1: 09:00 – 09:15"))
        assertTrue(ptm.contains("Slot 4: 09:45 – 10:00"))
    }

    @Test
    fun campusGatePassCodeIsDeterministicAndMatchesDate() {
        val c1 = SuiteErpInsightsEngine.buildCampusGatePassCode("adm101", "2026-12-27")
        val c2 = SuiteErpInsightsEngine.buildCampusGatePassCode("ADM101", "2026-12-27")
        val c3 = SuiteErpInsightsEngine.buildCampusGatePassCode("ADM101", "2026-12-28")
        assertTrue(c1.startsWith("GP-") && c1.length == 7)
        assertEquals(c1, c2)
        assertNotEquals(c1, c3)
    }

    @Test
    fun quickTestSeriesSnapshotFindsWeakestSubjectAndToppers() {
        val students = listOf(student(1, "Asha"), student(2, "Rohan"))
        val marks = listOf(
            MarkEntity(1, "Maths", "UT1", "90"),
            MarkEntity(1, "Physics", "UT1", "50"),
            MarkEntity(2, "Maths", "UT1", "80"),
            MarkEntity(2, "Physics", "UT1", "40"),
        )
        val snap = SuiteErpInsightsEngine.computeQuickTestSeriesSnapshot(students, marks)
        assertEquals(2, snap.totalStudentsScored)
        assertEquals("Physics", snap.weakestSubject?.subjectName)
        assertEquals("Asha", snap.toppers.first().studentName)
    }

    @Test
    fun suiteHealthSummaryComputesBoundedPercentagesSafely() {
        val zero = SuiteErpInsightsEngine.computeSuiteHealthSummary(0, 0, 0, 0)
        assertEquals(100, zero.collectionRatePct)
        assertEquals(100, zero.healthyAttendancePct)
        assertEquals(0, zero.marksCoveragePct)

        val real = SuiteErpInsightsEngine.computeSuiteHealthSummary(
            totalStudents = 10,
            studentsWithDuesCount = 3,
            attendanceRiskCount = 2,
            scoredStudentsCount = 8,
        )
        assertEquals(70, real.collectionRatePct)
        assertEquals(80, real.healthyAttendancePct)
        assertEquals(80, real.marksCoveragePct)
    }

    @Test
    fun correlateGrievanceThreadsMatchesRefWithoutFalsePositiveAcrossSameTag() {
        val req1 = SuiteCommunityPost(
            id = "p1",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Leave Request",
            authorName = "Aarav Parent",
            authorRole = "Parent",
            message = "[Leave Request] [Ref:AB12CD] Fever leave 2 days.",
            createdAtMs = 1000L,
        )
        val req2 = SuiteCommunityPost(
            id = "p2",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Leave Request",
            authorName = "Kabir Parent",
            authorRole = "Parent",
            message = "[Leave Request] [Ref:ZZ9988] Family function travel.",
            createdAtMs = 2000L,
        )
        val replyTo1 = SuiteCommunityPost(
            id = "r1",
            channel = SuiteCommunityChannel.PARENT_DESK,
            groupTag = "Leave Request",
            authorName = "Principal (Office)",
            authorRole = "Office",
            message = "[Approved] [Ref:AB12CD] Granted.",
            createdAtMs = 3000L,
        )
        val map = SuiteErpInsightsEngine.correlateGrievanceThreads(listOf(req1, req2, replyTo1))
        assertEquals(1, map["p1"]?.size ?: 0)
        assertTrue(map["p2"].isNullOrEmpty())
    }

    @Test
    fun scoreBandsAndPaymentProofsAndFleetHealthComputeAccurately() {
        val students = listOf(student(1, "Aarav"), student(2, "Diya"), student(3, "Riya"))
        val marks = listOf(
            MarkEntity(1, "Maths", "UT1", "92"),
            MarkEntity(2, "Maths", "UT1", "68"),
            MarkEntity(3, "Maths", "UT1", "34"),
        )
        val bands = SuiteErpInsightsEngine.computeScoreBandDistribution(students, marks)
        assertEquals(4, bands.size)
        assertEquals(1, bands[0].count) // 80%+
        assertEquals(1, bands[1].count) // 60-79%
        assertEquals(0, bands[2].count) // 40-59%
        assertEquals(1, bands[3].count) // <40%

        val auditLog = CashBookAuditLogRecord(
            id = "pay_UTR9911",
            schoolId = "sch1",
            action = "UPI_INTENT",
            targetId = "s1",
            dateIso = "2026-12-28",
            amount = 2500,
            reason = "Fee Intent",
            summary = "UPI transfer for Aarav",
            actorUid = "uid_parent",
            actorName = "Aarav Parent",
            clientCreatedAtMs = 5000L,
        )
        val receipt = FeeReceiptRecord(
            id = "rcpt_1",
            schoolId = "sch1",
            session = "2026-27",
            receiptNumber = "RCP-101",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            receiptDateIso = "2026-12-28",
            studentId = "s2",
            studentName = "Diya",
            studentAdmNo = "ADM2",
            fatherName = "Parent 2",
            className = "10",
            section = "A",
            rollNo = 2,
            lineItems = emptyList(),
            totalBeforeConcession = 1000,
            concessionMode = com.example.domain.ConcessionMode.NONE,
            concessionScope = com.example.domain.ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 1000,
            amountPaid = 1000,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            paymentNote = "Verified offline",
            receivedByUid = "u1",
            receivedByName = "Clerk",
            issuedAtMs = 6000L,
        )
        val proofs = SuiteErpInsightsEngine.matchPaymentIntentsToStudents(
            students = students,
            studentDocIdByLongId = mapOf(1L to "s1", 2L to "s2"),
            auditLogs = listOf(auditLog),
            posts = emptyList(),
            receipts = listOf(receipt),
        )
        assertEquals(1, proofs.size)
        assertEquals("UTR9911", proofs[0].refId)
        assertEquals("Aarav", proofs[0].studentName)
        assertFalse(proofs[0].verifiedInLedger)

        val fleet = SuiteErpInsightsEngine.computeFleetHealthSummary(
            TransportSchoolSummary(
                routeSummaries = listOf(
                    TransportRouteSummary(
                        route = TransportRouteRecord(id = "r1", schoolId = "sch1", routeName = "North", seatCapacity = 40, active = true),
                        assignedStudents = listOf(student(1, "Aarav")),
                        seatsUsed = 30,
                        seatsRemaining = 10,
                        isOverCapacity = false,
                        expectedMonthlyIncomeRs = 15000,
                    ),
                ),
                unassignedTransportStudents = listOf(student(2, "Diya")),
                totalTransportStudents = 31,
                totalSeatsUsed = 30,
                totalCapacity = 40,
                totalExpectedMonthlyIncomeRs = 15000,
            ),
        )
        assertEquals(1, fleet.activeRoutes)
        assertEquals(75, fleet.occupancyPercent)
        assertEquals(1, fleet.unassignedCount)
    }
}
