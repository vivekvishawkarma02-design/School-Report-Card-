# Module Depth Audit — Group 3: Class Diary, Remarks & PTM, Birthdays, Certificates/ID Cards & Notices

> **Audit Scope:** Read-only code inspection of `com.example` (`com.vivek.schoolreportcard`).
> **Status Legend:** `Yes` = Production-depth implementation; `Partial` = Implemented with verified gaps; `No` = Missing; `N/A` = Not applicable.

---

## 10. Class Diary / Homework

**Primary Code:** `ClassDiaryScreen.kt`, `ClassDiaryEntryDialog.kt`, `DiaryAndBirthdayModels.kt`, `DiaryAndBirthdaysRepository.kt`, `DiaryAndBirthdayViewModelExtensions.kt`, `DiaryAndBirthdayPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Partial** | Create/Edit/Delete daily classwork & homework entries (`ClassDiaryScreen.kt`, `DiaryAndBirthdaysRepository.kt`). Delete is immediate (no soft-delete/undo). |
| 2 | Search & filters | **Partial** | Filter by class, section, date, subject (`ClassDiaryScreen.kt`). Missing keyword search across past homework text and missing date-range / "with upcoming due date" filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | **Unbounded listeners:** `DiaryAndBirthdaysRepository.kt:196,218` attaches an unbounded `classDiaryEntries` listener (eager for class teachers!) across ALL dates/sessions, plus unbounded `classDiaryHistory` when opened! |
| 4 | Input validation | **Yes** | Required class, section, date, subject, non-empty text, due date format, PII scrubbing before WhatsApp/Parent publish (`WhatsAppPrivacySanitizer`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Properly checks `f.role != 'TEACHER'` in `firestore.rules:325` (`r5`) so Teachers can only post diary entries for their assigned class-teacher or subject sections! Matches `ClassDiaryAccessEvaluator`. |
| 6 | History / audit trail | **Yes** | Append-only `classDiaryHistory` logs edits + org `auditLog` (`targetType = 'classDiary'`). |
| 7 | Reports & summaries | **Partial** | Weekly class diary sheet (`DiaryAndBirthdayPdfGenerator.kt`). Missing "Diary compliance report" (which classes/teachers did NOT post homework today — top Principal ask!). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | Weekly PDF (`DiaryAndBirthdayPdfGenerator.kt`) + WhatsApp share; **PDF generator does NOT load `noto_sans_devanagari.ttf`**. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp share per day/class (`WhatsAppIntentLauncher.kt`). No automated push notification to parents when homework is posted. |
| 10 | Parent-app visibility (`childSummaries`) | **Yes** | M17 raised cap to **60** recent diary entries with `kind` (`HOMEWORK`/`NOTE`), `subject`, `dueDate`, `shortText` (`<= 200` chars) (`PARENT_DATA_CONTRACT_V1.md:102,168`). **Gap:** No attachment support (worksheet photos / PDF links) and `shortText` truncates detailed homework at 200 chars. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Firestore local queue works offline; no conflict detection in `OfflineSyncEngine`. |
| 12 | Bulk operations | **No** | Cannot copy one homework post across multiple sections (e.g., Class 5A, 5B, 5C taught by same subject teacher) in a single action. |
| 13 | Edge cases | **Partial** | Scoped by `(schoolId, className, section, date)`. **Gap:** Diary text not linked to Curriculum chapters; no holiday-date warning when posting homework. |
| 14 | Data integrity | **Yes** | Triggers `ChildSummaryPublisher` for the target class-section; `firestore.rules:1664` validates schema & scope. |
| 15 | Test coverage & untested risks | **Yes** | `DiaryAndBirthdayTest.kt`, `ParentSummaryM8UnitTest.kt`, `M17ParentDataExpansionTest.kt`. |
| 16 | Performance & Firestore cost risks | **No** | Unbounded `classDiaryEntries` listener across full academic year (15 sections × 200 days × 4 subjects = **12,000 docs/year**) without a rolling 30/60-day query window! |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Worksheet/photo/PDF attachments on homework; (b) Multi-section broadcast (post once to 5A + 5B + 5C); (c) Daily Teacher Diary Submission Compliance dashboard for Principal; (d) Homework completion check-off per student; (e) Parent acknowledgement ("Seen"). |

---

## 11. Remarks & PTM

**Primary Code:** `RemarksAndPtmScreen.kt`, `StudentRemarkDialog.kt`, `PtmScheduleDialog.kt`, `RemarksPtmGateModels.kt`, `RemarksPtmGateRepository.kt`, `RemarksPtmGateViewModelExtensions.kt`, `RemarksPtmGatePdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Partial** | Full CRUD for student remarks (positive/concern/discipline/academic) and PTM schedules + attendance/notes (`RemarksAndPtmScreen.kt`, `RemarksPtmGateRepository.kt`). No soft-delete/undo. |
| 2 | Search & filters | **Partial** | Filter remarks by student/class/category and PTM by status/date (`RemarksAndPtmScreen.kt`). Missing keyword search across remark/PTM notes and date-range filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | `parentMeetings` is **eagerly observed and unbounded** (`RemarksPtmGateRepository.kt`); `studentRemarks` is lazy-loaded (`ModuleDemandRegistry.kt`) but **unbounded** across all sessions when opened. |
| 4 | Input validation | **Yes** | Required student/category/note, valid PTM date/time/scope (`ALL` vs class-section), length caps in `firestore.rules:1705-1765`. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Partial** | **Mismatch:** `firestore.rules:335-338` (`r6`) grants write on `studentRemarks` and `parentMeetings` (class-scoped) if `q(e,'studentRemarks')` WITHOUT checking `e0(e)` (`role != 'TEACHER'`). Because Teacher preset has `studentRemarks: edit` (`ROLE_PERMISSION_MATRIX.md:17`), rules allow a Teacher to write remarks/PTMs for **ANY class** in the school, whereas the UI restricts Teachers to their assigned sections! |
| 6 | History / audit trail | **Partial** | Tracks creator/updater UID & timestamps + org `auditLog` (`studentRemark`/`parentMeeting`). No edit-diff history when a disciplinary remark is modified. |
| 7 | Reports & summaries | **Partial** | Student remark history + PTM register PDF (`RemarksPtmGatePdfGenerator.kt`). Missing class-wise PTM parent turnout % report and repeat-discipline student escalation summary. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `RemarksPtmGatePdfGenerator.kt` prints remark & PTM PDFs, **but does NOT load `noto_sans_devanagari.ttf`**. WhatsApp invite supported for PTM. No CSV export. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp PTM invite (`WhatsAppIntentLauncher.kt`). No automated PTM reminder or instant parent alert for urgent discipline/appreciation remarks. |
| 10 | Parent-app visibility (`childSummaries`) | **Partial** | M17 publishes upcoming PTM dates in `calendar[]` (`kind = "PTM"`, no attendee PII, `PARENT_DATA_CONTRACT_V1.md:167`). **Missing:** No opt-in **"Share with Parent" remarks** (e.g., positive appreciation badges or parent-facing PTM action points — all remarks are strictly internal today). |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Firestore offline queue works; no conflict detection in `OfflineSyncEngine`. |
| 12 | Bulk operations | **No** | No bulk PTM attendance marking (quick check-list of all parents in a class) and no bulk appreciation remark (e.g., "100% Attendance Award" to 15 students). |
| 13 | Edge cases | **Partial** | Supports whole-school (`ALL`) vs class-section PTMs. **Gap:** No parent-booked time slots to prevent queues on PTM day; no follow-up action-item due date tracking. |
| 14 | Data integrity | **Partial** | Deleting a student via `deleteStudent` does not clean up `studentRemarks`. |
| 15 | Test coverage & untested risks | **Yes** | `RemarksPtmAndGateTest.kt`, `M17ParentDataExpansionTest.kt`. |
| 16 | Performance & Firestore cost risks | **No** | Eager unbounded `parentMeetings` listener + unbounded `studentRemarks` listener when opened. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Opt-in "Shareable with Parent" flag for positive remarks & PTM minutes; (b) PTM time-slot booking & parent attendance signature sheet PDF; (c) Action-item follow-up tracker with due dates; (d) Student behaviour/merit points ledger. |

