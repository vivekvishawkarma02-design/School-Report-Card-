# Module Depth Audit — Group 2: Exams/Marks, Report Cards/Result Analysis, Timetable & Curriculum

> **Audit Scope:** Read-only code inspection of `com.example` (`com.vivek.schoolreportcard`).
> **Status Legend:** `Yes` = Production-depth implementation; `Partial` = Implemented with verified gaps; `No` = Missing; `N/A` = Not applicable.

---

## 6. Exams / Marks / Pending Marks

**Primary Code:** `MarksEntryScreen.kt`, `PendingMarksScreen.kt`, `ExamsScreen.kt`, `ExamsScheduleTab.kt`, `ExamsSeatingAndDutyTab.kt`, `ExamsStockTransportModels.kt`, `ExamsStockTransportRepository.kt`, `StudentsAndMarksCloudRepository.kt`, `MarksCsvImportEngine.kt`, `ExamsStockTransportPdfGenerator.kt`, `TeacherScopeWorkloadAttendanceEngine.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Partial** | Full CRUD for exam schedules, exam rooms, seating plans, invigilator duties (`ExamsStockTransportRepository.kt`) and 6 mark components (`T1_IA`, `T1_UT`, `T1_EXAM`, `T2_IA`, `T2_UT`, `T2_EXAM`) (`StudentsAndMarksCloudRepository.kt:617`). No soft-delete/undo on deleted exam schedules or marks; no exam-level mark lock (only global `openExamsForTeachers` toggle per school). |
| 2 | Search & filters | **Partial** | Class, section, subject, exam/term filters in `MarksEntryScreen.kt` & `PendingMarksScreen.kt`; multi-school pending marks view (`SchoolsCloudRepository.kt:104`). Missing student search bar inside Marks Entry list and missing filter for Absent (`AB`)/Medical/Below-33% rows. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | **Critical gap:** `StudentsAndMarksCloudRepository.kt:93` attaches an **unbounded eager listener** on `schools/{S}/marks` (ALL sessions × ALL students × ALL subjects × 6 components!). At 1,000 students × 8 subjects × 6 components = **48,000 mark docs** per session in one live listener! Plus `SchoolsCloudRepository.kt:104,116` repeats this across **every allowed school** in multi-school orgs! `markEditLogs` IS paginated (50 + `startAfter`). |
| 4 | Input validation | **Yes** | Validates numeric bounds (`0..maxMarks`), `AB`/`ML` markers, subject max marks from `ClassGroupEntity`, and exam date overlaps in `ExamsScreen.kt`. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Partial** | **Mismatch:** `firestore.rules:870,874` (`z0`/`z1`) allow `get`/`list` on `marks` via `b0(d,'marks','reports','sessionPromotion')` WITHOUT checking `e0(d)` (`role != 'TEACHER'`). Because Teacher preset grants `marks: edit` + `reports: view`, rules let Teachers read **ALL classes & subjects' marks** across the school even though UI restricts them to assigned subjects (`TeacherWorkloadAccessEvaluator`). Write scoping (`y7`, `openExamsForTeachers`) DOES match! |
| 6 | History / audit trail | **Yes** | Atomic `WriteBatch` writes `marks/{id}` + append-only `markEditLogs/{id}` recording `oldValue -> newValue`, editor UID/name, timestamp (`StudentsAndMarksCloudRepository.kt:617`, `firestore.rules:896-910`). |
| 7 | Reports & summaries | **Yes** | Pending marks completion tracker per class/subject/teacher (`PendingMarksScreen.kt`), exam date-sheet, room seating chart, invigilator duty roster (`ExamsScreen.kt`). Missing exam-wise attendance sheet / blank award-list PDF for teachers to write marks on paper before entry. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `ExamsStockTransportPdfGenerator.kt` prints date-sheet, admit cards, seating, and invigilator duty PDFs, **but does NOT load `noto_sans_devanagari.ttf`**. Supports Marks CSV import (`MarksCsvImportEngine.kt`), but no Marks CSV export per subject/class. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp reminder to teachers for pending marks (`PendingMarksScreen.kt`). No automated exam-schedule / admit-card broadcast to parents or invigilator duty reminders to teachers. |
| 10 | Parent-app visibility (`childSummaries`) | **Partial** | Publishes up to 5 published exam summaries (totals, %, grade, up to 12 subjects) + upcoming exam start dates in `calendar` (`PARENT_DATA_CONTRACT_V1.md:101,167`). Missing **full subject-wise date-sheet (date + time + syllabus per paper)** and **admit card / roll-no / room info** in `childSummaries`. |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Best-in-class offline support: `StudentsAndMarksCloudRepository.kt:617` writes offline-first `WriteBatch` + `OfflineSyncEngine` (`MarkConflictNotice`) detects concurrent mark edits across devices. |
| 12 | Bulk operations | **Partial** | Marks CSV Import (`MarksCsvImportDialogs.kt`) and Auto Seating generator (`ExamsSeatingAndDutyTab.kt`). Missing bulk "Mark Absent" or quick spreadsheet-style keyboard/numpad grid across multiple subjects for one student, and missing grace-marks batch tool. |
| 13 | Edge cases | **Partial** | Handles `openExamsForTeachers` lock, custom subjects per class group, `AB` handling. **Gaps:** Rigidly fixed to 6 CBSE-like buckets (`T1_IA`, `T1_UT`, `T1_EXAM`, `T2_IA`, `T2_UT`, `T2_EXAM`) — schools running 3 terms, monthly tests, or practical + theory split (e.g. Class 11–12 Science 70+30) cannot configure custom exam structures without workarounds; no supplementary/re-exam tracking. |
| 14 | Data integrity | **Partial** | Atomic mark + `markEditLogs` write; `SafeRenameAndDeleteViewModelExtensions.kt` guards subject/class renames. **Gap:** Changing a subject's `maxMarks` after marks are entered does not warn/flag existing marks exceeding the new max! |
| 15 | Test coverage & untested risks | **Yes** | `LogicAuditL1AAttendanceMarksTest.kt`, `ExamsStockTransportDomainAndAccessTest.kt`, `ExamsStockTransportPdfRobolectricTest.kt`, `OfflineSyncEngineTest.kt`, `WhatsAppAndBulkImportQ1aTest.kt`. Untested: 48,000+ mark docs listener cost & memory on 1,000-student school. |
| 16 | Performance & Firestore cost risks | **No** | **#1 Highest Firestore Read Risk in the App:** `schools/{S}/marks` is eagerly listened to WITHOUT session filter or pagination (`StudentsAndMarksCloudRepository.kt:93`), multiplied across all schools in `SchoolsCloudRepository.kt:116`. A 1,000-student school over 3 sessions = **~144,000 docs** in one unbounded listener! |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. Note legacy `OrgAccessEvaluator.canEditMarksFor` (`OrgAccessModels.kt:487`) is unused in production UI. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Configurable exam types (3-term / monthly / theory+practical split for Class 11–12); (b) Blank Award List / Marksheet-Entry Sheet PDF for offline exam room grading; (c) Per-exam "Publish & Lock" workflow (distinct from teacher open/close); (d) Moderation / Grace marks & Re-exam / Compartment exam tracking; (e) Hall ticket / Admit card fee-clearance gate option. |

---

## 7. Marksheet / Report Card / Result Analysis / Co-Scholastic

**Primary Code:** `ReportCardScreen.kt`, `ReportsScreen.kt`, `ReportCardBatchPdfActions.kt`, `MarksheetRegisterScreen.kt`, `ResultAnalysisScreen.kt`, `CoScholasticScreen.kt`, `ReportCalculations.kt`, `ResultAnalysisEngine.kt`, `MarksheetRegisterEngine.kt`, `PdfReportGenerator.kt`, `MarksheetRegisterPdfGenerator.kt`, `ResultAnalysisPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Partial** | Full edit for co-scholastic grades, term attendance/remarks/promotedTo (`CoScholasticScreen.kt`), and Owner-only Marksheet Register issuance/numbering (`MarksheetRegisterScreen.kt`). No ability to customize grading scale (A1–E) or co-scholastic areas per class group; no report card template builder. |
| 2 | Search & filters | **Yes** | Filter by class, section, exam type (UT1, Half-Yearly, UT2, Annual), student search (`ReportsScreen.kt`), topper/weak-subject filters (`ResultAnalysisScreen.kt`), register search (`MarksheetRegisterScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `marksheetRegisters` paginated (50 + `startAfter`, `CollectionQueryLimits.kt`). `coScholastic` and `termInfo` are lazy-loaded (`ModuleDemandRegistry.kt`) but **unbounded** across all sessions when opened. Result Analysis sorts by rank/percentage/name. |
| 4 | Input validation | **Yes** | Pre-batch readiness check (`checkReportCardsReadyBeforeBatch`, `ReportCalculations.kt`), 33% per-subject pass rule, grade validation, working-days >= days-present validation (`firestore.rules:939`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Partial** | **Mismatch:** `firestore.rules:919,945` allow `coScholastic` & `termInfo` `get`/`list` for any active member with `reports: view` or `coScholastic: edit` (which Teacher preset has), exposing all classes' co-scholastic/remarks rather than only class-teacher sections. Writes (`r1`/`v4`) ARE properly scoped to class-teacher sections, and `marksheetRegisters` is strictly Owner-only. |
| 6 | History / audit trail | **Partial** | `marksheetRegisters` stores immutable issuance snapshots + `auditLog` (`targetType = 'marksheetRegister'`). `coScholastic` & `termInfo` track `updatedByUid` only (no edit log history of remark/grade changes). |
| 7 | Reports & summaries | **Yes** | Rich Result Analysis: class/section pass %, toppers, subject-wise averages, weak students (<33% / <50%), grade distribution, subject comparison (`ResultAnalysisEngine.kt`, `ResultAnalysisScreen.kt`), and official Marksheet Register (`MarksheetRegisterScreen.kt`). Missing term-over-term student progress trend (UT1 → HY → UT2 → Annual delta). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `PdfReportGenerator.kt` **DOES load `noto_sans_devanagari.ttf`** (one of only 2 generators that do!) and supports school logo, signatures, seal, photo, rank toggle, and batch class PDF. **Gap:** `MarksheetRegisterPdfGenerator.kt` and `ResultAnalysisPdfGenerator.kt` do **NOT** load `noto_sans_devanagari.ttf`. Missing Excel/CSV tabulation register (broadsheet) export for board submission. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp share of individual PDF report cards (`ReportCardScreen.kt`). No bulk "send report card summary / publish alert" to parents. |
| 10 | Parent-app visibility (`childSummaries`) | **Partial** | Publishes exam summary + subject marks (`results[]`, up to 5 exams × 12 subjects). **Missing:** Co-scholastic grades, class teacher remarks, promoted-to status, class rank/highest-in-class, and downloadable official report card view/PDF link. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Report PDFs generate 100% offline from cached data; co-scholastic writes queue offline without conflict alerts in `OfflineSyncEngine`. |
| 12 | Bulk operations | **Yes** | Batch class PDF generation (`ReportCardBatchPdfActions.kt`) + batch Marksheet Register issuance (`MarksheetRegisterScreen.kt`). Missing bulk remarks/promoted-to fill for a whole class. |
| 13 | Edge cases | **Partial** | Handles `showPhotoAndAdmOnAnnual`, `showClassRank`, `printClassTeacherNameOnReports`, signature & seal placement (`SignaturesAndSealTest.kt`), tie-ranking. **Gaps:** No "Withhold Result for Fee Defaulters" toggle; fixed 33% pass rule cannot be overridden per class (e.g., 40% for senior secondary or non-detention for Nursery–Class 2). |
| 14 | Data integrity | **Yes** | Single source of truth `ReportCalculations.calculateStudentPerformance` reused across Report Card, Result Analysis, Marksheet Register, and Session Promotion. **Minor gap:** Marksheet Register snapshot is immutable once issued, but editing marks afterward does not visually flag "Marksheet out of sync with edited marks" in UI. |
| 15 | Test coverage & untested risks | **Yes** | `ReportCalculationsTest.kt`, `ResultAnalysisTest.kt`, `TaskR2MarksheetRegisterTest.kt`, `FixP1SealPdfTest.kt`, `SignaturesAndSealTest.kt`, `DeletionAndReadinessTest.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | Batch generating 60+ high-res photo report cards in one PDF on low-RAM phones can pressure heap; `coScholastic` & `termInfo` lack session filtering in queries. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Tabulation Register / Class Broadsheet PDF & CSV (all students × all subjects matrix on A3/A4 landscape — mandatory in Indian schools); (b) Configurable grading scales & pass % per class group (CBSE / State Board / ICSE / Pre-primary descriptive); (c) Result-withhold toggle for unpaid fee defaulters; (d) QR verification code on Marksheet PDF; (e) Term-to-term progress comparison graph. |

---

## 8. Timetable / Period Structure / Free Periods

**Primary Code:** `TimetableScreen.kt`, `TimetableGridAndEditDialogs.kt`, `TimetableAutoGenerateDialog.kt`, `TimetableEngine.kt`, `TimetableAutoGenerateEngine.kt`, `TimetableRepository.kt`, `TimetableViewModelExtensions.kt`, `TimetablePdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for period structures (slots + breaks), class/teacher timetable cells, subject rules, auto-generation, and **Undo snapshots** (`timetableUndoSnapshots`, `TimetableRepository.kt`). |
| 2 | Search & filters | **Yes** | Switch by Class-Section view, Teacher view, Free-Teachers-by-Day/Period lookup, and Clash detector (`TimetableScreen.kt`, `TimetableEngine.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `timetableCells` listener (`TimetableRepository.kt:124`) is **unbounded across ALL sessions** (no session filter), though per-session volume is modest (~200–600 cells/school). |
| 4 | Input validation | **Yes** | Real-time teacher double-booking clash detection, max periods/day & max consecutive periods validation, weekly-off respect (`TimetableEngine.kt`, `TimetableAutoGenerateEngine.kt`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | `timetable` view/edit matches `firestore.rules:1019,1235,1260` (`ROLE_PERMISSION_MATRIX.md:40`). Teachers see own timetable read-only. |
| 6 | History / audit trail | **Yes** | `timetableUndoSnapshots` + `auditLog` (`targetType = 'timetable'/'timetableUndo'/'periodStructure'`). |
| 7 | Reports & summaries | **Yes** | Class timetable, Teacher timetable, Free-period matrix, Clash summary, and Workload report (`WorkloadReportScreen.kt`). Missing Master Timetable (all classes × all periods wall-chart view). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `TimetablePdfGenerator.kt` prints A4 class & teacher timetables, **but does NOT load `noto_sans_devanagari.ttf`**. No CSV/Excel export or Master Wall-Chart PDF. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp share of timetable PDF. No push notification to teachers when their timetable changes. |
| 10 | Parent-app visibility (`childSummaries`) | **Yes** | M17 added weekly class+section `timetable` block to `childSummaries` (day 1–7, up to 10 periods, times & breaks, zero teacher PII, `PARENT_DATA_CONTRACT_V1.md:166`). |
| 11 | Offline behaviour & sync conflict handling | **Yes** | `OfflineSyncEngine` (`LocalPendingTimetableEdit`) tracks pending offline timetable edits with conflict awareness. |
| 12 | Bulk operations | **Yes** | Auto-generate timetable (`TimetableAutoGenerateEngine.kt`), copy day/class schedule, and one-tap Undo rollback. |
| 13 | Edge cases | **Partial** | Handles break/lunch rows, teacher weekly-off days, multi-school teacher limits, and session copy (`SessionCopyOptions`). **Gaps:** No double-period / lab-block scheduling, no shared room/lab resource clash detection (e.g., Computer Lab / Science Lab booked by two classes), no summer vs winter timing presets. |
| 14 | Data integrity | **Yes** | Safe rename of classes/subjects updates references (`SafeRenameAndDeleteViewModelExtensions.kt`); clash checks enforce consistency. |
| 15 | Test coverage & untested risks | **Yes** | `TimetableEngineTest.kt`, `TimetableAutoGenerateEngineTest.kt`, `TimetablePdfRobolectricTest.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | `timetableCells` is eagerly observed across all sessions (`TimetableRepository.kt:124`) — should filter by active session. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Master Wall-Chart Timetable PDF (all classes side-by-side for Principal's office); (b) Room / Lab allocation & room-clash detection; (c) Double/consecutive period locking (for Labs/Games/Art); (d) Summer/Winter bell-timing presets & split-elective (e.g., Hindi vs Sanskrit) parallel periods. |

---

## 9. Curriculum Tracker

**Primary Code:** `CurriculumScreen.kt`, `CurriculumPlanEditorDialog.kt`, `CurriculumPaceDashboardTab.kt`, `CurriculumModels.kt`, `CurriculumProgressEngine.kt`, `CurriculumRepository.kt`, `CurriculumViewModelExtensions.kt`, `CurriculumPdfExporter.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for syllabus plans (`curriculumPlans`), reusable templates (`curriculumTemplates`), pace thresholds (`curriculumSettings`), chapter status updates (`NOT_STARTED`, `IN_PROGRESS`, `COMPLETED`) (`CurriculumRepository.kt`). Hard delete only (no undo/archive). |
| 2 | Search & filters | **Yes** | Filter by class, subject, pace status (On Track / Slightly Behind / Behind), and session (`CurriculumScreen.kt`, `CurriculumPaceDashboardTab.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Yes** | **Zero background listeners!** Uses on-demand one-shot `get()` (`CurriculumRepository.kt`) and doc-by-doc teacher fetches (`fetchPlansForTeacher`). Bounded by `(classes × subjects)` (~60–150 docs/school/session). |
| 4 | Input validation | **Yes** | Validates chapter count `<= 60`, valid planned start/end dates, threshold ordering `behindPct > slightlyBehindPct` (`firestore.rules:2538-2567`), CSV import validation. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Tightly matched (`ROLE_PERMISSION_MATRIX.md:79`, `firestore.rules:2535-2573`): Managers create/edit/delete; Teachers `get` ONLY assigned `(school, class, subject)` plans and `update` ONLY `progressByChapterId`. |
| 6 | History / audit trail | **Partial** | Stores `completedByUid` / `completedDate` per chapter + org `auditLog` (`targetType = 'curriculumPlan'`). No chapter-level edit timeline if completion dates are revised. |
| 7 | Reports & summaries | **Yes** | School-wide pace dashboard (`CurriculumPaceDashboardTab.kt`) with progress rings per subject/class and behind-schedule alerts (`CurriculumProgressEngine.kt`). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `CurriculumPdfExporter.kt` exports class/subject syllabus progress PDF, **but does NOT load `noto_sans_devanagari.ttf`**. Supports CSV import of chapters, no CSV export of progress report. |
| 9 | Notifications / messages | **No** | No automated reminder to teachers when a chapter passes its `plannedEndDate` without completion. |
| 10 | Parent-app visibility (`childSummaries`) | **Yes** | M9 added class-level `curriculum[]` block (up to 12 subjects: completed/total/% + next chapter, zero teacher PII, `PARENT_DATA_CONTRACT_V1.md:116`). |
| 11 | Offline behaviour & sync conflict handling | **Partial** | One-shot fetches work from Firestore cache when previously loaded; concurrent edits to `progressByChapterId` overwrite the full map without merge/conflict warning in `OfflineSyncEngine`. |
| 12 | Bulk operations | **Yes** | CSV chapter import + reusable `curriculumTemplates` apply-to-class flow (`CurriculumScreen.kt`). Missing "Copy all syllabus plans from previous session" during Session Promotion! |
| 13 | Edge cases | **Partial** | Scoped by `(schoolId, session, className, subjectName)` (so multiple sections of Class 5 share one class plan — **gap:** cannot track Section A vs Section B teaching pace independently when taught by different teachers!). Not included in `SessionCopyOptions` (`SessionPromotionImportBackupEngine.kt:85`). |
| 14 | Data integrity | **Yes** | Single source of truth `CurriculumProgressEngine.evaluatePlan` shared with `ChildSummaryEngine`; `firestore.rules:2547` locks `className`/`subjectName`/`session` on update. |
| 15 | Test coverage & untested risks | **Yes** | `CurriculumEngineTest.kt`, `CurriculumUiRobolectricTest.kt`, `ChildSummaryM9Test.kt`. |
| 16 | Performance & Firestore cost risks | **Yes** | Zero persistent listeners; low on-demand one-shot reads (`ReadMeter`). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Section-wise pace tracking (Class 5A vs 5B taught by different teachers); (b) Lesson-plan / teaching-aid / exam-syllabus tagging (which chapters belong to UT1 vs Half-Yearly vs Annual); (c) Automatic copy of curriculum plans during Session Promotion; (d) Link between daily Class Diary entries and syllabus chapter progress. |
