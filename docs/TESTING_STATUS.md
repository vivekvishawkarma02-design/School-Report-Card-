# Testing Status (`TASK TESTFIX-1`)

- **Date:** 2026-12-22
- **Git status:** `GIT=no` (no `.git` directory in workspace; cannot run `git pull`, report base commit `289ced1`, commit, or push).
- **Total test suites executed:** **144** (all `@Test`-bearing files under `app/src/test/`)
- **Total tests executed:** **954**
- **Final status:** **954 passed, 0 failed, 0 errors, 0 skipped** (initial run had 1 real failure in `UiPolishSweepM6Test`, fixed and re-verified green)
- **Rules & call-site guards:** `firestore.rules` = `134,207 B` (untouched), `totalFunctions=357`, `databaseScope=88`, `organisations/{O}=99/100`, `FIRESTORE_CALL_SITES=850`, `AutoGenLeaveAndSubEngine.kt=1,976` lines
- **Import check:** `scripts/check-kotlin-imports.mjs` → `files=580 packages=13 symbols=15906 importsChecked=9478 broken=0`

## Generator Collision Check (`OrgCodeGeneratorTest`)

Real run output (`10,000` generated codes):

```
ORG_CODE_BATCH_STATS sample=10000 unique=10000 collisions=0 oneLetter=2972 twoLetter=7028
```

- Unique: `10,000 / 10,000` (**0 collisions**)
- 1-letter prefix share: `2,972` (**29.72%**, expected ~29.41%)
- 2-letter prefix share: `7,028` (**70.28%**, expected ~70.59%)
- All 10,000 codes verified length `8`, no `I` or `O`, and matched `firestore.rules:67` `n2` regex when stored lowercase.
- `OrgCodeGeneratorTest.kt:158` redundant cast warning removed.

## Batch-by-Batch Results

> Note: An initial combined Batch 1 command hit the 5-minute control-plane proxy timeout (`HTTP 504`) while running `--no-daemon`; switching to smaller batches with a warm Gradle daemon resolved it completely.

| Batch | Scope | Suites | Tests | Failures | Errors | Skipped | Time |
|---|---|---:|---:|---:|---:|---:|---:|
| 1a | `OrgCodeGeneratorTest`, `OrgAccessEvaluatorTest` | 2 | 13 | 0 | 0 | 0 | 1m 43s (cold daemon) |
| 1b | Auth, Roles, Promotion (`AuxCarry`, `BusDoubleCount`, `Continuity`, `ParentRepair`, `ImportBackup`), OrgDelete, Manifest, Brand, Arch | 11 | 56 | 0 | 0 | 0 | 37s |
| 2 | Money (`D4A`), Fees, Salary, Certificates/CashBook, Broadsheet, AmountInWords, ReportCalc, ResultAnalysis, Registers (`R1`/`R2`), LogicAudit (`L1A`/`L1B`) | 14 | 116 | 0 | 0 | 0 | 41s |
| 3 | Academic, Curriculum, Stock, StudentDoc, Library, Attendance, StudentInfo, Lifecycle, Substitution, TeacherSetup/Workload, Timetable, TodayHome, Diary, PTM, Privacy/DPDP, UDISE, Ads, Plan, Support, Startup, ModuleDemand, OfflineSync, Schema, Cost (`D3a`), Limits, Listeners, ExampleUnit | 30 | 206 | 0 | 0 | 0 | 31s |
| 4 | Transport (`M10`–`M14`), Parent (`M8`, `M9`, `M17`, `C1`, `L2`), Security (`M16`), Exams/Stock/Transport, WhatsApp, Feedback, AppLock, `TaskD1`, `FixP1`, `FixP2`, `PdfTypographyAndMoneyHelper` | 20 | 174 | 0 | 0 | 0 | 34s |
| 5a | PDF + Robolectric (`D4A`, Broadsheet/Award, Certs/CashBook, Exams/Stock/Transport, Fee/Student, Seal, Leave/Subs) | 7 | 19 | 0 | 0 | 0 | 25s |
| 5b | PDF + Robolectric (14-gen, 6-gen, Salary, Attendance, Workload, Timetable) | 6 | 17 | 0 | 0 | 0 | 16s |
| 6a | Robolectric UI (Example, DesignSystem, Shell `N1`, Settings `N2`, StudentProfile `N3`, OneStudentPlace, EntityLookup `N4`, SafeRename `N5`, BottomBar `N6F2`) | 9 | 62 | 0 | 0 | 0 | 36s |
| 6b | Robolectric UI (Home `N6H`, TodayHome, `TaskJ1`, Deletion, `FixP3`, SchoolPlan, Billing `N8`, FeePolicy, FeeReceiptHotfix) | 9 | 52 | 0 | 0 | 0 | 34s |
| 7a | Robolectric UI (Curriculum, Library, `D3a`, `D7a`, DriverLink, `M11`, `M13`, `M14`, Parent `C1`) | 9 | 36 | 0 | 0 | 0 | 30s |
| 7b | Robolectric UI (Parent `L2`, Privacy/DPDP, StudentInfo/UDISE, RegisterHeader, TransportLayout, AdsLayout, AdInventory, StockAndDocs, IdCards `Q1c`) | 9 | 64 | 0 | 0 | 0 | 33s |
| 8a | Robolectric UI Visual Polish (`N6F3`, `Ui2`, `Ui3`, `Ui4`, `M2`, `M3`, `M4`) | 7 | 67 | 0 | 0 | 0 | 52s |
| 8b | Robolectric UI Visual Polish (Cleanup, `M1`, `M5`, `M6`, `N6A`, `N6B` Layout, `N6B` MoneyGolden) | 7 | 51 | 1 → 0 (fixed) | 0 | 0 | 37s |
| 9a | `VisualPolishN6CRobolectricTest` (renders `CreateOrganisationScreen` and all dialogs/onboarding screens) | 1 | 4 | 0 | 0 | 0 | 25s |
| 9b | `UiDialogAllRenderM7Test` | 1 | 4 | 0 | 0 | 0 | 33s |
| 9c | `UiDialogStockAndScrimM7Test` | 1 | 8 | 0 | 0 | 0 | 21s |
| 10 | `SignaturesAndSealTest` (picked up by missing-file audit) | 1 | 5 | 0 | 0 | 0 | 44s (incl. recompile) |
| **Re-run** | `UiPolishSweepM6Test` (after bilingual label fixes below) | (1) | (10) | **0** | **0** | **0** | 21s |
| **Total** | **All 144 unique suites** | **144** | **954** | **0** | **0** | **0** | — |

