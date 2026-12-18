# Firestore Cost Optimization — Task D3-A (Bounded Log & History Listeners)

> **Database Edition:** **Firestore Enterprise Edition** (no composite indexes added; `firestore.indexes.json` remains `"indexes":[]`). Every query below uses a single-field descending `orderBy` + `limit(N)` that relies strictly on built-in single-field auto-indexes.

---

## 1. Bounded Collections Summary (`CollectionQueryLimits`)

| Collection | Repository & Query Key | Before Listener | After Listener | Live Limit | Sort Field (DESC) | Safety Verdict |
|---|---|---|---|---:|---|---|
| `cashBookAuditLogs` *(full Cash Book path)* | `CertificatesCashBookEnquiryRepository`, `ExamsStockTransportRepository` (`limit200_clientCreatedAtMs_desc`) | Unbounded `observeOrgCollection` in two repos | Single shared `observeQuery` (`queryKey` deduplicated across both repos) + `startAfter` pagination (`<= 5` pages/session) | `200` | `clientCreatedAtMs` | Safe: display-only audit dialog (`CashBookScreen`). Never used in balances or Backup ZIP. |
| `timetableUndoSnapshots` | `LeavesAndSubstitutionsRepository` (`limit20_createdAtMs_desc`) | Unbounded `observeOrgCollection` | `observeQuery` (`orderBy("createdAtMs", DESC).limit(20)`) | `20` | `createdAtMs` | Safe: Undo button uses only the latest snapshot (`sortByDescending(createdAtMs).firstOrNull()`). |
| `stockTransfers` | `StockCatalogRepository` (`limit200_createdAtMs_desc`) | Unbounded `observeOrgCollection` | `observeQuery` + `startAfter` pagination (`<= 5` pages/session) | `200` | `createdAtMs` | Safe: stock balances live in `stockTransactions`; `stockTransfers` renders only the inter-school transfer log dialog. |
| `bulkImportLogs` | `SessionPromotionAndBackupRepository` (`limit50_importedAtMs_desc`) | Direct `.snapshots(INCLUDE)` (unbounded) | `observeQuery` + `startAfter` pagination (`<= 5` pages/session) | `50` | `importedAtMs` | Safe: display-only "Recent Bulk Imports" history list; never read during import execution or Backup ZIP. |
| `backupExportLogs` | `SessionPromotionAndBackupRepository` (`limit50_exportedAtMs_desc`) | Direct `.snapshots(INCLUDE)` (unbounded) | `observeQuery` + `startAfter` pagination (`<= 5` pages/session) | `50` | `exportedAtMs` | Safe: display-only "Recent Manual Backups" list; `lastBackupEpochMs` comes from `org.settings`. |
| `classDiaryHistory` | `DiaryAndBirthdaysRepository` (`limit200_timestampMs_desc`) | Direct `.snapshots(INCLUDE)` (unbounded) | `observeQuery` + `startAfter` pagination (`<= 5` pages/session) | `200` | `timestampMs` | Safe: append-only edit/delete revision log tab; active entries live in `classDiaryEntries`. |

### Session Pagination & Offline Behaviour
- **Quiet UI footer (`HistoryPaginationFooter.kt`):** Shown below paginated D3-A lists (`CashBookScreen`, `StockTakeAndTransferScreens`, `BulkStudentImportScreen`, `BackupExportScreen`, `ClassDiaryTabsAndCards`):
  - Text: `"सबसे नई N प्रविष्टियाँ दिखाई जा रही हैं"` / `"Showing the latest N entries"`
  - Button (`>= 48.dp` via `SecondaryButton`): `"और पुरानी देखें"` / `"Load older"`
  - Each tap performs a single one-shot `.get()` with `startAfter(lastVisible).limit(N)` capped at **`5` pages per session** (`MAX_HISTORY_PAGES_PER_SESSION = 5`), hiding automatically when fewer than `N` docs return or the 5-page session cap is reached.
- **Offline guard:** The bounded live listener continues serving cached docs offline. Tapping `"और पुरानी देखें"` while offline displays the standard offline error via `FeedbackController` and performs **no** Firestore `.get()`.
- **Debug ReadMeter (`ReadMeter.recordSnapshot` / `recordOneShotGet`):** Strictly behind `if (!BuildConfig.DEBUG) return` (zero release logging, zero PII), appending `[queryKey]` for bounded queries so active read diagnostics show each bounded listener's `queryKey` and doc count.

---

## 2. Not Bounded in D3-A — and Why

1. **`deletedUsers`** (`OrgMembersAndRolesRepository.kt`):
   - **Fails Safety Checks #2 and #3:** Not a display list. It builds `deletedUserUids: Set<String>` passed into `AuthorDisplayHelper.resolveAuthorName(...)` across 15+ screens for DPDP masking of deleted staff names, and its documents only carry `{uid, deletedAt: serverTimestamp()}` with no `clientCreatedAtMs` field.
2. **`cashBookAuditLogs` Transport-Only Branch** (`ExamsStockTransportRepository.kt`):
   - Uses `.whereEqualTo("sourceModule", "TRANSPORT")` without `orderBy(clientCreatedAtMs)` so non-Cash-Book Transport staff can query without requiring a 2-field composite index on Firestore Enterprise Edition.
3. **`stockTransactions`** (`ExamsStockTransportRepository.kt`):
   - Used to compute real-time current stock-in-hand balances per item/variant (`StockSummaryEngine`) across Stock & Home; must stay complete.
4. **`visitorEntries` & `gatePasses`** (`RemarksPtmGateRepository.kt`):
   - Gate passes carry active status checks (`PENDING` / `APPROVED` / exit verification) and visitor entries feed daily open-checkout checks; left unbounded for safety.
5. **`birthdayWishes`** (`DiaryAndBirthdaysRepository.kt`):
   - Queried to enforce single-wish-per-person-per-year uniqueness and active birthday badge states on Home.

---

## 3. Out of Scope — Reserved for D3-B

All financial, academic, master-roster, and export-critical collections remain completely unbounded in D3-A:
- **Finance & Salary:** `feeReceipts`, `feeStructures`, `studentFeeOverrides`, `feePolicies`, `cashBookEntries`, `cashBookDayClosings`, `salaryRuleConfigs`, `staffSalaryProfiles`, `salaryMonthlyRecords`, `staffSalaryAdvances`, `salaryMonthLocks`, `salaryAuditLogs` *(already `limit`/lazy audit handled separately)*.
- **Academic & Identity:** `students`, `marks`, `coScholastic`, `termInfo`, `teachers`, `teacherLeaves`, `substitutions`, `members`, `joinRequests`, `schoolNotices`.
- **Cloud ZIP Backup / Export:** One-shot export fetches (`curriculumRepo.fetchPlansForSchool`, `libraryRepo.fetchBooksForSchool`, `libraryRepo.fetchLoansForSchool`, `driverLinkRepo.fetchBackupRecordsForSchool`, `awaitFullSessionStudentAttendanceLoaded`) remain unbounded so backups are never truncated.
