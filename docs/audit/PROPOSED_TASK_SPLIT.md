# Proposed Production-Depth Task Split & Firestore Rules Budget Plan

> **Purpose:** Actionable roadmap converting all findings from `TASK AUDIT-M1` into **9 well-scoped, low-risk tasks** (`<= ~25` files each), sequenced by daily school impact, security/reconciliation urgency, and Firestore Rules AST headroom.

---

## 1. Firestore Rules AST Budget Analysis (CRITICAL PREREQUISITE)

Measured directly on current `firestore.rules` using `scripts/check-firestore-rules-size.mjs` and `scripts/profile-firestore-rules-ast.mjs`:

| Metric | Current Value | Guard / Hard Limit | Remaining Headroom |
|---|---:|---:|---:|
| Raw source file size | **137,658 B** | 256,000 B (source) | 118,342 B |
| Full compiled AST | **699,466 B** | — | — |
| **Stripped compiled AST** | **213,566 B** | **215,000 B (M17 soft)** / **230,000 B (script guard)** / **256,000 B (Firebase hard)** | **ONLY 1,434 B (soft)** / **16,434 B (script)** / **42,434 B (hard)** |
| Total helper functions | **349** (`88/100` in `databaseScope`, `88/100` in `organisations/{O}`) | `100` per scope | **12 functions left** in each top scope |
| Match blocks | **76** | — | — |

### How Many Bytes Can Safely Be Added Today?
- **Before slimming:** **<= 1,434 B** stripped AST against the `215,000 B` soft guard (practically **0–1 tiny rule tweak**). Any meaningful new rule or contract field MUST be preceded by AST slimming!
- **After Task D1 (AST Slimming):** Freeing **~15,000–22,000 B** stripped AST brings `strippedAst` down to **~192,000–198,000 B**, opening **~17,000–23,000 B** of safe headroom below `215,000 B` (and **~58,000 B** below the 256 KB Firebase hard limit) without relaxing a single security check!

### Exact Locations to Free ~15–22 KB of Stripped AST (Verified by `profile-firestore-rules-ast.mjs`)

