# UI Design System — School Report Card (Main App)

Universal, calm, bilingual (Hindi + English) Material 3 UI foundation for `com.vivek.schoolreportcard`. No school name, colour, or logo is hard-coded anywhere; the system adapts automatically to Light and Dark themes, dynamic system fonts, Hindi line-height expansion, TalkBack, reduced motion, and low-RAM devices.

---

## 1. Design Tokens (`com.example.ui.design.DesignTokens`)

### Spacing (4 dp grid)
| Token | Value | Use |
|---|---|---|
| `Spacing.xs` | `4.dp` | Tight inline icon/caption gaps |
| `Spacing.sm` | `8.dp` | Adjacent button gap, compact row spacing |
| `Spacing.md` | `12.dp` | Card internal vertical stack, field-to-field gap |
| `Spacing.lg` | `16.dp` | Standard screen horizontal margin, card padding |
| `Spacing.xl` | `24.dp` | Section breaks, dialog padding |
| `Spacing.xxl` | `32.dp` | Hero / empty-state vertical breathing room |
| `Spacing.xxxl` | `48.dp` | Minimum interactive touch target (`minTouchTarget`) |

### Corner Radius
| Token | Value | Use |
|---|---|---|
| `Radius.card` | `16.dp` | `InfoCard`, `StatCard`, `ActionCard`, `ListItemRow` |
| `Radius.button` | `14.dp` | `PrimaryButton`, `SecondaryButton`, `DestructiveButton`, `FormField` |
| `Radius.chip` | `999.dp` | Pill-shaped `StatusChip`, `PlanStatusBadge` |
| `Radius.dialog` | `28.dp` | `AppDialog`, `ConfirmDialog`, `GlassDialog` |
| `Radius.sheet` | `28.dp` | `AppBottomSheet`, `GlassSheet` (top corners) |
| `Radius.floatingActionBar` | `20.dp` | `FloatingActionBar`, `StickyGlassActionBar` |

### Elevation
| Token | Value | Use |
|---|---|---|
| `Elevation.flat` | `0.dp` | Flat inline rows, backdrops |
| `Elevation.card` | `1.dp` | Standard elevated cards |
| `Elevation.sheet` | `3.dp` | Modal bottom sheets |
| `Elevation.floatingActionBar` | `6.dp` | Floating action bars, feedback banners |
| `Elevation.dialog` | `6.dp` | Centered dialogs |

### Type Scale (`sp`, scales with system font size)
- **Display**: `28.sp`
- **ScreenTitle**: `22.sp`
- **SectionTitle**: `18.sp`
- **Body**: `16.sp`
- **Caption**: `14.sp`
- **Label**: `12.sp`
- **Hindi legibility**: `DesignTokens.Type.scaledTextStyle(style, isHindi)` enforces a `1.4x` line height multiplier (`fontSize * 1.4f`) whenever Hindi labels are active so matras and conjuncts never clip.

### Semantic Status Tones (WCAG AA >= 4.5:1 in Light & Dark)
`StatusTone.SUCCESS` (green), `StatusTone.WARNING` (amber), `StatusTone.ERROR` (red), `StatusTone.INFO` (blue), `StatusTone.NEUTRAL` (slate), resolved via `semanticColorsFor(tone)`.

---

## 2. Shared Component Catalog (`com.example.ui.design.*`)

