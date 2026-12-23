package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.ChildParentLinkState
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentInviteSlipBatchSummary
import com.example.domain.ParentInviteSlipFailure
import com.example.domain.ParentInviteSlipItem
import com.example.domain.ParentInviteSlipPlanResult
import com.example.domain.ParentInviteSlipPlanner
import com.example.domain.ParentLinkCodeEngine
import com.example.domain.ParentLinkCodeRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.StudentLifecycle
import com.example.ui.designsystem.SchoolIdentityLabels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * TASK D6-3 — ViewModel extensions and testable coordinator for printable class/section
 * Parent App link-code slips (text-only 4-up A4 PDF, NO QR).
 *
 * Strictly introduces ZERO new Firestore call sites: reuses existing
 * [SchoolViewModel.parentLinkRepo] methods (`fetchChildLinkState` and `createLinkCode`).
 * Enforces BOTH [PromotionContinuityFlags.isInviteSlipsEnabled] and
 * [ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode] inside every direct call path.
 */
data class ParentInviteSlipsGenerationResult(
    val pdfFile: File?,
    val slips: List<ParentInviteSlipItem>,
    val summary: ParentInviteSlipBatchSummary,
    val totalPageCount: Int
)

sealed interface ParentInviteSlipsActionResult {
    data class Success(val result: ParentInviteSlipsGenerationResult) : ParentInviteSlipsActionResult
    data class Refused(val reasonHi: String, val reasonEn: String) : ParentInviteSlipsActionResult
    data class Error(val messageHi: String, val messageEn: String) : ParentInviteSlipsActionResult
}

fun shouldShowParentInviteSlipsEntry(
    flagEnabled: Boolean,
    accessProfile: MemberAccessProfile?,
    schoolDocId: String
): Boolean = flagEnabled &&
    ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(accessProfile, schoolDocId)

/**
 * Direct-call gated runner shared by [SchoolViewModel.generateParentInviteSlipsPdf] and unit tests.
 * Refuses immediately when the Remote Config flag is OFF or when the caller lacks permission.
 */