## Failures Found & Fixed

### 1. `UiPolishSweepM6Test.staticGuard_zeroDisallowedBilingualPairsInUiAndStringResources`
- **Type:** Real production UI copy violation (single-language policy guard caught mixed Hindi+English labels introduced in `D6-2` and `D4-A`).
- **Minimal production edits (3 files, label strings only — no logic changes):**
  1. `app/src/main/java/com/example/ui/PromotionAuxPreviewSection.kt:112` — removed `(concession)` from Hindi label.
  2. `app/src/main/java/com/example/ui/PromotionAuxPreviewSection.kt:199` — removed `(WITHDRAWN)` from Hindi label.
  3. `app/src/main/java/com/example/ui/CashBookReconciliationCard.kt:156` — removed `(RC-1)` and changed `Owner/स्टाफ` to `स्वामी या स्टाफ`.
  4. `app/src/main/java/com/example/ui/PromotionParentRepairCard.kt:82` — changed `promotion के बाद parent-link मरम्मत (Owner)` to `प्रमोशन के बाद अभिभावक-लिंक मरम्मत — स्वामी`.
- **Re-verification:** `UiPolishSweepM6Test` re-run → `10/10` passed.

## Tests & Docs Updated for Privacy / Warnings

- Replaced the real 28-character legacy org code string (`samplelegacyschool001orgcode` used instead) in:
  - `app/src/test/java/com/example/OrgCodeGeneratorTest.kt` (lines 91, 153)
  - `docs/ORG_CODE_FORMAT.md` (line 13)
  - `docs/ORG_CODE_ALIAS_PROPOSAL.md` (line 8)
- Post-edit privacy grep across `app/src`, `docs`, `tests`, `CHANGELOG*`, `*.md`: **0** matches.
- Note: The configured public support email (`vivekvishawkarma10@gmail.com` in `LegalConfig.kt`, legal docs, and `BrandNeutralityGuardTest`) is intentionally unchanged.
- Removed redundant cast warning at `app/src/test/java/com/example/OrgCodeGeneratorTest.kt:158`.

## ORG-CODE-1 UI Test Coverage Check

- Zero existing tests referenced the removed `create_org_code_input` testTag.
- `VisualPolishN6CRobolectricTest` renders `CreateOrganisationScreen` (`4/4` passed).
- Not added here (no feature/test expansion requested beyond fixing broken tests): a dedicated interactive Compose Robolectric test clicking `create_org_regenerate_code_button` and asserting `create_org_code_display` updates.

## Not Run / Not Verified

- **Git operations (`git pull`, commit hash, commit, push):** `.git` does not exist in this workspace.
- **Firestore rules emulator suite:** Forbidden/out of scope for `TESTFIX-1` (`firestore.rules` and `tests/rules-decisions.snapshot.json` untouched).
- **Pre-existing warning observed (untouched):** `AdsDomainAndPolicyTest.kt:584` deprecated `Locale(String, String)` constructor warning.
