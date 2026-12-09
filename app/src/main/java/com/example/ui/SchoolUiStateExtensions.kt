package com.example.ui

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.StableDocId
import com.example.domain.AppModule
import com.example.domain.StudentLifecycle
import com.example.domain.AssignmentWarning
import com.example.domain.BackupReminderEngine
import com.example.domain.BackupReminderStatus
import com.example.domain.BirthdaySummaryBundle
import com.example.domain.ClassReportReadinessResult
import com.example.domain.DiaryMissingClassSection
import com.example.domain.EffectiveTermAttendance
import com.example.domain.EnquirySettingsConfig
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamType
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeePolicyConfig
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.LeaveStatus
import com.example.domain.LowAttendanceStudentRow
import com.example.domain.NameAliasSet
import com.example.domain.OrgAccessEvaluator
import com.example.domain.PendingMarksEngine
import com.example.domain.PendingMarksExamSummary
import com.example.domain.PendingMarksItem
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.TeacherSetupValidator
import com.example.domain.TodayGateSummary
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.ReportReadinessEngine
import com.example.domain.ReportType
import com.example.domain.SalaryRuleConfig
import com.example.domain.SchoolAcademicBundleForPending
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SectionDailyAttendanceStatus
import com.example.domain.StockEngine
import com.example.domain.StockItemSummary
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentRangeAttendanceSummaryRow
import com.example.domain.StudentTermAttendanceComputation
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherAttendanceEngine
import com.example.domain.TeacherAttendanceRecord
import com.example.domain.TeacherDailyAttendanceRow
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherMonthlyAttendanceSummaryRow
import com.example.domain.TeacherMyDayEngine
import com.example.domain.TeacherMyDaySummary
import com.example.domain.TeacherProfile
import com.example.domain.TeacherWorkloadReportRow
import com.example.domain.TeacherWorkloadSummary
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.domain.TimetableHardConflict
import com.example.domain.TimetableUndoSnapshot
import com.example.domain.TransportSettingsConfig
import com.example.domain.WorkloadReportEngine

fun SchoolUiState.todayGateSummaryForActiveSchool(
    todayIso: String = LeaveSubDateUtils.todayIso(),
    schoolDocId: String = activeSchoolDocId
): TodayGateSummary = RemarksPtmAndGateEngine.buildTodayGateSummary(
    schoolId = schoolDocId,
    todayIso = todayIso,
    visitorEntries = visitorEntries,
    gatePasses = gatePasses
)

fun SchoolUiState.aliasSetForSchool(schoolDocId: String = activeSchoolDocId): NameAliasSet =
    schoolRecordsByDocId[schoolDocId]?.let { rec ->
        NameAliasSet.fromRecords(
            records = rec.renameAliases,
            currentClassNames = rec.classes.map { it.name },
            currentSubjectNames = rec.classGroups.flatMap { it.subjects }
        )
    } ?: NameAliasSet.EMPTY

val SchoolUiState.allAliasSetsBySchoolId: Map<String, NameAliasSet>
    get() = schoolRecordsByDocId.mapValues { (_, rec) ->
        NameAliasSet.fromRecords(
            records = rec.renameAliases,
            currentClassNames = rec.classes.map { it.name },
            currentSubjectNames = rec.classGroups.flatMap { it.subjects }
        )
    }

fun SchoolUiState.diaryNotWrittenTodayForActiveSchool(
    todayIso: String = LeaveSubDateUtils.todayIso(),
    schoolDocId: String = activeSchoolDocId
): List<DiaryMissingClassSection> {
    val schLongId = schoolRecordsByDocId[schoolDocId]?.stableId ?: activeSchool.id
    val clsOrder = classesForSchool(schLongId).map { it.name }
    val activeStu = allStudents.filter {
        it.schoolId == schLongId && it.session == filter.session && !StudentLifecycle.isArchived(it)
    }
    return DiaryAndBirthdayEngine.computeDiaryNotWrittenToday(
        schoolId = schoolDocId,
        session = filter.session,
        todayIso = todayIso,
        activeStudents = activeStu,
        configuredClasses = clsOrder,
        classAssignments = classAssignments,
        teachers = effectivePhase12Teachers,
        allDiaryEntries = classDiaryEntries,
        classOrder = clsOrder,
        aliasSet = aliasSetForSchool(schoolDocId)
    )
}

fun SchoolUiState.birthdaySummaryForActiveSchool(
    todayIso: String = LeaveSubDateUtils.todayIso(),
    schoolDocId: String = activeSchoolDocId
): BirthdaySummaryBundle {
    val schLongId = schoolRecordsByDocId[schoolDocId]?.stableId ?: activeSchool.id
    val schName = schoolRecordsByDocId[schoolDocId]?.name ?: activeSchool.name
    val clsOrder = classesForSchool(schLongId).map { it.name }
    val activeStu = allStudents.filter {
        it.schoolId == schLongId && it.session == filter.session && !StudentLifecycle.isArchived(it)
    }
    val allTeachersForSchool = effectivePhase12Teachers.filter {
        it.schoolIds.isEmpty() || schoolDocId in it.schoolIds
    }
    return DiaryAndBirthdayEngine.computeBirthdaySummary(
        schoolId = schoolDocId,
        session = filter.session,
        todayIso = todayIso,
        students = activeStu,
        teachers = allTeachersForSchool,
        config = birthdayConfigForSchool(schoolDocId),
        wishes = birthdayWishes.filter { it.schoolId == schoolDocId },
        member = if (activeOrg == null) null else accessProfile,
        teacherScope = effectiveOwnTeacherScope,
        classOrder = clsOrder,
        windowDays = 7,
        schoolName = schName,
        useHindiTemplate = phase10HindiLabels,
        aliasSet = aliasSetForSchool(schoolDocId)
    )
}

