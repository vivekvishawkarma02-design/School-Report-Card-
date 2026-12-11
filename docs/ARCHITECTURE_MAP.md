# Architecture Map, Firestore Listener Audit & Naming Plan

> **Generated in TASK A1-1 and updated in TASK A1-2** (pure restructure & documentation baseline — zero behaviour, data model, Firestore rules, calculation, PDF, or UI change).
> Codebase snapshot after Task A1-2: **220 Kotlin files** in `app/src/main/java/com/example/` (plus **58 test Kotlin files** in `app/src/test/java/com/example/`, **278 files total**), **47 navigation routes** (`AppRoutes` / `AppNavigationRegistry`), **15 cloud repositories**, **74 Firestore collections**, **0 files > 2,000 lines** (largest main file: `domain/AutoGenLeaveAndSubEngine.kt` at 1,976 lines), and **0 `PhaseN...` / `PhaseS1...` files or type declarations** in `app/src`.

---

## Executive Summary — Top 5 Architectural Findings & Restructure Status

1. **Severe Duplicate Realtime Firestore Listeners (Read Amplification — Scheduled for A2):** Every app open for an Owner attaches **~80–100 simultaneous `.snapshots()` listeners** across 15 repositories. **14 collections are listened to 2×–5× concurrently** in separate repositories (`teachers` 5×, `feeReceipts` 4×, `feeStructures` 3×, `studentFeeOverrides` 3×, `teacherLeaves` 3×, `cashBookEntries` 2×, `cashBookAuditLogs` 2×, `teacherAttendance` 2×, `schoolCalendars` 2×, `members` 2×, `students`/`marks` duplicated via `observeMultiSchoolPendingBundles`). For a medium 500-student school, this drives an estimated **4,500–9,000+ document reads per cold app open** (before local cache hits), whereas sharing single listeners and moving rare/historical collections to on-demand queries would cut reads by **~70–85%**.
2. **God ViewModel (`SchoolViewModel.kt`, 8,198 lines) & God Shell (`SchoolReportCardApp.kt`, 2,186 lines) — RESOLVED in A1-1:** `SchoolViewModel.kt` was split into 12 focused files (`SchoolUiState.kt`, `SchoolViewModel.kt`, `SchoolViewModelObservers.kt`, `SchoolViewModelSchoolsAndClasses.kt`, `SchoolViewModelStudentsAndMarks.kt`, `SchoolViewModelMembersAndOrg.kt`, `SchoolViewModelReportsAndBackup.kt`, `SchoolViewModelTimetableAndLeaves.kt`, `SchoolViewModelTeachersAndWorkload.kt`, `SchoolViewModelAttendance.kt`, `SchoolViewModelAdsAndBilling.kt`, `SchoolViewModelHelpers.kt`), and `SchoolReportCardApp.kt` was split into 4 focused files (`SchoolReportCardApp.kt`, `WorkspaceShellScaffold.kt`, `WorkspaceNavHost.kt`, `WorkspaceDialogsHost.kt`).
3. **14 Additional Oversized Feature Files (>2,000 lines each) — RESOLVED in A1-2:** All 14 remaining non-test Kotlin files exceeding 2,000 lines were split by topic so that every file in `app/src/main/java` is now **<= 2,000 lines** (enforced by `ArchitectureSafetyNetsTest.noMainKotlinFileExceeds2000Lines`).
4. **Chronological `PhaseN...` / `PhaseS1...` Filenames & Symbols — RESOLVED in A1-2:** All 87 `PhaseN...` / `PhaseS1...` files in `app/src/main` and all 35 `PhaseN...` / `PhaseS1...` test files in `app/src/test`, along with all `PhaseN...` / `PhaseS1...` classes, objects, interfaces, enums, composables, functions, and typealiases, have been renamed to descriptive domain/topic names (enforced by `ArchitectureSafetyNetsTest.noPhaseNumberedKotlinFilesOrTypesInAppSrc`).
5. **Eager Global Subscriptions Regardless of Active Screen (Scheduled for A2):** `SchoolViewModel.startObservers()` opens listeners for all permitted modules (Salary, Stock, Transport, Exams, Diary, Remarks/PTM, Gate/Visitors, Backup Logs, Promotion Records, Audit Log) immediately upon entering the workspace, even when the user only visits the Home dashboard or Marks Entry.

---

## Part A — Complete Screen / Route Map (`AppNavigationRegistry` & `AppRoutes`)

All **47 routes** defined in `AppRoutes` and registered in `AppNavigationRegistry` (plus pre-workspace auth/onboarding gates).

### Pre-Workspace Gates (Outside `NavHost`)
| Gate / Screen | Screen File | ViewModel / Controller | Repository | Firestore Collections (Read / Write) | Permission Guard |
|---|---|---|---|---|---|
| Crash Report / Firebase Guard | `AuthSignInScreen.kt` | Local crash pref / `FirebaseApp` | None | None | Always (startup guard) |
| Sign In / Email Verification | `AuthSignInScreen.kt` | `OrgSessionViewModel` | `OrgCloudRepository` (`OrgAuthAndMembershipRepository.kt`) | R: `users/{uid}` (RT) / W: `users/{uid}` | Unauthenticated / unverified |
| Org Picker / Create / Join / Pending | `OrgOnboardingScreens.kt` | `OrgSessionViewModel` | `OrgCloudRepository` (`OrgAuthAndMembershipRepository.kt`, `OrgMembersAndRolesRepository.kt`) | R: `users/{uid}`, `orgCodes/{code}`, `organisations/{id}` / W: `organisations`, `orgCodes`, `members`, `joinRequests`, `inviteCodes` | Authenticated without active org |
| Privacy & Terms | `PrivacyAndTermsScreen.kt` | Local state | None | None | Always |

