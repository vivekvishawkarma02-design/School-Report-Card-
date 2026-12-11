package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.AccessLevel
import com.example.domain.ErasureOperationKind
import com.example.domain.FeePolicyConfig
import com.example.domain.FeeRoundingMode
import com.example.domain.LibraryAccessionEngine
import com.example.domain.LibraryAccessEvaluator
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryChargeMode
import com.example.domain.LibraryCopyRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryCsvEngine
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.LibraryMoneyFormat
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibraryReturnCondition
import com.example.domain.LibrarySettingsRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.RetentionCategory
import com.example.domain.RolePresetOption
import com.example.domain.SchoolRetentionSettings
import com.example.domain.StudentDataCopyBuilder
import com.example.domain.StudentDataCopyInput
import com.example.domain.StudentErasureExecutor
import com.example.domain.StudentErasureInventory
import com.example.domain.StudentErasureOptions
import com.example.domain.StudentErasurePlanner
import com.example.domain.StudentErasureStore
import com.example.domain.StudentLifecycle
import com.example.domain.TeacherAccessScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * TASK M5 pure JVM unit & property tests:
 * - Conservative defaults (fines OFF by default), IST date math & injectable clock
 * - Pure integer Long PAISE fine calculations + FeePolicyConfig rounding parity (never negative)
 * - Accession uniqueness (never reused across archive/history) & duplicate detection (ISBN/title+author)
 * - Circulation rules (active vs LEFT/ARCHIVED students, borrower limits, renew limits, overdue toggle, returns for LEFT)
 * - Bulk CSV import (UTF-8 BOM, Hindi, quoted commas, CRLF, idempotent re-import, >50 copy batch split, row errors)
 * - CashBook fine head key/amount compatibility + TC/Leaving No-Dues clearance summary
 * - DPDP Data Copy Section 9 + Student Erasure (money-linked anonymised vs non-money deleted)
 * - Role matrix (Owner / Principal / Librarian / Fee Clerk / Teacher own-class scope / None / Cross-school)
 * - Randomized property test proving zero double-issue & zero negative fines across 250 trials
 */
class LibraryEngineTest {

    private fun sampleSettings(
        finesEnabled: Boolean = false,
        lateFinePerDayPaise: Long = 0L,
        graceDays: Int = 0,
        capPaise: Long = 0L,
        roundingMode: FeeRoundingMode = FeeRoundingMode.NEAREST
    ) = LibrarySettingsRecord(
        schoolId = "sch_1",
        accessionPrefix = "LIB-",
        nextAccessionNumber = 1,
        studentLoanDays = 7,
        staffLoanDays = 14,
        studentMaxBooks = 2,
        staffMaxBooks = 5,
        maxRenewals = 1,
        allowRenewWhenOverdue = false,
        finesEnabled = finesEnabled,
        lateFinePerDayPaise = lateFinePerDayPaise,
        fineGraceDays = graceDays,
        fineCapPerBookPaise = capPaise,
        roundingMode = roundingMode
    )

    private fun sampleBook(
        id: String = "lbook_sch_1_001",
        title: String = "Physics Concepts",
        author: String = "H. C. Verma",
        isbn: String = "978-8177091878",
        pricePaise: Long = 45_000L, // Rs 450
        copies: List<LibraryCopyRecord> = listOf(
            LibraryCopyRecord(accessionNumber = "LIB-0001", status = LibraryCopyStatus.AVAILABLE),
            LibraryCopyRecord(accessionNumber = "LIB-0002", status = LibraryCopyStatus.AVAILABLE)
        ),
        activeLocks: Map<String, String> = emptyMap(),
        archived: Boolean = false
    ) = LibraryBookRecord(
        id = id,
        schoolId = "sch_1",
        title = title,
        author = author,
        isbn = isbn,
        pricePaise = pricePaise,
        copies = copies,
        activeLoanByAccession = activeLocks,
        archived = archived
    )

