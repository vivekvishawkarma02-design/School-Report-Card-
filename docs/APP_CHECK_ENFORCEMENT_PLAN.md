# Firebase App Check Multi-App Enforcement Plan (B6 — Main + Parent + Driver)

> **Current State:** Client readiness is implemented and **OFF by default** (`app_check_enabled = false`) in the Main app (`com.vivek.schoolreportcard`). **Do NOT click "Enforce" in Firebase Console on Cloud Firestore or Firebase Auth until ALL THREE apps (Main, Parent, and Driver) are shipped to production AND metrics show `> 99%` verified requests across every active client.**

---

## 1. Prerequisites Across All 3 Android Apps

1. **Main App (`com.vivek.schoolreportcard`)**
   - Uses `PlayIntegrityAppCheckProviderFactory` in release (`debugImplementation(libs.firebase.appcheck.debug)` in debug).
   - Controlled via Firebase Remote Config key `app_check_enabled` (default `false`).
   - Diagnostics status visible in-app (`OFF` / `ON` / `ERROR`).
2. **Parent App & Transport Driver App (Separate Repositories)**
   - Both companion apps share the same Firebase project and Firestore named database (`ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`).
   - If Firestore App Check enforcement is enabled before Parent and Driver ship Play Integrity + Remote Config gating, every Parent and Driver user immediately receives `PERMISSION_DENIED`.

---

## 2. Step-by-Step Console & Rollout Procedure

### Phase A — Register Certificates & Play Integrity (Do Before Production Rollout)
1. **Play Console → App integrity → App signing** (repeat for Main, Parent, and Driver apps):
   - Copy each app's **App signing key certificate SHA-256** (and Upload Key SHA-256 for pre-release internal tracks).
2. **Firebase Console → Project Settings → Your apps**:
   - Add Play App Signing **SHA-256** and **SHA-1** to each registered Android app (`com.vivek.schoolreportcard`, Parent package ID, Driver package ID).
3. **Firebase Console → App Check → Apps**:
   - Link **Play Integrity** provider for each Android app and set token TTL cleanly (default `1 hour`, or `2–4 hours` for school areas with intermittent network).
   - Add per-device **Debug tokens** ONLY manually in Console from Logcat (`DebugAppCheckProvider`) for developer phones — **never** commit debug tokens in source control or `.env`.

### Phase B — Phased Activation (Monitor / Unenforced Mode)
1. Ship Main, Parent, and Driver app updates with `app_check_enabled = false`.
2. In **Firebase Console → Remote Config**, keep **App Check APIs Unenforced** and gradually roll out `app_check_enabled = true`:
   - Day 1–3: `10%` of users (check Crashlytics / non-fatal errors and App Check verified metrics).
   - Day 4–7: `50%` of users.
   - Day 8–14: `100%` of users.
3. Verify in **Firebase Console → App Check → APIs (Cloud Firestore & Firebase Auth)**:
   - Confirmed verified requests `>= 99%` over 7+ consecutive days.
   - Confirm older un-upgraded app versions in active Play Console statistics are `< 1%` (or force-prompt upgrade via Remote Config minimum version notice before enforcement).

### Phase C — Enforcement Cutover
1. Enforce **Cloud Firestore** first in **Firebase Console → App Check → APIs**.
2. Monitor error rates (`PERMISSION_DENIED` / `FAILED_PRECONDITION`) for 48–72 hours.
3. Enforce **Firebase Authentication** and **Cloud Functions (v2 callable)** (`consumeAppCheckToken` / `enforceAppCheck: true`) once Firestore metrics remain clean.

---

## 3. Instant Rollback Procedure (< 1 Minute)

- **During Phase B (Pre-enforcement):** Set Remote Config `app_check_enabled = false` and publish -> clients skip provider setup on next cold launch with zero disruption.
- **During/After Phase C (If genuine users hit `PERMISSION_DENIED`):**
  1. Immediately click **Unenforce** on **Cloud Firestore** and **Authentication** in **Firebase Console → App Check → APIs**.
  2. Optionally set `app_check_enabled = false` in Remote Config if an OEM Play Services regression is isolated.
  3. Capture affected OEM / Android version / Play Integrity verdict diagnostics before re-attempting rollout.
