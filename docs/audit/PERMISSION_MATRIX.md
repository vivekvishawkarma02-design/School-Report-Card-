# Cross-Module Permission Matrix — UI vs `firestore.rules`

> **Audit Basis:** Direct comparison of `firestore.rules` (2,672 lines, 137,658 B), `OrgAccessModels.kt`, `RoleTemplateModels.kt`, `TeacherScopeWorkloadAttendanceEngine.kt`, `AppNavigationRegistry.kt`, `SafeRenameAndDeleteViewModelExtensions.kt`, `SchoolViewModelStudentsAndMarks.kt`, `FeePaymentReceiptDialog.kt`, and `docs/ROLE_PERMISSION_MATRIX.md`.
> **Legend:** `E` = Edit (Create/Update), `V` = View (Read-only), `D` = Delete, `S` = Scoped to assigned class/section/subject, `Own` = Self record only, `—` = Denied.

---

## 1. Summary of Verified UI vs `firestore.rules` Mismatches (9 Findings)

Every mismatch below was verified line-by-line against `firestore.rules` and Kotlin UI/ViewModel code:

| # | Severity | Module / Collection | UI Behaviour (File & Line) | `firestore.rules` Behaviour (File & Line) | Risk / Impact |
|---|---|---|---|---|---|
| **PM-1** | **HIGH** | Fees / `feeReceipts` (concession approval cap) | `FeeStructureTab.kt:120` & `FeePaymentReceiptDialog.kt:554` enforce configurable `feeStructures.maxConcessionPercentWithoutAdminApproval` (`0..100%`). | `firestore.rules:1444` (`C1`) **hardcodes `20%`** (`(b.concessionAmount * 100) <= (b.totalBeforeConcession * 20)`). | If a school sets cap > 20% (e.g. 30%), Fee Clerk receipts fail with `PERMISSION_DENIED`. If cap < 20% (e.g. 0% or 5%), modified client can grant up to 20% without Owner approval! |
| **PM-2** | **HIGH** | Students / `schools/{S}/students/{I}` (hard delete) | `SafeRenameAndDeleteViewModelExtensions.kt:298` (`confirmHardDeleteStudent`) restricts hard delete strictly to `isOwner`. (`firestore.rules:783-784` also restricts `LEFT`/`ARCHIVED` status to Owner only.) | `firestore.rules:856` (`allow delete: if B(I) && o0(O,'students','studentRegister','sessionPromotion',S)`) allows **any non-Owner** with `students`/`studentRegister`/`sessionPromotion: edit` to hard-delete a student! Also legacy `SchoolViewModelStudentsAndMarks.kt:103-108` (`deleteStudent`) checks non-Owner `canEdit(STUDENTS)`. | Non-Owner Office Operator is blocked from *archiving* a student, yet rules allow them to *permanently delete* the student doc (bypassing Owner-only lifecycle protection & leaving orphans). |
| **PM-3** | **HIGH** | Remarks & PTM / `studentRemarks` & `parentMeetings` (Teacher scope on write) | UI (`RemarksAndPtmScreen.kt`) restricts Teachers to their assigned class-teacher / subject sections. | `firestore.rules:335-338` (`r6`) allows write if `q(e,'studentRemarks')` **without** checking `e0(e)` (`role != 'TEACHER'`). Since default Teacher preset has `studentRemarks: edit` (`ROLE_PERMISSION_MATRIX.md:17`), any Teacher can write remarks/class-PTMs for **ANY class** in the school! (Contrast `r5` at `:325` for `classDiary`, which properly checks `f.role != 'TEACHER' && g`.) | Cross-class Teacher write leak on student remarks and class PTMs. |
| **PM-4** | **MEDIUM** | Notices / `schoolNotices` (wrong controlling module) | Notices are general school announcements (holidays, exams, circulars, fees) used across the school. | `firestore.rules:1023,1237` maps `schoolNotices` strictly to the **`fees`** module (`C == 'schoolNotices' ? 'fees'`). | Teachers, Academic Managers, and Office Operators without `fees` access cannot view or publish school notices, while Fee Clerks who should only collect fees control all school-wide circulars. |
| **PM-5** | **MEDIUM** | Attendance / `studentAttendance` & `studentAttendanceEditLogs` (Teacher read scope) | UI (`StudentAttendanceScreen.kt`) restricts Teachers to their own `classTeacherSections`. | `firestore.rules:199,1356,1376` (`s5`, `d4`) grant `get`/`list` via `r(O,'attendance')` **without** `e0` (`role != 'TEACHER'`). Since default Teacher preset has `attendance: edit`, Teachers can read **ALL classes' attendance** across the school. (Writes `z3` ARE properly scoped.) | Over-broad Teacher read access on other classes' attendance & edit logs. |
| **PM-6** | **MEDIUM** | Exams / `schools/{S}/marks` (Teacher read scope) | UI (`MarksEntryScreen.kt`, `TeacherWorkloadAccessEvaluator`) restricts Teachers to assigned `(school, class, section, subject)`. | `firestore.rules:870,874` (`z0`, `z1`) grant `get`/`list` via `b0(d,'marks','reports','sessionPromotion')` **without** `e0(d)`. Since default Teacher preset has `marks: edit` + `reports: view`, Teachers can read **ALL students' marks for ALL classes & subjects**. (Writes `y7` ARE properly scoped.) | Over-broad Teacher read access across unassigned classes/subjects. |
| **PM-7** | **MEDIUM** | Report Cards / `coScholastic` & `termInfo` (Teacher read scope) | UI scopes Teachers to their class-teacher sections for editing. | `firestore.rules:919,945` grant `get`/`list` via `q9(O,'coScholastic','reports',S)` without `e0`. Since default Teacher preset has `coScholastic: edit` + `reports: view`, Teachers can read all classes' co-scholastic grades & term remarks. (Writes `r1`/`v5` ARE properly scoped.) | Over-broad Teacher read access on confidential term remarks of unassigned sections. |
| **PM-8** | **MEDIUM** | Teachers / `teachers/{I}` (hard delete) | `SafeRenameAndDeleteViewModelExtensions.kt:342` (`confirmHardDeleteTeacher`) restricts hard delete strictly to `isOwner`. | `firestore.rules:987` (`allow delete: if B(I) && a6(O,'teachers')`) allows **any non-Owner** with `teachers: edit` to hard-delete a teacher doc. | Non-Owner with `teachers: edit` can hard-delete a teacher record via API, breaking linked assignments/timetable/salary references. |
| **PM-9** | **LOW** | Leaves / `teacherLeaves/{I}` & `documentTypes/{I}` (non-Owner hard delete) | UI prefers Cancel (`CANCELLED`) for leaves and deactivate for document types to preserve audit/Salary LOP history. | `firestore.rules:1290` (`allow delete: if B(I) && a6(O,'timetable')`) lets non-Owners delete approved leaves; `firestore.rules:2450` lets non-Owner `students`/`studentRegister: edit` delete `documentTypes` even while `studentDocuments` delete is Owner-only (`:2457`). | Approved leave deletion can silently alter Salary LOP history; deleting a `documentType` orphans student document checklist references. |

