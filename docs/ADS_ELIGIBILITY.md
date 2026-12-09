# Ads Eligibility Decision Matrix

This document is the single source of truth for ad eligibility across all formats in the Main App.
Every row below is verified by automated unit tests (`AdAllInventoryAndBannerFixTest.kt` and `AdsDomainAndPolicyTest.kt`).

## Formats Covered

| Format | AdMob Type | Unit ID BuildConfig Key | Default Debug Test Unit |
| --- | --- | --- | --- |
| **Banner** | Anchored Adaptive Banner (Frameless) | `ADMOB_BANNER_ID` | `ca-app-pub-3940256099942544/9214589741` |
| **Interstitial** | Full-screen (Natural Break Only) | `ADMOB_INTERSTITIAL_ID` | `ca-app-pub-3940256099942544/1033173712` |
| **App Open** | Cold-start Returning User Only | `ADMOB_APP_OPEN_ID` | `ca-app-pub-3940256099942544/9257395921` |
| **Native** | In-list Native Advanced Card | `ADMOB_NATIVE_ID` | `ca-app-pub-3940256099942544/2247696110` |
| **Rewarded** | Voluntary Ad-Free Time (School Plan screen only) | `ADMOB_REWARDED_ID` | `ca-app-pub-3940256099942544/5224354917` |

> Missing/blank release unit ID for any format safely disables **only that format** (never crashes, never falls back to a test ID in release).

---

## Eligibility Decision Table

