# TASK M15 — Step 0 Ads Audit (`School Report Card`, Main App)

Date: 2026-12-13  
Scope: Main `School Report Card` Android app only (`FREE` plan / `EXPIRED`-reverted-to-FREE).  
Out of scope: Parent app ads (P17), Transport driver app ads (T7), Play Billing changes.

---

## 1. Current Call Graph & Findings

### A. Interstitial — TWO Conflicting Rule Sets Discovered
1. **Rule Set A (`AdsModelsAndPolicyEngine.kt` + `OfflinePrefsStore` `p16a_interstitial_*`)**:
   - Class: `InterstitialFrequencyState` + `AdsPolicyEngine.evaluateInterstitialOnPdfClosed`
   - Rules: hardcoded `MIN_INTERVAL_MS = 8 min` (`480_000L`), `MAX_PER_DAY = 8` per UTC day, server clock based.
   - Live usage: `AdsUiState.pdfCloseInterstitialEligibility` → `SchoolViewModel.preloadPdfCloseInterstitialIfEligible()` (`SchoolViewModelAdsAndBilling.kt:34–46`), AND updated in `onShownRecordServerFreq` (`SchoolViewModelAdsAndBilling.kt:86–94`).
2. **Rule Set B (`AdInventoryPolicyEngine.kt` + `OfflinePrefsStore` `ads_interstitial_local_*`)**:
   - Class: `InterstitialCapState` + `InterstitialCapPolicy.evaluate`
   - Rules: `DEFAULT_MIN_GAP_SECONDS = 300` (5 min), `DEFAULT_MAX_PER_DAY = 4` per local day (`ads_interstitial_max_per_day`), 3m first-session-of-day warmup, 30s launch cooldown, 10s external cooldown, 1/screen session, offline/consent/24h-grace/reward-active/plan checks.
   - Live usage: `AdTriggers.onNaturalBreak(...)` (`AdTriggers.kt:126–215`), called by the 4 approved natural-break entry points (`onFinishedPdfPreviewClosed`, `onTaskFinishedReturnFromList`, `onMarksScreenLeft`, `onDailyAttendanceScreenLeft`, `onResultAnalysisBack`).
3. **Conflict Risk Found**:
   - Preload eligibility (`pdfCloseInterstitialEligibility` using Rule Set A: 8m / 8 UTC) could disagree with show-time eligibility (`AdTriggers.onNaturalBreak` using Rule Set B: 5m / 4 local), and both imposed daily user caps (`8/day` and `4/day`) instead of the M15 rule (`10 min` min gap, NO user daily limit, silent `100/local-day` code-only safety cap).
4. **M15 Unification Plan**:
   - Make `InterstitialCapPolicy` + `InterstitialCapState` the **single source of truth** across both preload (`AdsUiState.pdfCloseInterstitialEligibility` / `SchoolViewModel.preloadPdfCloseInterstitialIfEligible`) and show (`AdTriggers.onNaturalBreak`).
   - Keep `InterstitialFrequencyState` / `AdsPolicyEngine.evaluateInterstitialOnPdfClosed` cleanly aligned / delegated to the exact same `600s` (10 min) gap + NO user daily cap + silent `100/day` safety cap so zero stale 8m/8-day or 5m/4-day logic remains anywhere.
   - Make local-date daily tracking rollback-resilient (`effectiveLocalDate = max(localDate, capState.dailyLocalDate)`) so device clock rollbacks cannot clear the silent 100/day safety counter or bypass the 10-min gap.

### B. Banner (`AdaptiveAdBannerSlot` in `AdsComponents.kt` + `AdBannerAllowList`)
- Already strictly gated to the 8 allow-listed frameless routes (`dashboard`, `section_students`, `section_academics`, `section_finance`, `section_manage`, `student_register`, `pending_marks`, `result_analysis`) with `0.dp` collapse when offline, IME open, UMP consent missing, non-FREE, or ad-free reward active.
- Current timer logic: exponential backoff retry on failure (`30s`, `60s`, `120s`, max 5 tries) and resume/online retry (`canTriggerManualRetry`), **but NO automatic 60-second creative refresh loop** while visible and `RESUMED`.
- **M15 Plan**: Add lifecycle-aware `60s` automatic refresh loop (`ads_banner_refresh_seconds`, default `60`, clamp `30..120`) inside a single `LaunchedEffect` in `AdaptiveAdBannerSlot` that cancels automatically on `ON_PAUSE`, hidden state, failure, or recomposition/rotation (zero duplicate timers).

### C. Startup / App-Open Ad (`AppOpenCapPolicy` + `AdTriggers` + `MainActivity`)
- Current `AppOpenCapPolicy` defaults to `DEFAULT_MIN_GAP_MINUTES = 240` (4 hours), clamps to `60..1440` (blocking `30` min in both `AppOpenCapPolicy` and `OrgAuthAndMembershipRepository`), blocks all background returns (`!isColdStart -> NOT_COLD_START`), and checks neither `60s` interstitial cooldown nor active PDF/export or login/consent overlays.
- Current runtime call (`SchoolReportCardApp.kt:283`) only fires on initial `AuthenticatedSessionHost` cold launch, never on `ON_STOP -> ON_START` foreground resume from background.
- **M15 Plan**:
  - Update gap to **`> 30 minutes`** (`ads_app_open_min_gap_minutes`, default `30`, clamp `>= 10` (`10..1440`)).
  - Trigger on BOTH **cold start** AND **coming back from background** (`MainActivity` `ON_STOP`/`ON_START`, ignoring configuration changes `isChangingConfigurations` and ignoring external intent/share/picker/Play/AppLock returns).
  - Enforce **never within 60 seconds of an interstitial** (recording both interstitial show & dismiss timestamps in `AdTriggers`), **never while a PDF/export or login/consent screen is open** (overlay/PDF state flags tracked in `AdTriggers` + `AuthenticatedSessionHost`), and persist `lastStartupAdShownMs` (`ads_app_open_last_shown_ms`).

