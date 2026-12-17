# Firestore Rules Map (`firestore.rules`)

Reference map of helper functions, collection rules, wildcard dispatchers, request read budgets, shortened symbol legend, and authoring guidelines after **TASK RULES-SLIM-3**, **TASK M9**, **TASK M10**, and **TASK RULES-SLIM-4** (see `docs/RULES_SLIM_4.md` & `docs/RULES_FUNCTION_INVENTORY.md` for per-scope refactoring notes, `docs/PARENT_DATA_CONTRACT_V1.md` for M9 additive contract, and `docs/DRIVER_DATA_CONTRACT_V1.md` for M10 contract).

## 1. Compiled AST Size, Per-Scope Functions & Headroom

| Metric | After TASK M17 | After TASK D1 | After **TASK D7a (Current)** | Limit / Headroom |
|---|---:|---:|---:|---|
| Source file size | `137,658 B` | `129,563 B` | **`130,133 B`** | Compact AST & rules |
| Full compiled AST | `699,466 B` | `646,783 B` | **`650,151 B`** | — |
| Stripped compiled AST | `213,566 B` | `198,187 B` | **`199,229 B`** | **`15,771 B`** under `215,000 B` guard |
| Total functions / `match` blocks | `349` / `76` | `355` / `76` | **`355`** / **`76`** | `errors = 0`, `warnings = 0` |
| Functions in `/databases/{database}/documents` | `88` | `88` | **`88`** (`<= 88` invariant) | **`<= 100`** CI scope guard |
| Max functions in any single scope | `88` | `99` (`/organisations/{O}`) | **`99`** (`/organisations/{O}`) | **`<= 100`** CI scope guard |
| Static max call-chain depth | `7` | `<= 8` | **`<= 8`** | Limit `20` |
| Worst-case distinct doc reads | `4` | `<= 5` | **`<= 5`** (`+feeStructures` on receipt create) | Limit `10` (single-doc) |
| Headroom under Firebase hard limit (`256,000 B`) | `42,434 B` | `57,813 B` | **`56,771 B`** | Hard platform cap |

### Pass-by-Pass Stripped AST History
| Pass | Summary | Stripped AST | Delta |
|---|---|---:|---:|
| Baseline | Unmodified rules after 1-KH, 1-G-A, 1-G-B, C1 | `218,554 B` | — |
| Pass A | Deduplicated student key arrays, `isValidStudentInfo` (`oMapK` + 5 tautological `size()` removals), `isValidStockTransaction` txType lists & `oI2`, RBAC helpers (`schR3`, `sSR`, `sSW`, `mSV`, `rStuE`, `wStuE`, `delOwn`), merged 4 org `match /{col}/{docId}` blocks into 1, removed dead top-level deny block & unused `ex` param | `213,676 B` | `-4,878 B` |
| Pass B | Added compact combo helpers (`dfU`, `dfU4`, `iS`, `eS`, `sameS`, `strL1`, `kSC`, `kSF`, `kSUs`, `kSUu`, `kExTs`, `kExUTs`, `kCr`, `okOwn`, `mV3`, `mE3`, `canUpdDyn`), consolidated wildcard `create`/`update`/`delete` branches, merged `periodStructures`/`timetableLayouts` write rule | `207,497 B` | `-6,179 B` |
| Pass B2 | Unified 7 infrequent org subcollection path builders via `pO2(orgId, col, id)` (keeping hot-path `pMem`/`pTS` direct) and added `eq`/`eq2`/`eqCS` immutability helpers | `204,603 B` | `-2,894 B` |
| Pass C | Deterministic shortening of all 334 internal function names, per-function parameters/`let` locals (`a..z`), and 6 path wildcards (`{O}`, `{S}`, `{C}`, `{I}`, `{D=**}`, `{P=**}`) | `184,750 B` | `-19,853 B` |
| TASK M6 | Added 5 DPDP/privacy collections (`privacyProfile`, `retentionSettings`, `consentRecords`, `dataRequests`, `incidentLog`), validators `F4`–`F7` (reusing `C5` for `consentRecords`), Owner-only `feeReceipts` anonymisation update, Owner-only `childSummaries` delete, and M6 `auditLog` target types | `192,755 B` | `+8,005 B` |
| TASK M8 | Extended `isValidChildSummary` (`o9`) additively under `schemaVersion = 1`: optional `publishedAtMs`, strict `attendance` (`recentDays <= 31`) & `fees` (`lastReceipts <= 10`, `installments <= 12`, `policyNote <= 120`) key allow-lists, `results <= 5` (with optional `subjects`), keeping runtime expressions well under 1,000 | `193,825 B` | `+1,070 B` |
| TASK M4 | Added 3 Curriculum/Syllabus collections (`curriculumPlans`, `curriculumTemplates`, `curriculumSettings`), short helpers `F8`–`G3`, optional `assignedClassSubjects` (`<= 200` strings) in `teacherScopes` (`D4`), and M4 `auditLog` target types (`curriculumPlan`, `curriculumTemplate`, `curriculumSettings`) | `198,120 B` | `+4,295 B` |
| TASK M5 | Added 3 Library collections (`libraryBooks`, `libraryLoans`, `librarySettings`), helpers `G4`–`G9` (atomic `activeLoanByAccession` double-issue lock, Fee Clerk fine-settlement whitelist, Owner DPDP closed-loan anonymisation/non-money delete), and M5 `auditLog` target types (`libraryBook`, `libraryLoan`, `librarySettings`) | `203,927 B` | `+5,807 B` |
| TASK RULES-SLIM-3 | Exact-size `size() == N + O2..O5` replacements for `keys().hasAll`/`hasOnly` validators, AST-mined cold-path micro-helpers (type/size/equality/membership guards, excluding hot validators `x8`/`y4`/`w0..w3`/`C0`/`C1`), 1-level `X`/`i3`/`f6` compaction in student lifecycle validator (`w4`), single-lookup `H5` on `cashBookEntries` create, short-circuit `B(I)` ordering in `E9`, and frequency-ranked 1-char/2-char identifier reassignment across all 368 functions (zero behaviour changes) | `169,396 B` | `-34,531 B` |
| TASK M9 | Extended `isValidChildSummary` (`x8`) additively under `schemaVersion = 1` with optional `curriculum` (`H6`, `<= 12` subjects, class-level only) and `library` (`H8`, `openLoans <= 5`, `0 <= overdueCount <= openCount`, optional `pendingFinePaise` in PAISE); extended `canStaffWriteChildSummary` (`x6`) via `diff().unchangedKeys().size() > 0` so Librarian (`stock: edit`, non-Teacher) and Academic Manager (`exams`/`timetable`/`teachers: edit`, non-Teacher) can publish summaries; split `childSummaries` `create`/`update` and optimised `x8` keyset via `removeAll().size() == 20` so worst-case max-cap M8+M9 writes stay under 1,000 CEL expressions for all roles | `171,356 B` | `+1,960 B` |
| TASK M10 | Added Driver Link & Bus Summary collections (`busSummaries`, `driverLinkCodes`, `/{P=**}/busSummaries/{I}`), validators & RBAC helpers (`I0`–`I7`), and parameterized shared link-code helpers (`F8`, `F9`, `H9`, `G0`, `G1`) shared between `parentLinkCodes`/`childSummaries` and `driverLinkCodes`/`busSummaries` with zero changes to Parent rules | `176,831 B` | `+5,475 B` |
| TASK RULES-SLIM-4 | Pure per-scope refactor to satisfy production `firebaserules.googleapis.com` single-scope compiler complexity limit: moved `135` local functions into their 54 leaf/subtree `match` blocks (max `12` per block), scoped `88` org-only RBAC/domain helpers into `/organisations/{O}`, kept `88` DB-wide pure primitives in `/databases/{database}/documents`, and inlined `68` tiny 1-line micro-wrappers (`379 -> 311` total, `379 -> 88` DB scope, `maxScope = 88 <= 100`, `0` decision changes across all `2,037` probes). Added CI guard `scripts/check-firestore-rules-functions.mjs` (`<= 100` per scope) and loud HTTP 400 diagnostics in `scripts/release-firestore-rules.mjs` | `180,315 B` | `+3,484 B` |
| TASK M11 | Added Live Bus & Viewer Allowlist (`busViewers/{I}` with local `J0`–`J2`, `busLive/{I}` with local `J3`–`J9`), optional `busSummaries.routes[].stops[]` `lat`/`lng` pair validation in `I2`, optional `childSummaries.transport.busKey` in `x8`, and `'busLive'` in `auditLog` (`B1`). Zero additions to DB/org scopes (`88` / `88`) and zero changes across all `2,037` existing differential probes (`+95` additive `ext.m11.*` probes = `2,132` total) | `190,096 B` | `+9,781 B` |
| TASK M12 | Added Boarding Marks & Trip History (`childBusStatus/{I}` with local `K0`–`K6`, `busTrips/{I}` with local `L0`–`L3`) and optional `busSummaries.childKeys` (`<= 60` strings `1..64`) + `childKeysTruncated` (`bool`) in `I0`. Zero additions to DB/org scopes (`88` / `88`) and zero changes across all `2,132` existing differential probes (`+150` additive `ext.m12.*` probes = `2,282` total) | `200,466 B` | `+10,370 B` |
| TASK M13 | Added `DRIVER` and `HELPER` roles to `i7`, strict membership gates (`I3`, `I8`, `I9`, `J6`, `J7`, `K2`, `L2`), and optional write-once `expireAt` Timestamp on `childBusStatus` & `busTrips`. Zero additions to DB/org scopes (`88` / `88`); `+140` `ext.m13.*` probes (`2,422` total) | `201,900 B` | `+1,434 B` |
| TASK M14 | Added Transport Plan (`transportPlan/{I}` client-write-denied, `transportPlanRequests/{I}` with local `M1`), 8 optional all-or-none plan fields on `busSummaries/{I}` via local `M0` + stop helper `M2` + `I1` branch split, owner-only `planPinned` + `createdAtMs` on `transportRoutes` extracted from `E9` into local `M3` (`match /{C}/{I}`) to stay well under 1,000 CEL expressions, and optional `bus_slot_price_rs`/`van_slot_price_rs` (`1..9999`) in `appConfig/adsConfig` (`z4`). Zero additions to DB/org scopes (`88` / `88`), `totalFunctions=338`, `0` flips on all `2,422` pre-M14 probes (`+103` `ext.m14.*` = `2,525`) | `206,171 B` | `+4,271 B` |
| **TASK M17** | Added Parent-facing `busRoutes/{I}` (`N0`–`N5`, guardian `get` via `busViewers/{I}`, zero-PII stops `<= 40` with paired `lat`/`lng` & `"HH:mm"` times, teardown-only delete) and extended `childSummaries/{I}` (`N6` transport stop/shift, `N7`/`M8`/`N9` weekly timetable with zero teacher PII, `N8`/`M9` upcoming calendar `<= 20`, `diary` cap `20 -> 60`, inlined `F7`). Zero additions to DB/org scopes (`88` / `88`), `totalFunctions=349`, `0` flips on all `2,525` pre-M17 probes (`+112` `ext.m17.*` = `2,637`) | **`213,566 B`** | **`+7,395 B`** |

