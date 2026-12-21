# D4-B Money Rules & Schema Proposal (`firestore.rules`)

> **DESIGN ONLY — DO NOT EDIT `firestore.rules` IN D4-A.**
> This proposal belongs strictly to **TASK D4-B**, to be implemented and emulator-verified **after D6-1b/D6-1c** rules verification is merged.

## 1. Current `firestore.rules` Budget Snapshot (Verified on Disk)

| Metric | Current Value | Guard / Limit | Remaining Headroom |
|---|---:|---:|---:|
| `firestore.rules` file size on disk | `134,207 B` (2,572 lines) | — | — |
| `/organisations/{O}` scope functions | `99` | `100` (CI scope guard) | **`1` function slot** |
| Total functions (reported baseline) | `357` (`355` in D7a doc) | `360` soft budget | **`3` slots** |
| Stripped compiled AST (D6-1c note) | `206,487 B` (`199,229 B` in D7a doc) | `215,000 B` soft / `256,000 B` hard | **`8,513 B` soft / `49,513 B` hard** |

> **Critical Budget Rule for D4-B:** Because `/organisations/{O}` is at `99/100` functions, **all** new validation helpers must be declared **inside the local `match /{col}/{I}` block** (never in `/organisations/{O}` or `/databases/{database}/documents`). Before adding any new rule, re-run `scripts/check-firestore-rules-functions.mjs` and `scripts/check-firestore-rules-size.mjs` against the post-D6-1c `firestore.rules`.

---

## 2. Proposal Items & Exact Rule Locations

### 2.1 RC-1: Monthly Summary Salary Voucher (Bridge Salary ↔ Cash Book)
- **Problem:** Non-salary staff viewing Cash Book cannot reconcile monthly payroll outflows against `salaryMonthlyRecords` (which are gated by `salary:view`), and individual salary payouts are not auto-posted as Cash Book vouchers.
- **Current rules:**
  - `match /cashBookEntries/{I}` (`firestore.rules:1379–1435`), validator `C7` (`L1396–1403`), `entryType in ['EXPENSE', 'OTHER_INCOME']` (`L1399`).
  - `match /salaryMonthlyRecords/{I}` (`firestore.rules:1503–1533`), validator `D6` (`L1508–1522`).
- **Proposed change (D4-B):**
  - Allow optional `sourceModule == 'SALARY'` on a monthly aggregated `EXPENSE` doc in `cashBookEntries` (idempotent doc ID `cbsal_{schoolId}_{yearMonth}`) with zero individual employee names/IDs/PII in `note`.
  - Gate creation/update with existing `Z(O, 'salary', V())` inside `H5`/`E7` (0 new functions in `org` scope).
- **Function / AST impact:** `0` org functions, `0–1` local helper in `cashBookEntries`, `~+450 B` stripped AST.
- **Impacted probes:** `cashBookEntries` create/update allow/deny matrix (especially Clerk with `cashBook` only vs `salary` editor vs Owner).
- **Risk & rollback:** Medium (double-counting if manual salary expense entries also exist). Rollback: ignore `sourceModule == 'SALARY'` in client or remove the `SALARY` branch in `H5`/`E7`.

### 2.2 RC-2 / RC-3 / RC-4: Contra Entries, Monthly Closing Snapshots & Stock/Library Auto-Posting
- **Problem:**
  - **RC-2 (Contra):** No way to record `CASH_TO_BANK` / `BANK_TO_CASH` transfers without distorting Income/Expense totals.
  - **RC-3 (Monthly snapshots):** Opening balance scans historical records instead of anchored monthly closing docs.
  - **RC-4 (Stock-In purchase & staff library fine):** `stockTransactions` (`firestore.rules:1048, 1077, 1139, 1155`) and `libraryLoans` (`firestore.rules:2481–2504`, `H2`/`H4`) do not post linked Cash Book entries atomically.
- **Current rules:**
  - `cashBookEntries` (`L1399`): `entryType in ['EXPENSE', 'OTHER_INCOME']`.
  - `cashBookDayClosings` (`L1052, L1117, L1128, L1139, L1155`).
  - `stockTransactions` (`L1048, L1077, L1139, L1155`).
  - `libraryLoans` (`L2481–2504`).
- **Proposed change (D4-B):**
  - **RC-2:** Extend `C7` (`L1399`) to `entryType in ['EXPENSE', 'OTHER_INCOME', 'CONTRA']` and add optional `contraDirection in ['CASH_TO_BANK', 'BANK_TO_CASH']` (reusing `n3`/existing size budget formula).
  - **RC-3:** Add new `match /cashBookMonthClosings/{I}` subcollection under `/organisations/{O}` (keep validator local, `0` org functions). Restrict create/update to `Q(O)` (Owner) or `Z(O, 'cashBook', V())`, delete Owner-only.
  - **RC-4:** Permit `sourceModule in ['STOCK_PURCHASE', 'LIBRARY_FINE']` in `cashBookEntries` gated by `stock:edit` / `fees:edit` respectively (inside local `H5`), linking `targetDocId` so client batches write both records atomically.
