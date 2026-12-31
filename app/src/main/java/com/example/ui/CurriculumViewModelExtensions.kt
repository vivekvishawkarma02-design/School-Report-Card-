package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.domain.ChapterStatus
import com.example.domain.ChildSummaryTrigger
import com.example.domain.CurriculumAccessEvaluator
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumCopyAndTemplateEngine
import com.example.domain.CurriculumCsvImportEngine
import com.example.domain.CurriculumCsvImportResult
import com.example.domain.CurriculumDateMath
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumTemplateRecord
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.OrgRole
import kotlinx.coroutines.launch

/**
 * Single-step undo snapshot for teacher / manager chapter progress edits.
 */
data class CurriculumChapterUndoSnapshot(
    val planId: String,
    val schoolId: String,
    val chapterTitle: String,
    val previousChapter: CurriculumChapter,
    val updatedChapter: CurriculumChapter,
    val recordedAtMs: Long = System.currentTimeMillis()
)

fun SchoolViewModel.loadCurriculumForActiveSchool(forceRefresh: Boolean = false) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    if (!forceRefresh && schoolDocId in _curriculumLoadedSchools.value) return
    if (!state.canAccessCurriculum) return

    val isTeacherRole = state.accessProfile?.role == OrgRole.TEACHER
    val canManage = state.canManageCurriculum
    val session = state.filter.session

    viewModelScope.launch {
        _isLoadingCurriculum.value = true
        try {
            val plansRes = if (isTeacherRole) {
                val scope = state.effectiveOwnTeacherScope
                val assignedPairs = buildAssignedClassSubjectPairs(
                    schoolDocId = schoolDocId,
                    teacherScope = scope,
                    memberAssigned = state.accessProfile?.assignedClassSubjects.orEmpty()
                )
                curriculumRepo.fetchPlansForTeacher(orgId, schoolDocId, session, assignedPairs)
            } else {
                curriculumRepo.fetchPlansForSchool(orgId, schoolDocId)
            }

            plansRes.onSuccess { fetchedPlans ->
                _curriculumPlansBySchool.value = _curriculumPlansBySchool.value + (schoolDocId to fetchedPlans)
                _curriculumLoadedSchools.value = _curriculumLoadedSchools.value + schoolDocId
            }

            curriculumRepo.getThresholdSettings(orgId, schoolDocId).onSuccess { cfg ->
                _curriculumSettingsBySchool.value = _curriculumSettingsBySchool.value + (schoolDocId to cfg)
            }

            if (canManage) {
                curriculumRepo.fetchTemplatesForSchool(orgId, schoolDocId).onSuccess { tpls ->
                    _curriculumTemplatesBySchool.value = _curriculumTemplatesBySchool.value + (schoolDocId to tpls)
                }
            }
        } finally {
            _isLoadingCurriculum.value = false
        }
    }
}

private fun buildAssignedClassSubjectPairs(
    schoolDocId: String,
    teacherScope: com.example.domain.TeacherAccessScope?,
    memberAssigned: List<String>
): List<Pair<String, String>> {
    val out = linkedSetOf<Pair<String, String>>()
    if (teacherScope != null) {
        teacherScope.assignedClassSubjects.forEach { token ->
            val p = token.split("|")
            if (p.size >= 3 && p[0] == schoolDocId && p[1].isNotBlank() && p[2].isNotBlank()) {
                out.add(p[1] to p[2])
            }
        }
        teacherScope.assignedClassSectionSubjects.forEach { token ->
            val p = token.split("|")
            if (p.size >= 4 && p[0] == schoolDocId && p[1].isNotBlank() && p[3].isNotBlank()) {
                out.add(p[1] to p[3])
            }
        }
    } else {
        memberAssigned.forEach { token ->
            val p = token.split("|")
            when {
                p.size >= 4 && p[0] == schoolDocId -> out.add(p[1] to p[3])
                p.size == 3 && p[0] == schoolDocId -> out.add(p[1] to p[2])
            }
        }
    }
    return out.toList()
}

