package com.example.ui
import com.example.domain.i18n.suiteUiStr

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.FirestoreParentLinkSelfTestBackend
import com.example.data.cloud.ParentSyncProgress
import com.example.domain.BuiltChildSummary
import com.example.domain.ChildParentLinkState
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryTrigger
import com.example.domain.LeaveSubDateUtils
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentLinkBootstrapStep
import com.example.domain.ParentLinkCodeRecord
import com.example.domain.ParentLinkErrorMapper
import com.example.domain.ParentLinkOperation
import com.example.domain.ParentLinkSelfTestBackend
import com.example.domain.ParentLinkSelfTestReport
import com.example.domain.ParentLinkSelfTestRunner
import com.example.domain.StudentLifecycle
import kotlinx.coroutines.launch

/**
 * ViewModel extensions for Parent Data Bridge & TASK L2 Diagnostics:
 * - Builds [BuiltChildSummary] strictly from already-loaded in-memory state (zero full-collection reads).
 * - Debounces & batches summary writes via [SchoolViewModel.childSummaryPublisher].
 * - Provides single-child guardian link code creation (with 2-step determinate bootstrap progress),
 *   revocation, single-student summary bootstrap, and Owner/Admin guardian removal with optimistic UI updates.
 * - Maps all Firestore and domain failures through [ParentLinkErrorMapper] for exact per-operation bilingual messages.
 * - Provides live 7-step self-test execution via [ParentLinkSelfTestRunner].
 */

fun SchoolViewModel.buildChildSummarySnapshot(
    student: StudentEntity,
    studentDocId: String,
    schoolDocId: String,
    state: SchoolUiState = uiState.value,
    nowMs: Long = System.currentTimeMillis(),
    existingGuardiansOverride: List<String>? = null
): BuiltChildSummary {
    val school = state.schoolById(student.schoolId) ?: state.activeSchool
    val session = student.session.ifBlank { state.filter.session }
    val todayIso = com.example.domain.ChildSummaryM17Builder.todayIstIso(nowMs)

    val feeAccount = runCatching { state.computeStudentFeeAccount(student) }.getOrNull()
    val feeStructure = state.feeStructureForSchool(schoolDocId, session)
    val studentMarks = state.allMarks.filter { it.studentId == student.id }
    val subjectNames = resolveSubjectNamesForStudent(state, student)
    val calendar = state.schoolCalendars.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    }

    val feePolicy = state.feePolicyForSchool(schoolDocId)
    val studentFeeOverride = state.feeOverrideForStudent(studentDocId, schoolDocId, session)
    val existingGuardians = existingGuardiansOverride
        ?: _childLinkStates.value[studentDocId]?.guardianUids.orEmpty()

    return ChildSummaryEngine.buildSummary(
        ChildSummaryBuildInput(
            orgId = orgId,
            schoolDocId = schoolDocId,
            school = school,
            studentDocId = studentDocId,
            student = student,
            session = session,
            todayIso = todayIso,
            nowMs = nowMs,
            existingGuardianUids = existingGuardians,
            existingPhotoUrl = null,
            attendanceSheets = state.studentAttendanceSheets,
            feeAccountSummary = feeAccount,
            feeStructure = feeStructure,
            studentMarks = studentMarks,
            subjectNames = subjectNames,
            passPercent = state.settings.passPercent,
            schoolNotices = state.schoolNotices,
            classDiaryEntries = state.classDiaryEntries,
            schoolCalendar = calendar,
            examSchedules = state.examSchedules,
            transportRoutes = state.transportRoutes,
            certificates = state.schoolCertificates,
            feePolicy = feePolicy,
            feePolicyNote = feePolicy.parentPolicyNote,
            feeOverride = studentFeeOverride,
            suppressPhoto = state.isStudentPhotoConsentWithdrawn(studentDocId, schoolDocId),
            curriculumPlans = state.curriculumPlansForSchool(schoolDocId),
            libraryBooks = state.libraryBooksForSchool(schoolDocId),
            libraryLoans = state.libraryLoansForSchool(schoolDocId),
            aliasSet = state.aliasSetForSchool(schoolDocId),
            timetableCells = state.timetableCells,
            periodStructure = state.periodStructureForSchool(schoolDocId),
            parentMeetings = state.parentMeetings,
            lineageStudentDocIds = if (com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()) {
                com.example.domain.StudentLineageHelper.resolveLineageIds(
                    schoolId = schoolDocId,
                    studentDocId = studentDocId,
                    promotionRecords = state.promotionRecords
                )
            } else emptySet()
        )
    )
}

