# Universal Library Module Design (TASK M5)

## 1. Universal & Configurable-First Architecture

Nothing about school size, loan rules, class names, mediums, or fines is hardcoded:
- All operational settings live in `organisations/{orgId}/librarySettings/{schoolId}` (`LibrarySettingsRecord`), auto-initialized with conservative defaults:
  - **Fines OFF by default** (`finesEnabled = false`, `lateFinePerDayPaise = 0L`, `fineGraceDays = 0`, `fineCapPerBookPaise = 0L`)
  - Damaged charge `0%`, Lost charge `100%` of book price (editable to `% of price` or `fixed paise`, `0` if price empty)
  - Student max books `2`, loan period `7` days; Staff max books `5`, loan period `14` days
  - Max renewals `1`, allow renew when overdue `false` (school-configurable)
  - Auto accession prefix `"BK-"` with monotonic counter `nextAccessionNumber`
- All calendar arithmetic uses **Asia/Kolkata (`IST`)** via `LibraryDateEngine` with an injectable clock (`nowMs`).
- All money arithmetic uses **exact `Long` paise** (`zero Double / Float` in any money calculation) and rounds fines using the shared **`FeePolicyConfig.roundPaiseToWholeRupeePaise`** utility so Fees and Library follow the same school rounding rule.

## 2. Firestore Collections, Cap & Read Budget (~5,000 Books)

| Collection Path | Doc ID | Key Shape & Size Cap |
|---|---|---|
| `organisations/{orgId}/libraryBooks/{bookId}` | Deterministic `lbook_<school>_<hash>` | Embeds up to **50 `LibraryCopyRecord`s** in `copies[]` + **`activeLoanByAccession: Map<String, String>`** (`accession -> loanId`). No per-copy subcollection reads. |
| `organisations/{orgId}/libraryLoans/{loanId}` | Deterministic `lloan_<school>_<hash(school\|acc\|borrower\|date\|slot)>` | Circulation status (`ISSUED`, `RETURNED`, `DAMAGED`, `LOST`), fine state (`NONE`, `PENDING`, `PAID`, `WAIVED`), and optional CashBook link (`fineReceiptId`, `fineReceiptNumber`). |
| `organisations/{orgId}/librarySettings/{schoolId}` | `schoolId` | Per-school circulation & fine policy configuration. |

