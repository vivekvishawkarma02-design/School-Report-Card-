# Changelog — School Report Card (Main App, `com.vivek.schoolreportcard`)

---

## M16 — Final Security Audit & Release-Readiness Pass
- **Teardown Integrity Fix:** Added missing `"feePolicy"`, `"childSummaries"`, and `"parentLinkCodes"` to `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS` (reaching 100% `96/96` org + `5/5` school subcollection parity with `firestore.rules`), and updated `OrgLifecycleAndTeardownRepository` to delete `subscription/current` directly (`get` + `delete`, bypassing `allow list: if false`).
- **Manifest, Backup & Transport Security:** Set `android:allowBackup="false"`, added explicit `<exclude>` rules for `sharedpref`, `database`, `file`, `root` in `backup_rules.xml` & `data_extraction_rules.xml`, and added `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`, system CAs only).
- **Logging, Index Errors & Stream Resilience:** Gated remaining `Log.*` calls behind `BuildConfig.DEBUG`, mapped `FAILED_PRECONDITION` to calm bilingual copy (`Ref: IDX-01` / `कोड: IDX-01`) with zero exposed Console URLs, and added per-slice `.catch` blocks inside multi-flow `combine(...)` streams.
- **Share Cache & Screenshot Protection:** Tightened `WhatsAppIntentLauncher.ensureFileInProviderCache` boundary validation + sanitized filenames + 24h stale cache pruning; added optional **Block Screenshots & Screen Recording** (`FLAG_SECURE`) toggle in Settings (default OFF).
- **Parser & CSV Formula Injection Hardening:** Added ZIP entry/byte bounds and traversal rejection in `BulkStudentImportEngine` and `PdfReportGenerator.buildBatchZipEntryName`, plus shared OWASP `CsvFormulaSanitizer` across all CSV exporters.
- **Verification & Docs:** Added `firestore.m16-security-audit.test.js`, `OrgDeleteSubcollectionsCompletenessTest.kt`, `ManifestPermissionAllowListTest.kt`, `SchemaForwardCompatTest.kt`, `M16SecurityAndHardeningTest.kt`, `scripts/run-all-checks.sh`, and release/Play/legal documentation under `/docs/`. Kept `firestore.rules` unchanged.

## M15 — Updated Free-Tier Ads Rules & Quick-Reward Opt-In Panel
- Unified interstitial frequency to a `10-minute` minimum gap on 4 natural-break triggers with no user-facing daily cap (and a silent code-only `100/day` safety cap).
- Added lifecycle-aware `60s` automatic banner refresh across the 8 allow-listed routes, reduced app-open (startup & background-resume) gap to `> 30 minutes` with `60s` interstitial cooldown, and introduced optional post-interstitial Quick-Reward ad-free opt-in panel (`30 min` default).

## M14 — Transport Plan (Per-Vehicle Bus/Van Slots & Manual Activation)
- Added 1 Free Bus + 1 Free Van manual allowance per school plus optional paid Bus (`Rs 99/mo`) and Van (`Rs 59/mo`) vehicle slots unlocking 2-minute GPS and ad-free Driver mode, published via `busSummaries` and managed on `transportPlan/current` & `transportPlanRequests/current`.

## M13 — `DRIVER` and `HELPER` Roles & Strict Transport Membership Gate
- Integrated `DRIVER` and `HELPER` into `OrgRole` and `firestore.rules` with fail-closed decoding and strict `members/{uid}` + `busSummaries/{busKey}` verification across all Transport backend paths, plus write-once TTL-ready `expireAt` timestamps on `childBusStatus` and `busTrips`.

## M12 — Transport Boarding Marks (`childBusStatus`) & Trip History (`busTrips`)
- Added backend rules, `busSummaries.childKeys` allow-list publication, Parent read of own child's daily boarding status, and Staff diagnostics views.

## M11 — Live Bus Location Backend (`busLive` & `busViewers`)
- Added transient `busLive/{busKey}` single-trip state and UID-only `busViewers/{busKey}` allowlists (`<= 240`), stop `lat`/`lng` publishing, and Staff "End stuck trip" controls.

## M10 — Transport Driver App Foundation (`busSummaries` & `driverLinkCodes`)
- Added one-time driver linking codes, privacy-filtered `busSummaries` publishing, and Transport card status controls.

## M8 / M9 — Parent App Summary Bridge (`childSummaries` & `parentLinkCodes`)
- Added Parent-facing student summary documents, instant triggers, and guardian link codes without exposing internal staff/finance/remarks collections.

## M4 – M7 — Rules Slimming, Privacy/DPDP & Student Lifecycle (`TC` / Leaving)
- Refactored `firestore.rules` under per-scope function limits (`RULES-SLIM-3`, `RULES-SLIM-4`: `88 <= 100` DB/Org functions).
- Delivered DPDP Privacy/Consent/Retention Governance (`M6`), atomic Student Leaving & TC issuance (`M7`), Universal Stock/Library/Curriculum/UDISE+ & Marksheet Register workflows (`M4–M5`).