---

## 2. Complete Role × Module Access Matrix (All 31 Modules)

*Note: `Accountant` in the app corresponds to the built-in `Fee Clerk` Role Template (`OTHER` with `fees/cashBook/transport: edit`). `Librarian` is built-in `OTHER` with `stock: edit`. `Driver`/`Helper` are strictly isolated to the Transport app (`all 23 school modules = NONE`).*

| # | Module | Owner (UI / Rules) | Office Operator (UI / Rules) | Teacher (UI / Rules) | Fee Clerk / Accountant (UI / Rules) | Librarian (UI / Rules) | Driver / Helper (UI / Rules) | Parity |
|---|---|---|---|---|---|---|---|---|
| 1 | Students / Register / Profile | E+D / E+D | E / E+**D** | V / V | V / V | V / V | — / — | **MISMATCH (PM-2)** |
| 2 | Admissions / Enquiry | E+D / E+D | E / E | — / — | V / V | — / — | — / — | MATCH |
| 3 | Student Attendance | E+D / E+D | E / E | E(S) / **V(All)**+E(S) | — / — | — / — | — / — | **MISMATCH (PM-5)** |
| 3b | Staff Attendance | E+D / E+D | E / E | V / V | — / — | — / — | — / — | MATCH |
| 4 | Session Promotion | E+Undo / E+Undo | E / E | — / — | — / — | — / — | — / — | MATCH |
| 5 | Bulk Student Import | E / E | — / — | — / — | — / — | — / — | — / — | MATCH |
| 6 | Exams & Schedules | E+D / E+D | E / E | Own duties / Own duties | — / — | — / — | — / — | MATCH |
| 6b | Marks & Pending Marks | E+D / E+D | E / E | E(S) / **V(All)**+E(S) | — / — | — / — | — / — | **MISMATCH (PM-6)** |
| 7 | Marksheet / Report Card | E / E | E (no reg) / E (no reg) | V / V | V / V | V / V | — / — | MATCH |
| 7b | Co-Scholastic & TermInfo | E+D / E+D | E / E | E(S) / **V(All)**+E(S) | — / — | — / — | — / — | **MISMATCH (PM-7)** |
| 7c | Result Analysis | V / V | V / V | V(S) / V(S) | — / — | — / — | — / — | MATCH |
| 8 | Timetable & Period Setup | E+Undo / E+Undo | E / E | V / V | — / — | — / — | — / — | MATCH |
| 9 | Curriculum Tracker | E+D / E+D | E / E | E(S, progress only) / E(S) | — / — | — / — | — / — | MATCH |
| 10 | Class Diary / Homework | E+D / E+D | E / E | E(S) / E(S) | — / — | — / — | — / — | MATCH |
| 11 | Remarks & PTM | E+D / E+D | E / E | E(S) / **E(All)** | — / — | — / — | — / — | **MISMATCH (PM-3)** |
| 12 | Birthdays | E / E | E / E | V / V | — / — | — / — | — / — | MATCH |
| 13 | Certificates (TC / Non-TC) | E (All) / E (All) | E (Non-TC) / E (Non-TC) | — / — | V / V | — / — | — / — | MATCH |
| 13b | ID Cards & Signatures | E / E | ID Cards only / ID Cards only | — / — | — / — | — / — | — / — | MATCH |
| 14 | Notices (`schoolNotices`) | E+D / E+D | E (via `fees`) / E (via `fees`) | — / — | E (via `fees`) / E | — / — | — / — | **MISMATCH (PM-4)** |
| 15 | Fees & Receipts & Policy | E / E | E (cap) / E (**20% fixed**) | — / — | E (cap) / E (**20% fixed**) | — / — | — / — | **MISMATCH (PM-1)** |
| 16 | Cash Book | E / E | E (cap) / E (cap) | — / — | E (cap) / E (cap) | — / — | — / — | MATCH |
| 17 | Salary | E+Lock / E+Lock | — / — | Own slip (opt) / Own slip | — / — | — / — | — / — | MATCH |
| 18 | Teachers & Setup | E+D / E+D | E / E+**D** | Own profile / Own profile | — / — | — / — | — / — | **MISMATCH (PM-8)** |
| 18b | Members, Invites, Roles | E+D / E+D | — / — | — / — | — / — | — / — | — / — | MATCH |
| 19 | Leave & Substitutions | E+D / E+D | E / E+**D** | Own leave / Own leave | — / — | — / — | — / — | **MISMATCH (PM-9)** |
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

