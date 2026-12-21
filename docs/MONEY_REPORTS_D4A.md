# D4-A Money Reports & Reconciliation

## Phase 0 Status Note (Existing vs New)

| Capability | Status Before D4-A | Source Engine / File | D4-A Action |
|---|---|---|---|
| Day Collection Register (mode totals, active vs cancelled) | **Already existed** | `FeeReportsAndQueueEngine.buildDayCollectionRegister` (`FeeReportsAndDuesEngine.kt:23–59`) | Kept as-is; enhanced with Handover report card below |
| Dues List Report + CSV + A4 PDF | **Already existed** | `FeeReportsAndQueueEngine.buildDuesList` (`FeeReportsAndDuesEngine.kt:61–183`) | Kept as-is; added 4-up A4 Demand Slip PDF |
| Cash Book Day/Month summary + PDF/CSV | **Already existed** | `CashBookEngine.computeDaySummary` / `computeMonthSummary` | Kept as-is; added Reconciliation Check card & Expense Payment Voucher PDF |
| Monthly Salary Sheet PDF & CSV | **Already existed** | `SalaryScreen.kt` / `SalarySheetTab.kt` | Kept as-is; added NEFT/IMPS Bank Payout CSV |
| **Fee Head-wise & Cashier Handover Report** (PDF + Standard CSV + Tally/CA CSV) | **Missing (New)** | `FeeHandoverReportEngine.kt` + `FeeHandoverPdfGenerator.kt` + `FeeHandoverCard.kt` | **Built in D4-A (Part 1)** |
| **4-up A4 Fee Demand Slip / Challan PDF** | **Missing (New)** | `FeeDemandSlipPdfGenerator.kt` | **Built in D4-A (Part 2)** |
| **Payment Voucher PDF** (with Indian amount-in-words EN/HI) | **Missing (New)** | `IndianAmountInWords.kt` + `CashBookVoucherPdfGenerator.kt` | **Built in D4-A (Part 3A)** |
| **Bank NEFT/IMPS Salary Payout CSV** | **Missing (New)** | `SalaryPayoutCsvEngine.kt` | **Built in D4-A (Part 3B)** — `"डेटा नहीं मिला"` for Bank A/C & IFSC |
| **Cash Book `"हिसाब की जाँच"` Reconciliation Card** | **Missing (New)** | `CashBookReconciliationEngine.kt` + `CashBookReconciliationCard.kt` | **Built in D4-A (Part 4)** |
| **`firestore.rules` Money Parity Proposals** | **Design only** | `docs/MONEY_RULES_PROPOSAL_D4B.md` | **Documented for D4-B (Part 5)** |

### Verified `"डेटा नहीं मिला"` Findings
1. **Staff Bank Account Number & IFSC Code:** Verified absent in both `StaffSalaryProfileRecord` (`SalaryModelsAndEngine.kt:228–312`) and `SalaryMonthlyRecord` (`SalaryModelsAndEngine.kt:472–560`). Only `StudentInfoRecord` has family bank fields. In D4-A, `Bank Account No.` and `IFSC Code` columns are intentionally kept blank with an explicit `"डेटा नहीं मिला"` notice in the UI and CSV `Data Note` column. No bank data or PII is ever logged.
2. **Cash Book Expense Payee Name:** `CashBookEntryRecord` (`CertificatesCashBookEnquiryEngine.kt:535–643`) has no separate `payeeName` field. The Payment Voucher PDF uses `category` (plus `vehicleNumber` when present) on the payee row and `note` as narration, leaving a blank fill line if needed.
3. **Payment Modes:** `PaymentMode` (`FeeModels.kt:723–733`) currently supports `CASH`, `UPI`, `CHEQUE`, `OTHER` (no `BANK` or split mode yet — deferred to D4-B proposal).

---

## Hard Rules Compliance
- **`firestore.rules` untouched** (`134,207 B`) and `tests/rules-decisions.snapshot.json` untouched.
- **Zero new Firestore writes** (no new collections, docs, or fields).
- **Zero new listeners / Firestore call sites** (all calculations run strictly on existing in-memory state).
- **Money math:** All new engines sum in exact `Long` paise (`amountRs.toLong() * 100L`), zero `Double` money arithmetic.
- **CSV standard:** UTF-8 BOM (`\uFEFF`), RFC-4180 quoting, OWASP formula-injection guard (`=`, `+`, `-`, `@`, `\t`, `\r` prefixed with `'`) via `CsvFormulaSanitizer.escapeCell`, 2-decimal amounts, IST dates (`dd-MM-yyyy`).
- **PDF standard:** Uses `PdfTypographyAndMoneyHelper` (bundled `noto_sans_devanagari.ttf`, `formatIndianRupees` 2-2-3 grouping, IST dates). School name/address/mobile pulled from `SchoolEntity` (nothing hardcoded).
- **Permission gating (D5-A pattern):** Buttons hidden when lacking permission AND direct ViewModel/engine export calls return empty / `null` / permission-denied message.

---

## Deliverables Summary