    @Test
    fun conservativeDefaultsHaveFinesOffAndValidIstDates() {
        val def = LibrarySettingsRecord(schoolId = "sch_1")
        assertFalse(def.finesEnabled)
        assertEquals(0L, def.lateFinePerDayPaise)
        assertEquals(0, def.fineGraceDays)
        assertEquals(0L, def.fineCapPerBookPaise)
        assertEquals(7, def.studentLoanDays)
        assertEquals(14, def.staffLoanDays)
        assertEquals(2, def.studentMaxBooks)
        assertEquals(5, def.staffMaxBooks)
        assertEquals(1, def.maxRenewals)
        assertFalse(def.allowRenewWhenOverdue)

        // Injectable IST clock check: 2026-04-10T20:00:00Z = 2026-04-11T01:30:00+05:30 (IST next calendar day)
        val utcNightMs = 1775851200000L // 2026-04-10 20:00:00 UTC
        val istIso = LibraryDateEngine.todayIsoIst(utcNightMs)
        assertEquals("2026-04-11", istIso)
        assertEquals("2026-04-18", LibraryDateEngine.addDaysIso(istIso, 7))
        assertEquals(3, LibraryDateEngine.overdueDays("2026-04-18", "2026-04-21"))
        assertEquals(0, LibraryDateEngine.overdueDays("2026-04-18", "2026-04-15"))
    }

    @Test
    fun integerPaiseFinesRespectOffToggleGraceCapDamageLostAndFeePolicyRounding() {
        val loan = LibraryLoanRecord(
            id = "loan_1",
            schoolId = "sch_1",
            bookId = "b1",
            bookTitle = "Physics",
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_1",
            borrowerName = "Aarav",
            issueDateIso = "2026-04-01",
            dueDateIso = "2026-04-08",
            status = LibraryLoanStatus.ISSUED
        )

        // 1. Fines OFF by default -> zero even when 10 days late & LOST
        val offRes = LibraryPolicyEngine.calculateReturnFine(
            loan = loan,
            bookPricePaise = 50_000L,
            returnDateIso = "2026-04-18",
            returnCondition = LibraryReturnCondition.LOST,
            settings = sampleSettings(finesEnabled = false, lateFinePerDayPaise = 500L)
        )
        assertEquals(10, offRes.overdueDays)
        assertEquals(0L, offRes.finalRoundedPaise)

        // 2. Fines ON + 2-day grace + Rs 2.25/day + cap Rs 10 + FeeRoundingMode.NEAREST
        val sNearest = sampleSettings(
            finesEnabled = true,
            lateFinePerDayPaise = 225L, // Rs 2.25
            graceDays = 2,
            capPaise = 2_000L, // Rs 20
            roundingMode = FeeRoundingMode.NEAREST
        )
        // 5 days overdue - 2 grace = 3 billable days * 225 = 675 paise -> NEAREST whole rupee = 700 paise (Rs 7)
        val lateNearest = LibraryPolicyEngine.calculateReturnFine(
            loan = loan,
            bookPricePaise = 50_000L,
            returnDateIso = "2026-04-13",
            returnCondition = LibraryReturnCondition.GOOD,
            settings = sNearest
        )
        assertEquals(5, lateNearest.overdueDays)
        assertEquals(3, lateNearest.billableLateDays)
        assertEquals(675L, lateNearest.lateFineRawPaise)
        assertEquals(700L, lateNearest.finalRoundedPaise)
        assertEquals(FeePolicyConfig.roundPaiseToWholeRupeePaise(675L, FeeRoundingMode.NEAREST), lateNearest.finalRoundedPaise)

        // 3. FeeRoundingMode.DOWN (675 -> 600 paise)
        val lateDown = LibraryPolicyEngine.calculateReturnFine(
            loan = loan,
            bookPricePaise = 50_000L,
            returnDateIso = "2026-04-13",
            returnCondition = LibraryReturnCondition.GOOD,
            settings = sNearest.copy(roundingMode = FeeRoundingMode.DOWN)
        )
        assertEquals(600L, lateDown.finalRoundedPaise)

        // 4. Cap + DAMAGED 50% of Rs 301 = Rs 150.50 (15050 paise) + capped Rs 20 (2000) -> 17050 -> NEAREST = 17100 paise
        val capAndDmg = LibraryPolicyEngine.calculateReturnFine(
            loan = loan,
            bookPricePaise = 30_100L,
            returnDateIso = "2026-04-28", // 20d late -> 18*225 = 4050 -> capped at 2000
            returnCondition = LibraryReturnCondition.DAMAGED,
            settings = sNearest.copy(damagedChargeMode = LibraryChargeMode.PERCENT_OF_PRICE, damagedChargePercent = 50)
        )
        assertEquals(2_000L, capAndDmg.lateFineAfterCapPaise)
        assertEquals(15_050L, capAndDmg.conditionChargePaise)
        assertEquals(17_100L, capAndDmg.finalRoundedPaise)

        // 5. Fixed lost fine when book price is 0
        val fixedLost = LibraryPolicyEngine.calculateReturnFine(
            loan = loan,
            bookPricePaise = 0L,
            returnDateIso = "2026-04-08",
            returnCondition = LibraryReturnCondition.LOST,
            settings = sNearest.copy(lostChargeMode = LibraryChargeMode.FIXED_PAISE, lostFixedChargePaise = 25_000L)
        )
        assertEquals(25_000L, fixedLost.finalRoundedPaise)

        // Money formatter & parser round-trip without Double
        assertEquals(15050L, LibraryMoneyFormat.parseRupeesToPaise("150.50"))
        assertEquals("₹150.50", LibraryMoneyFormat.formatPaise(15050L))
        assertNull(LibraryMoneyFormat.parseRupeesToPaise("-10"))
    }

