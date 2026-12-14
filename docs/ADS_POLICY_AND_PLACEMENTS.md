# Ads Policy, Placements, and Release Configuration (M15)

This document records every approved ad placement, timing/frequency rule, privacy rule, and release secret for the Main App (`School Report Card`).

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

### Banner Visual, Refresh & Lifecycle Rules
- **Frameless**: No outer card fill, no tinted container, no inner horizontal padding, no border. Only a `14.dp` rounded clip on the ad creative itself and `12.dp` plain transparent outer top spacing above the creative so AdMob's `"Test Ad"` / `"Ad"` badge is never clipped.
- **Exact Sizing**: `AdSize` is computed FIRST from the real available slot width (`slotWidthDp` — never inflated above host width), and container height is derived from `adSize.getHeightInPixels(context)` (default `50.dp` while unknown, with at most one post-load re-measure).
- **Complete `0.dp` Collapse**: If the ad fails to load, Play Services runtime is unavailable, UMP consent is not granted, the user is offline, IME keyboard is open, or eligibility is false, the banner collapses completely to `0.dp` and notifies `WorkspaceShellScaffold` so `rememberScrollBottomPadding()` stops reserving banner height.
- **60-Second Active Refresh (`ads_banner_refresh_seconds = 60`, clamped `30..120`)**:
  - Uses a single lifecycle-aware coroutine loop in `AdaptiveAdBannerSlot` while the slot is visible AND lifecycle state is `RESUMED` (and online + UMP consented + not in failure backoff).
  - Stops immediately on `ON_PAUSE` / screen exit and restarts cleanly on `ON_RESUME`, with zero duplicate timers on rotation or recomposition.
- **Failure Backoff & Layout Safety**: Exponential backoff retry (`30s`, `60s`, `120s`, max 5 tries per visit), `>= 60s` guard on connectivity/resume retries, `> 8.dp` width hysteresis before recreating `AdView`, `pause()`/`resume()` synced with lifecycle, `destroy()` on dispose.

---

## 2. Interstitial Ads (Natural Breaks Only — 10-Minute Gap, No User Daily Cap)

All interstitial triggers pass through a single unified policy & runtime path (`AdTriggers.onNaturalBreak(...)` -> `InterstitialCapPolicy` / `AdsPolicyEngine.evaluateInterstitialOnPdfClosed`). Ads are preloaded one at a time and **never block the user**.

### Approved Natural-Break Triggers (4 Only)
1. `PDF_SHARED_OR_SAVED_RETURN`: After a PDF / report card / dues slip is generated/shared/saved and the user closes the preview back to the list.
2. `DAILY_ATTENDANCE_SAVED_AND_LEFT`: After daily student attendance is saved and the user leaves the attendance screen.
3. `MARKS_SAVED_AND_LEFT`: After marks are saved in the current visit and the user leaves the marks screen.
4. `LONG_REPORT_BACK_OUT`: Backing out of a long report / result analysis / register review screen.

### Timing, Caps & Exclusions
- **10-Minute Minimum Gap**: At least **10 minutes** (`600s`; `ads_interstitial_min_gap_seconds`, clamped `60..3600`) must pass between interstitial shows.
- **No User Daily Cap**: User-facing daily limits are removed (`ads_interstitial_max_per_day` is deprecated & ignored).
- **Silent Code-Level Safety Guard**: An internal ceiling of `100` shows per local day (monotonic & wall-clock rollback resistant) prevents runaway loops in anomalous clock conditions; it is never exposed as a user rule or UI limit.
- **Session & Warmup Guards**: Max **1 per screen session**, never in the first **3 minutes** of the first session of the local day, and never within **30 seconds** of app launch.
- **Context Exclusions**: Never on exiting the app, never while typing/editing (`IME`), never during payment/fee collection/receipt creation, never within **10 seconds** of returning from a dialog, permission prompt, biometric/App Lock unlock, or external intent (WhatsApp, share sheet, file picker, Google Play), never on non-FREE plans, never in Parent flow.

---

## 3. Startup (App-Open) Ads (Cold Start OR Background Return, > 30 Min Gap)

Evaluated via `AdTriggers.onColdStartAppOpenOpportunity(...)` and `AppOpenCapPolicy`:
- **When triggered**: On **cold start** OR **coming back from background** (`ON_START` after genuine `ON_STOP` leaving the activity — rotation via `isChangingConfigurations` and `< 5s` external-intent/chooser returns are excluded).
- **> 30-Minute Gap**: Shown only when **strictly more than 30 minutes** (`> minGapMs`, `ads_app_open_min_gap_minutes`, default `30`, clamped `10..1440`) have passed since the last startup ad.
- **60-Second Interstitial Cooldown**: Never shown within **60 seconds** of an interstitial show/close.
- **Conservative Blockers**:
  - Never on first launch ever (`launchCount < 2`) or immediately after an app update (`previousAppVersionCode != currentAppVersionCode`).
  - Never while PDF/export is generating/previewing (`isPdfOrExportShowing`).
  - Never while Login, Email Verification, or UMP/Privacy Consent UI is showing (`isLoginOrConsentShowing`).
  - Never while App Lock is active, after user navigation on cold start, on external/system intent return, or when cached subscription state is unknown (`CACHED_SUBSCRIPTION_UNKNOWN`).