| Component | File | When to use |
|---|---|---|
| `PrimaryButton`, `SecondaryButton`, `TextActionButton`, `DestructiveButton` | `AppButtonsAndInputs.kt` | All primary, secondary, text, and destructive actions (`>= 48.dp` height, loading spinner, `0.97` press scale). |
| `FormField`, `focusFirstInvalidField` | `AppFormField.kt` | Text inputs needing inline red error validation, subtle horizontal error shake, optional `fieldTestTag`, and auto-focus on first invalid field. |
| `StatusChip`, `InfoCard`, `StatCard`, `ActionCard` | `AppCardsAndLists.kt` | Pill status badges, general content cards, Home KPI cards, and Home/section launcher tiles. |
| `SectionHeader`, `ListItemRow`, `Avatar` | `AppListComponents.kt` | Grouped section titles, `>= 48.dp` interactive list rows, and photo-or-initials circular avatars. |
| `AppTopBar`, `FloatingActionBar`, `ScreenScaffold` | `AppBarsAndScaffold.kt` | Standard screen shell with back arrow (`backTestTag`), optional `PlanStatusBadge`, notification/trailing actions (never a language toggle), and raised bottom action bar. |
| `AppDialog`, `ConfirmDialog`, `AppBottomSheet` | `AppDialogsAndSheets.kt` | Centered `28.dp` dialogs with floating action rows, destructive confirmations with consequence note, and `28.dp` drag-handle bottom sheets with nav-bar + IME insets. |
| `EmptyState`, `ErrorState`, `SkeletonBlock`, `SkeletonList`, `OfflineBanner`, `AppPullToRefreshBox` | `AppStatesAndRefresh.kt` | Calm empty states, plain-language errors with Retry + collapsible `More info` technical code, `1200 ms` shimmer skeletons, offline notice, and pull-to-refresh with `"Updated just now"`. |
| `ProgressRing`, `rememberAnimatedCountUp`, `formatIndianRupees`, `formatIstDateDdMmmYyyy` | `AppProgressAndFormatters.kt` | Circular attendance/progress ring with `reduceMotion` support, smooth summary count-up (`600 ms`), 2-2-3 Indian rupee formatting, and `Asia/Kolkata` `DD MMM YYYY` date formatting. |
| `PlanStatusBadge`, `formatPlanBadgeLabel`, `planBadgeTone` | `PlanBadge.kt` | Read-only subscription tier pill in top bar (hides before loaded; never displays child counts). |
| `FeedbackHost`, `FeedbackHostController`, `LocalAppFeedbackHost` | `FeedbackHost.kt`, `FeedbackHostController.kt` | Single root-mounted overlay host for success, error, info, and 5-second undo notifications. |

---

## 3. Feedback & Haptics Specification

Mounted once at the workspace root (`WorkspaceShellScaffold.kt`). Posting a new message immediately replaces any visible message so two banners never stack.

| API | Visual Placement | Duration | Action | Haptic (when Settings -> Vibration feedback is ON) | TalkBack |
|---|---|---|---|---|---|
| `showSuccess(text)` | Green top banner + 400 ms animated check | `3,000 ms` | Dismiss | Light tick (`TextHandleMove`) | `LiveRegionMode.Polite` |
| `showError(text, retry)` | Calm red top banner | `5,000 ms` | Optional `Retry` / `पुनः प्रयास करें` | Distinct error (`LongPress`) | `LiveRegionMode.Assertive` |
| `showInfo(text)` | Blue top banner | `3,000 ms` | Dismiss | None | `LiveRegionMode.Polite` |
| `showUndo(text, onUndo)` | Floating dark bar above bottom nav | `5,000 ms` | `Undo` / `वापस लें` | Light tick (`TextHandleMove`) | `LiveRegionMode.Assertive` |

---

## 4. Motion & Performance Rules

| Transition | Timing | Reduced Motion / Low-RAM Behavior |
|---|---|---|
| Screen navigation (`appScreenEnterTransition` / `ExitTransition`) | `300 ms` fade + `24 dp` subtle horizontal slide (`FastOutSlowIn`) | Plain `150 ms` fade, zero slide |
| Button / interactive card press (`rememberPressScale`) | `120 ms` to `0.97f` | Instant `1.0f` |
| List entrance stagger (`Modifier.staggerEnterOnce`) | First `8` items only, `40 ms` apart, `250 ms` fade+slide, once per appearance | Skipped completely on reduced motion or low-RAM (`ActivityManager.isLowRamDevice`) |
| Animated save check (`AnimatedCheckmark`) | `400 ms` stroke draw | Instant full checkmark |
| Skeleton shimmer (`SkeletonBlock`) | `1200 ms` linear gradient | Calm static tonal block on reduced motion or low-RAM |
| KPI count-up (`SUMMARY_COUNT_UP_MS`) | `600 ms` | Instant final value |

---

## 5. Mandatory Architecture Rules

1. **Language Toggle ONLY in Settings:**
   - First app launch selects Hindi if `Locale.getDefault().language == "hi"`, else English, and persists once in `OfflinePrefsStore`.
   - Zero screen top bars, drawers, headers, or inline cards outside `SettingsScreen` / `SettingsDataAndAccountGroups` may render a language toggle (`UiFoundationM1Test.languageToggle_existsOnlyInSettings_zeroNonSettingsUiFilesReferenceIt` enforces this automatically).
2. **Floating Bottom Action Bar:**
   - Every bottom save/submit bar (`FloatingActionBar` and upgraded `StickyGlassActionBar`) floats with `20.dp` rounded corners, `6.dp` elevation, `16.dp` horizontal/bottom margins, and `navigationBarsPadding() + imePadding()`. Never flush with the screen edge.