fun SchoolViewModel.saveCurriculumPlan(
    plan: CurriculumPlanRecord,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = plan.schoolId.ifBlank { state.activeSchoolDocId }
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onComplete(false, "Organisation or school not ready.")
        return
    }
    if (!CurriculumAccessEvaluator.canManageCurriculum(state.accessProfile, schoolDocId)) {
        onComplete(false, "Only Owner, Principal or Academic Manager can edit curriculum plans.")
        return
    }
    val docId = plan.id.ifBlank {
        CurriculumPlanRecord.makeDocId(schoolDocId, plan.session, plan.className, plan.subjectName)
    }
    val existingPlans = _curriculumPlansBySchool.value[schoolDocId].orEmpty()
    val existsInCloud = existingPlans.any { it.id == docId }
    val normalized = plan.copy(
        id = docId,
        schoolId = schoolDocId,
        chapters = plan.chapters.mapIndexed { idx, ch -> ch.normalized(idx + 1).copy(order = idx + 1) }
    )
    val actorName = state.currentMember?.name?.ifBlank { "Admin" } ?: "Admin"

    viewModelScope.launch {
        curriculumRepo.savePlan(orgId, normalized, existsInCloud, actorName)
            .onSuccess { saved ->
                val updatedList = existingPlans.filterNot { it.id == saved.id } + saved
                val nextMap = _curriculumPlansBySchool.value + (schoolDocId to updatedList)
                _curriculumPlansBySchool.value = nextMap
                scheduleChildSummarySyncForClassAllSections(
                    schoolDocId = schoolDocId,
                    session = saved.session,
                    className = saved.className,
                    trigger = ChildSummaryTrigger.CURRICULUM,
                    stateOverride = uiState.value.copy(curriculumPlansBySchool = nextMap)
                )
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "पाठ्यक्रम सेव हो गया: कक्षा {0} • {1}", "Curriculum saved: Class {0} • {1}", saved.className, saved.subjectName))
                onComplete(true, null)
            }
            .onFailure { err ->
                val msg = err.message ?: "Could not save curriculum plan."
                emitMessage(msg)
                onComplete(false, msg)
            }
    }
}

fun SchoolViewModel.deleteCurriculumPlan(
    plan: CurriculumPlanRecord,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank()) {
        onComplete(false, "Organisation not ready.")
        return
    }
    if (!CurriculumAccessEvaluator.canManageCurriculum(state.accessProfile, plan.schoolId)) {
        onComplete(false, "Only Owner, Principal or Academic Manager can delete curriculum plans.")
        return
    }
    viewModelScope.launch {
        curriculumRepo.deletePlan(orgId, plan.schoolId, plan.id, "${plan.className} ${plan.subjectName} (${plan.session})")
            .onSuccess {
                val cur = _curriculumPlansBySchool.value[plan.schoolId].orEmpty()
                val nextMap = _curriculumPlansBySchool.value + (plan.schoolId to cur.filterNot { it.id == plan.id })
                _curriculumPlansBySchool.value = nextMap
                scheduleChildSummarySyncForClassAllSections(
                    schoolDocId = plan.schoolId,
                    session = plan.session,
                    className = plan.className,
                    trigger = ChildSummaryTrigger.CURRICULUM,
                    stateOverride = uiState.value.copy(curriculumPlansBySchool = nextMap)
                )
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "योजना हटाई गई: कक्षा {0} • {1}", "Deleted plan: Class {0} • {1}", plan.className, plan.subjectName))
                onComplete(true, null)
            }
            .onFailure { err ->
                val msg = err.message ?: "Could not delete plan."
                emitMessage(msg)
                onComplete(false, msg)
            }
    }
}

/**
 * Optimistic offline-tolerant chapter progress update for Teacher or Manager.
 * Stores a single-step Undo snapshot so the user can reverse the last change in 1 tap.
 */
