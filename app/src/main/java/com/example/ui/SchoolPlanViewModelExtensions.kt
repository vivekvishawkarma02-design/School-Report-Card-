package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.AdsPolicyEngine
import com.example.domain.BillingCycleOption
import com.example.domain.BulkImportLimitEvaluation
import com.example.domain.OrgPlanDocument
import com.example.domain.OrgRole
import com.example.domain.SchoolPlanCatalog
import com.example.domain.SchoolPlanEngine
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.StudentAddLimitCheckResult
import kotlinx.coroutines.launch

/**
 * N7: Owner plan document fetch (1-shot), active-child count refresh (uses loaded active school
 * + lightweight Firestore `count()` aggregation for additional schools), and student-add limit checks.
 */
fun SchoolViewModel.refreshSchoolPlanAndActiveCount(
    forceRemoteCount: Boolean = true,
    notifyFeedback: Boolean = false
) {
    val member = _ownMember.value
    if (member != null && member.orgRole != OrgRole.OWNER) return
    if (orgId.isBlank()) return
    val isHindi = _phase10HindiLabels.value

    viewModelScope.launch {
        _isRefreshingPlanCount.value = true
        try {
            val fetchedDoc = orgRepo.fetchOrgPlanDocument(orgId).getOrNull()
            if (fetchedDoc != null) {
                _orgPlanDoc.value = fetchedDoc
                offlinePrefs.setCachedOrgPlanDocument(orgId, fetchedDoc)
            }

            val schools = _schoolsSnapshot.value.schools
            val filter = _filter.value
            val resolvedSchool = schools.firstOrNull { it.stableId == filter.schoolId }
                ?: schools.firstOrNull { it.active }
                ?: schools.firstOrNull()
            val activeSchoolDocId = resolvedSchool?.docId.orEmpty()
            val session = filter.session.ifBlank { _orgState.value?.settings?.currentSession.orEmpty() }

            val academicSnap = _academicSnapshot.value
            val activeSchoolCount = SchoolPlanEngine.countActiveStudentsInSession(
                students = academicSnap.students.map { it.entity },
                currentSession = session,
                studentDocIdByLongId = academicSnap.students.associate { it.entity.id to it.docId },
                certificates = _phase10Snapshot.value.certificates,
                schoolDocId = activeSchoolDocId.takeIf { it.isNotBlank() }
            )

            val otherSchools = schools.filter { it.docId.isNotBlank() && it.docId != activeSchoolDocId }
            val otherCounts = if (otherSchools.isNotEmpty() && (forceRemoteCount || _otherSchoolsActiveCounts.value.isEmpty())) {
                buildMap {
                    otherSchools.forEach { other ->
                        val res = orgRepo.countActiveStudentsForSchoolCountAggregate(
                            orgId = orgId,
                            schoolDocId = other.docId,
                            session = session
                        )
                        val existingFallback = _otherSchoolsActiveCounts.value[other.docId] ?: 0
                        put(other.docId, res.getOrElse { existingFallback })
                    }
                }.also { _otherSchoolsActiveCounts.value = it }
            } else {
                _otherSchoolsActiveCounts.value
            }

            val totalCount = activeSchoolCount + otherCounts
                .filterKeys { it != activeSchoolDocId }
                .values
                .sum()

            val serverNow = AdsPolicyEngine.serverNowMs(System.currentTimeMillis(), _serverClockOffsetMs.value)
            val remoteCfg = _remoteAdsConfig.value
            val trialDays = SchoolPlanCatalog.effectiveTrialDays(remoteCfg)
            val orgCreatedMs = _orgState.value?.createdAt?.toDate()?.time
            val currentDoc = fetchedDoc ?: _orgPlanDoc.value
            val trialEndsAtMs = currentDoc?.trialEndsAtMs?.takeIf { it > 0L }
                ?: if (trialDays > 0 && orgCreatedMs != null && orgCreatedMs > 0L) {
                    orgCreatedMs + trialDays * SchoolPlanCatalog.DAY_MS
                } else if (trialDays > 0) {
                    serverNow + trialDays * SchoolPlanCatalog.DAY_MS
                } else {
                    0L
                }
            val initialState = if (trialDays > 0 && trialEndsAtMs > serverNow) {
                SchoolPlanState.TRIAL_7D
            } else {
                SchoolPlanState.FREE
            }

            val updatedLocalDoc = (currentDoc ?: OrgPlanDocument(
                planId = SchoolPlanTier.AARAMBH.id,
                state = initialState,
                trialEndsAtMs = trialEndsAtMs
            )).copy(
                activeChildCount = totalCount,
                countedAtMs = serverNow
            )
            _orgPlanDoc.value = updatedLocalDoc
            offlinePrefs.setCachedOrgPlanDocument(orgId, updatedLocalDoc)

            val shouldSyncCloud = _isOnline.value && (
                fetchedDoc == null ||
                    fetchedDoc.activeChildCount != totalCount ||
                    (serverNow - fetchedDoc.countedAtMs) > (6 * 3_600_000L)
                )
            if (shouldSyncCloud) {
                orgRepo.syncOrgPlanCacheOrInitialize(
                    orgId = orgId,
                    activeChildCount = totalCount,
                    countedAtMs = serverNow,
                    trialEndsAtMs = trialEndsAtMs,
                    initialState = initialState
                )
            }

            if (notifyFeedback) {
                feedbackController.showInfo(
                    if (isHindi) "सक्रिय छात्रों की गिनती अपडेट हुई: $totalCount"
                    else "Active child count refreshed: $totalCount"
                )
            }
        } finally {
            _isRefreshingPlanCount.value = false
        }
    }
}