private fun resolveSubjectNamesForStudent(
    state: SchoolUiState,
    student: StudentEntity
): List<String> {
    val cls = state.schoolClasses.firstOrNull {
        it.schoolId == student.schoolId && it.name.equals(student.className.trim(), ignoreCase = true)
    } ?: return emptyList()
    return state.subjects
        .filter { it.schoolId == student.schoolId && it.classGroupId == cls.classGroupId }
        .sortedBy { it.sortOrder }
        .map { it.name }
}

fun SchoolViewModel.scheduleChildSummarySyncForStudent(
    student: StudentEntity,
    studentDocId: String = uiState.value.studentDocIdFor(student.id),
    schoolDocId: String = activeSchoolRecord(student.schoolId)?.docId ?: uiState.value.activeSchoolDocId,
    trigger: ChildSummaryTrigger,
    forceWrite: Boolean = false,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || studentDocId.isBlank() || schoolDocId.isBlank()) return
    val state = stateOverride ?: uiState.value
    val nowMs = System.currentTimeMillis()
    if (!ChildSummaryEngine.shouldPublishSummary(
            student = student,
            studentDocId = studentDocId,
            schoolDocId = schoolDocId,
            certificates = state.schoolCertificates,
            nowMs = nowMs
        )
    ) {
        return
    }
    val summary = buildChildSummarySnapshot(
        student = student,
        studentDocId = studentDocId,
        schoolDocId = schoolDocId,
        state = state,
        nowMs = nowMs
    )
    childSummaryPublisher.enqueueIfPermitted(
        orgId = orgId,
        summaries = listOf(summary),
        trigger = trigger,
        actorProfile = state.accessProfile,
        schoolDocId = schoolDocId,
        className = student.className,
        section = student.section,
        teacherScope = state.effectiveOwnTeacherScope,
        forceWrite = forceWrite
    )
    val busTrigger = when (trigger) {
        ChildSummaryTrigger.TRANSPORT -> com.example.domain.BusSummaryTrigger.STUDENT_TRANSPORT_CHANGE
        ChildSummaryTrigger.STUDENT_PROFILE -> com.example.domain.BusSummaryTrigger.STUDENT_PROFILE_EDIT
        ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN -> com.example.domain.BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE
        else -> null
    }
    if (busTrigger != null) {
        scheduleBusSummarySyncForSchool(
            schoolDocId = schoolDocId,
            trigger = busTrigger,
            stateOverride = state,
            affectedStudents = listOf(student)
        )
    }
}

fun SchoolViewModel.scheduleChildSummarySyncForStudentDocId(
    studentDocId: String,
    schoolDocId: String,
    trigger: ChildSummaryTrigger,
    forceWrite: Boolean = false,
    stateOverride: SchoolUiState? = null
) {
    if (studentDocId.isBlank()) return
    val state = stateOverride ?: uiState.value
    val student = state.allStudents.firstOrNull { state.studentDocIdFor(it.id) == studentDocId } ?: return
    scheduleChildSummarySyncForStudent(
        student = student,
        studentDocId = studentDocId,
        schoolDocId = schoolDocId.ifBlank { activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId },
        trigger = trigger,
        forceWrite = forceWrite,
        stateOverride = state
    )
}

fun SchoolViewModel.scheduleChildSummarySyncForStudents(
    students: List<StudentEntity>,
    schoolDocId: String,
    trigger: ChildSummaryTrigger,
    forceWrite: Boolean = false,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || students.isEmpty()) return
    val state = stateOverride ?: uiState.value
    val nowMs = System.currentTimeMillis()
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    val seenKeys = HashSet<String>(students.size)

    val summaries = students.mapNotNull { st ->
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank() || !seenKeys.add(sid)) return@mapNotNull null
        val stSchoolDocId = state.schoolDocIdByLongId[st.schoolId] ?: schoolDocId
        if (!StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = stSchoolDocId)) {
            return@mapNotNull null
        }
        buildChildSummarySnapshot(st, sid, stSchoolDocId, state, nowMs)
    }
    if (summaries.isEmpty()) return
    childSummaryPublisher.enqueueIfPermitted(
        orgId = orgId,
        summaries = summaries,
        trigger = trigger,
        actorProfile = state.accessProfile,
        schoolDocId = schoolDocId,
        teacherScope = state.effectiveOwnTeacherScope,
        forceWrite = forceWrite
    )
    val busTrigger = when (trigger) {
        ChildSummaryTrigger.TRANSPORT -> com.example.domain.BusSummaryTrigger.STUDENT_TRANSPORT_CHANGE
        ChildSummaryTrigger.STUDENT_PROFILE -> com.example.domain.BusSummaryTrigger.STUDENT_PROFILE_EDIT
        ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN -> com.example.domain.BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE
        else -> null
    }
    if (busTrigger != null) {
        scheduleBusSummarySyncForSchool(
            schoolDocId = schoolDocId,
            trigger = busTrigger,
            stateOverride = state,
            affectedStudents = students
        )
    }
}

