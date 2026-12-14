# Parent Summary Publish Triggers (M8 + M9 Audit & Wiring)

Every school-side mutation that affects `organisations/{orgId}/childSummaries/{childKey}` is audited below.

## Publishing Rules & Safeguards
- **M10 Bus Summaries (Driver App)**: Transport/student changes that also update `busSummaries/{busKey}` are documented separately in `docs/BUS_SUMMARY_TRIGGERS.md`; `childSummaries` content/contract stays completely unchanged.
- **Single pipeline**: All automatic republishes flow through `ChildSummaryPublisher.enqueueIfPermitted(...)` (or `publishImmediate(...)` / `markChildSummaryLeft(...)` for link-code bootstrap and student leaving).
- **Debounced & batched**: Enqueued summaries coalesce per `childKey` for `1,500 ms` (`DEBOUNCE_MS = 1_500L`) and commit in Firestore `WriteBatch` chunks (`MAX_BATCH_SIZE = 400`). No per-keystroke writes occur; every trigger runs only inside `.onSuccess` after a persisted school save/delete.
- **Hash deduplication**: `ChildSummaryEngine.computeStableContentHash` excludes `updatedAtMs`, `publishedAtMs`, `summaryHash`, `guardianUids`, and `lastLinkCode`. When the content hash matches `lastWrittenHashByChildKey`, the publisher skips the Firestore write (`UNCHANGED`).
- **Immediate post-write snapshot**: After a Firestore save/delete succeeds, callers pass a patched in-memory `stateOverride` (`SchoolUiState.copy(...)`) so the summary immediately reflects the newly saved or deleted record without racing the Firestore snapshot listener.
- **Guardian-gating & scope policy**: Active children in scope are published (matching pre-M8 behaviour so summaries are ready before/during link-code creation, because `childLinkStates` is loaded on-demand per student profile). `guardianUids` and `lastLinkCode` are always preserved via `SetOptions.mergeFields(...)` (never overwritten by school sync). Removed optional blocks (`nextEvent`, `transport`, `curriculum`, `library`) are explicitly cleared via `FieldValue.delete()`. Expired `LEFT` students (`> 30` days past `leftDate`) are skipped via `ChildSummaryEngine.shouldPublishSummary`.
- **RBAC parity**: `ParentBridgeAccessPolicy.canWriteChildSummary` mirrors Firestore rule `x6` (Owner, or active school-scoped member with `edit` on `students`/`studentRegister`/`fees`/`attendance`/`marks`/`classDiary`/`settings`, OR non-Teacher with `edit` on `stock` [Librarian] / `exams` / `timetable` / `teachers` [Academic Manager]). Teachers can publish curriculum chapter updates because Teachers already hold `marks`/`attendance`/`classDiary: edit` (or Owner/Academic Manager holds `teachers`/`timetable`/`settings: edit`).

---

## Trigger Audit Table (Before M8 vs After M8)

