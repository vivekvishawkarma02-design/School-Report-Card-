# Ads Policy, Placements, and Release Configuration

This document records every approved ad placement, safety cap, privacy rule, and release secret for the Main App.

---

## 1. Banner Placements (Maximum 8 Screens — Frameless Anchored Adaptive)

### Allow-Listed Routes (`AdBannerAllowList`)

**5 Top-Level Hub Pages** (sits `4.dp` above the floating bottom navigation pill, sharing exact left/right outer margins `16.dp` or `12.dp` on `< 360.dp`):
1. `dashboard` — `AdScreenSurface.TODAY_HOME` (Home / Overview)
2. `section_students` — `AdScreenSurface.SECTION_STUDENTS` (Students Hub)
3. `section_academics` — `AdScreenSurface.SECTION_ACADEMICS` (Academics Hub)
4. `section_finance` — `AdScreenSurface.SECTION_FINANCE` (Finance Hub)
5. `section_manage` — `AdScreenSurface.SECTION_MANAGE` (Manage Hub)

**3 Browse-Only List / Overview Screens** (sits `4.dp` above system navigation bar inset):
6. `student_register` — `AdScreenSurface.STUDENT_LIST` (Student Register list)
7. `pending_marks` — `AdScreenSurface.PENDING_MARKS_LIST` (Pending Marks list)
8. `result_analysis` — `AdScreenSurface.RESULT_ANALYSIS_OVERVIEW` (Result Analysis overview)

### Strictly Forbidden Screens (ZERO Banners)
- Login, Sign-up, Email Verification, Onboarding, Organisation Picker/Create/Join
- All data-entry & editing screens (Marks Entry, Daily Student Attendance, Teacher Attendance, Add/Edit Student, Co-Scholastic, Bulk Import)
- All money/payment & receipt screens (Fee Collection, Fee Register, Fee Policy Rules, Cash Book, Salary)
- PDF / print previews, Certificates, Marksheet Register
- Dialogs, bottom sheets, App Lock, Delete Account, Privacy/Terms
- Settings (all sub-screens) and School Plan / Subscription screen

### Banner Visual & Lifecycle Rules
- **Frameless**: No outer card fill, no tinted container, no inner horizontal padding, no border. Only a `14.dp` rounded clip on the ad creative itself and `12.dp` plain transparent outer top spacing above the creative so AdMob's `"Test Ad"` / `"Ad"` badge is never clipped.
- **Exact Sizing**: `AdSize` is computed FIRST from the real available slot width (`slotWidthDp` — never inflated above host width), and container height is derived from `adSize.getHeightInPixels(context)` (default `50.dp` while unknown, with at most one post-load re-measure).
- **Complete `0.dp` Collapse**: If the ad fails to load, Play Services runtime is unavailable, UMP consent is not granted, the user is offline, IME keyboard is open, or eligibility is false, the banner collapses completely to `0.dp` and notifies `WorkspaceShellScaffold` so `rememberScrollBottomPadding()` stops reserving banner height (zero empty cards, zero phantom gaps).
- **Safe Retry & Lifecycle**: Exponential backoff retry (`30s`, `60s`, `120s`, max 5 tries per visit), retry on foreground resume / connectivity restored (`>= 60s` refresh guard), `> 8.dp` width hysteresis before recreating `AdView`, `pause()`/`resume()` synced with lifecycle, `destroy()` on dispose.

---

## 2. Interstitial Ads (Natural Breaks Only — Capped)

All interstitial triggers pass through `AdTriggers.onNaturalBreak(reason, ...)`. Ads are preloaded one at a time and **never block the user**.

### Approved Natural-Break Triggers (4 Only)
1. `PDF_REPORT_RETURN_TO_LIST`: After a PDF / report card / dues slip is generated/shared/saved and the user closes the preview back to the list.
2. `DAILY_ATTENDANCE_SAVED_EXIT`: After daily student attendance is saved and the user leaves the attendance screen.
3. `MARKS_SHEET_SAVED_EXIT`: After marks are saved in the current visit and the user leaves the marks screen.
4. `REPORT_OR_ANALYSIS_BACK`: Backing out of a long report / result analysis / register review screen.

