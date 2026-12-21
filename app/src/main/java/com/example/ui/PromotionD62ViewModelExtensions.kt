package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.cloud.PromotionAuxCarryRepository
import com.example.data.cloud.PromotionContinuityFlags
import com.example.data.cloud.PromotionParentRepairRepository
import com.example.data.cloud.RepairApplyExecutionResult
import com.example.data.cloud.RepairUndoExecutionResult
import com.example.domain.AuxCarryInputRow
import com.example.domain.AuxCarryPreviewSummary
import com.example.domain.RepairPlan
import com.example.domain.RepairStudentMeta
import com.example.domain.RepairUndoEntry
import com.example.domain.SessionTransitionRecord
import com.example.domain.StudentPromotionDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * TASK D6-2 — ViewModel extensions for:
 * 1. Auxiliary student data carry-forward preview (Step 4)
 * 2. Owner-only post-promotion parent-link repair (dry-run, apply max 200, undo last run)
 *
 * Keeps `SchoolViewModel.kt` untouched and isolates D6-2 orchestration in one small file.
 */
fun SchoolViewModel.fetchAuxCarryPreviewForDrafts(
    fromSession: String,
    toSession: String,
    drafts: List<StudentPromotionDraft>,
    copyConcessionsAndInstallments: Boolean,
    onResult: (Result<AuxCarryPreviewSummary>) -> Unit
) {
    if (!PromotionContinuityFlags.isCarryAuxActive()) {
        onResult(
            Result.success(
                AuxCarryPreviewSummary(
                    fromSession = fromSession,
                    toSession = toSession,
                    collections = emptyList(),
                    copyConcessionsAndInstallments = copyConcessionsAndInstallments
                )
            )
        )
        return
    }
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank() || drafts.isEmpty()) {
        onResult(
            Result.success(
                AuxCarryPreviewSummary(
                    fromSession = fromSession,
                    toSession = toSession,
                    collections = emptyList(),
                    copyConcessionsAndInstallments = copyConcessionsAndInstallments
                )
            )
        )
        return
    }

    val rows = drafts.map { draft ->
        AuxCarryInputRow(
            oldStudentDocId = draft.oldStudentDocId,
            newStudentDocId = "stu_preview_${draft.oldStudentDocId}",
            decision = draft.decision,
            newStudentName = draft.student.name,
            newAdmNo = draft.student.admNo,
            newClassName = draft.toClassName,
            newSection = draft.toSection
        )
    }

    viewModelScope.launch(Dispatchers.IO) {
        val res = PromotionAuxCarryRepository().fetchAuxPreview(
            orgId = orgId,
            schoolId = schoolDocId,
            fromSession = fromSession,
            toSession = toSession,
            rows = rows,
            member = state.accessProfile,
            copyConcessionsAndInstallments = copyConcessionsAndInstallments,
            cachedLoans = state.libraryLoansForSchool(schoolDocId),
            cachedPromotions = state.promotionRecords
        )
        withContext(Dispatchers.Main) {
            onResult(res)
        }
    }
}

fun SchoolViewModel.runParentRepairDryRun(
    onResult: (Result<RepairPlan>) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val schoolMeta = state.allStudents
        .filter { it.schoolId == state.activeSchool.id }
        .associate { st ->
            val docId = state.studentDocIdByLongId[st.id] ?: "stu_${st.id}"
            docId to RepairStudentMeta(
                childKey = docId,
                displayName = st.name,
                className = st.className,
                section = st.section,
                rollNo = st.rollNo
            )
        }

    viewModelScope.launch(Dispatchers.IO) {
        val res = PromotionParentRepairRepository().dryRun(
            orgId = orgId,
            schoolId = schoolDocId,
            schoolDisplayName = state.activeSchool.name,
            member = state.accessProfile,
            studentMetaByDocId = schoolMeta
        )
        withContext(Dispatchers.Main) {
            onResult(res)
        }
    }
}

