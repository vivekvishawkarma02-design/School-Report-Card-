# Local Data Isolation Audit (`LOCAL-ISO-1`) — Main App (`com.vivek.schoolreportcard`)

> **Scope & safety note:** This is an audit-only task. **Zero production files (`app/src/main/`) were modified.** All new automated checks live in `app/src/test/java/com/example/LocalDataIsolationAuditTest.kt` using synthetic fake data only.

## 0. Summary Verdict

**1 असली cross-user रिसाव मिला (Unscoped Room DB `school_report_card.db`),** साथ ही **8 छोटे/सैद्धांतिक सफ़ाई के अंतर** (`HomeLocalPrefsStore`, `ChildSummaryPublisher.retryQueue/pendingByKey`, `ImageUtils.decodedLogoCache`, `AppLockController` in-memory state on Settings sign-out, 13 `cacheDir` PDF/export फोल्डर, `EmailVerificationGateScreen` ad cache, `OfflinePrefsStore` के non-uid keys, और `CrashReporter` cached keys)।

## 1. Phase 0 Checks & Repository State

- `app/build.gradle.kts:21` → `applicationId = "com.vivek.schoolreportcard"` (**PASS**).
- `GIT=no` (workspace में `.git` directory नहीं है; branch `local-iso-1`, `git diff`, या push नहीं किया जा सकता)।
- `firestore.rules` SHA-256 (not modified by `LOCAL-ISO-1`): `2690793cb6cf09bfc1eb624e8ca8370dcf7a4126977c35a0932ca1907223b57d` (`135,289 B`, `maxScope=95 <= 100`, `total=351`; earlier `CS-BUDGET-1` files `tests/firestore.cs-budget-equivalence.test.js` and `tests/cs-budget-decisions.snapshot.json` are also present on disk, untouched by this audit).
- Protected snapshots untouched:
  - `tests/rules-decisions.snapshot.json`: `a85f91f1b64c623868f3129d55a554e5b00a546aecc035a5bfc5fe17baa410cb`
  - `tests/d4b-phase0-decisions.snapshot.json`: `f5e01dca17089cae735e31219334c51cf07cad8422a1d143cdb62ded25341f08`

## 2. Phase 1 — Complete Local Stores Inventory

