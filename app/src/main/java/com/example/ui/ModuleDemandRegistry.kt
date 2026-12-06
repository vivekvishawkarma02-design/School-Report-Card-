package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Demand keys for lazy / split-lazy Firestore module listeners (N9-b1).
 *
 * Each key corresponds to one or more Firestore collections that are NOT needed on the cold-open
 * Home dashboard (or only needed when a specific module screen / PDF / backup flow is active).
 * Core Home & N9-b2 collections stay eager and unaffected.
 */
enum class ModuleKey {
    /** Full organization audit log (`auditLog`) — Members screen only. */
    AUDIT_LOG,

    /** Session promotion, class order, bulk import & backup export logs (`schoolClassOrders`, `sessionTransitions`, `promotionRecords`, `bulkImportLogs`, `backupExportLogs`). */
    SESSION_BACKUP,

    /** Authorized digital signatures & print configs (`schoolSignatures`, `schoolSignaturePrintConfigs`). */
    SIGNATURE,

    /** Student remarks & categories (`studentRemarks`, `studentRemarkCategories`). (`parentMeetings` stays eager for Home.) */
    REMARKS_PTM,

    /** Authorized pickups, gate passes & visitor entries (`studentAuthorizedPickups`, `gatePasses`, `visitorEntries`). */
    GATE_VISITOR,

    /** Full salary module (`salaryRuleConfigs`, `staffSalaryProfiles`, `staffSalaryAdvances`, `salaryMonthLocks`, `salaryAuditLogs`). (`salaryMonthlyRecords` / `ownSlips` stay eager for Home.) */
    SALARY,

    /** Exam hall rooms & seating plans (`examRooms`, `examSeatings`). (`examSchedules`, `examInvigilatorDuties` stay eager for Home.) */
    EXAMS_DETAIL,

    /** Inventory / stock transactions (`stockTransactions`). */
    STOCK,

    /** Transport settings (`transportSettings`). (`transportRoutes`, `transportVehicleDocuments` stay eager for Home.) */
    TRANSPORT_DETAIL,

    /** School certificates (`schoolCertificates`). */
    CERTIFICATES,

    /** Cash book audit trail (`cashBookAuditLogs`). */
    CASH_BOOK_AUDIT,

    /** School notices & fee audit trail (`schoolNotices`, `feeAuditLogs`). (`feeStructures`, `studentFeeOverrides`, `feeReceipts`, `feeMessageSentLogs` stay eager for Home.) */
    FEES_DETAIL,

    /** Class diary entries (for non-class-teachers) & class diary history (`classDiaryEntries`, `classDiaryHistory`). (Birthdays stay eager for Home.) */
    DIARY,

    // --- N9-b2: Remaining lazy listener groups ---

    /** Invite codes & saved custom roles (`inviteCodes`, `savedRoles`). (`members` & `joinRequests` stay eager for Manage badge & Home Needs Attention.) */
    MEMBERS_ADMIN,

    /** Deleted user tombstones (`deletedUsers`) used to render "deleted user" author labels on detail/audit screens. */
    DELETED_USERS,

    /** Co-scholastic grades & term attendance/remarks summaries (`schools/{schoolId}/coScholastic`, `schools/{schoolId}/termInfo`). */
    CO_SCHOLASTIC_TERM,

    /** Mark edit history (`schools/{schoolId}/markEditLogs`, bounded to latest 50 + cursor pagination). */
    MARK_EDIT_LOGS,

    /** Timetable admin metadata (`subjectRules`, `timetableUndoSnapshots`, and `timetableLayouts` when redundant with `periodStructures`). */
    TIMETABLE_ADMIN,

    /** Daily teacher attendance (`teacherAttendance`, bounded to current month + one-shot past-month fetch). */
    TEACHER_ATTENDANCE,

    /** Student attendance edit logs (`studentAttendanceEditLogs`, bounded to latest 50 + cursor pagination on org-wide read). */
    STUDENT_ATTENDANCE_LOGS,

    // --- Task R2: Owner-only Marksheet Register ---

    /** Issued marksheet register (`marksheetRegisters`, bounded to latest 50 + cursor pagination, Owner-only). */
    MARKSHEET_REGISTER
}

