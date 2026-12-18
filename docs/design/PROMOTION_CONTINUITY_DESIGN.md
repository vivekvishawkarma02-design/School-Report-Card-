# Session Promotion Continuity — Analysis & Design Document (TASK D6-DESIGN)

> **Repository:** `School-Report-Card-` (`com.vivek.schoolreportcard` — Main App)  
> **Scope:** Analysis & architecture design ONLY (`docs/design/PROMOTION_CONTINUITY_DESIGN.md`). Zero code, rules, tests, or Gradle changes in this task.  
> **Primary Problem Sources:** `docs/audit/PARENT_DRIVER_CONTRACT_GAPS.md` (`PC-1`), `docs/audit/RECONCILIATION_CHECKS.md` (`RC-10`), `docs/audit/PROPOSED_TASK_SPLIT.md` (`Task D6`), `docs/RULES_FUNCTION_INVENTORY.md`.  
> **Note on Companion Repositories:** The Transport/Driver and Parent (`com.vivek.schoolparent`) app source repositories are not present in this workspace. All statements about their internal client code are marked `[UNVERIFIED: ...]` except where explicitly specified in `docs/PARENT_DATA_CONTRACT_V1.md` and `docs/PARENT_LINKING_FLOW.md`.

---

## 1. Current behaviour (verified)

### 1.1 Step-by-step execution during Session Promotion today

When an Owner or staff user with `sessionPromotion: edit` confirms **New Session Start & Promotion**, the Main App executes the following verified sequence:

1. **Draft & batch compilation (`SessionPromotionImportBackupEngine.buildPromotionBatches`, `app/src/main/java/com/example/domain/SessionPromotionImportBackupEngine.kt:1006-1207`):**
   - For every `StudentPromotionDraft` whose `decision.createsNewSessionStudent == true` — i.e., `PROMOTED`, `PROMOTED_BY_GRACE`, and `DETAINED` (`PromotionDecision`, `:287-299`) — and whose `toClassName` is non-blank (`:1063`):
     - `makeNewSessionStudentDocId` (`:996-999`) computes a **brand-new Firestore document ID** in `toSession`:
       ```
       stu_<sanitizedSchoolId>_<sanitizedToSession>_<sanitized(admNo.ifBlank { oldStudentDocId })>
       ```
     - Copies `d.student` (`StudentEntity`) into `newStudent` (`:1070-1081`) with updated `id = StableDocId.toLong(newStuDocId)`, `classId`, `session = toSession`, `className = d.toClassName`, `section`, `rollNo`, `status = "ACTIVE"`, `leftDate = ""`, `leftReason = ""`.
     - If `carriedForwardDueRs > 0`, constructs one `StudentFeeOverride` (`:1086-1101`) with doc ID `fovr_<school>_<toSession>_<newStuDocId>` (`FeeModels.kt:534-535`), `studentId = newStuDocId`, `previousSessionDueAmount = carryDue`, `previousSessionDueLabel = "Previous session dues ($fromSession)"`, and `cellOverrides = emptyMap()` (omitting `concessionTypeId`, `installmentPlanId`, and `stockDueCharges`).
     - Constructs one `PromotionRecord` (`:1103-1140`) with `oldStudentDocId` and `newStudentDocId`.
   - For `LEFT` and `PASSED_OUT` (`createsNewSessionStudent == false`, `:296-297`, `:1141-1193`), creates only a `PromotionRecord` with `newStudentDocId = ""` (`isAlumni = (decision == PASSED_OUT)`).

2. **Batched Firestore writes (`SessionPromotionAndBackupRepository.applySessionStartAndPromotionBatched`, `app/src/main/java/com/example/data/cloud/SessionPromotionAndBackupRepository.kt:542-707`):**
   - **Batch 0 (`:598-621`):** Writes `organisations/{orgId}/sessionTransitions/{transitionId}` (`status = "IN_PROGRESS"`), optional copied `feeStructures/{id}`, and optional copied `schoolCalendars/{id}`.
   - **Chunk batches (`:628-671`):** For each student in chunks (`25` moving items ≈ up to `76` writes/batch):
     - Writes `organisations/{orgId}/schools/{schoolId}/students/{newStudentDocId}` via `buildStudentCreatePayload` (`:635-640`, `:1284-1334`). **Does NOT modify or delete `students/{oldStudentDocId}`** — old-session student records stay `status = "ACTIVE"` in `schools/{schoolId}/students`.
     - Writes `organisations/{orgId}/studentFeeOverrides/{ov.id}` if `carryDue > 0` (`:642-650`).
     - Writes `organisations/{orgId}/promotionRecords/{promDocId}` (`:652-662`).
     - Updates `sessionTransitions/{transitionId}.completedBatches`.
   - **Final batch (`:673-694`):** Updates `organisations/{orgId}.settings.currentSession = toSession` + `sessionsCsv`, and marks `sessionTransitions/{transitionId}` `status = "COMPLETED"`.

3. **Post-commit ViewModel state (`SchoolViewModel.applySessionStartAndPromotion`, `app/src/main/java/com/example/ui/SessionPromotionImportBackupViewModelExtensions.kt:236-242`):**
   - Switches `_filter.value = _filter.value.copy(session = toSession, selectedStudentId = null)` (`:237`).
   - Calls `scheduleBusSummarySyncForSchool(schoolDocId, BusSummaryTrigger.STUDENT_PROFILE_EDIT)` (`:238-241`).
   - **Does NOT invoke:**
     - `ChildSummaryPublisher` / `scheduleChildSummarySync*` (`ParentBridgeViewModelExtensions.kt`)
     - `ParentLinkRepository` (`data/cloud/ParentLinkRepository.kt`)
     - `busViewerPublisher` / `scheduleBusViewersSyncForBus` (`DriverBridgeViewModelExtensions.kt:498-519`)
     - `StudentInfoCloudRepository`, `StudentDocumentRepository`, `PrivacyDpdpRepository`, `RemarksPtmGateRepository`, or `LibraryRepository`.

4. **7-Day Owner Undo / Incomplete Rollback (`undoOrRollbackTransition`, `SessionPromotionAndBackupRepository.kt:712-778`):**
   - Deletes ONLY `createdStudentDocIds`, `createdFeeOverrideDocIds`, `createdPromotionRecordIds`, `createdFeeStructureDocId`, and `createdCalendarDocId` (`:727-743`), and restores `settings.currentSession`. It currently has **no** rollback list for `childSummaries` or carried secondary collections.

### 1.2 Per-collection trace: what happens after promotion

| Collection | Key / Foreign-Key Today | Written During Promotion? | Effect After Promotion (Verified) |
|---|---|---|---|
| `schools/{S}/students/{I}` | `docId` = `stu_<UUID>` or `stu_<sch>_<ses>_<key>` or `imp_stu_<hash20>` | Creates new `{newStudentDocId}`; old `{oldStudentDocId}` untouched (`ACTIVE`) | Student exists twice across `schools/{S}/students`: old doc in `fromSession`, new doc in `toSession` (`SessionPromotionAndBackupRepository.kt:640`). |
| `organisations/{O}/childSummaries/{childKey}` | `docId` = `childKey == studentDocId` (`ChildSummaryEngine.kt:17-18, 1142`) | **No** | **`childSummaries/{oldDocId}` remains `ACTIVE` with `guardianUids = [...]`, frozen permanently on `fromSession`!** All `toSession` sync triggers filter by `state.filter.session` (`ParentBridgeViewModelExtensions.kt:252, 295, 350-356, 396-401`) and publish to `childSummaries/{newDocId}` with `guardianUids = []`. |
| `organisations/{O}/parentLinkCodes/{code}` | `childKey == oldStudentDocId` (`ParentLinkRepository.kt:240`) | **No** | Unredeemed link codes still point to `oldStudentDocId`, not `newStudentDocId`. |
| `organisations/{O}/busViewers/{busKey}` | Aggregated `guardianUids` from `busViewers` (`BusViewerEngine.buildViewers`, `BusLiveAndViewersModels.kt:247-273`) | Indirectly triggered ONLY if caller hits `scheduleBusViewersSyncForBus` elsewhere | `DriverBridgeViewModelExtensions.kt:442, 474` passes `state.allStudents.filter { it.schoolId == schoolLongId }` (all sessions). If a promoted child changes buses in `toSession`, `newDocId` has `guardianUids = []`, so **linked parents are excluded from `busViewers/{newBusKey}`** and cannot read live bus location (`busLive` rule `O4(O, I)`, `firestore.rules:470`). |
| `organisations/{O}/busSummaries/{busKey}` | `stops[].students[].childKey`, `childKeys[]` (`firestore.rules:1947, 1980`) | Yes (`:238-241`) | Sees duplicate student entries if `allStudents` includes both `fromSession` and `toSession` `ACTIVE` rows unless session-filtered in BusSummaryEngine (`[UNVERIFIED: BusSummaryEngine session filter not opened in this turn]`), and `newDocId` shows `guardianCount = 0`. |
| `organisations/{O}/studentInfo/{studentId}` | `docId` = `studentId == studentDocId` (`StudentInfoCloudRepository.kt:48-49`) | **No** | UDISE PEN, APAAR ID, Aadhaar last 4, bank account/IFSC, caste/category/BPL/CWSN flags, and permanent address stay orphaned on `oldStudentDocId`; `getStudentInfo(orgId, newStudentDocId)` returns `null`. |
| `organisations/{O}/studentDocuments/{studentId}` | `docId` = `studentId == studentDocId` (`StudentDocumentRepository.kt:165-166`) | **No** | Birth certificate, TC, Aadhaar copy checklist statuses & `originalHeld` flags vanish from `newStudentDocId`'s profile. |
| `organisations/{O}/consentRecords/{studentId}` | `docId` = `studentId == studentDocId` (`PrivacyDpdpRepository.kt:213-214`) | **No** | DPDP consent statuses disappear for `newStudentDocId`. **Safety defect:** `state.isStudentPhotoConsentWithdrawn(newStudentDocId, schoolDocId)` (`ParentBridgeViewModelExtensions.kt:87`) reads the missing `newStudentDocId` consent doc, returns `false`, and can silently re-expose a child's photo despite prior parental DPDP withdrawal! |
| `organisations/{O}/studentAuthorizedPickups/{I}` | `docId` = `pkp_{studentId}_{ts}_{uuid6}`, field `studentId` (`RemarksPtmGateRepository.kt:800`, `firestore.rules:1645`) | **No** | Gate pass & Pickup screen queries/filters by `newStudentDocId` and sees zero authorized pickups for promoted students. |
| `organisations/{O}/libraryLoans/{I}` | Field `borrowerId == studentDocId` (`LibraryRepository.kt:396-406`, `ChildSummaryEngine.kt:1793-1796`) | **No** | Open `ISSUED` loans and unpaid fines remain tied to `borrowerId = oldStudentDocId`. `ChildSummaryEngine.buildLibraryBlock` checks `loan.borrowerId == studentDocId`, so `newStudentDocId`'s `childSummaries.library` omits unreturned books and pending fines! Student clearance/re-issue checks keyed on `newDocId` also miss open loans. |
| `organisations/{O}/studentFeeOverrides/{I}` | `fovr_{school}_{session}_{studentDocId}`, field `studentId` (`FeeModels.kt:534-535`) | Partial (only `carriedForwardDueRs > 0`) | `previousSessionDueAmount` is created on `newStudentDocId`, **but** recurring `concessionTypeId`, `installmentPlanId`, and `cellOverrides` do not carry. |
| `organisations/{O}/promotionRecords/{I}` | Fields `oldStudentDocId`, `newStudentDocId` (`:1103-1132`) | Yes | Survives intact and acts as the authoritative cross-session link (`oldStudentDocId -> newStudentDocId`). |