| Store | Backing / Name | Data Held | Scoped by `(uid, orgId)`? | Primary Readers / Writers |
|---|---|---|---|---|
| **Room DB** | `school_report_card.db` (`AppDatabase` v7, `fallbackToDestructiveMigration(true)`) | 9 tables: `schools`, `class_groups`, `school_classes`, `school_settings`, `subjects`, `students`, `marks`, `co_scholastic`, `term_info` (`Entities.kt:8-258`) | **NO** — zero `uid` or `orgId` columns | Write: `ReportCardRepository.importLegacyBackup` (`SchoolViewModelReportsAndBackup.kt:380`). Read: `OrgSessionViewModel.inspectLocalPhoneData` (`:313`), `SchoolViewModel.uploadLocalRoomDataToCloud` (`SchoolViewModelMembersAndOrg.kt:845`). |
| **OfflinePrefsStore** | SharedPrefs `school_report_offline_sync_prefs` (`OfflinePrefsStore.kt:950`) | Last org/school/session/route, auth method, pending marks/timetable/phase6, receipt seq, ad caps/server time, ID card print settings, pending Play purchase tokens, org sub/plan cache, lapsed notice marker, Hindi toggle, app lock, crash reporting, screenshot protection | Mixed — user keys (`uid`), org keys (`orgId`), global keys (`q1c_id_card_settings_*`, `pending_play_purchase_verifications`, `ads_last_active_org_id_global`, `rcp_seq_*`) | `OrgSessionViewModel`, `SchoolViewModel`, `AuthManager`, `AppLockController`, `CrashReporter`, Ads/Billing. |
| **HomeLocalPrefsStore** | SharedPrefs `school_report_home_prefs` (`HomeLocalPrefsStore.kt:92`) | Pinned Home shortcuts, recent searched student doc IDs (max 6), onboarding checklist dismissed flag | Shortcuts & recents: `uid` + `roleKey`/`schoolDocId`. Checklist flag: **`orgId` + `schoolKey` only (NO `uid`)** (`:88-89`) | Home UI & search history. |
| **AppearancePrefsStore** | SharedPrefs `school_report_appearance_prefs` (`AppearancePreferences.kt:94`) | Dark mode, liquid glass, vibration feedback | Device-level (no PII) | App theme/chrome. |
| **MaskedErrorLog** | SharedPrefs `masked_error_diagnostics` + in-memory cache (`MaskedErrorLog.kt:167-182`) | Scrubbed diagnostic error codes/hints | Global (scrubbed) | `CrashReporter`, `StartupSafetyManager`, Settings diagnostics. |
| **Firestore Local Cache** | PersistentCacheSettings (`AuthManager.kt:58-63`) | Offline Firestore documents & queued writes | Per-project DB (cleared as whole on sign-out) | All cloud repositories. |
| **SharedCollectionListeners** | In-memory `ConcurrentHashMap` (`SharedCollectionListeners.kt:224`) | Active Firestore snapshot listeners & read-meter counters | Keyed by org/collection | `OrgSessionViewModel`, `SchoolViewModel`, `AuthManager`. |
| **ChildSummaryPublisher** | In-memory (`ChildSummaryPublisher.kt:287-297`, companion WeakRef registry `:860`) | `lastPublishedHash`, `knownDocExists`, `diagnosticsByChildKey`, `calendarDebounceJobs`, **`pendingByKey`**, **`retryQueue`**, `debounceJob`, `retryJob`, `manualSyncJob` | Keyed by `orgId::childKey` | `SchoolViewModel`, `AuthManager`, `OrgSessionViewModel`. |
| **BusSummaryPublisher / BusViewerPublisher / BusRoutePublisher** | In-memory per-ViewModel instance (`BusSummaryPublisher.kt:130-136`, `BusViewerPublisher.kt:94-101`, `BusRoutePublisher.kt`) | Pending/retry queues, hash maps, guardian UID cache, diagnostics | Keyed by `orgId::busKey` | `SchoolViewModel` (cleared in `onCleared()` `:1470-1472`). |
| **ImageUtils.decodedLogoCache** | In-memory `LruCache<String, Bitmap>(24)` (`ImageUtils.kt:26`) | Decoded school logo Bitmaps | Keyed by `length:hashCode:maxDimPx` (**no `uid`/`orgId`**) | `resolveSchoolLogoBitmap` (`:169`). |
| **AppLockController** | In-memory `_uiState` (`AppLockController.kt:101-109`) + `OfflinePrefsStore` | `isEnabled`, `isLocked`, `graceDelay`, `deviceCapability` | Device-level | `MainActivity`, `SchoolReportCardApp`, `AppLockScreen`, Settings. |
| **Crash files (`filesDir`)** | `last_crash_stacktrace.txt` (`StartupSafetyAndCrashHandler.kt:66`), debug-only `debug_last_crash.txt` (`DebugCrashStore.kt:18`) | Scrubbed crash stacktrace | Device-level (scrubbed via `CrashLogScrubber` / `DebugCrashStore.scrub`) | Startup crash screen & debug crash viewer. |
| **CrashReporter keys** | In-memory `ConcurrentHashMap` (`CrashReporter.kt:268-269`) | Whitelisted non-PII keys (`appVersion`, `buildType`, `screen`, `language`, `theme`, `planId`, `lockEnabled`, `role`) | Global (non-PII) | `CrashReporter`. |
| **AdMob preloaded ads & AdDiagnosticsStore** | In-memory (`AdMobController.kt:615`, `AdDiagnosticsStore.kt:21`) | Preloaded ad objects, technical ad status | Global (no PII) | `SchoolReportCardApp`, `SchoolViewModelObservers`, `SchoolViewModelAdsAndBilling`. |
| **PDF / export / share `cacheDir`** | 13 subdirs: `reports`, `backups`, `timetables`, `phase7_reports`, `phase8_attendance_pdfs`, `phase9_fee_pdfs`, `phase9_register_pdfs`, `phase10_pdfs`, `phase11_pdfs`, `marksheet_register`, `timetable_pdfs`, `exports`, `shared_pdfs` | Generated report cards, fee receipts, attendance/register/salary/DPDP/library/TC PDFs, JSON backups | **NO** — flat cache subdirs | PDF generators & `WhatsAppIntentLauncher`. No UI lists these files back. |
| **Repository pagination cursors** | Instance-scoped `ConcurrentHashMap` in `FeesRepository`, `StockCatalogRepository`, `CertificatesCashBookEnquiryRepository`, `SessionPromotionAndBackupRepository`, `StudentsAndMarksCloudRepository`, `DiaryAndBirthdaysRepository`, `OrgMembersAndRolesRepository`, `StudentAttendanceRepository`, `MarksheetRegisterRepository` | `DocumentSnapshot` cursors keyed by `orgId`/`schoolId` | Instance-scoped (tied to `SchoolViewModel`) | Recreated per `(uid, orgId)` ViewModel key (`SchoolReportCardApp.kt:495`). |
| **WorkManager** | None | — | — | Not used anywhere in `app/src/main` or `app/src/debug`. |

