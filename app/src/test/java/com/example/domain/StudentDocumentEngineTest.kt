package com.example.domain

import com.example.data.StudentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudentDocumentEngineTest {

    private val schoolId = "sch_main"
    private val session = "2026-2027"

    private fun makeStudent(
        id: Long = 1L,
        name: String = "Ananya Verma",
        className: String = "Class 5",
        admissionDate: String = "2026-04-02",
        usesTransport: Boolean = false
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = "ADM-$id",
        name = name,
        fatherName = "Suresh Verma",
        motherName = "Meena Verma",
        dob = "2016-05-10",
        mobile = "9876543210",
        address = "Park Road",
        className = className,
        section = "A",
        rollNo = id.toInt(),
        admissionDate = admissionDate,
        usesTransport = usesTransport
    )

    @Test
    fun noteShortPrivacyValidator_rejectsFilesBase64UrisLongDigitsAadhaarPanAndOver80Chars() {
        // Valid clean office note
        val ok = StudentDocumentEngine.validateNoteShort("Verified with original at front desk")
        assertTrue(ok.isValid)
        assertEquals("Verified with original at front desk", ok.sanitizedNote)

        // Blank allowed
        assertTrue(StudentDocumentEngine.validateNoteShort("   ").isValid)

        // > 80 chars rejected
        assertFalse(StudentDocumentEngine.validateNoteShort("a".repeat(81)).isValid)

        // Base64 / data URI / URL / file extensions rejected
        assertFalse(StudentDocumentEngine.validateNoteShort("data:image/png;base64,iVBORw0KGgo").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("https://drive.google.com/file/123").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("content://media/external/images/1").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("birth_cert_scan.pdf").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("student_photo.jpg").isValid)

        // Aadhaar / 12-digit / 10-digit phone / PAN / sensitive labels rejected
        assertFalse(StudentDocumentEngine.validateNoteShort("1234 5678 9012").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("9876543210").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("ABCDE1234F").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("Aadhaar verified ok").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("PAN card copy").isValid)
        assertFalse(StudentDocumentEngine.validateNoteShort("Bank A/c checked").isValid)
    }

    @Test
    fun applicabilityScopes_expiryAutoSurfacing_andOriginalsToReturnOnLeaving() {
        val dtAll = DocumentTypeConfig(id = "d_birth", schoolId = schoolId, name = "Birth Certificate", required = true, applicableTo = DocumentApplicableScope.ALL)
        val dtNew = DocumentTypeConfig(id = "d_tc", schoolId = schoolId, name = "Previous TC", required = true, applicableTo = DocumentApplicableScope.NEW_ADMISSIONS_ONLY)
        val dtClass = DocumentTypeConfig(id = "d_board", schoolId = schoolId, name = "Board Reg", required = true, applicableTo = DocumentApplicableScope.SELECTED_CLASSES, applicableClasses = listOf("Class 10"))
        val dtTrans = DocumentTypeConfig(id = "d_med", schoolId = schoolId, name = "Medical Fitness", required = true, applicableTo = DocumentApplicableScope.TRANSPORT_ONLY, hasExpiry = true)
        val allTypes = listOf(dtAll, dtNew, dtClass, dtTrans)

        val returningTransportStudent = makeStudent(id = 1L, className = "Class 5", admissionDate = "2024-04-01", usesTransport = true)
        val record = StudentDocumentsRecord(
            studentId = "stu_1",
            schoolId = schoolId,
            entries = mapOf(
                "d_birth" to StudentDocumentEntry(status = StudentDocumentStatus.RECEIVED, receivedDateIso = "2024-04-02", originalHeld = true),
                "d_med" to StudentDocumentEntry(status = StudentDocumentStatus.RECEIVED, receivedDateIso = "2025-04-01", expiryDateIso = "2026-03-31", originalHeld = false)
            )
        )

        val summary = StudentDocumentEngine.summarizeStudentDocuments(
            student = returningTransportStudent,
            studentDocId = "stu_1",
            docTypes = allTypes,
            record = record,
            todayIso = "2026-04-15"
        )
        // Applicable: d_birth (ALL) + d_med (TRANSPORT_ONLY). d_tc skipped (2024 admission), d_board skipped (Class 5 != Class 10).
        assertEquals(2, summary.applicableItems.size)
        assertEquals(listOf("Medical Fitness"), summary.expiredNames)
        assertEquals(listOf("Birth Certificate"), summary.originalHeldNames)
        assertTrue(summary.hasPendingRequired) // expired surfaces as needing attention

        // Leaving flow returns originals held
        val toReturn = StudentDocumentEngine.originalDocumentsToReturnOnLeaving(allTypes, record)
        assertEquals(listOf("Birth Certificate"), toReturn)
    }

    @Test
    fun whatsappReminderListsDocumentNamesOnly_andCsvNeutralizesFormulas() {
        val msgEn = StudentDocumentEngine.buildPendingDocumentsWhatsAppMessage(
            studentName = "Ananya Verma",
            className = "Class 5-A",
            schoolName = "Sunrise Public School",
            pendingDocumentNames = listOf("Birth Certificate", "Transfer Certificate"),
            hindi = false
        )
        assertTrue(msgEn.contains("Birth Certificate"))
        assertTrue(msgEn.contains("Transfer Certificate"))
        assertFalse(msgEn.contains("Aadhaar", ignoreCase = true))

        val msgHi = StudentDocumentEngine.buildPendingDocumentsWhatsAppMessage(
            studentName = "अनन्या वर्मा",
            className = "Class 5-A",
            schoolName = "सनराइज़ पब्लिक स्कूल",
            pendingDocumentNames = listOf("Birth Certificate"),
            hindi = true
        )
        assertTrue(msgHi.contains("लंबित दस्तावेज़"))
        assertTrue(msgHi.contains("Birth Certificate"))

        val csv = StudentDocumentEngine.buildPendingDocumentsCsv(
            listOf(
                ClassDocumentPendingRow(
                    studentDocId = "stu_1",
                    studentLongId = 1L,
                    studentName = "=EvilName",
                    className = "Class 5",
                    section = "A",
                    rollNo = "1",
                    guardianPhone = "9876543210",
                    pendingNames = listOf("+Birth Cert"),
                    expiredNames = emptyList(),
                    originalHeldNames = listOf("TC"),
                    receivedCount = 1,
                    requiredTotal = 2
                )
            )
        )
        assertTrue(csv.contains("'=EvilName"))
        assertTrue(csv.contains("'+Birth Cert"))
        assertFalse(csv.contains("9876543210")) // guardian phone NOT leaked in CSV
    }

    @Test
    fun childSummaryContract_strictlyExcludesStockCatalogAndDocumentTrackerKeys() {
        val forbiddenKeys = listOf(
            "documentTypes", "studentDocuments", "documents", "originalHeld", "noteShort",
            "stockItems", "stockCategories", "stockSuppliers", "stockTransfers", "stockTransactions"
        )
        for (key in forbiddenKeys) {
            assertFalse("childSummaries top-level must never expose $key", key in ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS)
            assertFalse("childSummaries fees block must never expose $key", key in ChildSummaryContract.ALLOWED_FEES_KEYS)
        }
    }
}
