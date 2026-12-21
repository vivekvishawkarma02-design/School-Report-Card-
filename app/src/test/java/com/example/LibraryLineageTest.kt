package com.example

import com.example.data.StudentEntity
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryEngine
import com.example.domain.LibraryCopyRecord
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibrarySettingsRecord
import com.example.domain.PromotionDecision
import com.example.domain.PromotionRecord
import com.example.domain.ResultStatus
import com.example.domain.StudentLineageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLineageTest {

    private val schoolId = "sch_1"

    private fun promoEdge(
        oldId: String,
        newId: String,
        school: String = schoolId,
        decision: PromotionDecision = PromotionDecision.PROMOTED
    ) = PromotionRecord(
        id = "p_${oldId}_$newId",
        schoolId = school,
        transitionId = "tr_1",
        fromSession = "2024-25",
        toSession = "2025-26",
        oldStudentDocId = oldId,
        newStudentDocId = newId,
        admNo = "A1",
        studentName = "Student",
        fatherName = "Father",
        mobile = "9999999999",
        fromClassName = "4",
        fromSection = "A",
        fromRollNo = 1,
        toClassName = "5",
        toSection = "A",
        toRollNo = 1,
        annualPercent = 75.0,
        annualResultStatus = ResultStatus.PASS,
        decision = decision,
        isAlumni = false
    )

    @Test
    fun lineageResolver_followsChainCyclesAndIsolatesSchools() {
        val promotions = listOf(
            promoEdge("stu_2023", "stu_2024"),
            promoEdge("stu_2024", "stu_2025"),
            promoEdge("stu_2025", "stu_2023"), // artificial cycle must terminate
            promoEdge("stu_2025", "stu_other_school", school = "sch_2"),
            promoEdge("stu_2025", "stu_left", decision = PromotionDecision.LEFT)
        )
        val lineage = StudentLineageHelper.resolveLineageIds(schoolId, "stu_2025", promotions)
        assertEquals(setOf("stu_2025", "stu_2024", "stu_2023"), lineage)
        assertFalse("stu_other_school" in lineage)
        assertFalse("stu_left" in lineage)
    }

    @Test
    fun clearanceAndIssueLimit_seeOldLoansWithoutDuplicatingLoans() {
        val promotions = listOf(promoEdge("stu_old", "stu_new"))
        val lineage = StudentLineageHelper.resolveLineageIds(schoolId, "stu_new", promotions)
        val oldOpenLoan = LibraryLoanRecord(
            id = "loan_1",
            schoolId = schoolId,
            bookId = "book_1",
            bookTitle = "Science Class 4",
            accessionNumber = "ACC-001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_old",
            status = LibraryLoanStatus.ISSUED,
            issueDateIso = "2025-01-10",
            dueDateIso = "2025-01-24"
        )
        val oldFineLoan = LibraryLoanRecord(
            id = "loan_2",
            schoolId = schoolId,
            bookId = "book_2",
            bookTitle = "Math Class 4",
            accessionNumber = "ACC-002",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_old",
            status = LibraryLoanStatus.RETURNED,
            fineStatus = LibraryFineStatus.PENDING,
            fineDuePaise = 2500L
        )
        val clearance = LibraryPolicyEngine.computeStudentClearanceForLineage(
            studentDocIds = lineage,
            loans = listOf(oldOpenLoan, oldFineLoan),
            primaryStudentDocId = "stu_new"
        )
        assertEquals("stu_new", clearance.studentDocId)
        assertEquals(1, clearance.heldLoans.size)
        assertEquals(2500L, clearance.totalPendingFinePaise)

        // validateIssue respects old session open loans when lineageBorrowerIds supplied
        val book = LibraryBookRecord(
            id = "book_3",
            schoolId = schoolId,
            title = "Hindi Reader",
            copies = listOf(LibraryCopyRecord(accessionNumber = "ACC-003", status = LibraryCopyStatus.AVAILABLE))
        )
        val check = LibraryPolicyEngine.validateIssue(
            book = book,
            accessionNumber = "ACC-003",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_new",
            studentStatus = "ACTIVE",
            existingSchoolLoans = listOf(oldOpenLoan),
            settings = LibrarySettingsRecord(schoolId = schoolId, studentMaxBooks = 1),
            lineageBorrowerIds = lineage
        )
        assertFalse(check.allowed)
    }

    @Test
    fun childSummaryEngine_surfacesOldSessionLibraryLoanViaLineage() {
        val student = StudentEntity(
            id = 10L,
            schoolId = 1L,
            session = "2025-26",
            admNo = "A1",
            name = "Aarav",
            fatherName = "Raj",
            motherName = "Sita",
            dob = "2015-01-01",
            mobile = "9800000000",
            address = "City",
            className = "5",
            section = "A",
            rollNo = 1
        )
        val oldLoan = LibraryLoanRecord(
            id = "loan_old",
            schoolId = schoolId,
            bookId = "book_1",
            bookTitle = "Old Book",
            accessionNumber = "ACC-99",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_old",
            status = LibraryLoanStatus.ISSUED,
            issueDateIso = "2025-01-01",
            dueDateIso = "2025-01-15",
            fineStatus = LibraryFineStatus.PENDING,
            fineDuePaise = 1000L
        )
        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = schoolId,
                school = null,
                studentDocId = "stu_new",
                student = student,
                session = "2025-26",
                todayIso = "2025-02-01",
                nowMs = 1_738_368_000_000L,
                libraryLoans = listOf(oldLoan),
                lineageStudentDocIds = setOf("stu_old", "stu_new")
            )
        )
        val libMap = built.payload["library"] as? Map<*, *>
        assertNotNull(libMap)
        assertEquals(1, libMap?.get("openCount"))
        assertEquals(1000L, libMap?.get("pendingFinePaise"))
        assertTrue((libMap?.get("openLoans") as? List<*>)?.size == 1)
    }
}