| Category | Mutation / Entry Point | File | Before M8 | After M8 | Trigger & Scope |
|---|---|---|---|---|---|
| **Attendance** | `saveDailyStudentAttendance` | `ui/SchoolViewModelAttendanceAndWorkload.kt` | Wired | **Wired + stateOverride** | `ATTENDANCE` — class-section |
| **Fees: Receipt issue** | `issueFeeReceipt` | `ui/FeesAndRegisterViewModelExtensions.kt` | Wired | **Wired + stateOverride** | `FEES` — single student |
| **Fees: Stock + receipt** | `issueStockWithReceipt` | `ui/StockCatalogViewModelExtensions.kt` | Wired | **Wired** | `FEES` — single student |
| **Fees: Receipt cancel/reversal** | `cancelFeeReceipt` | `ui/FeesAndRegisterViewModelExtensions.kt` | Wired | **Wired + stateOverride** | `FEES` — single student |
| **Fees: Structure save** | `saveFeeStructure` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `FEES` — active school students |
| **Fees: Student override save** | `saveStudentFeeOverride` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `FEES` — single student |
| **Fees: Student override delete** | `deleteStudentFeeOverride` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `FEES` — single student |
| **Fees: Fee policy / installments / late fee / policyNote** | `saveFeePolicy` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `FEES` — active school students |
| **Fees: Concession & installment plan assignment** | `saveStudentPolicyAssignments` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `FEES` — single student |
| **Fees: Sibling discount group link** | `linkStudentsAsSiblings` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired (batched) + stateOverride** | `FEES` — linked siblings |
| **Marks: Single save** | `saveMark` | `ui/SchoolViewModelStudentsAndMarks.kt` | Wired | **Wired + stateOverride** | `RESULTS` — single student |
| **Marks: Undo last edit** | `undoLastMarkEdit` | `ui/SchoolViewModelStudentsAndMarks.kt` | **MISSING** | **Wired + stateOverride** | `RESULTS` — single student |
| **Marks: Bulk CSV import** | `confirmMarksCsvImport` | `ui/SchoolViewModelStudentsAndMarks.kt` | **MISSING** | **Wired (batched) + stateOverride** | `RESULTS` — distinct imported students |
| **Notices: Publish / save** | `saveSchoolNotice` | `ui/FeesAndRegisterViewModelExtensions.kt` | Wired | **Wired + stateOverride** | `NOTICE` — active school students |
| **Notices: Delete** | `deleteSchoolNotice` | `ui/FeesAndRegisterViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `NOTICE` — active school students |
| **Diary / Homework: Save / edit** | `saveClassDiaryEntry` | `ui/DiaryAndBirthdayViewModelExtensions.kt` | Wired | **Wired + stateOverride** | `DIARY` — class-section |
| **Diary / Homework: Delete** | `deleteClassDiaryEntry` | `ui/DiaryAndBirthdayViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `DIARY` — class-section |
| **Student profile edit (name/class/section/roll/photo/sibling unlink)** | `saveStudent` (also called by `changeStudentClassAndSection`, `unlinkStudentFromSiblings`) | `ui/SchoolViewModelStudentsAndMarks.kt` | Wired | **Wired** | `STUDENT_PROFILE` — single student |
| **Student photo consent toggle (M6 DPDP)** | `saveStudentConsentRecord` | `ui/PrivacyDpdpViewModelExtensions.kt` | Wired | **Wired** | `STUDENT_PROFILE` — single student (`forceWrite = true`) |
| **Transport: Route create / edit** | `saveTransportRouteRecord` | `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired (batched) + stateOverride** | `TRANSPORT` — students assigned to route |
| **Transport: Route active toggle** | `toggleTransportRouteActive` | `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired (batched) + stateOverride** | `TRANSPORT` — students assigned to route |
| **Transport: Assign student** | `assignStudentToTransportRoute` | `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `TRANSPORT` — single student |
| **Transport: Remove student** | `removeStudentFromTransportRoute` | `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `TRANSPORT` — single student |
| **Transport: Fee override / reset** | `overrideStudentTransportFee`, `resetStudentTransportFeeToRoute` | `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `TRANSPORT` — single student |
| **Transport: Bulk assign / move / trip type / months / remove / migrate / route fee apply** | `moveAllStudentsFromRoute`, `bulkAssignOrMoveTransportStudents`, `bulkChangeStudentTripType`, `bulkSetStudentTransportMonths`, `bulkRemoveStudentsFromTransport`, `applyLegacyTransportMigration`, `applyRouteFeeUpdateToStudents` | `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired (batched) + stateOverride** | `TRANSPORT` — affected students |
| **Calendar & Exams (`nextEvent`)** | `saveSchoolCalendar` (`addWorkingDayException`), `createOrUpdateExamSchedule`, `addOrUpdateExamPaperEntry`, `removeExamPaperEntry`, `deleteExamScheduleRecord` | `ui/SchoolViewModelAttendanceAndWorkload.kt`, `ui/ExamsStockTransportViewModelExtensions.kt` | **MISSING** | **Wired + stateOverride** | `CALENDAR_EXAM` — active school students |
| **Link-code create / bootstrap** | `generateParentLinkCodeForStudent`, `bootstrapSingleStudentSummaryNow` | `ui/ParentBridgeViewModelExtensions.kt` | Wired | **Wired + diagnostics** | `GUARDIAN_LINK` / `MANUAL_SYNC` — single student (immediate) |
| **Link-code redeem** | Parent App atomic 2-doc batch (`s8()` + `F3()`) | Parent App + `firestore.rules` | Wired | **Wired (preserved on merge)** | Updates `guardianUids`, `lastLinkCode`, `updatedAtMs` |
| **Guardian unlink** | `removeLinkedGuardian` | `ui/ParentBridgeViewModelExtensions.kt` | Wired | **Wired + diagnostics** | `GUARDIAN_LINK` (`UNLINKED`) — single student |
| **Student leaving (M7)** | `executeAtomicStudentLeave` (`FirestoreChildSummaryDeactivator`) | `ui/SchoolViewModel.kt`, `data/cloud/ParentLinkRepository.kt` | Wired | **Wired + diagnostics** | `STUDENT_LEFT_OR_REJOIN` (`LEFT`) — single student |
| **Student TC cancel / Re-admit (M7)** | `cancelTcAndRestoreStudent`, `readmitLeftStudent` | `ui/StudentLeavingViewModelExtensions.kt` | Wired | **Wired** | `STUDENT_LEFT_OR_REJOIN` (`forceWrite = true`) — single student |
| **Student archive / restore** | `archiveStudent`, `restoreStudent` | `ui/SafeRenameAndDeleteViewModelExtensions.kt` | **MISSING** | **Wired** | `STUDENT_LEFT_OR_REJOIN` — revokes codes & marks `LEFT` on archive; republishes `ACTIVE` on restore |
| **Curriculum: Plan save / edit / copy / template apply / delete (M9)** | `saveCurriculumPlan`, `copyCurriculumPlan`, `applyCurriculumTemplate`, `deleteCurriculumPlan` | `ui/CurriculumViewModelExtensions.kt` | **MISSING (pre-M9)** | **Wired (batched) + stateOverride** | `CURRICULUM` — active students in target class (all sections of that class) |
| **Curriculum: Bulk CSV import (M9)** | `importCurriculumCsv` | `ui/CurriculumViewModelExtensions.kt` | **MISSING (pre-M9)** | **Wired (batched) + stateOverride** | `CURRICULUM` — distinct affected classes only (1 coalesced batch per class) |
| **Curriculum: Chapter status update (M9)** | `updateChapterStatus` | `ui/CurriculumViewModelExtensions.kt` | **MISSING (pre-M9)** | **Wired (batched) + stateOverride** | `CURRICULUM` — active students in plan's class (1,500 ms debounce coalesces rapid taps) |
| **Library: Issue / Renew / Return book (M9)** | `issueLibraryBook`, `renewLibraryBook`, `returnLibraryBook` | `ui/LibraryViewModelExtensions.kt` | **MISSING (pre-M9)** | **Wired + stateOverride** | `LIBRARY` — single student only (`0` writes for staff loans) |
| **Library: Fine collect / waive (M9)** | `collectLibraryFine`, `waiveLibraryFine` | `ui/LibraryViewModelExtensions.kt` | **MISSING (pre-M9)** | **Wired + stateOverride** | `LIBRARY` — single student only (`0` writes for staff loans) |
| **Library: Book catalog title edit (M9)** | `saveLibraryBook` | `ui/LibraryViewModelExtensions.kt` | **MISSING (pre-M9)** | **Wired (batched) + stateOverride** | `LIBRARY` — only students with an open `ISSUED` loan for that book (`0` writes when book not held by students) |
| **Timetable: Cell save / clear / copy / auto-generate / undo (M17)** | `saveTimetableCell`, `clearTimetableCell`, `copyTimetableCellToDays`, `applyAutoGenerateResult`, `undoAutoGenerate` *(substitutions explicitly excluded)* | `ui/SchoolViewModelTimetableAndLeaves.kt` | **NEW (M17)** | **Wired (batched) + stateOverride** | `TIMETABLE` — active students in affected class+section(s) |
| **Timetable: Period structure save (M17)** | `savePeriodStructure` | `ui/SchoolViewModelMembersAndOrg.kt` | **NEW (M17)** | **Wired (batched) + stateOverride** | `TIMETABLE` — active students in school |
| **Calendar / Exams / PTM (M17 60s debounce)** | `saveSchoolCalendar`, `createOrUpdateExamSchedule`, `addOrUpdateExamPaperEntry`, `removeExamPaperEntry`, `deleteExamScheduleRecord`, `saveParentMeeting` | `ui/SchoolViewModelAttendanceAndWorkload.kt`, `ui/ExamsStockTransportViewModelExtensions.kt`, `ui/RemarksPtmGateViewModelExtensions.kt` | Immediate (M8) / Missing PTM | **60s-debounced (`enqueueSchoolCalendarRepublish`)** | `CALENDAR_EXAM` — active school students in `<= 400`-op batches (hash-deduped) |
| **Daily IST Calendar Rollover (M17)** | `maybeRunDailyCalendarRefreshOnAppOpen` (on `schoolCalendars` snapshot load) | `ui/SchoolViewModelObservers.kt`, `ui/ParentBridgeViewModelExtensions.kt` | **NEW (M17)** | **Wired (max 1x / IST day / school)** | `CALENDAR_EXAM` — rolls off yesterday's expired calendar items (`tryAcquireDailyCalendarRefresh`); hash-dedup skips children whose calendar didn't change |
| **Manual bulk sync** | `startManualParentDataSync` | `ui/ParentBridgeViewModelExtensions.kt` | Wired | **Wired + diagnostics** | `MANUAL_SYNC` — active school students (now includes `curriculum`, `library`, `timetable`, `calendar`, additive `transport`, 60-entry `diary`) |

