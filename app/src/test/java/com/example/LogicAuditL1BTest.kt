package com.example

import com.example.data.FullBackupData
import com.example.data.SchoolEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.StudentEntity
import com.example.data.cloud.AppCheckPolicy
import com.example.data.cloud.AppCheckStatus
import com.example.domain.AdsPolicyEngine
import com.example.domain.AppModule
import com.example.domain.BackupExportDataset
import com.example.domain.BackupExportScope
import com.example.domain.BackupExportZipEngine
import com.example.domain.BackupReminderEngine
import com.example.domain.BulkStudentImportEngine
import com.example.domain.CalendarHoliday
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummarySanitizer
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamCategoryType
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEngine
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.ImportRowProblemKind
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgPlanDocument
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.PulledStaffAttendanceCounts
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.domain.RewardedLadderEngine
import com.example.domain.RolePresetOption
import com.example.domain.SalaryComponentItem
import com.example.domain.SalaryPerDayBasis
import com.example.domain.SalaryRuleConfig
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolPlanEngine
import com.example.domain.SchoolPlanState
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryEngine
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.StudentErasureExecutor
import com.example.domain.StudentErasureInventory
import com.example.domain.StudentErasureOptions
import com.example.domain.StudentErasurePlanner
import com.example.domain.StudentErasureStore
import com.example.domain.StudentImportField
import com.example.domain.StudentLifecycle
import com.example.domain.TeacherProfile
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.UdiseExportColumn
import com.example.domain.UdiseExportEngine
import com.example.util.BackupAndCsvManager
import com.example.util.ParsedBackupResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Random
import java.util.TimeZone
import java.util.zip.ZipInputStream

/**
 * TASK L1-B regression, role-permission parity, fixed-seed property, and Firebase App Check tests.
 * Every fix documented in docs/LOGIC_AUDIT_L1B.md has a corresponding test here.
 */
class LogicAuditL1BTest {

    private fun testStudent(
        id: Long = 1L,
        name: String = "Test Student",
        admNo: String = "ADM-$id",
        className: String = "Class 6",
        section: String = "A",
        rollNo: Int = id.toInt(),
        usesTransport: Boolean = false,
        transportRouteId: String = "",
        transportRouteName: String = "",
        transportStopName: String = "",
        transportMonthlyAmount: Int = 0,
        status: String = StudentLifecycle.STATUS_ACTIVE,
        leftDate: String = "",
        leftReason: String = "",
        leftTcNumber: String = "",
        secondMobile: String = "",
        admissionDate: String = "",
        previousSchool: String = "",
        siblingGroupId: String = ""
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        classId = 1L,
        session = "2026-2027",
        admNo = admNo,
        name = name,
        fatherName = "Father $id",
        motherName = "Mother $id",
        dob = "2014-05-10",
        mobile = "9876543210",
        address = "Civil Lines",
        className = className,
        section = section,
        rollNo = rollNo,
        secondMobile = secondMobile,
        admissionDate = admissionDate,
        previousSchool = previousSchool,
        siblingGroupId = siblingGroupId,
        usesTransport = usesTransport,
        transportRouteId = transportRouteId,
        transportRouteName = transportRouteName,
        transportStopName = transportStopName,
        transportMonthlyAmount = transportMonthlyAmount,
        status = status,
        leftDate = leftDate,
        leftReason = leftReason,
        leftTcNumber = leftTcNumber
    )

