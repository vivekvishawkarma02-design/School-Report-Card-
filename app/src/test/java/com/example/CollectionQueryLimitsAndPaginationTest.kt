package com.example

import com.example.data.cloud.CollectionQueryLimits
import com.example.data.cloud.ReadMeter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for Task N9-b2 query bounds, month range calculations, cursor/historical merging,
 * and ReadMeter one-shot + live summary reporting.
 *
 * Also documents the exact meaning of every query limit enforced in [CollectionQueryLimits]:
 * - `AUDIT_LOG_PAGE_SIZE = 50`: live listener on `auditLog` (`createdAt DESC`), older pages via `startAfter`.
 * - `FEE_AUDIT_LOG_PAGE_SIZE = 50`: live listener on `feeAuditLogs` (`clientCreatedAtMs DESC`), older pages via `startAfter`.
 * - `MARK_EDIT_LOG_PAGE_SIZE = 50`: live lazy listener on `markEditLogs` (`clientEditedAtMs DESC`), older pages via `startAfter`.
 * - `STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE = 50`: live lazy broad-read listener on `studentAttendanceEditLogs` (`clientEditedAtMs DESC`), older pages via `startAfter`.
 * - `FEE_MESSAGE_SENT_LOG_PAGE_SIZE = 200`: live listener on `feeMessageSentLogs` (`sentAtMs DESC`), older pages via `startAfter`.
 */
class CollectionQueryLimitsAndPaginationTest {

    @Before
    fun setUp() {
        ReadMeter.resetForDebug()
    }

    @Test
    fun queryLimitConstantsMatchDocumentedN9b2Bounds() {
        assertEquals(
            "auditLog live listener must be bounded to 50 newest entries (startAfter loads older pages)",
            50,
            CollectionQueryLimits.AUDIT_LOG_PAGE_SIZE
        )
        assertEquals(
            "feeAuditLogs live listener must be bounded to 50 newest entries (startAfter loads older pages)",
            50,
            CollectionQueryLimits.FEE_AUDIT_LOG_PAGE_SIZE
        )
        assertEquals(
            "markEditLogs live listener must be bounded to 50 newest edits (startAfter loads older pages)",
            50,
            CollectionQueryLimits.MARK_EDIT_LOG_PAGE_SIZE
        )
        assertEquals(
            "studentAttendanceEditLogs live broad-read listener must be bounded to 50 newest logs",
            50,
            CollectionQueryLimits.STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE
        )
        assertEquals(
            "feeMessageSentLogs live listener must be bounded to 200 newest logs (covers current-month follow-ups)",
            200,
            CollectionQueryLimits.FEE_MESSAGE_SENT_LOG_PAGE_SIZE
        )
    }

    @Test
    fun isValidYearMonthAcceptsCanonicalYyyyMmAndRejectsMalformedValues() {
        assertTrue(CollectionQueryLimits.isValidYearMonth("2026-04"))
        assertTrue(CollectionQueryLimits.isValidYearMonth("2024-02"))
        assertTrue(CollectionQueryLimits.isValidYearMonth("2000-01"))
        assertTrue(CollectionQueryLimits.isValidYearMonth("2100-12"))

        assertFalse(CollectionQueryLimits.isValidYearMonth(""))
        assertFalse(CollectionQueryLimits.isValidYearMonth("2026-00"))
        assertFalse(CollectionQueryLimits.isValidYearMonth("2026-13"))
        assertFalse(CollectionQueryLimits.isValidYearMonth("2026-4"))
        assertFalse(CollectionQueryLimits.isValidYearMonth("2026/04"))
        assertFalse(CollectionQueryLimits.isValidYearMonth("1999-12"))
        assertFalse(CollectionQueryLimits.isValidYearMonth("2026-04-01"))
    }

    @Test
    fun monthDateRangeForHandles31Day30DayAndLeapYearFebruary() {
        val jan = CollectionQueryLimits.monthDateRangeFor("2026-01")
        assertEquals("2026-01", jan.yearMonth)
        assertEquals("2026-01-01", jan.startDateIso)
        assertEquals("2026-01-31", jan.endDateIso)

        val apr = CollectionQueryLimits.monthDateRangeFor("2026-04")
        assertEquals("2026-04", apr.yearMonth)
        assertEquals("2026-04-01", apr.startDateIso)
        assertEquals("2026-04-30", apr.endDateIso)

        val febCommon = CollectionQueryLimits.monthDateRangeFor("2026-02")
        assertEquals("2026-02-01", febCommon.startDateIso)
        assertEquals("2026-02-28", febCommon.endDateIso)

        val febLeap = CollectionQueryLimits.monthDateRangeFor("2024-02")
        assertEquals("2024-02-01", febLeap.startDateIso)
        assertEquals("2024-02-29", febLeap.endDateIso)

        val fallback = CollectionQueryLimits.monthDateRangeFor("invalid")
        assertTrue(CollectionQueryLimits.isValidYearMonth(fallback.yearMonth))
        assertTrue(fallback.startDateIso.endsWith("-01"))
    }