3. **Plan Badge:**
   - Reads existing `uiState.orgPlanStatus` (`OrgPlanStatusSnapshot`) gated on `uiState.isInitialized` so it never flickers or renders placeholders before load.
   - Displays concise tier/state label (`Free`/`Trial`/`Growth`/`Advance`/`Peak`/`Unlimited` and Hindi equivalents) with zero student counts; tapping opens `SchoolSubscriptionScreen`.
4. **Modal Callback Safety (Action First, Dismiss After — HOTFIX-M1):**
   - **Never read dismissed mutable state inside an action callback.** Always capture nullable Compose modal state into a local `val` (`val target = previewReceiptTarget; if (target != null) { ... }`) before passing it to dialogs, bottom sheets, or action lambdas.
   - **Action first, dismiss after:** Shared modal helpers (`AppDialog`, `ConfirmDialog`, `AppBottomSheet`, `GlassDialog`) route auto-dismiss actions through `invokeModalAction(...)` so primary/secondary action lambdas run **FIRST** and `onDismiss` / `onDismissRequest` runs **AFTER** (unless the caller explicitly passes `dismissBeforeAction = true`). Enforced statically by `FeeReceiptPreviewAndModalActionHotfixTest.staticGuard_noMutableTargetDoubleBangInsideModalActionLambdas`.

---

## 6. Screen Migration Checklist

### Migrated in UI-M1 (Foundation + High-Traffic Polish)
- [x] **Workspace Shell (`WorkspaceShellScaffold.kt`, `WorkspaceNavHost.kt`)** — Mounted `FeedbackHost` once at root; wired `300 ms` fade+24 dp slide NavHost transitions; removed language toggle from shell.
- [x] **Universal Header & Top Bars (`UniversalSchoolHeader.kt`, `CommonComponents.kt`, `GlassOverlays.kt`, `DenseLayoutComponents.kt`)** — Removed all top-bar language toggles; guarded Plan badge on `isInitialized`; upgraded `GlassDialog`/`GlassSheet` to `28.dp` radius and `StickyGlassActionBar` to floating `20.dp` card style.
- [x] **Dashboard / Home (`DashboardScreen.kt`, `HomeModuleLauncherCard.kt`)** — Grouped 6-section module launcher (Academics, Money, People, Communication, Transport, Settings), `OfflineBanner`, pull-to-refresh `"Updated just now"` / `"अभी अपडेट हुआ"`, first-8-item stagger, clean top bar with plan badge.
- [x] **Settings (`SettingsScreen.kt`, `SettingsDataAndAccountGroups.kt`)** — Sole home of Language selector (inline on top-level Settings + Appearance group), new persisted **Vibration feedback** switch (default ON), organized groups covering Account, Notifications/Feedback, Appearance, Security, Parent-link, About & Help.
- [x] **Members / Staff Directory (`MembersScreen.kt`)** — Added staff search bar (`members_search_input`) filtering by name/email/role alongside role filters and stable `LazyColumn` keys.
- [x] **App Lock (`AppLockScreen.kt`)** — Sign-out confirmation migrated from raw `AlertDialog` to `ConfirmDialog`.
- [x] **School Subscription (`SchoolSubscriptionScreen.kt`)** — Removed top-bar language toggle; migrated purchase confirmation from raw `AlertDialog` to `AppDialog`.
- [x] **4 Key Feedback Flows** — Attendance (`AttendanceDailyTab.kt`), Fee Collection (`FeeCollectAndAccountTab.kt`), Notices/Diary (`ClassDiaryScreen.kt`), and Student Add/Edit (`StudentRegisterDialogs.kt`) wired to `FeedbackHostController` for save success & error states.
- [x] **Language Toggle Cleanup Across 18 Module Screens** — Removed language toggles from `CertificatesScreen`, `SchoolSubscriptionScreen`, `BirthdaysScreen`, `CashBookScreen`, `GateAndVisitorScreen`, `TransportScreen`, `SessionPromotionScreen`, `ClassDiaryScreen`, `SalaryScreen`, `MarksheetRegisterScreen`, `FeeRegisterScreen`, `RemarksAndPtmScreen`, `ExamsScreen`, `EnquiryScreen`, `BackupExportScreen`, `ResultAnalysisScreen`, `BulkStudentImportScreen`, and `UniversalSchoolHeader`.

