# UI Screen Migration Status — School Report Card (Main App)

Complete status inventory of every user-facing screen in `com.vivek.schoolreportcard` (`app/src/main/java/com/example/ui/`) against the shared Material 3 design system (`ui/design/*` + `ui/designsystem/*`).

- **Total screens tracked:** 53
- **Migrated:** 53 (100%)
- **Not migrated:** 0
- **Total modal dialogs & sheets audited (UI-M7):** 105 registered composables (`docs/UI_DIALOG_AUDIT.md`)
- **Single-scroller invariant:** 100% verified (0 nested `verticalScroll`/`LazyColumn` conflicts, runtime `ModalScrollInvariantGuard`)
- **Backdrop dim & edge-to-edge window:** 40% uniform black scrim (`MODAL_SCRIM_ALPHA = 0.40f`) via `ModalDialogBackdropLayout`, 24dp phone margins, 560dp tablet cap
- **Anti-speckle press feedback:** `CalmFlatPressIndication` repository-wide (0 `ripple(` calls in `ui/`, zero AGSL noise/grain)
- **Raw `AlertDialog(` count:** 0
- **Non-Settings language toggles:** 0
- **Token sweep (outside `ui/theme/` and `ui/design/DesignTokens.kt`):** `Color(0x...)` = 0, `RoundedCornerShape(N.dp)` = 0, `fontSize = N.sp` = 0, `elevation = N.dp` = 0
- **Consistency & polish sweep (UI-M6 / UI-M7):** Single-language UI copy (`docs/UI_STRING_CLEANUP.md`), IST date/12h-time & Indian rupee formatting, deduplicated single top bars across 23 screens, verified Light/Dark WCAG AA contrast & 320 dp bottom scroll clearance (`UiPolishSweepM6Test.kt`, `UiDialogStockAndScrimM7Test.kt`, `UiDialogAllRenderM7Test.kt`)

---

## 1. Shell, Home, Navigation & Auth

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Workspace Shell & Bottom Navigation | `WorkspaceShellScaffold.kt`, `WorkspaceNavHost.kt`, `QuickRewardOptInPanel.kt` | Migrated | UI-M1 / UI-M3 / UI-M5 |
| Home / Today Dashboard & First-Run Checklist | `DashboardScreen.kt`, `HomeOnboardingChecklistCard.kt`, `HomeModuleLauncherCard.kt`, `HomeDailyWorkComponents.kt`, `HomeDailyWorkFeedCards.kt`, `TodayHomeComponents.kt`, `TodayHomeRoleHeroSections.kt`, `HomeRoleSections.kt`, `TeacherHomeSection.kt`, `StudentDashboardSection.kt`, `AttendanceHomeSummaryCards.kt` | Migrated | UI-M1 / UI-M4 / UI-M5 |
| Section Launcher Home Pages | `SectionHomePages.kt` | Migrated | UI-M4 / UI-M5 |
| Sign-In / Auth | `AuthSignInScreen.kt` | Migrated | UI-M4 |
| Organisation Onboarding (Create / Join / Pending) | `OrgOnboardingScreens.kt`, `OrgJoinAndCreateForms.kt` | Migrated | UI-M4 |
| Teacher Profile Onboarding | `TeacherProfileOnboardingScreen.kt` | Migrated | UI-M4 |
| App Lock (Biometric / PIN) | `AppLockScreen.kt` | Migrated | UI-M1 / UI-M4 |
| Transport-Only Role Guard (Driver / Helper) | `TransportOnlyAppGuardScreen.kt` | Migrated | UI-M4 |

---

