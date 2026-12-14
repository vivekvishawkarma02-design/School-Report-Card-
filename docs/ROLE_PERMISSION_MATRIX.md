# Role & Permission Matrix — UI vs `firestore.rules`

> Generated as part of **TASK L1-B** by inspecting:
> - `app/src/main/java/com/example/domain/OrgAccessModels.kt`
> - `app/src/main/java/com/example/domain/RoleTemplateModels.kt`
> - `app/src/main/java/com/example/domain/TeacherScopeWorkloadAttendanceEngine.kt`
> - `firestore.rules` (lines 1–2663)

---

## 1. Roles in Codebase

| Role (`OrgRole` / Template) | Wire `role` in Firestore | Scope & Notes |
|---|---|---|
| **Owner** | `OWNER` | Full unrestricted access across all schools and all 23 modules + exclusive authority over Owner-only operations (billing, org delete, ownership transfer, TC/leaving/archive, salary month lock, student erasure, marksheet register, signatures, gate pass cancel, stock transfers, backup/import logs, saved roles, invite codes, granting salary access). |
| **Office Operator** (Preset) | `OFFICE_OPERATOR` | School-scoped (`allSchools` or `schools[]`). Default preset: `EDIT` on `students`, `studentRegister`, `marks`, `coScholastic`, `reports`, `timetable`, `teachers`, `attendance`, `fees`, `certificates` (non-TC), `cashBook`, `enquiry`, `exams`, `stock`, `transport`, `sessionPromotion`, `resultAnalysis`, `classDiary`, `studentRemarks`, `gate`; `VIEW` on `settings`; `NONE` on `members`, `salary`. |
| **Teacher** (Preset) | `TEACHER` | School-scoped + **strictly scoped by `teacherScopes/{uid}`** for Marks (assigned `(school, class, section, subject)` + open exams), Co-Scholastic/TermInfo (assigned Class Teacher sections only), Attendance (Class Teacher sections within `classTeacherAttendanceEditDaysBack` window), Diary/Homework & Remarks & PTM (assigned classes/sections). Default preset: `VIEW` on `students`, `reports`, `timetable`, `resultAnalysis`; `EDIT` on `marks`, `coScholastic`, `attendance`, `classDiary`, `studentRemarks`; `NONE` on `fees`, `cashBook`, `salary`, `settings`, `members`, `stock`, `transport`, `certificates`, `enquiry`, `exams`, `sessionPromotion`, `gate`. |
| **Fee Clerk** (Role Template) | `OTHER` (`customRoleName = "Fee Clerk"`) | Built-in `RoleTemplate` preset: `EDIT` on `fees`, `cashBook`, `transport`; `VIEW` on `students`, `studentRegister`, `reports`, `certificates`, `enquiry`, `stock`; `NONE` on `marks`, `coScholastic`, `attendance`, `timetable`, `teachers`, `salary`, `settings`, `members`, `exams`, `sessionPromotion`, `classDiary`, `studentRemarks`, `gate`, `resultAnalysis`. |
| **Librarian** (Role Template, M5) | `OTHER` (`customRoleName = "Librarian"`) | Built-in `RoleTemplate` preset: `EDIT` on `stock` (full Library Catalog, CSV import, Issue/Renew/Return, Overdue & PDF/CSV Reports); `VIEW` on `students`, `reports`; `NONE` on all other modules (can optionally add `fees: EDIT` to collect fines directly into CashBook, otherwise records fines as `PENDING` for Fee Clerk / Owner settlement). |
| **Other Staff** (`OTHER` default) | `OTHER` | Least-privilege default: `VIEW` on `students`, `reports`, `timetable`; `NONE` on all other modules until customised by Owner. |
| **Saved / Custom Roles** | `OTHER` (with `customRoleName`) | Created/edited/deleted by **Owner only** (`savedRoles` rule `a7(O, I)`). Each module is explicitly `none` / `view` / `edit`. `salary` permission can only be granted by Owner (`m1(O, permissions)`). |
| **Driver** (Preset, M13) | `DRIVER` | Transport-only role (`isTransportOnly = true`). **All 23 school modules strictly `NONE`**, `allSchools = false`, `schools = []`. Opening the main School Report Card app renders `TransportOnlyAppGuardScreen` with **zero school Firestore listeners started**. Granted access exclusively to linked `ACTIVE` buses in the dedicated **School Transport** app (`busSummaries`, `driverLinkCodes` redeem, `busLive`, `childBusStatus`, `busTrips`). |
| **Helper** (Preset, M13) | `HELPER` | Transport-only role (`isTransportOnly = true`). Identical zero-school-access isolation as `DRIVER` (`allSchools = false`, `schools = []`, all 23 modules `NONE`, `TransportOnlyAppGuardScreen` in main app). Authorized for linked `ACTIVE` buses in the **School Transport** app. |
| **Legacy `ADMIN`** | Migrated to `OTHER` (`"Admin (old)"`) | `OrgAccessEvaluator.planLegacyAdminMigrations` converts legacy `role == "ADMIN"` to `OTHER` while preserving existing `permissions` and `schools`. `firestore.rules` does **not** grant Owner privileges to `ADMIN`; `SchoolUiState.isAdmin` delegates strictly to `isOwner`. |