| **TASK D1** | **Part A (behaviour-preserving):** Deduplicated shared audit/diff/keyset helpers and factored verbose `match` validators into local scopes (`0` diffs across all `2,637` probes, stripped AST `~197.8 KB`). **Part B (permission parity):** Added `C1c` dynamic `feeStructures.maxConcessionPercentWithoutAdminApproval` lookup in `feeReceipts` (`PM-1`), restricted `students`, `teachers`, `teacherLeaves`, and `documentTypes` deletes to Owner-only (`PM-2`, `PM-8`, `PM-9`), and tightened `r6` with `e0(e)` for Teacher `studentRemarks`/`parentMeetings` writes (`PM-3`). `databaseScope=88`, `org=99 <= 100`, `totalFunctions=355 <= 360`, `2,657` differential probes (`2,637` baseline w/ 5 expected PM flips + `20` new `pm*` allow/deny probes) | **`198,187 B`** | **`-15,379 B`** |
| **TASK D7a** | **Bus Contract v1.1 transition:** Inlined dual `{childKey}_{yyyyMMdd}` / `{childKey}_{yyyyMMdd}_{M\|E}` (`_M` <-> `MORNING`, `_E` <-> `EVENING`) + 1-`get()` missing-doc regex (`size()-9` / `size()-11`) and crew co-marking (`O2(O, E().busKey)` on update preserving immutable `driverUid`) in `childBusStatus/{I}`; raised `busSummaries.childKeys` (`I0`) and `busTrips` counts (`L0`) from `60` to `120`; added optional zero-PII `statusCode`/`statusNoteCode` invariants (`J4`/`J6`) in `busLive/{I}` with 10/11-key `ENDED` cleanup. Zero functions added (`databaseScope=88`, `org=99 <= 100`, `totalFunctions=355 <= 360`); `2,689` differential probes (`2,657` baseline w/ 1 expected `D7a-1` flip on `ext.m12.busSummaries.childKeys_over60.S1_EDIT` + `32` new `ext.d7a.*` probes) | **`199,229 B`** | **`+1,042 B`** |

- `scripts/check-firestore-rules-size.mjs` enforces the stripped AST ceiling (`<= 215,000 B` guard, `230,000 B` CI default) and emits a `WARNING:` whenever headroom drops below `15,000 B`.
- `scripts/check-firestore-rules-functions.mjs` enforces the `<= 100` functions-per-scope ceiling across `/databases/{database}/documents`, `/organisations/{O}`, and every nested `match` block (wired in `.github/workflows/deploy-firebase.yml`).
- `firestore.differential.test.js` (`2,689` probes incl. `20` `pm*` & `32` `ext.d7a.*` probes) + all `firestore*.test.js` emulator suites verify access decisions and worst-case expression/depth/read budgets.

---

## 2. Helper Function Reference (334 Functions)

> Note: Logical names are shown below for readability. In `firestore.rules`, internal function names, locals, and path wildcards are shortened to 1–2 characters to save ~20 KB of compiled AST. See **Section 6 (Shortened Identifier Symbol Legend)** for the exact 1-to-1 mapping.

### 2.1 Auth, Request Aliases & Primitive Validators
| Logical Helper | Short | Purpose |
|---|---|---|
| `isAuth()` | `b6` | Returns true if `request.auth != null`. |
| `me()` | `B` | Returns `request.auth.uid`. |
| `inD()` | `A` | Returns `request.resource.data`. |
| `exD()` | `E` | Returns `resource.data`. |
| `iS()` / `eS()` / `sameS()` | `a0` / `Q` / `f1` | Incoming `schoolId`, existing `schoolId`, and `inD().schoolId == exD().schoolId`. |
| `strM(v, maxL)` / `strR(v, minL, maxL)` | `H` / `F` | String bounded at `<= maxL` or `[minL, maxL]`. |
| `int0(v)` / `int1(v)` / `intR(v, lo, hi)` | `R` / `e7` / `T` | Integer `>= 0`, `>= 1`, or `[lo, hi]`. |
| `listM(v, maxL)` / `listR(v, lo, hi)` / `mapM(v, maxL)` | `a3` / `q0` / `b5` | Bounded list/map size checks. |
| `sM2`, `sM3`, `sR2` | `c0`, `F2`, `g0` | Multi-string max/range checks. |
| `s120`, `s80`, `s60`, `s40` | `a4`, `b9`, `h3`, `m0` | Required non-empty strings bounded at 120, 80, 60, or 40 chars. |
| `sm24`, `sm40`, `sm120`, `sm128`, `sm160`, `sm300`, `sm260k` | `f9`, `c1`, `c7`, `b4`, `h5`, `c8`, `h6` | Optional-empty strings (`size() <= N`) for 24..260,000 chars. |
| `b2`, `b3`, `i02`, `i04`, `iR2`, `lm2`, `sl2` | `h8`, `j8`, `e6`, `f4`, `d4`, `i6`, `q9` | Batched boolean, integer, list, and string-list checks. |
| `pairR`, `pairM`, `pairRM` | `f7`, `d7`, `h2` | Validate UID (`1..128` or `<=128`) + display name (`1..120` or `<=120`) pairs. |

### 2.2 Optional Keys, Keyset Enforcement & Immutability
| Logical Helper | Short | Purpose |
|---|---|---|
| `oS`, `oS2`, `oI`, `oI2`, `oB`, `oB2`, `oB3` | `V`, `j0`, `c6`, `l7`, `d2`, `F1`, `i8` | Optional string, int, and bool field validators. |
| `oTs`, `oM`, `oSL`, `oMapK` | `e3`, `i9`, `f6`, `h1` | Optional timestamp, map, string-list, and bounded-keyset nested map checks. |
| `kEx`, `kOpt`, `kExTs`, `kExUTs`, `kCr` | `a1`, `X`, `e8`, `g8`, `i1` | Exact/optional keyset checks with standard timestamp & creator bundles. |
| `kSC`, `kSF`, `kSUs`, `kSUu`, `kCT`, `kFT`, `kUS`, `kUF`, `kUU` | `e9`, `l2`, `l4`, `i3`, `E3`, `g9`, `E7`, `l5`, `E8` | Combined keyset + editor-metadata/timestamp validators for create & update. |
| `df`, `dfU`, `dfU4` | `d1`, `a9`, `k1` | Update diff (`affectedKeys().hasOnly(...)`) with optional editor-metadata suffixes. |
| `eq`, `eq2`, `eqCS`, `sameCr`, `sameStu`, `ssC`, `sssC` | `e0`, `b7`, `g5`, `d0`, `h4`, `b3`, `e5` | Field immutability checks across updates (`createdAt`, `studentId`, `schoolId`, `session`, etc.). |

### 2.3 IDs, Timestamps, Enums & Audit Bundles
| Logical Helper | Short | Purpose |
|---|---|---|
| `idOk`, `id2`, `id3`, `okId`, `okOwn` | `J`, `e1`, `k4`, `G`, `a7` | Safe doc/entity ID (`^[a-zA-Z0-9_\-]+$`, `1..128`), auth-guarded ID, and `okId && isOwn`. |
| `vOC`, `tsOk`, `hasTs`, `isoOk`, `iso2`, `vYM`, `msOk` | `j6`, `M`, `c4`, `a2`, `g7`, `r7`, `i7` | Org join code, timestamp `<= request.time`, ISO date, `YYYY-MM`, and bounded millis. |
| `pMode`, `isDay`, `isComp`, `staffRole`, `strL`, `strL1` | `j1`, `o6`, `o4`, `g1`, `a8`, `d5` | Enums and bounded string lists (`strL1`: non-empty). |
| `sfP`, `sfPM`, `uUM`, `uSS`, `uSF`, `uNM`, `cByS`, `aByS` | `f2`, `d9`, `h7`, `j5`, `r1`, `j4`, `g2`, `f3` | Actor self-identity (`uid == me()`) and editor/creator metadata validators. |
| `sSe`, `csOk`, `isZeroCancel`, `isZeroCancelFull`, `vPerm`, `isValidSettingsMap` | `c2`, `c3`, `p3`, `p4`, `m6`, `B2` | School/session, class/section, initial non-cancelled state, permission map, and org settings. |
| `kStuG1..3`, `kStuTrp`, `kStuLeft`, `kStuLife`, `kStuUpd`, `kStu6`, `kCr3`, `kCrTs5`, `kCancel4`, `kIssuedStu`, `kUpd3`, `kUpd4`, `kUpdC5`, `kUpdMs4`, `kUpdU` | see Sec. 6 | Shared canonical key tuples. |