## 3. Phase 2 — Four Lifecycle Events Matrix

| Store | 1. Sign-out (`AuthManager.kt:550-579` / `SchoolReportCardApp.kt:331-341`) | 2. Org Switch A→B (`OrgSessionViewModel.kt:334-356`) | 3. Different User Sign-in (same phone) | 4. Account Deletion (`OrgSessionViewModel.kt:645-687` → `SchoolReportCardApp.kt:547,564`) |
|---|---|---|---|---|
| **Room DB (`school_report_card.db`)** | **NOT cleared** | **NOT cleared** | **EXPOSED to User B** (`inspectLocalPhoneData` `:309-332`, onboarding banner `OrgOnboardingScreens.kt:332-340`, auto-dialog `SchoolReportCardApp.kt:515`, upload `:836-889`) | **NOT cleared** |
| **OfflinePrefsStore** | Cleared via `clearAll()` (`AuthManager.kt:574`), preserves only 3 device keys (`first_install_ms`, `last_known_server_now_ms`, `crash_reporting_enabled`) | Not cleared (intentional; per-uid/org keys except global `q1c_id_card_settings_*`, `pending_play_purchase_verifications`, `dismissed_lapsed_sub_notice_*`, `rcp_seq_*`) | Clean after sign-out; **not** isolated if an orgId were somehow shared without sign-out | Cleared twice (`OrgSessionViewModel.kt:673` + `performSignOut()`) |
| **HomeLocalPrefsStore** | **NOT cleared** | Not cleared; `onboardingChecklistKey` lacks `uid` (`:88-89`) | Shortcuts & recents isolated by `uid`, **but User A's recent student doc IDs stay on disk** and `onboardingChecklistKey` collides if both users join same org/school | **NOT cleared** |
| **AppearancePrefsStore** | Preserved (device preference) | Preserved | Device preference (no PII) | Preserved |
| **MaskedErrorLog** | Cleared (`AuthManager.kt:573`) | Not cleared (scrubbed diagnostics) | Clean after sign-out | Cleared via `performSignOut()` |
| **Firestore Local Cache** | `terminate().await()` + `clearPersistence().await()` (`AuthManager.kt:77-87,575`); note exceptions are swallowed silently in release | Kept (Firestore isolates by org query; rules enforce auth) | Clean if `clearPersistence()` succeeded | Cleared via `performSignOut()` |
| **SharedCollectionListeners** | `clearAll()` (`AuthManager.kt:571`) | `clearOrg(prevOrgId)` (`OrgSessionViewModel.kt:337,347`, `SchoolViewModel.kt:1468`) | Clean | Cleared via `performSignOut()` |
| **ChildSummaryPublisher** | `clearSessionCaches()` (`AuthManager.kt:572`) — **misses `pendingByKey`, `retryQueue`, `debounceJob`, `retryJob`, `manualSyncJob`!** | Same partial clear (`OrgSessionViewModel.kt:338,349`, `SchoolViewModel.kt:1469`) | **Pending/retry items from User A remain queued in memory** (Firestore rules still block unauthorized org writes) | Same partial clear |
| **Bus publishers** | Destroyed via `SchoolViewModel.onCleared()` (`:1470-1472`) | Destroyed via ViewModel key change (`SchoolReportCardApp.kt:495`) | Clean | Destroyed |
| **ImageUtils.decodedLogoCache** | **NOT cleared** (`clearLogoCache()` has 0 callers!) | **NOT cleared** | Process-lifetime `LruCache` retains decoded logos | **NOT cleared** |
| **AppLockController** | Lock-screen sign-out calls `disableAppLock()` (`:450-453`); **Settings sign-out does NOT reset in-memory `_uiState`!** | N/A (device lock) | Same process: **User B sees `isEnabled=true` in memory** even though prefs were wiped | Same gap as Settings sign-out |
| **Crash files (`filesDir`)** | NOT cleared (cleared only when user taps Continue on crash screen) | NOT cleared | Scrubbed non-PII stacktrace | NOT cleared |
| **CrashReporter keys** | NOT cleared (`role`, `screen`, `planId` stay cached until overwritten) | Overwritten when updated | Whitelisted non-PII only | NOT cleared |
| **AdMob preloaded ads** | Cleared in `performSignOut()` (`SchoolReportCardApp.kt:332`); **missed on EmailVerificationGate sign-out (`:193-199`)** | Handled by `SchoolViewModelObservers.kt:152` | Clean on normal sign-out | Cleared via `performSignOut()` |
| **PDF/export `cacheDir` (13 subdirs)** | **NOT cleared** | **NOT cleared** | Files remain on disk; `cleanupStaleShareCache` (`WhatsAppIntentLauncher.kt:235-254`) only cleans 3 dirs older than 24h | **NOT cleared** |

