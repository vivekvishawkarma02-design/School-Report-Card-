# Firestore Query & Index Inventory (A7 — Main, Parent & Driver Apps)

> **Database Edition Note:** The production named database (`ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`) runs on **Firestore Enterprise Edition**. See `docs/FIRESTORE_INDEXES_AND_EDITION.md` for why `firestore:indexes` CLI deploy returns HTTP 400 on `fieldOverrides` while rules deployment succeeds.

---

## 1. Main App (`com.vivek.schoolreportcard`) Queries

| Repository / Caller | Collection / Path | Query Pattern | Composite / Field Index Needed? | Startup / Home Launch? |
|---|---|---|---|---|
| `OrgAuthAndMembershipRepository` | `users/{uid}` / `orgCodes/{code}` / `organisations/{orgId}/members/{uid}` | Point `.get()` or single-doc listener | **None** | Yes (auth & active org profile) |
| `SchoolsCloudRepository` | `organisations/{orgId}/schools/{S}/students`, `marks`, `markEditLogs`, `coScholastic`, `termInfo` | Single-collection `.whereEqualTo(...)` + `.limit(...)` or single-doc lookup | **None** (single-field auto-indexed) | Scoped to active school/session |
| `StudentAttendanceRepository` | `organisations/{orgId}/studentAttendance` | Single equality filters (`schoolId`, `session`) with bounded limits | **None** (in-memory sort by date) | No (Attendance tab only) |
| `FeeAndSalaryRepository` | `feeReceipts`, `feeStructures`, `studentFeeOverrides`, `staffSalaryProfiles`, `salaryMonthlyRecords` | Equality filter (`schoolId`) or point doc `get()` | **None** (in-memory sort avoids composite indexes) | No (Finance module) |
| `ChildSummaryPublisher` | `organisations/{orgId}/childSummaries/{childKey}` | Direct doc `.get()` / `.set()` by deterministic `{childKey}` + `.whereIn(FieldPath.documentId(), chunk10)` | **None** | No (only on student/marks/fee/attendance writes) |
| `BusSummaryPublisher`, `BusViewerPublisher` & `BusRoutePublisher` | `busSummaries/{busKey}`, `busViewers/{busKey}`, `busRoutes/{busKey}`, `busLive/{busKey}`, `childBusStatus`, `busTrips` | Direct doc `.get()` / `.set()` and single-field `whereEqualTo("busKey", ...)` bounded `.limit(...)` | **None** | No (Transport / Diagnostics only) |
| `TransportPlanRepository` | `transportPlan/current`, `transportPlanRequests/current` | Single point doc `.get()` / listener | **None** | Only when Transport / Owner plan screens open |
| `OrgLifecycleAndTeardownRepository` | All `97` org subcollections + `5` school subcollections | `.limit(200).get()` chunked delete (**except** `subscription/current`, which uses direct `.document("current").get()` + `.delete()`) | **None** | No (explicit Owner Delete Organisation action) |
| `CertificatesCashBookEnquiryRepository` & `ExamsStockTransportRepository` *(D3-A)* | `organisations/{orgId}/cashBookAuditLogs` (full Cash Book path) | Single-field `orderBy("clientCreatedAtMs", DESCENDING).limit(200)` via shared `queryKey` + `startAfter` cursor `.get()` (max 5 pages/session); `sourceModule=TRANSPORT` branch keeps `.whereEqualTo("sourceModule", "TRANSPORT")` | **None** (single-field auto-indexed) | No (`CASH_BOOK_AUDIT` / `TRANSPORT_DETAIL` lazy) |
| `LeavesAndSubstitutionsRepository` *(D3-A)* | `organisations/{orgId}/timetableUndoSnapshots` | Single-field `orderBy("createdAtMs", DESCENDING).limit(20)` via `SharedCollectionListeners.observeQuery` | **None** (single-field auto-indexed) | No (`TIMETABLE_ADMIN` lazy) |
| `StockCatalogRepository` *(D3-A)* | `organisations/{orgId}/stockTransfers` | Single-field `orderBy("createdAtMs", DESCENDING).limit(200)` + `startAfter` cursor `.get()` (max 5 pages/session) | **None** (single-field auto-indexed) | No (`STOCK` lazy, Owner only) |
| `SessionPromotionAndBackupRepository` *(D3-A)* | `organisations/{orgId}/bulkImportLogs`, `organisations/{orgId}/backupExportLogs` | Single-field `orderBy("importedAtMs" \| "exportedAtMs", DESCENDING).limit(50)` + `startAfter` cursor `.get()` (max 5 pages/session) | **None** (single-field auto-indexed) | No (`SESSION_BACKUP` lazy, Owner only) |
| `DiaryAndBirthdaysRepository` *(D3-A)* | `organisations/{orgId}/classDiaryHistory` | Single-field `orderBy("timestampMs", DESCENDING).limit(200)` + `startAfter` cursor `.get()` (max 5 pages/session) | **None** (single-field auto-indexed) | No (`DIARY` lazy tab) |

