package com.example.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.TermAttendanceRecalcItem
import com.example.domain.AppModule
import com.example.domain.ClassSectionAssignment
import com.example.domain.DayCalendarStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolCalendarEngine
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.TeacherAttendanceEngine
import com.example.domain.TeacherAttendanceRecord
import com.example.domain.TeacherAttendanceStatus
import com.example.domain.TeacherProfile
import com.example.domain.WorkingDayExceptionEntry
import com.example.domain.WorkloadReportEngine
import com.example.domain.WorkloadReportPeriodMode
import com.example.util.DailyAttendancePdfBundle
import com.example.util.LowAttendancePdfBundle
import com.example.util.MonthlyRegisterPdfBundle
import com.example.util.PdfExportHelper
import com.example.util.StudentAttendancePdfGenerator
import com.example.util.StudentSummaryRangePdfBundle
import com.example.util.TeacherAttendanceMonthlyPrintBundle
import com.example.util.TeacherAttendancePdfGenerator
import com.example.util.WorkloadReportPdfGenerator
import com.example.util.WorkloadReportPrintBundle
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// =========================================================================
// PHASE 7: TEACHER SCOPES SYNC, REPORT CARD LINKS, WORKLOAD & ATTENDANCE
// =========================================================================
internal fun SchoolViewModel.syncTeacherScopesAndClassTeachers(
    teachers: List<TeacherProfile>,
    assignments: List<ClassSectionAssignment>,
    onlySchoolId: String? = null
) {
    val state = uiState.value
    val canSyncScopes = state.isAdmin || state.canEdit(AppModule.TEACHERS) || state.canManageMembers()
    if (canSyncScopes) {
        val scopes = TeacherWorkloadAccessEvaluator.buildTeacherScopes(teachers, assignments)
        val removedUids = state.allTeacherScopes.keys - scopes.keys
        teacherAttendanceRepo.syncTeacherScopes(orgId, scopes, removedUids)
    }
    val targetSchoolIds = if (!onlySchoolId.isNullOrBlank()) {
        listOf(onlySchoolId)
    } else {
        state.schoolRecordsByDocId.keys.toList()
    }
    for (schId in targetSchoolIds) {
        if (schId in state.schoolRecordsByDocId) {
            val namesMap = TeacherWorkloadAccessEvaluator.buildClassTeacherNamesBySection(schId, teachers, assignments)
            academicRepo.updateSchoolClassTeacherNames(orgId, schId, namesMap)
        }
    }
}

fun SchoolViewModel.focusSchoolClassSection(schoolDocId: String, className: String, section: String) {
    val state = uiState.value
    val targetSchool = state.schoolRecordsByDocId[schoolDocId]
    val schoolLongId = targetSchool?.stableId ?: state.activeSchool.id
    _filter.value = _filter.value.copy(
        schoolId = schoolLongId,
        className = className,
        section = section.trim().uppercase().ifBlank { "A" },
        selectedStudentId = null
    )
}

fun SchoolViewModel.updateSchoolReportCardLinks(
    schoolId: Long,
    printClassTeacherNameOnReports: Boolean,
    checkReportCardsReadyBeforeBatch: Boolean,
    openExamsForTeachers: List<String>
) {
    if (!uiState.value.canEdit(AppModule.SETTINGS)) {
        emitMessage("You do not have permission to change school report settings.")
        return
    }
    val rec = activeSchoolRecord(schoolId) ?: return
    academicRepo.updateSchoolReportCardLinks(
        orgId = orgId,
        schoolDocId = rec.docId,
        schoolName = rec.name,
        printClassTeacherNameOnReports = printClassTeacherNameOnReports,
        checkReportCardsReadyBeforeBatch = checkReportCardsReadyBeforeBatch,
        openExamsForTeachers = openExamsForTeachers
    ).onSuccess {
        emitMessage("Saved report card links & open exams for ${rec.name}")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Could not save school report settings."))
    }
}

