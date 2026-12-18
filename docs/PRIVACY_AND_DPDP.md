# Privacy & DPDP Readiness Guide (TASK M6)

> **Software Support Disclaimer — Not Legal Advice**
> This module provides configurable software tooling to help schools run their own privacy and data-protection processes under India's Digital Personal Data Protection (DPDP) Act, 2023 and its Rules. It is **not legal advice**, contains **zero hard-coded statutory retention periods or legal claims**, and requires each school's lawyer / Chartered Accountant (CA) to review and approve all school-authored notice text, consent purposes, response timelines, and retention periods.

---

## 1. Architecture & Privacy Guarantees

1. **Zero Hard-Coded Legal Periods or Defaults**:
   - `SchoolPrivacyProfile`: `responseTimePromiseDays = 0` (school fills its own target), `consentPurposes = emptyList()` (optional 5-purpose Quick-Start templates that the school can edit or delete), `requireConsentBeforeAdmissionComplete = false`.
   - `SchoolRetentionSettings`: all **12+ configurable data categories** (including `DRIVER_APP_LINK_DATA` in M10) default to `RetentionAction.KEEP` (`enabled = false`, `afterYears = 0`).
   - **Zero automatic deletion**: the app never auto-deletes student records. Retention flags only mark eligible *left* students for Owner manual review inside the explicit **Review & Erase** wizard.
2. **Strict Data Isolation**:
   - **Zero M6 fields in `childSummaries`, `busSummaries`, or `busRoutes`**: Guardians using the Parent app and Drivers using the Transport app have **zero** read or write access to `privacyProfile`, `retentionSettings`, `consentRecords`, `dataRequests`, or `incidentLog`. Bus driver summaries (`busSummaries`) also contain **zero** student/parent/driver phone numbers, Aadhaar digits, addresses, fees, marks, attendance, or driver licence numbers; `childSummaries.transport` never carries driver name/phone; `busRoutes/{busKey}` (M17) publishes only public stop names, scheduled `"HH:mm"` times, and optional stop coordinates (zero driver/student/guardian PII); `childSummaries.timetable` (M17) publishes only period numbers, times, and subject labels (zero teacher names, teacher IDs, teacher phones, or substitutions); and `childSummaries.calendar` (M17) publishes only upcoming date/title/kind items (zero exam room numbers, seating charts, or PTM attendee PII). All M17 `childSummaries` blocks (`transport`, `timetable`, `calendar`) are cleared when a student is marked `LEFT` or erased.
   - **Zero Live Location History (`busLive`, `busViewers`, `childBusStatus` & `busTrips`)**: `organisations/{orgId}/busLive/{busKey}` holds a single transient current-trip document per bus overwritten in place (coordinates are stripped on `ENDED`); no historical GPS trail collection exists. `busViewers/{busKey}` stores UIDs only (`<= 240`, zero PII), and guardians are removed immediately on student leave/archive/erasure or parent unlink. Daily boarding marks (`childBusStatus`, opaque `childKey` + stop order + timestamps — zero PII) and trip summaries (`busTrips`, counts & stop timestamps only — zero coordinates) support an optional write-once Firestore `Timestamp` field **`expireAt`** (M13, matching `expireAtMs` capped at `<= 10 days`, typically `+8 days`). Once the project owner enables Firestore TTL on field `expireAt` for collection groups `childBusStatus` and `busTrips` in Firebase Console (manual one-time step), Firestore automatically deletes expired records asynchronously (**up to 24 hours deletion lag**). Additionally, in M13, `DRIVER` and `HELPER` members are strictly gated by `members/{uid}` and have zero read/write access to all school personal-data collections.
   - **Zero PII in logs, diagnostics, ads, analytics, or audit summaries**: `AdMobController` / ads SDK receives zero student, parent, or school personal data; `auditLog` erasure entries contain **counts only** (`studentErasure`) — never student names, phone numbers, or Aadhaar digits. Diagnostic helpers (`CrashLogScrubber`, `MaskedErrorLog`, `SupportReportBuilder` — M18) scrub emails, phones, Aadhaar, PAN, currency amounts, Firestore org/doc IDs, `@`, and 20+ char opaque IDs before storing or displaying the last 20 masked entries (`MODE_PRIVATE` SharedPreferences; cleared on sign-out or user `"Clear diagnostics"`). In **Help → Report a problem** (`"समस्या बताओ"`), no support data leaves the phone unless the user explicitly taps **Share** or **Copy**. The Settings **Share crash reports** switch controls Firebase Crashlytics (`Crashlytics` collects scrubbed crash traces, basic device/OS info, and an anonymous installation ID when ON; turning it OFF disables Crashlytics collection while keeping local masked diagnostics working).
   - **Aadhaar Protection**: full 12-digit Aadhaar numbers are never stored or accepted (enforced in both `StudentInfoValidator` and `ConsentRecordValidator` via `WhatsAppPrivacySanitizer`); Student Data Copy displays only `XXXX-XXXX-<last4>` when `aadhaarLast4` is present.