    @Test
    fun mergePagedByIdPrefersLiveOnCollisionDeduplicatesAndSortsDescending() {
        data class LogRow(val id: String, val ts: Long, val label: String)

        val live = listOf(
            LogRow("id3", 300L, "live_3"),
            LogRow("id2", 200L, "live_2_fresh")
        )
        val paged = listOf(
            LogRow("id2", 200L, "paged_2_stale"),
            LogRow("id1", 100L, "paged_1"),
            LogRow("id0", 50L, "paged_0")
        )

        val merged = CollectionQueryLimits.mergePagedById(
            liveItems = live,
            pagedItems = paged,
            idSelector = { it.id },
            sortKeySelector = { it.ts }
        )

        assertEquals(listOf("id3", "id2", "id1", "id0"), merged.map { it.id })
        assertEquals("live_2_fresh", merged.first { it.id == "id2" }.label)
    }

    @Test
    fun mergeLiveWithHistoricalByIdPrefersLiveCurrentMonthOverCachedHistorical() {
        data class AttendanceRow(val id: String, val status: String)

        val liveCurrentMonth = listOf(
            AttendanceRow("2026-04-10_c1", "UPDATED_LIVE"),
            AttendanceRow("2026-04-11_c1", "PRESENT")
        )
        val historicalCached = listOf(
            AttendanceRow("2026-03-15_c1", "PRESENT"),
            AttendanceRow("2026-04-10_c1", "STALE_ONE_SHOT")
        )

        val merged = CollectionQueryLimits.mergeLiveWithHistoricalById(
            liveItems = liveCurrentMonth,
            historicalItems = historicalCached,
            idSelector = { it.id }
        )

        assertEquals(3, merged.size)
        assertEquals("UPDATED_LIVE", merged.first { it.id == "2026-04-10_c1" }.status)
        assertTrue(merged.any { it.id == "2026-03-15_c1" })
    }

    @Test
    fun readMeterTracksLiveAndOneShotGetsAndIncludesActiveListenersInSummary() {
        ReadMeter.recordSnapshot("organisations/org1/studentAttendance", 24)
        ReadMeter.recordSnapshot("organisations/org1/schools/s1/students", 120)
        ReadMeter.recordOneShotGet("organisations/org1/studentAttendance", 180)
        ReadMeter.recordOneShotGet("organisations/org1/auditLog", 50)

        val liveMap = ReadMeter.snapshotCountsForDebug()
        val getMap = ReadMeter.oneShotCountsForDebug()

        assertEquals(24L, liveMap["studentAttendance"])
        assertEquals(120L, liveMap["schools/{schoolId}/students"])
        assertEquals(180L, getMap["studentAttendance"])
        assertEquals(50L, getMap["auditLog"])

        val summary = ReadMeter.buildSummaryLine(activeListeners = 35)
        assertTrue(summary.contains("activeListeners=35"))
        assertTrue(summary.contains("totalDocs=374 (live=144, get=230)"))
        assertTrue(summary.contains("totalSnapshots=2, totalGets=2"))
        assertTrue(summary.contains("studentAttendance=204 docs (1x live, 1x get)"))
        assertTrue(summary.contains("auditLog=50 docs (0x live, 1x get)"))
    }