### 2.4 Path Builders & RBAC Helpers
| Logical Helper | Short | Purpose |
|---|---|---|
| `pOC`, `pMem`, `pOrg`, `pTS`, `pSch`, `pStu`, `pO2` | `q3`, `c9`, `b8`, `d8`, `q4`, `l8`, `e4` | Document reference builders (`pO2(orgId, col, id)` handles infrequent subcollections; `pMem`/`pTS` remain direct for hot-path expression budgets). |
| `mEx`, `mDa`, `actM`, `isOwn`, `td`, `delOwn` | `N`, `K`, `d3`, `W`, `b0`, `g3` | Membership lookup, active status, Owner check, sole-owner teardown (`!existsAfter(pOrg)`), and Owner-or-teardown delete guard. |
| `mOw`, `mInSchool`, `mAS`, `mView`, `mEdit`, `mV3`, `mE3`, `mSV` | `U`, `E9`, `a6`, `b2`, `b1`, `c5`, `h0`, `q2` | Pure in-memory member role, school-scope, and module-permission checks. |
| `modV`, `modV2`, `modV3`, `modV5`, `modE`, `modE2`, `modE3`, `inSch` | `L`, `f0`, `d6`, `l6`, `Y`, `q1`, `F0`, `a5` | Active-member org-wide view/edit checks and school-scope check. |
| `schW`, `schW2`, `schW3`, `schR`, `schR2`, `schR3`, `sSR`, `sSW`, `rStuE`, `wStuE` | `Z`, `f8`, `j3`, `m2`, `m3`, `q8`, `m4`, `m5`, `q7`, `r8` | Combined school-scope + module edit/view checks for 1–3 modules and student-extension shortcuts. |
| `actOwM`, `salOk`, `isActiveTeacher`, `isAppOwner` | `m8`, `m1`, `n9`, `o1` | Target active Owner check, salary privilege guard, active teacher check, app-owner check. |
| `canReadStudents`, `canCreateStudent`, `allowStudentUpdate`, `canGetMark`, `canListMarks`, `canEditMarkDoc`, `canEditMarkScope`, `isExamOpenForTeacher`, `hasAnyTeacherSubjectScope`, `canTeacherReadMarkByScope` | see Sec. 6 | Student & marks read/write gates with teacher subject/section scope and open-exam windows. |
| `isCTSt`, `eCoS`, `isCTS`, `hasCT`, `isCTD`, `canEditSchoolCalendar`, `canEditStudentAttendance`, `canRecalculateTermAttendance` | see Sec. 6 | Class-teacher scope and attendance days-back edit window enforcement. |
| `isSchoolCfgCol`, `isStdCrudCol`, `isFeeOpsCol`, `isAppendLogCol`, `canUpdDyn`, `canReadSchoolCfg`, `canWriteSchoolCfg`, `canReadStdCrud`, `isValidStdCrudDoc`, `stdCrudMod`, `canReadFeeOps`, `canWriteFeeOps`, `feeOpsMod`, `isValidFeeOps`, `canReadAppendLog`, `canCreateAppendLog` | see Sec. 6 | Unified org-level `match /{C}/{I}` wildcard dispatcher with 4 fast `col in [...]` short-circuit guards. |

---

## 3. Collection / Subcollection -> Rule Mapping

### 3.1 Top-Level & Collection-Group Paths
| Match Path | Read (`get` / `list`) | Write (`create` / `update` / `delete`) |
|---|---|---|
| `/{D=**}` (`/{document=**}`) | `false` (default deny) | `false` (default deny) |
| `/users/{I}` | `get`: self (`me() == uid`); `list`: `false` | `create/update`: self + `isValidUserAccount`; `delete`: self |
| `/orgCodes/{I}` | `get`: signed-in + `vOC(code)`; `list`: `false` | `create`: owner matches + `getAfter(org).ownerUid == me()`; `update`: owner-only `name`/`ownerUid` + `org` transfer consistency; `delete`: `exD().ownerUid == me()` |
| `/organisations/{O}` | `get`: `actM(O)`; `list`: `false` | `canWriteOrganisation` (`create` atomic w/ `orgCode` + `OWNER` member; `update`: settings/session/ownership transfer, `subscription` immutable); `delete`: `isOwn(O)` |
| `/{P=**}/childSummaries/{I}` | `get`: `canReadChildSummaryAsGuardian`; `list`: `me() in resource.data.guardianUids` (status/expiry enforced on doc eval) | Read-only collection group |
| `/{P=**}/busSummaries/{I}` | `get`, `list`: `I3(resource.data)` (`isAuth() && me() in resource.data.driverUids && resource.data.status == 'ACTIVE'`) | Read-only collection group (M10) |
| `/appConfig/{I}` | `get`: `isAuth() && I == 'adsConfig'`; `list`: `false` | `isAppOwner() && I == 'adsConfig'` |

*(Note: `subscriptionPurchaseLocks`, `rewardedAdNonces`, and `rewardedAdTransactions` are implicitly denied to all clients by `/{D=**}` and accessed server-side via Admin SDK.)*

### 3.2 School-Nested Subcollections (`/organisations/{O}/schools/{S}/...`)
| Subcollection | Read | Write / Delete |
|---|---|---|
| `schools/{S}` | `get`: `inSch`; `list`: active Owner or `allSchools == true` | `create`: bootstrap owner or `modE('settings')`; `update`: Owner (`classGroups`/`classes`/`renameAliases`), Settings editor, or Teachers (`classTeacherNamesBySection`); `delete`: Owner |
| `.../students/{I}` | `canReadStudents` | `create`: `canCreateStudent` (`students`/`studentRegister`/`enquiry`/`sessionPromotion` school edit); `update`: `allowStudentUpdate` + `isValidStudent`; `delete`: `a1(O, I)` (Owner-only or teardown, **PM-2**) |
| `.../marks/{I}` | `get`: `canGetMark`; `list`: `canListMarks` | `create/update`: `isValidMark` + `canEditMarkDoc`; `delete`: `canEditMarkDoc(exD())` |
| `.../markEditLogs/{I}` | `schR(O, 'marks', S)` | `create`: `isValidMarkEditLog` + `canEditMarkDoc`; `update`: `false`; `delete`: teardown `td(O)` |
| `.../coScholastic/{I}` | `schR2('coScholastic', 'reports')` | `create/update/delete`: `eCoS(O, S, studentId)` (`classTeacher` scope enforced for teachers) |
| `.../termInfo/{I}` | `inSch` + (`coScholastic`/`reports`/`attendance` view or `hasCT`) | `create/update`: `eCoS` or `canRecalculateTermAttendance` (attendance-fields only); `delete`: `eCoS` |