### 1. Fee Head-wise & Cashier Handover Report (Part 1)
- **Files:** `FeeHandoverReportEngine.kt`, `FeeHandoverPdfGenerator.kt`, `FeeHandoverCard.kt`
- **Permission:** `uiState.canViewFees` (`fees:view`).
- **Source:** `uiState.feeReceipts` filtered by `schoolId`, `session`, date range, optional `cashierUidFilter`.
- **Reconciliation Check:** Verifies `headTotalPaise == modeTotalPaise == cashierTotalPaise` and checks every active receipt's `sum(lineItems.paidAllocated) == amountPaid`. Cancelled receipts are excluded from totals and listed separately. Any mismatch prints a prominent warning banner with exact mismatch count and receipt numbers.
- **Tally/CA Voucher CSV columns:** `Date, Voucher No, Voucher Type, Ledger, Amount, Mode, Narration` (ledger names derived strictly from existing `FeeHeadType` / `headKey`).

### 2. Fee Demand Slip / Challan — 4-up A4 PDF (Part 2)
- **Files:** `FeeDemandSlipPdfGenerator.kt`
- **Permission:** `uiState.canViewFees` (`fees:view`).
- **Source:** `FeeReportsAndQueueEngine.buildDuesList` (reuses `FeeCollectionEngine` + `FeePolicyEngine` directly). Optional due date sourced from `FeePolicyEngine.resolveMonthlyHeadDueDateIso` when late-fine policy is enabled and a month filter is selected.
- **Scale & Isolation:** Streams strictly **page-by-page** (4 slips per A4 page, 2×2 grid with dashed cut guides, reused `Paint` objects, zero full-dataset bitmap buffering). Each slip reads only from its own `StudentDuesListRow`.

### 3. Payment Voucher PDF & Bank Salary Payout CSV (Part 3)
- **Indian Amount-in-Words (`IndianAmountInWords.kt`):** Pure-Kotlin converter supporting English (`Hundred`, `Thousand`, `Lakh`, `Crore`) and Hindi (`सौ`, `हज़ार`, `लाख`, `करोड़`) plus paise (`0..99`) and negatives.
- **Payment Voucher PDF (`CashBookVoucherPdfGenerator.kt`):** A5 Landscape voucher for any active Cash Book expense entry. Permission: `uiState.canViewCashBook`.
- **Bank NEFT/IMPS Salary Payout CSV (`SalaryPayoutCsvEngine.kt`):** Ready-to-pay (`PENDING` & `netPayableRs > 0`) staff rows for selected month. Strictly gated behind `uiState.canViewSalary`. Blank `Bank Account No.` / `IFSC Code` columns (`"डेटा नहीं मिला"`). `safeSummaryForLog` omits all names/PII/bank fields.

### 4. Cash Book `"हिसाब की जाँच"` Card (Part 4)
- **Files:** `CashBookReconciliationEngine.kt`, `CashBookReconciliationCard.kt`
- **Reads:** `uiState.effectiveCashBookFeeReceipts`, `uiState.cashBookEntries`, `uiState.cashBookDayClosings`, `uiState.salaryMonthlyRecords` (read-only, zero writes).
- **Checks:**
  - `(a)` Opening + Cash In − Cash Out = Expected Closing Cash.
  - `(b)` Selected day's active CASH fee receipts vs Cash Book fee cash-in.
  - `(c)` **RC-1:** Monthly paid `salaryMonthlyRecords` total vs Cash Book salary-category outflows. Only computed/shown when `uiState.canViewSalary` is true (role-restricted notice shown otherwise).
  - `(d)` **RC-7:** Warning list of any Cash Book entry or fee receipt on a closed date created/edited/cancelled after `closing.closedAtMs`. Informational warning only — does not block writes.

---

## Known Limitations
- Because `feeReceipts` and `cashBookEntries` store whole rupees (`Int`), paise precision is preserved accurately via `Long` (`rupees * 100L`); sub-rupee fractional inputs are not yet stored in Firestore.
- `FeeHandoverReportEngine` uses `uiState.feeReceipts` to stay 100% consistent with the existing Day Collection register; `CashBookReconciliationEngine` uses `uiState.effectiveCashBookFeeReceipts` to match `CashBookScreen.kt`.
- Real NEFT bank upload requires adding encrypted/access-controlled bank account & IFSC fields in a future schema/rules task.

## Phone Test Checklist
1. Open **Fees → Reports → Day Collection**: verify `Head-wise & Cashier Handover` card shows `Reconciled`, export **Handover PDF**, **Handover CSV**, and **Tally/CA CSV**, and open CSV in Excel/Google Sheets confirming Hindi renders cleanly with no formula execution.
2. Open **Fees → Reports → Dues List**: filter by one class/section and tap **4-up Demand Slips**; verify 4 slips per A4 page with dashed cut lines, Indian `₹` grouping, and strict per-student isolation.
3. Open **Cash Book → Today**: verify **`हिसाब की जाँच` / Reconciliation Check** card displays Opening+In−Out, day receipt match, RC-1 notice (as Owner vs non-salary staff), and RC-7 warning if testing a post-close entry.
4. On a Cash Book expense card, tap **Voucher PDF**; verify Indian numbering words match the rupee amount in Hindi and English.
5. Open **Salary → Monthly Sheet** as Owner: verify **NEFT CSV (No A/C)** button exports pending staff with blank A/C & IFSC columns and `"डेटा नहीं मिला"` note; sign in as a role without `salary:view` and verify the button is hidden.
