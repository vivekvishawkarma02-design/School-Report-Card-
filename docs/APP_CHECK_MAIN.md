# Firebase App Check Readiness — School Report Card (Main App)

**Status:** Ready in client code, **DEFAULT OFF** (`app_check_enabled = false`).

> [!CAUTION]
> **CRITICAL ROLLOUT WARNING — READ BEFORE ENFORCING**
> **DO NOT enforce Firebase App Check on Cloud Firestore or Firebase Auth in Firebase Console until BOTH the Main app (`School Report Card`) AND the Parent app have shipped with App Check enabled to real users on Play Store AND Firebase Console → App Check → Metrics shows `> 99%` verified traffic for Firestore and Auth.**
> Enforcing App Check early will immediately block all older app versions and the Parent app with `PERMISSION_DENIED` / unauthenticated errors.

---

## 1. How the Main App Client Is Wired

- **Remote Config kill-switch:** Boolean parameter `app_check_enabled` (in-app default: `false`).
  - When `false`: App Check provider is **not** installed; Firestore/Auth work normally with zero overhead.
  - When `true`: App Check initializes automatically on startup via `AppCheckManager.initializeIfEnabled(applicationContext)` in `MainActivity.onCreate()`.
- **Provider selection:**
  - **Debug builds (`BuildConfig.DEBUG == true`):** `DebugAppCheckProviderFactory` (packaged via `debugImplementation` only — never included in release APKs).
  - **Release builds (`BuildConfig.DEBUG == false`):** `PlayIntegrityAppCheckProviderFactory`.
- **Crash safety:** All Remote Config and App Check calls are wrapped in `runCatching` / `AppCheckPolicy.runGuardedInstall`. Initialization errors never crash the app; the status is reported safely as `ERROR`.
- **Diagnostics UI:** Open **Manage → Settings / About & Legal → "अभिभावक-लिंक जाँच" (Parent link check)** to see live App Check status:
  - `OFF` (Remote Config `app_check_enabled = false`)
  - `ON` (active provider: `PlayIntegrityAppCheckProviderFactory` or `DebugAppCheckProviderFactory`)
  - `ERROR` (non-sensitive error message; app continues functioning)
- **Permissions:** No new dangerous permissions are required in `AndroidManifest.xml`. Play Integrity uses existing `INTERNET` + Google Play Services.
- **Zero hardcoded secrets:** No debug tokens or secrets are stored in source code or copied from the Parent app.

---

## 2. Exact Owner Steps in Firebase Console & Google Play Console

### Step 1 — Register Play Integrity for the Release App
1. Open **Google Play Console** → your **School Report Card** app → **Test and release → Setup → App integrity** (or **App signing**).
2. Copy the **App signing key certificate SHA-256** fingerprint.
3. Open **Firebase Console** → Project Settings → **Your apps** → select the main Android app (`com.aistudio.schoolreportcard.*`).
4. Under **SHA certificate fingerprints**, verify the Play App Signing **SHA-256** is added (add it if missing).
5. In **Firebase Console → Build → App Check → Apps**, click the main Android app → **Play Integrity** → enter/confirm the SHA-256 fingerprint and link your Google Play Console project (if prompted) → **Save**.

### Step 2 — Register a Debug Token for Your Test Phone (Debug Builds Only)
1. Install a debug build on your test phone.
2. Temporarily flip `app_check_enabled = true` in Remote Config (or target a Remote Config condition for your debug/test cohort).
3. Open Logcat filtered by `DebugAppCheckProvider` and copy the one-time UUID printed by Firebase (`Enter this debug secret into the allow list in the Firebase Console...`).
4. In **Firebase Console → App Check → Apps** → main Android app → overflow menu (`⋮`) → **Manage debug tokens** → **Add debug token** → paste the UUID → **Save**.
5. **Never** commit or paste that debug token into Git, `.env`, or app source code.

### Step 3 — Create the Remote Config Flag (`app_check_enabled`)
1. Open **Firebase Console → Run → Remote Config**.
2. Add parameter:
   - **Parameter key:** `app_check_enabled`
   - **Data type:** `Boolean`
   - **Default value:** `false`
   - **Description:** `Gradual rollout switch for Firebase App Check (Play Integrity in release, Debug provider in debug).`
3. Click **Publish changes**.

### Step 4 — Safe Phased Rollout (Both Apps)
1. Ship this update of **School Report Card (main app)** to Play Store with `app_check_enabled = false`.
2. Ship the matching update of the **Parent app** with App Check readiness enabled (also Remote Config gated).
3. Flip `app_check_enabled = true` in Firebase Remote Config (you may roll out via a percentage condition first, e.g., 10% → 50% → 100%).
4. Keep **Enforcement = Unenforced (Monitor mode)** in **Firebase Console → App Check → APIs** (Cloud Firestore & Authentication).
5. Monitor **App Check → APIs → Cloud Firestore** and **Authentication** metrics for at least 7–14 days until:
   - Both Main app and Parent app users have upgraded, **and**
   - Verified requests exceed **`> 99%`** of total traffic (and unverified traffic is near zero / only bots).
6. Only then enable **Enforce** on Cloud Firestore (and Authentication if desired).

### Step 5 — Instant Rollback
- Before enforcement is turned on: set `app_check_enabled = false` in Firebase Remote Config and publish. Clients stop initializing App Check on next launch.
- After enforcement is turned on: disable **Enforce** in **Firebase Console → App Check → APIs** immediately if legitimate users report sudden `PERMISSION_DENIED` errors.
