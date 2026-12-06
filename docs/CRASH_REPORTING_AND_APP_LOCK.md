# Optional App Lock & Privacy-Safe Crash Reporting (`School Report Card` — Task Q1-b)

This document explains how **Optional App Lock** and **Privacy-Safe Crash Reporting (Firebase Crashlytics)** work in `com.vivek.schoolreportcard`, how personal school data is protected from ever leaving the device in crash reports, and the exact manual steps for the Owner in Firebase Console and Play Console.

---

## 1. Optional App Lock (`AppLockController` + `BiometricLockAuthenticator` + `AppLockScreen`)

### Key Properties
- **Default**: **OFF** (per device; stored locally in `OfflinePrefsStore` under `app_lock_enabled` and `app_lock_grace_period_seconds`; never synced to Firestore — zero Firestore reads/writes).
- **Where in Settings**: `Settings → Data, Backup & Account → Security & Crash Diagnostics` (also searchable in Settings via `"app lock"`, `"fingerprint"`, `"biometric"`, `"pin"`, `"ऐप लॉक"`).
- **Authentication Mechanism**:
  - Uses AndroidX `BiometricPrompt` (`androidx.biometric:biometric:1.1.0`) with `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` on Android 11+ (API 30+) and `setDeviceCredentialAllowed(true)` / `KeyguardManager.isDeviceSecure` fallback on Android 7.0–10 (API 24–29).
  - **No custom PIN is ever created or stored** by the app. Verification happens 100% inside the Android OS.
- **Enabling App Lock**:
  - Turning ON requires **one successful authentication first**.
  - If the phone has no screen lock or biometric enrolled (`DeviceCredentialCapability.NO_SCREEN_LOCK`), the switch stays OFF and shows bilingual guidance via `FeedbackController` instructing the user to set a PIN, pattern, or fingerprint in `Android Settings → Security`.
- **Grace Delay Options**:
  - `Immediately / तुरंत` (`0 s`)
  - `30 s / 30 सेकंड` (`30 s` — default)
  - `2 min / 2 मिनट` (`120 s`)
  - `5 min / 5 मिनट` (`300 s`)
- **When the App Locks**:
  - On cold start / after process death when App Lock is ON.
  - When returning from background (`Lifecycle.Event.ON_STOP` → `ON_START`) if elapsed time `>= graceDelay`.
  - **In-App External Intent & Overlay Protection**: Returning from WhatsApp, PDF viewers, file/photo pickers, share sheets, Google Sign-In (`CredentialManager`), or Google Play Billing purchase sheets within the grace window (minimum 30 s protection window for active overlay sheets/intents) does **not** trigger an unwanted relock.
- **Strict Isolation While Locked**:
  - In `SchoolReportCardApp.kt`, when `appLockState.isLocked == true`, `AuthenticatedSessionHost` renders **ONLY** `AppLockScreen` inside `AppFeedbackHost`.
  - **Zero** school data (`OrganisationWorkspace`, dashboards, student lists, fee registers, marks, or AdMob banners) is composed while locked.
  - `WindowManager.LayoutParams.FLAG_SECURE` is set on `MainActivity.window` **only while `isLocked == true`** and cleared immediately upon unlock (`applyWindowSecureFlag`), so the Android Recents thumbnail is blanked while locked and screenshots work normally once unlocked.
  - From `AppLockScreen`, the user can tap **Unlock / अनलॉक करें**, **Use Phone PIN / Pattern / फ़ोन पिन / पैटर्न से अनलॉक करें** (shown after a biometric hardware error or lockout), or **Sign out / साइन आउट करें** (with a confirmation dialog that signs out and resets App Lock).

---

## 2. Privacy-Safe Crash Reporting (`CrashReporter` + `CrashLogScrubber`)

