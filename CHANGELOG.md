# Changelog — School Report Card (Main App, `com.vivek.schoolreportcard`)

---

## UI-M4 — Screen Batch 3 (All Remaining Screens), First-Run Checklist & Consistency Sweep
- **All Remaining Screens Migrated (52/52 — `docs/UI_SCREEN_STATUS.md`):**
  - **Transport:** Migrated `TransportScreen`, vehicles/routes/students/dues tabs, `TransportPlanComponents`, `TransportOnlyAppGuardScreen`, and split `ChooseTransportPlanScreen.kt` + `DriverLinkHealthCard.kt`.
  - **Staff, Timetable, Curriculum & Campus Ops:** Migrated `MembersScreen`, `TeachersAndAssignmentsScreen`, `TimetableScreen`, `CurriculumTrackerScreen`, `LeaveAndSubstitutionsScreen`, `SalaryScreen`, `LibraryHubAndCatalogScreen`, `LibraryCirculationAndReportsScreen`, `StockScreen` (+ issue/take/transfer/reports), `EnquiryScreen`, `GateAndVisitorScreen`, `CoScholasticScreen`, `SignaturesScreen`, and ID cards, splitting touched oversized files under `1,200` lines.
  - **Admin, Auth, Onboarding, Subscription & Legal:** Migrated `SessionPromotionScreen`, `BulkStudentImportScreen`, `BackupExportScreen`, `SchoolsScreen`, `AuthSignInScreen`, `OrgOnboardingScreens`, `TeacherProfileOnboardingScreen`, `SchoolSubscriptionScreen`, `FeePolicySettingsScreen`, `UdiseExportScreen`, `PrivacyAndTermsScreen`, `ParentLinkSelfTestScreen`, and `SettingsSecurityAndCrashCard`.
  - **First-Run Onboarding Checklist & Home Polish:** Added dismissible `HomeOnboardingChecklistCard` (`5` setup steps derived purely from `SchoolUiState`, auto-hides when complete, local `HomePrefsStore` dismiss persistence with zero Firestore writes) and split `HomeDailyWorkFeedCards.kt` + `TodayHomeRoleHeroSections.kt`.
- **Repo-Wide Token Sweep & Guards (`UiBatch3SweepM4Test.kt`):** Eliminated all remaining hardcoded `Color(0x...)` (`44 -> 0`), `RoundedCornerShape(N.dp)` (`219 -> 0`), `fontSize = N.sp` (`7 -> 0`), and `elevation = N.dp` (`10 -> 0`) across `ui/` (excluding `ui/theme/` and `ui/design/DesignTokens.kt`), while keeping `AlertDialog(` = `0`, language toggle strictly in Settings, and `firestore.rules` untouched (`137,658` B).

## UI-M3 — Chrome & Overlay Polish (Fixes A–D) + Screen Batch 2
- **Fixes A–D (Shell, Ads, Bottom Bar, Header & Modals):**
  - **Fix A:** Made banner ad region 100% transparent (removed surrounding fills/borders/scrims) and introduced `rememberScrollBottomPadding()` across scrolling screens so content scrolls cleanly under the transparent bar with `0.dp` wasted space when ads are hidden.
  - **Fix B:** Upgraded floating bottom navigation pill (`24.dp` radius, `64..72.dp` height, `6.dp` elevation, subtle active capsule, light haptic tick on tab switch only) with zero dark bottom scrim.
  - **Fix C:** Pinned compact top-right `PlanStatusBadge` (`>= 48.dp` touch target) beside `56.dp` school logo in `UniversalSchoolHeader` and `AppTopBar`.
  - **Fix D:** Prevented `AppDialog`, `GlassDialog`, and `AppBottomSheet` action bars from sticking to the bottom edge (`16.dp` margins + raised `FloatingActionBar`) and hid scroll dividers until `scrollState.value > 0`.
