# Parent Linking Flow — End-to-End Operation Map, Audit & Contract (`TASK L2`)

This document maps every Firestore operation in the **Parent Linking Flow** across both the **Main School App** (`School Report Card`) and the **Parent App** (sibling consumer of `PARENT_DATA_CONTRACT_V1.md`), records the logic-audit findings and minimal fixes, specifies the exact atomic batch operations for code redemption and self-unlink, and includes the canonical JSON fixtures validated against `firestore.rules` in `firestore.parent-link-contract.test.js`.

---

## 1. End-to-End Firestore Operation Map

All paths below are rooted under `/organisations/{orgId}` (except the collection-group query at `/{path=**}/childSummaries/{childKey}`).
In `firestore.rules`, helper functions use shortened symbol names (see `docs/FIRESTORE_RULES_MAP.md`). Both the short symbol and the logical name are listed for every rule.

### 1.1 Main School App Operations

| # | Flow Step | Actor / Role | Operation | Exact Path | Query Shape / Filters | Payload Keys Sent | Rule Allowing It (`firestore.rules`) | Code Location (`file:line`) | Verified by Emulator Test |
|---|---|---|---|---|---|---|---|---|---|
| **M-0a** | Read own membership doc (diagnostic / session check) | Any signed-in active member (`uid == userId`) | `get` | `/organisations/{orgId}/members/{uid}` | Single-doc `get()` | *(read)* | `match /members/{I}` → `allow get: if d8(I) \|\| V(O)` (`isSelf(userId) \|\| orgM(orgId)`) | `ParentLinkDiagnosticsAndErrors.kt` (Step a), `OrganisationRepositories.kt` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-0b** | Read organisation doc (diagnostic / school context check) | Any active org member | `get` | `/organisations/{orgId}` | Single-doc `get()` | *(read)* | `match /organisations/{O}` → `allow get: if V(O)` (`orgM(orgId)`) | `ParentLinkDiagnosticsAndErrors.kt` (Step a) | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-1a** | Open Student Profile → "Parent app" card: read child summary | Any active member in the student's school (Owner, Admin, Teacher, Fee Clerk, Transport Staff) | `get` | `/organisations/{orgId}/childSummaries/{childKey}` (`childKey == studentDocId`) | Single-doc `get()` | *(read)* | `match /childSummaries/{I}` → `allow get: if resource == null ? d3(O) : (k0(E()) \|\| a5(O, Q()))` (`orgAct(orgId)` when missing; `inSch(orgId, rSch()) \|\| isLinkedGuardian` when present) | `ParentLinkRepository.kt:fetchChildLinkState` (Step 1) | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-1b** | Open Student Profile → "Parent app" card: list link codes for child | Owner, or active member with `VIEW`/`EDIT` on `students`, `studentRegister`, or `settings` | `list` | `/organisations/{orgId}/parentLinkCodes` | `.whereEqualTo("childKey", childKey)` (filtered client-side for `!revoked && usesLeft > 0 && expiresAtMs > nowMs`) | *(read)* | `match /parentLinkCodes/{I}` → `allow list: if d6(O, 'students', 'studentRegister', 'settings')` (`modV3`) | `ParentLinkRepository.kt:fetchChildLinkState` (Step 2; skipped if caller lacks `canListLinkCodes`) | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-2a** | Generate link code (Step 1 of 2 when summary does not exist yet): bootstrap `childSummaries/{childKey}` | Owner, or active member in student's school with `EDIT` on `settings`, `students`, `studentRegister`, `fees`, `attendance`, `marks`, or `classDiary` | `create` (`set`) | `/organisations/{orgId}/childSummaries/{childKey}` | Single-doc `set(payload)` | Required 20 keys: `schemaVersion` (1), `orgId`, `schoolId`, `schoolDisplayName`, `childKey`, `childName`, `className`, `section`, `rollNo`, `status` (`"ACTIVE"`\|`"LEFT"`), `readOnlyUntilMs` (`0` when `ACTIVE`, `> 0` when `LEFT`), `guardianUids` (`[]`), `updatedAtMs` (`>= 1577836800000`), `summaryHash` (16..128 chars), `truncated` (bool), `attendance` (`monthIso`, `present`, `absent`, `leave`, `recentDays`), `fees` (`totalDue`, `nextDueDate`, `lastReceipts`, `pendingMonths`, plus optional `lateFinePaise`, `nextInstallmentDueDate`, `nextInstallmentAmountPaise`), `results`, `notices`, `diary`; plus optional `photoUrl`, `nextEvent`, `transport`, `lastLinkCode` | `match /childSummaries/{I}` → `allow create: if G(I) && n5(O, a0()) && o9(A(), O, I)` (`canWriteChildSummary(orgId, reqSch()) && isValidChildSummaryPayload(reqD(), orgId, childKey)`) | `ParentLinkRepository.kt:createLinkCode`, `ChildSummaryPublisher.kt:publishImmediate` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-2b** | Generate link code (Step 2 of 2): create `parentLinkCodes/{code}` | Owner, or active member in student's school with `EDIT` on `settings`, `students`, or `studentRegister` | `create` (`set`) | `/organisations/{orgId}/parentLinkCodes/{code}` (`code` = 8-char uppercase Crockford code) | Single-doc `set(record.toFirestoreMap())` | Exact 10 keys: `code`, `orgId`, `schoolId`, `childKey`, `expiresAtMs` (`> request.time` and `<= request.time + 31d`), `usesLeft` (`1..4`), `maxUses` (`1..4`, `usesLeft <= maxUses`), `revoked` (`false`), `createdBy` (`request.auth.uid`), `createdAtMs` (`>= 0`) | `match /parentLinkCodes/{I}` → `allow create: if G(I) && n0(O, a0()) && z2(A(), O, I)` (`canIssueParentCode(orgId, reqSch()) && isValidParentCodeCreate(reqD(), orgId, code)`) | `ParentLinkRepository.kt:createLinkCode` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-3** | Revoke active link code from Student Profile card (or self-test cleanup) | Owner, or active member in code's school with `EDIT` on `settings`, `students`, or `studentRegister` | `update` | `/organisations/{orgId}/parentLinkCodes/{code}` | Single-doc `update(mapOf("revoked" to true, "usesLeft" to 0))` | Exact 2 changed keys: `revoked` (`true`), `usesLeft` (`0`) | `match /parentLinkCodes/{I}` → `allow update: if G(I) && (n0(O, Q()) && d1(['revoked', 'usesLeft']) && A().revoked == true && A().usesLeft == 0)` | `ParentLinkRepository.kt:revokeLinkCode` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-4** | Remove a linked guardian UID from Student Profile card | Owner, or active member in student's school with `EDIT` on `settings` | `update` | `/organisations/{orgId}/childSummaries/{childKey}` | Single-doc `update(mapOf("guardianUids" to FieldValue.arrayRemove(guardianUid), "updatedAtMs" to nowMs))` | Exact 2 changed keys: `guardianUids` (subset of existing `guardianUids`, size `<= 4`), `updatedAtMs` | `match /childSummaries/{I}` → `allow update: if u1(O, I)` (staff guardian-removal branch: `d1(['guardianUids', 'updatedAtMs']) && a8(c.guardianUids, 4) && c.guardianUids.size() <= d.guardianUids.size() && c.guardianUids.hasOnly(d.guardianUids) && i7(c.updatedAtMs) && Z(a, 'settings', d.schoolId)`) | `ParentLinkRepository.kt:removeGuardian` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-5** | Manual sync ("अभी सिंक करें / Sync parent data") or debounced auto-publish after attendance, fee receipt, exam publish, diary, notice, or student edit | Owner, or active member in student's school with `EDIT` on `settings`, `students`, `studentRegister`, `fees`, `attendance`, `marks`, or `classDiary` | `create` (if new) or `update` (if existing, preserving `guardianUids` and `lastLinkCode`) | `/organisations/{orgId}/childSummaries/{childKey}` | Single-doc `get` (only on cold cache when `knownDocExists == null`), then `WriteBatch.set` (create) or `WriteBatch.set(..., SetOptions.mergeFields(...))` (update) | All summary content fields; on update `guardianUids` and `lastLinkCode` are untouched (`c.guardianUids == d.guardianUids`) and absent optional top-level keys (`photoUrl`, `nextEvent`, `transport`) are deleted via `FieldValue.delete()` | `allow create: if G(I) && n5(O, a0()) && o9(A(), O, I)` or `allow update: if u1(O, I)` (`c.schoolId == d.schoolId && c.guardianUids == d.guardianUids && n5(a, c.schoolId) && o9(c, a, b)`) | `ChildSummaryPublisher.kt:flushNow`, `FirestoreChildSummaryBatchWriter.commitBatch` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-6a** | Student leaving hook (TC / Drop / Archive): revoke all active link codes for child | Owner, or active member in student's school with `EDIT` on `settings`, `students`, or `studentRegister` | `list` + `WriteBatch.update` | `/organisations/{orgId}/parentLinkCodes` → `/organisations/{orgId}/parentLinkCodes/{code}` | `.whereEqualTo("childKey", childKey)`, filter `!revoked && usesLeft > 0`, then batch `update("revoked" to true, "usesLeft" to 0)` | Changed keys: `revoked` (`true`), `usesLeft` (`0`) | `allow list: if d6(...)` + `allow update: if n0(O, Q()) && d1(['revoked', 'usesLeft']) ...` | `ParentLinkRepository.kt:revokeAllCodesForChild`, `FirestoreParentLinkAccessUpdater` | **yes** (`firestore.parent-link-contract.test.js`) |
| **M-6b** | Student leaving hook (TC / Drop / Archive): mark `childSummaries/{childKey}` `LEFT` with 30-day read window | Owner, or active member in student's school with `EDIT` on `settings`, `students`, `studentRegister`, etc. | `update` (only if doc exists) | `/organisations/{orgId}/childSummaries/{childKey}` | `get()` to check existence; if exists, update with `status = "LEFT"`, `readOnlyUntilMs = leavingDate + 30 days`, clearing `attendance`, `results`, `notices`, `diary` and deleting `nextEvent`, `transport`, `photoUrl` while preserving `guardianUids` | Full valid summary with `status = "LEFT"`, `readOnlyUntilMs > 0`, `guardianUids == existing` | `match /childSummaries/{I}` → `allow update: if u1(O, I)` (`o9` enforces `status == 'LEFT' => e7(a.readOnlyUntilMs)`) | `ParentLinkRepository.kt:markChildSummaryLeft`, `FirestoreChildSummaryDeactivator` | **yes** (`firestore.parent-link-contract.test.js`) |