### Workspace Routes (`AppRoutes` — 47 Routes)
| Route (`AppRoutes`) | Screen File(s) | Key `SchoolViewModel` Functions Called | Primary Repository | Firestore Collections Read (Listener) | Firestore Collections Written | Permission Module Guard |
|---|---|---|---|---|---|---|
| `ROUTE_DASHBOARD` (`dashboard`) | `DashboardScreen.kt`, `HomeDailyWorkComponents.kt`, `TodayHomeComponents.kt`, `TeacherHomeSection.kt`, `AttendanceHomeSummaryCards.kt` | `selectSchool`, `selectClass`, `selectSection`, `focusStudent`, `dismissConflictBanner`, `retrySync`, `togglePhase10HindiLabels`, `skipFirstTimeGuide` | All active org/module repos (via `SchoolUiState`) | Summary across `schools`, `students`, `marks`, `feeReceipts`, `studentAttendance`, `teacherAttendance`, `classDiaryEntries`, `visitorEntries`, `gatePasses`, `admissionEnquiries`, `transportVehicleDocuments`, `backupExportLogs`, `joinRequests` | `users/{uid}` (prefs local), `organisations/{id}` (auto-seed) | Always visible (cards filtered by per-module permissions) |
| `ROUTE_SECTION_STUDENTS` (`section_students`) | `SectionHomePages.kt` | Navigation only (reads counts from `uiState`) | None (reads `uiState`) | `students`, `admissionEnquiries`, `visitorEntries` | None | Visible if >=1 Students card accessible |
| `ROUTE_SECTION_ACADEMICS` (`section_academics`) | `SectionHomePages.kt` | Navigation only (reads counts from `uiState`) | None (reads `uiState`) | `marks`, `teachers`, `timetableCells`, `examInvigilatorDuties` | None | Visible if >=1 Academics card accessible |
| `ROUTE_SECTION_FINANCE` (`section_finance`) | `SectionHomePages.kt` | Navigation only (reads counts from `uiState`) | None (reads `uiState`) | `transportRoutes`, `feeReceipts`, `cashBookEntries` | None | Visible if >=1 Finance & Ops card accessible |
| `ROUTE_SECTION_MANAGE` (`section_manage`) | `SectionHomePages.kt` | Navigation only (reads counts from `uiState`) | None (reads `uiState`) | `orgMembers`, `joinRequests`, `schools`, `backupExportLogs` | None | Always visible |
| `ROUTE_STUDENT_REGISTER` (`student_register`) | `StudentRegisterScreen.kt`, `StudentRegisterDialogs.kt`, `StudentRegisterRowAndFilters.kt` | `saveStudent`, `archiveStudent`, `restoreStudent`, `changeStudentClassAndSection`, `changeStudentRegisterStatus`, `linkStudentsAsSiblings`, `previewStudentDeletion`, `confirmHardDeleteStudent`, `generateStudentAdmissionFormPdf`, `generateStudentIdCardsPdf`, `deleteAuthorizedPickupPerson`, `previewStudentRemarkSummaryPdf` | `OrgAcademicRepository`, `RemarksPtmGateRepository` | `schools/{s}/students`, `transportRoutes`, `studentRemarks`, `studentAuthorizedPickups` | `schools/{s}/students`, `studentAuthorizedPickups`, `auditLog` | `AppModule.STUDENTS` |
| `ROUTE_STUDENT_PROFILE` (`student_profile`) | `UnifiedStudentProfileScreen.kt`, `StudentProfileAcademicTabs.kt`, `StudentProfileFeesAndGateTabs.kt` | `focusStudent`, `saveStudent`, `saveMark`, `issueFeeReceipt`, `addStudentRemark`, `issueEarlyLeaveGatePass`, `generatePdfReport`, `generateStudentAdmissionFormPdf`, `generateFeeReceiptPdfPreview` | `OrgAcademicRepository`, `StudentAttendanceRepository`, `FeesRepository`, `ExamsStockTransportRepository`, `DiaryAndBirthdaysRepository`, `RemarksPtmGateRepository` | `students`, `marks`, `coScholastic`, `termInfo`, `studentAttendance`, `feeStructures`, `studentFeeOverrides`, `feeReceipts`, `transportRoutes`, `studentRemarks`, `parentMeetings`, `studentAuthorizedPickups`, `gatePasses` | Delegates to student/marks/fees/remarks/gate write methods | `canViewStudentProfile()` (`STUDENTS` or related module) |
| `ROUTE_ENQUIRY` (`enquiry`) | `EnquiryScreen.kt` | `saveAdmissionEnquiry`, `convertEnquiryToStudent`, `saveEnquirySettings` | `CertificatesCashBookEnquiryRepository`, `OrgAcademicRepository` | `admissionEnquiries`, `enquirySettings` | `admissionEnquiries`, `enquirySettings`, `schools/{s}/students`, `auditLog` | `AppModule.ENQUIRY` |
| `ROUTE_BULK_IMPORT` (`bulk_import`) | `BulkStudentImportScreen.kt` | `parseStudentImportFileUri`, `commitBulkStudentImportRows`, `generateBulkImportReportPdfFile`, `togglePhase10HindiLabels` | `SessionPromotionAndBackupRepository`, `OrgAcademicRepository` | `bulkImportLogs`, `schools/{s}/students` | `schools/{s}/students`, `bulkImportLogs`, `auditLog` | `AppModule.STUDENTS` (`canUseBulkStudentImport`) |
| `ROUTE_CERTIFICATES` (`certificates`) | `CertificatesScreen.kt` | `issueSchoolCertificate`, `cancelSchoolCertificate`, `generateCertificatePdfPreview` | `CertificatesCashBookEnquiryRepository`, `SignatureRepository` | `schoolCertificates`, `schools/{s}/students`, `schoolSignatures`, `schoolSignaturePrintConfigs` | `schoolCertificates`, `auditLog` | `AppModule.CERTIFICATES` |
| `ROUTE_STUDENT_REMARKS` (`phase19_student_remarks`) | `RemarksAndPtmScreen.kt`, `StudentRemarksTab.kt`, `ParentMeetingsTab.kt` | `addStudentRemark`, `cancelStudentRemark`, `toggleRemarkFollowUpCompleted`, `saveSchoolRemarkCategoryConfig`, `saveParentMeeting`, `updatePtmStudentOutcome`, `computePtmStudentSuggestionsForScope`, `previewStudentRemarkSummaryPdf`, `previewPtmSummaryPdf` | `RemarksPtmGateRepository` | `studentRemarks`, `studentRemarkCategories`, `parentMeetings` | `studentRemarks`, `studentRemarkCategories`, `parentMeetings`, `auditLog` | `AppModule.STUDENT_REMARKS` |
| `ROUTE_GATE_PASS` (`phase19_gate_pass`) | `GateAndVisitorScreen.kt` | `issueEarlyLeaveGatePass`, `saveAuthorizedPickupPerson`, `deleteAuthorizedPickupPerson`, `addVisitorEntry`, `signOutVisitorEntry`, `previewGatePassA5Pdf`, `exportGateRegisterCsvToUri`, `shareGateRegisterCsv` | `RemarksPtmGateRepository`, `StudentAttendanceRepository` | `studentAuthorizedPickups`, `gatePasses`, `visitorEntries`, `studentAttendance` | `studentAuthorizedPickups`, `gatePasses`, `visitorEntries`, `studentAttendance`, `auditLog` | `AppModule.GATE` |
| `ROUTE_BIRTHDAYS` (`phase18_birthdays`) | `BirthdaysScreen.kt`, `DiaryAndBirthdayDialogs.kt` | `markBirthdayPersonWished`, `saveSchoolBirthdayConfig`, `previewBirthdayCardPdf` | `DiaryAndBirthdaysRepository` | `schoolBirthdayConfigs`, `birthdayWishes`, `students`, `teachers` | `schoolBirthdayConfigs`, `birthdayWishes` | `AppModule.STUDENTS` / `canViewBirthdays` |
| `ROUTE_SESSION_PROMOTION` (`session_promotion`) | `SessionPromotionScreen.kt` | `saveClassOrderForActiveSchool`, `buildPromotionDraftsForActiveSchool`, `applyNewSessionAndPromotion`, `undoSessionStartAsOwner`, `rollbackIncompleteTransition`, `generatePromotionRegisterPdfFile`, `selectSession` | `SessionPromotionAndBackupRepository`, `OrgAcademicRepository` | `schoolClassOrders`, `sessionTransitions`, `promotionRecords`, `schools`, `students`, `feeStructures`, `studentFeeOverrides`, `feeReceipts`, `schoolCalendars` | `schoolClassOrders`, `sessionTransitions`, `promotionRecords`, `schools`, `students`, `feeStructures`, `schoolCalendars`, `organisations/{id}` | `AppModule.SESSION_PROMOTION` |
| `ROUTE_MARKS` (`marks`) | `MarksEntryScreen.kt`, `MarksCsvImportDialog.kt` | `selectClass`, `selectSection`, `selectStudent`, `saveMark`, `undoLastMarkEdit`, `exportMarksCsvTemplateToUri`, `prepareMarksCsvImportFromUri`, `confirmMarksCsvImport`, `cancelPendingMarksCsvImport`, `dismissConflictBanner` | `OrgAcademicRepository` | `schools/{s}/students`, `schools/{s}/marks`, `schools/{s}/markEditLogs`, `teacherScopes` | `schools/{s}/marks`, `schools/{s}/markEditLogs` | `AppModule.MARKS` |
| `ROUTE_PENDING_MARKS` (`pending_marks`) | `PendingMarksScreen.kt` | `focusSchoolClassSection`, `selectSchool`, `selectClass`, `selectSection` | `OrgAcademicRepository`, `TeacherAttendanceAndScopeRepository` | Multi-school `schools/{s}/students` + `schools/{s}/marks`, `teacherScopes` | None (read-only tracker) | `AppModule.MARKS` |
| `ROUTE_COSCHOLASTIC` (`coscholastic`) | `CoScholasticScreen.kt` | `selectClass`, `selectSection`, `selectStudent`, `saveCoScholasticGrade`, `saveTermInfo`, `recalculateStudentTermAttendance` | `OrgAcademicRepository`, `StudentAttendanceRepository` | `schools/{s}/coScholastic`, `schools/{s}/termInfo`, `studentAttendance` | `schools/{s}/coScholastic`, `schools/{s}/termInfo` | `AppModule.CO_SCHOLASTIC` |
| `ROUTE_EXAMS` (`exams`) | `ExamsScreen.kt` | `createOrUpdateExamSchedule`, `deleteExamScheduleRecord`, `addOrUpdateExamPaperEntry`, `saveExamRoomRecord`, `deleteExamRoomRecord`, `autoAllocateExamSeating`, `autoAssignExamInvigilators`, `changeInvigilatorTeacherManually`, `generateExamTimetablePdf`, `generateClassAdmitCardsPdf`, `generateExamDutyListPdf` | `ExamsStockTransportRepository`, `SignatureRepository` | `examSchedules`, `examRooms`, `examSeatings`, `examInvigilatorDuties`, `teachers`, `teacherLeaves`, `feeStructures`, `feeReceipts`, `studentFeeOverrides`, `schoolSignatures` | `examSchedules`, `examRooms`, `examSeatings`, `examInvigilatorDuties`, `auditLog` | `AppModule.EXAMS` |
| `ROUTE_MY_EXAM_DUTIES` (`my_exam_duties`) | `ExamsScreen.kt` (`MyExamDutiesScreen`) | Read-only from `uiState.ownExamDuties` | `ExamsStockTransportRepository` | `examInvigilatorDuties` (own), `examSchedules`, `examRooms` | None | Teacher / linked teacher |
| `ROUTE_REPORTS` (`reports`) | `ReportsScreen.kt` | `selectStudent`, `generatePdfReport`, `generateBatchClassZip`, `saveGeneratedPdfToUri`, `saveGeneratedZipToUri`, `setReportPrintSignaturesOverride`, `preloadPdfCloseInterstitialIfEligible`, `onFinishedPdfPreviewClosed` | `OrgAcademicRepository`, `SignatureRepository` | `students`, `marks`, `coScholastic`, `termInfo`, `schools`, `schoolSignatures`, `schoolSignaturePrintConfigs` | None (local PDF/ZIP export) | `AppModule.REPORTS` |
| `ROUTE_RESULT_ANALYSIS` (`result_analysis`) | `ResultAnalysisScreen.kt`, `ResultAnalysisClassAndSubjectTabs.kt`, `ResultAnalysisStudentDetailTab.kt` | `buildScopedResultAnalysisData`, `generateResultAnalysisPdfAndPreview`, `exportResultAnalysisCsvToUri`, `shareResultAnalysisCsv`, `selectSchool` | `OrgAcademicRepository` | `students`, `marks`, `schools`, `schoolClassOrders` | None (read-only analytics + PDF/CSV) | `AppModule.RESULT_ANALYSIS` |
| `ROUTE_STUDENT_ATTENDANCE` (`student_attendance`) | `StudentAttendanceScreen.kt`, `AttendanceDailyTab.kt`, `AttendanceCalendarAndReportsTabs.kt` | `saveDailyStudentAttendance`, `saveSchoolCalendar`, `addWorkingDayException`, `updateSchoolAttendanceSettings`, `recalculateSectionTermAttendance`, `dismissAttendanceConflictNotices`, `generateDailyAttendancePdf`, `generateMonthlyRegisterPdf`, `generateStudentAttendanceSummaryPdf`, `generateLowAttendancePdf`, `exportLowAttendanceCsvToUri` | `StudentAttendanceRepository`, `OrgAcademicRepository` | `schoolCalendars`, `studentAttendance`, `studentAttendanceEditLogs`, `students` | `schoolCalendars`, `studentAttendance`, `studentAttendanceEditLogs`, `schools/{s}/termInfo`, `schools/{s}` | `AppModule.ATTENDANCE` (or Class Teacher) |
| `ROUTE_TIMETABLE` (`timetable`) | `TimetableScreen.kt`, `TimetableGridAndEditor.kt`, `TimetableCellDialogs.kt`, `TimetableViewsAndPrint.kt`, `TimetableAutoGenerateDialogs.kt`, `LeaveAndSubstitutionsScreen.kt` | `saveTimetableCell`, `toggleTimetableCellLock`, `clearTimetableCell`, `copyTimetableCellToDays`, `startAutoGenerate`, `cancelAutoGenerate`, `applyAutoGenerateResult`, `undoAutoGenerate`, `saveTeacherLeave`, `approveOrRejectLeave`, `cancelTeacherLeave`, `assignSubstitution`, `clearSubstitution`, `generateClassTimetablePdf`, `generateTeacherTimetablePdf`, `generateMasterTimetablePdf`, `generateBatchAllClassesTimetable`, `generateBatchAllTeachersTimetable`, `generateSubstitutionSlipPdf` | `TimetableRepository`, `TeachersAndSetupRepository`, `LeavesAndSubstitutionsRepository` | `timetableCells`, `timetableLayouts`, `periodStructures`, `teachers`, `classAssignments`, `subjectRules`, `teacherLeaves`, `substitutions`, `timetableUndoSnapshots` | `timetableCells`, `teacherLeaves`, `substitutions`, `timetableUndoSnapshots`, `auditLog` | `AppModule.TIMETABLE` |
| `ROUTE_CLASS_DIARY` (`phase18_class_diary`) | `ClassDiaryScreen.kt`, `DiaryAndBirthdayDialogs.kt` | `saveClassDiaryEntry`, `deleteClassDiaryEntry`, `buildWeeklyDiaryBundle`, `previewWeeklyClassDiaryPdf`, `selectClass`, `selectSchool` | `DiaryAndBirthdaysRepository` | `classDiaryEntries`, `classDiaryHistory`, `classAssignments`, `timetableCells` | `classDiaryEntries`, `classDiaryHistory` | `AppModule.CLASS_DIARY` (or Teacher) |
| `ROUTE_TEACHER_ATTENDANCE` (`teacher_attendance`) | `WorkloadAndTeacherAttendanceScreens.kt` | `saveTeacherAttendance`, `markTeacherAbsentAndCreateLeave`, `generateMonthlyTeacherAttendancePdf` | `TeacherAttendanceAndScopeRepository`, `LeavesAndSubstitutionsRepository` | `teacherAttendance`, `teachers`, `teacherLeaves` | `teacherAttendance`, `teacherLeaves`, `auditLog` | `AppModule.TIMETABLE` |
| `ROUTE_TEACHERS` (`teachers_and_assignments`) | `TeachersAndAssignmentsScreen.kt`, `PeriodStructureTab.kt`, `AssignmentsAndRulesTabs.kt` | `saveTeacher`, `setTeacherActive`, `syncTeacherMemberToDirectory`, `previewTeacherDeletion`, `confirmHardDeleteTeacher`, `savePeriodStructure`, `saveClassAssignment`, `saveSubjectRule` | `TeachersAndSetupRepository`, `TeacherAttendanceAndScopeRepository`, `OrgAcademicRepository` | `teachers`, `periodStructures`, `classAssignments`, `subjectRules`, `orgMembers` | `teachers`, `periodStructures`, `timetableLayouts`, `classAssignments`, `subjectRules`, `teacherScopes`, `auditLog` | `AppModule.TEACHERS` |
| `ROUTE_WORKLOAD_REPORT` (`workload_report`) | `WorkloadAndTeacherAttendanceScreens.kt` | `generateWorkloadReportPdf`, `exportWorkloadCsvToUri` | `TimetableRepository`, `TeachersAndSetupRepository`, `LeavesAndSubstitutionsRepository` | `teachers`, `timetableCells`, `substitutions`, `subjectRules` | None (read-only report) | `AppModule.TIMETABLE` or `AppModule.TEACHERS` |
| `ROUTE_TEACHER_PROFILE` (`teacher_profile`) | `TeacherProfileOnboardingScreen.kt` | `completeTeacherProfile` | `OrgCloudRepository`, `TeachersAndSetupRepository` | `members/{uid}`, `teachers` | `members/{uid}`, `teachers/{member_uid}` | Own Teacher profile |
| `ROUTE_FEE_MANAGEMENT` (`fee_management`) | `FeeManagementScreen.kt`, `FeeCollectAndAccountTab.kt`, `StudentFeeAccountSheet.kt`, `FeePaymentReceiptDialog.kt`, `FeeStructureTab.kt`, `FeeReportsAndQueueTab.kt` | `saveFeeStructure`, `saveStudentFeeOverride`, `deleteStudentFeeOverride`, `issueFeeReceipt`, `cancelFeeReceipt`, `markFeeQueueMessageSent`, `saveFeeMessageTemplates`, `saveSchoolNotice`, `deleteSchoolNotice`, `generateFeeReceiptPdfPreview`, `generateDuesListPdfPreview`, `generateDayCollectionRegisterPdfPreview`, `generateConcessionReportPdfPreview`, `generateOptionalSalesReportPdfPreview`, `generateStudentDuesSlipPdfPreview`, `exportDuesListCsvToUri` | `FeesRepository`, `SignatureRepository` | `feeStructures`, `studentFeeOverrides`, `feeReceipts`, `feeMessageSentLogs`, `schoolNotices`, `feeAuditLogs`, `students`, `transportRoutes`, `schoolSignatures` | `feeStructures`, `studentFeeOverrides`, `feeReceipts`, `feeMessageSentLogs`, `schoolNotices`, `feeAuditLogs`, `organisations/{id}` | `AppModule.FEES` |
| `ROUTE_FEE_REGISTER` (`fee_register`) | `FeeRegisterScreen.kt` | `generateFeeReceiptPdfPreview`, `cancelFeeReceipt`, `exportDuesListCsvToUri` | `FeesRepository` | `feeReceipts`, `students`, `feeStructures`, `studentFeeOverrides` | `feeReceipts` (cancel only), `feeAuditLogs` | `AppModule.FEES` |
| `ROUTE_CASH_BOOK` (`cash_book`) | `CashBookScreen.kt` | `addCashBookEntry`, `editCashBookEntry`, `cancelCashBookEntry`, `saveCashBookDayClosing`, `saveCashBookSettings`, `generateCashBookDayBookPdf`, `generateCashBookMonthSummaryPdf`, `generateCashBookCategoryExpensePdf` | `CertificatesCashBookEnquiryRepository` | `cashBookSettings`, `cashBookEntries`, `cashBookDayClosings`, `cashBookAuditLogs`, `feeReceipts` | `cashBookSettings`, `cashBookEntries`, `cashBookDayClosings`, `cashBookAuditLogs` | `AppModule.CASH_BOOK` |
| `ROUTE_SALARY` (`salary`) | `SalaryScreen.kt`, `SalarySheetTab.kt`, `SalaryProfilesAndRulesTab.kt`, `SalaryAdvancesAndDialogs.kt` | `saveSalaryRuleConfigForActiveSchool`, `saveStaffSalaryProfileForActiveSchool`, `deleteStaffSalaryProfileForActiveSchool`, `syncTeachersToSalaryProfiles`, `pullAttendanceAndComputeMonthlySalarySheet`, `markStaffSalaryPaid`, `issueStaffSalaryAdvance`, `recordStaffAdvanceManualRepayment`, `setFinishedSalaryMonthLock`, `generateSalarySlipPdfAndPreview`, `generateSalaryMonthSummaryPdfAndPreview`, `exportSalaryMonthCsvFile` | `SalaryRepository` | `salaryRuleConfigs`, `staffSalaryProfiles`, `salaryMonthlyRecords`, `staffSalaryAdvances`, `salaryMonthLocks`, `salaryAuditLogs`, `teachers`, `teacherAttendance`, `teacherLeaves` | `salaryRuleConfigs`, `staffSalaryProfiles`, `salaryMonthlyRecords`, `staffSalaryAdvances`, `salaryMonthLocks`, `salaryAuditLogs` | `AppModule.SALARY` (Owner / explicit grant / own teacher slips) |
| `ROUTE_TRANSPORT` (`transport`) | `TransportScreen.kt`, `TransportRoutesTab.kt`, `TransportStudentsTab.kt`, `TransportDuesTab.kt`, `TransportVehiclesTab.kt`, `TransportRouteEditorDialog.kt`, `TransportVehiclesDialogs.kt` | `saveTransportRouteRecord`, `deleteTransportRouteRecord`, `toggleTransportRouteActive`, `applyRouteFeeUpdateToStudents`, `moveAllStudentsFromRoute`, `bulkAssignOrMoveTransportStudents`, `bulkChangeStudentTripType`, `bulkRemoveStudentsFromTransport`, `bulkSetStudentTransportMonths`, `overrideStudentTransportFee`, `resetStudentTransportFeeToRoute`, `removeStudentFromTransportRoute`, `saveTransportVehicleDocument`, `deleteTransportVehicleDocument`, `saveTransportExpenseCategories`, `addTransportExpenseToCashBook`, `editTransportExpenseInCashBook`, `cancelTransportExpenseInCashBook`, `applyLegacyTransportMigration`, `generateTransportRouteListPdf`, `generateTransportDriverListPdf`, `generateTransportMonthlySummaryPdf` | `ExamsStockTransportRepository`, `OrgAcademicRepository` | `transportRoutes`, `transportVehicleDocuments`, `transportSettings`, `cashBookEntries`, `cashBookAuditLogs`, `feeStructures`, `feeReceipts`, `studentFeeOverrides`, `students` | `transportRoutes`, `transportVehicleDocuments`, `transportSettings`, `cashBookEntries`, `cashBookAuditLogs`, `schools/{s}/students`, `auditLog` | `AppModule.TRANSPORT` |
| `ROUTE_STOCK` (`stock`) | `StockScreen.kt` | `saveStockTransactionRecord`, `deleteStockTransactionRecord`, `generateStockSummaryPdf` | `ExamsStockTransportRepository` | `stockTransactions` | `stockTransactions`, `auditLog` | `AppModule.STOCK` |
| `ROUTE_MEMBERS` (`members`) | `MembersScreen.kt`, `MembersRoleAndApprovalDialogs.kt` | `approveJoinRequest`, `rejectJoinRequest`, `updateMemberAccess`, `removeMember`, `saveSavedRole`, `deleteSavedRole`, `createInviteCode`, `deleteInviteCode`, `transferOwnership`, `dismissMembersActionErrorDialog` | `OrgCloudRepository` | `members`, `joinRequests`, `savedRoles`, `inviteCodes`, `auditLog`, `deletedUsers` | `members`, `joinRequests`, `savedRoles`, `inviteCodes`, `organisations/{id}`, `orgCodes/{code}`, `users/{uid}`, `auditLog` | `AppModule.MEMBERS` (Owner manages) |
| `ROUTE_SCHOOLS` (`schools`) | `SchoolsScreen.kt`, `SafeRenameAndDeleteDialogs.kt` | `createSchool`, `updateSchool`, `setSchoolActive`, `deleteSchool`, `addClassGroup`, `renameClassGroup`, `deleteClassGroup`, `addSchoolClass`, `updateSchoolClass`, `moveSchoolClass`, `previewClassDeletion`, `confirmDeleteSchoolClass`, `renameClassWithAlias`, `renameSectionWithAlias`, `buildCurrentSessionPropagationPlan`, `clearPropagationState` | `OrgAcademicRepository` | `schools`, `students`, `marks`, `classAssignments`, `timetableCells` | `schools`, `students`, `marks`, `classAssignments`, `timetableCells`, `studentAttendance`, `feeStructures`, `examSchedules`, `auditLog` | `AppModule.SETTINGS` (edit — Owner-only) |
| `ROUTE_SETTINGS` (`settings`) | `SettingsScreen.kt` | Hub routing to the 8 settings groups + `resetDeleteOrgBackupFlag`, `resetMigrationProgress` | `OrgCloudRepository` | `organisations`, `members`, `schools`, `backupExportLogs` | Delegates to group screens | Always visible (sub-groups gated) |
| `ROUTE_SETTINGS_SCHOOL_PROFILE` | `SettingsGroupScreens.kt`, `SettingsAcademicAndProfileGroups.kt`, `SignaturesScreen.kt` | `updateSchool`, `uploadSignatureVersion`, `setActiveSignatureVersion`, `deleteSignatureVersion`, `saveSignaturePrintConfig`, `saveSchoolBirthdayConfig` | `OrgAcademicRepository`, `SignatureRepository`, `DiaryAndBirthdaysRepository` | `schools`, `schoolSignatures`, `schoolSignaturePrintConfigs`, `schoolBirthdayConfigs` | `schools`, `schoolSignatures`, `schoolSignaturePrintConfigs`, `schoolBirthdayConfigs`, `auditLog` | Owner (`AppModule.SETTINGS`) |
| `ROUTE_SETTINGS_ACADEMIC_YEAR` | `SettingsGroupScreens.kt`, `SettingsAcademicAndProfileGroups.kt` | `updateSettings`, `addSession`, `selectSession`, `saveSchoolCalendar`, `saveClassOrderForActiveSchool` | `OrgCloudRepository`, `StudentAttendanceRepository`, `SessionPromotionAndBackupRepository` | `organisations`, `schoolCalendars`, `schoolClassOrders` | `organisations`, `schoolCalendars`, `schoolClassOrders` | Owner (`AppModule.SETTINGS`) |
| `ROUTE_SETTINGS_CLASSES_SUBJECTS` | `SettingsGroupScreens.kt`, `SettingsAcademicAndProfileGroups.kt` | `addClassGroup`, `renameClassGroup`, `deleteClassGroup`, `addSchoolClass`, `addSubject`, `renameSubject`, `moveSubject`, `deleteSubject`, `resetGroupSubjects`, `renameSubjectWithAlias` | `OrgAcademicRepository` | `schools` | `schools`, `marks`, `classAssignments`, `subjectRules`, `timetableCells` | Owner (`AppModule.SETTINGS`) |
| `ROUTE_SETTINGS_MEMBERS` | `SettingsGroupScreens.kt`, `SettingsAcademicAndProfileGroups.kt` | Navigates to `ROUTE_MEMBERS`; `updateSchoolReportCardLinks`, `updateSchoolAttendanceSettings`, `saveSalaryRuleConfigForActiveSchool` | `OrgCloudRepository`, `OrgAcademicRepository`, `SalaryRepository` | `members`, `joinRequests`, `schools`, `salaryRuleConfigs` | `schools`, `salaryRuleConfigs` | Owner (`AppModule.MEMBERS`) |
| `ROUTE_SETTINGS_FEES_MONEY` | `SettingsGroupScreens.kt`, `SettingsFeesAndExamsGroups.kt` | `saveFeeStructure`, `saveFeeMessageTemplates`, `saveCashBookSettings`, `saveTransportExpenseCategories`, `saveSalaryRuleConfigForActiveSchool` | `FeesRepository`, `CertificatesCashBookEnquiryRepository`, `ExamsStockTransportRepository`, `SalaryRepository` | `feeStructures`, `cashBookSettings`, `transportSettings`, `salaryRuleConfigs` | `feeStructures`, `organisations`, `cashBookSettings`, `transportSettings`, `salaryRuleConfigs` | `AppModule.FEES` / `CASH_BOOK` / `TRANSPORT` / `SALARY` |
| `ROUTE_SETTINGS_EXAMS_REPORTS` | `SettingsGroupScreens.kt`, `SettingsFeesAndExamsGroups.kt` | `updateSettings`, `updateSchoolReportCardLinks`, `updateSchoolAttendanceSettings`, `saveSchoolRemarkCategoryConfig`, `exportMarksCsvTemplateToUri`, `prepareMarksCsvImportFromUri` | `OrgCloudRepository`, `OrgAcademicRepository`, `RemarksPtmGateRepository` | `organisations`, `schools`, `studentRemarkCategories` | `organisations`, `schools`, `studentRemarkCategories` | Owner (`AppModule.SETTINGS`) |
| `ROUTE_SETTINGS_APPEARANCE` | `SettingsGroupScreens.kt`, `SettingsDataAndAccountGroups.kt`, `AppearanceSettingsCard.kt` | `setPhase10HindiLabels`, theme/blur local prefs (`HomeLocalPrefsStore` / `OfflinePrefsStore`) | None (local `SharedPreferences`) | None | None | Always visible |
| `ROUTE_SETTINGS_DATA_ACCOUNT` | `SettingsGroupScreens.kt`, `SettingsDataAndAccountGroups.kt`, `CloudMigrationAndOrgDialogs.kt` | `exportBackupToUri`, `createShareableBackupFile`, `prepareBackupImportFromUri`, `confirmBackupImport`, `confirmLegacyBackupImport`, `uploadLocalRoomDataToCloud`, `leaveOrganisation`, `deleteOrganisation`, `clearSampleData`, `restoreSampleData`, `setDebugSubscriptionSimulation`, `setDebugBypassInstallGrace` | `OrgCloudRepository`, `OrgAcademicRepository` | `organisations`, `schools`, `students`, `marks`, `coScholastic`, `termInfo`, `backupExportLogs` | `organisations`, `orgCodes`, `members`, `users`, all 63 org + 5 school subcollections (on delete/import) | Always visible (Backup/Delete Org Owner-only) |
| `ROUTE_SCHOOL_SUBSCRIPTION` (`phase16_school_subscription`) | `SchoolSubscriptionScreen.kt` | `refreshSubscriptionOffers`, `startOwnerSubscriptionPurchase`, `restoreOwnerPurchases`, `watchRewardedAdForAdFreeTime`, `dismissLapsedSubscriptionNotice` | `OrgCloudRepository`, `PlayBillingManager` | `organisations/{id}` (subscription field), `appConfig/ads`, `members/{uid}` (adFree) | `members/{uid}` (rewarded ad-free window), Cloud Function verifies Play token -> `organisations/{id}` | Always visible (purchase Owner-only) |
| `ROUTE_BACKUP_EXPORT` (`backup_export`) | `BackupExportScreen.kt` | `buildBackupExportZip`, `togglePhase10HindiLabels` | `SessionPromotionAndBackupRepository`, all snapshot collections | `backupExportLogs` + all in-memory org snapshots | `backupExportLogs` | Owner (`canUseBackupExport`) |