fun SchoolViewModel.saveTeacherAttendance(
    schoolDocId: String,
    dateIso: String,
    teacher: TeacherProfile,
    status: TeacherAttendanceStatus,
    note: String = "",
    linkedLeaveId: String = ""
) {
    if (!uiState.value.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable edit access is required to mark teacher attendance.")
        return
    }
    if (status == TeacherAttendanceStatus.UNMARKED) return
    val docId = TeacherAttendanceRecord.makeDocId(dateIso, schoolDocId, teacher.id)
    val exists = uiState.value.teacherAttendanceRecords.any { it.id == docId }
    val record = TeacherAttendanceRecord(
        id = docId,
        date = dateIso,
        schoolId = schoolDocId,
        teacherId = teacher.id,
        teacherName = teacher.name,
        status = status,
        note = note,
        linkedLeaveId = linkedLeaveId
    )
    teacherAttendanceRepo.saveTeacherAttendance(orgId, record, exists)
        .onSuccess {
            upsertHistoricalTeacherAttendanceRecord(record)
            emitMessage("${teacher.name}: ${status.label} ($dateIso)")
        }
        .onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Could not save attendance."))
        }
}

fun SchoolViewModel.markTeacherAbsentAndCreateLeave(
    schoolDocId: String,
    dateIso: String,
    teacher: TeacherProfile,
    onReadyForSubstitutions: (String) -> Unit
) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable edit access is required to create leave and manage substitutions.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { orgRepo.currentEditorName() }
        ?: orgRepo.currentEditorName()
    val leave = TeacherAttendanceEngine.buildApprovedLeaveFromAttendanceAbsence(
        teacher = teacher,
        dateIso = dateIso,
        actorUid = currentUserId,
        actorName = actorName
    )
    leavesSubsRepo.saveTeacherLeave(
        orgId = orgId,
        leave = leave,
        existsInCloud = false,
        editorName = actorName,
        auditAction = "TEACHER_LEAVE_CREATED_FROM_ATTENDANCE"
    )
        .onSuccess { leaveId ->
            saveTeacherAttendance(
                schoolDocId = schoolDocId,
                dateIso = dateIso,
                teacher = teacher,
                status = TeacherAttendanceStatus.ABSENT,
                note = "Approved leave created from daily attendance",
                linkedLeaveId = leaveId
            )
            emitMessage("Created approved leave for ${teacher.name} on $dateIso")
            onReadyForSubstitutions(dateIso)
        }
        .onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Could not create leave for ${teacher.name}."))
        }
}

fun SchoolViewModel.generateWorkloadReportPdf(
    referenceDateIso: String,
    periodMode: WorkloadReportPeriodMode,
    schoolIdFilter: String?,
    teacherIdFilter: String?
) {
    val state = uiState.value
    val rows = state.computeWorkloadReport(
        referenceDateIso = referenceDateIso,
        schoolIdFilter = schoolIdFilter,
        teacherIdFilter = teacherIdFilter
    )
    val headerSchool = if (!schoolIdFilter.isNullOrBlank()) {
        state.schoolRecordsByDocId[schoolIdFilter]?.toSchoolEntity() ?: state.activeSchool
    } else {
        state.activeSchool.copy(
            name = state.activeOrg?.name?.ifBlank { state.activeSchool.name } ?: state.activeSchool.name
        )
    }
    val scopeTitle = if (!schoolIdFilter.isNullOrBlank()) {
        state.schoolNameByDocId(schoolIdFilter)
    } else {
        "All Schools (${state.schools.size})"
    }
    val bundle = WorkloadReportPrintBundle(
        headerSchool = headerSchool,
        scopeTitle = scopeTitle,
        session = state.filter.session,
        referenceDateIso = referenceDateIso,
        periodMode = periodMode,
        rows = rows
    )
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Workload Report • $scopeTitle",
        statusLabel = "Generating A4 Landscape Workload Report PDF…",
        isLandscape = true
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = WorkloadReportPdfGenerator.generateWorkloadPdf(appContext, bundle)
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = "Ready ($totalPages page(s), A4 Landscape)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Workload Report PDF"
            )
        }
    }
}

