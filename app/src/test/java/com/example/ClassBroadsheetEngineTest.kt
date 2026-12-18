package com.example

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import com.example.domain.AccessLevel
import com.example.domain.AppModule
import com.example.domain.ClassBroadsheetEngine
import com.example.domain.EvaluatedSubjectMetric
import com.example.domain.MarkCell
import com.example.domain.MarkComponent
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ReportCalculations
import com.example.domain.ResultAnalysisAccessEvaluator
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultStatus
import com.example.domain.TieBreakRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for Task D5-A Parts A, D, Permission Gate (F4), and Source Scan (F5):
 * - F1: Column order, numeric-aware roll sorting (2 before 10), Absent/Pending/Exempt mapping,
 *       rank ties (competition + dense ranking), pending/incomplete gets no rank ("—"),
 *       footer stats equal to bundle values, and 120 students x 15 subjects structural scale test.
 * - F2: UTF-8 BOM, RFC-4180 quoting of commas/quotes/newlines in Hindi names,
 *       CSV-injection guard (`=cmd`, `+`, `-`, `@`), 4-line header block, filename sanitising.
 * - F4: Permission checks via ResultAnalysisAccessEvaluator.
 * - F5: Source scan verifying zero Typeface.create, SimpleDateFormat, Brush., AlertDialog(, or FirebaseFirestore.
 */
class ClassBroadsheetEngineTest {

    private val fullOwner = MemberAccessProfile(
        uid = "owner_1",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    private val restrictedNoResultMember = MemberAccessProfile(
        uid = "clerk_1",
        role = OrgRole.OTHER,
        status = MemberStatus.ACTIVE,
        allSchools = false,
        allowedSchoolIds = listOf("sch_1"),
        permissions = MemberPermissions(resultAnalysis = AccessLevel.NONE)
    )

    private val staffViewerNoCsv = MemberAccessProfile(
        uid = "admin_1",
        role = OrgRole.OTHER,
        status = MemberStatus.ACTIVE,
        allSchools = false,
        allowedSchoolIds = listOf("sch_1"),
        permissions = MemberPermissions(resultAnalysis = AccessLevel.VIEW)
    )

    private fun student(
        id: Long,
        roll: Int,
        name: String,
        className: String = "5",
        section: String = "A",
        fatherName: String = "Father $id"
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        classId = 5L,
        session = "2026-2027",
        admNo = "ADM-$id",
        name = name,
        fatherName = fatherName,
        motherName = "Mother $id",
        dob = "2015-04-01",
        mobile = "9000000001",
        address = "Lucknow",
        className = className,
        section = section,
        rollNo = roll
    )

    // -------------------------------------------------------------------------
    // F1: Columns, Numeric Roll Sorting, Absent/Pending/Exempt, Ties, Footer
    // -------------------------------------------------------------------------

    @Test
    fun f1_columnsOrder_numericRollSorting_and_absentPendingExemptMapping() {
        val subjects = listOf("Hindi", "English", "Mathematics", "Science")
        // Intentionally supply students out of order (Roll 10 before Roll 2)
        val students = listOf(
            student(1L, roll = 10, name = "आरव वर्मा"),
            student(2L, roll = 2, name = "काव्या शर्मा"),
            student(3L, roll = 1, name = "रोहन यादव"),
            student(4L, roll = 15, name = "सीता तिवारी")
        )
        val marks = listOf(
            // Roll 10: complete marks, equal to Roll 2 for tie test
            MarkEntity(1L, "Hindi", MarkComponent.T1_UT.key, "27"),
            MarkEntity(1L, "English", MarkComponent.T1_UT.key, "24"),
            MarkEntity(1L, "Mathematics", MarkComponent.T1_UT.key, "24"),
            MarkEntity(1L, "Science", MarkComponent.T1_UT.key, "25"),
            // Roll 2: same 100/120 -> tied at rank 1
            MarkEntity(2L, "Hindi", MarkComponent.T1_UT.key, "25"),
            MarkEntity(2L, "English", MarkComponent.T1_UT.key, "25"),
            MarkEntity(2L, "Mathematics", MarkComponent.T1_UT.key, "25"),
            MarkEntity(2L, "Science", MarkComponent.T1_UT.key, "25"),
            // Roll 1: Absent in Mathematics ("AB"), entered others -> Rank 3 (skips 2!)
            MarkEntity(3L, "Hindi", MarkComponent.T1_UT.key, "20"),
            MarkEntity(3L, "English", MarkComponent.T1_UT.key, "20"),
            MarkEntity(3L, "Mathematics", MarkComponent.T1_UT.key, "AB"),
            MarkEntity(3L, "Science", MarkComponent.T1_UT.key, "20")
            // Roll 15: all Pending (no marks)
        )

        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = fullOwner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("5"),
            subjectsByClass = mapOf("5" to subjects),
            allStudents = students,
            allMarks = marks
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "5",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.UT1,
            tieRule = TieBreakRule.COMPETITION_INCLUDE_ALL_TIED
        )

        val broadsheet = ClassBroadsheetEngine.buildBroadsheet(
            bundle = bundle,
            className = "5",
            section = "A",
            tieRule = TieBreakRule.COMPETITION_INCLUDE_ALL_TIED,
            marks = scoped.scopedMarks
        )

        // Columns match exact class subject order (NOT weakest-first subjectRows order)
        assertEquals(subjects, broadsheet.columns.map { it.subjectName })
        assertTrue(broadsheet.columns.all { it.maxMarks == 30 })

        // Numeric roll order: 1, 2, 10, 15 (2 strictly before 10)
        assertEquals(listOf(1, 2, 10, 15), broadsheet.rows.map { it.rollNo })
        assertTrue(ClassBroadsheetEngine.compareNumericRollStrings("2", "10") < 0)

        // Absent mapping & remark on Roll 1
        val row1 = broadsheet.rows[0]
        assertEquals(MarkCell.Absent, row1.marksBySubject["mathematics"])
        assertEquals(ResultStatus.FAIL, row1.resultStatus)
        assertTrue(row1.remarks.contains("Absent in: Mathematics"))
        assertEquals(3, row1.rank) // Competition rank: 1, 1, 3

        // Competition ranking ties: Roll 2 = #1, Roll 10 = #1
        val row2 = broadsheet.rows[1]
        val row10 = broadsheet.rows[2]
        assertEquals(1, row2.rank)
        assertEquals(1, row10.rank)

        // Pending gets null rank ("—") and "Marks pending"
        val row15 = broadsheet.rows[3]
        assertEquals(ResultStatus.PENDING, row15.resultStatus)
        assertNull(row15.rank)
        assertTrue(row15.remarks.contains("Marks pending"))
        assertTrue(broadsheet.columns.all { row15.marksBySubject[it.subjectKey] == MarkCell.Pending })

        // Direct mapMarkCell check for Pending / Absent / Exempt / Entered
        val metricZeroEntered = EvaluatedSubjectMetric("Art", 0.0, 30, 0.0, "E", hasEntry = true, ResultStatus.FAIL)
        assertEquals(MarkCell.Exempt, ClassBroadsheetEngine.mapMarkCell(metricZeroEntered, listOf("EX")))
        assertEquals(MarkCell.Absent, ClassBroadsheetEngine.mapMarkCell(metricZeroEntered, listOf("AB")))
        assertEquals(MarkCell.Entered(0.0), ClassBroadsheetEngine.mapMarkCell(metricZeroEntered, listOf("0")))
        assertEquals(
            MarkCell.Pending,
            ClassBroadsheetEngine.mapMarkCell(
                EvaluatedSubjectMetric("Art", 0.0, 30, 0.0, "-", hasEntry = false, ResultStatus.PENDING)
            )
        )

        // Footer values equal bundle.overview & bundle.subjectRows verbatim
        assertEquals(bundle.overview.totalStudents, broadsheet.footer.totalStudents)
        assertEquals(bundle.overview.appearedCount, broadsheet.footer.appearedCount)
        assertEquals(bundle.overview.passCount, broadsheet.footer.passCount)
        assertEquals(bundle.overview.failCount, broadsheet.footer.failCount)
        assertEquals(bundle.overview.pendingCount, broadsheet.footer.pendingCount)
        assertEquals(bundle.overview.passPercent, broadsheet.footer.classPassPercent, 1e-9)
        assertEquals(bundle.overview.averagePercent, broadsheet.footer.classAveragePercent, 1e-9)
        for (sr in bundle.subjectRows) {
            val key = sr.subjectName.lowercase()
            assertEquals(sr.averageMarks, broadsheet.footer.subjectAverages[key] ?: -1.0, 1e-9)
            assertEquals(sr.highestMarks, broadsheet.footer.subjectHighest[key] ?: -1.0, 1e-9)
            assertEquals(sr.passPercent, broadsheet.footer.subjectPassPercent[key] ?: -1.0, 1e-9)
        }
    }

    @Test
    fun f1_incompleteMarksStudentReceivesNoRank_and_denseTieRuleWorks() {
        val subjects = listOf("Hindi", "Mathematics")
        val students = listOf(
            student(1L, roll = 1, name = "A"),
            student(2L, roll = 2, name = "B"),
            student(3L, roll = 3, name = "C"),
            student(4L, roll = 4, name = "IncompleteStudent")
        )
        val marks = listOf(
            MarkEntity(1L, "Hindi", MarkComponent.T1_UT.key, "30"),
            MarkEntity(1L, "Mathematics", MarkComponent.T1_UT.key, "30"),
            MarkEntity(2L, "Hindi", MarkComponent.T1_UT.key, "30"),
            MarkEntity(2L, "Mathematics", MarkComponent.T1_UT.key, "30"),
            MarkEntity(3L, "Hindi", MarkComponent.T1_UT.key, "20"),
            MarkEntity(3L, "Mathematics", MarkComponent.T1_UT.key, "20"),
            // Student 4 only has Hindi entered (Mathematics missing -> incomplete)
            MarkEntity(4L, "Hindi", MarkComponent.T1_UT.key, "30")
        )
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = fullOwner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("5"),
            subjectsByClass = mapOf("5" to subjects),
            allStudents = students,
            allMarks = marks
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "5",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.UT1,
            tieRule = TieBreakRule.DENSE_INCLUDE_ALL_TIED
        )
        val bs = ClassBroadsheetEngine.buildBroadsheet(
            bundle = bundle,
            className = "5",
            section = "A",
            tieRule = TieBreakRule.DENSE_INCLUDE_ALL_TIED,
            marks = scoped.scopedMarks
        )
        assertEquals(1, bs.rows[0].rank)
        assertEquals(1, bs.rows[1].rank)
        assertEquals(2, bs.rows[2].rank) // Dense rank: 1, 1, 2
        assertNull("Incomplete marks student must receive no rank", bs.rows[3].rank)
    }

    @Test
    fun f1_structuralLargeClass_120StudentsBy15Subjects() {
        val subjects = (1..15).map { "Subject_$it" }
        val students = (1..120).map { idx ->
            student(id = idx.toLong(), roll = 121 - idx, name = "छात्र $idx श्रीवास्तव", className = "10", section = "A")
        }
        val marks = mutableListOf<MarkEntity>()
        for (st in students) {
            for ((sIdx, subj) in subjects.withIndex()) {
                val score = 15 + ((st.id.toInt() + sIdx) % 16)
                marks += MarkEntity(st.id, subj, MarkComponent.T1_UT.key, score.toString())
            }
        }
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = fullOwner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("10"),
            subjectsByClass = mapOf("10" to subjects),
            allStudents = students,
            allMarks = marks
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "10",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.UT1
        )
        val bs = ClassBroadsheetEngine.buildBroadsheet(
            bundle = bundle,
            className = "10",
            section = "A",
            marks = scoped.scopedMarks
        )
        assertEquals(15, bs.columns.size)
        assertEquals(120, bs.rows.size)
        assertEquals((1..120).toList(), bs.rows.map { it.rollNo })
        assertTrue(bs.rows.all { it.marksBySubject.size == 15 && it.rank != null })
    }

    // -------------------------------------------------------------------------
    // F2: CSV BOM, RFC-4180 Quoting, Formula Injection Guard, Header & Filename
    // -------------------------------------------------------------------------

    @Test
    fun f2_csvBom_quotingHindiCommasQuotesNewlines_formulaInjectionGuard_andFilenameSanitizing() {
        val subjects = listOf("Hindi", "Math")
        val trickyNames = listOf(
            student(1L, roll = 1, name = "=cmd|'/C calc'!A0", className = "6", section = "B"),
            student(2L, roll = 2, name = "+अमित \"राज\", कक्षा\nद्वितीय", className = "6", section = "B"),
            student(3L, roll = 3, name = "-नितिन", className = "6", section = "B"),
            student(4L, roll = 4, name = "@प्रिया", className = "6", section = "B")
        )
        val marks = trickyNames.flatMap { st ->
            listOf(
                MarkEntity(st.id, "Hindi", MarkComponent.T1_UT.key, "25"),
                MarkEntity(st.id, "Math", MarkComponent.T1_UT.key, "26")
            )
        }
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = fullOwner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("6"),
            subjectsByClass = mapOf("6" to subjects),
            allStudents = trickyNames,
            allMarks = marks
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "6",
            selectedSection = "B",
            examFilter = ResultAnalysisExamFilter.UT1
        )
        val bs = ClassBroadsheetEngine.buildBroadsheet(bundle, "6", "B", marks = scoped.scopedMarks)
        val csv = ClassBroadsheetEngine.buildBroadsheetCsv(
            broadsheet = bs,
            schoolName = "श्री सरस्वती विद्यालय, लखनऊ",
            session = "2026-2027",
            isHindi = false
        )

        // UTF-8 BOM at index 0
        assertEquals('\uFEFF', csv[0])

        val withoutBom = csv.substring(1)
        val lines = withoutBom.lines()
        // 4 metadata header lines + 1 blank line + table header
        assertTrue(lines[0].startsWith("\"School\","))
        assertTrue(lines[1].startsWith("\"Exam\","))
        assertTrue(lines[2].startsWith("\"Class-Section\","))
        assertTrue(lines[3].startsWith("\"Session\","))
        assertEquals("", lines[4])
        assertTrue(lines[5].contains("\"Roll\",\"Name\",\"Hindi (30)\",\"Math (30)\",\"Total\",\"%\",\"Grade\",\"Rank\",\"Result\",\"Remarks\""))

        // OWASP formula injection neutralized with leading apostrophe + RFC-4180 escaped quotes
        assertTrue(csv.contains("\"'=cmd|'/C calc'!A0\""))
        assertTrue(csv.contains("\"'+अमित \"\"राज\"\", कक्षा\nद्वितीय\""))
        assertTrue(csv.contains("\"'-नितिन\""))
        assertTrue(csv.contains("\"'@प्रिया\""))

        // Filename sanitizing (no spaces, no slashes)
        val fileName = ClassBroadsheetEngine.buildBroadsheetCsvFileName(
            className = "Class 10 / Sci",
            section = "A B",
            examFilter = ResultAnalysisExamFilter.HALF_YEARLY,
            generatedAtMs = 1_766_000_000_000L
        )
        assertTrue(fileName.startsWith("Broadsheet_Class_10_Sci_A_B_HALF_YEARLY_"))
        assertTrue(fileName.endsWith(".csv"))
        assertFalse(fileName.contains(" "))
        assertFalse(fileName.contains("/"))
        assertFalse(fileName.contains("\\"))
    }

    // -------------------------------------------------------------------------
    // F4: Permission Evaluator Checks
    // -------------------------------------------------------------------------

    @Test
    fun f4_permissionsEnforceCanViewResultAnalysisAndOwnerOnlyCsv() {
        assertFalse(ResultAnalysisAccessEvaluator.canViewResultAnalysis(restrictedNoResultMember, "sch_1"))
        assertFalse(ResultAnalysisAccessEvaluator.canExportCsv(restrictedNoResultMember))

        val scopedForDenied = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = restrictedNoResultMember,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("5"),
            subjectsByClass = mapOf("5" to listOf("Hindi")),
            allStudents = listOf(student(1L, 1, "Test")),
            allMarks = emptyList()
        )
        assertTrue(scopedForDenied.scopedStudents.isEmpty())
        assertTrue(scopedForDenied.allowedClasses.isEmpty())

        assertTrue(ResultAnalysisAccessEvaluator.canViewResultAnalysis(staffViewerNoCsv, "sch_1"))
        assertFalse(ResultAnalysisAccessEvaluator.canExportCsv(staffViewerNoCsv))

        assertTrue(ResultAnalysisAccessEvaluator.canViewResultAnalysis(fullOwner, "sch_1"))
        assertTrue(ResultAnalysisAccessEvaluator.canExportCsv(fullOwner))
    }

    // -------------------------------------------------------------------------
    // F5: Source Scan of New Engine & PDF Generator Files
    // -------------------------------------------------------------------------

    @Test
    fun f5_newGeneratorAndEngineFilesContainNoForbiddenApisOrFirestore() {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "app/src/main/java/com/example").exists() }
            ?: error("Could not locate repo root from ${File(".").absolutePath}")

        val targets = listOf(
            "app/src/main/java/com/example/domain/ClassBroadsheetEngine.kt",
            "app/src/main/java/com/example/util/ClassBroadsheetPdfGenerator.kt",
            "app/src/main/java/com/example/util/BlankAwardListPdfGenerator.kt"
        )
        val forbidden = listOf(
            "Typeface.create",
            "SimpleDateFormat",
            "Brush.",
            "AlertDialog(",
            "FirebaseFirestore",
            "com.google.firebase.firestore"
        )
        val hits = mutableListOf<String>()
        for (rel in targets) {
            val file = File(repoRoot, rel)
            assertTrue("Expected file to exist: $rel", file.exists())
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                for (token in forbidden) {
                    if (trimmed.contains(token)) {
                        hits += "$rel:${idx + 1} contains '$token'"
                    }
                }
            }
        }
        assertTrue("Forbidden references found in D5-A files:\n${hits.joinToString("\n")}", hits.isEmpty())

        // Also check ResultAnalysisBroadsheetActions.kt contains no AlertDialog/SimpleDateFormat/Brush./FirebaseFirestore
        val uiFile = File(repoRoot, "app/src/main/java/com/example/ui/ResultAnalysisBroadsheetActions.kt")
        assertNotNull(uiFile)
        assertTrue(uiFile.exists())
        val uiText = uiFile.readText()
        assertFalse(uiText.contains("AlertDialog("))
        assertFalse(uiText.contains("SimpleDateFormat"))
        assertFalse(uiText.contains("Brush."))
        assertFalse(uiText.contains("FirebaseFirestore"))
    }
}
