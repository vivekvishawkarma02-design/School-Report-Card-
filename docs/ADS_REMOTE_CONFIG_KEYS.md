# Ads Remote Config Keys (`appConfig/adsConfig`)

The Main App (`School Report Card`) observes `appConfig/adsConfig` in real time via `OrgAuthAndMembershipRepository.observeRemoteAdsConfig()`. Every numeric override is defensively clamped on read and inside domain policy evaluators.

---

## Active M15 Keys

| Key | Type | Default | Clamp / Bounds | Description |
| --- | --- | --- | --- | --- |
| `globalEnabled` | Boolean | `true` | — | Global master kill switch for all ad formats across FREE plans. |
| `todayBannerEnabled` | Boolean | `true` | — | Toggle for Banner on `TODAY_HOME` (`dashboard`). |
| `studentListBannerEnabled` | Boolean | `true` | — | Toggle for Banner on `STUDENT_LIST` (`student_register`). |
| `ads_banner_refresh_seconds` | Int | `60` | `30..120` | Auto-refresh interval (seconds) for visible banners while lifecycle is `RESUMED`. |
| `ads_interstitial_enabled` | Boolean | `true` | — | Master toggle for natural-break Interstitials (falls back to legacy `pdfCloseInterstitialEnabled` if unset). |
| `ads_interstitial_min_gap_seconds` | Int | `600` (10 min) | `60..3600` | Minimum cooldown in seconds between two interstitial impressions. |
| `ads_app_open_enabled` | Boolean | `true` | — | Toggle for startup (App-Open) ads on cold start and background return. |
| `ads_app_open_min_gap_minutes` | Int | `30` | `10..1440` | Minimum gap in minutes (strictly `>`) before another startup ad may show. |
| `ads_native_enabled` | Boolean | `true` | — | Toggle for Native Advanced cards in `student_register` and `fee_reports_dues`. |
| `rewardedAdFreeEnabled` | Boolean | `true` | — | Master toggle for all voluntary Rewarded ad-free flows. |
| `rewarded_quick_enabled` | Boolean | `true` | — | Toggle for the post-interstitial Quick-Reward opt-in panel (also requires `rewardedAdFreeEnabled = true`). |
| `rewarded_quick_minutes` | Int | `30` | `5..120` | Ad-free duration in minutes granted when a user finishes a Quick-Reward video (never alters the 4-step ladder). |
| `requireServerVerifiedRewards` | Boolean | `false` | — | Optional stricter check requiring server-acknowledged reward completion. |
| `planTrialDays` | Int | `7` | `0..365` | New-organisation ad-free trial length in days. |
| `aseemInternalCap` | Int | `3000` | `1001..100000` | Internal soft-ceiling telemetry value for highest tier (`Aseem`). |
| `bus_slot_price_rs` | Int | `99` | `1..9999` | M14 monthly display price label (Rs, GST-inclusive) for a paid Bus GPS slot. |
| `van_slot_price_rs` | Int | `59` | `1..9999` | M14 monthly display price label (Rs, GST-inclusive) for a paid Van GPS slot. |

---

## Deprecated / Compatibility Keys

| Key | Status in M15 | Notes |
| --- | --- | --- |
| `ads_interstitial_max_per_day` | **Deprecated & Ignored** | Retained on `RemoteAdsConfig` only for wire/source compatibility; user-facing daily interstitial cap was removed in M15. Only the 10-minute min gap + internal silent `100/day` safety cap apply. |
| `pdfCloseInterstitialEnabled` | Legacy fallback | Checked if `ads_interstitial_enabled` is omitted on Firestore doc, and also checked alongside `ads_interstitial_enabled` for backward-compatible disable toggles. |
| `orgChooserBannerEnabled`, `schoolChooserBannerEnabled`, `teacherListBannerEnabled`, `reportListBannerEnabled`, `timetableViewBannerEnabled` | Legacy surface toggles | Retained for source/schema compatibility; only the 8 allow-listed `AdBannerAllowList` routes render banners. |
