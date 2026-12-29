package com.example

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.ChildSummaryBatchWriter
import com.example.data.cloud.ChildSummaryPublisher
import com.example.data.cloud.ExistingSummaryMeta
import com.example.data.cloud.SummaryWriteOp
import com.example.data.cloud.WriteMeter
import com.example.domain.AccessLevel
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummarySanitizer
import com.example.domain.ChildSummaryTrigger
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.GuardianAddValidation
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParsedParentLinkToken
import com.example.domain.PaymentMode
import com.example.domain.SchoolNoticeRecord
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentInfoValidator
import com.example.domain.StudentLifecycle
import com.example.domain.TeacherAccessScope
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.domain.WhatsAppPrivacySanitizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class ParentDataBridgeC1UnitTest {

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
        leftReason: String = ""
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
        usesTransport = true,
        transportRouteId = "route_north",
        transportRouteName = "North Bus",
        transportStopName = "Station Chowk",
        status = status,
        leftDate = leftDate,
        leftReason = leftReason
    )

    private fun makeFeeSummary(
        student: StudentEntity,
        totalDue: Int = 1200,
        dueMonths: List<String> = listOf("DEC"),
        receipts: List<FeeReceiptRecord> = emptyList()
    ) = StudentFeeAccountSummary(
        studentDocId = "stu_${student.id}",
        student = student,
        usesTransport = student.usesTransport,
        monthRows = emptyList(),
        allCells = emptyList(),
        totalScheduledFee = 2400,
        totalPaidOnGrid = 2400 - totalDue,
        totalConcessionOnGrid = 300,
        totalRemainingDue = totalDue,
        dueMonthsList = dueMonths,
        receipts = receipts,
        activeOverride = null
    )

    private fun makeInput(
        student: StudentEntity = sampleStudent(),
        nowMs: Long = 1_796_500_000_000L,
        guardianUids: List<String> = listOf("parent_uid_1"),
        notices: List<SchoolNoticeRecord> = emptyList(),
        diary: List<ClassDiaryEntryRecord> = emptyList(),
        feeAccount: StudentFeeAccountSummary? = null,
        attendanceSheets: List<StudentAttendanceSheet> = emptyList(),
        marks: List<MarkEntity> = emptyList(),
        routes: List<TransportRouteRecord> = emptyList()
    ) = ChildSummaryBuildInput(
        orgId = "org_sunrise",
        schoolDocId = "sch_1",
        school = sampleSchool,
        studentDocId = "stu_${student.id}",
        student = student,
        session = "2026-2027",
        todayIso = "2026-12-06",
        nowMs = nowMs,
        existingGuardianUids = guardianUids,
        existingPhotoUrl = null,
        attendanceSheets = attendanceSheets,
        feeAccountSummary = feeAccount,
        studentMarks = marks,
        subjectNames = listOf("Hindi", "Maths"),
        passPercent = 33,
        schoolNotices = notices,
        classDiaryEntries = diary,
        transportRoutes = routes
    )

    @Test
    fun `ChildSummaryEngine enforces strict allow-list across top-level and every nested map`() {
        val st = sampleStudent()
        val receipt = FeeReceiptRecord(
            id = "rcpt_1",
            schoolId = "sch_1",
            session = "2026-2027",
            receiptNumber = "RCP-001",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            receiptDateIso = "2026-12-01",
            studentId = "stu_10",
            studentName = "Aarav Sharma",
            studentAdmNo = "ADM-101",
            fatherName = "Rajesh Sharma",
            className = "5th",
            section = "A",
            rollNo = 7,
            lineItems = emptyList(),
            totalBeforeConcession = 1500,
            concessionMode = com.example.domain.ConcessionMode.RUPEES,
            concessionScope = com.example.domain.ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 300,
            concessionRemark = "Staff relative secret concession",
            netPayableAmount = 1200,
            amountPaid = 1200,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            paymentNote = "Internal clerk note: call 9876543210",
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "owner_1",
            receivedByName = "Principal",
            issuedAtMs = 1_796_400_000_000L
        )
        val feeAccount = makeFeeSummary(st, totalDue = 1200, receipts = listOf(receipt))
        val attendance = StudentAttendanceSheet(
            id = "att_1",
            schoolId = "sch_1",
            session = "2026-2027",
            className = "5th",
            section = "A",
            date = "2026-12-05",
            entries = mapOf("stu_10" to StudentAttendanceEntry(status = StudentAttendanceStatus.PRESENT, reason = "Medical note: fever"))
        )
        val route = TransportRouteRecord(
            id = "route_north",
            schoolId = "sch_1",
            routeName = "North Bus",
            vehicleNumber = "UP32 AB 1234",
            driverName = "Ramesh Driver",
            driverPhone = "9898989898",
            stops = listOf(TransportStop(stopId = "s1", stopName = "Station Chowk", monthlyFeeRs = 600))
        )
        val notice = SchoolNoticeRecord(
            id = "n_1",
            schoolId = "sch_1",
            title = "Winter Timings",
            bodyText = "School starts at 9 AM. Contact office 9876543210 or Aadhaar 1234 5678 9012.",
            noticeDateIso = "2026-12-04",
            createdByUid = "owner_1",
            createdByName = "Principal",
            createdAtMs = 1_796_400_000_000L
        )
        val diary = ClassDiaryEntryRecord(
            id = "d_1",
            schoolId = "sch_1",
            session = "2026-2027",
            dateIso = "2026-12-05",
            className = "5th",
            section = "A",
            subjectName = "Maths",
            classwork = "Chapter 4 fractions",
            homework = "Solve Q1-Q5; PAN ABCDE1234F",
            note = "Call 9988776655",
            authorUid = "teacher_1",
            authorName = "Teacher One"
        )

        val built = ChildSummaryEngine.buildSummary(
            makeInput(
                student = st,
                feeAccount = feeAccount,
                attendanceSheets = listOf(attendance),
                notices = listOf(notice),
                diary = listOf(diary),
                routes = listOf(route)
            )
        )

        val p = built.payload
        assertTrue(
            "Found unexpected top-level keys: ${p.keys - ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS}",
            p.keys.all { it in ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS }
        )
        assertEquals(1, p["schemaVersion"])
        assertEquals("Sunrise Public School", p["schoolDisplayName"])
        assertEquals(ChildSummaryContract.STATUS_ACTIVE, p["status"])
        assertEquals(0L, p["readOnlyUntilMs"])
        assertFalse("Base64 photo must never be included", "photoUrl" in p)

        val attMap = p["attendance"] as Map<*, *>
        assertTrue(attMap.keys.all { it in ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS })
        val feesMap = p["fees"] as Map<*, *>
        assertTrue(feesMap.keys.all { it in ChildSummaryContract.ALLOWED_FEES_KEYS })
        val receipts = feesMap["lastReceipts"] as List<*>
        assertEquals(1, receipts.size)
        assertTrue((receipts[0] as Map<*, *>).keys.all { it in ChildSummaryContract.ALLOWED_RECEIPT_KEYS })

        val transportMap = p["transport"] as Map<*, *>
        assertTrue(transportMap.keys.all { it in ChildSummaryContract.ALLOWED_TRANSPORT_KEYS })
        assertEquals("North Bus", transportMap["busName"])
        assertEquals("UP32 AB 1234", transportMap["busNumber"])
        assertEquals("Station Chowk", transportMap["stopName"])

        val serialized = p.toString()
        listOf(
            "9876543210",
            "9123456789",
            "9898989898",
            "9988776655",
            "9812345678",
            "1234 5678 9012",
            "ABCDE1234F",
            "FAKE_HUGE_BLOB",
            "Staff relative secret concession",
            "Medical note",
            "Rajesh Sharma",
            "Sunita Sharma",
            "Private Colony",
            "Ramesh Driver"
        ).forEach { forbidden ->
            assertFalse("Forbidden sensitive value leaked into childSummary: $forbidden", serialized.contains(forbidden))
        }
    }

    @Test
    fun `ChildSummaryEngine caps document strictly under 100 KB and sets truncated flag`() {
        val hugeNotices = (1..25).map { idx ->
            SchoolNoticeRecord(
                id = "n_$idx",
                schoolId = "sch_1",
                title = "Notice $idx " + "A".repeat(300),
                bodyText = "Body $idx " + "B".repeat(2000),
                noticeDateIso = "2026-12-01",
                createdByUid = "owner_1",
                createdByName = "Principal",
                createdAtMs = 1_796_400_000_000L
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
                classwork = "CW " + "C".repeat(1500),
                homework = "HW " + "D".repeat(1500),
                authorUid = "teacher_1",
                authorName = "Teacher One"
            )
        }
        // Use a tight custom byte cap (2048 B) to verify progressive truncation & flag deterministically
        val built = ChildSummaryEngine.buildSummary(
            makeInput(notices = hugeNotices, diary = hugeDiary).copy(maxDocumentBytes = 2048)
        )
        assertTrue(
            "Document bytes (${built.estimatedBytes}) must be <= 2048",
            built.estimatedBytes <= 2048
        )
        assertTrue("Expected truncated=true when document exceeded cap", built.truncated)
        assertEquals(true, built.payload["truncated"])

        // Also check default 90 KB cap stays well below 100 KB
        val defaultBuilt = ChildSummaryEngine.buildSummary(makeInput(notices = hugeNotices, diary = hugeDiary))
        assertTrue(defaultBuilt.estimatedBytes <= ChildSummaryContract.MAX_DOCUMENT_BYTES)
    }

    @Test
    fun `summaryHash is stable across updatedAtMs and guardianUids changes but changes on content change`() {
        val b1 = ChildSummaryEngine.buildSummary(makeInput(nowMs = 1_796_500_000_000L, guardianUids = listOf("u1")))
        val b2 = ChildSummaryEngine.buildSummary(makeInput(nowMs = 1_796_500_999_000L, guardianUids = listOf("u1", "u2")))
        assertEquals("Hash must ignore updatedAtMs and guardianUids", b1.summaryHash, b2.summaryHash)

        val b3 = ChildSummaryEngine.buildSummary(
            makeInput(student = sampleStudent(name = "Aarav Kumar"))
        )
        assertNotEquals("Hash must change when childName changes", b1.summaryHash, b3.summaryHash)
    }

    @Test
    fun `LEFT student clears heavy blocks, preserves fees, and stops publishing after 30-day window`() {
        val leftStudent = sampleStudent(
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-11-10",
            leftReason = "Family relocated"
        )
        val withinWindowMs = ChildSummaryEngine.computeReadOnlyUntilMs("2026-11-10", 0L) - 86_400_000L
        val afterWindowMs = ChildSummaryEngine.computeReadOnlyUntilMs("2026-11-10", 0L) + 86_400_000L

        assertTrue(
            ChildSummaryEngine.shouldPublishSummary(leftStudent, "stu_10", "sch_1", emptyList(), withinWindowMs)
        )
        assertFalse(
            ChildSummaryEngine.shouldPublishSummary(leftStudent, "stu_10", "sch_1", emptyList(), afterWindowMs)
        )

        val feeAccount = makeFeeSummary(leftStudent, totalDue = 500)
        val built = ChildSummaryEngine.buildSummary(
            makeInput(
                student = leftStudent,
                nowMs = withinWindowMs,
                feeAccount = feeAccount,
                notices = listOf(
                    SchoolNoticeRecord(
                        id = "n1",
                        schoolId = "sch_1",
                        title = "Holiday",
                        bodyText = "Closed",
                        noticeDateIso = "2026-12-01",
                        createdByUid = "owner_1",
                        createdByName = "Principal",
                        createdAtMs = 1_796_400_000_000L
                    )
                )
            )
        )
        assertEquals(ChildSummaryContract.STATUS_LEFT, built.payload["status"])
        assertTrue((built.payload["readOnlyUntilMs"] as Long) > 0L)
        assertTrue((built.payload["notices"] as List<*>).isEmpty())
        assertTrue((built.payload["diary"] as List<*>).isEmpty())
        assertTrue((built.payload["results"] as List<*>).isEmpty())
        assertNull(built.payload["transport"])
        assertNull(built.payload["nextEvent"])
        val fees = built.payload["fees"] as Map<*, *>
        assertEquals(500, fees["totalDue"])
    }

    @Test
    fun `ChildSummaryPublisher batches max 400 ops, skips unchanged hashes, preserves guardians, and retries failures`() = runBlocking {
        WriteMeter.resetForDebug()
        val committedBatches = CopyOnWriteArrayList<List<SummaryWriteOp>>()
        val failOnce = AtomicInteger(1)
        val fakeWriter = object : ChildSummaryBatchWriter {
            override suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta {
                return ExistingSummaryMeta(exists = childKey == "stu_existing", summaryHash = "")
            }

            override suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>) {
                if (items.any { it.summary.childKey == "stu_flaky" } && failOnce.getAndDecrement() > 0) {
                    throw IllegalStateException("Transient network error")
                }
                committedBatches.add(items)
            }
        }

        val quietErrors = CopyOnWriteArrayList<String>()
        val publisher = ChildSummaryPublisher(
            writer = fakeWriter,
            debounceMs = 20L,
            retryDelayMs = 40L,
            maxBatchOps = 400,
            onQuietFailure = { quietErrors.add(it) }
        )

        // 1. 850 summaries split into 3 batches: 400, 400, 50
        val many = (1..850).map { i ->
            ChildSummaryEngine.buildSummary(
                makeInput(student = sampleStudent(id = i.toLong(), name = "Student $i")).copy(studentDocId = "stu_$i")
            )
        }
        publisher.enqueue("org_sunrise", many)
        delay(80L)
        val res1 = publisher.flushNow()
        val totalCommitted1 = committedBatches.sumOf { it.size }
        assertEquals(850, totalCommitted1)
        assertEquals(listOf(400, 400, 50), committedBatches.map { it.size })
        assertEquals(0, res1.failed)

        // 2. Publishing identical summaries again skips ALL 850 (0 extra writes)
        committedBatches.clear()
        publisher.enqueue("org_sunrise", many)
        delay(80L)
        val res2 = publisher.flushNow()
        assertEquals(0, committedBatches.size)
        assertEquals(0, res2.written)

        // 3. Existing doc uses mergePreservingGuardians = true
        val existingSummary = ChildSummaryEngine.buildSummary(makeInput().copy(studentDocId = "stu_existing"))
        publisher.publishImmediate("org_sunrise", existingSummary)
        assertEquals(1, committedBatches.size)
        assertTrue(committedBatches[0][0].mergePreservingGuardians)

        // 4. Failure queues quiet retry and succeeds on retry
        committedBatches.clear()
        val flaky = ChildSummaryEngine.buildSummary(makeInput().copy(studentDocId = "stu_flaky"))
        publisher.enqueue("org_sunrise", listOf(flaky))
        var waitedQuiet = 0
        while (quietErrors.isEmpty() && waitedQuiet < 40) {
            delay(50L)
            waitedQuiet++
        }
        assertTrue(quietErrors.isNotEmpty())
        var waitedRetry = 0
        while (committedBatches.isEmpty() && waitedRetry < 60) {
            delay(50L)
            waitedRetry++
        }
        assertEquals("Flaky summary should succeed on automatic retry", 1, committedBatches.size)
        assertEquals("stu_flaky", committedBatches[0][0].summary.childKey)
    }

    @Test
    fun `ParentLinkCodeEngine validates format, expiry, max 4 guardians, and scrubs WhatsApp share message`() {
        val nowMs = 1_796_500_000_000L
        val rec = ParentLinkCodeEngine.createLinkCode(
            orgId = "org_sunrise",
            schoolId = "sch_1",
            childKey = "stu_10",
            childName = "आर्यन शर्मा",
            createdByUid = "owner_1",
            nowMs = nowMs
        )
        assertTrue(ParentLinkCodeEngine.isValidCodeFormat(rec.code))
        assertEquals(8, rec.code.length)
        assertTrue(rec.isUsable(nowMs + 1000L))
        assertFalse(rec.isUsable(rec.expiresAtMs + 1L))
        assertFalse(rec.copy(revoked = true).isUsable(nowMs))
        assertFalse(rec.copy(usesLeft = 0).isUsable(nowMs))

        assertEquals(
            GuardianAddValidation.ALLOWED,
            ParentLinkCodeEngine.validateGuardianAddition(listOf("g1", "g2", "g3"), "g4")
        )
        assertEquals(
            GuardianAddValidation.ALREADY_LINKED,
            ParentLinkCodeEngine.validateGuardianAddition(listOf("g1", "g2"), "g2")
        )
        assertEquals(
            GuardianAddValidation.LIMIT_REACHED,
            ParentLinkCodeEngine.validateGuardianAddition(listOf("g1", "g2", "g3", "g4"), "g5")
        )

        val hiMsg = ParentLinkCodeEngine.buildShareMessage(
            schoolDisplayName = "Sunrise Public School",
            childName = "आर्यन शर्मा",
            classSection = "5th-A",
            code = rec.code,
            expiryDisplayDate = "14 Dec 2026",
            isHindi = true,
            orgId = rec.orgId
        )
        val expectedToken = "org_sunrise~${rec.code}"
        assertTrue("Hindi share message must include full link token on its own line", hiMsg.lines().any { it == expectedToken })
        assertTrue(hiMsg.contains("पूरा कोड कॉपी करें / Copy the full code"))
        assertTrue(hiMsg.contains("Sunrise Public School"))
        assertTrue(hiMsg.contains("आर्यन शर्मा"))
        assertFalse(ChildSummarySanitizer.sanitizeFreeText("Aadhaar 1234 5678 9012 call 9876543210", 200).contains("9876543210"))
    }

    @Test
    fun `ParentLinkCodeEngine link token build and parse handle round-trip, whitespace, lowercase, zero-width, legacy bare code, and malformed inputs`() {
        val orgId = "org_9f3a12b4c5d6e7f8"
        val code = "K7M2P9QX"
        val token = ParentLinkCodeEngine.buildLinkToken(orgId, code.lowercase())
        assertEquals("org_9f3a12b4c5d6e7f8~K7M2P9QX", token)

        // Exact round-trip
        val parsedExact = ParentLinkCodeEngine.parseLinkToken(token)
        assertEquals(ParsedParentLinkToken(orgId = orgId, code = code), parsedExact)
        assertTrue(parsedExact!!.isFullToken)

        // Preserves mixed-case orgId while normalizing code to uppercase
        val mixedOrg = "Org_AbCd1234-XY"
        val parsedMixed = ParentLinkCodeEngine.parseLinkToken("  $mixedOrg~k7m2p9qx  ")
        assertEquals(ParsedParentLinkToken(orgId = mixedOrg, code = "K7M2P9QX"), parsedMixed)

        // Tolerates spaces, newlines, non-breaking spaces, lowercase code, and zero-width / bidi chars
        val noisy = " \n\t\u200B$orgId \u200C~\n\uFEFF k7m2\u00A0p9\u200Dqx\u200E \r\n"
        assertEquals(
            ParsedParentLinkToken(orgId = orgId, code = code),
            ParentLinkCodeEngine.parseLinkToken(noisy)
        )

        // Legacy bare code (no '~') parses with orgId = null for display/migration messaging
        val legacy = ParentLinkCodeEngine.parseLinkToken("  \u200Bk7m2 p9qx\n ")
        assertEquals(ParsedParentLinkToken(orgId = null, code = code), legacy)
        assertFalse(legacy!!.isFullToken)

        // Malformed inputs strictly rejected
        val malformedInputs = listOf(
            null,
            "",
            "   \n\t  ",
            "$orgId~",
            "~$code",
            "org_a~org_b~$code",
            "$orgId~00001111", // '0' and '1' excluded from Crockford alphabet
            "$orgId~OOOIII22", // 'O' and 'I' excluded from Crockford alphabet
            "$orgId~ABC23",    // too short (< 6)
            "$orgId~ABCD23456",// too long (> 8)
            "org/bad~$code",   // slash forbidden in Firestore doc ID
            "org.bad~$code",   // dot forbidden by isValidId
            "../other~$code",  // path traversal attempt
            "${"a".repeat(129)}~$code", // orgId > 128 chars
            "hello world message with no valid code",
            "*$orgId~$code*"   // stray punctuation/markdown
        )
        malformedInputs.forEach { bad ->
            assertNull("Malformed token must be rejected: '$bad'", ParentLinkCodeEngine.parseLinkToken(bad))
        }

        // buildLinkToken rejects invalid orgId / code
        var threwOrg = false
        try {
            ParentLinkCodeEngine.buildLinkToken("bad/org", code)
        } catch (_: IllegalArgumentException) {
            threwOrg = true
        }
        assertTrue("buildLinkToken must reject invalid orgId", threwOrg)

        var threwCode = false
        try {
            ParentLinkCodeEngine.buildLinkToken(orgId, "0O1I2345")
        } catch (_: IllegalArgumentException) {
            threwCode = true
        }
        assertTrue("buildLinkToken must reject invalid Crockford code", threwCode)
    }

    @Test
    fun `WhatsAppPrivacySanitizer preserves full link tokens in Hindi and English share messages while redacting real PII`() {
        val trickyOrgIds = listOf(
            "org_9f3a12b4c5d6e7f8",
            "org_123456789012abcd", // 12 consecutive digits (Aadhaar-like)
            "org_9876543210abcdef", // 10 digits starting with 9 (Indian mobile-like)
            "org-abcde1234f-01",    // PAN-like segment between hyphens
            "org_123456789012_abcde1234f_9876543210_long_school_id_2026"
        )
        val code = "K7M2P9QX"

        trickyOrgIds.forEach { orgId ->
            val expectedToken = ParentLinkCodeEngine.buildLinkToken(orgId, code)
            listOf(true, false).forEach { isHindi ->
                val msg = ParentLinkCodeEngine.buildShareMessage(
                    schoolDisplayName = "Sunrise Public School",
                    childName = if (isHindi) "आर्यन शर्मा" else "Aarav Sharma",
                    classSection = "5th-A",
                    code = code,
                    expiryDisplayDate = "14 Dec 2026",
                    isHindi = isHindi,
                    orgId = orgId
                )
                assertTrue(
                    "Token $expectedToken must appear intact on its own line (isHindi=$isHindi)",
                    msg.lines().any { it == expectedToken }
                )
                assertTrue(
                    "Copy-full-code note must be present (isHindi=$isHindi)",
                    msg.contains("पूरा कोड कॉपी करें / Copy the full code")
                )
                assertFalse(
                    "Sanitizer must not false-flag valid link token $expectedToken as sensitive doc",
                    WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(msg)
                )
                assertEquals(
                    "Re-sanitizing share message must be an identity no-op for $expectedToken",
                    msg,
                    WhatsAppPrivacySanitizer.sanitizeOutgoingText(msg)
                )
                assertTrue(
                    "Log masking must keep token $expectedToken intact",
                    WhatsAppPrivacySanitizer.maskSensitiveForLog(msg).contains(expectedToken)
                )
                val waUrl = WhatsAppPhoneNormalizer.buildWaMeUrl("919876543210", msg)
                assertTrue(
                    "wa.me URL must preserve unescaped token $expectedToken",
                    waUrl.contains(expectedToken)
                )
            }
        }

        // Real Aadhaar/PAN in the same message must STILL be redacted while token stays intact
        val mixedMessage = "Link Code:\norg_123456789012abcd~K7M2P9QX\nAadhaar 1234 5678 9012 PAN ABCDE1234F"
        assertTrue(WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(mixedMessage))
        val cleaned = WhatsAppPrivacySanitizer.sanitizeOutgoingText(mixedMessage)
        assertTrue(cleaned.contains("org_123456789012abcd~K7M2P9QX"))
        assertFalse(cleaned.contains("1234 5678 9012"))
        assertFalse(cleaned.contains("ABCDE1234F"))

        // Pure numeric Aadhaar disguised with ~CODE must NOT bypass Aadhaar redaction
        val spoofed = "123456789012~K7M2P9QX"
        assertTrue(WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(spoofed))
        assertFalse(WhatsAppPrivacySanitizer.sanitizeOutgoingText(spoofed).contains("123456789012"))
    }

    @Test
    fun `ParentBridgeAccessPolicy enforces role boundaries for teachers, fee clerks, and Owner`() {
        val owner = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions()
        )
        val teacher = MemberAccessProfile(
            uid = "u_teacher",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(attendance = AccessLevel.EDIT, marks = AccessLevel.EDIT)
        )
        val teacherScope = TeacherAccessScope(
            teacherId = "t_1",
            classTeacherSections = listOf("sch_1|5th|A"),
            assignedClassSectionSubjects = listOf("sch_1|5th|A|Maths")
        )
        val feeClerk = MemberAccessProfile(
            uid = "u_fee",
            role = OrgRole.OFFICE_OPERATOR,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf("sch_1"),
            permissions = MemberPermissions(fees = AccessLevel.EDIT)
        )

        assertTrue(ParentBridgeAccessPolicy.canRunManualParentSync(owner))
        assertFalse(ParentBridgeAccessPolicy.canRunManualParentSync(teacher))
        assertFalse(ParentBridgeAccessPolicy.canRunManualParentSync(feeClerk))

        assertTrue(ParentBridgeAccessPolicy.canRemoveGuardian(owner))
        assertFalse(ParentBridgeAccessPolicy.canRemoveGuardian(teacher))

        assertTrue(
            ParentBridgeAccessPolicy.canTriggerPublish(
                ChildSummaryTrigger.ATTENDANCE, teacher, "sch_1", "5th", "A", teacherScope
            )
        )
        assertFalse(
            ParentBridgeAccessPolicy.canTriggerPublish(
                ChildSummaryTrigger.ATTENDANCE, teacher, "sch_1", "6th", "B", teacherScope
            )
        )
        assertFalse(
            ParentBridgeAccessPolicy.canTriggerPublish(
                ChildSummaryTrigger.FEES, teacher, "sch_1", "5th", "A", teacherScope
            )
        )

        assertTrue(ParentBridgeAccessPolicy.canTriggerPublish(ChildSummaryTrigger.FEES, feeClerk, "sch_1"))
        assertFalse(ParentBridgeAccessPolicy.canTriggerPublish(ChildSummaryTrigger.ATTENDANCE, feeClerk, "sch_1"))
        assertFalse(ParentBridgeAccessPolicy.canTriggerPublish(ChildSummaryTrigger.MANUAL_SYNC, feeClerk, "sch_1"))
    }

    @Test
    fun `architecture guards verify no Cloud Functions added, no Toast or Snackbar, no Phase files, file line caps, index, and contract doc`() {
        val repoRoot = resolveRepoRoot()

        val functionsDir = File(repoRoot, "functions")
        if (functionsDir.exists()) {
            functionsDir.walkTopDown()
                .filter { it.isFile && (it.extension == "js" || it.extension == "ts") && !it.path.contains("node_modules") }
                .forEach { f ->
                    val text = f.readText()
                    val isReadOnlySec1GuardianLookup = f.name == "index.ts" &&
                        !text.contains("childSummaries`") &&
                        !text.contains("parentLinkCodes")
                    if (text.contains("childSummaries") && f.name != "index.ts") {
                        assertFalse("Must NOT add Cloud Functions for childSummaries: ${f.name}", true)
                    }
                    if (f.name == "index.ts" && text.contains("childSummaries")) {
                        // SEC-1 read-only guardian verification query in hasLinkedGuardianChild/Student is allowed; no writes.
                        assertFalse("Functions must not write childSummaries", Regex("""childSummaries[^;\n]*\.(set|update|add|delete)\(""").containsMatchIn(text))
                    }
                    assertFalse("Must NOT add Cloud Functions for parentLinkCodes: ${f.name}", text.contains("parentLinkCodes"))
                    @Suppress("UNUSED_VARIABLE")
                    val unusedCheck = isReadOnlySec1GuardianLookup
                }
        }

        val c1UiFiles = listOf(
            "app/src/main/java/com/example/ui/ParentBridgeComponents.kt",
            "app/src/main/java/com/example/ui/ParentBridgeViewModelExtensions.kt"
        )
        c1UiFiles.forEach { rel ->
            val src = File(repoRoot, rel).readText()
            assertFalse("No direct Toast allowed in $rel", src.contains("Toast.makeText"))
            assertFalse("No direct Snackbar allowed in $rel", src.contains("SnackbarHost") || src.contains("showSnackbar"))
        }

        val mainSrc = File(repoRoot, "app/src/main/java")
        val phaseFiles = mainSrc.walkTopDown().filter { it.isFile && it.name.contains("Phase") && it.extension == "kt" }.toList()
        assertTrue("No *Phase*.kt files allowed: $phaseFiles", phaseFiles.isEmpty())

        listOf(
            "app/src/main/java/com/example/domain/ChildSummaryEngine.kt",
            "app/src/main/java/com/example/domain/ParentLinkCodeModels.kt",
            "app/src/main/java/com/example/data/cloud/ChildSummaryPublisher.kt",
            "app/src/main/java/com/example/data/cloud/ParentLinkRepository.kt",
            "app/src/main/java/com/example/ui/ParentBridgeViewModelExtensions.kt",
            "app/src/main/java/com/example/ui/ParentBridgeComponents.kt"
        ).forEach { rel ->
            val lines = File(repoRoot, rel).readLines().size
            assertTrue("$rel has $lines lines (must be <= 2000)", lines <= 2000)
        }

        val indexesJson = File(repoRoot, "firestore.indexes.json").readText()
        assertTrue(indexesJson.contains("\"collectionGroup\": \"childSummaries\""))
        assertTrue(indexesJson.contains("\"fieldPath\": \"guardianUids\""))
        assertTrue(indexesJson.contains("\"arrayConfig\": \"CONTAINS\""))
        assertTrue(indexesJson.contains("\"queryScope\": \"COLLECTION_GROUP\""))

        val docFile = File(repoRoot, "docs/PARENT_DATA_CONTRACT_V1.md")
        assertTrue("docs/PARENT_DATA_CONTRACT_V1.md must exist", docFile.exists())
        val docText = docFile.readText()
        assertTrue(docText.contains("schemaVersion"))
        assertTrue(docText.contains("childSummaries"))
        assertTrue(docText.contains("parentLinkCodes"))
        assertTrue(docText.contains("readOnlyUntilMs"))
    }

    @Test
    fun `ChildSummaryEngine and Contract NEVER contain any extended studentInfo fields or group keys`() {
        val forbiddenKeys = (StudentInfoValidator.ALL_FIELD_NAMES + listOf(
            "identityIds",
            "categoryFacilities",
            "familyBank",
            "addressLocation",
            "previousAcademic"
        )).toSet()

        val allContractAllowedKeys = buildSet {
            addAll(ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS)
            addAll(ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS)
            addAll(ChildSummaryContract.ALLOWED_ATTENDANCE_DAY_KEYS)
            addAll(ChildSummaryContract.ALLOWED_FEES_KEYS)
            addAll(ChildSummaryContract.ALLOWED_RECEIPT_KEYS)
            addAll(ChildSummaryContract.ALLOWED_RESULT_KEYS)
            addAll(ChildSummaryContract.ALLOWED_NOTICE_KEYS)
            addAll(ChildSummaryContract.ALLOWED_DIARY_KEYS)
            addAll(ChildSummaryContract.ALLOWED_NEXT_EVENT_KEYS)
            addAll(ChildSummaryContract.ALLOWED_TRANSPORT_KEYS)
        }
        val overlap = allContractAllowedKeys.intersect(forbiddenKeys)
        assertTrue("ChildSummaryContract must NEVER permit studentInfo keys: $overlap", overlap.isEmpty())

        val built = ChildSummaryEngine.buildSummary(makeInput())
        fun collectMapKeys(node: Any?, out: MutableSet<String>) {
            when (node) {
                is Map<*, *> -> node.forEach { (k, v) ->
                    if (k is String) out += k
                    collectMapKeys(v, out)
                }
                is Iterable<*> -> node.forEach { collectMapKeys(it, out) }
            }
        }
        val emittedKeys = mutableSetOf<String>()
        collectMapKeys(built.payload, emittedKeys)
        val emittedOverlap = emittedKeys.intersect(forbiddenKeys)
        assertTrue("Emitted ChildSummary payload must NEVER include studentInfo keys: $emittedOverlap", emittedOverlap.isEmpty())
    }

    private fun resolveRepoRoot(): File {
        var cur = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(cur, "firestore.rules").exists()) return cur
            cur = cur.parentFile ?: return cur
        }
        return File(".").absoluteFile
    }
}