fun SchoolViewModel.updateCurriculumChapterProgress(
    plan: CurriculumPlanRecord,
    chapterId: String,
    newStatus: ChapterStatus,
    actualCompletedDate: String,
    teacherNote: String,
    recordUndo: Boolean = true,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank()) {
        onComplete(false, "Organisation not ready.")
        return
    }
    val canUpdate = CurriculumAccessEvaluator.canUpdateChapterProgress(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = plan.schoolId,
        className = plan.className,
        subjectName = plan.subjectName,
        aliasSet = state.activeSchoolAliasSet
    )
    if (!canUpdate) {
        onComplete(false, "You can only update progress for your assigned class & subject.")
        return
    }
    val existingChapter = plan.chapters.firstOrNull { it.id == chapterId }
    if (existingChapter == null) {
        onComplete(false, "Chapter not found.")
        return
    }
    val cleanDate = if (newStatus == ChapterStatus.COMPLETED) {
        actualCompletedDate.trim().ifBlank { CurriculumDateMath.todayIstIso() }
    } else ""
    if (newStatus == ChapterStatus.COMPLETED && !CurriculumDateMath.isDateWithinSession(cleanDate, plan.session)) {
        onComplete(false, "Completion date must be a valid date within session ${plan.session} (e.g. ${CurriculumDateMath.todayIstIso()}).")
        return
    }

    val uid = state.currentMember?.uid.orEmpty()
    val updatedChapter = existingChapter.copy(
        status = newStatus,
        actualCompletedDate = cleanDate,
        completedByUid = if (newStatus == ChapterStatus.COMPLETED) uid else "",
        teacherNote = teacherNote.trim().take(com.example.domain.CurriculumLimits.MAX_TEACHER_NOTE_LENGTH)
    ).normalized(existingChapter.order)

    val updatedPlan = plan.copy(
        chapters = plan.chapters.map { if (it.id == chapterId) updatedChapter else it },
        hasPendingWrites = true
    )

    // Optimistic local state update (instant feedback + offline resilience)
    val prevSchoolList = _curriculumPlansBySchool.value[plan.schoolId].orEmpty()
    val nextSchoolList = prevSchoolList.map { if (it.id == plan.id) updatedPlan else it }
    _curriculumPlansBySchool.value = _curriculumPlansBySchool.value + (plan.schoolId to nextSchoolList)

    if (recordUndo) {
        _lastCurriculumUndo.value = CurriculumChapterUndoSnapshot(
            planId = plan.id,
            schoolId = plan.schoolId,
            chapterTitle = existingChapter.title,
            previousChapter = existingChapter,
            updatedChapter = updatedChapter
        )
    }

    val actorName = state.currentMember?.name?.ifBlank { "Teacher" } ?: "Teacher"
    viewModelScope.launch {
        curriculumRepo.updateChapterProgress(orgId, updatedPlan, actorName)
            .onSuccess { synced ->
                val cur = _curriculumPlansBySchool.value[plan.schoolId].orEmpty()
                val nextMap = _curriculumPlansBySchool.value + (
                    plan.schoolId to cur.map { if (it.id == synced.id) synced.copy(hasPendingWrites = false) else it }
                )
                _curriculumPlansBySchool.value = nextMap
                scheduleChildSummarySyncForClassAllSections(
                    schoolDocId = plan.schoolId,
                    session = synced.session,
                    className = synced.className,
                    trigger = ChildSummaryTrigger.CURRICULUM,
                    stateOverride = uiState.value.copy(curriculumPlansBySchool = nextMap)
                )
                onComplete(true, null)
            }
            .onFailure { err ->
                // Revert optimistic change on server rejection (e.g. permission denied)
                _curriculumPlansBySchool.value = _curriculumPlansBySchool.value + (plan.schoolId to prevSchoolList)
                if (recordUndo) _lastCurriculumUndo.value = null
                val msg = err.message ?: "Could not save chapter progress."
                emitMessage(msg)
                onComplete(false, msg)
            }
    }
}

fun SchoolViewModel.undoLastCurriculumChapterChange(
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val snap = _lastCurriculumUndo.value ?: return
    val plan = _curriculumPlansBySchool.value[snap.schoolId]
        .orEmpty()
        .firstOrNull { it.id == snap.planId } ?: return
    _lastCurriculumUndo.value = null
    updateCurriculumChapterProgress(
        plan = plan,
        chapterId = snap.previousChapter.id,
        newStatus = snap.previousChapter.status,
        actualCompletedDate = snap.previousChapter.actualCompletedDate,
        teacherNote = snap.previousChapter.teacherNote,
        recordUndo = false
    ) { ok, err ->
        if (ok) emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "'{0}' पूर्ववत किया गया।", "Reverted '{0}'", snap.chapterTitle))
        onComplete(ok, err)
    }
}