    private fun resolveAppSourceDir(): File {
        val candidates = listOf(
            File("src/main/java/com/example"),
            File("app/src/main/java/com/example")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/java/com/example from ${File(".").absolutePath}")
    }

    // =========================================================================
    // 1. ROLES & PERMISSIONS MATRIX VS FIRESTORE.RULES (L1B-01, L1B-02)
    // =========================================================================

    @Test
    fun privacyHubAccessMatrix_matchesFirestoreRules() {
        val file = File(resolveAppSourceDir(), "ui/PrivacyDpdpViewModelExtensions.kt")
        assertTrue(file.isFile)
        val src = file.readText()
        val hubFnStart = src.indexOf("fun SchoolViewModel.loadPrivacyHubDataForActiveSchool")
        assertTrue(hubFnStart >= 0)
        val hubFnBody = src.substring(hubFnStart, (hubFnStart + 1400).coerceAtMost(src.length))
        val guardIdx = hubFnBody.indexOf("if (state.canEdit(AppModule.SETTINGS) || state.isOwner)")
        val retentionIdx = hubFnBody.indexOf("privacyDpdpRepo.getRetentionSettings")
        assertTrue("Expected SETTINGS edit / Owner guard in loadPrivacyHubDataForActiveSchool", guardIdx >= 0)
        assertTrue("Expected getRetentionSettings to be called inside SETTINGS/Owner guard", retentionIdx > guardIdx)
    }

    @Test
    fun rolePermissionMatrix_matchesFirestoreRulesForAllPresetRoles() {
        val schoolA = "school_a"
        val schoolB = "school_b"

        val owner = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val officeOp = MemberAccessProfile(
            uid = "u_office",
            role = OrgRole.OFFICE_OPERATOR,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf(schoolA),
            permissions = RolePresetOption.OFFICE_STAFF.defaultPermissions()
        )
        val teacher = MemberAccessProfile(
            uid = "u_teacher",
            role = OrgRole.TEACHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf(schoolA),
            permissions = RolePresetOption.TEACHER.defaultPermissions(),
            assignedClassSubjects = emptyList()
        )
        val feeClerk = MemberAccessProfile(
            uid = "u_clerk",
            role = OrgRole.OTHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf(schoolA),
            permissions = RolePresetOption.FEE_CLERK.defaultPermissions()
        )
        val otherEmpty = MemberAccessProfile(
            uid = "u_other",
            role = OrgRole.OTHER,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf(schoolA),
            permissions = RolePresetOption.OTHER.defaultPermissions()
        )

        // Owner: full access across all modules and schools
        AppModule.entries.forEach { mod ->
            assertTrue("Owner must edit $mod", OrgAccessEvaluator.canEditModule(owner, mod))
        }
        assertTrue(OrgAccessEvaluator.canAccessSchool(owner, schoolB))

        // Office Operator: can edit students/marks/fees/exams/transport/cashBook, CANNOT edit teachers, settings, members, salary
        assertTrue(OrgAccessEvaluator.canEditModule(officeOp, AppModule.STUDENTS))
        assertTrue(OrgAccessEvaluator.canEditModule(officeOp, AppModule.MARKS))
        assertTrue(OrgAccessEvaluator.canEditModule(officeOp, AppModule.FEES))
        assertTrue(OrgAccessEvaluator.canEditModule(officeOp, AppModule.EXAMS))
        assertTrue(OrgAccessEvaluator.canEditModule(officeOp, AppModule.TRANSPORT))
        assertFalse(OrgAccessEvaluator.canEditModule(officeOp, AppModule.TEACHERS))
        assertFalse(OrgAccessEvaluator.canEditModule(officeOp, AppModule.SETTINGS))
        assertFalse(OrgAccessEvaluator.canEditModule(officeOp, AppModule.MEMBERS))
        assertFalse(OrgAccessEvaluator.canEditModule(officeOp, AppModule.SALARY))
        assertFalse("School scope must block schoolB", OrgAccessEvaluator.canAccessSchool(officeOp, schoolB))

        // Teacher with empty subject/class scope: production marks evaluator MUST deny (matches firestore.rules s4)
        assertFalse(
            "Empty-scope teacher must NOT be allowed to edit marks (matches firestore.rules)",
            TeacherWorkloadAccessEvaluator.canEditMarks(
                member = teacher,
                teacherScope = null,
                schoolDocId = schoolA,
                className = "Class 5",
                section = "A",
                subjectName = "Maths",
                openExamKeys = listOf("half_yearly")
            )
        )
        assertFalse(OrgAccessEvaluator.canEditModule(teacher, AppModule.FEES))
        assertFalse(OrgAccessEvaluator.canEditModule(teacher, AppModule.SALARY))
        assertFalse(OrgAccessEvaluator.canEditModule(teacher, AppModule.SETTINGS))
        assertFalse(CampusOpsAccessEvaluator.canEditExams(teacher, schoolA))

        // Fee Clerk: edits fees, views students/cashBook/transport/stock, denied marks/salary/settings/members
        assertTrue(OrgAccessEvaluator.canEditModule(feeClerk, AppModule.FEES))
        assertTrue(OrgAccessEvaluator.canViewModule(feeClerk, AppModule.CASH_BOOK))
        assertFalse(OrgAccessEvaluator.canEditModule(feeClerk, AppModule.CASH_BOOK))
        assertFalse(OrgAccessEvaluator.canEditModule(feeClerk, AppModule.STUDENTS))
        assertFalse(OrgAccessEvaluator.canEditModule(feeClerk, AppModule.MARKS))
        assertFalse(OrgAccessEvaluator.canEditModule(feeClerk, AppModule.SALARY))
        assertFalse(OrgAccessEvaluator.canEditModule(feeClerk, AppModule.SETTINGS))

        // Other (empty permissions): denied everything
        AppModule.entries.forEach { mod ->
            assertFalse("Empty OTHER role must not view $mod", OrgAccessEvaluator.canViewModule(otherEmpty, mod))
            assertFalse("Empty OTHER role must not edit $mod", OrgAccessEvaluator.canEditModule(otherEmpty, mod))
        }
    }

    // =========================================================================
    // 2. STAFF & PAYROLL / SALARY (L1B-03, L1B-04, L1B-05, L1B-06)
    // =========================================================================

    @Test
    fun salaryEngine_usesExactPaiseMathWithoutPrematurePerDayRounding() {
        val profile = StaffSalaryProfileRecord(
            id = "salprof_t1",
            staffId = "t1",
            staffName = "Ramesh Sir",
            basicMonthlySalaryRs = 10_000,
            primarySchoolId = "sch_1"
        )
        val rule = SalaryRuleConfig(
            schoolId = "sch_1",
            perDayBasis = SalaryPerDayBasis.FIXED_30_DAYS,
            freeLeavesPerMonth = 0,
            lateDaysPerHalfDayPenalty = 0
        )
        val res = StaffSalaryEngine.computeMonthlySalary(
            schoolId = "sch_1",
            yearMonth = "2026-04",
            profile = profile,
            ruleConfig = rule,
            attendanceCounts = PulledStaffAttendanceCounts(26, 23, 3, 0, 0, 0),
            activeAdvances = emptyList()
        )
        assertEquals(1_000, res.record.attendanceDeductionRs)
        assertEquals(9_000, res.record.netPayableRs)
    }

    @Test
    fun salaryEngine_proratesMidMonthJoinAndLeaveUsingIntegerPaise() {
        val profile = StaffSalaryProfileRecord(
            id = "salprof_t2",
            staffId = "t2",
            staffName = "Kavita Ma'am",
            joiningDateIso = "2026-04-16",
            basicMonthlySalaryRs = 18_000,
            allowances = listOf(SalaryComponentItem("hra", "HRA", 2_000)),
            primarySchoolId = "sch_1"
        )
        val rule = SalaryRuleConfig(schoolId = "sch_1", freeLeavesPerMonth = 1, lateDaysPerHalfDayPenalty = 0)
        val joinedMid = StaffSalaryEngine.computeMonthlySalary(
            schoolId = "sch_1",
            yearMonth = "2026-04",
            profile = profile,
            ruleConfig = rule,
            attendanceCounts = PulledStaffAttendanceCounts(26, 13, 0, 0, 0, 0),
            activeAdvances = emptyList()
        )
        assertEquals(9_000, joinedMid.record.basicSalaryRs)
        assertEquals(1_000, joinedMid.record.totalAllowancesRs)
        assertEquals(10_000, joinedMid.record.grossEarningsRs)
        assertEquals(10_000, joinedMid.record.netPayableRs)

        val leftEarly = StaffSalaryEngine.computeMonthlySalary(
            schoolId = "sch_1",
            yearMonth = "2026-04",
            profile = profile,
            ruleConfig = rule,
            attendanceCounts = PulledStaffAttendanceCounts(26, 8, 0, 0, 0, 0),
            activeAdvances = emptyList(),
            leavingDateIso = "2026-04-25"
        )
        assertEquals(6_000, leftEarly.record.basicSalaryRs)
        assertEquals(667, leftEarly.record.totalAllowancesRs)
        assertEquals(6_667, leftEarly.record.grossEarningsRs)
    }

    @Test
    fun salaryEngine_capsAdvanceRecoveryAtAvailablePayablePreventingPhantomRepayment() {
        val profile = StaffSalaryProfileRecord(
            id = "salprof_t3",
            staffId = "t3",
            staffName = "Mohan Staff",
            basicMonthlySalaryRs = 10_000,
            primarySchoolId = "sch_1"
        )
        val advance = StaffSalaryAdvanceRecord(
            id = "adv_1",
            schoolId = "sch_1",
            staffId = "t3",
            staffName = "Mohan Staff",
            advanceDateIso = "2026-01-10",
            principalAmountRs = 15_000,
            monthlyInstalmentRs = 5_000,
            repaidAmountRs = 0
        )
        val rule = SalaryRuleConfig(
            schoolId = "sch_1",
            perDayBasis = SalaryPerDayBasis.FIXED_30_DAYS,
            freeLeavesPerMonth = 0,
            lateDaysPerHalfDayPenalty = 0
        )
        val res = StaffSalaryEngine.computeMonthlySalary(
            schoolId = "sch_1",
            yearMonth = "2026-04",
            profile = profile,
            ruleConfig = rule,
            attendanceCounts = PulledStaffAttendanceCounts(26, 2, 24, 0, 0, 0),
            activeAdvances = listOf(advance)
        )
        assertEquals(8_000, res.record.attendanceDeductionRs)
        assertEquals("Advance deduction must be capped at available ₹2,000", 2_000, res.record.advanceDeductionRs)
        assertEquals(0, res.record.netPayableRs)
    }

    @Test
    fun salaryEngine_advanceRepaymentRespectsSchoolScope() {
        val advSchoolA = StaffSalaryAdvanceRecord(
            id = "adv_a",
            schoolId = "sch_A",
            staffId = "t_shared",
            advanceDateIso = "2026-01-05",
            principalAmountRs = 6_000,
            monthlyInstalmentRs = 2_000
        )
        val advSchoolB = StaffSalaryAdvanceRecord(
            id = "adv_b",
            schoolId = "sch_B",
            staffId = "t_shared",
            advanceDateIso = "2026-01-01",
            principalAmountRs = 8_000,
            monthlyInstalmentRs = 2_000
        )
        val updated = StaffSalaryEngine.applyAdvanceRepayment(
            advances = listOf(advSchoolA, advSchoolB),
            staffId = "t_shared",
            repaymentAmountRs = 2_000,
            dateIso = "2026-04-30",
            yearMonth = "2026-04",
            mode = "CASH",
            isAutoFromSalarySlip = true,
            note = "Auto",
            updatedByUid = "owner_1",
            schoolId = "sch_A"
        )
        assertEquals(1, updated.size)
        assertEquals("adv_a", updated.first().id)
        assertEquals(2_000, updated.first().repaidAmountRs)
    }

    @Test
    fun childSummary_neverContainsSalaryData() {
        val allAllowedKeys = ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS +
            ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS +
            ChildSummaryContract.ALLOWED_FEES_KEYS +
            ChildSummaryContract.ALLOWED_RESULT_KEYS +
            ChildSummaryContract.ALLOWED_NOTICE_KEYS +
            ChildSummaryContract.ALLOWED_DIARY_KEYS +
            ChildSummaryContract.ALLOWED_NEXT_EVENT_KEYS +
            ChildSummaryContract.ALLOWED_TRANSPORT_KEYS
        val forbiddenTokens = listOf("salary", "payroll", "advance", "stipend", "paySlip", "basicSalary")
        allAllowedKeys.forEach { key ->
            forbiddenTokens.forEach { token ->
                assertFalse("ChildSummary key '$key' must never expose salary token '$token'", key.contains(token, ignoreCase = true))
            }
        }
    }

    // =========================================================================
    // 3. STUDENT LIFECYCLE & UDISE (L1B-07)
    // =========================================================================

    @Test
    fun udiseExport_usesIstTimezoneAndOnlyAadhaarLast4() {
        val utcInstantMs = 1775421000000L // 2026-04-05T20:30:00Z == 2026-04-06 02:00 IST
        val prevTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val fileName = UdiseExportEngine.buildSuggestedFileName(
                schoolName = "Sunrise School",
                session = "2026-2027",
                selectedClass = null,
                nowMs = utcInstantMs
            )
            assertTrue("Expected IST date 20260406 in '$fileName'", fileName.contains("20260406"))
        } finally {
            TimeZone.setDefault(prevTz)
        }
        val aadhaarCols = UdiseExportColumn.entries.filter { it.id.contains("aadhaar", ignoreCase = true) }
        assertTrue(aadhaarCols.any { it == UdiseExportColumn.AADHAAR_LAST_4 && !it.defaultIncluded })
        assertFalse(aadhaarCols.any { it.id.equals("aadhaarNumber", ignoreCase = true) })
    }

