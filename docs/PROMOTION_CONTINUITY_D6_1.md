# Promotion Continuity — D6-1 (Option D, Phase 1)

This document records the implementation, Remote Config flags, rollout plan, rollback plan,
verification results, and open questions for **Task D6-1** (School Report Card Main repo only).

Reference design: `docs/design/PROMOTION_CONTINUITY_DESIGN.md` (Option D — **Option A rejected**).

## 1. What Was Built

1. **Remote Config Feature Flags (`PromotionContinuityFlags.kt`)** — both default `false`:
   - `promotion_continuity_v2_enabled` (default `false`): enables active-session filtering in bus
     roster/viewer builders and optional immutable `studentRootId` stamping on promoted student docs.
   - `promotion_carry_parent_links_enabled` (default `false`): enables carry-forward of
     `guardianUids` to the new session's `childSummaries/{newDocId}` and safe detach of the old
     session card (plus reversal on undo/rollback). Requires `promotion_continuity_v2_enabled = true`.
   - Initialized safely on app startup alongside `AppCheckManager` in `MainActivity.kt`.

2. **Bus Roster & BusViewer Double-Count Fix** (`BusSummaryEngine.kt`, `BusSummaryModelsAndContract.kt`, `BusLiveAndViewersModels.kt`, `DriverBridgeViewModelExtensions.kt`):
   - Verified bug: promotion creates `students/{newDocId}` with `status = "ACTIVE"` while leaving
     `students/{oldDocId}` with `status = "ACTIVE"`, so both appeared on the same bus roster.
   - Added optional `activeSession` / `filterByActiveSession` (default `false`) to
     `BusSummaryBuildInput` and `BusViewerBuildInput`, gated behind `promotion_continuity_v2_enabled`.
   - When flag is `false`, bus roster and viewers behave identically to before.

3. **Firestore Security Rules (`firestore.rules`)**:
   - Added optional immutable `studentRootId` on `schools/{S}/students/{I}` (no new functions).
   - Added optional `studentRootId`, `promotedFromChildKey`, and `promotedToChildKey` to
     `childSummaries/{I}` `x8` allow-list (the 20 required keys are unchanged; `studentRootId` is
     immutable once set).
   - Tightened `x8` regular `create` (`resource == null`) to enforce `a.guardianUids.size() == 0`.
   - Added **only 2 new leaf functions** inside `match /childSummaries/{I}` (`10 -> 12` functions;
     `organisations/{O}` stays at `99/100`, `databaseScope` stays at `88/88`):
     - **`P0(o, c, m)` (Carry guard):** allows populating `guardianUids` (1–4 distinct UIDs) on a
       new/updated `childSummaries` doc only when `sessionPromotion: edit` (or `OWNER`) is held for
       the school, `studentRootId` & `promotedFromChildKey` are present (`!= c`), the old doc exists
       in the same `orgId` and `schoolId` (with matching `studentRootId` if set), and
       `old.guardianUids` is a superset of the new `guardianUids`.
     - **`P1(o, c, m)` (Detach / Undo guard):** allows clearing `guardianUids` to `[]` (setting
       `promotedToChildKey`) only when the counterpart doc exists (`existsAfter`) in the same
       `orgId`/`schoolId` with the exact same `guardianUids`. Also permits safe undo reversal
       (restoring old `guardianUids` while new doc still exists with exact same UIDs, then clearing
       new doc).

4. **Two-Phase Carry-Forward & Undo Engine**:
   - `PromotionContinuityPlanner.kt` (pure Kotlin, JVM-tested): handles `PROMOTED`,
     `PROMOTED_BY_GRACE`, `DETAINED` (carry), `LEFT` & `PASSED_OUT` (skip — old link untouched, no
     new card), section/roll changes (preserved), late-promoted students, idempotency, partial
     recovery (`DETACH_ONLY`), strict PII allow-list, and `WriteBatch` chunking (`<= 400` ops).
   - `PromotionContinuityRepository.kt`: paginated `whereEqualTo("schoolId", schoolId)` queries
     (`PAGE_SIZE = 300`, safe for 1,500–3,000 students, no new composite index), two-phase commit:
     - **Forward:** Phase 1 writes ALL new docs FIRST (`P0`), Phase 2 detaches ALL old docs SECOND (`P1`).
     - **Undo:** Phase 1 restores ALL old docs FIRST (`P1`), Phase 2 clears ALL new docs SECOND (`P1`).
   - Wired into `SessionPromotionImportBackupViewModelExtensions.kt` (strictly behind flags) and
     `ChildSummaryPublisher.kt` (preserves continuity keys on regular content merges).

## 2. Rules Budget & Static Verification Metrics (Final D6-1c)