suspend fun runParentInviteSlipBatch(
    featureEnabled: Boolean,
    accessProfile: MemberAccessProfile?,
    schoolDocId: String,
    plan: ParentInviteSlipPlanResult,
    schoolDisplayName: String,
    schoolAddress: String,
    schoolCodeDisplay: String,
    createNewCode: suspend (StudentEntity, String, Int) -> Result<ParentLinkCodeRecord>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
): Result<Pair<List<ParentInviteSlipItem>, ParentInviteSlipBatchSummary>> {
    if (!featureEnabled) {
        return Result.failure(IllegalStateException("INVITE_SLIPS_FLAG_OFF"))
    }
    if (!ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(accessProfile, schoolDocId)) {
        return Result.failure(SecurityException("INVITE_SLIPS_PERMISSION_DENIED"))
    }
    val ready = plan as? ParentInviteSlipPlanResult.Ready
        ?: return Result.failure(IllegalStateException("INVITE_SLIPS_PLAN_NOT_READY"))

    val slips = ArrayList<ParentInviteSlipItem>(ready.candidatesToProcess.size)
    val failures = ArrayList<ParentInviteSlipFailure>()
    var newlyIssuedCount = 0
    var reusedCount = 0

    val total = ready.candidatesToProcess.size
    for ((index, candidate) in ready.candidatesToProcess.withIndex()) {
        val existing = candidate.existingUsableCode
        if (existing != null) {
            slips.add(
                ParentInviteSlipPlanner.buildSlipItem(
                    childName = candidate.student.name,
                    classSection = candidate.classSection,
                    schoolName = schoolDisplayName,
                    schoolAddress = schoolAddress,
                    schoolCodeDisplay = schoolCodeDisplay,
                    record = existing,
                    reusedExistingCode = true
                )
            )
            reusedCount++
        } else {
            val res = try {
                createNewCode(candidate.student, candidate.childKey, ready.maxUsesForNewCodes)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            res.fold(
                onSuccess = { record ->
                    slips.add(
                        ParentInviteSlipPlanner.buildSlipItem(
                            childName = candidate.student.name,
                            classSection = candidate.classSection,
                            schoolName = schoolDisplayName,
                            schoolAddress = schoolAddress,
                            schoolCodeDisplay = schoolCodeDisplay,
                            record = record,
                            reusedExistingCode = false
                        )
                    )
                    newlyIssuedCount++
                },
                onFailure = { err ->
                    val rawReason = err.message?.trim().orEmpty()
                    val cleanReasonEn = if (rawReason.isNotBlank()) rawReason.take(90) else "Could not create link code"
                    val cleanReasonHi = if (rawReason.isNotBlank()) rawReason.take(90) else "लिंक कोड नहीं बन सका"
                    failures.add(
                        ParentInviteSlipFailure(
                            childName = candidate.student.name,
                            reasonHi = cleanReasonHi,
                            reasonEn = cleanReasonEn
                        )
                    )
                }
            )
        }
        onProgress(index + 1, total)
    }

    val summary = ParentInviteSlipBatchSummary(
        newlyIssuedCount = newlyIssuedCount,
        reusedCount = reusedCount,
        skippedAlreadyLinkedCount = ready.alreadyLinkedCount,
        skippedUnsyncedCount = ready.skippedUnsyncedCount,
        deferredOverCapCount = ready.deferredOverCapCount,
        failures = failures
    )
    return Result.success(slips to summary)
}

fun SchoolViewModel.previewParentInviteSlips(
    selectedClassName: String,
    selectedSection: String,
    onResult: (ParentInviteSlipPlanResult) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!PromotionContinuityFlags.isInviteSlipsEnabled()) {
        onResult(ParentInviteSlipPlanResult.FlagDisabled())
        return
    }
    if (!ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(state.accessProfile, schoolDocId)) {
        onResult(ParentInviteSlipPlanResult.Denied())
        return
    }
    val activeSession = state.activeOrg?.settings?.currentSession?.ifBlank { state.settings.currentSession }
        ?: state.settings.currentSession
    val activeSchool = state.activeSchool
    val schoolStudents = state.allStudents.filter { it.schoolId == activeSchool.id }
    val tcIndex = StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    val matchingKeys = schoolStudents.mapNotNull { st ->
        val matchesSession = activeSession.isBlank() ||
            st.session.trim().equals(activeSession.trim(), ignoreCase = true)
        val matchesClass = selectedClassName.isBlank() ||
            st.className.trim().equals(selectedClassName.trim(), ignoreCase = true)
        val matchesSection = selectedSection.isBlank() ||
            st.section.trim().equals(selectedSection.trim(), ignoreCase = true)
        val childKey = state.studentDocIdFor(st.id).trim()
        if (!matchesSession || !matchesClass || !matchesSection || childKey.isEmpty()) {
            return@mapNotNull null
        }
        if (!StudentLifecycle.isActive(student = st, studentDocId = childKey, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
            return@mapNotNull null
        }
        childKey
    }.distinct().take(ParentInviteSlipPlanner.MAX_SLIPS_PER_BATCH)

    viewModelScope.launch {
        val statesMap = LinkedHashMap<String, ChildParentLinkState>(_childLinkStates.value)
        val nowMs = System.currentTimeMillis()
        // Reuse existing per-child read API (0 new Firestore call sites); skip children already cached unless uninspected.
        for (childKey in matchingKeys) {
            if (childKey !in statesMap && orgId.isNotBlank()) {
                val res = withContext(Dispatchers.IO) {
                    parentLinkRepo.fetchChildLinkState(
                        orgId = orgId,
                        childKey = childKey,
                        nowMs = nowMs,
                        canListCodes = true,
                        accessProfile = state.accessProfile,
                        schoolDocId = schoolDocId
                    )
                }
                res.onSuccess { fetched ->
                    statesMap[childKey] = fetched
                }
            }
        }
        _childLinkStates.value = statesMap

        val schoolName = SchoolIdentityLabels.schoolDisplayName(activeSchool, state.phase10HindiLabels)
        val orgCode = state.activeOrg?.code.orEmpty()
        val orgAliasCode = state.activeOrg?.aliasCode.orEmpty()
        val plan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = PromotionContinuityFlags.isInviteSlipsEnabled(),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId,
            activeSession = activeSession,
            selectedClassName = selectedClassName,
            selectedSection = selectedSection,
            allSchoolStudents = schoolStudents,
            studentDocIdByLongId = state.studentDocIdByLongId,
            certificates = state.schoolCertificates,
            childLinkStatesByKey = statesMap,
            orgCode = orgCode,
            schoolDisplayName = schoolName,
            schoolAddress = activeSchool.address,
            nowMs = nowMs,
            maxSlipsPerBatch = ParentInviteSlipPlanner.MAX_SLIPS_PER_BATCH,
            maxUsesForNewCodes = ParentLinkCodeEngine.MAX_USES_PER_CODE,
            aliasCode = orgAliasCode
        )
        onResult(plan)
    }
}

