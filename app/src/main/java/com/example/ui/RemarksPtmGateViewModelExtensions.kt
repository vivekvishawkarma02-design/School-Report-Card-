package com.example.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.GatePassRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentMeetingRecord
import com.example.domain.PtmCallStatus
import com.example.domain.PtmStudentSuggestion
import com.example.domain.RemarksGateAccessEvaluator
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultAnalysisScopedData
import com.example.domain.SchoolRemarkCategoryConfig
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentRemarkRecord
import com.example.domain.VisitorEntryRecord
import com.example.util.GatePassA5PdfRequest
import com.example.util.PdfExportHelper
import com.example.util.PtmSummaryPdfRequest
import com.example.util.RemarksPtmGatePdfGenerator
import com.example.util.StudentRemarkSummaryPdfRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.design.formatIstTimeHhMm12h
import java.io.File
import java.util.Locale

// =============================================================================
// REMARKS, PTM & GATE PASS VIEWMODEL EXTENSIONS:
// 1. STUDENT REMARKS (Sensitive visibility, cancel-with-reason + audit log,
//    follow-ups due, printable A4 summary for Owner/Admins only)
// 2. PARENT MEETINGS (PTM) (Smart suggestions from Result Analysis & Attendance,
//    per-student status/notes/decisions, WhatsApp invite, A4 PTM Summary PDF)
// 3. GATE PASS & VISITOR REGISTER (Authorised pickup persons, offline-safe unique
//    pass numbers, A5 slip PDF, daily gate register + CSV export, optional
//    half-day attendance mark, visitor check-in & one-tap sign-out)
// =============================================================================

private fun SchoolUiState.effectiveRemarksGateActorProfile(
    fallbackUid: String,
    schoolDocId: String
): MemberAccessProfile {
    return accessProfile ?: MemberAccessProfile(
        uid = fallbackUid.ifBlank { "local_owner" },
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = listOf(schoolDocId),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )
}

fun SchoolUiState.resolveStudentDocKey(student: StudentEntity): String =
    studentDocIdFor(student.id).ifBlank { "stu_${student.id}" }

fun SchoolViewModel.canViewStudentRemarksForClassSection(
    schoolDocId: String,
    className: String,
    section: String
): Boolean {
    val state = uiState.value
    if (state.activeOrg == null) return true
    return RemarksGateAccessEvaluator.canViewStudentRemarksForClass(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section
    )
}

fun SchoolViewModel.canEditStudentRemarksForClassSection(
    schoolDocId: String,
    className: String,
    section: String
): Boolean {
    val state = uiState.value
    if (state.activeOrg == null) return true
    return RemarksGateAccessEvaluator.canEditStudentRemarksForClass(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section
    )
}

fun SchoolViewModel.visibleStudentRemarksForActiveSchool(
    schoolDocId: String = uiState.value.activeSchoolDocId
): List<StudentRemarkRecord> {
    val state = uiState.value
    val raw = state.studentRemarks.filter { it.schoolId == schoolDocId }
    if (state.activeOrg == null) return raw
    return RemarksPtmAndGateEngine.filterRemarksForViewer(
        allRemarks = raw,
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId
    )
}

// =============================================================================
// 1. STUDENT REMARKS ACTIONS
// =============================================================================