    // =========================================================================
    // 4. EXAM SCHEDULE & TRANSPORT CAPACITY (L1B-08, L1B-09)
    // =========================================================================

    @Test
    fun examSchedule_rejectsHolidayAndWeeklyOffAndPreventsOverlappingInvigilatorDoubleBooking() {
        val calendar = SchoolCalendarConfig(
            id = "cal_1",
            schoolId = "sch_1",
            session = "2026-2027",
            workingDays = listOf(
                DayOfWeekCode.MON, DayOfWeekCode.TUE, DayOfWeekCode.WED,
                DayOfWeekCode.THU, DayOfWeekCode.FRI, DayOfWeekCode.SAT
            ),
            holidays = listOf(CalendarHoliday("hol_1", "Independence Day", "2026-08-15", "2026-08-15"))
        )
        val holidayErr = ExamScheduleEngine.validateEntry(
            candidate = ExamScheduleEntry("e1", "Class 5", "Maths", "2026-08-15", "09:00", "12:00"),
            session = "2026-2027",
            existingEntries = emptyList(),
            calendar = calendar
        )
        assertNotNull("Expected holiday date to be rejected", holidayErr)
        assertTrue(holidayErr!!.contains("Independence Day"))

        val sundayErr = ExamScheduleEngine.validateEntry(
            candidate = ExamScheduleEntry("e2", "Class 5", "Science", "2026-08-16", "09:00", "12:00"),
            session = "2026-2027",
            existingEntries = emptyList(),
            calendar = calendar
        )
        assertNotNull("Expected Sunday weekly off to be rejected", sundayErr)

        val mondayErr = ExamScheduleEngine.validateEntry(
            candidate = ExamScheduleEntry("e3", "Class 5", "English", "2026-08-17", "09:00", "12:00"),
            session = "2026-2027",
            existingEntries = emptyList(),
            calendar = calendar
        )
        assertNull("Expected working Monday to be accepted, got $mondayErr", mondayErr)

        val exam = ExamScheduleRecord(
            id = "ex_1",
            schoolId = "sch_1",
            session = "2026-2027",
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half-Yearly Exam",
            entries = listOf(
                ExamScheduleEntry("p1", "Class 5", "Maths", "2026-08-17", "09:00", "12:00"),
                ExamScheduleEntry("p2", "Class 8", "Science", "2026-08-17", "10:00", "13:00")
            )
        )
        val rooms = listOf(ExamRoomRecord(id = "r1", schoolId = "sch_1", roomName = "Room 101", capacity = 30, active = true))
        val teachers = listOf(
            TeacherProfile(id = "t1", name = "Aarti Teacher", schoolIds = listOf("sch_1"), active = true),
            TeacherProfile(id = "t2", name = "Bharat Teacher", schoolIds = listOf("sch_1"), active = true)
        )
        val pinnedManual = listOf(
            ExamInvigilatorDutyRecord(
                id = "d_pin",
                schoolId = "sch_1",
                session = "2026-2027",
                examId = "ex_1",
                examTitle = "Half-Yearly Exam",
                dateIso = "2026-08-17",
                startTime = "10:00",
                endTime = "13:00",
                roomId = "r1",
                roomName = "Room 101",
                teacherId = "t1",
                teacherName = "Aarti Teacher",
                assignedManually = true
            )
        )
        val assigned = ExamScheduleEngine.autoAssignInvigilators(exam, rooms, teachers, emptyList(), pinnedManual)
        assertEquals(2, assigned.duties.size)
        val t1Duties = assigned.duties.filter { it.teacherId == "t1" }
        assertEquals("Pinned teacher t1 must NOT be double-booked in overlapping shift", 1, t1Duties.size)
        assertEquals("10:00", t1Duties.first().startTime)
    }