## 2. Students, Attendance & Records

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Student Register & Filters | `StudentRegisterScreen.kt`, `StudentRegisterFilterBar.kt`, `StudentRegisterRowAndFilters.kt`, `StudentRegisterDialogs.kt`, `StudentAddEditFormDialog.kt`, `StudentAddEditFormSections.kt` | Migrated | UI-M2 / UI-M5 |
| Unified Student Profile (Details, Attendance, Fees, Results, Consent) | `UnifiedStudentProfileScreen.kt`, `StudentProfileAcademicTabs.kt`, `StudentProfileCompleteInfoTab.kt`, `StudentProfileConsentTab.kt`, `StudentProfileFeesAndGateTabs.kt`, `StudentLeavingDialogs.kt` | Migrated | UI-M2 / UI-M4 |
| Student Attendance (Daily, Calendar, Reports, Term Summary) | `StudentAttendanceScreen.kt`, `AttendanceDailyTab.kt`, `AttendanceDailyComponents.kt`, `AttendanceCalendarAndReportsTabs.kt`, `AttendanceReportsTab.kt`, `AttendanceTermSummaryTab.kt` | Migrated | UI-M2 / UI-M3 |
| Student Documents & ID Cards | `StudentDocumentsUiComponents.kt`, `IdCardBatchPreviewComponents.kt`, `IdCardPrintAndSettingsComponents.kt` | Migrated | UI-M4 |
| Certificates (Bonafide, TC, Character & Register) | `CertificatesScreen.kt`, `CertificatesRegisterSection.kt` | Migrated | UI-M3 |
| Session Promotion | `SessionPromotionScreen.kt`, `SessionPromotionDialogsAndSummary.kt` | Migrated | UI-M4 |
| Bulk Student Import (Excel / CSV) | `BulkStudentImportScreen.kt` | Migrated | UI-M4 |
| UDISE+ Export | `UdiseExportScreen.kt` | Migrated | UI-M4 |

---

## 3. Academics, Exams, Timetable & Curriculum

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Exams & Assessment Structure | `ExamsScreen.kt`, `ExamsDialogsAndTabs.kt` | Migrated | UI-M3 |
| Marks Entry | `MarksEntryScreen.kt`, `MarksCsvImportDialog.kt` | Migrated | UI-M3 |
| Pending Marks | `PendingMarksScreen.kt` | Migrated | UI-M3 |
| Co-Scholastic Grades | `CoScholasticScreen.kt` | Migrated | UI-M4 |
| Marksheet Register | `MarksheetRegisterScreen.kt` | Migrated | UI-M3 |
| Reports & Report Card Generator | `ReportsScreen.kt` | Migrated | UI-M3 |
| Result Analysis (Class, Subject, Student, Broadsheet & Award List) | `ResultAnalysisScreen.kt`, `ResultAnalysisBroadsheetActions.kt`, `ResultAnalysisClassAndSubjectTabs.kt`, `ResultAnalysisStudentDetailTab.kt` | Migrated | UI-M3 / D5-A |
| Timetable (Grid, Periods, Print, Auto-Generate) | `TimetableScreen.kt`, `TimetableGridAndEditor.kt`, `PeriodStructureTab.kt`, `TimetableViewsAndPrint.kt`, `TimetablePrintAndFreePeriods.kt`, `TimetableAutoGenerateDialogs.kt`, `TimetableCellDialogs.kt` | Migrated | UI-M4 |
| Curriculum Tracker | `CurriculumTrackerScreen.kt`, `CurriculumPlansAndDetailTabs.kt` | Migrated | UI-M4 |
| Digital Signatures | `SignaturesScreen.kt`, `SignatureEditorComponents.kt` | Migrated | UI-M4 |

---

## 4. Finance, Fees, Cash Book & Salary

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Fee Management (Collect, Structures, Reports, Queue) | `FeeManagementScreen.kt`, `FeeCollectAndAccountTab.kt`, `FeePolicyCollectionComponents.kt`, `StudentFeeAccountSheet.kt`, `FeePaymentReceiptDialog.kt`, `FeeReportsAndQueueTab.kt`, `FeeSendQueueAndNoticesTab.kt` | Migrated | UI-M2 / UI-M3 |
| Fee Policy & Late-Fee Settings | `FeePolicySettingsScreen.kt` | Migrated | UI-M4 |
| Fee Register | `FeeRegisterScreen.kt` | Migrated | UI-M2 |
| Cash Book (Ledger, Closing, Reports, Dialogs) | `CashBookScreen.kt`, `CashBookScreenTabs.kt`, `CashBookClosingAndReportsTabs.kt`, `CashBookDialogs.kt` | Migrated | UI-M2 / UI-M5 |
| Staff Salary & Advances | `SalaryScreen.kt`, `SalarySheetTab.kt`, `SalaryProfilesAndRulesTab.kt`, `SalaryAdvancesAndDialogs.kt` | Migrated | UI-M4 |

---

