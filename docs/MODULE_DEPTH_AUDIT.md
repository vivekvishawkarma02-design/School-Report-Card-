# Main App — Production Module Depth Audit (AUDIT-M1)

> **Date:** 2026-12-15 | **Mode:** Strictly Read-Only Documentation Audit (0 code, rules, test, or dependency changes)
> **Scope:** All **31 core modules** (plus integrated sub-modules: Student Documents, Co-Scholastic, Marks CSV Import, App Lock, Ads/Monetization, Transport Plan, Offline Sync) of `com.vivek.schoolreportcard` (`com.example`), evaluated against **18 production-depth criteria** (`31 × 18 = 558` verified cells).
> **Codebase Snapshot:** 66 domain files, 41 cloud repositories + 4 local Room/DataStore files, 30 util/PDF files, 51 navigation routes, 119 JVM/Robolectric test files, `firestore.rules` = `137,658 B` (`213,566 B` stripped AST).

---

## 1. Executive Scorecard

| Metric | Verified Result |
|---|---|
| Modules audited | **31** (558 checklist evaluations) |
| Checklist breakdown | **249 Yes (44.6%)** · **211 Partial (37.8%)** · **71 No (12.7%)** · **27 N/A (4.8%)** |
| Production `TODO` / `FIXME` / `HACK` / stubs | **0 comment markers**; **11 concrete unfinished/placeholder/legacy/manual items** (`docs/audit/UNFINISHED_CODE.md`) |
| UI vs `firestore.rules` permission mismatches | **9 verified mismatches** (3 High, 5 Medium, 1 Low — `docs/audit/PERMISSION_MATRIX.md`) |
| PDF Hindi font coverage (`noto_sans_devanagari.ttf`) | **Only 2 of 22 PDF generators** (`PdfReportGenerator`, `IdCardPdfGenerator`); **20 missing** |
| PDF Indian ₹ lakh/crore grouping coverage | **0 of 6 money PDF generators** (78 raw `"₹"` strings across 6 generators) |
| Firestore Rules AST headroom | **`213,566 B` stripped AST** — **only `1,434 B` left** below `215,000 B` soft guard (`16,434 B` below script guard; `42,434 B` below 256 KB hard limit) |
| Release-blocking placeholder | **`LegalConfig.kt:12-14`** still has `"https://[YOUR_HOST_DOMAIN]/..."` URLs |

---

## 2. Audit Document Index

| Document | Contents |
|---|---|
| [`docs/audit/GROUP1_STUDENTS_ENQUIRY_ATTENDANCE.md`](audit/GROUP1_STUDENTS_ENQUIRY_ATTENDANCE.md) | Modules 1–5: Students/Register/Profile/Docs, Admissions/Enquiry, Attendance (Student+Teacher), Session Promotion, Bulk Import |
| [`docs/audit/GROUP2_ACADEMICS_EXAMS_TIMETABLE.md`](audit/GROUP2_ACADEMICS_EXAMS_TIMETABLE.md) | Modules 6–9: Exams/Marks/Pending, Marksheet/Report Card/Result Analysis/Co-Scholastic, Timetable/Periods, Curriculum Tracker |
| [`docs/audit/GROUP3_COMMUNICATION_CERTIFICATES.md`](audit/GROUP3_COMMUNICATION_CERTIFICATES.md) | Modules 10–14: Class Diary/Homework, Remarks & PTM, Birthdays, Certificates/ID Cards/Signatures, Notices/Communication/Reminders |
| [`docs/audit/GROUP4_FINANCE_SALARY.md`](audit/GROUP4_FINANCE_SALARY.md) | Modules 15–17: Fees (all tabs & policy), Cash Book, Salary |
| [`docs/audit/GROUP5_STAFF_CAMPUS_TRANSPORT.md`](audit/GROUP5_STAFF_CAMPUS_TRANSPORT.md) | Modules 18–23: Teachers/Members/Roles, Leave & Substitutions/Workload, Library, Inventory/Stock, Gate Pass/Visitors, Transport |
| [`docs/audit/GROUP6_PLATFORM_BRIDGES_GOVERNANCE.md`](audit/GROUP6_PLATFORM_BRIDGES_GOVERNANCE.md) | Modules 24–31: Backup/UDISE, Schools/Multi-School, Plan/Subscription/Ads, Privacy/DPDP, Settings/App Lock, Parent-Link, Auth/Onboarding, Dashboard/Home |
| [`docs/audit/PERMISSION_MATRIX.md`](audit/PERMISSION_MATRIX.md) | Full 31-module Role × UI vs `firestore.rules` matrix + 9 verified mismatches (`PM-1..PM-9`) |
| [`docs/audit/UNFINISHED_CODE.md`](audit/UNFINISHED_CODE.md) | Placeholder URLs, live sample seeder, legacy Room restore, deprecated helpers & manual workflows (`UC-1..UC-11`) |
| [`docs/audit/RECONCILIATION_CHECKS.md`](audit/RECONCILIATION_CHECKS.md) | 15 financial, lifecycle, attendance, and backup reconciliation audits (`RC-1..RC-15`) |
| [`docs/audit/PARENT_DRIVER_CONTRACT_GAPS.md`](audit/PARENT_DRIVER_CONTRACT_GAPS.md) | Parent App (`PC-1..PC-11`) and Driver/Transport App (`DC-1..DC-7`) contract gap analysis |
| [`docs/audit/PROPOSED_TASK_SPLIT.md`](audit/PROPOSED_TASK_SPLIT.md) | Rules AST slimming blueprint (~15–22 KB savings) + 9-task roadmap (`D1..D9`, `<= 25` files/task) |