### Migrated in UI-M2 (Screen Batch 1: Students, Attendance, Fees & Cash Book, DPDP Dialogs)
- [x] **DPDP & Privacy (`PrivacyAndDataHubScreen.kt`, `PrivacyAndDataHubSecondaryTabs.kt`, `PrivacyAndDataHubDialogs.kt`, `PrivacyRequestAndIncidentDialogs.kt`, `PrivacyErasureWizardDialog.kt`, `StudentProfileConsentTab.kt`)** — Migrated every remaining `AlertDialog(` (`0` raw `AlertDialog(` remaining across `app/src/main/`) to `AppDialog` / `ConfirmDialog` / `AppBottomSheet`, `FormField`, `InfoCard`, `StatusChip`, `FeedbackHost`, and haptics.
- [x] **Students (`StudentRegisterScreen.kt`, `StudentRegisterFilterBar.kt`, `StudentRegisterRowAndFilters.kt`, `StudentRegisterDialogs.kt`, `StudentAddEditFormDialog.kt`, `UnifiedStudentProfileScreen.kt`, `StudentProfileAcademicTabs.kt`)** — `ScreenScaffold` + `AppTopBar`, search + class/section filter chips, `Avatar` + fee-due `StatusChip` + Indian rupee formatting + IST dates + first-8-item stagger + skeleton/empty state, sectioned Profile with `FloatingActionBar`, consequence-stating delete `ConfirmDialog`, and sectioned Add/Edit form with inline `FormField` validation & `focusFirstInvalidField`.
- [x] **Student Attendance (`StudentAttendanceScreen.kt`, `AttendanceDailyTab.kt`, `AttendanceDailyComponents.kt`, `AttendanceCalendarAndReportsTabs.kt`, `AttendanceReportsTab.kt`, `AttendanceTermSummaryTab.kt`)** — `ScreenScaffold`, 3-column summary strip (`AttendanceCountSummaryStrip`) with `rememberAnimatedCountUp` and `ProgressRing`, P/A/L/H/Lv semantic `StatusChip` indicators, `AppBottomSheet` status chooser (`AttendanceStudentChooserSheet`), floating save `FloatingActionBar`, split reports & term-summary tabs (`AttendanceReportsTab.kt`, `AttendanceTermSummaryTab.kt`).
- [x] **Fees, Fee Register & Cash Book (`FeeManagementScreen.kt`, `FeeCollectAndAccountTab.kt`, `FeePolicyCollectionComponents.kt`, `StudentFeeAccountSheet.kt`, `FeePaymentReceiptDialog.kt`, `FeeRegisterScreen.kt`, `CashBookScreen.kt`, `CashBookScreenTabs.kt`, `CashBookClosingAndReportsTabs.kt`, `CashBookDialogs.kt`)** — `ScreenScaffold` + `PlanStatusBadge`, Indian rupee & IST date formatters across receipts/ledgers/summaries, `FeeReceiptPreviewBottomSheet`, `AppDialog` receipt cancellation with consequence box & inline reason validation, `CashBookAddEditEntryDialog` migrated to `AppBottomSheet`, split Cash Book Closing & Reports tabs (`CashBookClosingAndReportsTabs.kt`). `FeeReportsAndQueueTab.kt` (1,849 lines) left untouched as planned.

### Migrated in UI-M3 (Ad & Chrome Fixes A–D + Screen Batch 2)
- [x] **Fixes A–D (Shared Shell, Chrome, Dialogs & Sheets):**
  - **Fix A — 100% Transparent Ad Overlay & Scroll Clearance (`AdaptiveAdBanner.kt`, `WorkspaceShellScaffold.kt`, `GlassOverlays.kt`):** Removed all containers/fills/scrims around the adaptive ad banner; introduced `rememberScrollBottomPadding()` reading `LocalBottomAdClearance` + floating bar clearance + `16.dp` breathing gap (`0.dp` extra height when paid/suppressed).
  - **Fix B — Modern Floating Bottom Bar (`GlassOverlays.kt`, `WorkspaceShellScaffold.kt`):** Removed bottom scrim (`Brush.verticalGradient`), tightened floating pill height (`64..72.dp`), `24.dp` radius, `6.dp` elevation, crisp `outlineVariant` border, subtle pill active indicator, and light haptic tick (`HapticFeedbackType.TextHandleMove`) only when switching tabs.
  - **Fix C — Compact Top-Right Plan Badge & Clean Header (`AppBarsAndScaffold.kt`, `PlanBadge.kt`, `UniversalSchoolHeader.kt`):** Pinned compact pill `PlanStatusBadge` in top-right corner with `>= 48.dp` accessible tap zone, preserved `56.dp` rounded-square logo beside school name/subtitle, zero secondary badge strip.
  - **Fix D — Modals Clear of Bottom Edge (`AppDialogsAndSheets.kt`, `GlassOverlays.kt`, `StudentRegisterDialogs.kt`):** Centered `AppDialog`/`GlassDialog` with `16.dp` horizontal/`24.dp` vertical margins, `imePadding()`, raised `FloatingActionBar` bottom padding (`16.dp`), and top scroll divider rendered strictly when `scrollState.value > 0`.