## 5. Staff, Communication & Campus Operations

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Members, Invites & Role Permissions | `MembersScreen.kt`, `MembersInvitesAndDialogs.kt`, `MembersRoleAndApprovalDialogs.kt` | Migrated | UI-M1 / UI-M4 |
| Teachers & Subject Assignments | `TeachersAndAssignmentsScreen.kt`, `TeacherDetailEditDialog.kt` | Migrated | UI-M4 |
| Teacher Attendance & Workload | `WorkloadAndTeacherAttendanceScreens.kt` | Migrated | UI-M3 |
| Leave & Auto-Substitutions | `LeaveAndSubstitutionsScreen.kt`, `TeacherLeavesAndWorkloadViews.kt` | Migrated | UI-M4 |
| Class Diary & Homework | `ClassDiaryScreen.kt`, `ClassDiaryTabsAndCards.kt`, `DiaryAndBirthdayDialogs.kt` | Migrated | UI-M3 |
| Student Remarks & PTM | `RemarksAndPtmScreen.kt`, `StudentRemarksTab.kt`, `ParentMeetingsTab.kt`, `RemarksAndPtmDialogs.kt` | Migrated | UI-M3 |
| Birthdays | `BirthdaysScreen.kt` | Migrated | UI-M3 |
| Admission Enquiry Pipeline | `EnquiryScreen.kt` | Migrated | UI-M4 |
| Gate Pass & Visitors | `GateAndVisitorScreen.kt`, `GateRegisterAndVisitorTabs.kt` | Migrated | UI-M4 |
| Library (Hub, Catalog, Circulation & Reports) | `LibraryHubAndCatalogScreen.kt`, `LibraryCirculationAndReportsScreen.kt`, `LibraryDialogs.kt` | Migrated | UI-M4 |
| Universal Inventory / Stock | `StockScreen.kt`, `StockItemsAndManagersTab.kt`, `StockIssueAndSellScreen.kt`, `StockTakeAndTransferScreens.kt`, `StockReportsTab.kt` | Migrated | UI-M4 |

---

## 6. Transport

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Transport Hub (Vehicles, Routes, Students, Dues, Driver Link Health) | `TransportScreen.kt`, `TransportVehiclesTab.kt`, `TransportVehiclesDialogs.kt`, `TransportRoutesTab.kt`, `TransportRouteEditorDialog.kt`, `TransportStudentsTab.kt`, `TransportDuesTab.kt`, `DriverLinkHealthCard.kt`, `TransportPlanComponents.kt` | Migrated | UI-M4 |
| Choose Transport Plan (Per-Vehicle Slots) | `ChooseTransportPlanScreen.kt` | Migrated | UI-M4 |

---

## 7. Settings, Plans, Backup, Privacy & Parent Link

| Screen / Module | File(s) | Status | Batch |
|---|---|---|---|
| Settings (sole Language toggle + Appearance, Vibration, Security) | `SettingsScreen.kt`, `SettingsDataAndAccountGroups.kt`, `SettingsAcademicAndProfileGroups.kt`, `SettingsFeesAndExamsGroups.kt`, `SettingsSecurityAndCrashCard.kt`, `AppearanceSettingsCard.kt` | Migrated | UI-M1 / UI-M4 / UI-M5 |
| Schools Switcher & Multi-School Management | `SchoolsScreen.kt` | Migrated | UI-M4 |
| School Subscription & Plans | `SchoolSubscriptionScreen.kt`, `SchoolSubscriptionPlanCards.kt`, `SchoolPlanTransportAndRulesSection.kt`, `SchoolPlanUiComponents.kt` | Migrated | UI-M1 / UI-M4 / UI-M5 |
| Backup & Export | `BackupExportScreen.kt` | Migrated | UI-M4 |
| Privacy & DPDP Data Hub | `PrivacyAndDataHubScreen.kt`, `PrivacyAndDataHubSecondaryTabs.kt`, `PrivacyAndDataHubDialogs.kt`, `PrivacyRequestAndIncidentDialogs.kt`, `PrivacyErasureWizardDialog.kt` | Migrated | UI-M2 |
| Help & Legal (Consolidated Contact, Docs & Version) | `HelpAndLegalScreen.kt` | Migrated | UI-M5 |
| Privacy Policy & Terms | `PrivacyAndTermsScreen.kt` | Migrated | UI-M4 / UI-M5 |
| Parent Link Self-Test & Diagnostics | `ParentLinkSelfTestScreen.kt`, `ParentLinkSelfTestSections.kt`, `ParentBridgeComponents.kt` | Migrated | UI-M4 |
