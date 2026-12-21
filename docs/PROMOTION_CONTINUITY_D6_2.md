# Session Promotion Continuity — D6-2 Implementation Notes

This document records **TASK D6-2** (Auxiliary student data carry-forward after promotion + Owner-only post-promotion parent-link repair tool) in `School-Report-Card-` (Main).

> **Note:** `firestore.rules` and `tests/rules-decisions.snapshot.json` were **NOT** modified. Parent and Transport repositories were **NOT** modified.

---

## 1. Per-Collection Matrix & Exact `firestore.rules` Verification

| Collection | Strategy | Exact Rules Constraint | Writer Permission | Delete Permission | Extra Metadata Allowed? |
|---|---|---|---|---|---|
| `studentInfo/{newDocId}` | Copy to new doc (if missing) | `firestore.rules` L2283–2304 (`G3`): exact `6 + optional(5 maps)` | `students:edit \| studentRegister:edit \| OWNER` | `OWNER` only (`c4`) | **No** (strict `hasOnly`) |
| `studentDocuments/{newDocId}` | Copy to new doc (if missing) | `firestore.rules` L2346–2351 (`w7`): `b4(a, 7, 'updatedByName')` | `students:edit \| studentRegister:edit \| OWNER` | `OWNER` only (`c4`) | **No** top-level metadata |
| `consentRecords/{newDocId}` | Copy / **sticky `WITHDRAWN` merge** | `firestore.rules` L2385–2392 (`w7`): `b4(a, 7, 'updatedByName')`, `b1(a.entries, 60)` | `students:edit \| studentRegister:edit \| settings:edit \| OWNER` | `OWNER` only (`c4`) | Top-level: **No**. Inside `ConsentEntry`: **Yes** (`carriedFromSession`, `carriedFromStudentId`). |
| `studentAuthorizedPickups/{pkp_cf_<sha256_20>}` | Copy **`active == true` only** with deterministic ID | `firestore.rules` L1651–1664 (`E4`): `15 + optional(active, closedDateIso, closedReason)` | **`studentRegister:edit \| OWNER` ONLY** | `studentRegister:edit \| OWNER` | **No** |
| `studentFeeOverrides/{fovr_<sch>_<toSes>_<newDocId>}` | Carry **only `concessionTypeId` & `installmentPlanId`** (checkbox default `true`) | `firestore.rules` L1118–1120, L1131, L1161: `11 + optional(5)` | `fees:edit \| sessionPromotion:edit \| stock:edit \| OWNER` | `fees:edit \| sessionPromotion:edit \| OWNER` | **No** (never copies `cellOverrides` or `stockDueCharges`) |
| `libraryLoans` | **NEVER duplicated** — read-side lineage (`StudentLineageHelper`) | `firestore.rules` L2481–2504 (`H2`/`H4`): 1:1 `activeLoanByAccession` invariant | N/A | N/A | N/A |
| `childSummaries` (Repair Tool) | Atomic 1-pair `WriteBatch`: new `P0` + old detach `P1` | `firestore.rules` L1837–1974 (D6-1c final) | Owner repair tool (`OrgAccessEvaluator.isOwner`) | N/A | Uses exact D6-1c fields (`studentRootId`, `promotedFromChildKey`, `promotedToChildKey`) |

### Decision Handling
- `PROMOTED`, `PROMOTED_BY_GRACE`, `DETAINED`: **Carry** auxiliary data.
- `LEFT`, `PASSED_OUT`, `NEEDS_REVIEW`: **Do NOT carry** auxiliary data.

### rules की जरूरत (Rules Changes Required)
**Zero (`0`) rules edits are required** for D6-2.
- Current `firestore.rules` remains untouched at: `134,207 B`, `357/360`, `org 99/100`, `db 88`, `strippedAst 205,908 B`.
- Non-Owner staff lacking permission on a specific collection (for example, a member with only `sessionPromotion:edit`) skip that collection cleanly with zero Firestore calls and a clear reason shown in Step 4 preview.
- Top-level `sessionTransitions` schema (`U(a, 31)`) is untouched. `copyOptions` adds `copyConcessionsAndInstallments` (`7 -> 8 <= 12`).