## 4. Leak Classification

### असली (Real Leak — Proven in Code & Test)
1. **Unscoped Room DB (`school_report_card.db`) cross-user exposure & one-tap upload into another user's org**
   - **Evidence:**
     - `Entities.kt:8-258`: All 9 tables have zero `uid` or `orgId` columns.
     - `SchoolViewModelReportsAndBackup.kt:379-382`: Even in **cloud mode**, `confirmLegacyBackupImport` calls `localRepo.importLegacyBackup(payload, target)` — permanently writing User A's real school/students/marks into `school_report_card.db` and **never deleting them** after upload.
     - `AuthManager.kt:550-579`, `OrgSessionViewModel.kt:334-356, 645-687`: Room DB is never cleared on sign-out, org switch, or account deletion (zero callers of `clearAllTables()` or `deleteDatabase()` in `app/src/main`).
     - `OrgSessionViewModel.kt:309-332`: `inspectLocalPhoneData()` reads `localRepo.getFullBackupSnapshot()` for **any** signed-in user (`currentUserId` ignored).
     - `OrgOnboardingScreens.kt:332-340`: User B immediately sees: `"Existing local data found on this phone (X school(s), Y student(s)). After creating an organisation, you can upload it to the cloud in one tap."`
     - `OrgSessionViewModel.kt:494-500` + `SchoolReportCardApp.kt:515` + `WorkspaceShellScaffold.kt:353`: When User B creates an org, `LocalDataMigrationDialog` (`CloudMigrationAndOrgDialogs.kt:560`) **auto-opens**!
     - `SettingsDataAndAccountGroups.kt:561-571`: Admin User B also sees `"Upload This Phone's Data (Y students)"` inside Settings.
     - `SchoolViewModelMembersAndOrg.kt:836-889`: Tapping upload calls `uploadLocalBackupToOrganisation` to copy User A's entire Room DB into User B's cloud org — **and leaves Room untouched afterward** for User C too.
   - **Risk:** High on shared school phones / hand-me-down phones / multi-account devices (especially after any legacy v1/v2 backup import).

### छोटे / सैद्धांतिक (Small / Limited / Defense-in-Depth)
2. **`HomeLocalPrefsStore` (`school_report_home_prefs`) not cleared on sign-out or account deletion** (`AuthManager.kt:550-579`, `HomeLocalPrefsStore.kt:88-92`)
   - `onboardingChecklistKey(orgId, schoolKey)` lacks `uid` (collides across two users in same org/school).
   - `n6h_recent_students_*` IS uid-scoped (not shown to User B in UI), but leaves User A's recent student doc IDs on disk after sign-out/account deletion.
3. **`ChildSummaryPublisher.clearSessionCaches()` misses pending/retry state** (`ChildSummaryPublisher.kt:287-295, 693-701`)
   - Does not clear `pendingByKey`, `retryQueue`, or cancel `debounceJob`/`retryJob`/`manualSyncJob` (unlike `BusRoutePublisher.clearSessionCaches()` which does). Firestore rules still block unauthorized cross-org writes, so impact is mainly wasted retries/errors and stale in-memory payloads.
4. **`AppLockController` in-memory state stays enabled after Settings sign-out** (`SchoolReportCardApp.kt:331-341` vs `AppLockController.kt:450-453`)
   - `OfflinePrefsStore.clearAll()` clears `q1b_app_lock_enabled` on disk, so after process restart User B is unlocked. Within the **same process**, User B sees `isEnabled = true` and could be unexpectedly locked out until signing out from the lock screen or restarting the app.