---

## 2. Module-Level Matrix (UI vs `firestore.rules`)

Legend: **E** = Edit (read+write), **V** = View (read-only), **—** = Denied, **S** = Scoped (own class/subject/section only).

| Module (`AppModule`) | Owner (UI / Rules) | Office Operator Preset (UI / Rules) | Teacher Preset (UI / Rules) | Fee Clerk Template (UI / Rules) | Other Default (UI / Rules) | Parity Status |
|---|---|---|---|---|---|---|
| `students` | E / E | E / E (no LEFT/ARCHIVED) | V / V | V / V | V / V | **MATCH** |
| `studentRegister` | E / E | E / E (no LEFT/ARCHIVED) | — / — | V / V | — / — | **MATCH** |
| `marks` | E / E | E / E | E(S) / E(S) | — / — | — / — | **MATCH** (Note 1) |
| `coScholastic` | E / E | E / E | E(S) / E(S) | — / — | — / — | **MATCH** |
| `reports` | E / E | E / E | V / V | V / V | V / V | **MATCH** |
| `attendance` | E / E | E / E | E(S) / E(S) | — / — | — / — | **MATCH** |
| `timetable` | E / E | E / E | V (+ own leave) / V (+ own leave) | — / — | V / V | **MATCH** |
| `teachers` | E / E | E / E | — (+ own profile) / — (+ own profile) | — / — | — / — | **MATCH** |
| `fees` | E / E | E / E | — / — | E / E | — / — | **MATCH** |
| `cashBook` | E / E | E / E (approval cap) | — / — | E / E (approval cap) | — / — | **MATCH** |
| `certificates` | E / E | E (non-TC) / E (non-TC) | — / — | V / V | — / — | **MATCH** |
| `enquiry` | E / E | E / E | — / — | V / V | — / — | **MATCH** |
| `exams` | E / E | E / E | — (+ own duties) / — (+ own duties) | — / — | — / — | **MATCH** |
| `stock` | E / E | E (no transfers) / E (no transfers) | — / — | V / V | — / — | **MATCH** |
| `transport` | E / E | E / E | — / — | E / E | — / — | **MATCH** |
| `salary` | E / E | — / — | — (+ own slip if enabled) / — (+ own slip if enabled) | — / — | — / — | **MATCH** |
| `sessionPromotion` | E / E | E (no undo) / E (no undo) | — / — | — / — | — / — | **MATCH** |
| `resultAnalysis` | E / E | E / E | V(S) / V(S) | — / — | — / — | **MATCH** |
| `classDiary` | E / E | E / E | E(S) / E(S) | — / — | — / — | **MATCH** |
| `studentRemarks` | E / E | E / E | E(S) / E(S) | — / — | — / — | **MATCH** |
| `gate` | E / E | E (no pass cancel) / E (no pass cancel) | — / — | — / — | — / — | **MATCH** |
| `settings` | E / E | V / V | — / — | — / — | — / — | **MATCH** |
| `members` | E / E | — / — | — / — | — / — | — / — | **MATCH** |

---

## 3. Sensitive Operations Matrix (Owner / Settings-Edit / Non-Owner)