fun SchoolUiState.allowedSchoolsForResultAnalysis(): List<SchoolEntity> =
    activeSchools.filter { sch ->
        val docId = schoolDocIdByLongId[sch.id].orEmpty()
        activeOrg == null || (docId.isNotBlank() && OrgAccessEvaluator.canAccessSchool(accessProfile, docId))
    }

val SchoolUiState.backupReminderStatus: BackupReminderStatus
    get() = BackupReminderEngine.computeStatus(settings.lastBackupEpochMs)

val SchoolUiState.effectivePhase14FeeStructures: List<FeeStructureConfig>
    get() = (feeStructures + phase11FeeStructures + phase14FeeStructures).distinctBy { it.id }

val SchoolUiState.effectivePhase14FeeOverrides: List<StudentFeeOverride>
    get() = (studentFeeOverrides + phase11FeeOverrides + phase14FeeOverrides).distinctBy { it.id }

val SchoolUiState.effectivePhase14FeeReceipts: List<FeeReceiptRecord>
    get() = (feeReceipts + cashBookFeeReceipts + phase11FeeReceipts + phase14FeeReceipts).distinctBy { it.id }

val SchoolUiState.effectivePhase14SchoolCalendars: List<SchoolCalendarConfig>
    get() = (schoolCalendars + phase14SchoolCalendars).distinctBy { it.id }

val SchoolUiState.effectiveCashBookFeeReceipts: List<FeeReceiptRecord>
    get() = (feeReceipts + cashBookFeeReceipts).distinctBy { it.id }

val SchoolUiState.effectivePhase11FeeStructures: List<FeeStructureConfig>
    get() = (feeStructures + phase11FeeStructures).distinctBy { it.id }

val SchoolUiState.effectivePhase11FeeReceipts: List<FeeReceiptRecord>
    get() = (feeReceipts + cashBookFeeReceipts + phase11FeeReceipts).distinctBy { it.id }

val SchoolUiState.effectivePhase11FeeOverrides: List<StudentFeeOverride>
    get() = (studentFeeOverrides + phase11FeeOverrides).distinctBy { it.id }

val SchoolUiState.effectivePhase11Teachers: List<TeacherProfile>
    get() = (teachers + phase11Teachers).distinctBy { it.id }

val SchoolUiState.effectivePhase11TeacherLeaves: List<TeacherLeaveRecord>
    get() = (teacherLeaves + phase11TeacherLeaves).distinctBy { it.id }

val SchoolUiState.effectivePhase12Teachers: List<TeacherProfile>
    get() = (teachers + phase11Teachers + phase12Teachers).distinctBy { it.id }

val SchoolUiState.effectivePhase12TeacherAttendance: List<TeacherAttendanceRecord>
    get() = (teacherAttendanceRecords + phase12TeacherAttendance).distinctBy { it.id }

val SchoolUiState.effectivePhase12TeacherLeaves: List<TeacherLeaveRecord>
    get() = (teacherLeaves + phase11TeacherLeaves + phase12TeacherLeaves).distinctBy { it.id }

fun SchoolUiState.salaryRuleConfigForSchool(schoolDocId: String = activeSchoolDocId): SalaryRuleConfig =
    salaryRuleConfigs.firstOrNull { it.schoolId == schoolDocId }
        ?: SalaryRuleConfig(
            id = SalaryRuleConfig.defaultdocId(schoolDocId),
            schoolId = schoolDocId
        )

fun SchoolUiState.isSalaryMonthLocked(schoolDocId: String = activeSchoolDocId, yearMonth: String): Boolean =
    salaryMonthLocks.firstOrNull { it.schoolId == schoolDocId && it.yearMonth == yearMonth }?.locked == true

val SchoolUiState.ownExamDuties: List<ExamInvigilatorDutyRecord>
    get() {
        val myUid = currentMember?.uid.orEmpty()
        val myTeacherId = ownLinkedTeacher?.id.orEmpty()
        if (myUid.isBlank() && myTeacherId.isBlank()) return emptyList()
        return examDuties
            .filter { d ->
                (myUid.isNotBlank() && d.teacherUid == myUid) ||
                    (myTeacherId.isNotBlank() && d.teacherId == myTeacherId)
            }
            .sortedWith(compareBy({ it.dateIso }, { it.startTime }, { it.roomName }))
    }

fun SchoolUiState.feeStructureForCampusOps(
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): FeeStructureConfig {
    val saved = effectivePhase11FeeStructures.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    }
    return saved ?: feeStructureForSchool(schoolDocId, session)
}

fun SchoolUiState.stockSummariesForSchool(
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): List<StockItemSummary> {
    val structure = feeStructureForCampusOps(schoolDocId, session)
    return StockEngine.computeStockSummary(
        schoolId = schoolDocId,
        session = session,
        catalogue = structure.optionalCatalogue,
        transactions = stockTransactions,
        feeReceipts = effectivePhase11FeeReceipts
    )
}