- **Screen Batch 2 Restyle & Splits (`< 1,200` lines each):**
  - **Marks, Exams & Result Analysis:** Restyled `ExamsScreen`, `ExamsDialogsAndTabs`, `MarksEntryScreen`, `PendingMarksScreen`, `MarksheetRegisterScreen`, `ReportsScreen`, `ResultAnalysisScreen`, `ResultAnalysisClassAndSubjectTabs`, and `ResultAnalysisStudentDetailTab`.
  - **Teacher Attendance, Workload & Calendar:** Restyled `WorkloadAndTeacherAttendanceScreens` and `AttendanceCalendarAndReportsTabs` with shared tokens and unified bottom clearance.
  - **Communication & Certificates:** Split `ClassDiaryTabsAndCards.kt` and `CertificatesRegisterSection.kt`; restyled `ClassDiaryScreen`, `RemarksAndPtmScreen`, `StudentRemarksTab`, `ParentMeetingsTab`, `DiaryAndBirthdayDialogs`, `BirthdaysScreen`, and `CertificatesScreen`.
  - **Fee Reports & Send Queue Split:** Split 1,850-line `FeeReportsAndQueueTab.kt` into `FeeReportsAndQueueTab.kt` (`951` lines) and `FeeSendQueueAndNoticesTab.kt` (`1,079` lines) with bilingual Hindi/English copy and design-system components while preserving all `NativeListAdCard` placements and test tags. Added UI-M3 verification suite in `UiBatch2AndChromeM3Test.kt`.

## UI-M2 — Screen Batch 1 (DPDP Dialogs, Students, Attendance, Fees & Cash Book)
- **Foundation Additions (`AppProgressAndFormatters.kt`):** Added `ProgressRing` (flat progress ring respecting reduce-motion & low-RAM), `rememberAnimatedCountUp`, `formatIndianRupees` (2-2-3 Indian grouping), and `formatIstDateDdMmmYyyy` (`Asia/Kolkata` `DD MMM YYYY`), plus `AppTopBar.backTestTag` and `FormField.fieldTestTag`.
- **Zero `AlertDialog(` Remaining (DPDP):** Migrated all 8 remaining raw `AlertDialog` usages across `PrivacyAndDataHubScreen`, `PrivacyAndDataHubSecondaryTabs`, `PrivacyErasureWizardDialog`, and `StudentProfileConsentTab` into `AppDialog` / `ConfirmDialog` with `FormField` validation; extracted dialogs into `PrivacyAndDataHubDialogs.kt` and `PrivacyRequestAndIncidentDialogs.kt`.
- **Students Batch (`StudentRegisterScreen`, `UnifiedStudentProfileScreen`, `StudentProfileAcademicTabs`, `StudentAddEditFormDialog`, `StudentRegisterFilterBar`):** Migrated Student Register & Profile shells to `ScreenScaffold`/`AppTopBar`/`OfflineBanner`, added `SkeletonList(5)`, first-8 stagger, `Avatar` + fee-due `StatusChip` (`formatIndianRupees`), Profile `FloatingActionBar`, destructive `ConfirmDialog` deletion/archive preview, and grouped Add/Edit form sections.
- **Attendance & Calendar Batch (`StudentAttendanceScreen`, `AttendanceDailyTab`, `AttendanceDailyComponents`, `AttendanceReportsTab`, `AttendanceCalendarAndReportsTabs`, `AttendanceTermSummaryTab`):** Added animated `AttendanceCountSummaryStrip`, 48 dp quick-status toggles + `AppBottomSheet` student chooser, monthly calendar `ProgressRing` + legend + day-detail `AppBottomSheet`, reports `StatCard`s, and split `TermAttendanceSummaryTab` (`< 1,200` lines each).
- **Fees & Cash Book Batch (`FeeManagementScreen`, `FeeCollectAndAccountTab`, `StudentFeeAccountSheet`, `FeePaymentReceiptDialog`, `FeeRegisterScreen`, `CashBookScreen`, `CashBookScreenTabs`, `CashBookClosingAndReportsTabs`, `CashBookDialogs`):** Unified shells, Indian currency & IST date formatting, `ProgressRing` fee progress, `FeeReceiptPreviewBottomSheet`, destructive cancel `AppDialog`s, `FeeRegisterScreen` `StatCard`s + `SkeletonList(4)`, and `CashBookAddEditEntryDialog` `AppBottomSheet` with `PaymentMode` icons and haptic/toast feedback. Added `UiBatch1M2Test.kt` (`0` regressions across all existing suites).