- [x] **E1: Marks, Exams & Result Analysis (`ExamsScreen.kt`, `ExamsDialogsAndTabs.kt`, `MarksEntryScreen.kt`, `PendingMarksScreen.kt`, `MarksheetRegisterScreen.kt`, `ReportsScreen.kt`, `ResultAnalysisScreen.kt`, `ResultAnalysisClassAndSubjectTabs.kt`, `ResultAnalysisStudentDetailTab.kt`)** — Upgraded to `ui/design/*` buttons, `InfoCard` / `StatCard` / `StatusChip` / `DesignEmptyState`, `48.dp` targets, `rememberScrollBottomPadding()`.
- [x] **E2: Teacher Attendance, Workload & School Calendar (`WorkloadAndTeacherAttendanceScreens.kt`, `AttendanceCalendarAndReportsTabs.kt`)** — Restyled cards/chips/buttons/KPIs and switched to `rememberScrollBottomPadding()`.
- [x] **E3: Communication & Certificates (`ClassDiaryScreen.kt`, `ClassDiaryTabsAndCards.kt`, `RemarksAndPtmScreen.kt`, `StudentRemarksTab.kt`, `ParentMeetingsTab.kt`, `DiaryAndBirthdayDialogs.kt`, `BirthdaysScreen.kt`, `CertificatesScreen.kt`, `CertificatesRegisterSection.kt`)** — Split Class Diary tabs/cards and Certificate Register into separate `< 1,200`-line files; unified cards, chips, buttons, semantic alerts, and `rememberScrollBottomPadding()`.
- [x] **E4: Fee Reports & Send Queue Split (`FeeReportsAndQueueTab.kt`, `FeeSendQueueAndNoticesTab.kt`)** — Split 1,850-line file into `FeeReportsAndQueueTab.kt` (`FeeReportsTab`, 951 lines) and `FeeSendQueueAndNoticesTab.kt` (`FeeSendQueueAndNoticesTab`, 1,079 lines) with full Hindi + English copy, `InfoCard`/`StatusChip`/`PrimaryButton`/`SecondaryButton`/`DesignEmptyState`, preserving all `NativeListAdCard` interleaving and tags.