- **Function / AST impact:** `0` org functions, `+1` local validator in `cashBookMonthClosings`, `~+1,800 B` stripped AST.
- **Impacted probes:** `cashBookEntries` `entryType` negative probes (must flip `CONTRA` to allow only with valid `contraDirection`), `stockTransactions` / `libraryLoans` cross-module probes.
- **Risk & rollback:** Medium-High (affects `cashBookEntries` size count check at `L1397`). Rollback: revert `C7` / `H5` / remove `cashBookMonthClosings` match block.

### 2.3 RC-7: Closed-Day Server Lock + Owner Override with Reason
- **Problem:** Currently `cashBookDayClosings` (`L1128`) is advisory only; anyone with `cashBook:edit` or `fees:edit` can still create, edit, or cancel entries/receipts dated on a closed day after `closedAtMs`.
- **Current rules:**
  - `match /cashBookEntries/{I}` (`L1433`): no `exists(cashBookDayClosings)` check.
  - `match /feeReceipts/{I}` (`L1352`): no `exists(cashBookDayClosings)` check.
  - `cashBookDayClosings` (`L1128`): doc ID `cbcls_{schoolId}_{dateIso}`.
- **Proposed change (D4-B):**
  - Add 1 local helper inside `cashBookEntries` and reuse inline `exists(f0(O, 'cashBookDayClosings', 'cbcls_' + schoolId + '_' + dateIso))` in `feeReceipts` (watch the 10-read budget — currently max `<= 5` reads, so `+1` read stays safely at `<= 6/10`).
  - Block non-Owner writes on closed dates; allow Owner (`Q(O)`) override **only** when non-empty `closedDayOverrideReason` is supplied (`1..300` chars).
- **Function / AST impact:** `0` org functions, `+1–2` local checks, `~+950 B` stripped AST, `+1` distinct doc read on `feeReceipts` and `cashBookEntries` writes.
- **Impacted probes:** Closed-day create/edit/cancel probes for Clerk (expected DENY) and Owner with/without reason (ALLOW/DENY).
- **Risk & rollback:** High operational impact if a school closes today by mistake and offline staff queue receipts later. Recommend starting with **warning-only (shipped in D4-A)** and enabling server lock behind a school setting (`enforceDayCloseLock`, default `false`).

### 2.4 Cheque Clearance / Bounce & Split Payment Mode on `feeReceipts`
- **Problem:** `feeReceipts` (`L1329–1354`) only accepts a single `paymentMode` (`CASH | UPI | CHEQUE | OTHER`) and has no cheque status lifecycle (`PENDING | CLEARED | BOUNCED`) or split-payment legs (e.g. ₹1,000 Cash + ₹500 UPI).
- **Current rules:**
  - `match /feeReceipts/{I}` validator `C0` (`L1330–1341`): `b4(a, 40, 'policySnapshot')` (`L1331`), `n3(a.paymentMode)` (`L1340`).
- **Proposed change (D4-B):**
  - Keep `paymentMode` for single-mode backward compatibility; add optional `paymentLegs` list (`<= 4` maps of `{mode, amount, refNo}`, sum of `leg.amount == amountPaid`).
  - Add optional `chequeStatus in ['PENDING', 'CLEARED', 'BOUNCED']`, `chequeNumber`, `chequeDateIso`, `chequeClearedAtMs`, `bounceReason`. Allow transition updates in `C0`/`update` branch (`L1352`) only by `Z(O, 'fees', J())` with immutable financial totals.
  - **CEL Expression Warning:** `feeReceipts` already has a large validator (`C0`, `L1330–1341`). Avoid deep list comprehensions inside `rules` (enforce `sum(paymentLegs) == amountPaid` only if unrolled over `<= 4` indices, and benchmark on the real Firestore emulator for the 1,000-expression cap!).
- **Function / AST impact:** `0` org functions, `+1` local helper inside `feeReceipts`, `~+1,400 B` stripped AST.
- **Impacted probes:** Existing `feeReceipts` `b4(a, 40, 'policySnapshot')` key-count probes and update allowlist probes.
- **Risk & rollback:** Medium (legacy Parent app & Transport app read `feeReceipts` indirect summaries; additive optional fields preserve full backward compatibility).

---

## 3. Recommended Rollout Order (D4-B)
1. Wait for **D6-1b / D6-1c** rules verification & snapshot baseline to merge cleanly.
2. Verify remaining AST headroom (`~8.5 KB` soft budget — prune/inline cold helpers first if combined delta exceeds budget).
3. Ship **RC-7 (behind `enforceDayCloseLock` flag, default off)** + **RC-2 (Contra)** first — lowest cross-module blast radius.
4. Ship **RC-1 (Summary salary voucher)** + **RC-3 (Month closings)** + **RC-4 (Stock/Library auto-post)**.
5. Ship **Cheque lifecycle + split `paymentLegs`** last, with full emulator 1,000-expression tests.