| Condition / State | Banner | Interstitial | App Open | Native | Rewarded (School Plan Only) |
| --- | --- | --- | --- | --- | --- |
| **Plan = `FREE` (`<= 200` active children, normal)** | **ALLOW** (on 8 allow-listed routes) | **ALLOW** (natural breaks within caps) | **ALLOW** (cold-start returning user, preloaded, 4h gap) | **ALLOW** (2 browse-only lists, unfiltered) | **ALLOW** (School Plan screen only, <= 4/24h) |
| **Plan = `TRIAL_7D` (7-day full trial)** | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) |
| **Plan = `ACTIVE_PAID` (Starter/Basic/Plus/Pro/Campus)** | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) |
| **Plan = `EXPIRED_GRACE` (billing grace / on-hold)** | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) | **BLOCK** (`SUBSCRIPTION_AD_FREE`) |
| **Plan = `EXPIRED` (lapsed, reverted to FREE)** | **ALLOW** (on 8 allow-listed routes) | **ALLOW** (within caps) | **ALLOW** (if cached state known & caps met) | **ALLOW** (unfiltered browse lists) | **ALLOW** (School Plan screen only) |
| **Plan = Unknown / Not Yet Cached** | Uses org/cached fallback (FREE until paid confirmed) | Uses org/cached fallback | **BLOCK / SKIP** (`CACHED_SUBSCRIPTION_UNKNOWN`) | Uses org/cached fallback | Uses org/cached fallback |
| **`adFreeRewardActive == true`** | **BLOCK** (`REWARDED_AD_FREE_ACTIVE`) | **BLOCK** (`REWARDED_AD_FREE_ACTIVE`) | **BLOCK** (`REWARDED_AD_FREE_ACTIVE`) | **BLOCK** (`REWARDED_AD_FREE_ACTIVE`) | **SHOW STATUS** (watch again allowed up to 4/24h ladder) |
| **First 24h after install (`FIRST_24H_INSTALL_GRACE`)** | **BLOCK** (`FIRST_24H_INSTALL_GRACE`, bypassable in DEBUG) | **BLOCK** (`FIRST_24H_INSTALL_GRACE`, bypassable in DEBUG) | **BLOCK** (`FIRST_24H_INSTALL_GRACE`, bypassable in DEBUG) | **BLOCK** (`FIRST_24H_INSTALL_GRACE`, bypassable in DEBUG) | **ALLOW** (voluntary opt-in on School Plan) |
| **Offline (`isOnline == false`)** | **BLOCK** (`OFFLINE`, collapses to `0.dp`) | **BLOCK** (`OFFLINE`) | **BLOCK** (`OFFLINE`) | **BLOCK** (`OFFLINE`) | **BLOCK** (`OFFLINE`) |
| **IME / Soft Keyboard Open (`imeVisible == true`)** | **HIDE** (`0.dp` collapse immediately) | **BLOCK** (`TYPING_OR_EDITING`) | N/A (cold start only) | List scrolling continues; typing in search disables native via `SEARCHING_OR_FILTERING` | N/A |
| **UMP Consent Missing (`canRequestAds == false`)** | **BLOCK** (0 requests, `0.dp` collapse) | **BLOCK** (`CONSENT_NOT_GRANTED`, 0 requests) | **BLOCK** (`CONSENT_NOT_GRANTED`, 0 requests) | **BLOCK** (`CONSENT_NOT_GRANTED`, 0 requests) | **BLOCK** (0 requests) |
| **Role = Owner vs Non-Owner (Teacher / Admin / Clerk)** | **SAME** (org plan governs all members; FREE shows ads, PAID hides for all) | **SAME** (org plan governs all members) | **SAME** (org plan governs all members) | **SAME** (org plan governs all members) | **SAME** (per-member voluntary ad-free time on School Plan under FREE) |
| **Route / Screen outside allow-list** | **BLOCK** (`SCREEN_FORBIDDEN` — only 8 allow-listed routes) | **BLOCK** (only 4 natural-break triggers, never forms/payments/exit) | **BLOCK** (cold start only; cancelled immediately on navigation) | **BLOCK** (only Student Register & Fee Dues List) | **BLOCK** (School Plan screen ONLY) |
| **Parent Flow (`isParentFlow == true`)** | N/A (separate app) | **BLOCK** (`PARENT_FLOW`) | **BLOCK** (`PARENT_FLOW`) | N/A | N/A |
| **Remote Config Kill Switch Disabled** | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) | **BLOCK** (`REMOTE_DISABLED`) |
| **Missing / Invalid Ad Unit ID** | **BLOCK** (`MISSING_AD_UNIT_ID`, `0.dp` collapse) | **BLOCK** (`MISSING_AD_UNIT_ID`) | **BLOCK** (`MISSING_AD_UNIT_ID`) | **BLOCK** (`MISSING_AD_UNIT_ID`) | **BLOCK** (`MISSING_AD_UNIT_ID`) |
| **App Lock / Dialog / External Intent Return (10s)** | Hidden when locked (`AppLockScreen` not in allow-list) | **BLOCK** (`EXTERNAL_INTERACTION_COOLDOWN` / `DIALOG_OR_APP_LOCK_OPEN`) | **BLOCK** (`APP_LOCKED` / `EXTERNAL_OR_SYSTEM_RETURN`) | Hidden when locked | Hidden when locked |

---

## Remote Config Overrides (`app_config/ads_policy`)

| Key | Default | Effect |
| --- | --- | --- |
| `ads_enabled` | `true` | Global master kill switch across all formats |
| `ads_banners_enabled` | `true` | Master toggle for Banner placements |
| `ads_interstitial_enabled` | `true` | Toggle for natural-break Interstitials |
| `ads_interstitial_min_gap_seconds` | `300` (5 min) | Minimum gap between interstitials (clamped to `>= 60s`) |
| `ads_interstitial_max_per_day` | `4` | Max interstitials per local calendar day (`0` disables) |
| `ads_app_open_enabled` | `true` | Toggle for cold-start App-Open ads |
| `ads_app_open_min_gap_minutes` | `240` (4 hours) | Minimum gap between App-Open ads (clamped to `>= 30 min`) |
| `ads_native_enabled` | `true` | Toggle for in-list Native Advanced ads |
| `rewarded_enabled` | `true` | Toggle for voluntary Rewarded ad-free time on School Plan |