---

## Expected Extra Writes / Day (1,000-Student School — M9 + M17 Cost Budget)

Assuming a typical 1,000-student Indian school (~25 classes × ~40 active students per class, no Cloud Functions):

| Trigger Group | Typical Daily Volume | Students Touched per Action | Expected Extra `childSummaries` Writes / Day | Safeguards |
|---|---|---|---:|---|
| **Curriculum chapter updates** (`updateChapterStatus`) | ~2–5 chapter status changes/day across school | ~40 active students in that class | **~80–200** | `1,500 ms` debounce coalesces rapid multi-chapter taps in one class into 1 write per child; `summaryHash` skips unchanged saves; `WriteBatch` chunks `<= 400` |
| **Curriculum plan setup / CSV import** (`save`/`copy`/`apply`/`import`/`delete`) | Rare (start of session/term; `~0/day` steady state) | Affected class(es) only | **~0** (steady state) | Batched per distinct affected class |
| **Library student loan ops** (`issue`, `renew`, `return`, `collectFine`, `waiveFine`) | ~30–80 student circulation events/day | **1 student** per op (`0` for staff loans) | **~30–80** | Single-student targeted publish; staff loans never touch `childSummaries`; hash-deduped |
| **Library catalog title edit** (`saveLibraryBook`) | Occasional (`~0–2/day`) | Only students currently holding an `ISSUED` copy (`0–5` students) | **~0–5** | Skips if no active student holds the book or title unchanged |
| **Timetable edits (M17)** | Rare after term setup (~0–1 edit/week); **substitutions never trigger** | Affected class+section (~40 students) | **~0–10** (steady state) | `1,500 ms` debounce + hash dedup; zero substitution noise |
| **Calendar / Exam / PTM edits (M17)** | Occasional (~1–2/month) | Active school students | **~0–50** (amortized) | **60-second debounce** (`DEFAULT_CALENDAR_DEBOUNCE_MS = 60_000L`) coalesces multi-holiday edits into 1 chunked (`<= 400`) republish; hash dedup skips unchanged |
| **Daily IST calendar refresh (M17)** | Max 1x/IST day/school on app open | Only children whose upcoming 20-item `calendar` actually rolled over | **~0** on normal days (only writes the morning after a calendar item passes) | `tryAcquireDailyCalendarRefresh` + SHA-256 `summaryHash` skips unchanged summaries |
| **Total M9 + M17 Overhead** | — | — | **~110–345 writes/day** | **0 extra reads** on Parent App (lives inside existing 1-doc `childSummaries/{childKey}`), **0 Cloud Functions** |