### D. Rewarded Ad & Post-Interstitial Quick-Reward Opt-In Panel
- Existing 4-step ladder (`RewardedLadderEngine`: `1->2h, 2->3h, 3->6h, 4->24h`, `<= 4/24h` window, `<= 8/UTC day`) lives in `AdsModelsAndPolicyEngine.kt` and is shown only on `SchoolSubscriptionScreen.kt` via `RewardedAdFreeCard`.
- `AdMobController.showPreloadedInterstitialIfReady` currently lacks an `onDismissedNormally` callback (needed to trigger the opt-in panel strictly after normal interstitial close, never on show failure).
- **M15 Plan**:
  - Add pure `QuickRewardPanelPolicy` and `RewardedLadderEngine.recordCompletedQuickReward(current, serverNowMs, quickMinutes)`:
    - Grants `adFreeUntil = max(existingAdFreeUntil, serverNow + quickMinutes * 60_000L)` (default `30` min, clamped `5..120`), bounded `<= serverNow + 24h`.
    - Increments `dailyCount` toward the `8/UTC day` limit and `totalCount`.
    - **Leaves the 4-step ladder untouched** (preserves existing `windowStartAtMs`/`countInWindow` when `windowStartAtMs > 0L`; when `windowStartAtMs <= 0L`, stores `windowStartAtMs = 0L`, `countInWindow = 1`, which passes Firestore rule `z7` (`countInWindow in 1..4` and valid `Timestamp(0)`) while `RewardedLadderEngine.activeWindowCount` returns `0` because `windowStartAtMs <= 0L`).
  - Add `QuickRewardOptInPanel.kt` (`app/src/main/java/com/example/ui/QuickRewardOptInPanel.kt`) with zero GMS Ads imports, `"Watch video"` + equally prominent `"No thanks"` buttons (`>= 48.dp`), close/back/outside-tap dismiss, EN+HI copy stating it is optional, and auto-hide rules.
  - Display remaining ad-free chip cleanly in both `RewardedAdFreeCard` and `RemoveAdsForEveryoneCard` (Settings) when ad-free reward time is active.

---

## 2. Old -> New Constants & Remote Config Keys (`appConfig/adsConfig`)

| Key / Constant | Old Value | New M15 Value | Clamp / Notes |
| --- | --- | --- | --- |
| `ads_interstitial_min_gap_seconds` | `300` (5m) / `480` (8m in Rule A) | `600` (10m) | Clamped `>= 60` (`60..3600`) |
| `ads_interstitial_max_per_day` | `4` (and `8` in Rule A) | **DEPRECATED / IGNORED** | Kept parsed for backward compat; does not limit user ads |
| *(code-only safety constant)* | None | `100` / local day | Silent code-level safety cap (clock-rollback resistant; never shown in UI) |
| `ads_banner_refresh_seconds` | None (retry backoff only) | `60` | Clamped `30..120`; active only while visible & `RESUMED` |
| `ads_app_open_min_gap_minutes` | `240` (4h), min clamp `60` | `30` | Clamped `>= 10` (`10..1440`); gap check `> 30 min` |
| *(app-open <-> interstitial cooldown)* | None | `60s` (`60_000ms`) | App-Open never within 60s of interstitial show/dismiss |
| `rewarded_quick_enabled` | *(new)* | `true` | Toggle for post-interstitial quick-reward opt-in panel |
| `rewarded_quick_minutes` | *(new)* | `30` | Clamped `5..120`; ad-free grant on completed quick video |

---

## 3. Firestore Rules Compatibility Proof (`firestore.rules` UNCHANGED)

- `organisations/{orgId}/members/{uid}` (`z7(a, b)` in `firestore.rules` L471–488) allows self-updates to `adFreeUntil` and `adsWatchedWindow` with:
  - `adFreeUntil <= request.time + 24h` and monotonic `adFreeUntil >= previous.adFreeUntil`
  - `countInWindow in 1..4`, `dailyCount in 1..8`, monotonic `totalCount`, `windowStartAt` timestamp (non-decreasing)
  - On quick reward completion: `adFreeUntil <= serverNow + 24h`, monotonic `adFreeUntil`, `countInWindow in 1..4` (`1` on first ever if `windowStartAtMs == 0L`, else unchanged), `dailyCount in 1..8`, monotonic `totalCount`, non-decreasing `windowStartAt`.
- `appConfig/adsConfig` (`z4(a)` in `firestore.rules` L2587–2601) already permits signed-in `get` for all Remote Config keys without modifying client write rules.
- Result: **`firestore.rules` changed: NO**.
