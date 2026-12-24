# Testing Status

## `TASK M-CI-1` — नवीनतम सत्यापन (2026-12-24)

- **Git status:** `GIT=no` (workspace में `.git` नहीं है; push नहीं हुआ — मालिक को स्वयं commit/push करना होगा)।
- **App identity:** `com.vivek.schoolreportcard` (`app/build.gradle.kts:21`)।
- **कुल JVM/Robolectric suites चलाए गए:** **155 / 155** (`missing=0`, `extra=0`)।
- **कुल tests चलाए गए:** **1,004** — **1,004 passed, 0 failed, 0 errors, 0 skipped** (पहली बार `DebugCrashCaptureTest` में 1 test-setup विफलता मिली, जिसे 1 पंक्ति से ठीक कर पुनः चलाया गया)।
- **Release (R8) build जाँच:** `:app:compileReleaseKotlin` (`430s`, `RC=0`, `145` compiler warnings) और `:app:assembleRelease` (`669s`, `RC=0`, `lintVitalRelease: No issues found`, `0` R8 warnings/missing classes) सफल।
  - `app-release.apk`: `11,147,136` bytes (~10.63 MiB), `2` DEX files (`classes.dex`: `60,413` methods, `classes2.dex`: `44,814` methods, कुल `105,227` methods)।
  - `mapping.txt`: `253,323,232` bytes (~241.6 MiB)।
  - Merged release manifest व mapping जाँच: `DebugCrash*` = `0`, `firebase-appcheck-debug` = `0`, `android:debuggable` अनुपस्थित, `android:usesCleartextTraffic="false"`।
  - अस्थायी keystore `/tmp/mci1-temp-upload.jks` build समाप्त होते ही `trap` द्वारा हटा दिया गया।
- **Static guards:** `firestore.rules` = `135,487 B` (अपरिवर्तित), `totalFunctions=357`, `databaseScope=88`, `organisations/{O}=99/100`, `strippedAst=208,010B / 230,000B` (`errors=0`), `test-check-firestore-rules-functions.mjs` `3/3` पास, `check-kotlin-imports.mjs` `files=597 symbols=16190 importsChecked=9644 broken=0`, `AlertDialog(=0`, `*Phase*.kt=0`, सबसे बड़ी `.kt` फ़ाइल `AutoGenLeaveAndSubEngine.kt` (`1,976` पंक्तियाँ), `strings.xml` मुख्य `hi=262 / en=262` (`dups=0`, `fmt_mismatch=0`) व debug `hi=9 / en=9` (`dups=0`, `fmt_mismatch=0`)।
- **नए/अद्यतन CI दस्तावेज़:** `docs/CI_REVIEW_MAIN.md` (केवल-पठन समीक्षा) और `.github/workflows/verify-tests.yml` (शून्य secrets, 2 jobs: `unit-tests` व `rules-tests`)।
- **नोट:** Robolectric SDK उपयोग — `58` annotations SDK `34` पर और `41` annotations SDK `36` पर (`MainActivityStartupRobolectricTest` और `DebugCrashCaptureTest` दोनों SDK `36` पर)।

### `M-CI-1` में चले सभी चरण व वास्तविक परिणाम

| चरण | कमांड / Scope | परिणाम | समय |
|---|---|---|---|
| `compileDebugKotlin` | `:app:compileDebugKotlin` (`-Xmx5g`, `workers.max=2`) | **PASS** (`UP-TO-DATE`) | `27s` |
| `compileDebugUnitTestKotlin` | `:app:compileDebugUnitTestKotlin` | **PASS** (1 पूर्व-मौजूदा deprecation warning: `AdsDomainAndPolicyTest.kt:584`) | `155s` |
| नए tests (पहला प्रयास) | `MainActivityStartupRobolectricTest` (`3/3` PASS) + `DebugCrashCaptureTest` (`3/4` PASS, `1` FAIL: `initProvider_launchesDebugCrashActivity_whenPendingCrashExists`) | **FIXED** (test में `Robolectric.setupContentProvider(...)` नहीं था) | `59s` |
| `DebugCrashCaptureTest` (पुनः प्रयास) | 1-पंक्ति test fix के बाद `4/4` PASS | **PASS** | `61s` |
| `compileReleaseKotlin` | `:app:compileReleaseKotlin` | **PASS** (`0` errors, `145` warnings) | `430s` |
| `assembleRelease` | `:app:assembleRelease` + अस्थायी `/tmp` keystore + R8 + `lintVitalRelease` | **PASS** (`app-release.apk` `11.15 MB`, `mapping.txt` `253.32 MB`) | `669s` |
| Batch `p00` | `33` pure JVM suites (`244` tests) | **PASS** (`0` fail/err/skip) | `41s` |
| Batch `p01` | `30` pure JVM suites (`180` tests) | **PASS** (`0` fail/err/skip) | `32s` |
| Batch `r00` | `19` Robolectric suites (`126` tests) | **PASS** (`0` fail/err/skip) | `92s` |
| Batch `r01` | `18` Robolectric suites (`107` tests) | **PASS** (`0` fail/err/skip) | `96s` |
| Batch `r02` | `18` Robolectric suites (`96` tests) | **PASS** (`0` fail/err/skip) | `74s` |
| Batch `r03` | `17` Robolectric suites (`106` tests) | **PASS** (`0` fail/err/skip) | `87s` |
| Batch `r04` | `18` Robolectric suites (`138` tests) | **PASS** (`0` fail/err/skip) | `135s` |
| **कुल यूनिट + Robolectric** | **155 unique suites** | **1,004 / 1,004 PASS** | — |

