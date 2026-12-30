# Main App Release Checklist (`com.vivek.schoolreportcard` — C3)

Complete pre-release verification and Google Play rollout steps for **School Report Card (Main App)**.

---

## 1. Versioning & Application Identity

- [ ] Bump `APP_VERSION_CODE` (strictly monotonic integer) and `APP_VERSION_NAME` in `gradle.properties` (or override cleanly via `-PAPP_VERSION_CODE` / `-PAPP_VERSION_NAME` in `.github/workflows/release-aab.yml`).
- [ ] Verify `applicationId` remains `com.vivek.schoolreportcard`, `minSdk = 24`, `targetSdk = 36`, and `debug.keystore` / `signingConfigs` in `app/build.gradle.kts` are untouched.
- [ ] Verify `res/values/strings.xml` `app_name` and `metadata.json` `name` match **`School Report Card`** (`<= 30` chars, no emojis/buzzwords).

---

## 2. Pre-Release Security & Code Verification

Run locally before tagging `v*`:
```bash
bash scripts/run-all-checks.sh --with-emulator --with-gradle
```
Checklist items verified by that suite:
- [ ] `check-firestore-rules-functions.mjs` PASS (`databaseScope <= 100`, `org <= 100`)
- [ ] `check-firestore-rules-size.mjs` PASS (`strippedAst <= 215,000 B`)
- [ ] `check-kotlin-imports.mjs` PASS (all imports resolve cleanly)
- [ ] `firestore.m16-security-audit.test.js` PASS (`A1`..`A6`: tenant isolation, escalation, invites, removed/disabled users, 80+ driver/helper isolation probes, complete org teardown)
- [ ] `firestore.differential.test.js` + all `firestore.*.test.js` PASS
- [ ] `:app:compileDebugKotlin` & `:app:testDebugUnitTest` PASS (`OrgDeleteSubcollectionsCompletenessTest`, `ManifestPermissionAllowListTest`, `SchemaForwardCompatTest`, `M16SecurityAndHardeningTest`, `BrandNeutralityGuardTest`, `ArchitectureSafetyNetsTest`, `AdsM15RulesAndQuickRewardTest`)

---

## 3. Signing, Firebase SHA-256 & Secrets Verification

- [ ] Confirm **Upload Keystore** exists securely outside Git and GitHub Actions Secrets are populated:
  - `UPLOAD_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`
  - `GOOGLE_SERVICES_JSON` (must contain `com.vivek.schoolreportcard` Android client!)
  - `ADMOB_APP_ID`, `ADMOB_BANNER_ID`, `ADMOB_INTERSTITIAL_ID`, `ADMOB_REWARDED_ID`, `ADMOB_APP_OPEN_ID`, `ADMOB_NATIVE_ID` (if AdMob live monetization enabled)
- [ ] **CRITICAL — Play App Signing SHA-256:**
  1. Upload signed `.aab` from `.github/workflows/release-aab.yml` to **Google Play Console (Internal / Closed Testing)** with **Play App Signing** enabled.
  2. Copy **App signing key certificate SHA-1 & SHA-256** from **Play Console → Setup → App integrity → App signing**.
  3. Paste **both** App Signing SHA-1 & SHA-256 into **Firebase Console → Project Settings → Android App (`com.vivek.schoolreportcard`)** (keep Upload Key SHA too for local/CI upload tests). Without Play App Signing SHA-256 in Firebase Console, Credential Manager Google Sign-In fails (`ApiException: 10`) for all Play Store users!
- [ ] Re-download `google-services.json` if OAuth clients changed and update `GOOGLE_SERVICES_JSON` secret in GitHub.

---

## 4. Legal, Play Console & Staged Rollout

- [ ] Host `legal-site/privacy-policy.html`, `legal-site/account-deletion.html`, `legal-site/support.html` over HTTPS, configure `LEGAL_PRIVACY_POLICY_URL`, `LEGAL_DELETE_ACCOUNT_URL`, and `LEGAL_SUPPORT_URL` via Gradle properties or CI secrets (`app/build.gradle.kts`), and confirm **`LAWYER/CA MUST APPROVE`** legal text sign-off.
- [ ] Verify Play Console **Data safety** (`docs/PLAY_DATA_SAFETY.md`), **Ads**, **Target audience = `18 and over`**, and **App access** reviewer demo credentials.
- [ ] Run **Closed Testing / Internal Testing** smoke checks on real signed Play App Signing install (Google Sign-In, offline persistence, PDF export & WhatsApp share, Billing SKU check, App Lock + optional Screenshot toggle).
- [ ] Roll out staged Production (`10% -> 25% -> 50% -> 100%`) monitoring **Android Vitals** & **Firebase Crashlytics** (deobfuscated via `release-proguard-mapping`).
- [ ] Keep **Firebase App Check Enforcement OFF** until Parent & Driver companion apps also ship and verified traffic exceeds `> 99%` (`docs/APP_CHECK_ENFORCEMENT_PLAN.md`).
