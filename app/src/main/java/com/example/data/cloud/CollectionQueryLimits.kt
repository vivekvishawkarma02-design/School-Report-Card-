package com.example.data.cloud

import com.example.domain.LeaveSubDateUtils
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/**
 * Centralized Firestore query bounds and pagination helpers for heavy collections (Task N9-b2).
 *
 * Every constant below uses ONLY single-field Firestore ordering or single-field date ranges so
 * zero composite indexes are required (`firestore.indexes.json` remains unchanged) and zero
 * `firestore.rules` changes are needed.
 *
 * Meaning of every bound:
 * - [AUDIT_LOG_PAGE_SIZE] (50): Live listener on `auditLog` fetches only the 50 newest entries
 *   ordered by `createdAt DESC` (down from 120). Older entries load on demand in pages of 50 via
 *   Firestore `startAfter` cursor when the user taps "Load more" in Members -> Audit Log.
 * - [FEE_AUDIT_LOG_PAGE_SIZE] (50): Live listener on `feeAuditLogs` fetches only the 50 newest
 *   entries ordered by `clientCreatedAtMs DESC` (down from unbounded). Older entries load on demand
 *   in pages of 50 via `startAfter` cursor in Fees -> Reports -> Fee Audit Log.
 * - [MARK_EDIT_LOG_PAGE_SIZE] (50): Live listener on `schools/{schoolId}/markEditLogs` (also lazy
 *   under `ModuleKey.MARK_EDIT_LOGS`) fetches only the 50 newest edits ordered by
 *   `clientEditedAtMs DESC`. Older edits load on demand via `startAfter` in Marks History dialog.
 * - [STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE] (50): Broad-read live listener on
 *   `studentAttendanceEditLogs` (also lazy under `ModuleKey.STUDENT_ATTENDANCE_LOGS`) fetches only
 *   the 50 newest logs ordered by `clientEditedAtMs DESC`. Older logs load on demand via
 *   `startAfter` in Attendance Edit Log dialog. (Class-teacher section-scoped queries keep their
 *   existing 3-way equality filter without `orderBy` to avoid requiring a composite index.)
 * - [FEE_MESSAGE_SENT_LOG_PAGE_SIZE] (200): Live listener on `feeMessageSentLogs` fetches the 200
 *   newest sent logs ordered by `sentAtMs DESC` instead of an unbounded multi-year scan. 200 covers
 *   current-month active follow-ups for Home KPI accuracy; older sent logs load on demand via
 *   `startAfter` cursor in Fee Send Queue if the user inspects historical months.
 * - Current-month live window on `studentAttendance` (broad read) and `teacherAttendance` (lazy):
 *   Live listeners query ONLY `[YYYY-MM-01, YYYY-MM-lastDay]` using a single-field range on `date`.
 *   Historical months load via one-shot `.get()` when selected in Daily/Monthly screens, and
 *   full-session `studentAttendance` loads via one-shot `.get()` when opening full-session views
 *   (Term Summary, Attendance Reports, Student Profile, Report Cards, Backup Export, Safe Rename).
 *
 * Intentionally UNBOUNDED collections (documented safety boundary):
 * - `cashBookEntries`: NOT clipped to the current month because `CashBookEngine.resolveOpeningCashBalance`
 *   computes today's opening/closing balance on Home from all unclosed prior dates whenever a school
 *   does not record daily closings; Transport expense totals and Backup Export also require full history.
 * - `studentFeeOverrides`: One document per `(schoolId, session, studentId)` with no history
 *   sub-records; required in full on Home for accurate Total Dues.
 */
object CollectionQueryLimits {
    const val AUDIT_LOG_PAGE_SIZE: Int = 50
    const val FEE_AUDIT_LOG_PAGE_SIZE: Int = 50
    const val MARK_EDIT_LOG_PAGE_SIZE: Int = 50
    const val STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE: Int = 50
    const val FEE_MESSAGE_SENT_LOG_PAGE_SIZE: Int = 200
    const val MARKSHEET_REGISTER_PAGE_SIZE: Int = 50
    const val STUDENT_INFO_PAGE_SIZE: Int = 50
    const val DEFAULT_PAGE_SIZE: Int = 50

    // Task D3-A: Bounded history/log listeners (single-field DESC order + limit; zero composite indexes)
    const val CASH_BOOK_AUDIT_LOG_PAGE_SIZE: Int = 200
    const val TIMETABLE_UNDO_SNAPSHOT_LIMIT: Int = 20
    const val STOCK_TRANSFER_PAGE_SIZE: Int = 200
    const val BULK_IMPORT_LOG_PAGE_SIZE: Int = 50
    const val BACKUP_EXPORT_LOG_PAGE_SIZE: Int = 50
    const val CLASS_DIARY_HISTORY_PAGE_SIZE: Int = 200
    const val MAX_HISTORY_PAGES_PER_SESSION: Int = 5