- **Preloaded only**: Never delays splash or UI; if no ad is already cached in memory (TTL 4h), skips silently and preloads in background for the next opportunity.

---

## 4. Native Advanced Ads (2 Long Browse-Only Lists Only)

Evaluated via `NativeAdPlacementPolicy` and rendered with `NativeListAdCard` (Compose template wrapped in `NativeAdView`):
1. **Student Register** (`StudentRegisterScreen.kt`)
2. **Fee Reports → Dues List** (`FeeReportsAndQueueTab.kt`, `DUES_LIST` sub-view only — never on Day Collection, Concessions, Fee Collection, or Receipts)

### Native Placement Rules
- First ad after item **8** (0-based index `7`), then every **15** items (indices `7`, `22`, `37`), maximum **3 ads per list**.
- Visually distinct card using M3 theme colour roles (`surfaceContainerHigh`, `solidBorder`), prominent `"Ad"` / `"विज्ञापन"` badge, `>= 48.dp` CTA button.
- Strictly placed **between complete cards** (never between a row and its action buttons).
- Automatically disabled while **searching, filtering, or in multi-select mode**.
- All loaded `NativeAd` instances are destroyed on screen dispose (`NativeAdPool.destroy()`).

---

## 5. Rewarded Ad-Free Time (4-Step Ladder + Post-Interstitial Quick Opt-In)

Both rewarded paths share Firestore's `members/{uid}.adFreeState` schema (`z7` / `z4` rules unchanged) and daily cap of **8 rewarded completions per UTC day**. Remaining ad-free time (`GlassChip`) appears wherever the rewarded status card or Remove-Ads card renders (Today Home, School Plan / Subscription, Settings).

### A. 4-Step Ladder (School Plan & Today Card — Unchanged)
- Cumulative 24-hour window ladder: `1 ad -> 2h`, `2 ads -> 3h total`, `3 ads -> 6h total`, `4 ads -> 24h total` from window anchor (`<= 4` completions per 24h window, `<= 8` per UTC day).
- Voluntary opt-in; closing early grants nothing.

### B. Post-Interstitial Quick-Reward Opt-In Panel (`QuickRewardOptInPanel.kt`)
- **Single Trigger**: Appears ONLY after a normal interstitial close (`onAdDismissedFullScreenContent` following `onAdShowedFullScreenContent`), at most once per interstitial. Never on interstitial load/show failure or background cancellation.
- **Auto-Hide Matrix (`QuickRewardPanelPolicy`)**: Automatically suppressed/hidden when ad-free is already active, daily cap (`8`) is reached, offline, on non-FREE plans (`TRIAL_7D`, `ACTIVE_PAID`, `EXPIRED_GRACE`), Remote Config `rewarded_quick_enabled = false`, missing rewarded unit ID, or when IME/dialog/App Lock/PDF/export is active.
- **Balanced Non-Blocking UI**: `"Watch video"` and equally prominent `"No thanks"` (`>= 48.dp` touch targets), plus `X` close button, system Back handler, and scrim tap outside to dismiss cleanly.
- **Quick Reward Settlement (`recordCompletedQuickReward`)**: Watching full video grants `rewarded_quick_minutes` (`30`, clamped `5..120`), updates `adFreeUntil = max(existing, now + quickMinutes)`, increments `dailyCount` & `totalCount`, and preserves the 4-step ladder (`completedInWindow`, `windowStartedAtMs`) untouched. Early close grants `0` minutes.

---

## 6. BuildConfig Keys & GitHub Release Secrets

| Ad Format | `BuildConfig` Field | Debug Test Unit ID | GitHub Actions Release Secret |
| --- | --- | --- | --- |
| Banner | `ADMOB_BANNER_ID` | `ca-app-pub-3940256099942544/9214589741` | `ADMOB_BANNER_ID` |
| Interstitial | `ADMOB_INTERSTITIAL_ID` | `ca-app-pub-3940256099942544/1033173712` | `ADMOB_INTERSTITIAL_ID` |
| Rewarded | `ADMOB_REWARDED_ID` | `ca-app-pub-3940256099942544/5224354917` | `ADMOB_REWARDED_ID` |
| App Open | `ADMOB_APP_OPEN_ID` | `ca-app-pub-3940256099942544/9257395921` | `ADMOB_APP_OPEN_ID` |
| Native Advanced | `ADMOB_NATIVE_ID` | `ca-app-pub-3940256099942544/2247696110` | `ADMOB_NATIVE_ID` |

- Configured in `app/build.gradle.kts` and `.github/workflows/release-aab.yml`.
- **Privacy**: All `AdRequest`s use `AdMobRequestFactory` with zero PII, zero student/school names, and strict UMP consent gating before any request.