### 3.3 Explicit `/organisations/{O}/...` Subcollections
| Subcollection | Read | Write / Delete |
|---|---|---|
| `members/{I}` | `get`: self or `members` view; `list`: `members` view | `create`: `canCreateMemberDoc` (Owner bootstrap, `members` edit, or invite redeem); `update`: `canUpdateMemberDoc` (self ad-free `<=24h`, self profile, member admin edit w/ salary guard, Owner transfer); `delete`: Owner teardown or non-Owner by self/Owner |
| `joinRequests/{I}` | `get`: self or `members` view; `list`: `members` view | `create`: self pending request; `update`: `canUpdateJoinRequest`; `delete`: self or `members` edit |
| `inviteCodes/{I}` | `get`: signed-in valid ID; `list`: `members` view | `create`: Owner; `update`: one-time self-redeem atomic w/ `members/{me()}`; `delete`: Owner |
| `savedRoles/{I}` | `modV('members')` | `create/update`: Owner + `salOk`; `delete`: `delOwn(O, I)` |
| `auditLog/{I}` | `isOwn(O)` | `create`: `actM` or atomic org create; `update`: `false`; `delete`: `td(O)` |
| `deletedUsers/{I}` | `actM(O)` | `create`: self active member; `update`: `false`; `delete`: `td(O)` |
| `teachers/{I}` | `teachers`/`exams`/`resultAnalysis`/`classDiary`/`salary`/`timetable` or self linked `timetable`/`marks` | `create/update`: `teachers` edit or active teacher self-profile (`tchr_member_{me()}`); `delete`: `a1(O, I)` (Owner-only or teardown, **PM-8**) |
| `teacherLeaves/{I}` | `modV3('timetable', 'exams', 'salary')` | `create/update`: `timetable` edit or self-teacher `PENDING`/`CANCELLED`; `delete`: `a1(O, I)` (Owner-only or teardown, **PM-9**) |
| `teacherScopes/{I}` | `get`: self `actM` or `canListTeacherScopes`; `list`: `canListTeacherScopes` | `create/update`: `modE2('teachers', 'members')`; `delete`: `modE2('teachers', 'members')` or self cleanup when removed |
| `schoolCalendars/{I}` | `attendance`/`reports`/`coScholastic`/`settings`/`sessionPromotion` or `hasCT` | `create/update`: `canEditSchoolCalendar`; `delete`: Owner |
| `studentAttendance/{I}` | `attendance`/`reports`/`coScholastic` school-scoped or `isCTD` | `create/update`: `canEditStudentAttendance` (date-window limit for teachers); `delete`: Owner |
| `studentAttendanceEditLogs/{I}` | `attendance` school-scoped or `isCTD` | `create`: Owner or `attendance` edit or `isCTD`; `update`: `false`; `delete`: `td(O)` |
| `feeStructures/{I}` | `modV5('fees', 'stock', 'exams', 'transport', 'sessionPromotion')` | `create/update`: `fees`/`stock`/`sessionPromotion` (`stock` update restricted to `optionalCatalogue`); `delete`: Owner |
| `feePolicy/{S}` | `get`: `schR2('fees', 'settings', S)`; `list`: `inSch` + `modV2('fees', 'settings')` | `create/update`: `schW2('fees', 'settings', S)` + `isValidFeePolicy`; `delete`: `delOwn(O, S)` |
| `feeReceipts/{I}` | `modV5('fees', 'cashBook', 'stock', 'exams', 'transport') \|\| modV('sessionPromotion')` | `create`: `C1(O, A())` (`fees` edit + dynamic `feeStructures/fstr_{schoolId}_{session}.maxConcessionPercentWithoutAdminApproval` default `20` via `C1c`, Owner override **PM-1**); `update`: cancel-only (`ISSUED -> CANCELLED`) OR Owner-only anonymisation (`['studentName', 'fatherName']` with `fatherName == ''`); `delete`: `td(O)` |
| `schoolCertificates/{I}` | `modV('certificates')` | `create`: `canWriteCertType` (`TC` Owner-only); `update`: `isValidIssuedCancel` + `canWriteCertType`; `delete`: `td(O)` |
| `cashBookEntries/{I}` | `cashBook` view or `transport` view on `sourceModule == 'TRANSPORT'` | `create`: `cashBook` or `transport` expense + `canRecordCashBookExpense`; `update`: `canUpdateCashBookEntry`; `delete`: `td(O)` |
| `cashBookAuditLogs/{I}` | `cashBook` view or `transport` view on `TRANSPORT` | `create`: `cashBook` or `transport` edit on `TRANSPORT`; `update`: `false`; `delete`: `td(O)` |
| `examInvigilatorDuties/{I}` | `exams` view or active member own `teacherUid == me()` | `create/update/delete`: `schW('exams')` |
| `salaryRuleConfigs/{I}` | `modV('salary')` | `create/update`: `schW('salary')` (toggle `allowTeachersToViewOwnSlips` is Owner-only); `delete`: Owner |
| `staffSalaryProfiles/{I}` | `modV('salary')` | `create/update`: `canEditSalaryProfileSch`; `delete`: Owner or `canEditSalaryProfileSch` |
| `salaryMonthlyRecords/{I}` | `modV('salary')` or own record when `teacherSelfViewEnabled == true` | `create/update`: `schW('salary')` + month lock guard (Owner override/self-view toggle); `delete`: Owner |
| `sessionTransitions/{I}` | `modV('sessionPromotion')` | `create/update`: `schW('sessionPromotion')` (`UNDONE` Owner-only); `delete`: Owner |
| `classDiaryEntries/{I}` | `rDiary` (school-scoped) | `create/update/delete`: `wDiary` (author-only edit/delete + Owner override) |
| `birthdayWishes/{I}` | `rBday` (school-scoped) | `create/update/delete`: `rBday` |
| `studentRemarks/{I}` | `rRemC` (class teacher or `studentRemarks` view) | `create`: `wRemC`; `update`: `wRemC` follow-up completion or cancel-with-reason; `delete`: `td(O)` |
| `parentMeetings/{I}` | `canReadParentMeetingDoc` | `create/update`: `canWriteParentMeetingDoc`; `delete`: Owner + `inSch` |
| `studentAuthorizedPickups/{I}` | `sSR(O, 'gatePass', 'students', 'studentRegister')` | `create/update/delete`: `sSW(O, 'gatePass', 'students', 'studentRegister')` |
| `gatePasses/{I}` | `schR3(O, 'gatePass', 'students', 'studentRegister', eS())` | `create`: `schW(O, 'gatePass', iS())`; `update`: Owner cancel-only (`ACTIVE -> CANCELLED`); `delete`: `td(O)` |
| `visitorEntries/{I}` | `schR3(O, 'gatePass', 'students', 'studentRegister', eS())` | `create/update`: `schW(O, 'gatePass', ...)` (`IN -> OUT`); `delete`: `td(O)` |
| `schoolSignatures/{I}` | `rSig` | `create`: Owner; `update`: Owner deactivate (`active: true -> false`); `delete`: `td(O)` |
| `schoolSignaturePrintConfigs/{S}` | `rSig` | `create/update`: Owner; `delete`: `td(O)` |
| `marksheetCounters/{I}` | `isOwn(O)` | `create/update`: Owner monotonic increment; `delete`: `td(O)` |
| `marksheetRegisters/{I}` | `isOwn(O)` | `create`: Owner; `update`: Owner cancel / re-issue link / reprint increment; `delete`: `td(O)` |
| `subscription/{I}` | `get`: `I == 'current' && isOwn(O)`; `list`: `false` | `create`: N7 `aarambh` `TRIAL_7D`/`FREE` <= 8d; `update`: activeChildCount cache only; `delete`: `td(O)` |
| `childSummaries/{I}` | `get`: `actM` if missing else guardian or `inSch`; `list`: guardian or `inSch` | `create`: `x6` (`canStaffWriteChildSummary`, incl. Librarian `stock` & Academic Manager `exams`/`timetable`/`teachers` non-Teacher edit) + `x8` (`isValidChildSummary`, M8 + M9 `H6`/`H8` + M17 `N6` transport / `N7` timetable / `N8` calendar / `diary <= 60`); `update`: staff update (`x6` + `x8`) or guardian atomic self-link/unlink (`G0`/`G1`) or staff guardian-revoke (`I7`); `delete`: `c4(O, I)` (Owner erasure or teardown) |
| `parentLinkCodes/{I}` | `get`: `okId(I)`; `list`: `modV3('students', 'studentRegister', 'settings')` | `create`: `canIssueParentCode` + `F8(..., 'childKey', 4)`; `update`: staff revoke (`I6`) OR atomic self-link decrement (`H9(..., 'childSummaries', 'childKey', 'guardianUids')`); `delete`: `delOwn(O, I)` |
| `busSummaries/{I}` | `get`: missing -> `O0(O)`; present -> `O1(O) && p() in E().driverUids && f2(E().status)` (linked active driver/helper) \|\| `I5(O, J())` (school staff read); `list`: `... \|\| I5(O, J())` | `create`: `B(I) && I0(A(), O, I) && c6(A().driverUids.size()) && I4(O, V())` (`childKeys <= 120` in D7a); `update`: `I1(O, I)` (staff publish `I4` preserving `driverUids`, school driver-revoke `I7`, driver self-unlink `G1`, or atomic redeem `G0`); `delete`: `c4(O, I)` (Owner or org teardown) |
| `driverLinkCodes/{I}` | `get`: `B(I)`; `list`: `u5(O, 'transport', 'settings')` (edit-only: Owner / `transport`:edit / `settings`:edit) | `create`: `f9(O, 'settings', 'transport', V()) && F8(A(), O, I, 'busKey', 1)`; `update`: staff revoke (`f9 && I6()`) OR atomic driver redeem (`O1(O) && H9(O, 'busSummaries', 'busKey', 'driverUids')`); `delete`: `c4(O, I)` |
| `busViewers/{I}` | `get`: `O3(O, I)` (staff `transport`/`settings` or `students`/`studentRegister` in bus school; parents & drivers denied); `list`: `O0(O)` | `create`/`update`: `J0(A(), O, I) && J2(O, I)` (`<= 240` `guardianUids`, optional `truncated`, `updatedAtMs`, zero PII); `delete`: `c4(O, I) \|\| (B(I) && J2(O, I))` |
| `busLive/{I}` | `get`: `O4(O, I)` (guardian via `busViewers/{I}` — 1 `get()`) \|\| `O2(O, I)` (linked driver) \|\| `O3(O, I)` (staff); `list`: `O0(O)` | `create`/`update`: `J6(O, I)` (linked driver/helper on `ACTIVE` bus: START/PING with `J5` coords + optional D7a `statusCode`/`statusNoteCode`, or END stripping coords & `statusNoteCode` to 10 keys or 11 keys w/ `statusCode == 'ENDED'`); `delete`: `c4(O, I) \|\| (B(I) && J9(O, I))` (staff "End stuck trip") |
| `busRoutes/{I}` *(M17)* | `get`: `O3(O, I)` (authorized guardian in `busViewers/{I}` — 1 `get()`) \|\| `O4(O, I)` (staff); `list`: `O0(O)` (parents & drivers DENIED) | `create`/`update`: `B(I) && N5(O, I) && N0(A(), O, I)` (`N1` stops `<= 40` with `N2` paired `lat`/`lng` & `"HH:mm"` times, zero PII); `delete`: `u(O)` (org teardown only) |
| `childBusStatus/{I}` | `get`: missing -> `K5` (`^.+_[0-9]{8}$` or D7a `^.+_[0-9]{8}_[ME]$`, parent single-`get` "waiting") \|\| `O0(O)` (staff); present -> `K5` (guardian) \|\| `O2` (linked active driver/helper) \|\| `O3` (staff); `list`: `O2` \|\| `O0` (parents DENIED) | `create`: `K0` (dual `{childKey}_{yyyyMMdd}` / `_{M\|E}` w/ shift match, `expireAtMs <= +10d`) && `G(A().driverUid)` && `K3` (IST `±1d`, `childKey in busSummaries.childKeys`, initial `BOARDED\|ABSENT\|NOT_BOARDED`); `update`: 7 mutable keys only (`driverUid` immutable), `O2(O, E().busKey)` crew co-marking, `K4` transition matrix; `delete`: `u(O)` (org teardown only) |
| `busTrips/{I}` | `get`: missing -> `O0(O)`; present -> `O2(O, E().busKey)` (linked active driver/helper) \|\| `O3(O, E().busKey)` (staff); `list`: `O2` \|\| `O0`; parents DENIED | `create`: `L0` (exact 18 keys + opt `expireAt`, `endedBy`, `stopsReached <= 40` via `L1` zero coords, counts `0..120` in D7a, `expireAtMs <= +10d`) && `O2(O, A().busKey)`; `update`: idempotent `serverTime`-only re-send by same `driverUid`; `delete`: `u(O)` (org teardown only) |
| `transportPlan/{I}` *(M14)* | `get`: `I == 'current' && h3(O, 'transport', 'settings') && !(K(O).role in ['DRIVER', 'HELPER'])`; `list`: `u(O)` (teardown only) | `create`/`update`: `false` (Firebase Console / Admin SDK only); `delete`: `u(O)` (org teardown only) |
| `transportPlanRequests/{I}` *(M14)* | `get`: `I == 'current' && Q(O)` (Owner only); `list`: `u(O)` | `create`/`update`: `I == 'current' && Q(O) && M1(A())`; `delete`: `(I == 'current' && Q(O)) \|\| u(O)` |
| `studentInfo/{I}` | `rStuE(O, I)` (`idOk` + `actM` + `inSch` + `students`/`studentRegister` view or Owner) | `create/update`: `wStuE(O, I)` + `isValidStudentInfo` (strict 4-digit `aadhaarLast4`, no full Aadhaar, no `studentId`/`schoolId` mutation); `delete`: `delOwn(O, I)` |
| `stockTransfers/{I}` | `modV(O, 'stock')` | `create/update`: Owner-only (`isOwn(O)`), `PENDING -> ACCEPTED \| CANCELLED` state machine, immutable `fromSchoolId`/`toSchoolId`/`itemId`/`qty`; `delete`: `td(O)` |
| `documentTypes/{I}` | `modV3(O, 'students', 'studentRegister', 'settings')` | `create/update`: `schW2(O, 'students', 'studentRegister', iS())` + `isValidDocumentType`; `delete`: `c4(O, I)` (Owner-only or teardown, **PM-9**) |
| `studentDocuments/{I}` | `rStuE(O, I)` (`idOk` + `actM` + `inSch` + `students`/`studentRegister` view or Owner) | `create/update`: `wStuE(O, I)` + `isValidStudentDocuments` (`entries` map `<= 60`, `noteShort <= 80`, no file/image blobs); `delete`: `delOwn(O, I)` |
| `privacyProfile/{S}` | `get`: `okId(S) && inSch(O, S)`; `list`: `modV(O, 'settings')` | `create/update`: `okId(S) && schW(O, 'settings', S) && isValidPrivacyProfile` (`F4`); `delete`: `delOwn(O, S)` |
| `retentionSettings/{S}` | `get`: `okId(S) && schW(O, 'settings', S)`; `list`: `modE(O, 'settings')` | `create/update`: `okId(S) && schW(O, 'settings', S) && isValidRetentionSettings` (`F5`); `delete`: `delOwn(O, S)` |
| `consentRecords/{I}` | `get`: `rStuE(O, I)` or (`okId(I) && resource != null && schW(O, 'settings', eS())`); `list`: `sSR(O, eS()) \|\| schW(O, 'settings', eS())` | `create/update`: `okId(I) && inD().studentId == I && (sSW(O, iS()) \|\| schW(O, 'settings', iS())) && isValidStudentDocuments` (`C5`); `delete`: `delOwn(O, I)` |
| `dataRequests/{I}` | `get`: `okId(I) && (resource == null ? modE(O, 'settings') : schW(O, 'settings', eS()))`; `list`: `modE(O, 'settings') && inSch(O, eS())` | `create/update`: `okId(I) && schW(O, 'settings', iS()) && isValidDataRequest` (`F6`) + `ssC`; `delete`: `delOwn(O, I)` |
| `incidentLog/{I}` | `get`: `okId(I) && (resource == null ? modE(O, 'settings') : schW(O, 'settings', eS()))`; `list`: `modE(O, 'settings') && inSch(O, eS())` | `create/update`: `okId(I) && schW(O, 'settings', iS()) && isValidIncidentLog` (`F7`) + `ssC`; `delete`: `delOwn(O, I)` |
| `curriculumPlans/{I}` | `get`: `B(I) && (F() ? (r(O, 'marks') \|\| l3(O) \|\| r(O, 'teachers')) : (s0(O, J()) \|\| x9(O, J(), E())))`; `list`: `s0(O, J())` (Teachers cannot `list`!) | `create`: `B(I) && G8(A()) && j0(O, V())`; `update`: `B(I) && G8(A()) && h1() && a5('className', 'subjectName') && (j0(O, J()) \|\| (x9(O, J(), E()) && j9(['progressByChapterId'])))`; `delete`: `s6(O, I)` |
| `curriculumTemplates/{I}` | `get`/`list`: `j0(O, J())` (`canManageCurriculum`, pre-SLIM-3 `F8` — managers only; see Section 7) | `create`/`update`: `B(I) && a8() && j0(O, V()) && G9(A())`; `delete`: `s6(O, I)` |
| `curriculumSettings/{S}` | `get`: `o9(O, S)`; `list`: `s0(O, J())` | `create`/`update`: `B(S) && j0(O, S) && H0(A(), S)`; `delete`: `c4(O, S)` |
| `libraryBooks/{I}` | `get`: `s8(O, I)`; `list`: `k8(O, J())` | `create`/`update`: `B(I) && a8() && k9(O, V()) && H1(A())`; `delete`: `B(I) && ((k9(O, J()) && !E().hasHistory && c6(E().activeLoanByAccession.size())) \|\| u(O))` |
| `libraryLoans/{I}` | `get`: `s8(O, I)`; `list`: `k8(O, J())` | `create`: `B(I) && H2(A()) && k9(O, V()) && H4(O, A(), I)`; `update`: `B(I) && H2(A()) && e3() && c2('bookId') && c2('accessionNumber') && ((k9(O, J()) && (Q(O) \|\| c2('borrowerId'))) \|\| (Z(O, 'fees', J()) && j9(['fineStatus', 'finePaidPaise', 'fineReceiptId', 'meta'])))`; `delete`: `B(I) && (u(O) \|\| (Q(O) && E().status != 'ISSUED' && c6(E().fineDuePaise) && c6(E().finePaidPaise) && o(E().fineReceiptId)))` |
| `librarySettings/{S}` | `get`: `o9(O, S)`; `list`: `e6(O)` | `create`/`update`: `B(S) && k9(O, S) && H3(A(), S)`; `delete`: `c4(O, S)` |

