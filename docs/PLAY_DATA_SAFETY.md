# Google Play Data Safety Questionnaire Guide (TASK M16 / M15 Aligned)

> Exact Play Console mapping matching the compiled dependencies and code in `com.vivek.schoolreportcard`.

---

## 1. Permissions & Device Surface (Strictly Minimal)

Declared `<uses-permission>` entries in `app/src/main/AndroidManifest.xml` (verified by `ManifestPermissionAllowListTest.kt`):
1. `android.permission.INTERNET`
2. `android.permission.ACCESS_NETWORK_STATE`
3. `com.google.android.gms.permission.AD_ID`

- **Zero dangerous permissions requested:** No camera permission, no microphone, no `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`, no contacts, no SMS, and no storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`). Images are selected exclusively via Android Photo Picker (`PickVisualMedia`).
- **Backup & Network Hardening:** `android:allowBackup="false"`, explicit backup/data-extraction `<exclude>` rules for `sharedpref`, `database`, `file`, `root`, and `cleartextTrafficPermitted="false"`.
- **Optional App Lock & Screenshot Protection (`FLAG_SECURE`):** OS-handled `BiometricPrompt` / `KeyguardManager` (biometric templates/PINs never leave Android OS) + optional Settings screenshot & recents blanking switch (default `OFF`).

---

## 2. Play Console Ads Declaration (Updated to Exact M15 Rules)

| Play Console Field | Exact Declaration | Verified Code Behaviour |
|---|---|---|
| **Contains Ads** | **Yes** | Shown **only** on `FREE` / expired-reverted-to-`FREE` organisations after the first `24 hours` install grace period. Paid (`ACTIVE_PAID`), `TRIAL_7D`, and `EXPIRED_GRACE` organisations see **zero** ads. |
| **Interstitial Frequency** | Natural break only (`>= 10 minutes` gap) | 4 approved natural-break triggers only; never during forms, payments, PDF generation, offline state, or open IME. No user-facing daily limit (internal silent code-level safety cap prevents pathological loops). |
| **Banner Placements** | 8 allow-listed routes, frameless | `60s` automatic refresh while visible and `RESUMED` (pauses immediately when backgrounded/collapsed). |
| **App-Open (Startup) Ad** | Cold start & background resume (`> 30 min` gap) | Never shown within `60s` of an interstitial or over login, UMP consent, or active PDF/export screens. |
| **Rewarded Ads** | Optional user-initiated opt-in only | Supports 4-step ad-free reward ladder on Subscription screen and optional post-interstitial Quick-Reward opt-in card. |
| **Advertising ID (`AD_ID`)** | **Yes** (`Advertising or marketing`) | Used solely by Google Mobile Ads SDK (`play-services-ads`) on FREE organisations; zero school/student/staff PII is ever sent to AdMob. |
| **Child-Directed Treatment** | **No** (`MAX_AD_CONTENT_RATING_G`) | All requests set `TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE`; target audience is **18 and over** (school staff). |

---

## 3. Data Types Summary (`Collected` vs `Shared`)

| Play Category | Specific Type | Collected | Shared | Purpose |
|---|---|---|---|---|
| **Personal info** | Name, Email, User ID, Optional Phone | Yes | No | Firebase Auth & org/school staff/student/guardian/pickup/visitor administration inside private tenant rules (`firestore.rules`). |
| **Financial info** | Purchase history (subscription tier/status/expiry & SHA-256 token hash only; **no card/UPI numbers**) | Yes | No | Google Play Billing verification via Cloud Functions; school fee receipts & payroll slips stored inside org tenant. |
| **Photos** | User-picked logos/avatars/bill/pickup images (`< 150 KB`) | Yes | No | Picked manually via Android Photo Picker; zero filesystem scan. |
| **App activity** | AdMob ad interactions *(Shared with Google LLC on FREE orgs)*; In-app audit log *(Not shared)* | Yes | Ad interactions only | Advertising (FREE orgs), App functionality, Fraud prevention & compliance. |
| **App info & performance** | Crash logs & Diagnostics (privacy-scrubbed Crashlytics via `CrashLogScrubber`, user opt-out toggle; local 20-entry `MaskedErrorLog` stays on device unless user chooses Share in **Help → Report a problem**) & AdMob SDK diagnostics | Yes | AdMob SDK diagnostics only | Stability monitoring, user-initiated support, & ad delivery (AdMob FREE orgs only). |
| **Device or other IDs** | Advertising ID (AdMob FREE orgs), Firebase Crashlytics Installation ID (when crash reporting switch is ON), local receipt node code | Yes | Advertising ID only | Ad delivery/fraud checks; Crashlytics crash-session attribution; offline receipt collision avoidance. |
| **Location** | Approximate IP-based region (AdMob SDK & UMP consent check only; zero GPS) | Yes | AdMob SDK only | Ad geo-targeting & UMP compliance (FREE orgs only). |

**M18 Diagnostics & Support Reporting Model:**
- **Local Masked Error Log (`MaskedErrorLog`):** Keeps only the last 20 entries in `MODE_PRIVATE` SharedPreferences (`timestampMs`, short `errorCode`, scrubbed `area`, scrubbed 1-line `hint <= 120` chars — zero stack traces, zero PII). Cleared on sign-out and on user `"Clear diagnostics"`.
- **User-Initiated Support Report (`SupportReportBuilder`):** Inside **Help → Report a problem** (`"समस्या बताओ"`), only user-reviewed non-PII diagnostic metadata + the 20 masked entries + scrubbed optional user note (`<= 280` chars) are prepared. Nothing leaves the device unless the user explicitly taps **Share** (or pastes after **Copy**).
- **Crash Reporting Switch (`Settings → Share crash reports`):** Default `ON` in release / `OFF` in debug. When toggled `OFF`, `FirebaseCrashlytics.setCrashlyticsCollectionEnabled(false)` is applied and Crashlytics wrapper methods make zero SDK/network calls, while errors continue recording locally in `MaskedErrorLog`. When `ON`, Crashlytics automatically collects **Crash logs** (scrubbed stack traces), **Diagnostics** (device/OS metadata & whitelisted non-PII keys), and **Device or other IDs** (Crashlytics installation ID).

**Explicitly NOT Collected:** Precise GPS location, biometric templates/PINs, raw payment card/bank credentials, contacts/call-logs/SMS inbox, Firebase Analytics events, web browsing history.
