# Cross-Module Permission Matrix — UI vs `firestore.rules`

> **Audit Basis:** Direct comparison of `firestore.rules` (2,672 lines, 137,658 B), `OrgAccessModels.kt`, `RoleTemplateModels.kt`, `TeacherScopeWorkloadAttendanceEngine.kt`, `AppNavigationRegistry.kt`, `SafeRenameAndDeleteViewModelExtensions.kt`, `SchoolViewModelStudentsAndMarks.kt`, `FeePaymentReceiptDialog.kt`, and `docs/ROLE_PERMISSION_MATRIX.md`.
> **Legend:** `E` = Edit (Create/Update), `V` = View (Read-only), `D` = Delete, `S` = Scoped to assigned class/section/subject, `Own` = Self record only, `—` = Denied.

---

## 1. Summary of Verified UI vs `firestore.rules` Mismatches (9 Findings)

Every mismatch below was verified line-by-line against `firestore.rules` and Kotlin UI/ViewModel code:

| # | Severity | Module / Collection | Status (Task D1) | Summary of Fix or Deferral |
|---|---|---|---|---|
| **PM-1** | **HIGH** | Fees / `feeReceipts` (concession approval cap) | **FIXED** | `C1c` in `firestore.rules` reads `feeStructures/fstr_{schoolId}_{session}.maxConcessionPercentWithoutAdminApproval` (defaults to `20` when absent), enforcing the per-school cap server-side unless Owner-approved. |
| **PM-2** | **HIGH** | Students / `schools/{S}/students/{I}` (hard delete) | **FIXED** | `students/{I}` `allow delete` tightened to Owner-only (`a1(O, I)`). Legacy `SchoolViewModel.deleteStudent()` already delegates to Owner-only `confirmHardDeleteStudent()`. |
| **PM-3** | **HIGH** | Remarks & PTM / `studentRemarks` & `parentMeetings` | **FIXED** | `r6` in `firestore.rules` now checks `e0(e) && q(e, 'studentRemarks')` so `TEACHER` writes are strictly restricted to `classTeacherSections`; client `RemarksGateAccessEvaluator` aligned (`member?.role != OrgRole.TEACHER`). |
| **PM-4** | **MEDIUM** | Notices / `schoolNotices` | **DEFERRED** | Preserved strict `fees` module gate (`SchoolNotice` decoupling awaits a dedicated 24th `notices` module key + role preset migration so security is never loosened silently). |
| **PM-5** | **MEDIUM** | Attendance / `studentAttendance` & `studentAttendanceEditLogs` | **DEFERRED** | `StudentAttendanceRepository` runs unfiltered org/school `list` listeners; tightening `list` in rules requires adding class/section `where(...)` predicates on client queries first. |
| **PM-6** | **MEDIUM** | Exams / `schools/{S}/marks` | **DEFERRED** | `StudentsAndMarksCloudRepository` subscribes to school-wide `marks` snapshots; tightening `list` requires matching class/subject `where(...)` query filters on client first. |
| **PM-7** | **MEDIUM** | Report Cards / `coScholastic` & `termInfo` | **DEFERRED** | `StudentsAndMarksCloudRepository` subscribes to school-wide `coScholastic` and `termInfo` collections; tightening `list` awaits scoped client queries. |
| **PM-8** | **MEDIUM** | Teachers / `teachers/{I}` (hard delete) | **FIXED** | `teachers/{I}` `allow delete` tightened to Owner-only (`a1(O, I)`), matching `confirmHardDeleteTeacher()`. |
| **PM-9** | **LOW** | Leaves / `teacherLeaves/{I}` & `documentTypes/{I}` | **FIXED** | Both `teacherLeaves/{I}` (`a1(O, I)`) and `documentTypes/{I}` (`c4(O, I)`) `allow delete` tightened to Owner-only (or org teardown). |

---

## 2. Complete Role × Module Access Matrix (All 31 Modules)

*Note: `Accountant` in the app corresponds to the built-in `Fee Clerk` Role Template (`OTHER` with `fees/cashBook/transport: edit`). `Librarian` is built-in `OTHER` with `stock: edit`. `Driver`/`Helper` are strictly isolated to the Transport app (`all 23 school modules = NONE`).*