### 3.4 Unified Org Wildcard Dispatcher (`/organisations/{O}/{C}/{I}`)
A single `match /{C}/{I}` block handles 4 collection families, each gated by a fast `C in [...]` short-circuit check so explicit-match collections skip wildcard evaluation in ~4 expressions:
1. **School-ID-keyed Configs (`isSchoolCfgCol`)**: `periodStructures` (`teachers`), `timetableLayouts` (`teachers`/`timetable`), `schoolClassOrders` (`sessionPromotion`), `schoolBirthdayConfigs` (`students`/`studentRegister`/`teachers`/`settings`), `studentRemarkCategories` (`isOwn` + `inSch`; delete `td(O)`), `stockSettings` (`stock`/`settings` view; write `stock` edit, toggling `allowNegativeStock` requires `settings` edit; delete `td(O)`).
2. **Standard Module CRUD (`isStdCrudCol`)**: `classAssignments` (`teachers`), `subjectRules` (`teachers`), `timetableCells` (`timetable`), `substitutions` (`timetable`), `timetableUndoSnapshots` (`timetable`), `teacherAttendance` (`timetable`), `schoolNotices` (`fees`), `examSchedules` (`exams`), `examRooms` (`exams`), `examSeatings` (`exams`), `transportRoutes` (`transport`), `transportVehicleDocuments` (`transport`), `stockCategories` (`stock`), `stockItems` (`stock`, `fees` read), `stockSuppliers` (`stock`). (Reads include documented cross-module views in `canReadStdCrud`).
3. **Fee / Enquiry / Salary-Ops (`isFeeOpsCol`)**: `studentFeeOverrides` (`fees`/`sessionPromotion`/`stock`, supports optional `stockDueCharges` list `<= 40`), `feeMessageSentLogs` (`fees`), `admissionEnquiries` (`enquiry`), `enquirySettings` (`enquiry`), `staffSalaryAdvances` (`salary`), `salaryMonthLocks` (`isOwn` + `inSch`), `promotionRecords` (`sessionPromotion`), `transportSettings` (`transport`), `cashBookSettings` (`cashBook` w/ Owner approval-limit guard), `cashBookDayClosings` (`cashBook`). (`transportSettings`, `cashBookSettings`, `cashBookDayClosings`, `enquirySettings` delete only on `td(O)`).
4. **Append-Only Logs (`isAppendLogCol`, update omitted -> denied)**: `feeAuditLogs` (`fees`), `stockTransactions` (`stock` edit, 10 `txType`s including `ISSUE_*`/`RETURN`/`DAMAGE_LOST`/`STOCK_TAKE_ADJUST`/`TRANSFER_OUT`/`TRANSFER_IN` with `TRANSFER_*` Owner-only), `salaryAuditLogs` (`salary`), `bulkImportLogs` (Owner), `backupExportLogs` (Owner), `classDiaryHistory` (`wDiary`/`rDiary`). (`feeAuditLogs` and `stockTransactions` delete only on `td(O)`; others allow `delOwn`).

---

## 4. `get()` / `exists()` / `getAfter()` / `existsAfter()` Request Budget Audit

Firestore enforces a hard limit of **10 document access calls per single-document request** (20 for multi-document batches/transactions), and caches identical `(path, pre/after)` lookups within a request.

| Highest-Cost Path | Distinct Paths / Lookups Evaluated | Worst-Case Distinct Budget |
|---|---:|---|
| `/organisations/{O}` ownership transfer (`update`) | `members/{me()}` (pre + after), `members/{newOwner}` (pre + after), `orgCodes/{code}` (after) | **5** (`<= 10`) |
| `.../marks/{I}` (`create` / `update` as teacher) | `members/{me()}`, `schools/{S}`, `teacherScopes/{me()}`, `students/{studentId}` | **4** (`<= 10`) |
| `.../coScholastic`, `.../termInfo` (`write`), `cashBookEntries` (w/ admin approval), `studentAttendance` (as teacher) | `members/{me()}`, `teacherScopes/{me()}` or `cashBookSettings`, plus `students/{studentId}` or `schools/{S}` or `members/{approver}` | **3** (`<= 10`) |
| `organisations` (`create`), `members` (`create` invite redeem), `feeReceipts` (>20% concession), `teacherLeaves` (`PENDING`), `salaryMonthlyRecords`, `childSummaries` (staff), `parentLinkCodes` (redeem) | `members/{me()}` (or none for parent redeem) + 1–2 cross-doc checks (`inviteCodes`/`childSummaries`/`orgCodes`/`salaryMonthLocks`) | **1–3** (`<= 10`) |

All request paths remain strictly `<= 4` distinct document paths (`<= 5` pre+after lookups, `<= 50%` of the single-request limit of `10`), and static function call-chain depth is **`7`** (`<= 20` platform limit). Both invariants are enforced programmatically in `firestore.size-and-equivalence.test.js` (Test 8).

---

## 5. Rules of Thumb for Future Chapters