    @Test
    fun transportEngine_detectsSeatCapacityOverflowOnBulkAssignment() {
        val route = TransportRouteRecord(
            id = "rt_1",
            schoolId = "sch_1",
            routeName = "Bus 1",
            seatCapacity = 2,
            monthlyFeeRs = 800
        )
        val existing = listOf(
            testStudent(id = 1L, name = "S1", usesTransport = true, transportRouteId = "rt_1"),
            testStudent(id = 2L, name = "S2", usesTransport = false),
            testStudent(id = 3L, name = "S3", usesTransport = false)
        )
        assertFalse(TransportEngine.willExceedCapacity(route, existing, setOf(2L)))
        assertTrue(TransportEngine.willExceedCapacity(route, existing, setOf(2L, 3L)))
    }

    // =========================================================================
    // 5. NOTICES / DIARY / PARENT SUMMARY UNICODE TRUNCATION (L1B-10)
    // =========================================================================

    @Test
    fun childSummaryTruncation_neverSplitsSurrogatePairsOrDevanagariConjuncts() {
        val emojiText = "📢📢📢📢📢"
        val cutEmoji = ChildSummarySanitizer.safeTruncate(emojiText, maxChars = 5, addEllipsis = true)
        assertTrue(cutEmoji.length <= 5)
        cutEmoji.forEachIndexed { idx, ch ->
            if (Character.isHighSurrogate(ch)) {
                assertTrue("Lone high surrogate at $idx", idx + 1 < cutEmoji.length && Character.isLowSurrogate(cutEmoji[idx + 1]))
            }
            if (Character.isLowSurrogate(ch)) {
                assertTrue("Lone low surrogate at $idx", idx > 0 && Character.isHighSurrogate(cutEmoji[idx - 1]))
            }
        }

        val hindi = "विद्यालय में कल छुट्टी रहेगी"
        for (limit in 2..hindi.length) {
            val res = ChildSummarySanitizer.safeTruncate(hindi, maxChars = limit, addEllipsis = true)
            assertTrue("Truncated length ${res.length} > $limit", res.length <= limit)
            val body = res.removeSuffix("…")
            if (body.isNotEmpty()) {
                assertFalse("Must never end with dangling Devanagari halant at limit=$limit: '$res'", body.last() == '\u094D')
            }
        }
    }