fun SchoolViewModel.exportWorkloadCsvToUri(
    destinationUri: Uri,
    referenceDateIso: String,
    periodMode: WorkloadReportPeriodMode,
    schoolIdFilter: String?,
    teacherIdFilter: String?
) {
    val state = uiState.value
    val rows = state.computeWorkloadReport(referenceDateIso, schoolIdFilter, teacherIdFilter)
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val csv = WorkloadReportEngine.buildWorkloadCsv(rows, periodMode, referenceDateIso)
            PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        emitMessage(if (ok) "Exported Workload Report CSV (${rows.size} teacher(s))" else "Could not export Workload CSV")
    }
}

fun SchoolViewModel.generateMonthlyTeacherAttendancePdf(
    schoolDocId: String,
    year: Int,
    month1Based: Int,
    monthLabel: String
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val rows = state.buildMonthlyTeacherAttendance(schoolDocId, year, month1Based)
    val bundle = TeacherAttendanceMonthlyPrintBundle(
        school = school,
        session = state.filter.session,
        monthLabel = monthLabel,
        year = year,
        month1Based = month1Based,
        rows = rows
    )
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Teacher Attendance • $monthLabel",
        statusLabel = "Generating A4 Portrait Attendance Summary PDF…",
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = TeacherAttendancePdfGenerator.generateMonthlyAttendancePdf(appContext, bundle)
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = "Ready ($totalPages page(s), A4 Portrait)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Attendance Summary PDF"
            )
        }
    }
}

// =========================================================================
// PHASE 8: STUDENT ATTENDANCE, SCHOOL CALENDAR, TERM AUTO-FILL & PDF/CSV
// =========================================================================
fun SchoolViewModel.saveSchoolCalendar(calendar: SchoolCalendarConfig, onSaved: () -> Unit = {}) {
    val state = uiState.value
    if (!state.canEditSchoolCalendar(calendar.schoolId)) {
        emitMessage("Only the Owner or Settings/Attendance editors can update the school calendar.")
        return
    }
    val validationError = SchoolCalendarEngine.validateTermDates(
        session = calendar.session,
        term1Start = calendar.term1StartDate,
        term1End = calendar.term1EndDate,
        term2Start = calendar.term2StartDate,
        term2End = calendar.term2EndDate
    )
    if (validationError != null) {
        emitMessage(validationError)
        return
    }
    if (calendar.workingDays.isEmpty()) {
        emitMessage("Select at least one working weekday.")
        return
    }
    val existsInCloud = state.hasSavedCalendarForSchool(calendar.schoolId, calendar.session)
    studentAttendanceRepo.saveSchoolCalendar(orgId, calendar, existsInCloud)
        .onSuccess {
            val patchedState = uiState.value.copy(
                schoolCalendars = uiState.value.schoolCalendars.filterNot {
                    it.schoolId == calendar.schoolId && it.session.equals(calendar.session, ignoreCase = true)
                } + calendar
            )
            scheduleDebouncedSchoolCalendarRepublish(
                schoolDocId = calendar.schoolId,
                trigger = com.example.domain.ChildSummaryTrigger.CALENDAR_EXAM,
                stateOverride = patchedState
            )
            emitMessage("Saved school calendar for ${calendar.session}")
            onSaved()
        }
        .onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to save school calendar."))
        }
}

fun SchoolViewModel.addWorkingDayException(
    schoolDocId: String,
    dateIso: String,
    note: String = "Declared working day"
) {
    val state = uiState.value
    if (!state.canEditSchoolCalendar(schoolDocId)) {
        emitMessage("Only the Owner or Settings editors can add a working day exception.")
        return
    }
    val cal = state.calendarForSchool(schoolDocId, state.filter.session)
    val updatedExceptions = (cal.workingDayExceptions.filterNot { it.date == dateIso } +
        WorkingDayExceptionEntry(
            id = "wex_${dateIso.replace("-", "_")}",
            date = dateIso,
            note = note.trim().ifBlank { "Working day override" }
        ))
        .sortedBy { it.date }
    saveSchoolCalendar(cal.copy(workingDayExceptions = updatedExceptions))
}

