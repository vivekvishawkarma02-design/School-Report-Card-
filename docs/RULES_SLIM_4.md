# TASK RULES-SLIM-4 — Firestore Rules Per-Scope Function Refactor Report

Pure, zero-behaviour-change refactor of `firestore.rules` to fix the production Firebase Rules compiler (`firebaserules.googleapis.com`) rejection:

> `HTTP 400 INVALID_ARGUMENT: "Ruleset is too complex to compile. Reduce the number of functions declared in the same scope (for example, at the service or database level), or move helper functions into the match blocks that use them."`

The local Firestore emulator and stripped-AST size check (`scripts/check-firestore-rules-size.mjs`) do not enforce this per-scope compiler limit. At baseline (commit `8ab871c`, post-M10), all **379** `function` declarations lived in one scope (`/databases/{database}/documents`).

---

## 1. Before / After Function Counts per Scope & Compiled AST Metrics

| Metric | Before (Baseline `8ab871c`) | After RULES-SLIM-4 | Delta | Limit / Guard |
|---|---:|---:|---:|---|
| **`/databases/{database}/documents` functions** | **`379`** | **`88`** | **`-291` (`-76.8%`)** | **`<= 100` (hard target MET)** |
| `/organisations/{O}` functions | `0` | **`88`** | `+88` | `<= 100` (enforced by CI guard) |
| Nested / leaf `match` blocks (60 blocks) | `0` | **`135`** (max `12` in any block) | `+135` | `<= 100` per block |
| Service / root-level functions | `0` | **`0`** | `0` | `<= 100` |
| **Total `function` declarations** | `379` | **`311`** | **`-68`** | — |
| **Max functions in any single scope** | `379` | **`88`** | **`-291`** | **`<= 100` (`12` headroom)** |
| Source file size | `116,448 B` (`2,475` lines) | **`117,799 B`** (`2,314` lines) | `+1,351 B` | — |
| Full compiled AST | `578,117 B` | **`587,823 B`** | `+9,706 B` | — |
| **Stripped compiled AST** | `176,831 B` | **`180,315 B`** | **`+3,484 B`** | **`<= +4,000 B` budget MET; `49,685 B` under `230,000 B` CI guard** |
| Headroom under Firebase hard limit (`256,000 B`) | `79,169 B` | **`75,685 B`** | `-3,484 B` | Hard platform cap |
| Static max call-chain depth | `7` | **`7`** (`E8 -> D0 -> k4 -> e9 -> g8 -> b8 -> H`) | `0` | Limit `20` (`13` headroom) |
| Worst-case distinct Firestore doc reads / `allow` | `4` (`5` pre+after) | **`4`** (`5` pre+after) | `0` | Limit `10` (single-doc) |

### Top Scopes After Refactor
| Scope | Functions |
|---|---:|
| `/databases/{database}/documents` | `88` |
| `/databases/{database}/documents/organisations/{O}` | `88` |
| `/databases/{database}/documents/organisations/{O}/schools/{S}` | `12` |
| `/databases/{database}/documents/organisations/{O}/schools/{S}/students/{I}` | `12` |
| `/databases/{database}/documents/organisations/{O}/members/{I}` | `10` |
| `/databases/{database}/documents/organisations/{O}/{C}/{I}` | `9` |
| `/databases/{database}/documents/organisations/{O}/cashBookEntries/{I}` | `6` |
| `/databases/{database}/documents/organisations/{O}/busSummaries/{I}` | `5` |
| `/databases/{database}/documents/organisations/{O}/childSummaries/{I}` | `5` |
| `/databases/{database}/documents/organisations/{O}/schools/{S}/marks/{I}` | `4` |
| `/databases/{database}/documents/organisations/{O}/parentMeetings/{I}` | `3` |
| `/databases/{database}/documents/organisations/{O}/studentInfo/{I}` | `3` |
| 16 collections with `2` functions each | `2` each (`32`) |
| 34 collections with `1` function each | `1` each (`34`) |

*(Worst-case cumulative functions visible to any leaf rule is now `88 + 88 + 12 = 188`, below the pre-RULES-SLIM `~194–213` baseline that already compiled cleanly on Firebase.)*

---

## 2. What Moved, What Was Inlined, and What Stayed Shared

Full 379-function before/after audit is in **`docs/RULES_FUNCTION_INVENTORY.md`**.

1. **Moved into Leaf / Subtree `match` Blocks (`135` functions across `60` blocks, `+2 B` stripped AST)**:
   - Every function whose call graph is strictly contained in one `match` block (or the `schools/{S}` subtree) was moved verbatim inside that `match` block with zero signature or logic changes (e.g., `schools/{S}`: 12, `students/{I}`: 12, `members/{I}`: 10, `{C}/{I}`: 9, `cashBookEntries/{I}`: 6, `childSummaries/{I}`: 5, `busSummaries/{I}`: 5, `marks/{I}`: 4, `parentMeetings/{I}`: 3, `studentInfo/{I}`: 3, plus 16 blocks with `2` and 34 blocks with `1` function each).
   - Function names remain globally unique across scopes so static analyzers (`firestore.size-and-equivalence.test.js` Test 8d) remain exact.
