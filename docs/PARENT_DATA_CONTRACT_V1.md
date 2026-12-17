# Parent Data Contract v1 (`childSummaries` & `parentLinkCodes`)

> **Status:** Active (Main App Staff-Side Writer — TASK C1)
> **Scope:** Main App (`com.vivek.schoolreportcard`) client-side publishing + Firestore rules & collection-group index for the read-only Parent App (`com.vivek.schoolparent`).
> **Cloud Functions:** None (Blaze is not enabled; all summary writes are performed by authorized school staff on the Main App client, and guardian self-linking uses a tightly scoped atomic Firestore `WriteBatch` rule).

---

## 1. Document Paths & Database

- **Firebase Project & Named Firestore Database:** Same Firebase project and named Firestore database (`ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`).
- **Child Summary Document:**
  `organisations/{orgId}/childSummaries/{childKey}`
  - `childKey` = stable Firestore student document ID (`students/{childKey}`).
  - One document per student; `schoolId` is stored inside the document.
- **Guardian Link Code Document:**
  `organisations/{orgId}/parentLinkCodes/{code}`
  - `code` = 8-character ambiguity-free uppercase code (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`).

---

## 2. Exact `childSummaries/{childKey}` Schema (`schemaVersion = 1`)

### Top-Level Fields (Strict Allow-List)

| Field | Type | Required | Constraints / Notes |
|---|---|---|---|
| `schemaVersion` | `Int` | Yes | Must be `1` |
| `orgId` | `String` | Yes | Matches path `{orgId}` |
| `schoolId` | `String` | Yes | Stable school Firestore docId |
| `schoolDisplayName` | `String` | Yes | Full school display name (`1..120` chars) |
| `childKey` | `String` | Yes | Matches path `{childKey}` |
| `childName` | `String` | Yes | Student name (`1..100` chars) |
| `className` | `String` | Yes | Class name (`0..40` chars) |
| `section` | `String` | Yes | Section (`0..12` chars) |
| `rollNo` | `Int` | Yes | Non-negative integer |
| `photoUrl` | `String` | No | Optional `https://` URL (`<= 512` chars) only if already hosted; **never** base64 blobs |
| `status` | `String` | Yes | `"ACTIVE"` or `"LEFT"` |
| `readOnlyUntilMs` | `Long` | Yes | `0` when `ACTIVE`; `leavingDate + 30 days` (epoch ms) when `LEFT` |
| `guardianUids` | `List<String>` | Yes | Linked Firebase Auth UIDs (`0..4` max). Preserved by merge writes. |
| `updatedAtMs` | `Long` | Yes | Epoch ms (`>= 2020-01-01`, `<= request.time + 5 min`) |
| `summaryHash` | `String` | Yes | SHA-256 hex digest over normalized content blocks (excludes `updatedAtMs`, `guardianUids`, `summaryHash`, `lastLinkCode`) |
| `truncated` | `Boolean` | Yes | `true` if any array/body was trimmed to stay under the byte cap |
| `attendance` | `Map` | Yes | Current-month summary + up to 14 recent days |
| `fees` | `Map` | Yes | Due summary + last 5 receipts + up to 18 pending month labels |
| `results` | `List<Map>` | Yes | Up to 3 published exam summaries |
| `notices` | `List<Map>` | Yes | Up to 10 active notices (truncated body) |
| `diary` | `List<Map>` | Yes | Up to **60** recent class/section diary entries (raised from 20 in M17; trimmed > 20 first under byte pressure) |
| `nextEvent` | `Map` | No | Optional nearest upcoming holiday / exam / event |
| `transport` | `Map` | No | Optional assigned route (`busName`, `busNumber`, `stopName`, M11 `busKey`, and M17 `stopId`, `pickupOrder`, `dropOrder`, `shift`, `pickupTime`, `dropTime`) |
| `curriculum` | `List<Map>` | No | Optional (M9) class-level syllabus progress for current session (`<= 12` subjects); omitted when no plans or `LEFT` |
| `library` | `Map` | No | Optional (M9) student's open library loans (`<= 5`) & pending fine in PAISE; omitted when none or `LEFT` |
| `timetable` | `Map` | No | Optional (M17) weekly class+section timetable (`updatedAtMs`, `days` <= 7, `periods` <= 10; zero teacher PII, zero substitutions); omitted when empty or `LEFT` |
| `calendar` | `List<Map>` | No | Optional (M17) next `<= 20` upcoming school holidays, events, exam start dates, and PTM dates from today (IST); omitted when empty or `LEFT` |
| `lastLinkCode` | `String` | No | Optional `6..8`-char code written solely during atomic parent self-link redemption |

### Nested Compact Blocks

- **`attendance`** (5 keys):
  - `monthIso` (`YYYY-MM`), `present` (`Int`), `absent` (`Int`), `leave` (`Int`), `recentDays` (`List<{ date: "YYYY-MM-DD", status: "P"|"A"|"L"|"H" }>`, max 14).
- **`fees`** (4 required + 3 optional keys):
  - Required: `totalDue` (`Int`, includes net accrued late fine if any), `nextDueDate` (`YYYY-MM-DD` or `""`), `lastReceipts` (`List<{ receiptNo, date, amount, mode }>`, max 5, non-cancelled only), `pendingMonths` (`List<String>`, max 18).
  - Optional (included ONLY when active/non-zero; internal concession reasons, scholarship names, sibling details, and approval notes are NEVER published): `lateFinePaise` (`Int >= 0`), `nextInstallmentDueDate` (`YYYY-MM-DD`), `nextInstallmentAmountPaise` (`Int >= 0`).
- **`results`** (max 3 items):
  - `{ examName, date, totalObtained, totalMax, percent, grade }`.
- **`notices`** (max 10 items):
  - `{ id, title (<=100), shortBody (<=240), date }`.
- **`diary`** (max 10 items):
  - `{ id, date, subject (<=60), shortText (<=240) }`.
- **`nextEvent`** (optional, 3 keys):
  - `{ title (<=100), date, kind }`.
- **`transport`** (optional, 3–4 keys):
  - `{ busName, busNumber, stopName, busKey? }`. (`busKey` is an optional M11 additive string `<= 64` chars matching `busSummaries/{busKey}` / `busLive/{busKey}` so the future Parent App can look up live bus status via `organisations/{orgId}/busLive/{busKey}`. Never driver/conductor names, phone numbers, or salaries.)

### Hard Size Cap & Truncation

- Target hard cap: **`90,000` UTF-8 bytes** (strictly under the `100 KB` contract limit and `1 MiB` Firestore document limit; measured worst-case full M17 summary ≈ `24.4 KB`).
- If a summary exceeds `90,000` bytes, `ChildSummaryEngine` progressively trims in deterministic M17 order and sets `truncated = true`:
  1. **Oldest `diary` entries beyond 20** (`60 -> 40 -> 20`)
  2. **`calendar` items down to 10** (`20 -> 10`) — **`timetable` is kept intact**
  3. Notice bodies (`300 -> 140`) & diary text (`200 -> 120`)
  4. Oldest notices & diary entries (`10/20 -> 5 -> 2 -> 0`)
  5. Oldest `attendance.recentDays` (`31 -> 14 -> 7 -> 0`)
  6. Per-exam `results[].subjects` (oldest exams trimmed first)
  7. `curriculum` & `library.openLoans`
  8. Oldest `fees.pendingMonths`, `fees.lastReceipts`, and `fees.installments` (emergency floor only)

---

## 2A. Additive fields (M8)

All M8 enhancements are **strictly additive** under `schemaVersion = 1`. Every new field is **optional**, so older Parent App builds continue reading v1 documents without breaking, and pre-M8 documents remain valid under `firestore.rules`.

| Location | Field / Cap | Type & Unit | Constraint / Behaviour |
|---|---|---|---|
| Top-level | `publishedAtMs` | `Long` (epoch ms, optional) | Publish timestamp (`>= 2020-01-01`, `<= request.time + 5 min`). **Excluded from `summaryHash`** so republishing identical data is a no-op (`UNCHANGED`). |
| `attendance` | `recentDays` | `List<{ date, status }>` | Cap raised **`14 -> 31`** (most recent 31 days). |
| `fees` | `lastReceipts` | `List<{ receiptNo, date, amount, mode }>` | Cap raised **`5 -> 10`** (non-cancelled only). **`amount` & `totalDue` remain in RUPEES** (unchanged). |
| `fees` | `installments` | `List<{ dueDate, amountPaise, paid }>` (optional) | Max **12** items; **`amountPaise` in PAISE**. Emitted **only** when the school's `FeePolicyConfig.installmentPolicy.enabled == true`. |
| `fees` | `policyNote` | `String` (optional) | Max **120** chars. School-editable parent fee policy note, scrubbed of phone/Aadhaar/PAN PII; omitted when blank. |
| `results` | `results` + `subjects` | `List<Map>`, optional `subjects[{ name, obtained, max }]` | Exam cap raised **`3 -> 5`**; optional per-subject breakdown capped at **12** subjects per exam. |
| `diary` | `kind`, `dueDate`, `shortText` | `kind`: `"HOMEWORK"` \| `"NOTE"` (optional); `dueDate`: ISO date (optional) | `shortText` cap tightened to **`<= 200`** chars. `dueDate` emitted only when valid `YYYY-MM-DD`. |
| `notices` | `pinned`, `shortBody` | `pinned`: `Boolean` (optional) | Pinned notices sort first (`pinned: true`; omitted when false). `shortBody` cap raised **`240 -> 300`** chars. |

- **Canonical rich fixture:** `tests/fixtures/parent-link/v1-rich.json` (all 6 legacy pre-M8 fixtures remain intact for backwards-compatibility verification).
- **Publish trigger audit:** see `docs/PARENT_SUMMARY_TRIGGERS.md` for every Main App mutation path that republishes `childSummaries`.

---

## 2B. Additive fields (M9)

All M9 enhancements are **strictly additive** under `schemaVersion = 1`. Both top-level blocks are **optional**, so pre-M9 Parent App builds keep working unmodified and all 7 pre-M9 contract fixtures remain valid under `firestore.rules`. Money is strictly in **PAISE** (`*Paise` suffix) and dates are ISO `yyyy-MM-dd` in **`Asia/Kolkata` (IST)**.

| Location | Field | Type & Unit | Constraint / Behaviour |
|---|---|---|---|
| Top-level | `curriculum` | `List<Map>` (optional) | Max **12** entries, one per subject of the child's **current** class for the active session, sorted alphabetically by subject (deterministic; overflow dropped after 12). Computed via `CurriculumProgressEngine.evaluatePlan` (single source of truth). Each item: `{ subject (1..40), completedChapters (int >= 0), totalChapters (int >= 0), percentDone (int 0..100), nextChapterTitle? (1..80), nextPlannedEnd? (ISO yyyy-MM-dd) }`. **Class-level only** — never includes teacher names, `teacherNote`, `completedByUid`, or other classes. **Omitted** when the class has no curriculum plan or when `status == "LEFT"` / archived. |
| Top-level | `library` | `Map` (optional) | Only **this child's** library activity (`borrowerType == STUDENT`, `borrowerId == childKey`). Computed via `LibraryPolicyEngine.computeStudentClearance` + `LibraryDateEngine.overdueDays` (IST). Shape: `{ openLoans: List<{ title (1..80), dueDate (ISO yyyy-MM-dd), overdue (Boolean) }> (max 5, overdue & earliest due date first), openCount (int >= 0), overdueCount (int 0..openCount), pendingFinePaise? (long >= 0, PAISE; omitted when 0) }`. Never includes accession numbers, borrower lists, other students, or staff loans. **Omitted** when `openCount == 0 && pendingFinePaise == 0` or when `status == "LEFT"` / archived. |

### Sample M9 Additive JSON (`tests/fixtures/parent-link/v1-rich-m9.json`)

```json
"curriculum": [
  { "subject": "Hindi", "completedChapters": 10, "totalChapters": 10, "percentDone": 100 },
  {
    "subject": "Maths",
    "completedChapters": 6,
    "totalChapters": 12,
    "percentDone": 50,
    "nextChapterTitle": "Fractions and Decimals",
    "nextPlannedEnd": "2026-12-22"
  }
],
"library": {
  "openLoans": [
    { "title": "Panchatantra Stories", "dueDate": "2026-12-05", "overdue": true },
    { "title": "Junior Science Encyclopedia", "dueDate": "2026-12-18", "overdue": false }
  ],
  "openCount": 2,
  "overdueCount": 1,
  "pendingFinePaise": 500
}
```

- **Byte-cap trimming:** If a document approaches `90,000` UTF-8 bytes, `ChildSummaryEngine` also trims `curriculum` and `library.openLoans` after older notices/diary/attendance/results if needed and sets `truncated = true`.
- **Merge deletion:** When a child's `curriculum` or `library` block becomes absent (e.g., last book returned + fine cleared, last plan deleted, or student marked `LEFT`), `ChildSummaryPublisher` explicitly emits `FieldValue.delete()` for `"curriculum"` / `"library"` inside its merge write so stale blocks never linger.
- **Canonical M9 fixture:** `tests/fixtures/parent-link/v1-rich-m9.json` (all 7 pre-M9 fixtures untouched).

---

## 2C. Additive field (M11 — Live Bus `busKey` Reference)

- **Field:** `transport.busKey` (`String`, optional, `1..64` chars) — omitted when blank or student is not assigned to a transport route (`usesTransport == false` or `status == "LEFT"`).
- **Purpose:** Lets the companion Parent App read `organisations/{orgId}/busLive/{busKey}` directly (point `get` / listener only while authorized via `organisations/{orgId}/busViewers/{busKey}`) and fetch stop coordinates from `transport`.
- **Never included:** Driver name, driver phone, driver licence number, or live GPS history.
- **Canonical M11 fixture:** `tests/fixtures/parent-link/v1-rich-m11.json` (all pre-M11 fixtures remain untouched and valid).

---

## 2D. Additive fields (M17 — Transport Stop Details, Timetable, Calendar & 60-Entry Diary)

All M17 enhancements are **strictly additive** under `schemaVersion = 1`. Every new block/field is optional so older Parent App builds ignore them gracefully and all pre-M17 fixtures remain valid.

| Location | Field / Cap | Type | Constraint / Behaviour |
|---|---|---|---|
| `transport` | `stopId`, `pickupOrder`, `dropOrder`, `shift`, `pickupTime`, `dropTime` | `String?`, `Int?`, `Int?`, `String?`, `String?`, `String?` | All optional. `stopId` (`<= 64`, matches `busRoutes.shifts[].stops[].stopId`), `pickupOrder`/`dropOrder` (`0..99`), `shift` (`"MORNING"` \| `"EVENING"` \| `"BOTH"`), `pickupTime`/`dropTime` (`"HH:mm"` or omitted). Preserves existing `busName`/`busNumber`/`stopName`/`busKey`. |
| Top-level | `timetable` | `Map` (optional) | `{ updatedAtMs: Long, days: List<{ day: 1..7 (Mon=1), periods: List<{ n: 1..12, subject: <=40, time: <=11 ("08:00-08:40" or ""), breakAfter?: Boolean }> (<= 10) }> (<= 7) }`. Current-session permanent class+section schedule only; **ZERO teacher names/IDs/phones**; **ZERO substitutions**; omitted when empty or `LEFT`; typical size `<= 3,500 B`. |
| Top-level | `calendar` | `List<Map>` (optional) | Max **20** upcoming items from today (`Asia/Kolkata` IST) onward: `{ dateIso: "yyyy-MM-dd", endDateIso?: "yyyy-MM-dd" (> dateIso), title: 1..60, kind: "HOLIDAY"\|"EVENT"\|"EXAM"\|"PTM"\|"OTHER" }`. Merges school holidays, half-working/special events, exam start dates (**no rooms/seating/invigilators**), and PTM dates scoped to whole school or the child's class/section (**no attendee/call PII**). Omitted when empty or `LEFT`. |
| Top-level | `diary` cap | `List<Map>` | Cap raised to **60** entries for homework history; oldest entries beyond 20 are trimmed first if the document nears `90,000` UTF-8 bytes. |

- **Public bus route sibling doc:** `organisations/{orgId}/busRoutes/{busKey}` — see `docs/BUS_ROUTES_CONTRACT.md`.
- **Bus Contract v1.1 (TASK D7a):** Linked guardians may also point-`get` shift-specific `childBusStatus/{childKey}_{yyyyMMdd}_M` (Morning) and `childBusStatus/{childKey}_{yyyyMMdd}_E` (Evening) alongside legacy `{childKey}_{yyyyMMdd}` (including 1-`get()` missing-doc "Waiting"), and read optional `busLive/{busKey}` `statusCode` (`RUNNING | DELAYED | BREAKDOWN | ARRIVED | ENDED`) & `statusNoteCode` (`TRAFFIC | TYRE | ENGINE | OTHER`) enums — see `docs/BUS_CONTRACT_V1_1.md` and `docs/FOLLOWUP_T9_AND_PBUS.md`.
- **Merge deletion:** When `timetable` or `calendar` becomes empty (or student transitions to `LEFT`), `ChildSummaryPublisher` and `ParentLinkRepository.minimalLeftUpdate` explicitly emit `FieldValue.delete()` for `"timetable"` and `"calendar"`.
- **Canonical M17 fixture:** `tests/fixtures/parent-link/v1-rich-m17.json` (all pre-M17 fixtures untouched).

---

## 3. Strictly Forbidden Data (Zero PII Leakage)

Both `ChildSummarySanitizer` (client builder) AND `firestore.rules` (`hasKeysOpt` allow-list) prevent the following from ever appearing in `childSummaries`:

- Aadhaar / UIDAI numbers (12-digit patterns scrubbed in free text)
- PAN card numbers (`[A-Z]{5}[0-9]{4}[A-Z]` scrubbed in free text)
- Any parent, student, teacher, or driver phone/mobile numbers (10-digit Indian phone patterns scrubbed)
- Father/mother names, residential addresses, caste/category, bank details
- Staff salary/payroll data or account balances
- Internal remarks, disciplinary notes, concession reasons/remarks, medical notes
- Curriculum teacher names, `teacherNote`, `completedByUid`, or other classes' syllabus plans
- Library `accessionNumber`, borrower lists, staff loans, or other students' loans
- Base64 photo blobs
- Other students' data

---

## 4. `parentLinkCodes/{code}` Schema & Atomic Self-Link Protocol (No Cloud Functions)

### Fields (`hasKeysExact`)
`code`, `orgId`, `schoolId`, `childKey`, `expiresAtMs`, `usesLeft` (`1..4`), `maxUses` (`1..4`), `revoked` (`Boolean`), `createdBy` (`uid`), `createdAtMs`.

- Default lifetime: **7 days** (rule cap: 31 days max).
- Default uses: **1** (configurable `1..4`, max **4 guardians per child**).
- Staff (`OWNER`, or active member with school access and `settings` / `students` / `studentRegister` edit) can create and revoke codes.
- Parents **cannot list** `parentLinkCodes` (`allow list` is staff-only); parents may only `get` a single code by exact ID if they know the 8-character code.

### Shareable Link Token Format (`<orgId>~<CODE>`)

Because `parentLinkCodes` denies `list` to non-staff and no Cloud Function exists to map a bare 8-character code to an organisation, every link code shared with a parent MUST be encoded as a **link token**:

```text
<orgId>~<CODE>
```

- **`orgId`**: Firestore organisation document ID (`1..128` chars matching `^[A-Za-z0-9_-]+$`; generated by the Main App as `org_<16 lowercase hex chars>`, e.g. `org_9f3a12b4c5d6e7f8`, 20 chars). **Case-sensitive** — parsers must preserve `orgId` casing verbatim.
- **Separator**: `~` (tilde, U+007E). Guaranteed unambiguous because neither `orgId` (`^[A-Za-z0-9_-]+$`) nor `CODE` contains `~`, and RFC 3986 leaves `~` unescaped in `wa.me` share URLs.
- **`CODE`**: 8-character uppercase Crockford-style code (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`, excluding ambiguous `0`, `O`, `1`, `I`; 6..8 chars accepted by parser and rules).
- **WhatsApp / Copy Presentation**: The Main App displays the short `CODE` large on the student card (for reading aloud at the school desk), while **Copy full code** and **Share on WhatsApp** both copy/share `<orgId>~<CODE>` on its own unformatted line (no bold asterisks) with the note `"पूरा कोड कॉपी करें / Copy the full code"`. `WhatsAppPrivacySanitizer` allow-lists valid `<orgId>~<CODE>` tokens so digit runs or PAN-like segments inside `orgId` are never mangled.

#### Parsing Rules (`ParentLinkCodeEngine.parseLinkToken`)
1. Strip invisible / zero-width / bidi characters (`\u200B-\u200F`, `\u202A-\u202E`, `\u2060`, `\u2066-\u2069`, `\uFEFF`, `\u00AD`).
2. Trim and remove all whitespace / newlines / non-breaking spaces (`\s`, `\u00A0`) so wrapped copies from WhatsApp or SMS still parse cleanly.
3. If `~` is present:
   - Require **exactly one** `~` separator.
   - Left side (`orgId`): must match `^[A-Za-z0-9_-]{1,128}$` (preserve case).
   - Right side (`CODE`): uppercase via `Locale.US`; must be 6..8 chars strictly in `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`.
   - Any other input (empty side, multiple `~`, slashes/dots/punctuation, invalid Crockford chars `0`/`O`/`1`/`I`, wrong length) returns `null` (malformed).
4. If no `~` is present (**legacy bare code**):
   - Uppercase via `Locale.US`; if valid 6..8-char Crockford code, return `(orgId = null, code = CODE)` so legacy codes can still be recognized in UI; otherwise return `null`.
   - **Important:** A bare legacy code (`orgId == null`) **cannot be redeemed by the Parent app** because the Parent app cannot query `organisations/{orgId}/parentLinkCodes/{CODE}` without knowing `orgId`. The Parent app MUST reject `orgId == null` locally (0 Firestore reads) and instruct the parent to copy the full `<orgId>~<CODE>` code from the school's message.

#### Parent App Resolution Flow (At Most 2 Firestore Reads)
1. **Local parse (0 reads)**: Call `parseLinkToken(userInput)`.
   - `null` -> show invalid-format error.
   - `orgId == null` -> show legacy-code error ("Please paste the full link code including the school prefix before `~`").
2. **Read 1 (`get`)**: `db.collection("organisations").document(orgId).collection("parentLinkCodes").document(code).get()`.
   - Verify document exists, `!revoked`, `usesLeft > 0`, `expiresAtMs > now`, and read `childKey`.
3. **Atomic Write (`WriteBatch`, 2 ops)**:
   - `update(organisations/{orgId}/parentLinkCodes/{code})`: `{ usesLeft: existing.usesLeft - 1 }`
   - `update(organisations/{orgId}/childSummaries/{childKey})`: `{ guardianUids: FieldValue.arrayUnion(uid), lastLinkCode: code, updatedAtMs: nowMs }`
4. **Read 2 (`get`)**: `db.collection("organisations").document(orgId).collection("childSummaries").document(childKey).get()` to render the newly linked child immediately (now authorized as a linked guardian).

#### Parent Redemption Error Cases
| Condition | Where Detected | Parent App Handling |
|---|---|---|
| Blank / malformed text / invalid chars (`0`, `O`, `1`, `I`, multiple `~`, slashes) | Local parser (0 reads) | Show invalid code format error |
| Legacy bare 8-char code (missing `<orgId>~`) | Local parser (`orgId == null`, 0 reads) | Prompt parent to copy the full code from school WhatsApp message |
| Unknown `orgId` or `CODE` | Read 1 (missing doc) | Show "Code not found — check with your school" |
| `revoked == true` | Read 1 (or batch denied) | Show "This code was cancelled by the school" |
| `expiresAtMs <= now` | Read 1 (or batch denied) | Show "This code has expired — ask school for a new code" |
| `usesLeft <= 0` | Read 1 (or batch denied) | Show "This code has already been used" |
| Child is `LEFT`, UID already linked, or 4 guardians already linked | Atomic `WriteBatch` rejected (`PERMISSION_DENIED`) | Explain child is already linked, at 4-guardian limit, or no longer active |
| Offline / transient error | Read 1 or `WriteBatch` (`UNAVAILABLE`) | Show retryable offline message via `FeedbackController` |

### Atomic Client Self-Link (`WriteBatch`)
To link a child without Cloud Functions, the Parent app executes the **2-operation atomic `WriteBatch`** above.

Firestore Rules cross-verify both documents atomically using `get()` + `getAfter()`:
- Code document must exist, match `childKey`, have `revoked == false`, `usesLeft > 0`, `expiresAtMs > request.time`, AND `getAfter(code).usesLeft == get(code).usesLeft - 1`.
- Summary must be `status == "ACTIVE"`, caller UID must NOT already be linked, caller can ONLY add their own `request.auth.uid`, total `guardianUids.size() <= 4`, and `getAfter(summary).guardianUids` must contain `request.auth.uid`.
- Only `['guardianUids', 'lastLinkCode', 'updatedAtMs']` may change — parents can **never** modify fees, attendance, results, notices, diary, or status.

### Security Limits Without Cloud Functions
- Knowing both `orgId` and an active unrevoked 8-char code (~40 bits of entropy, 32^8 ≈ 1.1 trillion combinations) is required to redeem; `list` on `parentLinkCodes` is denied to non-staff.
- Single-use enforcement is atomic (`getAfter` guarantees `usesLeft` decrements in the same batch), preventing replay attacks.
- Server-side brute-force rate limiting is not available without Cloud Functions/App Check; App Check enforcement + 7-day expiry + staff revocation mitigate guessing risk.
- For `collectionGroup("childSummaries")` list queries, Firestore rules require `request.auth.uid in resource.data.guardianUids` (per Firestore's "rules are not filters" constraint, `status`/`readOnlyUntilMs` is enforced strictly on `get` rules, while `LEFT` summaries clear heavy blocks immediately on leaving and stop publishing after 30 days).

---

## 5. Parent App Read Pattern & Required Index

### Query
```kotlin
db.collectionGroup("childSummaries")
    .whereArrayContains("guardianUids", firebaseAuth.currentUser!!.uid)
    .get()
```

### Required Index (`firestore.indexes.json`)
```json
{
  "fieldOverrides": [
    {
      "collectionGroup": "childSummaries",
      "fieldPath": "guardianUids",
      "indexes": [
        { "arrayConfig": "CONTAINS", "queryScope": "COLLECTION" },
        { "arrayConfig": "CONTAINS", "queryScope": "COLLECTION_GROUP" }
      ]
    }
  ]
}
```
> **Deployment Note:** After pushing `firestore.rules` and `firestore.indexes.json`, run **Actions → "Deploy Firebase"** (`rules-only`). On **Firestore Enterprise Edition** named databases, `fieldOverrides` in `firestore.indexes.json` cannot be pushed via CLI and are skipped with a warning while rules still release cleanly (see `docs/FIRESTORE_INDEXES_AND_EDITION.md`).

---

## 6. Triggers, Cost Safety & Expected Writes Per Action

`ChildSummaryPublisher` uses:
- **600 ms debounce** (coalesces rapid edits to the same student)
- **Hash check** (`summaryHash`) — skips write when content is unchanged
- **`WriteBatch` chunking** (`<= 400` ops per batch)
- **Merge writes** (`SetOptions.merge()` omitting `guardianUids`) on existing docs so concurrent parent links are never clobbered
- **Quiet retry queue** on transient network errors (via `FeedbackController`)

| Staff Action | Scope | Expected `childSummaries` Writes |
|---|---|---|
| Save / edit 1 student profile | 1 student | `0` (unchanged) or `1` write |
| Save / edit mark for 1 student | 1 student (debounced) | `0` or `1` write after burst settles |
| Issue or cancel 1 fee receipt | 1 student | `1` write |
| Save daily attendance for 1 class (e.g., 35 active students) | 1 class | `<= 35` writes in `1` `WriteBatch` (0 for unchanged) |
| Save class diary entry for 1 class (e.g., 35 active students) | 1 class | `<= 35` writes in `1` `WriteBatch` |
| Update chapter status / save curriculum plan for 1 class (M9) | 1 class (all sections of that class) | `<= 40` writes in `1` `WriteBatch` (debounced `1,500 ms` + hash-deduped) |
| Issue / renew / return / collect or waive fine for 1 student book loan (M9) | 1 student | `0` (staff loan / unchanged) or `1` write |
| Publish school notice (e.g., 200 active students) | 1 school | `<= 200` writes in `1` `WriteBatch` (400/batch max) |
| Mark student LEFT / issue TC (M7 hooks) | 1 student | `0` (if no summary) or `1` write + revoke unused codes |
| Cancel TC / re-admit LEFT student | 1 student | `1` forced write restoring `ACTIVE` |
| Generate link code | 1 student | `0..1` bootstrap summary write + `1` code write |
| Owner/Admin "Sync parent data" | All active + within-30d LEFT students | `1` batched write per changed child (`0` for unchanged); cancellable & resumable |

---

## 7. LEFT Student Lifecycle (30-Day Read-Only Window)

Wired directly into M7's `StudentLeavingHooks`:
1. **`FirestoreParentLinkAccessUpdater`**: revokes all unused `parentLinkCodes` for the leaving student (`revoked = true, usesLeft = 0`).
2. **`FirestoreChildSummaryDeactivator`**: if a `childSummaries/{childKey}` doc exists, sets `status = "LEFT"`, `readOnlyUntilMs = leavingDate + 30 days`, clears heavy blocks (`attendance`, `results`, `notices`, `diary`, deletes `nextEvent`, `transport`, `curriculum`, `library`, `timetable`, & `calendar`), and keeps `fees` (dues + receipts) and `guardianUids` intact for 30 days.
3. After `readOnlyUntilMs` passes:
   - `ChildSummaryEngine.shouldPublishSummary` returns `false` (0 further writes).
   - Firestore `get` rule denies guardian reads once `request.time.toMillis() > readOnlyUntilMs`.
4. If the Owner cancels the TC or re-admits the student, `status` flips back to `"ACTIVE"` with `readOnlyUntilMs = 0` and full blocks are republished.

---

## 8. Schema Versioning

- `schemaVersion = 1` is enforced in both `ChildSummaryContract` and `firestore.rules`.
- Additive optional fields can be introduced within v1 as long as both rules allow-list and Parent app parser ignore unknown optional keys gracefully.
- Breaking changes will increment `schemaVersion = 2` with dual-read support in the Parent app before retiring v1.