fun SchoolViewModel.saveDailyStudentAttendance(
    schoolDocId: String,
    className: String,
    section: String,
    dateIso: String,
    entries: Map<String, StudentAttendanceEntry>,
    onSaved: () -> Unit = {}
) {
    val state = uiState.value
    val todayIso = LeaveSubDateUtils.todayIso()
    val daysBackLimit = state.schoolRecordsByDocId[schoolDocId]?.classTeacherAttendanceEditDaysBack
        ?: StudentAttendanceAccessEvaluator.DEFAULT_CLASS_TEACHER_DAYS_BACK

    val dateAccessError = StudentAttendanceAccessEvaluator.validateEditDateLimit(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section,
        targetDateIso = dateIso,
        todayIso = todayIso,
        classTeacherDaysBackLimit = daysBackLimit
    )
    if (dateAccessError != null) {
        emitMessage(dateAccessError)
        return
    }

    val cal = state.calendarForSchool(schoolDocId, state.filter.session)
    val dayStatus = SchoolCalendarEngine.dayStatus(cal, dateIso)
    if (dayStatus is DayCalendarStatus.NonWorking) {
        emitMessage("Blocked: ${dayStatus.reasonTitle}. Use Owner exception if school was open.")
        return
    }

    val normSec = section.trim().uppercase().ifBlank { "A" }
    val docId = StudentAttendanceSheet.makeDocId(schoolDocId, state.filter.session, className, normSec, dateIso)
    val existingSheet = state.studentAttendanceSheets.firstOrNull { it.id == docId }

    val studentsByDocId = state.allStudents.mapNotNull { st ->
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank()) null else sid to st
    }.toMap()

    // M7: Block marking/editing attendance for Left or TC-issued students while keeping historical sheets readable.
    val tcIndex = com.example.domain.StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    val leftEditedNames = entries.keys.mapNotNull { sid ->
        val st = studentsByDocId[sid] ?: return@mapNotNull null
        val prevStatus = existingSheet?.entries?.get(sid)?.status
        val newStatus = entries[sid]?.status
        val isChanged = prevStatus != newStatus
        if (isChanged && !com.example.domain.StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
            st.name
        } else {
            null
        }
    }
    if (leftEditedNames.isNotEmpty()) {
        val isHi = state.phase10HindiLabels
        val msg = if (isHi) {
            "विद्यालय छोड़ चुके (Left / TC) छात्र की उपस्थिति दर्ज नहीं की जा सकती: ${leftEditedNames.take(2).joinToString(", ")}"
        } else {
            "Cannot mark attendance for Left / TC-issued student(s): ${leftEditedNames.take(2).joinToString(", ")}"
        }
        feedbackController.showError(msg)
        return
    }

    val changes = StudentAttendanceEngine.computeEditChanges(existingSheet, entries, studentsByDocId)
    val writeEditLog = StudentAttendanceEngine.shouldWritePostDayEditLog(
        sheetDateIso = dateIso,
        todayIso = todayIso,
        sheetAlreadyExisted = existingSheet != null,
        changes = changes
    )

    val sheet = StudentAttendanceSheet(
        id = docId,
        schoolId = schoolDocId,
        session = state.filter.session,
        className = className,
        section = normSec,
        date = dateIso,
        entries = entries
    ).withRecomputedCounts()

    studentAttendanceRepo.saveStudentAttendanceSheet(
        orgId = orgId,
        sheet = sheet,
        existsInCloud = existingSheet != null,
        writeEditLog = writeEditLog,
        changes = changes
    ).onSuccess {
        didSaveDailyAttendanceInCurrentVisit = true
        upsertHistoricalStudentAttendanceSheet(sheet)
        val patchedState = uiState.value.copy(
            studentAttendanceSheets = uiState.value.studentAttendanceSheets.filterNot { it.id == sheet.id } + sheet
        )
        scheduleChildSummarySyncForClass(
            schoolDocId = schoolDocId,
            session = state.filter.session,
            className = className,
            section = normSec,
            trigger = com.example.domain.ChildSummaryTrigger.ATTENDANCE,
            stateOverride = patchedState
        )
        val pTotal = sheet.presentCount + sheet.lateCount
        emitMessage("Saved Class $className-$normSec ($dateIso): $pTotal Present, ${sheet.absentCount} Absent")
        onSaved()
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Unable to save daily student attendance."))
    }
}