/**
 * Reference-counted demand registry with a per-module grace period.
 *
 * - Multiple callers calling [acquire] for the same [ModuleKey] keep the module active with a single
 *   upstream Firestore listener (combined with `distinctUntilChanged()` / `flatMapLatest` and N9-a's
 *   `SharedCollectionListeners`).
 * - When the last caller calls [release], the module stays in [activeModules] for
 *   [gracePeriodMillis] (default 30 seconds). If another caller calls [acquire] within that window,
 *   the pending teardown is cancelled with zero listener reconnect churn.
 * - [clear] immediately cancels all pending grace timers and empties [activeModules] (used on
 *   logout, org switch, access-revoked/reduced cache wipe, and `ViewModel.onCleared()`).
 */
class ModuleDemandRegistry(
    private val scope: CoroutineScope,
    private val gracePeriodMillis: Long = DEFAULT_GRACE_PERIOD_MS
) {
    private val lock = Any()
    private val refCounts = mutableMapOf<ModuleKey, Int>()
    private val pendingReleaseJobs = mutableMapOf<ModuleKey, Job>()

    private val _activeModules = MutableStateFlow<Set<ModuleKey>>(emptySet())
    val activeModules: StateFlow<Set<ModuleKey>> = _activeModules.asStateFlow()

    fun acquire(module: ModuleKey) {
        synchronized(lock) {
            val next = (refCounts[module] ?: 0) + 1
            refCounts[module] = next
            pendingReleaseJobs.remove(module)?.cancel()
            if (module !in _activeModules.value) {
                _activeModules.value = _activeModules.value + module
            }
        }
    }

    fun acquire(vararg modules: ModuleKey) {
        if (modules.isEmpty()) return
        synchronized(lock) {
            var currentActive = _activeModules.value
            var changed = false
            modules.forEach { module ->
                val next = (refCounts[module] ?: 0) + 1
                refCounts[module] = next
                pendingReleaseJobs.remove(module)?.cancel()
                if (module !in currentActive) {
                    currentActive = currentActive + module
                    changed = true
                }
            }
            if (changed) {
                _activeModules.value = currentActive
            }
        }
    }

    fun release(module: ModuleKey) {
        synchronized(lock) {
            val current = refCounts[module] ?: 0
            if (current <= 1) {
                refCounts.remove(module)
                scheduleReleaseLocked(module)
            } else {
                refCounts[module] = current - 1
            }
        }
    }

    fun release(vararg modules: ModuleKey) {
        if (modules.isEmpty()) return
        synchronized(lock) {
            modules.forEach { module ->
                val current = refCounts[module] ?: 0
                if (current <= 1) {
                    refCounts.remove(module)
                    scheduleReleaseLocked(module)
                } else {
                    refCounts[module] = current - 1
                }
            }
        }
    }

    private fun scheduleReleaseLocked(module: ModuleKey) {
        pendingReleaseJobs.remove(module)?.cancel()
        if (gracePeriodMillis <= 0L) {
            if (module in _activeModules.value) {
                _activeModules.value = _activeModules.value - module
            }
            return
        }
        val job = scope.launch {
            delay(gracePeriodMillis)
            synchronized(lock) {
                if ((refCounts[module] ?: 0) == 0) {
                    pendingReleaseJobs.remove(module)
                    if (module in _activeModules.value) {
                        _activeModules.value = _activeModules.value - module
                    }
                }
            }
        }
        pendingReleaseJobs[module] = job
    }

    fun isActive(module: ModuleKey): Boolean = module in _activeModules.value

    fun refCountFor(module: ModuleKey): Int = synchronized(lock) {
        refCounts[module] ?: 0
    }

    suspend fun <T> withDemand(vararg modules: ModuleKey, block: suspend () -> T): T {
        acquire(*modules)
        return try {
            block()
        } finally {
            release(*modules)
        }
    }

    fun clear() {
        synchronized(lock) {
            pendingReleaseJobs.values.forEach { it.cancel() }
            pendingReleaseJobs.clear()
            refCounts.clear()
            if (_activeModules.value.isNotEmpty()) {
                _activeModules.value = emptySet()
            }
        }
    }

    companion object {
        const val DEFAULT_GRACE_PERIOD_MS: Long = 30_000L
    }
}

/**
 * Acquires [modules] while this composable is in the composition and releases them on dispose
 * (subject to [ModuleDemandRegistry.DEFAULT_GRACE_PERIOD_MS]).
 */
@Composable
fun RequireModuleDemand(
    viewModel: SchoolViewModel,
    vararg modules: ModuleKey
) {
    DisposableEffect(viewModel, *modules) {
        viewModel.acquireModules(*modules)
        onDispose {
            viewModel.releaseModules(*modules)
        }
    }
}
