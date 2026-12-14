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
| `FormField`, `focusFirstInvalidField` | `AppFormField.kt` | Text inputs needing inline red error validation, subtle horizontal error shake, and auto-focus on first invalid field. |
| `StatusChip`, `InfoCard`, `StatCard`, `ActionCard` | `AppCardsAndLists.kt` | Pill status badges, general content cards, Home KPI cards, and Home/section launcher tiles. |
| `SectionHeader`, `ListItemRow`, `Avatar` | `AppListComponents.kt` | Grouped section titles, `>= 48.dp` interactive list rows, and photo-or-initials circular avatars. |
| `AppTopBar`, `FloatingActionBar`, `ScreenScaffold` | `AppBarsAndScaffold.kt` | Standard screen shell with back arrow, optional `PlanStatusBadge`, notification/trailing actions (never a language toggle), and raised bottom action bar. |
| `AppDialog`, `ConfirmDialog`, `AppBottomSheet` | `AppDialogsAndSheets.kt` | Centered `28.dp` dialogs with floating action rows, destructive confirmations with consequence note, and `28.dp` drag-handle bottom sheets with nav-bar + IME insets. |
| `EmptyState`, `ErrorState`, `SkeletonBlock`, `SkeletonList`, `OfflineBanner`, `AppPullToRefreshBox` | `AppStatesAndRefresh.kt` | Calm empty states, plain-language errors with Retry + collapsible `More info` technical code, `1200 ms` shimmer skeletons, offline notice, and pull-to-refresh with `"Updated just now"`. |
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

### Pending Full Screen Visual Migration (UI-M2+)
- [ ] **Student Register & Student Profile (`StudentRegisterScreen.kt`, `StudentProfileScreen.kt`, `StudentProfile*Tabs.kt`)** — Already has search/filters + stable keys; full `FormField` + `InfoCard` restyle pending.
- [ ] **Attendance & Calendar (`StudentAttendanceScreen.kt`, `TeacherAttendanceScreen.kt`, `SchoolCalendarScreen.kt`)** — Full component adoption pending (feedback wired for daily save).
- [ ] **Fees & Cash Book (`FeeManagementScreen.kt`, `FeeRegisterScreen.kt`, `CashBookScreen.kt`)** — Full component adoption pending (feedback wired for fee collection).
- [ ] **Marks, Exams, Marksheet, Reports & Result Analysis (`MarksEntryScreen.kt`, `CoScholasticScreen.kt`, `ExamsScreen.kt`, `MarksheetRegisterScreen.kt`, `ReportCardScreen.kt`, `ResultAnalysisScreen.kt`)** — Pending UI-M2/M3.
- [ ] **Class Diary, Remarks & PTM, Birthdays, Certificates (`ClassDiaryScreen.kt`, `RemarksAndPtmScreen.kt`, `BirthdaysScreen.kt`, `CertificatesScreen.kt`)** — Pending UI-M2/M3 (feedback wired for diary send).
- [ ] **Transport, Teachers, Timetable, Curriculum, Salary, Stock, Enquiry, Gate Pass (`TransportScreen.kt`, `TeachersScreen.kt`, `TimetableScreen.kt`, `CurriculumScreen.kt`, `SalaryScreen.kt`, `StockScreen.kt`, `EnquiryScreen.kt`, `GateAndVisitorScreen.kt`)** — Pending UI-M3.
- [ ] **Session Promotion, Bulk Import, Backup Export, Schools, Onboarding (`SessionPromotionScreen.kt`, `BulkStudentImportScreen.kt`, `BackupExportScreen.kt`, `SchoolsScreen.kt`, `AuthScreen.kt`, `OrgOnboardingScreen.kt`)** — Pending UI-M4.
- [ ] **Privacy & DPDP Hub (`PrivacyAndDataHubScreen.kt`, `PrivacyAndDataHubSecondaryTabs.kt`, `PrivacyErasureWizardDialog.kt`, `StudentProfileConsentTab.kt`)** — Contains the remaining 8 raw `AlertDialog` calls; scheduled for dedicated DPDP UI polish pass.