3. **Zero Home-Launch Read Cost**:
   - All M6 collections and M11 `Check Live Bus` (`busLive/{busKey}`) use **on-demand `.get()` queries only** — **0 persistent `.snapshots()` listeners** and **0 reads on Home / Dashboard launch**.

---

## 2. Firestore Collections & Security Rules (`firestore.rules`)

All collections reside under `/organisations/{orgId}/`:

| Collection | Document ID | Who Can Read | Who Can Write | Who Can Delete |
|---|---|---|---|---|
| `privacyProfile/{schoolId}` | `schoolId` | Active org member scoped to `schoolId` (`get`), `settings` view (`list`) | Owner or `settings` EDIT in `schoolId` (`F4`) | Owner or org teardown |
| `retentionSettings/{schoolId}` | `schoolId` | Owner or `settings` EDIT in `schoolId` (`get`), `settings` EDIT (`list`) | Owner or `settings` EDIT in `schoolId` (`F5`) | Owner or org teardown |
| `consentRecords/{studentId}` | `studentId` | Staff with `students` / `studentRegister` VIEW or `settings` EDIT in school | Staff with `students` / `studentRegister` EDIT or `settings` EDIT (`C5`) | Owner or org teardown |
| `dataRequests/{requestId}` | Auto/UUID | Owner or `settings` EDIT in school | Owner or `settings` EDIT in school (`F6`) | Owner or org teardown |
| `incidentLog/{incidentId}` | Auto/UUID | Owner or `settings` EDIT in school | Owner or `settings` EDIT in school (`F7`) | Owner or org teardown |

Additional Owner-only rules added to support safe Student Erasure:
- `feeReceipts/{receiptId}` (`update`): Owner-only anonymisation branch allowing modification of **only** `['studentName', 'fatherName']` (`studentName` 1..120 chars, `fatherName == ''`), preserving every financial amount, receipt number, date, line item, and audit trail.
- `childSummaries/{childKey}` (`delete`): Owner-only (or org teardown) via `delOwn` (`g3`) so student erasure deletes the student's parent-facing summary.
- `auditLog/{entryId}`: `targetType` allows `privacyProfile`, `retentionSettings`, `consentRecord`, `dataRequest`, `studentErasure`, and `incidentLog`.
- **Full Organisation Teardown**: All 5 M6 collections plus all 9 Transport backend collections (`busSummaries`, `busViewers`, `busLive`, `busRoutes`, `childBusStatus`, `busTrips`, `driverLinkCodes`, `transportPlan`, `transportPlanRequests`) are registered in `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS` (**97** org subcollections total) and verified in `OrgDeleteSubcollectionsCompletenessTest`, `firestore.fix-p1-delete-org.test.js`, `firestore.busboarding.test.js`, `firestore.transport-plan.test.js`, and `firestore.m17-parent-data.test.js`. Owner `contactPhone` submitted in `transportPlanRequests/current` is readable only by the school Owner (and Firebase Console admin) and is **never** written to `busSummaries` or visible to drivers or parents.

---

## 3. Data Inventory (13 Categories incl. M10) & Companion App Mapping

`PrivacyDataInventoryEngine.buildInventory(profile)` generates a live 13-category inventory directly from the app's real collections:
1. Student Basic Register (`schools/{s}/students`)
2. Extended Student Info / UDISE+ (`studentInfo`) — never synced to Parent or Driver app
3. Student Attendance (`studentAttendance`)
4. Marks, Grades & Co-Scholastic (`schools/{s}/marks`, `coScholastic`, `termInfo`)
5. Fees, Receipts & Concessions (`feeReceipts`, `studentFeeOverrides`)
6. Transport Route & Stops (`transportRoutes`, student transport fields)
7. Student Documents Checklist (`studentDocuments`) — status/notes only, no file blobs
8. Student Remarks & Parent Meetings (`studentRemarks`, `parentMeetings`) — internal remarks never synced
9. Gate Pass & Authorized Pickups (`gatePasses`, `studentAuthorizedPickups`)
10. Certificates & Marksheet Register (`schoolCertificates`, `marksheetRegisters`)
11. Class Diary & Birthdays (`classDiaryEntries`, `birthdayWishes`)
12. Privacy & Consent Governance (`consentRecords`, `dataRequests`, `incidentLog`) — never synced
13. Driver App Bus Summary, Public Route, Viewer Allowlist, Live Trip & Boarding (`busSummaries`, `driverLinkCodes`, `busViewers`, `busLive`, `busRoutes`, `childBusStatus`, `busTrips` — M10/M11/M12/M17) — active bus students only (`childKeys <= 60`, name, class, section, stop + optional stop `lat`/`lng`, roll, optional photo respecting photo-consent withdrawal); public zero-PII stop list (`busRoutes`, cleared to `stops = []` on deactivation/deletion); UID-only `busViewers` allowlists; transient `busLive` current trip (zero GPS history stored); daily boarding marks (`childBusStatus`, ~8-day TTL, zero PII) and trip summaries (`busTrips`, ~8-day TTL, counts/stop timestamps only, zero coordinates); Privacy Notice Section 4 includes an editable **Live Bus Location Notice** (stored in `categoryPurposeOverrides["live_bus_location_notice"]` with bilingual defaults `<= 300` chars + Lawyer/CA review disclaimer).