fun SchoolViewModel.addStudentRemark(
    schoolDocId: String,
    session: String,
    student: StudentEntity,
    dateIso: String,
    category: String,
    note: String,
    followUpDateIso: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Teacher" } ?: "Teacher"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, schoolDocId)
    val studentDocId = state.resolveStudentDocKey(student)
    val normSec = student.section.trim().uppercase(Locale.US).ifBlank { "A" }

    remarksPtmGateRepo.addStudentRemark(
        orgId = orgId,
        schoolId = schoolDocId,
        session = session,
        studentId = studentDocId,
        studentAdmNo = student.admNo,
        studentName = student.name,
        className = student.className,
        section = normSec,
        rollNo = student.rollNo.coerceAtLeast(0),
        dateIso = dateIso,
        category = category,
        note = note,
        followUpDateIso = followUpDateIso,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess { record ->
        val msg = p10Fmt(hi, "{1} के लिए {0} टिप्पणी जोड़ी गई।", "Added {0} remark for {1}.", record.category, record.studentName)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "छात्र टिप्पणी जोड़ी नहीं जा सकी।", "Could not add student remark.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.cancelStudentRemark(
    remark: StudentRemarkRecord,
    reason: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Teacher" } ?: "Teacher"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, remark.schoolId)

    remarksPtmGateRepo.cancelStudentRemark(
        orgId = orgId,
        existing = remark,
        reason = reason,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess {
        val msg = p10Fmt(hi, "{0} की टिप्पणी रद्द की गई (ऑडिट लॉग में दर्ज)।", "Cancelled remark for {0} (recorded in audit log).", remark.studentName)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "टिप्पणी रद्द नहीं हो सकी।", "Could not cancel remark.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.toggleRemarkFollowUpCompleted(
    remark: StudentRemarkRecord,
    completed: Boolean,
    completionNote: String = remark.followUpCompletedNote,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, remark.schoolId)

    remarksPtmGateRepo.markRemarkFollowUpCompleted(
        orgId = orgId,
        existing = remark,
        completed = completed,
        completionNote = completionNote,
        actor = actorProfile,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess {
        val msg = if (completed) {
            p10Fmt(hi, "{0} का फ़ॉलो-अप पूर्ण चिह्नित किया गया।", "Marked follow-up completed for {0}.", remark.studentName)
        } else {
            p10Fmt(hi, "{0} का फ़ॉलो-अप पुनः खोला गया।", "Reopened follow-up for {0}.", remark.studentName)
        }
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "फ़ॉलो-अप स्थिति अपडेट नहीं हो सकी।", "Could not update follow-up status.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.saveSchoolRemarkCategoryConfig(
    config: SchoolRemarkCategoryConfig,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (config.schoolId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, config.schoolId)

    remarksPtmGateRepo.saveSchoolRemarkCategoryConfig(
        orgId = orgId,
        config = config,
        actor = actorProfile,
        actorName = actorName
    ).onSuccess {
        val msg = p10Label(hi, "टिप्पणी श्रेणियाँ और सेटिंग सेव हो गईं।", "Saved remark categories & settings.")
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "टिप्पणी श्रेणियाँ सेव नहीं हो सकीं।", "Could not save remark categories.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.previewStudentRemarkSummaryPdf(
    schoolDocId: String,
    session: String,
    student: StudentEntity?,
    classFilterLabel: String,
    remarks: List<StudentRemarkRecord>,
    configuredCategories: List<String> = uiState.value.remarkCategoryConfigForSchool(schoolDocId).effectiveCategories
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (state.activeOrg != null && !RemarksGateAccessEvaluator.canPrintStudentRemarkSummaryPdf(state.accessProfile, schoolDocId)) {
        emitMessage(p10Label(hi, "छात्र टिप्पणी सारांश PDF केवल संस्था स्वामी प्रिंट कर सकते हैं।", "Only the School Owner can print the Student Remark Summary PDF."))
        return
    }
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val titleTarget = student?.name ?: classFilterLabel.ifBlank { "All Classes" }
    val titleLabel = if (student != null) {
        "Student Remark Summary — ${student.name} (${student.className}-${student.section})"
    } else {
        "Student Remark Summary — $titleTarget"
    }
    val classSectionLabel = if (student != null) {
        "${student.className}-${student.section}"
    } else {
        classFilterLabel.ifBlank { "All Classes" }
    }
    val request = StudentRemarkSummaryPdfRequest(
        school = school,
        session = session,
        titleLabel = titleLabel,
        studentName = student?.name.orEmpty(),
        classSectionLabel = classSectionLabel,
        admissionNo = student?.admNo.orEmpty(),
        remarks = remarks,
        categoryCounts = RemarksPtmAndGateEngine.computeCategoryCounts(remarks, configuredCategories),
        generatedByName = actorName
    )
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = titleLabel,
        statusLabel = p10Label(hi, "A4 छात्र टिप्पणी सारांश PDF बन रही है…", "Generating A4 Student Remark Summary PDF…"),
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = RemarksPtmGatePdfGenerator.generateStudentRemarkSummaryPdf(appContext, request)
                val rendered = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                val preview = rendered.ifEmpty {
                    RemarksPtmGatePdfGenerator.renderStudentRemarkSummaryBitmaps(request)
                }
                val totalPages = PdfExportHelper.countPdfPages(file).takeIf { it > 0 } ?: preview.size.coerceAtLeast(1)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ, A4 पोर्ट्रेट)", "Ready ({0} page(s), A4 Portrait)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "छात्र टिप्पणी सारांश PDF नहीं बन सकी।", "Failed to generate Student Remark Summary PDF")
            )
        }
    }
}

// =============================================================================
// 2. PARENT MEETINGS (PTM) ACTIONS
// =============================================================================

fun SchoolViewModel.computePtmStudentSuggestionsForScope(
    schoolDocId: String,
    session: String,
    className: String,
    section: String
): List<PtmStudentSuggestion> {
    val state = uiState.value
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val cleanClass = className.trim()
    val cleanSec = section.trim().uppercase(Locale.US)
    val isAllClasses = cleanClass.isBlank() || cleanClass.equals("ALL", ignoreCase = true)
    val isAllSections = cleanSec.isBlank() || cleanSec == "ALL"

    val classStudents = state.allStudents.filter { st ->
        st.schoolId == schLongId &&
            st.session == session &&
            com.example.domain.StudentLifecycle.isActive(st) &&
            (isAllClasses || st.className.trim().equals(cleanClass, ignoreCase = true)) &&
            (isAllSections || st.section.trim().ifBlank { "A" }.equals(cleanSec, ignoreCase = true))
    }

    // 1. Weak students from Result Analysis Engine (ALL exams combined, threshold 40%)
    val schoolClasses = state.classesForSchool(schLongId)
    val subjectsByClassSection = linkedMapOf<Pair<String, String>, List<String>>()
    val allowedSectionsByClass = linkedMapOf<String, MutableList<String>>()
    for (st in classStudents) {
        val cName = st.className.trim()
        val sName = st.section.trim().uppercase(Locale.US).ifBlank { "A" }
        allowedSectionsByClass.getOrPut(cName) { mutableListOf() }.let { list ->
            if (sName !in list) list.add(sName)
        }
        val key = cName to sName
        if (!subjectsByClassSection.containsKey(key)) {
            val clsEntity = schoolClasses.firstOrNull { it.name.equals(cName, ignoreCase = true) }
            val subs = if (clsEntity != null) {
                state.subjects.filter { it.classGroupId == clsEntity.classGroupId }.sortedBy { it.sortOrder }.map { it.name }
            } else {
                emptyList()
            }
            subjectsByClassSection[key] = subs
        }
    }
    val studentIds = classStudents.map { it.id }.toSet()
    val scopedData = ResultAnalysisScopedData(
        allowedClasses = allowedSectionsByClass.keys.toList(),
        allowedSectionsByClass = allowedSectionsByClass,
        subjectsByClassSection = subjectsByClassSection,
        scopedStudents = classStudents,
        scopedMarks = state.allMarks.filter { it.studentId in studentIds },
        isTeacherRestricted = false
    )
    val analysisBundle = ResultAnalysisEngine.computeBundle(
        scopedData = scopedData,
        schoolDocId = schoolDocId,
        selectedClass = if (isAllClasses) "ALL" else cleanClass,
        selectedSection = if (isAllSections) "ALL" else cleanSec,
        examFilter = ResultAnalysisExamFilter.ALL,
        weakThresholdPercent = 40
    )

    // 2. Low attendance students (< 75%) from StudentAttendanceEngine
    val schName = state.schoolRecordsByDocId[schoolDocId]?.name ?: state.activeSchool.name
    val studentPairs = classStudents.map { st ->
        state.resolveStudentDocKey(st) to st
    }
    val studentTriples = studentPairs.map { (docId, st) ->
        Triple(schoolDocId, schName, docId to st)
    }
    val calMap = mapOf(schoolDocId to state.calendarForSchool(schoolDocId, session))
    val schoolSheets = state.studentAttendanceSheets.filter {
        it.schoolId == schoolDocId && it.session == session
    }
    val todayIso = LeaveSubDateUtils.todayIso()
    val earliestSheetDate = schoolSheets.minOfOrNull { it.date } ?: "${todayIso.take(4)}-04-01"
    val lowAttendanceRows = StudentAttendanceEngine.buildLowAttendanceList(
        students = studentTriples,
        session = session,
        calendarsBySchool = calMap,
        sheets = schoolSheets,
        startDate = earliestSheetDate,
        endDate = todayIso,
        thresholdPercent = 75,
        schoolIdFilter = schoolDocId,
        classNameFilter = if (isAllClasses) null else cleanClass,
        sectionFilter = if (isAllSections) null else cleanSec
    )

    // 3. Visible remarks for this school
    val visibleRemarks = visibleStudentRemarksForActiveSchool(schoolDocId)

    return RemarksPtmAndGateEngine.buildPtmStudentSuggestions(
        students = studentPairs,
        weakStudents = analysisBundle.weakStudents,
        lowAttendanceRows = lowAttendanceRows,
        visibleRemarks = visibleRemarks,
        classFilter = if (isAllClasses) null else cleanClass,
        sectionFilter = if (isAllSections) null else cleanSec
    )
}

fun SchoolViewModel.saveParentMeeting(
    meeting: ParentMeetingRecord,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (meeting.schoolId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Teacher" } ?: "Teacher"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, meeting.schoolId)
    val isNew = meeting.id.isBlank() || state.parentMeetings.none { it.id == meeting.id }

    remarksPtmGateRepo.saveParentMeeting(
        orgId = orgId,
        meeting = meeting,
        isNew = isNew,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess { saved ->
        val patchedState = uiState.value.copy(
            parentMeetings = uiState.value.parentMeetings.filterNot { it.id == saved.id } + saved
        )
        scheduleDebouncedSchoolCalendarRepublish(
            schoolDocId = saved.schoolId,
            trigger = com.example.domain.ChildSummaryTrigger.CALENDAR_EXAM,
            stateOverride = patchedState
        )
        val msg = p10Fmt(hi, "PTM '{0}' सेव हो गई ({1} छात्र बुलाए गए)।", "Saved PTM '{0}' ({1} student(s) called).", saved.title, saved.entries.size)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "अभिभावक बैठक सेव नहीं हो सकी।", "Could not save Parent Meeting.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.updatePtmStudentOutcome(
    meeting: ParentMeetingRecord,
    studentId: String,
    status: PtmCallStatus,
    discussionNote: String,
    decision: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Teacher" } ?: "Teacher"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, meeting.schoolId)

    remarksPtmGateRepo.updatePtmStudentOutcome(
        orgId = orgId,
        meeting = meeting,
        studentId = studentId,
        status = status,
        discussionNote = discussionNote,
        decision = decision,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess {
        val msg = p10Label(hi, "छात्र का PTM रिकॉर्ड अपडेट हो गया।", "Updated PTM record for student.")
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "PTM परिणाम अपडेट नहीं हो सका।", "Could not update PTM outcome.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.previewPtmSummaryPdf(
    meeting: ParentMeetingRecord
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val school = state.schoolRecordsByDocId[meeting.schoolId]?.toSchoolEntity() ?: state.activeSchool
    val actorName = state.currentMember?.name?.ifBlank { "Teacher" } ?: "Teacher"
    val request = PtmSummaryPdfRequest(
        school = school,
        meeting = meeting,
        generatedByName = actorName
    )
    val title = "PTM Summary • ${meeting.dateIso} (${meeting.scopeLabel})"
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = p10Label(hi, "A4 PTM सारांश PDF बन रही है…", "Generating A4 PTM Summary PDF…"),
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = RemarksPtmGatePdfGenerator.generatePtmSummaryPdf(appContext, request)
                val rendered = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                val preview = rendered.ifEmpty {
                    RemarksPtmGatePdfGenerator.renderPtmSummaryBitmaps(request)
                }
                val totalPages = PdfExportHelper.countPdfPages(file).takeIf { it > 0 } ?: preview.size.coerceAtLeast(1)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ, A4 पोर्ट्रेट)", "Ready ({0} page(s), A4 Portrait)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "PTM सारांश PDF नहीं बन सकी।", "Failed to generate PTM Summary PDF")
            )
        }
    }
}

// =============================================================================
// 3. AUTHORISED PICKUP PERSONS (Stored in Student Register)
// =============================================================================

fun SchoolViewModel.authorizedPickupsForStudent(
    student: StudentEntity,
    schoolDocId: String = uiState.value.activeSchoolDocId
): List<AuthorizedPickupPerson> {
    val state = uiState.value
    val studentDocKey = state.resolveStudentDocKey(student)
    val legacyKey = student.id.toString()
    return state.authorizedPickups.filter {
        it.schoolId == schoolDocId &&
            (it.studentId == studentDocKey || it.studentId == legacyKey)
    }
}

fun SchoolViewModel.saveAuthorizedPickupPerson(
    schoolDocId: String,
    student: StudentEntity,
    personName: String,
    relation: String,
    mobile: String,
    photoBase64: String = "",
    existingId: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank { "Staff" } ?: "Staff"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, schoolDocId)
    val studentDocId = state.resolveStudentDocKey(student)

    val person = AuthorizedPickupPerson(
        id = existingId,
        schoolId = schoolDocId,
        studentId = studentDocId,
        studentAdmNo = student.admNo.trim(),
        studentName = student.name.trim(),
        className = student.className.trim(),
        section = student.section.trim().uppercase(Locale.US).ifBlank { "A" },
        personName = personName.trim(),
        relation = relation.trim(),
        mobile = mobile.trim(),
        photoBase64 = photoBase64
    )

    remarksPtmGateRepo.saveAuthorizedPickupPerson(
        orgId = orgId,
        person = person,
        actor = actorProfile,
        actorName = actorName
    ).onSuccess { saved ->
        val msg = p10Fmt(hi, "{2} के लिए अधिकृत व्यक्ति '{0}' ({1}) सेव हो गया।", "Saved authorised pickup person '{0}' ({1}) for {2}.", saved.personName, saved.relation, saved.studentName)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "अधिकृत पिकअप व्यक्ति सेव नहीं हो सका।", "Could not save authorised pickup person.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.deleteAuthorizedPickupPerson(
    person: AuthorizedPickupPerson,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, person.schoolId)

    remarksPtmGateRepo.deleteAuthorizedPickupPerson(
        orgId = orgId,
        person = person,
        actor = actorProfile
    ).onSuccess {
        val msg = p10Fmt(hi, "'{0}' को अधिकृत पिकअप सूची से हटाया गया।", "Removed '{0}' from authorised pickup list.", person.personName)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "अधिकृत पिकअप व्यक्ति हटाया नहीं जा सका।", "Could not remove authorised pickup person.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

// =============================================================================
// 4. EARLY LEAVE GATE PASS & DAILY GATE REGISTER
// =============================================================================

fun SchoolViewModel.canMarkHalfDayAttendanceFromGatePass(
    schoolDocId: String,
    className: String,
    section: String
): Boolean {
    val state = uiState.value
    if (state.activeOrg == null) return true
    return RemarksGateAccessEvaluator.canMarkHalfDayFromGatePass(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section
    )
}

fun SchoolViewModel.issueEarlyLeaveGatePass(
    schoolDocId: String,
    session: String,
    student: StudentEntity,
    dateIso: String,
    leaveTime: String,
    reason: String,
    pickupFromAuthorizedList: Boolean,
    authorizedPickupPerson: AuthorizedPickupPerson?,
    oneTimePersonName: String,
    oneTimePersonRelation: String,
    oneTimePersonMobile: String,
    oneTimeNote: String,
    guardianPhoneConfirmed: Boolean,
    approvedByName: String,
    markHalfDayAttendance: Boolean,
    autoPreviewPdf: Boolean = true,
    onResult: (Boolean, String, GatePassRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Gate Staff" } ?: "Gate Staff"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, schoolDocId)
    val studentDocId = state.resolveStudentDocKey(student)
    val tcIndex = com.example.domain.StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    if (!com.example.domain.StudentLifecycle.isActive(student, studentDocId = studentDocId, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
        val msg = p10Fmt(
            hi,
            "{0} विद्यालय छोड़ चुके हैं — नया गेट पास जारी नहीं किया जा सकता।",
            "Cannot issue a gate pass for Left / TC-issued student ({0}).",
            student.name
        )
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }
    if (pickupFromAuthorizedList && authorizedPickupPerson != null && !authorizedPickupPerson.active) {
        val msg = p10Label(
            hi,
            "यह अधिकृत व्यक्ति बंद है। कृपया सक्रिय अधिकृत व्यक्ति चुनें।",
            "Selected authorized pickup person is closed. Please choose an active pickup person."
        )
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }
    val normSec = student.section.trim().uppercase(Locale.US).ifBlank { "A" }

    val existingPassNumbers = state.gatePasses
        .filter { it.schoolId == schoolDocId && it.session == session }
        .map { it.passNumber }

    val uniquePassNumber = RemarksPtmAndGateEngine.generateUniqueGatePassNumber(
        schoolId = schoolDocId,
        session = session,
        dateIso = dateIso,
        deviceOrActorKey = actorUid,
        existingPassNumbersInSchoolSession = existingPassNumbers
    )

    val authPerson = authorizedPickupPerson
    val usingAuthorized = pickupFromAuthorizedList && authPerson != null
    val pName = if (usingAuthorized && authPerson != null) authPerson.personName else oneTimePersonName.trim()
    val pRel = if (usingAuthorized && authPerson != null) authPerson.relation else oneTimePersonRelation.trim()
    val pMob = if (usingAuthorized && authPerson != null) authPerson.mobile else oneTimePersonMobile.trim()

    val canMarkAttendance = canMarkHalfDayAttendanceFromGatePass(
        schoolDocId = schoolDocId,
        className = student.className.trim(),
        section = normSec
    )
    val effectiveMarkHalfDay = markHalfDayAttendance && canMarkAttendance

    val record = GatePassRecord(
        id = "",
        passNumber = uniquePassNumber,
        schoolId = schoolDocId,
        session = session,
        dateIso = dateIso.trim(),
        leaveTime = leaveTime.trim(),
        studentId = studentDocId,
        studentAdmNo = student.admNo.trim(),
        studentName = student.name.trim(),
        className = student.className.trim(),
        section = normSec,
        rollNo = student.rollNo.coerceAtLeast(0),
        reason = reason.trim(),
        pickupPersonId = if (usingAuthorized && authPerson != null) authPerson.id else "",
        pickupPersonName = pName,
        pickupRelation = pRel,
        pickupMobile = pMob,
        isOneTimePickup = !usingAuthorized,
        oneTimeNote = if (usingAuthorized) "" else oneTimeNote.trim(),
        guardianPhoneConfirmed = if (usingAuthorized) true else guardianPhoneConfirmed,
        approvedByUid = actorUid,
        approvedByName = approvedByName.trim().ifBlank { actorName },
        markedHalfDayAttendance = effectiveMarkHalfDay,
        attendanceNote = if (effectiveMarkHalfDay) "Marked Half-Day in Attendance" else "",
        createdByUid = actorUid,
        createdByName = actorName
    )

    remarksPtmGateRepo.createGatePass(
        orgId = orgId,
        gatePass = record,
        actor = actorProfile,
        actorName = actorName
    ).onSuccess { savedPass ->
        if (effectiveMarkHalfDay) {
            markStudentHalfDayForGatePass(
                schoolDocId = schoolDocId,
                session = session,
                student = student,
                studentDocId = studentDocId,
                dateIso = dateIso.trim()
            )
        }
        val msg = if (effectiveMarkHalfDay) {
            p10Fmt(hi, "{1} के लिए गेट पास {0} जारी किया गया और आधा दिन उपस्थिति चिह्नित हुई।", "Issued Gate Pass {0} for {1} & marked Half-Day attendance.", savedPass.passNumber, savedPass.studentName)
        } else {
            p10Fmt(hi, "{1} के लिए गेट पास {0} जारी किया गया।", "Issued Gate Pass {0} for {1}.", savedPass.passNumber, savedPass.studentName)
        }
        emitMessage(msg)
        if (autoPreviewPdf) {
            previewGatePassA5Pdf(savedPass)
        }
        onResult(true, msg, savedPass)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "जल्दी छुट्टी गेट पास जारी नहीं हो सका।", "Could not issue early leave gate pass.")
        emitMessage(msg)
        onResult(false, msg, null)
    }
}

private fun SchoolViewModel.markStudentHalfDayForGatePass(
    schoolDocId: String,
    session: String,
    student: StudentEntity,
    studentDocId: String,
    dateIso: String
) {
    val state = uiState.value
    val className = student.className.trim()
    val normSec = student.section.trim().uppercase(Locale.US).ifBlank { "A" }
    val todayIso = LeaveSubDateUtils.todayIso()
    val daysBackLimit = state.schoolRecordsByDocId[schoolDocId]?.classTeacherAttendanceEditDaysBack
        ?: StudentAttendanceAccessEvaluator.DEFAULT_CLASS_TEACHER_DAYS_BACK

    val dateErr = StudentAttendanceAccessEvaluator.validateEditDateLimit(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = normSec,
        targetDateIso = dateIso,
        todayIso = todayIso,
        classTeacherDaysBackLimit = daysBackLimit
    )
    if (dateErr != null) return

    val docId = StudentAttendanceSheet.makeDocId(schoolDocId, session, className, normSec, dateIso)
    val existingSheet = state.studentAttendanceSheets.firstOrNull { it.id == docId }
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val classStudents = state.allStudents.filter { st ->
        st.schoolId == schLongId &&
            st.session == session &&
            com.example.domain.StudentLifecycle.isActive(st) &&
            st.className.trim().equals(className, ignoreCase = true) &&
            st.section.trim().ifBlank { "A" }.equals(normSec, ignoreCase = true)
    }

    val updatedEntries = linkedMapOf<String, StudentAttendanceEntry>()
    if (existingSheet != null) {
        updatedEntries.putAll(existingSheet.entries)
    } else {
        for (st in classStudents) {
            updatedEntries[state.resolveStudentDocKey(st)] = StudentAttendanceEntry(
                status = StudentAttendanceStatus.PRESENT
            )
        }
    }
    updatedEntries[studentDocId] = StudentAttendanceEntry(
        status = StudentAttendanceStatus.HALF_DAY,
        reason = "Early Leave Gate Pass"
    )

    val studentsByDocId = classStudents.associateBy { st ->
        state.resolveStudentDocKey(st)
    }
    val changes = StudentAttendanceEngine.computeEditChanges(existingSheet, updatedEntries, studentsByDocId)
    val writeEditLog = StudentAttendanceEngine.shouldWritePostDayEditLog(
        sheetDateIso = dateIso,
        todayIso = todayIso,
        sheetAlreadyExisted = existingSheet != null,
        changes = changes
    )
    val sheet = StudentAttendanceSheet(
        id = docId,
        schoolId = schoolDocId,
        session = session,
        className = className,
        section = normSec,
        date = dateIso,
        entries = updatedEntries
    ).withRecomputedCounts()

    studentAttendanceRepo.saveStudentAttendanceSheet(
        orgId = orgId,
        sheet = sheet,
        existsInCloud = existingSheet != null,
        writeEditLog = writeEditLog,
        changes = changes
    ).onSuccess {
        upsertHistoricalStudentAttendanceSheet(sheet)
    }
}

fun SchoolViewModel.previewGatePassA5Pdf(
    gatePass: GatePassRecord
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val school = state.schoolRecordsByDocId[gatePass.schoolId]?.toSchoolEntity() ?: state.activeSchool
    val request = GatePassA5PdfRequest(
        school = school,
        gatePass = gatePass
    )
    val title = "Gate Pass (A5) • ${gatePass.passNumber} (${gatePass.studentName})"
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = p10Label(hi, "A5 जल्दी छुट्टी पास पर्ची बन रही है…", "Generating A5 Early Leave Pass Slip…"),
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = RemarksPtmGatePdfGenerator.generateGatePassA5Pdf(appContext, request)
                val rendered = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 2)
                val preview = rendered.ifEmpty {
                    listOf(RemarksPtmGatePdfGenerator.renderGatePassA5Bitmap(request))
                }
                val totalPages = PdfExportHelper.countPdfPages(file).takeIf { it > 0 } ?: 1
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ, A5 पर्ची)", "Ready ({0} page, A5 Slip)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "A5 गेट पास पर्ची नहीं बन सकी।", "Failed to generate A5 Gate Pass Slip")
            )
        }
    }
}