### Migrated in UI-M4 (Screen Batch 3, First-Run Checklist & Consistency Sweep)
- [x] **Transport (`TransportScreen.kt`, `TransportVehiclesTab.kt`, `TransportVehiclesDialogs.kt`, `TransportRoutesTab.kt`, `TransportRouteEditorDialog.kt`, `TransportStudentsTab.kt`, `TransportDuesTab.kt`, `TransportPlanComponents.kt`, `ChooseTransportPlanScreen.kt`, `DriverLinkHealthCard.kt`, `TransportOnlyAppGuardScreen.kt`)** — Extracted `ChooseTransportPlanScreen` and `DriverLinkHealthCard`; tokenized vehicle/route/stop/student/dues tabs with `StatusChip` (Active/Free/Over-limit), `ConfirmDialog` driver actions, and `rememberScrollBottomPadding()`.
- [x] **Staff, Timetable, Curriculum & Campus Ops (`MembersScreen.kt`, `MembersInvitesAndDialogs.kt`, `TeachersAndAssignmentsScreen.kt`, `TeacherDetailEditDialog.kt`, `TimetableScreen.kt`, `TimetableGridAndEditor.kt`, `TimetablePrintAndFreePeriods.kt`, `PeriodStructureTab.kt`, `CurriculumTrackerScreen.kt`, `CurriculumPlansAndDetailTabs.kt`, `LeaveAndSubstitutionsScreen.kt`, `TeacherLeavesAndWorkloadViews.kt`, `SalaryScreen.kt`, `LibraryHubAndCatalogScreen.kt`, `LibraryCirculationAndReportsScreen.kt`, `StockScreen.kt`, `EnquiryScreen.kt`, `GateAndVisitorScreen.kt`, `GateRegisterAndVisitorTabs.kt`, `CoScholasticScreen.kt`, `SignaturesScreen.kt`, `SignatureEditorComponents.kt`, `IdCardBatchPreviewComponents.kt`)** — Split oversized files under `1,200` lines; unified period chips, `ProgressRing` curriculum bars, enquiry status pipelines, `DesignEmptyState`, `OfflineBanner`, and shared bottom clearance.
- [x] **Admin, Auth, Onboarding, Subscription & Legal (`SessionPromotionScreen.kt`, `SessionPromotionDialogsAndSummary.kt`, `BulkStudentImportScreen.kt`, `BackupExportScreen.kt`, `SchoolsScreen.kt`, `AuthSignInScreen.kt`, `OrgOnboardingScreens.kt`, `OrgJoinAndCreateForms.kt`, `TeacherProfileOnboardingScreen.kt`, `SchoolSubscriptionScreen.kt`, `SchoolSubscriptionPlanCards.kt`, `FeePolicySettingsScreen.kt`, `UdiseExportScreen.kt`, `PrivacyAndTermsScreen.kt`, `ParentLinkSelfTestScreen.kt`, `ParentLinkSelfTestSections.kt`, `SettingsSecurityAndCrashCard.kt`)** — Standardized import stepper, read-only highlighted tier cards, `FeedbackHost` backup/export messaging, and unified forms/cards.
- [x] **First-Run Onboarding Checklist (`HomeOnboardingChecklistCard.kt`, `HomeLocalPrefsStore.kt`, `DashboardScreen.kt`) & Home Polish (`HomeDailyWorkFeedCards.kt`, `TodayHomeRoleHeroSections.kt`, `HomeRoleSections.kt`, `TeacherHomeSection.kt`, `StudentDashboardSection.kt`, `AttendanceHomeSummaryCards.kt`, `SectionHomePages.kt`)** — Added dismissible 5-step Owner/Admin checklist card on Home (`ADD_LOGO`, `ADD_CLASSES`, `ADD_STUDENTS`, `SET_FEE_STRUCTURE`, `INVITE_STAFF`) derived purely from `SchoolUiState` (shows only undone items, auto-hides when complete, persists dismiss locally with zero Firestore writes).
- [x] **Repo-Wide Token Consistency Sweep** — Reduced ad-hoc tokens across `app/src/main/java/com/example/ui/` (excluding `ui/theme/` and `ui/design/DesignTokens.kt`) to zero: `Color(0x...)` `44 -> 0`, `RoundedCornerShape(N.dp)` `219 -> 0`, `fontSize = N.sp` `7 -> 0`, `elevation = N.dp` `10 -> 0`. See `docs/UI_SCREEN_STATUS.md` for the full 53-screen inventory.