fun SchoolViewModel.generateParentInviteSlipsPdf(
    plan: ParentInviteSlipPlanResult.Ready,
    writePdfToFile: (
        slips: List<ParentInviteSlipItem>,
        summary: ParentInviteSlipBatchSummary,
        classSectionLabel: String,
        generatedAtMs: Long,
        isHindi: Boolean
    ) -> Result<Pair<File, Int>>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    onResult: (ParentInviteSlipsActionResult) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!PromotionContinuityFlags.isInviteSlipsEnabled()) {
        onResult(
            ParentInviteSlipsActionResult.Refused(
                reasonHi = "अभिभावक लिंक पर्चियाँ सुविधा अभी बंद है।",
                reasonEn = "Printable parent link slips feature is currently disabled."
            )
        )
        return
    }
    if (!ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(state.accessProfile, schoolDocId)) {
        onResult(
            ParentInviteSlipsActionResult.Refused(
                reasonHi = "इस भूमिका को अभिभावक लिंक पर्चियाँ बनाने की अनुमति नहीं है।",
                reasonEn = "Your role is not allowed to generate parent link slips."
            )
        )
        return
    }
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onResult(
            ParentInviteSlipsActionResult.Error(
                messageHi = "विद्यालय डेटा अभी सिंक नहीं हुआ है।",
                messageEn = "School data is not synced yet."
            )
        )
        return
    }

    val isHi = state.phase10HindiLabels
    val creatorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }
    val activeSchool = state.activeSchool
    val schoolName = SchoolIdentityLabels.schoolDisplayName(activeSchool, isHi)
    val orgCodeDisplay = ParentInviteSlipPlanner.formatSchoolCodeForSlip(
        state.activeOrg?.code.orEmpty(),
        state.activeOrg?.aliasCode.orEmpty()
    )

    viewModelScope.launch {
        val batchRes = runParentInviteSlipBatch(
            featureEnabled = PromotionContinuityFlags.isInviteSlipsEnabled(),
            accessProfile = state.accessProfile,
            schoolDocId = schoolDocId,
            plan = plan,
            schoolDisplayName = schoolName,
            schoolAddress = activeSchool.address,
            schoolCodeDisplay = orgCodeDisplay,
            createNewCode = { student, childKey, maxUses ->
                val nowMs = System.currentTimeMillis()
                val bootstrapSummary = buildChildSummarySnapshot(student, childKey, schoolDocId, state, nowMs)
                withContext(Dispatchers.IO) {
                    parentLinkRepo.createLinkCode(
                        orgId = orgId,
                        schoolId = schoolDocId,
                        childKey = childKey,
                        childName = student.name,
                        createdByUid = creatorUid,
                        bootstrapSummary = bootstrapSummary,
                        publisher = childSummaryPublisher,
                        maxUses = maxUses,
                        nowMs = nowMs
                    ).onSuccess { created ->
                        val curr = _childLinkStates.value[childKey] ?: ChildParentLinkState(childKey = childKey)
                        val updatedCodes = listOf(created) + curr.activeCodes.filterNot { it.code == created.code }
                        _childLinkStates.value = _childLinkStates.value + (
                            childKey to curr.copy(
                                summaryExists = true,
                                updatedAtMs = nowMs,
                                activeCodes = updatedCodes,
                                lastError = null
                            )
                        )
                    }
                }
            },
            onProgress = onProgress
        )

        batchRes.fold(
            onSuccess = { (slips, summary) ->
                val nowMs = System.currentTimeMillis()
                val genRes = withContext(Dispatchers.IO) {
                    writePdfToFile(slips, summary, plan.classSectionLabel, nowMs, isHi)
                }
                genRes.fold(
                    onSuccess = { (outFile, totalPages) ->
                        onResult(
                            ParentInviteSlipsActionResult.Success(
                                ParentInviteSlipsGenerationResult(
                                    pdfFile = outFile,
                                    slips = slips,
                                    summary = summary,
                                    totalPageCount = totalPages
                                )
                            )
                        )
                    },
                    onFailure = {
                        onResult(
                            ParentInviteSlipsActionResult.Error(
                                messageHi = "PDF फ़ाइल बनाने में समस्या आई।",
                                messageEn = "Failed to build the PDF file."
                            )
                        )
                    }
                )
            },
            onFailure = { err ->
                if (err is SecurityException || err.message == "INVITE_SLIPS_FLAG_OFF") {
                    onResult(
                        ParentInviteSlipsActionResult.Refused(
                            reasonHi = "अनुमति नहीं है या यह सुविधा बंद है।",
                            reasonEn = "Permission denied or feature is disabled."
                        )
                    )
                } else {
                    onResult(
                        ParentInviteSlipsActionResult.Error(
                            messageHi = "लिंक पर्चियाँ बनाने में समस्या आई।",
                            messageEn = "Failed to generate parent link slips."
                        )
                    )
                }
            }
        )
    }
}