fun SchoolViewModel.exportGateRegisterCsvToUri(
    destinationUri: Uri,
    passes: List<GatePassRecord>
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (state.activeOrg != null && !RemarksGateAccessEvaluator.canExportGateRegisterCsv(state.accessProfile, schoolDocId)) {
        emitMessage(p10Label(hi, "गेट रजिस्टर CSV केवल संस्था स्वामी एक्सपोर्ट कर सकते हैं।", "Only the School Owner can export the Gate Register CSV."))
        return
    }
    val schoolName = state.activeSchool.name.ifBlank { "School" }
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val csv = RemarksPtmAndGateEngine.buildGateRegisterCsv(
                passes = passes,
                schoolName = schoolName
            )
            PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        emitMessage(
            if (ok) p10Label(hi, "गेट रजिस्टर CSV सुरक्षित सहेजी गई।", "Gate Register CSV saved successfully.")
            else p10Label(hi, "गेट रजिस्टर CSV सहेजी नहीं जा सकी।", "Could not save Gate Register CSV.")
        )
    }
}

fun SchoolViewModel.shareGateRegisterCsv(
    passes: List<GatePassRecord>,
    startDateIso: String,
    endDateIso: String
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (state.activeOrg != null && !RemarksGateAccessEvaluator.canExportGateRegisterCsv(state.accessProfile, schoolDocId)) {
        emitMessage(p10Label(hi, "गेट रजिस्टर CSV केवल संस्था स्वामी एक्सपोर्ट कर सकते हैं।", "Only the School Owner can export the Gate Register CSV."))
        return
    }
    val schoolName = state.activeSchool.name.ifBlank { "School" }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            val csv = RemarksPtmAndGateEngine.buildGateRegisterCsv(
                passes = passes,
                schoolName = schoolName
            )
            val dir = File(appContext.cacheDir, "reports").apply { mkdirs() }
            val safeRange = "${startDateIso}_to_${endDateIso}".replace(Regex("[^A-Za-z0-9_-]"), "_")
            val out = File(dir, "Gate_Register_${safeRange}.csv")
            out.writeText(csv, Charsets.UTF_8)
            out
        }
        PdfExportHelper.shareFile(appContext, file, "text/csv", p10Label(hi, "गेट रजिस्टर CSV साझा करें", "Share Gate Register CSV"))
    }
}