## UI-M1 — Main App UI Foundation (Design System, Feedback, Motion, Settings-Only Language & Plan Badge)
- **Design Tokens & Shared Components (`ui/design/`):** Added `DesignTokens` (4 dp spacing grid, corner radii, elevation, Hindi `1.4x` line-height scaling, WCAG AA semantic colors, motion policy respecting reduced motion and low-RAM devices) plus reusable components (`PrimaryButton`, `SecondaryButton`, `TextActionButton`, `DestructiveButton`, `FormField`, `StatusChip`, `InfoCard`, `StatCard`, `ActionCard`, `SectionHeader`, `ListItemRow`, `Avatar`, `AppTopBar`, `FloatingActionBar`, `ScreenScaffold`, `AppDialog`, `ConfirmDialog`, `AppBottomSheet`, `EmptyState`, `ErrorState`, `SkeletonBlock`, `SkeletonList`, `OfflineBanner`, `AppPullToRefreshBox`, `PlanStatusBadge`).
- **Unified Feedback & Haptics (`FeedbackHost`):** Mounted single-slot `FeedbackHost` at workspace root (`showSuccess`, `showError(retry)`, `showInfo`, `showUndo(5s)`) with TalkBack live regions and a persisted **Vibration feedback** toggle in Settings (default ON). Wired save-success & error feedback on Attendance, Fee Collection, Class Diary/Notices, and Student Add/Edit.
- **Language Toggle ONLY in Settings & Plan Badge:** Removed language toggles from all 18 non-Settings screens/top bars and initialized first-launch language from phone locale (`hi` -> Hindi, else English). Guarded the top-bar Plan badge on `isInitialized` so it never flickers before load.
- **High-Traffic Polish & Overlays:** Upgraded `GlassDialog`/`GlassSheet` to `28.dp` radius and `StickyGlassActionBar` to raised `20.dp` floating style; added `300 ms` fade+`24 dp` slide NavHost transitions; added grouped 6-section Home launcher, `OfflineBanner`, pull-to-refresh `"Updated just now"` caption, Settings Quick Preferences, and Members directory search bar; documented everything in `docs/UI_DESIGN_SYSTEM.md`.

## M17 — Parent-Facing Data Expansion (Bus Routes, Timetable, Calendar & 60-Entry Diary)
- **Public Bus Routes (`organisations/{orgId}/busRoutes/{busKey}`):** Added zero-PII ordered stop list (`<= 40` stops, scheduled `"HH:mm"` times, optional paired `lat`/`lng`), readable by linked guardians listed in `busViewers/{busKey}` (`get` only, never `list`, works on FREE and PAID buses) and Transport/Settings staff, with teardown-only deletion (`ORG_DELETE_SUBCOLLECTIONS` `96 -> 97`).
- **Additive `childSummaries` Fields:** Extended `transport` with optional child stop/shift fields (`stopId`, `pickupOrder`, `dropOrder`, `shift`, `pickupTime`, `dropTime`); added current-session class+section weekly `timetable` (zero teacher names/IDs/phones, zero substitutions); added upcoming `calendar` (`<= 20` items from IST today onward across holidays, half-working days, exams, and class/school PTMs, zero room/attendee PII); raised `diary` cap from `20` to `60` entries with M17 byte-cap trimming (`< 90,000 B` UTF-8).
- **Triggers & `busViewers` Coverage:** Added `BusRouteEngine` & `BusRoutePublisher` (debounced on route/stop edits, immediate clear on deactivation/deletion), `ChildSummaryM17Expansion` triggers (debounced on timetable/calendar/exam/PTM edits + max 1x/IST-day school calendar refresh), and verified `busViewers` publication for FREE/OVER_LIMIT/PAID buses including on `TRANSPORT_PLAN_CHANGE`.
- **Rules, Fixtures & Tests:** Added local rules helpers inside `busRoutes/{I}` (`N0..N5`) and `childSummaries/{I}` (`N6..N9`, `M8`, `M9`), keeping DB and Org scopes at `88 <= 100` (`totalFunctions = 349`, `strippedAst = 213,566 B <= 215,000 B`). Added `firestore.m17-parent-data.test.js`, `112` additive `ext.m17.*` differential probes (`2,637` total, `0` flips on all `2,525` existing probes), `M17ParentDataExpansionTest.kt`, and updated contracts/docs.