fun SchoolViewModel.checkCanAddNewStudentsForPlan(addingCount: Int = 1): StudentAddLimitCheckResult {
    val snapshot = uiState.value.orgPlanStatus
    return SchoolPlanEngine.checkCanAddNewStudents(
        planStatus = snapshot,
        addingCount = addingCount
    )
}

fun SchoolViewModel.evaluateBulkImportForPlan(
    addRowsCount: Int,
    updateRowsCount: Int
): BulkImportLimitEvaluation {
    val snapshot = uiState.value.orgPlanStatus
    return SchoolPlanEngine.evaluateBulkImportLimit(
        planStatus = snapshot,
        addRowsCount = addRowsCount,
        updateRowsCount = updateRowsCount
    )
}

fun SchoolViewModel.formatStudentLimitBlockedMessage(
    result: StudentAddLimitCheckResult,
    isHindi: Boolean
): String {
    val limitText = if (result.isUnlimitedDisplay) {
        if (isHindi) "असीमित" else "Unlimited"
    } else {
        result.currentLimit.toString()
    }
    val nextPlanName = result.recommendedPlan.displayName(isHindi)
    return if (isHindi) {
        "नया छात्र नहीं जोड़ा जा सकता — वर्तमान प्लान (${result.currentPlan.displayName(true)}) की सीमा ${result.activeCount}/$limitText पूरी हो गई है। मौजूदा छात्र, शुल्क व अंक पूरी तरह चालू रहेंगे। आगे बढ़ाने के लिए $nextPlanName प्लान चुनें।"
    } else {
        "Cannot add new student — current plan (${result.currentPlan.displayName(false)}) limit ${result.activeCount}/$limitText reached. Existing students, fees and marks remain editable. Upgrade to $nextPlanName to add more."
    }
}

fun SchoolViewModel.notifyStudentLimitBlocked(
    result: StudentAddLimitCheckResult
) {
    val isHindi = uiState.value.phase10HindiLabels
    val msg = formatStudentLimitBlockedMessage(result, isHindi)
    feedbackController.showError(msg)
}

@Suppress("UNUSED_PARAMETER")
fun SchoolViewModel.onSelectSetCPlanAction(
    tier: SchoolPlanTier,
    billingCycle: BillingCycleOption
) {
    val isHindi = uiState.value.phase10HindiLabels
    feedbackController.showInfo(
        resId = if (isHindi) R.string.school_plan_coming_next_update_hi else R.string.school_plan_coming_next_update_en
    )
}