| # | Target in `firestore.rules` | Current AST Cost | Est. Savings | Safe Refactoring Strategy |
|---|---|---:|---:|---|
| 1 | `organisations/{O}/{C}/{I}` wildcard (`:990-1265`) — specifically `E9` (**18,519 B**), `E8` (**3,448 B**), `M3` (**2,401 B**), `D0` (**1,841 B**), own match (**4,348 B**) = **31,785 B** | **31,785 B** | **10,000–14,000 B** | Replace 20+ repetitive per-collection field-length/key-count branches inside `E9`/`E8` for low-risk staff-only config/log collections (`enquirySettings`, `transportSettings`, `cashBookSettings`, `promotionRecords`, `staffSalaryAdvances`, `feeMessageSentLogs`, `bulkImportLogs`, `backupExportLogs`, `classDiaryHistory`, `schoolBirthdayConfigs`, `schoolClassOrders`, etc.) with 2–3 shared parameterized shape helpers (`keys().size() <= N`, `schoolId` match, `updatedByUid == p()`, `updatedAt == request.time`). Keeps 100% of RBAC & tenant isolation intact! |
| 2 | `schools/{S}/students/{I}` (`w3` 2,681 B + `y4` 2,360 B + `w2` 1,167 B = **6,208 B**) | **6,208 B** | **1,500–2,500 B** | Factor repeated `(!('k' in a) || (a.k is string && a.k.size() <= N))` checks in `w3`/`w2`/`w1` into existing `X(a, k, n)` / `b5(a, k, lo, hi)` helpers (notice `w3` lines 827–839 doesn't use `X()` or `b5()` at all!). |
| 3 | `busSummaries/{I}` (**7,132 B**), `childBusStatus/{I}` (**5,696 B**), `busTrips/{I}` (**4,801 B**), `busLive/{I}` (**4,200+ B**) | **~21,800 B** | **2,500–4,000 B** | Deduplicate identical active-driver checks (`I8`, `I9`, `J7`, `K2`, `L2`) and identical staff-read checks (`I5`, `J1`, `J8`, `K6`, `L3`, `N4`) into 2 shared org-level helpers (staying under `100` funcs/scope!). |
| 4 | `members/{I}` (`v8` 2,182 B + `z7` 1,983 B + `z9` 1,271 B = **5,436 B**) & `childSummaries/{I}` (`x8` 4,476 B) | **16,112 B** | **1,500–2,500 B** | Reuse `X()`/`c7()`/`b5()` helpers inside `x8` and consolidate repeated optional timestamp/list checks in `v8`. |

---

## 2. Recommended 9-Task Implementation Split (Ordered by Priority & Dependencies)

Each task targets **<= ~20–25 files**, maintains full unit/Robolectric/rules-emulator test parity, and delivers immediate production value:

### Task D1 — Rules AST Slimming, Permission Parity & Release Blockers (~15 files)
- **Rules AST slimming:** Free ~15–20 KB stripped AST (target `< 198,000 B`) while keeping all 2,422+ differential security probes green.
- **Fix Permission Mismatches PM-1 through PM-9:** Dynamic `feeReceipts` concession limit (`C1` reads `feeStructures`), Owner-only hard delete on `students`/`teachers`/`teacherLeaves`, Teacher write scope on `studentRemarks` (`e0` in `r6`), decouple `schoolNotices` from `fees`, remove legacy non-Owner `SchoolViewModelStudentsAndMarks.deleteStudent`.
- **Fix Release Blockers:** Replace `LegalConfig.kt:12-14` placeholder URLs (`https://[YOUR_HOST_DOMAIN]/...`); gate `restoreSampleData` (`SettingsDataAndAccountGroups.kt:854`) behind `BuildConfig.DEBUG` or non-prod demo guard; retire confusing legacy Room JSON Restore dialog in Settings.

### Task D2 — Universal Hindi PDF Engine & Indian Currency Formatting Sweep (~24 files)
- Create a shared `PdfTypographyAndMoneyHelper` loading `res/font/noto_sans_devanagari.ttf` and `formatIndianRupees` (2-2-3 lakh/crore grouping) + IST `DD MMM YYYY`.
- Upgrade **all 20 PDF generators** currently missing `noto_sans_devanagari.ttf` and all **6 money PDF generators** (`FeeAndStudentPdfGenerator`, `CertificatesAndCashBookPdfGenerator`, `SalaryPdfGenerator`, `ExamsStockTransportPdfGenerator`, `SessionPromotionAndImportPdfGenerator`, `StudentAdmissionFormPdfGenerator`) with zero raw `"₹$amount"` strings.
- Add Robolectric golden PDF verification tests covering Devanagari text + ₹1,25,000 grouping across all generators.

### Task D3 — Firestore Scale & Cost Hardening: Bounded Queries & Session Scoping (~20 files)
- Scope eager `schools/{S}/marks` and `schools/{S}/students` listeners to active session/status; eliminate multi-school unbounded `marks` listeners in `SchoolsCloudRepository.kt:104-116` (replace with lightweight pending-count query or on-demand school fetch).
- Paginate/window unbounded listeners: `feeReceipts` (active session + paginated older), `cashBookEntries` (monthly balance snapshots + active month/quarter), `classDiaryEntries` (rolling 60 days), `salaryMonthlyRecords` (active FY), `teacherLeaves`/`substitutions` (current session), `birthdayWishes` (current year), `admissionEnquiries` (active/recent 90 days), `gatePasses`/`visitorEntries` (last 30 days + load more), `libraryBooks`/`libraryLoans` (paginated `limit(100)` + `startAfter`).
- Add photo compression cap (`<= 40 KB` JPEG thumbnail or Cloud Storage prep) so student/bill Base64 blobs don't balloon snapshot bandwidth.

### Task D4 — Financial Depth & Reconciliation (Fees, Cash Book & Salary) (~22 files)
- **Fix RC-1 (Salary ↔ Cash Book drift):** Write anonymized monthly/payout summary voucher into `cashBookEntries` on salary payment so Owner & Accountant Cash Book balances always match!
- **Fix RC-2, RC-3, RC-4, RC-7:** Add **Contra entries** (Cash-to-Bank / Bank-to-Cash) + **Monthly Opening/Closing Balance Snapshots** + **Strict Closed-Day Edit Guard** + optional **Stock-In Purchase → Cash Book** posting + **Staff Library Fine → Cash Book** posting.
- **High-demand school features:** 4-up **Fee Demand Slip / Challan PDF**, **Fee Head-wise & Cashier Handover Report + Tally/CA CSV Export**, **Cheque clearance/bounce + Split Payment Mode**, **Payment Voucher PDF**, **Bank NEFT/IMPS Salary Payout CSV**, and **Non-Teaching Staff Salary support**.

### Task D5 — Academic & Exam Depth (Marks, Report Cards, Attendance & Timetable) (~22 files)
- **Tabulation Register / Class Broadsheet PDF & CSV** (mandatory Indian school exam register) + **Blank Award List PDF**.
- **Configurable Exam & Grading Structure** (practical+theory split, configurable pass % per class group, per-exam Publish & Lock, Result-withhold for fee defaulters, Marksheet-vs-Marks stale sync badge).
- **Attendance Depth:** Full-term aggregation across mid-month section transfers (RC-11), consecutive-absentee (3+ days) alert list, student search inside large marking lists, and Classroom-vs-Bus attendance mismatch banner.
- **Timetable & Curriculum Depth:** Master Wall-Chart Timetable PDF, room/lab clash check, section-wise curriculum pace tracking, and copy curriculum plans on Session Promotion.

### Task D6 — Student Lifecycle, Promotion Continuity, Bulk Upsert & Backup Restore (~20 files)
- **Fix RC-10 (Session Promotion Continuity):** Atomically carry forward `guardianUids` (`childSummaries`), `studentInfo` (PEN/APAAR), `studentDocuments`, `consentRecords`, and `studentAuthorizedPickups` onto promoted students!
- **Fix RC-8, RC-13, RC-14:** Server-verified orphan check before student/school delete; guaranteed pre-fetch of ALL collections (incl. Library, Curriculum, StudentInfo, Documents, DPDP, FeePolicy) during **Cloud ZIP Export** + **Guided Cloud ZIP Restore (Dry-Run Preview + Commit)**.
- **Student & Import Depth:** Alphabetical **Roll Number Auto-Generator**, **Bulk Import Upsert mode** (update existing students by AdmNo) + **Post-Import Rollback**, **Bulk Teacher CSV Import**, **Admission Register (SR Register) PDF**, and **Income Tax 80C Fee Paid Certificate + TC Register Counterfoil PDF**.

### Task D7 — Parent & Driver Contract v1.1 + Companion Hubs (~20 files)
- **Fix PC-2 / DC-1 (Critical):** Separate Morning & Evening `childBusStatus` doc IDs (`{childKey}_{yyyyMMdd}_{M|E}`) + allow linked `DRIVER` or `HELPER` to co-mark boarding during the same trip (DC-5) + raise `busSummaries.childKeys` cap from `60` to `120` (DC-2).
- **Additive Parent `childSummaries` upgrades:** Co-scholastic/remarks/promoted-to in `results[]`, receipt line-item summary + school UPI ID in `fees`, term attendance summary, subject-wise exam date-sheet (`upcomingExams[]`), recent gate passes, opt-in `shareWithParent` positive remarks, and `admNo` for digital ID card.
- **Main App Adoption Tools:** School-wide **Parent Linking & Adoption Hub** (filter unlinked students, adoption %, bulk code generation, **Printable QR Invite Slips PDF**), **Map/GPS "Capture Stop Location"**, and `busLive` delay/breakdown status codes.

### Task D8 — Campus Operations & Staff Depth (Library, Stock, Gate, Enquiry, Notices, Leave) (~20 files)
- **Enquiry Depth:** Atomic enquiry-to-student conversion `WriteBatch`, call-log timeline per lead, class seat quota & waitlist, prospectus/registration fee receipt link, CSV export.
- **Library & Stock Depth:** Camera Barcode/ISBN scanner (`ML Kit` on-device) + Printable Accession Barcode PDF, book reservation queue, Stock Purchase Order (PO)/GRN PDF & Supplier Payables ledger.
- **Gate & Staff Depth:** Security Guard Role Preset, Visitor Badge Slip print + returning-visitor auto-fill, **Annual Leave Quota & Balance Tracker (CL/SL/EL)**, Unified Non-Teaching Staff Registry + Staff Service Documents, **Official Printable Circular PDF** & WhatsApp Notice Broadcast Queue, and **Diary Multi-Section Post + Principal Daily Diary Compliance Dashboard**.

### Task D9 — Local Reminders, Global Search, Multi-Branch Dashboard & Self-Serve Transport Billing (~18 files)
- **Zero-Cost Background Reminders (`WorkManager`):** Local scheduled daily digests for Vehicle Document Expiry (30/15/7 days), Enquiry Follow-ups Due Today, Today's Birthdays, DPDP Data Request SLAs, and 30-day Backup Overdue.
- **Home & Multi-School Polish:** **Global Universal Search** on Home (instant lookup for any Student / Receipt No. / Teacher), **One-Tap Principal End-of-Day Briefing**, **Multi-Branch Executive KPI Dashboard**, and lightweight pre-aggregated daily counter doc to cut Home cold-start reads.
- **Monetization & Onboarding:** Guided 3-step First-Run School Setup Wizard, Google Play Billing SKUs for Transport Plan slots (replacing manual Console activation), and DPDP one-tap **Student Access-Copy Data Export Bundle**.