fun SchoolViewModel.dismissCurriculumUndo() {
    _lastCurriculumUndo.value = null
}

fun SchoolViewModel.copyCurriculumPlanWithDateShift(
    sourcePlan: CurriculumPlanRecord,
    targetSession: String,
    targetClassName: String,
    targetSubjectName: String,
    shiftYears: Int,
    shiftDays: Int = 0,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val copied = CurriculumCopyAndTemplateEngine.copyPlanWithDateShift(
        source = sourcePlan,
        targetSchoolId = sourcePlan.schoolId,
        targetSession = targetSession,
        targetClassName = targetClassName,
        targetSubjectName = targetSubjectName,
        shiftYears = shiftYears,
        shiftDays = shiftDays
    )
    saveCurriculumPlan(copied, onComplete)
}

fun SchoolViewModel.previewCurriculumCsv(rawCsv: String): CurriculumCsvImportResult {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val session = state.filter.session
    val existing = state.curriculumPlansForSchool(schoolDocId)
    return CurriculumCsvImportEngine.parseCsv(
        rawCsv = rawCsv,
        schoolId = schoolDocId,
        session = session,
        existingPlans = existing
    )
}

fun SchoolViewModel.applyCurriculumCsvImport(
    importResult: CurriculumCsvImportResult,
    onComplete: (Int, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onComplete(0, "Organisation or school not ready.")
        return
    }
    if (!CurriculumAccessEvaluator.canManageCurriculum(state.accessProfile, schoolDocId)) {
        onComplete(0, "Only Owner, Principal or Academic Manager can import curriculum CSV.")
        return
    }
    if (importResult.plans.isEmpty()) {
        onComplete(0, "No valid chapters found to import.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { "Admin" } ?: "Admin"
    viewModelScope.launch {
        _isLoadingCurriculum.value = true
        var savedCount = 0
        var lastError: String? = null
        try {
            var currentPlans = _curriculumPlansBySchool.value[schoolDocId].orEmpty()
            val affectedClassSessions = LinkedHashSet<Pair<String, String>>()
            for (plan in importResult.plans) {
                val exists = currentPlans.any { it.id == plan.id }
                curriculumRepo.savePlan(orgId, plan, exists, actorName)
                    .onSuccess { saved ->
                        savedCount++
                        currentPlans = currentPlans.filterNot { it.id == saved.id } + saved
                        affectedClassSessions.add(saved.session to saved.className)
                    }
                    .onFailure { err ->
                        lastError = err.message ?: "Import save failed"
                    }
            }
            val nextMap = _curriculumPlansBySchool.value + (schoolDocId to currentPlans)
            _curriculumPlansBySchool.value = nextMap
            if (savedCount > 0) {
                val patchedState = uiState.value.copy(curriculumPlansBySchool = nextMap)
                for ((sess, cls) in affectedClassSessions) {
                    scheduleChildSummarySyncForClassAllSections(
                        schoolDocId = schoolDocId,
                        session = sess,
                        className = cls,
                        trigger = ChildSummaryTrigger.CURRICULUM,
                        stateOverride = patchedState
                    )
                }
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} पाठ्यक्रम योजनाएँ आयात की गईं ({1} अध्याय)।", "Imported {0} curriculum plan(s) ({1} chapters)", savedCount, importResult.validChapterCount))
            }
        } finally {
            _isLoadingCurriculum.value = false
        }
        onComplete(savedCount, lastError)
    }
}

fun SchoolViewModel.saveCurriculumTemplateFromPlan(
    plan: CurriculumPlanRecord,
    templateName: String,
    description: String,
    keepPlannedDates: Boolean,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank()) {
        onComplete(false, "Organisation not ready.")
        return
    }
    if (!CurriculumAccessEvaluator.canManageCurriculum(state.accessProfile, plan.schoolId)) {
        onComplete(false, "Only Owner, Principal or Academic Manager can save school templates.")
        return
    }
    val template = CurriculumCopyAndTemplateEngine.createTemplateFromPlan(
        plan = plan,
        templateName = templateName,
        description = description,
        keepPlannedDates = keepPlannedDates
    )
    val actorName = state.currentMember?.name?.ifBlank { "Admin" } ?: "Admin"
    viewModelScope.launch {
        curriculumRepo.saveTemplate(orgId, template, existsInCloud = false, actorName = actorName)
            .onSuccess { saved ->
                val cur = _curriculumTemplatesBySchool.value[plan.schoolId].orEmpty()
                _curriculumTemplatesBySchool.value = _curriculumTemplatesBySchool.value + (
                    plan.schoolId to (cur.filterNot { it.id == saved.id } + saved).sortedBy { it.name.lowercase() }
                )
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "स्कूल टेम्प्लेट '{0}' सेव हो गया।", "Saved school template '{0}'", saved.name))
                onComplete(true, null)
            }
            .onFailure { err ->
                val msg = err.message ?: "Could not save school template."
                emitMessage(msg)
                onComplete(false, msg)
            }
    }
}