---

### 1.2 Parent App Operations (Sibling Repository — `PARENT_DATA_CONTRACT_V1.md`)

| # | Flow Step | Actor / Role | Operation | Exact Path | Query Shape / Filters | Payload Keys Sent | Rule Allowing It (`firestore.rules`) | Contract Reference | Verified by Emulator Test |
|---|---|---|---|---|---|---|---|---|---|
| **P-1** | Look up link code before redemption | Any signed-in Firebase user (`request.auth != null`) | `get` | `/organisations/{orgId}/parentLinkCodes/{code}` (`<orgId>~<CODE>` token parsed by `ParentLinkCodeEngine.parseLinkToken`) | Single-doc `get()` (`list` is **DENIED** for parents to prevent enumeration) | *(read)* | `match /parentLinkCodes/{I}` → `allow get: if G(I)` (`signedIn() && isValidId(code)`) | `PARENT_DATA_CONTRACT_V1.md` §3.3 | **yes** (`firestore.parent-link-contract.test.js`) |
| **P-2a** | Redeem link code (Atomic `WriteBatch` op 1 of 2): decrement `usesLeft` | Signed-in parent (`uid`) | `update` (in atomic `WriteBatch` with **P-2b**) | `/organisations/{orgId}/parentLinkCodes/{code}` | `batch.update(codeRef, mapOf("usesLeft" to (currentUsesLeft - 1)))` | Exact 1 changed key: `usesLeft` (`resource.data.usesLeft - 1`) | `match /parentLinkCodes/{I}` → `allow update: if G(I) && d1(['usesLeft']) && E().revoked == false && E().usesLeft > 0 && E().expiresAtMs > request.time.toMillis() && A().usesLeft == E().usesLeft - 1 && B() in getAfter(e4(O, 'childSummaries', E().childKey)).data.guardianUids` | `PARENT_DATA_CONTRACT_V1.md` §3.4 | **yes** (`firestore.parent-link-contract.test.js`) |
| **P-2b** | Redeem link code (Atomic `WriteBatch` op 2 of 2): claim guardian slot on `childSummaries/{childKey}` | Same signed-in parent (`uid`) not already in `guardianUids` | `update` (in atomic `WriteBatch` with **P-2a**) | `/organisations/{orgId}/childSummaries/{childKey}` | `batch.update(summaryRef, mapOf("guardianUids" to FieldValue.arrayUnion(uid), "lastLinkCode" to code, "updatedAtMs" to nowMs))` | Exact 3 changed keys: `guardianUids` (`resource.data.guardianUids + [uid]`, size `<= 4`), `lastLinkCode` (`code`, 6..8 chars), `updatedAtMs` (`nowMs`) | `match /childSummaries/{I}` → `allow update: if u1(O, I)` (`s8` + `F3`: `d.status == 'ACTIVE' && d1(['guardianUids', 'lastLinkCode', 'updatedAtMs']) && !(B() in d.guardianUids) && B() in c.guardianUids && c.guardianUids.size() == d.guardianUids.size() + 1 && c.guardianUids.size() <= 4 && d.guardianUids.hasOnly(c.guardianUids) && i7(c.updatedAtMs) && 'lastLinkCode' in c && F(c.lastLinkCode, 6, 8) && F3(O, I, c.lastLinkCode)`) where `F3` verifies `exists(codeDoc) && codeDoc.childKey == childKey && !codeDoc.revoked && codeDoc.usesLeft > 0 && codeDoc.expiresAtMs > request.time.toMillis() && getAfter(codeDoc).data.usesLeft == codeDoc.usesLeft - 1` | `PARENT_DATA_CONTRACT_V1.md` §3.4 | **yes** (`firestore.parent-link-contract.test.js`) |
| **P-3a** | Read single child summary directly | Signed-in parent whose `uid in resource.data.guardianUids` (while `ACTIVE` or `LEFT` with `request.time <= readOnlyUntilMs`) | `get` | `/organisations/{orgId}/childSummaries/{childKey}` | Single-doc `get()` | *(read)* | `match /childSummaries/{I}` → `allow get: if ... \|\| k0(E())` (`b6() && B() in a.guardianUids && (a.status == 'ACTIVE' \|\| (a.status == 'LEFT' && request.time.toMillis() <= a.readOnlyUntilMs))`) | `PARENT_DATA_CONTRACT_V1.md` §2.1 | **yes** (`firestore.parent-link-contract.test.js`) |
| **P-3b** | Discover / stream all linked children across organisations | Signed-in parent (`uid`) | `list` (collection-group query) | `/{path=**}/childSummaries/{childKey}` | `db.collectionGroup("childSummaries").whereArrayContains("guardianUids", uid)` | *(read)* | Top-level `match /{P=**}/childSummaries/{I}` → `allow get: if k0(resource.data); allow list: if b6() && B() in resource.data.guardianUids` | `PARENT_DATA_CONTRACT_V1.md` §2.1 | **yes** (`firestore.parent-link-contract.test.js`) |
| **P-4** | Parent self-unlink ("इस बच्चे को हटाएँ / Unlink child") | Signed-in parent currently in `resource.data.guardianUids` | `update` | `/organisations/{orgId}/childSummaries/{childKey}` | `summaryRef.update(mapOf("guardianUids" to FieldValue.arrayRemove(uid), "updatedAtMs" to nowMs))` | Exact 2 changed keys: `guardianUids` (size `== old.size - 1`, `!(uid in new)`, `new.hasOnly(old)`), `updatedAtMs` | `match /childSummaries/{I}` → `allow update: if u1(O, I)` (`s9`: `b6() && d1(['guardianUids', 'updatedAtMs']) && B() in b.guardianUids && !(B() in a.guardianUids) && a.guardianUids.size() == b.guardianUids.size() - 1 && a.guardianUids.hasOnly(b.guardianUids) && i7(a.updatedAtMs)`) | `PARENT_DATA_CONTRACT_V1.md` §4 | **yes** (`firestore.parent-link-contract.test.js`) |