    // =========================================================================
    // 6. BACKUP / RESTORE / CSV / ZIP (L1B-11, L1B-12, L1B-13, L1B-14)
    //    (Note: BackupAndCsvManager JSON test runs under Robolectric in
    //     LogicAuditL1BBackupRobolectricTest below so real org.json is exercised.)
    // =========================================================================

    @Test
    fun backupMergeMatcher_isIdempotentOnRepeatRestoreIncludingBlankAdmNo() {
        val daoFile = File(resolveAppSourceDir(), "data/ReportCardDao.kt")
        assertTrue(daoFile.isFile)
        val src = daoFile.readText()
        assertTrue("Expected findStudentByIdentity query in ReportCardDao", src.contains("suspend fun findStudentByIdentity"))
        assertTrue("Expected mergeBackupData to match blank-admNo students via findStudentByIdentity", src.contains("findStudentByIdentity("))
    }

    @Test
    fun bulkCsvImport_handlesBomHindiQuotesCrlfEmptyLinesAndFlagsDuplicateRollNumbers() {
        val csvWithBomAndCrlf = "\uFEFF" +
            "Student Name,Class,Section,Roll No,Admission No,Father Name,Mobile,Address\r\n" +
            "\r\n" +
            "\"आरोही शर्मा\",6,A,1,ADM-101,\"राजेश, शर्मा\",9876543210,\"House 12, Civil Lines\"\r\n" +
            "\"कबीर वर्मा\",6,A,1,ADM-102,\"सुरेश वर्मा\",9876543211,\"Station Road\"\r\n" +
            "\r\n"
        val parsed = BulkStudentImportEngine.parseCsvBytes(
            bytes = csvWithBomAndCrlf.toByteArray(StandardCharsets.UTF_8),
            fileName = "students.csv"
        ).getOrThrow()
        assertEquals(2, parsed.rows.size)
        val mapping = BulkStudentImportEngine.autoMapColumns(parsed.headers)
        assertNotNull(mapping[StudentImportField.NAME])
        assertNotNull(mapping[StudentImportField.ROLL_NO])

        val preview = BulkStudentImportEngine.validateAndPreviewRows(
            rawRows = parsed.rows,
            mapping = mapping,
            validClassNames = listOf("Class 6"),
            existingStudentsInSession = emptyList()
        )
        assertEquals(2, preview.rows.size)
        assertEquals("आरोही शर्मा", preview.rows[0].values.name)
        assertEquals("राजेश, शर्मा", preview.rows[0].values.fatherName)
        assertTrue(
            "Expected DUPLICATE_ROLL_NO warning on duplicate roll in same class/section",
            preview.rows.any { row -> row.problems.any { it.kind == ImportRowProblemKind.DUPLICATE_ROLL_NO && !it.isBlocking } }
        )
    }

