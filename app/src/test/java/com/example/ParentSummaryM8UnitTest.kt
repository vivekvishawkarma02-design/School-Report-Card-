package com.example

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.ChildSummaryBatchWriter
import com.example.data.cloud.ChildSummaryPublisher
import com.example.data.cloud.ExistingSummaryMeta
import com.example.data.cloud.SummaryWriteOp
import com.example.domain.AccessLevel
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.ChildSummaryTrigger
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.ExamFeeHeadConfig
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeePolicyConfig
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeStructureConfig
import com.example.domain.InstallmentPartSpec
import com.example.domain.InstallmentPlanSpec
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.PaymentMode
import com.example.domain.SchoolNoticeRecord
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ParentSummaryM8UnitTest {

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School",
        address = "12 Station Road, Lucknow",
        mobile = "9812345678",
        email = "office@sunrisepublic.example"
    )

    private fun sampleStudent(id: Long = 10L): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-04-12",
        mobile = "9876543210",
        address = "45 Civil Lines",
        className = "5th",
        section = "A",
        rollNo = 7,
        usesTransport = true,
        transportRouteId = "route_north",
        transportRouteName = "North Bus",
        transportStopName = "Station Chowk",
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private fun sampleRoute() = TransportRouteRecord(
        id = "route_north",
        schoolId = "sch_1",
        routeName = "North Bus",
        vehicleNumber = "UP32 AB 1234",
        driverName = "Ramesh Driver",
        driverPhone = "9898989898",
        stops = listOf(TransportStop(stopId = "s1", stopName = "Station Chowk", monthlyFeeRs = 600))
    )

    private fun makeReceipt(index: Int, status: FeeReceiptStatus = FeeReceiptStatus.ISSUED): FeeReceiptRecord =
        FeeReceiptRecord(
            id = "rcpt_$index",
            schoolId = "sch_1",
            session = "2026-2027",
            receiptNumber = "RCP-2026-%03d".format(index),
            deviceNodeCode = "D1",
            sequenceNo = index,
            receiptDateIso = "2026-11-%02d".format(((index - 1) % 28) + 1),
            studentId = "stu_10",
            studentName = "Aarav Sharma",
            studentAdmNo = "ADM-101",
            fatherName = "Rajesh Sharma",
            className = "5th",
            section = "A",
            rollNo = 7,
            lineItems = listOf(
                FeeReceiptLineItem(
                    "line_$index",
                    FeeLineItemType.GRID_CELL,
                    "NOV",
                    "TUITION",
                    "Tuition Fee",
                    1,
                    1200,
                    1200,
                    0,
                    1200,
                    1200,
                    0
                )
            ),
            totalBeforeConcession = 1200,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 0,
            concessionRemark = "",
            netPayableAmount = 1200,
            amountPaid = 1200,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            paymentNote = "",
            status = status,
            receivedByUid = "owner_1",
            receivedByName = "Principal",
            issuedAtMs = 1_796_000_000_000L + (index * 86_400_000L)
        )

    private fun resolveRepoRoot(): File {
        var cur = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(cur, "firestore.rules").exists()) return cur
            cur = cur.parentFile ?: return cur
        }
        return File(".").absoluteFile
    }

    @Test
    fun `M8 attendance recentDays cap is 31 and keeps most recent dates`() {
        val sheets = (1..40).map { idx ->
            val month = if (idx <= 30) 11 else 12
            val day = if (idx <= 30) idx else idx - 30
            StudentAttendanceSheet(
                id = "att_$idx",
                schoolId = "sch_1",
                session = "2026-2027",
                className = "5th",
                section = "A",
                date = "2026-%02d-%02d".format(month, day),
                entries = mapOf("stu_10" to StudentAttendanceEntry(status = StudentAttendanceStatus.PRESENT))
            )
        }

        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                attendanceSheets = sheets
            )
        )

        val attendance = built.payload["attendance"] as Map<*, *>
        val recentDays = attendance["recentDays"] as List<*>
        assertEquals(31, recentDays.size)
        val dates = recentDays.map { (it as Map<*, *>)["date"] as String }
        assertEquals("2026-12-10", dates.first())
        assertEquals("2026-11-10", dates.last())
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun `M8 fees lastReceipts cap is 10 in rupees and excludes cancelled receipts`() {
        val receipts = (1..12).map { makeReceipt(it) } + makeReceipt(13, FeeReceiptStatus.CANCELLED)
        val feeSummary = StudentFeeAccountSummary(
            studentDocId = "stu_10",
            student = sampleStudent(),
            usesTransport = true,
            monthRows = emptyList(),
            allCells = emptyList(),
            totalScheduledFee = 14_400,
            totalPaidOnGrid = 14_400,
            totalConcessionOnGrid = 0,
            totalRemainingDue = 600,
            dueMonthsList = listOf("DEC"),
            receipts = receipts,
            activeOverride = null
        )

        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                feeAccountSummary = feeSummary
            )
        )

        val fees = built.payload["fees"] as Map<*, *>
        assertEquals(600, (fees["totalDue"] as Number).toInt()) // rupees, NOT paise
        val lastReceipts = fees["lastReceipts"] as List<*>
        assertEquals(10, lastReceipts.size)
        for (item in lastReceipts) {
            val map = item as Map<*, *>
            assertEquals(1200, (map["amount"] as Number).toInt()) // rupees, NOT paise
            assertFalse((map["receiptNo"] as String).endsWith("013"))
        }
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun `M8 fees installments emitted in paise only when policy enabled and policyNote capped and PII-scrubbed`() {
        val structure = FeeStructureConfig(
            id = FeeStructureConfig.makeDocId("sch_1", "2026-2027"),
            schoolId = "sch_1",
            session = "2026-2027",
            monthOrder = listOf("APR", "MAY", "JUN", "JUL"),
            chargedTuitionMonths = listOf("APR", "MAY", "JUN", "JUL"),
            chargedTransportMonths = emptyList(),
            tuitionByClassAndMonth = mapOf(
                "5th" to mapOf("APR" to 1000, "MAY" to 1000, "JUN" to 1000, "JUL" to 1000)
            ),
            examFees = emptyList(),
            optionalCatalogue = emptyList(),
            maxConcessionPercentWithoutAdminApproval = 20,
            messageTemplates = FeeMessageTemplates()
        )
        val policyOn = FeePolicyConfig.allOff("sch_1").copy(
            parentPolicyNote = "Pay before 10th of each month. Call 9876543210 or Aadhaar 1234 5678 9012. " + "X".repeat(120),
            lateFinePolicy = LateFinePolicySpec(enabled = false, mode = LateFineMode.FLAT_ONCE, amountPaise = 0L),
            installmentPolicy = InstallmentPolicySpec(
                enabled = true,
                plans = listOf(
                    InstallmentPlanSpec(
                        id = "plan_q",
                        name = "Quarterly",
                        parts = listOf(
                            InstallmentPartSpec(
                                partIndex = 1,
                                label = "Q1",
                                shareBps = 5000,
                                dueDateIso = "2026-07-15",
                                coveredMonths = listOf("APR", "MAY")
                            ),
                            InstallmentPartSpec(
                                partIndex = 2,
                                label = "Q2",
                                shareBps = 5000,
                                dueDateIso = "2026-10-15",
                                coveredMonths = listOf("JUN", "JUL")
                            )
                        )
                    )
                ),
                classPlanAssignments = mapOf("5th" to "plan_q")
            )
        )
        val account = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = sampleStudent(),
            studentDocId = "stu_10",
            override = null,
            receiptsForStudent = emptyList()
        )

        val builtOn = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                feeAccountSummary = account,
                feeStructure = structure,
                feePolicy = policyOn,
                feePolicyNote = policyOn.parentPolicyNote
            )
        )

        val feesOn = builtOn.payload["fees"] as Map<*, *>
        val installments = feesOn["installments"] as List<*>
        assertEquals(2, installments.size)
        val firstInst = installments.first() as Map<*, *>
        assertEquals("2026-07-15", firstInst["dueDate"])
        assertEquals(200_000L, (firstInst["amountPaise"] as Number).toLong()) // 2000 Rs = 200,000 paise
        assertEquals(false, firstInst["paid"])

        val policyNote = feesOn["policyNote"] as String
        assertTrue(policyNote.length <= 120)
        assertFalse("Phone must be scrubbed", policyNote.contains("9876543210"))
        assertFalse("Aadhaar must be scrubbed", policyNote.contains("1234 5678 9012"))
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", builtOn.payload).valid)

        // When installments policy is OFF, installments key must be omitted
        val builtOff = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                feeAccountSummary = account,
                feeStructure = structure,
                feePolicy = FeePolicyConfig.allOff("sch_1"),
                feePolicyNote = ""
            )
        )
        val feesOff = builtOff.payload["fees"] as Map<*, *>
        assertNull("installments must be omitted when policy disabled", feesOff["installments"])
        assertNull("policyNote must be omitted when blank", feesOff["policyNote"])
    }

    @Test
    fun `M8 results cap is 5 exams and includes per-subject scores capped at 12 subjects`() {
        val subjects = (1..14).map { "Subject_$it" }
        val marks = mutableListOf<MarkEntity>()
        val componentKeys = listOf("T1_IA", "T1_UT", "T1_EXAM", "T2_IA", "T2_UT", "T2_EXAM")
        for (comp in componentKeys) {
            val score = if (comp.endsWith("IA")) "8" else if (comp.endsWith("UT")) "24" else "50"
            for (subj in subjects) {
                marks.add(MarkEntity(studentId = 10L, subjectName = subj, componentKey = comp, rawValue = score))
            }
        }

        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                studentMarks = marks,
                subjectNames = subjects
            )
        )

        val results = built.payload["results"] as List<*>
        assertEquals(5, results.size)
        for (res in results) {
            val map = res as Map<*, *>
            val resSubjects = map["subjects"] as List<*>
            assertEquals(12, resSubjects.size)
            val firstSubj = resSubjects.first() as Map<*, *>
            assertNotNull(firstSubj["name"])
            assertTrue((firstSubj["obtained"] as Number).toDouble() > 0.0)
            assertTrue((firstSubj["max"] as Number).toInt() > 0)
        }
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun `M8 diary emits kind and dueDate with 200-char cap and notices emit pinned sorted first with 300-char cap`() {
        val hwEntry = ClassDiaryEntryRecord(
            id = "d_hw",
            schoolId = "sch_1",
            session = "2026-2027",
            dateIso = "2026-12-09",
            className = "5th",
            section = "A",
            subjectName = "Maths",
            classwork = "Decimals",
            homework = "Solve exercise 5.3 " + "H".repeat(250),
            note = "",
            dueDateIso = "2026-12-12",
            authorUid = "t1",
            authorName = "Teacher"
        )
        val noteEntry = ClassDiaryEntryRecord(
            id = "d_note",
            schoolId = "sch_1",
            session = "2026-2027",
            dateIso = "2026-12-08",
            className = "5th",
            section = "A",
            subjectName = "General",
            classwork = "",
            homework = "",
            note = "Bring lab coat tomorrow.",
            dueDateIso = "",
            authorUid = "t1",
            authorName = "Teacher"
        )
        val normalNotice = SchoolNoticeRecord(
            id = "n_normal",
            schoolId = "sch_1",
            title = "Normal Notice",
            bodyText = "Regular announcement " + "B".repeat(320),
            noticeDateIso = "2026-12-10",
            createdByUid = "owner_1",
            createdByName = "Principal",
            createdAtMs = 1_796_850_000_000L,
            pinned = false
        )
        val pinnedNotice = SchoolNoticeRecord(
            id = "n_pinned",
            schoolId = "sch_1",
            title = "Pinned Notice",
            bodyText = "Important winter timing notice " + "P".repeat(290),
            noticeDateIso = "2026-12-05",
            createdByUid = "owner_1",
            createdByName = "Principal",
            createdAtMs = 1_796_500_000_000L,
            pinned = true
        )

        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                classDiaryEntries = listOf(hwEntry, noteEntry),
                schoolNotices = listOf(normalNotice, pinnedNotice)
            )
        )

        val diary = built.payload["diary"] as List<*>
        assertEquals(2, diary.size)
        val firstDiary = diary[0] as Map<*, *>
        assertEquals("HOMEWORK", firstDiary["kind"])
        assertEquals("2026-12-12", firstDiary["dueDate"])
        assertTrue((firstDiary["shortText"] as String).length <= 200)

        val secondDiary = diary[1] as Map<*, *>
        assertEquals("NOTE", secondDiary["kind"])
        assertNull(secondDiary["dueDate"])

        val notices = built.payload["notices"] as List<*>
        assertEquals(2, notices.size)
        val firstNotice = notices[0] as Map<*, *>
        assertEquals("n_pinned", firstNotice["id"])
        assertEquals(true, firstNotice["pinned"])
        assertTrue((firstNotice["shortBody"] as String).length in 241..300)

        val secondNotice = notices[1] as Map<*, *>
        assertEquals("n_normal", secondNotice["id"])
        assertNull("Unpinned notice should omit pinned key", secondNotice["pinned"])
        assertTrue((secondNotice["shortBody"] as String).length <= 300)
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun `M8 publishedAtMs is emitted at top level and excluded from summaryHash`() {
        val baseInput = ChildSummaryBuildInput(
            orgId = "org_1",
            schoolDocId = "sch_1",
            school = sampleSchool,
            studentDocId = "stu_10",
            student = sampleStudent(),
            session = "2026-2027",
            todayIso = "2026-12-10",
            nowMs = 1_796_900_000_000L,
            transportRoutes = listOf(sampleRoute())
        )
        val first = ChildSummaryEngine.buildSummary(baseInput)
        val later = ChildSummaryEngine.buildSummary(baseInput.copy(nowMs = 1_796_900_060_000L))

        assertEquals(1_796_900_000_000L, first.payload["publishedAtMs"])
        assertEquals(1_796_900_060_000L, later.payload["publishedAtMs"])
        assertEquals("summaryHash must ignore publishedAtMs and updatedAtMs", first.summaryHash, later.summaryHash)
    }

    @Test
    fun `M8 progressive oldest-first truncation stays under byte cap and sets truncated true`() {
        val hugeNotices = (1..10).map { idx ->
            SchoolNoticeRecord(
                id = "n_$idx",
                schoolId = "sch_1",
                title = "Notice $idx " + "T".repeat(60),
                bodyText = "Body $idx " + "B".repeat(280),
                noticeDateIso = "2026-12-%02d".format(idx),
                createdByUid = "owner_1",
                createdByName = "Principal",
                createdAtMs = 1_796_400_000_000L + idx * 1000L
            )
        }
        val hugeDiary = (1..10).map { idx ->
            ClassDiaryEntryRecord(
                id = "d_$idx",
                schoolId = "sch_1",
                session = "2026-2027",
                dateIso = "2026-12-%02d".format(idx),
                className = "5th",
                section = "A",
                subjectName = "Maths",
                classwork = "",
                homework = "HW $idx " + "D".repeat(180),
                dueDateIso = "2026-12-20",
                authorUid = "t1",
                authorName = "Teacher"
            )
        }

        val built = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L,
                schoolNotices = hugeNotices,
                classDiaryEntries = hugeDiary,
                maxDocumentBytes = 1800
            )
        )

        assertTrue(built.truncated)
        assertEquals(true, built.payload["truncated"])
        assertTrue("estimatedBytes ${built.estimatedBytes} must be <= 1800", built.estimatedBytes <= 1800)
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", built.payload).valid)
    }

    @Test
    fun `M8 ChildSummaryPublisher records per-child diagnostics, skips unchanged hash, and caps recent triggers at 10`() = runBlocking {
        var commitCount = 0
        val fakeWriter = object : ChildSummaryBatchWriter {
            override suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta =
                ExistingSummaryMeta(exists = false, summaryHash = "")

            override suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>) {
                commitCount += items.size
            }
        }
        val publisher = ChildSummaryPublisher(
            writer = fakeWriter,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            debounceMs = 0L
        )
        val owner = MemberAccessProfile(
            uid = "owner_1",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )

        val summary1 = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_000_000L
            )
        )

        val firstRes = publisher.publishImmediate("org_1", summary1, trigger = ChildSummaryTrigger.TRANSPORT)
        assertTrue(firstRes.isSuccess)
        assertEquals(true, firstRes.getOrNull())
        assertEquals(1, commitCount)

        // Same content at a later timestamp -> identical summaryHash -> skipped without a second Firestore write
        val summarySame = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(),
                session = "2026-2027",
                todayIso = "2026-12-10",
                nowMs = 1_796_900_050_000L
            )
        )
        val secondRes = publisher.publishImmediate("org_1", summarySame, trigger = ChildSummaryTrigger.CALENDAR_EXAM)
        assertTrue(secondRes.isSuccess)
        assertEquals(false, secondRes.getOrNull())
        assertEquals("Unchanged hash must not re-write Firestore", 1, commitCount)

        // Fire 12 external triggers to verify newest-first cap at 10
        for (i in 1..12) {
            publisher.recordExternalTrigger(
                childKey = "stu_10",
                trigger = ChildSummaryTrigger.GUARDIAN_LINK,
                outcome = "EVENT_$i",
                timestampMs = 1_796_900_100_000L + i * 1000L
            )
        }

        val diag = publisher.getChildDiagnostics("stu_10")
        assertNotNull(diag)
        assertEquals(1_796_900_000_000L, diag!!.lastPublishedAtMs)
        assertEquals(summary1.estimatedBytes, diag.lastDocumentBytes)
        assertEquals(false, diag.lastTruncated)
        assertEquals(10, diag.recentTriggers.size)
        assertEquals("EVENT_12", diag.recentTriggers.first().outcome)
        assertEquals("EVENT_3", diag.recentTriggers.last().outcome)

        // Verify ParentBridgeAccessPolicy for new M8 triggers (TRANSPORT & CALENDAR_EXAM)
        assertTrue(
            ParentBridgeAccessPolicy.canTriggerPublish(
                trigger = ChildSummaryTrigger.TRANSPORT,
                profile = owner,
                schoolDocId = "sch_1"
            )
        )
        assertTrue(
            ParentBridgeAccessPolicy.canTriggerPublish(
                trigger = ChildSummaryTrigger.CALENDAR_EXAM,
                profile = owner,
                schoolDocId = "sch_1"
            )
        )
        val viewOnlyMember = MemberAccessProfile(
            uid = "viewer_1",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions(
                transport = AccessLevel.VIEW,
                exams = AccessLevel.VIEW,
                attendance = AccessLevel.VIEW,
                settings = AccessLevel.NONE
            )
        )
        assertFalse(
            ParentBridgeAccessPolicy.canTriggerPublish(
                trigger = ChildSummaryTrigger.TRANSPORT,
                profile = viewOnlyMember,
                schoolDocId = "sch_1"
            )
        )
        assertFalse(
            ParentBridgeAccessPolicy.canTriggerPublish(
                trigger = ChildSummaryTrigger.CALENDAR_EXAM,
                profile = viewOnlyMember,
                schoolDocId = "sch_1"
            )
        )
    }

    @Test
    fun `M8 v1-rich fixture on disk has schemaVersion 1 and zero forbidden PII strings`() {
        val repoRoot = resolveRepoRoot()
        val richFile = File(repoRoot, "tests/fixtures/parent-link/v1-rich.json")
        assertTrue("tests/fixtures/parent-link/v1-rich.json must exist", richFile.exists())
        val raw = richFile.readText()
        assertTrue(raw.contains("\"schemaVersion\": 1"))
        assertTrue(raw.contains("\"publishedAtMs\""))
        assertTrue(raw.contains("\"installments\""))
        assertTrue(raw.contains("\"policyNote\""))
        assertTrue(raw.contains("\"subjects\""))
        assertTrue(raw.contains("\"pinned\": true"))
        assertTrue(raw.contains("\"kind\": \"HOMEWORK\""))
        assertTrue(raw.contains("\"dueDate\":"))
        assertFalse("Fixture must never contain fatherName", raw.contains("\"fatherName\""))
        assertFalse("Fixture must never contain aadhaar", raw.contains("\"aadhaar\""))
        assertFalse("Fixture must never contain driverPhone", raw.contains("\"driverPhone\""))
        assertTrue("Fixture must be well under 90 KB", richFile.length() < ChildSummaryContract.MAX_DOCUMENT_BYTES)
    }
}