    @Test
    fun accessionUniquenessNeverReusedAndDuplicateWarningsWork() {
        val archivedBook = sampleBook(
            id = "b_old",
            copies = listOf(LibraryCopyRecord(accessionNumber = "LIB-0001", archived = true, status = LibraryCopyStatus.ARCHIVED))
        )
        val pastLoan = LibraryLoanRecord(
            id = "l_old",
            schoolId = "sch_1",
            bookId = "b_deleted",
            accessionNumber = "LIB-0002",
            status = LibraryLoanStatus.RETURNED
        )
        val used = LibraryAccessionEngine.collectAllUsedAccessions(listOf(archivedBook), listOf(pastLoan))
        assertTrue("LIB-0001" in used)
        assertTrue("LIB-0002" in used)

        val (generated, nextSeq) = LibraryAccessionEngine.generateUniqueAccessions(
            prefix = "LIB-",
            startNumber = 1,
            count = 2,
            usedNormalizedAccessions = used
        )
        assertEquals(listOf("LIB-0003", "LIB-0004"), generated)
        assertEquals(5, nextSeq)

        // Attempting to reuse LIB-0001 or LIB-0002 fails validation
        assertNotNull(LibraryAccessionEngine.validateAccessionList(listOf("lib-0001"), used))
        assertNotNull(LibraryAccessionEngine.validateAccessionList(listOf("LIB-0005", "lib-0005"), emptySet()))
        assertNull(LibraryAccessionEngine.validateAccessionList(listOf("LIB-0005", "LIB-0006"), used))

        // Duplicate warning detects ISBN match (ignoring hyphens) OR title+author match
        val existing = sampleBook(id = "b_math", title = "Ganit Class 8", author = "NCERT", isbn = "9788174508188")
        val byIsbn = LibraryAccessionEngine.findDuplicateWarnings(
            title = "Different Title",
            author = "Other",
            isbn = "978-81-7450-818-8",
            existingBooks = listOf(existing)
        )
        assertEquals(1, byIsbn.size)
        assertTrue(byIsbn.first().matchedByIsbn)

        val byTitleAuthor = LibraryAccessionEngine.findDuplicateWarnings(
            title = "  ganit   class 8 ",
            author = "ncert",
            isbn = "",
            existingBooks = listOf(existing)
        )
        assertEquals(1, byTitleAuthor.size)
        assertFalse(byTitleAuthor.first().matchedByIsbn)
    }