---

## Part B — Complete Firestore Collection & Read-Cost Audit (74 Collections)

Estimates assume a typical **medium 500-student, 2-branch, 25-teacher school** on a **cold app open as Owner** (1st sync before persistent local cache warms, or when server deltas occur).

| # | Collection Path (under `organisations/{orgId}/` unless root) | Read / Write Repositories | Feeding Listener Method(s) | Mode | Concurrent Listeners (Owner) | Est. Docs (500-student school) | Est. Reads / Cold App Open | Read-Reduction Priority |
|---|---|---|---|---|---:|---:|---:|---|
| 1 | `users/{uid}` *(root)* | `OrgCloudRepository` (R/W) | `observeUserAccount` + `.get()` | Realtime + 1-shot | 1 | 1 | 1–2 | Low |
| 2 | `orgCodes/{code}` *(root)* | `OrgCloudRepository` (R/W) | `.get()` on join/create/transfer | One-shot | 0 | 1 | 0 (1 on join) | Low |
| 3 | `appConfig/ads` *(root)* | `OrgCloudRepository` (R) | `observeRemoteAdsConfig` | Realtime | 1 | 1 | 1 | Low (cache 24h) |
| 4 | `organisations/{orgId}` *(root)* | `OrgCloudRepository` (R/W) | `observeOrganisation` | Realtime | 1 | 1 | 1 | Low |
| 5 | `members/{uid}` & `members` | `OrgCloudRepository` (R/W) | `observeOwnMemberWithMeta` + `observeOrgMembers` | Realtime (**2×**) | 2 | 25 | 26 | Low |
| 6 | `joinRequests` | `OrgCloudRepository` (R/W) | `observeJoinRequests` | Realtime | 1 | 5 | 5 | Medium (filter `status==pending`) |
| 7 | `savedRoles` | `OrgCloudRepository` (R/W) | `observeSavedRoles` | Realtime | 1 | 5 | 5 | Low |
| 8 | `inviteCodes` | `OrgCloudRepository` (R/W) | `observeInviteCodes` | Realtime | 1 | 5 | 5 | Medium (lazy on Members) |
| 9 | `auditLog` | `OrgCloudRepository` (R/W), `SignatureRepository` (W) | `observeAuditLogs` (limit 200) | Realtime | 1 | 200 | 200 | **HIGH** (lazy on Audit tab!) |
| 10 | `deletedUsers` | `OrgCloudRepository` (R/W) | `observeDeletedUserUids` | Realtime | 1 | 5 | 5 | Low |
| 11 | `schools` | `OrgAcademicRepository` (R/W), `OrgCloudRepository` (R), `SessionPromotionAndBackupRepository` (W) | `observeAllowedSchools` | Realtime | 1 | 2 | 2 | Low |
| 12 | `schools/{s}/students` | `OrgAcademicRepository` (R/W), `SessionPromotionAndBackupRepository` (W) | `observeSchoolAcademicData` + `observeMultiSchoolPendingBundles` | Realtime (**2× for active school + 1× per extra school!**) | 3 (for 2 schools) | 500 | **1,000** | **CRITICAL** (dedupe + session filter) |
| 13 | `schools/{s}/marks` | `OrgAcademicRepository` (R/W) | `observeSchoolAcademicData` + `observeMultiSchoolPendingBundles` | Realtime (**2× for active school + 1× per extra school!**) | 3 (for 2 schools) | 2,500 | **5,000+** | **CRITICAL** (biggest single read driver!) |
| 14 | `schools/{s}/coScholastic` | `OrgAcademicRepository` (R/W) | `observeSchoolAcademicData` | Realtime | 1 | 500 | 500 | **HIGH** (lazy on Co-Scholastic/Reports) |
| 15 | `schools/{s}/termInfo` | `OrgAcademicRepository` (R/W) | `observeSchoolAcademicData` | Realtime | 1 | 1,000 | 1,000 | **HIGH** (lazy on Co-Scholastic/Reports) |
| 16 | `schools/{s}/markEditLogs` | `OrgAcademicRepository` (R/W) | `observeSchoolAcademicData` | Realtime | 1 | 100 | 100 | **HIGH** (lazy on Marks history) |
| 17 | `teachers` | `TeachersAndSetupRepository` (R/W), `LeavesAndSubstitutionsRepository`, `TeacherAttendanceAndScopeRepository`, `ExamsStockTransportRepository`, `SalaryRepository` (R), `OrgCloudRepository` (W) | `observeTeachersAndSetupData`, `observeLeavesAndSubsData`, `observeTeacherAttendanceData`, `observeCampusOpsData`, `observeSalaryData` | Realtime (**5× DUPLICATE!**) | **5** | 25 | **125** | **CRITICAL** (share 1 listener!) |
| 18 | `periodStructures` | `TeachersAndSetupRepository` (R/W) | `observeTeachersAndSetupData` | Realtime | 1 | 2 | 2 | Low |
| 19 | `classAssignments` | `TeachersAndSetupRepository` (R/W), `OrgAcademicRepository` (W) | `observeTeachersAndSetupData` | Realtime | 1 | 30 | 30 | Low |
| 20 | `subjectRules` | `TeachersAndSetupRepository` (R/W), `OrgAcademicRepository` (W) | `observeTeachersAndSetupData` | Realtime | 1 | 40 | 40 | Low |
| 21 | `timetableCells` | `TimetableRepository` (R/W), `LeavesAndSubstitutionsRepository` (W), `OrgAcademicRepository` (W) | `observeTimetable` | Realtime | 1 | 450 | 450 | **HIGH** (lazy on Timetable/Home) |
| 22 | `timetableLayouts` | `TimetableRepository` (R), `TeachersAndSetupRepository` (W) | `observeTimetable` | Realtime | 1 | 2 | 2 | Low |
| 23 | `teacherLeaves` | `LeavesAndSubstitutionsRepository` (R/W), `ExamsStockTransportRepository`, `SalaryRepository` (R) | `observeLeavesAndSubsData`, `observeCampusOpsData`, `observeSalaryData` | Realtime (**3× DUPLICATE!**) | **3** | 40 | **120** | **HIGH** (share 1 listener!) |
| 24 | `substitutions` | `LeavesAndSubstitutionsRepository` (R/W), `OrgAcademicRepository` (W) | `observeLeavesAndSubsData` | Realtime | 1 | 60 | 60 | Medium (date-bounded) |
| 25 | `timetableUndoSnapshots` | `LeavesAndSubstitutionsRepository` (R/W) | `observeLeavesAndSubsData` | Realtime | 1 | 5 | 5 | Medium (lazy on Timetable) |
| 26 | `teacherScopes` | `TeacherAttendanceAndScopeRepository` (R/W), `OrgCloudRepository` (W), `OrgAcademicRepository` (W) | `observeTeacherAttendanceData` | Realtime | 1 | 25 | 25 | Low |
| 27 | `teacherAttendance` | `TeacherAttendanceAndScopeRepository` (R/W), `SalaryRepository` (R) | `observeTeacherAttendanceData`, `observeSalaryData` | Realtime (**2× DUPLICATE!**) | **2** | 120 | **240** | **HIGH** (share 1 + month window) |
| 28 | `schoolCalendars` | `StudentAttendanceRepository` (R/W), `SessionPromotionAndBackupRepository` (R/W) | `observeStudentAttendanceData`, `observeSessionBackupData` | Realtime (**2× DUPLICATE!**) | **2** | 2 | 4 | Medium (share 1) |
| 29 | `studentAttendance` | `StudentAttendanceRepository` (R/W), `OrgAcademicRepository` (W) | `observeStudentAttendanceData` | Realtime | 1 | 400 | 400 | **HIGH** (date-bounded / lazy) |
| 30 | `studentAttendanceEditLogs` | `StudentAttendanceRepository` (R/W) | `observeStudentAttendanceData` | Realtime | 1 | 50 | 50 | **HIGH** (lazy on Attendance) |
| 31 | `feeStructures` | `FeesRepository` (R/W), `ExamsStockTransportRepository`, `SessionPromotionAndBackupRepository` (R), `OrgAcademicRepository` (W) | `observeFeesData`, `observeCampusOpsData`, `observeSessionBackupData` | Realtime (**3× DUPLICATE!**) | **3** | 4 | 12 | Medium (share 1) |
| 32 | `studentFeeOverrides` | `FeesRepository` (R/W), `ExamsStockTransportRepository`, `SessionPromotionAndBackupRepository` (R) | `observeFeesData`, `observeCampusOpsData`, `observeSessionBackupData` | Realtime (**3× DUPLICATE!**) | **3** | 80 | **240** | **HIGH** (share 1!) |
| 33 | `feeReceipts` | `FeesRepository` (R/W), `CertificatesCashBookEnquiryRepository`, `ExamsStockTransportRepository`, `SessionPromotionAndBackupRepository` (R) | `observeFeesData`, `observeOfficeOpsData`, `observeCampusOpsData`, `observeSessionBackupData` | Realtime (**4× DUPLICATE!**) | **4** | 600 | **2,400** | **CRITICAL** (share 1 + session filter!) |
| 34 | `feeMessageSentLogs` | `FeesRepository` (R/W) | `observeFeesData` | Realtime | 1 | 150 | 150 | **HIGH** (lazy on Fees Queue) |
| 35 | `schoolNotices` | `FeesRepository` (R/W) | `observeFeesData` | Realtime | 1 | 20 | 20 | Medium (lazy on Fees) |
| 36 | `feeAuditLogs` | `FeesRepository` (R/W) | `observeFeesData` | Realtime | 1 | 100 | 100 | **HIGH** (lazy on Fees Audit) |
| 37 | `schoolCertificates` | `CertificatesCashBookEnquiryRepository` (R/W) | `observeOfficeOpsData` | Realtime | 1 | 40 | 40 | Medium (lazy on Certificates) |
| 38 | `cashBookSettings` | `CertificatesCashBookEnquiryRepository` (R/W) | `observeOfficeOpsData` | Realtime | 1 | 2 | 2 | Low |
| 39 | `cashBookEntries` | `CertificatesCashBookEnquiryRepository` (R/W), `ExamsStockTransportRepository` (R/W) | `observeOfficeOpsData`, `observeCampusOpsData` | Realtime (**2× DUPLICATE!**) | **2** | 250 | **500** | **HIGH** (share 1 + month window) |
| 40 | `cashBookDayClosings` | `CertificatesCashBookEnquiryRepository` (R/W) | `observeOfficeOpsData` | Realtime | 1 | 90 | 90 | Medium (lazy on Cash Book) |
| 41 | `cashBookAuditLogs` | `CertificatesCashBookEnquiryRepository` (R/W), `ExamsStockTransportRepository` (R/W) | `observeOfficeOpsData`, `observeCampusOpsData` | Realtime (**2× DUPLICATE!**) | **2** | 60 | **120** | **HIGH** (share 1 + lazy) |
| 42 | `admissionEnquiries` | `CertificatesCashBookEnquiryRepository` (R/W) | `observeOfficeOpsData` | Realtime | 1 | 60 | 60 | Medium |
| 43 | `enquirySettings` | `CertificatesCashBookEnquiryRepository` (R/W) | `observeOfficeOpsData` | Realtime | 1 | 2 | 2 | Low |
| 44 | `examSchedules` | `ExamsStockTransportRepository` (R/W), `OrgAcademicRepository` (W) | `observeCampusOpsData` | Realtime | 1 | 10 | 10 | Medium (lazy on Exams) |
| 45 | `examRooms` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 15 | 15 | Medium (lazy on Exams) |
| 46 | `examSeatings` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 120 | 120 | **HIGH** (lazy on Exams) |
| 47 | `examInvigilatorDuties` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 60 | 60 | Medium |
| 48 | `stockTransactions` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 100 | 100 | **HIGH** (lazy on Stock) |
| 49 | `transportRoutes` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 8 | 8 | Low |
| 50 | `transportVehicleDocuments` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 24 | 24 | Low |
| 51 | `transportSettings` | `ExamsStockTransportRepository` (R/W) | `observeCampusOpsData` | Realtime | 1 | 2 | 2 | Low |
| 52 | `salaryRuleConfigs` | `SalaryRepository` (R/W) | `observeSalaryData` | Realtime | 1 | 2 | 2 | Low |
| 53 | `staffSalaryProfiles` | `SalaryRepository` (R/W) | `observeSalaryData` | Realtime | 1 | 25 | 25 | Medium (lazy on Salary) |
| 54 | `salaryMonthlyRecords` | `SalaryRepository` (R/W) | `observeSalaryData` (admin vs self branch) | Realtime | 1 | 150 | 150 | **HIGH** (lazy on Salary) |
| 55 | `staffSalaryAdvances` | `SalaryRepository` (R/W) | `observeSalaryData` | Realtime | 1 | 20 | 20 | Medium (lazy on Salary) |
| 56 | `salaryMonthLocks` | `SalaryRepository` (R/W) | `observeSalaryData` | Realtime | 1 | 12 | 12 | Medium (lazy on Salary) |
| 57 | `salaryAuditLogs` | `SalaryRepository` (R/W) | `observeSalaryData` | Realtime | 1 | 50 | 50 | Medium (lazy on Salary) |
| 58 | `schoolClassOrders` | `SessionPromotionAndBackupRepository` (R/W) | `observeSessionBackupData` | Realtime | 1 | 2 | 2 | Low |
| 59 | `sessionTransitions` | `SessionPromotionAndBackupRepository` (R/W) | `observeSessionBackupData` | Realtime | 1 | 2 | 2 | Low (lazy on Promotion) |
| 60 | `promotionRecords` | `SessionPromotionAndBackupRepository` (R/W) | `observeSessionBackupData` | Realtime | 1 | 300 | 300 | **HIGH** (lazy on Promotion!) |
| 61 | `bulkImportLogs` | `SessionPromotionAndBackupRepository` (R/W) | `observeSessionBackupData` | Realtime | 1 | 10 | 10 | Medium (lazy on Import) |
| 62 | `backupExportLogs` | `SessionPromotionAndBackupRepository` (R/W) | `observeSessionBackupData` | Realtime | 1 | 15 | 15 | Low (limit 1 for reminder) |
| 63 | `classDiaryEntries` | `DiaryAndBirthdaysRepository` (R/W) | `observeDiaryAndBirthdaysData` | Realtime | 1 | 200 | 200 | **HIGH** (recent 14-day window) |
| 64 | `classDiaryHistory` | `DiaryAndBirthdaysRepository` (R/W) | `observeDiaryAndBirthdaysData` | Realtime | 1 | 40 | 40 | **HIGH** (lazy on Diary history) |
| 65 | `schoolBirthdayConfigs` | `DiaryAndBirthdaysRepository` (R/W) | `observeDiaryAndBirthdaysData` | Realtime | 1 | 2 | 2 | Low |
| 66 | `birthdayWishes` | `DiaryAndBirthdaysRepository` (R/W) | `observeDiaryAndBirthdaysData` | Realtime | 1 | 50 | 50 | Medium (date window) |
| 67 | `studentRemarks` | `RemarksPtmGateRepository` (R/W) | `observeRemarksPtmGateData` | Realtime | 1 | 120 | 120 | **HIGH** (lazy on Remarks/Profile) |
| 68 | `studentRemarkCategories` | `RemarksPtmGateRepository` (R/W) | `observeRemarksPtmGateData` | Realtime | 1 | 2 | 2 | Low |
| 69 | `parentMeetings` | `RemarksPtmGateRepository` (R/W) | `observeRemarksPtmGateData` | Realtime | 1 | 15 | 15 | Medium (lazy on PTM) |
| 70 | `studentAuthorizedPickups` | `RemarksPtmGateRepository` (R/W) | `observeRemarksPtmGateData` (helper) | Realtime | 1 | 150 | 150 | **HIGH** (lazy on Gate/Profile) |
| 71 | `gatePasses` | `RemarksPtmGateRepository` (R/W) | `observeRemarksPtmGateData` (helper) | Realtime | 1 | 80 | 80 | Medium (today window on Home) |
| 72 | `visitorEntries` | `RemarksPtmGateRepository` (R/W) | `observeRemarksPtmGateData` (helper) | Realtime | 1 | 100 | 100 | Medium (today window on Home) |
| 73 | `schoolSignatures` | `SignatureRepository` (R/W) | `observeSignatureData` | Realtime | 1 | 6 | 6 | Low |
| 74 | `schoolSignaturePrintConfigs` | `SignatureRepository` (R/W) | `observeSignatureData` | Realtime | 1 | 2 | 2 | Low |

