package com.example

import com.example.data.SchoolEntity
import com.example.domain.AccessLevel
import com.example.domain.BackupExportDataset
import com.example.domain.BackupExportScope
import com.example.domain.BackupExportZipEngine
import com.example.domain.ChapterStatus
import com.example.domain.ClassSectionAssignment
import com.example.domain.CurriculumAccessEvaluator
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumCopyAndTemplateEngine
import com.example.domain.CurriculumCsvImportEngine
import com.example.domain.CurriculumDateMath
import com.example.domain.CurriculumLimits
import com.example.domain.CurriculumPaceStatus
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.SubjectTeacherAssignment
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherProfile
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurriculumEngineTest {

    // -------------------------------------------------------------------------
    // 1. Date Math & IST Timezone
    // -------------------------------------------------------------------------

    @Test
    fun istTodayCrossesMidnightBeforeUtcAndLeapDayShiftClamps() {
        // 2026-04-05 19:00:00 UTC == 2026-04-06 00:30:00 IST (+05:30)
        val utcEpochDay = CurriculumDateMath.parseIsoToEpochDay("2026-04-05")!!
        val utc19hMs = utcEpochDay * 86_400_000L + 19L * 3_600_000L
        assertEquals("2026-04-06", CurriculumDateMath.todayIstIso(utc19hMs))

        // Leap day +1 year clamps to Feb 28
        assertEquals("2025-02-28", CurriculumDateMath.shiftIsoDate("2024-02-29", yearsDelta = 1))
        assertEquals("2028-02-29", CurriculumDateMath.shiftIsoDate("2024-02-29", yearsDelta = 4))
        assertEquals("2026-04-13", CurriculumDateMath.shiftIsoDate("2026-04-06", daysDelta = 7))

        // Week bounds Mon..Sun for Wednesday 2026-04-08 -> 2026-04-06..2026-04-12
        val week = CurriculumDateMath.weekBoundsMonToSun("2026-04-08")
        assertEquals("2026-04-06" to "2026-04-12", week)

        // Session validation
        assertTrue(CurriculumDateMath.isDateWithinSession("2026-05-15", "2026-27"))
        assertTrue(CurriculumDateMath.isDateWithinSession("2027-03-31", "2026-27"))
        assertFalse(CurriculumDateMath.isDateWithinSession("2025-12-01", "2026-27"))
        assertFalse(CurriculumDateMath.isDateWithinSession("2028-01-01", "2026-27"))
        assertFalse(CurriculumDateMath.isDateWithinSession("2026-02-30", "2026-27"))
    }

    // -------------------------------------------------------------------------
    // 2. Progress Engine, Editable Thresholds & Dashboard Top-10
    // -------------------------------------------------------------------------

    @Test
    fun evaluatePlanHandlesEmptyUndatedDateBoundariesAndCustomThresholds() {
        val emptyPlan = CurriculumPlanRecord(
            id = "p_empty",
            schoolId = "sch_1",
            session = "2026-27",
            className = "6",
            subjectName = "Math",
            chapters = emptyList()
        )
        val emptyEval = CurriculumProgressEngine.evaluatePlan(emptyPlan, "2026-08-01")
        assertEquals(CurriculumPaceStatus.NO_PLAN, emptyEval.paceStatus)
        assertEquals(0, emptyEval.completedPercent)
        assertEquals(0, emptyEval.expectedPercent)

        val undatedPlan = emptyPlan.copy(
            id = "p_undated",
            chapters = listOf(
                CurriculumChapter(id = "c1", order = 1, title = "Unit 1", status = ChapterStatus.NOT_STARTED),
                CurriculumChapter(id = "c2", order = 2, title = "Unit 2", status = ChapterStatus.COMPLETED)
            )
        )
        val undatedEval = CurriculumProgressEngine.evaluatePlan(undatedPlan, "2026-08-01")
        assertEquals(50, undatedEval.completedPercent)
        assertEquals(0, undatedEval.expectedPercent)
        assertEquals(CurriculumPaceStatus.ON_TRACK, undatedEval.paceStatus)
        assertEquals(0, undatedEval.overdueChapterCount)

        // 4 chapters: 2 finished before today, 1 mid-window, 1 future; only 1 marked COMPLETED (25%)
        val datedPlan = CurriculumPlanRecord(
            id = "p_dated",
            schoolId = "sch_1",
            session = "2026-27",
            className = "7",
            subjectName = "Science",
            chapters = listOf(
                CurriculumChapter(
                    id = "c1", order = 1, title = "Ch 1",
                    plannedStartDate = "2026-04-01", plannedEndDate = "2026-04-15",
                    status = ChapterStatus.COMPLETED, actualCompletedDate = "2026-04-14"
                ),
                CurriculumChapter(
                    id = "c2", order = 2, title = "Ch 2",
                    plannedStartDate = "2026-04-16", plannedEndDate = "2026-04-30",
                    status = ChapterStatus.IN_PROGRESS
                ),
                CurriculumChapter(
                    id = "c3", order = 3, title = "Ch 3",
                    plannedStartDate = "2026-05-01", plannedEndDate = "2026-05-20",
                    status = ChapterStatus.NOT_STARTED
                ),
                CurriculumChapter(
                    id = "c4", order = 4, title = "Ch 4",
                    plannedStartDate = "2026-08-01", plannedEndDate = "2026-08-20",
                    status = ChapterStatus.NOT_STARTED
                )
            )
        )
        // On 2026-05-10: c1=1.0, c2=1.0, c3=(10/20=0.5), c4=0.0 => expected = 2.5/4 = 63%; completed = 1/4 = 25% -> lag = 38%
        val defaultEval = CurriculumProgressEngine.evaluatePlan(
            plan = datedPlan,
            todayIso = "2026-05-10",
            thresholds = CurriculumThresholdSettings(schoolId = "sch_1", slightlyBehindPct = 10, behindPct = 25)
        )
        assertEquals(25, defaultEval.completedPercent)
        assertEquals(63, defaultEval.expectedPercent)
        assertEquals(38, defaultEval.lagPercentPoints)
        assertEquals(CurriculumPaceStatus.BEHIND, defaultEval.paceStatus)
        assertEquals(1, defaultEval.overdueChapterCount) // only c2 is overdue & incomplete

        // Relaxed school threshold (slightlyBehind=35, behind=50) flips status to SLIGHTLY_BEHIND
        val customEval = CurriculumProgressEngine.evaluatePlan(
            plan = datedPlan,
            todayIso = "2026-05-10",
            thresholds = CurriculumThresholdSettings(schoolId = "sch_1", slightlyBehindPct = 35, behindPct = 50)
        )
        assertEquals(CurriculumPaceStatus.SLIGHTLY_BEHIND, customEval.paceStatus)
    }

    @Test
    fun dashboardRanksTop10MostBehindAndSupportsClassAndTeacherFilters() {
        val teachers = listOf(
            TeacherProfile(id = "t1", name = "Anita Verma", schoolIds = listOf("sch_1")),
            TeacherProfile(id = "t2", name = "Ramesh Joshi", schoolIds = listOf("sch_1"))
        )
        val assignments = listOf(
            ClassSectionAssignment(
                id = "ca1",
                schoolId = "sch_1",
                className = "6",
                section = "A",
                subjectAssignments = listOf(
                    SubjectTeacherAssignment(subjectName = "Sub0", teacherId = "t1"),
                    SubjectTeacherAssignment(subjectName = "Sub1", teacherId = "t2")
                )
            )
        )
        // Build 12 plans all behind so Top 10 cap is verified
        val plans = (0 until 12).map { idx ->
            val cls = if (idx < 6) "6" else "7"
            CurriculumPlanRecord(
                id = "plan_$idx",
                schoolId = "sch_1",
                session = "2026-27",
                className = cls,
                subjectName = "Sub$idx",
                chapters = listOf(
                    CurriculumChapter(
                        id = "ch1",
                        order = 1,
                        title = "Ch 1",
                        plannedStartDate = "2026-04-01",
                        plannedEndDate = "2026-04-15",
                        status = ChapterStatus.NOT_STARTED
                    ),
                    CurriculumChapter(
                        id = "ch2",
                        order = 2,
                        title = "Ch 2",
                        plannedStartDate = "2026-04-16",
                        plannedEndDate = "2026-04-30",
                        status = if (idx == 0) ChapterStatus.NOT_STARTED else ChapterStatus.COMPLETED
                    )
                )
            )
        }

        val full = CurriculumProgressEngine.buildDashboardSummary(
            plans = plans,
            schoolId = "sch_1",
            session = "2026-27",
            todayIso = "2026-05-15",
            teachers = teachers,
            classAssignments = assignments
        )
        assertEquals(12, full.allItems.size)
        assertEquals(10, full.mostBehindTop10.size)
        // Sub0 has 0% completed vs 100% expected -> #1 most behind
        assertEquals("Sub0", full.mostBehindTop10.first().plan.subjectName)
        assertEquals(listOf("Anita Verma"), full.mostBehindTop10.first().assignedTeacherNames)

        val class6Only = CurriculumProgressEngine.buildDashboardSummary(
            plans = plans,
            schoolId = "sch_1",
            session = "2026-27",
            todayIso = "2026-05-15",
            teachers = teachers,
            classAssignments = assignments,
            filterClassName = "6"
        )
        assertEquals(6, class6Only.allItems.size)

        val teacher1Only = CurriculumProgressEngine.buildDashboardSummary(
            plans = plans,
            schoolId = "sch_1",
            session = "2026-27",
            todayIso = "2026-05-15",
            teachers = teachers,
            classAssignments = assignments,
            filterTeacherId = "t1"
        )
        assertEquals(1, teacher1Only.allItems.size)
        assertEquals("Sub0", teacher1Only.allItems.first().plan.subjectName)
    }

    @Test
    fun teacherRemindersAndExamReadOnlyHintWorkAccurately() {
        val plan = CurriculumPlanRecord(
            id = "p_rem",
            schoolId = "sch_1",
            session = "2026-27",
            className = "8",
            subjectName = "Mathematics",
            chapters = listOf(
                CurriculumChapter(
                    id = "done", order = 1, title = "Done Ch",
                    plannedStartDate = "2026-04-01", plannedEndDate = "2026-04-04",
                    status = ChapterStatus.COMPLETED, actualCompletedDate = "2026-04-04"
                ),
                CurriculumChapter(
                    id = "late", order = 2, title = "Overdue Ch",
                    plannedStartDate = "2026-04-01", plannedEndDate = "2026-04-05",
                    status = ChapterStatus.IN_PROGRESS
                ),
                CurriculumChapter(
                    id = "week", order = 3, title = "This Week Ch",
                    plannedStartDate = "2026-04-07", plannedEndDate = "2026-04-12",
                    status = ChapterStatus.NOT_STARTED
                ),
                CurriculumChapter(
                    id = "future", order = 4, title = "Future Ch",
                    plannedStartDate = "2026-06-01", plannedEndDate = "2026-06-15",
                    status = ChapterStatus.NOT_STARTED
                )
            )
        )

        val reminders = CurriculumProgressEngine.computeTeacherReminders(listOf(plan), todayIso = "2026-04-08")
        assertEquals(listOf("Overdue Ch"), reminders.overdueChapters.map { it.chapter.title })
        assertEquals(3, reminders.overdueChapters.first().daysOverdue)
        assertEquals(listOf("This Week Ch"), reminders.thisWeekChapters.map { it.chapter.title })

        // Exam hint: 3 incomplete chapters in plan; null for unmapped subject
        assertEquals(
            3,
            CurriculumProgressEngine.incompleteChapterCountForExam(listOf(plan), "sch_1", "2026-27", "8", "Mathematics")
        )
        assertNull(
            CurriculumProgressEngine.incompleteChapterCountForExam(listOf(plan), "sch_1", "2026-27", "8", "Art")
        )
    }

    // -------------------------------------------------------------------------
    // 3. CSV Import (BOM, Hindi, RFC-4180, Row Errors, Idempotent Re-Import)
    // -------------------------------------------------------------------------

    @Test
    fun csvImportSupportsBomHindiQuotedCommasCrlfErrorsAndIdempotentProgressPreservation() {
        val csv = "\uFEFFclass,subject,chapter_order,chapter_title,topics,planned_start,planned_end,planned_periods\r\n" +
            "Class 6,हिन्दी,1,\"भाषा, व्याकरण और \"\"शब्द\"\"\",\"वर्णमाला; संज्ञा; सर्वनाम\",2026-04-06,2026-04-20,10\r\n" +
            "Class 6,हिन्दी,2,कविता पाठ,\"भावार्थ; प्रश्नोत्तर\",2026-04-21,2026-05-05,8\r\n" +
            "Class 6,हिन्दी,3,Bad Date Row,Topic A,2026-05-10,2026-05-01,5\r\n" +
            ",हिन्दी,4,Missing Class Row,,2026-05-01,2026-05-10,4\r\n"

        val first = CurriculumCsvImportEngine.parseCsv(csv, schoolId = "sch_1", session = "2026-27")
        assertEquals(1, first.plans.size)
        assertEquals(2, first.validChapterCount)
        assertEquals(2, first.errors.size) // row 4 (end < start) & row 5 (missing class)
        val firstPlan = first.plans.first()
        assertEquals("भाषा, व्याकरण और \"शब्द\"", firstPlan.chapters[0].title)
        assertEquals(listOf("वर्णमाला", "संज्ञा", "सर्वनाम"), firstPlan.chapters[0].topics)

        // Simulate teacher marking chapter 1 COMPLETED with a note
        val withProgress = firstPlan.copy(
            chapters = firstPlan.chapters.mapIndexed { idx, ch ->
                if (idx == 0) {
                    ch.copy(
                        status = ChapterStatus.COMPLETED,
                        actualCompletedDate = "2026-04-19",
                        completedByUid = "teacher_uid_1",
                        teacherNote = "Revision worksheet done"
                    )
                } else ch
            }
        )

        // Re-import the exact same CSV -> idempotent, zero duplicates, progress preserved!
        val second = CurriculumCsvImportEngine.parseCsv(
            rawCsv = csv,
            schoolId = "sch_1",
            session = "2026-27",
            existingPlans = listOf(withProgress)
        )
        assertEquals(1, second.plans.size)
        assertEquals(2, second.plans.first().chapters.size)
        assertEquals(1, second.preservedProgressCount)
        val preserved = second.plans.first().chapters[0]
        assertEquals(ChapterStatus.COMPLETED, preserved.status)
        assertEquals("2026-04-19", preserved.actualCompletedDate)
        assertEquals("teacher_uid_1", preserved.completedByUid)
        assertEquals("Revision worksheet done", preserved.teacherNote)
    }

    @Test
    fun csvImportEnforcesMax60ChaptersPerPlanLimit() {
        val sb = StringBuilder("class,subject,chapter_title\n")
        for (i in 1..65) {
            sb.append("Class 10,History,Chapter $i\n")
        }
        val res = CurriculumCsvImportEngine.parseCsv(sb.toString(), schoolId = "sch_1", session = "2026-27")
        assertEquals(1, res.plans.size)
        assertEquals(CurriculumLimits.MAX_CHAPTERS_PER_PLAN, res.plans.first().chapters.size)
        assertEquals(1, res.errors.size)
        assertEquals(62, res.errors.first().rowNumber)
        assertTrue(res.errors.first().messageEn.contains("max 60"))
    }

    // -------------------------------------------------------------------------
    // 4. Copy Last Year & School Templates
    // -------------------------------------------------------------------------

    @Test
    fun copyLastYearShiftsDatesAndResetsProgressAndTemplatesReuseCleanly() {
        val source = CurriculumPlanRecord(
            id = "src",
            schoolId = "sch_1",
            session = "2025-26",
            className = "9",
            subjectName = "Physics",
            chapters = listOf(
                CurriculumChapter(
                    id = "c1", order = 1, title = "Motion",
                    topics = listOf("Speed", "Velocity"),
                    plannedStartDate = "2025-04-07", plannedEndDate = "2025-04-25",
                    plannedPeriods = 12,
                    status = ChapterStatus.COMPLETED,
                    actualCompletedDate = "2025-04-24",
                    completedByUid = "t1",
                    teacherNote = "Lab demo done"
                )
            )
        )

        val copied = CurriculumCopyAndTemplateEngine.copyPlanWithDateShift(
            source = source,
            targetSchoolId = "sch_1",
            targetSession = "2026-27",
            targetClassName = "9",
            targetSubjectName = "Physics",
            shiftYears = 1
        )
        assertEquals("2026-04-07", copied.chapters.first().plannedStartDate)
        assertEquals("2026-04-25", copied.chapters.first().plannedEndDate)
        assertEquals(ChapterStatus.NOT_STARTED, copied.chapters.first().status)
        assertEquals("", copied.chapters.first().actualCompletedDate)
        assertEquals("", copied.chapters.first().teacherNote)

        val tpl = CurriculumCopyAndTemplateEngine.createTemplateFromPlan(
            plan = source,
            templateName = "Grade 9 Physics Master",
            keepPlannedDates = false
        )
        assertEquals("", tpl.chapters.first().plannedStartDate)
        assertEquals(ChapterStatus.NOT_STARTED, tpl.chapters.first().status)

        val applied = CurriculumCopyAndTemplateEngine.applyTemplateToPlan(
            template = tpl,
            schoolId = "sch_1",
            session = "2026-27",
            className = "9",
            subjectName = "Physics",
            existingPlan = source.copy(session = "2026-27")
        )
        // Matching title preserves existing progress
        assertEquals(ChapterStatus.COMPLETED, applied.chapters.first().status)
    }

    // -------------------------------------------------------------------------
    // 5. Role & Teacher Scope Isolation + Backup ZIP Export
    // -------------------------------------------------------------------------

    @Test
    fun roleAndTeacherScopeAccessIsolationWorksForAllRoles() {
        val owner = MemberAccessProfile(
            uid = "u_own",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val principal = MemberAccessProfile(
            uid = "u_princ",
            role = OrgRole.OTHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(teachers = AccessLevel.EDIT)
        )
        val teacher = MemberAccessProfile(
            uid = "u_tchr",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(marks = AccessLevel.EDIT)
        )
        val teacherScope = TeacherAccessScope(
            uid = "u_tchr",
            assignedClassSubjects = listOf("sch_1|6|Mathematics")
        )
        val feeClerk = MemberAccessProfile(
            uid = "u_fee",
            role = OrgRole.OTHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(fees = AccessLevel.EDIT)
        )

        assertTrue(CurriculumAccessEvaluator.canManageCurriculum(owner, "sch_1"))
        assertTrue(CurriculumAccessEvaluator.canManageCurriculum(principal, "sch_1"))
        assertFalse(CurriculumAccessEvaluator.canManageCurriculum(principal, "sch_2"))
        assertFalse(CurriculumAccessEvaluator.canManageCurriculum(teacher, "sch_1"))
        assertFalse(CurriculumAccessEvaluator.canAccessCurriculumScreen(feeClerk, "sch_1"))

        assertTrue(
            CurriculumAccessEvaluator.canUpdateChapterProgress(
                member = teacher, teacherScope = teacherScope,
                schoolId = "sch_1", className = "6", subjectName = "Mathematics"
            )
        )
        assertFalse(
            CurriculumAccessEvaluator.canUpdateChapterProgress(
                member = teacher, teacherScope = teacherScope,
                schoolId = "sch_1", className = "6", subjectName = "Science"
            )
        )

        val pMath = CurriculumPlanRecord(id = "pm", schoolId = "sch_1", session = "2026-27", className = "6", subjectName = "Mathematics")
        val pSci = CurriculumPlanRecord(id = "ps", schoolId = "sch_1", session = "2026-27", className = "6", subjectName = "Science")
        val teacherVisible = CurriculumAccessEvaluator.visiblePlansForMember(
            plans = listOf(pMath, pSci),
            member = teacher,
            teacherScope = teacherScope,
            schoolId = "sch_1"
        )
        assertEquals(listOf("pm"), teacherVisible.map { it.id })
    }

    @Test
    fun backupZipIncludesCurriculumPlansCsvWithZeroStudentPii() {
        val owner = MemberAccessProfile(
            uid = "u_own",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val plan = CurriculumPlanRecord(
            id = "p_zip",
            schoolId = "sch_1",
            session = "2026-27",
            className = "5",
            subjectName = "EVS",
            chapters = listOf(
                CurriculumChapter(
                    id = "c1", order = 1, title = "Plants Around Us",
                    topics = listOf("Roots", "Leaves"),
                    plannedStartDate = "2026-04-10", plannedEndDate = "2026-04-20",
                    plannedPeriods = 6,
                    status = ChapterStatus.COMPLETED,
                    actualCompletedDate = "2026-04-18",
                    teacherNote = "Garden walk"
                )
            )
        )
        val zipRes = BackupExportZipEngine.buildBackupZip(
            dataset = BackupExportDataset(
                orgName = "Demo Trust",
                scope = BackupExportScope.SCHOOL,
                schools = listOf(SchoolEntity(id = 1L, name = "Demo School")),
                schoolDocIdByStableId = mapOf(1L to "sch_1"),
                classGroups = emptyList(),
                schoolClasses = emptyList(),
                subjects = emptyList(),
                students = emptyList(),
                marks = emptyList(),
                feeStructures = emptyList(),
                feeOverrides = emptyList(),
                feeReceipts = emptyList(),
                attendanceSheets = emptyList(),
                teachers = emptyList(),
                cashBookEntries = emptyList(),
                certificates = emptyList(),
                curriculumPlans = listOf(plan),
                activeSession = "2026-27"
            ),
            actorMember = owner
        ).getOrThrow()
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zipRes.zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }
        val csv = entries["curriculum_plans.csv"]
        assertNotNull("curriculum_plans.csv should be present in backup ZIP", csv)
        assertTrue(csv!!.contains("Plants Around Us"))
        assertTrue(csv.contains("COMPLETED"))
        assertTrue(csv.contains("Garden walk"))
    }

    // -------------------------------------------------------------------------
    // 6. Fixed-Seed Property Test (100 random plans)
    // -------------------------------------------------------------------------

    @Test
    fun fixedSeedPropertyTestVerifiesProgressInvariantsAndCsvRoundTrip() {
        val rng = Random(20260406)
        val statuses = ChapterStatus.entries
        val startEpoch = CurriculumDateMath.parseIsoToEpochDay("2026-04-01")!!

        repeat(100) { trial ->
            val chapterCount = rng.nextInt(1, 25)
            val chapters = (1..chapterCount).map { idx ->
                val sOff = rng.nextInt(0, 200)
                val dur = rng.nextInt(1, 30)
                val st = statuses[rng.nextInt(statuses.size)]
                CurriculumChapter(
                    id = "c_${trial}_$idx",
                    order = idx,
                    title = "Unit $idx, Topic #$trial",
                    topics = (1..rng.nextInt(0, 5)).map { "Sub $it" },
                    plannedStartDate = CurriculumDateMath.epochDayToIso(startEpoch + sOff),
                    plannedEndDate = CurriculumDateMath.epochDayToIso(startEpoch + sOff + dur),
                    plannedPeriods = rng.nextInt(0, 20),
                    status = st,
                    actualCompletedDate = if (st == ChapterStatus.COMPLETED) {
                        CurriculumDateMath.epochDayToIso(startEpoch + sOff + 1)
                    } else ""
                )
            }
            val plan = CurriculumPlanRecord(
                id = "prop_$trial",
                schoolId = "sch_1",
                session = "2026-27",
                className = "Class ${(trial % 12) + 1}",
                subjectName = "Subject ${(trial % 6) + 1}",
                chapters = chapters
            )

            // Monotonic expectedPercent as date advances
            var prevExpected = -1
            for (dayOffset in listOf(0, 45, 90, 150, 250)) {
                val today = CurriculumDateMath.epochDayToIso(startEpoch + dayOffset)
                val eval = CurriculumProgressEngine.evaluatePlan(plan, today)
                assertTrue(eval.completedPercent in 0..100)
                assertTrue(eval.expectedPercent in 0..100)
                assertTrue(eval.lagPercentPoints >= 0)
                assertTrue(
                    "expectedPercent must be monotonic (trial=$trial, prev=$prevExpected, cur=${eval.expectedPercent})",
                    eval.expectedPercent >= prevExpected
                )
                prevExpected = eval.expectedPercent
            }

            // CSV export -> parse round-trip preserves exact chapter count & titles
            val exportedCsv = CurriculumCsvImportEngine.exportPlansToCsv(listOf(plan))
            val parsed = CurriculumCsvImportEngine.parseCsv(exportedCsv, schoolId = "sch_1", session = "2026-27")
            assertEquals(0, parsed.errors.size)
            assertEquals(1, parsed.plans.size)
            assertEquals(plan.chapters.size, parsed.plans.first().chapters.size)
            assertEquals(plan.chapters.map { it.title }, parsed.plans.first().chapters.map { it.title })
        }
    }
}
