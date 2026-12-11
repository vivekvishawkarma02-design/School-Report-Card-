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
| `diary` | `List<Map>` | Yes | Up to 10 recent class/section diary entries |
| `nextEvent` | `Map` | No | Optional nearest upcoming holiday / exam / event |
| `transport` | `Map` | No | Optional assigned route (`busName`, `busNumber`, `stopName` only) |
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
- **`transport`** (optional, 3 keys):
  - `{ busName, busNumber, stopName }`. (Never driver/conductor phone numbers or salaries.)

### Hard Size Cap & Truncation

- Target hard cap: **`90,000` UTF-8 bytes** (strictly under the `100 KB` contract limit and `1 MiB` Firestore document limit).
- If a summary exceeds `90,000` bytes, `ChildSummaryEngine` progressively trims oldest items first:
  1. Notice bodies (`300 -> 140`) & diary text (`200 -> 120`)
  2. Oldest notices & diary entries (`10 -> 5 -> 2 -> 0`)
  3. Oldest `attendance.recentDays` (`31 -> 14 -> 7 -> 0`)
  4. Per-exam `results[].subjects` (oldest exams trimmed first)
  5. Oldest `fees.pendingMonths`, `fees.lastReceipts`, and `fees.installments` if still oversized
  and sets `truncated = true`.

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

## 3. Strictly Forbidden Data (Zero PII Leakage)

Both `ChildSummarySanitizer` (client builder) AND `firestore.rules` (`hasKeysOpt` allow-list) prevent the following from ever appearing in `childSummaries`:

- Aadhaar / UIDAI numbers (12-digit patterns scrubbed in free text)
- PAN card numbers (`[A-Z]{5}[0-9]{4}[A-Z]` scrubbed in free text)
- Any parent, student, teacher, or driver phone/mobile numbers (10-digit Indian phone patterns scrubbed)
- Father/mother names, residential addresses, caste/category, bank details
- Staff salary/payroll data or account balances
- Internal remarks, disciplinary notes, concession reasons/remarks, medical notes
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
> **Deployment Note:** After pushing `firestore.rules` and `firestore.indexes.json`, run **Actions → "Deploy Firebase"** so Firebase deploys both the updated security rules and the collection-group index override.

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
| Publish school notice (e.g., 200 active students) | 1 school | `<= 200` writes in `1` `WriteBatch` (400/batch max) |
| Mark student LEFT / issue TC (M7 hooks) | 1 student | `0` (if no summary) or `1` write + revoke unused codes |
| Cancel TC / re-admit LEFT student | 1 student | `1` forced write restoring `ACTIVE` |
| Generate link code | 1 student | `0..1` bootstrap summary write + `1` code write |
| Owner/Admin "Sync parent data" | All active + within-30d LEFT students | `1` batched write per changed child (`0` for unchanged); cancellable & resumable |

---

## 7. LEFT Student Lifecycle (30-Day Read-Only Window)

Wired directly into M7's `StudentLeavingHooks`:
1. **`FirestoreParentLinkAccessUpdater`**: revokes all unused `parentLinkCodes` for the leaving student (`revoked = true, usesLeft = 0`).
2. **`FirestoreChildSummaryDeactivator`**: if a `childSummaries/{childKey}` doc exists, sets `status = "LEFT"`, `readOnlyUntilMs = leavingDate + 30 days`, clears heavy blocks (`attendance`, `results`, `notices`, `diary`, deletes `nextEvent` & `transport`), and keeps `fees` (dues + receipts) and `guardianUids` intact for 30 days.
3. After `readOnlyUntilMs` passes:
   - `ChildSummaryEngine.shouldPublishSummary` returns `false` (0 further writes).
   - Firestore `get` rule denies guardian reads once `request.time.toMillis() > readOnlyUntilMs`.
4. If the Owner cancels the TC or re-admits the student, `status` flips back to `"ACTIVE"` with `readOnlyUntilMs = 0` and full blocks are republished.

---

## 8. Schema Versioning

- `schemaVersion = 1` is enforced in both `ChildSummaryContract` and `firestore.rules`.
- Additive optional fields can be introduced within v1 as long as both rules allow-list and Parent app parser ignore unknown optional keys gracefully.
- Breaking changes will increment `schemaVersion = 2` with dual-read support in the Parent app before retiring v1.
