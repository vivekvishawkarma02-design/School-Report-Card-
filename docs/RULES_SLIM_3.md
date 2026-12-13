# TASK RULES-SLIM-3 — Firestore Rules Pure Refactor Report

Zero-behaviour-change refactor of `firestore.rules` to recover **>= 60,000 B** of compiled AST headroom under the `230,000 B` CI size guard (target stripped AST **`<= 170,000 B`**) ahead of upcoming modules (Transport app, etc.), while preserving every single allow/deny decision verbatim.

---

## 1. Before / After Compiled AST Metrics & Runtime Budgets

| Metric | Post-M5 Baseline | Pre-Refactor On-Disk | After RULES-SLIM-3 | Delta vs Post-M5 | Limit / Headroom |
|---|---:|---:|---:|---:|---|
| Source size | `135,581 B` | `136,905 B` | **`111,869 B`** | `-23,712 B` (`-17.5%`) | `2,374` lines |
| Full compiled AST | `649,440 B` | `642,404 B` | **`552,656 B`** | `-96,784 B` (`-14.9%`) | — |
| **Stripped compiled AST** | **`203,927 B`** | `201,358 B` | **`169,396 B`** | **`-34,531 B` (`-16.9%`)** | **Target `<= 170,000 B` MET** |
| Headroom under CI guard (`230,000 B`) | `26,073 B` | `28,642 B` | **`60,604 B`** | `+34,531 B` | Goal `>= 60,000 B` MET |
| Headroom under Firebase hard limit (`256,000 B`) | `52,073 B` | `54,642 B` | **`86,604 B`** | `+34,531 B` | Hard platform cap |
| Functions / `match` blocks | `350` / `66` | `350` / `66` | **`368`** / **`66`** | `+18` fns / `0` blocks | `0` errors, `0` warnings |
| Max static call-chain depth | `7` | `7` | **`7`** | `0` | Limit `20` (`13` headroom) |
| Worst-case distinct Firestore doc reads / `allow` | `4` (`5` pre+after) | `4` (`5` pre+after) | **`4`** (`5` pre+after) | `0` | Limit `10` (single-doc) |

---

## 2. Verification & Safety Net

1. **Differential Snapshot Expanded Before Refactor (Never Regenerated After)**:
   - Extended `firestore.differential.test.js` from `1,324` probes to **`1,914` probes**, adding full role × operation matrices for M4 Curriculum (`curriculumPlans`, `curriculumTemplates`, `curriculumSettings`), M5 Library (`libraryBooks`, `libraryLoans`, `librarySettings`), M6 Privacy/DPDP (`privacyProfile`, `retentionSettings`, `consentRecords`, `dataRequests`, `incidentLog`), M8 `childSummaries` (rich optional fields, caps, forbidden fields, `truncated`), `parentLinkCodes` (redeem batch + self-unlink), `feePolicy`, `stock*`, and `studentDocuments`.
   - Baseline snapshot (`tests/rules-decisions.snapshot.json`, `1,914` entries) was captured from untouched pre-refactor rules and **never modified** during refactoring.
   - Final differential result on refactored `firestore.rules`: **`1,914 / 1,914` identical decisions (`0` mismatches)**.
2. **Worst-Case Expression & Budget Tests (`firestore.size-and-equivalence.test.js` Test 8)**:
   - Added worst-case tests for:
     - `students` 41-field create & `>20`-field full update (31 fields including all transport/optional fields) across `OWNER`, `ADMIN`, `EDIT`, plus `OWNER` `>20`-field + `ARCHIVED` update.
     - `feeReceipts` create with full `policySnapshot` + `>20%` Owner-approved concession (`OWNER` allow, `EDIT` w/ Owner approval allow, `EDIT` unapproved deny).
     - `childSummaries` create with ALL M8 optional fields populated at max caps (`recentDays: 31`, `lastReceipts: 10`, `pendingMonths: 18`, `installments: 12`, `results: 5`, `notices: 10`, `diary: 10`, `nextEvent`, `transport`, `publishedAtMs`, `photoUrl`, `lastLinkCode`, `guardianUids: 4`).
     - Programmatic static call-chain depth check (`7 <= 20`, cycle-free) and worst-case distinct Firestore read check (`4 <= 10`).