---

## 3. Master Summary Table — All 31 Modules (18 Criteria Each)

> **Daily-Use Priority:** `P1` = Every school, every day (top 10 highest-traffic modules); `P2` = Weekly / Monthly core school workflow; `P3` = Term / Annual / Governance / Specialized module.
> **Effort to Production Depth:** `S` = Small (1–3 days); `M` = Medium (4–7 days); `L` = Large (1–2 weeks).

| # | Module | Group | Yes | Partial | No | N/A | Daily-Use Priority | Risk | Effort | Top Verified Gap |
|---:|---|---|---:|---:|---:|---:|---|---|---|---|
| 1 | **Students / Register / Profile / Docs** | G1 | 0 | 16 | 2 | 0 | **P1 (#1)** | **HIGH** | **L** | Unbounded eager listener w/ 220 KB Base64 photos; non-Owner delete rule (`PM-2`); no hard-delete orphan check for lazy modules (`RC-8`) |
| 2 | **Admissions / Enquiry** | G1 | 2 | 11 | 4 | 1 | **P2** | MED | **M** | Unbounded eager listener; non-atomic convert-to-student; no call log, seat quota, or registration fee link |
| 3 | **Attendance (Student + Teacher)** | G1 | 8 | 9 | 1 | 0 | **P1 (#2)** | MED | **M** | Teacher over-broad read rule (`PM-5`); missing Hindi PDF font; mid-month section transfer split (`RC-11`); no consecutive-absent alert |
| 4 | **Session Promotion** | G1 | 8 | 8 | 2 | 0 | **P3** | **HIGH** | **L** | New student doc IDs sever Parent links (`childSummaries`), `studentInfo`, `studentDocuments`, `consentRecords` on rollover (`RC-10`, `PC-1`) |
| 5 | **Bulk Import (Students + Marks)** | G1 | 7 | 9 | 1 | 1 | **P3** | MED | **M** | No Upsert ("update by AdmNo") mode; no post-import rollback; no bulk Teacher/Opening-Dues/Transport import |
| 6 | **Exams / Marks / Pending Marks** | G2 | 6 | 9 | 3 | 0 | **P1 (#5)** | **CRITICAL** | **L** | #1 Firestore cost bomb: unbounded eager `marks` listener across ALL sessions & ALL schools (`SchoolsCloudRepository:116`); Teacher read leak (`PM-6`); fixed 6-bucket exam model |
| 7 | **Marksheet / Report Card / Analysis** | G2 | 7 | 10 | 1 | 0 | **P1 (#6)** | MED | **M** | Missing Tabulation Register/Broadsheet PDF+CSV; Register/Analysis PDFs lack Hindi font; Teacher read leak on `coScholastic`/`termInfo` (`PM-7`) |
| 8 | **Timetable / Period Structure** | G2 | 12 | 5 | 1 | 0 | **P1 (#8)** | LOW | **S** | Unbounded multi-session `timetableCells`; missing Hindi PDF font; no Master Wall-Chart PDF or room/lab clash detection |
| 9 | **Curriculum Tracker** | G2 | 12 | 4 | 2 | 0 | **P2** | LOW | **S** | Class-level only (no Section A vs B pace); missing Hindi PDF font; not copied during Session Promotion |
| 10 | **Class Diary / Homework** | G3 | 7 | 7 | 4 | 0 | **P1 (#7)** | MED | **M** | Unbounded eager `classDiaryEntries` across all year; missing Hindi PDF font; no multi-section broadcast, attachments, or Principal compliance view |
| 11 | **Remarks & PTM** | G3 | 3 | 11 | 4 | 0 | **P2** | **HIGH** | **M** | **Teacher cross-class write leak (`PM-3`, `firestore.rules:337`)**; eager unbounded `parentMeetings`; missing Hindi PDF font; no opt-in Parent-visible remarks |
| 12 | **Birthdays** | G3 | 10 | 5 | 2 | 1 | **P2** | LOW | **S** | Eager unbounded `birthdayWishes` across years; missing Hindi PDF font; no greeting poster or morning reminder |
| 13 | **Certificates / ID Cards / Signatures** | G3 | 9 | 7 | 2 | 0 | **P2** | MED | **M** | TC/Bonafide PDFs lack Hindi font; missing IT 80C Fee Paid Certificate, TC Counterfoil Register PDF, and UDISE/PEN fields on TC |
| 14 | **Notices / Communication / Reminders** | G3 | 4 | 11 | 3 | 0 | **P1 (#9)** | **HIGH** | **M** | **`schoolNotices` tied to `fees` permission (`PM-4`)**; zero push/FCM/WorkManager reminders; no printable Circular PDF or general WhatsApp queue |
| 15 | **Fees (Policy, Collect, Register, Dues)** | G4 | 8 | 7 | 3 | 0 | **P1 (#3)** | **CRITICAL** | **L** | **Hardcoded 20% concession rule (`PM-1`)**; unbounded all-year `feeReceipts` listener; 34 raw ₹ + missing Hindi font in PDFs; no Demand Slips, Cheque Bounce, Split Mode, or Tally CSV |
| 16 | **Cash Book** | G4 | 7 | 4 | 6 | 1 | **P1 (#4)** | **CRITICAL** | **L** | **Owner vs Accountant closing balance drift on paid salaries (`RC-1`)**; unbounded all-history entries w/ 260 KB bill photos; no Contra (Bank Deposit) entries; no closed-day lock (`RC-7`); missing Hindi PDF font + 14 raw ₹ |
| 17 | **Salary** | G4 | 7 | 7 | 3 | 1 | **P2** | **HIGH** | **M** | In-memory Cash Book merge bug (`RC-1`); unbounded all-year `salaryMonthlyRecords`; missing Hindi PDF font + 14 raw ₹; awkward non-teaching staff payroll; no NEFT Bank CSV |
| 18 | **Teachers / Staff / Members / Roles** | G5 | 10 | 5 | 2 | 1 | **P2** | MED | **M** | Non-Owner teacher hard-delete rule (`PM-8`); no Non-Teaching Staff registry or Service Book; no bulk Teacher CSV import |
| 19 | **Leave & Substitutions / Workload** | G5 | 8 | 6 | 3 | 1 | **P2** | MED | **M** | Unbounded all-year `teacherLeaves` & `substitutions`; non-Owner delete of approved leaves (`PM-9`); no annual CL/SL/EL quota tracker; missing Hindi PDF font |
| 20 | **Library** | G5 | 11 | 6 | 1 | 0 | **P2** | LOW | **M** | Unbounded one-shot `fetchBooks`/`fetchLoans`; **staff fines never post to Cash Book (`RC-4`)**; missing Hindi PDF font & ISBN barcode scanner |
| 21 | **Inventory / Stock** | G5 | 9 | 7 | 2 | 0 | **P2** | MED | **M** | Unbounded `stockTransactions`; **Stock-In supplier purchases don't post to Cash Book (`RC-3`)**; missing Hindi PDF font, PO/GRN, Supplier Payables, Fixed Assets |
| 22 | **Gate Pass / Visitors** | G5 | 8 | 5 | 5 | 0 | **P2** | MED | **M** | Unbounded `gatePasses`/`visitorEntries`; zero instant parent pickup alert; not visible in Parent App (`PC-7`); missing Hindi PDF font & Security Guard role preset |
| 23 | **Transport (Routes, Buses, Driver Link)** | G5 | 11 | 6 | 1 | 0 | **P1 (#10)** | **HIGH** | **L** | **Morning+Evening `childBusStatus` doc ID collision (`PC-2`/`DC-1`)**; 60-student bus cap (`DC-2`); manual Console transport plan (`UC-9`); missing Hindi PDF font + 13 raw ₹; no GPS stop capture |
| 24 | **Backup / Export / UDISE+ Export** | G6 | 9 | 7 | 1 | 1 | **P3** | **HIGH** | **M** | **Silent incomplete ZIP backup if lazy modules unloaded + omits M4–M6 collections (`RC-14`)**; **no Cloud ZIP Restore workflow (`UC-11`)** |
| 25 | **Schools Management / Multi-School** | G6 | 9 | 6 | 2 | 1 | **P3** | MED | **M** | Multi-school pending marks attaches unbounded listeners on every branch; school delete leaves orphan subcollections (`RC-13`); no Multi-Branch Executive Dashboard |
| 26 | **Plan / Subscription & Ads** | G6 | 10 | 3 | 1 | 4 | **P3** | LOW | **S** | Transport Plan lacks self-serve Play Billing SKUs (`UC-9`); 2 `@Deprecated` ads fields (`UC-6`); no GST billing info |
| 27 | **Privacy / DPDP** | G6 | 10 | 4 | 4 | 0 | **P3** | **CRITICAL** | **S** | **Placeholder URLs `"https://[YOUR_HOST_DOMAIN]/..."` in `LegalConfig.kt:12-14` (`UC-1`)**; no one-tap DPDP `ACCESS_COPY` student data export bundle |
| 28 | **Settings & App Lock** | G6 | 10 | 3 | 1 | 4 | **P2** | MED | **S** | Exposes live sample-student seeder (`UC-2`) and confusing legacy Room JSON Restore dialog (`UC-4`) in production Settings |
| 29 | **Parent-Link / Summaries Publishing** | G6 | 10 | 7 | 1 | 0 | **P2** | **HIGH** | **M** | Session Promotion breaks parent links (`PC-1`); no school-wide Parent Adoption Hub or bulk QR Invite Slips PDF |
| 30 | **Auth / Onboarding / Org Join** | G6 | 9 | 2 | 1 | 6 | **P3** | LOW | **S** | Broken `LegalConfig.kt` legal links (`UC-1`); no 3-step first-run Principal onboarding wizard; Google Sign-In only |
| 31 | **Dashboard / Home (Today)** | G6 | 8 | 4 | 2 | 4 | **P1 (#1a)** | MED | **M** | Triggers ~18 eager unbounded listeners on cold launch; lazy badges show 0 until visited; no Global Universal Student/Receipt Search on Home |
| | **TOTAL (31 Modules × 18 Criteria)** | **G1–G6** | **249** | **211** | **71** | **27** | **10 P1 · 13 P2 · 8 P3** | — | — | **9 tasks (`D1..D9`) in [`PROPOSED_TASK_SPLIT.md`](audit/PROPOSED_TASK_SPLIT.md)** |