fun SchoolUiState.transportSettingsForSchool(schoolDocId: String = activeSchoolDocId): TransportSettingsConfig =
    transportSettingsList.firstOrNull { it.schoolId == schoolDocId }
        ?: TransportSettingsConfig.buildDefault(schoolDocId)

fun SchoolUiState.enquirySettingsForSchool(schoolDocId: String = activeSchoolDocId): EnquirySettingsConfig =
    enquirySettingsList.firstOrNull { it.schoolId == schoolDocId }
        ?: EnquirySettingsConfig.buildDefault(schoolDocId)

fun SchoolUiState.feeStructureForSchool(
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): FeeStructureConfig {
    val saved = feeStructures.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    }
    if (saved != null) return saved
    val schLongId = schoolRecordsByDocId[schoolDocId]?.stableId ?: activeSchool.id
    val clsNames = classesForSchool(schLongId).map { it.name }
    return FeeStructureConfig.buildDefault(schoolDocId, session, clsNames)
}

fun SchoolUiState.feePolicyForSchool(schoolDocId: String = activeSchoolDocId): FeePolicyConfig =
    feePolicies.firstOrNull { it.schoolId == schoolDocId || it.id == FeePolicyConfig.docId(schoolDocId) }
        ?: FeePolicyConfig.defaultOff(schoolDocId)

fun SchoolUiState.canEditFeePolicyForSchool(schoolDocId: String = activeSchoolDocId): Boolean {
    if (activeOrg == null) return true
    if (isOwner) return true
    val docId = schoolDocId.ifBlank { activeSchoolDocId }
    return FeeAccessEvaluator.canEditFees(accessProfile, docId) ||
        (OrgAccessEvaluator.canEditModule(accessProfile, AppModule.SETTINGS) &&
            OrgAccessEvaluator.canAccessSchool(accessProfile, docId))
}

val SchoolUiState.canEditFeePolicy: Boolean
    get() = canEditFeePolicyForSchool(activeSchoolDocId)

fun SchoolUiState.feeOverrideForStudent(
    studentDocId: String,
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): StudentFeeOverride? = studentFeeOverrides.firstOrNull {
    it.schoolId == schoolDocId &&
        it.session.equals(session, ignoreCase = true) &&
        it.studentId == studentDocId
}

fun SchoolUiState.feeReceiptsForSchoolSession(
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): List<FeeReceiptRecord> = feeReceipts.filter {
    it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
}

fun SchoolUiState.computeStudentFeeAccount(student: StudentEntity): StudentFeeAccountSummary {
    val schDocId = schoolDocIdByLongId[student.schoolId] ?: activeSchoolDocId
    val stuDocId = studentDocIdFor(student.id)
    val struct = feeStructureForSchool(schDocId, student.session)
    val override = feeOverrideForStudent(stuDocId, schDocId, student.session)
    return FeeCollectionEngine.computeStudentFeeAccount(
        structure = struct,
        student = student,
        studentDocId = stuDocId,
        override = override,
        receiptsForStudent = feeReceipts,
        routes = transportRoutes,
        aliasSet = aliasSetForSchool(schDocId)
    )
}

val SchoolUiState.activeSchoolDocId: String
    get() = schoolDocIdByLongId[activeSchool.id].orEmpty()

val SchoolUiState.activeSchoolCloudRecord: CloudSchoolRecord?
    get() = schoolRecordsByDocId[activeSchoolDocId]

val SchoolUiState.activeSchoolPrintClassTeacherName: Boolean
    get() = activeSchoolCloudRecord?.printClassTeacherNameOnReports ?: false

val SchoolUiState.activeSchoolCheckReportReady: Boolean
    get() = activeSchoolCloudRecord?.checkReportCardsReadyBeforeBatch ?: false

val SchoolUiState.activeSchoolOpenExams: List<String>
    get() = activeSchoolCloudRecord?.openExamsForTeachers ?: TeacherWorkloadAccessEvaluator.ALL_EXAM_KEYS

val SchoolUiState.activeSchoolAutoFillAttendance: Boolean
    get() = activeSchoolCloudRecord?.autoFillReportAttendance ?: false

val SchoolUiState.activeSchoolClassTeacherDaysBack: Int
    get() = activeSchoolCloudRecord?.classTeacherAttendanceEditDaysBack
        ?: StudentAttendanceAccessEvaluator.DEFAULT_CLASS_TEACHER_DAYS_BACK

val SchoolUiState.canAccessStudentAttendance: Boolean
    get() = activeOrg == null || StudentAttendanceAccessEvaluator.canAccessStudentAttendanceModule(
        member = accessProfile,
        teacherScope = effectiveOwnTeacherScope
    )

fun SchoolUiState.canEditSchoolCalendar(schoolDocId: String): Boolean =
    activeOrg == null || StudentAttendanceAccessEvaluator.canEditSchoolCalendar(accessProfile, schoolDocId)

fun SchoolUiState.canViewSectionAttendance(schoolDocId: String, className: String, section: String): Boolean =
    activeOrg == null || StudentAttendanceAccessEvaluator.canViewSectionAttendance(
        member = accessProfile,
        teacherScope = effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section
    )

fun SchoolUiState.canEditSectionAttendance(schoolDocId: String, className: String, section: String): Boolean =
    activeOrg == null || StudentAttendanceAccessEvaluator.canEditSectionAttendance(
        member = accessProfile,
        teacherScope = effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section
    )

