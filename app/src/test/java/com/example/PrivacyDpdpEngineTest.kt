package com.example

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ConsentChannel
import com.example.domain.ConsentEntry
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.ConsentPurposeEffectKind
import com.example.domain.ConsentPurposeQuickStart
import com.example.domain.ConsentRegisterEngine
import com.example.domain.ConsentStatus
import com.example.domain.DataCategoryInventoryBuilder
import com.example.domain.DataCategoryKey
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DataPrincipalRequestStatus
import com.example.domain.DataPrincipalRequestType
import com.example.domain.DataRequestEngine
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DocumentTypeConfig
import com.example.domain.FeeReceiptRecord
import com.example.domain.PaymentMode
import com.example.domain.StudentDocumentStatus
import com.example.domain.IncidentLogRecord
import com.example.domain.IncidentLogValidator
import com.example.domain.IncidentStatus
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.PrivacyNoticeTemplateRenderer
import com.example.domain.RetentionCategory
import com.example.domain.RetentionEvaluator
import com.example.domain.RetentionRuleEntry
import com.example.domain.RetentionRuleMode
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentConsentRecord
import com.example.domain.StudentDataCopyBuilder
import com.example.domain.StudentDataCopyInput
import com.example.domain.StudentDataCopyOptions
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentsRecord
import com.example.domain.StudentErasureExecutor
import com.example.domain.StudentErasureInventory
import com.example.domain.StudentErasureOptions
import com.example.domain.StudentErasurePlanner
import com.example.domain.StudentErasureStore
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentLifecycle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure JVM unit & architecture tests for TASK M6 (Privacy & DPDP Readiness).
 */