---

## 2. Feature Flags (All Default `false`)

Defined in `PromotionContinuityFlags.kt`:
1. `promotion_continuity_v2_enabled` (default `false`) — master switch.
2. `promotion_carry_parent_links_enabled` (default `false`, requires `v2 = true`) — enables D6-1c parent-link carry/detach and Owner repair card visibility.
3. `promotion_carry_aux_enabled` (default `false`, requires `v2 = true`) — enables D6-2 auxiliary carry-forward, Step 4 preview card, undo aux cleanup, and read-side library lineage lookups.

When flags are `false`: zero extra Firestore reads or writes happen.

---

## 3. Rollout Order

1. **Pre-req:** D6-1c `firestore.rules` already deployed (do not alter rules).
2. Enable `promotion_continuity_v2_enabled = true` and `promotion_carry_parent_links_enabled = true` in Remote Config.
3. **Repair tool (legacy promoted students):** Owner opens Settings → *"promotion के बाद parent-link मरम्मत"*:
   - Run **Dry-Run** first and inspect `stuckParents`, `ambiguous`, `noEvidence`, and `truncatedGuardianPairs`.
   - Resolve any ambiguous / no-evidence students manually (tool never guesses by name or roll).
   - Apply on a small first batch (test with 5 pairs before larger runs; hard cap is 200 pairs/run).
   - Keep **Undo last run** available immediately after apply until verified on Parent app.
4. Enable `promotion_carry_aux_enabled = true` on a small pilot class first:
   - Verify Step 4 preview counts, permission skip reasons, and `concessions/installment` checkbox.
   - Verify `WITHDRAWN` consent entries remain `WITHDRAWN` with original `consentDateIso`.
   - Verify old unreturned library books & pending fines appear via lineage (zero duplicate `libraryLoans`).

---

## 4. Rollback

- **Immediate kill-switch:** Set `promotion_carry_aux_enabled = false` (or `promotion_continuity_v2_enabled = false`) in Firebase Remote Config.
- **Session Undo:** Uses deterministic `pkp_cf_<sha256_20>` pickup IDs so manually created pickups are never deleted; preserves `studentFeeOverrides` containing dues/cell overrides/stock charges (clears only `concessionTypeId`/`installmentPlanId`). Non-Owner rollback skips Owner-only deletes (`studentInfo`, `studentDocuments`, `consentRecords`) cleanly.
- **Repair Undo:** Reverses the last run in reverse order, 1 atomic `WriteBatch` per pair (restoring old `guardianUids` and `promotedToChildKey` first, then restoring/clearing new `guardianUids`).

---

## 5. DPDP / Legal Note — वकील/CA से पुष्टि आवश्यक

> **वकील/CA से पुष्टि (Counsel / CA Review Recommended):**
> `consentRecords` carry-forward preserves the original `consentDateIso`, keeps `WITHDRAWN` consent strictly sticky across promotions, and records `carriedFromSession` / `carriedFromStudentId` inside each carried `ConsentEntry`. Whether annual re-affirmation of parental consent is required under DPDP Rules for minor students advancing classes, and the retention window for prior-session records (`studentInfo`, `studentDocuments`, `studentAuthorizedPickups`), must be confirmed by qualified legal counsel / CA.

---

## 6. Open Questions & Deferred to D6-3

- **Open:** Should `PromotionAuxPreviewSection` show exact per-student drill-down for skipped permission rows in a future release?
- **Open:** Should `studentFeeOverrides` concession carry-forward also handle custom school-specific concession validity dates (expiry session)?
- **Deferred to D6-3:**
  - Parent QR slip regeneration / rotation after promotion.
  - Transport `BusViewer` stale-session cleanup across legacy promoted rosters.
  - Persistent audit storage for Owner repair undo entries (currently held in screen session memory for immediate undo after a run).