---

## 12. Birthdays

**Primary Code:** `BirthdaysScreen.kt`, `DiaryAndBirthdayModels.kt`, `DiaryAndBirthdaysRepository.kt`, `DiaryAndBirthdayViewModelExtensions.kt`, `DiaryAndBirthdayPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Auto-derives birthdays from Student & Teacher `dob` fields; customizable bilingual English/Hindi wish templates (`schoolBirthdayConfigs`, `firestore.rules:1088`) and wish-sent log (`birthdayWishes`). |
| 2 | Search & filters | **Partial** | Today / Upcoming 7 days / This Month tabs + Student/Staff toggle (`BirthdaysScreen.kt`). Missing month picker (view any month) and class filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `birthdayWishes` (`DiaryAndBirthdaysRepository.kt:147`) is an **eager unbounded listener** across all years! |
| 4 | Input validation | **Yes** | Parses multiple Indian DOB formats safely; validates template length (`<= 600` chars, `firestore.rules:1088`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Read/wish access aligned with `firestore.rules:1690`; template config gated appropriately. |
| 6 | History / audit trail | **Yes** | `birthdayWishes` records who wished whom and when (prevents duplicate wishes by two staff members). |
| 7 | Reports & summaries | **Yes** | Today/week/month birthday list + printable monthly birthday calendar PDF (`DiaryAndBirthdayPdfGenerator.kt`). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | One-tap WhatsApp wish launch + printable PDF (`DiaryAndBirthdayPdfGenerator.kt`), **but PDF generator does NOT load `noto_sans_devanagari.ttf`**. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp wish per birthday. No daily morning local notification to Principal/Class Teacher summarizing today's birthdays. |
| 10 | Parent-app visibility | **N/A** | Not part of `childSummaries` (optional nice-to-have greeting banner on child's birthday). |
| 11 | Offline behaviour & sync conflict handling | **Yes** | Works offline from cached students/teachers; wish logs sync when online. |
| 12 | Bulk operations | **No** | No sequential "Wish All Today" WhatsApp queue (like Fee Send Queue). |
| 13 | Edge cases | **Yes** | Handles Feb 29 leap-year birthdays, excludes `LEFT`/`ARCHIVED` students and inactive teachers (`DiaryAndBirthdayModels.kt`). |
| 14 | Data integrity | **Yes** | Derived from authoritative `StudentEntity.dob` / `TeacherProfile.dob`. |
| 15 | Test coverage & untested risks | **Yes** | `DiaryAndBirthdayTest.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | `birthdayWishes` listener (`DiaryAndBirthdaysRepository.kt:147`) is eager & unbounded across years (should filter to current year/month). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Branded shareable Birthday Greeting Card image/poster (with school logo + child photo for WhatsApp); (b) Daily morning notification digest; (c) Sequential "Wish All" queue. |