    @Test
    fun circulationBlocksLeftStudentsDoubleIssueAndRespectsLimitsAndRenewals() {
        val settings = sampleSettings()
        val book = sampleBook(
            copies = listOf(
                LibraryCopyRecord("LIB-0001", LibraryCopyStatus.AVAILABLE),
                LibraryCopyRecord("LIB-0002", LibraryCopyStatus.ISSUED, currentLoanId = "loan_open"),
                LibraryCopyRecord("LIB-0003", LibraryCopyStatus.AVAILABLE),
                LibraryCopyRecord("LIB-0004", LibraryCopyStatus.AVAILABLE)
            ),
            activeLocks = mapOf("LIB-0002" to "loan_open")
        )
        val existingLoans = listOf(
            LibraryLoanRecord(
                id = "loan_open",
                schoolId = "sch_1",
                bookId = book.id,
                bookTitle = book.title,
                accessionNumber = "LIB-0002",
                borrowerType = LibraryBorrowerType.STUDENT,
                borrowerId = "stu_1",
                borrowerName = "Aarav",
                issueDateIso = "2026-04-01",
                dueDateIso = "2026-04-08",
                status = LibraryLoanStatus.ISSUED
            ),
            LibraryLoanRecord(
                id = "loan_open_2",
                schoolId = "sch_1",
                bookId = "b2",
                bookTitle = "Chemistry",
                accessionNumber = "LIB-0010",
                borrowerType = LibraryBorrowerType.STUDENT,
                borrowerId = "stu_1",
                borrowerName = "Aarav",
                issueDateIso = "2026-04-02",
                dueDateIso = "2026-04-09",
                status = LibraryLoanStatus.ISSUED
            )
        )

        // 1. Double-issue blocked
        val doubleRes = LibraryPolicyEngine.validateIssue(
            book = book,
            accessionNumber = "lib-0002",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_other",
            studentStatus = StudentLifecycle.STATUS_ACTIVE,
            existingSchoolLoans = existingLoans,
            settings = settings
        )
        assertFalse(doubleRes.allowed)

        // 2. LEFT & ARCHIVED students blocked
        val leftRes = LibraryPolicyEngine.validateIssue(
            book = book,
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_left",
            studentStatus = StudentLifecycle.STATUS_LEFT,
            existingSchoolLoans = existingLoans,
            settings = settings
        )
        assertFalse(leftRes.allowed)

        val archRes = LibraryPolicyEngine.validateIssue(
            book = book,
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_arch",
            studentStatus = StudentLifecycle.STATUS_ARCHIVED,
            existingSchoolLoans = existingLoans,
            settings = settings
        )
        assertFalse(archRes.allowed)

        // 3. Student max-books cap (2/2) enforced
        val limitRes = LibraryPolicyEngine.validateIssue(
            book = book,
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_1",
            studentStatus = StudentLifecycle.STATUS_ACTIVE,
            existingSchoolLoans = existingLoans,
            settings = settings
        )
        assertFalse(limitRes.allowed)

        // 4. Active student with 0 books allowed; Staff allowed up to 5
        val okRes = LibraryPolicyEngine.validateIssue(
            book = book,
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_2",
            studentStatus = StudentLifecycle.STATUS_ACTIVE,
            existingSchoolLoans = existingLoans,
            settings = settings
        )
        assertTrue(okRes.allowed)

        // 5. Renew blocked when overdue unless toggle ON, and blocked at maxRenewals
        val openLoan = existingLoans.first()
        assertTrue(LibraryPolicyEngine.validateRenew(openLoan, "2026-04-07", settings).allowed)
        assertEquals("2026-04-15", LibraryPolicyEngine.computeRenewedDueDateIso(openLoan, "2026-04-07", settings))
        assertFalse(LibraryPolicyEngine.validateRenew(openLoan, "2026-04-10", settings).allowed)
        assertTrue(LibraryPolicyEngine.validateRenew(openLoan, "2026-04-10", settings.copy(allowRenewWhenOverdue = true)).allowed)
        assertFalse(LibraryPolicyEngine.validateRenew(openLoan.copy(renewCount = 1), "2026-04-07", settings).allowed)
    }