2. **Scoped Org-Wide RBAC & Domain Helpers into `/organisations/{O}` (`88` functions)**:
   - Moved org-only RBAC, member-permission, school-scope, teacher-scope, audit/cancel, and shared parent/driver link helpers from `/databases/{database}/documents` into `match /organisations/{O}`.
   - Kept **`88`** genuinely database-wide pure primitives (auth/request aliases, string/int/list/map/timestamp/date validators, collection-group read helpers `r9`/`I3`, and universal field-diff/keyset helpers) at `/databases/{database}/documents`.
3. **Inlined Tiny Single-Expression Micro-Wrappers (`68` functions eliminated, `+3,484 B` stripped AST)**:
   - Inlined 68 ultra-low-call-count (`1`–`6` call sites) single-return wrappers introduced during RULES-SLIM-3 (e.g., `y0`, `F2`, `s3`, `t2`, `t3`, `t5`, `t1`, `m7`, `i4`, `t6`, `l4`, `u4`, `u0`, `s6`, `u2`, `u8`, `s9`, `u3`, `p3`, `p4`, `p8`, `o8`, `o9`, `p5`, `o7`, `o6`, `k5`, `q1`, `m0`–`m6`, `m8`, `m9`, `l0`–`l3`, `l5`–`l7`, `l9`, `n8`, `o1`, `o4`, `j2`, `j3`, `j6`, `j7`, `k0`, `k6`, `h4`–`h9`, `j1`, `f1`, `g1`, `g2`, `g4`, `i6`, `d6`, `e5`).
   - Preserved all hot validators (`w0`–`w4`, `y4`, `x8`, `C0`, `C1`, `E8`, `E9`) and all `let`-bearing helpers intact so runtime expression counts remain safely below 1,000.

---

## 3. New Real-Compiler CI Guard & Loud HTTP 400 Diagnostics

1. **`scripts/check-firestore-rules-functions.mjs`** (new):
   - Comment- and string-aware scope parser counting `function` declarations in `<root>`, `service ...`, `/databases/{database}/documents`, and every nested `match` block.
   - Fails with exit code `2` if the database/service scope OR any individual `match` block exceeds `--limit` (default `100`), printing the top scopes and pointing to `docs/RULES_FUNCTION_INVENTORY.md`.
2. **`scripts/test-check-firestore-rules-functions.mjs`** (new, 3/3 unit tests):
   - Verifies comment/string/map-literal immunity, CLI pass/fail on database and nested match scopes, and `release-firestore-rules.mjs` HTTP 400 diagnostics.
3. **`.github/workflows/deploy-firebase.yml`** (updated):
   - Added step **`Check Firestore Rules function count per scope (<= 100)`** immediately after `Check Firestore Rules compiled size (<= 230,000 bytes)`, and surfaced `Functions per Scope` (`db=..., max=...`) in `$GITHUB_STEP_SUMMARY`.
4. **`scripts/release-firestore-rules.mjs`** (updated):
   - On HTTP 400 from `firebaserules.googleapis.com` whose response body contains `"too complex to compile"` (case-insensitive), emits a loud `::error::` line with current per-scope counts and the full top-scopes breakdown pointing to `docs/RULES_FUNCTION_INVENTORY.md`, while preserving the existing non-zero exit and full error body without ever logging credentials.

---

## 4. Verification Summary

- `node scripts/check-firestore-rules-functions.mjs firestore.rules 100`: **PASS** (`databaseScope=88`, `maxScope=88 <= 100`, `totalFunctions=311`).
- `node scripts/check-firestore-rules-size.mjs firestore.rules 230000`: **PASS** (`strippedAst=180,315 B`, `49,685 B` under guard, `errors=0`, `warnings=0`).
- `firestore.differential.test.js`: **`2,037 / 2,037` probes identical — `0 decision changes`** (snapshot `tests/rules-decisions.snapshot.json` untouched).
- `firestore.size-and-equivalence.test.js`: **PASS** (including Test 8 worst-case expression budgets, static depth `7 <= 20`, distinct doc reads `4 <= 10`).
- All **21 / 21** `firestore*.test.js` emulator suites (**131 / 131** tests, including `firestore.test.js`): **PASS**.
- `node --test scripts/test-check-firestore-rules-functions.mjs` (**3 / 3**) + `bash scripts/test-deploy-indexes-handling.sh`: **PASS**.
- Zero Kotlin/Android code changes (`node scripts/check-kotlin-imports.mjs` clean).

---

## 5. Rule of Thumb for Future Modules (M11+, Transport Live, etc.)

> **New module helpers go INSIDE the module's `match` block; NEVER add to `/databases/{database}/documents` (or `/organisations/{O}`) unless shared by `>= 2` modules.**

- Keep **both** `/databases/{database}/documents` and `/organisations/{O}` strictly **`<= 100`** functions (enforced automatically by `scripts/check-firestore-rules-functions.mjs` in CI).
- Keep function names globally unique across `match` blocks so static call-depth / doc-read checks remain exact.
- Run **both** `node scripts/check-firestore-rules-size.mjs` and `node scripts/check-firestore-rules-functions.mjs firestore.rules 100` before pushing any rules edit.