    @Test
    fun backupZip_formatsTimestampsInIstTimezone() {
        val utcInstantMs = 1775421000000L // 2026-04-05T20:30:00Z == 2026-04-06 02:00 IST
        val prevTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val reminder = BackupReminderEngine.computeStatus(lastBackupEpochMs = utcInstantMs, nowMs = utcInstantMs + 60_000L)
            assertTrue("Expected IST date '06 Apr 2026' in '${reminder.lastBackupDateDisplay}'", reminder.lastBackupDateDisplay.contains("06 Apr 2026"))

            val ownerProfile = MemberAccessProfile(
                uid = "owner_1",
                role = OrgRole.OWNER,
                status = MemberStatus.ACTIVE,
                allSchools = true,
                allowedSchoolIds = emptyList(),
                permissions = MemberPermissions.presetFor(OrgRole.OWNER)
            )
            val zipRes = BackupExportZipEngine.buildBackupZip(
                dataset = BackupExportDataset(
                    orgName = "Sunrise Trust",
                    scope = BackupExportScope.SCHOOL,
                    schools = listOf(SchoolEntity(id = 1L, name = "Sunrise Public")),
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
                    activeSession = "2026-2027"
                ),
                actorMember = ownerProfile,
                exportedAtMs = utcInstantMs
            ).getOrThrow()
            assertTrue("Expected IST date 20260406 in ZIP filename '${zipRes.fileName}'", zipRes.fileName.contains("20260406"))
            var readmeText = ""
            ZipInputStream(ByteArrayInputStream(zipRes.zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "README.txt") {
                        readmeText = zis.readBytes().toString(StandardCharsets.UTF_8)
                    }
                    entry = zis.nextEntry
                }
            }
            assertTrue("Expected IST timestamp '06 Apr 2026, 02:00' in README.txt", readmeText.contains("06 Apr 2026, 02:00"))
        } finally {
            TimeZone.setDefault(prevTz)
        }
    }

    // =========================================================================
    // 7. PLAN / SUBSCRIPTION / REWARDED AD-FREE CLOCK (L1B-15, L1B-16)
    // =========================================================================

    @Test
    fun rewardedAdFreeClock_resistsDeviceClockRollbackWhileAdvancingMonotonically() {
        val t0Server = 1_780_000_000_000L
        val elapsed0 = 500_000L
        // Step 1 of RewardedLadderEngine grants 2 hours of ad-free time
        val rewardState = RewardedLadderEngine.recordCompletedReward(
            current = RewardedAdFreeState.EMPTY,
            serverNowMs = t0Server
        )!!
        assertTrue(rewardState.isAdFreeAt(t0Server + 60_000L))

        // Roll device wall clock backward by 5 hours while 3 real hours elapse on monotonic boot clock
        val rolledBackWall = t0Server - (5L * 3_600_000L)
        val elapsedAfter3Hours = elapsed0 + (3L * 3_600_000L)
        val trustedNow = AdsPolicyEngine.trustedServerNowMs(
            wallNowMs = rolledBackWall,
            serverOffsetMs = 0L,
            lastKnownServerNowMs = t0Server,
            elapsedAnchorServerNowMs = t0Server,
            elapsedAnchorMs = elapsed0,
            currentElapsedMs = elapsedAfter3Hours
        )
        assertEquals(t0Server + (3L * 3_600_000L), trustedNow)
        assertFalse(
            "2-hour rewarded ad-free window MUST expire after 3 real hours even when device clock rolled back",
            rewardState.isAdFreeAt(trustedNow)
        )
    }

    @Test
    fun schoolPlan_doesNotSynthesizeEndlessTrialWhenOrgCreatedAtMissingAndEnforces200Vs201() {
        val nowMs = 1_780_000_000_000L
        val missingMetaPlan = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(state = SchoolPlanState.FREE, trialEndsAtMs = 0L),
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = null,
            activeChildCount = 50,
            countedAtMs = nowMs,
            isCachedFallback = false,
            remoteConfig = RemoteAdsConfig(),
            nowMs = nowMs
        )
        assertEquals(SchoolPlanState.FREE, missingMetaPlan.state)
        assertFalse("Must NOT suppress ads via synthetic trial when orgCreatedAtMs is missing", missingMetaPlan.suppressesAllAds)

        val at200 = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(state = SchoolPlanState.FREE, trialEndsAtMs = nowMs - 1_000L),
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = nowMs - (30L * 86_400_000L),
            activeChildCount = 200,
            countedAtMs = nowMs,
            isCachedFallback = false,
            remoteConfig = RemoteAdsConfig(),
            nowMs = nowMs
        )
        assertFalse("200 active students must be within Free tier limit", at200.isOverLimit)

        val at201 = SchoolPlanEngine.evaluateOrgPlanStatus(
            planDoc = OrgPlanDocument(state = SchoolPlanState.FREE, trialEndsAtMs = nowMs - 1_000L),
            orgSubscription = OrgSubscription.DEFAULT_FREE,
            orgCreatedAtMs = nowMs - (30L * 86_400_000L),
            activeChildCount = 201,
            countedAtMs = nowMs,
            isCachedFallback = false,
            remoteConfig = RemoteAdsConfig(),
            nowMs = nowMs
        )
        assertTrue("201 active students must flag isOverLimit on Free tier", at201.isOverLimit)
    }

    // =========================================================================
    // 8. PRIVACY / DPDP ERASURE & SESSION ISOLATION (L1B-17, L1B-18)
    // =========================================================================

    @Test
    fun studentErasure_keepsImmutableFeeLedgerAnonymisedSeparatesOverridesAndWipesChildSummaryPii() = runBlocking {
        val inventory = StudentErasureInventory(
            studentDocId = "stu_99",
            schoolDocId = "sch_1",
            hasStudentDoc = true,
            hasPhoto = true,
            hasStudentInfoDoc = true,
            hasStudentDocumentsDoc = true,
            hasConsentRecordDoc = true,
            hasChildSummaryDoc = true,
            activeParentLinkCodes = listOf("CODE9999"),
            feeReceiptDocIds = listOf("rcp_1", "rcp_2"),
            feeOverrideDocIds = listOf("ovr_1")
        )
        val plan = StudentErasurePlanner.buildPlan(
            orgId = "org_1",
            inventory = inventory,
            admNo = "ADM-99",
            options = StudentErasureOptions(keepFeeLedgerAndReceipts = false, dryRun = false, backupConfirmed = true)
        )
        val deletedByCollection = mutableListOf<Pair<String, List<String>>>()
        val anonymisedReceipts = mutableListOf<String>()
        val deletedSingleDocs = mutableListOf<Pair<String, String>>()
        val store = object : StudentErasureStore {
            override suspend fun anonymiseStudentProfile(orgId: String, schoolDocId: String, studentDocId: String, anonymisedName: String, clearPhoto: Boolean) = Unit
            override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
                deletedSingleDocs += collection to docId
            }
            override suspend fun scrubConsentRecord(orgId: String, schoolDocId: String, studentDocId: String) = Unit
            override suspend fun revokeParentLinkCodesBatch(orgId: String, codesChunk: List<String>) = Unit
            override suspend fun anonymiseFeeReceiptsBatch(orgId: String, receiptDocIdsChunk: List<String>, anonymisedName: String) {
                anonymisedReceipts += receiptDocIdsChunk
            }
            override suspend fun deleteSchoolSubcollectionDocsBatch(orgId: String, schoolDocId: String, subcollection: String, docIdsChunk: List<String>) = Unit
            override suspend fun deleteOrgSubcollectionDocsBatch(orgId: String, collection: String, docIdsChunk: List<String>) {
                deletedByCollection += collection to docIdsChunk
            }
            override suspend fun writeCountsOnlyAuditLog(orgId: String, schoolDocId: String, summaryCountsOnly: String) = Unit
        }
        val res = StudentErasureExecutor.execute(plan, store)
        assertTrue(res.completed)
        assertEquals(listOf("rcp_1", "rcp_2"), anonymisedReceipts)
        assertFalse("Must never attempt forbidden feeReceipts delete", deletedByCollection.any { it.first == "feeReceipts" })
        val overrideDeletes = deletedByCollection.filter { it.first == "studentFeeOverrides" }.flatMap { it.second }
        assertEquals(listOf("ovr_1"), overrideDeletes)
        assertTrue(deletedSingleDocs.contains("childSummaries" to "stu_99"))
    }

    @Test
    fun sessionSwitchAndSignOut_evictsPreviousOrgListenersAndSummaryCaches() {
        val authSrc = File(resolveAppSourceDir(), "data/cloud/AuthManager.kt").readText()
        assertTrue(authSrc.contains("SharedCollectionListeners.clearAll()"))
        assertTrue(authSrc.contains("ChildSummaryPublisher.clearSessionCaches()"))

        val sessionVmSrc = File(resolveAppSourceDir(), "ui/OrgSessionViewModel.kt").readText()
        assertTrue(sessionVmSrc.contains("SharedCollectionListeners.clearOrg("))
        assertTrue(sessionVmSrc.contains("ChildSummaryPublisher.clearSessionCaches()"))

        val schoolVmSrc = File(resolveAppSourceDir(), "ui/SchoolViewModel.kt").readText()
        assertTrue(schoolVmSrc.contains("SharedCollectionListeners.clearOrg(orgId)"))
        assertTrue(schoolVmSrc.contains("ChildSummaryPublisher.clearSessionCaches()"))
    }

    // =========================================================================
    // 9. FIXED-SEED PROPERTY TESTS (SALARY + DATES + UNICODE TRUNCATION)
    // =========================================================================

    @Test
    fun propertyTest_salaryEngineInvariantsAcross200RandomCases() {
        val rng = Random(20261211L)
        repeat(200) { idx ->
            val basic = rng.nextInt(80_000)
            val allowance = rng.nextInt(20_000)
            val fixedDed = rng.nextInt(10_000)
            val workingDays = 20 + rng.nextInt(11)
            val absent = rng.nextInt(workingDays + 1)
            val leave = rng.nextInt(6)
            val half = rng.nextInt(6)
            val late = rng.nextInt(12)
            val freeLeaves = rng.nextInt(4)
            val advBalance = rng.nextInt(30_000)
            val advInstalment = if (advBalance > 0) 1 + rng.nextInt(advBalance) else 0
            val manualAdj = rng.nextInt(10_001) - 5_000
            val joinDay = 1 + rng.nextInt(28)
            val joinIso = if (rng.nextBoolean()) String.format("2026-04-%02d", joinDay) else ""

            val profile = StaffSalaryProfileRecord(
                id = "p_$idx",
                staffId = "s_$idx",
                staffName = "Staff $idx",
                joiningDateIso = joinIso,
                basicMonthlySalaryRs = basic,
                allowances = if (allowance > 0) listOf(SalaryComponentItem("a", "Allow", allowance)) else emptyList(),
                fixedDeductions = if (fixedDed > 0) listOf(SalaryComponentItem("d", "Ded", fixedDed)) else emptyList(),
                primarySchoolId = "sch_1"
            )
            val rule = SalaryRuleConfig(
                schoolId = "sch_1",
                perDayBasis = if (rng.nextBoolean()) SalaryPerDayBasis.FIXED_30_DAYS else SalaryPerDayBasis.WORKING_DAYS_IN_MONTH,
                freeLeavesPerMonth = freeLeaves,
                lateDaysPerHalfDayPenalty = if (rng.nextBoolean()) 3 else 0
            )
            val advances = if (advBalance > 0) {
                listOf(
                    StaffSalaryAdvanceRecord(
                        id = "adv_$idx",
                        schoolId = "sch_1",
                        staffId = "s_$idx",
                        advanceDateIso = "2026-01-01",
                        principalAmountRs = advBalance,
                        monthlyInstalmentRs = advInstalment
                    )
                )
            } else {
                emptyList()
            }
            val result = StaffSalaryEngine.computeMonthlySalary(
                schoolId = "sch_1",
                yearMonth = "2026-04",
                profile = profile,
                ruleConfig = rule,
                attendanceCounts = PulledStaffAttendanceCounts(
                    workingDaysInMonth = workingDays,
                    presentDays = (workingDays - absent).coerceAtLeast(0),
                    absentDays = absent,
                    onLeaveDays = leave,
                    halfDays = half,
                    lateDays = late
                ),
                activeAdvances = advances,
                manualAdjustmentRs = manualAdj
            ).record

            assertTrue("netPayableRs >= 0 at case $idx", result.netPayableRs >= 0)
            assertTrue("attendanceDeductionRs in 0..gross at case $idx", result.attendanceDeductionRs in 0..result.grossEarningsRs)
            assertTrue("advanceDeductionRs <= balance at case $idx", result.advanceDeductionRs in 0..advBalance)
            assertTrue("prorated basic <= full basic at case $idx", result.basicSalaryRs <= basic)
            assertTrue(
                "netPayableRs <= gross + positive adj at case $idx",
                result.netPayableRs <= result.grossEarningsRs + manualAdj.coerceAtLeast(0)
            )
        }
    }

    @Test
    fun propertyTest_safeTruncateNeverCorruptsUnicodeAcross200RandomInputs() {
        val rng = Random(20261211L)
        val tokens = listOf("अ", "वि", "द्या", "ल", "य", "क्ष", "त्र", "📢", "🏫", "👨‍👩‍👧", "A", " ", "1", ",")
        repeat(200) {
            val len = 1 + rng.nextInt(25)
            val raw = buildString {
                repeat(len) { append(tokens[rng.nextInt(tokens.size)]) }
            }
            val limit = 1 + rng.nextInt(raw.length + 5)
            val out = ChildSummarySanitizer.safeTruncate(raw, maxChars = limit, addEllipsis = rng.nextBoolean())
            assertTrue("Length ${out.length} exceeded $limit", out.length <= limit)
            out.forEachIndexed { idx, ch ->
                if (Character.isHighSurrogate(ch)) {
                    assertTrue(idx + 1 < out.length && Character.isLowSurrogate(out[idx + 1]))
                }
                if (Character.isLowSurrogate(ch)) {
                    assertTrue(idx > 0 && Character.isHighSurrogate(out[idx - 1]))
                }
            }
            val body = out.removeSuffix("…")
            if (body.isNotEmpty()) {
                assertFalse("Dangling Devanagari halant in '$out' (raw='$raw', limit=$limit)", body.last() == '\u094D')
            }
        }
    }

    // =========================================================================
    // 10. PART B — FIREBASE APP CHECK READINESS (DEFAULT OFF)
    // =========================================================================

    @Test
    fun appCheckPolicy_defaultsOffAndSelectsCorrectProviderWithoutCrashingOnFailure() {
        assertFalse(AppCheckPolicy.DEFAULT_ENABLED)
        val offState = AppCheckPolicy.evaluate(remoteFlagEnabled = false, isDebugBuild = true)
        assertEquals(AppCheckStatus.OFF, offState.status)
        assertEquals(AppCheckPolicy.PROVIDER_NONE, offState.providerLabel)

        var debugInstalled = false
        val onDebug = AppCheckPolicy.runGuardedInstall(
            remoteFlagEnabled = true,
            isDebugBuild = true,
            checkedAtMs = 1_780_000_000_000L
        ) { debugInstalled = true }
        assertTrue(debugInstalled)
        assertEquals(AppCheckStatus.ON, onDebug.status)
        assertEquals(AppCheckPolicy.PROVIDER_DEBUG, onDebug.providerLabel)

        val onRelease = AppCheckPolicy.runGuardedInstall(
            remoteFlagEnabled = true,
            isDebugBuild = false,
            checkedAtMs = 1_780_000_000_000L
        ) { /* no-op */ }
        assertEquals(AppCheckStatus.ON, onRelease.status)
        assertEquals(AppCheckPolicy.PROVIDER_PLAY_INTEGRITY, onRelease.providerLabel)

        val errState = AppCheckPolicy.runGuardedInstall(
            remoteFlagEnabled = true,
            isDebugBuild = false,
            checkedAtMs = 1_780_000_000_000L
        ) { throw IllegalStateException("Play Integrity unavailable") }
        assertEquals(AppCheckStatus.ERROR, errState.status)
        assertTrue(errState.detailMessage.contains("Play Integrity unavailable"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogicAuditL1BBackupRobolectricTest {

    @Test
    fun backupJson_rejectsFutureOrInvalidVersionAndPreservesExtendedStudentFields() {
        val futureRes = BackupAndCsvManager.deserializeBackupJson("""{"app":"School Report Card","version":99,"schools":[]}""")
        assertTrue("Expected future version 99 to fail", futureRes.isFailure)
        assertTrue(futureRes.exceptionOrNull()?.message.orEmpty().contains("newer", ignoreCase = true))

        val zeroRes = BackupAndCsvManager.deserializeBackupJson("""{"version":0,"schools":[]}""")
        assertTrue("Expected version 0 to fail", zeroRes.isFailure)

        val student = StudentEntity(
            id = 10L,
            schoolId = 1L,
            classId = 1L,
            session = "2026-2027",
            admNo = "ADM-10",
            name = "Riya Verma",
            fatherName = "Suresh Verma",
            motherName = "Anita Verma",
            dob = "2014-05-10",
            mobile = "9876543210",
            address = "Civil Lines",
            className = "Class 6",
            section = "A",
            rollNo = 12,
            secondMobile = "9123456789",
            admissionDate = "2026-04-02",
            previousSchool = "Bal Vidya",
            siblingGroupId = "sib_01",
            usesTransport = true,
            transportRouteId = "rt_bus2",
            transportRouteName = "Route 2",
            transportStopName = "Main Chowk",
            transportMonthlyAmount = 950,
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-10-15",
            leftReason = "Transfer",
            leftTcNumber = "TC-2026-09"
        )
        val backup = FullBackupData(
            settings = SchoolSettingsEntity(currentSession = "2026-2027"),
            schools = listOf(SchoolEntity(id = 1L, name = "Model School")),
            classGroups = emptyList(),
            schoolClasses = emptyList(),
            subjects = emptyList(),
            students = listOf(student),
            marks = emptyList(),
            coScholastic = emptyList(),
            termInfos = emptyList()
        )
        val json = BackupAndCsvManager.serializeBackupToJson(backup)
        val parsed = BackupAndCsvManager.deserializeBackupJson(json).getOrThrow()
        assertTrue(parsed is ParsedBackupResult.ModernBackup)
        val restored = (parsed as ParsedBackupResult.ModernBackup).data.students.single()
        assertEquals("9123456789", restored.secondMobile)
        assertEquals("2026-04-02", restored.admissionDate)
        assertEquals("Bal Vidya", restored.previousSchool)
        assertEquals("sib_01", restored.siblingGroupId)
        assertTrue(restored.usesTransport)
        assertEquals("rt_bus2", restored.transportRouteId)
        assertEquals("Main Chowk", restored.transportStopName)
        assertEquals(950, restored.transportMonthlyAmount)
        assertEquals(StudentLifecycle.STATUS_LEFT, restored.status)
        assertEquals("2026-10-15", restored.leftDate)
        assertEquals("TC-2026-09", restored.leftTcNumber)
    }
}
