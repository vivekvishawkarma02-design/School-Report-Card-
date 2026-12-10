package com.example

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.FirestoreChildSummaryBatchWriter
import com.example.domain.AccessLevel
import com.example.domain.ChildParentLinkState
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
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
import com.example.domain.ParentLinkCardState
import com.example.domain.ParentLinkCardStateResolver
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParentLinkCodedException
import com.example.domain.ParentLinkErrorMapper
import com.example.domain.ParentLinkOperation
import com.example.domain.ParentLinkPrivacyMasker
import com.example.domain.ParentLinkRecoveryAction
import com.example.domain.ParentLinkSelfTestBackend
import com.example.domain.ParentLinkSelfTestRunner
import com.example.domain.ParentLinkSelfTestStatus
import com.example.domain.ParentLinkSelfTestStepId
import com.example.domain.PaymentMode
import com.example.domain.SchoolNoticeRecord
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentLifecycle
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

class ParentLinkingL2Test {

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
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = "",
        leftReason: String = "",
        usesTransport: Boolean = true
    ) = StudentEntity(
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
        photoBase64 = "data:image/jpeg;base64,FAKE_HUGE_BLOB_NEVER_ALLOWED",
        className = "5th",
        section = "A",
        rollNo = 7,
        usesTransport = usesTransport,
        transportRouteId = if (usesTransport) "route_north" else "",
        transportRouteName = if (usesTransport) "North Bus" else "",
        transportStopName = if (usesTransport) "Station Chowk" else "",
        status = status,
        leftDate = leftDate,
        leftReason = leftReason
    )

    private fun makeOwnerProfile(uid: String = "owner_1") = MemberAccessProfile(
        uid = uid,
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    private fun resolveRepoRoot(): File {
        var cur = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(cur, "firestore.rules").exists()) return cur
            cur = cur.parentFile ?: return cur
        }
        return File(".").absoluteFile
    }

    private fun escapeJsonString(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append("\"")
        return sb.toString()
    }

    private fun toJsonString(v: Any?, indent: Int = 0): String {
        val pad = "  ".repeat(indent)
        val childPad = "  ".repeat(indent + 1)
        return when (v) {
            null -> "null"
            is Boolean, is Int, is Long, is Double, is Float -> v.toString()
            is Number -> v.toString()
            is String -> escapeJsonString(v)
            is Map<*, *> -> {
                if (v.isEmpty()) return "{}"
                val entries = v.entries.mapNotNull { (k, value) ->
                    val key = k?.toString() ?: return@mapNotNull null
                    "$childPad${escapeJsonString(key)}: ${toJsonString(value, indent + 1)}"
                }
                "{\n${entries.joinToString(",\n")}\n$pad}"
            }
            is Iterable<*> -> {
                val list = v.toList()
                if (list.isEmpty()) return "[]"
                val items = list.map { item -> "$childPad${toJsonString(item, indent + 1)}" }
                "[\n${items.joinToString(",\n")}\n$pad]"
            }
            else -> escapeJsonString(v.toString())
        }
    }

    @Test
    fun `Part 5 - generate real Kotlin JSON fixtures for firestore_parent_link_contract_test`() {
        val repoRoot = resolveRepoRoot()
        val fixturesDir = File(repoRoot, "tests/fixtures/parent-link")
        if (!fixturesDir.exists()) {
            fixturesDir.mkdirs()
        }

        val activeStudent = sampleStudent()
        val receipt1 = FeeReceiptRecord(
            id = "rcpt_101",
            schoolId = "sch_1",
            session = "2026-2027",
            receiptNumber = "RCP-2026-101",
            deviceNodeCode = "D1",
            sequenceNo = 101,
            receiptDateIso = "2026-12-01",
            studentId = "stu_10",
            studentName = "Aarav Sharma",
            studentAdmNo = "ADM-101",
            fatherName = "Rajesh Sharma",
            className = "5th",
            section = "A",
            rollNo = 7,
            lineItems = listOf(
                FeeReceiptLineItem(
                    "dec_t",
                    FeeLineItemType.GRID_CELL,
                    "DEC",
                    "TUITION",
                    "Tuition Fee (Dec)",
                    1,
                    1200,
                    1200,
                    0,
                    1200,
                    1200,
                    0
                )
            ),
            totalBeforeConcession = 1500,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 300,
            concessionRemark = "Confidential internal remark",
            netPayableAmount = 1200,
            amountPaid = 1200,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            paymentNote = "Internal note: 9876543210",
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "owner_1",
            receivedByName = "Principal",
            issuedAtMs = 1_796_400_000_000L
        )
        val feeSummaryStandard = StudentFeeAccountSummary(
            studentDocId = "stu_10",
            student = activeStudent,
            usesTransport = true,
            monthRows = emptyList(),
            allCells = emptyList(),
            totalScheduledFee = 2400,
            totalPaidOnGrid = 1200,
            totalConcessionOnGrid = 300,
            totalRemainingDue = 900,
            dueMonthsList = listOf("JAN"),
            receipts = listOf(receipt1),
            activeOverride = null
        )
        val attendance1 = StudentAttendanceSheet(
            id = "att_dec_5",
            schoolId = "sch_1",
            session = "2026-2027",
            className = "5th",
            section = "A",
            date = "2026-12-05",
            entries = mapOf("stu_10" to StudentAttendanceEntry(status = StudentAttendanceStatus.PRESENT, reason = "Private medical note"))
        )
        val route1 = TransportRouteRecord(
            id = "route_north",
            schoolId = "sch_1",
            routeName = "North Bus",
            vehicleNumber = "UP32 AB 1234",
            driverName = "Ramesh Driver",
            driverPhone = "9898989898",
            stops = listOf(TransportStop(stopId = "s1", stopName = "Station Chowk", monthlyFeeRs = 600))
        )

        // 1. childSummary_active.json
        val activeBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = activeStudent,
                session = "2026-2027",
                todayIso = "2026-12-09",
                nowMs = 1_796_800_000_000L,
                existingGuardianUids = emptyList(),
                existingPhotoUrl = "https://cdn.school.example/photos/stu_10.jpg",
                attendanceSheets = listOf(attendance1),
                feeAccountSummary = feeSummaryStandard,
                studentMarks = emptyList(),
                subjectNames = listOf("Hindi", "Maths"),
                passPercent = 33,
                schoolNotices = emptyList(),
                classDiaryEntries = emptyList(),
                transportRoutes = listOf(route1)
            )
        )
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", activeBuilt.payload).valid)
        File(fixturesDir, "childSummary_active.json").writeText(toJsonString(activeBuilt.payload))

        // 2. childSummary_left.json
        val leftStudent = sampleStudent(
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-12-01",
            leftReason = "Family relocated"
        )
        val leftBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = leftStudent,
                session = "2026-2027",
                todayIso = "2026-12-09",
                nowMs = 1_796_800_000_000L,
                existingGuardianUids = listOf("parent_1"),
                existingPhotoUrl = null,
                attendanceSheets = listOf(attendance1),
                feeAccountSummary = feeSummaryStandard,
                studentMarks = listOf(
                    MarkEntity(studentId = 10L, subjectName = "Maths", componentKey = "UT1_WRITTEN", rawValue = "18")
                ),
                subjectNames = listOf("Maths"),
                passPercent = 33,
                schoolNotices = listOf(
                    SchoolNoticeRecord(id = "n1", schoolId = "sch_1", title = "PTM", bodyText = "Saturday 10 AM", noticeDateIso = "2026-12-08", createdByUid = "owner_1", createdByName = "Principal", createdAtMs = 1_796_700_000_000L)
                ),
                classDiaryEntries = listOf(
                    ClassDiaryEntryRecord(id = "d1", schoolId = "sch_1", session = "2026-2027", dateIso = "2026-12-08", className = "5th", section = "A", subjectName = "Maths", classwork = "Ch 5", homework = "Ex 5.1", note = "", authorUid = "t1", authorName = "Teacher")
                ),
                transportRoutes = listOf(route1)
            )
        )
        assertEquals(ChildSummaryContract.STATUS_LEFT, leftBuilt.payload["status"])
        assertTrue((leftBuilt.payload["readOnlyUntilMs"] as Long) > 0L)
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", leftBuilt.payload).valid)
        File(fixturesDir, "childSummary_left.json").writeText(toJsonString(leftBuilt.payload))

        // 3. childSummary_rich_academic.json (results, notices, diary, nextEvent, transport)
        val richBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = activeStudent,
                session = "2026-2027",
                todayIso = "2026-12-09",
                nowMs = 1_796_800_000_000L,
                existingGuardianUids = listOf("parent_1", "parent_2"),
                existingPhotoUrl = null,
                attendanceSheets = listOf(attendance1),
                feeAccountSummary = feeSummaryStandard,
                studentMarks = listOf(
                    MarkEntity(studentId = 10L, subjectName = "Hindi", componentKey = "UT1_WRITTEN", rawValue = "16"),
                    MarkEntity(studentId = 10L, subjectName = "Maths", componentKey = "UT1_WRITTEN", rawValue = "19")
                ),
                subjectNames = listOf("Hindi", "Maths"),
                passPercent = 33,
                schoolNotices = listOf(
                    SchoolNoticeRecord(
                        id = "n_upcoming",
                        schoolId = "sch_1",
                        title = "Annual Sports Day",
                        bodyText = "Annual Sports Day on 2026-12-20 at 9 AM. Call 9876543210 if needed.",
                        noticeDateIso = "2026-12-20",
                        createdByUid = "owner_1",
                        createdByName = "Principal",
                        createdAtMs = 1_796_750_000_000L
                    )
                ),
                classDiaryEntries = listOf(
                    ClassDiaryEntryRecord(
                        id = "d_dec9",
                        schoolId = "sch_1",
                        session = "2026-2027",
                        dateIso = "2026-12-09",
                        className = "5th",
                        section = "A",
                        subjectName = "Maths",
                        classwork = "Decimals and Percentages",
                        homework = "Complete worksheet 4",
                        note = "Parent contact 9811122233",
                        authorUid = "teacher_1",
                        authorName = "Teacher One"
                    )
                ),
                transportRoutes = listOf(route1)
            )
        )
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", richBuilt.payload).valid)
        File(fixturesDir, "childSummary_rich_academic.json").writeText(toJsonString(richBuilt.payload))

        // 4. childSummary_fee_policy_1ga.json (with optional 1-G-A fee breakdown fields:
        //    lateFinePaise, nextInstallmentDueDate, nextInstallmentAmountPaise)
        val feeStructure1Ga = FeeStructureConfig(
            id = FeeStructureConfig.makeDocId("sch_1", "2026-2027"),
            schoolId = "sch_1",
            session = "2026-2027",
            monthOrder = listOf("APR", "MAY", "JUN", "JUL"),
            chargedTuitionMonths = listOf("APR", "MAY", "JUN", "JUL"),
            chargedTransportMonths = listOf("APR", "MAY", "JUN", "JUL"),
            tuitionByClassAndMonth = mapOf(
                "5th" to mapOf("APR" to 1200, "MAY" to 1200, "JUN" to 1200, "JUL" to 1200)
            ),
            examFees = listOf(
                ExamFeeHeadConfig(FeeHeadType.EXAM_UT1.key, "JUL", mapOf("5th" to 300))
            ),
            optionalCatalogue = emptyList(),
            maxConcessionPercentWithoutAdminApproval = 20,
            messageTemplates = FeeMessageTemplates()
        )
        val feePolicy1Ga = FeePolicyConfig.allOff("sch_1").copy(
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                mode = LateFineMode.FLAT_ONCE,
                amountPaise = 15_000L,
                defaultDueDayOfMonth = 5
            ),
            installmentPolicy = InstallmentPolicySpec(
                enabled = true,
                plans = listOf(
                    InstallmentPlanSpec(
                        id = "qtr_plan",
                        name = "Quarterly Plan",
                        parts = listOf(
                            InstallmentPartSpec(
                                partIndex = 1,
                                label = "Installment 1",
                                shareBps = 5000,
                                dueDateIso = "2026-07-15",
                                coveredMonths = listOf("APR", "MAY")
                            ),
                            InstallmentPartSpec(
                                partIndex = 2,
                                label = "Installment 2",
                                shareBps = 5000,
                                dueDateIso = "2026-10-15",
                                coveredMonths = listOf("JUN", "JUL")
                            )
                        )
                    )
                ),
                classPlanAssignments = mapOf("5th" to "qtr_plan")
            )
        )
        val computedFeeAccount1Ga = FeeCollectionEngine.computeStudentFeeAccount(
            structure = feeStructure1Ga,
            student = activeStudent,
            studentDocId = "stu_10",
            override = null,
            receiptsForStudent = emptyList()
        )
        val fee1GaBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = activeStudent,
                session = "2026-2027",
                todayIso = "2026-12-09",
                nowMs = 1_796_800_000_000L,
                existingGuardianUids = listOf("parent_1"),
                existingPhotoUrl = null,
                attendanceSheets = listOf(attendance1),
                feeAccountSummary = computedFeeAccount1Ga,
                feeStructure = feeStructure1Ga,
                feePolicy = feePolicy1Ga,
                studentMarks = emptyList(),
                subjectNames = listOf("Hindi", "Maths"),
                passPercent = 33,
                schoolNotices = emptyList(),
                classDiaryEntries = emptyList(),
                transportRoutes = listOf(route1)
            )
        )
        val feesMap1Ga = fee1GaBuilt.payload["fees"] as Map<*, *>
        assertTrue("Expected lateFinePaise > 0", ((feesMap1Ga["lateFinePaise"] as? Number)?.toLong() ?: 0L) > 0L)
        assertEquals("2026-07-15", feesMap1Ga["nextInstallmentDueDate"])
        assertTrue("Expected nextInstallmentAmountPaise > 0", ((feesMap1Ga["nextInstallmentAmountPaise"] as? Number)?.toLong() ?: 0L) > 0L)
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", fee1GaBuilt.payload).valid)
        File(fixturesDir, "childSummary_fee_policy_1ga.json").writeText(toJsonString(fee1GaBuilt.payload))

        // 5. childSummary_truncated.json (over-budget input trimmed by ChildSummaryEngine with truncated = true)
        val hugeNotices = (1..25).map { idx ->
            SchoolNoticeRecord(
                id = "n_$idx",
                schoolId = "sch_1",
                title = "Notice $idx " + "A".repeat(200),
                bodyText = "Body $idx " + "B".repeat(1200),
                noticeDateIso = "2026-12-01",
                createdByUid = "owner_1",
                createdByName = "Principal",
                createdAtMs = 1_796_400_000_000L + idx
            )
        }
        val hugeDiary = (1..25).map { idx ->
            ClassDiaryEntryRecord(
                id = "d_$idx",
                schoolId = "sch_1",
                session = "2026-2027",
                dateIso = "2026-12-01",
                className = "5th",
                section = "A",
                subjectName = "Subject $idx",
                classwork = "CW " + "C".repeat(900),
                homework = "HW " + "D".repeat(900),
                authorUid = "teacher_1",
                authorName = "Teacher One"
            )
        }
        val truncatedBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = activeStudent,
                session = "2026-2027",
                todayIso = "2026-12-09",
                nowMs = 1_796_800_000_000L,
                existingGuardianUids = listOf("parent_1"),
                existingPhotoUrl = null,
                attendanceSheets = listOf(attendance1),
                feeAccountSummary = feeSummaryStandard,
                studentMarks = emptyList(),
                subjectNames = listOf("Hindi", "Maths"),
                passPercent = 33,
                schoolNotices = hugeNotices,
                classDiaryEntries = hugeDiary,
                transportRoutes = listOf(route1),
                maxDocumentBytes = 2048
            )
        )
        assertTrue("Expected truncatedBuilt.truncated == true", truncatedBuilt.truncated)
        assertEquals(true, truncatedBuilt.payload["truncated"])
        assertTrue(truncatedBuilt.estimatedBytes <= 2048)
        assertTrue(ChildSummaryLocalSchemaValidator.validate("org_1", "stu_10", truncatedBuilt.payload).valid)
        File(fixturesDir, "childSummary_truncated.json").writeText(toJsonString(truncatedBuilt.payload))

        // 6. parentLinkCode_active.json
        val linkCodeRecord = ParentLinkCodeEngine.createLinkCode(
            orgId = "org_1",
            schoolId = "sch_1",
            childKey = "stu_10",
            childName = "Aarav Sharma",
            createdByUid = "owner_1",
            nowMs = 1_796_800_000_000L,
            maxUses = 2
        ).copy(code = "K7M2P9QX")
        val linkCodeMap = linkCodeRecord.toFirestoreMap()
        val expectedLinkCodeKeys = setOf(
            "code", "orgId", "schoolId", "childKey", "expiresAtMs",
            "usesLeft", "maxUses", "revoked", "createdBy", "createdAtMs"
        )
        assertEquals(expectedLinkCodeKeys, linkCodeMap.keys)
        File(fixturesDir, "parentLinkCode_active.json").writeText(toJsonString(linkCodeMap))

        // Verify all 6 fixture files exist and are non-empty JSON
        val expectedFiles = listOf(
            "childSummary_active.json",
            "childSummary_left.json",
            "childSummary_rich_academic.json",
            "childSummary_fee_policy_1ga.json",
            "childSummary_truncated.json",
            "parentLinkCode_active.json"
        )
        for (name in expectedFiles) {
            val f = File(fixturesDir, name)
            assertTrue("Fixture $name must exist", f.exists() && f.length() > 50L)
        }
    }

    @Test
    fun `Operation map consistency - buildPreservingGuardiansMergePayload never touches guardianUids or lastLinkCode and deletes absent optional keys`() {
        val activeBuilt = ChildSummaryEngine.buildSummary(
            ChildSummaryBuildInput(
                orgId = "org_1",
                schoolDocId = "sch_1",
                school = sampleSchool,
                studentDocId = "stu_10",
                student = sampleStudent(usesTransport = false),
                session = "2026-2027",
                todayIso = "2026-12-09",
                nowMs = 1_796_800_000_000L,
                existingGuardianUids = listOf("guardian_1", "guardian_2"),
                existingPhotoUrl = null,
                attendanceSheets = emptyList(),
                feeAccountSummary = null,
                studentMarks = emptyList(),
                subjectNames = emptyList(),
                passPercent = 33,
                schoolNotices = emptyList(),
                classDiaryEntries = emptyList(),
                transportRoutes = emptyList()
            )
        )
        val mergePayload = FirestoreChildSummaryBatchWriter.buildPreservingGuardiansMergePayload(activeBuilt.payload)

        // Never touches guardianUids or lastLinkCode during a merge update
        assertFalse("guardianUids must not be in mergePayload", "guardianUids" in mergePayload)
        assertFalse("lastLinkCode must not be in mergePayload", "lastLinkCode" in mergePayload)

        // Every key in mergePayload is in MERGE_CONTENT_FIELD_NAMES
        assertTrue(mergePayload.keys.all { it in FirestoreChildSummaryBatchWriter.MERGE_CONTENT_FIELD_NAMES })

        // Omitted optional top-level fields (photoUrl, nextEvent, transport) get FieldValue.delete() sentinel
        assertEquals(FieldValue.delete(), mergePayload["photoUrl"])
        assertEquals(FieldValue.delete(), mergePayload["nextEvent"])
        assertEquals(FieldValue.delete(), mergePayload["transport"])
    }

    @Test
    fun `ParentLinkErrorMapper produces operation and code-specific bilingual messages and never leaks generic permission string`() {
        val ownerProfile = makeOwnerProfile("owner_1")
        val clerkNoStudentsEdit = MemberAccessProfile(
            uid = "clerk_1",
            role = OrgRole.OFFICE_OPERATOR,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(
                fees = AccessLevel.EDIT,
                students = AccessLevel.VIEW,
                studentRegister = AccessLevel.VIEW,
                settings = AccessLevel.NONE
            )
        )

        val genericText = "You do not have permission for this action. Next step: ask the school Owner to enable access for you."

        // 1. Owner PERMISSION_DENIED on GET_SUMMARY -> mentions rules deployment / org membership
        val ownerPermErr = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.GET_SUMMARY,
            throwable = ParentLinkCodedException("PERMISSION_DENIED", "Permission denied"),
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            rawPathOverride = "organisations/org_sunrise_123456/childSummaries/stu_109876"
        )
        assertNotNull(ownerPermErr)
        assertEquals("PERMISSION_DENIED", ownerPermErr.firestoreCodeName)
        assertEquals("organisations/org_…/childSummaries/stu_…", ownerPermErr.maskedPath)
        assertFalse(ownerPermErr.messageEn == genericText)
        assertTrue(ownerPermErr.messageEn.contains("Read child summary"))
        assertTrue(ownerPermErr.messageEn.contains("firestore.rules"))
        assertTrue(ownerPermErr.messageHi.contains("firestore.rules"))
        assertEquals(ParentLinkRecoveryAction.OPEN_SELF_TEST, ownerPermErr.recoveryAction)

        // 2. Staff without students/settings edit PERMISSION_DENIED on CREATE_CODE -> names required module permission
        val clerkPermErr = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.CREATE_CODE,
            throwable = ParentLinkCodedException("PERMISSION_DENIED", "Permission denied"),
            accessProfile = clerkNoStudentsEdit,
            schoolDocId = "sch_1",
            rawPathOverride = "organisations/org_sunrise_123456/parentLinkCodes/K7M2P9QX"
        )
        assertEquals("PERMISSION_DENIED", clerkPermErr.firestoreCodeName)
        assertEquals("organisations/org_…/parentLinkCodes/K7M2…", clerkPermErr.maskedPath)
        assertTrue(clerkPermErr.messageEn.contains("Students") || clerkPermErr.messageEn.contains("Settings"))
        assertTrue(clerkPermErr.messageHi.contains("छात्र") || clerkPermErr.messageHi.contains("सेटिंग्स"))

        // 3. Staff without Owner/settings edit PERMISSION_DENIED on REMOVE_GUARDIAN -> names Owner / Settings edit
        val removeGuardianErr = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.REMOVE_GUARDIAN,
            throwable = ParentLinkCodedException("PERMISSION_DENIED", "Permission denied"),
            accessProfile = clerkNoStudentsEdit,
            schoolDocId = "sch_1",
            rawPathOverride = "organisations/org_sunrise_123456/childSummaries/stu_109876"
        )
        assertTrue(removeGuardianErr.messageEn.contains("Owner") || removeGuardianErr.messageEn.contains("Settings"))
        assertTrue(removeGuardianErr.messageHi.contains("Owner") || removeGuardianErr.messageHi.contains("सेटिंग्स"))

        // 4. UNAVAILABLE / DEADLINE_EXCEEDED -> offline message
        val offlineErr = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.CREATE_CODE,
            throwable = ParentLinkCodedException("UNAVAILABLE", "Network unreachable"),
            accessProfile = ownerProfile,
            rawPathOverride = "organisations/org_sunrise_123456/parentLinkCodes/K7M2P9QX"
        )
        assertTrue(offlineErr.messageEn.contains("No internet connection"))
        assertTrue(offlineErr.messageHi.contains("इंटरनेट कनेक्शन"))

        // 5. NOT_FOUND / summary missing -> offers CREATE_SUMMARY_NOW recovery action
        val summaryMissingErr = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.GET_SUMMARY,
            throwable = ParentLinkCodedException("NOT_FOUND", "Not found"),
            accessProfile = ownerProfile,
            rawPathOverride = "organisations/org_sunrise_123456/childSummaries/stu_109876"
        )
        assertEquals(ParentLinkRecoveryAction.CREATE_SUMMARY_NOW, summaryMissingErr.recoveryAction)
        assertTrue(summaryMissingErr.messageEn.contains("Create summary now"))
        assertTrue(summaryMissingErr.messageHi.contains("अभी सारांश बनाएँ"))

        // 6. FAILED_PRECONDITION -> composite index message
        val indexErr = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.COLLECTION_GROUP_VERIFY,
            throwable = ParentLinkCodedException("FAILED_PRECONDITION", "The query requires an index"),
            accessProfile = ownerProfile,
            rawPathOverride = "childSummaries"
        )
        assertTrue(indexErr.messageEn.contains("Firestore index"))
        assertTrue(indexErr.messageHi.contains("Firestore इंडेक्स"))

        // 7. Domain error codes: expired, revoked, used up, guardian limit (4/4), left student
        val domainCodes = listOf(
            ParentLinkErrorMapper.DOMAIN_ERROR_CODE_EXPIRED to "expired",
            ParentLinkErrorMapper.DOMAIN_ERROR_CODE_REVOKED to "revoked",
            ParentLinkErrorMapper.DOMAIN_ERROR_CODE_USED_UP to "maximum uses",
            ParentLinkErrorMapper.DOMAIN_ERROR_GUARDIAN_LIMIT to "4/4",
            ParentLinkErrorMapper.DOMAIN_ERROR_STUDENT_LEFT to "left the school"
        )
        for ((code, expectedSubstr) in domainCodes) {
            val mapped = ParentLinkErrorMapper.mapDomainError(
                operation = ParentLinkOperation.CREATE_CODE,
                domainCode = code,
                maskedPath = "organisations/org_…/childSummaries/stu_…"
            )
            assertTrue("Expected '$expectedSubstr' in '${mapped.messageEn}'", mapped.messageEn.contains(expectedSubstr, ignoreCase = true))
            assertTrue(mapped.messageHi.isNotBlank())
        }
    }

    @Test
    fun `ParentLinkPrivacyMasker masks all IDs to 4 characters and never leaks raw IDs or PII in report text`() {
        assertEquals("org_…", ParentLinkPrivacyMasker.maskId4("org_9f3a12b4c5d6e7f8"))
        assertEquals("stu_…", ParentLinkPrivacyMasker.maskId4("stu_10987654321"))
        assertEquals("K7M2…", ParentLinkPrivacyMasker.maskId4("K7M2P9QX"))
        assertEquals(
            "organisations/org_…/childSummaries/stu_…",
            ParentLinkPrivacyMasker.maskFirestorePath("organisations/org_9f3a12b4c5d6e7f8/childSummaries/stu_10987654321")
        )
        assertEquals(
            "organisations/org_…/parentLinkCodes/K7M2…",
            ParentLinkPrivacyMasker.maskFirestorePath("organisations/org_9f3a12b4c5d6e7f8/parentLinkCodes/K7M2P9QX")
        )
    }

    @Test
    fun `ParentLinkCardStateResolver resolves all 5 states and formats Last synced label`() {
        val nowMs = 1_796_800_000_000L

        // State 1: No summary yet
        assertEquals(
            ParentLinkCardState.NO_SUMMARY_YET,
            ParentLinkCardStateResolver.resolve(linkState = null, isStudentActive = true, nowMs = nowMs)
        )
        assertEquals(
            ParentLinkCardState.NO_SUMMARY_YET,
            ParentLinkCardStateResolver.resolve(
                linkState = ChildParentLinkState(childKey = "stu_10", summaryExists = false),
                isStudentActive = true,
                nowMs = nowMs
            )
        )

        // State 2: Summary ready, not linked
        assertEquals(
            ParentLinkCardState.SUMMARY_READY_NOT_LINKED,
            ParentLinkCardStateResolver.resolve(
                linkState = ChildParentLinkState(childKey = "stu_10", summaryExists = true, updatedAtMs = nowMs),
                isStudentActive = true,
                nowMs = nowMs
            )
        )

        // State 3: N guardians linked
        assertEquals(
            ParentLinkCardState.GUARDIANS_LINKED,
            ParentLinkCardStateResolver.resolve(
                linkState = ChildParentLinkState(
                    childKey = "stu_10",
                    summaryExists = true,
                    guardianUids = listOf("g1", "g2"),
                    updatedAtMs = nowMs
                ),
                isStudentActive = true,
                nowMs = nowMs
            )
        )

        // State 4: Code active
        val usableCode = ParentLinkCodeEngine.createLinkCode(
            orgId = "org_1",
            schoolId = "sch_1",
            childKey = "stu_10",
            childName = "Aarav Sharma",
            createdByUid = "owner_1",
            nowMs = nowMs
        ).copy(code = "ABCD2345")
        assertEquals(
            ParentLinkCardState.CODE_ACTIVE,
            ParentLinkCardStateResolver.resolve(
                linkState = ChildParentLinkState(
                    childKey = "stu_10",
                    summaryExists = true,
                    guardianUids = listOf("g1"),
                    activeCodes = listOf(usableCode),
                    updatedAtMs = nowMs
                ),
                isStudentActive = true,
                nowMs = nowMs
            )
        )

        // State 5: Left (read-only until ...)
        assertEquals(
            ParentLinkCardState.LEFT_READ_ONLY,
            ParentLinkCardStateResolver.resolve(
                linkState = ChildParentLinkState(
                    childKey = "stu_10",
                    summaryExists = true,
                    summaryStatus = ChildSummaryContract.STATUS_LEFT,
                    readOnlyUntilMs = nowMs + 86_400_000L
                ),
                isStudentActive = true,
                nowMs = nowMs
            )
        )
        assertEquals(
            ParentLinkCardState.LEFT_READ_ONLY,
            ParentLinkCardStateResolver.resolve(
                linkState = ChildParentLinkState(childKey = "stu_10", summaryExists = true),
                isStudentActive = false,
                nowMs = nowMs
            )
        )

        // Last synced formatting
        val utc = TimeZone.getTimeZone("UTC")
        val enLabel = ParentLinkCardStateResolver.formatLastSyncedLabel(1_796_800_000_000L, isHindi = false, timeZone = utc)
        val hiLabel = ParentLinkCardStateResolver.formatLastSyncedLabel(1_796_800_000_000L, isHindi = true, timeZone = utc)
        assertTrue(enLabel.startsWith("Last synced: "))
        assertTrue(hiLabel.startsWith("अंतिम सिंक: "))
        assertEquals("Last synced: Never synced", ParentLinkCardStateResolver.formatLastSyncedLabel(0L, isHindi = false, timeZone = utc))
    }

    private class FakeSelfTestBackend(
        var failAtStep: ParentLinkSelfTestStepId? = null,
        var failWithCodeName: String = "PERMISSION_DENIED",
        var collectionGroupCount: Int = 0
    ) : ParentLinkSelfTestBackend {
        var reads = 0
        var writes = 0
        var stepERecordedCode: String? = null
        var stepFRevokedCode: String? = null

        override suspend fun runStepACheckMembership(
            orgId: String,
            schoolId: String,
            userUid: String
        ): ParentLinkSelfTestBackend.StepAMembershipOutcome {
            reads += 2
            if (failAtStep == ParentLinkSelfTestStepId.STEP_A_SESSION_MEMBERSHIP) {
                throw ParentLinkCodedException(failWithCodeName, "Step A denied")
            }
            return ParentLinkSelfTestBackend.StepAMembershipOutcome(
                userUid = userUid,
                orgId = orgId,
                schoolId = schoolId,
                memberDocExists = true,
                memberStatus = "active",
                roleLabel = "OWNER",
                moduleSummary = "OWNER (all modules edit)",
                orgDocExists = true
            )
        }

        override suspend fun runStepBReadSummary(
            orgId: String,
            childKey: String
        ): ParentLinkSelfTestBackend.StepBReadSummaryOutcome {
            reads += 1
            if (failAtStep == ParentLinkSelfTestStepId.STEP_B_READ_CHILD_SUMMARY) {
                throw ParentLinkCodedException(failWithCodeName, "Step B denied")
            }
            return ParentLinkSelfTestBackend.StepBReadSummaryOutcome(
                exists = true,
                status = "ACTIVE",
                guardianUids = listOf("g_123456"),
                updatedAtMs = 1_796_800_000_000L
            )
        }

        override suspend fun runStepCBuildAndWriteSummary(
            orgId: String,
            schoolId: String,
            childKey: String,
            existingSummaryExists: Boolean,
            existingGuardians: List<String>
        ): ParentLinkSelfTestBackend.StepCWriteSummaryOutcome {
            writes += 1
            if (failAtStep == ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY) {
                throw ParentLinkCodedException(failWithCodeName, "Step C denied")
            }
            return ParentLinkSelfTestBackend.StepCWriteSummaryOutcome(
                payloadByteSize = 1850,
                mergedPreservingGuardians = existingSummaryExists
            )
        }

        override suspend fun runStepDQueryCodes(
            orgId: String,
            childKey: String
        ): ParentLinkSelfTestBackend.StepDQueryCodesOutcome {
            reads += 1
            if (failAtStep == ParentLinkSelfTestStepId.STEP_D_QUERY_PARENT_LINK_CODES) {
                throw ParentLinkCodedException(failWithCodeName, "Step D denied")
            }
            return ParentLinkSelfTestBackend.StepDQueryCodesOutcome(
                totalMatchingCodes = 1,
                activeCodesCount = 1
            )
        }

        override suspend fun runStepECreateTempCode(
            orgId: String,
            schoolId: String,
            childKey: String,
            userUid: String
        ): ParentLinkSelfTestBackend.StepECreateTempCodeOutcome {
            writes += 1
            reads += 1
            if (failAtStep == ParentLinkSelfTestStepId.STEP_E_CREATE_TEMP_CODE) {
                throw ParentLinkCodedException(failWithCodeName, "Step E denied")
            }
            stepERecordedCode = "T9X8W7V6"
            return ParentLinkSelfTestBackend.StepECreateTempCodeOutcome(
                code = "T9X8W7V6",
                verifiedOnServer = true,
                expiresAtMs = 1_796_800_600_000L
            )
        }

        override suspend fun runStepFRevokeTempCode(orgId: String, code: String) {
            writes += 1
            if (failAtStep == ParentLinkSelfTestStepId.STEP_F_REVOKE_TEMP_CODE) {
                throw ParentLinkCodedException(failWithCodeName, "Step F revoke denied")
            }
            stepFRevokedCode = code
        }

        override suspend fun runStepGCollectionGroupCheck(userUid: String): Int {
            reads += 1
            if (failAtStep == ParentLinkSelfTestStepId.STEP_G_COLLECTION_GROUP_CHECK) {
                throw ParentLinkCodedException("FAILED_PRECONDITION", "Step G index missing")
            }
            return collectionGroupCount
        }

        override fun currentTotalReads(): Int = reads
        override fun currentTotalWrites(): Int = writes
    }

    @Test
    fun `ParentLinkSelfTestRunner executes all 7 steps, revokes temporary code, masks IDs, and reports ReadMeter and WriteMeter deltas`() = runBlocking {
        val ownerProfile = makeOwnerProfile("uid_owner_secret_999")
        val backend = FakeSelfTestBackend(collectionGroupCount = 0)
        val report = ParentLinkSelfTestRunner.execute(
            backend = backend,
            orgId = "org_sunrise_888",
            schoolId = "sch_123456",
            childKey = "stu_987654",
            userUid = "uid_owner_secret_999",
            accessProfile = ownerProfile
        )

        assertTrue(report.allPassedOrSkipped)
        assertFalse(report.revokeCleanupFailedLoudWarning)
        assertEquals("T9X8W7V6", backend.stepERecordedCode)
        assertEquals("T9X8W7V6", backend.stepFRevokedCode)
        assertEquals(5, report.totalReads)
        assertEquals(3, report.totalWrites)

        // Step (g) should be SKIPPED when Owner UID is not in guardianUids (count == 0)
        val stepG = report.steps.first { it.step == ParentLinkSelfTestStepId.STEP_G_COLLECTION_GROUP_CHECK }
        assertEquals(ParentLinkSelfTestStatus.SKIPPED, stepG.status)

        // Privacy check: report text must contain only 4-char masked IDs, never raw IDs
        val textEn = report.toPrivacySafeText(isHindi = false)
        assertFalse(textEn.contains("uid_owner_secret_999"))
        assertFalse(textEn.contains("org_sunrise_888"))
        assertFalse(textEn.contains("stu_987654"))
        assertFalse(textEn.contains("T9X8W7V6"))
        assertTrue(textEn.contains("uid_…"))
        assertTrue(textEn.contains("org_…"))
        assertTrue(textEn.contains("stu_…"))
    }

    @Test
    fun `ParentLinkSelfTestRunner flags loud warning if step F revoke fails and records exact failure at any step`() = runBlocking {
        val ownerProfile = makeOwnerProfile("uid_owner_secret_999")

        // Case 1: Failure at Step C (write summary) stops before creating any code and reports PERMISSION_DENIED
        val failCBackend = FakeSelfTestBackend(
            failAtStep = ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY,
            failWithCodeName = "PERMISSION_DENIED"
        )
        val failCReport = ParentLinkSelfTestRunner.execute(
            backend = failCBackend,
            orgId = "org_sunrise_888",
            schoolId = "sch_123456",
            childKey = "stu_987654",
            userUid = "uid_owner_secret_999",
            accessProfile = ownerProfile
        )
        assertFalse(failCReport.allPassedOrSkipped)
        assertEquals(ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY, failCReport.firstFailedStep?.step)
        assertEquals("PERMISSION_DENIED", failCReport.firstFailedStep?.errorCode)

        // Case 2: Failure at Step F (revoke temporary test code) raises revokeCleanupFailedLoudWarning = true
        val failFBackend = FakeSelfTestBackend(
            failAtStep = ParentLinkSelfTestStepId.STEP_F_REVOKE_TEMP_CODE,
            failWithCodeName = "UNAVAILABLE"
        )
        val failFReport = ParentLinkSelfTestRunner.execute(
            backend = failFBackend,
            orgId = "org_sunrise_888",
            schoolId = "sch_123456",
            childKey = "stu_987654",
            userUid = "uid_owner_secret_999",
            accessProfile = ownerProfile
        )
        assertTrue(failFReport.revokeCleanupFailedLoudWarning)
        assertFalse(failFReport.allPassedOrSkipped)
        val stepF = failFReport.steps.first { it.step == ParentLinkSelfTestStepId.STEP_F_REVOKE_TEMP_CODE }
        assertEquals(ParentLinkSelfTestStatus.FAILED, stepF.status)
        assertEquals("UNAVAILABLE", stepF.errorCode)

        // Case 3: Non-Owner/non-Admin guard
        val teacherProfile = MemberAccessProfile(
            uid = "teacher_1",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(
                attendance = AccessLevel.EDIT,
                marks = AccessLevel.EDIT,
                settings = AccessLevel.NONE
            )
        )
        assertFalse(ParentLinkSelfTestRunner.canRunSelfTest(teacherProfile, "sch_1"))
        assertTrue(ParentLinkSelfTestRunner.canRunSelfTest(ownerProfile, "sch_1"))
        assertTrue(ParentBridgeAccessPolicy.canWriteChildSummary(teacherProfile, "sch_1"))
        assertFalse(ParentBridgeAccessPolicy.canListLinkCodes(teacherProfile, "sch_1"))
    }
}