fun SchoolViewModel.scheduleChildSummarySyncForClass(
    schoolDocId: String,
    session: String,
    className: String,
    section: String,
    trigger: ChildSummaryTrigger,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = stateOverride ?: uiState.value
    val nowMs = System.currentTimeMillis()
    val normSec = section.trim().uppercase().ifBlank { "A" }
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)

    val summaries = state.allStudents.mapNotNull { st ->
        val stSchoolDocId = state.schoolDocIdByLongId[st.schoolId] ?: return@mapNotNull null
        if (stSchoolDocId != schoolDocId) return@mapNotNull null
        if (session.isNotBlank() && !st.session.equals(session, ignoreCase = true)) return@mapNotNull null
        if (!st.className.equals(className.trim(), ignoreCase = true)) return@mapNotNull null
        if (st.section.trim().uppercase().ifBlank { "A" } != normSec) return@mapNotNull null
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank()) return@mapNotNull null
        if (!StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
            return@mapNotNull null
        }
        buildChildSummarySnapshot(st, sid, schoolDocId, state, nowMs)
    }
    if (summaries.isEmpty()) return
    childSummaryPublisher.enqueueIfPermitted(
        orgId = orgId,
        summaries = summaries,
        trigger = trigger,
        actorProfile = state.accessProfile,
        schoolDocId = schoolDocId,
        className = className,
        section = normSec,
        teacherScope = state.effectiveOwnTeacherScope
    )
}

/**
 * M9: Batched republish for all active students across every section of [className] in [session]
 * (used by Curriculum plan edits/progress/copy/CSV import/template apply; zero extra reads).
 */
fun SchoolViewModel.scheduleChildSummarySyncForClassAllSections(
    schoolDocId: String,
    session: String,
    className: String,
    trigger: ChildSummaryTrigger,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || className.isBlank()) return
    val state = stateOverride ?: uiState.value
    val nowMs = System.currentTimeMillis()
    val aliasSet = state.aliasSetForSchool(schoolDocId)
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)

    val summaries = state.allStudents.mapNotNull { st ->
        val stSchoolDocId = state.schoolDocIdByLongId[st.schoolId] ?: return@mapNotNull null
        if (stSchoolDocId != schoolDocId) return@mapNotNull null
        if (session.isNotBlank() && !st.session.equals(session, ignoreCase = true)) return@mapNotNull null
        if (!aliasSet.classesMatch(st.className, className)) return@mapNotNull null
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank()) return@mapNotNull null
        if (!StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
            return@mapNotNull null
        }
        buildChildSummarySnapshot(st, sid, schoolDocId, state, nowMs)
    }
    if (summaries.isEmpty()) return
    childSummaryPublisher.enqueueIfPermitted(
        orgId = orgId,
        summaries = summaries,
        trigger = trigger,
        actorProfile = state.accessProfile,
        schoolDocId = schoolDocId,
        className = className,
        teacherScope = state.effectiveOwnTeacherScope
    )
}

/**
 * M9: Batched republish for a targeted set of student doc IDs (e.g. open-loan borrowers on
 * Library book title edit; uses in-memory state only).
 */
fun SchoolViewModel.scheduleChildSummarySyncForStudentDocIds(
    studentDocIds: Collection<String>,
    schoolDocId: String,
    trigger: ChildSummaryTrigger,
    forceWrite: Boolean = false,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || studentDocIds.isEmpty()) return
    val targetIds = studentDocIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    if (targetIds.isEmpty()) return
    val state = stateOverride ?: uiState.value
    val matched = state.allStudents.filter { state.studentDocIdFor(it.id) in targetIds }
    if (matched.isEmpty()) return
    scheduleChildSummarySyncForStudents(
        students = matched,
        schoolDocId = schoolDocId,
        trigger = trigger,
        forceWrite = forceWrite,
        stateOverride = state
    )
}

