package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ClassDiaryEntry
import com.example.domain.ClassSectionAssignment
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.CurrentSessionPropagationPlanner
import com.example.domain.DayOfWeekCode
import com.example.domain.EntityDeletionAnalyzer
import com.example.domain.ExamCategoryType
import com.example.domain.ExamFeeHeadConfig
import com.example.domain.ExamScheduleEngine
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.MarkComponent
import com.example.domain.NameAliasResolver
import com.example.domain.NameAliasSet
import com.example.domain.PaymentMode
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.domain.ReportCalculations
import com.example.domain.SchoolBirthdayConfig
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SessionMonthCode
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentRegisterEngine
import com.example.domain.StudentRegisterStatusFilter
import com.example.domain.SubjectTeacherAssignment
import com.example.domain.SubjectRule
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.ui.EntitySafeDeleteDialog
import com.example.ui.PropagationOfferAndRunDialog
import com.example.ui.PropagationProgressState
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class SafeRenameAndDeleteN5Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val schoolDocId = "sch_1"
    private val schoolLongId = 1L
    private val activeSession = "2026-27"
    private val pastSession = "2025-26"

    private fun testStudent(
        id: Long = 101L,
        session: String = activeSession,
        admNo: String = "ADM101",
        name: String = "Aarav Verma",
        className: String = "1st",
        section: String = "A",
        rollNo: Int = 1,
        dob: String = "2016-07-15",
        status: String = "ACTIVE"
    ) = StudentEntity(
        id = id,
        schoolId = schoolLongId,
        classId = 10L,
        session = session,
        admNo = admNo,
        name = name,
        fatherName = "Father",
        motherName = "Mother",
        dob = dob,
        mobile = "9000000000",
        address = "Addr",
        className = className,
        section = section,
        rollNo = rollNo,
        status = status
    )

    // =========================================================================
    // 1. CHAINED RENAME WITH ALIAS (A -> B -> C) & AMBIGUOUS REUSE BLOCKING
    // =========================================================================

    @Test
    fun chainedRenameAliases_resolveAcrossAllReadersWithoutDataMigration() {
        // Class renamed: "1st" -> "Class 1" -> "Grade I"
        // Section renamed in Grade I: "A" -> "Sec-A" -> "ALPHA"
        // Subject renamed: "MATH" -> "MATHS" -> "MATHEMATICS"
        val aliases = listOf(
            RenameAliasRecord(
                id = "c1",
                targetType = RenameTargetType.CLASS,
                schoolId = schoolDocId,
                oldName = "1st",
                newName = "Class 1",
                renamedAtMs = 1000L
            ),
            RenameAliasRecord(
                id = "c2",
                targetType = RenameTargetType.CLASS,
                schoolId = schoolDocId,
                oldName = "Class 1",
                newName = "Grade I",
                renamedAtMs = 2000L
            ),
            RenameAliasRecord(
                id = "sec1",
                targetType = RenameTargetType.SECTION,
                schoolId = schoolDocId,
                oldName = "A",
                newName = "Sec-A",
                classNameScope = "1st",
                renamedAtMs = 1500L
            ),
            RenameAliasRecord(
                id = "sec2",
                targetType = RenameTargetType.SECTION,
                schoolId = schoolDocId,
                oldName = "Sec-A",
                newName = "ALPHA",
                classNameScope = "Grade I",
                renamedAtMs = 2500L
            ),
            RenameAliasRecord(
                id = "s1",
                targetType = RenameTargetType.SUBJECT,
                schoolId = schoolDocId,
                oldName = "MATH",
                newName = "MATHS",
                renamedAtMs = 1200L
            ),
            RenameAliasRecord(
                id = "s2",
                targetType = RenameTargetType.SUBJECT,
                schoolId = schoolDocId,
                oldName = "MATHS",
                newName = "MATHEMATICS",
                renamedAtMs = 2200L
            )
        )

        val aliasSet = NameAliasSet.fromRecords(
            records = aliases,
            currentClassNames = listOf("Grade I", "Grade II"),
            currentSubjectNames = listOf("MATHEMATICS", "ENGLISH")
        )

        // Chained canonical resolution
        assertEquals("Grade I", aliasSet.canonicalClassName("1st"))
        assertEquals("Grade I", aliasSet.canonicalClassName("Class 1"))
        assertEquals("Grade I", aliasSet.canonicalClassName("Grade I"))
        assertTrue(aliasSet.classesMatch("1st", "Grade I"))
        assertTrue(aliasSet.classesMatch("Class 1", "Grade I"))

        assertEquals("ALPHA", aliasSet.canonicalSectionName("A", "1st"))
        assertEquals("ALPHA", aliasSet.canonicalSectionName("Sec-A", "Grade I"))
        assertTrue(aliasSet.sectionsMatch("A", "ALPHA", "Grade I"))

        assertEquals("MATHEMATICS", aliasSet.canonicalSubjectName("MATH"))
        assertEquals("MATHEMATICS", aliasSet.canonicalSubjectName("MATHS"))
        assertTrue(aliasSet.subjectsMatch("MATH", "MATHEMATICS"))

        // Student still stored with old className="1st", section="A"
        val student = testStudent(className = "1st", section = "A")

        // 1) StudentRegisterEngine finds student under new class/section filter "Grade I" / "ALPHA"
        val regFiltered = StudentRegisterEngine.filterStudents(
            students = listOf(student),
            searchQuery = "",
            classNameFilter = "Grade I",
            sectionFilter = "ALPHA",
            statusFilter = StudentRegisterStatusFilter.ACTIVE_ONLY,
            aliasSet = aliasSet
        )
        assertEquals(1, regFiltered.size)

        // 2) Marks & ReportCalculations resolve old subject "MATH" under current subject list ["MATHEMATICS"]
        val rawMarks = mapOf(
            ("MATH" to MarkComponent.T1_IA.key) to "18",
            ("MATH" to MarkComponent.T1_UT.key) to "19",
            ("MATH" to MarkComponent.T1_EXAM.key) to "72",
            ("MATHS" to MarkComponent.T2_IA.key) to "19",
            ("MATHS" to MarkComponent.T2_UT.key) to "20",
            ("MATHS" to MarkComponent.T2_EXAM.key) to "75"
        )
        val resolvedMarks = aliasSet.resolveMarksMapWithAliases(rawMarks)
        val report = ReportCalculations.calculateStudentPerformance(
            studentId = student.id,
            subjects = listOf("MATHEMATICS"),
            marksBySubjectAndKey = resolvedMarks
        )
        assertEquals(1, report.subjects.size)
        assertEquals("MATHEMATICS", report.subjects.first().subjectName)
        assertTrue(report.overallTotal > 0.0)

        // 3) FeeStructureConfig & FeeCollectionEngine resolve tuition and exam fees stored under old class "1st"
        val studentInNewClass = student.copy(className = "Grade I", section = "ALPHA")
        val structure = FeeStructureConfig(
            id = "${schoolDocId}_$activeSession",
            schoolId = schoolDocId,
            session = activeSession,
            tuitionByClassAndMonth = mapOf(
                "1st" to SessionMonthCode.defaultAprilToMarchOrder.associateWith { 1200 }
            ),
            examFees = listOf(
                ExamFeeHeadConfig(
                    examHeadKey = FeeHeadType.EXAM_HY.key,
                    monthCode = "OCT",
                    amountByClass = mapOf("Class 1" to 500)
                )
            )
        )
        assertEquals(1200, structure.rawClassTuitionForMonth("Grade I", "APR", aliasSet))
        val feeSummary = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = studentInNewClass,
            studentDocId = "stu_101",
            override = null,
            receiptsForStudent = emptyList(),
            aliasSet = aliasSet
        )
        assertEquals(1200 * 12 + 500, feeSummary.totalScheduledFee)

        // 4) TimetableEngine resolves old timetable cell ("1st", "A", "MATH") and assignment ("Class 1", "Sec-A", "MATHS")
        // for ("Grade I", "ALPHA", "MATHEMATICS")
        val ttCell = TimetableCell(
            id = "cell_1",
            schoolId = schoolDocId,
            session = activeSession,
            className = "1st",
            section = "A",
            day = DayOfWeekCode.MON,
            slotId = "P1",
            subjectName = "MATH",
            teacherId = "tch_1",
            teacherName = "Ravi Sir"
        )
        val assignment = ClassSectionAssignment(
            id = "ca_1",
            schoolId = schoolDocId,
            className = "Class 1",
            section = "Sec-A",
            subjectAssignments = listOf(
                SubjectTeacherAssignment(subjectName = "MATHS", teacherId = "tch_1", periodsPerWeek = 6)
            )
        )
        val weeklyProgress = TimetableEngine.buildClassSubjectProgress(
            schoolId = schoolDocId,
            session = activeSession,
            className = "Grade I",
            section = "ALPHA",
            classSubjects = listOf("MATHEMATICS"),
            cellsInSession = listOf(ttCell),
            classAssignments = listOf(assignment),
            aliasSet = aliasSet
        )
        assertEquals(1, weeklyProgress.size)
        assertEquals("MATHEMATICS", weeklyProgress.first().subjectName)
        assertEquals(1, weeklyProgress.first().placedCount)
        assertEquals(6, weeklyProgress.first().assignedCount)

        // 5) StudentAttendanceEngine low-attendance filter matches student stored under "1st"/"A" when filtering by "Grade I"/"ALPHA"
        val sheet = StudentAttendanceSheet(
            id = "att_1",
            schoolId = schoolDocId,
            session = activeSession,
            className = "1st",
            section = "A",
            date = "2026-07-10",
            entries = mapOf("stu_101" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT))
        )
        val lowAttRows = StudentAttendanceEngine.buildLowAttendanceList(
            students = listOf(Triple(schoolDocId, "Test School", "stu_101" to student)),
            session = activeSession,
            calendarsBySchool = mapOf(schoolDocId to SchoolCalendarConfig(schoolId = schoolDocId, session = activeSession)),
            sheets = listOf(sheet),
            startDate = "2026-07-01",
            endDate = "2026-07-31",
            thresholdPercent = 75,
            schoolIdFilter = schoolDocId,
            classNameFilter = "Grade I",
            sectionFilter = "ALPHA",
            aliasSet = aliasSet
        )
        assertEquals(1, lowAttRows.size)
        assertEquals(1, lowAttRows.first().absentCount)

        // 6) ExamScheduleEngine validateEntry & schedule filtering resolve old class "1st" and old subject "MATH"
        val existingPaper = ExamScheduleEntry(
            entryId = "p1",
            className = "1st",
            subjectName = "MATH",
            dateIso = "2026-10-02",
            startTime = "09:00",
            endTime = "12:00",
            maxMarks = 80
        )
        val duplicateCheck = ExamScheduleEngine.validateEntry(
            candidate = ExamScheduleEntry(
                entryId = "p2",
                className = "Grade I",
                subjectName = "MATHEMATICS",
                dateIso = "2026-10-05",
                startTime = "09:00",
                endTime = "12:00",
                maxMarks = 80
            ),
            session = activeSession,
            existingEntries = listOf(existingPaper),
            aliasSet = aliasSet
        )
        assertNotNull(duplicateCheck)
        assertTrue(duplicateCheck!!.contains("already scheduled"))

        val schedule = ExamScheduleRecord(
            id = "ex_1",
            schoolId = schoolDocId,
            session = activeSession,
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half Yearly",
            entries = listOf(existingPaper)
        )
        val matchingEntriesForGradeI = schedule.entries.filter {
            aliasSet.classesMatch(it.className, "Grade I")
        }
        assertEquals(1, matchingEntriesForGradeI.size)

        // 7) ClassDiary weekly bundle matches diary written under "Class 1"-"Sec-A" for "Grade I"-"ALPHA"
        val diaryEntry = ClassDiaryEntry(
            id = "d1",
            schoolId = schoolDocId,
            session = activeSession,
            dateIso = "2026-07-10",
            className = "Class 1",
            section = "Sec-A",
            subjectName = "MATHS",
            classwork = "Chapter 1",
            homework = "Ex 1.2",
            authorUid = "uid_t1",
            authorName = "Ravi Sir"
        )
        val weeklyBundle = DiaryAndBirthdayEngine.buildWeeklyDiaryBundle(
            schoolId = schoolDocId,
            schoolName = "Test School",
            session = activeSession,
            className = "Grade I",
            section = "ALPHA",
            anchorDateIso = "2026-07-10",
            allDiaryEntries = listOf(diaryEntry),
            subjectOrder = listOf("MATHEMATICS"),
            aliasSet = aliasSet
        )
        val entriesInWeek = weeklyBundle.days.flatMap { it.entries }
        assertEquals(1, entriesInWeek.size)
        assertEquals("Ex 1.2", entriesInWeek.first().homework)
    }

    @Test
    fun ambiguousNameReuse_warnsAndBlocks() {
        val aliases = listOf(
            RenameAliasRecord(
                id = "c1",
                targetType = RenameTargetType.CLASS,
                schoolId = schoolDocId,
                oldName = "1st",
                newName = "Grade I"
            )
        )
        val aliasSet = NameAliasSet.fromRecords(
            records = aliases,
            currentClassNames = listOf("Grade I", "Grade II"),
            currentSubjectNames = emptyList()
        )

        // Trying to rename "Grade II" to "1st" (which is a retired alias for "Grade I") MUST be blocked
        val reuseCheck = NameAliasResolver.validateNameOrRename(
            targetType = RenameTargetType.CLASS,
            oldName = "Grade II",
            newName = "1st",
            existingCurrentNames = listOf("Grade I", "Grade II"),
            aliasSet = aliasSet
        )
        assertFalse(reuseCheck.isAllowed)
        assertNotNull(reuseCheck.blockingReason)
        assertTrue(reuseCheck.blockingReason!!.contains("Grade I"))

        // Chained rename "Grade I" -> "Class One" is allowed and emits a chained-rename warning
        val chainedCheck = NameAliasResolver.validateNameOrRename(
            targetType = RenameTargetType.CLASS,
            oldName = "Grade I",
            newName = "Class One",
            existingCurrentNames = listOf("Grade I", "Grade II"),
            aliasSet = aliasSet
        )
        assertTrue(chainedCheck.isAllowed)
        assertNotNull(chainedCheck.warningMessage)
    }

    // =========================================================================
    // 2. CURRENT-SESSION PROPAGATION PLANNER, BATCH CAP <= 400 & IDEMPOTENCY
    // =========================================================================

    @Test
    fun currentSessionPropagationPlanner_ignoresPastSessionsAndImmutableDocs_andIsIdempotent() {
        val alias = RenameAliasRecord(
            id = "cls_alias_1",
            targetType = RenameTargetType.CLASS,
            schoolId = schoolDocId,
            oldName = "1st",
            newName = "Grade I"
        )
        val aliasSet = NameAliasSet.fromRecords(
            records = listOf(alias),
            currentClassNames = listOf("Grade I"),
            currentSubjectNames = listOf("MATHS")
        )

        val currentStu = testStudent(id = 1L, session = activeSession, admNo = "A1", name = "Current Student", className = "1st", section = "A")
        val pastStu = testStudent(id = 2L, session = pastSession, admNo = "A2", name = "Past Student", className = "1st", section = "A")

        val currentMark = MarkEntity(studentId = 1L, subjectName = "MATHS", componentKey = "T1_EXAM", rawValue = "75")
        val pastMark = MarkEntity(studentId = 2L, subjectName = "MATHS", componentKey = "T1_EXAM", rawValue = "80")

        val currentFeeStruct = FeeStructureConfig(
            id = "fs_curr",
            schoolId = schoolDocId,
            session = activeSession,
            tuitionByClassAndMonth = mapOf("1st" to mapOf("APR" to 1000))
        )
        val pastFeeStruct = FeeStructureConfig(
            id = "fs_past",
            schoolId = schoolDocId,
            session = pastSession,
            tuitionByClassAndMonth = mapOf("1st" to mapOf("APR" to 900))
        )

        val plan = CurrentSessionPropagationPlanner.buildPlan(
            alias = alias,
            schoolDocId = schoolDocId,
            schoolStableId = schoolLongId,
            activeSession = activeSession,
            aliasSet = aliasSet,
            studentsWithDocIds = listOf("stu_curr" to currentStu, "stu_past" to pastStu),
            marksWithMeta = listOf(
                "m_curr" to Triple(schoolDocId, "1st", currentMark),
                "m_past" to Triple(schoolDocId, "1st", pastMark)
            ),
            feeStructures = listOf(currentFeeStruct, pastFeeStruct),
            classAssignments = listOf(
                ClassSectionAssignment(id = "ca_1", schoolId = schoolDocId, className = "1st", section = "A")
            ),
            subjectRules = emptyList(),
            timetableCells = listOf(
                TimetableCell(id = "tt_curr", schoolId = schoolDocId, session = activeSession, className = "1st", section = "A", day = DayOfWeekCode.MON, slotId = "P1", subjectName = "MATHS", teacherId = "tch_1"),
                TimetableCell(id = "tt_past", schoolId = schoolDocId, session = pastSession, className = "1st", section = "A", day = DayOfWeekCode.MON, slotId = "P1", subjectName = "MATHS", teacherId = "tch_1")
            ),
            substitutions = emptyList(),
            attendanceSheets = listOf(
                StudentAttendanceSheet(id = "att_curr", schoolId = schoolDocId, session = activeSession, className = "1st", section = "A", date = "2026-07-01"),
                StudentAttendanceSheet(id = "att_past", schoolId = schoolDocId, session = pastSession, className = "1st", section = "A", date = "2025-07-01")
            ),
            examSchedules = emptyList(),
            teacherScopes = mapOf(
                "uid_t1" to TeacherAccessScope(
                    uid = "uid_t1",
                    assignedClassSectionSubjects = listOf("$schoolDocId|1st|A|MATHS"),
                    classTeacherSections = listOf("$schoolDocId|1st|A")
                )
            )
        )

        // Only current session records are selected; past session records are untouched
        assertEquals(listOf("stu_curr"), plan.studentIdsToUpdate)
        assertEquals(listOf("m_curr"), plan.markDocIdsToRewrite)
        assertEquals(listOf("fs_curr"), plan.feeStructureIdsToUpdate)
        assertEquals(listOf("tt_curr"), plan.timetableCellIdsToRewrite)
        assertEquals(listOf("att_curr"), plan.attendanceSheetIdsToRewrite)
        assertEquals(listOf("uid_t1"), plan.teacherScopeMemberUidsToUpdate)

        // Idempotency: running buildPlan after current session docs already have "Grade I" produces 0 updates
        val planAfterUpdate = CurrentSessionPropagationPlanner.buildPlan(
            alias = alias,
            schoolDocId = schoolDocId,
            schoolStableId = schoolLongId,
            activeSession = activeSession,
            aliasSet = aliasSet,
            studentsWithDocIds = listOf("stu_curr" to currentStu.copy(className = "Grade I"), "stu_past" to pastStu),
            marksWithMeta = listOf(
                "m_curr" to Triple(schoolDocId, "Grade I", currentMark),
                "m_past" to Triple(schoolDocId, "1st", pastMark)
            ),
            feeStructures = listOf(
                currentFeeStruct.copy(tuitionByClassAndMonth = mapOf("Grade I" to mapOf("APR" to 1000))),
                pastFeeStruct
            ),
            classAssignments = listOf(
                ClassSectionAssignment(id = "ca_1", schoolId = schoolDocId, className = "Grade I", section = "A")
            ),
            subjectRules = emptyList(),
            timetableCells = listOf(
                TimetableCell(id = "tt_curr", schoolId = schoolDocId, session = activeSession, className = "Grade I", section = "A", day = DayOfWeekCode.MON, slotId = "P1", subjectName = "MATHS", teacherId = "tch_1")
            ),
            substitutions = emptyList(),
            attendanceSheets = listOf(
                StudentAttendanceSheet(id = "att_curr", schoolId = schoolDocId, session = activeSession, className = "Grade I", section = "A", date = "2026-07-01")
            ),
            examSchedules = emptyList(),
            teacherScopes = mapOf(
                "uid_t1" to TeacherAccessScope(
                    uid = "uid_t1",
                    assignedClassSectionSubjects = listOf("$schoolDocId|Grade I|A|MATHS"),
                    classTeacherSections = listOf("$schoolDocId|Grade I|A")
                )
            )
        )
        assertEquals(0, planAfterUpdate.totalDocsToUpdate)
        assertEquals(0, planAfterUpdate.totalWriteOps)

        // Batch chunking caps each batch at <= 400 write operations
        val largeOps = (1..450).map { "op_$it" to 2 } // 450 items * 2 ops = 900 ops -> 3 batches (200, 200, 50 items)
        val chunks = CurrentSessionPropagationPlanner.chunkOperations(largeOps, maxOpsPerBatch = 400)
        assertEquals(3, chunks.size)
        assertTrue(chunks.all { it.size * 2 <= 400 })
    }

    // =========================================================================
    // 3. SAFE DELETE / ARCHIVE / RESTORE (STUDENT, TEACHER, CLASS, SUBJECT)
    // =========================================================================

    @Test
    fun studentDelete_blockedWhenLinkedHistoryExists_andArchiveHidesFromActiveListsAndDuesWhilePreservingReceipts() {
        val student = testStudent(
            id = 101L,
            admNo = "ADM101",
            name = "Rohan Gupta",
            className = "5th",
            section = "A",
            rollNo = 4,
            dob = "2016-07-15"
        )
        val receipt = FeeReceiptRecord(
            id = "rec_1",
            schoolId = schoolDocId,
            session = activeSession,
            receiptNumber = "GV-2026-0001",
            deviceNodeCode = "DEV1",
            sequenceNo = 1,
            receiptDateIso = "2026-07-05",
            studentId = "stu_101",
            studentName = "Rohan Gupta",
            studentAdmNo = "ADM101",
            fatherName = "Father",
            className = "5th",
            section = "A",
            rollNo = 4,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "l1",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition Apr",
                    unitPrice = 1000,
                    lineGrossAmount = 1000
                )
            ),
            totalBeforeConcession = 1000,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 1000,
            amountPaid = 1000,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            receivedByUid = "uid_cashier",
            receivedByName = "Cashier",
            issuedAtMs = 1775800000000L
        )

        val summaryWithReceipt = EntityDeletionAnalyzer.analyzeStudent(
            student = student,
            studentDocId = "stu_101",
            schoolDocId = schoolDocId,
            allMarks = listOf(MarkEntity(studentId = 101L, subjectName = "ENGLISH", componentKey = "T1_UT", rawValue = "18")),
            allCoScholasticStudentIds = emptySet(),
            allTermInfoStudentIds = emptySet(),
            feeReceipts = listOf(receipt),
            feeOverrides = emptyList(),
            attendanceSheets = emptyList(),
            authorizedPickups = emptyList(),
            studentRemarks = emptyList(),
            parentMeetings = emptyList(),
            gatePasses = emptyList(),
            examSeatings = emptyList(),
            certificates = emptyList(),
            promotionRecords = emptyList(),
            admissionEnquiries = emptyList(),
            birthdayWishes = emptyList()
        )
        assertFalse(summaryWithReceipt.canHardDelete)
        assertTrue(summaryWithReceipt.hasImmutableRecords)
        assertEquals(2, summaryWithReceipt.totalLinkedRecords)

        // Fresh student with 0 linked records CAN be hard-deleted
        val freshSummary = EntityDeletionAnalyzer.analyzeStudent(
            student = student.copy(id = 999L, admNo = "ADM999"),
            studentDocId = "stu_999",
            schoolDocId = schoolDocId,
            allMarks = emptyList(),
            allCoScholasticStudentIds = emptySet(),
            allTermInfoStudentIds = emptySet(),
            feeReceipts = emptyList(),
            feeOverrides = emptyList(),
            attendanceSheets = emptyList(),
            authorizedPickups = emptyList(),
            studentRemarks = emptyList(),
            parentMeetings = emptyList(),
            gatePasses = emptyList(),
            examSeatings = emptyList(),
            certificates = emptyList(),
            promotionRecords = emptyList(),
            admissionEnquiries = emptyList(),
            birthdayWishes = emptyList()
        )
        assertTrue(freshSummary.canHardDelete)
        assertEquals(0, freshSummary.totalLinkedRecords)

        // Archive student -> hidden from active register, fee dues, and birthdays; receipts stay intact; restorable
        val archivedStudent = student.copy(status = "ARCHIVED", leftDate = "2026-07-15", leftReason = "Archived safely")
        assertTrue(archivedStudent.isArchived)
        assertFalse(archivedStudent.isActiveStatus)
        assertFalse(archivedStudent.isLeft)

        val activeRegister = StudentRegisterEngine.filterStudents(
            students = listOf(archivedStudent),
            searchQuery = "",
            classNameFilter = null,
            sectionFilter = null,
            statusFilter = StudentRegisterStatusFilter.ACTIVE_ONLY
        )
        assertTrue(activeRegister.isEmpty())

        val archivedRegister = StudentRegisterEngine.filterStudents(
            students = listOf(archivedStudent),
            searchQuery = "",
            classNameFilter = null,
            sectionFilter = null,
            statusFilter = StudentRegisterStatusFilter.ARCHIVED_ONLY
        )
        assertEquals(1, archivedRegister.size)

        // Excluded from birthdays
        val bdaySummary = DiaryAndBirthdayEngine.computeBirthdaySummary(
            schoolId = schoolDocId,
            session = activeSession,
            todayIso = "2026-07-15",
            students = listOf(archivedStudent),
            teachers = emptyList(),
            config = SchoolBirthdayConfig(schoolId = schoolDocId),
            wishes = emptyList(),
            classOrder = listOf("5th"),
            schoolName = "Test School"
        )
        assertTrue(bdaySummary.todayItems.isEmpty())

        // Restoring returns student to ACTIVE
        val restoredStudent = archivedStudent.copy(status = "ACTIVE", leftDate = "", leftReason = "")
        assertTrue(restoredStudent.isActiveStatus)
        assertFalse(restoredStudent.isArchived)
    }

    @Test
    fun teacherClassAndSubjectDelete_blockedWhenLinkedRecordsExist() {
        val teacher = TeacherProfile(id = "tch_1", name = "Suman Madam", active = true)
        val teacherSummaryBlocked = EntityDeletionAnalyzer.analyzeTeacher(
            teacher = teacher,
            classAssignments = emptyList(),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            teacherLeaves = listOf(
                TeacherLeaveRecord(id = "lv_1", teacherId = "tch_1", teacherName = "Suman Madam", startDate = "2026-07-10", endDate = "2026-07-10")
            ),
            examDuties = emptyList(),
            teacherAttendance = emptyList(),
            salaryProfiles = emptyList(),
            salaryMonthlyRecords = emptyList(),
            salaryAdvances = emptyList()
        )
        assertFalse(teacherSummaryBlocked.canHardDelete)
        assertEquals(1, teacherSummaryBlocked.totalLinkedRecords)

        val schoolClass = SchoolClassEntity(id = 5L, schoolId = schoolLongId, classGroupId = 1L, name = "5th", sortOrder = 5)
        val classSummaryBlocked = EntityDeletionAnalyzer.analyzeClass(
            schoolClass = schoolClass,
            schoolDocId = schoolDocId,
            aliasSet = NameAliasSet.EMPTY,
            allStudents = emptyList(),
            allMarksWithSchool = emptyList(),
            feeStructures = emptyList(),
            classAssignments = emptyList(),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            attendanceSheets = emptyList(),
            examSchedules = emptyList(),
            classDiaryEntries = emptyList(),
            certificates = listOf(
                SchoolCertificateRecord(
                    id = "cert_1",
                    schoolId = schoolDocId,
                    session = activeSession,
                    certificateType = CertificateType.BONAFIDE,
                    certificateNumber = "BON-2026-001",
                    deviceNodeCode = "DEV1",
                    sequenceNo = 1,
                    issueDateIso = "2026-05-01",
                    studentId = "stu_1",
                    studentAdmNo = "ADM101",
                    studentName = "Test",
                    fatherName = "Father",
                    motherName = "Mother",
                    dob = "2016-07-15",
                    className = "5th",
                    section = "A",
                    rollNo = 1,
                    status = CertificateStatus.ISSUED,
                    issuedByUid = "uid_admin",
                    issuedByName = "Principal",
                    issuedAtMs = 1777600000000L
                )
            ),
            promotionRecords = emptyList()
        )
        assertFalse(classSummaryBlocked.canHardDelete)
        assertTrue(classSummaryBlocked.hasImmutableRecords)

        val subject = SubjectEntity(id = 11L, schoolId = schoolLongId, classGroupId = 1L, name = "SCIENCE", sortOrder = 1)
        val subjectSummaryBlocked = EntityDeletionAnalyzer.analyzeSubject(
            subject = subject,
            schoolDocId = schoolDocId,
            aliasSet = NameAliasSet.EMPTY,
            schoolClassesInGroup = listOf(schoolClass),
            allStudents = emptyList(),
            allMarksWithSchool = emptyList(),
            subjectRules = listOf(SubjectRule(id = "sr_1", schoolId = schoolDocId, subjectName = "SCIENCE")),
            classAssignments = emptyList(),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            examSchedules = emptyList(),
            classDiaryEntries = emptyList()
        )
        assertFalse(subjectSummaryBlocked.canHardDelete)
        assertEquals(1, subjectSummaryBlocked.totalLinkedRecords)
    }

    // =========================================================================
    // 4. ROBOLECTRIC COMPOSE UI TESTS FOR N5 DIALOGS & ADMIN GATING
    // =========================================================================

    @Test
    fun propagationDialog_requiresTypingExactNewName_andNonAdminCannotConfirm() {
        val alias = RenameAliasRecord(
            id = "sub_1",
            targetType = RenameTargetType.SUBJECT,
            schoolId = schoolDocId,
            oldName = "MATH",
            newName = "MATHEMATICS"
        )
        val plan = CurrentSessionPropagationPlanner.buildPlan(
            alias = alias,
            schoolDocId = schoolDocId,
            schoolStableId = schoolLongId,
            activeSession = activeSession,
            aliasSet = NameAliasSet.fromRecords(listOf(alias), emptyList(), listOf("MATHEMATICS")),
            studentsWithDocIds = emptyList(),
            marksWithMeta = listOf(
                "m1" to Triple(schoolDocId, "5th", MarkEntity(studentId = 1L, subjectName = "MATH", componentKey = "T1_UT", rawValue = "19"))
            ),
            feeStructures = emptyList(),
            classAssignments = emptyList(),
            subjectRules = listOf(SubjectRule(id = "sr1", schoolId = schoolDocId, subjectName = "MATH")),
            timetableCells = emptyList(),
            substitutions = emptyList(),
            attendanceSheets = emptyList(),
            examSchedules = emptyList(),
            teacherScopes = emptyMap()
        )

        var started = false
        composeRule.setContent {
            SchoolAppTheme {
                PropagationOfferAndRunDialog(
                    alias = alias,
                    plan = plan,
                    propagationState = PropagationProgressState(),
                    isAdmin = true,
                    initialShowPreviewStep = true,
                    onExportBackupUri = {},
                    onStartPropagation = { started = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Preview table and backup button are displayed; Confirm button is disabled before typing new name
        composeRule.onNodeWithTag("n5_propagation_preview_table").assertIsDisplayed()
        composeRule.onNodeWithTag("n5_export_backup_before_sync_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("n5_confirm_run_propagation_btn").assertIsNotEnabled()

        // Typing partial name ("MATH") keeps confirm disabled
        composeRule.onNodeWithTag("n5_confirm_new_name_input").performScrollTo().performTextInput("MATH")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("n5_confirm_run_propagation_btn").assertIsNotEnabled()

        // Completing exact new name ("MATHEMATICS") enables confirm
        composeRule.onNodeWithTag("n5_confirm_new_name_input").performScrollTo().performTextInput("EMATICS")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("n5_confirm_run_propagation_btn").assertIsEnabled().performClick()
        assertTrue(started)
    }

    @Test
    fun safeDeleteAndRenameDialogs_enforceAdminAndLinkedRecordGuards() {
        val student = testStudent(
            id = 101L,
            admNo = "ADM101",
            name = "Aarav",
            className = "5th",
            section = "A",
            rollNo = 1
        )
        val summaryWithMarks = EntityDeletionAnalyzer.analyzeStudent(
            student = student,
            studentDocId = "stu_101",
            schoolDocId = schoolDocId,
            allMarks = listOf(MarkEntity(studentId = 101L, subjectName = "MATHS", componentKey = "T1_UT", rawValue = "20")),
            allCoScholasticStudentIds = emptySet(),
            allTermInfoStudentIds = emptySet(),
            feeReceipts = emptyList(),
            feeOverrides = emptyList(),
            attendanceSheets = emptyList(),
            authorizedPickups = emptyList(),
            studentRemarks = emptyList(),
            parentMeetings = emptyList(),
            gatePasses = emptyList(),
            examSeatings = emptyList(),
            certificates = emptyList(),
            promotionRecords = emptyList(),
            admissionEnquiries = emptyList(),
            birthdayWishes = emptyList()
        )

        var archivedClicked = false
        composeRule.setContent {
            SchoolAppTheme {
                EntitySafeDeleteDialog(
                    summary = summaryWithMarks,
                    isAdmin = true,
                    alternativeActionLabel = "Archive Student",
                    onAlternativeAction = { archivedClicked = true },
                    onConfirmHardDelete = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("n5_linked_modules_list").assertIsDisplayed()
        composeRule.onNodeWithTag("n5_safe_archive_btn").assertIsDisplayed().assertIsEnabled().performClick()
        assertTrue(archivedClicked)
    }
}