### Hard Safety Caps (Enforced in `InterstitialCapPolicy`)
- **Warmup**: Never during the first **3 minutes** of the first session of the local day, and never within **30 seconds** of app launch.
- **Frequency**: Minimum **5 minutes** between shows (`ads_interstitial_min_gap_seconds`, default `300`), max **4 per local calendar day** (`ads_interstitial_max_per_day`, default `4`, persisted & auto-reset on local date change), max **1 per screen session**.
- **Context Exclusions**: Never on exiting the app, never while typing/editing, never during payment/fee collection/receipt creation, never within **10 seconds** of returning from a dialog, permission prompt, biometric/App Lock unlock, or external intent (WhatsApp, share sheet, file picker, Google Play), never on non-FREE plans, never in Parent flow.

---

## 3. App-Open Ads (Very Conservative — Cold Start Only)

Evaluated via `AdTriggers.onColdStartAppOpenOpportunity(...)` and `AppOpenCapPolicy`:
- **Cold start of returning user ONLY** (`launchCount >= 2` and `previousAppVersionCode == currentAppVersionCode`). Never on first launch ever; never immediately after an app update.
- **Never on external/system return** (WhatsApp, share sheet, file picker, Play Billing, permission dialog, biometric/App Lock).
- **Preloaded only**: Never delays splash or cold start; if no ad is already cached in memory (TTL 4h), skips silently and preloads in background for the next cold start.
- **Minimum gap**: At most once every **4 hours** (`ads_app_open_min_gap_minutes`, default `240`).
- **Cached FREE plan required**: Only if cached subscription state is known and FREE (if unknown, **SKIPS**).
- **Navigation cancel**: Immediately cancelled if the user navigates to another route or App Lock engages.

---

## 4. Native Advanced Ads (2 Long Browse-Only Lists Only)

Evaluated via `NativeAdPlacementPolicy` and rendered with `NativeListAdCard` (Compose template wrapped in `NativeAdView`):
1. **Student Register** (`StudentRegisterScreen.kt`)
2. **Fee Reports → Dues List** (`FeeReportsAndQueueTab.kt`, `DUES_LIST` sub-view only — never on Day Collection, Concessions, Fee Collection, or Receipts)

### Native Placement Rules
- First ad after item **8** (0-based index `7`), then every **15** items (indices `7`, `22`, `37`), maximum **3 ads per list**.
- Visually distinct card using M3 theme colour roles (`surfaceContainerHigh`, `solidBorder`), prominent `"Ad"` / `"विज्ञापन"` `StatusChip` badge, `>= 48.dp` CTA button.
- Strictly placed **between complete cards** (never between a row and its action buttons).
- Automatically disabled while **searching, filtering, or in multi-select mode** (e.g., ID card selection mode).
- All loaded `NativeAd` instances are destroyed on screen dispose (`NativeAdPool.destroy()`).

---

## 5. Rewarded Ad-Free Time (Unchanged Policy)

- Shown **strictly** on the School Plan / Subscription screen under the FREE plan.
- Voluntary opt-in; grants ad-free time according to the existing 4-step ladder (`RewardedLadderEngine`).

---

## 6. BuildConfig Keys & GitHub Release Secrets

| Ad Format | `BuildConfig` Field | Debug Test Unit ID | GitHub Actions Release Secret |
| --- | --- | --- | --- |
| Banner | `ADMOB_BANNER_ID` | `ca-app-pub-3940256099942544/9214589741` | `ADMOB_BANNER_ID` |
| Interstitial | `ADMOB_INTERSTITIAL_ID` | `ca-app-pub-3940256099942544/1033173712` | `ADMOB_INTERSTITIAL_ID` |
| Rewarded | `ADMOB_REWARDED_ID` | `ca-app-pub-3940256099942544/5224354917` | `ADMOB_REWARDED_ID` |
| App Open | `ADMOB_APP_OPEN_ID` | `ca-app-pub-3940256099942544/9257395921` | `ADMOB_APP_OPEN_ID` *(new)* |
| Native Advanced | `ADMOB_NATIVE_ID` | `ca-app-pub-3940256099942544/2247696110` | `ADMOB_NATIVE_ID` *(new)* |

- Configured in `app/build.gradle.kts` and `.github/workflows/release-aab.yml`.
- If a release secret is empty/unset, that format is cleanly disabled at runtime without crashing.
- **Privacy**: All `AdRequest`s use `AdMobRequestFactory` with zero PII, zero student/school names, and strict UMP consent gating before any request. Debug logs (`AdBanner`, `AdInterstitial`, `AdAppOpen`, `AdNative`) and Settings → About debug diagnostics are compiled/emitted strictly in `BuildConfig.DEBUG` builds and never include PII.