### Document Size & Read Budget Analysis
- Embedding up to 50 copies per book doc keeps each book doc compact (`~4–6 KB`, far below Firestore's 1 MiB ceiling).
- **Read budget at scale**: Zero listeners (`addSnapshotListener` is NOT attached). Data is loaded **on demand** only when opening the Library screen or the TC/Leaving warning check (`loadLibraryModuleIfNeeded`), bounded by `CollectionQueryLimits` and cached per `(orgId, schoolId)` with manual pull/button refresh.
- Books with `> 50` copies automatically overflow into linked continuation documents (`Batch 2`, `Batch 3`, etc.) during CSV import or manual copy addition.

## 3. Double-Issue Prevention & Concurrency Guarantees

A physical copy **cannot be issued twice** — enforced across 3 independent layers:
1. **UI & ViewModel Lock**: `inFlightLibraryIssueKeys` blocks concurrent rapid taps on `(schoolDocId, normalizedAccession)`.
2. **Idempotent Loan Doc ID + Firestore Transaction (`LibraryRepository.issueBookTransactional`)**:
   - Reads `libraryBooks/{bookId}` inside `db.runTransaction`.
   - Checks `!book.archived`, `!book.activeLoanByAccession.containsKey(acc)`, and `copy.status == AVAILABLE`.
   - If the deterministic `libraryLoans/{loanId}` already exists from an interrupted retry, returns cleanly without double-counting.
   - Atomically updates `copies[]`, `activeLoanByAccession[acc] = loanId`, `hasHistory = true`, `totalIssuesCount + 1`, and creates `libraryLoans/{loanId}`.
3. **Firestore Security Rules (`G9` in `firestore.rules`)**:
   - Rule `libraryBooks` `update` enforces `size(activeLoanByAccession) <= 50`.
   - Rule `libraryLoans` `create` enforces:
     ```
     book.status == 'ISSUED'
     && exists(bookRef) && book.schoolId == loan.schoolId && !book.archived
     && !(loan.accessionNumber in book.activeLoanByAccession)
     && getAfter(bookRef).data.activeLoanByAccession[loan.accessionNumber] == loanId
     ```
   - Attempting a direct client write or concurrent race fails deterministically with `PERMISSION_DENIED` or `ABORTED`.

## 4. Fines, CashBook Integration & Fee Receipts

- No parallel receipt system exists.
- Whenever a student library fine (`finePaise > 0`) is collected (`COLLECT_NOW` on return or later settlement via Pending Dues):
  - Reserving sequence uses **`offlinePrefs.reserveNextReceiptSequence`** (same allocator and device-node sequence as Fees).
  - Creates a real **`FeeReceiptRecord`** (`status = ISSUED`, `FeeLineItemType.CUSTOM_CHARGE`, `headKey = "LIBRARY_FINE_<loanId>"`, `amountPaid = wholeRupees`) and **`FeeAuditLogRecord`** inside the **same Firestore transaction** as updating `libraryLoans/{loanId}`.
  - Therefore **CashBook daily/monthly totals automatically include student library fines** with zero double-counting or sequence gaps.
- If the returning operator has Library (`stock: edit`) permission without `fees: edit` (e.g., Librarian without CashBook permission), the fine is recorded on the loan as `fineStatus = PENDING`. Either an Owner, Principal (`settings: edit`), or Fee Clerk (`fees: edit`) can settle it later into CashBook using the Fee Clerk fine-settlement branch in `firestore.rules`.
- Teachers cannot collect or create receipts (`TEACHER` blocked by `G5`, `Z`, and `feeReceipts` rules).

## 5. Borrower Lifecycle, TC Clearance (M7), Backup ZIP & DPDP Privacy (M6)

- **Active Borrowers Only**: `LibraryPolicyEngine.validateIssue` rejects `LEFT` or `ARCHIVED` students (`StudentLifecycle.STATUS_LEFT` / `ARCHIVED`), while **returns remain allowed** even if the student left after borrowing.
- **No-Dues Check on TC / Leaving (`LeaveSchoolConfirmDialog`)**: Shows a calm, non-blocking `StatusMessageBox(WARNING)` listing open books count and total pending library dues in rupees.
- **Backup ZIP**: `BackupExportDataset` exports `library_books.csv` and `library_loans.csv` (formula-sanitized) alongside all organisation CSVs.
- **DPDP Privacy Readiness (M6)**:
  - `RetentionCategory.LIBRARY_RECORDS` added (default `KEEP`, zero hardcoded retention years).
  - `StudentDataCopyBuilder` includes **Section 9 — Library Borrowing History** in per-student JSON & A4 PDF exports.
  - **Student Erasure Wizard**:
    - `ANONYMISE_MONEY_LINKED_LIBRARY_LOANS` preserves accounting integrity for loans with fines/receipts (`borrowerName = "Former student #<suffix>"`, `borrowerAdmNo = ""`, `meta` scrubbed — Owner-only update allowed in `firestore.rules`).
    - `DELETE_NON_MONEY_LIBRARY_LOANS` deletes closed non-money loans (`fineDuePaise == 0 && finePaidPaise == 0 && fineReceiptId == ""`).
    - Open (`ISSUED`) loans warn the Owner to return books before erasing.

## 6. Role Matrix Summary

- **Owner / Principal (`settings: edit`) / Office Operator / Librarian (`OTHER` + `stock: edit`, `role != TEACHER`)**: Full Library Catalog, Issue, Renew, Return, Waive, Settings, Reports (PDF/CSV).
- **Fee Clerk (`fees: edit`)**: Read Catalog/Overdue/Loans + settle `PENDING` student fines into CashBook (`feeReceipts`).
- **Teacher (`TEACHER`)**: Read-only Catalog + Overdue reminders strictly scoped to their assigned / Class Teacher classes; cannot manage books, issue/return, or collect fines even if `stock: edit` were toggled.
- **Role Preset**: `RolePresetOption.LIBRARIAN` (`OrgRole.OTHER`, `customRoleName = "Librarian"`, `stock = EDIT`, `students = VIEW`, `reports = VIEW`).
- **Parent Summary & Ads**: Parent summary (`childSummaries`) and ad placements/caps (`docs/ADS_ELIGIBILITY.md`) are untouched.