fun SchoolUiState.hasSavedCalendarForSchool(schoolDocId: String, session: String = filter.session): Boolean =
    schoolCalendars.any { it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true) }

fun SchoolUiState.calendarForSchool(schoolDocId: String, session: String = filter.session): SchoolCalendarConfig {
    val saved = schoolCalendars.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    }
    if (saved != null) return saved
    val ps = periodStructuresBySchool[schoolDocId] ?: timetableLayoutsBySchool[schoolDocId]
    return SchoolCalendarEngine.buildDefaultCalendar(schoolDocId, session, ps)
}

fun SchoolUiState.studentDocIdFor(studentId: Long): String = studentDocIdByLongId[studentId].orEmpty()

fun SchoolUiState.computeStudentTermAttendance(studentId: Long, termNo: Int): StudentTermAttendanceComputation {
    val student = allStudents.firstOrNull { it.id == studentId }
    val schDocId = student?.let { schoolDocIdByLongId[it.schoolId] } ?: activeSchoolDocId
    val ses = student?.session ?: filter.session
    val cal = calendarForSchool(schDocId, ses)
    val stuDocId = studentDocIdFor(studentId)
    if (stuDocId.isBlank() || schDocId.isBlank()) {
        val (s, e) = SchoolCalendarEngine.termDateRange(cal, termNo)
        val stats = SchoolCalendarEngine.countWorkingDaysInRange(cal, s, e)
        return StudentTermAttendanceComputation(
            termNo = termNo,
            rawDaysPresent = 0.0,
            roundedDaysPresent = 0,
            totalWorkingDays = stats.workingDays,
            markedDays = 0,
            presentCount = 0,
            lateCount = 0,
            halfDayCount = 0,
            leaveCount = 0,
            absentCount = 0
        )
    }
    return StudentAttendanceEngine.computeTermAttendance(
        studentDocId = stuDocId,
        schoolId = schDocId,
        session = ses,
        termNo = termNo,
        calendar = cal,
        sheets = studentAttendanceSheets
    )
}

fun SchoolUiState.effectiveTermAttendanceForStudent(studentId: Long, termNo: Int): EffectiveTermAttendance {
    val student = allStudents.firstOrNull { it.id == studentId }
    val schDocId = student?.let { schoolDocIdByLongId[it.schoolId] } ?: activeSchoolDocId
    val autoFillOn = schoolRecordsByDocId[schDocId]?.autoFillReportAttendance ?: false
    val stored = termInfoForStudent(studentId, termNo)
    val manualFlag = termInfoManualOverrideByStudentTerm[studentId to termNo]
    val daily = computeStudentTermAttendance(studentId, termNo)
    return StudentAttendanceEngine.resolveEffectiveTermAttendance(
        autoFillSwitchOn = autoFillOn,
        storedTermInfo = stored,
        storedManualFlag = manualFlag,
        dailyComputation = daily
    )
}

fun SchoolUiState.computeClassTeacherTodayCards(todayIso: String = LeaveSubDateUtils.todayIso()): List<SectionDailyAttendanceStatus> {
    val scope = effectiveOwnTeacherScope ?: return emptyList()
    return scope.classTeacherSections.mapNotNull { key ->
        val parts = key.split("|")
        if (parts.size != 3) return@mapNotNull null
        val (schDocId, rawCls, rawSec) = parts
        if (!OrgAccessEvaluator.canAccessSchool(accessProfile, schDocId)) return@mapNotNull null
        val aliases = aliasSetForSchool(schDocId)
        val cls = aliases.canonicalClassName(rawCls)
        val sec = aliases.canonicalSectionName(rawSec, cls)
        val schName = schoolRecordsByDocId[schDocId]?.name ?: activeSchool.name
        val schLongId = schoolRecordsByDocId[schDocId]?.stableId ?: activeSchool.id
        val secStudentsCount = allStudents.count {
            it.schoolId == schLongId &&
                it.session == filter.session &&
                !StudentLifecycle.isArchived(it) &&
                aliases.classesMatch(it.className, cls) &&
                aliases.sectionsMatch(it.section, sec, cls)
        }
        val sheet = studentAttendanceSheets.firstOrNull {
            it.schoolId == schDocId &&
                it.session.equals(filter.session, ignoreCase = true) &&
                aliases.classesMatch(it.className, cls) &&
                aliases.sectionsMatch(it.section, sec, cls) &&
                it.date == todayIso
        }
        SectionDailyAttendanceStatus(
            schoolDocId = schDocId,
            schoolName = schName,
            className = cls,
            section = sec,
            date = todayIso,
            taken = sheet != null,
            totalStudents = sheet?.totalStudents?.takeIf { it > 0 } ?: secStudentsCount,
            presentEquivalent = (sheet?.presentCount ?: 0) + (sheet?.lateCount ?: 0),
            halfDayCount = sheet?.halfDayCount ?: 0,
            absentCount = sheet?.absentCount ?: 0,
            leaveCount = sheet?.leaveCount ?: 0,
            updatedByName = sheet?.updatedByName.orEmpty()
        )
    }
}