fun SchoolViewModel.scheduleChildSummarySyncForSchool(
    schoolDocId: String,
    trigger: ChildSummaryTrigger,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = stateOverride ?: uiState.value
    val nowMs = System.currentTimeMillis()
    val session = state.filter.session
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)

    val summaries = state.allStudents.mapNotNull { st ->
        val stSchoolDocId = state.schoolDocIdByLongId[st.schoolId] ?: return@mapNotNull null
        if (stSchoolDocId != schoolDocId) return@mapNotNull null
        if (session.isNotBlank() && !st.session.equals(session, ignoreCase = true)) return@mapNotNull null
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank()) return@mapNotNull null
        if (!StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
            return@mapNotNull null
        }
        buildChildSummarySnapshot(st, sid, schoolDocId, state, nowMs)
    }
    if (summaries.isEmpty()) return
    childSummaryPublisher.enqueueIfPermitted(
        orgId = orgId,
        summaries = summaries,
        trigger = trigger,
        actorProfile = state.accessProfile,
        schoolDocId = schoolDocId,
        teacherScope = state.effectiveOwnTeacherScope
    )
}

/**
 * M17: 60-second debounced school-wide calendar republish for holidays, events, exams, and PTMs.
 * Coalesces rapid edits and publishes active children in hash-deduplicated batches (`<= 400`).
 */
fun SchoolViewModel.scheduleDebouncedSchoolCalendarRepublish(
    schoolDocId: String,
    trigger: ChildSummaryTrigger = ChildSummaryTrigger.CALENDAR_EXAM,
    stateOverride: SchoolUiState? = null,
    debounceMs: Long = com.example.data.cloud.ChildSummaryPublisher.DEFAULT_CALENDAR_DEBOUNCE_MS
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val initialState = stateOverride ?: uiState.value
    childSummaryPublisher.enqueueSchoolCalendarRepublish(
        orgId = orgId,
        schoolDocId = schoolDocId,
        trigger = trigger,
        actorProfile = initialState.accessProfile,
        debounceMs = debounceMs
    ) {
        val freshState = stateOverride ?: uiState.value
        val nowMs = System.currentTimeMillis()
        val session = freshState.filter.session
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(freshState.schoolCertificates)
        freshState.allStudents.mapNotNull { st ->
            val stSchoolDocId = freshState.schoolDocIdByLongId[st.schoolId] ?: return@mapNotNull null
            if (stSchoolDocId != schoolDocId) return@mapNotNull null
            if (session.isNotBlank() && !st.session.equals(session, ignoreCase = true)) return@mapNotNull null
            val sid = freshState.studentDocIdFor(st.id)
            if (sid.isBlank()) return@mapNotNull null
            if (!StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
                return@mapNotNull null
            }
            buildChildSummarySnapshot(st, sid, schoolDocId, freshState, nowMs)
        }
    }
}

/**
 * M17: Daily IST app-open refresh (at most 1x per IST day per school) so past calendar items drop off
 * automatically without requiring an explicit edit. Hash-dedupe ensures zero writes when unchanged.
 */
fun SchoolViewModel.maybeRunDailyCalendarRefreshOnAppOpen(
    schoolDocId: String = uiState.value.activeSchoolDocId
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = uiState.value
    if (state.allStudents.isEmpty()) return
    if (!ParentBridgeAccessPolicy.canTriggerPublish(
            trigger = ChildSummaryTrigger.CALENDAR_EXAM,
            profile = state.accessProfile,
            schoolDocId = schoolDocId
        )
    ) {
        return
    }
    val todayIst = com.example.domain.ChildSummaryM17Builder.todayIstIso()
    if (!childSummaryPublisher.tryAcquireDailyCalendarRefresh(orgId, schoolDocId, todayIst)) return
    scheduleDebouncedSchoolCalendarRepublish(
        schoolDocId = schoolDocId,
        trigger = ChildSummaryTrigger.CALENDAR_EXAM,
        debounceMs = 5_000L
    )
}

// =============================================================================
// SINGLE-CHILD GUARDIAN LINKING (STUDENT PROFILE)
// =============================================================================

