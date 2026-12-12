package com.example

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.ChildSummaryBatchWriter
import com.example.data.cloud.ChildSummaryPublisher
import com.example.data.cloud.ExistingSummaryMeta
import com.example.data.cloud.FirestoreChildSummaryBatchWriter
import com.example.data.cloud.SummaryWriteOp
import com.example.domain.AccessLevel
import com.example.domain.ChapterStatus
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.ChildSummaryTrigger
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.NameAliasSet
import com.example.domain.OrgRole
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.StudentLifecycle
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random

class ChildSummaryM9Test {

    private val nowMs = 1_780_000_000_000L // 2026-05-28 UTC
    private val todayIso = "2026-12-12"

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School",
        address = "12 Station Road, Lucknow",
        mobile = "9812345678",
        email = "office@sunrisepublic.example"
    )

    private fun sampleStudent(
        id: Long = 10L,
        name: String = "Aarav Sharma",
        className: String = "5th",
        section: String = "A",
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = ""
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-101",
        name = name,
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-04-12",
        mobile = "9876543210",
        secondMobile = "9123456789",
        address = "45 Civil Lines, Private Colony",
        photoBase64 = "data:image/jpeg;base64,FAKE_BLOB",
        className = className,
        section = section,
        rollNo = 7,
        status = status,
        leftDate = leftDate
    )

    private fun baseInput(
        student: StudentEntity = sampleStudent(),
        curriculumPlans: List<CurriculumPlanRecord> = emptyList(),
        libraryBooks: List<LibraryBookRecord> = emptyList(),
        libraryLoans: List<LibraryLoanRecord> = emptyList(),
        subjectNames: List<String> = emptyList(),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        maxDocumentBytes: Int = ChildSummaryContract.MAX_DOCUMENT_BYTES,
        nowOverrideMs: Long = nowMs
    ): ChildSummaryBuildInput = ChildSummaryBuildInput(
        orgId = "org_1",
        schoolDocId = "sch_1",
        school = sampleSchool,
        studentDocId = "stu_10",
        student = student,
        session = "2026-2027",
        todayIso = todayIso,
        nowMs = nowOverrideMs,
        existingGuardianUids = listOf("parent_uid_01"),
        subjectNames = subjectNames,
        curriculumPlans = curriculumPlans,
        libraryBooks = libraryBooks,
        libraryLoans = libraryLoans,
        aliasSet = aliasSet,
        maxDocumentBytes = maxDocumentBytes
    )

    private fun chapter(
        id: String,
        order: Int,
        title: String,
        status: ChapterStatus = ChapterStatus.NOT_STARTED,
        plannedEnd: String = "2026-12-20",
        teacherNote: String = "Private note for principal 9876543210",
        completedByUid: String = "teacher_uid_99"
    ): CurriculumChapter = CurriculumChapter(
        id = id,
        order = order,
        title = title,
        plannedStartDate = "2026-12-01",
        plannedEndDate = plannedEnd,
        plannedPeriods = 6,
        status = status,
        actualCompletedDate = if (status == ChapterStatus.COMPLETED) "2026-12-05" else "",
        completedByUid = if (status == ChapterStatus.COMPLETED) completedByUid else "",
        teacherNote = teacherNote
    )

    private fun plan(
        id: String,
        className: String = "5th",
        subjectName: String = "Mathematics",
        session: String = "2026-2027",
        schoolId: String = "sch_1",
        chapters: List<CurriculumChapter> = emptyList(),
        editedAtMs: Long = nowMs
    ): CurriculumPlanRecord = CurriculumPlanRecord(
        id = id,
        schoolId = schoolId,
        session = session,
        className = className,
        subjectName = subjectName,
        chapters = chapters,
        updatedByUid = "teacher_uid_secret",
        updatedByName = "Mrs. Secret Teacher",
        clientEditedAtMs = editedAtMs
    )

    private fun loan(
        id: String,
        bookId: String = "book_1",
        bookTitle: String = "Wings of Fire",
        accessionNumber: String = "ACC-0001",
        borrowerId: String = "stu_10",
        borrowerType: LibraryBorrowerType = LibraryBorrowerType.STUDENT,
        schoolId: String = "sch_1",
        issueDateIso: String = "2026-12-01",
        dueDateIso: String = "2026-12-18",
        status: LibraryLoanStatus = LibraryLoanStatus.ISSUED,
        fineDuePaise: Long = 0L,
        finePaidPaise: Long = 0L,
        fineStatus: LibraryFineStatus = LibraryFineStatus.NONE
    ): LibraryLoanRecord = LibraryLoanRecord(
        id = id,
        schoolId = schoolId,
        bookId = bookId,
        bookTitle = bookTitle,
        bookAuthor = "A.P.J. Abdul Kalam",
        accessionNumber = accessionNumber,
        borrowerType = borrowerType,
        borrowerId = borrowerId,
        borrowerName = "Aarav Sharma",
        borrowerClassName = "5th",
        borrowerSection = "A",
        borrowerAdmNo = "ADM-101",
        issueDateIso = issueDateIso,
        dueDateIso = dueDateIso,
        status = status,
        fineDuePaise = fineDuePaise,
        finePaidPaise = finePaidPaise,
        fineStatus = fineStatus
    )

    @Test
    fun curriculum_matchesCurriculumProgressEngine_andHandlesZeroAndHundredPercent() {
        val mathPlan = plan(
            id = "p_math",
            subjectName = "Mathematics",
            chapters = listOf(
                chapter("c1", 1, "Numbers", ChapterStatus.COMPLETED, "2026-10-15"),
                chapter("c2", 2, "Fractions", ChapterStatus.NOT_STARTED, "2026-12-28"),
                chapter("c3", 3, "Decimals & Measurements", ChapterStatus.IN_PROGRESS, "2026-12-19")
            )
        )
        val hindiPlan = plan(
            id = "p_hindi",
            subjectName = "Hindi",
            chapters = listOf(
                chapter("h1", 1, "कविता 1", ChapterStatus.COMPLETED, "2026-09-10"),
                chapter("h2", 2, "कहानी 2", ChapterStatus.COMPLETED, "2026-10-10")
            )
        )
        val emptyPlan = plan(
            id = "p_art",
            subjectName = "Art",
            chapters = emptyList()
        )
        val otherClassPlan = plan(
            id = "p_other",
            className = "6th",
            subjectName = "Physics",
            chapters = listOf(chapter("o1", 1, "Motion", ChapterStatus.IN_PROGRESS))
        )

        val built = ChildSummaryEngine.buildSummary(
            baseInput(
                subjectNames = listOf("Hindi", "Mathematics", "Art"),
                curriculumPlans = listOf(mathPlan, hindiPlan, emptyPlan, otherClassPlan)
            )
        )

        val validation = ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload)
        assertTrue(validation.failureReasonEn, validation.valid)

        @Suppress("UNCHECKED_CAST")
        val curriculum = built.payload["curriculum"] as List<Map<String, Any>>
        assertEquals(3, curriculum.size)

        // Respects school subject ordering: Hindi, Mathematics, Art
        val hindi = curriculum[0]
        assertEquals("Hindi", hindi["subject"])
        assertEquals(2, hindi["completedChapters"])
        assertEquals(2, hindi["totalChapters"])
        assertEquals(100, hindi["percentDone"])
        assertFalse("100% done should omit nextChapterTitle", hindi.containsKey("nextChapterTitle"))
        assertFalse("100% done should omit nextPlannedEnd", hindi.containsKey("nextPlannedEnd"))

        val math = curriculum[1]
        val expectedMathProgress = CurriculumProgressEngine.evaluatePlan(mathPlan, todayIso)
        assertEquals("Mathematics", math["subject"])
        assertEquals(expectedMathProgress.completedChapters, math["completedChapters"])
        assertEquals(expectedMathProgress.totalChapters, math["totalChapters"])
        assertEquals(expectedMathProgress.completedPercent, math["percentDone"])
        // Prefers IN_PROGRESS chapter over NOT_STARTED
        assertEquals("Decimals & Measurements", math["nextChapterTitle"])
        assertEquals("2026-12-19", math["nextPlannedEnd"])

        val art = curriculum[2]
        assertEquals("Art", art["subject"])
        assertEquals(0, art["completedChapters"])
        assertEquals(0, art["totalChapters"])
        assertEquals(0, art["percentDone"])
        assertFalse(art.containsKey("nextChapterTitle"))

        // Other class must never appear, nor teacherNote / teacherName / completedByUid
        assertNoForbiddenKeysRecursively(built.payload)
        assertFalse(built.payload.toString().contains("Mrs. Secret Teacher"))
        assertFalse(built.payload.toString().contains("Private note for principal"))
        assertFalse(built.payload.toString().contains("Physics"))
    }

    @Test
    fun curriculum_capsAt12Subjects_andSetsTruncatedTrue() {
        val plans = (1..13).map { idx ->
            plan(
                id = "p_$idx",
                subjectName = "Subject ${idx.toString().padStart(2, '0')}",
                chapters = listOf(chapter("c_$idx", 1, "Chapter 1 of $idx", ChapterStatus.IN_PROGRESS))
            )
        }
        val built = ChildSummaryEngine.buildSummary(baseInput(curriculumPlans = plans))
        @Suppress("UNCHECKED_CAST")
        val curriculum = built.payload["curriculum"] as List<Map<String, Any>>
        assertEquals(ChildSummaryContract.MAX_CURRICULUM_SUBJECTS, curriculum.size)
        assertTrue(built.truncated)
        assertEquals(true, built.payload["truncated"])
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun curriculum_omittedWhenNoPlan_andSwitchesWhenStudentChangesClass() {
        val planClass5 = plan("p5", className = "5th", subjectName = "EVS", chapters = listOf(chapter("e1", 1, "Plants")))
        val planClass6 = plan("p6", className = "6th", subjectName = "Science", chapters = listOf(chapter("s1", 1, "Light")))

        val noPlan = ChildSummaryEngine.buildSummary(
            baseInput(student = sampleStudent(className = "4th"), curriculumPlans = listOf(planClass5, planClass6))
        )
        assertFalse(noPlan.payload.containsKey("curriculum"))

        val inClass5 = ChildSummaryEngine.buildSummary(
            baseInput(student = sampleStudent(className = "5th"), curriculumPlans = listOf(planClass5, planClass6))
        )
        val inClass6 = ChildSummaryEngine.buildSummary(
            baseInput(student = sampleStudent(className = "6th"), curriculumPlans = listOf(planClass5, planClass6))
        )

        @Suppress("UNCHECKED_CAST")
        val c5 = inClass5.payload["curriculum"] as List<Map<String, Any>>
        @Suppress("UNCHECKED_CAST")
        val c6 = inClass6.payload["curriculum"] as List<Map<String, Any>>
        assertEquals(listOf("EVS"), c5.map { it["subject"] })
        assertEquals(listOf("Science"), c6.map { it["subject"] })
        assertNotEquals(inClass5.summaryHash, inClass6.summaryHash)
    }

    @Test
    fun library_isolatedToChild_omittedWhenEmpty_andUsesPaiseAndLiveTitles() {
        val books = listOf(
            LibraryBookRecord(id = "book_1", schoolId = "sch_1", title = "Wings of Fire — Revised Edition"),
            LibraryBookRecord(id = "book_2", schoolId = "sch_1", title = "Panchatantra Stories")
        )
        val loans = listOf(
            loan(id = "l_overdue", bookId = "book_1", bookTitle = "Old Book Title", accessionNumber = "ACC-SECRET-1", dueDateIso = "2026-12-05"),
            loan(id = "l_active", bookId = "book_2", bookTitle = "Panchatantra", accessionNumber = "ACC-SECRET-2", dueDateIso = "2026-12-20"),
            loan(
                id = "l_returned_with_fine",
                bookId = "book_2",
                status = LibraryLoanStatus.RETURNED,
                fineDuePaise = 1500L,
                finePaidPaise = 0L,
                fineStatus = LibraryFineStatus.PENDING
            ),
            // Other child & staff & other school must NEVER leak
            loan(id = "l_other_child", borrowerId = "stu_99", bookTitle = "Other Child Secret Book"),
            loan(id = "l_staff", borrowerId = "stu_10", borrowerType = LibraryBorrowerType.STAFF, bookTitle = "Staff Only Book"),
            loan(id = "l_other_school", schoolId = "sch_2", bookTitle = "Other School Book")
        )

        val built = ChildSummaryEngine.buildSummary(baseInput(libraryBooks = books, libraryLoans = loans))
        val validation = ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload)
        assertTrue(validation.failureReasonEn, validation.valid)

        @Suppress("UNCHECKED_CAST")
        val library = built.payload["library"] as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val openLoans = library["openLoans"] as List<Map<String, Any>>
        assertEquals(2, openLoans.size)
        assertEquals(2, library["openCount"])
        assertEquals(1, library["overdueCount"])
        assertEquals(1500L, library["pendingFinePaise"])
        assertTrue(library["pendingFinePaise"] is Long)

        // Earliest dueDate first + live title resolved from catalog
        assertEquals("Wings of Fire — Revised Edition", openLoans[0]["title"])
        assertEquals("2026-12-05", openLoans[0]["dueDate"])
        assertEquals(true, openLoans[0]["overdue"])
        assertEquals("Panchatantra Stories", openLoans[1]["title"])
        assertEquals(false, openLoans[1]["overdue"])

        // No accession number, no borrower list, no other child/staff books
        assertNoForbiddenKeysRecursively(built.payload)
        val serialized = built.payload.toString()
        assertFalse(serialized.contains("ACC-SECRET"))
        assertFalse(serialized.contains("Other Child Secret Book"))
        assertFalse(serialized.contains("Staff Only Book"))
        assertFalse(serialized.contains("Other School Book"))
    }

    @Test
    fun library_omittedWhenZeroLoansAndZeroFine_andOmitsPendingFineWhenZero() {
        val returnedPaid = listOf(
            loan(
                id = "l_paid",
                status = LibraryLoanStatus.RETURNED,
                fineDuePaise = 500L,
                finePaidPaise = 500L,
                fineStatus = LibraryFineStatus.PAID
            )
        )
        val noLibrary = ChildSummaryEngine.buildSummary(baseInput(libraryLoans = returnedPaid))
        assertFalse(noLibrary.payload.containsKey("library"))

        // Active loan with 0 fine -> library present, pendingFinePaise omitted
        val activeNoFine = ChildSummaryEngine.buildSummary(baseInput(libraryLoans = listOf(loan(id = "l_ok", dueDateIso = "2026-12-20"))))
        @Suppress("UNCHECKED_CAST")
        val lib = activeNoFine.payload["library"] as Map<String, Any>
        assertEquals(1, lib["openCount"])
        assertEquals(0, lib["overdueCount"])
        assertFalse("pendingFinePaise should be omitted when 0", lib.containsKey("pendingFinePaise"))

        // Returned loan with unpaid fine -> library present with openLoans=[], openCount=0, pendingFinePaise=1250L
        val fineOnly = ChildSummaryEngine.buildSummary(
            baseInput(
                libraryLoans = listOf(
                    loan(
                        id = "l_fine_only",
                        status = LibraryLoanStatus.RETURNED,
                        fineDuePaise = 1250L,
                        finePaidPaise = 0L,
                        fineStatus = LibraryFineStatus.PENDING
                    )
                )
            )
        )
        @Suppress("UNCHECKED_CAST")
        val libFineOnly = fineOnly.payload["library"] as Map<String, Any>
        assertEquals(0, libFineOnly["openCount"])
        assertEquals(0, libFineOnly["overdueCount"])
        assertEquals(1250L, libFineOnly["pendingFinePaise"])
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", fineOnly.payload).valid)
    }

    @Test
    fun library_capsOpenLoansAt5_whileKeepingExactOpenAndOverdueCounts() {
        val sixLoans = (1..6).map { i ->
            loan(
                id = "l_$i",
                bookId = "b_$i",
                bookTitle = "Library Book $i",
                accessionNumber = "ACC-$i",
                dueDateIso = if (i <= 3) "2026-12-0$i" else "2026-12-2$i"
            )
        }
        val built = ChildSummaryEngine.buildSummary(baseInput(libraryLoans = sixLoans))
        @Suppress("UNCHECKED_CAST")
        val lib = built.payload["library"] as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val openLoans = lib["openLoans"] as List<Map<String, Any>>

        assertEquals(ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS, openLoans.size)
        assertEquals(6, lib["openCount"])
        assertEquals(3, lib["overdueCount"])
        assertTrue(built.truncated)
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun leftOrArchivedStudent_omitsCurriculumAndLibrary() {
        val leftStudent = sampleStudent(status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-12-01")
        val archivedStudent = sampleStudent(status = StudentLifecycle.STATUS_ARCHIVED)
        val plans = listOf(plan("p1", chapters = listOf(chapter("c1", 1, "Ch 1"))))
        val loans = listOf(loan("l1", fineDuePaise = 500L, fineStatus = LibraryFineStatus.PENDING))

        val leftBuilt = ChildSummaryEngine.buildSummary(baseInput(student = leftStudent, curriculumPlans = plans, libraryLoans = loans))
        assertEquals(ChildSummaryContract.STATUS_LEFT, leftBuilt.status)
        assertFalse(leftBuilt.payload.containsKey("curriculum"))
        assertFalse(leftBuilt.payload.containsKey("library"))
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", leftBuilt.payload).valid)

        val archBuilt = ChildSummaryEngine.buildSummary(baseInput(student = archivedStudent, curriculumPlans = plans, libraryLoans = loans))
        assertEquals(ChildSummaryContract.STATUS_LEFT, archBuilt.status)
        assertFalse(archBuilt.payload.containsKey("curriculum"))
        assertFalse(archBuilt.payload.containsKey("library"))
    }

    @Test
    fun devanagariTruncation_andSummaryHashStability() {
        val longHindiSubject = "हिन्दी व्याकरण और साहित्य रचना पाठ्यक्रम विशेष अभ्यास"
        val longHindiTitle = "अध्याय 1: प्राकृतिक संसाधनों का संरक्षण और पर्यावरण संतुलन का विस्तृत वैज्ञानिक अध्ययन तथा प्रयोगशाला कार्य"
        val built1 = ChildSummaryEngine.buildSummary(
            baseInput(
                curriculumPlans = listOf(
                    plan("p_hi", subjectName = longHindiSubject, chapters = listOf(chapter("c1", 1, longHindiTitle)))
                ),
                libraryLoans = listOf(loan("l_hi", bookTitle = longHindiTitle)),
                nowOverrideMs = nowMs
            )
        )
        val built2 = ChildSummaryEngine.buildSummary(
            baseInput(
                curriculumPlans = listOf(
                    plan("p_hi", subjectName = longHindiSubject, chapters = listOf(chapter("c1", 1, longHindiTitle)))
                ),
                libraryLoans = listOf(loan("l_hi", bookTitle = longHindiTitle)),
                nowOverrideMs = nowMs + 60_000L
            )
        )

        // Hash ignores updatedAtMs / publishedAtMs
        assertEquals(built1.summaryHash, built2.summaryHash)

        @Suppress("UNCHECKED_CAST")
        val curr = (built1.payload["curriculum"] as List<Map<String, Any>>).first()
        val subject = curr["subject"] as String
        val nextTitle = curr["nextChapterTitle"] as String
        assertTrue(subject.length <= ChildSummaryContract.MAX_CURRICULUM_SUBJECT_CHARS)
        assertTrue(nextTitle.length <= ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS)
        // Must never end with a dangling virama or combining mark (U+094D etc.) before ellipsis
        val beforeEllipsis = nextTitle.removeSuffix("…")
        assertFalse(Character.getType(beforeEllipsis.last()) == Character.NON_SPACING_MARK.toInt())

        // Changing curriculum chapter status changes summaryHash
        val built3 = ChildSummaryEngine.buildSummary(
            baseInput(
                curriculumPlans = listOf(
                    plan("p_hi", subjectName = longHindiSubject, chapters = listOf(chapter("c1", 1, longHindiTitle, ChapterStatus.COMPLETED)))
                ),
                libraryLoans = listOf(loan("l_hi", bookTitle = longHindiTitle)),
                nowOverrideMs = nowMs
            )
        )
        assertNotEquals(built1.summaryHash, built3.summaryHash)
    }

    @Test
    fun localSchemaValidator_rejectsMalformedM9Blocks() {
        val valid = ChildSummaryEngine.buildSummary(
            baseInput(
                curriculumPlans = listOf(plan("p1", chapters = listOf(chapter("c1", 1, "Ch 1", ChapterStatus.IN_PROGRESS)))),
                libraryLoans = listOf(loan("l1", fineDuePaise = 500L, fineStatus = LibraryFineStatus.PENDING))
            )
        ).payload
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", valid).valid)

        // Over-cap curriculum (13)
        val overCurr = LinkedHashMap<String, Any>(valid).apply {
            put("curriculum", (1..13).map {
                mapOf("subject" to "S$it", "completedChapters" to 0, "totalChapters" to 1, "percentDone" to 0)
            })
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", overCurr).valid)

        // percentDone > 100
        val badPct = LinkedHashMap<String, Any>(valid).apply {
            put("curriculum", listOf(mapOf("subject" to "Math", "completedChapters" to 2, "totalChapters" to 2, "percentDone" to 101)))
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", badPct).valid)

        // Unknown key in curriculum item (teacherNote)
        val leakedNote = LinkedHashMap<String, Any>(valid).apply {
            put("curriculum", listOf(mapOf("subject" to "Math", "completedChapters" to 1, "totalChapters" to 2, "percentDone" to 50, "teacherNote" to "secret")))
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", leakedNote).valid)

        // Over-cap library.openLoans (6)
        val overLoans = LinkedHashMap<String, Any>(valid).apply {
            put("library", mapOf(
                "openLoans" to (1..6).map { mapOf("title" to "B$it", "dueDate" to "2026-12-20", "overdue" to false) },
                "openCount" to 6,
                "overdueCount" to 0
            ))
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", overLoans).valid)

        // overdueCount > openCount
        val badOverdue = LinkedHashMap<String, Any>(valid).apply {
            put("library", mapOf("openLoans" to emptyList<Any>(), "openCount" to 1, "overdueCount" to 2))
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", badOverdue).valid)

        // Negative pendingFinePaise
        val negFine = LinkedHashMap<String, Any>(valid).apply {
            put("library", mapOf("openLoans" to emptyList<Any>(), "openCount" to 0, "overdueCount" to 0, "pendingFinePaise" to -10L))
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", negFine).valid)

        // Unknown key in openLoans item (accessionNumber)
        val leakedAcc = LinkedHashMap<String, Any>(valid).apply {
            put("library", mapOf(
                "openLoans" to listOf(mapOf("title" to "B1", "dueDate" to "2026-12-20", "overdue" to false, "accessionNumber" to "ACC-1")),
                "openCount" to 1,
                "overdueCount" to 0
            ))
        }
        assertFalse(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", leakedAcc).valid)
    }

    @Test
    fun mergePayloadDeletesClearedCurriculumAndLibrary_andPublisherCoalescesAndTracksDiagnostics() = runBlocking {
        // When omitted in payload, merge helper must emit FieldValue.delete() for curriculum and library
        val minimal = ChildSummaryEngine.buildSummary(baseInput()).payload
        val mergePayload = FirestoreChildSummaryBatchWriter.buildPreservingGuardiansMergePayload(minimal)
        assertEquals(FieldValue.delete(), mergePayload["curriculum"])
        assertEquals(FieldValue.delete(), mergePayload["library"])
        assertTrue(FirestoreChildSummaryBatchWriter.MERGE_CONTENT_FIELD_NAMES.contains("curriculum"))
        assertTrue(FirestoreChildSummaryBatchWriter.MERGE_CONTENT_FIELD_NAMES.contains("library"))

        // Publisher coalesces rapid curriculum + library triggers into a single batch write & dedupes identical hash
        val committed = mutableListOf<List<SummaryWriteOp>>()
        val fakeWriter = object : ChildSummaryBatchWriter {
            override suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta =
                ExistingSummaryMeta(exists = false, summaryHash = "")

            override suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>) {
                committed.add(items)
            }
        }
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = ChildSummaryPublisher(
                writer = fakeWriter,
                scope = testScope,
                debounceMs = 5_000L
            )
            val rich = ChildSummaryEngine.buildSummary(
                baseInput(
                    curriculumPlans = listOf(plan("p1", chapters = listOf(chapter("c1", 1, "Ch 1", ChapterStatus.IN_PROGRESS)))),
                    libraryLoans = listOf(loan("l1"))
                )
            )
            publisher.enqueue(orgId = "org_1", summaries = listOf(rich), trigger = ChildSummaryTrigger.CURRICULUM)
            publisher.enqueue(orgId = "org_1", summaries = listOf(rich), trigger = ChildSummaryTrigger.LIBRARY)
            val firstFlush = publisher.flushNow()
            assertEquals(1, firstFlush.written)
            assertEquals(1, committed.size)

            // Same hash enqueued again -> skipped without a second Firestore write
            publisher.enqueue(orgId = "org_1", summaries = listOf(rich), trigger = ChildSummaryTrigger.LIBRARY)
            val secondFlush = publisher.flushNow()
            assertEquals(0, secondFlush.written)
            assertEquals(1, secondFlush.skippedUnchanged)
            assertEquals(1, committed.size)

            val diag = publisher.childDiagnostics.value["stu_10"]
            assertNotNull(diag)
            assertTrue(diag!!.hasCurriculumBlock)
            assertTrue(diag.hasLibraryBlock)
            assertTrue(diag.recentTriggers.any { it.trigger == ChildSummaryTrigger.LIBRARY })
        } finally {
            testScope.cancel()
        }
    }

    @Test
    fun accessPolicy_allowsLibrarianAndAcademicManager_deniesTeacherStockOnlyAndViewOnly() {
        fun profile(role: OrgRole, perms: MemberPermissions, schools: List<String> = listOf("sch_1")) =
            MemberAccessProfile(
                uid = "u_1",
                role = role,
                status = MemberStatus.ACTIVE,
                allSchools = false,
                allowedSchoolIds = schools,
                permissions = perms
            )

        val librarian = profile(OrgRole.OTHER, MemberPermissions(stock = AccessLevel.EDIT))
        val academicMgr = profile(OrgRole.OFFICE_OPERATOR, MemberPermissions(teachers = AccessLevel.EDIT))
        val examMgr = profile(OrgRole.OFFICE_OPERATOR, MemberPermissions(exams = AccessLevel.EDIT))
        val teacherWithStock = profile(OrgRole.TEACHER, MemberPermissions(stock = AccessLevel.EDIT))
        val teacherWithMarks = profile(OrgRole.TEACHER, MemberPermissions(marks = AccessLevel.EDIT))
        val viewOnly = profile(OrgRole.OFFICE_OPERATOR, MemberPermissions(stock = AccessLevel.VIEW, teachers = AccessLevel.VIEW))
        val otherSchoolLibrarian = profile(OrgRole.OTHER, MemberPermissions(stock = AccessLevel.EDIT), schools = listOf("sch_2"))

        assertTrue(ParentBridgeAccessPolicy.canWriteChildSummary(librarian, "sch_1"))
        assertTrue(ParentBridgeAccessPolicy.canWriteChildSummary(academicMgr, "sch_1"))
        assertTrue(ParentBridgeAccessPolicy.canWriteChildSummary(examMgr, "sch_1"))
        assertFalse(ParentBridgeAccessPolicy.canWriteChildSummary(teacherWithStock, "sch_1"))
        assertTrue(ParentBridgeAccessPolicy.canWriteChildSummary(teacherWithMarks, "sch_1"))
        assertFalse(ParentBridgeAccessPolicy.canWriteChildSummary(viewOnly, "sch_1"))
        assertFalse(ParentBridgeAccessPolicy.canWriteChildSummary(otherSchoolLibrarian, "sch_1"))
    }

    @Test
    fun fixedSeedPropertyTest_200RandomStates_alwaysValidAndPiiFree() {
        val rng = Random(20260909L)
        val statuses = ChapterStatus.entries.toTypedArray()
        val loanStatuses = LibraryLoanStatus.entries.toTypedArray()
        val fineStatuses = LibraryFineStatus.entries.toTypedArray()

        repeat(200) { iter ->
            val isLeft = rng.nextInt(6) == 0
            val planCount = rng.nextInt(16)
            val plans = (0 until planCount).map { pIdx ->
                val chCount = rng.nextInt(8)
                val chapters = (0 until chCount).map { cIdx ->
                    chapter(
                        id = "c_${iter}_${pIdx}_$cIdx",
                        order = cIdx + 1,
                        title = "Ch $cIdx ${"हिन्दीपाठ".repeat(rng.nextInt(1, 14))} 9876543210",
                        status = statuses[rng.nextInt(statuses.size)],
                        plannedEnd = if (rng.nextBoolean()) "2026-12-${(10 + rng.nextInt(18))}" else "",
                        teacherNote = "Secret note ${rng.nextInt(1000)} Aadhaar 1234 5678 9012",
                        completedByUid = "uid_secret_$iter"
                    )
                }
                plan(
                    id = "p_${iter}_$pIdx",
                    className = if (rng.nextInt(5) == 0) "6th" else "5th",
                    subjectName = "Subj_${pIdx}_${"नाम".repeat(rng.nextInt(1, 16))}",
                    chapters = chapters
                )
            }

            val loanCount = rng.nextInt(10)
            val loans = (0 until loanCount).map { lIdx ->
                val st = loanStatuses[rng.nextInt(loanStatuses.size)]
                val fineDue = if (rng.nextBoolean()) rng.nextInt(5000).toLong() else 0L
                val finePaid = if (fineDue > 0L) rng.nextInt((fineDue + 1).toInt()).toLong() else 0L
                loan(
                    id = "l_${iter}_$lIdx",
                    bookId = "b_$lIdx",
                    bookTitle = "Book $lIdx ${"पुस्तक".repeat(rng.nextInt(1, 18))} PAN ABCDE1234F",
                    accessionNumber = "ACC-PRIV-$iter-$lIdx",
                    borrowerId = if (rng.nextInt(4) == 0) "stu_other" else "stu_10",
                    borrowerType = if (rng.nextInt(5) == 0) LibraryBorrowerType.STAFF else LibraryBorrowerType.STUDENT,
                    dueDateIso = "2026-12-${(1 + rng.nextInt(28)).toString().padStart(2, '0')}",
                    status = st,
                    fineDuePaise = fineDue,
                    finePaidPaise = finePaid,
                    fineStatus = fineStatuses[rng.nextInt(fineStatuses.size)]
                )
            }

            val built = ChildSummaryEngine.buildSummary(
                baseInput(
                    student = sampleStudent(
                        status = if (isLeft) StudentLifecycle.STATUS_LEFT else StudentLifecycle.STATUS_ACTIVE,
                        leftDate = if (isLeft) "2026-12-01" else ""
                    ),
                    curriculumPlans = plans,
                    libraryLoans = loans
                )
            )

            val res = ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload)
            assertTrue("Iteration $iter failed validation: ${res.failureReasonEn}", res.valid)
            assertTrue("Iteration $iter exceeded 90KB cap: ${built.estimatedBytes}", built.estimatedBytes < ChildSummaryContract.MAX_DOCUMENT_BYTES)
            assertEquals(1, built.payload["schemaVersion"])
            if (isLeft) {
                assertFalse("Iteration $iter LEFT student leaked curriculum", built.payload.containsKey("curriculum"))
                assertFalse("Iteration $iter LEFT student leaked library", built.payload.containsKey("library"))
            }
            assertNoForbiddenKeysRecursively(built.payload)
            val dump = built.payload.toString()
            assertFalse("Iteration $iter leaked accession number", dump.contains("ACC-PRIV-"))
            assertFalse("Iteration $iter leaked teacher note", dump.contains("Secret note"))
            assertFalse("Iteration $iter leaked Aadhaar", dump.contains("1234 5678 9012"))
            assertFalse("Iteration $iter leaked PAN", dump.contains("ABCDE1234F"))
        }
    }

    @Test
    fun fixtureV1RichM9_existsAndIsValidJson() {
        val candidates = listOf(
            File("tests/fixtures/parent-link/v1-rich-m9.json"),
            File("../tests/fixtures/parent-link/v1-rich-m9.json")
        )
        val fixture = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected tests/fixtures/parent-link/v1-rich-m9.json to exist", fixture)
        val text = fixture!!.readText()
        assertTrue(text.contains("\"schemaVersion\": 1"))
        assertTrue(text.contains("\"curriculum\""))
        assertTrue(text.contains("\"library\""))
        assertTrue(text.contains("\"pendingFinePaise\""))
        assertFalse(text.contains("accessionNumber"))
        assertFalse(text.contains("teacherNote"))
        assertFalse(text.contains("completedByUid"))
    }

    private fun assertNoForbiddenKeysRecursively(node: Any?) {
        val forbidden = setOf(
            "teacherNote",
            "completedByUid",
            "updatedByName",
            "accessionNumber",
            "borrowerName",
            "borrowerAdmNo",
            "borrowerId",
            "mobile",
            "secondMobile",
            "aadhaar",
            "pan",
            "salary",
            "fatherName",
            "motherName",
            "address",
            "photoBase64"
        )
        when (node) {
            is Map<*, *> -> {
                for ((k, v) in node) {
                    val key = k.toString()
                    assertFalse("Forbidden key leaked into childSummary: $key", key in forbidden)
                    assertNoForbiddenKeysRecursively(v)
                }
            }
            is List<*> -> node.forEach { assertNoForbiddenKeysRecursively(it) }
        }
    }
}
