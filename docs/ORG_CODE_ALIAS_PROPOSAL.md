# ORG-CODE-2 Proposal: Alias 8-Character Code for Existing Legacy Organisations

> **Status:** Proposal ONLY (no code, no `firestore.rules` edits in `ORG-CODE-1`).
> **Sequencing:** Do NOT start `ORG-CODE-2` until **after** `D6-1c` `firestore.rules` are deployed and Parent-link continuity is verified end-to-end.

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
1. Add optional field on `organisations/{O}`: `aliasCode: string` (lowercase 8-char matching `n2` and new-style regex, immutable once set OR replaceable only by Owner).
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

| Metric | Current | Limit | Headroom |
|---|---:|---:|---:|
| Total functions | `357` | `360` (soft target) | `3` |
| Database-scope functions | `88` | `100` | `12` |
| Largest scope (`organisations/{O}`) | `99` | `100` | **`1`** |
| Compiled `strippedAst` | `205,908 B` | `230,000 B` guard / `256,000 B` Firebase hard (`215,000 B` conservative ORG-CODE target) | `9,092 B` vs 215 KB / `24,092 B` vs guard / `50,092 B` vs Firebase |
| Source size | `134,207 B` | — | — |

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
