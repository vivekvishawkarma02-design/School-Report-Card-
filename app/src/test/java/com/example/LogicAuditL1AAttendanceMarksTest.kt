package com.example

import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.CalendarHoliday
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryEngine
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamFeeHeadConfig
import com.example.domain.ExamType
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeePolicyConfig
import com.example.domain.FeePolicyEngine
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeStructureConfig
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MarkComponent
import com.example.domain.NameAliasSet
import com.example.domain.PaymentMode
import com.example.domain.PendingMarksEngine
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.domain.ReportCalculations
import com.example.domain.ResultStatus
import com.example.domain.SchoolAcademicBundleForPending
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentLifecycle
import com.example.domain.TodayHomeEngine
import com.example.domain.WorkingDayExceptionEntry
import com.example.util.BackupAndCsvManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.random.Random

/**
 * TASK L1-A — Areas B (Attendance & Leave), C (Marks/Grades/Results), and D (ChildSummaryEngine parity)
 * regression tests, fixed-seed property tests, and fixed-fixture cross-check test.
 */
class LogicAuditL1AAttendanceMarksTest {

    private val schoolId = "sch_l1a"
    private val session = "2026-2027"

    private fun makeCalendar(
        holidays: List<CalendarHoliday> = emptyList(),
        workingExceptions: List<String> = emptyList()
    ): SchoolCalendarConfig = SchoolCalendarConfig(
        schoolId = schoolId,
        session = session,
        workingDays = listOf(
            DayOfWeekCode.MON,
            DayOfWeekCode.TUE,
            DayOfWeekCode.WED,
            DayOfWeekCode.THU,
            DayOfWeekCode.FRI,
            DayOfWeekCode.SAT
        ),
        holidays = holidays,
        workingDayExceptions = workingExceptions.map { WorkingDayExceptionEntry("wex_$it", it) },
        term1StartDate = "2026-04-01",
        term1EndDate = "2026-09-30",
        term2StartDate = "2026-10-01",
        term2EndDate = "2027-03-31"
    )

    private fun makeStudent(
        id: Long = 1L,
        admNo: String = "ADM-101",
        name: String = "Aarav Sharma",
        className: String = "5th",
        section: String = "A",
        admissionDate: String = "",
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = ""
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = admNo,
        name = name,
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-05-10",
        mobile = "9876543210",
        address = "Main Road",
        className = className,
        section = section,
        rollNo = id.toInt(),
        admissionDate = admissionDate,
        status = status,
        leftDate = leftDate
    )

    private fun makeSheet(
        date: String,
        entries: Map<String, StudentAttendanceEntry>,
        section: String = "A",
        idSuffix: String = "",
        editedAtMs: Long = 1000L
    ): StudentAttendanceSheet = StudentAttendanceSheet(
        id = "att_${date}_$section$idSuffix",
        schoolId = schoolId,
        session = session,
        className = "5th",
        section = section,
        date = date,
        entries = entries,
        clientEditedAtMs = editedAtMs
    )