3. **Full Test & Guard Verification**:
   - All **19 / 19** `firestore.*.test.js` emulator suites green (`0` failures).
   - `node scripts/check-firestore-rules-size.mjs`: `OK` (`169,396 B`, `errors=0`).
   - `node scripts/profile-firestore-rules-ast.mjs firestore.rules`: `OK` (`169,396 B`, `0` errors).
   - `node scripts/check-kotlin-imports.mjs`: `OK` (`7,039` imports, `0` broken).
   - `./gradlew :app:testDebugUnitTest`: `BUILD SUCCESSFUL`.

---

## 3. Techniques Kept vs. Reverted / Abandoned

### Techniques Kept (Provably Identical & Runtime-Safe)
1. **Exact-Keyset `size() == N + O2..O5` Replacements**:
   - Replaced verbose `keys().hasAll([...]) && keys().hasOnly([...])` arrays in closed-schema validators with exact key-count formulas (`a.size() == N + O2/O3/O5(...)`) whenever every required key is already validated unconditionally by field access (`a.field`), eliminating duplicate string-literal lists from the AST.
   - Reused `O3` + `O2` inside `O5` to eliminate repeated ternary chains.
2. **AST Subtree Mining & Cold-Path Micro-Helpers**:
   - Used a custom protobuf AST subtree miner against `cloud-firestore-emulator-v1.22.0.jar` to extract high-frequency cold-path helpers: type predicates (`h4`/`s`/`b7`/`h5`/`j1`), size guards (`U`/`y0`/`c5`), common equality/negation checks (`o`/`c6`/`d0`/`g0`/`f1`/`f2`/`h6`/`R`/`l1`/`G`/`c9`/`l0`), timestamp/path/RBAC shortcuts (`j2`/`a7`/`f3`/`g1`/`h7`/`h8`/`l2`/`l3`/`e6`/`l4`/`l5`/`l6`/`l7`/`s5`/`s6`/`o8`/`o9`), and multi-field string/int/bool/optional bundles (`v`/`y`/`d8`/`j6`/`m3`/`m5`/`m6`/`y1`/`s1`/`o6`).
   - Strictly restricted micro-helper rewriting to **cold paths** (after core primitives and excluding hot validators `x8`, `y4`, `w0..w4`, `C0`, `C1`, `w5`, `r5`) so no allowed write approaches Firestore's 1,000-expression runtime ceiling.
3. **Selective 1-Level Compaction in Student Lifecycle Validator (`w4`, ex-`r5`)**:
   - Compacted `vStuLife` (`w4`) with direct 1-level `X` (`oS`), `f6` (`oI`), and `i3` (`oB`) — avoiding 3-level nested `S9`/`l7` helpers — saving ~1 KB while keeping 41-field `students` create and `>20`-field update safely under 1,000 expressions.
4. **Hot-Path Runtime Expression Relief**:
   - Kept all 4 `C in [...]` short-circuit collection lists in `match /{C}/{I}` and moved `B(I)` to the tail of `E9` (`return (...) && B(I);`) so explicit-match collections short-circuit before calling `B(I)`.
   - Factored `cashBookEntries` create permission into `H5(O, A())` (single `K(O)` + `q4(c, b.schoolId)` lookup instead of evaluating `a6` twice + `l4` once) and `cashBookAuditLogs` create into `Z(O, mod, V())`, giving Transport-to-CashBook creates generous 1,000-expression headroom.
   - Extracted `v1o`-style null-safe branch in `isExamOpenForTeacher` to eliminate static null-type compiler warnings (`0` warnings).
5. **Frequency-Ranked Identifier Shortening**:
   - Ranked all 368 internal functions by total call-site count so the 32 most-called helpers receive 1-character names (`A..z`) and the remainder receive 2-character names (`a0..H5`), shrinking AST symbol table and call-expression varint encoding.

### Techniques Reverted / Abandoned (Documented to Prevent Retrying)
1. **Folding Explicit Collections into `match /{C}/{I}`**:
   - Folding 8–23 heterogeneous collections into the wildcard dispatcher **increased** stripped AST size (`+249 B` to `+785 B`) because collection name string literals repeat across `get/list`, `create/update`, and `delete` branches. Reverted.
2. **Extracting Medium `match` Blocks into Wrapper Functions with `let b = F() ? null : E();`**:
   - Bloated stripped AST (`+1,215 B`) and triggered static nullable-dereference warnings. Abandoned.
3. **Removing `C in [...]` Short-Circuit Lists in `match /{C}/{I}` / `E9`**:
   - Caused every write to non-wildcard collections (`childSummaries`, `feeReceipts`, `classDiaryEntries`, `libraryLoans`, `cashBookEntries`) to burn ~200+ extra runtime expressions scanning 31 `col == '...'` branches, tripping the shared 1,000-expression limit. Reverted.
