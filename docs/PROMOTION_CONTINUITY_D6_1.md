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

## 2. Rules Budget & Static Verification Metrics

- `firestore.rules` size: **`134,399 B`** (was `130,133 B`; well under `256,000 B`)
- `totalFunctions`: **`357`** (was `355`; `< 360`)
- `databaseScope`: **`88`** (unchanged)
- `organisations/{O}`: **`99 / 100`** (unchanged)
- `childSummaries/{I}`: **`12`** (was `10`; `+2`: `P0`, `P1`)
- `strippedAst`: **`206,487 B`** (was `199,229 B`; `8,513 B` under `215,000 B` guard, `49,513 B` under `256,000 B` Firebase limit; `errors=0`)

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

## 7. सत्यापन (D6-1b — असली Firestore Emulator v1.22.0)

> **स्थिति: BLOCKED — Deploy न करें।** `firestore.rules` और `tests/rules-decisions.snapshot.json` इस task में **नहीं बदले गए**।

- **Test env:** `/tmp/d6-verify` में अस्थायी `@firebase/rules-unit-testing` + `firebase` install कर `cloud-firestore-emulator-v1.22.0.jar` पर चलाया गया (repo साफ़ रखा गया)। `.git` न होने से branch `d6-1b-rules-verify` नहीं बनी।
- **Static checks (PASS):** `source=134,399 B`, `totalFunctions=357`, `databaseScope=88`, `organisations/{O}=99/100`, `childSummaries/{I}=12`, `strippedAst=206,487 B` (`guard=215,000 B`, `errors=0`)।
- **अप्रत्याशित Blocking Bug (Category c):** `match /childSummaries/{I}` में `L1971` (`allow create, update`) और `L1973` (`allow update`) Firestore की **1,000-expression सीमा** पार कर गए (`Unable to evaluate the expression as the maximum of 1000 expressions to evaluate has been reached`)।
  - `tests/firestore.d6-promotion-continuity.test.js`: **7 pass, 2 fail** (`P0 ALLOWS valid carry and P1 ALLOWS detach...`, `P1 ALLOWS undo restore...` दोनों `L1971`/`L1973` 1,000-expression error से fail)।
  - अतिरिक्त जांच (`/tmp/d6_extra_verify.test.js`): duplicate uid, guardian carry, guardian detach और बिना undo repopulate deny पास हुए; **atomic batch carry+detach fail** हुआ (1,000-expression error)।
  - **P0 कमज़ोरी प्रमाणित (Step 6):** `P0` ने `childName: 12345` (int), `schoolDisplayName` (500 chars), अमान्य `fees`, 20 `results`, 25 `notices`, 80 `diary` items, `status: "BOGUS_STATUS"` और `readOnlyUntilMs: -1` को **ALLOW** कर दिया।
  - `firestore.parent-link-contract.test.js`: **5 pass, 4 fail** (Contracts 1, 7, 8, 9 — 1,000-expression error)।
  - `firestore.m17-parent-data.test.js`: **4 pass, 2 fail** (tests #4 व #5 — 1,000-expression ceiling)।
  - `firestore.m16-security-audit.test.js`: **6/6 pass**। `firestore.d7a-bus-contract.test.js`: **4/4 pass**।
- **Differential (`firestore.differential.test.js`, snapshot बिना बदले):** **22 / 2,689** mismatches:
  - **Category (a) — 21 probes** (`x8` create पर `guardianUids.size()==0` की सख्ती और उनके downstream docs न बनने से `ALLOW -> DENY`): 12 create (`childSummaries.m8_rich_create.S1_EDIT`, `ext.childSummaries.create_caps_ok.OWNER`, `ext.childSummaries.create_forbid.{FEE_CLERK_ok,LIBRARIAN}`, `ext.childSummaries.create_m9_rich.{ACADEMIC_MGR,OWNER}`, `ext.m11.childSummaries.busKey_ok.OWNER`, `ext.m17.childSummaries.create_rich.{ACADEMIC_MGR,LIBRARIAN,OWNER,S1_EDIT,TCHR_S}`) + 9 dependent get/update (`childSummaries.m8_rich_get.GUARDIAN`, `ext.childSummaries.get_m9_rich.GUARDIAN`, `ext.childSummaries.update_m9_rich.LIBRARIAN`, `ext.m17.childSummaries.get_rich.GUARDIAN`, `ext.m17.childSummaries.update_rich.{ACADEMIC_MGR,LIBRARIAN,OWNER,S1_EDIT,TCHR_S}`)।
  - **Category (c) — 1 probe (`DENY -> ALLOW`):** `ext.m17.childSummaries.get_rich.M13_DRV` (`ch_m17_OWNER` न बनने से `allow get` में `F() ? e4(O)` लागू हुआ और driver को गैर-मौजूद doc पर `ALLOW` मिला)।
- **Snapshot:** Category (c) मिलने के कारण `ext.d6.*` नहीं जोड़े गए और `tests/rules-decisions.snapshot.json` **regenerate नहीं किया गया**।