### 1.3 What breaks for parents & what Parent App displays after promotion

- **Parent App view (`docs/PARENT_DATA_CONTRACT_V1.md`, `docs/PARENT_LINKING_FLOW.md:37-38`):**
  - Parent App queries `/{path=**}/childSummaries/{childKey}` with `.whereArrayContains("guardianUids", uid)` (`firestore.rules:2462-2465`).
  - Because `childSummaries/{oldDocId}` is **never** updated on promotion and retains `status = "ACTIVE"`, `readOnlyUntilMs = 0`, and `guardianUids = [parentUid]`:
    1. **Parent sees a "zombie" child card:** old `className` (e.g., `Class 4` instead of `Class 5`), last year's attendance month, old receipts, old results, and stale homework/notices — while receiving **zero** `toSession` attendance, homework, receipts, timetable, or results (because those write only to `childSummaries/{newDocId}`, where `guardianUids == []`).
    2. **Confusion multiplied for parents:** If the school generates a new link code in `toSession` for `newStudentDocId` and the parent redeems it, the parent sees **two duplicate child cards** in Parent App (Class 4 frozen + Class 5 live) unless they manually self-unlink the old one or the school marks the old summary `LEFT`! (`[UNVERIFIED: Parent App UI behaviour when holding multiple childSummaries docs from the same student is not directly verifiable because Parent App repo is separate; inferred strictly from the `collectionGroup("childSummaries")` rule in `firestore.rules:2464` and `docs/PARENT_DATA_CONTRACT_V1.md`.]`)
    3. **Even if a parent runs DPDP photo withdrawal in the old session,** once staff enters the new session (`toSession`), any publish to `childSummaries/{newDocId}` (if re-linked or synced) loses `consentRecords/{oldDocId}` unless carried.

### 1.4 Which collections/data survive promotion intact today

- **Student scalar profile & transport assignment (`SessionPromotionImportBackupEngine.kt:1070-1081`, `SessionPromotionAndBackupRepository.kt:1295-1330`):** `admNo`, `name`, `fatherName`, `motherName`, `dob`, `mobile`, `secondMobile`, `address`, `photoBase64`, `admissionDate`, `previousSchool`, `siblingGroupId`, and all 13 transport fields (`usesTransport`, `transportRouteId/Name`, `transportStopId/Name`, `transportTripType`, `transportMonthlyAmount`, `transportStartMonth/EndMonth`, `transportFeeOverridden/Remark/PriorMonthlyAmount/EffectiveFromMonth`).
- **Academic & financial historical records of `fromSession` (`marks`, `coScholastic`, `termInfo`, `studentAttendance`, `feeReceipts`):** Remain immutable under `oldStudentDocId` / `fromSession` for audit, report reprints, and `buildStudentSessionHistory` (`:1210-1281`).
- **Unpaid fee balance (`carriedForwardDueRs`):** Saved as `previousSessionDueAmount` on `studentFeeOverrides/fovr_{school}_{toSession}_{newStuDocId}` (`:1086-1101`).
- **Promotion audit trail (`promotionRecords` & `sessionTransitions`):** Authoritatively map `oldStudentDocId -> newStudentDocId` (`:1103-1140`).

---

## 2. Identity model

### 2.1 How `studentDocId` and `childKey` are built today

Across the Main App, student document IDs follow three incompatible patterns:

| Creation Path | Document ID Format | Source (`file:line`) | Stable Across Sessions? |
|---|---|---|---|
| **Manual Admission** | `stu_<14-char UUID hex>` | `StudentsAndMarksCloudRepository.kt:260-261` | **No** (copied to a session-prefixed ID on next promotion) |
| **Session Promotion** | `stu_<school>_<toSession>_<admNo or oldStudentDocId>` | `SessionPromotionImportBackupEngine.kt:996-999` | **No** (contains `toSession` in doc ID — changes every year) |
| **Bulk CSV/XLSX Import** | `imp_stu_<sha256(schoolId\|session\|admNo\|name).take(20)>` | `BulkStudentImportEngine.kt:1486-1494` | **No** (hashes `session` and mutable `name`) |

- **`childKey` today:** `childKey == studentDocId` 1:1 (`ChildSummaryEngine.kt:17-18, 1142`, `docs/PARENT_DATA_CONTRACT_V1.md:13-14`, `firestore.rules:1882-1883`).
- **Local UI integer key:** `StableDocId.toLong(docId)` maps each string `studentDocId` to a `Long` (`StudentEntity.id`, `SessionPromotionImportBackupEngine.kt:1071`, `SchoolUiState.studentDocIdByLongId`).

### 2.2 Does a cross-session stable ID exist today?

**No.** Verified across `StudentEntity` / `buildStudentCreatePayload` (`SessionPromotionAndBackupRepository.kt:1284-1334`), `students/{I}` rules (`firestore.rules:764-777`), `childSummaries/{I}` (`firestore.rules:1881`), and `buildStudentSessionHistory` (`SessionPromotionImportBackupEngine.kt:1210-1234`):
- `buildStudentSessionHistory` currently stitches sessions together **heuristically** by case-insensitive `admNo` match (or `name + fatherName` fallback if `admNo` is blank)!
- `admNo` itself **cannot** serve as a Firestore document ID or security primary key because:
  1. `admNo` can contain `/`, spaces, or non-ASCII characters (unsafe for Firestore path regex `^[a-zA-Z0-9_\-]{1,128}$` in `firestore.rules:1883`).
  2. `admNo` is mutable via student edit (`firestore.rules:766, 797`) and can differ or be auto-generated (`IMP-26-...` in `BulkStudentImportEngine.kt:1480-1484`).
  3. **Critical Academic Collision (`OrgAcademicRepository.kt:537-546`):** `marks`, `coScholastic`, and `termInfo` document IDs are:
     - Marks: `${studentDocId}_${subjectName}_${componentKey}` (`:538-539`)
     - Co-Scholastic: `${studentDocId}_T${termNo}_${areaCode}` (`:541-542`)
     - Term Info: `${studentDocId}_T${termNo}` (`:544-545`)  
     Because **none** of these three doc IDs include `{session}`, the data model **requires a distinct `studentDocId` per academic session** so 2027–28 marks/term remarks do not overwrite 2026–27 marks!

### 2.3 Minimal cross-session stable key proposal (`studentRootId`)

Introduce a single, additive, optional, immutable string field **`studentRootId`** (`1..128` chars, `^[a-zA-Z0-9_\-]{1,128}$`):
- **Assignment rule (zero extra writes needed for existing pre-promotion students):**
  - When a student is first admitted (or first imported), `studentRootId = studentDocId` (or if unset on legacy pre-D6 student docs, `effectiveRootId = student.studentRootId.ifBlank { oldStudentDocId }`).
  - When promoted from `fromSession` (`oldDocId`) to `toSession` (`newDocId`), the new student doc inherits `studentRootId = oldStudent.studentRootId.ifBlank { oldStudentDocId }`, and `promotionRecords/{promId}` also stores `studentRootId`.
- **Two-tier identity cleanly separated:**
  - **Session Enrolment ID (`studentDocId`):** Per-session (`stu_...`), used by `students/{I}`, `marks`, `coScholastic`, `termInfo`, `studentAttendance`, `feeReceipts`, `studentFeeOverrides`, and `childSummaries/{childKey}`.
  - **Cross-Session Root ID (`studentRootId`):** Immutable across the child's entire school tenure, enabling exact lineage queries, student session history (`buildStudentSessionHistory`), multi-session DPDP erasure (`PrivacyDpdpRepository.inspectStudentErasureInventory:617-707`), open library loan lookup (`borrowerId in [newDocId, oldDocId, ...]` or `studentRootId`), and deterministic carry-forward verification.

---

## 3. Options

> **Verified Firestore Rules Budget Baseline (measured via `node scripts/check-firestore-rules-functions.mjs firestore.rules 100` & `docs/RULES_FUNCTION_INVENTORY.md:9-13`):**
> - Total functions: **`355 / 360`** (**5 functions max headroom total**)
> - `/databases/{database}/documents`: **`88 / 88`** (**0 slots left**)
> - `/databases/{database}/documents/organisations/{O}`: **`99 / 100`** (**1 slot left**)
> - `/databases/{database}/documents/organisations/{O}/childSummaries/{I}`: **`10 / 100`** (**90 leaf slots available**; **NOTE:** placing any rule helper strictly inside a leaf `match /<col>/{I}` block costs **0** `organisations/{O}` slots and **0** DB slots, though it still counts toward total functions `<= 360`!)
> - Stripped compiled AST (`docs/RULES_FUNCTION_INVENTORY.md:13`): **`199,229 B`** (`15,771 B` under `215,000 B` soft guard; `56,771 B` under `256,000 B` Firebase hard cap).

---

### Option A — Reuse the exact same `studentDocId` across sessions (year-less student document)

1. **Description:** Stop creating new `stu_<school>_<session>_...` docs during promotion. Instead mutate the single `students/{studentDocId}` in place to `session = toSession`, `className = toClassName`, `section = toSection`, `rollNo = toRollNo` (optionally storing historical class snapshots in `promotionRecords` or a subcollection). Because `studentDocId` never changes, `childSummaries/{childKey}` (`childKey == studentDocId`), `studentInfo/{id}`, `studentDocuments/{id}`, `consentRecords/{id}`, and `studentAuthorizedPickups` stay on the same key automatically.
2. **Data model change:**
   - **Blocking collision:** `marks/{I}` (`:538`), `coScholastic/{I}` (`:541`), and `termInfo/{I}` (`:544`) doc IDs are keyed ONLY by `studentDocId` without `{session}` (`OrgAcademicRepository.kt:538-545`), and their Firestore rules (`firestore.rules:887-965`) do not even have a `session` field on `marks`, `coScholastic`, or `termInfo`! Moving `students/{id}.session` to `toSession` would **mix or overwrite** previous years' marks, co-scholastic grades, term attendance, and remarks.
   - Single-session fields on `students/{I}` (`className`, `section`, `rollNo`, `session`) lose per-session queryability (`whereEqualTo("session", fromSession)` in reports, mark-sheets, and `SchoolUiState` filtering), and break `SessionTransitionRecord` 7-day Undo (`SessionPromotionAndBackupRepository.kt:712-743`).
