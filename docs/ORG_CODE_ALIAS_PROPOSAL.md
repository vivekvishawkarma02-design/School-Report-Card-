# ORG-CODE-2 Proposal: Alias 8-Character Code for Existing Legacy Organisations

> **Status:** `ORG-CODE-2` implemented on branch `org-code-2`, **not deployed** (Remote Config flag `org_alias_code_enabled` defaults to `false`).
> **Sequencing:** Merge to `main` and deploy ONLY after real Firestore emulator verification passes and `D6-1c` `firestore.rules` / Parent-link continuity are verified end-to-end.

## 1. Goal

Allow an **existing** organisation with a long legacy code (for example `samplelegacyschool001orgcode`, 28 characters) to optionally receive **one** short system-generated 8-character alias code (`orgCodes/{aliasCode}` → same `orgId`) so staff can type or share a short code **without** breaking:
- The primary `organisations/{O}.code` field (immutable via `c2('code')` at `firestore.rules:385`),
- Existing `orgCodes/{primaryCode}`,
- Any Parent/Transport references or bookmarks using the legacy code.

## 2. Current `firestore.rules` Constraints

Currently (`firestore.rules:170–187`):

```
match /orgCodes/{I} {
  function A2(a) {
    return U(a, 4) &&
      z(a.orgId) && d9(a, 'name', 2, 120, 'ownerUid', 1, 128) && a2(a);
  }

  allow get: if a9() && n2(I);
  allow list: if false;
  allow create, update: if a9() && n2(I) && A2(A()) && (
    F()
      ? (G(A().ownerUid) && existsAfter(d3(A().orgId)) &&
          f3(d3(A().orgId)).ownerUid == p() &&
          f3(d3(A().orgId)).code == I)
      : (G(E().ownerUid) && c2('orgId') && c3() && c8(['name', 'ownerUid']) &&
          (c2('ownerUid') || (existsAfter(d3(E().orgId)) && f3(d3(E().orgId)).ownerUid == A().ownerUid)))
  );
  allow delete: if a9() && n2(I) && G(E().ownerUid);
}
```

Key constraints verified in `firestore.rules`:
1. **`orgCodes` create** demands `f3(d3(A().orgId)).code == I` (line 182), preventing any second `orgCodes` document from pointing to the same `orgId`.
2. **`organisations/{O}` update (`F4`, lines 377–396)** keeps `code` immutable (`c2('code')`, line 385) and only syncs `ownerUid` to the **single** `orgCodes/$(c.code)` document (lines 379, 394).
3. **`OrgMembersAndRolesRepository.transferOwnership` (`L766, L794`)** only updates `orgCodes/${org.code}.ownerUid`.
4. **`OrgLifecycleAndTeardownRepository.deleteOrganisation` (`L33, L46–64`)** only deletes `orgCodes/${org.code}`.

## 3. Proposed Data Model & Rules Design (ORG-CODE-2)

### Data Model
1. Add optional field on `organisations/{O}`: `aliasCode: string` (lowercase 8-char matching `^[a-hj-np-z]([0-9]|[a-hj-np-z])[0-9]{6}$`, `!= code`). **Immutability decision (ORG-CODE-2):** **Set once** by the Owner only (`R(c, 'aliasCode') && ('aliasCode' in b) && c.code.size() > 8`); cannot be changed or removed afterwards so printed Parent/Transport slips remain permanently valid, keyspace hoarding is prevented, and orphaned `orgCodes/{oldAlias}` documents are avoided.
2. Create `orgCodes/{aliasCode}` with the **exact same 4 fields** (`orgId`, `name`, `ownerUid`, `createdAt`) — keeping `A2(a)` unchanged and maintaining full read compatibility with Parent/Transport apps that already perform `orgCodes/{code}.get()`.

### Required `firestore.rules` Changes
1. **`match /orgCodes/{I}` `allow create`:** Permit `I` to match **either** `org.code == I` (primary create, unchanged) **or** `('aliasCode' in org && org.aliasCode == I)` (alias create by existing Owner only, requiring `exists(d3(A().orgId)) && get(d3(A().orgId)).data.ownerUid == p()` and `f3(d3(A().orgId)).aliasCode == I`).
2. **`match /organisations/{O}` `F4` update:**
   - Add an Owner-only branch allowing `aliasCode` to be set (once, from absent to valid 8-char code) while verifying `existsAfter(/orgCodes/$(b.aliasCode))`.
   - On ownership transfer (`e != f`), require **also** updating `orgCodes/$(c.aliasCode).ownerUid == e` whenever `'aliasCode' in c && c.aliasCode != ''`.