fun SchoolViewModel.updateSchoolAttendanceSettings(
    schoolDocId: String,
    autoFillReportAttendance: Boolean,
    classTeacherDaysBack: Int
) {
    val state = uiState.value
    if (!state.canEdit(AppModule.SETTINGS) && !state.isAdmin) {
        emitMessage("Settings edit access is required to change attendance preferences.")
        return
    }
    val schName = state.schoolRecordsByDocId[schoolDocId]?.name ?: state.activeSchool.name
    academicRepo.updateSchoolAttendanceSettings(
        orgId = orgId,
        schoolDocId = schoolDocId,
        schoolName = schName,
        autoFillReportAttendance = autoFillReportAttendance,
        classTeacherAttendanceEditDaysBack = classTeacherDaysBack
    ).onSuccess {
        emitMessage("Saved student attendance settings for $schName")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Could not save student attendance settings."))
    }
}

fun SchoolViewModel.recalculateStudentTermAttendance(studentId: Long, termNo: Int) {
    val (stuDocId, student) = studentDocIdByLongId[studentId] ?: return
    val rec = activeSchoolRecord(student.schoolId) ?: return
    val state = uiState.value
    val canRecalc = state.canEditSectionAttendance(rec.docId, student.className, student.section) ||
        state.canEditCoScholasticFor(student)
    if (!canRecalc) {
        emitMessage("You do not have permission to recalculate attendance for ${student.className}-${student.section}.")
        return
    }
    val comp = state.computeStudentTermAttendance(studentId, termNo)
    val existing = state.termInfoForStudent(studentId, termNo)
    val tiDocId = OrgAcademicRepository.makeTermInfoDocId(stuDocId, termNo)
    val item = TermAttendanceRecalcItem(
        studentDocId = stuDocId,
        termNo = termNo,
        daysPresent = comp.roundedDaysPresent,
        workingDays = comp.totalWorkingDays,
        existsInCloud = tiDocId in existingTermInfoDocIds,
        existingRemarks = existing?.remarks.orEmpty(),
        existingPromotedTo = existing?.promotedTo.orEmpty(),
        existingReportDate = existing?.reportDate.orEmpty()
    )
    academicRepo.recalculateTermAttendanceBatch(orgId, rec.docId, listOf(item))
        .onSuccess {
            emitMessage("Recalculated Term-$termNo for ${student.name}: ${comp.roundedDaysPresent}/${comp.totalWorkingDays}")
        }
        .onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to recalculate attendance."))
        }
}