fun SchoolViewModel.deleteCurriculumTemplate(
    template: CurriculumTemplateRecord,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    if (orgId.isBlank()) {
        onComplete(false, "Organisation not ready.")
        return
    }
    if (!CurriculumAccessEvaluator.canManageCurriculum(state.accessProfile, template.schoolId)) {
        onComplete(false, "Permission denied.")
        return
    }
    viewModelScope.launch {
        curriculumRepo.deleteTemplate(orgId, template.schoolId, template.id, template.name)
            .onSuccess {
                val cur = _curriculumTemplatesBySchool.value[template.schoolId].orEmpty()
                _curriculumTemplatesBySchool.value = _curriculumTemplatesBySchool.value + (
                    template.schoolId to cur.filterNot { it.id == template.id }
                )
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "टेम्प्लेट '{0}' हटाया गया।", "Deleted template '{0}'", template.name))
                onComplete(true, null)
            }
            .onFailure { err ->
                val msg = err.message ?: "Could not delete template."
                emitMessage(msg)
                onComplete(false, msg)
            }
    }
}

fun SchoolViewModel.applyCurriculumTemplateToClassSubject(
    template: CurriculumTemplateRecord,
    targetClassName: String,
    targetSubjectName: String,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val session = state.filter.session
    val targetDocId = CurriculumPlanRecord.makeDocId(schoolDocId, session, targetClassName, targetSubjectName)
    val existing = _curriculumPlansBySchool.value[schoolDocId].orEmpty().firstOrNull { it.id == targetDocId }
    val applied = CurriculumCopyAndTemplateEngine.applyTemplateToPlan(
        template = template,
        schoolId = schoolDocId,
        session = session,
        className = targetClassName,
        subjectName = targetSubjectName,
        existingPlan = existing
    )
    saveCurriculumPlan(applied, onComplete)
}

fun SchoolViewModel.saveCurriculumThresholdSettings(
    slightlyBehindPct: Int,
    behindPct: Int,
    onComplete: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val orgId = state.activeOrg?.id.orEmpty()
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onComplete(false, "School not ready.")
        return
    }
    if (!CurriculumAccessEvaluator.canManageCurriculum(state.accessProfile, schoolDocId)) {
        onComplete(false, "Only Owner, Principal or Academic Manager can change thresholds.")
        return
    }
    val settings = CurriculumThresholdSettings(
        schoolId = schoolDocId,
        slightlyBehindPct = slightlyBehindPct,
        behindPct = behindPct
    ).sanitized()
    val actorName = state.currentMember?.name?.ifBlank { "Admin" } ?: "Admin"
    viewModelScope.launch {
        curriculumRepo.saveThresholdSettings(orgId, settings, actorName)
            .onSuccess { saved ->
                _curriculumSettingsBySchool.value = _curriculumSettingsBySchool.value + (schoolDocId to saved)
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "गति सीमा सेव हो गई ({0}% / {1}%)।", "Saved pace thresholds ({0}% / {1}%)", saved.slightlyBehindPct, saved.behindPct))
                onComplete(true, null)
            }
            .onFailure { err ->
                val msg = err.message ?: "Could not save threshold settings."
                emitMessage(msg)
                onComplete(false, msg)
            }
    }
}