---

## 13. Certificates / ID Cards / Signatures

**Primary Code:** `CertificatesScreen.kt`, `CertificateIssueDialog.kt`, `IdCardsScreen.kt`, `SignaturesScreen.kt`, `CertificatesCashBookEnquiryModels.kt`, `CertificatesCashBookEnquiryRepository.kt`, `CertificatesAndCashBookPdfGenerator.kt`, `IdCardPdfGenerator.kt`, `SignatureSealModels.kt`, `SignatureSealRepository.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Issue & Cancel (never hard-delete, `firestore.rules:1473`) for TC, Bonafide, and Character certificates with sequential numbering (`schoolCertificates`); Owner-only CRUD for Principal/Class Teacher/Seal signatures (`SignaturesScreen.kt`); Student & Staff ID Card generator (`IdCardsScreen.kt`). |
| 2 | Search & filters | **Partial** | Filter certificates by type (TC/Bonafide/Character), status (Issued/Cancelled), student search (`CertificatesScreen.kt`); class/section filter in `IdCardsScreen.kt`. Missing issue-date range filter in certificate register. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `schoolCertificates` is lazy-loaded (`ModuleDemandRegistry.kt`) but **unbounded** across all sessions when opened. |
| 4 | Input validation | **Yes** | Validates sequential certificate numbers, required leaving reason/conduct/dates for TC, cancel reason (`<= 300` chars), signature image size limits (`firestore.rules:1454-1464`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | **Strictly matched:** TC issue/cancel is **Owner-only** (`firestore.rules:1466`, `OfficeOpsAccessEvaluator.canIssueTc`); Bonafide/Character allowed for `certificates: edit`; Signatures strictly Owner-only (`ROLE_PERMISSION_MATRIX.md:65,71`). |
| 6 | History / audit trail | **Yes** | Immutable `schoolCertificates` with `CANCELLED` audit trail (`cancelledByUid/Name/Reason`, `reissuedFromCertId`) + org `auditLog`. |
| 7 | Reports & summaries | **Partial** | Certificate register list + counts. Missing official printable **TC Register / Counterfoil Book** (columns: TC No., Adm No., Name, DOB, Class Left, Issue Date, Remarks). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `IdCardPdfGenerator.kt` **DOES load `noto_sans_devanagari.ttf`** (9 refs, supports QR codes, lanyard layouts, front/back, custom fields!). **Gap:** `CertificatesAndCashBookPdfGenerator.kt` does **NOT** load `noto_sans_devanagari.ttf` — Hindi student/father/school names on TCs and Bonafides rely on system fallback fonts! |
| 10 | Parent-app visibility | **No** | Issued Bonafide/Character/TC status and digital ID card are not exposed in `childSummaries` (read-only digital Student ID card in Parent App is a high-value feature). |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp PDF share of issued certificate/ID card. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Device-scoped `deviceNodeCode` prefix reduces offline certificate-number collisions; no conflict banner in `OfflineSyncEngine`. |
| 12 | Bulk operations | **Yes** | Bulk class/school PDF sheet generation for Student & Staff ID Cards (`IdCardsScreen.kt`, `IdCardPdfGenerator.kt`). Missing bulk Bonafide certificate generation (e.g., scholarship batch for a class). |
| 13 | Edge cases | **Yes** | Atomic TC + Leaving lifecycle (`StudentLeavingEngine.kt`), TC cancellation + restoration, re-issue link (`reissuedFromCertId`), school seal & multi-signature print config (`schoolSignaturePrintConfigs`). Missing **Study Certificate / Fee Paid Certificate (for IT 80C) / DOB Certificate / Migration / Provisional Certificate** templates. |
| 14 | Data integrity | **Yes** | Cancelling a TC via `StudentLeavingRepository.executeCancelTcPlan` atomically updates both certificate and student status; checks fee/library clearance before TC issuance. |
| 15 | Test coverage & untested risks | **Yes** | `CertificatesCashBookEnquiryDomainAndAccessTest.kt`, `CertificatesAndCashBookPdfRobolectricTest.kt`, `IdCardsUpgradeQ1cTest.kt`, `SignaturesAndSealTest.kt`, `StudentLifecycleAndLeavingM7Test.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | Unbounded `schoolCertificates` listener when opened; Base64 signatures cached on load. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Fee Paid Certificate (Income Tax Section 80C)** auto-summed from student's annual `feeReceipts`; (b) Printable **TC Register / Counterfoil** PDF & CSV; (c) State-board / CBSE TC format fields (UDISE code, PEN/APAAR ID, subjects studied, working days attended, caste/nationality); (d) QR verification code on TC/Bonafide; (e) Study / DOB / Leaving / Experience (Staff) certificates. |