fun SchoolViewModel.recalculateSectionTermAttendance(
    schoolDocId: String,
    className: String,
    section: String,
    termNo: Int
) {
    val state = uiState.value
    val canRecalc = state.canEditSectionAttendance(schoolDocId, className, section) ||
        state.canEditCoScholasticForSection(className, section)
    if (!canRecalc) {
        emitMessage("You do not have permission to recalculate attendance for Class $className-$section.")
        return
    }
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val aliases = state.aliasSetForSchool(schoolDocId)
    val secStudents = state.allStudents.filter {
        it.schoolId == schLongId &&
            it.session == state.filter.session &&
            !com.example.domain.StudentLifecycle.isArchived(it) &&
            aliases.classesMatch(it.className, className) &&
            aliases.sectionsMatch(it.section, section, className)
    }
    val updates = secStudents.mapNotNull { st ->
        val stuDocId = state.studentDocIdFor(st.id)
        if (stuDocId.isBlank()) return@mapNotNull null
        val comp = state.computeStudentTermAttendance(st.id, termNo)
        val existing = state.termInfoForStudent(st.id, termNo)
        val tiDocId = OrgAcademicRepository.makeTermInfoDocId(stuDocId, termNo)
        TermAttendanceRecalcItem(
            studentDocId = stuDocId,
            termNo = termNo,
            daysPresent = comp.roundedDaysPresent,
            workingDays = comp.totalWorkingDays,
            existsInCloud = tiDocId in existingTermInfoDocIds,
            existingRemarks = existing?.remarks.orEmpty(),
            existingPromotedTo = existing?.promotedTo.orEmpty(),
            existingReportDate = existing?.reportDate.orEmpty()
        )
    }
    if (updates.isEmpty()) {
        emitMessage("No students found in Class $className-$section.")
        return
    }
    academicRepo.recalculateTermAttendanceBatch(orgId, schoolDocId, updates)
        .onSuccess { count ->
            emitMessage("Recalculated Term-$termNo attendance from daily records for $count student(s)")
        }
        .onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to recalculate section attendance."))
        }
}

fun SchoolViewModel.dismissAttendanceConflictNotices() {
    studentAttendanceRepo.clearConflictNotices()
}