### Polished in UI-M5 (Owner Screenshot Fixes A–H)
- [x] **A — 100% Transparent Ad, Bottom Bar, Tab Strip & Top Bar Surroundings (`DenseLayoutComponents.kt`, `AppBarsAndScaffold.kt`, `GlassBars.kt`, `SalaryScreen.kt`, `TransportScreen.kt`, `FeeRegisterScreen.kt`):** Removed remaining opaque/tinted background bands and clip wrappers around ads, floating bottom bars, tab strips, and top bars. Content scrolls cleanly underneath with `rememberScrollBottomPadding()` and zero gradient brushes (`Ui4MainAppGrainAdAndContrastTest` green).
- [x] **B — Clean Single-Surface Short Dialogs (`AppDialogsAndSheets.kt`, `GlassOverlays.kt`):** `AppDialog`, `ConfirmDialog`, and `GlassDialog` render ONE `28.dp` surface (`24.dp` internal padding, `24.dp` side margins, `560.dp` max width, 36% dim backdrop) with a plain right-aligned `Row` for actions (no nested `FloatingActionBar`, no double box/border).
- [x] **C — Long Form Modals & Material 3 Date Picker (`AppDatePickerField.kt`, `StudentAddEditFormDialog.kt`, `StudentAddEditFormSections.kt`, `CashBookDialogs.kt`, `EnquiryScreen.kt`, `StudentLeavingDialogs.kt`):** Split Student Add/Edit form under `1,200` lines, removed nested card-in-card `InfoCard` boxes, made long modal action rows transparent overlays with `1.dp` top divider shown only while scrolling (`scrollState.value > 0 && canScrollForward`), and introduced `AppDatePickerField` displaying localized selected-language dates (`"15 दिसंबर 2026"` / `"15 Dec 2026"`) via Material 3 `DatePickerDialog` while storing canonical `yyyy-MM-dd`.
- [x] **D — Compact Cash Book Bar, Tab Hint & High-Contrast Free Badge (`CashBookScreen.kt`, `CashBookScreenTabs.kt`, `PlanBadge.kt`, `UniversalSchoolHeader.kt`):** Compacted Cash Book bottom bar to a single transparent row (`<= 72.dp`: balance chip + Add Expense + Other Income), moved Audit Log into `AppTopBar`, added non-gradient chevron overflow hint (`tab_strip_more_hint`) on scrollable tabs, and elevated Free/default `PlanStatusBadge` & `OwnerHeaderPlanChip` contrast to `secondaryContainer`/`onSecondaryContainer`.
- [x] **E — Clean Management & Consolidated Help Screen (`HelpAndLegalScreen.kt`, `SectionHomePages.kt`, `PrivacyAndTermsScreen.kt`, `SettingsScreen.kt`):** Removed duplicate school header, `"School Report Card + email"` card, and scattered Legal rows from Management; moved `"अभिभावक-लिंक जाँच"` under Owner/Admin-only `"जाँच और औज़ार"`; added single `"सहायता"` (`Help`) entry opening consolidated `HelpAndLegalScreen` (sole home of support email, Privacy Policy, Terms of Service, Account Deletion, and App version) while hiding unconfigured `"[YOUR_HOST_DOMAIN]"` placeholder links.
- [x] **F & G — Redesigned School Plan Screen & Embedded Transport Calculator (`SchoolSubscriptionScreen.kt`, `SchoolSubscriptionPlanCards.kt`, `SchoolPlanTransportAndRulesSection.kt`):** Added `ProgressRing` current plan usage card (`"1 / 200"`), segmented `"मासिक | सालाना"` billing selector (showing `"2 महीने मुफ़्त"` and savings strictly on Yearly, never Monthly), highlighted current tier (`2.dp` primary outline, zero gradients), embedded live Transport GPS calculator (`1` free bus + `1` free van without GPS/with ads; paid bus `₹99`/van `₹59` incl. GST via `TransportPlanPricingConfig`), expandable `"सरल नियम"` (note: CA/lawyer review recommended before public launch) + Terms link, `FeedbackHost` status/errors, and single-surface `ConfirmDialog` confirmations.
- [x] **H — Single Post-Ad Reward Dialog (`QuickRewardOptInPanel.kt`, `WorkspaceShellScaffold.kt`, `AdsComponents.kt`, `AdSettingsAndSubscriptionCards.kt`, `SchoolViewModelAdsAndBilling.kt`):** Removed the 4-step rewarded ad-free ladder and all in-screen `"विज्ञापन हटाएँ"` buttons/chips. Ad-free video opt-in now appears exclusively in the centered single-surface post-interstitial `QuickRewardOptInPanel` dialog (with optional single-line remaining time inside that dialog only).

### Polished in UI-M6 (Consistency & Polish Sweep A–I)
- [x] **A — One Language at a Time (`docs/UI_STRING_CLEANUP.md`):** Removed mixed Hindi+English glosses (`"Hindi (English)"`, `"English / हिंदी"`) across `ui/` and `strings.xml`; enforced via `UiPolishSweepM6Test` with an explicit statutory/technical acronym allow-list.
- [x] **B — Localized Dates, Indian Rupee Formatting & IST 12h Times (`AppProgressAndFormatters.kt`):** Added `formatIstDateLocalized`, `formatIstMonthYear`, `formatIstTimeHhMm12h`, and `formatIstDateTime` alongside `formatIstDateDdMmmYyyy` and `formatIndianRupees`; removed remaining `SimpleDateFormat` UI usages and raw `"YYYY-MM-DD"` messages.
- [x] **C — Empty States, Loading, Errors & Offline Banner:** Preserved consistent `EmptyState`, `SkeletonBlock`/`SkeletonList`, `ErrorState` with Retry, and `OfflineBanner` across screens.
- [x] **D — Single Primary Action Hierarchy (`>= 48.dp`, `>= 8.dp` gap):** Maximum 1 filled `PrimaryButton` per visible card/row/sheet; multi-button alternatives remain secondary or text buttons (`OrgOnboardingScreens`, `ParentBridgeComponents`, `StudentProfileAcademicTabs`, `PrivacyAndDataHubSecondaryTabs` verified mutually exclusive).
- [x] **E — One Top Bar, No Double Headers:** Cleared redundant `activeSchool.name` top-bar subtitles across 23 module screens so module context never duplicates the school header.
- [x] **F — Scrolling Bottom Clearance:** Added missing `rememberScrollBottomPadding()` on `AttendanceTermSummaryTab` and `AttendanceReportsTab`; verified bottom scroll clearance at `320.dp` on `ExamsScreen`, `ReportsScreen`, `CashBookScreen`, `ChooseTransportPlanScreen`, and `StudentRegisterScreen`.
- [x] **G — WCAG AA Light & Dark Contrast Audit:** Verified text tokens (`>= 4.5:1`), interactive outlines (`>= 3.0:1`), and all 5 `StatusTone` palettes (`content`/`container` and `onSolid`/`solid` `>= 4.5:1`) in Light & Dark themes.
- [x] **H — Reduced Motion & Single-Slot Feedback:** Verified `MotionPolicy` (`reduceMotion`, `isLowRamDevice`, 8-item stagger cap) and non-stacking `FeedbackHostController` with Settings-gated `LocalHapticsEnabled`.