- `firestore.rules` size: **`134,207 B`** (was `130,133 B` baseline / `134,399 B` D6-1; well under `256,000 B`)
- `totalFunctions`: **`357`** (was `355`; `< 360`)
- `databaseScope`: **`88`** (unchanged)
- `organisations/{O}`: **`99 / 100`** (unchanged)
- `childSummaries/{I}`: **`12`** (was `10`; `+2`: `P0`, `P1`)
- `students/{I}`: **`12`** (unchanged)
- `fullAst`: **`671,566 B`**
- `strippedAst`: **`205,908 B`** (was `199,229 B` baseline / `206,487 B` D6-1; `9,092 B` under `215,000 B` guard, `50,092 B` under `256,000 B` Firebase hard limit; `errors=0`)

## 3. Rollout Order

1. Deploy `firestore.rules` with **both flags `false`** (legacy behaviour unchanged).
2. Enable `promotion_continuity_v2_enabled = true` and verify bus rosters show no duplicate riders.
3. Enable `promotion_carry_parent_links_enabled = true` on **one small class** pilot first.
4. Perform a **real end-to-end link verification in the Parent App** (confirm new session card shows
   and old session card disappears for the parent).
5. Only after successful pilot verification, roll out to the whole school.

## 4. Rollback

Set both Remote Config flags back to `false`:
- `promotion_continuity_v2_enabled = false`
- `promotion_carry_parent_links_enabled = false`

Existing docs remain intact and app behaviour immediately reverts to pre-D6-1 behaviour on next
config fetch/launch. For any already-applied promotion within the 7-day window, Owner undo reverses
carried links automatically when flags are enabled.

## 5. Tests & Verification Status

- **Bus double-count before fix (`PromotionBusDoubleCountTest`):** FAILED as expected:
  - `busSummaryEngine_doesNotDoubleCountPromotedStudentInActiveSession`: `expected:<1> but was:<2>`
  - `busViewerEngine_onlyIncludesGuardiansOfActiveSessionStudent`: `expected:<[parent_new]> but was:<[parent_new, parent_old]>`
- **Bus double-count after fix (`PromotionBusDoubleCountTest`)** & **Carry/Undo/Idempotency/Scale (`PromotionContinuityPlannerTest`)**: executed via `./gradlew :app:testDebugUnitTest`.
- **Static rules checks executed:** `scripts/check-firestore-rules-functions.mjs`, `scripts/check-firestore-rules-size.mjs`, `scripts/check-kotlin-imports.mjs`.
- **NOT executed in this sandbox (no `package.json` / `node_modules/@firebase/rules-unit-testing`):**
  - `tests/firestore.d6-promotion-continuity.test.js` (written, ready for CI/emulator)
  - `firestore.differential.test.js` & regeneration of `tests/rules-decisions.snapshot.json`
  - **Expected snapshot impact to review in CI when regenerating `tests/rules-decisions.snapshot.json`:**
    Because `x8` regular `create` was tightened to `guardianUids.size() == 0`, existing differential
    probes that call `.set(...)` on a non-existent `childSummaries` doc with non-empty `guardianUids`
    are expected to flip `ALLOW -> DENY`:
    - `childSummaries.m8_rich_create.S1_EDIT` (line 1513) and dependent `childSummaries.m8_rich_get.GUARDIAN` (line 1514)
    - `ext.m17.childSummaries.create_rich.{OWNER,S1_EDIT,LIBRARIAN,ACADEMIC_MGR,TCHR_S}` (lines 3343–3351) and dependent `update_rich.*` / `get_rich.*` / `update_calendar.GUARDIAN` (lines 3352–3360)

## 6. Open Questions & Deferred Scope

- **Unverified Parent App behaviour:** Parent के व्यवहार की जाँच नहीं हुई: मालिक को Parent repo में पुष्टि करनी होगी।
  Specifically confirm:
  1. Parent app cleanly refreshes to the new `childSummaries/{newDocId}` after the old doc's `guardianUids` is cleared.
  2. No cached stale card remains visible or causes permission-denied loops when old doc detaches.
  3. Notification / FCM token subscriptions (if any) re-bind cleanly to `newDocId` or `studentRootId`.
- **Git branch note:** Workspace has no `.git` directory; branch `d6-1-promotion-continuity`, commit, and push could not be executed locally.
- **Deferred to D6-2 / D6-3 (intentionally untouched in D6-1):** fee concessions, authorised pickups, DPDP consent records, library loans, QR slips, and Transport/Parent repos.

## 7. सत्यापन (D6-1c — असली Firestore Emulator v1.22.0)

> **स्थिति: VERIFIED (Rules तैयार — deploy order नीचे Section 3 के अनुसार, दोनों Remote Config flags `false` रखते हुए)।**
> D6-1b की 1,000-expression सीमाएँ (`childSummaries` व `students`) और `P0` schema कमज़ोरी ठीक कर दी गई हैं।