class PrivacyDpdpEngineTest {

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public Academy",
        address = "12 MG Road, Lucknow"
    )

    private val activeStudent = StudentEntity(
        id = 101L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-2026-0042",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-04-12",
        mobile = "9876543210",
        address = "45 Civil Lines, Lucknow",
        className = "5th",
        section = "A",
        rollNo = 7,
        photoBase64 = "FAKE_BASE64_PHOTO_PAYLOAD",
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private val otherStudent = StudentEntity(
        id = 102L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-2026-0099",
        name = "Meera Verma",
        fatherName = "Suresh Verma",
        motherName = "Kavita Verma",
        dob = "2016-08-20",
        mobile = "9999888877",
        address = "88 Gomti Nagar",
        className = "5th",
        section = "A",
        rollNo = 8,
        status = StudentLifecycle.STATUS_ACTIVE
    )

    // -------------------------------------------------------------------------
    // 1. Defaults & Zero Hard-Coded Legal Periods
    // -------------------------------------------------------------------------

    @Test
    fun defaultProfileAndRetentionHaveZeroHardCodedPeriodsAndStartOff() {
        val profile = SchoolPrivacyProfile(schoolId = "school_1")
        assertEquals(0, profile.responseTimePromiseDays)
        assertTrue(profile.consentPurposes.isEmpty())
        assertFalse(profile.requireConsentBeforeAdmissionComplete)
        assertFalse(profile.hasGrievanceContact)

        val starters = ConsentPurposeQuickStart.starterPurposes()
        assertEquals(5, starters.size)
        assertTrue(starters.any { it.effectKind == ConsentPurposeEffectKind.PARENT_APP })
        assertTrue(starters.any { it.effectKind == ConsentPurposeEffectKind.PHOTO_USE })
        assertTrue(starters.any { it.effectKind == ConsentPurposeEffectKind.WHATSAPP })

        val retention = SchoolRetentionSettings(schoolId = "school_1")
        assertEquals(14, RetentionCategory.entries.size)
        assertEquals(RetentionRuleMode.KEEP, retention.ruleFor(RetentionCategory.LIBRARY_RECORDS).mode)
        assertEquals(RetentionRuleMode.KEEP, retention.ruleFor(RetentionCategory.CURRICULUM_PLANS).mode)
        assertEquals(RetentionRuleMode.KEEP, retention.ruleFor(RetentionCategory.DRIVER_APP_LINK_DATA).mode)
        assertFalse(retention.hasAnyActiveFlagRule())
        RetentionCategory.entries.forEach { cat ->
            val rule = retention.ruleFor(cat)
            assertEquals(RetentionRuleMode.KEEP, rule.mode)
            assertEquals(0, rule.years)
            assertFalse(rule.isActiveFlagRule)
        }
    }

    // -------------------------------------------------------------------------
    // 2. Consent Register, Validation, CSV & Withdrawal Effects
    // -------------------------------------------------------------------------

    @Test
    fun consentRegisterRejectsAadhaarAndPanAndValidatesRequiredFields() {
        assertFalse(ConsentRegisterEngine.validateNoSensitiveIdNumbers("Aadhaar 2345 6789 0123").isValid)
        assertFalse(ConsentRegisterEngine.validateNoSensitiveIdNumbers("PAN ABCDE1234F").isValid)
        assertFalse(ConsentRegisterEngine.validateNoSensitiveIdNumbers("ID 123456789012").isValid)
        assertTrue(ConsentRegisterEngine.validateNoSensitiveIdNumbers("Rajesh Sharma (Father)").isValid)

        val missingName = ConsentEntry(
            purposeKey = "school_records",
            status = ConsentStatus.GIVEN,
            givenByName = "   "
        )
        assertFalse(ConsentRegisterEngine.validateConsentEntry(missingName).isValid)

        val idInReason = ConsentEntry(
            purposeKey = "photo_use",
            status = ConsentStatus.WITHDRAWN,
            withdrawalReason = "Parent Aadhaar 234567890123 requested stop"
        )
        assertFalse(ConsentRegisterEngine.validateConsentEntry(idInReason).isValid)

        val validEntry = ConsentEntry(
            purposeKey = "school_records",
            status = ConsentStatus.GIVEN,
            givenByName = "Rajesh Sharma",
            givenByRelation = "Father",
            consentDateIso = "2026-04-01",
            channel = ConsentChannel.PAPER_FORM
        )
        assertTrue(ConsentRegisterEngine.validateConsentEntry(validEntry).isValid)
    }

    @Test
    fun consentCompletenessClassReportCsvAndWhatsAppReminderWorkCleanly() {
        val purposes = ConsentPurposeQuickStart.starterPurposes()
        val record = StudentConsentRecord(
            studentId = "stu_101",
            schoolId = "school_1",
            entries = mapOf(
                purposes[0].key to ConsentEntry(
                    purposeKey = purposes[0].key,
                    status = ConsentStatus.GIVEN,
                    givenByName = "Rajesh Sharma"
                ),
                purposes[1].key to ConsentEntry(
                    purposeKey = purposes[1].key,
                    status = ConsentStatus.WITHDRAWN
                )
            )
        )

        val summary = ConsentRegisterEngine.evaluateCompleteness(purposes, record)
        assertEquals(5, summary.totalActivePurposes)
        assertEquals(1, summary.givenCount)
        assertEquals(1, summary.withdrawnCount)
        assertEquals(3, summary.pendingCount)
        assertTrue(summary.hasAnyPending)
        assertTrue(ConsentRegisterEngine.hasPendingConsent(purposes, record))

        // Admission consent gate OFF by default
        val profileGateOff = SchoolPrivacyProfile(
            schoolId = "school_1",
            consentPurposes = purposes,
            requireConsentBeforeAdmissionComplete = false
        )
        assertTrue(ConsentRegisterEngine.hasMissingRequiredAdmissionConsent(profileGateOff, emptySet()).isEmpty())

        // Admission consent gate ON -> flags missing required purposes
        val profileGateOn = profileGateOff.copy(requireConsentBeforeAdmissionComplete = true)
        val missingRequired = ConsentRegisterEngine.hasMissingRequiredAdmissionConsent(profileGateOn, emptySet())
        assertTrue(missingRequired.isNotEmpty())
        assertTrue(missingRequired.all { it.requiredForAdmission })

        // Class pending report & formula-safe CSV
        val formulaStudent = activeStudent.copy(name = "=HYPERLINK(\"http://evil\")")
        val pendingRows = ConsentRegisterEngine.buildClassPendingReport(
            students = listOf(formulaStudent, otherStudent),
            studentDocIdByLongId = mapOf(101L to "stu_101", 102L to "stu_102"),
            purposes = purposes,
            recordsByStudentId = mapOf("stu_101" to record),
            classFilter = "5th"
        )
        assertEquals(2, pendingRows.size)
        val csv = ConsentRegisterEngine.buildClassPendingCsv(pendingRows)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"'=HYPERLINK"))

        // WhatsApp reminder sanitizes sensitive numbers
        val reminder = ConsentRegisterEngine.buildWhatsAppPendingReminder(
            studentName = "Aarav Sharma",
            schoolName = "Sunrise Public Academy",
            pendingPurposeNames = listOf("Parent App Access", "Photo Use 2345 6789 0123"),
            grievanceContactLine = "privacy@sunrise.edu",
            isHindi = false
        )
        assertTrue(reminder.contains("Aarav Sharma"))
        assertTrue(reminder.contains("Parent App Access"))
        assertFalse(reminder.contains("2345 6789 0123"))
    }

    @Test
    fun consentWithdrawalEffectsMapExplicitlyAndSuppressPhotoInChildSummary() {
        val purposes = ConsentPurposeQuickStart.starterPurposes()
        val parentKey = purposes.first { it.effectKind == ConsentPurposeEffectKind.PARENT_APP }.key
        val photoKey = purposes.first { it.effectKind == ConsentPurposeEffectKind.PHOTO_USE }.key
        val waKey = purposes.first { it.effectKind == ConsentPurposeEffectKind.WHATSAPP }.key
        val generalKey = purposes.first { it.effectKind == ConsentPurposeEffectKind.GENERAL }.key

        val eParent = ConsentRegisterEngine.planWithdrawalEffect(purposes, parentKey)
        assertTrue(eParent.revokeParentAppAccess)
        assertFalse(eParent.hideStudentPhoto)

        val ePhoto = ConsentRegisterEngine.planWithdrawalEffect(purposes, photoKey)
        assertTrue(ePhoto.hideStudentPhoto)
        assertFalse(ePhoto.revokeParentAppAccess)

        val eWa = ConsentRegisterEngine.planWithdrawalEffect(purposes, waKey)
        assertTrue(eWa.disableWhatsAppShare)

        val eGen = ConsentRegisterEngine.planWithdrawalEffect(purposes, generalKey)
        assertTrue(eGen.showGeneralWarningChip)

        // Verify ChildSummaryEngine respects suppressPhoto = true
        val baseInput = ChildSummaryBuildInput(
            orgId = "org_1",
            schoolDocId = "school_1",
            school = sampleSchool,
            studentDocId = "stu_101",
            student = activeStudent,
            session = "2026-2027",
            todayIso = "2026-04-15",
            nowMs = 1_776_211_200_000L,
            existingPhotoUrl = "https://example.com/photos/aarav.jpg",
            suppressPhoto = false
        )
        val withPhoto = ChildSummaryEngine.buildSummary(baseInput)
        assertEquals("https://example.com/photos/aarav.jpg", withPhoto.payload["photoUrl"])

        val suppressed = ChildSummaryEngine.buildSummary(baseInput.copy(suppressPhoto = true))
        assertNull(suppressed.payload["photoUrl"])
        assertFalse(suppressed.payload.containsKey("photoUrl"))
    }

    // -------------------------------------------------------------------------
    // 3. Data Inventory & Privacy Notice Template Renderer
    // -------------------------------------------------------------------------

    @Test
    fun dataInventoryCoversAll12CategoriesAndParentAppFieldsMatchContractAllowList() {
        val profile = SchoolPrivacyProfile(
            schoolId = "school_1",
            dataControllerName = "Sunrise Educational Trust",
            grievanceOfficerName = "Mrs. Ananya Mishra",
            grievanceOfficerEmail = "privacy@sunrise.edu",
            grievanceOfficerPhone = "+91 98111 22233",
            responseTimePromiseDays = 15,
            categoryPurposeOverrides = mapOf(
                DataCategoryKey.PHOTOS.id to "Used only for printed ID cards with guardian consent."
            )
        )
        val rows = DataCategoryInventoryBuilder.build(profile, SchoolRetentionSettings("school_1"), isHindi = false)
        assertEquals(13, rows.size)
        assertTrue(rows.any { it.key == DataCategoryKey.DRIVER_APP_LINK })
        rows.forEach { row ->
            row.parentAppAllowedFields.forEach { field ->
                assertTrue(
                    "Parent app field '$field' must be inside ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS",
                    field in ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS
                )
            }
        }
        val photosRow = rows.first { it.key == DataCategoryKey.PHOTOS }
        assertTrue(photosRow.isCustomPurpose)
        assertEquals("Used only for printed ID cards with guardian consent.", photosRow.purposeText)

        // Verify Privacy Notice sections & HTML escaping + Lawyer/CA disclaimers
        val xssProfile = profile.copy(dataControllerName = "Sunrise <script>alert(1)</script> Academy")
        val html = PrivacyNoticeTemplateRenderer.renderHtml(xssProfile, "Sunrise Academy", isHindi = false)
        assertTrue(html.contains(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN))
        assertTrue(html.contains(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_HI))
        assertTrue(html.contains("Mrs. Ananya Mishra"))
        assertTrue(html.contains("privacy@sunrise.edu"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;"))

        val sectionsHi = PrivacyNoticeTemplateRenderer.buildSections(profile, "Sunrise Academy", isHindi = true)
        assertEquals(7, sectionsHi.size)
        assertTrue(sectionsHi.first().body.contains("वकील/CA"))
    }

    // -------------------------------------------------------------------------
    // 4. Data-Principal Requests & Incident Log
    // -------------------------------------------------------------------------

    @Test
    fun dataRequestDueDateOverdueCountersAndValidationWork() {
        // Zero responseTimePromiseDays -> blank due date (no hard-coded legal period)
        assertEquals("", DataRequestEngine.computeDueDateIso("2026-04-01", 0))
        // Custom 15-day school promise
        assertEquals("2026-04-16", DataRequestEngine.computeDueDateIso("2026-04-01", 15))
        // Leap-year rollover check (2024-02-28 + 2 = 2024-03-01)
        assertEquals("2024-03-01", DataRequestEngine.computeDueDateIso("2024-02-28", 2))

        val openOverdue = DataPrincipalRequestRecord(
            id = "req_1",
            schoolId = "school_1",
            type = DataPrincipalRequestType.ACCESS_COPY,
            requestedByName = "Rajesh Sharma",
            receivedDateIso = "2026-04-01",
            dueDateIso = "2026-04-10",
            status = DataPrincipalRequestStatus.OPEN
        )
        val closedPastDue = openOverdue.copy(
            id = "req_2",
            status = DataPrincipalRequestStatus.DONE
        )
        val openFuture = openOverdue.copy(
            id = "req_3",
            dueDateIso = "2026-04-25",
            status = DataPrincipalRequestStatus.IN_PROGRESS
        )

        assertTrue(DataRequestEngine.isOverdue(openOverdue, "2026-04-15"))
        assertFalse(DataRequestEngine.isOverdue(closedPastDue, "2026-04-15"))
        assertFalse(DataRequestEngine.isOverdue(openFuture, "2026-04-15"))

        val counts = DataRequestEngine.counters(listOf(openOverdue, closedPastDue, openFuture), "2026-04-15")
        assertEquals(2, counts.openCount)
        assertEquals(1, counts.overdueCount)
        assertEquals(1, counts.closedCount)
        assertEquals(3, counts.totalCount)

        // Validation rejects Aadhaar inside details
        val badReq = openOverdue.copy(details = "Check Aadhaar 9988 7766 5544")
        assertFalse(DataRequestEngine.validate(badReq).isValid)
        assertTrue(DataRequestEngine.validate(openOverdue).isValid)
    }

    @Test
    fun incidentLogValidatorEnforcesRequiredFieldsAndBlocksIdNumbers() {
        val valid = IncidentLogRecord(
            id = "inc_1",
            schoolId = "school_1",
            discoveredDateIso = "2026-04-14",
            whatHappened = "Printed class list left in staff room; retrieved within 10 minutes.",
            affectedCategories = listOf("Student identity"),
            approxStudentCount = 18,
            containmentSteps = "Secured printouts and reminded staff of clean-desk checklist.",
            status = IncidentStatus.CONTAINED
        )
        assertTrue(IncidentLogValidator.validate(valid).isValid)
        assertFalse(IncidentLogValidator.validate(valid.copy(discoveredDateIso = "bad-date")).isValid)
        assertFalse(IncidentLogValidator.validate(valid.copy(whatHappened = "   ")).isValid)
        assertFalse(IncidentLogValidator.validate(valid.copy(containmentSteps = "PAN ABCDE1234F leaked")).isValid)
    }

    // -------------------------------------------------------------------------
    // 5. Per-Student Data Copy (Chunked, Scoped, Safe Exclusions)
    // -------------------------------------------------------------------------

    @Test
    fun studentDataCopyExcludesOtherStudentsInternalDataFullAadhaarAndRespectsPhotoConsent() = runBlocking {
        val purposes = ConsentPurposeQuickStart.starterPurposes()
        val photoPurposeKey = purposes.first { it.effectKind == ConsentPurposeEffectKind.PHOTO_USE }.key
        val progressSteps = mutableListOf<Pair<Int, Int>>()

        val sheet = StudentAttendanceSheet(
            id = "att_1",
            schoolId = "school_1",
            session = "2026-2027",
            className = "5th",
            section = "A",
            date = "2026-04-10",
            entries = mapOf(
                "stu_101" to StudentAttendanceEntry(status = StudentAttendanceStatus.PRESENT),
                "stu_102" to StudentAttendanceEntry(status = StudentAttendanceStatus.ABSENT)
            )
        )
        val ownMark = MarkEntity(
            studentId = 101L,
            subjectName = "Mathematics",
            componentKey = "HALF_YEARLY",
            rawValue = "88"
        )
        val otherMark = MarkEntity(
            studentId = 102L,
            subjectName = "SecretOtherSubject",
            componentKey = "HALF_YEARLY",
            rawValue = "99"
        )
        val ownReceipt = FeeReceiptRecord(
            id = "rec_own",
            schoolId = "school_1",
            session = "2026-2027",
            receiptNumber = "RCP-001",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            receiptDateIso = "2026-04-05",
            studentId = "stu_101",
            studentName = "Aarav Sharma",
            studentAdmNo = "ADM-2026-0042",
            fatherName = "Rajesh Sharma",
            className = "5th",
            section = "A",
            rollNo = 7,
            lineItems = emptyList(),
            totalBeforeConcession = 2500,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 2500,
            amountPaid = 2500,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            receivedByUid = "uid_owner",
            receivedByName = "Owner",
            issuedAtMs = 1_776_211_200_000L
        )
        val otherReceipt = ownReceipt.copy(
            id = "rec_other",
            receiptNumber = "RCP-999-OTHER",
            sequenceNo = 2,
            studentId = "stu_102",
            studentName = "Meera Verma",
            studentAdmNo = "ADM-2026-0099",
            fatherName = "Suresh Verma",
            amountPaid = 9999,
            paymentMode = PaymentMode.CASH
        )
        val udise = StudentInfoRecord(
            studentId = "stu_101",
            schoolId = "school_1",
            pen = "PEN12345678",
            aadhaarLast4 = "4321",
            bloodGroup = "B+"
        )
        val docTypes = listOf(DocumentTypeConfig(id = "birth_cert", schoolId = "school_1", name = "Birth Certificate"))
        val docsRecord = StudentDocumentsRecord(
            studentId = "stu_101",
            schoolId = "school_1",
            entries = mapOf("birth_cert" to StudentDocumentEntry(status = StudentDocumentStatus.RECEIVED, receivedDateIso = "2026-04-02"))
        )

        val baseInput = StudentDataCopyInput(
            school = sampleSchool,
            schoolDocId = "school_1",
            student = activeStudent,
            studentDocId = "stu_101",
            generatedDateIso = "2026-04-15",
            siblingNamesOnly = listOf("Ananya Sharma"),
            attendanceSheets = listOf(sheet),
            marks = listOf(ownMark, otherMark),
            feeReceipts = listOf(ownReceipt, otherReceipt),
            documentTypes = docTypes,
            documentsRecord = docsRecord,
            consentPurposes = purposes,
            consentRecord = null,
            studentInfo = udise,
            options = StudentDataCopyOptions(includePhoto = false)
        )

        val copyDefault = StudentDataCopyBuilder.build(baseInput) { step, total ->
            progressSteps += step to total
        }
        assertEquals((1..8).map { it to 8 }, progressSteps)
        assertFalse(copyDefault.includedPhoto)
        assertEquals(9, copyDefault.sections.size)
        assertTrue(copyDefault.sections.last().titleEn.contains("Library", ignoreCase = true))
        assertTrue(copyDefault.jsonText.contains("Aarav Sharma"))
        assertTrue(copyDefault.jsonText.contains("RCP-001"))
        assertTrue(copyDefault.jsonText.contains("Mathematics"))
        assertTrue(copyDefault.jsonText.contains("XXXX-XXXX-4321"))
        assertTrue(copyDefault.jsonText.contains("Ananya Sharma"))
        assertFalse(copyDefault.jsonText.contains("RCP-999-OTHER"))
        assertFalse(copyDefault.jsonText.contains("SecretOtherSubject"))
        assertFalse(copyDefault.jsonText.contains("Meera Verma"))

        // Opt-in photo works when photo consent is not withdrawn
        val copyWithPhoto = StudentDataCopyBuilder.build(
            baseInput.copy(options = StudentDataCopyOptions(includePhoto = true))
        )
        assertTrue(copyWithPhoto.includedPhoto)

        // Photo consent withdrawn overrides includePhoto = true
        val withdrawnConsent = StudentConsentRecord(
            studentId = "stu_101",
            schoolId = "school_1",
            entries = mapOf(photoPurposeKey to ConsentEntry(purposeKey = photoPurposeKey, status = ConsentStatus.WITHDRAWN))
        )
        val copyPhotoWithdrawn = StudentDataCopyBuilder.build(
            baseInput.copy(
                consentRecord = withdrawnConsent,
                options = StudentDataCopyOptions(includePhoto = true)
            )
        )
        assertFalse(copyPhotoWithdrawn.includedPhoto)
        assertTrue(copyPhotoWithdrawn.jsonText.contains("Excluded (photo consent withdrawn)"))
    }

    // -------------------------------------------------------------------------
    // 6. Retention Evaluator & Owner-Gated Erasure Planner / Executor
    // -------------------------------------------------------------------------

    @Test
    fun retentionEvaluatorIsOffByDefaultAndFlagsOnlyOldLeftStudentsNeverActive() {
        val oldLeft = activeStudent.copy(
            id = 201L,
            name = "Old Left Student",
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2021-03-31"
        )
        val recentLeft = activeStudent.copy(
            id = 202L,
            name = "Recent Left Student",
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2025-04-01"
        )
        val all = listOf(activeStudent, oldLeft, recentLeft)
        val idMap = mapOf(101L to "stu_101", 201L to "stu_201", 202L to "stu_202")

        // Default OFF -> empty list
        val flaggedDefault = RetentionEvaluator.findFlaggedLeftStudents(
            students = all,
            studentDocIdByLongId = idMap,
            certificates = emptyList(),
            schoolDocId = "school_1",
            retentionSettings = SchoolRetentionSettings(schoolId = "school_1"),
            todayIso = "2026-04-15"
        )
        assertTrue(flaggedDefault.isEmpty())

        // Turn ON 3-year review flag for LEFT_STUDENT_IDENTITY_CONTACT
        val enabledSettings = SchoolRetentionSettings(
            schoolId = "school_1",
            rulesByCategoryId = mapOf(
                RetentionCategory.LEFT_STUDENT_IDENTITY_CONTACT.id to RetentionRuleEntry(
                    categoryId = RetentionCategory.LEFT_STUDENT_IDENTITY_CONTACT.id,
                    mode = RetentionRuleMode.FLAG_AFTER_YEARS,
                    years = 3
                )
            )
        )
        val flagged = RetentionEvaluator.findFlaggedLeftStudents(
            students = all,
            studentDocIdByLongId = idMap,
            certificates = emptyList(),
            schoolDocId = "school_1",
            retentionSettings = enabledSettings,
            todayIso = "2026-04-15"
        )
        assertEquals(1, flagged.size)
        assertEquals("stu_201", flagged.first().studentDocId)
        assertEquals(listOf(RetentionCategory.LEFT_STUDENT_IDENTITY_CONTACT), flagged.first().flaggedCategories)
    }

    private class FakeStudentErasureStore : StudentErasureStore {
        val studentProfiles = linkedMapOf(
            "school_1/stu_101" to "Aarav Sharma",
            "school_1/stu_102" to "Meera Verma",
            "school_2/stu_101" to "Other School Student"
        )
        val clearedPhotos = mutableSetOf<String>()
        val deletedDocs = mutableListOf<Triple<String, String, String>>()
        val scrubbedConsents = mutableListOf<String>()
        val revokedCodes = mutableListOf<String>()
        val feeReceipts = linkedMapOf(
            "rec_own_1" to "Aarav Sharma",
            "rec_own_2" to "Aarav Sharma",
            "rec_other_1" to "Meera Verma"
        )
        val auditLogs = mutableListOf<String>()

        override suspend fun anonymiseStudentProfile(
            orgId: String,
            schoolDocId: String,
            studentDocId: String,
            anonymisedName: String,
            clearPhoto: Boolean
        ) {
            studentProfiles["$schoolDocId/$studentDocId"] = anonymisedName
            if (clearPhoto) clearedPhotos += "$schoolDocId/$studentDocId"
        }

        override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
            deletedDocs += Triple(orgId, collection, docId)
        }

        override suspend fun scrubConsentRecord(orgId: String, schoolDocId: String, studentDocId: String) {
            scrubbedConsents += "$schoolDocId/$studentDocId"
        }

        override suspend fun revokeParentLinkCodesBatch(orgId: String, codesChunk: List<String>) {
            revokedCodes += codesChunk
        }

        override suspend fun anonymiseFeeReceiptsBatch(
            orgId: String,
            receiptDocIdsChunk: List<String>,
            anonymisedName: String
        ) {
            receiptDocIdsChunk.forEach { id -> feeReceipts[id] = anonymisedName }
        }

        override suspend fun deleteSchoolSubcollectionDocsBatch(
            orgId: String,
            schoolDocId: String,
            subcollection: String,
            docIdsChunk: List<String>
        ) {
            docIdsChunk.forEach { deletedDocs += Triple(orgId, "$schoolDocId/$subcollection", it) }
        }

        override suspend fun deleteOrgSubcollectionDocsBatch(
            orgId: String,
            collection: String,
            docIdsChunk: List<String>
        ) {
            docIdsChunk.forEach { deletedDocs += Triple(orgId, collection, it) }
        }

        override suspend fun writeCountsOnlyAuditLog(orgId: String, schoolDocId: String, summaryCountsOnly: String) {
            auditLogs += summaryCountsOnly
        }
    }

    @Test
    fun studentErasureDryRunLiveRunScopeIsolationCancelResumeAndCountsOnlyAudit() = runBlocking {
        val inventory = StudentErasureInventory(
            studentDocId = "stu_101",
            schoolDocId = "school_1",
            hasStudentDoc = true,
            hasPhoto = true,
            hasStudentInfoDoc = true,
            hasStudentDocumentsDoc = true,
            hasConsentRecordDoc = true,
            hasChildSummaryDoc = true,
            activeParentLinkCodes = listOf("CODE1111", "CODE2222"),
            feeReceiptDocIds = listOf("rec_own_1", "rec_own_2")
        )

        // 1. Dry-run mutates ZERO docs
        val dryStore = FakeStudentErasureStore()
        val dryPlan = StudentErasurePlanner.buildPlan(
            orgId = "org_1",
            inventory = inventory,
            admNo = "ADM-2026-0042",
            options = StudentErasureOptions(keepFeeLedgerAndReceipts = true, dryRun = true)
        )
        assertEquals("Former student #0042", dryPlan.anonymisedDisplayLabel)
        assertEquals(2, dryPlan.preservedFeeReceiptCount)
        val dryRes = StudentErasureExecutor.execute(dryPlan, dryStore)
        assertTrue(dryRes.completed)
        assertTrue(dryRes.dryRun)
        assertEquals(0, dryRes.totalDocOpsExecuted)
        assertEquals("Aarav Sharma", dryStore.studentProfiles["school_1/stu_101"])
        assertTrue(dryStore.deletedDocs.isEmpty())
        assertTrue(dryStore.auditLogs.isEmpty())

        // 2. Live run with mid-run cancel + resume preserves fee receipts & never touches other student/school
        val liveStore = FakeStudentErasureStore()
        val livePlan = StudentErasurePlanner.buildPlan(
            orgId = "org_1",
            inventory = inventory,
            admNo = "ADM-2026-0042",
            options = StudentErasureOptions(keepFeeLedgerAndReceipts = true, dryRun = false, backupConfirmed = true)
        )
        var stepsBeforeCancel = 0
        val partialRes = StudentErasureExecutor.execute(
            plan = livePlan,
            store = liveStore,
            resumeFromStepIndex = 0,
            isCancelled = { stepsBeforeCancel >= 3 },
            onProgress = { done, _, _ -> stepsBeforeCancel = done }
        )
        assertFalse(partialRes.completed)
        assertTrue(partialRes.cancelled)
        assertEquals(3, partialRes.nextResumeStepIndex)
        assertTrue(liveStore.auditLogs.isEmpty())

        val resumedRes = StudentErasureExecutor.execute(
            plan = livePlan,
            store = liveStore,
            resumeFromStepIndex = partialRes.nextResumeStepIndex
        )
        assertTrue(resumedRes.completed)
        assertFalse(resumedRes.cancelled)

        // Target student & receipts anonymised; receipt docs preserved
        assertEquals("Former student #0042", liveStore.studentProfiles["school_1/stu_101"])
        assertTrue("school_1/stu_101" in liveStore.clearedPhotos)
        assertEquals("Former student #0042", liveStore.feeReceipts["rec_own_1"])
        assertEquals("Former student #0042", liveStore.feeReceipts["rec_own_2"])
        assertEquals(listOf("CODE1111", "CODE2222"), liveStore.revokedCodes)
        assertEquals(listOf("school_1/stu_101"), liveStore.scrubbedConsents)

        // Other student & other school completely untouched!
        assertEquals("Meera Verma", liveStore.studentProfiles["school_1/stu_102"])
        assertEquals("Other School Student", liveStore.studentProfiles["school_2/stu_101"])
        assertEquals("Meera Verma", liveStore.feeReceipts["rec_other_1"])

        // Counts-only audit summary contains ZERO PII
        assertEquals(1, liveStore.auditLogs.size)
        val audit = liveStore.auditLogs.first()
        assertFalse(audit.contains("Aarav", ignoreCase = true))
        assertFalse(audit.contains("Rajesh", ignoreCase = true))
        assertFalse(audit.contains("9876543210"))
        assertFalse(audit.contains("Civil Lines", ignoreCase = true))
        assertTrue(audit.contains("keptReceipts=2"))
    }

    // -------------------------------------------------------------------------
    // 7. Architecture Guards: Zero PII/Tracking in Ads + File Size & Naming
    // -------------------------------------------------------------------------

    private fun resolveAppSrcMainJava(): File {
        val candidates = listOf(
            File("src/main/java/com/example"),
            File("app/src/main/java/com/example")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/java/com/example from ${File(".").absolutePath}")
    }

    @Test
    fun architectureAdsPackageNeverReferencesStudentGuardianPiiOrAnalytics() {
        val adsDir = File(resolveAppSrcMainJava(), "ads")
        assertTrue("Expected ads package directory at ${adsDir.absolutePath}", adsDir.isDirectory)
        val forbiddenTokens = listOf(
            "fatherName",
            "motherName",
            "aadhaar",
            "studentInfo",
            "consentRecords",
            "StudentEntity",
            "FirebaseAnalytics",
            "com.google.firebase.analytics",
            "setUserProperty(",
            "setUserId(",
            "addKeyword(",
            "setContentUrl("
        )
        val adFiles = adsDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Kotlin files in ads package", adFiles.isNotEmpty())
        adFiles.forEach { file ->
            val content = file.readText()
            forbiddenTokens.forEach { token ->
                assertFalse(
                    "Ads file ${file.name} must never reference '$token'",
                    content.contains(token)
                )
            }
        }
    }

    @Test
    fun architectureM6FilesStayUnder2000LinesAndAvoidPhaseNames() {
        val root = resolveAppSrcMainJava()
        val m6Files = listOf(
            File(root, "domain/PrivacyDpdpModelsAndEngine.kt"),
            File(root, "domain/StudentDataCopyAndErasureEngine.kt"),
            File(root, "util/PrivacyDpdpExportGenerator.kt"),
            File(root, "data/cloud/PrivacyDpdpRepository.kt"),
            File(root, "ui/PrivacyDpdpViewModelExtensions.kt"),
            File(root, "ui/PrivacyAndDataHubScreen.kt"),
            File(root, "ui/PrivacyAndDataHubSecondaryTabs.kt"),
            File(root, "ui/PrivacyErasureWizardDialog.kt"),
            File(root, "ui/StudentProfileConsentTab.kt")
        )
        val phaseTypeRegex = Regex("""\b(?:class|object|interface|enum\s+class)\s+Phase\d+""")
        m6Files.forEach { file ->
            assertTrue("Missing M6 file: ${file.path}", file.isFile)
            val lines = file.readLines()
            assertTrue(
                "${file.name} has ${lines.size} lines (must be <= 2000)",
                lines.size <= 2000
            )
            assertFalse(
                "${file.name} must not define Phase* types",
                phaseTypeRegex.containsMatchIn(lines.joinToString("\n"))
            )
        }
    }
}