3. **Rules change & exact function count:**
   - Would require rewriting `marks`, `coScholastic`, `termInfo`, `students/{I}`, and `SessionTransitionRecord` schemas + rules (to add `session` keys and lift `c2('studentId')`/session immutability guards in `firestore.rules:792, 900, 933, 964`).
   - Function count impact: **+4 to +8 functions** (exceeds `355/360` total limit and risks `organisations/{O}` `99/100`), plus **massive AST churn** across already-delicate rules (`students/{I}` + `marks/{I}`).
4. **Main-app code areas:** `OrgAcademicRepository.kt`, `StudentsAndMarksCloudRepository.kt`, `SessionPromotionImportBackupEngine.kt`, `SessionPromotionAndBackupRepository.kt`, `ReportCalculations`, `MarksheetRegister`, `FeeCollectionEngine`, `StudentAttendanceRepository`. Touch count: **> 35 files**.
5. **Parent-app impact:** Zero change in `childKey` — **HOWEVER**, Parent App would suddenly see old session marks/report-card or overwritten attendance during year rollover if academic docs collide. `[UNVERIFIED: Parent App behaviour on in-place session flip not verified in repo.]`
6. **Migration of already-linked parents:** Cannot fix any school that already ran `2025-26 -> 2026-27` promotion (two `studentDocId`s already exist in `students`).
7. **Offline behaviour:** Mutating an existing `students/{id}` doc while another teacher offline is still entering last-session `fromSession` marks or receipts causes silent last-write-wins corruption across sessions.
8. **Failure modes:** Overwrites 2026–27 marks/report cards (`makeMarkDocId` collision); destroys past-session class/roll roster lookups; makes 7-day Undo near-impossible without snapshotting every `StudentEntity` field.
9. **Security / abuse analysis:** Removing session-immutability on `students/{I}` (`e3()` in `firestore.rules:792`) widens edit surface for teachers/clerks to alter historical student session assignments.
10. **DPDP / consent impact:** Preserves `consentRecords/{id}`, **but** merges multiple years of academic records onto one mutable doc without clear session scoping.
11. **Estimated task count & risk rating:** **4–5 large high-risk tasks** (>35 files). **Risk: CRITICAL / UNACCEPTABLE.**

---

### Option B — Staff-side promotion carry-forward (Main App copies `guardianUids` to `childSummaries/{newDocId}` + retires `childSummaries/{oldDocId}`)