---

## 14. Notices / Communication / Reminders

**Primary Code:** `SchoolNoticesScreen.kt`, `FeeSendQueueTab.kt`, `FeeReportsAndQueueTab.kt`, `FeeModels.kt`, `FeesRepository.kt`, `WhatsAppIntentLauncher.kt`, `WhatsAppPrivacySanitizer.kt`, `ParentSummaryPublisher.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Partial** | Create/Edit/Delete `schoolNotices` (title, body, target class/all, pinned flag, expiry date) in `SchoolNoticesScreen.kt` / `FeesRepository.kt`. No soft-delete/undo or scheduled future publish date. |
| 2 | Search & filters | **Partial** | Active vs expired notices, pinned-first sorting (`SchoolNoticesScreen.kt`). Missing search bar, category filter (Academic/Holiday/Fee/Urgent), and target-class filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `feeMessageSentLogs` is paginated (200 + `startAfter`, `CollectionQueryLimits.kt`). `schoolNotices` is lazy-loaded (`ModuleDemandRegistry.kt`) but **unbounded** across all years when opened. |
| 4 | Input validation | **Yes** | Required title/body, length caps (`firestore.rules:1128`), `WhatsAppPrivacySanitizer` strips Aadhaar/PAN/phone leaks before external share or parent summary publish. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **No** | **Permission Mismatch:** `firestore.rules:1023,1237` maps `schoolNotices` strictly to the **`fees`** module! This means Academic Staff, Principals/Office Operators with `classDiary`/`students`/`settings` edit (but `fees: none`), and Teachers CANNOT view or post general school notices (`SchoolNoticesScreen.kt`). Notices need their own module/rule or broader academic read+staff publish scope. |
| 6 | History / audit trail | **Partial** | `feeMessageSentLogs` logs sent WhatsApp fee reminders; `schoolNotices` logs `auditLog` (`targetType = 'feeNotice'`). No delivery/read receipt tracking per parent. |
| 7 | Reports & summaries | **Partial** | Fee Send Queue sent/pending counts (`FeeReportsAndQueueTab.kt`). No notice reach / communication log summary report. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | Manual WhatsApp launch (`WhatsAppIntentLauncher.kt`) with Hindi/English templates. No printable **Notice Board Circular PDF** (formatted with school letterhead, date, circular no., and Principal signature!). |
| 9 | Notifications / messages | **No** | **Major Platform Gap:** Zero Firebase Cloud Messaging (`FirebaseMessaging`), zero SMS (`SmsManager`/gateway), zero `WorkManager` scheduled reminders anywhere in the codebase. Every reminder requires a staff member to manually tap through WhatsApp one recipient at a time (`FeeSendQueueTab.kt`). |
| 10 | Parent-app visibility (`childSummaries`) | **Yes** | Publishes up to 10 active notices (pinned first, `shortBody <= 300` chars) to `childSummaries.notices[]` (`PARENT_DATA_CONTRACT_V1.md:103`). **Gap:** `shortBody` truncates long circulars at 300 chars; no attachment/PDF link; no "Read / Acknowledge" button from Parent app. |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Notice writes queue offline; `ChildSummaryPublisher` republishes on notice create/update when online; no conflict notice in `OfflineSyncEngine`. |
| 12 | Bulk operations | **Partial** | Sequential WhatsApp Send Queue exists for Fee Reminders (`FeeSendQueueTab.kt`), **but NOT for general School Notices** (e.g., holiday/exam circular WhatsApp queue to all parents in a class). |
| 13 | Edge cases | **Partial** | Handles class-specific vs whole-school targeting and expiry dates. **Gap:** Notices are tied to `fees` permission; no staff-only internal announcements channel (separate from parent-facing notices). |
| 14 | Data integrity | **Yes** | `ChildSummaryPublisher` updates linked children's `notices[]` block on publish/edit/delete; `WhatsAppPrivacySanitizer` protects PII. |
| 15 | Test coverage & untested risks | **Partial** | `ParentSummaryM8UnitTest.kt`, `WhatsAppAndBulkImportQ1aTest.kt`, `FeeDomainAndAccessTest.kt`. Untested: `schoolNotices` access for non-`fees` staff roles. |
| 16 | Performance & Firestore cost risks | **Partial** | Publishing a whole-school notice triggers `ChildSummaryPublisher` fan-out writes across all linked students in the school (1 write per linked student; at 1,000 linked students = 1,000 writes per notice!). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Push notifications (FCM) to Parent App & Staff on new notice/homework/fee receipt; (b) Printable official Circular / Notice Board PDF with letterhead & circular number; (c) Dedicated Staff-Only announcements channel; (d) Parent read/acknowledgement tracking; (e) WhatsApp broadcast queue for general notices (not just fee dues); (f) Decoupling `schoolNotices` permission from `fees`. |
