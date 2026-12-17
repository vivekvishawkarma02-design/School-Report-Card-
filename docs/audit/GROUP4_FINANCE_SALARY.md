# Module Depth Audit — Group 4: Fees, Cash Book & Salary

> **Audit Scope:** Read-only code inspection of `com.example` (`com.vivek.schoolreportcard`).
> **Status Legend:** `Yes` = Production-depth implementation; `Partial` = Implemented with verified gaps; `No` = Missing; `N/A` = Not applicable.

---

## 15. Fees (Policy, Collection, Register, Dues, Reminders, Receipts, Reports, Send Queue)

**Primary Code:** `FeeManagementScreen.kt`, `FeeCollectAndAccountTab.kt`, `FeePaymentReceiptDialog.kt`, `FeeDuesTab.kt`, `FeeRegisterScreen.kt`, `FeeStructureTab.kt`, `FeePolicyRulesScreen.kt`, `FeeReportsAndQueueTab.kt`, `FeeSendQueueTab.kt`, `FeeModels.kt`, `FeeCollectionEngine.kt`, `FeePolicyModels.kt`, `FeePolicyEngine.kt`, `FeesRepository.kt`, `FeesAndRegisterViewModelExtensions.kt`, `FeeAndStudentPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for fee structures (`feeStructures`), fee policies (`feePolicy` — late fine, installments, sibling discount, scholarship/concession, admission fee), student overrides (`studentFeeOverrides`), immutable receipt issuance & cancellation (`feeReceipts`, never deleted, `firestore.rules:1450`). No partial refund / credit-note workflow for already-issued receipts (only full cancel + reissue). |
| 2 | Search & filters | **Yes** | Strong search & filters across `FeeRegisterScreen.kt` (receipt no., student, mode, date range, status), `FeeDuesTab.kt` (class, section, month, min due, overdue), and `FeeCollectAndAccountTab.kt`. Missing "concession-applied only" and "cashier/collected-by staff" filter in Fee Register. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `feeAuditLogs` (50) and `feeMessageSentLogs` (200) are paginated (`CollectionQueryLimits.kt`). **Critical gap:** `feeReceipts`, `studentFeeOverrides`, and `feeStructures` (`FeesRepository.kt:204,219,234`) are **eagerly observed and UNBOUNDED across ALL sessions/years!** At 1,000 students × 8 receipts/year × 3 years = **24,000 receipt docs** downloaded on every cold cache miss! |
| 4 | Input validation | **Yes** | Thorough validation in `FeePaymentReceiptDialog.kt`, `FeeCollectionEngine.kt`, and `firestore.rules:1430-1446`: `netPayable = totalBefore - concession`, `amountPaid <= netPayable`, mandatory concession remark when `concessionAmount > 0`, valid payment modes (`CASH`/`UPI`/`BANK`/`CHEQUE`), policy bounds. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Partial** | **Critical Mismatch (`firestore.rules:1444` vs `FeeStructureTab.kt:120` & `FeePaymentReceiptDialog.kt:554`):** `feeStructures` allows schools to configure `maxConcessionPercentWithoutAdminApproval` (0–100%), and the UI enforces that configured threshold — **but `firestore.rules:1444` (`C1`) hardcodes `20%`!** Setting the school threshold to `>20%` causes rules to DENY valid UI receipts; setting it to `0%` or `5%` still lets modified clients bypass up to `20%`! Otherwise, `fees` view/edit and `feePolicy` rules match cleanly. |
| 6 | History / audit trail | **Yes** | Append-only `feeAuditLogs` logs receipt issue, cancellation, policy/structure/override changes (`FeesRepository.kt`, `firestore.rules:1237`); immutable receipts retain `receivedByUid`, `cancelledByUid`, `cancelReason`, and `policySnapshot`. |
| 7 | Reports & summaries | **Yes** | Daily/monthly collection by mode (Cash/UPI/Bank/Cheque), class-wise dues summary, defaulter list, concession summary, receipt register (`FeeReportsAndQueueTab.kt`, `FeeRegisterScreen.kt`). Missing **Fee Head-wise Breakdown Report** (Tuition vs Transport vs Exam vs Admission vs Library Fine vs Stock) and **Cashier-wise Daily Handover Sheet**. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **No** | **Major Polish Gap:** `FeeAndStudentPdfGenerator.kt` prints receipts, dues lists, and collection reports, **but (a) does NOT load `noto_sans_devanagari.ttf`** (uses `Typeface.DEFAULT`), and **(b) has 34 raw `"₹$amount"` strings WITHOUT Indian 2-2-3 lakh/crore grouping** (`₹125000` instead of `₹1,25,000`)! No Excel/CSV export of Fee Register or Defaulter List for external accountants/Tally. |
| 9 | Notifications / messages | **Partial** | Sequential WhatsApp `FeeSendQueueTab.kt` with editable Hindi/English templates & sent log (`feeMessageSentLogs`). No automated push/SMS receipt confirmation on payment or scheduled monthly due-date reminders. |
| 10 | Parent-app visibility (`childSummaries`) | **Partial** | Publishes `totalDue`, `nextDueDate`, up to 10 `lastReceipts`, up to 18 `pendingMonths`, `lateFinePaise`, `installments` (max 12), and `policyNote` (`PARENT_DATA_CONTRACT_V1.md:62,98-100`). **Missing:** Printable/downloadable receipt breakdown (line items), UPI QR / payment intent deep link for parents, and full session ledger. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Device-scoped `deviceNodeCode` reduces offline receipt-number clashes. **Gap:** `OfflineSyncEngine` does NOT detect concurrent fee receipts or override edits on the same student across two offline desks (risk of double-collecting the same month's tuition!). |
| 12 | Bulk operations | **Partial** | Bulk WhatsApp dues reminder queue (`FeeSendQueueTab.kt`) and class-wide fee structure setup. Missing bulk fee waiver/late-fine waiver (e.g., waive late fine for a class during exam week), bulk student override import (scholarships/opening dues CSV), and bulk demand-slip PDF printing (4-per-A4 demand notices to hand to students!). |
| 13 | Edge cases | **Yes** | Impressive depth: `FeePolicyEngine.kt` handles late fines (flat/per-day/slab/grace/cap), installment schedules, sibling discounts (`siblingGroupId`), scholarships/concessions, one-time admission fees, `frozenPastCellAmountsByClass` (so mid-year tuition hikes don't retroactively alter past months!), transport mid-year start/end/effective-from, stock due charges (`StockFeeChargeMode.ADD_TO_FEE_DUES`), library fine receipts, and previous-session dues carry-forward. **Gaps:** No advance/excess fee wallet (overpayment credit carried to next month), no cheque-bounce/clearance status (`PENDING`/`CLEARED`/`BOUNCED`), no split payment mode on one receipt (e.g., ₹2,000 Cash + ₹3,000 UPI). |
| 14 | Data integrity | **Partial** | Receipts are append-only/cancel-only (`firestore.rules:1449-1450`); `SchoolUiStateExtensions.kt:170` merges `feeReceipts` across multiple repository snapshots. **Gap:** Fee receipt totals flow into Cash Book via in-memory aggregation (`CashBookEngine` / `TodayHomeEngine`) rather than a written ledger link — if `feeReceipts` is later session-filtered without a reconciled summary doc, Cash Book opening balance will drift! |
| 15 | Test coverage & untested risks | **Yes** | Extensive tests: `FeeDomainAndAccessTest.kt`, `FeePolicyEngineUnitAndPropertyTest.kt`, `FeePolicyUiAndArchitectureTest.kt`, `LogicAuditL1AFeesTest.kt`, `FeeAndStudentPdfRobolectricTest.kt`, `TaskR1RegistersTest.kt`. Untested: concurrent offline double-collection on two devices; 24,000+ receipt listener memory/cost. |
| 16 | Performance & Firestore cost risks | **No** | `FeesRepository.kt:204` eagerly observes ALL `feeReceipts` across ALL sessions with zero limit or session filter; `SchoolUiStateExtensions.kt:170` also deduplicates 4 separate receipt lists (`feeReceipts + cashBookFeeReceipts + phase11FeeReceipts + phase14FeeReceipts`) in UI state! |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs (`FeeReportsAndQueueTab.kt` was already cleanly split with `FeeSendQueueAndNoticesTab.kt` in UI-M3). |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Printable Demand Slip / Fee Challan PDF** (4-up A4 slips to distribute to students before due date); (b) **Cheque clearance / bounce tracking** & **Split-mode payment** (Cash + UPI on one receipt); (c) **Advance / Excess payment credit wallet**; (d) **Fee Head-wise & Cashier-wise Reconciliation Report + Tally/CSV Export**; (e) **Dynamic UPI QR code** on receipt/demand slip; (f) **Thermal 58mm/80mm POS receipt layout** option. |

---

## 16. Cash Book

**Primary Code:** `CashBookScreen.kt`, `CashBookEntryDialog.kt`, `CashBookDayClosingDialog.kt`, `CashBookReportsTab.kt`, `CertificatesCashBookEnquiryModels.kt`, `CertificatesCashBookEnquiryRepository.kt`, `CertificatesCashBookEnquiryViewModelExtensions.kt`, `CertificatesAndCashBookPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for `EXPENSE` & `OTHER_INCOME` entries with bill photo attachment (`billPhotoBase64 <= 260 KB`), mandatory edit/cancel reasons, never hard-deleted (`CANCELLED` status, `firestore.rules:1517,1531`), and Daily Day Closing (`cashBookDayClosings`) with physical cash tally & discrepancy notes. |
| 2 | Search & filters | **Partial** | Filter by date, month, entry type (Income/Expense), payment mode, category (`CashBookScreen.kt`). Missing keyword search across notes/voucher numbers and missing custom date-range filter (e.g., Q1 / Financial Year Apr–Mar). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | **Critical gap:** `CertificatesCashBookEnquiryRepository.kt:197,212` eagerly listens to ALL `cashBookEntries` and `cashBookDayClosings` across ALL years without pagination (`CollectionQueryLimits.kt:41` explicitly notes it cannot clip to current month because `resolveOpeningCashBalance` replays all historical entries from day 1!). `cashBookAuditLogs` is lazy but unbounded. |
| 4 | Input validation | **Yes** | Strict validation in `CashBookEntryDialog.kt` & `firestore.rules:1483-1520`: positive amount, valid category/mode, mandatory `lastEditReason` / `cancelReason`, and **server-enforced dynamic expense approval cap** (`cashBookSettings.expenseApprovalLimitRs`, default ₹5,000 — nicely read dynamically via `C6` in rules!). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | `cashBook` view/edit + Transport-scoped expense write (`sourceModule == 'TRANSPORT'`) + Owner approval above `expenseApprovalLimitRs` match `firestore.rules:1476-1549` (`ROLE_PERMISSION_MATRIX.md:43`). |
| 6 | History / audit trail | **Yes** | Dedicated append-only `cashBookAuditLogs` (`firestore.rules:1534-1549`) records create, edit (with reason), cancel (with reason), and day closings. |
| 7 | Reports & summaries | **Yes** | Daily Cash Book (opening balance + fee income + other income − expenses − paid salaries = closing balance), monthly category summary, payment-mode breakdown, day-closing discrepancy report (`CashBookReportsTab.kt`). Missing **Financial Year (Apr–Mar) Profit & Loss / Income & Expenditure Statement** and **Bank Book vs Cash Book split**. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **No** | `CertificatesAndCashBookPdfGenerator.kt` prints Cash Book PDFs, **but does NOT load `noto_sans_devanagari.ttf`** and contains **14 raw `"₹$amount"` strings without Indian lakh/crore grouping**. No CSV/Excel export for CA/auditor/Tally import; no individual **Payment Voucher PDF** (with receiver signature line!). |
| 9 | Notifications / messages | **No** | No Owner alert when a large expense exceeds `expenseApprovalLimitRs` or when a Day Closing shows a cash shortage/excess discrepancy. |
| 10 | Parent-app visibility | **N/A** | Strictly internal school accounting. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Offline writes queue; **gap:** no conflict detection in `OfflineSyncEngine`, and two cashiers closing the same day offline can overwrite `cashBookDayClosings`. |
| 12 | Bulk operations | **No** | No bulk expense entry, no recurring monthly expense templates (e.g., Electricity, Rent, Internet, Security), no batch CSV export. |
| 13 | Edge cases | **Partial** | Handles cash vs bank/UPI modes, transport-tagged expenses, Owner expense approval limit, and day closing. **Gaps:** (a) **Re-opening a closed day** or blocking backdated edits into an already-closed day is weak/needs strict enforcement across both `feeReceipts` and `cashBookEntries`; (b) **Contra entries** (depositing cash-in-hand into school bank account or withdrawing cash from bank) are completely absent — so Cash-in-Hand grows infinitely even after the school deposits cash at the bank! |
| 14 | Data integrity | **Partial** | **Major Reconciliation Gaps:** (1) Paid salaries are merged **in memory only** via `StaffSalaryEngine.mergeCashBookEntriesWithPaidSalaries` (`SchoolViewModel.kt:1256`) — if a Fee Clerk opens Cash Book without `salary` permission (so `salaryMonthlyRecords` is empty!), **their Cash Book closing balance EXCLUDES paid salaries and disagrees with the Owner's Cash Book closing balance!** (2) Stock purchases (`StockCatalogRepository`) and Staff Library Fines (`LibraryRepository.kt:701`) do NOT auto-post to `cashBookEntries`! (3) Opening balance replays all history from day 1 (`CollectionQueryLimits.kt:41`) instead of snapshotting monthly closing balances. |
| 15 | Test coverage & untested risks | **Yes** | `CertificatesCashBookEnquiryDomainAndAccessTest.kt`, `CertificatesAndCashBookPdfRobolectricTest.kt`. Untested: Owner vs Fee Clerk Cash Book balance divergence when salaries are paid! |
| 16 | Performance & Firestore cost risks | **No** | Eager unbounded `cashBookEntries` listener (including 260 KB `billPhotoBase64` blobs!) + `cashBookDayClosings` across ALL years! At 1,500 expense entries/year with bill photos, this downloads tens of MBs on cold start. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Contra / Bank Deposit & Cash Withdrawal entries** (essential so Cash-in-Hand reflects actual cashbox after bank deposits!); (b) **Printable Payment Voucher PDF** with payee name & signature box; (c) **Monthly Opening/Closing Balance Snapshot** so historical entries don't need full replay; (d) **Strict Day-Lock enforcement** preventing edits/receipts on closed dates; (e) **Vendor/Party Ledger** (payables/credit purchases) & **Financial Year Apr–Mar CA/Tally CSV Export**. |