fun SchoolUiState.computeSectionRangeSummary(
    schoolDocId: String,
    className: String,
    section: String,
    startDate: String,
    endDate: String
): List<StudentRangeAttendanceSummaryRow> {
    val schLongId = schoolRecordsByDocId[schoolDocId]?.stableId ?: activeSchool.id
    val aliases = aliasSetForSchool(schoolDocId)
    val cal = calendarForSchool(schoolDocId, filter.session)
    val students = allStudents
        .filter {
            it.schoolId == schLongId &&
                it.session == filter.session &&
                !StudentLifecycle.isArchived(it) &&
                aliases.classesMatch(it.className, className) &&
                aliases.sectionsMatch(it.section, section, className)
        }
        .mapNotNull { st ->
            val docId = studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
    return StudentAttendanceEngine.buildSectionRangeSummary(
        students = students,
        schoolId = schoolDocId,
        session = filter.session,
        calendar = cal,
        sheets = studentAttendanceSheets,
        startDate = startDate,
        endDate = endDate
    )
}

fun SchoolUiState.computeLowAttendanceRows(
    schoolDocIdFilter: String?,
    classNameFilter: String?,
    sectionFilter: String?,
    startDate: String,
    endDate: String,
    thresholdPercent: Int
): List<LowAttendanceStudentRow> {
    val targetSchoolDocId = schoolDocIdFilter ?: activeSchoolDocId
    val schName = schoolRecordsByDocId[targetSchoolDocId]?.name ?: activeSchool.name
    val schLongId = schoolRecordsByDocId[targetSchoolDocId]?.stableId ?: activeSchool.id
    val students = allStudents
        .filter { it.schoolId == schLongId && it.session == filter.session && !StudentLifecycle.isArchived(it) }
        .mapNotNull { st ->
            val docId = studentDocIdFor(st.id)
            if (docId.isBlank()) null else Triple(targetSchoolDocId, schName, docId to st)
        }
    val calMap = mapOf(targetSchoolDocId to calendarForSchool(targetSchoolDocId, filter.session))
    return StudentAttendanceEngine.buildLowAttendanceList(
        students = students,
        session = filter.session,
        calendarsBySchool = calMap,
        sheets = studentAttendanceSheets,
        startDate = startDate,
        endDate = endDate,
        thresholdPercent = thresholdPercent,
        schoolIdFilter = targetSchoolDocId,
        classNameFilter = classNameFilter,
        sectionFilter = sectionFilter,
        aliasSet = aliasSetForSchool(targetSchoolDocId)
    )
}

val SchoolUiState.isTeacherRestricted: Boolean
    get() = activeOrg != null && TeacherWorkloadAccessEvaluator.isTeacherRestricted(accessProfile)

val SchoolUiState.effectiveOwnTeacherScope: TeacherAccessScope?
    get() {
        if (ownTeacherScope != null) return ownTeacherScope
        val uid = currentMember?.uid.orEmpty()
        if (uid.isBlank() || teachers.isEmpty()) return null
        return TeacherWorkloadAccessEvaluator.buildTeacherScopes(teachers, classAssignments)[uid]
    }

val SchoolUiState.pendingLeaveRequestCount: Int
    get() = teacherLeaves.count { it.status == LeaveStatus.PENDING }

fun SchoolUiState.latestUndoSnapshotForSchool(schoolDocId: String): TimetableUndoSnapshot? =
    undoSnapshots.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(filter.session, ignoreCase = true)
    }

fun SchoolUiState.resolveOwnLinkedTeacher(): TeacherProfile? {
    val uid = currentMember?.uid.orEmpty()
    if (uid.isBlank()) return ownLinkedTeacher
    return teachers.firstOrNull { it.linkedMemberUid == uid } ?: ownLinkedTeacher
}

fun SchoolUiState.classTeacherNameForSection(schoolDocId: String, className: String, section: String): String {
    val aliases = aliasSetForSchool(schoolDocId)
    val normSec = section.trim().uppercase().ifBlank { "A" }
    val assignment = classAssignments.firstOrNull {
        it.schoolId == schoolDocId &&
            aliases.classesMatch(it.className, className) &&
            aliases.sectionsMatch(it.section, normSec, className)
    }
    val fromPhase4 = assignment?.classTeacherId?.takeIf { it.isNotBlank() }?.let { ctId ->
        teachers.firstOrNull { it.id == ctId }?.name?.trim()
    }
    if (!fromPhase4.isNullOrBlank()) return fromPhase4
    val map = schoolRecordsByDocId[schoolDocId]?.classTeacherNamesBySection.orEmpty()
    return map["${className.trim()}|$normSec"]
        ?: map.entries.firstOrNull { (k, _) ->
            val p = k.split("|")
            p.size == 2 && aliases.classesMatch(p[0], className) && aliases.sectionsMatch(p[1], normSec, className)
        }?.value
        ?: ""
}

fun SchoolUiState.classTeacherIdForSection(schoolDocId: String, className: String, section: String): String {
    val aliases = aliasSetForSchool(schoolDocId)
    val normSec = section.trim().uppercase().ifBlank { "A" }
    val assignment = classAssignments.firstOrNull {
        it.schoolId == schoolDocId &&
            aliases.classesMatch(it.className, className) &&
            aliases.sectionsMatch(it.section, normSec, className)
    }
    return assignment?.classTeacherId?.trim().orEmpty()
}

fun SchoolUiState.isExamOpenForCurrentSchool(exam: ExamType): Boolean {
    if (!isTeacherRestricted) return true
    return TeacherWorkloadAccessEvaluator.isExamOpenForTeacher(exam, activeSchoolOpenExams)
}