### Collection Defaults & User Toggle
- **Release builds**: Collection is **ON** by default (`manifestPlaceholders["crashlyticsCollectionEnabled"] = "true"`).
- **Debug builds**: Collection is **OFF** by default (`manifestPlaceholders["crashlyticsCollectionEnabled"] = "false"`).
- **User Opt-Out Toggle**: Under `Settings → Data, Backup & Account → Security & Crash Diagnostics → Share crash reports / क्रैश रिपोर्ट भेजें`. Toggling OFF persists `crash_reporting_enabled = false` in `OfflinePrefsStore` and immediately calls `FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(false)`.

### Zero-PII Guarantee (`CrashLogScrubber` & `AllowedCrashKey`)
1. **Whitelisted Custom Keys Only (`AllowedCrashKey`)**:
   - `appVersion` (e.g. `1.0`)
   - `buildType` (`debug` / `release`)
   - `screen` (route token, e.g. `today_home`, `fee_module`)
   - `language` (`hi` / `en`)
   - `theme` (`dark_glass`, `light_solid`, etc.)
   - `planId` (`aarambh`, `vikas`, `unnati`, `shikhar`, `aseem`, `none`)
   - `lockEnabled` (`true` / `false`)
   - `role` (`OWNER` / `OTHER` / `NONE`)
   - Any attempt to set a non-whitelisted key (such as `studentName`, `mobile`, `email`, `schoolName`, `feeAmount`, `uid`) is rejected by `CrashReporter.setCustomKey(...)`.
2. **Automatic Message & Stack-Trace Scrubbing (`CrashLogScrubber`)**:
   - Every non-fatal error passed to `CrashReporter.recordNonFatal(throwable, area)` is wrapped in a `ScrubbedCrashException` whose message and cause chain are scrubbed of:
     - Email addresses → `[EMAIL_REDACTED]`
     - Indian & international phone numbers → `[PHONE_REDACTED]`
     - 12-digit Aadhaar-like numbers → `[AADHAAR_REDACTED]`
     - PAN card patterns → `[PAN_REDACTED]`
     - Currency / fee / salary amounts (`₹`, `Rs.`, `INR`) → `₹[AMOUNT_REDACTED]`
     - Firestore document paths (`organisations/...`, `students/...`, `users/...`) → `<collection>/[DOC_REDACTED]`
     - Quoted user values & `name=` / `student=` / `guardian=` / `school=` key-value pairs → `[REDACTED]`
     - Any 6+ digit numeric run (admission numbers, receipt numbers, roll numbers, OTPs) → `[NUM_REDACTED]`
3. **No Logging in Student Loops**:
   - `recordNonFatal` is called only at coarse boundary points (`FirestoreErrorHandler`, `PlayBillingManager`, `PdfExportHelper`, `WhatsAppIntentLauncher`), never inside per-student or per-row loops.

---

## 3. Manual Owner Steps (Firebase Console & Play Console)

### A. Enable Crashlytics in Firebase Console
1. Open [Firebase Console](https://console.firebase.google.com/) and select your project.
2. In the left sidebar, open **Run → Crashlytics**.
3. Select the Android app **`com.vivek.schoolreportcard`** (if prompted, click **Enable Crashlytics**).
4. Crash reports from production release builds (or debug builds where you turn ON *Share crash reports* and press *Developer Debug Tools → Test crash*) will appear in the Crashlytics dashboard within a few minutes.

### B. R8 Mapping Upload in CI (`.github/workflows/release-aab.yml`)
- The release workflow verifies that `app/build/outputs/mapping/release/mapping.txt` is generated and uploads it as a GitHub Actions artifact.
- When `FIREBASE_SERVICE_ACCOUNT_JSON` (or `GOOGLE_SERVICES_JSON`) is configured in GitHub Secrets, the workflow also runs `:app:uploadCrashlyticsMappingFileRelease` automatically so production stack traces are deobfuscated in Firebase Console.

### C. Play Console Data Safety Update
- Follow `/PLAY_DATA_SAFETY.md` to ensure **App info and performance → Crash logs** and **Diagnostics** (and **Device or other IDs → Crashlytics Installation UUID**) are checked with **Collected = Yes, Shared = No**.