// =============================================================================
// 5. VISITOR REGISTER ACTIONS
// =============================================================================

fun SchoolViewModel.addVisitorEntry(
    schoolDocId: String,
    dateIso: String,
    visitorName: String,
    mobile: String,
    purpose: String,
    whomToMeet: String,
    timeIn: String,
    photoBase64: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank { "Gate Staff" } ?: "Gate Staff"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, schoolDocId)

    remarksPtmGateRepo.addVisitorEntry(
        orgId = orgId,
        schoolId = schoolDocId,
        dateIso = dateIso,
        visitorName = visitorName,
        mobile = mobile,
        purpose = purpose,
        whomToMeet = whomToMeet,
        timeIn = timeIn,
        photoBase64 = photoBase64,
        actor = actorProfile,
        actorName = actorName
    ).onSuccess { saved ->
        val msg = p10Fmt(hi, "आगंतुक '{0}' का प्रवेश दर्ज किया गया ({1})।", "Checked in visitor '{0}' ({1}).", saved.visitorName, saved.timeIn)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "आगंतुक प्रविष्टि जोड़ी नहीं जा सकी।", "Could not add visitor entry.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.signOutVisitorEntry(
    entry: VisitorEntryRecord,
    timeOut: String = formatIstTimeHhMm12h(System.currentTimeMillis(), isHindi = false),
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank { "Gate Staff" } ?: "Gate Staff"
    val actorProfile = state.effectiveRemarksGateActorProfile(actorUid, entry.schoolId)

    remarksPtmGateRepo.signOutVisitor(
        orgId = orgId,
        existing = entry,
        timeOut = timeOut.trim(),
        actor = actorProfile,
        actorName = actorName
    ).onSuccess { updated ->
        val msg = p10Fmt(hi, "आगंतुक '{0}' को {1} पर साइन-आउट किया गया।", "Signed out visitor '{0}' at {1}.", updated.visitorName, updated.timeOut)
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "आगंतुक को साइन-आउट नहीं किया जा सका।", "Could not sign out visitor.")
        emitMessage(msg)
        onResult(false, msg)
    }
}