    @Test
    fun paginationAndHistoryStateTracksMultiPageCursorsPerSchoolMarkLogsAndHistoricalMonths() {
        val initial = com.example.ui.PaginationAndHistoryState()
        assertFalse(initial.auditLogsExhausted)
        assertFalse(initial.feeAuditLogsExhausted)
        assertFalse(initial.feeMessageSentLogsExhausted)
        assertTrue(initial.markEditLogsExhaustedSchools.isEmpty())
        assertFalse(initial.studentAttendanceEditLogsExhausted)
        assertTrue(initial.loadedStudentAttendanceMonths.isEmpty())
        assertTrue(initial.loadedStudentAttendanceFullSessions.isEmpty())
        assertTrue(initial.loadedTeacherAttendanceMonths.isEmpty())

        val markLog1 = com.example.data.cloud.CloudMarkEditLog(
            id = "m1",
            studentId = "101",
            studentName = "Aarav",
            className = "10",
            subjectName = "Maths",
            oldValue = "80",
            newValue = "85",
            editorUid = "u1",
            editorName = "Teacher 1",
            clientEditedAtMs = 1000L
        )
        val updated = initial.copy(
            auditLogsExhausted = true,
            pagedMarkEditLogsBySchool = mapOf("school_1" to listOf(markLog1)),
            markEditLogsExhaustedSchools = setOf("school_1"),
            loadedStudentAttendanceMonths = setOf("2026-01", "2026-02"),
            loadedStudentAttendanceFullSessions = setOf("2025-26"),
            loadedTeacherAttendanceMonths = setOf("2026-01")
        )

        assertTrue(updated.auditLogsExhausted)
        assertEquals(1, updated.pagedMarkEditLogsBySchool["school_1"]?.size)
        assertTrue("school_1" in updated.markEditLogsExhaustedSchools)
        assertFalse("school_2" in updated.markEditLogsExhaustedSchools)
        assertTrue("2026-01" in updated.loadedStudentAttendanceMonths)
        assertTrue("2025-26" in updated.loadedStudentAttendanceFullSessions)
        assertTrue("2026-01" in updated.loadedTeacherAttendanceMonths)
    }

    @Test
    fun schoolUiStateExposesAllFivePaginationHasMoreAndLoadingFlags() {
        val defaultUi = com.example.ui.SchoolUiState()
        assertFalse(defaultUi.hasMoreAuditLogs)
        assertFalse(defaultUi.isLoadingMoreAuditLogs)
        assertFalse(defaultUi.hasMoreFeeAuditLogs)
        assertFalse(defaultUi.isLoadingMoreFeeAuditLogs)
        assertFalse(defaultUi.hasMoreFeeMessageSentLogs)
        assertFalse(defaultUi.isLoadingMoreFeeMessageSentLogs)
        assertFalse(defaultUi.hasMoreMarkEditLogs)
        assertFalse(defaultUi.isLoadingMoreMarkEditLogs)
        assertFalse(defaultUi.hasMoreStudentAttendanceEditLogs)
        assertFalse(defaultUi.isLoadingMoreStudentAttendanceEditLogs)

        val activeUi = defaultUi.copy(
            hasMoreAuditLogs = true,
            isLoadingMoreAuditLogs = true,
            hasMoreFeeAuditLogs = true,
            hasMoreFeeMessageSentLogs = true,
            hasMoreMarkEditLogs = true,
            hasMoreStudentAttendanceEditLogs = true
        )
        assertTrue(activeUi.hasMoreAuditLogs)
        assertTrue(activeUi.isLoadingMoreAuditLogs)
        assertTrue(activeUi.hasMoreFeeAuditLogs)
        assertTrue(activeUi.hasMoreFeeMessageSentLogs)
        assertTrue(activeUi.hasMoreMarkEditLogs)
        assertTrue(activeUi.hasMoreStudentAttendanceEditLogs)
    }

    @Test
    fun uiRoutesAndScreensWireRequireModuleDemandPaginationLoadersAndHistoricalFetchers() {
        val uiDir = listOf(
            java.io.File("src/main/java/com/example/ui"),
            java.io.File("app/src/main/java/com/example/ui")
        ).firstOrNull { it.isDirectory }
            ?: throw IllegalStateException("Could not locate ui source directory")

        val allUiSource = uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readText() }

        // Every ModuleKey (all 14 across N9-b1 + N9-b2) must be referenced in UI demand wiring
        for (key in com.example.ui.ModuleKey.entries) {
            assertTrue(
                "UI source must reference ModuleKey.${key.name} in RequireModuleDemand or demand helpers",
                allUiSource.contains("ModuleKey.${key.name}")
            )
        }

        // All 5 cursor-paginated "Load more" triggers must be wired in UI screens/dialogs
        val expectedPaginationCalls = listOf(
            "loadMoreAuditLogs()",
            "loadMoreFeeAuditLogs()",
            "loadMoreFeeMessageSentLogs()",
            "loadMoreMarkEditLogs()",
            "loadMoreStudentAttendanceEditLogs()"
        )
        for (call in expectedPaginationCalls) {
            assertTrue(
                "UI must wire pagination loader $call",
                allUiSource.contains(call)
            )
        }

        // All 3 historical attendance one-shot loaders must be wired in UI screens
        val expectedHistoricalLoaders = listOf(
            "ensureStudentAttendanceMonthLoaded(",
            "ensureFullSessionStudentAttendanceLoaded(",
            "ensureTeacherAttendanceMonthLoaded("
        )
        for (loader in expectedHistoricalLoaders) {
            assertTrue(
                "UI must wire historical attendance loader $loader",
                allUiSource.contains(loader)
            )
        }
    }
}