| Sensitive Action | Firestore Rule (`firestore.rules`) | UI Guard | Parity & Findings |
|---|---|---|---|
| **Organisation delete / Ownership transfer / Billing (`subscription/current`)** | Owner only (`W(O)` / `ownerUid == B()`) | `isOwner` only | **MATCH** |
| **Student TC issuance (`certificateType == 'TC'`)** | Owner only (`n7` → `W(O)`) | `isOwner` / `OfficeOpsAccessEvaluator.canIssueTc` | **MATCH** |
| **Student Leaving (`status == LEFT`, `leftDate`, etc.) & Archive (`ARCHIVED`)** | Owner only (`r9` → `(!i \|\| g) && (!j \|\| g)`) | `isOwner` | **MATCH** |
| **Salary month lock (`salaryMonthLocks`) & Granting `salary` permission** | Owner only (`W(O)`, `m1`) | `isOwner` / `SalaryAccessEvaluator` | **MATCH** |
| **Salary self-view toggle (`allowTeachersToViewOwnSlips`)** | Owner only (`salaryRuleConfigs:2245-2246`) | `isOwner` | **MATCH** |
| **Stock inter-school transfers (`stockTransfers`, `TRANSFER_IN`/`OUT`)** | Owner only (`stockTransfers:2434`, `s1:1771`) | `isOwner` | **MATCH** |
| **Gate pass cancel (`gatePasses` update)** | Owner only (`gatePasses:2342`) | `isOwner` | **MATCH** |
| **School Signatures (`schoolSignatures`, `schoolSignaturePrintConfigs`)** | Owner only (`a7(O, I)`) | `isOwner` | **MATCH** |
| **Marksheet Register & Counters (`marksheetRegisters`, `marksheetCounters`)** | Owner only (`W(O)`) | `isOwner` | **MATCH** |
| **Saved Roles & Invite Codes** | Owner only (`a7(O, I)`) | `isOwner` | **MATCH** |
| **Privacy Hub — Retention Settings (`retentionSettings`), Data Requests (`dataRequests`), Incident Log (`incidentLog`)** | Owner OR `settings: edit` (`Z(O, 'settings', S)`) | `canManagePrivacyHub` (`isOwner \|\| canEdit(SETTINGS)`). **Fixed L1B-01**: guarded `getRetentionSettings` inside `loadPrivacyHubDataForActiveSchool` so non-`settings: edit` callers cannot trigger `PERMISSION_DENIED`. | **FIXED (L1B-01)** |
| **Student Erasure Execution (M6) — `childSummaries` delete, `studentInfo` delete, `studentDocuments` delete, `feeReceipts` anonymise** | Owner only (`g3(O, I)` / `W(O)`). `feeReceipts` **never** allows single-doc `delete` (`b0(O)` only). | `executeStudentErasurePlan` requires `OrgAccessEvaluator.isOwner`. **Fixed L1B-17**: stopped attempting `feeReceipts` delete and separated `studentFeeOverrides` deletion from `feeReceipts` name anonymisation. | **FIXED (L1B-17)** |
| **Parent Summary publish (`childSummaries` create/update)** | Owner OR active school-scoped `edit` on `students`, `studentRegister`, `fees`, `attendance`, `marks`, `classDiary`, `settings`, OR non-Teacher `edit` on `stock` (Librarian), `exams`, `timetable`, `teachers` (Academic Manager) (`x6`, M9) | `ParentBridgeAccessPolicy.canWriteChildSummary` mirrors `x6` exactly; `ChildSummaryPublisher` skips non-permitted roles; Parent Link Self-Test requires Owner or `settings: edit`. | **MATCH (M9)** |
| **Parent Link Code create / revoke (`parentLinkCodes`)** | Owner OR `edit` on `settings`, `students`, `studentRegister` (`n0`) | `ParentBridgeAccessPolicy` checks Owner or `settings`/`students`/`studentRegister` edit. | **MATCH** |
| **Bulk Import Logs & Backup Export Logs (`bulkImportLogs`, `backupExportLogs`)** | Owner only (`W(O)`) | `SessionPromotionAndBackupViewModelExtensions` logs only for Owner; JSON local backup is device-local Room/file only. | **MATCH** |
| **Curriculum & Syllabus Tracker (M4) — `curriculumPlans`, `curriculumTemplates`, `curriculumSettings`** | **Manage (create/edit structure/delete plans, templates, thresholds)**: Owner OR `teachers: edit` OR `timetable: edit` OR `settings: edit` (`F8`). **Teacher (`role == TEACHER`)**: `get` ONLY assigned `(school, class, subject)` plan docs (`F9`, via `teacherScopes.assignedClassSubjects` / `assignedClassSectionSubjects` / legacy `members.assignedClassSubjects`; `list` denied) and `update` ONLY `progressByChapterId` (`k1(['progressByChapterId'])`). **View-Only staff**: `get`/`list` plans & settings when `marks`/`reports`/`timetable`/`teachers` view (`G3`), no writes. **Fee Clerk (`OTHER` with no academic view)**: denied. | `CurriculumAccessEvaluator` + `SchoolUiState.canManageCurriculum` / `canAccessCurriculum` / `visibleCurriculumPlansForActiveSession` + `CurriculumRepository.fetchPlansForTeacher` (doc-by-doc `get()` on assigned pairs only). | **MATCH** |
| **Library Module (M5) — `libraryBooks`, `libraryLoans`, `librarySettings`** | **Manage**: Owner OR `settings: edit` OR non-Teacher with `stock: edit` (`G5`). Enforces `G9` atomic `activeLoanByAccession` lock on issue (`libraryLoans` create). **Delete book**: only if `!hasHistory && size(activeLoanByAccession) == 0` (or Owner teardown). **Read (`G4`)**: active school-scoped Teacher, `settings: view`, or `stock`/`students`/`fees` view/edit. **Fee Clerk (`fees: edit`)**: `libraryLoans` fine-settlement update ONLY (`fineStatus`, `finePaidPaise`, `fineReceiptId`, `meta`, editor fields). **Teacher**: read-only Catalog & own-class Overdue even if `stock: edit`. **DPDP Erasure**: Owner can anonymise money-linked closed loans (`borrowerName`/`meta`) or delete non-money closed loans (`fineDuePaise == 0 && finePaidPaise == 0 && fineReceiptId == ''`). | `LibraryAccessEvaluator` + `SchoolUiState.canManageLibrary` / `canViewLibrary` / `canCollectLibraryFineToCashBook` + `LibraryRepository` transactions & Fee Clerk fine-only update path. | **MATCH** |
| **Driver Link & Bus Summaries (M10) — `busSummaries`, `driverLinkCodes`** | **Read `busSummaries`**: active school-scoped member with `transport`/`settings` view or edit OR `students`/`studentRegister` edit (`I5`), OR linked Driver (`me() in driverUids && status == 'ACTIVE'`, `I3`). **Publish/Sync `busSummaries`**: Owner OR active school-scoped member with `edit` on `settings`/`transport`/`students`/`studentRegister` (`I4`). **Issue/Revoke codes (`driverLinkCodes`), list active codes (`u5`), remove linked driver (`I7`)**: Owner OR `transport: edit` OR `settings: edit` (`f9`). **Driver UID**: `get`/`collectionGroup list` ONLY linked `ACTIVE` `busSummaries`; atomic 2-doc batch redeem (`G0`+`H9`); self-unlink (`G1`); zero access to staff, students, fees, or other buses. **Delete**: Owner or org teardown (`c4`). | `DriverBridgeAccessPolicy` (`canManageDriverLinks`, `canPublishBusSummary`, `canReadBusSummaryLinkCard`) + `DriverLinkRepository` + `BusSummaryPublisher`. | **MATCH (M10)** |
| **Live Bus & Viewer Allowlist (M11) — `busViewers`, `busLive`** | **Read `busViewers`**: staff `J1` (`transport`/`settings`/`students`/`studentRegister` in bus school); parents & drivers **denied**. **Write/Delete `busViewers`**: staff `J2` (`transport`/`settings`/`students`/`studentRegister` edit) or Owner teardown (`c4`). **Read `busLive`**: authorized linked guardian (`me() in get(busViewers/{busKey}).data.guardianUids`, `J3`) OR linked Driver (`J7`) OR school staff (`J8`). **Write `busLive`**: linked Driver ONLY (`J6` — valid `RUNNING` telemetry or `ENDED` 10-key strip). **Delete `busLive` ("End stuck trip")**: Owner or bus-school `settings`/`transport` edit (`J9`) + `auditLog` (`targetType = 'busLive'`). | `DriverBridgeAccessPolicy` (`canManageDriverLinks` gates `"End stuck trip"` with explicit confirmation dialog) + `BusViewerPublisher` (`1,500 ms` debounce + immediate revocation on leave/archive/erasure/unlink) + `DriverLinkRepository.fetchBusLiveOnDemand`. | **MATCH (M11)** |

