# Module Depth Audit — Group 5: Teachers/Members, Leave/Substitutions, Library, Stock, Gate & Transport

> **Audit Scope:** Read-only code inspection of `com.example` (`com.vivek.schoolreportcard`).
> **Status Legend:** `Yes` = Production-depth implementation; `Partial` = Implemented with verified gaps; `No` = Missing; `N/A` = Not applicable.

---

## 18. Teachers / Staff / Members / Roles

**Primary Code:** `TeachersScreen.kt`, `TeacherProfileSelfScreen.kt`, `MembersAndAccessScreen.kt`, `MemberApprovalAndInviteDialogs.kt`, `RoleTemplatesAndSavedRolesDialogs.kt`, `OrgAccessModels.kt`, `RoleTemplateModels.kt`, `TeachersAndSetupRepository.kt`, `OrgCloudRepository.kt`, `SafeRenameAndDeleteViewModelExtensions.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for teachers (`teachers`), class/subject assignments (`classAssignments`), member approvals (`joinRequests`), invite codes (`inviteCodes`), custom saved roles (`savedRoles`), self-editable teacher profile (`TeacherProfileSelfScreen.kt`), and ownership transfer (`OrgCloudRepository.kt`). Teacher deactivate (`active = false`) acts as soft-delete. |
| 2 | Search & filters | **Yes** | Filter members by role (including M13 `DRIVER`/`HELPER` Transport filter) and status (`MembersAndAccessScreen.kt`); search teachers by name/subject (`TeachersScreen.kt`). Missing subject/qualification filter and unlinked-teacher filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Yes** | Teachers/members per org are typically <200 docs; `auditLog` is paginated (50 + `startAfter`, `CollectionQueryLimits.kt`). `teachers` & `classAssignments` listeners are appropriately small. |
| 4 | Input validation | **Yes** | `TeacherSetupValidatorTest.kt`, `firestore.rules:529-632,965-988`: validates phone, email, photoBase64 `<= 220 KB`, max periods/day (`1..20`), role allow-list, permission matrix (`q2`), Owner-only `salary` grant guard (`q7`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Partial** | **Mismatch (`firestore.rules:987` vs `SafeRenameAndDeleteViewModelExtensions.kt:342`):** UI `confirmHardDeleteTeacher` restricts hard-delete strictly to `isOwner`, while `firestore.rules:987` (`allow delete: if B(I) && a6(O, 'teachers')`) allows any non-Owner with `teachers: edit` to delete a teacher doc! All member/role/invite/DRIVER/HELPER rules match cleanly (`ROLE_PERMISSION_MATRIX.md:13-24,84`). |
| 6 | History / audit trail | **Yes** | Org `auditLog` logs member approval/removal, role/permission updates, invite creation, saved role edits, teacher create/update/delete (`targetType = 'member'/'access'/'invite'/'savedRole'/'teacher'`). |
| 7 | Reports & summaries | **Partial** | Active teacher/member count badges, subject load & workload report (`WorkloadReportScreen.kt`). Missing **Staff Directory PDF** (with designation, qualification, DOJ, phone, blood group) and **Permission Audit Export** (who has access to what). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | Staff ID cards via `IdCardPdfGenerator.kt` (has Hindi font) and Workload PDF (`TeacherWorkloadAndAttendancePdfGenerator.kt`, **missing `noto_sans_devanagari.ttf`**). WhatsApp invite-code sharing works. No Staff CSV export or Bulk Teacher CSV import. |
| 9 | Notifications / messages | **Partial** | Pending join request badge on Manage tab (`AppNavigationRegistry.kt:918`); manual WhatsApp share for invite codes. Zero push notification to Owner when a new teacher/driver submits a join request! |
| 10 | Parent-app visibility | **N/A** | Staff PII is strictly excluded from `childSummaries` and `busSummaries` by design (`PARENT_DATA_CONTRACT_V1.md:182`). |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Teacher profile/assignments queue offline; `teacherScopes` syncs cleanly when online; no conflict notice in `OfflineSyncEngine`. |
| 12 | Bulk operations | **No** | No bulk Teacher CSV import and no bulk permission update across multiple members. |
| 13 | Edge cases | **Yes** | Handles legacy `ADMIN -> OTHER` migration, Owner transfer (`F4`/`z9`), multi-school access (`allSchools` vs `schools[]`), `DRIVER`/`HELPER` zero-school-access isolation (`TransportOnlyAppGuardScreen`), and `teacherScopes` atomic mirror. **Gap:** Non-teaching staff (Peons, Guards, Clerks, Cleaners) lack a dedicated Staff Profile entity (distinct from `TeacherProfile` which assumes subjects & periods). |
| 14 | Data integrity | **Yes** | `previewTeacherDeletion` checks timetable/assignment references before delete; `teacherScopes/{uid}` syncs with `classAssignments`. **Gap:** Deleting a teacher via direct rule path (`firestore.rules:987`) does not cascade `classAssignments`, `timetableCells`, or `staffSalaryProfiles`. |
| 15 | Test coverage & untested risks | **Yes** | `OrgAccessEvaluatorTest.kt`, `RoleTemplateAndAccessTest.kt`, `TaskJ1JoinAndRolesUiTest.kt`, `FixP2RemoveAdminAndTransferTest.kt`, `M13DriverHelperRolesTest.kt`, `M13TransportGuardAndMembersUiRobolectricTest.kt`, `TeacherSetupValidatorTest.kt`. |
| 16 | Performance & Firestore cost risks | **Yes** | Compact org-level collections; `DRIVER`/`HELPER` starts zero school listeners (`TransportOnlyAppGuardScreen`). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) Unified **Non-Teaching Staff Registry** (designation, qualification, DOJ, Aadhaar last-4, emergency contact, documents); (b) **Staff Documents & Service Book** (degree, B.Ed, police verification, appointment letter, experience letter); (c) **Bulk Staff CSV Import**; (d) Push alert to Owner on new join request. |

---

## 19. Leave & Substitutions / Workload

**Primary Code:** `AutoGenLeaveAndSubEngine.kt` (1,976 lines — near 2,000-line ceiling!), `TimetableScreen.kt`, `LeaveAndSubstitutionsTab.kt`, `WorkloadReportScreen.kt`, `LeavesAndSubstitutionsRepository.kt`, `SubstitutionPdfGenerator.kt`, `TeacherWorkloadAndAttendancePdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Teachers apply for `CASUAL_LEAVE`/`SICK`/`DUTY`/`OTHER` (full or half-day specific slots) & cancel pending requests (`firestore.rules:1281-1287`); Managers approve/reject and auto-assign or manually edit period substitutions (`LeavesAndSubstitutionsRepository.kt`). |
| 2 | Search & filters | **Yes** | Filter leaves by status (Pending/Approved/Rejected/Cancelled), date, teacher; substitution view by date & free-teacher scoring (`LeaveAndSubstitutionsTab.kt`, `WorkloadReportScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | `LeavesAndSubstitutionsRepository.kt:130,151` eagerly observes ALL `teacherLeaves` and `substitutions` across ALL years without date/session filter! |
| 4 | Input validation | **Yes** | Validates `endDate >= startDate`, half-day slot IDs, clashes during substitution assignment, teacher max periods/day (`firestore.rules:1267-1276`, `AutoGenLeaveAndSubEngine.kt`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Partial** | Leave request/approve/cancel matches `firestore.rules:1278-1290`. **Minor gap:** `firestore.rules:1290` allows non-Owner `timetable: edit` to hard-delete `teacherLeaves` even after approval (which affects Salary LOP calculations!). |
| 6 | History / audit trail | **Yes** | Stores `requestedByUid`, `approvedByUid`, `approvedAtMs` + org `auditLog` (`targetType = 'leave'/'substitution'`). |
| 7 | Reports & summaries | **Yes** | Workload Report (`WorkloadReportScreen.kt`: regular periods + substitutions per teacher) and daily substitution slip (`SubstitutionPdfGenerator.kt`). Missing **Annual Leave Balance Ledger** (CL/SL/EL quota vs availed vs remaining per teacher). |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `SubstitutionPdfGenerator.kt` and `TeacherWorkloadAndAttendancePdfGenerator.kt` print PDFs + Workload CSV, **but NEITHER loads `noto_sans_devanagari.ttf`**. WhatsApp substitution alert works manually. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp substitution share. Zero push notifications to a teacher when their leave is approved/rejected OR when they are assigned an urgent morning substitution period! |
| 10 | Parent-app visibility | **N/A** | Internal staffing (substitutions intentionally excluded from `childSummaries.timetable`, `PARENT_DATA_CONTRACT_V1.md:166`). |
| 11 | Offline behaviour & sync conflict handling | **Yes** | `OfflineSyncEngine` (`LeaveSubConflictNotice`) tracks offline leave/substitution conflict notices. |
| 12 | Bulk operations | **Yes** | Smart Auto-Substitution generator scores free teachers by subject match, daily load, and fairness (`AutoGenLeaveAndSubEngine.kt`). |
| 13 | Edge cases | **Partial** | Handles half-day specific periods, multi-day leaves, teacher weekly-off days. **Gap:** No configurable annual leave quotas (e.g., 12 CL, 7 SL, 10 EL per session) — leaves are logged as unbounded requests without remaining-balance deduction! |
| 14 | Data integrity | **Partial** | Feeds approved unpaid/excess leaves into Salary LOP (`SalaryModelsAndEngine.kt`). Deleting an approved leave via `firestore.rules:1290` could silently alter historical salary calculations if not locked. |
| 15 | Test coverage & untested risks | **Yes** | `SubstitutionEngineTest.kt`, `LeaveAndSubsPdfAndPrefsRobolectricTest.kt`, `TeacherWorkloadAndAttendanceEngineTest.kt`. |
| 16 | Performance & Firestore cost risks | **No** | Eager unbounded `teacherLeaves` & `substitutions` listeners across ALL years (`LeavesAndSubstitutionsRepository.kt:130,151`). |
| 17 | Known bugs / TODO / stubs | **Partial** | Zero TODO/FIXME/stubs. Note `AutoGenLeaveAndSubEngine.kt` is **1,976 lines** (highest in repo, right under the 2,000-line ceiling). |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Annual Leave Quota & Balance Tracker** (CL/SL/EL/ML entitlements & carry-forward); (b) **Medical certificate attachment** for sick leave >2 days; (c) **Instant push notification** to substitute teachers on morning period assignment. |

---

## 20. Library

**Primary Code:** `LibraryScreen.kt`, `LibraryBookAndIssueDialogs.kt`, `LibraryModels.kt`, `LibraryPolicyEngine.kt`, `LibraryRepository.kt`, `LibraryViewModelExtensions.kt`, `LibraryPdfExporter.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for book catalog + multi-copy accession tracking (`copies[]`), archive (soft-delete when `hasHistory == true`), delete unused books only (`deleteBookWithoutHistory`, `firestore.rules:2585`), transactional Issue/Renew/Return (Good/Damaged/Lost), and Fine Collect/Waive (`LibraryRepository.kt`). |
| 2 | Search & filters | **Yes** | Search by title, author, ISBN, accession number, borrower name; filter by category/status/overdue (`LibraryScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | **Zero background listeners** (on-demand one-shot `get()` in `LibraryRepository.kt:51,77` — great for cold-start cost!). **Gap:** `fetchBooksForSchool` and `fetchLoansForSchool` have **NO `limit()` / pagination** — a school with 5,000 books and 10,000 historical loans fetches all 15,000 docs on screen open! |
| 4 | Input validation | **Yes** | Strict validation in `LibraryRepository.kt` & `firestore.rules:2576-2619`: atomic `activeLoanByAccession` double-issue prevention, max books/borrower, max renewals, fine cap, grace days, condition tracking. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Excellent parity (`ROLE_PERMISSION_MATRIX.md:80`, `firestore.rules:2575-2625`): Librarian (`stock: edit`, non-Teacher) manages catalog/loans; Fee Clerk (`fees: edit`) can settle `PENDING` fines via restricted field update; Teachers get read-only view; Owner handles DPDP erasure. |
| 6 | History / audit trail | **Yes** | Full loan lifecycle history (`issuedBy`, `returnedBy`, `renewCount`, `fineReceiptId`) + org `auditLog` (`libraryBook`/`libraryLoan`/`librarySettings`). |
| 7 | Reports & summaries | **Yes** | Overdue report, catalog summary, top-borrowed/circulation stats, pending fines summary, student library clearance check (`LibraryPolicyEngine.kt`). Missing **Annual Stock Verification / Missing Books Audit Report**. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `LibraryPdfExporter.kt` exports catalog/overdue/circulation PDFs + CSV import/export, **but does NOT load `noto_sans_devanagari.ttf`**. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp overdue reminder. Zero automated due-date-tomorrow / overdue alerts. |
| 10 | Parent-app visibility (`childSummaries`) | **Yes** | M9 added student's `library` block (up to 5 open loans, overdue count, `pendingFinePaise`, zero accession/other-student PII, `PARENT_DATA_CONTRACT_V1.md:117`). |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Issue/Return/Fine use Firestore `runTransaction` (`LibraryRepository.kt:408,596,762`) — **Firestore transactions FAIL when offline!** Good for preventing double-issue, but UI should clearly explain "Online connection required for transactional issue/return". |
| 12 | Bulk operations | **Yes** | Bulk Book Catalog CSV Import (`LibraryRepository.kt:257`, `<= 400` ops/batch). Missing bulk accession barcode/QR sticker printing PDF and bulk end-of-year student clearance check. |
| 13 | Edge cases | **Yes** | Handles both `STUDENT` & `STAFF` borrowers, damaged/lost replacement status, DPDP anonymization of money-linked loans, student leaving clearance check. **Gap:** Book reservation/hold queue when all copies are issued is absent. |
| 14 | Data integrity | **Partial** | Student fines collected immediately or settled by Fee Clerk atomically write `feeReceipts` + `feeAuditLogs` (`LibraryRepository.kt:648,764`) — awesome! **Gap:** **Staff library fines (`borrowerType == STAFF`) NEVER write to `feeReceipts` or `cashBookEntries`** (`LibraryRepository.kt:701`), leaving staff fine cash unaccounted for in Cash Book! |
| 15 | Test coverage & untested risks | **Yes** | `LibraryEngineTest.kt`, `LibraryUiRobolectricTest.kt`, `ChildSummaryM9Test.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | Zero cold-launch listeners, but unbounded one-shot `fetchBooksForSchool` / `fetchLoansForSchool` at 5,000+ books/loans. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Camera Barcode / ISBN Scanner** (ML Kit/CameraX) for fast issue/return & ISBN auto-fill; (b) **Printable Accession Barcode/QR Sticker Sheet PDF**; (c) **Book Reservation / Hold Queue**; (d) **Annual Library Stock Verification mode**; (e) **Staff fine posting to Cash Book**. |

---

## 21. Inventory / Stock

**Primary Code:** `StockScreen.kt`, `StockCatalogDialogs.kt`, `StockTransferDialogs.kt`, `ExamsStockTransportModels.kt`, `StockCatalogModels.kt`, `StockCatalogEngine.kt`, `StockCatalogRepository.kt`, `ExamsStockTransportRepository.kt`, `StockAndDocumentPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for categories (`stockCategories`), catalog items with size/variant SKUs (`stockItems`), suppliers (`stockSuppliers`), multi-line transactions (`Stock-In`, `Issue/Sell`, `Return`, `Damage/Loss`, `Stock-Take`, `Transfer`), and Owner-only inter-school transfers (`stockTransfers`) (`StockCatalogRepository.kt`). |
| 2 | Search & filters | **Yes** | Search items by name/SKU/variant, filter by category, low-stock alert filter, transaction history filter (`StockScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | Lazy-loaded via `ModuleDemandRegistry.kt` (zero cold-start cost!), **but `stockTransactions` and `stockItems` are unbounded when Stock screen is opened** (`ExamsStockTransportRepository.kt:319`). |
| 4 | Input validation | **Yes** | Prevents negative stock on issue/transfer, validates quantities/costs in paise, enforces `fromSchoolId != toSchoolId` (`firestore.rules:2424`), and atomic multi-line batches. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | `stock` view/edit + Owner-only `stockTransfers` match `firestore.rules:1019,2420-2435` (`ROLE_PERMISSION_MATRIX.md:47,69`). |
| 6 | History / audit trail | **Yes** | Append-only `stockTransactions` ledger + `stockTransfers` resolution metadata + org `auditLog` (`stockTransaction`). |
| 7 | Reports & summaries | **Yes** | Current stock valuation, low-stock alerts, movement ledger, student item issue summary (`StockScreen.kt`, `StockAndDocumentPdfGenerator.kt`). Missing **Supplier-wise Purchase Ledger** and **GST/Tax Purchase Summary**. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `StockAndDocumentPdfGenerator.kt` and `ExamsStockTransportPdfGenerator.kt` print stock reports, **but NEITHER loads `noto_sans_devanagari.ttf`**, and `ExamsStockTransportPdfGenerator.kt` has raw `"₹"` without Indian lakh/crore grouping. No CSV export. |
| 9 | Notifications / messages | **No** | Low-stock badge appears on Finance hub (`AppNavigationRegistry.kt:894`), but no automated push/local alert when items hit reorder threshold. |
| 10 | Parent-app visibility | **Partial** | Uniform/book sales billed via `ADD_TO_FEE_DUES` or `COLLECT_NOW` automatically appear in `childSummaries.fees` via fee dues/receipts (`StockCatalogRepository.kt:535-537`). |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Offline writes queue; no conflict detection in `OfflineSyncEngine` if two storekeepers issue the last 2 uniform sets concurrently offline. |
| 12 | Bulk operations | **Partial** | Multi-line stock-in / student kit issue (e.g., full book set + uniform bundle) supported (`StockCatalogRepository.kt`). Missing bulk Stock CSV import (opening inventory) and bulk kit distribution to a whole class. |
| 13 | Edge cases | **Yes** | Supports uniform size variants (`variantKey`), student billing modes (`FREE`, `ADD_TO_FEE_DUES`, `COLLECT_NOW`), inter-school transfers (`PENDING -> ACCEPTED/CANCELLED`). **Gap:** Fixed assets (furniture, computers, projectors, lab equipment with depreciation & room allocation) are not differentiated from consumable retail stock (books/uniforms). |
| 14 | Data integrity | **Partial** | Student sales (`COLLECT_NOW` / `ADD_TO_FEE_DUES`) cleanly integrate with `feeReceipts` and `studentFeeOverrides`! **Gap:** **Stock-In Purchases from suppliers do NOT auto-post an `EXPENSE` entry into `cashBookEntries`** (or create supplier payables), so Cash Book does not reflect inventory purchase outflow unless manually re-entered! |
| 15 | Test coverage & untested risks | **Yes** | `StockCatalogEngineTest.kt`, `StockAndDocumentsRobolectricTest.kt`, `ExamsStockTransportDomainAndAccessTest.kt`. |
| 16 | Performance & Firestore cost risks | **Partial** | Lazy-loaded, but `stockTransactions` grows unbounded over multiple academic years without date/limit pagination. |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Auto-post Stock-In supplier purchases to Cash Book** + **Supplier Payables/Credit Ledger**; (b) **Purchase Order (PO) & Goods Receipt Note (GRN) PDF**; (c) **Fixed Asset Register** (school furniture, computers, lab assets with asset tags & room assignment); (d) **Bulk Opening Stock CSV Import**. |

---

## 22. Gate Pass / Visitors

**Primary Code:** `GatePassAndVisitorsScreen.kt`, `GatePassIssueDialog.kt`, `AuthorizedPickupDialog.kt`, `VisitorLogDialog.kt`, `RemarksPtmGateModels.kt`, `RemarksPtmGateRepository.kt`, `RemarksPtmGatePdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Issue & Owner-only Cancel early-leave student Gate Passes (`gatePasses`), manage per-student Authorized Pickup Persons (`studentAuthorizedPickups` with photo & relation), and Check-In/Check-Out Visitor Register (`visitorEntries`) (`RemarksPtmGateRepository.kt`). |
| 2 | Search & filters | **Partial** | Filter active/checked-out visitors and student gate passes by date (`GatePassAndVisitorsScreen.kt`). Missing search by visitor phone/name/purpose and date-range filter. |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **No** | Lazy-loaded (`ModuleDemandRegistry.kt`), **but `gatePasses` and `visitorEntries` have NO date filter or `limit()`** — opening the Gate screen loads every visitor & gate pass from past years! |
| 4 | Input validation | **Yes** | Validates pickup person authorization against `studentAuthorizedPickups`, reason, phone normalization, Owner-only cancel reason (`firestore.rules:1770-1820`). |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | `gate` view/edit + Owner-only gate pass cancel (`firestore.rules:1770`, `ROLE_PERMISSION_MATRIX.md:54,70`) match cleanly. |
| 6 | History / audit trail | **Yes** | Immutable issued gate passes (cancel-only) + visitor in/out timestamps + org `auditLog` (`gatePass`/`studentAuthorizedPickup`). |
| 7 | Reports & summaries | **Partial** | Daily Gate Pass & Visitor Register PDF (`RemarksPtmGatePdfGenerator.kt`). Missing "Still Inside Campus" overdue visitor alert banner and monthly early-pickup frequency per student. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `RemarksPtmGatePdfGenerator.kt` prints Gate Pass slips & Visitor Register, **but does NOT load `noto_sans_devanagari.ttf`**. No CSV export. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp early-pickup notification to parent. **Critical safety gap:** Zero automatic instant notification/OTP to parent when someone requests early pickup of their child! |
| 10 | Parent-app visibility (`childSummaries`) | **No** | Gate passes (early pickup records) and the child's Authorized Pickup list are **not** visible in `childSummaries` — parents cannot verify who picked up their child early or review their authorized pickup list in the Parent App! |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Gate pass & visitor entries queue offline; no conflict banner in `OfflineSyncEngine`. |
| 12 | Bulk operations | **No** | No bulk checkout of remaining visitors at end-of-day. |
| 13 | Edge cases | **Yes** | Atomic `StudentLeavingRepository` revokes authorized pickups & cancels pending gate passes when a student leaves school (`StudentLeavingRepository.kt:82-117`). **Gap:** No ID-proof type/last-4 capture or quick visitor camera snapshot for security desk, and no dedicated Security Guard preset role (only generic `OTHER` custom role with `gate: edit`). |
| 14 | Data integrity | **Yes** | Leaving cascade cleans up pickups/passes; gate passes are immutable except Owner cancel. |
| 15 | Test coverage & untested risks | **Yes** | `RemarksPtmAndGateTest.kt`, `StudentLifecycleAndLeavingM7Test.kt`. |
| 16 | Performance & Firestore cost risks | **No** | Unbounded `gatePasses` and `visitorEntries` listeners when Gate screen is opened (a busy school logs 3,000–8,000 visitors/year). |
| 17 | Known bugs / TODO / stubs | **Yes** | Zero TODO/FIXME/stubs. |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Parent OTP / Instant Alert on Early-Leave Gate Pass**; (b) **Security Guard Role Preset** (`gate: edit` + `students: view` only, zero finance/marks); (c) **Visitor Badge Slip Print** (with photo & meeting-whom); (d) **Returning-visitor phone auto-fill**; (e) **Gate Pass & Authorized Pickups visibility in Parent App**. |

---

## 23. Transport (Vehicles, Routes, Students, Dues, Driver Link, Bus Routes, Transport Plan)

**Primary Code:** `TransportScreen.kt`, `TransportVehiclesTab.kt`, `TransportRoutesTab.kt`, `TransportStudentsAndDuesTab.kt`, `TransportDriverLinkCard.kt`, `TransportPlanSummaryCard.kt`, `ExamsStockTransportModels.kt`, `DriverLinkModels.kt`, `BusSummaryEngine.kt`, `BusViewerEngine.kt`, `BusRouteContractModels.kt`, `TransportPlanEngine.kt`, `ExamsStockTransportRepository.kt`, `DriverLinkRepository.kt`, `BusSummaryPublisher.kt`, `BusViewerPublisher.kt`, `TransportPlanRepository.kt`, `ExamsStockTransportPdfGenerator.kt`.

| # | Criterion | Status | Code Reference & Finding |
|---|---|---|---|
| 1 | Create / Edit / Delete (soft-delete / undo) | **Yes** | Full CRUD for vehicles/routes/stops (with order, times, optional `lat`/`lng`), vehicle compliance docs (Insurance/Fitness/PUC/Permit expiry), student route/stop/trip-type assignment, transport expenses (`cashBookEntries` with `sourceModule = TRANSPORT`), driver link codes & revocation, stuck-trip cleanup (`busLive` delete), and Owner-only `planPinned` toggle. |
| 2 | Search & filters | **Yes** | Filter routes, assigned students by class/route/stop, transport dues, vehicle expiry alerts, and driver link status (`TransportScreen.kt`). |
| 3 | Sorting & pagination / lazy loading (1,000+ records) | **Partial** | `busSummaries`, `busLive`, `childBusStatus`, `busTrips` use clean on-demand reads (`DriverLinkRepository.kt`). **Gap:** `transportRoutes` and `transportVehicleDocuments` are eagerly observed (`ExamsStockTransportRepository.kt:191-423`), and `cashBookEntries(sourceModule==TRANSPORT)` is unbounded across years! |
| 4 | Input validation | **Yes** | Thorough validation across routes, stop lat/lng bounds, shift types (`MORNING`/`EVENING`/`BOTH`), trip types (`BOTH_WAYS`/`PICKUP_ONLY`/`DROP_ONLY`), vehicle expiry dates, fee effective-from month, and strict schema validation in `firestore.rules:2044-2395`. |
| 5 | Roles & permissions (UI vs `firestore.rules`) | **Yes** | Industry-grade parity (`ROLE_PERMISSION_MATRIX.md:81-85`): `transport` view/edit, M13 strict `DRIVER`/`HELPER` membership gate, M14 Owner-only `planPinned` & `transportPlanRequests`, staff-only `busViewers`. |
| 6 | History / audit trail | **Yes** | `busTrips` (8-day TTL trip history: stop arrival/departure times, distance, boarded/dropped/absent counts, zero GPS breadcrumbs), `childBusStatus` (8-day TTL daily boarding marks), and org `auditLog` (`transportRoute`, `transportBatch`, `busLive`). |
| 7 | Reports & summaries | **Yes** | Route-wise student list, stop-wise pickup/drop roster, transport dues report, vehicle expense report (fuel/maintenance), document expiry dashboard, live bus status & stuck-trip diagnostics (`TransportScreen.kt`, `TransportVehiclesTab.kt`). Missing **Per-Bus Monthly Profitability (Transport Fees Collected vs Fuel + Maintenance + Driver Salary)** and **Vehicle Mileage (km/litre) Tracker**. |
| 8 | Export & print (PDF, CSV, WhatsApp) + Hindi font / ₹ / IST | **Partial** | `ExamsStockTransportPdfGenerator.kt` prints route/student/expense PDFs, **but does NOT load `noto_sans_devanagari.ttf`** and contains **13 raw `"₹$amount"` strings without Indian lakh/crore grouping**. No CSV export of route-wise student rosters. |
| 9 | Notifications / messages | **Partial** | Manual WhatsApp sharing for driver link codes (`<orgId>~<CODE>`). Zero push notifications to parents when the bus starts, nears their stop, or marks their child `BOARDED`/`DROPPED`, and zero automated alerts for expiring Insurance/Fitness/PUC/Permit! |
| 10 | Parent-app visibility (`childSummaries` / `busRoutes` / `busLive` / `childBusStatus`) | **Yes** | Rich M11/M12/M17 contract (`DRIVER_DATA_CONTRACT_V1.md`, `PARENT_DATA_CONTRACT_V1.md:165`): Parent App gets `transport` block (busName, busNumber, stopId, pickup/drop orders & times), `busRoutes/{busKey}` full stop list, `busLive/{busKey}` live GPS (on PAID transport plan), and `childBusStatus/{childKey}_{yyyyMMdd}` daily boarding status. **Gaps:** Only 1 `childBusStatus` doc per child per day (`{childKey}_{yyyyMMdd}`) — **a child's MORNING boarding and EVENING drop share the same doc ID**, so evening shift overwrites morning shift (or fails `shift` immutability in `firestore.rules:2341`, since `shift` is immutable on update!!); see `PARENT_DRIVER_CONTRACT_GAPS.md`! |
| 11 | Offline behaviour & sync conflict handling | **Partial** | Route edits queue offline; `BusSummaryPublisher` & `BusViewerPublisher` debounce (`1,500 ms`) and republish when online; no conflict notice in `OfflineSyncEngine`. |
| 12 | Bulk operations | **Yes** | Bulk assign/unassign students to route/stop (`StudentsAndMarksCloudRepository.kt:480`), bulk publish all bus summaries. Missing bulk Transport CSV import. |
| 13 | Edge cases | **Partial** | Handles mid-year transport start/end, fee overrides with effective-from month, `LEFT`/`ARCHIVED` immediate revocation from `busSummaries.childKeys` & `busViewers`, DPDP photo consent, 60-student bus cap & 240-guardian viewer cap. **Gaps:** (a) **Critical M12 `childBusStatus` Morning+Evening shift collision**: Doc ID is `{childKey}_{yyyyMMdd}` with `shift` immutable on update (`firestore.rules:2289,2341`), so a driver CANNOT record both a `MORNING` trip and an `EVENING` trip boarding status for the same child on the same day! (b) Manual-only Transport Plan activation (`transportPlan/current` is Firebase Console/Admin-SDK write-only — no automated Google Play Billing SKU yet, `KNOWN_LIMITATIONS.md:14`). (c) No substitute-bus / temporary vehicle breakdown reassignment flow. |
| 14 | Data integrity | **Yes** | Immediate revocation of leaving/archived students from `busSummaries` & `busViewers`; strict PII deny-list validated in `BusSummaryLocalSchemaValidator`; `transportPlan` read-only from client. |
| 15 | Test coverage & untested risks | **Yes** | Massive test suite: `BusSummaryM10Test.kt`, `DriverLinkUiRobolectricTest.kt`, `M11LiveBusBackendEngineTest.kt`, `M11LiveBusUiRobolectricTest.kt`, `M12BusBoardingBackendTest.kt`, `M13DriverHelperRolesTest.kt`, `M14TransportPlanEngineTest.kt`, `M14TransportPlanUiRobolectricTest.kt`, `TransportLayoutRobolectricTest.kt`. Untested: same-day Morning + Evening `childBusStatus` transition on the same `childKey`. |
| 16 | Performance & Firestore cost risks | **Yes** | Excellent architecture! `busLive`, `childBusStatus`, `busTrips` are on-demand reads; 1-`get()` `busViewers` allowlist; 8-day TTL `expireAt` prevents unbounded telemetry storage (once Owner enables Firestore TTL policy in Console). |
| 17 | Known bugs / TODO / stubs | **Partial** | Zero TODOs. Two verified structural limitations: (1) `childBusStatus/{childKey}_{yyyyMMdd}` single-doc-per-day blocks recording both `MORNING` and `EVENING` boarding on the same day (`firestore.rules:2289,2341`); (2) Manual Transport Plan activation via Firestore Console (`transportPlanRequests/current`). |
| 18 | Basic school features completely absent | **No** | Missing: (a) **Morning + Evening separate daily boarding status** (`{childKey}_{yyyyMMdd}_{shift}`); (b) **Map pin picker UI** for setting stop `lat`/`lng` (currently manual numeric entry); (c) **Fuel & Odometer / Mileage (km/L) log + Bus P&L report**; (d) **Temporary Bus/Driver Breakdown Swap**; (e) **Automated Vehicle Document Expiry Reminders (30/15/7 days before Insurance/Fitness/PUC/Permit expiry)**; (f) **Self-serve Transport Plan billing** instead of manual request form. |
