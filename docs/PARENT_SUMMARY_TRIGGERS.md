# Parent Summary Publish Triggers (M8 Audit & Wiring)

Every school-side mutation that affects `organisations/{orgId}/childSummaries/{childKey}` is audited below.

## Publishing Rules & Safeguards
- **Single pipeline**: All automatic republishes flow through `ChildSummaryPublisher.enqueueIfPermitted(...)` (or `publishImmediate(...)` / `markChildSummaryLeft(...)` for link-code bootstrap and student leaving).
- **Debounced & batched**: Enqueued summaries coalesce per `childKey` for `1,500 ms` (`DEBOUNCE_MS = 1_500L`) and commit in Firestore `WriteBatch` chunks (`MAX_BATCH_SIZE = 400`). No per-keystroke writes occur; every trigger runs only inside `.onSuccess` after a persisted school save/delete.
- **Hash deduplication**: `ChildSummaryEngine.computeStableContentHash` excludes `updatedAtMs`, `publishedAtMs`, `summaryHash`, `guardianUids`, and `lastLinkCode`. When the content hash matches `lastWrittenHashByChildKey`, the publisher skips the Firestore write (`UNCHANGED`).
- **Immediate post-write snapshot**: After a Firestore save/delete succeeds, callers pass a patched in-memory `stateOverride` (`SchoolUiState.copy(...)`) so the summary immediately reflects the newly saved or deleted record without racing the Firestore snapshot listener.
- **Guardian-gating & scope policy**: Active children in scope are published (matching pre-M8 behaviour so summaries are ready before/during link-code creation, because `childLinkStates` is loaded on-demand per student profile). `guardianUids` and `lastLinkCode` are always preserved via `SetOptions.mergeFields(...)` (never overwritten by school sync). Expired `LEFT` students (`> 30` days past `leftDate`) are skipped via `ChildSummaryEngine.shouldPublishSummary`.
- **RBAC parity**: `ParentBridgeAccessPolicy.canTriggerPublish` mirrors Firestore rule `n5` (Owner / Admin / School Admin / Class Teacher for their assigned section for attendance/marks/diary; Owner / Admin / School Admin for fees/notices/transport/calendar/exams/leaving).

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
| **Manual bulk sync** | `startManualParentDataSync` | `ui/ParentBridgeViewModelExtensions.kt` | Wired | **Wired + diagnostics** | `MANUAL_SYNC` — active school students |