| **Transport Membership Gate & `expireAt` TTL (M13)** | All 6 Transport driver paths (`busSummaries` get/list/collectionGroup, `driverLinkCodes` redeem batch, `busLive` get/create/update, `childBusStatus` get/list/create/update, `busTrips` get/list/create/update) now strictly require an active org `members/{uid}` doc with `status == 'active'` AND `role in ['DRIVER', 'HELPER']` (in addition to `uid in busSummaries.driverUids` and `busSummaries.status == 'ACTIVE'`). Driver self-unlink (`G1('driverUids')`) remains allowed for any signed-in linked UID even after member removal. Optional write-once `expireAt` Firestore `Timestamp` matching `expireAtMs` accepted on `childBusStatus` and `busTrips` create. | `OrgRole.DRIVER` / `OrgRole.HELPER` + `OrgRole.fromRawOrNull()` fail-closed zero access + `TransportOnlyAppGuardScreen` + `OrgAccessEvaluator.canUseMainSchoolApp` + Members Transport filter & approval/invite transport hint. | **MATCH (M13)** |
| **Transport Plan & Slot Pinning (M14) — `transportPlan`, `transportPlanRequests`, `transportRoutes.planPinned`, `busSummaries` plan fields** | **`transportPlan/current`**: `get` by Owner or non-`DRIVER`/`HELPER` staff with `transport`/`settings` view (`h3`); `create`/`update` strictly `false` (Firebase Console / Admin SDK only); `list`/`delete` strictly org teardown (`u(O)`). **`transportPlanRequests/current`**: Owner only (`Q(O)` + `M1` schema); `list`/`delete` on teardown (`u(O)`). **`transportRoutes.planPinned`**: Owner only (`Q(O)`) to enable or change; non-Owner `transport: edit` can edit other route fields while preserving `planPinned`. **`busSummaries`**: all-or-none 8 plan fields (`M0`) written by existing `I4` staff; zero price/contact keys. | `TransportPlanSummaryCard` shows `"Choose Plan"` CTA to `isOwner` only (view-only staff see status card without CTA); `VehiclePlanPinSwitchSection` renders switch to `isOwner` only; `observeTransportPlanRequest` starts for `isOwner` only. | **MATCH (M14)** |