1. **Declare new module helpers INSIDE the module's `match` block (RULES-SLIM-4)**: Never add helpers to `/databases/{database}/documents` (or `/organisations/{O}`) unless shared by `>= 2` modules. Keep every scope strictly `<= 100` functions (and function names globally unique across blocks). See `docs/RULES_FUNCTION_INVENTORY.md` and `docs/RULES_SLIM_4.md`.
2. **Extend the unified wildcard dispatcher before adding new `match` blocks**: New school-scoped CRUD collections fit directly into `isStdCrudCol`, `isSchoolCfgCol`, `isFeeOpsCol`, or `isAppendLogCol` with minimal AST cost. Keep the fast `C in [...]` guards intact so non-wildcard collections short-circuit immediately.
3. **Compose existing compact helpers**: Use existing DB-wide primitives (`H`/`M`/`N`/`T`/`X`/`b5`/`c7`/`c0`/`c3`/`c8`/`y`/`U`/`b4`/`n1`) and org-wide RBAC helpers (`Z`/`r`/`a6`/`d5`/`c4`/`f9`/`o0`) instead of duplicating raw `keys().hasAll`/`hasOnly` arrays or timestamp boilerplate.
4. **Never introduce single-caller wrapper functions**: Keep 1-off logic inline or local inside the module's `match` block; only promote to `/organisations/{O}` or `/databases/{database}/documents` when shared across `>= 2` modules.
5. **Watch the 1,000 runtime-expression ceiling**: Every document under `/organisations/{O}/...` evaluates BOTH its explicit `match` block AND `match /{C}/{I}`, sharing a single 1,000-expression budget. Keep wide validators (`w0..w4`, `y4`, `x8`, `C0`) shallow and direct.
6. **Run all three guards before every push**: Run `node scripts/check-firestore-rules-size.mjs` (`strippedAst <= 230,000 B`), `node scripts/check-firestore-rules-functions.mjs firestore.rules 100` (`databaseScope <= 100` & `maxScopeCount <= 100`), and `FIRESTORE_EMULATOR_HOST=... node --test firestore.differential.test.js`.

---

## 6. Shortened Identifier Symbol Legend (RULES-SLIM-3)

In `firestore.rules`:
- **Per-function parameters and `let` bindings** are shortened sequentially to single letters `a..z` (skipping reserved words).
- **Path wildcards** use 6 single-letter tokens:
  - `{O}` = `orgId`
  - `{S}` = `schoolId`
  - `{C}` = `col`
  - `{I}` = leaf document ID (`uid`, `code`, `configId`, `memberUid`, `reqUid`, `inviteCode`, `roleId`, `entryId`, `deletedUid`, `teacherId`, `leaveId`, `calId`, `attId`, `logId`, `structureId`, `receiptId`, `certId`, `dutyId`, `profileId`, `recordId`, `transitionId`, `wishId`, `remarkId`, `meetingId`, `pickupId`, `passId`, `visitorId`, `sigId`, `counterId`, `childKey`, `studentId`, `transferId`, `docTypeId`, `markId`, `coId`, `termInfoId`, `docId`)
  - `{D=**}` = `document=**`
  - `{P=**}` = `path=**`
- **All 368 internal function names** are deterministically frequency-ranked across 32 single-character names (`A, B, E, F, G, H, J, K, L, M, N, Q, R, T, U, V, W, X, Y, Z, o, p, q, r, s, t, u, v, w, x, y, z`) followed by 2-character names (`a0..H5`), assigning 1-byte names to the 32 highest-call-count helpers (field names, string literals, and `database` are untouched).

### Key Core & Module Symbols (RULES-SLIM-3)
| Short | Role / Logical Name | Short | Role / Logical Name | Short | Role / Logical Name |
|---|---|---|---|---|---|
| `A` | `inD()` (`request.resource.data`) | `B` | `okId(a)` (`isAuth && idOk`) | `E` | `exD()` (`resource.data`) |
| `F` | `resource == null` | `G` | `a == me()` | `H` | `strR(a, lo, hi)` |
| `J` | `eS()` (`exD().schoolId`) | `K` | `mDa(org)` (`get(member).data`) | `L` | `mOw(m)` (`m.role == 'OWNER'`) |
| `M` | `strM(a, max)` | `N` | `int0(a)` (`a is int && a >= 0`) | `Q` | `isOwn(org)` |
| `R` | `!(b in a)` (`ni`) | `T` | `intR(a, lo, hi)` | `U` | `a.size() == b` (`sz`) |
| `V` | `iS()` (`inD().schoolId`) | `W` | `mEx(o) && mAS(m, s)` | `X` | `oS(a, k, max)` |
| `Y` | `idOk(a.schoolId)` | `Z` | `schW(o, mod, s)` | `o` | `a == ''` |
| `p` | `me()` (`request.auth.uid`) | `q` | `mEdit(m, mod)` | `r` | `modV(o, mod)` |
| `s` | `a is bool` | `t` | `listM(a, max)` | `u` | `td(org)` (sole-owner teardown) |
| `v` | `strM2(a, k1, m1, k2, m2)` | `w` | `sM2(a, k1, k2, m)` | `x` | `kOpt(a, req, opt)` |
| `y` | `strR2(a, k1, l1, h1, k2, l2, h2)` | `z` | `idOk(a)` | `a6` | `modE(o, mod)` |
| `a9` | `isAuth()` | `c4` | `delOwn(o, id)` | `d5` | `inSch(o, s)` |
| `h2` | `mEx(org)` | `q4` | `mAS(m, s)` (active + school scope) | `H5` | `canCreateCashBookOrTransportExpense` |
| `E9` | `canUpdDyn` (wildcard CRUD) | `E8` | `canCreateAppendLog` | `y4` | `allowStudentUpdate` |
| `x8` | `isValidChildSummary` (M8 + M9 + M17, `diary <= 60`) | `x6` | `canStaffWriteChildSummary` (M9 incl. Librarian/Acad. Mgr) | `H6` / `H8` | M9 `curriculum` / `library` childSummary validators |
| `C0` | `isValidFeeReceiptCreate` | `w0..w4` | `vStuG1..vStuLife` | `j0` | `canManageCurriculum` (ex-`F8`) |
| `s0` | `canReadCurriculumAsStaff` (ex-`G3`) | `x9` | `isTeacherAssignedToCurriculum` (ex-`F9`) | `k8` | `canReadLibraryAsStaff` (ex-`G4`) |
| `k9` | `canManageLibraryAsStaff` (ex-`G5`) | `G8..H4` | M4 Curriculum & M5 Library validators | `I0` / `I2` | M10 `isValidBusSummary` / `isValidBusRoutePlan` |
| `I1` / `I7` | `canUpdateBusSummary` / `canRemoveUidSlot` | `I3` | `canReadBusSummaryAsDriver` (M13: active `DRIVER`/`HELPER` member + `ACTIVE` + `me() in driverUids`) | `I4` / `I5` | `canWriteBusSummary` / `canReadBusSummaryAsStaff` |
| `I6` | `isLinkCodeRevoke` (`revoked == true && usesLeft == 0`) | `F8` / `F9` / `H9` / `G0` / `G1` | Shared Parent & Driver link-code create / redeem / self-unlink helpers | `J0..J9` | M11 local helpers inside `busViewers/{I}` (`J0..J2`) & `busLive/{I}` (`J3..J9`, M13 tightened `J6`/`J7`) |
| `K0..K6` | M12/M13 local helpers inside `childBusStatus/{I}` (schema + optional `expireAt`, IST date, active `DRIVER`/`HELPER`+`childKeys`, transitions, guardian missing-doc read, staff read) | `L0..L3` | M12/M13 local helpers inside `busTrips/{I}` (schema + optional `expireAt`, stops, active `DRIVER`/`HELPER`, staff read) | `I8` / `I9` | M13 local active `DRIVER`/`HELPER` membership gates inside `busSummaries/{I}` (`I8`) & `driverLinkCodes/{I}` (`I9`); `i7` org role allow-list includes `'DRIVER'`, `'HELPER'` |
| `M0` / `M2` | M14 local all-or-none 8-field Transport plan validator (`M0`) & stop-0 helper (`M2`) inside `busSummaries/{I}` | `M1` | M14 local request payload validator inside `transportPlanRequests/{I}` | `M3` | M14 `transportRoutes` validator extracted from `E9` into `match /{C}/{I}` |
| `N0..N5` | M17 local helpers inside `busRoutes/{I}` (`N0` doc, `N1` stops `<=40`, `N2` single stop + paired coords/times, `N3` guardian via `busViewers`, `N4` staff read, `N5` staff write) | `N6..N9` | M17 local helpers inside `childSummaries/{I}` (`N6` transport stop/shift, `N7` timetable, `N8` calendar `<=20`, `N9` period entry) | `M8` / `M9` | M17 local helpers inside `childSummaries/{I}` (`M8` timetable day, `M9` calendar item) |

### Per-Scope Symbol Placement Map (RULES-SLIM-4 + M11–M17 — All 349 Retained Symbols)
Exact declaration scope of every retained symbol in `firestore.rules` (all `68` eliminated 1-line micro-wrappers are detailed in `docs/RULES_FUNCTION_INVENTORY.md`):