    @Test
    fun bulkCsvImportHandlesBomHindiQuotesCrlfIdempotentReimportOverflowSplitAndErrors() {
        val csv = "\uFEFFtitle,author,accession_number,copies,price_rupees,language,category\r\n" +
            "\"हिंदी व्याकरण, भाग १\",डॉ. हरदेव बाहरी,LIB-1001,,245.50,Hindi,Grammar\r\n" +
            "NCERT Science Class 8,NCERT,,65,120,English,Science\r\n" +
            ",Unknown Author,LIB-1999,,100,English,ErrorRow\r\n" +
            "Bad Price Book,Author X,LIB-1998,,-50,English,ErrorRow\r\n"

        val preview1 = LibraryCsvEngine.parseCatalogCsv(
            rawCsv = csv,
            schoolId = "sch_1",
            existingBooks = emptyList(),
            existingLoans = emptyList(),
            settings = sampleSettings(),
            todayIso = "2026-04-11"
        )
        // Row 1 = 1 copy; Row 2 = 65 copies (50 in doc1 + 15 in overflow Batch 2 doc); Rows 4 & 5 = errors
        assertEquals(2, preview1.errors.size)
        assertEquals(66, preview1.addedCopiesCount)
        assertEquals(1, preview1.overflowSplitBooksCount)
        assertEquals(3, preview1.booksToUpsert.size)
        val hindiBook = preview1.booksToUpsert.first { it.copies.size == 1 }
        assertEquals("हिंदी व्याकरण, भाग १", hindiBook.title)
        assertEquals(24550L, hindiBook.pricePaise)
        val sciDoc1 = preview1.booksToUpsert.first { it.copies.size == 50 }
        val sciDoc2 = preview1.booksToUpsert.first { it.copies.size == 15 }
        assertTrue(sciDoc2.title.contains("Batch 2"))
        assertEquals(50, sciDoc1.copies.size)

        // Idempotent re-import of the explicit accession number row skips without error or duplication
        val reimportCsv = "\uFEFFtitle,author,accession_number,price_rupees\r\n" +
            "\"हिंदी व्याकरण, भाग १\",डॉ. हरदेव बाहरी,LIB-1001,245.50\r\n"
        val preview2 = LibraryCsvEngine.parseCatalogCsv(
            rawCsv = reimportCsv,
            schoolId = "sch_1",
            existingBooks = preview1.booksToUpsert,
            existingLoans = emptyList(),
            settings = sampleSettings(),
            todayIso = "2026-04-11"
        )
        assertTrue(preview2.errors.isEmpty())
        assertEquals(0, preview2.addedCopiesCount)
        assertEquals(1, preview2.skippedExistingAccessionsCount)
        assertTrue(preview2.booksToUpsert.isEmpty())
    }