---

### Notes
1. **Note 1 (`marks` empty-scope Teacher)**: Production UI and ViewModel use `TeacherWorkloadAccessEvaluator.canEditMarks` (`TeacherScopeWorkloadAttendanceEngine.kt:207`), which strictly denies a Teacher when `teacherScope == null && assignedClassSubjects.isEmpty()`, matching `firestore.rules:321-333` (`s4`). Legacy helper `OrgAccessEvaluator.canEditMarksFor` is unused in production UI and retained for legacy test compatibility.
2. **Note 2 (M13 Intentional Rules Diff)**: Against the pre-M13 `2,282`-probe differential snapshot, exactly **28** Transport driver probes changed because pre-M13 test actors (`UID_DRIVER_1`, `UID_DRIVER_2`, `UID_DRIVER_UNLINKED`) had no `members/{uid}` document (`26` memberless driver probes flipped `ALLOW -> DENY`, plus `2` downstream `S2_EDIT` read probes flipped `DENY -> ALLOW` only because `DRIVER_1` could no longer create those docs). Zero non-Transport probes changed (`2,254/2,282` identical), and `140` new `ext.m13.*` probes (`2,422` total) verify active `DRIVER`/`HELPER`, removed/missing/non-driver rejection, self-unlink, `expireAt`, and `44` school-data isolation checks.