---

## 7. Standard Action-Verb Glossary (Selected Language Only)

Use these exact action labels across `PrimaryButton`, `SecondaryButton`, `ConfirmDialog`, and `AppBottomSheet` so every screen speaks with one consistent voice:

| Action | English (`isHindi = false`) | Hindi (`isHindi = true`) | Component Variant |
|---|---|---|---|
| Add / Create | `Add` / `Create` | `जोड़ें` / `बनाएँ` | `PrimaryButton` |
| Save / Update | `Save` | `सहेजें` | `PrimaryButton` |
| Edit | `Edit` | `संपादित करें` | `SecondaryButton` / `TextActionButton` |
| Confirm | `Confirm` | `पुष्टि करें` | `PrimaryButton` |
| Delete / Remove | `Delete` / `Remove` | `हटाएँ` | `DestructiveButton` / `ConfirmDialog(destructive = true)` |
| Cancel / Dismiss | `Cancel` / `Close` | `रद्द करें` / `बंद करें` | `TextActionButton` / `SecondaryButton` |
| Print | `Print` | `प्रिंट करें` | `PrimaryButton` or `SecondaryButton` |
| Share | `Share` | `साझा करें` | `SecondaryButton` |
| Export (PDF/CSV/ZIP) | `Export PDF` / `Export CSV` | `PDF निर्यात करें` / `CSV निर्यात करें` | `SecondaryButton` |
| Retry | `Retry` | `पुनः प्रयास करें` | `PrimaryButton` / `TextActionButton` |

---

## 8. Modal Dialog & Sheet Architecture (UI-M7: Single-Scroller Invariant & Anti-Speckle Press Feedback)

All modal dialogs and bottom sheets in the application conform to strict architectural invariants enforced across 105 registered dialogs:

### A) The Single-Scroller Invariant
- **Invariant**: Every dialog or sheet MUST have at most **ONE** vertical scroller.
- **Form Modals**: Wrapped in a single `Column(Modifier.verticalScroll())` with pinned header and overlaid action row.
- **List Modals**: Use `lazyContent: (LazyListScope.() -> Unit)? = null` on `GlassDialog`, `AppDialog`, `GlassSheet`, and `AppBottomSheet`. The dialog surface pins header and action row, while `LazyColumn` spans the viewport.
- **Forbidden**: Never nest a `LazyColumn` inside `content: @Composable ColumnScope.() -> Unit`.
- **Runtime Guard**: `ModalScrollInvariantGuard` monitors nested scroll events in `DEBUG` builds, logging an error and incrementing a test violation counter if nested vertical scrollers are detected.

### B) Edge-to-Edge 40% Scrim Backdrop
- **Transparent Cutout Window**: Unified via `ConfigureModalDialogWindow` (clears platform dim, sets `MATCH_PARENT`, `TRANSPARENT`, and cutout short-edges mode).
- **Uniform Scrim**: `ModalDialogBackdropLayout` renders full-bleed `Color.Black.copy(alpha = 0.40f)` (`MODAL_SCRIM_ALPHA = 0.40f`).
- **Responsive Sizing**: `24.dp` horizontal phone padding, `560.dp` tablet maximum width (`Modifier.widthIn(max = 560.dp)`).
- **Semantics**: Single dialog surface (`DialogSingleSurfaceKey`), transparent overlaid action row (`DialogActionRowTransparentKey`), and backdrop alpha (`ModalBackdropScrimAlphaKey = 0.40f`).

### C) Anti-Speckle Press Feedback (Zero Noise Ripple)
- **Problem**: Default Material 3 `ripple()` uses `RippleShader` containing pseudo-random noise/dither on Android 12+ RenderThread, producing speckled/grainy artifacts on dark primary surfaces.
- **Solution**: `CalmFlatPressIndication` (`MotionSystem.kt`), an `IndicationNodeFactory` providing smooth flat alpha overlays (`0.12f` pressed, `0.08f` hovered/focused) with zero shader noise.
- **Enforcement**: Set repository-wide via `LocalIndication provides CalmFlatPressIndication`. Zero `ripple(` calls allowed in `com.example.ui` (guarded by `Ui4MainAppGrainAdAndContrastTest`).