### कौन-सी जाँच कहाँ चलती है

| जाँच का प्रकार | (क) एजेंट का sandbox | (ख) GitHub Actions (`verify-tests.yml`) | (ग) असली फ़ोन (`QA_MAIN_REAL_PHONE.md`) | सीमा / नोट |
|---|---|---|---|---|
| Kotlin import, `strings.xml`, static guards | हाँ ✅ | हाँ ✅ (`unit-tests` में import check; `rules-tests` में size/fn guards) | नहीं | तेज़ static जाँच; runtime व्यवहार नहीं पकड़ती |
| JVM + Robolectric tests (`155` suites, SDK `34`/`36`) | हाँ ✅ (एक-एक छोटे batch में, `-Xmx5g`, `workers.max=2`) | हाँ ✅ (पूरा `:app:testDebugUnitTest` एक बार में) | नहीं | असली Google Play Services, FCM, AdMob, camera या GPU rendering नहीं होता |
| Release R8 build + APK/manifest निरीक्षण | हाँ ✅ (अस्थायी `/tmp` keystore से) | `release-aab.yml` में (असली upload keystore व secrets के साथ AAB) | नहीं (केवल install के बाद व्यवहार दिखता है) | sandbox में असली `google-services.json` व Crashlytics upload नहीं होता |
| Firestore rules emulator tests (`31` `.test.js` फ़ाइलें) | **इस `M-CI-1` में नहीं चले** (सिर्फ़ static size/fn guards चले) | हाँ ✅ (`rules-tests` job, `node --test --test-concurrency=1`) | नहीं | `verify-tests.yml` बिना किसी secret के emulator चलाकर 31 फ़ाइलें क्रमिक रूप से जाँचता है |
| `verify-tests.yml` YAML schema validation | आंशिक (`bash -n` सभी `6` shell blocks व heredoc पर PASS; PyYAML/Ruby/`actionlint` अनुपलब्ध) | हाँ ✅ (GitHub स्वयं workflow parse/validate करता है) | नहीं | पहली बार push के बाद Actions में run करके पुष्टि करें |
| Google Sign-In, App Check, FCM, Play Billing, वास्तविक AdMob, Print/PDF शेयर, Offline sync, Crash-free UX | नहीं | नहीं | हाँ ✅ | असली Android डिवाइस + Play Internal Testing पर अनिवार्य |

### `verify-tests.yml` चलाने का तरीका (मालिक के लिए)

1. कोड को GitHub पर **PR (target: `main`)** में खोलें या सीधे **GitHub → Actions → "Verify Tests (Unit & Firestore Rules)" → Run workflow** दबाएँ।
2. कोई भी GitHub Secret जोड़ने की **आवश्यकता नहीं** है (केवल `contents: read` permission)।
3. अपेक्षित समय: `unit-tests` लगभग `10–20` मिनट (`timeout-minutes: 60`), `rules-tests` लगभग `8–15` मिनट (`timeout-minutes: 40`) — दोनों समानांतर चलते हैं।
4. **हरा (PASS) कब माना जाएगा:**
   - `unit-tests`: `check-kotlin-imports.mjs` पास हो, `:app:testDebugUnitTest` `0` विफलता के साथ समाप्त हो, और Summary में `failures=0, errors=0` दिखे (reports `unit-test-reports` artifact में मिलेंगी)।
   - `rules-tests`: `check-firestore-rules-size.mjs` (<= `230,000 B`), `check-firestore-rules-functions.mjs` (<= `100`), और सभी `31` `firestore*.test.js` फ़ाइलें `failed=0` के साथ पास हों।
5. **CI workflows की जाँच (`M-CI-2`):** `build-apk.yml` को branch से **`workflow_dispatch`** चलाकर जाँचें, और `release-aab.yml` को केवल मालिक के कहने पर ही चलाएँ (विवरण: `docs/CI_REVIEW_MAIN.md`)।

---

## पुराना रिकॉर्ड — `TASK TESTFIX-1` (2026-12-22)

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