1. **Description:** Keep per-session `studentDocId` (`students/{newDocId}`) intact. During session promotion (inside the promotion batch or an idempotent post-promotion resumable sync phase backed by `promotionRecords`), the Main App:
   - Builds the initial `toSession` `ChildSummaryPayload` for `newDocId` (for `PROMOTED`, `PROMOTED_BY_GRACE`, and `DETAINED`).
   - Copies `guardianUids` from `childSummaries/{oldDocId}` into `childSummaries/{newDocId}` (via a new **promotion-verified** Firestore rule branch).
   - Updates `childSummaries/{oldDocId}` so parents stop seeing two active cards: either marks `oldDocId` `status = "LEFT"` with a short transition `readOnlyUntilMs` (e.g., `nowMs + 7 days` or `30 days` — wait: **`LEFT` clears attendance/results/notices/diary!** See `ParentLinkRepository.kt:404-450`), OR clears `guardianUids` on `oldDocId` once `newDocId` is confirmed written (`guardianUids` present in `getAfter(newSummary)` or two-step verified sync), OR stamps `promotedToChildKey = newDocId` + expires `oldDocId` cleanly. *(Let's make the old-doc handling exact and rule-safe below!)*
   - Also triggers `busViewers/{busKey}` rebuild (`DriverBridgeViewModelExtensions.kt:498-519`) once `childSummaries/{newDocId}` holds `guardianUids`.
2. **Data model change:**
   - **Zero breaking changes** to `PARENT_DATA_CONTRACT_V1` (`schemaVersion = 1` unchanged!).
   - Optional additive fields (if we preserve a read-only transition banner or audit trail without clearing old marks):
     - `promotionRecords/{I}`: optionally store `parentLinksCarried: Bool`, `carriedGuardianCount: Int`, `studentRootId: String` (or keep `promotionRecords` schema untouched at 28 keys and track in `sessionTransitions` / `childSummaries`!).
     - `childSummaries/{I}`: optionally allow `promotedFromChildKey` / `promotedToChildKey` (`1..128` chars) in `ALLOWED_TOP_LEVEL_KEYS`, OR keep the 29 allowed keys unchanged (`firestore.rules:1881`) if we simply move `guardianUids` to `newDocId` and mark `oldDocId` (`guardianUids = []` after verified write of `newDocId`, or `status = "LEFT"` with short `readOnlyUntilMs`). Note: keeping `childSummaries` strictly within the existing 20 required + 9 optional keys means **zero changes needed in Parent App JSON parsing!**
3. **Rules change & exact function count (CRITICAL SECURITY FIX FOUND!):**
   - **Verified existing bug in `firestore.rules:1889-1891, 1915-1916`:**
     - Currently on `create` (`resource == null`), `x8` (`:1890`) allows `a.guardianUids.size() <= 4` by **any** `x6` writer (including any Teacher with `attendance:edit` or `classDiary:edit`), with **no check** that `guardianUids[1..3]` are strings and **no proof** that those UIDs came from a valid `promotionRecords` / `oldChildSummary`!
     - Conversely, if `childSummaries/{newDocId}` **already exists** (`resource != null` — e.g., retried batch or pre-created summary with `guardianUids: []`), `x8` (`:1891`) forces `a.guardianUids == resource.data.guardianUids`, and `I7` (`:438-441, 1916`) only allows shrinking `guardianUids` — **blocking carry-forward completely!**
   - **Hardened Option B Rules Design (exact scope & function count):**
     - **Total new functions: `+1` (or `+2` max) placed strictly inside leaf scope `match /childSummaries/{I}`** ->
       - `/databases/{database}/documents`: **`0` added (`88/88` unchanged)**
       - `/databases/{database}/documents/organisations/{O}`: **`0` added (`99/100` unchanged)**
       - `match /childSummaries/{I}`: `10 -> 11 or 12` (`<= 100`)
       - Total functions: `355 -> 356 or 357` (`<= 360`, well within guard)
       - Estimated Stripped AST delta: **`+650 to +1,100 B`** (`~200,300 B`, `> 14,500 B` under `215 KB` soft guard).
     - **Rule logic inside `match /childSummaries/{I}`:**
       1. **Tighten normal `create` (`x8` `:1890`):** Require `a.guardianUids.size() == 0` when `x6` creates via normal `create` (so regular teachers/clerks can NEVER inject arbitrary `guardianUids` on create — closing an existing privilege gap!). *(Verify no test fixture creates `childSummaries` directly as staff with pre-populated `guardianUids`; if any test fixture does, verify in `D6-1` probe suite first!)*
       2. **Add `function P0(a, b, c)` inside `match /childSummaries/{I}` (promotion-verified guardian carry-forward):**
          - Only active org member with `Z(O, 'sessionPromotion', a.schoolId)` (Owner or `sessionPromotion: edit`, **NOT** ordinary Teacher).
          - Payload passes `x8(...)` except `guardianUids`: specifically, **every** field valid via `x8`-content checks, plus requires `'promotionRecordId'`? Wait: to avoid adding a field to `childSummaries`! Compute deterministic `promotionRecordId`? Better: pass `promotedFromChildKey`? No — Firestore rules have `f0(a, 'promotionRecords', promId)` if `promId` is deterministic! Wait: what IS `PromotionRecord.makeDocId`? Let's check:
            - `PromotionRecord.makeDocId(schoolId, fromSession, toSession, oldStudentDocId)` uses `StableDocId.sanitizeSegment(...)`. Inside Firestore rules we cannot easily compute `StableDocId.sanitizeSegment` unless `a.promotedFromChildKey` is stored OR we use a `WriteBatch` with `getAfter()`!
            - **Wait — `WriteBatch` + `get()` / `getAfter()` trick (ZERO extra fields on `childSummaries` OR 1 clean field `lastLinkCode`):** Wait: look at `childSummaries` allowed optional keys (`firestore.rules:1881`): `'promotedFromChildKey'` is a single optional string OR even better: on `allow create, update`, can `resource` / `promotionRecords` prove lineage? If `childSummaries` adds optional field **`promotedFromChildKey`** (`<= 128`) AND optional **`promotionRecordId`** (`<= 160`) (or `promotedFromChildKey` + deterministic check? No, `promotionRecordId` allows direct single-`get()` lookup: `let pr = get(f0(O, 'promotionRecords', a.promotionRecordId)).data; let oldCs = get(f0(O, 'childSummaries', pr.oldStudentDocId)).data;`!).
            - Let's trace **exact `get()` cost** of `let pr` + `let oldCs`:
              - `Z(O, 'sessionPromotion', ...)` reads `K(O)` (`1` `get()`).
              - `get(promotionRecords/{promotionRecordId})` (`1` `get()`).
              - `get(childSummaries/{pr.oldStudentDocId})` (`1` `get()`).
              - Total = **`3` `get()`s** (well under Firestore's `10`-`get()` limit, **0** collection scans!).
              - Checks enforced by Firestore Rules:
                - `pr.schoolId == a.schoolId`
                - `pr.newStudentDocId == I` (matches target `{childKey}`!)
                - `pr.decision in ['PROMOTED', 'PROMOTED_BY_GRACE', 'DETAINED']`
                - `oldCs.schoolId == a.schoolId`
                - `a.guardianUids == oldCs.guardianUids` (or if `resource != null && resource.data.guardianUids.size() > 0`, `a.guardianUids` merges/equals `oldCs.guardianUids` cleanly without dropping an already-linked new parent!).
                - **Zero trust in client UID list!** Staff cannot invent a UID — Firestore verifies verbatim equality against `oldSummary.guardianUids` anchored by a committed `promotionRecord`!
       3. **Retiring `childSummaries/{oldDocId}` cleanly after carry-forward:**
          - Using `I7` (`firestore.rules:438-441, 1916`, already used by `removeLinkedGuardian`? Wait: `I7` paired with `d1(O, J())` requires `settings: edit`, whereas `sessionPromotion: edit` might not have `settings: edit`!).
          - So in the same promotion-carry rule (or on `update` of `oldDocId` with `Z(O, 'sessionPromotion', E().schoolId)`): allow `sessionPromotion: edit` (or `Owner`) to clear `guardianUids = []` on `oldDocId` ONLY IF `existsAfter(f0(O, 'childSummaries', newChildKey))` proves `oldDocId`'s `guardianUids` are already present in `newChildKey`'s `guardianUids` (in the same `WriteBatch`), OR mark `oldDocId` `status = 'LEFT', readOnlyUntilMs = now + 7d/30d`!
          - **Wait:** Clearing `guardianUids` on `oldDocId` ONLY AFTER `newDocId` has `guardianUids` in the same `WriteBatch` guarantees **atomic zero-gap handoff** and keeps `oldDocId` summary intact (Wait: if `oldDocId` has `guardianUids = []`, Parent App stops seeing two cards immediately; if parents need 30-day read-only access to old report card, keep `guardianUids` on `oldDocId` ONLY if Parent App handles `promotedToChildKey`, otherwise clear `guardianUids` on `oldDocId` so parents don't get 2 cards!).
4. **Main-app code areas:**
   - `SessionPromotionImportBackupEngine.kt` (`PromotionBatchPlan` / `NewSessionStudentPlan` + `SessionTransitionRecord` rollback IDs)
   - `SessionPromotionAndBackupRepository.kt` (read existing `childSummaries` meta for promoted students or run carry-forward step, update `undoOrRollbackTransition`)
   - `ParentBridgeViewModelExtensions.kt` / `ChildSummaryPublisher.kt` + `DriverBridgeViewModelExtensions.kt` (republish `busViewers`!)
   - `ChildSummaryEngine.kt` (optional `promotedFromChildKey` / `promotionRecordId` or pure contract-compatible payload)
   - `SessionPromotionScreen` (UI progress + retry pill if carry-forward partial failure).
5. **Parent-app impact:** **NONE required** for core continuity (`guardianUids` simply appear on `childSummaries/{newDocId}` via the existing `collectionGroup("childSummaries").whereArrayContains("guardianUids", uid)` listener!). Parent App seamlessly displays the child's new class, section, roll no, and live `toSession` data on first sync without any app update!
6. **Migration of already-linked parents:** Can be run by Owner as a one-tap **"Carry Forward Parent Links & Student Records"** utility inside Main App reading existing `promotionRecords`!
7. **Offline behaviour:**
   - **Important constraint:** Firestore `get()`/`exists()` inside security rules evaluates against **server state** when queued batches sync, and rules reading cross-doc `get(promotionRecords/...)` + `get(childSummaries/oldKey)` require `promotionRecords` + `childSummaries/{oldKey}` to exist on the server (or in the **same** `WriteBatch` via `existsAfter` / `getAfter`!).
   - Because `applySessionStartAndPromotionBatched` writes `promotionRecords` in batches of `25` students (`~75` ops), doing carry-forward in a **post-transition resumable phase (or same chunked batch if `oldChildSummary` is read in memory / fetched online before carry)** must avoid `get()` failing offline when `oldSummary` wasn't cached. Wait: `childSummaries` are **NOT** kept in a live listener on Main App (`ParentLinkRepository.kt:32`). So Main App MUST be **online** to fetch which students even *have* `childSummaries/{oldDocId}` with `guardianUids.isNotEmpty()`, OR check `childSummaries` batch-by-batch online right after promotion commits (with persistent retry banner in `SessionTransitionRecord` if staff promoted offline!).
8. **Failure modes:**
   - Staff runs promotion offline (`Network offline`): `students` & `promotionRecords` queue in local Firestore cache, but `childSummaries` carry-forward needs a server read of `childSummaries/{oldDocId}` (unless already cached) -> mitigated by tracking `parentCarryStatus = PENDING | COMPLETED | PARTIAL` on `sessionTransitions/{id}` and showing a `"Complete Parent Link Carry-Forward"` action card whenever online.
   - Mid-batch failure after 200/400 students: resumable & idempotent per `oldDocId -> newDocId` pair!
   - `busViewers` stale after promotion: resolved by calling `scheduleBusViewersSyncForBus` for every active route after `childSummaries` carry-forward finishes.
9. **Security / abuse analysis:**
   - Strict zero-trust rule: `P0` verifies `Z(O, 'sessionPromotion', schoolId)` AND verifies `promotionRecord` matches `oldStudentDocId -> newStudentDocId` AND enforces `request.resource.data.guardianUids == get(oldChildSummary).data.guardianUids`. Even a compromised Teacher account cannot forge `guardianUids`. Closing the existing `x8` `guardianUids.size() <= 4` create loophole **strictly hardens** existing security!
10. **DPDP / consent impact:** Minimal & compliant — no new personal data leaves the school or expands visibility; existing `guardianUids` (already verified via one-time link code) merely continue viewing their same child across the academic session boundary. Consent withdrawal checks (`consentRecords` `PARENT_APP` & `PHOTO_USE`) carry forward in Section 8!
11. **Estimated task count & risk rating:** **2 clean tasks** (`D6-1` Rules + Promotion Continuity Engine/Repo; `D6-2` Secondary Collections + BusViewers + Undo + Migration/Retry UI). **Risk: LOW–MEDIUM.**

---

### Option C — Pointer-based parent re-claim (`promotedToChildKey` on `childSummaries/{oldDocId}`)

1. **Description:** During promotion, Main App creates empty `childSummaries/{newDocId}` (`guardianUids = []`) and stamps `promotedToChildKey = newDocId` (and optionally `promotionRecordId`) on `childSummaries/{oldDocId}`. When the Parent App opens, it detects `promotedToChildKey` on `oldDocId` and performs an atomic 2-doc `WriteBatch` to add `request.auth.uid` to `childSummaries/{newDocId}.guardianUids` and optionally remove itself from `childSummaries/{oldDocId}.guardianUids`.
2. **Data model change:**
   - Requires adding `promotedToChildKey` (`String`, optional, `<= 128` chars) to `childSummaries/{I}` schema (`PARENT_DATA_CONTRACT_V1.md`, `ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS`, `firestore.rules:1881`).
   - Requires Parent App client update to recognize `promotedToChildKey` and execute the self-claim `WriteBatch`.
3. **Rules change & exact function count:**
   - Needs `+1` helper inside `match /childSummaries/{I}` (e.g. `P1(a)` checking `me() in get(oldSummary).data.guardianUids`, `get(oldSummary).data.promotedToChildKey == I`, `a.guardianUids == d.guardianUids + [p()]`, `d.guardianUids.size() < 4`, `c8(['guardianUids', 'updatedAtMs'])`, and `get(oldSummary).data.schoolId == d.schoolId`).
   - Plus requires either loosening/extending `x8` on `oldDocId` to let `sessionPromotion: edit` set `promotedToChildKey` without wiping the doc.
   - Function count: `+1 to +2` inside `match /childSummaries/{I}` (`0` in `organisations/{O}` `99/100`, `0` in `DB` `88/88`, `356–357 / 360` total). Stripped AST delta: **`~+800–1,200 B`**.
4. **Main-app code areas:** `ChildSummaryEngine.kt`, `ChildSummaryPublisher.kt`, `SessionPromotionAndBackupRepository.kt`, `ParentBridgeViewModelExtensions.kt`.
5. **Parent-app impact:** **BREAKING / BLOCKING DEPENDENCY** — every parent running an older Parent App version stays stuck on `childSummaries/{oldDocId}` until they update from Play Store and open the app! (`[UNVERIFIED: Parent App release cadence and min-supported version gating are in a separate repository.]`)
6. **Migration of already-linked parents:** Can only prompt them once both Main App stamps `promotedToChildKey` AND Parent App ships and runs the re-claim code.
7. **Offline behaviour:** Main App must publish both `childSummaries/{newDocId}` (empty guardians) and `oldDocId.promotedToChildKey`. Parent App cannot re-claim while offline (`transaction`/`WriteBatch` rule `get()` needs online round-trip when parent opens app). Also **creates a race condition with `busViewers`:** until a parent physically opens their Parent App to re-claim `newDocId`, Main App has `guardianUids = []` on `newDocId` — so **`busViewers` omits that parent and live bus tracking breaks after April promotion until the parent opens the app!**
8. **Failure modes:**
   - Parents who don't open the Parent App for 2 weeks or haven't updated it lose live bus tracking (`busViewers`) immediately.
   - If `guardianUids` was already modified or `newDocId` hit `4` guardians, re-claim can fail.
   - `x8` merge updates (`ChildSummaryPublisher.kt:196-214`) must be careful not to wipe `promotedToChildKey` if `oldDocId` is ever synced again.
9. **Security / abuse analysis:** If `promotedToChildKey` on `oldDocId` is writable by `x6` (`fees:edit`, `attendance:edit`, etc.) without checking `promotionRecords`, a rogue teacher could point a child's `oldDocId` to a different child's `newDocId`! Thus Option C *still* needs a `promotionRecords` verification check on setting `promotedToChildKey` (`1` more `get()`), making its rule complexity **higher** than Option B while giving worse UX.
10. **DPDP / consent impact:** Even if Parent App hasn't updated, `oldDocId` remains readable indefinitely unless auto-expired, and consent withdrawal in Main App requires re-carrying `consentRecords` separately anyway.
11. **Estimated task count & risk rating:** **3+ tasks across TWO repositories** (Main + Parent). **Risk: HIGH** (companion-app version lock + `busViewers` cold-gap).

---

### Option D — Hybrid Recommended Architecture: Promotion-Verified Staff Carry-Forward (Option B core) + `promotedToChildKey` Audit Pointer + Bulk QR/Link-Code Invite Slips + `studentRootId`

1. **Description:** Combines the zero-downtime strengths of **Option B** with institutional resilience:
   - **Primary automatic path (Zero Parent App Update Required):** During/immediately after promotion, Main App executes **Promotion-Verified Staff Carry-Forward** — atomically copying `guardianUids` from `childSummaries/{oldDocId}` into `childSummaries/{newDocId}` (authenticated against `promotionRecords/{promId}` in `firestore.rules`), publishing the fresh `toSession` summary, **rebuilding `busViewers/{busKey}` immediately** so bus tracking works on Day 1, and detaching `guardianUids` from `childSummaries/{oldDocId}` (`status = "LEFT"` or `guardianUids = []` — configurable/deterministic) after confirming `newDocId` holds the UIDs in the same `WriteBatch` (`getAfter`).
   - **Lineage & Auxiliary Carry:** Adds immutable `studentRootId` on promoted `students` & `promotionRecords`, and batch-carries `studentInfo`, `studentDocuments`, `consentRecords`, and active `studentAuthorizedPickups` in the same resumable post-promotion pipeline (plus handles `libraryLoans` & recurring `studentFeeOverrides` cleanly — see Section 8).
   - **Audit / Fallback Pointer (`promotedToChildKey` optional) & Printable QR/Link-Code Slips:** For **unlinked** students, edge cases where carry-forward was skipped offline, or parents who bought a new phone over summer holidays, Main App adds **Bulk Printable QR / Link-Code Slips PDF** (by class/section) directly from the existing `parentLinkCodes` pipeline (`D7` synergy in `docs/audit/PROPOSED_TASK_SPLIT.md:72`), and records `childSummaries/{oldDocId}.promotedToChildKey` as an informational pointer if old summary stays read-only.
2. **Data model change:**
   - `schools/{S}/students/{I}`: optional `studentRootId` (`String`, `<= 128`, immutable once set).
   - `promotionRecords/{I}`: optional `studentRootId` (`String`, `<= 128`), `parentLinksCarried` (`Boolean`, optional) or tracked on `sessionTransitions/{I}`.
   - `childSummaries/{I}`: optional `promotionRecordId` (`<= 160`) OR `promotedFromChildKey` (`<= 128`) strictly for promotion carry-forward verification (or `promotedToChildKey` if read-only old summary is kept — see Section 9 Q2). Core 20 required + 9 existing optional fields remain **100% backward-compatible with `schemaVersion = 1`**.
   - `studentInfo`, `studentDocuments`, `consentRecords`, `studentAuthorizedPickups`: optional `studentRootId` / `carriedFromStudentId` (or pure doc-keyed copy matching existing strict key-count rules!). Keeping existing strict schemas untouched avoids burning Firestore Rules AST bytes!
3. **Rules change & exact function count:**
   - Inside `match /childSummaries/{I}` (`10 -> 12` leaf functions; **`0` added to DB `88/88`**, **`0` added to `organisations/{O}` `99/100`**; total **`357/360`**):
     - Tighten `x8` normal `create` (`resource == null`): `a.guardianUids.size() == 0` on the regular `x6` path.
     - Add leaf helper `P0` for promotion-verified carry-forward (`allow create, update`): requires `Z(O, 'sessionPromotion', a.schoolId)`, `x8`-valid content, `promotionRecords/{promId}` verifying `oldStudentDocId -> I` & active promotion decision (`PROMOTED | PROMOTED_BY_GRACE | DETAINED`), and `a.guardianUids == oldSummary.guardianUids` (or superset preserving already-linked UIDs on `toSession`).
     - Add leaf branch (inside `allow update` of `childSummaries/{I}`, or `P1` helper) allowing `Z(O, 'sessionPromotion', E().schoolId)` to cleanly detach/retire `childSummaries/{oldDocId}` ONLY when `existsAfter(childSummaries/{newDocId})` proves every old `guardianUid` is present on `{newDocId}` (zero accidental orphaning!).
   - Inside `schools/{S}/students/{I}` (`12 -> 12` or `13`): allow optional `studentRootId` string (`<= 128`, immutable on update) in `v2()`/`w0()`/`y4()`.
   - Zero rule changes needed for `studentInfo`, `studentDocuments`, `consentRecords`, or `studentAuthorizedPickups` if copied docs conform strictly to their existing schemas (Wait: check who has permission to copy them! Look at `firestore.rules:295, 2240, 2287, 2327, 1653`:
     - `studentInfo`: `f9(O, 'students', 'studentRegister', V())` (`students:edit` OR `studentRegister:edit` OR `OWNER`)
     - `studentDocuments`: `f9(O, 'students', 'studentRegister', V())`
     - `consentRecords`: `f9(O, 'students', 'studentRegister', V()) || d1(O, V())`
     - `studentAuthorizedPickups`: `Z(O, 'studentRegister', V())`!
     - **IMPORTANT VERIFIED FINDING:** A user who has **only** `sessionPromotion: edit` (without `students: edit` / `studentRegister: edit`) can write `students` (`y3`, `:781`), `promotionRecords` (`:1124`), `studentFeeOverrides` (`:1122`), and `sessionTransitions` (`:1545`), **but CANNOT write `studentInfo`, `studentDocuments`, `consentRecords`, or `studentAuthorizedPickups`** under current rules! Either (a) Gate the auxiliary copy UI/action on Owner or `canEditStudents && canEditStudentRegister` (and prompt Owner to resume if a non-Owner promoted without those perms), OR (b) Add `|| q(e, 'sessionPromotion')` to those rules (costs AST bytes — option (a) is cleaner and preserves least-privilege RBAC!)).
   - Estimated Stripped AST delta: **`+1,100 to +1,600 B`** -> `~200,800 B` (safely `~14,200 B` below `215 KB` soft guard).
4. **Main-app code areas:** `SessionPromotionImportBackupEngine.kt`, `SessionPromotionAndBackupRepository.kt`, `SessionPromotionImportBackupViewModelExtensions.kt`, `ParentBridgeViewModelExtensions.kt`, `ChildSummaryPublisher.kt`, `DriverBridgeViewModelExtensions.kt`, `StudentInfoCloudRepository.kt`, `StudentDocumentRepository.kt`, `PrivacyDpdpRepository.kt`, `RemarksPtmGateRepository.kt`, `ChildSummaryEngine.kt`, plus new `PromotionContinuityOrchestrator.kt` & optional `ParentInviteSlipPdfGenerator.kt`.
5. **Parent-app impact:** **Zero mandatory change** for April 2027 continuity; Parent App keeps working Day 1. Optional lightweight future Parent App enhancement: show an `"Annual Session Rolled Over to 2027–28"` badge when `promotedFromChildKey` is present `[UNVERIFIED: Parent App codebase outside workspace]`.
6. **Migration of already-linked parents:** Built directly into the same idempotent `PromotionContinuityOrchestrator`: scans `promotionRecords` (filtered by `toSession == currentSession`), detects any `oldStudentDocId` that still has `childSummaries/{oldDocId}.guardianUids.isNotEmpty()` or uncarried `studentInfo`/`studentDocuments`/`consentRecords`/`pickups`, and migrates them in one tap!
7. **Offline behaviour:**
   - Core promotion (`students`, `promotionRecords`, `studentFeeOverrides`, `sessionTransitions`) remains 100% offline-resumable (`:1002-1005`).
   - Continuity carry-forward (`childSummaries` + `busViewers` + `studentInfo`/`Documents`/`Consent`/`Pickups`) requires reading `childSummaries/{oldDocId}` and secondary docs not kept in permanent listeners, so if promoted offline it saves `continuityPending = true` on `sessionTransitions/{id}` and runs as soon as the device is online (or on next Owner app open).
8. **Failure modes & mitigations:**
   - Partial network drop mid-carry: Chunked (`<= 25` students/batch) + deterministic IDs + server-side idempotency (`if new already has guardianUids`, skip; only detach old once `new` is guaranteed present).
   - Non-Owner lacks `studentRegister:edit`: Pre-flight check warns before promotion or marks auxiliary carry `"Owner action needed"` without failing student promotion or parent link carry.
   - 7-day Undo triggered: Undo lists (`SessionTransitionRecord`) record `carriedAuxiliaryDocIds` / `continuityUndone` so Undo restores `oldDocId.guardianUids` and removes newly created `toSession` copies.
9. **Security / abuse analysis:**
   - Tightens existing `childSummaries` `create` loophole (`x8` `:1890`).
   - Cross-doc `get()` proof anchors every guardian carry to a committed `promotionRecord` + `oldSummary`.
   - Batch-atomic `existsAfter` guard prevents orphan-stripping `oldSummary.guardianUids` without proving `newSummary` received them.
10. **DPDP / consent impact:**
    - Carries `consentRecords` **verbatim** (`GIVEN` stays `GIVEN`, **`WITHDRAWN` stays `WITHDRAWN`** so `PHOTO_USE` / `WHATSAPP` / `PARENT_APP` suppression never regresses on promotion!).
    - Respects `PARENT_APP` consent withdrawal: if `isStudentPhotoConsentWithdrawn == true`, `photoUrl` stays suppressed on `childSummaries/{newDocId}`; if `PARENT_APP` consent is `WITHDRAWN`, consider gating/flagging carry-forward `[see Section 9 Q8]`.
11. **Estimated task count & risk rating:** **2–3 focused Main-App tasks (`D6-1`, `D6-2`, `D6-3`)**, 0 blocking Parent App releases. **Risk: LOW.**

---

## 4. Comparison table

| Option | Rules Functions Added (by scope) | Rules Stripped-AST Est. (`199,229 B` base, `<215 KB` soft) | Parent UX | School-Staff UX | Data Risk | Migration Effort (Existing Linked) | Reversibility | Time (Est.) |
|---|---|---|---|---|---|---|---|---|
| **A: Same `studentDocId` across sessions** | `+4..+8` total (risks `360` cap & `org 99/100`) | `+3,500..+6,000 B` (`~203–205 KB`) | Seamless **only** if academic collisions fixed; breaks on history | Seamless after migration; breaks session tabs offline | **CRITICAL** (`marks` / `termInfo` / `coScholastic` docId collisions overwrite past years!) | **High** (cannot merge already-split 2025-26/26-27 docs cleanly) | **Very Low** (destructive schema rewrite) | 4–6 wks |
| **B: Staff-side carry-forward** | `+1..+2` in `childSummaries/{I}` (`0` DB, `0` org, `356–357/360` total) | `+650..+1,100 B` (`~200.3 KB`) | **Zero Parent App update needed**; Day-1 continuity + `busViewers` | Automatic post-promotion step; retry banner if promoted offline | **Low** (atomic `WriteBatch` + `promotionRecords` proof; no mark collision) | **Low** (1-tap Owner backfill from `promotionRecords`) | **High** (7-day Undo restores `oldSummary` & deletes `newSummary`) | 1–2 wks (`2` tasks) |
| **C: Pointer `promotedToChildKey` re-claim** | `+1..+2` in `childSummaries/{I}` (`0` DB, `0` org, `356–357/360` total) | `+800..+1,200 B` (`~200.4 KB`) | **Degraded** until Parent App updated & opened; `busViewers` gap | Promotion easy, but parents call school if app outdated | **Medium–High** (`busViewers` drops inactive parents; teacher pointer spoofing risk unless checked) | **Medium** (Main backfill + forced Parent App rollout) | **Medium** | 2–3 wks across **2 repos** |
| **D: Hybrid (Option B core + `studentRootId` + Audit Pointer + Bulk QR Slips)** *(Recommended)* | `+2` in `childSummaries/{I}`, `0` in `org`/`DB` (`357/360` total) | `+1,100..+1,600 B` (`~200.8 KB`) | **Best**: Day-1 automatic continuity + instant `busViewers` + QR fallback on new phone | Automatic carry-forward + 1-click Backfill + printable class QR slips | **Lowest** (tightens `x8` create hole; preserves `consentRecords` withdrawals; resumable batches) | **Low** (unified 1-tap Owner backfill + QR slips) | **High** (Undo-safe + Remote Config kill-switches) | 2–3 wks (`3` tasks in Main App) |

---

## 5. Recommendation

### Primary Recommendation: **Option D — Promotion-Verified Staff Carry-Forward + `studentRootId` + Printable QR/Link-Code Fallback**

1. **Why Option D wins decisively:**
   - **Zero companion-app deployment deadlock:** Unlike Option C, Option D works immediately with the **already-shipped Parent App** because `childSummaries/{newDocId}` carries `guardianUids` under existing `schemaVersion = 1` (`PARENT_DATA_CONTRACT_V1.md`), and `busViewers/{busKey}` immediately includes all linked parents for live bus tracking (`BusLiveAndViewersModels.kt`).
   - **Preserves academic session immutability:** Unlike Option A, Option D never touches `OrgAcademicRepository`'s `{studentDocId}_{subject}_{component}` / `_T{termNo}` doc IDs (`OrgAcademicRepository.kt:538-545`), avoiding any risk of overwriting prior-session marks, co-scholastic grades, or attendance.
   - **Fits comfortably inside the tight `firestore.rules` budget:** By placing the `P0`/`P1` carry-forward helpers inside the leaf `match /childSummaries/{I}` block (`10 -> 12` functions), we spend **`0` of the `1` remaining `organisations/{O}` slot** (`99/100`), **`0` of `DB` (`88/88`)**, stay at **`357 / 360`** total functions, and stay `~14 KB` below the `215 KB` stripped-AST soft guard.
   - **Closes an existing security gap:** Tightening `x8` create (`firestore.rules:1890`) to disallow arbitrary `guardianUids` on regular `x6` creates while requiring `promotionRecords` + `oldSummary` verification on `P0` actually *improves* security posture.
   - **Solves the whole student record, not just parent links:** `studentRootId` + batch carry-forward heals `studentInfo`, `studentDocuments`, `consentRecords` (fixing the DPDP photo withdrawal regression!), `studentAuthorizedPickups`, recurring `studentFeeOverrides`, and `libraryLoans` open-book awareness.

### Fallback Mechanism: **Bulk Printable Class-Wise QR / Link-Code Slips (Main App)**
- If a school promoted offline and hasn't run online continuity sync yet, if `childSummaries/{oldDocId}` never existed (unlinked parent), or if a parent changed phones/numbers over the summer break, staff can print class-wise **Parent Invite Slips PDF** (generating reusable/single-use `parentLinkCodes` for any unlinked child in 2 taps) as an immediate manual fallback.

### Explicit List of Uncertainties
1. `[UNVERIFIED: Parent App codebase is in a separate repository not present in this workspace.]` Exact UI behaviour of Parent App if both `oldDocId` and `newDocId` transiently hold `guardianUids` simultaneously (we assume duplicate cards appear in `collectionGroup("childSummaries")`, so our design atomically removes `guardianUids` from `oldDocId` once `newDocId` is populated unless Owner chooses a 30-day archive mode).
2. `[UNVERIFIED: Parent App & Transport App handling of LEFT status on promotion vs cleared guardianUids.]` Whether Parent App shows a helpful "Switched to 2027–28" message or silently removes the `oldDocId` card when `guardianUids` is cleared via `arrayRemove`/removal is inferred from `firestore.rules:2464` (`p() in resource.data.guardianUids`), not directly verified in Parent App source.
3. `[UNVERIFIED: BusSummaryEngine.kt exact session filtering on `allStudents` was not opened in this turn.]` `DriverBridgeViewModelExtensions.kt:442, 474` passes `state.allStudents.filter { it.schoolId == schoolLongId }` without filtering by `session` into `BusViewerEngine.buildViewers`; `BusSummaryEngine` should be verified in `D6-1` so promoted `toSession` + old `fromSession` active students do not double-count inside `busSummaries` rosters!
4. **Live `firestore.rules` probe impact:** Tightening `x8` (`:1890`) to require `guardianUids.size() == 0` on regular `x6` creates must be tested against existing probes in `tests/rules-decisions.snapshot.json` and `firestore.parent-link-contract.test.js` (`v1-*.json` fixtures) to confirm no existing differential probe assumes an `x6` teacher can create a `childSummaries` doc with pre-populated `guardianUids`.
5. **Scale on large schools (1,500–3,000 students):** One-shot batch fetching `childSummaries` for 2,000 students via individual `get()`s costs 2,000 reads (`~1–2s` if concurrent in chunks vs `.whereEqualTo("schoolId", schoolId)` paginated `limit(250)` list query). Using a paginated `schoolId == S` query on `childSummaries`, `studentInfo`, `studentDocuments`, and `consentRecords` (`studentInfo` & `studentDocuments` & `consentRecords` already have `list` rules `q9(O, 'students', 'studentRegister', J())` and `childSummaries` has `e6(O)` = school member `list`!) keeps promotion continuity under **~10 paginated queries total** instead of 2,000+ point reads!

---

## 6. Migration plan

### 6.1 Phase A — Already-Linked Parents (Schools That Already Promoted e.g. `2025-26 -> 2026-27`)

Because pilot has **not** started (`USER` context / `KNOWN_LIMITATIONS.md`) or only test/early orgs may have promoted data, migration is still completely safe and idempotent:
1. **Backfill Entry Point (Owner-Only Maintenance Card in Settings / Session Promotion Screen):**
   - Triggered automatically (one-time prompt if `promotionRecords` exist for `currentSession` without a continuity marker) or manually via **"Sync Promoted Parent Links & Records"**.
   - **Step 1 (Read):** One-shot paginated `get` of `promotionRecords` where `toSession == currentSession` and `newStudentDocId != ""` (`PROMOTED | PROMOTED_BY_GRACE | DETAINED`).
   - **Step 2 (Detect Orphaned Links & Records):** Paginated query (`limit(250)`) on `childSummaries`, `studentInfo`, `studentDocuments`, `consentRecords`, and `studentAuthorizedPickups` where `schoolId == S`. Match against `oldStudentDocId -> newStudentDocId`.
   - **Step 3 (Repair Batches):**
     - For every pair where `oldChildSummary.guardianUids.isNotEmpty()` and `newDocId` is missing those `guardianUids`: run atomic `WriteBatch` chunks (`<= 25` pairs/batch):
       1. Set/update `childSummaries/{newDocId}` via rule `P0` (`guardianUids = merged old + new`, `promotionRecordId = pr.id`, fresh `toSession` snapshot).
       2. Detach `guardianUids = []` on `childSummaries/{oldDocId}` (via rule `P1` checking `existsAfter(newDocId)` has the UIDs), OR keep `oldDocId` read-only with `promotedToChildKey` if that option is chosen.
       3. Also update `parentLinkCodes` where `childKey == oldDocId` and `!revoked && usesLeft > 0` (`revoke` old code or issue/display active state cleanly).
     - Copy missing `studentInfo/{newDocId}`, `studentDocuments/{newDocId}`, `consentRecords/{newDocId}`, and active `studentAuthorizedPickups` (`new pkp_{newDocId}_...` docs).
     - Stamp `studentRootId` onto `students/{newDocId}` (set to `oldStudent.studentRootId.ifBlank { oldDocId }`).
   - **Step 4 (Transport Re-sync):** Call `scheduleBusSummarySyncForSchool` and `scheduleBusViewersSyncForBus` for all active routes so `busViewers` immediately picks up the carried `guardianUids`.

### 6.2 Phase B — Very First Live Promotion (April 2027)

1. **Before Confirming Promotion (Pre-Flight Check in Promotion Wizard):**
   - Display a **Continuity Preview Card** showing counts:
     - `X` students with linked parents (`childSummaries` guardians will move automatically)
     - `Y` students with `studentInfo` / `studentDocuments` / `consentRecords` / `pickups`
     - `Z` students with **open library books or unpaid library fines** (explicit alert!)
     - If caller lacks `students:edit` or `studentRegister:edit` (required for secondary docs), warn clearly before running.
   - If device is **offline**, warn: *"Students & promotions will save offline; Parent App links & detailed records will auto-sync as soon as internet reconnects."*
2. **During Promotion (`applySessionStartAndPromotionBatched`):**
   - Stamp `studentRootId` directly inside `buildStudentCreatePayload` (`SessionPromotionAndBackupRepository.kt:1284-1334`).
   - Carry recurring `studentFeeOverrides` fields (`concessionTypeId`, `installmentPlanId`, plus `previousSessionDueAmount`) if Owner enabled *"Carry concessions/installment plans"*.
   - Write `promotionRecords` + `sessionTransitions` (`continuityStatus = "PENDING"`).
3. **Immediately After Batch Commit (Resumable Continuity Phase):**
   - Run `PromotionContinuityOrchestrator.executeForTransition(orgId, transitionId)` in chunks of `25` students:
     - Carry `childSummaries` (`guardianUids` + fresh `toSession` payload + atomic detach on `oldDocId`), `studentInfo`, `studentDocuments`, `consentRecords`, `studentAuthorizedPickups`.
     - Trigger `scheduleBusViewersSyncForBus` & `scheduleBusSummarySyncForSchool`.
     - Record all newly created/modified doc IDs inside `sessionTransitions/{id}` (`continuityCarriedSummaryIds`, `continuityDetachedSummaryIds`, `continuityCreatedAuxiliaryRefs`) so **7-day Owner Undo** stays 100% clean, and flip `continuityStatus = "COMPLETED"`.
4. **Post-Promotion Verification & Recovery:**
   - Show confirmation banner: *"2027–28 started: 412 students promoted, 189 Parent App links carried forward, 0 failed."*
   - If any batch fails mid-way (network drop), keep a persistent `"Resume Parent Link & Record Carry-Forward (12 remaining)"` card on Home / Session Promotion screen until `continuityStatus == "COMPLETED"`.

---

## 7. Step plan

Following `docs/audit/PROPOSED_TASK_SPLIT.md` (`<= ~20–25` files/task, strict rules/test parity):

### `D6-1` — Firestore Rules Guard + `studentRootId` + Core Parent Link Carry-Forward
- **Scope:**
  - Add additive `studentRootId` to `StudentEntity` / `PromotionRecord` / `students/{I}` rules.
  - Add promotion-verified `childSummaries/{I}` carry-forward (`P0`) + atomic detach (`P1`) in `firestore.rules`, tightening normal `x6` create to `guardianUids.size() == 0`.
  - Wire `ChildSummaryPublisher` / `ParentLinkRepository` / `SessionPromotionAndBackupRepository` / `SessionPromotionImportBackupViewModelExtensions` + `scheduleBusViewersSyncForBus` after promotion.
  - Update `undoOrRollbackTransition` (`SessionPromotionAndBackupRepository.kt:712-778`) to reverse carried `childSummaries` & `guardianUids`.
- **Files (~12–16 files):** `firestore.rules`, `SessionPromotionImportBackupEngine.kt`, `SessionPromotionAndBackupRepository.kt`, `SessionPromotionImportBackupViewModelExtensions.kt`, `ChildSummaryEngine.kt`, `ChildSummaryPublisher.kt`, `ParentLinkRepository.kt`, `ParentBridgeViewModelExtensions.kt`, `DriverBridgeViewModelExtensions.kt`, `StudentsAndMarksCloudRepository.kt`, `tests/*` (`rules-decisions.snapshot.json`, emulator & JVM tests).
- **`firestore.rules` Changes & Plain-Language Rule Guard:**
  - **Hard Limits Guard:** `dbScope` **MUST stay `88/88`**, `organisations/{O}` **MUST stay `99/100`** (put `P0`/`P1` strictly inside leaf `match /childSummaries/{I}`), `total` **MUST stay `<= 360`** (`~357`), `strippedAst` **MUST stay `< 215,000 B`** (`~200.8 KB`).
  - Run `node scripts/check-firestore-rules-functions.mjs firestore.rules 100` & `scripts/check-firestore-rules-size.mjs` after every rule edit.
- **Test Plan:**
  - **Differential snapshot suite (`tests/rules-decisions.snapshot.json`):** 0 unexpected diffs across all existing probes; update only intentionally tightened `x6`-create-with-guardians probe (if any) and add positive + negative probes for `P0`/`P1` (wrong schoolId, missing `promotionRecord`, forged UID not in `oldSummary`, non-`sessionPromotion` role, valid Owner/`sessionPromotion` carry + detach).
  - **Emulator tests:** End-to-end promotion batch -> carry-forward `WriteBatch` -> Parent `collectionGroup` query sees `newDocId` and does NOT see `oldDocId` -> `busViewers` update.
  - **Robolectric / JVM tests:** `PromotionContinuityEngineTest`, `UndoTransitionReversesGuardianCarryTest`, `BulkImportStudentRootIdTest`.
- **Remote Config Feature Flags (snake_case, matching `AppCheckManager.kt:173-189` / `AppCheckPolicy` pattern):**
  - `promotion_continuity_v2_enabled` (default `true` in D6-1 release; `false` = instant kill-switch reverting to pre-D6 behaviour without app update)
  - `promotion_carry_parent_links_enabled` (default `true`; disables automatic `childSummaries` carry-forward independently if an edge-case issue arises)

### `D6-2` — Auxiliary Collections Carry-Forward (`studentInfo`, `studentDocuments`, `consentRecords`, `Pickups`, `FeeOverrides`, `Library` Visibility) & Owner Migration Tool
- **Scope:**
  - Implement resumable `PromotionContinuityOrchestrator` carrying `studentInfo`, `studentDocuments`, `consentRecords` (preserving `WITHDRAWN`!), active `studentAuthorizedPickups`, and optional fee concessions/installment plans (`concessionTypeId`, `installmentPlanId`) onto `newStudentDocId`.
  - Extend `ChildSummaryEngine.buildLibraryBlock` (`ChildSummaryEngine.kt:1793-1796`) / `LibraryRepository` lookup to match `borrowerId in knownStudentDocIdsForRoot` (i.e. `newStudentDocId` + `oldStudentDocId` linked via `promotionRecords` / `studentRootId`), so open books & fines stay visible across promotion without duplicating `libraryLoans`.
  - Update `PrivacyDpdpRepository.inspectStudentErasureInventory` (`:617-707`) to discover all historical `studentDocId`s sharing the same `studentRootId`!
  - Add 1-tap **Owner Backfill & Incomplete Continuity Resume UI** in Session Promotion / Settings.
- **Files (~14–18 files):** `PromotionContinuityOrchestrator.kt` (new), `StudentInfoCloudRepository.kt`, `StudentDocumentRepository.kt`, `PrivacyDpdpRepository.kt`, `RemarksPtmGateRepository.kt`, `LibraryRepository.kt`, `FeeModels.kt`, `ChildSummaryEngine.kt`, `SessionPromotionAndBackupRepository.kt`, `SessionPromotionScreen` UI files, tests.
- **`firestore.rules` Changes & Plain-Language Rule Guard:**
  - **Zero `firestore.rules` changes needed** if carried docs use existing field contracts and orchestrator checks `canEditStudents && canEditStudentRegister` before copying auxiliary collections (`consentRecords`, `studentInfo`, `studentDocuments`, `studentAuthorizedPickups`). *(Optional `+0 B` AST delta!)*
- **Test Plan:**
  - **Emulator tests:** Verify copied `studentInfo`, `studentDocuments`, `consentRecords`, `studentAuthorizedPickups` pass existing strict schema rules (`G3`, `w7`, `E4`).
  - **Robolectric / JVM tests:** Verify DPDP `PHOTO_USE` withdrawal stays enforced on `newStudentDocId` after promotion; verify open `libraryLoans` from `fromSession` still surface on `toSession` `childSummaries.library`; verify Undo cleanly deletes copied auxiliary docs.
- **Remote Config Feature Flags:**
  - `promotion_carry_auxiliary_docs_enabled` (default `true`)
  - `promotion_carry_concessions_enabled` (default `true`)

### `D6-3` — Bulk Printable QR / Link-Code Slips Fallback & Multi-Session `BusViewer` Cleanup
- **Scope:**
  - Verify & harden `BusSummaryEngine` / `BusViewerEngine` session scoping (`[UNVERIFIED: verify BusSummaryEngine session filter]`) so promoted students never double-count with `fromSession` `ACTIVE` rows.
  - Add class/section **Bulk Printable Parent Invite Slips PDF** (reusing `PdfTypographyAndMoneyHelper` + existing `ParentLinkRepository.createLinkCode`) for unlinked or post-promotion re-linking fallback.
- **Files (~8–10 files):** `BusLiveAndViewersModels.kt`, `BusSummaryEngine.kt`, `DriverBridgeViewModelExtensions.kt`, `ParentBridgeViewModelExtensions.kt`, `ParentInviteSlipPdfGenerator.kt` (new), Parent Hub UI, tests.
- **`firestore.rules` Changes:** None (`0` functions, `0 B` AST).
- **Remote Config Feature Flag:** `promotion_qr_fallback_slips_enabled` (default `true`).

### Rollout & Rollback Summary
- **Rollout:** Ship rules (`D6-1`) first (100% backward-compatible with old Main/Parent builds since `guardianUids = []` tighten only blocks unauthorized creates, and `P0`/`P1` only activate on new carry-forward writes). Then release Main App update with Remote Config flags defaulted `true` (`promotion_continuity_v2_enabled`, etc.).
- **Emergency Rollback:** Flip `promotion_continuity_v2_enabled = false` (or `promotion_carry_parent_links_enabled = false`) in Firebase Remote Config (0 APK hotfix needed), and if within 7 days of an affected school's promotion, Owner can run 7-day Undo (`undoSessionStartAsOwner`) or re-run `PromotionContinuityOrchestrator` in idempotent repair mode once fixed.

---

## 8. Collections to carry forward besides parent links

| Collection | Current Key & Foreign Keys (`file:line`) | Normal Writer & Rule (`firestore.rules`) | Minimal Carry Rule on Promotion (`PROMOTED`, `PROMOTED_BY_GRACE`, `DETAINED`) | What Must NOT Carry |
|---|---|---|---|---|
| **`studentInfo`** | `docId = studentDocId`; field `studentId` (`StudentInfoCloudRepository.kt:48-49`) | `StudentInfoCloudRepository` (`students:edit \| studentRegister:edit \| OWNER`, `u9` & `G3`, `firestore.rules:2221-2242`) | **Copy full doc** to `studentInfo/{newDocId}` setting `studentId = newDocId`, `updatedByUid = me()`, `updatedAtMs = now`, updating `previousAcademic.previousClass/Result/Percentage/AttendanceDays` if desired. Preserve `pen`, `apaarId`, `aadhaarLast4`, bank, caste/category/facilities! | Never overwrite `studentInfo/{oldDocId}` (keep for audit). Do **NOT** carry for `LEFT` or `PASSED_OUT`. |
| **`studentDocuments`** | `docId = studentDocId`; field `studentId` (`StudentDocumentRepository.kt:165-166`) | `StudentDocumentRepository` (`students:edit \| studentRegister:edit \| OWNER`, `u9` & `w7`, `firestore.rules:2284-2289`) | **Copy full `entries` map** to `studentDocuments/{newDocId}` (`studentId = newDocId`) so verified birth certs, caste/income certs, Aadhaar copies, and `originalHeld` custody flags stay visible. | Do **NOT** fabricate missing docs; copy only existing entries; skip `LEFT` / `PASSED_OUT`. |
| **`consentRecords`** | `docId = studentDocId`; field `studentId` (`PrivacyDpdpRepository.kt:213-214`) | `PrivacyDpdpRepository` (`students:edit \| studentRegister:edit \| settings:edit \| OWNER`, `w7`, `firestore.rules:2323-2330`) | **Carry verbatim** to `consentRecords/{newDocId}` (`GIVEN`, `WITHDRAWN`, `PENDING`, `evidenceNote`, `withdrawalReason`, `recordedAtMs`). **Critical:** Carrying `WITHDRAWN` guarantees `isStudentPhotoConsentWithdrawn(newDocId)` & `WHATSAPP`/`PARENT_APP` blocks do NOT silently reset on April 1! | Never upgrade a `WITHDRAWN` consent back to `GIVEN` automatically! Flag annual consent notice renewal separately if DPDP notice version changed. |
| **`studentAuthorizedPickups`** | `docId = pkp_{studentId}_{ts}_{uuid6}`; field `studentId` (`RemarksPtmGateRepository.kt:800`) | `RemarksPtmGateRepository` (`studentRegister:edit \| OWNER`, `E4`, `firestore.rules:1642-1655`) | **Copy ONLY `active == true` pickup records** to new docs `pkp_{newDocId}_{ts}_{uuid6}` with `studentId = newDocId`, `className = toClass`, `section = toSection`, `rollNo = toRoll`. | **Never** carry revoked/closed pickups (`active == false`), and **never** carry `gatePasses` (dated historical gate events) or `LEFT`/`PASSED_OUT` students! |
| **`libraryLoans`** | `docId = lloan_...`; field `borrowerId == studentDocId` (`LibraryRepository.kt:396-406`) | `LibraryRepository` (`stock:edit \| settings:edit \| OWNER`, `H2` & `H4`, `firestore.rules:2419-2442`) | **DO NOT duplicate `libraryLoans` docs** (would double-count books & fines!). Instead: (Option 1 — clean read-side): Resolve loans by `borrowerId in studentLineageDocIds` (using `studentRootId` / `promotionRecords` chain) inside `ChildSummaryEngine.buildLibraryBlock` (`:1793-1796`) & Library clearance checks; (Option 2 — pre-promotion warning): Warn staff during promotion preview of all unreturned books / unpaid fines (`status == ISSUED \|\| fineStatus == PENDING`). | **Never** copy/duplicate `RETURNED` loans or create duplicate `ISSUED` loan docs (breaks `libraryBooks.activeLoanByAccession` 1:1 invariant, `LibraryRepository.kt:425`). |
| **`studentFeeOverrides`** | `docId = fovr_{school}_{toSession}_{studentDocId}`; field `studentId` (`FeeModels.kt:534-535`) | `SessionPromotionAndBackupRepository` / `FeesRepository` (`fees \| sessionPromotion \| stock \| OWNER`, `firestore.rules:1109-1111, 1122`) | Today carries ONLY `previousSessionDueAmount` (`SessionPromotionImportBackupEngine.kt:1086-1101`). Extend (behind Owner toggle) to also carry **`concessionTypeId`** (staff ward / sibling / RTE exemption) & **`installmentPlanId`** onto `fovr_{school}_{toSession}_{newDocId}` when configured as recurring. | **Never** carry one-off `stockDueCharges` (already included in `carriedForwardDueRs` if unpaid!), **never** carry one-time manual `cellOverrides` unless explicitly opted in, and **never** carry `feeReceipts` (`feeReceipts` belong strictly to the session & receipt ledger where money was paid). |

### Collections / Records That MUST Strictly NOT Carry Forward
- **Historical `fromSession` Academic & Attendance Records:** `schools/{S}/marks`, `markEditLogs`, `coScholastic`, `termInfo`, `studentAttendance`, `studentAttendanceEditLogs`, `marksheetRegisters`.
- **Financial & Stock Ledgers:** `feeReceipts`, `feeAuditLogs`, `stockTransactions`, `cashBookEntries`.
- **Session Events & Logs:** `gatePasses`, `visitorEntries`, `studentRemarks`, `schoolCertificates` (TCs / Bonafide / Character certs issued in prior session), `birthdayWishes`, `childBusStatus` (8-day TTL).
- **Separated / Graduated Students:** `LEFT` (unless re-admitted via `StudentLeavingRepository.executeReadmitPlan`) and `PASSED_OUT` (Alumni) students **must NOT** create `toSession` students or carry active pickups/documents/parent links forward. *(Note: `DETAINED` students **DO** stay in school in `toSession` — see Section 9 Q1!)*

---

## 9. Questions for the owner

Plain Hindi / English 1-line decision questions for the School Owner / Product Owner before starting `D6-1`:

1. **Detained Students (फेल / उसी कक्षा में रुके छात्र):** When a student is marked **DETAINED** (repeating the same class in the new session), should their Parent App link, documents, and info carry forward automatically just like **PROMOTED** students? *(Default recommended: **Yes**)*
2. **Old Session Card in Parent App (पुराने सत्र का डेटा):** On April 1, after the parent is automatically moved to the new class (`2027–28`), should the old class card (`2026–27`) **disappear immediately** so the parent only sees 1 clean card, or stay visible read-only for 30 days (may show 2 cards in current Parent App)? *(Default recommended: **Disappear immediately — keep 1 clean card**)*
3. **Section / Roll Number Change (सेक्शन या रोल नंबर बदलाव):** If a student's section changes during promotion (e.g., `4-A` -> `5-B`), should the parent stay auto-linked without needing any teacher re-approval? *(Default recommended: **Yes**)*
4. **TC / `LEFT` / `PASSED_OUT` Students (TC कटने या पास-आउट होने पर):** For **LEFT** or **12th/Top-Class PASSED_OUT** students, confirm parent links must **NOT** carry to the new session (existing 30-day fee-view window only for `LEFT`, zero active notices/homework). *(Default recommended: **Confirm No Carry**)*
5. **Mid-Session Admitted or Left-Behind Students (बाद में प्रमोट किए गए छात्र):** If the Owner promotes most classes on April 1 and promotes/moves remaining `NEEDS_REVIEW` students 2 weeks later, should carry-forward also run automatically for those late promotions? *(Default recommended: **Yes**)*
6. **Fee Concessions & Installment Plans (फ़ीस छूट / स्टाफ़ चाइल्ड / RTE):** Besides previous-year unpaid dues, should permanent concessions (`concessionTypeId`, e.g., Staff Ward / Sibling / EWS discount) and `installmentPlanId` automatically carry forward into the new session? *(Default recommended: **Yes, with an on/off checkbox**; one-off month overrides reset)*
7. **Authorised Gate Pickups (गेट से बच्चे को लेने वाले अभिभावक):** Should active authorised pickup persons (`Mama / Chacha / Auto driver`) automatically carry forward into the new class so Gate Security doesn't have to re-enter photos? *(Default recommended: **Yes, active pickups only**)*
8. **DPDP Parent Consent Carry-Forward (DPDP सहमति और फोटो रोक):** Should a parent's previous **Photo / WhatsApp / Parent App consent & withdrawal** carry forward silently across years, or prompt teachers once a year to re-confirm paper consent forms while still keeping any prior `WITHDRAWN` photo block enforced? *(Default recommended: **Keep `WITHDRAWN` strictly enforced + carry status, optional yearly reminder**)*
9. **Unreturned Library Books During Promotion (लाइब्रेरी की बकाया किताबें / जुर्माना):** Should unreturned books (`ISSUED`) and pending fines from the old session continue to block/warn library issue AND show in the parent's new-session Parent App card automatically? *(Default recommended: **Yes**)*
10. **Fallback Printable QR / Link-Code Slips (नए फ़ोन / अनलिंक्ड अभिभावक के लिए QR स्लिप):** Do you want a 1-click **"Print Class Parent-Link QR Slips PDF"** button after promotion for parents who still haven't installed the app or changed their phone? *(Default recommended: **Yes**)*

---

## 10. Risks and non-goals

### 10.1 Key Risks
- **Firestore Rules AST & Slot Ceiling (`99/100` org scope, `355/360` total):** Adding rules anywhere in `organisations/{O}` would leave `0` org-level slots for future modules. All D6 rules **must** live inside leaf `match /childSummaries/{I}` and pass `check-firestore-rules-functions.mjs`, `check-firestore-rules-size.mjs`, and the `2,637+` differential snapshot suite with zero regressions.
- **Offline Promotion Promotion-vs-Continuity Split:** Offline devices can batch-write `students` + `promotionRecords`, but cannot read uncached `childSummaries/{oldDocId}` from Firestore server while offline. Must track `continuityStatus = PENDING` visibly so carry-forward completes reliably once online.
- **`studentRegister:edit` Permission Mismatch:** A sub-admin holding `sessionPromotion:edit` without `studentRegister:edit` can promote students (`y3`) and move parent links (`P0`), but cannot copy `studentAuthorizedPickups` (`firestore.rules:1653`), `studentInfo` (`:2240`), or `studentDocuments` (`:2287`). Requires explicit Owner pre-flight warning and Owner resume support.
- **`BusSummaryEngine` Session Double-Counting:** Must verify in `D6-1` that leaving `fromSession` students `ACTIVE` alongside newly created `toSession` students does not duplicate riders in `busSummaries` (`DriverBridgeViewModelExtensions.kt:442, 474`).
- **Companions Offline (`Parent App`):** Until Parent App repo updates (if ever desired for cosmetic banners), Main App cannot rely on Parent App executing any client-side migration logic (handled safely by choosing Option D!).

### 10.2 Explicit Non-Goals (Out of Scope for D6)
- **No Parent App (`com.vivek.schoolparent`) or Transport App changes required** for promotion continuity to function on Day 1.
- **No Cloud Functions / Blaze billing triggers:** Everything executes strictly inside authenticated Main App client `WriteBatch` operations guarded by Firestore Security Rules (`docs/PARENT_DATA_CONTRACT_V1.md:5`).
- **No retroactive mutation of `fromSession` marks, attendance, receipts, or certificates:** Past-session records remain strictly immutable under `oldStudentDocId`.
- **No breaking change to `childSummaries` (`schemaVersion = 1`):** All 20 required fields stay intact; no Parent App schema break.
- **No automated WhatsApp/SMS Cloud API integration:** Fallback invite slips use printable PDF / existing Android share sheet only.

---

## सारांश (हिंदी) — अनुभाग 5 और 9 का मुख्य निचोड़

### अनुभाग 5: अनुशंसित समाधान (Option D — हाइब्रिड सुरक्षित कैरी-फ़ॉरवर्ड)
- **मुख्य विकल्प (Option D):** नया सत्र शुरू (Promotion) करते समय प्रत्येक छात्र की नई सत्र आईडी (`students/{newDocId}`) और पुराने सत्र के अंक/फ़ीस रिकॉर्ड पूरी तरह सुरक्षित रहेंगे, लेकिन **Main App स्वयं एक सुरक्षित बैच में `childSummaries` के माता-पिता के लिंक (`guardianUids`) पुराने रिकॉर्ड से नए रिकॉर्ड में स्थानांतरित कर देगा** और पुराने कार्ड से लिंक हटा देगा — ताकि माता-पिता को बिना किसी **Parent App अपडेट** के पहले दिन से ही नई कक्षा, उपस्थिति, होमवर्क, फ़ीस और **बस लाइव ट्रैकिंग (`busViewers`)** दिखती रहे।
- **अन्य आवश्यक डेटा और सुरक्षा:** साथ ही छात्र की स्थाई पहचान (`studentRootId`) जोड़ी जाएगी और `studentInfo` (PEN/APAAR/बैंक), `studentDocuments`, `consentRecords` (DPDP सहमति व **फोटो पर लगी रोक**), `studentAuthorizedPickups` (सक्रिय गेट पिकअप), स्थायी फ़ीस छूट और अन-लौटाई लाइब्रेरी किताबों की जानकारी भी नए सत्र में आगे जाएगी।
- **फ़ायरस्टोर नियम (Rules) की सुरक्षा:** `childSummaries` में एक नया प्रूफ़ नियम लगेगा जो जाँचेगा कि कैरी-फ़ॉरवर्ड केवल `Owner / sessionPromotion` अधिकार वाला व्यक्ति ही कर सकता है और UID हूबहू `promotionRecords` से जुड़े पुराने कार्ड से मेल खाते हैं (कोई फ़र्ज़ी पेरेंट UID नहीं जोड़ सकता)। `organisations/{O}` स्कोप (`99/100`) का **0 नया स्लॉट** खर्च होगा।
- **बैकअप विकल्प (Fallback):** जिन अभिभावकों का ऐप पहले से लिंक नहीं था या जिन्होंने नया फ़ोन लिया है, उनके लिए कक्षा-वार **प्रिंट करने योग्य QR / लिंक-कोड पर्चियों (PDF)** की सुविधा मिलेगी।

### अनुभाग 9: स्कूल मालिक / प्रोडक्ट ओनर से मुख्य प्रश्न (हाँ / नहीं में उत्तर के लिए)
1. क्या **DETAINED** (उसी कक्षा में रोके गए) छात्रों के पेरेंट लिंक व डॉक्यूमेंट्स भी नई कक्षा/सत्र में आगे ले जाएँ? *(सुझाव: हाँ)*
2. नई कक्षा में जुड़ने के बाद Parent App से **पिछले सत्र का पुराना कार्ड तुरंत हटा दें** ताकि माता-पिता को केवल 1 साफ़ कार्ड दिखे? *(सुझाव: हाँ)*
3. प्रमोशन में **सेक्शन या रोल नंबर बदलने** पर भी क्या माता-पिता बिना दोबारा अप्रूवल के जुड़े रहें? *(सुझाव: हाँ)*
4. **TC / LEFT और पास-आउट (`PASSED_OUT`)** छात्रों के लिंक अगले सत्र में आगे **न** जाएँ — इसकी पुष्टि करें। *(सुझाव: हाँ, आगे न जाएँ)*
5. सत्र शुरू होने के 1–2 हफ्ते बाद प्रमोट किए गए बचे छात्रों के लिए भी क्या यह ऑटो-लिंक चले? *(सुझाव: हाँ)*
6. क्या स्थायी **फ़ीस छूट (`concessionTypeId` जैसे स्टाफ़/भाई-बहन छूट) और किस्त प्लान** भी अगले सत्र में स्वतः आगे ले जाएँ? *(सुझाव: हाँ, विकल्प के साथ)*
7. क्या **सक्रिय अधिकृत गेट पिकअप व्यक्ति (`studentAuthorizedPickups`)** भी अगले सत्र में स्वतः आगे जाएँ? *(सुझाव: हाँ)*
8. क्या **DPDP सहमति और 'फोटो उपयोग पर रोक (`WITHDRAWN`)'** बिना बदले नए सत्र में सख्ती से लागू रहे? *(सुझाव: हाँ, रोक अनिवार्य रूप से लागू रहे)*
9. क्या पिछले सत्र की **बाकी लाइब्रेरी किताबें व जुर्माना** नए सत्र की पेरेंट ऐप में भी दिखते रहें? *(सुझाव: हाँ)*
10. क्या प्रमोशन के बाद अनलिंक्ड पेरेंट्स के लिए **1-क्लिक कक्षा-वार QR लिंक पर्ची PDF** भी चाहिए? *(सुझाव: हाँ)*