**Cold App Open Read Total (Owner, 500 students, 2 branches):** ~**13,000–14,000 doc reads** (over **55%** from just 2 issues: `marks`/`students` duplicated in `observeMultiSchoolPendingBundles` + `feeReceipts`/`teachers`/`cashBookEntries`/`studentFeeOverrides`/`teacherLeaves`/`teacherAttendance` listened to 2×–5× concurrently!).

---

## Part C — Completed Oversized File Splits & Current Files >= 1,000 Lines (All <= 2,000 Lines)

### Completed Topic Splits of All 16 Files That Previously Exceeded 2,000 Lines (A1-1 & A1-2)

| # | Original File (Lines) | Resulting Topic Files (Final Line Counts) |
|---:|---|---|
| 1 | `ui/SchoolViewModel.kt` (8,198) | `ui/SchoolUiState.kt` (1,172), `ui/SchoolViewModel.kt` (1,039), `ui/SchoolViewModelObservers.kt` (801), `ui/SchoolViewModelSchoolsAndClasses.kt` (965), `ui/SchoolViewModelStudentsAndMarks.kt` (920), `ui/SchoolViewModelMembersAndOrg.kt` (694), `ui/SchoolViewModelReportsAndBackup.kt` (774), `ui/SchoolViewModelTimetableAndLeaves.kt` (1,123), `ui/SchoolViewModelTeachersAndWorkload.kt` (574), `ui/SchoolViewModelAttendance.kt` (487), `ui/SchoolViewModelAdsAndBilling.kt` (308), `ui/SchoolViewModelHelpers.kt` (326) |
| 2 | `ui/Phase9StudentRegisterScreen.kt` (2,658) | `ui/StudentRegisterScreen.kt` (690), `ui/StudentRegisterDialogs.kt` (1,314), `ui/StudentRegisterRowAndFilters.kt` (680) |
| 3 | `ui/AuthAndOnboardingScreens.kt` (2,611) | `ui/AuthAndOnboardingScreens.kt` (463), `ui/AuthSignInScreen.kt` (260), `ui/OrgOnboardingScreens.kt` (1,361), `ui/TeacherProfileOnboardingScreen.kt` (280), `ui/PrivacyAndTermsScreen.kt` (323) |
| 4 | `data/cloud/OrgAcademicRepository.kt` (2,584) | `data/cloud/OrgAcademicRepository.kt` (267), `data/cloud/SchoolsCloudRepository.kt` (492), `data/cloud/StudentsAndMarksCloudRepository.kt` (1,072), `data/cloud/SafeRenamePropagationRepository.kt` (826) |
| 5 | `ui/Phase12SalaryScreen.kt` (2,577) | `ui/SalaryScreen.kt` (279), `ui/SalarySheetTab.kt` (427), `ui/SalaryProfilesAndRulesTab.kt` (913), `ui/SalaryAdvancesAndDialogs.kt` (1,007) |
| 6 | `domain/Phase9ModelsAndEngine.kt` (2,559) | `domain/FeeModels.kt` (1,229), `domain/FeeModelsAndEngine.kt` (661), `domain/FeeReportsAndDuesEngine.kt` (699) |
| 7 | `ui/UnifiedStudentProfileScreen.kt` (2,546) | `ui/UnifiedStudentProfileScreen.kt` (571), `ui/StudentProfileAcademicTabs.kt` (996), `ui/StudentProfileFeesAndGateTabs.kt` (1,032) |
| 8 | `domain/Phase14ModelsAndEngine.kt` (2,488) | `domain/SessionPromotionImportBackupEngine.kt` (1,307), `domain/BulkStudentImportEngine.kt` (626), `domain/BackupZipEngine.kt` (606) |
| 9 | `ui/Phase18DiaryAndBirthdayScreens.kt` (2,355) | `ui/ClassDiaryScreen.kt` (1,369), `ui/BirthdaysScreen.kt` (549), `ui/DiaryAndBirthdayDialogs.kt` (496) |
| 10 | `data/cloud/OrgCloudRepository.kt` (2,321) | `data/cloud/OrgCloudRepository.kt` (387), `data/cloud/OrgAuthAndMembershipRepository.kt` (609), `data/cloud/OrgMembersAndRolesRepository.kt` (721), `data/cloud/OrgLifecycleAndTeardownRepository.kt` (671) |
| 11 | `ui/SettingsGroupScreens.kt` (2,295) | `ui/SettingsGroupScreens.kt` (607), `ui/SettingsAcademicAndProfileGroups.kt` (945), `ui/SettingsFeesAndExamsGroups.kt` (239), `ui/SettingsDataAndAccountGroups.kt` (570) |
| 12 | `ui/Phase17ResultAnalysisScreen.kt` (2,252) | `ui/ResultAnalysisScreen.kt` (599), `ui/ResultAnalysisClassAndSubjectTabs.kt` (852), `ui/ResultAnalysisStudentDetailTab.kt` (877) |
| 13 | `domain/Phase11ModelsAndEngine.kt` (2,247) | `domain/ExamsStockTransportEngine.kt` (845), `domain/StockModelsAndEngine.kt` (266), `domain/TransportModelsAndEngine.kt` (1,176) |
| 14 | `ui/SchoolReportCardApp.kt` (2,186) | `ui/SchoolReportCardApp.kt` (399), `ui/WorkspaceShellScaffold.kt` (669), `ui/WorkspaceNavHost.kt` (611), `ui/WorkspaceDialogsHost.kt` (667) |
| 15 | `ui/Phase19RemarksAndPtmScreen.kt` (2,160) | `ui/RemarksAndPtmScreen.kt` (175), `ui/StudentRemarksTab.kt` (936), `ui/ParentMeetingsTab.kt` (920), `ui/RemarksAndPtmDialogs.kt` (194) |
| 16 | `ui/TimetableScreen.kt` (2,152) | `ui/TimetableScreen.kt` (715), `ui/TimetableGridAndEditor.kt` (580), `ui/TimetableCellDialogs.kt` (913) |
| 17 | `ui/Phase9FeeCollectAndAccountTab.kt` (2,093) | `ui/FeeCollectAndAccountTab.kt` (475), `ui/StudentFeeAccountSheet.kt` (694), `ui/FeePaymentReceiptDialog.kt` (956) |

