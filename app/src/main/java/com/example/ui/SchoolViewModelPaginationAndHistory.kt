package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CollectionQueryLimits
import com.example.domain.BackupExportLogRecord
import com.example.domain.BulkImportLogRecord
import com.example.domain.CashBookAuditLogRecord
import com.example.domain.ClassDiaryHistoryRecord
import com.example.domain.FeeAuditLogRecord
import com.example.domain.FeeMessageSentLog
import com.example.domain.MarksheetRegisterAccessEvaluator
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.OrgAccessEvaluator
import com.example.domain.StockTransferRecord
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceSheet
import com.example.domain.TeacherAttendanceRecord
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

/**
 * In-memory state holding cursor-paginated log pages (`startAfter`) and one-shot historical
 * attendance records loaded on demand for Task N9-b2.
 */
internal data class PaginationAndHistoryState(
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
    val loadedStudentAttendanceFullSessions: Set<String> = emptySet(),

    val historicalTeacherAttendanceRecords: List<TeacherAttendanceRecord> = emptyList(),
    val loadedTeacherAttendanceMonths: Set<String> = emptySet(),

    val pagedMarksheetRegisters: List<MarksheetRegisterRecord> = emptyList(),
    val marksheetRegistersExhausted: Boolean = false,
    val isLoadingMoreMarksheetRegisters: Boolean = false,

    // Task D3-A: Cursor-paginated older pages (max 5 pages per session) for bounded history logs
    val pagedCashBookAuditLogs: List<CashBookAuditLogRecord> = emptyList(),
    val cashBookAuditLogsPagesLoaded: Int = 0,
    val cashBookAuditLogsExhausted: Boolean = false,
    val isLoadingMoreCashBookAuditLogs: Boolean = false,

    val pagedStockTransfers: List<StockTransferRecord> = emptyList(),
    val stockTransfersPagesLoaded: Int = 0,
    val stockTransfersExhausted: Boolean = false,
    val isLoadingMoreStockTransfers: Boolean = false,

    val pagedBulkImportLogs: List<BulkImportLogRecord> = emptyList(),
    val bulkImportLogsPagesLoaded: Int = 0,
    val bulkImportLogsExhausted: Boolean = false,
    val isLoadingMoreBulkImportLogs: Boolean = false,

    val pagedBackupExportLogs: List<BackupExportLogRecord> = emptyList(),
    val backupExportLogsPagesLoaded: Int = 0,
    val backupExportLogsExhausted: Boolean = false,
    val isLoadingMoreBackupExportLogs: Boolean = false,

    val pagedClassDiaryHistory: List<ClassDiaryHistoryRecord> = emptyList(),
    val classDiaryHistoryPagesLoaded: Int = 0,
    val classDiaryHistoryExhausted: Boolean = false,
    val isLoadingMoreClassDiaryHistory: Boolean = false
)