| # | Module | Owner (UI / Rules) | Office Operator (UI / Rules) | Teacher (UI / Rules) | Fee Clerk / Accountant (UI / Rules) | Librarian (UI / Rules) | Driver / Helper (UI / Rules) | Parity |
|---|---|---|---|---|---|---|---|---|
| 1 | Students / Register / Profile | E+D / E+D | E / E | V / V | V / V | V / V | — / — | MATCH (`PM-2` fixed) |
| 2 | Admissions / Enquiry | E+D / E+D | E / E | — / — | V / V | — / — | — / — | MATCH |
| 3 | Student Attendance | E+D / E+D | E / E | E(S) / **V(All)**+E(S) | — / — | — / — | — / — | DEFERRED (`PM-5`) |
| 3b | Staff Attendance | E+D / E+D | E / E | V / V | — / — | — / — | — / — | MATCH |
| 4 | Session Promotion | E+Undo / E+Undo | E / E | — / — | — / — | — / — | — / — | MATCH |
| 5 | Bulk Student Import | E / E | — / — | — / — | — / — | — / — | — / — | MATCH |
| 6 | Exams & Schedules | E+D / E+D | E / E | Own duties / Own duties | — / — | — / — | — / — | MATCH |
| 6b | Marks & Pending Marks | E+D / E+D | E / E | E(S) / **V(All)**+E(S) | — / — | — / — | — / — | DEFERRED (`PM-6`) |
| 7 | Marksheet / Report Card | E / E | E (no reg) / E (no reg) | V / V | V / V | V / V | — / — | MATCH |
| 7b | Co-Scholastic & TermInfo | E+D / E+D | E / E | E(S) / **V(All)**+E(S) | — / — | — / — | — / — | DEFERRED (`PM-7`) |
| 7c | Result Analysis | V / V | V / V | V(S) / V(S) | — / — | — / — | — / — | MATCH |
| 8 | Timetable & Period Setup | E+Undo / E+Undo | E / E | V / V | — / — | — / — | — / — | MATCH |
| 9 | Curriculum Tracker | E+D / E+D | E / E | E(S, progress only) / E(S) | — / — | — / — | — / — | MATCH |
| 10 | Class Diary / Homework | E+D / E+D | E / E | E(S) / E(S) | — / — | — / — | — / — | MATCH |
| 11 | Remarks & PTM | E+D / E+D | E / E | E(S) / E(S) | — / — | — / — | — / — | MATCH (`PM-3` fixed) |
| 12 | Birthdays | E / E | E / E | V / V | — / — | — / — | — / — | MATCH |
| 13 | Certificates (TC / Non-TC) | E (All) / E (All) | E (Non-TC) / E (Non-TC) | — / — | V / V | — / — | — / — | MATCH |
| 13b | ID Cards & Signatures | E / E | ID Cards only / ID Cards only | — / — | — / — | — / — | — / — | MATCH |
| 14 | Notices (`schoolNotices`) | E+D / E+D | E (via `fees`) / E (via `fees`) | — / — | E (via `fees`) / E | — / — | — / — | DEFERRED (`PM-4`) |
| 15 | Fees & Receipts & Policy | E / E | E (cap) / E (cap) | — / — | E (cap) / E (cap) | — / — | — / — | MATCH (`PM-1` fixed) |
| 16 | Cash Book | E / E | E (cap) / E (cap) | — / — | E (cap) / E (cap) | — / — | — / — | MATCH |
| 17 | Salary | E+Lock / E+Lock | — / — | Own slip (opt) / Own slip | — / — | — / — | — / — | MATCH |
| 18 | Teachers & Setup | E+D / E+D | E / E | Own profile / Own profile | — / — | — / — | — / — | MATCH (`PM-8` fixed) |
| 18b | Members, Invites, Roles | E+D / E+D | — / — | — / — | — / — | — / — | — / — | MATCH |
| 19 | Leave & Substitutions | E+D / E+D | E / E | Own leave / Own leave | — / — | — / — | — / — | MATCH (`PM-9` fixed) |
| 20 | Library | E+D / E+D | E / E | V / V | V + Fine settle / V + Fine | E+D(unused) / E+D | — / — | MATCH |
| 21 | Inventory / Stock | E+Xfer / E+Xfer | E (no xfer) / E | — / — | V / V | E / E | — / — | MATCH |
| 22 | Gate Pass & Visitors | E+Cancel / E+Cancel | E (no cancel) / E | — / — | — / — | — / — | — / — | MATCH |
| 23 | Transport & Driver Link | E+Plan / E+Plan | E (no pin) / E (no pin) | — / — | E (no pin) / E | — / — | Linked Bus App only | MATCH |
| 24 | Backup ZIP / UDISE+ | E / E | UDISE only / UDISE only | — / — | — / — | — / — | — / — | MATCH |
| 25 | Schools Management | E+D / E+D | V / V | — / — | — / — | — / — | — / — | MATCH |
| 26 | Plan / Subscription | E / E | V(msg) / — | V(msg) / — | V(msg) / — | V(msg) / — | — / — | MATCH |
| 27 | Privacy / DPDP Hub | E+Erase / E+Erase | Consent only / Consent only | — / — | — / — | — / — | — / — | MATCH |
| 28 | Settings & App Lock | E / E | App/Own / App/Own | App/Own / App/Own | App/Own / App/Own | App/Own / App/Own | Guard screen only | MATCH |
| 29 | Parent-Link & Summaries | E / E | E / E | Sync only / Sync only | Sync only / Sync only | Sync only / Sync only | — / — | MATCH |
| 30 | Auth / Onboarding / Join | E / E | Own / Own | Own / Own | Own / Own | Own / Own | Own / Own | MATCH |
| 31 | Dashboard / Home | Role-scoped | Role-scoped | Role-scoped | Role-scoped | Role-scoped | Blocked (`Guard`) | MATCH |

---

## 3. Remaining Deferred Rules Work (`PM-4`..`PM-7`)

1. **PM-4 (`schoolNotices` module decoupling):** Introduce a dedicated 24th `notices` module key + role preset migration before changing `schoolNotices` rules so `fees`-restricted access is never widened silently.
2. **PM-5 / PM-6 / PM-7 (Teacher read scoping on `studentAttendance`, `marks`, `coScholastic`, `termInfo`):** Update client Firestore queries in `StudentAttendanceRepository.kt` and `StudentsAndMarksCloudRepository.kt` to filter by `className`/`section` first before tightening rule `list` predicates.
