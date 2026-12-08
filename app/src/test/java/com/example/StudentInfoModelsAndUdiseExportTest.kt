package com.example

import com.example.data.StudentEntity
import com.example.domain.BulkStudentImportEngine
import com.example.domain.DuplicateCandidateInput
import com.example.domain.DuplicateConfidence
import com.example.domain.DuplicateStudentEngine
import com.example.domain.ImportRowEditableValues
import com.example.domain.StudentImportField
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentInfoValidator
import com.example.domain.StudentLifecycle
import com.example.domain.UdiseExportColumn
import com.example.domain.UdiseExportEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class StudentInfoModelsAndUdiseExportTest {

    private fun baseStudent(
        id: Long = 1L,
        schoolId: Long = 1L,
        name: String = "Aarav Sharma",
        fatherName: String = "Rajesh Sharma",
        motherName: String = "Sunita Sharma",
        dob: String = "2016-05-12",
        mobile: String = "9876543210",
        admNo: String = "ADM-101",
        className: String = "5th",
        section: String = "A",
        rollNo: Int = 1,
        address: String = "12 Civil Lines, Lucknow",
        admissionDate: String = "2024-04-01",
        status: String = StudentLifecycle.STATUS_ACTIVE
    ) = StudentEntity(
        id = id,
        schoolId = schoolId,
        session = "2026-2027",
        admNo = admNo,
        name = name,
        fatherName = fatherName,
        motherName = motherName,
        dob = dob,
        mobile = mobile,
        address = address,
        className = className,
        section = section,
        rollNo = rollNo,
        admissionDate = admissionDate,
        status = status
    )

    private fun completeInfo(studentDocId: String = "stu_1") = StudentInfoRecord(
        studentId = studentDocId,
        schoolId = "sch_1",
        pen = "12345678901",
        apaarId = "123456789012",
        aadhaarLast4 = "7890",
        aadhaarOnFile = true,
        gender = "MALE",
        bloodGroup = "O+",
        nationality = "Indian",
        motherTongue = "Hindi",
        socialCategory = "GENERAL",
        district = "Lucknow",
        pincode = "226001",
        bankIfsc = "SBIN0001234",
        parentEmail = "parent@example.com"
    )

    @Test
    fun `StudentInfoValidator enforces aadhaarLast4 only, masking, formats, and 12 mandatory fields`() {
        assertEquals("7890", StudentInfoValidator.sanitizeAadhaarLast4("1234-5678-7890"))
        assertEquals("7890", StudentInfoValidator.sanitizeAadhaarLast4("123456787890"))
        assertEquals("•••• •••• 7890", StudentInfoValidator.formatMaskedAadhaar("7890", true))
        assertEquals("Not added", StudentInfoValidator.formatMaskedAadhaar("", false))

        val bad = StudentInfoRecord(
            studentId = "s1",
            schoolId = "sch_1",
            pen = "12345",
            apaarId = "999",
            aadhaarLast4 = "12",
            parentEmail = "not-an-email",
            bankIfsc = "BAD_IFSC",
            pincode = "012345",
            tcDate = "invalid-date"
        )
        val keys = StudentInfoValidator.validate(bad).map { it.fieldKey }.toSet()
        assertEquals(setOf("pen", "apaarId", "aadhaarLast4", "parentEmail", "bankIfsc", "pincode", "tcDate"), keys)

        val st = baseStudent()
        val info = completeInfo("stu_1")
        assertTrue(StudentInfoValidator.validate(info).isEmpty())
        val compFull = StudentInfoValidator.computeCompleteness(st, info)
        assertTrue(compFull.isCompleteForUdise)
        assertEquals(12, compFull.filledCount)

        val compPartial = StudentInfoValidator.computeCompleteness(st, null)
        assertFalse(compPartial.isCompleteForUdise)
        assertTrue("gender" in compPartial.missingKeys)
        assertTrue("district" in compPartial.missingKeys)
        assertTrue("pincode" in compPartial.missingKeys)
    }

    @Test
    fun `DuplicateStudentEngine matches Hindi transliteration, aliases, typos, excludes siblings, and runs under 100ms on 3000 students`() {
        val existing = listOf(
            baseStudent(id = 1L, name = "Aarav Sharma", fatherName = "Rajesh Sharma", mobile = "9876543210", dob = "2016-05-12", admNo = "ADM-101"),
            baseStudent(id = 2L, name = "Mohammad Kaif Ansari", fatherName = "Imran Ansari", mobile = "9811112222", dob = "2015-08-19", admNo = "ADM-102"),
            baseStudent(id = 3L, name = "Priya Verma", fatherName = "Suresh Verma", mobile = "9922334455", dob = "2016-01-10", admNo = "ADM-103")
        )

        // 1. Hindi Devanagari -> English strong match
        val hindiMatches = DuplicateStudentEngine.findDuplicates(
            DuplicateCandidateInput(
                schoolId = 1L,
                name = "आरव शर्मा",
                fatherName = "राजेश शर्मा",
                dob = "2016-05-12",
                mobile = "9876543210"
            ),
            existingStudents = existing
        )
        assertEquals(1, hindiMatches.size)
        assertEquals(1L, hindiMatches.first().existingStudent.id)
        assertEquals(DuplicateConfidence.STRONG, hindiMatches.first().confidence)

        // 2. Alias Mohd -> Mohammad + different father spelling
        val aliasMatches = DuplicateStudentEngine.findDuplicates(
            DuplicateCandidateInput(
                schoolId = 1L,
                name = "Mohd Kaif Ansari",
                fatherName = "Imran Ansari",
                dob = "2015-08-19"
            ),
            existingStudents = existing
        )
        assertTrue(aliasMatches.any { it.existingStudent.id == 2L && it.confidence == DuplicateConfidence.STRONG })

        // 3. Sibling sharing same mobile must NOT false-trigger duplicate warning
        val siblingMatches = DuplicateStudentEngine.findDuplicates(
            DuplicateCandidateInput(
                schoolId = 1L,
                name = "Ananya Sharma",
                fatherName = "Rajesh Sharma",
                dob = "2018-09-02",
                mobile = "9876543210"
            ),
            existingStudents = existing
        )
        assertTrue("Sibling with distinct first name sharing mobile must not be flagged", siblingMatches.isEmpty())

        // 4. Performance benchmark on 3,000 students (< 100 ms)
        val largeCohort = (1..3000).map { i ->
            baseStudent(
                id = i.toLong(),
                name = "Student $i Kumar",
                fatherName = "Father $i Kumar",
                mobile = "90000${(10000 + i).toString().takeLast(5)}",
                dob = "2016-03-${(i % 28 + 1).toString().padStart(2, '0')}",
                admNo = "ADM-$i",
                rollNo = i
            )
        }
        val index = DuplicateStudentEngine.DuplicateStudentIndex.build(largeCohort)
        val elapsedMs = measureTimeMillis {
            repeat(5) {
                val res = index.findDuplicates(
                    DuplicateCandidateInput(
                        schoolId = 1L,
                        name = "Student 2450 Kumar",
                        fatherName = "Father 2450 Kumar",
                        dob = largeCohort[2449].dob,
                        mobile = largeCohort[2449].mobile
                    )
                )
                assertTrue(res.isNotEmpty())
            }
        }
        assertTrue("5 duplicate queries against 3000-student index took ${elapsedMs}ms (expected < 100ms)", elapsedMs < 100L)
    }

    @Test
    fun `BulkStudentImport auto-maps UDISE+ headers, strips full Aadhaar, and honors overwriteExistingNonEmpty toggle`() {
        val headers = listOf(
            "Adm No", "Student Name", "Class", "Section", "Father Name", "Gender",
            "PEN", "APAAR ID", "Aadhaar Last 4", "District", "Pincode", "Social Category", "Mother Tongue"
        )
        val mapping = BulkStudentImportEngine.autoMapColumns(headers)
        assertEquals(0, mapping[StudentImportField.ADM_NO])
        assertEquals(6, mapping[StudentImportField.PEN])
        assertEquals(7, mapping[StudentImportField.APAAR_ID])
        assertEquals(8, mapping[StudentImportField.AADHAAR_LAST4])
        assertEquals(9, mapping[StudentImportField.DISTRICT])

        val existing = listOf("stu_1" to baseStudent(id = 1L, admNo = "ADM-101", fatherName = "Rajesh Sharma", address = "Original Street"))

        val rows = listOf(
            listOf(
                "ADM-101", "Aarav Sharma", "5th", "A", "Different Father", "Male",
                "12345678901", "123456789012", "123456787890", "Lucknow", "226001", "General", "Hindi"
            )
        )

        // With overwriteExistingNonEmpty = false, non-empty fatherName must NOT be added to diffs, while empty UDISE+ columns update cleanly
        val previewNoOverwrite = BulkStudentImportEngine.validateAndPreviewRows(
            rawRows = rows,
            mapping = mapping,
            validClassNames = listOf("5th"),
            existingStudentsInSession = existing,
            updateMatchingAdmNo = true,
            overwriteExistingNonEmpty = false
        )
        assertEquals(1, previewNoOverwrite.rows.size)
        val row = previewNoOverwrite.rows.first()
        assertEquals("7890", row.values.aadhaarLast4)
        assertTrue(
            "Pasting 12 digits in aadhaarLast4 must emit a truncation warning",
            row.problems.any { !it.isBlocking && it.kind == com.example.domain.ImportRowProblemKind.INVALID_UDISE_FIELD }
        )
        assertFalse(
            "With overwriteExistingNonEmpty=false, existing non-empty Father Name must not be overwritten",
            row.updateDiffs.any { it.fieldLabel.contains("Father", ignoreCase = true) }
        )
        assertTrue(row.values.hasAnyStudentInfoValues())
    }

    @Test
    fun `UdiseExportEngine excludes Aadhaar last4 by default, flags duplicates & incomplete markers, and builds chunked UTF8 BOM CSV`() = runBlocking {
        val defaults = UdiseExportEngine.defaultSelectedColumns()
        assertFalse(
            "Aadhaar Last 4 MUST NOT be included by default",
            UdiseExportColumn.AADHAAR_LAST_4 in defaults
        )

        val st1 = baseStudent(id = 1L, admNo = "ADM-101", rollNo = 1)
        val st2 = baseStudent(id = 2L, admNo = "ADM-102", name = "Riya Verma", rollNo = 2, address = "")
        val info1 = completeInfo("stu_1").copy(pen = "11111111111")
        val info2 = completeInfo("stu_2").copy(pen = "11111111111", district = "") // duplicate PEN & missing district

        val report = UdiseExportEngine.validateForUdiseExport(
            studentsWithDocIds = listOf("stu_1" to st1, "stu_2" to st2),
            infoByStudentDocId = mapOf("stu_1" to info1, "stu_2" to info2)
        )
        assertEquals(2, report.totalStudents)
        assertEquals(0, report.readyCount) // both share duplicate PEN!
        assertEquals(2, report.incompleteCount)
        assertTrue("11111111111" in report.duplicatePenValues)

        val progressMarks = mutableListOf<Int>()
        val largeList = (1..450).map { i ->
            "stu_$i" to baseStudent(id = i.toLong(), admNo = "ADM-$i", rollNo = i)
        }
        val infoMap = mapOf("stu_1" to info1) // st1 has info, others incomplete -> tests Incomplete marker
        val csv = UdiseExportEngine.buildUdiseCsvInChunks(
            studentsWithDocIds = largeList,
            infoByStudentDocId = infoMap,
            selectedColumns = UdiseExportEngine.orderedSelectedColumns(defaults),
            onProgress = { processed, _ -> progressMarks += processed }
        )
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith(UdiseExportEngine.UTF8_BOM))
        assertEquals(listOf(200, 400, 450), progressMarks)
        assertFalse("CSV default export must never have Aadhaar Last 4 header", csv.contains("Aadhaar Last 4"))
        assertTrue(csv.contains("Incomplete ("))
        assertTrue(csv.contains("Complete"))

        // Verify explicit opt-in outputs ONLY last 4 digits even if polluted input exists
        val csvWithAadhaar = UdiseExportEngine.buildUdiseCsvInChunks(
            studentsWithDocIds = listOf("stu_1" to st1),
            infoByStudentDocId = mapOf("stu_1" to info1.copy(aadhaarLast4 = "999988887890")),
            selectedColumns = listOf(UdiseExportColumn.STUDENT_NAME, UdiseExportColumn.AADHAAR_LAST_4)
        )
        assertTrue(csvWithAadhaar.contains("7890"))
        assertFalse(csvWithAadhaar.contains("99998888"))

        // Verify cooperative cancellation aborts mid-chunk cleanly
        var cancelledCaught = false
        try {
            coroutineScope {
                val job = launch {
                    UdiseExportEngine.buildUdiseCsvInChunks(
                        studentsWithDocIds = largeList,
                        infoByStudentDocId = emptyMap(),
                        selectedColumns = UdiseExportEngine.orderedSelectedColumns(defaults),
                        onProgress = { _, _ -> this@launch.cancel() }
                    )
                }
                job.join()
                if (job.isCancelled) cancelledCaught = true
            }
        } catch (_: CancellationException) {
            cancelledCaught = true
        }
        assertTrue(cancelledCaught)
    }
}
