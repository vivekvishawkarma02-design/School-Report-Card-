# Module Depth Audit — Group 6: Backup/UDISE, Schools, Plan/Ads, Privacy/DPDP, Settings, Parent-Link, Auth & Dashboard

> **Audit Scope:** Read-only code inspection of `com.example` (`com.vivek.schoolreportcard`).
> **Status Legend:** `Yes` = Production-depth implementation; `Partial` = Implemented with verified gaps; `No` = Missing; `N/A` = Not applicable.

---

## 24. Backup / Export / UDISE+ Export

**Primary Code:** `BackupExportScreen.kt`, `UdiseExportScreen.kt`, `SessionPromotionImportBackupEngine.kt`, `SessionPromotionImportBackupRepository.kt`, `BackupAndCsvManager.kt`, `StudentInfoModels.kt`, `StudentInfoAndUdiseViewModelExtensions.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Partial** | Full organisation ZIP export (JSON + CSVs, Owner-only) + UDISE+ 12-field validator & CSV export (`UdiseExportScreen.kt`) + legacy local JSON backup/restore (`BackupAndCsvManager.kt`, `SettingsDataAndAccountGroups.kt:935`). **Critical gap:** There is **NO cloud ZIP restore workflow** in `BackupExportScreen.kt` (can export ZIP, cannot restore a cloud org from ZIP if needed; the restore dialog in Settings restores into local Room `BackupAndCsvManager`, NOT full multi-collection cloud Firestore!). |
| 2 | Search & filters | **Yes** | Select schools, include/exclude salary CSV (`BackupExportScreen.kt`); filter UDISE missing fields & duplicate PEN/APAAR (`UdiseExportScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `backupExportLogs` unbounded when opened. ZIP builder serializes in-memory (`ByteArrayOutputStream` in `SessionPromotionImportBackupEngine.kt:11`) — large multi-school orgs with Base64 photos/bill images risk OOM during ZIP generation! |
| 4 | Input validation | **Yes** | Strict UDISE+ 12-field validator (PEN, APAAR, DOB, gender, category, Aadhaar last-4, IFSC, pincode, duplicate check) (`StudentInfoModelsAndUdiseExportTest.kt`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Backup ZIP & `backupExportLogs` strictly Owner-only (`firestore.rules:1066,1250`); UDISE export restricted to Owner / `students: edit` / `studentRegister: edit` (`AppNavigationRegistry.kt:1029`). |
| 6 | History / audit trail | **Yes** | Writes `backupExportLogs/{id}`, updates `organisation.settings.lastBackupEpochMs` (drives 30-day overdue reminder badge in `AppNavigationRegistry.kt:1006`), and logs org `auditLog` (`targetType = 'backupExport'`). |
| 7 | Reports & summaries | **Yes** | Export contents summary, 30-day backup overdue banner, UDISE readiness % per class (`UdiseExportScreen.kt`). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Yes** | UTF-8 BOM CSVs for Excel Hindi compatibility + full ZIP export via Android SAF (`CreateDocument`). **Gap:** Verify `BackupExportScreen` includes ALL newer M4–M17 collections (`curriculumPlans`, `libraryBooks`, `libraryLoans`, `studentInfo`, `studentDocuments`, `consentRecords`, `feePolicy`, `stockItems`) — inspect reveals `SessionPromotionImportBackupViewModelExtensions.kt` exports core Phase 1–11 collections but **omits newer M4–M6/M8 collections** (`libraryBooks`, `libraryLoans`, `curriculumPlans`, `studentDocuments`, `consentRecords`, `feePolicy`)! |
| 9 | Notifications / messages | **Partial** | In-app 30-day overdue badge (`backupReminderStatus.isOverdue30Days`). No scheduled local notification reminder. |
| 10 | Parent-app visibility | **N/A** | Admin governance tool. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Exports whatever is currently loaded in `SchoolUiState` — **risk:** lazy-loaded modules (`ModuleDemandRegistry.kt`) that were NOT opened during the current session (e.g., Stock, Certificates, Gate, Remarks, Library, Curriculum) may be **empty in `SchoolUiState` during ZIP export** unless explicitly fetched before zipping! |
| 12 | Bulk operations | **Yes** | Multi-school full org ZIP export + full school UDISE CSV export. |
| 13 | Edge cases | **Partial** | Owner-only Salary CSV guard (`canIncludeSalaryInBackup`), UTF-8 CSV formula-injection escaping (`CsvSanitizer` — verify across all CSVs). **Gap:** Unloaded lazy modules producing partial/incomplete backups silently if user exports immediately after app launch! |
| 14 | Data integrity | **Partial** | **High Risk:** Because `BackupExportScreen` reads from `uiState` and 15+ collections are lazy-loaded (`ModuleDemandRegistry.kt`), exporting immediately after cold launch can silently omit lazy collections unless pre-fetched; also omits M4/M5/M6 collections from ZIP manifest. |
| 15 | Test coverage & untested risks | **Yes** | `SessionPromotionImportBackupTest.kt`, `StudentInfoModelsAndUdiseExportTest.kt`, `UdiseAndStudentInfoPrivacyTest.kt`. Untested: backup completeness when lazy modules are unloaded! |
| 16 | Performance & Firestore cost risks | **Partial** | In-memory `ByteArrayOutputStream` ZIP assembly can spike RAM on big orgs; streaming directly to `OutputStream` via SAF is safer. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Guaranteed Pre-Fetch & Full-Collection Cloud ZIP Export** (including Library, Curriculum, StudentInfo, Documents, DPDP, FeePolicy); (b) **Guided Cloud Restore / Dry-Run Preview from ZIP**; (c) **Scheduled Google Drive auto-backup**; (d) **Tally XML / Accountant Excel export pack**. |

---

## 25. Schools Management / Multi-School

**Primary Code:** `SchoolsManagementScreen.kt`, `SchoolsCloudRepository.kt`, `OrgCloudRepository.kt`, `SafeRenameAndDeleteViewModelExtensions.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Create/edit school branches (name, address, mobile, email, logoBase64, classes, class groups, report settings, `openExamsForTeachers`), deactivate (`active = false`), Owner-only delete (`firestore.rules:739`), and multi-school switcher (`SchoolsManagementScreen.kt`). |
| 2 | Search & filters | **Partial** | Active/inactive school list (`SchoolsManagementScreen.kt`). Fine for typical 1–10 branches; no search needed unless >15 branches. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Yes** | Small bounded list (`<= 50` schools per org, `firestore.rules:542`). |
| 4 | Input validation | **Yes** | Validates school name, logo size `<= 220 KB`, class/group caps (`30`/`60`), `classTeacherAttendanceEditDaysBack (0..365)` (`firestore.rules:710-719`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | `settings: edit` manages schools; `teachers: edit` can update `classTeacherNamesBySection`; single-school members read only allowed schools via `get` (`firestore.rules:724-739`). |
| 6 | History / audit trail | **Yes** | Org `auditLog` (`targetType = 'school'/'class'/'section'/'subject'`) + `renameAliases` history. |
| 7 | Reports & summaries | **Partial** | Multi-school pending marks bundle (`SchoolsCloudRepository.kt:104`). Missing **Consolidated Group/Trust Dashboard** (all branches' total enrollment, today's attendance %, total fees collected, total cash balance, total dues side-by-side for a multi-school Owner!). |
| 8 | Export & print | **Partial** | Multi-school ZIP backup supported; no consolidated multi-branch comparison PDF. |
| 9 | Notifications / messages | **N/A** | Admin configuration module. |
| 10 | Parent-app visibility | **Yes** | `schoolDisplayName` published cleanly into `childSummaries` and `busSummaries`. |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Cached school metadata switches offline cleanly. |
| 12 | Bulk operations | **Partial** | Copy class/subject structure from another branch on new school creation (`SchoolTemplateSource.CopyFromSchool`). Missing copy fee structure / calendar / curriculum across branches. |
| 13 | Edge cases | **Partial** | Handles multi-school staff scoping (`allSchools` vs `schools[]`), safe class/subject rename aliases (`renameAliases`). **Gap:** No inter-branch student transfer or consolidated trust-level finance summary. |
| 14 | Data integrity | **Partial** | **Gap:** Owner deleting a school (`firestore.rules:739`) only deletes the `schools/{S}` document — subcollections (`students`, `marks`, `coScholastic`, `termInfo`) and org-level docs (`feeReceipts`, `cashBookEntries`) referencing `schoolId` are NOT cascade-deleted unless full org teardown runs! |
| 15 | Test coverage & untested risks | **Yes** | `SafeRenameAndDeleteN5Test.kt`, `OrgAccessEvaluatorTest.kt`, `ArchitectureSafetyNetsTest.kt`. |
| 16 | Performance & Firestore cost risks | **No** | `SchoolsCloudRepository.kt:104,116` (`observeMultiSchoolPendingBundles`) attaches **unbounded `students` + `marks` listeners on EVERY allowed school** in multi-school orgs — multiplying the marks-listener read explosion by N branches! |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Multi-Branch Executive / Trust Summary Dashboard** (aggregate fees, attendance, enrollment across branches); (b) **School affiliation/UDISE/board-code/GST/PAN fields** on School Profile (needed for TC, Marksheet, and Fee Receipts); (c) **Cascade cleanup or block-delete guard** when deleting a school branch with existing records. |

---

## 26. Plan / Subscription (incl. Ads Eligibility & Consent)

**Primary Code:** `SchoolSubscriptionScreen.kt`, `SchoolPlanEngine.kt`, `BillingManager.kt`, `AdsModelsAndPolicyEngine.kt`, `AdsManager.kt`, `AdConsentManager.kt`, `AdsUiComponents.kt`, `PlanBadgePill.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Google Play Billing Set C school plan subscription (`BillingManager.kt`), 7-day trial initialization (`firestore.rules:1900`), active child count sync (`z6`), UMP ad consent & rewarded ad-free window (`z7`), and Transport Plan request form (`transportPlanRequests/current`). |
| 2 | Search & filters | **N/A** | Single org subscription status + tier comparison cards. |
| 3 | Sorting & pagination | **N/A** | Bounded single-doc `subscription/current` & `appConfig/adsConfig`. |
| 4 | Input validation | **Yes** | Server-side rules prevent client tampering with `subscription` on org doc (`firestore.rules:383`) and enforce strict monotonic rewarded-ad window bounds (`z7`, `firestore.rules:471-488`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Strictly Owner-only purchase/read of `subscription/current` (`firestore.rules:1909-1912`); non-Owners see read-only message (`AppNavigationRegistry.kt:979`). |
| 6 | History / audit trail | **Yes** | `auditLog` (`targetType = 'schoolPlan'`) + Play purchase token hash. |
| 7 | Reports & summaries | **Yes** | Active child count vs plan tier cap, remaining trial days, ad-free reward timer (`SchoolSubscriptionScreen.kt`). |
| 8 | Export & print | **N/A** | Receipts handled by Google Play. |
| 9 | Notifications / messages | **Partial** | In-app grace/expiry/cap warnings; no push/local expiry reminder 3 days before renewal. |
| 10 | Parent-app visibility | **Yes** | Transport plan entitlement (`planTier`, `gpsAllowed`, `adsRequired`, zero pricing) synced to `busSummaries` (`DRIVER_DATA_CONTRACT_V1.md:46-53`). |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Graceful offline entitlement caching & grace window (`SchoolPlanEngine.kt`). |
| 12 | Bulk operations | **N/A** | Org-level single plan. |
| 13 | Edge cases | **Partial** | Handles grace period, downgrade over-limit read-only handling, rewarded ad-free cap (4/window, 8/day), paid-plan zero-ad guarantee. **Gap:** Client-side Play Billing acknowledgement without a server-side RTDN/Cloud Function verifier means subscription renewal/revocation sync relies on the Owner opening the app (`KNOWN_LIMITATIONS.md`). Transport Plan has no Play Billing SKU yet (manual activation). |
| 14 | Data integrity | **Yes** | `activeChildCount` excludes `LEFT`/`ARCHIVED` and sample students; `AdsModelsAndPolicyEngine` guards against dummy AdMob IDs (`INERT_DUMMY_PREFIX`). |
| 15 | Test coverage & untested risks | **Yes** | `SchoolPlanEngineTest.kt`, `SchoolPlanUiTest.kt`, `BillingSetCN8UiTest.kt`, `AdsDomainAndPolicyTest.kt`, `AdsM15RulesAndQuickRewardTest.kt`, `AdAllInventoryAndBannerFixTest.kt`, `Ui4MainAppGrainAdAndContrastTest.kt`. |
| 16 | Performance & Firestore cost risks | **Yes** | Single-doc reads (`subscription/current`, `appConfig/adsConfig`, `transportPlan/current`); zero background fan-out. |
| 17 | Known bugs / TODO / stubs | **Partial** | Two `@Deprecated` interstitial limit fields in `AdsModelsAndPolicyEngine.kt:118,627`; `INERT_DUMMY_PREFIX` safety check (`:281`). |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Self-serve Google Play Billing for Transport Plan slots**; (b) **GST Invoice request details** (school GSTIN/billing address for B2B Indian school reimbursements). |

---

## 27. Privacy / DPDP

**Primary Code:** `PrivacyAndDataHubScreen.kt`, `PrivacyDpdpDialogs.kt`, `StudentProfileConsentTab.kt`, `PrivacyDpdpModels.kt`, `PrivacyDpdpEngine.kt`, `PrivacyDpdpRepository.kt`, `PrivacyDpdpViewModelExtensions.kt`, `LegalConfig.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full DPDP India governance suite: School Privacy Profile & Grievance Officer (`privacyProfile/{S}`), Retention Policy (`retentionSettings/{S}`), Per-Student Consent Register (`consentRecords/{I}`), Parent Data Requests (`dataRequests`: Access/Correction/Erasure/Withdraw/Grievance), Breach Incident Log (`incidentLog`), and Owner-only Student Erasure Engine (anonymizes money-linked `feeReceipts`/`libraryLoans` while deleting PII docs) (`PrivacyDpdpRepository.kt`, `firestore.rules:2460-2533`). |
| 2 | Search & filters | **Yes** | Filter consent status, open/closed data requests, retention overdue items, and incidents (`PrivacyAndDataHubScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | On-demand loading in `PrivacyDpdpRepository.kt`; **gap:** `consentRecords`, `dataRequests`, and `incidentLog` lack `limit()` pagination at scale. |
| 4 | Input validation | **Yes** | Strict schema validation (`firestore.rules:2461-2533`), grievance response days (`0..365`), erasure double-confirmation dialogs (`ConfirmDialog`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | `L1B-01` & `L1B-17` verified full parity (`ROLE_PERMISSION_MATRIX.md:74-75`): Privacy Hub gated to Owner / `settings: edit`; Erasure strictly Owner-only; Consent recording allowed for `students`/`studentRegister`/`settings` edit. |
| 6 | History / audit trail | **Yes** | Immutable `auditLog` entries (`privacyProfile`, `retentionSettings`, `consentRecord`, `dataRequest`, `studentErasure`, `incidentLog`). |
| 7 | Reports & summaries | **Yes** | Consent coverage stats, pending DPDP request SLA tracker, retention cleanup candidates, incident log (`PrivacyAndDataHubScreen.kt`). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | Bilingual Privacy Notice & Parent Consent Form share/export. Missing printable signed **Paper Consent Form PDF** (with `noto_sans_devanagari.ttf`) and **DPDP Access-Copy Student Data Export Bundle (JSON/PDF)** for fulfilling `ACCESS_COPY` parent requests in one tap! |
| 9 | Notifications / messages | **No** | No automated SLA alert when a parent `dataRequest` nears `dueDateIso` or when an incident needs authority notification within 72 hours. |
| 10 | Parent-app visibility | **Partial** | DPDP photo-consent withdrawal immediately strips `photoUrl` from `childSummaries` and `busSummaries`! **Missing:** Privacy notice & Grievance Officer contact in Parent App, and ability for parents to submit `ACCESS_COPY`/`CORRECTION` requests directly from Parent App. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Erasure requires online execution; standard consent updates queue offline without conflict alerts. |
| 12 | Bulk operations | **No** | No bulk "Record paper consent received for class" or bulk retention-expired erasure batch. |
| 13 | Edge cases | **Yes** | Respects Indian financial retention law: anonymizes names on `feeReceipts` and money-linked `libraryLoans` instead of deleting financial records (`L1B-17`). |
| 14 | Data integrity | **Yes** | Erasure atomically cleans up `childSummaries`, `studentInfo`, `studentDocuments`, `consentRecords`, `busViewers`, and anonymizes `feeReceipts`. |
| 15 | Test coverage & untested risks | **Yes** | `PrivacyDpdpEngineTest.kt`, `PrivacyDpdpUiRobolectricTest.kt`, `LogicAuditL1BTest.kt`. |
| 16 | Performance & Firestore cost risks | **Yes** | On-demand load only when Privacy Hub or Student Consent tab is opened. |
| 17 | Known bugs / TODO / stubs | **No** | **CRITICAL RELEASE BLOCKER (`LegalConfig.kt:12-14`):** `PRIVACY_POLICY_URL`, `DELETE_ACCOUNT_URL`, and `SUPPORT_URL` still contain literal placeholder host **`"https://[YOUR_HOST_DOMAIN]/..."`**! Tapping Privacy Policy / Delete Account / Support links in Settings or Auth will open a broken URL (Google Play Data Safety rejection risk!). |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Real hosted legal URLs** replacing `https://[YOUR_HOST_DOMAIN]/...` in `LegalConfig.kt`; (b) **One-tap Student Personal Data Export PDF/JSON** to fulfill `ACCESS_COPY` DPDP requests; (c) **Printable Bilingual Parent Consent Form PDF** for paper admission packets. |

---

## 28. Settings (incl. App Lock & Theme/Language)

**Primary Code:** `SettingsScreen.kt`, `SettingsCatalog.kt`, `SettingsDataAndAccountGroups.kt`, `SettingsSchoolAndAcademicGroups.kt`, `AppLockManager.kt`, `AppLockScreen.kt`, `AppPreferences.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete | **Yes** | Reorganised into 8 clean sub-groups (`SettingsCatalog.kt`): School Profile, Academic Year, Classes & Subjects, Members & Permissions, Fees/Money/Transport, Exams/Attendance/Reports, Appearance & Language (sole home of Hindi/English toggle, verified by `UiFoundationM1Test`), Data/Backup/Account (App Lock PIN/Biometric, Crash test in debug, Org switch/leave, Account delete). |
| 2 | Search & filters | **Yes** | Searchable settings catalog (`SettingsCatalog.kt`). |
| 3 | Sorting & pagination | **N/A** | Fixed 8-group settings hierarchy. |
| 4 | Input validation | **Yes** | Pass % (`1..100`), PIN length/confirm validation (`AppLockManager.kt`), confirmation dialogs for Leave Org / Delete Account / Clear Sample Data. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Every settings group checks `SettingsGroupId.canAccess`/`canEdit` matching `firestore.rules:384,731`. |
| 6 | History / audit trail | **Yes** | Org settings updates logged to `auditLog`. |
| 7 | Reports & summaries | **Yes** | App diagnostics, Parent-Link Self-Test launcher (`ParentLinkSelfTestDialog`), sync/storage status. |
| 8 | Export & print | **Partial** | Houses local JSON backup/restore (`BackupAndCsvManager.kt`) + links to cloud ZIP backup. |
| 9 | Notifications / messages | **N/A** | Local device/org configuration. |
| 10 | Parent-app visibility | **N/A** | Internal school settings. |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Local DataStore preferences (`AppPreferences.kt`, `AppLockManager.kt`) work 100% offline; org settings sync via Firestore. |
| 12 | Bulk operations | **N/A** | Settings toggles. |
| 13 | Edge cases | **Yes** | App Lock supports biometric + PIN fallback + lockout cooldown (`AppLockAndCrashReportingQ1bTest.kt`); Hindi/English language toggle strictly in Settings only. |
| 14 | Data integrity | **Partial** | **Confusion Risk:** Settings still exposes **both** legacy local Room JSON backup/restore (`SettingsDataAndAccountGroups.kt:935`, which operates on `ReportCardRepository`/Room!) AND cloud Backup ZIP (`BackupExportScreen.kt`), plus **"Load Sample Data"** (`SettingsDataAndAccountGroups.kt:854` inserting `"Aarav Sharma"` into production orgs!). |
| 15 | Test coverage & untested risks | **Yes** | `SettingsReorganisationN2RobolectricTest.kt`, `AppLockAndCrashReportingQ1bTest.kt`, `UiFoundationM1Test.kt`, `BrandNeutralityGuardTest.kt`. |
| 16 | Performance & Firestore cost risks | **Yes** | Lightweight; zero extra listeners. |
| 17 | Known bugs / TODO / stubs | **Partial** | Live `restoreSampleData` / `clearSampleData` UI buttons (`SettingsDataAndAccountGroups.kt:842-857`) & broken `LegalConfig.kt` placeholder URLs surfaced in About/Privacy links. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Notification preferences screen (once FCM/local reminders are added); (b) Removal/gating of legacy local-Room JSON restore & sample-data seeder from production cloud orgs; (c) Receipt/Certificate/Admission number prefix & starting-sequence configuration in one place. |

---

## 29. Parent-Link / Parent Summaries Publishing

**Primary Code:** `ParentBridgeComponents.kt`, `ParentLinkSelfTestScreen.kt`, `ChildSummaryEngine.kt`, `ChildSummarySanitizer.kt`, `ParentLinkCodeEngine.kt`, `ParentLinkRepository.kt`, `ChildSummaryPublisher.kt`, `ParentBridgeViewModelExtensions.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Generate 8-char Crockford Base32 link codes (`<orgId>~<CODE>`), revoke codes, unlink guardians (`I7`), manual & automatic debounced `childSummaries` publishing, and 7-step Owner/Admin Self-Test diagnostics (`ParentLinkSelfTestScreen.kt`). |
| 2 | Search & filters | **Partial** | Per-student Parent-Link card in Student Profile + student/bus picker in `ParentLinkSelfTestScreen.kt`. **Missing:** School-wide **Parent Adoption & Link Status Dashboard** (list all students filtered by Linked / Unlinked / Code Expired / Summary Stale!). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Yes** | On-demand reads per student/code (`ParentLinkRepository.kt`); zero eager `childSummaries` full-school listener. |
| 4 | Input validation | **Yes** | World-class sanitization: `ChildSummarySanitizer` scrubs Aadhaar/PAN/phone patterns, grapheme-safe Devanagari truncation, deterministic 90 KB byte-budget trimmer, strict rules allow-list (`firestore.rules:1993-2022`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Exact parity (`ROLE_PERMISSION_MATRIX.md:76-77`, `firestore.rules:1941-2042`). |
| 6 | History / audit trail | **Yes** | `summaryHash`, `publishedAtMs`, `lastLinkCode`, and org `auditLog` for code generation/revocation/unlinking. |
| 7 | Reports & summaries | **Partial** | Single-student 7-step diagnostic report (`ParentLinkSelfTestScreen.kt`). Missing school-wide **Parent App Adoption % Report** (e.g., "420 / 600 students linked (70%) — 180 unlinked"). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | One-tap Copy & WhatsApp share of `<orgId>~<CODE>` with bilingual instructions. Missing **Bulk Printable Parent Invite Slips PDF** (1 slip per student with QR code + `<orgId>~<CODE>` + setup steps for PTM distribution!). |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp share per student. No push notification to Parent App when `childSummaries` updates (new marks, homework, fee receipt, or notice). |
| 10 | Parent-app visibility | **Yes** | Core engine for `childSummaries` (v1 + M8 + M9 + M11 + M17). See `docs/audit/PARENT_DRIVER_CONTRACT_GAPS.md` for full gap analysis (co-scholastic, receipt line items, exam timetable, gate passes, shareable remarks, digital ID card, session promotion link carryover). |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Hash-based deduplication (`summaryHash`) prevents redundant writes; queued updates sync when back online. |
| 12 | Bulk operations | **Partial** | Missing **Bulk Generate Parent Link Codes** for a whole class/school + **Bulk Reprint Invite QR Slips** + **Bulk Republish All Summaries** after session promotion or bulk import! |
| 13 | Edge cases | **Partial** | Handles up to 4 guardians/child, 30-day `readOnlyUntilMs` window on `LEFT`, DPDP photo-consent withdrawal, atomic self-link without Cloud Functions. **Critical gap:** Session Promotion creates new student doc IDs, breaking `childSummaries/{oldDocId}` parent links unless explicitly migrated! |
| 14 | Data integrity | **Yes** | Strict PII scrub, atomic `WriteBatch` code redemption (`G0`+`H9`), immediate `LEFT` revocation (`minimalLeftUpdate`). |
| 15 | Test coverage & untested risks | **Yes** | `ParentDataBridgeC1UnitTest.kt`, `ParentDataBridgeC1UiTest.kt`, `ParentLinkingL2Test.kt`, `ParentLinkingL2RobolectricTest.kt`, `ParentSummaryM8UnitTest.kt`, `ChildSummaryM9Test.kt`, `M17ParentDataExpansionTest.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | Whole-school notice/calendar/timetable publish fans out 1 `childSummaries` write per linked student (1,000 linked students = 1,000 writes per notice; acceptable on occasional notices, risky if edited repeatedly without debounce). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **School-wide Parent Linking Hub** (filter unlinked students, adoption %, bulk code generation); (b) **Printable QR Parent Invite Slips PDF** (for PTM/admission kits); (c) **Automatic `guardianUids` carryover on Session Promotion**; (d) **Push notifications** on summary updates. |

---

## 30. Auth / Onboarding / Org Join

**Primary Code:** `AuthGateScreen.kt`, `OrgOnboardingScreen.kt`, `OrgJoinRequestScreen.kt`, `TransportOnlyAppGuardScreen.kt`, `OrgSessionViewModel.kt`, `AuthAccountPolicy.kt`, `OrgCloudRepository.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete | **Yes** | Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`), Create Organisation (atomic org + `orgCodes` + Owner `members` doc), Join via Invite Code (`inviteCodes` atomic redeem) or Org Code (`joinRequests`), Switch/Leave Org, and Delete Account (`deletedUsers` + Firebase Auth delete). |
| 2 | Search & filters | **N/A** | Org chooser list (`<= 30` orgs per user, `firestore.rules:164`). |
| 3 | Sorting & pagination | **N/A** | Small user membership list. |
| 4 | Input validation | **Yes** | Org code format (`n2`), invite expiry & single-use validation (`firestore.rules:596-618`), fail-closed `OrgRole.fromRawOrNull()`, `AuthAccountPolicyTest.kt`. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Strictly verified (`firestore.rules:160-193,466-618`): `users/{uid}` self-only, `DRIVER`/`HELPER` blocked at `TransportOnlyAppGuardScreen` with zero school listeners. |
| 6 | History / audit trail | **Yes** | Org creation, invite redemption, join approval/rejection, and account deletion logged in `auditLog` / `deletedUsers`. |
| 7 | Reports & summaries | **N/A** | Onboarding flow. |
| 8 | Export & print | **N/A** | Onboarding flow. |
| 9 | Notifications / messages | **Partial** | Pending join request screen has manual refresh; no push notification to applicant when Owner approves/rejects their join request. |
| 10 | Parent-app visibility | **N/A** | Staff auth flow. |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Cached Firebase Auth session + cached org membership lets returning staff enter the app offline (`StartupSafetyAndCrashHandlerTest.kt`). |
| 12 | Bulk operations | **N/A** | Per-user onboarding. |
| 13 | Edge cases | **Yes** | Handles multi-org switching, rejected join-request re-apply (`firestore.rules:583`), deleted-account re-auth guard, `DRIVER`/`HELPER` guard screen, App Check initialization (`AppCheckManager.kt`). **Gap:** First-run Owner setup creates a default school, but there is no interactive 3-step onboarding checklist (Add School Logo/Classes → Import/Add Students → Invite Teachers) guiding a brand-new Principal. |
| 14 | Data integrity | **Yes** | Atomic org creation (`org` + `orgCodes` + `members/{owner}`) and atomic invite code redemption (`firestore.rules:370,490-497`). **Minor gap:** Legacy Room `AppDatabase` (`SchoolReportCardApp.kt:235`, `ReportCardRepository.kt`) is still initialized on startup and injected into `OrgSessionViewModel` & `SchoolViewModel` solely for legacy local fallback/migration. |
| 15 | Test coverage & untested risks | **Yes** | `AuthAccountPolicyTest.kt`, `TaskJ1JoinAndRolesUiTest.kt`, `StartupSafetyAndCrashHandlerTest.kt`, `M13TransportGuardAndMembersUiRobolectricTest.kt`. |
| 16 | Performance & Firestore cost risks | **Yes** | Minimal 2–3 doc reads on auth/org bootstrap (`users/{uid}`, `organisations/{O}`, `members/{uid}`). |
| 17 | Known bugs / TODO / stubs | **Partial** | Legal/Privacy/Delete-Account links point to `LegalConfig.kt:12-14` (`https://[YOUR_HOST_DOMAIN]/...`). |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Guided First-Time School Setup Wizard** (Board/Classes/Subjects/Logo/Session/First Import); (b) **Email/Phone Sign-In fallback** for Indian school staff who don't remember their Google account password (currently Google Sign-In only); (c) **Real hosted Privacy/Delete-Account URLs**. |

---

## 31. Dashboard / Home (Today & Daily Work)

**Primary Code:** `TodayHomeScreen.kt`, `SectionHomePages.kt`, `TodayHomeEngine.kt`, `HomeDailyWorkEngine.kt`, `AppNavigationRegistry.kt`, `WorkspaceShellScaffold.kt`, `SchoolUiState.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete | **Yes** | Read-only command center with role-aware quick actions (Mark Attendance, Collect Fee, Add Expense, Post Diary, Approve Join Requests, View Birthdays) and global module search (`AppNavigationRegistry.searchRoutes`). |
| 2 | Search & filters | **Partial** | Global route/module search (`AppNavigationRegistry.kt:1207`) + school/session switcher. **Missing:** Global **Quick Student / Receipt / Teacher Search** directly from Home top bar (staff must first navigate into Students or Fee Register to find a child!). |
| 3 | Sorting & pagination | **Yes** | Compact prioritized Today cards (`TodayHomeEngine.kt`, `HomeDailyWorkEngine.kt`) — zero heavy lists. |
| 4 | Input validation | **N/A** | Aggregated read-only hub. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Role-aware sections (`AppNavigationRegistry.visibleSections`): Teachers see attendance/marks/diary/timetable cards only; Fee Clerks see fee/cashbook/transport; Owners see full dashboard + pending join requests & overdue backup alerts. |
| 6 | History / audit trail | **N/A** | Summary hub (links to audit logs in sub-modules). |
| 7 | Reports & summaries | **Yes** | Today's attendance %, today's fee collection vs cash expenses, pending marks, low stock, pending join requests, overdue library books, timetable clashes, today's birthdays, upcoming holidays/PTMs (`TodayHomeEngine.kt`, `HomeDailyWorkEngine.kt`). |
| 8 | Export & print | **Partial** | No "End-of-Day Principal Briefing" one-tap WhatsApp/PDF summary (today's attendance + fee collection + cash closing + absent staff in one snapshot). |
| 9 | Notifications / messages | **Partial** | In-app badges (pending join requests, clashes, low stock, overdue library books, overdue backup). Zero push/local notifications. |
| 10 | Parent-app visibility | **N/A** | Staff home hub. |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Displays `OfflineBanner` + pending sync counts + `OfflineSyncEngine` conflict alert strip; renders cleanly from Firestore cache. |
| 12 | Bulk operations | **N/A** | Launcher hub. |
| 13 | Edge cases | **Yes** | Handles zero-school empty state, single-school vs multi-school switcher, Free-plan banner ad clearance (`rememberScrollBottomPadding`), Hindi/English labels, 320 dp compact screens, and font scale up to 2.0x (`UiBatch3SweepM4Test.kt`). |
| 14 | Data integrity | **Partial** | Inherits Cash Book + Salary merge discrepancy (`HomeDailyWorkEngine.kt:779`, `TodayHomeEngine.kt:710`) where Owner's today-cash figure includes paid salaries while Fee Clerk's does not; and lazy-loaded badges (e.g., `lowStockCountForSchool`, `libraryHubSummary().overdueCount`) show **0 / blank until those screens are visited once in the session** (`ModuleDemandRegistry.kt`)! |
| 15 | Test coverage & untested risks | **Yes** | `TodayHomeEngineTest.kt`, `TodayHomeRobolectricTest.kt`, `HomeDailyWorkN6HTest.kt`, `ShellNavigationN1RobolectricTest.kt`, `FloatingBottomBarN6F2Test.kt`, `UiBatch2AndChromeM3Test.kt`. |
| 16 | Performance & Firestore cost risks | **No** | Because Home aggregates students, marks, fees, cash book, enquiries, salary, leaves, timetable, diary, birthdays, and PTMs simultaneously on cold start, `SchoolViewModelObservers.kt` attaches **~18+ eager unbounded Firestore listeners immediately at launch** (driving high cold-start read costs on 1,000+ student schools!). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Global Universal Search** on Home (instant search for any Student by name/AdmNo/phone, Fee Receipt No., or Teacher); (b) **One-Tap Principal End-of-Day WhatsApp/PDF Digest**; (c) **Multi-School Consolidated KPI Card** for multi-branch Owners; (d) **Lightweight Pre-Aggregated Daily Counters Doc** so Home KPIs load in 1–2 reads instead of 18 unbounded collection listeners. |
