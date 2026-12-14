# Ads Eligibility Decision Matrix (M15)

This document is the single source of truth for ad eligibility across all formats in the Main App (`School Report Card`).
Every row below is verified by automated unit and Robolectric tests (`AdsM15RulesAndQuickRewardTest.kt`, `AdAllInventoryAndBannerFixTest.kt`, and `AdsDomainAndPolicyTest.kt`).

## Formats Covered

| Format | AdMob Type | Unit ID BuildConfig Key | Default Debug Test Unit |
| --- | --- | --- | --- |
| **Banner** | Anchored Adaptive Banner (Frameless, 60s active refresh) | `ADMOB_BANNER_ID` | `ca-app-pub-3940256099942544/9214589741` |
| **Interstitial** | Full-screen (4 Natural-Break Triggers Only, 10m gap) | `ADMOB_INTERSTITIAL_ID` | `ca-app-pub-3940256099942544/1033173712` |
| **Startup (App Open)** | Cold-Start & Background-Return (>30m gap, preloaded only) | `ADMOB_APP_OPEN_ID` | `ca-app-pub-3940256099942544/9257395921` |
| **Native** | In-list Native Advanced Card (Student Register & Dues List) | `ADMOB_NATIVE_ID` | `ca-app-pub-3940256099942544/2247696110` |
| **Rewarded** | Voluntary Ad-Free Time (4-Step Ladder on School Plan + Post-Interstitial Quick-Reward Panel) | `ADMOB_REWARDED_ID` | `ca-app-pub-3940256099942544/5224354917` |

> Missing/blank release unit ID for any format safely disables **only that format** (never crashes, never falls back to a test ID in release).

---

## Eligibility Decision Table