| Scope (`match` block) | Count | Declared Symbols |
|---|---:|---|
| `/databases/{database}/documents` (DB-wide pure primitives + CG read) | `88` | `s, b7, U, c5, G, o, c6, d0, f2, R, a7, f3, F, f4, i0, p1, a9, p, A, E, M, H, N, f5, T, t, b1, w, b8, g3, b9, g5, i1, i2, b3, j4, e7, j5, v, d8, x, d9, g6, b4, X, b5, c7, i3, n0, n1, g7, j8, i5, c8, y, j9, z, a2, b6, e8, B, n2, d2, c0, a3, n3, a4, e1, g8, e9, k1, n4, t9, n5, n6, g9, k2, k3, e2, n9, k4, i8, c1, c2, c3, d3, r9, I3` |
| `/organisations/{O}` (Org-wide RBAC, teacher scope, shared link helpers) | `88` | `c9, s2, s5, e6, W, d7, l8, s8, t0, d1, a8, e0, f6, V, J, f7, Y, p7, i7, h0, n7, b2, q0, u1, a5, e3, h1, q2, f0, f8, h2, K, e4, Q, u, a1, c4, L, q4, a0, q, b0, i9, q5, r, a6, h3, d4, q6, u5, d5, u6, q7, Z, f9, o0, q8, q9, u7, r0, u9, o2, o3, r2, v7, r3, r4, w7, w8, r5, w9, r6, x0, r7, F3, F4, o5, F8, F9, H9, G0, G1, I6, I7, j0, s0, k8, k9` |
| `.../schools/{S}` | `12` | `s4, p0, t8, q3, y5, y6, y7, v3, v4, r1, A5, r8` |
| `.../schools/{S}/students/{I}` | `12` | `v0, v1, v2, y3, y4, y9, w0, w1, w2, w3, w4, A6` |
| `.../{C}/{I}` (org wildcard dispatcher; +`M3` `transportRoutes`) | `10` | `p2, p6, t7, p9, D0, x1, x2, M3, E8, E9` |
| `.../childSummaries/{I}` *(M17: +`N6, N9, M8, N7, M9, N8`; `F7` inlined)* | `10` | `x6, H6, H8, N6, N9, M8, N7, M9, N8, x8` |
| `.../members/{I}` | `10` | `g0, y1, s1, t4, z7, z8, z9, A0, v8, F5` |
| `.../busSummaries/{I}` *(M14: +`M0`, +`M2`)* | `8` | `I4, I5, M2, I2, M0, I0, I8, I1` |
| `.../busLive/{I}` | `7` | `J3, J4, J5, J6, J7, J8, J9` |
| `.../childBusStatus/{I}` | `7` | `K0, K1, K2, K3, K4, K5, K6` |
| `.../busRoutes/{I}` *(M17)* | `6` | `N2, N1, N0, N3, N4, N5` |
| `.../cashBookEntries/{I}` | `6` | `C6, w5, w6, C7, E7, H5` |
| `.../busTrips/{I}` | `4` | `L0, L1, L2, L3` |
| `.../schools/{S}/marks/{I}` | `4` | `y8, z0, z1, A7` |
| `.../busViewers/{I}` | `3` | `J0, J1, J2` |
| `.../parentMeetings/{I}` | `3` | `E0, E1, E3` |
| `.../studentInfo/{I}` | `3` | `k7, G2, G3` |
| 16 collections with `2` functions each | `32` | `/appConfig/{I}` (`v6, z4`), `classDiaryEntries/{I}` (`s7, D8`), `curriculumPlans/{I}` (`x9, G8`), `feeReceipts/{I}` (`C0, C1`), `feeStructures/{I}` (`y2, B8`), `joinRequests/{I}` (`v9, F6`), `libraryLoans/{I}` (`H2, H4`), `marksheetRegisters/{I}` (`C4, C5`), `salaryMonthlyRecords/{I}` (`D3, D6`), `schoolCalendars/{I}` (`z2, B5`), `schoolCertificates/{I}` (`C2, x4`), `schools/{S}/termInfo/{I}` (`v5, B0`), `staffSalaryProfiles/{I}` (`D5, x5`), `studentAttendance/{I}` (`z3, B6`), `subscription/{I}` (`z5, z6`), `teacherScopes/{I}` (`B4, x3`) |
| 36 collections with `1` function each *(M14: +`transportPlanRequests/{I}`: `M1`)* | `36` | `/users/{I}` (`A1`), `/orgCodes/{I}` (`A2`), `auditLog/{I}` (`B1`), `birthdayWishes/{I}` (`D9`), `cashBookAuditLogs/{I}` (`C8`), `curriculumSettings/{S}` (`H0`), `curriculumTemplates/{I}` (`G9`), `dataRequests/{I}` (`G6`), `documentTypes/{I}` (`D2`), `driverLinkCodes/{I}` (`I9`), `examInvigilatorDuties/{I}` (`C9`), `feePolicy/{S}` (`B9`), `gatePasses/{I}` (`E5`), `incidentLog/{I}` (`G7`), `inviteCodes/{I}` (`A4`), `libraryBooks/{I}` (`H1`), `librarySettings/{S}` (`H3`), `marksheetCounters/{I}` (`C3`), `parentLinkCodes/{I}` (`x7`), `privacyProfile/{S}` (`G4`), `retentionSettings/{S}` (`G5`), `salaryRuleConfigs/{I}` (`D4`), `savedRoles/{I}` (`A3`), `schools/{S}/coScholastic/{I}` (`A9`), `schools/{S}/markEditLogs/{I}` (`A8`), `schoolSignaturePrintConfigs/{S}` (`F1`), `schoolSignatures/{I}` (`F0`), `sessionTransitions/{I}` (`D7`), `stockTransfers/{I}` (`D1`), `studentAttendanceEditLogs/{I}` (`B7`), `studentAuthorizedPickups/{I}` (`E4`), `studentRemarks/{I}` (`E2`), `teacherLeaves/{I}` (`B3`), `teachers/{I}` (`B2`), `transportPlanRequests/{I}` (`M1`), `visitorEntries/{I}` (`E6`) |