## 3. Recommended Rules Alignment Fixes (Low AST Cost)

1. **PM-1 (`feeReceipts` dynamic concession cap):** Mirror `CashBook` helper `C6` (`firestore.rules:1477`) — read `feeStructures/{schoolId}_{session}.maxConcessionPercentWithoutAdminApproval` in `C1` (1 `get()` on receipt create only; ~180 B AST).
2. **PM-2 & PM-8 (`students`/`teachers` hard delete):** Tighten `students/{I}` and `teachers/{I}` `allow delete` to `a1(O, I)` (Owner-only) or `Q(O)` (actually **saves** AST bytes because `o0(...)` / `a6(...)` shrinks to `Q(O)`!). Remove legacy `SchoolViewModelStudentsAndMarks.kt:103` non-Owner `deleteStudent`.
3. **PM-3 (`studentRemarks` Teacher write scope):** Add `e0(e) &&` before `q(e, 'studentRemarks')` inside `r6` (`firestore.rules:337`) — +10 B AST, closes cross-class Teacher write leak immediately.
4. **PM-4 (`schoolNotices` module decoupling):** Allow `settings`/`classDiary`/`students`/`fees` view to read `schoolNotices` and `settings`/`fees`/`classDiary` (non-Teacher) edit to write `schoolNotices`, or introduce a dedicated `notices` permission key in a future schema bump.
5. **PM-5 / PM-6 / PM-7 (Teacher read scoping on `studentAttendance`, `marks`, `coScholastic`, `termInfo`):** Add `e0(c)` guards where appropriate — **caution:** check client queries in `StudentsAndMarksCloudRepository.kt` & `StudentAttendanceRepository.kt` FIRST, because Firestore `list` rules require the query's `where(...)` filters to match the rule predicate statically (cannot simply restrict `list` without matching `where` clauses on `className`/`section`).
6. **PM-9 (`teacherLeaves` & `documentTypes` delete):** Restrict `teacherLeaves` delete to `a1(O, I)` (Owner-only) so approved leaves cannot be silently erased by non-Owners; prefer `CANCELLED` status.