5. **`ImageUtils.decodedLogoCache` never evicted** (`ImageUtils.kt:26-30`)
   - `clearLogoCache()` has zero callers in `app/src/main`. Low UI risk (cache key requires knowing logo Base64 length+hash), but keeps decoded school logo bitmaps in RAM after sign-out/account deletion.
6. **13 PDF/export `cacheDir` subdirectories never cleared on sign-out or account deletion** (`WhatsAppIntentLauncher.kt:235-254`)
   - Only `reports`, `backups`, `timetables` older than 24h are cleaned; the other 10 (`phase7_reports`, `phase8_attendance_pdfs`, `phase9_fee_pdfs`, `phase9_register_pdfs`, `phase10_pdfs`, `phase11_pdfs`, `marksheet_register`, `timetable_pdfs`, `exports`, `shared_pdfs`) persist until Android evicts cache. No app UI lists them back, so risk is on-disk residue (file manager/backup/forensic) rather than in-app UI leak.
7. **`EmailVerificationGateScreen` sign-out skips `AdMobController.clearPreloadedAds()`** (`SchoolReportCardApp.kt:193-199`).
8. **`OfflinePrefsStore` non-uid-scoped keys** (`q1c_id_card_settings_*`, `pending_play_purchase_verifications`, `dismissed_lapsed_sub_notice_*`, `rcp_seq_*`, `ads_last_active_org_id_global`): Cleared on sign-out via `clearAll()`, so safe across sign-out — only relevant if switching orgs or if `clearAll()` fails. Note `FirestoreProvider.clearLocalAccountCache` (`AuthManager.kt:77-87`) swallows exceptions silently in release.
9. **`CrashReporter` cached keys (`role`, `screen`, `planId`)** not reset on sign-out (whitelisted non-PII only).

### ज़रूरी नहीं (Not a Leak / Safe by Design)
- `AppearancePrefsStore` (dark mode, glass, vibration) — device UI preferences, no PII.
- `OfflinePrefsStore` 3 preserved keys (`p16a_first_install_ms`, `l1b_last_known_server_now_ms`, `q1b_crash_reporting_enabled`) — device-level anti-tamper & opt-in diagnostic flag.
- `StartupSafetyManager` (`last_crash_stacktrace.txt`) & `DebugCrashStore` (`debug_last_crash.txt`) — scrubbed, device diagnostics.
- `AdDiagnosticsStore` — technical ad lifecycle signals only (no PII).
- Repository `ConcurrentHashMap` pagination cursors — instance-scoped inside `SchoolViewModel` keyed by `(uid, orgId)`.

## 5. New Automated Tests (`app/src/test/java/com/example/LocalDataIsolationAuditTest.kt`)

### Always-run tests (6)
1. `offlinePrefs_clearAll_removesUserAndOrgKeys_andPreservesOnlyDeviceKeys`
2. `maskedErrorLog_clear_clearsMemoryAndPrefs`
3. `homeLocalPrefs_shortcutsAndRecentStudents_areUidScoped`
4. `appLockController_signOutFromLockScreen_disablesAndUnlocks`
5. `whatsappCleanupStaleShareCache_deletesOnlyOldFilesInThreeLegacyDirs` (documents 3-dir limit)
6. `roomDb_legacyImportBaseline_survivesSignOutCleanup_provingUnscopedPersistence` (factual baseline)

### Gated real-leak tests (`RUN_KNOWN_ISSUES=1`, NOT `@Ignore`) (5)
1. `knownIssue_roomDb_userADataMustNotSurviveSignOutForUserB`
2. `knownIssue_homeLocalPrefs_onboardingChecklistAndRecentIdsMustBeClearedOnSignOut`
3. `knownIssue_childSummaryPublisher_clearSessionCachesMustClearRetryQueue`
4. `knownIssue_appLockController_settingsSignOutMustResetInMemoryState`
5. `knownIssue_imageUtils_decodedLogoCacheMustBeClearedOnSignOut`

## 6. Fix Options (Waiting for Owner Approval — No Production Changes Made)