fun SchoolViewModel.loadMoreAuditLogs() {
    val current = _paginationAndHistory.value
    if (current.isLoadingMoreAuditLogs || current.auditLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile()
    if (!OrgAccessEvaluator.isOwner(profile)) return

    _paginationAndHistory.value = current.copy(isLoadingMoreAuditLogs = true)
    viewModelScope.launch {
        orgRepo.fetchNextAuditLogsPage(orgId)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedAuditLogs + page.items).distinctBy { it.id }
                _paginationAndHistory.value = prev.copy(
                    pagedAuditLogs = mergedPaged,
                    auditLogsExhausted = !page.hasMore,
                    isLoadingMoreAuditLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreAuditLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने ऑडिट लॉग लोड नहीं हो सके।", "Unable to load older audit logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreFeeAuditLogs() {
    val current = _paginationAndHistory.value
    if (current.isLoadingMoreFeeAuditLogs || current.feeAuditLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreFeeAuditLogs = true)
    viewModelScope.launch {
        phase9Repo.fetchNextFeeAuditLogsPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedFeeAuditLogs + page.items).distinctBy { it.id }
                _paginationAndHistory.value = prev.copy(
                    pagedFeeAuditLogs = mergedPaged,
                    feeAuditLogsExhausted = !page.hasMore,
                    isLoadingMoreFeeAuditLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreFeeAuditLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने शुल्क ऑडिट लॉग लोड नहीं हो सके।", "Unable to load older fee audit logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreFeeMessageSentLogs() {
    val current = _paginationAndHistory.value
    if (current.isLoadingMoreFeeMessageSentLogs || current.feeMessageSentLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreFeeMessageSentLogs = true)
    viewModelScope.launch {
        phase9Repo.fetchNextFeeMessageSentLogsPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedFeeMessageSentLogs + page.items).distinctBy { it.id }
                _paginationAndHistory.value = prev.copy(
                    pagedFeeMessageSentLogs = mergedPaged,
                    feeMessageSentLogsExhausted = !page.hasMore,
                    isLoadingMoreFeeMessageSentLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreFeeMessageSentLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने भेजे गए शुल्क संदेश लोड नहीं हो सके।", "Unable to load older sent fee messages.")))
            }
    }
}

fun SchoolViewModel.loadMoreMarkEditLogs(schoolDocId: String = uiState.value.activeSchoolDocId) {
    if (schoolDocId.isBlank()) return
    val current = _paginationAndHistory.value
    if (current.isLoadingMoreMarkEditLogs || schoolDocId in current.markEditLogsExhaustedSchools) return

    _paginationAndHistory.value = current.copy(isLoadingMoreMarkEditLogs = true)
    viewModelScope.launch {
        academicRepo.fetchNextMarkEditLogsPage(orgId, schoolDocId)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val existingForSchool = prev.pagedMarkEditLogsBySchool[schoolDocId].orEmpty()
                val mergedForSchool = (existingForSchool + page.items).distinctBy { it.id }
                val updatedMap = prev.pagedMarkEditLogsBySchool + (schoolDocId to mergedForSchool)
                val updatedExhausted = if (page.hasMore) {
                    prev.markEditLogsExhaustedSchools
                } else {
                    prev.markEditLogsExhaustedSchools + schoolDocId
                }
                _paginationAndHistory.value = prev.copy(
                    pagedMarkEditLogsBySchool = updatedMap,
                    markEditLogsExhaustedSchools = updatedExhausted,
                    isLoadingMoreMarkEditLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreMarkEditLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने अंक संपादन लॉग लोड नहीं हो सके।", "Unable to load older mark edit logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreStudentAttendanceEditLogs() {
    val current = _paginationAndHistory.value
    if (current.isLoadingMoreStudentAttendanceEditLogs || current.studentAttendanceEditLogsExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreStudentAttendanceEditLogs = true)
    viewModelScope.launch {
        studentAttendanceRepo.fetchNextAttendanceEditLogsPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedStudentAttendanceEditLogs + page.items).distinctBy { it.id }
                _paginationAndHistory.value = prev.copy(
                    pagedStudentAttendanceEditLogs = mergedPaged,
                    studentAttendanceEditLogsExhausted = !page.hasMore,
                    isLoadingMoreStudentAttendanceEditLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreStudentAttendanceEditLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने उपस्थिति संपादन लॉग लोड नहीं हो सके।", "Unable to load older attendance edit logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreMarksheetRegisters() {
    val current = _paginationAndHistory.value
    if (current.isLoadingMoreMarksheetRegisters || current.marksheetRegistersExhausted) return
    val profile = _ownMember.value?.toAccessProfile() ?: return
    if (!MarksheetRegisterAccessEvaluator.canViewRegister(profile)) return

    _paginationAndHistory.value = current.copy(isLoadingMoreMarksheetRegisters = true)
    viewModelScope.launch {
        marksheetRepo.fetchNextMarksheetRegisterPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedMarksheetRegisters + page.items).distinctBy { it.id }
                _paginationAndHistory.value = prev.copy(
                    pagedMarksheetRegisters = mergedPaged,
                    marksheetRegistersExhausted = !page.hasMore,
                    isLoadingMoreMarksheetRegisters = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreMarksheetRegisters = false)
                feedbackController.showError(
                    friendlyFirestoreErrorMessage(
                        err,
                        p10Label(
                            uiState.value.phase10HindiLabels,
                            "पुरानी मार्कशीट प्रविष्टियाँ लोड नहीं हो सकीं।",
                            "Unable to load older marksheet records."
                        )
                    )
                )
            }
    }
}

fun SchoolViewModel.loadMoreCashBookAuditLogs() {
    val state = uiState.value
    if (!state.isOnline) {
        feedbackController.showError(
            p10Label(
                state.phase10HindiLabels,
                "आप ऑफ़लाइन हैं — इंटरनेट जुड़ने के बाद पुराने रिकॉर्ड लोड करें।",
                "You are offline — connect to the internet to load older entries."
            )
        )
        return
    }
    val current = _paginationAndHistory.value
    if (!CollectionQueryLimits.canRequestNextHistoryPage(
            isOnline = state.isOnline,
            isLoading = current.isLoadingMoreCashBookAuditLogs,
            exhausted = current.cashBookAuditLogsExhausted,
            hasMoreFromServer = state.hasMoreCashBookAuditLogs,
            pagesLoaded = current.cashBookAuditLogsPagesLoaded
        )
    ) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreCashBookAuditLogs = true)
    viewModelScope.launch {
        phase10Repo.fetchNextCashBookAuditLogsPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedCashBookAuditLogs + page.items).distinctBy { it.id }
                val nextPages = prev.cashBookAuditLogsPagesLoaded + 1
                _paginationAndHistory.value = prev.copy(
                    pagedCashBookAuditLogs = mergedPaged,
                    cashBookAuditLogsPagesLoaded = nextPages,
                    cashBookAuditLogsExhausted = !page.hasMore || nextPages >= CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION,
                    isLoadingMoreCashBookAuditLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreCashBookAuditLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने रोकड़ बही ऑडिट लॉग लोड नहीं हो सके।", "Unable to load older Cash Book audit logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreStockTransfers() {
    val state = uiState.value
    if (!state.isOnline) {
        feedbackController.showError(
            p10Label(
                state.phase10HindiLabels,
                "आप ऑफ़लाइन हैं — इंटरनेट जुड़ने के बाद पुराने रिकॉर्ड लोड करें।",
                "You are offline — connect to the internet to load older entries."
            )
        )
        return
    }
    val current = _paginationAndHistory.value
    if (!CollectionQueryLimits.canRequestNextHistoryPage(
            isOnline = state.isOnline,
            isLoading = current.isLoadingMoreStockTransfers,
            exhausted = current.stockTransfersExhausted,
            hasMoreFromServer = state.hasMoreStockTransfers,
            pagesLoaded = current.stockTransfersPagesLoaded
        )
    ) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreStockTransfers = true)
    viewModelScope.launch {
        stockCatalogRepo.fetchNextStockTransfersPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedStockTransfers + page.items).distinctBy { it.id }
                val nextPages = prev.stockTransfersPagesLoaded + 1
                _paginationAndHistory.value = prev.copy(
                    pagedStockTransfers = mergedPaged,
                    stockTransfersPagesLoaded = nextPages,
                    stockTransfersExhausted = !page.hasMore || nextPages >= CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION,
                    isLoadingMoreStockTransfers = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreStockTransfers = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने स्टॉक ट्रांसफ़र लोड नहीं हो सके।", "Unable to load older stock transfers.")))
            }
    }
}

fun SchoolViewModel.loadMoreBulkImportLogs() {
    val state = uiState.value
    if (!state.isOnline) {
        feedbackController.showError(
            p10Label(
                state.phase10HindiLabels,
                "आप ऑफ़लाइन हैं — इंटरनेट जुड़ने के बाद पुराने रिकॉर्ड लोड करें।",
                "You are offline — connect to the internet to load older entries."
            )
        )
        return
    }
    val current = _paginationAndHistory.value
    if (!CollectionQueryLimits.canRequestNextHistoryPage(
            isOnline = state.isOnline,
            isLoading = current.isLoadingMoreBulkImportLogs,
            exhausted = current.bulkImportLogsExhausted,
            hasMoreFromServer = state.hasMoreBulkImportLogs,
            pagesLoaded = current.bulkImportLogsPagesLoaded
        )
    ) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreBulkImportLogs = true)
    viewModelScope.launch {
        phase14Repo.fetchNextBulkImportLogsPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedBulkImportLogs + page.items).distinctBy { it.id }
                val nextPages = prev.bulkImportLogsPagesLoaded + 1
                _paginationAndHistory.value = prev.copy(
                    pagedBulkImportLogs = mergedPaged,
                    bulkImportLogsPagesLoaded = nextPages,
                    bulkImportLogsExhausted = !page.hasMore || nextPages >= CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION,
                    isLoadingMoreBulkImportLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreBulkImportLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने आयात लॉग लोड नहीं हो सके।", "Unable to load older import logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreBackupExportLogs() {
    val state = uiState.value
    if (!state.isOnline) {
        feedbackController.showError(
            p10Label(
                state.phase10HindiLabels,
                "आप ऑफ़लाइन हैं — इंटरनेट जुड़ने के बाद पुराने रिकॉर्ड लोड करें।",
                "You are offline — connect to the internet to load older entries."
            )
        )
        return
    }
    val current = _paginationAndHistory.value
    if (!CollectionQueryLimits.canRequestNextHistoryPage(
            isOnline = state.isOnline,
            isLoading = current.isLoadingMoreBackupExportLogs,
            exhausted = current.backupExportLogsExhausted,
            hasMoreFromServer = state.hasMoreBackupExportLogs,
            pagesLoaded = current.backupExportLogsPagesLoaded
        )
    ) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreBackupExportLogs = true)
    viewModelScope.launch {
        phase14Repo.fetchNextBackupExportLogsPage(orgId, profile)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedBackupExportLogs + page.items).distinctBy { it.id }
                val nextPages = prev.backupExportLogsPagesLoaded + 1
                _paginationAndHistory.value = prev.copy(
                    pagedBackupExportLogs = mergedPaged,
                    backupExportLogsPagesLoaded = nextPages,
                    backupExportLogsExhausted = !page.hasMore || nextPages >= CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION,
                    isLoadingMoreBackupExportLogs = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreBackupExportLogs = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराने बैकअप लॉग लोड नहीं हो सके।", "Unable to load older backup logs.")))
            }
    }
}

fun SchoolViewModel.loadMoreClassDiaryHistory() {
    val state = uiState.value
    if (!state.isOnline) {
        feedbackController.showError(
            p10Label(
                state.phase10HindiLabels,
                "आप ऑफ़लाइन हैं — इंटरनेट जुड़ने के बाद पुराने रिकॉर्ड लोड करें।",
                "You are offline — connect to the internet to load older entries."
            )
        )
        return
    }
    val current = _paginationAndHistory.value
    if (!CollectionQueryLimits.canRequestNextHistoryPage(
            isOnline = state.isOnline,
            isLoading = current.isLoadingMoreClassDiaryHistory,
            exhausted = current.classDiaryHistoryExhausted,
            hasMoreFromServer = state.hasMoreClassDiaryHistory,
            pagesLoaded = current.classDiaryHistoryPagesLoaded
        )
    ) return
    val profile = _ownMember.value?.toAccessProfile() ?: return

    _paginationAndHistory.value = current.copy(isLoadingMoreClassDiaryHistory = true)
    viewModelScope.launch {
        phase18Repo.fetchNextClassDiaryHistoryPage(orgId, profile, state.ownTeacherScope)
            .onSuccess { page ->
                val prev = _paginationAndHistory.value
                val mergedPaged = (prev.pagedClassDiaryHistory + page.items).distinctBy { it.id }
                val nextPages = prev.classDiaryHistoryPagesLoaded + 1
                _paginationAndHistory.value = prev.copy(
                    pagedClassDiaryHistory = mergedPaged,
                    classDiaryHistoryPagesLoaded = nextPages,
                    classDiaryHistoryExhausted = !page.hasMore || nextPages >= CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION,
                    isLoadingMoreClassDiaryHistory = false
                )
            }
            .onFailure { err ->
                _paginationAndHistory.value = _paginationAndHistory.value.copy(isLoadingMoreClassDiaryHistory = false)
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "पुराना डायरी इतिहास लोड नहीं हो सका।", "Unable to load older diary history.")))
            }
    }
}

/**
 * Ensures student attendance sheets for a specific [yearMonth] (`YYYY-MM`) are loaded in memory.
 * - If [yearMonth] is the current month, the live listener already covers it.
 * - If [yearMonth] is a historical month and not yet cached, performs a one-shot `.get()`.
 */
fun SchoolViewModel.ensureStudentAttendanceMonthLoaded(yearMonth: String) {
    val normalized = yearMonth.trim()
    if (!CollectionQueryLimits.isValidYearMonth(normalized)) return
    if (normalized == CollectionQueryLimits.currentYearMonth()) return

    val current = _paginationAndHistory.value
    val activeSession = uiState.value.filter.session.trim()
    if (normalized in current.loadedStudentAttendanceMonths) return
    if (activeSession.isNotBlank() && activeSession in current.loadedStudentAttendanceFullSessions) return
    if (!inFlightStudentAttendanceMonths.add(normalized)) return

    viewModelScope.launch {
        try {
            val profile = _ownMember.value?.toAccessProfile() ?: return@launch
            studentAttendanceRepo.fetchStudentAttendanceForMonth(
                orgId = orgId,
                member = profile,
                yearMonth = normalized
            ).onSuccess { fetched ->
                val prev = _paginationAndHistory.value
                val merged = CollectionQueryLimits.mergeLiveWithHistoricalById(
                    liveItems = fetched,
                    historicalItems = prev.historicalStudentAttendanceSheets,
                    idSelector = { it.id }
                )
                _paginationAndHistory.value = prev.copy(
                    historicalStudentAttendanceSheets = merged,
                    loadedStudentAttendanceMonths = prev.loadedStudentAttendanceMonths + normalized
                )
            }
        } finally {
            inFlightStudentAttendanceMonths.remove(normalized)
        }
    }
}

/**
 * Ensures all student attendance sheets for [session] are loaded in memory via one-shot `.get()`
 * when full-session attendance views (Term Summary, Attendance Reports, Unified Student Profile,
 * Report Cards, Student Register, Safe Rename/Delete) are opened.
 */
fun SchoolViewModel.ensureFullSessionStudentAttendanceLoaded(session: String = uiState.value.filter.session) {
    val normSession = session.trim()
    if (normSession.isBlank()) return
    val current = _paginationAndHistory.value
    if (normSession in current.loadedStudentAttendanceFullSessions) return
    if (!inFlightStudentAttendanceSessions.add(normSession)) return

    viewModelScope.launch {
        try {
            awaitFullSessionStudentAttendanceLoaded(normSession)
        } finally {
            inFlightStudentAttendanceSessions.remove(normSession)
        }
    }
}

internal suspend fun SchoolViewModel.awaitFullSessionStudentAttendanceLoaded(
    session: String = uiState.value.filter.session
) {
    val normSession = session.trim()
    if (normSession.isBlank()) return
    val current = _paginationAndHistory.value
    if (normSession in current.loadedStudentAttendanceFullSessions) return

    val profile = _ownMember.value?.toAccessProfile() ?: return
    studentAttendanceRepo.fetchAllStudentAttendanceForSession(
        orgId = orgId,
        member = profile,
        session = normSession
    ).onSuccess { fetched ->
        val prev = _paginationAndHistory.value
        val merged = CollectionQueryLimits.mergeLiveWithHistoricalById(
            liveItems = fetched,
            historicalItems = prev.historicalStudentAttendanceSheets,
            idSelector = { it.id }
        )
        _paginationAndHistory.value = prev.copy(
            historicalStudentAttendanceSheets = merged,
            loadedStudentAttendanceFullSessions = prev.loadedStudentAttendanceFullSessions + normSession
        )
        kotlinx.coroutines.yield()
    }
}

/**
 * Ensures teacher attendance records for a specific [yearMonth] (`YYYY-MM`) are loaded in memory.
 * - If [yearMonth] is the current month, the lazy live listener (`ModuleKey.TEACHER_ATTENDANCE` /
 *   `ModuleKey.SALARY`) already covers it.
 * - If [yearMonth] is a historical month, performs a one-shot `.get()`.
 */
fun SchoolViewModel.ensureTeacherAttendanceMonthLoaded(yearMonth: String) {
    val normalized = yearMonth.trim()
    if (!CollectionQueryLimits.isValidYearMonth(normalized)) return
    if (normalized == CollectionQueryLimits.currentYearMonth()) return

    val current = _paginationAndHistory.value
    if (normalized in current.loadedTeacherAttendanceMonths) return
    if (!inFlightTeacherAttendanceMonths.add(normalized)) return

    viewModelScope.launch {
        try {
            awaitTeacherAttendanceMonthLoaded(normalized)
        } finally {
            inFlightTeacherAttendanceMonths.remove(normalized)
        }
    }
}

internal suspend fun SchoolViewModel.awaitTeacherAttendanceMonthLoaded(yearMonth: String) {
    val normalized = yearMonth.trim()
    if (!CollectionQueryLimits.isValidYearMonth(normalized)) return
    if (normalized == CollectionQueryLimits.currentYearMonth()) return
    val current = _paginationAndHistory.value
    if (normalized in current.loadedTeacherAttendanceMonths) return

    val profile = _ownMember.value?.toAccessProfile() ?: return
    teacherAttendanceRepo.fetchTeacherAttendanceForMonth(
        orgId = orgId,
        member = profile,
        yearMonth = normalized
    ).onSuccess { fetched ->
        val prev = _paginationAndHistory.value
        val merged = CollectionQueryLimits.mergeLiveWithHistoricalById(
            liveItems = fetched,
            historicalItems = prev.historicalTeacherAttendanceRecords,
            idSelector = { it.id }
        )
        _paginationAndHistory.value = prev.copy(
            historicalTeacherAttendanceRecords = merged,
            loadedTeacherAttendanceMonths = prev.loadedTeacherAttendanceMonths + normalized
        )
        kotlinx.coroutines.yield()
    }
}

internal fun SchoolViewModel.upsertHistoricalStudentAttendanceSheet(sheet: StudentAttendanceSheet) {
    val prev = _paginationAndHistory.value
    val updated = prev.historicalStudentAttendanceSheets.filterNot { it.id == sheet.id } + sheet
    _paginationAndHistory.value = prev.copy(historicalStudentAttendanceSheets = updated)
}

internal fun SchoolViewModel.upsertHistoricalTeacherAttendanceRecord(record: TeacherAttendanceRecord) {
    val prev = _paginationAndHistory.value
    val updated = prev.historicalTeacherAttendanceRecords.filterNot { it.id == record.id } + record
    _paginationAndHistory.value = prev.copy(historicalTeacherAttendanceRecords = updated)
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
    marksheetRepo.resetPagination(orgId)
    phase10Repo.resetCashBookAuditLogPagination(orgId)
    stockCatalogRepo.resetStockTransfersPagination(orgId)
    phase14Repo.resetHistoryLogPagination(orgId)
    phase18Repo.resetClassDiaryHistoryPagination(orgId)
}