---

## 2. Companion App Contracts Owned by Main App Schema

| Consumer App | Collection / Group | Query Pattern | Required Firestore Index (`firestore.indexes.json` / Console on Enterprise) |
|---|---|---|---|
| **Parent App** | `collectionGroup("childSummaries")` | `.whereArrayContains("guardianUids", uid)` | **Collection Group:** `childSummaries` — `guardianUids` (`ARRAY_CONTAINS`) |
| **Driver App** | `collectionGroup("busSummaries")` | `.whereArrayContains("driverUids", uid).whereEqualTo("status", "ACTIVE")` | **Collection Group Composite:** `busSummaries` — `driverUids` (`ARRAY_CONTAINS`) + `status` (`ASCENDING`) |
| **Driver / Parent Live & Route** | `busLive/{busKey}`, `busViewers/{busKey}`, `busRoutes/{busKey}`, `childBusStatus/{childKey}_{yyyyMMdd}` or `..._{yyyyMMdd}_{M\|E}` *(D7a)* | Direct point `.get()` by known doc ID (`list` denied to guardians on `busRoutes`, `busLive`, and `childBusStatus`) | **None** |
| **Driver Boarding List** | `organisations/{orgId}/childBusStatus` | `.whereEqualTo("busKey", busKey).whereEqualTo("date", dateIso)` *(field name is `date`, NOT `dateIso`)* | Optional 2-field composite (`childBusStatus`: `busKey` ASC + `date` ASC); equality-only queries auto-merge unless an `orderBy` is added |
| **Driver / Staff Trip History** | `organisations/{orgId}/busTrips` | `.whereEqualTo("busKey", busKey).whereGreaterThanOrEqualTo("date", fromDate).orderBy("date", DESCENDING)` | **Required Composite Index on Firestore Standard Edition:** `busTrips` — `busKey` (`ASCENDING`) + `date` (`DESCENDING`). *(Enterprise Edition caveat: named Enterprise databases manage indexes in Console / Terraform because CLI `firestore:indexes` returns HTTP 400 on `fieldOverrides`; see `docs/FIRESTORE_INDEXES_AND_EDITION.md`.)* |

---

## 3. Graceful `FAILED_PRECONDITION` (Missing Index) Handling

- In `app/src/main/java/com/example/util/FirestoreErrorHandler.kt`, `FirebaseFirestoreException.Code.FAILED_PRECONDITION`:
  - Never exposes raw `https://console.firebase.google.com/...` URLs to end users.
  - Displays calm bilingual guidance:
    - **EN:** `"A database index is still being prepared (Ref: IDX-01). Next step: check for an app update or try again in a few minutes."`
    - **HI:** `"डेटाबेस इंडेक्स अभी तैयार नहीं है (कोड: IDX-01)। कृपया थोड़ी देर बाद फिर प्रयास करें या ऐप अपडेट जांचें।"`
  - Logs scrubbed context in debug builds only and reports non-fatal diagnostics via `CrashReporter.recordNonFatal` (zero PII).
- In `SchoolsCloudRepository.kt`, `StudentAttendanceRepository.kt`, and `TeacherAttendanceAndScopeRepository.kt`, each sub-flow inside `combine(...)` attaches its own `.catch` (rethrowing `CancellationException`) so a single transient slice error does not crash the entire combined screen stream.
