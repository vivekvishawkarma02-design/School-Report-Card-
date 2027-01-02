package com.example

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DayOfWeekCode
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.IndianErp2026ModulesEngine
import com.example.domain.LeaveStatus
import com.example.domain.LocalArchive3YrEngine
import com.example.domain.PaymentMode
import com.example.domain.RealDataErpAdapters
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.SubstitutionRecord
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealDataErpAdaptersTest {

    @Test
    fun `buildLocalArchiveRecords maps students receipts attendance marks and flags 4yr old receipt`() {
        val now = 1_800_000_000_000L
        val fourYearsAgo = now - (4L * 365L * 86_400_000L)
        val stu = StudentEntity(
            id = 1L, schoolId = 1L, session = "2026-27", admNo = "A01", name = "Asha",
            fatherName = "F", motherName = "M", dob = "", mobile = "", address = "",
            className = "8", section = "A", rollNo = 1
        )
        val oldReceipt = FeeReceiptRecord(
            id = "r1", schoolId = "s1", session = "2022-23", receiptNumber = "RC-01",
            deviceNodeCode = "A1", sequenceNo = 1, receiptDateIso = "2022-12-01",
            studentId = "doc_1", studentName = "Asha", studentAdmNo = "A01", fatherName = "F",
            className = "4", section = "A", rollNo = 1, lineItems = emptyList(),
            totalBeforeConcession = 1500, concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT, netPayableAmount = 1500,
            amountPaid = 1000, balanceDueOnReceipt = 500, paymentMode = PaymentMode.CASH,
            receivedByUid = "u1", receivedByName = "Owner", issuedAtMs = fourYearsAgo
        )
        val sheet = StudentAttendanceSheet(
            id = "att1", schoolId = "s1", session = "2026-27", className = "8", section = "A",
            date = "2026-12-28", entries = mapOf("doc_1" to StudentAttendanceEntry(status = StudentAttendanceStatus.PRESENT))
        ).withRecomputedCounts()
        val mark = MarkEntity(studentId = 1L, subjectName = "Math", componentKey = "UT1", rawValue = "22")

        val records = RealDataErpAdapters.buildLocalArchiveRecords(
            students = listOf(stu), feeReceipts = listOf(oldReceipt),
            attendanceSheets = listOf(sheet), marks = listOf(mark),
            gatePasses = emptyList(), nowMs = now
        )
        assertEquals(4, records.size)
        val retention = LocalArchive3YrEngine.evaluateRetention(records, now)
        assertEquals(1, retention.expiredArchiveRequiredCount)
        assertTrue(retention.ownerActionRequired)
    }

    @Test
    fun `buildTeacherAvailabilitySlots excludes absent and busy teachers and picks least loaded`() {
        val t1 = TeacherProfile(id = "t1", name = "Priya", subjects = listOf("Math"))
        val t2 = TeacherProfile(id = "t2", name = "Kiran", subjects = listOf("Math"))
        val t3 = TeacherProfile(id = "t3", name = "Neha", subjects = listOf("Math"))
        val leave = TeacherLeaveRecord(id = "l1", teacherId = "t2", teacherName = "Kiran", startDate = "2026-12-28", endDate = "2026-12-28", status = LeaveStatus.APPROVED)
        val busy = TimetableCell(id = "c1", schoolId = "s1", session = "2026-27", className = "8", section = "A", day = DayOfWeekCode.MON, slotId = "P1", subjectName = "Math", teacherId = "t3")
        val sub = SubstitutionRecord(id = "sub1", date = "2026-12-28", substituteTeacherId = "t1")

        val slots = RealDataErpAdapters.buildTeacherAvailabilitySlots(
            teachers = listOf(t1, t2, t3), leaves = listOf(leave),
            substitutions = listOf(sub), timetableCells = listOf(busy),
            isoDate = "2026-12-28", slotId = "P1"
        )
        val picked = IndianErp2026ModulesEngine.recommendProxyTeacher("Math", slots)
        assertEquals("Priya", picked?.teacherName)
    }

    @Test
    fun `buildAiFeeDueQueue ignores cancelled and zero-balance receipts`() {
        fun rcpt(id: String, stuId: String, due: Int, status: FeeReceiptStatus, ms: Long) = FeeReceiptRecord(
            id = id, schoolId = "s1", session = "2026-27", receiptNumber = "RC-$id",
            deviceNodeCode = "A1", sequenceNo = 1, receiptDateIso = "2026-12-20",
            studentId = stuId, studentName = "Stu $stuId", studentAdmNo = "A$stuId", fatherName = "F",
            className = "5", section = "A", rollNo = 1, lineItems = emptyList(),
            totalBeforeConcession = 2000, concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT, netPayableAmount = 2000,
            amountPaid = 2000 - due, balanceDueOnReceipt = due, paymentMode = PaymentMode.CASH,
            status = status, receivedByUid = "u1", receivedByName = "Owner", issuedAtMs = ms
        )
        val queue = RealDataErpAdapters.buildAiFeeDueQueue(
            listOf(
                rcpt("older", "s1", 250, FeeReceiptStatus.ISSUED, 50L),
                rcpt("1", "s1", 0, FeeReceiptStatus.ISSUED, 100L),
                rcpt("2", "s2", 1200, FeeReceiptStatus.CANCELLED, 200L),
                rcpt("3", "s3", 800, FeeReceiptStatus.ISSUED, 300L)
            )
        )
        assertEquals(1, queue.size)
        assertEquals("s3", queue.first().studentId)
        assertEquals(800, queue.first().balanceDueInr)
    }
}
