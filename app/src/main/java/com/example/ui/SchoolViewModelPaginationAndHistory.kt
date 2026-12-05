package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CollectionQueryLimits
import com.example.domain.FeeAuditLogRecord
import com.example.domain.FeeMessageSentLog
import com.example.domain.OrgAccessEvaluator
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceSheet
import com.example.domain.TeacherAttendanceRecord
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * In-memory cache of cursor-paginated older log pages (`startAfter`) and one-shot historical
 * month/session attendance sheets fetched on demand (Task N9-b2).
 *
 * Cleared automatically on logout, org switch, and access-revoked/reduced cache wipe.
 */
data class PaginationAndHistoryState(
    val pagedAuditLogs: List<CloudAuditLog> = emptyList(),
    val auditLogsExhausted: Boolean = false,
    val isLoadingMoreAuditLogs: Boolean = false,
    val pagedFeeAuditLogs: List<FeeAuditLogRecord> = emptyList(),
    val feeAuditLogsExhausted: Boolean = false,
    val isLoadingMoreFeeAuditLogs: Boolean = false,
    val pagedFeeMessageSentLogs: List<FeeMessageSentLog> = emptyList(),
    val feeMessageSentLogsExhausted: Boolean = false,
    val isLoadingMoreFeeMessageSentLogs: Boolean = false,
    val pagedMarkEditLogsBySchool: Map<String, List<CloudMarkEditLog>> = emptyMap(),
    val markEditLogsExhaustedSchools: Set<String> = emptySet(),
    val isLoadingMoreMarkEditLogs: Boolean = false,
    val pagedStudentAttendanceEditLogs: List<StudentAttendanceEditLog> = emptyList(),
    val studentAttendanceEditLogsExhausted: Boolean = false,
    val isLoadingMoreStudentAttendanceEditLogs: Boolean = false,
    val historicalStudentAttendanceSheets: List<StudentAttendanceSheet> = emptyList(),
    val loadedStudentAttendanceMonths: Set<String> = emptySet(),
    val loadedStudentAttendanceSessions: Set<String> = emptySet(),
    val historicalTeacherAttendanceRecords: List<TeacherAttendanceRecord> = emptyList(),
    val loadedTeacherAttendanceMonths: Set<String> = emptySet()
)