---

## 2. Logic Bug Audit & Minimal Fixes (`TASK L2` Part 2)

Every check required by Part 2 was verified against `ChildSummaryEngine.kt`, `ParentLinkCodeModels.kt`, `ChildSummaryPublisher.kt`, `ParentLinkRepository.kt`, `ParentBridgeViewModelExtensions.kt`, `ParentBridgeComponents.kt`, and `firestore.rules`.

### 2.1 Verified Invariants (Passing)
- **Code Normalization & Token Compatibility**: `ParentLinkCodeEngine.parseLinkToken(raw)` strips invisible zero-width characters, normalizes full-width tildes/dashes, extracts `<orgId>~<CODE>`, and validates 6..8 uppercase Crockford characters (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`), matching `z2` (`a.code == c && F(c, 6, 8)`) in `firestore.rules`.
- **Required Keys & Schema Caps**: `ChildSummaryEngine.buildSummary` always emits all 20 required top-level keys (`schemaVersion = 1`, `orgId`, `schoolId`, `schoolDisplayName`, `childKey`, `childName`, `className`, `section`, `rollNo`, `status`, `readOnlyUntilMs`, `guardianUids`, `updatedAtMs`, `summaryHash`, `truncated`, `attendance`, `fees`, `results`, `notices`, `diary`), caps lists (`recentDays <= 14`, `lastReceipts <= 5`, `pendingMonths <= 18`, `results <= 3`, `notices <= 10`, `diary <= 10`, `guardianUids <= 4`), enforces string length limits, and sets `truncated = true` if trimmed below `MAX_DOCUMENT_BYTES`.
- **1-G-A Optional Fee Keys**: `lateFinePaise`, `nextInstallmentDueDate`, and `nextInstallmentAmountPaise` in `fees` are only attached when `> 0L` / non-blank, matching `o9` (`b5(a.fees, 7) && c6(a.fees, 'lateFinePaise', ...) && V(a.fees, 'nextInstallmentDueDate', 20) && c6(a.fees, 'nextInstallmentAmountPaise', ...)`) in `firestore.rules`.
- **Forbidden PII Sanitization**: `ChildSummaryEngine` strips phone numbers, Aadhaar, bank/IFSC, caste/religion, SRN/APAAR/PEN, staff notes, and full addresses (`WhatsAppPrivacySanitizer.sanitizeOutgoingText`).

### 2.2 Bugs Found & Minimally Fixed

| ID | Severity | Location | Root Cause | Minimal Fix Applied |
|---|---|---|---|---|
| **L2-BUG-1** | **CRITICAL** | `ParentLinkRepository.kt`, `ChildSummaryPublisher.kt`, `ParentBridgeViewModelExtensions.kt` | Firestore calls in `ParentLinkRepository` and `FirestoreChildSummaryBatchWriter` did not wrap exceptions with `wrapFirestoreOperationError` or attach operation context. Consequently, any `PERMISSION_DENIED` fell through to the generic fallback `"You do not have permission for this action. Next step: ask the school Owner to enable access for you."` without telling the user whether `childSummaries` or `parentLinkCodes` was denied or why. In addition, `loadChildParentLinkState` had no `.onFailure` callback, silently dropping read failures when tapping Refresh. | Added `ParentLinkOperation` tagging, `wrapFirestoreOperationError` on every Firestore operation in `ParentLinkRepository` and `FirestoreChildSummaryBatchWriter`, debug-only `Log.w("ParentLink", ...)` with masked IDs (`maskId4`), and `ParentLinkErrorMapper` producing exact per-operation/per-code bilingual messages. |
| **L2-BUG-2** | **HIGH** | `ParentLinkRepository.kt:fetchChildLinkState` | `childSummaries/{childKey}` `get` is permitted for any active member in the school (`a5(O, Q())`), whereas `parentLinkCodes` `list` requires `d6(O, 'students', 'studentRegister', 'settings')`. Because both executed inside one `try` block, a Teacher or Fee Clerk without `students`/`studentRegister`/`settings` view permission triggered `PERMISSION_DENIED` on the second query (`list parentLinkCodes`), aborting `fetchChildLinkState` and discarding the valid `childSummaries` document! | Split `fetchChildLinkState` into Step 1 (`GET childSummaries/{childKey}`) and Step 2 (`LIST parentLinkCodes`). Skip Step 2 when `canListCodes == false`; if Step 2 fails when `canListCodes == true`, preserve the fetched `childSummaries` state and attach the exact `LIST_CODES` diagnostic error. |
| **L2-BUG-3** | **HIGH** | `ChildSummaryPublisher.kt:commitBatch` | When updating an existing `childSummaries/{childKey}` doc (`mergePreservingGuardians == true`), `batch.set(docRef, mergeMap, SetOptions.merge())` deep-merged nested maps (`fees`, `attendance`) and left omitted optional keys (`lateFinePaise`, `nextInstallmentDueDate`, `nextInstallmentAmountPaise`, or top-level `photoUrl`, `nextEvent`, `transport`) stale in Firestore when they later became empty/null. | In `commitBatch`, when `mergePreservingGuardians == true`, include `"photoUrl" to FieldValue.delete()`, `"nextEvent" to FieldValue.delete()`, and `"transport" to FieldValue.delete()` for any absent optional top-level keys, and use `SetOptions.mergeFields(...)` across the top-level summary content fields (excluding `guardianUids` and `lastLinkCode`). This replaces `fees` and `attendance` maps atomically while keeping `guardianUids` and `lastLinkCode` untouched on the server. |
| **L2-BUG-4** | **HIGH** | `ParentLinkRepository.kt:markChildSummaryLeft` | When a student transitioned to `LEFT` and `updatedSummary != null`, `docRef.set(mergeMap, SetOptions.merge())` did not delete omitted optional top-level fields (`nextEvent`, `transport`, `photoUrl`), leaving those blocks in the Firestore document. | Explicitly include `"nextEvent" to FieldValue.delete()`, `"transport" to FieldValue.delete()`, and `"photoUrl" to FieldValue.delete()` in the `LEFT` update payload when absent from `updatedSummary`. |
| **L2-BUG-5** | **MEDIUM** | `ParentLinkCodeModels.kt:ParentBridgeAccessPolicy.canRemoveGuardian` | `u1` (`canUpdateChildSummary` guardian removal branch) requires `Z(a, 'settings', d.schoolId)` (`schW(orgId, 'settings', schoolId)`), which checks school scope (`a6(d, schoolId)`). `ParentBridgeAccessPolicy.canRemoveGuardian(profile)` only checked `isOwnerOrAdmin(profile)` without verifying `canAccessSchool(profile, schoolDocId)`. | Updated `ParentBridgeAccessPolicy.canRemoveGuardian(profile, schoolDocId)` (and added `canListLinkCodes(profile, schoolDocId)`) to verify `OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)` whenever `schoolDocId` is provided. |
| **L2-BUG-6** | **MEDIUM** | `SharedCollectionListeners.kt:ReadMeter`, `ChildSummaryPublisher.kt:WriteMeter` | `ReadMeter.recordOneShotGet` and `WriteMeter.recordWrite` early-returned when `!BuildConfig.DEBUG`, which prevented the Owner/Admin Self-Test screen from showing live `ReadMeter`/`WriteMeter` operation counts in release builds. | Enabled atomic counter increments in both debug and release builds while keeping periodic Logcat output (`ensurePeriodicLoggerRunning`, `logSummaryNow`) strictly gated behind `BuildConfig.DEBUG`. |

---

## 3. Parent App Atomic Operations (Reference for Parent Repo)

### 3.1 Atomic Code Redemption (`WriteBatch`)
Because `canUpdateChildSummary` (`u1` → `s8` → `F3`) and `parentLinkCodes` `update` mutually verify each other via `getAfter(...)`, the Parent App **must** update both documents in a single atomic `WriteBatch`:

```kotlin
val parsed = ParentLinkCodeEngine.parseLinkToken(rawInput)
require(parsed != null && parsed.isFullToken) { "MISSING_ORG_ID_OR_INVALID_CODE" }
val orgId = parsed.orgId!!
val code = parsed.code