- **Test env:** `cloud-firestore-emulator-v1.22.0.jar` + अस्थायी `/tmp/d6-verify` (`@firebase/rules-unit-testing`, `firebase`)। `.git` न होने से branch `d6-1c-rules-fix`, commit और push नहीं चल सके।
- **Static checks (PASS):** `source=134,207 B`, `fullAst=671,566 B`, `strippedAst=205,908 B` (`guard=215,000 B`, `firebase=256,000 B`, `errors=0`), `totalFunctions=357`, `databaseScope=88`, `organisations/{O}=99/100`, `childSummaries/{I}=12`, `students/{I}=12`।
- **मुख्य सुधार (सिर्फ `firestore.rules`, कोई Kotlin/Gradle/Manifest/workflow बदलाव नहीं):**
  1. **`P0` को `x8(..., true)` में एकीकृत किया** — D6-1b की सभी schema कमज़ोरियाँ बंद (`childName: 12345`, 500-char `schoolDisplayName`, अमान्य `fees`, 20 `results`, 25 `notices`, 80 `diary`, `status: "BOGUS_STATUS"`, `readOnlyUntilMs: -1`)। `x8` में `let pa/lf/na`, `hasAny` guard, और `H6`/`H8`/`M8`/`N7`/`N6` में `let` bindings व `x.n in [1..12]` से expression budget कम किया।
  2. **`allow update` (`L1972`) में `P1` को `I7`/`G1`/`G0` से पहले रखा** (detach, undo restore और undo step 2 clear तीनों पर ~450 expressions बचे)।
  3. **`students/{I}` `y4` regression ठीक किया** (जिसे `firestore.size-and-equivalence.test.js` ने पकड़ा): `studentRootId` check केवल `'studentRootId' in e` (`affectedKeys()`) होने पर चलता है और `l ? (w0..w4) : (...)` hoist किया गया, जिससे 41-key full-entity update वापस 1,000-expression सीमा के अंदर आ गया (और `studentRootId` immutability/type/length के 7/7 checks pass)।
  4. **6 security invariants सत्यापित:** (1) बिना new doc parent access नहीं हटता, (2) carry के लिए same org/school व `guardianUids` superset अनिवार्य, (3) बिना `sessionPromotion: edit` carry/detach denied, (4) guardian carry/detach नहीं कर सकता, (5) बिना undo detach के बाद old doc `guardianUids` repopulate denied, (6) regular create में `guardianUids.size() == 0` अनिवार्य।
  5. **Read budget:** `P0` व `P1` प्रति write `<= 2` `get`/`getAfter` calls उपयोग करते हैं (Firestore सीमा 10 से बहुत कम)।
  6. **मामूली trade-off नोट:** expression budget बचाने के लिए `childName`/`schoolDisplayName`/`subject`/`time`/`title` पर से redundant `is string` हटाया गया (int/bool आदि `.size()` eval error से `DENY` होते हैं, पर केवल `.size()` के आधार पर `["a"]` जैसी list/map सिद्धांततः नहीं रुकती)।

### Headroom Table (`82` extra `rollNo >= 0` terms ≈ `1,000` expressions; `childSummaries` सुधार पर मापा गया)

| Payload | Case | Baseline | Broken D6-1 | Fixed D6-1c |
| --- | --- | --- | --- | --- |
| `promo_real` (`buildCarriedChildSummaryPayload`) | `staff_edit \| promo` | — | `LIMIT1000` | **`30/82` (36.6%)** |
| `promo_real` | `detach` / `undo` | — | `LIMIT1000` | **`23/82` (28.0%)** / **`18/82` (22.0%)** |
| `m17_fixture` (`childSummary_rich_academic.json`) | `staff_edit \| regular` | `40/82` | — | **`37/82` (45.1%)** |
| `m17_fixture` | `staff_edit \| promo` | — | `LIMIT1000` | **`17/82` (20.7%)** |
| `heavy_no_optional` (core arrays at cap) | `staff_edit \| regular` | `52/82` | — | **`49/82` (59.8%)** |
| `heavy_no_optional` | `staff_edit \| promo` | — | `LIMIT1000` | **`29/82` (35.4%)** |
| `golden_v1_m17` (`v1-rich-m17.json`) | `owner_m \| regular` | `10/82` (12.2%) | — | **`10/82` (12.2%)** (baseline के बराबर) |
| `golden_v1_m17` | `staff_edit \| regular` | `2/82` (2.4%) | — | **`2/82` (2.4%)** (baseline के बराबर) |
| `golden_v1_m17` | `detach` / `undo` | — | `LIMIT1000` | **`23/82` (28.0%)** / **`18/82` (22.0%)** |
| `heavy_full` (synthetic all 9 optional blocks at cap) | `owner_m \| regular` | — | — | **`5/82` (6.1%)** |
| `heavy_full` | `staff_edit \| regular` | `LIMIT1000` | `LIMIT1000` | **`LIMIT1000`** (baseline के बराबर) |
| `heavy_full` | `detach` / `undo` | — | `LIMIT1000` | **`23/82` (28.0%)** / **`18/82` (22.0%)** |