---

## 17. Salary

**Primary Code:** `SalaryScreen.kt`, `SalarySetupTab.kt`, `SalaryMonthlySheetTab.kt`, `SalaryAdvancesAndReportsTab.kt`, `SalaryModelsAndEngine.kt`, `SalaryRepository.kt`, `SalaryViewModelExtensions.kt`, `SalaryPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for staff salary profiles (`staffSalaryProfiles`: basic, allowances, deductions, bank details), monthly salary generation (`salaryMonthlyRecords`), salary advances & recovery (`staffSalaryAdvances`), and Owner-only Month Lock (`salaryMonthLocks`) (`SalaryRepository.kt`). |
| 2 | Search & filters | **Partial** | Filter by month, payment status (Pending/Paid), staff search (`SalaryMonthlySheetTab.kt`). Missing staff category filter (Teaching vs Non-Teaching/Transport/Support staff) and financial-year filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | `SalaryRepository.kt:218` eagerly observes ALL `salaryMonthlyRecords` across ALL years (unbounded); `staffSalaryAdvances` and `salaryAuditLogs` are lazy but unbounded. |
| 4 | Input validation | **Yes** | Validates non-negative earnings/deductions, attendance-linked LOP (Loss of Pay) calculation from `teacherAttendance` & `teacherLeaves`, advance balance cap (`SalaryModelsAndEngine.kt`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Strictly protected (`ROLE_PERMISSION_MATRIX.md:49,67-68`): Owner-only granting of `salary` module, Owner-only month locks and self-view toggle (`allowTeachersToViewOwnSlips`), teachers can optionally view ONLY their own pay slip. |
| 6 | History / audit trail | **Yes** | Append-only `salaryAuditLogs` + `salaryMonthLocks` + org `auditLog` (`SalaryRepository.kt`). |
| 7 | Reports & summaries | **Yes** | Monthly salary register, individual pay slips, advance balance register, deduction summary (`SalaryAdvancesAndReportsTab.kt`). Missing **Annual Staff Salary Summary (for Form 16 / IT filing)** and **Bank Bulk Transfer Advice (NEFT/IMPS CSV)**. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **No** | `SalaryPdfGenerator.kt` prints pay slips & monthly salary sheets, **but does NOT load `noto_sans_devanagari.ttf`** and contains **14 raw `"₹$amount"` strings without Indian lakh/crore grouping**. No Bank Transfer CSV export (Account No., IFSC, Name, Net Pay). |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp share of individual pay slip PDF. No bulk "Send all pay slips" queue or push notification when salary is credited. |
| 10 | Parent-app visibility | **N/A** | Strictly confidential internal payroll (explicitly forbidden from `childSummaries` and `busSummaries`). |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Firestore offline queue works; no conflict detection in `OfflineSyncEngine`. |
| 12 | Bulk operations | **Partial** | One-tap "Generate Monthly Salary Sheet" for all active staff (`SalaryMonthlySheetTab.kt`). Missing "Mark Selected Paid" bulk payout with bank reference/UTR number and bulk pay-slip PDF bundle. |
| 13 | Edge cases | **Partial** | Links LOP deductions to `teacherAttendance` & `teacherLeaves`, handles mid-month salary advances and partial recovery. **Gaps:** (a) Non-teaching staff (Drivers, Helpers, Peons, Clerks, Watchmen) are awkward to pay because `teachers` collection drives profiles unless manually added as teachers; (b) No statutory PF / ESI / Professional Tax / TDS calculation rules; (c) No salary increment history / arrear payout tracking; (d) Partial salary payment (paying 50% now, 50% later) is not cleanly supported. |
| 14 | Data integrity | **Partial** | **Cash Book Reconciliation Bug (`SchoolViewModel.kt:1256`):** Paid salaries are NOT written as `cashBookEntries`; they are synthesized in memory via `StaffSalaryEngine.mergeCashBookEntriesWithPaidSalaries`, causing Fee Clerks (who lack `salary` read access) to see a **different Cash Book closing balance** than the Owner! |
| 15 | Test coverage & untested risks | **Yes** | `SalaryDomainAndAccessTest.kt`, `SalaryPdfRobolectricTest.kt`. Untested: multi-role Cash Book discrepancy when salaries are paid. |
| 16 | Performance & Firestore cost risks | **Partial** | Eager unbounded `salaryMonthlyRecords` listener (`SalaryRepository.kt:218`) for users with `salary` access across all past years. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Non-teaching staff payroll support** (Drivers, Helpers, Clerks, Peons without creating fake Teacher profiles); (b) **Bank NEFT/IMPS Payout CSV** (Account No, IFSC, Amount); (c) **Real Cash Book posting** (optional summary/voucher entry so Accountant & Owner Cash Book totals reconcile); (d) **PF / ESI / TDS / Professional Tax** statutory fields & annual Form-16 summary; (e) **Salary Increment & Arrears history** and **Partial salary disbursement**. |

---

## PDF Typography & Money Helper — D2-A Done, 14 Generators Remain (D2-B)

- **Shared Helper:** `app/src/main/java/com/example/util/PdfTypographyAndMoneyHelper.kt` provides `regular(context)` / `bold(context)` (`res/font/noto_sans_devanagari.ttf` cached in `@Volatile` with `Typeface.SANS_SERIF` fallback), Indian 2-2-3 rupee formatting (`money()` / `moneyPlain()` delegating to `formatIndianRupees`), deterministic `Asia/Kolkata` formatting (`istDate`, `istDateTime`, `istDateFromIso`, `istFileStamp`), `paint()`, and grapheme-safe `wrap()` / `fitText()`.
- **Migrated in D2-A (6 generators):**
  1. `FeeAndStudentPdfGenerator.kt`
  2. `StudentAdmissionFormPdfGenerator.kt`
  3. `CertificatesAndCashBookPdfGenerator.kt`
  4. `SalaryPdfGenerator.kt`
  5. `ExamsStockTransportPdfGenerator.kt`
  6. `SessionPromotionAndImportPdfGenerator.kt`
- **Remaining for D2-B (14 generators, untouched in D2-A):**
  1. `CurriculumPdfExporter.kt`
  2. `DiaryAndBirthdayPdfGenerator.kt`
  3. `IdCardPdfGenerator.kt`
  4. `LibraryPdfExporter.kt`
  5. `MarksheetRegisterPdfGenerator.kt`
  6. `PdfReportGenerator.kt`
  7. `PrivacyDpdpExportGenerator.kt`
  8. `RemarksPtmGatePdfGenerator.kt`
  9. `ResultAnalysisPdfGenerator.kt`
  10. `StockAndDocumentPdfGenerator.kt`
  11. `StudentAttendancePdfGenerator.kt`
  12. `SubstitutionPdfGenerator.kt`
  13. `TeacherWorkloadAndAttendancePdfGenerator.kt`
  14. `TimetablePdfGenerator.kt`

