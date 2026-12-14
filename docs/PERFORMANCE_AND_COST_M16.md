# Performance, Firestore Cost & Runtime Limits Audit (C5 — TASK M16)

---

## 1. Startup Path (`MainActivity` -> `AuthenticatedSessionHost`)

- **Blocking Work Removed:** Heavy PDF generation, CSV/XLSX parsing, Room migrations, and Bitmap decoding run inside `Dispatchers.IO` or user-triggered coroutines — never on main UI thread at cold start.
- **Startup Guardrails:**
  - `SplashScreen` / `applyOpaqueWindowBackground` sets an opaque canvas background matching Light/Dark theme (`MainActivity.kt`).
  - `AppLockController` gates workspace composition until OS biometric/PIN verification finishes (`FLAG_SECURE` enforced automatically while locked).
  - Remote Config App Check (`app_check_enabled`) & AdMob UMP initialization run guarded inside `runCatching` and never block or crash app launch when offline.

---

## 2. Active Listener & Collection Query Inventory

| Component | Listener / Query Strategy | Bounded? | Home Launch Cost |
|---|---|---|---|
| `OrgAuthAndMembershipRepository` | `users/{uid}` + active `members/{uid}` + `organisations/{orgId}` + `schools` | Single docs / small school list | `~3–5` doc reads |
| `SchoolsCloudRepository` | Scoped per active `(schoolId, session)` with explicit `CollectionQueryLimits` pagination (`<= 500`/batch) + per-slice `.catch` | Yes | Only active school |
| `StudentAttendanceRepository` | Equality query for active school/session + bounded date query + per-slice `.catch` | Yes | Only when Attendance opened or Today summary fetched |
| `SharedCollectionListeners` (`Fee` / `Salary` / `Teachers` / `Timetable` / `Transport`) | Deduplicated shared snapshot listeners keyed by `(orgId, schoolId)` with bounded `.limit(...)` | Yes | Lazy / module-scoped |
| `Privacy & DPDP` (`M6`) | Pure `.get()` on-demand reads (**0 snapshot listeners**) | Yes | **0 reads** |
| `busLive` / `busViewers` / `busTrips` (`M11`/`M12`) | Direct point `.get()` on Diagnostics / "Check Live Bus" ONLY | Yes | **0 reads** |
| `AdsConfig` (`appConfig/adsConfig`) | Single cached doc fetch | 1 doc | 1 doc (cached) |

---

## 3. Estimated Monthly Firestore Quota — 500-Student Active School

Assuming a typical 500-student school with 25 active staff (20 school days/month, average 2–3 sessions/day per teacher/clerk):

- **Monthly Document Reads Estimate:**
  - App launches & membership checks: `25 staff * 25 days * 2 opens * 5 docs ≈ 6,250 reads`
  - Shared school/student/attendance/fees/marks incremental syncs (offline persistence serves unchanged docs from local SQLite/IndexedDB cache): `25 staff * 25 days * 400 incremental doc diffs ≈ 250,000 reads/mo`
  - Companion `childSummaries` (500 parents opening daily) + `busSummaries` (5 buses): `~150,000 reads/mo`
  - **Total Active Org Footprint:** **~400K–600K reads/month** (well inside affordable Blaze operational envelopes; single-student summary docs ensure Parent app spends `1–2 reads` per open instead of full school scans).
- **Monthly Document Writes Estimate:**
  - Daily attendance (`~500 students / 15 classes` batch or aggregated day docs): `~15–40 writes/day ≈ 1,000 writes/mo`
  - Fee receipts + marks + audit logs + `childSummaries` incremental hash-skipped publishes (`BusSummaryPublisher` & `ChildSummaryPublisher` skip unchanged hashes!): `~15,000–35,000 writes/mo`.
  - **Total Writes:** **< 50K writes/month** per 500-student org.

---

## 4. Compatibility, Memory & Binary Size Limits

- **SDK Compatibility (`app/build.gradle.kts`):** `minSdk = 24` (Android 7.0 Nougat) through `targetSdk = 36` / `compileSdk = 36.1`. Verified runtime checks handle API `< 26` / `< 28` / `< 31` (`BiometricPrompt`, dynamic colors, Photo Picker fallback, `FLAG_SECURE`, edge-to-edge `enableEdgeToEdge`).
- **Bitmap & Import Memory Caps:**
  - Photos (`ImageUtils`): Compressed to `< 150 KB` JPEG Base64 before Firestore storage (`1 MiB` document limit headroom).
  - Bulk Student XLSX / CSV Import (`BulkStudentImportEngine.kt`): Bounded to `MAX_CSV_CHARS = 5_000_000`, `MAX_CSV_ROWS = 25_000`, `MAX_ZIP_ENTRIES = 256`, `MAX_XLSX_ENTRY_BYTES = 5 MB`, `MAX_XLSX_TOTAL_BYTES = 10 MB`.
  - PDF Generation & Stale Cache (`WhatsAppIntentLauncher.cleanupStaleShareCache`): Cleans cached export artifacts older than `24 hours`.
- **APK/AAB Shrink:** `isMinifyEnabled = true`, `isShrinkResources = true`, no unused dependencies uncommented in `app/build.gradle.kts`, and `dependenciesInfo { includeInApk = false; includeInBundle = true }`.