fun SchoolUiState.allowedClassesForMarks(): List<String> = TeacherWorkloadAccessEvaluator.allowedClassesForMarks(
    member = accessProfile,
    teacherScope = effectiveOwnTeacherScope,
    schoolDocId = activeSchoolDocId,
    allSchoolClasses = activeSchoolClassNames,
    aliasSet = aliasSetForSchool(activeSchoolDocId)
)

fun SchoolUiState.allowedSectionsForMarks(className: String): List<String> = TeacherWorkloadAccessEvaluator.allowedSectionsForMarks(
    member = accessProfile,
    teacherScope = effectiveOwnTeacherScope,
    schoolDocId = activeSchoolDocId,
    className = className,
    allSections = availableSections,
    aliasSet = aliasSetForSchool(activeSchoolDocId)
)

fun SchoolUiState.allowedSubjectsForMarks(className: String, section: String): List<String> = TeacherWorkloadAccessEvaluator.allowedSubjectsForMarks(
    member = accessProfile,
    teacherScope = effectiveOwnTeacherScope,
    schoolDocId = activeSchoolDocId,
    className = className,
    section = section,
    allSubjects = subjectsForClass(className),
    aliasSet = aliasSetForSchool(activeSchoolDocId)
)

fun SchoolUiState.canEditCoScholasticFor(student: StudentEntity): Boolean {
    if (activeOrg == null) return true
    val schDocId = schoolDocIdByLongId[student.schoolId].orEmpty()
    return TeacherWorkloadAccessEvaluator.canEditCoScholasticOrTermInfo(
        member = accessProfile,
        teacherScope = effectiveOwnTeacherScope,
        schoolDocId = schDocId,
        className = student.className,
        section = student.section,
        aliasSet = aliasSetForSchool(schDocId)
    )
}

fun SchoolUiState.canEditCoScholasticForSection(className: String, section: String): Boolean {
    if (activeOrg == null) return true
    return TeacherWorkloadAccessEvaluator.canEditCoScholasticOrTermInfo(
        member = accessProfile,
        teacherScope = effectiveOwnTeacherScope,
        schoolDocId = activeSchoolDocId,
        className = className,
        section = section,
        aliasSet = aliasSetForSchool(activeSchoolDocId)
    )
}

private fun SchoolUiState.effectivePendingBundles(): List<SchoolAcademicBundleForPending> {
    if (multiSchoolPendingBundles.isNotEmpty()) return multiSchoolPendingBundles
    if (activeSchoolDocId.isBlank()) return emptyList()
    val subsByClass = activeSchoolClasses.associate { cls ->
        cls.name to subjectsForClass(cls.name, activeSchool.id)
    }
    return listOf(
        SchoolAcademicBundleForPending(
            schoolDocId = activeSchoolDocId,
            schoolName = activeSchool.name,
            students = allStudents.filter { it.schoolId == activeSchool.id && !StudentLifecycle.isArchived(it) },
            marks = allMarks,
            subjectsByClass = subsByClass
        )
    )
}

fun SchoolUiState.computePendingMarksItems(
    schoolFilter: String? = null,
    classFilter: String? = null,
    examFilter: ExamType? = null,
    teacherIdFilter: String? = null,
    forceOwnTeacherOnly: Boolean = isTeacherRestricted
): List<PendingMarksItem> {
    val teacherScopeForFilter = if (forceOwnTeacherOnly) {
        effectiveOwnTeacherScope ?: TeacherAccessScope(uid = currentMember?.uid.orEmpty())
    } else {
        null
    }
    return PendingMarksEngine.computePendingItems(
        bundles = effectivePendingBundles(),
        session = filter.session,
        classAssignments = classAssignments,
        teachers = teachers,
        schoolFilter = schoolFilter,
        classFilter = classFilter,
        examFilter = examFilter,
        teacherIdFilter = teacherIdFilter,
        restrictToTeacherScope = teacherScopeForFilter,
        aliasesBySchoolId = allAliasSetsBySchoolId
    )
}

fun SchoolUiState.pendingMarksExamSummaries(): List<PendingMarksExamSummary> =
    PendingMarksEngine.summarizeByExam(computePendingMarksItems())

fun SchoolUiState.buildTeacherMyDay(dateIso: String): TeacherMyDaySummary? {
    val teacher = resolveOwnLinkedTeacher() ?: return null
    val scope = effectiveOwnTeacherScope
    val ownPending = if (canView(AppModule.MARKS)) {
        PendingMarksEngine.computePendingItems(
            bundles = effectivePendingBundles(),
            session = filter.session,
            classAssignments = classAssignments,
            teachers = teachers.ifEmpty { listOf(teacher) },
            restrictToTeacherScope = scope ?: TeacherAccessScope(uid = currentMember?.uid.orEmpty()),
            aliasesBySchoolId = allAliasSetsBySchoolId
        )
    } else {
        emptyList()
    }
    val lookup = entityLookup()
    val resolvedSubs = substitutions.map { sub ->
        sub.copy(
            absentTeacherName = lookup.resolveTeacher(sub.absentTeacherId, sub.absentTeacherName).displayNameWithStatus,
            substituteTeacherName = lookup.resolveTeacher(sub.substituteTeacherId, sub.substituteTeacherName).displayNameWithStatus
        )
    }
    return TeacherMyDayEngine.buildTeacherMyDay(
        teacher = teacher,
        teacherScope = scope,
        dateIso = dateIso,
        session = filter.session,
        timetableCells = activeSessionTimetableCells,
        substitutions = resolvedSubs,
        periodStructuresBySchool = effectivePeriodStructuresBySchool,
        schoolNamesById = schoolNamesByDocId,
        pendingMarksForTeacher = ownPending
    )
}

