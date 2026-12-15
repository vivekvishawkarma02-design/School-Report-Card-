# Unfinished Code, Placeholders, Legacy Dead Paths & Manual Workarounds

> **Audit Scope:** Full static scan across `app/src/main/java/com/example/` (235+ Kotlin source files) and `docs/`.
> **Comment Markers Scan:** `grep -rnIE 'TODO|FIXME|HACK|XXX|NotImplementedError|Coming soon|placeholder'` across `app/src/main/java/com/example/` returned **0 `TODO`/`FIXME`/`HACK`/`XXX`/`NotImplementedError`/`Coming soon` markers** in Kotlin production code! However, **11 concrete unfinished/placeholder/legacy/manual items** were verified directly in code.

---

## 1. Release-Blocking Placeholders & Live Sample Data

| # | Category | Exact File & Line | Verified Code Evidence | Impact & Required Action |
|---|---|---|---|---|
| **UC-1** | **CRITICAL Placeholder URLs** | `app/src/main/java/com/example/domain/LegalConfig.kt:12-14` | `PRIVACY_POLICY_URL = "https://[YOUR_HOST_DOMAIN]/privacy.html"`<br>`DELETE_ACCOUNT_URL = "https://[YOUR_HOST_DOMAIN]/delete-account.html"`<br>`SUPPORT_URL = "https://[YOUR_HOST_DOMAIN]/support.html"` | **Play Store Rejection Blocker.** Opening Privacy Policy, Delete Account, or Support in Settings/Auth launches an invalid placeholder host. Must be replaced with live hosted HTTPS URLs before Play release. |
| **UC-2** | **Live Hardcoded Sample Data Seeder** | `app/src/main/java/com/example/ui/SchoolViewModelStudentsAndMarks.kt:577-639`<br>`app/src/main/java/com/example/ui/SettingsDataAndAccountGroups.kt:834-858,922-933`<br>`app/src/main/java/com/example/data/ReportCardRepository.kt:501-504` | `restoreSampleData()` inserts hardcoded `"Aarav Sharma"`, `"Ananya Verma"`, `"Rohan Gupta"` into the live cloud school; exposed as `"Load Sample Data into ..."` button in Settings (`SettingsDataAndAccountGroups.kt:853`). | Risks polluting live production school registers/fee/attendance lists if an Owner taps it accidentally. Gate behind `BuildConfig.DEBUG` or an explicit demo-only preview screen that never writes to production Firestore. |
| **UC-3** | **Inert Dummy AdMob Guard** | `app/src/main/java/com/example/domain/AdsModelsAndPolicyEngine.kt:281` | `INERT_DUMMY_PREFIX = "ca-app-pub-0000000000000000"` runtime guard against unconfigured production ad unit IDs. | Good safety net — verify real release AdMob IDs are injected in release build config before Play production upload. |

---

## 2. Deprecated & Legacy Code Paths Still Wired in Production

| # | Category | Exact File & Line | Verified Code Evidence | Impact & Required Action |
|---|---|---|---|---|
| **UC-4** | **Legacy Room `AppDatabase` & `ReportCardRepository`** | `app/src/main/java/com/example/data/AppDatabase.kt:26-40`<br>`app/src/main/java/com/example/data/ReportCardRepository.kt:87-607`<br>`app/src/main/java/com/example/ui/SchoolReportCardApp.kt:235`<br>`app/src/main/java/com/example/ui/SettingsDataAndAccountGroups.kt:935-960` | Room `AppDatabase` is still instantiated on every app launch (`SchoolReportCardApp.kt:235`), injected into `OrgSessionViewModel` & `SchoolViewModel`, AND its local JSON Restore dialog (`Restore Multi-School Backup` -> `Replace All: clears current device data`) is still exposed in Settings alongside Cloud ZIP Backup! | Confuses Owners (restoring local JSON touches legacy Room, NOT cloud Firestore) and adds cold-start overhead + maintenance burden. Retire legacy Room backup dialog in Settings or clearly migrate/remove unused Room write paths. |
| **UC-5** | **Legacy Non-Owner `deleteStudent()`** | `app/src/main/java/com/example/ui/SchoolViewModelStudentsAndMarks.kt:103-108` | `fun SchoolViewModel.deleteStudent(student)` checks `canEdit(STUDENTS) || canEditStudentRegister` (non-Owner!) and calls raw `academicRepo.deleteStudent()` without linked-record safety preview, coexisting alongside `SafeRenameAndDeleteViewModelExtensions.kt:293` (`confirmHardDeleteStudent`, Owner-only). | Remove or delegate `deleteStudent()` to `confirmHardDeleteStudent()` so no code path bypasses Owner-only + orphan check. |
| **UC-6** | **Deprecated Ads Fields** | `app/src/main/java/com/example/domain/AdsModelsAndPolicyEngine.kt:118,627` | Two `@Deprecated` interstitial daily-limit fields retained on config/state models. | Clean up once backward-compatibility with older persisted preferences is confirmed. |
| **UC-7** | **Unused Legacy Marks Access Helper** | `app/src/main/java/com/example/domain/OrgAccessModels.kt:487` | `OrgAccessEvaluator.canEditMarksFor` is unused in production UI (replaced by `TeacherWorkloadAccessEvaluator.canEditMarks`, noted in `docs/ROLE_PERMISSION_MATRIX.md:90`), kept only for legacy unit tests. | Migrate remaining legacy tests to `TeacherWorkloadAccessEvaluator` and remove dead helper to prevent accidental misuse. |

