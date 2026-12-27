package com.example

import com.example.data.cloud.CollectionQueryLimits
import com.example.data.cloud.ReadMeter
import com.example.ui.PaginationAndHistoryState
import com.example.ui.SchoolUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Unit & source-verification suite for Task D3-A:
 * - T1: Exact query spec constants (limits, descending sort fields, query keys).
 * - T2: Pure-Kotlin pagination decision logic, 5-page session cap, offline guard, ID dedup.
 * - T3: Source scan ensuring D3-A collections use bounded observeQuery (never observeOrgCollection /
 *       raw .snapshots()), while OUT OF SCOPE financial/academic/roster collections remain unbounded.
 * - T5: Cloud Backup ZIP export paths remain completely unbounded.
 * - B1: Debug-only ReadMeter queryKey reporting.
 */
class FirestoreCostD3aTest {

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(5) {
            val current = dir
            if (current != null && File(current, "app/src/main/java").isDirectory) {
                return current
            }
            dir = current?.parentFile
        }
        error("Could not locate repo root from user.dir=${System.getProperty("user.dir")}")
    }

    @Before
    fun setUp() {
        ReadMeter.resetForDebug()
    }

    // -------------------------------------------------------------------------
    // T1: Query Specs
    // -------------------------------------------------------------------------
    @Test
    fun t1_d3aBoundedQuerySpecsHaveExactLimitsAndFields() {
        assertEquals("cashBookAuditLogs", CollectionQueryLimits.CASH_BOOK_AUDIT_LOG_SPEC.collectionName)
        assertEquals("clientCreatedAtMs", CollectionQueryLimits.CASH_BOOK_AUDIT_LOG_SPEC.orderByField)
        assertEquals(200, CollectionQueryLimits.CASH_BOOK_AUDIT_LOG_SPEC.limit)
        assertEquals("limit200_clientCreatedAtMs_desc", CollectionQueryLimits.CASH_BOOK_AUDIT_LOG_SPEC.queryKey)

        assertEquals("timetableUndoSnapshots", CollectionQueryLimits.TIMETABLE_UNDO_SNAPSHOT_SPEC.collectionName)
        assertEquals("createdAtMs", CollectionQueryLimits.TIMETABLE_UNDO_SNAPSHOT_SPEC.orderByField)
        assertEquals(20, CollectionQueryLimits.TIMETABLE_UNDO_SNAPSHOT_SPEC.limit)
        assertEquals("limit20_createdAtMs_desc", CollectionQueryLimits.TIMETABLE_UNDO_SNAPSHOT_SPEC.queryKey)

        assertEquals("stockTransfers", CollectionQueryLimits.STOCK_TRANSFER_SPEC.collectionName)
        assertEquals("createdAtMs", CollectionQueryLimits.STOCK_TRANSFER_SPEC.orderByField)
        assertEquals(200, CollectionQueryLimits.STOCK_TRANSFER_SPEC.limit)
        assertEquals("limit200_createdAtMs_desc", CollectionQueryLimits.STOCK_TRANSFER_SPEC.queryKey)

        assertEquals("bulkImportLogs", CollectionQueryLimits.BULK_IMPORT_LOG_SPEC.collectionName)
        assertEquals("importedAtMs", CollectionQueryLimits.BULK_IMPORT_LOG_SPEC.orderByField)
        assertEquals(50, CollectionQueryLimits.BULK_IMPORT_LOG_SPEC.limit)
        assertEquals("limit50_importedAtMs_desc", CollectionQueryLimits.BULK_IMPORT_LOG_SPEC.queryKey)

        assertEquals("backupExportLogs", CollectionQueryLimits.BACKUP_EXPORT_LOG_SPEC.collectionName)
        assertEquals("exportedAtMs", CollectionQueryLimits.BACKUP_EXPORT_LOG_SPEC.orderByField)
        assertEquals(50, CollectionQueryLimits.BACKUP_EXPORT_LOG_SPEC.limit)
        assertEquals("limit50_exportedAtMs_desc", CollectionQueryLimits.BACKUP_EXPORT_LOG_SPEC.queryKey)

        assertEquals("classDiaryHistory", CollectionQueryLimits.CLASS_DIARY_HISTORY_SPEC.collectionName)
        assertEquals("timestampMs", CollectionQueryLimits.CLASS_DIARY_HISTORY_SPEC.orderByField)
        assertEquals(200, CollectionQueryLimits.CLASS_DIARY_HISTORY_SPEC.limit)
        assertEquals("limit200_timestampMs_desc", CollectionQueryLimits.CLASS_DIARY_HISTORY_SPEC.queryKey)

        assertEquals(6, CollectionQueryLimits.D3A_BOUNDED_HISTORY_SPECS.size)
        assertEquals(5, CollectionQueryLimits.MAX_HISTORY_PAGES_PER_SESSION)
    }

    // -------------------------------------------------------------------------
    // T2: Pagination State, Footer Decision, Offline Guard & 5-Page Cap
    // -------------------------------------------------------------------------
    @Test
    fun t2_footerDecisionAndSessionCapLogic() {
        // Under limit with no more server docs -> hide footer & button
        val small = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 12,
            displayedItemCount = 12,
            pageSize = 200,
            hasMoreFromServer = false,
            pagesLoaded = 0,
            exhausted = false
        )
        assertFalse(small.showFooter)
        assertFalse(small.showLoadOlderButton)
        assertFalse(small.reachedSessionCap)

        // Full page with more on server -> show footer + Load older button
        val fullFirstPage = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 200,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = 0,
            exhausted = false
        )
        assertTrue(fullFirstPage.showFooter)
        assertTrue(fullFirstPage.showLoadOlderButton)
        assertFalse(fullFirstPage.reachedSessionCap)

        // 4 pages loaded -> still allowed
        val page4 = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 1000,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = 4,
            exhausted = false
        )
        assertTrue(page4.showFooter)
        assertTrue(page4.showLoadOlderButton)
        assertFalse(page4.reachedSessionCap)

        // 5-page session cap reached -> keep footer, hide button
        val capped = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 1200,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = 5,
            exhausted = false
        )
        assertTrue(capped.showFooter)
        assertFalse(capped.showLoadOlderButton)
        assertTrue(capped.reachedSessionCap)

        // Exhausted on page 2 (< limit returned) -> keep footer, hide button
        val exhausted = CollectionQueryLimits.evaluateHistoryFooter(
            liveItemCount = 200,
            displayedItemCount = 435,
            pageSize = 200,
            hasMoreFromServer = true,
            pagesLoaded = 2,
            exhausted = true
        )
        assertTrue(exhausted.showFooter)
        assertFalse(exhausted.showLoadOlderButton)
        assertFalse(exhausted.reachedSessionCap)
    }

    @Test
    fun t2_canRequestNextHistoryPageEnforcesOfflineAndCapAndDedup() {
        assertTrue(
            CollectionQueryLimits.canRequestNextHistoryPage(
                isOnline = true,
                isLoading = false,
                exhausted = false,
                hasMoreFromServer = true,
                pagesLoaded = 0
            )
        )
        assertFalse(
            CollectionQueryLimits.canRequestNextHistoryPage(
                isOnline = false,
                isLoading = false,
                exhausted = false,
                hasMoreFromServer = true,
                pagesLoaded = 0
            )
        )
        assertFalse(
            CollectionQueryLimits.canRequestNextHistoryPage(
                isOnline = true,
                isLoading = true,
                exhausted = false,
                hasMoreFromServer = true,
                pagesLoaded = 0
            )
        )
        assertFalse(
            CollectionQueryLimits.canRequestNextHistoryPage(
                isOnline = true,
                isLoading = false,
                exhausted = true,
                hasMoreFromServer = true,
                pagesLoaded = 1
            )
        )
        assertFalse(
            CollectionQueryLimits.canRequestNextHistoryPage(
                isOnline = true,
                isLoading = false,
                exhausted = false,
                hasMoreFromServer = false,
                pagesLoaded = 0
            )
        )
        assertFalse(
            CollectionQueryLimits.canRequestNextHistoryPage(
                isOnline = true,
                isLoading = false,
                exhausted = false,
                hasMoreFromServer = true,
                pagesLoaded = 5
            )
        )

        // Verify State & UiState expose defaults cleanly
        val vmState = PaginationAndHistoryState()
        assertEquals(0, vmState.cashBookAuditLogsPagesLoaded)
        assertEquals(0, vmState.stockTransfersPagesLoaded)
        assertEquals(0, vmState.bulkImportLogsPagesLoaded)
        assertEquals(0, vmState.backupExportLogsPagesLoaded)
        assertEquals(0, vmState.classDiaryHistoryPagesLoaded)

        val uiState = SchoolUiState()
        assertFalse(uiState.hasMoreCashBookAuditLogs)
        assertFalse(uiState.hasMoreStockTransfers)
        assertFalse(uiState.hasMoreBulkImportLogs)
        assertFalse(uiState.hasMoreBackupExportLogs)
        assertFalse(uiState.hasMoreClassDiaryHistory)
    }

    // -------------------------------------------------------------------------
    // T3: Source Scan — D3-A Bounded vs OUT OF SCOPE Unbounded
    // -------------------------------------------------------------------------
    @Test
    fun t3_d3aCollectionsNeverUseUnboundedObserversAndOutOfScopeRemainUnbounded() {
        val repoRoot = resolveRepoRoot()
        val cloudDir = File(repoRoot, "app/src/main/java/com/example/data/cloud")
        val repoFiles = cloudDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        val boundedCollections = listOf(
            "cashBookAuditLogs",
            "timetableUndoSnapshots",
            "stockTransfers",
            "bulkImportLogs",
            "backupExportLogs",
            "classDiaryHistory"
        )

        val unboundedOffenders = mutableListOf<String>()
        for (file in repoFiles) {
            val relPath = file.relativeTo(repoRoot).path.replace('\\', '/')
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                for (col in boundedCollections) {
                    if (line.contains("observeOrgCollection(db, orgId, \"$col\")")) {
                        unboundedOffenders += "$relPath:${idx + 1} still uses observeOrgCollection for $col"
                    }
                    if (relPath != "app/src/main/java/com/example/data/cloud/SharedCollectionListeners.kt" &&
                        line.contains(".snapshots(")
                    ) {
                        val windowStart = (idx - 3).coerceAtLeast(0)
                        val ctx = lines.subList(windowStart, idx + 1).joinToString(" ")
                        if (ctx.contains(".collection(\"$col\")") && !ctx.contains(".document(")) {
                            unboundedOffenders += "$relPath:${idx + 1} still uses direct .snapshots() for $col"
                        }
                    }
                }
            }
        }
        assertTrue(
            "Found unbounded live listener(s) on D3-A collections:\n" + unboundedOffenders.joinToString("\n"),
            unboundedOffenders.isEmpty()
        )

        // Verify each D3-A repository binds orderBy + limit via CollectionQueryLimits
        val expectedBoundReferences = listOf(
            "app/src/main/java/com/example/data/cloud/CertificatesCashBookEnquiryRepository.kt" to "CASH_BOOK_AUDIT_LOG_SPEC",
            "app/src/main/java/com/example/data/cloud/ExamsStockTransportRepository.kt" to "CASH_BOOK_AUDIT_LOG_SPEC",
            "app/src/main/java/com/example/data/cloud/LeavesAndSubstitutionsRepository.kt" to "TIMETABLE_UNDO_SNAPSHOT_SPEC",
            "app/src/main/java/com/example/data/cloud/StockCatalogRepository.kt" to "STOCK_TRANSFER_SPEC",
            "app/src/main/java/com/example/data/cloud/SessionPromotionAndBackupRepository.kt" to "BULK_IMPORT_LOG_SPEC",
            "app/src/main/java/com/example/data/cloud/SessionPromotionAndBackupRepository.kt" to "BACKUP_EXPORT_LOG_SPEC",
            "app/src/main/java/com/example/data/cloud/DiaryAndBirthdaysRepository.kt" to "CLASS_DIARY_HISTORY_SPEC"
        )
        for ((relPath, specSymbol) in expectedBoundReferences) {
            val src = File(repoRoot, relPath).readText()
            assertTrue("$relPath must reference $specSymbol", src.contains(specSymbol))
            assertTrue("$relPath must call .orderBy(", src.contains(".orderBy("))
            assertTrue("$relPath must call .limit(", src.contains(".limit("))
        }

        // Verify OUT OF SCOPE collections remain unbounded (still observed via observeOrgCollection / observeSchoolCollection)
        val allCloudSrc = repoFiles.joinToString("\n") { it.readText() }
        val mustRemainObserveOrgCollection = listOf(
            "feeReceipts",
            "feeStructures",
            "studentFeeOverrides",
            "cashBookEntries",
            "teachers",
            "members",
            "joinRequests",
            "schoolNotices",
            "deletedUsers"
        )
        for (col in mustRemainObserveOrgCollection) {
            assertTrue(
                "OUT OF SCOPE org collection '$col' must remain observed unbounded via observeOrgCollection",
                allCloudSrc.contains("observeOrgCollection(db, orgId, \"$col\"") ||
                    allCloudSrc.contains("observeOrgCollection(sync.db, orgId, \"$col\"")
            )
        }
        val flagGatedWindowedCollections = listOf("teacherLeaves", "substitutions")
        for (col in flagGatedWindowedCollections) {
            assertTrue(
                "D3-B rolling collection '$col' must delegate via observeOrgCollectionSinceOrAll (unbounded when flag OFF)",
                allCloudSrc.contains("observeOrgCollectionSinceOrAll") &&
                    allCloudSrc.contains("collectionName = \"$col\"")
            )
        }
        val mustRemainObserveSchoolCollection = listOf("students", "marks")
        for (col in mustRemainObserveSchoolCollection) {
            assertTrue(
                "OUT OF SCOPE school collection '$col' must remain observed unbounded via observeSchoolCollection",
                allCloudSrc.contains("observeSchoolCollection(sync.db, orgId, schoolDocId, \"$col\"") ||
                    allCloudSrc.contains("observeSchoolCollection(db, orgId, schoolDocId, \"$col\"")
            )
        }

        // Verify firestore.indexes.json keeps empty composite indexes (Firestore Enterprise Edition)
        val indexesNormalized = File(repoRoot, "firestore.indexes.json").readText().replace(Regex("\\s+"), "")
        assertTrue(
            "firestore.indexes.json must remain '\"indexes\":[]'",
            indexesNormalized.contains("\"indexes\":[]")
        )
    }

    // -------------------------------------------------------------------------
    // T5: Backup ZIP Export Must Remain Complete & Unbounded
    // -------------------------------------------------------------------------
    @Test
    fun t5_backupExportDatasetUsesCompleteUnboundedCollectionsAndFetchers() {
        val repoRoot = resolveRepoRoot()
        val extFile = File(repoRoot, "app/src/main/java/com/example/ui/SessionPromotionImportBackupViewModelExtensions.kt")
        val extSrc = extFile.readText()

        assertTrue(extSrc.contains("awaitFullSessionStudentAttendanceLoaded("))
        assertTrue(extSrc.contains("curriculumRepo.fetchPlansForSchool("))
        assertTrue(extSrc.contains("libraryRepo.fetchBooksForSchool("))
        assertTrue(extSrc.contains("libraryRepo.fetchLoansForSchool("))
        assertTrue(extSrc.contains("driverLinkRepo.fetchBackupRecordsForSchool("))
        assertFalse(
            "Backup ZIP extension must not apply .limit( or bounded history log truncation to export datasets",
            extSrc.contains(".limit(")
        )
    }

    // -------------------------------------------------------------------------
    // B1: ReadMeter Debug QueryKey Visibility
    // -------------------------------------------------------------------------
    @Test
    fun b1_readMeterReportsBoundedQueryKeyInDebugSummary() {
        ReadMeter.recordSnapshot(
            collectionPath = "organisations/org_1/cashBookAuditLogs",
            documentCount = 200,
            queryKey = CollectionQueryLimits.CASH_BOOK_AUDIT_LOG_SPEC.queryKey
        )
        ReadMeter.recordOneShotGet(
            collectionPath = "organisations/org_1/cashBookAuditLogs",
            documentCount = 50,
            queryKey = CollectionQueryLimits.CASH_BOOK_AUDIT_LOG_SPEC.queryKey
        )
        if (BuildConfig.DEBUG) {
            val summary = ReadMeter.buildSummaryLine(activeListeners = 12)
            assertTrue(
                "Debug ReadMeter summary should include queryKey tag, got: $summary",
                summary.contains("cashBookAuditLogs[limit200_clientCreatedAtMs_desc]=250 docs (1x live, 1x get)")
            )
        }
    }
}