    // Task D3-B: Bounded scale windows & profile photo cap behind `firestore_bounded_v2_enabled`
    const val D3B_CLASS_DIARY_WINDOW_DAYS: Int = 60
    const val D3B_TEACHER_LEAVES_WINDOW_DAYS: Int = 400
    const val D3B_SUBSTITUTIONS_WINDOW_DAYS: Int = 90
    const val D3B_ADMISSION_ENQUIRY_LIVE_LIMIT: Int = 250
    const val D3B_ADMISSION_ENQUIRY_PAGE_SIZE: Int = 100
    const val D3B_SALARY_MONTHS_WINDOW: Int = 18
    const val D3B_LIBRARY_PAGE_SIZE: Int = 100
    const val D3B_PROFILE_PHOTO_MAX_BYTES: Int = 40 * 1024
    const val D3B_PROFILE_PHOTO_MAX_DIM_PX: Int = 256

    data class BoundedHistoryQuerySpec(
        val collectionName: String,
        val orderByField: String,
        val limit: Int,
        val queryKey: String = "limit${limit}_${orderByField}_desc"
    )

    val CASH_BOOK_AUDIT_LOG_SPEC = BoundedHistoryQuerySpec(
        collectionName = "cashBookAuditLogs",
        orderByField = "clientCreatedAtMs",
        limit = CASH_BOOK_AUDIT_LOG_PAGE_SIZE
    )

    val TIMETABLE_UNDO_SNAPSHOT_SPEC = BoundedHistoryQuerySpec(
        collectionName = "timetableUndoSnapshots",
        orderByField = "createdAtMs",
        limit = TIMETABLE_UNDO_SNAPSHOT_LIMIT
    )

    val STOCK_TRANSFER_SPEC = BoundedHistoryQuerySpec(
        collectionName = "stockTransfers",
        orderByField = "createdAtMs",
        limit = STOCK_TRANSFER_PAGE_SIZE
    )

    val BULK_IMPORT_LOG_SPEC = BoundedHistoryQuerySpec(
        collectionName = "bulkImportLogs",
        orderByField = "importedAtMs",
        limit = BULK_IMPORT_LOG_PAGE_SIZE
    )

    val BACKUP_EXPORT_LOG_SPEC = BoundedHistoryQuerySpec(
        collectionName = "backupExportLogs",
        orderByField = "exportedAtMs",
        limit = BACKUP_EXPORT_LOG_PAGE_SIZE
    )

    val CLASS_DIARY_HISTORY_SPEC = BoundedHistoryQuerySpec(
        collectionName = "classDiaryHistory",
        orderByField = "timestampMs",
        limit = CLASS_DIARY_HISTORY_PAGE_SIZE
    )

    val D3A_BOUNDED_HISTORY_SPECS: List<BoundedHistoryQuerySpec> = listOf(
        CASH_BOOK_AUDIT_LOG_SPEC,
        TIMETABLE_UNDO_SNAPSHOT_SPEC,
        STOCK_TRANSFER_SPEC,
        BULK_IMPORT_LOG_SPEC,
        BACKUP_EXPORT_LOG_SPEC,
        CLASS_DIARY_HISTORY_SPEC
    )

    /**
     * Pure-Kotlin session pagination evaluator used by D3-A bounded history lists.
     */
    data class HistoryFooterDecision(
        val showFooter: Boolean,
        val showLoadOlderButton: Boolean,
        val reachedSessionCap: Boolean
    )

    fun evaluateHistoryFooter(
        liveItemCount: Int,
        displayedItemCount: Int,
        pageSize: Int,
        hasMoreFromServer: Boolean,
        pagesLoaded: Int,
        exhausted: Boolean,
        maxPagesPerSession: Int = MAX_HISTORY_PAGES_PER_SESSION
    ): HistoryFooterDecision {
        val reachedCap = pagesLoaded >= maxPagesPerSession
        val hasFullInitialWindow = liveItemCount >= pageSize || displayedItemCount >= pageSize || pagesLoaded > 0
        val showLoadOlder = !exhausted && !reachedCap && hasMoreFromServer
        return HistoryFooterDecision(
            showFooter = hasFullInitialWindow || showLoadOlder,
            showLoadOlderButton = showLoadOlder,
            reachedSessionCap = reachedCap
        )
    }

    fun canRequestNextHistoryPage(
        isOnline: Boolean,
        isLoading: Boolean,
        exhausted: Boolean,
        hasMoreFromServer: Boolean,
        pagesLoaded: Int,
        maxPagesPerSession: Int = MAX_HISTORY_PAGES_PER_SESSION
    ): Boolean = isOnline && !isLoading && !exhausted && hasMoreFromServer && pagesLoaded < maxPagesPerSession

    /**
     * Inclusive ISO date range (`YYYY-MM-01` .. `YYYY-MM-lastDay`) for a calendar month.
     */
    data class MonthDateRange(
        val yearMonth: String,
        val startDateIso: String,
        val endDateIso: String
    )

    /**
     * Result returned by one-shot cursor pagination (`startAfter`) fetches.
     */
    data class CursorPageResult<T>(
        val items: List<T>,
        val hasMore: Boolean
    )

    fun currentYearMonth(todayIso: String = LeaveSubDateUtils.todayIso()): String {
        val candidate = todayIso.trim().take(7)
        return if (isValidYearMonth(candidate)) candidate else "2026-04"
    }