### Current Main Kotlin Files >= 1,000 Lines (58 Files, Maximum 1,976 Lines)

| # | Lines | File |
|---:|---:|---|
| 1 | 1,976 | `domain/AutoGenLeaveAndSubEngine.kt` |
| 2 | 1,947 | `ui/CashBookScreen.kt` |
| 3 | 1,944 | `ui/HomeDailyWorkComponents.kt` |
| 4 | 1,792 | `domain/DiaryAndBirthdayEngine.kt` |
| 5 | 1,770 | `ui/TodayHomeComponents.kt` |
| 6 | 1,755 | `ui/SignaturesScreen.kt` |
| 7 | 1,701 | `util/FeeAndStudentPdfGenerator.kt` |
| 8 | 1,680 | `ui/GateAndVisitorScreen.kt` |
| 9 | 1,679 | `ui/ExamsStockTransportViewModelExtensions.kt` |
| 10 | 1,632 | `ui/TimetableViewsAndPrint.kt` |
| 11 | 1,620 | `ui/FeeReportsAndQueueTab.kt` |
| 12 | 1,515 | `ui/LeaveAndSubstitutionsScreen.kt` |
| 13 | 1,480 | `ui/AttendanceCalendarAndReportsTabs.kt` |
| 14 | 1,461 | `ui/ExamsScreen.kt` |
| 15 | 1,461 | `domain/CertificatesCashBookEnquiryEngine.kt` |
| 16 | 1,443 | `domain/ResultAnalysisEngine.kt` |
| 17 | 1,428 | `domain/RemarksPtmAndGateEngine.kt` |
| 18 | 1,417 | `util/PdfReportGenerator.kt` |
| 19 | 1,396 | `util/ExamsStockTransportPdfGenerator.kt` |
| 20 | 1,369 | `ui/ClassDiaryScreen.kt` |
| 21 | 1,361 | `ui/OrgOnboardingScreens.kt` |
| 22 | 1,356 | `ui/SessionPromotionScreen.kt` |
| 23 | 1,340 | `domain/StudentAttendanceModelsAndEngine.kt` |
| 24 | 1,322 | `ui/AttendanceDailyTab.kt` |
| 25 | 1,314 | `ui/StudentRegisterDialogs.kt` |
| 26 | 1,307 | `domain/SessionPromotionImportBackupEngine.kt` |
| 27 | 1,291 | `domain/TeacherScopeWorkloadAttendanceEngine.kt` |
| 28 | 1,256 | `ui/MembersScreen.kt` |
| 29 | 1,245 | `ui/TeachersAndAssignmentsScreen.kt` |
| 30 | 1,229 | `domain/FeeModels.kt` |
| 31 | 1,224 | `ui/CloudMigrationAndOrgDialogs.kt` |
| 32 | 1,202 | `ui/CertificatesScreen.kt` |
| 33 | 1,185 | `ui/SchoolsScreen.kt` |
| 34 | 1,176 | `domain/TransportModelsAndEngine.kt` |
| 35 | 1,172 | `ui/SchoolUiState.kt` |
| 36 | 1,141 | `domain/HomeDailyWorkEngine.kt` |
| 37 | 1,134 | `ui/WorkloadAndTeacherAttendanceScreens.kt` |
| 38 | 1,131 | `domain/TimetableModelsAndEngine.kt` |
| 39 | 1,129 | `ui/AppNavigationRegistry.kt` |
| 40 | 1,129 | `domain/SalaryModelsAndEngine.kt` |
| 41 | 1,123 | `ui/SchoolViewModelTimetableAndLeaves.kt` |
| 42 | 1,108 | `ui/FeeStructureTab.kt` |
| 43 | 1,072 | `data/cloud/StudentsAndMarksCloudRepository.kt` |
| 44 | 1,064 | `domain/NameAliasAndSafeCrudEngine.kt` |
| 45 | 1,063 | `ui/EnquiryScreen.kt` |
| 46 | 1,055 | `ui/TransportStudentsTab.kt` |
| 47 | 1,047 | `ui/FeesAndRegisterViewModelExtensions.kt` |
| 48 | 1,043 | `ui/MarksEntryScreen.kt` |
| 49 | 1,039 | `ui/SchoolViewModel.kt` |
| 50 | 1,039 | `ui/RemarksPtmGateViewModelExtensions.kt` |
| 51 | 1,038 | `util/TimetablePdfGenerator.kt` |
| 52 | 1,032 | `ui/StudentProfileFeesAndGateTabs.kt` |
| 53 | 1,021 | `data/cloud/ExamsStockTransportRepository.kt` |
| 54 | 1,014 | `ui/FeeRegisterScreen.kt` |
| 55 | 1,014 | `data/cloud/RemarksPtmGateRepository.kt` |
| 56 | 1,010 | `util/StudentAttendancePdfGenerator.kt` |
| 57 | 1,007 | `ui/SalaryAdvancesAndDialogs.kt` |
| 58 | 1,000 | `domain/TodayHomeEngine.kt` |