fun SchoolUiState.computeWorkloadReport(
    referenceDateIso: String,
    schoolIdFilter: String? = null,
    teacherIdFilter: String? = null
): List<TeacherWorkloadReportRow> = WorkloadReportEngine.computeWorkloadReport(
    teachers = availableTimetableTeachers(),
    timetableCells = activeSessionTimetableCells,
    classAssignments = classAssignments,
    substitutions = substitutions,
    periodStructuresBySchool = effectivePeriodStructuresBySchool,
    schoolNamesById = schoolNamesByDocId,
    session = filter.session,
    referenceDateIso = referenceDateIso,
    schoolIdFilter = schoolIdFilter,
    teacherIdFilter = teacherIdFilter
)

fun SchoolUiState.buildDailyTeacherAttendance(schoolDocId: String, dateIso: String): List<TeacherDailyAttendanceRow> =
    TeacherAttendanceEngine.buildDailySheet(
        schoolId = schoolDocId,
        dateIso = dateIso,
        teachers = availableTimetableTeachers(),
        attendanceRecords = teacherAttendanceRecords,
        approvedLeaves = teacherLeaves,
        includeOrphanRecords = true
    )

fun SchoolUiState.buildMonthlyTeacherAttendance(schoolDocId: String, year: Int, month1Based: Int): List<TeacherMonthlyAttendanceSummaryRow> =
    TeacherAttendanceEngine.buildMonthlySummary(
        schoolId = schoolDocId,
        year = year,
        month1Based = month1Based,
        teachers = availableTimetableTeachers(),
        periodStructure = periodStructureForSchool(schoolDocId),
        attendanceRecords = teacherAttendanceRecords,
        approvedLeaves = teacherLeaves,
        includeOrphanRecords = true
    )

fun SchoolUiState.checkCurrentClassReportReadiness(reportType: ReportType): ClassReportReadinessResult {
    val cls = effectiveClassName
    val sec = filter.section
    val students = filteredStudents
    val subs = subjectsForClass(cls)
    return ReportReadinessEngine.checkClassReadiness(
        className = cls,
        section = sec,
        reportType = reportType,
        students = students,
        subjects = subs,
        marks = allMarks,
        coScholastic = allCoScholastic,
        termInfos = allTermInfos
    )
}

val SchoolUiState.schoolNamesByDocId: Map<String, String>
    get() = schools.mapNotNull { sch -> schoolDocIdByLongId[sch.id]?.let { it to sch.name } }.toMap()

fun SchoolUiState.schoolNameByDocId(schoolDocId: String): String =
    schoolNamesByDocId[schoolDocId] ?: schoolDocId

val SchoolUiState.effectivePeriodStructuresBySchool: Map<String, SchoolPeriodStructure>
    get() = timetableLayoutsBySchool + periodStructuresBySchool

fun SchoolUiState.periodStructureForSchool(schoolDocId: String): SchoolPeriodStructure =
    effectivePeriodStructuresBySchool[schoolDocId] ?: TeacherSetupValidator.buildDefaultPeriodStructure(schoolDocId)

val SchoolUiState.activeSessionTimetableCells: List<TimetableCell>
    get() = timetableCells.filter { it.session.equals(filter.session, ignoreCase = true) }

fun SchoolUiState.timetableClashes(): List<TimetableHardConflict> = TimetableEngine.detectAllClashes(
    cellsInSession = activeSessionTimetableCells,
    teachers = teachers,
    periodStructuresBySchool = effectivePeriodStructuresBySchool,
    schoolNamesById = schoolNamesByDocId,
    aliasesBySchoolId = allAliasSetsBySchoolId
)

fun SchoolUiState.availableTimetableTeachers(): List<TeacherProfile> {
    val byId = linkedMapOf<String, TeacherProfile>()
    teachers.forEach { byId[it.id] = it }
    timetableCells.forEach { cell ->
        if (cell.teacherId.isNotBlank() && cell.teacherId !in byId) {
            byId[cell.teacherId] = TeacherProfile(
                id = cell.teacherId,
                name = cell.teacherName.ifBlank { cell.teacherId },
                schoolIds = listOf(cell.schoolId),
                active = true
            )
        }
    }
    return byId.values.sortedBy { it.name.lowercase() }
}

fun SchoolUiState.sectionsForSchoolClass(schoolId: Long, className: String): List<String> {
    val schoolDocId = schoolDocIdByLongId[schoolId].orEmpty()
    val aliases = aliasSetForSchool(schoolDocId)
    val found = linkedSetOf("A")
    allStudents.filter {
        it.schoolId == schoolId && !StudentLifecycle.isArchived(it) && aliases.classesMatch(it.className, className)
    }.forEach {
        val sec = aliases.canonicalSectionName(it.section, className).uppercase()
        if (sec.isNotBlank()) found.add(sec)
    }
    classAssignments.filter {
        it.schoolId == schoolDocId && aliases.classesMatch(it.className, className)
    }.forEach {
        val sec = aliases.canonicalSectionName(it.section, className).uppercase()
        if (sec.isNotBlank()) found.add(sec)
    }
    activeSessionTimetableCells.filter {
        it.schoolId == schoolDocId && aliases.classesMatch(it.className, className)
    }.forEach {
        val sec = aliases.canonicalSectionName(it.section, className).uppercase()
        if (sec.isNotBlank()) found.add(sec)
    }
    return found.sorted()
}