    fun isValidYearMonth(yearMonth: String): Boolean {
        if (yearMonth.length != 7 || yearMonth[4] != '-') return false
        val year = yearMonth.substring(0, 4).toIntOrNull() ?: return false
        val month = yearMonth.substring(5, 7).toIntOrNull() ?: return false
        return year in 2000..2100 && month in 1..12
    }

    fun monthDateRangeFor(yearMonth: String): MonthDateRange {
        val normalized = if (isValidYearMonth(yearMonth.trim())) {
            yearMonth.trim()
        } else {
            currentYearMonth()
        }
        val year = normalized.substring(0, 4).toInt()
        val month = normalized.substring(5, 7).toInt()
        return monthDateRangeFor(year, month)
    }

    fun monthDateRangeFor(year: Int, month: Int): MonthDateRange {
        val safeYear = year.coerceIn(2000, 2100)
        val safeMonth = month.coerceIn(1, 12)
        val cal = GregorianCalendar(safeYear, safeMonth - 1, 1)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val ym = String.format(Locale.US, "%04d-%02d", safeYear, safeMonth)
        val start = "$ym-01"
        val end = String.format(Locale.US, "%s-%02d", ym, maxDay)
        return MonthDateRange(
            yearMonth = ym,
            startDateIso = start,
            endDateIso = end
        )
    }

    /**
     * Merges a live top-N page with older `startAfter`-loaded pages.
     * Live items always win on ID collision so real-time edits stay fresh; result is sorted
     * descending by [sortKeySelector].
     */
    fun <T> mergePagedById(
        liveItems: List<T>,
        pagedItems: List<T>,
        idSelector: (T) -> String,
        sortKeySelector: (T) -> Long
    ): List<T> {
        if (pagedItems.isEmpty()) return liveItems
        val mergedById = LinkedHashMap<String, T>(liveItems.size + pagedItems.size)
        for (item in liveItems) {
            mergedById[idSelector(item)] = item
        }
        for (item in pagedItems) {
            val id = idSelector(item)
            if (id !in mergedById) {
                mergedById[id] = item
            }
        }
        return mergedById.values.sortedByDescending(sortKeySelector)
    }

    /**
     * Merges current-month live items with one-shot historical month/session items.
     * Live items always win on ID collision so real-time current-month edits are never overwritten
     * by stale one-shot cache entries.
     */
    fun <T> mergeLiveWithHistoricalById(
        liveItems: List<T>,
        historicalItems: List<T>,
        idSelector: (T) -> String
    ): List<T> {
        if (historicalItems.isEmpty()) return liveItems
        if (liveItems.isEmpty()) return historicalItems
        val mergedById = LinkedHashMap<String, T>(liveItems.size + historicalItems.size)
        for (item in liveItems) {
            mergedById[idSelector(item)] = item
        }
        for (item in historicalItems) {
            val id = idSelector(item)
            if (id !in mergedById) {
                mergedById[id] = item
            }
        }
        return mergedById.values.toList()
    }

    /**
     * Computes `YYYY-MM-DD` [daysBack] days prior to [todayIso] for single-field bounded range
     * queries (0 composite indexes). Falls back cleanly if [todayIso] is malformed.
     */
    fun rollingDaysAgoIso(daysBack: Int, todayIso: String = LeaveSubDateUtils.todayIso()): String {
        val parts = todayIso.trim().split('-')
        val year = parts.getOrNull(0)?.toIntOrNull()
        val month = parts.getOrNull(1)?.toIntOrNull()
        val day = parts.getOrNull(2)?.toIntOrNull()
        val cal = if (year != null && month != null && day != null && month in 1..12 && day in 1..31) {
            GregorianCalendar(year, month - 1, day)
        } else {
            GregorianCalendar()
        }
        cal.add(Calendar.DAY_OF_YEAR, -daysBack.coerceAtLeast(0))
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Computes `YYYY-MM` [monthsBack] months prior to [currentYm] for single-field monthly range queries.
     */
    fun rollingMonthsAgoYearMonth(monthsBack: Int, currentYm: String = currentYearMonth()): String {
        val normalized = if (isValidYearMonth(currentYm.trim())) currentYm.trim() else currentYearMonth()
        val year = normalized.substring(0, 4).toInt()
        val month = normalized.substring(5, 7).toInt()
        val cal = GregorianCalendar(year, month - 1, 1)
        cal.add(Calendar.MONTH, -monthsBack.coerceAtLeast(0))
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun resolveStudentSessionQueryKey(boundedV2Enabled: Boolean, activeSession: String): String {
        val clean = activeSession.trim()
        return if (boundedV2Enabled && clean.isNotEmpty()) "session_$clean" else "ALL"
    }

    fun resolveRollingWindowQueryKey(boundedV2Enabled: Boolean, prefix: String, cutoffValue: String): String {
        val clean = cutoffValue.trim()
        return if (boundedV2Enabled && clean.isNotEmpty()) "${prefix}_$clean" else "ALL"
    }
}
