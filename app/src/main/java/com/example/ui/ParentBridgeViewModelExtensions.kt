package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.ParentSyncProgress
import com.example.domain.BuiltChildSummary
import com.example.domain.ChildParentLinkState
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryTrigger
import com.example.domain.LeaveSubDateUtils
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentLinkCodeRecord
import com.example.domain.StudentLifecycle
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

/**
 * ViewModel extensions for TASK C1 — Parent Data Bridge:
 * - Builds [BuiltChildSummary] strictly from already-loaded in-memory state (zero full-collection reads).
 * - Debounces & batches summary writes via [SchoolViewModel.childSummaryPublisher].
 * - Provides single-child guardian link code creation, revocation, and Owner/Admin guardian removal.
 * - Provides Owner/Admin manual "Sync parent data" with determinate progress, cancel, and resume.
 */

fun SchoolViewModel.buildChildSummarySnapshot(
    student: StudentEntity,
    studentDocId: String,
    schoolDocId: String,
    state: SchoolUiState = uiState.value,
    nowMs: Long = System.currentTimeMillis()
): BuiltChildSummary {
    val school = state.schoolById(student.schoolId) ?: state.activeSchool
    val session = student.session.ifBlank { state.filter.session }
    val todayIso = LeaveSubDateUtils.todayIso()

    val feeAccount = runCatching { state.computeStudentFeeAccount(student) }.getOrNull()
    val feeStructure = state.feeStructureForSchool(schoolDocId, session)
    val studentMarks = state.allMarks.filter { it.studentId == student.id }
    val subjectNames = resolveSubjectNamesForStudent(state, student)
    val calendar = state.schoolCalendars.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    }

    val studentFeeOverride = state.feeOverrideForStudent(studentDocId, schoolDocId, session)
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
            existingGuardianUids = _childLinkStates.value[studentDocId]?.guardianUids.orEmpty(),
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
            feePolicy = state.feePolicyForSchool(schoolDocId),
            feeOverride = studentFeeOverride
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
    forceWrite: Boolean = false
) {
    if (orgId.isBlank() || studentDocId.isBlank() || schoolDocId.isBlank()) return
    val state = uiState.value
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
}

fun SchoolViewModel.scheduleChildSummarySyncForStudentDocId(
    studentDocId: String,
    schoolDocId: String,
    trigger: ChildSummaryTrigger,
    forceWrite: Boolean = false
) {
    if (studentDocId.isBlank()) return
    val state = uiState.value
    val student = state.allStudents.firstOrNull { state.studentDocIdFor(it.id) == studentDocId } ?: return
    scheduleChildSummarySyncForStudent(
        student = student,
        studentDocId = studentDocId,
        schoolDocId = schoolDocId.ifBlank { activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId },
        trigger = trigger,
        forceWrite = forceWrite
    )
}