3. Keep `allow list: if false` on `orgCodes/{I}` so codes remain non-enumerable.
4. No new collections and **zero** new helper functions required if written inline inside `match /orgCodes/{I}` and `F4`.

## 4. Measured Rules Budget (Verified Against Current `firestore.rules`)

Measured with `scripts/check-firestore-rules-functions.mjs` and `scripts/check-firestore-rules-size.mjs`:

| Metric | Current (`ORG-CODE-2`) | Limit | Headroom |
|---|---:|---:|---:|
| Total functions | `357` (unchanged) | `360` (soft target) | `3` |
| Database-scope functions | `88` (unchanged) | `100` | `12` |
| Largest scope (`organisations/{O}`) | `99` (unchanged) | `100` | **`1`** |
| Compiled `strippedAst` | `208,010 B` (`+2,102 B` from `205,908 B`) | `230,000 B` CI guard / `256,000 B` Firebase hard (`215,000 B` conservative ORG-CODE target) | `6,990 B` vs 215 KB / `21,990 B` vs guard / `47,990 B` vs Firebase |
| Compiled `fullAst` | `678,225 B` | — | — |
| Source size | `135,487 B` (`+1,280 B` from `134,207 B`) | — | — |

Because `organisations/{O}` is at **99 / 100** functions, `ORG-CODE-2` **must NOT** add any new helper function inside `organisations/{O}` — it must express alias checks inline inside `F4` and `orgCodes/{I}` (and stay within the `~215,000 B` conservative AST ceiling).

## 5. Impacted Rules Probes & Emulator Verification

When implementing `ORG-CODE-2`, update/add emulator tests covering:
- Existing `orgCodes` create rejects arbitrary second doc without `aliasCode` set on `organisations/{O}`.
- Existing `orgCodes` create allows `aliasCode` by current Owner atomically with `organisations/{O}.aliasCode` update.
- Non-owner (ADMIN/TEACHER/outsider) denied creating or deleting an alias code.
- Ownership transfer denied if `orgCodes/{aliasCode}.ownerUid` is not updated alongside `orgCodes/{code}.ownerUid`.
- Legacy primary code lookup continues returning the same `orgId`.
- Regenerate `tests/rules-decisions.snapshot.json` only after real Firestore emulator runs pass.

## 6. Risks & Mitigations

| Risk | Mitigation |
|---|---|
| **Unbounded alias hoarding** (one org reserving many 8-char codes) | Cap at **1** `aliasCode` field per organisation (`aliasCode` set once; cannot allocate a list). |
| **Stale `ownerUid` on ownership transfer** (former owner could delete alias code) | Enforce updating `orgCodes/{aliasCode}.ownerUid` in the same atomic transfer transaction & `F4` rule. |
| **Orphaned alias code on org teardown** | Update `OrgLifecycleAndTeardownRepository.deleteOrganisation` to delete `orgCodes/${org.aliasCode}` in step 1's batch when present. |
| **1,000-expression limit on `orgCodes`/`organisations`** | Verify in real Firestore emulator after `D6-1c` lands; avoid extra `get()` calls by checking `d3(orgId)` once with a local `let`. |
| **Confusion about which code to share** | Show `displayCode(aliasCode)` as the recommended short share code while keeping the legacy code visible under an expandable "Legacy code" note. |

## 7. Rollback Plan

1. **Client rollback:** Hide the "Generate short alias code" button behind a feature flag (`false`); existing primary codes and already-created alias codes continue working for lookup/join because `orgCodes/{aliasCode}` has the exact standard 4-field schema.
2. **Rules rollback:** Revert the `orgCodes` and `F4` alias branches via `scripts/release-firestore-rules.mjs` (or previous deployed ruleset). Existing `orgCodes/{aliasCode}` documents remain readable (`allow get`) and deletable by Owner (`allow delete` checks `G(E().ownerUid)`).
3. **Cleanup (if abandoned):** Owner deletes `orgCodes/{aliasCode}` via existing `delete` rule and clears `aliasCode`.

## 8. rules slot बजट (M-REL-1 विश्लेषण — कोई बदलाव नहीं किया गया)

`firestore.rules` अभी `organisations/{O}` scope में **`99 / 100`** functions पर है (केवल **1** स्लॉट शेष)। नीचे **केवल 2 call sites** वाले छोटे helpers की सत्यापित सूची है जिन्हें **बिना किसी अर्थ-परिवर्तन (zero semantic change)** के inline/merge करके आसानी से **3 से 8 स्लॉट** मुक्त किए जा सकते हैं — ताकि `ORG-CODE-2` या किसी अगले सुरक्षा नियम के लिए साफ़ जगह बने।