fun SchoolViewModel.loadChildParentLinkState(
    childKey: String,
    userInitiated: Boolean = false
) {
    if (orgId.isBlank() || childKey.isBlank()) return
    // Guard against duplicate concurrent refresh calls for the same childKey
    if (childKey in _childLinkLoadingKeys.value && !userInitiated) return

    val state = uiState.value
    val isHi = state.phase10HindiLabels
    val student = state.allStudents.firstOrNull { state.studentDocIdFor(it.id) == childKey }
    val schoolDocId = if (student != null) {
        activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    } else {
        state.activeSchoolDocId
    }
    val canListCodes = ParentBridgeAccessPolicy.canListLinkCodes(state.accessProfile, schoolDocId)

    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        try {
            parentLinkRepo.fetchChildLinkState(
                orgId = orgId,
                childKey = childKey,
                canListCodes = canListCodes,
                accessProfile = state.accessProfile,
                schoolDocId = schoolDocId
            ).onSuccess { linkState ->
                val prevState = _childLinkStates.value[childKey]
                _childLinkStates.value = _childLinkStates.value + (childKey to linkState)
                busViewerPublisher.updateGuardianUidsCache(mapOf(childKey to linkState.guardianUids))
                if (student != null && student.usesTransport && prevState?.guardianUids != linkState.guardianUids) {
                    val route = state.transportRoutes.firstOrNull {
                        it.id == student.transportRouteId ||
                            (student.transportRouteId.isBlank() && it.routeName.equals(student.transportRouteName, ignoreCase = true))
                    }
                    if (route != null) {
                        scheduleBusViewersSyncForBus(
                            route = route,
                            schoolDocId = schoolDocId,
                            trigger = com.example.domain.BusViewerTrigger.GUARDIAN_LINK_OR_UNLINK,
                            stateOverride = state
                        )
                    }
                }
                if (userInitiated && linkState.lastError != null) {
                    feedbackController.showError(linkState.lastError.message(isHi))
                }
            }.onFailure { err ->
                val mapped = ParentLinkErrorMapper.mapError(
                    operation = ParentLinkOperation.GET_SUMMARY,
                    throwable = err,
                    accessProfile = state.accessProfile,
                    schoolDocId = schoolDocId
                )
                val prev = _childLinkStates.value[childKey] ?: ChildParentLinkState(childKey = childKey)
                _childLinkStates.value = _childLinkStates.value + (
                    childKey to prev.copy(lastError = mapped, bootstrapStep = null)
                )
                if (userInitiated) {
                    feedbackController.showError(mapped.message(isHi))
                }
            }
        } finally {
            _childLinkLoadingKeys.value = _childLinkLoadingKeys.value - childKey
        }
    }
}

/**
 * Explicitly prepares and writes `childSummaries/{childKey}` for a single student
 * ("Create summary now / अभी सारांश बनाएँ" action when no summary exists yet).
 */
fun SchoolViewModel.bootstrapSingleStudentSummaryNow(
    student: StudentEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val childKey = state.studentDocIdFor(student.id)

    if (orgId.isBlank() || childKey.isBlank() || schoolDocId.isBlank()) {
        val msg = suiteUiStr(isHi, "छात्र का रिकॉर्ड अभी सिंक नहीं हुआ है।", "Student record is not synced yet.")
        feedbackController.showError(msg)
        onResult(false, msg)
        return
    }
    if (!ParentBridgeAccessPolicy.canWriteChildSummary(state.accessProfile, schoolDocId)) {
        val mapped = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.BOOTSTRAP_SUMMARY,
            throwable = com.google.firebase.firestore.FirebaseFirestoreException(
                "Permission denied",
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId
        )
        feedbackController.showError(mapped.message(isHi))
        onResult(false, mapped.message(isHi))
        return
    }

    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        val prev = _childLinkStates.value[childKey] ?: ChildParentLinkState(childKey = childKey)
        _childLinkStates.value = _childLinkStates.value + (
            childKey to prev.copy(
                bootstrapStep = ParentLinkBootstrapStep.PREPARING_PARENT_DATA,
                lastError = null
            )
        )
        try {
            val nowMs = System.currentTimeMillis()
            val summary = buildChildSummarySnapshot(student, childKey, schoolDocId, state, nowMs)
            childSummaryPublisher.publishImmediate(orgId, summary, forceWrite = true)
                .onSuccess {
                    _childLinkStates.value = _childLinkStates.value + (
                        childKey to prev.copy(
                            summaryExists = true,
                            updatedAtMs = nowMs,
                            bootstrapStep = null,
                            lastError = null
                        )
                    )
                    feedbackController.showSuccess(
                        suiteUiStr(isHi, "अभिभावक सारांश तैयार हो गया है।", "Parent summary created and synced.")
                    )
                    loadChildParentLinkState(childKey)
                    onResult(true, null)
                }
                .onFailure { err ->
                    val mapped = ParentLinkErrorMapper.mapError(
                        operation = ParentLinkOperation.BOOTSTRAP_SUMMARY,
                        throwable = err,
                        accessProfile = state.accessProfile,
                        schoolDocId = schoolDocId
                    )
                    _childLinkStates.value = _childLinkStates.value + (
                        childKey to prev.copy(bootstrapStep = null, lastError = mapped)
                    )
                    feedbackController.showError(mapped.message(isHi))
                    onResult(false, mapped.message(isHi))
                }
        } finally {
            _childLinkLoadingKeys.value = _childLinkLoadingKeys.value - childKey
        }
    }
}