val codeRef = db.collection("organisations").document(orgId)
    .collection("parentLinkCodes").document(code)

// 1. Single-doc GET on parentLinkCodes/{code} (LIST is denied for parents)
val codeSnap = codeRef.get().await()
require(codeSnap.exists()) { "INVALID_CODE" }
val childKey = codeSnap.getString("childKey").orEmpty()
val revoked = codeSnap.getBoolean("revoked") ?: false
val usesLeft = (codeSnap.getLong("usesLeft") ?: 0L).toInt()
val expiresAtMs = codeSnap.getLong("expiresAtMs") ?: 0L

val summaryRef = db.collection("organisations").document(orgId)
    .collection("childSummaries").document(childKey)
val nowMs = System.currentTimeMillis()

val batch = db.batch()
// Op 1: parentLinkCodes/{code} — ONLY ['usesLeft'] may change, decrementing by 1
batch.update(
    codeRef,
    mapOf("usesLeft" to (usesLeft - 1))
)
// Op 2: childSummaries/{childKey} — ONLY ['guardianUids', 'lastLinkCode', 'updatedAtMs'] may change
batch.update(
    summaryRef,
    mapOf(
        "guardianUids" to FieldValue.arrayUnion(parentUid),
        "lastLinkCode" to code,
        "updatedAtMs" to nowMs
    )
)
batch.commit().await()
```

### 3.2 Parent Self-Unlink
```kotlin
// Only ['guardianUids', 'updatedAtMs'] may change; caller removes only their own UID.
summaryRef.update(
    mapOf(
        "guardianUids" to FieldValue.arrayRemove(parentUid),
        "updatedAtMs" to System.currentTimeMillis()
    )
).await()
```

---

## 4. Canonical JSON Payload Fixtures (`tests/fixtures/parent-link/`)

The following JSON fixtures are generated directly from the Kotlin builders (`ChildSummaryEngine.buildSummary` and `ParentLinkCodeRecord.toFirestoreMap`) in `ParentLinkingL2Test.kt` and replayed against `firestore.rules` in `firestore.parent-link-contract.test.js`:

1. `tests/fixtures/parent-link/childSummary_active.json` — Active student baseline payload (20 required keys).
2. `tests/fixtures/parent-link/childSummary_left.json` — `LEFT` student within 30-day read window (`status = "LEFT"`, `readOnlyUntilMs > 0`, heavy optional blocks removed).
3. `tests/fixtures/parent-link/childSummary_rich_academic.json` — Active student with published `results`, `notices`, `diary`, `nextEvent`, `transport`, and `photoUrl`.
4. `tests/fixtures/parent-link/childSummary_fee_policy_1ga.json` — Active student with `1-G-A` optional fee fields (`lateFinePaise`, `nextInstallmentDueDate`, `nextInstallmentAmountPaise`) inside `fees`.
5. `tests/fixtures/parent-link/childSummary_truncated.json` — Summary that exceeded `MAX_DOCUMENT_BYTES` before trimming and carries `truncated = true`.
6. `tests/fixtures/parent-link/parentLinkCode_active.json` — Newly created `ParentLinkCodeRecord.toFirestoreMap()` (10 required keys, `revoked = false`, `usesLeft = maxUses`).