---

## Part D — Completed Renames of All 87 `PhaseN...` / `PhaseS1...` Main Files & 35 Test Files (Completed in A1-2)

### Main Source Files (`app/src/main/java/com/example/`)

| # | Former `Phase*` File | New Topic File(s) | Renamed Classes / Objects / Functions | Status |
|---:|---|---|---|---|
| 1 | `ads/Phase16AdMobController.kt` | `ads/AdMobController.kt` | `Phase16AdMobController` -> `AdMobController` | DONE |
| 2 | `billing/Phase16PlayBillingManager.kt` | `billing/PlayBillingManager.kt` | `Phase16PlayBillingManager`, `Phase16PlayBillingCallbacks` -> `PlayBillingManager`, `PlayBillingCallbacks` | DONE |
| 3 | `data/cloud/Phase4Repository.kt` | `data/cloud/TeachersAndSetupRepository.kt` | `Phase4Repository`, `CloudPhase4Snapshot`, `observePhase4Data` -> `TeachersAndSetupRepository`, `CloudTeachersSetupSnapshot`, `observeTeachersAndSetupData` | DONE |
| 4 | `data/cloud/Phase6Repository.kt` | `data/cloud/LeavesAndSubstitutionsRepository.kt` | `Phase6Repository`, `CloudPhase6Snapshot`, `observePhase6Data` -> `LeavesAndSubstitutionsRepository`, `CloudLeavesSubsSnapshot`, `observeLeavesAndSubsData` | DONE |
| 5 | `data/cloud/Phase7Repository.kt` | `data/cloud/TeacherAttendanceAndScopeRepository.kt` | `Phase7Repository`, `CloudPhase7Snapshot`, `observePhase7Data` -> `TeacherAttendanceAndScopeRepository`, `CloudTeacherAttendanceSnapshot`, `observeTeacherAttendanceData` | DONE |
| 6 | `data/cloud/Phase8Repository.kt` | `data/cloud/StudentAttendanceRepository.kt` | `Phase8Repository`, `CloudPhase8Snapshot`, `observePhase8Data` -> `StudentAttendanceRepository`, `CloudStudentAttendanceSnapshot`, `observeStudentAttendanceData` | DONE |
| 7 | `data/cloud/Phase9Repository.kt` | `data/cloud/FeesRepository.kt` | `Phase9Repository`, `CloudPhase9Snapshot`, `observePhase9Data` -> `FeesRepository`, `CloudFeesSnapshot`, `observeFeesData` | DONE |
| 8 | `data/cloud/Phase10Repository.kt` | `data/cloud/CertificatesCashBookEnquiryRepository.kt` | `Phase10Repository`, `CloudPhase10Snapshot`, `observePhase10Data` -> `CertificatesCashBookEnquiryRepository`, `CloudCertificatesCashBookEnquirySnapshot`, `observeOfficeOpsData` | DONE |
| 9 | `data/cloud/Phase11Repository.kt` | `data/cloud/ExamsStockTransportRepository.kt` | `Phase11Repository`, `CloudPhase11Snapshot`, `observePhase11Data` -> `ExamsStockTransportRepository`, `CloudExamsStockTransportSnapshot`, `observeCampusOpsData` | DONE |
| 10 | `data/cloud/Phase12Repository.kt` | `data/cloud/SalaryRepository.kt` | `Phase12Repository`, `CloudPhase12Snapshot`, `observePhase12Data` -> `SalaryRepository`, `CloudSalarySnapshot`, `observeSalaryData` | DONE |
| 11 | `data/cloud/Phase14Repository.kt` | `data/cloud/SessionPromotionAndBackupRepository.kt` | `Phase14Repository`, `CloudPhase14Snapshot`, `observePhase14Data` -> `SessionPromotionAndBackupRepository`, `CloudSessionBackupSnapshot`, `observeSessionBackupData` | DONE |
| 12 | `data/cloud/Phase18Repository.kt` | `data/cloud/DiaryAndBirthdaysRepository.kt` | `Phase18Repository`, `CloudPhase18Snapshot`, `observePhase18Data` -> `DiaryAndBirthdaysRepository`, `CloudDiaryBirthdaysSnapshot`, `observeDiaryAndBirthdaysData` | DONE |
| 13 | `data/cloud/Phase19Repository.kt` | `data/cloud/RemarksPtmGateRepository.kt` | `Phase19Repository`, `CloudPhase19Snapshot`, `observePhase19Data` -> `RemarksPtmGateRepository`, `CloudRemarksPtmGateSnapshot`, `observeRemarksPtmGateData` | DONE |
| 14 | `domain/Phase4Models.kt` | `domain/TeacherSetupModels.kt` | `Phase4Validator` -> `TeacherSetupValidator` | DONE |
| 15 | `domain/Phase5TimetableModels.kt` | `domain/TimetableModelsAndEngine.kt` | `Phase5AccessEvaluator` -> `TimetableAccessEvaluator` | DONE |
| 16 | `domain/Phase6ModelsAndEngine.kt` | `domain/AutoGenLeaveAndSubEngine.kt` | `Phase6DateUtils`, `LocalPendingPhase6Edit`, `Phase6ConflictNotice`, `Phase6ConflictDetectionResult`, `Phase6AccessEvaluator` -> `LeaveSubDateUtils`, `LocalPendingLeaveSubEdit`, `LeaveSubConflictNotice`, `LeaveSubConflictDetectionResult`, `LeaveSubAccessEvaluator` | DONE |
| 17 | `domain/Phase7ModelsAndEngine.kt` | `domain/TeacherScopeWorkloadAttendanceEngine.kt` | `Phase7AccessEvaluator` -> `TeacherWorkloadAccessEvaluator` | DONE |
| 18 | `domain/Phase8ModelsAndEngine.kt` | `domain/StudentAttendanceModelsAndEngine.kt` | `Phase8AccessEvaluator` -> `StudentAttendanceAccessEvaluator` | DONE |
| 19 | `domain/Phase9ModelsAndEngine.kt` | `domain/FeeModels.kt`, `domain/FeeModelsAndEngine.kt`, `domain/FeeReportsAndDuesEngine.kt` | `Phase9AccessEvaluator` -> `FeeAccessEvaluator` | DONE |
| 20 | `domain/Phase10ModelsAndEngine.kt` | `domain/CertificatesCashBookEnquiryEngine.kt` | `Phase10AccessEvaluator` -> `OfficeOpsAccessEvaluator` | DONE |
| 21 | `domain/Phase11ModelsAndEngine.kt` | `domain/ExamsStockTransportEngine.kt`, `domain/StockModelsAndEngine.kt`, `domain/TransportModelsAndEngine.kt` | `Phase11AccessEvaluator` -> `CampusOpsAccessEvaluator` | DONE |
| 22 | `domain/Phase12ModelsAndEngine.kt` | `domain/SalaryModelsAndEngine.kt` | `Phase12AccessEvaluator` -> `SalaryAccessEvaluator` | DONE |
| 23 | `domain/Phase13TodayHomeEngine.kt` | `domain/TodayHomeEngine.kt` | `Phase13TodayHomeEngine` -> `TodayHomeEngine` | DONE |
| 24 | `domain/Phase14ModelsAndEngine.kt` | `domain/SessionPromotionImportBackupEngine.kt`, `domain/BulkStudentImportEngine.kt`, `domain/BackupZipEngine.kt` | `Phase14AccessEvaluator` -> `SessionBackupAccessEvaluator` | DONE |
| 25 | `domain/Phase16AdsModelsAndEngine.kt` | `domain/AdsModelsAndPolicyEngine.kt` | `Phase16AdsPolicyEngine` -> `AdsPolicyEngine` | DONE |
| 26 | `domain/Phase16BillingModels.kt` | `domain/BillingModels.kt` | `Phase16BillingConstants` -> `BillingConstants` | DONE |
| 27 | `domain/Phase17ResultAnalysisEngine.kt` | `domain/ResultAnalysisEngine.kt` | `Phase17ResultAnalysisEngine` -> `ResultAnalysisEngine` | DONE |
| 28 | `domain/Phase18DiaryAndBirthdayEngine.kt` | `domain/DiaryAndBirthdayEngine.kt` | `Phase18AccessEvaluator`, `Phase18DiaryAndBirthdayEngine` -> `DiaryBirthdayAccessEvaluator`, `DiaryAndBirthdayEngine` | DONE |
| 29 | `domain/Phase19RemarksPtmAndGateEngine.kt` | `domain/RemarksPtmAndGateEngine.kt` | `Phase19AccessEvaluator`, `Phase19RemarksPtmAndGateEngine`, `Phase19TodayGateSummary` -> `RemarksGateAccessEvaluator`, `RemarksPtmAndGateEngine`, `TodayGateSummary` | DONE |
| 30 | `ui/Phase6AutoGenerateDialogs.kt` | `ui/TimetableAutoGenerateDialogs.kt` | Topic composables | DONE |
| 31 | `ui/Phase6LeaveAndSubsScreen.kt` | `ui/LeaveAndSubstitutionsScreen.kt` | Topic composables | DONE |
| 32 | `ui/Phase7PendingMarksScreen.kt` | `ui/PendingMarksScreen.kt` | `PendingMarksScreen` | DONE |
| 33 | `ui/Phase7TeacherHomeSection.kt` | `ui/TeacherHomeSection.kt` | `TeacherHomeSection` | DONE |
| 34 | `ui/Phase7WorkloadAndAttendanceScreens.kt` | `ui/WorkloadAndTeacherAttendanceScreens.kt` | `WorkloadReportScreen`, `TeacherAttendanceScreen` | DONE |
| 35 | `ui/Phase8AttendanceCalendarAndReports.kt` | `ui/AttendanceCalendarAndReportsTabs.kt` | Topic composables | DONE |
| 36 | `ui/Phase8AttendanceDailyTab.kt` | `ui/AttendanceDailyTab.kt` | Topic composables | DONE |
| 37 | `ui/Phase8HomeSummaryCards.kt` | `ui/AttendanceHomeSummaryCards.kt` | Topic composables | DONE |
| 38 | `ui/Phase8StudentAttendanceScreen.kt` | `ui/StudentAttendanceScreen.kt` | `Phase8StudentAttendanceScreen` -> `StudentAttendanceScreen` | DONE |
| 39 | `ui/Phase9FeeCollectAndAccountTab.kt` | `ui/FeeCollectAndAccountTab.kt`, `ui/StudentFeeAccountSheet.kt`, `ui/FeePaymentReceiptDialog.kt` | Topic composables | DONE |
| 40 | `ui/Phase9FeeManagementScreen.kt` | `ui/FeeManagementScreen.kt` | `Phase9FeeManagementScreen` -> `FeeManagementScreen` | DONE |
| 41 | `ui/Phase9FeeReportsAndQueueTab.kt` | `ui/FeeReportsAndQueueTab.kt` | Topic composables | DONE |
| 42 | `ui/Phase9FeeStructureTab.kt` | `ui/FeeStructureTab.kt` | Topic composables | DONE |
| 43 | `ui/Phase9StudentRegisterScreen.kt` | `ui/StudentRegisterScreen.kt`, `ui/StudentRegisterDialogs.kt`, `ui/StudentRegisterRowAndFilters.kt` | `Phase9StudentRegisterScreen` -> `StudentRegisterScreen` | DONE |
| 44 | `ui/Phase9ViewModelExtensions.kt` | `ui/FeesAndRegisterViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 45 | `ui/Phase10CashBookScreen.kt` | `ui/CashBookScreen.kt` | `Phase10CashBookScreen` -> `CashBookScreen` | DONE |
| 46 | `ui/Phase10CertificatesScreen.kt` | `ui/CertificatesScreen.kt` | `Phase10CertificatesScreen` -> `CertificatesScreen` | DONE |
| 47 | `ui/Phase10EnquiryScreen.kt` | `ui/EnquiryScreen.kt` | `Phase10EnquiryScreen` -> `EnquiryScreen` | DONE |
| 48 | `ui/Phase10Labels.kt` | `ui/BilingualUiLabels.kt` | Bilingual label helper | DONE |
| 49 | `ui/Phase10ViewModelExtensions.kt` | `ui/CertificatesCashBookEnquiryViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 50 | `ui/Phase11ExamsScreen.kt` | `ui/ExamsScreen.kt` | `Phase11ExamsScreen` -> `ExamsScreen` | DONE |
| 51 | `ui/Phase11StockScreen.kt` | `ui/StockScreen.kt` | `Phase11StockScreen` -> `StockScreen` | DONE |
| 52 | `ui/Phase11TransportDuesTab.kt` | `ui/TransportDuesTab.kt` | Topic composables | DONE |
| 53 | `ui/Phase11TransportRouteEditorDialog.kt` | `ui/TransportRouteEditorDialog.kt` | Topic composables | DONE |
| 54 | `ui/Phase11TransportRoutesTab.kt` | `ui/TransportRoutesTab.kt` | Topic composables | DONE |
| 55 | `ui/Phase11TransportScreen.kt` | `ui/TransportScreen.kt` | `Phase11TransportScreen` -> `TransportScreen` | DONE |
| 56 | `ui/Phase11TransportStudentsTab.kt` | `ui/TransportStudentsTab.kt` | Topic composables | DONE |
| 57 | `ui/Phase11TransportVehiclesDialogs.kt` | `ui/TransportVehiclesDialogs.kt` | Topic composables | DONE |
| 58 | `ui/Phase11TransportVehiclesTab.kt` | `ui/TransportVehiclesTab.kt` | Topic composables | DONE |
| 59 | `ui/Phase11ViewModelExtensions.kt` | `ui/ExamsStockTransportViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 60 | `ui/Phase12SalaryScreen.kt` | `ui/SalaryScreen.kt`, `ui/SalarySheetTab.kt`, `ui/SalaryProfilesAndRulesTab.kt`, `ui/SalaryAdvancesAndDialogs.kt` | `Phase12SalaryScreen` -> `SalaryScreen` | DONE |
| 61 | `ui/Phase12ViewModelExtensions.kt` | `ui/SalaryViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 62 | `ui/Phase13TodayHomeComponents.kt` | `ui/TodayHomeComponents.kt` | `TodayHomeHeroSection`, `FirstTimeSetupGuideCard` | DONE |
| 63 | `ui/Phase14BackupExportScreen.kt` | `ui/BackupExportScreen.kt` | `Phase14BackupExportScreen` -> `BackupExportScreen` | DONE |
| 64 | `ui/Phase14BulkImportScreen.kt` | `ui/BulkStudentImportScreen.kt` | `Phase14BulkImportScreen` -> `BulkStudentImportScreen` | DONE |
| 65 | `ui/Phase14SessionPromotionScreen.kt` | `ui/SessionPromotionScreen.kt` | `Phase14SessionPromotionScreen` -> `SessionPromotionScreen` | DONE |
| 66 | `ui/Phase14ViewModelExtensions.kt` | `ui/SessionPromotionImportBackupViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 67 | `ui/Phase16AdsComponents.kt` | `ui/AdsComponents.kt` | `BottomSmartBannerAdStrip`, `ReportExportSponsorCard` | DONE |
| 68 | `ui/Phase16AdsState.kt` | `ui/AdsUiState.kt` | `Phase16AdsUiState` -> `AdsUiState` | DONE |
| 69 | `ui/Phase16SchoolSubscriptionScreen.kt` | `ui/SchoolSubscriptionScreen.kt` | `Phase16SchoolSubscriptionScreen` -> `SchoolSubscriptionScreen` | DONE |
| 70 | `ui/Phase17ResultAnalysisScreen.kt` | `ui/ResultAnalysisScreen.kt`, `ui/ResultAnalysisClassAndSubjectTabs.kt`, `ui/ResultAnalysisStudentDetailTab.kt` | `Phase17ResultAnalysisScreen` -> `ResultAnalysisScreen` | DONE |
| 71 | `ui/Phase17ViewModelExtensions.kt` | `ui/ResultAnalysisViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 72 | `ui/Phase18DiaryAndBirthdayScreens.kt` | `ui/ClassDiaryScreen.kt`, `ui/BirthdaysScreen.kt`, `ui/DiaryAndBirthdayDialogs.kt` | `Phase18ClassDiaryScreen`, `Phase18BirthdaysScreen` -> `ClassDiaryScreen`, `BirthdaysScreen` | DONE |
| 73 | `ui/Phase18ViewModelExtensions.kt` | `ui/DiaryAndBirthdayViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 74 | `ui/Phase19GateAndVisitorScreen.kt` | `ui/GateAndVisitorScreen.kt` | `Phase19GateAndVisitorScreen` -> `GateAndVisitorScreen` | DONE |
| 75 | `ui/Phase19RemarksAndPtmScreen.kt` | `ui/RemarksAndPtmScreen.kt`, `ui/StudentRemarksTab.kt`, `ui/ParentMeetingsTab.kt`, `ui/RemarksAndPtmDialogs.kt` | `Phase19RemarksAndPtmScreen` -> `RemarksAndPtmScreen` | DONE |
| 76 | `ui/Phase19ViewModelExtensions.kt` | `ui/RemarksPtmGateViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 77 | `ui/PhaseS1SignaturesScreen.kt` | `ui/SignaturesScreen.kt` | `PhaseS1SignaturesScreen` -> `SignaturesScreen` | DONE |
| 78 | `ui/PhaseS1SignatureViewModelExtensions.kt` | `ui/SignatureViewModelExtensions.kt` | `SchoolViewModel` extensions | DONE |
| 79 | `util/Phase7PdfGenerators.kt` | `util/TeacherWorkloadAndAttendancePdfGenerator.kt` | Top-level PDF helpers | DONE |
| 80 | `util/Phase9PdfGenerator.kt` | `util/FeeAndStudentPdfGenerator.kt` | `Phase9PdfGenerator` -> `FeeAndStudentPdfGenerator` | DONE |
| 81 | `util/Phase10PdfGenerator.kt` | `util/CertificatesAndCashBookPdfGenerator.kt` | `Phase10PdfGenerator` -> `CertificatesAndCashBookPdfGenerator` | DONE |
| 82 | `util/Phase11PdfGenerator.kt` | `util/ExamsStockTransportPdfGenerator.kt` | `Phase11PdfGenerator` -> `ExamsStockTransportPdfGenerator` | DONE |
| 83 | `util/Phase12PdfGenerator.kt` | `util/SalaryPdfGenerator.kt` | `Phase12PdfGenerator` -> `SalaryPdfGenerator` | DONE |
| 84 | `util/Phase14PdfGenerators.kt` | `util/SessionPromotionAndImportPdfGenerator.kt` | `Phase14PdfGenerators` -> `SessionPromotionAndImportPdfGenerator` | DONE |
| 85 | `util/Phase17PdfGenerator.kt` | `util/ResultAnalysisPdfGenerator.kt` | `Phase17PdfGenerator` -> `ResultAnalysisPdfGenerator` | DONE |
| 86 | `util/Phase18PdfGenerator.kt` | `util/DiaryAndBirthdayPdfGenerator.kt` | `Phase18PdfGenerator` -> `DiaryAndBirthdayPdfGenerator` | DONE |
| 87 | `util/Phase19PdfGenerator.kt` | `util/RemarksPtmGatePdfGenerator.kt` | `Phase19PdfGenerator` -> `RemarksPtmGatePdfGenerator` | DONE |