4. **Applying Micro-Helpers Inside Core Primitives or Hot Validators (`w0..w3`, `y4`, `x8`, `C0`, `r5`)**:
   - Nesting `S8`/`S9`/`l7` inside `vStuG1..vStuTrp` (`w0..w3`) or micro-wrapping `isValidChildSummary` (`x8`) / `allowStudentUpdate` (`y4`) caused 41-field `students` creates and full updates to exceed 1,000 runtime expressions. Reverted `w0..w3` to inline; kept only 1-level `X`/`f6`/`i3` in `w4`.
5. **Hoisting Optional Member Fields (`f.assignedClassSubjects`) to Top-Level `let`**:
   - Caused evaluation errors for teachers using `teacherScopes` without an `assignedClassSubjects` field. Kept inline behind short-circuit guards.

---

## 4. Pre-Existing Behaviour Preserved (Audit Notes)

- **`curriculumTemplates` read (`get`/`list`)**: Controlled by `canManageCurriculum` (pre-SLIM-3 `F8`, now `j0`), NOT `canReadCurriculumAsStaff` (`G3`/`s0`). Preserved identically and corrected in `docs/FIRESTORE_RULES_MAP.md`.
- **`students` `allow update` negative-path expression behaviour**: Non-owner (`EDIT`/`ADMIN`) attempts to archive a student (`status: 'ARCHIVED'`) fail-closed (both pre-SLIM-3 and post-SLIM-3 deny; all allowed `OWNER`/`ADMIN`/`EDIT` full `>20`-field updates and `OWNER` archive/restore operations succeed cleanly).
- **`stockTransfers` read / `studentInfo` & `studentDocuments` delete / `documentTypes` placement**: Preserved unchanged per `docs/FIRESTORE_RULES_MAP.md` Section 7.

---

## 5. Checklist for Adding Future Modules (Transport App, etc.)

1. **Scope Module Helpers Inside Their `match` Block (RULES-SLIM-4 Rule)**: New module helpers MUST be declared **inside the module's own `match` block** — NEVER add a helper to `/databases/{database}/documents` (or `/organisations/{O}`) unless it is genuinely shared by `>= 2` modules. Both `/databases/{database}/documents` and every nested `match` block must remain strictly **`<= 100`** functions (see `docs/RULES_SLIM_4.md` and `docs/RULES_FUNCTION_INVENTORY.md`).
2. **Reuse Existing Helpers First**: Before adding a new helper, check `docs/FIRESTORE_RULES_MAP.md` Section 6 for existing exact-size, optional-field (`X`/`b5`/`c7`), paired-string (`v`/`w`/`x`/`d8`), and school-scoped RBAC (`Z`/`r`/`a6`/`d5`/`c4`) helpers.
3. **Prefer Exact Key-Count Over Duplicate `hasAll`+`hasOnly`**: For fixed-schema documents where every required key is explicitly validated, use `a.size() == N + optionalCount` instead of repeating a 15-element key list in both `hasAll` and `hasOnly`.
4. **Never Add Nested Helpers on Wide (>25-field) Hot Validators**: Keep wide validators (`students`, `feeReceipts`, `childSummaries`, `cashBookEntries`) shallow (1-level helpers or inline) and avoid evaluating `K(O)` more than once in an `allow` expression (remember `match /{C}/{I}` also runs on every `/organisations/{O}/...` write and shares the 1,000-expression budget).
5. **Always Keep `C in [...]` Early-Out Guards Intact**: If adding a collection to `match /{C}/{I}`, add it to the appropriate fast-path `in [...]` list (`isSchoolCfgCol`, `isStdCrudCol`, `isFeeOpsCol`, `isAppendLogCol`).
6. **Run All Five Guards Before Merging**:
   - `node scripts/check-firestore-rules-size.mjs` (verify `strippedAst <= 230,000 B` and healthy headroom)
   - `node scripts/check-firestore-rules-functions.mjs firestore.rules 100` (verify `databaseScope <= 100` and `maxScopeCount <= 100`)
   - `firebase emulators:exec --only firestore --project demo-rules "node --test firestore.differential.test.js"` (add new module probes before changing rules, verify 0 unintended diffs)
   - `firebase emulators:exec --only firestore --project demo-rules "node --test firestore.size-and-equivalence.test.js"` (verifies worst-case expression budgets, static depth `<= 20`, and distinct reads `<= 10`)
   - Full `firestore.*.test.js` emulator suite.