fun SchoolViewModel.loadMoreAuditLogs() {
    val cur = _paginationAndHistory.value
    if (cur.isLoadingMoreAuditLogs || cur.auditLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile()
    if (!OrgAccessEvaluator.isOwner(profile)) return

    _paginationAndHistory.update { it.copy(isLoadingMoreAuditLogs = true) }
    viewModelScope.launch {
        orgRepo.fetchNextAuditLogsPage(orgId)
            .onSuccess { page ->
                _paginationAndHistory.update { state ->
                    val merged = CollectionQueryLimits.mergePagedById(
                        liveItems = state.pagedAuditLogs,
                        pagedItems = page.items,
                        idSelector = { it.id },
                        sortKeySelector = { it.createdAt?.toDate()?.time ?: 0L }
                    )
                    state.copy(
                        pagedAuditLogs = merged,
                        auditLogsExhausted = !page.hasMore,
                        isLoadingMoreAuditLogs = false
                    )
                }
            }
            .onFailure { err ->
                _paginationAndHistory.update { it.copy(isLoadingMoreAuditLogs = false) }
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not load older audit logs."))
            }
    }
}

fun SchoolViewModel.loadMoreFeeAuditLogs() {
    val cur = _paginationAndHistory.value
    if (cur.isLoadingMoreFeeAuditLogs || cur.feeAuditLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.update { it.copy(isLoadingMoreFeeAuditLogs = true) }
    viewModelScope.launch {
        phase9Repo.fetchNextFeeAuditLogsPage(orgId, profile)
            .onSuccess { page ->
                _paginationAndHistory.update { state ->
                    val merged = CollectionQueryLimits.mergePagedById(
                        liveItems = state.pagedFeeAuditLogs,
                        pagedItems = page.items,
                        idSelector = { it.id },
                        sortKeySelector = { it.clientCreatedAtMs }
                    )
                    state.copy(
                        pagedFeeAuditLogs = merged,
                        feeAuditLogsExhausted = !page.hasMore,
                        isLoadingMoreFeeAuditLogs = false
                    )
                }
            }
            .onFailure { err ->
                _paginationAndHistory.update { it.copy(isLoadingMoreFeeAuditLogs = false) }
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not load older fee audit logs."))
            }
    }
}

fun SchoolViewModel.loadMoreFeeMessageSentLogs() {
    val cur = _paginationAndHistory.value
    if (cur.isLoadingMoreFeeMessageSentLogs || cur.feeMessageSentLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.update { it.copy(isLoadingMoreFeeMessageSentLogs = true) }
    viewModelScope.launch {
        phase9Repo.fetchNextFeeMessageSentLogsPage(orgId, profile)
            .onSuccess { page ->
                _paginationAndHistory.update { state ->
                    val merged = CollectionQueryLimits.mergePagedById(
                        liveItems = state.pagedFeeMessageSentLogs,
                        pagedItems = page.items,
                        idSelector = { it.id },
                        sortKeySelector = { it.sentAtMs }
                    )
                    state.copy(
                        pagedFeeMessageSentLogs = merged,
                        feeMessageSentLogsExhausted = !page.hasMore,
                        isLoadingMoreFeeMessageSentLogs = false
                    )
                }
            }
            .onFailure { err ->
                _paginationAndHistory.update { it.copy(isLoadingMoreFeeMessageSentLogs = false) }
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not load older fee reminder logs."))
            }
    }
}

fun SchoolViewModel.loadMoreMarkEditLogs() {
    val schoolDocId = uiState.value.activeSchoolDocId
    if (schoolDocId.isBlank()) return
    val cur = _paginationAndHistory.value
    if (cur.isLoadingMoreMarkEditLogs || schoolDocId in cur.markEditLogsExhaustedSchools) return

    _paginationAndHistory.update { it.copy(isLoadingMoreMarkEditLogs = true) }
    viewModelScope.launch {
        academicRepo.fetchNextMarkEditLogsPage(orgId, schoolDocId)
            .onSuccess { page ->
                _paginationAndHistory.update { state ->
                    val existing = state.pagedMarkEditLogsBySchool[schoolDocId].orEmpty()
                    val merged = CollectionQueryLimits.mergePagedById(
                        liveItems = existing,
                        pagedItems = page.items,
                        idSelector = { it.id },
                        sortKeySelector = { it.clientEditedAtMs.takeIf { ms -> ms > 0L } ?: (it.createdAt?.toDate()?.time ?: 0L) }
                    )
                    state.copy(
                        pagedMarkEditLogsBySchool = state.pagedMarkEditLogsBySchool + (schoolDocId to merged),
                        markEditLogsExhaustedSchools = if (page.hasMore) {
                            state.markEditLogsExhaustedSchools
                        } else {
                            state.markEditLogsExhaustedSchools + schoolDocId
                        },
                        isLoadingMoreMarkEditLogs = false
                    )
                }
            }
            .onFailure { err ->
                _paginationAndHistory.update { it.copy(isLoadingMoreMarkEditLogs = false) }
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not load older mark edit logs."))
            }
    }
}

fun SchoolViewModel.loadMoreStudentAttendanceEditLogs() {
    val cur = _paginationAndHistory.value
    if (cur.isLoadingMoreStudentAttendanceEditLogs || cur.studentAttendanceEditLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.update { it.copy(isLoadingMoreStudentAttendanceEditLogs = true) }
    viewModelScope.launch {
        studentAttendanceRepo.fetchNextAttendanceEditLogsPage(orgId, profile)
            .onSuccess { page ->
                _paginationAndHistory.update { state ->
                    val merged = CollectionQueryLimits.mergePagedById(
                        liveItems = state.pagedStudentAttendanceEditLogs,
                        pagedItems = page.items,
                        idSelector = { it.id },
                        sortKeySelector = { it.clientEditedAtMs }
                    )
                    state.copy(
                        pagedStudentAttendanceEditLogs = merged,
                        studentAttendanceEditLogsExhausted = !page.hasMore,
                        isLoadingMoreStudentAttendanceEditLogs = false
                    )
                }
            }
            .onFailure { err ->
                _paginationAndHistory.update { it.copy(isLoadingMoreStudentAttendanceEditLogs = false) }
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not load older attendance edit logs."))
            }
    }
}

fun SchoolViewModel.ensureStudentAttendanceMonthLoaded(yearMonth: String) {
    val cleanYm = yearMonth.trim().take(7)
    if (!CollectionQueryLimits.isValidYearMonth(cleanYm)) return
    if (cleanYm == CollectionQueryLimits.currentYearMonth()) return
    val state = _paginationAndHistory.value
    if (cleanYm in state.loadedStudentAttendanceMonths) return
    val activeSession = _filter.value.session.trim()
    if (activeSession.isNotBlank() && activeSession in state.loadedStudentAttendanceSessions) return
    val profile = _ownMember.value?.toAccessProfile() ?: return
    if (!inFlightStudentAttendanceMonths.add(cleanYm)) return

    viewModelScope.launch {
        try {
            studentAttendanceRepo.fetchStudentAttendanceForMonth(orgId, profile, cleanYm)
                .onSuccess { fetched ->
                    _paginationAndHistory.update { cur ->
                        cur.copy(
                            historicalStudentAttendanceSheets = CollectionQueryLimits.mergeLiveWithHistoricalById(
                                liveItems = fetched,
                                historicalItems = cur.historicalStudentAttendanceSheets,
                                idSelector = { it.id }
                            ),
                            loadedStudentAttendanceMonths = cur.loadedStudentAttendanceMonths + cleanYm
                        )
                    }
                }
        } finally {
            inFlightStudentAttendanceMonths.remove(cleanYm)
        }
    }
}

fun SchoolViewModel.ensureFullSessionStudentAttendanceLoaded(session: String = uiState.value.filter.session) {
    val cleanSession = session.trim()
    if (cleanSession.isBlank()) return
    if (cleanSession in _paginationAndHistory.value.loadedStudentAttendanceSessions) return
    viewModelScope.launch {
        awaitFullSessionStudentAttendanceLoaded(cleanSession)
    }
}

internal suspend fun SchoolViewModel.awaitFullSessionStudentAttendanceLoaded(
    session: String = uiState.value.filter.session
) {
    val cleanSession = session.trim()
    if (cleanSession.isBlank()) return
    if (cleanSession in _paginationAndHistory.value.loadedStudentAttendanceSessions) return
    val profile = _ownMember.value?.toAccessProfile() ?: return
    if (!inFlightStudentAttendanceSessions.add(cleanSession)) return
    try {
        studentAttendanceRepo.fetchAllStudentAttendanceForSession(orgId, profile, cleanSession)
            .onSuccess { fetched ->
                _paginationAndHistory.update { cur ->
                    cur.copy(
                        historicalStudentAttendanceSheets = CollectionQueryLimits.mergeLiveWithHistoricalById(
                            liveItems = fetched,
                            historicalItems = cur.historicalStudentAttendanceSheets,
                            idSelector = { it.id }
                        ),
                        loadedStudentAttendanceSessions = cur.loadedStudentAttendanceSessions + cleanSession
                    )
                }
            }
    } finally {
        inFlightStudentAttendanceSessions.remove(cleanSession)
    }
}

fun SchoolViewModel.ensureTeacherAttendanceMonthLoaded(yearMonth: String) {
    val cleanYm = yearMonth.trim().take(7)
    if (!CollectionQueryLimits.isValidYearMonth(cleanYm)) return
    if (cleanYm == CollectionQueryLimits.currentYearMonth()) return
    if (cleanYm in _paginationAndHistory.value.loadedTeacherAttendanceMonths) return
    viewModelScope.launch {
        awaitTeacherAttendanceMonthLoaded(cleanYm)
    }
}

internal suspend fun SchoolViewModel.awaitTeacherAttendanceMonthLoaded(yearMonth: String) {
    val cleanYm = yearMonth.trim().take(7)
    if (!CollectionQueryLimits.isValidYearMonth(cleanYm)) return
    if (cleanYm == CollectionQueryLimits.currentYearMonth()) return
    if (cleanYm in _paginationAndHistory.value.loadedTeacherAttendanceMonths) return
    val profile = _ownMember.value?.toAccessProfile() ?: return
    if (!inFlightTeacherAttendanceMonths.add(cleanYm)) return
    try {
        teacherAttendanceRepo.fetchTeacherAttendanceForMonth(orgId, profile, cleanYm)
            .onSuccess { fetched ->
                _paginationAndHistory.update { cur ->
                    cur.copy(
                        historicalTeacherAttendanceRecords = CollectionQueryLimits.mergeLiveWithHistoricalById(
                            liveItems = fetched,
                            historicalItems = cur.historicalTeacherAttendanceRecords,
                            idSelector = { it.id }
                        ),
                        loadedTeacherAttendanceMonths = cur.loadedTeacherAttendanceMonths + cleanYm
                    )
                }
            }
    } finally {
        inFlightTeacherAttendanceMonths.remove(cleanYm)
    }
}

internal fun SchoolViewModel.upsertHistoricalStudentAttendanceSheet(sheet: StudentAttendanceSheet) {
    if (sheet.date.take(7) == CollectionQueryLimits.currentYearMonth()) return
    _paginationAndHistory.update { cur ->
        cur.copy(
            historicalStudentAttendanceSheets = CollectionQueryLimits.mergeLiveWithHistoricalById(
                liveItems = listOf(sheet),
                historicalItems = cur.historicalStudentAttendanceSheets,
                idSelector = { it.id }
            )
        )
    }
}

internal fun SchoolViewModel.upsertHistoricalTeacherAttendanceRecord(record: TeacherAttendanceRecord) {
    if (record.date.take(7) == CollectionQueryLimits.currentYearMonth()) return
    _paginationAndHistory.update { cur ->
        cur.copy(
            historicalTeacherAttendanceRecords = CollectionQueryLimits.mergeLiveWithHistoricalById(
                liveItems = listOf(record),
                historicalItems = cur.historicalTeacherAttendanceRecords,
                idSelector = { it.id }
            )
        )
    }
}

internal fun SchoolViewModel.resetPaginationAndHistoryCache() {
    _paginationAndHistory.value = PaginationAndHistoryState()
    inFlightStudentAttendanceMonths.clear()
    inFlightStudentAttendanceSessions.clear()
    inFlightTeacherAttendanceMonths.clear()
    orgRepo.resetAuditLogPagination(orgId)
    academicRepo.resetMarkEditLogsPagination(orgId)
    studentAttendanceRepo.resetEditLogPagination(orgId)
    phase9Repo.resetFeePagination(orgId)
}