---

## Part E — Banner Ad Placement Allow-List (`AdBannerAllowList`)

Banner ads are controlled by ONE central allow-list (`com.example.domain.AdBannerAllowList` in `domain/AdsModelsAndPolicyEngine.kt`) and mounted in ONE central place (`WorkspaceShellScaffold.kt`, directly above the floating bottom bar respecting `LocalFloatingBottomBarClearance`).

**Allowed routes (strictly the 5 top-level tab hubs ONLY):**
1. `AppRoutes.ROUTE_DASHBOARD` (`dashboard` — Home) → `AdScreenSurface.TODAY_HOME`
2. `AppRoutes.ROUTE_SECTION_STUDENTS` (`section_students` — Students hub) → `AdScreenSurface.SECTION_STUDENTS`
3. `AppRoutes.ROUTE_SECTION_ACADEMICS` (`section_academics` — Academics hub) → `AdScreenSurface.SECTION_ACADEMICS`
4. `AppRoutes.ROUTE_SECTION_FINANCE` (`section_finance` — Finance & Ops hub) → `AdScreenSurface.SECTION_FINANCE`
5. `AppRoutes.ROUTE_SECTION_MANAGE` (`section_manage` — Manage hub) → `AdScreenSurface.SECTION_MANAGE`

**Strictly excluded (0 banners ever):**
- Schools & Classes (`schools`)
- School Plan / Billing (`phase16_school_subscription`)
- Settings & all 8 Settings group screens
- Forms / data entry (Student Register, Marks Entry, Attendance, Fees, Cash Book, Salary, Transport, Exams, Stock, Enquiry, Certificates, Diary, Birthdays, Remarks/PTM, Gate Pass, Teachers, Timetable, Reports)
- Sign-in, Email Verification, Organisation Picker / Create / Join, App Lock, Privacy & Terms, PDF previews, and modal dialogs.