| Condition / State | Banner | Interstitial | Startup (App Open) | Native | Rewarded (4-Step + Quick Panel) |
| --- | --- | --- | --- | --- | --- |
| **Plan = `FREE` (`aarambh`, `<= 200` active children)** | **ALLOW** (8 allow-listed routes, 60s refresh when visible + `RESUMED`) | **ALLOW** (4 natural breaks, 10m gap, max 1/screen session, no user daily limit) | **ALLOW** (cold start or background return when `> 30m` elapsed, preloaded) | **ALLOW** (2 browse-only lists, unfiltered) | **ALLOW** (4-step ladder on School Plan; Quick 30m opt-in after normal interstitial close) |
| **Plan = `TRIAL_7D` (7-day full trial)** | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) |
| **Plan = `ACTIVE_PAID` (Starter/Basic/Plus/Pro/Campus)** | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) |
| **Plan = `EXPIRED_GRACE` (billing grace / on-hold)** | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) |
| **Plan = `EXPIRED` (lapsed, reverted to FREE)** | **ALLOW** (8 allow-listed routes) | **ALLOW** (10m gap, natural breaks) | **ALLOW** (if cached state known & rules met) | **ALLOW** (unfiltered browse lists) | **ALLOW** (4-step + Quick opt-in) |
| **Plan = Unknown / Not Yet Cached** | Uses org/cached fallback (FREE until paid confirmed) | Uses org/cached fallback | **BLOCK / SKIP** (`SUBSCRIPTION_STATE_UNKNOWN`) | Uses org/cached fallback | Uses org/cached fallback |
| **`adFreeRewardActive == true`** | **BLOCK** (`AD_FREE_REWARD_ACTIVE`) | **BLOCK** (`AD_FREE_REWARD_ACTIVE`) | **BLOCK** (`AD_FREE_REWARD_ACTIVE`) | **BLOCK** (`AD_FREE_REWARD_ACTIVE`) | Shows remaining-time chip; 4-step continues up to 4/24h (<=8/day); Quick opt-in hidden |
| **First 24h after install (`FIRST_24H_INSTALL_GRACE`)** | **BLOCK** (`FIRST_24H_INSTALL_GRACE`, debug-bypassable) | **BLOCK** (`FIRST_24H_INSTALL_GRACE`) | **BLOCK** (`FIRST_24H_INSTALL_GRACE`) | **BLOCK** (`FIRST_24H_INSTALL_GRACE`) | School Plan voluntary allowed; Quick panel never reached without interstitial |
| **Offline (`isOnline == false`)** | **BLOCK** (`OFFLINE`, collapses to `0.dp`) | **BLOCK** (`OFFLINE`) | **BLOCK** (`OFFLINE`) | **BLOCK** (`OFFLINE`) | **BLOCK** (`OFFLINE`, Quick panel auto-hides) |
| **IME / Soft Keyboard Open (`imeVisible == true`)** | **HIDE** (`0.dp` collapse immediately) | **BLOCK** (`UNSAFE_MOMENT`) | Blocked if on login/consent; never shown mid-typing | Search/filter input disables native slots | Quick panel auto-hides (`UI_BLOCKER_OPEN`) |
| **UMP Consent Missing (`canRequestAds == false`)** | **BLOCK** (0 requests, `0.dp` collapse) | **BLOCK** (`CONSENT_NOT_GRANTED`) | **BLOCK** (`CONSENT_NOT_GRANTED`) | **BLOCK** (0 requests) | **BLOCK** (0 requests) |
| **Role = Owner vs Non-Owner (Teacher / Admin / Clerk)** | **SAME** (org plan governs all members; FREE shows ads, PAID hides for all) | **SAME** (org plan governs all members) | **SAME** (org plan governs all members) | **SAME** (org plan governs all members) | **SAME** (per-user voluntary ad-free pass; remaining chip shown to all members on FREE) |
| **PDF / Export Showing or In-Progress** | Hidden (`PDF_PREVIEW` not allow-listed) | **BLOCK** (`PDF_NOT_FINISHED` while open) | **BLOCK** (`PDF_OR_LOGIN_OR_CONSENT_SHOWING`) | Hidden (not on list) | Quick panel suppressed / auto-hidden (`UI_BLOCKER_OPEN`) |
| **Login / Verification / Consent Screen Showing** | **BLOCK** (`SCREEN_FORBIDDEN`) | **BLOCK** (`SURFACE_FORBIDDEN`) | **BLOCK** (`PDF_OR_LOGIN_OR_CONSENT_SHOWING`) | **BLOCK** (`SURFACE_FORBIDDEN`) | Hidden (`UI_BLOCKER_OPEN` / pre-workspace) |
| **Within 60s of Interstitial Event** | Unaffected (banner on allow-listed hub/list) | Blocked by 10m gap (`MIN_GAP_NOT_ELAPSED`) | **BLOCK** (`INTERSTITIAL_COOLDOWN`, 60s) | Unaffected | Normal close of that interstitial triggers optional 30m Quick opt-in |
| **Remote Config Kill Switch Disabled** | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) |
| **Missing / Invalid Ad Unit ID** | **BLOCK** (`MISSING_OR_INVALID_AD_IDS`, `0.dp` collapse) | **BLOCK** (`MISSING_OR_INVALID_AD_IDS`) | **BLOCK** (`MISSING_OR_INVALID_AD_IDS`) | **BLOCK** (`MISSING_OR_INVALID_AD_IDS`) | **BLOCK** (`MISSING_REWARDED_UNIT_ID`) |
| **App Lock / Dialog / External Intent Return** | Hidden when locked (`AppLockScreen` forbidden) | **BLOCK** (`EXTERNAL_INTERACTION_COOLDOWN` / `UNSAFE_MOMENT`) | **BLOCK** (`APP_LOCKED_OR_NAVIGATED` / `EXTERNAL_OR_SYSTEM_RETURN`) | Hidden when locked | Quick panel auto-hides (`UI_BLOCKER_OPEN`) |
| **Parent / Transport Flow** | N/A (separate apps; out of scope for M15) | **BLOCK** (`PARENT_FLOW_FORBIDDEN`) | **BLOCK** (`PARENT_FLOW_FORBIDDEN`) | N/A | N/A |

---

## Remote Config Summary (`appConfig/adsConfig`)

See [`docs/ADS_REMOTE_CONFIG_KEYS.md`](./ADS_REMOTE_CONFIG_KEYS.md) for the complete key reference, defaults, min/max clamps, and deprecated keys (`ads_interstitial_max_per_day` is ignored at runtime in M15).