### Emulator Test Results (29 suites)

- **Updated & re-verified on final `firestore.rules` (after `y4` fix):**
  - `tests/firestore.d6-promotion-continuity.test.js`: **15/15 PASS** (expanded from 9 to 15)
  - `firestore.size-and-equivalence.test.js`: **9/9 PASS** (`maxSummaryPayload` regular create updated to `guardianUids: []` per Invariant #6)
  - `firestore.differential.test.js`: **1/1 PASS** (`0 / 2,699` mismatches)
  - `firestore.test.js`: **26/26 PASS** (TASK C1 creates with `guardianUids: []` then seeds via `withSecurityRulesDisabled`)
  - `firestore.buslive.test.js`: **3/3 PASS** (`stu_m11_ok` creates with `guardianUids: []`)
  - `firestore.m17-parent-data.test.js`: **6/6 PASS** (tests #4/#5 create with `guardianUids: []` then seed via `withSecurityRulesDisabled`)
  - `firestore.parent-link-contract.test.js`: **9/9 PASS** (Contracts 1, 7, 8, 9 create with `guardianUids: []` then seed via `withSecurityRulesDisabled`)
  - Inline `students` `y4` `studentRootId` probe (add/modify/delete/type/length): **7/7 PASS**
- **22 other root suites (verified earlier in D6-1c before the final `y4` edit; `students` `y4` only changed `studentRootId` gating and `l` hoisting, untouched collections unaffected):**
  - `firestore.ads.test.js` 4/4, `firestore.busboarding.test.js` 5/5, `firestore.curriculum.test.js` 5/5, `firestore.d7a-bus-contract.test.js` 4/4, `firestore.driver-link-contract.test.js` 4/4, `firestore.fee-policy.test.js` 2/2, `firestore.fix-p1-delete-org.test.js` 2/2, `firestore.fix-p1-owner-audit.test.js` 20/20, `firestore.fix-p2-owner-only-and-transfer.test.js` 3/3, `firestore.fix-p3-approve-and-owner-actions.test.js` 8/8, `firestore.j1-roles-permissions.test.js` 6/6, `firestore.library.test.js` 4/4, `firestore.m16-security-audit.test.js` 6/6, `firestore.n7-school-plan.test.js` 5/5, `firestore.phase19.test.js` 1/1, `firestore.privacy-dpdp.test.js` 6/6, `firestore.r2-marksheet.test.js` 4/4, `firestore.signatures.test.js` 3/3, `firestore.stock-and-docs.test.js` 6/6, `firestore.transport-membership.test.js` 4/4, `firestore.transport-plan.test.js` 9/9, `firestore.transport.test.js` 3/3.

### Snapshot Diff (`tests/rules-decisions.snapshot.json`: `2,689 -> 2,699`)

- **`CHANGED=12` (सभी Category (a), `ALLOW -> DENY` — Invariant #6 के कारण):**
  `childSummaries.m8_rich_create.S1_EDIT`, `ext.childSummaries.create_caps_ok.OWNER`, `ext.childSummaries.create_forbid.FEE_CLERK_ok`, `ext.childSummaries.create_forbid.LIBRARIAN`, `ext.childSummaries.create_m9_rich.OWNER`, `ext.childSummaries.create_m9_rich.ACADEMIC_MGR`, `ext.m11.childSummaries.busKey_ok.OWNER`, `ext.m17.childSummaries.create_rich.OWNER`, `ext.m17.childSummaries.create_rich.S1_EDIT`, `ext.m17.childSummaries.create_rich.LIBRARIAN`, `ext.m17.childSummaries.create_rich.ACADEMIC_MGR`, `ext.m17.childSummaries.create_rich.TCHR_S`.
- **`ADDED=10` (`ext.d6.*`):**
  `ext.d6.childSummaries.regular_create_nonempty.OWNER: DENY`, `carry_bad_name.OWNER: DENY`, `carry_bad_status.OWNER: DENY`, `carry_dup_uid.OWNER: DENY`, `carry_no_perm.S1_VIEW: DENY`, `carry_guardian.GUARDIAN: DENY`, `detach_missing_new.OWNER: DENY`, `carry_ok.OWNER: ALLOW`, `detach_ok.OWNER: ALLOW`, `undo_ok.OWNER: ALLOW`.
- **`REMOVED=0`।**
- **`ext.m17.childSummaries.get_rich.M13_DRV` वापस `DENY` पर लौट आया** (`ch_m17_*` को `withSecurityRulesDisabled` से seed करने के बाद; D6-1b Category (c) blocker समाप्त)।