fun SchoolViewModel.generateParentLinkCodeForStudent(
    student: StudentEntity,
    maxUses: Int = 1,
    onResult: (Boolean, ParentLinkCodeRecord?, String?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val childKey = state.studentDocIdFor(student.id)

    if (!ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(state.accessProfile, schoolDocId)) {
        val mapped = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.CREATE_CODE,
            throwable = com.google.firebase.firestore.FirebaseFirestoreException(
                "Permission denied",
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId
        )
        val msg = mapped.message(isHi)
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }
    if (childKey.isBlank() || schoolDocId.isBlank()) {
        val msg = suiteUiStr(isHi, "छात्र का रिकॉर्ड अभी सिंक नहीं हुआ है।", "Student record is not synced yet.")
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    if (!StudentLifecycle.isActive(student, studentDocId = childKey, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
        val mapped = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.CREATE_CODE,
            throwable = IllegalStateException(ParentLinkErrorMapper.DOMAIN_ERROR_STUDENT_LEFT),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId
        )
        val msg = mapped.message(isHi)
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }

    val currentLinkedCount = _childLinkStates.value[childKey]?.linkedCount ?: 0
    if (currentLinkedCount >= ChildSummaryContract.MAX_GUARDIANS_PER_CHILD) {
        val mapped = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.CREATE_CODE,
            throwable = IllegalStateException(ParentLinkErrorMapper.DOMAIN_ERROR_GUARDIAN_LIMIT),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId
        )
        val msg = mapped.message(isHi)
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }

    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        val initialLinkState = _childLinkStates.value[childKey] ?: ChildParentLinkState(childKey = childKey)
        try {
            val nowMs = System.currentTimeMillis()
            val bootstrapSummary = buildChildSummarySnapshot(student, childKey, schoolDocId, state, nowMs)
            parentLinkRepo.createLinkCode(
                orgId = orgId,
                schoolId = schoolDocId,
                childKey = childKey,
                childName = student.name,
                createdByUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() },
                bootstrapSummary = bootstrapSummary,
                publisher = childSummaryPublisher,
                maxUses = maxUses,
                nowMs = nowMs,
                onBootstrapStepChanged = { step ->
                    val curr = _childLinkStates.value[childKey] ?: initialLinkState
                    _childLinkStates.value = _childLinkStates.value + (
                        childKey to curr.copy(bootstrapStep = step, lastError = null)
                    )
                }
            ).onSuccess { record ->
                // Optimistically show the newly created code and summaryExists=true immediately
                val curr = _childLinkStates.value[childKey] ?: initialLinkState
                val updatedCodes = (listOf(record) + curr.activeCodes.filterNot { it.code == record.code })
                _childLinkStates.value = _childLinkStates.value + (
                    childKey to curr.copy(
                        summaryExists = true,
                        updatedAtMs = nowMs,
                        activeCodes = updatedCodes,
                        bootstrapStep = null,
                        lastError = null
                    )
                )
                feedbackController.showSuccess(
                    com.example.domain.i18n.suiteUiFmt(
                        isHi,
                        "पैरेंट लिंक कोड {0} तैयार है (7 दिन वैध)।",
                        "Parent link code {0} created (valid 7 days).",
                        record.code
                    )
                )
                loadChildParentLinkState(childKey)
                onResult(true, record, null)
            }.onFailure { err ->
                val wrapper = ParentLinkErrorMapper.extractOperationWrapper(err)
                val failedOp = if (wrapper?.stepIndex == 1 && wrapper.totalSteps == 2) {
                    ParentLinkOperation.BOOTSTRAP_SUMMARY
                } else {
                    ParentLinkOperation.CREATE_CODE
                }
                val mapped = ParentLinkErrorMapper.mapError(
                    operation = failedOp,
                    throwable = err,
                    accessProfile = state.accessProfile,
                    schoolDocId = schoolDocId
                )
                val curr = _childLinkStates.value[childKey] ?: initialLinkState
                _childLinkStates.value = _childLinkStates.value + (
                    childKey to curr.copy(bootstrapStep = null, lastError = mapped)
                )
                val msg = mapped.message(isHi)
                feedbackController.showError(msg)
                onResult(false, null, msg)
            }
        } finally {
            val curr = _childLinkStates.value[childKey]
            if (curr?.bootstrapStep != null) {
                _childLinkStates.value = _childLinkStates.value + (childKey to curr.copy(bootstrapStep = null))
            }
            _childLinkLoadingKeys.value = _childLinkLoadingKeys.value - childKey
        }
    }
}