    @Test
    fun b1_istCalendarDayNeverOffByOneNearMidnightRegardlessOfJvmTimezone() {
        val originalTz = TimeZone.getDefault()
        // 2026-04-15 19:00:00 UTC == 2026-04-16 00:30:00 IST (already April 16 in India!)
        val utcCal = java.util.GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, 3, 15, 19, 0, 0)
        }
        val instantMs = utcCal.timeInMillis

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals("2026-04-16", LeaveSubDateUtils.todayIsoDate(instantMs))
            assertEquals("2026-04-17", TodayHomeEngine.addDaysToIso("2026-04-16", 1))
            assertEquals(29, SchoolCalendarEngine.daysInMonth(2024, 2))
            assertEquals(28, SchoolCalendarEngine.daysInMonth(2026, 2))

            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals("2026-04-16", LeaveSubDateUtils.todayIsoDate(instantMs))
            assertEquals("2026-04-15", LeaveSubDateUtils.addDays("2026-04-16", -1))

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            assertEquals("2026-04-16", LeaveSubDateUtils.todayIsoDate(instantMs))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun b2_midMonthJoinLeftCutoffDuplicateSheetsAndLowAttendanceExclusion() {
        val calendar = makeCalendar() // Sunday off; 2026-04-01 (Wed) to 2026-04-10 (Fri) -> 9 working days (Apr 5 is Sun)

        // (1) Mid-month joiner (admitted 2026-04-06 Mon): working days Apr 6..Apr 10 = 5 (not 9!)
        val midJoiner = makeStudent(id = 1L, name = "Mid Joiner", admissionDate = "2026-04-06")
        val midSheets = listOf("2026-04-06", "2026-04-07", "2026-04-08", "2026-04-09", "2026-04-10").map { d ->
            makeSheet(d, mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)))
        }
        val midComp = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = "stu_1",
            schoolId = schoolId,
            session = session,
            calendar = calendar,
            sheets = midSheets,
            startDate = "2026-04-01",
            endDate = "2026-04-10",
            admissionDateRaw = midJoiner.admissionDate
        )
        assertEquals(5, midComp.totalWorkingDays)
        assertEquals(5, midComp.roundedDaysPresent)
        assertEquals(100.0, midComp.attendancePercent, 0.01)

        // (2) Duplicate sheets on same date must deduplicate (keeping latest edit) and NEVER exceed 100%
        val dupSheets = listOf(
            makeSheet("2026-04-06", mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT)), section = "A", idSuffix = "_old", editedAtMs = 100L),
            makeSheet("2026-04-06", mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)), section = "B", idSuffix = "_new", editedAtMs = 500L)
        )
        val dupComp = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = "stu_1",
            schoolId = schoolId,
            session = session,
            calendar = calendar,
            sheets = dupSheets,
            startDate = "2026-04-06",
            endDate = "2026-04-06"
        )
        assertEquals(1, dupComp.markedDays)
        assertEquals(1, dupComp.presentCount)
        assertEquals(0, dupComp.absentCount)
        assertTrue(dupComp.attendancePercent <= 100.0)

        // (3) LEFT student cutoff on leftDate (2026-04-04 Sat) ignores sheets after leaving & is excluded from Low Attendance list
        val leftStudent = makeStudent(
            id = 2L,
            name = "Left Kid",
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-04-04"
        )
        val leftSheets = listOf(
            makeSheet("2026-04-01", mapOf("stu_2" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT))),
            makeSheet("2026-04-02", mapOf("stu_2" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT))),
            makeSheet("2026-04-08", mapOf("stu_2" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT))) // after leftDate!
        )
        val leftComp = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = "stu_2",
            schoolId = schoolId,
            session = session,
            calendar = calendar,
            sheets = leftSheets,
            startDate = "2026-04-01",
            endDate = "2026-04-10",
            leftDateRaw = leftStudent.leftDate,
            isLeft = true
        )
        assertEquals(4, leftComp.totalWorkingDays) // Apr 1, 2, 3, 4
        assertEquals(0, leftComp.presentCount)
        assertEquals(2, leftComp.absentCount)

        val lowList = StudentAttendanceEngine.buildLowAttendanceList(
            students = listOf(
                Triple(schoolId, "Demo School", "stu_1" to midJoiner),
                Triple(schoolId, "Demo School", "stu_2" to leftStudent)
            ),
            session = session,
            calendarsBySchool = mapOf(schoolId to calendar),
            sheets = midSheets + leftSheets,
            startDate = "2026-04-01",
            endDate = "2026-04-10",
            thresholdPercent = 75
        )
        assertFalse("LEFT student must not appear in Low Attendance alerts", lowList.any { it.studentDocId == "stu_2" })
    }

    @Test
    fun b3_attendanceHolidaysHalfDaysZeroWorkingDaysAndLeaveEdgeDates() {
        // Holiday on 2026-04-06 (Mon), Sunday on 2026-04-05, Working-day exception on Sunday 2026-04-05!
        val cal = makeCalendar(
            holidays = listOf(CalendarHoliday(id = "h1", name = "Festival", startDate = "2026-04-06", endDate = "2026-04-06")),
            workingExceptions = listOf("2026-04-05")
        )
        assertTrue(SchoolCalendarEngine.isWorkingDay(cal, "2026-04-05")) // exception overrides Sunday
        assertFalse(SchoolCalendarEngine.isWorkingDay(cal, "2026-04-06")) // holiday is non-working

        // Zero working days range (single holiday day) -> 0.0% without NaN/Infinity
        val zeroDay = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = "stu_1",
            schoolId = schoolId,
            session = session,
            calendar = cal,
            sheets = listOf(makeSheet("2026-04-06", mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)))),
            startDate = "2026-04-06",
            endDate = "2026-04-06"
        )
        assertEquals(0, zeroDay.totalWorkingDays)
        assertEquals(0.0, zeroDay.attendancePercent, 0.0)
        assertFalse(zeroDay.attendancePercent.isNaN())

        // Half-days: 2 half-days = 1.0 rounded present; 1 half-day = 0.5 -> rounds half-up to 1
        val twoHalfDays = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = "stu_1",
            schoolId = schoolId,
            session = session,
            calendar = cal,
            sheets = listOf(
                makeSheet("2026-04-07", mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY))),
                makeSheet("2026-04-08", mapOf("stu_1" to StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY)))
            ),
            startDate = "2026-04-07",
            endDate = "2026-04-08"
        )
        assertEquals(1.0, twoHalfDays.rawDaysPresent, 0.001)
        assertEquals(1, twoHalfDays.roundedDaysPresent)

        // Leave date utilities: leap year, non-leap year, reversed range, year rollover
        assertTrue(LeaveSubDateUtils.isValidIsoDate("2024-02-29"))
        assertFalse(LeaveSubDateUtils.isValidIsoDate("2026-02-29"))
        assertEquals("2027-01-01", LeaveSubDateUtils.addDays("2026-12-31", 1))
        assertTrue(LeaveSubDateUtils.enumerateDateRange("2026-04-10", "2026-04-05").isEmpty())
    }

    @Test
    fun c1_gradeBoundariesAndConsistentHalfUpPercentRounding() {
        // 32.5% and 32.99% MUST get Grade E (never Grade D contradicting FAIL!)
        assertEquals("E", ReportCalculations.calculateGrade(0.0).grade)
        assertEquals("E", ReportCalculations.calculateGrade(32.5).grade)
        assertEquals("E", ReportCalculations.calculateGrade(32.99).grade)
        assertEquals("D", ReportCalculations.calculateGrade(33.0).grade)
        assertEquals("D", ReportCalculations.calculateGrade(40.0).grade)
        assertEquals("D", ReportCalculations.calculateGrade(40.4).grade)
        assertEquals("C2", ReportCalculations.calculateGrade(40.5).grade)
        assertEquals("C2", ReportCalculations.calculateGrade(41.0).grade)
        assertEquals("A2", ReportCalculations.calculateGrade(90.0).grade)
        assertEquals("A2", ReportCalculations.calculateGrade(90.4).grade)
        assertEquals("A1", ReportCalculations.calculateGrade(90.5).grade)
        assertEquals("A1", ReportCalculations.calculateGrade(91.0).grade)
        assertEquals("A1", ReportCalculations.calculateGrade(100.0).grade)

        // Consistent HALF_UP 2-decimal rounding (unlike banker's round which rounds 12.345 -> 12.34)
        assertEquals(12.35, ReportCalculations.roundTo2Decimals(12.345), 0.0001)
        assertEquals(12.34, ReportCalculations.roundTo2Decimals(12.344), 0.0001)
        assertEquals(66.67, ReportCalculations.calculatePercentage(2.0, 3.0), 0.0001)

        // Report card consistency: 65 / 200 = 32.5% => FAIL AND Grade E
        val perf = ReportCalculations.calculateStudentPerformance(
            studentId = 1L,
            subjects = listOf("MATHS"),
            marksBySubjectAndKey = mapOf(
                ("MATHS" to MarkComponent.T1_EXAM.key) to "32.5",
                ("MATHS" to MarkComponent.T2_EXAM.key) to "32.5"
            ),
            passPercent = 33
        )
        assertEquals(32.5, perf.overallPercentage, 0.001)
        assertEquals(ResultStatus.FAIL, perf.overallResult)
        assertEquals("E", perf.overallGrade)
    }

    @Test
    fun c2_marksClampedOnMaxMarksChangeAbsentVsZeroAndRankTies() {
        // Max marks reduced on T1_UT from 20 -> 10 while stored mark is "18" -> clamped to 10 (100%, never 180%!)
        val single = ReportCalculations.calculateSingleExamReport(
            examType = ExamType.UT1,
            subjects = listOf("MATHS", "ENGLISH"),
            marksBySubjectAndKey = mapOf(
                ("MATHS" to MarkComponent.T1_UT.key) to "18",
                ("ENGLISH" to MarkComponent.T1_UT.key) to "AB"
            ),
            componentMaxOverrides = mapOf(MarkComponent.T1_UT.key to 10)
        )
        assertEquals(10.0, single.rows[0].obtained, 0.001)
        assertEquals(0.0, single.rows[1].obtained, 0.001)
        assertTrue(single.rows[1].hasEntry) // AB counts as entered, not blank
        assertEquals(50.0, single.percentage, 0.001)

        // Rank ties: competition ranking 1, 1, 3 (within T1_EXAM max 60)
        val r1 = ReportCalculations.calculateStudentPerformance(1L, listOf("MATHS"), mapOf(("MATHS" to MarkComponent.T1_EXAM.key) to "55"))
        val r2 = ReportCalculations.calculateStudentPerformance(2L, listOf("MATHS"), mapOf(("MATHS" to MarkComponent.T1_EXAM.key) to "55"))
        val r3 = ReportCalculations.calculateStudentPerformance(3L, listOf("MATHS"), mapOf(("MATHS" to MarkComponent.T1_EXAM.key) to "45"))
        val ranks = ReportCalculations.calculateClassRanks(listOf(r1, r2, r3))
        assertEquals(1, ranks[1L])
        assertEquals(1, ranks[2L])
        assertEquals(3, ranks[3L])
    }

    @Test
    fun c3_pendingMarksDeduplicatesCanonicalSubjectsAndCountsAbsentAsEntered() {
        val st = makeStudent(id = 11L, className = "5th", section = "A")
        val aliases = NameAliasSet(
            aliases = listOf(
                RenameAliasRecord(
                    id = "a1",
                    targetType = RenameTargetType.SUBJECT,
                    schoolId = schoolId,
                    oldName = "Maths",
                    newName = "Mathematics",
                    renamedAtMs = 100L
                ),
                RenameAliasRecord(
                    id = "a2",
                    targetType = RenameTargetType.SUBJECT,
                    schoolId = schoolId,
                    oldName = "Math",
                    newName = "Mathematics",
                    renamedAtMs = 200L
                )
            )
        )
        val bundle = SchoolAcademicBundleForPending(
            schoolDocId = schoolId,
            schoolName = "Demo School",
            students = listOf(st),
            subjectsByClass = mapOf("5th" to listOf("Maths", "Mathematics", " maths ", "English")),
            marks = listOf(
                // AB counts as entered for Mathematics UT1!
                MarkEntity(studentId = 11L, subjectName = " math ", componentKey = MarkComponent.T1_UT.key, rawValue = "AB")
            )
        )
        val pending = PendingMarksEngine.computePendingItems(
            bundles = listOf(bundle),
            session = session,
            classAssignments = emptyList(),
            teachers = emptyList(),
            examFilter = ExamType.UT1,
            aliasesBySchoolId = mapOf(schoolId to aliases)
        )
        // Mathematics is entered (via " math " -> canonical "Mathematics" with "AB"); only English is pending once!
        assertEquals(1, pending.size)
        assertEquals("English", pending.single().subjectName)
    }

    @Test
    fun c4_csvImportRejectsInapplicableClassSubjectAndIsIdempotent() {
        val st = makeStudent(id = 5L, admNo = "ADM-5", className = "2nd", section = "A").copy(classId = 2L)
        val cls = SchoolClassEntity(id = 2L, schoolId = 1L, name = "2nd", classGroupId = 10L, sortOrder = 1)
        val subjectsByGroup = mapOf(10L to listOf("ENGLISH", "MATHS"))

        val csv = """
            Session,Class,Section,RollNo,AdmNo,StudentName,Subject,T1_UT
            2026-2027,2nd,A,5,ADM-5,Aarav Sharma,MATHS,18
            2026-2027,2nd,A,5,ADM-5,Aarav Sharma,SANSKRIT,15
            2026-2027,2nd,A,5,ADM-5,Aarav Sharma,MATHS,18
        """.trimIndent()

        val firstRun = BackupAndCsvManager.parseMarksCsv(
            csvText = csv,
            students = listOf(st),
            schoolClasses = listOf(cls),
            subjectsByGroupId = subjectsByGroup,
            defaultSession = session,
            defaultClass = "2nd",
            defaultSection = "A"
        )
        // SANSKRIT is rejected as inapplicable to Class 2nd; duplicate MATHS row deduplicates idempotently to 1 mark!
        assertEquals(1, firstRun.validMarks.size)
        assertEquals("MATHS", firstRun.validMarks.single().subjectName)
        assertEquals("18", firstRun.validMarks.single().rawValue)
        assertEquals(1, firstRun.issues.size)
        assertTrue(firstRun.issues.single().summary.contains("not applicable", ignoreCase = true))

        val secondRun = BackupAndCsvManager.parseMarksCsv(
            csvText = csv,
            students = listOf(st),
            schoolClasses = listOf(cls),
            subjectsByGroupId = subjectsByGroup,
            defaultSession = session,
            defaultClass = "2nd",
            defaultSection = "A"
        )
        assertEquals(firstRun.validMarks, secondRun.validMarks)
        assertEquals(firstRun.issues.size, secondRun.issues.size)
    }

    @Test
    fun c5_propertyTestPercentAndGradeBoundariesFixedSeed() {
        val rng = Random(20260416L)
        val gradeRank = mapOf("E" to 0, "D" to 1, "C2" to 2, "C1" to 3, "B2" to 4, "B1" to 5, "A2" to 6, "A1" to 7)

        repeat(1000) {
            val max = rng.nextInt(0, 600).toDouble()
            val obtained = if (max <= 0.0) rng.nextDouble(0.0, 100.0) else rng.nextDouble(-10.0, max + 20.0)
            val pct = ReportCalculations.calculatePercentage(obtained, max)

            assertFalse("pct must never be NaN", pct.isNaN())
            assertFalse("pct must never be Infinite", pct.isInfinite())
            assertTrue("pct in 0..100", pct in 0.0..100.0)

            val grade = ReportCalculations.calculateGrade(pct).grade
            if (pct + 1e-6 < 33.0) {
                assertEquals("pct=$pct must be Grade E", "E", grade)
            } else {
                assertTrue("pct=$pct must be >= Grade D", (gradeRank[grade] ?: -1) >= 1)
            }

            // Monotonicity: slightly higher percentage never yields a lower grade
            val higherPct = (pct + rng.nextDouble(0.0, 10.0)).coerceAtMost(100.0)
            val higherGrade = ReportCalculations.calculateGrade(higherPct).grade
            assertTrue(
                "grade must be monotonic: $pct ($grade) <= $higherPct ($higherGrade)",
                (gradeRank[grade] ?: 0) <= (gradeRank[higherGrade] ?: 0)
            )
        }
    }

    @Test
    fun d1_childSummaryMatchesMainAppAttendanceFeesAndResultsOnFixedFixture() {
        val school = SchoolEntity(id = 1L, name = "Sunrise Academy", address = "Station Road", mobile = "9000000000")
        val student = makeStudent(id = 77L, admNo = "ADM-77", name = "Meera Joshi", className = "5th", section = "A")
        val studentDocId = "stu_77"
        val todayIso = "2026-04-25"
        val calendar = makeCalendar(
            holidays = listOf(CalendarHoliday(id = "h_ram", name = "Ambedkar Jayanti", startDate = "2026-04-14", endDate = "2026-04-14"))
        )

        // Attendance sheets in April 2026:
        // - 2026-04-14 (Holiday): should be ignored by both main app and ChildSummaryEngine!
        // - 2026-04-15: PRESENT
        // - 2026-04-16: HALF_DAY
        // - 2026-04-17: HALF_DAY (2 half-days = 1.0 day -> total present = 2, NOT 3!)
        // - 2026-04-18: ABSENT (plus stale duplicate sheet on same day that must be deduplicated!)
        // - 2026-04-20: LEAVE (marked in section B before transfer -> must still be included!)
        val sheets = listOf(
            makeSheet("2026-04-14", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT))),
            makeSheet("2026-04-15", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT))),
            makeSheet("2026-04-16", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY))),
            makeSheet("2026-04-17", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY))),
            makeSheet("2026-04-18", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)), idSuffix = "_old", editedAtMs = 100L),
            makeSheet("2026-04-18", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT)), idSuffix = "_new", editedAtMs = 500L),
            makeSheet("2026-04-20", mapOf(studentDocId to StudentAttendanceEntry(StudentAttendanceStatus.LEAVE)), section = "B")
        )

        // Fees with previous due + tuition + partial payment + late fine policy
        val structure = FeeStructureConfig(
            id = FeeStructureConfig.makeDocId(schoolId, session),
            schoolId = schoolId,
            session = session,
            monthOrder = listOf("APR", "MAY"),
            chargedTuitionMonths = listOf("APR", "MAY"),
            chargedTransportMonths = emptyList(),
            tuitionByClassAndMonth = mapOf("5th" to mapOf("APR" to 1200, "MAY" to 1200)),
            examFees = listOf(ExamFeeHeadConfig(FeeHeadType.EXAM_UT1.key, "MAY", mapOf("5th" to 200))),
            messageTemplates = FeeMessageTemplates()
        )
        val prevOverride = StudentFeeOverride(
            id = "ovr_77",
            schoolId = schoolId,
            session = session,
            studentId = studentDocId,
            previousSessionDueAmount = 500
        )
        val receipt = FeeReceiptRecord(
            id = "rcp_77",
            schoolId = schoolId,
            session = session,
            receiptNumber = "RCP-2627-A1-0077",
            deviceNodeCode = "A1",
            sequenceNo = 77,
            receiptDateIso = "2026-04-08",
            studentId = studentDocId,
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "CELL_APR_TUITION",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "Tuition (Apr)",
                    quantity = 1,
                    unitPrice = 1200,
                    lineGrossAmount = 1200,
                    netPayableOnLine = 1200,
                    paidAllocated = 600,
                    balanceDueAfterLine = 600
                )
            ),
            totalBeforeConcession = 1200,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 1200,
            amountPaid = 600,
            balanceDueOnReceipt = 600,
            paymentMode = PaymentMode.UPI,
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "u1",
            receivedByName = "Fee Clerk",
            issuedAtMs = 1_776_000_000_000L
        )
        val feePolicy = FeePolicyConfig.allOff(schoolId).copy(
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                defaultDueDayOfMonth = 10,
                graceDays = 0,
                mode = LateFineMode.FLAT_ONCE,
                amountPaise = 5_000L // ₹50 per overdue cell (PREV + APR = ₹100)
            )
        )
        val feeAccount = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = student,
            studentDocId = studentDocId,
            override = prevOverride,
            receiptsForStudent = listOf(receipt)
        )

        // Marks with minor casing/whitespace difference (" maths " vs "MATHS")
        val subjectNames = listOf("MATHS", "ENGLISH")
        val marks = listOf(
            MarkEntity(studentId = 77L, subjectName = " maths ", componentKey = MarkComponent.T1_UT.key, rawValue = "18"),
            MarkEntity(studentId = 77L, subjectName = "English", componentKey = MarkComponent.T1_UT.key, rawValue = "15")
        )

        // 1. Main-app computations
        val mainAttendance = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = studentDocId,
            schoolId = schoolId,
            session = session,
            calendar = calendar,
            sheets = sheets,
            startDate = "2026-04-01",
            endDate = "2026-04-30",
            admissionDateRaw = student.admissionDate,
            leftDateRaw = student.leftDate,
            isLeft = false
        )
        val mainLateFinePaise = FeePolicyEngine.computeAccountOverdueLateFinePaise(
            policy = feePolicy,
            student = student,
            session = session,
            account = feeAccount,
            todayIso = todayIso,
            schoolCalendar = calendar
        )
        val mainUt1 = ReportCalculations.calculateSingleExamReport(
            examType = ExamType.UT1,
            subjects = subjectNames,
            marksBySubjectAndKey = mapOf(
                ("MATHS" to MarkComponent.T1_UT.key) to "18",
                ("ENGLISH" to MarkComponent.T1_UT.key) to "15"
            )
        )

        // 2. Parent ChildSummaryEngine computation on exact same fixture
        val summary = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = schoolId,
                school = school,
                studentDocId = studentDocId,
                student = student,
                session = session,
                todayIso = todayIso,
                nowMs = 1_776_211_200_000L,
                attendanceSheets = sheets,
                feeAccountSummary = feeAccount,
                feeStructure = structure,
                feePolicy = feePolicy,
                feeOverride = prevOverride,
                schoolCalendar = calendar,
                studentMarks = marks,
                subjectNames = subjectNames
            )
        )

        // 3. Exact parity assertions across Attendance, Fees, and Results on wire payload
        @Suppress("UNCHECKED_CAST")
        val attMap = summary.payload["attendance"] as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val recentDays = attMap["recentDays"] as List<Map<String, Any>>
        assertEquals(mainAttendance.roundedDaysPresent, (attMap["present"] as Number).toInt())
        assertEquals(2, (attMap["present"] as Number).toInt()) // 1 full + 2 half-days = 2 (NOT 3!)
        assertEquals(mainAttendance.absentCount, (attMap["absent"] as Number).toInt())
        assertEquals(1, (attMap["absent"] as Number).toInt())
        assertEquals(mainAttendance.leaveCount, (attMap["leave"] as Number).toInt())
        assertEquals(1, (attMap["leave"] as Number).toInt())
        assertFalse("Holiday date must not appear in recentDays", recentDays.any { it["date"] == "2026-04-14" })

        @Suppress("UNCHECKED_CAST")
        val feesMap = summary.payload["fees"] as Map<String, Any>
        assertEquals(10_000L, mainLateFinePaise) // ₹50 on PREV + ₹50 on APR = ₹100 (NOT double-counted!)
        assertEquals(mainLateFinePaise, (feesMap["lateFinePaise"] as Number).toLong())
        val expectedTotalDueWithFine = feeAccount.totalRemainingDue + (mainLateFinePaise / 100L).toInt()
        assertEquals(expectedTotalDueWithFine, (feesMap["totalDue"] as Number).toInt())

        @Suppress("UNCHECKED_CAST")
        val resultsList = summary.payload["results"] as List<Map<String, Any>>
        val summaryUt1 = resultsList.first { it["examName"] == ExamType.UT1.label }
        assertEquals(mainUt1.totalObtained, (summaryUt1["totalObtained"] as Number).toDouble(), 0.001)
        assertEquals(mainUt1.totalMax, (summaryUt1["totalMax"] as Number).toInt())
        assertEquals(mainUt1.percentage, (summaryUt1["percent"] as Number).toDouble(), 0.001)
        assertEquals(mainUt1.grade, summaryUt1["grade"])
    }
}
