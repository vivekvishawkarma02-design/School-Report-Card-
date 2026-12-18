# Known Limitations & Deferred Owner Operational Items

Explicit, non-blocking operational constraints and deferred items for **School Report Card** (`com.vivek.schoolreportcard`):

1. **Hosted Legal & Account Deletion URLs (`LegalConfig.kt`, `app/build.gradle.kts`):**
   - `PRIVACY_POLICY_URL`, `DELETE_ACCOUNT_URL`, and `SUPPORT_URL` are read from `BuildConfig.LEGAL_PRIVACY_POLICY_URL`, `BuildConfig.LEGAL_DELETE_ACCOUNT_URL`, and `BuildConfig.LEGAL_SUPPORT_URL` (set via Gradle properties or environment variables, defaulting to empty so in-app screens hide unconfigured web links gracefully) until `public/{privacy,delete-account,support}.html` are deployed to HTTPS hosting and approved by a qualified lawyer/CA (`LAWYER/CA MUST APPROVE`).
2. **Firestore Enterprise Edition `fieldOverrides` Limit (`docs/FIRESTORE_INDEXES_AND_EDITION.md`):**
   - The production named database runs on **Firestore Enterprise Edition**, where `firebase deploy --only firestore:indexes` fails HTTP 400 on `fieldOverrides`. CI intentionally detects Enterprise Edition, skips `firestore:indexes`, and releases `firestore.rules`; any new collection-group index must be created manually in Firebase Console if needed.
3. **Firebase App Check Multi-App Coordination (`docs/APP_CHECK_ENFORCEMENT_PLAN.md`):**
   - Main app App Check defaults OFF (`app_check_enabled = false`). Firestore/Auth App Check enforcement in Firebase Console must remain OFF until Main, Parent, and Driver apps are all shipped and verified (`> 99%`).
4. **Firestore TTL Activation for `childBusStatus` & `busTrips`:**
   - M13 writes the TTL-ready Timestamp `expireAt` (`+8 days`, capped `<= 10 days`), but automatic server-side deletion requires the Owner to enable Firestore TTL on field `expireAt` for those two collection groups once in Firebase Console (deletion carries up to 24h lag).
5. **Transport Plan Paid Slot Activation:**
   - `transportPlan/current` is Admin SDK / Console write-only (`firestore.rules`); school Owners submit `transportPlanRequests/current`, and app support manually activates paid vehicle slots until Play Billing SKU automation is wired for transport add-ons.
6. **GitHub Actions Third-Party SHA Pinning:**
   - `.github/workflows/*.yml` currently uses major tags (`@v4`) for standard GitHub/Gradle actions; pinning to 40-char commit SHAs is recommended for strict supply-chain hardening.
7. **Play App Signing SHA-256 Registration:**
   - Google Sign-In on Play Store `.aab` installs will fail until Google Play's **App signing SHA-1 & SHA-256** (available after first Play Console upload) are added to Firebase Console → Project Settings.
8. **`androidx.credentials` Single-Device Offline Limitation:**
   - First sign-in requires network connectivity; once authenticated, full day-to-day attendance, marks, fee receipts, and backups operate offline via local Room/Firestore cache.
9. **Stop Location Shortened Map Links (`StopLocationParser.kt`, `TransportRouteEditorDialog.kt`):**
   - Because the Main App requests **zero location permissions** and performs offline parsing without network URL-expansion requests, shortened Google Maps URLs (`maps.app.goo.gl/...`, `goo.gl/maps/...`, `g.co/maps/...`) cannot be resolved offline. Staff are guided clearly in-app to open the link (`Open in Maps`), copy the expanded Google Maps URL, or paste `"lat, lng"` / `geo:` coordinates directly.
10. **Bus Contract v1.1 Transition Window (`docs/BUS_CONTRACT_V1_1.md`):**
   - Until Transport (`T9`) and Parent (`P-bus`) companion releases ship (`docs/FOLLOWUP_T9_AND_PBUS.md`), `firestore.rules` permits both legacy v1 `{childKey}_{yyyyMMdd}` and shift-aware `{childKey}_{yyyyMMdd}_{M|E}` doc IDs and accepts both 10-key and 11-key `busLive` `ENDED` payloads. Legacy Transport builds will not populate `_M`/`_E` or `statusCode`/`statusNoteCode` until upgraded to `T9`.
11. **Bounded History & Log Listeners (`CollectionQueryLimits`, `docs/FIRESTORE_COST_D3A.md`):**
   - Display-only log/history listeners (`cashBookAuditLogs`: 200, `timetableUndoSnapshots`: 20, `stockTransfers`: 200, `bulkImportLogs`: 50, `backupExportLogs`: 50, `classDiaryHistory`: 200) load only the newest N documents live and allow loading up to **5 older pages per session** online via `"और पुरानी देखें" / "Load older"` (`startAfter` cursor). Full financial, academic, attendance, and Cloud Backup ZIP datasets remain complete and unbounded.