## M16 — Final Security Audit & Release-Readiness Pass
- **Teardown Integrity Fix:** Added missing `"feePolicy"`, `"childSummaries"`, and `"parentLinkCodes"` to `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS` (reaching 100% `96/96` org + `5/5` school subcollection parity with `firestore.rules`), and updated `OrgLifecycleAndTeardownRepository` to delete `subscription/current` directly (`get` + `delete`, bypassing `allow list: if false`).
- **Manifest, Backup & Transport Security:** Set `android:allowBackup="false"`, added explicit `<exclude>` rules for `sharedpref`, `database`, `file`, `root` in `backup_rules.xml` & `data_extraction_rules.xml`, and added `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`, system CAs only).
- **Logging, Index Errors & Stream Resilience:** Gated remaining `Log.*` calls behind `BuildConfig.DEBUG`, mapped `FAILED_PRECONDITION` to calm bilingual copy (`Ref: IDX-01` / `कोड: IDX-01`) with zero exposed Console URLs, and added per-slice `.catch` blocks inside multi-flow `combine(...)` streams.
- **Share Cache & Screenshot Protection:** Tightened `WhatsAppIntentLauncher.ensureFileInProviderCache` boundary validation + sanitized filenames + 24h stale cache pruning; added optional **Block Screenshots & Screen Recording** (`FLAG_SECURE`) toggle in Settings (default OFF).
- **Parser & CSV Formula Injection Hardening:** Added ZIP entry/byte bounds and traversal rejection in `BulkStudentImportEngine` and `PdfReportGenerator.buildBatchZipEntryName`, plus shared OWASP `CsvFormulaSanitizer` across all CSV exporters.
- **Verification & Docs:** Added `firestore.m16-security-audit.test.js`, `OrgDeleteSubcollectionsCompletenessTest.kt`, `ManifestPermissionAllowListTest.kt`, `SchemaForwardCompatTest.kt`, `M16SecurityAndHardeningTest.kt`, `scripts/run-all-checks.sh`, and release/Play/legal documentation under `/docs/`. Kept `firestore.rules` unchanged.

## M15 — Updated Free-Tier Ads Rules & Quick-Reward Opt-In Panel
- Unified interstitial frequency to a `10-minute` minimum gap on 4 natural-break triggers with no user-facing daily cap (and a silent code-only `100/day` safety cap).
- Added lifecycle-aware `60s` automatic banner refresh across the 8 allow-listed routes, reduced app-open (startup & background-resume) gap to `> 30 minutes` with `60s` interstitial cooldown, and introduced optional post-interstitial Quick-Reward ad-free opt-in panel (`30 min` default).

## M14 — Transport Plan (Per-Vehicle Bus/Van Slots & Manual Activation)
- Added 1 Free Bus + 1 Free Van manual allowance per school plus optional paid Bus (`Rs 99/mo`) and Van (`Rs 59/mo`) vehicle slots unlocking 2-minute GPS and ad-free Driver mode, published via `busSummaries` and managed on `transportPlan/current` & `transportPlanRequests/current`.

## M13 — `DRIVER` and `HELPER` Roles & Strict Transport Membership Gate
- Integrated `DRIVER` and `HELPER` into `OrgRole` and `firestore.rules` with fail-closed decoding and strict `members/{uid}` + `busSummaries/{busKey}` verification across all Transport backend paths, plus write-once TTL-ready `expireAt` timestamps on `childBusStatus` and `busTrips`.

## M12 — Transport Boarding Marks (`childBusStatus`) & Trip History (`busTrips`)
- Added backend rules, `busSummaries.childKeys` allow-list publication, Parent read of own child's daily boarding status, and Staff diagnostics views.

## M11 — Live Bus Location Backend (`busLive` & `busViewers`)
- Added transient `busLive/{busKey}` single-trip state and UID-only `busViewers/{busKey}` allowlists (`<= 240`), stop `lat`/`lng` publishing, and Staff "End stuck trip" controls.

## M10 — Transport Driver App Foundation (`busSummaries` & `driverLinkCodes`)
- Added one-time driver linking codes, privacy-filtered `busSummaries` publishing, and Transport card status controls.

## M8 / M9 — Parent App Summary Bridge (`childSummaries` & `parentLinkCodes`)
- Added Parent-facing student summary documents, instant triggers, and guardian link codes without exposing internal staff/finance/remarks collections.

## M4 – M7 — Rules Slimming, Privacy/DPDP & Student Lifecycle (`TC` / Leaving)
- Refactored `firestore.rules` under per-scope function limits (`RULES-SLIM-3`, `RULES-SLIM-4`: `88 <= 100` DB/Org functions).
- Delivered DPDP Privacy/Consent/Retention Governance (`M6`), atomic Student Leaving & TC issuance (`M7`), Universal Stock/Library/Curriculum/UDISE+ & Marksheet Register workflows (`M4–M5`).