fun SchoolViewModel.generateDailyAttendancePdf(
    schoolDocId: String,
    className: String,
    section: String,
    dateIso: String
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val normSec = section.trim().uppercase().ifBlank { "A" }
    val students = state.allStudents
        .filter {
            it.schoolId == schLongId &&
                it.session == state.filter.session &&
                !com.example.domain.StudentLifecycle.isArchived(it) &&
                it.className.equals(className, ignoreCase = true) &&
                it.section.equals(normSec, ignoreCase = true)
        }
        .mapNotNull { st ->
            val docId = state.studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
    val sheetId = StudentAttendanceSheet.makeDocId(schoolDocId, state.filter.session, className, normSec, dateIso)
    val sheet = state.studentAttendanceSheets.firstOrNull { it.id == sheetId }
    val cal = state.calendarForSchool(schoolDocId, state.filter.session)
    val bundle = DailyAttendancePdfBundle(
        school = school,
        session = state.filter.session,
        className = className,
        section = normSec,
        dateIso = dateIso,
        classTeacherName = state.classTeacherNameForSection(schoolDocId, className, normSec),
        dayStatus = SchoolCalendarEngine.dayStatus(cal, dateIso),
        students = students,
        sheet = sheet
    )
    launchAttendancePdfJob(
        title = "Daily Attendance • $className-$normSec ($dateIso)",
        isLandscape = false
    ) {
        StudentAttendancePdfGenerator.generateDailyAttendancePdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateMonthlyRegisterPdf(
    schoolDocId: String,
    className: String,
    section: String,
    year: Int,
    month1Based: Int,
    monthLabel: String
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val normSec = section.trim().uppercase().ifBlank { "A" }
    val students = state.allStudents
        .filter {
            it.schoolId == schLongId &&
                it.session == state.filter.session &&
                !com.example.domain.StudentLifecycle.isArchived(it) &&
                it.className.equals(className, ignoreCase = true) &&
                it.section.equals(normSec, ignoreCase = true)
        }
        .mapNotNull { st ->
            val docId = state.studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
    val prefix = String.format(java.util.Locale.US, "%04d-%02d-", year, month1Based)
    val sheetsByDate = state.studentAttendanceSheets
        .filter {
            it.schoolId == schoolDocId &&
                it.session.equals(state.filter.session, ignoreCase = true) &&
                it.className.equals(className, ignoreCase = true) &&
                it.section.equals(normSec, ignoreCase = true) &&
                it.date.startsWith(prefix)
        }
        .associateBy { it.date }
    val bundle = MonthlyRegisterPdfBundle(
        school = school,
        session = state.filter.session,
        className = className,
        section = normSec,
        year = year,
        month1Based = month1Based,
        monthLabel = monthLabel,
        classTeacherName = state.classTeacherNameForSection(schoolDocId, className, normSec),
        calendar = state.calendarForSchool(schoolDocId, state.filter.session),
        students = students,
        sheetsByDate = sheetsByDate
    )
    launchAttendancePdfJob(
        title = "Monthly Register • $className-$normSec ($monthLabel)",
        isLandscape = true
    ) {
        StudentAttendancePdfGenerator.generateMonthlyRegisterPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateStudentAttendanceSummaryPdf(
    schoolDocId: String,
    className: String,
    section: String,
    startDate: String,
    endDate: String
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val normSec = section.trim().uppercase().ifBlank { "A" }
    val rows = state.computeSectionRangeSummary(schoolDocId, className, normSec, startDate, endDate)
    val cal = state.calendarForSchool(schoolDocId, state.filter.session)
    val workingDays = SchoolCalendarEngine.countWorkingDaysInRange(cal, startDate, endDate).workingDays
    val bundle = StudentSummaryRangePdfBundle(
        school = school,
        session = state.filter.session,
        scopeTitle = "Class $className-$normSec",
        startDateIso = startDate,
        endDateIso = endDate,
        calendarWorkingDays = workingDays,
        rows = rows
    )
    launchAttendancePdfJob(
        title = "Attendance Summary • $className-$normSec",
        isLandscape = false
    ) {
        StudentAttendancePdfGenerator.generateStudentSummaryPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateLowAttendancePdf(
    schoolDocId: String,
    classNameFilter: String?,
    sectionFilter: String?,
    startDate: String,
    endDate: String,
    thresholdPercent: Int
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val rows = state.computeLowAttendanceRows(
        schoolDocIdFilter = schoolDocId,
        classNameFilter = classNameFilter,
        sectionFilter = sectionFilter,
        startDate = startDate,
        endDate = endDate,
        thresholdPercent = thresholdPercent
    )
    val scopeTitle = if (!classNameFilter.isNullOrBlank()) {
        val secPart = if (!sectionFilter.isNullOrBlank()) "-$sectionFilter" else ""
        "Class $classNameFilter$secPart"
    } else {
        "Whole School"
    }
    val bundle = LowAttendancePdfBundle(
        school = school,
        session = state.filter.session,
        scopeTitle = scopeTitle,
        startDateIso = startDate,
        endDateIso = endDate,
        thresholdPercent = thresholdPercent.toDouble(),
        rows = rows
    )
    launchAttendancePdfJob(
        title = "Low Attendance (<$thresholdPercent%) • $scopeTitle",
        isLandscape = false
    ) {
        StudentAttendancePdfGenerator.generateLowAttendancePdf(appContext, bundle)
    }
}

fun SchoolViewModel.exportLowAttendanceCsvToUri(
    destinationUri: Uri,
    schoolDocId: String,
    classNameFilter: String?,
    sectionFilter: String?,
    startDate: String,
    endDate: String,
    thresholdPercent: Int
) {
    val state = uiState.value
    val rows = state.computeLowAttendanceRows(
        schoolDocIdFilter = schoolDocId,
        classNameFilter = classNameFilter,
        sectionFilter = sectionFilter,
        startDate = startDate,
        endDate = endDate,
        thresholdPercent = thresholdPercent
    )
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val csv = StudentAttendanceEngine.buildLowAttendanceCsv(rows, thresholdPercent, startDate, endDate)
            PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        emitMessage(if (ok) "Exported Low Attendance CSV (${rows.size} student(s))" else "Could not export Low Attendance CSV")
    }
}

private fun SchoolViewModel.launchAttendancePdfJob(
    title: String,
    isLandscape: Boolean,
    generator: () -> File
) {
    val orientLabel = if (isLandscape) "A4 Landscape" else "A4 Portrait"
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = "Generating $orientLabel PDF…",
        isLandscape = isLandscape
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = generator()
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = "Ready ($totalPages page(s), $orientLabel)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Attendance PDF"
            )
        }
    }
}