### Historical Pre-SLIM-3 Legend (Pass C / M4 / M5 Reference)
| Short | Original | Short | Original | Short | Original |
|---|---|---|---|---|---|
| `A` | `inD` | `B` | `me` | `E` | `exD` |
| `F` | `strR` | `G` | `okId` | `H` | `strM` |
| `J` | `idOk` | `K` | `mDa` | `L` | `modV` |
| `M` | `tsOk` | `N` | `mEx` | `Q` | `eS` |
| `R` | `int0` | `T` | `intR` | `U` | `mOw` |
| `V` | `oS` | `W` | `isOwn` | `X` | `kOpt` |
| `Y` | `modE` | `Z` | `schW` | `a0` | `iS` |
| `a1` | `kEx` | `a2` | `isoOk` | `a3` | `listM` |
| `a4` | `s120` | `a5` | `inSch` | `a6` | `mAS` |
| `a7` | `okOwn` | `a8` | `strL` | `a9` | `dfU` |
| `b0` | `td` | `b1` | `mEdit` | `b2` | `mView` |
| `b3` | `ssC` | `b4` | `sm128` | `b5` | `mapM` |
| `b6` | `isAuth` | `b7` | `eq2` | `b8` | `pOrg` |
| `b9` | `s80` | `c0` | `sM2` | `c1` | `sm40` |
| `c2` | `sSe` | `c3` | `csOk` | `c4` | `hasTs` |
| `c5` | `mV3` | `c6` | `oI` | `c7` | `sm120` |
| `c8` | `sm300` | `c9` | `pMem` | `d0` | `sameCr` |
| `d1` | `df` | `d2` | `oB` | `d3` | `actM` |
| `d4` | `iR2` | `d5` | `strL1` | `d6` | `modV3` |
| `d7` | `pairM` | `d8` | `pTS` | `d9` | `sfPM` |
| `e0` | `eq` | `e1` | `id2` | `e2` | `kUpd4` |
| `e3` | `oTs` | `e4` | `pO2` | `e5` | `sssC` |
| `e6` | `i02` | `e7` | `int1` | `e8` | `kExTs` |
| `e9` | `kSC` | `f0` | `modV2` | `f1` | `sameS` |
| `f2` | `sfP` | `f3` | `aByS` | `f4` | `i04` |
| `f5` | `kCancel4` | `f6` | `oSL` | `f7` | `pairR` |
| `f8` | `schW2` | `f9` | `sm24` | `g0` | `sR2` |
| `g1` | `staffRole` | `g2` | `cByS` | `g3` | `delOwn` |
| `g4` | `eCoS` | `g5` | `eqCS` | `g6` | `isCTD` |
| `g7` | `iso2` | `g8` | `kExUTs` | `g9` | `kFT` |
| `h0` | `mE3` | `h1` | `oMapK` | `h2` | `pairRM` |
| `h3` | `s60` | `h4` | `sameStu` | `h5` | `sm160` |
| `h6` | `sm260k` | `h7` | `uUM` | `h8` | `b2` |
| `h9` | `hasCT` | `i0` | `isCTS` | `i1` | `kCr` |
| `i2` | `kStu6` | `i3` | `kSUu` | `i4` | `kUpdC5` |
| `i5` | `kUpdMs4` | `i6` | `lm2` | `i7` | `msOk` |
| `i8` | `oB3` | `i9` | `oM` | `j0` | `oS2` |
| `j1` | `pMode` | `j2` | `rBday` | `j3` | `schW3` |
| `j4` | `uNM` | `j5` | `uSS` | `j6` | `vOC` |
| `j7` | `wDiary` | `j8` | `b3` | `j9` | `canEditMarkDoc` |
| `k0` | `canReadChildSummaryAsGuardian` | `k1` | `dfU4` | `k2` | `hasAnyTeacherSubjectScope` |
| `k3` | `hasFTs` | `k4` | `id3` | `k5` | `isCancelMeta` |
| `k6` | `isIssuedDocCore` | `k7` | `isStdCrudCol` | `k8` | `isValidIssuedCancel` |
| `k9` | `kCr3` | `l0` | `kCrTs5` | `l1` | `kIssuedStu` |
| `l2` | `kSF` | `l3` | `kStuTrp` | `l4` | `kSUs` |
| `l5` | `kUF` | `l6` | `modV5` | `l7` | `oI2` |
| `l8` | `pStu` | `l9` | `rSig` | `m0` | `s40` |
| `m1` | `salOk` | `m2` | `schR` | `m3` | `schR2` |
| `m4` | `sSR` | `m5` | `sSW` | `m6` | `vPerm` |
| `m7` | `wRemC` | `m8` | `actOwM` | `m9` | `canEditSalaryProfileSch` |
| `n0` | `canIssueParentCode` | `n1` | `canListTeacherScopes` | `n2` | `canReadAnyRemarksInSchool` |
| `n3` | `canRecalculateTermAttendance` | `n4` | `canRecordCashBookExpense` | `n5` | `canStaffWriteChildSummary` |
| `n6` | `canUpdDyn` | `n7` | `canWriteCertType` | `n8` | `hasCTs` |
| `n9` | `isActiveTeacher` | `o0` | `isAppendLogCol` | `o1` | `isAppOwner` |
| `o2` | `isCancelDiff6` | `o3` | `isCashBookBodyCore` | `o4` | `isComp` |
| `o5` | `isCTSt` | `o6` | `isDay` | `o7` | `isFeeOpsCol` |
| `o8` | `isSchoolCfgCol` | `o9` | `isValidChildSummary` | `p0` | `isValidJoinRequest` |
| `p1` | `isValidMember` | `p2` | `isValidStockTransfer` | `p3` | `isZeroCancel` |
| `p4` | `isZeroCancelFull` | `p5` | `kStuLeft` | `p6` | `kStuLife` |
| `p7` | `kStuUpd` | `p8` | `kUpd3` | `p9` | `kUpdU` |
| `q0` | `listR` | `q1` | `modE2` | `q2` | `mSV` |
| `q3` | `pOC` | `q4` | `pSch` | `q5` | `rDiary` |
| `q6` | `rRemC` | `q7` | `rStuE` | `q8` | `schR3` |
| `q9` | `sl2` | `r0` | `stdCrudMod` | `r1` | `uSF` |
| `r2` | `vStuG1` | `r3` | `vStuG2` | `r4` | `vStuG3` |
| `r5` | `vStuLife` | `r6` | `vStuTrp` | `r7` | `vYM` |
| `r8` | `wStuE` | `r9` | `allowStudentUpdate` | `s0` | `canActorUpdateMember` |
| `s1` | `canCreateAppendLog` | `s2` | `canCreateMemberDoc` | `s3` | `canCreateStudent` |
| `s4` | `canEditMarkScope` | `s5` | `canEditSchoolCalendar` | `s6` | `canEditStudentAttendance` |
| `s7` | `canGetMark` | `s8` | `canGuardianSelfLink` | `s9` | `canGuardianSelfUnlink` |
| `t0` | `canInviteRedeemCreate` | `t1` | `canIssueReceiptWithConcession` | `t2` | `canListMarks` |
| `t3` | `canReadAppendLog` | `t4` | `canReadFeeOps` | `t5` | `canReadParentMeetingDoc` |
| `t6` | `canReadSchoolCfg` | `t7` | `canReadStdCrud` | `t8` | `canReadStudents` |
| `t9` | `canTeacherReadMarkByScope` | `u0` | `canUpdateCashBookEntry` | `u1` | `canUpdateChildSummary` |
| `u2` | `canUpdateJoinRequest` | `u3` | `canUpdateMemberDoc` | `u4` | `canUpdateOrganisation` |
| `u5` | `canWriteFeeOps` | `u6` | `canWriteOrganisation` | `u7` | `canWriteParentMeetingDoc` |
| `u8` | `canWriteSchoolCfg` | `u9` | `cashBookApprovalLimit` | `v0` | `feeOpsMod` |
| `v1` | `isExamOpenForTeacher` | `v2` | `isSalaryMonthLockedInRules` | `v3` | `isValidAdmissionEnquiry` |
| `v4` | `isValidAdsWatchedWindow` | `v5` | `isValidAuditEntry` | `v6` | `isValidAuthorizedPickup` |
| `v7` | `isValidBackupExportLog` | `v8` | `isValidBirthdayWish` | `v9` | `isValidBulkImportLog` |
| `w0` | `isValidCashBookAuditLog` | `w1` | `isValidCashBookDayClosing` | `w2` | `isValidCashBookEntryCreate` |
| `w3` | `isValidCashBookSettings` | `w4` | `isValidClassAssignment` | `w5` | `isValidClassDiaryEntry` |
| `w6` | `isValidClassDiaryHistory` | `w7` | `isValidCoScholastic` | `w8` | `isValidDocumentType` |
| `w9` | `isValidEnquirySettings` | `x0` | `isValidExamInvigilatorDuty` | `x1` | `isValidExamRoom` |
| `x2` | `isValidExamSchedule` | `x3` | `isValidExamSeating` | `x4` | `isValidFeeAuditLog` |
| `x5` | `isValidFeeMessageSentLog` | `x6` | `isValidFeeOps` | `x7` | `isValidFeePolicy` |
| `x8` | `isValidFeeReceiptCreate` | `x9` | `isValidFeeStructure` | `y0` | `isValidGatePass` |
| `y1` | `isValidInviteCode` | `y2` | `isValidMark` | `y3` | `isValidMarkEditLog` |
| `y4` | `isValidMarksheetCounter` | `y5` | `isValidMarksheetRegisterCreate` | `y6` | `isValidMarksheetRegisterUpdate` |
| `y7` | `isValidOrganisation` | `y8` | `isValidOrgCodeReservation` | `y9` | `isValidOrgPlanCacheUpdate` |
| `z0` | `isValidOrgPlanCreate` | `z1` | `isValidOrgSubscriptionMap` | `z2` | `isValidParentLinkCode` |
| `z3` | `isValidParentMeeting` | `z4` | `isValidPeriodStructure` | `z5` | `isValidPromotionRecord` |
| `z6` | `isValidRemoteAdsConfig` | `z7` | `isValidSalaryAuditLog` | `z8` | `isValidSalaryMonthLock` |
| `z9` | `isValidSalaryMonthlyRecord` | `A0` | `isValidSalaryRuleConfig` | `A1` | `isValidSavedRole` |
| `A2` | `isValidSchool` | `A3` | `isValidSchoolBirthdayConfig` | `A4` | `isValidSchoolCalendar` |
| `A5` | `isValidSchoolCertificateCreate` | `A6` | `isValidSchoolClassOrder` | `A7` | `isValidSchoolNotice` |
| `A8` | `isValidSchoolRemarkCategoryConfig` | `A9` | `isValidSchoolSignatureCreate` | `B0` | `isValidSelfAdFreeUpdate` |
| `B1` | `isValidSessionTransition` | `B2` | `isValidSettingsMap` | `B3` | `isValidSignaturePrintConfig` |
| `B4` | `isValidStaffSalaryAdvance` | `B5` | `isValidStaffSalaryProfile` | `B6` | `isValidStdCrudDoc` |
| `B7` | `isValidStockCategory` | `B8` | `isValidStockItem` | `B9` | `isValidStockSettings` |
| `C0` | `isValidStockSupplier` | `C1` | `isValidStockTransaction` | `C2` | `isValidStudent` |
| `C3` | `isValidStudentAttendance` | `C4` | `isValidStudentAttendanceEditLog` | `C5` | `isValidStudentDocuments` |
| `C6` | `isValidStudentFeeOverride` | `C7` | `isValidStudentInfo` | `C8` | `isValidStudentRemarkCreate` |
| `C9` | `isValidSubjectRule` | `D0` | `isValidSubstitution` | `D1` | `isValidTeacher` |
| `D2` | `isValidTeacherAttendance` | `D3` | `isValidTeacherLeave` | `D4` | `isValidTeacherScope` |
| `D5` | `isValidTermInfo` | `D6` | `isValidTimetableCell` | `D7` | `isValidTimetableUndoSnapshot` |
| `D8` | `isValidTransportRoute` | `D9` | `isValidTransportSettings` | `E0` | `isValidTransportVehicleDocument` |
| `E1` | `isValidUserAccount` | `E2` | `isValidVisitorEntry` | `E3` | `kCT` |
| `E4` | `kStuG1` | `E5` | `kStuG2` | `E6` | `kStuG3` |
| `E7` | `kUS` | `E8` | `kUU` | `E9` | `mInSchool` |
| `F0` | `modE3` | `F1` | `oB2` | `F2` | `sM3` |
| `F3` | `validLinkRedeem` | `F4` | `isValidPrivacyProfile` | `F5` | `isValidRetentionSettings` |
| `F6` | `isValidDataRequest` | `F7` | `isValidIncidentLog` | `F8` | `canManageCurriculum` |
| `F9` | `isTeacherAssignedToCurriculum` | `G0` | `isValidCurriculumPlan` | `G1` | `isValidCurriculumTemplate` |
| `G2` | `isValidCurriculumSettings` | `G3` | `canReadCurriculumAsStaff` | `G4` | `canReadLibraryAsStaff` |
| `G5` | `canManageLibraryAsStaff` | `G6` | `isValidLibraryBook` | `G7` | `isValidLibraryLoan` |
| `G8` | `isValidLibrarySettings` | `G9` | `validLibraryIssueLock` | | |

---

## 7. Audit Findings (Preserved Behaviour — Not Silently Altered)

1. **Dead/tautological branches removed safely (zero behaviour change)**:
   - Removed unreachable top-level `match /{col}/{docId}` (`subscriptionPurchaseLocks`, `rewardedAdNonces`, `rewardedAdTransactions` `&& false`) because `match /{D=**}` already defaults to deny.
   - Removed dead `allow update: if isAppendLogCol(col) && false;` inside the org wildcard block.
   - Removed 5 tautological `size() <= N` checks inside `isValidStudentInfo` where `keys().hasOnly([...])` already enumerated exactly `N` distinct keys.
   - Removed unused `ex` parameter from `isValidOrgPlanCacheUpdate`.
2. **Behaviour vs previous documentation notes (behaviour left unchanged as required)**:
   - `stockTransfers` read currently checks `modV(orgId, 'stock')` (org-wide stock viewers can read transfers across schools without an `inSch(fromSchoolId) || inSch(toSchoolId)` filter). Previous map doc described school-scoping on read; Section 3.3 now matches actual rule behaviour. Flagged for review if school-scoped read restriction is desired in a future security task.
   - `studentInfo` and `studentDocuments` delete is Owner-or-teardown (`delOwn(orgId, studentId)`), rather than `schW2('students', 'studentRegister')`. Section 3.3 now reflects actual rule behaviour.
   - `documentTypes` is an explicit `match /documentTypes/{I}` block (not inside `isStdCrudCol`). Section 3.3/3.4 now reflect actual rule placement.
   - `curriculumTemplates` read (`get`/`list`) is gated by `canManageCurriculum` (pre-SLIM-3 `F8`, now `j0`), i.e., curriculum managers only — NOT `canReadCurriculumAsStaff` (pre-SLIM-3 `G3`, now `s0`). Previous map doc mistakenly listed `G3`; Section 3.3 now matches actual rule behaviour (preserved identically in RULES-SLIM-3).
   - `cashBookEntries` create permission is factored into `H5(O, A())` (combining `cashBook` and `transport` permission checks under one `K(O)` + `q4(c, b.schoolId)` lookup), and `cashBookAuditLogs` create uses `Z(O, mod, V())`, eliminating redundant member lookups so Transport-to-CashBook writes remain well under Firestore's 1,000-expression runtime ceiling.