fun SchoolViewModel.scheduleChildSummarySyncForClass(
    schoolDocId: String,
    session: String,
    className: String,
    section: String,
    trigger: ChildSummaryTrigger
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = uiState.value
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

fun SchoolViewModel.scheduleChildSummarySyncForSchool(
    schoolDocId: String,
    trigger: ChildSummaryTrigger
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = uiState.value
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

// =============================================================================
// SINGLE-CHILD GUARDIAN LINKING (STUDENT PROFILE)
// =============================================================================

fun SchoolViewModel.loadChildParentLinkState(childKey: String) {
    if (orgId.isBlank() || childKey.isBlank()) return
    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        try {
            parentLinkRepo.fetchChildLinkState(orgId = orgId, childKey = childKey)
                .onSuccess { linkState ->
                    _childLinkStates.value = _childLinkStates.value + (childKey to linkState)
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
        val msg = if (isHi) {
            "लिंक कोड बनाने के लिए Owner / Admin अनुमति आवश्यक है।"
        } else {
            "Owner or Admin access is required to create a Parent App link code."
        }
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }
    if (childKey.isBlank() || schoolDocId.isBlank()) {
        val msg = if (isHi) "छात्र का रिकॉर्ड अभी सिंक नहीं हुआ है।" else "Student record is not synced yet."
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    if (!StudentLifecycle.isActive(student, studentDocId = childKey, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
        val msg = if (isHi) {
            "विद्यालय छोड़ चुके छात्र के लिए नया लिंक कोड नहीं बनाया जा सकता।"
        } else {
            "Cannot create a new Parent App link code for a Left student."
        }
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }

    val currentLinkedCount = _childLinkStates.value[childKey]?.linkedCount ?: 0
    if (currentLinkedCount >= com.example.domain.ChildSummaryContract.MAX_GUARDIANS_PER_CHILD) {
        val msg = if (isHi) {
            "इस छात्र के लिए अधिकतम ${com.example.domain.ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} अभिभावक पहले से जुड़े हैं।"
        } else {
            "Maximum of ${com.example.domain.ChildSummaryContract.MAX_GUARDIANS_PER_CHILD} guardians are already linked."
        }
        feedbackController.showError(msg)
        onResult(false, null, msg)
        return
    }

    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        try {
            val bootstrapSummary = buildChildSummarySnapshot(student, childKey, schoolDocId, state)
            parentLinkRepo.createLinkCode(
                orgId = orgId,
                schoolId = schoolDocId,
                childKey = childKey,
                childName = student.name,
                createdByUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() },
                bootstrapSummary = bootstrapSummary,
                publisher = childSummaryPublisher,
                maxUses = maxUses
            ).onSuccess { record ->
                feedbackController.showSuccess(
                    if (isHi) "पैरेंट लिंक कोड ${record.code} तैयार है (7 दिन वैध)।"
                    else "Parent link code ${record.code} created (valid 7 days)."
                )
                loadChildParentLinkState(childKey)
                onResult(true, record, null)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(
                    err,
                    if (isHi) "लिंक कोड नहीं बन सका।" else "Could not create link code."
                )
                feedbackController.showError(msg)
                onResult(false, null, msg)
            }
        } finally {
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
        feedbackController.showError(
            if (isHi) "कोड रद्द करने की अनुमति नहीं है।" else "You do not have permission to revoke link codes."
        )
        onResult(false)
        return
    }
    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        try {
            parentLinkRepo.revokeLinkCode(orgId, code)
                .onSuccess {
                    feedbackController.showSuccess(
                        if (isHi) "लिंक कोड $code रद्द किया गया।" else "Revoked link code $code."
                    )
                    loadChildParentLinkState(childKey)
                    onResult(true)
                }
                .onFailure { err ->
                    feedbackController.showError(
                        friendlyFirestoreErrorMessage(
                            err,
                            if (isHi) "कोड रद्द नहीं हो सका।" else "Could not revoke link code."
                        )
                    )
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
    onResult: (Boolean) -> Unit = {}
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!ParentBridgeAccessPolicy.canRemoveGuardian(state.accessProfile)) {
        feedbackController.showError(
            if (isHi) "केवल Owner / Admin ही अभिभावक को हटा सकते हैं।"
            else "Only Owner / Admin can remove a linked guardian."
        )
        onResult(false)
        return
    }
    viewModelScope.launch {
        _childLinkLoadingKeys.value = _childLinkLoadingKeys.value + childKey
        try {
            parentLinkRepo.removeGuardian(orgId, childKey, guardianUid)
                .onSuccess {
                    feedbackController.showSuccess(
                        if (isHi) "अभिभावक का Parent App एक्सेस हटाया गया।"
                        else "Removed guardian from Parent App access."
                    )
                    loadChildParentLinkState(childKey)
                    onResult(true)
                }
                .onFailure { err ->
                    feedbackController.showError(
                        friendlyFirestoreErrorMessage(
                            err,
                            if (isHi) "अभिभावक को हटाया नहीं जा सका।" else "Could not remove guardian."
                        )
                    )
                    onResult(false)
                }
        } finally {
            _childLinkLoadingKeys.value = _childLinkLoadingKeys.value - childKey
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
            if (isHi) "केवल Owner / Admin ही Parent App डेटा सिंक कर सकते हैं।"
            else "Only Owner / Admin can sync Parent App data."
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
            if (isHi) "सिंक करने के लिए कोई सक्रिय छात्र नहीं मिला।"
            else "No active students found to sync for this session."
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
                if (isHi) "पैरेंट डेटा सिंक रोका गया (${progress.processed}/${progress.total})।"
                else "Parent data sync paused (${progress.processed}/${progress.total})."
            )
        } else if (progress.isCompleted) {
            val msg = if (isHi) {
                "पैरेंट डेटा सिंक पूरा: ${progress.written} अपडेट, ${progress.skippedUnchanged} अपरिवर्तित।"
            } else {
                "Parent data sync complete: ${progress.written} written, ${progress.skippedUnchanged} unchanged."
            }
            if (progress.failed > 0) {
                feedbackController.showInfo("$msg (${progress.failed} queued for retry)")
            } else {
                feedbackController.showSuccess(msg)
            }
        }
    }
}

fun SchoolViewModel.cancelManualParentDataSync() {
    childSummaryPublisher.cancelManualSync()
}