**Rewarded ad-free card placement:**
- Mounted ONLY on `SchoolSubscriptionScreen.kt` (School Plan screen) under the FREE plan (hidden on paid plans and during the 7-day trial). Removed from `SchoolsScreen.kt` and `SettingsDataAndAccountGroups.kt`.

---

## Part F — Unified Student Lifecycle, Atomic Leaving & Post-Commit Hooks

### 1. Single Canonical "Is Active" Engine (`domain/StudentLifecycle.kt`)
Every screen, domain engine, PDF generator, and repository uses `StudentLifecycle` to determine student state — zero hand-written `status == "ACTIVE"` / `status == "LEFT"` checks exist outside `StudentLifecycle.kt` and `Entities.kt` (enforced by unit test):
- **`StudentLifecycle.isActive(student, ...)`**: true iff `status == "ACTIVE"`, not `LEFT`, not `ARCHIVED`, and has no non-cancelled Transfer Certificate (TC).
- **`StudentLifecycle.isActiveInSession(student, session, ...)`**: true iff `isActive` AND `student.session == session`. `SchoolPlanEngine.isStudentActiveInSession` delegates directly to this helper.
- **`StudentLifecycle.resolveStatusBadge(...)`**: produces the canonical chip for `StudentNameWithStatus` (`"TC issued · 06 Dec 2026"` / `"Left · 06 Dec 2026"` / `"Archived"`).
- **`StudentLifecycle.resolveBonafideMarker(...)`**: surfaces `"Bonafide issued · 06 Dec 2026"` on profiles without ever removing or deactivating the student.

### 2. One Atomic "Leave School" Step (`domain/StudentLeavingEngine.kt` + `data/cloud/StudentLeavingRepository.kt`)
Invoked when the Organisation Owner either **issues a TC** or **marks a student Left without TC** (mandatory reason, Owner-only):
- **Single Firestore `WriteBatch`** (or deterministic `<= 450`-op chunks with `leavingInProgress` resume flag):
  1. Updates student doc: `status = "LEFT"`, `leftDate`, `leftReason`, `leftTcNumber`, `leftTcIssuedAtMs`, `leftBy`, `leavingInProgress`, `usesTransport = false`, route/stop cleared, `transportEndMonth` capped at END of leaving month (preserving past unpaid transport dues while stopping future months), `transportHistorySnapshot`, and appended `leavingHistoryJson`.
  2. Creates TC document in `schoolCertificates` (when issuing TC) with offline-safe numbering and **computed** dues wording from `FeeCollectionEngine` (`"All school dues cleared"` ONLY when due == ₹0; `"Dues pending: ₹X"` otherwise).
  3. Soft-closes active `studentAuthorizedPickups` (`active = false`, `closedDateIso`, `closedReason = "Student left"` — never deleted).
  4. Cancels open/future `gatePasses` (`dateIso >= leftDateIso && status != "CANCELLED"` -> `status = "CANCELLED"`, `cancelReason = "Student left"`).
  5. Appends `auditLog` entry (`action = "studentLeft"`, plus `"tcProceedWithDues"` if Owner explicitly proceeded despite pending dues).
- **Owner-only TC Cancel & Re-admission**:
  - `planCancelTc` / `executeCancelTcPlan`: marks TC `CANCELLED` (never deleted, serial preserved), restores student to `ACTIVE`, appends `TC_CANCELLED` to `leavingHistoryJson`, does NOT silently restore transport or pickups, and surfaces `TcCancelChecklist` (`"Re-assign transport? Re-add pickup persons?"`).
  - `planReadmitLeftStudent` / `executeReadmitPlan`: restores student to `ACTIVE` in chosen session/class/section, preserves dues & history, and enforces `SchoolPlanEngine.canAddActiveChildren` BEFORE re-activating.

### 3. Post-Commit Hooks for Later Chapters (`domain/StudentLeavingHooks.kt`)
Executed in deterministic order via `LeavingSideEffects.executeAll(context)` **after** the Firestore batch commits. Hook failures are logged and surfaced via `FeedbackController` — they **never** roll back a committed leave:

| Order | Hook Interface | Default Implementation | Future Chapter Owner | Planned Responsibility |
|---:|---|---|---|---|
| 1 | `TransportQrTokenRevoker` | `NoOpTransportQrTokenRevoker` | Chapter 5 (Transport QR & Driver App) | Revoke student's boarding/deboarding QR secret token so old ID cards stop scanning immediately. |
| 2 | `ParentLinkAccessUpdater` | `NoOpParentLinkAccessUpdater` | Chapter 6 (Parent App Link) | Switch parent app child link to read-only archive mode (past receipts/reports readable, live attendance/diary/chat stopped). |
| 3 | `ChildSummaryDeactivator` | `NoOpChildSummaryDeactivator` | Chapter 6 (Parent Child Summary Doc) | Mark the parent-facing `childSummaries/{studentId}` projection inactive with `leftDate` and `tcNumber`. |

### 4. Read / Write Budget
- **New real-time listeners**: `0`
- **Reads per Leave action**: `0` extra reads when Gate module is already loaded; `2` single-field-index one-shot queries (`studentAuthorizedPickups` + `gatePasses` by `studentId`, typically 0–5 docs) if Gate tab was never opened.
- **Writes per Leave action**: `1` atomic `WriteBatch` containing `2 + TC(0/1) + activePickups + openFutureGatePasses + auditLog(1/2)` operations (typically `3–6` document writes).

---

## Part G — Extended Student Info (UDISE+), Offline Duplicate Guard & UDISE+ Export

Added in **TASK 1-KH** (`AppRoutes.ROUTE_UDISE_EXPORT` brings total routes to **49**; `organisations/{orgId}/studentInfo/{studentId}` brings collections to **75** while keeping `firestore.indexes.json` at `{"indexes": []}`):

- **Domain Models & Validators (`domain/StudentInfoModels.kt`)**: `StudentInfoRecord` (48 fields across 5 collapsible groups, reusing `StudentEntity` core/family/address/previousSchool/transport fields), `StudentInfoValidator` (stores ONLY 4-digit `aadhaarLast4` + `aadhaarOnFile`, never a full 12-digit Aadhaar; 12 mandatory UDISE+ completeness checks; PEN/APAAR/IFSC/pincode/email/TC date validators).
- **Offline Duplicate Detection (`domain/DuplicateStudentEngine.kt`)**: Zero-read, `< 100 ms` (at 3,000 students) in-memory matcher featuring Devanagari-to-Latin transliteration, phonetic normalization, Indian naming aliases (`Mohd`/`Mohammad`, etc.), 3 confidence tiers (`STRONG`, `POSSIBLE`, `WEAK`), sibling-safe mobile filtering, and two-tap confirmation (`ui/DuplicateStudentWarningDialog.kt`) wired into Student Register and Bulk Import.
- **On-Demand Cloud Layer (`data/cloud/StudentInfoCloudRepository.kt`, `ui/StudentInfoAndUdiseViewModelExtensions.kt`)**: Zero persistent `.snapshots()` listeners; lazy single-doc `.get()` on **Complete Info** tab (`ui/StudentProfileCompleteInfoTab.kt`) and bounded paginated `.whereEqualTo("schoolId", schoolId).limit(50)` + `startAfter` triggered strictly on-demand by `"UDISE+ incomplete"` filter in `StudentRegisterScreen` or upon opening `UdiseExportScreen`.
- **UDISE+ Export (`domain/UdiseExportEngine.kt`, `ui/UdiseExportScreen.kt`, `docs/UDISE_EXPORT_FORMAT.md`)**: Role-gated (`Owner` or `students` edit), flat editable column list with `aadhaarLast4` unchecked by default behind explicit DPDP confirmation dialog, validation issue list with direct `"Fix"` deep-links to `StudentProfileTab.COMPLETE_INFO`, and UTF-8 BOM CSV generated in chunks of `200` with cancellable determinate `LogoLoading`.
- **Strict Isolation**: Extended `studentInfo` fields NEVER sync into Parent `childSummaries`, WhatsApp templates, Student ID cards, fee receipts/marksheets, or Crashlytics/audit payloads.

---

## Part H — Privacy & DPDP Readiness (`ROUTE_PRIVACY_DATA_HUB` — TASK M6)

Added in **TASK M6** (`AppRoutes.ROUTE_PRIVACY_DATA_HUB` registered in `NavSection.MANAGE`; 5 new on-demand Firestore collections under `/organisations/{orgId}/` with **0 persistent `.snapshots()` listeners** and **0 Home-launch reads**; see `docs/PRIVACY_AND_DPDP.md` for full contract):

- **New Collections (all on-demand `.get()`, registered in `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS`)**:
  1. `privacyProfile/{schoolId}` — School privacy officer / DPO contacts, notice version, customizable notice copy, 12-category purpose overrides, and consent purpose templates (0 hard-coded legal periods).
  2. `retentionSettings/{schoolId}` — 11 data-category retention rules, all `KEEP` (OFF) by default; zero automatic deletion.
  3. `consentRecords/{studentId}` — Per-student purpose consent map with explicit withdrawal effects (`PARENT_APP`, `PHOTO_USE`, `WHATSAPP`, `GENERAL`, `TRANSPORT`), wired into `UnifiedStudentProfileScreen` (`StudentProfileTab.CONSENT`), `StudentRegisterScreen` (`"Consent pending"` filter & ID card photo suppression), `StudentRegisterDialogs` (non-blocking admission consent checklist), and `ChildSummaryEngine` (`suppressPhoto`).
  4. `dataRequests/{id}` — Data-principal request tracker (`ACCESS_COPY`, `CORRECTION`, `ERASURE`, `WITHDRAW_CONSENT`, `GRIEVANCE`, `OTHER`) with configurable due dates, overdue filtering, and deep links.
  5. `incidentLog/{id}` — Owner / Settings-Edit privacy & security incident register with editable response guidance and PDF export.
- **New M6 Files (all `<= 1,500` lines, zero `Phase*` names)**:
  - Domain: `domain/PrivacyDpdpModelsAndEngine.kt`, `domain/StudentDataCopyAndErasureEngine.kt`
  - Export: `util/PrivacyDpdpExportGenerator.kt` (HTML + A4 PDF Privacy Notice, Consent Forms PDF, Pending Consent PDF, Student Data Copy PDF + UTF-8 JSON, Incident Log PDF)
  - Data / ViewModel: `data/cloud/PrivacyDpdpRepository.kt`, `ui/PrivacyDpdpViewModelExtensions.kt`
  - UI: `ui/PrivacyAndDataHubScreen.kt` & `ui/PrivacyAndDataHubSecondaryTabs.kt` (5-tab DPDP hub + inline live view of `PrivacyAndTermsScreen`), `ui/PrivacyErasureWizardDialog.kt` (Owner-only Review & Erase wizard with `keepFeeLedgerAndReceipts` default ON, backup gate, dry-run preview, `ERASE` confirmation, resumable `WriteBatch <= 400`, counts-only `auditLog`), `ui/StudentProfileConsentTab.kt`
- **Zero-PII Verification**: Enforced by unit/architecture tests (`PrivacyDpdpEngineTest.kt`) verifying zero student/guardian PII reaches `AdMobController` / ads or `childSummaries`.