    @Test
    fun tcClearanceAndDpdpDataCopyAndStudentErasureBehaviour() = runBlocking {
        val school = SchoolEntity(id = 1L, name = "Sunrise Model School")
        val student = StudentEntity(
            id = 101L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM-42",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "2014-05-10",
            mobile = "9876543210",
            address = "12 MG Road",
            className = "8",
            section = "A",
            rollNo = 4,
            status = StudentLifecycle.STATUS_LEFT
        )
        val openLoan = LibraryLoanRecord(
            id = "loan_held",
            schoolId = "sch_1",
            bookId = "b1",
            bookTitle = "Atlas",
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_101",
            borrowerName = "Aarav Sharma",
            issueDateIso = "2026-04-01",
            dueDateIso = "2026-04-08",
            status = LibraryLoanStatus.ISSUED
        )
        val pendingFineLoan = LibraryLoanRecord(
            id = "loan_money",
            schoolId = "sch_1",
            bookId = "b2",
            bookTitle = "Science",
            accessionNumber = "LIB-0002",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_101",
            borrowerName = "Aarav Sharma",
            issueDateIso = "2026-03-01",
            dueDateIso = "2026-03-08",
            returnDateIso = "2026-03-20",
            status = LibraryLoanStatus.RETURNED,
            fineDuePaise = 2000L, // Rs 20 pending
            fineStatus = LibraryFineStatus.PENDING
        )
        val cleanClosedLoan = LibraryLoanRecord(
            id = "loan_clean",
            schoolId = "sch_1",
            bookId = "b3",
            bookTitle = "History",
            accessionNumber = "LIB-0003",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_101",
            borrowerName = "Aarav Sharma",
            issueDateIso = "2026-02-01",
            dueDateIso = "2026-02-08",
            returnDateIso = "2026-02-07",
            status = LibraryLoanStatus.RETURNED,
            fineDuePaise = 0L,
            fineStatus = LibraryFineStatus.NONE
        )

        val clearance = LibraryPolicyEngine.computeStudentClearance(
            studentDocId = "stu_101",
            loans = listOf(openLoan, pendingFineLoan, cleanClosedLoan)
        )
        assertTrue(clearance.hasWarning)
        assertEquals(1, clearance.heldCount)
        assertEquals(2000L, clearance.totalPendingFinePaise)

        // Retention default for LIBRARY_RECORDS is KEEP
        val ret = SchoolRetentionSettings(schoolId = "sch_1")
        assertEquals(com.example.domain.RetentionRuleMode.KEEP, ret.ruleFor(RetentionCategory.LIBRARY_RECORDS).mode)

        // DPDP Data Copy includes Section 9 Library Borrowing History
        val copyRes = StudentDataCopyBuilder.build(
            input = StudentDataCopyInput(
                school = school,
                schoolDocId = "sch_1",
                student = student,
                studentDocId = "stu_101",
                generatedDateIso = "2026-04-20",
                libraryLoans = listOf(openLoan, pendingFineLoan, cleanClosedLoan)
            )
        )
        assertTrue(copyRes.jsonText.contains("Library Borrowing History"))
        assertTrue(copyRes.jsonText.contains("LIB-0001"))
        assertTrue(copyRes.sections.any { it.titleEn.contains("Library", ignoreCase = true) })

        // DPDP Erasure Plan: money-linked loans are anonymised (preserved for CashBook/accounts), non-money closed loans deleted
        val inventory = StudentErasureInventory(
            studentDocId = "stu_101",
            schoolDocId = "sch_1",
            hasStudentDoc = true,
            moneyLinkedLibraryLoanDocIds = listOf("loan_money"),
            nonMoneyLibraryLoanDocIds = listOf("loan_clean")
        )
        val plan = StudentErasurePlanner.buildPlan(
            orgId = "org_1",
            inventory = inventory,
            admNo = "ADM-42",
            options = StudentErasureOptions(keepFeeLedgerAndReceipts = true, dryRun = false, backupConfirmed = true)
        )
        assertTrue(plan.actions.any { it.kind == ErasureOperationKind.ANONYMISE_MONEY_LINKED_LIBRARY_LOANS && it.targetDocIds == listOf("loan_money") })
        assertTrue(plan.actions.any { it.kind == ErasureOperationKind.DELETE_NON_MONEY_LIBRARY_LOANS && it.targetDocIds == listOf("loan_clean") })

        val deleted = mutableListOf<String>()
        val anonymised = linkedMapOf<String, String>()
        val fakeStore = object : StudentErasureStore {
            override suspend fun anonymiseStudentProfile(orgId: String, schoolDocId: String, studentDocId: String, anonymisedName: String, clearPhoto: Boolean) {}
            override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
                deleted += "$collection/$docId"
            }
            override suspend fun scrubConsentRecord(orgId: String, schoolDocId: String, studentDocId: String) {}
            override suspend fun revokeParentLinkCodesBatch(orgId: String, codesChunk: List<String>) {}
            override suspend fun anonymiseFeeReceiptsBatch(orgId: String, receiptDocIdsChunk: List<String>, anonymisedName: String) {}
            override suspend fun anonymiseLibraryLoansBatch(orgId: String, loanDocIdsChunk: List<String>, anonymisedName: String) {
                loanDocIdsChunk.forEach { anonymised[it] = anonymisedName }
            }
            override suspend fun deleteSchoolSubcollectionDocsBatch(orgId: String, schoolDocId: String, subcollection: String, docIdsChunk: List<String>) {}
            override suspend fun deleteOrgSubcollectionDocsBatch(orgId: String, collection: String, docIdsChunk: List<String>) {
                docIdsChunk.forEach { deleted += "$collection/$it" }
            }
            override suspend fun writeCountsOnlyAuditLog(orgId: String, schoolDocId: String, summaryCountsOnly: String) {}
        }
        val exec = StudentErasureExecutor.execute(plan, fakeStore)
        assertTrue(exec.completed)
        assertEquals("Former student #DM42", anonymised["loan_money"])
        assertTrue("libraryLoans/loan_clean" in deleted)
        assertFalse("libraryLoans/loan_money" in deleted)
    }

    @Test
    fun roleMatrixEnforcesOwnerPrincipalLibrarianFeeClerkTeacherScopeAndCrossSchoolIsolation() {
        val owner = MemberAccessProfile("u1", OrgRole.OWNER, MemberStatus.ACTIVE, true, emptyList(), MemberPermissions.presetFor(OrgRole.OWNER))
        val principal = MemberAccessProfile("u2", OrgRole.OTHER, MemberStatus.ACTIVE, false, listOf("sch_1"), MemberPermissions(settings = AccessLevel.EDIT))
        val librarian = MemberAccessProfile("u3", OrgRole.OTHER, MemberStatus.ACTIVE, false, listOf("sch_1"), RolePresetOption.LIBRARIAN.defaultPermissions())
        val feeClerk = MemberAccessProfile("u4", OrgRole.OTHER, MemberStatus.ACTIVE, false, listOf("sch_1"), RolePresetOption.FEE_CLERK.defaultPermissions())
        val rogueTeacher = MemberAccessProfile("u5", OrgRole.TEACHER, MemberStatus.ACTIVE, false, listOf("sch_1"), MemberPermissions(stock = AccessLevel.EDIT))
        val noneStaff = MemberAccessProfile("u6", OrgRole.OTHER, MemberStatus.ACTIVE, false, listOf("sch_1"), MemberPermissions())

        assertTrue(LibraryAccessEvaluator.canManageLibrary(owner, "sch_1"))
        assertTrue(LibraryAccessEvaluator.canManageLibrary(principal, "sch_1"))
        assertTrue(LibraryAccessEvaluator.canManageLibrary(librarian, "sch_1"))
        assertFalse(LibraryAccessEvaluator.canManageLibrary(librarian, "sch_2")) // cross-school blocked
        assertFalse(LibraryAccessEvaluator.canManageLibrary(feeClerk, "sch_1"))
        assertFalse(LibraryAccessEvaluator.canManageLibrary(rogueTeacher, "sch_1")) // Teacher cannot manage even with stock:edit

        assertTrue(LibraryAccessEvaluator.canViewLibrary(feeClerk, "sch_1"))
        assertTrue(LibraryAccessEvaluator.canViewLibrary(rogueTeacher, "sch_1"))
        assertFalse(LibraryAccessEvaluator.canViewLibrary(noneStaff, "sch_1"))

        assertTrue(LibraryAccessEvaluator.canCollectFineToCashBook(owner, "sch_1"))
        assertTrue(LibraryAccessEvaluator.canCollectFineToCashBook(feeClerk, "sch_1"))
        assertFalse(LibraryAccessEvaluator.canCollectFineToCashBook(librarian, "sch_1"))
        assertFalse(LibraryAccessEvaluator.canCollectFineToCashBook(rogueTeacher, "sch_1"))

        // Teacher overdue visibility is strictly scoped to own assigned/class-teacher classes
        val teacherScope = TeacherAccessScope(
            uid = "u5",
            assignedClassSectionSubjects = listOf("sch_1|8|A|Science"),
            classTeacherSections = listOf("sch_1|7|B")
        )
        val allowedClasses = LibraryAccessEvaluator.teacherAllowedClasses(
            member = rogueTeacher,
            teacherScope = teacherScope,
            schoolDocId = "sch_1",
            allSchoolClasses = listOf("6", "7", "8", "9")
        )
        assertEquals(setOf("7", "8"), allowedClasses)

        val loans = listOf(
            LibraryLoanRecord(id = "l_7", schoolId = "sch_1", bookId = "b1", bookTitle = "B1", accessionNumber = "A1", borrowerType = LibraryBorrowerType.STUDENT, borrowerId = "s7", borrowerName = "S7", borrowerClassName = "7", issueDateIso = "2026-04-01", dueDateIso = "2026-04-05", status = LibraryLoanStatus.ISSUED),
            LibraryLoanRecord(id = "l_9", schoolId = "sch_1", bookId = "b2", bookTitle = "B2", accessionNumber = "A2", borrowerType = LibraryBorrowerType.STUDENT, borrowerId = "s9", borrowerName = "S9", borrowerClassName = "9", issueDateIso = "2026-04-01", dueDateIso = "2026-04-05", status = LibraryLoanStatus.ISSUED),
            LibraryLoanRecord(id = "l_staff", schoolId = "sch_1", bookId = "b3", bookTitle = "B3", accessionNumber = "A3", borrowerType = LibraryBorrowerType.STAFF, borrowerId = "t1", borrowerName = "T1", issueDateIso = "2026-04-01", dueDateIso = "2026-04-05", status = LibraryLoanStatus.ISSUED)
        )
        val teacherOverdue = LibraryPolicyEngine.computeOverdueList(
            loans = loans,
            booksById = emptyMap(),
            settings = sampleSettings(),
            todayIso = "2026-04-12",
            teacherAllowedClasses = allowedClasses
        )
        assertEquals(listOf("l_7"), teacherOverdue.map { it.loan.id })
    }

    @Test
    fun randomizedPropertyTestNeverDoubleIssuesAndNeverProducesNegativeFine() {
        val rng = Random(20260415)
        val settings = sampleSettings(
            finesEnabled = true,
            lateFinePerDayPaise = 350L,
            graceDays = 1,
            capPaise = 5_000L
        )
        var copies = (1..8).map {
            LibraryCopyRecord(accessionNumber = "LIB-${it.toString().padStart(4, '0')}", status = LibraryCopyStatus.AVAILABLE)
        }.toMutableList()
        var activeLocks = linkedMapOf<String, String>()
        val allLoans = mutableListOf<LibraryLoanRecord>()

        repeat(250) { step ->
            val book = sampleBook(copies = copies, activeLocks = activeLocks)
            val accIdx = rng.nextInt(copies.size)
            val copy = copies[accIdx]
            val borrowerId = "stu_${rng.nextInt(1, 5)}"
            val isLeft = rng.nextInt(10) == 0

            val issueCheck = LibraryPolicyEngine.validateIssue(
                book = book,
                accessionNumber = copy.accessionNumber,
                borrowerType = LibraryBorrowerType.STUDENT,
                borrowerId = borrowerId,
                studentStatus = if (isLeft) StudentLifecycle.STATUS_LEFT else StudentLifecycle.STATUS_ACTIVE,
                existingSchoolLoans = allLoans,
                settings = settings
            )

            if (issueCheck.allowed) {
                assertFalse("LEFT student must never be issued", isLeft)
                assertFalse("Copy already locked in activeLoanByAccession", activeLocks.containsKey(copy.accessionNumber))
                assertTrue("Copy must have zero open loans", allLoans.none { it.isOpen && it.accessionNumber == copy.accessionNumber })

                val loanId = "loan_$step"
                val issueIso = "2026-04-01"
                val dueIso = LibraryPolicyEngine.computeDueDateIso(issueIso, LibraryBorrowerType.STUDENT, settings)
                copies[accIdx] = copy.copy(status = LibraryCopyStatus.ISSUED, currentLoanId = loanId)
                activeLocks[copy.accessionNumber] = loanId
                allLoans += LibraryLoanRecord(
                    id = loanId,
                    schoolId = "sch_1",
                    bookId = book.id,
                    bookTitle = book.title,
                    accessionNumber = copy.accessionNumber,
                    borrowerType = LibraryBorrowerType.STUDENT,
                    borrowerId = borrowerId,
                    borrowerName = borrowerId,
                    issueDateIso = issueIso,
                    dueDateIso = dueIso,
                    status = LibraryLoanStatus.ISSUED
                )
            }

            // Verify invariant: at most 1 open loan per accession at every step
            val openPerAcc = allLoans.filter { it.isOpen }.groupBy { it.accessionNumber }
            openPerAcc.forEach { (acc, openList) ->
                assertEquals("Invariant violated: multiple open loans for $acc", 1, openList.size)
            }

            // Randomly return an open loan and verify fine >= 0
            val openLoans = allLoans.filter { it.isOpen }
            if (openLoans.isNotEmpty() && rng.nextBoolean()) {
                val targetLoan = openLoans[rng.nextInt(openLoans.size)]
                val retDayOffset = rng.nextInt(0, 30)
                val returnIso = LibraryDateEngine.addDaysIso(targetLoan.issueDateIso, retDayOffset)
                val cond = LibraryReturnCondition.entries[rng.nextInt(LibraryReturnCondition.entries.size)]
                val fine = LibraryPolicyEngine.calculateReturnFine(
                    loan = targetLoan,
                    bookPricePaise = rng.nextLong(0L, 100_000L),
                    returnDateIso = returnIso,
                    returnCondition = cond,
                    settings = settings
                )
                assertTrue("Fine must never be negative", fine.finalRoundedPaise >= 0L)
                assertTrue("Fine must be whole rupees in paise", fine.finalRoundedPaise % 100L == 0L)

                val loanPos = allLoans.indexOfFirst { it.id == targetLoan.id }
                allLoans[loanPos] = targetLoan.copy(
                    status = if (cond == LibraryReturnCondition.GOOD) LibraryLoanStatus.RETURNED else LibraryLoanStatus.DAMAGED,
                    returnDateIso = returnIso,
                    fineDuePaise = fine.finalRoundedPaise
                )
                val cPos = copies.indexOfFirst { it.accessionNumber == targetLoan.accessionNumber }
                copies[cPos] = copies[cPos].copy(
                    status = if (cond == LibraryReturnCondition.GOOD) LibraryCopyStatus.AVAILABLE else LibraryCopyStatus.DAMAGED,
                    currentLoanId = ""
                )
                activeLocks.remove(targetLoan.accessionNumber)
            }
        }
    }
}