fun SchoolViewModel.revokeParentLinkCode(
    childKey: String,
    schoolDocId: String,
    code: String,
    onResult: (Boolean) -> Unit = {}
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(state.accessProfile, schoolDocId)) {
        val mapped = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.REVOKE_CODE,
            throwable = com.google.firebase.firestore.FirebaseFirestoreException(
                "Permission denied",
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId
        )
        feedbackController.showError(mapped.message(isHi))
        onResult(false)
        return
    }
    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        val beforeState = _childLinkStates.value[childKey]
        // Optimistic UI update: remove the revoked code from activeCodes immediately
        if (beforeState != null) {
            _childLinkStates.value = _childLinkStates.value + (
                childKey to beforeState.copy(
                    activeCodes = beforeState.activeCodes.filterNot { it.code.equals(code, ignoreCase = true) },
                    lastError = null
                )
            )
        }
        try {
            parentLinkRepo.revokeLinkCode(orgId, code)
                .onSuccess {
                    feedbackController.showSuccess(
                        com.example.domain.i18n.suiteUiFmt(
                            isHi,
                            "लिंक कोड {0} रद्द किया गया।",
                            "Revoked link code {0}.",
                            code
                        )
                    )
                    loadChildParentLinkState(childKey)
                    onResult(true)
                }
                .onFailure { err ->
                    val mapped = ParentLinkErrorMapper.mapError(
                        operation = ParentLinkOperation.REVOKE_CODE,
                        throwable = err,
                        accessProfile = state.accessProfile,
                        schoolDocId = schoolDocId
                    )
                    if (beforeState != null) {
                        _childLinkStates.value = _childLinkStates.value + (
                            childKey to beforeState.copy(lastError = mapped)
                        )
                    }
                    feedbackController.showError(mapped.message(isHi))
                    onResult(false)
                }
        } finally {
            _childLinkLoadingKeys.value = _childLinkLoadingKeys.value - childKey
        }
    }
}

fun SchoolViewModel.removeLinkedGuardian(
    childKey: String,
    guardianUid: String,
    schoolDocId: String = uiState.value.activeSchoolDocId,
    onResult: (Boolean) -> Unit = {}
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!ParentBridgeAccessPolicy.canRemoveGuardian(state.accessProfile, schoolDocId)) {
        val mapped = ParentLinkErrorMapper.mapError(
            operation = ParentLinkOperation.REMOVE_GUARDIAN,
            throwable = com.google.firebase.firestore.FirebaseFirestoreException(
                "Permission denied",
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId
        )
        feedbackController.showError(mapped.message(isHi))
        onResult(false)
        return
    }
    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        val beforeState = _childLinkStates.value[childKey]
        // Optimistic UI update: remove guardianUid immediately
        if (beforeState != null) {
            _childLinkStates.value = _childLinkStates.value + (
                childKey to beforeState.copy(
                    guardianUids = beforeState.guardianUids.filterNot { it == guardianUid },
                    lastError = null
                )
            )
        }
        try {
            parentLinkRepo.removeGuardian(orgId, childKey, guardianUid)
                .onSuccess {
                    childSummaryPublisher.recordExternalTrigger(
                        childKey = childKey,
                        trigger = ChildSummaryTrigger.GUARDIAN_LINK,
                        outcome = "UNLINKED",
                        publishedAtMs = System.currentTimeMillis()
                    )
                    busViewerPublisher.removeGuardianFromChildCache(childKey, guardianUid)
                    val student = uiState.value.allStudents.firstOrNull { uiState.value.studentDocIdFor(it.id) == childKey }
                    if (student != null && student.usesTransport) {
                        publishBusViewersImmediateForStudentChange(
                            schoolDocId = schoolDocId,
                            affectedStudents = listOf(student),
                            trigger = com.example.domain.BusViewerTrigger.GUARDIAN_LINK_OR_UNLINK
                        )
                    }
                    feedbackController.showSuccess(
                        suiteUiStr(isHi, "अभिभावक का Parent App एक्सेस हटाया गया।", "Removed guardian from Parent App access.")
                    )
                    loadChildParentLinkState(childKey)
                    onResult(true)
                }
                .onFailure { err ->
                    val mapped = ParentLinkErrorMapper.mapError(
                        operation = ParentLinkOperation.REMOVE_GUARDIAN,
                        throwable = err,
                        accessProfile = state.accessProfile,
                        schoolDocId = schoolDocId
                    )
                    if (beforeState != null) {
                        _childLinkStates.value = _childLinkStates.value + (
                            childKey to beforeState.copy(lastError = mapped)
                        )
                    }
                    feedbackController.showError(mapped.message(isHi))
                    onResult(false)
                }
        } finally {
            _childLinkLoadingKeys.value = _childLinkLoadingKeys.value - childKey
        }
    }
}

