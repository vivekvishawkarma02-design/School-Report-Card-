package com.example

import com.example.data.MarkEntity
import com.example.data.StudentEntity
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.DefaultSchoolTemplate
import com.example.domain.DefaultSubjects
import com.example.domain.ExamType
import com.example.domain.MarkComponent
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultAnalysisScopedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies K–12 class ordering in [ResultAnalysisEngine] (preventing 9th–12th from clumping at 1000)
 * and clean K–12 preset templates without regressing the Nursery–8th default template.
 */
class K12PresetAndSortTest {

    @Test
    fun `classSortIndex orders 8th 9th 10th 11th 12th and Roman numerals sequentially`() {
        val raw = listOf("12th", "10th", "9th", "11th", "8th", "Nursery")
        val sorted = raw.sortedBy { ResultAnalysisEngine.classSortIndex(it, emptyList()) }
        assertEquals(listOf("Nursery", "8th", "9th", "10th", "11th", "12th"), sorted)

        val romanRaw = listOf("XII", "IX", "X", "XI", "VIII")
        val romanSorted = romanRaw.sortedBy { ResultAnalysisEngine.classSortIndex(it, emptyList()) }
        assertEquals(listOf("VIII", "IX", "X", "XI", "XII"), romanSorted)
    }

    @Test
    fun `classSortIndex honors explicit classOrder including alias canonicalization`() {
        val classOrder = listOf("9th", "10th", "11th", "12th")
        assertEquals(0, ResultAnalysisEngine.classSortIndex("IX", classOrder))
        assertEquals(1, ResultAnalysisEngine.classSortIndex("10th", classOrder))
        assertEquals(3, ResultAnalysisEngine.classSortIndex("XII", classOrder))
        assertTrue(
            ResultAnalysisEngine.classSortIndex("12th", classOrder) <
                ResultAnalysisEngine.classSortIndex("Diploma", emptyList())
        )
    }

    @Test
    fun `computeBundle comparisonRows sorts 8th through 12th in true grade order when classOrder empty`() {
        val subjects = listOf("ENGLISH", "HINDI")
        val students = listOf(
            StudentEntity(id = 1L, schoolId = 1L, classId = 12L, session = "2026-2027", admNo = "A1", name = "S12", fatherName = "F", motherName = "M", dob = "2009-01-01", mobile = "9000000001", address = "", className = "12th", section = "A", rollNo = 1, isSample = true),
            StudentEntity(id = 2L, schoolId = 1L, classId = 9L, session = "2026-2027", admNo = "A2", name = "S9", fatherName = "F", motherName = "M", dob = "2012-01-01", mobile = "9000000002", address = "", className = "9th", section = "A", rollNo = 1, isSample = true),
            StudentEntity(id = 3L, schoolId = 1L, classId = 10L, session = "2026-2027", admNo = "A3", name = "S10", fatherName = "F", motherName = "M", dob = "2011-01-01", mobile = "9000000003", address = "", className = "10th", section = "A", rollNo = 1, isSample = true),
            StudentEntity(id = 4L, schoolId = 1L, classId = 11L, session = "2026-2027", admNo = "A4", name = "S11", fatherName = "F", motherName = "M", dob = "2010-01-01", mobile = "9000000004", address = "", className = "11th", section = "A", rollNo = 1, isSample = true),
            StudentEntity(id = 5L, schoolId = 1L, classId = 8L, session = "2026-2027", admNo = "A5", name = "S8", fatherName = "F", motherName = "M", dob = "2013-01-01", mobile = "9000000005", address = "", className = "8th", section = "A", rollNo = 1, isSample = true),
        )
        val marks = students.map { st ->
            MarkEntity(
                studentId = st.id,
                subjectName = "ENGLISH",
                componentKey = MarkComponent.T1_UT.key,
                rawValue = "25"
            )
        }
        val scopedData = ResultAnalysisScopedData(
            allowedClasses = listOf("8th", "9th", "10th", "11th", "12th"),
            allowedSectionsByClass = mapOf(
                "8th" to listOf("A"),
                "9th" to listOf("A"),
                "10th" to listOf("A"),
                "11th" to listOf("A"),
                "12th" to listOf("A")
            ),
            subjectsByClassSection = mapOf(
                ("8th" to "A") to subjects,
                ("9th" to "A") to subjects,
                ("10th" to "A") to subjects,
                ("11th" to "A") to subjects,
                ("12th" to "A") to subjects
            ),
            scopedStudents = students,
            scopedMarks = marks,
            isTeacherRestricted = false
        )

        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scopedData,
            schoolDocId = "sch_1",
            selectedClass = null,
            selectedSection = null,
            examFilter = ResultAnalysisExamFilter.UT1,
            classOrder = emptyList()
        )
        assertEquals(
            listOf("8th - A", "9th - A", "10th - A", "11th - A", "12th - A"),
            bundle.comparisonRows.map { it.label }
        )
        assertTrue(ExamType.UT1.label.isNotEmpty())
    }

    @Test
    fun `K12 preset adds 9th-12th while leaving default Nursery-8th template unchanged`() {
        assertEquals(3, DefaultSchoolTemplate.groups.size)
        assertEquals(listOf("Nursery", "LKG", "UKG", "1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th"), DefaultSchoolTemplate.allDefaultClasses)

        assertEquals(5, DefaultSchoolTemplate.k12Groups.size)
        assertEquals(
            listOf("Nursery", "LKG", "UKG", "1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th", "11th", "12th"),
            DefaultSchoolTemplate.allK12Classes
        )
        assertEquals(DefaultSchoolTemplate.KEY_SECONDARY, DefaultSchoolTemplate.inferDefaultGroupKeyForClass("9th"))
        assertEquals(DefaultSchoolTemplate.KEY_SENIOR_SECONDARY, DefaultSchoolTemplate.inferDefaultGroupKeyForClass("12th"))
        assertTrue(DefaultSubjects.forTemplateKey(DefaultSchoolTemplate.KEY_SECONDARY).isNotEmpty())
        assertTrue(DefaultSubjects.forTemplateKey(DefaultSchoolTemplate.KEY_SENIOR_SECONDARY).isNotEmpty())

        val (defaultGroups, defaultClasses) = OrgCloudRepository.buildDefaultTemplateStructures()
        assertEquals(3, defaultGroups.size)
        assertEquals(11, defaultClasses.size)

        val (k12Groups, k12Classes) = OrgCloudRepository.buildK12TemplateStructures()
        assertEquals(5, k12Groups.size)
        assertEquals(15, k12Classes.size)
    }
}