### Real Leak #1: Unscoped Room DB (`school_report_card.db`)
- **Option A — In-memory legacy converter + ownerUid marker on existing DB (Recommended minimum-risk)**
  - In `confirmLegacyBackupImport`, convert in an **in-memory or temp Room DB** (`Room.inMemoryDatabaseBuilder`) and delete immediately in `finally`.
  - For pre-existing `school_report_card.db`, store an `ownerUid` marker in a preserved meta pref when data is written; only show migration banner/auto-dialog when `ownerUid == currentUid || ownerUid == null` (legacy pre-cloud upgrade).
  - *Data-loss risk:* Low (preserves genuine offline legacy v1/v2 user data until they upload or explicitly clear).
  - *Test plan:* Robolectric test verifying legacy import leaves zero rows in `school_report_card.db`, and User B does not see User A's tagged DB.
- **Option B — Clear Room DB on sign-out & account deletion (with confirmation dialog when unsynced local rows exist)**
  - On sign-out/delete-account, if Room has non-sample rows, prompt user ("Keep offline backup / Clear this phone's local data before signing out"). On account deletion, wipe unconditionally after re-auth.
  - *Data-loss risk:* Medium if user taps "Clear" before uploading; prevents accidental wipe by prompting.
  - *Test plan:* Robolectric test for sign-out choice + unconditional wipe on account deletion.
- **Option C — Full multi-user scoping in Room (`ownerUid` column + Room migration v7→v8)**
  - Add `ownerUid`/`orgId` columns or separate DB file per UID (`school_report_card_<uid>.db`).
  - *Data-loss risk:* High complexity (schema migration required; current DB has `fallbackToDestructiveMigration(true)` so a migration bug would wipe legacy data!).
  - *Test plan:* Full Room MigrationTestHelper v7→v8 suite + multi-account Robolectric tests.

### Separate List: Small, Safe Fixes (Zero Data-Loss Risk)
1. Call `ImageUtils.clearLogoCache()` inside `GoogleAuthHelper.signOutAndClearLocalCache` and `SchoolViewModel.onCleared()`.
2. Clear `pendingByKey`, `retryQueue`, and cancel `debounceJob`/`retryJob`/`manualSyncJob` inside `ChildSummaryPublisher.clearSessionCaches()`.
3. Call `appLockController?.disableAppLock()` (or refresh `_uiState` from prefs) inside `SchoolReportCardApp.performSignOut()`.
4. Clear `school_report_home_prefs` (`HomeLocalPrefsStore`) on sign-out and account deletion, AND scope `onboardingChecklistKey` by `uid`.
5. Delete all 13 `cacheDir` PDF/export/backup subdirectories on sign-out and account deletion, and expand `cleanupStaleShareCache` to cover all 13 subdirs.
6. Call `AdMobController.clearPreloadedAds()` in `EmailVerificationGateScreen`'s `onSignOutClick`.
7. Add non-debug error telemetry (`MaskedErrorLog.record` / `CrashReporter.recordNonFatal`) if `FirestoreProvider.clearLocalAccountCache()` fails instead of swallowing silently in release.
8. Reset `CrashReporter`'s cached `role`/`screen`/`planId` keys on sign-out.
9. Clear `orgId`-scoped prefs (`dismissed_lapsed_sub_notice_$orgId`, `p16a_org_sub_*_$orgId`, `n7_org_plan_doc_$orgId`) when `deleteOrganisation()` succeeds.

### `"OWNER TO CONFIRM"` Questions
1. Are there still real users upgrading directly from the old offline-only v1/v2 app (`school_report_card.db`), or should legacy Room migration be kept only behind an explicit "Import Old Local Data" button?
2. On sign-out, if `school_report_card.db` has real (non-sample) rows, should we (a) keep them tagged to User A and hidden from User B, (b) prompt to delete, or (c) auto-delete?
3. When `confirmLegacyBackupImport` runs in cloud mode, is switching it to an in-memory converter (zero persistent writes to `school_report_card.db`) acceptable?
4. Should `AppLock` remain **device-wide** (reset on sign-out, as documented) — including fixing the Settings sign-out in-memory state gap?
5. Should all 13 `cacheDir` PDF/export subdirectories be wiped on sign-out and account deletion?

## 7. What Was NOT Verified
- Real physical phone testing with two real Google/email accounts switching back and forth.
- Full 150-file `:app:testDebugUnitTest` sweep (timed out at 15-min RPC limit before restart); targeted `LocalDataIsolationAuditTest` verified in both default and `RUN_KNOWN_ISSUES=1` modes.
- Live Firestore `clearPersistence()` failure behavior on low-storage Android devices or while listeners are actively writing.
- Android Auto Backup / device-to-device transfer behavior (`allowBackup` / `data_extraction_rules.xml` runtime behavior on a real device).