// =============================================================================
// OWNER / ADMIN 7-STEP LIVE SELF-TEST (DIAGNOSTICS)
// =============================================================================

fun SchoolViewModel.runParentLinkSelfTest(
    student: StudentEntity,
    backendOverride: ParentLinkSelfTestBackend? = null,
    onReportUpdated: (ParentLinkSelfTestReport) -> Unit
) {
    val state = uiState.value
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val childKey = state.studentDocIdFor(student.id)
    val userUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }

    val backend = backendOverride ?: FirestoreParentLinkSelfTestBackend(
        dbProvider = { orgRepo.db },
        parentLinkRepo = parentLinkRepo,
        childSummaryPublisher = childSummaryPublisher,
        summaryBuilderForChildKey = { targetChildKey, existingGuardians ->
            val st = uiState.value.allStudents.firstOrNull {
                uiState.value.studentDocIdFor(it.id) == targetChildKey
            } ?: student
            buildChildSummarySnapshot(
                student = st,
                studentDocId = targetChildKey,
                schoolDocId = schoolDocId,
                state = uiState.value,
                existingGuardiansOverride = existingGuardians
            )
        }
    )

    viewModelScope.launch {
        val finalReport = ParentLinkSelfTestRunner.execute(
            orgId = orgId,
            schoolId = schoolDocId,
            childKey = childKey,
            userUid = userUid,
            accessProfile = state.accessProfile,
            backend = backend,
            onProgress = onReportUpdated
        )
        onReportUpdated(finalReport)
        if (childKey.isNotBlank()) {
            loadChildParentLinkState(childKey)
        }
    }
}

// =============================================================================
// OWNER / ADMIN MANUAL "SYNC PARENT DATA" TOOL (SETTINGS / MANAGE)
// =============================================================================

fun SchoolViewModel.startManualParentDataSync(
    resumeFromLastIndex: Boolean = false
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!ParentBridgeAccessPolicy.canRunManualParentSync(state.accessProfile)) {
        feedbackController.showError(
            suiteUiStr(isHi, "केवल संस्था स्वामी या एडमिन ही अभिभावक ऐप डेटा सिंक कर सकते हैं।", "Only Owner / Admin can sync Parent App data.")
        )
        return
    }
    if (orgId.isBlank()) return

    val session = state.filter.session
    val nowMs = System.currentTimeMillis()
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)

    // Respect plan rules: sync active children for the current session only (no extra cost for expired LEFT).
    val summaries = state.allStudents.mapNotNull { st ->
        val schoolDocId = state.schoolDocIdByLongId[st.schoolId] ?: return@mapNotNull null
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank()) return@mapNotNull null
        if (session.isNotBlank() && !st.session.equals(session, ignoreCase = true)) return@mapNotNull null
        if (!StudentLifecycle.isActive(st, studentDocId = sid, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
            return@mapNotNull null
        }
        buildChildSummarySnapshot(st, sid, schoolDocId, state, nowMs)
    }

    if (summaries.isEmpty()) {
        feedbackController.showInfo(
            suiteUiStr(isHi, "सिंक करने के लिए कोई सक्रिय छात्र नहीं मिला।", "No active students found to sync for this session.")
        )
        return
    }

    childSummaryPublisher.startManualSync(
        orgId = orgId,
        summaries = summaries,
        resumeFromLastIndex = resumeFromLastIndex
    ) { progress: ParentSyncProgress ->
        if (progress.isCancelled) {
            feedbackController.showInfo(
                com.example.domain.i18n.suiteUiFmt(
                    isHi,
                    "पैरेंट डेटा सिंक रोका गया ({0}/{1})।",
                    "Parent data sync paused ({0}/{1}).",
                    progress.processed,
                    progress.total
                )
            )
        } else if (progress.isCompleted) {
            val msg = com.example.domain.i18n.suiteUiFmt(
                isHi,
                "पैरेंट डेटा सिंक पूरा: {0} अपडेट, {1} अपरिवर्तित।",
                "Parent data sync complete: {0} written, {1} unchanged.",
                progress.written,
                progress.skippedUnchanged
            )
            if (progress.failed > 0) {
                feedbackController.showInfo(
                    com.example.domain.i18n.suiteUiFmt(
                        isHi,
                        "{0} ({1} पुनः प्रयास हेतु कतार में)",
                        "{0} ({1} queued for retry)",
                        msg,
                        progress.failed
                    )
                )
            } else {
                feedbackController.showSuccess(msg)
            }
        }
    }
}

fun SchoolViewModel.cancelManualParentDataSync() {
    childSummaryPublisher.cancelManualSync()
}