> **महत्त्वपूर्ण:** यह केवल विश्लेषण है। M-REL-1 में `firestore.rules` का एक भी अक्षर नहीं बदला गया है। कोई भी merge करने से पहले असली Firestore emulator पर differential tests व `tests/rules-decisions.snapshot.json` जाँचें।

### प्राथमिकता वाले सुरक्षित उम्मीदवारों की सूची (प्रत्येक = 1 स्लॉट मुक्त)

| Function | लाइन | कॉल संख्या | कॉल स्थान (`firestore.rules`) | प्रस्तावित क्रिया (अर्थ अपरिवर्तित) | अनुमानित Expression प्रभाव |
|---|---:|---:|---|---|---|
| `ym(a)` | `197` | `2` | `1124` (`salaryMonthLocks`), `1515` (`salaryMonthlyRecords`) | दोनों जगह `a.yearMonth is string && a.yearMonth.matches('^\\d{4}-\\d{2}$')` inline करें। | **+0** (2-node leaf, hot path नहीं) |
| `s2(a)` | `199` | `2` | `1402`, `1443` (`cashBookEntries`) | दोनों जगह `!('sourceModule' in a) || a.sourceModule in ['', 'TRANSPORT']` inline करें। | **+0** (2-node leaf, hot path नहीं) |
| `s5(a)` | `200` | `2` | `1258`, `1278` (`studentAttendance` `allow list`) | दोनों जगह `r(a, 'attendance') || (d5(a, J()) && o5(a, E()))` inline करें। | **+0** (अलग `allow list` rules; `childSummaries`/`students` से बाहर) |
| `t0(a)` | `206` | `2` | `1432`, `1446` (`cashBookEntries` `allow get, list`) | दोनों जगह `r(a, 'cashBook') || (r(a, 'transport') && E().sourceModule == 'TRANSPORT')` inline करें। | **+0** (अलग `allow get, list` rules) |
| `q5(a)` | `252` | `2` | `205` (`s8`), `985` (`tm0`) | या `s8` व `tm0` में `let b = K(a); d7(a, b) && b.role == 'TEACHER'` inline करें। | **+0** (`s8` और `tm0` hot path नहीं हैं) |
| `s8(a, b)` | `205` | `2` | `2475`, `2500` (`allow get`) | दोनों जगह body inline करें। (यदि `q5` भी हटाया जाए तो दोनों मिलाकर `2` स्लॉट।) | **+0** (केवल `allow get` के 2 स्थान) |
| `O4(a, b)` | `470` | `2` | `2126`, `2185` (`busSummaries`/`busViewers` `allow get`) | दोनों जगह `exists(f0(a, 'busViewers', b)) && p() in a7(f0(a, 'busViewers', b)).guardianUids` या छोटा `let` inline करें। | **लगभग +0 से +2** (दोनों `allow get` पर `let` से बचा जा सकता है) |
| `I6()` | `435` | `2` | `1989` (`parentLinkCodes`), `2069` (`busLinkCodes`) | दोनों जगह `c8(['revoked', 'usesLeft']) && d0(A().revoked) && c6(A().usesLeft)` inline करें। | **+0** (केवल 3 सरल जाँचें, दोनों update paths छोटे हैं) |

### संस्तुत न्यूनतम योजना (3 से 4 स्लॉट मुक्त करने के लिए)

- **स्टेप 1 (सबसे सुरक्षित, शून्य जोखिम):** `ym`, `s2`, `s5`, `t0` inline करें → **`99 → 95` (`4` स्लॉट मुक्त)**।
  - इनमें से **कोई भी** `childSummaries/{I}` या `schools/{S}/students/{I}` (`y4`) के hot 1,000-expression path में नहीं है।
  - अनुमानित `strippedAst` परिवर्तन: **लगभग `0 B` से `+150 B` के बीच** (4 function declarations हटने से बल्कि थोड़ा घट भी सकता है)।
- **अतिरिक्त विकल्प (यदि और जगह चाहिए):** `q5`, `s8`, `I6`, `O4` को भी inline किया जा सकता है → **`95 → 91` (कुल `8` स्लॉट मुक्त)**।
- **क्या न छुएँ:** `r`, `q`, `a0`, `K`, `L`, `Q`, `W`, `V`, `J`, `d7`, `F3`, `F4`, `P0`, `P1`, `x8`, `y4` को मत छुएँ क्योंकि इनके call counts उच्च हैं या ये 1,000-expression सीमा के पास हैं।