val SchoolUiState.allConfiguredSubjectsAcrossOrg: List<String>
    get() = subjects.map { it.name }.distinct().sortedBy { it.lowercase() }

fun SchoolUiState.configuredSubjectsForSchool(schoolId: Long = activeSchool.id): List<String> =
    subjects.filter { it.schoolId == schoolId }.map { it.name }.distinct().sortedBy { it.lowercase() }

fun SchoolUiState.teacherSetupWarnings(): List<AssignmentWarning> = TeacherSetupValidator.evaluateAllWarnings(
    teachers = teachers,
    periodStructuresBySchool = periodStructuresBySchool,
    assignments = classAssignments,
    schoolNamesById = schoolNamesByDocId
)

fun SchoolUiState.teacherWorkloads(warnings: List<AssignmentWarning>? = null): List<TeacherWorkloadSummary> =
    TeacherSetupValidator.buildTeacherWorkloads(
        teachers = teachers,
        periodStructuresBySchool = periodStructuresBySchool,
        assignments = classAssignments,
        schoolNamesById = schoolNamesByDocId,
        allWarnings = warnings
    )

fun SchoolUiState.markEditLogsForStudent(studentId: Long): List<CloudMarkEditLog> =
    markEditLogs.filter { StableDocId.toLong(it.studentId) == studentId }

fun SchoolUiState.stockSettingsForSchool(schoolDocId: String = activeSchoolDocId): com.example.domain.StockSettings =
    stockSettingsList.firstOrNull { it.schoolId == schoolDocId }
        ?: com.example.domain.StockSettings.defaultFor(schoolDocId)

fun SchoolUiState.unifiedStockSummariesForSchool(
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): List<com.example.domain.StockUnifiedItemSummary> {
    val structure = effectivePhase11FeeStructures.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    } ?: effectivePhase11FeeStructures.firstOrNull { it.schoolId == schoolDocId }
    return com.example.domain.StockCatalogEngine.buildUnifiedItemSummaries(
        schoolId = schoolDocId,
        categories = stockCategories,
        items = stockItems,
        legacyCatalogue = structure?.optionalCatalogue.orEmpty(),
        transactions = stockTransactions,
        receipts = effectivePhase11FeeReceipts
    )
}

fun SchoolUiState.lowStockCountForSchool(
    schoolDocId: String = activeSchoolDocId,
    session: String = filter.session
): Int {
    if (!canViewStock || schoolDocId.isBlank()) return 0
    return unifiedStockSummariesForSchool(schoolDocId, session).count { it.isLowStock }
}

fun SchoolUiState.documentTypesForSchool(
    schoolDocId: String = activeSchoolDocId
): List<com.example.domain.DocumentTypeConfig> =
    documentTypesBySchool[schoolDocId].orEmpty()

fun SchoolUiState.studentDocumentSummaryFor(
    student: StudentEntity,
    studentDocId: String = studentDocIdFor(student.id),
    schoolDocId: String = activeSchoolDocId,
    todayIso: String = LeaveSubDateUtils.todayIso()
): com.example.domain.StudentDocumentSummary = com.example.domain.StudentDocumentEngine.summarizeStudentDocuments(
    student = student,
    studentDocId = studentDocId,
    docTypes = documentTypesForSchool(schoolDocId),
    record = studentDocumentsByDocId[studentDocId],
    todayIso = todayIso,
    aliasSet = aliasSetForSchool(schoolDocId)
)

fun SchoolUiState.originalDocumentsToReturnForStudent(
    studentDocId: String,
    schoolDocId: String = activeSchoolDocId
): List<String> = com.example.domain.StudentDocumentEngine.originalDocumentsToReturnOnLeaving(
    docTypes = documentTypesForSchool(schoolDocId),
    record = studentDocumentsByDocId[studentDocId]
)

fun SchoolUiState.pendingDocumentRowsForActiveSchool(
    classFilter: String = "",
    pendingOnly: Boolean = true,
    todayIso: String = LeaveSubDateUtils.todayIso()
): List<com.example.domain.ClassDocumentPendingRow> {
    val schoolDocId = activeSchoolDocId
    val docTypes = documentTypesForSchool(schoolDocId)
    if (docTypes.isEmpty()) return emptyList()
    val studentsInSchool = allStudents.filter {
        it.schoolId == activeSchool.id && it.session.equals(filter.session, ignoreCase = true)
    }
    return com.example.domain.StudentDocumentEngine.buildClassPendingRows(
        students = studentsInSchool,
        studentDocIdByLongId = studentDocIdByLongId,
        docTypes = docTypes,
        recordsByStudentId = studentDocumentsByDocId,
        todayIso = todayIso,
        classFilter = classFilter,
        pendingOnly = pendingOnly,
        aliasSet = aliasSetForSchool(schoolDocId)
    )
}