fun SchoolViewModel.applyParentRepairPlan(
    plan: RepairPlan,
    onResult: (Result<RepairApplyExecutionResult>) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    viewModelScope.launch(Dispatchers.IO) {
        val res = PromotionParentRepairRepository().applyRepair(
            orgId = orgId,
            schoolId = schoolDocId,
            member = state.accessProfile,
            plan = plan
        )
        withContext(Dispatchers.Main) {
            res.onSuccess { exec ->
                val hi = state.phase10HindiLabels
                val msg = if (hi) {
                    "मरम्मत पूरी: ${exec.succeededCount} सफल, ${exec.failedCount} विफल।"
                } else {
                    "Repair finished: ${exec.succeededCount} succeeded, ${exec.failedCount} failed."
                }
                emitMessage(msg)
            }.onFailure { err ->
                emitMessage(err.message ?: "Repair failed.")
            }
            onResult(res)
        }
    }
}

fun SchoolViewModel.undoLastParentRepairRun(
    undoEntries: List<RepairUndoEntry>,
    onResult: (Result<RepairUndoExecutionResult>) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    viewModelScope.launch(Dispatchers.IO) {
        val res = PromotionParentRepairRepository().undoLastRepair(
            orgId = orgId,
            schoolId = schoolDocId,
            member = state.accessProfile,
            undoEntries = undoEntries
        )
        withContext(Dispatchers.Main) {
            res.onSuccess { exec ->
                val hi = state.phase10HindiLabels
                val msg = if (hi) {
                    "पिछली मरम्मत वापस ली गई: ${exec.restoredCount} बहाल, ${exec.failedCount} विफल।"
                } else {
                    "Last repair undone: ${exec.restoredCount} restored, ${exec.failedCount} failed."
                }
                emitMessage(msg)
            }.onFailure { err ->
                emitMessage(err.message ?: "Undo failed.")
            }
            onResult(res)
        }
    }
}

internal fun SchoolViewModel.launchAuxCarryAfterPromotion(
    schoolDocId: String,
    fromSession: String,
    toSession: String,
    rows: List<AuxCarryInputRow>,
    copyConcessionsAndInstallments: Boolean,
    actorName: String
) {
    if (!PromotionContinuityFlags.isCarryAuxActive() || rows.isEmpty()) return
    val state = uiState.value
    viewModelScope.launch(Dispatchers.IO) {
        val res = PromotionAuxCarryRepository().carryAuxForPromotion(
            orgId = orgId,
            schoolId = schoolDocId,
            fromSession = fromSession,
            toSession = toSession,
            rows = rows,
            member = state.accessProfile,
            actorName = actorName,
            copyConcessionsAndInstallments = copyConcessionsAndInstallments,
            cachedLoans = state.libraryLoansForSchool(schoolDocId),
            cachedPromotions = state.promotionRecords
        )
        withContext(Dispatchers.Main) {
            res.onSuccess { exec ->
                if (!exec.skippedFlagOff && exec.writtenOpsCount > 0) {
                    val hi = state.phase10HindiLabels
                    emitMessage(
                        if (hi) "छात्र सहायक डेटा आगे बढ़ाया गया (${exec.writtenOpsCount} रिकॉर्ड)।"
                        else "Student auxiliary data carried forward (${exec.writtenOpsCount} records)."
                    )
                }
            }.onFailure { err ->
                val hi = state.phase10HindiLabels
                emitMessage(
                    if (hi) "प्रमोशन सहेजा गया; सहायक डेटा बाद में सुरक्षित रूप से दोहराया जा सकता है (${err.message ?: "error"})।"
                    else "Promotion saved; auxiliary carry can be retried safely (${err.message ?: "error"})."
                )
            }
        }
    }
}

internal suspend fun SchoolViewModel.undoAuxCarrySuspend(
    transition: SessionTransitionRecord,
    actorName: String
) {
    if (!PromotionContinuityFlags.isCarryAuxActive()) return
    val state = uiState.value
    PromotionAuxCarryRepository().undoAuxCarryForTransition(
        orgId = orgId,
        schoolId = transition.schoolId,
        toSession = transition.toSession,
        createdStudentDocIds = transition.createdStudentDocIds,
        member = state.accessProfile,
        actorName = actorName
    )
}