Every field listed under `sharedWithParentAppFields` is strictly validated against `ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS`, and every `busSummaries` payload is strictly validated against `BusSummaryContract.ALLOWED_TOP_LEVEL_KEYS` and `BusSummaryContract.FORBIDDEN_KEYS`.

---

## 4. Module Features & Workflows

### Part 1 — School Privacy Profile & Privacy Notice
- Accessible via **Manage / Settings → Privacy & Data Protection** (`AppRoutes.ROUTE_PRIVACY_DATA_HUB`) and linked from `PrivacyAndTermsScreen`.
- Editable fields: Data Controller name, Grievance Officer (name, phone, email, address, office hours), Response Time target (days; `0` = not set), optional DPO details, Notice version & effective date, languages, 5 customizable notice sections + editable **Live Bus Location Notice** (prefilled via bilingual default in Section 4 with Lawyer/CA review disclaimer), and per-category purpose overrides.
- Export: Ready-to-publish standalone **HTML** Privacy Notice + printable **A4 PDF** Privacy Notice, plus live view inside `PrivacyAndTermsScreen` showing the school's Grievance Officer contact with tap-to-call / email buttons.

### Part 2 — Consent Register & Explicit Withdrawal Effects
- School-defined consent purposes (empty by default; optional 5-purpose Quick-Start: School Records, Photos & Print, WhatsApp Messages, Transport Tracking, Parent App Sync).
- Each purpose carries an explicit `ConsentWithdrawalEffect`:
  - `PARENT_APP`: immediately triggers Parent App sync/unlink guidance and suppresses parent-app sharing.
  - `PHOTO_USE`: suppresses student photo on Unified Student Profile header, Student ID Card preview, and `ChildSummaryEngine` (`suppressPhoto = true`).
  - `WHATSAPP`: replaces one-tap WhatsApp action on Student Profile with a clear consent-withdrawn warning chip.
  - `GENERAL` / `TRANSPORT`: displays clear operational warning chip to staff.
- **Admission Consent Checklist**: non-blocking section inside Add Student dialog (`StudentRegisterDialogs.kt`), optionally highlighted when `requireConsentBeforeAdmissionComplete = true`.
- **Register Filter & Exports**: `"Consent pending"` chip in `StudentRegisterScreen`, class-wise pending consent PDF & formula-safe CSV, sanitized WhatsApp reminder (`WhatsAppPrivacySanitizer`), printable A4 blank/pre-filled Consent Forms, and bulk mark with single-session undo.

### Part 3 — Data-Principal Requests & Per-Student Data Copy
- Tracks `ACCESS_COPY`, `CORRECTION`, `ERASURE`, `WITHDRAW_CONSENT`, `GRIEVANCE`, and `OTHER` requests across `OPEN` / `IN_PROGRESS` / `DONE` / `REJECTED` statuses with `Open` / `Overdue` / `All` filters.
- Automatic due-date computation from `receivedDateIso + responseTimePromiseDays` (blank when promise days == `0`).
- Deep-links directly to Student Profile (`Edit`) or Erasure Wizard (`Erase`).
- **Student Data Copy (`StudentDataCopyEngine`)**: chunked (8 deterministic stages, cancellable) export to **A4 PDF** and **UTF-8 JSON**. Explicitly excludes:
  - Internal staff remarks (`studentRemarks`)
  - Other students' data, receipts, or marks
  - Full 12-digit Aadhaar (only last 4 digits if present)
  - Student photos by default (or always when photo consent is withdrawn)
  - Siblings appear by name only (no sibling private records)
  - Live bus location history (none is stored; exports show `"Bus assignment (bus assignment only — no live location history is stored)"` in Section 1 & JSON `exclusionsNote`)

