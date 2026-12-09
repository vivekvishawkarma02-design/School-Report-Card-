package com.example.domain

import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import java.util.Locale

// ============================================================================
// TASK N6H: ROLE-BASED DAILY WORK HOME ENGINE
// Pure Kotlin domain engine — zero Android framework dependencies, zero new
// Firestore reads. Strictly delegates every KPI, attention count, schedule,
// and recent activity item to existing engines (StudentAttendanceEngine,
// FeeReportsAndQueueEngine, CashBookEngine, StaffSalaryEngine,
// SubstitutionEngine, AdmissionEnquiryEngine, DiaryAndBirthdayEngine,
// PendingMarksEngine, TeacherMyDayEngine, EntityLookup).
// ============================================================================

enum class HomeRoleMode(val prefsKey: String) {
    OWNER_ADMIN("owner_admin"),
    TEACHER("teacher"),
    FEE_CLERK("fee_clerk"),
    VIEW_ONLY("view_only"),
    NO_ACCESS("no_access")
}

enum class HomeShortcutId(
    val wireKey: String,
    val titleEn: String,
    val shortTitleEn: String,
    val titleHi: String,
    val shortTitleHi: String,
    val testTag: String
) {
    TAKE_ATTENDANCE(
        wireKey = "take_attendance",
        titleEn = "Take attendance",
        shortTitleEn = "Attendance",
        titleHi = "हाज़िरी लें",
        shortTitleHi = "हाज़िरी",
        testTag = "home_shortcut_take_attendance"
    ),
    COLLECT_FEE(
        wireKey = "collect_fee",
        titleEn = "Collect fee",
        shortTitleEn = "Collect fee",
        titleHi = "फीस लें",
        shortTitleHi = "फीस लें",
        testTag = "home_shortcut_collect_fee"
    ),
    ADD_STUDENT(
        wireKey = "add_student",
        titleEn = "Add student",
        shortTitleEn = "Add student",
        titleHi = "छात्र जोड़ें",
        shortTitleHi = "नया छात्र",
        testTag = "home_shortcut_add_student"
    ),
    ENTER_MARKS(
        wireKey = "enter_marks",
        titleEn = "Enter marks",
        shortTitleEn = "Marks",
        titleHi = "अंक भरें",
        shortTitleHi = "अंक भरें",
        testTag = "home_shortcut_enter_marks"
    ),
    ADD_ENQUIRY(
        wireKey = "add_enquiry",
        titleEn = "Add enquiry",
        shortTitleEn = "Enquiry",
        titleHi = "नई पूछताछ",
        shortTitleHi = "पूछताछ",
        testTag = "home_shortcut_add_enquiry"
    ),
    SEND_DUES_REMINDERS(
        wireKey = "send_dues_reminders",
        titleEn = "Send dues reminders",
        shortTitleEn = "Dues queue",
        titleHi = "बकाया भेजें",
        shortTitleHi = "बकाया भेजें",
        testTag = "home_shortcut_send_dues_reminders"
    ),
    CASH_BOOK(
        wireKey = "cash_book",
        titleEn = "Cash book",
        shortTitleEn = "Cash book",
        titleHi = "रोकड़ बही",
        shortTitleHi = "रोकड़ बही",
        testTag = "home_shortcut_cash_book"
    ),
    CLASS_DIARY(
        wireKey = "class_diary",
        titleEn = "Class diary",
        shortTitleEn = "Diary",
        titleHi = "कक्षा डायरी",
        shortTitleHi = "डायरी",
        testTag = "home_shortcut_class_diary"
    ),
    TIMETABLE(
        wireKey = "timetable",
        titleEn = "Timetable",
        shortTitleEn = "Timetable",
        titleHi = "टाइमटेबल",
        shortTitleHi = "टाइमटेबल",
        testTag = "home_shortcut_timetable"
    ),
    PENDING_MARKS(
        wireKey = "pending_marks",
        titleEn = "Pending marks",
        shortTitleEn = "Pending",
        titleHi = "बकाया अंक",
        shortTitleHi = "बकाया अंक",
        testTag = "home_shortcut_pending_marks"
    ),
    EXAMS(
        wireKey = "exams",
        titleEn = "Exams",
        shortTitleEn = "Exams",
        titleHi = "परीक्षा",
        shortTitleHi = "परीक्षा",
        testTag = "home_shortcut_exams"
    ),
    MY_EXAM_DUTIES(
        wireKey = "my_exam_duties",
        titleEn = "Exam duties",
        shortTitleEn = "Duties",
        titleHi = "परीक्षा ड्यूटी",
        shortTitleHi = "ड्यूटी",
        testTag = "home_shortcut_my_exam_duties"
    ),
    STUDENT_REGISTER(
        wireKey = "student_register",
        titleEn = "Students",
        shortTitleEn = "Students",
        titleHi = "छात्र सूची",
        shortTitleHi = "छात्र",
        testTag = "home_shortcut_student_register"
    ),
    CERTIFICATES(
        wireKey = "certificates",
        titleEn = "Certificates",
        shortTitleEn = "Certificates",
        titleHi = "प्रमाणपत्र",
        shortTitleHi = "प्रमाणपत्र",
        testTag = "home_shortcut_certificates"
    ),
    REPORTS(
        wireKey = "reports",
        titleEn = "Report cards",
        shortTitleEn = "Reports",
        titleHi = "रिपोर्ट कार्ड",
        shortTitleHi = "रिपोर्ट",
        testTag = "home_shortcut_reports"
    ),
    TRANSPORT(
        wireKey = "transport",
        titleEn = "Transport",
        shortTitleEn = "Transport",
        titleHi = "परिवहन",
        shortTitleHi = "परिवहन",
        testTag = "home_shortcut_transport"
    ),
    GATE_PASS(
        wireKey = "gate_pass",
        titleEn = "Gate & visitors",
        shortTitleEn = "Gate",
        titleHi = "गेट पास",
        shortTitleHi = "गेट पास",
        testTag = "home_shortcut_gate_pass"
    ),
    BIRTHDAYS(
        wireKey = "birthdays",
        titleEn = "Birthdays",
        shortTitleEn = "Birthdays",
        titleHi = "जन्मदिन",
        shortTitleHi = "जन्मदिन",
        testTag = "home_shortcut_birthdays"
    ),
    REMARKS_PTM(
        wireKey = "remarks_ptm",
        titleEn = "Remarks & PTM",
        shortTitleEn = "PTM",
        titleHi = "PTM व टिप्पणी",
        shortTitleHi = "PTM",
        testTag = "home_shortcut_remarks_ptm"
    );

    companion object {
        const val MAX_PINNED_SHORTCUTS = 8

        fun fromWireKey(raw: String?): HomeShortcutId? =
            entries.firstOrNull { it.wireKey.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class HomeDailyPermissions(
    val isOwnerOrAdmin: Boolean,
    val isTeacher: Boolean,
    val isViewOnlyRole: Boolean,
    val canAccessStudentAttendance: Boolean,
    val canViewAttendanceOverview: Boolean,
    val canTakeAttendance: Boolean,
    val canViewFees: Boolean,
    val canEditFees: Boolean,
    val canViewCashBook: Boolean,
    val canViewMarks: Boolean,
    val canEditMarks: Boolean,
    val canViewReports: Boolean,
    val canViewStudents: Boolean,
    val canEditStudents: Boolean,
    val canViewStudentRegister: Boolean,
    val canEditStudentRegister: Boolean,
    val canViewEnquiry: Boolean,
    val canEditEnquiry: Boolean,
    val canViewTimetable: Boolean,
    val canViewExams: Boolean,
    val canViewCertificates: Boolean,
    val canViewTransport: Boolean,
    val canViewClassDiary: Boolean,
    val canViewBirthdays: Boolean,
    val canOpenRemarksPtm: Boolean,
    val canViewGate: Boolean,
    val canManageMembers: Boolean,
    val canEditSettings: Boolean,
    val hasLinkedTeacher: Boolean,
    val hasOwnExamDuties: Boolean
) {
    val hasAnyModuleAccess: Boolean
        get() = isOwnerOrAdmin ||
            canAccessStudentAttendance ||
            canViewFees ||
            canViewCashBook ||
            canViewMarks ||
            canViewReports ||
            canViewStudents ||
            canViewStudentRegister ||
            canViewEnquiry ||
            canViewTimetable ||
            canViewExams ||
            canViewCertificates ||
            canViewTransport ||
            canViewClassDiary ||
            canViewBirthdays ||
            canOpenRemarksPtm ||
            canViewGate ||
            canManageMembers ||
            canEditSettings ||
            hasLinkedTeacher ||
            hasOwnExamDuties
}

/**
 * The 4 primary "Today" KPI numbers strictly sourced from existing engines:
 * - Attendance % & unmarked classes <- StudentAttendanceEngine
 * - Fees collected today (Rs) <- FeeReportsAndQueueEngine.computeDayCollection
 * - Total dues (Rs) <- FeeReportsAndQueueEngine.buildDuesList
 * - Cash book balance (Rs) <- CashBookEngine.computeDaySummary (+ StaffSalaryEngine merge)
 */
data class HomeTodayKpiMetrics(
    // 1. Attendance
    val canViewAttendance: Boolean,
    val attendancePercent: Int?, // null when no section marked today yet
    val sectionsMarkedToday: Int,
    val totalSectionsToday: Int,
    val unmarkedClassesCount: Int,
    // 2. Fees collected today
    val canViewFees: Boolean,
    val feesCollectedTodayRs: Int,
    val feesCollectedReceiptCount: Int,
    // 3. Total dues
    val totalDuesRs: Int,
    val studentsWithDuesCount: Int,
    // 4. Cash book balance
    val canViewCashBook: Boolean,
    val cashBookBalanceRs: Int,
    val todayExpensesRs: Int
)

enum class HomeAttentionType {
    MISSING_ATTENDANCE,
    PENDING_MARKS,
    PENDING_JOIN_REQUESTS,
    TRANSPORT_DOCS_EXPIRING,
    TODAY_BIRTHDAYS,
    FEE_FOLLOWUPS_DUE,
    ENQUIRY_FOLLOWUPS_DUE,
    LOW_STOCK_ITEMS
}

data class HomeAttentionItem(
    val type: HomeAttentionType,
    val count: Int,
    val titleEn: String,
    val titleHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val isUrgent: Boolean,
    val testTag: String,
    val singleMissingSection: MissingAttendanceSectionItem? = null
)

enum class HomeScheduleType {
    EXAM,
    PTM,
    EXAM_DUTY,
    SUBSTITUTION
}

data class HomeScheduleItem(
    val id: String,
    val type: HomeScheduleType,
    val titleEn: String,
    val titleHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val timeLabel: String,
    val testTag: String
)

data class HomeRecentReceiptItem(
    val receipt: FeeReceiptRecord,
    val resolvedStudentName: String,
    val resolvedClassSection: String
)

data class HomeRecentStudentItem(
    val student: StudentEntity,
    val studentDocId: String,
    val resolvedClassSection: String
)

data class HomeStudentSearchResult(
    val student: StudentEntity,
    val studentDocId: String,
    val resolvedName: String,
    val resolvedClassSection: String,
    val admNo: String,
    val mobile: String,
    val fatherName: String
)

data class HomeDailyWorkSnapshot(
    val dateIso: String,
    val roleMode: HomeRoleMode,
    val isEmptySchool: Boolean,
    val hasClassesInSchool: Boolean,
    val hasFeeStructureInSchool: Boolean,
    val activeStudentCount: Int,
    val kpi: HomeTodayKpiMetrics,
    val availableShortcuts: List<HomeShortcutId>,
    val defaultShortcuts: List<HomeShortcutId>,
    val attentionItems: List<HomeAttentionItem>,
    val todayScheduleItems: List<HomeScheduleItem>,
    val recentReceipts: List<HomeRecentReceiptItem>,
    val recentStudents: List<HomeRecentStudentItem>,
    val feeClerkUnsentQueueCount: Int,
    val feeClerkUnsentQueueRs: Int,
    val diaryWrittenCountForTeacher: Int,
    val diaryTotalCountForTeacher: Int
)

object HomeDailyWorkEngine {

    fun resolveRoleMode(
        member: MemberAccessProfile?,
        permissions: HomeDailyPermissions
    ): HomeRoleMode {
        if (member == null || permissions.isOwnerOrAdmin) {
            return HomeRoleMode.OWNER_ADMIN
        }
        if (!permissions.hasAnyModuleAccess) {
            return HomeRoleMode.NO_ACCESS
        }
        if (member.role == OrgRole.TEACHER || permissions.isTeacher) {
            return HomeRoleMode.TEACHER
        }
        if (permissions.isViewOnlyRole) {
            return HomeRoleMode.VIEW_ONLY
        }
        if (permissions.canViewFees) {
            return HomeRoleMode.FEE_CLERK
        }
        if (permissions.hasLinkedTeacher) {
            return HomeRoleMode.TEACHER
        }
        return HomeRoleMode.VIEW_ONLY
    }

    /**
     * Resolves all shortcuts the user has permission to open (used in the Edit Shortcuts dialog).
     */
    fun allowedShortcutsFor(permissions: HomeDailyPermissions): List<HomeShortcutId> = buildList {
        if (permissions.canTakeAttendance || permissions.canAccessStudentAttendance) add(HomeShortcutId.TAKE_ATTENDANCE)
        if (permissions.canEditFees || permissions.canViewFees) add(HomeShortcutId.COLLECT_FEE)
        if (permissions.canEditStudentRegister || permissions.canEditStudents) add(HomeShortcutId.ADD_STUDENT)
        if (permissions.canEditMarks || permissions.canViewMarks) add(HomeShortcutId.ENTER_MARKS)
        if (permissions.canEditEnquiry || permissions.canViewEnquiry) add(HomeShortcutId.ADD_ENQUIRY)
        if (permissions.canViewFees) add(HomeShortcutId.SEND_DUES_REMINDERS)
        if (permissions.canViewCashBook) add(HomeShortcutId.CASH_BOOK)
        if (permissions.canViewClassDiary) add(HomeShortcutId.CLASS_DIARY)
        if (permissions.canViewTimetable) add(HomeShortcutId.TIMETABLE)
        if (permissions.canViewMarks) add(HomeShortcutId.PENDING_MARKS)
        if (permissions.canViewExams) add(HomeShortcutId.EXAMS)
        if (permissions.isTeacher || permissions.hasLinkedTeacher || permissions.hasOwnExamDuties) add(HomeShortcutId.MY_EXAM_DUTIES)
        if (permissions.canViewStudentRegister || permissions.canViewStudents) add(HomeShortcutId.STUDENT_REGISTER)
        if (permissions.canViewCertificates) add(HomeShortcutId.CERTIFICATES)
        if (permissions.canViewReports) add(HomeShortcutId.REPORTS)
        if (permissions.canViewTransport) add(HomeShortcutId.TRANSPORT)
        if (permissions.canViewGate) add(HomeShortcutId.GATE_PASS)
        if (permissions.canViewBirthdays) add(HomeShortcutId.BIRTHDAYS)
        if (permissions.canOpenRemarksPtm) add(HomeShortcutId.REMARKS_PTM)
    }

    /**
     * Default pinned shortcut order per role (capped at 8, strictly filtered to allowed shortcuts).
     * Owner/Admin default order follows N6H spec:
     * Take attendance, Collect fee, Add student, Enter marks, Add enquiry, Send dues reminders, then others.
     */
    fun defaultShortcutsFor(
        roleMode: HomeRoleMode,
        permissions: HomeDailyPermissions
    ): List<HomeShortcutId> {
        val allowed = allowedShortcutsFor(permissions).toSet()
        val preferredOrder: List<HomeShortcutId> = when (roleMode) {
            HomeRoleMode.OWNER_ADMIN -> listOf(
                HomeShortcutId.TAKE_ATTENDANCE,
                HomeShortcutId.COLLECT_FEE,
                HomeShortcutId.ADD_STUDENT,
                HomeShortcutId.ENTER_MARKS,
                HomeShortcutId.ADD_ENQUIRY,
                HomeShortcutId.SEND_DUES_REMINDERS,
                HomeShortcutId.CASH_BOOK,
                HomeShortcutId.CLASS_DIARY,
                HomeShortcutId.TIMETABLE,
                HomeShortcutId.EXAMS,
                HomeShortcutId.REPORTS,
                HomeShortcutId.TRANSPORT
            )
            HomeRoleMode.TEACHER -> listOf(
                HomeShortcutId.TAKE_ATTENDANCE,
                HomeShortcutId.ENTER_MARKS,
                HomeShortcutId.PENDING_MARKS,
                HomeShortcutId.TIMETABLE,
                HomeShortcutId.CLASS_DIARY,
                HomeShortcutId.MY_EXAM_DUTIES,
                HomeShortcutId.REMARKS_PTM,
                HomeShortcutId.BIRTHDAYS,
                HomeShortcutId.STUDENT_REGISTER
            )
            HomeRoleMode.FEE_CLERK -> listOf(
                HomeShortcutId.COLLECT_FEE,
                HomeShortcutId.SEND_DUES_REMINDERS,
                HomeShortcutId.CASH_BOOK,
                HomeShortcutId.STUDENT_REGISTER,
                HomeShortcutId.ADD_ENQUIRY,
                HomeShortcutId.CERTIFICATES,
                HomeShortcutId.TRANSPORT,
                HomeShortcutId.GATE_PASS
            )
            HomeRoleMode.VIEW_ONLY -> listOf(
                HomeShortcutId.STUDENT_REGISTER,
                HomeShortcutId.TAKE_ATTENDANCE,
                HomeShortcutId.REPORTS,
                HomeShortcutId.TIMETABLE,
                HomeShortcutId.CLASS_DIARY,
                HomeShortcutId.EXAMS,
                HomeShortcutId.BIRTHDAYS,
                HomeShortcutId.CASH_BOOK
            )
            HomeRoleMode.NO_ACCESS -> emptyList()
        }
        return preferredOrder
            .filter { it in allowed }
            .distinct()
            .take(HomeShortcutId.MAX_PINNED_SHORTCUTS)
    }

    /**
     * Merges user's saved shortcut list with current permissions so unauthorized shortcuts are never shown.
     */
    fun resolveDisplayedShortcuts(
        savedShortcutIds: List<HomeShortcutId>?,
        roleMode: HomeRoleMode,
        permissions: HomeDailyPermissions
    ): List<HomeShortcutId> {
        val allowed = allowedShortcutsFor(permissions).toSet()
        if (savedShortcutIds == null) {
            return defaultShortcutsFor(roleMode, permissions)
        }
        return savedShortcutIds
            .filter { it in allowed }
            .distinct()
            .take(HomeShortcutId.MAX_PINNED_SHORTCUTS)
    }

    /**
     * Fast local-first student search using N4 EntityLookup for live resolved name/class/section.
     * Matches name, admission number, mobile / second mobile (normalised digits), father name, or roll number.
     */
    fun searchStudents(
        students: List<StudentEntity>,
        entityLookup: EntityLookup,
        studentDocIdByLongId: Map<Long, String>,
        query: String,
        limit: Int = 8
    ): List<HomeStudentSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val digitsOnly = trimmed.filter { it.isDigit() }
        val lower = trimmed.lowercase(Locale.US)

        return students
            .asSequence()
            .filter { StudentLifecycle.isActive(it) }
            .mapNotNull { st ->
                val docId = studentDocIdByLongId[st.id]?.takeIf { it.isNotBlank() } ?: "stu_${st.id}"
                val resolved = entityLookup.resolveStudent(
                    studentIdOrKey = docId,
                    storedName = st.name,
                    storedClassName = st.className,
                    storedSection = st.section,
                    storedRollNo = st.rollNo,
                    storedAdmNo = st.admNo,
                    storedGuardianName = st.fatherName,
                    storedMobile = st.mobile
                )
                val nameLower = resolved.name.lowercase(Locale.US)
                val admLower = resolved.admNo.lowercase(Locale.US)
                val mobDigits = st.mobile.filter { it.isDigit() }
                val secMobDigits = st.secondMobile.filter { it.isDigit() }
                val fatherLower = st.fatherName.lowercase(Locale.US)

                val score = when {
                    admLower.isNotBlank() && admLower == lower -> 100
                    digitsOnly.length >= 4 && (mobDigits.endsWith(digitsOnly) || secMobDigits.endsWith(digitsOnly)) -> 95
                    nameLower.startsWith(lower) -> 90
                    admLower.startsWith(lower) -> 85
                    nameLower.contains(lower) -> 75
                    digitsOnly.length >= 3 && (mobDigits.contains(digitsOnly) || secMobDigits.contains(digitsOnly)) -> 70
                    fatherLower.contains(lower) -> 60
                    st.rollNo.toString() == trimmed -> 55
                    else -> 0
                }
                if (score > 0) {
                    score to HomeStudentSearchResult(
                        student = st,
                        studentDocId = docId,
                        resolvedName = resolved.name,
                        resolvedClassSection = resolved.classSectionLabel.ifBlank { "${st.className}-${st.section}" },
                        admNo = resolved.admNo,
                        mobile = resolved.mobile,
                        fatherName = resolved.guardianName
                    )
                } else {
                    null
                }
            }
            .sortedWith(
                compareByDescending<Pair<Int, HomeStudentSearchResult>> { it.first }
                    .thenBy { it.second.resolvedName.lowercase(Locale.US) }
            )
            .take(limit.coerceAtLeast(1))
            .map { it.second }
            .toList()
    }

    /**
     * Resolves recently searched student IDs via N4 EntityLookup so live names/classes appear
     * and deleted/inaccessible students are cleanly skipped.
     */
    fun resolveRecentSearchedStudents(
        recentDocIds: List<String>,
        accessibleStudents: List<StudentEntity>,
        entityLookup: EntityLookup,
        studentDocIdByLongId: Map<Long, String>,
        limit: Int = 5
    ): List<HomeStudentSearchResult> {
        if (recentDocIds.isEmpty()) return emptyList()
        val accessibleById = accessibleStudents.filter { StudentLifecycle.isActive(it) }.associateBy { it.id }
        return recentDocIds.mapNotNull { docId ->
            val resolved = entityLookup.resolveStudent(studentIdOrKey = docId)
            val live = resolved.student ?: return@mapNotNull null
            if (live.id !in accessibleById) return@mapNotNull null
            val canonicalDocId = studentDocIdByLongId[live.id]?.takeIf { it.isNotBlank() } ?: docId
            HomeStudentSearchResult(
                student = live,
                studentDocId = canonicalDocId,
                resolvedName = resolved.name,
                resolvedClassSection = resolved.classSectionLabel.ifBlank { "${live.className}-${live.section}" },
                admNo = resolved.admNo,
                mobile = resolved.mobile,
                fatherName = resolved.guardianName
            )
        }.distinctBy { it.student.id }.take(limit)
    }

    fun buildSnapshot(
        todayIso: String,
        member: MemberAccessProfile?,
        permissions: HomeDailyPermissions,
        activeSchool: SchoolEntity?,
        activeSchoolDocId: String,
        schoolNamesByDocId: Map<String, String>,
        session: String,
        schoolClassesForActiveSchool: List<SchoolClassEntity>,
        sessionStudentsForActiveSchool: List<StudentEntity>,
        studentsWithDocIdsForActiveSchool: List<Pair<String, StudentEntity>>,
        studentDocIdByLongId: Map<Long, String>,
        entityLookup: EntityLookup,
        // Attendance (already computed via StudentAttendanceEngine)
        todayAttendanceSummaries: List<SchoolTodayAttendanceSummary>,
        // Fees
        feeStructures: List<FeeStructureConfig>,
        activeFeeStructure: FeeStructureConfig,
        studentFeeOverrides: List<StudentFeeOverride>,
        feeReceipts: List<FeeReceiptRecord>,
        feeMessageSentLogs: List<FeeMessageSentLog>,
        // Cash Book + Salary
        cashBookEntries: List<CashBookEntryRecord>,
        cashBookDayClosings: List<CashBookDayClosingRecord>,
        cashBookSettings: CashBookSettingsConfig,
        salaryMonthlyRecords: List<SalaryMonthlyRecord>,
        // Enquiry
        admissionEnquiries: List<AdmissionEnquiryRecord>,
        enquirySettings: EnquirySettingsConfig,
        // Marks, Members, Transport, Birthdays, Diary
        pendingMarksItems: List<PendingMarksItem>,
        pendingJoinRequestCount: Int,
        transportVehicleDocs: List<TransportVehicleDocumentRecord>,
        transportRoutes: List<TransportRouteRecord>,
        todayBirthdayItems: List<BirthdayOccurrenceItem>,
        // Schedule: Exams, PTM, Duties, Substitutions
        examSchedules: List<ExamScheduleRecord>,
        examDuties: List<ExamInvigilatorDutyRecord>,
        ownExamDuties: List<ExamInvigilatorDutyRecord>,
        parentMeetings: List<ParentMeetingRecord>,
        teachers: List<TeacherProfile>,
        teacherLeaves: List<TeacherLeaveRecord>,
        timetableCells: List<TimetableCell>,
        substitutions: List<SubstitutionRecord>,
        periodStructuresBySchool: Map<String, SchoolPeriodStructure>,
        classAssignments: List<ClassSectionAssignment>,
        classDiaryEntries: List<ClassDiaryEntryRecord>,
        ownTeacherScope: TeacherAccessScope?,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        feePolicy: FeePolicyConfig? = null,
        schoolCalendar: SchoolCalendarConfig? = null,
        lowStockCount: Int = 0
    ): HomeDailyWorkSnapshot {
        val roleMode = resolveRoleMode(member, permissions)
        val activeSchoolName = activeSchool?.name ?: schoolNamesByDocId[activeSchoolDocId].orEmpty()
        val activeStudents = sessionStudentsForActiveSchool.filter { StudentLifecycle.isActive(it) }
        val isEmptySchool = activeStudents.isEmpty()

        val savedStructure = feeStructures.firstOrNull {
            it.schoolId == activeSchoolDocId && it.session.equals(session, ignoreCase = true)
        }
        val hasFeeStructure = savedStructure != null && (
            savedStructure.tuitionByClassAndMonth.values.any { m -> m.values.any { it > 0 } } ||
                savedStructure.examFees.any { h -> h.amountByClass.values.any { it > 0 } } ||
                savedStructure.clientEditedAtMs > 0L ||
                savedStructure.updatedByUid.isNotBlank()
            )

        // 1. Attendance KPI (strictly from StudentAttendanceEngine summaries)
        val canViewAttOverview = permissions.canAccessStudentAttendance && permissions.canViewAttendanceOverview
        val activeSchoolAtt = todayAttendanceSummaries.firstOrNull { it.schoolDocId == activeSchoolDocId }
            ?: todayAttendanceSummaries.firstOrNull()
        val attSectionsMarked = activeSchoolAtt?.sectionsTaken ?: 0
        val attTotalSections = activeSchoolAtt?.totalSections ?: 0
        val missingSections: List<MissingAttendanceSectionItem> = if (canViewAttOverview) {
            val targetSummaries = activeSchoolAtt?.let { listOf(it) } ?: todayAttendanceSummaries
            targetSummaries.flatMap { sch ->
                sch.sectionStatuses
                    .filter { !it.taken && it.totalStudents > 0 }
                    .map { sec ->
                        MissingAttendanceSectionItem(
                            schoolDocId = sch.schoolDocId,
                            schoolName = sch.schoolName,
                            className = sec.className,
                            section = sec.section,
                            studentCount = sec.totalStudents
                        )
                    }
            }
        } else if (roleMode == HomeRoleMode.TEACHER && ownTeacherScope != null) {
            ownTeacherScope.classTeacherSections.mapNotNull { key ->
                val parts = key.split("|")
                if (parts.size < 3) return@mapNotNull null
                val schId = parts[0]
                val cls = parts[1]
                val sec = parts[2]
                val schSummary = todayAttendanceSummaries.firstOrNull { it.schoolDocId == schId }
                val secStatus = schSummary?.sectionStatuses?.firstOrNull {
                    aliasSet.classesMatch(it.className, cls) && aliasSet.sectionsMatch(it.section, sec, cls)
                }
                if (secStatus != null && !secStatus.taken && secStatus.totalStudents > 0) {
                    MissingAttendanceSectionItem(
                        schoolDocId = schId,
                        schoolName = schoolNamesByDocId[schId] ?: activeSchoolName,
                        className = cls,
                        section = sec,
                        studentCount = secStatus.totalStudents
                    )
                } else null
            }
        } else {
            emptyList()
        }
        val attPercent: Int? = if (canViewAttOverview && activeSchoolAtt != null && activeSchoolAtt.sectionsTaken > 0) {
            activeSchoolAtt.presentPercent
        } else {
            null
        }

        // 2. Fees Collected Today + Total Dues + Fee Follow-Ups Due (strictly from FeeReportsAndQueueEngine)
        val schoolSessionReceipts = if (permissions.canViewFees && activeSchoolDocId.isNotBlank()) {
            feeReceipts.filter {
                it.schoolId == activeSchoolDocId && it.session.equals(session, ignoreCase = true)
            }
        } else {
            emptyList()
        }
        val activeSchoolReceiptsAllSessions = if (permissions.canViewFees && activeSchoolDocId.isNotBlank()) {
            feeReceipts.filter { it.schoolId == activeSchoolDocId }
        } else {
            emptyList()
        }
        val dayCollectionSummary = if (permissions.canViewFees && activeSchoolDocId.isNotBlank()) {
            FeeReportsAndQueueEngine.buildDayCollectionRegister(
                receipts = schoolSessionReceipts,
                schoolId = activeSchoolDocId,
                session = session,
                startDateIso = todayIso,
                endDateIso = todayIso
            )
        } else {
            null
        }
        val duesRows = if (permissions.canViewFees && activeSchoolDocId.isNotBlank()) {
            val overridesByStudentId = studentFeeOverrides
                .filter { it.schoolId == activeSchoolDocId && it.session.equals(session, ignoreCase = true) }
                .associateBy { it.studentId }
            FeeReportsAndQueueEngine.buildDuesList(
                studentsWithDocIds = studentsWithDocIdsForActiveSchool,
                schoolDocId = activeSchoolDocId,
                schoolName = activeSchoolName,
                structure = activeFeeStructure,
                overridesByStudentDocId = overridesByStudentId,
                receipts = schoolSessionReceipts,
                minimumDueAmount = 1,
                includeLeftStudents = false,
                routes = transportRoutes,
                aliasSet = aliasSet,
                policy = feePolicy,
                todayIso = todayIso,
                schoolCalendar = schoolCalendar
            )
        } else {
            emptyList()
        }
        val totalDuesRs = duesRows.sumOf { it.totalWithLateFineAmount }

        val feeFollowUpQueue = if (permissions.canViewFees && activeSchoolDocId.isNotBlank()) {
            FeeReportsAndQueueEngine.buildSendQueue(
                duesRows = duesRows,
                schoolName = activeSchoolName,
                templates = activeFeeStructure.messageTemplates,
                messageType = FeeMessageType.FEE_DUE_REMINDER,
                contextDateOrMonthKey = todayIso.take(7),
                sentLogs = feeMessageSentLogs,
                showPendingOnly = true
            )
        } else {
            emptyList()
        }

        // 3. Cash Book Balance (strictly from CashBookEngine + StaffSalaryEngine merge)
        val cashDaySummary = if (permissions.canViewCashBook && activeSchoolDocId.isNotBlank()) {
            val mergedEntries = StaffSalaryEngine.mergeCashBookEntriesWithPaidSalaries(
                schoolId = activeSchoolDocId,
                cashBookEntries = cashBookEntries,
                salaryRecords = salaryMonthlyRecords
            )
            CashBookEngine.computeDaySummary(
                schoolId = activeSchoolDocId,
                dateIso = todayIso,
                feeReceipts = feeReceipts,
                entries = mergedEntries,
                dayClosings = cashBookDayClosings,
                settings = cashBookSettings
            )
        } else {
            null
        }

        val kpi = HomeTodayKpiMetrics(
            canViewAttendance = canViewAttOverview,
            attendancePercent = attPercent,
            sectionsMarkedToday = attSectionsMarked,
            totalSectionsToday = attTotalSections,
            unmarkedClassesCount = missingSections.size,
            canViewFees = permissions.canViewFees,
            feesCollectedTodayRs = dayCollectionSummary?.totalNetCollected ?: 0,
            feesCollectedReceiptCount = dayCollectionSummary?.activeReceipts?.size ?: 0,
            totalDuesRs = totalDuesRs,
            studentsWithDuesCount = duesRows.size,
            canViewCashBook = permissions.canViewCashBook,
            cashBookBalanceRs = cashDaySummary?.closingBalance ?: 0,
            todayExpensesRs = cashDaySummary?.totalMoneyOut ?: 0
        )

        // 4. Needs Attention (strictly permission-gated & only items with count > 0)
        val attentionItems = buildList {
            if (missingSections.isNotEmpty() && (canViewAttOverview || roleMode == HomeRoleMode.TEACHER)) {
                val preview = missingSections.take(3).joinToString(", ") { "${it.className}-${it.section}" } +
                    if (missingSections.size > 3) " +${missingSections.size - 3}" else ""
                add(
                    HomeAttentionItem(
                        type = HomeAttentionType.MISSING_ATTENDANCE,
                        count = missingSections.size,
                        titleEn = "Attendance not marked today",
                        titleHi = "आज हाज़िरी बाकी",
                        subtitleEn = preview,
                        subtitleHi = preview,
                        isUrgent = true,
                        testTag = "home_attention_missing_attendance",
                        singleMissingSection = missingSections.singleOrNull()
                    )
                )
            }
            if (permissions.canViewMarks && pendingMarksItems.isNotEmpty()) {
                val first = pendingMarksItems.first()
                add(
                    HomeAttentionItem(
                        type = HomeAttentionType.PENDING_MARKS,
                        count = pendingMarksItems.size,
                        titleEn = "Pending marks",
                        titleHi = "बकाया अंक",
                        subtitleEn = "${first.className}-${first.section} • ${first.subjectName}" +
                            if (pendingMarksItems.size > 1) " +${pendingMarksItems.size - 1} more" else "",
                        subtitleHi = "${first.className}-${first.section} • ${first.subjectName}" +
                            if (pendingMarksItems.size > 1) " +${pendingMarksItems.size - 1} अन्य" else "",
                        isUrgent = true,
                        testTag = "home_attention_pending_marks"
                    )
                )
            }
            if (permissions.canManageMembers && pendingJoinRequestCount > 0) {
                add(
                    HomeAttentionItem(
                        type = HomeAttentionType.PENDING_JOIN_REQUESTS,
                        count = pendingJoinRequestCount,
                        titleEn = "Pending join requests",
                        titleHi = "लंबित जॉइन अनुरोध",
                        subtitleEn = "Review and approve new members",
                        subtitleHi = "नए सदस्यों की समीक्षा व स्वीकृति करें",
                        isUrgent = true,
                        testTag = "home_attention_join_requests"
                    )
                )
            }
            if (permissions.canViewTransport && activeSchoolDocId.isNotBlank()) {
                val schoolDocs = transportVehicleDocs.filter { it.schoolId == activeSchoolDocId }
                val expired = schoolDocs.count { it.statusForDate(todayIso) == VehicleDocExpiryStatus.EXPIRED }
                val expiring = schoolDocs.count { it.statusForDate(todayIso) == VehicleDocExpiryStatus.EXPIRING_SOON }
                val totalAlerts = expired + expiring
                if (totalAlerts > 0) {
                    val subEn = buildList {
                        if (expired > 0) add("$expired expired")
                        if (expiring > 0) add("$expiring expiring within 30 days")
                    }.joinToString(" • ")
                    val subHi = buildList {
                        if (expired > 0) add("$expired समाप्त")
                        if (expiring > 0) add("$expiring 30 दिन में समाप्त")
                    }.joinToString(" • ")
                    add(
                        HomeAttentionItem(
                            type = HomeAttentionType.TRANSPORT_DOCS_EXPIRING,
                            count = totalAlerts,
                            titleEn = "Transport documents expiring",
                            titleHi = "वाहन कागज़ात नवीनीकरण",
                            subtitleEn = subEn,
                            subtitleHi = subHi,
                            isUrgent = expired > 0,
                            testTag = "home_attention_transport_docs"
                        )
                    )
                }
            }
            if (permissions.canViewBirthdays && todayBirthdayItems.isNotEmpty()) {
                val names = todayBirthdayItems.take(2).joinToString(", ") { it.name } +
                    if (todayBirthdayItems.size > 2) " +${todayBirthdayItems.size - 2}" else ""
                add(
                    HomeAttentionItem(
                        type = HomeAttentionType.TODAY_BIRTHDAYS,
                        count = todayBirthdayItems.size,
                        titleEn = "Today's birthdays",
                        titleHi = "आज के जन्मदिन",
                        subtitleEn = names,
                        subtitleHi = names,
                        isUrgent = false,
                        testTag = "home_attention_birthdays"
                    )
                )
            }
            if (permissions.canViewFees && feeFollowUpQueue.isNotEmpty()) {
                val queueRs = feeFollowUpQueue.sumOf { it.dueAmount }
                add(
                    HomeAttentionItem(
                        type = HomeAttentionType.FEE_FOLLOWUPS_DUE,
                        count = feeFollowUpQueue.size,
                        titleEn = "Fee follow-ups due",
                        titleHi = "बकाया फीस रिमाइंडर",
                        subtitleEn = "₹$queueRs pending reminders to send",
                        subtitleHi = "₹$queueRs के रिमाइंडर भेजना बाकी",
                        isUrgent = true,
                        testTag = "home_attention_fee_followups"
                    )
                )
            }
            if (permissions.canViewEnquiry && activeSchoolDocId.isNotBlank()) {
                val enquiryQueue = AdmissionEnquiryEngine.buildFollowUpQueue(
                    enquiries = admissionEnquiries,
                    schoolId = activeSchoolDocId,
                    schoolName = activeSchoolName,
                    todayIso = todayIso,
                    template = enquirySettings.whatsappTemplate,
                    includeUpcoming = false
                )
                if (enquiryQueue.isNotEmpty()) {
                    val overdue = enquiryQueue.count { it.urgency == FollowUpUrgency.OVERDUE }
                    add(
                        HomeAttentionItem(
                            type = HomeAttentionType.ENQUIRY_FOLLOWUPS_DUE,
                            count = enquiryQueue.size,
                            titleEn = "Enquiry follow-ups due",
                            titleHi = "पूछताछ फॉलो-अप बाकी",
                            subtitleEn = if (overdue > 0) "$overdue overdue • tap to call" else "Due today • tap to follow up",
                            subtitleHi = if (overdue > 0) "$overdue विलंबित • कॉल करें" else "आज का फॉलो-अप",
                            isUrgent = overdue > 0,
                            testTag = "home_attention_enquiry_followups"
                        )
                    )
                }
            }
            if (lowStockCount > 0) {
                add(
                    HomeAttentionItem(
                        type = HomeAttentionType.LOW_STOCK_ITEMS,
                        count = lowStockCount,
                        titleEn = "Low stock alert",
                        titleHi = "कम स्टॉक चेतावनी",
                        subtitleEn = "$lowStockCount item(s) at or below reorder level",
                        subtitleHi = "$lowStockCount वस्तुएँ न्यूनतम स्तर पर या नीचे हैं",
                        isUrgent = true,
                        testTag = "home_attention_low_stock"
                    )
                )
            }
        }

        // 5. Today's Schedule (Exams, PTM, Duties, Substitutions for todayIso)
        val todayScheduleItems = buildList {
            // Exams today
            if (permissions.canViewExams && activeSchoolDocId.isNotBlank()) {
                examSchedules
                    .filter { it.schoolId == activeSchoolDocId && (it.session.isBlank() || it.session.equals(session, ignoreCase = true)) }
                    .flatMap { sched ->
                        sched.entries
                            .filter { it.dateIso == todayIso }
                            .map { e -> sched to e }
                    }
                    .sortedWith(compareBy({ it.second.startTime }, { it.second.className }))
                    .take(5)
                    .forEachIndexed { idx, (sched, entry) ->
                        add(
                            HomeScheduleItem(
                                id = "exam_${sched.id}_${entry.className}_${entry.subjectName}_$idx",
                                type = HomeScheduleType.EXAM,
                                titleEn = "${sched.title} • Class ${entry.className}",
                                titleHi = "${sched.title} • कक्षा ${entry.className}",
                                subtitleEn = entry.subjectName,
                                subtitleHi = entry.subjectName,
                                timeLabel = "${entry.startTime}–${entry.endTime}".trim('–'),
                                testTag = "home_schedule_exam_$idx"
                            )
                        )
                    }
            }
            // PTM today
            if (permissions.canOpenRemarksPtm && activeSchoolDocId.isNotBlank()) {
                parentMeetings
                    .filter { it.schoolId == activeSchoolDocId && it.dateIso == todayIso }
                    .take(4)
                    .forEachIndexed { idx, ptm ->
                        add(
                            HomeScheduleItem(
                                id = "ptm_${ptm.id}",
                                type = HomeScheduleType.PTM,
                                titleEn = ptm.title,
                                titleHi = ptm.title,
                                subtitleEn = "${ptm.scopeLabel} • ${ptm.totalCalledCount} parent(s)",
                                subtitleHi = "${ptm.scopeLabel} • ${ptm.totalCalledCount} अभिभावक",
                                timeLabel = ptm.timeLabel,
                                testTag = "home_schedule_ptm_$idx"
                            )
                        )
                    }
            }
            // Exam duties today
            val relevantDuties = when {
                roleMode == HomeRoleMode.TEACHER || permissions.hasLinkedTeacher ->
                    ownExamDuties.filter { it.dateIso == todayIso }
                permissions.canViewExams ->
                    examDuties.filter { it.schoolId == activeSchoolDocId && it.dateIso == todayIso }
                else -> emptyList()
            }
            relevantDuties.take(5).forEachIndexed { idx, duty ->
                val resolvedTeacher = entityLookup.resolveTeacher(duty.teacherId, duty.teacherName, duty.teacherUid)
                add(
                    HomeScheduleItem(
                        id = "duty_${duty.id}",
                        type = HomeScheduleType.EXAM_DUTY,
                        titleEn = "${duty.examTitle} • ${duty.roomName}",
                        titleHi = "${duty.examTitle} • ${duty.roomName}",
                        subtitleEn = "Invigilator: ${resolvedTeacher.displayNameWithStatus}",
                        subtitleHi = "कक्ष निरीक्षक: ${resolvedTeacher.displayNameWithStatus}",
                        timeLabel = "${duty.startTime}–${duty.endTime}".trim('–'),
                        testTag = "home_schedule_duty_$idx"
                    )
                )
            }
            // Substitutions today
            if (permissions.canViewTimetable && activeSchoolDocId.isNotBlank()) {
                val subNeeds = SubstitutionEngine.computeDailySubstitutionNeeds(
                    date = todayIso,
                    session = session,
                    schoolIdFilter = activeSchoolDocId,
                    teachers = teachers,
                    leaves = teacherLeaves,
                    timetableCellsInSession = timetableCells,
                    substitutions = substitutions,
                    periodStructuresBySchool = periodStructuresBySchool,
                    classAssignments = classAssignments,
                    schoolNamesById = schoolNamesByDocId
                )
                subNeeds.take(5).forEachIndexed { idx, need ->
                    val absentName = entityLookup.resolveTeacher(need.absentTeacherId, need.absentTeacherName).displayNameWithStatus
                    val assignedSub = need.existingSubstitution
                    val subInfoEn = if (assignedSub != null) {
                        val subTeacher = entityLookup.resolveTeacher(assignedSub.substituteTeacherId, assignedSub.substituteTeacherName).displayNameWithStatus
                        "$subTeacher covering for $absentName"
                    } else {
                        "Needs substitute for $absentName"
                    }
                    val subInfoHi = if (assignedSub != null) {
                        val subTeacher = entityLookup.resolveTeacher(assignedSub.substituteTeacherId, assignedSub.substituteTeacherName).displayNameWithStatus
                        "$absentName की जगह $subTeacher"
                    } else {
                        "$absentName के लिए प्रतिस्थापन बाकी"
                    }
                    add(
                        HomeScheduleItem(
                            id = "sub_${need.className}_${need.section}_${need.slotId}_$idx",
                            type = HomeScheduleType.SUBSTITUTION,
                            titleEn = "Class ${need.className}-${need.section} • ${need.subjectName}",
                            titleHi = "कक्षा ${need.className}-${need.section} • ${need.subjectName}",
                            subtitleEn = subInfoEn,
                            subtitleHi = subInfoHi,
                            timeLabel = need.slotLabel,
                            testTag = "home_schedule_sub_$idx"
                        )
                    )
                }
            }
        }

        // 6. Recent Activity (Last 5 receipts + Last 5 added students, resolved via EntityLookup)
        val recentReceipts = if (permissions.canViewFees && activeSchoolDocId.isNotBlank()) {
            activeSchoolReceiptsAllSessions
                .filter { !it.isCancelled }
                .sortedWith(
                    compareByDescending<FeeReceiptRecord> { it.issuedAtMs }
                        .thenByDescending { it.receiptDateIso }
                        .thenByDescending { it.sequenceNo }
                )
                .take(5)
                .map { r ->
                    val resolved = entityLookup.resolveStudent(
                        studentIdOrKey = r.studentId,
                        storedName = r.studentName,
                        storedClassName = r.className,
                        storedSection = r.section,
                        storedRollNo = r.rollNo,
                        storedAdmNo = r.studentAdmNo
                    )
                    HomeRecentReceiptItem(
                        receipt = r,
                        resolvedStudentName = resolved.displayNameWithStatus,
                        resolvedClassSection = resolved.classSectionLabel.ifBlank { "${r.className}-${r.section}" }
                    )
                }
        } else {
            emptyList()
        }

        val recentStudents = if (permissions.canViewStudents || permissions.canViewStudentRegister) {
            activeStudents
                .sortedWith(
                    compareByDescending<StudentEntity> { it.admissionDate }
                        .thenByDescending { it.id }
                )
                .take(5)
                .map { st ->
                    val docId = studentDocIdByLongId[st.id]?.takeIf { it.isNotBlank() } ?: "stu_${st.id}"
                    val cls = entityLookup.resolveClassForStudent(st)
                    HomeRecentStudentItem(
                        student = st,
                        studentDocId = docId,
                        resolvedClassSection = cls.classSectionLabel.ifBlank { "${st.className}-${st.section}" }
                    )
                }
        } else {
            emptyList()
        }

        // Teacher Class Diary completion today for their class-teacher sections
        val teacherCtSections = ownTeacherScope?.classTeacherSections.orEmpty()
        val diaryWrittenCount = if (teacherCtSections.isNotEmpty()) {
            teacherCtSections.count { key ->
                val parts = key.split("|")
                if (parts.size < 3) false
                else classDiaryEntries.any { entry ->
                    entry.schoolId == parts[0] &&
                        entry.dateIso == todayIso &&
                        aliasSet.classesMatch(entry.className, parts[1]) &&
                        aliasSet.sectionsMatch(entry.section, parts[2], parts[1])
                }
            }
        } else 0

        return HomeDailyWorkSnapshot(
            dateIso = todayIso,
            roleMode = roleMode,
            isEmptySchool = isEmptySchool,
            hasClassesInSchool = schoolClassesForActiveSchool.isNotEmpty(),
            hasFeeStructureInSchool = hasFeeStructure,
            activeStudentCount = activeStudents.size,
            kpi = kpi,
            availableShortcuts = allowedShortcutsFor(permissions),
            defaultShortcuts = defaultShortcutsFor(roleMode, permissions),
            attentionItems = attentionItems,
            todayScheduleItems = todayScheduleItems,
            recentReceipts = recentReceipts,
            recentStudents = recentStudents,
            feeClerkUnsentQueueCount = feeFollowUpQueue.size,
            feeClerkUnsentQueueRs = feeFollowUpQueue.sumOf { it.dueAmount },
            diaryWrittenCountForTeacher = diaryWrittenCount,
            diaryTotalCountForTeacher = teacherCtSections.size
        )
    }
}