---

## 3. Manual-Only / Unimplemented Platform Infrastructure (Known Stubs & Gaps)

| # | Category | Exact File & Line | Verified Code Evidence | Impact & Required Action |
|---|---|---|---|---|
| **UC-8** | **Zero Push Notifications / Background Reminders** | Codebase-wide search (`FirebaseMessaging`, `WorkManager`, `SmsManager` = **0 matches** in `app/src/main/java/com/example/`) | All parent & staff alerts (fee dues, absentees, homework, notices, birthdays, PTM, driver codes) rely solely on manual tap-to-open `WhatsAppIntentLauncher.kt`. | Biggest daily UX friction for schools. Add `WorkManager` local reminders (vehicle doc expiry, enquiry follow-ups, backup overdue, birthdays) immediately (zero Blaze cost), and plan FCM once Cloud Functions/server relay is enabled. |
| **UC-9** | **Manual-Only Transport Plan Activation** | `firestore.rules:1915-1920` (`allow create, update: if false;`), `app/src/main/java/com/example/ui/TransportPlanSummaryCard.kt`, `docs/KNOWN_LIMITATIONS.md:14` | `transportPlan/current` cannot be activated via Google Play Billing — Owner submits a `transportPlanRequests/current` document, and the app developer must manually edit Firestore Console / Admin SDK to activate bus/van GPS slots! | Blocks scalable self-serve transport monetization. Add Google Play Billing SKUs (or verified purchase bridge) for bus/van slot bundles. |
| **UC-10** | **Manual Firebase Console TTL Step** | `docs/DRIVER_DATA_CONTRACT_V1.md:268-286` | `childBusStatus` and `busTrips` write `expireAt`, but automatic deletion requires the project owner to manually run `gcloud firestore fields ttls update expireAt` in Firebase Console/CLI. | Verify TTL is enabled on the live Firebase project; otherwise `childBusStatus` and `busTrips` accumulate forever. |
| **UC-11** | **Cloud ZIP Backup Has Export-Only (No Cloud Restore)** | `app/src/main/java/com/example/ui/BackupExportScreen.kt`, `app/src/main/java/com/example/domain/SessionPromotionImportBackupEngine.kt` | `BackupExportScreen` exports a ZIP archive of org data (and logs `backupExportLogs`), but has **zero Cloud Restore workflow** (the only restore UI in `SettingsDataAndAccountGroups.kt:935` targets legacy local Room JSON!). | A backup that cannot be restored into a cloud org provides disaster-export only, not disaster-recovery. Build a dry-run preview + Owner-only Cloud ZIP Restore wizard. |

---

## 4. Verified Non-Issues (Double-Checked to Avoid False Positives)

- **`ParentLinkSelfTestScreen` (`ParentLinkSelfTestScreen.kt:118`):** Verified **NOT dead** — directly invoked by `ParentLinkSelfTestDialog` (`ParentLinkSelfTestScreen.kt:77-110`), which is wired in `SectionHomePages.kt:320`, `SettingsDataAndAccountGroups.kt:754`, and `ParentBridgeComponents.kt:219`.
- **Zero raw `AlertDialog(` calls:** Verified `0` remaining raw Material `AlertDialog(` across the codebase (all migrated to `AppDialog`/`ConfirmDialog`/`GlassDialog` in UI-M2/M3/M4).
- **Zero `TODO`/`FIXME`/`HACK`/`XXX` comments:** Clean across all 235+ Kotlin files under `app/src/main/java/com/example/`.