### Part 4 — Retention Settings & Owner-Only Student Erasure Wizard
- **Retention Settings**: 14 categories, all `KEEP` (OFF) by default, CA review banner beside Fee Receipts & Stock records, and explicit zero-history / immediate `busViewers` revocation note under `DRIVER_APP_LINK_DATA`. `RetentionEvaluator` never flags `ACTIVE` students — only `LEFT` students past the school-configured retention period.
- **Owner-Only Erasure Wizard (`PrivacyErasureWizardDialog.kt` & `StudentErasureExecutor`)**:
  1. **Owner-only gate** (non-Owners blocked in both UI and Firestore rules).
  2. **`keepFeeLedgerAndReceipts = true` (default ON)** — preserves statutory accounting integrity by anonymising fee receipts to `"Former student #<last4>"` with blank `fatherName` while keeping every rupee amount, receipt number, and date intact.
  3. **Backup Gate** — requires the Owner to confirm a recent backup was exported.
  4. **Dry-Run Preview** — simulates the exact counts across all affected collections with **0 writes** before live execution.
  5. **Explicit `ERASE` Confirmation** — Owner must type `ERASE`.
  6. **Resumable Chunked Execution** — executes in `WriteBatch <= 400` chunks with `nextResumeStepIndex` checkpointing on interruption/cancel, strictly scoped to `(orgId, schoolDocId, studentDocId)`, attempts best-effort cleanup of recent `childBusStatus` docs (`DELETE_CHILD_BUS_STATUS`; remaining records auto-expire within ~8 days via TTL), and immediately refreshes both `busSummaries/{busKey}` (`childKeys`) and `busViewers/{busKey}` on completion.
  7. **Counts-Only Audit Log** — writes a single `auditLog` entry (`targetType = "studentErasure"`) containing only integer counts and zero PII.

### Part 5 — Incident / Breach Log
- Owner / Settings-Edit only register of security/privacy incidents (`OPEN` / `CONTAINED` / `CLOSED`), affected categories, approximate student count, containment steps, and optional authority/parent notification dates.
- Editable `"If something goes wrong"` response checklist card (with lawyer/CA review disclaimer). Never reports anything automatically. Exportable as A4 PDF.

### Part 6 — Existing App Surface Upgrades
- `PrivacyAndTermsScreen`: renders live School Grievance Officer card (name, phone call button, email button, address, office hours, link to Privacy Hub).
- `AuthSignInScreen`: clear bilingual privacy wording covering children's and guardians' data and optional Parent App summaries.
- `BackupExportScreen`, `SettingsDataAndAccountGroups` (JSON backup), and `UdiseExportScreen`: prominent personal-data handling reminder `StatusMessageBox`.

---

## 5. Firestore Read / Write Budget per Action

| Action | Firestore Reads | Firestore Writes | Persistent Listeners |
|---|---:|---:|---:|
| App / Home Dashboard launch | **0** | **0** | **0** |
| Open Privacy & Data Hub (Profile tab) | `1` (`privacyProfile/{schoolId}`) | `0` | `0` |
| Save Privacy Profile | `0` | `2` (`privacyProfile` + `auditLog`) | `0` |
| Open Student Profile → Consent tab | `1` (`consentRecords/{studentId}`) | `0` | `0` |
| Save Student Consent (single) | `0` | `2` (`consentRecords` + `auditLog`) | `0` |
| Open Consent Pending filter / report (paginated) | `<= 50` per page (`consentRecords` by `schoolId`) | `0` | `0` |
| Open Data Requests tab | `<= 50` (`dataRequests` by `schoolId`) | `0` | `0` |
| Create / Update Data Request | `0` | `2` (`dataRequests` + `auditLog`) | `0` |
| Build Student Data Copy (PDF / JSON) | `0–2` (uses loaded state + lazy `studentInfo`/`studentDocuments` if uncached) | `0` | `0` |
| Open Retention tab | `1` (`retentionSettings/{schoolId}`) | `0` | `0` |
| Save Retention Settings | `0` | `2` (`retentionSettings` + `auditLog`) | `0` |
| Erasure Dry-Run Preview | `0` (in-memory planner) | `0` | `0` |
| Erasure Live Execution (1 student) | `0–5` (querying student-linked docs) | `<= 400`/batch (`delete` / `anonymise` + `1` counts-only `auditLog`) | `0` |
| Open Incident Log tab | `<= 50` (`incidentLog` by `schoolId`) | `0` | `0` |
| Save Incident Log entry | `0` | `2` (`incidentLog` + `auditLog`) | `0` |
